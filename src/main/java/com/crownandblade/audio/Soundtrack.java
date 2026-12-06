package com.crownandblade.audio;

import com.crownandblade.core.Config;
import com.jme3.app.Application;
import com.jme3.app.state.BaseAppState;
import com.jme3.audio.AudioNode;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Plays the score and crossfades between scenes.
 *
 * Tracks are rendered on a background thread at start-up, title first, so
 * no screen waits for its music. A scene asks for a mood - title, map or
 * battle - and the old music fades out while the new fades in; nothing ever
 * cuts. In battle the war layer rides on top of the field layer, its level
 * following how hard the fighting is.
 */
public final class Soundtrack extends BaseAppState {

    public enum Mood { SILENT, TITLE, MAP, BATTLE }

    private static final float FADE_SECONDS = 2.2f;

    private static Soundtrack instance;

    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "score");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });
    private final Map<Music.Track, Future<float[]>> rendered = new EnumMap<>(Music.Track.class);
    private final Map<Music.Track, AudioNode> nodes = new EnumMap<>(Music.Track.class);
    private final Map<Music.Track, Float> levels = new EnumMap<>(Music.Track.class);

    private Mood mood = Mood.SILENT;
    /** The field music of the season the battle is in. */
    private Music.Track field = Music.Track.FIELD;
    private final long seed = System.nanoTime();
    private float intensity, shownIntensity;
    private static float musicVolume = 0.6f;

    public Soundtrack() {
        instance = this;
        for (Music.Track t : new Music.Track[]{Music.Track.TITLE, Music.Track.MAP,
            Music.Track.FIELD, Music.Track.WAR, Music.Track.FRAY,
            Music.Track.MAP_DRUMS, Music.Track.MAP_LUTE, Music.Track.MAP_HORNS, Music.Track.TRIUMPH,
            Music.Track.LAMENT}) {
            rendered.put(t, worker.submit(() -> Music.render(t, seed)));
        }
        musicVolume = Float.parseFloat(Config.get(KEY, "0.6"));
    }

    /** Config key of the music volume. */
    public static final String KEY = "musicVolume";

    public static float volume() {
        return musicVolume;
    }

    public static void setVolume(float v) {
        musicVolume = Math.max(0f, Math.min(1f, v));
        Config.set(KEY, Float.toString(musicVolume));
    }

    /** The music a scene wants; switching fades rather than cuts. */
    public static void play(Mood next) {
        if (instance != null) {
            instance.mood = next;
            if (next != Mood.BATTLE) {
                instance.intensity = 0f;
            }
        }
    }

    /**
     * The season in the region: each has its own field music, all at the
     * war layer's tempo and length so the drums still fall in step. A new
     * season crossfades; its music is composed the first time it is needed.
     */
    public static void setSeason(com.crownandblade.core.GameClock.Season season) {
        if (instance == null) {
            return;
        }
        Music.Track want;
        switch (season) {
            case SPRING:
                want = Music.Track.SPRING;
                break;
            case AUTUMN:
                want = Music.Track.AUTUMN;
                break;
            case WINTER:
                want = Music.Track.WINTER;
                break;
            case SUMMER:
            default:
                want = Music.Track.FIELD;
                break;
        }
        if (want != instance.field) {
            instance.field = want;
            instance.compose(want);
        }
    }

    /** Starts composing a track on the background thread if it is not yet. */
    private void compose(Music.Track t) {
        if (!rendered.containsKey(t)) {
            final long s = seed;
            rendered.put(t, worker.submit(() -> Music.render(t, s)));
        }
    }

    /** Regions won so far; the map theme gains a voice at each of these. */
    private static final int[] MAP_LAYER_AT = {2, 6, 15};

    private int conquered;

    /**
     * How far the campaign has gone, in regions won: the map theme starts
     * alone, a harp and a tune over a drone, and gains a drum, then a lute,
     * then horns as the land falls to the player.
     */
    public static void setProgress(int regionsWon) {
        if (instance != null) {
            instance.conquered = Math.max(0, regionsWon);
        }
    }

    /** Seconds until the triumph phrase starts; negative when none is due. */
    private float triumphIn = -1f;
    /** Seconds the triumph phrase still plays; the field music is lowered under it. */
    private float triumphLeft;
    private AudioNode triumph;

    /**
     * A village taken by the player: on the next bar line of the field
     * music, four bright bars in the major colour play over it while it
     * steps back, then it comes up again in its own season.
     */
    public static void triumph() {
        phrase(Music.Track.TRIUMPH);
    }

    /**
     * A village of the player's lost: the dark counterpart of
     * {@link #triumph}, in the minor, on the next bar line.
     */
    public static void lament() {
        phrase(Music.Track.LAMENT);
    }

    /** The phrase due or playing: TRIUMPH or LAMENT. */
    private Music.Track phraseTrack = Music.Track.TRIUMPH;

    private static void phrase(Music.Track track) {
        Soundtrack s = instance;
        if (s == null || s.mood != Mood.BATTLE || s.triumphIn >= 0f || s.triumphLeft > 0f) {
            return;
        }
        s.phraseTrack = track;
        double bar = 4 * 60.0 / Music.Track.TRIUMPH.bpm;
        AudioNode under = s.nodes.get(s.field);
        double t = under == null ? 0.0 : under.getPlaybackTime();
        double wait = bar - (t % bar);
        // Too close to the bar line to make room for it: the one after.
        s.triumphIn = (float) (wait < 0.8 ? wait + bar : wait);
    }

    private void updateTriumph(float tpf) {
        if (triumphIn >= 0f) {
            triumphIn -= tpf;
            if (triumphIn < 0f) {
                triumphIn = -1f;
                Future<float[]> f = rendered.get(phraseTrack);
                if (f != null && f.isDone()) {
                    try {
                        triumph = Synth.node(f.get(), false);
                        triumph.setVolume(Sfx.isMuted() ? 0f : musicVolume);
                        triumph.play();
                        triumphLeft = (float) phraseTrack.seconds() + 1.5f;
                    } catch (Exception e) {
                        triumph = null;
                    }
                }
            }
        }
        if (triumphLeft > 0f) {
            triumphLeft -= tpf;
            if (triumphLeft <= 0f && triumph != null) {
                triumph.stop();
                triumph = null;
            }
        }
    }

    /**
     * How far the field and war music step back for the triumph phrase,
     * 1 = not at all. Far enough that their minor third does not rub against
     * the phrase's major one.
     */
    private float triumphDuck() {
        // Begins a moment before the phrase so the room is made in time.
        return (triumphIn >= 0f && triumphIn < 1.2f) || triumphLeft > 0f ? 0.18f : 1f;
    }

    /** How much fighting there is, 0..1; drives the war layer. */
    public static void setIntensity(float value) {
        if (instance != null) {
            instance.intensity = Math.max(0f, Math.min(1f, value));
        }
    }

    @Override
    protected void initialize(Application app) {
    }

    @Override
    protected void cleanup(Application app) {
        for (AudioNode n : nodes.values()) {
            n.stop();
        }
        nodes.clear();
        worker.shutdownNow();
    }

    @Override
    protected void onEnable() {
    }

    @Override
    protected void onDisable() {
    }

    @Override
    public void update(float tpf) {
        shownIntensity += (intensity - shownIntensity) * Math.min(1f, tpf * 0.6f);
        updateTriumph(tpf);
        float master = Sfx.isMuted() ? 0f : musicVolume;
        float step = tpf / FADE_SECONDS;
        for (Music.Track t : Music.Track.values()) {
            float target = target(t);
            float level = levels.getOrDefault(t, 0f);
            level = target > level ? Math.min(target, level + step) : Math.max(target, level - step);
            levels.put(t, level);
            AudioNode node = nodes.get(t);
            if (level > 0.001f && node == null) {
                node = load(t);
                if (node == null) {
                    // Not rendered yet: try again next frame from silence.
                    levels.put(t, 0f);
                    continue;
                }
                // The war layer starts in step with the field layer, so the
                // drums fall on the same beats the lute is playing.
                if (t.overMap()) {
                    // The map's layers in step with the map theme.
                    AudioNode under = nodes.get(Music.Track.MAP);
                    if (under == null) {
                        levels.put(t, 0f);
                        nodes.remove(t);
                        continue;
                    }
                    node.setTimeOffset(under.getPlaybackTime());
                }
                if (t == Music.Track.WAR || t == Music.Track.FRAY) {
                    AudioNode under = nodes.get(field);
                    if (under != null) {
                        node.setTimeOffset(under.getPlaybackTime());
                    }
                }
                node.play();
            }
            if (node != null) {
                node.setVolume(level * master);
                // Stopped only when it has faded fully and is not the field
                // layer under a battle that may need it back in a moment.
                if (level <= 0.001f && target == 0f && (mood != Mood.BATTLE || isField(t))) {
                    node.stop();
                    nodes.remove(t);
                }
            }
        }
    }

    private float target(Music.Track t) {
        if (t.phrase()) {
            // Played by hand, once; never faded in as a bed.
            return 0f;
        }
        switch (mood) {
            case TITLE:
                return t == Music.Track.TITLE ? 1f : 0f;
            case MAP:
                if (t == Music.Track.MAP) {
                    // Making room as the voices come in: all four together
                    // stay just under full scale.
                    int voices = 0;
                    for (int at : MAP_LAYER_AT) {
                        voices += conquered >= at ? 1 : 0;
                    }
                    return 1f - 0.05f * voices;
                }
                if (t == Music.Track.MAP_DRUMS) {
                    return conquered >= MAP_LAYER_AT[0] ? 0.7f : 0f;
                }
                if (t == Music.Track.MAP_LUTE) {
                    return conquered >= MAP_LAYER_AT[1] ? 0.7f : 0f;
                }
                if (t == Music.Track.MAP_HORNS) {
                    return conquered >= MAP_LAYER_AT[2] ? 0.65f : 0f;
                }
                return 0f;
            case BATTLE:
                if (t == field) {
                    return (1f - 0.45f * shownIntensity) * triumphDuck();
                }
                if (t == Music.Track.WAR) {
                    // Never fully off once fighting has started: the drums
                    // stay faintly under the field music for a while.
                    return shownIntensity < 0.03f ? 0f : (0.15f + 0.85f * shownIntensity) * triumphDuck();
                }
                if (t == Music.Track.FRAY) {
                    // The great drums come in only when the fighting is
                    // fierce, and swell to full in the thick of it.
                    float k = Math.max(0f, Math.min(1f, (shownIntensity - 0.45f) / 0.4f));
                    return k * k * (3f - 2f * k);
                }
                return 0f;
            default:
                return 0f;
        }
    }

    private static boolean isField(Music.Track t) {
        return t == Music.Track.FIELD || t == Music.Track.SPRING || t == Music.Track.AUTUMN
                || t == Music.Track.WINTER;
    }

    private AudioNode load(Music.Track t) {
        Future<float[]> f = rendered.get(t);
        if (f == null || !f.isDone()) {
            return null;
        }
        try {
            AudioNode node = Synth.node(f.get(), true);
            node.setVolume(0f);
            nodes.put(t, node);
            return node;
        } catch (Exception e) {
            rendered.remove(t);
            return null;
        }
    }
}
