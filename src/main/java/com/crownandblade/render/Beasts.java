package com.crownandblade.render;

import com.crownandblade.render.bake.Animals.Anim;
import com.crownandblade.render.bake.V;
import com.crownandblade.world.BattleMap;
import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;
import com.jme3.math.Vector4f;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Sheep and pigs as solid beasts.
 *
 * Every moment of every movement is a mesh of its own, made when it is first
 * wanted and shared by all who go through it after. So a beast is one thing
 * to draw, and turns as smoothly as it likes. Where its joints are comes from
 * Gait.
 */
public final class Beasts {

    /** What there is: sheep, a brown one, a ram, a lamb; a pig, and one with black patches. */
    static final int SHEEP = 0, BROWN = 1, RAM = 2, LAMB = 3, PIG = 4, SPOTTED = 5;
    private static final int NEAR = 0, MID = 1;

    private final BattleMap map;
    private final Node node = new Node("beasts");
    private final Material hide, dark;
    /** Corners kept at most: some 80 MB. Those longest unseen go first. */
    private static final int KEPT = 1_500_000;
    private final Map<Integer, Mesh> meshes = new LinkedHashMap<>(256, 0.75f, true);
    private int corners;
    private final List<Geometry> pool = new ArrayList<>(), shades = new ArrayList<>();
    private final Mesh shade;
    private int used, last, level = MID;

    public Beasts(AssetManager assets, BattleMap map) {
        this.map = map;
        hide = BridgeMesh.timber(assets, false);
        hide.setBoolean("Turning", true);
        dark = BridgeMesh.timber(assets, true);
        dark.setBoolean("Turning", true);
        shade = shadow();
    }

    public Node node() {
        return node;
    }

    /** For tests: beasts shown, meshes made, corners in all of them. */
    public int[] counts() {
        int n = 0;
        for (Mesh m : meshes.values()) {
            n += m.getVertexCount();
        }
        return new int[]{last, meshes.size(), n};
    }

    public void light(float time, ColorRGBA tint, float clouds, float mist, Wind air, float wet, float blaze) {
        BridgeMesh.light(hide, time, tint, clouds, mist, air, 0f, wet * 0.5f, blaze);
        BridgeMesh.light(dark, time, tint, clouds, mist, air, 0f, 0f, blaze);
    }

    public void fires(Vector4f[] fires, int count) {
        BridgeMesh.fires(hide, fires, count);
    }

    /** @param dots how many dots of the screen a unit takes */
    public void view(float dots) {
        level = dots > 20f * (level == NEAR ? 0.92f : 1f) ? NEAR : dots > 7f * (level <= MID ? 0.92f : 1f) ? MID : MID + 1;
    }

    // ------------------------------------------------------------ what is shown

    void begin() {
        used = 0;
    }

    /**
     * @param ticks  how far into the movement, in its own count; see Animals.Anim
     * @param turned the way it is turned, 0..8 round from toward the viewer; less than 0 for {@code facing}
     * @param gone   how far it has sunk away, 0..1
     */
    void show(int kind, Anim anim, float ticks, float x, float z, float turned, int facing, float size, float gone) {
        Geometry g, s;
        if (used == pool.size()) {
            g = BridgeMesh.unpicked("beast", hide);
            s = BridgeMesh.unpicked("beast-shade", dark);
            s.setQueueBucket(RenderQueue.Bucket.Transparent);
            s.setMesh(shade);
            pool.add(g);
            shades.add(s);
            node.attachChild(g);
            node.attachChild(s);
        } else {
            g = pool.get(used);
            s = shades.get(used);
        }
        used++;
        Mesh m = mesh(kind, anim, ticks, level);
        if (g.getMesh() != m) {
            g.setMesh(m);
            g.updateModelBound();
        }
        double a = (turned < 0f ? facing & 7 : turned) * Math.PI / 4;
        float fx = (float) (0.70710678 * (Math.cos(a) + Math.sin(a))), fz = (float) (0.70710678 * (Math.cos(a) - Math.sin(a)));
        float y = map.elevationAt(x, z);
        // It stands with the slope, fore and aft.
        float d = 0.5f * size, rise = (map.elevationAt(x + fx * d, z + fz * d) - map.elevationAt(x - fx * d, z - fz * d)) / (2f * d);
        g.setLocalRotation(new Quaternion().fromAngleAxis((float) Math.atan2(fx, fz), Vector3f.UNIT_Y).mult(new Quaternion().fromAngleAxis(-(float) Math.atan(rise) * 0.85f, Vector3f.UNIT_X)));
        g.setLocalTranslation(x, y - gone * 0.7f * size, z);
        g.setLocalScale(size);
        g.setCullHint(Spatial.CullHint.Inherit);
        float ex = (map.elevationAt(x + 0.5f, z) - map.elevationAt(x - 0.5f, z)), ez = (map.elevationAt(x, z + 0.5f) - map.elevationAt(x, z - 0.5f));
        s.setLocalRotation(new Quaternion().fromAngles((float) Math.atan(-ez), 0f, (float) Math.atan(ex)));
        s.setLocalTranslation(x, y, z);
        s.setLocalScale(size);
        s.setCullHint(gone > 0.3f ? Spatial.CullHint.Always : Spatial.CullHint.Inherit);
    }

