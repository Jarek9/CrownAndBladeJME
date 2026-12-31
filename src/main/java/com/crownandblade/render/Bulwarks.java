package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Faction;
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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * The palisade of a village, its gate, and what is brought against it: the
 * ladders and the ram, of solid wood to the measure of the people. Where
 * stakes stand, fall and are climbed is in Walls; this only shows it.
 */
public final class Bulwarks {

    private static final int OAK = 0xA8987C, FRESH = 0xDCCCA6, BOARD = 0xB4A388, SHINGLE = 0x9A9082, IRON = 0x6E6A64, GREY = 0xB4AEA2, HEMP = 0xC4B48E, TURF = 0x8A9660, EARTH = 0x9A8468, HORN = 0xDCD2B4;
    private static final int[] HIDES = {0xB8A48A, 0xA49078, 0xC4B49C, 0x988470};
    /** Places of the ring in one mesh, and the height of a stake up to its point. */
    private static final int ARC = 6;
    private static final float HIGH = 2.70f, POINT = 0.34f;
    /** Half the way in, and the height of the gate's leaves. */
    private static final float HALF = 1.64f, LEAF = 2.95f;
    /** How large the ram is, against the measure it was first drawn to. */
    static final float RAM = 1.3f;
    /** Seconds stakes take to go over. */
    private static final float FALLS = 0.75f;
    /** Beside those of Walls: going over just now. */
    private static final int FALLING = 3;

    private static final class Fall {
        final Node node = new Node("falling");
        int at;
        float for1;
        Vector3f about;
    }

    private static final class Wall {
        final Node node = new Node("palisade");
        Geometry[] arcs = {};
        Geometry shade, stock;
        int[] shown = {};
        float built = -1f;
        Node gate, ram, log;
        final Node[] leaves = new Node[2], axles = new Node[2], feet = new Node[2];
        Geometry bar;
        Faction owner;
        final Map<Walls.Ladder, Node> ladders = new IdentityHashMap<>();
        final List<Fall> falls = new ArrayList<>();
        Walls.Ram rams;
    }

    private final AssetManager assets;
    private final BattleMap map;
    private final Node node = new Node("bulwarks");
    private final Material solid, moving;
    private final Map<Settlement, Wall> all = new IdentityHashMap<>();

    public Bulwarks(AssetManager assets, BattleMap map) {
        this.assets = assets;
        this.map = map;
        solid = BridgeMesh.timber(assets, false);
        moving = BridgeMesh.timber(assets, false);
        moving.setBoolean("Turning", true);
    }

    public Node node() {
        return node;
    }

    /** For tests: palisades, ladders, rams, corners in all. */
    public int[] counts() {
        int[] n = {all.size(), 0, 0, 0};
        for (Wall w : all.values()) {
            n[1] += w.ladders.size();
            n[2] += w.ram != null ? 1 : 0;
        }
        node.depthFirstTraversal(g -> n[3] += g instanceof Geometry && ((Geometry) g).getMesh() != null ? ((Geometry) g).getMesh().getVertexCount() : 0);
        return n;
    }

    public void light(float time, ColorRGBA tint, float clouds, float mist, Wind air, float snow, float wet, float blaze) {
        BridgeMesh.light(solid, time, tint, clouds, mist, air, snow, wet, blaze);
        BridgeMesh.light(moving, time, tint, clouds, mist, air, snow * 0.4f, wet, blaze);
    }

    public void fires(Vector4f[] fires, int count) {
        BridgeMesh.fires(solid, fires, count);
        BridgeMesh.fires(moving, fires, count);
    }

    private static float hash(float a, float b, int k) {
        return Churchyards.hash(a, b, k);
    }

    private static float cos(double a) {
        return (float) Math.cos(a);
    }

    private static float sin(double a) {
        return (float) Math.sin(a);
    }

    private static Geometry part(Carpentry c, Node to, Material m) {
        Geometry g = BridgeMesh.unpicked("bulwark", m);
        g.setMesh(c.mesh());
        g.updateModelBound();
        to.attachChild(g);
        return g;
    }

    /** Turns its own x toward (dx, dz). */
    private static Quaternion toward(float dx, float dz) {
        return new Quaternion().fromAngleAxis((float) Math.atan2(-dz, dx), Vector3f.UNIT_Y);
    }

    // ------------------------------------------------------------ what is shown

    /** @param w its ring, or null when it has none; @param seconds of the game, none while it is halted */
    void show(Settlement s, Walls.Ring w, float seconds) {
        Wall q = all.get(s);
        if (w == null) {
            if (q != null) {
                q.node.removeFromParent();
                all.remove(s);
            }
            return;
        }
        if (q == null) {
            q = new Wall();
            all.put(s, q);
            node.attachChild(q.node);
        }
        stakes(q, s, w, seconds);
        gate(q, s, w);
        ladders(q, w);
        ram(q, s, w);
    }

