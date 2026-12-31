<div align="center">

<img src="assets/hero.svg" alt="Arca Hero Banner" width="100%" />

<br />

[![Version](https://img.shields.io/badge/version-3.0.0--hotfix-B8F229?style=for-the-badge&labelColor=0D110A)](CHANGELOG.md)
[![Platform](https://img.shields.io/badge/Android-10%20%E2%80%93%2016%20(API%2029%E2%80%9336)-C3FF38?style=for-the-badge&labelColor=0D110A)](app/build.gradle.kts)
[![License](https://img.shields.io/badge/License-AGPL--3.0-E9F9C6?style=for-the-badge&labelColor=0D110A)](LICENSE)
[![CI](https://img.shields.io/github/actions/workflow/status/rootLocalGhost/Arca/ci.yml?style=for-the-badge&label=CI&labelColor=0D110A&color=C3FF38)](.github/workflows/ci.yml)

**Arca** is a fast, offline-first file manager and archive tool for Android, built with **Jetpack Compose Material 3 Expressive** and a **Rust JNI core** (`archive_core`).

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

## What Arca Does

- **Rust Archive Engine (`libarchive_core.so`)**: Browse, extract, test, modify, and create **ZIP** (Deflate, Bzip2, Zstd, LZMA, XZ, AES), **7z** (LZMA2, Zstd, AES-256), **RAR** (v4/v5 extraction), **TAR** (`.tar`, `.tar.gz`, `.tgz`, `.tar.bz2`, `.tar.xz`, `.tar.zst`), **GZIP**, **BZIP2**, **XZ**, **ZSTD**, and **ISO** archives.
- **Zero-Copy File Descriptors**: Opens archives directly over POSIX, SAF, or Shizuku file descriptors (`nativeListArchiveFd`, `nativeExtractArchiveFd`) instead of copying gigabyte files into cache.
- **Strata (Storage Analyzer & Cleaner)**: Four tabs — **Overview** (storage ring & top categories), **Tree** (folder drill-down with proportional bars), **Cleaner** (7 categories, skips protected folders by default with an opt-in toggle), and **Duplicates** (3-stage SHA-256 detection with media/APK previews).
- **Pre-Indexed Deep Search**: Local SQLite index (`SearchIndexStore`, on by default) paired with typo-tolerant `FuzzyMatcher` scoring and optional in-archive entry search.
- **Recycle Bin**: Soft-deletes POSIX files and folders into `.arca_trash/` with restore and auto-rename conflict handling.
- **Built-in Offline Viewers**: Open **PDF**, **DOCX**, sandboxed **HTML**, **Images**, **Audio**, **Video**, and **code/text files** without leaving the app.
- **Shizuku, SAF & Root Support**: Access `Android/data` and `Android/obb` via Shizuku (`IShizukuFileService.aidl`), external storage via SAF, or optional `su` traversal.
- **APK & Split-APK Inspector / Installer**: Inspect metadata, permissions, and signatures, and install `.apk`, `.apks`, `.apkm`, and `.xapk` bundles via `PackageInstaller`.
- **Languages**: Available in **English** and **বাংলা (Bengali)** with live in-app switching.
- **16 KB Page-Size Ready**: Built with `-Wl,-z,max-page-size=16384` and `useLegacyPackaging = false` for modern Android devices (`arm64-v8a` and `x86_64`).

---

## Signature Lime Theme

Arca defaults to its own **Signature Lime** palette across **Light**, **Dark**, and **Black (AMOLED)** modes, following your system theme. Material You dynamic wallpaper colors are available as an optional toggle in **Settings → Appearance**.

| Token / Mode | Light | Dark | Black (AMOLED) |
| --- | --- | --- | --- |
| **Canvas** | `#F7F9F4` | `#0D110A` | `#000000` |
| **Surface** | `#FFFFFF` | `#151C10` | `#0A0A0A` |
| **Lime Accent** | `#B8F229` | `#C3FF38` | `#C3FF38` |
| **Shapes** | `4.dp` / `12.dp` / `16.dp` / `20.dp` / `28.dp` | — | — |
| **Motion** | `MotionScheme.expressive()` (toggleable to instant in Settings) | — | — |

---

## Tech Stack

| Layer | Technologies |
| --- | --- |
| **UI & App** | Kotlin `2.3.20`, Jetpack Compose (BOM `2025.05.00`), Material 3 Expressive (`1.5.0`), Hilt (`2.61`), DataStore Preferences, Coil 3 (`3.1.0`) |
| **Privileged I/O** | Shizuku API/Provider (`13.1.5`), DocumentFile / SAF, `FileProvider`, `PackageInstaller` |
| **Native Core** | Rust `edition = "2024"` (`rust-version = "1.93"`), `jni`, `zip`, `sevenz-rust2`, `tar`, `zstd`, `liblzma`, `bzip2`, `flate2`, `unrar`, `blake3`, `sha2`, `sha1`, `md-5`, `crc32fast`, `rayon`, `memmap2` |
| **Build & Toolchain** | AGP `9.5.3`, Java `21`, Android NDK `28.0.13004108`, `cargo-ndk` |

---

## Permissions

Arca declares **no `INTERNET` permission** and works completely offline.

<details>
<summary>AndroidManifest.xml permissions &amp; providers</summary>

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

## Build Locally

### Prerequisites

- **JDK 21**
- **Android SDK** (`compileSdk 37`, `minSdk 29`, `targetSdk 36`) & **Android NDK `28.0.13004108`**
- **Rust** (`>= 1.93`) with `aarch64-linux-android` and `x86_64-linux-android` targets, plus [`cargo-ndk`](https://github.com/bbqsrc/cargo-ndk)

```bash
# Full build (Rust native core + Android debug APK)
./gradlew assembleDebug

# Skip Cargo rebuild when prebuilt jniLibs are already up to date
SKIP_CARGO_BUILD=true ./gradlew assembleDebug

# Run unit tests (Android + Rust)
./gradlew testDebugUnitTest
cargo test --manifest-path rust-core/Cargo.toml

# Optional: update Rust dependencies and compile Kotlin only
cargo update --manifest-path rust-core/Cargo.toml
./gradlew :app:compileDebugKotlin -PbuildRust=false
```

See [docs/BUILD_AND_RELEASE.md](docs/BUILD_AND_RELEASE.md) for release signing and CI details.

### Versioning

Versions live in one place: [`version.properties`](version.properties).

1. Update `VERSION_MAJOR`, `VERSION_MINOR`, and `VERSION_PATCH`.
2. Add the matching `## [X.Y.Z] - YYYY-MM-DD` section at the top of [`CHANGELOG.md`](CHANGELOG.md).
3. Run `./gradlew verifyVersionSync` to confirm everything lines up.

`versionCode` is computed automatically as `MAJOR * 10000 + MINOR * 100 + PATCH` (for example, `3.0.0` → `30000`). Both CI and release workflows trigger only on `v*` tag pushes or manual runs.

---

## History

Arca started as a modern, offline replacement for classic Android archive managers like ZArchiver—built around Jetpack Compose Material 3 Expressive and a Rust JNI core.

- **v1.0.0 – v1.5.0**: Initial Rust archive engine, zero-copy FD bridge, Shizuku/SAF/Root backends, APK inspector/installer, code editor, image viewer, Quick Jump, and security hardening.
- **v2.0.0 – v2.1.0**: Signature Lime theme (Light/Dark/Black), redesigned branding, floating Paste pill, async folder sizes, in-app changelog, **Super** menu, Recycle Bin, and built-in PDF/DOCX/HTML/Audio/Video viewers.
- **v2.5.0 – v2.7.0**: **Strata** 4-tab System Cleaner, accidental-deletion safeguards, typo-tolerant deep & archive search, SQLite pre-indexing, duplicate previews, visual path picker, Settings sub-pages redesign, and ZArchiver-parity settings.
- **v3.0.0**: Runtime wiring for font scale, background style, toolbar tint, FAB translucency, file tap behavior, 7z method/solid mode, interactive paste, file icon themes, live search index hooks, and **Bengali (বাংলা)** localization.

See [`CHANGELOG.md`](CHANGELOG.md) for the full release log.

---

## Feedback & Issues

- **Bug Reports**: [Open a bug report](https://github.com/rootLocalGhost/Arca/issues/new?template=bug_report.yml) with your Android version, device model, Arca version, storage backend (`POSIX` / `SAF` / `Shizuku` / `Root`), and steps to reproduce.
- **Feature Requests**: [Suggest a feature](https://github.com/rootLocalGhost/Arca/issues/new?template=feature_request.yml).
- **Security Issues**: Please report privately using the steps in [`SECURITY.md`](SECURITY.md).
- **Contributing**: See [`docs/CONTRIBUTING.md`](docs/CONTRIBUTING.md) before opening a pull request.

---

## Documentation

- [Architecture](docs/ARCHITECTURE.md) — Package layout, storage backends, JNI bridge, and theming
- [Features](docs/FEATURES.md) — Archive formats, Strata, search, Recycle Bin, viewers, and APK tools
- [Privacy & Security](docs/PRIVACY_AND_SECURITY.md) — Offline design, JNI safety, and permission audit
- [Build & Release](docs/BUILD_AND_RELEASE.md) — Local builds, signing, and GitHub Actions workflows
- [Contributing](docs/CONTRIBUTING.md) — Commit conventions and pre-PR checks

---

## License

Arca is licensed under the **GNU Affero General Public License v3.0 (AGPL-3.0)**. See [`LICENSE`](LICENSE) for the full text.
