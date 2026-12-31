package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Faction;
import com.crownandblade.world.Landmarks;
import com.crownandblade.world.Warband;
import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.FastMath;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;
import com.jme3.math.Vector4f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.Node;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * The forts made of old ruins: a palisade about a yard, a gate whose leaves
 * are shut against an enemy, a wall walk, a long house, and at the back a
 * stone tower with a fire on it by night. While it is being built it grows
 * as far as the work has gone.
 *
 * What a fort does is in Landmarks, Region and Conflict; this only shows it.
 */
public final class Forts {

    /** The palisade, and where in it the tower stands. */
    static final float RING = 7.8f, TOWER = 6.0f;
    /** Half the tower's breadth, and the height of its wall walk when it is done. */
    private static final float HALF = 1.95f, TOP = 6.6f, COURSE = 0.44f;
    /** Work after which the old walls have been cleared away. */
    static final float CLEARED = 0.25f;
    private static final int STEPS = 16, SPANS = 26;
    private static final int GREY = 0xB4AEA2, WARM = 0xB8AB98, OAK = 0x94836A, FRESH = 0xC8B48C, BOARD = 0xA6947A, SHINGLE = 0x9A9082, IRON = 0x5A5650, DARK = 0x14110E;

    static final class Fort {
        final Landmarks.Site site;
        final Node node = new Node("fort");
        /** Where the tower is, and the height of its foot. */
        final float tx, tz, foot;
        int step = -1;
        Faction owner;
        Geometry body, shade, rack;
        final Node[] leaves = new Node[2];
        /** How far the gate is shut, 0..1; whether men of its lord are there. */
        float shut;
        boolean kept, closing;
        /** The lookout: how far round the tower he has gone, and for how long he has stood. */
        float round, stands;
        boolean walks;

        Fort(Landmarks.Site site, float tx, float tz, float foot) {
            this.site = site;
            this.tx = tx;
            this.tz = tz;
            this.foot = foot;
        }

        /** Height of the wall walk of the tower as far as it is built. */
        float walk() {
            return foot + TOP;
        }
    }

    private final AssetManager assets;
    private final BattleMap map;
    private final Node node = new Node("forts");
    private final Material solid;
    private final Map<Landmarks.Site, Fort> all = new IdentityHashMap<>();
    private final Map<Integer, Mesh> racks = new HashMap<>();
    /** Gates that have just begun to move, {x, z}. */
    final List<float[]> gates = new ArrayList<>();

    public Forts(AssetManager assets, BattleMap map) {
        this.assets = assets;
        this.map = map;
        solid = BridgeMesh.timber(assets, false);
        solid.setBoolean("Turning", true);
    }

    public Node node() {
        return node;
    }

    Fort of(Landmarks.Site site) {
        return all.get(site);
    }

    /** Whether a ruin is so far rebuilt that its old picture is no longer shown. */
    static boolean cleared(Landmarks.Site site) {
        return site.kind == Landmarks.Kind.RUIN && site.work >= CLEARED;
    }

    /** Whether a place is inside a fort, or one well begun. */
    static boolean within(BattleMap map, float x, float z) {
        return reached(map, x, z, RING + 1.5f);
    }

    /** Whether something set up there would stand in a fort or against its wall. */
    static boolean touching(BattleMap map, float x, float z) {
        for (Landmarks.Site s : map.landmarks().all()) {
            // Nor in the way to the gate.
            if (cleared(s) && s.distanceTo(x - 0.7071f * (RING + 4f), z - 0.7071f * (RING + 4f)) < 4.2f) {
                return true;
            }
        }
        return reached(map, x, z, RING + 2.8f);
    }

    /** Whether a stone so large would lie in a ruin, which may yet be made a fort, or in another old place. */
    static boolean ground(BattleMap map, float x, float z, float r) {
        for (Landmarks.Site s : map.landmarks().all()) {
            if (s.distanceTo(x, z) < (s.kind == Landmarks.Kind.RUIN ? RING + 1f : s.kind == Landmarks.Kind.STONES ? Monuments.RING + 1f : s.kind == Landmarks.Kind.BEACON ? 3f : s.kind == Landmarks.Kind.SHRINE ? 2.6f : 0f) + r) {
                return true;
            }
        }
        return false;
    }

    private static boolean reached(BattleMap map, float x, float z, float reach) {
        for (Landmarks.Site s : map.landmarks().all()) {
            if (cleared(s) && s.distanceTo(x, z) < reach) {
                return true;
            }
        }
        return false;
    }

    public void light(float time, ColorRGBA tint, float clouds, float mist, Wind air, float snow, float wet, float blaze) {
        BridgeMesh.light(solid, time, tint, clouds, mist, air, snow, wet, blaze);
    }

    public void fires(Vector4f[] fires, int count) {
        BridgeMesh.fires(solid, fires, count);
    }

    /** For tests: corners of a fort as it stands. */
    public int corners() {
        int n = 0;
        for (Fort f : all.values()) {
            n += f.body == null ? 0 : f.body.getMesh().getVertexCount();
        }
        return n;
    }

