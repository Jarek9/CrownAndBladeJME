package com.crownandblade.world;

import com.crownandblade.core.GameClock;
import java.util.Random;

/**
 * Rain and snow, as spells that come and go with the season.
 *
 * Two clocks again, for the same reason as the animals. Whether it is raining
 * is a fact about the world and is decided on the game day, so at speed forty
 * a week of rain passes in a few seconds. How fast the drops fall is a fact
 * about the picture and runs on real time - rain falling forty times faster
 * during fast-forward would read as static, not as weather.
 *
 * Particles live in a box that follows the camera rather than covering the
 * region. A map-wide downpour would be a hundred thousand quads to draw an
 * effect the player only ever sees a few metres of.
 */
public final class Weather implements java.io.Serializable {
    private static final long serialVersionUID = 1L;


    public enum Kind { CLEAR, RAIN, SNOW }

    /** Particles in flight; the box is small, so this is enough to fill it. */
    public static final int PARTICLES = 520;

    /** Half-extent of the box that follows the camera, in world units. */
    public static final float BOX = 90f;
    public static final float TOP = 60f;

    private final Random rng = new Random();

    private final float[] x = new float[PARTICLES];
    private final float[] y = new float[PARTICLES];
    private final float[] z = new float[PARTICLES];

    private Kind kind = Kind.CLEAR;
    private float intensity;
    private float target;
    private double spellEndsDay = -1;
    private double lastPassDay = -1;

    public Weather() {
        for (int i = 0; i < PARTICLES; i++) {
            x[i] = rng.nextFloat() * BOX * 2f - BOX;
            y[i] = rng.nextFloat() * TOP;
            z[i] = rng.nextFloat() * BOX * 2f - BOX;
        }
    }

    public Kind kind() {
        return kind;
    }

    /** 0 when clear, 1 at the height of a downpour. */
    public float intensity() {
        return intensity;
    }

    public boolean isFalling() {
        return kind != Kind.CLEAR && intensity > 0.02f;
    }

    public float particleX(int i) {
        return x[i];
    }

    public float particleY(int i) {
        return y[i];
    }

    public float particleZ(int i) {
        return z[i];
    }

    /** Decides spells; once per game day. */
    /** How much wetter than usual the region is; set from its traits. */
    private transient float rainfall = 1f;

    public void setRainfall(float rainfall) {
        this.rainfall = rainfall;
    }

    public void simulate(double day, GameClock.Season season) {
        if (lastPassDay >= 0 && day - lastPassDay < 1.0) {
            return;
        }
        lastPassDay = day;

        if (day < spellEndsDay) {
            return;
        }
        if (kind != Kind.CLEAR) {
            kind = Kind.CLEAR;
            target = 0f;
            // A wet land gets shorter breaks between its rains.
            spellEndsDay = day + (2 + rng.nextInt(8)) / rainfall;
            return;
        }

        float chance;
        switch (season) {
            case SPRING:
                chance = 0.35f;
                break;
            case SUMMER:
                chance = 0.15f;
                break;
            case AUTUMN:
                chance = 0.40f;
                break;
            case WINTER:
            default:
                chance = 0.45f;
                break;
        }
        chance = Math.min(0.8f, chance * rainfall);
        if (rng.nextFloat() > chance) {
            spellEndsDay = day + 1 + rng.nextInt(3);
            return;
        }
        kind = season == GameClock.Season.WINTER ? Kind.SNOW : Kind.RAIN;
        target = 0.45f + rng.nextFloat() * 0.55f;
        spellEndsDay = day + 2 + rng.nextInt(5);
    }

    /**
     * Moves the drops. Real seconds, not game days.
     *
     * @param focusX,focusZ centre of the box, normally what the camera looks at
     */
    public void advance(float tpf, float focusX, float focusZ) {
        // Weather arrives and clears over about ten seconds rather than
        // snapping on, which is the difference between a storm and a switch.
        intensity += (target - intensity) * Math.min(1f, tpf * 0.12f);
        if (!isFalling()) {
            return;
        }

        boolean snow = kind == Kind.SNOW;
        float fall = (snow ? 9f : 62f) * (0.6f + intensity * 0.4f);
        float drift = snow ? 6f : 14f;

        for (int i = 0; i < PARTICLES; i++) {
            y[i] -= fall * tpf;
            x[i] += drift * tpf;
            if (snow) {
                // A flake wanders; a raindrop does not.
                z[i] += (float) Math.sin((y[i] + i) * 0.4f) * 3f * tpf;
            }

            if (y[i] < -4f) {
                y[i] = TOP;
                x[i] = focusX + rng.nextFloat() * BOX * 2f - BOX;
                z[i] = focusZ + rng.nextFloat() * BOX * 2f - BOX;
            }
            // Recycle anything the camera has left behind.
            if (Math.abs(x[i] - focusX) > BOX) {
                x[i] = focusX - Math.signum(x[i] - focusX) * BOX;
            }
            if (Math.abs(z[i] - focusZ) > BOX) {
                z[i] = focusZ - Math.signum(z[i] - focusZ) * BOX;
            }
        }
    }
}