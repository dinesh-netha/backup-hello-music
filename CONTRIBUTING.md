# Contributing to Hello Music

1. Fork `https://github.com/dinesh-netha/hello-music` and create a feature branch.
2. Keep existing comments, license headers, and user data migrations intact.
3. Run verification before opening a pull request:
   - Android unit tests: `.\gradlew.bat :app:testProdDebugUnitTest`
   - Web typecheck & unit tests: `cd web/app && npm run typecheck && npm test -- --run`
   - Go backend tests: `cd backend && go test ./...`
4. Do not commit keystores (`*.jks`), `keystore.properties`, `local.properties`, or OAuth/API secrets.