    void end() {
        for (int i = used; i < last; i++) {
            pool.get(i).setCullHint(Spatial.CullHint.Always);
            shades.get(i).setCullHint(Spatial.CullHint.Always);
        }
        last = used;
    }

    /** Pictures to a movement: for the gaits more than the painted ones had. */
    private static int frames(Anim anim, int level) {
        int n = anim == Anim.WALK || anim == Anim.RUN ? 32 : anim.frames;
        return level > MID ? n / 2 : n;
    }

    private Mesh mesh(int kind, Anim anim, float ticks, int level) {
        int n = frames(anim, level), f;
        if (anim == Anim.DEATH || anim == Anim.DOWN) {
            f = Math.max(0, Math.min(n - 1, (int) (ticks * n / anim.cycle)));
        } else if (anim == Anim.GRAZE || anim == Anim.HABIT) {
            // Into it once, and round the rest of it after.
            float into = anim == Anim.GRAZE ? 4f : 8f, t = ticks < into ? Math.max(0f, ticks) : into + (ticks - into) % (anim.cycle - into);
            f = Math.min(n - 1, (int) (t * n / anim.cycle));
        } else {
            f = Math.floorMod((int) Math.floor(ticks * n / anim.cycle), n);
        }
        Integer key = ((kind * 16 + anim.ordinal()) * 64 + f) * 4 + level;
        Mesh m = meshes.get(key);
        if (m == null) {
            m = make(kind, anim, f * (double) anim.frames / n, level).mesh();
            meshes.put(key, m);
            corners += m.getVertexCount();
            for (Iterator<Mesh> old = meshes.values().iterator(); corners > KEPT; ) {
                corners -= old.next().getVertexCount();
                old.remove();
            }
        }
        return m;
    }

    /** What lies under one, a little to the side the sun does not come from. */
    private static Mesh shadow() {
        Carpentry c = new Carpentry();
        float ox = (float) (-View0.x() * 0.28), oz = (float) (-View0.z() * 0.28);
        int round = 12;
        for (int j = 0; j < 2; j++) {
            for (int e = 0; e < round; e++) {
                for (int[] t : new int[][]{{0, 0}, {1, 0}, {1, 1}, {0, 0}, {1, 1}, {0, 1}}) {
                    double a = (e + t[1]) * Math.PI * 2 / round;
                    float u = (j + t[0]) / 2f;
                    c.corner(ox + (float) Math.cos(a) * 0.62f * u, 0.07f, oz + (float) Math.sin(a) * 0.62f * u, 0f, 1f, 0f, 0f, (u - 0.25f) / 0.75f, Carpentry.SHADOW, 0f, new float[3], 0.55f);
                }
            }
        }
        return c.mesh();
    }

    /** The sun's way over its height. */
    private static final class View0 {
        static double x() {
            return com.crownandblade.render.bake.View.SUN.x / com.crownandblade.render.bake.View.SUN.y;
        }

        static double z() {
            return com.crownandblade.render.bake.View.SUN.z / com.crownandblade.render.bake.View.SUN.y;
        }
    }

