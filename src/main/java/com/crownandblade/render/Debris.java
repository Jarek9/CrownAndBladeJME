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
 * Bits knocked loose in a fight: chips off a spear shaft or a shield rim,
 * clods of earth where a man goes down or an arrow strikes the ground,
 * a spray of snow in winter, of water at a ford. Small tumbling flecks
 * that arc out, bounce once and lie a moment before they fade - the
 * opposite of the sparks, which glow; these are matter, so they are
 * blended, not added, and show dark against light ground.
 */
public final class Debris {

    /** What flies: its colour, weight and how long it lies. */
    public enum Kind { SPLINTER, EARTH, MUD, SNOW, WATER,
        /** Bits of straw, light, that hang a moment and drift down. */
        CHAFF,
        BLOOD }

    private static final int MAX = 600;
    private static final float RX = 0.70710678f, RZ = -0.70710678f;
    private static final float UX = -0.44612f, UY = 0.77586f, UZ = -0.44612f;

    private final float[] x = new float[MAX], y = new float[MAX], z = new float[MAX];
    private final float[] vx = new float[MAX], vy = new float[MAX], vz = new float[MAX];
    private final float[] age = new float[MAX], life = new float[MAX], size = new float[MAX];
    private final float[] spin = new float[MAX], turn = new float[MAX], floor = new float[MAX];
    private final float[] r = new float[MAX], g = new float[MAX], b = new float[MAX];
    private final boolean[] landed = new boolean[MAX];
    private int count;
    private final Random rng = new Random(29);
    private final BattleMap map;
    private final Geometry geom;
    private final FloatBuffer pos, col;

    public Debris(AssetManager assets, BattleMap map) {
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
        m.getAdditionalRenderState().setBlendMode(RenderState.BlendMode.Alpha);
        m.getAdditionalRenderState().setDepthWrite(false);
        m.getAdditionalRenderState().setFaceCullMode(RenderState.FaceCullMode.Off);
        geom = new Geometry("debris", mesh);
        geom.setMaterial(m);
        geom.setQueueBucket(RenderQueue.Bucket.Transparent);
    }

    public Geometry geometry() {
        return geom;
    }

    /**
     * A burst of n flecks of the given kind from a point, thrown from the
     * given height above the ground (chest height for a blow, ankle height
     * for a fall or a strike in the dirt).
     */
    public void burst(Kind kind, float cx, float cz, float height, int n) {
        float ground = Math.max(map.elevationAt(cx, cz), kind == Kind.WATER ? map.waterLine() : -1e9f);
        for (int k = 0; k < n && count < MAX; k++) {
            int i = count++;
            x[i] = cx + (rng.nextFloat() - 0.5f) * 0.6f;
            z[i] = cz + (rng.nextFloat() - 0.5f) * 0.6f;
            y[i] = ground + height + rng.nextFloat() * 0.3f;
            floor[i] = ground + 0.05f;
            double a = rng.nextFloat() * Math.PI * 2;
            float sp, up;
            switch (kind) {
                case SPLINTER:
                    sp = 1.6f + rng.nextFloat() * 2.6f;
                    up = 1.5f + rng.nextFloat() * 2.5f;
                    size[i] = 0.07f + rng.nextFloat() * 0.06f;
                    tint(i, 0.62f, 0.47f, 0.28f, 0.12f);
                    life[i] = 1.4f + rng.nextFloat() * 0.8f;
                    break;
                case SNOW:
                    sp = 1.0f + rng.nextFloat() * 1.8f;
                    up = 2.0f + rng.nextFloat() * 2.2f;
                    size[i] = 0.08f + rng.nextFloat() * 0.08f;
                    tint(i, 0.94f, 0.96f, 1.0f, 0.04f);
                    life[i] = 0.7f + rng.nextFloat() * 0.5f;
                    break;
                case WATER:
                    sp = 0.8f + rng.nextFloat() * 1.6f;
                    up = 2.6f + rng.nextFloat() * 2.4f;
                    size[i] = 0.05f + rng.nextFloat() * 0.05f;
                    tint(i, 0.78f, 0.86f, 0.92f, 0.05f);
                    life[i] = 0.5f + rng.nextFloat() * 0.3f;
                    break;
                case BLOOD:
                    sp = 0.8f + rng.nextFloat() * 2.0f;
                    up = 0.8f + rng.nextFloat() * 1.6f;
                    size[i] = 0.035f + rng.nextFloat() * 0.035f;
                    tint(i, 0.46f, 0.07f, 0.06f, 0.05f);
                    life[i] = 0.5f + rng.nextFloat() * 0.4f;
                    break;
                case CHAFF:
                    sp = 0.5f + rng.nextFloat() * 1.3f;
                    up = 1.8f + rng.nextFloat() * 1.8f;
                    size[i] = 0.05f + rng.nextFloat() * 0.05f;
                    tint(i, 0.86f, 0.74f, 0.40f, 0.08f);
                    life[i] = 1.0f + rng.nextFloat() * 0.7f;
                    break;
                case MUD:
                    sp = 1.0f + rng.nextFloat() * 1.8f;
                    up = 1.6f + rng.nextFloat() * 2.0f;
                    size[i] = 0.07f + rng.nextFloat() * 0.07f;
                    tint(i, 0.30f, 0.23f, 0.15f, 0.06f);
                    life[i] = 1.6f + rng.nextFloat() * 0.8f;
                    break;
                case EARTH:
                default:
                    sp = 1.0f + rng.nextFloat() * 2.0f;
                    up = 1.4f + rng.nextFloat() * 2.0f;
                    size[i] = 0.06f + rng.nextFloat() * 0.07f;
                    tint(i, 0.42f, 0.34f, 0.22f, 0.08f);
                    life[i] = 1.2f + rng.nextFloat() * 0.8f;
                    break;
            }
            vx[i] = (float) Math.cos(a) * sp;
            vz[i] = (float) Math.sin(a) * sp;
            vy[i] = up;
            age[i] = 0f;
            spin[i] = rng.nextFloat() * 6.28f;
            turn[i] = (rng.nextFloat() - 0.5f) * 24f;
            landed[i] = false;
        }
    }

