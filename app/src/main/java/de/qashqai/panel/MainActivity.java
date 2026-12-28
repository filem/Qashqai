package de.qashqai.panel;

import android.Manifest;
import android.accessibilityservice.AccessibilityService;
import android.app.Activity;
import android.app.ActivityOptions;
import android.app.AlertDialog;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Rect;
import android.location.*;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.*;
import java.util.*;

public class MainActivity extends Activity implements LocationListener, PanelView.Actions {
    private PanelView panel;
    private GridView grid;
    private WebView map;
    private Button route;
    private LeftScreen leftScreen;
    private LocationManager lm;
    private AudioManager am;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            refresh();
            handler.postDelayed(this, 1000);
        }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        am = (AudioManager) getSystemService(AUDIO_SERVICE);
        lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        FrameLayout root = new FrameLayout(this);
        panel = new PanelView(this, this);
        panel.windows = mapShown() || windowMode();
        root.addView(panel);
        map = map();
        root.addView(map);
        route = new Button(this);
        route.setText("Yol tarifi");
        route.setAllCaps(false);
        route.setTextColor(Color.WHITE);
        android.graphics.drawable.GradientDrawable pill = new android.graphics.drawable.GradientDrawable();
        pill.setColor(0xFF4B6BFF);
        pill.setCornerRadius(60);
        route.setBackground(pill);
        route.setPadding(32, 0, 32, 0);
        route.setOnClickListener(v -> launch(prefs().getString("right", "com.google.android.apps.maps"),
                Intent.FLAG_ACTIVITY_NEW_TASK));
        root.addView(route);
        grid = apps();
        grid.setVisibility(View.GONE);
        root.addView(grid);
        leftScreen = new LeftScreen(this, () -> mode(PanelView.Mode.HOME));
        leftScreen.setVisibility(View.GONE);
        root.addView(leftScreen);
        panel.addOnLayoutChangeListener((v, l, t, r, bt, ol, ot, or, ob) -> {
            Rect a = panel.appArea();
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(a.width(), a.height());
            lp.leftMargin = a.left;
            lp.topMargin = a.top;
            grid.post(() -> {
                grid.setLayoutParams(lp);
                placeMap();
                Rect s = panel.leftWindow();
                Rect pane = panel.appArea();
                FrameLayout.LayoutParams lw = new FrameLayout.LayoutParams(pane.width(), s.bottom);
                lw.leftMargin = pane.left;
                leftScreen.setLayoutParams(lw);
            });
        });
        setContentView(root);
        autoSplit();
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION}, 1);
    }

    /* Opened again from the car's launcher: restore the two halves. */
    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent.getBooleanExtra("apps", false)) mode(PanelView.Mode.APPS);
        autoSplit();
    }

    private void autoSplit() {
        handler.postDelayed(() -> {
            if (!isInMultiWindowMode() && (windowMode() || !mapShown() && SplitService.instance != null) && hasWindowFocus()) openRight();
        }, 1500);
    }

    @Override public void on(String id) {
        switch (id) {
            case "home": mode(PanelView.Mode.HOME); break;
            case "music": mode(panel.mode == PanelView.Mode.MUSIC ? PanelView.Mode.HOME : PanelView.Mode.MUSIC); break;
            case "apps": mode(panel.mode == PanelView.Mode.APPS ? PanelView.Mode.HOME : PanelView.Mode.APPS); break;
            /* The empty right frame: bring the built-in map back. */
            case "right":
                prefs().edit().putBoolean("map", true).putBoolean("windows", false).apply();
                refresh();
                panel.requestLayout();
                break;
            case "settings": settings(); break;
            case "player": openMusic(); break;
            case "phone": system(Intent.ACTION_DIAL); break;
            case "up": volume(AudioManager.ADJUST_RAISE); break;
            case "down": volume(AudioManager.ADJUST_LOWER); break;
            case "mute": volume(AudioManager.ADJUST_TOGGLE_MUTE); break;
            case "prev": key(KeyEvent.KEYCODE_MEDIA_PREVIOUS); break;
            case "play": key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE); break;
            case "next": key(KeyEvent.KEYCODE_MEDIA_NEXT); break;
        }
        handler.postDelayed(this::refresh, 300);
    }

    private void mode(PanelView.Mode m) {
        panel.mode = m;
        grid.setVisibility(m == PanelView.Mode.APPS ? View.VISIBLE : View.GONE);
        leftScreen.setVisibility(m == PanelView.Mode.HOME && leftScreen.open ? View.VISIBLE : View.GONE);
        panel.invalidate();
    }

    /* Opens the app inside the left half. False when Shizuku is not running. */
    private boolean openLeft(Intent i) {
        if (isInMultiWindowMode()) return false;
        if (!leftScreen.available()) {
            Toast.makeText(this, "Shizuku çalışmıyor: uygulama tam ekran açılıyor", Toast.LENGTH_LONG).show();
            return false;
        }
        ComponentName target = i.resolveActivity(getPackageManager());
        if (target == null) return false;
        leftScreen.open = true;
        mode(PanelView.Mode.HOME);
        leftScreen.show(target.flattenToString());
        return true;
    }

    private void volume(int direction) {
        am.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, 0);
    }

    private void system(String action) {
        try {
            start(new Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), false);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, "Bu cihazda açılamadı", Toast.LENGTH_SHORT).show();
        }
    }

    /* Volume, clock and current song. */
    private void refresh() {
        boolean windows = mapShown() || windowMode();
        if (panel.windows != windows) {
            panel.windows = windows;
            panel.layoutPane();
            panel.requestLayout();
        }
        panel.volume = am.getStreamVolume(AudioManager.STREAM_MUSIC);
        panel.muted = am.isStreamMute(AudioManager.STREAM_MUSIC);
        panel.playing = am.isMusicActive();
        MediaController player = null;
        try {
            MediaSessionManager sessions = (MediaSessionManager) getSystemService(MEDIA_SESSION_SERVICE);
            List<MediaController> all = sessions.getActiveSessions(new ComponentName(this, MediaListener.class));
            if (!all.isEmpty()) player = all.get(0);
        } catch (SecurityException e) {
            /* Notification access not granted yet. */
        }
        MediaMetadata m = player == null ? null : player.getMetadata();
        panel.title = m == null ? null : m.getString(MediaMetadata.METADATA_KEY_TITLE);
        panel.artist = m == null ? null : m.getString(MediaMetadata.METADATA_KEY_ARTIST);
        panel.art = m == null ? null : m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
        panel.duration = m == null ? 0 : m.getLong(MediaMetadata.METADATA_KEY_DURATION);
        PlaybackState state = player == null ? null : player.getPlaybackState();
        panel.position = 0;
        if (state != null) {
            panel.playing = state.getState() == PlaybackState.STATE_PLAYING;
            panel.position = state.getPosition();
            if (panel.playing)
                panel.position += (long) ((SystemClock.elapsedRealtime() - state.getLastPositionUpdateTime())
                        * state.getPlaybackSpeed());
        }
        panel.invalidate();
    }

    private void key(int code) {
        am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
        am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
    }

    private GridView apps() {
        PackageManager pm = getPackageManager();
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> list = pm.queryIntentActivities(i, 0);
        list.sort(new ResolveInfo.DisplayNameComparator(pm));
        GridView g = new GridView(this);
        g.setNumColumns(4);
        g.setAdapter(new BaseAdapter() {
            @Override public int getCount() { return list.size(); }
            @Override public Object getItem(int n) { return list.get(n); }
            @Override public long getItemId(int n) { return n; }
            @Override public View getView(int n, View old, ViewGroup parent) {
                TextView t = old == null ? new TextView(MainActivity.this) : (TextView) old;
                int size = parent.getWidth() / 9;
                android.graphics.drawable.Drawable d = list.get(n).loadIcon(pm);
                d.setBounds(0, 0, size, size);
                t.setCompoundDrawables(null, d, null, null);
                t.setText(list.get(n).loadLabel(pm));
                t.setTextColor(Color.WHITE);
                t.setSingleLine(true);
                t.setGravity(Gravity.CENTER);
                t.setPadding(4, 12, 4, 12);
                return t;
            }
        });
        g.setOnItemClickListener((a, v, pos, id) ->
                launch(list.get(pos).activityInfo.packageName, Intent.FLAG_ACTIVITY_NEW_TASK));
        /* Long press: open on the right half instead. */
        g.setOnItemLongClickListener((a, v, pos, id) -> {
            openRight(list.get(pos).activityInfo.packageName);
            return true;
        });
        return g;
    }

    /* The panel keeps the left half; the chosen app goes to the right half. */
    private void openRight() {
        openRight(prefs().getString("right", "com.google.android.apps.maps"));
    }

    private void openRight(String pkg) {
        if (windowMode()) {
            Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
            if (i != null) start(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), true);
            else Toast.makeText(this, "Uygulama bulunamadı, Ayarlar'dan seç", Toast.LENGTH_SHORT).show();
            return;
        }
        int flags = Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT;
        if (isInMultiWindowMode()) {
            launch(pkg, flags);
            return;
        }
        SplitService service = SplitService.instance;
        if (service == null) {
            new AlertDialog.Builder(this)
                    .setTitle("Bölünmüş ekran izni")
                    .setMessage("Erişilebilirlik ayarlarında \"Qashqai Panel\" hizmetini bir kez aç.")
                    .setPositiveButton("Ayarları aç", (d, w) -> system(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    .setNegativeButton("Vazgeç", null)
                    .show();
            return;
        }
        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN);
        handler.postDelayed(() -> {
            if (isInMultiWindowMode()) launch(pkg, flags);
            else Toast.makeText(this, "Ekran bölünemedi", Toast.LENGTH_LONG).show();
        }, 900);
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
        if ((flags & Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT) == 0) start(i, false);
        else startActivity(i);
    }

    private boolean windowMode() {
        return prefs().getBoolean("windows", false) && !isInMultiWindowMode();
    }

    /* In window mode apps open as free windows: the map on the right, others above the buttons. */
    private void start(Intent i, boolean right) {
        boolean app = i.getComponent() != null || Intent.ACTION_DIAL.equals(i.getAction());
        if (!right && app && openLeft(i)) return;
        if (!windowMode()) {
            startActivity(i);
            return;
        }
        ActivityOptions o = ActivityOptions.makeBasic();
        o.setLaunchBounds(right ? panel.rightWindow() : panel.leftWindow());
        try {
            /* 5 = freeform. Hidden API: newer Android needs hidden_api_policy=1 (see windowInfo). */
            ActivityOptions.class.getMethod("setLaunchWindowingMode", int.class).invoke(o, 5);
        } catch (ReflectiveOperationException e) {
            /* Bounds alone still work where freeform is the default. */
        }
        startActivity(i, o.toBundle());
    }

    /* What this device offers for window mode, to be read off a photo. */
    private void windowInfo() {
        boolean method = true;
        try {
            ActivityOptions.class.getMethod("setLaunchWindowingMode", int.class);
        } catch (NoSuchMethodException e) {
            method = false;
        }
        boolean feature = getPackageManager().hasSystemFeature(PackageManager.FEATURE_FREEFORM_WINDOW_MANAGEMENT);
        new AlertDialog.Builder(this)
                .setTitle("Pencere bilgisi")
                .setMessage("Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")\n"
                        + Build.MANUFACTURER + " " + Build.MODEL + "\n"
                        + "Cihaz serbest pencere özelliği: " + yes(feature) + "\n"
                        + "Geliştirici serbest pencere ayarı: "
                        + yes(Settings.Global.getInt(getContentResolver(), "enable_freeform_support", 0) == 1) + "\n"
                        + "Pencere komutu erişilebilir: " + yes(method) + "\n"
                        + "Shizuku çalışıyor: " + yes(leftScreen.available()) + "\n"
                        + "Shizuku izni: " + yes(leftScreen.permitted()))
                .setPositiveButton("Tamam", null)
                .show();
    }

    private static String yes(boolean b) { return b ? "VAR" : "YOK"; }

    /* The map is hidden in split screen, where another app has the right half. */
    private boolean mapShown() {
        return prefs().getBoolean("map", true) && !isInMultiWindowMode();
    }

    private WebView map() {
        WebView w = new WebView(this);
        w.getSettings().setJavaScriptEnabled(true);
        /* The OpenStreetMap tile servers ask apps to identify themselves. */
        w.getSettings().setUserAgentString(w.getSettings().getUserAgentString() + " QashqaiPanel/2.3");
        w.setBackgroundColor(Color.TRANSPARENT);
        w.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, android.graphics.Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), 28);
            }
        });
        w.setClipToOutline(true);
        try (java.io.InputStream in = getAssets().open("map.html")) {
            String html = new Scanner(in, "UTF-8").useDelimiter("\\A").next();
            w.loadDataWithBaseURL("https://github.com/filem/Qashqai/", html, "text/html", "UTF-8", null);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        w.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView v, String url) { showLastPosition(); }
        });
        return w;
    }

    private void placeMap() {
        boolean shown = mapShown() && !windowMode();
        int visibility = shown ? View.VISIBLE : View.GONE;
        map.setVisibility(visibility);
        route.setVisibility(visibility);
        if (!shown) return;
        Rect a = panel.rightWindow();
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(a.width(), a.height());
        lp.leftMargin = a.left;
        lp.topMargin = a.top;
        map.setLayoutParams(lp);
        FrameLayout.LayoutParams b = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.RIGHT);
        b.topMargin = a.top + 8;
        b.rightMargin = 16;
        route.setLayoutParams(b);
    }

    private void showPosition(Location l) {
        map.evaluateJavascript("window.pos&&pos(" + l.getLatitude() + "," + l.getLongitude() + ")", null);
    }

    private void showLastPosition() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return;
        for (String provider : new String[]{LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER}) {
            if (!lm.getAllProviders().contains(provider)) continue;
            Location l = lm.getLastKnownLocation(provider);
            if (l != null) showPosition(l);
        }
    }

    private SharedPreferences prefs() { return getSharedPreferences("panel", MODE_PRIVATE); }

    private void settings() {
        new AlertDialog.Builder(this)
                .setTitle("Ayarlar")
                .setItems(new String[]{"Sağ ekran: navi veya uygulama", "Müzik uygulaması",
                                "Şarkı bilgisi için izin ver",
                                "Bölünmüş ekran için izin ver", "Bluetooth",
                                prefs().getBoolean("map", true) ? "Dahili haritayı kapat" : "Dahili haritayı aç",
                                windowMode() ? "Pencere modunu kapat" : "Pencere modu (deneme)",
                                "Pencere bilgisi"},
                        (d, which) -> {
                            if (which == 2) system(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
                            else if (which == 3) system(Settings.ACTION_ACCESSIBILITY_SETTINGS);
                            else if (which == 4) system(Settings.ACTION_BLUETOOTH_SETTINGS);
                            else if (which == 5) {
                                prefs().edit().putBoolean("map", !prefs().getBoolean("map", true)).apply();
                                refresh();
                            }
                            else if (which == 6) {
                                prefs().edit().putBoolean("windows", !windowMode()).apply();
                                refresh();
                                panel.requestLayout();
                                if (windowMode()) openRight();
                            }
                            else if (which == 7) windowInfo();
                            else pick(which == 0 ? "right" : "music");
                        })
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
                .setItems(names, (d, n) -> {
                    String pkg = list.get(n).activityInfo.packageName;
                    prefs().edit().putString(setting, pkg).apply();
                    if (setting.equals("right")) {
                        /* A chosen app takes the right half instead of the built-in map. */
                        prefs().edit().putBoolean("map", false).putBoolean("windows", false).apply();
                        refresh();
                        openRight(pkg);
                    }
                })
                .show();
    }

    @Override protected void onDestroy() {
        leftScreen.destroy();
        super.onDestroy();
    }

    @Override protected void onStart() {
        super.onStart();
        if (SplitService.instance != null) SplitService.instance.hideBar();
        listen();
        handler.post(tick);
    }

    /* onStop, not onPause: in split screen the gauge must keep updating while Maps has focus. */
    @Override protected void onStop() {
        lm.removeUpdates(this);
        handler.removeCallbacks(tick);
        /* Another app now covers the panel on the left half. */
        if (isInMultiWindowMode() && SplitService.instance != null) SplitService.instance.showBar();
        super.onStop();
    }

    @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) { listen(); }

    private void listen() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                && lm.getAllProviders().contains(LocationManager.GPS_PROVIDER))
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 500, 0, this);
    }

    @Override public void onLocationChanged(Location l) {
        panel.speed = l.hasSpeed() ? l.getSpeed() * 3.6f : 0;
        showPosition(l);
        panel.invalidate();
    }
    @Override public void onStatusChanged(String p, int s, Bundle e) {}
    @Override public void onProviderEnabled(String p) {}
    @Override public void onProviderDisabled(String p) {}
}