    // -------------------------------------------------------------- the making

    /** For tests too: one beast at one moment. */
    static Clay make(int kind, Anim anim, double frame, int level) {
        Clay c = new Clay();
        if (kind >= PIG) {
            pig(c, Gait.pose(Gait.PIG, anim, frame), kind == SPOTTED, level);
        } else {
            sheep(c, Gait.pose(Gait.SHEEP, anim, frame), kind, level);
        }
        return c;
    }

    private static Clay.Paint plain(int rgb) {
        return (ux, uy, uz, p, n) -> rgb;
    }

    private static int mix(int a, int b, double t) {
        t = Math.max(0, Math.min(1, t));
        int out = 0;
        for (int k = 16; k >= 0; k -= 8) {
            int x = a >> k & 255, y = b >> k & 255;
            out |= (int) Math.round(x + (y - x) * t) << k;
        }
        return out;
    }

    /** Evenly scattered over a ball: the k-th of n directions. */
    private static V scattered(int k, int n) {
        double y = 1 - 2 * (k + 0.5) / n, q = Math.sqrt(1 - y * y), a = k * 2.399963;
        return V.of(Math.cos(a) * q, y, Math.sin(a) * q);
    }

    private static void legs(Clay c, Gait.Pose p, double foreTop, double hindTop, double mid, double low, int rgb, int hoof, int level) {
        int round = level == NEAR ? 9 : level == MID ? 6 : 4;
        Clay.Paint coat = plain(rgb), horn = plain(hoof);
        for (int i = 0; i < 4; i++) {
            double top = i < 2 ? foreTop : hindTop;
            V hip = p.hip[i], joint = p.joint[i], foot = p.foot[i];
            if (level > MID) {
                c.limb(p.g(hip), p.g(foot), top, low * 1.3, round, coat);
                continue;
            }
            c.limb(p.g(hip), p.g(joint), top, mid, round, coat);
            c.limb(p.g(joint), p.g(foot.add(V.of(0, low * 0.7, 0))), mid * 0.95, low, round, coat);
            if (level == NEAR) {
                c.limb(p.g(hip.lerp(joint, 0.12).add(V.of(0, 0, i < 2 ? 0.012 : -0.020))), p.g(hip.lerp(joint, 0.62)), top * 1.10, mid * 1.02, round, coat);
                c.ball(p.g(joint), mid * 1.12, round, 5, coat);
                for (int e = -1; e <= 1; e += 2) {
                    // Cloven.
                    V toe = foot.add(V.of(e * low * 0.55, 0, 0));
                    c.limb(p.g(toe.add(V.of(0, low * 1.0, -low * 0.3))), p.g(toe.add(V.of(0, -low * 0.1, low * 0.9))), low * 0.76, low * 0.62, 6, horn);
                }
            } else {
                c.limb(p.g(foot.add(V.of(0, low, 0))), p.g(foot.add(V.of(0, 0, low * 0.6))), low * 1.1, low * 0.9, 5, horn);
            }
        }
    }

    private static final int LOCKS = 110;

    /** Locks of wool all over a fleece, no two the same: how far it stands out, 0 between them and 1 on top of one. */
    private static double lock(double ux, double uy, double uz) {
        // The same places are asked for at every moment of every movement.
        long key = Math.round((ux + 2) * 8000) << 40 | Math.round((uy + 2) * 8000) << 20 | Math.round((uz + 2) * 8000);
        return WOOL.computeIfAbsent(key, k -> reckoned(ux, uy, uz));
    }

    private static final Map<Long, Double> WOOL = new HashMap<>();

    private static double reckoned(double ux, double uy, double uz) {
        double best = 9;
        for (int k = 0; k < LOCKS; k++) {
            V d = scattered(k, LOCKS);
            double x = d.x - ux, y = d.y - uy, z = d.z - uz, q = (x * x + y * y + z * z) * (1 + 0.25 * Math.sin(k * 5.1));
            best = Math.min(best, q);
        }
        return Math.sqrt(Math.max(0, 1 - best / 0.048));
    }

