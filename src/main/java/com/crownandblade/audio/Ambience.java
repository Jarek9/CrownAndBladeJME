package com.crownandblade.audio;

import com.crownandblade.core.GameClock;
import com.crownandblade.world.Fauna;
import com.crownandblade.world.Weather;
import com.jme3.audio.AudioNode;
import java.util.Random;

/**
 * The sound of the place itself.
 *
 * Two kinds of thing. Beds are loops that are always running and only ever
 * fade: the breeze over the grass, rain, a blizzard, the din of a battle, a
 * camp fire, the tramp of the column. One-shots are the living region
 * scheduled from what is actually alive - sheep, birds in season - in real
 * seconds, so speed forty does not turn a pastoral scene into gunfire.
 *
 * What the camera sees decides the mix: zoomed out over the region the wind
 * rises and the small sounds fall away; zoomed in on a village its sheep and
 * its fire come forward.
 */
public final class Ambience {

    private final Random rng = new Random();

    private float birdTimer = 2f;
    private float wingTimer = 9f;

    private enum Bed { BREEZE, RAIN, STORM, BATTLE, CAMP, MARCH, CICADAS, SURF, RIVER, LEAVES, FROGS, VILLAGE, MARKET, CRICKETS,
        /** Wind in conifers, wind over bare heights, a sea breaking on rock, a field in flower; a battle given back by the slopes. */
        PINES, HEIGHTS, BREAKERS, MEADOW, BATTLE_ROLL,
        /** Ripe corn rubbing in the wind; rain on roofs, and on water; houses on fire. */
        CORN, RAIN_ROOF, RAIN_WATER, BLAZE,
        /** Bees about their hives. */
        HIVES,
        /** Lute, pipe and tabor at a harvest home. */
        FEAST,
        /** White water, and a fall. */
        RAPIDS,
        MARCH_MUD, MARCH_STONE, MARCH_SNOW, MARCH_WATER }

    private final AudioNode[] beds = new AudioNode[Bed.values().length];
    private final float[] targets = new float[Bed.values().length];
    private final float[] levels = new float[Bed.values().length];
    /** Where each bed is heard from, -1 left .. 1 right, eased toward its target. */
    private final float[] pans = new float[Bed.values().length];
    private final float[] panTargets = new float[Bed.values().length];
    private float gustTime;

    private float closeness = 0.5f, battle, camp, march;
    /** What the view takes in, each 0..1: surf on a shore, running river, woods, fen, a village. */
    private float shore, river, woods, fen, village, market;
    private float villageTimer = 6f;
    private final Wildlife wildlife = new Wildlife(new Random());
    private float rocks, walls;

    /**
     * The lie of the land in view, each a share 0..1 and a side -1..1:
     * conifers, bare heights, open fields, and how much of the shore is rock.
     */
    public void setLand(float pines, float pinesPan, float heights, float heightsPan, float open, float openPan,
                        float rocks) {
        wildlife.place(Wildlife.PINE, pines, pinesPan);
        wildlife.place(Wildlife.HEIGHT, heights, heightsPan);
        wildlife.place(Wildlife.OPEN, open, openPan);
        this.rocks = clamp(rocks);
        panTargets[Bed.PINES.ordinal()] = pinesPan;
        panTargets[Bed.HEIGHTS.ordinal()] = heightsPan * 0.6f;
        panTargets[Bed.MEADOW.ordinal()] = openPan;
    }

    /** How strongly the land answers a sound just here, 0..1, and from which side (Echoes). */
    public void setWalls(float gain, float pan) {
        walls = clamp(gain);
        panTargets[Bed.BATTLE_ROLL.ordinal()] = pan;
    }

    /**
     * The place in view: how much of it is a shore with the sea breaking on
     * it, a river, woodland, fen, and how near a village is. The beds of each
     * swell and fade as the camera moves, so the land sounds like what it is.
     */
    /**
     * Which side of the screen each place sound comes from, -1 left .. 1
     * right: the sea on the left of the view is heard on the left.
     */
    public void setPlacePans(float shore, float river, float woods, float fen, float village) {
        panTargets[Bed.SURF.ordinal()] = shore;
        panTargets[Bed.BREAKERS.ordinal()] = shore;
        wildlife.place(Wildlife.SHORE, this.shore, shore);
        wildlife.place(Wildlife.WOOD, this.woods, woods);
        wildlife.place(Wildlife.FEN, this.fen, fen);
        panTargets[Bed.RIVER.ordinal()] = river;
        panTargets[Bed.LEAVES.ordinal()] = woods;
        panTargets[Bed.FROGS.ordinal()] = fen;
        panTargets[Bed.VILLAGE.ordinal()] = village;
    }

    /** Which side the fighting is heard from, -1 left .. 1 right. */
    public void setBattlePan(float pan) {
        panTargets[Bed.BATTLE.ordinal()] = pan;
    }

    /** How near the view is to a market's stalls, 0..1, and which side they are on. */
    public void setMarket(float value, float pan) {
        market = clamp(value);
        panTargets[Bed.MARKET.ordinal()] = pan;
    }

    public void setPlace(float shore, float river, float woods, float fen, float village) {
        this.shore = clamp(shore);
        this.river = clamp(river);
        this.woods = clamp(woods);
        this.fen = clamp(fen);
        this.village = clamp(village);
    }

    /** 0 zoomed right out .. 1 zoomed right in. */
    public void setCloseness(float value) {
        closeness = clamp(value);
    }

    /**
     * How high the camera flies above the land, 0 on it .. 1 high over the
     * whole region, for the opening flight: up there the wind is loud and
     * high-pitched and the land below is hardly heard; coming down, the wind
     * drops and the shore, the woods, the birds and the camp come up.
     */
    public void setAltitude(float value) {
        altitude = clamp(value);
    }

    /** The wind where the view is, 0 calm .. 1 a gale, and whether a gust is passing, 0..1. */
    public void setWind(float strength, float gust) {
        windHere = clamp(strength);
        gustHere = clamp(gust);
    }

    private float windHere = 0.2f, gustHere = 0.5f, gustHeard = 0.5f;

    private float drip, dripTimer;

    /** How much water is still to come off the leaves after rain, 0..1. */
    public void setDrip(float amount) {
        drip = clamp(amount);
    }

    private float night, dawn, cockTimer = 2f, owlTimer = 6f;

    /** 0 day .. 1 night, and 0..1..0 as the day breaks (render.Daylight). */
    public void setHour(float night, float dawn) {
        this.night = clamp(night);
        this.dawn = clamp(dawn);
    }

    private float altitude;
    private boolean flying;
    private float landedFor;

    /** How much fighting is in earshot, 0..1. */
    public void setBattle(float value) {
        battle = clamp(value);
    }

    /** A camp fire in view, 0..1 by how close. */
    public void setCamp(float value) {
        camp = clamp(value);
    }

    /** How near the view is to standing corn, 0..1, the drier the louder, and which side it is on. */
    public void setCorn(float value, float pan) {
        corn = clamp(value);
        panTargets[Bed.CORN.ordinal()] = pan;
    }

    /** Houses on fire in earshot, 0..1, and which side they are on. */
    public void setBlaze(float value, float pan) {
        blaze = clamp(value);
        panTargets[Bed.BLAZE.ordinal()] = pan;
    }

    /** How near bees at their hives are, 0..1, and which side they are on. */
    public void setHives(float value, float pan) {
        hives = clamp(value);
        panTargets[Bed.HIVES.ordinal()] = pan;
    }

    private float rapids;

    /** How near white water is, 0..1, a fall nearer than a riffle, and which side it is on. */
    public void setRapids(float value, float pan) {
        rapids = clamp(value);
        panTargets[Bed.RAPIDS.ordinal()] = pan;
    }

    /** How near the players of a village feast are, 0..1, and which side they are on. */
    public void setFeast(float value, float pan) {
        feast = clamp(value);
        panTargets[Bed.FEAST.ordinal()] = pan;
    }

    private float corn, blaze, hives, feast;

    /** What the column is walking on, for the sound of its feet. */
    public enum Ground { GRASS, MUD, STONE, SNOW, WATER }

    private Ground ground = Ground.GRASS;

    /** The player's column on the move in view, 0..1. */
    public void setMarch(float value) {
        march = clamp(value);
    }

    /** The player's column on the move in view, 0..1, and the ground underfoot. */
    public void setMarch(float value, Ground underfoot) {
        march = clamp(value);
        ground = underfoot == null ? Ground.GRASS : underfoot;
    }

    /**
     * Silences and releases every bed. Must be called when leaving a battle:
     * a looping node outlives the scene that started it.
     */
    public void stop() {
        for (int i = 0; i < beds.length; i++) {
            if (beds[i] != null) {
                beds[i].stop();
                beds[i] = null;
            }
            levels[i] = 0f;
        }
    }

