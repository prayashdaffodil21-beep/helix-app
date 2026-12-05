package com.helix.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
  private TextView status;

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    LinearLayout root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setGravity(Gravity.CENTER_HORIZONTAL);
    root.setPadding(40, 48, 40, 32);

    TextView title = new TextView(this);
    title.setText("HELIX GESTURE CONTROL");
    title.setTextSize(24);
    title.setGravity(Gravity.CENTER);
    root.addView(title);

    TextView info = new TextView(this);
    info.setText("Background hand tracking. No spiral, floating window, drawing, or overlay is used. Keep the Helix notification visible while the camera service is running.");
    info.setTextSize(15);
    info.setPadding(0, 20, 0, 20);
    root.addView(info);

    status = new TextView(this);
    status.setText("Status: stopped");
    status.setTextSize(14);
    root.addView(status);

    Button start = new Button(this);
    start.setText("START HELIX");
    start.setOnClickListener(v -> startHelix());
    root.addView(start);

    Button stop = new Button(this);
    stop.setText("STOP HELIX");
    stop.setOnClickListener(v -> {
      stopService(new Intent(this, GestureService.class));
      status.setText("Status: stopped");
    });
    root.addView(stop);

    Button accessibility = new Button(this);
    accessibility.setText("ENABLE ACCESSIBILITY CONTROLS");
    accessibility.setOnClickListener(v ->
        startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
    root.addView(accessibility);

    Button apps = new Button(this);
    apps.setText("GESTURE APP SHORTCUTS");
    apps.setOnClickListener(v ->
        startActivity(new Intent(this, com.helix.app.gesture.AppPickerActivity.class)));
    root.addView(apps);

    setContentView(root);
  }

  private void startHelix() {
    if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
      requestPermissions(new String[]{Manifest.permission.CAMERA}, 10);
      return;
    }
    if (android.os.Build.VERSION.SDK_INT >= 33 &&
        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
      requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 11);
      return;
    }
    startForegroundService(new Intent(this, GestureService.class));
    status.setText("Status: starting — check the Helix notification");
    Toast.makeText(this, "Helix starting in background", Toast.LENGTH_SHORT).show();
  }

  @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
    super.onRequestPermissionsResult(requestCode, permissions, results);
    if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
      if (requestCode == 10) startHelix();
      else if (requestCode == 11) startHelix();
    } else {
      Toast.makeText(this, "Permission is required to run Helix.", Toast.LENGTH_LONG).show();
    }
  }
}
