package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Remnants;
import com.jme3.asset.AssetManager;
import com.jme3.scene.Node;

/**
 * Stumps and bones, from the baked atlas.
 *
 * Redrawn only when the set changes, which is rarely - the same cost model
 * as the plants rather than the animals. At the end of their time they thin
 * out into the grass instead of vanishing between one frame and the next.
 */
public final class RemnantMesh {

    private static final float STUMP_SIZE = 1.5f, BONES_SIZE = 1.35f;

    private final Sprites sprites;
    private final FrameBatch batch;

    public RemnantMesh(Sprites sprites, AssetManager assets, Node parent) {
        this.sprites = sprites;
        this.batch = new FrameBatch(sprites, assets, parent, "remnant-sprites");
    }

    public void rebuild(BattleMap map, Remnants remnants, double day) {
        batch.ground(map);
        batch.clear();
        for (Remnants.Remnant r : remnants.all()) {
            boolean stump = r.kind == Remnants.Kind.STUMP;
            float alpha = Math.min(1f, 0.25f + remnants.freshness(r, day) * 5f);
            batch.add(stump ? sprites.stump(r.variant) : sprites.bones(r.variant), r.x, map.elevationAt(r.x, r.z), r.z,
                    stump ? STUMP_SIZE : BONES_SIZE, -1f, 1f, 1f, alpha, 0.45f);
        }
        batch.flush();
    }
}
