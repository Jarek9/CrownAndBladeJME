package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.VertexBuffer;
import com.jme3.util.BufferUtils;
import java.util.ArrayList;
import java.util.List;

/**
 * Timber bridges over the rivers, built from the map's list: a plank deck on
 * piles, a rail either side. Shaded by face - tops lit, sides in shadow -
 * like the baked sprites, so a bridge sits in the same light as the houses.
 * One mesh for all of them, rebuilt only when a new one goes up.
 */
public final class BridgeMesh {

    private static final float[] PLANK = {0.56f, 0.42f, 0.27f};
    private static final float[] RAIL = {0.42f, 0.30f, 0.19f};
    private static final float[] PILE = {0.30f, 0.22f, 0.15f};

    /** Spacing of the logs across a causeway. */
    private static final float LOG_STEP = 0.42f;

    private BridgeMesh() {
    }

    public static Geometry build(AssetManager assets, BattleMap map) {
        List<float[]> pos = new ArrayList<>();
        List<float[]> col = new ArrayList<>();
        for (float[] b : map.bridges()) {
            float cx = b[0], cz = b[1], ax = b[2], az = b[3], half = b[4];
            // The along-stream axis, perpendicular to the crossing.
            float bx = -az, bz = ax;
            float y = map.deckLevel(b);
            // Deck: planks laid across the way, each a shade apart.
            int planks = Math.max(4, Math.round(half * 2f / 0.6f));
            for (int i = 0; i < planks; i++) {
                float t = -half + (i + 0.5f) * (half * 2f / planks);
                float shade = 0.92f + 0.08f * (float) Math.sin(i * 2.7 + cx);
                box(pos, col, cx + ax * t, y, cz + az * t, ax, az, bx, bz,
                        half / planks * 0.92f, 1.35f, 0.09f, PLANK, shade);
            }
            // Rails on posts along both edges.
            for (int side = -1; side <= 1; side += 2) {
                float ox = bx * 1.3f * side, oz = bz * 1.3f * side;
                box(pos, col, cx + ox, y + 0.62f, cz + oz, ax, az, bx, bz, half, 0.06f, 0.06f, RAIL, 1f);
                int posts = Math.max(2, Math.round(half / 1.5f));
                for (int k = 0; k <= posts; k++) {
                    float t = -half + k * (half * 2f / posts);
                    box(pos, col, cx + ax * t + ox, y + 0.32f, cz + az * t + oz, ax, az, bx, bz,
                            0.06f, 0.06f, 0.32f, RAIL, 0.9f);
                }
            }
            // Piles down into the stream.
            for (int k = -1; k <= 1; k += 2) {
                for (int side = -1; side <= 1; side += 2) {
                    float t = k * half * 0.45f;
                    box(pos, col, cx + ax * t + bx * 1.0f * side, y - 0.8f, cz + az * t + bz * 1.0f * side,
                            ax, az, bx, bz, 0.11f, 0.11f, 0.8f, PILE, 1f);
                }
            }
        }
        // Causeways: logs laid side by side across the way over the bog, on
        // a bed a little above the mud, with stakes along the edges.
        for (float[] line : map.causeways()) {
            float carry = 0f;
            int n = 0;
            for (int k = 2; k + 1 < line.length; k += 2) {
                float x0 = line[k - 2], z0 = line[k - 1], x1 = line[k], z1 = line[k + 1];
                float len = (float) Math.hypot(x1 - x0, z1 - z0);
                if (carry >= len) {
                    carry -= len;
                    continue;
                }
                float ax = (x1 - x0) / len, az = (z1 - z0) / len;
                float bx = -az, bz = ax;
                for (float t = carry; t < len; t += LOG_STEP, n++) {
                    float x = x0 + ax * t, z = z0 + az * t;
                    float y = map.elevationAt(x, z) + 0.12f;
                    float shade = 0.86f + 0.14f * (float) Math.sin(n * 2.3 + x0);
                    // A log runs across the way, its ends a little ragged.
                    float wob = 0.12f * (float) Math.sin(n * 1.7 + z0);
                    box(pos, col, x + bx * wob, y, z + bz * wob, ax, az, bx, bz,
                            LOG_STEP * 0.44f, 1.25f, 0.1f, n % 3 == 0 ? RAIL : PLANK, shade);
                    if (n % 7 == 0) {
                        for (int side = -1; side <= 1; side += 2) {
                            box(pos, col, x + bx * 1.45f * side, y + 0.12f, z + bz * 1.45f * side,
                                    ax, az, bx, bz, 0.06f, 0.06f, 0.22f, PILE, 1f);
                        }
                    }
                    carry = t + LOG_STEP - len;
                }
            }
        }
        Mesh mesh = new Mesh();
        float[] p = new float[Math.max(9, pos.size() * 3)];
        float[] c = new float[Math.max(12, col.size() * 4)];
        for (int i = 0; i < pos.size(); i++) {
            System.arraycopy(pos.get(i), 0, p, i * 3, 3);
            System.arraycopy(col.get(i), 0, c, i * 4, 4);
        }
        mesh.setBuffer(VertexBuffer.Type.Position, 3, BufferUtils.createFloatBuffer(p));
        mesh.setBuffer(VertexBuffer.Type.Color, 4, BufferUtils.createFloatBuffer(c));
        mesh.updateBound();
        Material m = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
        m.setBoolean("VertexColor", true);
        Geometry g = new Geometry("bridges", mesh);
        g.setMaterial(m);
        return g;
    }

    /**
     * A box centred on (x, y, z) with half extents along the crossing (a),
     * along the stream (b) and up; faces shaded as the sprites are lit.
     */
    private static void box(List<float[]> pos, List<float[]> col, float x, float y, float z,
                            float ax, float az, float bx, float bz, float ha, float hb, float hy,
                            float[] base, float shade) {
        float[][] corner = new float[8][];
        for (int i = 0; i < 8; i++) {
            float sa = (i & 1) == 0 ? -ha : ha, sb = (i & 2) == 0 ? -hb : hb, sy = (i & 4) == 0 ? -hy : hy;
            corner[i] = new float[]{x + ax * sa + bx * sb, y + sy, z + az * sa + bz * sb};
        }
        // Top, and the four sides; the bottom is never seen.
        quad(pos, col, corner[4], corner[5], corner[7], corner[6], base, shade * 1.0f);
        quad(pos, col, corner[0], corner[1], corner[5], corner[4], base, shade * 0.72f);
        quad(pos, col, corner[2], corner[3], corner[7], corner[6], base, shade * 0.62f);
        quad(pos, col, corner[0], corner[2], corner[6], corner[4], base, shade * 0.66f);
        quad(pos, col, corner[1], corner[3], corner[7], corner[5], base, shade * 0.78f);
    }

    private static void quad(List<float[]> pos, List<float[]> col, float[] a, float[] b, float[] c, float[] d,
                             float[] base, float shade) {
        float[] rgba = {Smoke.linear(base[0] * shade), Smoke.linear(base[1] * shade),
            Smoke.linear(base[2] * shade), 1f};
        float[][] tri = {a, b, c, a, c, d};
        for (float[] v : tri) {
            pos.add(v);
            col.add(rgba);
        }
    }
}
