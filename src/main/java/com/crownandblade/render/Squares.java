package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Landmarks;
import com.crownandblade.world.Settlement;
import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.FastMath;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;
import com.jme3.math.Vector4f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * What stands on a village's square - the well with its windlass, or the
 * monument, and the stall of a village that does well - and the stalls of a
 * market by the road, of solid stone, wood and cloth to the measure of the
 * people. Who winds, sells and buys there is in WellSide and Bazaar.
 */
public final class Squares {

    private static final int GREY = 0xB2ADA2, WARM = 0xB6AA97, PALE = 0xC8C2B2, OAK = 0x94836A, BOARD = 0xA8967A, SHINGLE = 0x9C8E78, IRON = 0x86817A, GOLD = 0xD8B04C, BRONZE = 0xA8875C, HEMP = 0xB4A27A, WATER = 0x3E5C68;
    /** Height of the well's axle, the reach of its crank and where the handle is, as WellSide has her stand to it. */
    private static final float AXLE = 1.30f * WellSide.SIZE, CRANK = 0.25f * WellSide.SIZE, HANDLE = 0.985f * WellSide.SIZE;
    /** The water in it above the ground of the square; how far the rope runs out in a turn, and where the bucket hangs wound up. */
    private static final float LEVEL = 0.42f, PAYS = 0.62f, HANGS = 0.92f;
    /** Half the width of a stall, the height of its counter, where its awning is held up in front and behind. */
    static final float WIDE = 1.55f, NARROW = 1.12f;
    private static final float COUNTER = 1.32f, FRONT = 3.05f, BACK = 3.75f;
    private static final int[][] DYES = {{0xC0605A, 0xE6DEC8}, {0x5E86A8, 0xE8E2D0}, {0x7E9A5E, 0xE8E0C4}, {0xD0A850, 0xECE6D6}};

    private static final class Square {
        final Node node = new Node("square");
        Node drum, bucket;
        Geometry rope, full, stall, counter, goods, pitch;
    }

    private final AssetManager assets;
    private final BattleMap map;
    private final Node node = new Node("squares");
    private final Material solid, moving, dry;
    private final Map<Settlement, Square> squares = new HashMap<>();
    private final Map<Landmarks.Site, Square> markets = new IdentityHashMap<>();

    public Squares(AssetManager assets, BattleMap map) {
        this.assets = assets;
        this.map = map;
        solid = BridgeMesh.timber(assets, false);
        moving = BridgeMesh.timber(assets, false);
        moving.setBoolean("Turning", true);
        dry = BridgeMesh.timber(assets, false);
    }

    public Node node() {
        return node;
    }

    /** For tests: squares, markets, corners in all. */
    public int[] counts() {
        int[] n = {squares.size(), markets.size(), 0};
        node.depthFirstTraversal(g -> n[2] += g instanceof Geometry ? ((Geometry) g).getMesh().getVertexCount() : 0);
        return n;
    }

    public void light(float time, ColorRGBA tint, float clouds, float mist, Wind air, float snow, float wet, float blaze) {
        BridgeMesh.light(solid, time, tint, clouds, mist, air, snow, wet, blaze);
        BridgeMesh.light(moving, time, tint, clouds, mist, air, snow * 0.3f, wet, blaze);
        // Under an awning.
        BridgeMesh.light(dry, time, tint, clouds, mist, air, 0f, 0f, blaze);
    }

    public void fires(Vector4f[] fires, int count) {
        BridgeMesh.fires(solid, fires, count);
        BridgeMesh.fires(moving, fires, count);
        BridgeMesh.fires(dry, fires, count);
    }

    // ------------------------------------------------------------- what is shown

    private Geometry part(Carpentry c, Node to, Material m) {
        Geometry g = BridgeMesh.unpicked("square", m);
        g.setMesh(c.mesh());
        g.updateModelBound();
        to.attachChild(g);
        return g;
    }

    private static void show(Spatial s, boolean on) {
        s.setCullHint(on ? Spatial.CullHint.Inherit : Spatial.CullHint.Always);
    }

    private Square of(Settlement s) {
        Square q = squares.get(s);
        if (q != null) {
            return q;
        }
        q = new Square();
        squares.put(s, q);
        node.attachChild(q.node);
        Carpentry c = new Carpentry();
        Shade dark = new Shade(map);
        if (s.centre == Settlement.Centre.WELL) {
            well(c, q, s.x, s.z);
            dark.under(s.x, s.z, 1.15f, 2.4f, 0.40f);
        } else {
            monument(c, s.x, s.z);
            dark.under(s.x, s.z, 1.5f, 4.5f, 0.40f);
        }
        part(c, q.node, solid);
        q.node.attachChild(dark.done(assets));
        return q;
    }

    /** The well as it is wound just now. */
    void well(Settlement s, float turns, boolean full) {
        Square q = of(s);
        if (q.drum == null) {
            return;
        }
        float g = map.groundAt(s.x, s.z), hangs = HANGS - PAYS * turns;
        q.drum.setLocalRotation(new Quaternion().fromAngleAxis(-(turns % 1f) * FastMath.TWO_PI, Vector3f.UNIT_Z));
        q.bucket.setLocalTranslation(s.x + 0.12f, g + hangs, s.z);
        // Below the water nothing of it is seen.
        show(q.bucket, hangs > LEVEL - 0.62f);
        show(q.full, full);
        float foot = Math.max(LEVEL, hangs + 0.60f);
        q.rope.setLocalTranslation(s.x + 0.12f, g + foot, s.z);
        q.rope.setLocalScale(1f, AXLE - foot, 1f);
    }

    void monument(Settlement s) {
        of(s);
    }

