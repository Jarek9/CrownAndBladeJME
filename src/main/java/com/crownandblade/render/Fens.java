package com.crownandblade.render;

import com.crownandblade.core.GameClock;
import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Settlement;
import com.crownandblade.world.Settlements;
import com.crownandblade.world.Unit;
import com.crownandblade.world.Warband;
import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.material.RenderState;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector4f;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.Node;
import com.jme3.scene.VertexBuffer;
import com.jme3.util.BufferUtils;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * The fens: bulrushes about the pools and lilies on them, tussocks of sedge,
 * drowned trees and rotten trunks, all changing with the seasons; and by
 * night, over the wettest of it, lights that wander and go out when anybody
 * comes near.
 *
 * The pools are where TerrainTexture paints them. Scenery only.
 */
public final class Fens {

    private static final int RUSH = 0, SEDGE = 1, LILY = 2, LOG = 3, SNAG = 4, KINDS = 5;
    private static final int[] MOST = {380, 420, 300, 34, 30};
    private static final int CUT = 16, WISPS = 9;
    /** The view's right and up, as the fireflies have them. */
    private static final float RX = 0.70710678f, RZ = -0.70710678f, UX = -0.44612f, UY = 0.77586f, UZ = -0.44612f;

    private static final class Wisp {
        /** Pools it may be seen over, {x, z}. */
        final List<float[]> homes = new ArrayList<>();
        float lit, seed;
    }

    private final BattleMap map;
    private final Node node = new Node("fens");
    private final Material solid;
    /** What grows in each square of the map, {kind, x, z}. */
    @SuppressWarnings("unchecked")
    private final List<float[]>[] things = new List[CUT * CUT];
    private final Geometry[] drawn = new Geometry[CUT * CUT];
    private final int[] stages = new int[CUT * CUT];
    private final int[] counts = new int[KINDS];
    private final List<Wisp> wisps = new ArrayList<>();
    private final Geometry lights;
    private final FloatBuffer pos = BufferUtils.createFloatBuffer(WISPS * 3 * 14 * 9), col = BufferUtils.createFloatBuffer(WISPS * 3 * 14 * 12);
    private boolean laid;

    public Fens(AssetManager assets, BattleMap map) {
        this.map = map;
        solid = BridgeMesh.timber(assets, false);
        java.util.Arrays.fill(stages, -1);
        Mesh mesh = new Mesh();
        pos.put(new float[9]).flip();
        col.put(new float[12]).flip();
        mesh.setBuffer(VertexBuffer.Type.Position, 3, pos);
        mesh.setBuffer(VertexBuffer.Type.Color, 4, col);
        mesh.updateBound();
        Material m = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
        m.setBoolean("VertexColor", true);
        m.getAdditionalRenderState().setBlendMode(RenderState.BlendMode.AlphaAdditive);
        m.getAdditionalRenderState().setDepthWrite(false);
        m.getAdditionalRenderState().setFaceCullMode(RenderState.FaceCullMode.Off);
        lights = new Geometry("wisps", mesh);
        lights.setMaterial(m);
        lights.setQueueBucket(RenderQueue.Bucket.Transparent);
        lights.setCullHint(com.jme3.scene.Spatial.CullHint.Always);
        node.attachChild(lights);
    }

    public Node node() {
        return node;
    }

    /** For tests: rushes, sedge, lilies, logs, snags, wisps, corners. */
    public int[] counts() {
        int[] n = java.util.Arrays.copyOf(counts, KINDS + 2);
        n[KINDS] = wisps.size();
        for (Geometry g : drawn) {
            n[KINDS + 1] += g == null ? 0 : g.getMesh().getVertexCount();
        }
        return n;
    }

    /** For tests: where so many of a kind are, {kind, x, z}; the homes of the wisps for the kind after the last. */
    public List<float[]> places(int kind) {
        List<float[]> out = new ArrayList<>();
        if (kind == KINDS) {
            for (Wisp w : wisps) {
                out.add(new float[]{kind, w.homes.get(0)[0], w.homes.get(0)[1]});
            }
            return out;
        }
        for (List<float[]> l : things) {
            for (float[] t : l == null ? new ArrayList<float[]>() : l) {
                if (t[0] == kind) {
                    out.add(t);
                }
            }
        }
        return out;
    }

