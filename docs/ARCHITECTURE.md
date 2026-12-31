# Arca Architecture

Arca (`com.arca.expressive`) is an offline-first Android file manager and archive engine combining a **Jetpack Compose Material 3 Expressive** UI with a **Rust JNI core** (`archive_core`).

---

## 1. Repository Layout

```text
Arca/
├── version.properties                   # Single source of truth for versionName / versionCode
├── app/
│   ├── build.gradle.kts                 # AGP 9.5.3, NDK 28, cargoBuildRelease, syncChangelogAsset
│   └── src/main/
│       ├── AndroidManifest.xml          # Offline permissions, ShizukuProvider, FileProvider, Service
│       ├── aidl/com/arca/expressive/
│       │   └── IShizukuFileService.aidl # Binder IPC interface for privileged I/O
│       ├── jniLibs/                     # Prebuilt arm64-v8a & x86_64 16KB-aligned .so
│       ├── res/
│       │   ├── values/strings.xml       # English resources
│       │   └── values-bn/strings.xml    # Bengali (বাংলা) resources
│       └── java/com/arca/expressive/
│           ├── MainActivity.kt          # Edge-to-edge host, intent routing, permission gate
│           ├── ZApplication.kt          # Hilt @HiltAndroidApp entry point
│           ├── core/
│           │   └── NativeArchiveEngine.kt
│           ├── data/
│           │   ├── SettingsRepository.kt
│           │   └── ChangelogRepository.kt
│           ├── di/AppModule.kt
│           ├── installer/               # ApkInstallerManager, InstallResultReceiver
│           ├── search/                  # FuzzyMatcher, DeepSearchEngine, SearchIndexStore, NativeArchiveEntryProvider
│           ├── service/                 # ArchiveOperationService
│           ├── storage/                 # StorageRepository, FileBackend, SafBackend, ShizukuBackend, FdBridge, TrashManager
│           ├── strata/                  # StrataModels, StrataEngine, PathProtectionPolicy, AndroidStrataAdapters
│           └── ui/
│               ├── browser/             # BrowserScreen, BrowserControls, SegmentedFileRow
│               ├── components/          # ArcaDynamicLogo
│               ├── model/               # BrowserModels, AppRoute, ActiveSheet, ClipboardMode
│               ├── screens/             # ArcaSplashScreen, TrashScreen
│               ├── settings/            # SettingsHubScreen
│               ├── sheets/              # Action sheets, QuickJumpSheet (Super), ChangelogSheet, etc.
│               ├── strata/              # StrataScreen (Overview, Tree, Cleaner, Duplicates)
│               ├── theme/               # Color.kt, Theme.kt, Type.kt
│               ├── util/                # FormatUtils.kt
│               ├── viewers/             # Pdf, Docx, Html, Image, Audio, Video, CodeEditor
│               └── viewmodel/           # BrowserViewModel, SettingsViewModel
└── rust-core/
    ├── Cargo.toml                       # archive_core cdylib (edition 2024, rustc >= 1.93)
    ├── vendor/unrar_sys/
    └── src/
        ├── lib.rs                       # Panic-guarded JNI entry points
        ├── progress.rs                  # Atomic progress, pause/resume, cancel
        └── engine/                      # zip, sevenz, rar, tar_stream, container_reader, hasher
```

---

## 2. State & Data Flow

1. **UI Layer**: `MainActivity` observes `AppSettings`, route, sheet, and pane state from `BrowserViewModel` and `SettingsViewModel` using `collectAsStateWithLifecycle()`.
2. **Storage Routing**: `StorageRepository` routes operations across `POSIX`, `SHIZUKU`, `SAF`, `ROOT`, or `ARCHIVE_VIRTUAL`.
3. **Search**: `BrowserViewModel` maintains a local SQLite index (`SearchIndexStore`) updated incrementally on launch and directly after file create/rename/delete operations, pairing it with `FuzzyMatcher` scoring and `DeepSearchEngine` for live fallback and archive-entry search.
4. **Strata**: `StrataEngine` runs iterative symlink-safe folder scans, reclaimable analysis (skipping protected paths by default), and 3-stage SHA-256 duplicate detection.
5. **Background Jobs**: Long-running compression, extraction, copy, move, and test tasks run in `ArchiveOperationService` with progress polling and cancellation support.

---

## 3. Zero-Copy File Descriptor Bridge (`FdBridge`)

Rather than passing large archives across JNI as byte arrays, `FdBridge` opens a `ParcelFileDescriptor` from POSIX, Shizuku Binder IPC, or `ContentResolver`, detaches the raw fd (`detachFd()`), and hands sole ownership to Rust (`File::from_raw_fd(fd)`). All JNI calls in `rust-core/src/lib.rs` run inside `panic::catch_unwind` (`run_guarded`).

---

## 4. Theming & Localization (`ArcaTheme`)

`ArcaTheme` (`ui/theme/Theme.kt`) configures:
- **Signature Arca Lime** default palette across Light (`#F7F9F4`), Dark (`#0D110A`), and Black (`#000000`), with optional Material You dynamic wallpaper colors on Android 12+.
- **Runtime Preferences**: Applies `contrastLevel`, `backgroundStyle`, `fontScale` (`LocalDensity`), `animationsEnabled` (`MotionScheme.expressive()` vs. `SnappyMotionScheme`), and live locale switching (`SYSTEM`, `en`, `bn`) via `LocalContext`.
- **Shapes**: `4.dp`, `12.dp`, `16.dp`, `20.dp`, `28.dp`.
