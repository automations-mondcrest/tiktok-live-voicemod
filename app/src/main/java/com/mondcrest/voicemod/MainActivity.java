package com.mondcrest.voicemod;

import android.Manifest;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.AudioTrack;
import android.media.MediaRecorder;
import android.os.Bundle;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.slider.Slider;

import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    static final String PREFS = "voicemod_prefs";
    private static final int RATE = 44100;

    /** Replaced with `return true` by MainHook when LSPosed has the module active. */
    public static boolean isModuleActive() {
        return false;
    }

    private SharedPreferences prefs;
    private boolean lsposedPrefs;

    private volatile float semitones, robot, gain = 1f;
    private volatile boolean previewing, testing;
    private boolean applyingPreset;

    private Slider sliderPitch, sliderRobot, sliderGain;
    private TextView pitchValue, robotValue, gainValue;
    private ChipGroup presets;
    private MaterialSwitch switchEnabled;
    private MaterialButton btnPreview, btnTest;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        prefs = openPrefs();
        semitones = prefs.getFloat("semitones", 0f);
        robot = prefs.getFloat("robot", 0f);
        gain = prefs.getFloat("gain", 1f);

        sliderPitch = findViewById(R.id.sliderPitch);
        sliderRobot = findViewById(R.id.sliderRobot);
        sliderGain = findViewById(R.id.sliderGain);
        pitchValue = findViewById(R.id.pitchValue);
        robotValue = findViewById(R.id.robotValue);
        gainValue = findViewById(R.id.gainValue);
        presets = findViewById(R.id.presets);
        switchEnabled = findViewById(R.id.switchEnabled);
        btnPreview = findViewById(R.id.btnPreview);
        btnTest = findViewById(R.id.btnTest);

        // Slider throws if a value is off its step grid, so snap stored values.
        sliderPitch.setValue(clamp(Math.round(semitones * 2) / 2f, -12f, 12f));
        sliderRobot.setValue(clamp(Math.round(robot * 100), 0f, 100f));
        sliderGain.setValue(clamp(Math.round(gain * 20) * 5f, 0f, 200f));
        switchEnabled.setChecked(prefs.getBoolean("enabled", true));

        sliderPitch.addOnChangeListener((s, v, fromUser) -> { semitones = v; changed(fromUser); });
        sliderRobot.addOnChangeListener((s, v, fromUser) -> { robot = v / 100f; changed(fromUser); });
        sliderGain.addOnChangeListener((s, v, fromUser) -> { gain = v / 100f; changed(fromUser); });
        switchEnabled.setOnCheckedChangeListener((b, on) -> save());

        presets.setOnCheckedStateChangeListener((group, ids) -> {
            if (ids.isEmpty()) return;
            float[] p = preset(ids.get(0));
            if (p == null) return;
            applyingPreset = true;
            sliderPitch.setValue(p[0]);
            sliderRobot.setValue(p[1]);
            sliderGain.setValue(p[2]);
            applyingPreset = false;
        });

        btnPreview.setOnClickListener(v -> {
            if (previewing) previewing = false;
            else if (haveMic()) startPreview();
            updateButtons();
        });
        btnTest.setOnClickListener(v -> {
            if (!testing && !previewing && haveMic()) startTest();
        });

        updateLabels();
        updateButtons();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateStatus();
    }

    @Override
    protected void onPause() {
        super.onPause();
        previewing = false;
        updateButtons();
    }

    /** {pitch semitones, robot 0-100, volume %} */
    private static float[] preset(int id) {
        if (id == R.id.chipNormal) return new float[]{0f, 0f, 100f};
        if (id == R.id.chipDeep) return new float[]{-5f, 0f, 115f};
        if (id == R.id.chipMonster) return new float[]{-9f, 25f, 130f};
        if (id == R.id.chipKid) return new float[]{4f, 0f, 100f};
        if (id == R.id.chipChipmunk) return new float[]{9f, 0f, 100f};
        if (id == R.id.chipRobot) return new float[]{0f, 85f, 110f};
        if (id == R.id.chipAlien) return new float[]{6f, 50f, 100f};
        return null;
    }

    private void changed(boolean fromUser) {
        if (fromUser && !applyingPreset) presets.clearCheck();
        updateLabels();
        save();
    }

    private void updateLabels() {
        pitchValue.setText(String.format(Locale.US, "%+.1f st", semitones));
        robotValue.setText(String.format(Locale.US, "%d%%", Math.round(robot * 100)));
        gainValue.setText(String.format(Locale.US, "%d%%", Math.round(gain * 100)));
    }

    private void updateButtons() {
        btnPreview.setText(previewing ? "Stop live preview" : "Start live preview");
        btnTest.setEnabled(!previewing && !testing);
        btnTest.setText(testing ? "Recording / playing..." : "Record 4 s and play back");
    }

    private void updateStatus() {
        TextView title = findViewById(R.id.statusTitle);
        TextView body = findViewById(R.id.statusBody);
        if (isModuleActive()) {
            title.setText("Hook active");
            body.setText("In LSPosed, tick TikTok and WhatsApp in this module's scope. Then force-stop them."
                    + " You'll see a \"Voice Mod active\" message in the app when your voice is being changed.");
        } else if (!lsposedPrefs) {
            title.setText("LSPosed not found");
            body.setText("The preview below works on any phone. To change your voice inside TikTok or"
                    + " WhatsApp, the phone needs root (Magisk) and LSPosed, with this module enabled.");
        } else {
            title.setText("Module not active yet");
            body.setText("Enable Voice Mod in LSPosed, tick Voice Mod, TikTok and WhatsApp in its scope, then reboot.");
        }
    }

    /** LSPosed lets modules use MODE_WORLD_READABLE so the hook can read these settings; a stock phone throws. */
    @SuppressWarnings("deprecation")
    private SharedPreferences openPrefs() {
        try {
            SharedPreferences p = getSharedPreferences(PREFS, MODE_WORLD_READABLE);
            lsposedPrefs = true;
            return p;
        } catch (SecurityException e) {
            lsposedPrefs = false;
            return getSharedPreferences(PREFS, MODE_PRIVATE);
        }
    }

    private void save() {
        prefs.edit()
                .putFloat("semitones", semitones)
                .putFloat("robot", robot)
                .putFloat("gain", gain)
                .putBoolean("enabled", switchEnabled.isChecked())
                .apply();
    }

    private boolean haveMic() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) return true;
        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
        return false;
    }

    private AudioRecord newRecorder() {
        int min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        return new AudioRecord(MediaRecorder.AudioSource.MIC, RATE,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(min * 2, 4096));
    }

    /** Mic to effect to headphones, in real time, so you can tune the sliders by ear. */
    private void startPreview() {
        previewing = true;
        new Thread(() -> {
            AudioRecord rec = newRecorder();
            int outMin = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
            AudioTrack track = new AudioTrack(AudioManager.STREAM_MUSIC, RATE,
                    AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT, outMin * 2, AudioTrack.MODE_STREAM);
            VoiceEngine eng = new VoiceEngine(RATE, 1);
            short[] buf = new short[512];
            try {
                rec.startRecording();
                track.play();
                while (previewing) {
                    int n = rec.read(buf, 0, buf.length);
                    if (n <= 0) break;
                    eng.set(semitones, robot, gain);
                    eng.processShorts(buf, 0, n);
                    track.write(buf, 0, n);
                }
            } finally {
                previewing = false;
                rec.release();
                track.release();
                runOnUiThread(this::updateButtons);
            }
        }).start();
    }

    private void startTest() {
        testing = true;
        updateButtons();
        new Thread(() -> {
            short[] audio = new short[RATE * 4];
            int got = 0;
            AudioRecord rec = newRecorder();
            try {
                rec.startRecording();
                while (got < audio.length) {
                    int n = rec.read(audio, got, Math.min(1024, audio.length - got));
                    if (n <= 0) break;
                    got += n;
                }
            } finally {
                rec.release();
            }

            VoiceEngine eng = new VoiceEngine(RATE, 1);
            eng.set(semitones, robot, gain);
            for (int off = 0; off < got; off += 1024) eng.processShorts(audio, off, Math.min(1024, got - off));

            if (got > 0) {
                AudioTrack track = new AudioTrack(AudioManager.STREAM_MUSIC, RATE,
                        AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT, got * 2, AudioTrack.MODE_STATIC);
                track.write(audio, 0, got);
                track.play();
                try { Thread.sleep(got * 1000L / RATE + 200); } catch (InterruptedException ignored) { }
                track.release();
            }
            testing = false;
            runOnUiThread(this::updateButtons);
        }).start();
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
