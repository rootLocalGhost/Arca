use std::collections::HashSet;
use std::fs::File;
use std::io::{self, BufReader, BufWriter, Read, Seek, SeekFrom, Write};
use std::path::Path;

use flate2::Decompress;

use crate::engine::{
    sanitize_extract_path, ArchiveEntryInfo, ArchiveFormat, EngineError, EngineResult,
};
use crate::progress::{OperationProgress, IO_BUFFER_SIZE};

// ============================================================================
// Pure-Rust streaming readers for ISO-9660, DEB (ar), RPM, CPIO, and CAB
// ============================================================================

#[derive(Debug, Clone)]
struct ContainerItem {
    info: ArchiveEntryInfo,
    offset: u64,
    #[allow(dead_code)]
    comp_type: u16,
}

fn read_u16_le(b: &[u8]) -> u16 {
    u16::from_le_bytes([b[0], b[1]])
}

fn read_u32_le(b: &[u8]) -> u32 {
    u32::from_le_bytes([b[0], b[1], b[2], b[3]])
}

fn read_u32_be(b: &[u8]) -> u32 {
    u32::from_be_bytes([b[0], b[1], b[2], b[3]])
}

// ----------------------------------------------------------------------------
// 1. ISO-9660 (with Rock Ridge / Joliet basic filename normalization)
// ----------------------------------------------------------------------------
fn parse_iso_entries(file: &mut File) -> EngineResult<Vec<ContainerItem>> {
    const SECTOR: u64 = 2048;
    let mut pvd = [0u8; 2048];
    let mut joliet_root: Option<(u32, u32)> = None;
    let mut primary_root: Option<(u32, u32)> = None;

    for sector_idx in 16..32u64 {
        file.seek(SeekFrom::Start(sector_idx * SECTOR))?;
        if file.read_exact(&mut pvd).is_err() {
            break;
        }
        if &pvd[1..6] != b"CD001" {
            break;
        }
        let vd_type = pvd[0];
        if vd_type == 255 {
            break;
        }
        let root_lba = read_u32_le(&pvd[158..162]);
        let root_size = read_u32_le(&pvd[166..170]);
        if vd_type == 1 && primary_root.is_none() {
            primary_root = Some((root_lba, root_size));
        } else if vd_type == 2 {
            // Joliet Supplementary Volume Descriptor
            let esc = &pvd[88..91];
            if esc == b"%/@" || esc == b"%/C" || esc == b"%/E" {
                joliet_root = Some((root_lba, root_size));
            }
        }
    }

    let (root_lba, root_size, is_joliet) = if let Some((l, s)) = joliet_root {
        (l, s, true)
    } else if let Some((l, s)) = primary_root {
        (l, s, false)
    } else {
        return Err(EngineError::Archive("Invalid ISO-9660 image".into()));
    };

    let mut items = Vec::new();
    let mut queue = vec![(root_lba, root_size, String::new())];
    let mut visited_lba = HashSet::new();

    while let Some((dir_lba, dir_size, prefix)) = queue.pop() {
        if !visited_lba.insert(dir_lba) || dir_size == 0 || dir_size > 16 * 1024 * 1024 {
            continue;
        }
        let mut dir_buf = vec![0u8; dir_size as usize];
        file.seek(SeekFrom::Start((dir_lba as u64) * SECTOR))?;
        file.read_exact(&mut dir_buf)?;

        let mut pos = 0usize;
        while pos < dir_buf.len() {
            let rec_len = dir_buf[pos] as usize;
            if rec_len == 0 {
                // Skip to next 2048-byte sector boundary
                let next_sector = ((pos / 2048) + 1) * 2048;
                if next_sector >= dir_buf.len() {
                    break;
                }
                pos = next_sector;
                continue;
            }
            if pos + rec_len > dir_buf.len() || rec_len < 34 {
                break;
            }
            let rec = &dir_buf[pos..pos + rec_len];
            let extent_lba = read_u32_le(&rec[2..6]);
            let data_len = read_u32_le(&rec[10..14]);
            let flags = rec[25];
            let id_len = rec[32] as usize;
            if 33 + id_len <= rec.len() {
                let raw_id = &rec[33..33 + id_len];
                let is_special = raw_id == [0] || raw_id == [1];
                if !is_special {
                    let mut name = if is_joliet {
                        let u16_chars: Vec<u16> = raw_id
                            .chunks_exact(2)
                            .map(|c| u16::from_be_bytes([c[0], c[1]]))
                            .collect();
                        String::from_utf16_lossy(&u16_chars)
                    } else {
                        String::from_utf8_lossy(raw_id).to_string()
                    };
                    if let Some(semi) = name.find(';') {
                        name.truncate(semi);
                    }
                    let name = name.trim_end_matches('.').to_string();
                    if !name.is_empty() {
                        let full_path = if prefix.is_empty() {
                            name.clone()
                        } else {
                            format!("{prefix}/{name}")
                        };
                        let is_dir = (flags & 0x02) != 0;
                        items.push(ContainerItem {
                            info: ArchiveEntryInfo {
                                path: full_path.clone(),
                                name,
                                is_dir,
                                size: if is_dir { 0 } else { data_len as u64 },
                                compressed_size: if is_dir { 0 } else { data_len as u64 },
                                crc32: 0,
                                modified_secs: 0,
                                is_encrypted: false,
                                method: "ISO9660".to_string(),
                            },
                            offset: (extent_lba as u64) * SECTOR,
                            comp_type: 0,
                        });
                        if is_dir {
                            queue.push((extent_lba, data_len, full_path));
                        }
                    }
                }
            }
            pos += rec_len;
        }
    }

    Ok(items)
}

