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
 * by and comes when he gets up. His lieutenants and the bandits go on foot,
 * so that a lord is known from afar. When he falls the horse bolts.
 *
 * Only for show. A lord on his horse moves, strikes and is struck exactly as
 * he did on foot, so nothing here is saved.
 */
public final class Mounts {

    /** Units a game day at a trot, and running loose. */
    private static final float TROT = 24f, BOLT = 52f;
    /** Seconds he waits for his horse before he is up on it wherever it is. */
    private static final float PATIENCE = 1.6f;
    /** Ticks of the leg cycle to a unit of ground at either pace. */
    private final float trotTicks, canterTicks;

    /** The two as the horse is drawn: Animals.ticks. */
    public Mounts(float trotTicks, float canterTicks) {
        this.trotTicks = trotTicks;
        this.canterTicks = canterTicks;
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
        /** With its master in the saddle; and out of the world, at sea or in hiding. */
        public boolean ridden, gone;
        /** Fades out once it has run far enough. */
        public float fade = 1f;

        private boolean loose, moving;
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
                if (gameDays > 0f && !run(m, BOLT * gameDays, map)) {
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
            m.ridden = false;
            m.x = c.x;
            m.z = c.z;
            return;
        }
        if (m.gone) {
            m.gone = false;
            m.ridden = !afoot(c);
            m.moving = false;
        }
        if (m.ridden) {
            if (afoot(c)) {
                m.ridden = false;
                m.facing = c.facing;
                m.turned = c.turned;
                turnOut(m, map);
            } else {
                float step = (float) Math.hypot(c.x - m.x, c.z - m.z);
                m.x = c.x;
                m.z = c.z;
                m.facing = c.facing;
                if (gameDays > 0f) {
                    m.moving = c.act == Unit.Act.WALK && step > 1e-4f;
                }
                boolean fast = m.moving && c.band.spurred();
                pace(m, seconds, fast, step > 8f ? 0f : step);
                return;
            }
        }
        if (!afoot(c)) {
            // He is up and wants his horse.
            m.waited += seconds;
            m.tx = c.x;
            m.tz = c.z;
            boolean there = Math.hypot(m.tx - m.x, m.tz - m.z) < 0.9;
            if (there || m.waited > PATIENCE || c.act == Unit.Act.ATTACK) {
                m.ridden = true;
                m.waited = 0f;
                m.x = c.x;
                m.z = c.z;
                return;
            }
        } else {
            m.waited = 0f;
            if (Math.hypot(c.x - m.x, c.z - m.z) > 9) {
                turnOut(m, map);
            }
        }
        if (gameDays > 0f) {
            // In real time when called, or he would be off without it.
            run(m, afoot(c) ? TROT * gameDays : Math.max(TROT * gameDays, 6f * seconds), map);
        }
        show(m, seconds, false);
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
    private boolean run(Mount m, float step, BattleMap map) {
        float dx = m.tx - m.x, dz = m.tz - m.z;
        float far = (float) Math.hypot(dx, dz);
        m.moving = false;
        covered = 0f;
        if (far < 0.3f) {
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
            float a = rng.nextFloat() * 6.2832f, r = 3.2f + rng.nextFloat() * 2f;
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
