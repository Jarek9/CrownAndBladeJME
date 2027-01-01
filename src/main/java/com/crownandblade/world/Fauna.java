package com.crownandblade.world;

import com.crownandblade.core.GameClock;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Animal life of a region: a grass layer, sheep that graze and breed on it, and
 * flocks of birds overhead.
 *
 * Two different clocks drive this on purpose. Decisions - what to eat, when to
 * give birth, when to die - happen on the fixed simulation tick, so they are
 * identical regardless of frame rate. Movement is integrated in elapsed game
 * days instead, because a tick is nearly half a real second at speed one and
 * animals stepping at two and a half hertz look broken. Distance covered per
 * game day is the same either way; only the smoothness differs.
 *
 * Birds carry no per-bird state beyond an offset and a phase. A flock orbits
 * its home point and every member's position is derived at draw time, so a
 * hundred birds cost almost nothing to simulate.
 */
public final class Fauna implements java.io.Serializable {
    private static final long serialVersionUID = 1L;


    /**
     * Grass grid resolution; one cell is four world units across.
     */
    public static final int GRASS_RES = 128;

    private static final int MAX_SHEEP = 160;
    private static final int START_SHEEP = 42;
    private static final int MAX_DEER = 48;
    private static final int START_DEER = 16;

    /** World units a deer covers per game day at a walk, and in flight. */
    private static final float DEER_SPEED = 9f;
    private static final float DEER_FLIGHT = 34f;

    /** How close an army comes before deer bolt. */
    private static final float DEER_SHY = 18f;

    private static final int MAX_WOLVES = 9;
    /** Turns tried, in order, when the straight step is into water. */
    private static final float[] DETOURS = {0.6f, -0.6f, 1.2f, -1.2f, 1.75f, -1.75f};
    /** A chase that has not ended in this many days is given up. */
    private static final float CHASE_DAYS = 2.5f;
    private static final int PACK = 4;
    private static final float WOLF_SPEED = 12f;
    private static final float WOLF_CHASE = 38f;

    /** How close a wolf must be before grazing animals notice and run. */
    private static final float WOLF_SCENT = 14f;

    private static final int FLOCKS = 5;
    private static final int BIRDS_PER_FLOCK = 9;

    /**
     * World units a sheep covers in one game day.
     */
    private static final float SHEEP_SPEED = 11f;

    private static final float ADULT_AT_DAYS = 60f;
    private static final float SHEEP_LIFESPAN = 620f;

    public static final class Sheep implements java.io.Serializable {
        private static final long serialVersionUID = 1L;


        public float x, z;
        public float targetX, targetZ;
        public float hunger;
        public float ageDays;
        public byte variant;
        /** What its fleece is like, 0..59, for the look of it only; in older saves 0. */
        public byte coat;
        public int frame;
        public float strideCarry;

        /** Distance walked, for the leg cycle; and where it last headed. */
        public float walk;
        public boolean moving;
        public int facing;
        /** The way it is drawn turned; see Unit.turned. */
        public transient float turned = -1f;
        private transient Course course;

        public void turn(float seconds) {
            if (course == null) {
                course = new Course();
            }
            turned = course.turn(turned, facing, x, z, moving, seconds);
        }
        /** How it is seen to hold itself, and how much of its walk has been drawn. */
        public transient Posture posture;
        public transient float drawn;
        /** Seconds of a roar still to go: a stag in the rut (audio.BeastSounds). */
        public transient float roar;
        /** Game days it means to go on lying where it is. */
        public float resting;

        /** Lying down, or about to: it gets up a little before it means to go. */
        public boolean atRest() {
            return resting > 0.15f && !moving && !hunted;
        }

        /** At its fastest gait rather than at a walk. */
        public boolean running() {
            return wolf ? chasing != null || fleeing > 0f : fleeing > 0f;
        }

        /**
         * Frozen while a hunter closes in, as in the 3D build.
         */
        public boolean hunted;

        /**
         * Spoken for by a hunter already on the way. Separate from hunted so
         * the animal keeps grazing until its killer is actually upon it -
         * claiming and freezing are different moments.
         */
        public boolean claimed;

        /** Red deer rather than sheep: shy, fast, worth more meat. */
        public boolean deer;

        /** Game days left bolting from people. */
        public float fleeing;

        /** A grey wolf: a hunter, not game. */
        public boolean wolf;
        /** Game days owed to an animal far from view, walked in one step. */
        transient float lodCarry;
        /** Game days spent on the current chase. */
        public float chaseDays;
        /** Age in days at this she-wolf's last litter. */
        public float lastLitter = -1000f;

        /** What a hungry wolf is running down, or null. */
        public Sheep chasing;

        public boolean adult() {
            return ageDays >= ADULT_AT_DAYS;
        }

        /** Adult males carry antlers; half the herd by variant. */
        public boolean stag() {
            return deer && adult() && (variant & 1) == 0;
        }
    }

    /**
     * People deer keep away from: armies on the move. Villagers are left
     * out on purpose - hunters stalk, they do not march.
     */
    private List<? extends Unit> threats = java.util.Collections.emptyList();

    public void setThreats(List<? extends Unit> people) {
        threats = people;
    }

    public static final class Bird implements java.io.Serializable {
        private static final long serialVersionUID = 1L;


        public float offsetX, offsetZ, offsetY;
        public float phase;
    }

    public static final class Flock implements java.io.Serializable {
        private static final long serialVersionUID = 1L;


        public float homeX, homeZ;
        public float angle, radius, speed, altitude;
        public final Bird[] birds = new Bird[BIRDS_PER_FLOCK];

        public float centreX() {
            return homeX + (float) Math.cos(angle) * radius;
        }

        public float centreZ() {
            return homeZ + (float) Math.sin(angle) * radius;
        }
    }