    private static void sheep(Clay c, Gait.Pose p, int kind, int level) {
        boolean lamb = kind == LAMB, brown = kind == BROWN;
        int wool = brown ? 0xA88E78 : lamb ? 0xFAF6EC : 0xF0E8D8, deep = brown ? 0x6E5A4A : lamb ? 0xD8D0C0 : 0xB8AC98, face = brown ? 0x6A5648 : lamb ? 0x8A7C72 : 0x645A52, leg = brown ? 0x5E4E42 : lamb ? 0x7E7268 : 0x585048, hoof = 0x4A423C, ear = brown ? 0x7A6656 : 0x74685E;
        double fluff = lamb ? 0.84 : 1;
        legs(c, p, 0.042, 0.046, 0.030, 0.022, leg, hoof, level);
        int round = level == NEAR ? 9 : 6;
        Clay.Paint fleece = plain(wool);
        for (int i = 0; i < 4 && level <= MID; i++) {
            // Wool to the knees.
            c.limb(p.g(p.hip[i]), p.g(p.hip[i].lerp(p.joint[i], 0.62)), 0.078 * fluff, (lamb ? 0.036 : 0.055), round, fleece);
        }
        V mid = V.of(0, p.by + 0.145, -0.12);
        // One fleece over all of it: broad behind, and rising a little over the shoulders.
        c.ball(p.w(mid), p.d(0.262 * fluff, 0, 0), p.d(0, 0.245 * fluff, 0), p.d(0, 0.015, 0.415 * p.stretch * (lamb ? 0.94 : 1)), level == NEAR ? 30 : level == MID ? 14 : 8, level == NEAR ? 20 : level == MID ? 9 : 5,
                (ux, uy, uz, at, n) -> level > MID ? wool : mix(deep, wool, 0.30 + 0.75 * lock(ux, uy, uz)), level > MID ? null : (ux, uy, uz) -> 0.93 + 0.085 * lock(ux, uy, uz) + 0.05 * Math.max(0, uy) * (1 - uz * uz));
        V dock = V.of(0, p.by + 0.17, -0.47 * p.stretch);
        c.limb(p.w(dock), p.w(dock.add(V.of(0.04 * p.wag, -0.14, -0.03 - 0.05 * p.stream))), 0.05 * fluff, 0.034, round, fleece);
        // The neck, woolly to behind the ears.
        c.limb(p.w(p.neck), p.w(p.head.lerp(p.neck, 0.32)), 0.125 * fluff, 0.088 * fluff, level == NEAR ? 14 : 7, fleece);
        for (int k = 0; k < 14 && level == NEAR; k++) {
            double a = k * 2.4, u = k / 14.0;
            V at = p.neck.lerp(p.head, 0.74 * u);
            c.ball(p.w(at.add(V.of(Math.cos(a) * (0.100 - 0.03 * u) * fluff, Math.sin(a) * (0.095 - 0.03 * u) * fluff, 0))), 0.040 * fluff, 7, 5, plain(mix(deep, wool, 0.80 + 0.2 * Math.sin(k * 3.3))));
        }
        head(c, p, lamb ? 1.12 : 1, face, ear, level);
        for (int k = 0; k < (level == NEAR ? 7 : level == MID ? 1 : 0); k++) {
            // The topknot.
            double a = k * 0.9;
            c.ball(level == MID ? p.onHead(0, 0.066, -0.030) : p.onHead(0.038 * Math.cos(a), 0.066 + 0.012 * (k % 2), -0.035 + 0.034 * Math.sin(a)), level == MID ? 0.062 : 0.037, 7, 5, fleece);
        }
        if (kind == RAM) {
            horns(c, p, level);
        }
    }

