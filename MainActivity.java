package com.helix.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.helix.app.gesture.AppPickerActivity;

public class MainActivity extends Activity {

  static final String CHEAT_SHEET =
      "GESTURES (hold still, hand upright, arm's length from the front camera)\n\n"
    + "Fist (0.6s): lock phone\n"
    + "Open palm (1.2s): wake screen\n"
    + "Open palm sweep: swipe on screen\n"
    + "Pinch thumb + index: tap\n"
    + "Pinch thumb + middle / ring / pinky: open app 1 / 2 / 3\n"
    + "Two fingers up (0.5s): Home\n"
    + "Two fingers, sweep left / right: previous / next track\n"
    + "Two fingers, sweep up / down: volume up / down\n"
    + "Three fingers up (0.5s): Recent apps\n"
    + "Thumbs up (0.5s): Back\n"
    + "Thumbs down (0.5s): volume down\n"
    + "Rock sign (0.5s): volume up\n"
    + "Shaka (0.6s): notifications\n"
    + "L shape (1s): screenshot\n"
    + "Point (0.8s): play / pause\n"
    + "Point and draw a circle clockwise: quick settings\n"
    + "Point and draw a circle counter-clockwise: flashlight\n\n"
    + "Show the pose and hold it still: it takes about 0.3s to lock on. The notification shows 'Seeing: ...' (what the camera thinks your hand is) and 'Last: ...' (the last action). The phone vibrates each time a gesture fires. Use Pause in the notification to switch gestures off.";

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    LinearLayout l = new LinearLayout(this);
    l.setOrientation(LinearLayout.VERTICAL);
    l.setGravity(Gravity.CENTER_HORIZONTAL);
    l.setPadding(48, 96, 48, 48);
    TextView t = new TextView(this);
    t.setTextSize(18);
    t.setText("Hand Helix\n\nTap Start and allow camera, notifications and 'display over other apps'. Tap Start again after each permission. Then open any app.");
    Button s = new Button(this); s.setText("Start");
    Button x = new Button(this); x.setText("Stop");
    Button acc = new Button(this); acc.setText("Accessibility settings");
    Button apps = new Button(this); apps.setText("Choose apps for pinches");
    s.setOnClickListener(v -> start());
    x.setOnClickListener(v -> stopService(new Intent(this, OverlayService.class)));
    acc.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
    apps.setOnClickListener(v -> startActivity(new Intent(this, AppPickerActivity.class)));
    TextView cheat = new TextView(this);
    cheat.setTextSize(14);
    cheat.setPadding(0, 32, 0, 0);
    cheat.setText(CHEAT_SHEET);
    l.addView(t); l.addView(s); l.addView(x); l.addView(acc); l.addView(apps); l.addView(cheat);
    ScrollView sv = new ScrollView(this);
    sv.addView(l);
    setContentView(sv);
  }

  void start() {
    if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
      requestPermissions(new String[]{Manifest.permission.CAMERA, "android.permission.POST_NOTIFICATIONS"}, 1);
      return;
    }
    if (!Settings.canDrawOverlays(this)) {
      startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
          Uri.parse("package:" + getPackageName())));
      return;
    }
    startForegroundService(new Intent(this, OverlayService.class));
  }
}
