package com.crownandblade.render;

import com.crownandblade.render.bake.View;
import com.crownandblade.world.BattleMap;
import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;

/**
 * The soft shadows of solid things that never move: a dark patch that follows
 * the ground under each and reaches a little way off, as the painted sun has
 * it. Without them a hut of real stones seems to hang over the grass.
 */
final class Shade {

    private static final float[] BLACK = new float[3];
    private final BattleMap map;
    private final Carpentry c = new Carpentry();

    Shade(BattleMap map) {
        this.map = map;
    }

    /** Under something so wide and so high. */
    void under(float x, float z, float r, float high, float dark) {
        under(x, z, r, high, dark, 20, 6);
    }

    /** The same out of fewer pieces, for things there are many of. */
    void lightly(float x, float z, float r, float high, float dark) {
        under(x, z, r, high, dark, 10, 3);
    }

    /** The same once more, out of as few as will do: for every tree of a wood. */
    void spot(float x, float z, float r, float high, float dark) {
        under(x, z, r, high, dark, 9, 1);
    }

    com.jme3.scene.Mesh mesh() {
        return c.mesh();
    }

    private void under(float x, float z, float r, float high, float dark, int round, int rings) {
        float fx = (float) (-View.SUN.x / View.SUN.y) * high * 0.5f, fz = (float) (-View.SUN.z / View.SUN.y) * high * 0.5f, l = (float) Math.hypot(fx, fz);
        float ux = l < 1e-4f ? 1f : fx / l, uz = l < 1e-4f ? 0f : fz / l;
        float[][][] p = new float[rings + 1][round + 1][];
        for (int j = 0; j <= rings; j++) {
            for (int e = 0; e <= round; e++) {
                double a = e * Math.PI * 2 / round;
                float t = j / (float) rings, along = (float) Math.cos(a) * (r * 1.25f + l) * t, across = (float) Math.sin(a) * r * 1.25f * t;
                float px = x + fx + ux * along - uz * across, pz = z + fz + uz * along + ux * across;
                p[j][e] = new float[]{px + 0.05f, map.groundAt(px, pz) + 0.09f, pz + 0.05f, (t - 0.45f) / 0.55f};
            }
        }
        int[][] tri = {{0, 0}, {1, 0}, {1, 1}, {0, 0}, {1, 1}, {0, 1}};
        for (int j = 0; j < rings; j++) {
            for (int e = 0; e < round; e++) {
                for (int[] t : tri) {
                    float[] q = p[j + t[0]][e + t[1]];
                    c.corner(q[0], q[1], q[2], 0f, 1f, 0f, 0f, q[3], Carpentry.SHADOW, 0f, BLACK, dark);
                }
            }
        }
    }

    Geometry done(AssetManager assets) {
        Material m = BridgeMesh.timber(assets, true);
        Geometry g = BridgeMesh.unpicked("shade", m);
        g.setQueueBucket(RenderQueue.Bucket.Transparent);
        g.setMesh(c.mesh());
        g.updateModelBound();
        return g;
    }
}
