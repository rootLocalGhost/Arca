# Arca — Project & Agent Memory History

This log captures major architectural, UX, and branding decisions so future agents have continuity across sessions.

## 2026-12-07 — v1.0.0 Initial Release
- Built offline-first Material 3 Expressive file manager in Jetpack Compose + Hilt + DataStore.
- Integrated Rust JNI native archive engine (`rust-core` / `libarchive_core.so`) supporting ZIP, 7z, RAR (v4/v5), TAR variants, GZIP, BZIP2, XZ, ZSTD, and ISO with 16 KB ELF page alignment.
- Added zero-copy `FdBridge`, Shizuku (`Android/data` & `Android/obb`) / SAF / optional root backends, APK & split-APK inspector/installer, cryptographic hasher, storage analyzer, and built-in code editor.

## 2026-12-11 — v1.5.0 Feature & Hardening Release
- Added zoomable `ImageViewerScreen`, integrated Cleaner tab (`StorageAnalyzerScreen`), `QuickJumpSheet` separated from `StorageSwitcherSheet`, file-type/wildcard/fuzzy/recursive search, and **Open With...** chooser.
- Added delete confirmation, unsaved-changes guard, and `OverwriteConflict` dialogs.
- Overhauled `SettingsHubScreen` with `MaterialShapes` badges.
- Security hardening: POSIX single-quote escaping, `ShizukuUserService.runShellCommand` allowlist, ZipSlip & symlink guards in Rust, 2 MB cap in `CodeEditor`.
- Switched license to PolyForm Noncommercial 1.0.0 and added explicit release signing verification in GitHub Actions.

## 2026-12-28 — Polish Pass, Signature Lime Rebrand & Release Automation
### UX & M3 Expressive
- **Copy/Cut/Paste Redesign**: Removed the extra close-button step. Tapping Copy or Cut in `ExpressiveSelectionToolbar` now stages the clipboard, clears selection immediately, returns to `BottomExpressivePill`, and surfaces `FloatingPastePill` above the bottom bar on the right with a corner count `Badge`. Added corner count badges on the Copy/Cut icons inside the selection toolbar.
- **Async Folder Size**: Replaced hardcoded `"-"` in `FileInfoHashSheet` with live, cancellable async folder-size calculation (bytes + file/folder counts, symlink-loop safe, works for virtual archive folders too). Added copy confirmation capsules and Clear button for expected-hash comparison.
- **Motion & Shapes**: Migrated bottom bar and paste pill animations to `MaterialTheme.motionScheme.fastSpatialSpec()` / `fastEffectsSpec()`. Aligned `ExpressiveShapes` to `4 / 12 / 16 / 20 / 28.dp`.

### Bug Fixes, Performance & Security
- Fixed silent reset bug in `SettingsRepository.update()` (missing `MATCH_THEME_FOLDER_COLOR` and `SEARCH_BAR_POS` reads) by introducing a single `decodeSettings(prefs)` helper.
- Replaced non-thread-safe top-level `SimpleDateFormat` instances in `FormatUtils.kt` with `java.time.format.DateTimeFormatter`.
- Wired previously empty `onPathCopied` callback on `InteractiveBreadcrumbBar`.
- Moved clipboard conflict checking (`File.exists()`) off Main thread onto `Dispatchers.IO`.
- Added cancellation support (`isCancelled`) to `FileBackend.copyOrMove` and `ArchiveOperationService`, plus proper `onDestroy()` / `onCleared()` cleanup.
- Switched `FileBackend.computeTotalSize` to iterative traversal skipping symlinks.
- Resolved real MIME types in `BrowserViewModel.shareNode()`.
- Hardened `AndroidManifest.xml` (`android:allowBackup="false"`, removed unused `foregroundServiceType="dataSync"` from bound service) and tightened `ShizukuUserService.runShellCommand` character filtering.

### In-App Changelog & Automated Versioning
- Added `ChangelogParser` (`ChangelogRepository.kt`) and `ChangelogSheet` (M3 Expressive `SoftBurst` hero header + semantic section pills), accessible from Settings and shown once automatically after app updates via `lastSeenVersionCode`.
- Added root `version.properties` as single source of truth; `app/build.gradle.kts` derives `versionName` and monotonic `versionCode` (`major * 10000 + minor * 100 + patch`, `1.5.0` → `10500`).
- Added Gradle `syncChangelogAsset` (auto-copies `CHANGELOG.md` to gitignored `app/src/main/assets/CHANGELOG.md`), `verifyVersionSync`, and tag-consistency check in `.github/workflows/release.yml`.

### Signature Arca Lime Theme & Brand Redesign
- Implemented hand-tuned Signature Lime M3 color schemes (`#B8F229` / `#C3FF38` / `#F7F9F4` / `#0D110A` / `#000000`) as the default theme (`dynamicColor = false`), with optional Material You toggle.
- Added **Black (AMOLED)** as theme mode `3` alongside System (`0`), Light (`1`), and Dark (`2`).
- Redesigned adaptive launcher icon (`ic_app_logo_bg.xml`, `ic_app_logo_fg.xml`), `ArcaDynamicLogo.kt`, `assets/icon.svg`, and README badges.
- Replaced cluttered `assets/arca-hero.svg` with clean, animated, version-free `assets/hero.svg` with `prefers-reduced-motion` support.
