package com.example.miccheck;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

public class RecActivity extends Activity {
    @Override protected void onCreate(Bundle b) { super.onCreate(b); go(getIntent()); }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); go(i); }
    private void go(Intent i) { startForegroundService(new Intent(this, RecService.class).putExtras(i)); }
}
