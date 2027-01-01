package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Carts;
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
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * The traders' carts and the one that holds a camp's stores: two wheels with
 * an axle that turns, a bed of boards between staves, shafts, and the load.
 * Where each goes is in Carts; the mule before it is drawn by WorldSprites.
 */
public final class Wagons {

    private static final int WOOD = 0xB09674, DARK = 0x86705A, BOARD = 0xBCA484, IRON = 0x7A7670, HEMP = 0xC4B48E, SACK = 0xD8C8A4, TIE = 0x8E7A58, BARK = 0x927E68, CUT = 0xE0C494, FLEECE = 0xECE6D8, BASKET = 0xB89C70;
    /** From what Structures.cart measures to the world. */
    private final float size, hub;

    private static final class Wagon {
        final Node node = new Node("cart"), wheels = new Node("wheels");
        final Geometry body = BridgeMesh.unpicked("cart", null);
        int load = -1;
        boolean now;
    }

    private final BattleMap map;
    private final Node node = new Node("wagons");
    private final Material moving;
    private final Mesh[] bodies = new Mesh[5];
    private Mesh wheels;
    private final Map<Object, Wagon> all = new IdentityHashMap<>();

    /** @param size how much larger than in Structures.cart, and @param hub the radius of a wheel there */
    public Wagons(AssetManager assets, BattleMap map, float size, float hub) {
        this.map = map;
        this.size = size;
        this.hub = hub;
        moving = BridgeMesh.timber(assets, false);
        moving.setBoolean("Turning", true);
    }

    public Node node() {
        return node;
    }

    /** For tests: carts shown, corners of the fullest. */
    public int[] counts() {
        int most = 0;
        for (int k = 0; k < bodies.length; k++) {
            most = Math.max(most, body(k).getVertexCount());
        }
        return new int[]{all.size(), most};
    }

    public void light(float time, ColorRGBA tint, float clouds, float mist, Wind air, float snow, float wet, float blaze) {
        BridgeMesh.light(moving, time, tint, clouds, mist, air, snow * 0.6f, wet, blaze);
    }

    public void fires(Vector4f[] fires, int count) {
        BridgeMesh.fires(moving, fires, count);
    }

    /** Before any is shown in a frame: those nobody asked for in the last are gone. */
    void begin() {
        for (Iterator<Wagon> i = all.values().iterator(); i.hasNext(); ) {
            Wagon w = i.next();
            if (!w.now) {
                w.node.removeFromParent();
                i.remove();
            }
            w.now = false;
        }
    }

    /**
     * @param key    whose it is
     * @param dx     toward its shafts
     * @param rolled how far its wheels have gone
     * @param rests  nobody holds its shafts: they lie on the ground
     */
    void show(Object key, int load, float x, float z, float dx, float dz, float rolled, boolean rests) {
        Wagon w = all.get(key);
        if (w == null) {
            w = new Wagon();
            all.put(key, w);
            w.body.setMaterial(moving);
            w.node.attachChild(w.body);
            Geometry g = BridgeMesh.unpicked("wheels", moving);
            if (wheels == null) {
                Carpentry c = new Carpentry();
                wheels(c);
                wheels = c.mesh();
            }
            g.setMesh(wheels);
            g.updateModelBound();
            w.wheels.attachChild(g);
            w.node.attachChild(w.wheels);
            w.node.setLocalScale(size);
            node.attachChild(w.node);
        }
        w.now = true;
        if (w.load != load) {
            w.load = load;
            w.body.setMesh(body(load));
            w.body.updateModelBound();
        }
        float l = Math.max(1e-3f, (float) Math.hypot(dx, dz)), half = 0.8f;
        dx /= l;
        dz /= l;
        float fore = map.groundAt(x + dx * half, z + dz * half), aft = map.groundAt(x - dx * half, z - dz * half), tilt = rests ? -0.36f : (float) Math.atan2(fore - aft, 2f * half);
        w.node.setLocalTranslation(x, map.groundAt(x, z) + hub * size, z);
        w.node.setLocalRotation(new Quaternion().fromAngleAxis((float) Math.atan2(-dz, dx), Vector3f.UNIT_Y).mult(new Quaternion().fromAngleAxis(tilt, Vector3f.UNIT_Z)));
        w.wheels.setLocalRotation(new Quaternion().fromAngleAxis(-(rolled / (hub * size)) % FastMath.TWO_PI, Vector3f.UNIT_Z));
    }

