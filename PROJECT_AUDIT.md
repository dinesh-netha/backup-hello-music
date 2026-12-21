# Hello Music 2.0 — Project Audit & Baseline Report

**Checkpoint:** `checkpoint/pre-v2-audit` (`b5be34b` + saved working-tree patch)  
**Primary Repository:** `https://github.com/dinesh-netha/hello-music`  
**Upstream Reference:** `https://github.com/dinesh-netha/hello-music music`

---

## 1. Repository Inventory (Measured)

| Module / Surface | Technology | Source Files (excluding deps/build) | Build / Test Baseline |
|---|---|---:|---|
| `:app` (Android) | Kotlin + Jetpack Compose + Media3 + C++ DSP (`native/`) | 545 `.kt` | `:app:testProdDebugUnitTest` **PASS** (43s) |
| `:shared` (KMP Core) | Kotlin Multiplatform (Android + JVM) | 150 `.kt` | Compiled (`:shared:compileAndroidMain`) |
| `:sharedUi` (KMP UI) | Compose Multiplatform | 108 `.kt` | Compiled (`:sharedUi:compileAndroidMain`) |
| `:tv` (Android TV) | Kotlin + Compose TV | 40 `.kt` | Present in `settings.gradle.kts` |
| `web/app` + `web/src-tauri` | React 19 + TypeScript + Vite 8 + Tauri (Rust) + Chrome Extension | Web + 8 `.rs` | `typecheck` **PASS**; Vitest **370/371 PASS**, **1 FAIL** (`src/state/video.test.tsx:167`) |
| `backend/` | Go + Gorilla WebSocket | Go services (`hub`, `party`, `presence`, `releases`, `codes`, `config`, `clock`) | `go test ./...` **PASS** (all 7 tested packages) |
| `native/` | C++ (`analyzer`, `ffmpeg`, `loopmix`, `onnxruntime`) | Native audio/ML libs | Linked via CMake |
| `artwork/` | Swift / SwiftUI (`Sources/Playback.swift`, `Scenes.swift`, `project.yml`) | 2 `.swift` | Requires macOS/Xcode environment to build |

---

## 2. Hello Music vs hello music Comparison

### Inherited from hello music
- KMP multi-module architecture (`:shared`, `:sharedUi`, `:app`, `:tv`)
- Media3 / ExoPlayer playback pipeline, Automix/crossfade foundation, Equalizer, USB DAC bit-perfect experiments
- Go WebSocket backend (`backend/`) with NTP-style clock offset synchronization for Listen Together
- Multi-client YouTube InnerTube resolver + Music Video matching

### Unique to Hello Music
- **Liquid Glass UI System:** `LiquidGlass.kt`, `LiquidGlassMorphMenu.kt`, `IosMenu.kt` (0.9x speed / 150% peak SDF morph), white frosted glass `OfficialSongInfoSheet`, `SongInfoDialog`, `UpdateAvailableDialog`, `AndroidLyricsShareSheet`, `SingAlongVersionCard`
- **Web + Desktop (Tauri) + Chrome Extension:** Full React 19 + Web Audio API (Spatial 7.1 Surround & HRTF Headphones, Automix, `am-lyrics`) + Tauri Windows desktop + Setup Wizard + Chrome Extension bridge
- **Onboarding & Language-First Discovery:** White frosted glass multi-select language picker (`OnboardingScreen.kt`) driving `"<Language> Hits"` shelves (`MainViewModel.kt`) + Web 8-actor cinematic language discovery
- **Direct APK Self-Updater & Release Server:** `AppUpdateChecker.kt` + `backend/releases` with SHA-256 verification
- **Simplified Mobile Focus:** Wear OS module intentionally removed per product direction

### Gaps, Bugs & Technical Debt Found in Audit
1. **Failing Web Unit Test:** `web/app/src/state/video.test.tsx:167` fails because `button[data-video-toggle]` is missing/null after switching to Video Song mode.
2. **Large Monolithic Files:** `MainActivity.kt` (6,700+ lines), `PlaybackService.kt` (11,000+ lines), `SettingsSheet.kt` (3,200+ lines) — high cognitive load and slow incremental compilation.
3. **Duplicate / Legacy Snapshot Folder:** Tracked `menu-morph/` (~2.7 MB) duplicates earlier `app/` and `sharedUi/` files.
4. **Gradle Configuration Warnings:** `newPipeExtractorRaw` resolved at configuration time; `commonTest` in `:shared` lacks `withHostTest {}` so `:shared` tests aren't executed on JVM/Android host.
5. **Web Vite Config Warning:** `vite.config.ts` imports `./localProxy` without extension (flagged by Vite 8).
6. **iOS / macOS / CarPlay Verification:** `artwork/` contains SwiftUI starter files (`Playback.swift`, `Scenes.swift`), but no macOS/Xcode toolchain is present on Windows to compile/sign iOS/macOS targets.
7. **Hello Music 2.0 Original Features Needed:**
   - **Hello Flow** (intelligent continuous journey with configurable discovery slider & skip/repeat awareness)
   - **Hello Scenes** (unified adaptive environments: Focus, Travel, Workout, Relax, Sleep, Party, Romantic, Late Night, Cinematic)
   - **Hello Smart Queue** (dedup, artist spacing, language consistency, undo/restore)
   - **Liquid Glass Quality Tiering** (Ultra / Balanced / Power Saving / Low-End auto-degradation under thermal/battery/frame-drop pressure)
   - **Performance & Benchmark Harness** (`BENCHMARKS.md`, reproducible scripts, baseline vs post-v2 measurements)
