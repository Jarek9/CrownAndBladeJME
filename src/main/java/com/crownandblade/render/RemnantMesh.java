package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Remnants;
import com.jme3.asset.AssetManager;
import com.jme3.math.ColorRGBA;
import com.jme3.scene.Geometry;

/**
 * Draws stumps and bones.
 *
 * Rebuilt only when the set changes, which is rarely - the same cost model as
 * vegetation rather than the animals'. Age shows as fading rather than
 * shrinking: a stump does not get smaller as it rots, it greys and greens.
 */
public final class RemnantMesh {

    private static final float STUMP_HEIGHT = 1.0f;
    private static final float BONES_HEIGHT = 0.9f;

    private RemnantMesh() {
    }

    public static Geometry build(AssetManager assets, BattleMap map,
                                 Remnants remnants, double day) {
        SpriteBatch batch = new SpriteBatch(remnants.all().size() * 120 + 64);

        for (Remnants.Remnant r : remnants.all()) {
            float fresh = remnants.freshness(r, day);
            Shape shape = SpriteFactory.remnant(r.kind, r.variant);
            float size = r.kind == Remnants.Kind.STUMP ? STUMP_HEIGHT : BONES_HEIGHT;
            float ground = map.elevationAt(r.x, r.z)
                    + FaunaMesh.clearance(map, r.x, r.z, size);

            // Old remains grey out and sink toward the colour of the ground
            // instead of vanishing between one frame and the next.
            float k = 0.55f + fresh * 0.45f;
            batch.add(shape, r.x, ground, r.z, size, new ColorRGBA(k, k, k, 1f));
        }
        return batch.build(assets, "remnants");
    }
}