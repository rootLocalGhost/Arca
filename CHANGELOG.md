# Changelog

All notable changes to **Arca** are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [3.2.0] - 2027-01-01

### Added
- **AndroidX Media3 (`ExoPlayer`) Video Engine**: Added lightweight `media3-exoplayer` and `media3-ui` (`1.5.1`) dependencies and rebuilt `VideoPlayerScreen` around hardware-accelerated `ExoPlayer` + `TextureView` inside `HorizontalPager` for instant startup, smooth seeking, broad format support (MP4, MKV, WebM, FLV, MPEG-TS, AAC/Opus/FLAC), and `beyondViewportPageCount = 0` so only the active video decodes.

### Changed
- **Ultra-Minimal Scrim UI for Video Player & Image Viewer**: Removed bulky opaque pill/card backgrounds from both viewers in favor of subtle edge gradient scrims with crisp white controls directly over the media, keeping full gesture support (tap for fullscreen, double-tap `±10s`, left/right vertical drag for brightness & volume, swipe left/right between items, Mute, Loop, `0.5x`–`2x` speed, and clamped zoom/pan in `ImageViewerScreen`).

## [3.1.0] - 2027-01-01

### Added
- **Material 3 Expressive Video Player**: Redesigned `VideoPlayerScreen` using hardware-accelerated `SurfaceView` + `MediaPlayer` (`prepareAsync()`, dynamic aspect ratio), `HorizontalPager` swipe navigation across the folder's full video playlist (`BrowserViewModel.openVideoPlayer`), floating top & bottom M3 Expressive controls (scrubber slider, elapsed/remaining time, Prev / `-10s` / Play-Pause / `+10s` / Next, Mute, Loop, `0.5x`–`2x` speed cycle, auto-hide), and gestures (single tap for fullscreen chrome, double-tap left/right for `±10s` seek, vertical drag left/right for brightness & volume HUD).

### Fixed
- **Image Viewer Swipe & Zoom Gestures**: Replaced unconditional `detectTransformGestures` with a custom `awaitEachGesture` handler so `HorizontalPager` smoothly swipes left/right at `1x` zoom, disables paging only while zoomed, clamps pan offsets inside bounds, auto-resets zoom when swiping away, and adds a subtle Prev / `1 / N` / Next pill.
- **Compose Lint Error**: Replaced `context.resources.configuration` in `ArcaTheme` with `LocalConfiguration.current` to fix `LocalContextConfigurationRead`.

## [3.0.0-hotfix] - 2026-12-31

### Fixed
- **Bangla (`bn`) Locale Crash**: Removed the `LocalContext` override in `ArcaTheme` (which broke Hilt `hiltViewModel()` / `Activity` lookups when opening Settings after selecting Bengali). Replaced it with a dedicated `LocalArcaLocaleResources` + `arcaString()` helper so in-app language switching works cleanly without crashing.
- **PDF Viewer Memory Safety**: Fixed `PdfViewerScreen` eagerly pre-rendering up to 80 full-resolution bitmaps into RAM; replaced with lazy on-demand rendering backed by a mutex-guarded 6-page `LruCache`.

### Changed
- **Top-Right Progress & Indexing Indicator**: Moved active operation progress (compress/extract/copy/move with Pause/Resume/Cancel menu) and background search indexing status directly into the top-right corner of the `TopAppBar` (where **Arca** appears), freeing vertical UI space.
- **Refined Built-In Viewers**:
  - **PDF**: Lazy page cache, page counter + file size subtitle, elevated page cards, and floating zoom pill (`-` / `100%` / `+`).
  - **DOCX**: Word count + size subtitle, `A-` / `A+` font-size buttons, styled heading hierarchy, and comfortable reading measure.
  - **HTML**: Offline sandbox subtitle, reload button, `useWideViewPort` + `loadWithOverviewMode`.
  - **Audio**: Non-blocking `prepareAsync()`, loading spinner, loop toggle, playback speed cycle (`1x`–`2x`), and elapsed/remaining time readouts.
  - **Video**: Tap-to-toggle immersive top bar, file size subtitle, and playback error fallback message.

## [3.0.0] - 2026-12-31

