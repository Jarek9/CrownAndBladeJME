package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.material.RenderState;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector3f;
import com.jme3.math.Vector4f;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import java.util.ArrayList;
import java.util.List;

/**
 * What lies in a river and what the river does about it: boulders in the
 * stream and shingle along the banks, a tree brought down by the last flood,
 * white water where the bed runs steeply, and a fall with its spray where it
 * drops.
 *
 * Where these are follows from the course and the lie of the land, so a
 * river has them in the same places every time. It is all laid out once for
 * a region and moves in the shader (Timber, afloat).
 */
public final class Streams {

    /** Rise over run of the bed from which the water breaks white, and from which it falls. */
    private static final float BREAKS = 0.17f, FALLS = 0.85f;
    private static final int GREY = 0x86827A, BROWN = 0x857866, BARK = 0x7E7468;
    private static final float[] WHITE = {0.80f, 0.86f, 0.89f};
    private static final float TX = 0.5487f, TY = 0.6310f, TZ = 0.5487f;
    private static final float RX = 0.70710678f, RZ = -0.70710678f, UX = -0.44612f, UY = 0.77586f, UZ = -0.44612f;

    private final BattleMap map;
    private final Node node = new Node("streams");
    private final Material solid, water;
    private final Geometry stones, foam;
    /** Where it is loud: {x, z, how loud 0..1, the way it runs}. */
    private final List<float[]> loud = new ArrayList<>();
    private int boulders, breaks, falls, trunks, bridges = -1;

    public Streams(AssetManager assets, BattleMap map) {
        this.map = map;
        solid = BridgeMesh.timber(assets, false);
        water = BridgeMesh.timber(assets, true);
        stones = BridgeMesh.unpicked("river-stones", solid);
        foam = BridgeMesh.unpicked("river-foam", water);
        foam.setQueueBucket(RenderQueue.Bucket.Transparent);
        node.attachChild(stones);
        node.attachChild(foam);
    }

    public Node node() {
        return node;
    }

    /** For tests: boulders in the stream, places it breaks white, falls, fallen trunks, and corners of both meshes. */
    public int[] counts() {
        return new int[]{boulders, breaks, falls, trunks, stones.getMesh().getVertexCount(), foam.getMesh().getVertexCount()};
    }

    /** Rapids and falls: {x, z, how loud 0..1, the way it runs}. */
    public List<float[]> loud() {
        return loud;
    }

    public void light(float time, ColorRGBA tint, float clouds, float mist, Wind air, float snow, float wet, float blaze) {
        BridgeMesh.light(solid, time, tint, clouds, mist, air, snow, wet, blaze);
        BridgeMesh.light(water, time, tint, clouds, mist, air, snow, wet, blaze);
    }

    public void fires(Vector4f[] fires, int count) {
        BridgeMesh.fires(solid, fires, count);
    }

    /** Lays it all out, the first time and whenever a bridge has gone up: nothing lies under one. */
    public void update() {
        if (map.bridges().size() == bridges) {
            return;
        }
        bridges = map.bridges().size();
        boulders = breaks = falls = trunks = 0;
        loud.clear();
        Carpentry rock = new Carpentry(), white = new Carpentry();
        for (float[][] c : map.courses()) {
            course(rock, white, c[0], c[1]);
        }
        stones.setMesh(rock.mesh());
        stones.updateModelBound();
        foam.setMesh(white.mesh());
        foam.updateModelBound();
    }

    private static float hash(float a, float b, int k) {
        double s = Math.sin(a * 12.9898 + b * 78.233 + k * 37.719) * 43758.5453;
        return (float) (s - Math.floor(s)) * 0.98f + 0.01f;
    }

