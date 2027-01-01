package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Faction;
import com.crownandblade.world.Settlement;
import com.crownandblade.world.Settlements;
import com.crownandblade.world.Warband;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * What stands round a band's camp fire: tents behind the men, a pot over the
 * fire, their arms stacked to one side and, for a bigger band, a cart with
 * the stores. It goes up tent by tent as the band settles, comes down faster
 * when they march, and leaves a black patch that smokes for a while.
 *
 * Scenery: nothing in the world knows of it, and nobody is stopped by it.
 * WorldSprites draws it.
 */
final class Camps {

    /** What a thing in a camp is. */
    static final int PAVILION = 0, TENT = 1, SHELTER = 2, ARMS = 3, STORES = 4;
    /** What Encampments builds of solid wood: spears on a rack, chests and sacks, a table, firewood. */
    static final int RACK = 5, CHESTS = 6, TABLE = 7, WOOD = 8;

    /** Seconds one tent takes to go up or come down, and between one and the next. */
    private static final float RAISE = 1.7f, STRIKE = 0.9f, NEXT = 0.55f, NEXT_DOWN = 0.22f;
    /** Seconds the ashes are seen after the camp has gone, and the last of them fading. */
    private static final float ASHES = 45f, FADE = 8f;

    /** Seconds of heavy snowfall that whiten a tent. */
    private static final float SNOWED_IN = 14f;

    static final class Thing {
        final int kind, dir;
        final float x, z;
        /** 0 not there .. 1 standing. */
        float up;
        /** How much snow lies on it, 0..1. */
        float snow;
        private float wait;

        Thing(int kind, float x, float z, int dir) {
            this.kind = kind;
            this.x = x;
            this.z = z;
            this.dir = dir;
        }
    }

    static final class Camp {
        final Warband band;
        final float x, z;
        final Faction faction;
        final List<Thing> things = new ArrayList<>();
        /** How poor a spot will do while looking for room: 0 .. 2. */
        private int rough;
        /** How far from the fire the men sit. */
        float ring;
        /** The band has marched. */
        boolean struck;
        /** Seconds since the last of it was packed. */
        float gone;

        private Camp(Warband band) {
            this.band = band;
            x = band.rallyX;
            z = band.rallyZ;
            faction = band.faction;
        }

        /** How plainly the burnt patch shows, 0..1. */
        float ashes() {
            return !struck ? 0f : Math.min(1f, Math.max(0f, (ASHES - gone) / FADE));
        }
    }

    private final List<Camp> all = new ArrayList<>();
    private final List<float[]> work = new ArrayList<>();
    private boolean begun;

    List<Camp> all() {
        return all;
    }