    /** A long face, a Roman nose, a jaw that chews. */
    private static void head(Clay c, Gait.Pose p, double k, int face, int ear, int level) {
        int round = level == NEAR ? 12 : level == MID ? 7 : 5;
        Clay.Paint coat = plain(face), soft = plain(ear);
        c.ball(p.w(p.head), p.headAxis(0.070 * k, 0, 0), p.headAxis(0, 0.075 * k, 0), p.headAxis(0, 0, 0.105 * k), round, level == NEAR ? 9 : 5, coat);
        c.limb(p.onHead(0, 0.012, 0.04 * k), p.onHead(0, -0.012, 0.118 * k), 0.052 * k, 0.037 * k, round, coat);
        if (level > MID) {
            return;
        }
        c.limb(p.onHead(0, -0.040, 0.0), p.onHead(p.jawX, -0.036 - p.jawY, 0.095 * k), 0.042 * k, 0.027 * k, round, plain(mix(face, 0xFFFFFF, 0.10)));
        for (int e = -1; e <= 1; e += 2) {
            double f = p.ear(e);
            c.limb(p.onHead(e * 0.062 * k, 0.035, -0.04), p.onHead(e * 0.120 * k, 0.030 + 0.04 * f, -0.045), 0.020, 0.027, level == NEAR ? 8 : 5, soft);
            c.limb(p.onHead(e * 0.120 * k, 0.030 + 0.04 * f, -0.045), p.onHead(e * 0.170 * k, 0.005 + 0.075 * f, -0.055), 0.027, 0.009, level == NEAR ? 8 : 5, soft);
            if (level == NEAR) {
                c.ball(p.onHead(e * 0.017, 0.002, 0.151 * k), 0.0095, 6, 4, plain(0x3A3230));
                eye(c, p, e, 0.061 * k, 0.026 * k, 0.044 * k, 0.0140);
            }
        }
    }

    private static void eye(Clay c, Gait.Pose p, int e, double x, double y, double z, double size) {
        c.ball(p.onHead(e * x, y, z), size, 7, 5, plain(0x2C2420));
        c.ball(p.onHead(e * (x + size * 0.72), y + size * 0.42, z + size * 0.40), size * 0.36, 5, 4, plain(0xFFFFFF));
    }

    /** Curled round once beside the ears, ridged, thinner to the tip. */
    private static void horns(Clay c, Gait.Pose p, int level) {
        int n = level == NEAR ? 14 : level == MID ? 7 : 4;
        for (int e = -1; e <= 1; e += 2) {
            V was = null;
            double thick = 0.034;
            for (int k = 0; k <= n; k++) {
                double t = k / (double) n, a = 1.2 - 5.2 * t, q = 0.088 - 0.034 * t;
                V at = p.onHead(e * (0.050 + 0.075 * t), 0.020 + q * Math.sin(a), -0.052 - q * Math.cos(a) + 0.02);
                double now = 0.034 * (1 - 0.82 * t) * (level == NEAR && k % 2 == 0 ? 1.10 : 1);
                if (was != null) {
                    c.limb(was, at, thick, now, level == NEAR ? 8 : 5, plain(k % 2 == 0 ? 0xD0C0A0 : 0xB8A684));
                }
                was = at;
                thick = now;
            }
        }
    }

