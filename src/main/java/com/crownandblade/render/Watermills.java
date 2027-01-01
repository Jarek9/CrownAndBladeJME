package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Settlement;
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
import java.util.IdentityHashMap;
import java.util.Map;
/**
 * The mills by the rivers: a house of boards on a stone footing, and before it
 * the wheel in its race, turning. How one is built is in BridgeMesh, which
 * raises its frame to the same measure.
 */
public final class Watermills {

    /** How much larger all is than Structures.mill has it, and how far out from the middle of the house the wheel is. */
    static final float SIZE = 1.5f, OUT = 2.32f;
    private static final float WHEEL = 1.75f, WALL = 2.95f;
    private static final int GREY = 0xB2ADA2, WARM = 0xB6AA97, OAK = 0x94836A, BOARD = 0xA8967A, SHINGLE = 0x9C8E78, IRON = 0x6E6A64, DARK = 0x2A241E, WATER = 0x3E5C68, SACK = 0xCDBE98;

    private static final class Mill {
        final Node node = new Node("mill"), house = new Node("mill house"), wheel = new Node("mill wheel");
        Geometry shade;
        float[] at;
    }

    private final AssetManager assets;
    private final BattleMap map;
    private final Node node = new Node("watermills");
    private final Material moving;
    private final Map<Settlement, Mill> all = new IdentityHashMap<>();

    public Watermills(AssetManager assets, BattleMap map) {
        this.assets = assets;
        this.map = map;
        moving = BridgeMesh.timber(assets, false);
        moving.setBoolean("Turning", true);
    }

    public Node node() {
        return node;
    }

    /** For tests: mills, corners in all. */
    public int[] counts() {
        int[] n = {all.size(), 0};
        node.depthFirstTraversal(g -> n[1] += g instanceof Geometry ? ((Geometry) g).getMesh().getVertexCount() : 0);
        return n;
    }

    public void light(float time, ColorRGBA tint, float clouds, float mist, Wind air, float snow, float wet, float blaze) {
        BridgeMesh.light(moving, time, tint, clouds, mist, air, snow, wet, blaze);
    }

    public void fires(Vector4f[] fires, int count) {
        BridgeMesh.fires(moving, fires, count);
    }

