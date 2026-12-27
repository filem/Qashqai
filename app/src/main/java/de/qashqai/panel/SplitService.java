package de.qashqai.panel;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.view.accessibility.AccessibilityEvent;

/* Only used to switch split screen on; it reads nothing from the screen. */
public class SplitService extends AccessibilityService {
    static SplitService instance;

    @Override protected void onServiceConnected() { instance = this; }

    @Override public boolean onUnbind(Intent intent) {
        instance = null;
        return super.onUnbind(intent);
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {}
    @Override public void onInterrupt() {}
}
