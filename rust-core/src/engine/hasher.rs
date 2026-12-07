use std::collections::HashMap;
use std::fs::File;
use std::io::{BufReader, Read, Seek, SeekFrom};
use std::path::Path;

use crc32fast::Hasher as Crc32Hasher;
use md5::{Digest as Md5Digest, Md5};
use memmap2::MmapOptions;
use rayon::prelude::*;
use sha1::Sha1;
use sha2::{Sha256, Sha512};
use walkdir::WalkDir;

use crate::progress::{OperationProgress, IO_BUFFER_SIZE};

#[derive(Debug, Clone)]
pub struct HashResult {
    pub md5: String,
    pub sha1: String,
    pub sha256: String,
    pub sha512: String,
    pub blake3: String,
    pub crc32: String,
    pub bytes_hashed: u64,
}

#[derive(Debug, Clone)]
pub struct StorageCategoryStats {
    pub archives_bytes: u64,
    pub media_bytes: u64,
    pub apks_bytes: u64,
    pub documents_bytes: u64,
    pub code_bytes: u64,
    pub other_bytes: u64,
}

#[derive(Debug, Clone)]
pub struct StorageItemSize {
    pub path: String,
    pub name: String,
    pub size: u64,
    pub is_dir: bool,
    pub child_count: u64,
}

#[derive(Debug, Clone)]
pub struct StorageAnalysisResult {
    pub total_bytes: u64,
    pub file_count: u64,
    pub dir_count: u64,
    pub categories: StorageCategoryStats,
    pub top_items: Vec<StorageItemSize>,
}

#[derive(Debug, Clone)]
pub struct DuplicateGroup {
    pub blake3_hash: String,
    pub file_size: u64,
    pub paths: Vec<String>,
}

pub fn compute_hashes_from_fd(
    raw_fd: i32,
    progress: Option<&OperationProgress>,
) -> std::io::Result<HashResult> {
    let file = unsafe { crate::engine::file_from_raw_fd(raw_fd)? };
    let metadata_len = file.metadata().map(|m| m.len()).unwrap_or(0);
    if let Some(p) = progress {
        p.set_total_bytes(metadata_len);
        p.set_total_entries(1);
    }

    let mut reader = BufReader::with_capacity(IO_BUFFER_SIZE * 2, file);
    let mut md5 = Md5::new();
    let mut sha1 = Sha1::new();
    let mut sha256 = Sha256::new();
    let mut sha512 = Sha512::new();
    let mut blake3_hasher = blake3::Hasher::new();
    let mut crc32 = Crc32Hasher::new();

    let mut buf = vec![0u8; IO_BUFFER_SIZE * 2];
    let mut total = 0u64;

    loop {
        if let Some(p) = progress {
            p.check_pause_or_cancel()?;
        }
        let n = reader.read(&mut buf)?;
        if n == 0 {
            break;
        }
        let slice = &buf[..n];
        md5.update(slice);
        sha1.update(slice);
        sha256.update(slice);
        sha512.update(slice);
        blake3_hasher.update(slice);
        crc32.update(slice);
        total += n as u64;
        if let Some(p) = progress {
            p.add_bytes(n as u64);
        }
    }

    if let Some(p) = progress {
        p.inc_entries();
        p.mark_completed();
    }

    Ok(HashResult {
        md5: hex::encode(md5.finalize()),
        sha1: hex::encode(sha1.finalize()),
        sha256: hex::encode(sha256.finalize()),
        sha512: hex::encode(sha512.finalize()),
        blake3: blake3_hasher.finalize().to_hex().to_string(),
        crc32: format!("{:08x}", crc32.finalize()),
        bytes_hashed: total,
    })
}

fn classify_extension(path: &Path) -> u8 {
    let ext = path
        .extension()
        .and_then(|e| e.to_str())
        .map(|s| s.to_ascii_lowercase())
        .unwrap_or_default();
    match ext.as_str() {
        "zip" | "7z" | "rar" | "tar" | "gz" | "tgz" | "bz2" | "xz" | "zst" | "tzst" | "iso"
        | "cab" | "deb" | "rpm" | "cpio" => 0, // archives
        "jpg" | "jpeg" | "png" | "webp" | "gif" | "heic" | "avif" | "mp4" | "mkv" | "mov"
        | "webm" | "mp3" | "flac" | "ogg" | "opus" | "wav" | "m4a" => 1, // media
        "apk" | "apks" | "xapk" | "apkm" | "aab" | "jar" => 2, // apks
        "pdf" | "doc" | "docx" | "xls" | "xlsx" | "ppt" | "pptx" | "txt" | "md" | "csv"
        | "epub" => 3, // documents
        "kt" | "java" | "rs" | "py" | "js" | "ts" | "json" | "xml" | "yaml" | "yml" | "toml"
        | "c" | "cpp" | "h" | "hpp" | "gradle" | "kts" | "sh" | "sql" | "html" | "css" => 4, // code
        _ => 5, // other
    }
}

