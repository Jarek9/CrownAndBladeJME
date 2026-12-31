package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Settlement;
import com.crownandblade.world.Unit;
import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector4f;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * The jetty of a village by the water, and what lies about it: barrels and
 * baskets of fish, a coil of rope, nets hung up to dry.
 *
 * It stands where the fishers already go down to the shore, if the water is
 * open enough there; a village known for its fishing may have two. Nothing
 * depends on it: boats lie where they always did.
 */
public final class Jetties {

    private static final int PLANK = 0xA8967A, PILE = 0x6E5E4C, STAVE = 0x86643E, IRON = 0x3A3834, HEMP = 0xB49C6C, WICKER = 0xA5854E, POLE = 0x8E7658, NET = 0x6A6250, FISH = 0xB4BEC4;
    private static final float TX = 0.5487f, TY = 0.6310f, TZ = 0.5487f, WIDE = 0.82f;

    static final class Jetty {
        final Settlement village;
        /** Its foot on the bank, the way out over the water, how far it goes, and how high the deck is. */
        final float x, z, ox, oz, length, deck;
        /** Heads of piles the gulls sit on: {x, y, z} from the foot, y over the water. */
        final List<float[]> heads = new ArrayList<>();
        float water;
        /** Where nets hang: {x, z}, and he who mends them stands before them; null for no room. */
        float[] rack;
        /** The angler: how far he is there; and the mender. */
        float angler, mender;

        Jetty(Settlement village, float x, float z, float ox, float oz, float length, float deck) {
            this.village = village;
            this.x = x;
            this.z = z;
            this.ox = ox;
            this.oz = oz;
            this.length = length;
            this.deck = deck;
        }

        float[] at(float out, float aside) {
            return new float[]{x + ox * out - oz * aside, z + oz * out + ox * aside};
        }
    }

    private final BattleMap map;
    private final Node node = new Node("jetties");
    private final Material solid, water;
    private final Geometry timber, foam;
    private final Map<Settlement, List<Jetty>> all = new IdentityHashMap<>();
    /** Where the boats lie: a village's own reckoning of it, only to keep clear of them. */
    private final Landing landing = new Landing();
    private int stamp = -1;

    public Jetties(AssetManager assets, BattleMap map) {
        this.map = map;
        solid = BridgeMesh.timber(assets, false);
        water = BridgeMesh.timber(assets, true);
        timber = BridgeMesh.unpicked("jetties", solid);
        foam = BridgeMesh.unpicked("jetty-foam", water);
        foam.setQueueBucket(RenderQueue.Bucket.Transparent);
        node.attachChild(timber);
        node.attachChild(foam);
    }

    public Node node() {
        return node;
    }

    List<Jetty> of(Settlement s) {
        return all.getOrDefault(s, java.util.Collections.emptyList());
    }

    /** For tests: jetties, racks of nets, corners. */
    public int[] counts() {
        int n = 0, r = 0;
        for (List<Jetty> l : all.values()) {
            n += l.size();
            for (Jetty j : l) {
                r += j.rack == null ? 0 : 1;
            }
        }
        return new int[]{n, r, timber.getMesh().getVertexCount() + foam.getMesh().getVertexCount()};
    }

    public void light(float time, ColorRGBA tint, float clouds, float mist, Wind air, float snow, float wet, float blaze) {
        BridgeMesh.light(solid, time, tint, clouds, mist, air, snow, wet, blaze);
        BridgeMesh.light(water, time, tint, clouds, mist, air, snow, wet, blaze);
    }

    public void fires(Vector4f[] fires, int count) {
        BridgeMesh.fires(solid, fires, count);
    }

    /** Builds them, the first time and when a village has found another shore. */
    public void update(List<Settlement> villages) {
        int now = 1;
        for (Settlement s : villages) {
            now = now * 31 + s.shores.size();
        }
        if (now == stamp) {
            return;
        }
        stamp = now;
        Carpentry c = new Carpentry(), f = new Carpentry();
        for (Settlement s : villages) {
            List<Jetty> had = all.computeIfAbsent(s, k -> new ArrayList<>());
            had.clear();
            Settlement.House hall = s.hall();
            int most = hall != null && hall.trade == Settlement.Craft.FISHING ? 2 : 1;
            for (float[] spot : s.shores) {
                Jetty j = had.size() < most ? site(s, spot[0], spot[1], had) : null;
                if (j != null) {
                    had.add(j);
                    draw(c, f, j);
                }
            }
        }
        timber.setMesh(c.mesh());
        timber.updateModelBound();
        foam.setMesh(f.mesh());
        foam.updateModelBound();
    }

