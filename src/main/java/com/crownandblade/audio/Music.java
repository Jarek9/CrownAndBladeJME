package com.crownandblade.audio;

import java.util.Random;

/**
 * The score, composed at start-up rather than recorded.
 *
 * Every track shares one harmonic language - D Dorian, a minor mode with a
 * raised sixth that much surviving medieval melody uses - and one ensemble:
 * plucked lute and harp (Karplus-Strong strings), a recorder, a hurdy-gurdy
 * drone, frame drums and horns, all played into a stone-hall reverb.
 *
 * Melodies are built from motifs rather than random walks. A two-bar idea
 * is stated, repeated with a changed ending, contrasted, and brought home to
 * the tonic: the A A' B A shape of a folk tune, which is what lets the ear
 * recognise a theme instead of hearing notes.
 *
 * One tune runs through all of it, {@link #THEME}: the title states it, the
 * map and every season play it in their own voice and mode, the horns of war
 * call its opening, and a village won or lost turns it bright or dark. What
 * lies round it is composed anew each time, so it comes back in new company.
 *
 * FIELD and WAR are two layers of the same piece at the same tempo and
 * length. Both run during a battle and the war layer is faded in by how much
 * fighting is going on, so the music swells into combat without ever
 * jumping to a different song.
 */
public final class Music {

    public enum Track {
        TITLE(92, 16, 0.85f),
        MAP(76, 16, 0.70f),
        /** The field music of summer; the other seasons have their own below. */
        FIELD(72, 24, 0.55f),
        WAR(72, 24, 0.75f),
        /** Spring: bright and quick, the recorder high over rippling harp. */
        SPRING(72, 24, 0.55f),
        /** Autumn: slower and darker, a lower mode, the drone to the fore. */
        AUTUMN(72, 24, 0.55f),
        /** Winter: sparse bell-like notes over a cold low drone. */
        WINTER(72, 24, 0.50f),
        /**
         * The thick of a battle, over the war drums: great drums in a
         * driving pulse, horns hammering one low note, a crash every phrase.
         * Same tempo and length as WAR, so the two lock together.
         */
        FRAY(72, 24, 0.72f),
        /**
         * The map theme grows with the campaign: these play over MAP, in its
         * tempo, length and chords, and come in one by one as regions fall -
         * a processional drum, then the lute, then the horns.
         */
        MAP_DRUMS(76, 16, 0.42f),
        MAP_LUTE(76, 16, 0.40f),
        MAP_HORNS(76, 16, 0.40f),
        /**
         * A village taken: four bars in the field music's tempo, turned to
         * the bright major colour - harp, a high tune, a light drum and the
         * horns - played once over the field music and gone.
         */
        TRIUMPH(72, 4, 0.62f),
        /**
         * A village of the player's lost: four bars in the dark minor colour,
         * the field music's tempo - a low tune over a heavy drone, slow lute
         * and a muffled drum - played once over the field music and gone.
         */
        LAMENT(72, 4, 0.58f),
        /** After dark, in place of the season's music: a harp alone, then the tune on a low flute. */
        NIGHT(72, 24, 0.36f),
        /** An enemy near and no blow struck yet: a pulse in the low strings and a drum like a heartbeat. */
        TENSION(72, 24, 0.46f);

        /** A phrase played once over the field music, not looped. */
        public boolean phrase() {
            return this == TRIUMPH || this == LAMENT;
        }

        /** True for the layers laid over the map theme. */
        public boolean overMap() {
            return this == MAP_DRUMS || this == MAP_LUTE || this == MAP_HORNS;
        }

        final double bpm;
        final int bars;
        final float level;

        Track(double bpm, int bars, float level) {
            this.bpm = bpm;
            this.bars = bars;
            this.level = level;
        }

        public double seconds() {
            return bars * 4 * 60.0 / bpm;
        }
    }

    /** D Dorian in semitones above the tonic. */
    private static final int[] DORIAN = {0, 2, 3, 5, 7, 9, 10};
    /** D Aeolian: Dorian with the sixth lowered - the darker colour of autumn. */
    private static final int[] AEOLIAN = {0, 2, 3, 5, 7, 8, 10};
    /** D Mixolydian: a major third - the brighter colour of spring. */
    private static final int[] MIXOLYDIAN = {0, 2, 4, 5, 7, 9, 10};

