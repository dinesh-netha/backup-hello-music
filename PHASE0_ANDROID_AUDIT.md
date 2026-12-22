# Phase 0 — Android Engineering Baseline & Audit

## Baseline Verification
- **Command:** `.\gradlew.bat :app:testProdDebugUnitTest --console=plain`
- **Result:** `BUILD SUCCESSFUL in 25s` (exit code 0).
- **Version:** `hellomusicVersionCode = 58`, `hellomusicVersionName = "1.1.4"` (per `app/build.gradle.kts`).

## Inspected Architecture & Integration Map

### 1. Audio/Video Synchronization (`ui/player/MusicVideoPlayer.kt`)
- `MusicVideoEngine` manages a secondary silent `ExoPlayer` slaved to the main `PlaybackService` `MediaController` clock.
- Current constants: `SEEK_DRIFT_MS = 450L`, `IGNORE_DRIFT_MS = 25L`, `SYNC_EVERY_MS = 250L`, `SEEK_COOLDOWN_MS = 1_500L`.
- **Gap for Phase 1:** Lacks persistent per-song A/V timing offset (`±50 ms` user adjustment for music videos with intros/dialogue) and explicit wrong-video reporting / alternative candidate selection persisted per song.

### 2. Adaptive Streaming & Prefetch (`shared/.../PerformanceEngines.kt`, `playback/AudioCache.kt`, `playback/QueueCoordinator.kt`)
- `PredictivePrefetchPlanner.selectPrefetchIds(...)` and `InFlightRequestCoalescer` + `BoundedLruCache` exist in `shared/commonMain/.../PerformanceEngines.kt`.
- `QueueCoordinator` manages two-tier queue timelines (`USER_QUEUE`, `CONTEXT`, `AUTOPLAY`).
- **Gap for Phase 2:** `PredictivePrefetchPlanner` and network/battery-aware `AdaptiveStreamingProfile` need to be wired directly into Android playback/prefetch lifecycle with request deduplication and rapid-skip cancellation.

### 3. Discovery, Cinema & Moments (`data/flow/HelloFlowEngine.kt`)
- `HelloFlowEngine` + `HelloDiscoverySections` + `NaturalLanguageSearch` provide local-first recommendations and scenes (`HelloScene`).
- **Gap for Phase 3-5:** Expose explicit user feedback controls ("Play more like this", "Show fewer", "Don't recommend", "Why am I hearing this?", "Private listening session", reset preferences), build `HelloCinemaCatalog` (verified actor/director/composer/movie/score collections with graceful fallback when metadata is missing), and build `MusicMomentsRepository` (`My Moments` timestamp bookmarks, long-press start/end handles, repeat portion).

### 4. Cross-Device, Offline, Karaoke & Smart Audio (`HelloConnect.kt`, `OfflinePlaylists.kt`, `Downloads.kt`, `CrossfadeController.kt`, `DspChain.kt`)
- `HelloConnect` + `AndroidCrossDeviceSyncAdapter` handle snapshot sync and conflict resolution; `OfflinePlaylists` persists local playlists; `DspChain` chains `SpatialAudioProcessor -> EqualizerProcessor -> TransitionFilterProcessor -> LoudnessProcessor`.
- **Gap for Phase 6-9:** Short-lived QR pairing ticket security & transfer-rollback state machine, `SmartOfflineManager` (500 MB / 1 GB / 2 GB / 5 GB / 10 GB / Custom caps protecting manual downloads), `HelloKaraokeEngine` (verse/chorus loop, bilingual lyric display, local mic pitch helper without fabricated scores), and `HelloDjMode` transition presets + per-output-route `DeviceEqProfileStore`.