    /** @param seconds none while the game stands */
    void update(List<Warband> bands, float seconds) {
        for (Landmarks.Site s : map.landmarks().all()) {
            if (s.kind != Landmarks.Kind.RUIN || s.work <= 0f) {
                continue;
            }
            Fort f = all.get(s);
            if (f == null) {
                float tx = s.x - 0.7071f * TOWER, tz = s.z - 0.7071f * TOWER, low = Float.MAX_VALUE;
                for (int q = 0; q < 8; q++) {
                    low = Math.min(low, map.groundAt(tx + (float) Math.cos(q * Math.PI / 4) * HALF * 1.3f, tz + (float) Math.sin(q * Math.PI / 4) * HALF * 1.3f));
                }
                // Its foot is not far under the middle of it, however the hill falls away.
                f = new Fort(s, tx, tz, Math.max(low, map.groundAt(tx, tz) - 1.1f));
                all.put(s, f);
                node.attachChild(f.node);
            }
            int step = s.work >= 1f ? STEPS : (int) (s.work * STEPS);
            if (step != f.step || s.owner != f.owner) {
                f.step = step;
                f.owner = s.owner;
                build(f, step >= STEPS ? 1f : step / (float) STEPS);
            }
            boolean foe = false;
            f.kept = false;
            for (Warband b : bands) {
                if (!b.alive() || s.owner == null) {
                    continue;
                }
                float d = b.captain.distanceTo(s.x, s.z);
                foe |= b.faction != s.owner && d < 34f;
                f.kept |= b.faction == s.owner && d < Landmarks.RUIN_REACH + 5f;
            }
            boolean close = foe && f.kept;
            if (close != f.closing) {
                f.closing = close;
                gates.add(new float[]{s.x + 0.7071f * RING, s.z + 0.7071f * RING});
            }
            f.shut = Math.max(0f, Math.min(1f, f.shut + (close ? seconds : -seconds) / 1.8f));
            for (int e = 0; e < 2; e++) {
                if (f.leaves[e] != null) {
                    float t = f.shut * f.shut * (3f - 2f * f.shut), side = e == 0 ? 1f : -1f;
                    // Hung at the posts, opening inward.
                    f.leaves[e].setLocalRotation(new Quaternion().fromAngleAxis(-FastMath.QUARTER_PI + side * 1.75f * (1f - t), Vector3f.UNIT_Y));
                }
            }
            // From corner to corner, a good look from each.
            if (f.walks) {
                f.round += seconds * 0.9f;
                if (Math.floor(f.round / 2.6f) != Math.floor((f.round - seconds * 0.9f) / 2.6f)) {
                    f.walks = false;
                    f.stands = 5f + 6f * hash(f.round, s.x, 1);
                }
            } else {
                f.stands -= seconds;
                f.walks = f.stands <= 0f && !foe;
            }
        }
    }

    /** {x, height, z, way he looks x, z} of the lookout on the tower. */
    static float[] lookout(Fort f) {
        float side = 1.3f, on = f.round % (8 * side);
        int leg = (int) (on / (2 * side));
        float t = on - leg * 2 * side - side;
        float[][] at = {{t, side, 1, 0}, {side, -t, 0, -1}, {-t, -side, -1, 0}, {-side, t, 0, 1}};
        float[] p = at[leg];
        boolean w = f.walks;
        return new float[]{f.tx + p[0], f.walk() + 0.04f, f.tz + p[1], w ? p[2] : p[0], w ? p[3] : p[1]};
    }

    // --------------------------------------------------------------- building

    private static float hash(float a, float b, int k) {
        return Churchyards.hash(a, b, k);
    }

    private void build(Fort f, float work) {
        Landmarks.Site s = f.site;
        Carpentry c = new Carpentry();
        boolean done = work >= 1f;
        for (int k = 0; k < SPANS; k++) {
            // From beside the tower round both ways toward the gate.
            int away = Math.min(k, SPANS - 1 - k);
            if (away / (SPANS / 2f) < work * 1.15f) {
                span(c, f, k, work);
            }
        }
        if (work > 0.62f) {
            gate(c, f);
        }
        if (work > 0.45f) {
            house(c, f, Math.min(1f, (work - 0.45f) / 0.35f));
        }
        if (work >= CLEARED) {
            tower(c, f, Math.min(1f, 0.22f + 0.78f * (work - CLEARED) / 0.70f), done);
        }
        if (!done) {
            stock(c, f, work);
        } else {
            yard(c, f);
        }
        if (f.body == null) {
            f.body = BridgeMesh.unpicked("fort", solid);
            f.node.attachChild(f.body);
        }
        f.body.setMesh(c.mesh());
        f.body.updateModelBound();
        if (f.shade != null) {
            f.shade.removeFromParent();
        }
        Shade dark = new Shade(map);
        if (work >= CLEARED) {
            dark.under(f.tx, f.tz, 2.7f, done ? 5f : 3f, 0.42f);
        }
        if (work > 0.45f) {
            float[] h = at(f, HOUSE_A, HOUSE_R);
            dark.under(h[0], h[1], 2.1f, 1.8f, 0.38f);
        }
        f.shade = dark.done(assets);
        f.node.attachChild(f.shade);
        for (int e = 0; e < 2; e++) {
            if (work > 0.80f && f.leaves[e] == null) {
                f.leaves[e] = leaf(f, e);
                f.node.attachChild(f.leaves[e]);
            }
        }
        if (f.rack != null) {
            f.rack.removeFromParent();
            f.rack = null;
        }
        if (done && f.owner != null) {
            float[] p = at(f, 2.45f, 5.2f);
            f.rack = BridgeMesh.unpicked("fort rack", solid);
            f.rack.setMesh(racks.computeIfAbsent(f.owner.ordinal(), k -> Encampments.gear(Camps.RACK, 1, f.owner)));
            f.rack.updateModelBound();
            f.rack.setLocalTranslation(p[0], map.groundAt(p[0], p[1]), p[1]);
            f.rack.setLocalRotation(new Quaternion().fromAngleAxis(FastMath.atan2(-(s.z - p[1]), s.x - p[0]), Vector3f.UNIT_Y));
            f.node.attachChild(f.rack);
        }
    }