// ----------------------------------------------------------------------------
// 2. DEB / Unix `ar` archive
// ----------------------------------------------------------------------------
fn parse_deb_entries(file: &mut File) -> EngineResult<Vec<ContainerItem>> {
    file.seek(SeekFrom::Start(0))?;
    let mut magic = [0u8; 8];
    file.read_exact(&mut magic)?;
    if &magic != b"!<arch>\n" {
        return Err(EngineError::Archive("Invalid DEB/ar archive".into()));
    }

    let file_len = file.metadata()?.len();
    let mut items = Vec::new();
    let mut hdr = [0u8; 60];

    loop {
        let pos = file.stream_position()?;
        if pos + 60 > file_len {
            break;
        }
        file.read_exact(&mut hdr)?;
        if &hdr[58..60] != b"`\n" {
            break;
        }
        let raw_name = String::from_utf8_lossy(&hdr[0..16]);
        let name = raw_name.trim_end_matches([' ', '/']).to_string();
        let size_str = String::from_utf8_lossy(&hdr[48..58]);
        let size: u64 = size_str.trim().parse().unwrap_or(0);
        let data_offset = file.stream_position()?;

        items.push(ContainerItem {
            info: ArchiveEntryInfo {
                path: name.clone(),
                name,
                is_dir: false,
                size,
                compressed_size: size,
                crc32: 0,
                modified_secs: 0,
                is_encrypted: false,
                method: "AR/DEB".to_string(),
            },
            offset: data_offset,
            comp_type: 0,
        });

        let padded = size + (size % 2);
        file.seek(SeekFrom::Start(data_offset + padded))?;
    }

    Ok(items)
}

