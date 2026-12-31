package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Settlement;
import com.crownandblade.world.Settlements;
import com.crownandblade.world.Unit;
import com.crownandblade.world.WorldMap;
import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector4f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Loose rock: the boulders of the hills and the moor, what has come down
 * under steep slopes, and the cairns that people pile on the tops and beside
 * the roads over high ground.
 *
 * The boulders lie where the map has them; the rest is found from the lie of
 * the land and is scenery only.
 */
public final class Rocks {

    private static final int GREY = 0xBEB9AE, WARM = 0xBFB5A6, DARK = 0xA39F97, POLE = 0x9A8B74;
    /** The map is cut into so many squares each way, so that only those in view are drawn. */
    private static final int CUT = 8, MOST_SCREE = 190, MOST_TOPS = 7, MOST_BY_ROADS = 14;

    private final AssetManager assets;
    private final BattleMap map;
    private final Node node = new Node("rocks");
    private final Material solid;
    private final Geometry marks;
    private Geometry marksShade;
    private boolean laid;
    private long roads = Long.MIN_VALUE;
    private final List<float[]> screes = new ArrayList<>(), tops = new ArrayList<>(), cairns = new ArrayList<>();
    private int corners;

    public Rocks(AssetManager assets, BattleMap map) {
        this.assets = assets;
        this.map = map;
        solid = BridgeMesh.timber(assets, false);
        marks = BridgeMesh.unpicked("cairns", solid);
        node.attachChild(marks);
    }

    public Node node() {
        return node;
    }

    /** For tests: screes, cairns on tops, cairns by roads, corners. */
    public int[] counts() {
        return new int[]{screes.size(), tops.size(), cairns.size(), corners + marks.getMesh().getVertexCount()};
    }

    /** For tests: the middles of the screes, or of all cairns, {x, z, ...}. */
    public List<float[]> places(boolean piled) {
        if (!piled) {
            return screes;
        }
        List<float[]> all = new ArrayList<>(tops);
        all.addAll(cairns);
        return all;
    }

    public void light(float time, ColorRGBA tint, float clouds, float mist, Wind air, float snow, float wet, float blaze) {
        BridgeMesh.light(solid, time, tint, clouds, mist, air, snow, wet, blaze);
    }

    public void fires(Vector4f[] fires, int count) {
        BridgeMesh.fires(solid, fires, count);
    }

    /** Lays the rock once; the cairns by the roads again whenever the roads have changed. */
    public void update(Settlements settlements, List<float[]> waysides) {
        if (!laid) {
            laid = true;
            lay(settlements);
        }
        long now = map.tracks().roadStamp();
        if (now != roads) {
            roads = now;
            pile(settlements, waysides);
        }
    }

    // ----------------------------------------------------------------- laying

    private void lay(Settlements settlements) {
        Carpentry[] rock = new Carpentry[CUT * CUT];
        Shade[] dark = new Shade[CUT * CUT];
        for (float[] b : map.boulders()) {
            if (Forts.ground(map, b[0], b[1], b[3])) {
                continue;
            }
            int k = square(b[0], b[1]);
            if (rock[k] == null) {
                rock[k] = new Carpentry();
            }
            if (dark[k] == null) {
                dark[k] = new Shade(map);
            }
            boulder(rock[k], b[0], b[1], (int) b[2], b[3]);
            dark[k].lightly(b[0], b[1], 1.15f * b[3], 1.2f * b[3], 0.42f);
        }
        find(settlements);
        for (float[] s : screes) {
            int k = square(s[0], s[1]);
            if (rock[k] == null) {
                rock[k] = new Carpentry();
            }
            scree(rock[k], s);
        }
        for (int k = 0; k < rock.length; k++) {
            if (rock[k] != null) {
                Geometry g = BridgeMesh.unpicked("rocks", solid);
                g.setMesh(rock[k].mesh());
                g.updateModelBound();
                node.attachChild(g);
                corners += g.getMesh().getVertexCount();
            }
            if (dark[k] != null) {
                node.attachChild(dark[k].done(assets));
            }
        }
    }

