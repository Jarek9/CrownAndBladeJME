package com.crownandblade.render;

import com.crownandblade.core.GameClock;
import com.crownandblade.render.bake.Crops;
import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Settlement;
import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;
import com.jme3.math.Vector4f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.Node;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * What stands in the fields: corn with its ears and the poppies in it, flax in
 * flower, turnips and cabbages on their ridges; and once it is mown stubble
 * with stooks drying on it.
 *
 * A field is laid out in patches, the same that are mown one after another.
 * From close by each patch is a mesh shared with all others like it; from
 * farther off a whole field is made into one, of fewer and broader plants,
 * and made anew when it has grown or some of it is down. It bends in the wind
 * and gives way to people by Timber.vert.
 */
public final class Tilth {

    /** The side of a patch as it is made; a field stretches it a little. */
    private static final float SIDE = 1.8f;
    private static final int NEAR = 0, MID = 1, FAR = 2;
    /** Dots of the screen to a unit: below the one plants are drawn broader, below the other as tufts. */
    private static final float BROADER = 20f, TUFTS = 7f;
    private static final int STUBBLE = 30, STOOK = 31, RIDGES = 32, FORMS = 3;
    /** How high each crop stands at each of its stages. */
    private static final float[][] TALL = {{0.26f, 0.72f, 1.22f, 1.56f, 1.58f}, {0.20f, 0.40f, 0.60f, 0.74f, 0.80f}, {0.22f, 0.60f, 1.02f, 1.28f, 1.30f}};
    /** Added to the height of whatever bends, for the shader to know it by. */
    private static final float BENDS = 20f;

    private static final class Plot {
        final Node node = new Node("plot");
        Geometry[] cells;
        Geometry whole;
        int[] what;
        int level = -1;
        float grown = -1f;
        boolean stale;
    }

    private final BattleMap map;
    private final Node node = new Node("fields");
    private final Material stuff;
    private final Map<Integer, Carpentry> patches = new HashMap<>();
    private final Map<Integer, Mesh> meshes = new HashMap<>();
    private final Map<Settlement.Field, Plot> all = new IdentityHashMap<>();
    private final Carpentry bench = new Carpentry();
    private int level = MID;
    private int made;
    /** Work left for this frame: a field from afar counts one, a field of broader plants three. */
    private int left;
    private static final int A_FRAME = 4;

    public Tilth(AssetManager assets, BattleMap map) {
        this.map = map;
        stuff = BridgeMesh.timber(assets, false);
        stuff.setBoolean("Turning", true);
        stuff.setBoolean("Sway", true);
    }

    public Node node() {
        return node;
    }

    /** For the orchards: what bends in the wind, and how near all of it is seen. */
    Material stuff() {
        return stuff;
    }

    int level() {
        return level;
    }

    /** For tests: how often a whole field has been made anew. */
    public int made() {
        return made;
    }

    /** @param dots how many dots of the screen a unit takes */
    public void view(float dots) {
        left = A_FRAME;
        spent = 0L;
        // Not to and fro at the edge of it.
        level = dots > BROADER * (level == NEAR ? 0.92f : 1f) ? NEAR : dots > TUFTS * (level <= MID ? 0.92f : 1f) ? MID : FAR;
    }

    public void light(float time, ColorRGBA tint, float clouds, float mist, Wind air, float snow, float wet, float blaze) {
        BridgeMesh.light(stuff, time, tint, clouds, mist, air, snow, wet, blaze);
        stuff.setFloat("Wind", air.strength());
        stuff.setVector2("Gusts", air.gusts());
        stuff.setFloat("Across", air.across());
    }

    public void fires(Vector4f[] fires, int count) {
        BridgeMesh.fires(stuff, fires, count);
    }

    /** Who goes through it just now. */
    public void parted(Parting by) {
        if (by.many() > 0) {
            stuff.setParam("Press", com.jme3.shader.VarType.Vector4Array, by.places());
        }
        stuff.setInt("PressCount", by.many());
    }

    // ------------------------------------------------------------ what is shown

    void show(Settlement s, GameClock.Season season) {
        for (Settlement.Field f : s.fields) {
            show(f, season);
        }
    }

