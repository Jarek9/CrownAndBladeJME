package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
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
import com.jme3.scene.Spatial;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
/**
 * The boats: fishers' and soldiers' under way, the broad one a lord crosses in
 * with his horse, and those that lie at a village's landing, moored or drawn
 * up and turned over. Clinker-built hulls of solid wood; who is in them, and
 * how they ride the water, is in WorldSprites and Landing.
 */
public final class Fleet {

    static final int BOAT = 0, BARGE = 1, MOORED = 2, HAULED = 3;
    /** Half the length of a boat and of the broad one. */
    static final float LENGTH = 2.1f, LONG = 3.2f;
    private static final float WIDTH = 0.74f, BROAD = 1.05f, SHEER = 0.64f, KEEL = 0.20f;
    /** The boards one stands on: above the water, which would else be seen inside. */
    private static final float FLOOR = 0.20f;
    private static final int[] WOOD = {0xA48C6C, 0x9A8262, 0xAE9676, 0x927A5C};
    private static final int RIM = 0x7E684C, DARK = 0x4C4238, HEMP = 0xC4B48E, IRON = 0x6E6A64, OAR = 0xB8A07A;

    private static final class Afloat {
        final Geometry geom;
        int kind = -1;

        Afloat(Geometry geom) {
            this.geom = geom;
        }
    }

    private final BattleMap map;
    private final Node node = new Node("fleet");
    private final Material moving, solid;
    private final Mesh[] hulls = new Mesh[4];
    private final List<Afloat> all = new ArrayList<>();
    private final Map<Landing.Berth, Geometry> ropes = new IdentityHashMap<>();
    /** Which way each was heading, so that it comes round rather than jumps. */
    private final Map<Object, float[]> headings = new java.util.WeakHashMap<>();
    private int used;

    public Fleet(AssetManager assets, BattleMap map) {
        this.map = map;
        solid = BridgeMesh.timber(assets, false);
        moving = BridgeMesh.timber(assets, false);
        moving.setBoolean("Turning", true);
    }

    public Node node() {
        return node;
    }

    /** For tests: hulls shown last, corners of each kind. */
    public int[] counts() {
        return new int[]{used, mesh(0).getVertexCount(), mesh(1).getVertexCount(), mesh(2).getVertexCount(), mesh(3).getVertexCount()};
    }

    public void light(float time, ColorRGBA tint, float clouds, float mist, Wind air, float snow, float wet, float blaze) {
        BridgeMesh.light(solid, time, tint, clouds, mist, air, snow, wet, blaze);
        BridgeMesh.light(moving, time, tint, clouds, mist, air, snow * 0.7f, wet, blaze);
    }

    public void fires(Vector4f[] fires, int count) {
        BridgeMesh.fires(solid, fires, count);
        BridgeMesh.fires(moving, fires, count);
    }

    /** Before any is put out in a frame: those nobody asked for in the last are gone. */
    void begin() {
        for (int i = used; i < all.size(); i++) {
            all.get(i).geom.setCullHint(Spatial.CullHint.Always);
        }
        used = 0;
        for (Geometry g : ropes.values()) {
            g.setCullHint(Spatial.CullHint.Always);
        }
    }

    /** The way someone's boat points as it comes round to a direction of Unit, in radians about y. */
    float heading(Object who, int dir, float seconds) {
        float[] f = WorldSprites.ahead(dir);
        float to = (float) Math.atan2(-f[1], f[0]);
        float[] was = headings.computeIfAbsent(who, k -> new float[]{to});
        float off = (float) Math.IEEEremainder(to - was[0], Math.PI * 2);
        was[0] += Math.max(-seconds * 2.6f, Math.min(seconds * 2.6f, off));
        return was[0];
    }

    /**
     * @param yaw  about y, its bow along +x at 0
     * @param roll over to one side as the viewer sees it, as SpriteBatch has it
     */
    void put(int kind, float x, float y, float z, float yaw, float roll, float size) {
        if (used == all.size()) {
            Geometry g = BridgeMesh.unpicked("boat", moving);
            node.attachChild(g);
            all.add(new Afloat(g));
        }
        Afloat a = all.get(used++);
        if (a.kind != kind) {
            a.kind = kind;
            a.geom.setMesh(mesh(kind));
            a.geom.updateModelBound();
        }
        a.geom.setCullHint(Spatial.CullHint.Inherit);
        a.geom.setLocalTranslation(x, y, z);
        a.geom.setLocalScale(size);
        a.geom.setLocalRotation(new Quaternion().fromAngleAxis(roll, new Vector3f(0.70710678f, 0f, 0.70710678f)).mult(new Quaternion().fromAngleAxis(yaw, Vector3f.UNIT_Y)));
    }

