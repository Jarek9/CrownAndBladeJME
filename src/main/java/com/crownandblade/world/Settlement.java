package com.crownandblade.world;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * One village: a ring of houses around a square, a field behind each house, and
 * the people who work them.
 *
 * The layout is generated rather than authored, but not randomly scattered. A
 * Powermonger village reads as a settlement because it has a centre, a frontage
 * and a hinterland - houses face inward onto a square with a well or a
 * monument, and cultivated land sits behind them, away from the centre. Random
 * placement produces a camp, not a village.
 *
 * Food is a single store rather than per-household. Villagers carry what they
 * gather back to the square and eat from the pile, which is what makes a
 * settlement worth capturing and what makes starving one out a strategy.
 */
public final class Settlement implements java.io.Serializable {
    private static final long serialVersionUID = 1L;


    public enum Job {
        FARMER, LUMBERJACK, HUNTER, FISHER,
        /** Watches a flock on the hills: milk and cheese, and wool at shearing. */
        SHEPHERD
    }

    /**
     * What a village is known for: the work it does more of than its
     * neighbours. A craft grows out of what the land gives - a shore, a mine,
     * deep woods, game - and once a village is known for it, its people get
     * better at it and its carriers take the surplus to market.
     */
    public enum Craft {
        FARMING, FISHING, HUNTING, TIMBER, MINING;

        public static Craft of(Job job) {
            switch (job) {
                case FISHER:
                    return FISHING;
                case HUNTER:
                    return HUNTING;
                case LUMBERJACK:
                    return TIMBER;
                case FARMER:
                default:
                    return FARMING;
            }
        }