    /**
     * The tune of the game, eight bars of {scale degree, beats}; 7 is the
     * tonic. A leap up to the fifth and a slow fall from it, said twice, a
     * middle that will not settle, and home.
     */
    private static final double[][][] THEME = {
        {{7, 1.5}, {8, 0.5}, {9, 1}, {11, 1}},
        {{10, 1}, {9, 0.5}, {8, 0.5}, {9, 2}},
        {{7, 1.5}, {8, 0.5}, {9, 1}, {11, 1}},
        {{12, 1}, {11, 0.5}, {9, 0.5}, {8, 2}},
        {{11, 1}, {12, 0.5}, {11, 0.5}, {9, 1}, {10, 1}},
        {{8, 1.5}, {9, 0.5}, {10, 1}, {8, 1}},
        {{9, 1}, {8, 0.5}, {6, 0.5}, {7, 1}, {4, 1}},
        {{7, 4}},
    };
    /** The chords under it, in a minor mode and with the major third. */
    private static final int[] UNDER = {0, 2, 0, 4, 2, 6, 6, 0}, UNDER_BRIGHT = {0, 0, 0, 6, 0, 6, 0, 0};
    /** The two bars that open it and the two that close it, for a phrase that is over in four. */
    private static final int[] BRIEF = {0, 1, 6, 7}, WHOLE = {0, 1, 2, 3, 4, 5, 6, 7};

    private enum Voice { FLUTE, HARP, BELL }

    /** Bar at which each track has the theme, and how many of its bars go to one of the theme's; null for none. */
    private static int[] themeAt(Track t) {
        switch (t) {
            case TITLE:
            case MAP:
            case SPRING:
                return new int[]{4, 1};
            case FIELD:
                return new int[]{8, 1};
            case AUTUMN:
            case NIGHT:
                return new int[]{8, 2};
            case WINTER:
                return new int[]{4, 2};
            default:
                return null;
        }
    }

    /** The mode the track being rendered is in; one render thread at a time. */
    private static final ThreadLocal<int[]> MODE = ThreadLocal.withInitial(() -> DORIAN);

    /** D3. */
    private static final double TONIC = 146.83;

    /**
     * Chord roots as scale degrees: i, III, IV, v, VII. The progressions are
     * written as indices into this so every track speaks the same language.
     */
    private static final int[][] PROGRESSIONS = {
        {0, 6, 0, 3, 0, 6, 4, 0},
        {0, 2, 6, 3, 0, 6, 3, 0},
        {0, 3, 0, 6, 2, 6, 4, 0},
    };

    private Music() {
    }

    /** Renders a track to samples; costs a fraction of a second. */
    public static float[] render(Track track, long seed) {
        return render(track, seed, 0);
    }

    /** Seconds rendered past the end of a loop and folded back onto its beginning. */
    private static final double FOLD = 5.0;