    /** A boat at its berth, with its rope and stake. */
    void lie(Landing.Berth b, float y, float roll) {
        float[] f = WorldSprites.ahead(b.dir);
        float away = 1f - b.shown, yaw = (float) Math.atan2(-f[1], f[0]);
        if (b.ashore) {
            // Dragged up from where it came.
            put(HAULED, b.x, y - 0.5f * away, b.z, yaw, 0f, 1f);
            return;
        }
        put(MOORED, b.x - f[0] * 1.6f * away, y, b.z - f[1] * 1.6f * away, yaw, roll, 1f);
        Geometry rope = ropes.get(b);
        if (rope == null) {
            rope = BridgeMesh.unpicked("mooring", solid);
            Carpentry c = new Carpentry();
            float sx = b.x + f[0] * (LENGTH + 1.25f) - f[1] * 0.25f, sz = b.z + f[1] * (LENGTH + 1.25f) + f[0] * 0.25f, g = map.groundAt(sx, sz);
            c.log(sx, g - 0.3f, sz, sx + f[0] * 0.08f, g + 0.85f, sz + f[1] * 0.08f, 0.075f, 0.065f, Carpentry.PILE, 0.4f, Carpentry.dye(0xA8987C, 1f), 0f, 0f, -99f);
            float ax = b.x + f[0] * LENGTH * 1.01f, ay = SettlementMesh.surface(map, b.x, b.z) + 0.62f, az = b.z + f[1] * LENGTH * 1.01f, bx = sx + f[0] * 0.05f, by = g + 0.60f, bz = sz + f[1] * 0.05f;
            float[] hemp = Carpentry.dye(HEMP, 1f);
            for (int k = 0; k < 7; k++) {
                float t = k / 7f, u = (k + 1) / 7f, dt = -0.22f * 4f * t * (1f - t), du = -0.22f * 4f * u * (1f - u);
                c.log(ax + (bx - ax) * t, ay + (by - ay) * t + dt, az + (bz - az) * t, ax + (bx - ax) * u, ay + (by - ay) * u + du, az + (bz - az) * u, 0.024f, 0.024f, Carpentry.ROPE, 0.1f * k, hemp, 0f, 0f, 0f);
            }
            for (int k = 0; k < 3; k++) {
                c.turned(bx, by - 0.07f + 0.05f * k, bz, new float[]{0.092f, 0.096f, 0.092f}, new float[]{0f, 0.024f, 0.048f}, 9, Carpentry.ROPE + 0.4f, hemp, 0f);
            }
            rope.setMesh(c.mesh());
            rope.updateModelBound();
            node.attachChild(rope);
            ropes.put(b, rope);
        }
        rope.setCullHint(b.shown > 0.95f ? Spatial.CullHint.Inherit : Spatial.CullHint.Always);
    }

    // -------------------------------------------------------------- the hulls

    private Mesh mesh(int kind) {
        if (hulls[kind] == null) {
            Carpentry c = new Carpentry();
            boolean broad = kind == BARGE;
            hull(c, broad ? LONG : LENGTH, broad ? BROAD : WIDTH, kind == HAULED);
            if (kind == MOORED) {
                gear(c);
            } else if (kind == HAULED) {
                turnOver(c);
            } else if (broad) {
                straw(c);
            }
            hulls[kind] = c.mesh();
        }
        return hulls[kind];
    }

    private static float hash(float a, float b, int k) {
        return Churchyards.hash(a, b, k);
    }

    /** Half the breadth at so far along, -1 the stern .. 1 the bow: pointed before, fuller aft. */
    private static float half(float u, float wide) {
        return wide * (float) Math.pow(Math.max(0, 1 - Math.pow(Math.abs(u), u > 0 ? 1.8 : 2.8)), 0.62);
    }

    private static float sheer(float u) {
        return SHEER + 0.24f * u * u * Math.abs(u);
    }