    /**
     * @param open  whether there is a stall on the square
     * @param sells whether anything lies on it
     */
    void stall(Settlement s, boolean open, boolean sells) {
        Square q = of(s);
        if (open && q.stall == null) {
            Node at = q.node;
            float x = s.x + Bazaar.SQUARE_X, z = s.z + Bazaar.SQUARE_Z, wide = room(s, x, z) ? WIDE : NARROW;
            Carpentry c = new Carpentry(), d = new Carpentry();
            Shade dark = new Shade(map);
            booth(c, d, x, z, wide, s.id % DYES.length);
            around(c, x, z, wide, s.id);
            dark.under(x, z, 1.35f, 3.0f, 0.34f);
            q.stall = part(c, at, solid);
            q.counter = part(d, at, dry);
            c = new Carpentry();
            goods(c, x, z, wide, s.craft == Settlement.Craft.FISHING ? 2 : s.id % 2);
            q.goods = part(c, at, dry);
            Geometry g = dark.done(assets);
            at.attachChild(g);
            q.pitch = g;
        }
        if (q.stall != null) {
            show(q.stall, open);
            show(q.counter, open);
            show(q.pitch, open);
            show(q.goods, open && sells);
        }
    }

    /** Whether a full stall does not reach into a house. */
    static boolean room(Settlement s, float x, float z) {
        for (Settlement.House h : s.houses) {
            if (Math.abs(h.x - x) < 3.1f && Math.abs(h.z - z) < WIDE + 2.1f) {
                return false;
            }
        }
        return true;
    }

    /** The two stalls of a market by the road. */
    void market(Landmarks.Site l, boolean sells) {
        Square q = markets.get(l);
        if (q == null) {
            q = new Square();
            markets.put(l, q);
            node.attachChild(q.node);
            Carpentry c = new Carpentry(), g = new Carpentry(), d = new Carpentry();
            Shade dark = new Shade(map);
            int k = (int) (Churchyards.hash(l.x, l.z, 401) * 4f);
            for (int e = 0; e < 2; e++) {
                float x = l.x + Bazaar.MARKET[e][0], z = l.z + Bazaar.MARKET[e][1];
                booth(c, d, x, z, WIDE, (k + e * 2 + 1) % DYES.length);
                around(c, x, z, WIDE, k + e);
                goods(g, x, z, WIDE, e);
                dark.under(x, z, 1.35f, 3.0f, 0.34f);
            }
            q.stall = part(c, q.node, solid);
            q.counter = part(d, q.node, dry);
            q.goods = part(g, q.node, dry);
            q.node.attachChild(dark.done(assets));
        }
        show(q.goods, sells);
    }

    /** Takes down the markets that are no more. */
    void update() {
        if (markets.isEmpty()) {
            return;
        }
        List<Landmarks.Site> sites = map.landmarks().all();
        for (Iterator<Map.Entry<Landmarks.Site, Square>> i = markets.entrySet().iterator(); i.hasNext(); ) {
            Map.Entry<Landmarks.Site, Square> e = i.next();
            if (!sites.contains(e.getKey())) {
                e.getValue().node.removeFromParent();
                i.remove();
            }
        }
    }

    private static float hash(float a, float b, int k) {
        return Churchyards.hash(a, b, k);
    }

    private static float[] v(float x, float y, float z) {
        return new float[]{x, y, z};
    }

    private static float cos(float a) {
        return (float) Math.cos(a);
    }

    private static float sin(float a) {
        return (float) Math.sin(a);
    }

    // --------------------------------------------------------------- the well

