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
 * Smoke from chimneys, campfires and burning roofs, as soft blended puffs.
 *
 * The puffs used to be baked sprites, which the sprite shader can only fade
 * by dithering: from close up the smoke was a cloud of loose pixels. These
 * are drawn like the marching dust - a disc whose alpha falls to nothing at
 * the rim - so a column of smoke is actually soft.
 *
 * Nothing is simulated: each column is a function of time, worked out every
 * frame from where its fire is. A puff is born at the vent, swells, drifts
 * downwind and thins away, and the next one is already rising behind it.
 */
public final class Smoke {

    private static final int MAX_PUFFS = 900;
    private static final int SEGMENTS = 9;
    private static final float RX = 0.70710678f, RZ = -0.70710678f;
    private static final float UX = -0.44612f, UY = 0.77586f, UZ = -0.44612f;
    private static final float[] COS = new float[SEGMENTS + 1], SIN = new float[SEGMENTS + 1];
    private static final float[] ZERO9 = new float[9], ZERO12 = new float[12];

    static {
        for (int k = 0; k <= SEGMENTS; k++) {
            COS[k] = (float) Math.cos(k * Math.PI * 2 / SEGMENTS);
            SIN[k] = (float) Math.sin(k * Math.PI * 2 / SEGMENTS);
        }
    }

    private final Geometry geom;
    private final FloatBuffer pos, col;
    private int puffs;
    private boolean drawnEmpty;
    private float wind = 0.2f;

    public Smoke(AssetManager assets) {
        pos = BufferUtils.createFloatBuffer(MAX_PUFFS * SEGMENTS * 9 + 9);
        col = BufferUtils.createFloatBuffer(MAX_PUFFS * SEGMENTS * 12 + 12);
        pos.put(ZERO9).flip();
        col.put(ZERO12).flip();
        Mesh mesh = new Mesh();
        mesh.setBuffer(VertexBuffer.Type.Position, 3, pos);
        mesh.setBuffer(VertexBuffer.Type.Color, 4, col);
        mesh.updateBound();
        Material m = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
        m.setBoolean("VertexColor", true);
        m.getAdditionalRenderState().setBlendMode(RenderState.BlendMode.Alpha);
        m.getAdditionalRenderState().setDepthWrite(false);
        m.getAdditionalRenderState().setFaceCullMode(RenderState.FaceCullMode.Off);
        geom = new Geometry("smoke", mesh);
        geom.setMaterial(m);
        geom.setQueueBucket(RenderQueue.Bucket.Transparent);
    }

    public Geometry geometry() {
        return geom;
    }

    /** 0 calm .. 1 a gale. */
    public void setWind(float wind) {
        this.wind = wind;
    }

    public void begin() {
        puffs = 0;
        pos.clear();
        col.clear();
        pos.put(ZERO9);
        col.put(ZERO12);
    }

    /**
     * One rising column.
     *
     * @param seed     keeps neighbouring chimneys out of step
     * @param count    puffs in the column at once
     * @param scale    size of a puff at birth
     * @param opacity  how thick the smoke is
     * @param grey     its colour: pale for a hearth, dark for a burning roof
     */
    public void column(float x, float y, float z, float time, float seed, int count,
                       float scale, float opacity, float grey) {
        float lean = 0.6f + wind * 4.5f;
        float rise = (5.5f - wind * 3f) * Math.max(0.6f, scale);
        for (int k = 0; k < count && puffs < MAX_PUFFS; k++) {
            float phase = (time * (0.22f + wind * 0.2f) + seed + k / (float) count) % 1f;
            // A little sideways waver, different for every puff.
            float waver = (float) Math.sin((seed * 7f + k) * 2.3f + time * 0.9f) * 0.25f * phase;
            float px = x + phase * lean + waver;
            float pz = z - phase * lean * 0.3f + waver * 0.5f;
            float py = y + phase * rise;
            float rad = scale * (0.35f + phase * (1.1f + wind * 0.6f));
            // Fades in over the first moments, then thins out as it climbs.
            float a = opacity * (phase < 0.12f ? phase / 0.12f : 1f - (phase - 0.12f) / 0.88f);
            float g = grey + (1f - grey) * 0.25f * phase;
            puff(px, py, pz, rad, g, a);
        }
    }

    private void puff(float x, float y, float z, float rad, float grey, float alpha) {
        puffs++;
        for (int k = 0; k < SEGMENTS; k++) {
            float c0 = COS[k] * rad, s0 = SIN[k] * rad;
            float c1 = COS[k + 1] * rad, s1 = SIN[k + 1] * rad;
            pos.put(x).put(y).put(z);
            pos.put(x + RX * c0 + UX * s0).put(y + UY * s0).put(z + RZ * c0 + UZ * s0);
            pos.put(x + RX * c1 + UX * s1).put(y + UY * s1).put(z + RZ * c1 + UZ * s1);
            col.put(grey).put(grey).put(grey * 0.98f).put(alpha);
            col.put(grey).put(grey).put(grey * 0.98f).put(0f);
            col.put(grey).put(grey).put(grey * 0.98f).put(0f);
        }
    }

    public void end() {
        pos.flip();
        col.flip();
        if (puffs == 0 && drawnEmpty) {
            return;
        }
        drawnEmpty = puffs == 0;
        Mesh m = geom.getMesh();
        m.getBuffer(VertexBuffer.Type.Position).updateData(pos);
        m.getBuffer(VertexBuffer.Type.Color).updateData(col);
        m.updateCounts();
        m.updateBound();
        m.clearCollisionData();
        geom.updateModelBound();
    }
}
