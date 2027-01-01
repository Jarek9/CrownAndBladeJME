package com.crownandblade.render;

import com.crownandblade.core.GameClock;
import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Settlement;
import com.jme3.asset.AssetManager;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.Node;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * The apple trees beside the villages: in blossom in spring, green with small
 * fruit in summer, hung with apples in autumn until they are picked, and bare
 * in winter. While there is fruit to pick a ladder leans in one of them and
 * baskets stand under the others, fuller as the trees grow emptier.
 *
 * Leaves are set round the ends of the boughs and lit as the whole clump
 * would be. Trees alike share a mesh. They bend in the wind as the crops do,
 * see Tilth, whose material they use.
 */
public final class Orchards {

    private static final int SPRING = 0, SUMMER = 1, AUTUMN = 2, WINTER = 3, PICKED = 4, FORMS = 3;
    private static final int TREE = 0, FRUIT = 8, LADDER = 16, BASKET = 24;
    /** Steps in which the fruit grows less. */
    private static final int STEPS = 4;
    private static final int NEAR = 0, MID = 1, FAR = 2;
    private static final int BARK = 0xA89A88, WOOD = 0xB8A482;
    private static final float BENDS = 20f;
    private static final float[] APPLE = {0.085f, 0.095f, 0.12f};

    private static final class Grove {
        final Node node = new Node("orchard");
        Geometry[] trees, fruit;
        Geometry ladder;
        final Geometry[] baskets = new Geometry[3];
        int shown = -1;
    }

    private final BattleMap map;
    private final AssetManager assets;
    private final Tilth tilth;
    private final Node node = new Node("orchards");
    private final Map<Integer, Mesh> meshes = new HashMap<>();
    private final Map<Settlement, Grove> all = new IdentityHashMap<>();

    public Orchards(AssetManager assets, BattleMap map, Tilth tilth) {
        this.assets = assets;
        this.map = map;
        this.tilth = tilth;
    }

    public Node node() {
        return node;
    }

    // ------------------------------------------------------------ what is shown

    void show(Settlement s, GameClock.Season season) {
        List<float[]> trees = s.orchard;
        int n = trees.size(), level = tilth.level();
        float share = Math.max(0f, Math.min(1f, s.fruit / (n * 1.8f)));
        boolean ripe = season == GameClock.Season.AUTUMN && s.fruit >= 1f;
        int state = season == GameClock.Season.AUTUMN && !ripe ? PICKED : season.ordinal(), step = ripe ? Math.max(1, (int) Math.ceil(share * STEPS)) : season == GameClock.Season.SUMMER ? STEPS + 1 : 0;
        Grove g = all.get(s);
        if (g == null) {
            g = plant(s);
        }
        int now = (state * 16 + step) * 4 + level;
        if (now == g.shown) {
            return;
        }
        g.shown = now;
        for (int i = 0; i < n; i++) {
            int form = Math.floorMod((int) trees.get(i)[2], FORMS);
            set(g.trees[i], mesh(TREE + state, form, level));
            g.fruit[i].setCullHint(step > 0 && (level < FAR || ripe) ? com.jme3.scene.Spatial.CullHint.Inherit : com.jme3.scene.Spatial.CullHint.Always);
            if (step > 0) {
                set(g.fruit[i], mesh(FRUIT + step, form, level));
            }
        }
        com.jme3.scene.Spatial.CullHint busy = ripe ? com.jme3.scene.Spatial.CullHint.Inherit : com.jme3.scene.Spatial.CullHint.Always;
        g.ladder.setCullHint(busy);
        for (int k = 0; k < g.baskets.length; k++) {
            g.baskets[k].setCullHint(busy);
            if (ripe) {
                // One is filled after another.
                float full = (1f - share) * g.baskets.length - k;
                set(g.baskets[k], mesh(BASKET + Math.max(0, Math.min(3, Math.round(full * 3f))), k, level));
            }
        }
    }