    private void well(Carpentry c, Square q, float x, float z) {
        float g = map.groundAt(x, z);
        // Flags laid round it, worn, grass between them.
        for (int k = 0; k < 19; k++) {
            float a = k * 6.2832f / 19f, h = hash(x + k, z, 402), d = 1.32f + 0.12f * h, px = x + cos(a) * d, pz = z + sin(a) * d;
            c.crag(px, map.groundAt(px, pz) + 0.005f, pz, cos(a), sin(a), 0.27f, 0.055f, 0.235f, h, Carpentry.dye(h < 0.3f ? WARM : GREY, 0.84f + 0.3f * h), true);
            float b = a + 0.165f;
            for (int i = 0; i < 2; i++) {
                float e = 1.12f + 0.34f * i, gx = x + cos(b) * e, gz = z + sin(b) * e;
                c.leaf(gx, map.groundAt(gx, gz), gz, cos(b * 7f), sin(b * 7f), 0.16f + 0.08f * h, 0.02f, 0.6f, 0.02f, h, Carpentry.dye(0x86965E, 1f));
            }
        }
        // The ring: four courses of stones breaking joint, and a coping.
        int round = 12;
        float mid = 0.83f, t = 0.125f;
        for (int r = 0; r < 4; r++) {
            for (int k = 0; k < round; k++) {
                float a = (k + r % 2 * 0.5f) * 6.2832f / round, h = hash(x + k, z + r, 403), half = mid * 3.1416f / round * 0.985f;
                c.block(x + cos(a) * (mid + 0.012f * h), g + 0.09f + 0.205f * r, z + sin(a) * (mid + 0.012f * h), v(-sin(a) * half * 1.09f, 0f, cos(a) * half * 1.09f), v(0f, 0.1f, 0f), v(cos(a) * t, 0f, sin(a) * t), h, Carpentry.dye(h < 0.3f ? WARM : GREY, 0.80f + 0.32f * h));
            }
        }
        for (int k = 0; k < 11; k++) {
            float a = (k + 0.3f) * 6.2832f / 11f, h = hash(x + k, z, 404), half = mid * 3.1416f / 11f * 1.05f;
            c.block(x + cos(a) * mid, g + 0.865f + 0.012f * h, z + sin(a) * mid, v(-sin(a) * half, 0f, cos(a) * half), v(0f, 0.062f, 0f), v(cos(a) * 0.175f, 0f, sin(a) * 0.175f), h, Carpentry.dye(PALE, 0.86f + 0.2f * h));
        }
        c.turned(x, g + LEVEL, z, new float[]{0.74f, 0.001f}, new float[]{0f, 0.004f}, 16, Carpentry.POOL + 0.4f, Carpentry.dye(WATER, 1f), 0f);
        // Two posts with their knees, the plates they carry and a shingled roof.
        float[] oak = Carpentry.dye(OAK, 1f);
        float eaves = 3.02f, ridge = 3.86f, run = 1.12f, slope = (ridge - eaves) / run;
        for (int e = -1; e <= 1; e += 2) {
            float pz = z + 0.86f * e;
            c.beam(x, g + 2.28f, pz, v(0.095f, 0f, 0f), v(0f, 1.36f, 0f), v(0f, 0f, 0.085f), 0.3f, oak);
            c.beam(x, g + eaves + 0.10f, pz, v(0f, 0.07f, 0f), v(0.98f, 0f, 0f), v(0f, 0f, 0.075f), 0.5f, oak);
            for (int f = -1; f <= 1; f += 2) {
                c.log(x + 0.06f * f, g + 2.40f, pz, x + 0.62f * f, g + eaves + 0.06f, pz, 0.052f, 0.052f, Carpentry.LOG, 0.4f, oak, 0f, 0f, 0f);
                c.log(x, g + ridge, z + 1.22f * e, x + (run + 0.05f) * f, g + eaves - 0.03f, z + 1.22f * e, 0.048f, 0.048f, Carpentry.PLANK, 0.4f, oak, 0f, 0f, 0f);
            }
            // The irons its axle turns in.
            c.log(x, g + AXLE, pz - 0.115f * e, x, g + AXLE, pz + 0.13f * e, 0.085f, 0.085f, Carpentry.CAP, 0.5f, Carpentry.dye(IRON, 0.8f), 0f, 0f, 0f);
        }
        for (int f = -1; f <= 1; f += 2) {
            for (int r = 0; r < 5; r++) {
                for (int k = 0; k < 9; k++) {
                    float h = hash(x + k + 9 * r, z + f, 405), out = run * (r + 0.52f) / 5f, along = -1.07f + 0.267f * k + (r % 2 == 0 ? 0f : 0.06f), half = run / 5f * 0.70f;
                    c.beam(x + out * f, g + ridge - out * slope + 0.035f + 0.014f * h, z + along, v(0f, 0f, 0.126f), v(half * f, -half * slope, 0f), v(0f, 0.017f, 0f), h, Carpentry.dye(SHINGLE, 0.74f + 0.44f * h));
                }
            }
        }
        c.beam(x, g + ridge + 0.075f, z, v(0.07f, 0f, 0f), v(0f, 0f, 1.24f), v(0f, 0.028f, 0f), 0.3f, oak);
        // A trough to water beasts at, and a pail set down by it.
        float tx = x + 1.42f, tz = z - 0.55f, tg = map.groundAt(tx, tz);
        c.beam(tx, tg + 0.10f, tz, v(0.24f, 0f, 0f), v(0f, 0f, 0.62f), v(0f, 0.07f, 0f), 0.5f, Carpentry.dye(BOARD, 0.85f));
        for (int e = -1; e <= 1; e += 2) {
            c.beam(tx + 0.235f * e, tg + 0.30f, tz, v(0f, 0.16f, 0f), v(0f, 0f, 0.64f), v(0.030f, 0f, 0f), 0.3f, Carpentry.dye(BOARD, 0.95f));
            c.beam(tx, tg + 0.30f, tz + 0.60f * e, v(0f, 0.15f, 0f), v(0.21f, 0f, 0f), v(0f, 0f, 0.030f), 0.6f, Carpentry.dye(BOARD, 0.9f));
        }
        c.beam(tx, tg + 0.38f, tz, v(0.205f, 0f, 0f), v(0f, 0f, 0.57f), v(0f, 0.004f, 0f), 0.4f, Carpentry.dye(WATER, 1f));
        pail(c, x + 0.75f, map.groundAt(x + 0.75f, z + 1.32f), z + 1.32f, true);
        // What moves: the drum and crank, the bucket and its rope.
        q.drum = new Node("windlass");
        q.drum.setLocalTranslation(x, g + AXLE, z);
        q.node.attachChild(q.drum);
        Carpentry d = new Carpentry();
        float[] iron = Carpentry.dye(IRON, 1f);
        d.log(0f, 0f, -0.72f, 0f, 0f, 0.72f, 0.105f, 0.105f, Carpentry.LOG, 0.3f, Carpentry.dye(BOARD, 0.95f), 1f, 0f, 0f);
        for (int k = 0; k < 6; k++) {
            float a = k * 1.0472f;
            d.log(0.10f * cos(a), 0.10f * sin(a), -0.62f, 0.10f * cos(a), 0.10f * sin(a), 0.62f, 0.022f, 0.022f, Carpentry.LOG, 0.15f * k, Carpentry.dye(OAK, k % 2 == 0 ? 0.8f : 1.1f), 0f, 0f, 0f);
        }
        for (int k = 0; k < 9; k++) {
            float at = -0.22f + 0.055f * k;
            d.log(0f, 0f, at - 0.028f, 0f, 0f, at + 0.028f, 0.142f, 0.142f, Carpentry.ROPE, 0.1f * k, Carpentry.dye(HEMP, 0.9f + 0.02f * k), 0f, 0f, 0f);
        }
        d.log(0f, 0f, 0.70f, 0f, 0f, HANDLE + 0.09f, 0.030f, 0.030f, Carpentry.CAP, 0.3f, iron, 0f, 0f, 0f);
        d.log(0f, 0f, -0.70f, 0f, 0f, -1.02f, 0.030f, 0.030f, Carpentry.CAP, 0.3f, iron, 0f, 0f, 0f);
        d.log(0f, 0f, HANDLE + 0.08f, 0f, CRANK + 0.02f, HANDLE + 0.08f, 0.030f, 0.028f, Carpentry.CAP, 0.3f, iron, 0f, 0f, 0f);
        d.log(0f, CRANK, HANDLE + 0.10f, 0f, CRANK, HANDLE - 0.14f, 0.036f, 0.036f, Carpentry.LOG, 0.8f, Carpentry.dye(BOARD, 1.1f), 1f, 0f, 0f);
        part(d, q.drum, moving);
        q.bucket = new Node("bucket");
        q.node.attachChild(q.bucket);
        d = new Carpentry();
        pail(d, 0f, 0f, 0f, false);
        part(d, q.bucket, moving);
        d = new Carpentry();
        d.turned(0f, 0.29f, 0f, new float[]{0.185f, 0.001f}, new float[]{0f, 0.004f}, 12, Carpentry.POOL + 0.4f, Carpentry.dye(WATER, 1.1f), 0f);
        q.full = part(d, q.bucket, moving);
        d = new Carpentry();
        d.log(0f, 0f, 0f, 0f, 1f, 0f, 0.020f, 0.020f, Carpentry.ROPE, 0.4f, Carpentry.dye(HEMP, 1f), 0f, 0f, 0f);
        q.rope = part(d, q.node, moving);
    }

