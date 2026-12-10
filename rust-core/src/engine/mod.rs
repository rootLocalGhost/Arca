pub mod container_reader;
pub mod hasher;
pub mod rar_handler;
pub mod sevenz_handler;
pub mod tar_stream;
pub mod zip_handler;

use std::fs::File;
use std::io::{self, BufWriter, Read, Seek, SeekFrom, Write};
use std::path::{Component, Path, PathBuf};

use thiserror::Error;

use crate::progress::OperationProgress;

/// Converts a detached POSIX file descriptor into an owned `File` on Unix/Android.
/// On non-Unix hosts (e.g., Windows `cargo check`), returns an Unsupported error.
#[cfg(unix)]
pub unsafe fn file_from_raw_fd(raw_fd: i32) -> io::Result<File> {
    use std::os::fd::FromRawFd;
    Ok(unsafe { File::from_raw_fd(raw_fd) })
}

#[cfg(not(unix))]
pub unsafe fn file_from_raw_fd(_raw_fd: i32) -> io::Result<File> {
    Err(io::Error::new(
        io::ErrorKind::Unsupported,
        "Raw POSIX file descriptors require a Unix/Android target",
    ))
}

#[cfg(unix)]
pub fn file_as_raw_fd(file: &File) -> i32 {
    use std::os::fd::AsRawFd;
    file.as_raw_fd()
}

#[cfg(not(unix))]
pub fn file_as_raw_fd(_file: &File) -> i32 {
    -1
}

#[derive(Error, Debug)]
pub enum EngineError {
    #[error("I/O error: {0}")]
    Io(#[from] io::Error),
    #[error("Archive error: {0}")]
    Archive(String),
    #[error("Password required or incorrect")]
    PasswordRequired,
    #[error("Unsupported format: {0}")]
    UnsupportedFormat(String),
    #[error("Cancelled by user")]
    Cancelled,
}

impl From<zip::result::ZipError> for EngineError {
    fn from(e: zip::result::ZipError) -> Self {
        match e {
            zip::result::ZipError::Io(io_err) => EngineError::Io(io_err),
            zip::result::ZipError::UnsupportedArchive(msg) if msg.contains("Password") => {
                EngineError::PasswordRequired
            }
            other => EngineError::Archive(other.to_string()),
        }
    }
}

pub type EngineResult<T> = Result<T, EngineError>;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum ArchiveFormat {
    Zip,
    SevenZ,
    Tar,
    TarGz,
    TarBz2,
    TarXz,
    TarZst,
    Gz,
    Bz2,
    Xz,
    Zst,
    Rar,
    Iso,
    Cab,
    Deb,
    Rpm,
    Cpio,
    Unknown,
}

impl ArchiveFormat {
    pub fn from_extension(name: &str) -> Self {
        let lower = name.to_ascii_lowercase();
        if lower.ends_with(".tar.gz") || lower.ends_with(".tgz") {
            return ArchiveFormat::TarGz;
        }
        if lower.ends_with(".tar.bz2") || lower.ends_with(".tbz2") || lower.ends_with(".tbz") {
            return ArchiveFormat::TarBz2;
        }
        if lower.ends_with(".tar.xz") || lower.ends_with(".txz") {
            return ArchiveFormat::TarXz;
        }
        if lower.ends_with(".tar.zst") || lower.ends_with(".tzst") {
            return ArchiveFormat::TarZst;
        }
        let ext = lower.rsplit('.').next().unwrap_or("");
        match ext {
            "zip" | "apk" | "apks" | "xapk" | "apkm" | "jar" | "aab" | "cbz" => ArchiveFormat::Zip,
            "7z" => ArchiveFormat::SevenZ,
            "tar" => ArchiveFormat::Tar,
            "gz" => ArchiveFormat::Gz,
            "bz2" => ArchiveFormat::Bz2,
            "xz" => ArchiveFormat::Xz,
            "zst" => ArchiveFormat::Zst,
            "rar" | "cbr" => ArchiveFormat::Rar,
            "iso" => ArchiveFormat::Iso,
            "cab" => ArchiveFormat::Cab,
            "deb" => ArchiveFormat::Deb,
            "rpm" => ArchiveFormat::Rpm,
            "cpio" => ArchiveFormat::Cpio,
            _ => ArchiveFormat::Unknown,
        }
    }