    private boolean wet(float x, float z) {
        return SettlementMesh.afloat(map, x, z);
    }

    /** Room for one at a place the fishers go to, or null: straight out over open, still water. */
    private Jetty site(Settlement s, float x, float z, List<Jetty> had) {
        for (Jetty o : had) {
            if (Math.hypot(o.x - x, o.z - z) < 16) {
                return null;
            }
        }
        float[] best = null;
        float most = 0f;
        for (int k = 0; k < 32; k++) {
            double a = k * Math.PI / 16;
            float ox = (float) Math.cos(a), oz = (float) Math.sin(a);
            // Where the bank ends that way.
            float edge = -1.5f;
            while (edge < 2f && !wet(x + ox * edge, z + oz * edge)) {
                edge += 0.25f;
            }
            if (edge >= 2f || wet(x + ox * (edge - 1.6f), z + oz * (edge - 1.6f))) {
                continue;
            }
            float out = edge;
            while (out < edge + 9f && wet(x + ox * (out + 1f), z + oz * (out + 1f)) && wet(x + ox * out - oz * 1.8f, z + oz * out + ox * 1.8f)
                    && wet(x + ox * out + oz * 1.8f, z + oz * out - ox * 1.8f) && map.riverDepthAt(x + ox * out, z + oz * out) < 0.05f) {
                out += 0.5f;
            }
            float run = out - edge;
            if (run > most) {
                most = run;
                best = new float[]{ox, oz, edge};
            }
        }
        if (best == null || most < 5f) {
            return null;
        }
        float fx = x + best[0] * (best[2] - 1.2f), fz = z + best[1] * (best[2] - 1.2f), length = 1.2f + Math.min(6.2f, most - 0.8f);
        float level = SettlementMesh.surface(map, fx + best[0] * 4f, fz + best[1] * 4f), bank = map.groundAt(fx, fz);
        if (bank - level > 1.8f) {
            return null;
        }
        Jetty j = new Jetty(s, fx, fz, best[0], best[1], length, level + 0.50f);
        j.water = level;
        List<Landing.Berth> berths = landing.of(s, map, 0f);
        for (Landing.Berth b : berths) {
            float out = (b.x - fx) * j.ox + (b.z - fz) * j.oz, aside = Math.abs((b.z - fz) * j.ox - (b.x - fx) * j.oz);
            if (!b.ashore && out > 0f && out < length + 1f && aside < 1.7f) {
                return null;
            }
        }
        for (int n = 0; n < 32 && j.rack == null; n++) {
            float side = n % 2 == 0 ? 1f : -1f, along = 2.4f + 0.7f * (n / 2 % 8);
            float[] r = j.at(n < 16 ? -1.7f : -2.9f, along * side);
            boolean room = map.landmarks().near(com.crownandblade.world.Landmarks.Kind.SHRINE, r[0], r[1], 4f) == null && map.tracks().roadAt(r[0], r[1]) < 0.1f;
            for (int k = 0; k < 6; k++) {
                double a = k * Math.PI / 3;
                float px = r[0] + (float) Math.cos(a) * 1.45f, pz = r[1] + (float) Math.sin(a) * 1.45f;
                room &= Unit.passable(map, px, pz, false) && !wet(px, pz) && Math.abs(map.groundAt(px, pz) - map.groundAt(r[0], r[1])) < 0.95f && !map.reservedAt(px, pz);
            }
            for (Landing.Berth b : berths) {
                room &= Math.hypot(b.x - r[0], b.z - r[1]) > 3.2;
            }
            for (Settlement.House h : s.houses) {
                room &= Math.hypot(h.x - r[0], h.z - r[1]) > 4.2;
            }
            for (Settlement.Field f : s.fields) {
                room &= Math.hypot(f.x - r[0], f.z - r[1]) > Math.max(f.halfWidth, f.halfDepth) + 1.6;
            }
            if (room) {
                j.rack = r;
            }
        }
        return j;
    }

    // --------------------------------------------------------------- drawing

    private static float hash(float a, float b, int k) {
        return Churchyards.hash(a, b, k);
    }