    private static int square(float x, float z) {
        int i = Math.max(0, Math.min(CUT - 1, (int) (x * CUT / BattleMap.VERTS))), j = Math.max(0, Math.min(CUT - 1, (int) (z * CUT / BattleMap.VERTS)));
        return j * CUT + i;
    }

    /** Whether loose stone may lie there: not in the water, in a village, a field or a road. */
    private boolean open(float x, float z, float room, Settlements settlements) {
        if (x < 6 || z < 6 || x > BattleMap.VERTS - 7 || z > BattleMap.VERTS - 7 || !Unit.passable(map, x, z, false) || map.riverDepthAt(x, z) > 0.05f || map.marshAt(x, z) > 0.1f || map.reservedAt(x, z)
                || map.landmarks().occupied(x, z, room + 2f)) {
            return false;
        }
        for (Settlement s : settlements.all()) {
            if (Math.hypot(s.x - x, s.z - z) < s.radius + 9f + room || s.yardAt != null && Math.hypot(s.yardAt[0] - x, s.yardAt[1] - z) < 6f + room) {
                return false;
            }
            for (Settlement.Field f : s.fields) {
                if (Math.hypot(f.x - x, f.z - z) < Math.hypot(f.halfWidth, f.halfDepth) + room) {
                    return false;
                }
            }
        }
        for (float[] d : settlements.deposits()) {
            if (Math.hypot(d[0] - x, d[1] - z) < 13f + room) {
                return false;
            }
        }
        return true;
    }

    /** The feet of steep slopes, {x, z, the way down x, z, how much}, and the tops worth a cairn. */
    private void find(Settlements settlements) {
        Random rng = new Random(Float.floatToIntBits(map.groundAt(31.5f, 77.5f)) * 31L + Float.floatToIntBits(map.groundAt(200.5f, 150.5f)));
        int size = BattleMap.VERTS;
        for (int k = 0; k < 16000 && screes.size() < MOST_SCREE; k++) {
            float x = 8 + rng.nextFloat() * (size - 16), z = 8 + rng.nextFloat() * (size - 16);
            float dx = map.groundAt(x + 1.5f, z) - map.groundAt(x - 1.5f, z), dz = map.groundAt(x, z + 1.5f) - map.groundAt(x, z - 1.5f), l = (float) Math.hypot(dx, dz);
            // Gentle enough here for it to come to rest, and steep just above.
            if (l < 0.25f || l / 3f > 1.15f) {
                continue;
            }
            float ux = dx / l, uz = dz / l, g = map.groundAt(x, z), above = map.groundAt(x + ux * 4f, z + uz * 4f) - g, below = g - map.groundAt(x - ux * 2.5f, z - uz * 2.5f);
            if (above < 4.4f || below > 2.2f || !open(x, z, 2f, settlements) || near(screes, x, z, 5.5f)) {
                continue;
            }
            screes.add(new float[]{x, z, -ux, -uz, Math.min(1f, (above - 3.4f) / 4f)});
        }
        for (int gz = 12; gz < size - 12; gz += 6) {
            for (int gx = 12; gx < size - 12; gx += 6) {
                WorldMap.Terrain t = map.terrain(gx, gz);
                if (tops.size() >= MOST_TOPS * 4 || t != WorldMap.Terrain.MOUNTAIN && t != WorldMap.Terrain.HILLS) {
                    continue;
                }
                // Climb from here, then see whether it is the highest for a good way about.
                float x = gx, z = gz;
                for (int step = 0; step < 14; step++) {
                    float bx = x, bz = z, high = map.groundAt(x, z);
                    for (int q = 0; q < 8; q++) {
                        float px = x + (float) Math.cos(q * Math.PI / 4), pz = z + (float) Math.sin(q * Math.PI / 4);
                        if (map.groundAt(px, pz) > high) {
                            high = map.groundAt(px, pz);
                            bx = px;
                            bz = pz;
                        }
                    }
                    if (bx == x && bz == z) {
                        break;
                    }
                    x = bx;
                    z = bz;
                }
                // Beside the very edge of it, where stones will stay on one another.
                float level = uneven(x, z);
                float sx = x, sz = z;
                for (int q = 0; q < 24 && level > 0.30f; q++) {
                    float r = 0.8f + 0.7f * (q / 8), px = x + (float) Math.cos(q * Math.PI / 4) * r, pz = z + (float) Math.sin(q * Math.PI / 4) * r;
                    if (uneven(px, pz) < level) {
                        level = uneven(px, pz);
                        sx = px;
                        sz = pz;
                    }
                }
                float g = map.groundAt(x, z);
                x = sx;
                z = sz;
                boolean top = level < 0.50f && open(x, z, 1.5f, settlements) && !near(tops, x, z, 45f) && map.coverAt(x, z) < 0.35f;
                float fall = 0f;
                for (int q = 0; q < 16 && top; q++) {
                    float r = q < 8 ? 8f : 22f, h = map.groundAt(clamp(x + (float) Math.cos(q * Math.PI / 4) * r), clamp(z + (float) Math.sin(q * Math.PI / 4) * r));
                    top = h < g + 0.05f;
                    fall += (g - h) / 16f;
                }
                if (top && fall > 2.2f) {
                    tops.add(new float[]{x, z, g + fall});
                }
            }
        }
        tops.sort((a, b) -> Float.compare(b[2], a[2]));
        while (tops.size() > MOST_TOPS) {
            tops.remove(tops.size() - 1);
        }
    }