    /** The ground as it is drawn, in triangles; between them and {@link BattleMap#groundAt} a steep bed differs by more than foam is thick. */
    private float ground(float x, float z) {
        int max = BattleMap.VERTS - 1;
        float cx = Math.max(0f, Math.min(max - 0.001f, x)), cz = Math.max(0f, Math.min(max - 0.001f, z));
        int x0 = (int) cx, z0 = (int) cz;
        float u = cx - x0, v = cz - z0, b = map.elevation(x0 + 1, z0), c = map.elevation(x0, z0 + 1);
        if (u + v <= 1f) {
            float a = map.elevation(x0, z0);
            return a + (b - a) * u + (c - a) * v;
        }
        float d = map.elevation(x0 + 1, z0 + 1);
        return d + (c - d) * (1f - u) + (b - d) * (1f - v);
    }

    /** Kept clear: fords, where people wade, bridges, and the sea. */
    private boolean clear(float x, float z, float room) {
        if (x < 3 || z < 3 || x > BattleMap.VERTS - 4 || z > BattleMap.VERTS - 4 || ground(x, z) <= 0.05f) {
            return false;
        }
        for (float[] f : map.allFords()) {
            if (Math.hypot(f[0] - x, f[1] - z) < 6.5 + room) {
                return false;
            }
        }
        return map.bridgeNear(x, z, 3.2f + room) == null;
    }

    private void course(Carpentry rock, Carpentry white, float[] xs, float[] zs) {
        int n = xs.length;
        float[] dx = new float[n], dz = new float[n], slope = new float[n], left = new float[n], right = new float[n];
        boolean[] open = new boolean[n];
        for (int i = 0; i < n; i++) {
            int a = Math.max(0, i - 2), b = Math.min(n - 1, i + 2);
            float x = xs[b] - xs[a], z = zs[b] - zs[a], l = Math.max(1e-3f, (float) Math.hypot(x, z));
            dx[i] = x / l;
            dz[i] = z / l;
            a = Math.max(0, i - 1);
            b = Math.min(n - 1, i + 1);
            l = Math.max(1e-3f, (float) Math.hypot(xs[b] - xs[a], zs[b] - zs[a]));
            slope[i] = (ground(xs[a], zs[a]) - ground(xs[b], zs[b])) / l;
            left[i] = reach(xs[i], zs[i], -dz[i], dx[i]);
            right[i] = reach(xs[i], zs[i], dz[i], -dx[i]);
            open[i] = left[i] > 0.4f && right[i] > 0.4f && clear(xs[i], zs[i], 0f);
        }
        rapids(white, xs, zs, dx, dz, slope, left, right, open);
        int next = 18 + (int) (30 * hash(xs[0], zs[0], 1));
        for (int i = 4; i < n - 4; i++) {
            if (!open[i]) {
                continue;
            }
            float steep = Math.max(0f, Math.min(1f, slope[i] / 0.5f)), wide = left[i] + right[i];
            // Boulders: one now and then in the quiet reaches, a litter of them where it is steep.
            for (int k = 0; k < 4; k++) {
                float h0 = hash(xs[i], zs[i], 11 + k * 5), h1 = hash(xs[i], zs[i], 12 + k * 5), h2 = hash(xs[i], zs[i], 13 + k * 5);
                if (h0 > (k == 0 ? 0.10f : 0f) + 0.62f * steep - 0.10f * k) {
                    continue;
                }
                // In a quiet reach they lie toward the sides, the stream has rolled them there.
                float o = steep > 0.3f ? h1 * 2f - 1f : (h1 < 0.5f ? -1f : 1f) * (0.45f + 0.5f * h2);
                o *= 0.90f * (o > 0f ? left[i] : right[i]);
                float s = (h2 - 0.5f) * 1.4f, x = xs[i] - dz[i] * o + dx[i] * s, z = zs[i] + dx[i] * o + dz[i] * s, size = 0.17f + 0.36f * h2 * h2 + 0.10f * steep;
                if (map.riverDepthAt(x, z) < 0.25f) {
                    continue;
                }
                boulder(rock, x, z, size, h1);
                boulders++;
                if (size > 0.21f) {
                    flow(white, x, z, dx[i], dz[i], size, h1, 0.55f + 0.45f * steep);
                }
            }
            // Shingle at the water's edge, in patches.
            if (hash(xs[i / 6 * 6], zs[i / 6 * 6], 31) < 0.42f + 0.4f * steep) {
                for (int k = 0; k < 5; k++) {
                    float h0 = hash(xs[i], zs[i], 41 + k), h1 = hash(xs[i], zs[i], 51 + k), side = h0 < 0.5f ? -1f : 1f;
                    float o = side * ((side > 0 ? left[i] : right[i]) - 0.15f + 0.95f * h1), s = (h0 * 7f % 1f - 0.5f) * 1.5f;
                    float x = xs[i] - dz[i] * o + dx[i] * s, z = zs[i] + dx[i] * o + dz[i] * s, size = 0.05f + 0.13f * (h1 * 5f % 1f);
                    rock.stone(x, ground(x, z), z, size, size * 0.62f, h0, Carpentry.dye(h1 < 0.4f ? BROWN : GREY, 0.85f + 0.4f * (h0 * 3f % 1f)), 0.5f);
                }
            }
            if (i >= next && slope[i] < 0.10f && wide > 3f) {
                next = i + 60 + (int) (70 * hash(xs[i], zs[i], 61));
                trunk(rock, white, i, xs, zs, dx, dz, left, right);
            }
        }
    }

