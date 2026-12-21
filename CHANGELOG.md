# Changelog

## v2.0 (In Progress) / v1.1.4
### Added
- **Cross-Platform Shared Architecture (Phase 11):** Added canonical KMP contracts & deterministic planners in `:shared` (`PlatformContracts.kt`), TypeScript parity (`crossPlatformContracts.ts`), Android system adapters (`AndroidPlatformAdapters.kt`), Desktop media/notification integration (`desktopMediaIntegration.ts`), macOS & Linux Tauri bundle configs (`tauri.macos.conf.json`, `tauri.linux.conf.json`), upgraded iOS/iPadOS adaptive SwiftUI + AirPlay + lock-screen scrubbing (`artwork/Sources/`), and Apple signing documentation (`docs/apple-signing-and-provisioning.md`).
- **Performance & Battery Engines (Phase 12):** Added thread-safe `BoundedLruCache` with hit-rate telemetry and memory-pressure trimming, `InFlightRequestCoalescer` for concurrent request deduplication, `PredictivePrefetchPlanner` gated by network/battery profile, and visibility-gated desktop status polling (`useDesktopConnection.ts`).
- **Automated Testing & Security Hardening (Phase 13):** Added `SensitiveLogRedactor` (KMP + Web), `CrossPlatformArchitectureAndSecurityTest.kt`, `crossPlatform.test.ts`, and `.github/workflows/ci-quality-gate.yml`.
- **Hello Flow & Hello Scenes:** `HelloFlowEngine`, `HelloScene` (9 adaptive listening environments), and `HelloDiscoveryLevel` (`FAMILIAR`, `BALANCED`, `DISCOVER`), wired into Home shelves, AutoPlay (`Autoplay.kt`), and Settings (`SettingsSheet.kt`).
- **Natural-Language Music Search:** On-device parser (`NaturalLanguageSearch.kt`) supporting conversational queries, language detection, mood/scene matching, composer hints, and decade hints.
- **Device-Aware Liquid Glass Quality Tiering:** `LiquidGlassQualityTier` (`AUTO`, `ULTRA`, `BALANCED`, `POWER_SAVING`, `LOW_END`) and `rememberLiquidGlassPolicy()` reading live RAM, battery saver, and thermal status in `LiquidGlass.kt`.
- **Startup Music Language Picker:** White frosted glass multi-select onboarding page (`OnboardingScreen.kt`) shown on fresh installs and version updates (`KEY_ONBOARDING_VERSION_CODE`), driving personalized Home language shelves.
- **Sing-Along Version Card & Settings Upgrades:** Native Jetpack Compose `SingAlongVersionCard`, in-Settings version & update checker, and white frosted glass `UpdateAvailableDialog` (including white frosted glass primary button).

### Changed & Removed
- Removed Wear OS module (`wearos/`, `app/.../wear/`, `WearOsSettings.kt`) and moved **High Performance Mode** directly under **Dynamic Island** in **Appearance**.
- Fixed `OfficialSongInfoSheet` white frosted glass backdrop capture (`showSongInfo` added to `overlayOpen` in `NowPlayingScreen.kt`).
- Fixed Chrome Extension MV3 Native Messaging disconnect on Desktop app reopen (`alarms` keepalive + 90s pipe watchdog).
- Fixed `web/app/src/state/video.test.tsx` to match Lyrics-mode video toggle hiding.
