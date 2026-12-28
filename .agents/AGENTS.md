# Arca — Agent Instructions

This file provides repository context, conventions, and guardrails for AI coding agents working on **Arca**.

## Project Overview

- **What it is**: Offline-first Android archive engine and file manager (modern ZArchiver replacement).
- **Package / Application ID**: `com.arca.expressive`
- **Stack**:
  - **UI**: Kotlin `2.3.20`, Jetpack Compose (BOM `2025.05.00`), Material 3 Expressive (`1.5.0`), Material 3 Adaptive, Hilt (`2.61`), DataStore Preferences, Coil 3 (`3.1.0`).
  - **Privileged I/O**: POSIX, Storage Access Framework (SAF), Shizuku (`13.1.5` via `IShizukuFileService.aidl`), optional root (`su`) traversal.
  - **Native Core**: `rust-core/` (`libarchive_core.so`) compiled via `cargo-ndk` with 16 KB ELF page alignment (`arm64-v8a`, `x86_64`).
  - **Build**: AGP `9.5.3`, Java `21`, `compileSdk = 37`, `minSdk = 29`, `targetSdk = 36`, NDK `28.0.13004108`.
- **Offline Guarantee**: Never add `INTERNET` permission.

## Repository Map

- `version.properties` — **Single source of truth** for `VERSION_MAJOR`, `VERSION_MINOR`, `VERSION_PATCH`.
- `CHANGELOG.md` — Keep-a-Changelog release history (synced automatically into `app/src/main/assets/CHANGELOG.md` by Gradle `syncChangelogAsset`; the generated copy is gitignored).
- `app/src/main/java/com/arca/expressive/`
  - `MainActivity.kt` — App host, permission gate, sheet router, one-time "What's New" sheet on version upgrade, `InstallResultReceiver` event collector.
  - `data/SettingsRepository.kt` — DataStore preferences. Always decode via `decodeSettings(prefs)` so reads and `update()` never drift apart.
  - `data/ChangelogRepository.kt` — Keep-a-Changelog parser reading `assets/CHANGELOG.md`.
  - `service/ArchiveOperationService.kt` — Bound service running archive and copy/move jobs with cancellation support.
  - `storage/` — `FileBackend`, `SafBackend`, `ShizukuBackend`, `ShizukuUserService`, `FdBridge`, `StorageRepository`.
  - `ui/theme/` — Signature Arca Lime theme (`Color.kt`, `Theme.kt`, `Type.kt`).
  - `ui/browser/` — `BrowserScreen`, `BrowserControls`, `SegmentedFileRow`.
  - `ui/components/ArcaDynamicLogo.kt` — Animated theme-aware logo.
  - `ui/sheets/` — Bottom sheets (`FolderActionSheet`, `FileInfoHashSheet`, `ChangelogSheet`, etc.).
  - `ui/viewmodel/BrowserViewModel.kt` — Main browser state, clipboard, async folder size, watchers, search.
- `assets/` — Brand assets (`hero.svg`, `icon.svg`, `icon.png`). Do **not** put version numbers inside `assets/hero.svg`.

## Design System Rules (Signature Arca Lime + Material 3 Expressive)

- **Default Theme**: Signature Lime (`dynamicColor = false`, `seedColorArgb = 0xFFB8F229L`). Users can opt into Material You dynamic colors in Settings.
- **Theme Modes** (`darkModeOverride`): `0` = System (default), `1` = Light (`#F7F9F4`), `2` = Dark (`#0D110A`), `3` = Black/AMOLED (`#000000`).
- **Key Lime Tokens**:
  - Light: `primary = #3B6300` (readable ink/icons), `primaryContainer = #B8F229` with `#141F0D` ink, `secondaryContainer = #E9F9C6`.
  - Dark / Black: `primary = #C3FF38` with `#0D110A` / `#000000` ink.
- **Motion**: Use `MaterialTheme.motionScheme.fastSpatialSpec()` for geometry/movement and `fastEffectsSpec()` for opacity/color.
- **Quiet Surfaces**: Avoid nesting cards around every row/bullet. Keep `MaterialShapes` badges for hero headers and category icons.
- **Copy/Cut/Paste UX**: Copy/Cut stages the clipboard, clears selection immediately, returns to `BottomExpressivePill`, and shows `FloatingPastePill` above the bottom bar on the right with a corner count badge.

## Versioning Rules (Critical)

Never hardcode `versionCode` or `versionName` in `app/build.gradle.kts`.

1. Edit `version.properties` (`VERSION_MAJOR`, `VERSION_MINOR`, `VERSION_PATCH`).
2. `versionCode` is derived automatically as `MAJOR * 10000 + MINOR * 100 + PATCH` (e.g. `1.5.0` → `10500`).
3. Add a matching `## [X.Y.Z] - YYYY-MM-DD` section at the top of `CHANGELOG.md`.
4. Verify with `./gradlew verifyVersionSync`.
5. Release CI (`.github/workflows/release.yml`) rejects tags where the git tag, `version.properties`, and `CHANGELOG.md` disagree.

## Security Guardrails

- Keep `android:allowBackup="false"` in `AndroidManifest.xml`.
- Always POSIX single-quote arguments passed to `su` or Shizuku shell commands and preserve the strict allowlist in `ShizukuUserService.runShellCommand()`.
- Skip symlinks during recursive directory scans (`computeTotalSize`, folder size calculation, cleaner).
- Avoid blocking the Main thread with `File.exists()` / recursive enumeration; use `Dispatchers.IO`.
- Use thread-safe `java.time.format.DateTimeFormatter` instead of `SimpleDateFormat`.

## Build & Verification Commands

```bash
# Version & changelog sync check
./gradlew verifyVersionSync

# Android build & checks (skip Cargo rebuild when prebuilt jniLibs are current)
SKIP_CARGO_BUILD=true ./gradlew testDebugUnitTest lintDebug assembleDebug

# Full Rust + Android build
./gradlew testDebugUnitTest lintDebug assembleDebug
cargo test --manifest-path rust-core/Cargo.toml
cargo clippy --manifest-path rust-core/Cargo.toml --all-targets
```

## Git Conventions

- Use **focused, granular Conventional Commits** (`feat:`, `fix:`, `security:`, `style:`, `docs:`, `chore:`, `ci:`, `build:`).
- Keep commits logically scoped and leave the working tree clean.