    private static void pail(Carpentry c, float x, float y, float z, boolean full) {
        float[] iron = Carpentry.dye(IRON, 0.85f);
        for (int k = 0; k < 11; k++) {
            float a = k * 6.2832f / 11f, h = hash(k, 5f, 406);
            c.beam(x + cos(a) * 0.185f, y + 0.18f, z + sin(a) * 0.185f, v(-sin(a) * 0.054f, 0f, cos(a) * 0.054f), v(cos(a) * 0.022f, 0.18f, sin(a) * 0.022f), v(cos(a) * 0.014f, 0f, sin(a) * 0.014f), h, Carpentry.dye(BOARD, 0.82f + 0.3f * h));
        }
        c.turned(x, y + 0.06f, z, new float[]{0.194f, 0.198f}, new float[]{0f, 0.035f}, 14, Carpentry.CAP + 0.5f, iron, 0f);
        c.turned(x, y + 0.26f, z, new float[]{0.214f, 0.218f}, new float[]{0f, 0.035f}, 14, Carpentry.CAP + 0.5f, iron, 0f);
        c.turned(x, y + (full ? 0.29f : 0.03f), z, new float[]{0.185f, 0.001f}, new float[]{0f, 0.004f}, 12, (full ? Carpentry.POOL : Carpentry.LOG) + 0.4f, Carpentry.dye(full ? WATER : OAK, 0.8f), 0f);
        for (int k = 0; k < 6; k++) {
            float a = k * 3.1416f / 6f, b = a + 3.1416f / 6f;
            c.log(x, y + 0.33f + 0.27f * sin(a), z + 0.20f * cos(a), x, y + 0.33f + 0.27f * sin(b), z + 0.20f * cos(b), 0.012f, 0.012f, Carpentry.CAP, 0.4f, iron, 0f, 0f, 0f);
        }
    }

    // ----------------------------------------------------------- the monument

    private static void face(Carpentry c, float[] p, float[] q, float[] r, float[] s, float x, float y, float z, float own, float[] rgb) {
        c.face(p, q, r, x, y, z, own, rgb);
        c.face(p, r, s, x, y, z, own, rgb);
    }

    /** Four faces that lean in, from half a width to another. */
    private static void taper(Carpentry c, float x, float y, float z, float b, float t, float high, float own, float[] rgb) {
        float[][] lo = {v(x - b, y, z - b), v(x + b, y, z - b), v(x + b, y, z + b), v(x - b, y, z + b)};
        float[][] hi = {v(x - t, y + high, z - t), v(x + t, y + high, z - t), v(x + t, y + high, z + t), v(x - t, y + high, z + t)};
        for (int k = 0; k < 4; k++) {
            int j = (k + 1) % 4;
            face(c, lo[k], lo[j], hi[j], hi[k], x, y + high * 0.4f, z, own, rgb);
        }
        face(c, hi[0], hi[1], hi[2], hi[3], x, y, z, own, rgb);
    }

