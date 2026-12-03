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
    private float intensity, shownIntensity;
    private static float musicVolume = 0.6f;

    public Soundtrack() {
        instance = this;
        long seed = System.nanoTime();
        for (Music.Track t : new Music.Track[]{Music.Track.TITLE, Music.Track.MAP,
            Music.Track.FIELD, Music.Track.WAR}) {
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
                if (t == Music.Track.WAR) {
                    AudioNode field = nodes.get(Music.Track.FIELD);
                    if (field != null) {
                        node.setTimeOffset(field.getPlaybackTime());
                    }
                }
                node.play();
            }
            if (node != null) {
                node.setVolume(level * master);
                // Stopped only when it has faded fully and is not the field
                // layer under a battle that may need it back in a moment.
                if (level <= 0.001f && target == 0f && !(mood == Mood.BATTLE)) {
                    node.stop();
                    nodes.remove(t);
                }
            }
        }
    }

    private float target(Music.Track t) {
        switch (mood) {
            case TITLE:
                return t == Music.Track.TITLE ? 1f : 0f;
            case MAP:
                return t == Music.Track.MAP ? 1f : 0f;
            case BATTLE:
                if (t == Music.Track.FIELD) {
                    return 1f - 0.45f * shownIntensity;
                }
                if (t == Music.Track.WAR) {
                    // Never fully off once fighting has started: the drums
                    // stay faintly under the field music for a while.
                    return shownIntensity < 0.03f ? 0f : 0.15f + 0.85f * shownIntensity;
                }
                return 0f;
            default:
                return 0f;
        }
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