    pub fn as_str(&self) -> &'static str {
        match self {
            ArchiveFormat::Zip => "ZIP",
            ArchiveFormat::SevenZ => "7Z",
            ArchiveFormat::Tar => "TAR",
            ArchiveFormat::TarGz => "TAR.GZ",
            ArchiveFormat::TarBz2 => "TAR.BZ2",
            ArchiveFormat::TarXz => "TAR.XZ",
            ArchiveFormat::TarZst => "TAR.ZST",
            ArchiveFormat::Gz => "GZIP",
            ArchiveFormat::Bz2 => "BZIP2",
            ArchiveFormat::Xz => "XZ",
            ArchiveFormat::Zst => "ZSTD",
            ArchiveFormat::Rar => "RAR",
            ArchiveFormat::Iso => "ISO",
            ArchiveFormat::Cab => "CAB",
            ArchiveFormat::Deb => "DEB",
            ArchiveFormat::Rpm => "RPM",
            ArchiveFormat::Cpio => "CPIO",
            ArchiveFormat::Unknown => "UNKNOWN",
        }
    }

    pub fn detect_from_file(file: &mut File, hint_name: &str) -> Self {
        let mut header = [0u8; 32];
        let pos = file.stream_position().unwrap_or(0);
        let _ = file.seek(SeekFrom::Start(0));
        let n = file.read(&mut header).unwrap_or(0);
        let _ = file.seek(SeekFrom::Start(pos));
        let slice = &header[..n];

        if slice.len() >= 6 && &slice[..6] == b"7z\xBC\xAF\x27\x1C" {
            return ArchiveFormat::SevenZ;
        }
        if slice.len() >= 4
            && (&slice[..4] == b"PK\x03\x04"
                || &slice[..4] == b"PK\x05\x06"
                || &slice[..4] == b"PK\x07\x08")
        {
            return ArchiveFormat::Zip;
        }
        if slice.len() >= 6 && &slice[..6] == b"Rar!\x1A\x07" {
            return ArchiveFormat::Rar;
        }
        if slice.len() >= 4 && &slice[..4] == b"\x28\xB5\x2F\xFD" {
            return match Self::from_extension(hint_name) {
                ArchiveFormat::TarZst => ArchiveFormat::TarZst,
                _ => ArchiveFormat::Zst,
            };
        }
        if slice.len() >= 6 && &slice[..6] == b"\xFD7zXZ\x00" {
            return match Self::from_extension(hint_name) {
                ArchiveFormat::TarXz => ArchiveFormat::TarXz,
                _ => ArchiveFormat::Xz,
            };
        }
        if slice.len() >= 2 && &slice[..2] == b"\x1F\x8B" {
            return match Self::from_extension(hint_name) {
                ArchiveFormat::TarGz => ArchiveFormat::TarGz,
                _ => ArchiveFormat::Gz,
            };
        }
        if slice.len() >= 3 && &slice[..3] == b"BZh" {
            return match Self::from_extension(hint_name) {
                ArchiveFormat::TarBz2 => ArchiveFormat::TarBz2,
                _ => ArchiveFormat::Bz2,
            };
        }
        if slice.len() >= 4 && &slice[..4] == b"MSCF" {
            return ArchiveFormat::Cab;
        }
        if slice.len() >= 8 && &slice[..8] == b"!<arch>\n" {
            return ArchiveFormat::Deb;
        }
        if slice.len() >= 4 && &slice[..4] == b"\xED\xAB\xEE\xDB" {
            return ArchiveFormat::Rpm;
        }
        if slice.len() >= 6 && (&slice[..6] == b"070701" || &slice[..6] == b"070702") {
            return ArchiveFormat::Cpio;
        }
        // Check ISO9660 primary volume descriptor at offset 0x8001 ("CD001")
        if let Ok(_) = file.seek(SeekFrom::Start(0x8001)) {
            let mut cd = [0u8; 5];
            if file.read_exact(&mut cd).is_ok() && &cd == b"CD001" {
                let _ = file.seek(SeekFrom::Start(pos));
                return ArchiveFormat::Iso;
            }
        }
        let _ = file.seek(SeekFrom::Start(pos));
        // Check TAR ustar magic at offset 257
        if let Ok(_) = file.seek(SeekFrom::Start(257)) {
            let mut ustar = [0u8; 5];
            if file.read_exact(&mut ustar).is_ok() && &ustar == b"ustar" {
                let _ = file.seek(SeekFrom::Start(pos));
                return ArchiveFormat::Tar;
            }
        }
        let _ = file.seek(SeekFrom::Start(pos));
        Self::from_extension(hint_name)
    }
}

