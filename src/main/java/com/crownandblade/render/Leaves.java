package com.crownandblade.render;

import com.crownandblade.core.GameClock;
import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Vegetation;
import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.material.RenderState;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.VertexBuffer;
import com.jme3.util.BufferUtils;
import java.nio.FloatBuffer;
import java.util.List;
import java.util.Random;

/**
 * Autumn: leaves let go of the broadleaf trees, tumble down on the wind and
 * lie a while on the ground before they fade into it. In spring it is the
 * petals of the orchards.
 *
 * Scenery on real time like the birds, drawn only around the view. Each leaf
 * is a small quad spinning as it falls, so it flickers between its face and
 * its edge the way a falling leaf catches the light.
 */
public final class Leaves {

    private static final int MAX = 500;
    private static final float[][] COLOURS = {
        {0.86f, 0.52f, 0.12f}, {0.78f, 0.30f, 0.10f}, {0.92f, 0.74f, 0.20f},
        {0.62f, 0.22f, 0.08f}, {0.70f, 0.56f, 0.18f},
        // Petals: white and pink.
        {0.98f, 0.95f, 0.94f}, {0.97f, 0.84f, 0.87f}
    };
    private static final int LEAF_COLOURS = 5;

    private final float[] x = new float[MAX], y = new float[MAX], z = new float[MAX];
    private final float[] ground = new float[MAX], spin = new float[MAX], sway = new float[MAX];
    private final float[] rest = new float[MAX], size = new float[MAX];
    private final byte[] colour = new byte[MAX];
    private int count;
    private float carry;
    private final Random rng = new Random(91);
    private final BattleMap map;
    private final Geometry geom;
    private final FloatBuffer pos, col;
    private float time;

    public Leaves(AssetManager assets, BattleMap map) {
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
        geom = new Geometry("leaves", mesh);
        geom.setMaterial(m);
        geom.setQueueBucket(RenderQueue.Bucket.Transparent);
    }

    public Geometry geometry() {
        return geom;
    }

    /** @param villages for the blossom of their orchards */
    public void update(float tpf, Vegetation vegetation, GameClock.Season season, Wind air,
                       List<com.crownandblade.world.Settlement> villages, float focusX, float focusZ, float reach) {
        tpf = Math.min(tpf, 0.1f);
        time += tpf;
        if (season == GameClock.Season.SPRING && villages != null) {
            for (com.crownandblade.world.Settlement s : villages) {
                if (s.orchard == null || s.orchard.isEmpty() || Math.abs(s.orchard.get(0)[0] - focusX) > reach + 8f
                        || Math.abs(s.orchard.get(0)[1] - focusZ) > reach + 8f) {
                    continue;
                }
                // A few at any time, a flurry in a gust.
                float[] first = s.orchard.get(0);
                carry += tpf * (1.5f + 16f * air.at(first[0], first[1]));
                while (carry >= 1f && count < MAX) {
                    carry -= 1f;
                    float[] t = s.orchard.get(rng.nextInt(s.orchard.size()));
                    spawn(t[0] + 0.9f + rng.nextFloat() * 0.5f, t[1] + 0.9f + rng.nextFloat() * 0.5f);
                    int i = count - 1;
                    y[i] = ground[i] + 2.4f + rng.nextFloat() * 1.6f;
                    size[i] = 0.045f + rng.nextFloat() * 0.025f;
                    colour[i] = (byte) (LEAF_COLOURS + rng.nextInt(2));
                    rest[i] = 6f + rng.nextFloat() * 8f;
                }
            }
            carry = Math.min(carry, 1f);
        }
        if (season == GameClock.Season.AUTUMN && vegetation != null) {
            carry += tpf * 30f;
            List<Vegetation.Plant> plants = vegetation.plants();
            while (carry >= 1f) {
                carry -= 1f;
                if (count >= MAX || plants.isEmpty()) {
                    break;
                }
                // A few tries for a broadleaf tree in view; if none, no leaf.
                for (int t = 0; t < 12; t++) {
                    Vegetation.Plant p = plants.get(rng.nextInt(plants.size()));
                    if (p.species != Vegetation.Species.BROADLEAF
                            || Math.abs(p.x - focusX) > reach || Math.abs(p.z - focusZ) > reach) {
                        continue;
                    }
                    spawn(p.x, p.z);
                    break;
                }
            }
        }
        for (int i = count - 1; i >= 0; i--) {
            if (y[i] > ground[i]) {
                // Falling: slow, swinging from side to side, carried by the wind.
                y[i] -= tpf * (colour[i] < LEAF_COLOURS ? 0.9f : 0.55f);
                float s = (float) Math.sin(time * 2.2f + sway[i]);
                float drift = 0.4f + air.at(x[i], z[i]) * 5f;
                x[i] += (s * 0.8f + drift * air.dirX()) * tpf;
                z[i] += (s * 0.5f + drift * air.dirZ()) * tpf;
                spin[i] += tpf * 5f;
                if (y[i] <= ground[i]) {
                    y[i] = ground[i];
                }
            } else {
                rest[i] -= tpf;
                if (rest[i] <= 0f) {
                    count--;
                    copy(count, i);
                }
            }
        }
        rebuild();
    }