    private void monument(Carpentry c, float x, float z) {
        float g = map.groundAt(x, z), y = g - 0.12f;
        // Three steps, every stone of them seen.
        float[] half = {1.38f, 1.12f, 0.88f};
        for (int r = 0; r < 3; r++) {
            float high = r == 0 ? 0.20f : 0.13f;
            int n = 4;
            for (int i = 0; i < n * n; i++) {
                if (r < 2 && i % n % 3 != 0 && i / n % 3 != 0) {
                    continue;
                }
                float w = half[r] / n, h = hash(x + i, z + r, 411);
                c.block(x + (i % n * 2 + 1 - n) * w, y + high, z + (i / n * 2 + 1 - n) * w, v(w * 0.985f, 0f, 0f), v(0f, high, 0f), v(0f, 0f, w * 0.985f), h, Carpentry.dye(h < 0.3f ? WARM : GREY, 0.86f + 0.26f * h));
            }
            y += high * 2f;
        }
        float[] pale = Carpentry.dye(PALE, 1f), grey = Carpentry.dye(GREY, 1.04f), gold = Carpentry.dye(GOLD, 1.05f), bronze = Carpentry.dye(BRONZE, 0.95f);
        // The die between two mouldings, a bronze plate with its writing on each side.
        c.block(x, y + 0.07f, z, v(0.72f, 0f, 0f), v(0f, 0.07f, 0f), v(0f, 0f, 0.72f), 0.2f, pale);
        c.block(x, y + 0.56f, z, v(0.60f, 0f, 0f), v(0f, 0.42f, 0f), v(0f, 0f, 0.60f), 0.6f, grey);
        c.block(x, y + 1.02f, z, v(0.67f, 0f, 0f), v(0f, 0.045f, 0f), v(0f, 0f, 0.67f), 0.3f, pale);
        c.block(x, y + 1.10f, z, v(0.74f, 0f, 0f), v(0f, 0.045f, 0f), v(0f, 0f, 0.74f), 0.7f, pale);
        for (int k = 0; k < 4; k++) {
            float nx = k == 0 ? 1f : k == 1 ? -1f : 0f, nz = k == 2 ? 1f : k == 3 ? -1f : 0f, ax = nz, az = -nx;
            c.beam(x + nx * 0.612f, y + 0.56f, z + nz * 0.612f, v(ax * 0.42f, 0f, az * 0.42f), v(0f, 0.30f, 0f), v(nx * 0.016f, 0f, nz * 0.016f), 0.5f, bronze);
            for (int i = 0; i < 5; i++) {
                float w = i == 4 ? 0.18f : 0.32f - 0.03f * (i % 2), ly = y + 0.77f - 0.10f * i;
                c.beam(x + nx * 0.632f, ly, z + nz * 0.632f, v(0f, 0.014f, 0f), v(ax * w, 0f, az * w), v(nx * 0.006f, 0f, nz * 0.006f), 0.4f, gold);
            }
            for (int i = 0; i < 4; i++) {
                float u = i % 2 == 0 ? -0.37f : 0.37f, ly = y + 0.56f + (i < 2 ? -0.25f : 0.25f);
                c.log(x + nx * 0.62f + ax * u, ly, z + nz * 0.62f + az * u, x + nx * 0.65f + ax * u, ly, z + nz * 0.65f + az * u, 0.026f, 0.016f, Carpentry.CAP, 0.4f, gold, 0f, 0f, 0f);
            }
        }
        y += 1.145f;
        // The shaft, of six stones, each a little narrower; bands; a gilded point.
        float b0 = 0.44f, t0 = 0.25f, tall = 3.7f;
        for (int k = 0; k < 6; k++) {
            float h = hash(x + k, z, 412), lo = b0 + (t0 - b0) * k / 6f, hi = b0 + (t0 - b0) * (k + 1) / 6f;
            taper(c, x, y + tall * k / 6f, z, lo, hi, tall / 6f - 0.018f, h, Carpentry.dye(k % 2 == 0 ? PALE : GREY, 0.92f + 0.14f * h));
        }
        for (float at : new float[]{0.03f, 0.166f, 0.835f}) {
            float w = b0 + (t0 - b0) * at + 0.028f;
            c.block(x, y + tall * at, z, v(w, 0f, 0f), v(0f, 0.05f, 0f), v(0f, 0f, w), 0.4f, at > 0.5f ? gold : pale);
        }
        c.block(x, y + tall + 0.02f, z, v(t0 + 0.075f, 0f, 0f), v(0f, 0.045f, 0f), v(0f, 0f, t0 + 0.075f), 0.4f, pale);
        taper(c, x, y + tall + 0.065f, z, t0 + 0.02f, 0.004f, 0.58f, 0.4f, gold);
        for (int k = 0; k < 2; k++) {
            // A sword cut into the two faces one sees, point down, in a wreath.
            float nx = k == 0 ? 1f : 0f, nz = 1f - nx, ax = nz, az = -nx;
            float in = (b0 - t0) / tall;
            sword(c, x, y, z, nx, nz, ax, az, b0, in, Carpentry.dye(BRONZE, 0.8f));
            for (int i = 0; i < 20; i++) {
                float a = i * 0.31416f, w = 0.20f, ly = y + 2.05f + w * sin(a), off = b0 - in * 2.05f + 0.02f - in * w * sin(a);
                c.leaf(x + nx * off + ax * w * cos(a), ly, z + nz * off + az * w * cos(a), nx * 0.5f - ax * sin(a), nz * 0.5f - az * sin(a), 0.12f, 0.034f, 0.05f * cos(a), 0f, 0.05f * i, Carpentry.dye(i % 3 == 0 ? 0x9AAE70 : 0x74905A, 1f));
            }
        }
        // Flowers people have left on the steps.
        Monuments.flowers(c, x + 1.02f, g + 0.52f, z + 0.35f, true);
        Monuments.flowers(c, x + 0.98f, g + 0.53f, z - 0.45f, false);
        Monuments.flowers(c, x - 0.30f, g + 0.53f, z + 1.00f, true);
        Monuments.flowers(c, x + 0.45f, g + 0.53f, z + 1.02f, false);
    }

    private static void sword(Carpentry c, float x, float y, float z, float nx, float nz, float ax, float az, float b, float in, float[] rgb) {
        float[] at = {1.05f, 2.55f, 2.62f, 2.95f};
        float o0 = b - in * at[0] + 0.012f, o1 = b - in * at[1] + 0.012f, o3 = b - in * at[3] + 0.012f;
        c.log(x + nx * o0, y + at[0], z + nz * o0, x + nx * o1, y + at[1], z + nz * o1, 0.012f, 0.050f, Carpentry.CAP, 0.4f, rgb, 0f, 0f, 0f);
        c.log(x + nx * o1, y + at[1], z + nz * o1, x + nx * o3, y + at[3], z + nz * o3, 0.030f, 0.030f, Carpentry.CAP, 0.5f, rgb, 0f, 0f, 0f);
        c.log(x + nx * o1 - ax * 0.19f, y + at[2], z + nz * o1 - az * 0.19f, x + nx * o1 + ax * 0.19f, y + at[2], z + nz * o1 + az * 0.19f, 0.032f, 0.032f, Carpentry.CAP, 0.6f, rgb, 0f, 0f, 0f);
    }

    // ------------------------------------------------------------- the stalls