    public void light(float time, ColorRGBA tint, float clouds, float mist, Wind air, float snow, float wet, float blaze) {
        BridgeMesh.light(solid, time, tint, clouds, mist, air, snow, wet, blaze);
    }

    public void fires(Vector4f[] fires, int count) {
        BridgeMesh.fires(solid, fires, count);
    }

    /** @param through how far into the season it is, 0..1 */
    public void update(Settlements settlements, GameClock.Season season, float through) {
        if (!laid) {
            laid = true;
            find(settlements);
        }
        int stage = season.ordinal() * 2 + (through < 0.5f ? 0 : 1);
        for (int k = 0; k < things.length; k++) {
            if (things[k] == null || stages[k] == stage) {
                continue;
            }
            boolean first = stages[k] < 0;
            stages[k] = stage;
            Carpentry c = new Carpentry();
            for (float[] t : things[k]) {
                grow(c, (int) t[0], t[1], t[2], stage);
            }
            if (drawn[k] == null) {
                drawn[k] = BridgeMesh.unpicked("fen", solid);
                node.attachChild(drawn[k]);
            }
            drawn[k].setMesh(c.mesh());
            drawn[k].updateModelBound();
            if (!first) {
                // One square a frame.
                return;
            }
        }
    }

    // ----------------------------------------------------------------- siting

    private static float hash(float a, float b, int k) {
        return Churchyards.hash(a, b, k);
    }

    /** What may grow at a place, or -1. */
    private int kind(int x, int z) {
        float bog = map.marshAt(x, z);
        if (bog < 0.45f) {
            return -1;
        }
        float low = TerrainTexture.hollow(x, z), h = hash(x, z, 201);
        boolean deep = bog > 0.72f;
        if (deep && low > 0.665f) {
            return h < 0.10f ? LOG : LILY;
        }
        if (deep && low > 0.585f) {
            return h < 0.02f ? SNAG : h < 0.05f ? LOG : RUSH;
        }
        return low < 0.56f ? h < 0.012f ? SNAG : SEDGE : -1;
    }

    private void find(Settlements settlements) {
        int[] may = new int[KINDS];
        List<float[]> pools = new ArrayList<>(), all = new ArrayList<>();
        for (int z = 5; z < BattleMap.VERTS - 5; z++) {
            for (int x = 5; x < BattleMap.VERTS - 5; x++) {
                int k = kind(x, z);
                if (k < 0 || map.isWater(x, z) || map.riverDepthAt(x, z) > 0.01f || map.tracks().roadAt(x, z) > 0.05f || map.reservedAt(x, z) || map.onCauseway(x, z, 2.2f) || map.landmarks().occupied(x, z, 2f) || !far(x, z, settlements)) {
                    continue;
                }
                may[k]++;
                all.add(new float[]{k, x, z});
                if (k == LILY) {
                    pools.add(new float[]{x, z});
                }
            }
        }
        float[] often = {0.42f, 0.10f, 0.45f, 0.10f, 0.35f};
        for (float[] t : all) {
            int k = (int) t[0];
            // Spread over all of it where there is more than enough.
            if (hash(t[1], t[2], 202) > Math.min(often[k], MOST[k] / (float) may[k])) {
                continue;
            }
            float x = t[1] + 0.8f * (hash(t[1], t[2], 203) - 0.5f), z = t[2] + 0.8f * (hash(t[1], t[2], 204) - 0.5f);
            int q = Math.min(CUT - 1, (int) (z * CUT / BattleMap.VERTS)) * CUT + Math.min(CUT - 1, (int) (x * CUT / BattleMap.VERTS));
            if (things[q] == null) {
                things[q] = new ArrayList<>();
            }
            things[q].add(new float[]{k, x, z});
            counts[k]++;
        }
        for (int k = 0; k < pools.size() && wisps.size() < WISPS; k++) {
            float[] p = pools.get((int) (((long) k * 7919 + 13) % pools.size()));
            boolean free = true;
            for (Wisp w : wisps) {
                free &= Math.hypot(w.homes.get(0)[0] - p[0], w.homes.get(0)[1] - p[1]) > 26;
            }
            if (!free) {
                continue;
            }
            Wisp w = new Wisp();
            w.seed = hash(p[0], p[1], 205);
            w.homes.add(p);
            for (int j = 0; j < pools.size() && w.homes.size() < 4; j++) {
                float[] o = pools.get((int) (((long) j * 6151 + 5) % pools.size()));
                double d = Math.hypot(o[0] - p[0], o[1] - p[1]);
                if (d > 4 && d < 13) {
                    w.homes.add(o);
                }
            }
            wisps.add(w);
        }
    }

