use std::collections::HashSet;
use std::fs::File;
use std::io::{self, BufReader, BufWriter, Read, Seek, SeekFrom, Write};
use std::path::Path;

use encoding_rs::Encoding;
use walkdir::WalkDir;
use zip::write::SimpleFileOptions;
use zip::{AesMode, CompressionMethod, ZipArchive, ZipWriter};

use crate::engine::{
    sanitize_extract_path, ArchiveEntryInfo, CompressionConfig, EngineError, EngineResult,
    SplitVolumeWriter,
};
use crate::progress::{copy_with_progress, OperationProgress, IO_BUFFER_SIZE};

fn decode_zip_name(raw_bytes: &[u8], is_utf8: bool, encoding_name: &str) -> String {
    if is_utf8 {
        return String::from_utf8_lossy(raw_bytes).to_string();
    }
    if let Ok(s) = std::str::from_utf8(raw_bytes) {
        if !encoding_name.eq_ignore_ascii_case("UTF-8") && !s.is_ascii() {
            if let Some(enc) = Encoding::for_label(encoding_name.as_bytes()) {
                let (decoded, _, _) = enc.decode(raw_bytes);
                return decoded.into_owned();
            }
        }
        return s.to_string();
    }
    if let Some(enc) = Encoding::for_label(encoding_name.as_bytes()) {
        let (decoded, _, _) = enc.decode(raw_bytes);
        return decoded.into_owned();
    }
    String::from_utf8_lossy(raw_bytes).to_string()
}

pub fn list_zip(file: File, encoding: &str) -> EngineResult<Vec<ArchiveEntryInfo>> {
    let reader = BufReader::with_capacity(IO_BUFFER_SIZE, file);
    let mut archive = ZipArchive::new(reader)?;
    let mut entries = Vec::with_capacity(archive.len());

    for i in 0..archive.len() {
        let entry = archive.by_index_raw(i)?;
        let raw_name = entry.name_raw();
        let is_utf8 = (entry.flags().as_u16() & 0x0800) != 0;
        let path = decode_zip_name(raw_name, is_utf8, encoding);
        let trimmed = path.trim_end_matches('/');
        let name = trimmed.rsplit('/').next().unwrap_or(trimmed).to_string();
        let modified_secs = entry
            .last_modified()
            .and_then(|dt| {
                // Convert Zip DateTime to approximate Unix epoch seconds
                let year = dt.year() as i64;
                let month = dt.month() as i64;
                let day = dt.day() as i64;
                let hour = dt.hour() as i64;
                let min = dt.minute() as i64;
                let sec = dt.second() as i64;
                let days = (year - 1970) * 365 + (year - 1969) / 4 + (month - 1) * 30 + (day - 1);
                Some(days * 86400 + hour * 3600 + min * 60 + sec)
            })
            .unwrap_or(0);

        entries.push(ArchiveEntryInfo {
            path: path.clone(),
            name,
            is_dir: entry.is_dir(),
            size: entry.size(),
            compressed_size: entry.compressed_size(),
            crc32: entry.crc32(),
            modified_secs,
            is_encrypted: entry.encrypted(),
            method: format!("{:?}", entry.compression()),
        });
    }

    Ok(entries)
}