    /** A place in the yard: so far round from +x, so far from the middle. */
    private static float[] at(Fort f, float a, float r) {
        return new float[]{f.site.x + (float) Math.cos(a) * r, f.site.z + (float) Math.sin(a) * r};
    }

    /** The gate looks at the viewer; the tower is behind. */
    private static final float GATE = (float) (Math.PI / 4), BACK = (float) (Math.PI * 5 / 4), OPEN = 0.235f, BEHIND = 0.30f;

    /** A stretch of the palisade, with the walk behind it at the back, and a few of the old stones at its foot. */
    private void span(Carpentry c, Fort f, int k, float work) {
        // Two arcs between the tower and the gate.
        int half = SPANS / 2;
        boolean left = k < half;
        int i = left ? k : SPANS - 1 - k;
        float arc = (float) Math.PI - BEHIND - OPEN, a0 = BEHIND + arc * i / half, a1 = BEHIND + arc * (i + 1) / half, way = left ? 1f : -1f;
        int n = Math.round((a1 - a0) * RING / 0.36f);
        for (int q = 0; q < n; q++) {
            float a = BACK + way * (a0 + (a1 - a0) * (q + 0.5f) / n);
            float[] p = at(f, a, RING);
            float h = hash(p[0], p[1], 2), g = map.groundAt(p[0], p[1]), high = 2.75f + 0.22f * h, r = 0.165f + 0.02f * h;
            float[] rgb = Carpentry.dye(OAK, 0.82f + 0.36f * h);
            c.log(p[0], g - 0.3f, p[1], p[0], g + high, p[1], r, r * 0.94f, Carpentry.LOG, h, rgb, 1f, 0.004f, 0f);
            c.log(p[0], g + high, p[1], p[0], g + high + 0.34f, p[1], r * 0.95f, 0.012f, Carpentry.PLANK, h, Carpentry.dye(FRESH, 0.85f + 0.2f * h), 0f, 0f, 0f);
        }
        float[] a = at(f, BACK + way * a0, RING - 0.21f), b = at(f, BACK + way * a1, RING - 0.21f);
        for (int row = 0; row < 2; row++) {
            float y = 0.75f + 1.35f * row;
            c.log(a[0], map.groundAt(a[0], a[1]) + y, a[1], b[0], map.groundAt(b[0], b[1]) + y, b[1], 0.070f, 0.065f, Carpentry.LOG, 0.3f + 0.4f * row, Carpentry.dye(OAK, 0.95f), 0f, 0f, 0f);
        }
        for (int q = 0; q < 3; q++) {
            float h = hash(f.site.x + k * 3 + q, f.site.z, 3);
            if (h < 0.55f) {
                // Of the wall that stood there before.
                float t = BACK + way * (a0 + (a1 - a0) * h);
                float[] p = at(f, t, RING + 0.42f);
                float r = 0.22f + 0.30f * h;
                c.crag(p[0], map.groundAt(p[0], p[1]) + r * 0.35f, p[1], (float) Math.cos(t), (float) Math.sin(t), r * 1.3f, r * 0.8f, r * 0.8f, h, Carpentry.dye(h < 0.3f ? WARM : GREY, 0.8f + 0.4f * h), false);
            }
        }
        // The walk behind the palisade, over the half that is seen from within.
        if (work > 0.85f && i >= 1 && i < half * 0.52f) {
            float mid = BACK + way * (a0 + a1) / 2f, ca = (float) Math.cos(mid), sa = (float) Math.sin(mid), len = (a1 - a0) * (RING - 0.7f) / 2f * 1.03f;
            float g = (map.groundAt(a[0], a[1]) + map.groundAt(b[0], b[1])) / 2f + 1.42f;
            for (int q = 0; q < 3; q++) {
                float[] p = at(f, mid, RING - 0.45f - 0.29f * q);
                float h = hash(p[0], p[1], 4);
                c.beam(p[0], g, p[1], new float[]{ca * 0.138f, 0f, sa * 0.138f}, new float[]{-sa * len, 0f, ca * len}, new float[]{0f, 0.035f, 0f}, h, Carpentry.dye(BOARD, 0.86f + 0.3f * h));
            }
            float[] in = at(f, mid, RING - 1.10f);
            c.log(in[0], map.groundAt(in[0], in[1]) - 0.2f, in[1], in[0], g, in[1], 0.085f, 0.080f, Carpentry.LOG, 0.5f, Carpentry.dye(OAK, 0.9f), 1f, 0f, 0f);
            float[] out = at(f, mid, RING - 0.2f);
            c.log(in[0], g - 0.07f, in[1], out[0], g - 0.07f, out[1], 0.060f, 0.060f, Carpentry.LOG, 0.2f, Carpentry.dye(OAK, 0.95f), 1f, 0f, 0f);
            if (i == 3) {
                // A ladder up to it.
                float[] foot = at(f, mid, RING - 2.05f), top = at(f, mid, RING - 1.12f);
                float fg = map.groundAt(foot[0], foot[1]);
                for (int e = -1; e <= 1; e += 2) {
                    c.log(foot[0] - sa * 0.24f * e, fg - 0.05f, foot[1] + ca * 0.24f * e, top[0] - sa * 0.22f * e, g + 0.55f, top[1] + ca * 0.22f * e, 0.045f, 0.040f, Carpentry.LOG, 0.4f, Carpentry.dye(BOARD, 1f), 0f, 0f, 0f);
                }
                for (int q = 1; q < 6; q++) {
                    float t = q / 6f, x = foot[0] + (top[0] - foot[0]) * t, z = foot[1] + (top[1] - foot[1]) * t, y = fg + (g + 0.55f - fg) * t;
                    c.log(x - sa * 0.25f, y, z + ca * 0.25f, x + sa * 0.25f, y, z - ca * 0.25f, 0.028f, 0.028f, Carpentry.LOG, 0.2f * q, Carpentry.dye(BOARD, 0.9f), 0f, 0f, 0f);
                }
            }
        }
    }

