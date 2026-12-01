# Helix Gesture Controls

## Gestures
- Fist (hold 600 ms): lock screen
- Open palm (hold 1200 ms): wake action; move open palm: swipe/scroll
- Two fingers (hold 500 ms): Home
- Three fingers (hold 500 ms): Recents
- Thumbs up (hold 500 ms): Back
- Thumbs down (hold 500 ms): volume down
- Shaka (hold 600 ms): notifications
- Rock sign (hold 500 ms): volume up
- L shape (hold 1000 ms): screenshot
- Index-thumb pinch (hold 100 ms): tap at pinch location
- Point/index finger (hold 500 ms): media play/pause (best effort; depends on Android media-session handling)
- Middle/ring/pinky pinch (hold 250 ms): launch the app assigned in App Picker

## Scrolling
Move an open palm up/down to send a swipe gesture. This uses Android accessibility gesture dispatch and scrolls the app under the swipe location.

## Required setup
Grant Camera permission, Display over other apps, and enable the Helix Accessibility Service in Android Settings > Accessibility. Start Helix and keep its foreground-service notification active.

## Notes
Volume controls adjust media-stream volume and show the system volume UI. Media play/pause uses a standard media-button broadcast; some apps/Android versions may ignore it. The camera overlay uses smoothed hand landmarks to reduce jitter.
