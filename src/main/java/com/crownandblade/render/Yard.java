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
 * ring, over knucklebones or feeding the hens, and in winter at snowballs, a
 * snowman or a slide; hens and a cock, geese where there is water, a pig or
 * two.
 *
 * Scenery, like the crowd at the stalls: nobody the village counts, and
 * nothing in the world knows of them or can touch them. When the alarm is
 * raised, strangers under arms come near, night falls or it pours, the
 * children are called in and are not seen again until it is over.
 */
final class Yard {

    enum Game { TAG, RING, BONES, HENS, WATCH,
        /** Only where snow lies: throwing it, building with it, and a strip of ice to slide on. */
        SNOWBALLS, SNOWMAN, SLIDE }

    /** What a child is about besides walking and standing. */
    enum Act { NONE, THROW, GLIDE, PUSH }

    /** A snowball in the air, from one point to another. */
    static final class Ball {
        float x0, y0, z0, x1, z1, at, takes;
        Child whom;
        float x, z, up;
    }

    /** What the children have built, and how far they have got: balls 0..2, and 3 once he has a face. */
    static final class Snowman {
        float x, z;
        int done, look;
        /** The ball being rolled up to him: where, and how far on its way, 0..1; below 0 none. */
        float bx, bz, rolled = -1f, fromX, fromZ;
        float dressing;
    }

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
        Act act = Act.NONE;
        /** Seconds into it; until the next; whether the ball has left his hand; his turn on the slide. */
        float at, rest;
        boolean thrown;
        int leg;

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
        final List<Ball> balls = new ArrayList<>();
        /** Null while there is none. */
        Snowman man;
        /** The slide: from where to where, and how smooth it is by now, 0..1; null while there is none. */
        float[] ice;
        float polish, snow;
        /** Whether there was snow enough to play with already. */
        boolean saidSnow;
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
    /** Where snowballs have burst since the last call: {x, z, how high}. */
    private final List<float[]> hits = new ArrayList<>();

