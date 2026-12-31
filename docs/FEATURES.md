# Arca Features

## 1. Archive Engine (`libarchive_core.so`)

Arca handles listing, testing, extracting, modifying, and creating archives natively in Rust:

- **Browse in place**: Open any supported archive to browse its internal tree (`BackendKind.ARCHIVE_VIRTUAL`) without extracting it first.
- **Read & extract formats**:
  - **ZIP** (Deflate, Store, Bzip2, Zstd, LZMA, XZ, traditional & AES encryption)
  - **7z** (LZMA, LZMA2, Zstd, AES-256)
  - **RAR** (RAR4 & RAR5 via vendored `unrar`)
  - **TAR** (`.tar`, `.tar.gz`, `.tgz`, `.tar.bz2`, `.tbz2`, `.tar.xz`, `.txz`, `.tar.zst`, `.tzst`)
  - **Single-stream compressed files**: `.gz`, `.bz2`, `.xz`, `.zst`
  - **ISO** (`application/x-iso9660-image`)
- **Create & modify**: Create `.zip` and `.7z` archives with configurable compression levels, 7z method (`LZMA2`, `LZMA`, `PPMD`, `BZIP2`, `DEFLATE`, `COPY`), solid mode, password protection, optional delete-after-compression, and optional dedicated archive folder.
- **Legacy ZIP encoding**: `UTF-8`, `IBM866`, `windows-1251`, `Shift_JIS`, `GBK`, `Big5`, `EUC-KR`, `windows-1252`.
- **Background queue**: Pause, resume, and cancel active jobs with live speed readouts via `ArchiveOperationService`.

---

## 2. File Management & Storage Backends

- **POSIX**: Direct `/storage/emulated/0` access when `MANAGE_EXTERNAL_STORAGE` is granted.
- **SAF**: Scoped tree URI access (`SafBackend`) when full access is declined or for external SD/USB drives.
- **Shizuku**: `IShizukuFileService` Binder bridge for `Android/data` and `Android/obb` on Android 11+.
- **Root (`su`)**: Optional fallback traversal under **Settings → Privileged Access**.
- **Everyday tools**: Copy/cut with floating Paste pill, rename & batch rename (`BatchRenameSheet`), folder/file creation, async folder size calculation, pinned bookmarks, custom sort/view options, and **Super** quick-action menu (Bookmark, Protect Folder, Recycle Bin, Strata, Settings, Recent Locations).

---

## 3. Strata (Storage Analyzer & Cleaner)

Four Material 3 Expressive tabs built around safety first:

- **Overview**: Animated multi-segment storage ring, total reclaimable space, and top space consumers.
- **Tree**: Folder-by-folder drill-down with breadcrumbs, proportional lime bars, and largest files/folders views.
- **Cleaner**: 7 expandable categories (Arca Cache, empty folders, temp/junk files, stale APKs, uninstalled app leftovers, configurable stale files, and large files). **Protected folders are skipped completely by default**, with an opt-in toggle in Cleaner and Safeguards.
- **Duplicates**: 3-stage SHA-256 detection with image/video/APK previews, friendly relative paths, and one-tap keep strategies (`Keep Newest`, `Keep Oldest`, `Keep Shortest`, `Keep Primary`).
- **Safeguards**: Visual path picker (`StrataVisualPathPickerDialog`) for adding protected folders/files or scan exclusions, plus mandatory review sheet routing deletions to Recycle Bin by default.

---

## 4. Search, Recycle Bin & Built-In Viewers

- **Pre-Indexed Deep Search**: Local SQLite index (`SearchIndexStore`, on by default) updated incrementally on launch and after file ops, paired with typo-tolerant `FuzzyMatcher` ranking, hidden `.dot` file support, and optional in-archive entry search.
- **Recycle Bin (`TrashManager`, `TrashScreen`)**: Soft-deletes POSIX files/folders into `.arca_trash/` with restore (auto-rename on conflict), delete forever, and empty trash.
- **Offline Viewers**: Built-in **PDF** (`PdfRenderer`), **DOCX** (`ZipFile` + `XmlPullParser`), sandboxed **HTML** (`WebView` with JS & network off), **Images** (zoom/swipe), **Audio** (`MediaPlayer`), **Video** (`VideoView`), and **Code/Text Editor**.
- **APK & Split-APK Inspector / Installer**: Inspect `.apk`, `.apks`, `.xapk`, and `.apkm` metadata, permissions, and signing certificate SHA-256, and install via `PackageInstaller`.
- **Languages**: **English** and **বাংলা (Bengali)** with live switching in **Settings → Appearance**.
