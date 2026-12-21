# Hello Music — Cross-Platform Capability Matrix

| Capability | Android (`:app`) | iPhone / iPad (`artwork/`) | Windows (`web/src-tauri`) | macOS (`web/src-tauri`) | Linux (`web/src-tauri`) | Web (`web/app`) |
|---|---|---|---|---|---|---|
| **UI Stack** | Jetpack Compose + Liquid Glass | SwiftUI (Adaptive `NavigationSplitView` + `NavigationStack`) | React 19 + Tauri v2 | React 19 + Tauri v2 | React 19 + Tauri v2 | React 19 + Vite 8 |
| **Audio Engine** | Media3 + C++ DSP + Automix | AVFoundation (`AVAudioPlayer` + `.longFormAudio`) | Web Audio API + Spatial 7.1/HRTF + Automix | Web Audio API + Spatial 7.1/HRTF + Automix | Web Audio API + Spatial 7.1/HRTF + Automix | Web Audio API + Spatial 7.1/HRTF + Automix |
| **OS Media Controls** | MediaSession + Notification + Dynamic Island | Lock-screen scrubbing + Control Center + AirPlay (`AVRoutePickerView`) | Windows SMTC via `MediaSession` | macOS Now Playing + Media Keys via `MediaSession` | Linux MPRIS2 via `MediaSession` | Browser `MediaSession` |
| **Packaging / Distribution** | Signed APK (`82.59 MB` universal / `43.88 MB` arm64) | XcodeGen (`project.yml`) + IPA (requires macOS/Xcode) | NSIS Setup EXE (`45.83 MB`) + Portable EXE (`47.90 MB`) | `.app` + `.dmg` (`tauri.macos.conf.json`, requires macOS) | `AppImage` + `.deb` (`tauri.linux.conf.json`, requires Linux) | Static SPA + Chrome/Firefox MV3 Extension |
| **Shared KMP / Contract Parity** | `PlatformContracts.kt` + `AndroidPlatformAdapters.kt` | Aligned domain schema (`Playback`, `Scenes`) | `crossPlatformContracts.ts` | `crossPlatformContracts.ts` | `crossPlatformContracts.ts` | `crossPlatformContracts.ts` |
| **Verified on Current Host** | **YES** (`:app:testProdDebugUnitTest`, `:app:compileProdDebugKotlin`) | **BLOCKED** (requires macOS + Xcode) | **YES** (`tsc`, Vitest, Vite build; Rust toolchain not installed on shell) | **BLOCKED** (requires macOS) | **BLOCKED** (requires Linux) | **YES** (`tsc`, Vitest, Vite build, WXT extension build) |
