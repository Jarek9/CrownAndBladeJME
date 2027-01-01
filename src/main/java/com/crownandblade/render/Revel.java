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
 * The harvest home as it is kept once the fire is lit: tables carried out,
 * three players, a chain of dancers and then pairs, and those who would
 * sooner drink and clap.
 *
 * The feast itself is over in half a day, long before anybody has had a
 * look at it. This is what is seen of it: the best part of a minute,
 * whatever the clock does, and like the children in the yard nobody the
 * village counts has a hand in it.
 */
final class Revel {

    enum Role { DANCER, PLAYER, DRINKER, CLAPPER }

    static final class Guest {
        final Role role;
        /** Which body and what dye; which of the players, or of the dancers. */
        final int look, number;
        float x, z, seen, walked, turned = -1f;
        int facing;
        boolean moving, there;
        /** His place, but for the dancers, and where he looks from it. */
        float px, pz, lx, lz;
        final Course course = new Course();

        Guest(Role role, int number, int look) {
            this.role = role;
            this.number = number;
            this.look = look;
        }
    }

    static final class Party {
        final Settlement village;
        /** The fire. */
        final float x, z;
        /** Seconds since it began, and days; and how far the things are set out, 0..1. */
        float time, days, laid;
        boolean over;
        final List<Guest> guests = new ArrayList<>();
        /** Tables, the crown, the garland: {x, z, which of Structures.feast}. */
        final List<float[]> things = new ArrayList<>();
        /** Where the pairs dance. */
        final List<float[]> floors = new ArrayList<>();
        /** Where the players stand; null when there was no room for them. */
        float[] stage;
        boolean pairs;

        Party(Settlement s) {
            village = s;
            x = s.x + Settlement.FEAST_OFFSET;
            z = s.z + Settlement.FEAST_OFFSET;
        }
    }

    /** Seconds it is kept up, and the days it may last at most, for when they fly; seconds of one dance. */
    static final float LASTS = 56f;
    private static final float DAYS = 14f, DANCE = 11.04f;
    /** Seconds to the two beats of a step; as the tune goes (Ambience). */
    static final float STEP = 0.92f;
    /** Units: a chain dancer from the fire, from the next one, a pair from each other. */
    private static final float CHAIN = 2.75f, SPACE = 1.62f, APART = 0.80f;
    private static final float WALK = 1.7f;

    /** What stands in the yards, or null. */
    Homesteads homesteads;

    private final Map<Settlement, Party> all = new IdentityHashMap<>();

    /** A village has lit its fire. */
    void begin(Settlement s) {
        all.put(s, new Party(s));
    }

    Party of(Settlement s) {
        return all.get(s);
    }

    /** How much of the music is heard at the fire, 0..1. */
    static float music(Party p) {
        for (Guest g : p.guests) {
            if (g.role == Role.PLAYER) {
                return g.there ? g.seen : 0f;
            }
        }
        return 0f;
    }

    /** @param foul rain or snow coming down, 0..1 */
    void update(float seconds, float days, float foul, BattleMap map) {
        for (java.util.Iterator<Party> i = all.values().iterator(); i.hasNext(); ) {
            Party p = i.next();
            if (p.time == 0f) {
                setOut(p, map);
            }
            p.time += seconds;
            p.days += days;
            Settlement s = p.village;
            p.over |= p.time > LASTS || p.days > DAYS || s.alarm > 0f || s.population() == 0 || foul > 0.7f;
            p.laid = Math.max(0f, Math.min(1f, p.laid + (p.over ? -seconds / 2.5f : seconds / 2f)));
            boolean gone = p.laid <= 0f;
            for (Guest g : p.guests) {
                step(p, g, seconds, s.alarm > 0f);
                gone &= g.seen <= 0f;
            }
            if (p.over && gone) {
                i.remove();
            }
        }
    }

    // ------------------------------------------------------------ setting out

    private static final int[] TURNS = {270, 315, 180, 0, 300, 330, 30, 150, 60, 120, 90, 345, 285, 195, 165, 15};

