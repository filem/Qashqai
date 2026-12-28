package de.qashqai.panel;

import android.app.Activity;
import android.content.ComponentName;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.IBinder;
import android.os.RemoteException;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Toast;
import rikka.shizuku.Shizuku;

/* The left half: a Back / Close bar and the virtual display where apps run. */
public class LeftScreen extends LinearLayout {
    private final Activity activity;
    private final SurfaceView surface;
    private final Shizuku.UserServiceArgs args;
    private IDisplayService service;
    private boolean created;
    private String waiting;
    boolean open;

    private final ServiceConnection connection = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder binder) {
            service = IDisplayService.Stub.asInterface(binder);
            attach();
        }
        @Override public void onServiceDisconnected(ComponentName name) {
            service = null;
            created = false;
        }
    };
    private final Shizuku.OnBinderReceivedListener received = this::connect;
    private final Shizuku.OnRequestPermissionResultListener permission = (code, result) -> connect();

    LeftScreen(Activity a, Runnable onClose) {
        super(a);
        activity = a;
        setOrientation(VERTICAL);
        setBackgroundColor(Color.BLACK);
        LinearLayout bar = new LinearLayout(a);
        Button back = new Button(a);
        back.setText("‹ Geri");
        back.setOnClickListener(v -> {
            try {
                if (service != null) service.back();
            } catch (RemoteException e) {
                report(e.toString());
            }
        });
        Button close = new Button(a);
        close.setText("✕ Kapat");
        close.setOnClickListener(v -> {
            release();
            onClose.run();
        });
        bar.addView(back, new LayoutParams(0, -2, 1));
        bar.addView(close, new LayoutParams(0, -2, 1));
        addView(bar, new LayoutParams(-1, -2));
        surface = new SurfaceView(a);
        addView(surface, new LayoutParams(-1, 0, 1));
        surface.getHolder().addCallback(new SurfaceHolder.Callback() {
            @Override public void surfaceCreated(SurfaceHolder h) {}
            @Override public void surfaceChanged(SurfaceHolder h, int format, int w, int height) { attach(); }
            @Override public void surfaceDestroyed(SurfaceHolder h) {
                try {
                    if (service != null) service.setSurface(null);
                } catch (RemoteException e) {
                    report(e.toString());
                }
            }
        });
        surface.setOnTouchListener((v, event) -> {
            try {
                if (service != null) service.touch(event);
            } catch (RemoteException e) {
                report(e.toString());
            }
            return true;
        });
        args = new Shizuku.UserServiceArgs(new ComponentName(a.getPackageName(), DisplayService.class.getName()))
                .daemon(false).processNameSuffix("display").version(9);
        Shizuku.addRequestPermissionResultListener(permission);
        Shizuku.addBinderReceivedListenerSticky(received);
    }

    /* True when Shizuku is running; asks for permission the first time. */
    boolean available() {
        return Shizuku.pingBinder() && !Shizuku.isPreV11();
    }

    boolean permitted() {
        return available() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
    }

    private void connect() {
        if (!available()) return;
        if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
            if (service == null) Shizuku.bindUserService(args, connection);
        } else if (waiting != null) {
            if (Shizuku.shouldShowRequestPermissionRationale())
                report("Shizuku uygulamasında Qashqai Panel'e izin ver");
            else Shizuku.requestPermission(2);
        }
    }

    void show(String component) {
        waiting = component;
        open = true;
        setVisibility(View.VISIBLE);
        if (service == null) connect();
        else attach();
    }

    /* Creates or reconnects the display once both the service and the surface exist. */
    private void attach() {
        SurfaceHolder holder = surface.getHolder();
        int w = surface.getWidth(), h = surface.getHeight();
        if (service == null || !holder.getSurface().isValid() || w == 0 || h == 0) return;
        /* About 400dp wide, so apps use their phone layout. */
        int dpi = Math.max(120, Math.min(320, w * 160 / 400));
        try {
            if (!created) {
                service.create(holder.getSurface(), w, h, dpi);
                created = true;
            } else {
                service.resize(w, h, dpi);
                service.setSurface(holder.getSurface());
            }
            if (waiting != null) {
                String error = service.launch(waiting);
                waiting = null;
                if (error != null) report(error);
            }
        } catch (RemoteException | RuntimeException e) {
            report(e.toString());
        }
    }

    private void report(String message) {
        Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
    }

    void release() {
        open = false;
        created = false;
        waiting = null;
        setVisibility(View.GONE);
        try {
            if (service != null) service.release();
        } catch (RemoteException e) {
            report(e.toString());
        }
    }

    void destroy() {
        release();
        Shizuku.removeBinderReceivedListener(received);
        Shizuku.removeRequestPermissionResultListener(permission);
        if (service != null) Shizuku.unbindUserService(args, connection, true);
        service = null;
    }
}
