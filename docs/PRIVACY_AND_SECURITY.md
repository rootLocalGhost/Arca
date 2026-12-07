# Privacy & Security

## 1. 100% Offline, Local-First Architecture

- **Zero Network Permissions**: `app/src/main/AndroidManifest.xml` does **not** declare `android.permission.INTERNET` or `ACCESS_NETWORK_STATE`. Arca cannot transmit files, filenames, hashes, crash logs, or telemetry over the network.
- **Local Preferences Only**: User preferences and pinned bookmarks are stored locally on-device via Jetpack DataStore (`arca_prefs`).
- **No Analytics or Ad SDKs**: No third-party tracking, crash-reporting, or advertising libraries are included in `gradle/libs.versions.toml` or `app/build.gradle.kts`.

---

## 2. Native Memory & JNI Safety

- **Panic Isolation**: All JNI entry points in `rust-core/src/lib.rs` execute inside `panic::catch_unwind` (`run_guarded`), converting unexpected Rust panics into Java `RuntimeException`s instead of aborting the process.
- **Zero-Copy File Descriptors**: `FdBridge` transfers ownership of detached POSIX file descriptors (`detachFd()`) to Rust without duplicating sensitive file contents in intermediate heap buffers.
- **Encrypted Archives**: Passwords entered for `.zip` (AES / ZipCrypto) and `.7z` (AES-256) archives are held in memory only for the duration of the operation and are never persisted to disk.

---

## 3. Android Permissions & Components Audit

| Permission / Component | Justification |
| --- | --- |
| `MANAGE_EXTERNAL_STORAGE` | Required for full local file and archive management across shared storage on Android 11+. Users may decline and fall back to scoped SAF access. |
| `READ_EXTERNAL_STORAGE` (`maxSdkVersion="32"`) | Legacy storage read access on Android 10–12L. |
| `WRITE_EXTERNAL_STORAGE` (`maxSdkVersion="29"`) | Legacy storage write access on Android 10. |
| `WAKE_LOCK` | Prevents CPU sleep during active foreground `ArchiveOperationService` jobs. |
| `REQUEST_INSTALL_PACKAGES` | Enables `PackageInstaller` sessions when the user explicitly installs an `.apk`, `.apks`, `.apkm`, or `.xapk` file. |
| `QUERY_ALL_PACKAGES` | Allows `ApkInstallerManager` to inspect package metadata and signatures for APK inspection. |
| `rikka.shizuku.ShizukuProvider` | Protected by `android.permission.INTERACT_ACROSS_USERS_FULL`; communicates with the user-authorized Shizuku service for `Android/data` and `Android/obb`. |
| `androidx.core.content.FileProvider` | `exported="false"`, `grantUriPermissions="true"`; issues scoped temporary URIs for opening or installing files. |
| `InstallResultReceiver` | `exported="false"`; receives `PackageInstaller` session results internally. |

---

## 4. Reproducible & Clean APK Packaging

- `app/build.gradle.kts` sets `dependenciesInfo { includeInApk = false; includeInBundle = false }` so Google Play's encrypted dependency metadata block is omitted from release APKs.
- Native libraries (`libarchive_core.so`) are packaged with `useLegacyPackaging = false` and 16 KB ELF page alignment (`-Wl,-z,max-page-size=16384`).
