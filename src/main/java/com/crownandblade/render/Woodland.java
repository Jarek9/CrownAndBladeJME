package com.crownandblade.render;

import com.crownandblade.core.GameClock;
import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Settlement;
import com.crownandblade.world.Settlements;
import com.crownandblade.world.Unit;
import com.crownandblade.world.Vegetation;
import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector4f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * The floor of the woods: ferns about the trees, mushrooms after the summer,
 * old trunks down in the moss; and at the edge of them a charcoal burner's
 * kiln.
 *
 * The land is cut into squares, and a square is planted when it comes into
 * view, one to a frame, from the trees that stand in it then. From high up
 * none of it can be made out and none is drawn.
 */
public final class Woodland {

    /** Side of a square, how many there are along the map, and how many are kept. */
    private static final int CELL = 32, GRID = (BattleMap.VERTS - 1) / CELL + 1, KEPT = 48;
    /** Zoom past which nothing of it is drawn. */
    private static final float FAR = 48f;
    /** How much larger a kiln is built than it is drawn below: to the measure of the people. */
    static final float SIZE = 1.55f;
    private static final int KILNS = 2;

    private static final class Square {
        Geometry geom;
        GameClock.Season season;
        long seen;
    }

    /** A kiln: its middle, and the side the burner works at. */
    static final class Kiln {
        final float x, z, dx, dz;
        /** How far he is there, 0..1. */
        float there;

        Kiln(float x, float z, float dx, float dz) {
            this.x = x;
            this.z = z;
            this.dx = dx;
            this.dz = dz;
        }

        /** A point so far to the front of the kiln, and to the side of that. */
        float[] at(float front, float aside) {
            return new float[]{x + dx * front - dz * aside, z + dz * front + dx * aside};
        }

        /** The same, in the measure the kiln is built to. */
        float[] by(float front, float aside) {
            return at(front * SIZE, aside * SIZE);
        }
    }

    private final AssetManager assets;
    private final BattleMap map;
    private final Node node = new Node("woodland");
    private final Material solid;
    private final Square[] squares = new Square[GRID * GRID];
    private final Geometry yard;
    private List<Kiln> kilns;
    private long clock;
    private int ferns, caps, trunks;

    public Woodland(AssetManager assets, BattleMap map) {
        this.assets = assets;
        this.map = map;
        solid = BridgeMesh.timber(assets, false);
        yard = BridgeMesh.unpicked("kilns", solid);
        node.attachChild(yard);
    }

    public Node node() {
        return node;
    }

    /** For tests: squares planted, ferns, mushrooms and trunks planted since the start, kilns. */
    public int[] counts() {
        int n = 0;
        for (Square s : squares) {
            n += s == null || s.geom == null ? 0 : 1;
        }
        return new int[]{n, ferns, caps, trunks, kilns == null ? 0 : kilns.size()};
    }

    List<Kiln> kilns() {
        return kilns == null ? java.util.Collections.emptyList() : kilns;
    }

    /** For tests: where the kilns are, {x, z}. */
    public List<float[]> places() {
        List<float[]> out = new ArrayList<>();
        for (Kiln k : kilns()) {
            out.add(new float[]{k.x, k.z});
        }
        return out;
    }

    public void light(float time, ColorRGBA tint, float clouds, float mist, Wind air, float snow, float wet, float blaze) {
        BridgeMesh.light(solid, time, tint, clouds, mist, air, snow, wet, blaze);
    }

    public void fires(Vector4f[] fires, int count) {
        BridgeMesh.fires(solid, fires, count);
    }

