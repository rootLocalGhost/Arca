use std::collections::HashSet;
use std::fs::File;
use std::io::{self, BufReader, BufWriter, Read, Seek, SeekFrom, Write};
use std::path::{Path, PathBuf};

use sevenz_rust2::encoder_options::{AesEncoderOptions, Lzma2Options, LzmaOptions};
use sevenz_rust2::{
    ArchiveEntry, ArchiveReader, ArchiveWriter, EncoderConfiguration, NtTime, Password, SourceReader,
};
use walkdir::WalkDir;

use crate::engine::{
    sanitize_extract_path, ArchiveEntryInfo, CompressionConfig, EngineError, EngineResult,
    SplitVolumeWriter,
};
use crate::progress::{copy_with_progress, OperationProgress, IO_BUFFER_SIZE};

fn make_password(pwd: Option<&str>) -> Password {
    match pwd {
        Some(p) if !p.is_empty() => Password::from(p),
        _ => Password::empty(),
    }
}

fn nt_time_to_unix_secs(nt: NtTime, has_date: bool) -> i64 {
    if !has_date {
        return 0;
    }
    let ticks = u64::from(nt);
    let epoch = u64::from(NtTime::UNIX_EPOCH);
    if ticks >= epoch {
        ((ticks - epoch) / 10_000_000) as i64
    } else {
        0
    }
}

pub fn list_7z(file: File, password: Option<&str>) -> EngineResult<Vec<ArchiveEntryInfo>> {
    let reader = BufReader::with_capacity(IO_BUFFER_SIZE, file);
    let archive = ArchiveReader::new(reader, make_password(password))
        .map_err(|e| EngineError::Archive(e.to_string()))?;

    let inner = archive.archive();
    let mut entries = Vec::with_capacity(inner.files.len());
    for (idx, entry) in inner.files.iter().enumerate() {
        let path = entry.name().to_string();
        let trimmed = path.trim_end_matches('/');
        let name = trimmed.rsplit('/').next().unwrap_or(trimmed).to_string();
        entries.push(ArchiveEntryInfo {
            path,
            name,
            is_dir: entry.is_directory(),
            size: entry.size(),
            compressed_size: entry.compressed_size,
            crc32: entry.crc as u32,
            modified_secs: nt_time_to_unix_secs(
                entry.last_modified_date(),
                entry.has_last_modified_date,
            ),
            is_encrypted: inner.is_file_encrypted(idx),
            method: "LZMA2".to_string(),
        });
    }

    Ok(entries)
}

pub fn extract_7z(
    file: File,
    dest_root: &Path,
    selected_entries: Option<&[String]>,
    password: Option<&str>,
    overwrite: bool,
    progress: Option<&OperationProgress>,
) -> EngineResult<()> {
    let reader = BufReader::with_capacity(IO_BUFFER_SIZE, file);
    let mut archive = ArchiveReader::new(reader, make_password(password))
        .map_err(|e| EngineError::Archive(e.to_string()))?;

    let filter_set: Option<HashSet<String>> =
        selected_entries.map(|s| s.iter().cloned().collect());

    let mut total_bytes = 0u64;
    let mut total_entries = 0u32;
    for ent in &archive.archive().files {
        let include = match &filter_set {
            None => true,
            Some(set) => set.iter().any(|p| {
                ent.name() == p || ent.name().starts_with(&format!("{}/", p.trim_end_matches('/')))
            }),
        };
        if include {
            total_bytes += ent.size();
            total_entries += 1;
        }
    }
    if let Some(p) = progress {
        p.set_total_bytes(total_bytes);
        p.set_total_entries(total_entries);
    }

    archive
        .for_each_entries(|entry, reader| {
            if let Some(p) = progress {
                if p.check_pause_or_cancel().is_err() {
                    return Ok(false);
                }
            }

            let entry_name = entry.name();
            let include = match &filter_set {
                None => true,
                Some(set) => set.iter().any(|p| {
                    entry_name == p
                        || entry_name.starts_with(&format!("{}/", p.trim_end_matches('/')))
                }),
            };

            if !include {
                // Drain skipped entry cleanly
                let _ = io::copy(reader, &mut io::sink());
                return Ok(true);
            }

            if let Some(p) = progress {
                p.set_current_entry(entry_name);
            }

            if let Some(out_path) = sanitize_extract_path(dest_root, entry_name) {
                if entry.is_directory() {
                    std::fs::create_dir_all(&out_path)?;
                } else {
                    if let Some(parent) = out_path.parent() {
                        std::fs::create_dir_all(parent)?;
                    }
                    if out_path.exists() && !overwrite {
                        let _ = io::copy(reader, &mut io::sink());
                        if let Some(p) = progress {
                            p.add_bytes(entry.size());
                            p.inc_entries();
                        }
                        return Ok(true);
                    }
                    let out_file = File::create(&out_path)?;
                    let mut writer = BufWriter::with_capacity(IO_BUFFER_SIZE, out_file);
                    copy_with_progress(reader, &mut writer, progress, IO_BUFFER_SIZE)?;
                    writer.flush()?;
                }
            } else {
                let _ = io::copy(reader, &mut io::sink());
            }

            if let Some(p) = progress {
                p.inc_entries();
            }
            Ok(true)
        })
        .map_err(|e| EngineError::Archive(e.to_string()))?;

    if let Some(p) = progress {
        if p.cancel_requested.load(std::sync::atomic::Ordering::Acquire) {
            return Err(EngineError::Cancelled);
        }
    }

    Ok(())
}

