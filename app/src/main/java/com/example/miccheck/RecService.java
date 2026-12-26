package com.example.miccheck;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.media.AudioManager;
import android.os.IBinder;
import android.util.Log;

/** Records like a screen recorder, a camera or a call would. */
public class RecService extends Service {
    private final Mic mic = new Mic();
    private BroadcastReceiver ask;

    @Override public void onCreate() {
        getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("a", "a", NotificationManager.IMPORTANCE_LOW));
        startForeground(1, new Notification.Builder(this, "a").setSmallIcon(android.R.drawable.ic_btn_speak_now).build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
        ask = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) {
                AudioManager am = getSystemService(AudioManager.class);
                if (i.hasExtra("stop")) { mic.stop(); am.setMode(AudioManager.MODE_NORMAL); }
                else Log.i("MicCheck", "REC " + mic.state() + " mode " + am.getMode());
            }
        };
        Mic.listen(this, ask, "mic.REC");
    }

    @Override public int onStartCommand(Intent i, int f, int id) {
        if (i != null) {
            if (i.hasExtra("call")) getSystemService(AudioManager.class).setMode(AudioManager.MODE_IN_COMMUNICATION);
            mic.start("REC", i.getIntExtra("src", 1));
        }
        return START_NOT_STICKY;
    }
    @Override public IBinder onBind(Intent i) { return null; }
}
