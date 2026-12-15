# Verification status

Both property lists parsed as XML. The existing Go backend regression suite passed with go test ./.... That suite exercises backend behavior only. The previously attempted Android compile stopped in sharedUi on unresolved Compose resources. No Swift compiler, Xcode SDK, CarPlay Simulator, signed iPhone or connected vehicle was available. The new target has no verified build or runtime result.

## Pending Apple tests

Import a tagged audio file with artwork and a second track. Start the first on iPhone, connect the head unit mid-track and compare position before and after connection. Verify a single audio stream. Exercise play, pause, previous, next, shuffle, repeat, favorite and queue selection from the car. Lock the phone, trigger call and navigation interruptions, then disconnect and reconnect. Check unplugged-route pause and appropriate interruption recovery. Repeat with missing artwork, unsupported files, an empty library and locked-device cold launch.

On macOS test the 800 × 480, 960 × 540, 1280 × 720 and 1920 × 720 configurations plus portrait and ultrawide. Check light and dark appearance, touch, rotary focus, steering-wheel controls, artwork and text legibility. Test network failure after the streaming catalog is ported. Record hardware, OS, entitlement profile and observed results before distribution.
