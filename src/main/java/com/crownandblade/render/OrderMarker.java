package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.material.RenderState;
import com.jme3.math.ColorRGBA;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.VertexBuffer;
import com.jme3.util.BufferUtils;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * Where an order was sent: a ring on the ground that closes in on the spot
 * twice and fades, in the band's colour for a march and in red for an
 * attack. The acknowledgement every real-time strategy game since Red Alert
 * has given, and the one thing a click on a busy map most needs.
 */
public final class OrderMarker {

    private static final int SEGMENTS = 28;
    private static final float LIFE = 1.1f;
    private static final int MAX = 6;
    private static final int VERTS_PER = SEGMENTS * 6;

    private final BattleMap map;
    private final Geometry geom;
    private final FloatBuffer pos, col;
    /** The degenerate triangle that keeps the mesh from ever being empty. */
    private static final float[] ZERO9 = new float[9], ZERO12 = new float[12];
    private final List<float[]> marks = new ArrayList<>();
    private boolean drawnEmpty;
    private final float[] rim = new float[(SEGMENTS + 1) * 6];
    private static final float[] COS = new float[SEGMENTS + 1], SIN = new float[SEGMENTS + 1];

    static {
        for (int k = 0; k <= SEGMENTS; k++) {
            COS[k] = (float) Math.cos(k * Math.PI * 2 / SEGMENTS);
            SIN[k] = (float) Math.sin(k * Math.PI * 2 / SEGMENTS);
        }
    }

    public OrderMarker(AssetManager assets, BattleMap map) {
        this.map = map;
        pos = BufferUtils.createFloatBuffer(MAX * VERTS_PER * 3 + 9);
        col = BufferUtils.createFloatBuffer(MAX * VERTS_PER * 4 + 12);
        pos.put(new float[9]).flip();
        col.put(new float[12]).flip();
        Mesh mesh = new Mesh();
        mesh.setBuffer(VertexBuffer.Type.Position, 3, pos);
        mesh.setBuffer(VertexBuffer.Type.Color, 4, col);
        mesh.updateBound();
        Material m = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
        m.setBoolean("VertexColor", true);
        m.getAdditionalRenderState().setBlendMode(RenderState.BlendMode.Alpha);
        m.getAdditionalRenderState().setDepthWrite(false);
        m.getAdditionalRenderState().setFaceCullMode(RenderState.FaceCullMode.Off);
        geom = new Geometry("order-marker", mesh);
        geom.setMaterial(m);
        geom.setQueueBucket(RenderQueue.Bucket.Transparent);
    }

    public Geometry geometry() {
        return geom;
    }

    public void mark(float x, float z, ColorRGBA colour) {
        marks.add(new float[]{x, z, 0f, colour.r, colour.g, colour.b});
        while (marks.size() > MAX) {
            marks.remove(0);
        }
    }

    public void update(float tpf) {
        for (int i = marks.size() - 1; i >= 0; i--) {
            marks.get(i)[2] += tpf;
            if (marks.get(i)[2] > LIFE) {
                marks.remove(i);
            }
        }
        if (marks.isEmpty() && drawnEmpty) {
            return;
        }
        drawnEmpty = marks.isEmpty();
        pos.clear();
        col.clear();
        pos.put(ZERO9);
        col.put(ZERO12);
        for (float[] m : marks) {
            float t = m[2] / LIFE;
            // Two pulses closing in, the second one smaller.
            float pulse = (t * 2f) % 1f;
            float radius = (t < 0.5f ? 2.6f : 1.8f) * (1f - pulse) + 0.35f;
            float alpha = (1f - t) * 0.9f;
            float width = 0.14f;
            // Ground heights along the two rims, sampled once per segment
            // boundary instead of four times per quad.
            for (int k = 0; k <= SEGMENTS; k++) {
                float ix = m[0] + COS[k] * radius, iz = m[1] + SIN[k] * radius;
                float ox = m[0] + COS[k] * (radius + width), oz = m[1] + SIN[k] * (radius + width);
                rim[k * 6] = ix;
                rim[k * 6 + 1] = ground(ix, iz);
                rim[k * 6 + 2] = iz;
                rim[k * 6 + 3] = ox;
                rim[k * 6 + 4] = ground(ox, oz);
                rim[k * 6 + 5] = oz;
            }
            for (int k = 0; k < SEGMENTS; k++) {
                int i0 = k * 6, i1 = (k + 1) * 6;
                // in0, out0, out1, in0, out1, in1
                pos.put(rim, i0, 3).put(rim, i0 + 3, 3).put(rim, i1 + 3, 3);
                pos.put(rim, i0, 3).put(rim, i1 + 3, 3).put(rim, i1, 3);
                for (int v = 0; v < 6; v++) {
                    col.put(m[3]).put(m[4]).put(m[5]).put(alpha);
                }
            }
        }
        pos.flip();
        col.flip();
        Mesh mesh = geom.getMesh();
        mesh.getBuffer(VertexBuffer.Type.Position).updateData(pos);
        mesh.getBuffer(VertexBuffer.Type.Color).updateData(col);
        mesh.updateCounts();
        mesh.updateBound();
        mesh.clearCollisionData();
        geom.updateModelBound();
    }

    private float ground(float x, float z) {
        return Math.max(map.elevationAt(x, z), 0f) + 0.08f;
    }
}
