use std::collections::HashSet;
use std::fs::File;
use std::io::{self, BufReader, BufWriter, Read, Write};
use std::path::Path;

use bzip2::read::BzDecoder;
use bzip2::write::BzEncoder;
use flate2::read::GzDecoder;
use flate2::write::GzEncoder;
use liblzma::read::XzDecoder;
use liblzma::write::XzEncoder;
use walkdir::WalkDir;

use crate::engine::{
    sanitize_extract_path, ArchiveEntryInfo, ArchiveFormat, CompressionConfig, EngineError,
    EngineResult,
};
use crate::progress::{copy_with_progress, OperationProgress, IO_BUFFER_SIZE};

fn open_decompressor<'a>(
    file: File,
    fmt: ArchiveFormat,
) -> EngineResult<Box<dyn Read + 'a>> {
    let reader = BufReader::with_capacity(IO_BUFFER_SIZE, file);
    match fmt {
        ArchiveFormat::Tar => Ok(Box::new(reader)),
        ArchiveFormat::TarGz | ArchiveFormat::Gz => Ok(Box::new(GzDecoder::new(reader))),
        ArchiveFormat::TarBz2 | ArchiveFormat::Bz2 => Ok(Box::new(BzDecoder::new(reader))),
        ArchiveFormat::TarXz | ArchiveFormat::Xz => Ok(Box::new(XzDecoder::new(reader))),
        ArchiveFormat::TarZst | ArchiveFormat::Zst => {
            let dec = zstd::stream::read::Decoder::with_buffer(reader)?;
            Ok(Box::new(dec))
        }
        _ => Err(EngineError::UnsupportedFormat(fmt.as_str().to_string())),
    }
}

fn is_single_compressed(fmt: ArchiveFormat) -> bool {
    matches!(
        fmt,
        ArchiveFormat::Gz | ArchiveFormat::Bz2 | ArchiveFormat::Xz | ArchiveFormat::Zst
    )
}

fn single_inner_name(hint_name: &str) -> String {
    let file_name = Path::new(hint_name)
        .file_name()
        .map(|s| s.to_string_lossy().to_string())
        .unwrap_or_else(|| "payload".to_string());
    for ext in [".gz", ".bz2", ".xz", ".zst"] {
        if let Some(stripped) = file_name.strip_suffix(ext) {
            if !stripped.is_empty() {
                return stripped.to_string();
            }
        }
    }
    format!("{file_name}.out")
}

pub fn list_tar_or_single(
    file: File,
    fmt: ArchiveFormat,
    hint_name: &str,
) -> EngineResult<Vec<ArchiveEntryInfo>> {
    if is_single_compressed(fmt) {
        let compressed_size = file.metadata().map(|m| m.len()).unwrap_or(0);
        let name = single_inner_name(hint_name);
        return Ok(vec![ArchiveEntryInfo {
            path: name.clone(),
            name,
            is_dir: false,
            size: compressed_size,
            compressed_size,
            crc32: 0,
            modified_secs: 0,
            is_encrypted: false,
            method: fmt.as_str().to_string(),
        }]);
    }

    let stream = open_decompressor(file, fmt)?;
    let mut archive = tar::Archive::new(stream);
    let mut entries = Vec::new();
    for entry_res in archive.entries()? {
        let entry = entry_res?;
        let header = entry.header();
        let path_cow = entry.path()?;
        let path = path_cow.to_string_lossy().to_string();
        let trimmed = path.trim_end_matches('/');
        let name = trimmed.rsplit('/').next().unwrap_or(trimmed).to_string();
        let is_dir = header.entry_type().is_dir();
        let size = header.size().unwrap_or(0);
        let mtime = header.mtime().unwrap_or(0) as i64;
        entries.push(ArchiveEntryInfo {
            path,
            name,
            is_dir,
            size,
            compressed_size: size,
            crc32: 0,
            modified_secs: mtime,
            is_encrypted: false,
            method: fmt.as_str().to_string(),
        });
    }
    Ok(entries)
}