    private static boolean far(float x, float z, Settlements settlements) {
        for (Settlement s : settlements.all()) {
            if (Math.abs(s.x - x) < s.radius + 6f && Math.abs(s.z - z) < s.radius + 6f && Math.hypot(s.x - x, s.z - z) < s.radius + 6f) {
                return false;
            }
        }
        return true;
    }

    // ---------------------------------------------------------------- growing

    /** @param stage half seasons from the beginning of spring, 0..7 */
    private void grow(Carpentry c, int kind, float x, float z, int stage) {
        float g = map.groundAt(x, z), own = hash(x, z, 211);
        switch (kind) {
            case RUSH:
                rushes(c, x, g, z, own, stage);
                break;
            case SEDGE:
                sedge(c, x, g, z, own, stage);
                break;
            case LILY:
                lilies(c, x, g, z, own, stage);
                break;
            case LOG:
                log(c, x, g, z, own);
                break;
            default:
                snag(c, x, g, z, own);
        }
    }

    private static final int[] GREEN = {0x9A9A70, 0x8A9A6A, 0x819662, 0x849462, 0x9C9866, 0xAC9C6E, 0xB0A07C, 0xA89A7E};

    private void rushes(Carpentry c, float x, float g, float z, float own, int stage) {
        float up = stage == 0 ? 0.62f : stage == 1 ? 0.85f : 1f;
        int leaves = stage >= 6 ? 5 : 8, stems = 2 + (int) (2.99f * own);
        for (int k = 0; k < leaves; k++) {
            float h = hash(x + k, z, 212), a = k * 2.4f + own * 6f, d = 0.10f + 0.16f * h, px = x + (float) Math.cos(a) * d, pz = z + (float) Math.sin(a) * d, high = (1.25f + 0.75f * h) * up;
            c.leaf(px, g - 0.03f, pz, (float) Math.cos(a), (float) Math.sin(a), 0.35f + 0.35f * h, 0.045f, high * 1.35f, -high * 0.95f + 0.45f * h, h, Carpentry.dye(GREEN[stage], 0.82f + 0.35f * h));
        }
        if (stage < 2) {
            return;
        }
        for (int k = 0; k < stems; k++) {
            float h = hash(x, z + k, 213), a = k * 2.1f + own * 9f, d = 0.16f * h, px = x + (float) Math.cos(a) * d, pz = z + (float) Math.sin(a) * d, high = 1.75f + 0.60f * h, tx = px + 0.16f * (h - 0.5f), tz = pz + 0.16f * (own - 0.5f);
            c.log(px, g - 0.05f, pz, tx, g + high, tz, 0.018f, 0.014f, Carpentry.ROPE, h, Carpentry.dye(GREEN[stage], 0.95f), 0f, 0f, 0f);
            // Brown velvet; by the end of the winter half of it has blown away.
            float thick = stage == 7 ? 0.034f : 0.052f;
            c.log(tx, g + high - 0.02f, tz, tx, g + high + 0.30f, tz, thick, thick * 0.92f, Carpentry.CAP, h, Carpentry.dye(stage >= 6 ? 0x9A8266 : 0x6E4A30, 0.9f + 0.25f * h), 0f, 0f, 0f);
            c.log(tx, g + high + 0.30f, tz, tx, g + high + 0.46f, tz, 0.012f, 0.004f, Carpentry.ROPE, h, Carpentry.dye(0x9A8A5E, 1f), 0f, 0f, 0f);
        }
    }

