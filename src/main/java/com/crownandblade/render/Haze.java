package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.math.Vector2f;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.VertexBuffer;
import com.jme3.util.BufferUtils;
import java.nio.FloatBuffer;

/**
 * Mist on the water at daybreak.
 *
 * Long low banks lie over rivers, lakes and fens, drift with what wind there
 * is, thin out where they stray over dry land, and are gone an hour after
 * sunrise. Each bank follows from the wind's travel and the map alone, so
 * nothing has to be kept or spawned.
 */
public final class Haze {

    private static final int MAX = 420;
    private static final int CELL = 8, GRID = (BattleMap.VERTS - 1) / CELL + 1;
    private static final float RX = 0.70710678f, RZ = -0.70710678f;
    private static final float UX = -0.44612f, UY = 0.77586f, UZ = -0.44612f;
    private static final float TX = 0.5487f, TY = 0.6310f, TZ = 0.5487f;
    private static final float[] QX = {-1, 1, 1, -1, 1, -1}, QY = {-1, -1, 1, -1, 1, 1};

    private final BattleMap map;
    private final Geometry geom;
    private final FloatBuffer pos, tex, col;
    /** How much mist the ground at each cell's corner gives off, 0..1. */
    private final float[] damp = new float[(GRID + 1) * (GRID + 1)];
    private int count;
    private float spread = 1f;

    public Haze(AssetManager assets, BattleMap map) {
        this.map = map;
        pos = BufferUtils.createFloatBuffer(MAX * 6 * 3);
        tex = BufferUtils.createFloatBuffer(MAX * 6 * 4);
        col = BufferUtils.createFloatBuffer(MAX * 6 * 4);
        Mesh mesh = new Mesh();
        mesh.setBuffer(VertexBuffer.Type.Position, 3, pos);
        mesh.setBuffer(VertexBuffer.Type.TexCoord, 4, tex);
        mesh.setBuffer(VertexBuffer.Type.Color, 4, col);
        Material m = Smoke.material(assets);
        geom = new Geometry("haze", mesh);
        geom.setMaterial(m);
        geom.setQueueBucket(RenderQueue.Bucket.Transparent);
        geom.setCullHint(com.jme3.scene.Spatial.CullHint.Always);
        survey();
    }

    public Geometry geometry() {
        return geom;
    }

    public int count() {
        return count;
    }

    private void survey() {
        int max = BattleMap.VERTS - 1;
        for (int j = 0; j <= GRID; j++) {
            for (int i = 0; i <= GRID; i++) {
                int wet = 0, all = 0;
                for (int dz = -9; dz <= 9; dz += 3) {
                    for (int dx = -9; dx <= 9; dx += 3) {
                        int x = i * CELL + dx, z = j * CELL + dz;
                        if (x >= 0 && z >= 0 && x <= max && z <= max) {
                            all++;
                            wet += map.isWater(x, z) ? 1 : 0;
                        }
                    }
                }
                float share = all == 0 ? 0f : wet / (float) all;
                // Banks and narrow water most; the open sea has its own wind.
                float k = Math.min(1f, share * 3.5f) * (1f - 0.75f * Math.max(0f, (share - 0.6f) / 0.4f));
                float fen = i * CELL <= max && j * CELL <= max ? map.marshAt(i * CELL, j * CELL) : 0f;
                damp[j * (GRID + 1) + i] = Math.max(k, fen * 0.8f);
            }
        }
    }

    private float dampAt(float x, float z) {
        float gx = x / CELL, gz = z / CELL;
        int i = (int) Math.floor(gx), j = (int) Math.floor(gz);
        if (i < 0 || j < 0 || i >= GRID || j >= GRID) {
            return 0f;
        }
        float u = gx - i, v = gz - j;
        int o = j * (GRID + 1) + i;
        return (damp[o] * (1 - u) + damp[o + 1] * u) * (1 - v)
                + (damp[o + GRID + 1] * (1 - u) + damp[o + GRID + 2] * u) * v;
    }

    /** @param thick 0 none .. 1 a white morning */
    public void update(float time, float thick, Wind air, float x, float z, float zoom) {
        count = 0;
        if (thick <= 0.01f) {
            geom.setCullHint(com.jme3.scene.Spatial.CullHint.Always);
            return;
        }
        pos.clear();
        tex.clear();
        col.clear();
        Vector2f gone = air.air();
        // From high up fewer and broader banks do for the same mist.
        spread = Math.max(1f, zoom / 34f);
        int reach = (int) Math.ceil(zoom * 2.1f / CELL) + 1;
        int ci = (int) Math.floor((x - gone.x) / CELL), cj = (int) Math.floor((z - gone.y) / CELL);
        for (int ring = 0; ring <= reach && count < MAX; ring++) {
            for (int j = -ring; j <= ring; j++) {
                int step = Math.abs(j) == ring ? 1 : Math.max(1, ring * 2);
                for (int i = -ring; i <= ring && count < MAX; i += step) {
                    bank(ci + i, cj + j, gone, time, thick);
                }
            }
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
        geom.updateModelBound();
        geom.setCullHint(com.jme3.scene.Spatial.CullHint.Inherit);
    }

    private void bank(int i, int j, Vector2f gone, float time, float thick) {
        float a = hash(i, j, 0), b = hash(i, j, 1), c = hash(i, j, 2);
        float x = (i + a) * CELL + gone.x, z = (j + b) * CELL + gone.y;
        // It gathers and thins by itself, slowly.
        float swell = 0.65f + 0.35f * (float) Math.sin(time * (0.05f + 0.04f * c) + c * 40f);
        float kept = Math.max(0f, Math.min(1f, (1.25f / (spread * spread) - hash(i, j, 4)) / 0.25f));
        float k = dampAt(x, z) * thick * swell * kept;
        if (k < 0.04f) {
            return;
        }
        count++;
        float wide = (6.5f + 4.5f * c) * (0.4f + 0.6f * spread), high = wide * 0.40f;
        float y = Math.max(map.elevationAt(x, z), map.waterLine()) + 0.9f;
        // Drawn over what stands in it: far enough toward the eye that the
        // ground does not cut it off in a straight line.
        float lift = high * 1.1f + 1f;
        float px = x + TX * lift, py = y + TY * lift, pz = z + TZ * lift;
        float seed = hash(i, j, 3), age = 0.30f + 0.12f * (float) Math.sin(time * 0.06f + seed * 30f);
        float alpha = 0.34f * Math.min(1f, k * 1.2f);
        for (int q = 0; q < 6; q++) {
            float r = QX[q] * wide, u = QY[q] * high;
            pos.put(px + RX * r + UX * u).put(py + UY * u).put(pz + RZ * r + UZ * u);
            tex.put(QX[q]).put(QY[q]).put(seed).put(age);
            // Below nought: mist, not smoke.
            col.put(0.80f).put(0f).put(alpha).put(-1f);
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
