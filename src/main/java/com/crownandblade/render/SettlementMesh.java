package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Settlement;
import com.crownandblade.world.Settlements;
import com.jme3.asset.AssetManager;
import com.jme3.math.ColorRGBA;
import com.jme3.scene.Geometry;

/**
 * Boats under fishers on open water - the last vector part of a village.
 * Houses, crops, wells and people come from the baked atlas (WorldSprites).
 */
public final class SettlementMesh {

    private static final float VILLAGER_HEIGHT = 1.9f;

    private static final ColorRGBA PLAIN = new ColorRGBA(1f, 1f, 1f, 1f);

    private SettlementMesh() {
    }

    /**
     * Boats under fishers working open water; the fishers themselves are
     * drawn from the baked atlas, sitting in the hull.
     */
    public static Geometry buildBoats(AssetManager assets, BattleMap map,
            Settlements settlements, java.util.List<com.crownandblade.world.Warband> bands) {
        SpriteBatch batch = new SpriteBatch(512);
        // Soldiers crossing water, each in a hull of his own.
        for (com.crownandblade.world.Warband b : bands) {
            boolean sailing = b.canSail();
            for (com.crownandblade.world.Warband.Soldier s : b.soldiers()) {
                if (sailing ? afloat(map, s.x, s.z) : map.isOpenWater(s.x, s.z)) {
                    batch.add(SpriteFactory.boat(true), s.x, 0f, s.z, VILLAGER_HEIGHT * 1.5f, PLAIN,
                            (s.facing >= 5 && s.facing <= 7));
                }
            }
            if (b.alive() && (sailing ? afloat(map, b.captain.x, b.captain.z)
                    : map.isOpenWater(b.captain.x, b.captain.z))) {
                batch.add(SpriteFactory.boat(true), b.captain.x, 0f, b.captain.z,
                        VILLAGER_HEIGHT * 1.8f, PLAIN, (b.captain.facing >= 5 && b.captain.facing <= 7));
            }
        }
        for (Settlement s : settlements.all()) {
            for (Settlement.Villager v : s.villagers) {
                // The boat is there from the first wet step off the bank to
                // the last one back: launched at the shore, beached there.
                if (v.hasBoat && afloat(map, v.x, v.z)) {
                    // Water is pinned flat at zero, so the hull sits there too.
                    batch.add(SpriteFactory.boat(true), v.x, 0f, v.z,
                            VILLAGER_HEIGHT * 1.5f, PLAIN,
                            facesLeft(v.targetX - v.x, v.targetZ - v.z));
                }
            }
        }
        return batch.build(assets, "village-boats");
    }

    /** Any water at all, shallows included. */
    public static boolean afloat(BattleMap map, float x, float z) {
        int max = BattleMap.VERTS - 1;
        int ix = Math.round(x), iz = Math.round(z);
        return ix >= 0 && iz >= 0 && ix <= max && iz <= max && map.isWater(ix, iz);
    }

    private static boolean facesLeft(float vx, float vz) {
        return vx * 0.70710678f - vz * 0.70710678f < 0f;
    }
}