    /** How much the ground rises and falls under a cairn. */
    private float uneven(float x, float z) {
        float low = Float.MAX_VALUE, high = -Float.MAX_VALUE;
        for (int q = 0; q < 8; q++) {
            float g = map.groundAt(x + (float) Math.cos(q * Math.PI / 4) * 0.9f, z + (float) Math.sin(q * Math.PI / 4) * 0.9f);
            low = Math.min(low, g);
            high = Math.max(high, g);
        }
        return high - low;
    }

    private static float clamp(float v) {
        return Math.max(1f, Math.min(BattleMap.VERTS - 2f, v));
    }

    private static boolean near(List<float[]> all, float x, float z, float d) {
        for (float[] p : all) {
            if (Math.hypot(p[0] - x, p[1] - z) < d) {
                return true;
            }
        }
        return false;
    }

    /** Cairns beside the roads where they cross hills and moor. */
    private void pile(Settlements settlements, List<float[]> waysides) {
        cairns.clear();
        for (int z = 10; z < BattleMap.VERTS - 10 && cairns.size() < MOST_BY_ROADS; z += 2) {
            for (int x = 10; x < BattleMap.VERTS - 10 && cairns.size() < MOST_BY_ROADS; x += 2) {
                if (map.tracks().roadAt(x, z) < 0.5f) {
                    continue;
                }
                WorldMap.Terrain t = map.terrain(x, z);
                if (t != WorldMap.Terrain.MOUNTAIN && t != WorldMap.Terrain.HILLS && map.moorAt(x, z) < 0.4f || near(cairns, x, z, 34f) || near(tops, x, z, 20f)) {
                    continue;
                }
                for (int q = 0; q < 16; q++) {
                    float r = q < 8 ? 2.2f : 3.2f, px = x + (float) Math.cos(q * Math.PI / 4) * r, pz = z + (float) Math.sin(q * Math.PI / 4) * r;
                    if (map.tracks().roadAt(px, pz) < 0.04f && open(px, pz, 1f, settlements) && map.coverAt(px, pz) < 0.4f && !near(map.boulders(), px, pz, 2.6f) && !near(waysides, px, pz, 7f)
                            && uneven(px, pz) < 0.5f) {
                        cairns.add(new float[]{px, pz, 0f});
                        break;
                    }
                }
            }
        }
        Carpentry c = new Carpentry();
        Shade dark = new Shade(map);
        for (float[] p : tops) {
            cairn(c, p[0], p[1], 1.35f, true);
            dark.lightly(p[0], p[1], 1.15f, 1.8f, 0.40f);
        }
        for (float[] p : cairns) {
            cairn(c, p[0], p[1], 0.95f, false);
            dark.lightly(p[0], p[1], 0.80f, 1.2f, 0.38f);
        }
        marks.setMesh(c.mesh());
        marks.updateModelBound();
        if (marksShade != null) {
            marksShade.removeFromParent();
        }
        marksShade = dark.done(assets);
        node.attachChild(marksShade);
    }

