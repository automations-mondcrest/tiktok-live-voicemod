package com.mondcrest.voicemod;

import android.app.Activity;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

/**
 * Settings UI: one slider, 0.5x - 2.0x pitch. Writes to
 * "voicemod_prefs" which MainHook reads via XSharedPreferences
 * inside TikTok's process. Requires:
 *  - this module enabled + scoped to TikTok in LSPosed
 *  - TikTok force-restarted after any change here
 */
public class MainActivity extends Activity {

    private static final String PREFS_NAME = "voicemod_prefs";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        // LSPosed's XSharedPreferences reads this file directly, no
        // MODE_WORLD_READABLE needed — it's granted via the module's
        // own file access rules, not standard Android permissions.
        float current = prefs.getFloat("pitch_factor", 1.0f);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(40, 80, 40, 40);

        TextView label = new TextView(this);
        label.setText("Pitch: " + current + "x  (0.5 = deep, 1.0 = off, 2.0 = high)");
        root.addView(label);

        SeekBar bar = new SeekBar(this);
        bar.setMax(150); // maps to 0.50 - 2.00 in 0.01 steps
        bar.setProgress((int) ((current - 0.5f) * 100));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int value, boolean fromUser) {
                float factor = 0.5f + value / 100f;
                label.setText("Pitch: " + factor + "x  (0.5 = deep, 1.0 = off, 2.0 = high)");
                prefs.edit().putFloat("pitch_factor", factor).apply();
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });
        root.addView(bar);

        TextView note = new TextView(this);
        note.setText("Changes apply within ~1.5s. Force-stop TikTok once after enabling this module in LSPosed for the hook to attach.");
        root.addView(note);

        setContentView(root);
    }
}
