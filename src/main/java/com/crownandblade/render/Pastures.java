package com.crownandblade.render;

import com.crownandblade.core.GameClock;
import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Course;
import com.crownandblade.world.Posture;
import com.crownandblade.world.Settlement;
import com.crownandblade.world.Settlements;
import com.crownandblade.world.Unit;
import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector4f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * The sheepfold of a village, out on its pasture: a ring of hurdles, a
 * shepherd's round hut of field stones under thatch, a trough, and hayricks
 * that are built up over the summer and eaten down over the winter.
 *
 * The sheep in it are its own, a few by day and more at night and in the
 * snow; those that graze the country are Fauna's and are not counted here.
 */
public final class Pastures {

    private static final int RAIL = 0x8E7C64, STONE = 0x928D82, HAY = 0xB6A87C, THATCH = 0x958869, WATER = 0x3E5C68;
    /** The pen's radius, and how far from the middle of it all else lies. */
    static final float PEN = 2.8f, REACH = 7.4f;
    private static final int MOST = 7;

    /** One of the sheep in a pen. */
    static final class Ewe {
        float x, z, tx, tz, walked, drawn, seen, wait, turned = -1f;
        int facing;
        boolean moving, lamb;
        final Posture posture;
        final Course course = new Course();

        Ewe(int seed) {
            posture = new Posture(seed);
        }
    }

    static final class Fold {
        final Settlement village;
        final float x, z, dx, dz;
        final List<Ewe> flock = new ArrayList<>();
        final Random rng;
        /** How far the shepherd is there, 0..1; seconds to the next bleat. */
        float there, call = 5f;
        Geometry ricks;
        int stocked = -1;

        Fold(Settlement village, float x, float z, float dx, float dz) {
            this.village = village;
            this.x = x;
            this.z = z;
            this.dx = dx;
            this.dz = dz;
            rng = new Random((long) (x * 6151) * 31 + (long) (z * 7919));
            for (int k = 0; k < MOST; k++) {
                Ewe e = new Ewe(rng.nextInt());
                e.lamb = k == 2 || k == 5;
                // Of a dozen places the one with most room about it.
                float[] p = spot();
                float room = -1f;
                for (int t = 0; t < 12; t++) {
                    float[] q = spot();
                    float near = 9f;
                    for (Ewe o : flock) {
                        near = Math.min(near, (float) Math.hypot(o.x - q[0], o.z - q[1]));
                    }
                    if (near > room) {
                        room = near;
                        p = q;
                    }
                }
                e.x = e.tx = p[0];
                e.z = e.tz = p[1];
                e.wait = 8f * rng.nextFloat();
                e.facing = rng.nextInt(8);
                flock.add(e);
            }
        }

        /** The gate is at the front. */
        float[] at(float front, float aside) {
            return new float[]{x + dx * front - dz * aside, z + dz * front + dx * aside};
        }

        private float[] spot() {
            double a = rng.nextDouble() * Math.PI * 2, r = (PEN - 0.75) * Math.sqrt(rng.nextDouble());
            return new float[]{x + (float) (Math.cos(a) * r), z + (float) (Math.sin(a) * r)};
        }

        /** @param many how many of them are in, @param idle whether they lie down */
        void live(float seconds, int many, boolean sleep) {
            for (int k = 0; k < flock.size(); k++) {
                Ewe e = flock.get(k);
                e.seen = Math.max(0f, Math.min(1f, e.seen + (k < many ? seconds : -seconds) * 0.6f));
                e.wait -= seconds;
                if (e.wait <= 0f && !e.moving && !sleep) {
                    float[] p = spot();
                    boolean free = true;
                    for (Ewe o : flock) {
                        free &= o == e || o.seen <= 0f || Math.hypot(o.tx - p[0], o.tz - p[1]) > 0.8 && past(e, p, o) > 0.55f;
                    }
                    e.wait = 4f + 12f * rng.nextFloat();
                    if (free) {
                        e.tx = p[0];
                        e.tz = p[1];
                    }
                }
                float ox = e.tx - e.x, oz = e.tz - e.z, d = (float) Math.hypot(ox, oz), step = Math.min(d, seconds * (e.lamb ? 0.75f : 0.45f));
                e.moving = d > 0.02f;
                if (e.moving) {
                    e.x += ox / d * step;
                    e.z += oz / d * step;
                    e.walked += step;
                    e.facing = Unit.direction(ox, oz);
                }
            }
        }

