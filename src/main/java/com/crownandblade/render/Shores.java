package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Settlement;
import com.crownandblade.world.Settlements;
import com.crownandblade.world.Unit;
import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector4f;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * What the sea leaves and what it breaks on: a line of weed and shells along
 * the flat shores with bleached timber among it, now and then the ribs of a
 * boat, and off the steep shores rocks with the swell washing about them.
 *
 * Laid once from the lie of the coast. Scenery only.
 */
public final class Shores {

    private static final int BLEACHED = 0xB9B2A4, OLD = 0x8F8474, ROCK = 0xAAA69C, WARM = 0xAEA290, WEED = 0x7C7A4E, KELP = 0x6E6240, SHELL = 0xEADFCB, PINK = 0xDDB9A8, STAR = 0xC07850;
    private static final int CUT = 8, MOST_WRACK = 230, MOST_LOGS = 34, MOST_WRECKS = 3, MOST_ROCKS = 46;

    /** Rocks standing together in the sea, and what gulls may sit on. */
    static final class Skerry {
        final float x, z;
        final List<float[]> heads = new ArrayList<>();

        Skerry(float x, float z) {
            this.x = x;
            this.z = z;
        }
    }

    private final AssetManager assets;
    private final BattleMap map;
    private final Node node = new Node("shores");
    private final Material solid, afloat;
    private boolean laid;
    private final List<float[]> wrack = new ArrayList<>(), logs = new ArrayList<>(), wrecks = new ArrayList<>();
    private final List<Skerry> skerries = new ArrayList<>();
    private int corners;

    public Shores(AssetManager assets, BattleMap map) {
        this.assets = assets;
        this.map = map;
        solid = BridgeMesh.timber(assets, false);
        afloat = BridgeMesh.timber(assets, true);
    }

    public Node node() {
        return node;
    }

    List<Skerry> skerries() {
        return skerries;
    }

    /** For tests: patches of weed, timbers, wrecks, rocks in the sea, corners. */
    public int[] counts() {
        return new int[]{wrack.size(), logs.size(), wrecks.size(), skerries.size(), corners};
    }

    /** For tests: where the weed, the timbers, the wrecks or the rocks are, {x, z, ...}. */
    public List<float[]> places(int what) {
        if (what < 3) {
            return what == 0 ? wrack : what == 1 ? logs : wrecks;
        }
        List<float[]> out = new ArrayList<>();
        for (Skerry s : skerries) {
            out.add(new float[]{s.x, s.z});
        }
        return out;
    }

    public void light(float time, ColorRGBA tint, float clouds, float mist, Wind air, float snow, float wet, float blaze) {
        BridgeMesh.light(solid, time, tint, clouds, mist, air, snow, wet, blaze);
        BridgeMesh.light(afloat, time, tint, clouds, mist, air, snow, wet, blaze);
    }

    public void fires(Vector4f[] fires, int count) {
        BridgeMesh.fires(solid, fires, count);
    }

    public void update(Settlements settlements) {
        if (!laid) {
            laid = true;
            find(settlements);
            lay();
        }
    }

    // ----------------------------------------------------------------- siting

