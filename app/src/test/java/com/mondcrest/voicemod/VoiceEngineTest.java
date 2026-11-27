package com.mondcrest.voicemod;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class VoiceEngineTest {

    private static final int RATE = 44100;

    /** Run a 440 Hz sine through the engine in 512-sample blocks; return output frequency. */
    private static double outputHz(float semitones) {
        short[] a = new short[RATE * 2];
        for (int i = 0; i < a.length; i++) a[i] = (short) (Math.sin(2 * Math.PI * 440 * i / RATE) * 12000);
        VoiceEngine e = new VoiceEngine(RATE, 1);
        e.set(semitones, 0f, 1f);
        for (int off = 0; off < a.length; off += 512) e.processShorts(a, off, Math.min(512, a.length - off));
        // Count upward zero crossings over the last second (skip warm-up).
        int crossings = 0;
        for (int i = RATE + 1; i < a.length; i++) if (a[i - 1] < 0 && a[i] >= 0) crossings++;
        return crossings * (double) RATE / (a.length - RATE - 1);
    }

    @Test public void octaveUpDoublesPitch() { assertEquals(880, outputHz(12f), 880 * 0.1); }
    @Test public void octaveDownHalvesPitch() { assertEquals(220, outputHz(-12f), 220 * 0.1); }
    @Test public void fiveSemitonesUp() { assertEquals(440 * Math.pow(2, 5 / 12.0), outputHz(5f), 30); }
    @Test public void zeroIsBypass() {
        VoiceEngine e = new VoiceEngine(RATE, 1);
        e.set(0f, 0f, 1f);
        assertTrue(e.isBypass());
    }

    @Test public void stereoKeepsChannelsApart() {
        short[] a = new short[4096];
        for (int i = 0; i < a.length; i += 2) a[i] = 10000; // left loud, right silent
        VoiceEngine e = new VoiceEngine(RATE, 2);
        e.set(3f, 0f, 1f);
        e.processShorts(a, 0, a.length);
        for (int i = 1; i < a.length; i += 2) assertEquals(0, a[i]);
    }
}