    private void sedge(Carpentry c, float x, float g, float z, float own, int stage) {
        float[] peat = Carpentry.dye(0x7C6C54, 1f), rgb = Carpentry.dye(GREEN[stage], 0.95f);
        float r = 0.24f + 0.16f * own, up = 0.16f + 0.14f * own;
        c.mound(x, g - 0.02f, z, 1f, 0f, r, r * 0.9f, up, own, rgb, peat, 0.25f);
        for (int k = 0; k < 13; k++) {
            float h = hash(x + k, z, 214), a = k * 2.39996f + own * 5f, d = r * 0.35f * h;
            c.leaf(x + (float) Math.cos(a) * d, g + up * 0.75f, z + (float) Math.sin(a) * d, (float) Math.cos(a), (float) Math.sin(a), 0.38f + 0.28f * h, 0.026f, 0.78f + 0.40f * h, 0.12f, h, Carpentry.dye(GREEN[stage], 0.80f + 0.40f * h));
        }
    }

    private void lilies(Carpentry c, float x, float g, float z, float own, int stage) {
        if (stage == 0 || stage >= 5) {
            return;
        }
        int n = stage == 1 ? 2 : 3 + (int) (2.99f * own);
        for (int k = 0; k < n; k++) {
            float h = hash(x + k, z, 215), a = k * 2.39996f + own * 6f, d = k == 0 ? 0f : 0.26f + 0.24f * h, px = x + (float) Math.cos(a) * d, pz = z + (float) Math.sin(a) * d;
            // Only as far as the water goes.
            if (TerrainTexture.hollow(px, pz) < 0.648f || map.isWater(Math.round(px), Math.round(pz))) {
                continue;
            }
            c.pad(px, map.groundAt(px, pz) + 0.045f + 0.006f * k, pz, 0.17f + 0.11f * h, a + h * 5f, h, Carpentry.dye(stage == 4 ? 0x9A8E4C : h < 0.2f ? 0x8A7E50 : 0x748C66, 0.88f + 0.28f * h));
            if (k == 1 && (stage == 2 || stage == 3) && own < 0.62f) {
                float fx = px + 0.16f, fz = pz + 0.10f, y = map.groundAt(fx, fz) + 0.07f;
                int petal = own < 0.42f ? 0xF2EEE4 : 0xE8C860;
                for (int ring = 0; ring < 2; ring++) {
                    for (int q = 0; q < 6; q++) {
                        double b = q * Math.PI / 3 + ring * 0.52;
                        c.leaf(fx, y, fz, (float) Math.cos(b), (float) Math.sin(b), 0.15f - 0.045f * ring, 0.040f, 0.10f + 0.07f * ring, 0f, 0.5f, Carpentry.dye(petal, 1f));
                    }
                }
                c.log(fx, y, fz, fx, y + 0.06f, fz, 0.030f, 0.022f, Carpentry.CAP, 0.5f, Carpentry.dye(0xD8A838, 1f), 0f, 0f, 0f);
            }
        }
    }

    /** A trunk that has lain in the water for years, moss along the top of it and shelves of fungus. */
    private void log(Carpentry c, float x, float g, float z, float own) {
        float a = own * 6.28f, dx = (float) Math.cos(a), dz = (float) Math.sin(a), half = 0.9f + 0.8f * hash(x, z, 216), r = 0.17f + 0.09f * own;
        float x0 = x - dx * half, z0 = z - dz * half, x1 = x + dx * half, z1 = z + dz * half, y0 = map.groundAt(x0, z0) - r * 0.35f, y1 = map.groundAt(x1, z1) + r * 0.45f;
        int since = c.corners();
        c.log(x0, y0, z0, x1, y1, z1, r, r * 0.8f, Carpentry.LOG, own, Carpentry.dye(0x7A6A56, 0.95f), 0f, 0.03f, 0f);
        c.soak(since, g + 0.02f);
        c.log(x + dx * 0.2f, (y0 + y1) / 2f, z + dz * 0.2f, x + dx * 0.55f - dz * 0.4f, (y0 + y1) / 2f + 0.55f, z + dz * 0.55f + dx * 0.4f, r * 0.42f, 0.02f, Carpentry.LOG, 0.4f, Carpentry.dye(0x7A6A56, 1f), 0f, 0.04f, 0f);
        for (int k = 0; k < 3; k++) {
            float t = -0.5f + 0.42f * k, h = hash(x + k, z, 217);
            c.cap(x + dx * half * t - dz * r * 0.75f, y0 + (y1 - y0) * (t + 1f) / 2f + r * 0.35f, z + dz * half * t + dx * r * 0.75f, 0.09f + 0.04f * h, 0.05f, h, Carpentry.dye(0xC8A884, 0.95f + 0.1f * h), 0f);
        }
    }

