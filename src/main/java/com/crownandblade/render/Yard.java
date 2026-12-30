package com.crownandblade.render;

import com.crownandblade.render.bake.Animals;
import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Dogs;
import com.crownandblade.world.Faction;
import com.crownandblade.world.Posture;
import com.crownandblade.world.Settlement;
import com.crownandblade.world.Unit;
import com.crownandblade.world.Warband;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * What goes on about a village's square besides work: children at tag, in a
 * ring, over knucklebones or feeding the hens; hens and a cock, geese where
 * there is water, a pig or two.
 *
 * Scenery, like the crowd at the stalls: nobody the village counts, and
 * nothing in the world knows of them or can touch them. When the alarm is
 * raised, strangers under arms come near, night falls or it pours, the
 * children are called in and are not seen again until it is over.
 */
final class Yard {

    enum Game { TAG, RING, BONES, HENS, WATCH }

    static final class Child {
        float x, z, tx, tz, seen, ran, speed;
        float turned = -1f;
        final com.crownandblade.world.Course course = new com.crownandblade.world.Course();
        int facing;
        final boolean girl;
        final int look;
        final float size;
        /** Which way round he goes about whatever is in his way. */
        private int side = 1;
        boolean moving, running;

        Child(Random r) {
            girl = r.nextBoolean();
            look = r.nextInt(12);
            size = 0.86f + 0.20f * r.nextFloat();
        }
    }

    static final class Bird {
        float x, z, tx, tz, seen = 1f, wait, walked, fright;
        float turned = -1f;
        int facing, side = 1;
        final Animals.Poultry kind;
        final float size, phase;
        boolean moving, pecks;

        Bird(Animals.Poultry kind, Random r) {
            this.kind = kind;
            size = 0.92f + 0.16f * r.nextFloat();
            phase = r.nextFloat() * 9f;
        }
    }

    static final class Pig {
        float x, z, tx, tz, wait, walked, drawn;
        float turned = -1f;
        final com.crownandblade.world.Course course = new com.crownandblade.world.Course();
        int facing, side = 1;
        boolean moving, rests;
        final Posture posture;
        final float size;

        Pig(Random r) {
            posture = new Posture(r.nextInt());
            size = 0.85f + 0.3f * r.nextFloat();
        }
    }

    static final class Life {
        final Settlement village;
        final List<Child> children = new ArrayList<>();
        final List<Bird> birds = new ArrayList<>();
        final List<Pig> pigs = new ArrayList<>();
        Game game = Game.WATCH;
        /** Gathering for it, or at it; the middle of it. */
        boolean on;
        float left, x, z, turn, spin = 1f;
        /** Who is it, and the moment's grace he gives. */
        int it;
        float grace, cluck = 3f, call;
        boolean in, begun;
        private final Random rng;

        Life(Settlement s) {
            village = s;
            rng = new Random((long) (s.x * 7919) * 31 + (long) (s.z * 104729));
        }
    }

    /** Units a second. */
    private static final float WALK = 1.5f, RUN = 3.3f, HEN = 0.55f, HEN_FLEES = 3.0f, PIG = 0.6f;
    private static final float ROOM = 13f;

    private final Map<Settlement, Life> all = new IdentityHashMap<>();
    private final List<float[]> calls = new ArrayList<>();
    /** What is heard: the first number of each of {@link #drainCalls}. */
    static final int CLUCK = 0, HONK = 1, GRUNT = 2;