    public void update(float tpf, Fauna fauna, GameClock.Season season, Weather weather) {
        boolean rain = weather != null && weather.kind() == Weather.Kind.RAIN;
        boolean snow = weather != null && weather.kind() == Weather.Kind.SNOW;
        float storm = weather == null ? 0f : weather.intensity();
        float far = 1f - closeness;

        targets[Bed.BREEZE.ordinal()] = 0.030f + 0.055f * windHere + 0.05f * far + (season == GameClock.Season.WINTER ? 0.02f : 0f)
                + 0.11f * altitude;
        targets[Bed.RAIN.ordinal()] = rain ? storm * (0.05f + 0.03f * closeness) : 0f;
        targets[Bed.STORM.ordinal()] = snow ? storm * 0.08f : 0f;
        targets[Bed.BATTLE.ordinal()] = battle * (0.10f + 0.10f * closeness);
        targets[Bed.CAMP.ordinal()] = camp * 0.14f;
        targets[Bed.BLAZE.ordinal()] = blaze * (0.06f + 0.11f * closeness);
        targets[Bed.RAPIDS.ordinal()] = rapids * (0.012f + 0.085f * closeness) * (season == GameClock.Season.WINTER ? 0.6f : 1f);
        targets[Bed.HIVES.ordinal()] = season == GameClock.Season.WINTER ? 0f : hives * closeness * 0.045f * (season == GameClock.Season.AUTUMN ? 0.4f : 1f);
        targets[Bed.FEAST.ordinal()] = feast * (0.05f + 0.17f * closeness) * (1f - 0.7f * battle);
        targets[Bed.CORN.ordinal()] = corn * closeness * 0.095f * (0.15f + 0.95f * windHere) * (rain ? 0.6f : 1f);
        // What the rain falls on, close to: a patter on thatch and shingles, a ringing on water.
        targets[Bed.RAIN_ROOF.ordinal()] = rain ? storm * village * closeness * 0.075f : 0f;
        targets[Bed.RAIN_WATER.ordinal()] = rain ? storm * Math.max(river, Math.max(fen, shore * 0.7f)) * closeness * 0.070f : 0f;
        panTargets[Bed.RAIN_ROOF.ordinal()] = panTargets[Bed.VILLAGE.ordinal()];
        panTargets[Bed.RAIN_WATER.ordinal()] = panTargets[(river >= Math.max(fen, shore) ? Bed.RIVER : fen >= shore ? Bed.FROGS : Bed.SURF).ordinal()];
        // The feet change with the ground: a soft tramp on turf, a suck and
        // slap in mud, a clatter on cobbles and bridge planks, a crunch in
        // snow, a wading slosh through a ford. One bed fades into the next,
        // each levelled to the same loudness as the turf.
        float feet = march * (0.03f + 0.07f * closeness);
        targets[Bed.MARCH.ordinal()] = ground == Ground.GRASS ? feet : 0f;
        targets[Bed.MARCH_MUD.ordinal()] = ground == Ground.MUD ? feet * 0.85f : 0f;
        targets[Bed.MARCH_STONE.ordinal()] = ground == Ground.STONE ? feet * 1.3f : 0f;
        targets[Bed.MARCH_SNOW.ordinal()] = ground == Ground.SNOW ? feet * 1.25f : 0f;
        targets[Bed.MARCH_WATER.ordinal()] = ground == Ground.WATER ? feet * 0.95f : 0f;
        // The sound of a Powermonger summer: the dry, endless shimmer of
        // cicadas in the grass. It hushes under rain, and the battle din and
        // the wind from high up push it back without ever quite silencing it.
        targets[Bed.CICADAS.ordinal()] = season == GameClock.Season.SUMMER && !rain && !snow
                ? (0.028f + 0.050f * closeness) * (1f - 0.6f * battle) * (1f - night) : 0f;
        // And of its night: crickets, from the last of spring until the frosts.
        targets[Bed.CRICKETS.ordinal()] = season != GameClock.Season.WINTER && !rain && !snow
                ? night * (0.016f + 0.030f * closeness) * (1f - 0.6f * battle)
                * (season == GameClock.Season.SUMMER ? 1f : 0.6f) : 0f;

        boolean warm = season == GameClock.Season.SPRING || season == GameClock.Season.SUMMER;
        // The place: waves on the beach, the stream, leaves, frogs in the
        // reeds, the murmur of a village. Small places want a close view;
        // the sea is heard from higher up.
        float sea = shore * (0.05f + 0.07f * closeness) * (1f + 0.4f * storm);
        targets[Bed.SURF.ordinal()] = sea * (1f - 0.65f * rocks);
        targets[Bed.BREAKERS.ordinal()] = sea * rocks * 1.1f;
        targets[Bed.RIVER.ordinal()] = river * (0.015f + 0.075f * closeness);
        // Conifers sigh the year round, and most in a wind; the bare tops
        // whistle; a field hums while there are flowers in it.
        float pines = wildlife.share(Wildlife.PINE), heights = wildlife.share(Wildlife.HEIGHT);
        targets[Bed.PINES.ordinal()] = pines * (0.012f + 0.045f * closeness) * (0.6f + 0.9f * windHere);
        targets[Bed.HEIGHTS.ordinal()] = heights * (0.030f + 0.030f * closeness) * (0.55f + 0.9f * windHere)
                * (season == GameClock.Season.WINTER ? 1.25f : 1f);
        targets[Bed.MEADOW.ordinal()] = warm && !rain && !snow ? wildlife.share(Wildlife.OPEN)
                * (0.004f + 0.030f * closeness) * (1f - night) * (1f - 0.8f * battle) : 0f;
        targets[Bed.BATTLE_ROLL.ordinal()] = targets[Bed.BATTLE.ordinal()] * Math.min(0.7f, walls * 1.5f);
        targets[Bed.LEAVES.ordinal()] = Math.max(0f, woods - 0.75f * pines) * (0.01f + 0.05f * closeness)
                * (season == GameClock.Season.WINTER ? 0.5f : 1f) * (1f + 0.5f * storm);
        targets[Bed.FROGS.ordinal()] = warm && !snow ? fen * (0.01f + 0.06f * closeness) * (rain ? 1.3f : 1f) : 0f;
        targets[Bed.VILLAGE.ordinal()] = village * (0.01f + 0.05f * closeness) * (1f - 0.7f * battle);
        targets[Bed.MARKET.ordinal()] = market * (0.01f + 0.07f * closeness) * (1f - 0.8f * battle);
        if (altitude > 0f) {
            // High over the land only the wind is heard.
            float below = 1f - altitude;
            for (Bed b : new Bed[] {Bed.SURF, Bed.RIVER, Bed.LEAVES, Bed.FROGS, Bed.VILLAGE, Bed.MARKET, Bed.CICADAS, Bed.CRICKETS, Bed.CAMP,
                    Bed.PINES, Bed.HEIGHTS, Bed.BREAKERS, Bed.MEADOW, Bed.CORN, Bed.RAIN_ROOF, Bed.RAIN_WATER, Bed.BLAZE, Bed.HIVES, Bed.FEAST, Bed.RAPIDS}) {
                targets[b.ordinal()] *= below * below;
            }
        }

        // Keep the quick mix a moment after landing, so the ground comes up
        // with the camera rather than seconds after it.
        flying = altitude > 0f || (flying && (landedFor += tpf) < 1.5f);
        if (altitude > 0f) {
            landedFor = 0f;
        }
        gustTime += tpf;
        gustHeard += (gustHere - gustHeard) * Math.min(1f, tpf * 2f);
        // Heard as it is seen to pass over the middle of the view.
        float gust = 0.50f + 0.45f * gustHeard + 0.06f * (float) Math.sin(gustTime * 1.13 + 1.7);
        float master = Sfx.volume();
        for (Bed b : Bed.values()) {
            int i = b.ordinal();
            // Weather and battle swell and ebb slowly; the march stops with
            // the men.
            boolean feetBed = b == Bed.MARCH || b.ordinal() >= Bed.MARCH_MUD.ordinal();
            float rate = feetBed ? 2.5f : (b == Bed.BATTLE ? 0.8f
                    : (b.ordinal() >= Bed.SURF.ordinal() ? 0.9f : 0.35f));
            if (altitude > 0f || flying) {
                // The flight is quick: the mix keeps up with the camera.
                rate = Math.max(rate, 2.2f);
            }
            levels[i] += (targets[i] - levels[i]) * Math.min(1f, tpf * rate);
            if (levels[i] > 0.002f && beds[i] == null) {
                float[] data = ready(b);
                if (data == null) {
                    continue;
                }
                beds[i] = Synth.node(data, true);
                // Placed round the ear like the panned one-shots, so a bed
                // can come from one side; distance never quietens it.
                beds[i].setPositional(true);
                beds[i].setReverbEnabled(false);
                beds[i].setRefDistance(100000f);
                beds[i].setMaxDistance(1000000f);
                beds[i].setVolume(0f);
                beds[i].play();
            }
            if (beds[i] != null) {
                pans[i] += (panTargets[i] - pans[i]) * Math.min(1f, tpf * 1.5f);
                place(beds[i], pans[i]);
                float shape = (b == Bed.BREEZE || b == Bed.STORM || b == Bed.HEIGHTS) ? gust
                        : b == Bed.PINES ? 0.45f + 0.80f * gustHeard
                        : b == Bed.LEAVES ? 0.55f + 0.75f * gustHeard
                        : b == Bed.CORN ? 0.30f + 1.05f * gustHeard
                        : (b == Bed.RAIN ? 0.85f + 0.15f * gust : 1f);
                beds[i].setVolume(levels[i] * master * shape);
                if (b == Bed.BREEZE || b == Bed.STORM) {
                    beds[i].setPitch(0.88f + 0.22f * gust + (b == Bed.BREEZE ? 0.25f * altitude : 0f));
                }
            }
        }

        if (fauna == null) {
            return;
        }
        // Small sounds belong to the close view.
        float near = 0.25f + 0.75f * closeness;

        birdTimer -= tpf;
        if (birdTimer <= 0f) {
            boolean song = season == GameClock.Season.SPRING || season == GameClock.Season.SUMMER;
            // Small birds keep to trees, hedges and gardens: few over bare rock or the sea.
            float cover = Math.min(1f, 0.2f + woods + village * 0.7f + 0.5f * wildlife.share(Wildlife.OPEN));
            if (song && !rain && !snow && night < 0.5f && rng.nextFloat() < cover) {
                Sfx.play(Sfx.Cue.CHIRP, near * (0.5f + 0.5f * cover),
                        panTargets[Bed.LEAVES.ordinal()] * 0.5f + rng.nextFloat() - 0.5f);
                // Birds answer each other: sometimes a second call follows.
                birdTimer = rng.nextFloat() < 0.35f + 0.4f * dawn ? 0.6f + rng.nextFloat()
                        : (3.5f + rng.nextFloat() * 6f) * (1f - 0.6f * dawn);
            } else {
                birdTimer = 14f + rng.nextFloat() * 10f;
            }
        }

        float[] call = altitude > 0.3f ? null : wildlife.next(tpf, season, night, dawn, rain, snow, windHere, battle);
        if (call != null) {
            Sfx.play(Sfx.Cue.values()[(int) call[0]], call[1] * (0.4f + 0.6f * near), call[2]);
        }

        cockTimer -= tpf;
        if (dawn > 0.4f && village > 0.1f && cockTimer <= 0f) {
            Sfx.play(Sfx.Cue.COCK, village * near, rng.nextFloat() * 0.8f - 0.4f);
            cockTimer = 5f + rng.nextFloat() * 9f;
        }
        dripTimer -= tpf;
        if (drip > 0.15f && !rain && !snow && dripTimer <= 0f) {
            // Leaves and eaves go on dripping when the rain is over.
            float under = Math.max(woods, village * 0.8f);
            if (under > 0.08f) {
                Sfx.play(Sfx.Cue.DRIP, Math.min(1f, 0.3f + under) * near * (0.4f + 0.6f * rng.nextFloat()),
                        rng.nextFloat() * 1.6f - 0.8f);
            }
            dripTimer = (0.25f + rng.nextFloat() * 1.3f) / Math.max(0.25f, drip);
        }
        owlTimer -= tpf;
        if (night > 0.7f && woods > 0.08f && !rain && owlTimer <= 0f) {
            Sfx.play(Sfx.Cue.OWL, Math.min(1f, 0.35f + woods) * near, rng.nextFloat() * 1.4f - 0.7f);
            owlTimer = 14f + rng.nextFloat() * 22f;
        }

        // A village close by: an axe, a mallet. Its dog barks for itself (BeastSounds).
        villageTimer -= tpf;
        if (villageTimer <= 0f) {
            if (village > 0.15f && closeness > 0.3f && night < 0.6f) {
                float g = village * near * 0.8f;
                float pick = rng.nextFloat();
                Sfx.play(pick < 0.55f ? Sfx.Cue.CHOP : Sfx.Cue.HAMMER, g);
            }
            villageTimer = 7f + rng.nextFloat() * 12f;
        }

        wingTimer -= tpf;
        if (wingTimer <= 0f) {
            Sfx.play(Sfx.Cue.WING, near);
            wingTimer = 35f + rng.nextFloat() * 40f;
        }
    }