    private Mesh body(int load) {
        if (bodies[load] == null) {
            Carpentry c = new Carpentry();
            bed(c, load);
            load(c, load);
            bodies[load] = c.mesh();
        }
        return bodies[load];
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

    private static float[] v(float x, float y, float z) {
        return new float[]{x, y, z};
    }

    private static void log(Carpentry c, float x0, float y0, float z0, float x1, float y1, float z1, float r0, float r1, int kind, int rgb, float shade) {
        c.log(x0, y0, z0, x1, y1, z1, r0, r1, kind, 0.4f, Carpentry.dye(rgb, shade), 0f, 0f, kind == Carpentry.PILE ? -99f : 0f);
    }

    /** Both wheels and the axle, about the middle of it; the axle along z. */
    private void wheels(Carpentry c) {
        float[] iron = Carpentry.dye(IRON, 1f);
        int spokes = 10, arcs = 30;
        log(c, 0f, 0f, -0.36f, 0f, 0f, 0.36f, 0.028f, 0.028f, Carpentry.LOG, DARK, 1f);
        for (int e = -1; e <= 1; e += 2) {
            float z = 0.35f * e;
            for (int k = 0; k < arcs; k++) {
                // Felloes in six lengths, an iron tyre shrunk on them.
                float a = (k + 0.5f) * 6.2832f / arcs, r = hub - 0.040f, half = 3.1416f / arcs * 1.04f;
                c.beam(r * cos(a), r * sin(a), z, v(0f, 0f, 0.021f), v(-sin(a) * r * half, cos(a) * r * half, 0f), v(cos(a) * 0.027f, sin(a) * 0.027f, 0f), 0.1f * (k / 5), Carpentry.dye(WOOD, k % 5 == 0 ? 0.74f : 0.90f + 0.14f * hash(k / 5, e, 731)));
                c.beam((hub - 0.007f) * cos(a), (hub - 0.007f) * sin(a), z, v(0f, 0f, 0.023f), v(-sin(a) * hub * half, cos(a) * hub * half, 0f), v(cos(a) * 0.007f, sin(a) * 0.007f, 0f), 0.4f, iron);
            }
            for (int k = 0; k < spokes; k++) {
                float a = k * 6.2832f / spokes;
                log(c, 0.03f * cos(a), 0.03f * sin(a), z + 0.014f * e, (hub - 0.055f) * cos(a), (hub - 0.055f) * sin(a), z, 0.018f, 0.013f, Carpentry.PILE, WOOD, 1.05f);
            }
            log(c, 0f, 0f, z - 0.040f * e, 0f, 0f, z + 0.060f * e, 0.058f, 0.044f, Carpentry.LOG, DARK, 0.95f);
            for (float q : new float[]{-0.030f, 0.030f}) {
                c.log(0f, 0f, z + q * e - 0.008f, 0f, 0f, z + q * e + 0.008f, 0.060f, 0.060f, Carpentry.CAP, 0.4f, iron, 0f, 0f, 0f);
            }
            c.log(0f, 0f, z + 0.060f * e, 0f, 0f, z + 0.095f * e, 0.024f, 0.018f, Carpentry.CAP, 0.4f, iron, 0f, 0f, 0f);
        }
    }

    /** All but the wheels, its axle at the middle, its shafts toward +x. */
    private void bed(Carpentry c, int load) {
        float[] iron = Carpentry.dye(IRON, 1f), dark = Carpentry.dye(DARK, 1f);
        float d = -hub;
        for (int i = 0; i < 5; i++) {
            float h = hash(i, 1f, 732);
            c.beam(-0.04f, 0.42f + d, -0.216f + 0.108f * i, v(0f, 0f, 0.051f), v(0.52f, 0f, 0f), v(0f, 0.016f, 0f), h, Carpentry.dye(BOARD, 0.80f + 0.30f * h));
        }
        for (int k = -1; k <= 1; k += 2) {
            c.beam(-0.04f + 0.34f * k, 0.385f + d, 0f, v(0.026f, 0f, 0f), v(0f, 0f, 0.29f), v(0f, 0.020f, 0f), 0.4f, dark);
            c.beam(-0.04f, 0.362f + d, 0.17f * k, v(0f, 0f, 0.024f), v(0.50f, 0f, 0f), v(0f, 0.022f, 0f), 0.6f, dark);
            c.beam(0f, 0.345f + d, 0.17f * k, v(0.055f, 0f, 0f), v(0f, 0f, 0.030f), v(0f, 0.022f, 0f), 0.6f, dark);
        }
        for (int e = -1; e <= 1; e += 2) {
            for (int k = 0; k < 2; k++) {
                c.beam(-0.04f, 0.485f + 0.105f * k + d, e * (0.272f + 0.012f * k), v(0f, 0.037f, 0f), v(0.53f, 0f, 0f), v(0f, 0f, 0.010f), 0.3f + 0.3f * k, Carpentry.dye(BOARD, k == 0 ? 0.90f : 1.04f));
            }
            for (int i = 0; i < 5; i++) {
                float x = -0.52f + i * 0.24f;
                log(c, x, 0.38f + d, e * 0.292f, x, (i == 0 || i == 4 ? 0.73f : 0.67f) + d, e * 0.308f, 0.017f, 0.015f, Carpentry.PILE, DARK, 1.1f);
                for (int k = 0; k < 2; k++) {
                    c.log(x, 0.485f + 0.105f * k + d, e * 0.306f, x, 0.485f + 0.105f * k + d, e * 0.318f, 0.009f, 0.005f, Carpentry.CAP, 0.4f, iron, 0f, 0f, 0f);
                }
            }
            log(c, 0.20f, 0.40f + d, e * 0.235f, 0.72f, 0.45f + d, e * 0.245f, 0.027f, 0.024f, Carpentry.PILE, WOOD, 1f);
            log(c, 0.72f, 0.45f + d, e * 0.245f, 1.33f, 0.50f + d, e * 0.220f, 0.024f, 0.017f, Carpentry.PILE, WOOD, 1f);
            for (float x : new float[]{0.70f, 1.20f}) {
                c.log(x - 0.008f, 0.45f + 0.08f * (x - 0.72f) + d, e * 0.240f, x + 0.008f, 0.452f + 0.08f * (x - 0.72f) + d, e * 0.240f, 0.029f, 0.029f, Carpentry.CAP, 0.4f, iron, 0f, 0f, 0f);
            }
        }
        c.beam(0.48f, 0.53f + d, 0f, v(0f, 0.090f, 0f), v(0f, 0f, 0.27f), v(0.013f, 0f, 0f), 0.4f, Carpentry.dye(BOARD, 1f));
        c.beam(0.48f, 0.625f + d, 0f, v(0.020f, 0f, 0f), v(0f, 0f, 0.285f), v(0f, 0.013f, 0f), 0.6f, dark);
        if (load != Carts.LOGS) {
            c.beam(-0.565f, 0.505f + d, 0f, v(0f, 0.060f, 0f), v(0f, 0f, 0.26f), v(0.012f, 0f, 0f), 0.4f, Carpentry.dye(BOARD, 0.88f));
        }
        // A pail under the tail, a lantern at the head.
        log(c, -0.46f, 0.37f + d, 0.10f, -0.46f, 0.27f + d, 0.10f, 0.006f, 0.006f, Carpentry.ROPE, HEMP, 1f);
        c.turned(-0.46f, 0.15f + d, 0.10f, new float[]{0.046f, 0.058f, 0.050f, 0.040f}, new float[]{0f, 0.105f, 0.105f, 0.02f}, 11, Carpentry.CAP + 0.4f, Carpentry.dye(DARK, 1.05f), 0f);
        log(c, 0.50f, 0.62f + d, -0.29f, 0.53f, 0.80f + d, -0.30f, 0.010f, 0.010f, Carpentry.CAP, IRON, 1f);
        c.beam(0.57f, 0.735f + d, -0.30f, v(0.024f, 0f, 0f), v(0f, 0.034f, 0f), v(0f, 0f, 0.024f), 0.4f, Carpentry.dye(0xE8D098, 1f));
        for (int e = -1; e <= 1; e += 2) {
            c.beam(0.57f, 0.735f + 0.040f * e + d, -0.30f, v(0.031f, 0f, 0f), v(0f, 0f, 0.031f), v(0f, 0.007f, 0f), 0.4f, iron);
        }
        log(c, 0.53f, 0.80f + d, -0.30f, 0.57f, 0.775f + d, -0.30f, 0.007f, 0.007f, Carpentry.CAP, IRON, 1f);
    }

    private void load(Carpentry c, int load) {
        float d = -hub;
        if (load == Carts.GRAIN) {
            float[][] at = {{0.28f, 0.435f, -0.135f}, {0.27f, 0.435f, 0.135f}, {-0.06f, 0.435f, -0.135f}, {-0.08f, 0.435f, 0.135f}, {-0.38f, 0.435f, 0.01f}, {0.10f, 0.600f, 0.02f}};
            for (int i = 0; i < at.length; i++) {
                // A sack on its side, its neck to the tail, tied.
                float x = at[i][0], y = at[i][1] + 0.105f + d, z = at[i][2], h = hash(i, 1f, 733);
                float[] rgb = Carpentry.dye(SACK, 0.88f + 0.16f * h), tie = Carpentry.dye(TIE, 1f);
                float[] r = {0.045f, 0.100f, 0.122f, 0.126f, 0.110f, 0.052f, 0.036f}, u = {0.165f, 0.145f, 0.08f, -0.03f, -0.11f, -0.165f, -0.185f};
                for (int k = 0; k + 1 < r.length; k++) {
                    c.log(x + u[k], y, z, x + u[k + 1], y + (k > 3 ? 0.015f : 0f), z, r[k], r[k + 1], Carpentry.CLOTH, h, rgb, 0f, 0f, 0f);
                }
                c.log(x - 0.185f, y + 0.015f, z, x - 0.245f, y + 0.035f, z, 0.032f, 0.060f, Carpentry.CLOTH, h, rgb, 0f, 0f, 0f);
                c.log(x - 0.178f, y + 0.014f, z, x - 0.195f, y + 0.018f, z, 0.042f, 0.042f, Carpentry.ROPE, 0.4f, tie, 0f, 0f, 0f);
            }
        } else if (load == Carts.LOGS) {
            float[][] at = {{0.525f, -0.17f}, {0.525f, 0f}, {0.525f, 0.17f}, {0.672f, -0.085f}, {0.672f, 0.085f}};
            for (int i = 0; i < at.length; i++) {
                float h = hash(i, 1f, 734), back = -0.80f + 0.06f * (i % 3), front = 0.46f + 0.03f * (i % 2), y = at[i][0] + d, z = at[i][1];
                c.log(back, y, z, front, y, z, 0.083f, 0.078f, Carpentry.LOG, h, Carpentry.dye(BARK, 0.84f + 0.32f * h), 0f, 0.006f, 0f);
                for (int e = -1; e <= 1; e += 2) {
                    float x = e < 0 ? back : front;
                    c.log(x, y, z, x + 0.006f * e, y, z, 0.072f, 0.070f, Carpentry.PLANK, h, Carpentry.dye(CUT, 0.95f + 0.1f * h), 0f, 0f, 0f);
                }
                c.log(-0.34f + 0.13f * i, y + 0.06f, z, -0.30f + 0.13f * i, y + 0.118f, z + 0.02f, 0.024f, 0.018f, Carpentry.LOG, h, Carpentry.dye(BARK, 1f), 0f, 0f, 0f);
            }
            for (float x : new float[]{-0.36f, 0.14f}) {
                float[][] p = {{0.60f, -0.285f}, {0.765f, -0.110f}, {0.765f, 0.110f}, {0.60f, 0.285f}};
                for (int k = 0; k < 3; k++) {
                    log(c, x, p[k][0] + d, p[k][1], x, p[k + 1][0] + d, p[k + 1][1], 0.013f, 0.013f, Carpentry.ROPE, HEMP, 1f);
                }
            }
        } else if (load == Carts.ORE) {
            for (int i = 0; i < 2; i++) {
                float x = 0.22f - 0.48f * i, y = 0.44f + d;
                float[] weave = Carpentry.dye(BASKET, 1f);
                for (int k = 0; k < 7; k++) {
                    // Woven round and round.
                    float r = 0.180f + 0.005f * k;
                    c.turned(x, y + 0.038f * k, 0f, new float[]{r, r + 0.012f, r}, new float[]{0f, 0.020f, 0.040f}, 16, Carpentry.ROPE + 0.1f * k, Carpentry.dye(BASKET, k % 2 == 0 ? 1f : 0.84f), 0f);
                }
                c.turned(x, y + 0.262f, 0f, new float[]{0.208f, 0.220f, 0.208f, 0.190f}, new float[]{0f, 0.018f, 0.036f, 0.020f}, 16, Carpentry.ROPE + 0.4f, Carpentry.dye(BASKET, 0.75f), 0f);
                c.turned(x, y + 0.20f, 0f, new float[]{0.195f, 0.001f}, new float[]{0f, 0.01f}, 12, Carpentry.SOIL + 0.4f, Carpentry.dye(0x7A6658, 1f), 0f);
                for (int k = 0; k < 24; k++) {
                    float a = k * 2.4f, q = (float) Math.sqrt((k + 0.5f) / 24f), r = 0.165f * q, h = hash(k, i, 735), s = 0.034f + 0.018f * h;
                    c.crag(x + r * cos(a), y + 0.285f - 0.055f * q * q, r * sin(a), cos(a * 3f), sin(a * 3f), s * 1.2f, s, s, h, Carpentry.dye(k % 4 == 0 ? 0xB4745A : k % 4 == 1 ? 0x8A8688 : k % 4 == 2 ? 0x96685A : 0xA0928A, 0.9f + 0.25f * h), true);
                }
                for (int e = -1; e <= 1; e += 2) {
                    for (int k = 0; k < 5; k++) {
                        float a = k * 0.628f, b = a + 0.628f;
                        c.log(x + 0.060f * cos(a), y + 0.285f + 0.060f * sin(a), 0.205f * e, x + 0.060f * cos(b), y + 0.285f + 0.060f * sin(b), 0.205f * e, 0.013f, 0.013f, Carpentry.ROPE, 0.4f, weave, 0f, 0f, 0f);
                    }
                }
            }
        } else if (load == Carts.FLEECES) {
            for (int i = 0; i < 8; i++) {
                // Rolled, and tied with a twist of its own wool.
                float x = 0.30f - 0.30f * (i / 2) + (i < 6 ? 0f : 0.42f), y = (i < 6 ? 0.56f : 0.745f) + d, z = (i % 2 == 0 ? -0.125f : 0.125f) * (i < 6 ? 1f : 0.6f);
                for (int k = 0; k < 26; k++) {
                    float t = (k + 0.5f) / 26f, up = 1f - 2f * t, r = (float) Math.sqrt(Math.max(0f, 1f - up * up)), a = k * 2.4f, h = hash(k, i, 736), s = 0.050f + 0.014f * h;
                    Monuments.ball(c, x + 0.118f * r * cos(a), y + 0.095f * up, z + 0.105f * r * sin(a), s, h < 0.35f ? 0xDCD4C2 : FLEECE);
                }
                c.log(x - 0.012f, y, z, x + 0.012f, y, z, 0.150f, 0.150f, Carpentry.ROPE, 0.4f, Carpentry.dye(0xCCBEA0, 1f), 0f, 0f, 0f);
            }
            log(c, 0.02f, 0.63f + d, -0.30f, 0.02f, 0.90f + d, -0.05f, 0.012f, 0.012f, Carpentry.ROPE, HEMP, 1f);
            log(c, 0.02f, 0.90f + d, -0.05f, 0.02f, 0.90f + d, 0.05f, 0.012f, 0.012f, Carpentry.ROPE, HEMP, 1f);
            log(c, 0.02f, 0.90f + d, 0.05f, 0.02f, 0.63f + d, 0.30f, 0.012f, 0.012f, Carpentry.ROPE, HEMP, 1f);
        } else {
            // A halter and an empty sack in the bottom, straws of the last load.
            c.mound(0.22f, 0.436f + d, 0.08f, 1f, 0f, 0.17f, 0.14f, 0.05f, 0.4f, Carpentry.dye(SACK, 0.9f), Carpentry.dye(SACK, 0.9f), 0f);
            for (int k = 0; k < 3; k++) {
                float r = 0.085f - 0.012f * k;
                c.turned(-0.16f, 0.438f + 0.014f * k + d, -0.10f, new float[]{r - 0.011f, r, r - 0.011f}, new float[]{0f, 0.010f, 0.020f}, 12, Carpentry.ROPE + 0.4f, Carpentry.dye(HEMP, 1f), 0f);
            }
            for (int k = 0; k < 24; k++) {
                float h = hash(k, 3f, 737), a = h * 9f;
                c.leaf(-0.50f + 0.90f * hash(k, 2f, 737), 0.440f + d, 0.44f * (hash(k, 1f, 737) - 0.5f), cos(a), sin(a), 0.09f, 0.005f, 0.01f, 0.005f, h, Carpentry.dye(0xE0C888, 0.85f + 0.3f * h));
            }
        }
    }
}
