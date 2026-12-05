# HELIX MARK II — No-Overlay Gesture Control

## What changed
- Removed `HelixView.java`, the animated spiral renderer and its status HUD.
- Replaced the misleading `OverlayService` name with `GestureService`.
- No `WindowManager`, `TYPE_APPLICATION_OVERLAY`, overlay permission, floating view, or on-screen spiral is used.
- Added direct buttons for Start, Stop, Accessibility Settings, and Gesture App Shortcuts.
- Added permission handling for camera and Android 13+ notifications.
- Camera provider is unbound and the analysis executor is stopped when the service ends.
- The service stops if the hand-landmarker model cannot be loaded or the camera cannot start.

## Gestures
- Fist: move your closed hand left/right/up/down to send a directional swipe; hold still to lock.
- Open palm: wake request (actual screen wake depends on Android/device restrictions).
- Two fingers: Home.
- Three fingers: Recents.
- Thumbs up: Back.
- Thumbs down: media volume down.
- Shaka: Notifications.
- Rock sign: media volume up.
- L shape: Screenshot.
- Index-thumb pinch: tap at the midpoint between thumb and index tips.
- Index point: media play/pause (app compatibility varies).
- Thumb + middle/ring/pinky pinch: launch the app assigned in Gesture App Shortcuts.

## Required model file — IMPORTANT
The uploaded ZIP did **not** contain `hand_landmarker.task`. Without this file, hand recognition cannot start.
Download the official MediaPipe Hand Landmarker model and place it here:

`app/src/main/assets/hand_landmarker.task`

The app loads it using `setModelAssetPath("hand_landmarker.task")`. This project ZIP is source-ready, but is not a complete runnable build until that model asset is added.

## Setup
1. Add `hand_landmarker.task` to `app/src/main/assets/`.
2. Build and install the APK.
3. Open Helix and grant Camera permission (and Notifications on Android 13+).
4. Tap **Enable Accessibility Controls** and enable **Helix** in Android Accessibility settings.
5. Return to Helix and tap **Start Helix**.
6. Use Gesture App Shortcuts to assign installed apps to supported gestures.

No “Display over other apps” permission is needed.

## Notes
- Android may show the system volume UI when volume gestures are used; that is Android's own system feedback, not a Helix overlay.
- Accessibility gesture dispatch is used for taps and swipes.
- Screen wake and media play/pause depend on Android version and the active app's behavior.