// ----------------------------------------------------------------------------
// 3. CPIO (newc / crc ASCII format)
// ----------------------------------------------------------------------------
fn parse_cpio_entries_from_reader<R: Read>(reader: &mut R) -> EngineResult<Vec<(ArchiveEntryInfo, Vec<u8>)>> {
    let mut results = Vec::new();
    let mut hdr = [0u8; 110];
    loop {
        if reader.read_exact(&mut hdr).is_err() {
            break;
        }
        let magic = &hdr[0..6];
        if magic != b"070701" && magic != b"070702" {
            break;
        }
        let mode = u32::from_str_radix(std::str::from_utf8(&hdr[14..22]).unwrap_or("0"), 16).unwrap_or(0);
        let mtime = i64::from_str_radix(std::str::from_utf8(&hdr[46..54]).unwrap_or("0"), 16).unwrap_or(0);
        let filesize = u64::from_str_radix(std::str::from_utf8(&hdr[54..62]).unwrap_or("0"), 16).unwrap_or(0);
        let namesize = usize::from_str_radix(std::str::from_utf8(&hdr[94..102]).unwrap_or("0"), 16).unwrap_or(0);

        let mut name_buf = vec![0u8; namesize];
        reader.read_exact(&mut name_buf)?;
        let name_pad = (4 - ((110 + namesize) % 4)) % 4;
        if name_pad > 0 {
            let mut pad = [0u8; 4];
            reader.read_exact(&mut pad[..name_pad])?;
        }

        let path = String::from_utf8_lossy(&name_buf)
            .trim_end_matches('\0')
            .trim_start_matches("./")
            .to_string();
        if path == "TRAILER!!!" {
            break;
        }

        let mut payload = vec![0u8; filesize as usize];
        if filesize > 0 {
            reader.read_exact(&mut payload)?;
        }
        let data_pad = (4 - ((filesize as usize) % 4)) % 4;
        if data_pad > 0 {
            let mut pad = [0u8; 4];
            reader.read_exact(&mut pad[..data_pad])?;
        }

        let is_dir = (mode & 0o170000) == 0o040000;
        let trimmed = path.trim_end_matches('/');
        let name = trimmed.rsplit('/').next().unwrap_or(trimmed).to_string();
        if !name.is_empty() {
            results.push((
                ArchiveEntryInfo {
                    path,
                    name,
                    is_dir,
                    size: filesize,
                    compressed_size: filesize,
                    crc32: 0,
                    modified_secs: mtime,
                    is_encrypted: false,
                    method: "CPIO".to_string(),
                },
                payload,
            ));
        }
    }
    Ok(results)
}

// ----------------------------------------------------------------------------
// 4. RPM (Lead + Signature + Header + Compressed CPIO Payload)
// ----------------------------------------------------------------------------
fn open_rpm_cpio_stream(file: &mut File) -> EngineResult<Box<dyn Read + '_>> {
    file.seek(SeekFrom::Start(96))?; // Skip 96-byte RPM Lead
    // Skip 2 header structures: Signature Header (padded to 8 bytes) & Main Header
    for idx in 0..2 {
        let mut h = [0u8; 16];
        file.read_exact(&mut h)?;
        if &h[0..3] != b"\x8E\xAD\xE8" {
            return Err(EngineError::Archive("Invalid RPM header magic".into()));
        }
        let nindex = read_u32_be(&h[8..12]) as u64;
        let hsize = read_u32_be(&h[12..16]) as u64;
        let mut skip = nindex * 16 + hsize;
        if idx == 0 {
            let rem = skip % 8;
            if rem != 0 {
                skip += 8 - rem;
            }
        }
        file.seek(SeekFrom::Current(skip as i64))?;
    }

    let payload_offset = file.stream_position()?;
    let mut magic = [0u8; 6];
    let n = file.read(&mut magic)?;
    file.seek(SeekFrom::Start(payload_offset))?;
    let buf = BufReader::with_capacity(IO_BUFFER_SIZE, file);

    if n >= 2 && &magic[..2] == b"\x1F\x8B" {
        Ok(Box::new(flate2::read::GzDecoder::new(buf)))
    } else if n >= 6 && &magic[..6] == b"\xFD7zXZ\x00" {
        Ok(Box::new(liblzma::read::XzDecoder::new(buf)))
    } else if n >= 4 && &magic[..4] == b"\x28\xB5\x2F\xFD" {
        Ok(Box::new(zstd::stream::read::Decoder::with_buffer(buf)?))
    } else if n >= 3 && &magic[..3] == b"BZh" {
        Ok(Box::new(bzip2::read::BzDecoder::new(buf)))
    } else {
        Ok(Box::new(buf))
    }
}