    private void show(Settlement.Field f, GameClock.Season season) {
        int cols = f.columns(), rows = f.rows(), kind = Crops.Kind.valueOf(f.crop.name()).ordinal();
        Plot p = all.get(f);
        if (p == null) {
            p = new Plot();
            p.what = new int[rows * cols];
            p.node.setLocalTranslation(f.x, 0f, f.z);
            all.put(f, p);
            node.attachChild(p.node);
        }
        boolean anew = p.level != level || p.stale;
        int stage = Math.max(0, Math.min(Crops.STAGES - 1, (int) (f.growth * Crops.STAGES)));
        boolean carted = f.cut >= 1f && (f.growth > 0.06f || season == GameClock.Season.WINTER);
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                int what = !f.down(r, c) ? kind * 8 + stage : f.crop == Settlement.Crop.ROOTS ? RIDGES : !carted && (r * 2 + c * 3 + f.variant) % 5 == 0 ? STOOK : STUBBLE;
                // Turnips in one field and cabbages in the next; otherwise it is only so that no two look alike.
                int form = kind == 1 ? (f.variant & 1) * FORMS + (int) (Churchyards.hash(r, c, 1201) * (FORMS - 0.01f)) : (int) (Churchyards.hash(r + f.variant, c, 1201) * (FORMS - 0.01f));
                what = what * 16 + form;
                if (p.what[r * cols + c] != what) {
                    p.what[r * cols + c] = what;
                    anew = true;
                }
            }
        }
        float grown = tall(kind, f.growth) / TALL[kind][stage];
        if (!anew && Math.abs(grown - p.grown) < (level == NEAR ? 0.004f : 0.03f)) {
            return;
        }
        int work = level == MID ? 3 : level == FAR ? 1 : 0;
        if (work > left || !ready(p)) {
            // Its turn comes in a frame or two; until then it is shown as it was.
            p.stale = true;
            return;
        }
        left -= work;
        p.stale = false;
        p.grown = grown;
        p.level = level;
        long began = System.nanoTime();
        if (level == NEAR) {
            patches(f, p, rows, cols);
        } else {
            whole(f, p, rows, cols);
        }
        spent += System.nanoTime() - began;
    }

    /** How long a frame may be kept waiting for this, and how long it has been, in nanoseconds: only of the work done here. */
    private static final long LONGEST = 2_000_000L;
    private long spent;

    /** Whether there is everything a field is made of; makes what is missing, as far as there is time. */
    private boolean ready(Plot p) {
        for (int what : p.what) {
            if (level == NEAR ? meshes.containsKey(what) : patches.containsKey(what * 4 + level)) {
                continue;
            }
            if (spent > LONGEST) {
                return false;
            }
            long began = System.nanoTime();
            if (level == NEAR) {
                meshes.put(what, patch(what, NEAR).mesh());
            } else {
                patch(what, level);
            }
            spent += System.nanoTime() - began;
        }
        return spent <= 2 * LONGEST;
    }

    private static float tall(int kind, float growth) {
        float t = Math.max(0f, Math.min(Crops.STAGES - 1f, growth * Crops.STAGES - 0.5f));
        int k = Math.min(Crops.STAGES - 2, (int) t);
        return TALL[kind][k] + (TALL[kind][k + 1] - TALL[kind][k]) * (t - k);
    }

    private static boolean grows(int what) {
        return what >> 4 < STUBBLE;
    }

    /** Where a patch lies: {x, z} from the middle of the field, its height, and how the ground rises along x and z. */
    private float[] lie(Settlement.Field f, int r, int c, int rows, int cols) {
        float ca = (float) Math.cos(f.angle), sa = (float) Math.sin(f.angle), lx = -f.halfWidth + (c + 0.5f) * (2f * f.halfWidth / cols), lz = -f.halfDepth + (r + 0.5f) * (2f * f.halfDepth / rows);
        float x = ca * lx - sa * lz, z = sa * lx + ca * lz, wx = f.x + x, wz = f.z + z;
        return new float[]{x, z, map.elevationAt(wx, wz), (map.elevationAt(wx + 0.8f, wz) - map.elevationAt(wx - 0.8f, wz)) / 1.6f, (map.elevationAt(wx, wz + 0.8f) - map.elevationAt(wx, wz - 0.8f)) / 1.6f};
    }

    private void patches(Settlement.Field f, Plot p, int rows, int cols) {
        if (p.whole != null) {
            p.whole.removeFromParent();
        }
        if (p.cells == null) {
            p.cells = new Geometry[rows * cols];
        }
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                int i = r * cols + c, what = p.what[i];
                Geometry g = p.cells[i];
                if (g == null) {
                    g = p.cells[i] = BridgeMesh.unpicked("crop", stuff);
                    float[] at = lie(f, r, c, rows, cols);
                    g.setLocalTranslation(at[0], at[2], at[1]);
                    // Leaning with the slope, and turned about half the time.
                    Vector3f up = new Vector3f(-at[3], 1f, -at[4]).normalizeLocal(), along = new Vector3f((float) Math.cos(f.angle), 0f, (float) Math.sin(f.angle));
                    along.subtractLocal(up.mult(along.dot(up))).normalizeLocal();
                    Vector3f aside = along.cross(up);
                    Quaternion q = new Quaternion();
                    q.fromAxes(along, up, aside);
                    if (Churchyards.hash(r, c + f.variant, 1202) < 0.5f) {
                        q.multLocal(new Quaternion().fromAngleAxis((float) Math.PI, Vector3f.UNIT_Y));
                    }
                    g.setLocalRotation(q);
                }
                if (g.getParent() == null) {
                    p.node.attachChild(g);
                }
                Mesh m = meshes.computeIfAbsent(what, k -> patch(k, NEAR).mesh());
                if (g.getMesh() != m) {
                    g.setMesh(m);
                }
                g.setLocalScale(2f * f.halfWidth / cols / SIDE, grows(what) ? p.grown : 1f, 2f * f.halfDepth / rows / SIDE);
            }
        }
    }

    private void whole(Settlement.Field f, Plot p, int rows, int cols) {
        if (p.cells != null) {
            for (Geometry g : p.cells) {
                if (g != null) {
                    g.removeFromParent();
                }
            }
        }
        Carpentry c = bench.empty();
        for (int r = 0; r < rows; r++) {
            for (int k = 0; k < cols; k++) {
                int what = p.what[r * cols + k];
                c.lay(patch(what, level), f.angle, 2f * f.halfWidth / cols / SIDE, grows(what) ? p.grown : 1f, 2f * f.halfDepth / rows / SIDE, lie(f, r, k, rows, cols), BENDS);
            }
        }
        if (p.whole == null) {
            p.whole = BridgeMesh.unpicked("crops", stuff);
        }
        p.whole.setMesh(c.mesh());
        p.whole.updateModelBound();
        if (p.whole.getParent() == null) {
            p.node.attachChild(p.whole);
        }
        made++;
    }

    private Carpentry patch(int what, int level) {
        return patches.computeIfAbsent(what * 4 + level, k -> make(what >> 4, what & 15, level));
    }

    /** For tests too: one patch of what grows, in one of its forms, for one of the distances. */
    static Carpentry make(int what, int form, int level) {
        Carpentry c = new Carpentry();
        if (what == RIDGES) {
            ridges(c, form, level, true);
        } else if (what >= STUBBLE) {
            earth(c, form, level);
            stubble(c, form, level);
            if (what == STOOK) {
                stook(c, form, level);
            }
        } else if (what >> 3 == 0) {
            earth(c, form, level);
            corn(c, what & 7, form, level);
        } else if (what >> 3 == 1) {
            ridges(c, form, level, false);
            beds(c, what & 7, form, level);
        } else {
            earth(c, form, level);
            flax(c, what & 7, form, level);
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

    private static int mix(int a, int b, float t) {
        int out = 0;
        for (int k = 16; k >= 0; k -= 8) {
            int x = a >> k & 255, y = b >> k & 255;
            out |= Math.round(x + (y - x) * t) << k;
        }
        return out;
    }

    /** A strip of a plant from one point to another, broad as told at either end, dark below and lit above. */
    static void strip(Carpentry c, float x0, float y0, float z0, float x1, float y1, float z1, float a, float w0, float w1, float[] low, float[] high, float own) {
        float px = cos(a), pz = sin(a), nx = -pz * 0.45f, nz = px * 0.45f, ny = 0.80f;
        float[][] q = {{x0 - px * w0, y0, z0 - pz * w0, -1f}, {x0 + px * w0, y0, z0 + pz * w0, 1f}, {x1 + px * w1, y1, z1 + pz * w1, 1f}, {x1 - px * w1, y1, z1 - pz * w1, -1f}};
        for (int i : w1 > 0f ? FAN : TIP) {
            float[] o = q[i];
            c.corner(o[0], o[1], o[2], nx + px * 0.25f * o[3], ny, nz + pz * 0.25f * o[3], 0.1f, 0.35f * o[3], Carpentry.CAP + own, BENDS + Math.max(0f, o[1]), i < 2 ? low : high, 0f);
        }
    }

    private static final int[] FAN = {0, 1, 2, 0, 2, 3}, TIP = {0, 1, 2};

    /** A narrow leaf: up from where it grows, out, and its tip hanging over. */
    static void blade(Carpentry c, float x, float y, float z, float a, float len, float up, float droop, float wide, int parts, float[] low, float[] high, float own) {
        float dx = cos(a), dz = sin(a), bx = x, by = y, bz = z, was = wide * 0.6f;
        for (int k = 1; k <= parts; k++) {
            float t = k / (float) parts, nx = x + dx * len * t, ny = y + up * t - droop * t * t, nz = z + dz * len * t, now = k == parts ? 0f : wide * (1f - 0.35f * t);
            strip(c, bx, by, bz, nx, ny, nz, a + 1.5708f, was, now, k == 1 ? low : high, high, own);
            bx = nx;
            by = ny;
            bz = nz;
            was = now;
        }
    }

    /** What is seen between the stalks: the thick of the crop, dark and uneven; from afar with sides down to the ground. */
    private static void thick(Carpentry c, float high, float in, int rgb, float shade, int salt, float uneven, boolean sides) {
        int n = 4;
        float half = SIDE / 2f - in;
        for (int i = 0; i < n; i++) {
            for (int k = 0; k < n; k++) {
                for (int[] t : new int[][]{{0, 0}, {1, 0}, {1, 1}, {0, 0}, {1, 1}, {0, 1}}) {
                    int p = i + t[0], q = k + t[1];
                    // The same at its edges whichever patch lies beside it.
                    boolean edge = p % n == 0 || q % n == 0;
                    float h = edge ? 0.5f : hash(p, q, salt), y = high * (1f + uneven * (h - 0.5f));
                    c.corner(-half + 2f * half * p / n, y, -half + 2f * half * q / n, 0.3f * (h - 0.5f), 0.95f, 0.3f * (hash(q, p, salt) - 0.5f), 0f, 0f, Carpentry.CAP + 0.3f, BENDS + y, Carpentry.dye(rgb, shade * (0.80f + 0.4f * hash(p % n, q % n, salt + 1))), 0f);
                }
            }
        }
        for (int w = 0; w < (sides ? 4 : 0); w++) {
            float nx = w == 0 ? 1f : w == 1 ? -1f : 0f, nz = w == 2 ? 1f : w == 3 ? -1f : 0f;
            float[][] q = {{-1f, 0f}, {1f, 0f}, {1f, high}, {-1f, high}};
            for (int i : FAN) {
                c.corner(nx * half + nz * half * q[i][0], q[i][1], nz * half + nx * half * q[i][0], nx * 0.5f, 0.75f, nz * 0.5f, 0f, 0f, Carpentry.CAP + 0.3f, BENDS + q[i][1], Carpentry.dye(rgb, shade * (q[i][1] > 0f ? 0.9f : 0.5f)), 0f);
            }
        }
    }

    /** Stalks close together along the sides of a patch, for the field to end in them and not in a wall. */
    private static void hem(Carpentry c, float high, int rgb, int level, int salt) {
        int n = level == NEAR ? 46 : level == MID ? 20 : 0;
        float wide = level == NEAR ? 0.0135f : 0.036f;
        for (int w = 0; w < 4; w++) {
            for (int k = 0; k < n; k++) {
                float h = hash(k, w, salt), g = hash(k, w + 5f, salt), u = -SIDE / 2f + SIDE * (k + g) / n, in = SIDE / 2f - 0.02f - 0.13f * h * h, tall = high * (0.66f + 0.34f * g), lean = 0.08f * (h - 0.5f);
                float x = w < 2 ? u : w == 2 ? in : -in, z = w >= 2 ? u : w == 0 ? in : -in;
                strip(c, x, 0f, z, x + lean, tall, z + lean * (g - 0.5f), level == NEAR ? h * 6.28f : -0.785f + 0.8f * (h - 0.5f), wide, wide * 0.55f, Carpentry.dye(rgb, 0.40f + 0.12f * h), Carpentry.dye(rgb, 0.78f + 0.28f * g), h * 0.98f);
            }
        }
    }

    /** Tilled earth, a little over the grass and its edges let into it. */
    private static void earth(Carpentry c, int form, int level) {
        int n = level == NEAR ? 9 : level == MID ? 4 : 1, salt = 1290 + form;
        for (int i = 0; i < n; i++) {
            for (int k = 0; k < n; k++) {
                for (int[] t : new int[][]{{0, 0}, {1, 0}, {1, 1}, {0, 0}, {1, 1}, {0, 1}}) {
                    int p = i + t[0], q = k + t[1];
                    boolean edge = p % n == 0 || q % n == 0;
                    float h = edge ? 0.5f : hash(p, q, salt);
                    c.corner(-SIDE / 2f + SIDE * p / n, 0.05f + 0.07f * (h - 0.5f), -SIDE / 2f + SIDE * q / n, 0.14f * (h - 0.5f), 0.97f, 0.14f * (hash(q, p, salt) - 0.5f), SIDE * p / n, SIDE * q / n * 0.3f, Carpentry.SOIL + 0.2f + 0.1f * form, 9f, Carpentry.dye(0xB09A7C, 0.74f + 0.24f * h), 0f);
                }
            }
        }
    }

    private static final int GREEN = 0x9EAC80, GOLD = 0xDEC896, EARGREEN = 0xB4BE8C, EARGOLD = 0xEED9A6;

    private static void corn(Carpentry c, int stage, int form, int level) {
        float high = TALL[0][stage], ripe = Math.max(0f, (stage - 2) / 2f);
        int stalk = mix(GREEN, GOLD, ripe), leaf = mix(0xA6B688, 0xD0BE98, ripe), ear = mix(EARGREEN, EARGOLD, ripe);
        int salt = 1210 + form;
        if (stage > 0) {
            thick(c, high * (level == FAR ? stage >= 3 ? 0.92f : 0.85f : level == MID ? 0.74f : stage >= 3 ? 0.55f : 0.42f), 0.02f, level == FAR ? mix(stalk, ear, stage >= 3 ? 0.6f : 0f) : stalk, level == FAR ? 0.78f : level == MID ? 0.70f : 0.50f, salt + 40, level == FAR ? 0.14f : 0.25f, level == FAR);
            hem(c, high * (stage >= 3 ? 0.97f : 0.90f), stalk, level, salt + 50);
        }
        // Drilled in rows across the patch.
        int rows = level == NEAR ? 9 : level == MID ? 7 : 4, n = level == NEAR ? 14 : level == MID ? 8 : 5;
        float wide = level == NEAR ? 0.0115f : level == MID ? 0.030f : 0.11f;
        for (int r = 0; r < rows; r++) {
            for (int k = 0; k < n; k++) {
                int i = r * n + k;
                float h = hash(i, 1f, salt), g = hash(i, 2f, salt), e = hash(i, 3f, salt), own = e * 0.98f, a = h * 6.28f;
                float x = -SIDE / 2f + SIDE * (k + 0.15f + 0.7f * g) / n, z = -SIDE / 2f + SIDE * (r + 0.5f + 0.5f * (e - 0.5f)) / rows, tall = high * (0.86f + 0.22f * h), lean = 0.10f * (g - 0.5f) * high + (stage == 4 ? 0.07f : 0f), leanz = 0.08f * (e - 0.5f) * high;
                float shade = 0.84f + 0.30f * g;
                float[] low = Carpentry.dye(stalk, 0.42f * shade), mid = Carpentry.dye(stalk, 0.88f * shade), top = Carpentry.dye(stalk, 1.04f * shade), blade = Carpentry.dye(leaf, 1.02f * shade);
                if (level == FAR) {
                    float[] head = Carpentry.dye(stage >= 3 ? ear : leaf, 1.05f * shade);
                    strip(c, x, stage == 0 ? 0f : tall * 0.55f, z, x + lean, tall, z + leanz, -0.785f, wide * (stage == 0 ? 0.6f : 1f), stage >= 3 ? wide * 0.55f : 0f, mid, head, own);
                    continue;
                }
                if (stage < 2) {
                    // Blades only, in tufts.
                    int m = level == NEAR ? 4 : 2;
                    for (int q = 0; q < m; q++) {
                        float b = a + q * 2.4f;
                        blade(c, x, 0f, z, b, high * (0.22f + 0.25f * hash(i, q + 5f, salt)), high * (0.95f + 0.2f * h), high * (0.10f + 0.25f * hash(i, q + 9f, salt)), wide * 1.5f, level == NEAR ? 3 : 2, low, blade, own);
                    }
                    continue;
                }
                float kx = x + lean * 0.35f, kz = z + leanz * 0.35f, ky = tall * 0.52f, tx = x + lean, tz = z + leanz;
                if (level == NEAR) {
                    strip(c, x, 0f, z, kx, ky, kz, a, wide, wide * 0.9f, low, mid, own);
                    strip(c, kx, ky, kz, tx, tall, tz, a, wide * 0.9f, wide * 0.7f, mid, top, own);
                } else {
                    strip(c, kx, ky * 0.8f, kz, tx, tall, tz, -0.785f + 0.8f * (h - 0.5f), wide * 0.8f, wide * 0.6f, low, top, own);
                }
                for (int q = 0; q < (level == NEAR ? 2 : 1); q++) {
                    float t = 0.42f + 0.26f * q, b = a + q * 2.6f + 0.8f;
                    blade(c, x + lean * t, tall * t, z + leanz * t, b, high * 0.17f, high * 0.20f, high * (ripe > 0.5f ? 0.34f : 0.14f), wide * 1.25f, 2, mid, blade, own);
                }
                if (stage >= 3) {
                    ear(c, tx, tall, tz, hash(i, 4f, salt), stage == 4, level, ear, shade, own);
                }
            }
        }
        for (int i = 0; i < 3 && stage >= 2 && level < FAR; i++) {
            // Poppies and cornflowers in among it.
            float h = hash(i, 7f, salt), x = (hash(i, 5f, salt) - 0.5f) * SIDE * 0.9f, z = (hash(i, 6f, salt) - 0.5f) * SIDE * 0.9f, y = high * (0.92f + 0.14f * h);
            flower(c, x, y, z, 0.050f, i == 1 ? 0x8CA4EC : 0xE0705C, 0x3A2E2C, level, h * 0.98f);
            strip(c, x, y * 0.5f, z, x, y, z, h * 6f, 0.008f, 0.006f, Carpentry.dye(GREEN, 0.6f), Carpentry.dye(GREEN, 0.9f), 0.4f);
        }
    }

    /** A full ear: plump in the middle, bristling, and hanging over once it is ripe. */
    private static void ear(Carpentry c, float x, float y, float z, float h, boolean nods, int level, int rgb, float shade, float own) {
        // All of them nod about the same way: with the wind that mostly blows.
        float a = -0.785f + 1.9f * (h - 0.5f), out = nods ? 0.70f + 0.25f * h : 0.25f, rise = nods ? 0.25f - 0.75f * h : 0.95f, l = (float) Math.hypot(out, rise), len = level == NEAR ? 0.20f : 0.24f, fat = level == NEAR ? 0.026f : 0.040f;
        float dx = cos(a) * out / l, dy = rise / l, dz = sin(a) * out / l, mx = x + dx * len * 0.45f, my = y + dy * len * 0.45f, mz = z + dz * len * 0.45f, tx = x + dx * len, ty = y + dy * len, tz = z + dz * len;
        float[] dim = Carpentry.dye(rgb, 0.80f * shade), lit = Carpentry.dye(rgb, 1.12f * shade);
        if (level == MID) {
            float w = -0.785f + 0.6f * (h - 0.5f);
            strip(c, x, y, z, mx, my, mz, w, fat * 0.5f, fat, dim, lit, own);
            strip(c, mx, my, mz, tx, ty, tz, w, fat, fat * 0.3f, lit, lit, own);
            return;
        }
        // Three sides to it.
        float px = -sin(a), pz = cos(a), qx = dy * pz, qy = dz * px - dx * pz, qz = -dy * px;
        for (int e = 0; e < 3; e++) {
            float b = e * 2.094f, b1 = b + 2.094f, u0 = cos(b) * fat, w0 = sin(b) * fat, u1 = cos(b1) * fat, w1 = sin(b1) * fat, um = cos(b + 1.047f), wm = sin(b + 1.047f);
            float nx = px * um + qx * wm, ny = Math.abs(qy * wm) * 0.6f + 0.55f, nz = pz * um + qz * wm;
            float[][] q = {{x, y, z}, {mx + px * u0 + qx * w0, my + qy * w0, mz + pz * u0 + qz * w0}, {mx + px * u1 + qx * w1, my + qy * w1, mz + pz * u1 + qz * w1}, {tx, ty, tz}};
            for (int i : new int[]{0, 1, 2, 1, 3, 2}) {
                c.corner(q[i][0], q[i][1], q[i][2], nx, ny, nz, 0.1f, i == 1 ? -0.4f : 0.3f, Carpentry.CAP + own, BENDS + q[i][1], i == 0 ? dim : i == 1 ? lit : Carpentry.dye(rgb, 0.96f * shade), 0f);
            }
            float[] beard = Carpentry.dye(rgb, 1.20f * shade);
            strip(c, mx, my, mz, tx + (px * um + qx * wm) * 0.06f + dx * 0.10f, ty + qy * wm * 0.06f + dy * 0.10f, tz + (pz * um + qz * wm) * 0.06f + dz * 0.10f, a + 1.57f, 0.0055f, 0f, lit, beard, own);
        }
    }

    static void flower(Carpentry c, float x, float y, float z, float size, int rgb, int eye, int level, float own) {
        int petals = level == NEAR ? 5 : 3;
        for (int k = 0; k < petals; k++) {
            float a = k * 6.2832f / petals + own * 6f, b = a + 6.2832f / petals * 0.92f, m = (a + b) / 2f, out = level == NEAR ? size : size * 1.5f;
            float[] inner = Carpentry.dye(rgb, 0.80f), outer = Carpentry.dye(rgb, k % 2 == 0 ? 1.10f : 1f);
            float[][] q = {{x, y, z}, {x + cos(a) * out, y + size * 0.45f, z + sin(a) * out}, {x + cos(m) * out * 1.15f, y + size * 0.50f, z + sin(m) * out * 1.15f}, {x + cos(b) * out, y + size * 0.45f, z + sin(b) * out}};
            for (int i : FAN) {
                c.corner(q[i][0], q[i][1], q[i][2], cos(m) * -0.35f, 0.90f, sin(m) * -0.35f, 0.1f, 0.1f, Carpentry.CAP + 0.4f, BENDS + q[i][1], i == 0 ? inner : outer, 0f);
            }
        }
        if (level == NEAR) {
            float[] dark = Carpentry.dye(eye, 1f);
            for (int k = 0; k < 3; k++) {
                float a = k * 2.094f, b = a + 2.094f;
                for (float[] o : new float[][]{{0f, 0.35f}, {a, 0.22f}, {b, 0.22f}}) {
                    float w = o[1] == 0.35f ? 0f : size * 0.24f;
                    c.corner(x + cos(o[0]) * w, y + size * o[1] + 0.008f, z + sin(o[0]) * w, 0f, 1f, 0f, 0.1f, 0.1f, Carpentry.CAP + 0.4f, BENDS + y, dark, 0f);
                }
            }
        }
    }

    private static void flax(Carpentry c, int stage, int form, int level) {
        float high = TALL[2][stage];
        boolean done = stage == 4;
        int stem = done ? 0xC8B894 : 0x9CB092, leaf = done ? 0xD0C4A0 : 0xA4BC9C, top = stage == 3 ? 0x9CB4F4 : done ? 0xB8986C : 0xB0CC98, salt = 1230 + form;
        if (stage > 0) {
            thick(c, high * (level == FAR ? 0.88f : level == MID ? 0.74f : 0.50f), 0.02f, level == FAR ? mix(stem, top, 0.55f) : stem, level == FAR ? 0.80f : level == MID ? 0.70f : 0.50f, salt + 40, 0.2f, level == FAR);
            hem(c, high * 0.95f, stem, level, salt + 50);
        }
        int rows = level == NEAR ? 10 : level == MID ? 7 : 4, n = level == NEAR ? 13 : level == MID ? 8 : 5;
        float wide = level == NEAR ? 0.0095f : level == MID ? 0.026f : 0.10f;
        for (int r = 0; r < rows; r++) {
            for (int k = 0; k < n; k++) {
                int i = r * n + k;
                float h = hash(i, 1f, salt), g = hash(i, 2f, salt), e = hash(i, 3f, salt), own = e * 0.98f, a = h * 6.28f, shade = 0.86f + 0.28f * g;
                float x = -SIDE / 2f + SIDE * (k + 0.1f + 0.8f * g) / n, z = -SIDE / 2f + SIDE * (r + 0.1f + 0.8f * e) / rows, tall = high * (0.84f + 0.26f * h), tx = x + 0.10f * (g - 0.5f) * high, tz = z + 0.10f * (e - 0.5f) * high;
                float[] low = Carpentry.dye(stem, 0.45f * shade), lit = Carpentry.dye(stem, 1.02f * shade), green = Carpentry.dye(leaf, 1.04f * shade);
                if (level == FAR) {
                    strip(c, x, stage == 0 ? 0f : tall * 0.5f, z, tx, tall, tz, -0.785f, wide * 0.6f, wide * 0.7f, lit, Carpentry.dye(stage >= 2 ? top : leaf, 1.05f * shade), own);
                    continue;
                }
                strip(c, x, 0f, z, tx, tall, tz, level == NEAR ? a : -0.785f + 0.8f * (h - 0.5f), wide, wide * 0.7f, low, lit, own);
                for (int q = 0; q < (level == NEAR ? 6 : 2); q++) {
                    float t = level == NEAR ? 0.16f + 0.13f * q : 0.45f + 0.3f * q, b = q * 2.4f + a, lx = x + (tx - x) * t, lz = z + (tz - z) * t;
                    strip(c, lx, tall * t, lz, lx + 0.065f * cos(b), tall * t + 0.10f, lz + 0.065f * sin(b), b + 1.57f, wide * 1.2f, 0f, lit, green, own);
                }
                int heads = level == NEAR ? 3 : 1;
                for (int q = 0; q < heads && stage >= 2; q++) {
                    float b = q * 2.094f + g * 6.28f, hx = heads > 1 ? tx + 0.075f * cos(b) : tx, hz = heads > 1 ? tz + 0.075f * sin(b) : tz, hy = tall + 0.03f + 0.035f * q;
                    if (heads > 1) {
                        strip(c, tx, tall - 0.06f, tz, hx, hy, hz, b + 1.57f, 0.006f, 0.005f, lit, lit, own);
                    }
                    if (stage == 3 && hash(i, q + 4f, salt) < (level == NEAR ? 0.75f : 0.9f)) {
                        flower(c, hx, hy, hz, 0.040f, h < 0.5f ? 0x9CB4F4 : 0xB0C4F8, 0xF0E8B0, level, own);
                    } else {
                        // Buds, and the round bolls after.
                        float w = (done ? 0.026f : 0.016f) * (level == NEAR ? 1f : 1.7f);
                        float[] boll = Carpentry.dye(done ? 0xC4A274 : 0xB4D09C, shade);
                        strip(c, hx, hy - w, hz, hx, hy, hz, -0.785f, w * 0.4f, w, boll, boll, own);
                        strip(c, hx, hy, hz, hx, hy + w * 1.2f, hz, -0.785f, w, w * 0.3f, boll, boll, own);
                    }
                }
            }
        }
    }

    /** Three ridges to a patch with furrows between. Once they are cleared only torn leaves lie about. */
    private static void ridges(Carpentry c, int form, int level, boolean cleared) {
        int along = level == FAR ? 1 : level == MID ? 3 : 7, across = level == FAR ? 2 : 4, salt = 1250 + form;
        for (int r = 0; r < 3; r++) {
            for (int k = 0; k < along; k++) {
                for (int q = 0; q < across; q++) {
                    for (int[] t : new int[][]{{0, 0}, {1, 0}, {1, 1}, {0, 0}, {1, 1}, {0, 1}}) {
                        float u = (q + t[1]) / (float) across, v = (k + t[0]) / (float) along, hump = sin(Math.PI * u), h = (k + t[0]) % along == 0 ? 0.5f : hash(k + t[0] + 9 * r, q + t[1], salt);
                        float y = 0.02f + hump * (0.13f + 0.07f * h), slope = cos(Math.PI * u) * 0.7f;
                        c.corner(-SIDE / 2f + SIDE * v, y, -SIDE / 2f + SIDE * (r + u) / 3f, 0.25f * (h - 0.5f), 0.9f, -slope, v * SIDE, u * 0.6f, Carpentry.SOIL + 0.2f + 0.1f * form, 9f, Carpentry.dye(0xA48C6C, 0.62f + 0.34f * hump), 0f);
                    }
                }
            }
        }
        for (int i = 0; i < (level == NEAR ? 26 : 0); i++) {
            float h = hash(i, 1f, salt), x = (hash(i, 2f, salt) - 0.5f) * SIDE, z = (hash(i, 3f, salt) - 0.5f) * SIDE, rad = 0.022f + 0.035f * h * h;
            c.crag(x, 0.11f, z, 1f, 0f, rad, rad * 0.7f, rad, h, Carpentry.dye(0xA89070, 0.66f + 0.3f * h), false);
        }
        for (int i = 0; i < 9 && cleared && level < FAR; i++) {
            float h = hash(i, 4f, salt), a = h * 31f;
            c.leaf((hash(i, 5f, salt) - 0.5f) * SIDE * 0.8f, 0.16f, (hash(i, 6f, salt) - 0.5f) * SIDE * 0.8f, cos(a), sin(a), 0.20f + 0.12f * h, 0.055f, 0.05f, 0.05f, h * 0.98f, Carpentry.dye(h < 0.6f ? 0xC8B874 : 0x9CAA64, 0.9f));
        }
    }

    /** Turnips, or cabbages in the second half of the forms. */
    private static void beds(Carpentry c, int stage, int form, int level) {
        float size = TALL[1][stage];
        boolean cabbage = form >= FORMS;
        int salt = 1260 + form;
        for (int r = 0; r < 3; r++) {
            for (int k = 0; k < 3; k++) {
                int i = r * 3 + k;
                float h = hash(i, 1f, salt), g = hash(i, 2f, salt), x = -SIDE / 2f + SIDE * (k + 0.5f + 0.25f * (h - 0.5f)) / 3f, z = -SIDE / 2f + SIDE * (r + 0.5f + 0.12f * (g - 0.5f)) / 3f, y = 0.17f, k1 = 0.86f + 0.24f * g;
                int green = cabbage ? mix(0x98B07E, 0x8CAC90, h) : mix(0x9CB486, 0x8EA67C, h);
                if (level == FAR) {
                    // A tuft is enough: eight sides of it to a point.
                    float rad = Math.min(0.30f, size * 0.55f) * k1, up = size * (cabbage ? 0.45f : 0.70f) * k1;
                    for (int q = 0; q < 6; q++) {
                        float a = q * 1.0472f, b = a + 1.0472f;
                        for (float[] o : new float[][]{{0f, 0f}, {a, 1f}, {b, 1f}}) {
                            c.corner(x + cos(o[0]) * rad * o[1], y + up * (1f - 0.55f * o[1]), z + sin(o[0]) * rad * o[1], cos(a + 0.5f) * 0.45f, 0.85f, sin(a + 0.5f) * 0.45f, 0.1f, 0.1f, Carpentry.CAP + 0.4f, BENDS, Carpentry.dye(green, o[1] > 0f ? 0.72f + 0.2f * (q & 1) : 1.1f), 0f);
                        }
                    }
                    continue;
                }
                int leaves = (cabbage ? 6 : 5) + stage - (level == MID ? 2 : 0), parts = level == NEAR ? 4 : 2;
                for (int q = 0; q < leaves; q++) {
                    float a = q * 2.4f + h * 6f, e = hash(q, i, salt + 1), inner = q / (float) leaves, len = size * (cabbage ? 0.62f - 0.22f * inner : 0.58f) * (0.85f + 0.3f * e) * k1;
                    float up = size * (cabbage ? 0.30f + 0.45f * inner : 0.55f + 0.65f * inner) * k1, droop = up * (cabbage ? 0.55f - 0.35f * inner : 0.62f - 0.25f * inner), wide = size * (cabbage ? 0.25f : 0.125f) * k1 * (level == MID ? 1.2f : 1f);
                    broad(c, x, y, z, a, len, up, droop, wide, parts, green, 0.84f + 0.30f * e, e * 0.98f, cabbage);
                }
                if (cabbage && stage >= 2) {
                    // The head, its leaves closed over one another.
                    float rad = size * 0.24f * k1, mid = y + rad * 0.95f;
                    c.turned(x, y, z, new float[]{rad * 0.5f, rad * 0.97f, rad * 0.92f, rad * 0.50f, 0.001f}, new float[]{0f, rad * 0.6f, rad * 1.2f, rad * 1.72f, rad * 1.88f}, level == NEAR ? 10 : 6, Carpentry.CAP + 0.4f, Carpentry.dye(mix(0xC4D8A4, 0xD4E0B4, g), 0.98f), 0.02f);
                    for (int q = 0; q < 4 && level == NEAR; q++) {
                        broad(c, x, mid - rad * 0.9f, z, q * 1.57f + g * 5f, rad * 1.05f, rad * 2.0f, rad * 0.55f, rad * 0.75f, 4, 0xBCD09C, 0.95f + 0.06f * q, 0.2f * q, true);
                    }
                } else if (!cabbage && stage >= 3) {
                    // The root shouldering out of the ground: white below, purple above.
                    float rad = 0.085f + 0.016f * stage * k1;
                    c.turned(x, y - 0.07f, z, new float[]{rad * 0.85f, rad}, new float[]{0f, 0.06f}, level == NEAR ? 10 : 6, Carpentry.CAP + 0.4f, Carpentry.dye(0xEEE4D2, 1f), 0f);
                    c.turned(x, y - 0.07f, z, new float[]{rad, rad * 0.90f, rad * 0.50f, 0.001f}, new float[]{0.06f, 0.11f, 0.155f, 0.165f}, level == NEAR ? 10 : 6, Carpentry.CAP + 0.4f, Carpentry.dye(0xC08AAA, 1f), 0f);
                }
            }
        }
    }

    /** A broad leaf, ribbed: out from the crown and arching over. Cut out of its strip by the shader. */
    private static void broad(Carpentry c, float x, float y, float z, float a, float len, float up, float droop, float wide, int parts, int rgb, float shade, float own, boolean cupped) {
        float dx = cos(a), dz = sin(a);
        float[] low = Carpentry.dye(rgb, 0.62f * shade), high = Carpentry.dye(rgb, 1.08f * shade);
        for (int k = 0; k < parts; k++) {
            float[] t = {k / (float) parts, k / (float) parts, (k + 1f) / parts, (k + 1f) / parts}, side = {-1f, 1f, 1f, -1f};
            for (int i : FAN) {
                float u = t[i], rise = up * (float) Math.sqrt(u) * 1.15f - droop * u * u, slope = (up * 0.6f - 2f * droop * u) / Math.max(0.05f, len), l = (float) Math.sqrt(1f + slope * slope), s = side[i] * wide;
                float h = y + rise + Math.abs(s) * (cupped ? 0.45f : 0.25f);
                c.corner(x + dx * len * u - dz * s, h, z + dz * len * u + dx * s, -dx * slope / l * 0.6f + dz * side[i] * 0.30f, 0.85f, -dz * slope / l * 0.6f - dx * side[i] * 0.30f, u, side[i], Carpentry.LEAF + own, BENDS + 0.5f * (h - y), u < 0.3f ? low : high, 0f);
            }
        }
    }

    private static void stubble(Carpentry c, int form, int level) {
        int rows = level == NEAR ? 9 : level == MID ? 6 : 4, n = level == NEAR ? 15 : level == MID ? 8 : 4, salt = 1270 + form;
        float wide = level == NEAR ? 0.014f : level == MID ? 0.034f : 0.09f;
        for (int r = 0; r < rows; r++) {
            for (int k = 0; k < n; k++) {
                float h = hash(r * n + k, 1f, salt), g = hash(r * n + k, 2f, salt), x = -SIDE / 2f + SIDE * (k + 0.1f + 0.8f * g) / n, z = -SIDE / 2f + SIDE * (r + 0.5f + 0.35f * (h - 0.5f)) / rows, a = h * 23f;
                float[] low = Carpentry.dye(0xD0B47C, 0.52f), top = Carpentry.dye(0xEAD4A0, 0.84f + 0.28f * g);
                for (int e = 0; e < (level == NEAR ? 2 : 1); e++) {
                    strip(c, x + 0.02f * e, 0f, z, x + 0.05f * (g - 0.5f) + 0.03f * e, 0.19f + 0.11f * h - 0.04f * e, z + 0.05f * (h - 0.5f), level == NEAR ? a + e * 1.5f : -0.785f + h - 0.5f, wide, wide * 0.85f, low, top, 0.4f);
                }
            }
        }
        for (int k = 0; k < (level == NEAR ? 46 : level == MID ? 14 : 0); k++) {
            // Straws dropped flat between.
            float h = hash(k, 3f, salt), x = (hash(k, 4f, salt) - 0.5f) * SIDE, z = (hash(k, 5f, salt) - 0.5f) * SIDE, a = h * 29f, l = 0.12f + 0.16f * h;
            float[] straw = Carpentry.dye(0xE8D4A0, 0.80f + 0.3f * h);
            strip(c, x - l * cos(a), 0.035f, z - l * sin(a), x + l * cos(a), 0.05f + 0.04f * h, z + l * sin(a), a + 1.57f, wide * 0.7f, wide * 0.5f, straw, straw, 0.4f);
        }
    }

    /** Sheaves bound at the waist, leant together to dry. */
    private static void stook(Carpentry c, int form, int level) {
        int sheaves = 5 + form % 2, salt = 1280 + form;
        float tall = 1.62f;
        for (int s = 0; s < sheaves; s++) {
            float a = s * 6.2832f / sheaves + form, co = cos(a), si = sin(a), fx = 0.44f * co, fz = 0.44f * si, hx = 0.10f * co, hz = 0.10f * si, wy = tall * 0.60f, wx = fx + (hx - fx) * 0.60f, wz = fz + (hz - fz) * 0.60f;
            // The body of it, straws and ears over that.
            c.log(fx, 0f, fz, wx, wy, wz, 0.185f, 0.098f, Carpentry.HAY, 0.3f, Carpentry.dye(0xDCC48C, 0.86f), 0f, 0f, 0f);
            c.log(wx, wy, wz, hx * 1.1f, tall * 0.96f, hz * 1.1f, 0.098f, 0.19f, Carpentry.HAY, 0.6f, Carpentry.dye(0xE8D098, 0.90f), 0f, 0f, 0f);
            c.log(wx - 0.01f * co, wy - 0.04f, wz, wx - 0.02f * co, wy + 0.04f, wz, 0.112f, 0.112f, Carpentry.ROPE, 0.4f, Carpentry.dye(0xC8A868, 0.85f), 0f, 0f, 0f);
            int n = level == NEAR ? 34 : level == MID ? 10 : 4;
            for (int k = 0; k < n; k++) {
                float h = hash(k, s, salt), b = k * 2.4f, q = 0.55f + 0.45f * hash(k, s + 9f, salt), w = level == NEAR ? 0.011f : level == MID ? 0.032f : 0.09f, own = h * 0.98f, shade = 0.86f + 0.28f * h;
                float ex = hx + 0.20f * q * cos(b), ez = hz + 0.20f * q * sin(b), ey = tall * (0.96f + 0.09f * h);
                float[] low = Carpentry.dye(0xD4B880, 0.66f * shade), mid = Carpentry.dye(0xE0C890, 0.98f * shade);
                if (level == NEAR) {
                    strip(c, fx + 0.20f * cos(b), 0f, fz + 0.20f * sin(b), wx + 0.10f * cos(b), wy, wz + 0.10f * sin(b), b + 1.57f, w, w, low, mid, own);
                }
                strip(c, wx + 0.10f * cos(b), wy, wz + 0.10f * sin(b), ex, ey, ez, b + 1.57f, w, w, mid, mid, own);
                if (level != FAR) {
                    ear(c, ex, ey, ez, hash(k, s + 5f, salt), h > 0.35f, level, EARGOLD, shade, own);
                }
            }
        }
        // Dry and bound it does not bend, nor does what it stands on.
        c.still(BENDS);
    }
}