pub fn test_7z(
    file: File,
    password: Option<&str>,
    progress: Option<&OperationProgress>,
) -> EngineResult<u64> {
    let reader = BufReader::with_capacity(IO_BUFFER_SIZE, file);
    let mut archive = ArchiveReader::new(reader, make_password(password))
        .map_err(|e| EngineError::Archive(e.to_string()))?;

    let total_bytes: u64 = archive.archive().files.iter().map(|f| f.size()).sum();
    if let Some(p) = progress {
        p.set_total_bytes(total_bytes);
        p.set_total_entries(archive.archive().files.len() as u32);
    }

    let mut verified = 0u64;
    let mut sink = io::sink();
    archive
        .for_each_entries(|entry, reader| {
            if let Some(p) = progress {
                if p.check_pause_or_cancel().is_err() {
                    return Ok(false);
                }
                p.set_current_entry(entry.name());
            }
            if !entry.is_directory() {
                copy_with_progress(reader, &mut sink, progress, IO_BUFFER_SIZE)?;
            }
            verified += 1;
            if let Some(p) = progress {
                p.inc_entries();
            }
            Ok(true)
        })
        .map_err(|e| EngineError::Archive(e.to_string()))?;

    Ok(verified)
}

pub fn read_7z_entry(
    file: File,
    entry_path: &str,
    password: Option<&str>,
    max_bytes: usize,
) -> EngineResult<Vec<u8>> {
    let reader = BufReader::with_capacity(IO_BUFFER_SIZE, file);
    let mut archive = ArchiveReader::new(reader, make_password(password))
        .map_err(|e| EngineError::Archive(e.to_string()))?;

    let mut result = Vec::new();
    let mut found = false;
    archive
        .for_each_entries(|entry, reader| {
            if entry.name() == entry_path {
                let mut limited = reader.take(max_bytes as u64);
                limited.read_to_end(&mut result)?;
                found = true;
                return Ok(false);
            }
            io::copy(reader, &mut io::sink())?;
            Ok(true)
        })
        .map_err(|e| EngineError::Archive(e.to_string()))?;

    if !found {
        return Err(EngineError::Archive(format!("Entry not found: {entry_path}")));
    }
    Ok(result)
}

struct ProgressLazyFileReader<'a> {
    path: PathBuf,
    entry_name: String,
    reader: Option<BufReader<File>>,
    progress: Option<&'a OperationProgress>,
}

impl<'a> ProgressLazyFileReader<'a> {
    fn new(path: PathBuf, entry_name: String, progress: Option<&'a OperationProgress>) -> Self {
        Self {
            path,
            entry_name,
            reader: None,
            progress,
        }
    }
}

impl Read for ProgressLazyFileReader<'_> {
    fn read(&mut self, buf: &mut [u8]) -> io::Result<usize> {
        if let Some(p) = self.progress {
            p.check_pause_or_cancel()?;
            p.set_current_entry(&self.entry_name);
        }
        if self.reader.is_none() {
            let file = File::open(&self.path)?;
            self.reader = Some(BufReader::with_capacity(IO_BUFFER_SIZE, file));
        }
        let n = self.reader.as_mut().unwrap().read(buf)?;
        if n > 0 {
            if let Some(p) = self.progress {
                p.add_bytes(n as u64);
            }
        } else {
            self.reader = None;
            if let Some(p) = self.progress {
                p.inc_entries();
            }
        }
        Ok(n)
    }
}

