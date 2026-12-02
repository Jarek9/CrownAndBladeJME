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
    private float gustTime;

    /**
     * Silences and releases the weather loops. Must be called when leaving a
     * battle: a looping node outlives the scene that started it, which is
     * why the rain kept falling over the main menu.
     */
    public void stop() {
        if (rainLoop != null) {
            rainLoop.stop();
            windLoop.stop();
            rainLoop = null;
            windLoop = null;
        }
        rainLevel = 0f;
        windLevel = 0f;
    }

    public void update(float tpf, Fauna fauna, GameClock.Season season, Weather weather) {
        updateWeatherLoops(weather);

        // The spell itself already fades, but the level has to fade too and
        // more slowly, or the last drops stop mid-hiss. Weather trails off.
        float step = Math.min(1f, tpf * 0.35f);
        rainLevel += (rainTarget - rainLevel) * step;
        windLevel += (windTarget - windLevel) * step;
        if (rainLoop != null) {
            // Gusts: two slow, unrelated swells, so neither loop ever settles
            // into the flat drone that made the weather tiring to listen to.
            gustTime += tpf;
            float gust = 0.70f + 0.20f * (float) Math.sin(gustTime * 0.37)
                    + 0.10f * (float) Math.sin(gustTime * 1.13 + 1.7);
            float master = Sfx.volume();
            rainLoop.setVolume(rainLevel * master * (0.85f + 0.15f * gust));
            windLoop.setVolume(windLevel * master * gust);
            windLoop.setPitch(0.85f + 0.25f * gust);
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
        rainTarget = (on && rain) ? weather.intensity() * 0.07f : 0f;
        windTarget = (on && snow) ? weather.intensity() * 0.09f : 0f;
    }

    /**
     * Rain: a soft, band-limited hiss under a patter of separate drops. The
     * patter is what the ear follows; without it rain is just static.
     */
    private static float[] rainSamples() {
        java.util.Random r = new java.util.Random(17);
        float[] hiss = Synth.buffer(9.0);
        Synth.tone(hiss, 0, 9.0, 1, 1.0, Synth.Wave.NOISE, 0.001, 90.0);
        Synth.lowPass(hiss, 3200);
        float[] rumble = hiss.clone();
        Synth.lowPass(rumble, 350);
        for (int i = 0; i < hiss.length; i++) {
            hiss[i] = (hiss[i] - rumble[i]) * 0.55f;
        }
        for (int i = 0; i < 420; i++) {
            double at = r.nextDouble() * 8.9;
            double f = 1800 + r.nextDouble() * 2600;
            Synth.tone(hiss, at, 0.03, f, 0.10 + r.nextDouble() * 0.12, Synth.Wave.SINE, 0.0005, 0.006);
        }
        Synth.fadeEnds(hiss, 0.25);
        Synth.normalize(hiss, 0.6f);
        return hiss;
    }

    /** Wind: low noise whose colour wanders, never a steady roar. */
    private static float[] windSamples() {
        float[] out = Synth.buffer(12.0);
        Synth.tone(out, 0, 12.0, 1, 1.0, Synth.Wave.NOISE, 0.001, 120.0);
        float[] dark = out.clone();
        Synth.lowPass(dark, 260);
        Synth.lowPass(out, 900);
        for (int i = 0; i < out.length; i++) {
            double t = i / (double) Synth.RATE;
            double mix = 0.5 + 0.5 * Math.sin(t * 0.52) * Math.sin(t * 0.19 + 0.8);
            double env = 0.45 + 0.35 * Math.sin(t * 0.31 + 0.4) + 0.20 * Math.sin(t * 0.83);
            out[i] = (float) ((out[i] * mix + dark[i] * (1 - mix) * 1.6) * env);
        }
        Synth.fadeEnds(out, 0.4);
        Synth.normalize(out, 0.6f);
        return out;
    }
}