    public void update(Vegetation woods, Settlements settlements, GameClock.Season season, float x, float z, float zoom) {
        if (woods == null) {
            return;
        }
        if (kilns == null) {
            kilns = new ArrayList<>();
            site(woods, settlements.all());
            Carpentry c = new Carpentry();
            for (Kiln k : kilns) {
                draw(c, k);
            }
            yard.setMesh(c.mesh());
            Shade dark = new Shade(map);
            for (Kiln k : kilns) {
                float[] hut = k.by(-0.4f, -3.1f), wood = k.by(0.4f, 2.75f);
                dark.under(k.x, k.z, 2.35f, 1.9f, 0.44f);
                dark.under(hut[0], hut[1], 1.7f, 1.5f, 0.36f);
                dark.under(wood[0], wood[1], 1.25f, 1.1f, 0.36f);
            }
            node.attachChild(dark.done(assets));
            yard.updateModelBound();
        }
        clock++;
        boolean near = zoom < FAR;
        float reach = zoom * 2.0f + 4f;
        int best = -1;
        float bestD = Float.MAX_VALUE;
        for (int j = 0; j < GRID; j++) {
            for (int i = 0; i < GRID; i++) {
                float mx = (i + 0.5f) * CELL, mz = (j + 0.5f) * CELL, dx = Math.max(0f, Math.abs(mx - x) - CELL / 2f), dz = Math.max(0f, Math.abs(mz - z) - CELL / 2f);
                Square s = squares[j * GRID + i];
                boolean shown = near && dx < reach && dz < reach;
                if (shown && (s == null || s.season != season)) {
                    float d = dx * dx + dz * dz;
                    if (d < bestD) {
                        bestD = d;
                        best = j * GRID + i;
                    }
                }
                if (s != null) {
                    s.seen = shown ? clock : s.seen;
                    if (s.geom != null) {
                        s.geom.setCullHint(shown ? Spatial.CullHint.Inherit : Spatial.CullHint.Always);
                    }
                }
            }
        }
        if (best >= 0) {
            plant(best % GRID, best / GRID, woods, settlements, season);
            forget();
        }
    }

    /** Lets go of the squares longest out of view, when there are too many. */
    private void forget() {
        int n = 0, oldest = -1;
        for (int k = 0; k < squares.length; k++) {
            if (squares[k] != null) {
                n++;
                oldest = oldest < 0 || squares[k].seen < squares[oldest].seen ? k : oldest;
            }
        }
        if (n > KEPT && squares[oldest].seen < clock - 5) {
            if (squares[oldest].geom != null) {
                squares[oldest].geom.removeFromParent();
            }
            squares[oldest] = null;
        }
    }

    private static float hash(float a, float b, int k) {
        return Churchyards.hash(a, b, k);
    }

    // --------------------------------------------------------------- planting

    private boolean open(Settlements settlements, float x, float z) {
        if (x < 2 || z < 2 || x > BattleMap.VERTS - 3 || z > BattleMap.VERTS - 3 || map.isWater(Math.round(x), Math.round(z)) || map.riverDepthAt(x, z) > 0.02f
                || map.tracks().roadAt(x, z) > 0.1f || map.reservedAt(x, z) || map.landmarks().occupied(x, z, 0.5f) || settlements.mask().cleared(x, z) > 0.2f) {
            return false;
        }
        for (Kiln k : kilns()) {
            if (Math.hypot(k.x - x, k.z - z) < 7) {
                return false;
            }
        }
        return true;
    }

