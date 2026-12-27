package de.qashqai.panel;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.location.*;
import android.media.AudioManager;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.util.*;

public class MainActivity extends Activity implements LocationListener {
    private GaugeView gauge;
    private TextView digital;
    private FrameLayout bottom;
    private LocationManager lm;
    private String open = "";

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = column();
        root.setBackgroundColor(Color.BLACK);

        digital = new TextView(this);
        digital.setTextColor(Color.WHITE);
        digital.setTextSize(48);
        digital.setGravity(Gravity.CENTER);
        digital.setText("0 km/h");
        digital.setVisibility(View.GONE);
        root.addView(digital);

        gauge = new GaugeView(this);
        root.addView(gauge, new LinearLayout.LayoutParams(-1, 0, 1));

        bottom = new FrameLayout(this);
        bottom.setVisibility(View.GONE);
        root.addView(bottom, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout bar = new LinearLayout(this);
        add(bar, "Müzik", v -> show("music"));
        add(bar, "Uygulamalar", v -> show("apps"));
        add(bar, "Sağ ekran", v -> openRight());
        add(bar, "Ayarlar", v -> settings());
        root.addView(bar);
        setContentView(root);

        lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION}, 1);
    }

    /* Same button again returns to the analog gauge. */
    private void show(String what) {
        open = open.equals(what) ? "" : what;
        boolean panel = !open.isEmpty();
        gauge.setVisibility(panel ? View.GONE : View.VISIBLE);
        digital.setVisibility(panel ? View.VISIBLE : View.GONE);
        bottom.setVisibility(panel ? View.VISIBLE : View.GONE);
        bottom.removeAllViews();
        if (open.equals("music")) bottom.addView(music());
        if (open.equals("apps")) bottom.addView(apps());
    }

    private View music() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER);
        add(row, "⏮", v -> key(KeyEvent.KEYCODE_MEDIA_PREVIOUS));
        add(row, "⏯", v -> key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE));
        add(row, "⏭", v -> key(KeyEvent.KEYCODE_MEDIA_NEXT));
        add(row, "Aç", v -> openMusic());
        return row;
    }

    private void key(int code) {
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
        am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
    }

    private View apps() {
        PackageManager pm = getPackageManager();
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> list = pm.queryIntentActivities(i, 0);
        list.sort(new ResolveInfo.DisplayNameComparator(pm));
        List<String> names = new ArrayList<>();
        for (ResolveInfo r : list) names.add(r.loadLabel(pm).toString());
        GridView grid = new GridView(this);
        grid.setNumColumns(3);
        grid.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, names));
        grid.setOnItemClickListener((a, v, pos, id) -> {
            Intent start = pm.getLaunchIntentForPackage(list.get(pos).activityInfo.packageName);
            if (start != null) startActivity(start);
        });
        return grid;
    }

    private void openRight() {
        String pkg = prefs().getString("right", "com.google.android.apps.maps");
        launch(pkg, Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT);
    }

    private void openMusic() {
        String pkg = prefs().getString("music", null);
        if (pkg == null) pick("music");
        else launch(pkg, Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    private void launch(String pkg, int flags) {
        Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) {
            Toast.makeText(this, "Uygulama bulunamadı, Ayarlar'dan seç", Toast.LENGTH_SHORT).show();
            return;
        }
        i.addFlags(flags);
        startActivity(i);
    }

    private SharedPreferences prefs() { return getSharedPreferences("panel", MODE_PRIVATE); }

    private void settings() {
        new AlertDialog.Builder(this)
                .setTitle("Ayarlar")
                .setItems(new String[]{"Sağ ekran: navi veya uygulama", "Müzik uygulaması"},
                        (d, which) -> pick(which == 0 ? "right" : "music"))
                .show();
    }

    private void pick(String setting) {
        PackageManager pm = getPackageManager();
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> list = pm.queryIntentActivities(i, 0);
        list.sort(new ResolveInfo.DisplayNameComparator(pm));
        String[] names = new String[list.size()];
        for (int n = 0; n < names.length; n++) names[n] = list.get(n).loadLabel(pm).toString();
        new AlertDialog.Builder(this)
                .setTitle("Uygulama seç")
                .setItems(names, (d, n) -> prefs().edit()
                        .putString(setting, list.get(n).activityInfo.packageName).apply())
                .show();
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private void add(LinearLayout parent, String text, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(text);
        b.setOnClickListener(click);
        parent.addView(b, new LinearLayout.LayoutParams(0, -2, 1));
    }

    @Override protected void onStart() {
        super.onStart();
        listen();
    }

    /* onStop, not onPause: in split screen the gauge must keep updating while Maps has focus. */
    @Override protected void onStop() {
        lm.removeUpdates(this);
        super.onStop();
    }

    @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) { listen(); }

    private void listen() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                && lm.getAllProviders().contains(LocationManager.GPS_PROVIDER))
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 500, 0, this);
    }

    @Override public void onLocationChanged(Location l) {
        float kmh = l.hasSpeed() ? l.getSpeed() * 3.6f : 0;
        gauge.setSpeed(kmh);
        digital.setText(Math.round(kmh) + " km/h");
    }
    @Override public void onStatusChanged(String p, int s, Bundle e) {}
    @Override public void onProviderEnabled(String p) {}
    @Override public void onProviderDisabled(String p) {}
}
