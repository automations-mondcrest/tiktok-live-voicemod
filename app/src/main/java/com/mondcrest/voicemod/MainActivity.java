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

        // Test: works without root. Records 3 s, plays it back with the current pitch.
        android.widget.Button test = new android.widget.Button(this);
        test.setText("Test voice (record 3s, then play back)");
        test.setOnClickListener(v -> {
            if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
                    != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, 1);
                return;
            }
            test.setEnabled(false);
            test.setText("Recording... speak now");
            float factor = prefs.getFloat("pitch_factor", 1.0f);
            new Thread(() -> {
                runTest(factor);
                runOnUiThread(() -> {
                    test.setEnabled(true);
                    test.setText("Test voice (record 3s, then play back)");
                });
            }).start();
        });
        root.addView(test);

        TextView note = new TextView(this);
        note.setText("Changes apply within ~1.5s. Force-stop TikTok once after enabling this module in LSPosed for the hook to attach.");
        root.addView(note);

        setContentView(root);
    }

    /** Record 3 s mono 16-bit, pitch-shift with the same code the hook uses, play back. */
    private void runTest(float factor) {
        final int rate = 44100;
        int minBuf = android.media.AudioRecord.getMinBufferSize(rate,
                android.media.AudioFormat.CHANNEL_IN_MONO, android.media.AudioFormat.ENCODING_PCM_16BIT);
        short[] audio = new short[rate * 3];
        android.media.AudioRecord rec = new android.media.AudioRecord(
                android.media.MediaRecorder.AudioSource.MIC, rate,
                android.media.AudioFormat.CHANNEL_IN_MONO, android.media.AudioFormat.ENCODING_PCM_16BIT,
                Math.max(minBuf, 4096));
        rec.startRecording();
        int got = 0;
        while (got < audio.length) {
            int n = rec.read(audio, got, Math.min(2048, audio.length - got));
            if (n <= 0) break;
            got += n;
        }
        rec.stop();
        rec.release();

        PitchShifter ps = new PitchShifter();
        ps.setFactor(factor);
        // Process in read-sized blocks, like the hook sees them.
        for (int off = 0; off < got; off += 2048) {
            int len = Math.min(2048, got - off);
            short[] block = new short[len];
            System.arraycopy(audio, off, block, 0, len);
            ps.process(block, len);
            System.arraycopy(block, 0, audio, off, len);
        }

        android.media.AudioTrack track = new android.media.AudioTrack(
                android.media.AudioManager.STREAM_MUSIC, rate,
                android.media.AudioFormat.CHANNEL_OUT_MONO, android.media.AudioFormat.ENCODING_PCM_16BIT,
                got * 2, android.media.AudioTrack.MODE_STATIC);
        track.write(audio, 0, got);
        track.play();
        try { Thread.sleep(got * 1000L / rate + 200); } catch (InterruptedException ignored) {}
        track.release();
    }
}