        public String key() {
            return "craft." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public enum Centre {
        WELL, MONUMENT
    }

    /**
     * What a village can arm its people with. Rarity rises left to right.
     */
    public enum Weapon {
        BOW, SPEAR, SWORD
    }

    public enum HouseKind {
        COTTAGE, LONGHOUSE, BARN,
        /** The house of the village's own trade; which one is in {@link House#trade}. */
        HALL
    }

    public enum Crop {
        WHEAT, ROOTS, FLAX
    }

    /**
     * Days of food one person eats.
     */
    private static final float EAT_PER_DAY = 0.09f;

    /**
     * Food in store per resident needed before anyone is born.
     */
    private static final float BIRTH_THRESHOLD = 2.2f;

    public static final class House implements java.io.Serializable {
        private static final long serialVersionUID = 1L;


        public float x, z;
        public float angle;
        public HouseKind kind;
        /** Of a trade house, the trade: granary, fish house, hunters' lodge, sawmill or smithy; else null. */
        public Craft trade;
        public byte variant;
        /** Game days of fire left; zero when not burning. */
        public float burning;
        public boolean ruined;
        /** How far the fire has been put out by the villagers' buckets, 0..1. */
        public float doused;
    }

    /**
     * A tilled rectangle, oriented away from the square.
     */
    public static final class Field implements java.io.Serializable {
        private static final long serialVersionUID = 1L;


        public float x, z;
        public float angle;
        public float halfWidth, halfDepth;
        public Crop crop;
        public float growth;
        public byte variant;
        /**
         * How much of the crop is in, 0 none .. 1 all of it; it stays at 1,
         * a field of stubble, until the next crop is up. For the eye alone:
         * what a farmer brings home does not depend on it.
         */
        public float cut;

        /** From when a crop stands ripe, and until when what was cut still shows. */
        private static final float RIPE = 0.8f, SPROUTED = 0.12f;
        /** Depth of a row of plants, as they are drawn. */
        private static final float ROW = 0.9f;

        /** Whether there is a crop here to bring in. */
        public boolean ripe() {
            return cut < 1f && (growth >= RIPE || cut > 0f);
        }

        public int rows() {
            return Math.max(2, Math.round(halfDepth / ROW));
        }

        public int columns() {
            return Math.max(2, Math.round(halfWidth / ROW));
        }

        /** Swathes to mow it in, two rows to a swathe. */
        private int swathes() {
            return (rows() + 1) / 2;
        }

        /** Paces along all the swathes together. */
        float swathe() {
            return swathes() * 2f * halfWidth;
        }

        /** Whether the plants in a row and column are down already. */
        public boolean down(int row, int column) {
            if (cut >= 1f) {
                return true;
            }
            if (cut <= 0f) {
                return false;
            }
            float at = cut * swathes();
            int now = (int) at, mine = row / 2;
            if (mine != now) {
                return mine < now;
            }
            // Up one swathe and back along the next.
            float along = (column + 0.5f) / columns();
            return (now & 1) == 0 ? along < at - now : 1f - along < at - now;
        }

        /** Where the mower stands, and which way he works from there: {x, z, dx, dz}. */
        float[] edge() {
            float at = Math.min(0.9999f, Math.max(0f, cut)) * swathes();
            int now = (int) at;
            boolean up = (now & 1) == 0;
            float u = up ? at - now : 1f - (at - now);
            // He stands on what he has mown, a step behind the edge.
            float lx = -halfWidth + u * 2f * halfWidth + (up ? -0.7f : 0.7f);
            float lz = Math.min(halfDepth, -halfDepth + (now * 2 + 1f) * 2f * halfDepth / rows());
            float ca = (float) Math.cos(angle), sa = (float) Math.sin(angle);
            float way = up ? 1f : -1f;
            return new float[]{x + ca * lx - sa * lz, z + sa * lx + ca * lz, ca * way, sa * way};
        }

        /** A day goes by over it. */
        void pass(boolean winter) {
            if (winter) {
                // Whatever was still out is in, or lost; snow lies on stubble.
                growth = 0f;
                cut = 1f;
            } else if (cut >= 1f && growth > SPROUTED) {
                cut = 0f;
            }
        }
    }

    public static final class Villager extends Unit implements java.io.Serializable {
        private static final long serialVersionUID = 1L;
        /** Game days to a hunting archer's next arrow. */
        public float shotTimer;


        public final Settlement home;
        public float targetX, targetZ;

        @Override
        protected boolean followsPaths() {
            return true;
        }
        public Job job;
        public boolean carrying;
        public boolean working;
        public float workLeft;
        public float ageDays;
        public byte variant;
        public float load;

        /** Women do not take up arms; they run for the houses. */
        public boolean female;

        /** Under arms while the village is attacked. */
        public boolean militia;

        /**
         * What this worker went out for - kept so it can be tracked or
         * released.
         */
        public Fauna.Sheep prey;

        /**
         * False until someone has actually sent this person somewhere.
         */
        public boolean hasWorkSite;
        public boolean hasBoat;
        public int fieldIndex = -1;
        /**
         * A farmer's own trade while he works another through the winter;
         * null the rest of the year. He goes back to his plot in spring.
         */
        public Job summerJob;
        /** Days in a row this worker found nothing to do. */
        public int idleDays;
        /** Loot this villager was sent out to fetch, or null. */
        public Remnants.Loot fetching;
        /** A trader's destination, or null; and whether he is on the way back. */
        public Settlement tradeTo;
        public boolean tradeBack;
        /** What a trader carries out: 0 food (paid in timber), 1 timber, 2 iron (both paid in food); negative when he turned back unsold. */
        public int cargo;
        /** The beacon he is carrying wood up to, or walking home from; null otherwise. */
        public Landmarks.Site stoking;
        /** Off to work at the village's trade house, or at it. */
        public boolean crafting;
        /** What a farmer at work is about, for drawing and hearing him; one of the below. */
        public transient byte toil;
        /** A shepherd at his watch: ticks into it, 0 when he is not; how he passes it; and how often he has whistled, for his dog. */
        public transient float watch;
        public transient byte pastime;
        public transient int whistles;
        public static final byte LEANS = 0, WHISTLES = 1, PIPES = 2;
        /** Ticks into the watch at which he puts his fingers to his mouth, and at which he is heard; a pipe is up, and a phrase of it. */
        public static final float WHISTLE_AT = 12f, HEARD_AT = 15f, PIPE_AT = 12f, PHRASE = 34f;

        /** Ticks of his work he has left. */
        public float watchLeft() {
            return workLeft * FRAMES_PER_DAY;
        }

        public static final byte HOEING = 0, MOWING = 1, GATHERING = 2, DIGGING = 3, CHORES = 4;
        /** Off to the orchard for fruit, at it, or bringing it home. */
        public boolean picking;
        /** At a fire: a full bucket on the way to it, or an empty one on the way back to the well. */
        public boolean bucket;
        /** A trader who has paid to be let over a held crossing pays once a journey. */
        boolean tolled;
        /** Which way of the journey he has planned: 0 none, 1 out, 2 home. */
        byte leg;
        /** Has done business at a market this way. */
        boolean bargained;
        /** Game days he has yet to spend at a market's stalls. */
        float browsing;
        /** The square of the traffic count he was last in. */
        int lastSquare;
        private float[] shun;
        /** The cart he has with him, for show only (Carts). */
        public transient Carts.Cart cart;

        /** Sends him round a crossing, or by any way with null. */
        void shun(float[] crossing) {
            if (shun != crossing) {
                shun = crossing;
                clearRoute();
            }
        }

        @Override
        protected float[] shunned() {
            return tradeTo == null ? null : shun;
        }

        public static final int MAX_HEALTH = 100;

        Villager(Settlement home) {
            this.home = home;
        }

        @Override
        public Faction faction() {
            return home.owner;
        }

        /** Behind a finished palisade a defender is hard to reach. */
        @Override
        public float armour() {
            if (home.palisade <= 0f || distanceTo(home.x, home.z) > home.radius + 4f) {
                return 0f;
            }
            return 0.35f * home.palisade;
        }

        public boolean hasKit() {
            return hasBoat || weapon != null;
        }
        public float claimX = Float.NaN, claimZ = Float.NaN;
    }

    public final int id;
    public final float x, z;
    public final Centre centre;
    public final float radius;

    public final List<House> houses = new ArrayList<>();
    public final List<Field> fields = new ArrayList<>();
    public final List<Villager> villagers = new ArrayList<>();

    public float food;
    public int capacity;

    /**
     * Everyone starts hostile; conquest is the only thing that changes this.
     */
    public Faction owner = Faction.ENEMY;

    /**
     * How willingly the village obeys its lord, 0 to 1.
     *
     * Powermonger's villages were not property, they were populations with an
     * opinion. Loyalty is the number that makes a conquest reversible: take a
     * village and neglect it and it throws you out on its own, without any
     * enemy army involved.
     */
    public float loyalty = 0.75f;

    /**
     * Days the village still remembers being saved from a siege by its
     * lord's band: while it does, its young men go with him freely and
     * taking them costs no goodwill. Zero for a save from before it existed.
     */
    public float gratitudeDays;

    /**
     * The house whose siege was beaten off here by the lord's band, and for
     * how many more days it remembers: its army looks for an easier prize
     * meanwhile rather than come straight back to the same walls.
     */
    public Faction repulsed;
    public float repulsedDays;

    /** How long a house that was beaten off keeps away from the village. */
    public static final float REPULSED_DAYS = 4f;

    /** How long a village stays grateful after a siege lifted by its lord. */
    public static final float GRATITUDE_DAYS = 6f;

    public float wood;
    /** Fleeces from the village's flock: spun for cloaks against the winter. */
    public float wool;
    /** Most wool a village keeps in its lofts. */
    public static final float WOOL_CAP = 40f;
    /** The village's water mill: {x, z, river x, river z}, or null without one. */
    public float[] mill;
    /** Timber set aside for the mill. */
    public float millTimber;
    /** How much more a farmer brings home with a mill to grind the grain. */
    public static final float MILL_YIELD = 1.2f;
    /** A causeway the village means to lay over the fen: the way, flattened {x0, z0, ...}; null without one. */
    public float[] causewayPlan;
    /** Timber the planned causeway takes, and what has been laid by for it. */
    public float causewayCost, causewayTimber;
    /** The day the village last looked for a causeway and found none; not saved. */
    public transient double causewayLooked = -1e9;
    /** Game days the village still works on a job a lord paid it for: it builds sooner and harder. */
    public float commissioned;
    /** Which works were paid for: 1 bridge, 2 causeway, 3 mill. */
    public int commissionedWorks;
    /** Timber set aside for a bridge over the river nearby. */
    public float bridgeTimber;
    /** Game days the warning bell keeps ringing: an army is on its way. */
    public float warning;
    /** Game days left on guard since a beacon was seen burning; its men fight the better for it. */
    public float forewarned;
    /** A beacon in this village's care that stands short of wood, or null. */
    transient Landmarks.Site beaconDue;
    /** Days of sickness left; 0 when the village is well. */
    public float sickDays;
    /** Days the survivors of a sickness are spared another. */
    public float immuneDays;
    /** Dead in the current sickness, for the news when it passes. */
    public int plagueDead;
    /** Whether the village was huddled in its square last frame. */
    public transient boolean wasAlarmed;
    /**
     * Where the old, the women and the children run when the alarm rings:
     * their lord's fort, or the thick of the woods. NaN while not chosen;
     * the square when there is nowhere better.
     */
    public transient float refugeX = Float.NaN, refugeZ = Float.NaN;
    /** The refuge is the lord's fort rather than the woods. */
    public transient boolean refugeIsFort;
    /** The feast bonfire stands this far off the centre of the square, clear of the well. */
    public static final float FEAST_OFFSET = 2.2f;
    /** Game year of the last harvest feast. */
    public int feastYear = -1;
    /** Days of feasting left; the village gathers round a bonfire on its square. */
    public float feastLeft;

    /** Whether the village's people got away from the square when the alarm rang. */
    public boolean fled() {
        return !Float.isNaN(refugeX) && (refugeX != x || refugeZ != z);
    }
    public int boats;

    /** The churchyard: {x, z, the way its rows run}, the gate on the village's side; null for none. */
    public float[] yardAt;
    boolean yardTried, yardCleared;
    /** The days on which the village has buried somebody, the last of them last; null in old saves and before the first. */
    public List<Double> burials;

    /** Graves a churchyard has room for; after that the oldest are used again. */
    public static final int PLOTS = 24;

    /** One of the village's own has died. */
    void bury(double day) {
        if (burials == null) {
            burials = new ArrayList<>();
        }
        burials.add(day);
        // How many there have been is counted from the end: what no longer shows is forgotten in whole rounds.
        if (burials.size() > PLOTS * 3) {
            burials.subList(0, PLOTS).clear();
        }
    }

    /** Villagers who died since the last collection, for the corpse list. */
    public final List<Villager> fallen = new ArrayList<>();

    /** Band currently assaulting this village, or null. */
    public Warband attacker;

    /** Game days the alarm keeps ringing after the last sign of attack. */
    public float alarm;

    /** Peaceful submission progress under a passive siege, 0..1. */
    public float persuasion;

    /** False for a village on an islet no army can walk to. */
    public boolean reachable = true;

    /** Name shown in panels and messages. */
    public String name = "";
    public final int[] weapons = new int[Weapon.values().length];

    /**
     * Bank spots fishers work from. Several, not one: spreading them radially
     * around a single point put half the village's fishers inland.
     */
    public final List<float[]> shores = new ArrayList<>();

    public float shoreX() {
        return shores.isEmpty() ? Float.NaN : shores.get(0)[0];
    }

    public float shoreZ() {
        return shores.isEmpty() ? Float.NaN : shores.get(0)[1];
    }

    Settlement(int id, float x, float z, BattleMap map, Random rng) {
        this.id = id;
        this.x = x;
        this.z = z;
        this.centre = rng.nextFloat() < 0.35f ? Centre.MONUMENT : Centre.WELL;

        int houseCount = 5 + rng.nextInt(4);
        this.radius = 8f + rng.nextFloat() * 4f;
        this.capacity = houseCount * 3;
        // A floor on the starting stores, as in the 3D build: a village that
        // begins one bad day from famine dies before the player ever sees it.
        this.food = Math.max(8f, houseCount * 2.5f);
        this.wood = 4f;

        float spin = rng.nextFloat() * (float) Math.PI * 2f;
        for (int i = 0; i < houseCount; i++) {
            float angle = spin + (float) (Math.PI * 2 * i / houseCount);
            float jitter = 0.85f + rng.nextFloat() * 0.3f;

            House h = new House();
            h.x = x + (float) Math.cos(angle) * radius * jitter;
            h.z = z + (float) Math.sin(angle) * radius * jitter;
            h.angle = angle;
            // One barn per village at most: a hamlet of barns is a depot.
            h.kind = (i == 0 && houseCount >= 6) ? HouseKind.BARN
                    : (rng.nextFloat() < 0.30f ? HouseKind.LONGHOUSE : HouseKind.COTTAGE);
            h.variant = (byte) rng.nextInt(VARIANTS);
            if (!usable(map, h.x, h.z)) {
                continue;
            }
            houses.add(h);

            // The field goes behind the house, on the far side from the square.
            Field f = new Field();
            f.x = x + (float) Math.cos(angle) * (radius * jitter + 8f);
            f.z = z + (float) Math.sin(angle) * (radius * jitter + 8f);
            f.angle = angle;
            f.halfWidth = 4.5f + rng.nextFloat() * 1.6f;
            f.halfDepth = 3.0f + rng.nextFloat() * 1.2f;
            f.crop = Crop.values()[rng.nextInt(Crop.values().length)];
            f.growth = rng.nextFloat();
            f.variant = (byte) rng.nextInt(VARIANTS);
            // Every corner must be dry, or the plot ends up half in the water.
            if (cornersUsable(map, f)) {
                fields.add(f);
            }
        }

    }

    /**
     * Distinct individual forms a village object can take.
     */
    public static final int VARIANTS = 4;

    public int population() {
        int n = 0;
        for (Villager v : villagers) {
            if (v.alive()) {
                n++;
            }
        }
        return n;
    }

    public boolean hasShore() {
        return !shores.isEmpty();
    }

    void add(Random rng, float ageDays) {
        Villager v = new Villager(this);
        v.female = rng.nextFloat() < 0.42f;
        v.job = pickJob(rng);
        v.x = x + (rng.nextFloat() - 0.5f) * radius;
        v.z = z + (rng.nextFloat() - 0.5f) * radius;
        v.targetX = v.x;
        v.targetZ = v.z;
        v.ageDays = ageDays;
        v.variant = (byte) rng.nextInt(VARIANTS);
        villagers.add(v);
    }

    /**
     * Takes in a man who walked away from an army. He keeps his weapon - it
     * goes into the village's hands, which is one more reason desertion
     * costs a captain twice.
     */
    public boolean adopt(float px, float pz, Weapon weapon, int health, float age, Random rng) {
        if (!hasRoom()) {
            return false;
        }
        Villager v = new Villager(this);
        v.female = false;
        v.job = pickJob(rng);
        v.x = px;
        v.z = pz;
        v.targetX = x;
        v.targetZ = z;
        v.ageDays = age;
        v.health = Math.max(30, health);
        v.weapon = weapon;
        v.variant = (byte) rng.nextInt(VARIANTS);
        villagers.add(v);
        return true;
    }

    /**
     * Hunting does not scale with a village: the game around it is finite,
     * so a big village keeps a few hunters and feeds the rest from fields.
     */
    private int huntersWanted() {
        return Math.max(1, Math.min(4, population() / 8));
    }

    private int hunters() {
        int n = 0;
        for (Villager v : villagers) {
            if (v.alive() && v.job == Job.HUNTER) {
                n++;
            }
        }
        return n;
    }

    /** Something carried home from the fields of the fallen. */
    void take(Remnants.Loot l) {
        Weapon w = l.weapon();
        if (w != null) {
            weapons[w.ordinal()]++;
        } else if (l.kind == Remnants.Loot.Kind.FOOD) {
            food += l.amount;
        } else {
            wood += l.amount;
        }
    }

    /** True while a standing house has a bed free. */
    public boolean hasRoom() {
        return population() < standingHouses() * 3;
    }

    /**
     * Finds a trade with work actually to be had for someone who stood idle,
     * so nobody waits on the square for trees or sheep that are gone.
     *
     * @param idle what the old trade could not find
     */
    void retrain(Villager v, boolean trees, boolean game, Random rng) {
        int farmers = 0, fishers = 0;
        for (Villager o : villagers) {
            if (o == v || !o.alive()) {
                continue;
            }
            if (o.job == Job.FARMER) {
                farmers++;
            } else if (o.job == Job.FISHER) {
                fishers++;
            }
        }
        Job next;
        if (farmers < fields.size()) {
            next = Job.FARMER;
        } else if (hasShore() && fishers < Math.max(2, shores.size()) + (craft == Craft.FISHING ? 2 : 0)) {
            next = Job.FISHER;
        } else if (game && v.job != Job.HUNTER
                && hunters() < huntersWanted() + (craft == Craft.HUNTING ? 1 : 0)) {
            next = Job.HUNTER;
        } else if (trees && v.job != Job.LUMBERJACK && wood < (craft == Craft.TIMBER ? 30f : 12f)) {
            next = Job.LUMBERJACK;
        } else if (!fields.isEmpty()) {
            // A second pair of hands on a plot: slower than a field of his
            // own, but bread rather than nothing.
            next = Job.FARMER;
        } else {
            next = hasShore() ? Job.FISHER : v.job;
        }
        v.job = next;
        v.fieldIndex = -1;
        v.idleDays = 0;
    }

    /**
     * Trades that keep the village fed, weighted toward farming.
     *
     * Fishing is only offered where there is water in reach - a village on a
     * ridge with a fisher who has nowhere to fish would starve while looking
     * fully staffed.
     */
    private Job pickJob(Random rng) {
        // One farmer per plot, no more: extra farmers walk to a field already
        // being worked and harvest a crop somebody else just cleared.
        int farmers = 0;
        for (Villager v : villagers) {
            if (v.job == Job.FARMER) {
                farmers++;
            }
        }
        if (farmers < fields.size()) {
            return Job.FARMER;
        }

        float roll = rng.nextFloat();

        // Fewer woodcutters than before: timber no longer feeds anyone, so a
        // village staffed with them starves while its woodpile grows.
        if (roll < 0.60f) {
            return Job.LUMBERJACK;
        }
        if (roll < 0.84f && hunters() < huntersWanted()) {
            return Job.HUNTER;
        }
        return hasShore() ? Job.FISHER : Job.LUMBERJACK;
    }

    /**
     * Daily upkeep, mood, births and smithing; true when the store ran dry.
     */
    /** What the village can keep before it spoils. */
    public float granary() {
        // Up on its stones, out of the reach of damp and mice.
        return (40f + 9f * population()) * (keeps(Craft.FARMING) ? 1.4f : 1f);
    }

    boolean consume(Random rng, float consumptionModifier) {
        boolean starving = false;
        food -= population() * EAT_PER_DAY * consumptionModifier;
        if (food < 0f) {
            food = 0f;
            starving = true;
            // Hunger wears people down before it kills them, so a besieged
            // village grows weaker rather than staying full strength and then
            // suddenly losing someone.
            for (Villager v : villagers) {
                v.health = Math.max(5, v.health - 6);
            }
            if (!villagers.isEmpty() && rng.nextFloat() < 0.25f) {
                Villager dead = villagers.remove(villagers.size() - 1);
                dead.wound(dead.health + 1);
                fallen.add(dead);
            }
        }

        // A village has only so much storage - barns, cellars, a smokehouse.
        // Grain over what it can keep spoils a little every day, so a store
        // reflects the last seasons' work rather than growing into the
        // thousands, and a lean year or a hard winter can actually bite.
        float barn = granary();
        if (food > barn) {
            food -= (food - barn) * 0.15f;
        }

        // Mood follows the larder, and falls faster than it rises: a village
        // remembers a hungry winter longer than a fat autumn.
        float perHead = population() > 0 ? food / population() : 0f;
        if (starving) {
            loyalty -= 0.055f;
        } else if (perHead > 2.0f) {
            loyalty += 0.012f;
            for (Villager v : villagers) {
                v.health = Math.min(Villager.MAX_HEALTH, v.health + 3);
            }
        } else {
            loyalty -= 0.004f;
        }
        loyalty = Math.max(0f, Math.min(1f, loyalty));
        if (loyalty <= 0f) {
            revolt();
        }

        capacity = standingHouses() * 3;
        // Nobody is born in an empty village; it fills by people moving in.
        if (!starving && alarm <= 0f && population() >= 2 && population() < capacity
                && food > population() * BIRTH_THRESHOLD && rng.nextFloat() < 0.12f * (1f + 0.5f * prosperity)) {
            add(rng, 0f);
            food -= 1.5f;
        }
        // Boats first: the smithy eats timber three at a time and never let
        // the pile reach the nine a hull needs. While a hull is wanted the
        // smith waits, or the pile never gets there.
        madeToday = false;
        forgeOrder(blade(), stave());
        boolean wantBoat = buildBoat();
        if (!wantBoat) {
            forge(rng);
        }
        staffShore(rng);
        fortify();
        balanceTrades();
        return starving;
    }

    /**
     * Too many axes and too little bread: when the store runs low, or the
     * woodpile is already high, a woodcutter goes to the fields. One a day,
     * so the village shifts its labour rather than lurching.
     */
    private void balanceTrades() {
        int cutters = 0;
        Villager spare = null;
        for (Villager v : villagers) {
            if (v.alive() && v.job == Job.LUMBERJACK) {
                cutters++;
                if (!v.working && !v.carrying && !v.militia) {
                    spare = v;
                }
            }
        }
        int pop = population();
        boolean hungry = food < pop * 2.5f;
        boolean stocked = wood > 24f;
        if (spare == null || cutters <= 1 || !(hungry || stocked || cutters > pop / 3)) {
            return;
        }
        spare.job = !fields.isEmpty() ? Job.FARMER : (hasShore() ? Job.FISHER : Job.HUNTER);
        spare.fieldIndex = -1;
        spare.hasWorkSite = false;
        if (!Float.isNaN(spare.claimX)) {
            spare.claimX = Float.NaN;
            spare.claimZ = Float.NaN;
        }
    }

    /** What the village is known for, or null while it does a bit of everything. */
    public Craft craft;
    /**
     * What the village has brought in lately, by craft, fading over about
     * two months: the record its reputation is made from. Null in old saves.
     */
    private float[] output;
    /** How much more a trip in the village's own craft brings home: skill and tools. */
    public static final float CRAFT_SKILL = 1.2f;

    /** Notes a load brought home; iron counts for more than a basket of fish. */
    public void credit(Craft c, float amount) {
        if (output == null) {
            output = new float[Craft.values().length];
        }
        output[c.ordinal()] += amount;
    }

    /** What the village brought in of a craft over the last month or so. */
    public float output(Craft c) {
        return output == null ? 0f : output[c.ordinal()];
    }

    /** A day's fading of the record. */
    void forgetOutput() {
        if (output != null) {
            for (int i = 0; i < output.length; i++) {
                output[i] *= 0.98f;
            }
        }
    }

    /** How much better this job goes here: the village's own craft goes faster. */
    public float skill(Job job) {
        return (craft != null && craft == Craft.of(job) ? CRAFT_SKILL : 1f)
                * (keeps(Craft.of(job)) ? HALL_SKILL : 1f);
    }

    /** What a standing trade house adds to the work of its trade. */
    private static final float HALL_SKILL = 1.1f;
    /** Timber to fit the trade house out for another trade, and the chance of it on a day. */
    private static final float REFIT_WOOD = 8f, REFIT_CHANCE = 0.12f;

    /** Trees of the village's orchard as {x, z, form}; null for a village without. */
    public List<float[]> orchard;
    /** Where the orchard lies and how far it reaches, {x, z, radius}. */
    float[] orchardAt;
    /** Whether a place for one has been looked for, and whether wild trees there have been cut. */
    boolean orchardTried, orchardCleared;
    /** Food still hanging in it; and the year it last bore. */
    public float fruit;
    int fruitYear = -1;

    /** A house on fire, or null. */
    House alight() {
        for (House h : houses) {
            if (h.burning > 0f && !h.ruined) {
                return h;
            }
        }
        return null;
    }

    /** What a village builds its houses of: whatever lies nearest. */
    public enum Style {
        /** Timber frames and daub under straw: the open country. */
        FRAMED,
        /** Fieldstone under slate: the hills. */
        STONE,
        /** Wattle on short piles under thick reed: the fens. */
        REED,
        /** Round logs under turf: the woods. */
        LOG
    }

    /** Null in a save from before villages differed; see Settlements.ensureHalls. */
    public Style style;

    /** Where a craftsman stands before each trade house, in the house's own axes: across, and out to the front. */
    private static final float[][] BENCH = {{-1.0f, 3.2f}, {2.5f, 1.5f}, {-2.6f, 1.6f}, {-0.3f, 1.9f}, {-0.6f, 3.1f}};

    /** Where the craftsman stands at the trade house, and which way it lies from him: {x, z, dx, dz}; or null. */
    public float[] bench() {
        House h = hall();
        if (h == null || h.trade == null) {
            return null;
        }
        double a = Unit.direction(x - h.x, z - h.z) * Math.PI / 4.0;
        float fx = (float) ((Math.cos(a) + Math.sin(a)) * 0.70710678), fz = (float) ((Math.cos(a) - Math.sin(a)) * 0.70710678);
        float[] at = BENCH[h.trade.ordinal()];
        return new float[]{h.x + fz * at[0] + fx * at[1], h.z - fx * at[0] + fz * at[1], -fx, -fz};
    }

    /** Days since anyone worked at the trade house. */
    float benchIdle;

    /** The one at work before the trade house just now, or null. */
    public Villager craftsman() {
        for (Villager v : villagers) {
            if (v.crafting && v.working && v.alive()) {
                return v;
            }
        }
        return null;
    }

    // ------------------------------------------------------- arms to order

    /** Weapons in one order. */
    public static final int ORDER = 3;
    /** What a lord has ordered, how many are still to be made and how many wait for him; and who he is. */
    public Weapon ordered;
    public int orderLeft, orderReady;
    public Faction orderedBy;

    /** What this village would make to order: swords at a smithy, bows at a lodge, spears anywhere. */
    public Weapon speciality() {
        return keeps(Craft.MINING) && mine ? Weapon.SWORD : keeps(Craft.HUNTING) ? Weapon.BOW : Weapon.SPEAR;
    }

    /** Food asked for an order of a weapon. */
    public static int orderPrice(Weapon w) {
        return w == Weapon.SWORD ? 30 : w == Weapon.BOW ? 24 : 18;
    }

    /** Iron in a sword: a real smithy wastes less of it. */
    private float blade() {
        return keeps(Craft.MINING) ? 1.5f : 2f;
    }

    /** Timber in a bow: a hunters' lodge wastes less yew. */
    private float stave() {
        return keeps(Craft.HUNTING) ? 2f : 3f;
    }

    /** How far on the next weapon of the order is, 0..1. */
    private float orderWork;
    /** Of a weapon a day: with the stuff to hand, and when it has to be bartered for with the price. */
    private static final float ORDER_PACE = 0.7f, BARTER_PACE = 0.28f;

    /**
     * A day's work on a paid order, before anything else the village makes.
     * It uses its own timber and iron while it has them; short of them it
     * gets them for part of the price, which takes longer.
     */
    private void forgeOrder(float blade, float stave) {
        if (orderLeft <= 0 || alarm > 0f || population() < 3) {
            return;
        }
        float ore = ordered == Weapon.SWORD ? blade : 0f;
        float timber = ordered == Weapon.SWORD ? 1f : ordered == Weapon.BOW ? stave : 2f;
        boolean stocked = iron >= ore && wood >= timber;
        orderWork += stocked ? ORDER_PACE : BARTER_PACE;
        if (orderWork < 1f) {
            return;
        }
        orderWork -= 1f;
        if (stocked) {
            iron -= ore;
            wood -= timber;
        }
        orderLeft--;
        orderReady++;
        lastMade = ordered;
        madeToday = true;
    }

    /** The village's trade house, standing or burnt; null before one is chosen. */
    public House hall() {
        for (House h : houses) {
            if (h.kind == HouseKind.HALL) {
                return h;
            }
        }
        return null;
    }

    /** Whether the house of this trade stands here and is fit to use. */
    public boolean keeps(Craft trade) {
        House h = hall();
        return h != null && h.trade == trade && !h.ruined && h.burning <= 0f;
    }

    /**
     * Turns one of the houses into the house of a trade: one that shows its
     * front to the viewer, and stands toward where the trade is plied.
     */
    void settleHall(Craft trade, float nearX, float nearZ) {
        House best = null;
        float bestScore = -Float.MAX_VALUE;
        for (House h : houses) {
            // On the far side of the square a house faces the viewer.
            float score = -0.7f * (h.x + h.z)
                    - (Float.isNaN(nearX) ? 0f : 0.5f * (float) Math.hypot(h.x - nearX, h.z - nearZ));
            if (h.burning <= 0f && score > bestScore) {
                bestScore = score;
                best = h;
            }
        }
        if (best != null) {
            best.kind = HouseKind.HALL;
            best.trade = trade;
        }
    }

    /**
     * A village that has become known for another trade fits its trade house
     * out for it, once it has the timber.
     *
     * @return true on the day the work is done
     */
    boolean refit(Random rng) {
        House h = hall();
        if (h == null || craft == null || h.trade == craft || h.ruined || h.burning > 0f || alarm > 0f
                || wood < REFIT_WOOD || rng.nextFloat() > REFIT_CHANCE) {
            return false;
        }
        wood -= REFIT_WOOD;
        h.trade = craft;
        return true;
    }

    /** How well the village does out of a market nearby, 0..1: more children, and more worth taking. */
    public float prosperity;

    /** Iron ore in the hills close by: the village digs it and its smith forges swords. */
    public boolean mine;
    /** Iron in store, in bars; a sword takes two. */
    public float iron;
    /** The last thing the workshop made, for the village's description. */
    public Weapon lastMade;
    /** Set when something was made today, for the sound of the hammer. */
    public boolean madeToday;

    /**
     * The workshop, as in Powermonger: the village turns what it has into
     * what an army needs. Timber makes bows and spears; a sword wants iron,
     * and iron comes only from a village with a mine in its hills - which is
     * what makes such a village worth more than its head count. Arms are
     * kept to about one per two people, so a single captured hamlet cannot
     * outfit a whole army.
     */
    private void forge(Random rng) {
        int pop = population();
        if (mine && pop >= 3 && alarm <= 0f) {
            // Miners at the face: more hands, more ore.
            float dug = (0.15f + 0.025f * Math.min(pop, 20)) * (craft == Craft.MINING ? 1.25f : 1f)
                    * (keeps(Craft.MINING) ? HALL_SKILL : 1f);
            iron = Math.min(30f, iron + dug);
            credit(Craft.MINING, dug * 4f);
        }
        float blade = blade(), stave = stave();
        if (armsCount() >= Math.max(2, pop / 2 + 1)) {
            return;
        }
        Weapon made = null;
        int swords = weapons[Weapon.SWORD.ordinal()], spears = weapons[Weapon.SPEAR.ordinal()];
        int bows = weapons[Weapon.BOW.ordinal()];
        if (iron >= blade && wood >= 1f && swords <= spears + bows) {
            iron -= blade;
            wood -= 1f;
            made = Weapon.SWORD;
        } else if (bows <= spears && wood >= stave) {
            wood -= stave;
            made = Weapon.BOW;
        } else if (wood >= 2f) {
            wood -= 2f;
            made = Weapon.SPEAR;
        }
        if (made != null) {
            weapons[made.ordinal()]++;
            lastMade = made;
            madeToday = true;
        }
    }

    public int armsCount() {
        int total = 0;
        for (int n : weapons) {
            total += n;
        }
        return total;
    }

    /**
     * The village throws off its lord. A conquered one returns to the enemy;
     * one that was already hostile simply stops answering to anybody.
     */
    private void revolt() {
        revoltedFrom = owner;
        owner = Faction.NEUTRAL;
        loyalty = 0.40f;
        revolted = true;
    }

    /** Set when the village threw off its lord; cleared by whoever reports it. */
    public boolean revolted;
    /** Who the village threw off in its last revolt; read with {@link #revolted}, not saved. */
    public transient Faction revoltedFrom;

    /** Houses still standing; burnt ones shelter nobody. */
    public int standingHouses() {
        int n = 0;
        for (House h : houses) {
            if (!h.ruined) {
                n++;
            }
        }
        return n;
    }

    /** How far the stake wall round the village has got, 0..1. */
    public float palisade;

    /** Game days since the village was last attacked. */
    public float quietDays = 99f;

    /** True on the day a palisade was finished, for the news. */
    public boolean palisadeDone;

    /**
     * A village that has been attacked fences itself in: two loads of
     * timber a day go into a ring of sharpened stakes until it is closed.
     * It takes ten days and twenty timber, and it is only worth it to a
     * village that has seen war - a quiet one keeps its wood for boats
     * and houses.
     */
    private void fortify() {
        quietDays += 1f;
        if (alarm > 0f) {
            quietDays = 0f;
        }
        if (palisade >= 1f || quietDays > 40f || alarm > 0f || wood < 2f || population() < 4) {
            return;
        }
        wood -= 2f;
        palisade = Math.min(1f, palisade + 0.1f);
        if (palisade >= 1f) {
            palisadeDone = true;
        }
    }

    /** Timber one boat takes. */
    public static final float HULL_WOOD = 6f;

    /** What the village has asked its lord for, or null. */
    public Petitions.Kind request;

    /** Extra hulls the village's lord has asked it to build for his army. */
    public int boatOrders;

    /** Game days since bandits last stripped it; they leave it alone a while. */
    public float raidedDays = 99f;

    /** Game days since the village last changed hands. */
    public float sinceYield = 99f;
    /** Game days the besieger has stood in the village without a blow struck by him or at him. */
    float standoff;

    /** Takes the village for a new lord. */
    public void surrender(Faction to, float newLoyalty) {
        sinceYield = 0f;
        gratitudeDays = 0f;
        owner = to;
        loyalty = newLoyalty;
        attacker = null;
        alarm = 0f;
        persuasion = 0f;
        standoff = 0f;
        for (Villager v : villagers) {
            v.militia = false;
            v.target = null;
        }
    }

    /** Living villagers who would fight. */
    public int fighters() {
        int n = 0;
        for (Villager v : villagers) {
            if (v.alive() && !v.female) {
                n++;
            }
        }
        return n;
    }

    /**
     * Men still able to hold the village: under arms, or fit enough to be
     * called up. The wounded who fled the fight and the women do not count -
     * a village whose last defenders are huddled on the square has lost.
     */
    public int defenders() {
        int n = 0;
        for (Villager v : villagers) {
            if (v.fleeDays <= 0f && v.alive() && (v.militia ? !v.female : callable(v))) {
                n++;
            }
        }
        return n;
    }

    /** How far past the last houses a trader is still near enough to be called to arms. */
    static final float MUSTER_REACH = 20f;

    /**
     * Whether this villager answers the call to arms: a man, fit to fight and
     * at hand. A trader out on the road does not, until he is back within
     * reach. The one rule both for calling men up and for counting them -
     * were anyone counted who is never called, a siege could not end.
     */
    boolean callable(Villager v) {
        return v.alive() && !v.female && v.health >= v.maxHealth / 2
                && (v.tradeTo == null || v.distanceTo(x, z) < radius + MUSTER_REACH);
    }

    /** Timber a burnt house takes to put a roof back on. */
    public static final float REBUILD_WOOD = 6f;

    /** Timber a new house takes. */
    public static final float BUILD_WOOD = 12f;

    /**
     * A village by a fen cuts reeds for its roofs and wattle for its walls,
     * and needs less timber for a house. Set when the village is laid out.
     */
    public boolean reedBeds;

    private float thatchSaving() {
        // Sawn boards go further than hewn logs.
        return (reedBeds ? 0.65f : 1f) * (keeps(Craft.TIMBER) ? 0.8f : 1f);
    }

    /** Most houses a village grows to. */
    private static final int MAX_HOUSES = 14;

    /**
     * Puts up a house when the village has the timber and the need: first a
     * burnt one rebuilt, then, once every bed is taken, a new one on the edge.
     * Villages that are fed and left in peace grow; razed ones recover. That
     * is the long game a lord plays with his land.
     *
     * @return the house raised, or null
     */
    House build(BattleMap map, Random rng) {
        if (alarm > 0f || population() == 0) {
            return null;
        }
        for (House h : houses) {
            if (h.ruined && h.burning <= 0f && wood >= REBUILD_WOOD * thatchSaving()) {
                h.ruined = false;
                wood -= REBUILD_WOOD * thatchSaving();
                capacity = standingHouses() * 3;
                return h;
            }
        }
        if (houses.size() >= MAX_HOUSES || wood < BUILD_WOOD * thatchSaving() || population() < capacity - 1
                || food < population() * 2f) {
            return null;
        }
        for (int attempt = 0; attempt < 24; attempt++) {
            float angle = rng.nextFloat() * (float) Math.PI * 2f;
            float r = radius * (1.25f + rng.nextFloat() * 0.35f);
            float hx = x + (float) Math.cos(angle) * r;
            float hz = z + (float) Math.sin(angle) * r;
            if (!usable(map, hx, hz) || !usable(map, hx + 2, hz) || !usable(map, hx - 2, hz)
                    || !usable(map, hx, hz + 2) || !usable(map, hx, hz - 2)) {
                continue;
            }
            boolean clear = true;
            for (House o : houses) {
                if (Math.hypot(o.x - hx, o.z - hz) < 5.5) {
                    clear = false;
                    break;
                }
            }
            for (Field f : fields) {
                if (clear && Math.hypot(f.x - hx, f.z - hz) < Math.max(f.halfWidth, f.halfDepth) + 2.5) {
                    clear = false;
                }
            }
            if (!clear) {
                continue;
            }
            House h = new House();
            h.x = hx;
            h.z = hz;
            h.angle = angle;
            h.kind = rng.nextFloat() < 0.3f ? HouseKind.LONGHOUSE : HouseKind.COTTAGE;
            h.variant = (byte) rng.nextInt(VARIANTS);
            houses.add(h);
            // A new household breaks a plot of its own behind the house,
            // where the land allows: more mouths, more bread.
            Field f = new Field();
            f.x = x + (float) Math.cos(angle) * (r + 8f);
            f.z = z + (float) Math.sin(angle) * (r + 8f);
            f.angle = angle;
            f.halfWidth = 4.2f + rng.nextFloat() * 1.4f;
            f.halfDepth = 2.8f + rng.nextFloat() * 1.0f;
            f.crop = Crop.values()[rng.nextInt(Crop.values().length)];
            f.growth = 0f;
            f.variant = (byte) rng.nextInt(VARIANTS);
            boolean room = cornersUsable(map, f);
            for (Field o : fields) {
                if (room && Math.hypot(o.x - f.x, o.z - f.z) < o.halfWidth + f.halfWidth + 1.5) {
                    room = false;
                }
            }
            for (House o : houses) {
                if (room && o != h && Math.hypot(o.x - f.x, o.z - f.z) < f.halfWidth + 2.5) {
                    room = false;
                }
            }
            if (room) {
                fields.add(f);
            }
            wood -= BUILD_WOOD * thatchSaving();
            capacity = standingHouses() * 3;
            return h;
        }
        return null;
    }

    private static boolean usable(BattleMap map, float x, float z) {
        int max = BattleMap.VERTS - 1;
        int ix = Math.round(x);
        int iz = Math.round(z);
        // Neither a house nor a field goes into the bog.
        return ix >= 0 && iz >= 0 && ix <= max && iz <= max && !map.isWater(ix, iz)
                && map.marshAt(x, z) < 0.3f;
    }

    private static boolean cornersUsable(BattleMap map, Field f) {
        float ca = (float) Math.cos(f.angle);
        float sa = (float) Math.sin(f.angle);
        for (int i = 0; i < 4; i++) {
            float sx = (i == 0 || i == 3) ? -f.halfWidth : f.halfWidth;
            float sz = (i < 2) ? -f.halfDepth : f.halfDepth;
            if (!usable(map, f.x + ca * sx - sa * sz, f.z + sa * sx + ca * sz)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Fills the village with people.
     *
     * Separate from the constructor because trades depend on the shore, and the
     * shore is found after the village exists. Doing it in the constructor
     * meant every fisher roll fell through to woodcutting.
     */
    void populate(Random rng) {
        int start = Math.max(3, houses.size() * 2);
        for (int i = 0; i < start; i++) {
            add(rng, rng.nextFloat() * 900f);
            // Founding households in pairs: a random draw can leave a village
            // with one man in it, which then falls to the first band to look
            // at it.
            villagers.get(villagers.size() - 1).female = i % 5 == 1 || i % 5 == 3;
        }
    }

    /**
     * A boat costs more timber than a weapon and is capped low.
     *
     * Deliberately scarce: a boat is what lets a fisher work open water, and
     * later what lets anyone cross it at all. A village with a dozen of them
     * would make water stop being a barrier.
     */
    /** @return true while the village is still saving timber for a hull */
    private boolean buildBoat() {
        int fishers = 0;
        for (Villager v : villagers) {
            if (v.job == Job.FISHER) {
                fishers++;
            }
        }
        // A cap of min(3, fishers) collapses to zero in a village with no
        // fisher, which silently disabled boatbuilding everywhere.
        // Hulls in the shed plus hulls already out on the water: without
        // counting the ones in use the village keeps building forever.
        int afloat = 0;
        for (Villager v : villagers) {
            if (v.hasBoat) {
                afloat++;
            }
        }
        // Hulls a lord has asked for go on top of what the fishers need.
        int cap = Math.min(3, Math.max(1, fishers)) + boatOrders;
        if (!hasShore() || boats + afloat >= cap) {
            return false;
        }
        // Where there is a slip and a shed for it, a hull takes less timber.
        float hull = keeps(Craft.FISHING) ? HULL_WOOD * 0.75f : HULL_WOOD;
        if (wood < hull) {
            return true;
        }
        wood -= hull;
        boats++;
        return false;
    }

    /**
     * A village by the water always keeps someone fishing: jobs are chosen at
     * birth, and a run of unlucky draws left lakeside villages with nobody on
     * the bank. One fisher per five people, taken from the woodcutters.
     */
    private void staffShore(Random rng) {
        if (!hasShore()) {
            return;
        }
        int fishers = 0, cutters = 0;
        for (Villager v : villagers) {
            if (v.job == Job.FISHER) {
                fishers++;
            } else if (v.job == Job.LUMBERJACK) {
                cutters++;
            }
        }
        int wanted = Math.max(1, population() / 5);
        if (fishers >= wanted || cutters < 2) {
            return;
        }
        for (Villager v : villagers) {
            if (v.job == Job.LUMBERJACK && !v.working && !v.carrying && !v.militia) {
                v.job = Job.FISHER;
                v.hasWorkSite = false;
                v.claimX = Float.NaN;
                v.claimZ = Float.NaN;
                return;
            }
        }
    }
}
