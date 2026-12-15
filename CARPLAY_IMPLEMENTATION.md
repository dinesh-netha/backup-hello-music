# iPhone and CarPlay implementation

The Android app uses Media3 with Kotlin catalog and stream-resolution services. Android authentication cookies, downloaded media and player state live on that device. The web and Tauri players have separate runtime state. No existing iOS app or portable service providing the signed-in user’s streaming library was found.

The new iOS target imports user-selected audio into its documents folder. Embedded tags populate system media metadata. The phone and car share Playback.shared, queue order, repeat mode and local favorites. Selecting Songs starts the chosen file. Attaching the car sets up its interface without opening the file again. Disconnecting removes scene observers. Imported-file availability while locked still requires device testing.

## Files and build

- ios/project.yml defines the iOS application for XcodeGen.
- ios/Info.plist declares phone and CarPlay scenes and the audio background mode.
- ios/HelloMusic.entitlements requests the audio capability.
- ios/Sources/Playback.swift owns file import, playback, queue and metadata.
- ios/Sources/Scenes.swift implements phone and car scenes plus the debug preview.
- CARPLAY_RESEARCH.md, CARPLAY_DESIGN_SYSTEM.md, CARPLAY_API_MAPPING.md, CARPLAY_IMPLEMENTATION.md and CARPLAY_TEST_REPORT.md record scope and verification.

On macOS, run xcodegen generate from ios and open HelloMusic.xcodeproj. Assign the registered bundle identifier and signing team. Obtain Apple approval for com.apple.developer.carplay-audio, enable the capability on the App ID, and issue a matching provisioning profile. The supplied identifier is a placeholder.

Streaming, sign-in, cloud favorites, playlist synchronization, language classification, full catalog navigation, a production icon catalog and persistence of the playback position across process termination remain pending. No account or release signing operation has been performed.
