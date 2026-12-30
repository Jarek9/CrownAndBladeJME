package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.VertexBuffer;
import com.jme3.util.BufferUtils;
import java.nio.FloatBuffer;

/**
 * Raindrops breaking on the ground, close to.
 *
 * Nothing is kept: each place in a list strikes over and over on its own
 * clock, somewhere else every time, in a square of land that lies still
 * while the view moves over it. From higher up they are too small to see,
 * and none are drawn.
 */
public final class Splashes {

    private static final int MOST = 900;
    /** Seconds one lasts, and the height of the view above which there are none. */
    private static final float LASTS = 0.30f, HIGHEST = 48f;
    private static final float TX = 0.5487f, TY = 0.6310f, TZ = 0.5487f;

    private final BattleMap map;
    private final Geometry geom;
    private final FloatBuffer pos, tex, col;
    private int count;

    public Splashes(AssetManager assets, BattleMap map) {
        this.map = map;
        pos = BufferUtils.createFloatBuffer(MOST * 6 * 3);
        tex = BufferUtils.createFloatBuffer(MOST * 6 * 4);
        col = BufferUtils.createFloatBuffer(MOST * 6 * 4);
        Mesh mesh = new Mesh();
        mesh.setBuffer(VertexBuffer.Type.Position, 3, pos);
        mesh.setBuffer(VertexBuffer.Type.TexCoord, 4, tex);
        mesh.setBuffer(VertexBuffer.Type.Color, 4, col);
        Material m = new Material(assets, "MatDefs/Splash.j3md");
        m.setColor("Color", new ColorRGBA(0.80f, 0.86f, 0.92f, 1f));
        geom = new Geometry("splashes", mesh);
        geom.setMaterial(m);
        geom.setQueueBucket(RenderQueue.Bucket.Transparent);
        geom.setCullHint(com.jme3.scene.Spatial.CullHint.Always);
    }

    public Geometry geometry() {
        return geom;
    }

    public int count() {
        return count;
    }

    /** @param rain how hard it rains, 0 dry .. 1 a downpour */
    public void update(float time, float rain, float x, float z, float zoom) {
        count = 0;
        float seen = Math.max(0f, Math.min(1f, (HIGHEST - zoom) / 18f));
        if (rain <= 0.02f || seen <= 0f) {
            geom.setCullHint(com.jme3.scene.Spatial.CullHint.Always);
            return;
        }
        pos.clear();
        tex.clear();
        col.clear();
        int n = Math.min(MOST, Math.round(MOST * (0.15f + 0.85f * rain)));
        float half = zoom * 2.2f, span = half * 2f, last = BattleMap.VERTS - 1.01f;
        for (int k = 0; k < n; k++) {
            float at = time / LASTS + hash(k, 1, 0);
            int turn = (int) Math.floor(at);
            float age = at - turn;
            float px = x - half + wrap(hash(k, 2, turn) * span - x + half, span), pz = z - half + wrap(hash(k, 3, turn) * span - z + half, span);
            if (px < 0f || pz < 0f || px > last || pz > last) {
                continue;
            }
            float own = hash(k, 4, turn), size = (0.13f + 0.11f * own) * (1f + zoom * 0.010f);
            float ground = Math.max(map.elevationAt(px, pz), map.waterLine());
            // Stands on its foot, a hand's breadth toward the eye.
            float up = size * 0.62f;
            count++;
            Smoke.quad(pos, tex, col, px - 0.44612f * up + TX * 0.15f, ground + 0.77586f * up + TY * 0.15f, pz - 0.44612f * up + TZ * 0.15f,
                    size, own, age, 0.85f + 0.15f * own, 0f, 0.62f * seen, 0f);
        }
        if (count == 0) {
            geom.setCullHint(com.jme3.scene.Spatial.CullHint.Always);
            return;
        }
        pos.flip();
        tex.flip();
        col.flip();
        Mesh m = geom.getMesh();
        m.getBuffer(VertexBuffer.Type.Position).updateData(pos);
        m.getBuffer(VertexBuffer.Type.TexCoord).updateData(tex);
        m.getBuffer(VertexBuffer.Type.Color).updateData(col);
        m.updateCounts();
        m.updateBound();
        m.clearCollisionData();
        geom.updateModelBound();
        geom.setCullHint(com.jme3.scene.Spatial.CullHint.Inherit);
    }

    private static float wrap(float v, float span) {
        return v - span * (float) Math.floor(v / span);
    }

    private static float hash(int i, int j, int k) {
        int h = i * 0x9E3779B1 ^ j * 0x85EBCA77 ^ k * 0xC2B2AE3D;
        h ^= h >>> 15;
        h *= 0x2C1B3C6D;
        h ^= h >>> 12;
        h *= 0x297A2D39;
        h ^= h >>> 15;
        return (h & 0xFFFFFF) / (float) 0x1000000;
    }
}