    /** @param take the same theme in other company: 0, 1, 2 .. each composed differently round it */
    public static float[] render(Track track, long seed, int take) {
        Random rng = new Random(seed * 31 + track.ordinal() + take * 7919L);
        double beat = 60.0 / track.bpm;
        double total = track.seconds();
        // A phrase played once rings on past its last bar.
        float[] out = new float[(int) ((total + (track.phrase() ? 2.5 : FOLD)) * Synth.RATE)];
        // The map's layers take the map theme's own chords, so they agree
        // with it bar for bar.
        int[] chords = track.overMap()
                ? chords(Track.MAP, new Random(seed * 31 + Track.MAP.ordinal())) : chords(track, rng);
        MODE.set(track == Track.AUTUMN || track == Track.LAMENT ? AEOLIAN
                : (track == Track.SPRING || track == Track.TRIUMPH ? MIXOLYDIAN : DORIAN));
        if (track == Track.TRIUMPH) {
            chords = new int[] {0, 0, 0, 0};
        } else if (track == Track.LAMENT) {
            chords = new int[] {0, 2, 6, 0};
        }

        switch (track) {
            case SPRING:
                // Harp rippling in eighths, a quick light drum, and the
                // recorder up an octave.
                drone(out, total, 0.04);
                harp(out, chords, beat, 0, track.bars, 0.13, rng);
                drums(out, beat, 4, track.bars, false, 0.16, rng);
                theme(out, beat, 4, 1, WHOLE, 0.15, TONIC * 2, Voice.FLUTE, true);
                melodyAt(out, chords, beat, 16, track.bars, 0.15, rng, TONIC * 2);
                break;
            case AUTUMN:
                // The drone forward, the lute slow, the tune low and long.
                drone(out, total, 0.09);
                slowLute(out, chords, beat, 0, track.bars, 0.16, rng);
                theme(out, beat, 8, 2, WHOLE, 0.17, TONIC, Voice.FLUTE, false);
                break;
            case WINTER:
                // Almost still: a cold low drone and single bell notes.
                drone(out, total, 0.06);
                bells(out, chords, beat, 0, 4, 0.16, rng);
                theme(out, beat, 4, 2, WHOLE, 0.10, TONIC * 2, Voice.BELL, false);
                for (int bar = 4; bar < 20; bar += 2) {
                    Synth.pluck(out, bar * 4 * beat, beat * 7, pitch(chords[bar], TONIC * 0.5), 0.13, 0.5, 0.9994, rng.nextLong());
                }
                bells(out, chords, beat, 20, track.bars, 0.16, rng);
                break;
            case TITLE:
                drone(out, total, 0.10);
                harp(out, chords, beat, 0, 4, 0.20, rng);
                lute(out, chords, beat, 4, track.bars, 0.16, rng);
                drums(out, beat, 4, track.bars, false, 0.30, rng);
                theme(out, beat, 4, 1, WHOLE, 0.30, TONIC, Voice.FLUTE, false);
                // Its end once more, the harp above the flute.
                theme(out, beat, 12, 1, BRIEF, 0.28, TONIC, Voice.FLUTE, false);
                theme(out, beat, 12, 1, BRIEF, 0.20, TONIC * 2, Voice.HARP, false);
                brassCall(out, beat, 0, 0.16);
                break;
            case MAP:
                drone(out, total, 0.07);
                harp(out, chords, beat, 0, track.bars, 0.20, rng);
                theme(out, beat, 4, 1, WHOLE, 0.22, TONIC, Voice.FLUTE, false);
                melody(out, chords, beat, 12, track.bars, 0.20, rng, true);
                break;
            case FIELD:
                drone(out, total, 0.05);
                lute(out, chords, beat, 0, track.bars, 0.15, rng);
                theme(out, beat, 8, 1, WHOLE, 0.17, TONIC, Voice.FLUTE, false);
                harp(out, chords, beat, 16, track.bars, 0.12, rng);
                break;
            case TRIUMPH:
                harp(out, chords, beat, 0, track.bars, 0.20, rng);
                drums(out, beat, 0, track.bars, false, 0.22, rng);
                theme(out, beat, 0, 1, BRIEF, 0.24, TONIC * 2, Voice.FLUTE, true);
                themeHorns(out, beat, 0, 0.15);
                break;
            case LAMENT:
                drone(out, total, 0.10);
                slowLute(out, chords, beat, 0, track.bars, 0.15, rng);
                drums(out, beat, 0, track.bars, true, 0.16, rng);
                theme(out, beat, 0, 1, BRIEF, 0.20, TONIC, Voice.FLUTE, false);
                break;
            case NIGHT:
                drone(out, total, 0.035);
                nightHarp(out, chords, beat, 0, track.bars, 0.13, rng);
                theme(out, beat, 8, 2, WHOLE, 0.10, TONIC, Voice.FLUTE, false);
                break;
            case TENSION:
                pulse(out, beat, track.bars, 0.20, rng);
                heartbeat(out, beat, track.bars, 0.40, rng);
                break;
            case MAP_DRUMS:
                // A slow processional: the band on the road between regions.
                drums(out, beat, 0, track.bars, false, 0.30, rng);
                break;
            case MAP_LUTE:
                lute(out, chords, beat, 0, track.bars, 0.16, rng);
                break;
            case MAP_HORNS:
                for (int bar = 0; bar < track.bars; bar += 4) {
                    brassCall(out, beat, bar, 0.18);
                }
                break;
            case FRAY:
                greatDrums(out, beat, track.bars, 0.50, rng);
                hornOstinato(out, beat, track.bars, 0.15);
                for (int bar = 0; bar < track.bars; bar += 4) {
                    crash(out, bar * 4 * beat, 0.30, rng.nextLong());
                }
                break;
            case WAR:
            default:
                warDrone(out, total);
                drums(out, beat, 0, track.bars, true, 0.42, rng);
                for (int bar = 0; bar < track.bars; bar += 4) {
                    // Every other time the call is the head of the theme.
                    if (bar % 8 == 0) {
                        themeHorns(out, beat, bar, 0.22);
                    } else {
                        brassCall(out, beat, bar, 0.20);
                    }
                }
                break;
        }
        if (!track.phrase()) {
            out = fold(out, (int) (total * Synth.RATE));
        }
        Synth.reverb(out, track == Track.WAR || track == Track.FRAY ? 0.55 : 0.72, 0.45, 0.30, true);
        Synth.normalize(out, 0.92f);
        Synth.saturate(out, 1.4f);
        Synth.normalize(out, track.level);
        return out;
    }

