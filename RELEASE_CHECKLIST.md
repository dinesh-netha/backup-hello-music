# Hello Music 2.0 — Final Release Readiness Checklist

- [x] Recoverable Git checkpoint created (`checkpoint/pre-v2-audit`)
- [x] Shared KMP & TypeScript cross-platform contracts implemented (`PlatformContracts.kt`, `AndroidPlatformAdapters.kt`, `crossPlatformContracts.ts`)
- [x] Desktop macOS/Linux bundle configs & OS MediaSession integration added (`tauri.macos.conf.json`, `tauri.linux.conf.json`, `desktopMediaIntegration.ts`)
- [x] Apple iOS/iPadOS SwiftUI adaptive layout, AirPlay, lock-screen scrubbing, and signing guide added (`artwork/`, `docs/apple-signing-and-provisioning.md`)
- [x] Performance & battery engines implemented (`BoundedLruCache`, `InFlightRequestCoalescer`, `PredictivePrefetchPlanner`, visibility-gated polling)
- [x] Security log redaction & automated tests passing (`CrossPlatformArchitectureAndSecurityTest`, `crossPlatform.test.ts`, Go backend tests, CI workflow)
- [x] License, `NOTICE`, `ATTRIBUTION.md`, `THIRD_PARTY_LICENSES.md`, `SECURITY.md`, `PRIVACY.md`, `CHANGELOG.md` updated
- [x] Reproducible 3-trial host benchmark metrics recorded in `BENCHMARKS.md` and `MACHINE_READABLE_RESULTS.json`
- [ ] Physical Android device ADB benchmark run (`tools/android-device-benchmark.ps1` — requires attached physical Android device)
- [ ] Apple iOS / iPadOS / macOS / CarPlay Xcode build & signing (blocked on Windows 11 host; requires macOS + Xcode + Apple Developer provisioning)
- [ ] Rust Tauri binary recompile on Windows shell (requires installing a default `rustup` toolchain)
