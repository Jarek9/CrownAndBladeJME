package com.crownandblade.audio;

import com.jme3.audio.AudioNode;
import java.util.EnumMap;
import java.util.Map;
import java.util.Random;

/**
 * One-shot cues, synthesised once and reused.
 *
 * Each cue is built in several takes, and every play picks one at random and
 * nudges its pitch. Hearing the identical sample twenty times in a fight is
 * what makes game audio sound cheap - a machine gun of one sword - and a
 * handful of takes with a little drift is enough to stop the ear noticing.
 *
 * Callers pass how loud a cue should be where the listener is; distance and
 * view are theirs to judge, this class only plays.
 */
public final class Sfx {

    public enum Cue {
        HOVER, CLICK, TILE, BLEAT, CHIRP, WING, CHOP, SPLASH, CLASH, PUNCH, SHOT, DEATH, HORN,
        FANFARE, DIRGE, FIRE, TRADE, CHEER, COO, THUD, HAMMER, HOWL, CAW, BARK,
        /** A village taken: a short call of horns, shorter than the region's fanfare. */
        CAPTURE,
        /** A breath of wind: the mist lifting off land newly opened on the world map. */
        GUST,
        /** A village's bell struck in alarm: one stroke, bronze, ringing on. */
        BELL,
        /** A blow taken on a shield: lime boards and the rattle of the rim. */
        SHIELD,
        /** An arrow come down: the head going into turf or wood, the shaft quivering. */
        ARROW_HIT,
        /** A tree going over: the trunk cracks, the crown rushes through the air, the crash. */
        TREE_FALL,
        /** A bucket of water on a fire. */
        HISS,
        /** Thunder close by: a tearing crack, then the roll. */
        THUNDER,
        /** Thunder far off: only the roll. */
        THUNDER_FAR,
        /** An oar dipping, and its knock on the thole. */
        OAR,
        /** A blade getting through: a dull chop, and mail rings jumping. */
        WOUND,
        /** A hoe in the soil. */
        HOE,
        /** The smith's hammer on the anvil. */
        ANVIL,
        /** A flail on the threshing floor. */
        THRESH,
        /** A knife scraping hide or fish. */
        SCRAPE,
        /** A scythe through standing corn. */
        MOW,
        /** The bell on a pack mule's neck, one swing of it. */
        MULE_BELL,
        /** A lamb: higher and thinner than its dam. */
        LAMB,
        /** One bound of a running deer: hind feet, then fore, on turf. */
        HOOVES,
        /** The cock on the dunghill, at first light. */
        COCK,
        /** A tawny owl: one long note, a wait, and the quavering one after. */
        OWL,
        /** Two hooves of a trotting horse on turf, and the jingle of its bit. */
        TROT,
        /** A horse's whinny. */
        NEIGH,
        /** The night watch: two bits of hard wood struck together, three times. */
        CLAPPER,
        /** A spear shaft or a shield breaking. */
        SNAP,
        /** Shield and helmet falling to the ground. */
        CLATTER,
        /** A drop off a leaf into a puddle. */
        DRIP,
        /** Up into the saddle or down out of it: leather taking a weight, a stirrup, a hoof set aside. */
        SADDLE,
        /** A loaded cart: the axle's dry squeal and the wheels knocking over the ruts. */
        CART,
        /** One pull and push of a saw through a log. */
        SAW,
        /** The voices of the country (Wildlife): a cuckoo, a woodpecker drumming, a lark climbing. */
        CUCKOO, WOODPECKER, LARK,
        /** Gulls; an eagle's mew; a raven. */
        GULL, EAGLE, RAVEN,
        /** Stones let go on a slope. */
        SCREE,
        /** Ducks in the reeds, and a bittern's boom. */
        DUCK, BITTERN,
        /** A stag in the rut. */
        STAG,
        /** A bough groaning in the wind. */
        BOUGH,
        /** Canvas shaken out and drawn tight, and a mallet on a peg. */
        CANVAS,
        /** A ram against a palisade: the boom of the trunk, and the stakes jumping in their holes. */
        RAM,
        /** The yard: a hen's clucking, a goose, a pig at its rooting. */
        CLUCK, HONK, GRUNT,
        /** A shepherd: two notes through his fingers for the dog, and a phrase on a wooden pipe. */
        WHISTLE, PIPE,
        /** A foot set down: on turf, stone, snow, mud, in water, on planks. */
        STEP, STEP_STONE, STEP_SNOW, STEP_MUD, STEP_WATER, STEP_WOOD,
        /** Mail and buckles shifting on somebody who walks. */
        MAIL,
        /** A full sack let down, and a load of wood. */
        SACK, LOGS,
        /** A sword out of its scabbard. */
        DRAWN,
        /** A man come down on the ground, and one in mail. */
        FALL, FALL_MAIL,
        /** The ram's solid wheels on the way. */
        ROLL,
        /** A ladder thrown against the stakes. */
        LADDER,
        /** A banner slapping in the wind. */
        FLAP,
        /** A moored hull lifting on its rope, and the water under it. */
        HULL,
        /** A stone along a blade. */
        WHET,
        /** A mouthful of grass torn off. */
        CROP,
        /** A bow drawn to the ear. */
        BEND,
        /** A paddle of the mill wheel going into the stream, and the axle in its bed. */
        MILL,
        /** A sail of a windmill coming down past the body, and the wooden wheels within. */
        VANE,
        /** The leather bellows of a bloomery pressed down, and the fire answering. */
        BELLOWS,
        /** A tub of broken rock tipped out, and the last of it rolling. */
        SPOIL,
        /** Half a turn of the windlass over a well. */
        WINCH,
        /** The leaves of a gate swung on their hinges. */
        GATE,
        /** Burning rafters giving way under a roof; and the walls after them. */
        RAFTERS, COLLAPSE,
        /** An adze squaring a beam. */
        ADZE,
        /** Embers ticking under the ash. */
        EMBERS,
        /** Iron left on a field, stirred by the wind. */
        LOOSE_IRON,
        /** A house door: the latch lifted, or the leaf falling to. */
        DOOR,
        /** A snowball bursting on somebody. */
        SNOWBALL
    }

    /** So many and so soft that an echo or a tail of each would only crowd out the rest. */
    private static boolean small(Cue cue) {
        return cue.ordinal() >= Cue.STEP.ordinal() && cue.ordinal() <= Cue.MAIL.ordinal() || cue == Cue.CROP || cue == Cue.BEND;
    }

    private static final Map<Cue, AudioNode[]> NODES = new EnumMap<>(Cue.class);
    private static final Random RNG = new Random();
    private static float volume = 0.7f;
    private static boolean muted;

    private Sfx() {
    }

    public static boolean isMuted() {
        return muted;
    }

    /** Mute covers music and the ambient beds too; they read this flag. */
    public static void setMuted(boolean value) {
        muted = value;
    }

    /** Master effects volume, for loops that manage their own nodes. */
    public static float volume() {
        return muted ? 0f : volume;
    }

    public static float rawVolume() {
        return volume;
    }

    public static void setVolume(float value) {
        volume = Math.max(0f, Math.min(1f, value));
    }

    public static void play(Cue cue) {
        play(cue, 1f);
    }

    /** Plays one take of a cue at a share of its full level. */
    public static void play(Cue cue, float gain) {
        if (muted || gain <= 0.01f || volume <= 0f) {
            return;
        }
        AudioNode[] takes = takesOf(cue);
        AudioNode node = takes[RNG.nextInt(takes.length)];
        float drift = drift(cue);
        node.setPitch(1f + (RNG.nextFloat() * 2f - 1f) * drift);
        node.setVolume(volume * gain(cue) * Math.min(1f, gain));
        node.playInstance();
    }

    private static com.jme3.audio.Listener listener;
    private static final Map<Cue, AudioNode[]> PANNED = new EnumMap<>(Cue.class);

    /** The ear the panned sounds are placed around, or null. */
    public static com.jme3.audio.Listener listener() {
        return listener;
    }

    /** The ear the panned sounds are placed around; null turns panning off. */
    public static void setListener(com.jme3.audio.Listener ear) {
        listener = ear;
    }

    /**
     * Plays a cue placed left or right of the listener.
     *
     * The source is set one unit away in the direction of the pan, with a
     * reference distance so large that distance never quietens it: OpenAL
     * does the stereo placement, the caller's gain does the loudness.
     *
     * @param pan -1 full left .. 1 full right
     */
    public static void play(Cue cue, float gain, float pan) {
        com.jme3.audio.Listener ear = listener;
        // One in the middle is placed too: it has its echo like any other.
        if (ear == null) {
            play(cue, gain);
            return;
        }
        if (muted || gain <= 0.01f || volume <= 0f) {
            return;
        }
        AudioNode[] takes = pannedOf(cue);
        int take = RNG.nextInt(takes.length);
        AudioNode node = takes[take];
        place(node, ear, pan);
        float drift = drift(cue);
        float pitch = 1f + (RNG.nextFloat() * 2f - 1f) * drift;
        node.setPitch(pitch);
        node.setVolume(volume * gain(cue) * Math.min(1f, gain));
        node.playInstance();
        scheduleEcho(cue, take, Math.min(1f, gain), pan, pitch);
        scheduleForest(cue, take, Math.min(1f, gain), pan, pitch);
    }

    /** Sets a panned source one unit from the ear in the direction of the pan. */
    private static void place(AudioNode node, com.jme3.audio.Listener ear, float pan) {
        // Never hard to one side: a sound at the screen's edge is still
        // heard a little in the other ear, as it would be.
        float p = Math.max(-1f, Math.min(1f, pan)) * 0.8f;
        com.jme3.math.Vector3f at = ear.getLocation().clone()
                .addLocal(ear.getLeft().mult(-p))
                .addLocal(ear.getDirection().mult((float) Math.sqrt(1.0 - p * p)));
        node.setLocalTranslation(at);
        node.updateGeometricState();
    }

    // ---------------------------------------------------------------- echo

    /*
     * Echo off the land. The battle screen surveys the ground round the
     * listener for walls - a cliff, a steep valley side - and hands over up
     * to three reflections: how long the sound takes to get there and back,
     * how much of it returns, and from which side. A sword stroke, a horn,
     * an axe then answer back from the hillside a moment later, duller and
     * softer, and in a narrow valley a second time from the far wall. On an
     * open plain or by the sea the profile is empty and nothing answers.
     *
     * The returning sound is its own take: the same recipe, low-passed and
     * smeared, as stone and turf would give it back.
     */

    /** Most reflections in a profile. */
    public static final int REFLECTIONS = 3;
    /** Delay, gain and pan of each reflection; gain 0 means none. */
    private static final float[] echo = new float[REFLECTIONS * 3];
    private static final Map<Cue, AudioNode[]> ECHOES = new EnumMap<>(Cue.class);
    /** Echoes on their way back: seconds left, cue, take, gain, pan, pitch. */
    private static final java.util.List<float[]> PENDING = new java.util.ArrayList<>();
    private static final int MAX_PENDING = 16;

    /**
     * The reflections to answer with, as delay (s), gain (0..1), pan (-1..1)
     * triples; null or all-zero gains for none.
     */
    public static void setEcho(float[] profile) {
        synchronized (echo) {
            java.util.Arrays.fill(echo, 0f);
            if (profile != null) {
                System.arraycopy(profile, 0, echo, 0, Math.min(echo.length, profile.length));
            }
        }
        if (profile == null) {
            synchronized (PENDING) {
                PENDING.clear();
            }
        }
    }

    /** Sharp, loud sounds carry an echo; rustles, splashes and wingbeats do not. */
    static boolean echoes(Cue cue) {
        switch (cue) {
            case CLASH:
            case CHOP:
            case HAMMER:
            case HORN:
            case HOWL:
            case BARK:
            case THUD:
            case DEATH:
            case CHEER:
            case CAW:
            case CAPTURE:
            case BELL:
            case SHIELD:
            case TREE_FALL:
            case RAM:
            case ANVIL:
            case NEIGH:
            case COCK:
            case WHISTLE:
            case CLAPPER:
            case THUNDER:
            case CUCKOO:
            case WOODPECKER:
            case GULL:
            case EAGLE:
            case RAVEN:
            case SCREE:
            case STAG:
                return true;
            default:
                return false;
        }
    }

    private static void scheduleEcho(Cue cue, int take, float gain, float pan, float pitch) {
        if (!echoes(cue) || gain < 0.12f) {
            return;
        }
        synchronized (echo) {
            synchronized (PENDING) {
                for (int i = 0; i < REFLECTIONS; i++) {
                    float g = echo[i * 3 + 1];
                    if (g <= 0.02f || PENDING.size() >= MAX_PENDING) {
                        continue;
                    }
                    // The answer comes from the wall's side, but not wholly:
                    // half of it still seems to come from where the sound was.
                    float p = echo[i * 3 + 2] * 0.7f + pan * 0.3f;
                    PENDING.add(new float[] {echo[i * 3], cue.ordinal(), take, gain * g, p, pitch});
                }
            }
        }
    }

    // -------------------------------------------------------------- forest

    /*
     * Under trees there is no single answering wall but a thousand trunks
     * and boughs close by, each sending back a little: the sound does not
     * return, it lingers - a short, soft, close tail behind an axe stroke
     * or a shout, gone in half a second, that says "wood" before the eye
     * finds the trees. Set from how much woodland lies round the middle of
     * the view; the tail is its own take, rendered once per sound.
     */

    private static volatile float forest;
    private static final Map<Cue, AudioNode[]> TAILS = new EnumMap<>(Cue.class);

    /** How deep in woodland the listener is, 0 in the open to 1 in thick forest. */
    public static void setForest(float amount) {
        forest = Math.max(0f, Math.min(1f, amount));
    }

    private static void scheduleForest(Cue cue, int take, float gain, float pan, float pitch) {
        // A few trees about the place do nothing; it takes woodland.
        float f = Math.max(0f, Math.min(1f, (forest - 0.2f) / 0.6f));
        if (f < 0.05f || gain < 0.08f || small(cue)) {
            return;
        }
        synchronized (PENDING) {
            if (PENDING.size() < MAX_PENDING) {
                // A marker in the seventh slot: this one is a tail, not an echo.
                PENDING.add(new float[] {0.016f, cue.ordinal(), take, gain * f * 0.42f, pan, pitch, 1f});
            }
        }
    }

    private static AudioNode[] tailOf(Cue cue) {
        synchronized (TAILS) {
            AudioNode[] had = TAILS.get(cue);
            if (had != null) {
                return had;
            }
        }
        int n = takes(cue);
        AudioNode[] out = new AudioNode[n];
        for (int i = 0; i < n; i++) {
            AudioNode node = Synth.node(woods(renderTake(cue, i), cue.ordinal() * 31L + i), false);
            node.setPositional(true);
            node.setReverbEnabled(false);
            node.setRefDistance(100000f);
            node.setMaxDistance(1000000f);
            out[i] = node;
        }
        synchronized (TAILS) {
            AudioNode[] had = TAILS.putIfAbsent(cue, out);
            return had != null ? had : out;
        }
    }

    /**
     * The woodland tail: the sound, its highs softened by the leaves, spread
     * over sixty scattered reflections in the first half second, each a
     * little later and fainter than the last.
     */
    static float[] woods(float[] dry, long seed) {
        Random r = new Random(seed);
        int reach = (int) (0.46 * Synth.RATE);
        float[] out = new float[dry.length + reach];
        double a = 1.0 - Math.exp(-2.0 * Math.PI * 2300.0 / Synth.RATE);
        double y = 0;
        float[] soft = new float[dry.length];
        for (int i = 0; i < dry.length; i++) {
            y += a * (dry[i] - y);
            soft[i] = (float) y;
        }
        for (int k = 0; k < 60; k++) {
            // Denser early, sparser late, as reflections are.
            double t = Math.pow(r.nextDouble(), 1.6) * 0.45;
            int at = (int) (t * Synth.RATE);
            float amp = (float) (Math.exp(-t / 0.13) * (r.nextBoolean() ? 1 : -1) * (0.5 + 0.5 * r.nextDouble()));
            for (int i = 0; i < soft.length; i++) {
                out[i + at] += soft[i] * amp;
            }
        }
        Synth.normalize(out, 0.9f);
        int tail = Math.min(out.length / 3, (int) (0.08 * Synth.RATE));
        for (int k = 0; k < tail; k++) {
            out[out.length - 1 - k] *= k / (float) tail;
        }
        return out;
    }

    /** Lets the echoes on their way arrive; call once a frame. */
    public static void update(float tpf) {
        com.jme3.audio.Listener ear = listener;
        java.util.List<float[]> due = null;
        synchronized (PENDING) {
            for (int i = PENDING.size() - 1; i >= 0; i--) {
                float[] e = PENDING.get(i);
                e[0] -= tpf;
                if (e[0] <= 0f) {
                    if (due == null) {
                        due = new java.util.ArrayList<>();
                    }
                    due.add(e);
                    PENDING.remove(i);
                }
            }
        }
        if (due == null || ear == null || muted || volume <= 0f) {
            return;
        }
        for (float[] e : due) {
            Cue cue = Cue.values()[(int) e[1]];
            AudioNode[] takes = e.length > 6 ? tailOf(cue) : echoOf(cue);
            AudioNode node = takes[Math.min(takes.length - 1, (int) e[2])];
            place(node, ear, e[4]);
            node.setPitch(e[5]);
            node.setVolume(volume * gain(cue) * Math.min(1f, e[3]));
            node.playInstance();
        }
    }

