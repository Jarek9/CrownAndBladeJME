package com.crownandblade.render;

import com.crownandblade.world.BattleMap;

/**
 * Water helpers for drawing boats. Boats themselves, and everything else in a
 * village, come from the baked atlas (WorldSprites).
 */
public final class SettlementMesh {

    private SettlementMesh() {
    }

    /** Any water at all, shallows included. */
    public static boolean afloat(BattleMap map, float x, float z) {
        int max = BattleMap.VERTS - 1;
        int ix = Math.round(x), iz = Math.round(z);
        return ix >= 0 && iz >= 0 && ix <= max && iz <= max && map.isWater(ix, iz);
    }

    /** Height of the water's surface over a point: the sea's, or a river's or lake's above it. */
    public static float surface(BattleMap map, float x, float z) {
        return Math.max(Math.max(0f, map.elevationAt(x, z)), map.waterLevelAt(x, z));
    }

}