### Added
- **Full Runtime Wiring of ZArchiver-Parity Settings**:
  - `fontScale` (`SMALL` / `NORMAL` / `LARGE`) now scales UI typography app-wide via `LocalDensity` in `ArcaTheme`.
  - `backgroundStyle` (`DEFAULT` / `ELEVATED` / `PURE_SURFACE`) now updates the active color scheme surface dynamically.
  - `toolbarTintMode` (`SURFACE` / `PRIMARY_CONTAINER` / `PRIMARY`) now styles the browser `TopAppBar` with automatic contrast-matched icons and title tint.
  - `semiTransparentFab` now applies translucency to `BottomExpressivePill` and `FloatingPastePill`.
  - `fileTapBehavior` (`OPEN_INTERNAL` / `OPEN_EXTERNAL` / `SHOW_MENU`) is now enforced on single-tap in `BrowserViewModel.onNodeClicked`.
  - `sevenZMethod`, `sevenZSolidMode`, and `useArchiveFolder` / `defaultArchiveFolder` are now applied in `compressNodeQuick` and `openCreateArchiveSheetForNodes`.
  - `showFavoritesPanel` now toggles the Pinned Bookmarks section in `QuickJumpSheet` (**Super**).
- **Live SQLite Search Index Hooks**: `BrowserViewModel` now calls `SearchIndexStore.upsertSingleFile()` and `removePath()` directly after creating folders/files, renaming, and deleting so indexed search results stay immediately up to date.
- **Bengali (বাংলা) Localization**: Added `values-bn/strings.xml` (45 translated strings matching `values/strings.xml`) and live locale switching in `ArcaTheme`, trimming the Language picker to real supported options (**System**, **English**, **বাংলা**).
- **Interactive Paste & File Icon Themes**: Wired `interactivePaste` into `BrowserViewModel.pasteClipboard()` and `fileIconTheme` (`TONAL` / `COLORFUL` / `OUTLINED` / `MINIMAL`) into `SegmentedFileRow`.
- **Visual Pickers Across All Settings Paths**: Replaced the remaining raw `OutlinedTextField` path inputs (**Home Folder**, **Store New Archives In**, and **Custom Background Image**) in `SettingsHubScreen` with the shared `StrataVisualPathPickerDialog`.

### Fixed
- **CI Workflow Triggers**: Updated `.github/workflows/ci.yml` so CI runs only on `v*` tag pushes and manual `workflow_dispatch` rather than every commit on `main` (added `workflow_dispatch` to `release.yml` as well).
- **v2.6.0 Release Build Error**: Verified `SearchIndexStore.kt` includes the exhaustive `SearchFileType.CODE` branch (fixed in `8f9f798`, now included in `v3.0.0`).

## [2.7.0] - 2026-12-31

### Added
- **ZArchiver-Parity Settings (Smart Defaults)**: Added complete parity across **General**, **Appearance**, **Archive Engine**, and **Privileged Access** (skipping Plugins): External Archive Opening Action (wired in `MainActivity`), File Opening Action, Interactive Paste, Use a Folder to Store Archives / default archive folder, Language selector, Toolbar Color, Background style & custom image path, File Icon Theme, Font Size, Favorites Panel, Semi-Transparent FAB, Fast Scrolling, 7z Compression Method (`LZMA2`/`LZMA`/`PPMD`/`BZIP2`/`DEFLATE`/`COPY`), 7z Solid Mode, Force Allow All Compression Levels, Combine Operations by Pipe, Root Access Type (`Auto`/`Shizuku`/`Su`/`None`), Privileged File Operations toggle, and Fix SELinux Context toggle.

### Fixed
- **SearchIndexStore Exhaustive Branch**: Added the missing `SearchFileType.CODE` branch in `SearchIndexStore.buildFileTypeClause()` and separated code extensions cleanly from `DOCUMENTS`.

## [2.6.0] - 2026-12-31

### Added
- **Local SQLite Search Pre-Indexing (ON by Default)**: Added `SearchIndexStore` (`arca_search_index.db`) with incremental directory timestamp tracking, batched transactions, symlink & `.arca_trash` skipping, and instant `FuzzyMatcher`-ranked search hits. Users can toggle pre-indexing, view indexed item/folder counts and timestamps, or **Rebuild** / **Clear** the index from **Settings → General → Instant Search Index**.
- **Duplicate File Previews**: Strata's **Duplicates** tab now renders image, video (with play overlay), and APK icon previews in group headers alongside a compact `Save X` pill and mobile-friendly truncated filenames for non-previewable files.
- **Visual Protected & Excluded Path Picker**: Replaced manual path text fields in **Strata Safeguards** and **Settings → Strata & Safeguards** with a shared visual `StrataVisualPathPickerDialog` featuring quick-jump chips (`Internal`, `Download`, `DCIM`, `Documents`, `Pictures`, `Music`, `Movies`, `Android`), Up navigation, one-tap **Protect Here / Exclude Here**, and per-item toggles.
- **Protect Current Folder in Super Menu**: Added a **Protect / Protected** toggle action right next to **Bookmark** and **Recycle Bin** in `QuickJumpSheet` (marking built-in defaults as `Protected*`).
- **Cleaner Protected-Folder Skip Toggle**: Strata Cleaner now completely skips descending into protected folders by default (`includeProtectedInCleaner = false`), with an opt-in **Scan protected folders** toggle in both the Cleaner tab and Safeguards sheet (protected items remain never auto-selected).
- **Friendly Relative Path Helpers**: Added `formatFriendlyPath()` and `formatFriendlyParent()` to strip `/storage/emulated/0/` across Strata, Settings, and the Super menu.

