package com.crownandblade.render;

import com.crownandblade.render.bake.Structures;
import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Landmarks;
import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector4f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * The wayside shrine, the ring of standing stones and the beacon on its
 * hill, built of solid stone and wood to the measure of the people. The
 * pilgrims, the mist and the lights about them are in Haunts and OldAir, the
 * fire of a beacon in WorldSprites.
 */
public final class Monuments {

    private static final int GREY = 0xB2ADA2, WARM = 0xB6AA97, OAK = 0x94836A, BOARD = 0xA8967A, SHINGLE = 0x9C8E78, IRON = 0x86817A, GOLD = 0xD8B04C, WAX = 0xF0E6CC, BARK = 0x92806A, CHAR = 0x2A2622;
    /** The ring: how far its stones are from the middle. */
    static final float RING = 4.7f;
    /** The slab with the candles before a shrine: across from the middle and forward, and how much larger than Structures has it. */
    static final float SLAB_X = -1.95f, SLAB_Z = 1.25f, SLAB = 1.9f;
    /** How high a pyre stands, and its post. */
    private static final float PYRE = 3.7f, POST = 5.1f;
    private static final int LOGS = 20;

    private static final class Place {
        final Node node = new Node("monument");
        Geometry body, shade;
        final Geometry[] candles = new Geometry[Structures.CANDLES];
        int state = -1;
    }

    private final AssetManager assets;
    private final BattleMap map;
    private final Node node = new Node("monuments");
    private final Material solid, dry;
    private final Map<Landmarks.Site, Place> all = new IdentityHashMap<>();

    public Monuments(AssetManager assets, BattleMap map) {
        this.assets = assets;
        this.map = map;
        solid = BridgeMesh.timber(assets, false);
        dry = BridgeMesh.timber(assets, false);
    }

    public Node node() {
        return node;
    }

    /** Whether a site is shown here, and not by its picture. */
    static boolean shows(Landmarks.Site s) {
        return s.kind == Landmarks.Kind.SHRINE || s.kind == Landmarks.Kind.STONES || s.kind == Landmarks.Kind.BEACON;
    }

    /** For tests: places, corners of the largest. */
    public int[] counts() {
        int[] n = {all.size(), 0};
        for (Place p : all.values()) {
            n[1] = Math.max(n[1], p.body.getMesh().getVertexCount());
        }
        return n;
    }

    public void light(float time, ColorRGBA tint, float clouds, float mist, Wind air, float snow, float wet, float blaze) {
        BridgeMesh.light(solid, time, tint, clouds, mist, air, snow, wet, blaze);
        // Under a roof.
        BridgeMesh.light(dry, time, tint, clouds, mist, air, 0f, 0f, blaze);
    }

    public void fires(Vector4f[] fires, int count) {
        BridgeMesh.fires(solid, fires, count);
        BridgeMesh.fires(dry, fires, count);
    }

    /** Follows what is built, stacked and burnt. */
    void update() {
        List<Landmarks.Site> sites = map.landmarks().all();
        for (Landmarks.Site s : sites) {
            if (!shows(s)) {
                continue;
            }
            Place p = all.get(s);
            if (p == null) {
                p = new Place();
                all.put(s, p);
                node.attachChild(p.node);
            }
            int state = s.kind != Landmarks.Kind.BEACON ? 0 : s.lit > 0f ? 100 : s.work >= 1f ? LOGS : (int) (s.work * LOGS);
            if (state == p.state) {
                continue;
            }
            build(p, s, state);
            p.state = state;
        }
        if (all.size() > sites.size()) {
            for (Iterator<Map.Entry<Landmarks.Site, Place>> i = all.entrySet().iterator(); i.hasNext(); ) {
                Map.Entry<Landmarks.Site, Place> e = i.next();
                if (!sites.contains(e.getKey())) {
                    e.getValue().node.removeFromParent();
                    i.remove();
                }
            }
        }
    }

    /** Shows the first so many of a shrine's candles. */
    void candles(Landmarks.Site s, int standing) {
        Place p = all.get(s);
        for (int k = 0; p != null && k < p.candles.length; k++) {
            if (p.candles[k] != null) {
                p.candles[k].setCullHint(k < standing ? Spatial.CullHint.Inherit : Spatial.CullHint.Always);
            }
        }
    }