    /** How far the water goes from the middle of the stream to one side. */
    private float reach(float x, float z, float ox, float oz) {
        float d = 0f;
        while (d < 6f && map.riverDepthAt(x + ox * (d + 0.25f), z + oz * (d + 0.25f)) > 0.35f) {
            d += 0.25f;
        }
        return d;
    }

    private void boulder(Carpentry rock, float x, float z, float size, float own) {
        float y = ground(x, z);
        rock.stone(x, y, z, size, size * (0.75f + 0.35f * own), own, Carpentry.dye(own < 0.35f ? BROWN : GREY, 0.80f + 0.32f * own), 1f);
        if (size > 0.30f) {
            // Seldom one alone: a smaller one leans on it.
            float a = own * 40f, o = size * 1.05f;
            float px = x + (float) Math.cos(a) * o, pz = z + (float) Math.sin(a) * o;
            rock.stone(px, ground(px, pz), pz, size * 0.52f, size * 0.42f, own * 0.7f + 0.1f, Carpentry.dye(GREY, 0.95f), 1f);
        }
    }

    /** Foam before a stone and a wake behind it, as at a pile but to its measure. */
    private void flow(Carpentry white, float x, float z, float dx, float dz, float size, float own, float strength) {
        float k = size / 0.20f;
        strip(white, x, z, dx, dz, -0.62f * k, 0.62f * k, 0.55f * k, -1f, 1f, Carpentry.COLLAR + own, 0.80f * strength);
        strip(white, x, z, dx, dz, 0.10f, 0.9f + 0.5f * k, 0.40f * k + 0.1f, 0f, 0.5f, Carpentry.WAKE + own, 0.70f * strength);
        strip(white, x, z, dx, dz, 0.9f + 0.5f * k, 1.6f + 1.0f * k, 0.40f * k + 0.1f, 0.5f, 1f, Carpentry.WAKE + own, 0.70f * strength);
    }

    private void strip(Carpentry white, float x, float z, float dx, float dz, float from, float to, float wide, float v0, float v1, float what, float a) {
        for (int k = 0; k < 6; k++) {
            float p = k == 1 || k == 2 || k == 4 ? 1f : -1f, t = k == 2 || k == 4 || k == 5 ? 1f : 0f, s = from + (to - from) * t;
            float px = x + dx * s - dz * p * wide, pz = z + dz * s + dx * p * wide, y = ground(px, pz) + 0.06f;
            white.corner(px + TX * 0.14f, y + TY * 0.14f, pz + TZ * 0.14f, 0f, 1f, 0f, p, v0 + (v1 - v0) * t, what, 0f, WHITE, a);
        }
    }

    // -------------------------------------------------------- white water