#[derive(Debug, Clone)]
pub struct ArchiveEntryInfo {
    pub path: String,
    pub name: String,
    pub is_dir: bool,
    pub size: u64,
    pub compressed_size: u64,
    pub crc32: u32,
    pub modified_secs: i64,
    pub is_encrypted: bool,
    pub method: String,
}

#[derive(Debug, Clone)]
pub struct CompressionConfig {
    pub format: ArchiveFormat,
    pub level: u32,         // 0=Store, 1=Fast, 5=Normal, 7=Max, 9=Ultra
    pub method: String,     // "LZMA2", "LZMA", "DEFLATE", "ZSTD", "BZIP2", "STORE"
    pub solid: bool,
    pub threads: u32,
    pub password: Option<String>,
    pub encrypt_headers: bool,
    pub split_size_bytes: u64,
    pub encoding: String,
    pub buffer_size: usize,
}

impl Default for CompressionConfig {
    fn default() -> Self {
        Self {
            format: ArchiveFormat::Zip,
            level: 5,
            method: "DEFLATE".to_string(),
            solid: true,
            threads: 4,
            password: None,
            encrypt_headers: false,
            split_size_bytes: 0,
            encoding: "UTF-8".to_string(),
            buffer_size: crate::progress::IO_BUFFER_SIZE,
        }
    }
}

/// Strictly prevents ZipSlip / directory traversal and symlink-escape outside `dest_root`.
pub fn sanitize_extract_path(dest_root: &Path, entry_path: &str) -> Option<PathBuf> {
    if entry_path.contains('\0') {
        return None;
    }
    let normalized = entry_path.replace('\\', "/");
    let mut clean = PathBuf::from(dest_root);
    let mut has_component = false;
    for comp in Path::new(&normalized).components() {
        match comp {
            Component::Normal(part) => {
                let s = part.to_string_lossy();
                if !s.is_empty() {
                    clean.push(part);
                    has_component = true;
                }
            }
            Component::CurDir => {}
            Component::ParentDir | Component::RootDir | Component::Prefix(_) => {
                return None;
            }
        }
    }
    if !has_component {
        return None;
    }
    // Symlink-escape check against canonical destination root
    if let Ok(canon_root) = dest_root.canonicalize() {
        let mut check = clean.as_path();
        while !check.exists() {
            match check.parent() {
                Some(p) => check = p,
                None => break,
            }
        }
        if let Ok(canon_existing) = check.canonicalize() {
            if !canon_existing.starts_with(&canon_root) {
                return None;
            }
        }
    }
    Some(clean)
}

/// A streaming writer that automatically splits output into `.001`, `.002`, ... volumes
/// when `split_size_bytes > 0` and `base_output_path` is provided.
pub struct SplitVolumeWriter {
    base_path: PathBuf,
    split_size: u64,
    part_index: usize,
    written_in_part: u64,
    current_writer: Option<BufWriter<File>>,
}

impl SplitVolumeWriter {
    pub fn new(base_path: PathBuf, split_size: u64, buf_size: usize) -> io::Result<Self> {
        let first_path = Self::part_path(&base_path, 1);
        let file = File::create(&first_path)?;
        Ok(Self {
            base_path,
            split_size,
            part_index: 1,
            written_in_part: 0,
            current_writer: Some(BufWriter::with_capacity(buf_size, file)),
        })
    }

    fn part_path(base: &Path, index: usize) -> PathBuf {
        let s = base.to_string_lossy();
        PathBuf::from(format!("{s}.{index:03}"))
    }

    fn rotate(&mut self) -> io::Result<()> {
        if let Some(mut w) = self.current_writer.take() {
            w.flush()?;
        }
        self.part_index += 1;
        self.written_in_part = 0;
        let next = Self::part_path(&self.base_path, self.part_index);
        let file = File::create(next)?;
        self.current_writer = Some(BufWriter::with_capacity(crate::progress::IO_BUFFER_SIZE, file));
        Ok(())
    }
}

impl Write for SplitVolumeWriter {
    fn write(&mut self, mut buf: &[u8]) -> io::Result<usize> {
        let total = buf.len();
        while !buf.is_empty() {
            let remaining_in_part = self.split_size.saturating_sub(self.written_in_part);
            if remaining_in_part == 0 {
                self.rotate()?;
            }
            let can_write = (self.split_size - self.written_in_part).min(buf.len() as u64) as usize;
            if let Some(w) = self.current_writer.as_mut() {
                w.write_all(&buf[..can_write])?;
            }
            self.written_in_part += can_write as u64;
            buf = &buf[can_write..];
        }
        Ok(total)
    }