    private static AudioNode[] echoOf(Cue cue) {
        synchronized (ECHOES) {
            AudioNode[] had = ECHOES.get(cue);
            if (had != null) {
                return had;
            }
        }
        int n = takes(cue);
        AudioNode[] out = new AudioNode[n];
        for (int i = 0; i < n; i++) {
            AudioNode node = Synth.node(wet(renderTake(cue, i)), false);
            node.setPositional(true);
            node.setReverbEnabled(false);
            node.setRefDistance(100000f);
            node.setMaxDistance(1000000f);
            out[i] = node;
        }
        synchronized (ECHOES) {
            AudioNode[] had = ECHOES.putIfAbsent(cue, out);
            return had != null ? had : out;
        }
    }

    /**
     * What a hillside gives back: the highs lost to the air and the turf,
     * the attack smeared over a few tens of milliseconds by a rough wall.
     * Normalised like a dry take; the reflection's gain sets its level.
     */
    static float[] wet(float[] dry) {
        int[] taps = {0, (int) (0.011 * Synth.RATE), (int) (0.023 * Synth.RATE), (int) (0.041 * Synth.RATE)};
        float[] amps = {1f, 0.55f, 0.38f, 0.24f};
        int extra = taps[taps.length - 1] + (int) (0.05 * Synth.RATE);
        float[] out = new float[dry.length + extra];
        // Low-pass twice over, about 1.4 kHz.
        double a = 1.0 - Math.exp(-2.0 * Math.PI * 1400.0 / Synth.RATE);
        double y1 = 0, y2 = 0;
        float[] soft = new float[dry.length];
        for (int i = 0; i < dry.length; i++) {
            y1 += a * (dry[i] - y1);
            y2 += a * (y1 - y2);
            soft[i] = (float) y2;
        }
        for (int t = 0; t < taps.length; t++) {
            for (int i = 0; i < soft.length; i++) {
                out[i + taps[t]] += soft[i] * amps[t];
            }
        }
        Synth.normalize(out, 0.9f);
        int tail = Math.min(out.length / 3, (int) (0.06 * Synth.RATE));
        for (int k = 0; k < tail; k++) {
            out[out.length - 1 - k] *= k / (float) tail;
        }
        return out;
    }

    /** One take's samples, exactly as the dry node was built from them. */
    static float[] renderTake(Cue cue, int take) {
        float[] samples = render(cue, take, new Random(cue.ordinal() * 977L + take * 131L));
        Synth.normalize(samples, 0.9f);
        // Every take ends in silence, whatever its recipe left ringing.
        int tail = Math.min(samples.length / 3, (int) (0.04 * Synth.RATE));
        for (int k = 0; k < tail; k++) {
            samples[samples.length - 1 - k] *= k / (float) tail;
        }
        return samples;
    }

    private static AudioNode[] pannedOf(Cue cue) {
        synchronized (PANNED) {
            AudioNode[] p = PANNED.get(cue);
            if (p != null) {
                return p;
            }
        }
        AudioNode[] plain = takesOf(cue);
        AudioNode[] p = new AudioNode[plain.length];
        for (int i = 0; i < plain.length; i++) {
            AudioNode n = plain[i].clone();
            n.setPositional(true);
            n.setReverbEnabled(false);
            n.setRefDistance(100000f);
            n.setMaxDistance(1000000f);
            p[i] = n;
        }
        synchronized (PANNED) {
            AudioNode[] had = PANNED.putIfAbsent(cue, p);
            return had != null ? had : p;
        }
    }

    private static AudioNode[] takesOf(Cue cue) {
        AudioNode[] takes;
        synchronized (NODES) {
            takes = NODES.get(cue);
        }
        if (takes == null) {
            takes = build(cue);
            synchronized (NODES) {
                AudioNode[] had = NODES.putIfAbsent(cue, takes);
                if (had != null) {
                    takes = had;
                }
            }
        }
        return takes;
    }