    private static void set(Geometry g, Mesh m) {
        if (g.getMesh() != m) {
            g.setMesh(m);
            g.updateModelBound();
        }
    }

    private Geometry piece(Grove g, Mesh m, float x, float z, float turn) {
        Geometry p = BridgeMesh.unpicked("apple-tree", tilth.stuff());
        p.setMesh(m);
        p.setLocalTranslation(x, map.elevationAt(x, z) - 0.03f, z);
        p.setLocalRotation(new Quaternion().fromAngleAxis(turn, Vector3f.UNIT_Y));
        p.updateModelBound();
        g.node.attachChild(p);
        return p;
    }

    private Grove plant(Settlement s) {
        List<float[]> trees = s.orchard;
        int n = trees.size();
        Grove g = new Grove();
        g.trees = new Geometry[n];
        g.fruit = new Geometry[n];
        Shade dark = new Shade(map);
        for (int i = 0; i < n; i++) {
            float[] t = trees.get(i);
            // No two in a row stand alike.
            float turn = hash(i, s.id, 1301) * 6.28f, size = 0.90f + 0.18f * hash(i, s.id, 1302);
            g.trees[i] = piece(g, mesh(TREE + SUMMER, 0, FAR), t[0], t[1], turn);
            g.fruit[i] = piece(g, mesh(TREE + SUMMER, 0, FAR), t[0], t[1], turn);
            g.trees[i].setLocalScale(size);
            g.fruit[i].setLocalScale(size);
            dark.under(t[0], t[1], 1.45f, 4.2f, 0.34f);
        }
        float[] t = trees.get(Math.floorMod(s.id * 3, n));
        g.ladder = piece(g, mesh(LADDER, 0, NEAR), t[0], t[1], 1.55f + 0.5f * (hash(s.id, 1f, 1303) - 0.5f));
        for (int k = 0; k < g.baskets.length; k++) {
            // On the side of a tree where one sees it, clear of the man who picks there.
            float[] a = trees.get(Math.floorMod(s.id * 3 + 2 + 3 * k, n));
            float x = a[0] + 1.35f + 0.3f * hash(s.id, k, 1304), z = a[1] - 0.15f + 0.5f * hash(s.id, k, 1305);
            g.baskets[k] = piece(g, mesh(BASKET, k, NEAR), x, z, k * 1.9f);
        }
        node.attachChild(g.node);
        g.node.attachChild(dark.done(assets));
        all.put(s, g);
        return g;
    }

    private Mesh mesh(int what, int form, int level) {
        return meshes.computeIfAbsent((what * 8 + form) * 4 + level, k -> make(what, form, level).mesh());
    }

    /** For tests too. */
    static Carpentry make(int what, int form, int level) {
        Carpentry c = new Carpentry();
        if (what >= BASKET) {
            basket(c, what - BASKET, form, level);
        } else if (what >= LADDER) {
            ladder(c);
        } else if (what >= FRUIT) {
            apples(c, what - FRUIT, form, level);
        } else {
            tree(c, what, form, level);
        }
        return c;
    }

    // -------------------------------------------------------------- the making

    private static float hash(float a, float b, int k) {
        return Churchyards.hash(a, b, k);
    }

    private static float cos(double a) {
        return (float) Math.cos(a);
    }

    private static float sin(double a) {
        return (float) Math.sin(a);
    }

    /** Where the trunk divides. */
    private static float[] fork(int form) {
        return new float[]{0.30f * (hash(form, 1f, 1310) - 0.5f), 1.88f + 0.25f * hash(form, 2f, 1310), 0.30f * (hash(form, 3f, 1310) - 0.5f)};
    }