    /** Two great posts each side, a walk over the way in, its parapet of boards, and the lord's shield. */
    private void gate(Carpentry c, Fort f) {
        float ca = (float) Math.cos(GATE), sa = (float) Math.sin(GATE), half = RING * (float) Math.sin(OPEN);
        float mx = f.site.x + ca * RING * (float) Math.cos(OPEN), mz = f.site.z + sa * RING * (float) Math.cos(OPEN), top = 0f;
        for (int e = -1; e <= 1; e += 2) {
            top = Math.max(top, map.groundAt(mx - sa * half * e, mz + ca * half * e));
        }
        top += 3.55f;
        float[] post = Carpentry.dye(OAK, 0.98f);
        for (int e = -1; e <= 1; e += 2) {
            for (int d = -1; d <= 1; d += 2) {
                float x = mx - sa * half * e + ca * 0.55f * d, z = mz + ca * half * e + sa * 0.55f * d, g = map.groundAt(x, z);
                c.log(x, g - 0.4f, z, x, top + 0.95f, z, 0.185f, 0.165f, Carpentry.LOG, hash(x, z, 5), post, 1f, 0.004f, 0f);
                c.log(x, top + 0.95f, z, x, top + 1.16f, z, 0.165f, 0.02f, Carpentry.PLANK, 0.4f, Carpentry.dye(FRESH, 0.95f), 0f, 0f, 0f);
            }
            for (int d = -1; d <= 1; d += 2) {
                // Knees under the walk.
                float x = mx - sa * half * e + ca * 0.55f * d, z = mz + ca * half * e + sa * 0.55f * d;
                c.log(x, top - 0.85f, z, x + sa * 0.75f * e, top - 0.12f, z - ca * 0.75f * e, 0.075f, 0.075f, Carpentry.LOG, 0.7f, post, 1f, 0f, 0f);
            }
        }
        for (int d = -1; d <= 1; d += 2) {
            c.log(mx - sa * (half + 0.35f) + ca * 0.55f * d, top - 0.08f, mz + ca * (half + 0.35f) + sa * 0.55f * d, mx + sa * (half + 0.35f) + ca * 0.55f * d, top - 0.08f, mz - ca * (half + 0.35f) + sa * 0.55f * d, 0.13f, 0.12f, Carpentry.LOG,
                    0.3f, post, 1f, 0f, 0f);
        }
        for (int k = 0; k < 4; k++) {
            float d = -0.55f + 0.37f * k, h = hash(mx + k, mz, 6);
            c.beam(mx + ca * d, top + 0.05f, mz + sa * d, new float[]{ca * 0.175f, 0f, sa * 0.175f}, new float[]{-sa * (half + 0.25f), 0f, ca * (half + 0.25f)}, new float[]{0f, 0.035f, 0f}, h, Carpentry.dye(BOARD, 0.86f + 0.3f * h));
        }
        int n = 9;
        for (int k = 0; k < n; k++) {
            float s = -half + 2f * half * (k + 0.5f) / n, h = hash(mx, mz + k, 7), high = 0.52f + (k % 2 == 0 ? 0.20f : 0f);
            c.beam(mx - sa * s + ca * 0.72f, top + high, mz + ca * s + sa * 0.72f, new float[]{-sa * half / n * 0.94f, 0f, ca * half / n * 0.94f}, new float[]{0f, high, 0f}, new float[]{ca * 0.03f, 0f, sa * 0.03f}, h, Carpentry.dye(BOARD, 0.84f + 0.34f * h));
        }
        if (f.owner != null) {
            shield(c, mx + ca * 0.80f, top + 0.52f, mz + sa * 0.80f, ca, sa, 0.46f, f.owner);
        }
    }

    /** A lord's shield hung flat, its face toward (nx, nz). */
    private static void shield(Carpentry c, float x, float y, float z, float nx, float nz, float s, Faction owner) {
        float[] paint = Carpentry.dye(Encampments.rgb(owner), 1f), pale = Carpentry.dye(0xE0D8C0, 1f);
        float[][] edge = {{-0.8f, 1f}, {0.8f, 1f}, {0.84f, 0.1f}, {0.55f, -0.6f}, {0f, -1.15f}, {-0.55f, -0.6f}, {-0.84f, 0.1f}};
        for (int layer = 0; layer < 2; layer++) {
            float k = s * (layer == 0 ? 1.14f : 1f), out = 0.02f * layer;
            for (int i = 0; i < edge.length; i++) {
                float[] a = edge[i], b = edge[(i + 1) % edge.length];
                float[][] q = {{0f, 0f}, a, b, {0f, 0f}};
                float[][] p = new float[4][];
                for (int v = 0; v < 4; v++) {
                    p[v] = new float[]{x - nz * q[v][0] * k + nx * out, y + q[v][1] * k, z + nx * q[v][0] * k + nz * out, q[v][0], q[v][1]};
                }
                c.board(p, nx, 0f, nz, 0.4f, layer == 0 ? pale : paint);
            }
        }
        // A pale cross over it.
        c.beam(x + nx * 0.035f, y - 0.05f * s, z + nz * 0.035f, new float[]{-nz * 0.10f * s, 0f, nx * 0.10f * s}, new float[]{0f, 0.92f * s, 0f}, new float[]{nx * 0.006f, 0f, nz * 0.006f}, 0.5f, pale);
        c.beam(x + nx * 0.035f, y + 0.25f * s, z + nz * 0.035f, new float[]{0f, 0.10f * s, 0f}, new float[]{-nz * 0.70f * s, 0f, nx * 0.70f * s}, new float[]{nx * 0.006f, 0f, nz * 0.006f}, 0.5f, pale);
    }

