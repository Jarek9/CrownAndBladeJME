package com.crownandblade.audio;

import java.util.EnumMap;
import java.util.Map;
import java.util.Random;

/**
 * What of the music is heard in a region, and how loud: worked out apart
 * from the playing of it, so that it can be followed without a sound card.
 *
 * Peace, unease and war pass into one another. An enemy drawing near brings
 * a pulse in under the season's music; the first blows bring the drums, on
 * the next bar line and quickly; and when it is over they go slowly, not all
 * at once. After dark the season's music gives way to the night's. And left
 * in peace the music stops for a while after two rounds, and comes back with
 * the same tune in other company.
 */
final class Score {

    /** Seconds of peaceful music before a rest, and how long that is. */
    private static final float REST_AFTER = 150f, REST_LEAST = 35f, REST_MORE = 25f;
    /** Seconds for a full fade of each kind of layer. */
    private static final float SEASON_FADE = 5f, DRUMS_IN = 0.7f, DRUMS_OUT = 3.5f, UNEASE_FADE = 2.5f;

    private final Map<Music.Track, Float> levels = new EnumMap<>(Music.Track.class);
    private final Random rng;
    /** How far each season's music or the night's has come in, 0..1, and how far all of it steps back. */
    private final Map<Music.Track, Float> present = new EnumMap<>(Music.Track.class);
    private float under = 1f;
    private Music.Track heard;
    private float fight, unease, played, rest;
    private boolean dark, resting;

    Score(Random rng) {
        this.rng = rng;
    }

    float level(Music.Track t) {
        return levels.getOrDefault(t, 0f);
    }

    /** Silent of its own accord, not because of anything in the game. */
    boolean resting() {
        return resting;
    }

    /** The bed that is playing or ought to be: the season's, or the night's. */
    Music.Track bed(Music.Track season) {
        return dark ? Music.Track.NIGHT : season;
    }

    void silence() {
        levels.clear();
        present.clear();
        under = 1f;
        heard = null;
        fight = unease = played = rest = 0f;
        resting = false;
    }

    /**
     * @param fighting 0..1, how much there is
     * @param threat   0..1, how near an enemy is
     * @param night    0 day .. 1 night
     * @param duck     how far everything steps back for a phrase, 1 not at all
     * @param toBar    seconds to the next bar line
     * @param toEnd    seconds to the end of the loop
     */
    void update(float tpf, Music.Track season, float fighting, float threat, float night, float duck, double toBar,
                double toEnd) {
        fight += (fighting - fight) * Math.min(1f, tpf * (fighting > fight ? 1.4f : 0.30f));
        float uneasy = threat * Math.max(0f, 1f - 2.2f * fight);
        unease += (uneasy - unease) * Math.min(1f, tpf * (uneasy > unease ? 0.7f : 0.25f));
        dark = dark ? night > 0.35f : night > 0.65f;

        boolean calm = fight < 0.03f && unease < 0.06f && duck > 0.99f;
        if (resting) {
            rest -= tpf;
            if (rest <= 0f || !calm) {
                resting = false;
                played = 0f;
            }
        } else {
            played = calm ? played + tpf : Math.min(played, REST_AFTER * 0.5f);
            // It ends where the piece does, never in the middle of the tune.
            if (played > REST_AFTER && toEnd < SEASON_FADE) {
                resting = true;
                rest = SEASON_FADE + REST_LEAST + REST_MORE * rng.nextFloat();
            }
        }
        float back = (1f - 0.45f * fight - 0.28f * unease) * duck;
        under = back > under ? Math.min(back, under + tpf / 1.6f) : Math.max(back, under - tpf / 1.6f);
        Music.Track bed = bed(season);
        if (bed != heard) {
            // What has only just come in is heard through before any rest.
            played = Math.min(played, REST_AFTER * 0.4f);
            heard = bed;
        }
        boolean onBar = toBar < Math.max(0.05, tpf * 1.5);
        for (Music.Track t : Music.Track.values()) {
            float want = 0f, in = SEASON_FADE, out = SEASON_FADE;
            boolean waits = false;
            if (t == bed || present.getOrDefault(t, 0f) > 0f) {
                // Equal power: one goes as the other comes, with no hollow between them.
                float p = present.getOrDefault(t, 0f), step = tpf / (calm ? SEASON_FADE : 1.6f);
                p = t == bed && !resting ? Math.min(1f, p + step) : Math.max(0f, p - step);
                present.put(t, p);
                levels.put(t, p <= 0f ? 0f : (float) Math.sin(p * Math.PI / 2) * under);
                continue;
            } else if (t == Music.Track.TENSION) {
                want = unease < 0.06f ? 0f : 0.9f * unease * duck;
                in = out = UNEASE_FADE;
            } else if (t == Music.Track.WAR) {
                want = fight < 0.03f ? 0f : (0.15f + 0.85f * fight) * duck;
                in = DRUMS_IN;
                out = duck < 1f ? 1f : DRUMS_OUT;
                waits = true;
            } else if (t == Music.Track.FRAY) {
                float k = Math.max(0f, Math.min(1f, (fight - 0.45f) / 0.4f));
                want = k * k * (3f - 2f * k) * duck;
                in = DRUMS_IN;
                out = DRUMS_OUT;
                waits = true;
            }
            float now = level(t);
            if (waits && now <= 0f && want > 0f && !onBar) {
                // Drums strike up on a bar line or not at all.
                continue;
            }
            levels.put(t, want > now ? Math.min(want, now + tpf / in) : Math.max(want, now - tpf / out));
        }
    }
}