    private void stakes(Wall q, Settlement s, Walls.Ring w, float seconds) {
        int n = w.state.length;
        if (q.shown.length != n) {
            for (Geometry g : q.arcs) {
                if (g != null) {
                    g.removeFromParent();
                }
            }
            q.arcs = new Geometry[(n + ARC - 1) / ARC];
            q.shown = new int[n];
            Arrays.fill(q.shown, -1);
        }
        for (Iterator<Fall> i = q.falls.iterator(); i.hasNext(); ) {
            Fall f = i.next();
            f.for1 += seconds;
            float t = Math.min(1f, f.for1 / FALLS);
            f.node.setLocalRotation(new Quaternion().fromAngleAxis(1.46f * t * t, f.about));
            if (t >= 1f) {
                f.node.removeFromParent();
                i.remove();
            }
        }
        // A ring seen for the first time is put up over a few frames.
        int most = 3;
        for (int k = 0; k < q.arcs.length && most > 0; k++) {
            boolean changed = false;
            for (int i = k * ARC; i < Math.min(n, (k + 1) * ARC); i++) {
                int is = w.state[i];
                if (is == Walls.BROKEN && q.shown[i] == Walls.WHOLE) {
                    q.falls.add(falling(q, s, w, i));
                    is = FALLING;
                } else if (is == Walls.BROKEN && q.shown[i] == FALLING) {
                    for (Fall f : q.falls) {
                        is = f.at == i ? FALLING : is;
                    }
                }
                changed |= is != q.shown[i];
                q.shown[i] = is;
            }
            if (!changed) {
                continue;
            }
            most--;
            Carpentry c = new Carpentry();
            for (int i = k * ARC; i < Math.min(n, (k + 1) * ARC); i++) {
                if (q.shown[i] != Walls.OPEN) {
                    span(c, s, w, i, q.shown[i]);
                }
            }
            if (q.arcs[k] != null) {
                q.arcs[k].removeFromParent();
            }
            q.arcs[k] = c.corners() == 0 ? null : part(c, q.node, solid);
        }
        if (q.built != s.palisade) {
            q.built = s.palisade;
            Shade dark = new Shade(map);
            int last = 0;
            for (int i = 0; i < n; i++) {
                if (w.state[i] != Walls.OPEN) {
                    double a = w.angle(i);
                    dark.lightly(s.x + cos(a) * w.r, s.z + sin(a) * w.r, 0.62f, 2.4f, 0.26f);
                    last = i;
                }
            }
            if (q.shade != null) {
                q.shade.removeFromParent();
            }
            q.shade = dark.done(assets);
            q.node.attachChild(q.shade);
            if (q.stock != null) {
                q.stock.removeFromParent();
                q.stock = null;
            }
            if (s.palisade < 0.95f && last > 0) {
                stock(q, s, w, last);
            }
        }
    }

    /** Where a place in the ring is, so far across it and so far out: {x, z}. */
    private static float[] at(Settlement s, Walls.Ring w, double a, float r) {
        return new float[]{s.x + cos(a) * r, s.z + sin(a) * r};
    }

    /** One place of the ring: four stakes, bound to two rails behind them, in a bank of earth. */
    private void span(Carpentry c, Settlement s, Walls.Ring w, int i, int state) {
        double wide = Math.PI * 2 / w.state.length, mid = w.angle(i);
        bank(c, s, w, mid, wide);
        for (int k = 0; k < 4; k++) {
            double a = mid + wide * (k - 1.5) / 4;
            float[] p = at(s, w, a, w.r);
            float h = hash(p[0], p[1], 501), g = map.groundAt(p[0], p[1]), high = HIGH - 0.10f + 0.24f * h, r = 0.150f + 0.022f * h, lean = 0.10f * (hash(p[0], p[1], 502) - 0.5f);
            float ta = -sin(a), tb = cos(a);
            float[] rgb = Carpentry.dye(OAK, 0.80f + 0.38f * h);
            if (state == Walls.WHOLE) {
                stake(c, p[0], g, p[1], ta * lean, tb * lean, high, r, h, rgb);
                continue;
            }
            // Broken off, splinters standing.
            float left = 0.28f + 0.50f * h;
            c.log(p[0], g - 0.3f, p[1], p[0], g + left, p[1], r, r * 0.96f, Carpentry.PILE, h, rgb, 0f, 0f, -99f);
            for (int e = 0; e < 5; e++) {
                float b = e * 1.2566f + h * 5f, o = r * 0.62f;
                c.log(p[0] + cos(b) * o, g + left - 0.04f, p[1] + sin(b) * o, p[0] + cos(b) * o * 1.2f, g + left + 0.10f + 0.20f * hash(p[0] + e, p[1], 503), p[1] + sin(b) * o * 1.2f, 0.040f, 0.004f, Carpentry.PLANK, 0.2f * e, Carpentry.dye(FRESH, 0.95f), 0f, 0f, 0f);
            }
            if (state == Walls.BROKEN) {
                // The rest lies where it fell, most of it inward.
                double turn = a + Math.PI + 0.9 * (hash(p[0], p[1], 504) - 0.5) + (k == 3 && h > 0.5f ? Math.PI : 0);
                float x0 = p[0] + cos(turn) * 0.35f, z0 = p[1] + sin(turn) * 0.35f, x1 = x0 + cos(turn) * 2.0f, z1 = z0 + sin(turn) * 2.0f, up = r + (k % 2 == 1 ? 0.14f : 0.02f);
                float g0 = map.groundAt(x0, z0) + up + 0.10f, g1 = map.groundAt(x1, z1) + up;
                c.log(x0, g0, z0, x1, g1, z1, r * 0.95f, r * 0.9f, Carpentry.PILE, h, rgb, 0f, 0.004f, -99f);
                c.log(x1, g1, z1, x1 + cos(turn) * POINT, g1, z1 + sin(turn) * POINT, r * 0.9f, 0.012f, Carpentry.PLANK, h, Carpentry.dye(FRESH, 0.9f), 0f, 0f, 0f);
            }
        }
        if (state != Walls.WHOLE) {
            return;
        }
        float[] a = at(s, w, mid - wide * 0.53, w.r - 0.21f), b = at(s, w, mid + wide * 0.53, w.r - 0.21f), oa = at(s, w, mid - wide * 0.51, w.r + 0.165f), ob = at(s, w, mid + wide * 0.51, w.r + 0.165f);
        for (int row = 0; row < 2; row++) {
            float y = 0.82f + 1.28f * row, ya = map.groundAt(a[0], a[1]) + y, yb = map.groundAt(b[0], b[1]) + y;
            c.log(a[0], ya, a[1], b[0], yb, b[1], 0.066f, 0.062f, Carpentry.LOG, 0.3f + 0.4f * row, Carpentry.dye(OAK, 0.98f), 0f, 0f, 0f);
            for (int k = -1; k <= 1; k += 2) {
                c.log(oa[0], map.groundAt(oa[0], oa[1]) + y + 0.030f * k, oa[1], ob[0], map.groundAt(ob[0], ob[1]) + y + 0.030f * k, ob[1], 0.030f, 0.030f, Carpentry.ROPE, 0.3f + 0.1f * k, Carpentry.dye(HEMP, 0.92f + 0.06f * k), 0f, 0f, 0f);
            }
            for (int k = 0; k < 4; k++) {
                // Turns of cord over the rail, between one stake and the next.
                double t = mid + wide * (k - 1) / 4;
                float[] in = at(s, w, t, w.r - 0.285f), out = at(s, w, t, w.r + 0.15f);
                float gy = map.groundAt(in[0], in[1]) + y;
                c.log(in[0], gy + 0.06f, in[1], out[0], gy + 0.015f, out[1], 0.020f, 0.020f, Carpentry.ROPE, 0.4f, Carpentry.dye(HEMP, 1f), 0f, 0f, 0f);
            }
        }
        if (i % 3 == 0) {
            // Shored up from within.
            float[] foot = at(s, w, mid, w.r - 1.25f), head = at(s, w, mid, w.r - 0.28f);
            c.log(foot[0], map.groundAt(foot[0], foot[1]) - 0.1f, foot[1], head[0], map.groundAt(head[0], head[1]) + 2.02f, head[1], 0.085f, 0.075f, Carpentry.LOG, 0.5f, Carpentry.dye(OAK, 0.9f), 1f, 0.006f, 0f);
        }
    }

