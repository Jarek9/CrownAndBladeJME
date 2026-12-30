package com.crownandblade.world;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * The lords' horses.
 *
 * Every lord rides: he marches, fights and waits in the saddle, and gets
 * down only to sit by his fire, when the horse is turned out to graze close
 * by and comes when he gets up. It comes alongside, he mounts, and if his men
 * have set out meanwhile he rides after them; at a crossing it stands in the
 * boat with him. His lieutenants and the bandits go on foot,
 * so that a lord is known from afar. When he falls the horse bolts.
 *
 * Only for show. A lord on his horse moves, strikes and is struck exactly as
 * he did on foot, so nothing here is saved.
 */
public final class Mounts {

    /** Units a game day at a trot, and running loose. */
    private static final float TROT = 24f, BOLT = 52f;
    /** Units a second it comes at when called, faster than he can walk off. */
    private static final float CALLED = 13f;
    /** Seconds he waits for his horse before he is up on it wherever it is. */
    private static final float PATIENCE = 2.4f;
    /** Seconds it takes to get up or down, and how much faster when the game runs fast. */
    private static final float CLIMB = 0.85f, CLIMBS_A_DAY = 8f;
    /** Seconds a horse is up on its hind legs. */
    private static final float REARS = 1.7f;
    /** Seconds of his time to a game day, where the game runs faster than that. */
    private static final float DAY = 7f;
    /** Units a second he walks from where he got down to his place. */
    private static final float STEP = 1.5f;
    /** Ticks of the leg cycle to a unit of ground at either pace. */
    private final float trotTicks, canterTicks;
    /** How far to the left of the horse a man stands before he mounts. */
    private final float side;

    /** All as the horse is drawn: Animals.ticks, and Animals.Ride.SIDE. */
    public Mounts(float trotTicks, float canterTicks, float side) {
        this.trotTicks = trotTicks;
        this.canterTicks = canterTicks;
        this.side = side;
    }

    public static final class Mount {
        public final Warband.Captain master;
        public final Faction faction;
        /** 0 bay, 1 grey: the player's is the grey one. */
        public final int coat;
        public final Posture posture;
        public float x, z;
        public int facing;
        public float turned = -1f;
        public final Course course = new Course();
        /** With its master in the saddle; and out of the world, at sea or in hiding. */
        public boolean ridden, gone;
        /** Out of the world, but in the boat with him. */
        public boolean aboard;
        /** With {@link #ridden}: 0 he stands beside it, 1 he is in the saddle. */
        public float climb = 1f;
        /** Just down, how far he still is from his place, and his steps toward it. */
        public float footX, footZ, steps;
        private boolean down;
        /** How far behind his place he rides, not yet made up. */
        private float behind;
        /** Up on its hind legs, 1 just begun .. 0 over; for a victory. */
        public float rearing;
        /** Fades out once it has run far enough. */
        public float fade = 1f;

        private boolean loose;
        /** Covering ground just now. */
        public boolean moving;
        /** His health when last looked at, and seconds until the horse may cry out again. */
        private int hurt;
        private float hush;
        private float tx, tz, waited;
        /** Seconds it goes on at a canter after the last fast step. */
        private float runs;

        Mount(Warband.Captain master, int seed) {
            this.master = master;
            this.faction = master.faction();
            this.coat = faction == Faction.PLAYER ? 1 : 0;
            this.posture = new Posture(seed);
        }
    }

    private final Map<Warband.Captain, Mount> mounts = new IdentityHashMap<>();
    private final List<Mount> all = new ArrayList<>();
    private final List<float[]> cries = new ArrayList<>();
    private final Random rng = new Random();

    public List<Mount> all() {
        return all;
    }

    /** A lord's horse rears under him, if he sits it and is not about to fight. */
    public void salute(Warband.Captain c) {
        Mount m = mounts.get(c);
        if (m != null && m.ridden && m.climb >= 1f && c.act != Unit.Act.ATTACK) {
            m.rearing = 1f;
            cries.add(new float[]{m.x, m.z});
        }
    }