    /** Away from landings, houses and fields, and from where a river comes out. */
    private boolean lonely(float x, float z, float room, Settlements settlements) {
        if (map.riverDepthAt(x, z) > 0.01f || map.landmarks().occupied(x, z, room + 1f)) {
            return false;
        }
        for (Settlement s : settlements.all()) {
            if (Math.hypot(s.x - x, s.z - z) < s.radius + 4f + room) {
                return false;
            }
            for (float[] p : s.shores) {
                if (Math.hypot(p[0] - x, p[1] - z) < 8f + room) {
                    return false;
                }
            }
            for (Settlement.Field f : s.fields) {
                if (Math.hypot(f.x - x, f.z - z) < Math.max(f.halfWidth, f.halfDepth) + room + 1f) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean near(List<float[]> all, float x, float z, float d) {
        for (float[] p : all) {
            if (Math.abs(p[0] - x) < d && Math.abs(p[1] - z) < d && Math.hypot(p[0] - x, p[1] - z) < d) {
                return true;
            }
        }
        return false;
    }

    private void find(Settlements settlements) {
        // Every place where land meets the sea: {x, z, the way out x, z, how steep the land is behind}.
        List<float[]> coast = new ArrayList<>();
        int size = BattleMap.VERTS;
        for (int z = 6; z < size - 6; z++) {
            for (int x = 6; x < size - 6; x++) {
                if (map.isWater(x, z) || !sea(x + 1, z) && !sea(x - 1, z) && !sea(x, z + 1) && !sea(x, z - 1)) {
                    continue;
                }
                float ox = 0f, oz = 0f;
                int sea = 0;
                for (int j = -4; j <= 4; j++) {
                    for (int i = -4; i <= 4; i++) {
                        if (sea(x + i, z + j)) {
                            ox += i;
                            oz += j;
                            sea++;
                        }
                    }
                }
                float l = (float) Math.hypot(ox, oz);
                if (l < 12f || sea < 14) {
                    continue;
                }
                ox /= l;
                oz /= l;
                coast.add(new float[]{x, z, ox, oz, (map.groundAt(x - ox * 2.5f, z - oz * 2.5f) - Math.max(0f, map.groundAt(x, z))) / 2.5f});
            }
        }
        if (coast.isEmpty()) {
            return;
        }
        Random rng = new Random(coast.size() * 7919L + (long) (coast.get(coast.size() / 2)[0] * 31));
        for (int k = 0; k < 9000; k++) {
            float[] c = coast.get(rng.nextInt(coast.size()));
            float kind = rng.nextFloat();
            // What stands under a shore that faces away from the viewer is hidden by it.
            if (kind >= 0.55f && c[2] + c[3] < -0.5f && rng.nextFloat() < 0.85f) {
                continue;
            }
            if (kind < 0.55f) {
                float in = 0.35f + 0.9f * rng.nextFloat(), x = c[0] - c[2] * in, z = c[1] - c[3] * in;
                if (wrack.size() < MOST_WRACK && c[4] < 0.75f && dry(x, z) && !near(wrack, x, z, 2.6f) && lonely(x, z, 0.5f, settlements)) {
                    wrack.add(new float[]{x, z, c[2], c[3], rng.nextFloat()});
                }
            } else if (kind < 0.70f) {
                float in = 0.9f + 1.2f * rng.nextFloat(), x = c[0] - c[2] * in, z = c[1] - c[3] * in;
                if (logs.size() < MOST_LOGS && c[4] < 0.45f && dry(x, z) && !near(logs, x, z, 16f) && level(x, z, 1.6f) < 0.8f && lonely(x, z, 2f, settlements)) {
                    logs.add(new float[]{x, z, c[2], c[3], rng.nextFloat()});
                }
            } else if (kind < 0.80f) {
                float in = 1.6f + 2.2f * rng.nextFloat(), x = c[0] - c[2] * in, z = c[1] - c[3] * in;
                if (wrecks.size() < MOST_WRECKS && c[4] < 0.40f && ashore(x, z, c[2], c[3]) && !near(wrecks, x, z, 110f) && !near(logs, x, z, 7f) && level(x, z, 2.6f) < 1.1f && map.coverAt(x, z) + map.coverAt(x + 2f, z) + map.coverAt(x - 2f, z) + map.coverAt(x, z + 2f) + map.coverAt(x, z - 2f) < 0.35f && lonely(x, z, 5f, settlements)) {
                    wrecks.add(new float[]{x, z, c[2], c[3], rng.nextFloat()});
                }
            } else if (skerries.size() < MOST_ROCKS && c[4] > 0.7f) {
                float off = 1.8f + 3.6f * rng.nextFloat(), x = c[0] + c[2] * off, z = c[1] + c[3] * off;
                boolean free = lonely(x, z, 3f, settlements);
                for (int q = 0; q < 8 && free; q++) {
                    free = sea(x + (float) Math.cos(q * Math.PI / 4) * 1.5f, z + (float) Math.sin(q * Math.PI / 4) * 1.5f);
                }
                for (Skerry s : skerries) {
                    free &= Math.hypot(s.x - x, s.z - z) > 13f;
                }
                if (free) {
                    skerries.add(new Skerry(x, z));
                }
            }
        }
        // The timber lies clear of the ribs.
        logs.removeIf(l -> near(wrecks, l[0], l[1], 7f));
        wrack.removeIf(l -> near(wrecks, l[0], l[1], 3f));
    }

    /** The sea itself, up to the very shore; not a river, nor a lake high up. */
    private boolean sea(float x, float z) {
        int i = Math.round(x), j = Math.round(z);
        return i > 0 && j > 0 && i < BattleMap.VERTS - 1 && j < BattleMap.VERTS - 1 && map.isWater(i, j) && map.elevation(i, j) < 0.01f && map.riverDepthAt(x, z) < 0.01f;
    }

    private boolean dry(float x, float z) {
        return Unit.passable(map, x, z, false) && map.groundAt(x, z) > 0.03f && map.marshAt(x, z) < 0.2f && map.tracks().roadAt(x, z) < 0.2f;
    }

    /** Whether a whole hull lies on land there, along the shore. */
    private boolean ashore(float x, float z, float ox, float oz) {
        for (int i = -2; i <= 2; i++) {
            for (int j = -1; j <= 1; j++) {
                if (!dry(x - oz * 1.4f * i + ox * 1.1f * j, z + ox * 1.4f * i + oz * 1.1f * j)) {
                    return false;
                }
            }
        }
        return true;
    }

    private float level(float x, float z, float r) {
        float low = Float.MAX_VALUE, high = -Float.MAX_VALUE;
        for (int q = 0; q < 8; q++) {
            float g = map.groundAt(x + (float) Math.cos(q * Math.PI / 4) * r, z + (float) Math.sin(q * Math.PI / 4) * r);
            low = Math.min(low, g);
            high = Math.max(high, g);
        }
        return high - low;
    }

    // ---------------------------------------------------------------- drawing

    private static float hash(float a, float b, int k) {
        return Churchyards.hash(a, b, k);
    }

    private static int square(float x, float z) {
        int i = Math.max(0, Math.min(CUT - 1, (int) (x * CUT / BattleMap.VERTS))), j = Math.max(0, Math.min(CUT - 1, (int) (z * CUT / BattleMap.VERTS)));
        return j * CUT + i;
    }

    private void lay() {
        Carpentry[] things = new Carpentry[CUT * CUT], foam = new Carpentry[CUT * CUT];
        Shade dark = new Shade(map);
        for (float[] w : wrack) {
            weed(at(things, w[0], w[1]), w);
        }
        for (float[] l : logs) {
            timber(at(things, l[0], l[1]), l);
            dark.lightly(l[0], l[1], 1.0f, 0.4f, 0.30f);
        }
        for (float[] w : wrecks) {
            wreck(at(things, w[0], w[1]), w);
            dark.lightly(w[0], w[1], 2.0f, 0.9f, 0.34f);
        }
        for (Skerry s : skerries) {
            rocks(at(things, s.x, s.z), at(foam, s.x, s.z), s);
        }
        for (int k = 0; k < things.length; k++) {
            if (things[k] != null) {
                Geometry g = BridgeMesh.unpicked("shore", solid);
                g.setMesh(things[k].mesh());
                g.updateModelBound();
                node.attachChild(g);
                corners += g.getMesh().getVertexCount();
            }
            if (foam[k] != null) {
                Geometry g = BridgeMesh.unpicked("swell", afloat);
                g.setQueueBucket(RenderQueue.Bucket.Transparent);
                g.setMesh(foam[k].mesh());
                g.updateModelBound();
                node.attachChild(g);
            }
        }
        node.attachChild(dark.done(assets));
    }

    private static Carpentry at(Carpentry[] all, float x, float z) {
        int k = square(x, z);
        if (all[k] == null) {
            all[k] = new Carpentry();
        }
        return all[k];
    }

    /** A tangle of weed thrown down along the line the last tide reached, shells in it, seldom a starfish. */
    private void weed(Carpentry c, float[] w) {
        float ax = -w[3], az = w[2];
        int n = 20 + (int) (10 * w[4]);
        for (int k = 0; k < n; k++) {
            float h = hash(w[0] + k, w[1], 151), along = (hash(w[0], w[1] + k, 152) - 0.5f) * (k % 3 == 0 ? 2.4f : 1.3f), in = (h - 0.5f) * 0.34f, x = w[0] + ax * along + w[2] * in, z = w[1] + az * along + w[3] * in;
            double a = Math.atan2(az, ax) + (hash(x, z, 153) - 0.5f) * 1.5f + (k % 2 == 0 ? 0 : Math.PI);
            c.leaf(x, map.groundAt(x, z) + 0.025f, z, (float) Math.cos(a), (float) Math.sin(a), 0.26f + 0.30f * h, 0.018f + 0.020f * h, 0.045f, 0.015f, h, Carpentry.dye(h < 0.6f ? WEED : KELP, 0.80f + 0.45f * h));
        }
        for (int k = 0; k < 4; k++) {
            float h = hash(w[0] + k, w[1], 154), along = (hash(w[0], w[1] + k, 155) - 0.5f) * 2.6f, in = (h - 0.4f) * 1.0f, x = w[0] + ax * along + w[2] * in, z = w[1] + az * along + w[3] * in;
            if (!dry(x, z)) {
                continue;
            }
            // Half a cockle, hollow side down.
            double a = h * 6.28;
            float s = 0.10f + 0.07f * h;
            c.leaf(x, map.groundAt(x, z) + 0.02f, z, (float) Math.cos(a), (float) Math.sin(a), s * 1.5f, s * 0.75f, s * 1.5f, 0f, h, Carpentry.dye(k % 2 == 0 ? SHELL : PINK, 0.92f + 0.15f * h));
        }
        if (w[4] > 0.86f) {
            float x = w[0] + w[2] * 0.25f + ax * 0.5f, z = w[1] + w[3] * 0.25f + az * 0.5f;
            for (int k = 0; k < 5; k++) {
                double a = k * Math.PI * 2 / 5 + w[4] * 40;
                c.leaf(x, map.groundAt(x, z) + 0.04f, z, (float) Math.cos(a), (float) Math.sin(a), 0.27f, 0.060f, 0.06f, 0.02f, 0.4f, Carpentry.dye(STAR, 1f));
            }
        }
    }

    /** A trunk without its bark, grey and smooth, with the stumps of roots and boughs. */
    private void timber(Carpentry c, float[] l) {
        double a = Math.atan2(l[2], -l[3]) + (l[4] - 0.5f) * 1.3f;
        float dx = (float) Math.cos(a), dz = (float) Math.sin(a), half = 1.1f + 0.9f * l[4], r = 0.13f + 0.09f * hash(l[0], l[1], 161);
        float x0 = l[0] - dx * half, z0 = l[1] - dz * half, x1 = l[0] + dx * half, z1 = l[1] + dz * half, y0 = map.groundAt(x0, z0) + r * 0.6f, y1 = map.groundAt(x1, z1) + r * 0.8f + 0.12f;
        float mid = map.groundAt(l[0], l[1]) + r * 0.55f;
        // Not through a hump in the sand.
        float lift = Math.max(0f, mid - (y0 + y1) / 2f);
        y0 += lift;
        y1 += lift;
        float[] rgb = Carpentry.dye(BLEACHED, 0.90f + 0.2f * l[4]);
        c.log(x0, y0, z0, x1, y1, z1, r, r * 0.62f, Carpentry.LOG, l[4], rgb, 1f, 0.05f, 0f);
        for (int k = 0; k < 5; k++) {
            // The roots, torn off short.
            double b = k * Math.PI * 2 / 5 + l[4] * 7;
            float up = (float) Math.sin(b), side = (float) Math.cos(b), len = 0.30f + 0.28f * hash(l[0] + k, l[1], 162);
            c.log(x0, y0, z0, x0 - dx * len * 0.8f - dz * side * len, Math.max(map.groundAt(x0, z0) - 0.05f, y0 + up * len), z0 - dz * len * 0.8f + dx * side * len, r * 0.62f, 0.025f, Carpentry.LOG, 0.17f * k, rgb, 1f, 0.03f, 0f);
        }
        for (int k = 0; k < 3; k++) {
            float t = 0.35f + 0.22f * k, h = hash(l[0], l[1] + k, 163), side = k % 2 == 0 ? 1f : -1f, len = 0.35f + 0.55f * h, x = x0 + (x1 - x0) * t, z = z0 + (z1 - z0) * t, y = y0 + (y1 - y0) * t;
            c.log(x, y, z, x + dx * len * 0.6f - dz * side * len * 0.7f, y + len * (0.25f + 0.6f * h), z + dz * len * 0.6f + dx * side * len * 0.7f, r * 0.38f, 0.018f, Carpentry.LOG, h, rgb, 1f, 0.04f, 0f);
        }
    }

    /** A boat that did not come home: keel and ribs, heeled over and filled with sand, a few strakes still on. */
    private void wreck(Carpentry c, float[] w) {
        // Along the shore, more or less, her bow a little inland.
        double a = Math.atan2(w[2], -w[3]) + (w[4] - 0.5f) * 0.9f;
        float dx = (float) Math.cos(a), dz = (float) Math.sin(a), sx = -dz, sz = dx, g = map.groundAt(w[0], w[1]) - 0.22f, heel = 0.30f + 0.12f * w[4];
        float ch = (float) Math.cos(heel), sh = (float) Math.sin(heel);
        float[] rgb = Carpentry.dye(OLD, 1.02f), pale = Carpentry.dye(BLEACHED, 0.9f);
        int ribs = 9;
        float[][][] frame = new float[ribs * 2][][];
        for (int k = 0; k < ribs; k++) {
            float t = -1f + 2f * k / (ribs - 1f), along = t * 2.75f, wide = 1.25f * (float) Math.pow(1f - Math.abs(t * 0.96f), 0.55), keel = 0.42f * t * t;
            for (int e = -1; e <= 1; e += 2) {
                float h = hash(w[0] + k, w[1] + e, 171), whole = h < 0.18f ? 0.45f : h < 0.45f ? 0.75f : 1f;
                float[][] p = new float[5][];
                for (int q = 0; q < 5; q++) {
                    // Out along the bottom, round the bilge, and up.
                    double b = Math.PI / 2 * q / 4 * whole;
                    float side = wide * (float) Math.sin(b) * e, up = keel + 1.22f * (1f - (float) Math.cos(b));
                    p[q] = place(w, dx, dz, sx, sz, g, ch, sh, along, side, up);
                }
                for (int q = 0; q < 4; q++) {
                    c.log(p[q][0], p[q][1], p[q][2], p[q + 1][0], p[q + 1][1], p[q + 1][2], 0.070f - 0.008f * q, 0.062f - 0.008f * q, Carpentry.LOG, h, rgb, 0.6f, 0.006f, 0f);
                }
                frame[k * 2 + (e + 1) / 2] = p;
            }
        }
        float[][] keel = new float[7][];
        for (int k = 0; k < 7; k++) {
            float t = -1f + 2f * k / 6f;
            keel[k] = place(w, dx, dz, sx, sz, g, ch, sh, t * 2.85f, 0f, 0.44f * t * t - 0.05f);
        }
        for (int k = 0; k < 6; k++) {
            c.log(keel[k][0], keel[k][1], keel[k][2], keel[k + 1][0], keel[k + 1][1], keel[k + 1][2], 0.095f, 0.095f, Carpentry.LOG, 0.4f, rgb, 0.8f, 0f, 0f);
        }
        // The stem still stands; the stern post has broken off short.
        float[] s0 = place(w, dx, dz, sx, sz, g, ch, sh, 3.10f, 0f, 1.15f), s1 = place(w, dx, dz, sx, sz, g, ch, sh, 3.22f, 0f, 2.05f), t0 = place(w, dx, dz, sx, sz, g, ch, sh, -3.02f, 0f, 0.95f);
        c.log(keel[6][0], keel[6][1], keel[6][2], s0[0], s0[1], s0[2], 0.095f, 0.085f, Carpentry.LOG, 0.7f, rgb, 0.8f, 0f, 0f);
        c.log(s0[0], s0[1], s0[2], s1[0], s1[1], s1[2], 0.085f, 0.060f, Carpentry.LOG, 0.2f, rgb, 0.8f, 0f, 0f);
        c.log(keel[0][0], keel[0][1], keel[0][2], t0[0], t0[1], t0[2], 0.090f, 0.075f, Carpentry.LOG, 0.5f, rgb, 0.8f, 0f, 0f);
        for (int row = 1; row <= 3; row++) {
            for (int e = 0; e < 2; e++) {
                for (int k = 0; k + 1 < ribs; k++) {
                    // The lower a strake the more of it is left, and most of it on the side she lies on.
                    if (hash(w[0] + k + row * 11, w[1] + e, 172) > (row == 1 ? 0.85f : row == 2 ? 0.60f : 0.38f) - (e == 1 ? 0.15f : 0f)) {
                        continue;
                    }
                    float[] p = frame[k * 2 + e][row], q = frame[k * 2 + 2 + e][row], u = frame[k * 2 + e][row + 1];
                    float bx = (q[0] - p[0]) / 2f, by = (q[1] - p[1]) / 2f, bz = (q[2] - p[2]) / 2f, vx = u[0] - p[0], vy = u[1] - p[1], vz = u[2] - p[2], l = Math.max(0.05f, (float) Math.sqrt(vx * vx + vy * vy + vz * vz));
                    vx *= 0.15f / l;
                    vy *= 0.15f / l;
                    vz *= 0.15f / l;
                    float nx = vy * bz - vz * by, ny = vz * bx - vx * bz, nz = vx * by - vy * bx, m = Math.max(1e-5f, (float) Math.sqrt(nx * nx + ny * ny + nz * nz)), h = hash(p[0], p[2], 173);
                    c.beam(p[0] + bx, p[1] + by, p[2] + bz, new float[]{vx, vy, vz}, new float[]{bx * 1.02f, by * 1.02f, bz * 1.02f}, new float[]{nx / m * 0.018f, ny / m * 0.018f, nz / m * 0.018f}, h, Carpentry.dye(OLD, 0.88f + 0.3f * h));
                }
            }
        }
        for (int k = 0; k < 4; k++) {
            // Boards that have come away, about her.
            float h = hash(w[0] + k, w[1], 174), x = w[0] + dx * (h * 5f - 2.5f) + sx * (k % 2 == 0 ? 1.9f : -1.8f), z = w[1] + dz * (h * 5f - 2.5f) + sz * (k % 2 == 0 ? 1.9f : -1.8f);
            if (dry(x, z)) {
                double b = a + (h - 0.5f) * 1.6;
                c.beam(x, map.groundAt(x, z) + 0.03f, z, new float[]{-(float) Math.sin(b) * 0.13f, 0f, (float) Math.cos(b) * 0.13f}, new float[]{(float) Math.cos(b) * 0.65f, 0.02f, (float) Math.sin(b) * 0.65f}, new float[]{0f, 0.02f, 0f}, h, pale);
            }
        }
    }

    /** From the boat's own measure to the world: along her, to her right and up, heeled over. */
    private static float[] place(float[] w, float dx, float dz, float sx, float sz, float g, float ch, float sh, float along, float side, float up) {
        float s = side * ch + up * sh, u = up * ch - side * sh;
        return new float[]{w[0] + dx * along + sx * s, g + u, w[1] + dz * along + sz * s};
    }

    /** A great rock and lesser ones by it, black where the water reaches, and the swell about each. */
    private void rocks(Carpentry c, Carpentry foam, Skerry s) {
        int n = 2 + (int) (2.99f * hash(s.x, s.z, 181));
        for (int k = 0; k < n; k++) {
            float h = hash(s.x + k, s.z, 182), a = h * 40f, d = k == 0 ? 0f : 1.5f + 0.7f * h, x = s.x + (float) Math.cos(a) * d, z = s.z + (float) Math.sin(a) * d, r = k == 0 ? 0.95f + 0.45f * h : 0.35f + 0.35f * h;
            if (!sea(x, z)) {
                continue;
            }
            float level = SettlementMesh.surface(map, x, z), high = r * (0.75f + 0.55f * hash(s.x, s.z + k, 183));
            int since = c.corners();
            c.crag(x, level + high * 0.18f, z, (float) Math.cos(a), (float) Math.sin(a), r * 1.15f, high * 1.1f, r, h, Carpentry.dye(h < 0.4f ? WARM : ROCK, 0.82f + 0.3f * h), k == 0);
            c.soak(since, level);
            if (r > 0.45f) {
                s.heads.add(new float[]{x - s.x, high * 0.98f, z - s.z});
            }
            float w = r * 2.05f;
            int[][] f = {{-1, -1}, {1, -1}, {1, 1}, {-1, -1}, {1, 1}, {-1, 1}};
            for (int[] q : f) {
                foam.corner(x + q[0] * w, level + 0.07f, z + q[1] * w, 0f, 1f, 0f, q[0], q[1], Carpentry.SWELL + h * 0.98f, 0f, new float[]{0.80f, 0.88f, 0.90f}, 0.85f);
            }
        }
    }
}
