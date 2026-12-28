package com.crownandblade.render;

import com.jme3.math.Vector3f;
import com.jme3.math.Vector4f;

/**
 * The light over the land as the hours pass.
 *
 * A game day is gone in eight seconds, and a sun that raced it would only
 * flicker. The light keeps an hour of its own instead, in real time: a long
 * day, a golden evening, a short moonlit night in which everything can still
 * be told apart, and a pale dawn. Nothing in the world goes by it; it is
 * scenery, like the wind.
 *
 * The picture as a whole is dimmed and tinted at the very end
 * (DioramaFilter), so whatever shines of itself has to be drawn that much
 * brighter to come out as bright as it is: {@link #blaze()}.
 */
public final class Daylight {

    /** Seconds of each part of the round. */
    private static final float DAY = 480f, DUSK = 100f, NIGHT = 110f, DAWN = 80f;
    private static final float ROUND = DAY + DUSK + NIGHT + DAWN;

    // In linear light: a quarter of it is seen as half as bright.
    private static final Vector3f NOON = new Vector3f(1f, 1f, 1f);
    private static final Vector3f GOLD = new Vector3f(1.08f, 0.78f, 0.48f);
    private static final Vector3f BLUE = new Vector3f(0.42f, 0.45f, 0.70f);
    private static final Vector3f MOON = new Vector3f(0.18f, 0.24f, 0.46f);
    private static final Vector3f ROSE = new Vector3f(0.95f, 0.74f, 0.68f);

    /** Seconds into the round; it opens on the middle of a morning. */
    private float hour = DAY * 0.22f;
    private boolean shown = true;

    private final Vector3f light = new Vector3f(1f, 1f, 1f);
    private final Vector4f sun = new Vector4f(1f, 0f, 1f, 0f);
    private float night, lamps, dawn, haze;

    /** @param shown whether the picture is graded at all; if not it is noon, always */
    public void update(float tpf, boolean shown) {
        this.shown = shown;
        hour = (hour + Math.min(tpf, 0.1f)) % ROUND;
        set();
    }

    /** For tests: 0..1 through day, evening, night and dawn in turn. */
    public void jump(int part, float share) {
        float[] from = {0f, DAY, DAY + DUSK, DAY + DUSK + NIGHT}, length = {DAY, DUSK, NIGHT, DAWN};
        hour = from[part] + length[part] * share;
        set();
    }

    private void set() {
        night = 0f;
        lamps = 0f;
        dawn = 0f;
        haze = 0f;
        if (!shown) {
            light.set(NOON);
            sun.set(1f, 0f, 1f, 0f);
            return;
        }
        float t = hour;
        if (t < DAY) {
            float k = t / DAY;
            // The sun burns the morning mist off within the first hour.
            haze = 1f - ease(k / 0.13f);
            // From low in the morning, over the top, to low in the evening.
            float low = Math.abs(k - 0.45f) / 0.55f;
            light.set(NOON);
            if (k > 0.80f) {
                mix(NOON, GOLD, ease((k - 0.80f) / 0.20f) * 0.55f);
            } else if (k < 0.10f) {
                mix(ROSE, NOON, ease(k / 0.10f));
            }
            sun.set(0.85f + 0.85f * low * low, -0.32f + 0.72f * k, 1f, 0f);
            return;
        }
        t -= DAY;
        if (t < DUSK) {
            float k = t / DUSK;
            // Deeper gold, then the sun is gone and the blue hour comes.
            if (k < 0.45f) {
                float e = ease(k / 0.45f);
                light.interpolateLocal(NOON, GOLD, 0.55f + 0.45f * e);
            } else if (k < 0.72f) {
                mix(GOLD, BLUE, ease((k - 0.45f) / 0.27f));
            } else {
                mix(BLUE, MOON, ease((k - 0.72f) / 0.28f));
            }
            night = ease((k - 0.5f) / 0.5f);
            haze = 0.30f * ease((k - 0.6f) / 0.4f);
            lamps = ease((k - 0.30f) / 0.60f);
            sun.set(1.70f + 1.1f * Math.min(1f, k / 0.6f), 0.40f + 0.12f * k, 1f - ease((k - 0.35f) / 0.30f), 0f);
            return;
        }
        t -= DUSK;
        if (t < NIGHT) {
            float k = t / NIGHT;
            light.set(MOON);
            night = 1f;
            haze = 0.30f + 0.30f * k;
            // One after another they go to bed; a few sit up.
            lamps = 1f - 0.75f * ease((k - 0.25f) / 0.45f);
            // The moon crosses over, its shadows faint.
            sun.set(1.25f, -0.20f + 0.35f * k, 0.55f * ease(k / 0.15f) * ease((1f - k) / 0.15f), 0f);
            return;
        }
        t -= NIGHT;
        float k = t / DAWN;
        if (k < 0.45f) {
            mix(MOON, BLUE, ease(k / 0.45f));
        } else {
            mix(BLUE, ROSE, ease((k - 0.45f) / 0.55f));
        }
        night = 1f - ease(k / 0.6f);
        haze = 0.60f + 0.40f * ease(k / 0.5f);
        dawn = ease(k / 0.3f) * ease((1f - k) / 0.3f);
        // Up before the light to rake the hearth.
        lamps = 0.25f + 0.35f * ease(k / 0.35f) - 0.60f * ease((k - 0.5f) / 0.35f);
        lamps = Math.max(0f, lamps);
        sun.set(1.70f + 0.9f * (1f - k), -0.32f - 0.06f * (1f - k), ease((k - 0.35f) / 0.45f), 0f);
        // The first of the day begins where the dawn leaves off.
        sun.x = Math.min(sun.x, 0.85f + 0.85f * 0.6694f + 1.6f * (1f - k));
    }

    private void mix(Vector3f a, Vector3f b, float k) {
        light.interpolateLocal(a, b, k);
    }

    private static float ease(float x) {
        float k = Math.max(0f, Math.min(1f, x));
        return k * k * (3f - 2f * k);
    }

    /** What the finished picture is multiplied by. */
    public Vector3f light() {
        return light;
    }

    /** How much brighter a fire must be drawn to keep its own light. */
    public float blaze() {
        return 1f / Math.max(0.25f, Math.min(1f, light.x));
    }

    /**
     * How shadows fall: x how long, against the length they are painted; y
     * how far they are turned from it, in radians; z how dark, 0..1.
     *
     * @param overcast 0 a clear sky .. 1 heavy cloud, which dims them
     */
    public Vector4f sun(float overcast) {
        return new Vector4f(sun.x, sun.y, sun.z * (1f - 0.45f * overcast), 0f);
    }

    /** 0 by day .. 1 in the night. */
    public float night() {
        return night;
    }

    /** Share of the windows with a light behind them. */
    public float lamps() {
        return lamps;
    }

    /** 0 .. 1 .. 0 as the day breaks: the hour of the cock and the first birds. */
    public float dawn() {
        return dawn;
    }

    /** How much mist lies on the water by the hour alone: most at sunrise, none by day. */
    public float haze() {
        return haze;
    }
}
