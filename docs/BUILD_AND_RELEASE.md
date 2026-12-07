# Build & Release Guide

## 1. Prerequisites

| Tool | Required Version / Notes |
| --- | --- |
| **JDK** | Java 21 (`JavaVersion.VERSION_21`) |
| **Android SDK** | `compileSdk = 37`, `targetSdk = 36`, `minSdk = 29` |
| **Android NDK** | `28.0.13004108` |
| **Rust Toolchain** | `>= 1.93` (`edition = "2024"`) with `aarch64-linux-android` & `x86_64-linux-android` targets |
| **cargo-ndk** | Required when building `rust-core` from source (`cargo install cargo-ndk`) |

---

## 2. Local Development Builds

### Full Build (Rust + Kotlin)

```bash
./gradlew assembleDebug
```

`app/build.gradle.kts` automatically invokes `cargoBuildRelease` (`cargo ndk -t arm64-v8a -t x86_64 --platform 29 -o app/src/main/jniLibs build --release`) with 16 KB ELF page alignment (`-Wl,-z,max-page-size=16384`) before `preBuild`.

### Fast Kotlin-Only Build (Using Prebuilt `jniLibs`)

If `app/src/main/jniLibs/` already contains up-to-date `.so` binaries and you only modified Kotlin/Compose code:

```bash
SKIP_CARGO_BUILD=true ./gradlew assembleDebug
# or
./gradlew assembleDebug -PbuildRust=false
```

### Tests & Linting

```bash
# Rust unit tests
cargo test --manifest-path rust-core/Cargo.toml

# Android unit tests
./gradlew testDebugUnitTest

# Android Lint
./gradlew lintDebug
```

---

## 3. Release Builds & Signing

Release builds enable R8 minification and resource shrinking (`isMinifyEnabled = true`, `isShrinkResources = true`).

### Local Signing

Create a gitignored `keystore.properties` or pass Gradle/environment properties:

```bash
./gradlew assembleRelease \
  -Pandroid.injected.signing.store.file=/path/to/release.jks \
  -Pandroid.injected.signing.store.password="$KEYSTORE_PASSWORD" \
  -Pandroid.injected.signing.key.alias="$KEY_ALIAS" \
  -Pandroid.injected.signing.key.password="$KEY_PASSWORD"
```

### CI/CD Signing Environment Variables

The GitHub Actions release workflow (`.github/workflows/release.yml`) triggers on `v*` tags and expects:

| Secret | Description |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | Base64-encoded `.jks` / `.keystore` file (decoded to a temporary file and deleted after signing) |
| `ANDROID_KEYSTORE_PASSWORD` | Keystore password |
| `ANDROID_KEY_ALIAS` | Signing key alias |
| `ANDROID_KEY_PASSWORD` | Key password |

If `ANDROID_KEYSTORE_BASE64` is not configured, the release workflow skips signing and produces an unsigned release APK alongside `SHA256SUMS.txt`.

---

## 4. Orion Store & F-Droid / Open-Source Packaging

- Fastlane metadata lives under `fastlane/metadata/android/en-US/` (`title.txt`, `short_description.txt`, `full_description.txt`, and `changelogs/<versionCode>.txt`).
- `dependenciesInfo.includeInApk = false` and `dependenciesInfo.includeInBundle = false` are configured in `app/build.gradle.kts` for clean, reproducible APKs.
- Each GitHub Release publishes the APK(s) and `SHA256SUMS.txt` for verification.
