package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.VertexBuffer;
import com.jme3.util.BufferUtils;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;
import java.util.Random;

/**
 * Sparks where steel meets steel: a flash where the blades met, and needles
 * of light thrown out of it that arc down, skip off the ground and die.
 * Drawn with the fire's shader (Flame.frag), so they glow against the ground. A melee seen from far off twinkles - which
 * is how the eye finds the fighting on a big map.
 */
public final class Sparks {

    private static final int MAX = 1600;
    private static final float RX = 0.70710678f, RZ = -0.70710678f;
    private static final float UX = -0.44612f, UY = 0.77586f, UZ = -0.44612f;

    private final float[] x = new float[MAX], y = new float[MAX], z = new float[MAX];
    private final float[] vx = new float[MAX], vy = new float[MAX], vz = new float[MAX];
    private final float[] age = new float[MAX], life = new float[MAX];
    /** Pull per second; none marks a flash. */
    private final float[] fall = new float[MAX];
    private final float[] thick = new float[MAX];
    private final Material material;
    private int count;
    private final Random rng = new Random(17);
    private final BattleMap map;
    private final Geometry geom;
    private final FloatBuffer pos, tex;

    public Sparks(AssetManager assets, BattleMap map) {
        this.map = map;
        pos = BufferUtils.createFloatBuffer(MAX * 4 * 3);
        tex = BufferUtils.createFloatBuffer(MAX * 4 * 4);
        ShortBuffer idx = BufferUtils.createShortBuffer(MAX * 6);
        for (int i = 0; i < MAX; i++) {
            short b = (short) (i * 4);
            idx.put(b).put((short) (b + 1)).put((short) (b + 2));
            idx.put(b).put((short) (b + 2)).put((short) (b + 3));
        }
        idx.flip();
        Mesh mesh = new Mesh();
        mesh.setBuffer(VertexBuffer.Type.Position, 3, pos);
        mesh.setBuffer(VertexBuffer.Type.TexCoord, 4, tex);
        mesh.setBuffer(VertexBuffer.Type.Index, 3, idx);
        mesh.getBuffer(VertexBuffer.Type.Position).setUsage(VertexBuffer.Usage.Stream);
        mesh.getBuffer(VertexBuffer.Type.TexCoord).setUsage(VertexBuffer.Usage.Stream);
        material = new Material(assets, "MatDefs/Flame.j3md");
        material.setFloat("Time", 0f);
        geom = new Geometry("sparks", mesh);
        geom.setMaterial(material);
        geom.setCullHint(com.jme3.scene.Spatial.CullHint.Never);
        geom.setQueueBucket(RenderQueue.Bucket.Transparent);
        draw();
    }

    public Geometry geometry() {
        return geom;
    }

    /** A clash at a point on the ground: sparks thrown up from chest height. */
    public void clash(float cx, float cz) {
        float base = Math.max(map.elevationAt(cx, cz), 0f) + 1.5f + rng.nextFloat() * 0.35f;
        float hx = cx + (rng.nextFloat() - 0.5f) * 0.6f, hz = cz + (rng.nextFloat() - 0.5f) * 0.6f;
        if (count < MAX) {
            int i = add(hx, base, hz, 0.09f + rng.nextFloat() * 0.05f, 0f, 0.26f + rng.nextFloat() * 0.22f);
            vx[i] = vy[i] = vz[i] = 0f;
        }
        // Struck off along the blade: most of them the one way, a few anywhere.
        double way = rng.nextFloat() * Math.PI * 2;
        int n = 7 + rng.nextInt(8);
        for (int k = 0; k < n && count < MAX; k++) {
            float own = rng.nextFloat();
            int i = add(hx, base, hz, 0.22f + 0.45f * own * own, 18f, 0.022f + 0.022f * rng.nextFloat());
            double a = way + (k % 4 == 0 ? rng.nextFloat() * Math.PI * 2 : (rng.nextGaussian() * 0.55));
            float sp = 2.5f + rng.nextFloat() * 5.5f;
            vx[i] = (float) Math.cos(a) * sp;
            vz[i] = (float) Math.sin(a) * sp;
            vy[i] = 1.5f + rng.nextFloat() * 4.8f;
        }
    }

    private int add(float px, float py, float pz, float lasts, float pull, float wide) {
        int i = count++;
        x[i] = px;
        y[i] = py;
        z[i] = pz;
        age[i] = 0f;
        life[i] = lasts;
        fall[i] = pull;
        thick[i] = wide;
        return i;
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
                thick[i] = thick[count];
                continue;
            }
            vy[i] -= fall[i] * tpf;
            x[i] += vx[i] * tpf;
            y[i] += vy[i] * tpf;
            z[i] += vz[i] * tpf;
            if (vy[i] < 0f && fall[i] > 0f) {
                float ground = Math.max(map.elevationAt(x[i], z[i]), 0f) + 0.04f;
                if (y[i] < ground) {
                    // Skips on, slower and lower.
                    y[i] = ground;
                    vy[i] *= -0.38f;
                    vx[i] *= 0.6f;
                    vz[i] *= 0.6f;
                }
            }
        }
        draw();
    }

    private void draw() {
        if (count == 0 && drawnEmpty) {
            return;
        }
        drawnEmpty = count == 0;
        pos.clear();
        tex.clear();
        for (int i = 0; i < count; i++) {
            float t = age[i] / life[i];
            if (fall[i] == 0f) {
                Flames.square(pos, tex, x[i], y[i], z[i], thick[i] * (0.7f + 0.6f * t), Flames.FLASH - (i * 0.37f) % 0.9f, 1f - t * t);
                continue;
            }
            // Along its path on the screen, the longer the faster it goes.
            float sx = vx[i] * RX + vz[i] * RZ, sy = vy[i] * UY + vx[i] * UX + vz[i] * UZ;
            float sl = (float) Math.max(1e-3, Math.hypot(sx, sy));
            Flames.streak(pos, tex, x[i], y[i], z[i], sx / sl, sy / sl, thick[i] * 2.4f * (1f - 0.4f * t), 0.16f + Math.min(0.55f, sl * 0.060f), Flames.SPARK, 1f - t);
        }
        if (count == 0) {
            for (int k = 0; k < 4; k++) {
                pos.put(0f).put(-1000f).put(0f);
                tex.put(0f).put(0f).put(0f).put(0f);
            }
        }
        pos.flip();
        tex.flip();
        Mesh m = geom.getMesh();
        m.getBuffer(VertexBuffer.Type.Position).updateData(pos);
        m.getBuffer(VertexBuffer.Type.TexCoord).updateData(tex);
        // Sent again with its new length: see Flames.end.
        VertexBuffer index = m.getBuffer(VertexBuffer.Type.Index);
        index.getData().limit(Math.max(1, count) * 6);
        index.setUpdateNeeded();
        m.updateCounts();
        m.updateBound();
    }

    private boolean drawnEmpty;

    /** How much brighter than by day sparks are drawn; see Daylight. */
    public void setBlaze(float blaze) {
        material.setFloat("Blaze", blaze);
    }
}