pub fn extract_zip(
    file: File,
    dest_root: &Path,
    selected_entries: Option<&[String]>,
    password: Option<&str>,
    encoding: &str,
    overwrite: bool,
    progress: Option<&OperationProgress>,
) -> EngineResult<()> {
    let reader = BufReader::with_capacity(IO_BUFFER_SIZE, file);
    let mut archive = ZipArchive::new(reader)?;
    let filter_set: Option<HashSet<&str>> =
        selected_entries.map(|s| s.iter().map(|v| v.as_str()).collect());

    let mut total_bytes = 0u64;
    let mut total_count = 0u32;
    for i in 0..archive.len() {
        let raw = archive.by_index_raw(i)?;
        let is_utf8 = (raw.flags().as_u16() & 0x0800) != 0;
        let path_str = decode_zip_name(raw.name_raw(), is_utf8, encoding);
        let include = match &filter_set {
            None => true,
            Some(set) => set.iter().any(|p| {
                path_str == *p || path_str.starts_with(&format!("{}/", p.trim_end_matches('/')))
            }),
        };
        if include {
            total_bytes += raw.size();
            total_count += 1;
        }
    }
    if let Some(p) = progress {
        p.set_total_bytes(total_bytes);
        p.set_total_entries(total_count);
    }

    for i in 0..archive.len() {
        if let Some(p) = progress {
            p.check_pause_or_cancel().map_err(|_| EngineError::Cancelled)?;
        }

        let raw_name = {
            let raw = archive.by_index_raw(i)?;
            let is_utf8 = (raw.flags().as_u16() & 0x0800) != 0;
            decode_zip_name(raw.name_raw(), is_utf8, encoding)
        };

        let include = match &filter_set {
            None => true,
            Some(set) => set.iter().any(|p| {
                raw_name == *p || raw_name.starts_with(&format!("{}/", p.trim_end_matches('/')))
            }),
        };
        if !include {
            continue;
        }

        if let Some(p) = progress {
            p.set_current_entry(&raw_name);
        }

        let Some(out_path) = sanitize_extract_path(dest_root, &raw_name) else {
            continue;
        };

        let mut entry = if let Some(pwd) = password {
            match archive.by_index_decrypt(i, pwd.as_bytes()) {
                Ok(f) => f,
                Err(_) => return Err(EngineError::PasswordRequired),
            }
        } else {
            match archive.by_index(i) {
                Ok(f) => f,
                Err(zip::result::ZipError::UnsupportedArchive(msg)) if msg.contains("Password") => {
                    return Err(EngineError::PasswordRequired);
                }
                Err(e) => return Err(e.into()),
            }
        };

        if entry.is_dir() {
            std::fs::create_dir_all(&out_path)?;
        } else {
            if let Some(parent) = out_path.parent() {
                std::fs::create_dir_all(parent)?;
            }
            if out_path.exists() && !overwrite {
                if let Some(p) = progress {
                    p.add_bytes(entry.size());
                    p.inc_entries();
                }
                continue;
            }
            let out_file = File::create(&out_path)?;
            let mut writer = BufWriter::with_capacity(IO_BUFFER_SIZE, out_file);
            copy_with_progress(&mut entry, &mut writer, progress, IO_BUFFER_SIZE)
                .map_err(|e| {
                    if e.kind() == io::ErrorKind::Interrupted {
                        EngineError::Cancelled
                    } else {
                        EngineError::Io(e)
                    }
                })?;
            writer.flush()?;
        }

        if let Some(p) = progress {
            p.inc_entries();
        }
    }

    Ok(())
}

pub fn test_zip(
    file: File,
    password: Option<&str>,
    encoding: &str,
    progress: Option<&OperationProgress>,
) -> EngineResult<u64> {
    let reader = BufReader::with_capacity(IO_BUFFER_SIZE, file);
    let mut archive = ZipArchive::new(reader)?;
    let total_bytes: u64 = (0..archive.len())
        .filter_map(|i| archive.by_index_raw(i).ok().map(|e| e.size()))
        .sum();
    if let Some(p) = progress {
        p.set_total_bytes(total_bytes);
        p.set_total_entries(archive.len() as u32);
    }

    let mut verified_count = 0u64;
    let mut sink = io::sink();
    for i in 0..archive.len() {
        if let Some(p) = progress {
            p.check_pause_or_cancel().map_err(|_| EngineError::Cancelled)?;
        }
        let name = {
            let raw = archive.by_index_raw(i)?;
            let is_utf8 = (raw.flags().as_u16() & 0x0800) != 0;
            decode_zip_name(raw.name_raw(), is_utf8, encoding)
        };
        if let Some(p) = progress {
            p.set_current_entry(&name);
        }

        let mut entry = if let Some(pwd) = password {
            archive
                .by_index_decrypt(i, pwd.as_bytes())
                .map_err(|_| EngineError::PasswordRequired)?
        } else {
            archive.by_index(i)?
        };
        if !entry.is_dir() {
            copy_with_progress(&mut entry, &mut sink, progress, IO_BUFFER_SIZE)?;
        }
        verified_count += 1;
        if let Some(p) = progress {
            p.inc_entries();
        }
    }

    Ok(verified_count)
}

