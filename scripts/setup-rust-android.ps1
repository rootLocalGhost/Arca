<#
.SYNOPSIS
    Sets up the Rust & Android NDK toolchain required to build Arca's native core.
.DESCRIPTION
    Idempotently installs:
      - Rust Android targets: aarch64-linux-android, x86_64-linux-android
      - cargo-ndk (via cargo install --locked)
      - Android NDK 28.0.13004108 (via android CLI or sdkmanager)
#>
$ErrorActionPreference = "Stop"

$NdkVersion = "28.0.13004108"
$RustTargets = @("aarch64-linux-android", "x86_64-linux-android")

function Test-CommandExists {
    param([string]$Name)
    return [bool](Get-Command $Name -ErrorAction SilentlyContinue)
}

Write-Host "==> Checking Rust toolchain..." -ForegroundColor Cyan
if (-not (Test-CommandExists "rustup") -or -not (Test-CommandExists "cargo")) {
    throw "rustup/cargo not found. Install Rust from https://rustup.rs and re-run this script."
}

Write-Host "==> Checking Rust Android targets..." -ForegroundColor Cyan
$InstalledTargets = rustup target list --installed
$MissingTargets = $RustTargets | Where-Object { $InstalledTargets -notcontains $_ }
if ($MissingTargets.Count -gt 0) {
    Write-Host "Installing targets: $($MissingTargets -join ', ')"
    rustup target add @MissingTargets
    if ($LASTEXITCODE -ne 0) { throw "Failed to add Rust targets." }
} else {
    Write-Host "Rust targets already installed." -ForegroundColor Green
}

Write-Host "==> Checking cargo-ndk..." -ForegroundColor Cyan
if (-not (Test-CommandExists "cargo-ndk")) {
    Write-Host "Installing cargo-ndk..."
    cargo install cargo-ndk --locked
    if ($LASTEXITCODE -ne 0) { throw "Failed to install cargo-ndk." }
} else {
    Write-Host "cargo-ndk already installed." -ForegroundColor Green
}

Write-Host "==> Checking Android NDK $NdkVersion..." -ForegroundColor Cyan
$SdkRoot = $env:ANDROID_HOME
if ([string]::IsNullOrWhiteSpace($SdkRoot)) { $SdkRoot = $env:ANDROID_SDK_ROOT }
if ([string]::IsNullOrWhiteSpace($SdkRoot)) { $SdkRoot = Join-Path $env:LOCALAPPDATA "Android\Sdk" }

$NdkPath = Join-Path $SdkRoot "ndk\$NdkVersion"
if (Test-Path $NdkPath) {
    Write-Host "Android NDK $NdkVersion already installed at $NdkPath." -ForegroundColor Green
} elseif (Test-CommandExists "android") {
    Write-Host "Installing ndk/$NdkVersion via android CLI..."
    android sdk install "ndk/$NdkVersion"
    if ($LASTEXITCODE -ne 0) { throw "Failed to install ndk/$NdkVersion via android CLI." }
} elseif (Test-CommandExists "sdkmanager") {
    Write-Host "Installing ndk;$NdkVersion via sdkmanager..."
    sdkmanager "ndk;$NdkVersion"
    if ($LASTEXITCODE -ne 0) { throw "Failed to install ndk;$NdkVersion via sdkmanager." }
} else {
    Write-Warning "Neither 'android' CLI nor 'sdkmanager' found. Install NDK $NdkVersion manually via Android Studio SDK Manager."
    exit 1
}

Write-Host "`nSetup complete! You can now run: .\gradlew.bat :app:cargoBuildRelease" -ForegroundColor Green