    private void plant(int i, int j, Vegetation woods, Settlements settlements, GameClock.Season season) {
        Square s = squares[j * GRID + i];
        if (s == null) {
            s = new Square();
            squares[j * GRID + i] = s;
        }
        s.season = season;
        s.seen = clock;
        Carpentry c = new Carpentry();
        float x0 = i * CELL, z0 = j * CELL;
        for (Vegetation.Plant p : woods.plants()) {
            if (p.x < x0 || p.z < z0 || p.x >= x0 + CELL || p.z >= z0 + CELL || !p.species.woody()) {
                continue;
            }
            float cover = map.coverAt(p.x, p.z), h0 = hash(p.x, p.z, 1);
            boolean needles = p.species == Vegetation.Species.CONIFER;
            // Ferns: thick in the deep of the wood, a few at its edge, fewer under needles.
            float want = Math.min(2.6f, cover * 4.2f) * (needles ? 0.6f : 1f) * (season == GameClock.Season.WINTER ? 0.35f : 1f);
            for (int k = 0; k < 3; k++) {
                float h1 = hash(p.x + k, p.z, 2), h2 = hash(p.x, p.z + k, 3);
                if (h1 * 1.0f + k > want) {
                    continue;
                }
                double a = h2 * Math.PI * 2 + k * 2.1;
                float d = 0.8f + 1.9f * h1, x = p.x + (float) Math.cos(a) * d, z = p.z + (float) Math.sin(a) * d;
                if (open(settlements, x, z)) {
                    fern(c, x, z, h2, season);
                    ferns++;
                }
            }
            if ((season == GameClock.Season.AUTUMN && h0 < 0.30f || season == GameClock.Season.SUMMER && h0 < 0.07f) && cover > 0.12f) {
                double a = h0 * 97;
                float x = p.x + (float) Math.cos(a) * 0.9f, z = p.z + (float) Math.sin(a) * 0.9f;
                if (open(settlements, x, z)) {
                    mushrooms(c, x, z, h0 * 31f % 1f, needles || h0 * 53f % 1f < 0.35f);
                }
            }
            if (hash(p.x, p.z, 5) < 0.035f && cover > 0.18f) {
                double a = h0 * 71;
                float x = p.x + (float) Math.cos(a) * 2.2f, z = p.z + (float) Math.sin(a) * 2.2f;
                fallen(c, settlements, x, z, a + 1.3, hash(p.x, p.z, 6));
            }
        }
        if (c.corners() == 0) {
            if (s.geom != null) {
                s.geom.removeFromParent();
                s.geom = null;
            }
            return;
        }
        if (s.geom == null) {
            s.geom = BridgeMesh.unpicked("undergrowth", solid);
            node.attachChild(s.geom);
        }
        s.geom.setMesh(c.mesh());
        s.geom.updateModelBound();
    }

    /** How a frond arches over: out from the root, and up. */
    private static final float[] OUT = {0.02f, 0.20f, 0.42f, 0.60f}, UP = {0.02f, 0.27f, 0.33f, 0.20f};

    private void fern(Carpentry c, float x, float z, float own, GameClock.Season season) {
        float g = map.groundAt(x, z), size = 0.75f + 0.55f * (own * 7f % 1f);
        int fronds = 6 + (int) (own * 13f % 1f * 3f);
        int hue = season == GameClock.Season.SPRING ? 0x86B04A : season == GameClock.Season.SUMMER ? 0x5F8E3C : own * 17f % 1f < 0.6f ? 0xA8743A : 0x8E8A3E;
        hue = season == GameClock.Season.WINTER ? 0x7A5C3C : hue;
        // By winter they have gone down flat.
        float stands = season == GameClock.Season.WINTER ? 0.35f : 1f;
        for (int k = 0; k < fronds; k++) {
            float h = hash(x + k, z, 11);
            double a = (k + 0.35 * h) * Math.PI * 2 / fronds + own * 6;
            float dx = (float) Math.cos(a), dz = (float) Math.sin(a), s = size * (0.8f + 0.35f * h), wide = 0.115f * s;
            float[] rgb = Carpentry.dye(hue, 0.82f + 0.36f * h);
            for (int q = 0; q < 3; q++) {
                for (int v = 0; v < 6; v++) {
                    int e = q + (v == 1 || v == 2 || v == 4 ? 1 : 0);
                    float side = v == 2 || v == 4 || v == 5 ? 1f : -1f, o = OUT[e] * s;
                    c.corner(x + dx * o - dz * wide * side, g + UP[e] * s * stands, z + dz * o + dx * wide * side, dx * 0.35f, 0.92f, dz * 0.35f, e / 3f, side, Carpentry.FROND + own, 9f, rgb, 0f);
                }
            }
        }
    }

