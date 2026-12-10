# Changelog

All notable changes to **Arca** are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [1.5.0] - 2026-12-11

### Added
- **Zoomable Image Viewer**: Full-screen gallery with `HorizontalPager`, pinch-to-zoom (`1x`–`5x`), double-tap zoom, EXIF metadata overlay, **Open With...**, and **Share**.
- **Integrated Storage Cleaner (`StorageAnalyzerScreen`)**: Dedicated **Cleaner** tab with `MaterialShapes` category badges (`APP_CACHE`, `TEMP_JUNK`, `EMPTY_FOLDERS`, `OLD_APKS`, `LARGE_FILES`) and **Overview** / **Duplicates** tabs.
- **Quick Jump Navigation Hub (`QuickJumpSheet`)**: Separated bottom pill (`Quick Jump`: Smart Folders, Recent History, Pinned Bookmarks, Analyzer & Cleaner, Settings) from the top breadcrumb **Storage Volumes & Backends** switcher.
- **File-Type, Wildcard, Fuzzy & Recursive Search**: Search filter chips (`All`, `Archives`, `APKs`, `Images`, `Videos`, `Audio`, `Docs`, `Code`, `Folders`), `*`/`?` globbing, multi-token matching, and recursive subfolder/archive search.
- **Open With... & Expanded File Types**: System `Intent.createChooser` with MIME mapping for external apps, plus expanded audio, document, image, video, and code extensions.
- **Safety Dialogs & Overwrite Policy**: Delete confirmation dialog with item count and total size, unsaved-changes guard in `CodeEditorScreen`, and interactive `OverwriteConflict` resolution (`Auto-Rename`, `Skip`, `Overwrite`).
- **Selection-Mode Creation**: Create new folders, files, and archives directly from `ExpressiveSelectionToolbar`.

### Changed
- **Material 3 Expressive Overhaul**: Redesigned `SettingsHubScreen` with `MaterialShapes` category badges, grouped `SettingsGroupCard` containers, and `SegmentedSwitchGroup` rows; updated loading/empty/error states to `ContainedLoadingIndicator` and `MaterialShapes` badges.
- **Quiet & Bounded Status Capsule**: Fixed `ArcaDynamicCapsule` pill width and removed noisy status pills for routine actions.

### Fixed
- **APK Installer Launch**: Collected `InstallResultReceiver.events` in `MainActivity` to launch `PackageInstaller` `STATUS_PENDING_USER_ACTION` confirmation intents, and fixed split-APK cache/session leaks and Shizuku FD inspection fallback in `ApkInstallerManager`.
- **Instant Folder Rename**: Applied optimistic UI updates in `renameNodeSingle` and removed synchronous `file.list()?.size` enumeration and duplicate `Os.lstat()` calls in `FileBackend.list()`.
- **Security Hardening**: Added POSIX single-quote escaping for `su`/`Shizuku` commands, allowlisted `ShizukuUserService.runShellCommand`, hardened `sanitize_extract_path` against ZipSlip and symlink escapes, skipped non-regular TAR entries, and capped `CodeEditor` reads at 2 MB.
- **Concurrency & Copy Safety**: Fixed same-directory self-truncation and directory self-recursion in `FileBackend.copyOrMove`, made `BrowserViewModel.updatePane` atomic, and cancelled stale `refreshPane` jobs.

## [1.0.0] - 2026-12-07

### Added
- **Material 3 Expressive UI**: Jetpack Compose interface with `MotionScheme.expressive()`, `Google Sans Flex Rounded` typography, Dynamic Color, 6 preset seed palettes, and 3 contrast levels.
- **Rust Native Archive Core (`archive_core`)**: High-speed JNI engine supporting ZIP, 7z, RAR (v4/v5), TAR (`.tar.gz`, `.tar.bz2`, `.tar.xz`, `.tar.zst`), GZIP, BZIP2, XZ, ZSTD, and ISO containers with 16 KB ELF page alignment (`arm64-v8a` and `x86_64`).
- **Zero-Copy File Descriptor Bridge (`FdBridge`)**: Streams archives directly from detached POSIX, SAF, and Shizuku file descriptors.
- **Privileged Storage Backends**: Unified browser supporting POSIX, SAF, Shizuku (`Android/data` and `Android/obb`), and optional root traversal.
- **APK & Split-APK Inspector / Installer**: Inspect and install `.apk`, `.apks`, `.apkm`, and `.xapk` bundles via `PackageInstaller`.
- **Cryptographic Hashing & Storage Analyzer**: Compute MD5, SHA-1, SHA-256, SHA-512, BLAKE3, and CRC32 digests, analyze storage categories, and detect duplicate files.
- **Built-in Code & Text Editor**: View and edit text and configuration files locally.