// ----------------------------------------------------------------------------
// 5. CAB (Microsoft Cabinet)
// ----------------------------------------------------------------------------
fn parse_cab_entries(file: &mut File) -> EngineResult<(Vec<ContainerItem>, Vec<(u32, u16, u16)>)> {
    file.seek(SeekFrom::Start(0))?;
    let mut hdr = [0u8; 36];
    file.read_exact(&mut hdr)?;
    if &hdr[0..4] != b"MSCF" {
        return Err(EngineError::Archive("Invalid CAB header".into()));
    }
    let coff_files = read_u32_le(&hdr[16..20]);
    let flags = read_u16_le(&hdr[30..32]);
    let c_folders = read_u16_le(&hdr[26..28]) as usize;
    let c_files = read_u16_le(&hdr[28..30]) as usize;

    if (flags & 0x0004) != 0 {
        let mut res = [0u8; 4];
        file.read_exact(&mut res)?;
        let cb_cf_header = read_u16_le(&res[0..2]) as i64;
        file.seek(SeekFrom::Current(cb_cf_header))?;
    }
    if (flags & 0x0001) != 0 || (flags & 0x0002) != 0 {
        // Skip optional prev/next cabinet strings
        for _ in 0..2 {
            let mut b = [0u8; 1];
            while file.read_exact(&mut b).is_ok() && b[0] != 0 {}
        }
    }

    // Read CFFOLDER entries (8 bytes each, plus optional reserve)
    let mut folders = Vec::with_capacity(c_folders);
    for _ in 0..c_folders {
        let mut f_buf = [0u8; 8];
        file.read_exact(&mut f_buf)?;
        let coff_cab_start = read_u32_le(&f_buf[0..4]);
        let c_cf_data = read_u16_le(&f_buf[4..6]);
        let type_compress = read_u16_le(&f_buf[6..8]);
        folders.push((coff_cab_start, c_cf_data, type_compress));
    }

    file.seek(SeekFrom::Start(coff_files as u64))?;
    let mut items = Vec::with_capacity(c_files);
    for _ in 0..c_files {
        let mut f_hdr = [0u8; 16];
        file.read_exact(&mut f_hdr)?;
        let cb_file = read_u32_le(&f_hdr[0..4]) as u64;
        let uoff_folder_start = read_u32_le(&f_hdr[4..8]) as u64;
        let i_folder = read_u16_le(&f_hdr[8..10]) as usize;
        let mut name_bytes = Vec::new();
        let mut b = [0u8; 1];
        while file.read_exact(&mut b).is_ok() && b[0] != 0 {
            name_bytes.push(b[0]);
        }
        let path = String::from_utf8_lossy(&name_bytes).replace('\\', "/");
        let name = path.rsplit('/').next().unwrap_or(&path).to_string();
        let comp_type = folders.get(i_folder).map(|f| f.2 & 0x000F).unwrap_or(0);
        let folder_start = folders.get(i_folder).map(|f| f.0 as u64).unwrap_or(0);

        items.push(ContainerItem {
            info: ArchiveEntryInfo {
                path,
                name,
                is_dir: false,
                size: cb_file,
                compressed_size: cb_file,
                crc32: 0,
                modified_secs: 0,
                is_encrypted: false,
                method: match comp_type {
                    0 => "CAB-STORE".to_string(),
                    1 => "CAB-MSZIP".to_string(),
                    3 => "CAB-LZX".to_string(),
                    _ => "CAB".to_string(),
                },
            },
            offset: if comp_type == 0 {
                folder_start + 8 + uoff_folder_start
            } else {
                uoff_folder_start
            },
            comp_type,
        });
    }

    Ok((items, folders))
}