        /** How near one standing still is to the way another means to go. */
        private static float past(Ewe e, float[] to, Ewe o) {
            float dx = to[0] - e.x, dz = to[1] - e.z, l = Math.max(1e-3f, dx * dx + dz * dz), t = Math.max(0f, Math.min(1f, ((o.x - e.x) * dx + (o.z - e.z) * dz) / l));
            return (float) Math.hypot(e.x + dx * t - o.x, e.z + dz * t - o.z);
        }
    }

    private final AssetManager assets;
    private final BattleMap map;
    private final Node node = new Node("pastures");
    private final Material solid;
    private final Geometry geom;
    private final Map<Settlement, Fold> folds = new IdentityHashMap<>();
    private int stamp = -1;

    public Pastures(AssetManager assets, BattleMap map) {
        this.assets = assets;
        this.map = map;
        solid = BridgeMesh.timber(assets, false);
        geom = BridgeMesh.unpicked("pastures", solid);
        node.attachChild(geom);
    }

    public Node node() {
        return node;
    }

    Fold of(Settlement s) {
        return folds.get(s);
    }

    /** For tests: where the folds are, {x, z}. */
    public List<float[]> places() {
        List<float[]> out = new ArrayList<>();
        for (Fold f : folds.values()) {
            out.add(new float[]{f.x, f.z});
        }
        return out;
    }

    /** For tests: corners in all. */
    public int corners() {
        int n = geom.getMesh().getVertexCount();
        for (Fold f : folds.values()) {
            n += f.ricks == null ? 0 : f.ricks.getMesh().getVertexCount();
        }
        return n;
    }

    public void light(float time, ColorRGBA tint, float clouds, float mist, Wind air, float snow, float wet, float blaze) {
        BridgeMesh.light(solid, time, tint, clouds, mist, air, snow, wet, blaze);
    }

    public void fires(Vector4f[] fires, int count) {
        BridgeMesh.fires(solid, fires, count);
    }

    /** @param through how far into the season it is, 0..1 */
    public void update(Settlements settlements, GameClock.Season season, float through, List<float[]> kilns) {
        List<Settlement> all = settlements.all();
        if (stamp < 0) {
            Carpentry c = new Carpentry();
            for (Settlement s : all) {
                Fold f = site(s, settlements, kilns);
                if (f != null) {
                    folds.put(s, f);
                    draw(c, f);
                }
            }
            geom.setMesh(c.mesh());
            geom.updateModelBound();
            Shade dark = new Shade(map);
            for (Fold f : folds.values()) {
                float[] h = f.at(-1.2f, -5.3f), a = f.at(-2.9f, 3.0f), b = f.at(-4.6f, 0.9f);
                dark.under(h[0], h[1], 1.9f, 2.6f, 0.44f);
                dark.under(a[0], a[1], 0.95f, 1.4f, 0.38f);
                dark.under(b[0], b[1], 0.80f, 0.7f, 0.30f);
            }
            node.attachChild(dark.done(assets));
        }
        // A fifth of a season at a time.
        int now = season.ordinal() * 5 + Math.min(4, (int) (through * 5f));
        stamp = now;
        float full = stock(season, (now % 5 + 0.5f) / 5f);
        for (Fold f : folds.values()) {
            if (f.stocked == now) {
                continue;
            }
            boolean first = f.stocked < 0;
            f.stocked = now;
            if (f.ricks == null) {
                f.ricks = BridgeMesh.unpicked("hayricks", solid);
                node.attachChild(f.ricks);
            }
            Carpentry c = new Carpentry();
            rick(c, f.at(-2.9f, 3.0f), Math.min(1f, full * 1.6f));
            rick(c, f.at(-4.6f, 0.9f), Math.max(0f, full * 1.6f - 0.6f));
            f.ricks.setMesh(c.mesh());
            f.ricks.updateModelBound();
            if (!first) {
                // One village a frame: nobody sees which comes first.
                return;
            }
        }
    }