    /** The deck's height so far out: up or down from the bank over the first steps. */
    static float deckAt(BattleMap map, Jetty j, float out) {
        float k = Math.max(0f, Math.min(1f, out / 1.4f)), bank = map.groundAt(j.x, j.z) + 0.05f;
        return bank + (j.deck - bank) * k;
    }

    private void draw(Carpentry c, Carpentry f, Jetty j) {
        float own = hash(j.x, j.z, 1), ax = -j.oz, az = j.ox;
        int rows = Math.max(3, Math.round((j.length - 1.4f) / 1.55f) + 1);
        for (int k = 0; k < rows; k++) {
            float out = 1.4f + (j.length - 1.6f) * k / (rows - 1f);
            for (int side = -1; side <= 1; side += 2) {
                float h0 = hash(j.x + k, j.z, 3 + side), up = j.deck + (k == rows - 1 || h0 > 0.55f ? 0.62f + 0.36f * h0 : -0.06f), r = 0.120f + 0.030f * h0;
                float[] p = j.at(out, side * (WIDE + 0.06f));
                c.log(p[0] + ax * side * 0.05f, j.water - 0.6f, p[1] + az * side * 0.05f, p[0], up, p[1], r * 1.05f, r * 0.92f, Carpentry.PILE, h0, Carpentry.dye(PILE, 0.9f + 0.25f * h0), 0f, 0.012f, j.water);
                if (up > j.deck) {
                    j.heads.add(new float[]{p[0] - j.x, up - j.water, p[1] - j.z});
                    if (k == rows - 1 && side > 0) {
                        // The painter's end round the last of them.
                        for (int q = 0; q < 3; q++) {
                            c.log(p[0], j.deck + 0.10f + 0.05f * q, p[1], p[0], j.deck + 0.145f + 0.05f * q, p[1], r + 0.022f, r + 0.022f, Carpentry.ROPE, 0.2f * q + 0.1f, Carpentry.dye(HEMP, 0.95f), 0f, 0f, 0f);
                        }
                    }
                }
                if (wet(p[0], p[1])) {
                    lay(f, p[0], p[1], j.ox, j.oz, -0.42f, 0.42f, 0.42f, -1f, 1f, Carpentry.COLLAR + h0, new float[]{0.72f, 0.80f, 0.82f}, 0.30f);
                }
            }
            float[] a = j.at(out, -WIDE - 0.12f), b = j.at(out, WIDE + 0.12f);
            c.log(a[0], j.deck - 0.17f, a[1], b[0], j.deck - 0.17f, b[1], 0.070f, 0.066f, Carpentry.LOG, hash(a[0], a[1], 6), Carpentry.dye(POLE, 0.9f), 0f, 0.006f, 0f);
        }
        for (int side = -1; side <= 1; side += 2) {
            float[] a = j.at(0.5f, side * 0.56f), b = j.at(j.length, side * 0.56f), m = j.at(1.4f, side * 0.56f);
            c.log(a[0], deckAt(map, j, 0.5f) - 0.09f, a[1], m[0], j.deck - 0.09f, m[1], 0.055f, 0.055f, Carpentry.LOG, own, Carpentry.dye(POLE, 0.9f), 0f, 0f, 0f);
            c.log(m[0], j.deck - 0.09f, m[1], b[0], j.deck - 0.09f, b[1], 0.058f, 0.050f, Carpentry.LOG, own, Carpentry.dye(POLE, 0.9f), 0f, 0.008f, 0f);
        }
        int boards = Math.round(j.length / 0.235f);
        for (int i = 0; i < boards; i++) {
            float h0 = hash(j.x + i, j.z, 11), h1 = hash(j.x, j.z + i, 12);
            if (h0 > 0.965f && i > 8) {
                // One has gone and nobody has seen to it.
                continue;
            }
            float out = (i + 0.5f) * j.length / boards, y = deckAt(map, j, out), rise = (deckAt(map, j, out + 0.1f) - deckAt(map, j, out - 0.1f)) * 0.55f, turn = (h0 - 0.5f) * 0.06f;
            float[] p = j.at(out, 0.05f * (h1 - 0.5f));
            float dx = ax + j.ox * turn, dz = az + j.oz * turn, l = (float) Math.hypot(dx, dz);
            c.plank(p[0], y - 0.028f, p[1], j.ox, j.oz, dx / l, dz / l, 0.105f, WIDE + 0.07f + 0.05f * h1, 0.028f, rise, h0, Carpentry.dye(PLANK, 0.76f + 0.32f * h1), 0.55f);
        }
        // The shadow under it.
        for (int k = 0; k < 6; k++) {
            float s0 = 1.2f + (j.length - 1.2f) * k / 6f, s1 = 1.2f + (j.length - 1.2f) * (k + 1) / 6f;
            lay(f, j.x - 0.30f, j.z - 0.42f, j.ox, j.oz, s0, s1, WIDE * 1.35f, 0f, 0f, Carpentry.SHADOW, new float[3], 0.34f);
        }
        clutter(c, j);
        if (j.rack != null) {
            nets(c, j);
        }
    }