    private static void stake(Carpentry c, float x, float g, float z, float lx, float lz, float high, float r, float h, float[] rgb) {
        c.log(x, g - 0.3f, z, x + lx, g + high, z + lz, r, r * 0.92f, Carpentry.PILE, h, rgb, 0f, 0.004f, -99f);
        c.log(x + lx, g + high, z + lz, x + lx, g + high + POINT, z + lz, r * 0.93f, 0.012f, Carpentry.PLANK, h, Carpentry.dye(FRESH, 0.84f + 0.22f * h), 0f, 0f, 0f);
        if (h > 0.45f) {
            // Where a branch was.
            float a = h * 40f, y = g + 0.5f + 1.7f * hash(x, z, 505);
            c.log(x + cos(a) * r * 0.8f, y, z + sin(a) * r * 0.8f, x + cos(a) * (r + 0.05f), y + 0.02f, z + sin(a) * (r + 0.05f), 0.045f, 0.034f, Carpentry.LOG, h, rgb, 0f, 0f, 0f);
        }
    }

    /** Earth thrown up against the foot of it on both sides, grass on it, and stones that came up with it. */
    private void bank(Carpentry c, Settlement s, Walls.Ring w, double mid, double wide) {
        float[] out = {-0.75f, -0.18f, 0.18f, 0.85f}, up = {0.01f, 0.20f, 0.22f, 0.01f};
        float[] soil = Carpentry.dye(EARTH, 1f), turf = Carpentry.dye(TURF, 1f);
        for (int k = 0; k < 2; k++) {
            double a = mid + wide * (k - 1) / 2, b = a + wide / 2 * 1.02;
            for (int j = 0; j < 3; j++) {
                float ny = 0.94f, nr = j == 0 ? -0.34f : j == 2 ? 0.34f : 0f;
                for (int[] t : new int[][]{{0, 0}, {0, 1}, {1, 1}, {0, 0}, {1, 1}, {1, 0}}) {
                    double at = t[1] == 0 ? a : b;
                    float d = out[j + t[0]];
                    float[] p = at(s, w, at, w.r + d);
                    boolean crest = j + t[0] == 1 || j + t[0] == 2;
                    c.corner(p[0], map.groundAt(p[0], p[1]) + up[j + t[0]], p[1], cos(at) * nr, ny, sin(at) * nr, p[0], p[1], Carpentry.SOIL + 0.3f, 9f, crest ? soil : turf, 0f);
                }
            }
        }
        for (int k = 0; k < 6; k++) {
            double a = mid + wide * (hash((float) mid * 9f + k, s.x, 506) - 0.5);
            float h = hash(s.z + k, (float) mid * 7f, 507), side = k % 2 == 0 ? 0.42f + 0.3f * h : -0.38f - 0.25f * h;
            float[] p = at(s, w, a, w.r + side);
            float g = map.groundAt(p[0], p[1]) + 0.06f;
            if (k == 0 && h > 0.6f) {
                c.crag(p[0], g + 0.03f, p[1], cos(a), sin(a), 0.16f, 0.11f, 0.13f, h, Carpentry.dye(GREY, 0.8f + 0.3f * h), false);
                continue;
            }
            for (int e = 0; e < 3; e++) {
                double b = a + e * 2.1 + h * 6;
                c.leaf(p[0], g, p[1], cos(b), sin(b), 0.15f + 0.10f * h, 0.020f, 0.55f, 0.02f, h, Carpentry.dye(0x88985E, 0.85f + 0.3f * h));
            }
        }
    }

    private Fall falling(Wall q, Settlement s, Walls.Ring w, int i) {
        Fall f = new Fall();
        f.at = i;
        double wide = Math.PI * 2 / w.state.length, mid = w.angle(i);
        float[] o = at(s, w, mid, w.r);
        float g = map.groundAt(o[0], o[1]) + 0.35f;
        Carpentry c = new Carpentry();
        for (int k = 0; k < 4; k++) {
            float[] p = at(s, w, mid + wide * (k - 1.5) / 4, w.r);
            float h = hash(p[0], p[1], 501), r = 0.150f + 0.022f * h;
            stake(c, p[0] - o[0], 0.3f, p[1] - o[1], 0f, 0f, HIGH - 0.75f + 0.24f * h, r, h, Carpentry.dye(OAK, 0.80f + 0.38f * h));
        }
        part(c, f.node, moving);
        f.node.setLocalTranslation(o[0], g, o[1]);
        f.about = new Vector3f(-sin(mid), 0f, cos(mid));
        q.node.attachChild(f.node);
        return f;
    }

