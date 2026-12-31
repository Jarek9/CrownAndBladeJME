package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Settlement;
import com.crownandblade.world.Unit;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * The houses of a village as lived in: doors that open for whoever goes in
 * or out, shutters put to for the night and against a storm, washing hung
 * out on a fine day and taken in before rain.
 *
 * Scenery, like the crowd at the stalls and the children in the yard: those
 * who step out of these doors are nobody the village counts, and nothing in
 * the world knows of them.
 */
final class Household {

    /** A house: how far its door is open and its shutters closed, 0..1. */
    static final class Home {
        float ajar, shut;
        /** Seconds yet the door is held open. */
        float held;
        boolean wasOpen;
        /** The door on the ground and the way it faces, in the world; null for a house without one. */
        float[] sill;
        boolean known;
    }

    /** Somebody at home who has stepped out for a while. */
    static final class Person {
        final Settlement.House house;
        final Home home;
        /** Which body and what dye; and how much of him is there, 0..1. */
        int look;
        boolean female;
        float x, z, seen, walked, turned = -1f, stood = -1f;
        int facing;
        boolean walking;
        final com.crownandblade.world.Course course = new com.crownandblade.world.Course();
        /** Where he goes, as points one after another, and back over the same; how far along he is. */
        final List<float[]> way = new ArrayList<>();
        int next;
        boolean back, takes;
        /** Seconds he stays there yet, and on what. */
        float stays;
        Line line;
        /** Seconds into hanging up or taking down one thing. */
        float at;

        Person(Settlement.House house, Home home) {
            this.house = house;
            this.home = home;
        }
    }

    /** A washing line by a house. */
    static final class Line {
        final Settlement.House house;
        final float x, z, side;
        final int way;
        int cloths;
        boolean tended;

        Line(Settlement.House house, float x, float z, float side, int way) {
            this.house = house;
            this.x = x;
            this.z = z;
            this.side = side;
            this.way = way;
        }
    }

    static final class Life {
        final Map<Settlement.House, Home> homes = new IdentityHashMap<>();
        final List<Person> out = new ArrayList<>();
        final List<Line> lines = new ArrayList<>();
        final Random rng;
        float wait = 2f;
        int housesSeen = -1;
        boolean begun;

        Life(Settlement s) {
            rng = new Random((long) (s.x * 6151) * 31 + (long) (s.z * 49157));
        }
    }

    /** Where the front door of a house is: {x, z, dx, dz} from its middle; null for none. */
    interface Sills {
        float[] of(Settlement s, Settlement.House h);
    }

    /** Seconds a door takes to open, shutters to be put to, and one thing to be hung on the line. */
    private static final float OPENS = 0.45f, SHUTS = 0.9f;
    static final float HANGS = 2.5f;
    /** Units a second; how far from the middle of a house one keeps in going round it, and how far off its line is. */
    private static final float WALK = 1.35f, ROUND = 2.75f, OFF = 3.35f;

    private final Map<Settlement, Life> all = new IdentityHashMap<>();
    /** What stands about the houses, for the lines to keep clear of; or null. */
    Homesteads homesteads;
    private final List<float[]> doors = new ArrayList<>();