    /** The clumps of its crown, each {x, y, z, radius}: seven at the ends of the boughs, one over all, four between. */
    private static float[][] clumps(int form) {
        float[] f = fork(form);
        float[][] out = new float[12][];
        for (int i = 0; i < 12; i++) {
            float a = (i < 7 ? i * 0.8976f : i * 1.5708f + 0.5f) + 0.55f * hash(i, form, 1311), h = hash(i, form, 1312), d = i < 7 ? 1.02f + 0.24f * h : i == 7 ? 0.12f : 0.58f;
            float y = i < 7 ? 1.12f + 0.78f * hash(i, form, 1313) : i == 7 ? 2.38f : 1.84f + 0.46f * h;
            out[i] = new float[]{f[0] + d * cos(a), f[1] + y, f[2] + d * sin(a), (i < 7 ? 0.58f : i == 7 ? 0.62f : 0.66f) + 0.12f * h};
        }
        return out;
    }

    private static void bough(Carpentry c, float x0, float y0, float z0, float x1, float y1, float z1, float r0, float r1, float own, float shade) {
        // Counted as standing in no water, and not so high that it would be taken to bend.
        c.log(x0, y0, z0, x1, y1, z1, r0, r1, Carpentry.PILE, own * 0.98f, Carpentry.dye(BARK, shade), 0f, r0 > 0.05f ? 0.022f : 0f, -8f);
    }

    private static void tree(Carpentry c, int state, int form, int level) {
        float[] f = fork(form);
        float[][] at = clumps(form);
        // The trunk, spreading into its roots, a knot in it.
        bough(c, 0f, -0.25f, 0f, f[0] * 0.5f, f[1] * 0.55f, f[2] * 0.5f, 0.235f, 0.175f, 0.2f, 0.80f);
        bough(c, f[0] * 0.5f, f[1] * 0.53f, f[2] * 0.5f, f[0], f[1] + 0.06f, f[2], 0.178f, 0.165f, 0.5f, 0.86f);
        for (int k = 0; k < 5 && level < FAR; k++) {
            float a = k * 1.2566f + form;
            bough(c, 0.10f * cos(a), 0.30f, 0.10f * sin(a), 0.46f * cos(a + 0.2f), -0.06f, 0.46f * sin(a + 0.2f), 0.115f, 0.045f, 0.17f * k, 0.78f);
        }
        if (level == NEAR) {
            float a = form * 2f + 0.8f;
            bough(c, f[0] * 0.4f + 0.10f * cos(a), 0.95f, f[2] * 0.4f + 0.10f * sin(a), f[0] * 0.4f + 0.25f * cos(a), 1.02f, f[2] * 0.4f + 0.25f * sin(a), 0.085f, 0.055f, 0.7f, 0.72f);
        }
        for (int i = 0; i < at.length; i++) {
            float[] p = at[i];
            float h = hash(i, form, 1314), mx = f[0] + (p[0] - f[0]) * 0.58f, mz = f[2] + (p[2] - f[2]) * 0.58f, my = f[1] + (p[1] - f[1]) * 0.44f;
            if (i < 8) {
                bough(c, f[0], f[1] - 0.05f, f[2], mx, my, mz, 0.098f, 0.066f, h, 0.86f);
            }
            bough(c, mx, my, mz, p[0], p[1], p[2], i < 8 ? 0.068f : 0.045f, 0.028f, h, 0.92f);
            int twigs = state == WINTER ? level == NEAR ? 9 : level == MID ? 6 : 4 : level == NEAR ? 3 : 0, since = c.corners();
            for (int k = 0; k < twigs; k++) {
                // Apple wood: short crooked twigs, turning up.
                float g = hash(k, i, 1315 + form), a = k * 2.4f + h * 6f, t = 0.45f + 0.55f * g, bx = mx + (p[0] - mx) * t, by = my + (p[1] - my) * t, bz = mz + (p[2] - mz) * t, l = p[3] * (0.75f + 0.5f * hash(i, k, 1316)), up = l * (0.25f + 0.7f * g);
                float ex = bx + l * 0.85f * cos(a), ey = by + up * 0.35f, ez = bz + l * 0.85f * sin(a), r = level == NEAR ? 0.020f : level == MID ? 0.030f : 0.045f;
                bough(c, bx, by, bz, ex, ey, ez, r, r * 0.7f, g, 0.95f);
                bough(c, ex, ey, ez, ex + l * 0.34f * cos(a + 0.6f), ey + up * 0.45f, ez + l * 0.34f * sin(a + 0.6f), r * 0.7f, r * 0.3f, g, 1f);
                if (state == WINTER && level == NEAR) {
                    for (int q = 0; q < 2; q++) {
                        float b = a + (q == 0 ? -0.8f : 0.9f), sx = bx + (ex - bx) * (0.5f + 0.4f * q), sy = by + (ey - by) * (0.5f + 0.4f * q), sz = bz + (ez - bz) * (0.5f + 0.4f * q);
                        bough(c, sx, sy, sz, sx + l * 0.30f * cos(b), sy + l * 0.28f, sz + l * 0.30f * sin(b), 0.012f, 0.005f, g, 1f);
                    }
                }
            }
            c.sways(since, 1.6f, 0.13f, BENDS);
        }
        if (state != WINTER) {
            crown(c, state, form, level, at);
        }
        ground(c, state, form, level);
    }

