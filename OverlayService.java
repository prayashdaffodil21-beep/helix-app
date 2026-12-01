package com.helix.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.PixelFormat;
import android.view.Gravity;
import android.view.WindowManager;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.lifecycle.LifecycleService;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.mediapipe.framework.image.BitmapImageBuilder;
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark;
import com.google.mediapipe.tasks.core.BaseOptions;
import com.google.mediapipe.tasks.vision.core.RunningMode;
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker;
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult;
import com.helix.app.gesture.GestureEngine;
import com.helix.app.gesture.HelixGestureActions;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.util.Log;

public class OverlayService extends LifecycleService {
  WindowManager wm;
  HelixView view;
  HandLandmarker lm;
  final ExecutorService exec = Executors.newSingleThreadExecutor();

  GestureEngine.Controller gc;
  ControlService gcFor;
  volatile float curX, curY;
  private final float[][] smooth = new float[21][2];
  private boolean hasSmooth = false;
  private static final float SMOOTH_ALPHA = 0.48f;
  volatile boolean paused = false;
  volatile String lastLabel = "Ready";
  volatile String seen = "-";
  long lastNotif = 0;
  Vibrator vib;
  NotificationManager nmgr;

  @Override public void onCreate() {
    super.onCreate();
    nmgr = getSystemService(NotificationManager.class);
    nmgr.createNotificationChannel(new NotificationChannel("helix", "Helix", NotificationManager.IMPORTANCE_LOW));
    vib = getSystemService(Vibrator.class);
    startForeground(1, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA);

    wm = (WindowManager) getSystemService(WINDOW_SERVICE);
    view = new HelixView(this);
    int size = (int) (getResources().getDisplayMetrics().density * 220);
    WindowManager.LayoutParams p = new WindowManager.LayoutParams(size, size,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT);
    p.gravity = Gravity.TOP | Gravity.END;
    p.y = 200;
    wm.addView(view, p);

    try {
      BaseOptions base = BaseOptions.builder().setModelAssetPath("hand_landmarker.task").build();
      HandLandmarker.HandLandmarkerOptions o = HandLandmarker.HandLandmarkerOptions.builder()
          .setBaseOptions(base).setNumHands(1).setRunningMode(RunningMode.IMAGE).build();
      lm = HandLandmarker.createFromOptions(this, o);
    } catch (Exception e) {
      lm = null;
      Log.e("Helix", "Could not load hand_landmarker.task model", e);
    }

    ListenableFuture<ProcessCameraProvider> fut = ProcessCameraProvider.getInstance(this);
    fut.addListener(() -> {
      try {
        ProcessCameraProvider cp = fut.get();
        ImageAnalysis ia = new ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
            .build();
        ia.setAnalyzer(exec, this::analyze);
        cp.bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, ia);
      } catch (Exception e) {
        Log.e("Helix", "Could not start front camera", e);
      }
    }, getMainExecutor());
  }

  Notification buildNotification() {
    PendingIntent stop = PendingIntent.getService(this, 0,
        new Intent(this, OverlayService.class).setAction("STOP"), PendingIntent.FLAG_IMMUTABLE);
    PendingIntent pause = PendingIntent.getService(this, 1,
        new Intent(this, OverlayService.class).setAction("PAUSE"), PendingIntent.FLAG_IMMUTABLE);
    return new Notification.Builder(this, "helix")
        .setContentTitle(paused ? "Hand Helix paused" : "Hand Helix is running")
        .setContentText(paused ? "Gestures are off" : "Seeing: " + seen + "  |  Last: " + lastLabel)
        .setSmallIcon(android.R.drawable.ic_menu_camera)
        .setOnlyAlertOnce(true)
        .addAction(new Notification.Action.Builder(
            paused ? android.R.drawable.ic_media_play : android.R.drawable.ic_media_pause,
            paused ? "Resume" : "Pause", pause).build())
        .addAction(new Notification.Action.Builder(android.R.drawable.ic_delete, "Stop", stop).build())
        .build();
  }

  void onPoseChanged(String pose) {
    seen = pose;
    long now = System.currentTimeMillis();
    if (nmgr != null && now - lastNotif > 300) {
      lastNotif = now;
      nmgr.notify(1, buildNotification());
    }
  }

  void onGestureFired(String label) {
    lastLabel = label;
    if (vib != null && vib.hasVibrator()) {
      vib.vibrate(VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE));
    }
    if (nmgr != null) nmgr.notify(1, buildNotification());
  }

  void analyze(ImageProxy img) {
    Bitmap bmp = null;
    Bitmap r = null;
    try {
      if (lm == null) return;
      bmp = img.toBitmap();
      Matrix m = new Matrix();
      m.postRotate(img.getImageInfo().getRotationDegrees());
      r = Bitmap.createBitmap(bmp, 0, 0, bmp.getWidth(), bmp.getHeight(), m, true);
      HandLandmarkerResult res = lm.detect(new BitmapImageBuilder(r).build());
      if (!res.landmarks().isEmpty()) {
        List<NormalizedLandmark> raw = res.landmarks().get(0);
        List<GestureEngine.Pt> filtered = smoothLandmarks(raw);
        NormalizedLandmark w = raw.get(0), m9 = raw.get(9);
        double palm = d(w, m9);
        if (palm < 1e-4) palm = .1;
        double avg = (d(w, raw.get(8)) + d(w, raw.get(12)) + d(w, raw.get(16)) + d(w, raw.get(20))) / 4 / palm;
        float open = (float) Math.max(0, Math.min(1, (avg - 1.0) / 0.9));
        float pinch = d(raw.get(4), raw.get(8)) / palm < .45 ? 1f : 0f;
        view.setHand(1f - m9.x(), m9.y(), open, pinch);
        if (!paused) feedGestures(filtered);
      } else {
        hasSmooth = false;
        if (gc != null) gc.onFrame(System.currentTimeMillis(), null);
      }
    } catch (Exception e) {
      Log.e("Helix", "Camera/hand analysis failed", e);
    } finally {
      if (r != null && r != bmp && !r.isRecycled()) r.recycle();
      if (bmp != null && !bmp.isRecycled()) bmp.recycle();
      img.close();
    }
  }

  List<GestureEngine.Pt> smoothLandmarks(List<NormalizedLandmark> raw) {
    List<GestureEngine.Pt> out = new ArrayList<>(raw.size());
    for (int i = 0; i < raw.size(); i++) {
      float x = raw.get(i).x();
      float y = raw.get(i).y();
      if (!hasSmooth) {
        smooth[i][0] = x;
        smooth[i][1] = y;
      } else {
        smooth[i][0] += (x - smooth[i][0]) * SMOOTH_ALPHA;
        smooth[i][1] += (y - smooth[i][1]) * SMOOTH_ALPHA;
      }
      out.add(new GestureEngine.Pt(smooth[i][0], smooth[i][1]));
    }
    hasSmooth = true;
    return out;
  }

  void feedGestures(List<GestureEngine.Pt> pts) {
    ControlService cs = ControlService.instance;
    if (cs == null) return;
    android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
    // Tap at the midpoint between thumb tip and index tip, not at the palm.
    GestureEngine.Pt thumb = pts.get(4);
    GestureEngine.Pt index = pts.get(8);
    curX = (1f - ((thumb.x + index.x) * 0.5f)) * dm.widthPixels;
    curY = ((thumb.y + index.y) * 0.5f) * dm.heightPixels;
    if (gc == null || gcFor != cs) {
      gcFor = cs;
      gc = new GestureEngine.Controller(
          new HelixGestureActions(cs, () -> new float[]{curX, curY}),
          new GestureEngine.AppMap(this));
      gc.setListener(this::onGestureFired);
      gc.setPoseListener(this::onPoseChanged);
    }
    gc.onFrame(System.currentTimeMillis(), pts);
  }

  static double d(NormalizedLandmark a, NormalizedLandmark b) {
    return Math.hypot(a.x() - b.x(), a.y() - b.y());
  }

  @Override public int onStartCommand(Intent intent, int flags, int startId) {
    super.onStartCommand(intent, flags, startId);
    if (intent != null) {
      if ("STOP".equals(intent.getAction())) {
        stopSelf();
      } else if ("PAUSE".equals(intent.getAction())) {
        paused = !paused;
        if (gc != null) gc.reset();
        if (nmgr != null) nmgr.notify(1, buildNotification());
      }
    }
    return START_NOT_STICKY;
  }

  @Override public void onDestroy() {
    super.onDestroy();
    if (view != null) wm.removeView(view);
    if (lm != null) lm.close();
    exec.shutdown();
  }
}