    /** A tree the fen has drowned: no bark, no crown, the top of it gone. */
    private void snag(Carpentry c, float x, float g, float z, float own) {
        float high = 2.3f + 2.2f * own, lean = 0.55f * (hash(x, z, 218) - 0.5f), lz = 0.55f * (hash(x, z, 219) - 0.5f), r = 0.17f + 0.07f * own, mid = high * 0.55f;
        float[] rgb = Carpentry.dye(0xBDB5A6, 0.86f + 0.2f * own);
        float mx = x + lean * 0.4f, mz = z + lz * 0.4f, tx = x + lean, tz = z + lz;
        c.log(x, g - 0.25f, z, mx, g + mid, mz, r * 1.25f, r * 0.85f, Carpentry.LOG, own, rgb, 0.8f, 0.03f, 0f);
        c.log(mx, g + mid, mz, tx, g + high, tz, r * 0.85f, r * 0.42f, Carpentry.LOG, own * 0.7f, rgb, 0.8f, 0.03f, 0f);
        c.log(tx, g + high, tz, tx + 0.05f, g + high + 0.28f, tz - 0.03f, r * 0.34f, 0.012f, Carpentry.PLANK, 0.3f, rgb, 0f, 0f, 0f);
        for (int k = 0; k < 5; k++) {
            float h = hash(x + k, z, 220), t = 0.38f + 0.13f * k, a = k * 2.39996f + own * 7f, len = (0.95f - 0.11f * k) * (0.6f + 0.6f * h), bx = x + lean * t, bz = z + lz * t, by = g + high * t, ex = bx + (float) Math.cos(a) * len, ez = bz + (float) Math.sin(a) * len, ey = by + len * (0.25f + 0.5f * h);
            c.log(bx, by, bz, ex, ey, ez, r * 0.36f, 0.022f, Carpentry.LOG, h, rgb, 0.8f, 0.05f, 0f);
            if (h > 0.35f) {
                c.log(bx + (ex - bx) * 0.6f, by + (ey - by) * 0.6f, bz + (ez - bz) * 0.6f, ex - (float) Math.sin(a) * 0.3f, ey + 0.32f * h, ez + (float) Math.cos(a) * 0.3f, 0.026f, 0.008f, Carpentry.LOG, h, rgb, 0.8f, 0f, 0f);
            }
        }
        for (int k = 0; k < 4; k++) {
            // Its roots stand out of the mire.
            double a = k * Math.PI / 2 + own * 5;
            float ex = x + (float) Math.cos(a) * 0.62f, ez = z + (float) Math.sin(a) * 0.62f;
            c.log(x, g + 0.20f, z, ex, map.groundAt(ex, ez) - 0.06f, ez, r * 0.6f, 0.04f, Carpentry.LOG, 0.2f * k, rgb, 0.5f, 0.05f, 0f);
        }
    }

    // --------------------------------------------------------- the night lights