fn decompress_cab_folder(
    file: &mut File,
    folder_start: u32,
    c_data_blocks: u16,
    comp_type: u16,
) -> EngineResult<Vec<u8>> {
    file.seek(SeekFrom::Start(folder_start as u64))?;
    let mut output = Vec::new();
    let mut decompressor = Decompress::new(false);

    for _ in 0..c_data_blocks {
        let mut dh = [0u8; 8];
        file.read_exact(&mut dh)?;
        let cb_data = read_u16_le(&dh[4..6]) as usize;
        let cb_uncomp = read_u16_le(&dh[6..8]) as usize;
        let mut block = vec![0u8; cb_data];
        file.read_exact(&mut block)?;

        if (comp_type & 0x000F) == 0 {
            output.extend_from_slice(&block);
        } else if (comp_type & 0x000F) == 1 {
            // MSZIP: blocks begin with "CK" signature
            let slice = if block.len() >= 2 && &block[0..2] == b"CK" {
                &block[2..]
            } else {
                &block[..]
            };
            let mut out_chunk = vec![0u8; cb_uncomp];
            decompressor.reset(false);
            let _ = decompressor.decompress(slice, &mut out_chunk, flate2::FlushDecompress::Finish);
            let written = decompressor.total_out() as usize;
            output.extend_from_slice(&out_chunk[..written.min(cb_uncomp)]);
        } else {
            return Err(EngineError::UnsupportedFormat(
                "CAB LZX decompression requires external LZX decoder".into(),
            ));
        }
    }
    Ok(output)
}

// ============================================================================
// Public unified container entrypoints
// ============================================================================

pub fn list_container(mut file: File, fmt: ArchiveFormat) -> EngineResult<Vec<ArchiveEntryInfo>> {
    match fmt {
        ArchiveFormat::Iso => Ok(parse_iso_entries(&mut file)?
            .into_iter()
            .map(|c| c.info)
            .collect()),
        ArchiveFormat::Deb => Ok(parse_deb_entries(&mut file)?
            .into_iter()
            .map(|c| c.info)
            .collect()),
        ArchiveFormat::Cpio => {
            file.seek(SeekFrom::Start(0))?;
            let mut buf = BufReader::with_capacity(IO_BUFFER_SIZE, file);
            Ok(parse_cpio_entries_from_reader(&mut buf)?
                .into_iter()
                .map(|(info, _)| info)
                .collect())
        }
        ArchiveFormat::Rpm => {
            let mut stream = open_rpm_cpio_stream(&mut file)?;
            Ok(parse_cpio_entries_from_reader(&mut stream)?
                .into_iter()
                .map(|(info, _)| info)
                .collect())
        }
        ArchiveFormat::Cab => {
            let (items, _) = parse_cab_entries(&mut file)?;
            Ok(items.into_iter().map(|c| c.info).collect())
        }
        _ => Err(EngineError::UnsupportedFormat(fmt.as_str().to_string())),
    }
}

