package com.crownandblade.audio;

import com.crownandblade.core.GameClock;
import com.crownandblade.world.Fauna;
import com.crownandblade.world.Weather;
import com.jme3.audio.AudioNode;
import java.util.Random;

/**
 * Occasional sounds from the living region.
 *
 * Cues are scheduled from what is actually alive rather than played on a fixed
 * timer: a region grazed bare goes quiet, and winter with no birdsong is a
 * thing the player can hear before reading it off the clock. The intervals are
 * in real seconds, not game days - at speed forty a per-day schedule would turn
 * a pastoral scene into machine-gun fire.
 */
public final class Ambience {

    private final Random rng = new Random();

    private float bleatTimer;
    private float birdTimer;
    private float wingTimer;

    private AudioNode rainLoop;
    private AudioNode windLoop;
    private float rainTarget, windTarget;
    private float rainLevel, windLevel;

    public void update(float tpf, Fauna fauna, GameClock.Season season, Weather weather) {
        updateWeatherLoops(weather);

        // The spell itself already fades, but the level has to fade too and
        // more slowly, or the last drops stop mid-hiss. Weather trails off.
        float step = Math.min(1f, tpf * 0.35f);
        rainLevel += (rainTarget - rainLevel) * step;
        windLevel += (windTarget - windLevel) * step;
        if (rainLoop != null) {
            rainLoop.setVolume(rainLevel);
            windLoop.setVolume(windLevel);
        }
        if (fauna == null) {
            return;
        }

        bleatTimer -= tpf;
        if (bleatTimer <= 0f) {
            int sheep = fauna.sheepCount();
            if (sheep > 0) {
                Sfx.play(Sfx.Cue.BLEAT);
            }
            // Averages ten seconds: the interval is base plus a random base,
            // so base is two thirds of the target, and the flock size only
            // shortens it once the herd is genuinely large.
            float base = sheep > 0 ? Math.max(16.7f, 160f / sheep) : 30f;
            bleatTimer = base + rng.nextFloat() * base;
        }

        birdTimer -= tpf;
        if (birdTimer <= 0f) {
            // Songbirds fall silent from autumn on, not only in deep winter.
            if (season == GameClock.Season.SPRING || season == GameClock.Season.SUMMER) {
                Sfx.play(Sfx.Cue.CHIRP);
                birdTimer = 3.5f + rng.nextFloat() * 6f;
            } else {
                birdTimer = 14f + rng.nextFloat() * 10f;
            }
        }

        wingTimer -= tpf;
        if (wingTimer <= 0f) {
            Sfx.play(Sfx.Cue.WING);
            wingTimer = 11f + rng.nextFloat() * 14f;
        }
    }

    /**
     * Rain hisses, a blizzard howls. Both are continuous noise loops faded by
     * intensity rather than one-shot cues, because weather does not happen at
     * moments - it is either going on or it is not.
     */
    private void updateWeatherLoops(Weather weather) {
        if (weather == null) {
            return;
        }
        if (rainLoop == null) {
            rainLoop = Synth.node(rainSamples(), true);
            windLoop = Synth.node(windSamples(), true);
            rainLoop.setVolume(0f);
            windLoop.setVolume(0f);
            rainLoop.play();
            windLoop.play();
        }
        boolean rain = weather.kind() == Weather.Kind.RAIN;
        boolean snow = weather.kind() == Weather.Kind.SNOW;
        boolean on = !Sfx.isMuted();
        rainTarget = (on && rain) ? weather.intensity() * 0.16f : 0f;
        windTarget = (on && snow) ? weather.intensity() * 0.20f : 0f;
    }

    private static float[] rainSamples() {
        float[] out = Synth.buffer(4.0);
        Synth.tone(out, 0, 4.0, 1, 1.0, Synth.Wave.NOISE, 0.001, 40.0);
        // Bright hiss with the rumble taken out, then a slow swell so it does
        // not sit as a flat wall of static.
        Synth.lowPass(out, 7000);
        for (int i = 0; i < out.length; i++) {
            double t = i / (double) Synth.RATE;
            out[i] *= (float) (0.78 + 0.22 * Math.sin(t * 0.9));
        }
        Synth.normalize(out, 0.75f);
        return out;
    }

    private static float[] windSamples() {
        float[] out = Synth.buffer(6.0);
        Synth.tone(out, 0, 6.0, 1, 1.0, Synth.Wave.NOISE, 0.001, 60.0);
        Synth.lowPass(out, 620);
        for (int i = 0; i < out.length; i++) {
            double t = i / (double) Synth.RATE;
            out[i] *= (float) (0.55 + 0.45 * Math.sin(t * 0.55) * Math.sin(t * 0.21));
        }
        Synth.normalize(out, 0.8f);
        return out;
    }
}