    /** How much hay there is, 0..1: mown from the first summer days, fed out from the first snow. */
    static float stock(GameClock.Season season, float through) {
        switch (season) {
            case SUMMER:
                return 0.10f + 0.80f * through;
            case AUTUMN:
                return 0.90f + 0.10f * through;
            case WINTER:
                return 1f - 0.60f * through;
            case SPRING:
            default:
                return 0.40f - 0.30f * through;
        }
    }

    private static float hash(float a, float b, int k) {
        return Churchyards.hash(a, b, k);
    }

    // ----------------------------------------------------------------- siting

    /** Open level grass a little way out, clear of everything else about the village. */
    private Fold site(Settlement s, Settlements settlements, List<float[]> kilns) {
        if (hash(s.x, s.z, 1) > 0.72f) {
            return null;
        }
        float[] best = null;
        float most = 0f;
        for (int k = 0; k < 140; k++) {
            double a = k * 2.39996 + s.id;
            float d = s.radius + 21f + 24f * (k / 140f), x = s.x + (float) Math.cos(a) * d, z = s.z + (float) Math.sin(a) * d;
            if (x < 10 || z < 10 || x > BattleMap.VERTS - 11 || z > BattleMap.VERTS - 11 || map.coverAt(x, z) > 0.30f || map.landmarks().occupied(x, z, REACH) || near(kilns, x, z, 16f)) {
                continue;
            }
            boolean clear = true;
            for (Settlement o : settlements.all()) {
                clear &= Math.hypot(o.x - x, o.z - z) > o.radius + 17f;
                Fold f = folds.get(o);
                clear &= f == null || Math.hypot(f.x - x, f.z - z) > 40;
                for (Settlement.Field f0 : o.fields) {
                    clear &= Math.hypot(f0.x - x, f0.z - z) > Math.max(f0.halfWidth, f0.halfDepth) + REACH;
                }
                clear &= o.mill == null || Math.hypot(o.mill[0] - x, o.mill[1] - z) > REACH + 3;
            }
            for (float[] d0 : settlements.deposits()) {
                clear &= Math.hypot(d0[0] - x, d0[1] - z) > REACH + 9;
            }
            float low = Float.MAX_VALUE, high = -Float.MAX_VALUE;
            for (int q = 0; q < 24 && clear; q++) {
                double b = q * Math.PI / 4;
                float r = q < 8 ? 2.4f : q < 16 ? 4.6f : REACH - 0.4f, px = x + (float) Math.cos(b) * r, pz = z + (float) Math.sin(b) * r;
                clear = Unit.passable(map, px, pz, false) && map.riverDepthAt(px, pz) < 0.05f && map.marshAt(px, pz) < 0.1f && map.tracks().roadAt(px, pz) < 0.05f && !map.reservedAt(px, pz);
                low = Math.min(low, map.groundAt(px, pz));
                high = Math.max(high, map.groundAt(px, pz));
            }
            if (!clear || high - low > 2.6f) {
                continue;
            }
            float good = 3f - (high - low) - map.coverAt(x, z) * 5f - 0.02f * (d - s.radius);
            if (best == null || good > most) {
                most = good;
                // The gate toward the village.
                float l = Math.max(1e-3f, d);
                best = new float[]{x, z, (s.x - x) / l, (s.z - z) / l};
            }
        }
        return best == null ? null : new Fold(s, best[0], best[1], best[2], best[3]);
    }

    private static boolean near(List<float[]> places, float x, float z, float room) {
        for (float[] p : places) {
            if (Math.hypot(p[0] - x, p[1] - z) < room) {
                return true;
            }
        }
        return false;
    }

    // ---------------------------------------------------------------- drawing