    // ------------------------------------------------------------- harmony

    private static int[] chords(Track track, Random rng) {
        int[] out = new int[track.bars];
        int[] a = PROGRESSIONS[rng.nextInt(PROGRESSIONS.length)];
        int[] b = PROGRESSIONS[rng.nextInt(PROGRESSIONS.length)];
        for (int i = 0; i < track.bars; i++) {
            // Two progressions alternate in eight-bar halves: A then B.
            int[] p = (i / 8) % 2 == 0 ? a : b;
            out[i] = p[i % 8];
        }
        out[track.bars - 1] = 0;
        int[] at = themeAt(track);
        if (at != null) {
            int[] under = track == Track.SPRING ? UNDER_BRIGHT : UNDER;
            for (int i = 0; i < THEME.length * at[1]; i++) {
                out[at[0] + i] = under[i / at[1]];
            }
            if (track == Track.TITLE) {
                for (int i = 0; i < BRIEF.length; i++) {
                    out[12 + i] = under[BRIEF[i]];
                }
            }
        }
        return out;
    }

    /** Frequency of a scale degree, any octave; 0 is the given base. */
    private static double pitch(int degree, double base) {
        int octave = Math.floorDiv(degree, 7);
        int step = Math.floorMod(degree, 7);
        return base * Math.pow(2, octave + MODE.get()[step] / 12.0);
    }

    // --------------------------------------------------------------- theme

    /**
     * What rings on past the end of a loop is laid over its beginning, as it
     * would be were the piece played round again: no note is cut off at the
     * join, and nothing clicks.
     */
    private static float[] fold(float[] out, int length) {
        float[] loop = java.util.Arrays.copyOf(out, length);
        for (int i = length; i < out.length; i++) {
            loop[i - length] += out[i];
        }
        return loop;
    }

    /**
     * Plays bars of the theme.
     *
     * @param slow   bars of the track to one of the theme
     * @param graced long notes turned with the one above, as a piper would
     */
    private static void theme(float[] out, double beat, int from, int slow, int[] bars, double level, double base,
                              Voice voice, boolean graced) {
        float[] v = new float[out.length];
        int count = 0;
        for (int i = 0; i < bars.length; i++) {
            double t = (from + i * slow) * 4;
            for (double[] note : THEME[bars[i]]) {
                double len = note[1] * slow;
                int degree = (int) note[0];
                if (graced && len >= 1 && len < 3 && count++ % 2 == 1) {
                    note(v, voice, t * beat, len * 0.5 * beat, pitch(degree, base), level);
                    note(v, voice, (t + len * 0.5) * beat, len * 0.25 * beat, pitch(degree + 1, base), level * 0.9);
                    note(v, voice, (t + len * 0.75) * beat, len * 0.25 * beat, pitch(degree, base), level);
                } else {
                    note(v, voice, t * beat, len * beat, pitch(degree, base), level);
                }
                t += len;
            }
        }
        Synth.lowPass(v, voice == Voice.FLUTE ? 3200 : 6000);
        for (int i = 0; i < out.length; i++) {
            out[i] += v[i] * 1.2f;
        }
    }

    private static void note(float[] out, Voice voice, double at, double seconds, double f, double level) {
        long pick = (long) (at * 1000) * 31 + (long) f;
        switch (voice) {
            case HARP:
                Synth.pluck(out, at, Math.max(2.5, seconds * 2), f, level, 0.75, 0.9992, pick);
                break;
            case BELL:
                Synth.pluck(out, at, Math.max(4.0, seconds * 2), f, level, 0.9, 0.9996, pick);
                Synth.tone(out, at, 3.0, f * 2, level * 0.12, Synth.Wave.SINE, 0.004, 1.1);
                break;
            case FLUTE:
            default:
                recorder(out, at, seconds * 0.96, f, level);
                break;
        }
    }