    private void lay(Carpentry f, float x, float z, float dx, float dz, float from, float to, float wide, float v0, float v1, float what, float[] rgb, float a) {
        for (int k = 0; k < 6; k++) {
            float p = k == 1 || k == 2 || k == 4 ? 1f : -1f, t = k == 2 || k == 4 || k == 5 ? 1f : 0f, s = from + (to - from) * t;
            float px = x + dx * s - dz * p * wide, pz = z + dz * s + dx * p * wide, y = SettlementMesh.surface(map, px, pz) + 0.05f;
            f.corner(px + TX * 0.1f, y + TY * 0.1f, pz + TZ * 0.1f, 0f, 1f, 0f, p, v0 + (v1 - v0) * t, what, 0f, rgb, a);
        }
    }

    /** Barrels and a basket on the deck, more of them on the bank. */
    private void clutter(Carpentry c, Jetty j) {
        float h = hash(j.x, j.z, 21);
        float[] a = j.at(j.length - 1.15f, h < 0.5f ? 0.44f : -0.44f);
        basket(c, a[0], j.deck, a[1], 0.27f, h, true);
        float side = h < 0.5f ? 1f : -1f;
        for (int k = 0; k < 4; k++) {
            float h0 = hash(j.x + k, j.z, 23);
            float[] p = j.at(-0.35f - 0.64f * (k / 2) - 0.1f * h0, side * (1.50f + 0.68f * (k % 2)));
            if (wet(p[0], p[1])) {
                continue;
            }
            float g = map.groundAt(p[0], p[1]);
            if (k < 2 || h0 < 0.4f) {
                c.barrel(p[0], g, p[1], 0.290f, 0.80f, h0, Carpentry.dye(STAVE, 0.85f + 0.3f * h0), Carpentry.dye(IRON, 1f));
            } else {
                basket(c, p[0], g, p[1], 0.30f, h0, h0 < 0.75f);
            }
        }
        // A coil of rope.
        float[] r = j.at(2.0f, -side * 0.50f);
        int since = c.corners();
        for (int k = 0; k < 3; k++) {
            float y = j.deck + 0.02f + 0.045f * k, w = 0.15f - 0.018f * k;
            for (int e = 0; e < 9; e++) {
                double t0 = e * Math.PI * 2 / 9, t1 = (e + 1) * Math.PI * 2 / 9;
                c.log(r[0] + (float) Math.cos(t0) * w, y, r[1] + (float) Math.sin(t0) * w, r[0] + (float) Math.cos(t1) * w, y, r[1] + (float) Math.sin(t1) * w, 0.024f, 0.024f, Carpentry.ROPE, 0.3f,
                        Carpentry.dye(HEMP, 1f), 0f, 0f, 0f);
            }
        }
        c.grow(since, r[0], j.deck, r[1], 1.5f);
    }

    static void basket(Carpentry c, float x, float y, float z, float r, float own, boolean full) {
        c.log(x, y, z, x, y + r * 1.25f, z, r * 0.78f, r, Carpentry.ROPE, own, Carpentry.dye(WICKER, 0.9f + 0.2f * own), 0f, 0f, 0f);
        c.log(x, y + r * 1.18f, z, x, y + r * 1.32f, z, r * 1.07f, r * 1.07f, Carpentry.ROPE, own * 0.5f, Carpentry.dye(WICKER, 0.75f), 0f, 0f, 0f);
        float[] inside = Carpentry.dye(0x3A2E20, 1f);
        c.mound(x, y + r * 1.15f, z, 1f, 0f, r * 0.98f, r * 0.98f, 0.02f, own, inside, inside, 0f);
        for (int k = 0; full && k < 7; k++) {
            float a = k * 2.4f + own * 9f, d = r * 0.55f * (k % 3) / 2f, t = a * 1.7f;
            float[] fish = Carpentry.dye(FISH, 0.80f + 0.35f * hash(x + k, z, 31));
            c.mound(x + (float) Math.cos(a) * d, y + r * 1.22f + 0.018f * (k % 3), z + (float) Math.sin(a) * d, (float) Math.cos(t), (float) Math.sin(t), 0.115f, 0.032f, 0.045f, own, fish, fish, 0f, Carpentry.SCALES);
        }
    }