    private void draw(Carpentry c, Fold f) {
        pen(c, f);
        hut(c, f.at(-1.2f, -5.3f), f.at(0.4f, -2.2f));
        trough(c, f);
        // A salt stone on a stump, and a bucket.
        float[] p = f.at(PEN + 0.9f, 1.7f);
        float g = map.groundAt(p[0], p[1]);
        c.log(p[0], g - 0.05f, p[1], p[0], g + 0.30f, p[1], 0.15f, 0.14f, Carpentry.LOG, 0.4f, Carpentry.dye(0x7C6A52, 1f), 0f, 0f, 0f);
        c.stone(p[0], g + 0.33f, p[1], 0.10f, 0.10f, 0.6f, Carpentry.dye(0xD8CFC0, 1f));
        float[] b = f.at(PEN + 0.6f, 1.15f);
        c.barrel(b[0], map.groundAt(b[0], b[1]), b[1], 0.12f, 0.24f, 0.3f, Carpentry.dye(0x9A7A50, 1f), Carpentry.dye(0x3A3834, 1f));
    }

    /** Hurdles set in a ring: uprights, five rods, and a brace; the gate one stands ajar. */
    private void pen(Carpentry c, Fold f) {
        int n = 11;
        double front = Math.atan2(f.dz, f.dx);
        for (int k = 0; k < n; k++) {
            double a = front + (k + 0.5) * Math.PI * 2 / n, b = front + (k + 1.5) * Math.PI * 2 / n;
            float ax = f.x + (float) Math.cos(a) * PEN, az = f.z + (float) Math.sin(a) * PEN, bx = f.x + (float) Math.cos(b) * PEN, bz = f.z + (float) Math.sin(b) * PEN;
            if (k == n - 1) {
                // The one at the front, swung outward on its first post.
                double open = Math.atan2(bz - az, bx - ax) - 1.05;
                float l = (float) Math.hypot(bx - ax, bz - az);
                bx = ax + (float) Math.cos(open) * l;
                bz = az + (float) Math.sin(open) * l;
            }
            hurdle(c, ax, az, bx, bz, hash(ax, az, 11));
            float g = map.groundAt(ax, az);
            c.log(ax, g - 0.15f, az, ax, g + 0.98f, az, 0.048f, 0.040f, Carpentry.LOG, hash(ax, az, 12), Carpentry.dye(RAIL, 0.85f), 0.7f, 0f, 0f);
        }
    }

    private void hurdle(Carpentry c, float ax, float az, float bx, float bz, float own) {
        float ga = map.groundAt(ax, az), gb = map.groundAt(bx, bz), dx = bx - ax, dz = bz - az, l = Math.max(1e-3f, (float) Math.hypot(dx, dz));
        float ox = -dz / l * 0.035f, oz = dx / l * 0.035f;
        for (int q = 0; q < 5; q++) {
            float y = 0.14f + 0.165f * q, h = hash(ax + q, az, 13);
            c.log(ax + dx * 0.03f, ga + y, az + dz * 0.03f, ax + dx * 0.97f, gb + y + 0.02f * (h - 0.5f), az + dz * 0.97f, 0.024f, 0.021f, Carpentry.LOG, h, Carpentry.dye(RAIL, 0.85f + 0.3f * h), 0.8f, 0.008f, 0f);
        }
        for (int q = 0; q < 3; q++) {
            float t = 0.07f + 0.43f * q, g = ga + (gb - ga) * t;
            c.log(ax + dx * t + ox, g + 0.04f, az + dz * t + oz, ax + dx * t + ox, g + 0.90f, az + dz * t + oz, 0.026f, 0.022f, Carpentry.LOG, own, Carpentry.dye(RAIL, 1f), 0.8f, 0f, 0f);
        }
        c.log(ax + dx * 0.1f + ox * 1.6f, ga + 0.12f, az + dz * 0.1f + oz * 1.6f, ax + dx * 0.9f + ox * 1.6f, gb + 0.80f, az + dz * 0.9f + oz * 1.6f, 0.020f, 0.018f, Carpentry.LOG, own, Carpentry.dye(RAIL, 0.95f), 0.8f, 0f, 0f);
    }