    /**
     * The head of the theme on two horns. Its third is left out, so that it
     * sits as well over the bright music of spring as over the rest.
     */
    private static void themeHorns(float[] out, double beat, int bar, double level) {
        double[][] call = {{7, 1.5}, {8, 0.5}, {11, 2}, {10, 1.5}, {8, 0.5}, {7, 2}};
        double t = bar * 4;
        for (double[] n : call) {
            double f = pitch((int) n[0], TONIC * 0.5), seconds = n[1] * beat;
            Synth.brass(out, t * beat, seconds * 0.96, f, level, Math.min(0.14, seconds * 0.3), Math.min(0.5, seconds * 0.4));
            Synth.brass(out, t * beat, seconds * 0.96, f * 0.5, level * 0.6, Math.min(0.18, seconds * 0.3), Math.min(0.5, seconds * 0.4));
            t += n[1];
        }
    }

    /** A harp by itself: four notes to a bar, climbing one bar and falling the next, some left out. */
    private static void nightHarp(float[] out, int[] chords, double beat, int from, int to, double level, Random rng) {
        int[] up = {0, 4, 7, 9}, down = {11, 9, 7, 4};
        for (int bar = from; bar < to; bar++) {
            int[] way = bar % 2 == 0 ? up : down;
            for (int q = 0; q < 4; q++) {
                if (q > 0 && rng.nextFloat() < 0.18f) {
                    continue;
                }
                Synth.pluck(out, (bar * 4 + q) * beat + rng.nextDouble() * 0.02, beat * 6, pitch(chords[bar] + way[q], TONIC * 0.5),
                        level * (q == 0 ? 1.1 : 0.75), 0.6, 0.9994, rng.nextLong());
            }
        }
    }

    /** Low strings on one note in quick strokes, swelling through each four bars and leaning on the note above. */
    private static void pulse(float[] out, double beat, int bars, double level, Random rng) {
        float[] v = new float[out.length];
        for (int bar = 0; bar < bars; bar++) {
            double base = TONIC * 0.5 * (bar % 4 == 2 ? Math.pow(2, 1 / 12.0) : 1);
            for (int e = 0; e < 16; e++) {
                double u = (bar % 4 + e / 16.0) / 4, at = (bar * 4 + e * 0.25) * beat;
                double a = level * (0.45 + 0.55 * u) * (e % 4 == 0 ? 1.0 : 0.62) * (0.9 + 0.2 * rng.nextDouble());
                Synth.voiced(v, at, beat * 0.23, base, new double[]{1.0, 0.75, 0.55, 0.4, 0.28, 0.18, 0.1}, 0, 0, 0, 1,
                        0.18, 0.45, 0.05, a);
            }
        }
        Synth.lowPass(v, 900);
        for (int i = 0; i < out.length; i++) {
            out[i] += v[i];
        }
    }

    /** Two soft low strokes close together, and a wait. */
    private static void heartbeat(float[] out, double beat, int bars, double level, Random rng) {
        for (int half = 0; half < bars * 2; half++) {
            double at = half * 2 * beat;
            Synth.drum(out, at, 50, level, 0.17, 0.12, rng.nextLong());
            Synth.drum(out, at + beat * 0.42, 46, level * 0.62, 0.15, 0.10, rng.nextLong());
        }
    }

    // --------------------------------------------------------- instruments

    /** Hurdy-gurdy: tonic and fifth, low and steady, softened. */
    private static void drone(float[] out, double total, double level) {
        float[] d = new float[out.length];
        double all = out.length / (double) Synth.RATE;
        Synth.drone(d, 0, all, TONIC * 0.5, level, 0.13, 0.0016);
        Synth.drone(d, 0, all, TONIC * 0.75, level * 0.7, 0.11, 0.0014);
        Synth.lowPass(d, 700);
        handOver(d, total);
        // A slow swell, so the drone breathes rather than hums.
        for (int i = 0; i < d.length; i++) {
            double t = i / (double) Synth.RATE;
            out[i] += (float) (d[i] * (0.75 + 0.25 * Math.sin(t / total * 2 * Math.PI * Math.max(1, Math.rint(total * 0.4 / (2 * Math.PI))))));
        }
    }

    /** A steady sound comes in over the first seconds as what is folded back from past the end goes out. */
    private static void handOver(float[] d, double total) {
        int end = (int) (total * Synth.RATE), over = d.length - end;
        for (int i = 0; i < over; i++) {
            // Equal power: the two are not in phase.
            double u = i / (double) over * Math.PI / 2;
            d[i] *= (float) Math.sin(u);
            d[end + i] *= (float) Math.cos(u);
        }
    }

