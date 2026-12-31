package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Settlement;
import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector4f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * The churchyard of each village: a wattle fence with a gate toward the
 * houses, a tall cross, and the graves - wooden crosses, headstones, mounds
 * that are bare earth when they are new and green by the next month.
 *
 * A village has some from before anybody came to count, and one more for
 * each of its own that dies ({@link Settlement#burials}). Made again only
 * when there is a new one or an old one has greened.
 */
public final class Churchyards {

    private static final int WOOD = 0x8E785C, OLD_WOOD = 0x857C70, STONE = 0x9C978C, EARTH = 0x6A4E36, TURF = 0x68784F, HAZEL = 0x7E6548, CLAY = 0x9A5C3C;
    /** Half the length of a churchyard along its rows, and half its depth. */
    static final float LONG = 3.70f, DEEP = 3.00f;
    /** How much larger its things are than they were first drawn: to the measure of the people. */
    private static final float SIZE = 1.55f;
    static final float GATE = 0.90f;
    /** As many as there is room for; a village remembers more of its dead than that. */
    private static final int PLOTS = 18;

    /** What there is to be seen of one. */
    static final class Yard {
        final Settlement village;
        /** Along the rows, and away from the village. */
        final float x, z, ux, uz, vx, vz;
        /** Graves older than the game. */
        final int before;
        /** Burials the funeral has yet to come to, and how far the newest grave is dug, 0..1. */
        int waiting;
        float dug;
        long stamp = -1;
        /** What is always there, and the graves, which are made again one churchyard at a time. */
        Geometry walls, graves;

        Yard(Settlement s) {
            village = s;
            x = s.yardAt[0];
            z = s.yardAt[1];
            ux = s.yardAt[2];
            uz = s.yardAt[3];
            float ox = x - s.x, oz = z - s.z, side = ox * -uz + oz * ux > 0f ? 1f : -1f;
            vx = -uz * side;
            vz = ux * side;
            before = 6 + (int) (hash(x, z, 1) * 6f);
        }

        float[] at(float along, float deep) {
            return new float[]{x + ux * along + vx * deep, z + uz * along + vz * deep};
        }

        int buried() {
            return Math.max(0, (village.burials == null ? 0 : village.burials.size()) - waiting);
        }

        /** Which plot the n-th grave has, counting those from before; {x, z} of its middle. The far rows first, from the path outward. */
        float[] plot(int n) {
            int k = n % PLOTS, row = k / 6, file = k % 6;
            float along = (file % 2 == 0 ? 1f : -1f) * (1.02f + (file / 2) * 1.08f);
            return at(along, 1.72f - row * 1.72f);
        }

        /** How many plots are taken. */
        int taken() {
            return Math.min(PLOTS, before + buried());
        }
    }

    private final BattleMap map;
    private final Node node = new Node("churchyards");
    private final Material solid;
    private final Geometry bier;
    private final Map<Settlement, Yard> yards = new IdentityHashMap<>();

    public Churchyards(AssetManager assets, BattleMap map) {
        this.map = map;
        solid = BridgeMesh.timber(assets, false);
        bier = BridgeMesh.unpicked("bier", solid);
        node.attachChild(bier);
    }

    public Node node() {
        return node;
    }

    /** For tests: churchyards, graves to be seen, corners. */
    public int[] counts() {
        int graves = 0, corners = 0;
        for (Yard y : yards.values()) {
            graves += y.taken();
            corners += y.graves == null ? 0 : y.graves.getMesh().getVertexCount() + y.walls.getMesh().getVertexCount();
        }
        return new int[]{yards.size(), graves, corners};
    }

    /** The churchyard of a village, or null. */
    Yard of(Settlement s) {
        return s.yardAt == null ? null : yards.computeIfAbsent(s, Yard::new);
    }

    public void light(float time, ColorRGBA tint, float clouds, float mist, Wind air, float snow, float wet, float blaze) {
        BridgeMesh.light(solid, time, tint, clouds, mist, air, snow, wet, blaze);
    }

    public void fires(Vector4f[] fires, int count) {
        BridgeMesh.fires(solid, fires, count);
    }

    static float hash(float a, float b, int k) {
        double s = Math.sin(a * 12.9898 + b * 78.233 + k * 37.719) * 43758.5453;
        return (float) (s - Math.floor(s)) * 0.98f + 0.01f;
    }

    /** Days in which a grave greens over, and the steps in which that is seen. */
    private static final float GREENS = 30f;
    private static final int STEPS = 6;

    private static int age(double day, double buried) {
        return (int) Math.max(0, Math.min(STEPS, (day - buried) / GREENS * STEPS));
    }

    public void update(List<Settlement> villages, double day) {
        for (Settlement s : villages) {
            Yard y = of(s);
            if (y == null) {
                continue;
            }
            long own = y.buried() * 31L + (long) (y.dug * 4f);
            for (int k = Math.max(0, y.buried() - PLOTS); k < y.buried(); k++) {
                own = own * 7 + age(day, s.burials.get(k));
            }
            if (own == y.stamp) {
                continue;
            }
            y.stamp = own;
            if (y.walls == null) {
                y.walls = BridgeMesh.unpicked("churchyard", solid);
                y.graves = BridgeMesh.unpicked("graves", solid);
                node.attachChild(y.walls);
                node.attachChild(y.graves);
                Carpentry c = new Carpentry();
                fence(c, y);
                cross(c, y);
                y.walls.setMesh(c.mesh());
                y.walls.updateModelBound();
            }
            Carpentry c = new Carpentry();
            draw(c, y, day);
            y.graves.setMesh(c.mesh());
            y.graves.updateModelBound();
        }
    }

    private void draw(Carpentry c, Yard y, double day) {
        int taken = y.taken(), buried = y.buried(), all = y.before + buried;
        for (int p = 0; p < taken; p++) {
            // The last to have been laid in this plot.
            int n = p + (all - 1 - p) / PLOTS * PLOTS, k = n - y.before;
            float green = k < 0 ? 1f : age(day, y.village.burials.get(k)) / (float) STEPS;
            grave(c, y, y.plot(p), hash(y.x + n, y.z, 5), green, k < 0);
        }
        if (y.waiting > 0 && y.dug > 0f) {
            open(c, y, y.plot(all), y.dug);
        }
    }

    private void grave(Carpentry c, Yard y, float[] at, float own, float green, boolean old) {
        float g = map.groundAt(at[0], at[1]);
        // New earth is heaped, and settles.
        float high = 0.10f + 0.11f * (1f - green);
        int since = c.corners();
        c.mound(at[0] - y.vx * 0.10f, g, at[1] - y.vz * 0.10f, y.vx, y.vz, 0.50f, 0.25f, high, own, Carpentry.dye(TURF, 0.85f + 0.25f * own), Carpentry.dye(EARTH, 0.9f), green);
        float hx = at[0] + y.vx * 0.47f, hz = at[1] + y.vz * 0.47f, hg = map.groundAt(hx, hz), lean = old ? (own * 7f % 1f - 0.5f) * 0.30f : (own * 7f % 1f - 0.5f) * 0.06f;
        float kind = own * 13f % 1f, wide = 0.9f + 0.25f * (own * 5f % 1f);
        if (old && kind < 0.42f || kind < 0.16f) {
            // A headstone: rounded, or cut straight.
            c.slab(hx, hg - 0.05f, hz, y.ux, y.uz, 0.19f * wide, 0.62f * wide, 0.052f, lean, kind * 9f % 1f < 0.65f, false, Carpentry.STONE + own, Carpentry.dye(STONE, 0.82f + 0.3f * own), 0f, 0f);
        } else if (old && kind < 0.52f) {
            // Only the stump of the cross is left.
            c.slab(hx, hg - 0.05f, hz, y.ux, y.uz, 0.045f, 0.34f, 0.032f, lean * 1.6f, false, true, Carpentry.PLANK + own, Carpentry.dye(OLD_WOOD, 0.8f), 0f, 0f);
        } else {
            float tall = 0.74f + 0.16f * own;
            float[] wood = Carpentry.dye(old ? OLD_WOOD : WOOD, 0.88f + 0.2f * own);
            c.slab(hx, hg - 0.05f, hz, y.ux, y.uz, 0.045f, tall, 0.032f, lean, false, true, Carpentry.PLANK + own, wood, 0f, 0f);
            c.slab(hx, hg - 0.05f, hz, y.ux, y.uz, 0.21f, tall - 0.18f, 0.036f, lean, false, false, Carpentry.PLANK + own * 0.7f, wood, 0f, tall - 0.27f);
            if (own * 23f % 1f < 0.4f) {
                // Two boards for a roof over it.
                for (int e = -1; e <= 1; e += 2) {
                    float ox = y.ux * 0.075f * e, oz = y.uz * 0.075f * e;
                    c.plank(hx + ox + y.vx * lean * tall, hg + tall - 0.03f, hz + oz + y.vz * lean * tall, y.ux, y.uz, y.vx, y.vz, 0.10f, 0.09f, 0.014f, -0.055f * e, own, wood, 0f);
                }
            }
        }
        c.grow(since, at[0], g, at[1], SIZE);
        if (lamp(own)) {
            float[] l = lampAt(y, at);
            c.log(l[0], l[1] - 0.02f, l[2], l[0], l[1] + 0.12f, l[2], 0.070f, 0.082f, Carpentry.STONE, own, Carpentry.dye(CLAY, 1f), 0f, 0f, 0f);
        }
    }

    /** Whether a grave has a lamp at its head. */
    static boolean lamp(float own) {
        return own * 31f % 1f < 0.55f;
    }

    /** Where it stands: {x, y, z}. */
    private float[] lampAt(Yard y, float[] plot) {
        float x = plot[0] + y.vx * 0.50f + y.ux * 0.24f, z = plot[1] + y.vz * 0.50f + y.uz * 0.24f;
        return new float[]{x, map.groundAt(x, z) + 0.03f, z};
    }

    /** The lamps of a churchyard, each {x, y, z, a number of its own}: where the flame stands. */
    List<float[]> lamps(Yard y) {
        List<float[]> out = new java.util.ArrayList<>();
        int all = y.before + y.buried();
        for (int p = 0; p < y.taken(); p++) {
            int n = p + (all - 1 - p) / PLOTS * PLOTS;
            float own = hash(y.x + n, y.z, 5);
            if (lamp(own)) {
                float[] l = lampAt(y, y.plot(p));
                out.add(new float[]{l[0], l[1] + 0.12f, l[2], own});
            }
        }
        return out;
    }

    /** The grave as it is being dug: a dark pit and the earth thrown up beside it. */
    private void open(Carpentry c, Yard y, float[] at, float dug) {
        float g = map.groundAt(at[0], at[1]);
        int since = c.corners();
        float[] black = Carpentry.dye(0x2A2018, 1f), soil = Carpentry.dye(EARTH, 0.95f);
        c.plank(at[0], g + 0.022f, at[1], y.ux, y.uz, y.vx, y.vz, 0.24f, 0.52f, 0.004f, 0f, 0.3f, black, 0f);
        float side = 0.47f;
        c.mound(at[0] + y.ux * side, g, at[1] + y.uz * side, y.vx, y.vz, 0.46f, 0.20f, 0.08f + 0.20f * dug, 0.6f, soil, soil, 0f);
        c.grow(since, at[0], g, at[1], SIZE);
    }

    private void cross(Carpentry c, Yard y) {
        float[] at = y.at(0f, DEEP - 0.60f);
        int since = c.corners();
        float g = map.groundAt(at[0], at[1]), own = hash(y.x, y.z, 9);
        for (int k = 0; k < 6; k++) {
            double a = k * Math.PI / 3 + own;
            float x = at[0] + (float) Math.cos(a) * 0.24f, z = at[1] + (float) Math.sin(a) * 0.24f;
            c.stone(x, map.groundAt(x, z), z, 0.15f, 0.15f, hash(x, z, 10), Carpentry.dye(STONE, 0.85f + 0.2f * own));
        }
        float[] wood = Carpentry.dye(WOOD, 0.95f);
        c.slab(at[0], g, at[1], y.ux, y.uz, 0.075f, 2.05f, 0.060f, 0f, false, true, Carpentry.PLANK + own, wood, 0f, 0f);
        c.slab(at[0], g, at[1], y.ux, y.uz, 0.52f, 1.57f, 0.064f, 0f, false, false, Carpentry.PLANK + own * 0.6f, wood, 0f, 1.43f);
        c.grow(since, at[0], g, at[1], SIZE);
    }

    /** Hazel woven between stakes, with a gap for the gate and a lintel over it. */
    private void fence(Carpentry c, Yard y) {
        float[][] corners = {{-GATE, -DEEP}, {-LONG, -DEEP}, {-LONG, DEEP}, {LONG, DEEP}, {LONG, -DEEP}, {GATE, -DEEP}};
        for (int s = 0; s + 1 < corners.length; s++) {
            float ax = corners[s][0], az = corners[s][1], bx = corners[s + 1][0], bz = corners[s + 1][1], len = Math.abs(bx - ax) + Math.abs(bz - az);
            int bays = Math.max(2, Math.round(len / 0.62f));
            for (int k = 0; k <= bays; k++) {
                float t = k / (float) bays;
                float[] p = y.at(ax + (bx - ax) * t, az + (bz - az) * t);
                float g = map.groundAt(p[0], p[1]), h0 = hash(p[0], p[1], 21);
                c.log(p[0], g - 0.1f, p[1], p[0] + 0.04f * (h0 - 0.5f), g + 0.92f + 0.16f * h0, p[1] + 0.04f * (h0 - 0.5f), 0.044f, 0.034f, Carpentry.LOG, h0, Carpentry.dye(HAZEL, 0.85f + 0.3f * h0),
                        0.4f, 0f, 0f);
                if (k == bays) {
                    continue;
                }
                float u = (k + 1f) / bays;
                float[] q = y.at(ax + (bx - ax) * u, az + (bz - az) * u);
                float qg = map.groundAt(q[0], q[1]), nx = (q[1] - p[1]) / 0.62f * 0.034f, nz = -(q[0] - p[0]) / 0.62f * 0.034f;
                for (int r = 0; r < 7; r++) {
                    // In front of one stake, behind the next, the other way about in the row above.
                    float e = (k + r) % 2 == 0 ? 1f : -1f, h = 0.10f + 0.118f * r, h1 = hash(p[0] + r, p[1], 22);
                    c.log(p[0] + nx * e, g + h + 0.02f * (h1 - 0.5f), p[1] + nz * e, q[0] - nx * e, qg + h + 0.02f * (h1 - 0.5f), q[1] - nz * e, 0.029f, 0.026f, Carpentry.LOG, h1,
                            Carpentry.dye(HAZEL, 0.70f + 0.45f * h1), 0.2f, 0f, 0f);
                }
            }
        }
        float[] wood = Carpentry.dye(WOOD, 0.9f);
        float[] a = y.at(-GATE, -DEEP), b = y.at(GATE, -DEEP);
        float ga = map.groundAt(a[0], a[1]), gb = map.groundAt(b[0], b[1]), top = Math.max(ga, gb) + 3.25f;
        c.log(a[0], ga - 0.1f, a[1], a[0], top, a[1], 0.105f, 0.090f, Carpentry.LOG, 0.31f, wood, 1f, 0.006f, 0f);
        c.log(b[0], gb - 0.1f, b[1], b[0], top, b[1], 0.105f, 0.090f, Carpentry.LOG, 0.57f, wood, 1f, 0.006f, 0f);
        c.log(a[0] - y.ux * 0.22f, top - 0.06f, a[1] - y.uz * 0.22f, b[0] + y.ux * 0.22f, top - 0.06f, b[1] + y.uz * 0.22f, 0.085f, 0.080f, Carpentry.LOG, 0.77f, wood, 1f, 0.006f, 0f);
        // Braces, and a little roof of shingles on it.
        for (int e = -1; e <= 1; e += 2) {
            float[] p = e < 0 ? a : b;
            c.log(p[0], top - 0.62f, p[1], p[0] - y.ux * 0.42f * e, top - 0.10f, p[1] - y.uz * 0.42f * e, 0.050f, 0.050f, Carpentry.LOG, 0.4f, wood, 1f, 0f, 0f);
        }
        int since = c.corners();
        for (int e = -1; e <= 1; e += 2) {
            for (int k = 0; k < 6; k++) {
                float t = -0.72f + 0.288f * k, h0 = hash(a[0] + k, a[1], 24 + e);
                float mx = (a[0] + b[0]) / 2 + y.ux * t + y.vx * 0.17f * e, mz = (a[1] + b[1]) / 2 + y.uz * t + y.vz * 0.17f * e;
                c.plank(mx, top + 0.10f, mz, y.vx, y.vz, y.ux, y.uz, 0.21f, 0.138f, 0.014f, -0.115f * e, h0, Carpentry.dye(0x7A6248, 0.8f + 0.3f * h0), 0f);
            }
        }
        c.grow(since, (a[0] + b[0]) / 2, top, (a[1] + b[1]) / 2, 1.5f);
    }

    /** The bier between its bearers, or nothing. {@code (dx, dz)} is the way they go; high up when it is carried. */
    void bier(float x, float y, float z, float dx, float dz, float up, boolean there) {
        Carpentry c = new Carpentry();
        if (there) {
            // Toward the eye, clear of the men's pictures.
            float lift = 0.95f, px = x + 0.5487f * lift, py = y + up + 0.6310f * lift, pz = z + 0.5487f * lift, sx = -dz, sz = dx;
            float[] wood = Carpentry.dye(WOOD, 0.95f), linen = Carpentry.dye(0xE6DFCE, 0.95f);
            for (int e = -1; e <= 1; e += 2) {
                c.log(px - dx * 1.05f + sx * 0.19f * e, py, pz - dz * 1.05f + sz * 0.19f * e, px + dx * 1.05f + sx * 0.19f * e, py, pz + dz * 1.05f + sz * 0.19f * e, 0.028f, 0.026f,
                        Carpentry.LOG, 0.4f + 0.1f * e, wood, 1f, 0f, 0f);
            }
            for (int k = 0; k < 5; k++) {
                float t = -0.62f + 0.31f * k;
                c.plank(px + dx * t, py + 0.03f, pz + dz * t, dx, dz, sx, sz, 0.05f, 0.22f, 0.012f, 0f, 0.2f + 0.1f * k, wood, 0f);
            }
            // Wound in linen.
            c.log(px - dx * 0.62f, py + 0.12f, pz - dz * 0.62f, px + dx * 0.30f, py + 0.15f, pz + dz * 0.30f, 0.075f, 0.135f, Carpentry.ROPE, 0.5f, linen, 0f, 0f, 0f);
            c.log(px + dx * 0.30f, py + 0.15f, pz + dz * 0.30f, px + dx * 0.66f, py + 0.15f, pz + dz * 0.66f, 0.135f, 0.085f, Carpentry.ROPE, 0.6f, linen, 0f, 0f, 0f);
            c.grow(0, px, py, pz, 1.45f);
        }
        bier.setMesh(c.mesh());
        bier.updateModelBound();
    }
}