    /**
     * @param many  0 none .. 1 a still, warm, dark night
     * @param blaze how much brighter than by day light is drawn
     * @return those alight, {x, height of the ground, z, how bright}
     */
    List<float[]> wander(List<Warband> bands, float time, float seconds, float many, float blaze, float cx, float cz, float reach) {
        List<float[]> lit = new ArrayList<>();
        pos.clear();
        col.clear();
        for (Wisp w : wisps) {
            // Over one pool for a while, then out, and alight again over another.
            float turn = time / 19f + w.seed * 7f, part = turn - (float) Math.floor(turn);
            float[] h = w.homes.get((int) (Math.floor(turn) % w.homes.size()));
            float shows = Math.min(1f, Math.min(part, 1f - part) * 7f);
            boolean near = Math.hypot(h[0] - cx, h[1] - cz) < reach;
            boolean shy = !near || Haunts.troubled(bands, h[0], h[1], 11f);
            w.lit = Math.max(0f, Math.min(1f, w.lit + (shy ? -1.4f : 0.5f) * seconds));
            float bright = shows * w.lit * many;
            if (bright < 0.01f) {
                continue;
            }
            float a = w.seed * 40f, x = h[0] + 1.7f * (float) Math.sin(time * 0.31f + a) + 0.5f * (float) Math.sin(time * 0.83f + a * 2f), z = h[1] + 1.7f * (float) Math.cos(time * 0.27f + a * 1.3f) + 0.5f * (float) Math.cos(time * 0.71f + a);
            float g = map.elevationAt(x, z), y = g + 1.05f + 0.35f * (float) Math.sin(time * 0.6f + a), waver = 0.86f + 0.14f * (float) Math.sin(time * 5.3f + a * 3f) * (float) Math.sin(time * 3.1f + a);
            lit.add(new float[]{x, g, z, bright});
            float b = blaze * bright * waver;
            disc(x, y, z, 1.05f, 0.95f, 0f, 0f, 0.10f * b, 0.42f * b, 0.40f * b, 0.55f, time, false);
            disc(x, y, z, 0.17f, 0.21f, 0.34f, time * 4.1f + a, 0.55f * b, 1.05f * b, 0.95f * b, 1f, time, false);
            // And its light on the water under it.
            disc(x, g + 0.10f, z, 1.5f, 1.5f, 0f, 0f, 0.05f * b, 0.24f * b, 0.22f * b, 0.8f, time, true);
        }
        if (lit.isEmpty()) {
            lights.setCullHint(com.jme3.scene.Spatial.CullHint.Always);
            return lit;
        }
        pos.flip();
        col.flip();
        Mesh m = lights.getMesh();
        m.getBuffer(VertexBuffer.Type.Position).updateData(pos);
        m.getBuffer(VertexBuffer.Type.Color).updateData(col);
        m.updateCounts();
        m.updateBound();
        lights.updateModelBound();
        lights.setCullHint(com.jme3.scene.Spatial.CullHint.Inherit);
        return lit;
    }

    /** A soft round light, bright in the middle; {@code tongue} draws it out upward to a flickering point. */
    private void disc(float x, float y, float z, float wide, float high, float tongue, float flicker, float r, float g, float b, float a, float time, boolean flat) {
        int round = 14;
        for (int k = 0; k < round; k++) {
            put(x, y, z, r, g, b, a);
            for (int e = 0; e < 2; e++) {
                double t = (k + e) % round * Math.PI * 2 / round;
                float side = (float) Math.cos(t) * wide, up = (float) Math.sin(t) * high;
                if (up > 0f && tongue > 0f) {
                    float s = up / high;
                    up += tongue * s * s * s;
                    side = side * (1f - 0.45f * s) + 0.07f * s * (float) Math.sin(flicker);
                }
                if (flat) {
                    put(x + side, y, z + up, 0f, 0f, 0f, 0f);
                } else {
                    put(x + RX * side + UX * up, y + UY * up, z + RZ * side + UZ * up, r * 0.4f, g * 0.6f, b * 0.7f, 0f);
                }
            }
        }
    }

    private void put(float x, float y, float z, float r, float g, float b, float a) {
        // Drawn a little toward the eye, clear of the rushes and the ground.
        pos.put(x + 0.10f).put(y + 0.11f).put(z + 0.10f);
        col.put(r).put(g).put(b).put(a);
    }
}