    // ---------------------------------------------------------------- drawing

    private static float hash(float a, float b, int k) {
        return Churchyards.hash(a, b, k);
    }

    private static float[] dye(float own, float shade) {
        return Carpentry.dye(own < 0.30f ? WARM : own < 0.82f ? GREY : DARK, shade);
    }

    /** One of the great stones: whole, split by the frost, in slabs one on another, or sunk with others about it. */
    private void boulder(Carpentry c, float x, float z, int variant, float s) {
        float g = map.groundAt(x, z), own = hash(x, z, 121), a = own * 6.28f, fx = (float) Math.cos(a), fz = (float) Math.sin(a);
        float[] rgb = dye(own, 0.86f + 0.22f * hash(x, z, 122));
        switch (variant & 3) {
            case 0:
                c.crag(x, g + 0.62f * s, z, fx, fz, 1.22f * s, 1.16f * s, 1.05f * s, own, rgb, true);
                break;
            case 1: {
                float o = 0.52f * s;
                c.crag(x + fx * o, g + 0.40f * s, z + fz * o, fx, fz, 1.30f * s, 0.98f * s, 0.74f * s, own, rgb, true);
                c.crag(x - fx * o * 1.15f, g + 0.28f * s, z - fz * o * 1.15f, fx * 0.96f - fz * 0.28f, fz * 0.96f + fx * 0.28f, 1.12f * s, 0.74f * s, 0.70f * s, own * 0.8f + 0.1f, rgb, true);
                break;
            }
            case 2: {
                float up = 0f;
                for (int k = 0; k < 3; k++) {
                    float h = hash(x + k, z, 123), high = (0.46f - 0.05f * k) * s, wide = (1.25f - 0.20f * k) * s, t = a + 0.5f * (h - 0.5f);
                    c.crag(x + 0.16f * s * (h - 0.5f), g + 0.20f * s + up, z + 0.16f * s * (0.5f - h), (float) Math.cos(t), (float) Math.sin(t), wide, high, wide * 0.84f, h, dye(own, 0.86f + 0.22f * h), true);
                    up += high * 1.36f;
                }
                break;
            }
            default:
                c.crag(x, g + 0.28f * s, z, fx, fz, 1.45f * s, 0.86f * s, 1.15f * s, own, rgb, true);
                c.crag(x + fx * 1.15f * s, map.groundAt(x + fx * 1.15f * s, z + fz * 1.15f * s) + 0.22f * s, z + fz * 1.15f * s, fz, fx, 0.62f * s, 0.55f * s, 0.55f * s, own * 0.7f + 0.2f, dye(own, 1f), false);
        }
        // What has broken off lies about the foot, more of it downhill.
        float dx = map.groundAt(x - 1f, z) - map.groundAt(x + 1f, z), dz = map.groundAt(x, z - 1f) - map.groundAt(x, z + 1f), l = Math.max(0.8f, (float) Math.hypot(dx, dz));
        int n = 3 + (int) (3.9f * hash(x, z, 124));
        for (int k = 0; k < n; k++) {
            float h = hash(x + k, z, 125), t = (float) (k * 2.39996 + own * 9), d = (1.25f + 0.65f * h) * s, r = (0.11f + 0.17f * hash(x, z + k, 126)) * s;
            float px = x + (float) Math.cos(t) * d + dx / l * 0.45f, pz = z + (float) Math.sin(t) * d + dz / l * 0.45f;
            c.crag(px, map.groundAt(px, pz) + r * 0.30f, pz, (float) Math.cos(h * 7), (float) Math.sin(h * 7), r * 1.2f, r * 0.85f, r, h, dye(own, 0.80f + 0.35f * h), false);
        }
    }