pub fn analyze_directory(
    root_path: &str,
    progress: Option<&OperationProgress>,
) -> std::io::Result<StorageAnalysisResult> {
    let root = Path::new(root_path);
    if !root.exists() {
        return Err(std::io::Error::new(
            std::io::ErrorKind::NotFound,
            "Directory does not exist",
        ));
    }

    let mut immediate_children: Vec<(String, String, bool)> = Vec::new();
    for entry in std::fs::read_dir(root)? {
        if let Ok(ent) = entry {
            let path = ent.path();
            let name = ent.file_name().to_string_lossy().to_string();
            let is_dir = ent.file_type().map(|t| t.is_dir()).unwrap_or(false);
            immediate_children.push((path.to_string_lossy().to_string(), name, is_dir));
        }
    }

    if let Some(p) = progress {
        p.set_total_entries(immediate_children.len() as u32);
    }

    let per_child: Vec<(StorageItemSize, u64, u64, [u64; 6])> = immediate_children
        .into_par_iter()
        .filter_map(|(path_str, name, is_dir)| {
            if let Some(p) = progress {
                if p.cancel_requested.load(std::sync::atomic::Ordering::Acquire) {
                    return None;
                }
                p.set_current_entry(&name);
            }
            let mut size = 0u64;
            let mut files = 0u64;
            let mut dirs = 0u64;
            let mut cats = [0u64; 6];
            if is_dir {
                for w_entry in WalkDir::new(&path_str).into_iter().filter_map(|e| e.ok()) {
                    if let Some(p) = progress {
                        if p.cancel_requested.load(std::sync::atomic::Ordering::Acquire) {
                            break;
                        }
                    }
                    if w_entry.file_type().is_file() {
                        let fsize = w_entry.metadata().map(|m| m.len()).unwrap_or(0);
                        size += fsize;
                        files += 1;
                        let cat = classify_extension(w_entry.path()) as usize;
                        cats[cat] += fsize;
                    } else if w_entry.file_type().is_dir() {
                        dirs += 1;
                    }
                }
            } else if let Ok(meta) = std::fs::symlink_metadata(&path_str) {
                size = meta.len();
                files = 1;
                let cat = classify_extension(Path::new(&path_str)) as usize;
                cats[cat] += size;
            }
            if let Some(p) = progress {
                p.add_bytes(size);
                p.inc_entries();
            }
            Some((
                StorageItemSize {
                    path: path_str,
                    name,
                    size,
                    is_dir,
                    child_count: if is_dir { files + dirs } else { 0 },
                },
                files,
                dirs,
                cats,
            ))
        })
        .collect();

    let mut total_bytes = 0u64;
    let mut file_count = 0u64;
    let mut dir_count = 0u64;
    let mut total_cats = [0u64; 6];
    let mut top_items = Vec::with_capacity(per_child.len());

    for (item, files, dirs, cats) in per_child {
        total_bytes += item.size;
        file_count += files;
        dir_count += dirs;
        for i in 0..6 {
            total_cats[i] += cats[i];
        }
        top_items.push(item);
    }

    top_items.sort_by(|a, b| b.size.cmp(&a.size));
    top_items.truncate(40);

    if let Some(p) = progress {
        p.mark_completed();
    }

    Ok(StorageAnalysisResult {
        total_bytes,
        file_count,
        dir_count,
        categories: StorageCategoryStats {
            archives_bytes: total_cats[0],
            media_bytes: total_cats[1],
            apks_bytes: total_cats[2],
            documents_bytes: total_cats[3],
            code_bytes: total_cats[4],
            other_bytes: total_cats[5],
        },
        top_items,
    })
}

