# Hello Music 2.0 — Automated Test Results

| Suite | Command | Trials | Median (s) | P95 (s) | Result |
|---|---|---:|---:|---:|---|
| Web TypeScript | `cd web/app && npm run typecheck` | 3 | 1.371 | 2.108 | **PASS** |
| Web Unit Tests (Vitest) | `cd web/app && npm test -- --run` | 3 | 3.679 | 4.269 | **PASS** (incl. `crossPlatform.test.ts` + all existing suites) |
| Web Production Build | `cd web/app && npm run build` | 3 | 2.558 | 2.666 | **PASS** |
| Extension Build (Chrome + Firefox) | `cd web/extension && npm run build` | 1 | — | — | **PASS** |
| Go Backend Tests | `cd backend && go test -count=1 ./...` | 3 | 12.427 | 15.665 | **PASS** (7/7 tested packages) |
| Android Unit Tests (`:app`) | `.\gradlew.bat :app:testProdDebugUnitTest` | 3 | 5.281 | 36.597 | **PASS** (incl. `CrossPlatformArchitectureAndSecurityTest`) |
| Apple iOS/macOS (`artwork/`) | `xcodebuild` | — | — | — | **BLOCKED** (Windows 11 host; requires macOS + Xcode + signing) |
