# Hello Music 2.0 — Master Implementation Plan (Phases 11–16)

## Scope & Engineering Principles
Extend Hello Music across **Android, iPhone, iPad, Windows, macOS, Linux, and Web** while preserving working functionality, the Liquid Glass visual identity, user sessions, audio/video fidelity, and GPL-3.0 license compliance.

---

## Architecture Selection Matrix (Evaluated Before Implementation)

| Target Platform | Selected Stack | Reuse Strategy | Rationale |
|---|---|---|---|
| **Android** (`:app`, `:tv`) | Kotlin + Jetpack Compose + Media3 + C++ JNI (`native/`) | Reuses `:shared` & `:sharedUi` directly | Production-hardened pipeline with Automix DSP, Equalizer, Cast, Dynamic Island, and AGSL Liquid Glass shaders. |
| **Shared Core** (`:shared`, `:sharedUi`) | Kotlin Multiplatform (`commonMain`, `jvmSharedMain`, `androidMain`, `jvmMain`) + Compose Multiplatform | Single source of truth for models, InnerTube, lyrics, flow, cache, sync, and cross-platform contracts | Avoids duplicating domain logic while keeping `commonMain` free of Android dependencies so Apple/Kotlin-Native or JVM desktop targets can consume it. |
| **iPhone & iPad** (`artwork/`) | Swift 5.9+ + SwiftUI + AVFoundation + MediaPlayer + CarPlay | Native Apple UI & media stack aligned with `:shared` domain contracts | `AVAudioSession`, `MPRemoteCommandCenter`, `MPNowPlayingInfoCenter`, `AVRoutePickerView` (AirPlay), CarPlay `CPTemplateApplicationSceneDelegate`, and iOS/iPadOS adaptive `NavigationSplitView` require native Apple frameworks. |
| **Windows, macOS, Linux** (`web/src-tauri` + `web/app`) | Tauri v2 (Rust) + React 19 + TypeScript + Web Audio API | Shares 100% of `web/app` UI/DSP + Rust `hmproxy` & Native Messaging host | Provides small native binaries (NSIS `.exe`, macOS `.dmg`/`.app`, Linux `AppImage`/`.deb`) with OS WebView + OS media controls (SMTC / macOS Now Playing / Linux MPRIS2). |
| **Web** (`web/app` + `web/extension`) | React 19 + TypeScript + Vite 8 + Web Audio API + MV3 Extension | Shared directly with Tauri Desktop | Zero-install browser access with 7.1 Surround / HRTF binaural Spatial Audio, Automix, and `am-lyrics`. |
| **Realtime Sync & Releases** (`backend/`) | Go + WebSocket | Shared across all 7 client platforms | Lightweight, low-latency NTP-offset party sync (Listen Together) and SHA-256 verified release distribution. |

---

## Milestones

1. **Milestone 5 (Phase 11A — Shared Cross-Platform Contracts & Adapters):**
   - Implement KMP contracts & deterministic engines in `:shared` (`PlatformContracts.kt`, `BoundedLruCache.kt`, `InFlightRequestCoalescer.kt`, `NetworkAwarePrefetchPlanner.kt`, `SyncStateMerger.kt`, `SensitiveLogRedactor.kt`).
   - Implement Android native adapter (`AndroidPlatformAdapters.kt`) and Web/Desktop TypeScript contracts (`crossPlatformContracts.ts`).
2. **Milestone 6 (Phase 11B — Desktop & iOS/iPadOS Native Platform Integrations):**
   - Implement unified Web/Desktop OS Media Controls (SMTC / Now Playing / MPRIS2), background desktop notifications, macOS/Windows/Linux shortcut normalization (`desktopMediaIntegration.ts`), and per-OS Tauri bundle configs (`tauri.macos.conf.json`, `tauri.linux.conf.json`).
   - Upgrade `artwork/` SwiftUI app for adaptive iPhone + iPad (`NavigationSplitView`), lock-screen scrubbing, Control Center, AirPlay (`AVRoutePickerView`), accessibility, and Apple signing/provisioning documentation (`docs/apple-signing-and-provisioning.md`).
3. **Milestone 7 (Phase 12 — Performance, Memory & Battery Optimization):**
   - Wire request coalescing, bounded LRU caches with hit-rate telemetry, network/battery-aware prefetch policies, visibility-gated desktop status polling (eliminating hidden-window polling), and Vite 8 config cleanup.
4. **Milestone 8 (Phase 13 — Automated Testing & Security Hardening):**
   - Add `:shared:jvmTest` unit suites, `:app` critical playback & security audit tests, `web/app` Vitest platform & sanitizer tests, sensitive token/cookie log redaction, and `.github/workflows/ci-quality-gate.yml`.
5. **Milestone 9 (Phase 14 — Originality & License Compliance):**
   - Audit upstream GPL-3.0 and all Gradle/NPM/Cargo/Go/C++ dependencies; update `LICENSE`, `NOTICE`, `ATTRIBUTION.md`, `THIRD_PARTY_LICENSES.md`, `CONTRIBUTING.md`, `SECURITY.md`, `CHANGELOG.md`, `PRIVACY.md`, and `README.md`.
6. **Milestone 10 (Phase 15 — Reproducible Benchmarking & Reports):**
   - Expand `tools/run-benchmarks.ps1` and `tools/android-device-benchmark.ps1`; run multi-trial host benchmarks; publish verified metrics in `BENCHMARKS.md`, `PERFORMANCE_REPORT.md`, `FEATURE_COMPARISON.md`, `TEST_RESULTS.md`, and `MACHINE_READABLE_RESULTS.json`.
7. **Milestone 11 (Phase 16 — Final Production Readiness):**
   - Full compile, unit test, production bundle build, warning/import cleanup, encoding verification, and final `PROGRESS.md` / `KNOWN_ISSUES.md` / `RELEASE_CHECKLIST.md` sign-off.
