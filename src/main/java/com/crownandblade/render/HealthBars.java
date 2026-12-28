package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Settlement;
import com.crownandblade.world.Settlements;
import com.crownandblade.world.Unit;
import com.crownandblade.world.Warband;
import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.material.RenderState;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.VertexBuffer;
import com.jme3.util.BufferUtils;
import java.nio.FloatBuffer;
import java.util.List;

/**
 * Small health bars over the wounded, the way every real-time strategy game
 * since Red Alert has shown who is winning a melee at a glance. Only the
 * hurt get one, and only near the camera; a man at full strength carries
 * no clutter over his head. A captain's bar is wider and edged in gold.
 */
public final class HealthBars {

    private static final int MAX = 400;
    private static final float RX = 0.70710678f, RZ = -0.70710678f;
    private static final float UX = -0.44612f, UY = 0.77586f, UZ = -0.44612f;

    private final BattleMap map;
    private final Geometry geom;
    private final FloatBuffer pos, col;
    private int quads;

    public HealthBars(AssetManager assets, BattleMap map) {
        this.map = map;
        pos = BufferUtils.createFloatBuffer(MAX * 3 * 6 * 3 + 9);
        col = BufferUtils.createFloatBuffer(MAX * 3 * 6 * 4 + 12);
        pos.put(new float[9]).flip();
        col.put(new float[12]).flip();
        Mesh mesh = new Mesh();
        mesh.setBuffer(VertexBuffer.Type.Position, 3, pos);
        mesh.setBuffer(VertexBuffer.Type.Color, 4, col);
        mesh.updateBound();
        Material m = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
        m.setBoolean("VertexColor", true);
        m.getAdditionalRenderState().setBlendMode(RenderState.BlendMode.Alpha);
        m.getAdditionalRenderState().setDepthTest(false);
        m.getAdditionalRenderState().setDepthWrite(false);
        m.getAdditionalRenderState().setFaceCullMode(RenderState.FaceCullMode.Off);
        geom = new Geometry("health-bars", mesh);
        geom.setMaterial(m);
        // Drawn over the scene, like an interface element living in the world.
        geom.setQueueBucket(RenderQueue.Bucket.Transparent);
    }

    public Geometry geometry() {
        return geom;
    }

    public void update(List<Warband> bands, Settlements settlements, float focusX, float focusZ, float reach) {
        pos.clear();
        col.clear();
        pos.put(new float[9]);
        col.put(new float[12]);
        quads = 0;
        for (Warband b : bands) {
            if (!b.alive() || Math.abs(b.x() - focusX) > reach + 30f || Math.abs(b.z() - focusZ) > reach + 30f) {
                continue;
            }
            if (!b.captain.hidden) {
                bar(b.captain, true);
            }
            for (Warband.Soldier s : b.soldiers()) {
                if (!s.deserted && !s.hidden) {
                    bar(s, false);
                }
            }
        }
        for (Settlement s : settlements.all()) {
            if (s.alarm <= 0f || Math.abs(s.x - focusX) > reach + 30f || Math.abs(s.z - focusZ) > reach + 30f) {
                continue;
            }
            for (Settlement.Villager v : s.villagers) {
                if (v.militia) {
                    bar(v, false);
                }
            }
        }
        pos.flip();
        col.flip();
        Mesh m = geom.getMesh();
        m.getBuffer(VertexBuffer.Type.Position).updateData(pos);
        m.getBuffer(VertexBuffer.Type.Color).updateData(col);
        m.updateCounts();
        m.updateBound();
        m.clearCollisionData();
        geom.updateModelBound();
    }

    private void bar(Unit u, boolean captain) {
        if (!u.alive() || u.health >= u.maxHealth || quads + 3 > MAX * 3) {
            return;
        }
        float f = Math.max(0f, u.health / (float) u.maxHealth);
        float w = captain ? 0.85f : 0.6f, h = captain ? 0.13f : 0.10f;
        float y = Math.max(map.elevationAt(u.x, u.z), 0f) + (captain ? 3.3f + 0.45f * ((Warband.Captain) u).raised() : 2.75f) * WorldSprites.FIGURE_SCALE / 1.3f;
        float x = captain ? ((Warband.Captain) u).seenX() : u.x, z = captain ? ((Warband.Captain) u).seenZ() : u.z, yy = y;
        if (captain) {
            quad(x, yy, z, -w - 0.05f, w + 0.05f, -h - 0.05f, h + 0.05f, 0.85f, 0.68f, 0.25f, 0.9f);
        }
        quad(x, yy, z, -w, w, -h, h, 0.05f, 0.04f, 0.03f, 0.75f);
        float r = f < 0.5f ? 0.92f : 0.92f - (f - 0.5f) * 1.5f;
        float g = f < 0.5f ? 0.2f + f * 1.3f : 0.85f;
        quad(x, yy, z, -w + 0.03f, -w + 0.03f + (2 * w - 0.06f) * f, -h + 0.03f, h - 0.03f, r, g, 0.18f, 0.95f);
    }

    private void quad(float x, float y, float z, float l, float r, float b, float t,
                      float cr, float cg, float cb, float ca) {
        quads++;
        float[][] c = {{l, b}, {r, b}, {r, t}, {l, b}, {r, t}, {l, t}};
        for (float[] p : c) {
            pos.put(x + RX * p[0] + UX * p[1]).put(y + UY * p[1]).put(z + RZ * p[0] + UZ * p[1]);
            col.put(cr).put(cg).put(cb).put(ca);
        }
    }

    /** Kept as bright by night as by day. */
    public void setBlaze(float blaze) {
        geom.getMaterial().setColor("Color", new com.jme3.math.ColorRGBA(blaze, blaze, blaze, 1f));
    }
}