    private void mushrooms(Carpentry c, float x, float z, float own, boolean red) {
        int n = 2 + (int) (own * 4f);
        for (int k = 0; k < n; k++) {
            float h = hash(x + k, z, 21), d = k == 0 ? 0f : 0.13f + 0.16f * h;
            double a = k * 2.4 + own * 9;
            float mx = x + (float) Math.cos(a) * d, mz = z + (float) Math.sin(a) * d, g = map.groundAt(mx, mz), high = 0.09f + 0.10f * h, r = 0.055f + 0.055f * h;
            c.log(mx, g - 0.02f, mz, mx + 0.02f * (h - 0.5f), g + high, mz, 0.026f, 0.018f, Carpentry.ROPE, own, Carpentry.dye(0xE8DEC8, 1f), 0f, 0f, 0f);
            c.cap(mx + 0.02f * (h - 0.5f), g + high - 0.01f, mz, r, r * (0.55f + 0.3f * (1f - h)), h, Carpentry.dye(red ? 0xC2321E : 0x9A6A3C, 0.9f + 0.2f * h), red ? 1f : 0f);
            caps++;
        }
    }

    /** One that came down years ago: soft, green, half sunk, with shelves of fungus along it. */
    private void fallen(Carpentry c, Settlements settlements, float x, float z, double way, float own) {
        float dx = (float) Math.cos(way), dz = (float) Math.sin(way), half = 1.2f + 0.9f * own, r = 0.17f + 0.07f * own;
        float ax = x - dx * half, az = z - dz * half, bx = x + dx * half, bz = z + dz * half;
        if (!open(settlements, ax, az) || !open(settlements, bx, bz) || !open(settlements, x, z)) {
            return;
        }
        float ga = map.groundAt(ax, az), gb = map.groundAt(bx, bz);
        if (Math.abs(ga - gb) > 1.2f || Math.abs((ga + gb) / 2 - map.groundAt(x, z)) > 0.25f) {
            return;
        }
        trunks++;
        float[] bark = Carpentry.dye(0x6E6450, 0.9f + 0.2f * own);
        c.log(ax, ga + r * 0.55f, az, bx, gb + r * 0.35f, bz, r, r * 0.68f, Carpentry.LOG, own, bark, 0f, 0.03f, 0f);
        for (int k = 0; k < 7; k++) {
            double t = k * 0.9 + own * 5;
            float ca = (float) Math.cos(t), sa = (float) Math.sin(t), len = 0.28f + 0.24f * hash(ax + k, az, 31);
            c.log(ax, ga + r * 0.55f, az, ax - dx * 0.15f - dz * ca * len, ga + r * 0.55f + sa * len, az - dz * 0.15f + dx * ca * len, 0.05f, 0.012f, Carpentry.LOG, own, Carpentry.dye(0x5A4A38, 0.9f), 0f,
                    0.04f, 0f);
        }
        for (int k = 0; k < 3; k++) {
            float t = -half * 0.2f + half * 0.42f * k, s = k % 2 == 0 ? 1f : -1f, h = hash(bx, bz + k, 32), len = 0.3f + 0.4f * h;
            float px = x + dx * t, pz = z + dz * t, g = map.groundAt(px, pz) + r * 0.6f;
            c.log(px, g, pz, px + dx * len * 0.5f - dz * s * len * 0.5f, g + len * 0.8f, pz + dz * len * 0.5f + dx * s * len * 0.5f, 0.038f, 0.012f, Carpentry.LOG, h, bark, 0f, 0.04f, 0f);
        }
        for (int k = 0; k < 4; k++) {
            float t = half * (-0.7f + 0.38f * k), h = hash(ax, az + k, 33), s = h < 0.5f ? -1f : 1f, px = x + dx * t - dz * s * r * 0.85f, pz = z + dz * t + dx * s * r * 0.85f;
            c.cap(px, map.groundAt(x + dx * t, z + dz * t) + r * 0.75f, pz, 0.085f, 0.030f, h, Carpentry.dye(0xC8A878, 0.85f + 0.3f * h), 0f);
        }
    }

