# Hello Music 2.0 — Known Issues & Environment Blockers

## Environment & Hardware Blockers (Documented Truthfully)
1. **Apple iOS / iPadOS / macOS / CarPlay Native Compilation & Signing (`artwork/` & Tauri macOS):**
   - **Blocker:** Active development host is **Windows 11**. Apple's `xcodebuild`, iOS Simulator, CarPlay Simulator, and macOS `.app`/`.dmg` notarization require macOS 14+ with Xcode 15/16+ and an Apple Developer Program signing certificate (plus Apple's explicit `com.apple.developer.carplay-audio` provisioning entitlement for CarPlay).
   - **Mitigation:** Complete SwiftUI + AVFoundation + AirPlay + Lock-Screen + adaptive iPadOS code and `project.yml` (XcodeGen) specifications are maintained in `artwork/`, and signing/entitlement steps are documented in `docs/apple-signing-and-provisioning.md`. No unverified iOS/macOS build pass is claimed.
2. **Rust Default Toolchain on Active Windows Shell (`web/src-tauri/`):**
   - **Blocker:** `rustup` is installed on this machine without a configured default toolchain (`no installed toolchains`), so `cargo build` / `tauri build` cannot recompile the Rust binary inside this shell without downloading a toolchain.
   - **Mitigation:** Pre-built Windows installers exist in `release-windows/`, and cross-platform Web/Desktop media, notification, shortcut, and bundle configurations are verified via TypeScript (`tsc`), Vitest, and Vite production builds.
3. **Physical Android Device Head-to-Head Thermal / Battery / Macrobenchmark Runs:**
   - **Blocker:** Fair head-to-head physical measurements (cold-start latency, foreground/background mAh battery drain, Perfetto frame timelines, thermal throttling) against upstream BitChord require an attached physical Android device via `adb` with both release APKs installed under identical screen/network conditions.
   - **Mitigation:** Reproducible ADB benchmark automation (`tools/android-device-benchmark.ps1`) and host-side multi-trial build/test/cache/bundle benchmarks (`tools/run-benchmarks.ps1`) are provided, and host-measured vs device-pending metrics are strictly separated in `BENCHMARKS.md` and `PERFORMANCE_REPORT.md`.

## Tracked Codebase Technical Debt
1. **Large Monolithic Android Files:** `PlaybackService.kt` (~11k lines), `MainActivity.kt` (~6.7k lines), and `SettingsSheet.kt` (~3.2k lines) remain large; new cross-platform adapters, flow engines, and quality policies are modularized into dedicated files (`platform/`, `data/flow/`, `data/connect/`, `ui/components/`) rather than growing monoliths.
2. **Legacy Snapshot Directory (`menu-morph/`):** Contains ~2.7 MB of earlier tracked UI experiment files kept untouched to avoid destructive Git deletes without explicit user confirmation.
