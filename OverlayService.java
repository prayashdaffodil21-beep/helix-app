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

public class OverlayService extends LifecycleService {
  WindowManager wm;
  HelixView view;
  HandLandmarker lm;
  final ExecutorService exec = Executors.newSingleThreadExecutor();

  GestureEngine.Controller gc;
  ControlService gcFor;
  volatile float curX, curY;
  private final float[][] smoothLandmarks = new float[21][2];
  private boolean hasSmoothLandmarks = false;

  @Override public void onCreate() {
    super.onCreate();
    NotificationManager nm = getSystemService(NotificationManager.class);
    nm.createNotificationChannel(new NotificationChannel("helix", "Helix", NotificationManager.IMPORTANCE_LOW));
    Intent stop = new Intent(this, OverlayService.class).setAction("STOP");
    PendingIntent pi = PendingIntent.getService(this, 0, stop, PendingIntent.FLAG_IMMUTABLE);
    Notification n = new Notification.Builder(this, "helix")
        .setContentTitle("Hand Helix is running")
        .setSmallIcon(android.R.drawable.ic_menu_camera)
        .addAction(new Notification.Action.Builder(android.R.drawable.ic_delete, "Stop", pi).build())
        .build();
    startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA);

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
    } catch (Exception e) { lm = null; }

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
      } catch (Exception e) { }
    }, getMainExecutor());
  }

  void analyze(ImageProxy img) {
    Bitmap bmp = null;
    Bitmap rotated = null;
    try {
      if (lm == null) return;

      bmp = img.toBitmap();
      Matrix matrix = new Matrix();
      matrix.postRotate(img.getImageInfo().getRotationDegrees());
      rotated = Bitmap.createBitmap(
          bmp, 0, 0, bmp.getWidth(), bmp.getHeight(), matrix, true
      );

      HandLandmarkerResult res =
          lm.detect(new BitmapImageBuilder(rotated).build());

      if (!res.landmarks().isEmpty()) {
        List<NormalizedLandmark> landmarks = res.landmarks().get(0);
        NormalizedLandmark wrist = landmarks.get(0);
        NormalizedLandmark middleMcp = landmarks.get(9);

        double palm = d(wrist, middleMcp);
        if (palm < 1e-4) palm = .1;

        double avg = (
            d(wrist, landmarks.get(8)) +
            d(wrist, landmarks.get(12)) +
            d(wrist, landmarks.get(16)) +
            d(wrist, landmarks.get(20))
        ) / 4 / palm;

        float open = (float) Math.max(0, Math.min(1, (avg - 1.0) / 0.9));
        float pinch = d(landmarks.get(4), landmarks.get(8)) / palm < .45 ? 1f : 0f;

        feedGestures(landmarks);
        float[] center = smoothLandmarks[9];
        view.setHand(1f - center[0], center[1], open, pinch);
      } else {
        hasSmoothLandmarks = false;
        if (gc != null) gc.onFrame(System.currentTimeMillis(), null);
      }
    } catch (Exception e) {
      android.util.Log.e("Helix", "Frame analysis failed", e);
    } finally {
      if (rotated != null && rotated != bmp && !rotated.isRecycled()) {
        rotated.recycle();
      }
      if (bmp != null && !bmp.isRecycled()) {
        bmp.recycle();
      }
      img.close();
    }
  }

  void feedGestures(List<NormalizedLandmark> landmarks) {
    ControlService cs = ControlService.instance;
    if (cs == null) return;

    android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
    List<GestureEngine.Pt> pts = new ArrayList<>(landmarks.size());

    // Low-pass filtering reduces frame-to-frame landmark jitter.
    final float alpha = hasSmoothLandmarks ? 0.38f : 1f;
    for (int i = 0; i < landmarks.size(); i++) {
      NormalizedLandmark point = landmarks.get(i);
      float x = point.x();
      float y = point.y();

      if (hasSmoothLandmarks) {
        x = smoothLandmarks[i][0] +
            alpha * (x - smoothLandmarks[i][0]);
        y = smoothLandmarks[i][1] +
            alpha * (y - smoothLandmarks[i][1]);
      }

      smoothLandmarks[i][0] = x;
      smoothLandmarks[i][1] = y;
      pts.add(new GestureEngine.Pt(x, y));
    }
    hasSmoothLandmarks = true;

    curX = (1f - smoothLandmarks[9][0]) * dm.widthPixels;
    curY = smoothLandmarks[9][1] * dm.heightPixels;

    if (gc == null || gcFor != cs) {
      gcFor = cs;
      gc = new GestureEngine.Controller(
          new HelixGestureActions(cs, () -> new float[]{curX, curY}),
          new GestureEngine.AppMap(this)
      );
    }

    gc.onFrame(System.currentTimeMillis(), pts);
  }

  static double d(NormalizedLandmark a, NormalizedLandmark b) {
    return Math.hypot(a.x() - b.x(), a.y() - b.y());
  }

  @Override public int onStartCommand(Intent intent, int flags, int startId) {
    super.onStartCommand(intent, flags, startId);
    if (intent != null && "STOP".equals(intent.getAction())) stopSelf();
    return START_NOT_STICKY;
  }

  @Override public void onDestroy() {
    super.onDestroy();
    if (view != null) wm.removeView(view);
    if (lm != null) lm.close();
    exec.shutdown();
  }
}
