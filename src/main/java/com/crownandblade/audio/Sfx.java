package com.crownandblade.audio;

import com.jme3.audio.AudioNode;
import java.util.EnumMap;
import java.util.Map;
import java.util.Random;

/**
 * One-shot cues, synthesised once and reused.
 *
 * Every cue is built on first use and kept, because building is far more
 * expensive than playing and these fire often. Playing the same node twice in
 * quick succession restarts it rather than overlapping, which for short clicks
 * is what you want anyway - overlapping clicks turn into mush.
 */
public final class Sfx {

    public enum Cue {
        HOVER, CLICK, TILE, BLEAT, CHIRP, WING, CHOP, SPLASH, CLASH, PUNCH, SHOT, DEATH, HORN, FANFARE, DIRGE, FIRE, TRADE
    }

    private static final Map<Cue, AudioNode> NODES = new EnumMap<>(Cue.class);
    private static float volume = 0.7f;
    private static boolean muted;

    public static boolean isMuted() {
        return muted;
    }

    /**
     * Mute rides on the volume path rather than skipping playback, so looping
     * beds go silent instead of continuing inaudibly and coming back mid-bar.
     */
    public static void setMuted(boolean value) {
        muted = value;
        for (AudioNode node : NODES.values()) {
            node.setVolume(muted ? 0f : volume);
        }
    }

    private Sfx() {
    }

    /** Master effects volume, for loops that manage their own nodes. */
    public static float volume() {
        return muted ? 0f : volume;
    }

    public static void setVolume(float value) {
        volume = Math.max(0f, Math.min(1f, value));
        for (AudioNode node : NODES.values()) {
            node.setVolume(volume * gainOf(node));
        }
    }

    public static void play(Cue cue) {
        if (muted) {
            return;
        }
        AudioNode node = NODES.computeIfAbsent(cue, Sfx::build);
        node.playInstance();
    }

    public static void dispose() {
        NODES.clear();
    }

    private static float gainOf(AudioNode node) {
        return 1f;
    }