    private void build(Place p, Landmarks.Site s, int state) {
        Carpentry c = new Carpentry();
        Shade dark = new Shade(map);
        float g = map.groundAt(s.x, s.z);
        if (s.kind == Landmarks.Kind.SHRINE) {
            Carpentry under = new Carpentry();
            shrine(c, under, s, g);
            Geometry niche = BridgeMesh.unpicked("niche", dry);
            niche.setMesh(under.mesh());
            niche.updateModelBound();
            p.node.attachChild(niche);
            dark.under(s.x, s.z, 1.15f, 3.2f, 0.40f);
            float[] at = Structures.spot(1, SLAB_X, 0, SLAB_Z);
            for (int k = 0; k < p.candles.length; k++) {
                p.candles[k] = candle(s.x + at[0], map.groundAt(s.x + at[0], s.z + at[2]), s.z + at[2], k);
                p.node.attachChild(p.candles[k]);
            }
        } else if (s.kind == Landmarks.Kind.STONES) {
            ring(c, dark, s, g);
        } else {
            beacon(c, s, g, state);
            dark.under(s.x, s.z, 2.0f, state > 8 ? 3f : 1f, 0.38f);
        }
        if (p.body == null) {
            p.body = BridgeMesh.unpicked("monument", solid);
            p.node.attachChild(p.body);
        }
        p.body.setMesh(c.mesh());
        p.body.updateModelBound();
        if (p.shade != null) {
            p.shade.removeFromParent();
        }
        p.shade = dark.done(assets);
        p.node.attachChild(p.shade);
    }

    private static float hash(float a, float b, int k) {
        return Churchyards.hash(a, b, k);
    }

    // ------------------------------------------------------------- the shrine

    /** The way it faces: between those who kneel before it and the viewer; and across. */
    private static final float FX = 0.92388f, FZ = 0.38268f, SX = 0.38268f, SZ = -0.92388f;

    private static float[] across(float k) {
        return new float[]{SX * k, 0f, SZ * k};
    }

    private static float[] forward(float k) {
        return new float[]{FX * k, 0f, FZ * k};
    }

    private static float[] up(float k) {
        return new float[]{0f, k, 0f};
    }