    /** What the next stretch will be built of, laid ready inside. */
    private void stock(Wall q, Settlement s, Walls.Ring w, int last) {
        double a = w.angle(last) - 0.6 / w.r;
        float[] p = at(s, w, a, w.r - 2.1f);
        if (map.isWater(Math.round(p[0]), Math.round(p[1])) || map.tracks().roadAt(p[0], p[1]) > 0.3f) {
            return;
        }
        Carpentry c = new Carpentry();
        float ta = -sin(a), tb = cos(a), ca = cos(a), sa = sin(a), g = map.groundAt(p[0], p[1]);
        for (int k = 0; k < 9; k++) {
            int row = k < 4 ? 0 : k < 7 ? 1 : 2, in = k < 4 ? k : k < 7 ? k - 4 : k - 7;
            float h = hash(p[0] + k, p[1], 508), d = (in - (3 - row) / 2f) * 0.33f, y = g + 0.16f + 0.28f * row, off = 0.2f * (h - 0.5f), x = p[0] + ca * d + ta * off, z = p[1] + sa * d + tb * off;
            c.log(x - ta * 1.4f, y, z - tb * 1.4f, x + ta * 1.3f, y, z + tb * 1.3f, 0.165f, 0.152f, Carpentry.LOG, h, Carpentry.dye(OAK, 0.85f + 0.35f * h), 0f, 0.004f, 0f);
            if (h > 0.4f) {
                c.log(x + ta * 1.3f, y, z + tb * 1.3f, x + ta * 1.64f, y, z + tb * 1.64f, 0.150f, 0.012f, Carpentry.PLANK, h, Carpentry.dye(FRESH, 1f), 0f, 0f, 0f);
            }
        }
        for (int k = 0; k < 22; k++) {
            // Chips from the pointing of them.
            float h = hash(p[0], p[1] + k, 509), b = h * 6.28f, d = 0.35f + 0.75f * hash(p[0] + k, p[1], 510), x = p[0] + ta * 1.7f + cos(b) * d, z = p[1] + tb * 1.7f + sin(b) * d;
            c.beam(x, map.groundAt(x, z) + 0.02f, z, new float[]{0.030f * cos(b), 0f, 0.030f * sin(b)}, new float[]{-0.075f * sin(b), 0f, 0.075f * cos(b)}, new float[]{0f, 0.010f, 0f}, h, Carpentry.dye(FRESH, 0.9f + 0.2f * h));
        }
        q.stock = part(c, q.node, solid);
    }

    // -------------------------------------------------------------- the gate

    private void gate(Wall q, Settlement s, Walls.Ring w) {
        double a = w.gate();
        float ca = cos(a), sa = sin(a), mx = s.x + ca * w.r, mz = s.z + sa * w.r;
        boolean stands = s.palisade >= 0.5f && !map.isWater(Math.round(mx), Math.round(mz));
        if (q.gate != null && (!stands || q.owner != s.owner)) {
            q.gate.removeFromParent();
            q.gate = null;
        }
        if (!stands) {
            return;
        }
        if (q.gate == null) {
            q.gate = new Node("gate");
            q.owner = s.owner;
            q.node.attachChild(q.gate);
            Carpentry c = new Carpentry();
            frame(c, mx, mz, ca, sa, s.owner);
            part(c, q.gate, solid);
            for (int e = 0; e < 2; e++) {
                float side = e == 0 ? 1f : -1f, half = HALF - 0.19f, hx = mx - sa * half * side, hz = mz + ca * half * side;
                q.leaves[e] = leaf(side, half - 0.03f);
                q.leaves[e].setLocalTranslation(hx, map.groundAt(hx, hz) + 0.05f, hz);
                q.gate.attachChild(q.leaves[e]);
            }
            c = new Carpentry();
            float g = map.groundAt(mx, mz) + 1.5f, bx = mx - ca * 0.14f, bz = mz - sa * 0.14f;
            c.beam(bx, g, bz, new float[]{0f, 0.095f, 0f}, new float[]{-sa * 1.25f, 0f, ca * 1.25f}, new float[]{ca * 0.055f, 0f, sa * 0.055f}, 0.4f, Carpentry.dye(OAK, 1.05f));
            q.bar = part(c, q.gate, solid);
        }
        float open = 1f - Math.max(0f, Math.min(1f, w.closed));
        for (int e = 0; e < 2; e++) {
            // They open inward, round their own posts.
            q.leaves[e].setLocalRotation(new Quaternion().fromAngleAxis(-(float) a + (e == 0 ? 1f : -1f) * 1.52f * open * open * (3f - 2f * open), Vector3f.UNIT_Y));
        }
        q.bar.setCullHint(open <= 0f ? Spatial.CullHint.Inherit : Spatial.CullHint.Always);
    }