    /** Leaves, and in spring the blossom among them. */
    private static void crown(Carpentry c, int state, int form, int level, float[][] at) {
        boolean blossom = state == SPRING;
        int[] dye = blossom ? new int[]{0xB2C898, 0xA2BC88, 0xC2D4A4} : state == SUMMER ? new int[]{0x96AC7C, 0x86A070, 0xA6B88A} : new int[]{0xCEBC8A, 0xA4AE80, 0xC4A682};
        int petal = form == 1 ? 0xFCDCE4 : form == 2 ? 0xFAF2EE : 0xFCE8EC, since = c.corners();
        int leaves = level == NEAR ? 150 : level == MID ? 52 : 13;
        float size = level == NEAR ? 0.17f : level == MID ? 0.28f : 0.56f;
        if (state == PICKED) {
            leaves = leaves * 3 / 4;
        }
        for (int i = 0; i < at.length; i++) {
            float[] p = at[i];
            // What is dark inside it.
            blob(c, p[0], p[1] - 0.04f, p[2], p[3] * (level == FAR ? 0.86f : 0.60f), dye[i % 3], level == FAR ? 0.66f : 0.54f, level == NEAR ? 8 : 6, i + form * 20);
            for (int k = 0; k < leaves; k++) {
                float h = hash(k, i, 1320 + form), g = hash(k, i, 1321 + form), e = hash(k, i, 1322 + form), y = 1f - 2f * (k + 0.5f) / leaves, a = k * 2.39996f + i, q = (float) Math.sqrt(1f - y * y), far = p[3] * (0.78f + 0.34f * h);
                float nx = q * cos(a), nz = q * sin(a), x = p[0] + nx * far, yy = p[1] + y * far * 0.88f, z = p[2] + nz * far;
                if (y < -0.72f && level != NEAR) {
                    continue;
                }
                // The lower and the inner ones lie in the shade of the rest.
                float lit = (0.66f + 0.20f * y + 0.16f * Math.min(1f, (yy - 2.6f) / 2.2f) + 0.24f * g) * (0.80f + 0.25f * h);
                boolean flower = blossom && e < 0.62f && y > -0.6f;
                if (flower && level == NEAR) {
                    Tilth.flower(c, x + nx * 0.03f, yy + 0.02f, z + nz * 0.03f, 0.060f + 0.018f * g, petal, 0xE8D890, level, g * 0.98f);
                    if (k % 3 != 0) {
                        continue;
                    }
                }
                int rgb = flower && level > NEAR ? petal : dye[(int) (g * 2.99f)];
                leaf(c, x, yy, z, nx, y, nz, size * (0.78f + 0.44f * e) * (blossom && !flower ? 0.8f : 1f), h * 6.28f, Carpentry.dye(rgb, flower ? 0.80f + 0.35f * lit : lit * 1.12f), Math.min(0.98f, 0.08f * i + 0.05f * g));
            }
        }
        c.sways(since, 1.6f, 0.13f, BENDS);
    }