    private void shrine(Carpentry c, Carpentry under, Landmarks.Site s, float g) {
        float x = s.x, z = s.z, low = g;
        for (int q = 0; q < 8; q++) {
            low = Math.min(low, map.groundAt(x + (float) Math.cos(q * Math.PI / 4) * 1.1f, z + (float) Math.sin(q * Math.PI / 4) * 1.1f));
        }
        // On the brink of a fall it stands on the edge, and not on a tower.
        low = Math.max(low, g - 1.2f);
        // Three steps of dressed stone, each laid of several.
        float[] half = {1.02f, 0.78f, 0.56f};
        float y = low - 0.12f;
        for (int r = 0; r < 3; r++) {
            float high = r == 0 ? (g - low) / 2f + 0.20f : 0.15f;
            for (int i = 0; i < 9; i++) {
                float a = (i % 3 - 1) * half[r] * 0.667f, b = (i / 3 - 1) * half[r] * 0.667f, h = hash(x + i, z + r, 301);
                c.block(x + SX * a + FX * b, y + high, z + SZ * a + FZ * b, across(half[r] * 0.327f), up(high), forward(half[r] * 0.327f), h, Carpentry.dye(h < 0.3f ? WARM : GREY, 0.88f + 0.24f * h));
            }
            y += high * 2f;
        }
        float[] oak = Carpentry.dye(OAK, 1f);
        // The post, a collar at its foot, knees under the box, ribbons tied round it.
        c.beam(x, y + 0.80f, z, across(0.135f), up(0.82f), forward(0.135f), 0.3f, oak);
        c.block(x, y + 0.07f, z, across(0.24f), up(0.09f), forward(0.24f), 0.5f, Carpentry.dye(GREY, 1.05f));
        int[] ribbon = {0xB84840, 0xE4DCC6, 0x54789E};
        for (int k = 0; k < 3; k++) {
            float ry = y + 0.52f + 0.13f * k;
            float[] dye = Carpentry.dye(ribbon[k], 1f);
            for (int e = -1; e <= 1; e += 2) {
                c.beam(x + SX * 0.142f * e, ry, z + SZ * 0.142f * e, up(0.030f), forward(0.15f), across(0.006f), 0.5f, dye);
                c.beam(x + FX * 0.142f * e, ry, z + FZ * 0.142f * e, up(0.030f), across(0.15f), forward(0.006f), 0.5f, dye);
            }
            c.leaf(x + FX * 0.15f + SX * 0.10f, ry, z + FZ * 0.15f + SZ * 0.10f, SX * 0.8f + FX * 0.6f, SZ * 0.8f + FZ * 0.6f, 0.26f, 0.035f, 0.02f, 0.30f, 0.4f, dye);
        }
        float b0 = y + 1.62f;
        for (int k = 0; k < 4; k++) {
            float ax = k < 2 ? SX * (k * 2 - 1) : FX * ((k - 2) * 2 - 1), az = k < 2 ? SZ * (k * 2 - 1) : FZ * ((k - 2) * 2 - 1);
            c.log(x + ax * 0.10f, b0 - 0.46f, z + az * 0.10f, x + ax * 0.42f, b0 - 0.02f, z + az * 0.42f, 0.050f, 0.050f, Carpentry.LOG, 0.2f * k, oak, 0f, 0f, 0f);
        }
        // The box: a floor, a back, two sides; open in front under an arch.
        under.beam(x, b0, z, forward(0.42f), across(0.56f), up(0.045f), 0.4f, Carpentry.dye(BOARD, 0.95f));
        for (int k = 0; k < 4; k++) {
            float a = -0.39f + 0.26f * k, h = hash(x, z + k, 302);
            under.beam(x + SX * a - FX * 0.34f, b0 + 0.55f, z + SZ * a - FZ * 0.34f, across(0.125f), up(0.52f), forward(0.025f), h, Carpentry.dye(BOARD, 0.80f + 0.3f * h));
        }
        under.beam(x - FX * 0.305f, b0 + 0.55f, z - FZ * 0.305f, across(0.47f), up(0.50f), forward(0.006f), 0.5f, Carpentry.dye(0x40547C, 1f));
        for (int e = -1; e <= 1; e += 2) {
            for (int k = 0; k < 2; k++) {
                under.beam(x + SX * 0.51f * e + FX * (-0.17f + 0.33f * k), b0 + 0.55f, z + SZ * 0.51f * e + FZ * (-0.17f + 0.33f * k), forward(0.16f), up(0.52f), across(0.025f), 0.3f + 0.3f * k, Carpentry.dye(BOARD, 0.9f + 0.1f * k));
            }
            under.beam(x + SX * 0.49f * e + FX * 0.36f, b0 + 0.55f, z + SZ * 0.49f * e + FZ * 0.36f, across(0.055f), up(0.55f), forward(0.05f), 0.6f, oak);
            for (int k = 0; k < 3; k++) {
                // The arch, in three pieces a side.
                double a0 = Math.PI / 2 * k / 3, a1 = Math.PI / 2 * (k + 1) / 3;
                float x0 = 0.45f * (float) Math.cos(a0) * e, y0 = 0.72f + 0.30f * (float) Math.sin(a0), x1 = 0.45f * (float) Math.cos(a1) * e, y1 = 0.72f + 0.30f * (float) Math.sin(a1);
                under.log(x + SX * x0 + FX * 0.37f, b0 + y0, z + SZ * x0 + FZ * 0.37f, x + SX * x1 + FX * 0.37f, b0 + y1, z + SZ * x1 + FZ * 0.37f, 0.045f, 0.045f, Carpentry.PLANK, 0.4f, Carpentry.dye(BOARD, 1.1f), 0f, 0f, 0f);
            }
        }
        // She who is carved there, in a blue cloak, gold about her head.
        under.turned(x, b0 + 0.04f, z, new float[]{0.19f, 0.20f, 0.15f, 0.13f, 0.05f}, new float[]{0f, 0.10f, 0.35f, 0.48f, 0.56f}, 12, Carpentry.CAP + 0.3f, Carpentry.dye(0x5878B0, 1f), 0f);
        under.beam(x + FX * 0.135f, b0 + 0.28f, z + FZ * 0.135f, across(0.055f), up(0.22f), forward(0.05f), 0.5f, Carpentry.dye(0xEAE2D0, 1f));
        ball(under, x + FX * 0.02f, b0 + 0.665f, z + FZ * 0.02f, 0.095f, 0xE4BE98);
        for (int k = 0; k < 12; k++) {
            double a = k * Math.PI / 6, d = a + Math.PI / 6;
            float r = 0.165f;
            under.log(x + SX * r * (float) Math.cos(a) - FX * 0.05f, b0 + 0.68f + r * (float) Math.sin(a), z + SZ * r * (float) Math.cos(a) - FZ * 0.05f, x + SX * r * (float) Math.cos(d) - FX * 0.05f, b0 + 0.68f + r * (float) Math.sin(d),
                    z + SZ * r * (float) Math.cos(d) - FZ * 0.05f, 0.016f, 0.016f, Carpentry.CAP, 0.5f, Carpentry.dye(GOLD, 1.05f), 0f, 0f, 0f);
        }
        // The roof, of shingles, wide enough to keep the rain off her, and an iron cross.
        float eaves = b0 + 1.08f, ridge = eaves + 0.62f, run = 0.80f, slope = (ridge - eaves) / run;
        for (int e = -1; e <= 1; e += 2) {
            for (int r = 0; r < 4; r++) {
                for (int k = 0; k < 5; k++) {
                    float h = hash(x + k + 9 * r, z + e, 303), out = run * (r + 0.55f) / 4f, along = -0.52f + 0.26f * k + (r % 2 == 0 ? 0f : 0.05f), half2 = run / 4f * 0.68f;
                    c.beam(x + SX * out * e + FX * along, ridge - out * slope + 0.03f + 0.012f * h, z + SZ * out * e + FZ * along, forward(0.122f), new float[]{SX * half2 * e, -half2 * slope, SZ * half2 * e}, up(0.016f), h, Carpentry.dye(SHINGLE, 0.78f + 0.4f * h));
                }
            }
            for (int d = -1; d <= 1; d += 2) {
                c.log(x + FX * 0.66f * d, ridge + 0.02f, z + FZ * 0.66f * d, x + SX * (run + 0.03f) * e + FX * 0.66f * d, eaves - 0.01f, z + SZ * (run + 0.03f) * e + FZ * 0.66f * d, 0.040f, 0.040f, Carpentry.PLANK, 0.4f, oak, 0f, 0f, 0f);
            }
        }
        c.beam(x, ridge + 0.07f, z, across(0.055f), forward(0.70f), up(0.025f), 0.3f, oak);
        c.log(x, ridge + 0.05f, z, x, ridge + 0.62f, z, 0.024f, 0.020f, Carpentry.CAP, 0.4f, Carpentry.dye(IRON, 1.2f), 0f, 0f, 0f);
        c.log(x - SX * 0.17f, ridge + 0.42f, z - SZ * 0.17f, x + SX * 0.17f, ridge + 0.42f, z + SZ * 0.17f, 0.020f, 0.020f, Carpentry.CAP, 0.4f, Carpentry.dye(IRON, 1.2f), 0f, 0f, 0f);
        // Flowers in a jar on the upper step, and more at the foot.
        flowers(c, x + SX * 0.40f + FX * 0.38f, y, z + SZ * 0.40f + FZ * 0.38f, true);
        for (int k = 0; k < 3; k++) {
            float a = 0.75f - 0.7f * k, px = x + SX * a + FX * 1.22f, pz = z + SZ * a + FZ * 1.22f;
            flowers(c, px, map.groundAt(px, pz), pz, false);
        }
        slab(c, s);
        // Somewhere to kneel: a split log, worn hollow.
        float[] k0 = Structures.spot(1, 0.3, 0, 2.05);
        c.beam(x + k0[0], map.groundAt(x + k0[0], z + k0[2]) + 0.09f, z + k0[2], forward(0.16f), across(1.0f), up(0.075f), 0.6f, Carpentry.dye(BOARD, 0.95f));
    }