    /** One leaf of the gate, about its hinge, lying along its own z. */
    private Node leaf(Fort f, int e) {
        float ca = (float) Math.cos(GATE), sa = (float) Math.sin(GATE), half = RING * (float) Math.sin(OPEN) - 0.16f, side = e == 0 ? 1f : -1f;
        float hx = f.site.x + ca * RING * (float) Math.cos(OPEN) - sa * half * side, hz = f.site.z + sa * RING * (float) Math.cos(OPEN) + ca * half * side;
        Carpentry c = new Carpentry();
        int n = 5;
        float wide = half - 0.03f;
        for (int k = 0; k < n; k++) {
            float h = hash(k, e, 8), z = -side * wide * (k + 0.5f) / n;
            c.beam(0f, 1.42f, z, new float[]{0f, 0f, wide / n / 2f * 0.95f}, new float[]{0f, 1.32f + 0.05f * h, 0f}, new float[]{0.05f, 0f, 0f}, h, Carpentry.dye(BOARD, 0.80f + 0.32f * h));
        }
        for (int q = 0; q < 3; q++) {
            for (int d = -1; d <= 1; d += 2) {
                c.beam(0.062f * d, 0.50f + 0.92f * q, -side * wide * 0.5f, new float[]{0f, 0.065f, 0f}, new float[]{0f, 0f, wide * 0.48f}, new float[]{0.012f, 0f, 0f}, 0.3f, Carpentry.dye(IRON, 1f));
            }
        }
        Node leaf = new Node("gate leaf");
        Geometry g = BridgeMesh.unpicked("gate leaf", solid);
        g.setMesh(c.mesh());
        g.updateModelBound();
        leaf.attachChild(g);
        leaf.setLocalTranslation(hx, map.groundAt(hx, hz), hz);
        return leaf;
    }

    private static final float HOUSE_A = -0.62f, HOUSE_R = 5.0f;

    /** Where the garrison sleeps: walls of boards, a roof of shingles down to a man's shoulder. */
    private void house(Carpentry c, Fort f, float built) {
        float[] m = at(f, HOUSE_A, HOUSE_R);
        // Along the palisade behind it, its door to the yard.
        float nx = -(float) Math.cos(HOUSE_A), nz = -(float) Math.sin(HOUSE_A), ax = -nz, az = nx, g = Float.MAX_VALUE, lng = 2.35f, deep = 1.35f, wall = 2.05f;
        for (int q = 0; q < 4; q++) {
            g = Math.min(g, map.groundAt(m[0] + ax * lng * (q % 2 * 2 - 1) + nx * deep * (q / 2 * 2 - 1), m[1] + az * lng * (q % 2 * 2 - 1) + nz * deep * (q / 2 * 2 - 1)));
        }
        float base = Math.max(g, map.groundAt(m[0], m[1]) - 0.5f);
        float[] post = Carpentry.dye(OAK, 0.95f);
        for (int i = -1; i <= 1; i++) {
            for (int e = -1; e <= 1; e += 2) {
                float x = m[0] + ax * lng * i + nx * deep * e, z = m[1] + az * lng * i + nz * deep * e;
                c.log(x, base - 0.5f, z, x, base + wall, z, 0.11f, 0.10f, Carpentry.LOG, 0.3f + 0.2f * i, post, 1f, 0f, 0f);
            }
        }
        if (built > 0.35f) {
            c.beam(m[0], base + wall / 2f, m[1], new float[]{nx * (deep - 0.08f), 0f, nz * (deep - 0.08f)}, new float[]{0f, wall / 2f, 0f}, new float[]{ax * (lng - 0.08f), 0f, az * (lng - 0.08f)}, 0.4f, Carpentry.dye(DARK, 1f));
            for (int e = -1; e <= 1; e += 2) {
                for (int k = 0; k < 13; k++) {
                    float s = -lng + 2f * lng * (k + 0.5f) / 13f, h = hash(m[0] + k, m[1] + e, 9);
                    boolean door = e == 1 && (k == 5 || k == 6 || k == 7);
                    if (door) {
                        continue;
                    }
                    c.beam(m[0] + ax * s + nx * deep * e, base + wall / 2f - 0.15f, m[1] + az * s + nz * deep * e, new float[]{ax * lng / 13f * 0.96f, 0f, az * lng / 13f * 0.96f}, new float[]{0f, wall / 2f + 0.15f, 0f}, new float[]{nx * 0.03f, 0f, nz * 0.03f}, h,
                            Carpentry.dye(BOARD, 0.80f + 0.34f * h));
                }
                for (int k = 0; k < 8; k++) {
                    float s = -deep + 2f * deep * (k + 0.5f) / 8f, h = hash(m[0] + e, m[1] + k, 10), top = wall + (deep - Math.abs(s)) * 0.80f;
                    c.beam(m[0] + nx * s + ax * lng * e, base + top / 2f - 0.15f, m[1] + nz * s + az * lng * e, new float[]{nx * deep / 8f * 0.96f, 0f, nz * deep / 8f * 0.96f}, new float[]{0f, top / 2f + 0.15f, 0f}, new float[]{ax * 0.03f, 0f, az * 0.03f}, h,
                            Carpentry.dye(BOARD, 0.80f + 0.34f * h));
                }
            }
        }
        if (built < 0.7f) {
            return;
        }
        float run = deep + 0.42f, slope = 0.80f, l = (float) Math.sqrt(1f + slope * slope), ridge = base + wall + deep * slope + 0.05f;
        int rows = 7, across = 15;
        for (int e = -1; e <= 1; e += 2) {
            for (int r = 0; r < rows; r++) {
                for (int k = 0; k < across; k++) {
                    float h = hash(m[0] + k + 20 * r, m[1] + e, 11), out = run * (r + 0.55f) / rows, s = -(lng + 0.3f) + 2f * (lng + 0.3f) * (k + 0.5f + (r % 2 == 0 ? 0f : 0.18f)) / across, half = run / rows * 0.70f;
                    c.beam(m[0] + ax * s + nx * out * e, ridge - out * slope + 0.05f + 0.02f * h, m[1] + az * s + nz * out * e, new float[]{ax * (lng + 0.3f) / across * 0.93f, 0f, az * (lng + 0.3f) / across * 0.93f},
                            new float[]{nx * half * e, -half * slope * 0.90f, nz * half * e}, new float[]{nx * 0.012f * slope / l * e, 0.016f / l, nz * 0.012f * slope / l * e}, h, Carpentry.dye(SHINGLE, 0.76f + 0.42f * h));
                }
            }
        }
        c.beam(m[0], ridge + 0.09f, m[1], new float[]{nx * 0.10f, 0f, nz * 0.10f}, new float[]{ax * (lng + 0.34f), 0f, az * (lng + 0.34f)}, new float[]{0f, 0.035f, 0f}, 0.3f, Carpentry.dye(OAK, 0.9f));
    }

