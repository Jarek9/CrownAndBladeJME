package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Faction;
import com.crownandblade.world.Settlement;
import com.crownandblade.world.Settlements;
import com.crownandblade.world.Tracks;
import com.crownandblade.world.Unit;
import com.crownandblade.world.Warband;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * The palisades as they stand, and what a storm does to them: ladders set up
 * where men come over, a ram rolled ahead of the lord to make him a breach,
 * the stakes it leaves broken, and the way each man is seen to climb.
 *
 * Only for show. To the world a palisade is armour for those behind it and
 * stops nobody, so nothing here holds a man up: it only bends the picture of
 * his path to the nearest ladder, and lifts him over. Broken stakes are set
 * up again when it is quiet. WorldSprites draws it.
 */
final class Walls {

    /** What is at a place in the ring. */
    static final int OPEN = 0, WHOLE = 1, BROKEN = 2;

    /** Height a man is lifted to at the top, in units. */
    private static final float TOP = 2.75f;
    /** How far out he starts up, and how far in he lands. */
    private static final float FOOT = 1.5f, LAND = 1.1f;
    /** How far off he makes for his ladder, and how long after he is back on his own line. */
    private static final float MAKES_FOR = 5.5f, BACK = 3.5f;
    private static final float APART = 2.7f;
    private static final int MOST_LADDERS = 9;
    /** Seconds of the game at its slowest before the stakes are put up again. */
    private static final float MENDED = 60f;

    /** The ram: men a band needs for one, its pace, seconds between blows, blows to a breach. */
    private static final int CREW = 6;
    private static final float RAM_PACE = 9f, SWING = 1.0f;
    private static final int BLOWS = 3;
    /** From its middle to the head of the log. */
    private static final float RAM_REACH = 3.35f;

    static final class Ladder {
        /** Its foot, and the way up it. */
        float x, z;
        int dir;
        /** 0..1. */
        float seen;
        double angle;
        boolean outside;
    }

    static final class Ram {
        float x, z, rolled, swing, seen, heard;
        int dir;
        boolean striking;
        Faction owner;
        private int section, blows;
    }

    static final class Ring {
        final Settlement home;
        float r;
        int[] state = {};
        final List<Ladder> ladders = new ArrayList<>();
        Ram ram;
        /** The storm is on. */
        boolean stormed;
        private int total;
        /** Seconds since the last storm; those who came over in it go on over for a while. */
        private float over = 99f;
        private float built = -1f, look, quiet;
        /** How far the gate is shut, 0..1; below 0 before it is first seen. */
        float closed = -1f;

        /** Where the ring begins, and its gate is. */
        private final double base;

        private Ring(Settlement home, BattleMap map) {
            this.home = home;
            base = way(home, map);
        }

        /** Where the gate goes: on the road that comes in, if there is one, and with no house before it. */
        private static double way(Settlement s, BattleMap map) {
            double best = s.id * 2.3;
            float most = -1f, r = s.radius + 3.5f;
            for (int k = 0; k < 48; k++) {
                double a = s.id * 2.3 + k * Math.PI / 24;
                float ca = (float) Math.cos(a), sa = (float) Math.sin(a), x = s.x + ca * r, z = s.z + sa * r, clear = 4f;
                if (map.isWater(Math.round(x), Math.round(z)) || !Unit.passable(map, x + ca * 2f, z + sa * 2f, false)) {
                    continue;
                }
                for (Settlement.House h : s.houses) {
                    clear = Math.min(clear, (float) Math.hypot(h.x - x + ca * 1.6f, h.z - z + sa * 1.6f) - 2.2f);
                }
                float score = clear + 3f * Math.min(1f, map.tracks().roadAt(x, z)) + 3f;
                if (score > most) {
                    most = score;
                    best = a;
                }
            }
            return best;
        }

        /** The angle of a place in the ring; there are {@link #state}.length of them. */
        double angle(int i) {
            return base + Math.PI * 2 * i / total;
        }

        private int at(double angle) {
            return Math.floorMod((int) Math.round((angle - base) / (Math.PI * 2) * total), total);
        }

        /** The middle of the gate, which is where the ring begins. */
        double gate() {
            return base;
        }

        /** Whether the leaves of the gate are shut. */
        boolean shut() {
            return home.alarm > 0f || home.warning > 0f;
        }
    }

    /** How one man is seen: aside of where he is, how high, and how far over he has got; below 0 on the ground. */
    static final class Over {
        float dx, dz, up, over;
        private float last = Float.NaN, going;
        private boolean out;
        private Ladder by;
        private boolean kept;
    }

