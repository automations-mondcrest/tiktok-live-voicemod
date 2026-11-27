package com.mondcrest.voicemod;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Streaming voice effect: pitch shift (semitones), robot (ring modulation), volume.
 *
 * Pitch uses a two-tap delay-line shifter: two read heads sweep through a short
 * delay buffer at a speed set by the pitch ratio and crossfade with sin^2 windows
 * (which always sum to 1). State carries across calls, so there are no clicks
 * between buffers, and latency is about one window (~45 ms).
 *
 * Pure Java with no Android classes, so it is unit-tested on the JVM.
 */
final class VoiceEngine {

    private static final double WINDOW_SEC = 0.045;
    private static final double RING_HZ = 55.0;

    private final int channels;
    private final Channel[] ch;
    private final double ringStep;
    private double ringPhase;

    private float semitones = 0f, robot = 0f, gain = 1f;
    private float ratio = 1f;

    VoiceEngine(int sampleRate, int channels) {
        int rate = sampleRate > 0 ? sampleRate : 44100;
        this.channels = Math.max(1, channels);
        int win = (int) (rate * WINDOW_SEC);
        ch = new Channel[this.channels];
        for (int i = 0; i < this.channels; i++) ch[i] = new Channel(win);
        ringStep = 2 * Math.PI * RING_HZ / rate;
    }

    /** semitones -12..+12, robot 0..1, gain 0..2 (1 = unchanged). */
    void set(float semitones, float robot, float gain) {
        if (semitones != this.semitones) {
            this.semitones = semitones;
            ratio = (float) Math.pow(2.0, semitones / 12.0);
        }
        this.robot = Math.max(0f, Math.min(1f, robot));
        this.gain = Math.max(0f, Math.min(2f, gain));
    }

    boolean isBypass() {
        return Math.abs(ratio - 1f) < 1e-3f && robot < 1e-3f && Math.abs(gain - 1f) < 1e-3f;
    }

    /** One frame position: advance the robot carrier once, then process each channel. */
    private float carrier() {
        double c = Math.sin(ringPhase);
        ringPhase += ringStep;
        if (ringPhase > 2 * Math.PI) ringPhase -= 2 * Math.PI;
        return (float) c;
    }

    private float fx(int c, float x, float carrier) {
        float y = ch[c].shift(x, ratio);
        if (robot > 0f) y = y * (1f - robot) + y * carrier * robot;
        y *= gain;
        return y > 1f ? 1f : (y < -1f ? -1f : y);
    }

    void processShorts(short[] a, int off, int len) {
        int frames = len / channels;
        for (int f = 0; f < frames; f++) {
            float car = carrier();
            for (int c = 0; c < channels; c++) {
                int i = off + f * channels + c;
                a[i] = (short) (fx(c, a[i] / 32768f, car) * 32767f);
            }
        }
    }

    void processFloats(float[] a, int off, int len) {
        int frames = len / channels;
        for (int f = 0; f < frames; f++) {
            float car = carrier();
            for (int c = 0; c < channels; c++) {
                int i = off + f * channels + c;
                a[i] = fx(c, a[i], car);
            }
        }
    }

    /** 16-bit little-endian PCM packed in a byte array. */
    void processBytes16(byte[] a, int off, int lenBytes) {
        int frames = lenBytes / 2 / channels;
        for (int f = 0; f < frames; f++) {
            float car = carrier();
            for (int c = 0; c < channels; c++) {
                int i = off + (f * channels + c) * 2;
                short s = (short) ((a[i] & 0xFF) | (a[i + 1] << 8));
                short o = (short) (fx(c, s / 32768f, car) * 32767f);
                a[i] = (byte) (o & 0xFF);
                a[i + 1] = (byte) ((o >> 8) & 0xFF);
            }
        }
    }

    /** ByteBuffer from AudioRecord.read(ByteBuffer...): native byte order, data starts at index 0. */
    void processBuffer(ByteBuffer src, int lenBytes, boolean isFloat) {
        ByteBuffer b = src.duplicate().order(ByteOrder.nativeOrder());
        int width = isFloat ? 4 : 2;
        int frames = lenBytes / width / channels;
        for (int f = 0; f < frames; f++) {
            float car = carrier();
            for (int c = 0; c < channels; c++) {
                int i = (f * channels + c) * width;
                if (isFloat) {
                    b.putFloat(i, fx(c, b.getFloat(i), car));
                } else {
                    b.putShort(i, (short) (fx(c, b.getShort(i) / 32768f, car) * 32767f));
                }
            }
        }
    }

    private static final class Channel {
        private final float[] buf;
        private final int mask;
        private final int win;
        private int w;
        private float phase;

        Channel(int win) {
            this.win = Math.max(64, win);
            int size = 1;
            while (size < this.win * 2 + 8) size <<= 1;
            buf = new float[size];
            mask = size - 1;
        }

        float shift(float x, float ratio) {
            buf[w] = x;
            float out;
            if (Math.abs(ratio - 1f) < 1e-3f) {
                out = x;
            } else {
                float p2 = phase + 0.5f;
                if (p2 >= 1f) p2 -= 1f;
                double s = Math.sin(Math.PI * phase);
                float g1 = (float) (s * s);
                out = read(phase * win + 1f) * g1 + read(p2 * win + 1f) * (1f - g1);
                phase += (1f - ratio) / win;
                while (phase < 0f) phase += 1f;
                while (phase >= 1f) phase -= 1f;
            }
            w = (w + 1) & mask;
            return out;
        }

        private float read(float delay) {
            float pos = w - delay;
            int i = (int) Math.floor(pos);
            float frac = pos - i;
            float a = buf[i & mask];
            float b = buf[(i + 1) & mask];
            return a + (b - a) * frac;
        }
    }
}