    List<float[]> drainCalls() {
        if (calls.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<float[]> out = new ArrayList<>(calls);
        calls.clear();
        return out;
    }

    /** For tests: the life of a village that has been seen, or null. */
    Life of(Settlement s) {
        return all.get(s);
    }

    /**
     * @param stall whether there is a stall on the square
     * @param foul  rain or snow coming down, 0..1
     * @param snow  snow lying, 0..1
     */
    Life update(Settlement s, BattleMap map, float seconds, boolean stall, float night, float foul, float snow,
                List<Warband> bands, Dogs dogs) {
        Life l = all.computeIfAbsent(s, Life::new);
        int people = s.population(), homes = 0;
        for (Settlement.House h : s.houses) {
            homes += h.ruined || h.burning > 0f ? 0 : 1;
        }
        boolean trouble = s.alarm > 0f || homes == 0 || burns(s);
        Warband friend = null;
        for (Warband b : bands) {
            if (b.alive() && b.captain.distanceTo(s.x, s.z) < s.radius + 22f) {
                if (b.faction == s.owner && s.owner != Faction.NEUTRAL) {
                    friend = b;
                } else {
                    trouble = true;
                }
            }
        }
        l.in = trouble || night > 0.55f || foul > 0.6f;
        // One child to four grown people, one hen to three; fewer birds out in the snow.
        int kids = people < 4 ? 0 : Math.min(6, 1 + people / 4);
        int hens = people < 3 ? 0 : Math.min(6, 2 + people / 4), geese = people < 8 || !watery(s, map) ? 0 : 3;
        int pigs = people < 7 ? 0 : people < 16 ? 1 : 2;
        stock(l, map, stall, kids, snow > 0.6f ? hens / 2 : hens, geese, pigs);
        play(l, map, seconds, stall, friend);
        yardBirds(l, map, seconds, stall, night > 0.6f || homes == 0, trouble, dogs);
        for (Pig p : l.pigs) {
            root(l, p, map, seconds, stall, night > 0.6f || trouble);
        }
        l.begun = true;
        return l;
    }

    private static boolean burns(Settlement s) {
        for (Settlement.House h : s.houses) {
            if (h.burning > 0f) {
                return true;
            }
        }
        return false;
    }

    private static boolean watery(Settlement s, BattleMap map) {
        for (int i = 0; i < 24; i++) {
            double a = i * Math.PI / 4;
            float r = 10f + 7f * (i / 8);
            int x = Math.round(s.x + (float) Math.cos(a) * r), z = Math.round(s.z + (float) Math.sin(a) * r);
            if (x > 0 && z > 0 && x < BattleMap.VERTS && z < BattleMap.VERTS && map.isWater(x, z)) {
                return true;
            }
        }
        return false;
    }

    private void stock(Life l, BattleMap map, boolean stall, int kids, int hens, int geese, int pigs) {
        while (l.children.size() < kids && !l.in) {
            Child c = new Child(l.rng);
            float[] d = l.begun ? door(l) : spot(l, map, stall, 0.8f);
            if (d == null) {
                break;
            }
            c.x = c.tx = d[0];
            c.z = c.tz = d[1];
            c.seen = l.begun ? 0f : 1f;
            l.children.add(c);
        }
        while (l.children.size() > Math.max(kids, 0) && !l.children.isEmpty()) {
            l.children.remove(l.children.size() - 1);
            l.on = false;
            l.left = 0f;
        }
        int haveHens = 0, haveGeese = 0;
        for (Bird b : l.birds) {
            if (b.kind == Animals.Poultry.GOOSE) {
                haveGeese++;
            } else {
                haveHens++;
            }
        }
        for (; haveHens < hens; haveHens++) {
            add(l, map, stall, haveHens == 0 ? Animals.Poultry.COCK : haveHens % 3 == 2 ? Animals.Poultry.WHITE_HEN : Animals.Poultry.HEN);
        }
        for (; haveGeese < geese; haveGeese++) {
            add(l, map, stall, Animals.Poultry.GOOSE);
        }
        for (Iterator<Bird> i = l.birds.iterator(); i.hasNext(); ) {
            Bird b = i.next();
            boolean goose = b.kind == Animals.Poultry.GOOSE;
            if (goose ? haveGeese > geese : haveHens > hens && (b.kind != Animals.Poultry.COCK || hens == 0)) {
                i.remove();
                if (goose) {
                    haveGeese--;
                } else {
                    haveHens--;
                }
            }
        }
        while (l.pigs.size() < pigs) {
            float[] d = spot(l, map, stall, 1.2f);
            if (d == null) {
                break;
            }
            Pig p = new Pig(l.rng);
            p.x = p.tx = d[0];
            p.z = p.tz = d[1];
            l.pigs.add(p);
        }
        while (l.pigs.size() > pigs) {
            l.pigs.remove(l.pigs.size() - 1);
        }
    }

    private void add(Life l, BattleMap map, boolean stall, Animals.Poultry kind) {
        float[] d = spot(l, map, stall, 0.7f);
        if (d == null) {
            return;
        }
        Bird b = new Bird(kind, l.rng);
        b.x = b.tx = d[0];
        b.z = b.tz = d[1];
        b.wait = l.rng.nextFloat() * 4f;
        l.birds.add(b);
    }

    // ----------------------------------------------------------- the ground

    /** Open ground: not in a wall, the well, the stall or the water. */
    static boolean open(Settlement s, BattleMap map, boolean stall, float x, float z, float room) {
        if (!Unit.passable(map, x, z, false) || Math.hypot(x - s.x, z - s.z) < 1.0f + room) {
            return false;
        }
        if (stall && Math.abs(x - (s.x - 4.4f)) < 1.6f + room && Math.abs(z - (s.z + 0.6f)) < 1.2f + room) {
            return false;
        }
        for (Settlement.House h : s.houses) {
            float r = (h.kind == Settlement.HouseKind.COTTAGE ? 1.9f : 2.5f) + room;
            if ((h.x - x) * (h.x - x) + (h.z - z) * (h.z - z) < r * r) {
                return false;
            }
        }
        return true;
    }

    private static float[] spot(Life l, BattleMap map, boolean stall, float room) {
        Settlement s = l.village;
        for (int i = 0; i < 24; i++) {
            double a = l.rng.nextFloat() * Math.PI * 2;
            float r = 2.5f + l.rng.nextFloat() * (Math.min(ROOM, s.radius) - 2.5f);
            float x = s.x + (float) Math.cos(a) * r, z = s.z + (float) Math.sin(a) * r;
            if (open(s, map, stall, x, z, room)) {
                return new float[]{x, z};
            }
        }
        return null;
    }

    /** Before the door of one of the houses that stand. */
    private static float[] door(Life l) {
        List<Settlement.House> houses = l.village.houses;
        for (int i = 0; i < 8 && !houses.isEmpty(); i++) {
            Settlement.House h = houses.get(l.rng.nextInt(houses.size()));
            if (!h.ruined && h.burning <= 0f) {
                return door(l.village, h);
            }
        }
        return null;
    }

    private static float[] door(Settlement s, Settlement.House h) {
        float dx = s.x - h.x, dz = s.z - h.z, far = Math.max(0.1f, (float) Math.hypot(dx, dz));
        return new float[]{h.x + dx / far * 2.7f, h.z + dz / far * 2.7f};
    }

    private static final float[] TURNS = {0f, 0.5f, 1.0f, 1.5f, 2.1f};

    /** One step toward a point, round whatever is in the way; {x, z, whether it moved, the side tried first}. */
    private static boolean step(Life l, BattleMap map, boolean stall, float[] at, float tx, float tz, float step, int[] side) {
        float dx = tx - at[0], dz = tz - at[1], far = (float) Math.hypot(dx, dz);
        if (far < 0.02f || step <= 0f) {
            return false;
        }
        step = Math.min(step, far);
        dx /= far;
        dz /= far;
        boolean stuck = !open(l.village, map, stall, at[0], at[1], 0f);
        for (float turn : TURNS) {
            for (int k = 0; k < (turn == 0f ? 1 : 2); k++) {
                float a = turn * (k == 0 ? side[0] : -side[0]), c = (float) Math.cos(a), n = (float) Math.sin(a);
                float x = at[0] + (dx * c - dz * n) * step, z = at[1] + (dx * n + dz * c) * step;
                // Whoever finds himself inside something may walk out of it.
                if (stuck ? Unit.passable(map, x, z, false) : open(l.village, map, stall, x, z, 0f)) {
                    if (k == 1) {
                        side[0] = -side[0];
                    }
                    at[2] = x - at[0];
                    at[3] = z - at[1];
                    at[0] = x;
                    at[1] = z;
                    return true;
                }
            }
        }
        return false;
    }

    private final float[] at = new float[4];
    private final int[] side = new int[1];

    private void go(Life l, Child c, BattleMap map, boolean stall, float seconds, float speed) {
        c.speed += (speed - c.speed) * Math.min(1f, seconds * 7f);
        at[0] = c.x;
        at[1] = c.z;
        side[0] = c.side;
        c.moving = step(l, map, stall, at, c.tx, c.tz, c.speed * seconds, side);
        if (c.moving) {
            c.ran += Math.hypot(at[2], at[3]);
            if (at[2] * at[2] + at[3] * at[3] > 1e-7f) {
                c.facing = Unit.direction(at[2], at[3]);
            }
            c.x = at[0];
            c.z = at[1];
            c.side = side[0];
        }
        c.running = c.moving && c.speed > 2.2f;
    }

    // ------------------------------------------------------------- children

    private void play(Life l, BattleMap map, float seconds, boolean stall, Warband friend) {
        if (l.children.isEmpty()) {
            return;
        }
        if (l.in) {
            // Called in: each to the nearest door, at a run, and gone.
            l.on = false;
            l.left = 0f;
            for (Child c : l.children) {
                Settlement.House best = null;
                float near = Float.MAX_VALUE;
                for (Settlement.House h : l.village.houses) {
                    float d = (float) Math.hypot(h.x - c.x, h.z - c.z);
                    if (!h.ruined && h.burning <= 0f && d < near) {
                        near = d;
                        best = h;
                    }
                }
                if (best != null) {
                    float[] d = door(l.village, best);
                    c.tx = d[0];
                    c.tz = d[1];
                }
                if (c.seen > 0f) {
                    go(l, c, map, stall, seconds, RUN);
                }
                if (!c.moving || Math.hypot(c.tx - c.x, c.tz - c.z) < 0.6) {
                    c.seen = Math.max(0f, c.seen - seconds * 2f);
                }
            }
            return;
        }
        for (Child c : l.children) {
            c.seen = Math.min(1f, c.seen + seconds * 1.5f);
        }
        l.left -= seconds;
        if (friend != null && l.game != Game.WATCH) {
            // Soldiers of their own: the game can wait.
            l.game = Game.WATCH;
            l.on = false;
            l.left = 14f;
            stand(l, map, stall, friend.captain.x, friend.captain.z);
        } else if (l.left <= 0f) {
            choose(l, map, stall);
        }
        if (!l.on) {
            boolean there = true;
            for (Child c : l.children) {
                double d = Math.hypot(c.tx - c.x, c.tz - c.z);
                if (d > 0.12) {
                    go(l, c, map, stall, seconds, d > 5 ? RUN * 0.85f : WALK);
                } else {
                    c.moving = c.running = false;
                }
                there &= d < 0.4;
            }
            l.call += seconds;
            if (there || l.call > 9f) {
                l.on = true;
                l.call = 0f;
            }
            return;
        }
        switch (l.game) {
            case TAG:
                tag(l, map, stall, seconds);
                break;
            case RING: {
                l.turn += seconds * 0.95f * l.spin;
                l.grace -= seconds;
                if (l.grace <= 0f) {
                    l.grace = 5f + l.rng.nextFloat() * 4f;
                    l.spin = -l.spin;
                }
                int n = l.children.size();
                for (int i = 0; i < n; i++) {
                    Child c = l.children.get(i);
                    double a = l.turn + i * Math.PI * 2 / n;
                    float r = ringOf(n), x = l.x + (float) Math.cos(a) * r, z = l.z + (float) Math.sin(a) * r;
                    // Up to his place in it, if he was late; then with it.
                    float dx = x - c.x, dz = z - c.z, d = (float) Math.hypot(dx, dz), v = Math.min(d, 3.2f * seconds);
                    if (d > 1e-4f) {
                        c.x += dx / d * v;
                        c.z += dz / d * v;
                    }
                    c.ran += v;
                    c.moving = true;
                    c.running = false;
                    c.facing = Unit.direction(l.x - c.x, l.z - c.z);
                }
                break;
            }
            default:
                for (Child c : l.children) {
                    c.moving = c.running = false;
                    if (l.game == Game.WATCH && friend != null) {
                        c.facing = Unit.direction(friend.captain.x - c.x, friend.captain.z - c.z);
                    } else if (l.game != Game.WATCH) {
                        c.facing = Unit.direction(l.x - c.x, l.z - c.z);
                    }
                }
                break;
        }
    }

    static float ringOf(int n) {
        return 0.55f + 0.24f * n;
    }

    private void choose(Life l, BattleMap map, boolean stall) {
        int n = l.children.size();
        Game was = l.game;
        for (int i = 0; i < 8; i++) {
            Game g = Game.values()[l.rng.nextInt(5)];
            if (g != was && (g != Game.RING || n >= 3) && (g != Game.TAG || n >= 2) && (g != Game.HENS || !l.birds.isEmpty())) {
                l.game = g;
                break;
            }
        }
        l.on = false;
        l.call = 0f;
        l.left = 18f + l.rng.nextFloat() * 22f;
        l.grace = 4f;
        float[] p = spot(l, map, stall, l.game == Game.RING ? ringOf(n) + 0.3f : 1.6f);
        if (p == null) {
            l.game = Game.WATCH;
            p = new float[]{l.village.x + 3f, l.village.z + 3f};
        }
        l.x = p[0];
        l.z = p[1];
        l.it = l.rng.nextInt(n);
        l.turn = 0f;
        if (l.game == Game.WATCH) {
            stand(l, map, stall, l.village.x, l.village.z);
            return;
        }
        for (int i = 0; i < n; i++) {
            Child c = l.children.get(i);
            float r = l.game == Game.RING ? ringOf(n) : l.game == Game.BONES ? i < 3 ? 0.75f : 1.5f : l.game == Game.HENS ? i == 0 ? 0.1f : 1.7f : 1.6f;
            double a = i * Math.PI * 2 / n + (l.game == Game.RING ? 0 : 0.4);
            c.tx = l.x + (float) Math.cos(a) * r;
            c.tz = l.z + (float) Math.sin(a) * r;
        }
    }

    /** Standing about, side by side, on the way to where there is something to look at. */
    private void stand(Life l, BattleMap map, boolean stall, float towardX, float towardZ) {
        for (Child c : l.children) {
            c.tx = c.x;
            c.tz = c.z;
            for (int k = 0; k < 6; k++) {
                float x = c.x + (l.rng.nextFloat() - 0.5f) * 4f, z = c.z + (l.rng.nextFloat() - 0.5f) * 4f;
                if (open(l.village, map, stall, x, z, 0.2f)) {
                    c.tx = x;
                    c.tz = z;
                    break;
                }
            }
        }
    }

    /** One is it and after the nearest; the others keep out of his reach, and not too far out of the square. */
    private void tag(Life l, BattleMap map, boolean stall, float seconds) {
        l.it = Math.min(l.it, l.children.size() - 1);
        Child it = l.children.get(l.it);
        l.grace = Math.max(0f, l.grace - seconds);
        Child prey = null;
        float near = Float.MAX_VALUE;
        for (Child c : l.children) {
            float d = (float) Math.hypot(c.x - it.x, c.z - it.z);
            if (c != it && d < near) {
                near = d;
                prey = c;
            }
        }
        if (prey != null && l.grace <= 0f) {
            it.tx = prey.x;
            it.tz = prey.z;
            go(l, it, map, stall, seconds, RUN * 1.06f);
            if (near < 0.75f) {
                l.it = l.children.indexOf(prey);
                l.grace = 1.3f;
            }
        } else {
            // He counts while they run.
            it.moving = it.running = false;
            it.speed = 0f;
        }
        for (int i = 0; i < l.children.size(); i++) {
            Child c = l.children.get(i);
            if (c == it) {
                continue;
            }
            float dx = c.x - it.x, dz = c.z - it.z, d = Math.max(0.05f, (float) Math.hypot(dx, dz));
            if (d < 4.2f || c.running && d < 5.5f) {
                // Away, bending round to stay on the green, and each a little his own way.
                float out = (float) Math.hypot(c.x - l.x, c.z - l.z), home = Math.max(0f, out - 4f) * 0.45f;
                float wx = dx / d + (l.x - c.x) / Math.max(1f, out) * home - dz / d * 0.35f * c.side;
                float wz = dz / d + (l.z - c.z) / Math.max(1f, out) * home + dx / d * 0.35f * c.side;
                float w = Math.max(0.05f, (float) Math.hypot(wx, wz));
                c.tx = c.x + wx / w * 2f;
                c.tz = c.z + wz / w * 2f;
                go(l, c, map, stall, seconds, RUN * (0.90f + 0.02f * (c.look % 5)));
            } else {
                c.moving = c.running = false;
                c.speed = 0f;
                c.facing = Unit.direction(it.x - c.x, it.z - c.z);
            }
        }
    }

    // ------------------------------------------------------- birds and pigs

    private void yardBirds(Life l, BattleMap map, float seconds, boolean stall, boolean roost, boolean trouble, Dogs dogs) {
        l.cluck -= seconds * (roost ? 0f : 1f);
        Bird goose = null;
        for (Bird b : l.birds) {
            b.seen = roost ? Math.max(0f, b.seen - seconds * 0.7f) : Math.min(1f, b.seen + seconds * 0.7f);
            if (b.seen <= 0f) {
                b.fright = 0f;
                continue;
            }
            boolean isGoose = b.kind == Animals.Poultry.GOOSE;
            float scare = 1.5f, fromX = 0f, fromZ = 0f;
            boolean flee = false;
            for (Child c : l.children) {
                float d = (float) Math.hypot(c.x - b.x, c.z - b.z);
                if (c.seen > 0.5f && c.running && d < scare) {
                    scare = d;
                    fromX = c.x;
                    fromZ = c.z;
                    flee = true;
                }
            }
            if (dogs != null) {
                for (Dogs.Dog d : dogs.all()) {
                    float far = (float) Math.hypot(d.x - b.x, d.z - b.z);
                    if (d.moving && far < scare) {
                        scare = far;
                        fromX = d.x;
                        fromZ = d.z;
                        flee = true;
                    }
                }
            }
            if (flee && b.fright <= 0f) {
                b.fright = 0.7f + l.rng.nextFloat() * 0.6f;
                float dx = b.x - fromX, dz = b.z - fromZ, d = Math.max(0.05f, (float) Math.hypot(dx, dz));
                double a = Math.atan2(dz, dx) + (l.rng.nextFloat() - 0.5f) * 1.2f;
                b.tx = b.x + (float) Math.cos(a) * 4f;
                b.tz = b.z + (float) Math.sin(a) * 4f;
                b.wait = 0f;
                if (l.cluck <= 1.5f || d < 0.5f && l.cluck < 3f) {
                    calls.add(new float[]{isGoose ? HONK : CLUCK, b.x, b.z, 1f});
                    l.cluck = 4f + l.rng.nextFloat() * 4f;
                }
            }
            b.fright = Math.max(0f, b.fright - seconds);
            boolean fed = l.game == Game.HENS && l.on && !isGoose;
            if (b.fright <= 0f && !b.moving) {
                b.wait -= seconds;
                if (b.wait <= 0f) {
                    b.wait = 1.5f + l.rng.nextFloat() * (isGoose ? 6f : 3.5f);
                    b.pecks = l.rng.nextFloat() < (fed ? 0.95f : isGoose ? 0.5f : 0.7f);
                    if (fed) {
                        double a = l.rng.nextFloat() * Math.PI * 2;
                        float r = 0.8f + l.rng.nextFloat() * 1.0f;
                        b.tx = l.x + (float) Math.cos(a) * r;
                        b.tz = l.z + (float) Math.sin(a) * r;
                    } else if (isGoose && goose != null) {
                        // In a string after the first of them.
                        b.tx = goose.tx - 0.9f + l.rng.nextFloat() * 1.8f;
                        b.tz = goose.tz - 0.9f + l.rng.nextFloat() * 1.8f;
                    } else {
                        wander(l, b, map, stall);
                    }
                }
            }
            if (isGoose && goose == null) {
                goose = b;
            }
            float speed = b.fright > 0f ? HEN_FLEES : fed && Math.hypot(b.tx - b.x, b.tz - b.z) > 2.5 ? 1.7f : isGoose ? 0.75f : HEN;
            at[0] = b.x;
            at[1] = b.z;
            side[0] = b.side;
            boolean goes = Math.hypot(b.tx - b.x, b.tz - b.z) > 0.12
                    && step(l, map, stall, at, b.tx, b.tz, speed * seconds, side);
            if (goes) {
                b.walked += Math.hypot(at[2], at[3]);
                b.facing = Unit.direction(at[2], at[3]);
                b.x = at[0];
                b.z = at[1];
                b.side = side[0];
            } else if (b.moving) {
                b.tx = b.x;
                b.tz = b.z;
            }
            b.moving = goes;
        }
        if (l.cluck <= 0f && !l.birds.isEmpty() && !trouble) {
            l.cluck = 5f + l.rng.nextFloat() * 11f;
            Bird b = l.birds.get(l.rng.nextInt(l.birds.size()));
            if (!l.pigs.isEmpty() && l.rng.nextInt(4) == 0) {
                Pig p = l.pigs.get(0);
                calls.add(new float[]{GRUNT, p.x, p.z, 0.8f});
            } else {
                calls.add(new float[]{b.kind == Animals.Poultry.GOOSE ? HONK : CLUCK, b.x, b.z, 0.6f});
            }
        }
    }

    private void wander(Life l, Bird b, BattleMap map, boolean stall) {
        for (int i = 0; i < 6; i++) {
            double a = l.rng.nextFloat() * Math.PI * 2;
            float r = 0.6f + l.rng.nextFloat() * 2.6f, x = b.x + (float) Math.cos(a) * r, z = b.z + (float) Math.sin(a) * r;
            if (Math.hypot(x - l.village.x, z - l.village.z) < Math.min(ROOM + 2f, l.village.radius + 2f)
                    && open(l.village, map, stall, x, z, 0.2f)) {
                b.tx = x;
                b.tz = z;
                return;
            }
        }
        b.tx = l.village.x + (b.x - l.village.x) * 0.7f;
        b.tz = l.village.z + (b.z - l.village.z) * 0.7f;
    }

    private void root(Life l, Pig p, BattleMap map, float seconds, boolean stall, boolean rest) {
        p.rests = rest;
        if (!p.moving) {
            p.wait -= seconds;
            if (p.wait <= 0f && !rest) {
                p.wait = 6f + l.rng.nextFloat() * 14f;
                float[] to = spot(l, map, stall, 0.8f);
                if (to != null) {
                    float dx = to[0] - p.x, dz = to[1] - p.z, d = Math.max(0.1f, (float) Math.hypot(dx, dz)), go = Math.min(d, 4f);
                    p.tx = p.x + dx / d * go;
                    p.tz = p.z + dz / d * go;
                }
            }
        }
        at[0] = p.x;
        at[1] = p.z;
        side[0] = p.side;
        boolean goes = !rest && Math.hypot(p.tx - p.x, p.tz - p.z) > 0.2 && step(l, map, stall, at, p.tx, p.tz, PIG * seconds, side);
        if (goes) {
            p.walked += Math.hypot(at[2], at[3]);
            p.facing = Unit.direction(at[2], at[3]);
            p.x = at[0];
            p.z = at[1];
            p.side = side[0];
        } else if (p.moving) {
            p.tx = p.x;
            p.tz = p.z;
        }
        p.moving = goes;
    }
}
