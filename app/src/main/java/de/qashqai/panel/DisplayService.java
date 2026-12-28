package de.qashqai.panel;

import android.content.AttributionSource;
import android.content.Context;
import android.content.ContextWrapper;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.os.Build;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.InputEvent;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.Surface;
import java.io.BufferedReader;
import java.io.InputStreamReader;

/* Runs in Shizuku's shell process (uid 2000): owns the left-half virtual display. */
public class DisplayService extends IDisplayService.Stub {
    private final Context context;
    private VirtualDisplay display;

    public DisplayService(Context c) {
        context = new ContextWrapper(c) {
            @Override public String getPackageName() { return "com.android.shell"; }
            @Override public String getOpPackageName() { return "com.android.shell"; }
            @Override public AttributionSource getAttributionSource() {
                return new AttributionSource.Builder(2000).setPackageName("com.android.shell").build();
            }
        };
    }

    @Override public synchronized int create(Surface surface, int width, int height, int dpi) {
        release();
        /* public, own content only, touch, destroy content on removal */
        int basic = 1 | 8 | 1 << 6 | 1 << 8;
        int flags = basic;
        if (Build.VERSION.SDK_INT >= 33) flags |= 1 << 10 | 1 << 11 | 1 << 12;
        if (Build.VERSION.SDK_INT >= 34) flags |= 1 << 14;
        try {
            DisplayManager dm = DisplayManager.class.getDeclaredConstructor(Context.class).newInstance(context);
            try {
                display = dm.createVirtualDisplay("qashqai", width, height, dpi, surface, flags);
            } catch (SecurityException e) {
                display = dm.createVirtualDisplay("qashqai", width, height, dpi, surface, basic);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e.toString());
        }
        return display.getDisplay().getDisplayId();
    }

    @Override public synchronized void setSurface(Surface surface) {
        if (display != null) display.setSurface(surface);
    }

    @Override public synchronized void resize(int width, int height, int dpi) {
        if (display != null) display.resize(width, height, dpi);
    }

    @Override public String launch(String component) {
        if (display == null) return "Sanal ekran yok";
        try {
            Process process = new ProcessBuilder("am", "start",
                    "--display", String.valueOf(display.getDisplay().getDisplayId()),
                    "--windowingMode", "1",
                    "-a", "android.intent.action.MAIN", "-c", "android.intent.category.LAUNCHER",
                    "-n", component).redirectErrorStream(true).start();
            StringBuilder out = new StringBuilder();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                for (String line = r.readLine(); line != null; line = r.readLine()) out.append(line).append('\n');
            }
            process.waitFor();
            return out.indexOf("Error") >= 0 || out.indexOf("Exception") >= 0 ? out.toString() : null;
        } catch (Exception e) {
            return e.toString();
        }
    }

    @Override public void touch(MotionEvent event) { inject(event); }

    @Override public void back() {
        long now = SystemClock.uptimeMillis();
        for (int action : new int[]{KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP}) {
            KeyEvent key = new KeyEvent(now, now, action, KeyEvent.KEYCODE_BACK, 0);
            key.setSource(InputDevice.SOURCE_KEYBOARD);
            inject(key);
        }
    }

    /* Hidden input APIs; the shell user is allowed to use them. */
    private void inject(InputEvent event) {
        if (display == null) return;
        try {
            InputEvent.class.getMethod("setDisplayId", int.class)
                    .invoke(event, display.getDisplay().getDisplayId());
        } catch (ReflectiveOperationException first) {
            try {
                event.getClass().getMethod("setDisplayId", int.class)
                        .invoke(event, display.getDisplay().getDisplayId());
            } catch (ReflectiveOperationException e) {
                return;
            }
        }
        try {
            Class<?> type;
            try {
                type = Class.forName("android.hardware.input.InputManagerGlobal");
            } catch (ClassNotFoundException e) {
                type = Class.forName("android.hardware.input.InputManager");
            }
            Object manager = type.getMethod("getInstance").invoke(null);
            type.getMethod("injectInputEvent", InputEvent.class, int.class).invoke(manager, event, 0);
        } catch (ReflectiveOperationException e) {
            android.util.Log.w("qashqai", e);
        }
    }

    @Override public synchronized void release() {
        if (display != null) display.release();
        display = null;
    }

    @Override public void destroy() {
        release();
        System.exit(0);
    }
}