    private final List<float[]> saddles = new ArrayList<>();

    /** Where someone got up or down since the last call: {x, z}. */
    public List<float[]> drainSaddles() {
        if (saddles.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<float[]> out = new ArrayList<>(saddles);
        saddles.clear();
        return out;
    }

    /** Where a horse whinnied since the last call: {x, z}. */
    public List<float[]> drainCries() {
        if (cries.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<float[]> out = new ArrayList<>(cries);
        cries.clear();
        return out;
    }

    public void advance(float gameDays, float seconds, List<Warband> bands, BattleMap map) {
        for (Warband b : bands) {
            Warband.Captain c = b.captain;
            if (c.alive() && !b.lieutenant && b.faction != Faction.BANDIT && !mounts.containsKey(c)) {
                Mount m = new Mount(c, (int) (c.x * 7351f) ^ (int) (c.z * 5119f));
                m.x = c.x;
                m.z = c.z;
                m.ridden = !afoot(c);
                if (!m.ridden) {
                    turnOut(m, map);
                    m.x = m.tx;
                    m.z = m.tz;
                }
                mounts.put(c, m);
                all.add(m);
                c.mount = m;
            }
        }
        for (Iterator<Mount> i = all.iterator(); i.hasNext(); ) {
            Mount m = i.next();
            if (!m.loose && (!m.master.alive() || !holds(bands, m.master))) {
                bolt(m, map);
            }
            if (m.loose) {
                if (gameDays > 0f && !run(m, BOLT * gameDays, 0.3f, map)) {
                    m.fade -= seconds * 0.6f;
                }
                show(m, seconds, true);
                if (m.fade <= 0f || m.gone) {
                    i.remove();
                }
                continue;
            }
            tend(m, gameDays, seconds, map);
        }
    }

    private static boolean holds(List<Warband> bands, Warband.Captain c) {
        for (Warband b : bands) {
            if (b.captain == c) {
                return true;
            }
        }
        return false;
    }

    /** Whether he is about something that is done on foot. */
    private static boolean afoot(Warband.Captain c) {
        return c.act == Unit.Act.SIT || c.act == Unit.Act.WORK || c.act == Unit.Act.CARRY;
    }

    private void tend(Mount m, float gameDays, float seconds, BattleMap map) {
        Warband.Captain c = m.master;
        boolean afloat = map.isWater(Math.round(c.x), Math.round(c.z)) && !map.onBridge(c.x, c.z)
                && !map.isCrossing(c.x, c.z);
        if (c.hidden || afloat) {
            // Aboard, or in cover with him. Ashore he rides off the boat.
            m.gone = true;
            m.aboard = afloat && !c.hidden;
            m.ridden = false;
            m.down = false;
            m.moving = false;
            m.footX = m.footZ = 0f;
            m.x = c.x;
            m.z = c.z;
            m.facing = c.facing;
            m.posture.update(seconds, false, false, 0f, false, 0f);
            return;
        }
        if (m.gone) {
            m.gone = m.aboard = false;
            m.ridden = !afoot(c);
            m.climb = 1f;
            m.behind = 0f;
            if (!m.ridden) {
                turnOut(m, map);
            }
        }
        boolean plays = gameDays > 0f;
        m.hush -= seconds;
        if (m.ridden && c.health < m.hurt && m.hush <= 0f && plays) {
            // Not at every blow, and never twice running.
            m.hush = 3f + 5f * rng.nextFloat();
            if (rng.nextInt(3) == 0) {
                cries.add(new float[]{m.x, m.z});
            }
        }
        m.hurt = c.health;
        if (m.rearing > 0f) {
            // Called away, it comes down at once.
            m.rearing = !m.ridden || m.moving || c.act == Unit.Act.ATTACK ? 0f : Math.max(0f, m.rearing - (plays ? seconds / REARS : 0f));
        }
        // Getting up and down goes by the clock on the wall, or by the game's
        // when that is faster; and not at all while it is stopped.
        float climbs = plays ? Math.max(seconds / CLIMB, gameDays * CLIMBS_A_DAY) : 0f;
        if (m.ridden && m.climb < 1f) {
            if (c.act == Unit.Act.ATTACK || c.showsReaction()) {
                m.climb = 1f;
                m.down = false;
            } else {
                m.down = afoot(c);
                m.climb = Math.max(0f, Math.min(1f, m.climb + (m.down ? -climbs : climbs)));
            }
            m.moving = false;
            show(m, seconds, false);
            if (m.climb >= 1f) {
                c.turned = m.turned;
                m.behind = (float) Math.hypot(m.x - c.x, m.z - c.z);
            } else if (m.climb <= 0f && m.down) {
                m.ridden = false;
                m.down = false;
                m.footX = m.x + leftX(m.facing) * side - c.x;
                m.footZ = m.z + leftZ(m.facing) * side - c.z;
                turnOut(m, map);
            }
            return;
        }
        if (m.ridden) {
            if (afoot(c)) {
                m.facing = c.facing;
                m.turned = c.turned;
                if (plays) {
                    m.climb = 0.999f;
                    saddles.add(new float[]{m.x, m.z});
                }
                return;
            }
            follow(m, c, Math.max(seconds, DAY * gameDays), seconds, plays);
            return;
        }
        stepIn(m, plays ? Math.max(seconds, gameDays * 8f) * STEP : 0f);
        if (!afoot(c)) {
            // He is up and wants his horse: it comes to stand at his right.
            m.waited += plays ? seconds : 0f;
            m.tx = c.x - leftX(c.facing) * side;
            m.tz = c.z - leftZ(c.facing) * side;
            if (c.act == Unit.Act.ATTACK) {
                m.ridden = true;
                m.climb = 1f;
                m.behind = 0f;
                m.x = c.x;
                m.z = c.z;
            } else if (plays && (Math.hypot(m.tx - m.x, m.tz - m.z) < 0.2 || m.waited > PATIENCE)) {
                m.ridden = true;
                m.climb = 0f;
                m.x = m.tx;
                m.z = m.tz;
                m.facing = c.facing;
                m.moving = false;
                saddles.add(new float[]{m.x, m.z});
            }
            if (m.ridden) {
                m.waited = 0f;
                m.footX = m.footZ = 0f;
                return;
            }
        } else {
            m.waited = 0f;
            if (Math.hypot(c.x - m.x, c.z - m.z) > 9) {
                turnOut(m, map);
            }
        }
        if (plays) {
            // In real time when called, or he would be off without it.
            boolean called = !afoot(c);
            run(m, called ? CALLED * Math.max(seconds, DAY * gameDays) : TROT * gameDays, called ? 0.05f : 0.3f, map);
            show(m, seconds, called && covered > 0f);
        } else {
            show(m, seconds, false);
        }
    }

    /** In the saddle: with his men, or catching them up if they set out before he was. */
    private void follow(Mount m, Warband.Captain c, float time, float seconds, boolean plays) {
        float ox = m.x, oz = m.z;
        // How far his place has moved since; what he is short of it by is kept,
        // and made up as he goes, so the horse never slides where it stands.
        float own = plays && c.act == Unit.Act.WALK ? 2f * time : 0f;
        float dx = m.x - c.x, dz = m.z - c.z, far = (float) Math.hypot(dx, dz);
        float keep = 0f;
        if (far > 0f && far < 12f) {
            float most = side * 1.05f;
            float gains = own + (far > most ? Math.min(far - most, time * (3f + 0.7f * far)) : 0f);
            keep = plays ? Math.max(0f, Math.min(far, m.behind) - gains) / far : 1f;
        }
        m.x = c.x + dx * keep;
        m.z = c.z + dz * keep;
        m.behind = far * keep;
        float step = (float) Math.hypot(m.x - ox, m.z - oz);
        m.facing = c.facing;
        if (plays) {
            m.moving = step > 1e-4f;
        }
        pace(m, seconds, m.moving && (c.band.spurred() || m.behind > 1.5f), step > 8f ? 0f : step);
    }

    /** From beside the horse to his own place, on foot. */
    private static void stepIn(Mount m, float by) {
        float far = (float) Math.hypot(m.footX, m.footZ);
        if (far <= 0f || by <= 0f) {
            return;
        }
        by = Math.min(by, far);
        float k = 1f - by / far;
        m.footX *= k;
        m.footZ *= k;
        m.steps += by;
        if (far - by < 0.03f) {
            m.footX = m.footZ = 0f;
        }
    }

    /** The way to the left of a facing, as Unit.direction counts them. */
    private static float leftX(int facing) {
        double a = facing * Math.PI / 4;
        return (float) ((Math.cos(a) - Math.sin(a)) * 0.70710678);
    }

    private static float leftZ(int facing) {
        double a = facing * Math.PI / 4;
        return (float) (-(Math.cos(a) + Math.sin(a)) * 0.70710678);
    }

    private void pace(Mount m, float seconds, boolean fast, float step) {
        // At the edge between two paces it keeps the one it is in.
        boolean run = fast || m.posture.show == Posture.Show.RUN && m.moving && step > 0f && m.runs > 0f;
        m.runs = fast ? 0.4f : m.runs - seconds;
        m.posture.update(seconds, m.moving, run, step * ticks(run), false, 0f);
    }

    private float covered;

    private void show(Mount m, float seconds, boolean running) {
        m.posture.update(seconds, m.moving, running, covered * ticks(running), false, 0.8f);
        covered = 0f;
    }

    private float ticks(boolean running) {
        return running ? canterTicks : trotTicks;
    }

    /** A step toward where it is going; false once there, or stopped by water. */
    private boolean run(Mount m, float step, float near, BattleMap map) {
        float dx = m.tx - m.x, dz = m.tz - m.z;
        float far = (float) Math.hypot(dx, dz);
        m.moving = false;
        covered = 0f;
        if (far < near) {
            return false;
        }
        step = Math.min(step, far);
        float nx = m.x + dx / far * step, nz = m.z + dz / far * step;
        if (!Unit.passable(map, nx, nz, false)) {
            return false;
        }
        m.x = nx;
        m.z = nz;
        m.facing = Unit.direction(dx, dz);
        m.moving = true;
        covered = step;
        return true;
    }

    /** Picks a spot to graze, a few paces from the fire. */
    private void turnOut(Mount m, BattleMap map) {
        for (int i = 0; i < 12; i++) {
            float a = rng.nextFloat() * 6.2832f, r = 2.6f + rng.nextFloat() * 1.6f;
            float px = m.master.x + (float) Math.cos(a) * r, pz = m.master.z + (float) Math.sin(a) * r;
            if (Unit.passable(map, px, pz, false)) {
                m.tx = px;
                m.tz = pz;
                return;
            }
        }
        m.tx = m.x;
        m.tz = m.z;
    }

    private void bolt(Mount m, BattleMap map) {
        m.loose = true;
        m.ridden = false;
        mounts.remove(m.master);
        m.master.mount = null;
        if (m.gone) {
            return;
        }
        cries.add(new float[]{m.x, m.z});
        float best = -1f;
        for (int i = 0; i < 10; i++) {
            float a = rng.nextFloat() * 6.2832f, r = 0f;
            while (r < 48f && Unit.passable(map, m.x + (float) Math.cos(a) * (r + 1f),
                    m.z + (float) Math.sin(a) * (r + 1f), false)) {
                r += 1f;
            }
            if (r > best) {
                best = r;
                m.tx = m.x + (float) Math.cos(a) * r;
                m.tz = m.z + (float) Math.sin(a) * r;
            }
        }
    }
}