    private static void warDrone(float[] out, double total) {
        float[] d = new float[out.length];
        double all = out.length / (double) Synth.RATE;
        Synth.drone(d, 0, all, TONIC * 0.25, 0.30, 0.09, 0.002);
        Synth.drone(d, 0, all, TONIC * 0.375, 0.18, 0.07, 0.002);
        Synth.lowPass(d, 400);
        handOver(d, total);
        for (int i = 0; i < d.length; i++) {
            out[i] += d[i];
        }
    }

    /** Lute: chord tones picked in a rolling pattern of eighths. */
    private static void lute(float[] out, int[] chords, double beat, int from, int to,
                             double level, Random rng) {
        int[] pattern = {0, 2, 4, 2, 7, 4, 2, 4};
        for (int bar = from; bar < to && bar < chords.length; bar++) {
            int root = chords[bar];
            for (int e = 0; e < 8; e++) {
                double at = (bar * 4 + e * 0.5) * beat;
                int degree = root + pattern[e];
                double f = pitch(degree, TONIC);
                double accent = e % 2 == 0 ? 1.0 : 0.7;
                Synth.pluck(out, at, beat * 2.2, f, level * accent * (0.85 + rng.nextDouble() * 0.3),
                        0.45, 0.996, rng.nextLong());
            }
            // Bass string on the downbeat.
            Synth.pluck(out, bar * 4 * beat, beat * 4, pitch(root, TONIC * 0.5), level * 1.2,
                    0.3, 0.998, rng.nextLong());
        }
    }

    /** Lute in autumn: chord tones on the beat, not the eighth, ringing long. */
    private static void slowLute(float[] out, int[] chords, double beat, int from, int to,
                                 double level, Random rng) {
        int[] pattern = {0, 4, 2, 4};
        for (int bar = from; bar < to && bar < chords.length; bar++) {
            int root = chords[bar];
            for (int q = 0; q < 4; q++) {
                double at = (bar * 4 + q) * beat + rng.nextDouble() * 0.012;
                Synth.pluck(out, at, beat * 3.2, pitch(root + pattern[q], TONIC), level * (q == 0 ? 1.1 : 0.8),
                        0.4, 0.9975, rng.nextLong());
            }
            Synth.pluck(out, bar * 4 * beat, beat * 4, pitch(root, TONIC * 0.5), level * 1.2,
                    0.3, 0.998, rng.nextLong());
        }
    }

    /**
     * Winter bells: one note of the chord every two beats, high and left to
     * ring out, now and then a second answering it softly.
     */
    private static void bells(float[] out, int[] chords, double beat, int from, int to,
                              double level, Random rng) {
        for (int bar = from; bar < to && bar < chords.length; bar++) {
            int root = chords[bar];
            for (int h = 0; h < 2; h++) {
                double at = (bar * 4 + h * 2) * beat + rng.nextDouble() * 0.02;
                int degree = root + 7 + (rng.nextInt(3) * 2);
                double f = pitch(degree, TONIC);
                Synth.pluck(out, at, beat * 6, f, level, 0.9, 0.9996, rng.nextLong());
                // A sine an octave up gives the plucked string a bell's shimmer.
                Synth.tone(out, at, beat * 4, f * 2.0, level * 0.10, Synth.Wave.SINE, 0.004, beat * 1.4);
                if (rng.nextFloat() < 0.3f) {
                    Synth.pluck(out, at + beat, beat * 5, pitch(degree - 2, TONIC), level * 0.55, 0.9, 0.9995,
                            rng.nextLong());
                }
            }
        }
    }

    /** Harp: slow upward arpeggios across two octaves, left to ring. */
    private static void harp(float[] out, int[] chords, double beat, int from, int to,
                             double level, Random rng) {
        int[] arp = {0, 2, 4, 7, 9, 11, 14, 11};
        for (int bar = from; bar < to && bar < chords.length; bar++) {
            int root = chords[bar];
            for (int n = 0; n < arp.length; n++) {
                double at = (bar * 4 + n * 0.5) * beat + rng.nextDouble() * 0.01;
                double f = pitch(root + arp[n], TONIC * 0.5);
                Synth.pluck(out, at, beat * 5, f, level * (n == 0 ? 1.1 : 0.8),
                        0.75, 0.9992, rng.nextLong());
            }
        }
    }

