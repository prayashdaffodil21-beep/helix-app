package com.helix.app.gesture;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.Collections;
import java.util.List;

public class AppPickerActivity extends Activity {
    private GestureEngine.AppMap map;
    private List<ResolveInfo> apps;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        map = new GestureEngine.AppMap(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(48, 96, 48, 48);
        TextView t = new TextView(this);
        t.setText("Pinch thumb to a finger to open an app");
        t.setTextSize(18f);
        root.addView(t);

        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        apps = getPackageManager().queryIntentActivities(launcher, 0);
        Collections.sort(apps, (a, c) -> a.loadLabel(getPackageManager()).toString()
                .compareToIgnoreCase(c.loadLabel(getPackageManager()).toString()));

        addSlot(root, GestureEngine.Gesture.PINCH_MIDDLE, "Thumb + Middle");
        addSlot(root, GestureEngine.Gesture.PINCH_RING, "Thumb + Ring");
        addSlot(root, GestureEngine.Gesture.PINCH_PINKY, "Thumb + Pinky");
        setContentView(root);
    }

    private void addSlot(LinearLayout root, GestureEngine.Gesture g, String label) {
        Button btn = new Button(this);
        refresh(btn, g, label);
        btn.setOnClickListener(v -> {
            String[] names = new String[apps.size()];
            for (int i = 0; i < names.length; i++) names[i] = apps.get(i).loadLabel(getPackageManager()).toString();
            new AlertDialog.Builder(this).setTitle(label).setItems(names, (dlg, i) -> {
                map.set(g, apps.get(i).activityInfo.packageName);
                refresh(btn, g, label);
            }).show();
        });
        root.addView(btn);
    }

    private void refresh(Button btn, GestureEngine.Gesture g, String label) {
        String pkg = map.get(g), name = "not set";
        for (ResolveInfo r : apps) {
            if (r.activityInfo.packageName.equals(pkg)) { name = r.loadLabel(getPackageManager()).toString(); break; }
        }
        btn.setText(label + ": " + name);
    }
}
