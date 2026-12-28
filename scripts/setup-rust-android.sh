#!/usr/bin/env bash
set -euo pipefail

# Idempotently installs:
#   - Rust Android targets: aarch64-linux-android, x86_64-linux-android
#   - cargo-ndk (via cargo install --locked)
#   - Android NDK 28.0.13004108 (via android CLI or sdkmanager)

NDK_VERSION="28.0.13004108"
RUST_TARGETS=("aarch64-linux-android" "x86_64-linux-android")

echo "==> Checking Rust toolchain..."
if ! command -v rustup >/dev/null 2>&1 || ! command -v cargo >/dev/null 2>&1; then
  echo "Error: rustup/cargo not found. Install Rust from https://rustup.rs and re-run this script." >&2
  exit 1
fi

echo "==> Checking Rust Android targets..."
installed_targets="$(rustup target list --installed)"
missing_targets=()
for target in "${RUST_TARGETS[@]}"; do
  if ! grep -qx "$target" <<<"$installed_targets"; then
    missing_targets+=("$target")
  fi
done

if [ "${#missing_targets[@]}" -gt 0 ]; then
  echo "Installing targets: ${missing_targets[*]}"
  rustup target add "${missing_targets[@]}"
else
  echo "Rust targets already installed."
fi

echo "==> Checking cargo-ndk..."
if ! command -v cargo-ndk >/dev/null 2>&1; then
  echo "Installing cargo-ndk..."
  cargo install cargo-ndk --locked
else
  echo "cargo-ndk already installed."
fi

echo "==> Checking Android NDK ${NDK_VERSION}..."
sdk_root="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"
ndk_path="${sdk_root}/ndk/${NDK_VERSION}"

if [ -d "$ndk_path" ]; then
  echo "Android NDK ${NDK_VERSION} already installed at ${ndk_path}."
elif command -v android >/dev/null 2>&1; then
  echo "Installing ndk/${NDK_VERSION} via android CLI..."
  android sdk install "ndk/${NDK_VERSION}"
elif command -v sdkmanager >/dev/null 2>&1; then
  echo "Installing ndk;${NDK_VERSION} via sdkmanager..."
  sdkmanager "ndk;${NDK_VERSION}"
else
  echo "Warning: Neither 'android' CLI nor 'sdkmanager' found. Install NDK ${NDK_VERSION} manually via Android Studio SDK Manager." >&2
  exit 1
fi

echo ""
echo "Setup complete! You can now run: ./gradlew :app:cargoBuildRelease"
