# Arca Features Guide

## 1. Archive Engine (`libarchive_core.so`)

Arca natively reads, tests, extracts, modifies, and creates archives in Rust:

- **Browse Archives In-Place**: Tap any supported archive to browse its internal directory tree (`BackendKind.ARCHIVE_VIRTUAL`) without extracting the entire file first.
- **Supported Read / Extract Formats**:
  - **ZIP** (Deflate, Store, Bzip2, Zstd, LZMA, XZ, Traditional & AES encryption)
  - **7z** (LZMA, LZMA2, Zstd, AES-256)
  - **RAR** (RAR4 & RAR5 via vendored `unrar`)
  - **TAR** (`.tar`, `.tar.gz`, `.tgz`, `.tar.bz2`, `.tbz2`, `.tar.xz`, `.txz`, `.tar.zst`, `.tzst`)
  - **Single-stream compressed files**: `.gz`, `.bz2`, `.xz`, `.zst`
  - **ISO** (`application/x-iso9660-image`)
- **Archive Creation & Modification**: Create `.zip` and `.7z` archives with configurable compression levels (`defaultZipLevel`, `default7zLevel`), password protection, optional delete-after-compression, and in-place entry modification (`modifyZipEntries`, `modify7zEntries`).
- **Filename Encoding Support**: Configurable ZIP filename encoding (`UTF-8`, `IBM866`, `windows-1251`, `Shift_JIS`, `GBK`, `Big5`, `EUC-KR`, `windows-1252`).
- **Operation Queue**: Pause, resume, and cancel active operations with live byte/entry throughput (`bytesPerSec`) via `ArchiveOperationService`.

---

## 2. File Management & Privileged Storage

- **Multi-Backend Routing**:
  - **POSIX**: Direct `/storage/emulated/0` access when `MANAGE_EXTERNAL_STORAGE` is granted.
  - **SAF (Storage Access Framework)**: Scoped tree URI access (`SafBackend`) when full storage permission is not granted or for external SD/USB providers.
  - **Shizuku**: Automatic `IShizukuFileService` Binder bridge for restricted `Android/data` and `Android/obb` directories on Android 11+.
  - **Root (`su`)**: Optional root traversal fallback configurable in **Settings → Privileged Access**.
- **File Operations**: Copy, move, rename, batch rename (`BatchRenameSheet`), create folders, pin bookmarks, sort by name/size/date/extension/type, and toggle grid/list density (`COMPACT`, `COMFORTABLE`, `SPACIOUS`).

---

## 3. APK & Split-APK Inspector and Installer

- **Single & Split Bundles**: Inspect `.apk`, `.apks`, `.xapk`, and `.apkm` files (`ApkInspectorSheet` + `ApkInstallerManager`).
- **Metadata**: View app label, package name, `versionName`, `versionCode`, `minSdk`, `targetSdk`, SHA-256 signing certificate digest, requested permissions, and split APK entries.
- **Installation**: Install single APKs and multi-APK bundles directly via Android's `PackageInstaller` session API (`InstallResultReceiver`).

---

## 4. Hashing, Storage Analyzer & Code Editor

- **Cryptographic Hasher (`FileInfoHashSheet`)**: Compute **MD5**, **SHA-1**, **SHA-256**, **SHA-512**, **BLAKE3**, and **CRC32** directly from file descriptors in Rust.
- **Storage Analyzer (`StorageAnalyzerScreen`)**: Categorizes directory usage (`archivesBytes`, `mediaBytes`, `apksBytes`, `documentsBytes`, `codeBytes`, `otherBytes`), ranks top space consumers, and detects duplicate files by BLAKE3 digest.
- **Code & Text Editor (`CodeEditorScreen`)**: View and edit text, JSON, XML, shell, and source files locally.
