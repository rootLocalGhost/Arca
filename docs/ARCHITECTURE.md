# Arca Architecture

Arca (`com.arca.expressive`) is an offline-first Android archive manager and file explorer combining a **Jetpack Compose Material 3 Expressive** UI layer with a **Rust JNI native core** (`archive_core`).

---

## 1. Repository & Package Structure

```text
Arca/
├── app/
│   ├── build.gradle.kts                 # AGP 9.5.3, NDK 28, cargoBuildRelease task
│   ├── proguard-rules.pro
│   └── src/main/
│       ├── AndroidManifest.xml          # Permissions, ShizukuProvider, FileProvider, Service
│       ├── aidl/com/arca/expressive/
│       │   └── IShizukuFileService.aidl # Binder IPC interface for privileged I/O
│       ├── jniLibs/                     # Prebuilt arm64-v8a & x86_64 16KB-aligned .so
│       └── java/com/arca/expressive/
│           ├── MainActivity.kt          # Edge-to-edge host, intent handling, permission gate
│           ├── ZApplication.kt          # Hilt @HiltAndroidApp entry point
│           ├── core/
│           │   └── NativeArchiveEngine.kt   # JNI bindings to libarchive_core.so
│           ├── data/
│           │   └── SettingsRepository.kt    # DataStore Preferences & AppSettings model
│           ├── di/
│           │   └── AppModule.kt             # Hilt singleton bindings
│           ├── installer/
│           │   ├── ApkInstallerManager.kt   # Single & Split-APK inspector + PackageInstaller
│           │   └── InstallResultReceiver.kt # PackageInstaller status receiver
│           ├── service/
│           │   └── ArchiveOperationService.kt # Foreground service (dataSync) for queued jobs
│           ├── storage/
│           │   ├── StorageRepository.kt     # Unified storage router & virtual archive browsing
│           │   ├── StorageNode.kt           # Unified file/archive entry model
│           │   ├── FdBridge.kt              # Zero-copy ParcelFileDescriptor.detachFd() bridge
│           │   ├── FileBackend.kt           # Standard POSIX java.io.File backend
│           │   ├── SafBackend.kt            # DocumentFile / Storage Access Framework backend
│           │   ├── ShizukuBackend.kt        # Binder client to ShizukuUserService
│           │   └── ShizukuUserService.kt    # Privileged process service (Android/data & obb)
│           └── ui/
│               ├── browser/                 # BrowserScreen, BrowserControls, SegmentedFileRow
│               ├── components/              # ArcaDynamicLogo
│               ├── model/                   # BrowserModels, AppRoute, ActiveSheet, ClipboardMode
│               ├── screens/                 # ArcaSplashScreen
│               ├── settings/                # SettingsHubScreen
│               ├── sheets/                  # Action sheets, BatchRename, CreateArchive, ApkInspector
│               ├── theme/                   # Color.kt, Theme.kt, Type.kt (M3 Expressive)
│               ├── util/                    # FormatUtils.kt
│               ├── viewers/                 # CodeEditorScreen, StorageAnalyzerScreen
│               └── viewmodel/               # BrowserViewModel, SettingsViewModel
└── rust-core/
    ├── Cargo.toml                       # archive_core cdylib (edition 2024, rustc >= 1.93)
    ├── vendor/unrar_sys/                # Vendored UnRAR C++ source & build bindings
    └── src/
        ├── lib.rs                       # Panic-guarded JNI entry points
        ├── progress.rs                  # Atomic operation progress, pause/resume, cancellation
        └── engine/
            ├── mod.rs                   # Format dispatch & ArchiveFormat / CompressionConfig
            ├── container_reader.rs      # Unified container listing/extraction/testing
            ├── zip_handler.rs           # ZIP read/write/modify (Deflate, Bzip2, Zstd, LZMA, XZ, AES)
            ├── sevenz_handler.rs        # 7z read/write/modify (LZMA2, Zstd, AES-256)
            ├── rar_handler.rs           # RAR v4/v5 extraction via unrar
            ├── tar_stream.rs            # TAR + gzip/bzip2/xz/zstd streaming
            └── hasher.rs                # MD5, SHA-1, SHA-256, SHA-512, BLAKE3, CRC32 & Analyzer
```

---

## 2. State & Data Flow

1. **UI Layer (Compose)**: `MainActivity` collects `AppSettings` and UI state via `BrowserViewModel` and `SettingsViewModel` (`collectAsStateWithLifecycle()`).
2. **Domain / Storage Layer**: `StorageRepository` determines the appropriate `BackendKind` (`POSIX`, `SHIZUKU`, `SAF`, `ROOT`, or `ARCHIVE_VIRTUAL`) for any path or `Uri`.
3. **Background Execution**: Long-running compression, extraction, copy, move, and verification tasks are dispatched through `ArchiveOperationService` (a `LifecycleService` with `foregroundServiceType="dataSync"`), polling `NativeArchiveEngine` progress snapshots (`ProgressSnapshot`) with pause, resume, and cancel support.

---

## 3. Zero-Copy File Descriptor Bridge (`FdBridge`)

Instead of copying large archives across the JNI boundary as `ByteArray`s, `FdBridge` opens a `ParcelFileDescriptor` from:
- `ParcelFileDescriptor.open(...)` for POSIX paths,
- `ShizukuBackend.openFileSync(...)` over `IShizukuFileService` Binder IPC for `Android/data` and `Android/obb`, or
- `ContentResolver.openFileDescriptor(uri, ...)` for SAF URIs.

`FdBridge` calls `.detachFd()` and passes the raw integer file descriptor to Rust (`libarchive_core.so`), where Rust takes sole ownership via `File::from_raw_fd(fd)` (and `memmap2` where applicable). Every JNI function in `rust-core/src/lib.rs` is wrapped in `panic::catch_unwind` (`run_guarded`) to translate Rust panics into safe `RuntimeException`s rather than crashing the JVM.

---

## 4. Theming Pipeline (Material 3 Expressive)

`ArcaTheme` (`ui/theme/Theme.kt`) wraps `MaterialExpressiveTheme` with:
- **`MotionScheme.expressive()`**: Spring-based expressive transitions.
- **Dynamic Color & Seeded Palettes**: Uses `dynamicDarkColorScheme` / `dynamicLightColorScheme` on Android 12+ when enabled, or `buildSeedColorScheme` (`ui/theme/Color.kt`) across 6 preset seeds (`Teal`, `Indigo`, `Emerald`, `Amber`, `Plum`, `Crimson`).
- **Contrast Adjustment**: `applyContrast` interpolates foreground/background tokens for `STANDARD`, `MEDIUM`, and `HIGH` contrast levels.
- **Typography & Shapes**: `ExpressiveTypography` (`ui/theme/Type.kt`) backed by `google_sans_flex_rounded.ttf`, paired with `ExpressiveShapes` (`6.dp` to `32.dp`).