    fn flush(&mut self) -> io::Result<()> {
        if let Some(w) = self.current_writer.as_mut() {
            w.flush()?;
        }
        Ok(())
    }
}

pub fn list_archive_fd(
    raw_fd: i32,
    hint_name: &str,
    password: Option<&str>,
    encoding: &str,
) -> EngineResult<(ArchiveFormat, Vec<ArchiveEntryInfo>)> {
    let mut file = unsafe { file_from_raw_fd(raw_fd)? };
    let fmt = ArchiveFormat::detect_from_file(&mut file, hint_name);
    let entries = match fmt {
        ArchiveFormat::Zip => zip_handler::list_zip(file, encoding)?,
        ArchiveFormat::SevenZ => sevenz_handler::list_7z(file, password)?,
        ArchiveFormat::Tar
        | ArchiveFormat::TarGz
        | ArchiveFormat::TarBz2
        | ArchiveFormat::TarXz
        | ArchiveFormat::TarZst
        | ArchiveFormat::Gz
        | ArchiveFormat::Bz2
        | ArchiveFormat::Xz
        | ArchiveFormat::Zst => tar_stream::list_tar_or_single(file, fmt, hint_name)?,
        ArchiveFormat::Rar => rar_handler::list_rar_fd(file, password)?,
        ArchiveFormat::Iso
        | ArchiveFormat::Cab
        | ArchiveFormat::Deb
        | ArchiveFormat::Rpm
        | ArchiveFormat::Cpio => container_reader::list_container(file, fmt)?,
        ArchiveFormat::Unknown => {
            return Err(EngineError::UnsupportedFormat(hint_name.to_string()));
        }
    };
    Ok((fmt, entries))
}

pub fn extract_archive_fd(
    raw_fd: i32,
    hint_name: &str,
    dest_dir: &str,
    selected_entries: Option<&[String]>,
    password: Option<&str>,
    encoding: &str,
    overwrite: bool,
    progress: Option<&OperationProgress>,
) -> EngineResult<()> {
    let mut file = unsafe { file_from_raw_fd(raw_fd)? };
    let fmt = ArchiveFormat::detect_from_file(&mut file, hint_name);
    let dest = Path::new(dest_dir);
    std::fs::create_dir_all(dest)?;

    let res = match fmt {
        ArchiveFormat::Zip => zip_handler::extract_zip(
            file,
            dest,
            selected_entries,
            password,
            encoding,
            overwrite,
            progress,
        ),
        ArchiveFormat::SevenZ => {
            sevenz_handler::extract_7z(file, dest, selected_entries, password, overwrite, progress)
        }
        ArchiveFormat::Tar
        | ArchiveFormat::TarGz
        | ArchiveFormat::TarBz2
        | ArchiveFormat::TarXz
        | ArchiveFormat::TarZst
        | ArchiveFormat::Gz
        | ArchiveFormat::Bz2
        | ArchiveFormat::Xz
        | ArchiveFormat::Zst => tar_stream::extract_tar_or_single(
            file,
            fmt,
            hint_name,
            dest,
            selected_entries,
            overwrite,
            progress,
        ),
        ArchiveFormat::Rar => {
            rar_handler::extract_rar_fd(file, dest, selected_entries, password, overwrite, progress)
        }
        ArchiveFormat::Iso
        | ArchiveFormat::Cab
        | ArchiveFormat::Deb
        | ArchiveFormat::Rpm
        | ArchiveFormat::Cpio => {
            container_reader::extract_container(file, fmt, dest, selected_entries, overwrite, progress)
        }
        ArchiveFormat::Unknown => Err(EngineError::UnsupportedFormat(hint_name.to_string())),
    };

    if let Some(p) = progress {
        match &res {
            Ok(_) => p.mark_completed(),
            Err(EngineError::Cancelled) => p.mark_cancelled(),
            Err(e) => p.mark_failed(&e.to_string()),
        }
    }
    res
}