    private final Map<Settlement, Ring> rings = new IdentityHashMap<>();
    private final Map<Unit, Over> climbing = new IdentityHashMap<>();
    /** Seconds for the leaves of a gate to swing to. */
    private static final float SWINGS = 1.3f;
    /** {x, z, kind}: 0 a blow of the ram, 1 stakes giving way, 2 a ladder set against them, 3 a gate on its hinges. */
    private final List<float[]> noises = new ArrayList<>();

    List<float[]> drain() {
        if (noises.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<float[]> out = new ArrayList<>(noises);
        noises.clear();
        return out;
    }

    Ring of(Settlement s) {
        return rings.get(s);
    }

    /** How he is seen just now, or null for as he is. */
    Over of(Unit u) {
        return climbing.isEmpty() ? null : climbing.get(u);
    }

    /** @param seconds the game's own, as many as pass at its slowest pace */
    void update(Settlements settlements, List<Warband> bands, BattleMap map, float seconds) {
        for (Over o : climbing.values()) {
            o.kept = false;
        }
        for (Settlement s : settlements.all()) {
            if (s.palisade <= 0f) {
                rings.remove(s);
                continue;
            }
            Ring w = rings.computeIfAbsent(s, k -> new Ring(k, map));
            w.look -= seconds;
            // Feet wear a way through in time, but not in the middle of a storm.
            if (w.built != s.palisade || w.look <= 0f && s.alarm <= 0f) {
                lay(w, map);
            }
            Warband foe = s.attacker;
            w.stormed = foe != null && foe.alive() && s.alarm > 0f && foe.posture != Warband.Posture.PASSIVE
                    && s.population() > 0;
            w.quiet = s.alarm > 0f ? 0f : w.quiet + seconds;
            if (w.quiet > MENDED) {
                for (int i = 0; i < w.state.length; i++) {
                    w.state[i] = w.state[i] == BROKEN ? WHOLE : w.state[i];
                }
            }
            ram(w, foe, map, seconds);
            float to = w.shut() ? 1f : 0f, was = w.closed;
            w.closed = was < 0f ? to : was < to ? Math.min(to, was + seconds / SWINGS) : Math.max(to, was - seconds / SWINGS);
            if (was >= 0f && (was == 0f && w.closed > 0f || was == 1f && w.closed < 1f)) {
                double a = w.gate();
                noises.add(new float[]{s.x + (float) Math.cos(a) * w.r, s.z + (float) Math.sin(a) * w.r, 3f});
            }
            for (Iterator<Ladder> i = w.ladders.iterator(); i.hasNext(); ) {
                Ladder l = i.next();
                boolean leans = w.state[w.at(l.angle)] == WHOLE;
                // With nothing left to lean on it goes down.
                l.seen = !leans ? l.seen - seconds * 1.5f : w.quiet < 6f ? Math.min(1f, l.seen + seconds * 4f) : l.seen - seconds * 0.5f;
                if (l.seen <= 0f) {
                    i.remove();
                }
            }
            w.over = w.stormed ? 0f : w.over + seconds;
            if (w.over > 10f) {
                continue;
            }
            for (Warband b : bands) {
                if (!b.alive() || Math.abs(b.captain.x - s.x) + Math.abs(b.captain.z - s.z) > 160f) {
                    continue;
                }
                for (Warband.Soldier u : b.soldiers()) {
                    if (u.alive()) {
                        man(w, u, b != foe, map, seconds);
                    }
                }
                lord(w, b.captain);
            }
            for (Settlement.Villager v : s.villagers) {
                if (v.alive() && v.militia) {
                    man(w, v, true, map, seconds);
                }
            }
        }
        climbing.values().removeIf(o -> !o.kept);
    }

    /** Which stakes stand: as many as are built, none in water, and none across a way people use. */
    private static void lay(Ring w, BattleMap map) {
        Settlement s = w.home;
        w.look = 4f;
        w.r = s.radius + 3.5f;
        int total = Math.max(14, (int) Math.round(Math.PI * 2 * w.r / 1.25) + 2);
        int[] state = new int[total];
        w.total = total;
        w.built = s.palisade;
        int built = Math.round((total - 3) * s.palisade);
        Tracks tracks = map.tracks();
        for (int i = 2; i < 2 + built && i < total - 1; i++) {
            double a = w.angle(i);
            float x = s.x + (float) Math.cos(a) * w.r, z = s.z + (float) Math.sin(a) * w.r;
            boolean way = tracks.roadAt(x, z) > 0.30f
                    || tracks.wearAt((int) (x / Tracks.CELL), (int) (z / Tracks.CELL)) > WORN;
            boolean was = w.state.length == total && w.state[i] == BROKEN;
            state[i] = map.isWater(Math.round(x), Math.round(z)) || way ? OPEN : was ? BROKEN : WHOLE;
        }
        w.state = state;
    }

    /** Wear at which a path goes through a gap of its own. */
    private static final float WORN = 0.45f;

    private void breach(Ring w, int i) {
        boolean fell = false;
        for (int k = -1; k <= 1; k++) {
            int j = Math.floorMod(i + k, w.total);
            if (w.state[j] == WHOLE) {
                w.state[j] = BROKEN;
                fell = true;
            }
        }
        if (fell) {
            double a = w.angle(i);
            noises.add(new float[]{w.home.x + (float) Math.cos(a) * w.r, w.home.z + (float) Math.sin(a) * w.r, 1f});
        }
    }

    /** A lord does not climb: where he comes through, it is because the stakes are down. */
    private void lord(Ring w, Warband.Captain c) {
        if (!c.alive()) {
            return;
        }
        float dx = c.x - w.home.x, dz = c.z - w.home.z;
        if (Math.abs(Math.hypot(dx, dz) - w.r) < 1.6) {
            int i = w.at(Math.atan2(dz, dx));
            if (w.state[i] == WHOLE) {
                breach(w, i);
            }
        }
    }

    private void ram(Ring w, Warband foe, BattleMap map, float seconds) {
        Settlement s = w.home;
        Ram m = w.ram;
        if (m == null) {
            if (!w.stormed || seconds <= 0f || s.palisade < 0.6f || !foe.faction.isLord() || foe.strength() < CREW
                    || foe.captain.distanceTo(s.x, s.z) < w.r + 14f) {
                return;
            }
            int i = w.at(Math.atan2(foe.captain.z - s.z, foe.captain.x - s.x));
            if (w.state[i] != WHOLE) {
                // The way is open already.
                return;
            }
            m = new Ram();
            m.section = i;
            m.owner = foe.faction;
            double a = w.angle(i);
            float far = Math.max(w.r + 12f, foe.captain.distanceTo(s.x, s.z) - 3f);
            m.x = s.x + (float) Math.cos(a) * far;
            m.z = s.z + (float) Math.sin(a) * far;
            m.dir = Unit.direction(-(float) Math.cos(a), -(float) Math.sin(a));
            w.ram = m;
        }
        boolean over = !w.stormed && w.quiet > 4f || foe == null && w.quiet > 0f;
        m.seen = over ? m.seen - seconds * 0.4f : Math.min(1f, m.seen + seconds * 1.5f);
        if (m.seen <= 0f) {
            w.ram = null;
            return;
        }
        double a = w.angle(m.section);
        float dx = s.x + (float) Math.cos(a) * (w.r + RAM_REACH) - m.x, dz = s.z + (float) Math.sin(a) * (w.r + RAM_REACH) - m.z;
        float far = (float) Math.hypot(dx, dz);
        if (far > 0.05f) {
            float step = Math.min(far, RAM_PACE * seconds);
            float nx = m.x + dx / far * step, nz = m.z + dz / far * step;
            if (map.isWater(Math.round(nx), Math.round(nz))) {
                m.seen = Math.min(m.seen, 0f);
                return;
            }
            m.x = nx;
            m.z = nz;
            m.rolled += step;
            return;
        }
        m.striking = m.blows < BLOWS && w.stormed;
        if (!m.striking) {
            m.swing = 0f;
            return;
        }
        float before = m.swing;
        m.swing += seconds / SWING;
        // The log goes home two thirds of the way through each swing.
        if (Math.floor(before - 0.66f) != Math.floor(m.swing - 0.66f)) {
            m.blows++;
            noises.add(new float[]{s.x + (float) Math.cos(a) * w.r, s.z + (float) Math.sin(a) * w.r, 0f});
            if (m.blows >= BLOWS) {
                breach(w, m.section);
            }
        }
    }

    private void man(Ring w, Unit u, boolean defends, BattleMap map, float seconds) {
        float rx = u.x - w.home.x, rz = u.z - w.home.z;
        float d = (float) Math.hypot(rx, rz), past = d - w.r;
        Over o = climbing.get(u);
        if (Math.abs(past) > MAKES_FOR + 1f || d < 1f) {
            if (o != null && Math.abs(o.dx) + Math.abs(o.dz) > 0.05f) {
                // Out of reach of it, but not yet back on his own line.
                o.kept = true;
                o.over = -1f;
                o.up = 0f;
                o.by = null;
                o.last = Float.NaN;
                aside(o, 0f, 0f, seconds);
            }
            return;
        }
        if (o == null) {
            o = new Over();
            o.out = past < 0f;
            climbing.put(u, o);
        }
        o.kept = true;
        float moved = Float.isNaN(o.last) ? 0f : past - o.last;
        o.last = past;
        // Which way he is going over; he does not turn round for one step aside.
        o.going = Math.max(-0.6f, Math.min(0.6f, o.going + moved));
        boolean out = o.going > 0.25f || o.going >= -0.25f && o.out;
        if (out != o.out) {
            o.out = out;
            o.by = null;
        }
        // From here on: how far along he is, 0 at the stakes, below it still before them.
        float along = out ? past : -past;
        double a = Math.atan2(rz, rx);
        if (o.by == null && along < 0f && along > -MAKES_FOR && Math.abs(o.going) > 0.2f && w.state[w.at(a)] == WHOLE) {
            o.by = ladder(w, a, !out, map);
        }
        float aside = 0f, up = 0f;
        o.over = -1f;
        if (o.by != null) {
            double turn = o.by.angle - a;
            turn -= Math.PI * 2 * Math.rint(turn / (Math.PI * 2));
            float toward = along < 0f ? smooth((along + MAKES_FOR) / (MAKES_FOR - FOOT - 0.4f)) : 1f - smooth((along - LAND) / BACK);
            aside = (float) turn * d * toward;
            boolean moving = u.act == Unit.Act.WALK;
            if (along > -FOOT && along < LAND && moving) {
                up = along < 0f ? TOP * smooth((along + FOOT) / FOOT) : TOP * (1f - (along / LAND) * (along / LAND));
                o.over = along < 0f ? 0.7f * (along + FOOT) / FOOT : 0.7f + 0.299f * along / LAND;
            }
            if (along > LAND + BACK) {
                o.by = null;
            }
        }
        float tx = (float) -Math.sin(a) * aside, tz = (float) Math.cos(a) * aside;
        aside(o, tx, tz, seconds);
        // Eased, so that a man who stops half way comes down rather than drops.
        o.up += (up - o.up) * Math.min(1f, seconds * 22f);
    }

    /** Shifts him toward an offset no faster than he could step there. */
    private static void aside(Over o, float tx, float tz, float seconds) {
        float dx = tx - o.dx, dz = tz - o.dz, far = (float) Math.hypot(dx, dz);
        float k = far < 1e-4f ? 0f : Math.min(1f, SIDESTEP * seconds / far);
        o.dx += dx * k;
        o.dz += dz * k;
    }

    private static final float SIDESTEP = 5f;

    /** The ladder nearest a place, or a new one set up there. */
    private Ladder ladder(Ring w, double a, boolean outside, BattleMap map) {
        Ladder best = null;
        double bestOff = Double.MAX_VALUE;
        for (Ladder l : w.ladders) {
            double off = Math.abs(Math.IEEEremainder(l.angle - a, Math.PI * 2)) * w.r;
            if (l.outside == outside && off < bestOff && w.state[w.at(l.angle)] == WHOLE) {
                bestOff = off;
                best = l;
            }
        }
        if (bestOff < APART || w.ladders.size() >= MOST_LADDERS) {
            return bestOff < APART * 1.3 ? best : hop(a, outside);
        }
        Ladder l = new Ladder();
        l.angle = w.angle(w.at(a));
        l.outside = outside;
        float r = w.r + (outside ? FOOT : -FOOT);
        l.x = w.home.x + (float) Math.cos(l.angle) * r;
        l.z = w.home.z + (float) Math.sin(l.angle) * r;
        if (map.isWater(Math.round(l.x), Math.round(l.z))) {
            return hop(a, outside);
        }
        float in = outside ? -1f : 1f;
        l.dir = Unit.direction((float) Math.cos(l.angle) * in, (float) Math.sin(l.angle) * in);
        w.ladders.add(l);
        noises.add(new float[]{l.x, l.z, 2f});
        return l;
    }

    /** Over without a ladder, on a comrade's hands, just where he is. */
    private static Ladder hop(double a, boolean outside) {
        Ladder l = new Ladder();
        l.angle = a;
        l.outside = outside;
        return l;
    }

    private static float smooth(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return t * t * (3f - 2f * t);
    }
}
