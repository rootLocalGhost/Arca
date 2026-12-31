<div align="center">

<img src="assets/hero.svg" alt="Arca Hero Banner" width="100%" />

<br />

[![Version](https://img.shields.io/badge/version-2.6.0-B8F229?style=for-the-badge&labelColor=0D110A)](CHANGELOG.md)
[![Platform](https://img.shields.io/badge/Android-10%20%E2%80%93%2016%20(API%2029%E2%80%9336)-C3FF38?style=for-the-badge&labelColor=0D110A)](app/build.gradle.kts)
[![License](https://img.shields.io/badge/License-PolyForm--Noncommercial--1.0.0-E9F9C6?style=for-the-badge&labelColor=0D110A)](LICENSE)
[![CI](https://img.shields.io/github/actions/workflow/status/arca-app/arca/ci.yml?branch=main&style=for-the-badge&label=CI&labelColor=0D110A&color=C3FF38)](.github/workflows/ci.yml)

**Arca** is a high-performance, offline-first archive engine and file manager for Android, built with **Jetpack Compose Material 3 Expressive** and a **Rust JNI native core** (`archive_core`).

</div>

---

## Screenshots

<div align="center">
  <img src="assets/screenshots/main_screen.png" alt="Arca Main Browser" width="18%" />
  <img src="assets/screenshots/folder_actions.png" alt="File Actions Sheet" width="18%" />
  <img src="assets/screenshots/zip_actions.png" alt="Archive Actions Sheet" width="18%" />
  <img src="assets/screenshots/data_folder.png" alt="Android/data via Shizuku" width="18%" />
  <img src="assets/screenshots/root_folder.png" alt="Root Traversal" width="18%" />
</div>

---

## Key Features

- **Native Rust Archive Engine (`libarchive_core.so`)**: Multi-threaded listing, extraction, testing, modification, and creation across **ZIP** (Deflate, Bzip2, Zstd, LZMA, XZ, AES), **7z** (LZMA2, Zstd, AES-256), **RAR** (v4/v5 extraction), **TAR** (`.tar`, `.tar.gz`, `.tgz`, `.tar.bz2`, `.tar.xz`, `.tar.zst`), **GZIP**, **BZIP2**, **XZ**, **ZSTD**, and **ISO** containers.
- **Zero-Copy File Descriptor Bridge**: Opens archives directly over POSIX/SAF/Shizuku file descriptors (`nativeListArchiveFd`, `nativeExtractArchiveFd`) without copying gigabyte archives into app cache.
- **Privileged Storage Backends**: Seamless switching between **POSIX**, **Storage Access Framework (SAF)**, **Shizuku** (`Android/data` & `Android/obb` via `IShizukuFileService.aidl`), and optional **Root (`su`)** traversal.
- **APK & Split-APK Inspector + Installer**: Inspect package metadata, signatures, and split APKs, and install `.apk`, `.apks`, `.apkm`, and `.xapk` bundles via `PackageInstaller`.
- **Cryptographic Hashing & Storage Analyzer**: Compute **MD5**, **SHA-1**, **SHA-256**, **SHA-512**, **BLAKE3**, and **CRC32** checksums, analyze directory space by category, and detect duplicate files by BLAKE3 hash.
- **Built-in Code & Text Viewer/Editor**: Inspect and edit configuration, script, and source files directly on-device.
- **In-App Changelog & What's New**: Root `CHANGELOG.md` is bundled at build time and viewable in **Settings → What's New & Changelog**, with a one-time summary sheet after updates.
- **16 KB Page-Size Ready**: Compiled with `-Wl,-z,max-page-size=16384` and `useLegacyPackaging = false` for modern Android devices (`arm64-v8a` and `x86_64`).

---

## Design System (Material 3 Expressive)

Arca uses `MaterialExpressiveTheme` with `MotionScheme.expressive()` and custom typography (`ArcaFontFamily` backed by `google_sans_flex_rounded.ttf`).

| Token / Category | Specification |
| --- | --- |
| **Dynamic Color** | Material You wallpaper extraction on Android 12+ (`API 31+`) |
| **Seed Presets** | Teal (`#006A6A`), Indigo (`#3F51B5`), Emerald (`#1B6D38`), Amber (`#8C5000`), Plum (`#7D4E9A`), Crimson (`#B3261E`) |
| **Contrast Levels** | `STANDARD`, `MEDIUM` (`+25%` lerp), `HIGH` (`+55%` lerp) |
| **Expressive Shapes** | `extraSmall = 6.dp`, `small = 12.dp`, `medium = 16.dp`, `large = 24.dp`, `extraLarge = 32.dp` |
| **Typography** | `Google Sans Flex Rounded` across `displaySmall` (36sp) down to `labelSmall` (11sp) |
| **Folder Styles** | `ROUNDED_TONAL`, `CLASSIC_OUTLINED`, `EXPRESSIVE_PILL` |

---

## Tech Stack

| Layer | Technologies |
| --- | --- |
| **UI & App** | Kotlin `2.3.20`, Jetpack Compose (BOM `2025.05.00`), Material 3 Expressive (`1.5.0`), Material 3 Adaptive, Hilt (`2.61`), DataStore Preferences, Coil 3 (`3.1.0`) |
| **Privileged I/O** | Shizuku API/Provider (`13.1.5`), DocumentFile / SAF, `FileProvider`, `PackageInstaller` |
| **Native Core** | Rust `edition = "2024"` (`rust-version = "1.93"`), `jni`, `zip`, `sevenz-rust2`, `tar`, `zstd`, `liblzma`, `bzip2`, `flate2`, `unrar`, `blake3`, `sha2`, `sha1`, `md-5`, `crc32fast`, `rayon`, `memmap2` |
| **Build & Toolchain** | AGP `9.5.3`, Java `21`, Android NDK `28.0.13004108`, `cargo-ndk` |

---

## Permissions Audit

Arca requests **no `INTERNET` permission** and operates 100% offline.

<details>
<summary>Expand AndroidManifest.xml permissions &amp; providers audit</summary>

| Permission / Component | Scope | Purpose |
| --- | --- | --- |
| `READ_EXTERNAL_STORAGE` | `maxSdkVersion="32"` | Read shared storage on Android 10–12L |
| `WRITE_EXTERNAL_STORAGE` | `maxSdkVersion="29"` | Write shared storage on Android 10 |
| `MANAGE_EXTERNAL_STORAGE` | Android 11+ | Full local file & archive management across `/storage/emulated/0` |
| `WAKE_LOCK` | Background service | Keep `ArchiveOperationService` alive during long compress/extract jobs |
| `REQUEST_INSTALL_PACKAGES` | Installer | Trigger `PackageInstaller` sessions for `.apk`, `.apks`, `.apkm`, `.xapk` |
| `QUERY_ALL_PACKAGES` | Inspector | Inspect installed packages and resolve APK metadata |
| `rikka.shizuku.ShizukuProvider` | `INTERACT_ACROSS_USERS_FULL` | Bind `ShizukuUserService` for `Android/data` & `Android/obb` access |
| `androidx.core.content.FileProvider` | `exported="false"` | Grant scoped temporary URIs for opening/installing files |

</details>

---

## Local Build Instructions

### Prerequisites

- **JDK 21**
- **Android SDK** (`compileSdk 37`, `minSdk 29`, `targetSdk 36`) & **Android NDK `28.0.13004108`**
- **Rust** (`>= 1.93`) with targets `aarch64-linux-android` and `x86_64-linux-android`, plus [`cargo-ndk`](https://github.com/bbqsrc/cargo-ndk)

### Build

```bash
# 1. Build native Rust libraries + Android debug APK
./gradlew assembleDebug

# 2. Or skip Cargo rebuild when prebuilt jniLibs are up to date
SKIP_CARGO_BUILD=true ./gradlew assembleDebug

# 3. Run unit tests & Rust tests
./gradlew testDebugUnitTest
cargo test --manifest-path rust-core/Cargo.toml

# 4. Update all dependencies of you want
cargo update --manifest-path rust-core/Cargo.toml; .\gradlew.bat :app:compileDebugKotlin -PbuildRust=false
```

See [docs/BUILD_AND_RELEASE.md](docs/BUILD_AND_RELEASE.md) for release signing, reproducible builds, and Orion Store packaging.

### Versioning & Releasing

Arca uses a single source of truth in [`version.properties`](version.properties):

1. Update `VERSION_MAJOR`, `VERSION_MINOR`, and `VERSION_PATCH` in `version.properties`.
2. Add the matching `## [X.Y.Z] - YYYY-MM-DD` section at the top of [`CHANGELOG.md`](CHANGELOG.md).
3. Run `./gradlew verifyVersionSync` to confirm everything matches.

`versionCode` is derived automatically as `MAJOR * 10000 + MINOR * 100 + PATCH` (for example, `1.5.0` → `10500`), so Android and Orion Store upgrades can never fail due to a forgotten `versionCode` bump. The release workflow also blocks any tag push where the git tag, `version.properties`, and `CHANGELOG.md` do not match.

---

## Project History

Arca started as a modern, offline-first replacement for traditional Android archive managers like ZArchiver—combining a Material 3 Expressive Jetpack Compose interface with a fast, memory-safe Rust JNI engine.

- **v1.0.0 (2026-12-07)** — Initial public release featuring the Rust `archive_core` engine (ZIP, 7z, RAR v4/v5, TAR, GZIP, BZIP2, XZ, ZSTD, ISO), zero-copy file descriptor bridge, Shizuku/SAF/Root backends, APK/split-APK inspector & installer, cryptographic hasher, storage analyzer, and built-in code editor.
- **v1.5.0 (2026-12-11)** — Added zoomable image viewer, integrated storage cleaner with `MaterialShapes` badges, Quick Jump navigation hub, file-type/fuzzy/recursive search, **Open With...** chooser, overwrite conflict & delete confirmation dialogs, SettingsHubScreen overhaul, and major security/concurrency hardening (ZipSlip/symlink guards, POSIX shell escaping, atomic pane updates).

See [`CHANGELOG.md`](CHANGELOG.md) for the complete release history.

---

## Feedback & Reporting Issues

Found a bug, performance bottleneck, or have a feature idea? Your feedback helps make Arca better!

- **Bug Reports**: Open an issue using the [Bug Report template](https://github.com/arca-app/arca/issues/new?template=bug_report.yml). Please include your Android version, device model, Arca version (visible in **Settings**), storage backend (`POSIX` / `SAF` / `Shizuku` / `Root`), and steps to reproduce.
- **Feature Requests**: Submit an idea via the [Feature Request template](https://github.com/arca-app/arca/issues/new?template=feature_request.yml).
- **Security Vulnerabilities**: Please do **not** open a public issue. Follow the responsible disclosure guidance in [`SECURITY.md`](SECURITY.md).
- **Pull Requests**: Check [`docs/CONTRIBUTING.md`](docs/CONTRIBUTING.md) before opening a PR.

---

## Documentation

- [Architecture](docs/ARCHITECTURE.md) — Package layout, MVVM/Hilt flow, Storage backends, JNI bridge, and Material 3 Expressive theming
- [Features Guide](docs/FEATURES.md) — Detailed walkthrough of archive formats, Shizuku/SAF, APK inspector, and storage analyzer
- [Privacy & Security](docs/PRIVACY_AND_SECURITY.md) — Offline guarantees, path traversal protection, and permission audit
- [Build & Release](docs/BUILD_AND_RELEASE.md) — Local builds, signing environment variables, CI/CD, and Orion Store metadata
- [Contributing](docs/CONTRIBUTING.md) — Branching, commit conventions, and pre-PR verification checklist
