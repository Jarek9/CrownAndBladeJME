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
 * cuts. In a region what is heard is up to {@link Score}.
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
    private float intensity, threat, night;
    private final Score score = new Score(new java.util.Random());
    /** Tracks made ready to play, kept so that each is only turned into a buffer once. */
    private final Map<Music.Track, AudioNode> made = new EnumMap<>(Music.Track.class);
    /** How often each has been composed; every time it differs round the same tune. */
    private final Map<Music.Track, Integer> takes = new EnumMap<>(Music.Track.class);
    private boolean rested;
    private static float musicVolume = 0.6f;
    /** How far the music stands back for some other that is played in the world, 0..1; and how far it is asked to. */
    private static float way, wayAsked;

    /** Asks the music to stand back, for this frame, before players who are heard as near as this, 0..1. */
    public static void giveWay(float near) {
        wayAsked = Math.max(wayAsked, Math.max(0f, Math.min(1f, near * 1.6f)));
    }

    public Soundtrack() {
        instance = this;
        for (Music.Track t : new Music.Track[]{Music.Track.TITLE, Music.Track.MAP,
            Music.Track.FIELD, Music.Track.WAR, Music.Track.FRAY,
            Music.Track.MAP_DRUMS, Music.Track.MAP_LUTE, Music.Track.MAP_HORNS, Music.Track.TRIUMPH,
            Music.Track.LAMENT, Music.Track.TENSION, Music.Track.NIGHT}) {
            compose(t);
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
                instance.intensity = instance.threat = 0f;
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
            instance.compose(want);
            // The old season plays on until the new one has been composed.
            if (instance.isReady(want) || !instance.regionSounds()) {
                instance.field = want;
            }
        }
    }

    private boolean isReady(Music.Track t) {
        Future<float[]> f = rendered.get(t);
        return made.containsKey(t) || (f != null && f.isDone());
    }

    private boolean regionSounds() {
        for (Music.Track t : nodes.keySet()) {
            if (inRegion(t)) {
                return true;
            }
        }
        return false;
    }

    /** Starts composing a track on the background thread if it is not yet. */
    private void compose(Music.Track t) {
        if (!rendered.containsKey(t) && !made.containsKey(t)) {
            final long s = seed;
            final int take = takes.merge(t, 1, Integer::sum) - 1;
            rendered.put(t, worker.submit(() -> Music.render(t, s, take)));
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
    /** Seconds the last note of a phrase rings on. */
    private static final float PHRASE_TAIL = 2.5f;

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
        double wait = bar - (s.clock() % bar);
        // Too close to the bar line to make room for it: the one after.
        s.triumphIn = (float) (wait < 0.8 ? wait + bar : wait);
    }

    private void updateTriumph(float tpf) {
        if (triumphIn >= 0f) {
            triumphIn -= tpf;
            if (triumphIn < 0f) {
                triumphIn = -1f;
                triumph = make(phraseTrack);
                if (triumph != null) {
                    triumph.setTimeOffset(0f);
                    triumph.setVolume(Sfx.isMuted() ? 0f : musicVolume);
                    triumph.play();
                    triumphLeft = (float) phraseTrack.seconds() + PHRASE_TAIL;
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
        // Begins a moment before the phrase so the room is made in time, and
        // ends on its last beats: the music comes up as the last note dies.
        return (triumphIn >= 0f && triumphIn < 1.2f) || triumphLeft > PHRASE_TAIL + 1f ? 0.18f : 1f;
    }

    /** How much fighting there is, 0..1; drives the war layer. */
    public static void setIntensity(float value) {
        if (instance != null) {
            instance.intensity = Math.max(0f, Math.min(1f, value));
        }
    }

    /** How near an enemy is who has not struck yet, 0..1; brings the unease in under the music. */
    public static void setThreat(float value) {
        if (instance != null) {
            instance.threat = Math.max(0f, Math.min(1f, value));
        }
    }

    /** 0 day .. 1 night: after dark the season's music gives way to the night's. */
    public static void setNight(float value) {
        if (instance != null) {
            instance.night = Math.max(0f, Math.min(1f, value));
        }
    }

    /** How far into the loop the region's music is, in seconds; all of its layers run together. */
    private double clock() {
        for (Music.Track t : nodes.keySet()) {
            if (inRegion(t)) {
                return nodes.get(t).getPlaybackTime();
            }
        }
        return 0.0;
    }

    private static boolean inRegion(Music.Track t) {
        return isField(t) || t == Music.Track.NIGHT || t == Music.Track.TENSION || t == Music.Track.WAR
                || t == Music.Track.FRAY;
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
        made.clear();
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
        updateTriumph(tpf);
        if (mood == Mood.BATTLE) {
            double bar = 4 * 60.0 / Music.Track.WAR.bpm, at = clock();
            score.update(tpf, field, intensity, threat, night, triumphDuck(), nodes.isEmpty() ? 0 : bar - at % bar,
                    Music.Track.WAR.seconds() - at);
            if (score.resting() && !rested) {
                recompose = score.bed(field);
            }
            rested = score.resting();
        } else {
            // Left the region: what was heard of it fades with the change of mood.
            score.silence();
            rested = false;
        }
        // Whoever asks for it must go on asking: a frame without, and it comes back.
        way += (wayAsked - way) * Math.min(1f, tpf * 1.5f);
        wayAsked = 0f;
        float master = Sfx.isMuted() ? 0f : musicVolume * (1f - 0.88f * way);
        float step = tpf / FADE_SECONDS;
        for (Music.Track t : Music.Track.values()) {
            float target = target(t);
            float level = levels.getOrDefault(t, 0f);
            boolean scored = mood == Mood.BATTLE && inRegion(t);
            // The score has its own fades; only what a change of scene leaves behind is faded here.
            level = scored && Math.abs(target - level) < 0.12f ? target
                    : target > level ? Math.min(target, level + step) : Math.max(target, level - step);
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
                if (inRegion(t)) {
                    // Whatever is playing already keeps the time for it.
                    node.setTimeOffset((float) clock());
                }
                nodes.put(t, node);
                node.play();
            }
            if (node != null) {
                node.setVolume(level * master);
                if (level <= 0.001f && target == 0f) {
                    node.stop();
                    nodes.remove(t);
                    if (t == recompose) {
                        // It has a rest: when it comes back, it is with something new.
                        recompose = null;
                        made.remove(t);
                        compose(t);
                    }
                }
            }
        }
    }

    /** The track to be composed afresh as soon as it has fallen silent. */
    private Music.Track recompose;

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
                return inRegion(t) ? score.level(t) : 0f;
            default:
                return 0f;
        }
    }

    private static boolean isField(Music.Track t) {
        return t == Music.Track.FIELD || t == Music.Track.SPRING || t == Music.Track.AUTUMN
                || t == Music.Track.WINTER;
    }

    /** A track ready to play from its beginning, or null while it is still being composed. */
    private AudioNode load(Music.Track t) {
        AudioNode node = make(t);
        if (node != null) {
            node.setVolume(0f);
            node.setTimeOffset(0f);
        }
        return node;
    }

    private AudioNode make(Music.Track t) {
        AudioNode had = made.get(t);
        if (had != null) {
            return had;
        }
        Future<float[]> f = rendered.get(t);
        if (f == null) {
            compose(t);
            return null;
        }
        if (!f.isDone()) {
            return null;
        }
        // The samples are in the node from here on; they need not be kept twice.
        rendered.remove(t);
        try {
            AudioNode node = Synth.node(f.get(), !t.phrase());
            made.put(t, node);
            return node;
        } catch (Exception e) {
            return null;
        }
    }
}