    static void ball(Carpentry c, float x, float y, float z, float r, int rgb) {
        c.turned(x, y - r, z, new float[]{r * 0.05f, r * 0.62f, r, r * 0.80f, r * 0.05f}, new float[]{0f, r * 0.25f, r, r * 1.6f, r * 2f}, 9, Carpentry.CAP + 0.4f, Carpentry.dye(rgb, 1f), 0f);
    }

    static void flowers(Carpentry c, float x, float y, float z, boolean jar) {
        if (jar) {
            c.turned(x, y, z, new float[]{0.075f, 0.11f, 0.095f, 0.065f, 0.08f}, new float[]{0f, 0.09f, 0.17f, 0.21f, 0.24f}, 10, Carpentry.CAP + 0.3f, Carpentry.dye(0xB07A58, 1f), 0f);
            y += 0.22f;
        }
        int[] bloom = {0xE6CC5C, 0xCC5A50, 0xEEEAE0, 0x9A70BC};
        for (int k = 0; k < 9; k++) {
            float a = k * 2.4f, q = 0.17f * (float) Math.sqrt((k + 0.5f) / 9f), h = hash(x + k, z, 304), hx = x + (float) Math.cos(a) * q, hz = z + (float) Math.sin(a) * q, high = 0.24f + 0.14f * h;
            c.log(x + (hx - x) * 0.3f, y - 0.03f, z + (hz - z) * 0.3f, hx, y + high, hz, 0.009f, 0.007f, Carpentry.ROPE, h, Carpentry.dye(0x7C9858, 1f), 0f, 0f, 0f);
            for (int p = 0; p < 5; p++) {
                float b = p * 1.2566f + h * 6f;
                c.leaf(hx, y + high, hz, (float) Math.cos(b), (float) Math.sin(b), 0.055f, 0.022f, 0.02f, 0f, 0.5f, Carpentry.dye(bloom[(k + (int) (h * 3)) & 3], 1f));
            }
        }
    }

