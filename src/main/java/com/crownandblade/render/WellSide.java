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
 * Life at a village's well: by day a woman comes from one of the houses
 * with two pails on a yoke, winds the bucket down and up again, fills the
 * pails and carries them home. Only for show.
 */
final class WellSide {

    enum Doing { COMING, LOWERING, RAISING, POURING, LEAVING }

    /** How large the well is drawn, so that its crank is at the height of her waist. */
    static final float SIZE = 1.2f;
    /** Where she stands to the crank, from the middle of the well. */
    static final float AT_X, AT_Z;
    /** Turns of the crank from the top to the water, and turns a second on the way down and up. */
    private static final float DEEP = 4f, DOWN = 0.95f, UP = 0.60f;
    private static final float PACE = 1.35f, POURS = 1.7f, FADE = 1.2f;

    static {
        double[] at = com.crownandblade.render.bake.Structures.wellSide(SIZE, WorldSprites.FIGURE_SCALE);
        AT_X = (float) at[0];
        AT_Z = (float) at[1];
    }

    static final class Carrier {
        float x, z, turned = -1f, walked, seen, poured;
        int facing, look;
        Doing doing = Doing.COMING;
        boolean walking;
        final Course course = new Course();
        private final List<float[]> way = new ArrayList<>();
    }

    static final class Well {
        /** Turns the crank has let out; and whether the bucket has been to the water. */
        float turns;
        boolean full = true;
        Carrier who;
        private float next;
        private final Random rng;

        private Well(Settlement s) {
            rng = new Random(s.id * 7919L + 13);
            next = 2f + 9f * rng.nextFloat();
        }

        boolean winding() {
            return who != null && (who.doing == Doing.LOWERING || who.doing == Doing.RAISING);
        }
    }

    private final Map<Settlement, Well> wells = new IdentityHashMap<>();
    /** {x, z, kind}: 0 a turn of the windlass, 1 the bucket in the water, 2 the water poured out. */
    final List<float[]> noises = new ArrayList<>();

    /** @param quiet whether people have a mind to go for water: day, no alarm, no downpour */
    Well of(Settlement s, BattleMap map, float seconds, boolean quiet) {
        Well w = wells.computeIfAbsent(s, Well::new);
        Carrier c = w.who;
        if (c == null) {
            // Left half way, it runs back up to its rest.
            w.turns = Math.max(0f, w.turns - seconds * 1.5f);
            w.next -= quiet ? seconds : 0f;
            if (w.next <= 0f && w.turns <= 0f) {
                w.next = 14f + 22f * w.rng.nextFloat();
                w.who = come(s, map, w.rng);
            }
            return w;
        }
        c.walking = false;
        if (!quiet && c.doing != Doing.LEAVING) {
            leave(s, map, w);
        }
        float before = w.turns;
        switch (c.doing) {
            case COMING:
                c.seen = Math.min(1f, c.seen + seconds * FADE);
                walk(c, PACE * seconds);
                if (c.way.isEmpty()) {
                    c.facing = com.crownandblade.render.bake.Structures.WELL_FACES;
                    c.doing = Doing.LOWERING;
                    w.full = false;
                }
                break;
            case LOWERING:
                w.turns = Math.min(DEEP, w.turns + seconds * DOWN);
                if (w.turns >= DEEP) {
                    w.full = true;
                    c.doing = Doing.RAISING;
                    noises.add(new float[]{s.x, s.z, 1f});
                }
                break;
            case RAISING:
                // Heavier to lift than to let down, and heaviest at the start of each turn.
                w.turns = Math.max(0f, w.turns - seconds * UP * (1f + 0.25f * (float) Math.cos(2 * Math.PI * w.turns)));
                if (w.turns <= 0f) {
                    c.doing = Doing.POURING;
                }
                break;
            case POURING:
                boolean first = c.poured == 0f;
                c.poured += seconds;
                if (first && c.poured > 0f) {
                    noises.add(new float[]{c.x, c.z, 2f});
                }
                if (c.poured >= POURS) {
                    leave(s, map, w);
                }
                break;
            default:
                // Whoever has no way to a door left steps out of sight where she is.
                if (!c.way.isEmpty()) {
                    walk(c, PACE * (c.poured > 0f ? 0.85f : 1f) * seconds);
                } else {
                    c.seen -= seconds * FADE;
                    if (c.seen <= 0f) {
                        w.who = null;
                    }
                }
                break;
        }
        if (w.winding() && Math.floor(before * 2f) != Math.floor(w.turns * 2f)) {
            noises.add(new float[]{s.x, s.z, 0f});
        }
        return w;
    }