    /**
     * Builds every cue on a background thread at start-up, so the first
     * sword stroke of the game does not stutter while it is synthesised.
     */
    public static void warm() {
        Thread t = new Thread(() -> {
            for (Cue c : Cue.values()) {
                takesOf(c);
            }
        }, "sfx");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    public static void dispose() {
        synchronized (NODES) {
            NODES.clear();
        }
        synchronized (ECHOES) {
            ECHOES.clear();
        }
        synchronized (TAILS) {
            TAILS.clear();
        }
    }

    /** How far each play may wander from the take's pitch. */
    private static float drift(Cue cue) {
        switch (cue) {
            case CLASH:
            case CHOP:
            case PUNCH:
            case THUD:
            case SHIELD:
            case ARROW_HIT:
            case WOUND:
            case HOE:
            case THRESH:
            case SCRAPE:
            case MOW:
            case HOOVES:
            case TROT:
            case SADDLE:
            case CART:
            case SAW:
            case STEP:
            case STEP_STONE:
            case STEP_SNOW:
            case STEP_MUD:
            case STEP_WATER:
            case STEP_WOOD:
            case MAIL:
            case SACK:
            case LOGS:
            case FALL:
            case FALL_MAIL:
            case ROLL:
            case LADDER:
            case FLAP:
            case HULL:
            case CROP:
            case BEND:
            case BELLOWS:
            case SPOIL:
            case VANE:
            case MILL:
            case WINCH:
            case GATE:
            case RAFTERS:
            case COLLAPSE:
            case ADZE:
            case EMBERS:
            case LOOSE_IRON:
            case DOOR:
            case SNOWBALL:
                return 0.08f;
            case DRAWN:
            case WHET:
                return 0.04f;
            case CUCKOO:
            case WOODPECKER:
            case LARK:
            case GULL:
            case EAGLE:
            case RAVEN:
            case SCREE:
            case DUCK:
            case CLUCK:
            case HONK:
            case GRUNT:
            case BITTERN:
            case STAG:
            case BOUGH:
            case CANVAS:
            case RAM:
                return 0.05f;
            case WHISTLE:
                return 0.03f;
            case PIPE:
            case MULE_BELL:
                return 0.012f;
            case LAMB:
            case COCK:
                return 0.07f;
            case OWL:
            case NEIGH:
                return 0.04f;
            case ANVIL:
                // A piece of iron rings at one pitch; only the blow differs.
                return 0.015f;
            case SHOT:
            case DEATH:
            case BLEAT:
            case CHIRP:
            case SPLASH:
            case OAR:
            case HISS:
            case TREE_FALL:
                return 0.06f;
            case HOVER:
            case CLICK:
                return 0.05f;
            default:
                return 0f;
        }
    }

    private static int takes(Cue cue) {
        switch (cue) {
            case CLASH:
            case DEATH:
            case CHIRP:
            case SHOT:
            case CHOP:
            case PUNCH:
            case BELL:
            case SHIELD:
            case ARROW_HIT:
            case WOUND:
            case HOE:
            case ANVIL:
            case STEP:
            case STEP_STONE:
            case STEP_SNOW:
            case STEP_MUD:
            case STEP_WATER:
            case STEP_WOOD:
            case MAIL:
                return 4;
            case SACK:
            case LOGS:
            case FALL:
            case FALL_MAIL:
            case ROLL:
            case FLAP:
            case HULL:
            case WHET:
            case CROP:
            case WINCH:
                return 3;
            case BELLOWS:
            case SPOIL:
            case VANE:
            case MILL:
            case ADZE:
            case EMBERS:
            case DOOR:
            case SNOWBALL:
                return 4;
            case RAFTERS:
            case COLLAPSE:
            case LOOSE_IRON:
                return 3;
            case DRAWN:
            case LADDER:
            case BEND:
            case GATE:
                return 2;
            case THRESH:
            case SCRAPE:
                return 3;
            case MOW:
                return 4;
            case THUNDER:
            case THUNDER_FAR:
                return 2;
            case OAR:
            case TREE_FALL:
            case PIPE:
                return 3;
            case FIRE:
            case WING:
            case CAW:
            case MULE_BELL:
            case LAMB:
            case HOOVES:
            case COCK:
            case OWL:
            case TROT:
            case NEIGH:
            case CLAPPER:
            case SNAP:
            case CLATTER:
            case DRIP:
            case SADDLE:
            case CART:
            case CUCKOO:
            case WOODPECKER:
            case LARK:
            case GULL:
            case EAGLE:
            case RAVEN:
            case SCREE:
            case DUCK:
            case CLUCK:
            case HONK:
            case GRUNT:
            case WHISTLE:
            case BITTERN:
            case STAG:
            case BOUGH:
            case CANVAS:
            case RAM:
            case SAW:
            case BARK:
            case THUD:
            case BLEAT:
            case SPLASH:
            case HISS:
                return 2;
            default:
                return 1;
        }
    }

    private static AudioNode[] build(Cue cue) {
        int n = takes(cue);
        AudioNode[] out = new AudioNode[n];
        for (int i = 0; i < n; i++) {
            out[i] = Synth.node(renderTake(cue, i), false);
        }
        return out;
    }

    private static float gain(Cue cue) {
        switch (cue) {
            case HOVER:
                return 0.16f;
            case CLICK:
                return 0.40f;
            case TILE:
                return 0.45f;
            case BLEAT:
                return 0.20f;
            case CHIRP:
                return 0.22f;
            case WING:
                return 0.14f;
            case CHOP:
                return 0.38f;
            case SPLASH:
                return 0.07f;
            case CLASH:
                return 0.42f;
            case PUNCH:
                return 0.32f;
            case SHOT:
                return 0.30f;
            case DEATH:
                return 0.30f;
            case HORN:
                return 0.50f;
            case FANFARE:
            case DIRGE:
                return 0.60f;
            case CAPTURE:
                return 0.50f;
            case GUST:
                return 0.30f;
            case BELL:
                return 0.42f;
            case FIRE:
                return 0.30f;
            case TRADE:
                return 0.35f;
            case CHEER:
                return 0.40f;
            case COO:
                return 0.25f;
            case HAMMER:
                return 0.30f;
            case HOWL:
                return 0.28f;
            case CAW:
                return 0.13f;
            case BARK:
                return 0.16f;
            case SHIELD:
                return 0.36f;
            case WOUND:
                return 0.34f;
            case HOE:
                return 0.15f;
            case ANVIL:
                return 0.17f;
            case THRESH:
                return 0.20f;
            case SCRAPE:
                return 0.11f;
            case MOW:
                return 0.17f;
            case MULE_BELL:
                return 0.09f;
            case LAMB:
                return 0.13f;
            case HOOVES:
                return 0.24f;
            case COCK:
                return 0.16f;
            case OWL:
                return 0.17f;
            case TROT:
                return 0.17f;
            case NEIGH:
                return 0.22f;
            case CLAPPER:
                return 0.11f;
            case SNAP:
                return 0.24f;
            case CLATTER:
                return 0.17f;
            case DRIP:
                return 0.07f;
            case SADDLE:
                return 0.17f;
            case CART:
                return 0.10f;
            case SAW:
                return 0.12f;
            case CUCKOO:
                return 0.13f;
            case WOODPECKER:
                return 0.10f;
            case LARK:
                return 0.09f;
            case GULL:
                return 0.14f;
            case EAGLE:
                return 0.13f;
            case RAVEN:
                return 0.13f;
            case SCREE:
                return 0.13f;
            case DUCK:
                return 0.12f;
            case CLUCK:
                return 0.07f;
            case HONK:
                return 0.10f;
            case GRUNT:
                return 0.09f;
            case WHISTLE:
                return 0.07f;
            case PIPE:
                return 0.045f;
            case BITTERN:
                return 0.20f;
            case STAG:
                return 0.19f;
            case BOUGH:
                return 0.11f;
            case CANVAS:
                return 0.15f;
            case STEP:
                return 0.055f;
            case STEP_STONE:
                return 0.10f;
            case STEP_WOOD:
                return 0.07f;
            case STEP_SNOW:
            case STEP_MUD:
                return 0.065f;
            case STEP_WATER:
                return 0.08f;
            case MAIL:
                return 0.035f;
            case SACK:
                return 0.13f;
            case LOGS:
                return 0.15f;
            case DRAWN:
                return 0.12f;
            case FALL:
                return 0.20f;
            case FALL_MAIL:
                return 0.22f;
            case ROLL:
                return 0.17f;
            case LADDER:
                return 0.24f;
            case FLAP:
                return 0.08f;
            case HULL:
                return 0.08f;
            case WHET:
                return 0.07f;
            case CROP:
                return 0.05f;
            case BEND:
                return 0.07f;
            case MILL:
                return 0.07f;
            case VANE:
            case BELLOWS:
            case SPOIL:
                return 0.06f;
            case WINCH:
                return 0.06f;
            case GATE:
                return 0.24f;
            case RAFTERS:
                return 0.40f;
            case COLLAPSE:
                return 0.50f;
            case ADZE:
                return 0.13f;
            case EMBERS:
                return 0.07f;
            case LOOSE_IRON:
                return 0.06f;
            case DOOR:
                return 0.07f;
            case SNOWBALL:
                return 0.09f;
            case RAM:
                return 0.46f;
            case ARROW_HIT:
                return 0.24f;
            case TREE_FALL:
                return 0.50f;
            case HISS:
                return 0.18f;
            case THUNDER:
                return 0.60f;
            case THUNDER_FAR:
                return 0.45f;
            case OAR:
                return 0.13f;
            case THUD:
            default:
                return 0.35f;
        }
    }

    // ------------------------------------------------------------- recipes

    /** A burst of white noise with an instant attack and a fast exponential fall. */
    private static void tick(float[] out, double at, double decay, double amp, Random r) {
        int start = (int) (at * Synth.RATE);
        int len = (int) (decay * 8 * Synth.RATE);
        for (int i = 0; i < len && start + i < out.length; i++) {
            double t = i / (double) Synth.RATE;
            out[start + i] += (float) ((r.nextDouble() * 2 - 1) * amp * Math.exp(-t / decay));
        }
    }

    /** A heavily damped sine: the body of a knock, gone in a few cycles. */
    private static void knock(float[] out, double at, double freq, double amp, double decay) {
        int start = (int) (at * Synth.RATE);
        int len = (int) (decay * 8 * Synth.RATE);
        for (int i = 0; i < len && start + i < out.length; i++) {
            double t = i / (double) Synth.RATE;
            double env = Math.min(1.0, i / 24.0) * Math.exp(-t / decay);
            out[start + i] += (float) (Math.sin(t * freq * Math.PI * 2) * amp * env);
        }
    }

    /** Timber turning dry on timber or iron: it sticks and lets go, higher in the middle of the pull. */
    private static void groan(float[] out, double at, double seconds, double freq, double amp) {
        int start = (int) (at * Synth.RATE), len = (int) (seconds * Synth.RATE);
        double turn = 0;
        for (int i = 0; i < len && start + i < out.length; i++) {
            double u = i / (double) len, t = i / (double) Synth.RATE;
            turn += 2 * Math.PI * freq * (1 + 0.24 * Math.sin(Math.PI * u) + 0.025 * Math.sin(2 * Math.PI * 7.3 * t)) / Synth.RATE;
            double wood = Math.sin(turn) + 0.62 * Math.sin(2 * turn) + 0.48 * Math.sin(3 * turn) + 0.30 * Math.sin(5 * turn) + 0.16 * Math.sin(7 * turn);
            double sticks = 0.5 + 0.5 * Math.sin(2 * Math.PI * (27 + 14 * u) * t);
            out[start + i] += (float) (0.5 * amp * wood * Math.sin(Math.PI * Math.min(1, u * 1.05)) * (0.35 + 0.65 * sticks));
        }
    }

    private static float[] render(Cue cue, int take, Random r) {
        float[] s;
        switch (cue) {
            case BELL: {
                // A small bronze bell: the hum, the strike tone an octave up
                // and the inharmonic partials a cast bell has (minor third,
                // fifth, the "nominal" an octave over the strike), each dying
                // at its own rate - the high ones first, the hum last - and a
                // short clank of the clapper on the rim. Each take is pitched
                // a touch apart, as two village bells never quite agree.
                double base = 392.0 * (1.0 + (take - 1.5) * 0.025);
                s = Synth.buffer(3.2);
                double[][] partials = {
                    {0.5, 0.30, 2.6}, {1.0, 0.45, 1.6}, {1.19, 0.22, 1.2},
                    {1.5, 0.18, 1.0}, {2.0, 0.26, 0.75}, {2.5, 0.10, 0.5}, {2.98, 0.08, 0.35}};
                for (double[] p : partials) {
                    Synth.tone(s, 0, 3.2, base * p[0], p[1], Synth.Wave.SINE, 0.002, p[2]);
                }
                float[] clank = Synth.buffer(0.08);
                Synth.tone(clank, 0, 0.06, 1, 0.25, Synth.Wave.NOISE, 0.001, 0.012);
                Synth.highPass(clank, 2500);
                Synth.mix(s, clank, 0, 1);
                Synth.reverb(s, 0.5, 0.35, 0.18, false);
                return s;
            }
            case GUST: {
                // Wind rising and passing: soft noise that swells over a
                // second and falls away, its body low and a thinner hiss
                // riding on top, so it reads as air moving, not as surf.
                s = Synth.buffer(2.8);
                Synth.tone(s, 0, 2.8, 1, 0.5, Synth.Wave.NOISE, 1.0, 0.6);
                Synth.lowPass(s, 520);
                float[] hiss = Synth.buffer(2.8);
                Synth.tone(hiss, 0.4, 2.0, 1, 0.12, Synth.Wave.NOISE, 0.8, 0.4);
                Synth.highPass(hiss, 1500);
                Synth.lowPass(hiss, 4200);
                Synth.mix(s, hiss, 0, 1);
                Synth.reverb(s, 0.6, 0.5, 0.2, false);
                return s;
            }

            case HOVER:
                // The faintest tick: a breath of high noise, no pitch at all.
                s = Synth.buffer(0.04);
                tick(s, 0.0, 0.0015, 0.6, r);
                Synth.bandPass(s, 3200, 1.2);
                return s;

            case CLICK: {
                // A dry click, like a wooden toggle snapping shut: a sharp
                // broadband snap and a tiny damped knock under it. No
                // string, nothing that rings - the old plucked recipe
                // sustained long enough to read as a guitar note.
                s = Synth.buffer(0.07);
                tick(s, 0.0, 0.0025, 1.0, r);
                tick(s, 0.006, 0.0015, 0.45, r);
                Synth.highPass(s, 1400);
                knock(s, 0.0, 380, 0.5, 0.006);
                Synth.lowPass(s, 7000);
                return s;
            }

            case TILE: {
                // Choosing a land on the map: a drum and a harp note.
                s = Synth.buffer(1.4);
                Synth.drum(s, 0, 88, 0.8, 0.18, 0.4, 5);
                Synth.pluck(s, 0.02, 1.3, 293.66, 0.45, 0.7, 0.9993, 6);
                Synth.pluck(s, 0.09, 1.2, 440, 0.35, 0.7, 0.9993, 7);
                Synth.reverb(s, 0.6, 0.5, 0.3, false);
                return s;
            }

            case COCK: {
                // Four notes, the third the highest and the last long drawn
                // out and falling: a hoarse, bright voice.
                s = Synth.buffer(2.6);
                double k = take == 0 ? 1.0 : 0.93;
                double[] at = {0.0, 0.24, 0.42, 0.78}, last = {0.17, 0.13, 0.30, 1.05};
                double[] f = {560, 690, 900, 800}, slide = {-0.12, -0.10, -0.16, 0.22};
                float[] v = Synth.buffer(2.6);
                for (int i = 0; i < at.length; i++) {
                    Synth.voiced(v, at[i], last[i], f[i] * k, new double[]{1.0, 0.85, 0.7, 0.5, 0.35, 0.22, 0.14},
                            i == 3 ? 7.0 : 0.0, i == 3 ? 0.012 : 0.0, slide[i], i == 3 ? 1.4 : 6.0,
                            i == 3 ? 0.05 : 0.12, i == 3 ? 0.40 : 0.25, 0.22, 0.9);
                }
                float[] w = Synth.formants(v, new double[]{1050, 1900, 3300}, new double[]{1.0, 0.8, 0.35}, 2.5);
                Synth.mix(s, w, 0, 1.0);
                Synth.lowPass(s, 5200);
                Synth.reverb(s, 0.75, 0.45, 0.28, false);
                return s;
            }

            case TROT: {
                s = Synth.buffer(0.45);
                for (int k = 0; k < 2; k++) {
                    // A diagonal pair, not quite together.
                    double when = k * (0.022 + 0.014 * r.nextDouble()), a = (k == 0 ? 0.9 : 0.65) * (0.85 + 0.3 * r.nextDouble());
                    knock(s, when, 118 + 22 * r.nextDouble(), a, 0.028);
                    float[] turf = Synth.buffer(0.10);
                    Synth.tone(turf, 0, 0.07, 1, 0.5, Synth.Wave.NOISE, 0.001, 0.016);
                    Synth.bandPass(turf, 1300 + 400 * r.nextDouble(), 0.8);
                    Synth.mix(s, turf, when + 0.002, a * 0.45);
                }
                // Bit and buckles, faint and late.
                for (int k = 0; k < 3; k++) {
                    double f = 3900 + 1700 * r.nextDouble();
                    Synth.tone(s, 0.03 + 0.05 * k + 0.02 * r.nextDouble(), 0.12, f, 0.05, Synth.Wave.SINE, 0.001, 0.028);
                }
                return s;
            }

            case SNAP: {
                // One sharp crack, the fibres tearing after it.
                s = Synth.buffer(0.5);
                knock(s, 0, 1450 + 200 * r.nextDouble(), 0.8, 0.007);
                knock(s, 0.001, 420 + 60 * r.nextDouble(), 0.8, 0.026);
                for (int k = 0; k < 9; k++) {
                    float[] tear = Synth.buffer(0.03);
                    Synth.tone(tear, 0, 0.02, 1, 0.8, Synth.Wave.NOISE, 0.0005, 0.004);
                    Synth.bandPass(tear, 1500 + 2500 * r.nextDouble(), 1.2);
                    Synth.mix(s, tear, 0.006 + 0.09 * r.nextDouble() * r.nextDouble(), 0.8 * (1 - k * 0.08));
                }
                Synth.lowPass(s, 6500);
                return s;
            }

            case DRIP: {
                // The tap of the drop, then the bubble it traps ringing upward.
                s = Synth.buffer(0.45);
                double f = (take == 0 ? 1050 : 1420) * (0.95 + 0.1 * r.nextDouble()), turn = 0;
                for (int i = 0; i < 0.16 * Synth.RATE; i++) {
                    double t = i / (double) Synth.RATE;
                    turn += 2 * Math.PI * f * (1 + 2.6 * t) / Synth.RATE;
                    s[i + (int) (0.012 * Synth.RATE)] += (float) (Math.sin(turn) * 0.8
                            * Math.min(1, t / 0.003) * Math.exp(-t / 0.026));
                }
                knock(s, 0, 2300, 0.22, 0.004);
                Synth.reverb(s, 0.5, 0.5, 0.20, false);
                return s;
            }

            case CUCKOO: {
                // Two flute notes, a third apart, from somewhere in the wood.
                int calls = 3 + take;
                s = Synth.buffer(calls * 1.15 + 0.6);
                double f = 668 - take * 26;
                double[] flute = {1.0, 0.13, 0.05};
                for (int k = 0; k < calls; k++) {
                    double at = k * 1.15, a = 0.85 + 0.15 * r.nextDouble();
                    Synth.voiced(s, at, 0.17, f, flute, 0, 0, 0.03, 9, 0.18, 0.40, 0.03, a);
                    Synth.voiced(s, at + 0.33, 0.27, f * 0.805, flute, 0, 0, 0.02, 9, 0.14, 0.50, 0.03, a * 0.85);
                }
                Synth.reverb(s, 0.85, 0.5, 0.38, false);
                return s;
            }

            case WOODPECKER: {
                // A drum roll on dead wood: sixteen blows in under a second, quickening and dying off.
                s = Synth.buffer(1.3);
                double at = 0.02;
                int blows = 14 + take * 4;
                for (int k = 0; k < blows; k++) {
                    double u = k / (double) blows, a = Math.min(1, 0.5 + 2 * u) * (1 - 0.55 * u);
                    Synth.tone(s, at, 0.05, (take == 0 ? 720 : 610) * (1 + 0.01 * r.nextDouble()), 0.55 * a,
                            Synth.Wave.SINE, 0.0005, 0.010);
                    Synth.tone(s, at, 0.03, 1, 0.35 * a, Synth.Wave.NOISE, 0.0003, 0.003);
                    at += 0.056 - 0.012 * u;
                }
                Synth.bandPass(s, 1000, 0.6);
                Synth.reverb(s, 0.8, 0.4, 0.30, false);
                return s;
            }

            case LARK: {
                // It climbs and never draws breath: little phrases, each said two or three times over.
                double len = 4.6;
                s = Synth.buffer(len + 0.4);
                double at = 0;
                while (at < len - 0.5) {
                    int notes = 2 + r.nextInt(3), again = 2 + r.nextInt(3);
                    double[] from = new double[notes], to = new double[notes];
                    for (int k = 0; k < notes; k++) {
                        from[k] = 2700 + r.nextDouble() * 1900;
                        to[k] = from[k] * (0.82 + 0.40 * r.nextDouble());
                    }
                    for (int q = 0; q < again; q++) {
                        for (int k = 0; k < notes && at < len; k++) {
                            double size = 0.035 + 0.03 * ((k * 7 + notes) % 3) / 2.0;
                            Synth.sweep(s, at, size, from[k], to[k], 0.30 * Math.sin(Math.PI * (at + 0.3) / (len + 0.6)),
                                    Synth.Wave.SINE);
                            at += size + 0.012;
                        }
                    }
                    at += 0.02;
                }
                Synth.reverb(s, 0.6, 0.4, 0.15, false);
                return s;
            }

            case GULL: {
                // A long-drawn cry, then a run of shorter ones, each breaking downward.
                int cries = 3 + take * 2;
                s = Synth.buffer(cries * 0.42 + 1.2);
                float[] v = Synth.buffer(cries * 0.42 + 1.2);
                double[] reed = {0.8, 1.0, 0.75, 0.5, 0.35, 0.22, 0.14};
                double at = 0;
                for (int k = 0; k < cries; k++) {
                    double size = k == 0 ? 0.62 : 0.27, f = (k == 0 ? 980 : 1080) * (1 - 0.025 * k) * (take == 0 ? 1 : 0.94);
                    int n = (int) (size * Synth.RATE), from = (int) (at * Synth.RATE);
                    double turn = 0;
                    for (int i = 0; i < n && from + i < v.length; i++) {
                        double u = i / (double) n;
                        double bend = u < 0.2 ? 0.80 + u : 1.0 - 0.30 * (u - 0.2) * (u - 0.2) / 0.64;
                        turn += 2 * Math.PI * f * bend / Synth.RATE;
                        double env = Math.min(1, u / 0.08) * Math.pow(1 - u, 0.6) * (k == 0 ? 1 : 0.85 - 0.06 * k), x = 0;
                        for (int h = 0; h < reed.length; h++) {
                            x += reed[h] * Math.sin((h + 1) * turn);
                        }
                        v[from + i] += (float) (0.25 * env * x * (1 + 0.10 * (r.nextDouble() - 0.5)));
                    }
                    at += size + (k == 0 ? 0.14 : 0.10);
                }
                Synth.bandPass(v, 1900, 0.8);
                Synth.mix(s, v, 0, 1.0);
                Synth.lowPass(s, 5200);
                Synth.reverb(s, 0.7, 0.5, 0.20, false);
                return s;
            }

            case EAGLE: {
                // Thin for so big a bird: a high mew that slides down, twice.
                s = Synth.buffer(2.7);
                float[] v = Synth.buffer(2.7);
                for (int k = 0; k < 2; k++) {
                    double size = 0.75 - 0.12 * k, from = 0.05 + k * 1.05, turn = 0, f = 2150 - take * 160 - k * 90;
                    int n = (int) (size * Synth.RATE), start = (int) (from * Synth.RATE);
                    for (int i = 0; i < n; i++) {
                        double u = i / (double) n;
                        double p = f * (u < 0.12 ? 0.86 + 1.17 * u : 1.0 - 0.27 * Math.pow((u - 0.12) / 0.88, 0.8));
                        turn += 2 * Math.PI * p / Synth.RATE;
                        double env = Math.min(1, u / 0.07) * Math.pow(1 - u, 0.9) * (1 - 0.3 * k);
                        v[start + i] += (float) (0.4 * env * (Math.sin(turn) + 0.32 * Math.sin(2 * turn) + 0.10 * Math.sin(3 * turn)
                                + 0.10 * (r.nextDouble() * 2 - 1)));
                    }
                }
                Synth.mix(s, v, 0, 1.0);
                Synth.reverb(s, 0.92, 0.35, 0.42, false);
                return s;
            }

            case RAVEN: {
                // Deeper and rounder than a crow: "prruk", from the chest, twice or three times.
                int calls = 2 + take;
                s = Synth.buffer(calls * 0.50 + 0.7);
                for (int k = 0; k < calls; k++) {
                    float[] buzz = Synth.buffer(0.30);
                    Synth.voiced(buzz, 0, 0.26, 205 - 8 * k, new double[]{0.7, 1.0, 0.95, 0.75, 0.55, 0.42, 0.3, 0.2, 0.14},
                            38.0, 0.045, 0.16, 12, 0.10, 0.45, 0.22, 1.0);
                    Synth.mix(s, Synth.formants(buzz, new double[]{560, 1020, 2100}, new double[]{1.0, 0.7, 0.16}, 4.0),
                            k * 0.48, 1.0 - 0.12 * k);
                }
                Synth.lowPass(s, 2600);
                Synth.reverb(s, 0.85, 0.5, 0.34, false);
                return s;
            }

            case SCREE: {
                // One stone goes, takes a few with it, and they clack away down the slope.
                s = Synth.buffer(2.4);
                double at = 0.05;
                for (int k = 0; k < 24 && at < 2.1; k++) {
                    double u = at / 2.1, a = (0.3 + 0.7 * r.nextDouble()) * Math.sin(Math.PI * Math.min(1, u * 0.9 + 0.12));
                    double f = 900 + 1700 * r.nextDouble();
                    Synth.tone(s, at, 0.05, f, 0.32 * a, Synth.Wave.SINE, 0.0004, 0.006);
                    Synth.tone(s, at, 0.05, f * 1.71, 0.18 * a, Synth.Wave.SINE, 0.0004, 0.004);
                    Synth.tone(s, at, 0.03, 1, 0.30 * a, Synth.Wave.NOISE, 0.0004, 0.004);
                    at += 0.02 + 0.13 * r.nextDouble() * (0.6 + u);
                }
                float[] grit = Synth.buffer(2.4);
                Synth.tone(grit, 0.1, 1.7, 1, 0.30, Synth.Wave.NOISE, 0.4, 0.5);
                Synth.bandPass(grit, 2400, 0.8);
                Synth.mix(s, grit, 0, 0.5);
                Synth.reverb(s, 0.8, 0.45, 0.25, false);
                return s;
            }

            case CLUCK: {
                // Three or four short clucks and, at the end, one drawn out and raised.
                int calls = 4 + take;
                s = Synth.buffer(calls * 0.24 + 0.7);
                double at = 0;
                for (int k = 0; k < calls; k++) {
                    boolean last = k == calls - 1;
                    double size = last ? 0.24 : 0.055;
                    float[] v = Synth.buffer(size + 0.02);
                    Synth.voiced(v, 0, size, last ? 560 : 470 + 14 * (k % 2), new double[]{1.0, 0.7, 0.55, 0.35, 0.22, 0.12},
                            last ? 17 : 0, last ? 0.03 : 0, last ? -0.18 : 0.22, last ? 6 : 22, 0.10, 0.5, 0.18, 0.9);
                    Synth.mix(s, Synth.formants(v, new double[]{850, 1700, 2900}, new double[]{1.0, 0.7, 0.25}, 4.0), at, last ? 1.0 : 0.7);
                    at += size + (last ? 0 : 0.10 + 0.05 * ((k + take) % 2));
                }
                Synth.lowPass(s, 3600);
                Synth.reverb(s, 0.4, 0.6, 0.10, false);
                return s;
            }

            case HONK: {
                // Two or three brassy cries that break upward in the middle.
                int calls = 2 + take % 2;
                s = Synth.buffer(calls * 0.40 + 0.7);
                for (int k = 0; k < calls; k++) {
                    double size = 0.24 + 0.03 * ((k + take) % 2), f = 330 + 14 * take;
                    float[] v = Synth.buffer(size + 0.02);
                    Synth.voiced(v, 0, size * 0.42, f, new double[]{0.7, 1.0, 0.9, 0.75, 0.6, 0.45, 0.3, 0.2}, 0, 0, 0.05, 10, 0.10, 0.25, 0.16, 0.8);
                    Synth.voiced(v, size * 0.36, size * 0.64, f * 1.5, new double[]{0.8, 1.0, 0.8, 0.6, 0.4, 0.25}, 0, 0, 0.06, 9, 0.08, 0.45, 0.14, 0.9);
                    Synth.mix(s, Synth.formants(v, new double[]{700, 1350, 2700}, new double[]{0.9, 1.0, 0.35}, 4.5), k * 0.38, 1.0 - 0.15 * k);
                }
                Synth.lowPass(s, 3600);
                Synth.reverb(s, 0.5, 0.55, 0.14, false);
                return s;
            }

            case WHISTLE: {
                // Up and held, then up and down again: sharp, and a little breath in it.
                s = Synth.buffer(1.6);
                double f = 1750 + 90 * take;
                double[] pure = {1.0, 0.07, 0.02};
                float[] v = Synth.buffer(1.3);
                Synth.voiced(v, 0.00, 0.34, f * 1.25, pure, 0, 0, -0.30, 9, 0.10, 0.25, 0.10, 0.9);
                Synth.sweep(v, 0.46, 0.24, f * 0.95, f * 1.60, 0.8, Synth.Wave.SINE);
                Synth.sweep(v, 0.62, 0.34, f * 1.60, f * 0.90, 0.8, Synth.Wave.SINE);
                Synth.mix(s, v, 0, 1.0);
                Synth.reverb(s, 0.8, 0.4, 0.22, false);
                return s;
            }

            case PIPE: {
                // Only notes that all the modes of the music have (D E G A C), so that it sits with any of it.
                double[][][] tunes = {
                    {{880, 0.5}, {784, 0.25}, {880, 0.25}, {1046.5, 0.5}, {880, 0.5}, {784, 0.5}, {659.3, 0.5}, {587.3, 1.0}},
                    {{587.3, 0.5}, {784, 0.5}, {880, 0.75}, {784, 0.25}, {659.3, 0.5}, {784, 0.5}, {880, 1.0}},
                    {{1174.7, 0.75}, {1046.5, 0.25}, {880, 0.5}, {784, 0.5}, {880, 0.25}, {784, 0.25}, {659.3, 0.5}, {587.3, 1.0}}};
                double beat = 0.72, at = 0;
                s = Synth.buffer(4 * beat + 0.8);
                double[] reedless = {1.0, 0.16, 0.10, 0.03};
                for (double[] n : tunes[take % tunes.length]) {
                    double size = n[1] * beat;
                    Synth.voiced(s, at, size * 1.03, n[0], reedless, n[1] >= 0.75 ? 5.0 : 0, 0.006, 0.015, 30,
                            Math.min(0.3, 0.03 / size), Math.min(0.4, 0.07 / size), 0.09, 0.8);
                    at += size;
                }
                Synth.lowPass(s, 4200);
                Synth.reverb(s, 0.8, 0.4, 0.18, false);
                return s;
            }

            case GRUNT: {
                // Low and rough, two or three together, breath in every one.
                int calls = 2 + take % 2;
                s = Synth.buffer(calls * 0.30 + 0.6);
                for (int k = 0; k < calls; k++) {
                    double size = 0.13 + 0.04 * ((k + take) % 2);
                    float[] v = Synth.buffer(size + 0.02);
                    Synth.voiced(v, 0, size, 88 - 5 * k + 6 * take, new double[]{0.8, 1.0, 0.95, 0.85, 0.7, 0.6, 0.5, 0.4, 0.3, 0.25},
                            27, 0.07, 0.14, 10, 0.12, 0.45, 0.35, 1.0);
                    Synth.mix(s, Synth.formants(v, new double[]{330, 780, 1500}, new double[]{1.0, 0.7, 0.3}, 3.5), k * (0.26 + 0.03 * take), 1.0 - 0.15 * k);
                }
                Synth.lowPass(s, 2200);
                Synth.reverb(s, 0.35, 0.6, 0.08, false);
                return s;
            }

            case DUCK: {
                // Quacks: the first loudest, the rest hurrying after it.
                int calls = 4 + take * 2;
                s = Synth.buffer(calls * 0.24 + 0.6);
                double at = 0;
                for (int k = 0; k < calls; k++) {
                    double size = 0.17 - 0.008 * k;
                    float[] buzz = Synth.buffer(size + 0.02);
                    Synth.voiced(buzz, 0, size, 262 - 5 * k, new double[]{0.5, 0.8, 1.0, 0.95, 0.85, 0.7, 0.55, 0.42, 0.3, 0.2},
                            0, 0, 0.10, 12, 0.08, 0.35, 0.14, 1.0);
                    Synth.mix(s, Synth.formants(buzz, new double[]{780, 1450, 2550}, new double[]{0.9, 1.0, 0.35}, 5.0),
                            at, Math.pow(0.86, k));
                    at += size + 0.07;
                }
                Synth.lowPass(s, 3800);
                Synth.reverb(s, 0.5, 0.6, 0.12, false);
                return s;
            }

            case BITTERN: {
                // As of someone blowing across a great jar: a catch of breath and a boom, three times.
                s = Synth.buffer(6.4);
                double f = 158 + take * 9;
                for (int k = 0; k < 3; k++) {
                    double at = 0.1 + k * 1.85;
                    Synth.voiced(s, at, 0.10, f * 0.92, new double[]{1.0, 0.2}, 0, 0, 0, 1, 0.3, 0.5, 0.25, 0.14);
                    Synth.voiced(s, at + 0.26, 0.95, f, new double[]{1.0, 0.24, 0.09}, 0, 0, 0.05, 9, 0.14, 0.62, 0.05, 0.85);
                }
                Synth.reverb(s, 0.8, 0.6, 0.30, false);
                return s;
            }

            case STAG: {
                // A roar out of the chest that rises, breaks up and falls to grunts.
                s = Synth.buffer(3.4);
                double[] chest = {0.7, 1.0, 1.0, 0.9, 0.75, 0.6, 0.48, 0.38, 0.28, 0.2, 0.14};
                float[] buzz = Synth.buffer(3.0);
                double turn = 0, f0 = 112 - take * 9;
                for (int i = 0; i < 1.7 * Synth.RATE; i++) {
                    double u = i / (1.7 * Synth.RATE);
                    double p = f0 * (1 + 0.30 * Math.sin(Math.PI * Math.min(1, u * 1.15)) + 0.03 * (r.nextDouble() - 0.5));
                    turn += 2 * Math.PI * p / Synth.RATE;
                    double x = 0, env = Math.min(1, u / 0.12) * Math.pow(1 - u, 0.7);
                    for (int h = 0; h < chest.length; h++) {
                        x += chest[h] * Math.sin((h + 1) * turn);
                    }
                    // Rough, as a throat is at full stretch.
                    buzz[i] = (float) (0.16 * env * (x * (1 + 0.35 * Math.sin(turn * 0.5)) + 0.7 * (r.nextDouble() * 2 - 1)));
                }
                for (int k = 0; k < 3; k++) {
                    Synth.voiced(buzz, 1.85 + k * 0.33, 0.20, f0 * 0.95, chest, 0, 0, 0.15, 12, 0.1, 0.5, 0.3, 0.42 - 0.08 * k);
                }
                Synth.mix(s, Synth.formants(buzz, new double[]{330, 720, 1500}, new double[]{1.0, 0.7, 0.22}, 3.0), 0, 1.0);
                Synth.lowPass(s, 2300);
                Synth.reverb(s, 0.9, 0.45, 0.36, false);
                return s;
            }

            case BOUGH: {
                // Stick and slip in the wood: a groan made of small ticks that hurry and slacken.
                s = Synth.buffer(1.9);
                double at = 0.05;
                while (at < 1.6) {
                    double u = at / 1.6, a = Math.sin(Math.PI * u);
                    Synth.tone(s, at, 0.03, 1, 0.5 * a * (0.7 + 0.3 * r.nextDouble()), Synth.Wave.NOISE, 0.0005, 0.003);
                    at += 1.0 / ((take == 0 ? 62 : 48) + 46 * Math.sin(Math.PI * u) + 8 * r.nextDouble());
                }
                float[] low = s.clone();
                Synth.bandPass(s, 640, 5);
                Synth.bandPass(low, 270, 4);
                Synth.mix(s, low, 0, 1.1);
                Synth.reverb(s, 0.7, 0.5, 0.25, false);
                return s;
            }

            case RAM: {
                s = Synth.buffer(1.3);
                Synth.drum(s, 0.0, 58 + 6 * take, 0.95, 0.16, 0.8, 41 + take);
                knock(s, 0.004, 128 + 10 * take, 0.85, 0.060);
                knock(s, 0.010, 262, 0.40, 0.030);
                Synth.tone(s, 0.0, 0.10, 1, 0.45, Synth.Wave.NOISE, 0.0005, 0.012);
                // The stakes jump and settle, one after another.
                for (int k = 0; k < 7; k++) {
                    knock(s, 0.07 + 0.055 * k + 0.02 * r.nextDouble(), 190 + 130 * r.nextDouble(), 0.30 * Math.pow(0.80, k), 0.018);
                }
                Synth.lowPass(s, 3000);
                Synth.reverb(s, 0.6, 0.6, 0.16, false);
                return s;
            }

            case CANVAS: {
                s = Synth.buffer(1.5);
                // Two flaps of heavy cloth, each a slap of air with a flutter after it.
                for (int k = 0; k < 2; k++) {
                    double at = 0.02 + k * (0.27 + 0.04 * take);
                    float[] flap = Synth.buffer(0.5);
                    Synth.tone(flap, 0, 0.45, 1, 1.0, Synth.Wave.NOISE, 0.006, 0.075);
                    for (int i = 0; i < flap.length; i++) {
                        double t = i / (double) Synth.RATE;
                        flap[i] *= (float) (0.65 + 0.35 * Math.cos(2 * Math.PI * (34 - 26 * t) * t));
                    }
                    float[] low = flap.clone();
                    Synth.bandPass(flap, 950 + 150 * take, 0.7);
                    Synth.lowPass(low, 190);
                    Synth.mix(s, flap, at, 0.8 - 0.2 * k);
                    Synth.mix(s, low, at, 1.2 - 0.3 * k);
                }
                for (int k = 0; k < 3; k++) {
                    // The peg rings higher as it goes in.
                    double at = 0.78 + k * 0.21;
                    knock(s, at, 330 + 55 * k, 0.55, 0.022);
                    Synth.tone(s, at, 0.05, 1250 + 160 * k, 0.12, Synth.Wave.SINE, 0.0005, 0.012);
                }
                Synth.lowPass(s, 4200);
                Synth.fadeEnds(s, 0.01);
                return s;
            }

            case CART: {
                s = Synth.buffer(0.95);
                // Wood turning in wood: a squeal that slides up, sticks and slides back.
                double turn = 0, f0 = take == 0 ? 640 : 760;
                for (int i = 0; i < 0.5 * Synth.RATE; i++) {
                    double t = i / (double) Synth.RATE, u = t / 0.5;
                    double f = f0 * (1 + 0.16 * Math.sin(Math.PI * u) + 0.012 * Math.sin(2 * Math.PI * 31 * t));
                    turn += 2 * Math.PI * f / Synth.RATE;
                    double a = Math.sin(Math.PI * u) * (0.6 + 0.4 * Math.sin(2 * Math.PI * 23 * t));
                    s[i] += (float) (0.30 * a * (Math.sin(turn) + 0.45 * Math.sin(2 * turn) + 0.22 * Math.sin(3 * turn)));
                }
                double[] at = {0.08, 0.31, 0.56, 0.70};
                for (int k = 0; k < at.length; k++) {
                    knock(s, at[k] + 0.04 * r.nextDouble(), 105 + 45 * r.nextDouble(), 0.55 + 0.35 * r.nextDouble(), 0.035);
                }
                float[] rumble = Synth.buffer(0.95);
                Synth.tone(rumble, 0, 0.9, 1, 0.5, Synth.Wave.NOISE, 0.15, 0.5);
                Synth.bandPass(rumble, 210, 0.9);
                Synth.mix(s, rumble, 0, 0.8);
                Synth.lowPass(s, 3200);
                Synth.fadeEnds(s, 0.03);
                return s;
            }

            case SAW: {
                // Teeth through wood: harder on the push, lighter on the way back.
                s = Synth.buffer(0.95);
                for (int k = 0; k < 2; k++) {
                    float[] rasp = Synth.buffer(0.95);
                    double from = k * 0.46, len = k == 0 ? 0.40 : 0.34;
                    int n = (int) (len * Synth.RATE), start = (int) (from * Synth.RATE);
                    for (int i = 0; i < n; i++) {
                        double u = i / (double) n, speed = Math.sin(Math.PI * u);
                        // The grain of the teeth goes by faster in the middle of the stroke.
                        double teeth = 0.55 + 0.45 * Math.sin(2 * Math.PI * (90 * len) * (u - Math.sin(2 * Math.PI * u) / (2 * Math.PI)));
                        rasp[start + i] = (float) ((r.nextDouble() * 2 - 1) * speed * teeth);
                    }
                    Synth.bandPass(rasp, (k == 0 ? 1500 : 2100) + take * 160, 0.9);
                    Synth.mix(s, rasp, 0, k == 0 ? 1.0 : 0.55);
                }
                Synth.lowPass(s, 6000);
                Synth.fadeEnds(s, 0.01);
                return s;
            }

            case SADDLE: {
                s = Synth.buffer(1.15);
                // Leather gives in small jerks, faster as the weight comes on it.
                float[] creak = Synth.buffer(1.15);
                double when = 0.05;
                for (int k = 0; k < 26; k++) {
                    double u = k / 25.0;
                    Synth.tone(creak, when, 0.03, 1, 0.35 + 0.5 * Math.sin(Math.PI * u), Synth.Wave.NOISE, 0.0008, 0.006);
                    Synth.tone(creak, when, 0.04, 310 + 120 * u + 30 * r.nextDouble(), 0.30, Synth.Wave.SINE, 0.001, 0.010);
                    when += 0.036 - 0.018 * Math.sin(Math.PI * u) + 0.006 * r.nextDouble();
                }
                Synth.bandPass(creak, take == 0 ? 820 : 960, 1.4);
                Synth.mix(s, creak, 0, 1.0);
                // The stirrup and the buckles, then he is down in the seat and the horse shifts a foot.
                for (int k = 0; k < 5; k++) {
                    Synth.tone(s, (k < 2 ? 0.02 : 0.74) + 0.05 * r.nextDouble(), 0.14, 3100 + 2300 * r.nextDouble(), 0.05,
                            Synth.Wave.SINE, 0.001, 0.030);
                }
                knock(s, 0.76, 150, 0.50, 0.040);
                knock(s, 0.93 + 0.03 * r.nextDouble(), 112, 0.45, 0.030);
                Synth.lowPass(s, 6500);
                Synth.fadeEnds(s, 0.01);
                return s;
            }

            case CLATTER: {
                // Wood and iron on turf: a thud, a bounce, a roll to rest.
                s = Synth.buffer(0.9);
                double[] at = {0.0, 0.16, 0.27, 0.35, 0.40};
                for (int k = 0; k < at.length; k++) {
                    double when = at[k] * (0.9 + 0.2 * r.nextDouble()), a = 0.8 * Math.pow(0.66, k);
                    knock(s, when, 230 + 90 * r.nextDouble(), a, 0.030);
                    double f = 1250 + 900 * r.nextDouble();
                    Synth.tone(s, when, 0.25, f, a * 0.22, Synth.Wave.SINE, 0.0008, 0.045);
                    Synth.tone(s, when, 0.20, f * 2.31, a * 0.13, Synth.Wave.SINE, 0.0008, 0.028);
                }
                Synth.lowPass(s, 6000);
                return s;
            }

            case CLAPPER: {
                s = Synth.buffer(1.7);
                double[] at = {0.0, 0.34, 0.86};
                for (int k = 0; k < at.length; k++) {
                    double when = at[k] + 0.012 * r.nextDouble(), a = 0.85 + 0.2 * r.nextDouble();
                    // Dry and hollow: two short bars, each with its own note.
                    knock(s, when, 1180 + 25 * r.nextDouble(), a * 0.55, 0.018);
                    knock(s, when, 1710 + 30 * r.nextDouble(), a * 0.40, 0.012);
                    knock(s, when, 640, a * 0.30, 0.022);
                }
                Synth.lowPass(s, 4200);
                Synth.reverb(s, 0.7, 0.45, 0.30, false);
                return s;
            }

            case NEIGH: {
                // High and shaking at first, dropping as the breath goes, and
                // a snort to end it.
                double len = take == 0 ? 1.35 : 1.05;
                s = Synth.buffer(len + 0.9);
                float[] v = Synth.buffer(len + 0.9);
                double[] rich = {1.0, 0.9, 0.75, 0.55, 0.4, 0.28, 0.18, 0.1};
                double f = take == 0 ? 640 : 700;
                Synth.voiced(v, 0.0, len, f, rich, 13.0, 0.055, 0.75, 1.5, 0.06, 0.45, 0.30, 0.9);
                float[] w = Synth.formants(v, new double[]{950, 1750, 2900}, new double[]{1.0, 0.75, 0.35}, 2.2);
                Synth.mix(s, w, 0, 1.0);
                float[] snort = Synth.buffer(0.4);
                Synth.tone(snort, 0, 0.32, 1, 0.8, Synth.Wave.NOISE, 0.02, 0.10);
                for (int i = 0; i < snort.length; i++) {
                    // The lips flutter.
                    snort[i] *= (float) (0.55 + 0.45 * Math.sin(2 * Math.PI * 27 * i / Synth.RATE));
                }
                Synth.bandPass(snort, 620, 0.7);
                Synth.mix(s, snort, len + 0.05, 0.7);
                Synth.lowPass(s, 5200);
                Synth.reverb(s, 0.6, 0.5, 0.18, false);
                return s;
            }

            case OWL: {
                s = Synth.buffer(5.0);
                float[] v = Synth.buffer(5.0);
                double f = 760 + take * 45;
                double[] pure = {1.0, 0.10, 0.04};
                Synth.voiced(v, 0.0, 0.85, f, pure, 0.0, 0.0, -0.06, 2.0, 0.12, 0.30, 0.05, 0.8);
                // A soft catch, then the long shaking note.
                Synth.voiced(v, 2.3, 0.14, f * 0.97, pure, 0.0, 0.0, -0.04, 2.0, 0.03, 0.06, 0.05, 0.5);
                Synth.voiced(v, 2.65, 1.35, f * 1.02, pure, 11.0, 0.030, -0.09, 2.0, 0.10, 0.45, 0.06, 0.9);
                Synth.lowPass(v, 2200);
                Synth.mix(s, v, 0, 1.0);
                Synth.reverb(s, 0.9, 0.4, 0.45, false);
                return s;
            }

            case MULE_BELL: {
                // A small cast bell with a loose clapper: a dull tonk, not a
                // chime - thick bronze, and a leather collar that damps it.
                s = Synth.buffer(0.7);
                double f = 905;
                double[] part = {1.0, 1.52, 2.27, 3.18, 4.41};
                double[] amp = {0.50, 0.30, 0.26, 0.12, 0.06};
                double[] last = {0.17, 0.11, 0.09, 0.05, 0.03};
                double hit = take == 0 ? 0 : 0.012;
                for (int k = 0; k < part.length; k++) {
                    double a = amp[k] * (0.7 + 0.6 * r.nextDouble());
                    Synth.tone(s, 0, 0.6, f * part[k], a, Synth.Wave.SINE, 0.0008, last[k]);
                    // The clapper comes back and touches the other side.
                    Synth.tone(s, 0.105 + hit, 0.5, f * part[k] * 1.003, a * 0.4, Synth.Wave.SINE, 0.0008, last[k] * 0.8);
                }
                Synth.reverb(s, 0.3, 0.6, 0.10, false);
                return s;
            }

            case HOOVES: {
                // Turf, not cobbles: four soft blows, a pair and a pair, each
                // with a scuff of torn grass after it.
                s = Synth.buffer(0.6);
                double[] at = {0.0, 0.055, 0.235, 0.300};
                for (int k = 0; k < at.length; k++) {
                    double when = at[k] + r.nextDouble() * 0.012;
                    double a = (k == 1 || k == 2 ? 0.9 : 0.7) * (0.8 + 0.4 * r.nextDouble());
                    knock(s, when, 88 + 14 * r.nextDouble(), a, 0.035);
                    float[] scuff = Synth.buffer(0.12);
                    Synth.tone(scuff, 0, 0.09, 1, 0.5, Synth.Wave.NOISE, 0.002, 0.022);
                    Synth.bandPass(scuff, 900 + 300 * r.nextDouble(), 0.7);
                    Synth.mix(s, scuff, when + 0.004, a * 0.5);
                }
                Synth.lowPass(s, 2600);
                return s;
            }

            case LAMB:
            case BLEAT: {
                // A ewe's "meh": short - under half a second - opening
                // nasal through closed lips and breaking into a bright,
                // buzzy "eh" that thins away. A long held vowel with a
                // waver was what kept it sounding like a voice, not a sheep.
                boolean lamb = cue == Cue.LAMB;
                double len = (take == 0 ? 0.40 : 0.48) * (lamb ? 0.78 : 1);
                double f = (take == 0 ? 330 : 295) * (lamb ? 1.62 : 1);
                float[] buzz = Synth.buffer(len + 0.05);
                Synth.voiced(buzz, 0.0, len, f,
                        new double[]{1.0, 0.9, 0.75, 0.6, 0.48, 0.36, 0.26, 0.18, 0.12},
                        0, 0, -0.07, 11.0, 0.06, 0.50, 0.08, 1.0);
                // "m": lips closed, the sound comes out of the nose.
                float[] nasal = Synth.formants(buzz, new double[]{280, 1250, 2500},
                        new double[]{1.0, 0.25, 0.08}, 5.0);
                // "eh": open and bright.
                float[] open = Synth.formants(buzz, lamb ? new double[]{820, 2250, 3200} : new double[]{640, 1820, 2600},
                        new double[]{1.0, 0.65, 0.22}, 4.5);
                float[] v = Synth.buffer(len + 0.05);
                int lips = (int) (0.07 * Synth.RATE);
                for (int i = 0; i < v.length; i++) {
                    float k = Math.min(1f, Math.max(0f, (i - lips * 0.5f) / lips));
                    double t = i / (double) Synth.RATE;
                    // The voice catches a couple of times as the breath runs
                    // out - a slow flutter, not a trill.
                    float flutter = (float) (1.0 - 0.10 * Math.max(0.0, t / len - 0.45)
                            * (1 + Math.sin(t * Math.PI * 2 * 9.0)));
                    v[i] = (nasal[i] * (1f - k) * 0.8f + open[i] * k) * flutter;
                }
                Synth.lowPass(v, 4000);
                s = Synth.buffer(len + 0.25);
                Synth.mix(s, v, 0, 1);
                Synth.reverb(s, 0.35, 0.6, 0.10, false);
                return s;
            }

            case CHIRP: {
                // Four birds, not one: a trill, a two-note call, a warble
                // and a falling whistle.
                s = Synth.buffer(0.9);
                switch (take) {
                    case 0:
                        for (int i = 0; i < 7; i++) {
                            Synth.sweep(s, i * 0.055, 0.045, 3600, 4300, 0.35, Synth.Wave.SINE);
                        }
                        break;
                    case 1:
                        Synth.sweep(s, 0.0, 0.12, 2600, 2900, 0.4, Synth.Wave.SINE);
                        Synth.sweep(s, 0.18, 0.16, 3300, 2400, 0.35, Synth.Wave.SINE);
                        break;
                    case 2:
                        for (int i = 0; i < 4; i++) {
                            Synth.sweep(s, i * 0.11, 0.09, 2400 + i * 300, 3400 - i * 200, 0.32,
                                    Synth.Wave.SINE);
                        }
                        break;
                    default:
                        Synth.sweep(s, 0.0, 0.35, 4200, 2500, 0.35, Synth.Wave.SINE);
                        Synth.sweep(s, 0.42, 0.10, 3000, 3500, 0.25, Synth.Wave.SINE);
                        break;
                }
                Synth.reverb(s, 0.7, 0.3, 0.25, false);
                return s;
            }

            case WING: {
                // Wings taking off: soft whooshes of air, not a rattle. Each
                // beat is a smooth swell of low noise; the beats slow and
                // fade as the bird gets away.
                double len = 0.75;
                s = Synth.buffer(len);
                float[] air = Synth.buffer(len);
                Synth.tone(air, 0, len, 1, 1.0, Synth.Wave.NOISE, 0.001, 100);
                Synth.lowPass(air, 1100);
                Synth.lowPass(air, 1100);
                int beats = 3 + take;
                double at = 0.0, gap = 0.10;
                for (int b = 0; b < beats; b++) {
                    double amp = 1.0 - b * 0.18;
                    int i0 = (int) (at * Synth.RATE), n = (int) (0.075 * Synth.RATE);
                    for (int i = 0; i < n && i0 + i < s.length; i++) {
                        double w = 0.5 - 0.5 * Math.cos(Math.PI * 2 * i / n);
                        s[i0 + i] += (float) (air[i0 + i] * w * amp);
                    }
                    at += gap;
                    gap *= 1.15;
                }
                Synth.reverb(s, 0.4, 0.6, 0.15, false);
                return s;
            }

            case CHOP: {
                // Axe into wood: a crack, then the trunk's dull, short knock.
                // Wood does not ring on: the old plucked recipe sustained
                // like a string, and from across the map it was a guitar.
                s = Synth.buffer(0.35);
                Synth.tone(s, 0, 0.05, 1, 0.8, Synth.Wave.NOISE, 0.0003, 0.006);
                Synth.highPass(s, 900);
                double f = 140 + take * 18;
                knock(s, 0.002, f, 0.9, 0.035);
                knock(s, 0.002, f * 2.3, 0.35, 0.018);
                float[] body = Synth.buffer(0.35);
                Synth.tone(body, 0.002, 0.12, 1, 0.5, Synth.Wave.NOISE, 0.001, 0.03);
                Synth.bandPass(body, f * 1.6, 1.5);
                Synth.mix(s, body, 0, 0.6);
                Synth.reverb(s, 0.5, 0.6, 0.2, false);
                return s;
            }

            case SHIELD: {
                // Limewood boards under a blow: a hollow knock with no ring to
                // it, the edge biting in, and the iron rim rattling after.
                s = Synth.buffer(0.4);
                double f = 185 + take * 24;
                knock(s, 0.0, f, 0.9, 0.040);
                knock(s, 0.0, f * 1.72, 0.45, 0.026);
                knock(s, 0.001, f * 3.1, 0.22, 0.012);
                float[] bite = Synth.buffer(0.4);
                Synth.tone(bite, 0, 0.05, 1, 1.0, Synth.Wave.NOISE, 0.0003, 0.007);
                Synth.bandPass(bite, 1500 + take * 180, 0.9);
                Synth.mix(s, bite, 0, 0.9);
                float[] rim = Synth.buffer(0.4);
                for (int k = 0; k < 3; k++) {
                    Synth.tone(rim, 0.012 + k * (0.019 + r.nextDouble() * 0.01), 0.05, 1, 0.5 - k * 0.13,
                            Synth.Wave.NOISE, 0.0003, 0.010);
                }
                Synth.bandPass(rim, 2900 + take * 260, 7);
                Synth.mix(s, rim, 0, 0.8);
                Synth.lowPass(s, 5200);
                Synth.reverb(s, 0.35, 0.6, 0.12, false);
                return s;
            }

            case MOW: {
                // A long swish that brightens as the blade gathers way, with
                // the crackle of straw parting, and the swathe falling over.
                s = Synth.buffer(0.62);
                float[] low = Synth.buffer(0.62), high = Synth.buffer(0.62);
                int n = (int) (0.34 * Synth.RATE);
                for (int i = 0; i < n; i++) {
                    double u = i / (double) n;
                    double swell = Math.sin(Math.PI * Math.pow(u, 0.75));
                    low[i] = (float) ((r.nextDouble() * 2 - 1) * swell * (1 - 0.6 * u));
                    high[i] = (float) ((r.nextDouble() * 2 - 1) * swell * swell * u);
                }
                Synth.bandPass(low, 1500 + take * 120, 0.8);
                Synth.bandPass(high, 4300 + take * 250, 0.9);
                Synth.mix(s, low, 0, 0.9);
                Synth.mix(s, high, 0, 0.9);
                float[] straw = Synth.buffer(0.62);
                for (int k = 0; k < 24; k++) {
                    double when = 0.05 + r.nextDouble() * 0.26;
                    tick(straw, when, 0.0018, 0.25 + 0.25 * r.nextDouble(), r);
                }
                Synth.tone(straw, 0.34, 0.24, 1, 0.16, Synth.Wave.NOISE, 0.05, 0.07);
                Synth.bandPass(straw, 2600, 0.6);
                Synth.mix(s, straw, 0, 0.8);
                Synth.fadeEnds(s, 0.01);
                return s;
            }

            case HOE: {
                // The blade goes in with a soft crunch, a stone or two
                // against the iron, and drags the clod back.
                s = Synth.buffer(0.5);
                Synth.drum(s, 0, 120 + take * 9, 0.6, 0.022, 0.9, 210 + take);
                float[] soil = Synth.buffer(0.5);
                for (int k = 0; k < 16; k++) {
                    double when = Math.pow(r.nextDouble(), 1.6) * 0.07;
                    tick(soil, when, 0.004 + 0.005 * r.nextDouble(), 0.7 * (1 - when * 8), r);
                }
                Synth.tone(soil, 0.12, 0.26, 1, 0.22, Synth.Wave.NOISE, 0.07, 0.07);
                Synth.bandPass(soil, 900 + take * 120, 0.6);
                Synth.mix(s, soil, 0, 0.9);
                if (take % 2 == 1) {
                    Synth.tone(s, 0.006, 0.06, 2900 + take * 300, 0.10, Synth.Wave.SINE, 0.0003, 0.012);
                }
                Synth.lowPass(s, 4200);
                Synth.fadeEnds(s, 0.01);
                return s;
            }

            case ANVIL: {
                // Hot iron takes the blow dull; the anvil under it rings,
                // its partials out of tune with one another as a bar's are.
                s = Synth.buffer(1.1);
                double f = 1480;
                double[] part = {1.0, 2.13, 2.76, 4.07, 5.4};
                double[] amp = {0.42, 0.34, 0.20, 0.14, 0.07};
                double[] last = {0.26, 0.20, 0.13, 0.08, 0.04};
                double hard = 0.75 + 0.25 * r.nextDouble();
                for (int k = 0; k < part.length; k++) {
                    double a = amp[k] * (0.75 + 0.5 * r.nextDouble()) * (k > 1 ? hard : 1);
                    Synth.tone(s, 0, 1.0, f * part[k], a, Synth.Wave.SINE, 0.0006, last[k]);
                    // A second tone a hair off: the ring beats.
                    Synth.tone(s, 0, 1.0, f * part[k] * 1.0021, a * 0.5, Synth.Wave.SINE, 0.0006, last[k]);
                }
                knock(s, 0, 260 + take * 12, 0.8, 0.018);
                float[] hit = Synth.buffer(1.1);
                Synth.tone(hit, 0, 0.03, 1, 0.8, Synth.Wave.NOISE, 0.0003, 0.005);
                Synth.bandPass(hit, 3200, 0.8);
                Synth.mix(s, hit, 0, 0.7);
                Synth.reverb(s, 0.35, 0.6, 0.12, false);
                return s;
            }

            case THRESH: {
                // The swingle slaps down flat on the straw, boards booming
                // under it, and the grain jumps.
                s = Synth.buffer(0.55);
                Synth.drum(s, 0, 88 + take * 7, 0.9, 0.050, 0.9, 230 + take);
                float[] slap = Synth.buffer(0.55);
                Synth.tone(slap, 0, 0.12, 1, 1.0, Synth.Wave.NOISE, 0.001, 0.022);
                Synth.bandPass(slap, 1500 + take * 160, 0.6);
                Synth.mix(s, slap, 0, 0.7);
                float[] grain = Synth.buffer(0.55);
                for (int k = 0; k < 14; k++) {
                    double when = 0.03 + r.nextDouble() * 0.26;
                    tick(grain, when, 0.0015, 0.35 * Math.exp(-when * 7), r);
                }
                Synth.highPass(grain, 2500);
                Synth.mix(s, grain, 0, 0.8);
                Synth.fadeEnds(s, 0.01);
                return s;
            }

            case SCRAPE: {
                // Two short strokes of an edge along something wet.
                s = Synth.buffer(0.45);
                for (int k = 0; k < 2; k++) {
                    float[] rasp = Synth.buffer(0.45);
                    int from = (int) ((0.01 + k * 0.17) * Synth.RATE), n = (int) (0.12 * Synth.RATE);
                    for (int i = 0; i < n; i++) {
                        double u = i / (double) n;
                        double teeth = 0.65 + 0.35 * Math.sin(u * 60 + take);
                        rasp[from + i] = (float) ((r.nextDouble() * 2 - 1) * Math.sin(Math.PI * u) * teeth);
                    }
                    Synth.bandPass(rasp, 2100 + k * 500 + take * 150, 0.9);
                    Synth.mix(s, rasp, 0, k == 0 ? 0.9 : 0.7);
                }
                Synth.fadeEnds(s, 0.01);
                return s;
            }

            case WOUND: {
                // Cloth and flesh take a blow with a dull, wet chop and give
                // nothing back; the mail over them answers, a scatter of
                // small rings settling.
                s = Synth.buffer(0.4);
                Synth.drum(s, 0, 95 + take * 10, 0.8, 0.032, 0.9, 170 + take);
                float[] cut = Synth.buffer(0.4);
                Synth.tone(cut, 0, 0.09, 1, 1.0, Synth.Wave.NOISE, 0.0015, 0.018);
                Synth.bandPass(cut, 620 + take * 70, 0.8);
                Synth.mix(s, cut, 0, 1.0);
                float[] rings = Synth.buffer(0.4);
                for (int k = 0; k < 11; k++) {
                    double when = 0.004 + Math.pow(r.nextDouble(), 1.5) * 0.12;
                    Synth.tone(rings, when, 0.05, 3300 + r.nextDouble() * 2900, 0.22 * Math.exp(-when * 9),
                            Synth.Wave.SINE, 0.0003, 0.009);
                }
                Synth.mix(s, rings, 0, 0.55);
                Synth.lowPass(s, 6000);
                Synth.reverb(s, 0.3, 0.6, 0.10, false);
                return s;
            }

            case ARROW_HIT: {
                // The head goes in with a short thock; the shaft shivers,
                // a flutter too fast to count and gone in a tenth of a second.
                s = Synth.buffer(0.32);
                double f = 240 + take * 35;
                knock(s, 0.0, f, 0.9, 0.016);
                knock(s, 0.0, f * 0.46, 0.6, 0.026);
                float[] turf = Synth.buffer(0.32);
                Synth.tone(turf, 0, 0.05, 1, 0.9, Synth.Wave.NOISE, 0.0004, 0.010);
                Synth.lowPass(turf, 1900);
                Synth.mix(s, turf, 0, 0.8);
                int from = (int) (0.008 * Synth.RATE);
                for (int i = from; i < s.length; i++) {
                    double t = (i - from) / (double) Synth.RATE;
                    double beat = 0.5 + 0.5 * Math.sin(Math.PI * 2 * 41 * t);
                    s[i] += (float) (0.30 * Math.exp(-t / 0.045) * beat * Math.sin(Math.PI * 2 * (f * 1.9) * t));
                }
                Synth.reverb(s, 0.25, 0.6, 0.10, false);
                return s;
            }

            case TREE_FALL: {
                // Timed to the tree on the screen, which strikes the ground
                // a second and a half after it begins to go.
                double down = 1.5;
                s = Synth.buffer(3.3);
                // The hinge tears: snaps, sparse, then crowding, over a groan.
                float[] crack = Synth.buffer(3.3);
                double at = 0;
                double gap = 0.13 + 0.03 * take;
                while (at < 0.95) {
                    tick(crack, at, 0.004 + 0.003 * r.nextDouble(), 0.45 + 0.55 * r.nextDouble(), r);
                    knock(crack, at, 420 + r.nextDouble() * 380, 0.35, 0.012);
                    at += gap * (0.5 + r.nextDouble());
                    gap *= 0.86;
                    gap = Math.max(gap, 0.02);
                }
                Synth.bandPass(crack, 1300, 0.7);
                Synth.mix(s, crack, 0, 0.8);
                float[] groan = Synth.buffer(3.3);
                Synth.voiced(groan, 0.05, 0.9, 92 + take * 9, new double[]{1.0, 0.8, 0.7, 0.55, 0.4, 0.3},
                        17.0, 0.06, -0.25, 1.2, 0.2, 0.3, 0.6, 0.5);
                Synth.bandPass(groan, 480, 1.2);
                Synth.mix(s, groan, 0, 0.35);
                // The crown rushing down through the air.
                float[] rush = Synth.buffer(3.3);
                int land = (int) (down * Synth.RATE);
                for (int i = (int) (0.45 * Synth.RATE); i < land; i++) {
                    double k = (i - 0.45 * Synth.RATE) / (land - 0.45 * Synth.RATE);
                    rush[i] = (float) ((r.nextDouble() * 2 - 1) * k * k * k);
                }
                Synth.bandPass(rush, 1500, 0.6);
                Synth.mix(s, rush, 0, 0.5);
                // The trunk in the ground, felt more than heard; boughs
                // breaking under it; the leaves settling.
                Synth.drum(s, down, 46 + take * 4, 1.0, 0.22, 0.9, 130 + take);
                Synth.drum(s, down + 0.16, 62, 0.35, 0.10, 0.9, 140 + take);
                float[] boughs = Synth.buffer(3.3);
                for (int k = 0; k < 26; k++) {
                    double when = down + Math.pow(r.nextDouble(), 1.8) * 0.75;
                    tick(boughs, when, 0.005 + 0.006 * r.nextDouble(), 0.7 * Math.exp(-(when - down) * 2.6), r);
                }
                Synth.bandPass(boughs, 1100, 0.6);
                Synth.mix(s, boughs, 0, 0.9);
                float[] leaves = Synth.buffer(3.3);
                Synth.tone(leaves, down, 1.7, 1, 1.0, Synth.Wave.NOISE, 0.02, 0.38);
                Synth.bandPass(leaves, 3000, 0.7);
                Synth.mix(s, leaves, 0, 0.30);
                Synth.reverb(s, 0.55, 0.55, 0.18, false);
                return s;
            }

            case HISS: {
                // The slap of the water, then steam: a hiss that starts at
                // once and dies away as the ember drowns, spitting a little.
                s = Synth.buffer(1.4);
                Synth.tone(s, 0, 0.12, 1, 0.6, Synth.Wave.NOISE, 0.003, 0.03);
                Synth.lowPass(s, 1300);
                float[] steam = Synth.buffer(1.4);
                Synth.tone(steam, 0.03, 1.3, 1, 1.0, Synth.Wave.NOISE, 0.05, 0.30 + take * 0.08);
                Synth.bandPass(steam, 4200 - take * 500, 0.7);
                Synth.mix(s, steam, 0, 0.8);
                float[] spit = Synth.buffer(1.4);
                for (int k = 0; k < 9; k++) {
                    double when = 0.1 + r.nextDouble() * 0.8;
                    tick(spit, when, 0.002 + 0.002 * r.nextDouble(), 0.5 * (1.0 - when * 0.7), r);
                }
                Synth.highPass(spit, 1500);
                Synth.mix(s, spit, 0, 0.6);
                Synth.fadeEnds(s, 0.02);
                return s;
            }

            case THUNDER:
            case THUNDER_FAR: {
                // Close by there is a tearing crack before the roll. Far off
                // the crack is lost on the way and only the rolling is left,
                // swelling and sinking as it comes in from one end of the bolt
                // after the other.
                boolean close = cue == Cue.THUNDER;
                double len = close ? 5.0 : 6.0;
                s = Synth.buffer(len);
                float[] roll = Synth.buffer(len);
                int lumps = close ? 6 : 8;
                double when = close ? 0.10 : 0.0;
                for (int k = 0; k < lumps; k++) {
                    double swell = close && k == 0 ? 0.02 : 0.10 + 0.25 * r.nextDouble();
                    double amp = (0.5 + 0.5 * r.nextDouble()) * Math.exp(-k * (close ? 0.34 : 0.22));
                    Synth.tone(roll, when, Math.min(2.4, len - when), 1, amp, Synth.Wave.NOISE, swell, 0.45);
                    when += 0.25 + 0.5 * r.nextDouble();
                }
                float[] deep = roll.clone();
                Synth.lowPass(roll, close ? 260 : 170);
                Synth.lowPass(roll, close ? 420 : 240);
                Synth.mix(s, roll, 0, 1.0);
                // Small speakers have no bottom: a little of it higher up.
                Synth.bandPass(deep, 420, 0.8);
                Synth.mix(s, deep, 0, close ? 0.10 : 0.05);
                Synth.normalize(s, 0.8f);
                if (close) {
                    float[] tear = Synth.buffer(len);
                    for (int k = 0; k < 22; k++) {
                        tick(tear, r.nextDouble() * 0.28, 0.006 + 0.012 * r.nextDouble(),
                                0.4 + 0.6 * r.nextDouble(), r);
                    }
                    Synth.bandPass(tear, 1500, 0.5);
                    Synth.normalize(tear, 0.75f);
                    Synth.mix(s, tear, 0, 0.8);
                }
                Synth.saturate(s, 1.2f);
                Synth.reverb(s, 0.9, 0.55, 0.30, false);
                Synth.fadeEnds(s, 0.03);
                return s;
            }

            case OAR: {
                // Wood on wood at the thole, the blade going in, and drops
                // running off it on the way back.
                s = Synth.buffer(0.9);
                knock(s, 0.0, 175 + take * 14, 0.35, 0.025);
                float[] dip = Synth.buffer(0.9);
                Synth.tone(dip, 0.06, 0.4, 1, 0.8, Synth.Wave.NOISE, 0.03, 0.09);
                Synth.bandPass(dip, 700 + take * 90, 0.8);
                Synth.mix(s, dip, 0, 0.7);
                Synth.sweep(s, 0.10, 0.07, 300 + take * 40, 620 + take * 60, 0.30, Synth.Wave.SINE);
                for (int k = 0; k < 5; k++) {
                    double f0 = 900 + r.nextDouble() * 900;
                    Synth.sweep(s, 0.36 + k * 0.07 + r.nextDouble() * 0.03, 0.022, f0, f0 * 1.6, 0.10 - k * 0.012,
                            Synth.Wave.SINE);
                }
                Synth.reverb(s, 0.45, 0.6, 0.15, false);
                return s;
            }

            case SPLASH: {
                // A small fish dropping back in: a soft wet slap and the
                // "plop" of the air pocket closing - a bubble whose pitch
                // rises as it shrinks, which is the sound the ear knows as
                // water. No hiss: fizz is what made it sound like static.
                s = Synth.buffer(0.45);
                Synth.tone(s, 0, 0.07, 1, 0.5, Synth.Wave.NOISE, 0.004, 0.018);
                Synth.lowPass(s, 1200);
                double f0 = 380 + take * 70;
                Synth.sweep(s, 0.012, 0.06, f0, f0 * 2.3, 0.55, Synth.Wave.SINE);
                Synth.sweep(s, 0.05, 0.045, f0 * 1.4, f0 * 2.8, 0.25, Synth.Wave.SINE);
                Synth.tone(s, 0.03, 0.25, 1, 0.12, Synth.Wave.NOISE, 0.01, 0.05);
                Synth.lowPass(s, 2200);
                Synth.reverb(s, 0.45, 0.6, 0.15, false);
                return s;
            }

            case CLASH: {
                // Steel on steel: a hard, bright crack and a short, noisy
                // shimmer that dies at once - a parry, not a bell. The
                // shimmer is noise through narrow resonances at inharmonic
                // pitches, not pure sine partials: sines with long tails were
                // what made a melee sound like strings being picked.
                s = Synth.buffer(0.45);
                Synth.tone(s, 0, 0.03, 1, 1.0, Synth.Wave.NOISE, 0.0002, 0.006);
                Synth.highPass(s, 1800);
                float[] shimmer = Synth.buffer(0.45);
                for (int k = 0; k < 5; k++) {
                    float[] band = Synth.buffer(0.45);
                    Synth.tone(band, 0.001, 0.3, 1, 1.0, Synth.Wave.NOISE, 0.0003, 0.05 + r.nextDouble() * 0.04);
                    Synth.bandPass(band, 2300 + r.nextDouble() * 4200, 22);
                    Synth.mix(shimmer, band, 0, 0.9 - k * 0.12);
                }
                Synth.mix(s, shimmer, 0, 1.6);
                // The jar of the blow in the arm: a dull thump under it.
                Synth.drum(s, 0, 150 + take * 12, 0.45, 0.025, 0.6, 40 + take);
                Synth.reverb(s, 0.35, 0.5, 0.15, false);
                return s;
            }

            case PUNCH: {
                s = Synth.buffer(0.3);
                Synth.drum(s, 0, 85 + take * 12, 0.9, 0.05, 0.9, 50 + take);
                Synth.lowPass(s, 2200);
                Synth.reverb(s, 0.3, 0.6, 0.12, false);
                return s;
            }

            case THUD: {
                // A body or a bundle hitting the ground.
                s = Synth.buffer(0.45);
                Synth.drum(s, 0, 60 + take * 10, 0.9, 0.09, 1.0, 60 + take);
                Synth.lowPass(s, 1200);
                Synth.reverb(s, 0.35, 0.6, 0.12, false);
                return s;
            }

            case SHOT: {
                // An arrow loosed: the string's dull snap against the bow -
                // a thump, not a note - and the shaft hissing away.
                s = Synth.buffer(0.45);
                Synth.drum(s, 0, 120 + take * 10, 0.7, 0.018, 0.9, 70 + take);
                float[] snap = Synth.buffer(0.45);
                Synth.tone(snap, 0, 0.02, 1, 0.6, Synth.Wave.NOISE, 0.0002, 0.004);
                Synth.bandPass(snap, 1400, 1.2);
                Synth.mix(s, snap, 0, 0.8);
                float[] hiss = Synth.buffer(0.45);
                Synth.tone(hiss, 0.015, 0.35, 1, 0.5, Synth.Wave.NOISE, 0.02, 0.07);
                Synth.bandPass(hiss, 2200 + take * 300, 1.4);
                Synth.mix(s, hiss, 0, 0.8);
                Synth.reverb(s, 0.35, 0.5, 0.12, false);
                return s;
            }

            case DEATH: {
                // A man struck down: a short, choked grunt - breath forced
                // out more than a note sung - and the body going down.
                // The old long, wavering cry, several at once in a melee,
                // was a choir.
                s = Synth.buffer(0.75);
                double f = 115 + take * 16 + r.nextDouble() * 10;
                float[] grunt = Synth.buffer(0.75);
                Synth.voiced(grunt, 0, 0.2 + take * 0.03, f, new double[]{1.0, 0.7, 0.5, 0.3, 0.18},
                        0, 0, 0.30, 12.0, 0.04, 0.7, 0.75, 0.8);
                float[] vowel = Synth.formants(grunt, new double[]{560 + take * 40, 1100, 2400},
                        new double[]{1.0, 0.5, 0.15}, 5.0);
                Synth.mix(s, vowel, 0, 1.0);
                Synth.drum(s, 0.24 + take * 0.03, 58, 0.8, 0.07, 1.0, 80 + take);
                Synth.lowPass(s, 3200);
                Synth.reverb(s, 0.4, 0.55, 0.15, false);
                return s;
            }

            case HORN: {
                s = Synth.buffer(2.4);
                Synth.brass(s, 0.0, 0.65, 196, 0.6, 0.12, 0.2);
                Synth.brass(s, 0.6, 1.1, 261.6, 0.6, 0.12, 0.5);
                Synth.brass(s, 0.6, 1.1, 130.8, 0.3, 0.15, 0.5);
                Synth.reverb(s, 0.8, 0.4, 0.35, false);
                return s;
            }

            case CAPTURE: {
                // Two horns: a fifth up, a quick figure, the octave held;
                // a single drum stroke under the last note. A third of the
                // region's fanfare, so a capture is marked but not crowned.
                s = Synth.buffer(2.2);
                Synth.brass(s, 0.00, 0.30, 196.0, 0.45, 0.04, 0.1);
                Synth.brass(s, 0.28, 0.16, 293.7, 0.45, 0.03, 0.08);
                Synth.brass(s, 0.42, 0.16, 329.6, 0.45, 0.03, 0.08);
                Synth.brass(s, 0.56, 1.30, 392.0, 0.50, 0.06, 0.7);
                Synth.brass(s, 0.56, 1.30, 196.0, 0.25, 0.08, 0.7);
                Synth.drum(s, 0.56, 70, 0.8, 0.25, 0.5, 77);
                Synth.reverb(s, 0.8, 0.4, 0.35, false);
                return s;
            }

            case FANFARE: {
                // Horns up the triad and hold the octave, drums rolling under.
                s = Synth.buffer(3.6);
                double[] up = {261.6, 329.6, 392.0, 523.3};
                for (int i = 0; i < up.length; i++) {
                    double len = i == 3 ? 1.9 : 0.34;
                    Synth.brass(s, i * 0.24, len, up[i], 0.5, 0.05, i == 3 ? 0.8 : 0.1);
                    Synth.brass(s, i * 0.24, len, up[i] / 2, 0.25, 0.06, i == 3 ? 0.8 : 0.1);
                }
                Synth.brass(s, 0.72, 1.9, 392.0, 0.3, 0.1, 0.8);
                for (int i = 0; i < 10; i++) {
                    Synth.drum(s, 0.72 + i * 0.06, 150, 0.25 + i * 0.03, 0.05, 0.8, 90 + i);
                }
                Synth.drum(s, 1.35, 65, 0.9, 0.3, 0.4, 99);
                Synth.reverb(s, 0.85, 0.4, 0.35, false);
                return s;
            }

            case DIRGE: {
                // A low horn falling through the minor, a muffled drum.
                s = Synth.buffer(4.2);
                double[] down = {220, 196, 174.6, 146.8};
                for (int i = 0; i < down.length; i++) {
                    Synth.brass(s, i * 0.7, i == 3 ? 1.6 : 0.8, down[i], 0.45, 0.2, 0.4);
                    Synth.brass(s, i * 0.7, i == 3 ? 1.6 : 0.8, down[i] / 2, 0.3, 0.25, 0.4);
                    Synth.drum(s, i * 0.7, 55, 0.6, 0.25, 0.2, 100 + i);
                }
                Synth.lowPass(s, 1800);
                Synth.reverb(s, 0.9, 0.5, 0.4, false);
                return s;
            }

            case FIRE: {
                // Roar under a crackle of sharp snaps.
                s = Synth.buffer(1.2);
                Synth.tone(s, 0, 1.2, 1, 0.3, Synth.Wave.NOISE, 0.25, 0.6);
                Synth.lowPass(s, 450);
                float[] snaps = Synth.buffer(1.2);
                for (int i = 0; i < 14; i++) {
                    Synth.tone(snaps, r.nextDouble() * 1.1, 0.02, 1, 0.3 + r.nextDouble() * 0.5,
                            Synth.Wave.NOISE, 0.0003, 0.003);
                }
                Synth.highPass(snaps, 1800);
                Synth.mix(s, snaps, 0, 1);
                Synth.fadeEnds(s, 0.1);
                return s;
            }

            case TRADE: {
                // Coins: small inharmonic clinks dropped into a purse.
                s = Synth.buffer(0.8);
                for (int i = 0; i < 5; i++) {
                    double at = i * 0.06 + r.nextDouble() * 0.02;
                    double f = 2900 + r.nextDouble() * 1400;
                    Synth.tone(s, at, 0.25, f, 0.4, Synth.Wave.SINE, 0.0004, 0.06);
                    Synth.tone(s, at, 0.2, f * 2.41, 0.18, Synth.Wave.SINE, 0.0004, 0.04);
                }
                Synth.reverb(s, 0.3, 0.5, 0.15, false);
                return s;
            }

            case CHEER: {
                // A village welcoming its new lord: a ragged crowd shout -
                // two short whoops a moment apart over the roar of people -
                // rather than voices holding an "ah", which sang like a choir.
                s = Synth.buffer(1.6);
                float[] roar = Synth.buffer(1.6);
                Synth.tone(roar, 0.0, 1.5, 1, 1.0, Synth.Wave.NOISE, 0.08, 0.45);
                Synth.bandPass(roar, 900, 1.2);
                Synth.mix(s, roar, 0, 0.45);
                for (int shout = 0; shout < 2; shout++) {
                    double base = shout * 0.5;
                    for (int v = 0; v < 9; v++) {
                        double f = 150 + r.nextDouble() * 140;
                        double at = base + r.nextDouble() * 0.12;
                        // A whoop rises; no vibrato, over in a breath.
                        Synth.voiced(s, at, 0.28 + r.nextDouble() * 0.12, f,
                                new double[]{1.0, 0.75, 0.55, 0.35, 0.2}, 0, 0,
                                -0.18, 6, 0.12, 0.55, 0.45, 0.22);
                    }
                }
                Synth.bandPass(s, 850, 0.6);
                Synth.reverb(s, 0.6, 0.5, 0.25, false);
                return s;
            }

            case HOWL: {
                // A wolf's howl: one long voice that rises, holds and falls
                // away, nearly pure, with a breath of air - and a second
                // wolf answering a little higher, late.
                s = Synth.buffer(4.2);
                float[] one = Synth.buffer(4.2);
                double base = 380 + take * 30;
                Synth.voiced(one, 0.0, 2.6, base, new double[]{1.0, 0.18, 0.05}, 5.0, 0.012,
                        -0.35, 1.6, 0.18, 0.40, 0.06, 0.8);
                Synth.voiced(one, 1.4, 2.4, base * 1.19, new double[]{1.0, 0.15, 0.04}, 5.6, 0.014,
                        -0.30, 1.8, 0.2, 0.45, 0.06, 0.5);
                Synth.lowPass(one, 1800);
                Synth.mix(s, one, 0, 1);
                Synth.reverb(s, 0.92, 0.35, 0.45, false);
                return s;
            }

            case BARK: {
                // A farm dog somewhere in the village: two or three gruff
                // "wuf"s - a short voiced burst falling in pitch, a breath of
                // noise at its onset, the throat's resonances on top.
                int barks = 2 + take;
                s = Synth.buffer(0.30 * barks + 0.6);
                for (int i = 0; i < barks; i++) {
                    float[] v = Synth.buffer(0.2);
                    double f = (take == 0 ? 330 : 270) - i * 10;
                    Synth.voiced(v, 0.0, 0.13, f, new double[]{1.0, 0.8, 0.6, 0.45, 0.3, 0.2},
                            0.0, 0.0, 0.30, 9.0, 0.02, 0.5, 0.4, 0.5);
                    Synth.tone(v, 0.0, 0.05, 1, 0.25, Synth.Wave.NOISE, 0.002, 0.02);
                    float[] w = Synth.formants(v, new double[]{550, 1250, 2400},
                            new double[]{1.0, 0.7, 0.2}, 3.0);
                    Synth.mix(s, w, i * (0.26 + 0.05 * take), 1.0 - i * 0.15);
                }
                Synth.lowPass(s, 3000);
                Synth.reverb(s, 0.7, 0.5, 0.3, false);
                return s;
            }

            case CAW: {
                // A crow far off: two or three dry "kraa"s, each a short
                // rasping vowel with a falling pitch. The rasp is a buzz
                // roughened by noise, not distortion, and the whole call sits
                // back in the landscape with plenty of air around it.
                int calls = 2 + take;
                s = Synth.buffer(0.42 * calls + 0.7);
                for (int i = 0; i < calls; i++) {
                    double len = 0.20 + 0.03 * ((i + take) % 2);
                    float[] buzz = Synth.buffer(len + 0.02);
                    double f = (430 - i * 18) * (take == 0 ? 1.0 : 0.92);
                    Synth.voiced(buzz, 0.0, len, f,
                            new double[]{0.6, 0.9, 1.0, 0.85, 0.7, 0.55, 0.45, 0.35, 0.25, 0.2},
                            31.0, 0.05, 0.10, 14.0, 0.08, 0.35, 0.35, 1.0);
                    float[] v = Synth.formants(buzz, new double[]{900, 1350, 2600},
                            new double[]{1.0, 0.8, 0.25}, 4.0);
                    Synth.mix(s, v, i * (0.36 + 0.04 * take), 1.0 - i * 0.12);
                }
                Synth.lowPass(s, 3400);
                Synth.reverb(s, 0.75, 0.55, 0.25, false);
                return s;
            }

            case STEP: {
                // Heel, then sole, in short grass: a dull press and blades brushed aside.
                s = Synth.buffer(0.26);
                knock(s, 0, 82 + 9 * take, 0.55, 0.020);
                float[] blades = Synth.buffer(0.26);
                Synth.tone(blades, 0.006, 0.17, 1, 0.55, Synth.Wave.NOISE, 0.022, 0.032);
                for (int k = 0; k < 7; k++) {
                    tick(blades, 0.01 + 0.10 * r.nextDouble(), 0.003, 0.35, r);
                }
                Synth.bandPass(blades, 1500 + 220 * take, 0.6);
                Synth.mix(s, blades, 0, 0.8);
                Synth.lowPass(s, 4200);
                Synth.fadeEnds(s, 0.004);
                return s;
            }

            case STEP_STONE: {
                // A leather sole with nails in it: heel and toe, and a grain of grit under them.
                s = Synth.buffer(0.24);
                double toe = 0.062 + 0.010 * r.nextDouble();
                for (int k = 0; k < 2; k++) {
                    double at = k * toe, a = k == 0 ? 0.9 : 0.55;
                    knock(s, at, 245 + 25 * take + 60 * k, a * 0.6, 0.011);
                    knock(s, at, 1450 + 140 * take, a * 0.20, 0.005);
                    tick(s, at, 0.0035, a * 0.55, r);
                }
                for (int k = 0; k < 6; k++) {
                    tick(s, 0.02 + 0.09 * r.nextDouble(), 0.002, 0.16, r);
                }
                Synth.lowPass(s, 5200);
                Synth.fadeEnds(s, 0.004);
                return s;
            }

            case STEP_SNOW: {
                // Snow packs down with a creak: a run of tiny grains giving way, quicker toward the end.
                s = Synth.buffer(0.34);
                float[] grains = Synth.buffer(0.34);
                double when = 0;
                for (int k = 0; k < 34; k++) {
                    double u = k / 33.0;
                    tick(grains, when, 0.0022, (0.35 + 0.65 * Math.sin(Math.PI * u)) * (0.6 + 0.4 * r.nextDouble()), r);
                    when += 0.0095 - 0.0045 * u + 0.002 * r.nextDouble();
                }
                Synth.bandPass(grains, 2300 + 200 * take, 0.9);
                Synth.mix(s, grains, 0, 1.0);
                knock(s, 0, 96, 0.35, 0.026);
                Synth.lowPass(s, 6000);
                Synth.fadeEnds(s, 0.005);
                return s;
            }

            case STEP_MUD: {
                // Down with a slap, and out again with a suck of air.
                s = Synth.buffer(0.42);
                knock(s, 0, 105, 0.5, 0.022);
                float[] slap = Synth.buffer(0.42);
                Synth.tone(slap, 0, 0.12, 1, 0.8, Synth.Wave.NOISE, 0.003, 0.022);
                Synth.bandPass(slap, 760 + 90 * take, 0.8);
                Synth.mix(s, slap, 0, 0.9);
                double up = 0.17 + 0.02 * r.nextDouble();
                Synth.sweep(s, up, 0.075, 210 + 20 * take, 560 + 50 * take, 0.28, Synth.Wave.SINE);
                float[] suck = Synth.buffer(0.42);
                Synth.tone(suck, up, 0.13, 1, 0.5, Synth.Wave.NOISE, 0.05, 0.02);
                Synth.bandPass(suck, 1100, 1.2);
                Synth.mix(s, suck, 0, 0.55);
                Synth.lowPass(s, 3600);
                Synth.fadeEnds(s, 0.006);
                return s;
            }

            case STEP_WATER: {
                // A shin pushed through the shallows, and what runs off it.
                s = Synth.buffer(0.60);
                float[] push = Synth.buffer(0.60);
                Synth.tone(push, 0, 0.34, 1, 0.9, Synth.Wave.NOISE, 0.030, 0.075);
                Synth.bandPass(push, 900 + 120 * take, 0.7);
                Synth.mix(s, push, 0, 1.0);
                for (int k = 0; k < 7; k++) {
                    double f0 = 620 + 900 * r.nextDouble();
                    Synth.sweep(s, 0.10 + 0.05 * k + 0.03 * r.nextDouble(), 0.030, f0, f0 * 1.7, 0.20 - 0.02 * k, Synth.Wave.SINE);
                }
                Synth.lowPass(s, 4800);
                Synth.fadeEnds(s, 0.01);
                return s;
            }

            case STEP_WOOD: {
                // The plank answers, and the gap under it.
                s = Synth.buffer(0.32);
                double f = 138 + 14 * take;
                knock(s, 0, f, 0.8, 0.034);
                knock(s, 0, f * 2.76, 0.30, 0.016);
                knock(s, 0.058 + 0.008 * r.nextDouble(), f * 1.12, 0.45, 0.028);
                tick(s, 0, 0.003, 0.35, r);
                Synth.lowPass(s, 3000);
                Synth.reverb(s, 0.25, 0.6, 0.10, false);
                Synth.fadeEnds(s, 0.006);
                return s;
            }

            case MAIL: {
                // Hundreds of small rings settling: a soft dry shiver, no one of them to be made out.
                s = Synth.buffer(0.30);
                for (int k = 0; k < 26; k++) {
                    double at = 0.13 * Math.pow(r.nextDouble(), 0.8), f = 3300 + 3900 * r.nextDouble();
                    Synth.tone(s, at, 0.07, f, 0.14 * (0.4 + 0.6 * r.nextDouble()), Synth.Wave.SINE, 0.0008, 0.010);
                }
                float[] rub = Synth.buffer(0.30);
                Synth.tone(rub, 0, 0.18, 1, 0.35, Synth.Wave.NOISE, 0.04, 0.035);
                Synth.bandPass(rub, 4300, 0.9);
                Synth.mix(s, rub, 0, 0.8);
                Synth.fadeEnds(s, 0.006);
                return s;
            }

            case SACK: {
                // Grain has weight and no spring: one flat thump, and it runs on inside for a moment.
                s = Synth.buffer(0.55);
                Synth.drum(s, 0, 72 + 6 * take, 0.9, 0.045, 0.5, 910 + take);
                float[] grain = Synth.buffer(0.55);
                Synth.tone(grain, 0.004, 0.40, 1, 0.55, Synth.Wave.NOISE, 0.008, 0.075);
                Synth.bandPass(grain, 1250 + 160 * take, 0.6);
                Synth.mix(s, grain, 0, 1.3);
                Synth.lowPass(s, 3400);
                Synth.fadeEnds(s, 0.01);
                return s;
            }

            case LOGS: {
                // Billets rolling off a shoulder onto one another.
                s = Synth.buffer(0.85);
                double at = 0;
                for (int k = 0; k < 5; k++) {
                    double a = 0.9 * Math.pow(0.74, k), f = 190 + 130 * r.nextDouble();
                    knock(s, at, f, a, 0.030);
                    knock(s, at, f * 2.7, a * 0.35, 0.013);
                    tick(s, at, 0.003, a * 0.35, r);
                    at += 0.075 + 0.055 * r.nextDouble();
                }
                Synth.lowPass(s, 3800);
                Synth.reverb(s, 0.3, 0.6, 0.10, false);
                Synth.fadeEnds(s, 0.01);
                return s;
            }

            case DRAWN: {
                // Steel along the locket of the scabbard, rising as the blade comes free, and then the blade alone.
                s = Synth.buffer(1.0);
                float[] slide = Synth.buffer(1.0);
                int n = (int) (0.24 * Synth.RATE);
                double phase = 0;
                for (int i = 0; i < n; i++) {
                    double u = i / (double) n;
                    phase += 2 * Math.PI * (2100 + 2300 * u * u) / Synth.RATE;
                    slide[i] = (float) ((0.8 * (r.nextDouble() * 2 - 1) + 0.35 * Math.sin(phase)) * Math.pow(u, 0.7) * (0.8 + 0.2 * Math.sin(u * 95)));
                }
                Synth.bandPass(slide, 3700 + 300 * take, 0.8);
                Synth.mix(s, slide, 0, 0.8);
                double[] ring = {2480, 4130, 5870};
                for (int k = 0; k < ring.length; k++) {
                    Synth.tone(s, 0.235, 0.7, ring[k] * (1 + 0.04 * take), 0.20 / (k + 1), Synth.Wave.SINE, 0.002, 0.17 - 0.04 * k);
                }
                Synth.reverb(s, 0.3, 0.4, 0.10, false);
                Synth.fadeEnds(s, 0.01);
                return s;
            }

            case FALL:
            case FALL_MAIL: {
                // Knees or hip, then the shoulders: two dull weights on the turf, and an arm after them.
                s = Synth.buffer(0.95);
                double[] at = {0, 0.115 + 0.02 * r.nextDouble(), 0.27 + 0.03 * r.nextDouble()}, a = {0.75, 1.0, 0.35};
                for (int k = 0; k < at.length; k++) {
                    Synth.drum(s, at[k], 66 + 7 * take + 10 * k, a[k], 0.050, 0.35, 930 + 7 * take + k);
                    float[] turf = Synth.buffer(0.2);
                    Synth.tone(turf, 0, 0.14, 1, 0.5, Synth.Wave.NOISE, 0.006, 0.028);
                    Synth.bandPass(turf, 850, 0.6);
                    Synth.mix(s, turf, at[k], a[k] * 0.55);
                    for (int j = 0; cue == Cue.FALL_MAIL && j < 16; j++) {
                        double f = 2500 + 3600 * r.nextDouble();
                        Synth.tone(s, at[k] + 0.09 * r.nextDouble(), 0.10, f, a[k] * 0.24 * (0.4 + 0.6 * r.nextDouble()),
                                Synth.Wave.SINE, 0.0008, 0.018);
                    }
                }
                Synth.lowPass(s, cue == Cue.FALL_MAIL ? 6200 : 2600);
                Synth.fadeEnds(s, 0.01);
                return s;
            }

            case ROLL: {
                // Wheels cut from whole planks, no tyre true: a grumble, a bump, and the axle groaning under the trunk.
                s = Synth.buffer(1.0);
                float[] grumble = Synth.buffer(1.0);
                Synth.tone(grumble, 0, 0.98, 1, 0.8, Synth.Wave.NOISE, 0.20, 0.45);
                Synth.lowPass(grumble, 170);
                Synth.mix(s, grumble, 0, 1.6);
                for (int k = 0; k < 4; k++) {
                    knock(s, 0.06 + 0.22 * k + 0.05 * r.nextDouble(), 74 + 34 * r.nextDouble(), 0.5 + 0.3 * r.nextDouble(), 0.045);
                }
                double turn = 0;
                for (int i = 0; i < 0.7 * Synth.RATE; i++) {
                    double u = i / (0.7 * Synth.RATE), f = (178 + 24 * take) * (1 + 0.20 * Math.sin(Math.PI * u) + 0.03 * Math.sin(u * 140));
                    turn += 2 * Math.PI * f / Synth.RATE;
                    double creak = Math.sin(turn) + 0.6 * Math.sin(2 * turn) + 0.45 * Math.sin(3 * turn) + 0.25 * Math.sin(5 * turn);
                    s[(int) (0.12 * Synth.RATE) + i] += (float) (0.16 * creak * Math.sin(Math.PI * u) * (0.55 + 0.45 * Math.sin(u * 190)));
                }
                Synth.lowPass(s, 1900);
                Synth.fadeEnds(s, 0.05);
                return s;
            }

            case LADDER: {
                // Two poles on the points of the stakes, a skip sideways, and it holds.
                s = Synth.buffer(0.8);
                double[] at = {0, 0.030, 0.17, 0.25}, a = {1.0, 0.7, 0.5, 0.28};
                for (int k = 0; k < at.length; k++) {
                    double f = 260 + 70 * r.nextDouble() + 25 * take;
                    knock(s, at[k], f, a[k] * 0.8, 0.032);
                    knock(s, at[k], f * 2.4, a[k] * 0.35, 0.016);
                    tick(s, at[k], 0.004, a[k] * 0.45, r);
                }
                Synth.lowPass(s, 3800);
                Synth.reverb(s, 0.4, 0.55, 0.14, false);
                Synth.fadeEnds(s, 0.01);
                return s;
            }

            case FLAP: {
                // Cloth running out to its end: a soft crack, and the next fold after it.
                s = Synth.buffer(0.75);
                int folds = 3 + take % 2;
                double at = 0.01;
                for (int k = 0; k < folds; k++) {
                    float[] fold = Synth.buffer(0.22);
                    Synth.tone(fold, 0, 0.18, 1, 1.0, Synth.Wave.NOISE, 0.010, 0.030);
                    float[] air = fold.clone();
                    Synth.bandPass(fold, 720 + 130 * r.nextDouble() + 60 * take, 0.9);
                    Synth.lowPass(air, 170);
                    double a = 0.55 + 0.45 * r.nextDouble();
                    Synth.mix(s, fold, at, a);
                    Synth.mix(s, air, at, a * 0.9);
                    at += 0.115 + 0.05 * r.nextDouble();
                }
                Synth.lowPass(s, 2600);
                Synth.fadeEnds(s, 0.01);
                return s;
            }

            case HULL: {
                // The bow nudges the bank, the rope takes the strain, water slaps under the strakes.
                s = Synth.buffer(1.1);
                knock(s, 0.02, 112 + 12 * take, 0.6, 0.050);
                knock(s, 0.02, 298 + 20 * take, 0.18, 0.024);
                float[] slap = Synth.buffer(1.1);
                Synth.tone(slap, 0.20, 0.35, 1, 0.6, Synth.Wave.NOISE, 0.05, 0.07);
                Synth.bandPass(slap, 620, 0.8);
                Synth.mix(s, slap, 0, 0.6);
                for (int k = 0; k < 5; k++) {
                    double f0 = 330 + 380 * r.nextDouble();
                    Synth.sweep(s, 0.30 + 0.10 * k + 0.05 * r.nextDouble(), 0.045, f0, f0 * 1.5, 0.16 - 0.02 * k, Synth.Wave.SINE);
                }
                Synth.lowPass(s, 2600);
                Synth.reverb(s, 0.35, 0.6, 0.12, false);
                Synth.fadeEnds(s, 0.01);
                return s;
            }

            case WHET: {
                // The stone goes the length of the blade in one stroke; the steel hums a little while it does.
                s = Synth.buffer(0.62);
                float[] rasp = Synth.buffer(0.62);
                int n = (int) (0.34 * Synth.RATE);
                for (int i = 0; i < n; i++) {
                    double u = i / (double) n;
                    rasp[i] = (float) ((r.nextDouble() * 2 - 1) * Math.pow(Math.sin(Math.PI * Math.pow(u, 0.8)), 0.8) * (0.75 + 0.25 * Math.sin(u * 160)));
                }
                float[] bright = rasp.clone();
                Synth.bandPass(rasp, 2600 + 250 * take, 1.1);
                Synth.bandPass(bright, 5200 + 300 * take, 2.2);
                Synth.mix(s, rasp, 0, 0.8);
                Synth.mix(s, bright, 0, 0.5);
                Synth.tone(s, 0.10, 0.48, 1870 + 40 * take, 0.10, Synth.Wave.SINE, 0.12, 0.11);
                Synth.tone(s, 0.10, 0.48, 3120 + 60 * take, 0.06, Synth.Wave.SINE, 0.12, 0.08);
                Synth.fadeEnds(s, 0.01);
                return s;
            }

            case CROP: {
                // A tuft gripped and torn: stems parting one after another in a tenth of a second.
                s = Synth.buffer(0.26);
                double when = 0.01;
                for (int k = 0; k < 15; k++) {
                    double u = k / 14.0;
                    tick(s, when, 0.0035, 0.3 + 0.7 * u * (0.7 + 0.3 * r.nextDouble()), r);
                    when += 0.011 - 0.006 * u;
                }
                Synth.bandPass(s, 1900 + 230 * take, 0.8);
                Synth.lowPass(s, 4600);
                Synth.fadeEnds(s, 0.004);
                return s;
            }

            case BELLOWS: {
                s = Synth.buffer(1.1);
                float[] air = Synth.buffer(1.1);
                Synth.tone(air, 0.03, 0.75, 1, 0.9, Synth.Wave.NOISE, 0.16, 0.22);
                Synth.bandPass(air, 780 + 70 * take, 0.7);
                Synth.mix(s, air, 0, 1.0);
                float[] roar = Synth.buffer(1.1);
                Synth.tone(roar, 0.16, 0.85, 1, 0.8, Synth.Wave.NOISE, 0.22, 0.30);
                Synth.lowPass(roar, 240);
                Synth.mix(s, roar, 0, 1.1);
                knock(s, 0.02, 210 + 14 * take, 0.16, 0.02);
                Synth.fadeEnds(s, 0.03);
                return s;
            }

            case SPOIL: {
                s = Synth.buffer(1.7);
                for (int k = 0; k < 46; k++) {
                    double u = r.nextDouble(), at = 0.03 + 1.25 * Math.pow(u, 1.7);
                    knock(s, at, 520 + 1100 * r.nextDouble(), 0.34 * (1.1 - 0.75 * u), 0.004 + 0.008 * r.nextDouble());
                }
                float[] dirt = Synth.buffer(1.7);
                Synth.tone(dirt, 0.02, 0.95, 1, 0.5, Synth.Wave.NOISE, 0.08, 0.5);
                Synth.bandPass(dirt, 900 + 90 * take, 0.6);
                Synth.mix(s, dirt, 0, 0.8);
                Synth.lowPass(s, 3600);
                Synth.fadeEnds(s, 0.03);
                return s;
            }

            case VANE: {
                // Air pushed aside, swelling and gone; the cogs knocking under it, and at times the shaft in its neck.
                s = Synth.buffer(1.0);
                float[] air = Synth.buffer(1.0);
                for (int k = 0; k < 9; k++) {
                    double u = k / 8.0;
                    Synth.tone(air, 0.04 + 0.075 * k, 0.26, 1, 0.55 * Math.sin(Math.PI * (0.08 + 0.84 * u)), Synth.Wave.NOISE, 0.09, 0.10);
                }
                Synth.bandPass(air, 420 + 60 * take, 0.6);
                Synth.mix(s, air, 0, 1.0);
                for (int k = 0; k < 4; k++) {
                    knock(s, 0.06 + 0.20 * k + 0.012 * r.nextDouble(), 300 + 26 * take + 18 * (k % 2), 0.20, 0.012);
                }
                if (take == 2) {
                    groan(s, 0.18, 0.55, 172, 0.12);
                }
                Synth.lowPass(s, 2600);
                Synth.fadeEnds(s, 0.03);
                return s;
            }

            case MILL: {
                // A flat board into running water, what it lifts falling back, and every other time a groan of the axle.
                s = Synth.buffer(0.80);
                float[] slap = Synth.buffer(0.80);
                Synth.tone(slap, 0.01, 0.30, 1, 0.9, Synth.Wave.NOISE, 0.020, 0.060);
                Synth.bandPass(slap, 640 + 90 * take, 0.7);
                Synth.mix(s, slap, 0, 1.0);
                float[] falls = Synth.buffer(0.80);
                Synth.tone(falls, 0.16, 0.60, 1, 0.45, Synth.Wave.NOISE, 0.12, 0.16);
                Synth.bandPass(falls, 1900 + 150 * take, 0.6);
                Synth.mix(s, falls, 0, 0.5);
                knock(s, 0.02, 92 + 6 * take, 0.40, 0.045);
                for (int k = 0; k < 4; k++) {
                    double f0 = 420 + 520 * r.nextDouble();
                    Synth.sweep(s, 0.14 + 0.09 * k + 0.05 * r.nextDouble(), 0.035, f0, f0 * 1.6, 0.13, Synth.Wave.SINE);
                }
                if (take % 2 == 1) {
                    groan(s, 0.10, 0.50, 128 + 9 * take, 0.12);
                }
                Synth.lowPass(s, 3800);
                Synth.fadeEnds(s, 0.02);
                return s;
            }

            case WINCH: {
                // Wood in wood under a weight, a rope laid beside itself, and the pawl of the handle.
                s = Synth.buffer(0.70);
                groan(s, 0.02, 0.52, 236 + 22 * take, 0.30);
                float[] rope = Synth.buffer(0.70);
                for (int k = 0; k < 12; k++) {
                    tick(rope, 0.04 + 0.045 * k + 0.012 * r.nextDouble(), 0.004, 0.5, r);
                }
                Synth.bandPass(rope, 1500, 0.8);
                Synth.mix(s, rope, 0, 0.7);
                knock(s, 0.55, 420 + 30 * take, 0.30, 0.012);
                Synth.lowPass(s, 3200);
                Synth.fadeEnds(s, 0.01);
                return s;
            }

            case GATE: {
                // Iron straps on iron pins, two leaves a little apart; and home against the post.
                s = Synth.buffer(1.75);
                groan(s, 0.02, 1.10, 158 + 18 * take, 0.34);
                groan(s, 0.13, 1.05, 214 + 14 * take, 0.24);
                for (int k = 0; k < 2; k++) {
                    double at = 1.22 + 0.11 * k;
                    Synth.drum(s, at, 84 + 9 * take, 0.85 - 0.2 * k, 0.060, 0.4, 1301 + k + take * 5L);
                    knock(s, at, 262, 0.35, 0.030);
                    Synth.tone(s, at, 0.20, 1720 + 130 * k, 0.05, Synth.Wave.SINE, 0.001, 0.035);
                }
                Synth.lowPass(s, 3400);
                Synth.reverb(s, 0.4, 0.55, 0.12, false);
                Synth.fadeEnds(s, 0.02);
                return s;
            }

            case RAFTERS: {
                // One groans, cracks through and takes the rest along; the thatch comes down on the
                // loft with a thump, and the fire goes up through the hole in one breath.
                s = Synth.buffer(2.6);
                groan(s, 0.0, 0.55, 118 + 11 * take, 0.38);
                double[] breaks = {0.34, 0.52, 0.60, 0.79};
                for (int k = 0; k < breaks.length; k++) {
                    double at = breaks[k] + 0.03 * r.nextDouble();
                    tick(s, at, 0.006, 0.9 - 0.12 * k, r);
                    knock(s, at, 310 + 70 * r.nextDouble() - 30 * take, 0.7, 0.028);
                    knock(s, at + 0.012, 720 + 160 * r.nextDouble(), 0.35, 0.012);
                }
                Synth.drum(s, 0.98, 52 + 4 * take, 1.0, 0.16, 0.7, 1701 + take);
                Synth.drum(s, 1.13, 70 + 5 * take, 0.6, 0.10, 0.6, 1711 + take);
                float[] rush = Synth.buffer(2.6);
                Synth.tone(rush, 0.94, 1.6, 1, 1.0, Synth.Wave.NOISE, 0.22, 0.42);
                float[] high = rush.clone();
                Synth.bandPass(rush, 420, 0.6);
                Synth.bandPass(high, 2600, 0.7);
                Synth.mix(s, rush, 0, 1.1);
                Synth.mix(s, high, 0, 0.35);
                for (int k = 0; k < 42; k++) {
                    double u = r.nextDouble();
                    tick(s, 1.0 + 1.4 * u * u, 0.002 + 0.002 * r.nextDouble(), 0.10 + 0.28 * r.nextDouble() * (1 - u), r);
                }
                Synth.lowPass(s, 5200);
                Synth.reverb(s, 0.45, 0.6, 0.12, false);
                Synth.fadeEnds(s, 0.02);
                return s;
            }

            case COLLAPSE: {
                // Walls: a slow heave, the weight of it in three or four falls, and rubble finding its place.
                s = Synth.buffer(3.4);
                groan(s, 0.0, 0.45, 92 + 8 * take, 0.30);
                float[] slide = Synth.buffer(3.4);
                Synth.tone(slide, 0.20, 2.6, 1, 1.0, Synth.Wave.NOISE, 0.35, 0.55);
                float[] grit = slide.clone();
                Synth.lowPass(slide, 260);
                Synth.bandPass(grit, 1500, 0.5);
                Synth.mix(s, slide, 0, 1.7);
                Synth.mix(s, grit, 0, 0.45);
                double at = 0.42;
                for (int k = 0; k < 4; k++) {
                    double force = 1.0 - 0.17 * k;
                    Synth.drum(s, at, 41 + 5 * r.nextDouble() + 3 * k, force, 0.19 - 0.02 * k, 0.8, 1801 + 7L * k + take);
                    knock(s, at + 0.015, 180 + 60 * r.nextDouble(), 0.5 * force, 0.05);
                    at += 0.17 + 0.13 * r.nextDouble();
                }
                for (int k = 0; k < 26; k++) {
                    double u = r.nextDouble(), when = 0.8 + 1.9 * u;
                    knock(s, when, 240 + 700 * r.nextDouble(), (0.30 - 0.22 * u) * (0.4 + 0.6 * r.nextDouble()), 0.014);
                    tick(s, when, 0.003, 0.16 * (1 - u), r);
                }
                Synth.lowPass(s, 4200);
                Synth.reverb(s, 0.5, 0.6, 0.15, false);
                Synth.fadeEnds(s, 0.03);
                return s;
            }

            case ADZE: {
                // A light blade into green oak, and the chip it lifts landing.
                s = Synth.buffer(0.42);
                tick(s, 0.005, 0.005, 0.8, r);
                knock(s, 0.005, 640 + 45 * take, 0.65, 0.016);
                knock(s, 0.007, 265 + 18 * take, 0.45, 0.030);
                float[] rip = Synth.buffer(0.42);
                Synth.tone(rip, 0.012, 0.09, 1, 0.8, Synth.Wave.NOISE, 0.004, 0.022);
                Synth.bandPass(rip, 2300 + 180 * take, 1.1);
                Synth.mix(s, rip, 0, 0.8);
                knock(s, 0.20 + 0.03 * r.nextDouble(), 980 + 120 * r.nextDouble(), 0.10, 0.008);
                knock(s, 0.27 + 0.03 * r.nextDouble(), 1120 + 120 * r.nextDouble(), 0.06, 0.007);
                Synth.lowPass(s, 5000);
                Synth.fadeEnds(s, 0.01);
                return s;
            }

            case SNOWBALL: {
                // A soft slap, and crumbs of it falling.
                s = Synth.buffer(0.42);
                Synth.drum(s, 0.004, 128 + 12 * take, 0.60, 0.030, 0.8, 2001 + take);
                float[] puff = Synth.buffer(0.42);
                Synth.tone(puff, 0.003, 0.16, 1, 1.0, Synth.Wave.NOISE, 0.002, 0.034);
                Synth.bandPass(puff, 950 + 110 * take, 0.6);
                Synth.mix(s, puff, 0, 0.9);
                for (int k = 0; k < 9; k++) {
                    tick(s, 0.06 + 0.26 * r.nextDouble(), 0.004, 0.07 * r.nextDouble(), r);
                }
                Synth.lowPass(s, 2600);
                Synth.fadeEnds(s, 0.01);
                return s;
            }

            case DOOR: {
                // An iron latch, a dry hinge, boards against the frame.
                s = Synth.buffer(0.62);
                tick(s, 0.005, 0.003, 0.5, r);
                Synth.tone(s, 0.006, 0.10, 1480 + 90 * take, 0.10, Synth.Wave.SINE, 0.001, 0.020);
                groan(s, 0.05, 0.28, 250 + 26 * take, 0.16);
                Synth.drum(s, 0.36, 118 + 7 * take, 0.55, 0.045, 0.5, 1901 + take);
                knock(s, 0.36, 330 + 20 * take, 0.40, 0.020);
                Synth.lowPass(s, 3000);
                Synth.fadeEnds(s, 0.01);
                return s;
            }

            case EMBERS: {
                // Charcoal cooling: a few dry ticks, uneven, one of them a pop; a thread of hiss.
                s = Synth.buffer(1.1);
                double when = 0.02;
                for (int k = 0; k < 9; k++) {
                    boolean pop = k == 3 + take % 3;
                    tick(s, when, pop ? 0.005 : 0.002, pop ? 0.9 : 0.25 + 0.3 * r.nextDouble(), r);
                    if (pop) {
                        knock(s, when, 900, 0.25, 0.006);
                    }
                    when += 0.03 + 0.17 * r.nextDouble();
                }
                float[] hiss = Synth.buffer(1.1);
                Synth.tone(hiss, 0.05, 1.0, 1, 0.10, Synth.Wave.NOISE, 0.15, 0.35);
                Synth.bandPass(hiss, 3600, 0.8);
                Synth.mix(s, hiss, 0, 0.6);
                Synth.lowPass(s, 4200);
                Synth.fadeEnds(s, 0.01);
                return s;
            }

            case LOOSE_IRON: {
                // Rings settling against each other, a rim rocking on a stone: thin, inharmonic, soon over.
                s = Synth.buffer(1.2);
                double[] parts = {1.0, 2.32, 3.87, 5.41};
                double when = 0.02, f = 760 + 130 * take;
                for (int k = 0; k < 4 + take % 2; k++) {
                    double force = 0.55 * Math.pow(0.68, k), g = f * (0.94 + 0.12 * r.nextDouble());
                    for (int p = 0; p < parts.length; p++) {
                        Synth.tone(s, when, 0.35, g * parts[p], force / (1 + 1.3 * p), Synth.Wave.SINE, 0.0008, 0.075 / (1 + 0.6 * p));
                    }
                    tick(s, when, 0.002, 0.25 * force, r);
                    when += 0.21 * Math.pow(0.74, k) + 0.015;
                }
                Synth.lowPass(s, 5600);
                Synth.fadeEnds(s, 0.01);
                return s;
            }

            case BEND: {
                // Yew under load: small dry creaks, closer together as the string comes back.
                s = Synth.buffer(0.55);
                double when = 0.02;
                for (int k = 0; k < 19; k++) {
                    double u = k / 18.0;
                    double f = 420 + 260 * u + 40 * r.nextDouble();
                    knock(s, when, f, 0.30 + 0.45 * u, 0.007);
                    tick(s, when, 0.0015, 0.20 + 0.2 * u, r);
                    when += 0.036 - 0.020 * u + 0.003 * r.nextDouble();
                }
                Synth.bandPass(s, 1050 + 120 * take, 0.6);
                Synth.lowPass(s, 3600);
                Synth.fadeEnds(s, 0.01);
                return s;
            }

            case HAMMER: {
                // Raising a roof: mallet on timber, a few blows, each a
                // short wooden knock.
                s = Synth.buffer(1.2);
                double[] at = {0.0, 0.32, 0.62, 0.95};
                for (int i = 0; i < at.length; i++) {
                    float[] hit = Synth.buffer(0.05);
                    Synth.tone(hit, 0, 0.03, 1, 0.8, Synth.Wave.NOISE, 0.0003, 0.004);
                    Synth.bandPass(hit, 2200, 2);
                    Synth.mix(s, hit, at[i], 1.0);
                    knock(s, at[i], 190 + i * 6, 0.8, 0.04);
                    knock(s, at[i], 520, 0.3, 0.015);
                }
                Synth.reverb(s, 0.5, 0.5, 0.2, false);
                return s;
            }

            case COO:
            default: {
                // Pigeon: two soft hollow coos.
                s = Synth.buffer(0.9);
                Synth.voiced(s, 0.0, 0.3, 320, new double[]{1.0, 0.15}, 18, 0.03, 0.05, 6,
                        0.2, 0.4, 0.15, 0.6);
                Synth.voiced(s, 0.38, 0.4, 300, new double[]{1.0, 0.15}, 18, 0.03, 0.08, 6,
                        0.2, 0.5, 0.15, 0.6);
                Synth.lowPass(s, 1400);
                return s;
            }
        }
    }
}