pub fn extract_container(
    mut file: File,
    fmt: ArchiveFormat,
    dest_root: &Path,
    selected_entries: Option<&[String]>,
    overwrite: bool,
    progress: Option<&OperationProgress>,
) -> EngineResult<()> {
    let filter_set: Option<HashSet<&str>> =
        selected_entries.map(|s| s.iter().map(|v| v.as_str()).collect());

    match fmt {
        ArchiveFormat::Iso | ArchiveFormat::Deb => {
            let items = if fmt == ArchiveFormat::Iso {
                parse_iso_entries(&mut file)?
            } else {
                parse_deb_entries(&mut file)?
            };
            let total_bytes: u64 = items.iter().map(|i| i.info.size).sum();
            if let Some(p) = progress {
                p.set_total_bytes(total_bytes);
                p.set_total_entries(items.len() as u32);
            }
            for item in items {
                if let Some(p) = progress {
                    p.check_pause_or_cancel().map_err(|_| EngineError::Cancelled)?;
                }
                let include = match &filter_set {
                    None => true,
                    Some(set) => set.iter().any(|sel| {
                        item.info.path == *sel
                            || item.info.path.starts_with(&format!("{}/", sel.trim_end_matches('/')))
                    }),
                };
                if !include {
                    continue;
                }
                if let Some(p) = progress {
                    p.set_current_entry(&item.info.path);
                }
                let Some(out_path) = sanitize_extract_path(dest_root, &item.info.path) else {
                    continue;
                };
                if item.info.is_dir {
                    std::fs::create_dir_all(&out_path)?;
                } else {
                    if let Some(parent) = out_path.parent() {
                        std::fs::create_dir_all(parent)?;
                    }
                    if !out_path.exists() || overwrite {
                        file.seek(SeekFrom::Start(item.offset))?;
                        let mut limited = (&mut file).take(item.info.size);
                        let mut writer =
                            BufWriter::with_capacity(IO_BUFFER_SIZE, File::create(&out_path)?);
                        io::copy(&mut limited, &mut writer)?;
                        writer.flush()?;
                    }
                    if let Some(p) = progress {
                        p.add_bytes(item.info.size);
                    }
                }
                if let Some(p) = progress {
                    p.inc_entries();
                }
            }
            Ok(())
        }
        ArchiveFormat::Cpio | ArchiveFormat::Rpm => {
            let entries = if fmt == ArchiveFormat::Cpio {
                file.seek(SeekFrom::Start(0))?;
                let mut buf = BufReader::with_capacity(IO_BUFFER_SIZE, &mut file);
                parse_cpio_entries_from_reader(&mut buf)?
            } else {
                let mut stream = open_rpm_cpio_stream(&mut file)?;
                parse_cpio_entries_from_reader(&mut stream)?
            };
            let total_bytes: u64 = entries.iter().map(|(i, _)| i.size).sum();
            if let Some(p) = progress {
                p.set_total_bytes(total_bytes);
                p.set_total_entries(entries.len() as u32);
            }
            for (info, data) in entries {
                if let Some(p) = progress {
                    p.check_pause_or_cancel().map_err(|_| EngineError::Cancelled)?;
                }
                let include = match &filter_set {
                    None => true,
                    Some(set) => set.iter().any(|sel| {
                        info.path == *sel
                            || info.path.starts_with(&format!("{}/", sel.trim_end_matches('/')))
                    }),
                };
                if !include {
                    continue;
                }
                if let Some(p) = progress {
                    p.set_current_entry(&info.path);
                }
                if let Some(out_path) = sanitize_extract_path(dest_root, &info.path) {
                    if info.is_dir {
                        std::fs::create_dir_all(&out_path)?;
                    } else {
                        if let Some(parent) = out_path.parent() {
                            std::fs::create_dir_all(parent)?;
                        }
                        if !out_path.exists() || overwrite {
                            std::fs::write(&out_path, &data)?;
                        }
                        if let Some(p) = progress {
                            p.add_bytes(info.size);
                        }
                    }
                }
                if let Some(p) = progress {
                    p.inc_entries();
                }
            }
            Ok(())
        }
        ArchiveFormat::Cab => {
            let (items, folders) = parse_cab_entries(&mut file)?;
            let mut folder_cache: Vec<Option<Vec<u8>>> = vec![None; folders.len()];
            if !folders.is_empty() {
                let (start, blocks, ctype) = folders[0];
                folder_cache[0] = Some(decompress_cab_folder(&mut file, start, blocks, ctype)?);
            }
            if let Some(p) = progress {
                p.set_total_entries(items.len() as u32);
            }
            for item in items {
                let include = match &filter_set {
                    None => true,
                    Some(set) => set.contains(item.info.path.as_str()),
                };
                if !include {
                    continue;
                }
                if let Some(out_path) = sanitize_extract_path(dest_root, &item.info.path) {
                    if let Some(parent) = out_path.parent() {
                        std::fs::create_dir_all(parent)?;
                    }
                    if let Some(Some(buf)) = folder_cache.first() {
                        let start = item.offset as usize;
                        let end = (start + item.info.size as usize).min(buf.len());
                        if start < buf.len() && (!out_path.exists() || overwrite) {
                            std::fs::write(&out_path, &buf[start..end])?;
                        }
                    }
                }
                if let Some(p) = progress {
                    p.add_bytes(item.info.size);
                    p.inc_entries();
                }
            }
            Ok(())
        }
        _ => Err(EngineError::UnsupportedFormat(fmt.as_str().to_string())),
    }
}

