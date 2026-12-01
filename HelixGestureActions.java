package com.helix.app.gesture;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Context;
import android.content.Intent;
import android.graphics.Path;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.os.Build;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.KeyEvent;

public class HelixGestureActions implements GestureEngine.Actions {

    public interface Pointer {
        float[] get();
    }

    private final AccessibilityService s;
    private final Pointer pointer;
    private boolean torchOn = false;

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
            s.getSystemService(Context.POWER_SERVICE);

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
    public void quickSettings() {
        s.performGlobalAction(
            AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS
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
    public void flashlight() {
        try {
            CameraManager cm = (CameraManager)
                s.getSystemService(Context.CAMERA_SERVICE);

            if (cm == null) return;

            for (String id : cm.getCameraIdList()) {
                CameraCharacteristics cc = cm.getCameraCharacteristics(id);
                Boolean flash = cc.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                Integer facing = cc.get(CameraCharacteristics.LENS_FACING);

                if (Boolean.TRUE.equals(flash) && facing != null &&
                    facing == CameraCharacteristics.LENS_FACING_BACK) {
                    torchOn = !torchOn;
                    cm.setTorchMode(id, torchOn);
                    return;
                }
            }
        } catch (Exception ignored) {
            // Torch can be unavailable while another app is using the camera.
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
            s.getSystemService(Context.AUDIO_SERVICE);

        if (am != null) {
            am.adjustStreamVolume(
                AudioManager.STREAM_MUSIC,
                dir,
                AudioManager.FLAG_SHOW_UI | AudioManager.FLAG_PLAY_SOUND
            );
        }
    }

    @Override
    public void playPause() {
        mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);
    }

    @Override
    public void nextTrack() {
        mediaKey(KeyEvent.KEYCODE_MEDIA_NEXT);
    }

    @Override
    public void prevTrack() {
        mediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS);
    }

    // Sends a media key to whichever app currently has an active media session.
    private void mediaKey(int code) {
        try {
            AudioManager am = (AudioManager)
                s.getSystemService(Context.AUDIO_SERVICE);

            if (am == null) return;

            long now = SystemClock.uptimeMillis();

            am.dispatchMediaKeyEvent(
                new KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0)
            );
            am.dispatchMediaKeyEvent(
                new KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0)
            );
        } catch (Exception ignored) {
            // Some apps ignore media keys.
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
        float w = s.getResources()
            .getDisplayMetrics().widthPixels;

        float h = s.getResources()
            .getDisplayMetrics().heightPixels;

        float cx = w / 2f;
        float cy = h / 2f;

        Path p = new Path();

        switch (dir) {
            case LEFT:
                p.moveTo(cx + w * .3f, cy);
                p.lineTo(cx - w * .3f, cy);
                break;

            case RIGHT:
                p.moveTo(cx - w * .3f, cy);
                p.lineTo(cx + w * .3f, cy);
                break;

            case UP:
                p.moveTo(cx, cy + h * .25f);
                p.lineTo(cx, cy - h * .25f);
                break;

            case DOWN:
                p.moveTo(cx, cy - h * .25f);
                p.lineTo(cx, cy + h * .25f);
                break;
        }

        s.dispatchGesture(
            new GestureDescription.Builder()
                .addStroke(
                    new GestureDescription.StrokeDescription(p, 0, 250)
                )
                .build(),
            null,
            null
        );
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