pub fn extract_tar_or_single(
    file: File,
    fmt: ArchiveFormat,
    hint_name: &str,
    dest_root: &Path,
    selected_entries: Option<&[String]>,
    overwrite: bool,
    progress: Option<&OperationProgress>,
) -> EngineResult<()> {
    let total_file_len = file.metadata().map(|m| m.len()).unwrap_or(0);
    if is_single_compressed(fmt) {
        let inner_name = single_inner_name(hint_name);
        if let Some(p) = progress {
            p.set_total_bytes(total_file_len);
            p.set_total_entries(1);
            p.set_current_entry(&inner_name);
        }
        let mut stream = open_decompressor(file, fmt)?;
        let out_path = dest_root.join(&inner_name);
        if out_path.exists() && !overwrite {
            return Ok(());
        }
        let mut writer = BufWriter::with_capacity(IO_BUFFER_SIZE, File::create(out_path)?);
        copy_with_progress(&mut stream, &mut writer, progress, IO_BUFFER_SIZE)?;
        writer.flush()?;
        if let Some(p) = progress {
            p.inc_entries();
        }
        return Ok(());
    }

    if let Some(p) = progress {
        p.set_total_bytes(total_file_len);
    }

    let filter_set: Option<HashSet<&str>> =
        selected_entries.map(|s| s.iter().map(|v| v.as_str()).collect());
    let stream = open_decompressor(file, fmt)?;
    let mut archive = tar::Archive::new(stream);

    for entry_res in archive.entries()? {
        if let Some(p) = progress {
            p.check_pause_or_cancel().map_err(|_| EngineError::Cancelled)?;
        }
        let mut entry = entry_res?;
        let path_str = entry.path()?.to_string_lossy().to_string();
        let include = match &filter_set {
            None => true,
            Some(set) => set.iter().any(|p| {
                path_str == *p || path_str.starts_with(&format!("{}/", p.trim_end_matches('/')))
            }),
        };
        if !include {
            continue;
        }
        if let Some(p) = progress {
            p.set_current_entry(&path_str);
        }
        let Some(out_path) = sanitize_extract_path(dest_root, &path_str) else {
            continue;
        };
        if entry.header().entry_type().is_dir() {
            std::fs::create_dir_all(&out_path)?;
        } else if entry.header().entry_type().is_file() {
            if let Some(parent) = out_path.parent() {
                std::fs::create_dir_all(parent)?;
            }
            if out_path.exists() && !overwrite {
                continue;
            }
            let mut writer = BufWriter::with_capacity(IO_BUFFER_SIZE, File::create(&out_path)?);
            copy_with_progress(&mut entry, &mut writer, progress, IO_BUFFER_SIZE)?;
            writer.flush()?;
        } else {
            // Skip symlinks, hardlinks, FIFOs, and device nodes for extraction safety
            continue;
        }
        if let Some(p) = progress {
            p.inc_entries();
        }
    }

    Ok(())
}

pub fn test_tar_or_single(
    file: File,
    fmt: ArchiveFormat,
    progress: Option<&OperationProgress>,
) -> EngineResult<u64> {
    let total_file_len = file.metadata().map(|m| m.len()).unwrap_or(0);
    if let Some(p) = progress {
        p.set_total_bytes(total_file_len);
    }
    let mut sink = io::sink();
    if is_single_compressed(fmt) {
        let mut stream = open_decompressor(file, fmt)?;
        copy_with_progress(&mut stream, &mut sink, progress, IO_BUFFER_SIZE)?;
        return Ok(1);
    }
    let stream = open_decompressor(file, fmt)?;
    let mut archive = tar::Archive::new(stream);
    let mut count = 0u64;
    for entry_res in archive.entries()? {
        if let Some(p) = progress {
            p.check_pause_or_cancel().map_err(|_| EngineError::Cancelled)?;
        }
        let mut entry = entry_res?;
        let path_str = entry.path()?.to_string_lossy().to_string();
        if let Some(p) = progress {
            p.set_current_entry(&path_str);
        }
        copy_with_progress(&mut entry, &mut sink, progress, IO_BUFFER_SIZE)?;
        count += 1;
        if let Some(p) = progress {
            p.inc_entries();
        }
    }
    Ok(count)
}

pub fn read_tar_entry(
    file: File,
    fmt: ArchiveFormat,
    hint_name: &str,
    entry_path: &str,
    max_bytes: usize,
) -> EngineResult<Vec<u8>> {
    if is_single_compressed(fmt) {
        let mut stream = open_decompressor(file, fmt)?;
        let mut out = Vec::new();
        (&mut stream).take(max_bytes as u64).read_to_end(&mut out)?;
        return Ok(out);
    }
    let _ = hint_name;
    let stream = open_decompressor(file, fmt)?;
    let mut archive = tar::Archive::new(stream);
    for entry_res in archive.entries()? {
        let mut entry = entry_res?;
        let path_str = entry.path()?.to_string_lossy().to_string();
        if path_str == entry_path || path_str.trim_start_matches("./") == entry_path.trim_start_matches("./") {
            let mut out = Vec::new();
            (&mut entry).take(max_bytes as u64).read_to_end(&mut out)?;
            return Ok(out);
        }
    }
    Err(EngineError::Archive(format!("Entry not found: {entry_path}")))
}