    /** Doors that have begun to open or fallen to since the last call: {x, z}. */
    List<float[]> drainDoors() {
        if (doors.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<float[]> was = new ArrayList<>(doors);
        doors.clear();
        return was;
    }

    /** The life of a village that has been seen, or null. */
    Life of(Settlement s) {
        return all.get(s);
    }

    Home home(Settlement s, Settlement.House h) {
        Life l = all.get(s);
        return l == null ? null : l.homes.get(h);
    }

    /** Somebody is at the door of a house: it is opened, and falls to behind him. */
    void knock(Settlement s, Settlement.House h) {
        Home home = home(s, h);
        if (home != null && home.sill != null) {
            home.held = Math.max(home.held, 0.7f);
        }
    }

    private static boolean stands(Settlement.House h) {
        return !h.ruined && h.burning <= 0f;
    }

    /**
     * @param night how far into the night, 0..1
     * @param foul  rain or snow coming down, 0..1
     * @param cold  too cold for washing to dry
     */
    Life update(Settlement s, BattleMap map, float seconds, float night, float foul, boolean cold, Sills sills) {
        Life l = all.computeIfAbsent(s, Life::new);
        boolean trouble = s.alarm > 0f || s.population() == 0;
        for (Settlement.House h : s.houses) {
            Home home = l.homes.computeIfAbsent(h, k -> new Home());
            if (!home.known) {
                float[] d = sills.of(s, h);
                home.sill = d == null ? null : new float[]{h.x + d[0], h.z + d[1], d[2], d[3]};
                home.known = true;
            }
            // Each house goes to bed at its own time.
            float late = 0.45f + 0.35f * Math.abs((float) Math.sin(h.x * 7.1f + h.z * 3.3f));
            boolean to = stands(h) && (night > late || foul > 0.8f || s.alarm > 0f);
            home.shut = l.begun ? toward(home.shut, to ? 1f : 0f, seconds / SHUTS) : to ? 1f : 0f;
            home.held = stands(h) ? Math.max(0f, home.held - seconds) : 0f;
            home.ajar = toward(home.ajar, home.held > 0f ? 1f : 0f, seconds / OPENS);
            boolean open = home.held > 0f;
            if (open != home.wasOpen && home.sill != null) {
                doors.add(new float[]{home.sill[0], home.sill[1]});
            }
            home.wasOpen = open;
        }
        if (l.housesSeen != s.houses.size()) {
            l.housesSeen = s.houses.size();
            putUp(l, s, map);
        }
        boolean fine = !cold && foul < 0.12f && night < 0.25f && !trouble;
        fetchIn = !fine;
        for (int i = l.lines.size() - 1; i >= 0; i--) {
            Line line = l.lines.get(i);
            if (!l.begun) {
                line.cloths = fine ? 2 + l.rng.nextInt(3) : 0;
            } else if (!stands(line.house)) {
                line.cloths = 0;
            } else if (trouble && !line.tended && line.cloths > 0 && s.population() == 0) {
                line.cloths = 0;
            }
        }
        l.wait -= seconds;
        if (l.wait <= 0f) {
            l.wait = 3f + 7f * l.rng.nextFloat();
            if (!trouble && l.out.size() < Math.min(3, s.population() / 5)) {
                send(l, s, map, night, foul, fine);
            }
        }
        for (int i = l.out.size() - 1; i >= 0; i--) {
            Person p = l.out.get(i);
            if (!stands(p.house) || live(p, seconds, trouble || foul > 0.6f && p.line == null)) {
                if (p.line != null) {
                    p.line.tended = false;
                }
                l.out.remove(i);
            }
        }
        l.begun = true;
        return l;
    }

    private static float toward(float from, float to, float by) {
        return from < to ? Math.min(to, from + by) : Math.max(to, from - by);
    }

    // --------------------------------------------------------------- lines

    /** Finds room for a line by one house in four, three at the most. */
    private void putUp(Life l, Settlement s, BattleMap map) {
        l.lines.removeIf(line -> !s.houses.contains(line.house));
        int most = Math.min(3, (s.houses.size() + 2) / 4);
        for (Settlement.House h : s.houses) {
            if (l.lines.size() >= most) {
                return;
            }
            Home home = l.homes.get(h);
            if (h.kind != Settlement.HouseKind.COTTAGE || home == null || home.sill == null || taken(l, h)) {
                continue;
            }
            // Along the side wall, on whichever side there is room.
            float fx = home.sill[2], fz = home.sill[3];
            for (int e = -1; e <= 1; e += 2) {
                float x = h.x + fz * e * OFF + fx * 0.25f, z = h.z - fx * e * OFF + fz * 0.25f;
                if (homesteads != null && (homesteads.stands(s, x, z, 0.7f) || homesteads.stands(s, x + fx * 1.3f, z + fz * 1.3f, 0.3f) || homesteads.stands(s, x - fx * 1.3f, z - fz * 1.3f, 0.3f))) {
                    continue;
                }
                if (room(s, map, h, x, z) && room(s, map, h, x + fx * 1.3f, z + fz * 1.3f) && room(s, map, h, x - fx * 1.3f, z - fz * 1.3f)) {
                    l.lines.add(new Line(h, x, z, e, Unit.direction(fx, fz)));
                    break;
                }
            }
        }
    }

    private static boolean taken(Life l, Settlement.House h) {
        for (Line line : l.lines) {
            if (line.house == h) {
                return true;
            }
        }
        return false;
    }

    private static boolean room(Settlement s, BattleMap map, Settlement.House own, float x, float z) {
        if (!Yard.open(s, map, true, x, z, -0.1f) || Math.hypot(x - s.x, z - s.z) < 3.2) {
            return false;
        }
        for (Settlement.House h : s.houses) {
            if (h != own && Math.hypot(h.x - x, h.z - z) < (h.kind == Settlement.HouseKind.COTTAGE ? 2.6 : 3.3)) {
                return false;
            }
        }
        for (Settlement.Field f : s.fields) {
            if (Math.hypot(f.x - x, f.z - z) < Math.hypot(f.halfWidth, f.halfDepth) + 0.3) {
                return false;
            }
        }
        if (s.orchard != null) {
            for (float[] t : s.orchard) {
                if (Math.hypot(t[0] - x, t[1] - z) < 1.6) {
                    return false;
                }
            }
        }
        return true;
    }

    // -------------------------------------------------------------- people

    private void send(Life l, Settlement s, BattleMap map, float night, float foul, boolean fine) {
        Line chore = null;
        for (Line line : l.lines) {
            // Out with it on a fine day, in with it before the rain and the dew.
            if (!line.tended && stands(line.house) && (fine ? line.cloths == 0 || line.cloths < 3 && l.rng.nextInt(3) == 0 : line.cloths > 0)) {
                chore = line;
                break;
            }
        }
        if (chore == null && (night > 0.5f || foul > 0.5f)) {
            return;
        }
        Settlement.House h = chore != null ? chore.house : s.houses.get(l.rng.nextInt(s.houses.size()));
        Home home = l.homes.get(h);
        if (home == null || home.sill == null || !stands(h) || h.kind == Settlement.HouseKind.HALL) {
            return;
        }
        for (Person p : l.out) {
            if (p.house == h) {
                return;
            }
        }
        Person p = new Person(h, home);
        p.look = l.rng.nextInt(12);
        p.female = chore != null || l.rng.nextInt(5) < 3;
        float fx = home.sill[2], fz = home.sill[3];
        p.x = home.sill[0] - fx * 0.10f;
        p.z = home.sill[1] - fz * 0.10f;
        p.facing = Unit.direction(fx, fz);
        p.way.add(new float[]{home.sill[0] + fx * 0.75f, home.sill[1] + fz * 0.75f});
        if (chore != null) {
            chore.tended = true;
            p.line = chore;
            // Round the corner, keeping clear of the wall.
            for (int k = 1; k <= 2; k++) {
                double a = Math.toRadians(k == 1 ? 38 : 72) * chore.side;
                float c = (float) Math.cos(a), n = (float) Math.sin(a);
                p.way.add(new float[]{h.x + (fx * c + fz * n) * ROUND, h.z + (fz * c - fx * n) * ROUND});
            }
            p.stays = 1f;
        } else {
            float aside = (l.rng.nextFloat() - 0.5f) * 1.8f, off = 1.2f + 0.7f * l.rng.nextFloat();
            float x = home.sill[0] + fx * off + fz * aside, z = home.sill[1] + fz * off - fx * aside;
            if (Unit.passable(map, x, z, false)) {
                p.way.add(new float[]{x, z});
            }
            p.stays = 7f + 12f * l.rng.nextFloat();
        }
        l.out.add(p);
    }

    /** One step of somebody's errand; true once he is back behind his door. */
    private boolean live(Person p, float seconds, boolean hurry) {
        if (!p.back && p.next == 0 && p.seen < 1f) {
            // The door first, and then himself.
            p.home.held = Math.max(p.home.held, 0.8f);
            if (p.home.ajar > 0.6f) {
                p.seen = Math.min(1f, p.seen + seconds * 4f);
            }
            if (p.seen <= 0.3f) {
                return hurry && p.seen <= 0f;
            }
        }
        if (hurry && !p.back) {
            p.back = true;
            p.next = Math.max(-1, p.next - 1);
        }
        if (!p.back && p.next >= p.way.size()) {
            p.walking = false;
            return at(p, seconds);
        }
        float[] to = p.next < 0 ? null : p.way.get(p.next);
        float tx = to == null ? p.home.sill[0] - p.home.sill[2] * 0.10f : to[0], tz = to == null ? p.home.sill[1] - p.home.sill[3] * 0.10f : to[1];
        float dx = tx - p.x, dz = tz - p.z, far = (float) Math.hypot(dx, dz), step = Math.min(far, seconds * WALK * (hurry ? 1.8f : 1f));
        p.walking = true;
        p.stood = -1f;
        if (far > 1e-3f) {
            p.x += dx / far * step;
            p.z += dz / far * step;
            p.walked += step;
            p.facing = Unit.direction(dx, dz);
        }
        if (p.back && p.next <= 0) {
            p.home.held = Math.max(p.home.held, 0.5f);
        }
        if (far - step < 0.03f) {
            if (p.back && p.next < 0) {
                p.seen = Math.max(0f, p.seen - seconds * 5f);
                p.walking = false;
                return p.seen <= 0f;
            }
            p.next += p.back ? -1 : 1;
        }
        return false;
    }

    /** What he came out for. */
    private boolean at(Person p, float seconds) {
        if (p.line == null) {
            p.stays -= seconds;
            if (p.stays <= 0f) {
                turnBack(p);
            }
            return false;
        }
        p.facing = Unit.direction(p.line.x - p.x, p.line.z - p.z);
        if (p.at == 0f && p.stays == 1f) {
            // Hung out on a fine day until the line is full; else fetched in.
            p.takes = fetchIn;
            p.stays = 0f;
        }
        p.at += seconds;
        if (p.at >= HANGS) {
            p.at = 0.001f;
            p.line.cloths += p.takes ? -1 : 1;
            if (p.line.cloths <= 0 || p.line.cloths >= com.crownandblade.render.bake.Structures.WASH_CLOTHS) {
                p.line.cloths = Math.max(0, Math.min(com.crownandblade.render.bake.Structures.WASH_CLOTHS, p.line.cloths));
                turnBack(p);
            }
        }
        return false;
    }

    /** Whether the weather is such that washing is fetched in and not hung out; set at each update. */
    private boolean fetchIn;

    private static void turnBack(Person p) {
        p.back = true;
        p.next = p.way.size() - 2;
    }
}