    // --------------------------------------------------------------- the kiln

    /** At the edge of a wood, level, with nothing growing on the spot, not too far from a village; the one with most trees about it. */
    private void site(Vegetation woods, List<Settlement> villages) {
        Random rng = new Random(map.region() * 7919L + 201);
        List<Vegetation.Plant> trees = new ArrayList<>();
        for (Vegetation.Plant p : woods.plants()) {
            if (p.species.woody()) {
                trees.add(p);
            }
        }
        List<float[]> found = new ArrayList<>();
        for (int k = 0; k < 900; k++) {
            float x = 12f + rng.nextFloat() * (BattleMap.VERTS - 24f), z = 12f + rng.nextFloat() * (BattleMap.VERTS - 24f), cover = map.coverAt(x, z);
            if (cover < 0.10f || cover > 0.65f || map.tracks().roadAt(x, z) > 0f || map.reservedAt(x, z) || map.landmarks().occupied(x, z, 6f) || map.marshAt(x, z) > 0.05f) {
                continue;
            }
            float near = Float.MAX_VALUE;
            for (Settlement s : villages) {
                near = Math.min(near, (float) Math.hypot(s.x - x, s.z - z) - s.radius);
            }
            if (near < 26f || near > 80f) {
                continue;
            }
            float low = Float.MAX_VALUE, high = -Float.MAX_VALUE;
            boolean level = true;
            for (int q = 0; q < 16 && level; q++) {
                double a = q * Math.PI / 4;
                float d = q < 8 ? 2.8f : 5.4f, px = x + (float) Math.cos(a) * d, pz = z + (float) Math.sin(a) * d;
                level = Unit.passable(map, px, pz, false) && map.riverDepthAt(px, pz) < 0.05f;
                low = Math.min(low, map.groundAt(px, pz));
                high = Math.max(high, map.groundAt(px, pz));
            }
            if (!level || high - low > 2.2f) {
                continue;
            }
            int about = 0;
            boolean bare = true;
            float cx = 0f, cz = 0f;
            for (Vegetation.Plant p : trees) {
                float d = (float) Math.hypot(p.x - x, p.z - z);
                bare &= d > 4.9f;
                if (d < 13f) {
                    about++;
                    cx += p.x - x;
                    cz += p.z - z;
                }
            }
            if (bare && about >= 6) {
                float l = Math.max(1e-3f, (float) Math.hypot(cx, cz));
                // He works on the open side, away from the trees.
                found.add(new float[]{x, z, -cx / l, -cz / l, about});
            }
        }
        found.sort((a, b) -> Float.compare(b[4], a[4]));
        for (float[] f : found) {
            boolean apart = kilns.size() < KILNS;
            for (Kiln k : kilns) {
                apart &= Math.hypot(k.x - f[0], k.z - f[1]) > 90;
            }
            if (apart) {
                kilns.add(new Kiln(f[0], f[1], f[2], f[3]));
            }
        }
    }

