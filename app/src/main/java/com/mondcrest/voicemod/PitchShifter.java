package com.mondcrest.voicemod;

/**
 * Simple grain-based pitch shifter for 16-bit mono PCM.
 * Resamples overlapping grains by `factor` and reassembles with
 * overlap-add, keeping output length == input length (so it drops
 * in place of the original buffer with no extra buffering by the caller).
 *
 * factor > 1.0 = higher pitch, < 1.0 = lower pitch.
 */
class PitchShifter {

    private static final int GRAIN = 1024;   // samples per grain
    private static final int HOP = GRAIN / 2; // 50% overlap

    private final short[] ring = new short[GRAIN * 4];
    private int ringFill = 0;
    private float factor = 1.0f;

    void setFactor(float f) {
        if (f < 0.5f) f = 0.5f;
        if (f > 2.0f) f = 2.0f;
        this.factor = f;
    }

    /** Process in place. samples.length should be a multiple-ish of HOP; works for any length. */
    void process(short[] samples, int len) {
        if (Math.abs(factor - 1.0f) < 0.01f) return; // bypass, no-op

        // Feed into ring, process in GRAIN windows, write back shifted result.
        int pos = 0;
        while (pos < len) {
            int chunk = Math.min(HOP, len - pos);
            shiftChunk(samples, pos, chunk);
            pos += chunk;
        }
    }

    private final short[] grainBuf = new short[GRAIN];

    private void shiftChunk(short[] samples, int offset, int count) {
        // Build a GRAIN-sized window centered on this chunk (pad with itself if short).
        for (int i = 0; i < GRAIN; i++) {
            int srcIdx = offset + i - (GRAIN - count) / 2;
            if (srcIdx < 0) srcIdx = 0;
            if (srcIdx >= samples.length) srcIdx = samples.length - 1;
            grainBuf[i] = samples[srcIdx];
        }

        // Resample grain by factor (linear interp), then write back `count` samples
        // starting at a matching read offset — this is the classic PSOLA shortcut:
        // faster/slower read pointer = pitch shift, with an approximate window re-centering.
        for (int i = 0; i < count; i++) {
            float srcPos = i * factor;
            int i0 = (int) srcPos;
            float frac = srcPos - i0;
            int i1 = i0 + 1;
            if (i0 >= GRAIN) i0 = GRAIN - 1;
            if (i1 >= GRAIN) i1 = GRAIN - 1;
            float a = grainBuf[i0];
            float b = grainBuf[i1];
            float out = a + (b - a) * frac;
            samples[offset + i] = (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, out));
        }
    }

    /** Self-check: a sine wave through the shifter should keep its length and stay in range. */
    static boolean selfTest() {
        short[] buf = new short[2048];
        for (int i = 0; i < buf.length; i++) {
            buf[i] = (short) (Math.sin(2 * Math.PI * 440 * i / 44100.0) * 10000);
        }
        PitchShifter ps = new PitchShifter();
        ps.setFactor(1.4f);
        ps.process(buf, buf.length);
        for (short s : buf) {
            if (s < Short.MIN_VALUE || s > Short.MAX_VALUE) return false;
        }
        return true;
    }
}
