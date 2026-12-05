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
import java.util.Random;

/**
 * Sparks where steel meets steel: a few bright points thrown out of a clash
 * that arc down and die in a fraction of a second. Added, not blended, so
 * they glow against the ground. A melee seen from far off twinkles - which
 * is how the eye finds the fighting on a big map.
 */
public final class Sparks {

    private static final int MAX = 700;
    private static final float RX = 0.70710678f, RZ = -0.70710678f;
    private static final float UX = -0.44612f, UY = 0.77586f, UZ = -0.44612f;

    private final float[] x = new float[MAX], y = new float[MAX], z = new float[MAX];
    private final float[] vx = new float[MAX], vy = new float[MAX], vz = new float[MAX];
    private final float[] age = new float[MAX], life = new float[MAX];
    /** Pull per second: steel sparks fall, embers float up on the fire's heat. */
    private final float[] fall = new float[MAX];
    /** 0 a spark from steel, 1 an ember from a fire. */
    private final float[] kind = new float[MAX];
    private int count;
    private final Random rng = new Random(17);
    private final BattleMap map;
    private final Geometry geom;
    private final FloatBuffer pos, col;

    public Sparks(AssetManager assets, BattleMap map) {
        this.map = map;
        pos = BufferUtils.createFloatBuffer(MAX * 6 * 3 + 9);
        col = BufferUtils.createFloatBuffer(MAX * 6 * 4 + 12);
        pos.put(new float[9]).flip();
        col.put(new float[12]).flip();
        Mesh mesh = new Mesh();
        mesh.setBuffer(VertexBuffer.Type.Position, 3, pos);
        mesh.setBuffer(VertexBuffer.Type.Color, 4, col);
        mesh.updateBound();
        Material m = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
        m.setBoolean("VertexColor", true);
        m.getAdditionalRenderState().setBlendMode(RenderState.BlendMode.Additive);
        m.getAdditionalRenderState().setDepthWrite(false);
        m.getAdditionalRenderState().setFaceCullMode(RenderState.FaceCullMode.Off);
        geom = new Geometry("sparks", mesh);
        geom.setMaterial(m);
        geom.setQueueBucket(RenderQueue.Bucket.Transparent);
    }

    public Geometry geometry() {
        return geom;
    }

    /** A clash at a point on the ground: sparks thrown up from chest height. */
    public void clash(float cx, float cz) {
        int n = 4 + rng.nextInt(4);
        float base = Math.max(map.elevationAt(cx, cz), 0f) + 1.5f;
        for (int k = 0; k < n && count < MAX; k++) {
            int i = count++;
            x[i] = cx + (rng.nextFloat() - 0.5f) * 0.8f;
            z[i] = cz + (rng.nextFloat() - 0.5f) * 0.8f;
            y[i] = base + rng.nextFloat() * 0.4f;
            double a = rng.nextFloat() * Math.PI * 2;
            float sp = 3f + rng.nextFloat() * 4f;
            vx[i] = (float) Math.cos(a) * sp;
            vz[i] = (float) Math.sin(a) * sp;
            vy[i] = 2f + rng.nextFloat() * 4f;
            age[i] = 0f;
            life[i] = 0.25f + rng.nextFloat() * 0.25f;
            fall[i] = 18f;
            kind[i] = 0f;
        }
    }

    /**
     * Embers off a burning roof: carried up on the heat, drifting with the
     * wind, glowing and fading as they cool.
     */
    public void ember(float cx, float cy, float cz, float wind) {
        if (count >= MAX) {
            return;
        }
        int i = count++;
        x[i] = cx + (rng.nextFloat() - 0.5f) * 2.2f;
        z[i] = cz + (rng.nextFloat() - 0.5f) * 2.2f;
        y[i] = cy + rng.nextFloat() * 0.8f;
        vx[i] = wind * 2.2f + (rng.nextFloat() - 0.5f) * 0.9f;
        vz[i] = -wind * 0.7f + (rng.nextFloat() - 0.5f) * 0.9f;
        vy[i] = 2.2f + rng.nextFloat() * 2.4f;
        age[i] = 0f;
        life[i] = 1.0f + rng.nextFloat() * 1.6f;
        fall[i] = 1.2f;
        kind[i] = 1f;
    }

    public void update(float tpf) {
        tpf = Math.min(tpf, 0.1f);
        for (int i = count - 1; i >= 0; i--) {
            age[i] += tpf;
            if (age[i] >= life[i]) {
                count--;
                x[i] = x[count];
                y[i] = y[count];
                z[i] = z[count];
                vx[i] = vx[count];
                vy[i] = vy[count];
                vz[i] = vz[count];
                age[i] = age[count];
                life[i] = life[count];
                fall[i] = fall[count];
                kind[i] = kind[count];
                continue;
            }
            vy[i] -= fall[i] * tpf;
            if (kind[i] > 0f) {
                // An ember wanders as the hot air eddies round it.
                vx[i] += (float) Math.sin((age[i] + i) * 5.0) * 1.2f * tpf;
                vz[i] += (float) Math.cos((age[i] + i * 0.7) * 4.3) * 1.2f * tpf;
            }
            x[i] += vx[i] * tpf;
            y[i] += vy[i] * tpf;
            z[i] += vz[i] * tpf;
        }
        pos.clear();
        col.clear();
        pos.put(new float[9]);
        col.put(new float[12]);
        for (int i = 0; i < count; i++) {
            float t = age[i] / life[i];
            if (kind[i] > 0f) {
                // An ember: a tiny glowing point, flickering, red as it cools.
                float flick = 0.7f + 0.3f * (float) Math.sin(age[i] * 23.0 + i);
                float e = 0.05f * (1f - t * 0.4f);
                float b = (1f - t) * flick;
                float er = b, eg = (0.62f - 0.45f * t) * b, eb = 0.12f * (1f - t) * b;
                float[][] q = {{-e, -e}, {e, -e}, {e, e}, {-e, -e}, {e, e}, {-e, e}};
                for (float[] c : q) {
                    pos.put(x[i] + RX * c[0] + UX * c[1]).put(y[i] + UY * c[1]).put(z[i] + RZ * c[0] + UZ * c[1]);
                    col.put(er).put(eg).put(eb).put(1f);
                }
                continue;
            }
            float s = 0.09f * (1f - t * 0.5f);
            // A short streak along the spark's path on screen.
            float sx = vx[i] * RX + vz[i] * RZ, sy = vy[i] * UY + vx[i] * UX + vz[i] * UZ;
            float sl = (float) Math.max(1e-3, Math.hypot(sx, sy));
            float ax = sx / sl * 0.22f, ay = sy / sl * 0.22f;
            float b = 1f - t;
            float r = 1f * b, g = (0.85f - 0.4f * t) * b, bl = (0.45f - 0.4f * t) * b;
            float[][] corners = {{-ax - s, -ay - s}, {ax + s, ay - s}, {ax + s, ay + s},
                {-ax - s, -ay - s}, {ax + s, ay + s}, {-ax - s, -ay + s}};
            for (float[] c : corners) {
                pos.put(x[i] + RX * c[0] + UX * c[1]).put(y[i] + UY * c[1]).put(z[i] + RZ * c[0] + UZ * c[1]);
                col.put(r).put(g).put(bl).put(1f);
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
}
