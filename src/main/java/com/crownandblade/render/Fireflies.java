package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.material.RenderState;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.VertexBuffer;
import com.jme3.util.BufferUtils;
import java.nio.FloatBuffer;

/**
 * Fireflies over the meadows and thick over the fens, on dry summer nights.
 *
 * Nothing is kept: the land is cut into squares, a few of which have flies,
 * and where each fly is and whether it is alight follows from the time. So
 * the same meadow has them all night, however the camera comes and goes.
 */
public final class Fireflies {

    private static final int MAX = 360;
    private static final int CELL = 7, SIDES = 6, CORNERS = SIDES * 3;
    /** Zoom at which they begin to be lost, and by which they are gone. */
    private static final float NEAR = 45f, FAR = 85f;
    private static final float RX = 0.70710678f, RZ = -0.70710678f;
    private static final float UX = -0.44612f, UY = 0.77586f, UZ = -0.44612f;

    private final BattleMap map;
    private final Geometry geom;
    private final FloatBuffer pos, col;
    private int count;

    public Fireflies(AssetManager assets, BattleMap map) {
        this.map = map;
        pos = BufferUtils.createFloatBuffer(MAX * CORNERS * 3 + 9);
        col = BufferUtils.createFloatBuffer(MAX * CORNERS * 4 + 12);
        pos.put(new float[9]).flip();
        col.put(new float[12]).flip();
        Mesh mesh = new Mesh();
        mesh.setBuffer(VertexBuffer.Type.Position, 3, pos);
        mesh.setBuffer(VertexBuffer.Type.Color, 4, col);
        mesh.updateBound();
        Material m = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
        m.setBoolean("VertexColor", true);
        m.getAdditionalRenderState().setBlendMode(RenderState.BlendMode.AlphaAdditive);
        m.getAdditionalRenderState().setDepthWrite(false);
        m.getAdditionalRenderState().setFaceCullMode(RenderState.FaceCullMode.Off);
        geom = new Geometry("fireflies", mesh);
        geom.setMaterial(m);
        geom.setQueueBucket(RenderQueue.Bucket.Transparent);
        geom.setCullHint(com.jme3.scene.Spatial.CullHint.Always);
    }

    public Geometry geometry() {
        return geom;
    }

    /** Flies in the air in view, lit or not. */
    public int count() {
        return count;
    }

    /**
     * @param many  0 none .. 1 a warm summer night
     * @param blaze how much brighter than by day light is drawn; see Daylight
     */
    public void update(float time, float many, float x, float z, float zoom, float blaze) {
        count = 0;
        float near = Math.min(1f, (FAR - zoom) / (FAR - NEAR));
        if (many <= 0.01f || near <= 0f) {
            geom.setCullHint(com.jme3.scene.Spatial.CullHint.Always);
            return;
        }
        pos.clear();
        col.clear();
        int reach = (int) Math.ceil(zoom * 2.2f / CELL);
        int cx = (int) Math.floor(x / CELL), cz = (int) Math.floor(z / CELL);
        // From the middle out, so that what is dropped at the limit is at the edge.
        for (int ring = 0; ring <= reach && count < MAX; ring++) {
            for (int j = -ring; j <= ring; j++) {
                int step = Math.abs(j) == ring ? 1 : Math.max(1, ring * 2);
                for (int i = -ring; i <= ring; i += step) {
                    cell(cx + i, cz + j, time, many, near, blaze);
                }
            }
        }
        if (count == 0) {
            geom.setCullHint(com.jme3.scene.Spatial.CullHint.Always);
            return;
        }
        pos.flip();
        col.flip();
        Mesh m = geom.getMesh();
        m.getBuffer(VertexBuffer.Type.Position).updateData(pos);
        m.getBuffer(VertexBuffer.Type.Color).updateData(col);
        m.updateCounts();
        m.updateBound();
        geom.updateModelBound();
        geom.setCullHint(com.jme3.scene.Spatial.CullHint.Inherit);
    }

    private void cell(int i, int j, float time, float many, float near, float blaze) {
        float x = (i + 0.5f) * CELL, z = (j + 0.5f) * CELL;
        int max = BattleMap.VERTS - 2;
        if (x < 2 || z < 2 || x > max || z > max) {
            return;
        }
        float fen = map.marshAt(x, z);
        if (hash(i, j, 0) > (0.14f + 0.55f * fen) * many) {
            return;
        }
        int flies = 2 + (int) (hash(i, j, 1) * 4f);
        for (int k = 0; k < flies && count < MAX; k++) {
            float a = hash(i, j, 10 + k) * 6.2832f, b = hash(i, j, 20 + k), c = hash(i, j, 30 + k);
            // Two slow loops that never close: a wavering, aimless flight.
            float fx = x + (b - 0.5f) * CELL + 1.5f * (float) Math.sin(time * (0.23f + 0.2f * c) + a)
                    + 0.5f * (float) Math.sin(time * 0.9f + a * 3f);
            float fz = z + (c - 0.5f) * CELL + 1.5f * (float) Math.cos(time * (0.19f + 0.2f * b) + a * 1.7f)
                    + 0.5f * (float) Math.cos(time * 0.8f + a * 2f);
            int ix = Math.max(0, Math.min(max, Math.round(fx))), iz = Math.max(0, Math.min(max, Math.round(fz)));
            float ground = map.elevationAt(fx, fz);
            if (map.isWater(ix, iz) || ground < 0.4f) {
                continue;
            }
            // Alight for about a second, dark for two or three.
            float turn = time * (0.26f + 0.12f * b) + c;
            float t = (turn - (float) Math.floor(turn)) / 0.36f;
            if (t >= 1f) {
                continue;
            }
            float glow = (float) Math.sin(Math.PI * Math.sqrt(t)) * near;
            fly(fx, ground + 0.7f + 0.8f * b + 0.35f * (float) Math.sin(time * 0.7f + a), fz, glow, blaze);
        }
    }

    private void fly(float x, float y, float z, float glow, float blaze) {
        count++;
        float r = 0.30f, b = blaze * 1.1f;
        for (int k = 0; k < SIDES; k++) {
            pos.put(x).put(y).put(z);
            col.put(0.85f * b).put(1.15f * b).put(0.12f * b).put(glow);
            for (int e = 0; e < 2; e++) {
                double a = (k + e) * Math.PI * 2 / SIDES;
                float px = (float) Math.cos(a) * r, py = (float) Math.sin(a) * r;
                pos.put(x + RX * px + UX * py).put(y + UY * py).put(z + RZ * px + UZ * py);
                col.put(0.45f * b).put(0.75f * b).put(0.05f * b).put(0f);
            }
        }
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
