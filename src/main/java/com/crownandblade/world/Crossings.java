package com.crownandblade.world;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;

/**
 * Fords and bridges as places to fight over: where they are, where to stand
 * to hold one, who is holding it, and which one a march would use.
 *
 * A crossing is a {x, z, ...} array as the map gives it.
 */
public final class Crossings {

    /** A line held this close to a crossing holds the crossing. */
    public static final float HELD_WITHIN = 16f;
    /** A march passing this close to a crossing goes over it. */
    private static final float USES = 6f;

    private Crossings() {
    }

    /** Every ford and bridge that can be crossed now; fords in spate are left out. */
    public static List<float[]> open(BattleMap map) {
        List<float[]> out = new ArrayList<>();
        for (float[] f : map.allFords()) {
            if (!map.fordDrowned(f[0], f[1])) {
                out.add(f);
            }
        }
        out.addAll(map.bridges());
        return out;
    }

    /** The open crossing nearest to a point within {@code reach}, or null. */
    public static float[] near(BattleMap map, float x, float z, float reach) {
        float[] best = null;
        float bestD = reach;
        for (float[] c : open(map)) {
            float d = (float) Math.hypot(c[0] - x, c[1] - z);
            if (d < bestD) {
                bestD = d;
                best = c;
            }
        }
        return best;
    }

    /**
     * Where to stand to hold a crossing: a few strides back from the water,
     * on the bank (x, z) is on. Null when there is no footing there.
     */
    public static float[] bank(BattleMap map, float[] c, float x, float z) {
        float[] flow = map.riverTangent(c[0], c[1]);
        if (flow == null) {
            return null;
        }
        // Across the river, toward whoever is asking.
        float nx = -flow[1], nz = flow[0];
        if (nx * (x - c[0]) + nz * (z - c[1]) < 0f) {
            nx = -nx;
            nz = -nz;
        }
        for (float d = 3f; d <= 14f; d += 1f) {
            if (dry(map, c[0] + nx * d, c[1] + nz * d)) {
                float bx = c[0] + nx * (d + 3.5f), bz = c[1] + nz * (d + 3.5f);
                return dry(map, bx, bz) ? new float[]{bx, bz} : new float[]{c[0] + nx * d, c[1] + nz * d};
            }
        }
        return null;
    }

    private static boolean dry(BattleMap map, float x, float z) {
        return Unit.passable(map, x, z, false) && !map.isCrossing(x, z) && map.riverDepthAt(x, z) <= 0f;
    }

    /** The first open crossing a route from (x, z) goes over, or null. */
    public static float[] on(BattleMap map, float x, float z, List<float[]> route) {
        List<float[]> all = open(map);
        float px = x, pz = z;
        for (float[] w : route) {
            float[] first = null;
            float firstT = 2f;
            for (float[] c : all) {
                float t = along(px, pz, w[0], w[1], c[0], c[1]);
                float d = (float) Math.hypot(px + (w[0] - px) * t - c[0], pz + (w[1] - pz) * t - c[1]);
                if (d < USES && t < firstT) {
                    firstT = t;
                    first = c;
                }
            }
            if (first != null) {
                return first;
            }
            px = w[0];
            pz = w[1];
        }
        return null;
    }

    /** How far along a segment, 0..1, it comes nearest to a point. */
    static float along(float ax, float az, float bx, float bz, float px, float pz) {
        float dx = bx - ax, dz = bz - az;
        float len = dx * dx + dz * dz;
        return len < 1e-6f ? 0f : Math.max(0f, Math.min(1f, ((px - ax) * dx + (pz - az) * dz) / len));
    }

    /** The strongest band at war with {@code comer} that bars a crossing his way leads over, or null. */
    public static Warband guard(float[] c, Warband comer, List<Warband> bands, BiPredicate<Faction, Faction> peace) {
        Warband best = null;
        for (Warband b : bands) {
            if (b.alive() && b.faction != comer.faction && (b.holding || !b.isMarching())
                    && b.captain.distanceTo(c[0], c[1]) < HELD_WITHIN && !peace.test(comer.faction, b.faction)
                    && (best == null || b.might() > best.might())) {
                best = b;
            }
        }
        return best;
    }
}