    /** The flat stone before a shrine, and the wax that has run down on it. */
    private void slab(Carpentry c, Landmarks.Site s) {
        float[] at = Structures.spot(1, SLAB_X, 0, SLAB_Z);
        float x = s.x + at[0], z = s.z + at[2], g = map.groundAt(x, z);
        c.crag(x, g + 0.02f, z, FX, FZ, 0.62f * SLAB, 0.115f * SLAB * 1.25f, 0.36f * SLAB, 0.4f, Carpentry.dye(GREY, 1f), true);
        for (int k = 0; k < 9; k++) {
            float h = hash(x + k, z, 305), a = (h - 0.5f) * 0.72f * SLAB, b = (hash(x, z + k, 306) - 0.5f) * 0.28f * SLAB;
            c.cap(x + SX * a + FX * b, g + 0.112f * SLAB, z + SZ * a + FZ * b, 0.05f + 0.05f * h, 0.025f, h, Carpentry.dye(WAX, 0.92f), 0f);
        }
    }

    private Geometry candle(float x, float g, float z, int k) {
        float[] w = Structures.wick(k);
        float px = x + w[0] * SLAB, pz = z + w[2] * SLAB, top = g + w[1] * SLAB, h = hash(k, 3f, 307);
        Carpentry c = new Carpentry();
        c.log(px, g + 0.09f * SLAB, pz, px, top - 0.02f, pz, 0.052f, 0.046f, Carpentry.CAP, h, Carpentry.dye(WAX, 1f), 0f, 0f, 0f);
        c.log(px + 0.04f, g + 0.10f * SLAB, pz + 0.03f, px + 0.038f, top - 0.08f, pz + 0.028f, 0.022f, 0.012f, Carpentry.CAP, h, Carpentry.dye(WAX, 1.04f), 0f, 0f, 0f);
        c.log(px, top - 0.03f, pz, px, top + 0.03f, pz, 0.010f, 0.007f, Carpentry.ROPE, h, Carpentry.dye(CHAR, 1f), 0f, 0f, 0f);
        Geometry geom = BridgeMesh.unpicked("candle", solid);
        geom.setMesh(c.mesh());
        geom.updateModelBound();
        geom.setCullHint(Spatial.CullHint.Always);
        return geom;
    }

    // --------------------------------------------------------------- the ring