    /** Frame drums; at war, a driving tabor with a low tom answering. */
    private static void drums(float[] out, double beat, int from, int to, boolean war,
                              double level, Random rng) {
        // Eighth-note patterns: 2 = low "dum", 1 = high "tek", 0 = rest.
        int[] calm = {2, 0, 1, 0, 2, 0, 1, 1};
        int[] march = {2, 0, 1, 2, 2, 0, 1, 1};
        for (int bar = from; bar < to; bar++) {
            int[] p = war ? march : calm;
            boolean fill = war && bar % 4 == 3;
            for (int e = 0; e < 8; e++) {
                double at = (bar * 4 + e * 0.5) * beat + rng.nextDouble() * 0.006;
                int hit = p[e];
                if (fill && e >= 4) {
                    hit = e % 2 == 0 ? 2 : 1;
                    Synth.drum(out, at + beat * 0.25, 210, level * 0.35, 0.05, 0.6, rng.nextLong());
                }
                if (hit == 2) {
                    Synth.drum(out, at, war ? 62 : 78, level, 0.16, 0.4, rng.nextLong());
                } else if (hit == 1) {
                    Synth.drum(out, at, 190, level * 0.45, 0.05, 0.9, rng.nextLong());
                }
            }
        }
    }

    /**
     * Great drums for the thick of the fight: a deep boom on every beat, the
     * off-beats doubled on the last bar of each phrase, building to the
     * crash that opens the next.
     */
    private static void greatDrums(float[] out, double beat, int bars, double level, Random rng) {
        for (int bar = 0; bar < bars; bar++) {
            boolean build = bar % 4 == 3;
            for (int q = 0; q < 4; q++) {
                double at = (bar * 4 + q) * beat + rng.nextDouble() * 0.004;
                Synth.drum(out, at, 44 + rng.nextDouble() * 4, level * (q == 0 ? 1.0 : 0.8), 0.26, 0.5, rng.nextLong());
                if (build || q == 3) {
                    Synth.drum(out, at + beat * 0.5, 52, level * 0.55, 0.18, 0.6, rng.nextLong());
                }
                if (build && q >= 2) {
                    Synth.drum(out, at + beat * 0.25, 58, level * 0.4, 0.12, 0.7, rng.nextLong());
                    Synth.drum(out, at + beat * 0.75, 62, level * 0.45, 0.12, 0.7, rng.nextLong());
                }
            }
        }
    }

    /** Horns on one low note, short and hard on the off-beats: urgency, not tune. */
    private static void hornOstinato(float[] out, double beat, int bars, double level) {
        for (int bar = 0; bar < bars; bar++) {
            double base = bar % 8 < 4 ? TONIC * 0.5 : TONIC * 0.5 * 9 / 8.0;
            for (int q = 0; q < 4; q++) {
                double at = (bar * 4 + q + 0.5) * beat;
                Synth.brass(out, at, beat * 0.4, base, level, 0.03, 0.12);
            }
        }
    }

    /** A crash: a burst of bright noise ringing down, like a cymbal or a shield struck. */
    private static void crash(float[] out, double at, double level, long seed) {
        float[] c = Synth.buffer(2.2);
        Synth.tone(c, 0, 2.2, 1000.0 + (seed & 511), 1.0, Synth.Wave.NOISE, 0.002, 0.55);
        Synth.highPass(c, 3500);
        Synth.mix(out, c, at, level);
    }

    /** Two horns calling a fourth apart, the sound of a host on the move. */
    private static void brassCall(float[] out, double beat, int bar, double level) {
        double at = bar * 4 * beat;
        Synth.brass(out, at, beat * 1.4, TONIC * 0.5, level, 0.18, 0.3);
        Synth.brass(out, at + beat * 1.5, beat * 2.6, TONIC * 0.5 * 4 / 3.0, level, 0.2, 0.8);
        Synth.brass(out, at + beat * 1.5, beat * 2.6, TONIC * 0.5 * 2, level * 0.5, 0.25, 0.8);
    }