    /** Four posts, a counter of boards with a cloth hung before it, and an awning in strips. */
    private void booth(Carpentry c, Carpentry under, float x, float z, float wide, int dye) {
        float g = map.groundAt(x, z);
        float[] pole = Carpentry.dye(BOARD, 1.02f), rope = Carpentry.dye(HEMP, 1f);
        float[] one = Carpentry.dye(DYES[dye][0], 1f), two = Carpentry.dye(DYES[dye][1], 1f);
        for (int e = -1; e <= 1; e += 2) {
            float pz = z + (wide - 0.08f) * e, fx = x + 0.95f, bx = x - 0.72f;
            c.log(fx, map.groundAt(fx, pz) - 0.1f, pz, fx, g + FRONT, pz, 0.062f, 0.055f, Carpentry.LOG, 0.3f, pole, 0f, 0.006f, 0f);
            c.log(bx, map.groundAt(bx, pz) - 0.1f, pz, bx, g + BACK, pz, 0.062f, 0.055f, Carpentry.LOG, 0.6f, pole, 0f, 0.006f, 0f);
            c.log(bx - 0.1f, g + BACK - 0.03f, pz, fx + 0.1f, g + FRONT - 0.07f, pz, 0.042f, 0.042f, Carpentry.LOG, 0.5f, pole, 0f, 0f, 0f);
            // Trestles under the counter.
            float tz = z + (wide - 0.42f) * e;
            for (int f = -1; f <= 1; f += 2) {
                float lx = x + 0.32f + 0.42f * f;
                c.log(lx, map.groundAt(lx, tz), tz, x + 0.32f + 0.14f * f, g + COUNTER - 0.05f, tz, 0.045f, 0.045f, Carpentry.LOG, 0.4f, pole, 0f, 0f, 0f);
            }
            c.log(x + 0.02f, g + 0.50f, tz, x + 0.62f, g + 0.50f, tz, 0.034f, 0.034f, Carpentry.LOG, 0.7f, pole, 0f, 0f, 0f);
            // A guy to a peg behind.
            float gx = x - 1.25f, gz = z + (wide + 0.18f) * e;
            c.log(bx, g + BACK - 0.04f, pz, gx, map.groundAt(gx, gz), gz, 0.014f, 0.014f, Carpentry.ROPE, 0.4f, rope, 0f, 0f, 0f);
        }
        c.log(x + 0.95f, g + FRONT - 0.03f, z - wide - 0.06f, x + 0.95f, g + FRONT - 0.03f, z + wide + 0.06f, 0.046f, 0.046f, Carpentry.LOG, 0.2f, pole, 0f, 0f, 0f);
        c.log(x - 0.72f, g + BACK - 0.02f, z - wide - 0.06f, x - 0.72f, g + BACK - 0.02f, z + wide + 0.06f, 0.046f, 0.046f, Carpentry.LOG, 0.8f, pole, 0f, 0f, 0f);
        for (int k = 0; k < 5; k++) {
            float h = hash(x + k, z, 421);
            under.beam(x - 0.05f + 0.185f * k, g + COUNTER - 0.02f + 0.006f * h, z, v(0.088f, 0f, 0f), v(0f, 0f, wide - 0.14f), v(0f, 0.026f, 0f), h, Carpentry.dye(BOARD, 0.84f + 0.3f * h));
        }
        int folds = 18;
        for (int k = 0; k < folds; k++) {
            float z0 = z - wide + 0.16f + (2 * wide - 0.32f) * k / folds, z1 = z - wide + 0.16f + (2 * wide - 0.32f) * (k + 1) / folds, f0 = 0.045f * sin(k * 1.9f), f1 = 0.045f * sin((k + 1) * 1.9f), nz = (f0 - f1) / (z1 - z0), l = (float) Math.hypot(1f, nz);
            under.cloth(new float[][]{{x + 0.79f, g + COUNTER, z0, 0f, 0f}, {x + 0.79f, g + COUNTER, z1, 0.2f, 0f}, {x + 0.83f + f1, g + 0.48f, z1, 0.2f, 1f}, {x + 0.83f + f0, g + 0.48f, z0, 0f, 1f}}, 1f / l, 0.05f, nz / l, 0.3f, two);
        }
        int strips = Math.round(wide * 6f) | 1, down = 6;
        float over = wide + 0.14f;
        for (int k = 0; k < strips; k++) {
            float z0 = z - over + 2 * over * k / strips, z1 = z - over + 2 * over * (k + 1) / strips;
            float[] rgb = k % 2 == 0 ? one : two;
            for (int j = 0; j < down; j++) {
                float[] a = awning(j / (float) down), b = awning((j + 1) / (float) down);
                float dx = b[0] - a[0], dy = b[1] - a[1], l = (float) Math.hypot(dx, dy);
                c.cloth(new float[][]{{x + a[0], g + a[1], z0, 0f, a[0]}, {x + a[0], g + a[1], z1, 0.3f, a[0]}, {x + b[0], g + b[1], z1, 0.3f, b[0]}, {x + b[0], g + b[1], z0, 0f, b[0]}}, -dy / l, dx / l, 0f, 0.3f, rgb);
            }
            // A round scallop to each strip, bound with cord.
            float[] a = awning(1f);
            float mid = (z0 + z1) / 2f, half = (z1 - z0) / 2f;
            for (int j = 0; j < 4; j++) {
                float a0 = 3.1416f * j / 4f, a1 = 3.1416f * (j + 1) / 4f, y0 = -0.10f - 0.17f * sin(a0), y1 = -0.10f - 0.17f * sin(a1), p0 = mid - half * cos(a0), p1 = mid - half * cos(a1);
                c.cloth(new float[][]{{x + a[0], g + a[1], p0, 0f, 0f}, {x + a[0], g + a[1], p1, 0.1f, 0f}, {x + a[0] + 0.05f, g + a[1] + y1, p1, 0.1f, 0.3f}, {x + a[0] + 0.05f, g + a[1] + y0, p0, 0f, 0.3f}}, 0.98f, 0.15f, 0f, 0.3f, rgb);
                c.log(x + a[0] + 0.052f, g + a[1] + y0, p0, x + a[0] + 0.052f, g + a[1] + y1, p1, 0.012f, 0.012f, Carpentry.ROPE, 0.4f, Carpentry.dye(0xDCC078, 1f), 0f, 0f, 0f);
            }
        }
    }

    /** The awning from behind to the front: {across, up}. It sags between its rails. */
    private static float[] awning(float t) {
        return new float[]{-0.88f + 2.02f * t, BACK + 0.06f + (FRONT - BACK - 0.06f) * t - 0.13f * 4f * t * (1f - t)};
    }