    private final BattleMap map;
    private final Random rng;
    private final float[] grass = new float[GRASS_RES * GRASS_RES];
    private final List<Sheep> sheep = new ArrayList<>();
    private final List<Flock> flocks = new ArrayList<>();

    /**
     * A fish mid-leap. Purely visual - it has no life beyond the arc.
     */
    public static final class Jumper implements java.io.Serializable {
        private static final long serialVersionUID = 1L;


        public float x, z;
        public float phase;
        public float duration;
        public boolean facingLeft;
        /** Whether the fish has hit the water again yet. */
        boolean landed;
    }

    private static final float JUMP_PEAK = 3.2f;

    private final List<Jumper> jumpers = new ArrayList<>();
    private double lastPassDay = -1;
    private float wingPhase;
    private float jumpTimer;

    public List<Jumper> jumpers() {
        return jumpers;
    }

    private final List<float[]> splashes = new ArrayList<>();

    /**
     * Where fish fell back into the water since the last call. The sound is
     * the re-entry, not the leap: a fish leaving the water is silent.
     */
    public List<float[]> drainSplashes() {
        if (splashes.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<float[]> out = new ArrayList<>(splashes);
        splashes.clear();
        return out;
    }

    /**
     * Height above the water surface at this point in the arc.
     */
    public float jumpHeight(Jumper j) {
        return (float) Math.sin(j.phase * Math.PI) * JUMP_PEAK;
    }

    public int jumpFrame(Jumper j) {
        return j.phase < 0.35f ? 0 : (j.phase < 0.65f ? 1 : 2);
    }

    /**
     * Leaping fish, on real time rather than game days.
     *
     * A leap lasts about a second whatever the game speed: at forty times speed
     * a physically-scaled jump would be a blur, and the point of it is that the
     * player notices water is alive.
     */
    public void advanceVisuals(float tpf, float focusX, float focusZ) {
        for (int i = jumpers.size() - 1; i >= 0; i--) {
            Jumper j = jumpers.get(i);
            j.phase += tpf / j.duration;
            if (!j.landed && j.phase >= 0.9f) {
                j.landed = true;
                splashes.add(new float[]{j.x, j.z});
            }
            if (j.phase >= 1f) {
                jumpers.set(i, jumpers.get(jumpers.size() - 1));
                jumpers.remove(jumpers.size() - 1);
            }
        }

        jumpTimer -= tpf;
        if (jumpTimer > 0f || jumpers.size() >= 3) {
            return;
        }
        // An occasional leap: often enough to notice the water is alive,
        // rare enough that it stays a small surprise.
        jumpTimer = 4f + rng.nextFloat() * 9f;

        // Only where the player is looking; a leap across the map is a sound
        // with no picture.
        for (int i = 0; i < 40; i++) {
            float x = focusX + (rng.nextFloat() - 0.5f) * 140f;
            float z = focusZ + (rng.nextFloat() - 0.5f) * 140f;
            int ix = Math.round(x);
            int iz = Math.round(z);
            int max = BattleMap.VERTS - 1;
            if (ix < 2 || iz < 2 || ix > max - 2 || iz > max - 2) {
                continue;
            }
            // Open water under the whole arc, not one wet vertex in a beach.
            if (!map.isFishingWater(x, z) || !map.isFishingWater(x + 2, z)
                    || !map.isFishingWater(x - 2, z) || !map.isFishingWater(x, z + 2)
                    || !map.isFishingWater(x, z - 2)) {
                continue;
            }
            Jumper j = new Jumper();
            j.x = x;
            j.z = z;
            j.duration = 0.9f + rng.nextFloat() * 0.5f;
            j.facingLeft = rng.nextBoolean();
            jumpers.add(j);
            return;
        }
    }

    public Fauna(BattleMap map, long seed) {
        this.map = map;
        this.rng = new Random(seed ^ 0x5DEECE66DL);
        seedGrass();
        seedSheep();
        seedDeer();
        // One pack roams the region from the start: wolves are part of the
        // land, not only a winter visitor.
        seedWolves(false);
        seedFlocks();
    }

    /**
     * A region's character on first entry: wolf country gets more packs,
     * good hunting country more deer.
     */
    public void settle(RegionTraits traits) {
        for (int i = 0; i < traits.extraPacks(); i++) {
            seedWolves(false);
        }
        if (traits.extraDeer() > 0) {
            seedHerds(true, traits.extraDeer(), 3, 5);
        }
    }

    public List<Sheep> sheep() {
        return sheep;
    }

    public List<Flock> flocks() {
        return flocks;
    }

    /** Sheep only, not deer: what the bleating is scheduled from. */
    public int sheepCount() {
        int n = 0;
        for (Sheep s : sheep) {
            if (!s.deer && !s.wolf) {
                n++;
            }
        }
        return n;
    }

    public int deerCount() {
        int n = 0;
        for (Sheep s : sheep) {
            if (s.deer) {
                n++;
            }
        }
        return n;
    }

    public int wolfCount() {
        int n = 0;
        for (Sheep s : sheep) {
            if (s.wolf) {
                n++;
            }
        }
        return n;
    }

    /** Kills by wolves since the last call, for the message log. */
    private final List<float[]> wolfKills = new ArrayList<>();

    public List<float[]> drainWolfKills() {
        if (wolfKills.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<float[]> out = new ArrayList<>(wolfKills);
        wolfKills.clear();
        return out;
    }

    public float wingPhase() {
        return wingPhase;
    }

    public float grassAt(float x, float z) {
        return grass[grassIndex(x, z)];
    }

    // ------------------------------------------------------------ movement
    /**
     * Continuous motion, advanced in elapsed game days.
     */
    public void advance(float gameDays) {
        if (gameDays <= 0f) {
            return;
        }
        wingPhase += gameDays * 60f;
        ageCarcasses(gameDays);
        // The wolves once per tick, not searched for again by every sheep.
        if (pack == null) {
            pack = new ArrayList<>();
        }
        pack.clear();
        for (Sheep s : sheep) {
            if (s.wolf) {
                pack.add(s);
            }
        }

        lodTick++;
        float fullDays = gameDays;
        boolean lod = focusSet;
        for (int i = 0; i < sheep.size(); i++) {
            Sheep s = sheep.get(i);
            gameDays = fullDays;
            if (lod && Math.abs(s.x - focusX) + Math.abs(s.z - focusZ) > focusReach) {
                // Far out of view: a coarser step a third as often.
                s.lodCarry += fullDays;
                if ((lodTick + i) % 3 != 0) {
                    continue;
                }
                gameDays = s.lodCarry;
            }
            s.lodCarry = 0f;
            s.moving = false;
            if (s.wolf) {
                hunt(s, gameDays);
            } else if (!s.hunted) {
                fleeWolves(s);
            }
            if (s.hunted || s.fleeing > 0f || s.chasing != null) {
                s.resting = 0f;
            }
            s.resting = Math.max(0f, s.resting - gameDays);
            if (s.hunted) {
                // A quarry that keeps grazing away from its killer is why the
                // hunter used to mime a kill and come home with nothing.
                continue;
            }
            // A deer already marked as somebody's quarry is being stalked,
            // not chased: it keeps grazing until the hunter is upon it.
            if (s.deer && !s.claimed) {
                spook(s);
                s.fleeing = Math.max(0f, s.fleeing - gameDays);
            }
            float dx = s.targetX - s.x;
            float dz = s.targetZ - s.z;
            float dist = (float) Math.sqrt(dx * dx + dz * dz);
            if (dist < 1.5f) {
                continue;
            }
            float pace = s.wolf ? (s.chasing != null || s.fleeing > 0f ? WOLF_CHASE : WOLF_SPEED)
                    : s.deer ? (s.fleeing > 0f ? DEER_FLIGHT : DEER_SPEED)
                    : (s.fleeing > 0f ? SHEEP_SPEED * 1.8f : SHEEP_SPEED);
            if (!s.deer && !s.wolf) {
                s.fleeing = Math.max(0f, s.fleeing - gameDays);
            }
            float step = Math.min(dist, pace * gameDays * (s.adult() ? 1f : 1.2f));
            float nx = s.x + dx / dist * step;
            float nz = s.z + dz / dist * step;

            // The target is always on land, but the straight line to it need
            // not be - a bay between here and there is exactly the case that
            // put sheep on the water.
            if (!walkable(nx, nz)) {
                // Feel round the water's edge before giving up: a lake
                // between a wolf and its quarry used to pin the wolf to the
                // shore for the rest of its life.
                boolean found = false;
                float ux = dx / dist, uz = dz / dist;
                for (float turn : DETOURS) {
                    float c = (float) Math.cos(turn), sn = (float) Math.sin(turn);
                    float tx = s.x + (ux * c - uz * sn) * step, tz = s.z + (ux * sn + uz * c) * step;
                    if (walkable(tx, tz)) {
                        nx = tx;
                        nz = tz;
                        found = true;
                        break;
                    }
                }
                if (!found) {
                    if (s.wolf) {
                        s.chasing = null;
                    }
                    s.targetX = s.x;
                    s.targetZ = s.z;
                    continue;
                }
            }
            s.facing = Unit.direction(nx - s.x, nz - s.z);
            s.x = nx;
            s.z = nz;
            s.moving = true;
            s.walk += step;

            // Leg animation is driven by distance covered, not by time, so a
            // grazing sheep stands still instead of marching on the spot.
            s.strideCarry += step;
            if (s.strideCarry >= 1.1f) {
                s.strideCarry = 0f;
                s.frame = (s.frame + 1) & 3;
            }
        }

        for (Flock f : flocks) {
            f.angle += f.speed * gameDays;
        }
    }

    // ---------------------------------------------------------- simulation
    /**
     * Decisions and growth, run at most once per game day.
     */
    public void simulate(double day, GameClock.Season season) {
        if (lastPassDay >= 0 && day - lastPassDay < 1.0) {
            return;
        }
        boolean first = lastPassDay < 0;
        lastPassDay = day;
        if (first) {
            return;
        }

        growGrass(season);

        for (int i = sheep.size() - 1; i >= 0; i--) {
            Sheep s = sheep.get(i);
            s.ageDays += 1f;

            int cell = grassIndex(s.x, s.z);
            float available = grass[cell];
            boolean arrived = Math.abs(s.targetX - s.x) < 2f && Math.abs(s.targetZ - s.z) < 2f;

            if (s.wolf) {
                // Meat or nothing: a pack that cannot hunt starves and
                // leaves the region to the shepherds.
                s.hunger += season == GameClock.Season.WINTER ? 0.06f
                        : (season == GameClock.Season.SUMMER ? 0.025f : 0.04f);
                if (s.hunger > 1.6f || s.ageDays > SHEEP_LIFESPAN) {
                    // Starved or old, it lies down and dies where it is:
                    // nothing on the map simply vanishes.
                    slaughter(s);
                    continue;
                }
                wolfDay(s, season);
                continue;
            }
            // Deer browse as they go; sheep graze where they stop.
            if (s.resting > 0f) {
                // Chewing the cud: it neither crops the grass bare where it
                // lies nor grows much hungrier.
                s.hunger += 0.05f;
            } else if ((arrived || (s.deer && s.fleeing <= 0f)) && available > 0.08f) {
                float eaten = Math.min(available, 0.30f);
                grass[cell] = available - eaten;
                s.hunger = Math.max(0f, s.hunger - eaten * 2.4f);
            } else {
                s.hunger += 0.16f;
            }
            if (!arrived && !s.deer) {
                s.hunger += 0.06f;
            }

            if (s.hunger > 1f || s.ageDays > SHEEP_LIFESPAN) {
                slaughter(s);
                continue;
            }
            if (arrived && !settleDown(s)) {
                chooseTarget(s);
            }
            breed(s, season);
        }

        // A handful is not a herd that can breed back: when sheep or deer
        // are nearly gone, a few more wander in from beyond the map - on
        // foot, over the border, like the wolves.
        if (deerCount() < 4 && rng.nextFloat() < 0.03f) {
            wanderIn(true, 3 + rng.nextInt(2));
        }
        if (sheepCount() < 10 && rng.nextFloat() < 0.03f) {
            wanderIn(false, 5 + rng.nextInt(2));
        }
        // A pack drifts in from the wild when none is about - most often
        // with the cold, when the hills beyond are emptier still.
        // Wolves are part of the land and keep themselves going by breeding;
        // only after a long spell with none at all does a new pack come in
        // over the border - walking in from the wild, not appearing.
        roamWolves();
        int wolves = wolfCount();
        if (wolves == 1) {
            // A lone wolf does not stay lone for ever: before long a mate
            // comes over the border to join it.
            loneDays += 1f;
            if (loneDays > 40f && rng.nextFloat() < 0.05f) {
                loneDays = 0f;
                immigrant();
            }
        } else {
            loneDays = 0f;
        }
        if (wolves == 0) {
            wolflessDays += 1f;
            boolean cold = season == GameClock.Season.AUTUMN || season == GameClock.Season.WINTER;
            if (wolflessDays > 30f && rng.nextFloat() < (cold ? 0.06f : 0.02f)) {
                seedWolves(true);
                wolflessDays = 0f;
            }
        } else {
            wolflessDays = 0f;
        }
    }

    /**
     * Lambing and calving follow the year: most young come in spring, some
     * in summer, almost none after. Only well-fed females breed (half the
     * adults, by variant), and a ewe in a good spring often has twins - which
     * is what lets a flock outgrow the hunters around it.
     */
    private void breed(Sheep s, GameClock.Season season) {
        if (!s.adult() || (s.variant & 1) == 0 || s.hunger > 0.4f) {
            return;
        }
        float chance;
        switch (season) {
            case SPRING:
                chance = s.deer ? 0.06f : 0.07f;
                break;
            case SUMMER:
                chance = s.deer ? 0.025f : 0.03f;
                break;
            case AUTUMN:
                chance = s.deer ? 0f : 0.008f;
                break;
            default:
                chance = 0f;
                break;
        }
        int cap = s.deer ? MAX_DEER : MAX_SHEEP;
        int have = s.deer ? deerCount() : sheepCount();
        if (have >= cap || rng.nextFloat() >= chance) {
            return;
        }
        int young = (!s.deer && season == GameClock.Season.SPRING && rng.nextFloat() < 0.3f) ? 2 : 1;
        for (int k = 0; k < young; k++) {
            Sheep child = addSheep(s.x + rng.nextFloat() * 4f - 2f, s.z + rng.nextFloat() * 4f - 2f, 0f, s.deer);
            if (child != null) {
                child.targetX = s.targetX;
                child.targetZ = s.targetZ;
            }
        }
    }

    /**
     * A wolf on the trail closes on its quarry and pulls it down on contact;
     * the kill is left as a carcass like any other. Wolves are as shy of an
     * army as deer are.
     */
    private void hunt(Sheep w, float gameDays) {
        spook(w);
        w.fleeing = Math.max(0f, w.fleeing - gameDays);
        if (w.fleeing > 0f) {
            w.chasing = null;
            return;
        }
        Sheep prey = w.chasing;
        if (prey == null) {
            return;
        }
        if (!sheep.contains(prey) || prey.wolf) {
            w.chasing = null;
            return;
        }
        w.chaseDays += gameDays;
        float far = (float) Math.hypot(prey.x - w.x, prey.z - w.z);
        if (w.chaseDays > CHASE_DAYS || far > 110f) {
            // Outrun or lost: the pack lets it go and casts about again.
            w.chasing = null;
            w.chaseDays = 0f;
            return;
        }
        w.targetX = prey.x;
        w.targetZ = prey.z;
        float dx = prey.x - w.x, dz = prey.z - w.z;
        if (dx * dx + dz * dz < 1.6f * 1.6f) {
            w.chaseDays = 0f;
            if (slaughter(prey)) {
                wolfKills.add(new float[]{prey.x, prey.z});
            }
            // The whole pack feeds on the kill, not only the one that made it.
            for (Sheep mate : sheep) {
                if (mate.wolf && Math.hypot(mate.x - w.x, mate.z - w.z) < 45) {
                    mate.hunger = Math.max(0f, mate.hunger - 1.0f);
                    if (mate.chasing == prey) {
                        mate.chasing = null;
                    }
                }
            }
            w.chasing = null;
            // The pack eats where it killed.
            w.targetX = w.x;
            w.targetZ = w.z;
        }
    }

    /** Grazing animals that catch a wolf's scent run from it. */
    /** Not saved: rebuilt every tick (and so created again after a load). */
    private transient List<Sheep> pack;

    private void fleeWolves(Sheep s) {
        if (s.fleeing > 0f) {
            return;
        }
        for (Sheep w : pack) {
            float dx = s.x - w.x, dz = s.z - w.z;
            float d2 = dx * dx + dz * dz;
            if (d2 < WOLF_SCENT * WOLF_SCENT && d2 > 1e-4f) {
                float d = (float) Math.sqrt(d2);
                float tx = s.x + dx / d * 24f, tz = s.z + dz / d * 24f;
                if (walkable(tx, tz)) {
                    s.targetX = tx;
                    s.targetZ = tz;
                    s.fleeing = s.deer ? 0.8f : 0.5f;
                }
                return;
            }
        }
    }

    /** A deer that sees an army close by bolts directly away from it. */
    private void spook(Sheep s) {
        Unit near = null;
        float best = DEER_SHY * DEER_SHY;
        for (Unit u : threats) {
            if (!u.alive()) {
                continue;
            }
            // The band hunting this very animal stalks it rather than
            // scaring it off; it freezes when the captain closes in.
            Warband band = u instanceof Warband.Captain ? ((Warband.Captain) u).band
                    : (u instanceof Warband.Soldier ? ((Warband.Soldier) u).band : null);
            if (band != null && band.quarry() == s) {
                continue;
            }
            float dx = u.x - s.x, dz = u.z - s.z;
            float d = dx * dx + dz * dz;
            if (d < best) {
                best = d;
                near = u;
            }
        }
        if (near == null) {
            return;
        }
        float dx = s.x - near.x, dz = s.z - near.z;
        float d = (float) Math.sqrt(dx * dx + dz * dz) + 0.01f;
        for (int i = 0; i < 6; i++) {
            float spread = (rng.nextFloat() - 0.5f) * (0.6f + i * 0.4f);
            float c = (float) Math.cos(spread), sn = (float) Math.sin(spread);
            float ux = (dx / d) * c - (dz / d) * sn, uz = (dx / d) * sn + (dz / d) * c;
            float tx = s.x + ux * 34f, tz = s.z + uz * 34f;
            if (walkable(tx, tz)) {
                s.targetX = tx;
                s.targetZ = tz;
                s.fleeing = 0.8f;
                return;
            }
        }
    }

    private void growGrass(GameClock.Season season) {
        float rate;
        switch (season) {
            case SPRING:
                rate = 0.075f;
                break;
            case SUMMER:
                rate = 0.055f;
                break;
            case AUTUMN:
                rate = 0.025f;
                break;
            case WINTER:
            default:
                rate = 0f;
                break;
        }
        if (rate <= 0f) {
            return;
        }
        for (int i = 0; i < grass.length; i++) {
            float g = grass[i];
            if (g > 0f && g < 1f) {
                grass[i] = Math.min(1f, g + rate);
            }
        }
    }

    /**
     * Whether an animal that has got where it was going stays there a while.
     * Fed, it lies down for a day or three to chew it over, the more readily
     * when others by it are down already.
     */
    private boolean settleDown(Sheep s) {
        if (s.resting > 0f) {
            return true;
        }
        if (s.fleeing > 0f || s.claimed || s.hunger > (s.wolf ? 0.35f : 0.3f)) {
            return false;
        }
        int company = 0;
        for (Sheep o : sheep) {
            if (o != s && o.resting > 0f && o.wolf == s.wolf && o.deer == s.deer
                    && Math.abs(o.x - s.x) + Math.abs(o.z - s.z) < 14f) {
                company++;
            }
        }
        // A die of its own: the world's is left alone.
        int h = (int) (s.ageDays * 7919f) ^ (int) (s.x * 7351f) * 31 ^ (int) (s.z * 5119f) * 17;
        h ^= h >>> 13;
        h = (h * 0x5BD1E995) >>> 8;
        if (h % 100 >= 16 + Math.min(3, company) * 12) {
            return false;
        }
        s.resting = 1.3f + (h / 100 % 100) * 0.018f;
        return true;
    }

    /**
     * Heads for the best grass within reach, with a random tie-break.
     */
    private void chooseTarget(Sheep s) {
        // Flocks and herds keep together: the centre of the same kind of
        // animal around this one pulls its choice of grazing toward it.
        float hx = 0f, hz = 0f;
        int herd = 0;
        float herdReach = s.wolf ? 60f : (s.deer ? 45f : 35f);
        for (Sheep o : sheep) {
            if (o == s || o.deer != s.deer || o.wolf != s.wolf) {
                continue;
            }
            float dx = o.x - s.x, dz = o.z - s.z;
            if (dx * dx + dz * dz < herdReach * herdReach) {
                hx += o.x;
                hz += o.z;
                herd++;
            }
        }
        if (herd > 0) {
            hx /= herd;
            hz /= herd;
        }
        float bestScore = -1e9f;
        float bx = s.x, bz = s.z;
        for (int i = 0; i < 6; i++) {
            float angle = rng.nextFloat() * (float) Math.PI * 2f;
            float reach = s.wolf ? 18f + rng.nextFloat() * 40f
                    : s.deer ? 10f + rng.nextFloat() * 26f : 8f + rng.nextFloat() * 26f;
            float cx = s.x + (float) Math.cos(angle) * reach;
            float cz = s.z + (float) Math.sin(angle) * reach;
            if (!walkable(cx, cz)) {
                continue;
            }
            float score = grass[grassIndex(cx, cz)] + rng.nextFloat() * 0.15f;
            if (s.wolf && !Float.isNaN(roamX)) {
                // Not grass but the pack's road: toward its next stretch.
                score = -(float) Math.hypot(cx - roamX, cz - roamZ) * 0.05f + rng.nextFloat() * 0.6f;
            }
            if (herd > 0) {
                float dh = (float) Math.hypot(cx - hx, cz - hz);
                score -= Math.max(0f, dh - 8f) * 0.02f;
            }
            if (score > bestScore) {
                bestScore = score;
                bx = cx;
                bz = cz;
            }
        }
        s.targetX = bx;
        s.targetZ = bz;
    }

    // ------------------------------------------------------------- seeding
    private void seedGrass() {
        int step = (BattleMap.VERTS - 1) / GRASS_RES;
        for (int j = 0; j < GRASS_RES; j++) {
            for (int i = 0; i < GRASS_RES; i++) {
                int mx = i * step;
                int mz = j * step;
                // Capacity comes from the soil model rather than from height:
                // a damp meadow high on a shoulder still feeds a flock, and a
                // sandbar at sea level does not.
                float cap = map.soil(mx, mz);
                grass[j * GRASS_RES + i] = cap * (0.45f + rng.nextFloat() * 0.55f);
            }
        }
    }

    /**
     * A wolf's day: hungry, it picks the nearest animal worth the chase -
     * lambs and fawns first - and the rest of the pack takes up the same
     * quarry. Fed, it roams the pack's range. In winter they are hungrier
     * and bolder; in spring a fed pack breeds.
     */
    private transient Pathfinder paths;
    private transient float focusX, focusZ, focusReach;
    private transient boolean focusSet;
    private transient int lodTick;

    /** Where the camera looks; animals far from it move in coarser steps. */
    public void setFocus(float x, float z, float reach) {
        focusSet = true;
        focusX = x;
        focusZ = z;
        focusReach = reach * 1.4f + 80f;
    }

    /** Lets the pack judge which quarry it can actually reach over land. */
    public void setPathfinder(Pathfinder paths) {
        this.paths = paths;
    }

    /** Where shepherds watch their flocks today: {x, z}. Set by the villages. */
    private transient List<float[]> guards;

    public void setGuards(List<float[]> guards) {
        this.guards = guards;
    }

    /** Whether a shepherd watches the flock at this point. */
    public boolean guarded(float x, float z) {
        if (guards == null) {
            return false;
        }
        for (float[] g : guards) {
            float dx = g[0] - x, dz = g[1] - z;
            if (dx * dx + dz * dz < SHEPHERD_WATCH * SHEPHERD_WATCH) {
                return true;
            }
        }
        return false;
    }

    /** How far from his post a shepherd's watch reaches. */
    public static final float SHEPHERD_WATCH = 30f;

    private void wolfDay(Sheep w, GameClock.Season season) {
        boolean winter = season == GameClock.Season.WINTER;
        if (w.chasing == null && w.hunger > (winter ? 0.35f : 0.5f)) {
            Sheep best = null;
            // The hungrier, the further it will go for a meal.
            float range = (winter ? 90f : 60f) * (1f + Math.min(1f, w.hunger));
            float bestD = range * range;
            // Thin game is hard to find: a scattered last few are passed
            // over unless the pack is starving, so prey and pack can both
            // go on living on the same land.
            boolean starving = w.hunger > 1.2f;
            boolean sheepThin = sheepCount() < 20, deerThin = deerCount() < 6;
            for (Sheep o : sheep) {
                if (o.wolf || o.hunted) {
                    continue;
                }
                // A flock with its shepherd standing by: not worth the risk
                // unless the pack is starving.
                if (!starving && !o.deer && guarded(o.x, o.z)) {
                    continue;
                }
                if (!starving && (o.deer ? deerThin : sheepThin)) {
                    continue;
                }
                float dx = o.x - w.x, dz = o.z - w.z;
                float d = (dx * dx + dz * dz) * (o.adult() ? 1f : 0.5f);
                // Deer are fleeter: worth it only close; sheep are the
                // pack's bread. Nothing across water is worth starting.
                if (o.deer) {
                    d *= 1.8f;
                }
                // Desperate, it tries even round the water.
                if (d < bestD && w.hunger < 1.0f && paths != null && !paths.clear(w.x, w.z, o.x, o.z)) {
                    continue;
                }
                if (d < bestD) {
                    bestD = d;
                    best = o;
                }
            }
            if (best == null && w.hunger > 0.8f) {
                // Nothing within reach: the pack's rounds turn toward the
                // nearest flock or herd, wherever it grazes.
                float nd = Float.MAX_VALUE;
                for (Sheep o : sheep) {
                    if (!o.wolf) {
                        float d = (o.x - w.x) * (o.x - w.x) + (o.z - w.z) * (o.z - w.z);
                        if (d < nd) {
                            nd = d;
                            roamX = o.x;
                            roamZ = o.z;
                        }
                    }
                }
                roamDays = 4f;
            }
            if (best != null) {
                for (Sheep mate : sheep) {
                    if (mate.wolf && mate.chasing == null
                            && Math.hypot(mate.x - w.x, mate.z - w.z) < 30) {
                        mate.chasing = best;
                        mate.chaseDays = 0f;
                    }
                }
            }
        }
        if (w.chasing == null && Math.abs(w.targetX - w.x) < 2f && Math.abs(w.targetZ - w.z) < 2f
                && !settleDown(w)) {
            chooseTarget(w);
        }
        // A fed she-wolf whelps once in spring: a litter of two to four
        // that follows the pack and grows into it.
        if (season == GameClock.Season.SPRING && w.adult() && (w.variant & 1) == 1
                && w.hunger < 0.45f && w.ageDays - w.lastLitter > 120f
                && wolfCount() < MAX_WOLVES && rng.nextFloat() < 0.04f) {
            w.lastLitter = w.ageDays;
            int pups = 2 + rng.nextInt(3);
            for (int k = 0; k < pups && wolfCount() < MAX_WOLVES; k++) {
                Sheep pup = addAnimal(w.x + rng.nextFloat() * 2f - 1f, w.z + rng.nextFloat() * 2f - 1f, 0f, Kind.WOLF);
                if (pup != null) {
                    pup.targetX = w.targetX;
                    pup.targetZ = w.targetZ;
                }
            }
        }
    }

    private float loneDays;

    /** One wolf walking in over the border toward the one already here. */
    private void immigrant() {
        Sheep lone = null;
        for (Sheep o : sheep) {
            if (o.wolf) {
                lone = o;
            }
        }
        if (lone == null) {
            return;
        }
        for (int attempt = 0; attempt < 100; attempt++) {
            float along = rng.nextFloat() * (BattleMap.VERTS - 40) + 20;
            int side = rng.nextInt(4);
            float x = side == 0 ? 3 : side == 1 ? BattleMap.VERTS - 3 : along;
            float z = side == 2 ? 3 : side == 3 ? BattleMap.VERTS - 3 : along;
            if (!walkable(x, z)) {
                continue;
            }
            Sheep w = addAnimal(x, z, ADULT_AT_DAYS + rng.nextFloat() * 200f, Kind.WOLF);
            if (w != null) {
                // The opposite sex to the lone one, so the two can breed.
                w.variant = (byte) ((lone.variant & 1) == 0 ? (w.variant | 1) : (w.variant & ~1));
                w.targetX = lone.x;
                w.targetZ = lone.z;
            }
            return;
        }
    }

    /** Days with no wolf in the region; a new pack only comes after a long spell. */
    private float wolflessDays;
    /** Where the pack is heading on its rounds; moved on every week or two. */
    private float roamX = Float.NaN, roamZ = Float.NaN, roamDays;

    /**
     * A pack travels: its range is the whole region, worked a part at a time.
     * Every week or two the pack picks a new stretch of country far from the
     * last and drifts there, so wolves turn up in every corner over a year
     * rather than haunting one hill.
     */
    private void roamWolves() {
        roamDays -= 1f;
        if (roamDays > 0f && !Float.isNaN(roamX)) {
            return;
        }
        roamDays = 7f + rng.nextFloat() * 9f;
        for (int t = 0; t < 40; t++) {
            float x = 20f + rng.nextFloat() * (BattleMap.VERTS - 40f);
            float z = 20f + rng.nextFloat() * (BattleMap.VERTS - 40f);
            if (!walkable(x, z)) {
                continue;
            }
            if (!Float.isNaN(roamX) && Math.hypot(x - roamX, z - roamZ) < BattleMap.VERTS * 0.3f) {
                continue;
            }
            roamX = x;
            roamZ = z;
            return;
        }
    }

    /**
     * @param fromEdge a pack arriving later walks in over the border from the
     *                 wild; the first one already lives somewhere inland
     */
    private void seedWolves(boolean fromEdge) {
        for (int attempt = 0; attempt < 400; attempt++) {
            float x, z;
            float along = rng.nextFloat() * (BattleMap.VERTS - 40) + 20;
            int side = rng.nextInt(4);
            if (fromEdge) {
                x = side == 0 ? 3 : side == 1 ? BattleMap.VERTS - 3 : along;
                z = side == 2 ? 3 : side == 3 ? BattleMap.VERTS - 3 : along;
            } else {
                // The den is where the game is: of a dozen likely spots, the
                // one with most animals grazing round it.
                float bx = Float.NaN, bz = Float.NaN;
                int bestN = -1;
                for (int t = 0; t < 12; t++) {
                    float cx = 30 + rng.nextFloat() * (BattleMap.VERTS - 60);
                    float cz = 30 + rng.nextFloat() * (BattleMap.VERTS - 60);
                    if (!walkable(cx, cz)) {
                        continue;
                    }
                    int n = 0;
                    for (Sheep o : sheep) {
                        if (!o.wolf && Math.abs(o.x - cx) < 70 && Math.abs(o.z - cz) < 70) {
                            n++;
                        }
                    }
                    if (n > bestN) {
                        bestN = n;
                        bx = cx;
                        bz = cz;
                    }
                }
                x = Float.isNaN(bx) ? 30 + rng.nextFloat() * (BattleMap.VERTS - 60) : bx;
                z = Float.isNaN(bz) ? 30 + rng.nextFloat() * (BattleMap.VERTS - 60) : bz;
            }
            if (!walkable(x, z)) {
                continue;
            }
            float inX = BattleMap.VERTS / 2f - x, inZ = BattleMap.VERTS / 2f - z;
            float len = (float) Math.max(1, Math.hypot(inX, inZ));
            for (int k = 0; k < PACK; k++) {
                Sheep w = addAnimal(x + (rng.nextFloat() - 0.5f) * 4f, z + (rng.nextFloat() - 0.5f) * 4f,
                        ADULT_AT_DAYS + rng.nextFloat() * 300f, Kind.WOLF);
                if (w != null && fromEdge) {
                    // Heading in, off the border where they came from.
                    w.targetX = x + inX / len * 45f;
                    w.targetZ = z + inZ / len * 45f;
                }
            }
            return;
        }
    }

    private enum Kind { SHEEP, DEER, WOLF }

    private Sheep addAnimal(float x, float z, float ageDays, Kind kind) {
        Sheep s = addSheep(x, z, ageDays, kind == Kind.DEER);
        if (s != null && kind == Kind.WOLF) {
            s.wolf = true;
            s.hunger = 0.3f;
        }
        return s;
    }

    /** Flocks of five to nine, scattered over good grass. */
    private void seedSheep() {
        seedHerds(false, START_SHEEP, 5, 9);
    }

    /** Small herds of three to five, out in the wilder country. */
    private void seedDeer() {
        seedHerds(true, START_DEER, 3, 5);
    }

    /** A small herd walking in over the border toward good grass. */
    private void wanderIn(boolean deer, int n) {
        for (int attempt = 0; attempt < 100; attempt++) {
            float along = rng.nextFloat() * (BattleMap.VERTS - 40) + 20;
            int side = rng.nextInt(4);
            float x = side == 0 ? 3 : side == 1 ? BattleMap.VERTS - 3 : along;
            float z = side == 2 ? 3 : side == 3 ? BattleMap.VERTS - 3 : along;
            if (!walkable(x, z)) {
                continue;
            }
            float inX = BattleMap.VERTS / 2f - x, inZ = BattleMap.VERTS / 2f - z;
            float len = (float) Math.max(1, Math.hypot(inX, inZ));
            for (int k = 0; k < n; k++) {
                Sheep a = addSheep(x + (rng.nextFloat() - 0.5f) * 3f, z + (rng.nextFloat() - 0.5f) * 3f,
                        ADULT_AT_DAYS + rng.nextFloat() * 200f, deer);
                if (a != null) {
                    a.targetX = x + inX / len * 35f;
                    a.targetZ = z + inZ / len * 35f;
                }
            }
            return;
        }
    }

    private void seedHerds(boolean deer, int total, int min, int max) {
        int guard = 0;
        int placed = 0;
        while (placed < total && guard++ < 4000) {
            float x = rng.nextFloat() * (BattleMap.VERTS - 2);
            float z = rng.nextFloat() * (BattleMap.VERTS - 2);
            if (!walkable(x, z) || grass[grassIndex(x, z)] < 0.4f) {
                continue;
            }
            int n = min + rng.nextInt(max - min + 1);
            for (int k = 0; k < n && placed < total; k++) {
                float px = x + (rng.nextFloat() - 0.5f) * 10f;
                float pz = z + (rng.nextFloat() - 0.5f) * 10f;
                if (addSheep(px, pz, rng.nextFloat() * SHEEP_LIFESPAN * 0.5f, deer) != null) {
                    placed++;
                }
            }
        }
    }

    private Sheep addSheep(float x, float z, float ageDays, boolean deer) {
        if (!walkable(x, z)) {
            return null;
        }
        Sheep s = new Sheep();
        s.x = x;
        s.z = z;
        s.targetX = x;
        s.targetZ = z;
        s.ageDays = ageDays;
        s.hunger = 0.2f;
        s.variant = (byte) rng.nextInt(VARIANTS);
        s.deer = deer;
        // Not from the dice: that would change everything after it.
        s.coat = (byte) Math.floorMod(Math.round(x * 7f) * 31 + Math.round(z * 13f) * 17, 60);
        sheep.add(s);
        chooseTarget(s);
        return s;
    }

    private void seedFlocks() {
        for (int i = 0; i < FLOCKS; i++) {
            Flock f = new Flock();
            f.homeX = 60f + rng.nextFloat() * (BattleMap.span() - 120f);
            f.homeZ = 60f + rng.nextFloat() * (BattleMap.span() - 120f);
            f.radius = 40f + rng.nextFloat() * 70f;
            f.angle = rng.nextFloat() * (float) Math.PI * 2f;
            f.speed = (rng.nextBoolean() ? 1f : -1f) * (0.6f + rng.nextFloat() * 0.5f);
            f.altitude = 34f + rng.nextFloat() * 26f;
            for (int k = 0; k < BIRDS_PER_FLOCK; k++) {
                Bird b = new Bird();
                b.offsetX = (rng.nextFloat() - 0.5f) * 22f;
                b.offsetZ = (rng.nextFloat() - 0.5f) * 22f;
                b.offsetY = (rng.nextFloat() - 0.5f) * 9f;
                b.phase = rng.nextFloat() * 6.28f;
                f.birds[k] = b;
            }
            flocks.add(f);
        }
    }

    /**
     * Distinct individual forms an animal can take.
     */
    public static final int VARIANTS = 4;

    // -------------------------------------------------------------- helpers
    private boolean walkable(float x, float z) {
        int max = BattleMap.VERTS - 1;
        int ix = Math.round(x);
        int iz = Math.round(z);
        // A one-cell margin, so nothing ends up standing on the outer edge
        // where half its sprite hangs over the blurred surround.
        if (ix < 1 || iz < 1 || ix > max - 1 || iz > max - 1) {
            return false;
        }
        return !map.isWater(ix, iz);
    }

    private static int grassIndex(float x, float z) {
        int gx = (int) (x / BattleMap.span() * GRASS_RES);
        int gz = (int) (z / BattleMap.span() * GRASS_RES);
        gx = Math.max(0, Math.min(GRASS_RES - 1, gx));
        gz = Math.max(0, Math.min(GRASS_RES - 1, gz));
        return gz * GRASS_RES + gx;
    }

    /** A killed animal lying where it fell, until it is cut up and gone. */
    public static final class Carcass implements java.io.Serializable {
        private static final long serialVersionUID = 1L;


        public float x, z;
        public int facing;
        public float ageDays;
        public boolean adult;
        public boolean deer;
        public boolean stag;
        public boolean wolf;
        public byte coat;
    }

    /** Game days a carcass lies before only bones are left. */
    public static final float CARCASS_DAYS = 2.5f;

    private final List<Carcass> carcasses = new ArrayList<>();
    private final List<float[]> picked = new ArrayList<>();

    public List<Carcass> carcasses() {
        return carcasses;
    }

    /**
     * Kills an animal where it stands. It falls, lies a while, and leaves
     * bones - a kill that simply vanished read as a bug, not as a hunt.
     *
     * @return false when it was already gone
     */
    public boolean slaughter(Sheep target) {
        if (!remove(target)) {
            return false;
        }
        Carcass c = new Carcass();
        c.x = target.x;
        c.z = target.z;
        c.facing = target.facing;
        c.adult = target.adult();
        c.deer = target.deer;
        c.wolf = target.wolf;
        c.stag = target.stag();
        c.coat = target.coat;
        carcasses.add(c);
        return true;
    }

    /** Places where a carcass was picked clean since the last call. */
    public List<float[]> drainPicked() {
        if (picked.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<float[]> out = new ArrayList<>(picked);
        picked.clear();
        return out;
    }

    private void ageCarcasses(float gameDays) {
        for (int i = carcasses.size() - 1; i >= 0; i--) {
            Carcass c = carcasses.get(i);
            c.ageDays += gameDays;
            if (c.ageDays > CARCASS_DAYS) {
                carcasses.remove(i);
                picked.add(new float[]{c.x, c.z});
            }
        }
    }

    /**
     * Removes a specific animal; true when it was still in the flock.
     */
    public boolean remove(Sheep target) {
        for (int i = 0; i < sheep.size(); i++) {
            if (sheep.get(i) == target) {
                sheep.set(i, sheep.get(sheep.size() - 1));
                sheep.remove(sheep.size() - 1);
                return true;
            }
        }
        return false;
    }
}
