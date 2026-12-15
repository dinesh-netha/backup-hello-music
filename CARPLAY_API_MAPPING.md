# Native API mapping

| Responsibility | Implementation |
| --- | --- |
| Connection and navigation | CPTemplateApplicationScene, CPTemplateApplicationSceneDelegate and CPInterfaceController |
| Songs and queue | CPListTemplate, CPListSection and CPListItem |
| System player screen | CPNowPlayingTemplate.shared and CPNowPlayingTemplateObserver |
| Additional actions | CPNowPlayingShuffleButton, CPNowPlayingRepeatButton and CPNowPlayingImageButton |
| Audio and route lifecycle | AVAudioPlayer, AVAudioSession and interruption and route notifications |
| Artwork and transport | AVURLAsset common metadata, MPMediaItemArtwork, MPNowPlayingInfoCenter and MPRemoteCommandCenter |

CPTabBarTemplate, CPListImageRowItem and CPGridTemplate are candidates for a larger catalog. CPSessionConfiguration can report content limits for future browse surfaces. CPBarButton may be used for contextual navigation. The local Songs screen needs none of these to start playback. The baseline target is iOS 16. Verify selectors and availability against the deployment SDK on macOS. New Now Playing framework migration remains pending.
