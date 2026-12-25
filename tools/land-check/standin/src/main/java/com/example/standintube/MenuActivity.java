package com.example.standintube;

import android.app.Activity;
import android.os.Bundle;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * A menu of dishes. A dish is one card for Android, and its Add button is only drawn in it: it takes
 * touches itself and tells Android no more than its spoken name. The rest of the card folds its text.
 */
public class MenuActivity extends Activity {
    private static final String TEXT = "A delectable treat of crisp puris";
    private LinearLayout page;
    private TextView cart;
    private int added;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(30, 200, 30, 0);
        TextView title = new TextView(this);
        title.setText("Chaat corner");
        title.setTextSize(24);
        page.addView(title);
        for (String dish : new String[] {"Pani puri", "Masala puri", "Dahi puri"}) page.addView(card(dish));
        cart = new TextView(this);
        cart.setTextSize(20);
        cart.setPadding(40, 40, 40, 40);
        page.addView(cart);
        setContentView(page);
    }

    private View card(String dish) {
        FrameLayout card = new FrameLayout(this);
        TextView name = text(dish + " \u20B965", 20, 20);
        TextView about = text(TEXT, 16, 150);
        View add = new View(this);
        add.setBackgroundColor(0xFF2E7D32);
        add.setContentDescription("add button");
        add.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_UP) {
                added++;
                Log.i("SlowPages", "added " + dish + ", " + added + " in all");
                cart.setText(added + " item added");
            }
            return true;
        });
        FrameLayout.LayoutParams at = new FrameLayout.LayoutParams(260, 100, Gravity.BOTTOM | Gravity.END);
        at.setMargins(0, 0, 20, 20);
        card.addView(name);
        card.addView(about);
        card.addView(add, at);
        int[] folds = {0};
        card.setOnClickListener(v -> {
            Log.i("SlowPages", "folded " + dish);
            if (folds[0]++ < 2) about.setText(folds[0] % 2 == 1 ? TEXT + ", filled at your table" : TEXT);
        });
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(-1, 400);
        size.topMargin = 30;
        card.setBackgroundColor(0xFFF1F1F1);
        card.setLayoutParams(size);
        return card;
    }

    private TextView text(String words, int size, int top) {
        TextView v = new TextView(this);
        v.setText(words);
        v.setTextSize(size);
        v.setPadding(20, top, 20, 0);
        return v;
    }
}