pub fn test_archive_fd(
    raw_fd: i32,
    hint_name: &str,
    password: Option<&str>,
    encoding: &str,
    progress: Option<&OperationProgress>,
) -> EngineResult<u64> {
    let mut file = unsafe { file_from_raw_fd(raw_fd)? };
    let fmt = ArchiveFormat::detect_from_file(&mut file, hint_name);
    let res = match fmt {
        ArchiveFormat::Zip => zip_handler::test_zip(file, password, encoding, progress),
        ArchiveFormat::SevenZ => sevenz_handler::test_7z(file, password, progress),
        ArchiveFormat::Tar
        | ArchiveFormat::TarGz
        | ArchiveFormat::TarBz2
        | ArchiveFormat::TarXz
        | ArchiveFormat::TarZst
        | ArchiveFormat::Gz
        | ArchiveFormat::Bz2
        | ArchiveFormat::Xz
        | ArchiveFormat::Zst => tar_stream::test_tar_or_single(file, fmt, progress),
        ArchiveFormat::Rar => rar_handler::test_rar_fd(file, password, progress),
        ArchiveFormat::Iso
        | ArchiveFormat::Cab
        | ArchiveFormat::Deb
        | ArchiveFormat::Rpm
        | ArchiveFormat::Cpio => container_reader::test_container(file, fmt, progress),
        ArchiveFormat::Unknown => Err(EngineError::UnsupportedFormat(hint_name.to_string())),
    };
    if let Some(p) = progress {
        match &res {
            Ok(_) => p.mark_completed(),
            Err(EngineError::Cancelled) => p.mark_cancelled(),
            Err(e) => p.mark_failed(&e.to_string()),
        }
    }
    res
}

pub fn read_entry_bytes_fd(
    raw_fd: i32,
    hint_name: &str,
    entry_path: &str,
    password: Option<&str>,
    max_bytes: usize,
) -> EngineResult<Vec<u8>> {
    let mut file = unsafe { file_from_raw_fd(raw_fd)? };
    let fmt = ArchiveFormat::detect_from_file(&mut file, hint_name);
    match fmt {
        ArchiveFormat::Zip => zip_handler::read_zip_entry(file, entry_path, password, max_bytes),
        ArchiveFormat::SevenZ => sevenz_handler::read_7z_entry(file, entry_path, password, max_bytes),
        ArchiveFormat::Tar
        | ArchiveFormat::TarGz
        | ArchiveFormat::TarBz2
        | ArchiveFormat::TarXz
        | ArchiveFormat::TarZst
        | ArchiveFormat::Gz
        | ArchiveFormat::Bz2
        | ArchiveFormat::Xz
        | ArchiveFormat::Zst => {
            tar_stream::read_tar_entry(file, fmt, hint_name, entry_path, max_bytes)
        }
        ArchiveFormat::Rar => rar_handler::read_rar_entry_fd(file, entry_path, password, max_bytes),
        ArchiveFormat::Iso
        | ArchiveFormat::Cab
        | ArchiveFormat::Deb
        | ArchiveFormat::Rpm
        | ArchiveFormat::Cpio => {
            container_reader::read_container_entry(file, fmt, entry_path, max_bytes)
        }
        ArchiveFormat::Unknown => Err(EngineError::UnsupportedFormat(hint_name.to_string())),
    }
}

pub fn create_archive_from_paths(
    output_fd: Option<i32>,
    output_path: &str,
    source_paths: &[String],
    config: &CompressionConfig,
    progress: Option<&OperationProgress>,
) -> EngineResult<()> {
    let res = match config.format {
        ArchiveFormat::Zip => {
            zip_handler::create_zip(output_fd, output_path, source_paths, config, progress)
        }
        ArchiveFormat::SevenZ => {
            sevenz_handler::create_7z(output_fd, output_path, source_paths, config, progress)
        }
        ArchiveFormat::Tar
        | ArchiveFormat::TarGz
        | ArchiveFormat::TarBz2
        | ArchiveFormat::TarXz
        | ArchiveFormat::TarZst
        | ArchiveFormat::Gz
        | ArchiveFormat::Bz2
        | ArchiveFormat::Xz
        | ArchiveFormat::Zst => {
            tar_stream::create_tar_or_single(output_fd, output_path, source_paths, config, progress)
        }
        other => Err(EngineError::UnsupportedFormat(format!(
            "Archive creation not supported for {}",
            other.as_str()
        ))),
    };

    if let Some(p) = progress {
        match &res {
            Ok(_) => p.mark_completed(),
            Err(EngineError::Cancelled) => p.mark_cancelled(),
            Err(e) => p.mark_failed(&e.to_string()),
        }
    }
    res
}
