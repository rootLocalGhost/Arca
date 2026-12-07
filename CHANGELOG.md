# Changelog

All notable changes to **Arca** are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [1.0.0] - 2026-12-07

### Added
- **Material 3 Expressive UI**: Jetpack Compose interface with `MotionScheme.expressive()`, `Google Sans Flex Rounded` typography, Dynamic Color, 6 preset seed palettes, and 3 contrast levels.
- **Rust Native Archive Core (`archive_core`)**: High-speed JNI engine supporting ZIP, 7z, RAR (v4/v5), TAR (`.tar.gz`, `.tar.bz2`, `.tar.xz`, `.tar.zst`), GZIP, BZIP2, XZ, ZSTD, and ISO containers with 16 KB ELF page alignment (`arm64-v8a` and `x86_64`).
- **Zero-Copy File Descriptor Bridge (`FdBridge`)**: Streams archives directly from detached POSIX, SAF, and Shizuku file descriptors.
- **Privileged Storage Backends**: Unified browser supporting POSIX, SAF, Shizuku (`Android/data` and `Android/obb`), and optional root traversal.
- **APK & Split-APK Inspector / Installer**: Inspect and install `.apk`, `.apks`, `.apkm`, and `.xapk` bundles via `PackageInstaller`.
- **Cryptographic Hashing & Storage Analyzer**: Compute MD5, SHA-1, SHA-256, SHA-512, BLAKE3, and CRC32 digests, analyze storage categories, and detect duplicate files.
- **Built-in Code & Text Editor**: View and edit text and configuration files locally.