fn partial_blake3(path: &Path, size: u64) -> Option<String> {
    let mut file = File::open(path).ok()?;
    let mut hasher = blake3::Hasher::new();
    let chunk = 16 * 1024;
    let mut buf = vec![0u8; chunk];
    let n1 = file.read(&mut buf).ok()?;
    hasher.update(&buf[..n1]);
    if size > (chunk as u64) * 2 {
        file.seek(SeekFrom::End(-(chunk as i64))).ok()?;
        let n2 = file.read(&mut buf).ok()?;
        hasher.update(&buf[..n2]);
    }
    Some(hasher.finalize().to_hex().to_string())
}

fn full_blake3(path: &Path, size: u64) -> Option<String> {
    let file = File::open(path).ok()?;
    let mut hasher = blake3::Hasher::new();
    if size >= 256 * 1024 && size <= 64 * 1024 * 1024 {
        if let Ok(mmap) = unsafe { MmapOptions::new().map(&file) } {
            hasher.update(&mmap);
            return Some(hasher.finalize().to_hex().to_string());
        }
    }
    let mut reader = BufReader::with_capacity(IO_BUFFER_SIZE, file);
    let mut buf = [0u8; IO_BUFFER_SIZE];
    loop {
        let n = reader.read(&mut buf).ok()?;
        if n == 0 {
            break;
        }
        hasher.update(&buf[..n]);
    }
    Some(hasher.finalize().to_hex().to_string())
}

pub fn find_duplicates(
    root_path: &str,
    min_size: u64,
    progress: Option<&OperationProgress>,
) -> std::io::Result<Vec<DuplicateGroup>> {
    let mut by_size: HashMap<u64, Vec<String>> = HashMap::new();
    let min_threshold = min_size.max(1);

    for entry in WalkDir::new(root_path).into_iter().filter_map(|e| e.ok()) {
        if let Some(p) = progress {
            p.check_pause_or_cancel()?;
        }
        if entry.file_type().is_file() {
            if let Ok(meta) = entry.metadata() {
                let len = meta.len();
                if len >= min_threshold {
                    by_size
                        .entry(len)
                        .or_default()
                        .push(entry.path().to_string_lossy().to_string());
                }
            }
        }
    }

    let size_candidates: Vec<(u64, Vec<String>)> = by_size
        .into_iter()
        .filter(|(_, paths)| paths.len() > 1)
        .collect();

    if let Some(p) = progress {
        let total_candidates: u32 = size_candidates.iter().map(|(_, v)| v.len() as u32).sum();
        p.set_total_entries(total_candidates);
    }

    // Stage 2: Partial 16 KB head+tail BLAKE3 in parallel
    let partial_groups: Vec<(u64, String, Vec<String>)> = size_candidates
        .into_par_iter()
        .flat_map(|(size, paths)| {
            let mut sub: HashMap<String, Vec<String>> = HashMap::new();
            for p_str in paths {
                if let Some(ph) = partial_blake3(Path::new(&p_str), size) {
                    sub.entry(ph).or_default().push(p_str);
                }
            }
            sub.into_iter()
                .filter(|(_, v)| v.len() > 1)
                .map(|(h, v)| (size, h, v))
                .collect::<Vec<_>>()
        })
        .collect();

    // Stage 3: Full BLAKE3 verification
    let mut final_groups: Vec<DuplicateGroup> = partial_groups
        .into_par_iter()
        .flat_map(|(size, _, paths)| {
            let mut sub: HashMap<String, Vec<String>> = HashMap::new();
            for p_str in paths {
                if let Some(p) = progress {
                    if p.cancel_requested.load(std::sync::atomic::Ordering::Acquire) {
                        break;
                    }
                    p.set_current_entry(&p_str);
                }
                if let Some(fh) = full_blake3(Path::new(&p_str), size) {
                    sub.entry(fh).or_default().push(p_str);
                }
                if let Some(p) = progress {
                    p.add_bytes(size);
                    p.inc_entries();
                }
            }
            sub.into_iter()
                .filter(|(_, v)| v.len() > 1)
                .map(|(hash, paths)| DuplicateGroup {
                    blake3_hash: hash,
                    file_size: size,
                    paths,
                })
                .collect::<Vec<_>>()
        })
        .collect();

    final_groups.sort_by(|a, b| {
        let waste_a = a.file_size * (a.paths.len() as u64 - 1);
        let waste_b = b.file_size * (b.paths.len() as u64 - 1);
        waste_b.cmp(&waste_a)
    });

    if let Some(p) = progress {
        p.mark_completed();
    }

    Ok(final_groups)
}