pub fn create_tar_or_single(
    output_fd: Option<i32>,
    output_path: &str,
    source_paths: &[String],
    config: &CompressionConfig,
    progress: Option<&OperationProgress>,
) -> EngineResult<()> {
    let out_file: File = if let Some(fd) = output_fd {
        unsafe { crate::engine::file_from_raw_fd(fd)? }
    } else {
        File::create(output_path)?
    };
    let buf_writer = BufWriter::with_capacity(config.buffer_size.max(IO_BUFFER_SIZE), out_file);
    let level = config.level.clamp(1, 9);

    if is_single_compressed(config.format) {
        let Some(first) = source_paths.first() else {
            return Err(EngineError::Archive("No input file specified".into()));
        };
        let src_file = File::open(first)?;
        let meta_size = src_file.metadata().map(|m| m.len()).unwrap_or(0);
        if let Some(p) = progress {
            p.set_total_bytes(meta_size);
            p.set_total_entries(1);
            p.set_current_entry(first);
        }
        let mut reader = BufReader::with_capacity(IO_BUFFER_SIZE, src_file);
        match config.format {
            ArchiveFormat::Gz => {
                let mut enc = GzEncoder::new(buf_writer, flate2::Compression::new(level));
                copy_with_progress(&mut reader, &mut enc, progress, config.buffer_size)?;
                enc.finish()?.flush()?;
            }
            ArchiveFormat::Bz2 => {
                let mut enc = BzEncoder::new(buf_writer, bzip2::Compression::new(level));
                copy_with_progress(&mut reader, &mut enc, progress, config.buffer_size)?;
                enc.finish()?.flush()?;
            }
            ArchiveFormat::Xz => {
                let mut enc = XzEncoder::new(buf_writer, level);
                copy_with_progress(&mut reader, &mut enc, progress, config.buffer_size)?;
                enc.finish()?.flush()?;
            }
            ArchiveFormat::Zst => {
                let z_level = (level as i32) * 2;
                let mut enc = zstd::stream::write::Encoder::new(buf_writer, z_level)?;
                if config.threads > 1 {
                    let _ = enc.multithread(config.threads.min(8));
                }
                copy_with_progress(&mut reader, &mut enc, progress, config.buffer_size)?;
                enc.finish()?.flush()?;
            }
            _ => unreachable!(),
        }
        if let Some(p) = progress {
            p.inc_entries();
        }
        return Ok(());
    }

    // Collect items for TAR stream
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

    fn write_tar_items<W: Write>(
        builder: &mut tar::Builder<W>,
        items: &[(std::path::PathBuf, String, bool)],
        progress: Option<&OperationProgress>,
    ) -> EngineResult<()> {
        for (abs_path, rel_name, is_dir) in items {
            if let Some(p) = progress {
                p.check_pause_or_cancel().map_err(|_| EngineError::Cancelled)?;
                p.set_current_entry(rel_name);
            }
            if *is_dir {
                builder.append_dir(rel_name, abs_path)?;
            } else {
                let mut f = File::open(abs_path)?;
                let meta = f.metadata()?;
                builder.append_file(rel_name, &mut f)?;
                if let Some(p) = progress {
                    p.add_bytes(meta.len());
                }
            }
            if let Some(p) = progress {
                p.inc_entries();
            }
        }
        Ok(())
    }

    match config.format {
        ArchiveFormat::Tar => {
            let mut builder = tar::Builder::new(buf_writer);
            write_tar_items(&mut builder, &items, progress)?;
            builder.into_inner()?.flush()?;
        }
        ArchiveFormat::TarGz => {
            let enc = GzEncoder::new(buf_writer, flate2::Compression::new(level));
            let mut builder = tar::Builder::new(enc);
            write_tar_items(&mut builder, &items, progress)?;
            let enc = builder.into_inner()?;
            enc.finish()?.flush()?;
        }
        ArchiveFormat::TarBz2 => {
            let enc = BzEncoder::new(buf_writer, bzip2::Compression::new(level));
            let mut builder = tar::Builder::new(enc);
            write_tar_items(&mut builder, &items, progress)?;
            let enc = builder.into_inner()?;
            enc.finish()?.flush()?;
        }
        ArchiveFormat::TarXz => {
            let enc = XzEncoder::new(buf_writer, level);
            let mut builder = tar::Builder::new(enc);
            write_tar_items(&mut builder, &items, progress)?;
            let enc = builder.into_inner()?;
            enc.finish()?.flush()?;
        }
        ArchiveFormat::TarZst => {
            let z_level = (level as i32) * 2;
            let mut enc = zstd::stream::write::Encoder::new(buf_writer, z_level)?;
            if config.threads > 1 {
                let _ = enc.multithread(config.threads.min(8));
            }
            let mut builder = tar::Builder::new(enc);
            write_tar_items(&mut builder, &items, progress)?;
            let enc = builder.into_inner()?;
            enc.finish()?.flush()?;
        }
        _ => return Err(EngineError::UnsupportedFormat(config.format.as_str().to_string())),
    }

    Ok(())
}
