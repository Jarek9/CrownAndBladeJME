package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Settlement;
import com.crownandblade.world.Unit;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Where a village keeps the boats that nobody is out in: some moored with the
 * bow to the bank, some drawn up on it and turned over. They are the hulls
 * the village has (Settlement.boats) and those of fishers who are ashore; a
 * fisher putting out takes the last of them. Only for show.
 */
final class Landing {

    static final class Berth {
        final float x, z;
        final int dir;
        /** Up on the bank, keel to the sky; otherwise in the water. */
        final boolean ashore;
        /** 0 empty .. 1 a boat lies there. */
        float shown;

        private Berth(float x, float z, int dir, boolean ashore) {
            this.x = x;
            this.z = z;
            this.dir = dir;
            this.ashore = ashore;
        }
    }

    private static final class Bank {
        final List<Berth> berths = new ArrayList<>();
        int shores;
        boolean seen;
    }

    /** Seconds for a boat to come or go. */
    private static final float FADE = 0.7f;
    /** How far along the bank from where a man fishes, tried in turn. */
    private static final float[] ALONG = {2.6f, 3.4f, 4.4f, 5.6f};

    private final Map<Settlement, Bank> banks = new IdentityHashMap<>();

    /** The berths of a village, those with a boat in them shown. */
    List<Berth> of(Settlement s, BattleMap map, float seconds) {
        Bank bank = banks.get(s);
        if (bank == null || bank.shores != s.shores.size()) {
            bank = new Bank();
            bank.shores = s.shores.size();
            for (float[] spot : s.shores) {
                survey(bank, s, spot[0], spot[1], map);
            }
            banks.put(s, bank);
        }
        int boats = s.boats;
        for (Settlement.Villager v : s.villagers) {
            if (v.hasBoat && v.alive() && !SettlementMesh.afloat(map, v.x, v.z)) {
                boats++;
            }
        }
        for (int i = 0; i < bank.berths.size(); i++) {
            Berth b = bank.berths.get(i);
            float to = i < boats ? 1f : 0f, by = bank.seen ? seconds / FADE : 1f;
            b.shown = b.shown < to ? Math.min(to, b.shown + by) : Math.max(to, b.shown - by);
        }
        bank.seen = true;
        return bank.berths;
    }

    /** Room in the water on one side of a fishing spot, and on the bank on the other. */
    private static void survey(Bank bank, Settlement s, float x, float z, BattleMap map) {
        float ox = 0f, oz = 0f;
        for (int k = 0; k < 24; k++) {
            double a = k * Math.PI / 12;
            float dx = (float) Math.cos(a), dz = (float) Math.sin(a);
            for (float r = 1f; r <= 6f; r += 1f) {
                if (wet(map, x + dx * r, z + dz * r)) {
                    ox += dx / r;
                    oz += dz / r;
                }
            }
        }
        float len = (float) Math.hypot(ox, oz);
        if (len < 1e-3f) {
            return;
        }
        ox /= len;
        oz /= len;
        // Out over the water is o, along the bank is a.
        float ax = -oz, az = ox;
        int moored = 0;
        for (int side = 1; side >= -1 && moored == 0; side -= 2) {
            for (float along : ALONG) {
                float bx = x + ax * along * side, bz = z + az * along * side, edge = edge(map, bx, bz, ox, oz);
                float cx = bx + ox * (edge + 1.75f), cz = bz + oz * (edge + 1.75f);
                if (!Float.isNaN(edge) && wet(map, cx, cz) && wet(map, cx + ox * 2f, cz + oz * 2f)
                        && wet(map, cx + ax * 0.8f, cz + az * 0.8f) && wet(map, cx - ax * 0.8f, cz - az * 0.8f)
                        && free(bank, cx, cz)) {
                    bank.berths.add(new Berth(cx, cz, Unit.direction(-ox, -oz), false));
                    moored = side;
                    break;
                }
            }
        }
        for (int side = moored == 0 ? 1 : -moored, n = 0; n < 2; n++, side = -side) {
            for (float along : ALONG) {
                float bx = x + ax * along * side, bz = z + az * along * side, edge = edge(map, bx, bz, ox, oz);
                for (float up = 2.5f; up < 7f; up += 0.75f) {
                    float cx = bx + ox * (edge - up), cz = bz + oz * (edge - up);
                    if (!Float.isNaN(edge) && level(map, cx, cz) && clear(s, cx, cz) && free(bank, cx, cz)) {
                        bank.berths.add(new Berth(cx, cz, Unit.direction(ax * side, az * side), true));
                        return;
                    }
                }
            }
        }
    }

    /** How far on the water begins, or NaN when it is not near. */
    private static float edge(BattleMap map, float x, float z, float ox, float oz) {
        if (wet(map, x - ox * 3f, z - oz * 3f)) {
            return Float.NaN;
        }
        for (float r = -2.75f; r < 4f; r += 0.25f) {
            if (wet(map, x + ox * r, z + oz * r)) {
                return r;
            }
        }
        return Float.NaN;
    }

    private static boolean wet(BattleMap map, float x, float z) {
        return SettlementMesh.afloat(map, x, z);
    }

    private static boolean level(BattleMap map, float x, float z) {
        if (x < 4f || z < 4f || x > BattleMap.VERTS - 5 || z > BattleMap.VERTS - 5) {
            return false;
        }
        for (int k = 0; k < 8; k++) {
            float px = x + (float) Math.cos(k * Math.PI / 4) * 1.8f, pz = z + (float) Math.sin(k * Math.PI / 4) * 1.8f;
            if (wet(map, px, pz) || map.riverDepthAt(px, pz) > 0.03f || map.isWater(Math.round(px), Math.round(pz)) || Math.abs(map.elevationAt(px, pz) - map.elevationAt(x, z)) > 0.9f) {
                return false;
            }
        }
        return true;
    }

    private static boolean clear(Settlement s, float x, float z) {
        for (Settlement.House h : s.houses) {
            if (Math.hypot(h.x - x, h.z - z) < 3.6) {
                return false;
            }
        }
        return Math.hypot(s.x - x, s.z - z) > 5;
    }

    private static boolean free(Bank bank, float x, float z) {
        for (Berth b : bank.berths) {
            if (Math.hypot(b.x - x, b.z - z) < 3.7) {
                return false;
            }
        }
        return true;
    }
}
