package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Settlement;
import com.crownandblade.world.Unit;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * What a village does after dark: a fire on the green with the old folk
 * round it until bedtime, and a watchman going his rounds with a torch until
 * morning.
 *
 * They are scenery, like the stall-keepers at a market: too old for the
 * fields or for the levy, they are not among the people the village counts,
 * and nothing in the world knows of them. WorldSprites draws them.
 */
final class NightWatch {

    /** People a village must have to keep a fire or a watch. */
    static final int KEEPERS = 5;
    /** Units a second he walks, and how long he stands at a corner. */
    private static final float PACE = 1.5f, STAND = 4f;
    private static final int CORNERS = 8;

    static final class Watch {
        final Settlement home;
        /** The fire on the green; only where there was room for one. */
        boolean green;
        float fireX, fireZ;
        /** The watchman. */
        boolean rounds;
        float x, z, turned = -1f, walked;
        int facing;
        boolean walking;
        /** How far the fire has caught, and how much of the watchman is there: 0..1. */
        float fire, out;
        /** Since when he has been standing still; below 0 he is on his way. */
        float stood = -1f;

        private final float[][] beat = new float[CORNERS][];
        private int next, houses;
        private float wait;

        Watch(Settlement home) {
            this.home = home;
        }
    }

    private final Map<Settlement, Watch> all = new IdentityHashMap<>();
    /** Where a watchman has just struck his clapper: {x, z}. */
    private final List<float[]> claps = new ArrayList<>();

    List<float[]> drainClaps() {
        if (claps.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<float[]> out = new ArrayList<>(claps);
        claps.clear();
        return out;
    }

    Watch of(Settlement s, BattleMap map) {
        Watch w = all.get(s);
        if (w == null || w.houses != s.houses.size() && w.fire <= 0f && w.out <= 0f) {
            // New walls may stand on the old green: looked over again by day.
            w = new Watch(s);
            w.houses = s.houses.size();
            settle(w, map);
            all.put(s, w);
        }
        return w;
    }

    /**
     * @param evening 0..1, whether people sit up by the fire
     * @param dark    0..1, whether the watch is out
     */
    void update(Watch w, float seconds, float evening, float dark, BattleMap map) {
        boolean quiet = w.home.alarm <= 0f && w.home.population() >= KEEPERS;
        w.fire = toward(w.fire, w.green && quiet && w.home.feastLeft <= 0f ? evening : 0f, seconds * 0.35f);
        w.out = toward(w.out, w.rounds && quiet ? dark : 0f, seconds * 0.8f);
        if (w.out <= 0f) {
            return;
        }
        float[] to = w.beat[w.next];
        float dx = to[0] - w.x, dz = to[1] - w.z, far = (float) Math.hypot(dx, dz);
        w.walking = false;
        if (far < 0.2f) {
            if (w.wait <= 0f) {
                w.wait = STAND;
                // All is well, told on two bits of wood at every other corner.
                if ((w.next & 1) == 0) {
                    claps.add(new float[]{w.x, w.z});
                }
                w.facing = Unit.direction(w.x - w.home.x, w.z - w.home.z);
            }
            w.wait -= seconds;
            if (w.wait <= 0f) {
                w.next = (w.next + 1) % CORNERS;
            }
            return;
        }
        float step = Math.min(far, PACE * seconds);
        float nx = w.x + dx / far * step, nz = w.z + dz / far * step;
        if (!dry(map, nx, nz)) {
            // Water across the path: he goes back the other way about.
            w.next = (w.next + 1) % CORNERS;
            float[] at = w.beat[w.next];
            if (at == to) {
                w.rounds = false;
            }
            w.wait = 0f;
            return;
        }
        w.x = nx;
        w.z = nz;
        w.walked += step;
        w.walking = true;
        w.facing = Unit.direction(dx, dz);
    }

    /** Finds the spot for the fire and the corners of the round. */
    private static void settle(Watch w, BattleMap map) {
        Settlement s = w.home;
        for (int k = 0; k < 40 && !w.green; k++) {
            float a = k * 2.39996f, r = 3.6f + k * 0.12f;
            float x = s.x + (float) Math.cos(a) * r, z = s.z + (float) Math.sin(a) * r;
            // Clear of the houses, the stall and the standard on its pole.
            if (clear(s, x, z, 3.4f) && dry(map, x, z) && Math.hypot(x - s.x + 4.4f, z - s.z - 0.6f) > 2.8f
                    && Math.hypot(x - s.x - 3.2f, z - s.z - 3.2f) > 1.8f) {
                w.green = true;
                w.fireX = x;
                w.fireZ = z;
            }
        }
        float out = 0f;
        for (Settlement.House h : s.houses) {
            out = Math.max(out, (float) Math.hypot(h.x - s.x, h.z - s.z));
        }
        int found = 0;
        for (int k = 0; k < CORNERS; k++) {
            float a = k * 6.2832f / CORNERS;
            // As far out as the houses need, nearer where there is water.
            for (float r = out + 3f; r > 4f && w.beat[k] == null; r -= 1f) {
                float x = s.x + (float) Math.cos(a) * r, z = s.z + (float) Math.sin(a) * r;
                if (dry(map, x, z) && clear(s, x, z, 2.2f)) {
                    w.beat[k] = new float[]{x, z};
                    found++;
                }
            }
        }
        if (found < 3) {
            return;
        }
        for (int k = 0; k < CORNERS * 2; k++) {
            if (w.beat[k % CORNERS] == null) {
                w.beat[k % CORNERS] = w.beat[(k + CORNERS - 1) % CORNERS];
            }
        }
        w.rounds = w.beat[0] != null;
        if (w.rounds) {
            w.x = w.beat[0][0];
            w.z = w.beat[0][1];
        }
    }

    private static boolean dry(BattleMap map, float x, float z) {
        int ix = Math.round(x), iz = Math.round(z);
        return ix > 0 && iz > 0 && ix < BattleMap.VERTS - 1 && iz < BattleMap.VERTS - 1 && !map.isWater(ix, iz);
    }

    private static boolean clear(Settlement s, float x, float z, float room) {
        for (Settlement.House h : s.houses) {
            if (Math.hypot(h.x - x, h.z - z) < room) {
                return false;
            }
        }
        return true;
    }

    private static float toward(float from, float to, float by) {
        return from < to ? Math.min(to, from + by) : Math.max(to, from - by);
    }
}