    /** Where canvas went up or came down since the last call: {x, z}. */
    List<float[]> drainWork() {
        if (work.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<float[]> out = new ArrayList<>(work);
        work.clear();
        return out;
    }

    /**
     * @param seconds real time, or more of it when the game runs fast; none when it is stopped
     * @param lies    snow on the ground, 0..1
     * @param falling how hard it snows, 0..1
     */
    void update(List<Warband> bands, Settlements settlements, BattleMap map, float seconds,
                float lies, float falling) {
        for (Warband b : bands) {
            if (camped(b) && of(b) == null) {
                Camp c = new Camp(b);
                pitch(c, settlements, map);
                if (!begun) {
                    // It stood here before anyone looked.
                    for (Thing t : c.things) {
                        t.up = 1f;
                        t.snow = lies;
                    }
                }
                all.add(c);
            }
        }
        begun = true;
        for (Iterator<Camp> i = all.iterator(); i.hasNext(); ) {
            Camp c = i.next();
            if (!c.struck && !(camped(c.band) && c.band.rallyX == c.x && c.band.rallyZ == c.z)) {
                c.struck = true;
                int k = 0;
                for (Thing t : c.things) {
                    t.wait = NEXT_DOWN * k++;
                }
            }
            boolean packed = true;
            for (Thing t : c.things) {
                float before = t.up;
                t.wait -= seconds;
                if (t.wait <= 0f) {
                    t.up = c.struck ? Math.max(0f, t.up - seconds / STRIKE) : Math.min(1f, t.up + seconds / RAISE);
                }
                if (t.kind <= SHELTER && (c.struck ? before == 1f && t.up < 1f : before < 0.3f && t.up >= 0.3f)) {
                    work.add(new float[]{t.x, t.z});
                }
                // Shaken off as the canvas moves; and it thaws with the rest.
                t.snow = t.up < 1f ? 0f : Math.min(Math.min(1f, lies * 1.3f), t.snow + falling * seconds / SNOWED_IN);
                packed &= t.up <= 0f;
            }
            if (c.struck && packed) {
                c.gone += seconds;
                if (c.gone > ASHES) {
                    i.remove();
                }
            }
        }
    }

    private static boolean camped(Warband b) {
        return !b.dissolved && b.alive() && b.isCamped();
    }

    private Camp of(Warband b) {
        for (Camp c : all) {
            if (c.band == b && !c.struck && c.x == b.rallyX && c.z == b.rallyZ) {
                return c;
            }
        }
        return null;
    }

    /** Finds room for everything: behind the fire as it is looked at, so that the men are not hidden. */
    private void pitch(Camp c, Settlements settlements, BattleMap map) {
        int men = c.band.strength();
        float ring = 3.2f + Math.max(1, men) * 0.17f;
        boolean outlaws = c.faction == Faction.BANDIT;
        int tents = Math.min(6, 1 + men / 4);
        // Away from the viewer is -x -z.
        double back = Math.PI * 1.25;
        // Level open ground first; if that will not do, a slope or among trees.
        c.ring = ring;
        for (int n = 0; n < 39 && tents > 0; n++) {
            int k = n % 13;
            c.rough = n / 13;
            int side = (k + 1) / 2 * (k % 2 == 0 ? 1 : -1);
            double a = back + side * 0.60;
            float r = ring + 4.0f + (k > 6 ? 4.4f : 0f);
            boolean first = c.things.isEmpty();
            int kind = outlaws ? SHELTER : first && !c.band.lieutenant ? PAVILION : TENT;
            if (kind == PAVILION) {
                r += 0.8f;
            }
            if (add(c, kind, a, r, 2.5f, settlements, map)) {
                tents--;
            }
        }
        for (int k = 0; k < 8; k++) {
            if (add(c, ARMS, -0.35 - 0.3 * k, ring + 1.7f, 0.9f, settlements, map)) {
                break;
            }
        }
        for (int k = 0; k < 8 && men >= 8; k++) {
            if (add(c, STORES, Math.PI * 0.62 + 0.3 * k, ring + 2.8f, 1.6f, settlements, map)) {
                break;
            }
        }
        // The rest of the gear, wherever there is still room for it among the tents.
        int[] gear = outlaws ? new int[]{CHESTS, WOOD} : men < 8 ? new int[]{WOOD, RACK} : men < 20 ? new int[]{RACK, CHESTS, WOOD, TABLE} : new int[]{RACK, CHESTS, WOOD, TABLE, RACK, CHESTS, RACK};
        for (int g = 0; g < gear.length; g++) {
            for (int n = 0; n < 20; n++) {
                int side = (n + 1) / 2 * (n % 2 == 0 ? 1 : -1);
                double a = back + (g % 2 == 0 ? 1 : -1) * (0.45 + 0.28 * g) + side * 0.24;
                if (add(c, gear[g], a, ring + (gear[g] == TABLE ? 1.9f : 1.5f) + 1.5f * (n % 3), 1.1f, settlements, map)) {
                    break;
                }
            }
        }
        int k = 0;
        for (Thing t : c.things) {
            t.wait = 0.6f + NEXT * k++;
        }
    }

    private static boolean add(Camp c, int kind, double a, float r, float room, Settlements settlements, BattleMap map) {
        float x = c.x + (float) Math.cos(a) * r, z = c.z + (float) Math.sin(a) * r;
        if (x < 4f || z < 4f || x > BattleMap.VERTS - 5 || z > BattleMap.VERTS - 5 || map.coverAt(x, z) > 0.35f + 0.25f * c.rough) {
            return false;
        }
        // Inside a fort they sleep under its roofs, and nothing is set up against its walls.
        if (Forts.touching(map, x, z)) {
            return false;
        }
        for (int k = 0; k < 8; k++) {
            float px = x + (float) Math.cos(k * Math.PI / 4) * room, pz = z + (float) Math.sin(k * Math.PI / 4) * room;
            if (map.isWater(Math.round(px), Math.round(pz)) || Math.abs(map.groundAt(px, pz) - map.groundAt(x, z)) > 1.1f + 0.7f * c.rough) {
                return false;
            }
        }
        for (Thing t : c.things) {
            if (Math.hypot(t.x - x, t.z - z) < (kind <= SHELTER && t.kind <= SHELTER ? kind == PAVILION || t.kind == PAVILION ? 5.0 : 4.5 : kind <= SHELTER || t.kind <= SHELTER ? t.kind == PAVILION ? 3.7 : 3.2 : kind == TABLE || t.kind == STORES && kind > STORES ? 3.2 : 2.4)) {
                return false;
            }
            // Nothing in front of a tent's door, which is toward the fire.
            double way = Math.atan2(t.z - c.z, t.x - c.x) - a;
            if (kind > STORES && t.kind <= SHELTER && Math.abs(Math.IEEEremainder(way, Math.PI * 2)) < 1.7 / r && Math.hypot(t.x - c.x, t.z - c.z) > r) {
                return false;
            }
        }
        for (Settlement s : settlements.all()) {
            if (Math.hypot(s.x - x, s.z - z) > s.radius + 12f) {
                continue;
            }
            for (Settlement.House h : s.houses) {
                if (Math.hypot(h.x - x, h.z - z) < (kind <= SHELTER ? 4.6 : 3.4)) {
                    return false;
                }
            }
        }
        c.things.add(new Thing(kind, x, z, com.crownandblade.world.Unit.direction(c.x - x, c.z - z)));
        return true;
    }
}