    /** What stands about a stall: sacks, a cask, a basket. */
    private void around(Carpentry c, float x, float z, float wide, int k) {
        float side = wide - 0.35f;
        sack(c, x + 1.12f, z - side, 0.95f, 0);
        sack(c, x + 1.20f, z - side + 0.44f, 0.80f, 1);
        float bx = x + 0.98f, bz = z + side + 0.12f;
        c.barrel(bx, map.groundAt(bx, bz), bz, 0.27f, 0.78f, 0.4f, Carpentry.dye(BOARD, 0.95f), Carpentry.dye(IRON, 0.8f));
        // Spare goods in a crate, back out of the way.
        float cx = x - 0.45f, cz = z - side + 0.18f, cg = map.groundAt(cx, cz);
        for (int r = 0; r < 3; r++) {
            for (int e = -1; e <= 1; e += 2) {
                c.beam(cx + 0.27f * e, cg + 0.09f + 0.17f * r, cz, v(0f, 0.07f, 0f), v(0f, 0f, 0.36f), v(0.018f, 0f, 0f), 0.2f * r, Carpentry.dye(BOARD, 0.9f));
                c.beam(cx, cg + 0.09f + 0.17f * r, cz + 0.36f * e, v(0f, 0.07f, 0f), v(0.28f, 0f, 0f), v(0f, 0f, 0.018f), 0.3f * r, Carpentry.dye(BOARD, 0.84f));
            }
        }
        for (int i = 0; i < 12; i++) {
            float h = hash(x + i, z, 422);
            Monuments.ball(c, cx - 0.17f + 0.115f * (i % 4), cg + 0.44f + 0.04f * h, cz - 0.24f + 0.24f * (i / 4), 0.075f, k % 2 == 0 ? 0xB8C078 : 0xC87A62);
        }
    }

    private void sack(Carpentry c, float x, float z, float size, int k) {
        float g = map.groundAt(x, z);
        c.turned(x, g, z, new float[]{0.20f * size, 0.29f * size, 0.30f * size, 0.24f * size, 0.10f * size, 0.09f * size, 0.17f * size}, new float[]{0f, 0.08f * size, 0.34f * size, 0.60f * size, 0.72f * size, 0.76f * size, 0.88f * size}, 12, Carpentry.CLOTH + 0.4f,
                Carpentry.dye(k == 0 ? 0xCDBE98 : 0xBEAC84, 1f), 0.05f);
        c.turned(x, g + 0.715f * size, z, new float[]{0.108f * size, 0.108f * size}, new float[]{0f, 0.045f * size}, 9, Carpentry.ROPE + 0.4f, Carpentry.dye(0x8E7A52, 1f), 0f);
    }

