package de.qashqai.panel;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.media.AudioManager;
import android.view.Gravity;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Button;
import android.widget.LinearLayout;

/* Switches split screen on, and keeps a small menu bar over apps opened on the left half.
   It reads nothing from the screen. */
public class SplitService extends AccessibilityService {
    static SplitService instance;
    private LinearLayout bar;

    @Override protected void onServiceConnected() { instance = this; }

    @Override public boolean onUnbind(Intent intent) {
        hideBar();
        instance = null;
        return super.onUnbind(intent);
    }

    void showBar() {
        if (bar != null) return;
        bar = new LinearLayout(this);
        bar.setBackgroundColor(0xF2111A2A);
        add("Panel", () -> panel(false));
        add("Uygulama", () -> panel(true));
        add("Ses −", () -> volume(AudioManager.ADJUST_LOWER));
        add("Ses +", () -> volume(AudioManager.ADJUST_RAISE));
        add("✕", this::hideBar);
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                getResources().getDisplayMetrics().widthPixels > getResources().getDisplayMetrics().heightPixels
                        ? getResources().getDisplayMetrics().widthPixels / 2 : WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.BOTTOM | Gravity.LEFT;
        ((WindowManager) getSystemService(WINDOW_SERVICE)).addView(bar, lp);
    }

    void hideBar() {
        if (bar == null) return;
        ((WindowManager) getSystemService(WINDOW_SERVICE)).removeView(bar);
        bar = null;
    }

    private void add(String label, Runnable action) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setBackgroundColor(Color.TRANSPARENT);
        b.setPadding(0, 0, 0, 0);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setOnClickListener(v -> action.run());
        bar.addView(b, new LinearLayout.LayoutParams(0, -2, label.length() > 1 ? 1f : 0.5f));
    }

    private void panel(boolean apps) {
        hideBar();
        startActivity(new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("apps", apps));
    }

    private void volume(int direction) {
        ((AudioManager) getSystemService(AUDIO_SERVICE)).adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, 0);
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {}
    @Override public void onInterrupt() {}
}
