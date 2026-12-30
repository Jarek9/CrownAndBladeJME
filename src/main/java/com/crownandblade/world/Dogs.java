package com.crownandblade.world;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * The villages' dogs, one to each.
 *
 * Where a village has a shepherd his dog goes with him: at heel on the way
 * out, lying at his feet while the flock feeds, and now and then a run round
 * the outside of it. When a wolf comes near it stands between and barks.
 * Elsewhere it keeps about the houses and sleeps in the sun.
 *
 * Only for show. The dogs change nothing in the world - it is the shepherd
 * who keeps the wolves off - so they are not saved and nobody else knows
 * about them.
 */
public final class Dogs {

    /** Units a game day at a trot and at a run. */
    private static final float TROT = 17f, RUN = 46f;
    /** People a village must have to keep a dog. */
    private static final int KEEPERS = 4;
    private static final float WOLF_NEAR = 34f;

    private enum Plan { HEEL, LIE, ROUND, HOME, FACE }

    public static final class Dog {
        public final Settlement home;
        public float x, z;
        public int facing;
        public float turned = -1f;
        public final Course course = new Course();
        /** Distance covered, and how much of it has been drawn. */
        public float walk, drawn;
        public boolean moving, running, resting;
        /** How many of his master's whistles he has answered. */
        private int heard;
        /** How it is coloured, 0 .. {@link #COATS}. */
        public final int coat;
        public final Posture posture;
        /** 1 while the village stands; it fades when there is nobody left to feed it. */
        public float seen = 1f;

        private Plan plan = Plan.HOME;
        private float tx, tz, wait, bark;
        /** The run round the flock: its middle, how far out, where on the circle and which way. */
        private float cx, cz, r, angle, sweep;

        /** The way round water to where it is going, or null when that is straight ahead. */
        private List<float[]> route;
        private int routeAt;
        private float routeX = Float.NaN, routeZ, routeAge;
        /** Barks at the wolf it is facing. */
        private int warned;

        Dog(Settlement home, int seed) {
            this.home = home;
            coat = Math.floorMod(seed, COATS);
            posture = new Posture(seed);
        }
    }

    public static final int COATS = 4;

    private final Map<Settlement, Dog> dogs = new IdentityHashMap<>();
    private final List<Dog> all = new ArrayList<>();
    private final List<float[]> barks = new ArrayList<>();
    private final Random rng = new Random();

    public List<Dog> all() {
        return all;
    }