    /** One leaf: a strip the shader cuts to its shape, lit as the side of the clump it grows on. */
    private static void leaf(Carpentry c, float x, float y, float z, float nx, float ny, float nz, float len, float turn, float[] rgb, float own) {
        // Out of the clump and hanging a little; across it whichever way it happens to lie.
        float dx = nx * 0.55f + 0.75f * cos(turn), dy = ny * 0.35f - 0.22f, dz = nz * 0.55f + 0.75f * sin(turn), l = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        dx /= l;
        dy /= l;
        dz /= l;
        float ax = dy * nz - dz * ny + 0.05f, ay = dz * nx - dx * nz, az = dx * ny - dy * nx, m = (float) Math.sqrt(ax * ax + ay * ay + az * az), w = len * 0.34f / Math.max(0.05f, m);
        float[][] q = {{-0.5f, -1f}, {-0.5f, 1f}, {0.5f, 1f}, {0.5f, -1f}};
        for (int i : new int[]{0, 1, 2, 0, 2, 3}) {
            float u = q[i][0] * len, v = q[i][1] * w;
            c.corner(x + dx * u + ax * v, y + dy * u + ay * v, z + dz * u + az * v, nx * 0.75f, 0.55f + 0.45f * ny, nz * 0.75f, q[i][0] + 0.5f, q[i][1], Carpentry.LEAF + own, 9f, rgb, 0f);
        }
    }

    private static void blob(Carpentry c, float x, float y, float z, float r, int rgb, float shade, int round, int salt) {
        int up = 4;
        for (int j = 0; j < up; j++) {
            for (int e = 0; e < round; e++) {
                for (int[] t : new int[][]{{0, 0}, {1, 0}, {1, 1}, {0, 0}, {1, 1}, {0, 1}}) {
                    int ee = (e + t[0]) % round, jj = j + t[1];
                    double a = ee * 6.2832 / round, b = -1.5708 + jj * Math.PI / up;
                    float k = r * (0.84f + 0.30f * hash(jj == 0 || jj == up ? 0 : ee, jj, 1330 + salt)), nx = cos(a) * cos(b), ny = sin(b), nz = sin(a) * cos(b);
                    c.corner(x + nx * k, y + ny * k * 0.88f, z + nz * k, nx * 0.7f, 0.55f + 0.45f * ny, nz * 0.7f, 0.1f, 0.1f, Carpentry.CAP + 0.4f, 9f, Carpentry.dye(rgb, shade * (0.80f + 0.35f * ny)), 0f);
                }
            }
        }
    }

    /** Longer grass about its foot; petals, leaves or a windfall lying in it. */
    private static void ground(Carpentry c, int state, int form, int level) {
        int blades = level == NEAR ? 80 : level == MID ? 26 : 0, salt = 1340 + form;
        for (int k = 0; k < blades; k++) {
            float h = hash(k, 1f, salt), g = hash(k, 2f, salt), a = k * 2.4f, d = 0.16f + 0.52f * g, tall = (state == WINTER ? 0.20f : 0.34f) * (0.6f + 0.7f * h);
            int rgb = state == WINTER ? 0xC0B48C : state >= AUTUMN ? 0xB0B080 : 0x96B078;
            Tilth.blade(c, d * cos(a), -0.02f, d * sin(a), h * 21f, 0.16f + 0.1f * h, tall, tall * 0.35f, level == NEAR ? 0.016f : 0.034f, 2, Carpentry.dye(rgb, 0.55f), Carpentry.dye(rgb, 0.90f + 0.2f * g), h * 0.98f);
        }
        if (level == FAR || state == SUMMER || state == WINTER) {
            return;
        }
        for (int k = 0; k < (level == NEAR ? 70 : 24); k++) {
            float h = hash(k, 3f, salt), g = hash(k, 4f, salt), a = k * 2.4f + 1f, d = 1.55f * (float) Math.sqrt(hash(k, 5f, salt)), size = (state == SPRING ? 0.055f : 0.13f) * (level == NEAR ? 1f : 1.7f);
            int rgb = state == SPRING ? 0xFAECEE : g < 0.4f ? 0xD4B06C : g < 0.7f ? 0xC08C60 : 0xB8AC70;
            leaf(c, d * cos(a), 0.065f, d * sin(a), 0.1f * (h - 0.5f), 1f, 0.1f * (g - 0.5f), size * (0.8f + 0.5f * h), h * 40f, Carpentry.dye(rgb, 0.84f + 0.25f * g), g * 0.98f);
        }
        for (int k = 0; k < 9 && state == AUTUMN; k++) {
            float a = k * 2.4f + 2f, d = 0.55f + 0.95f * hash(k, 6f, salt);
            apple(c, d * cos(a), 0.09f, d * sin(a), APPLE[level] * 0.95f, hash(k, 7f, salt), false, level);
        }
    }

