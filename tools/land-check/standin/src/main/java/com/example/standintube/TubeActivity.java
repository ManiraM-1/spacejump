package com.example.standintube;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

/** Pages with the bars of a video app. What a page is about comes later, with or without a spinner until then. */
public class TubeActivity extends Activity {
    private static final String[] BARS = {"Home", "Shorts", "Subscriptions", "You"};
    private final Handler handler = new Handler(Looper.getMainLooper());
    private double slow = 1;
    private boolean spin = true;
    private String query = "";
    private LinearLayout top, middle, bottom;
    private ProgressBar spinner;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        settings(getIntent());
        home();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (!intent.hasExtra("slow")) return;
        settings(intent);
        home();
    }

    private void settings(Intent intent) {
        slow = intent.getIntExtra("slow", 100) / 100.0;
        spin = intent.getBooleanExtra("spin", true);
    }

    private void page(String name, String[] bar) {
        Log.i("SlowPages", "page " + name);
        handler.removeCallbacksAndMessages(null);
        top = row(LinearLayout.HORIZONTAL);
        middle = row(LinearLayout.VERTICAL);
        bottom = row(LinearLayout.HORIZONTAL);
        spinner = new ProgressBar(this);
        spinner.setVisibility(ProgressBar.GONE);
        FrameLayout root = new FrameLayout(this);
        root.setPadding(0, 160, 0, 120);
        root.addView(top, place(-1, -2, Gravity.TOP));
        FrameLayout.LayoutParams m = place(-1, -2, Gravity.TOP);
        m.topMargin = 260;
        root.addView(middle, m);
        root.addView(bottom, place(-1, -2, Gravity.BOTTOM));
        root.addView(spinner, place(150, 150, Gravity.CENTER));
        for (String b : bar) add(top, b);
        for (String b : BARS) add(bottom, b);
        setContentView(root);
    }

    private LinearLayout row(int way) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(way);
        return l;
    }

    private FrameLayout.LayoutParams place(int w, int h, int gravity) {
        return new FrameLayout.LayoutParams(w, h, gravity);
    }

    private void add(LinearLayout to, String name) {
        TextView v = new TextView(this);
        v.setText(name);
        v.setTextSize(16);
        v.setPadding(24, 36, 24, 36);
        v.setOnClickListener(x -> tapped(name));
        to.addView(v);
    }

    /** Fills the page after a while, as a page from the internet does. */
    private void fill(int ms, String... names) {
        int wait = (int) (ms * slow);
        if (spin && wait > 0) spinner.setVisibility(ProgressBar.VISIBLE);
        Runnable r = () -> {
            spinner.setVisibility(ProgressBar.GONE);
            for (String n : names) add(middle, n);
            Log.i("SlowPages", "filled");
        };
        if (wait == 0) r.run(); else handler.postDelayed(r, wait);
    }

    private void tapped(String name) {
        Log.i("SlowPages", "tapped " + name);
        if (name.equals("Search") || name.equals(query)) typing();
        else if (name.startsWith("Go to channel")) channel();
        else if (name.equals("Videos")) videos();
        else if (name.contains(" ago")) player(name);
        else if (name.equals("Navigate up")) home();
    }

    private void home() {
        page("home", new String[] {"Slowtube", "Search"});
        fill(0, "Evening news - 1 hour ago", "Cricket highlights - 3 hours ago");
    }

    private void typing() {
        page("typing", new String[] {"Navigate up"});
        EditText box = new EditText(this);
        box.setHint("Search Slowtube");
        box.setText(query);
        box.setSingleLine();
        box.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        box.setOnEditorActionListener((v, action, event) -> {
            query = v.getText().toString();
            ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(v.getWindowToken(), 0);
            results();
            return true;
        });
        middle.addView(box, new LinearLayout.LayoutParams(-1, -2));
        box.requestFocus();
        handler.postDelayed(() -> ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(box, 0), 100);
    }

    private void results() {
        page("results", new String[] {"Navigate up", query, "Clear"});
        fill(1100, "Sponsored - A big sale", "Go to channel Nandini Kitchen, 1.2 million", "Nandini Kitchen old video - 3 years ago", "Another kitchen - 1 year ago");
    }

    private void channel() {
        page("channel", new String[] {"Navigate up", "Search"});
        fill(2600, "Nandini Kitchen, Verified", "Videos", "Playlists", "About this channel", "Welcome to my kitchen - 4 years ago");
    }

    private void videos() {
        page("videos", new String[] {"Navigate up", "Search", "Videos"});
        fill(700, "Lemon rice - 2 hours ago", "Curd rice - 2 days ago", "Upma - 1 week ago");
    }

    private void player(String what) {
        page("player", new String[] {"Playing " + what, "Pause"});
        fill(900, "Like", "Share", "Comments", "Up next");
    }
}