    private static void pig(Clay c, Gait.Pose p, boolean spotted, int level) {
        int skin = 0xE2C6B8, snout = 0xD8AEA2, bristle = 0xB09A8A, patch = 0x5A4C46, mud = 0x8E745C, round = level == NEAR ? 9 : 6;
        legs(c, p, 0.052, 0.062, 0.034, 0.026, skin, 0x5A4C44, level);
        double by = p.by;
        // Dark along the back, mud to the elbows; black patches on some.
        Clay.Paint hide = (ux, uy, uz, at, n) -> {
            int rgb = mix(skin, bristle, Math.max(0, uy - 0.72) * 2.4 * (0.75 + 0.25 * Math.sin(uz * 40)));
            if (spotted) {
                double a = Math.hypot(Math.hypot(ux - 0.75, uy - 0.55), uz - 0.25), b = Math.hypot(Math.hypot(ux + 0.70, uy - 0.60), uz + 0.45), d = Math.hypot(Math.hypot(ux - 0.3, uy - 0.8), uz + 0.75);
                double near = Math.min(a / 0.52, Math.min(b / 0.60, d / 0.38)) + 0.07 * Math.sin(ux * 17 + uz * 23);
                rgb = mix(patch, rgb, (near - 0.94) * 9);
            }
            return mix(rgb, mud, (0.24 - at.y) * 3.2);
        };
        c.ball(p.w(V.of(0, by + 0.10, -0.03)), p.d(0.178, 0, 0), p.d(0, 0.172, 0), p.d(0, 0, 0.395 * p.stretch), level == NEAR ? 22 : level == MID ? 12 : 7, level == NEAR ? 16 : level == MID ? 8 : 5, hide);
        Clay.Paint flesh = (ux, uy, uz, at, n) -> mix(skin, mud, (0.22 - at.y) * 3.0);
        for (int e = -1; e <= 1 && level <= MID; e += 2) {
            c.ball(p.w(V.of(e * 0.080, by + 0.05, 0.20)), p.d(0.082, 0, 0), p.d(0, 0.130, -0.02), p.d(0, 0.02, 0.100), round + 1, 7, flesh);
            c.ball(p.w(V.of(e * 0.078, by + 0.06, -0.26)), p.d(0.090, 0, 0), p.d(0, 0.142, 0.02), p.d(0, -0.02, 0.122), round + 1, 7, flesh);
        }
        for (int k = 0; k < 44 && level == NEAR; k++) {
            // Bristles stand along its back.
            V at = V.of(0.011 * (k % 3 - 1), by + 0.262 - 0.00014 * (k - 18) * (k - 18), 0.25 - 0.0136 * k);
            c.limb(p.w(at), p.w(at.add(V.of(0.006 * (k % 3 - 1), 0.026 + 0.006 * (k % 2), -0.040))), 0.013, 0.003, 4, plain(spotted ? 0x6A5A52 : 0xA48E80));
        }
        c.limb(p.w(p.neck), p.w(p.head), 0.130, 0.097, level == NEAR ? 14 : 7, flesh);
        c.ball(p.w(p.head), 0.097, level == NEAR ? 14 : 7, level == NEAR ? 9 : 5, flesh);
        c.limb(p.onHead(0, -0.010, 0.05), p.onHead(0, -0.030, 0.175), 0.061, 0.042, level == NEAR ? 12 : 6, flesh);
        if (level > MID) {
            return;
        }
        c.limb(p.onHead(0, -0.052, -0.02), p.onHead(p.jawX, -0.050 - p.jawY, 0.110), 0.060, 0.030, round, flesh);
        c.ball(p.onHead(0, -0.030, 0.204), p.headAxis(0.045, 0, 0), p.headAxis(0, 0.041, 0), p.headAxis(0, 0, 0.018), level == NEAR ? 12 : 6, level == NEAR ? 7 : 4, plain(snout));
        for (int e = -1; e <= 1; e += 2) {
            double f = 0.03 * p.ear(e);
            // Ears that hang forward over the eyes.
            V root = p.onHead(e * 0.058, 0.074, -0.012), tip = p.onHead(e * 0.098, 0.098 + f, 0.085), half = root.lerp(tip, 0.5).add(p.headAxis(e * 0.018, 0.012, 0));
            c.limb(root, half, 0.030, 0.034, level == NEAR ? 8 : 5, plain(snout));
            c.limb(half, tip, 0.034, 0.008, level == NEAR ? 8 : 5, plain(snout));
            if (level == NEAR) {
                c.ball(p.onHead(e * 0.016, -0.028, 0.219), 0.0100, 6, 4, plain(0x5A3A34));
                eye(c, p, e, 0.070, 0.030, 0.062, 0.0125);
                c.limb(p.onHead(-0.030 * e, 0.010 + 0.002 * e, 0.140 + 0.016 * e), p.onHead(0.034 * e, 0.010, 0.140 + 0.016 * e), 0.008, 0.008, 5, plain(0xB88478));
            }
        }
        // A curl of a tail.
        V was = V.of(0, by + 0.17, -0.40 * p.stretch);
        int n = level == NEAR ? 9 : 3;
        for (int k = 1; k <= n; k++) {
            double t = k / (double) n, a = t * 7.5;
            V at = V.of(0.030 * Math.sin(a) + 0.05 * p.wag * t, by + 0.17 + 0.030 * (1 - Math.cos(a)), (-0.40 - 0.085 * t) * p.stretch);
            c.limb(p.w(was), p.w(at), 0.015 * (1.15 - 0.6 * t), 0.014 * (1.0 - 0.6 * t), level == NEAR ? 6 : 4, plain(skin));
            was = at;
        }
    }
}