    private void setOut(Party p, BattleMap map) {
        Settlement s = p.village;
        Random r = new Random((long) (s.x * 7919) * 31 + (long) (s.z * 6151) + s.feastYear);
        List<float[]> taken = new ArrayList<>();
        // The dancing floors first, they need the most room; clear of the well.
        for (int a : new int[]{0, 90, 135, 315, 45, 270}) {
            float[] at = at(p, a, 3.15f);
            boolean room = p.floors.size() < Math.max(1, Math.min(3, s.population() / 4)) && open(s, map, at, 0.75f);
            for (float[] f : p.floors) {
                room &= Math.hypot(f[0] - at[0], f[1] - at[1]) > 2.6;
            }
            if (room) {
                p.floors.add(at);
            }
        }
        p.stage = find(p, map, taken, 4.9f, 0.7f, 1.6f);
        if (p.stage == null) {
            p.stage = find(p, map, taken, 4.6f, 0.2f, 1.2f);
        }
        if (p.stage != null) {
            // Side by side, facing the fire.
            float dx = p.x - p.stage[0], dz = p.z - p.stage[1], d = (float) Math.hypot(dx, dz);
            for (int i = 0; i < 3; i++) {
                Guest g = new Guest(Role.PLAYER, i, r.nextInt(12));
                g.px = p.stage[0] - dz / d * (i - 1) * 0.95f;
                g.pz = p.stage[1] + dx / d * (i - 1) * 0.95f;
                g.lx = p.x;
                g.lz = p.z;
                p.guests.add(g);
            }
        }
        int tables = s.population() >= 9 ? 2 : 1;
        for (int i = 0; i < tables; i++) {
            float[] at = find(p, map, taken, 5.5f, 0.9f, 3.4f, 1.6f, false);
            if (at == null) {
                break;
            }
            int way = Unit.direction(p.x - at[0], p.z - at[1]);
            p.things.add(new float[]{at[0], at[1], way & 3});
            // About it wherever there is room out of the dancers' way, two and two.
            double home = Math.atan2(p.z - at[1], p.x - at[0]);
            int put = 0, most = 2 + (s.population() >= 14 ? 1 : 0);
            for (int k = 0; k < 10 && put < most; k++) {
                double a = home + ((k & 1) == 0 ? 1 : -1) * (0.55 + 0.52 * (k >> 1));
                float[] by = {at[0] + (float) Math.cos(a) * 2.15f, at[1] + (float) Math.sin(a) * 2.15f};
                boolean free = open(s, map, by, 0.1f) && Math.hypot(by[0] - p.x, by[1] - p.z) > CHAIN + 0.9;
                for (float[] f : p.floors) {
                    free &= Math.hypot(f[0] - by[0], f[1] - by[1]) > APART + 0.95;
                }
                for (Guest o : p.guests) {
                    free &= Math.hypot(o.px - by[0], o.pz - by[1]) > 0.95;
                }
                if (free) {
                    Guest g = new Guest(Role.DRINKER, put++, r.nextInt(12));
                    g.px = by[0];
                    g.pz = by[1];
                    // To the table, or to the dancing.
                    boolean looks = (put & 1) == 0;
                    g.lx = looks ? p.x : at[0];
                    g.lz = looks ? p.z : at[1];
                    p.guests.add(g);
                }
            }
        }
        float[] at = find(p, map, taken, 5.0f, 0.5f, 2.0f);
        if (at != null) {
            p.things.add(new float[]{at[0], at[1], com.crownandblade.render.bake.Structures.FEAST_CROWN});
        }
        at = find(p, map, taken, 6.2f, 0.3f, 2.6f, 2.15f, true);
        if (at != null) {
            p.things.add(new float[]{at[0], at[1], com.crownandblade.render.bake.Structures.FEAST_GARLAND});
        }
        for (int i = 0; i < p.floors.size() * 2; i++) {
            p.guests.add(new Guest(Role.DANCER, i, r.nextInt(12)));
        }
        for (int i = 0; i < Math.min(3, s.population() / 5); i++) {
            float[] c = find(p, map, taken, 4.4f, 0.2f, 1.3f);
            if (c != null) {
                Guest g = new Guest(Role.CLAPPER, i, r.nextInt(12));
                g.px = c[0];
                g.pz = c[1];
                g.lx = p.x;
                g.lz = p.z;
                p.guests.add(g);
            }
        }
        // They come from the side of the houses, one after another.
        int n = 0;
        for (Guest g : p.guests) {
            if (g.role == Role.DANCER) {
                float[] f = p.floors.get(g.number / 2);
                g.px = f[0];
                g.pz = f[1];
            }
            float dx = g.px - p.x, dz = g.pz - p.z, d = Math.max(0.5f, (float) Math.hypot(dx, dz));
            g.x = g.px + dx / d * 1.6f;
            g.z = g.pz + dz / d * 1.6f;
            if (!open(s, map, new float[]{g.x, g.z}, 0.1f)) {
                g.x = g.px;
                g.z = g.pz;
            }
            g.seen = -0.5f - 0.35f * n++;
            g.facing = Unit.direction(p.x - g.x, p.z - g.z);
        }
    }

