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
    private static final int SEGMENTS = 24;
    /** Bands of a pool from the fire outwards: light falls off steeply at first, then slowly. */
    private static final int RINGS = 4;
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
        pos = BufferUtils.createFloatBuffer(MAX * SEGMENTS * 9 * (RINGS * 2 - 1) + PANES * PANE_CORNERS * 3 + 9);
        col = BufferUtils.createFloatBuffer(MAX * SEGMENTS * 12 * (RINGS * 2 - 1) + PANES * PANE_CORNERS * 4 + 12);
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
        panes = 0;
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
            // The rim wavers: a lick here, a dip there, going round.
            float e0 = r * rim(k, time, seed), e1 = r * rim((k + 1) % SEGMENTS, time, seed);
            for (int q = 0; q < RINGS; q++) {
                float in = q / (float) RINGS, out = (q + 1f) / RINGS;
                corner(x, cy, z, k, e0, out, a);
                corner(x, cy, z, k + 1, e1, out, a);
                corner(x, cy, z, k, e0, in, a);
                if (q > 0) {
                    corner(x, cy, z, k, e0, in, a);
                    corner(x, cy, z, k + 1, e1, out, a);
                    corner(x, cy, z, k + 1, e1, in, a);
                }
            }
        }
    }

    private static float rim(int k, float time, float seed) {
        float way = k * 6.2832f / SEGMENTS;
        return 1f + 0.045f * (float) Math.sin(way * 3f + time * 4.1f + seed * 11f) + 0.035f * (float) Math.sin(way * 5f - time * 6.7f + seed * 23f);
    }

    private void corner(float x, float y, float z, int k, float edge, float out, float a) {
        pos.put(x + COS[k] * edge * out).put(y).put(z + SIN[k] * edge * out);
        // Linear light: firelight is this orange once the screen has it, redder further off.
        float hot = 1f - out;
        col.put((0.9f + 0.35f * hot) * blaze).put((0.2f + 0.18f * hot) * blaze).put((0.02f + 0.04f * hot) * blaze).put(a * hot * (0.80f + 0.20f * hot));
    }

    private float blaze = 1f;

    /** How much brighter than by day light is drawn; see Daylight. */
    public void setBlaze(float blaze) {
        this.blaze = blaze;
    }

    private static final float RX = 0.70710678f, RZ = -0.70710678f, UX = -0.4461f, UY = 0.7759f, UZ = -0.4461f;

    /**
     * A lit window and what falls out of it: the pane itself, a patch of
     * light on the ground before it, wider on snow, and on wet ground its
     * long reflection.
     *
     * @param p      the window, as Sprites.panes gives it
     * @param x,y,z  where the house stands
     * @param lift   how far toward the camera the house is drawn
     * @param lit    0..1
     */
    public void window(float[] p, float x, float y, float z, float lift, float lit, float snow, float wet) {
        if (panes >= PANES) {
            return;
        }
        panes++;
        float px = x + TX * lift, py = y + TY * lift, pz = z + TZ * lift;
        for (int i : CORNERS) {
            float a = p[i * 2], b = p[i * 2 + 1];
            pos.put(px + RX * a + UX * b).put(py + UY * b).put(pz + RZ * a + UZ * b);
            // Brighter low down, where the lamp stands on the sill.
            float k = (i < 2 ? 1.5f : 1.0f) * blaze;
            col.put(1.30f * k).put(0.60f * k).put(0.09f * k).put(lit);
        }
        float gx = x + p[8] + p[10] * 0.75f, gz = z + p[9] + p[11] * 0.75f, gy = y + 0.12f;
        float r = 1.5f + 0.7f * snow, a = lit * (0.20f + 0.20f * snow) * blaze;
        for (int k = 0; k < PATCH; k++) {
            int k0 = k * SEGMENTS / PATCH, k1 = (k + 1) * SEGMENTS / PATCH;
            pos.put(gx).put(gy).put(gz);
            pos.put(gx + COS[k0] * r).put(gy).put(gz + SIN[k0] * r);
            pos.put(gx + COS[k1] * r).put(gy).put(gz + SIN[k1] * r);
            col.put(1.1f).put(0.48f).put(0.08f).put(a);
            col.put(1.0f).put(0.42f).put(0.06f).put(0f);
            col.put(1.0f).put(0.42f).put(0.06f).put(0f);
        }
        // Straight toward the viewer, as reflections lie; nothing on dry ground.
        float near = 0.25f, far = near + 2.6f, half = 0.22f, w = lit * 0.45f * wet * blaze;
        float bx = x + p[8] + p[10] * 0.1f, bz = z + p[9] + p[11] * 0.1f;
        for (int i = 0; i < 6; i++) {
            boolean end = i == 1 || i == 2 || i == 4, right = i == 2 || i == 4 || i == 5;
            float d = end ? far : near, side = (right ? 1f : -1f) * (end ? half * 1.6f : half);
            pos.put(bx + 0.70710678f * d + RX * side).put(gy).put(bz + 0.70710678f * d + RZ * side);
            col.put(1.2f).put(0.55f).put(0.10f).put(end ? 0f : w);
        }
    }

    private static final int[] CORNERS = {0, 1, 2, 0, 2, 3};
    private static final int PANES = 260, PATCH = 8, PANE_CORNERS = 6 + PATCH * 3 + 6;
    private static final float TX = 0.5487f, TY = 0.6310f, TZ = 0.5487f;
    private int panes;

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
        if (pools + panes == 0 && drawnEmpty) {
            return;
        }
        drawnEmpty = pools + panes == 0;
        Mesh m = geom.getMesh();
        m.getBuffer(VertexBuffer.Type.Position).updateData(pos);
        m.getBuffer(VertexBuffer.Type.Color).updateData(col);
        m.updateCounts();
        m.updateBound();
        m.clearCollisionData();
        geom.updateModelBound();
    }
}