    /** A point of the shell: so far along, so far down from the rim (0..1) and so far in from the outside. */
    private static float[] shell(float u, float t, float length, float wide, int side, float in) {
        double th = Math.PI / 2 * Math.min(1f, t);
        float h = half(u, wide), c = (float) Math.cos(th), s = (float) Math.sin(th), top = sheer(u), x = Math.max(0f, h * (float) Math.pow(c, 0.85) - in * c);
        return new float[]{u * length * (1f - in * 0.3f), top - (top + KEEL * (1f - 0.5f * u * u)) * (float) Math.pow(s, 0.85) + in * s, side * x};
    }

    private static void quad(Carpentry c, float[] a, float[] b, float[] d, float[] e, float ox, float oy, float oz, float u0, float u1, float own, float[] rgb) {
        float ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2], vx = e[0] - a[0], vy = e[1] - a[1], vz = e[2] - a[2];
        float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx, l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (l < 1e-7f) {
            return;
        }
        l = nx * ox + ny * oy + nz * oz < 0f ? -l : l;
        float[][] p = {a, b, d, a, d, e};
        float[] u = {u0, u1, u1, u0, u1, u0}, v = {-1f, -1f, 1f, -1f, 1f, 1f};
        for (int k = 0; k < 6; k++) {
            c.corner(p[k][0], p[k][1], p[k][2], nx / l, ny / l, nz / l, u[k], v[k], Carpentry.PLANK + own, 9f, rgb, 0f);
        }
    }

    /** Strakes lapped one over the next and riveted, ribs, a floor, a rim and posts at both ends. */
    private static void hull(Carpentry c, float length, float wide, boolean over) {
        int along = 16, strakes = 6;
        float[] rim = Carpentry.dye(RIM, 1f), dark = Carpentry.dye(DARK, 1f), iron = Carpentry.dye(IRON, 1.2f);
        for (int side = -1; side <= 1; side += 2) {
            for (int j = 0; j < strakes; j++) {
                float t0 = j / (float) strakes, t1 = (j + 1) / (float) strakes, own = hash(j, side, 601);
                float[] rgb = Carpentry.dye(WOOD[(int) (own * 3.99f)], 0.92f + 0.16f * hash(j, side, 602)), inner = Carpentry.dye(WOOD[(int) (own * 3.99f)], 0.80f);
                for (int i = 0; i < along; i++) {
                    float u0 = -1f + 2f * i / along, u1 = -1f + 2f * (i + 1) / along;
                    // Each stands off a little at its lower edge, over the one below.
                    float[] a = shell(u0, t0, length, wide, side, 0.028f), b = shell(u1, t0, length, wide, side, 0.028f), d = shell(u1, t1 + 0.02f, length, wide, side, 0f), e = shell(u0, t1 + 0.02f, length, wide, side, 0f);
                    quad(c, a, b, d, e, 0f, -0.35f - t0, side, u0 * length, u1 * length, own * 0.9f, rgb);
                    if (j < strakes - 1) {
                        // Its lower edge, in shadow.
                        float[] f = shell(u1, t1 + 0.02f, length, wide, side, 0.03f), g = shell(u0, t1 + 0.02f, length, wide, side, 0.03f);
                        quad(c, e, d, f, g, 0f, -1f, 0f, u0 * length, u1 * length, 0.2f, dark);
                    }
                    if (t0 < 0.75f && !over) {
                        float[] ia = shell(u0, t0, length, wide, side, 0.055f), ib = shell(u1, t0, length, wide, side, 0.055f), id = shell(u1, t1, length, wide, side, 0.055f), ie = shell(u0, t1, length, wide, side, 0.055f);
                        quad(c, ia, ib, id, ie, 0f, 0.6f, -side, u0 * length, u1 * length, own * 0.9f, inner);
                    }
                    if (i % 2 == 1 && j < strakes - 1 && Math.abs(u0) < 0.93f) {
                        float[] n = shell(u0, t1 - 0.03f, length, wide, side, 0f);
                        c.log(n[0], n[1], n[2] - side * 0.01f, n[0], n[1] - 0.006f, n[2] + side * 0.014f, 0.017f, 0.010f, Carpentry.CAP, 0.4f, iron, 0f, 0f, 0f);
                    }
                }
            }
            for (int i = 0; i < along; i++) {
                float u0 = -1f + 2f * i / along, u1 = -1f + 2f * (i + 1) / along;
                float[] a = shell(u0, 0f, length, wide, side, 0.02f), b = shell(u1, 0f, length, wide, side, 0.02f);
                c.log(a[0], a[1] + 0.012f, a[2], b[0], b[1] + 0.012f, b[2], 0.046f, 0.046f, Carpentry.PLANK, 0.4f, rim, 0f, 0f, 0f);
            }
            if (!over) {
                for (int i = 2; i < along - 1; i += 2) {
                    // Ribs, down to the floor.
                    float u = -1f + 2f * i / along;
                    float[] a = shell(u, 0.02f, length, wide, side, 0.075f), b = shell(u, 0.30f, length, wide, side, 0.080f), d = shell(u, 0.66f, length, wide, side, 0.080f);
                    c.log(a[0], a[1], a[2], b[0], b[1], b[2], 0.030f, 0.032f, Carpentry.LOG, 0.3f, Carpentry.dye(WOOD[2], 1.02f), 0f, 0f, 0f);
                    c.log(b[0], b[1], b[2], d[0], Math.max(FLOOR - 0.02f, d[1]), d[2], 0.032f, 0.032f, Carpentry.LOG, 0.3f, Carpentry.dye(WOOD[2], 1.02f), 0f, 0f, 0f);
                }
                for (float pin : new float[]{0.30f, 0.52f}) {
                    // Tholes for the oars, a strop of hide on each.
                    float u = pin / length;
                    float[] a = shell(u, 0f, length, wide, side, 0.02f);
                    c.log(a[0], a[1] + 0.03f, a[2], a[0], a[1] + 0.17f, a[2], 0.022f, 0.018f, Carpentry.LOG, 0.4f, Carpentry.dye(OAR, 1.1f), 0f, 0f, 0f);
                }
            }
        }
        // The posts, and a knob on the stem with a ring to it.
        c.log(length * 0.90f, -KEEL * 0.4f, 0f, length * 1.005f, sheer(1f) - 0.10f, 0f, 0.060f, 0.056f, Carpentry.PLANK, 0.3f, rim, 0f, 0f, 0f);
        c.log(length * 1.005f, sheer(1f) - 0.10f, 0f, length * 1.04f, sheer(1f) + 0.20f, 0f, 0.056f, 0.044f, Carpentry.PLANK, 0.3f, rim, 0f, 0f, 0f);
        c.log(-length * 0.94f, -KEEL * 0.4f, 0f, -length * 1.015f, sheer(1f) + 0.06f, 0f, 0.058f, 0.050f, Carpentry.PLANK, 0.6f, rim, 0f, 0f, 0f);
        c.beam(0f, -KEEL - 0.015f, 0f, new float[]{0f, 0f, 0.035f}, new float[]{length * 0.88f, 0f, 0f}, new float[]{0f, 0.035f, 0f}, 0.4f, rim);
        if (over) {
            return;
        }
        for (int k = -2; k <= 2; k++) {
            float end = length * (0.80f - 0.085f * Math.abs(k));
            c.beam(-length * 0.03f, FLOOR, k * wide * 0.29f, new float[]{0f, 0f, wide * 0.138f}, new float[]{end, 0f, 0f}, new float[]{0f, 0.014f, 0f}, 0.2f * (k + 2), Carpentry.dye(WOOD[(k + 2) & 3], 0.88f + 0.05f * (k + 2)));
        }
        boolean broad = wide > 0.9f;
        for (float at : broad ? new float[]{-0.60f, -0.86f} : new float[]{0.02f, -0.62f}) {
            float h = half(at, wide) - 0.05f;
            c.beam(at * length, 0.42f, 0f, new float[]{0.135f, 0f, 0f}, new float[]{0f, 0f, h}, new float[]{0f, 0.024f, 0f}, 0.5f, Carpentry.dye(WOOD[2], 1.12f));
        }
        for (int k = 0; k < 4; k++) {
            // A coil of line in the bow.
            c.turned(length * 0.70f, FLOOR + 0.02f + 0.045f * k, 0f, new float[]{0.17f - 0.012f * k, 0.18f - 0.012f * k, 0.17f - 0.012f * k}, new float[]{0f, 0.022f, 0.044f}, 12, Carpentry.ROPE + 0.4f, Carpentry.dye(HEMP, 0.9f + 0.05f * k), 0f);
        }
    }

    /** Nobody's just now: the oars laid in, a net with its corks in the bow, a bailer aft. */
    private static void gear(Carpentry c) {
        for (int e = -1; e <= 1; e += 2) {
            float z = 0.30f * e;
            c.log(-1.45f, 0.50f, z, 1.00f, 0.56f, z * 0.8f, 0.030f, 0.026f, Carpentry.PILE, 0.4f, Carpentry.dye(OAR, 1f), 0f, 0f, -99f);
            c.beam(-1.62f, 0.495f, z * 1.02f, new float[]{0f, 0f, 0.075f}, new float[]{0.26f, 0.006f, 0f}, new float[]{0f, 0.013f, 0f}, 0.4f, Carpentry.dye(OAR, 1.08f));
        }
        for (int k = 0; k < 14; k++) {
            float h = hash(k, 3f, 603), a = k * 2.4f, r = 0.26f * (float) Math.sqrt((k + 0.5f) / 14f), x = 0.92f + r * (float) Math.cos(a), z = r * (float) Math.sin(a);
            c.cap(x, FLOOR + 0.02f, z, 0.15f + 0.06f * h, 0.14f + 0.08f * h, h, Carpentry.dye(0xB0A07C, 0.80f + 0.3f * h), 0f);
            if (k % 2 == 0) {
                c.log(x - 0.03f, FLOOR + 0.20f + 0.05f * h, z, x + 0.03f, FLOOR + 0.21f + 0.05f * h, z + 0.02f, 0.045f, 0.045f, Carpentry.CAP, 0.4f, Carpentry.dye(0xD0A470, 1f), 0f, 0f, 0f);
            }
        }
        c.turned(-0.72f, FLOOR + 0.01f, 0.12f, new float[]{0.10f, 0.125f, 0.13f, 0.11f, 0.09f}, new float[]{0f, 0.10f, 0.20f, 0.20f, 0.04f}, 10, Carpentry.CAP + 0.4f, Carpentry.dye(0xB89468, 1f), 0f);
    }

    /** Straw for the horse to stand on, and a rail to keep it from the stern. */
    private static void straw(Carpentry c) {
        for (int k = 0; k < 130; k++) {
            float h = hash(k, 1f, 604), x = -1.3f + 3.3f * hash(k, 2f, 604), z = (hash(k, 3f, 604) - 0.5f) * 1.45f * (1f - 0.25f * Math.abs(x) / 2f), a = h * 9f;
            c.leaf(x, FLOOR + 0.02f + 0.03f * h, z, (float) Math.cos(a), (float) Math.sin(a), 0.24f, 0.013f, 0.03f, 0.02f, h, Carpentry.dye(0xD8C080, 0.85f + 0.3f * h));
        }
        for (int e = -1; e <= 1; e += 2) {
            c.log(-1.28f, 0.60f, 0.86f * e, -1.28f, 1.25f, 0.80f * e, 0.045f, 0.040f, Carpentry.PILE, 0.4f, Carpentry.dye(OAR, 1f), 0f, 0f, -99f);
        }
        c.log(-1.28f, 1.16f, -0.90f, -1.28f, 1.16f, 0.90f, 0.042f, 0.042f, Carpentry.LOG, 0.4f, Carpentry.dye(OAR, 1f), 0f, 0f, 0f);
    }

    /** Keel to the sky across two logs, tarred along the seams, its oars leaned on it. */
    private static void turnOver(Carpentry c) {
        c.flip(0.90f);
        for (int e = -1; e <= 1; e += 2) {
            c.log(1.05f * e, 0.11f, -0.98f, 1.05f * e, 0.11f, 0.98f, 0.125f, 0.115f, Carpentry.LOG, 0.3f + 0.2f * e, Carpentry.dye(0x9A8A70, 1f), 0f, 0.01f, 0f);
        }
        for (int e = -1; e <= 1; e += 2) {
            c.log(-0.55f + 0.35f * e, 0.02f, 1.18f, 0.35f + 0.30f * e, 1.12f, 0.05f, 0.032f, 0.027f, Carpentry.PILE, 0.4f, Carpentry.dye(OAR, 1f), 0f, 0f, -99f);
            c.beam(-0.62f + 0.35f * e, 0.24f, 1.03f, new float[]{0.080f, 0f, 0f}, new float[]{0.14f, 0.19f, -0.19f}, new float[]{0f, 0.010f, 0.012f}, 0.4f, Carpentry.dye(OAR, 1.08f));
        }
        c.turned(1.55f, 0f, 1.05f, new float[]{0.14f, 0.18f, 0.19f, 0.17f, 0.02f}, new float[]{0f, 0.05f, 0.26f, 0.26f, 0.22f}, 11, Carpentry.CAP + 0.4f, Carpentry.dye(DARK, 1.1f), 0f);
    }
}
