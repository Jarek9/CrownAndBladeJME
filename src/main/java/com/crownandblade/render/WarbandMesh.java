package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Warband;
import com.jme3.asset.AssetManager;
import com.jme3.math.ColorRGBA;
import com.jme3.scene.Geometry;

/**
 * Draws the player's band.
 *
 * The captain is deliberately larger and differently shaped than his men -
 * cloak, plume, no shield - because in a column of identical figures the one
 * the player actually commands has to be findable at a glance, and colour
 * alone cannot do that when the whole band shares a faction.
 */
public final class WarbandMesh {

    private static final float CAPTAIN_HEIGHT = 2.6f;
    private static final float SOLDIER_HEIGHT = 2.1f;
    private static final float FIRE_HEIGHT = 1.8f;
    private static final float RING_SIZE = 3.0f;

    private static final ColorRGBA PLAIN = new ColorRGBA(1f, 1f, 1f, 1f);
    private static final ColorRGBA FAINT = new ColorRGBA(0.62f, 0.60f, 0.58f, 1f);

    private WarbandMesh() {
    }

    public static Geometry build(AssetManager assets, BattleMap map,
                                 Warband band, boolean selected, float fireFrame) {
        SpriteBatch batch = new SpriteBatch(4096);

        if (band.campfireLit) {
            place(batch, map, SpriteFactory.campfire((int) fireFrame % 3),
                    band.rallyX, band.rallyZ, FIRE_HEIGHT, PLAIN);
        }

        if (selected) {
            // Under the feet, drawn before him so he stands inside it.
            place(batch, map, SpriteFactory.selectionRing(),
                    band.x, band.z, RING_SIZE, PLAIN);
        }

        for (Warband.Soldier s : band.soldiers()) {
            Shape shape = SpriteFactory.soldier(s.weapon, s.frame);
            // Deserters are drawn drained: still there, no longer yours.
            place(batch, map, shape, s.x, s.z, SOLDIER_HEIGHT,
                    s.deserted ? FAINT : PLAIN);
        }

        place(batch, map, SpriteFactory.captain(band.frame()),
                band.x, band.z, CAPTAIN_HEIGHT, PLAIN);

        return batch.build(assets, "warband");
    }

    private static void place(SpriteBatch batch, BattleMap map, Shape shape,
                              float x, float z, float size, ColorRGBA tint) {
        float ground = map.elevationAt(x, z) + FaunaMesh.clearance(map, x, z, size);
        batch.add(shape, x, ground, z, size, tint);
    }
}