### Changed
- **Settings Sub-Pages Redesign**: Rebuilt every Settings sub-page (`General`, `Appearance`, `File List`, `Archive Engine`, `Strata & Safeguards`, `Privileged Access`) to match the calm, segmented Material 3 Expressive aesthetic of the main Settings Hub — removing nested group cards in favor of primary section headers and `SegmentedListItem` stacks.

### Tests
- **StrataEngineTest**: Updated cleaner assertions to verify protected folders and files are skipped by default and included (never auto-selected) when `includeProtectedFolders = true`.

## [2.5.0] - 2026-12-31

### Added
- **Fast, Deep, Typo-Tolerant & Archive-Aware Search**: Added `FuzzyMatcher` (Optimal String Alignment Damerau-Levenshtein typo tolerance, path-aware segment matching, wildcard globbing, and camelCase/word-boundary subsequence ranking) and parallel `DeepSearchEngine` with unlimited traversal depth, hidden `.dot` file/folder discovery, incremental batched results, and in-archive entry search (`NativeArchiveEntryProvider`, `In Archives` and `Deep` filter chips, and direct preview/open of archive search hits).
- **Strata System Cleaner (4-Tab Redesign)**: Rebranded and overhauled Analyzer & Cleaner into **Strata** with four Material 3 Expressive tabs: **Overview** (animated multi-segment storage ring gauge, reclaimable readout, quick stat cards, and top space consumers), **Tree** (interactive folder-by-folder drill-down with breadcrumb navigation, inline proportional lime fill bars, and `Folder Tree` / `Largest Files` / `Largest Folders` views), **Cleaner** (7 expandable categories: Arca Cache, topmost empty folders, temp/log files, stale & installed APKs, uninstalled `Android/data` & `Android/obb` leftovers, configurable `30d/60d/90d/180d` old/unused files, and large files), and **Duplicates** (3-stage SHA-256 detection with `Keep Newest`, `Keep Oldest`, `Keep Shortest`, and `Keep Primary` strategies).
- **Accidental Deletion Safeguards**: Added `PathProtectionPolicy` (protecting critical system/media folders and personal documents/media from auto-selection), `StrataReviewDeleteSheet` (requiring explicit path/count/size review and routing to Recycle Bin `.arca_trash` by default with an opt-in permanent delete switch), and user-managed Protected Paths and Excluded Scan Paths in `StrataProtectionSheet`, `SettingsHubScreen` (**Strata & Safeguards**), `FolderActionSheet`, and `FileActionSheet`.
- **Global Animations & Transitions Toggle**: Added `animationsEnabled` (ON by default) in **Settings → Appearance → Workspace & Navigation** backed by `SnappyMotionScheme` so users can switch between expressive spring motion and instant transitions, plus disabling logo and splash animations when turned off.
- **Unit Tests**: Added 5 JUnit 4 test suites covering `FuzzyMatcher`, `DeepSearchEngine`, `PathProtectionPolicy`, `StrataEngine`, and `TrashManager`.

### Changed
- **Strata Rebrand Across Navigation**: Replaced user-facing `"Analyzer & Cleaner"` / `"Cleaner"` labels in `QuickJumpSheet` (**Super**) and `StrataScreen` with **Strata**.
- **SAF & Shizuku Search Fallback**: Added bounded recursive SAF/Shizuku directory search with `FuzzyMatcher` ranking and location hints in `SegmentedFileRow`.

### Fixed
- **Compile & Nullability Fixes**: Added missing `@Composable` annotation on `categoryVisuals`, moved its call inside `LazyListScope.item`, added safe `OsaScratch` fallback in `FuzzyMatcher`, removed redundant Elvis on non-null `packageName` in `AndroidStrataAdapters`, and switched `TrashScreen` to `Icons.AutoMirrored.Rounded.InsertDriveFile`.

## [2.1.0] - 2026-12-29