    /** Where dogs barked since the last call: {x, z}. */
    public List<float[]> drainBarks() {
        if (barks.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<float[]> out = new ArrayList<>(barks);
        barks.clear();
        return out;
    }

    /** @param reach how far from the middle of the view anything is seen */
    public void advance(float gameDays, float seconds, Settlements settlements, Fauna fauna, BattleMap map,
                        float focusX, float focusZ, float reach) {
        for (Settlement s : settlements.all()) {
            if (!dogs.containsKey(s) && s.population() >= KEEPERS) {
                Dog d = new Dog(s, (int) (s.x * 73856093f) ^ (int) (s.z * 19349663f));
                Settlement.Villager master = shepherd(s);
                if (place(d, map, master == null ? s.x : master.x, master == null ? s.z : master.z)) {
                    dogs.put(s, d);
                    all.add(d);
                }
            }
        }
        for (Iterator<Dog> i = all.iterator(); i.hasNext(); ) {
            Dog d = i.next();
            if (d.home.population() < 1 || !settlements.all().contains(d.home)) {
                d.seen -= seconds * 0.5f;
                if (d.seen <= 0f) {
                    dogs.remove(d.home);
                    i.remove();
                }
                continue;
            }
            d.seen = Math.min(1f, d.seen + seconds);
            Settlement.Villager master = shepherd(d.home);
            float ax = master == null ? d.home.x : master.x, az = master == null ? d.home.z : master.z;
            boolean far = Math.abs(d.x - focusX) + Math.abs(d.z - focusZ) > reach * 1.5f + 20f;
            if (far && Math.abs(ax - focusX) + Math.abs(az - focusZ) > reach * 1.5f + 20f) {
                // Nobody sees either of them: it is simply where its master is.
                if (Math.hypot(d.x - ax, d.z - az) > 14f) {
                    place(d, map, ax, az);
                }
                continue;
            }
            if (far && Math.hypot(d.x - ax, d.z - az) > 60f) {
                place(d, map, ax, az);
            }
            if (gameDays > 0f) {
                d.wait -= gameDays;
                d.bark -= seconds;
                think(d, master, fauna, map);
                move(d, gameDays, map, settlements.paths());
            }
        }
    }

    private static Settlement.Villager shepherd(Settlement s) {
        for (Settlement.Villager v : s.villagers) {
            if (v.alive() && v.job == Settlement.Job.SHEPHERD) {
                return v;
            }
        }
        return null;
    }

    /** Sets a dog down on dry ground near a point. */
    private boolean place(Dog d, BattleMap map, float x, float z) {
        for (int i = 0; i < 12; i++) {
            float a = rng.nextFloat() * 6.2832f, r = 1.6f + i * 0.4f;
            float px = x + (float) Math.cos(a) * r, pz = z + (float) Math.sin(a) * r;
            if (Unit.passable(map, px, pz, false)) {
                d.x = d.tx = px;
                d.z = d.tz = pz;
                d.moving = false;
                d.plan = Plan.HOME;
                d.wait = 0f;
                d.route = null;
                d.routeX = Float.NaN;
                return true;
            }
        }
        return false;
    }

    private void think(Dog d, Settlement.Villager master, Fauna fauna, BattleMap map) {
        float ax = master == null ? d.home.x : master.x, az = master == null ? d.home.z : master.z;
        Fauna.Sheep wolf = null;
        float best = WOLF_NEAR * WOLF_NEAR;
        for (Fauna.Sheep w : fauna.sheep()) {
            if (w.wolf) {
                float q = (w.x - ax) * (w.x - ax) + (w.z - az) * (w.z - az);
                if (q < best) {
                    best = q;
                    wolf = w;
                }
            }
        }
        if (wolf != null) {
            // Between the wolf and what it is there to look after, well short of the wolf.
            float far = Math.max(0.1f, (float) Math.sqrt(best)), out = Math.max(2f, Math.min(far - 7f, 14f));
            float nx = ax + (wolf.x - ax) / far * out, nz = az + (wolf.z - az) / far * out;
            if (d.plan != Plan.FACE || Math.hypot(nx - d.tx, nz - d.tz) > 4f) {
                d.tx = nx;
                d.tz = nz;
            }
            d.plan = Plan.FACE;
            d.resting = false;
            d.running = true;
            if (!d.moving) {
                d.facing = Unit.direction(wolf.x - d.x, wolf.z - d.z);
            }
            // Furious at first, then only a reminder now and then.
            if (d.bark <= 0f && ++d.warned > 5) {
                bark(d, 12f, 14f);
            } else {
                bark(d, 1.8f, 2.2f);
            }
            return;
        }
        if (d.plan == Plan.FACE) {
            d.wait = 0f;
            d.warned = 0;
        }
        if (master == null || !(master.working || master.hasWorkSite)
                && Math.hypot(master.x - d.home.x, master.z - d.home.z) < 14) {
            aboutTheHouses(d, map);
            return;
        }
        float dm = (float) Math.hypot(master.x - d.x, master.z - d.z);
        if (!master.working) {
            // At heel: a pace behind and to one side.
            d.plan = Plan.HEEL;
            d.resting = false;
            d.running = dm > 7f;
            if (dm > 2.2f) {
                double a = master.facing * Math.PI / 4.0;
                float fx = (float) (Math.cos(a) + Math.sin(a)) * 0.70710678f;
                float fz = (float) (Math.cos(a) - Math.sin(a)) * 0.70710678f;
                d.tx = master.x - fx * 1.0f - fz * 1.1f;
                d.tz = master.z - fz * 1.0f + fx * 1.1f;
            }
            return;
        }
        if (d.plan == Plan.ROUND) {
            if (arrived(d)) {
                float step = Math.signum(d.sweep) * Math.min(0.5f, Math.abs(d.sweep));
                d.angle += step;
                d.sweep -= step;
                d.tx = d.cx + (float) Math.cos(d.angle) * d.r;
                d.tz = d.cz + (float) Math.sin(d.angle) * d.r;
                if (Math.abs(d.sweep) < 0.05f || !Unit.passable(map, d.tx, d.tz, false)) {
                    d.plan = Plan.HEEL;
                    d.wait = 0f;
                }
            }
            return;
        }
        if (master.whistles != d.heard) {
            // Whistled up: off round the flock at once.
            d.heard = master.whistles;
            d.wait = 0f;
            d.plan = Plan.LIE;
        }
        if (d.plan == Plan.LIE && d.wait > 0f) {
            d.resting = arrived(d);
            return;
        }
        if (d.plan == Plan.LIE && gather(d, master, fauna)) {
            d.plan = Plan.ROUND;
            d.resting = false;
            d.running = true;
            d.tx = d.cx + (float) Math.cos(d.angle) * d.r;
            d.tz = d.cz + (float) Math.sin(d.angle) * d.r;
            if (rng.nextFloat() < 0.4f) {
                bark(d, 0f, 1f);
            }
            return;
        }
        if (dm > 26f) {
            // Left at home, or across the water: after him first.
            d.running = true;
            d.resting = false;
            d.tx = master.x;
            d.tz = master.z;
            return;
        }
        // Back to his feet, and down.
        float a = rng.nextFloat() * 6.2832f;
        d.plan = Plan.LIE;
        d.running = dm > 9f;
        d.tx = master.x + (float) Math.cos(a) * 1.7f;
        d.tz = master.z + (float) Math.sin(a) * 1.7f;
        d.wait = 1.5f + rng.nextFloat() * 2.5f;
    }

    /** Looks the flock over, and picks which way to run round it; false when there is none. */
    private boolean gather(Dog d, Settlement.Villager master, Fauna fauna) {
        float sx = 0f, sz = 0f;
        int n = 0;
        for (Fauna.Sheep s : fauna.sheep()) {
            if (!s.wolf && !s.deer && Math.hypot(s.x - master.x, s.z - master.z) < 24) {
                sx += s.x;
                sz += s.z;
                n++;
            }
        }
        if (n < 2) {
            return false;
        }
        d.cx = sx / n;
        d.cz = sz / n;
        float r = 3f;
        for (Fauna.Sheep s : fauna.sheep()) {
            if (!s.wolf && !s.deer && Math.hypot(s.x - master.x, s.z - master.z) < 24) {
                r = Math.max(r, (float) Math.hypot(s.x - d.cx, s.z - d.cz));
            }
        }
        d.r = Math.min(20f, r + 2.5f);
        d.angle = (float) Math.atan2(d.z - d.cz, d.x - d.cx);
        d.sweep = (1.4f + rng.nextFloat() * 2.4f) * (rng.nextBoolean() ? 1f : -1f);
        return true;
    }

    private void aboutTheHouses(Dog d, BattleMap map) {
        if (d.plan == Plan.HOME && d.wait > 0f) {
            if (!d.resting && !d.moving && d.bark <= -30f) {
                bark(d, 0f, 1f);
            }
            return;
        }
        d.plan = Plan.HOME;
        d.running = Math.hypot(d.home.x - d.x, d.home.z - d.z) > 16f;
        d.resting = rng.nextFloat() < 0.5f;
        d.wait = d.resting ? 2.5f + rng.nextFloat() * 4f : 0.8f + rng.nextFloat() * 1.5f;
        for (int i = 0; i < 8; i++) {
            float a = rng.nextFloat() * 6.2832f, r = 2.5f + rng.nextFloat() * 7f;
            float px = d.home.x + (float) Math.cos(a) * r, pz = d.home.z + (float) Math.sin(a) * r;
            if (Unit.passable(map, px, pz, false) && clearOfHouses(d.home, px, pz)) {
                d.tx = px;
                d.tz = pz;
                return;
            }
        }
    }

    private static boolean clearOfHouses(Settlement s, float x, float z) {
        for (Settlement.House h : s.houses) {
            if (Math.abs(h.x - x) < 2.2f && Math.abs(h.z - z) < 2.2f) {
                return false;
            }
        }
        return true;
    }

    private void bark(Dog d, float every, float more) {
        if (d.bark > 0f && every > 0f) {
            return;
        }
        d.bark = every + rng.nextFloat() * more;
        barks.add(new float[]{d.x, d.z});
    }

    private static boolean arrived(Dog d) {
        return Math.abs(d.tx - d.x) + Math.abs(d.tz - d.z) < 0.5f;
    }

    private static final float[] TURNS = {0f, 0.6f, -0.6f, 1.2f, -1.2f, 1.75f, -1.75f};

    private static void move(Dog d, float gameDays, BattleMap map, Pathfinder paths) {
        d.routeAge += gameDays;
        if (paths != null && d.routeAge > 0.25f
                && (Float.isNaN(d.routeX) || Math.abs(d.tx - d.routeX) + Math.abs(d.tz - d.routeZ) > 3f)) {
            d.routeX = d.tx;
            d.routeZ = d.tz;
            d.routeAge = 0f;
            d.routeAt = 0;
            d.route = paths.clear(d.x, d.z, d.tx, d.tz) ? null : paths.route(d.x, d.z, d.tx, d.tz);
        }
        float gx = d.tx, gz = d.tz;
        if (d.route != null) {
            while (d.routeAt < d.route.size() - 1 && Math.abs(d.route.get(d.routeAt)[0] - d.x)
                    + Math.abs(d.route.get(d.routeAt)[1] - d.z) < 1.2f) {
                d.routeAt++;
            }
            if (d.routeAt < d.route.size() - 1) {
                gx = d.route.get(d.routeAt)[0];
                gz = d.route.get(d.routeAt)[1];
            }
        }
        float dx = gx - d.x, dz = gz - d.z;
        float far = (float) Math.hypot(dx, dz);
        d.moving = false;
        if (far < 0.35f) {
            return;
        }
        float step = Math.min(far, (d.running ? RUN : TROT) * gameDays);
        float ux = dx / far, uz = dz / far;
        for (float turn : TURNS) {
            float c = (float) Math.cos(turn), s = (float) Math.sin(turn);
            float vx = ux * c - uz * s, vz = ux * s + uz * c;
            if (Unit.passable(map, d.x + vx * step, d.z + vz * step, false)) {
                d.x += vx * step;
                d.z += vz * step;
                d.facing = Unit.direction(vx, vz);
                d.walk += step;
                d.moving = true;
                return;
            }
        }
        // Water all round it: it stays, and thinks again.
        d.routeX = Float.NaN;
        d.tx = d.x;
        d.tz = d.z;
    }
}
