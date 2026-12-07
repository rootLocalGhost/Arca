# Contributing to Arca

Thank you for your interest in contributing to **Arca**!

---

## 1. Workflow

1. **Fork & Branch**: Create a feature or fix branch from `main` (e.g., `feat/tar-zstd-progress`, `fix/saf-rename-uri`).
2. **Conventional Commits**: Use clear, scoped commit messages:
   - `feat(engine): ...`
   - `fix(storage): ...`
   - `docs: ...`
   - `chore(ci): ...`
3. **Pull Request**: Open a PR against `main` using `.github/PULL_REQUEST_TEMPLATE.md` and link any relevant issue.

---

## 2. Pre-PR Verification Checklist

Before opening a pull request, ensure all checks pass locally:

- [ ] **Rust Core**: `cargo test --manifest-path rust-core/Cargo.toml` passes (and `cargo clippy --manifest-path rust-core/Cargo.toml` if modified).
- [ ] **Android Unit Tests**: `./gradlew testDebugUnitTest` passes.
- [ ] **Android Lint**: `./gradlew lintDebug` passes with no new errors.
- [ ] **Build Verification**: `./gradlew assembleDebug` succeeds.
- [ ] **Offline & Privacy**: No `INTERNET` permission or network SDKs introduced.
- [ ] **16 KB Alignment**: Any changes to `rust-core` native flags preserve `-Wl,-z,max-page-size=16384`.
