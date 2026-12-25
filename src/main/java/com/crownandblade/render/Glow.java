package com.crownandblade.render;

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
 * Firelight on the ground: a warm pool round every camp fire and burning
 * roof, flickering with the flames. Drawn additively, as light is, so it
 * warms whatever it falls on - grass, the men sitting round, the snow -
 * without painting over it.
 */
public final class Glow {

    private static final int MAX = 120;
    private static final int SEGMENTS = 16;
    private static final float[] COS = new float[SEGMENTS + 1], SIN = new float[SEGMENTS + 1];
    private static final float[] ZERO9 = new float[9], ZERO12 = new float[12];

    static {
        for (int k = 0; k <= SEGMENTS; k++) {
            COS[k] = (float) Math.cos(k * Math.PI * 2 / SEGMENTS);
            SIN[k] = (float) Math.sin(k * Math.PI * 2 / SEGMENTS);
        }
    }

    /** Most fires that light figures and walls; the shader has this many (Sprite.vert). */
    public static final int LIGHTS = 8;
    /** How much farther than its pool on the ground a fire is seen on what stands round it. */
    private static final float CAST = 2.1f;

    private final com.jme3.math.Vector4f[] lights = new com.jme3.math.Vector4f[LIGHTS];
    private final float[] worth = new float[LIGHTS];
    private int lit;
    private float eyeX, eyeZ;

    private final Geometry geom;
    private final FloatBuffer pos, col;
    private int pools;
    private boolean drawnEmpty;

    public Glow(AssetManager assets) {
        for (int i = 0; i < LIGHTS; i++) {
            lights[i] = new com.jme3.math.Vector4f();
        }
        pos = BufferUtils.createFloatBuffer(MAX * SEGMENTS * 9 + 9);
        col = BufferUtils.createFloatBuffer(MAX * SEGMENTS * 12 + 12);
        pos.put(ZERO9).flip();
        col.put(ZERO12).flip();
        Mesh mesh = new Mesh();
        mesh.setBuffer(VertexBuffer.Type.Position, 3, pos);
        mesh.setBuffer(VertexBuffer.Type.Color, 4, col);
        mesh.updateBound();
        Material m = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
        m.setBoolean("VertexColor", true);
        m.getAdditionalRenderState().setBlendMode(RenderState.BlendMode.AlphaAdditive);
        m.getAdditionalRenderState().setDepthWrite(false);
        m.getAdditionalRenderState().setFaceCullMode(RenderState.FaceCullMode.Off);
        // Laid on uneven ground, a flat disc dips under the slope in places;
        // pulled toward the camera it stays on top.
        m.getAdditionalRenderState().setPolyOffset(-2f, -2f);
        geom = new Geometry("firelight", mesh);
        geom.setMaterial(m);
        geom.setQueueBucket(RenderQueue.Bucket.Transparent);
    }

    public Geometry geometry() {
        return geom;
    }

    /** @param x,z the middle of the view: with too many fires, the ones near it count */
    public void begin(float x, float z) {
        eyeX = x;
        eyeZ = z;
        lit = 0;
        pools = 0;
        pos.clear();
        col.clear();
        pos.put(ZERO9);
        col.put(ZERO12);
    }

    /**
     * One pool of light.
     *
     * @param y        ground height at the fire
     * @param radius   how far the light reaches
     * @param strength 0..1
     * @param seed     keeps neighbouring fires out of step
     */
    public void pool(float x, float y, float z, float radius, float strength, float time, float seed) {
        if (pools >= MAX) {
            return;
        }
        pools++;
        // Two flickers that never line up: the quick lick of the flames and
        // the slower breathing of the embers.
        float flicker = 1f + 0.07f * (float) Math.sin(time * 13.0 + seed * 17.0)
                + 0.05f * (float) Math.sin(time * 5.3 + seed * 5.0);
        float r = radius * flicker;
        float a = strength * (0.85f + 0.15f * flicker);
        light(x, y, z, radius * CAST, Math.min(0.99f, strength * flicker));
        float cy = y + 0.12f;
        for (int k = 0; k < SEGMENTS; k++) {
            pos.put(x).put(cy).put(z);
            pos.put(x + COS[k] * r).put(cy).put(z + SIN[k] * r);
            pos.put(x + COS[k + 1] * r).put(cy).put(z + SIN[k + 1] * r);
            // Linear light: firelight is this orange once the screen has it.
            col.put(1.25f).put(0.38f).put(0.06f).put(a);
            col.put(0.9f).put(0.2f).put(0.02f).put(0f);
            col.put(0.9f).put(0.2f).put(0.02f).put(0f);
        }
    }

    /** Keeps the fire if it is among the brightest seen from the middle of the view. */
    private void light(float x, float y, float z, float reach, float strength) {
        float dx = x - eyeX, dz = z - eyeZ;
        float w = strength * reach * reach / (60f + dx * dx + dz * dz);
        int at = lit;
        if (lit == LIGHTS) {
            at = 0;
            for (int i = 1; i < LIGHTS; i++) {
                if (worth[i] < worth[at]) {
                    at = i;
                }
            }
            if (worth[at] >= w) {
                return;
            }
        } else {
            lit++;
        }
        worth[at] = w;
        // Reach in eighths before the point, strength after it.
        lights[at].set(x, y + 1f, z, (float) Math.floor(reach * 8f) + Math.max(0f, strength));
    }

    public com.jme3.math.Vector4f[] lights() {
        return lights;
    }

    public int lit() {
        return lit;
    }

    public void end() {
        pos.flip();
        col.flip();
        if (pools == 0 && drawnEmpty) {
            return;
        }
        drawnEmpty = pools == 0;
        Mesh m = geom.getMesh();
        m.getBuffer(VertexBuffer.Type.Position).updateData(pos);
        m.getBuffer(VertexBuffer.Type.Color).updateData(col);
        m.updateCounts();
        m.updateBound();
        m.clearCollisionData();
        geom.updateModelBound();
    }
}