    /** Sets a positional bed one unit from the ear, toward its pan. */
    private static void place(AudioNode node, float pan) {
        com.jme3.audio.Listener ear = Sfx.listener();
        if (ear == null) {
            return;
        }
        // Never fully to one side: the other ear still hears it.
        float p = Math.max(-1f, Math.min(1f, pan)) * 0.75f;
        com.jme3.math.Vector3f at = ear.getLocation().clone()
                .addLocal(ear.getLeft().mult(-p))
                .addLocal(ear.getDirection().mult((float) Math.sqrt(1.0 - p * p)));
        node.setLocalTranslation(at);
        node.updateGeometricState();
    }

    private static float clamp(float v) {
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }

    // --------------------------------------------------------------- beds

    private static final float[][] CACHE = new float[Bed.values().length][];
    private static volatile boolean started;

    /**
     * Renders every bed on a background thread. Called at start-up so the
     * first battle does not stall while its din is synthesised.
     */
    public static void prepare() {
        if (started) {
            return;
        }
        started = true;
        Thread t = new Thread(() -> {
            for (Bed b : Bed.values()) {
                float[] data = samples(b);
                synchronized (CACHE) {
                    CACHE[b.ordinal()] = data;
                }
            }
        }, "ambience");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    private static float[] ready(Bed b) {
        prepare();
        synchronized (CACHE) {
            return CACHE[b.ordinal()];
        }
    }

    private static float[] samples(Bed bed) {
        switch (bed) {
            case BREEZE:
                return breeze();
            case RAIN:
                return rain();
            case STORM:
                return storm();
            case BATTLE:
                return battle();
            case CAMP:
                return camp();
            case CRICKETS:
                return crickets();
            case CICADAS:
                return cicadas();
            case SURF:
                return surf();
            case RIVER:
                return river();
            case LEAVES:
                return leaves();
            case FROGS:
                return frogs();
            case VILLAGE:
                return village();
            case MARKET:
                return market();
            case PINES:
                return pines();
            case HEIGHTS:
                return heights();
            case BREAKERS:
                return breakers();
            case MEADOW:
                return meadow();
            case BATTLE_ROLL:
                return battleRoll();
            case CORN:
                return corn();
            case RAIN_ROOF:
                return rainOnRoofs();
            case RAIN_WATER:
                return rainOnWater();
            case BLAZE:
                return blaze();
            case HIVES:
                return hives();
            case FEAST:
                return feastTune();
            case RAPIDS:
                return whiteWater();
            case MARCH_MUD:
                return marchMud();
            case MARCH_STONE:
                return marchStone();
            case MARCH_SNOW:
                return marchSnow();
            case MARCH_WATER:
                return marchWater();
            case MARCH:
            default:
                return march();
        }
    }

    /**
     * Wind in conifers: needles do not rustle, they sigh - one long breath
     * of the whole wood, darker than leaves, brightening as it swells.
     */
    private static float[] pines() {
        double len = 16.0;
        float[] low = Synth.buffer(len), high = Synth.buffer(len);
        Synth.tone(low, 0, len, 1, 1.0, Synth.Wave.NOISE, 0.001, 300);
        System.arraycopy(low, 0, high, 0, low.length);
        Synth.bandPass(low, 520, 0.7);
        Synth.bandPass(high, 1350, 0.8);
        double w = 2 * Math.PI / len;
        for (int i = 0; i < low.length; i++) {
            double t = i / (double) Synth.RATE;
            double breath = 0.5 + 0.32 * Math.sin(w * 2 * t + 0.5) + 0.18 * Math.sin(w * 5 * t + 2.2);
            breath = Math.max(0.08, breath);
            low[i] = (float) (low[i] * breath * 1.2 + high[i] * breath * breath * 0.9);
        }
        Synth.fadeEnds(low, 0.25);
        Synth.normalize(low, 0.55f);
        return low;
    }

    /** The bare tops: a hollow wind that finds two or three notes among the rocks, and never holds one. */
    private static float[] heights() {
        double len = 18.0;
        float[] body = Synth.buffer(len);
        Synth.tone(body, 0, len, 1, 1.0, Synth.Wave.NOISE, 0.001, 300);
        double[] notes = {330, 495, 740};
        float[][] sung = new float[notes.length][];
        for (int k = 0; k < notes.length; k++) {
            sung[k] = body.clone();
            Synth.bandPass(sung[k], notes[k], 11);
        }
        Synth.lowPass(body, 420);
        double w = 2 * Math.PI / len;
        for (int i = 0; i < body.length; i++) {
            double t = i / (double) Synth.RATE;
            double v = body[i] * (0.62 + 0.25 * Math.sin(w * 3 * t) + 0.13 * Math.sin(w * 7 * t + 1.1));
            for (int k = 0; k < notes.length; k++) {
                double up = Math.max(0, Math.sin(w * (2 + k) * t + k * 2.1) * Math.sin(w * (5 - k) * t + 0.7));
                v += sung[k][i] * up * (2.6 - 0.5 * k);
            }
            body[i] = (float) v;
        }
        Synth.fadeEnds(body, 0.3);
        Synth.normalize(body, 0.55f);
        return body;
    }

    /**
     * The sea on rock: a wave does not roll in here, it strikes - a boom in
     * the hollows under the cliff, the spray going up, and water pouring
     * back out of the cracks. The blows come unevenly.
     */
    private static float[] breakers() {
        Random r = new Random(307);
        double len = 19.0;
        float[] out = Synth.buffer(len);
        float[] wash = Synth.buffer(len);
        Synth.tone(wash, 0, len, 1, 1.0, Synth.Wave.NOISE, 0.001, 300);
        float[] spray = wash.clone(), under = wash.clone();
        Synth.lowPass(under, 240);
        Synth.bandPass(wash, 800, 0.5);
        Synth.bandPass(spray, 3000, 0.6);
        double[] blows = {1.0, 5.6, 9.1, 14.2};
        double[] force = {1.0, 0.65, 0.85, 0.7};
        for (int i = 0; i < out.length; i++) {
            double t = i / (double) Synth.RATE, a = 0.10, b = 0, c = 0.35;
            for (int k = 0; k < blows.length; k++) {
                double since = t - blows[k];
                if (since < 0) {
                    // It draws back and gathers before each one.
                    c += force[k] * 0.35 * Math.exp(since / 0.7);
                    continue;
                }
                double hit = Math.min(1, since / 0.05);
                a += force[k] * hit * Math.exp(-since / 1.5);
                b += force[k] * Math.min(1, since / 0.14) * Math.exp(-since / 0.55);
                c += force[k] * hit * Math.exp(-since / 0.6);
            }
            out[i] = (float) (under[i] * c * 2.4 + wash[i] * a * 0.9 + spray[i] * b * 0.6);
        }
        for (int k = 0; k < blows.length; k++) {
            Synth.drum(out, blows[k], 46 + 8 * r.nextDouble(), 0.30 * force[k], 0.28, 0.5, r.nextLong());
        }
        Synth.reverb(out, 0.75, 0.6, 0.18, true);
        Synth.fadeEnds(out, 0.2);
        Synth.normalize(out, 0.6f);
        return out;
    }

    /** A field in flower: bees going by, near and less near, and grasshoppers winding themselves up. */
    private static float[] meadow() {
        Random r = new Random(331);
        double len = 17.0;
        float[] out = Synth.buffer(len);
        for (int bee = 0; bee < 6; bee++) {
            double at = 0.4 + bee * 2.6 + r.nextDouble(), long_ = 1.6 + r.nextDouble() * 1.4, f = 185 + r.nextDouble() * 60;
            float[] one = Synth.buffer(long_);
            double turn = 0;
            for (int i = 0; i < one.length; i++) {
                double u = i / (double) one.length, t = i / (double) Synth.RATE;
                // It passes: a little sharp coming, a little flat going.
                double pitch = f * (1.03 - 0.06 / (1 + Math.exp(-(u - 0.5) * 14))) * (1 + 0.012 * Math.sin(2 * Math.PI * 9 * t));
                turn += 2 * Math.PI * pitch / Synth.RATE;
                double env = Math.pow(Math.sin(Math.PI * u), 3);
                one[i] = (float) (env * (Math.sin(turn) + 0.7 * Math.sin(2 * turn) + 0.45 * Math.sin(3 * turn)
                        + 0.25 * Math.sin(5 * turn)));
            }
            Synth.mix(out, one, Math.min(at, len - long_ - 0.1), 0.16 + 0.16 * r.nextDouble());
        }
        float[] legs = Synth.buffer(len);
        for (int k = 0; k < 7; k++) {
            double at = r.nextDouble() * (len - 2.0), size = 0.25 + 0.5 * r.nextDouble();
            for (double t = 0; t < 1.3; t += 0.045) {
                Synth.tone(legs, at + t, 0.03, 1, size * Math.sin(Math.PI * t / 1.3), Synth.Wave.NOISE, 0.003, 0.008);
            }
        }
        Synth.bandPass(legs, 6200, 2.0);
        Synth.mix(out, legs, 0, 0.8);
        Synth.fadeEnds(out, 0.2);
        Synth.normalize(out, 0.5f);
        return out;
    }

    /** Ripe corn: ears brushing ears, dry and high, in waves that run across and die away. */
    private static float[] corn() {
        Random r = new Random(347);
        double len = 15.0;
        float[] low = Synth.buffer(len);
        Synth.tone(low, 0, len, 1, 1.0, Synth.Wave.NOISE, 0.001, 300);
        float[] high = low.clone(), ears = Synth.buffer(len);
        Synth.bandPass(low, 2300, 0.6);
        Synth.bandPass(high, 5200, 0.8);
        for (int k = 0; k < 1500; k++) {
            Synth.tone(ears, r.nextDouble() * (len - 0.05), 0.012, 1, 0.15 + 0.55 * r.nextDouble() * r.nextDouble(), Synth.Wave.NOISE, 0.001, 0.003);
        }
        Synth.bandPass(ears, 4100, 1.2);
        double w = 2 * Math.PI / len;
        for (int i = 0; i < low.length; i++) {
            double t = i / (double) Synth.RATE;
            double wave = 0.5 + 0.30 * Math.sin(w * 4 * t + 0.4) + 0.20 * Math.sin(w * 7 * t + 1.9);
            low[i] = (float) ((low[i] * 0.55 + high[i] * 0.60 * wave + ears[i] * 1.5) * (0.2 + 0.8 * wave * wave));
        }
        Synth.fadeEnds(low, 0.25);
        Synth.normalize(low, 0.5f);
        return low;
    }

    /** Rain on straw and shingles, from under the eaves: a dull patter, and the run-off dropping into its own puddles. */
    private static float[] rainOnRoofs() {
        Random r = new Random(353);
        double len = 11.0;
        float[] out = Synth.buffer(len), taps = Synth.buffer(len);
        Synth.tone(out, 0, len, 1, 0.55, Synth.Wave.NOISE, 0.001, 300);
        Synth.bandPass(out, 640, 0.5);
        for (int k = 0; k < 1300; k++) {
            double at = r.nextDouble() * (len - 0.1), f = 240 + 620 * r.nextDouble() * r.nextDouble(), size = r.nextDouble();
            Synth.tone(taps, at, 0.030, f, 0.10 + 0.30 * size * size, Synth.Wave.SINE, 0.0008, 0.006);
            Synth.tone(taps, at, 0.008, 1, 0.06 + 0.16 * size, Synth.Wave.NOISE, 0.0004, 0.002);
        }
        Synth.lowPass(taps, 2600);
        Synth.highPass(taps, 110);
        Synth.mix(out, taps, 0, 1.0);
        // Four places under the eaves, each dripping at a pace of its own.
        for (int e = 0; e < 4; e++) {
            double gap = 0.41 + 0.17 * e, f = 900 + 260 * e;
            for (double at = 0.1 + 0.07 * e; at < len - 0.2; at += gap * (0.85 + 0.3 * r.nextDouble())) {
                Synth.sweep(out, at, 0.040, f, f * 1.7, 0.20, Synth.Wave.SINE);
            }
        }
        Synth.fadeEnds(out, 0.25);
        Synth.normalize(out, 0.6f);
        return out;
    }

    /** Rain on open water: every drop shuts a bubble in, and each bubble rings. */
    private static float[] rainOnWater() {
        Random r = new Random(359);
        double len = 10.0;
        float[] out = Synth.buffer(len);
        Synth.tone(out, 0, len, 1, 0.40, Synth.Wave.NOISE, 0.001, 300);
        Synth.bandPass(out, 5200, 0.6);
        for (int k = 0; k < 1500; k++) {
            double size = r.nextDouble(), f = 3400 - 2500 * Math.sqrt(size) + 500 * r.nextDouble();
            Synth.sweep(out, r.nextDouble() * (len - 0.1), 0.014 + 0.030 * size, f, f * (1.15 + 0.5 * size), 0.05 + 0.17 * size * size, Synth.Wave.SINE);
        }
        Synth.lowPass(out, 6500);
        Synth.fadeEnds(out, 0.25);
        Synth.normalize(out, 0.55f);
        return out;
    }

    /** Beats of the dance, in seconds: two of them to a dancer's step (Revel). */
    private static final double DANCE_BEAT = 0.46;
    /**
     * The tune, in eighths, as degrees of the Dorian scale over D; -9 holds the
     * note before. Two halves of eight bars, each played twice with another ending.
     */
    private static final int[][] DANCE_TUNE = {
        {4, 4, 5, 4, 3, 2, 3, 4}, {2, -9, 1, 2, 0, -9, 0, 1}, {2, 2, 3, 2, 1, 0, 1, 2}, {1, -9, 0, -1, 0, 1, 2, 3},
        {4, 4, 5, 4, 3, 2, 3, 4}, {2, -9, 1, 2, 0, -9, 0, 1}, {2, 3, 4, 2, 3, 1, 2, -1}, {0, -9, 0, 0, 0, -9, -9, -9},
        {7, -9, 7, 6, 5, 6, 7, 5}, {4, -9, 4, 5, 6, 5, 4, 3}, {5, -9, 5, 4, 3, 4, 5, 3}, {2, -9, 2, 3, 4, 3, 2, 1},
        {7, -9, 7, 6, 5, 6, 7, 5}, {4, -9, 4, 5, 6, 5, 4, 3}, {2, 3, 4, 2, 3, 1, 2, -1}, {0, -9, 0, 0, 0, -9, -9, -9}};
    /** What the lute strikes under each bar. */
    private static final int[] DANCE_CHORDS = {0, 0, 6, 3, 0, 0, 4, 0, 0, 4, 3, 0, 0, 4, 4, 0};

    private static double dorian(int degree, double base) {
        int[] steps = {0, 2, 3, 5, 7, 9, 10};
        return base * Math.pow(2, Math.floorDiv(degree, 7) + steps[Math.floorMod(degree, 7)] / 12.0);
    }

    /** A dance on a green: pipe over lute and tabor, clapped to in the second half. */
    private static float[] feastTune() {
        Random r = new Random(379);
        int bars = DANCE_TUNE.length;
        double beat = DANCE_BEAT, len = bars * 4 * beat;
        float[] out = Synth.buffer(len), pipe = Synth.buffer(len), claps = Synth.buffer(len);
        for (int b = 0; b < bars; b++) {
            double bar = b * 4 * beat;
            int[] notes = DANCE_TUNE[b];
            for (int e = 0; e < 8; e++) {
                if (notes[e] == -9) {
                    continue;
                }
                int held = 1;
                while (e + held < 8 && notes[e + held] == -9) {
                    held++;
                }
                double at = bar + e * beat / 2 + 0.004 * r.nextDouble(), f = dorian(notes[e], 587.33), lasts = held * beat / 2 * 0.92;
                double loud = (e % 4 == 0 ? 0.30 : 0.23);
                if (e % 4 == 0 && held > 1) {
                    // A quick turn from the note above.
                    Synth.voiced(pipe, at, 0.055, dorian(notes[e] + 1, 587.33), new double[]{1.0, 0.22, 0.10}, 0, 0, 0, 8, 0.1, 0.2, 0.10, loud * 0.8);
                    at += 0.05;
                    lasts -= 0.05;
                }
                Synth.voiced(pipe, at, lasts, f, new double[]{1.0, 0.24, 0.12, 0.04}, 5.4, held > 1 ? 0.007 : 0.002, 0.012, 22, 0.05, 0.16, 0.14, loud);
            }
            int root = DANCE_CHORDS[b];
            for (int k = 0; k < 8; k++) {
                double at = bar + k * beat / 2;
                if (k % 4 == 0) {
                    Synth.pluck(out, at, beat * 2.4, dorian(root, 146.83), 0.42, 0.35, 0.9965, r.nextLong());
                } else if (k % 2 == 0 || k == 3 || k == 7) {
                    // Strummed across: root, fifth, octave, third.
                    int[] chord = {root, root + 4, root + 7, root + 9};
                    for (int c = 0; c < chord.length; c++) {
                        Synth.pluck(out, at + 0.009 * c, beat * 1.3, dorian(chord[c], 146.83), (k % 2 == 0 ? 0.17 : 0.10), 0.55, 0.994, r.nextLong());
                    }
                }
            }
            for (int k = 0; k < 8; k++) {
                double at = bar + k * beat / 2, hit = k % 4 == 0 ? 0.62 : k == 3 || k == 6 || k == 7 ? 0.26 : k == 2 ? 0.36 : 0;
                if (hit > 0) {
                    Synth.drum(out, at, k % 4 == 0 ? 92 : 148, hit, k % 4 == 0 ? 0.11 : 0.05, 0.7, 2100 + 31L * b + k);
                }
            }
            if (b >= 8) {
                for (int k = 0; k < 2; k++) {
                    for (int h = 0; h < 4; h++) {
                        Synth.tone(claps, bar + (1 + 2 * k) * beat + 0.016 * r.nextDouble(), 0.06, 1, 0.16 + 0.10 * r.nextDouble(), Synth.Wave.NOISE, 0.0006, 0.010);
                    }
                }
            }
        }
        Synth.bandPass(claps, 1350, 0.7);
        Synth.mix(out, claps, 0, 1.3);
        Synth.lowPass(pipe, 4200);
        Synth.mix(out, pipe, 0, 0.95);
        for (int k = 0; k < 2; k++) {
            // Somebody whoops at the end of each half.
            double at = (8 * (k + 1) - 0.5) * 4 * beat;
            Synth.voiced(out, at, 0.22, 330 + 60 * k, new double[]{1.0, 0.7, 0.5, 0.3}, 0, 0, -0.35, 9, 0.1, 0.4, 0.3, 0.10);
            Synth.voiced(out, at + 0.24, 0.30, 470 + 60 * k, new double[]{1.0, 0.6, 0.4, 0.2}, 0, 0, 0.2, 7, 0.1, 0.5, 0.3, 0.09);
        }
        Synth.lowPass(out, 6000);
        Synth.reverb(out, 0.4, 0.6, 0.10, true);
        Synth.normalize(out, 0.6f);
        return out;
    }

    /** Bees at the hive: a low hum of many, and one or another that comes by the ear and is gone. */
    private static float[] hives() {
        Random r = new Random(373);
        double len = 12.0, w = 2 * Math.PI / len;
        float[] out = Synth.buffer(len);
        int n = out.length;
        for (int k = 0; k < 14; k++) {
            // Each a whole number of beats to the loop, wavering about its own note.
            double beats = Math.round((205 + 60 * r.nextDouble()) * len), a = r.nextDouble() * 6.28, slow = 1 + r.nextInt(4), deep = 5 + 8 * r.nextDouble();
            boolean passes = k >= 9;
            double when = r.nextDouble(), loud = passes ? 0.55 : 0.16;
            for (int i = 0; i < n; i++) {
                double t = i / (double) Synth.RATE, u = t / len;
                double near = 1;
                if (passes) {
                    double d = Math.abs(u - when);
                    d = Math.min(d, 1 - d) * len;
                    near = Math.exp(-d * d * 3.2);
                    if (near < 0.004) {
                        continue;
                    }
                }
                double ph = w * beats * t + deep * Math.sin(w * slow * t + a);
                out[i] += (float) (loud * near * (Math.sin(ph) + 0.55 * Math.sin(2 * ph + 0.6) + 0.30 * Math.sin(3 * ph + 1.1) + 0.16 * Math.sin(5 * ph)));
            }
        }
        Synth.bandPass(out, 520, 0.45);
        Synth.lowPass(out, 1900);
        Synth.fadeEnds(out, 0.15);
        Synth.normalize(out, 0.45f);
        return out;
    }

    /** A house on fire: the draught roaring through it in gulps, timber cracking, straw going up. */
    private static float[] blaze() {
        Random r = new Random(367);
        double len = 13.0;
        float[] roar = Synth.buffer(len), cracks = Synth.buffer(len);
        Synth.tone(roar, 0, len, 1, 1.0, Synth.Wave.NOISE, 0.001, 300);
        float[] air = roar.clone(), straw = roar.clone();
        Synth.lowPass(roar, 170);
        Synth.lowPass(roar, 240);
        Synth.bandPass(air, 520, 0.6);
        Synth.bandPass(straw, 3300, 0.7);
        double w = 2 * Math.PI / len;
        for (int i = 0; i < roar.length; i++) {
            double t = i / (double) Synth.RATE;
            // Flames flutter some five times a second, now deeper, now less.
            double beat = Math.sin(w * 67 * t + 1.6 * Math.sin(w * 5 * t)), swell = 0.60 + 0.25 * Math.sin(w * 3 * t) + 0.15 * Math.sin(w * 8 * t + 1);
            double gulp = 0.72 + 0.28 * beat;
            roar[i] = (float) (roar[i] * 3.4 * swell * gulp + air[i] * 0.75 * swell * swell * gulp + straw[i] * 0.16 * swell);
        }
        for (int k = 0; k < 210; k++) {
            double force = r.nextDouble();
            Synth.tone(cracks, r.nextDouble() * (len - 0.1), 0.02, 1, 0.15 + 0.85 * force * force * force, Synth.Wave.NOISE, 0.0002, 0.002 + 0.005 * force);
        }
        Synth.highPass(cracks, 900);
        Synth.mix(roar, cracks, 0, 0.30);
        for (int k = 0; k < 7; k++) {
            // A knot bursting, a peg giving.
            double at = 0.8 + k * 1.7 + r.nextDouble() * 0.6;
            Synth.drum(roar, at, 150 + 90 * r.nextDouble(), 0.30, 0.030, 1.2, r.nextLong());
        }
        Synth.fadeEnds(roar, 0.25);
        Synth.normalize(roar, 0.6f);
        return roar;
    }

    /** The din of a battle as a hillside gives it back: only its low roar, run together and late. */
    private static float[] battleRoll() {
        float[] out = battle();
        // Out of step with the din itself, so that the two never add up to one.
        float[] late = new float[out.length];
        int by = (int) (0.62 * Synth.RATE);
        for (int i = 0; i < out.length; i++) {
            late[(i + by) % out.length] = out[i];
        }
        Synth.lowPass(late, 900);
        Synth.lowPass(late, 1100);
        Synth.reverb(late, 0.92, 0.6, 0.6, true);
        Synth.fadeEnds(late, 0.2);
        Synth.normalize(late, 0.6f);
        return late;
    }

    /** Air moving over grass and through leaves: soft, wandering colour. */
    private static float[] breeze() {
        Random r = new Random(3);
        float[] out = Synth.buffer(14.0);
        Synth.tone(out, 0, 14.0, 1, 1.0, Synth.Wave.NOISE, 0.001, 140.0);
        float[] leaves = out.clone();
        Synth.lowPass(out, 500);
        Synth.bandPass(leaves, 3800, 0.5);
        for (int i = 0; i < out.length; i++) {
            double t = i / (double) Synth.RATE;
            double rustle = Math.max(0, Math.sin(t * 0.9 + 1) * Math.sin(t * 0.37));
            double env = 0.6 + 0.4 * Math.sin(t * 0.45) * Math.sin(t * 0.17 + 0.5);
            out[i] = (float) ((out[i] * 1.4 + leaves[i] * rustle * 0.35) * env);
        }
        Synth.fadeEnds(out, 0.5);
        Synth.normalize(out, 0.6f);
        return out;
    }

    /** Rain: a soft hiss under separate drops; the drops are what the ear follows. */
    private static float[] rain() {
        Random r = new Random(17);
        float[] hiss = Synth.buffer(9.0);
        Synth.tone(hiss, 0, 9.0, 1, 1.0, Synth.Wave.NOISE, 0.001, 90.0);
        Synth.bandPass(hiss, 2400, 0.45);
        for (int i = 0; i < 520; i++) {
            double at = r.nextDouble() * 8.9;
            double f = 1500 + r.nextDouble() * 3000;
            Synth.tone(hiss, at, 0.03, f, 0.08 + r.nextDouble() * 0.12, Synth.Wave.SINE, 0.0005, 0.005);
        }
        Synth.fadeEnds(hiss, 0.25);
        Synth.normalize(hiss, 0.6f);
        return hiss;
    }

    /** Blizzard: low wind whose colour wanders, never a steady roar. */
    private static float[] storm() {
        float[] out = Synth.buffer(12.0);
        Synth.tone(out, 0, 12.0, 1, 1.0, Synth.Wave.NOISE, 0.001, 120.0);
        float[] dark = out.clone();
        float[] howl = out.clone();
        Synth.lowPass(dark, 260);
        Synth.lowPass(out, 900);
        Synth.bandPass(howl, 520, 6);
        for (int i = 0; i < out.length; i++) {
            double t = i / (double) Synth.RATE;
            double mix = 0.5 + 0.5 * Math.sin(t * 0.52) * Math.sin(t * 0.19 + 0.8);
            double env = 0.45 + 0.35 * Math.sin(t * 0.31 + 0.4) + 0.20 * Math.sin(t * 0.83);
            double whistle = Math.max(0, Math.sin(t * 0.27 + 2)) * 0.6;
            out[i] = (float) ((out[i] * mix + dark[i] * (1 - mix) * 1.6 + howl[i] * whistle) * env);
        }
        Synth.fadeEnds(out, 0.4);
        Synth.normalize(out, 0.6f);
        return out;
    }

    /**
     * A melee heard from a little way off: shouting voices, a scatter of
     * steel, feet on the ground. Single clashes in view come on top of it.
     */
    private static float[] battle() {
        Random r = new Random(29);
        double len = 10.0;
        float[] out = Synth.buffer(len);
        // The crowd: not voices singing but a rough roar of many men,
        // rising and falling as the fighting surges. Long held vowels with
        // vibrato, however many, read as a choir; noise shaped by a
        // shout's resonance reads as men at a distance.
        float[] roar = Synth.buffer(len);
        Synth.tone(roar, 0, len, 1, 1.0, Synth.Wave.NOISE, 0.001, 100);
        float[] chest = roar.clone();
        Synth.bandPass(roar, 620, 1.4);
        Synth.bandPass(chest, 1150, 2.0);
        Synth.mix(roar, chest, 0, 0.5);
        for (int i = 0; i < roar.length; i++) {
            double t = i / (double) Synth.RATE;
            double surge = 0.55 + 0.25 * Math.sin(t * 1.3 + Math.sin(t * 0.37) * 2.0)
                    + 0.20 * Math.sin(t * 3.1 + 1.7);
            roar[i] *= (float) Math.max(0.15, surge);
        }
        Synth.mix(out, roar, 0, 0.55);
        // Now and then one man nearer than the rest: a short bark - "hah!",
        // "ho!" - pitched, but over in a breath and falling, with no
        // vibrato to sing.
        for (int v = 0; v < 22; v++) {
            double f = 120 + r.nextDouble() * 110;
            double at = r.nextDouble() * (len - 0.5);
            Synth.voiced(out, at, 0.12 + r.nextDouble() * 0.14, f,
                    new double[]{1.0, 0.7, 0.5, 0.35, 0.2}, 0, 0,
                    0.25 + r.nextDouble() * 0.2, 14, 0.06, 0.6, 0.6, 0.12);
        }
        Synth.bandPass(out, 750, 0.7);
        // Steel: short noisy ticks, not ringing tones.
        float[] steel = Synth.buffer(len);
        for (int k = 0; k < 46; k++) {
            double at = r.nextDouble() * (len - 0.2);
            Synth.tone(steel, at, 0.05, 1, 0.3 + r.nextDouble() * 0.4, Synth.Wave.NOISE, 0.0002,
                    0.006 + r.nextDouble() * 0.01);
        }
        Synth.highPass(steel, 2400);
        Synth.mix(out, steel, 0, 0.5);
        float[] feet = Synth.buffer(len);
        Synth.tone(feet, 0, len, 1, 0.5, Synth.Wave.NOISE, 0.001, 100);
        Synth.lowPass(feet, 300);
        Synth.mix(out, feet, 0, 0.8);
        Synth.reverb(out, 0.7, 0.5, 0.35, true);
        Synth.fadeEnds(out, 0.3);
        Synth.normalize(out, 0.6f);
        return out;
    }

    /**
     * Surf on a beach: the low roll of each wave coming in, the crash as it
     * breaks and the long hiss of the wash running back over sand and
     * shingle. Two trains of waves of different lengths, both fitting the
     * loop exactly, so the pattern never repeats within it and never seams.
     */
    private static float[] surf() {
        double len = 16.0;
        float[] noise = Synth.buffer(len);
        Synth.tone(noise, 0, len, 1, 1.0, Synth.Wave.NOISE, 0.001, 200);
        float[] low = noise.clone();
        float[] wash = noise.clone();
        Synth.lowPass(low, 320);
        Synth.bandPass(wash, 2200, 0.5);
        float[] out = new float[noise.length];
        for (int i = 0; i < out.length; i++) {
            double t = i / (double) Synth.RATE;
            double a = (t / len * 3.0) % 1.0, b = (t / len * 2.0 + 0.37) % 1.0;
            // Each wave: a swell that builds, breaks sharply, then a wash
            // that fades away.
            double wa = wave(a), wb = wave(b) * 0.7;
            double roll = 0.35 + 0.65 * Math.max(swell(a), swell(b) * 0.8);
            out[i] = (float) (low[i] * roll * 1.6 + wash[i] * (wa + wb) * 0.9);
        }
        Synth.fadeEnds(out, 0.05);
        Synth.normalize(out, 0.6f);
        return out;
    }

    /** The wash of one wave over its cycle 0..1: breaking near 0.55, fading to the end. */
    private static double wave(double p) {
        if (p < 0.48) {
            return Math.pow(p / 0.48, 4) * 0.2;
        }
        if (p < 0.56) {
            // The break: a quick swell to the crash, not a click.
            double k = (p - 0.48) / 0.08;
            return 0.2 + 0.8 * k * k * (3 - 2 * k);
        }
        double after = (p - 0.56) / 0.44;
        // The wash runs back and dies away to the swell of the next.
        return Math.exp(-after * 3.0) * (1.0 - after * 0.2) * (1 - after) + 0.2 * after * after;
    }

    /** The swell rising under a wave, 0..1 over its cycle. */
    private static double swell(double p) {
        return 0.5 - 0.5 * Math.cos(p * 2 * Math.PI);
    }

    /**
     * A river over stones: a soft rushing hiss and, on top of it, a
     * continual chatter of small bubbling notes - quick rising blips at
     * random, the sound the ear knows as running water.
     */
    private static float[] river() {
        Random r = new Random(71);
        double len = 10.0;
        float[] out = Synth.buffer(len);
        Synth.tone(out, 0, len, 1, 0.6, Synth.Wave.NOISE, 0.001, 200);
        Synth.bandPass(out, 900, 0.4);
        float[] bubbles = Synth.buffer(len);
        for (int i = 0; i < 900; i++) {
            double at = r.nextDouble() * (len - 0.1);
            double f = 380 + r.nextDouble() * 1100;
            Synth.sweep(bubbles, at, 0.025 + r.nextDouble() * 0.04, f, f * (1.4 + r.nextDouble() * 0.6),
                    0.06 + r.nextDouble() * 0.10, Synth.Wave.SINE);
        }
        Synth.mix(out, bubbles, 0, 1.0);
        Synth.lowPass(out, 4000);
        Synth.fadeEnds(out, 0.15);
        Synth.normalize(out, 0.6f);
        return out;
    }

    /**
     * White water: a broad steady roar with a low thudding in it where it
     * strikes the pool, never two moments alike, and splashes over the top.
     */
    private static float[] whiteWater() {
        Random r = new Random(197);
        double len = 11.0, w = 2 * Math.PI / len;
        float[] out = Synth.buffer(len), low = Synth.buffer(len), high = Synth.buffer(len);
        Synth.tone(out, 0, len, 1, 0.8, Synth.Wave.NOISE, 0.001, 200);
        Synth.bandPass(out, 620, 0.30);
        Synth.tone(low, 0, len, 1, 1.0, Synth.Wave.NOISE, 0.001, 200);
        Synth.lowPass(low, 190);
        Synth.tone(high, 0, len, 1, 0.5, Synth.Wave.NOISE, 0.001, 200);
        Synth.bandPass(high, 2700, 0.5);
        for (int i = 0; i < out.length; i++) {
            double t = i / (double) Synth.RATE;
            double surge = 0.80 + 0.12 * Math.sin(w * 7 * t + 0.6) + 0.08 * Math.sin(w * 17 * t + 2.1);
            double thud = 0.55 + 0.30 * Math.sin(w * 23 * t + 1.3) * Math.sin(w * 5 * t) + 0.15 * Math.sin(w * 41 * t);
            out[i] = (float) (out[i] * surge + low[i] * 2.4 * thud + high[i] * 0.55 * surge);
        }
        for (int i = 0; i < 260; i++) {
            double at = r.nextDouble() * (len - 0.12), f = 300 + r.nextDouble() * 700;
            Synth.sweep(out, at, 0.03 + r.nextDouble() * 0.05, f, f * (1.3 + r.nextDouble() * 0.5), 0.03 + r.nextDouble() * 0.06, Synth.Wave.SINE);
        }
        Synth.lowPass(out, 5200);
        Synth.fadeEnds(out, 0.2);
        Synth.normalize(out, 0.6f);
        return out;
    }

    /** Leaves in a wood: a high rustle that rises and falls with the gusts, and a branch creaking now and then. */
    private static float[] leaves() {
        Random r = new Random(83);
        double len = 12.0;
        float[] out = Synth.buffer(len);
        Synth.tone(out, 0, len, 1, 1.0, Synth.Wave.NOISE, 0.001, 200);
        Synth.highPass(out, 2600);
        Synth.lowPass(out, 7000);
        for (int i = 0; i < out.length; i++) {
            double t = i / (double) Synth.RATE;
            // Gusts on periods that fit the loop.
            double g = 0.5 + 0.3 * Math.sin(t / len * 2 * Math.PI * 3 + 0.4)
                    + 0.2 * Math.sin(t / len * 2 * Math.PI * 7 + 1.9);
            out[i] *= (float) Math.max(0.1, g);
        }
        for (int k = 0; k < 2; k++) {
            double at = 1.5 + k * 5.5 + r.nextDouble();
            Synth.sweep(out, at, 0.7, 140 + r.nextDouble() * 40, 100 + r.nextDouble() * 20, 0.08, Synth.Wave.SAW);
        }
        Synth.fadeEnds(out, 0.2);
        Synth.normalize(out, 0.55f);
        return out;
    }

    /**
     * Frogs in a fen: a few of them, each a burst of quick low pulses - the
     * rattling croak - repeated at its own pace, answering one another.
     */
    private static float[] frogs() {
        Random r = new Random(97);
        double len = 14.0;
        float[] out = Synth.buffer(len);
        for (int frog = 0; frog < 4; frog++) {
            double f = 260 + r.nextDouble() * 260;
            double rate = 18 + r.nextDouble() * 14;
            double t = r.nextDouble() * 2.0;
            double amp = 0.25 + r.nextDouble() * 0.25;
            while (t < len - 1.0) {
                int pulses = 5 + r.nextInt(7);
                for (int p = 0; p < pulses; p++) {
                    Synth.tone(out, t + p / rate, 0.03, f, amp, Synth.Wave.SAW, 0.003, 0.010);
                }
                t += pulses / rate + 0.6 + r.nextDouble() * 2.5;
            }
        }
        Synth.bandPass(out, 700, 0.6);
        Synth.lowPass(out, 2400);
        Synth.reverb(out, 0.6, 0.5, 0.25, true);
        Synth.fadeEnds(out, 0.2);
        Synth.normalize(out, 0.55f);
        return out;
    }

    /**
     * A village heard from just outside it: a low murmur of people at work,
     * now and then a voice raised, a cart's rumble. Kept indistinct on
     * purpose - it is a place, not a conversation.
     */
    private static float[] village() {
        Random r = new Random(101);
        double len = 12.0;
        float[] out = Synth.buffer(len);
        float[] murmur = Synth.buffer(len);
        Synth.tone(murmur, 0, len, 1, 1.0, Synth.Wave.NOISE, 0.001, 200);
        float[] chest = murmur.clone();
        Synth.bandPass(murmur, 480, 1.6);
        Synth.bandPass(chest, 1000, 2.2);
        Synth.mix(murmur, chest, 0, 0.4);
        for (int i = 0; i < murmur.length; i++) {
            double t = i / (double) Synth.RATE;
            double talk = 0.45 + 0.30 * Math.sin(t * 1.7 + Math.sin(t * 0.6) * 2) + 0.25 * Math.sin(t * 4.1);
            murmur[i] *= (float) Math.max(0.1, talk);
        }
        Synth.mix(out, murmur, 0, 0.7);
        for (int v = 0; v < 7; v++) {
            double f = 140 + r.nextDouble() * 120;
            Synth.voiced(out, r.nextDouble() * (len - 1.0), 0.25 + r.nextDouble() * 0.3, f,
                    new double[]{1.0, 0.6, 0.4, 0.25}, 0, 0, -0.1, 6, 0.1, 0.5, 0.5, 0.10);
        }
        float[] cart = Synth.buffer(len);
        Synth.tone(cart, 0, len, 1, 0.5, Synth.Wave.NOISE, 0.001, 200);
        Synth.lowPass(cart, 120);
        for (int i = 0; i < cart.length; i++) {
            double t = i / (double) Synth.RATE;
            cart[i] *= (float) Math.max(0, Math.sin(t / len * 2 * Math.PI * 2 + 1));
        }
        Synth.mix(out, cart, 0, 0.6);
        Synth.lowPass(out, 2500);
        Synth.fadeEnds(out, 0.3);
        Synth.normalize(out, 0.5f);
        return out;
    }

    /**
     * Stalls by the road: brighter and busier than a village - many talking
     * at once, a hawker's call rising over them, coins on a board.
     */
    private static float[] market() {
        Random r = new Random(211);
        double len = 11.0;
        float[] out = Synth.buffer(len);
        float[] babble = Synth.buffer(len);
        Synth.tone(babble, 0, len, 1, 1.0, Synth.Wave.NOISE, 0.001, 200);
        float[] high = babble.clone();
        Synth.bandPass(babble, 620, 1.5);
        Synth.bandPass(high, 1500, 2.0);
        Synth.mix(babble, high, 0, 0.45);
        for (int i = 0; i < babble.length; i++) {
            double t = i / (double) Synth.RATE;
            double talk = 0.5 + 0.22 * Math.sin(t * 5.3 + Math.sin(t * 0.9) * 2) + 0.2 * Math.sin(t * 8.7 + 1);
            babble[i] *= (float) Math.max(0.12, talk);
        }
        Synth.mix(out, babble, 0, 0.5);
        for (int v = 0; v < 22; v++) {
            double f = 130 + r.nextDouble() * 190;
            Synth.voiced(out, r.nextDouble() * (len - 0.8), 0.14 + r.nextDouble() * 0.22, f,
                    new double[]{1.0, 0.6, 0.4, 0.25}, 0, 0, r.nextDouble() * 0.3 - 0.15, 6, 0.1, 0.4, 0.4,
                    0.05 + 0.05 * r.nextDouble());
        }
        // The hawker: two notes, the second held and falling.
        for (double at : new double[]{1.6, 6.9}) {
            Synth.voiced(out, at, 0.26, 235, new double[]{1.0, 0.8, 0.6, 0.4}, 0, 0, 0.1, 6, 0.1, 0.4, 0.4, 0.13);
            Synth.voiced(out, at + 0.3, 0.62, 300, new double[]{1.0, 0.8, 0.6, 0.4}, 0, 0, -0.2, 6, 0.1, 0.5, 0.5, 0.14);
        }
        for (int c = 0; c < 9; c++) {
            double at = r.nextDouble() * (len - 0.4);
            for (int k = 0; k < 2 + r.nextInt(3); k++) {
                Synth.tone(out, at + k * 0.07, 0.12, 2900 + r.nextDouble() * 1600, 0.035, Synth.Wave.SINE, 0.001, 28);
            }
        }
        Synth.lowPass(out, 4800);
        Synth.fadeEnds(out, 0.3);
        Synth.normalize(out, 0.5f);
        return out;
    }

    /** A camp fire: low roar, pops and the hiss of sap. */
    private static float[] camp() {
        Random r = new Random(41);
        float[] out = Synth.buffer(8.0);
        Synth.tone(out, 0, 8.0, 1, 0.35, Synth.Wave.NOISE, 0.001, 80);
        Synth.lowPass(out, 380);
        float[] pops = Synth.buffer(8.0);
        for (int i = 0; i < 90; i++) {
            Synth.tone(pops, r.nextDouble() * 7.9, 0.015, 1, 0.2 + r.nextDouble() * 0.6,
                    Synth.Wave.NOISE, 0.0002, 0.002 + r.nextDouble() * 0.004);
        }
        Synth.highPass(pops, 1500);
        Synth.mix(out, pops, 0, 0.9);
        Synth.fadeEnds(out, 0.2);
        Synth.normalize(out, 0.6f);
        return out;
    }

    /**
     * Cicadas: the dense, dry chorus of a hot afternoon. Modelled on a field
     * recording rather than guessed at:
     *
     * - the song throbs about six times a second, loud for a little over
     *   half of each beat and nearly silent between;
     * - within each beat the tymbal clicks about two hundred times a
     *   second, so the sound is a buzz, not a whistle;
     * - each click rings briefly in the insect's body: most of the energy
     *   between 3.5 and 5 kHz, a weaker band near 2.7 kHz and a hiss up to
     *   7 kHz.
     *
     * Several singers, each with its own pitch and its beat a touch faster
     * or slower than the others', so the chorus drifts in and out of step.
     * Every beat rate fits the loop a whole number of times, and the tail is
     * crossfaded into the head, so it loops without a seam.
     */
    /** Crickets in the grass by night: soft triple chirps, each singer to a beat of his own. */
    private static float[] crickets() {
        Random r = new Random(67);
        double len = 12.0;
        int n = (int) (len * Synth.RATE);
        float[] out = new float[n];
        for (int k = 0; k < 5; k++) {
            // A whole number of chirps to the loop, so it closes on itself.
            int chirps = 23 + r.nextInt(9);
            double pitch = 4150 + r.nextDouble() * 700, level = k == 0 ? 0.9 : 0.25 + 0.35 * r.nextDouble();
            double start = r.nextDouble() * len;
            for (int c = 0; c < chirps; c++) {
                double at = start + (c + (r.nextDouble() - 0.5) * 0.10) * len / chirps;
                for (int p = 0; p < 3; p++) {
                    int from = (int) ((at + p * 0.034) * Synth.RATE), size = (int) (0.022 * Synth.RATE);
                    for (int i = 0; i < size; i++) {
                        double t = i / (double) Synth.RATE, env = Math.sin(Math.PI * i / size);
                        out[Math.floorMod(from + i, n)] += (float) (level * env * env * (0.7 + 0.15 * p)
                                * (Math.sin(2 * Math.PI * pitch * t) + 0.25 * Math.sin(4 * Math.PI * pitch * t)));
                    }
                }
            }
        }
        Synth.lowPass(out, 7000);
        Synth.normalize(out, 0.5f);
        return out;
    }

    private static float[] cicadas() {
        Random r = new Random(61);
        double len = 20.0, fade = 1.0;
        int n = (int) (len * Synth.RATE), extra = (int) (fade * Synth.RATE);
        float[] raw = new float[n + extra];
        int singers = 6;
        // They keep to one beat, as a chorus in a hot afternoon does - two
        // run a beat a loop faster or slower, slipping out of step and back.
        double common = Math.round(6.0 * len) / len, phase0 = r.nextDouble();
        for (int k = 0; k < singers; k++) {
            double beat = common + (k == 4 ? 1.0 / len : (k == 5 ? -1.0 / len : 0.0));
            Cicada c = new Cicada(r, beat, phase0 + (r.nextDouble() - 0.5) * 0.10,
                    k == 0 ? 1.0 : 0.45 + r.nextDouble() * 0.4);
            for (int i = 0; i < raw.length; i++) {
                raw[i] += (float) c.next();
            }
        }
        // The air between: a faint hiss in the same band, so the chorus is
        // never quite silent between the beats.
        float[] air = Synth.buffer(len + fade);
        Synth.tone(air, 0, len + fade, 1, 1.0, Synth.Wave.NOISE, 0.001, 200);
        Synth.bandPass(air, 4300, 1.2);
        Synth.mix(raw, air, 0, 0.10 * rms(raw) / Math.max(1e-9, rms(air)));
        float[] out = new float[n];
        System.arraycopy(raw, 0, out, 0, n);
        for (int i = 0; i < extra; i++) {
            double w = i / (double) extra;
            out[i] = (float) (raw[n + i] * (1 - w) + raw[i] * w);
        }
        Synth.highPass(out, 2200);
        Synth.lowPass(out, 7500);
        Synth.normalize(out, 0.55f);
        return out;
    }

    private static double rms(float[] a) {
        double sum = 0;
        for (float v : a) {
            sum += v * v;
        }
        return Math.sqrt(sum / Math.max(1, a.length));
    }

    /** One cicada: a beat, a click train inside it, and the ring of each click. */
    private static final class Cicada {
        private final double beat, duty, clickRate, gain;
        private final Ring[] rings;
        private final Random rng;
        private double beatPhase, clickPhase;
        private int i;

        Cicada(Random rng, double beat, double phase, double gain) {
            this.rng = rng;
            this.gain = gain;
            this.beat = beat;
            duty = 0.55 + rng.nextDouble() * 0.10;
            clickRate = 200 + rng.nextDouble() * 18;
            beatPhase = phase;
            double body = 4500 + rng.nextDouble() * 450;
            rings = new Ring[]{
                new Ring(body, 14, 1.0),
                new Ring(body * 0.82, 12, 0.6),
                new Ring(2700 + rng.nextDouble() * 200, 10, 0.12),
                new Ring(5800 + rng.nextDouble() * 400, 8, 0.15)
            };
        }

        double next() {
            i++;
            beatPhase += beat / Synth.RATE;
            double p = beatPhase - Math.floor(beatPhase);
            // On for a little over half the beat, with a quick swell and a
            // slower fall, nearly silent between.
            double gate;
            if (p < 0.06) {
                gate = p / 0.06;
            } else if (p < duty) {
                gate = 1.0;
            } else if (p < duty + 0.12) {
                gate = 1.0 - (p - duty) / 0.12;
            } else {
                gate = 0.0;
            }
            gate = gate * gate * (3 - 2 * gate) * 0.95 + 0.012;
            double kick = 0;
            clickPhase += clickRate * (1 + 0.015 * (rng.nextDouble() - 0.5)) / Synth.RATE;
            if (clickPhase >= 1.0) {
                clickPhase -= 1.0;
                kick = gate * (0.7 + 0.3 * rng.nextDouble());
            }
            // A breath of noise in the exciter keeps the ring from sounding
            // like a pure electronic tone.
            double x = kick + (rng.nextDouble() * 2 - 1) * 0.04 * gate;
            double y = 0;
            for (Ring ring : rings) {
                y += ring.next(x);
            }
            return y * gain * 0.2;
        }
    }

    /** A two-pole resonator: a click goes in, a short ring at one pitch comes out. */
    private static final class Ring {
        private final double a1, a2, b0;
        private double y1, y2;

        Ring(double freq, double q, double amp) {
            double w = 2 * Math.PI * freq / Synth.RATE;
            double rr = Math.exp(-Math.PI * (freq / q) / Synth.RATE);
            a1 = -2 * rr * Math.cos(w);
            a2 = rr * rr;
            b0 = amp * (1 - rr);
        }

        double next(double x) {
            double y = b0 * x - a1 * y1 - a2 * y2;
            y2 = y1;
            y1 = y;
            return y;
        }
    }

    /**
     * The column on the move: feet in a loose rhythm and the jingle of kit.
     * Loose matters - a perfect beat sounds like a metronome, not men.
     */
    private static float[] march() {
        Random r = new Random(53);
        double len = 6.0;
        float[] out = Synth.buffer(len);
        double step = 0.30;
        for (double t = 0; t < len - 0.2; t += step) {
            for (int m = 0; m < 3; m++) {
                double at = t + r.nextDouble() * 0.09;
                Synth.drum(out, at, 70 + r.nextDouble() * 30, 0.4, 0.035, 1.2, r.nextLong());
            }
            if (r.nextFloat() < 0.5f) {
                double f = 4200 + r.nextDouble() * 1800;
                Synth.tone(out, t + 0.05, 0.12, f, 0.05, Synth.Wave.SINE, 0.0004, 0.03);
            }
        }
        Synth.lowPass(out, 2600);
        Synth.fadeEnds(out, 0.1);
        Synth.normalize(out, 0.6f);
        return out;
    }

    /** A burst of filtered noise, mixed in: the stuff a footfall is made of. */
    private static void burst(float[] out, double at, double seconds, double centre, double q,
                              double amplitude, double attack, double decay, long seed) {
        float[] b = Synth.buffer(seconds);
        Synth.tone(b, 0, seconds, 1000.0 + (seed & 1023), 1.0, Synth.Wave.NOISE, attack, decay);
        Synth.bandPass(b, centre, q);
        Synth.mix(out, b, at, amplitude);
    }

    /** Through mud: a dull thud, then the suck of the boot coming out. */
    private static float[] marchMud() {
        Random r = new Random(61);
        double len = 6.0;
        float[] out = Synth.buffer(len);
        for (double t = 0; t < len - 0.4; t += 0.33) {
            for (int m = 0; m < 3; m++) {
                double at = t + r.nextDouble() * 0.1;
                Synth.drum(out, at, 55 + r.nextDouble() * 20, 0.35, 0.05, 0.6, r.nextLong());
                // The pull: a low, wet, falling smack a moment later.
                burst(out, at + 0.10 + r.nextDouble() * 0.05, 0.16, 520 + r.nextDouble() * 260, 1.6,
                        0.9, 0.02, 0.05, r.nextLong());
            }
        }
        Synth.lowPass(out, 1800);
        Synth.fadeEnds(out, 0.1);
        Synth.normalize(out, 0.6f);
        return out;
    }

    /** On cobbles and planks: hard heels, a clack and a ring of hobnails. */
    private static float[] marchStone() {
        Random r = new Random(67);
        double len = 6.0;
        float[] out = Synth.buffer(len);
        for (double t = 0; t < len - 0.2; t += 0.29) {
            for (int m = 0; m < 3; m++) {
                double at = t + r.nextDouble() * 0.08;
                Synth.drum(out, at, 150 + r.nextDouble() * 70, 0.28, 0.018, 1.6, r.nextLong());
                burst(out, at, 0.04, 2600 + r.nextDouble() * 1200, 2.5, 0.8, 0.0005, 0.008, r.nextLong());
            }
            if (r.nextFloat() < 0.55f) {
                double f = 4500 + r.nextDouble() * 1800;
                Synth.tone(out, t + 0.05, 0.12, f, 0.06, Synth.Wave.SINE, 0.0004, 0.03);
            }
        }
        Synth.lowPass(out, 6000);
        Synth.fadeEnds(out, 0.1);
        Synth.normalize(out, 0.6f);
        return out;
    }

    /** In snow: each step a short crunch of tiny grains, the thud swallowed. */
    private static float[] marchSnow() {
        Random r = new Random(71);
        double len = 6.0;
        float[] out = Synth.buffer(len);
        for (double t = 0; t < len - 0.3; t += 0.34) {
            for (int m = 0; m < 3; m++) {
                double at = t + r.nextDouble() * 0.1;
                Synth.drum(out, at, 60 + r.nextDouble() * 20, 0.15, 0.03, 0.3, r.nextLong());
                // The crunch: a quick run of crackles as the snow packs down.
                int grains = 7 + r.nextInt(6);
                for (int g = 0; g < grains; g++) {
                    burst(out, at + g * (0.009 + r.nextDouble() * 0.008), 0.02,
                            1700 + r.nextDouble() * 1600, 3.0, 0.35 + r.nextDouble() * 0.4, 0.0003, 0.004, r.nextLong());
                }
            }
        }
        Synth.lowPass(out, 5200);
        Synth.fadeEnds(out, 0.1);
        Synth.normalize(out, 0.55f);
        return out;
    }

    /** Wading a ford: legs pushing through water, slosh and splash. */
    private static float[] marchWater() {
        Random r = new Random(73);
        double len = 6.0;
        float[] out = Synth.buffer(len);
        for (double t = 0; t < len - 0.5; t += 0.42) {
            for (int m = 0; m < 3; m++) {
                double at = t + r.nextDouble() * 0.14;
                // The push: a broad swell of water noise.
                burst(out, at, 0.32, 700 + r.nextDouble() * 400, 0.9, 1.0, 0.06, 0.09, r.nextLong());
                // The splash as the foot comes down.
                burst(out, at + 0.18, 0.12, 2400 + r.nextDouble() * 1400, 1.4, 0.55, 0.002, 0.03, r.nextLong());
            }
        }
        Synth.lowPass(out, 4500);
        Synth.fadeEnds(out, 0.1);
        Synth.normalize(out, 0.6f);
        return out;
    }
}