    private static AudioNode build(Cue cue) {
        float[] samples;
        float gain;

        switch (cue) {
            case HOVER:
                samples = Synth.buffer(0.06);
                Synth.tone(samples, 0, 0.06, 1180, 0.5, Synth.Wave.SINE, 0.002, 0.014);
                gain = 0.25f;
                break;

            case CLICK:
                // Two partials a fifth apart: a single sine reads as a beep,
                // the interval reads as a wooden click.
                samples = Synth.buffer(0.12);
                Synth.tone(samples, 0, 0.12, 720, 0.6, Synth.Wave.TRIANGLE, 0.002, 0.030);
                Synth.tone(samples, 0, 0.09, 1080, 0.3, Synth.Wave.SINE, 0.002, 0.022);
                gain = 0.45f;
                break;

            case TILE:
                samples = Synth.buffer(0.16);
                Synth.tone(samples, 0, 0.16, 320, 0.7, Synth.Wave.SQUARE, 0.003, 0.040);
                Synth.lowPass(samples, 1600);
                gain = 0.40f;
                break;

            case BLEAT:
                samples = Synth.buffer(0.32);

                // szorstki start – imitacja noise przez bardzo wysokie formanty
                Synth.voiced(samples, 0.00, 0.04, 520,
                        new double[]{1.0, 0.20, 0.10, 0.05},
                        12.0, 0.015,
                        0.01, 22.0,
                        0.01, 0.85,
                        0.02, 0.10);

                // "Beeee" – wysoka część, mała owieczka
                Synth.voiced(samples, 0.03, 0.10, 470,
                        new double[]{1.0, 0.55, 0.30, 0.15},
                        7.0, 0.030,
                        0.02, 12.0,
                        0.01, 0.75,
                        0.03, 0.20);

                // "eee-eh" – łamiący się formant
                Synth.voiced(samples, 0.10, 0.12, 330,
                        new double[]{1.0, 0.60, 0.30, 0.12},
                        8.0, 0.040,
                        0.05, 15.0,
                        0.02, 0.65,
                        0.10, 0.05);

                // drżące zakończenie – imitacja vibrato przez szybkie formanty
                Synth.voiced(samples, 0.18, 0.08, 360,
                        new double[]{1.0, 0.45, 0.22},
                        11.0, 0.020,
                        0.04, 18.0,
                        0.02, 0.55,
                        0.06, 0.10);

                gain = 0.60f;
                break;

            case CHIRP:
                samples = Synth.buffer(0.20);
                Synth.sweep(samples, 0.00, 0.07, 2400, 3500, 0.40, Synth.Wave.SINE);
                Synth.sweep(samples, 0.09, 0.06, 3100, 2500, 0.30, Synth.Wave.SINE);
                gain = 0.28f;
                break;

            case CHOP:
                // Sharp crack then a woody thump: one alone reads as a click.
                samples = Synth.buffer(0.34);
                Synth.tone(samples, 0, 0.08, 1900, 0.5, Synth.Wave.NOISE, 0.001, 0.012);
                Synth.tone(samples, 0.01, 0.30, 155, 0.7, Synth.Wave.TRIANGLE, 0.003, 0.070);
                Synth.tone(samples, 0.01, 0.22, 232, 0.4, Synth.Wave.SINE, 0.003, 0.055);
                gain = 0.42f;
                break;

            case SPLASH:
                // A splash is a soft slap that opens into fizz, not a crack.
                // The slow attack is what stops it sounding like an air rifle.
                samples = Synth.buffer(0.75);
                Synth.tone(samples, 0, 0.16, 1, 0.55, Synth.Wave.NOISE, 0.030, 0.060);
                Synth.lowPass(samples, 900);

                float[] fizz = Synth.buffer(0.75);
                Synth.tone(fizz, 0.05, 0.62, 1, 0.42, Synth.Wave.NOISE, 0.070, 0.150);
                Synth.lowPass(fizz, 5200);
                for (int i = 0; i < samples.length; i++) {
                    samples[i] += fizz[i] * 0.55f;
                }
                // A short downward glide gives the body of water a size.
                Synth.sweep(samples, 0.01, 0.22, 420, 190, 0.14, Synth.Wave.SINE);
                gain = 0.05f;
                break;

            case CLASH: {
                // Steel on steel: a bright scrape, then a ring of inharmonic
                // partials with a slight detune beat - the shimmer is what
                // tells a blade from a pot lid.
                samples = Synth.buffer(0.55);
                Synth.tone(samples, 0, 0.05, 1, 0.9, Synth.Wave.NOISE, 0.0003, 0.010);
                double[] partials = {1530, 2420, 3110, 3980, 5260, 6810};
                double[] amps = {0.55, 0.45, 0.42, 0.30, 0.22, 0.14};
                for (int i = 0; i < partials.length; i++) {
                    Synth.tone(samples, 0.002, 0.52, partials[i], amps[i], Synth.Wave.SINE, 0.0005,
                            0.16 - i * 0.018);
                    Synth.tone(samples, 0.002, 0.52, partials[i] * 1.004, amps[i] * 0.6, Synth.Wave.SINE,
                            0.0005, 0.14 - i * 0.016);
                }
                Synth.tone(samples, 0, 0.08, 420, 0.35, Synth.Wave.TRIANGLE, 0.001, 0.020);
                gain = 0.55f;
                break;
            }

            case PUNCH:
                // A dull thud with a slap on top: flesh, not metal.
                samples = Synth.buffer(0.18);
                Synth.tone(samples, 0, 0.16, 95, 0.9, Synth.Wave.SINE, 0.001, 0.035);
                Synth.tone(samples, 0, 0.04, 1, 0.5, Synth.Wave.NOISE, 0.0005, 0.008);
                Synth.lowPass(samples, 1800);
                gain = 0.35f;
                break;

            case TRADE:
                // Coins: a few small bright clinks.
                samples = Synth.buffer(0.45);
                for (int i = 0; i < 4; i++) {
                    Synth.tone(samples, i * 0.07, 0.2, 3200 + i * 410, 0.4, Synth.Wave.SINE, 0.0005, 0.05);
                    Synth.tone(samples, i * 0.07, 0.15, 5100 + i * 300, 0.2, Synth.Wave.SINE, 0.0005, 0.03);
                }
                gain = 0.35f;
                break;

            case SHOT:
                // Bowstring: a low twang falling in pitch, then the hiss of
                // the arrow leaving.
                samples = Synth.buffer(0.30);
                Synth.sweep(samples, 0, 0.12, 190, 120, 0.7, Synth.Wave.TRIANGLE);
                Synth.tone(samples, 0.02, 0.22, 1, 0.25, Synth.Wave.NOISE, 0.02, 0.06);
                Synth.lowPass(samples, 3000);
                gain = 0.30f;
                break;

            case DEATH:
                samples = Synth.buffer(0.55);
                Synth.sweep(samples, 0, 0.50, 240, 120, 0.6, Synth.Wave.SAW);
                Synth.sweep(samples, 0, 0.50, 480, 230, 0.25, Synth.Wave.TRIANGLE);
                Synth.lowPass(samples, 1100);
                gain = 0.28f;
                break;

            case HORN:
                // Two long notes a fourth apart, the call that ends a fight.
                samples = Synth.buffer(1.3);
                Synth.tone(samples, 0.00, 0.60, 196, 0.6, Synth.Wave.SAW, 0.05, 0.45);
                Synth.tone(samples, 0.55, 0.75, 262, 0.6, Synth.Wave.SAW, 0.05, 0.55);
                Synth.lowPass(samples, 900);
                Synth.fadeEnds(samples, 0.05);
                gain = 0.45f;
                break;

            case FANFARE:
                samples = Synth.buffer(2.2);
                double[] up = {262, 330, 392, 523};
                for (int i = 0; i < up.length; i++) {
                    Synth.tone(samples, i * 0.22, 0.4 + (i == 3 ? 1.2 : 0), up[i], 0.5,
                            Synth.Wave.SAW, 0.02, i == 3 ? 0.9 : 0.25);
                    Synth.tone(samples, i * 0.22, 0.4 + (i == 3 ? 1.2 : 0), up[i] * 2, 0.18,
                            Synth.Wave.SQUARE, 0.02, i == 3 ? 0.7 : 0.2);
                }
                Synth.lowPass(samples, 2600);
                Synth.fadeEnds(samples, 0.05);
                gain = 0.5f;
                break;

            case DIRGE:
                samples = Synth.buffer(2.6);
                double[] down = {220, 196, 175, 147};
                for (int i = 0; i < down.length; i++) {
                    Synth.tone(samples, i * 0.55, 0.9, down[i], 0.5, Synth.Wave.TRIANGLE, 0.08, 0.5);
                }
                Synth.lowPass(samples, 1200);
                Synth.fadeEnds(samples, 0.05);
                gain = 0.5f;
                break;

            case FIRE:
                // Crackle: sparse sharp noise clicks over a low roar.
                samples = Synth.buffer(0.8);
                Synth.tone(samples, 0, 0.8, 1, 0.25, Synth.Wave.NOISE, 0.2, 0.5);
                Synth.lowPass(samples, 500);
                for (int i = 0; i < 9; i++) {
                    Synth.tone(samples, 0.05 + i * 0.083, 0.02, 1, 0.5, Synth.Wave.NOISE, 0.0005, 0.004);
                }
                Synth.fadeEnds(samples, 0.08);
                gain = 0.3f;
                break;

            case WING:
            default:
                samples = Synth.buffer(0.30);
                for (int i = 0; i < 4; i++) {
                    Synth.tone(samples, i * 0.07, 0.06, 140, 0.5, Synth.Wave.NOISE, 0.004, 0.020);
                }
                Synth.lowPass(samples, 900);
                gain = 0.22f;
                break;
        }

        Synth.normalize(samples, 0.9f);
        AudioNode node = Synth.node(samples, false);
        node.setVolume(volume * gain);
        return node;
    }
}