### Added
- **Recycle Bin / Trash**: Soft-delete POSIX files and folders into `.arca_trash/` with a `trash_index.json` manifest, symlink-safe sizing, **Restore** (with auto-rename on conflict), **Delete Forever**, and **Empty Trash** (`TrashManager`, `TrashScreen`).
- **Built-in Viewers & Players**: Zero-dependency offline viewers for **PDF** (`PdfRenderer` with pinch-to-zoom & page counter), **DOCX** (`ZipFile` + `XmlPullParser` with selectable text), **HTML** (sandboxed offline `WebView` with JS & network disabled + View Source), **Audio** (`MediaPlayer` with seek & ±10s controls), and **Video** (`VideoView` with `MediaController`).
- **Super Menu Expansion**: Renamed Quick Jump to **Super** with **Bookmark Folder** toggle, **Recycle Bin** shortcut (with item count), **Android/data**, **Android/media**, **Root (/)**, and a **Clear** button for Recent Locations.

### Changed
- **Compact Permanent Top Bar**: Switched browser header to a permanent single-row `TopAppBar` with right-side **Arca** branding shown exclusively at the Internal Storage root, and hid the back arrow at root.
- **Immersive Status Bar**: Hidden the Android status bar via `WindowInsetsControllerCompat` (`BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`) and matched cold-start `windowBackground` in `themes.xml` (`#F7F9F4` light / `#0D110A` dark).
- **Circular Bottom Pill & Notification Fill**: Styled **Super** and **Search** as circular `40.dp` buttons matching **+**, removed `"Paste"` text from `FloatingPastePill`, removed duplicate Copy/Cut count badges from `ExpressiveSelectionToolbar`, and replaced the capsule bottom bar with a smooth full-capsule background fill indicator.

### Fixed
- **Bottom Bar Jump**: Replaced stacked `AnimatedVisibility` blocks with a single `AnimatedContent` (with hoisted M3 Expressive `motionScheme` specs) so switching between the bottom pill and selection toolbar happens smoothly in place.
- **Grid Recycling Performance**: Added `contentType` to `LazyVerticalGrid` items in `BrowserScreen` matching `LazyColumn`.

## [2.0.0] - 2026-12-28

### Added
- **Signature Arca Lime Theme**: New default Material 3 Expressive palette across **Light** (`#F7F9F4` / `#B8F229` / `#3B6300`), **Dark** (`#0D110A` / `#C3FF38`), and **Black (AMOLED)** (`#000000` / `#C3FF38`) modes, with optional Material You dynamic wallpaper colors in Settings.
- **Redesigned Brand Identity**: New adaptive launcher icon, updated animated `ArcaDynamicLogo`, refreshed `assets/icon.svg` and `assets/icon.png`, and a clean animated `assets/hero.svg` banner with reduced-motion support.
- **Floating Paste Pill UX**: Copy/Cut now stages the clipboard, clears selection immediately, returns to the normal bottom pill, and shows a compact `FloatingPastePill` above the bottom bar on the right with a corner count `Badge`.
- **Async Folder Size Calculation**: `FileInfoHashSheet` now calculates folder size, file count, and subfolder count asynchronously with live progress, symlink-loop protection, and virtual archive folder support.
- **In-App Changelog & What's New**: Bundled `CHANGELOG.md` viewer accessible from Settings with a one-time **What's New** sheet after updates.
- **Automated Version Management**: Single-source-of-truth `version.properties` with automatic monotonic `versionCode` derivation (`MAJOR * 10000 + MINOR * 100 + PATCH`), Gradle `verifyVersionSync` / `syncChangelogAsset`, and release tag validation in CI.

### Changed
- **M3 Expressive Motion & Shapes**: Adopted `MaterialTheme.motionScheme.fastSpatialSpec()` / `fastEffectsSpec()` for bottom bar and paste pill transitions, and aligned `ExpressiveShapes` to `4 / 12 / 16 / 20 / 28.dp`.
- **Dependencies & Native Core**: Updated Android/Gradle and Rust dependencies and rebuilt `libarchive_core.so` and `libsevenz_rust2.so` (`arm64-v8a` and `x86_64`).
- **Documentation & Agent Guides**: Expanded `README.md` with project history, versioning guide, and feedback links; added `.agents/` guides and checklist.

### Fixed
- **Settings Persistence**: Unified `SettingsRepository` decoding via `decodeSettings(prefs)` so changing any setting no longer resets `matchThemeFolderColor` or `searchBarPosition`.
- **Thread Safety & Cancellation**: Replaced top-level `SimpleDateFormat` with `java.time.format.DateTimeFormatter`, added cancellation support to `FileBackend.copyOrMove` and `ArchiveOperationService`, and cleaned up ViewModel jobs in `onCleared()`.
- **UI & Security Hardening**: Wired breadcrumb copy confirmation capsule, moved clipboard conflict checks off the Main thread, resolved real MIME types when sharing, disabled `allowBackup`, removed unused `foregroundServiceType="dataSync"`, and tightened `ShizukuUserService.runShellCommand()` filtering.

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