    private void tint(int i, float cr, float cg, float cb, float vary) {
        float v = (rng.nextFloat() - 0.5f) * 2f * vary;
        r[i] = cr + v;
        g[i] = cg + v;
        b[i] = cb + v;
    }

    public void update(float tpf) {
        tpf = Math.min(tpf, 0.1f);
        for (int i = count - 1; i >= 0; i--) {
            age[i] += tpf;
            if (age[i] >= life[i]) {
                remove(i);
                continue;
            }
            if (!landed[i]) {
                vy[i] -= 16f * tpf;
                x[i] += vx[i] * tpf;
                y[i] += vy[i] * tpf;
                z[i] += vz[i] * tpf;
                spin[i] += turn[i] * tpf;
                if (y[i] <= floor[i] && vy[i] < 0f) {
                    // One small bounce, then it lies where it fell.
                    if (Math.abs(vy[i]) > 2.5f) {
                        vy[i] *= -0.25f;
                        vx[i] *= 0.4f;
                        vz[i] *= 0.4f;
                        turn[i] *= 0.4f;
                    } else {
                        landed[i] = true;
                    }
                    y[i] = floor[i];
                }
            }
        }
        pos.clear();
        col.clear();
        pos.put(new float[9]);
        col.put(new float[12]);
        for (int i = 0; i < count; i++) {
            float t = age[i] / life[i];
            float a = 1f - smooth(0.6f, 1f, t);
            float s = size[i];
            // A fleck turned about its own middle: a thin chip, not a square.
            float c = (float) Math.cos(spin[i]), sn = (float) Math.sin(spin[i]);
            float lx = s * 1.6f, ly = s * 0.6f;
            float[][] q = {{-lx, -ly}, {lx, -ly}, {lx, ly}, {-lx, -ly}, {lx, ly}, {-lx, ly}};
            for (float[] p : q) {
                float u = p[0] * c - p[1] * sn, v = p[0] * sn + p[1] * c;
                pos.put(x[i] + RX * u + UX * v).put(y[i] + UY * v).put(z[i] + RZ * u + UZ * v);
                col.put(Smoke.linear(r[i])).put(Smoke.linear(g[i])).put(Smoke.linear(b[i])).put(a);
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

    private void remove(int i) {
        count--;
        x[i] = x[count];
        y[i] = y[count];
        z[i] = z[count];
        vx[i] = vx[count];
        vy[i] = vy[count];
        vz[i] = vz[count];
        age[i] = age[count];
        life[i] = life[count];
        size[i] = size[count];
        spin[i] = spin[count];
        turn[i] = turn[count];
        floor[i] = floor[count];
        r[i] = r[count];
        g[i] = g[count];
        b[i] = b[count];
        landed[i] = landed[count];
    }

    private static float smooth(float e0, float e1, float v) {
        float t = Math.max(0f, Math.min(1f, (v - e0) / (e1 - e0)));
        return t * t * (3f - 2f * t);
    }
}
