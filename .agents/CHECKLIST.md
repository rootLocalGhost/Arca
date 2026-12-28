# Arca — Verification & Release Checklist

## Before Every PR / Commit
- [ ] No hardcoded `versionName` / `versionCode` in `app/build.gradle.kts`.
- [ ] `SettingsRepository` reads and writes stay unified through `decodeSettings(prefs)`.
- [ ] No `INTERNET` permission added to `AndroidManifest.xml`.
- [ ] `android:allowBackup="false"` preserved.
- [ ] No blocking disk I/O (`File.exists()`, `listFiles()`, recursive walk) on the Main thread.
- [ ] Shell commands in `ShizukuBackend` / `StorageRepository` use POSIX single-quoting and respect `ShizukuUserService` allowlist.
- [ ] New UI uses semantic `MaterialTheme.colorScheme` tokens and `MaterialTheme.motionScheme` springs (no hardcoded raw emerald/teal leftovers).
- [ ] Text contrast checked in **Light**, **Dark**, and **Black** modes (use dark ink `#141F0D` on bright `#B8F229` lime surfaces).
- [ ] Interactive controls have `contentDescription` / accessible labels and >= 48dp touch targets where practical.

## Before Tagging a Release (`vX.Y.Z`)
- [ ] Bump `VERSION_MAJOR`, `VERSION_MINOR`, `VERSION_PATCH` in `version.properties`.
- [ ] Add matching `## [X.Y.Z] - YYYY-MM-DD` section at the top of `CHANGELOG.md`.
- [ ] Run `./gradlew verifyVersionSync`.
- [ ] Run `cargo test --manifest-path rust-core/Cargo.toml` and `cargo clippy --manifest-path rust-core/Cargo.toml --all-targets` if `rust-core/` changed.
- [ ] Run `./gradlew testDebugUnitTest lintDebug assembleDebug`.
- [ ] Verify release APK builds cleanly and signing check passes in `.github/workflows/release.yml`.