    /** Round, of stones laid dry, its door toward {@code to}. */
    private void hut(Carpentry c, float[] at, float[] to) {
        float x = at[0], z = at[1], g = map.groundAt(x, z), r = 1.02f;
        double door = Math.atan2(to[1] - z, to[0] - x);
        int from = c.corners();
        float[] mortar = Carpentry.dye(0x4E4A42, 1f);
        c.turned(x, g - 0.15f, z, new float[]{r * 0.94f, r * 0.92f}, new float[]{0f, 1.35f}, 16, Carpentry.STONE + 0.4f, mortar, 0f);
        for (int row = 0; row < 7; row++) {
            for (int k = 0; k < 17; k++) {
                double a = (k + (row % 2) * 0.5) * Math.PI * 2 / 17;
                float h = hash(x + k, z + row, 21), y = g + 0.02f + row * 0.175f;
                if (row < 6 && Math.abs(Math.IEEEremainder(a - door, Math.PI * 2)) < 0.34) {
                    continue;
                }
                float px = x + (float) Math.cos(a) * r, pz = z + (float) Math.sin(a) * r;
                c.stone(px, y, pz, 0.185f + 0.03f * h, 0.115f + 0.02f * h, h, Carpentry.dye(STONE, 0.80f + 0.36f * h));
            }
        }
        // The doorway, its posts and lintel, and a hide hung in it.
        float dx = (float) Math.cos(door), dz = (float) Math.sin(door), sx = -dz, sz = dx;
        c.slab(x + dx * r * 0.97f, g, z + dz * r * 0.97f, sx, sz, 0.30f, 1.02f, 0.02f, 0f, false, true, Carpentry.PLANK + 0.3f, Carpentry.dye(0x1E1812, 1f), 0f, 0f);
        for (int e = -1; e <= 1; e += 2) {
            float px = x + dx * r * 1.04f + sx * 0.33f * e, pz = z + dz * r * 1.04f + sz * 0.33f * e;
            c.log(px, g - 0.05f, pz, px, g + 1.08f, pz, 0.052f, 0.048f, Carpentry.LOG, 0.4f, Carpentry.dye(RAIL, 0.8f), 0.5f, 0f, 0f);
        }
        c.log(x + dx * r * 1.05f - sx * 0.46f, g + 1.10f, z + dz * r * 1.05f - sz * 0.46f, x + dx * r * 1.05f + sx * 0.46f, g + 1.10f, z + dz * r * 1.05f + sz * 0.46f, 0.062f, 0.058f, Carpentry.LOG, 0.6f,
                Carpentry.dye(RAIL, 0.85f), 0.5f, 0f, 0f);
        c.turned(x, g + 1.13f, z, new float[]{r * 1.32f, r * 1.30f, r * 0.80f, r * 0.34f, 0.10f, 0.02f}, new float[]{0f, 0.10f, 0.62f, 1.05f, 1.28f, 1.42f}, 18, Carpentry.HAY + 0.35f, Carpentry.dye(THATCH, 1f), 0f);
        for (int k = 0; k < 4; k++) {
            // Ropes over it with stones at their ends, against the wind.
            double a = door + 0.55 + k * 1.35;
            float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
            float[][] line = {{0.10f, 1.30f}, {0.36f, 1.07f}, {0.82f, 0.64f}, {1.33f, 0.10f}, {1.36f, -0.22f}};
            for (int q = 0; q + 1 < line.length; q++) {
                c.log(x + ca * r * line[q][0], g + 1.16f + line[q][1], z + sa * r * line[q][0], x + ca * r * line[q + 1][0], g + 1.16f + line[q + 1][1], z + sa * r * line[q + 1][0], 0.016f, 0.016f, Carpentry.ROPE, 0.3f,
                        Carpentry.dye(0x9A875C, 1f), 0f, 0f, 0f);
            }
            c.stone(x + ca * r * 1.36f, g + 0.86f, z + sa * r * 1.36f, 0.09f, 0.10f, 0.2f * k, Carpentry.dye(STONE, 0.9f));
        }
        // To the measure of the people, who are drawn large.
        c.grow(from, x, g, z, 1.55f);
    }