    /**
     * @param round eighths of a turn its wheel has made
     * @param shut  how far its walls have closed over the frame, 0..1
     */
    void show(Settlement s, int dir, float round, float shut) {
        Mill m = all.get(s);
        if (m == null || m.at != s.mill) {
            if (m != null) {
                m.node.removeFromParent();
            }
            m = new Mill();
            m.at = s.mill;
            all.put(s, m);
            node.attachChild(m.node);
            build(m, dir);
        }
        m.house.setLocalScale(1f, 0.10f + 0.90f * shut, 1f);
        m.wheel.setCullHint(shut >= 1f ? Spatial.CullHint.Inherit : Spatial.CullHint.Always);
        m.wheel.setLocalRotation(new Quaternion().fromAngleAxis((round / 8f % 1f) * FastMath.TWO_PI, Vector3f.UNIT_X));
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

    private Geometry part(Carpentry c, Node to) {
        Geometry g = BridgeMesh.unpicked("mill", moving);
        g.setMesh(c.mesh());
        g.updateModelBound();
        to.attachChild(g);
        return g;
    }

    /** All of it in its own axes: +x toward the river, z along the wall. */
    private void build(Mill m, int dir) {
        float[] f = WorldSprites.ahead(dir);
        float x = m.at[0], z = m.at[1], g = map.groundAt(x, z), seed = x * 3f + z;
        m.node.setLocalTranslation(x, g, z);
        m.node.setLocalRotation(new Quaternion().fromAngleAxis((float) Math.atan2(-f[1], f[0]), Vector3f.UNIT_Y));
        m.node.attachChild(m.house);
        // The race lies as high as the river comes, but never under the ground.
        float level = map.waterLevelAt(m.at[2], m.at[3]) - g, race = Math.max(-0.45f, Math.min(0.35f, level)), low = 0f;
        for (int k = -2; k <= 2; k++) {
            float px = x + f[0] * OUT - f[1] * k * 0.9f, pz = z + f[1] * OUT + f[0] * k * 0.9f, h = map.groundAt(px, pz) - g;
            race = Math.min(0.55f, Math.max(race, h + 0.14f));
            low = Math.min(low, h);
        }
        float axle = race + WHEEL - 0.30f;
        Carpentry c = new Carpentry();
        footing(c, seed, x, z, f, g);
        house(c, seed, axle);
        part(c, m.house);
        c = new Carpentry();
        race(c, seed, race, low, axle);
        part(c, m.node);
        c = new Carpentry();
        wheel(c, seed);
        part(c, m.wheel);
        m.wheel.setLocalTranslation(OUT, axle, 0f);
        m.node.attachChild(m.wheel);
        Shade dark = new Shade(map);
        dark.under(x, z, 2.1f, 3.6f, 0.42f);
        m.shade = dark.done(assets);
        node.attachChild(m.shade);
    }

    private void footing(Carpentry c, float seed, float x, float z, float[] f, float g) {
        float low = 0f;
        for (int k = 0; k < 8; k++) {
            low = Math.min(low, map.groundAt(x + 1.9f * cos(k * 0.785), z + 1.9f * sin(k * 0.785)) - g);
        }
        // Two courses of large stones, down to where the ground falls away.
        float deep = Math.min(0f, Math.max(-1.6f, low)) - 0.15f;
        int rows = Math.max(2, Math.round((0.75f - deep) / 0.40f));
        for (int r = 0; r < rows; r++) {
            float high = (0.75f - deep) / rows / 2f, y = deep + high * (2 * r + 1);
            for (int side = 0; side < 4; side++) {
                boolean end = side < 2;
                float e = side % 2 == 0 ? -1f : 1f, half = end ? 1.42f : 1.82f;
                int n = end ? 4 : 5;
                for (int k = 0; k < n; k++) {
                    float h = hash(seed + k + 7 * side, r, 611), at = -half + 2f * half * (k + 0.5f) / n, off = 0.02f * h;
                    float[] rgb = Carpentry.dye(h < 0.3f ? WARM : GREY, 0.80f + 0.34f * h);
                    if (end) {
                        c.block(at, y, (1.72f + off) * e, v(half / n * 0.97f, 0f, 0f), v(0f, high * 0.96f, 0f), v(0f, 0f, 0.16f), h, rgb);
                    } else {
                        c.block((1.36f + off) * e, y, at, v(0f, 0f, half / n * 0.97f), v(0f, high * 0.96f, 0f), v(0.16f, 0f, 0f), h, rgb);
                    }
                }
            }
        }
    }

    private void house(Carpentry c, float seed, float axle) {
        float[] oak = Carpentry.dye(OAK, 0.95f), iron = Carpentry.dye(IRON, 1f);
        float deep = 1.30f, wide = 1.70f;
        c.beam(0f, 0.72f, 0f, v(deep, 0f, 0f), v(0f, 0f, wide), v(0f, 0.02f, 0f), 0.5f, Carpentry.dye(BOARD, 0.6f));
        int courses = 10;
        for (int k = 0; k < courses; k++) {
            float y = 0.75f + (WALL - 0.75f) * (k + 0.5f) / courses, high = (WALL - 0.75f) / courses / 2f * 1.10f;
            for (int side = 0; side < 4; side++) {
                float h = hash(seed + k, side, 612), e = side % 2 == 0 ? -1f : 1f;
                float[] rgb = Carpentry.dye(BOARD, 0.78f + 0.34f * h);
                if (side < 2) {
                    c.beam(0f, y, wide * e, v(0f, high, 0.012f * e), v(deep, 0f, 0f), v(0f, 0f, 0.028f), h, rgb);
                } else if (side == 3) {
                    c.beam(deep, y, 0f, v(0.012f, high, 0f), v(0f, 0f, wide), v(0.028f, 0f, 0f), h, rgb);
                } else {
                    // Behind, the door is left out.
                    for (int d = -1; d <= 1; d += 2) {
                        c.beam(-deep, y, 1.10f * d, v(-0.012f, high, 0f), v(0f, 0f, wide - 1.10f), v(0.028f, 0f, 0f), h, rgb);
                    }
                }
            }
        }
        for (int e = -1; e <= 1; e += 2) {
            for (int d = -1; d <= 1; d += 2) {
                c.beam(deep * d, 1.85f, wide * e, v(0.105f, 0f, 0f), v(0f, 1.12f, 0f), v(0f, 0f, 0.105f), 0.4f, oak);
                c.log(deep * d * 0.94f, 0.95f, (wide + 0.05f) * e, deep * d * 0.30f, 1.95f, (wide + 0.05f) * e, 0.055f, 0.055f, Carpentry.PLANK, 0.5f, oak, 0f, 0f, 0f);
            }
            c.beam(0f, 0.86f, (wide + 0.035f) * e, v(0f, 0.095f, 0f), v(deep + 0.06f, 0f, 0f), v(0f, 0f, 0.060f), 0.3f, oak);
            c.beam(0f, 2.02f, (wide + 0.035f) * e, v(0f, 0.070f, 0f), v(deep + 0.03f, 0f, 0f), v(0f, 0f, 0.050f), 0.6f, oak);
            window(c, 0f, 2.46f, (wide + 0.04f) * e, 0f, e, iron);
            // Boards up the gable.
            int n = 9;
            for (int k = 0; k < n; k++) {
                float at = -deep - 0.1f + (2f * deep + 0.2f) * (k + 0.5f) / n, tall = (1f - Math.abs(at) / 1.95f) * 1.92f + 0.06f, h = hash(seed + k, e, 613);
                c.beam(at, WALL + tall / 2f - 0.03f, (wide - 0.01f) * e, v((deep + 0.1f) / n * 0.96f, 0f, 0f), v(0f, tall / 2f, 0f), v(0f, 0f, 0.026f), h, Carpentry.dye(BOARD, 0.80f + 0.32f * h));
            }
            c.log(deep * e, WALL, -wide - 0.35f, deep * e, WALL, wide + 0.35f, 0.095f, 0.095f, Carpentry.LOG, 0.4f, oak, 1f, 0f, 0f);
            for (int d = -1; d <= 1; d += 2) {
                c.log(0f, 4.92f, 2.10f * e, 1.98f * d, 2.86f, 2.10f * e, 0.070f, 0.070f, Carpentry.PLANK, 0.4f, oak, 0f, 0f, 0f);
            }
        }
        // The door, a step up to it, and a hoist over it for the sacks.
        for (int k = 0; k < 4; k++) {
            float h = hash(seed + k, 5f, 614);
            c.beam(-deep + 0.03f, 1.60f, -0.36f + 0.24f * k, v(0f, 0f, 0.115f), v(0f, 1.20f, 0f), v(0.022f, 0f, 0f), h, Carpentry.dye(BOARD, 0.62f + 0.2f * h));
        }
        for (int e = -1; e <= 1; e += 2) {
            c.beam(-deep - 0.02f, 1.62f, 0.53f * e, v(0f, 0f, 0.065f), v(0f, 1.26f, 0f), v(0.065f, 0f, 0f), 0.4f, oak);
            c.beam(-deep - 0.005f, 1.60f + 0.72f * e, 0f, v(0f, 0.036f, 0f), v(0f, 0f, 0.42f), v(0.012f, 0f, 0f), 0.4f, iron);
        }
        c.beam(-deep - 0.03f, 2.84f, 0f, v(0f, 0.075f, 0f), v(0f, 0f, 0.66f), v(0.075f, 0f, 0f), 0.4f, oak);
        c.block(-deep - 0.42f, 0.22f, 0f, v(0.26f, 0f, 0f), v(0f, 0.16f, 0f), v(0f, 0f, 0.62f), 0.4f, Carpentry.dye(GREY, 1.05f));
        c.block(-deep - 0.88f, 0.06f, 0f, v(0.24f, 0f, 0f), v(0f, 0.15f, 0f), v(0f, 0f, 0.70f), 0.7f, Carpentry.dye(WARM, 1f));
        // Sacks that have come, and a stone worn out, leaned on the wall.
        for (int k = 0; k < 3; k++) {
            float s = 1.02f - 0.1f * k, sx = -deep - 0.50f - 0.12f * (k & 1), sz = 0.98f + 0.42f * k;
            c.turned(sx, 0f, sz, new float[]{0.20f * s, 0.29f * s, 0.30f * s, 0.24f * s, 0.10f * s, 0.09f * s, 0.17f * s}, new float[]{0f, 0.08f * s, 0.34f * s, 0.60f * s, 0.72f * s, 0.76f * s, 0.88f * s}, 12, Carpentry.CLOTH + 0.4f, Carpentry.dye(SACK, 1f - 0.06f * k), 0.05f);
        }
        c.log(-deep - 0.62f, 0.52f, -1.12f, -deep - 0.46f, 0.56f, -1.12f, 0.56f, 0.56f, Carpentry.CAP, 0.4f, Carpentry.dye(GREY, 0.96f), 0f, 0f, 0f);
        c.log(-deep - 0.635f, 0.517f, -1.12f, -deep - 0.60f, 0.525f, -1.12f, 0.12f, 0.12f, Carpentry.CAP, 0.4f, Carpentry.dye(DARK, 1f), 0f, 0f, 0f);
        for (int k = 0; k < 8; k++) {
            float a = k * 0.785f;
            c.log(-deep - 0.632f, 0.517f + 0.17f * cos(a), -1.12f + 0.17f * sin(a), -deep - 0.632f, 0.517f + 0.50f * cos(a + 0.35f), -1.12f + 0.50f * sin(a + 0.35f), 0.014f, 0.014f, Carpentry.CAP, 0.4f, Carpentry.dye(0x7A746A, 1f), 0f, 0f, 0f);
        }
        // Where the axle goes in.
        c.log(deep - 0.05f, axle, 0f, deep + 0.10f, axle, 0f, 0.26f, 0.24f, Carpentry.LOG, 0.4f, oak, 0f, 0f, 0f);
        // The roof, of shingles, moss on the lower rows.
        float eaves = 2.86f, ridge = 4.92f, run = 1.98f, slope = (ridge - eaves) / run, along = 2.12f;
        int rows = 9, n = 17;
        for (int d = -1; d <= 1; d += 2) {
            for (int r = 0; r < rows; r++) {
                for (int k = 0; k < n; k++) {
                    float h = hash(seed + k + 19 * r, d, 615), out = run * (r + 0.52f) / rows, t = -along + 2f * along * (k + (r % 2 == 0 ? 0.42f : 0.58f)) / n, half = run / rows * 0.70f;
                    c.beam(out * d, ridge - out * slope + 0.05f + 0.016f * h, t, v(0f, 0f, along / n * 0.95f), v(half * d, -half * slope, 0f), v(0f, 0.019f, 0f), h, Carpentry.dye(r > 5 && h > 0.7f ? 0x8E9468 : SHINGLE, 0.74f + 0.44f * h));
                }
            }
        }
        c.beam(0f, ridge + 0.095f, 0f, v(0.09f, 0f, 0f), v(0f, 0f, along + 0.04f), v(0f, 0.032f, 0f), 0.3f, oak);
    }

    private static void window(Carpentry c, float x, float y, float z, float nx, float nz, float[] iron) {
        c.beam(x, y, z, v(0f, 0.22f, 0f), v(0.22f, 0f, 0f), v(0f, 0f, 0.012f), 0.4f, Carpentry.dye(DARK, 1f));
        float[] oak = Carpentry.dye(OAK, 1.05f);
        for (int e = -1; e <= 1; e += 2) {
            c.beam(x + 0.24f * e, y, z + 0.02f * nz, v(0.030f, 0f, 0f), v(0f, 0.27f, 0f), v(0f, 0f, 0.030f), 0.4f, oak);
            c.beam(x, y + 0.24f * e, z + 0.02f * nz, v(0f, 0.030f, 0f), v(0.27f, 0f, 0f), v(0f, 0f, 0.030f), 0.4f, oak);
            for (int k = 0; k < 2; k++) {
                c.beam(x + (0.33f + 0.12f * k) * e, y, z + 0.035f * nz, v(0.056f, 0f, 0f), v(0f, 0.25f, 0f), v(0f, 0f, 0.014f), 0.3f * k, Carpentry.dye(0x9A8E6E, 0.9f + 0.1f * k));
            }
            c.beam(x + 0.38f * e, y + 0.13f, z + 0.055f * nz, v(0f, 0.018f, 0f), v(0.13f, 0f, 0f), v(0f, 0f, 0.006f), 0.4f, iron);
        }
        c.beam(x, y, z + 0.02f * nz, v(0.014f, 0f, 0f), v(0f, 0.22f, 0f), v(0f, 0f, 0.014f), 0.4f, oak);
        c.beam(x, y, z + 0.02f * nz, v(0f, 0.014f, 0f), v(0.22f, 0f, 0f), v(0f, 0f, 0.014f), 0.4f, oak);
    }

    /** The race: a trough of planks with the water running in it, and out beyond the wheel the frame that carries its axle. */
    private void race(Carpentry c, float seed, float level, float low, float axle) {
        float in = OUT - 0.56f, out = OUT + 0.56f, half = 2.9f;
        float[] wet = Carpentry.dye(0x8A7C62, 1f), oak = Carpentry.dye(OAK, 0.95f);
        for (int e = 0; e < 2; e++) {
            float x = e == 0 ? in : out;
            for (int r = 0; r < 3; r++) {
                float h = hash(seed + r, e, 621);
                c.beam(x, level + 0.20f - 0.27f * r, 0f, v(0f, 0.132f, 0f), v(0f, 0f, half), v(0.040f, 0f, 0f), h, Carpentry.dye(0x9A8C70, 0.72f + 0.26f * h - 0.08f * r));
            }
            for (int k = -2; k <= 2; k++) {
                float px = x + (e == 0 ? -0.08f : 0.08f);
                c.log(px, low - 0.7f, 1.32f * k, px, level + 0.42f, 1.32f * k, 0.085f, 0.080f, Carpentry.PILE, 0.2f * (k + 2), wet, 0f, 0f, -99f);
            }
        }
        for (int k = -2; k <= 2; k += 4) {
            c.log(in - 0.16f, level + 0.44f, 1.32f * k, out + 0.16f, level + 0.44f, 1.32f * k, 0.070f, 0.070f, Carpentry.LOG, 0.5f, oak, 1f, 0f, 0f);
        }
        c.beam(OUT, level, 0f, v(0.53f, 0f, 0f), v(0f, 0f, half - 0.03f), v(0f, 0.004f, 0f), 0.4f, Carpentry.dye(WATER, 1.1f));
        // The sluice up the race, its board drawn.
        for (int e = -1; e <= 1; e += 2) {
            c.log(OUT + 0.54f * e, level - 0.4f, -half + 0.12f, OUT + 0.54f * e, level + 1.75f, -half + 0.12f, 0.070f, 0.065f, Carpentry.PILE, 0.4f, oak, 0f, 0f, -99f);
        }
        c.log(OUT - 0.70f, level + 1.66f, -half + 0.12f, OUT + 0.70f, level + 1.66f, -half + 0.12f, 0.070f, 0.070f, Carpentry.LOG, 0.4f, oak, 1f, 0f, 0f);
        c.beam(OUT, level + 0.92f, -half + 0.12f, v(0f, 0.30f, 0f), v(0.48f, 0f, 0f), v(0f, 0f, 0.030f), 0.6f, Carpentry.dye(BOARD, 0.85f));
        c.beam(OUT, level + 1.50f, -half + 0.12f, v(0.045f, 0f, 0f), v(0f, 0.42f, 0f), v(0f, 0f, 0.025f), 0.3f, Carpentry.dye(BOARD, 1f));
        // The bearing beyond the wheel.
        float bx = out + 0.24f;
        for (int e = -1; e <= 1; e += 2) {
            c.log(bx, low - 0.7f, 0.85f * e, bx, axle - 0.12f, 0.20f * e, 0.115f, 0.10f, Carpentry.PILE, 0.4f, oak, 0f, 0f, -99f);
        }
        c.log(bx, axle - 0.15f, -0.42f, bx, axle - 0.15f, 0.42f, 0.115f, 0.115f, Carpentry.LOG, 0.4f, oak, 1f, 0f, 0f);
        c.log(bx, level + 0.55f, -0.75f, bx, level + 0.55f, 0.75f, 0.065f, 0.065f, Carpentry.LOG, 0.4f, oak, 1f, 0f, 0f);
    }

    /** Two rims of felloes on eight arms each, and sixteen floats between; it turns about its own x. */
    private void wheel(Carpentry c, float seed) {
        float[] arm = Carpentry.dye(OAK, 1f), iron = Carpentry.dye(IRON, 1f);
        c.log(1.0f - OUT, 0f, 0f, 1.02f, 0f, 0f, 0.150f, 0.150f, Carpentry.LOG, 0.4f, Carpentry.dye(OAK, 0.85f), 0f, 0f, 0f);
        for (int e = -1; e <= 1; e += 2) {
            float x = 0.37f * e;
            c.log(x - 0.05f, 0f, 0f, x + 0.05f, 0f, 0f, 0.185f, 0.185f, Carpentry.CAP, 0.4f, iron, 0f, 0f, 0f);
            for (int k = 0; k < 8; k++) {
                float a = k * 0.7854f;
                c.log(x, 0.10f * cos(a), 0.10f * sin(a), x, WHEEL * 0.96f * cos(a), WHEEL * 0.96f * sin(a), 0.058f, 0.050f, Carpentry.LOG, 0.1f * k, arm, 0f, 0f, 0f);
            }
            int n = 24;
            for (int k = 0; k < n; k++) {
                float a = (k + 0.5f) * 6.2832f / n, h = hash(seed + k, e, 622), r = WHEEL * 0.92f, half = r * 3.1416f / n * 1.04f;
                c.beam(x + 0.02f * e, r * cos(a), r * sin(a), v(0f, 0.135f * cos(a), 0.135f * sin(a)), v(0f, -sin(a) * half, cos(a) * half), v(0.035f, 0f, 0f), h, Carpentry.dye(BOARD, 0.74f + 0.30f * h));
                if (k % 3 == 0) {
                    float b = a + 3.1416f / n;
                    c.log(x + 0.045f * e, r * cos(b), r * sin(b), x + 0.080f * e, r * cos(b), r * sin(b), 0.034f, 0.022f, Carpentry.CAP, 0.4f, iron, 0f, 0f, 0f);
                }
            }
        }
        for (int k = 0; k < 16; k++) {
            float a = k * 0.3927f, h = hash(seed + k, 7f, 623), r = WHEEL * 0.95f;
            c.beam(0f, r * cos(a), r * sin(a), v(0f, 0.23f * cos(a), 0.23f * sin(a)), v(0.36f, 0f, 0f), v(0f, -sin(a) * 0.024f, cos(a) * 0.024f), h, Carpentry.dye(BOARD, 0.66f + 0.32f * h));
            if (h > 0.45f) {
                // Weed that has caught on it.
                for (int i = 0; i < 3; i++) {
                    float x = -0.24f + 0.22f * i, q = WHEEL + 0.05f;
                    c.log(x, q * cos(a), q * sin(a), x + 0.02f, q * cos(a - 0.10f), q * sin(a - 0.10f), 0.026f, 0.008f, Carpentry.ROPE, h, Carpentry.dye(0x7C9258, 0.8f + 0.3f * h), 0f, 0f, 0f);
                }
            }
        }
    }
}
