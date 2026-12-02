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
public final class Fauna {

    /**
     * Grass grid resolution; one cell is four world units across.
     */
    public static final int GRASS_RES = 128;

    private static final int MAX_SHEEP = 90;
    private static final int START_SHEEP = 24;

    private static final int FLOCKS = 5;
    private static final int BIRDS_PER_FLOCK = 9;

    /**
     * World units a sheep covers in one game day.
     */
    private static final float SHEEP_SPEED = 11f;

    private static final float ADULT_AT_DAYS = 60f;
    private static final float SHEEP_LIFESPAN = 620f;

    public static final class Sheep {

        public float x, z;
        public float targetX, targetZ;
        public float hunger;
        public float ageDays;
        public byte variant;
        public int frame;
        public float strideCarry;

        /** Distance walked, for the leg cycle; and where it last headed. */
        public float walk;
        public boolean moving;
        public int facing;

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

        public boolean adult() {
            return ageDays >= ADULT_AT_DAYS;
        }
    }

    public static final class Bird {

        public float offsetX, offsetZ, offsetY;
        public float phase;
    }

    public static final class Flock {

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
    public static final class Jumper {

        public float x, z;
        public float phase;
        public float duration;
        public boolean facingLeft;
    }

    private static final float JUMP_PEAK = 3.2f;

    private final List<Jumper> jumpers = new ArrayList<>();
    private double lastPassDay = -1;
    private float wingPhase;
    private float jumpTimer;
    private boolean splashed;

    public List<Jumper> jumpers() {
        return jumpers;
    }

    /**
     * True once per leap, for the caller to turn into a sound.
     */
    public boolean consumeSplash() {
        boolean was = splashed;
        splashed = false;
        return was;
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
            if (j.phase >= 1f) {
                jumpers.set(i, jumpers.get(jumpers.size() - 1));
                jumpers.remove(jumpers.size() - 1);
            }
        }

        jumpTimer -= tpf;
        if (jumpTimer > 0f || jumpers.size() >= 6) {
            return;
        }
        jumpTimer = 1.2f + rng.nextFloat() * 3.5f;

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
            if (!map.isOpenWater(x, z) || !map.isOpenWater(x + 2, z)
                    || !map.isOpenWater(x - 2, z) || !map.isOpenWater(x, z + 2)
                    || !map.isOpenWater(x, z - 2)) {
                continue;
            }
            Jumper j = new Jumper();
            j.x = x;
            j.z = z;
            j.duration = 0.9f + rng.nextFloat() * 0.5f;
            j.facingLeft = rng.nextBoolean();
            jumpers.add(j);
            splashed = true;
            return;
        }
    }

    public Fauna(BattleMap map, long seed) {
        this.map = map;
        this.rng = new Random(seed ^ 0x5DEECE66DL);
        seedGrass();
        seedSheep();
        seedFlocks();
    }

    public List<Sheep> sheep() {
        return sheep;
    }

    public List<Flock> flocks() {
        return flocks;
    }

    public int sheepCount() {
        return sheep.size();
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

        for (Sheep s : sheep) {
            s.moving = false;
            if (s.hunted) {
                // A quarry that keeps grazing away from its killer is why the
                // hunter used to mime a kill and come home with nothing.
                continue;
            }
            float dx = s.targetX - s.x;
            float dz = s.targetZ - s.z;
            float dist = (float) Math.sqrt(dx * dx + dz * dz);
            if (dist < 1.5f) {
                continue;
            }
            float step = Math.min(dist, SHEEP_SPEED * gameDays * (s.adult() ? 1f : 1.2f));
            float nx = s.x + dx / dist * step;
            float nz = s.z + dz / dist * step;

            // The target is always on land, but the straight line to it need
            // not be - a bay between here and there is exactly the case that
            // put sheep on the water.
            if (!walkable(nx, nz)) {
                s.targetX = s.x;
                s.targetZ = s.z;
                continue;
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

            if (arrived && available > 0.08f) {
                float eaten = Math.min(available, 0.30f);
                grass[cell] = available - eaten;
                s.hunger = Math.max(0f, s.hunger - eaten * 2.4f);
            } else {
                s.hunger += 0.16f;
            }
            if (!arrived) {
                s.hunger += 0.06f;
            }

            if (s.hunger > 1f || s.ageDays > SHEEP_LIFESPAN) {
                sheep.set(i, sheep.get(sheep.size() - 1));
                sheep.remove(sheep.size() - 1);
                continue;
            }
            if (arrived) {
                chooseTarget(s);
            }
            if (s.adult() && s.hunger < 0.30f && sheep.size() < MAX_SHEEP
                    && rng.nextFloat() < 0.010f) {
                addSheep(s.x + rng.nextFloat() * 4f - 2f,
                        s.z + rng.nextFloat() * 4f - 2f, 0f);
            }
        }

        if (sheep.isEmpty() && rng.nextFloat() < 0.05f) {
            // A wiped-out flock trickles back rather than leaving the region
            // permanently empty; a dead map teaches the player nothing.
            seedSheep();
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
     * Heads for the best grass within reach, with a random tie-break.
     */
    private void chooseTarget(Sheep s) {
        float bestScore = -1f;
        float bx = s.x, bz = s.z;
        for (int i = 0; i < 6; i++) {
            float angle = rng.nextFloat() * (float) Math.PI * 2f;
            float reach = 8f + rng.nextFloat() * 26f;
            float cx = s.x + (float) Math.cos(angle) * reach;
            float cz = s.z + (float) Math.sin(angle) * reach;
            if (!walkable(cx, cz)) {
                continue;
            }
            float score = grass[grassIndex(cx, cz)] + rng.nextFloat() * 0.15f;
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

    private void seedSheep() {
        int guard = 0;
        while (sheep.size() < START_SHEEP && guard++ < 4000) {
            float x = rng.nextFloat() * (BattleMap.VERTS - 2);
            float z = rng.nextFloat() * (BattleMap.VERTS - 2);
            if (!walkable(x, z) || grass[grassIndex(x, z)] < 0.4f) {
                continue;
            }
            addSheep(x, z, rng.nextFloat() * SHEEP_LIFESPAN * 0.5f);
        }
    }

    private void addSheep(float x, float z, float ageDays) {
        if (!walkable(x, z)) {
            return;
        }
        Sheep s = new Sheep();
        s.x = x;
        s.z = z;
        s.targetX = x;
        s.targetZ = z;
        s.ageDays = ageDays;
        s.hunger = 0.2f;
        s.variant = (byte) rng.nextInt(VARIANTS);
        sheep.add(s);
        chooseTarget(s);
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
    public static final class Carcass {

        public float x, z;
        public int facing;
        public float ageDays;
        public boolean adult;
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