    /** Boards nailed into a long box on two blocks, with water in it. */
    private void trough(Carpentry c, Fold f) {
        float[] m = f.at(0.3f, PEN + 0.62f);
        float g = map.groundAt(m[0], m[1]), ax = f.dx, az = f.dz, bx = -f.dz, bz = f.dx;
        float[] wood = Carpentry.dye(0x86725A, 0.95f);
        for (int e = -1; e <= 1; e += 2) {
            c.plank(m[0] + bx * 0.17f * e, g + 0.30f, m[1] + bz * 0.17f * e, bx, bz, ax, az, 0.018f, 0.85f, 0.115f, 0f, 0.4f, wood, 0f);
            c.plank(m[0] + ax * 0.85f * e, g + 0.30f, m[1] + az * 0.85f * e, ax, az, bx, bz, 0.018f, 0.19f, 0.125f, 0f, 0.6f, wood, 0f);
            c.log(m[0] + ax * 0.55f * e - bx * 0.24f, g + 0.09f, m[1] + az * 0.55f * e - bz * 0.24f, m[0] + ax * 0.55f * e + bx * 0.24f, g + 0.09f, m[1] + az * 0.55f * e + bz * 0.24f, 0.095f, 0.09f, Carpentry.LOG, 0.5f,
                    Carpentry.dye(0x7C6A52, 1f), 0f, 0f, 0f);
        }
        c.plank(m[0], g + 0.355f, m[1], bx, bz, ax, az, 0.155f, 0.83f, 0.004f, 0f, 0.5f, Carpentry.dye(WATER, 1f), 0f, Carpentry.POOL);
    }

    /** A rick round its pole, on a bed of sticks: broad-shouldered when it is full, a gnawed stump by the spring. */
    private void rick(Carpentry c, float[] at, float full) {
        float x = at[0], z = at[1], g = map.groundAt(x, z), own = hash(x, z, 31);
        c.log(x, g - 0.2f, z, x + 0.03f, g + 2.35f, z, 0.050f, 0.034f, Carpentry.LOG, own, Carpentry.dye(RAIL, 0.9f), 0.8f, 0.01f, 0f);
        for (int k = 0; k < 9; k++) {
            double a = k * Math.PI / 9 + own;
            float ca = (float) Math.cos(a) * 1.02f, sa = (float) Math.sin(a) * 1.02f;
            c.log(x - ca, map.groundAt(x - ca, z - sa) + 0.05f, z - sa, x + ca, map.groundAt(x + ca, z + sa) + 0.05f, z + sa, 0.035f, 0.030f, Carpentry.LOG, own, Carpentry.dye(0x7A684E, 0.9f), 0f, 0.02f, 0f);
        }
        if (full < 0.05f) {
            return;
        }
        float s = 0.55f + 0.45f * full, r = 0.92f * s, h = 1.95f * (0.35f + 0.65f * full);
        c.turned(x, g + 0.07f, z, new float[]{r * 0.80f, r * 0.96f, r, r * 0.86f, r * 0.50f, 0.07f}, new float[]{0f, h * 0.16f, h * 0.42f, h * 0.64f, h * 0.86f, h}, 16, Carpentry.HAY + own, Carpentry.dye(HAY, 0.92f + 0.16f * own),
                0.055f);
        for (int k = 0; k < 14; k++) {
            // What has fallen round it.
            float t = hash(x + k, z, 32), d = r * (0.95f + 0.45f * hash(x, z + k, 33));
            float px = x + (float) Math.cos(t * 6.28f) * d, pz = z + (float) Math.sin(t * 6.28f) * d;
            c.mound(px, map.groundAt(px, pz), pz, (float) Math.cos(t * 19f), (float) Math.sin(t * 19f), 0.17f, 0.09f, 0.045f, t, Carpentry.dye(HAY, 0.95f), Carpentry.dye(HAY, 0.95f), 1f, Carpentry.HAY);
        }
    }
}
