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
 * The drops themselves are not kept here any more: the graphics card works
 * them out from the time (see render.Precipitation). This class says only
 * whether it is raining or snowing, and how hard.
 */
public final class Weather implements java.io.Serializable {
    private static final long serialVersionUID = 1L;


    public enum Kind { CLEAR, RAIN, SNOW }

    private final Random rng = new Random();

    private Kind kind = Kind.CLEAR;
    private float intensity;
    private float target;
    private double spellEndsDay = -1;
    private double lastPassDay = -1;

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
     * Lets the weather arrive and clear. Real seconds, not game days.
     */
    public void advance(float tpf) {
        // Weather arrives and clears over about ten seconds rather than
        // snapping on, which is the difference between a storm and a switch.
        intensity += (target - intensity) * Math.min(1f, tpf * 0.12f);
    }
}