pub fn test_container(
    file: File,
    fmt: ArchiveFormat,
    progress: Option<&OperationProgress>,
) -> EngineResult<u64> {
    let entries = list_container(file, fmt)?;
    if let Some(p) = progress {
        p.set_total_entries(entries.len() as u32);
        for ent in &entries {
            p.set_current_entry(&ent.path);
            p.inc_entries();
        }
    }
    Ok(entries.len() as u64)
}

pub fn read_container_entry(
    mut file: File,
    fmt: ArchiveFormat,
    entry_path: &str,
    max_bytes: usize,
) -> EngineResult<Vec<u8>> {
    match fmt {
        ArchiveFormat::Iso | ArchiveFormat::Deb => {
            let items = if fmt == ArchiveFormat::Iso {
                parse_iso_entries(&mut file)?
            } else {
                parse_deb_entries(&mut file)?
            };
            let item = items
                .into_iter()
                .find(|i| i.info.path == entry_path)
                .ok_or_else(|| EngineError::Archive(format!("Entry not found: {entry_path}")))?;
            file.seek(SeekFrom::Start(item.offset))?;
            let mut out = Vec::new();
            (&mut file)
                .take((item.info.size as usize).min(max_bytes) as u64)
                .read_to_end(&mut out)?;
            Ok(out)
        }
        ArchiveFormat::Cpio | ArchiveFormat::Rpm => {
            let entries = if fmt == ArchiveFormat::Cpio {
                file.seek(SeekFrom::Start(0))?;
                let mut buf = BufReader::with_capacity(IO_BUFFER_SIZE, &mut file);
                parse_cpio_entries_from_reader(&mut buf)?
            } else {
                let mut stream = open_rpm_cpio_stream(&mut file)?;
                parse_cpio_entries_from_reader(&mut stream)?
            };
            let (_, mut data) = entries
                .into_iter()
                .find(|(i, _)| i.path == entry_path)
                .ok_or_else(|| EngineError::Archive(format!("Entry not found: {entry_path}")))?;
            if data.len() > max_bytes {
                data.truncate(max_bytes);
            }
            Ok(data)
        }
        ArchiveFormat::Cab => {
            let (items, folders) = parse_cab_entries(&mut file)?;
            let item = items
                .into_iter()
                .find(|i| i.info.path == entry_path)
                .ok_or_else(|| EngineError::Archive(format!("Entry not found: {entry_path}")))?;
            let (start_f, blocks, ctype) = folders
                .first()
                .copied()
                .ok_or_else(|| EngineError::Archive("Empty CAB".into()))?;
            let buf = decompress_cab_folder(&mut file, start_f, blocks, ctype)?;
            let start = item.offset as usize;
            let end = (start + (item.info.size as usize).min(max_bytes)).min(buf.len());
            if start >= buf.len() {
                return Ok(Vec::new());
            }
            Ok(buf[start..end].to_vec())
        }
        _ => Err(EngineError::UnsupportedFormat(fmt.as_str().to_string())),
    }
}