    /** Two great posts, a double lintel under a little roof, the lord's shield over the way in or a pair of horns. */
    private void frame(Carpentry c, float mx, float mz, float ca, float sa, Faction owner) {
        float top = Math.max(map.groundAt(mx - sa * HALF, mz + ca * HALF), map.groundAt(mx + sa * HALF, mz - ca * HALF)) + LEAF + 0.40f;
        float[] post = Carpentry.dye(OAK, 0.98f), iron = Carpentry.dye(IRON, 1f);
        float ridge = top + 1.22f, eaves = top + 0.62f, run = 0.82f, slope = (ridge - eaves) / run;
        for (int e = -1; e <= 1; e += 2) {
            float x = mx - sa * HALF * e, z = mz + ca * HALF * e, g = map.groundAt(x, z);
            c.log(x, g - 0.4f, z, x, ridge - 0.08f, z, 0.205f, 0.180f, Carpentry.PILE, hash(x, z, 511), post, 0f, 0.004f, -99f);
            c.log(x + sa * 0.10f * e, top - 0.80f, z - ca * 0.10f * e, x + sa * 0.80f * e, top - 0.08f, z - ca * 0.80f * e, 0.080f, 0.080f, Carpentry.LOG, 0.7f, post, 1f, 0f, 0f);
            for (int d = -1; d <= 1; d += 2) {
                // Brackets out to the eaves.
                c.log(x, top + 0.18f, z, x + ca * 0.66f * d, eaves + 0.06f, z + sa * 0.66f * d, 0.060f, 0.060f, Carpentry.LOG, 0.5f, post, 1f, 0f, 0f);
                c.log(x - sa * 0.30f * e, ridge, z + ca * 0.30f * e, x - sa * 0.30f * e + ca * (run + 0.05f) * d, eaves - 0.04f, z + ca * 0.30f * e + sa * (run + 0.05f) * d, 0.050f, 0.050f, Carpentry.PLANK, 0.4f, post, 0f, 0f, 0f);
            }
            for (int k = 0; k < 4; k++) {
                c.turned(x, top - 0.13f + 0.075f * k, z, new float[]{0.222f, 0.226f, 0.222f}, new float[]{0f, 0.035f, 0.07f}, 11, Carpentry.ROPE + 0.4f, Carpentry.dye(HEMP, 0.9f + 0.05f * k), 0f);
            }
            for (int k = 0; k < 2; k++) {
                c.turned(x, g + 0.62f + 1.72f * k, z, new float[]{0.212f, 0.216f}, new float[]{0f, 0.13f}, 11, Carpentry.CAP + 0.5f, iron, 0f);
            }
            for (int k = 0; k < 8; k++) {
                float b = k * 0.785f, h = hash(x + k, z, 512), r = 0.13f + 0.06f * h, px = x + cos(b) * 0.33f, pz = z + sin(b) * 0.33f;
                c.crag(px, map.groundAt(px, pz) + r * 0.4f, pz, cos(b), sin(b), r * 1.1f, r * 0.85f, r * 0.8f, h, Carpentry.dye(GREY, 0.8f + 0.35f * h), false);
            }
        }
        for (int k = 0; k < 2; k++) {
            float y = top + 0.27f * k, l = HALF + 0.38f - 0.05f * k;
            c.log(mx - sa * l, y, mz + ca * l, mx + sa * l, y, mz - ca * l, 0.145f - 0.02f * k, 0.135f - 0.02f * k, Carpentry.LOG, 0.3f + 0.3f * k, post, 1f, 0f, 0f);
        }
        float along = HALF + 0.36f;
        for (int d = -1; d <= 1; d += 2) {
            for (int r = 0; r < 4; r++) {
                for (int k = 0; k < 13; k++) {
                    float h = hash(mx + k + 9 * r, mz + d, 513), out = run * (r + 0.52f) / 4f, t = -along + 2f * along * (k + 0.5f) / 13f, half = run / 4f * 0.70f;
                    c.beam(mx + ca * out * d - sa * t, ridge - out * slope + 0.035f + 0.014f * h, mz + sa * out * d + ca * t, new float[]{-sa * along / 13f * 0.95f, 0f, ca * along / 13f * 0.95f}, new float[]{ca * half * d, -half * slope, sa * half * d}, new float[]{0f, 0.017f, 0f}, h, Carpentry.dye(SHINGLE, 0.74f + 0.44f * h));
                }
            }
        }
        c.beam(mx, ridge + 0.075f, mz, new float[]{ca * 0.07f, 0f, sa * 0.07f}, new float[]{-sa * (along + 0.03f), 0f, ca * (along + 0.03f)}, new float[]{0f, 0.028f, 0f}, 0.3f, post);
        if (owner != null && owner.isLord()) {
            Forts.shield(c, mx + ca * 0.22f, top + 0.14f, mz + sa * 0.22f, ca, sa, 0.40f, owner);
            Forts.shield(c, mx - ca * 0.22f, top + 0.14f, mz - sa * 0.22f, -ca, -sa, 0.40f, owner);
        } else {
            float[] horn = Carpentry.dye(HORN, 1f);
            for (int e = -1; e <= 1; e += 2) {
                float x0 = mx + ca * 0.20f, z0 = mz + sa * 0.20f, x1 = x0 - sa * 0.30f * e, z1 = z0 + ca * 0.30f * e, x2 = x0 - sa * 0.44f * e, z2 = z0 + ca * 0.44f * e;
                c.log(x0, top + 0.10f, z0, x1, top + 0.14f, z1, 0.065f, 0.055f, Carpentry.CAP, 0.4f, horn, 0f, 0f, 0f);
                c.log(x1, top + 0.14f, z1, x2, top + 0.46f, z2, 0.055f, 0.010f, Carpentry.CAP, 0.4f, horn, 0f, 0f, 0f);
            }
        }
    }

    /** One leaf about its hinge, lying along its own z. */
    private Node leaf(float side, float wide) {
        Carpentry c = new Carpentry();
        float[] iron = Carpentry.dye(IRON, 1f);
        int n = 6;
        for (int k = 0; k < n; k++) {
            float h = hash(k, side, 514);
            c.beam(0f, LEAF / 2f + 0.03f * h, -side * wide * (k + 0.5f) / n, new float[]{0f, 0f, wide / n / 2f * 0.95f}, new float[]{0f, LEAF / 2f, 0f}, new float[]{0.050f, 0f, 0f}, h, Carpentry.dye(BOARD, 0.80f + 0.34f * h));
        }
        for (int d = -1; d <= 1; d += 2) {
            for (int k = 0; k < 2; k++) {
                float y = 0.62f + 1.72f * k;
                c.beam(0.072f * d, y, -side * wide * 0.5f, new float[]{0f, 0.105f, 0f}, new float[]{0f, 0f, wide * 0.485f}, new float[]{0.024f, 0f, 0f}, 0.4f, Carpentry.dye(BOARD, 0.72f));
                c.beam(0.102f * d, y, -side * wide * 0.44f, new float[]{0f, 0.042f, 0f}, new float[]{0f, 0f, wide * 0.43f}, new float[]{0.009f, 0f, 0f}, 0.3f, iron);
                for (int i = 0; i < 6; i++) {
                    float z = -side * wide * (0.08f + 0.145f * i);
                    c.log(0.10f * d, y, z, 0.135f * d, y, z, 0.034f, 0.014f, Carpentry.CAP, 0.4f, Carpentry.dye(IRON, 0.75f), 0f, 0f, 0f);
                }
            }
            c.log(0.080f * d, 0.72f, -side * wide * 0.10f, 0.080f * d, 2.24f, -side * wide * 0.90f, 0.056f, 0.056f, Carpentry.PLANK, 0.6f, Carpentry.dye(BOARD, 0.72f), 0f, 0f, 0f);
            for (int k = 0; k < 8; k++) {
                // A ring to pull it by.
                float a = k * 0.785f, b = a + 0.785f, z = -side * wide * 0.86f;
                c.log(0.115f * d, 1.42f + 0.10f * cos(a), z + 0.10f * sin(a), 0.115f * d, 1.42f + 0.10f * cos(b), z + 0.10f * sin(b), 0.016f, 0.016f, Carpentry.CAP, 0.4f, iron, 0f, 0f, 0f);
            }
        }
        Node leaf = new Node("gate leaf");
        part(c, leaf, moving);
        return leaf;
    }