pub fn read_zip_entry(
    file: File,
    entry_path: &str,
    password: Option<&str>,
    max_bytes: usize,
) -> EngineResult<Vec<u8>> {
    let reader = BufReader::with_capacity(IO_BUFFER_SIZE, file);
    let mut archive = ZipArchive::new(reader)?;
    let mut entry = if let Some(pwd) = password {
        archive
            .by_name_decrypt(entry_path, pwd.as_bytes())
            .map_err(|_| EngineError::PasswordRequired)?
    } else {
        archive.by_name(entry_path)?
    };

    let cap = (entry.size() as usize).min(max_bytes);
    let mut out = Vec::with_capacity(cap);
    let mut limited = (&mut entry).take(max_bytes as u64);
    limited.read_to_end(&mut out)?;
    Ok(out)
}

pub fn create_zip(
    output_fd: Option<i32>,
    output_path: &str,
    source_paths: &[String],
    config: &CompressionConfig,
    progress: Option<&OperationProgress>,
) -> EngineResult<()> {
    let mut total_bytes = 0u64;
    let mut total_entries = 0u32;
    let mut items: Vec<(std::path::PathBuf, String, bool)> = Vec::new();

    for src in source_paths {
        let src_path = Path::new(src);
        if !src_path.exists() {
            continue;
        }
        let base_parent = src_path.parent().unwrap_or_else(|| Path::new(""));
        if src_path.is_dir() {
            for ent in WalkDir::new(src_path).into_iter().filter_map(|e| e.ok()) {
                let p = ent.path().to_path_buf();
                let rel = p
                    .strip_prefix(base_parent)
                    .unwrap_or(&p)
                    .to_string_lossy()
                    .replace('\\', "/");
                let is_dir = ent.file_type().is_dir();
                if !is_dir {
                    total_bytes += ent.metadata().map(|m| m.len()).unwrap_or(0);
                }
                total_entries += 1;
                items.push((p, rel, is_dir));
            }
        } else {
            let name = src_path
                .file_name()
                .map(|n| n.to_string_lossy().to_string())
                .unwrap_or_else(|| "file".to_string());
            total_bytes += src_path.metadata().map(|m| m.len()).unwrap_or(0);
            total_entries += 1;
            items.push((src_path.to_path_buf(), name, false));
        }
    }

    if let Some(p) = progress {
        p.set_total_bytes(total_bytes);
        p.set_total_entries(total_entries);
    }

    let method = match config.method.to_ascii_uppercase().as_str() {
        "STORE" | "STORED" => CompressionMethod::Stored,
        "BZIP2" => CompressionMethod::Bzip2,
        "ZSTD" => CompressionMethod::Zstd,
        "LZMA" => CompressionMethod::Lzma,
        "XZ" => CompressionMethod::Xz,
        _ => CompressionMethod::Deflated,
    };

    let compression_level = match config.level {
        0 => None,
        1..=3 => Some(1),
        4..=6 => Some(6),
        _ => Some(9),
    };

    // If split volumes requested, write to a temporary zip then stream-split into .001, .002...
    let split_temp_path = if config.split_size_bytes > 0 {
        Some(format!("{output_path}.tmp_split"))
    } else {
        None
    };

    let out_file: File = if let Some(ref tmp) = split_temp_path {
        File::create(tmp)?
    } else if let Some(fd) = output_fd {
        unsafe { crate::engine::file_from_raw_fd(fd)? }
    } else {
        File::create(output_path)?
    };

    let buf_writer = BufWriter::with_capacity(config.buffer_size.max(IO_BUFFER_SIZE), out_file);
    let mut zip = ZipWriter::new(buf_writer);

    for (abs_path, rel_name, is_dir) in items {
        if let Some(p) = progress {
            p.check_pause_or_cancel().map_err(|_| EngineError::Cancelled)?;
            p.set_current_entry(&rel_name);
        }

        let mut opts = SimpleFileOptions::default()
            .compression_method(if config.level == 0 {
                CompressionMethod::Stored
            } else {
                method
            })
            .compression_level(compression_level)
            .large_file(true);

        if let Some(ref pwd) = config.password {
            if !pwd.is_empty() {
                opts = opts.with_aes_encryption(AesMode::Aes256, pwd);
            }
        }

        if is_dir {
            let dir_name = if rel_name.ends_with('/') {
                rel_name
            } else {
                format!("{rel_name}/")
            };
            zip.add_directory(dir_name, opts)?;
        } else {
            zip.start_file(&rel_name, opts)?;
            let src_file = File::open(&abs_path)?;
            let mut reader = BufReader::with_capacity(IO_BUFFER_SIZE, src_file);
            copy_with_progress(&mut reader, &mut zip, progress, config.buffer_size)
                .map_err(|e| {
                    if e.kind() == io::ErrorKind::Interrupted {
                        EngineError::Cancelled
                    } else {
                        EngineError::Io(e)
                    }
                })?;
        }

        if let Some(p) = progress {
            p.inc_entries();
        }
    }

    let mut finished_writer = zip.finish()?;
    finished_writer.flush()?;

    if let Some(tmp_path) = split_temp_path {
        let mut src = File::open(&tmp_path)?;
        src.seek(SeekFrom::Start(0))?;
        let mut split_writer = SplitVolumeWriter::new(
            Path::new(output_path).to_path_buf(),
            config.split_size_bytes,
            config.buffer_size,
        )?;
        copy_with_progress(&mut src, &mut split_writer, None, config.buffer_size)?;
        split_writer.flush()?;
        let _ = std::fs::remove_file(tmp_path);
    }

    Ok(())
}