    private static void walk(Carrier c, float step) {
        float[] to = c.way.get(0);
        float dx = to[0] - c.x, dz = to[1] - c.z, far = (float) Math.hypot(dx, dz);
        if (far <= step) {
            c.x = to[0];
            c.z = to[1];
            c.way.remove(0);
            c.walked += far;
            c.walking = true;
            return;
        }
        c.x += dx / far * step;
        c.z += dz / far * step;
        c.walked += step;
        c.walking = step > 0f;
        c.facing = Unit.direction(dx, dz);
    }

    /** Two paces off the crank, clear of the well: she comes and goes by it. */
    private static float[] off(Settlement s) {
        float r = 3.0f / (float) Math.hypot(AT_X, AT_Z);
        return new float[]{s.x + AT_X * r, s.z + AT_Z * r};
    }

    private static Carrier come(Settlement s, BattleMap map, Random rng) {
        float[] off = off(s), door = door(s, map, rng, off);
        if (door == null || !Unit.passable(map, off[0], off[1], false) || !Unit.passable(map, s.x + AT_X, s.z + AT_Z, false)) {
            return null;
        }
        Carrier c = new Carrier();
        c.x = door[0];
        c.z = door[1];
        c.look = rng.nextInt(12);
        c.way.add(off);
        c.way.add(new float[]{s.x + AT_X, s.z + AT_Z});
        return c;
    }

    private static void leave(Settlement s, BattleMap map, Well w) {
        Carrier c = w.who;
        boolean there = c.doing != Doing.COMING;
        c.doing = Doing.LEAVING;
        c.way.clear();
        float[] off = off(s), from = there ? off : new float[]{c.x, c.z}, door = door(s, map, w.rng, from);
        if (there) {
            c.way.add(off);
        }
        if (door != null) {
            c.way.add(door);
        }
    }

    /** The doorstep of a house with a clear way to it, or null. */
    private static float[] door(Settlement s, BattleMap map, Random rng, float[] from) {
        int n = s.houses.size(), k = n == 0 ? 0 : rng.nextInt(n);
        for (int i = 0; i < n; i++) {
            Settlement.House h = s.houses.get((k + i) % n);
            float dx = s.x - h.x, dz = s.z - h.z, far = Math.max(0.1f, (float) Math.hypot(dx, dz));
            float x = h.x + dx / far * 2.9f, z = h.z + dz / far * 2.9f;
            if (!h.ruined && h.burning <= 0f && open(s, map, from[0], from[1], x, z)) {
                return new float[]{x, z};
            }
        }
        return null;
    }

    static boolean open(Settlement s, BattleMap map, float ax, float az, float bx, float bz) {
        int n = Math.max(2, (int) Math.ceil(Math.hypot(bx - ax, bz - az)));
        for (int k = 0; k <= n; k++) {
            float x = ax + (bx - ax) * k / n, z = az + (bz - az) * k / n;
            if (!Unit.passable(map, x, z, false) || Math.hypot(x - s.x, z - s.z) < 1.7
                    || Math.abs(x - (s.x + Bazaar.SQUARE_X)) < 1.7f && Math.abs(z - (s.z + Bazaar.SQUARE_Z)) < 2.0f) {
                return false;
            }
            for (Settlement.House h : s.houses) {
                if (Math.hypot(x - h.x, z - h.z) < 2.3) {
                    return false;
                }
            }
        }
        return true;
    }
}