    // ------------------------------------------------------------ the ladders

    private void ladders(Wall q, Walls.Ring w) {
        q.ladders.entrySet().removeIf(e -> {
            boolean gone = !w.ladders.contains(e.getKey());
            if (gone) {
                e.getValue().removeFromParent();
            }
            return gone;
        });
        for (Walls.Ladder l : w.ladders) {
            Node n = q.ladders.get(l);
            if (n == null) {
                n = new Node("ladder");
                Carpentry c = new Carpentry();
                ladder(c, l.x);
                part(c, n, moving);
                n.setLocalTranslation(l.x, map.groundAt(l.x, l.z), l.z);
                q.node.attachChild(n);
                q.ladders.put(l, n);
            }
            // Swung up from the ground to lean on the stakes, and down again.
            float k = l.outside ? -1f : 1f, up = Math.max(0f, Math.min(1f, l.seen)), down = 1f - up * up * (3f - 2f * up);
            n.setLocalRotation(toward(cos(l.angle) * k, sin(l.angle) * k).mult(new Quaternion().fromAngleAxis(1.93f * down, Vector3f.UNIT_Z)));
        }
    }

    /** A ladder leaning along its own x. */
    private static void ladder(Carpentry c, float seed) {
        float tx = 1.30f, ty = 3.22f;
        float[] iron = Carpentry.dye(IRON, 1f), pole = Carpentry.dye(BOARD, 1.05f);
        for (int e = -1; e <= 1; e += 2) {
            c.log(0f, -0.05f, 0.33f * e, tx, ty, 0.27f * e, 0.058f, 0.048f, Carpentry.LOG, 0.3f + 0.2f * e, pole, 0f, 0.004f, 0f);
            c.log(0.015f, 0.02f, 0.33f * e, -0.035f, -0.12f, 0.33f * e, 0.064f, 0.012f, Carpentry.CAP, 0.4f, iron, 0f, 0f, 0f);
            c.log(tx - 0.02f, ty - 0.05f, 0.27f * e, tx + 0.17f, ty + 0.06f, 0.27f * e, 0.030f, 0.026f, Carpentry.CAP, 0.4f, iron, 0f, 0f, 0f);
            c.log(tx + 0.17f, ty + 0.06f, 0.27f * e, tx + 0.22f, ty - 0.14f, 0.27f * e, 0.026f, 0.008f, Carpentry.CAP, 0.4f, iron, 0f, 0f, 0f);
        }
        for (int k = 1; k < 10; k++) {
            float t = k / 10f, half = 0.33f - 0.06f * t, h = hash(seed, k, 515), x = tx * t, y = ty * t;
            c.log(x, y + 0.03f * (h - 0.5f), -half - 0.06f, x, y - 0.03f * (h - 0.5f), half + 0.06f, 0.034f, 0.030f, Carpentry.LOG, h, Carpentry.dye(BOARD, 0.8f + 0.3f * h), 0f, 0f, 0f);
            for (int e = -1; e <= 1; e += 2) {
                c.log(x - 0.05f, y - 0.045f, half * e - 0.05f, x - 0.02f, y + 0.06f, half * e + 0.05f, 0.017f, 0.017f, Carpentry.ROPE, 0.4f, Carpentry.dye(HEMP, 1f), 0f, 0f, 0f);
                c.log(x - 0.05f, y - 0.045f, half * e + 0.05f, x - 0.02f, y + 0.06f, half * e - 0.05f, 0.017f, 0.017f, Carpentry.ROPE, 0.4f, Carpentry.dye(HEMP, 1f), 0f, 0f, 0f);
            }
        }
    }

    // ---------------------------------------------------------------- the ram

    private void ram(Wall q, Settlement s, Walls.Ring w) {
        Walls.Ram m = w.ram;
        if (q.ram != null && q.rams != m) {
            q.ram.removeFromParent();
            q.ram = null;
        }
        if (m == null) {
            return;
        }
        if (q.ram == null) {
            q.ram = new Node("ram");
            q.rams = m;
            q.node.attachChild(q.ram);
            build(q, m);
        }
        float dx = s.x - m.x, dz = s.z - m.z, far = Math.max(0.01f, (float) Math.hypot(dx, dz)), back = 5f * (1f - Math.max(0f, Math.min(1f, m.seen)));
        dx /= far;
        dz /= far;
        float x = m.x - dx * back, z = m.z - dz * back, half = 1.05f * RAM, fore = map.groundAt(x + dx * half, z + dz * half), aft = map.groundAt(x - dx * half, z - dz * half), rolled = m.rolled - back;
        q.ram.setLocalTranslation(x, (fore + aft) / 2f, z);
        q.ram.setLocalRotation(toward(dx, dz).mult(new Quaternion().fromAngleAxis((float) Math.atan2(fore - aft, 2f * half), Vector3f.UNIT_Z)));
        Quaternion turn = new Quaternion().fromAngleAxis(-(rolled / (0.42f * RAM)) % FastMath.TWO_PI, Vector3f.UNIT_Z);
        q.axles[0].setLocalRotation(turn);
        q.axles[1].setLocalRotation(turn);
        // Drawn slowly back, let go, and home at two thirds.
        float t = m.swing - (float) Math.floor(m.swing), swing = !m.striking ? 0f : t < 0.45f ? -0.62f * sin(t / 0.45 * Math.PI / 2)
                : t < 0.66f ? -0.62f + 1.12f * (float) Math.pow((t - 0.45f) / 0.21f, 1.6) : 0.50f * (1f - (t - 0.66f) / 0.34f);
        q.log.setLocalTranslation(swing * RAM, 0.10f * swing * swing * RAM, 0f);
        for (int k = 0; k < 2; k++) {
            float step = m.striking ? 0.10f - 0.06f * Math.abs(swing) : 0.24f * sin(rolled * 2.6 + k * Math.PI);
            q.feet[k].setLocalTranslation(step, m.striking ? 0f : Math.max(0f, 0.12f * cos(rolled * 2.6 + k * Math.PI)), 0f);
        }
    }

