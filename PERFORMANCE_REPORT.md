# Hello Music 2.0 — Performance & Battery Optimization Report

## Implemented Optimizations (Verified in Code & Unit Tests)

1. **Bounded In-Memory LRU Caching (`BoundedLruCache`):**
   - Available in both KMP `:shared` (`PerformanceEngines.kt`) and Web/Desktop (`performanceEngines.ts`).
   - Enforces strict `maxEntries` bounds, tracks live `hits`, `misses`, `evictions`, and `hitRatePercent`, and exposes `trimToRatio(ratio)` for OS memory-pressure callbacks.
2. **Concurrent Request Deduplication (`InFlightRequestCoalescer`):**
   - Deduplicates simultaneous identical requests by key so N concurrent UI observers trigger exactly 1 underlying network or decode call. Verified by unit tests (`8 -> 1` in KMP, `3 -> 1` in Vitest).
3. **Network- & Battery-Aware Prefetching & Adaptive Bitrate (`AdaptiveBitrateSelector`, `PredictivePrefetchPlanner`):**
   - Automatically stops prefetching and animated canvas when offline (`offlineCacheOnly = true`), scales down audio bitrate (128 kbps) and prefetch count (0–1) on metered/battery-saver states, and skips tracks already cached on disk.
4. **Disk Cache Eviction (`DiskCacheEvictionPlanner`):**
   - Evicts oldest unpinned entries first to stay under `maxBytes` while preserving `pinnedOffline` downloads.
5. **Visibility-Gated Desktop Polling (`useDesktopConnection.ts`):**
   - Skips the 6-second Tauri status poll whenever `document.hidden === true` and triggers an immediate refresh on `visibilitychange` when returning to foreground, eliminating idle background wakeups.
6. **Device-Aware Liquid Glass Quality Tiering (`LiquidGlassQuality.kt`):**
   - Reads `ActivityManager.isLowRamDevice` and `PowerManager` battery-saver/thermal signals to step down GPU blur/refraction cost cleanly on constrained devices.

## Remaining Hardware Measurements
- Physical-device cold/warm start, mAh/hr battery drain, and Perfetto GPU frame timelines are **pending** an attached Android device (`tools/android-device-benchmark.ps1`).
