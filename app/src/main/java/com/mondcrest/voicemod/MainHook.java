package com.mondcrest.voicemod;

import android.app.AndroidAppHelper; // provided by the Xposed API jar
import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XC_MethodReplacement;
import de.robv.android.xposed.XSharedPreferences;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage.LoadPackageParam;

/**
 * Runs inside TikTok / WhatsApp (via LSPosed) and applies VoiceEngine to every
 * Java AudioRecord.read() result before the app sees the audio.
 * Shows a toast in the target app the first time it changes audio, so you can
 * tell the hook is working.
 */
public class MainHook implements IXposedHookLoadPackage {

    static final String SELF = "com.mondcrest.voicemod";

    private static final Set<String> TARGETS = new HashSet<>(Arrays.asList(
            "com.ss.android.ugc.trill",   // TikTok (most regions)
            "com.zhiliaoapp.musically",   // TikTok (other regions)
            "com.whatsapp",
            "com.whatsapp.w4b"            // WhatsApp Business
    ));

    private static final Map<AudioRecord, VoiceEngine> ENGINES =
            Collections.synchronizedMap(new WeakHashMap<AudioRecord, VoiceEngine>());

    private static XSharedPreferences prefs;
    private static long lastPrefCheck;
    private static volatile float semitones, robot, gain = 1f;
    private static volatile boolean enabled = true;
    private static volatile boolean toastShown;

    @Override
    public void handleLoadPackage(LoadPackageParam lp) {
        if (SELF.equals(lp.packageName)) {
            // Lets the app's status card show "hook active".
            XposedHelpers.findAndHookMethod(SELF + ".MainActivity", lp.classLoader,
                    "isModuleActive", XC_MethodReplacement.returnConstant(true));
            return;
        }
        if (!TARGETS.contains(lp.packageName)) return;

        prefs = new XSharedPreferences(SELF, MainActivity.PREFS);
        XposedBridge.log("voicemod: hooking AudioRecord.read in " + lp.packageName
                + " (settings readable: " + prefs.getFile().canRead() + ")");

        XposedBridge.hookAllMethods(AudioRecord.class, "read", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam p) {
                try {
                    apply(p);
                } catch (Throwable t) {
                    XposedBridge.log("voicemod: " + t);
                }
            }
        });
    }

    private static void apply(XC_MethodHook.MethodHookParam p) {
        Object r = p.getResult();
        if (!(r instanceof Integer)) return;
        int n = (Integer) r;
        if (n <= 0) return;

        refreshPrefs();
        if (!enabled) return;

        AudioRecord rec = (AudioRecord) p.thisObject;
        VoiceEngine e = ENGINES.get(rec);
        if (e == null) {
            e = new VoiceEngine(rec.getSampleRate(), rec.getChannelCount());
            ENGINES.put(rec, e);
        }
        e.set(semitones, robot, gain);
        if (e.isBypass()) return;

        int fmt = rec.getAudioFormat();
        Object a0 = p.args[0];
        if (a0 instanceof short[]) {
            e.processShorts((short[]) a0, (Integer) p.args[1], n);
        } else if (a0 instanceof float[]) {
            e.processFloats((float[]) a0, (Integer) p.args[1], n);
        } else if (a0 instanceof byte[] && fmt == AudioFormat.ENCODING_PCM_16BIT) {
            e.processBytes16((byte[]) a0, (Integer) p.args[1], n);
        } else if (a0 instanceof ByteBuffer
                && (fmt == AudioFormat.ENCODING_PCM_16BIT || fmt == AudioFormat.ENCODING_PCM_FLOAT)) {
            e.processBuffer((ByteBuffer) a0, n, fmt == AudioFormat.ENCODING_PCM_FLOAT);
        } else {
            return;
        }
        toastOnce(String.format(Locale.US, "Voice Mod active (%+.1f st)", semitones));
    }

    private static void refreshPrefs() {
        long now = System.currentTimeMillis();
        if (now - lastPrefCheck < 1000) return;
        lastPrefCheck = now;
        if (!prefs.getFile().canRead()) {
            toastOnce("Voice Mod: can't read settings. Open the Voice Mod app once, then restart this app.");
            return;
        }
        if (prefs.hasFileChanged()) prefs.reload();
        semitones = prefs.getFloat("semitones", 0f);
        robot = prefs.getFloat("robot", 0f);
        gain = prefs.getFloat("gain", 1f);
        enabled = prefs.getBoolean("enabled", true);
    }

    private static void toastOnce(final String msg) {
        if (toastShown) return;
        toastShown = true;
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override public void run() {
                Context c = AndroidAppHelper.currentApplication();
                if (c != null) Toast.makeText(c, msg, Toast.LENGTH_LONG).show();
            }
        });
    }
}
