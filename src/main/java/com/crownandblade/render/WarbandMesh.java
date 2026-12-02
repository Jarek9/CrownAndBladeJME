package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Warband;
import com.jme3.asset.AssetManager;
import com.jme3.math.ColorRGBA;
import com.jme3.scene.Geometry;

/**
 * Selection marks for the player's band: a ring under the captain and a
 * smaller one under each of his men.
 *
 * The figures themselves come from the baked atlas. A ring drawn on the ground
 * is how every RTS since Dune II says "these are yours and they are listening",
 * and it is the one thing colour alone cannot say in a melee.
 */
public final class WarbandMesh {

    private static final float CAPTAIN_RING = 3.0f;
    private static final float SOLDIER_RING = 1.7f;
    private static final ColorRGBA PLAIN = new ColorRGBA(1f, 1f, 1f, 1f);
    private static final ColorRGBA SOFT = new ColorRGBA(0.75f, 0.75f, 0.75f, 1f);

    private WarbandMesh() {
    }

    public static Geometry build(AssetManager assets, BattleMap map, Warband band, boolean selected) {
        SpriteBatch batch = new SpriteBatch(1024);
        if (selected && band.alive()) {
            place(batch, map, band.captain.x, band.captain.z, CAPTAIN_RING, PLAIN);
            for (Warband.Soldier s : band.soldiers()) {
                if (!s.deserted) {
                    place(batch, map, s.x, s.z, SOLDIER_RING, SOFT);
                }
            }
        }
        return batch.build(assets, "warband-marks");
    }

    private static void place(SpriteBatch batch, BattleMap map, float x, float z, float size,
                              ColorRGBA tint) {
        batch.add(SpriteFactory.selectionRing(), x, map.elevationAt(x, z) + 0.05f, z, size, tint);
    }
}