pub fn create_7z(
    output_fd: Option<i32>,
    output_path: &str,
    source_paths: &[String],
    config: &CompressionConfig,
    progress: Option<&OperationProgress>,
) -> EngineResult<()> {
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

    let writer = BufWriter::with_capacity(config.buffer_size.max(IO_BUFFER_SIZE), out_file);
    let mut sz = ArchiveWriter::new(writer).map_err(|e| EngineError::Archive(e.to_string()))?;

    let mut methods: Vec<EncoderConfiguration> = Vec::new();
    if let Some(ref pwd) = config.password {
        if !pwd.is_empty() {
            methods.push(AesEncoderOptions::new(Password::from(pwd.as_str())).into());
            sz.set_encrypt_header(config.encrypt_headers);
        }
    }

    let level = config.level.clamp(0, 9);
    match config.method.to_ascii_uppercase().as_str() {
        "LZMA" => {
            methods.push(LzmaOptions::from_level(level).into());
        }
        "STORE" => {
            methods.push(Lzma2Options::from_level(0).into());
        }
        _ => {
            let opts = if config.threads > 1 {
                Lzma2Options::from_level_mt(level, config.threads.min(8), 4 * 1024 * 1024)
            } else {
                Lzma2Options::from_level(level)
            };
            methods.push(opts.into());
        }
    }
    sz.set_content_methods(methods);

    let mut total_bytes = 0u64;
    let mut total_entries = 0u32;
    let mut items: Vec<(PathBuf, String, bool)> = Vec::new();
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

    if config.solid {
        const MAX_SOLID_BLOCK_BYTES: u64 = 512 * 1024 * 1024;
        let mut solid_entries: Vec<ArchiveEntry> = Vec::new();
        let mut solid_readers: Vec<SourceReader<ProgressLazyFileReader<'_>>> = Vec::new();
        let mut block_bytes = 0u64;

        for (abs_path, rel_name, is_dir) in items {
            if let Some(p) = progress {
                p.check_pause_or_cancel().map_err(|_| EngineError::Cancelled)?;
            }
            if is_dir {
                let entry = ArchiveEntry::new_directory(&rel_name);
                sz.push_archive_entry::<File>(entry, None)
                    .map_err(|e| EngineError::Archive(e.to_string()))?;
                if let Some(p) = progress {
                    p.inc_entries();
                }
                continue;
            }
            let meta_size = abs_path.metadata().map(|m| m.len()).unwrap_or(0);
            if block_bytes + meta_size > MAX_SOLID_BLOCK_BYTES && !solid_entries.is_empty() {
                sz.push_archive_entries(solid_entries, solid_readers)
                    .map_err(|e| EngineError::Archive(e.to_string()))?;
                solid_entries = Vec::new();
                solid_readers = Vec::new();
                block_bytes = 0;
            }
            let mut entry = ArchiveEntry::from_path(&abs_path, rel_name.clone());
            entry.size = meta_size;
            solid_entries.push(entry);
            solid_readers.push(SourceReader::new(ProgressLazyFileReader::new(
                abs_path, rel_name, progress,
            )));
            block_bytes += meta_size;
        }
        if !solid_entries.is_empty() {
            sz.push_archive_entries(solid_entries, solid_readers)
                .map_err(|e| EngineError::Archive(e.to_string()))?;
        }
    } else {
        for (abs_path, rel_name, is_dir) in items {
            if let Some(p) = progress {
                p.check_pause_or_cancel().map_err(|_| EngineError::Cancelled)?;
                p.set_current_entry(&rel_name);
            }

            if is_dir {
                let entry = ArchiveEntry::new_directory(&rel_name);
                sz.push_archive_entry::<File>(entry, None)
                    .map_err(|e| EngineError::Archive(e.to_string()))?;
                if let Some(p) = progress {
                    p.inc_entries();
                }
            } else {
                let meta_size = abs_path.metadata().map(|m| m.len()).unwrap_or(0);
                let mut entry = ArchiveEntry::from_path(&abs_path, rel_name.clone());
                entry.size = meta_size;
                let reader = ProgressLazyFileReader::new(abs_path, rel_name, progress);
                sz.push_archive_entry(entry, Some(reader))
                    .map_err(|e| EngineError::Archive(e.to_string()))?;
            }
        }
    }

    let mut finished = sz.finish().map_err(|e| EngineError::Archive(e.to_string()))?;
    finished.flush()?;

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

/// Modifies a 7z archive by deleting specified entries and/or adding new files.
pub fn modify_7z_entries(
    archive_path: &str,
    delete_paths: &[String],
    add_files: &[(String, String)],
    password: Option<&str>,
    progress: Option<&OperationProgress>,
) -> EngineResult<()> {
    let delete_set: HashSet<String> = delete_paths.iter().cloned().collect();
    let src_file = File::open(archive_path)?;
    let mut reader = ArchiveReader::new(
        BufReader::with_capacity(IO_BUFFER_SIZE, src_file),
        make_password(password),
    )
    .map_err(|e| EngineError::Archive(e.to_string()))?;

    let tmp_path = format!("{archive_path}.tmp_edit");
    let mut writer = ArchiveWriter::new(BufWriter::with_capacity(
        IO_BUFFER_SIZE,
        File::create(&tmp_path)?,
    ))
    .map_err(|e| EngineError::Archive(e.to_string()))?;

    if let Some(pwd) = password {
        if !pwd.is_empty() {
            writer.set_content_methods(vec![
                AesEncoderOptions::new(Password::from(pwd)).into(),
                Lzma2Options::from_level(5).into(),
            ]);
        }
    }

    // Extract surviving entries into a temporary staging dir and re-pack cleanly
    let stage_dir = format!("{archive_path}.stage_dir");
    std::fs::create_dir_all(&stage_dir)?;
    let mut staged_items: Vec<(String, std::path::PathBuf, bool)> = Vec::new();

    reader
        .for_each_entries(|entry, r| {
            let name = entry.name().to_string();
            let should_delete = delete_set.iter().any(|d| {
                name == *d || name.starts_with(&format!("{}/", d.trim_end_matches('/')))
            });
            if should_delete {
                let _ = io::copy(r, &mut io::sink());
                return Ok(true);
            }
            if let Some(out) = sanitize_extract_path(Path::new(&stage_dir), &name) {
                if entry.is_directory() {
                    std::fs::create_dir_all(&out)?;
                    staged_items.push((name, out, true));
                } else {
                    if let Some(parent) = out.parent() {
                        std::fs::create_dir_all(parent)?;
                    }
                    let mut w = BufWriter::with_capacity(IO_BUFFER_SIZE, File::create(&out)?);
                    io::copy(r, &mut w)?;
                    w.flush()?;
                    staged_items.push((name, out, false));
                }
            } else {
                let _ = io::copy(r, &mut io::sink());
            }
            Ok(true)
        })
        .map_err(|e| EngineError::Archive(e.to_string()))?;

    for (entry_name, abs_path, is_dir) in staged_items {
        if is_dir {
            writer
                .push_archive_entry::<File>(ArchiveEntry::new_directory(&entry_name), None)
                .map_err(|e| EngineError::Archive(e.to_string()))?;
        } else {
            let f = File::open(&abs_path)?;
            let mut ent = ArchiveEntry::new_file(&entry_name);
            ent.size = f.metadata().map(|m| m.len()).unwrap_or(0);
            writer
                .push_archive_entry(ent, Some(BufReader::with_capacity(IO_BUFFER_SIZE, f)))
                .map_err(|e| EngineError::Archive(e.to_string()))?;
        }
    }

    for (abs_path, entry_name) in add_files {
        let p = Path::new(abs_path);
        if p.is_dir() {
            writer
                .push_archive_entry::<File>(ArchiveEntry::new_directory(entry_name), None)
                .map_err(|e| EngineError::Archive(e.to_string()))?;
        } else if p.is_file() {
            let f = File::open(p)?;
            let mut ent = ArchiveEntry::new_file(entry_name);
            ent.size = f.metadata().map(|m| m.len()).unwrap_or(0);
            writer
                .push_archive_entry(ent, Some(BufReader::with_capacity(IO_BUFFER_SIZE, f)))
                .map_err(|e| EngineError::Archive(e.to_string()))?;
        }
    }

    writer
        .finish()
        .map_err(|e| EngineError::Archive(e.to_string()))?
        .flush()?;
    let _ = std::fs::remove_dir_all(&stage_dir);
    std::fs::rename(&tmp_path, archive_path)?;
    if let Some(p) = progress {
        p.mark_completed();
    }
    Ok(())
}
