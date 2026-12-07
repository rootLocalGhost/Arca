use std::collections::HashSet;
use std::fs::File;
use std::path::Path;

use unrar::Archive;

use crate::engine::{
    file_as_raw_fd, sanitize_extract_path, ArchiveEntryInfo, EngineError, EngineResult,
};
use crate::progress::OperationProgress;

fn open_rar<'a>(fd_path: &'a str, password: Option<&'a str>) -> Archive<'a> {
    match password {
        Some(pwd) if !pwd.is_empty() => Archive::with_password(fd_path, pwd),
        _ => Archive::new(fd_path),
    }
}

pub fn list_rar_fd(file: File, password: Option<&str>) -> EngineResult<Vec<ArchiveEntryInfo>> {
    let fd_path = format!("/proc/self/fd/{}", file_as_raw_fd(&file));
    let mut archive = open_rar(&fd_path, password)
        .open_for_listing()
        .map_err(|e| EngineError::Archive(e.to_string()))?;

    let mut entries = Vec::new();
    while let Some(header) = archive
        .read_header()
        .map_err(|e| EngineError::Archive(e.to_string()))?
    {
        let info = header.entry();
        let path = info.filename.to_string_lossy().replace('\\', "/");
        let trimmed = path.trim_end_matches('/');
        let name = trimmed.rsplit('/').next().unwrap_or(trimmed).to_string();
        entries.push(ArchiveEntryInfo {
            path,
            name,
            is_dir: info.is_directory(),
            size: info.unpacked_size,
            compressed_size: 0,
            crc32: info.file_crc,
            modified_secs: info.file_time as i64,
            is_encrypted: info.is_encrypted(),
            method: "RAR".to_string(),
        });
        archive = header
            .skip()
            .map_err(|e| EngineError::Archive(e.to_string()))?;
    }

    drop(file);
    Ok(entries)
}

pub fn extract_rar_fd(
    file: File,
    dest_root: &Path,
    selected_entries: Option<&[String]>,
    password: Option<&str>,
    overwrite: bool,
    progress: Option<&OperationProgress>,
) -> EngineResult<()> {
    let fd_path = format!("/proc/self/fd/{}", file_as_raw_fd(&file));
    let filter_set: Option<HashSet<&str>> =
        selected_entries.map(|s| s.iter().map(|v| v.as_str()).collect());

    // First pass: quick listing for accurate total_bytes & entry count
    if let Some(p) = progress {
        if let Ok(mut list_arc) = open_rar(&fd_path, password).open_for_listing() {
            let mut total_bytes = 0u64;
            let mut total_entries = 0u32;
            while let Ok(Some(hdr)) = list_arc.read_header() {
                let path = hdr.entry().filename.to_string_lossy().replace('\\', "/");
                let include = match &filter_set {
                    None => true,
                    Some(set) => set.iter().any(|sel| {
                        path == *sel || path.starts_with(&format!("{}/", sel.trim_end_matches('/')))
                    }),
                };
                if include {
                    total_bytes += hdr.entry().unpacked_size;
                    total_entries += 1;
                }
                match hdr.skip() {
                    Ok(next) => list_arc = next,
                    Err(_) => break,
                }
            }
            p.set_total_bytes(total_bytes);
            p.set_total_entries(total_entries);
        }
    }

    let mut archive = open_rar(&fd_path, password)
        .open_for_processing()
        .map_err(|e| EngineError::Archive(e.to_string()))?;

    while let Some(header) = archive
        .read_header()
        .map_err(|e| EngineError::Archive(e.to_string()))?
    {
        if let Some(p) = progress {
            p.check_pause_or_cancel().map_err(|_| EngineError::Cancelled)?;
        }

        let path = header.entry().filename.to_string_lossy().replace('\\', "/");
        let is_dir = header.entry().is_directory();
        let unpacked_size = header.entry().unpacked_size;

        let include = match &filter_set {
            None => true,
            Some(set) => set.iter().any(|sel| {
                path == *sel || path.starts_with(&format!("{}/", sel.trim_end_matches('/')))
            }),
        };

        if !include {
            archive = header
                .skip()
                .map_err(|e| EngineError::Archive(e.to_string()))?;
            continue;
        }

        if let Some(p) = progress {
            p.set_current_entry(&path);
        }

        let Some(out_path) = sanitize_extract_path(dest_root, &path) else {
            archive = header
                .skip()
                .map_err(|e| EngineError::Archive(e.to_string()))?;
            continue;
        };

        if is_dir {
            std::fs::create_dir_all(&out_path)?;
            archive = header
                .skip()
                .map_err(|e| EngineError::Archive(e.to_string()))?;
        } else {
            if let Some(parent) = out_path.parent() {
                std::fs::create_dir_all(parent)?;
            }
            if out_path.exists() && !overwrite {
                archive = header
                    .skip()
                    .map_err(|e| EngineError::Archive(e.to_string()))?;
            } else {
                archive = header
                    .extract_to(&out_path)
                    .map_err(|e| EngineError::Archive(e.to_string()))?;
            }
            if let Some(p) = progress {
                p.add_bytes(unpacked_size);
            }
        }

        if let Some(p) = progress {
            p.inc_entries();
        }
    }

    drop(file);
    Ok(())
}

pub fn test_rar_fd(
    file: File,
    password: Option<&str>,
    progress: Option<&OperationProgress>,
) -> EngineResult<u64> {
    let fd_path = format!("/proc/self/fd/{}", file_as_raw_fd(&file));
    let mut archive = open_rar(&fd_path, password)
        .open_for_processing()
        .map_err(|e| EngineError::Archive(e.to_string()))?;

    let mut verified = 0u64;
    while let Some(header) = archive
        .read_header()
        .map_err(|e| EngineError::Archive(e.to_string()))?
    {
        if let Some(p) = progress {
            p.check_pause_or_cancel().map_err(|_| EngineError::Cancelled)?;
        }
        let path = header.entry().filename.to_string_lossy().replace('\\', "/");
        let unpacked = header.entry().unpacked_size;
        if let Some(p) = progress {
            p.set_current_entry(&path);
        }
        archive = header
            .test()
            .map_err(|e| EngineError::Archive(e.to_string()))?;
        verified += 1;
        if let Some(p) = progress {
            p.add_bytes(unpacked);
            p.inc_entries();
        }
    }

    drop(file);
    Ok(verified)
}

pub fn read_rar_entry_fd(
    file: File,
    entry_path: &str,
    password: Option<&str>,
    max_bytes: usize,
) -> EngineResult<Vec<u8>> {
    let fd_path = format!("/proc/self/fd/{}", file_as_raw_fd(&file));
    let mut archive = open_rar(&fd_path, password)
        .open_for_processing()
        .map_err(|e| EngineError::Archive(e.to_string()))?;

    while let Some(header) = archive
        .read_header()
        .map_err(|e| EngineError::Archive(e.to_string()))?
    {
        let path = header.entry().filename.to_string_lossy().replace('\\', "/");
        if path == entry_path {
            let (mut bytes, _) = header
                .read()
                .map_err(|e| EngineError::Archive(e.to_string()))?;
            if bytes.len() > max_bytes {
                bytes.truncate(max_bytes);
            }
            drop(file);
            return Ok(bytes);
        }
        archive = header
            .skip()
            .map_err(|e| EngineError::Archive(e.to_string()))?;
    }

    drop(file);
    Err(EngineError::Archive(format!("Entry not found: {entry_path}")))
}
