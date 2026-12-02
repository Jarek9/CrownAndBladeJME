package com.crownandblade.audio;

import com.jme3.audio.AudioNode;
import java.util.Random;

/**
 * The title theme, composed rather than recorded.
 *
 * Medieval character comes from three choices, not from an instrument sample.
 * The mode is Dorian - a minor scale with a raised sixth, the sound of a lot
 * of surviving medieval melody, and the one thing that keeps this from
 * sounding like generic fantasy minor. Under it runs an open fifth drone, the
 * bagpipe and hurdy-gurdy convention. Above it the melody is plucked with a
 * fast attack and short decay, which is a lute; a slow attack would give a
 * synthesiser pad and break the illusion immediately.
 *
 * A fresh seed each launch means the theme differs between sessions while
 * staying the same piece - same mode, same tempo, same shape.
 */
public final class Music {

    private static final double BPM = 84;
    private static final int BARS = 16;
    private static final int BEATS_PER_BAR = 4;

    /** Dorian degrees in semitones above the tonic. */
    private static final int[] DORIAN = {0, 2, 3, 5, 7, 9, 10, 12};

    /** Tonic of the drone, in hertz - roughly D3. */
    private static final double TONIC = 146.83;

    private Music() {
    }

    public static AudioNode compose(long seed) {
        Random rng = new Random(seed);
        double beat = 60.0 / BPM;
        double total = BARS * BEATS_PER_BAR * beat;
        float[] out = Synth.buffer(total + 1.5);

        drone(out, total);
        drums(out, beat, rng);
        melody(out, beat, rng);

        Synth.normalize(out, 0.85f);
        Synth.fadeEnds(out, 0.35);

        AudioNode node = Synth.node(out, true);
        node.setVolume(0.55f);
        return node;
    }

    /** Tonic and fifth, held for the whole piece. */
    private static void drone(float[] out, double total) {
        Synth.drone(out, 0, total, TONIC * 0.5, 0.30, 0.13, 0.0016);
        Synth.drone(out, 0, total, TONIC * 0.75, 0.20, 0.11, 0.0014);
    }

    /** Tabor on the strong beats, a filtered noise thud. */
    private static void drums(float[] out, double beat, Random rng) {
        float[] hit = Synth.buffer(0.22);
        Synth.tone(hit, 0, 0.22, 90, 1.0, Synth.Wave.NOISE, 0.001, 0.055);
        Synth.lowPass(hit, 320);

        for (int bar = 0; bar < BARS; bar++) {
            for (int b = 0; b < BEATS_PER_BAR; b++) {
                boolean strong = b == 0 || b == 2;
                if (!strong && rng.nextFloat() > 0.25f) {
                    continue;
                }
                double at = (bar * BEATS_PER_BAR + b) * beat;
                double gain = strong ? 0.5 : 0.22;
                int start = (int) (at * Synth.RATE);
                for (int i = 0; i < hit.length && start + i < out.length; i++) {
                    out[start + i] += (float) (hit[i] * gain);
                }
            }
        }
    }

    /**
     * Four-bar phrases over the drone.
     *
     * The melody is a random walk that is pulled back toward the tonic and
     * forced onto it at the end of every phrase. Without that pull an
     * unguided walk wanders off and stops sounding like a tune.
     */
    private static void melody(float[] out, double beat, Random rng) {
        int degree = 0;
        double time = 0;

        for (int bar = 0; bar < BARS; bar++) {
            boolean phraseEnd = (bar % 4) == 3;
            double barEnd = (bar + 1) * BEATS_PER_BAR * beat;

            while (time < barEnd - 1e-6) {
                double length = pickLength(rng, beat, barEnd - time);
                boolean last = time + length >= barEnd - 1e-6;

                if (phraseEnd && last) {
                    degree = 0;
                } else {
                    degree += rng.nextInt(5) - 2;
                    if (degree > 7) {
                        degree = 7 - rng.nextInt(2);
                    }
                    if (degree < 0) {
                        degree = rng.nextInt(2);
                    }
                }

                double frequency = TONIC * Math.pow(2, DORIAN[degree] / 12.0);
                double amp = 0.42 + rng.nextDouble() * 0.12;

                // Plucked: instant attack, short decay, plus a quiet octave
                // above to give the string some brightness.
                Synth.tone(out, time, length + 0.35, frequency, amp,
                        Synth.Wave.TRIANGLE, 0.004, 0.28);
                Synth.tone(out, time, length + 0.20, frequency * 2, amp * 0.22,
                        Synth.Wave.SINE, 0.004, 0.16);

                time += length;
            }
        }
    }

    private static double pickLength(Random rng, double beat, double remaining) {
        double[] choices = {beat * 0.5, beat * 0.5, beat, beat, beat * 1.5, beat * 2};
        double length = choices[rng.nextInt(choices.length)];
        return Math.min(length, remaining);
    }
}