    private void spawn(float tx, float tz) {
        int i = count++;
        x[i] = tx + (rng.nextFloat() - 0.5f) * 2.5f;
        z[i] = tz + (rng.nextFloat() - 0.5f) * 2.5f;
        ground[i] = Math.max(map.elevationAt(x[i], z[i]), 0f) + 0.04f;
        y[i] = ground[i] + 2.5f + rng.nextFloat() * 2.5f;
        spin[i] = rng.nextFloat() * 6.28f;
        sway[i] = rng.nextFloat() * 6.28f;
        rest[i] = 3f + rng.nextFloat() * 4f;
        size[i] = 0.11f + rng.nextFloat() * 0.07f;
        colour[i] = (byte) rng.nextInt(LEAF_COLOURS);
    }

    private void copy(int from, int to) {
        x[to] = x[from];
        y[to] = y[from];
        z[to] = z[from];
        ground[to] = ground[from];
        spin[to] = spin[from];
        sway[to] = sway[from];
        rest[to] = rest[from];
        size[to] = size[from];
        colour[to] = colour[from];
    }

    private void rebuild() {
        pos.clear();
        col.clear();
        pos.put(new float[9]);
        col.put(new float[12]);
        for (int i = 0; i < count; i++) {
            boolean down = y[i] <= ground[i];
            float a = down ? Math.min(1f, rest[i] / 1.5f) : 1f;
            float[] c = COLOURS[colour[i]];
            float s = size[i];
            // Spinning about a tilted axis: the visible width breathes.
            float w = down ? s : s * (0.25f + 0.75f * Math.abs((float) Math.cos(spin[i])));
            float ang = down ? sway[i] : spin[i] * 0.5f;
            float ux = (float) Math.cos(ang) * w, uz = (float) Math.sin(ang) * w;
            float vx = -(float) Math.sin(ang) * s, vz = (float) Math.cos(ang) * s;
            float lift = down ? 0f : s * 0.6f * (float) Math.sin(spin[i]);
            float x0 = x[i], y0 = y[i], z0 = z[i];
            float[][] q = {
                {x0 - ux - vx, y0 - lift, z0 - uz - vz}, {x0 + ux - vx, y0 + lift, z0 + uz - vz},
                {x0 + ux + vx, y0 + lift, z0 + uz + vz}, {x0 - ux + vx, y0 - lift, z0 - uz + vz}
            };
            int[] tri = {0, 1, 2, 0, 2, 3};
            float shade = down ? 0.8f : 1f;
            for (int k : tri) {
                pos.put(q[k][0]).put(q[k][1]).put(q[k][2]);
                col.put(Smoke.linear(c[0] * shade)).put(Smoke.linear(c[1] * shade)).put(Smoke.linear(c[2] * shade)).put(a);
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
