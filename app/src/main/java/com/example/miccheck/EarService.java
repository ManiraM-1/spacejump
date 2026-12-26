package com.example.miccheck;

import android.accessibilityservice.AccessibilityService;
import android.content.*;
import android.media.AudioManager;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;

/** Listens in the background as SpaceJump does: an accessibility service with nothing on the screen. */
public class EarService extends AccessibilityService {
    private final Mic mic = new Mic();

    @Override protected void onServiceConnected() {
        Mic.listen(this, new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) {
                if (i.hasExtra("stop")) mic.stop();
                else if (i.hasExtra("src")) mic.start("EAR", i.getIntExtra("src", 6));
                else Log.i("MicCheck", "EAR " + mic.state() + " sees " + Mic.others(getSystemService(AudioManager.class)));
            }
        }, "mic.EAR");
        Log.i("MicCheck", "EAR ready");
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent e) { }
    @Override public void onInterrupt() { }
}
