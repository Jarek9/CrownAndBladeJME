package com.crownandblade.render;

import java.util.Random;

/**
 * Lightning over a downpour: when it strikes, how it lights the land, and
 * when the thunder of it arrives.
 *
 * A far bolt falls outside the picture, and only its light is seen; a near
 * one may be seen itself (see Bolt), shining just as long. The light
 * comes as one or two soft pulses, never brighter than a third over the day
 * and never closer together than some seconds: a storm, not a strobe.
 */
public final class Storm {

    /** Brightest a strike makes the land, over its own light. */
    private static final float BRIGHTEST = 0.34f;

    private final Random rng = new Random();
    private float wait = 5f;
    private float since = 99f, near, second;
    private float clapIn = -1f, clapPan;
    private float[] clap;

    /**
     * @param stormy    whether the rain is heavy enough for it
     * @param intensity of the rain; the heavier, the more often it strikes
     */
    public void update(float tpf, boolean stormy, float intensity) {
        since += tpf;
        if (clapIn >= 0f) {
            clapIn -= tpf;
            if (clapIn < 0f) {
                // Near ones are loud, far ones a mutter.
                clap = new float[]{0.35f + 0.65f * near * near, clapPan};
            }
        }
        if (!stormy) {
            return;
        }
        wait -= tpf;
        if (wait <= 0f) {
            wait = 9f + rng.nextFloat() * 22f / Math.max(0.5f, intensity);
            since = 0f;
            near = rng.nextFloat();
            struck = near > 0.5f;
            second = rng.nextFloat() < 0.5f ? 0.16f + rng.nextFloat() * 0.10f : -1f;
            // Sound takes about three seconds to the kilometre.
            clapIn = 0.25f + (1f - near) * 3.6f;
            clapPan = (rng.nextFloat() * 2f - 1f) * 0.7f;
        }
    }

    /** How bright the sky is this instant, 0 .. 1. */
    public float flash() {
        float v = pulse(since) + (second > 0f ? 0.7f * pulse(since - second) : 0f);
        return Math.min(1f, v) * BRIGHTEST * (0.35f + 0.65f * near);
    }

    private static float pulse(float t) {
        if (t < 0f || t > 0.9f) {
            return 0f;
        }
        return t < 0.04f ? t / 0.04f : (float) Math.exp(-(t - 0.04f) / 0.13f);
    }

    private boolean struck;

    /** True once after a strike near enough for the bolt to be seen. */
    public boolean drainStrike() {
        boolean s = struck;
        struck = false;
        return s;
    }

    /** How brightly the bolt itself shines, 0 .. 1: with the light of it, and no oftener. */
    public float bolt() {
        return Math.min(1f, pulse(since) + (second > 0f ? 0.7f * pulse(since - second) : 0f));
    }

    /** {gain, pan} of a clap of thunder now due, or null. */
    public float[] drainClap() {
        float[] c = clap;
        clap = null;
        return c;
    }
}