    /**
     * Recorder melody in four-bar phrases: motif, motif with a new ending,
     * contrast, return - every phrase brought home to the tonic.
     */
    private static void melody(float[] out, int[] chords, double beat, int from, int to,
                               double level, Random rng, boolean recorder) {
        double[][] rhythms = {
            {1, 0.5, 0.5, 1, 1},
            {1.5, 0.5, 1, 1},
            {0.5, 0.5, 1, 0.5, 0.5, 1},
            {2, 1, 1},
        };
        // A two-bar motif as scale steps and lengths, reused across phrases.
        int[] motifSteps = new int[8];
        for (int i = 0; i < motifSteps.length; i++) {
            motifSteps[i] = rng.nextInt(5) - 2;
        }
        double[] r1 = rhythms[rng.nextInt(rhythms.length)];
        double[] r2 = rhythms[rng.nextInt(rhythms.length)];
        int degree = 7;
        float[] voice = new float[out.length];
        for (int bar = from; bar < to && bar < chords.length; bar++) {
            int inPhrase = (bar - from) % 8;
            boolean contrast = inPhrase >= 4 && inPhrase < 6;
            double[] rhythm = (bar % 2 == 0) ? r1 : r2;
            if (contrast) {
                rhythm = rhythms[(bar + 1) % rhythms.length];
            }
            double t = bar * 4;
            int root = chords[bar];
            boolean cadence = (bar - from) % 4 == 3;
            for (int n = 0; n < rhythm.length; n++) {
                double len = rhythm[n];
                boolean last = n == rhythm.length - 1;
                if (n == 0) {
                    // Downbeats land on a chord tone near where we are.
                    degree = nearestChordTone(degree, root);
                } else {
                    int step = contrast ? rng.nextInt(5) - 2 : motifSteps[(n + bar) % 8];
                    degree += step;
                }
                if (cadence && last) {
                    degree = (bar - from) % 8 == 7 ? 7 : 9;
                }
                degree = Math.max(4, Math.min(12, degree));
                // Occasional breath: a rest instead of a note keeps it vocal.
                if (!last && n > 0 && rng.nextFloat() < 0.08f) {
                    t += len;
                    continue;
                }
                double f = pitch(degree, melodyBase);
                recorder(voice, t * beat, len * beat * 0.95, f, level);
                t += len;
            }
        }
        // The breath is part of the sound but not its treble: a wooden
        // flute is soft-edged.
        Synth.lowPass(voice, 3200);
        for (int i = 0; i < out.length; i++) {
            out[i] += voice[i] * 1.2f;
        }
    }

    /** The recorder tune pitched round another base: higher for spring. */
    private static void melodyAt(float[] out, int[] chords, double beat, int from, int to,
                                 double level, Random rng, double base) {
        double keep = melodyBase;
        melodyBase = base;
        try {
            melody(out, chords, beat, from, to, level, rng, true);
        } finally {
            melodyBase = keep;
        }
    }

    /** The base the recorder is pitched from; the tonic unless a track says otherwise. */
    private static double melodyBase = TONIC;

    /**
     * A slow tune of long notes on chord tones, moving by step: for autumn's
     * low recorder and winter's few high notes.
     */
    private static void slowMelody(float[] out, int[] chords, double beat, int from, int to,
                                   double level, Random rng, double base) {
        float[] voice = new float[out.length];
        int degree = 7;
        for (int bar = from; bar < to && bar < chords.length; bar++) {
            int root = chords[bar];
            double[] rhythm = bar % 2 == 0 ? new double[]{2, 1, 1} : new double[]{3, 1};
            double t = bar * 4;
            for (int n = 0; n < rhythm.length; n++) {
                degree = n == 0 ? nearestChordTone(degree, root) : degree + (rng.nextBoolean() ? 1 : -1);
                if ((bar - from) % 4 == 3 && n == rhythm.length - 1) {
                    degree = 7;
                }
                degree = Math.max(4, Math.min(11, degree));
                recorder(voice, t * beat, rhythm[n] * beat * 0.97, pitch(degree, base), level);
                t += rhythm[n];
            }
        }
        Synth.lowPass(voice, 2600);
        for (int i = 0; i < out.length; i++) {
            out[i] += voice[i] * 1.2f;
        }
    }

    private static int nearestChordTone(int degree, int root) {
        int best = degree;
        int bestD = Integer.MAX_VALUE;
        for (int octave = -1; octave <= 2; octave++) {
            for (int k = 0; k < 3; k++) {
                int cand = root + k * 2 + octave * 7;
                int d = Math.abs(cand - degree);
                if (d < bestD) {
                    bestD = d;
                    best = cand;
                }
            }
        }
        return best;
    }

    /** A breathy wooden flute: few partials, a puff of air, gentle vibrato. */
    private static void recorder(float[] out, double at, double seconds, double f, double level) {
        Synth.voiced(out, at, seconds + 0.06, f,
                new double[]{1.0, 0.32, 0.12, 0.05, 0.02},
                5.2, 0.005, 0.012, 30.0,
                Math.min(0.25, 0.05 / seconds), Math.min(0.35, 0.12 / seconds),
                0.04, level);
    }
}