    /** The old keep built up again: dressed courses, slits, a door, and battlements once it is high enough. */
    private void tower(Carpentry c, Fort f, float up, boolean done) {
        int courses = Math.round((TOP + 0.4f) / COURSE), now = Math.max(3, Math.round(courses * up));
        float y0 = f.foot - 0.4f, high = now * COURSE;
        c.beam(f.tx, y0 + high / 2f - 0.05f, f.tz, new float[]{HALF - 0.22f, 0f, 0f}, new float[]{0f, high / 2f - 0.05f, 0f}, new float[]{0f, 0f, HALF - 0.22f}, 0.5f, Carpentry.dye(0x57524A, 1f));
        for (int r = 0; r < now; r++) {
            course(c, f, y0 + COURSE * (r + 0.5f), HALF + (r < 3 ? 0.10f : 0f), r, r == now - 1 && !done ? 0.6f : 1f);
        }
        // The door is a man's height above the yard, up its own steps, on the side toward the gate.
        float dy = f.foot + 0.55f, dz = f.tz + HALF + 0.06f;
        if (high > 3.4f) {
            for (int k = 0; k < 4; k++) {
                float h = hash(f.tx + k, f.tz, 12);
                c.beam(f.tx - 0.45f + 0.30f * k, dy + 1.05f, dz + 0.02f, new float[]{0.142f, 0f, 0f}, new float[]{0f, 1.05f, 0f}, new float[]{0f, 0f, 0.03f}, h, Carpentry.dye(0x8A7050, 0.85f + 0.3f * h));
            }
            for (int q = 0; q < 2; q++) {
                c.beam(f.tx, dy + 0.5f + 1.1f * q, dz + 0.06f, new float[]{0f, 0.05f, 0f}, new float[]{0.56f, 0f, 0f}, new float[]{0f, 0f, 0.012f}, 0.4f, Carpentry.dye(IRON, 1f));
            }
            for (int e = -1; e <= 1; e += 2) {
                c.block(f.tx + 0.72f * e, dy + 1.05f, dz + 0.02f, new float[]{0.13f, 0f, 0f}, new float[]{0f, 1.1f, 0f}, new float[]{0f, 0f, 0.09f}, 0.4f, Carpentry.dye(0xC4BCAC, 1f));
            }
            c.block(f.tx, dy + 2.26f, dz + 0.02f, new float[]{0f, 0.16f, 0f}, new float[]{0.86f, 0f, 0f}, new float[]{0f, 0f, 0.10f}, 0.6f, Carpentry.dye(0xC4BCAC, 1f));
            for (int k = 0; k < 3; k++) {
                c.block(f.tx, dy - 0.10f - 0.24f * k, dz + 0.24f + 0.30f * k, new float[]{0.80f, 0f, 0f}, new float[]{0f, 0.14f, 0f}, new float[]{0f, 0f, 0.20f}, 0.2f * k, Carpentry.dye(GREY, 0.9f + 0.08f * k));
            }
        }
        for (int k = 0; k < 2; k++) {
            float y = f.foot + 3.6f + 1.45f * k;
            if (y + 0.6f > y0 + high) {
                break;
            }
            for (int face = 0; face < 2; face++) {
                float s = k == 0 ? 0.55f : -0.35f, x = face == 0 ? f.tx + s : f.tx + HALF + 0.02f, z = face == 0 ? f.tz + HALF + 0.02f : f.tz + s;
                c.beam(x, y, z, face == 0 ? new float[]{0.09f, 0f, 0f} : new float[]{0f, 0f, 0.09f}, new float[]{0f, 0.44f, 0f}, face == 0 ? new float[]{0f, 0f, 0.05f} : new float[]{0.05f, 0f, 0f}, 0.5f, Carpentry.dye(DARK, 1f));
            }
        }
        if (!done) {
            scaffold(c, f, y0 + high);
            return;
        }
        float top = f.foot + TOP;
        for (int k = 0; k < 9; k++) {
            float h = hash(f.tx, f.tz + k, 13);
            c.beam(f.tx - 1.68f + 0.42f * k, top, f.tz, new float[]{0.20f, 0f, 0f}, new float[]{0f, 0f, 1.75f}, new float[]{0f, 0.04f, 0f}, h, Carpentry.dye(BOARD, 0.85f + 0.3f * h));
        }
        // Corbels, and the parapet out on them.
        for (int face = 0; face < 4; face++) {
            float nx = face == 0 ? 1f : face == 1 ? -1f : 0f, nz = face == 2 ? 1f : face == 3 ? -1f : 0f, ax = Math.abs(nz), az = Math.abs(nx), out = HALF + 0.16f;
            for (int k = 0; k < 6; k++) {
                float s = -1.75f + 0.70f * k;
                c.block(f.tx + nx * out + ax * s, top - 0.18f, f.tz + nz * out + az * s, new float[]{ax * 0.11f, 0f, az * 0.11f}, new float[]{nx * 0.15f, 0f, nz * 0.15f}, new float[]{0f, 0.16f, 0f}, 0.15f * k, Carpentry.dye(GREY, 0.92f));
            }
            for (int k = 0; k < 7; k++) {
                float s = -1.92f + 0.64f * k, h = hash(f.tx + face, f.tz + k, 14);
                boolean merlon = k % 2 == 0;
                float hi = merlon ? 0.78f : 0.34f;
                c.block(f.tx + nx * out + ax * s, top + hi / 1f, f.tz + nz * out + az * s, new float[]{ax * 0.312f, 0f, az * 0.312f}, new float[]{0f, hi, 0f}, new float[]{nx * 0.16f, 0f, nz * 0.16f}, h, Carpentry.dye(h < 0.35f ? WARM : GREY, 0.88f + 0.24f * h));
            }
        }
        // An iron basket for the fire.
        float bx = f.tx - 0.9f, bz = f.tz - 0.9f;
        c.log(bx, top, bz, bx, top + 1.05f, bz, 0.05f, 0.05f, Carpentry.LOG, 0.5f, Carpentry.dye(IRON, 1f), 0f, 0f, 0f);
        c.turned(bx, top + 1.0f, bz, new float[]{0.14f, 0.30f, 0.36f, 0.30f}, new float[]{0f, 0.14f, 0.40f, 0.41f}, 9, Carpentry.CAP + 0.5f, Carpentry.dye(IRON, 0.9f), 0f);
        if (f.owner != null) {
            shield(c, f.tx, f.foot + 3.62f, f.tz + HALF + 0.05f, 0f, 1f, 0.42f, f.owner);
        }
    }

