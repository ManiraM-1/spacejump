package com.example.standinpay;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.Activity;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import android.view.accessibility.AccessibilityManager;
import android.widget.TextView;

/** Logs how long an accessibility service stays switched on after this screen opens. */
public class PayActivity extends Activity {
    private static final String TAG = "PayCheck";
    private static final long WATCH_MS = 20_000;
    private int round;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        TextView text = new TextView(this);
        text.setText("Hello");
        setContentView(text);
        int busy = getIntent().getIntExtra("busy", 0);
        // A slow start: the window is there, but the app's main thread answers nobody yet.
        if (busy > 0) text.post(() -> text.post(() -> SystemClock.sleep(busy)));
    }

    @Override protected void onStart() {
        super.onStart();
        int mine = ++round;
        long opened = SystemClock.elapsedRealtime();
        Log.i(TAG, "opened; switch " + (stored() ? "on" : "off") + ", service " + (running() ? "running" : "not running"));
        new Thread(() -> {
            boolean storedOff = false, runningOff = false;
            while (mine == round && SystemClock.elapsedRealtime() - opened < WATCH_MS) {
                long now = SystemClock.elapsedRealtime() - opened;
                if (!storedOff && !stored()) { storedOff = true; Log.i(TAG, "switch off after " + now + " ms"); }
                if (!runningOff && !running()) { runningOff = true; Log.i(TAG, "service gone after " + now + " ms"); }
                if (storedOff && runningOff) return;
                SystemClock.sleep(10);
            }
            if (mine == round) Log.i(TAG, "STILL ON");
        }).start();
    }

    @Override protected void onStop() {
        super.onStop();
        round++;
    }

    private boolean stored() {
        String on = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return on != null && on.contains("com.spacejump.app");
    }

    private boolean running() {
        for (AccessibilityServiceInfo info : getSystemService(AccessibilityManager.class)
                .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)) {
            if (info.getId() != null && info.getId().startsWith("com.spacejump.app")) return true;
        }
        return false;
    }
}
