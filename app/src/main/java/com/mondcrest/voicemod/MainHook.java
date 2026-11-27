package com.mondcrest.voicemod;

import android.media.AudioRecord;
import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XSharedPreferences;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage.LoadPackageParam;

/**
 * Hooks AudioRecord.read() inside TikTok's process so the mic buffer is
 * pitch-shifted before TikTok encodes/sends it. Reads the pitch factor
 * from the module's own SharedPreferences (set via MainActivity's slider),
 * refreshed at most every PREF_RELOAD_MS to avoid hammering disk IO.
 */
public class MainHook implements IXposedHookLoadPackage {

    private static final String[] TARGET_PACKAGES = {
            "com.ss.android.ugc.trill",   // TikTok (most regions)
            "com.zhiliaoapp.musically",   // TikTok (some regions / legacy id)
            "com.whatsapp",               // WhatsApp
            "com.whatsapp.w4b"            // WhatsApp Business
    };

    private static final long PREF_RELOAD_MS = 1500;
    private final PitchShifter shifter = new PitchShifter();
    private long lastPrefLoad = 0;

    @Override
    public void handleLoadPackage(LoadPackageParam lpparam) {
        boolean isTarget = false;
        for (String pkg : TARGET_PACKAGES) {
            if (pkg.equals(lpparam.packageName)) { isTarget = true; break; }
        }
        if (!isTarget) return;

        XposedBridge.log("voicemod: attaching to " + lpparam.packageName);

        XC_MethodHook afterRead = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                Object result = param.getResult();
                if (!(result instanceof Integer)) return;
                int readCount = (Integer) result;
                if (readCount <= 0) return;

                reloadPrefIfStale();

                Object buf = param.args[0];
                if (buf instanceof short[]) {
                    shifter.process((short[]) buf, readCount);
                } else if (buf instanceof byte[]) {
                    // 16-bit PCM packed as bytes: view as shorts, shift, write back.
                    byte[] bytes = (byte[]) buf;
                    int sampleCount = readCount / 2;
                    short[] samples = new short[sampleCount];
                    for (int i = 0; i < sampleCount; i++) {
                        samples[i] = (short) ((bytes[2 * i] & 0xFF) | (bytes[2 * i + 1] << 8));
                    }
                    shifter.process(samples, sampleCount);
                    for (int i = 0; i < sampleCount; i++) {
                        bytes[2 * i] = (byte) (samples[i] & 0xFF);
                        bytes[2 * i + 1] = (byte) ((samples[i] >> 8) & 0xFF);
                    }
                }
            }
        };

        XposedHelpers.findAndHookMethod(AudioRecord.class, "read",
                short[].class, int.class, int.class, afterRead);
        XposedHelpers.findAndHookMethod(AudioRecord.class, "read",
                byte[].class, int.class, int.class, afterRead);
    }

    private void reloadPrefIfStale() {
        long now = System.currentTimeMillis();
        if (now - lastPrefLoad < PREF_RELOAD_MS) return;
        lastPrefLoad = now;
        try {
            XSharedPreferences prefs = new XSharedPreferences("com.mondcrest.voicemod", "voicemod_prefs");
            prefs.reload();
            float factor = prefs.getFloat("pitch_factor", 1.0f);
            shifter.setFactor(factor);
        } catch (Throwable t) {
            XposedBridge.log("voicemod: pref read failed: " + t);
        }
    }
}
