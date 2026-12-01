package com.helix.app.gesture;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Intent;
import android.graphics.Path;
import android.media.AudioManager;
import android.view.KeyEvent;
import android.os.Build;
import android.os.PowerManager;

public class HelixGestureActions implements GestureEngine.Actions {

    public interface Pointer {
        float[] get();
    }

    private final AccessibilityService s;
    private final Pointer pointer;

    public HelixGestureActions(AccessibilityService s, Pointer pointer) {
        this.s = s;
        this.pointer = pointer;
    }

    @Override
    public void lock() {
        s.performGlobalAction(
            AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN
        );
    }

    @SuppressWarnings("deprecation")
    @Override
    public void wake() {
        PowerManager pm = (PowerManager)
            s.getSystemService(android.content.Context.POWER_SERVICE);

        if (pm != null) {
            PowerManager.WakeLock wl = pm.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK |
                PowerManager.ACQUIRE_CAUSES_WAKEUP,
                "helix:wake"
            );
            wl.acquire(3000);
        }
    }

    @Override
    public void home() {
        s.performGlobalAction(
            AccessibilityService.GLOBAL_ACTION_HOME
        );
    }

    @Override
    public void back() {
        s.performGlobalAction(
            AccessibilityService.GLOBAL_ACTION_BACK
        );
    }

    @Override
    public void recents() {
        s.performGlobalAction(
            AccessibilityService.GLOBAL_ACTION_RECENTS
        );
    }

    @Override
    public void notifications() {
        s.performGlobalAction(
            AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS
        );
    }

    @Override
    public void screenshot() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            s.performGlobalAction(
                AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT
            );
        }
    }

    @Override
    public void volumeUp() {
        volume(AudioManager.ADJUST_RAISE);
    }

    @Override
    public void volumeDown() {
        volume(AudioManager.ADJUST_LOWER);
    }

    private void volume(int dir) {
        AudioManager am = (AudioManager)
            s.getSystemService(android.content.Context.AUDIO_SERVICE);

        if (am != null) {
            // Adjust the media stream directly so gesture volume controls
            // consistently affect music/video playback across apps.
            // FLAG_SHOW_UI gives immediate visual feedback without an
            // extra sound on every repeated gesture step.
            am.adjustStreamVolume(
                AudioManager.STREAM_MUSIC,
                dir,
                AudioManager.FLAG_SHOW_UI
            );
        }
    }

    @Override
    public void playPause() {
        // Send a standard media-button event. The active media session
        // (music/video app) decides whether to play or pause.
        long now = android.os.SystemClock.uptimeMillis();
        Intent down = new Intent(Intent.ACTION_MEDIA_BUTTON);
        down.putExtra(Intent.EXTRA_KEY_EVENT,
            new KeyEvent(now, now, KeyEvent.ACTION_DOWN,
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, 0));
        Intent up = new Intent(Intent.ACTION_MEDIA_BUTTON);
        up.putExtra(Intent.EXTRA_KEY_EVENT,
            new KeyEvent(now, now, KeyEvent.ACTION_UP,
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, 0));
        try {
            s.sendOrderedBroadcast(down, null);
            s.sendOrderedBroadcast(up, null);
        } catch (Exception ignored) {
            // Some Android versions restrict media-button broadcasts.
        }
    }

    @Override
    public void tap() {
        if (pointer == null) return;

        float[] xy = pointer.get();

        if (xy == null || xy.length < 2) return;

        Path p = new Path();
        p.moveTo(xy[0], xy[1]);

        s.dispatchGesture(
            new GestureDescription.Builder()
                .addStroke(
                    new GestureDescription.StrokeDescription(p, 0, 60)
                )
                .build(),
            null,
            null
        );
    }

    @Override
    public void swipe(GestureEngine.Swipe dir) {
        swipe(dir, new GestureEngine.Pt(0.5f, 0.5f));
    }

    @Override
    public void swipe(GestureEngine.Swipe dir, GestureEngine.Pt handPosition) {
        float w = s.getResources().getDisplayMetrics().widthPixels;
        float h = s.getResources().getDisplayMetrics().heightPixels;
        // Use the tracked palm position as the gesture anchor, not screen centre.
        float sx = Math.max(w * 0.08f, Math.min(w * 0.92f,
                (1f - handPosition.x) * w));
        float sy = Math.max(h * 0.08f, Math.min(h * 0.92f,
                handPosition.y * h));
        float ex = sx, ey = sy;
        float dx = w * 0.24f, dy = h * 0.20f;
        switch (dir) {
            case LEFT: ex = Math.max(w * 0.03f, sx - dx); break;
            case RIGHT: ex = Math.min(w * 0.97f, sx + dx); break;
            case UP: ey = Math.max(h * 0.03f, sy - dy); break;
            case DOWN: ey = Math.min(h * 0.97f, sy + dy); break;
        }
        Path p = new Path();
        p.moveTo(sx, sy);
        p.lineTo(ex, ey);
        s.dispatchGesture(new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(p, 0, 220))
                .build(), null, null);
    }

    @Override
    public void launch(String pkg) {
        if (pkg == null) return;

        Intent i = s.getPackageManager()
            .getLaunchIntentForPackage(pkg);

        if (i != null) {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            s.startActivity(i);
        }
    }
}