    /** Two forked poles with a third across them, and a net over it with its floats along the edge. */
    private void nets(Carpentry c, Jetty j) {
        float ax = -j.oz, az = j.ox, x = j.rack[0], z = j.rack[1], h0 = hash(x, z, 41);
        float[] wood = Carpentry.dye(POLE, 0.95f), net = Carpentry.dye(NET, 1f), cork = Carpentry.dye(0xB07A48, 1f);
        float top = 2.30f, half = 1.45f;
        float[] ends = new float[2];
        for (int e = 0; e < 2; e++) {
            float s = e * 2 - 1, px = x + ax * half * s, pz = z + az * half * s, g = map.groundAt(px, pz);
            ends[e] = g + top;
            c.log(px, g - 0.2f, pz, px, g + top - 0.03f, pz, 0.072f, 0.060f, Carpentry.LOG, 0.3f + 0.3f * e, wood, 0.6f, 0.01f, 0f);
            for (int q = -1; q <= 1; q += 2) {
                c.log(px, g + top - 0.06f, pz, px + j.ox * 0.12f * q, g + top + 0.14f, pz + j.oz * 0.12f * q, 0.044f, 0.034f, Carpentry.LOG, 0.5f, wood, 0.6f, 0f, 0f);
            }
        }
        c.log(x - ax * (half + 0.28f), ends[0] + 0.01f, z - az * (half + 0.28f), x + ax * (half + 0.28f), ends[1] + 0.01f, z + az * (half + 0.28f), 0.052f, 0.044f, Carpentry.LOG, h0, wood, 0.8f, 0.01f, 0f);
        int n = 14;
        for (int side = -1; side <= 1; side += 2) {
            float fall = side > 0 ? 1.80f : 1.20f;
            for (int k = 0; k < n; k++) {
                for (int d = 0; d < 5; d++) {
                    int[] q = {0, 0, 1, 0, 1, 1, 0, 0, 1, 1, 0, 1};
                    for (int v = 0; v < 6; v++) {
                        float t = (k + q[v * 2]) / (float) n, u = (d + q[v * 2 + 1]) / 5f, s = -half * 0.93f + 2f * half * 0.93f * t;
                        // It hangs in folds, lower between where it is gathered up.
                        float fold = 0.055f * (float) Math.sin(t * 19f + side) * u, low = fall * (1f + 0.13f * (float) Math.sin(t * 9f + h0 * 20f)), out = side * (0.045f + 0.16f * u) + fold;
                        float px = x + ax * s + j.ox * out, pz = z + az * s + j.oz * out, y = ends[0] + (ends[1] - ends[0]) * t + 0.03f - low * u;
                        c.corner(px, y, pz, j.ox * side * 0.8f, 0.6f, j.oz * side * 0.8f, s, low * u, Carpentry.NET + 0.5f, 9f, net, 0f);
                    }
                }
                if (k % 2 == 0 && side > 0) {
                    float t = (k + 0.5f) / n, s = -half * 0.93f + 2f * half * 0.93f * t, low = fall * (1f + 0.13f * (float) Math.sin(t * 9f + h0 * 20f)), out = 0.215f + 0.055f * (float) Math.sin(t * 19f + 1f);
                    float px = x + ax * s + j.ox * out, pz = z + az * s + j.oz * out, y = ends[0] + (ends[1] - ends[0]) * t + 0.03f - low;
                    c.log(px - ax * 0.035f, y, pz - az * 0.035f, px + ax * 0.035f, y, pz + az * 0.035f, 0.050f, 0.050f, Carpentry.STONE, 0.4f, cork, 0f, 0f, 0f);
                }
            }
        }
    }
}
