
package com.helix.app.gesture;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class AppPickerActivity extends Activity {

    private GestureEngine.AppMap map;
    private PackageManager pm;
    private final List<AppEntry> apps = new ArrayList<>();

    private static class AppEntry {
        String name;
        String packageName;
        Drawable icon;

        AppEntry(String name, String packageName, Drawable icon) {
            this.name = name;
            this.packageName = packageName;
            this.icon = icon;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        map = new GestureEngine.AppMap(this);
        pm = getPackageManager();

        loadApps();
        createInterface();
    }

    private void loadApps() {
        apps.clear();

        Intent launcher = new Intent(Intent.ACTION_MAIN);
        launcher.addCategory(Intent.CATEGORY_LAUNCHER);

        List<ResolveInfo> results =
                pm.queryIntentActivities(launcher, 0);

        for (ResolveInfo r : results) {
            String pkg = r.activityInfo.packageName;

            boolean exists = false;
            for (AppEntry entry : apps) {
                if (entry.packageName.equals(pkg)) {
                    exists = true;
                    break;
                }
            }

            if (exists) continue;

            try {
                String name = r.loadLabel(pm).toString();
                Drawable icon = r.loadIcon(pm);

                apps.add(new AppEntry(name, pkg, icon));

            } catch (Exception ignored) {
            }
        }

        Collections.sort(apps, (a, b) ->
                a.name.compareToIgnoreCase(b.name));
    }

    private void createInterface() {

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(32, 40, 32, 24);

        TextView title = new TextView(this);
        title.setText("HELIX APP CONTROL");
        title.setTextSize(25);
        title.setTypeface(null, Typeface.BOLD);

        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText(
                "Assign apps to up to 14 gestures. An assigned app takes priority over that gesture's default action."
        );
        subtitle.setTextSize(14);
        subtitle.setPadding(0, 8, 0, 24);

        root.addView(subtitle);

        addSlot(
                root,
                GestureEngine.Gesture.PINCH_MIDDLE,
                "Thumb + Middle Finger"
        );

        addSlot(
                root,
                GestureEngine.Gesture.PINCH_RING,
                "Thumb + Ring Finger"
        );

        addSlot(root, GestureEngine.Gesture.PINCH_PINKY, "Thumb + Pinky Finger");
        addSlot(root, GestureEngine.Gesture.POINT, "Index Finger Point");
        addSlot(root, GestureEngine.Gesture.TWO_UP, "Two Fingers");
        addSlot(root, GestureEngine.Gesture.THREE_UP, "Three Fingers");
        addSlot(root, GestureEngine.Gesture.OPEN_PALM, "Open Palm");
        addSlot(root, GestureEngine.Gesture.SHAKA, "Shaka Sign");
        addSlot(root, GestureEngine.Gesture.ROCK, "Rock Sign");
        addSlot(root, GestureEngine.Gesture.L_SHAPE, "L Shape");
        addSlot(root, GestureEngine.Gesture.THUMBS_UP, "Thumbs Up");
        addSlot(root, GestureEngine.Gesture.THUMBS_DOWN, "Thumbs Down");
        addSlot(root, GestureEngine.Gesture.FIST, "Fist (overrides lock)");

        Button refresh = new Button(this);
        refresh.setText("Refresh Installed Apps");

        refresh.setOnClickListener(v -> {
            loadApps();
            createInterface();
            Toast.makeText(
                    this,
                    "App list refreshed",
                    Toast.LENGTH_SHORT
            ).show();
        });

        root.addView(refresh);

        TextView count = new TextView(this);
        count.setText("Detected apps: " + apps.size());
        count.setTextSize(13);
        count.setPadding(0, 16, 0, 0);

        root.addView(count);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);

        setContentView(scroll);
    }

    private void addSlot(
            LinearLayout root,
            GestureEngine.Gesture gesture,
            String label
    ) {

        Button button = new Button(this);

        refreshButton(button, gesture, label);

        button.setOnClickListener(v ->
                showAppPicker(gesture, label, button)
        );

        root.addView(button);
    }

    private void refreshButton(
            Button button,
            GestureEngine.Gesture gesture,
            String label
    ) {

        String pkg = map.get(gesture);
        String appName = "Not assigned";

        for (AppEntry app : apps) {
            if (app.packageName.equals(pkg)) {
                appName = app.name;
                break;
            }
        }

        button.setText(label + "\n" + appName);
    }

    private void showAppPicker(
            GestureEngine.Gesture gesture,
            String label,
            Button button
    ) {

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(24, 16, 24, 8);

        EditText search = new EditText(this);
        search.setSingleLine(true);
        search.setHint("Search installed apps...");

        layout.addView(search);

        ListView listView = new ListView(this);

        AppAdapter adapter = new AppAdapter();

        listView.setAdapter(adapter);

        layout.addView(
                listView,
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        480
                )
        );

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Choose app for " + label)
                .setView(layout)
                .setNegativeButton("Cancel", null)
                .setNeutralButton("Clear assignment", (d, which) -> {
                    map.set(gesture, null);
                    refreshButton(button, gesture, label);
                })
                .create();

        listView.setOnItemClickListener((parent, view, position, id) -> {

            AppEntry selected = adapter.getItem(position);

            if (selected != null) {
                map.set(gesture, selected.packageName);

                refreshButton(button, gesture, label);

                Toast.makeText(
                        this,
                        selected.name + " assigned",
                        Toast.LENGTH_SHORT
                ).show();

                dialog.dismiss();
            }
        });

        search.addTextChangedListener(new TextWatcher() {

            @Override
            public void beforeTextChanged(
                    CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(
                    CharSequence s, int start, int before, int count) {
                adapter.filter(s.toString());
            }

            @Override
            public void afterTextChanged(Editable e) {
            }
        });

        dialog.show();
    }

    private class AppAdapter extends BaseAdapter {

        private final List<AppEntry> filtered = new ArrayList<>();

        AppAdapter() {
            filtered.addAll(apps);
        }

        void filter(String query) {

            filtered.clear();

            String q = query.toLowerCase(Locale.ROOT);

            for (AppEntry app : apps) {
                if (app.name.toLowerCase(Locale.ROOT).contains(q)
                        || app.packageName.toLowerCase(Locale.ROOT).contains(q)) {
                    filtered.add(app);
                }
            }

            notifyDataSetChanged();
        }

        @Override
        public int getCount() {
            return filtered.size();
        }

        @Override
        public AppEntry getItem(int position) {
            return filtered.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(
                int position,
                View convertView,
                ViewGroup parent
        ) {

            LinearLayout row = new LinearLayout(AppPickerActivity.this);

            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(12, 12, 12, 12);

            AppEntry app = getItem(position);

            ImageView icon = new ImageView(AppPickerActivity.this);
            icon.setImageDrawable(app.icon);

            row.addView(
                    icon,
                    new LinearLayout.LayoutParams(52, 52)
            );

            TextView name = new TextView(AppPickerActivity.this);
            name.setText(app.name);
            name.setTextSize(16);
            name.setPadding(20, 0, 0, 0);

            row.addView(
                    name,
                    new LinearLayout.LayoutParams(
                            0,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            1
                    )
            );

            return row;
        }
    }
}