    /** A fan of broken stone: the small of it above, the great pieces rolled farthest. */
    private void scree(Carpentry c, float[] s) {
        int n = 13 + (int) (9.9f * s[4]);
        for (int k = 0; k < n; k++) {
            float h = hash(s[0] + k, s[1], 131), t = (k + h) / n, side = (hash(s[0], s[1] + k, 132) - 0.5f) * (1.4f + 3.6f * t), down = -2.0f + 4.4f * t;
            float x = s[0] + s[2] * down - s[3] * side, z = s[1] + s[3] * down + s[2] * side, r = (0.15f + 0.52f * t * hash(s[0] - k, s[1], 133)) * (0.85f + 0.45f * s[4]);
            if (!Unit.passable(map, x, z, false)) {
                continue;
            }
            c.crag(x, map.groundAt(x, z) + r * 0.32f, z, (float) Math.cos(h * 7), (float) Math.sin(h * 7), r * 1.25f, r * 0.85f, r, h, dye(hash(s[0], s[1], 134), 0.80f + 0.35f * h), false);
        }
    }

    /** Flat stones laid round and round, fewer each time; on a top, about a pole. */
    private void cairn(Carpentry c, float x, float z, float s, boolean pole) {
        float g = Float.MAX_VALUE, own = hash(x, z, 141);
        for (int q = 0; q < 6; q++) {
            g = Math.min(g, map.groundAt(x + (float) Math.cos(q * Math.PI / 3) * 0.7f * s, z + (float) Math.sin(q * Math.PI / 3) * 0.7f * s));
        }
        float y = g + 0.02f;
        // Where the ground is not quite level the first stones are sunk into it.
        for (int row = 0; row < 7; row++) {
            float r = (0.72f - 0.098f * row) * s;
            int n = Math.max(1, Math.round(r * 9f / s));
            for (int k = 0; k < n; k++) {
                float h = hash(x + k, z + row, 142);
                double a = k * Math.PI * 2 / n + row * 0.7 + 0.3 * h;
                float px = x + (float) Math.cos(a) * r * 0.82f, pz = z + (float) Math.sin(a) * r * 0.82f, w = (0.20f + 0.07f * h) * s;
                c.crag(px, y + 0.11f * s, pz, (float) Math.cos(a), (float) Math.sin(a), w * 1.3f, 0.155f * s, w * 1.05f, h, dye(h, 0.82f + 0.32f * h), false);
            }
            // Filled within, so that nothing is seen through it.
            c.crag(x, y + 0.10f * s, z, 1f, 0f, r * 1.0f, 0.17f * s, r * 1.0f, own, dye(own, 0.62f), false);
            y += 0.215f * s;
        }
        if (pole) {
            float lean = 0.18f * (own - 0.5f);
            c.log(x, y - 0.4f, z, x + lean, y + 1.35f, z + lean, 0.050f, 0.036f, Carpentry.LOG, own, Carpentry.dye(POLE, 1f), 0.4f, 0.012f, 0f);
        } else {
            c.crag(x, y + 0.02f * s, z, (float) Math.cos(own * 9), (float) Math.sin(own * 9), 0.17f * s, 0.24f * s, 0.13f * s, own, dye(own, 1.1f), false);
        }
    }
}