    private static float[] at(Party p, int degrees, float r) {
        double a = Math.toRadians(degrees);
        return new float[]{p.x + (float) Math.cos(a) * r, p.z + (float) Math.sin(a) * r};
    }

    private boolean open(Settlement s, BattleMap map, float[] at, float room) {
        return Yard.open(s, map, true, at[0], at[1], room) && (homesteads == null || !homesteads.stands(s, at[0], at[1], room));
    }

    private float[] find(Party p, BattleMap map, List<float[]> taken, float r, float room, float apart) {
        return find(p, map, taken, r, room, apart, 0f, false);
    }

    /**
     * A place so far from the fire, off the dancing floors and what else is taken; marked as taken.
     *
     * @param half   how far it reaches to either side of its middle
     * @param across along the picture, as the garland, and not round the fire
     */
    private float[] find(Party p, BattleMap map, List<float[]> taken, float r, float room, float apart, float half, boolean across) {
        for (int out = 0; out < (half > 0f ? 5 : 3); out++) {
            for (int a : TURNS) {
                float[] at = at(p, a, r + 0.7f * out);
                boolean free = open(p.village, map, at, room);
                for (int e = -1; e <= 1 && free && half > 0f; e += 2) {
                    float ax = across ? 0.70710678f : (p.z - at[1]) / (r + 0.7f * out), az = across ? -0.70710678f : (at[0] - p.x) / (r + 0.7f * out);
                    free = open(p.village, map, new float[]{at[0] + ax * half * e, at[1] + az * half * e}, across ? 0.1f : 0.5f);
                }
                for (float[] t : taken) {
                    free &= Math.hypot(t[0] - at[0], t[1] - at[1]) > Math.max(apart, t[2]);
                }
                for (float[] f : p.floors) {
                    free &= Math.hypot(f[0] - at[0], f[1] - at[1]) > 1.25 + 0.35 * apart;
                }
                if (free) {
                    taken.add(new float[]{at[0], at[1], apart});
                    return at;
                }
            }
        }
        return null;
    }

    // --------------------------------------------------------------- dancing

    private static void step(Party p, Guest g, float seconds, boolean alarm) {
        if (p.over) {
            g.seen = Math.max(0f, Math.min(g.seen, 1f) - seconds * (alarm ? 2f : 0.7f));
            g.moving = false;
            return;
        }
        g.seen = Math.min(1f, g.seen + seconds * 1.2f);
        if (g.seen <= 0f) {
            return;
        }
        float tx = g.px, tz = g.pz, lx = g.lx, lz = g.lz, fastest = WALK;
        if (g.role == Role.DANCER) {
            // From the chain into pairs and back, with the turns of the tune.
            float t = Math.max(0f, p.time - 4f);
            p.pairs = (int) (t / DANCE) % 2 == 0;
            int many = p.floors.size() * 2;
            if (p.pairs) {
                float[] f = p.floors.get(g.number / 2);
                double a = t * 2 * Math.PI / (STEP * 4) * ((g.number / 2 & 1) == 0 ? 1 : -1) + (g.number & 1) * Math.PI;
                tx = f[0] + (float) Math.cos(a) * APART;
                tz = f[1] + (float) Math.sin(a) * APART;
                lx = 2 * f[0] - tx;
                lz = 2 * f[1] - tz;
            } else {
                // Eight steps one way round the fire and eight the other, on the side away from the well.
                double free = Math.PI * 1.42 - (many - 1) * SPACE / CHAIN, swing = Math.max(0.12, free / 2) * Math.sin(t * 2 * Math.PI / (STEP * 12));
                double a = Math.PI / 4 + swing + (g.number - (many - 1) / 2.0) * SPACE / CHAIN;
                tx = p.x + (float) Math.cos(a) * CHAIN;
                tz = p.z + (float) Math.sin(a) * CHAIN;
                lx = p.x;
                lz = p.z;
            }
            fastest = 3.4f;
        }
        float dx = tx - g.x, dz = tz - g.z, d = (float) Math.hypot(dx, dz), v = Math.min(d, fastest * seconds);
        if (d > 1e-4f) {
            g.x += dx / d * v;
            g.z += dz / d * v;
            g.walked += v;
        }
        g.there = d - v < 0.12f;
        g.moving = !g.there;
        g.facing = g.there ? Unit.direction(lx - g.x, lz - g.z) : Unit.direction(dx, dz);
    }
}
