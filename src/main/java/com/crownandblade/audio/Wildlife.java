package com.crownandblade.audio;

import com.crownandblade.core.GameClock;
import java.util.Random;

/**
 * The voices that belong to a kind of country: gulls on a shore, a cuckoo and
 * a woodpecker in a wood, a lark over the fields, an eagle and a rattle of
 * stones up on the heights, ducks and a bittern in a fen, a stag in autumn.
 *
 * Each is heard only where its country is in view, in its own season and
 * hour, from the side of the screen where that country lies. They are not
 * creatures of the world, only what the ear expects of the place; the sheep,
 * the wolves and the crows that are there sound for themselves.
 */
final class Wildlife {

    /** The kinds of country a view is made of; see {@link #place}. */
    static final int WOOD = 0, PINE = 1, OPEN = 2, HEIGHT = 3, SHORE = 4, FEN = 5, KINDS = 6;

    /** The least time between any two of them, so that they never crowd. */
    private static final float APART = 1.6f;

    private enum Voice {
        CUCKOO(Sfx.Cue.CUCKOO, WOOD, 11f, 26f),
        WOODPECKER(Sfx.Cue.WOODPECKER, WOOD, 12f, 30f),
        LARK(Sfx.Cue.LARK, OPEN, 13f, 28f),
        GULL(Sfx.Cue.GULL, SHORE, 5f, 14f),
        EAGLE(Sfx.Cue.EAGLE, HEIGHT, 15f, 34f),
        RAVEN(Sfx.Cue.RAVEN, PINE, 14f, 34f),
        SCREE(Sfx.Cue.SCREE, HEIGHT, 20f, 46f),
        DUCK(Sfx.Cue.DUCK, FEN, 9f, 22f),
        BITTERN(Sfx.Cue.BITTERN, FEN, 13f, 28f),
        STAG(Sfx.Cue.STAG, WOOD, 18f, 40f),
        CREAK(Sfx.Cue.BOUGH, PINE, 10f, 26f);

        final Sfx.Cue cue;
        final int kind;
        final float least, most;

        Voice(Sfx.Cue cue, int kind, float least, float most) {
            this.cue = cue;
            this.kind = kind;
            this.least = least;
            this.most = most;
        }
    }

    private final float[] share = new float[KINDS], side = new float[KINDS];
    private final float[] wait = new float[Voice.values().length];
    private final Random rng;
    private float hush;

    Wildlife(Random rng) {
        this.rng = rng;
        for (Voice v : Voice.values()) {
            // Not all at once on the first day.
            wait[v.ordinal()] = v.least * (0.3f + rng.nextFloat());
        }
    }

    /** How much of a kind of country the view takes in, 0..1, and which side of it. */
    void place(int kind, float amount, float pan) {
        share[kind] = Math.max(0f, Math.min(1f, amount));
        side[kind] = Math.max(-1f, Math.min(1f, pan));
    }

    float share(int kind) {
        return share[kind];
    }

    /** What is to be heard now, as {cue, gain, pan}, or null. */
    float[] next(float seconds, GameClock.Season season, float night, float dawn, boolean rain, boolean snow,
                 float wind, float battle) {
        hush -= seconds;
        float[] out = null;
        for (Voice v : Voice.values()) {
            float likes = Math.min(1f, share[v.kind] * 1.6f) * mood(v, season, night, dawn, rain, snow, wind);
            // Beasts and birds make off from a fight.
            likes *= 1f - 0.85f * Math.min(1f, battle * 1.5f);
            if (likes < 0.06f) {
                continue;
            }
            int i = v.ordinal();
            wait[i] -= seconds * (0.35f + 0.65f * likes);
            if (wait[i] > 0f || hush > 0f || out != null) {
                continue;
            }
            wait[i] = v.least + (v.most - v.least) * rng.nextFloat();
            hush = APART;
            // From about where that country lies, near or a good way off.
            float pan = side[v.kind] * 0.6f + (rng.nextFloat() * 2f - 1f) * 0.45f;
            out = new float[]{v.cue.ordinal(), (0.35f + 0.65f * rng.nextFloat()) * (0.4f + 0.6f * likes), pan};
        }
        return out;
    }

    /** How much each has a mind to be heard, by season, hour and weather. */
    private static float mood(Voice v, GameClock.Season season, float night, float dawn, boolean rain, boolean snow,
                              float wind) {
        boolean spring = season == GameClock.Season.SPRING, summer = season == GameClock.Season.SUMMER;
        boolean autumn = season == GameClock.Season.AUTUMN, winter = season == GameClock.Season.WINTER;
        float day = 1f - night, fair = rain || snow ? 0f : 1f;
        switch (v) {
            case CUCKOO:
                return fair * day * (spring ? 1f : summer ? 0.35f : 0f);
            case WOODPECKER:
                return fair * day * (spring ? 1f : winter ? 0.45f : 0.3f);
            case LARK:
                return fair * Math.max(day * (spring ? 1f : summer ? 0.6f : 0f), spring || summer ? dawn : 0f);
            case GULL:
                return Math.max(0.1f, day) * (snow ? 0.3f : 1f);
            case EAGLE:
                return fair * day * (winter ? 0.4f : 1f);
            case RAVEN:
                return day * (rain ? 0.4f : winter ? 1f : 0.6f);
            case SCREE:
                return snow ? 0.2f : 0.6f + (rain ? 0.4f : 0f);
            case DUCK:
                return winter ? 0.2f : 0.3f + 0.7f * day;
            case BITTERN:
                return spring || summer ? Math.max(dawn, Math.max(0.15f, night) * fair) : 0f;
            case STAG:
                return autumn ? 0.45f + 0.55f * Math.max(night, dawn) : 0f;
            case CREAK:
            default:
                return Math.max(0f, Math.min(1f, (wind - 0.25f) * 1.8f)) + (snow ? 0.4f : 0f);
        }
    }
}
