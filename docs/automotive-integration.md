# Hello Music automotive integration

## Standalone web Car Mode

Open **Car Mode** from the Hello Music navigation menu. The `/car-mode` route uses the existing web player and its current queue, artwork and account state. Its display includes the album, track metadata, timing, playback controls and Playing Next. The mobile browser and desktop share this route. Playback on a head-unit browser depends on that browser and the existing web playback connection. Physical head-unit compatibility has not been verified.

| Web file | Change |
| --- | --- |
| `src/pages/CarModePage.tsx` and `src/pages/carMode.css` | Responsive playback screen, queue and background settings |
| `src/pageRegistry.tsx`, `src/shell/AppShell.tsx` and `src/shell/Sidebar.tsx` | Standalone route and navigation entry |
| `src/components/DynamicAlbumBackground.tsx` and `src/styles/global.css` | Reuses the website’s cached palette extractor, presets, radial layers and 1.6-second palette transitions |
| `src/components/DynamicAlbumBackground.test.tsx` | Tests renderer continuity and palette updates across 20 synthetic track changes |

Static is the default. Animation requires a parked confirmation in the current tab, which clears when the page is hidden. The browser supplies no verified vehicle-motion signal. Subtle uses three slower layers. Cinematic uses the existing website renderer. Reduce Motion forces Static, and low hardware capacity caps motion at Subtle. Native CarPlay rendering is controlled by the system. A native Android Car Mode and automatic vehicle detection remain pending.

The unchanged extraction algorithm produced 26 distinct palettes from 26 real song covers referenced by the search and playlist fixtures. The covers ranged from 32 to 242 in mean brightness on a 0–255 scale and were 120 × 120 or 400 × 225 pixels. All 22 focused web tests passed. Full web typechecking remains blocked by existing errors in the desktop bridge, artwork helpers, video sync and other modules. End-to-end playback, vehicle routing and frame-rate testing remain pending.

## Repository and implementation status

The Android phone app already registers a Media3 `MediaLibraryService`, an exported MediaBrowser endpoint, a media playback foreground service, and the Android Auto media descriptor. Its MediaLibrarySession exposes the active phone playback session to controllers. The root contains Quick picks (Home), Recent, Playlists, Liked songs (Favorites), and Music Library. Now Playing is provided by the Android Auto host. The manifest already supplies the launcher icon and a media play-from-search intent filter.

| File | Change |
| --- | --- |
| `app/src/main/java/com/music/hellomusic/playback/PlaybackService.kt` | Adds Languages under Music Library and resolves results into the existing browse queue. Reads resumption state from the session player on the main thread, keeping the current queue window and position together. |
| `app/src/main/res/values/strings.xml` | Adds Music Library and Languages labels. |
| `app/src/androidTest/java/com/music/hellomusic/AndroidAutoMediaLibraryTest.kt` | Checks the language folders and direct MediaBrowser item lookup. |

Telugu, Hindi, English, Tamil, Kannada, and Malayalam are backed by live song queries through the existing YouTube Music repository. Results reflect the provider's search ranking and may include songs in other languages. Local music and downloads remain accessible in Music Library.

While an automotive controller is connected, the shared session also advertises a Repeat action alongside Shuffle. Repeat cycles from off to all to one and back to off. Its icon follows the current session state. The head unit determines which actions fit and where they appear.

## Display, routing, and controls

The two reference photos show a native launcher and system Now Playing interface. Android Auto controls the launcher, layout, artwork placement, appearance, navigation, and available playback controls. The Media3 library surface exposes audio metadata and controls without projecting phone UI, music videos, or scrolling lyrics. The vehicle and phone OS manage wired and wireless projection and media routing. The existing service delegates audio focus and noisy-route handling to its active player. Behavior during calls, route transitions, and controller reconnects requires device testing.

[Android media apps for cars](https://developer.android.com/media/implement/surfaces/cars) · [Car app quality requirements](https://developer.android.com/develop/adaptive-apps/quality-guidelines/car-app-quality)

## Apple CarPlay requirements

This checkout contains Android, Android TV, Wear OS, web, desktop, and backend code. The shared Gradle modules have Android and JVM targets, and there is no native iOS playback app or Xcode project in the checkout. CarPlay requires a native iOS app with access to Hello Music's catalog, authentication, and stream resolution. Its iPhone and CarPlay interfaces must share one native playback engine and queue.

The iOS target needs a CarPlay scene and supported browse templates, the shared `CPNowPlayingTemplate`, `MPNowPlayingInfoCenter` metadata and timing, and `MPRemoteCommandCenter` handlers. Configure the audio background mode and an `AVAudioSession` for playback, with interruption and route-change handling. Apple controls the template presentation and app launcher. An Apple Developer account holder must request the CarPlay audio capability and enable `com.apple.developer.carplay-audio` for the iOS App ID and provisioning profile before signed device validation. CarPlay implementation and Siri validation remain pending.

[Apple CarPlay setup and signing](https://developer.apple.com/documentation/carplay/preparing-your-ios-app-for-carplay-development) · [Apple Now Playing template](https://developer.apple.com/documentation/carplay/cpnowplayingtemplate)

## Validation and distribution

| Check | Result |
| --- | --- |
| Android Kotlin compilation | `gradlew.bat :app:compileDevDebugKotlin --offline` stopped at `:sharedUi:compileDebugKotlinAndroid`. Legacy `com.hello.music` sources reference unresolved Compose resources, including `Res`, and the app compile task was not reached. |
| Android instrumentation | Pending an installable build and connected Android device. ADB reported no devices. |
| Android Auto Desktop Head Unit | Pending an installable build, DHU installation, and a connected Android Auto phone. |
| CarPlay Simulator | Pending a native iOS target and macOS/Xcode environment. |
| Real vehicles | Pending compatible phones and head units. |

In DHU and on a physical vehicle, start playback on the phone before projection and verify that track and position persist on connection. Exercise phone and vehicle transport, artwork, duration and position, queue navigation, shuffle and repeat where displayed, Assistant, and steering-wheel controls. Check screen-off playback, call interruptions, disconnect and reconnect, network loss, and recovery on compatible wired and wireless connections. Validate the dashboard browsing paths and confirm that no video or lyric surface appears. Apply the equivalent checks in CarPlay Simulator and on an iPhone and compatible vehicle once the iOS app is available.

Google Play Android Auto distribution requires the Android Auto form-factor submission and car app quality review. Automotive behavior and release readiness remain unverified.

[Google Play distribution for cars](https://developer.android.com/training/cars/distribute)