    /** One course of stones round the four sides, the joints over the middles of those below, long stones at the corners. */
    private void course(Carpentry c, Fort f, float y, float half, int row, float whole) {
        int n = 5;
        for (int face = 0; face < 4; face++) {
            float nx = face == 0 ? 1f : face == 1 ? -1f : 0f, nz = face == 2 ? 1f : face == 3 ? -1f : 0f, ax = Math.abs(nz), az = Math.abs(nx);
            float shift = (row + face / 2) % 2 == 0 ? 0f : 0.5f, step = 2f * half / n;
            for (int k = 0; k <= n; k++) {
                float a = Math.max(-half, -half + step * (k - shift)), b = Math.min(half, -half + step * (k + 1 - shift));
                if (b - a < 0.1f || hash(f.tx + k + face * 9, f.tz + row, 15) > whole) {
                    continue;
                }
                float s = (a + b) / 2f, h = hash(f.tx + k + face * 7, f.tz + row * 3, 16), out = half - 0.13f + 0.035f * h;
                c.block(f.tx + nx * out + ax * s, y, f.tz + nz * out + az * s, new float[]{ax * (b - a) / 2f * 0.975f, 0f, az * (b - a) / 2f * 0.975f}, new float[]{0f, COURSE / 2f * 0.955f, 0f}, new float[]{nx * 0.15f, 0f, nz * 0.15f}, h,
                        Carpentry.dye(h < 0.30f ? WARM : GREY, 0.80f + 0.36f * h));
            }
        }
    }