    /** What hangs in the crown: so many quarters of it, or the small green fruit of summer. */
    private static void apples(Carpentry c, int step, int form, int level) {
        boolean green = step > STEPS;
        float[][] at = clumps(form);
        int n = level == NEAR ? 96 : level == MID ? 72 : 40, since = c.corners();
        for (int k = 0; k < n; k++) {
            float h = hash(k, 1f, 1350 + form);
            // What hangs low is picked first.
            float[] p = at[(int) (hash(k, 2f, 1350 + form) * 11.99f)];
            float y = 1.5f * hash(k, 3f, 1350 + form) - 0.85f, a = h * 50f, q = (float) Math.sqrt(Math.max(0.05f, 1f - y * y)), far = p[3] * 1.06f, yy = p[1] + y * far * 0.88f;
            float high = Math.max(0f, Math.min(1f, (yy - 2.4f) / 2.4f));
            if (!green && hash(k, 4f, 1350 + form) * 0.5f + 0.5f * (1f - high) > step / (float) STEPS + 0.02f || green && k % 2 == 0) {
                continue;
            }
            apple(c, p[0] + q * cos(a) * far, yy - 0.03f, p[2] + q * sin(a) * far, APPLE[level] * (green ? 0.55f : 0.85f + 0.3f * h), h, green, level);
        }
        c.sways(since, 1.6f, 0.13f, BENDS);
    }

    /** Red on the side toward the sun, yellow on the other, hollowed about its stalk. */
    private static void apple(Carpentry c, float x, float y, float z, float r, float own, boolean green, int level) {
        int round = level == NEAR ? 8 : 5;
        float[] up = level == NEAR ? new float[]{-0.86f, -0.45f, 0.15f, 0.62f, 0.86f, 0.66f} : new float[]{-0.85f, 0.15f, 0.85f}, wide = level == NEAR ? new float[]{0.30f, 0.86f, 1.0f, 0.78f, 0.38f, 0.01f} : new float[]{0.25f, 1f, 0.2f};
        int sun = green ? 0xB4C488 : own < 0.22f ? 0xE8C070 : 0xDC6450, other = green ? 0xA0B47C : own < 0.22f ? 0xE0CC80 : own < 0.6f ? 0xD89058 : 0xC04C44;
        for (int j = 0; j + 1 < up.length; j++) {
            for (int e = 0; e < round; e++) {
                for (int[] t : new int[][]{{0, 0}, {1, 0}, {1, 1}, {0, 0}, {1, 1}, {0, 1}}) {
                    int jj = j + t[1];
                    double a = (e + t[0]) * 6.2832 / round;
                    float nx = cos(a), nz = sin(a), warm = 0.5f + 0.5f * (nx * 0.6f + nz * 0.5f);
                    c.corner(x + nx * r * wide[jj], y + r * up[jj], z + nz * r * wide[jj], nx * wide[jj], up[jj] + 0.25f, nz * wide[jj], 0.3f * nx, 0.3f * nz, Carpentry.CAP + 0.4f, 9f, Carpentry.dye(warm > 0.45f ? sun : other, 0.88f + 0.22f * warm), 0f);
                }
            }
        }
        if (level == NEAR) {
            c.log(x, y + r * 0.66f, z, x + r * 0.15f, y + r * 1.35f, z, r * 0.09f, r * 0.07f, Carpentry.CAP, 0.4f, Carpentry.dye(0x6A5844, 1f), 0f, 0f, 0f);
        }
    }