    private void draw(Carpentry c, Kiln k) {
        float g = map.groundAt(k.x, k.z), own = hash(k.x, k.z, 41);
        int since = c.corners();
        float[] earth = Carpentry.dye(0x54422F, 1f), turf = Carpentry.dye(0x656E4B, 0.95f), black = Carpentry.dye(0x1C1916, 1f);
        // The stack itself, under earth and sods, with a hem of stones.
        c.mound(k.x, g, k.z, 1f, 0f, 1.45f, 1.45f, 1.30f, own, turf, earth, 0.22f);
        for (int q = 0; q < 26; q++) {
            double a = q * Math.PI * 2 / 26;
            float h = hash(k.x + q, k.z, 42), px = k.x + (float) Math.cos(a) * 1.47f, pz = k.z + (float) Math.sin(a) * 1.47f;
            c.stone(px, map.groundAt(px, pz), pz, 0.15f + 0.05f * h, 0.14f, h, Carpentry.dye(0x7E786C, 0.75f + 0.3f * h));
        }
        for (int q = 0; q < 9; q++) {
            // Sods laid on it, and the holes he lets it breathe by.
            double a = q * 0.698 + own;
            float h = hash(k.x, k.z + q, 43), r = 0.55f + 0.5f * h, y = 1.30f * (float) Math.sqrt(Math.max(0f, 1f - r * r / 2.1f));
            float px = k.x + (float) Math.cos(a) * r, pz = k.z + (float) Math.sin(a) * r;
            c.mound(px, g + y - 0.05f, pz, (float) Math.cos(a), (float) Math.sin(a), 0.24f, 0.20f, 0.09f, h, turf, turf, 0.8f);
            float hx = k.x + (float) Math.cos(a + 0.35) * 1.24f, hz = k.z + (float) Math.sin(a + 0.35) * 1.24f;
            c.cap(hx, g + 0.62f, hz, 0.075f, 0.05f, h, black, 0f);
        }
        c.cap(k.x, g + 1.25f, k.z, 0.19f, 0.07f, own, black, 0f);
        // A ladder on it.
        float[] foot = k.at(1.75f, 0.9f), top = k.at(0.45f, 0.45f), pole = Carpentry.dye(0x8C7656, 1f);
        float fg = map.groundAt(foot[0], foot[1]), sx = -k.dz * 0.17f, sz = k.dx * 0.17f;
        for (int e = -1; e <= 1; e += 2) {
            c.log(foot[0] + sx * e, fg, foot[1] + sz * e, top[0] + sx * e, g + 1.55f, top[1] + sz * e, 0.032f, 0.028f, Carpentry.LOG, 0.3f, pole, 1f, 0f, 0f);
        }
        for (int q = 1; q < 7; q++) {
            float t = q / 7f, px = foot[0] + (top[0] - foot[0]) * t, pz = foot[1] + (top[1] - foot[1]) * t, y = fg + (g + 1.55f - fg) * t;
            c.log(px - sx * 1.2f, y, pz - sz * 1.2f, px + sx * 1.2f, y, pz + sz * 1.2f, 0.020f, 0.020f, Carpentry.LOG, 0.5f, pole, 1f, 0f, 0f);
        }
        cordwood(c, k, k.at(0.4f, 2.75f));
        // What the last burning gave: a black heap, and two baskets of it.
        float[] heap = k.at(2.3f, -1.5f);
        c.mound(heap[0], map.groundAt(heap[0], heap[1]), heap[1], k.dx, k.dz, 0.62f, 0.48f, 0.34f, own, black, black, 0f);
        for (int q = 0; q < 2; q++) {
            float[] b = k.at(2.95f - 0.1f * q, -0.75f + 0.45f * q);
            Jetties.basket(c, b[0], map.groundAt(b[0], b[1]), b[1], 0.18f, 0.3f + 0.3f * q, false);
            c.mound(b[0], map.groundAt(b[0], b[1]) + 0.22f, b[1], 1f, 0f, 0.155f, 0.155f, 0.07f, own, black, black, 0f);
        }
        hut(c, k);
        c.grow(since, k.x, g, k.z, SIZE);
    }

