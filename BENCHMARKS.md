# Hello Music 2.0 — Reproducible Benchmarks

> All numbers below are **directly observed** from `powershell -ExecutionPolicy Bypass -File tools/run-benchmarks.ps1 -Trials 3` at commit `b5be34b` on `Microsoft Windows NT 10.0.26300.0`. No metrics are fabricated.

## 1. Host Multi-Trial Benchmarks (3 Trials)

| Suite / Build | Command | Samples (s) | Median (s) | P95 (s) | Status |
|---|---|---|---:|---:|---|
| Web TypeScript (`tsc`) | `npm run typecheck` | `2.108, 1.359, 1.371` | **1.371** | **2.108** | **PASS** |
| Web Unit Tests (Vitest) | `npm test -- --run` | `4.269, 3.679, 3.587` | **3.679** | **4.269** | **PASS** |
| Web Production Bundle (Vite) | `npm run build` | `2.666, 2.558, 2.388` | **2.558** | **2.666** | **PASS** |
| Go Backend (`go test -count=1`) | `go test -count=1 ./...` | `15.665, 12.427, 12.100` | **12.427** | **15.665** | **PASS** |
| Android Unit Tests (`:app`) | `.\gradlew.bat :app:testProdDebugUnitTest` | `36.597, 5.281, 4.546` | **5.281** | **36.597** | **PASS** |

## 2. Measured Application Package Sizes

| Artifact | Path | Bytes | Size (MB) |
|---|---|---:|---:|
| Android Universal APK (v1.1.4) | `dist/HelloMusic-1.1.4.apk` | `86,599,164` | **82.59 MB** |
| Android ARM64 APK (v1.1.4) | `dist/HelloMusic-1.1.4-arm64.apk` | `46,006,701` | **43.88 MB** |
| Windows Installer (v2.0.3) | `release-windows/Hello Music_2.0.3_x64-setup.exe` | `48,055,572` | **45.83 MB** |
| Windows Portable EXE (v2.0.3) | `release-windows/Hello Music (portable).exe` | `50,228,736` | **47.90 MB** |

## 3. Physical-Device Runtime Benchmarks (Pending Hardware)

Cold startup, warm startup, time-to-first-audio, track-switching latency, foreground/background CPU, RAM (`dumpsys meminfo`), battery drain (`batterystats`), and `gfxinfo` janky-frame comparisons require a connected physical Android device via `adb`. Run:

```powershell
powershell -ExecutionPolicy Bypass -File tools/android-device-benchmark.ps1 -Trials 5
```