    /** Leant into the crown from in front, narrower at its top. */
    private static void ladder(Carpentry c) {
        float foot = 1.55f, head = 0.55f, tall = 4.40f;
        for (int e = -1; e <= 1; e += 2) {
            bar(c, 0.30f * e, -0.05f, foot, 0.17f * e, tall, head, 0.045f);
        }
        for (int k = 1; k < 11; k++) {
            float t = k / 11f, w = 0.33f - 0.13f * t;
            bar(c, -w, tall * t, foot + (head - foot) * t, w, tall * t, foot + (head - foot) * t, 0.026f);
        }
    }

    private static void bar(Carpentry c, float x0, float y0, float z0, float x1, float y1, float z1, float r) {
        c.log(x0, y0, z0, x1, y1, z1, r, r * 0.9f, Carpentry.PILE, 0.4f, Carpentry.dye(WOOD, 1f), 0f, 0f, -8f);
    }

    /** A wicker basket with a handle, {@code full} thirds of it full. */
    private static void basket(Carpentry c, int full, int form, int level) {
        float[] r = {0.24f, 0.30f, 0.345f, 0.365f}, up = {0f, 0.16f, 0.32f, 0.44f};
        int round = level == NEAR ? 16 : 8;
        c.turned(0f, 0f, 0f, r, up, round, Carpentry.HAY + 0.3f, Carpentry.dye(0xC0A478, 0.90f), 0f);
        c.turned(0f, 0f, 0f, new float[]{0.345f, 0.30f, 0.001f}, new float[]{0.43f, 0.10f, 0.09f}, round, Carpentry.CAP + 0.4f, Carpentry.dye(0x7A6448, 0.7f), 0f);
        for (int j = 0; j < (level == NEAR ? 6 : 1); j++) {
            // Withies woven round, and the rim.
            float y = level == NEAR ? 0.05f + 0.078f * j : 0.44f, rad = 0.245f + 0.27f * y;
            for (int k = 0; k < round; k++) {
                float a = k * 6.2832f / round, b = a + 6.2832f / round, in = ((k + j) % 2 == 0 ? 1f : -1f) * (j == 5 ? 0f : 0.010f), w = j == 5 ? 0.026f : 0.020f;
                c.log((rad + in) * cos(a), y, (rad + in) * sin(a), (rad - in) * cos(b), y, (rad - in) * sin(b), w, w, Carpentry.ROPE, 0.1f * j, Carpentry.dye(j % 2 == 0 ? 0xCCB084 : 0xB49870, 1f), 0f, 0f, 0f);
            }
        }
        for (int k = 0; k < 8; k++) {
            float a = k * 0.3927f, b = a + 0.3927f;
            c.log(0.36f * cos(a), 0.44f + 0.36f * sin(a), 0f, 0.36f * cos(b), 0.44f + 0.36f * sin(b), 0f, 0.024f, 0.024f, Carpentry.ROPE, 0.4f, Carpentry.dye(0xB89C70, 1f), 0f, 0f, 0f);
        }
        for (int k = 0; k < full * 8; k++) {
            float a = k * 2.4f, q = 0.27f * (float) Math.sqrt((k % 8 + 0.5f) / 8f);
            apple(c, q * cos(a), 0.14f + 0.13f * (k / 8) + 0.05f * (1f - q / 0.27f), q * sin(a), 0.082f, hash(k, form, 1360), false, level);
        }
        for (int k = 0; k < 4; k++) {
            float a = k * 1.7f + form, d = 0.50f + 0.2f * hash(k, form, 1361);
            apple(c, d * cos(a), 0.085f, d * sin(a), 0.080f, hash(k, form, 1362), false, level);
        }
    }
}
