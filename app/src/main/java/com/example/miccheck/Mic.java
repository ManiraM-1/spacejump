package com.example.miccheck;

import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.AudioRecordingConfiguration;
import android.util.Log;

/** One recording, which says whether Android gives it sound or silence. */
class Mic {
    private AudioRecord rec;
    private volatile boolean on;
    private int source;

    @SuppressWarnings("MissingPermission")
    void start(String who, int src) {
        stop();
        source = src;
        try {
            rec = new AudioRecord(src, 16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, 6400);
            rec.startRecording();
        } catch (Exception e) {
            Log.i("MicCheck", who + " FAILED " + e);
            return;
        }
        on = true;
        AudioRecord r = rec;
        new Thread(() -> {
            short[] b = new short[1600];
            while (on) if (r.read(b, 0, b.length) < 0) break;
        }).start();
    }

    String state() {
        if (rec == null || !on) return "not recording";
        AudioRecordingConfiguration c = rec.getActiveRecordingConfiguration();
        return "source " + source + (c == null ? " no config" : c.isClientSilenced() ? " SILENCED" : " gets sound") + " private " + rec.isPrivacySensitive();
    }

    void stop() {
        on = false;
        if (rec != null) { try { rec.stop(); } catch (Exception ignored) { } rec.release(); rec = null; }
    }

    static void listen(android.content.Context c, android.content.BroadcastReceiver r, String action) {
        android.content.IntentFilter f = new android.content.IntentFilter(action);
        if (android.os.Build.VERSION.SDK_INT >= 33) c.registerReceiver(r, f, android.content.Context.RECEIVER_EXPORTED); else c.registerReceiver(r, f);
    }

    static String others(AudioManager am) {
        StringBuilder s = new StringBuilder();
        for (AudioRecordingConfiguration c : am.getActiveRecordingConfigurations())
            s.append('[').append(c.getClientAudioSource()).append(c.isClientSilenced() ? " silenced" : " sound").append(']');
        return s.toString();
    }
}