    private void ring(Carpentry c, Shade dark, Landmarks.Site s, float g) {
        int n = 12;
        float[][] tops = new float[n][];
        float turn = hash(s.x, s.z, 311) * 6.28f;
        for (int i = 0; i < n; i++) {
            float h = hash(s.x + i * 3, s.z, 312), a = turn + i * 6.2832f / n, ca = (float) Math.cos(a), sa = (float) Math.sin(a), x = s.x + ca * RING, z = s.z + sa * RING, y = map.groundAt(x, z);
            boolean pair = i == 1 || i == 2 || i == 7 || i == 8;
            float tall = pair ? 4.1f : 2.7f + 1.9f * h, wide = 0.62f + 0.16f * hash(s.x, s.z + i, 313), deep = 0.36f + 0.10f * h;
            float[] rgb = Carpentry.dye(h < 0.3f ? WARM : GREY, 0.86f + 0.24f * h);
            if (i == 4) {
                // Down in the grass, where it toppled inward: outside there may be trees.
                tall = 2.6f;
                float fx = s.x + ca * (RING - 0.1f), fz = s.z + sa * (RING - 0.1f), ex = fx - ca * tall, ez = fz - sa * tall;
                float rise = (map.groundAt(ex, ez) - map.groundAt(fx, fz)) / tall;
                menhir(c, fx, map.groundAt(fx, fz) + 0.16f, fz, new float[]{-ca, rise, -sa}, new float[]{-sa, 0f, ca}, new float[]{0f, 1f, 0f}, tall, wide, deep, h, rgb);
                dark.lightly(fx - ca * tall / 2f, fz - sa * tall / 2f, 1.5f, 0.5f, 0.34f);
                continue;
            }
            float lean = pair ? 0f : (hash(s.x + i, s.z, 314) - 0.5f) * 0.30f, l = (float) Math.sqrt(1f + lean * lean);
            float level = pair ? Math.max(map.groundAt(s.x + (float) Math.cos(turn + (i == 1 || i == 7 ? i : i - 1) * 6.2832f / n) * RING, s.z + (float) Math.sin(turn + (i == 1 || i == 7 ? i : i - 1) * 6.2832f / n) * RING),
                    map.groundAt(s.x + (float) Math.cos(turn + (i == 1 || i == 7 ? i + 1 : i) * 6.2832f / n) * RING, s.z + (float) Math.sin(turn + (i == 1 || i == 7 ? i + 1 : i) * 6.2832f / n) * RING)) : y;
            // Both of a pair reach the same height, whatever they stand on.
            float full = tall + level - y;
            menhir(c, x, y - 0.35f, z, new float[]{ca * lean / l, 1f / l, sa * lean / l}, new float[]{-sa, 0f, ca}, new float[]{ca, 0f, sa}, full + 0.35f, wide, deep, h, rgb);
            tops[i] = new float[]{x, y + full, z};
            dark.lightly(x, z, 0.70f, tall, 0.36f);
            for (int k = 0; k < 9; k++) {
                // Grass grows long where no scythe reaches.
                float b = k * 0.698f, q = hash(x + k, z, 315), px = x - sa * (wide + 0.05f) * (float) Math.cos(b) + ca * (deep + 0.06f) * (float) Math.sin(b), pz = z + ca * (wide + 0.05f) * (float) Math.cos(b) + sa * (deep + 0.06f) * (float) Math.sin(b);
                c.leaf(px, map.groundAt(px, pz) - 0.02f, pz, (float) Math.cos(b + a), (float) Math.sin(b + a), 0.18f + 0.14f * q, 0.022f, 0.55f + 0.35f * q, 0.02f, q, Carpentry.dye(0x86965E, 0.85f + 0.35f * q));
            }
        }
        for (int i = 1; i <= 7; i += 6) {
            // A lintel from one to the next.
            float[] a = tops[i], b = tops[i + 1];
            float dx = b[0] - a[0], dz = b[2] - a[2], l = (float) Math.hypot(dx, dz), h = hash(a[0], a[2], 316);
            dx /= l;
            dz /= l;
            menhir(c, a[0] - dx * 0.55f, (a[1] + b[1]) / 2f + 0.26f, a[2] - dz * 0.55f, new float[]{dx, 0f, dz}, new float[]{-dz, 0f, dx}, new float[]{0f, 1f, 0f}, l + 1.1f, 0.42f, 0.32f, h, Carpentry.dye(GREY, 0.95f + 0.1f * h));
        }
        // The altar in the middle, on two others; what has been left on it.
        for (int e = -1; e <= 1; e += 2) {
            menhir(c, s.x + SX * 0.85f * e, g - 0.3f, s.z + SZ * 0.85f * e, new float[]{0f, 1f, 0f}, new float[]{FX, 0f, FZ}, new float[]{SX, 0f, SZ}, 0.95f, 0.62f, 0.26f, 0.3f + 0.2f * e, Carpentry.dye(GREY, 0.9f));
        }
        float y = g + 0.80f;
        menhir(c, s.x - SX * 1.55f, y, s.z - SZ * 1.55f, new float[]{SX, 0f, SZ}, new float[]{FX, 0f, FZ}, new float[]{0f, 1f, 0f}, 3.1f, 0.92f, 0.20f, 0.6f, Carpentry.dye(WARM, 1.02f));
        dark.under(s.x, s.z, 1.5f, 0.9f, 0.40f);
        c.turned(s.x + SX * 0.45f, y + 0.16f, s.z + SZ * 0.45f, new float[]{0.10f, 0.20f, 0.22f, 0.19f, 0.03f}, new float[]{0f, 0.07f, 0.16f, 0.15f, 0.08f}, 12, Carpentry.CAP + 0.4f, Carpentry.dye(0xA8684A, 1f), 0f);
        for (int k = 0; k < 3; k++) {
            flowers(c, s.x - SX * (0.25f + 0.32f * k) + FX * 0.12f * (k - 1), y - 0.02f, s.z - SZ * (0.25f + 0.32f * k) + FZ * 0.12f * (k - 1), false);
        }
    }