    private void rapids(Carpentry white, float[] xs, float[] zs, float[] dx, float[] dz, float[] slope, float[] left, float[] right, boolean[] open) {
        int n = xs.length;
        // How white it is at each point: a run of it fades in and thins out downstream.
        float[] force = new float[n];
        for (int i = 1; i < n - 1; i++) {
            float s = open[i] ? Math.max(0f, Math.min(1f, (slope[i] - BREAKS) / 0.45f)) : 0f;
            force[i] = Math.max(s, open[i] ? force[i - 1] - 0.22f : 0f);
        }
        float far = 0f;
        int began = -1;
        for (int i = 1; i < n - 1; i++) {
            far += (float) Math.hypot(xs[i] - xs[i - 1], zs[i] - zs[i - 1]);
            boolean on = force[i] > 0.02f;
            if (on && began < 0) {
                began = i;
                breaks++;
            }
            if (on && force[i + 1] <= force[i] && force[i - 1] < force[i] + 1e-4f && force[i] > 0.25f) {
                loud.add(new float[]{xs[i], zs[i], Math.min(1f, 0.35f + 0.65f * Math.min(1f, Math.max(0f, slope[i]) / 1.2f)), dx[i], dz[i]});
            }
            if (!on) {
                began = -1;
            }
            if (force[i] <= 0.02f && force[i + 1] <= 0.02f) {
                continue;
            }
            float step = (float) Math.hypot(xs[i + 1] - xs[i], zs[i + 1] - zs[i]), kind = slope[i] > FALLS ? Carpentry.FALL : Carpentry.RAPID;
            int across = 6;
            for (int j = 0; j < across; j++) {
                float v0 = -1f + 2f * j / across, v1 = -1f + 2f * (j + 1) / across;
                corner(white, xs, zs, dx, dz, left, right, i, v0, far, kind, force[i]);
                corner(white, xs, zs, dx, dz, left, right, i, v1, far, kind, force[i]);
                corner(white, xs, zs, dx, dz, left, right, i + 1, v1, far + step, kind, force[i + 1]);
                corner(white, xs, zs, dx, dz, left, right, i, v0, far, kind, force[i]);
                corner(white, xs, zs, dx, dz, left, right, i + 1, v1, far + step, kind, force[i + 1]);
                corner(white, xs, zs, dx, dz, left, right, i + 1, v0, far + step, kind, force[i + 1]);
            }
            // The foot of a fall: where it is steep here and no longer is a step on.
            if (slope[i] > FALLS && slope[i + 1] <= FALLS && open[i] && open[Math.min(n - 1, i + 1)]) {
                falls++;
                foot(white, xs[i + 1], zs[i + 1], dx[i], dz[i], Math.min(left[i], right[i]) * 0.95f, Math.min(1f, slope[i] / 1.8f));
            }
        }
    }

    private void corner(Carpentry white, float[] xs, float[] zs, float[] dx, float[] dz, float[] left, float[] right, int i, float v, float far, float kind, float force) {
        float o = v * 0.96f * (v > 0f ? left[i] : right[i]), x = xs[i] - dz[i] * o, z = zs[i] + dx[i] * o, y = ground(x, z) + 0.05f;
        // The river's width goes along, for the streaks to be as broad in a brook as in a river.
        white.corner(x + TX * 0.10f, y + TY * 0.10f, z + TZ * 0.10f, 0f, 1f, 0f, v, far, kind + 0.5f, o, WHITE, force);
    }

    /** The churning at the foot of a fall, and the spray that hangs over it. */
    private void foot(Carpentry white, float x, float z, float dx, float dz, float wide, float force) {
        float own = hash(x, z, 71);
        strip(white, x, z, dx, dz, -0.7f, 2.3f, wide, -1f, 1f, Carpentry.CHURN + own, 0.95f * force);
        float g = ground(x, z);
        for (int k = 0; k < 5; k++) {
            float h0 = hash(x + k, z, 73), o = (k - 2) / 2.5f * wide, px = x - dz * o, pz = z + dx * o, r = 0.55f + 0.45f * h0;
            for (int c = 0; c < 6; c++) {
                float p = c == 1 || c == 2 || c == 4 ? 1f : -1f, q = c == 2 || c == 4 || c == 5 ? 1f : -1f, lift = 0.9f;
                white.corner(px + RX * p * r + UX * q * r + TX * lift, g + 0.35f + UY * (q * r + 0.3f) + TY * lift, pz + RZ * p * r + UZ * q * r + TZ * lift, 0f, 1f, 0f, p, q,
                        Carpentry.SPRAY + h0, 0f, WHITE, 0.30f * force);
            }
        }
    }

