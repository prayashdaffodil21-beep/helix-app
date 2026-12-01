# Helix Gesture Controls — Stability Upgrade

## Core gestures
- Fist: move your closed hand left/right/up/down to swipe from the tracked hand position. Hold still to lock screen (850 ms).
- Open palm: hold for wake action; release the hand to exit the mode.
- Two fingers: Home.
- Three fingers: Recents.
- Thumbs up: Back.
- Thumbs down: media volume down.
- Shaka: Notifications.
- Rock sign: media volume up.
- L shape: Screenshot.
- Index-thumb pinch: tap at the pinch location.
- Index point: media play/pause.
- Thumb + middle/ring/pinky pinch: launch assigned apps.

## App shortcuts
Open **Gesture Apps** from the launcher. You can assign apps to pinch, point, two-finger, three-finger, open-palm, shaka, rock, L-shape, thumbs-up, thumbs-down and fist gestures. An assigned app takes priority over that gesture's normal action. Fist swipe movement is still reserved for screen swipes.

## Stability and movement
- Gesture changes require multiple consistent camera frames before activation.
- Pinch thresholds are tighter to reduce accidental taps.
- Swipes use the tracked palm position rather than the centre of the display.
- Move a closed fist in one direction to issue one swipe. Reposition/release and move again for another swipe.
- Volume changes repeat at a controlled interval while held.

## Setup
Grant Camera, Display over other apps, and enable the Helix Accessibility Service in Android Settings > Accessibility. Start Helix and keep its foreground-service notification active.

## Notes
Android accessibility gesture dispatch is used for taps and swipes. Some media apps may ignore play/pause media-button broadcasts. Screen-off wake behavior depends on Android device restrictions.


## Live calibration HUD
The Helix floating animation now includes a compact status panel showing whether a hand is tracked, the gesture currently classified, and a short positioning hint. Use it to check recognition before relying on gesture actions. If it repeatedly shows NOT RECOGNISED, improve lighting, keep the full hand inside the camera frame, and present the palm clearly.
