package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Course;
import com.crownandblade.world.Settlement;
import com.crownandblade.world.Unit;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Funerals, and those who come to the graves of an evening.
 *
 * When a village has lost somebody he is carried out to the churchyard, one
 * bearer before and one behind, his people after them; they stand about the
 * grave while the bell tolls, and go home. When several have died there is
 * one funeral for all. For show, like the harvest home: nobody the village
 * counts has a hand in it, and what is dead is dead whether it is seen or
 * not.
 */
final class Mourners {

    static final class Person {
        final int look;
        float x, z, seen, walked, turned = -1f;
        int facing;
        boolean walking;
        final Course course = new Course();
        /** How far he is behind the head of the procession; and his place at the grave, and where he looks from it. */
        float behind, px, pz, lx, lz;
        /** For one who comes alone: seconds he has been there, and his way. */
        float at, stays;
        final List<float[]> way = new ArrayList<>();
        int next;
        boolean kneels, back;

        Person(int look) {
            this.look = look;
        }
    }

    static final class Funeral {
        /** Of the procession: along what, and how far its head has got. */
        final List<float[]> way = new ArrayList<>();
        float far, all, time;
        /** 0 on the way out, 1 at the grave, 2 going home. */
        int part;
        final List<Person> people = new ArrayList<>();
        /** Where the bier is, and the way it goes; how high it is held. */
        float bx, bz, dx = 1f, dz, up = HELD;
        boolean carried = true;
        int tolled;
    }

    static final class Grief {
        final Churchyards.Yard yard;
        Funeral funeral;
        final List<Person> visitors = new ArrayList<>();
        /** Burials that have been seen to. */
        int seen;
        float wait = 4f, delay;
        final Random rng;

        Grief(Churchyards.Yard yard) {
            this.yard = yard;
            seen = yard.village.burials == null ? 0 : yard.village.burials.size();
            rng = new Random((long) (yard.x * 6151) * 31 + (long) (yard.z * 7919));
        }
    }

    private static final float PACE = 0.95f, HELD = 1.05f, STANDS = 15f, WALK = 1.3f;
    private final Map<Settlement, Grief> all = new IdentityHashMap<>();
    /** The bell since the last call: {x, z}. */
    private final List<float[]> tolls = new ArrayList<>();

