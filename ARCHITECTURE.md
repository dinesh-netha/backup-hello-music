# Hello Music 2.0 — Architecture Overview

## Module Topology
- **`:shared` (Kotlin Multiplatform):** Domain models (`Song`, `HomeShelf`, `ShelfItem`), YouTube Music InnerTube repository, lyrics providers (`LyricsPlus`, etc.), metadata/artist credits, playback state contracts.
- **`:sharedUi` (Compose Multiplatform):** Cross-platform UI components (`PlayerDrawer`, `OfficialSongInfoSheet`, `NowPlayingScreen`, `DynamicAlbumBackground`, `PlayerFrost`, `OptimizedHaze`).
- **`:app` (Android):** `MainActivity`, `MainViewModel`, `PlaybackService` (Media3 + C++ DSP/Automix + Cast + Dynamic Island + Widgets), `AppSettings`, `AppUpdateChecker`, `LiquidGlass` + `LiquidGlassMorphMenu` + `IosMenu` + `SingAlongVersionCard` + `UpdateAvailableDialog`.
- **`:tv` (Android TV):** Leanback / TV Compose interface.
- **`web/` (Web + Tauri Desktop + Chrome Extension):** React 19 + Zustand + Web Audio API (Spatial 7.1/HRTF, Automix) + `am-lyrics` + Tauri Rust host + Chrome Extension native messaging bridge.
- **`backend/` (Go):** WebSocket party hub (`hub`, `party`, `presence`, `clock`), release feed & admin API (`releases`), invite codes (`codes`).
- **`native/` (C++):** Audio analysis, FFmpeg, LoopMix, ONNX Runtime.
- **`artwork/` (Apple SwiftUI):** Starter SwiftUI targets (`Playback.swift`, `Scenes.swift`, `project.yml`) — requires Xcode/macOS to build.
