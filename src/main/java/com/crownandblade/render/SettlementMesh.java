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
            Settlements settlements) {
        SpriteBatch batch = new SpriteBatch(512);
        for (Settlement s : settlements.all()) {
            for (Settlement.Villager v : s.villagers) {
                if (v.hasBoat && map.isOpenWater(v.x, v.z)) {
                    // Water is pinned flat at zero, so the hull sits there too.
                    batch.add(SpriteFactory.boat(true), v.x, 0f, v.z,
                            VILLAGER_HEIGHT * 1.5f, PLAIN,
                            facesLeft(v.targetX - v.x, v.targetZ - v.z));
                }
            }
        }
        return batch.build(assets, "village-boats");
    }

    private static boolean facesLeft(float vx, float vz) {
        return vx * 0.70710678f - vz * 0.70710678f < 0f;
    }
}