    /** Poles lashed together about what is built so far, boards on them, and a crane for the stones. */
    private void scaffold(Carpentry c, Fort f, float top) {
        float out = HALF + 0.75f;
        float[] pole = Carpentry.dye(0xB2A488, 1f);
        for (int k = 0; k < 8; k++) {
            float s = -out + 2f * out * (k % 4) / 3f, x = k < 4 ? f.tx + s : f.tx + out, z = k < 4 ? f.tz + out : f.tz + s;
            c.log(x, map.groundAt(x, z) - 0.2f, z, x, top + 1.1f, z, 0.060f, 0.045f, Carpentry.LOG, 0.1f * k, pole, 0f, 0.01f, 0f);
        }
        for (float y = f.foot + 2.0f; y < top; y += 1.9f) {
            c.log(f.tx - out, y, f.tz + out, f.tx + out, y, f.tz + out, 0.045f, 0.045f, Carpentry.LOG, 0.4f, pole, 0f, 0f, 0f);
            c.log(f.tx + out, y, f.tz - out, f.tx + out, y, f.tz + out, 0.045f, 0.045f, Carpentry.LOG, 0.6f, pole, 0f, 0f, 0f);
            for (int q = 0; q < 2; q++) {
                float d = HALF + 0.28f + 0.30f * q;
                c.beam(f.tx, y + 0.07f, f.tz + d, new float[]{0f, 0f, 0.14f}, new float[]{out, 0f, 0f}, new float[]{0f, 0.022f, 0f}, 0.3f * q, Carpentry.dye(BOARD, 1f));
                c.beam(f.tx + d, y + 0.07f, f.tz, new float[]{0.14f, 0f, 0f}, new float[]{0f, 0f, out}, new float[]{0f, 0.022f, 0f}, 0.3f * q + 0.2f, Carpentry.dye(BOARD, 0.95f));
            }
        }
        c.log(f.tx, top, f.tz, f.tx, top + 1.9f, f.tz, 0.09f, 0.08f, Carpentry.LOG, 0.2f, pole, 0f, 0f, 0f);
        c.log(f.tx - 0.6f, top + 1.55f, f.tz - 0.6f, f.tx + 2.2f, top + 2.1f, f.tz + 2.2f, 0.07f, 0.055f, Carpentry.LOG, 0.7f, pole, 0f, 0f, 0f);
        c.log(f.tx + 2.1f, top + 2.05f, f.tz + 2.1f, f.tx + 2.1f, top + 0.25f, f.tz + 2.1f, 0.020f, 0.020f, Carpentry.ROPE, 0.5f, Carpentry.dye(0xA89468, 1f), 0f, 0f, 0f);
        c.block(f.tx + 2.1f, top + 0.06f, f.tz + 2.1f, new float[]{0.24f, 0f, 0f}, new float[]{0f, 0.19f, 0f}, new float[]{0f, 0f, 0.17f}, 0.4f, Carpentry.dye(GREY, 1f));
    }

    /** What is still to be built with, less of it as the work goes on. */
    private void stock(Carpentry c, Fort f, float work) {
        float[] p = at(f, 0.25f, 9.6f), q = at(f, 1.45f, 9.6f);
        int logs = Math.max(2, Math.round(9 * (1f - work)));
        for (int k = 0; k < logs; k++) {
            int row = k < 4 ? 0 : k < 7 ? 1 : 2, in = k < 4 ? k : k < 7 ? k - 4 : k - 7;
            float x = p[0] + (in + 0.5f * row) * 0.37f, y = map.groundAt(p[0], p[1]) + 0.17f + 0.31f * row, h = hash(k, f.site.x, 17);
            c.log(x, y, p[1] - 1.5f, x, y, p[1] + 1.5f + 0.2f * h, 0.175f, 0.165f, Carpentry.LOG, h, Carpentry.dye(OAK, 0.85f + 0.3f * h), 0f, 0.006f, 0f);
        }
        int stones = Math.max(3, Math.round(12 * (1f - work)));
        for (int k = 0; k < stones; k++) {
            int row = k / 5;
            float h = hash(k, f.site.z, 18), x = q[0] + (k % 5) * 0.52f + 0.26f * row, y = map.groundAt(q[0], q[1]) + 0.18f + 0.37f * row;
            c.block(x, y, q[1] + 0.1f * h, new float[]{0.24f, 0f, 0f}, new float[]{0f, 0.18f, 0f}, new float[]{0f, 0f, 0.20f}, h, Carpentry.dye(h < 0.3f ? WARM : GREY, 0.85f + 0.3f * h));
        }
    }

    /** Barrels by the tower steps, and wood for the fire along the wall. */
    private void yard(Carpentry c, Fort f) {
        for (int k = 0; k < 3; k++) {
            float x = f.tx + HALF + 0.75f + 0.1f * k, z = f.tz + 0.9f - 0.78f * k, h = hash(k, f.site.x, 19);
            c.barrel(x, map.groundAt(x, z), z, 0.34f, 0.94f, h, Carpentry.dye(0xA08E72, 0.9f + 0.2f * h), Carpentry.dye(IRON, 1f));
        }
        float[] w = at(f, 2.0f, 6.45f);
        float ax = -(float) Math.sin(2.0f), az = (float) Math.cos(2.0f), g = map.groundAt(w[0], w[1]);
        for (int k = 0; k < 15; k++) {
            int row = k / 5;
            float h = hash(k, f.site.z, 20), s = (k % 5 - 2) * 0.25f + 0.12f * (row % 2), nx = (float) Math.cos(2.0f), nz = (float) Math.sin(2.0f);
            c.log(w[0] + ax * s - nx * 0.5f, g + 0.13f + 0.21f * row, w[1] + az * s - nz * 0.5f, w[0] + ax * s + nx * 0.35f, g + 0.13f + 0.21f * row, w[1] + az * s + nz * 0.35f, 0.115f, 0.108f, Carpentry.LOG, h, Carpentry.dye(0x9A8A74, 0.8f + 0.4f * h), 0f, 0f, 0f);
        }
    }
}