    List<float[]> drainTolls() {
        if (tolls.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<float[]> out = new ArrayList<>(tolls);
        tolls.clear();
        return out;
    }

    /**
     * @param watched whether the village is anywhere in view: elsewhere the dead are buried unseen
     * @param foul    rain or snow coming down, 0..1
     * @param pious   how many come to the graves: more in autumn
     */
    Grief update(Churchyards.Yard y, BattleMap map, float seconds, boolean watched, float night, float foul, float pious) {
        Settlement s = y.village;
        Grief g = all.computeIfAbsent(s, k -> new Grief(y));
        int now = s.burials == null ? 0 : s.burials.size();
        if (now < g.seen) {
            // The count was cut down by a round of plots.
            g.seen = Math.max(0, g.seen - Settlement.PLOTS);
        }
        boolean trouble = s.alarm > 0f || s.population() < 2;
        if (now > g.seen && g.funeral == null) {
            g.delay += seconds;
            if (!watched || s.population() < 2 || g.delay > 90f) {
                g.seen = now;
                g.delay = 0f;
            } else if (!trouble && g.delay > 2.5f) {
                g.funeral = begin(g, map);
                g.delay = 0f;
                if (g.funeral == null) {
                    g.seen = now;
                }
            }
        }
        y.waiting = now - g.seen;
        if (g.funeral != null) {
            y.dug = 1f;
            if (hold(g, g.funeral, seconds, trouble || !watched)) {
                g.funeral = null;
                y.dug = 0f;
            }
            if (g.funeral == null || g.funeral.part == 2) {
                g.seen = Math.max(g.seen, now);
                y.waiting = 0;
            }
        } else {
            y.dug = 0f;
        }
        visits(g, map, seconds, trouble || foul > 0.5f || g.funeral != null, night, pious, watched);
        return g;
    }

    // ------------------------------------------------------------ the funeral

    private static Funeral begin(Grief g, BattleMap map) {
        Churchyards.Yard y = g.yard;
        Settlement s = y.village;
        Funeral f = new Funeral();
        float[] gate = y.at(0f, -Churchyards.DEEP), before = y.at(0f, -Churchyards.DEEP - 2.2f), grave = y.plot(y.before + y.buried());
        float dx = before[0] - s.x, dz = before[1] - s.z, d = (float) Math.hypot(dx, dz);
        // From the edge of the square, between two houses, to the gate.
        float[] best = null;
        float most = -1f;
        for (int k = -6; k <= 6; k++) {
            double a = Math.atan2(dz, dx) + k * 0.12;
            float px = s.x + (float) Math.cos(a) * 3.4f, pz = s.z + (float) Math.sin(a) * 3.4f, room = 9f;
            for (Settlement.House h : s.houses) {
                float t = Math.max(0f, Math.min(1f, ((h.x - px) * (before[0] - px) + (h.z - pz) * (before[1] - pz)) / Math.max(1f, d * d)));
                room = Math.min(room, (float) Math.hypot(px + (before[0] - px) * t - h.x, pz + (before[1] - pz) * t - h.z));
            }
            room -= Math.abs(k) * 0.03f;
            if (room > most) {
                most = room;
                best = new float[]{px, pz};
            }
        }
        for (float[] p : new float[][]{best, before, gate, y.at(0f, along(y, grave) - 0.2f)}) {
            f.way.add(p);
        }
        for (int k = 1; k < f.way.size(); k++) {
            float[] p = f.way.get(k - 1), q = f.way.get(k);
            f.all += (float) Math.hypot(q[0] - p[0], q[1] - p[1]);
        }
        for (float t = 0f; t < f.all - 5f; t += 1f) {
            float[] p = at(f.way, t);
            if (!Unit.passable(map, p[0], p[1], false)) {
                return null;
            }
        }
        f.far = 2.9f;
        int followers = Math.max(2, Math.min(6, s.population() / 3 + 1));
        for (int k = 0; k < 2 + followers; k++) {
            Person p = new Person(g.rng.nextInt(12));
            p.behind = k == 0 ? 0f : k == 1 ? 2.9f : 4.3f + ((k - 2) / 2) * 1.35f;
            if (k < 2) {
                // The bearers let it down from the two ends, and step back.
                float e = k == 0 ? 1.45f : -1.45f;
                p.px = grave[0] + y.vx * e - y.ux * 0.75f * Math.signum(across(y, grave));
                p.pz = grave[1] + y.vz * e - y.uz * 0.75f * Math.signum(across(y, grave));
            } else {
                double a = Math.PI * (0.25 + 0.5 * (k - 2) / Math.max(1, followers - 1)) * 2;
                float side = -Math.signum(across(y, grave));
                p.px = grave[0] + y.ux * side * (1.10f + 0.50f * ((k - 2) % 2)) + y.vx * (float) Math.cos(a) * 1.35f;
                p.pz = grave[1] + y.uz * side * (1.10f + 0.50f * ((k - 2) % 2)) + y.vz * (float) Math.cos(a) * 1.35f;
                p.kneels = k % 3 == 2;
            }
            p.lx = grave[0];
            p.lz = grave[1];
            f.people.add(p);
        }
        return f;
    }

    private static float along(Churchyards.Yard y, float[] p) {
        return (p[0] - y.x) * y.vx + (p[1] - y.z) * y.vz;
    }

    private static float across(Churchyards.Yard y, float[] p) {
        float a = (p[0] - y.x) * y.ux + (p[1] - y.z) * y.uz;
        return a == 0f ? 1f : a;
    }

    /** {x, z, the way it goes on} so far along a way; before its beginning, straight back from it. */
    private static float[] at(List<float[]> way, float far) {
        for (int k = 1; k < way.size(); k++) {
            float[] p = way.get(k - 1), q = way.get(k);
            float dx = q[0] - p[0], dz = q[1] - p[1], len = Math.max(1e-4f, (float) Math.hypot(dx, dz));
            if (far <= len || k == way.size() - 1) {
                float t = Math.min(len, far);
                return new float[]{p[0] + dx / len * t, p[1] + dz / len * t, dx / len, dz / len};
            }
            far -= len;
        }
        return new float[]{way.get(0)[0], way.get(0)[1], 1f, 0f};
    }

    /** True when it is over. */
    private boolean hold(Grief g, Funeral f, float seconds, boolean broken) {
        f.time += seconds;
        if (broken && f.part < 2) {
            f.part = 2;
            f.time = 0f;
            f.carried = false;
        }
        if (f.part == 0) {
            f.far = Math.min(f.all, f.far + seconds * PACE);
            if (f.tolled < 1 + (int) (f.time / 4.5f) && f.tolled < 9) {
                f.tolled++;
                tolls.add(new float[]{g.yard.village.x, g.yard.village.z});
            }
            for (Person p : f.people) {
                float[] to = at(f.way, f.far - p.behind);
                int pair = f.people.indexOf(p) - 2;
                float side = pair < 0 ? 0f : pair % 2 == 0 ? -0.52f : 0.52f;
                move(p, to[0] - to[3] * side, to[1] + to[2] * side, seconds, 2.4f);
                p.seen = Math.min(1f, p.seen + seconds * 0.8f);
            }
            Person a = f.people.get(0), b = f.people.get(1);
            f.bx = (a.x + b.x) / 2f;
            f.bz = (a.z + b.z) / 2f;
            float dx = a.x - b.x, dz = a.z - b.z, d = (float) Math.hypot(dx, dz);
            if (d > 0.3f) {
                f.dx = dx / d;
                f.dz = dz / d;
            }
            if (f.far >= f.all) {
                f.part = 1;
                f.time = 0f;
            }
            return false;
        }
        if (f.part == 1) {
            for (Person p : f.people) {
                move(p, p.px, p.pz, seconds, WALK);
                if (!p.walking) {
                    p.facing = Unit.direction(p.lx - p.x, p.lz - p.z);
                    p.at += seconds;
                }
            }
            // Over the grave, and down.
            float[] grave = {f.people.get(0).lx, f.people.get(0).lz};
            float k = Math.min(1f, seconds * 1.6f), low = Math.max(0f, Math.min(1f, (f.time - 2.5f) / 3.5f));
            f.bx += (grave[0] - f.bx) * k;
            f.bz += (grave[1] - f.bz) * k;
            float tx = f.dx * g.yard.vx + f.dz * g.yard.vz >= 0f ? g.yard.vx : -g.yard.vx, tz = f.dx * g.yard.vx + f.dz * g.yard.vz >= 0f ? g.yard.vz : -g.yard.vz;
            f.dx += (tx - f.dx) * k;
            f.dz += (tz - f.dz) * k;
            float l = Math.max(1e-3f, (float) Math.hypot(f.dx, f.dz));
            f.dx /= l;
            f.dz /= l;
            f.up = HELD * (1f - low * low * (3f - 2f * low));
            f.carried = low < 1f;
            if (f.time > STANDS) {
                f.part = 2;
                f.time = 0f;
            }
            return false;
        }
        boolean gone = true;
        for (Person p : f.people) {
            // Home the way they came, one after another; in an alarm everyone runs.
            if (broken || f.time > f.people.indexOf(p) * 0.7f) {
                float[] y0 = g.yard.at(0f, along(g.yard, new float[]{p.x, p.z})), gate = f.way.get(2), out = f.way.get(1);
                if (p.next == 0 && move(p, y0[0], y0[1], seconds, WALK) || p.next == 1 && move(p, gate[0], gate[1], seconds, WALK)
                        || p.next == 2 && move(p, out[0], out[1], seconds, WALK) || p.next == 3 && move(p, f.way.get(0)[0], f.way.get(0)[1], seconds, WALK)) {
                    p.next++;
                }
                if (p.next >= 3 || broken) {
                    p.seen = Math.max(0f, p.seen - seconds * (broken ? 1.5f : 0.35f));
                }
            }
            gone &= p.seen <= 0f;
        }
        return gone || f.time > 60f;
    }

    /** True once he is there. */
    private static boolean move(Person p, float x, float z, float seconds, float pace) {
        if (p.seen <= 0f && p.walked == 0f) {
            p.x = x;
            p.z = z;
            p.walked = 0.01f;
        }
        float dx = x - p.x, dz = z - p.z, d = (float) Math.hypot(dx, dz), step = Math.min(d, seconds * pace);
        p.walking = d > 0.03f;
        if (p.walking) {
            p.x += dx / d * step;
            p.z += dz / d * step;
            p.walked += step;
            p.facing = Unit.direction(dx, dz);
        }
        return d - step < 0.03f;
    }

    // ----------------------------------------------------------- the visitors

    private static void visits(Grief g, BattleMap map, float seconds, boolean none, float night, float pious, boolean watched) {
        Churchyards.Yard y = g.yard;
        g.wait -= seconds;
        if (g.wait <= 0f) {
            g.wait = (14f + 30f * g.rng.nextFloat()) / Math.max(0.2f, pious);
            if (!none && watched && night < 0.8f && g.visitors.size() < 2 && y.taken() > 0) {
                Person p = new Person(g.rng.nextInt(12));
                float[] grave = y.plot(g.rng.nextInt(y.taken())), out = y.at(0f, -Churchyards.DEEP - 2.6f);
                float side = Math.signum(across(y, grave)), deep = along(y, grave);
                boolean free = true;
                for (Person o : g.visitors) {
                    free &= Math.hypot(o.lx - grave[0], o.lz - grave[1]) > 1.2;
                }
                if (free) {
                    p.x = out[0];
                    p.z = out[1];
                    p.lx = grave[0];
                    p.lz = grave[1];
                    p.stays = 9f + 9f * g.rng.nextFloat();
                    p.walked = 0.01f;
                    // Along the path, and in between two rows to the foot of it.
                    p.way.add(y.at(0f, -Churchyards.DEEP));
                    p.way.add(y.at(0f, deep - 0.72f));
                    p.way.add(y.at(across(y, grave) - side * 0.05f, deep - 0.72f));
                    g.visitors.add(p);
                }
            }
        }
        for (int i = g.visitors.size() - 1; i >= 0; i--) {
            Person p = g.visitors.get(i);
            if (none && !p.back && p.next >= p.way.size()) {
                p.at = Math.max(p.at, 1.3f + p.stays);
            }
            if (p.back) {
                float[] to = p.next < 0 ? y.at(0f, -Churchyards.DEEP - 2.6f) : p.way.get(p.next);
                if (move(p, to[0], to[1], seconds, WALK)) {
                    p.next--;
                }
                if (p.next < 0) {
                    p.seen = Math.max(0f, p.seen - seconds * 0.7f);
                    if (p.seen <= 0f) {
                        g.visitors.remove(i);
                    }
                }
                continue;
            }
            p.seen = Math.min(1f, p.seen + seconds * 0.8f);
            if (p.next < p.way.size()) {
                if (move(p, p.way.get(p.next)[0], p.way.get(p.next)[1], seconds, WALK)) {
                    p.next++;
                }
                continue;
            }
            p.walking = false;
            p.facing = Unit.direction(p.lx - p.x, p.lz - p.z);
            p.at += seconds;
            if (p.at > 2.6f + p.stays) {
                p.back = true;
                p.next = p.way.size() - 2;
            }
        }
    }
}
