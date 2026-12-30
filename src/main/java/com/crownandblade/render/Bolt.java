package com.crownandblade.render;

import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.VertexBuffer;
import com.jme3.util.BufferUtils;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.Random;

/**
 * A stroke of lightning come down in the view: a crooked thread from the
 * clouds to the ground with side branches that end in the air. Drawn anew
 * for every stroke, and shining only as long as the light of it lies on
 * the land (see Storm). It harms nothing; it is there to be seen.
 */
public final class Bolt {

    private static final int MOST = 420;
    private static final float RX = 0.70710678f, RZ = -0.70710678f;

    private final Geometry geom;
    private final Material material;
    private final FloatBuffer pos, tex;
    private final Random rng = new Random();
    private int count;

    public Bolt(AssetManager assets) {
        pos = BufferUtils.createFloatBuffer(MOST * 4 * 3);
        tex = BufferUtils.createFloatBuffer(MOST * 4 * 4);
        IntBuffer idx = BufferUtils.createIntBuffer(MOST * 6);
        for (int i = 0; i < MOST; i++) {
            int b = i * 4;
            idx.put(b).put(b + 1).put(b + 2).put(b).put(b + 2).put(b + 3);
        }
        idx.flip();
        Mesh mesh = new Mesh();
        mesh.setBuffer(VertexBuffer.Type.Position, 3, pos);
        mesh.setBuffer(VertexBuffer.Type.TexCoord, 4, tex);
        mesh.setBuffer(VertexBuffer.Type.Index, 3, idx);
        material = new Material(assets, "MatDefs/Flame.j3md");
        material.setFloat("Time", 0f);
        geom = new Geometry("bolt", mesh);
        geom.setMaterial(material);
        geom.setQueueBucket(RenderQueue.Bucket.Transparent);
        geom.setCullHint(com.jme3.scene.Spatial.CullHint.Always);
    }

    public Geometry geometry() {
        return geom;
    }

    /**
     * Draws a new one, still dark.
     *
     * @param x,y,z where it meets the ground
     * @param zoom  half the height of the view: it reaches out over the top of it
     */
    public void strike(float x, float y, float z, float zoom) {
        count = 0;
        pos.clear();
        tex.clear();
        float high = zoom * 2.6f, lean = (rng.nextFloat() - 0.5f) * high * 0.45f;
        thread(x, y, z, 0f, 0f, lean, high, zoom * 0.011f, 1f, 6, 0);
        // The glare at its foot.
        Flames.square(pos, tex, x, y + zoom * 0.01f, z, zoom * 0.12f, Flames.FLASH - 0.3f, 0.45f);
        count++;
        while (pos.hasRemaining()) {
            pos.put(0f).put(-1000f).put(0f);
            tex.put(0f).put(0f).put(0f).put(0f);
        }
        pos.flip();
        tex.flip();
        Mesh m = geom.getMesh();
        m.getBuffer(VertexBuffer.Type.Position).updateData(pos);
        m.getBuffer(VertexBuffer.Type.TexCoord).updateData(tex);
        m.updateBound();
        geom.updateModelBound();
    }

    /** A crooked thread between two points of the screen's plane, halved and thrown aside again and again. */
    private void thread(float x, float y, float z, float ax, float ay, float bx, float by, float half, float bright, int halvings, int depth) {
        int n = 1 << halvings;
        float[] px = new float[n + 1], py = new float[n + 1];
        px[0] = ax;
        py[0] = ay;
        px[n] = bx;
        py[n] = by;
        float throwBy = (float) Math.hypot(bx - ax, by - ay) * 0.13f;
        for (int step = n; step > 1; step /= 2, throwBy *= 0.56f) {
            for (int i = step / 2; i < n; i += step) {
                px[i] = (px[i - step / 2] + px[i + step / 2]) * 0.5f + (float) rng.nextGaussian() * throwBy;
                py[i] = (py[i - step / 2] + py[i + step / 2]) * 0.5f + (float) rng.nextGaussian() * throwBy * 0.35f;
            }
        }
        for (int i = 0; i < n && count < MOST - 1; i++) {
            // The main thread keeps its strength; a branch dies out along its length.
            float from = depth == 0 ? 1f : 1f - i / (float) n, to = depth == 0 ? 1f : 1f - (i + 1f) / n;
            segment(x, y, z, px[i], py[i], px[i + 1], py[i + 1], half * (0.45f + 0.55f * from), half * (0.45f + 0.55f * to), bright * from, bright * to);
            if (depth < 2 && i > n / 8 && i < n - 1 && rng.nextFloat() < (depth == 0 ? 0.13f : 0.08f)) {
                // Downwards and out, as the thread itself comes down.
                float len = (float) Math.hypot(bx - ax, by - ay) * (0.12f + 0.22f * rng.nextFloat()), side = rng.nextBoolean() ? 1f : -1f, a = 0.45f + 0.5f * rng.nextFloat();
                float ex = px[i] + side * (float) Math.sin(a) * len, ey = Math.max(0.5f, py[i] - (float) Math.cos(a) * len);
                thread(x, y, z, px[i], py[i], ex, ey, half * 0.5f, bright * 0.55f, halvings - 2, depth + 1);
            }
        }
    }

    private void segment(float x, float y, float z, float ax, float ay, float bx, float by, float w0, float w1, float b0, float b1) {
        count++;
        float dx = bx - ax, dy = by - ay, len = Math.max(1e-4f, (float) Math.hypot(dx, dy));
        // Five times the thread itself, for the glow round it.
        float nx = dy / len * 5f, ny = -dx / len * 5f;
        put(x, y, z, ax - nx * w0, ay - ny * w0, 0f, 0f, b0);
        put(x, y, z, ax + nx * w0, ay + ny * w0, 1f, 0f, b0);
        put(x, y, z, bx + nx * w1, by + ny * w1, 1f, 1f, b1);
        put(x, y, z, bx - nx * w1, by - ny * w1, 0f, 1f, b1);
    }

    private void put(float x, float y, float z, float right, float up, float u, float v, float bright) {
        pos.put(x + RX * right - 0.44612f * up).put(y + 0.77586f * up).put(z + RZ * right - 0.44612f * up);
        tex.put(u).put(v).put(Flames.BOLT).put(bright);
    }

    /** @param light 0 dark .. 1 at its brightest */
    public void shine(float light) {
        boolean dark = light <= 0.01f || count == 0;
        geom.setCullHint(dark ? com.jme3.scene.Spatial.CullHint.Always : com.jme3.scene.Spatial.CullHint.Never);
        if (!dark) {
            material.setFloat("Blaze", light);
        }
    }

    public int count() {
        return count;
    }
}
