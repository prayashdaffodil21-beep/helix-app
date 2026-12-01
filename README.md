# Helix Gesture Controls

## Gestures (hold still, hand upright, about an arm's length from the front camera)
- Fist (0.6 s): lock screen
- Open palm (1.2 s): wake screen
- Open palm sweep (any direction): swipe on screen
- Pinch thumb + index: tap
- Pinch thumb + middle / ring / pinky: open app 1 / 2 / 3 (choose them in "Choose apps for pinches")
- Two fingers up (0.5 s): Home
- Two fingers, sweep left / right: previous / next track
- Two fingers, sweep up / down: volume up / down
- Three fingers up (0.5 s): Recent apps
- Thumbs up (0.5 s): Back
- Thumbs down (0.5 s): volume down
- Rock sign (0.5 s): volume up
- Shaka (0.6 s): notifications
- L shape (1 s): screenshot
- Point (0.5 s): play / pause
- Point and draw a circle clockwise: quick settings
- Point and draw a circle counter-clockwise: flashlight

## Extras
- The phone vibrates each time a gesture is recognised, and the notification shows the last one.
- "Pause" in the notification switches gestures off and on without stopping the camera service.
- A pose only counts if the hand stays fairly still while you hold it, which cuts accidental triggers.

## Setup
Grant Camera, Display over other apps and Notifications. Turn on Hand Helix under Settings > Accessibility
(you may need "Allow restricted settings" in App info first). Tap Start and keep the notification active.

## Notes
- Media keys (play/pause, next, previous) go to whichever app has an active media session; some apps ignore them.
- Flashlight uses the back camera flash and can fail if another app is using the camera.
- Tuning numbers (sweep size, circle size, hold-still tolerance) are at the top of GestureEngine.java.