    private void cordwood(Carpentry c, Kiln k, float[] at) {
        float ax = k.dx, az = k.dz, bx = -k.dz, bz = k.dx, g = map.groundAt(at[0], at[1]);
        for (int row = 0; row < 5; row++) {
            for (int q = 0; q < 9; q++) {
                float h = hash(at[0] + q, at[1] + row, 51), o = (q - 4 + (row % 2) * 0.5f) * 0.165f, r = 0.070f + 0.018f * h, y = g + 0.08f + row * 0.145f;
                if (row == 4 && h < 0.45f) {
                    continue;
                }
                float px = at[0] + ax * o, pz = at[1] + az * o, len = 0.44f + 0.05f * h;
                c.log(px - bx * len, y, pz - bz * len, px + bx * len, y, pz + bz * len, r, r * 0.95f, Carpentry.LOG, h, Carpentry.dye(0x86765C, 0.8f + 0.35f * h), 0f, 0f, 0f);
            }
        }
        for (int e = -1; e <= 1; e += 2) {
            float px = at[0] + ax * 0.86f * e, pz = at[1] + az * 0.86f * e;
            c.log(px, g - 0.1f, pz, px, g + 0.92f, pz, 0.035f, 0.030f, Carpentry.LOG, 0.4f, Carpentry.dye(0x8C7656, 0.9f), 0f, 0f, 0f);
        }
    }

    /** A lean-to of poles and bark, open toward the kiln: he sleeps by it, or it burns away. */
    private void hut(Carpentry c, Kiln k) {
        float[] m = k.at(-0.4f, -3.0f);
        float g = map.groundAt(m[0], m[1]), ax = k.dx, az = k.dz, bx = -k.dz, bz = k.dx;
        float[] pole = Carpentry.dye(0x8A7454, 0.95f);
        // Its front is toward the kiln, along b.
        for (int e = -1; e <= 1; e += 2) {
            float px = m[0] + ax * 0.95f * e + bx * 0.55f, pz = m[1] + az * 0.95f * e + bz * 0.55f;
            c.log(px, map.groundAt(px, pz) - 0.1f, pz, px, g + 1.42f, pz, 0.055f, 0.048f, Carpentry.LOG, 0.4f, pole, 0.5f, 0.01f, 0f);
        }
        c.log(m[0] - ax * 1.15f + bx * 0.55f, g + 1.42f, m[1] - az * 1.15f + bz * 0.55f, m[0] + ax * 1.15f + bx * 0.55f, g + 1.42f, m[1] + az * 1.15f + bz * 0.55f, 0.050f, 0.045f, Carpentry.LOG, 0.6f, pole, 0.5f,
                0.01f, 0f);
        for (int row = 0; row < 6; row++) {
            float t = (row + 0.5f) / 6f, out = 0.66f - 1.62f * t, y = g + 1.47f - 0.78f * t;
            for (int q = 0; q < 4; q++) {
                float h = hash(m[0] + q, m[1] + row, 61), o = (q - 1.5f) * 0.56f + 0.10f * (h - 0.5f);
                // Slabs of bark, each course over the one below.
                c.beam(m[0] + ax * o + bx * out, y + 0.02f * h, m[1] + az * o + bz * out, new float[]{bx * 0.165f, 0.080f, bz * 0.165f}, new float[]{ax * 0.30f, 0f, az * 0.30f}, new float[]{0f, 0.022f, 0f}, h,
                        Carpentry.dye(h < 0.25f ? 0x666C4C : 0x6A5842, 0.8f + 0.35f * h));
            }
        }
        for (int e = -1; e <= 1; e += 2) {
            float px = m[0] + ax * 0.95f * e - bx * 0.80f, pz = m[1] + az * 0.95f * e - bz * 0.80f;
            c.log(px, map.groundAt(px, pz) - 0.1f, pz, px, g + 0.76f, pz, 0.048f, 0.044f, Carpentry.LOG, 0.7f, pole, 0.5f, 0.01f, 0f);
        }
        // Straw to lie on.
        c.mound(m[0] - bx * 0.1f, g, m[1] - bz * 0.1f, ax, az, 0.78f, 0.42f, 0.12f, 0.5f, Carpentry.dye(0xB49A5C, 0.9f), Carpentry.dye(0xB49A5C, 0.9f), 1f, Carpentry.ROPE);
    }
}