    // ----------------------------------------------------------- the trunk

    /** A tree the flood brought down: its root on the bank, its crown in the stream, what is left of the boughs sticking up. */
    private void trunk(Carpentry rock, Carpentry white, int i, float[] xs, float[] zs, float[] dx, float[] dz, float[] left, float[] right) {
        float h0 = hash(xs[i], zs[i], 81), h1 = hash(xs[i], zs[i], 82), side = h0 < 0.5f ? -1f : 1f, wide = side > 0 ? left[i] : right[i];
        float ox = -dz[i] * side, oz = dx[i] * side;
        // Root on the bank, crown swung downstream.
        float rx = xs[i] + ox * (wide + 0.7f), rz = zs[i] + oz * (wide + 0.7f), cx = xs[i] + ox * wide * 0.05f + dx[i] * (1.2f + 1.2f * h1), cz = zs[i] + oz * wide * 0.05f + dz[i] * (1.2f + 1.2f * h1);
        if (!clear(rx, rz, 1.5f) || !clear(cx, cz, 1.5f)) {
            return;
        }
        float ry = ground(rx, rz) + 0.20f, cy = ground(cx, cz) + 0.07f;
        if (Math.abs(ry - cy) > 1.6f) {
            return;
        }
        trunks++;
        float[] bark = Carpentry.dye(BARK, 0.9f + 0.2f * h1), root = Carpentry.dye(0x5E4C3A, 0.9f);
        rock.log(rx, ry, rz, cx, cy, cz, 0.20f, 0.085f, Carpentry.LOG, h1, bark, 0.35f, 0.05f, 0f);
        float lx = cx - rx, ly = cy - ry, lz = cz - rz, l = (float) Math.sqrt(lx * lx + ly * ly + lz * lz);
        lx /= l;
        ly /= l;
        lz /= l;
        for (int k = 0; k < 9; k++) {
            // The torn root plate.
            float a = k * 0.70f + h0 * 6f, ca = (float) Math.cos(a), sa = (float) Math.sin(a), len = 0.32f + 0.24f * hash(rx + k, rz, 83);
            float ex = rx - lx * 0.18f - lz * ca * len, ez = rz - lz * 0.18f + lx * ca * len;
            rock.log(rx, ry, rz, ex, ry + sa * len, ez, 0.055f, 0.012f, Carpentry.LOG, hash(rx, rz + k, 84), root, 0f, 0.05f, 0f);
        }
        for (int k = 0; k < 6; k++) {
            float t = l * (0.42f + 0.10f * k), h2 = hash(cx + k, cz, 85), s = k % 2 == 0 ? 1f : -1f, len = 0.35f + 0.55f * h2;
            float bx = rx + lx * t, by = ry + ly * t, bz = rz + lz * t;
            rock.log(bx, by, bz, bx + lx * len * 0.6f - lz * s * len * 0.6f, by + len * (0.35f + 0.5f * h2), bz + lz * len * 0.6f + lx * s * len * 0.6f, 0.040f, 0.012f, Carpentry.LOG, h2, bark, 0.9f,
                    0.05f, 0f);
        }
        // The stream piles up along it.
        for (float t = l * 0.45f; t < l; t += 0.55f) {
            float px = rx + lx * t, pz = rz + lz * t;
            if (map.riverDepthAt(px, pz) > 0.35f) {
                strip(white, px, pz, dx[i], dz[i], 0.05f, 1.5f, 0.34f, 0f, 1f, Carpentry.WAKE + hash(px, pz, 87), 0.50f);
            }
        }
    }
}