/// Deletes entries from an existing ZIP file by streaming surviving entries raw (zero recompression)
/// into a temporary sibling file and replacing the target.
pub fn modify_zip_entries(
    archive_path: &str,
    delete_paths: &[String],
    add_files: &[(String, String)], // (abs_source_path, archive_entry_path)
    password: Option<&str>,
    progress: Option<&OperationProgress>,
) -> EngineResult<()> {
    let delete_set: HashSet<&str> = delete_paths.iter().map(|s| s.as_str()).collect();
    let src_file = File::open(archive_path)?;
    let mut src_zip = ZipArchive::new(BufReader::with_capacity(IO_BUFFER_SIZE, src_file))?;

    let tmp_path = format!("{archive_path}.tmp_edit");
    let tmp_file = File::create(&tmp_path)?;
    let mut dst_zip = ZipWriter::new(BufWriter::with_capacity(IO_BUFFER_SIZE, tmp_file));

    let total_entries = src_zip.len() + add_files.len();
    if let Some(p) = progress {
        p.set_total_entries(total_entries as u32);
    }

    for i in 0..src_zip.len() {
        if let Some(p) = progress {
            p.check_pause_or_cancel().map_err(|_| EngineError::Cancelled)?;
        }
        let entry = src_zip.by_index_raw(i)?;
        let name = entry
            .name()
            .map(|c| c.into_owned())
            .unwrap_or_else(|_| String::from_utf8_lossy(entry.name_raw()).into_owned());
        let should_delete = delete_set
            .iter()
            .any(|del| name == *del || name.starts_with(&format!("{}/", del.trim_end_matches('/'))));
        if !should_delete {
            dst_zip.raw_copy_file(entry)?;
        }
        if let Some(p) = progress {
            p.set_current_entry(&name);
            p.inc_entries();
        }
    }

    for (abs_path, entry_name) in add_files {
        if let Some(p) = progress {
            p.check_pause_or_cancel().map_err(|_| EngineError::Cancelled)?;
            p.set_current_entry(entry_name);
        }
        let mut opts = SimpleFileOptions::default()
            .compression_method(CompressionMethod::Deflated)
            .large_file(true);
        if let Some(pwd) = password {
            if !pwd.is_empty() {
                opts = opts.with_aes_encryption(AesMode::Aes256, pwd);
            }
        }
        let p = Path::new(abs_path);
        if p.is_dir() {
            let dir_name = if entry_name.ends_with('/') {
                entry_name.clone()
            } else {
                format!("{entry_name}/")
            };
            dst_zip.add_directory(dir_name, opts)?;
        } else {
            dst_zip.start_file(entry_name, opts)?;
            let mut reader = BufReader::with_capacity(IO_BUFFER_SIZE, File::open(p)?);
            copy_with_progress(&mut reader, &mut dst_zip, progress, IO_BUFFER_SIZE)?;
        }
        if let Some(p) = progress {
            p.inc_entries();
        }
    }

    dst_zip.finish()?.flush()?;
    std::fs::rename(&tmp_path, archive_path)?;
    if let Some(p) = progress {
        p.mark_completed();
    }
    Ok(())
}