    /** @param kind 0 food, 1 cloth and pots, 2 fish */
    private void goods(Carpentry c, float x, float z, float wide, int kind) {
        float y = map.groundAt(x, z) + COUNTER + 0.012f, rail = map.groundAt(x, z) + FRONT - 0.07f, span = 2 * wide - 0.5f;
        if (kind == 0) {
            float s = z - wide + 0.36f;
            for (int k = 0; k < 6; k++) {
                // Loaves, scored across.
                float lx = x + 0.12f + 0.30f * (k / 3), lz = s + 0.21f * (k % 3);
                c.log(lx - 0.13f, y + 0.055f, lz, lx, y + 0.075f, lz, 0.045f, 0.088f, Carpentry.CAP, 0.4f, Carpentry.dye(k % 2 == 0 ? 0xC89A66 : 0xBC8A58, 1f), 0f, 0f, 0f);
                c.log(lx, y + 0.075f, lz, lx + 0.13f, y + 0.055f, lz, 0.088f, 0.045f, Carpentry.CAP, 0.4f, Carpentry.dye(k % 2 == 0 ? 0xC89A66 : 0xBC8A58, 1f), 0f, 0f, 0f);
                for (int i = -1; i <= 1; i++) {
                    c.log(lx + 0.06f * i, y + 0.150f - 0.012f * Math.abs(i), lz - 0.05f, lx + 0.06f * i + 0.02f, y + 0.150f - 0.012f * Math.abs(i), lz + 0.05f, 0.012f, 0.012f, Carpentry.CAP, 0.5f, Carpentry.dye(0xE8D4A8, 1f), 0f, 0f, 0f);
                }
            }
            for (int k = 0; k < 3; k++) {
                float cz = s + 0.80f + 0.13f * (k == 2 ? 1f : 2f * k), cx = x + 0.30f, cy = y + (k == 2 ? 0.115f : 0f);
                c.turned(cx, cy, cz, new float[]{0.125f, 0.135f, 0.135f, 0.125f, 0.001f}, new float[]{0f, 0.02f, 0.095f, 0.112f, 0.114f}, 14, Carpentry.CAP + 0.4f, Carpentry.dye(0xE0B868, 1f), 0f);
            }
            tray(c, x + 0.32f, y, s + 1.42f, new int[]{0xC85A4C, 0xCC7058, 0xDCB060}, 0.060f);
            if (wide > 1.3f) {
                tray(c, x + 0.32f, y, s + 2.02f, new int[]{0x9CB262, 0xA8BC74, 0xDCD8BC}, 0.085f);
            }
            for (int k = 0; k < 8; k++) {
                float hz = z - span / 2f + span * k / 7f;
                for (int i = 0; i < 3; i++) {
                    if (k % 3 != 2) {
                        c.log(x + 0.95f, rail - 0.10f - 0.15f * i, hz, x + 0.97f, rail - 0.22f - 0.15f * i, hz + 0.02f, 0.036f, 0.036f, Carpentry.CAP, 0.4f, Carpentry.dye(0xA85C4A, 1f), 0f, 0f, 0f);
                    } else {
                        Monuments.ball(c, x + 0.95f + 0.03f * (i - 1), rail - 0.14f - 0.10f * i, hz, 0.055f, 0xD2A66C);
                    }
                }
            }
        } else if (kind == 1) {
            float s = z - wide + 0.34f;
            int[] bolts = {0x7A9A70, 0xCDA85C, 0x9A6484, 0x6A86B0, 0xD8CCB2, 0xBE6A58, 0x7E9A9A};
            for (int k = 0; k < 7; k++) {
                float bz = s + 0.20f * (k < 4 ? k : k - 3.5f), by = y + (k < 4 ? 0.092f : 0.262f);
                c.log(x + 0.02f, by, bz, x + 0.62f, by, bz, 0.092f, 0.092f, Carpentry.CLOTH, 0.12f * k, Carpentry.dye(bolts[k], 1f), 0f, 0f, 0f);
                c.log(x + 0.60f, by, bz, x + 0.625f, by, bz, 0.045f, 0.045f, Carpentry.CLOTH, 0.12f * k, Carpentry.dye(bolts[k], 0.7f), 0f, 0f, 0f);
            }
            int pots = wide > 1.3f ? 8 : 5;
            for (int k = 0; k < pots; k++) {
                float h = hash(x + k, z, 423), pz = s + 0.98f + 0.215f * k, px = x + 0.14f + 0.34f * (k & 1);
                float[] clay = Carpentry.dye(k % 3 == 0 ? 0xB4745A : k % 3 == 1 ? 0x93A084 : 0xCCAC82, 0.94f + 0.12f * h);
                float up = 0.24f + 0.10f * h;
                c.turned(px, y, pz, new float[]{0.055f, 0.105f, 0.115f, 0.055f, 0.050f, 0.070f}, new float[]{0f, up * 0.25f, up * 0.5f, up * 0.8f, up * 0.92f, up}, 12, Carpentry.CAP + 0.3f, clay, 0f);
                for (int i = 0; i < 4; i++) {
                    float a0 = -1.3f + 0.65f * i, a1 = a0 + 0.65f;
                    c.log(px + 0.075f + 0.075f * cos(a0), y + up * 0.65f + 0.075f * sin(a0), pz, px + 0.075f + 0.075f * cos(a1), y + up * 0.65f + 0.075f * sin(a1), pz, 0.014f, 0.014f, Carpentry.CAP, 0.3f, clay, 0f, 0f, 0f);
                }
            }
            for (int k = 0; k < 5; k++) {
                // Pans hung from the rail.
                float hz = z - span / 2f + span * k / 4f, r = 0.115f + 0.02f * (k % 2);
                float[] metal = Carpentry.dye(k % 2 == 0 ? 0xC68E62 : IRON, 1f);
                c.log(x + 0.95f, rail, hz, x + 0.95f, rail - 0.24f, hz, 0.013f, 0.016f, Carpentry.CAP, 0.4f, metal, 0f, 0f, 0f);
                c.log(x + 0.935f, rail - 0.24f - r, hz, x + 0.975f, rail - 0.24f - r, hz, r, r * 0.9f, Carpentry.CAP, 0.4f, metal, 0f, 0f, 0f);
            }
        } else {
            for (int k = 0; k < (wide > 1.3f ? 13 : 9); k++) {
                // The night's catch in a row on wet reeds.
                float h = hash(x + k, z, 424), fz = z - wide + 0.36f + 0.195f * k, long1 = 0.40f + 0.16f * h;
                float[] skin = Carpentry.dye(k % 3 == 0 ? 0xC4A884 : 0xA9B6BE, 0.92f + 0.2f * h);
                c.log(x + 0.06f, y + 0.045f, fz, x + 0.06f + long1 * 0.4f, y + 0.055f, fz, 0.030f, 0.062f, Carpentry.SCALES, h, skin, 0f, 0f, 0f);
                c.log(x + 0.06f + long1 * 0.4f, y + 0.055f, fz, x + 0.06f + long1, y + 0.035f, fz, 0.062f, 0.014f, Carpentry.SCALES, h, skin, 0f, 0f, 0f);
                for (int e = -1; e <= 1; e += 2) {
                    c.leaf(x + 0.04f + long1, y + 0.04f, fz, 0.85f, 0.5f * e, 0.12f, 0.030f, 0.02f, 0f, h, skin);
                }
            }
            for (int k = 0; k < 30; k++) {
                float h = hash(x + k, z, 425), fz = z - wide + 0.30f + (2 * wide - 0.6f) * k / 30f;
                c.leaf(x - 0.02f + 0.1f * h, y + 0.005f, fz, 1f, h - 0.5f, 0.72f, 0.03f, 0.03f, 0.03f, h, Carpentry.dye(0x8AA06A, 0.8f + 0.4f * h));
            }
            for (int k = 0; k < 6; k++) {
                float hz = z - span / 2f + span * k / 5f;
                c.log(x + 0.95f, rail, hz, x + 0.95f, rail - 0.10f, hz, 0.008f, 0.008f, Carpentry.ROPE, 0.4f, Carpentry.dye(HEMP, 1f), 0f, 0f, 0f);
                c.log(x + 0.95f, rail - 0.10f, hz, x + 0.95f, rail - 0.30f, hz, 0.018f, 0.055f, Carpentry.SCALES, 0.4f, Carpentry.dye(0xC09A72, 1f), 0f, 0f, 0f);
                c.log(x + 0.95f, rail - 0.30f, hz, x + 0.95f, rail - 0.48f, hz, 0.055f, 0.022f, Carpentry.SCALES, 0.5f, Carpentry.dye(0xC09A72, 1f), 0f, 0f, 0f);
            }
        }
    }

    private static void tray(Carpentry c, float x, float y, float z, int[] rgb, float r) {
        for (int e = -1; e <= 1; e += 2) {
            c.beam(x + 0.30f * e, y + 0.055f, z, v(0f, 0.055f, 0f), v(0f, 0f, 0.27f), v(0.014f, 0f, 0f), 0.4f, Carpentry.dye(BOARD, 0.85f));
            c.beam(x, y + 0.055f, z + 0.26f * e, v(0f, 0.055f, 0f), v(0.30f, 0f, 0f), v(0f, 0f, 0.014f), 0.6f, Carpentry.dye(BOARD, 0.9f));
        }
        int n = r > 0.07f ? 9 : 20, wide = r > 0.07f ? 3 : 5;
        for (int k = 0; k < n; k++) {
            float h = hash(x + k, z, 426);
            Monuments.ball(c, x - 0.22f + 0.44f * (k / wide) / Math.max(1f, n / wide - 1f), y + 0.09f + 0.035f * h, z - 0.18f + 0.36f * (k % wide) / (wide - 1f), r, rgb[(int) (h * 2.99f)]);
        }
    }
}
