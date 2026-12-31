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

## 2. Local Builds

### Full Build (Rust + Kotlin)

```bash
./gradlew assembleDebug
```

`app/build.gradle.kts` runs `cargoBuildRelease` (`cargo ndk -t arm64-v8a -t x86_64 --platform 29 -o app/src/main/jniLibs build --release`) with 16 KB ELF page alignment (`-Wl,-z,max-page-size=16384`) before `preBuild`.

### Kotlin-Only Build (Prebuilt `jniLibs`)

```bash
SKIP_CARGO_BUILD=true ./gradlew assembleDebug
# or
./gradlew assembleDebug -PbuildRust=false
```

### Tests & Lint

```bash
cargo test --manifest-path rust-core/Cargo.toml
./gradlew verifyVersionSync
./gradlew testDebugUnitTest
./gradlew lintDebug
```

---

## 3. Release Signing

Release builds enable R8 minification and resource shrinking (`isMinifyEnabled = true`, `isShrinkResources = true`).

```bash
./gradlew assembleRelease \
  -Pandroid.injected.signing.store.file=/path/to/release.jks \
  -Pandroid.injected.signing.store.password="$KEYSTORE_PASSWORD" \
  -Pandroid.injected.signing.key.alias="$KEY_ALIAS" \
  -Pandroid.injected.signing.key.password="$KEY_PASSWORD"
```

---

## 4. CI/CD Workflows

Both `.github/workflows/ci.yml` and `.github/workflows/release.yml` trigger **only on `v*` tag pushes** or manual `workflow_dispatch` runs (they do not run on every commit to `main`).

Release signing uses these repository secrets:

| Secret | Description |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | Base64-encoded `.jks` / `.keystore` file |
| `ANDROID_KEYSTORE_PASSWORD` | Keystore password |
| `ANDROID_KEY_ALIAS` | Signing key alias |
| `ANDROID_KEY_PASSWORD` | Key password |

If `ANDROID_KEYSTORE_BASE64` is absent, the workflow produces an unsigned release APK and `SHA256SUMS.txt`. `dependenciesInfo` is disabled (`includeInApk = false`, `includeInBundle = false`) for clean, reproducible APKs.