    /** Along its own x: a cart with a roof of raw hides, and slung under it a trunk shod with iron. */
    private void build(Wall q, Walls.Ram m) {
        float k = RAM;
        float[] beam = Carpentry.dye(OAK, 0.86f), iron = Carpentry.dye(IRON, 0.95f), rope = Carpentry.dye(HEMP, 1f);
        Carpentry c = new Carpentry();
        for (int e = -1; e <= 1; e += 2) {
            c.log(-1.50f * k, 0.52f * k, 0.80f * k * e, 1.50f * k, 0.52f * k, 0.80f * k * e, 0.105f, 0.105f, Carpentry.LOG, 0.3f, beam, 1f, 0f, 0f);
            c.log(-1.45f * k, 1.74f * k, 0.74f * k * e, 1.45f * k, 1.74f * k, 0.74f * k * e, 0.080f, 0.080f, Carpentry.LOG, 0.6f, beam, 1f, 0f, 0f);
            for (int f = -1; f <= 1; f += 2) {
                c.log(1.22f * k * f, 0.50f * k, 0.80f * k * e, 1.20f * k * f, 1.76f * k, 0.74f * k * e, 0.090f, 0.085f, Carpentry.LOG, 0.4f, beam, 1f, 0f, 0f);
                c.log(0.40f * k * f, 0.56f * k, 0.80f * k * e, 1.14f * k * f, 1.62f * k, 0.75f * k * e, 0.058f, 0.058f, Carpentry.LOG, 0.7f, beam, 1f, 0f, 0f);
                c.log(1.50f * k * f, 2.52f * k, 0f, 1.50f * k * f, 1.34f * k, 1.14f * k * e, 0.062f, 0.062f, Carpentry.LOG, 0.5f, beam, 1f, 0f, 0f);
                c.turned(1.20f * k * f, 1.64f * k, 0.745f * k * e, new float[]{0.108f, 0.112f, 0.108f}, new float[]{0f, 0.07f, 0.14f}, 9, Carpentry.ROPE + 0.4f, rope, 0f);
            }
        }
        for (int f = -1; f <= 1; f += 2) {
            c.log(1.35f * k * f, 0.54f * k, -0.9f * k, 1.35f * k * f, 0.54f * k, 0.9f * k, 0.080f, 0.080f, Carpentry.LOG, 0.2f, beam, 1f, 0f, 0f);
            c.log(1.05f * k * f, 0.42f * k, -1.10f * k, 1.05f * k * f, 0.42f * k, 1.10f * k, 0.070f, 0.070f, Carpentry.LOG, 0.8f, beam, 1f, 0f, 0f);
        }
        c.log(-1.62f * k, 2.55f * k, 0f, 1.62f * k, 2.55f * k, 0f, 0.075f, 0.075f, Carpentry.LOG, 0.5f, beam, 1f, 0f, 0f);
        // Hides over it, lapping in rows, ragged along the foot, sewn with thongs.
        for (int e = -1; e <= 1; e += 2) {
            for (int row = 0; row < 2; row++) {
                int n = 5 + row;
                for (int i = 0; i < n; i++) {
                    float x0 = -1.62f + 3.24f * i / n - 0.03f, x1 = x0 + 3.24f / n + 0.07f, h = hash(i * 7 + row * 31, e, 516);
                    float from = row == 1 ? 0f : 0.44f, to = row == 1 ? 0.56f : 1.02f, lift = row == 1 ? 0.045f : 0.012f;
                    float[] rgb = Carpentry.dye(HIDES[(int) (h * 3.99f)], 0.88f + 0.24f * hash(i, row + e, 517));
                    int cuts = 6;
                    for (int j = 0; j < cuts; j++) {
                        float a = x0 + (x1 - x0) * j / cuts, b = x0 + (x1 - x0) * (j + 1) / cuts, la = to + 0.07f * (hash(i * 9 + j, row, 518) - 0.4f), lb = to + 0.07f * (hash(i * 9 + j + 1, row, 518) - 0.4f), ba = lift + 0.035f * sin(Math.PI * j / cuts), bb = lift + 0.035f * sin(Math.PI * (j + 1) / cuts);
                        float[] p = eave(a, from, e, lift * 0.6f), r = eave(b, from, e, lift * 0.6f), u = eave(b, lb, e, bb), v = eave(a, la, e, ba);
                        c.cloth(new float[][]{{p[0] * k, p[1] * k, p[2] * k, 0f, 0f}, {r[0] * k, r[1] * k, r[2] * k, 0.3f, 0f}, {u[0] * k, u[1] * k, u[2] * k, 0.3f, 0.6f}, {v[0] * k, v[1] * k, v[2] * k, 0f, 0.6f}}, 0f, 0.70f, 0.71f * e, h * 0.9f, rgb);
                    }
                    for (int j = 0; j < 4; j++) {
                        float t = from + (to - from) * (0.18f + 0.22f * j);
                        float[] p = eave(x0 - 0.03f, t, e, lift + 0.025f), r = eave(x0 + 0.06f, t + 0.05f, e, lift + 0.03f);
                        c.log(p[0] * k, p[1] * k, p[2] * k, r[0] * k, r[1] * k, r[2] * k, 0.013f, 0.013f, Carpentry.ROPE, 0.4f, Carpentry.dye(0xE0D2AC, 1f), 0f, 0f, 0f);
                    }
                }
            }
        }
        if (m.owner != null) {
            Forts.shield(c, 1.57f * k, 2.06f * k, 0f, 1f, 0f, 0.26f, m.owner);
        }
        part(c, q.ram, moving);
        // The wheels: three planks pegged together and sawn round, an iron tyre nailed on.
        for (int f = 0; f < 2; f++) {
            c = new Carpentry();
            for (int e = -1; e <= 1; e += 2) {
                float z = 0.98f * k * e, r = 0.40f * k;
                c.log(0f, 0f, z - 0.075f, 0f, 0f, z + 0.075f, r, r, Carpentry.LOG, 0.4f, Carpentry.dye(BOARD, 0.92f), 0f, 0f, 0f);
                for (int i = 0; i < 18; i++) {
                    float a = i * 0.34907f, b = a + 0.34907f / 2f;
                    c.beam(cos(b) * r, sin(b) * r, z, new float[]{0f, 0f, 0.082f}, new float[]{-sin(b) * r * 0.18f, cos(b) * r * 0.18f, 0f}, new float[]{cos(b) * 0.022f, sin(b) * 0.022f, 0f}, 0.4f, iron);
                }
                for (int i = -1; i <= 1; i += 2) {
                    c.beam(0.19f * k * i, 0f, z + 0.09f * e, new float[]{0.045f, 0f, 0f}, new float[]{0f, 0.27f * k, 0f}, new float[]{0f, 0f, 0.022f}, 0.5f, Carpentry.dye(OAK, 0.75f));
                }
                c.log(0f, 0f, z + 0.06f * e, 0f, 0f, z + 0.21f * e, 0.115f, 0.090f, Carpentry.LOG, 0.6f, beam, 0f, 0f, 0f);
            }
            q.axles[f] = new Node("axle");
            q.axles[f].setLocalTranslation(1.05f * k * (f == 0 ? 1f : -1f), 0.42f * k, 0f);
            q.ram.attachChild(q.axles[f]);
            part(c, q.axles[f], moving);
        }
        // The trunk, hooped, on ropes; on the end of it a ram's head cast in iron.
        c = new Carpentry();
        float y = 0.98f * k;
        c.log(-1.80f * k, y, 0f, 1.90f * k, y, 0f, 0.265f, 0.245f, Carpentry.LOG, 0.5f, Carpentry.dye(BOARD, 0.86f), 1f, 0.003f, 0f);
        for (float x : new float[]{-1.35f, -0.45f, 0.45f, 1.35f, 1.68f}) {
            c.log(x * k - 0.045f, y, 0f, x * k + 0.045f, y, 0f, 0.275f, 0.275f, Carpentry.CAP, 0.5f, iron, 0f, 0f, 0f);
        }
        c.log(1.78f * k, y, 0f, 2.02f * k, y, 0f, 0.285f, 0.270f, Carpentry.CAP, 0.5f, iron, 0f, 0f, 0f);
        c.log(2.02f * k, y + 0.02f, 0f, 2.24f * k, y - 0.08f, 0f, 0.270f, 0.160f, Carpentry.CAP, 0.6f, iron, 0f, 0f, 0f);
        c.log(2.24f * k, y - 0.08f, 0f, 2.32f * k, y - 0.11f, 0f, 0.160f, 0.100f, Carpentry.CAP, 0.6f, iron, 0f, 0f, 0f);
        for (int e = -1; e <= 1; e += 2) {
            float[] was = null;
            for (int i = 0; i <= 12; i++) {
                double a = 1.9 - i * 0.50;
                float r = 0.165f - 0.007f * i;
                float[] p = {(1.99f + cos(a) * r) * k, y + (0.055f + sin(a) * r) * k, e * (0.155f + 0.011f * i) * k};
                if (was != null) {
                    c.log(was[0], was[1], was[2], p[0], p[1], p[2], (0.056f - 0.0036f * i) * k + 0.004f, (0.056f - 0.0036f * i) * k, Carpentry.CAP, 0.4f, Carpentry.dye(IRON, i % 2 == 0 ? 1.2f : 0.85f), 0f, 0f, 0f);
                }
                was = p;
            }
            for (int f = -1; f <= 1; f += 2) {
                c.log(0.95f * k * f, 2.44f * k, 0.05f * e, 0.95f * k * f, y + 0.20f, 0.17f * k * e, 0.028f, 0.028f, Carpentry.ROPE, 0.4f, rope, 0f, 0f, 0f);
                c.log(0.95f * k * f - 0.09f, y, 0f, 0.95f * k * f + 0.09f, y, 0f, 0.284f, 0.284f, Carpentry.ROPE, 0.3f, rope, 0f, 0f, 0f);
            }
        }
        q.log = new Node("trunk");
        q.ram.attachChild(q.log);
        part(c, q.log, moving);
        // Of the men under it one sees the legs.
        for (int g = 0; g < 2; g++) {
            c = new Carpentry();
            for (int e = -1; e <= 1; e += 2) {
                for (int f = 0; f < 3; f++) {
                    float x = (-0.72f + 0.62f * f) * k + (g == 0 ? 0.13f : -0.13f), z = 0.50f * k * e + (g == 0 ? 0.09f : -0.09f);
                    c.log(x, 0.10f, z, x + 0.02f, 1.35f, z, 0.092f, 0.125f, Carpentry.CLOTH, 0.3f, Carpentry.dye(f % 2 == 0 ? 0x8E8270 : 0x7C7468, 1f), 0f, 0f, 0f);
                    c.log(x - 0.06f, 0.08f, z, x + 0.20f, 0.075f, z, 0.090f, 0.072f, Carpentry.CAP, 0.4f, Carpentry.dye(0x6A5A48, 1f), 0f, 0f, 0f);
                }
            }
            q.feet[g] = new Node("feet");
            q.ram.attachChild(q.feet[g]);
            part(c, q.feet[g], moving);
        }
    }

    /** A point on the roof of the ram: along it, how far down from the ridge, on which side, and how far off it. */
    private static float[] eave(float x, float t, int e, float off) {
        return new float[]{x, 2.58f - 1.22f * t + off * 0.7f, e * (1.16f * t + off * 0.7f)};
    }
}