    List<float[]> drainHits() {
        if (hits.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<float[]> out = new ArrayList<>(hits);
        hits.clear();
        return out;
    }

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
        l.snow = snow;
        winter(l, seconds);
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
        if (!Unit.passable(map, x, z, false) || Math.hypot(x - s.x, z - s.z) < 1.45f + room) {
            return false;
        }
        if (stall && Math.abs(x - (s.x - 4.4f)) < 1.6f + room && Math.abs(z - (s.z + 0.6f)) < 1.75f + room) {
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
                c.act = Act.NONE;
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
        if (l.snow >= SNOWY && !l.saidSnow) {
            // Snow! Whatever it was they were at can wait.
            l.left = Math.min(l.left, 1.5f);
        }
        l.saidSnow = l.snow >= SNOWY;
        if (friend != null && l.game != Game.WATCH) {
            // Soldiers of their own: the game can wait.
            l.game = Game.WATCH;
            l.on = false;
            l.left = 14f;
            for (Child c : l.children) {
                c.act = Act.NONE;
            }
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
            case SNOWBALLS:
                snowballs(l, map, stall, seconds);
                break;
            case SNOWMAN:
                build(l, map, stall, seconds);
                break;
            case SLIDE:
                slide(l, map, stall, seconds);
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

    // ------------------------------------------------------------ in the snow

    /** Snow enough to play with; and below what there is left of it their snowman and the slide are gone. */
    private static final float SNOWY = 0.45f, THAWED = 0.12f;
    /** Seconds of a throw, and when in it the ball leaves the hand; how fast it flies; how fast a ball is rolled, and from how far. */
    static final float THROWS = 1.45f;
    private static final float LETS_GO = 0.69f, FLIES = 8.5f, ROLLS = 0.75f, ROLL_FROM = 4.6f;
    static final float SLIDE = 5.2f;
    private static final float RUN_UP = 2.4f;

    /** What goes on whatever the game: balls in the air, and the thaw. */
    private void winter(Life l, float seconds) {
        for (Iterator<Ball> i = l.balls.iterator(); i.hasNext(); ) {
            Ball b = i.next();
            b.at += seconds / b.takes;
            float u = Math.min(1f, b.at);
            b.x = b.x0 + (b.x1 - b.x0) * u;
            b.z = b.z0 + (b.z1 - b.z0) * u;
            // From above the shoulder to the chest, over a low arch.
            b.up = b.y0 + (0.55f - b.y0) * u + 1.1f * b.takes * u * (1f - u);
            if (b.at >= 1f) {
                boolean struck = b.whom != null && Math.hypot(b.whom.x - b.x, b.whom.z - b.z) < 0.55;
                hits.add(new float[]{b.x, b.z, struck ? 0.55f : 0.05f});
                i.remove();
            }
        }
        if (l.snow < THAWED) {
            l.man = null;
            l.ice = null;
        }
        if (l.game != Game.SLIDE) {
            // Snow drifts over it again.
            l.polish = Math.max(0f, l.polish - seconds / 60f);
        }
    }

    private static void still(Child c) {
        c.moving = c.running = false;
        c.speed = 0f;
    }

    private void snowballs(Life l, BattleMap map, boolean stall, float seconds) {
        int n = l.children.size();
        for (int i = 0; i < n; i++) {
            Child c = l.children.get(i);
            // The one across, or whoever is nearest of the other side.
            Child foe = null;
            float near = 9f;
            for (int k = 0; k < n; k++) {
                Child o = l.children.get(k);
                float d = (float) Math.hypot(o.x - c.x, o.z - c.z);
                if ((k & 1) != (i & 1) && d < near) {
                    near = d;
                    foe = o;
                }
            }
            if (foe == null) {
                still(c);
                continue;
            }
            if (c.act == Act.THROW) {
                still(c);
                c.facing = Unit.direction(foe.x - c.x, foe.z - c.z);
                c.at += seconds;
                if (!c.thrown && c.at >= THROWS * LETS_GO) {
                    c.thrown = true;
                    Ball b = new Ball();
                    float dx = foe.x - c.x, dz = foe.z - c.z, d = Math.max(0.3f, (float) Math.hypot(dx, dz));
                    boolean wide = l.rng.nextInt(3) == 0;
                    b.x0 = c.x + dx / d * 0.25f;
                    b.z0 = c.z + dz / d * 0.25f;
                    b.y0 = 0.95f * c.size;
                    b.x1 = foe.x + (wide ? dx / d * 1.2f + (l.rng.nextFloat() - 0.5f) * 1.4f : -dx / d * 0.12f);
                    b.z1 = foe.z + (wide ? dz / d * 1.2f + (l.rng.nextFloat() - 0.5f) * 1.4f : -dz / d * 0.12f);
                    b.x = b.x0;
                    b.z = b.z0;
                    b.up = b.y0;
                    b.takes = Math.max(0.18f, d / FLIES);
                    b.whom = wide ? null : foe;
                    l.balls.add(b);
                }
                if (c.at >= THROWS) {
                    c.act = Act.NONE;
                    c.rest = 0.5f + 1.6f * l.rng.nextFloat();
                    dodge(l, c, foe, map, stall);
                }
                continue;
            }
            c.rest -= seconds;
            if (Math.hypot(c.tx - c.x, c.tz - c.z) > 0.15 && c.rest > -2f) {
                go(l, c, map, stall, seconds, RUN * 0.9f);
            } else {
                still(c);
                c.facing = Unit.direction(foe.x - c.x, foe.z - c.z);
                if (c.rest <= 0f && near < 6.5f) {
                    c.act = Act.THROW;
                    c.at = 0f;
                    c.thrown = false;
                } else if (c.rest <= 0f) {
                    dodge(l, c, foe, map, stall);
                    c.rest = 0.8f;
                }
            }
        }
    }

    /** Somewhere else to stand, some three or four paces from the other, not too far from the middle of the game. */
    private static void dodge(Life l, Child c, Child foe, BattleMap map, boolean stall) {
        for (int k = 0; k < 8; k++) {
            double a = Math.atan2(c.z - foe.z, c.x - foe.x) + (l.rng.nextFloat() - 0.5f) * 1.8f;
            float r = 2.8f + 1.8f * l.rng.nextFloat(), x = foe.x + (float) Math.cos(a) * r, z = foe.z + (float) Math.sin(a) * r;
            if (Math.hypot(x - l.x, z - l.z) < 5.5 && open(l.village, map, stall, x, z, 0.2f)) {
                c.tx = x;
                c.tz = z;
                return;
            }
        }
        c.tx = l.x + (l.rng.nextFloat() - 0.5f) * 2f;
        c.tz = l.z + (l.rng.nextFloat() - 0.5f) * 2f;
    }

    /** One or two roll the balls up, the others look on and lend a hand; at the last he gets a face and a hat. */
    private void build(Life l, BattleMap map, boolean stall, float seconds) {
        Snowman m = l.man;
        if (m == null) {
            l.left = 0f;
            return;
        }
        int n = l.children.size(), roller = m.done % n;
        if (m.done >= 3) {
            // Done: a while round him, hand in hand if there are enough of them.
            l.left = Math.min(l.left, 6f);
        } else if (m.rolled < 0f) {
            // A run of clean snow to roll it over.
            m.rolled = 0f;
            m.fromX = m.x;
            m.fromZ = m.z;
            for (int k = 0; k < 16; k++) {
                double a = l.rng.nextFloat() * Math.PI * 2;
                float x = m.x + (float) Math.cos(a) * ROLL_FROM, z = m.z + (float) Math.sin(a) * ROLL_FROM;
                float hx = (x + m.x) / 2, hz = (z + m.z) / 2;
                if (open(l.village, map, stall, x, z, 0.5f) && open(l.village, map, stall, hx, hz, 0.4f)) {
                    m.fromX = x;
                    m.fromZ = z;
                    break;
                }
            }
            m.bx = m.fromX;
            m.bz = m.fromZ;
        }
        for (int i = 0; i < n; i++) {
            Child c = l.children.get(i);
            c.act = Act.NONE;
            if (m.done < 3 && i == roller) {
                if (m.done == 2 && m.rolled >= 1f) {
                    // Eyes, a nose, a scarf.
                    float[] by = beside(m, i, n, 0.62f);
                    c.tx = by[0];
                    c.tz = by[1];
                    if (Math.hypot(c.tx - c.x, c.tz - c.z) > 0.15 && m.dressing <= 0f) {
                        go(l, c, map, stall, seconds, WALK);
                        l.call += seconds;
                        if (l.call > 5f) {
                            m.dressing = 0.01f;
                        }
                    } else {
                        still(c);
                        c.facing = Unit.direction(m.x - c.x, m.z - c.z);
                        m.dressing += seconds;
                        if (m.dressing > 4f) {
                            m.done = 3;
                            m.rolled = -1f;
                        }
                    }
                    continue;
                }
                float dx = m.x - m.fromX, dz = m.z - m.fromZ, far = Math.max(0.1f, (float) Math.hypot(dx, dz));
                float behind = 0.34f + 0.18f * m.rolled;
                c.tx = m.bx - dx / far * behind;
                c.tz = m.bz - dz / far * behind;
                float gap = (float) Math.hypot(c.tx - c.x, c.tz - c.z);
                if (m.rolled <= 0f && gap > 0.2f) {
                    go(l, c, map, stall, seconds, gap > 3f ? RUN * 0.8f : WALK);
                    l.call += seconds;
                    if (l.call < 8f) {
                        continue;
                    }
                }
                l.call = 0f;
                m.rolled = Math.min(1f, m.rolled + seconds * ROLLS / far);
                m.bx = m.fromX + dx * m.rolled;
                m.bz = m.fromZ + dz * m.rolled;
                float was = c.ran;
                c.x = m.bx - dx / far * behind;
                c.z = m.bz - dz / far * behind;
                c.ran = was + seconds * ROLLS;
                c.facing = Unit.direction(dx, dz);
                c.moving = true;
                c.running = false;
                c.act = Act.PUSH;
                if (m.rolled >= 1f) {
                    if (m.done < 2) {
                        m.done++;
                        m.rolled = -1f;
                    } else {
                        m.dressing = 0f;
                    }
                }
                continue;
            }
            float[] by = beside(m, i, n, m.done >= 3 ? 1.5f : 1.35f);
            c.tx = by[0];
            c.tz = by[1];
            if (Math.hypot(c.tx - c.x, c.tz - c.z) > 0.25) {
                go(l, c, map, stall, seconds, WALK);
            } else {
                still(c);
                c.facing = Unit.direction((m.rolled >= 0f && m.rolled < 1f ? m.bx : m.x) - c.x, (m.rolled >= 0f && m.rolled < 1f ? m.bz : m.z) - c.z);
            }
        }
    }

    private final float[] place = new float[2];

    private float[] beside(Snowman m, int i, int n, float r) {
        double a = i * Math.PI * 2 / n + 0.9;
        place[0] = m.x + (float) Math.cos(a) * r;
        place[1] = m.z + (float) Math.sin(a) * r;
        return place;
    }

    /** One after another: a run up, down the ice with arms out, and back round to the end of the line. */
    private void slide(Life l, BattleMap map, boolean stall, float seconds) {
        if (l.ice == null) {
            l.left = 0f;
            return;
        }
        float ux = (l.ice[2] - l.ice[0]) / SLIDE, uz = (l.ice[3] - l.ice[1]) / SLIDE;
        l.polish = Math.min(1f, l.polish + seconds / 14f);
        l.grace -= seconds;
        int n = l.children.size(), waiting = 0;
        for (Child c : l.children) {
            c.act = Act.NONE;
            switch (c.leg) {
                case 1: {
                    // Running up to it.
                    c.tx = l.ice[0];
                    c.tz = l.ice[1];
                    go(l, c, map, stall, seconds, RUN);
                    c.at += seconds;
                    if (Math.hypot(c.tx - c.x, c.tz - c.z) < 0.15 || c.at > 3f) {
                        c.leg = 2;
                        c.at = 0f;
                    }
                    break;
                }
                case 2: {
                    // It carries him well, and then it does not.
                    float far = c.at, v = RUN * (1f - 0.72f * far / SLIDE);
                    c.at = Math.min(SLIDE, far + v * seconds);
                    c.x = l.ice[0] + ux * c.at;
                    c.z = l.ice[1] + uz * c.at;
                    c.facing = Unit.direction(ux, uz);
                    c.moving = true;
                    c.running = false;
                    c.act = Act.GLIDE;
                    if (c.at >= SLIDE) {
                        c.leg = 3;
                        c.at = 0f;
                        c.speed = 1f;
                    }
                    break;
                }
                case 3: {
                    // Back along the side of it.
                    c.tx = l.ice[0] - ux * (RUN_UP - 0.5f) - uz * 1.3f;
                    c.tz = l.ice[1] - uz * (RUN_UP - 0.5f) + ux * 1.3f;
                    if (Math.abs((c.x - l.ice[0]) * -uz + (c.z - l.ice[1]) * ux) < 0.9f && (c.x - l.ice[0]) * ux + (c.z - l.ice[1]) * uz > 1f) {
                        c.tx = c.x - uz * 1.2f - ux * 0.4f;
                        c.tz = c.z + ux * 1.2f - uz * 0.4f;
                    }
                    go(l, c, map, stall, seconds, WALK * 1.1f);
                    c.at += seconds;
                    if (Math.hypot(l.ice[0] - ux * (RUN_UP - 0.5f) - uz * 1.3f - c.x, l.ice[1] - uz * (RUN_UP - 0.5f) + ux * 1.3f - c.z) < 0.4 || c.at > 12f) {
                        c.leg = 0;
                        c.at = 0f;
                    }
                    break;
                }
                default: {
                    // In the line, longest there first.
                    int before = 0;
                    c.at += seconds;
                    for (Child o : l.children) {
                        before += o != c && o.leg == 0 && (o.at > c.at || o.at == c.at && o.look < c.look) ? 1 : 0;
                    }
                    c.tx = l.ice[0] - ux * (RUN_UP + 0.55f * before) - uz * 0.12f * (before & 1);
                    c.tz = l.ice[1] - uz * (RUN_UP + 0.55f * before) + ux * 0.12f * (before & 1);
                    boolean there = Math.hypot(c.tx - c.x, c.tz - c.z) < 0.3;
                    if (there) {
                        still(c);
                        c.facing = Unit.direction(ux, uz);
                    } else {
                        go(l, c, map, stall, seconds, WALK);
                    }
                    if (before == 0 && l.grace <= 0f && (there || c.at > 9f)) {
                        c.leg = 1;
                        c.at = 0f;
                        l.grace = Math.max(1.7f, 5.5f / n);
                    }
                    waiting++;
                    break;
                }
            }
        }
        if (l.left < 4f && waiting < n) {
            // Nobody is stopped on the ice.
            boolean on = false;
            for (Child c : l.children) {
                on |= c.leg == 2;
            }
            l.left = on ? Math.max(l.left, 0.5f) : l.left;
        }
    }

    /** Ground for a slide: open all along, and nearly level. */
    private static float[] strip(Life l, BattleMap map, boolean stall) {
        for (int k = 0; k < 14; k++) {
            float[] p = spot(l, map, stall, 0.5f);
            if (p == null) {
                return null;
            }
            double a = l.rng.nextFloat() * Math.PI * 2;
            float ux = (float) Math.cos(a), uz = (float) Math.sin(a), low = 1e9f, high = -1e9f;
            boolean clear = true;
            for (float q = -RUN_UP - 0.6f; q <= SLIDE + 0.6f && clear; q += 0.6f) {
                float x = p[0] + ux * q, z = p[1] + uz * q;
                clear = open(l.village, map, stall, x, z, 0.45f) && (l.man == null || Math.hypot(l.man.x - x, l.man.z - z) > 1.5);
                if (clear && q >= 0f) {
                    float y = map.elevationAt(x, z);
                    low = Math.min(low, y);
                    high = Math.max(high, y);
                }
            }
            if (clear && high - low < 0.7f) {
                return new float[]{p[0], p[1], p[0] + ux * SLIDE, p[1] + uz * SLIDE};
            }
        }
        return null;
    }

    /** A game for the snow, or false for one of the others. */
    private static boolean snowy(Life l, BattleMap map, boolean stall, Game was) {
        int n = l.children.size();
        if (l.snow < SNOWY || l.rng.nextInt(8) == 0) {
            return false;
        }
        int first = l.rng.nextInt(3);
        for (int k = 0; k < 3; k++) {
            Game g = Game.values()[Game.SNOWBALLS.ordinal() + (first + k) % 3];
            if (g == was) {
                continue;
            }
            if (g == Game.SNOWMAN && (l.man == null || l.man.done < 3)) {
                if (l.man == null) {
                    float[] p = spot(l, map, stall, 1.6f);
                    if (p == null) {
                        continue;
                    }
                    l.man = new Snowman();
                    l.man.x = p[0];
                    l.man.z = p[1];
                    l.man.look = l.rng.nextInt(com.crownandblade.render.bake.Structures.SNOW_LOOKS);
                }
                l.game = g;
                l.left = 60f;
                l.x = l.man.x;
                l.z = l.man.z;
                return true;
            }
            if (g == Game.SLIDE) {
                l.ice = l.ice != null && l.polish > 0f ? l.ice : strip(l, map, stall);
                if (l.ice == null) {
                    continue;
                }
                l.game = g;
                l.left = 35f + 15f * l.rng.nextFloat();
                l.x = l.ice[0];
                l.z = l.ice[1];
                return true;
            }
            if (g == Game.SNOWBALLS && n >= 2) {
                float[] p = spot(l, map, stall, 1.6f);
                if (p == null) {
                    continue;
                }
                l.game = g;
                l.left = 25f + 15f * l.rng.nextFloat();
                l.x = p[0];
                l.z = p[1];
                return true;
            }
        }
        return false;
    }

    private void choose(Life l, BattleMap map, boolean stall) {
        int n = l.children.size();
        Game was = l.game;
        for (Child c : l.children) {
            c.act = Act.NONE;
            c.at = 0f;
            c.rest = l.rng.nextFloat() * 1.5f;
            c.leg = 0;
        }
        l.on = false;
        l.call = 0f;
        l.grace = 0f;
        l.it = 0;
        if (snowy(l, map, stall, was)) {
            for (int i = 0; i < n; i++) {
                Child c = l.children.get(i);
                // Two sides across from each other; or merely to where it is.
                double a = l.game == Game.SNOWBALLS ? (i & 1) * Math.PI + ((i >> 1) - 0.5) * 0.8 : i * Math.PI * 2 / n;
                float r = l.game == Game.SNOWBALLS ? 1.9f : l.game == Game.SLIDE ? 0f : 1.4f;
                c.tx = l.x + (float) Math.cos(a) * r;
                c.tz = l.z + (float) Math.sin(a) * r;
                if (l.game == Game.SLIDE) {
                    float ux = (l.ice[2] - l.ice[0]) / SLIDE, uz = (l.ice[3] - l.ice[1]) / SLIDE;
                    c.tx = l.ice[0] - ux * (RUN_UP + 0.55f * i);
                    c.tz = l.ice[1] - uz * (RUN_UP + 0.55f * i);
                    c.at = 0.1f * (n - i);
                }
            }
            return;
        }
        if (was.ordinal() >= Game.SNOWBALLS.ordinal()) {
            l.game = Game.WATCH;
        }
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