    /** A rough stone from its foot along {@code up}: many-sided, no two sides alike, broken off at the top. */
    private static void menhir(Carpentry c, float x, float y, float z, float[] up, float[] wide, float[] deep, float tall, float hw, float hd, float own, float[] rgb) {
        int n = 9, rows = 5;
        float[][][] p = new float[rows + 2][n][];
        for (int k = 0; k <= rows + 1; k++) {
            float t = Math.min(1f, k / (float) rows), slim = k > rows ? 0f : 1.04f - 0.28f * t * t - (k == rows ? 0.16f : 0f), high = k > rows ? tall * 1.03f : tall * t;
            for (int i = 0; i < n; i++) {
                double a = i * 2 * Math.PI / n, ca = Math.cos(a), sa = Math.sin(a), sq = 1 / Math.max(Math.abs(ca), Math.abs(sa));
                float r = (float) (0.55 + 0.45 * sq) * slim * (0.88f + 0.24f * hash(i + own * 31f, k, 321)), h = high + (k == rows ? tall * 0.07f * (hash(i, own * 17f, 322) - 0.5f) : 0f), u = (float) ca * hw * r, v = (float) sa * hd * r;
                p[k][i] = new float[]{x + up[0] * h + wide[0] * u + deep[0] * v, y + up[1] * h + wide[1] * u + deep[1] * v, z + up[2] * h + wide[2] * u + deep[2] * v};
            }
        }
        float mx = x + up[0] * tall / 2f, my = y + up[1] * tall / 2f, mz = z + up[2] * tall / 2f;
        for (int k = 0; k <= rows; k++) {
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n;
                c.face(p[k][i], p[k][j], p[k + 1][j], mx, my, mz, own, rgb);
                if (k < rows) {
                    c.face(p[k][i], p[k + 1][j], p[k + 1][i], mx, my, mz, own, rgb);
                }
            }
        }
    }

    // ------------------------------------------------------------- the beacon

    /** @param logs how many are stacked, or 100 for a pyre alight */
    private void beacon(Carpentry c, Landmarks.Site s, float g, int logs) {
        float x = s.x, z = s.z;
        boolean lit = logs == 100;
        for (int k = 0; k < 19; k++) {
            float a = k * 6.2832f / 19f, h = hash(x + k, z, 331), r = 0.28f + 0.12f * h, px = x + (float) Math.cos(a) * 2.35f, pz = z + (float) Math.sin(a) * 2.35f;
            c.crag(px, map.groundAt(px, pz) + r * 0.35f, pz, (float) Math.cos(a), (float) Math.sin(a), r * 1.15f, r * 0.85f, r * 0.9f, h, Carpentry.dye(h < 0.3f ? WARM : GREY, 0.80f + 0.34f * h), false);
        }
        float[] burnt = Carpentry.dye(0x7E766C, 1f);
        for (int q = 0; q < 6; q++) {
            // Ash, lying as the ground lies.
            for (int e = 0; e < 18; e++) {
                for (int[] t : new int[][]{{0, 0}, {0, 1}, {1, 1}, {0, 0}, {1, 1}, {1, 0}}) {
                    float far = 2.15f * (q + t[0]) / 6f, a = (e + t[1]) * 6.2832f / 18f, px = x + (float) Math.cos(a) * far, pz = z + (float) Math.sin(a) * far;
                    c.corner(px, map.groundAt(px, pz) + 0.09f - 0.02f * (q + t[0]) / 6f, pz, 0f, 1f, 0f, px, pz, Carpentry.SOIL + 0.4f, 9f, burnt, 0f);
                }
            }
        }
        // The post, with pegs to climb by and an iron basket for the watch fire.
        float[] pole = Carpentry.dye(lit ? 0x3A322A : 0xA4947A, 1f);
        c.log(x, g - 0.3f, z, x, g + POST, z, 0.135f, 0.105f, Carpentry.LOG, 0.4f, pole, 1f, 0.004f, 0f);
        for (int k = 0; k < 9; k++) {
            float e = k % 2 == 0 ? 1f : -1f, y = g + 0.7f + 0.48f * k;
            c.log(x, y, z, x + SX * 0.36f * e, y + 0.04f, z + SZ * 0.36f * e, 0.035f, 0.030f, Carpentry.LOG, 0.1f * k, pole, 0f, 0f, 0f);
        }
        float[] iron = Carpentry.dye(IRON, 1f);
        c.turned(x, g + POST - 0.02f, z, new float[]{0.13f, 0.27f, 0.33f, 0.28f}, new float[]{0f, 0.12f, 0.42f, 0.43f}, 10, Carpentry.CAP + 0.5f, iron, 0f);
        for (int k = 0; k < 5; k++) {
            float a = k * 1.2566f;
            c.log(x - (float) Math.cos(a) * 0.12f, g + POST + 0.30f, z - (float) Math.sin(a) * 0.12f, x + (float) Math.cos(a) * 0.17f, g + POST + 0.52f, z + (float) Math.sin(a) * 0.17f, 0.045f, 0.040f, Carpentry.LOG, 0.2f * k, Carpentry.dye(BARK, 0.8f), 0f, 0f, 0f);
        }
        int n = lit ? LOGS : logs;
        for (int k = 0; k < n; k++) {
            float a = k * 2.39996f, h = hash(x, z + k, 332), foot = 1.45f + 0.35f * h, high = PYRE * (k < 9 ? 0.72f : 0.94f) + 0.45f * hash(x + k, z, 333), ca = (float) Math.cos(a), sa = (float) Math.sin(a), px = x + ca * foot, pz = z + sa * foot;
            float r = 0.125f + 0.035f * h;
            c.log(px, map.groundAt(px, pz) + 0.05f, pz, x + ca * 0.16f, g + high, z + sa * 0.16f, r, r * 0.82f, Carpentry.LOG, h, Carpentry.dye(lit ? CHAR : BARK, lit ? 1.1f : 0.80f + 0.42f * h), 0f, 0.012f, 0f);
            if (!lit && h > 0.4f) {
                float t = 0.4f + 0.3f * h, bx = px + (x + ca * 0.16f - px) * t, bz = pz + (z + sa * 0.16f - pz) * t, by = g + high * t;
                c.log(bx, by, bz, bx + (float) Math.cos(a + 0.9f) * 0.30f, by + 0.18f, bz + (float) Math.sin(a + 0.9f) * 0.30f, 0.045f, 0.030f, Carpentry.LOG, h, Carpentry.dye(BARK, 0.9f), 0f, 0f, 0f);
            }
        }
        if (n >= LOGS && !lit) {
            // Brushwood at the foot, a rope to hold it together, tar in a cask.
            for (int k = 0; k < 70; k++) {
                float a = k * 2.39996f, h = hash(x + k, z, 334), d = 1.55f + 0.42f * hash(x, z + k, 335), up = 0.05f + 0.45f * h, b = a + 1.2f + 0.8f * h, px = x + (float) Math.cos(a) * d, pz = z + (float) Math.sin(a) * d;
                c.log(px, map.groundAt(px, pz) + up, pz, px + (float) Math.cos(b) * 0.36f, map.groundAt(px, pz) + up + 0.10f + 0.22f * h, pz + (float) Math.sin(b) * 0.36f, 0.020f, 0.008f, Carpentry.ROPE, h, Carpentry.dye(k % 4 == 0 ? 0x86804E : 0x8A7252, 0.8f + 0.4f * h), 0f, 0f, 0f);
            }
            for (int k = 0; k < 14; k++) {
                float a = k * 6.2832f / 14f, b = (k + 1) * 6.2832f / 14f, r = 0.98f;
                c.log(x + (float) Math.cos(a) * r, g + 1.95f, z + (float) Math.sin(a) * r, x + (float) Math.cos(b) * r, g + 1.95f, z + (float) Math.sin(b) * r, 0.048f, 0.048f, Carpentry.ROPE, 0.5f, Carpentry.dye(0xB09C70, 1f), 0f, 0f, 0f);
            }
        }
        if (n > 0 && !lit) {
            float px = x + 2.9f, pz = z + 1.3f;
            c.barrel(px, map.groundAt(px, pz), pz, 0.30f, 0.80f, 0.4f, Carpentry.dye(0x9A886C, 1f), iron);
        }
        if (lit) {
            for (int k = 0; k < 60; k++) {
                float a = k * 2.39996f, d = 1.9f * (float) Math.sqrt((k + 0.5f) / 60f), h = hash(x + k, z, 336), px = x + (float) Math.cos(a) * d, pz = z + (float) Math.sin(a) * d, r = 0.12f + 0.10f * h;
                int since = c.corners();
                c.crag(px, map.groundAt(px, pz) + 0.10f + 0.12f * h, pz, 1f, 0f, r * 1.2f, r * 0.8f, r, h, Carpentry.dye(CHAR, 1f), false);
                c.kindle(since, Carpentry.COALS + h * 0.98f, 1f);
            }
        } else if (n == 0) {
            for (int k = 0; k < 14; k++) {
                // Ends that did not burn.
                float a = k * 2.39996f, h = hash(x, z + k, 337), d = 0.5f + 1.1f * h, px = x + (float) Math.cos(a) * d, pz = z + (float) Math.sin(a) * d, b = h * 9f;
                c.log(px, g + 0.17f, pz, px + (float) Math.cos(b) * 0.42f, g + 0.22f, pz + (float) Math.sin(b) * 0.42f, 0.075f, 0.045f, Carpentry.LOG, h, Carpentry.dye(CHAR, 1f + 0.6f * h), 0f, 0f, 0f);
            }
        }
    }
}
