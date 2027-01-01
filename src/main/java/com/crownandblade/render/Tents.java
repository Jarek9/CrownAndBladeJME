package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Faction;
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
 * The tents of a camp, of cloth on poles to the measure of the men who sleep
 * in them: the lord's pavilion, the ridge tents of his men, the skins over a
 * pole that outlaws lie under, and the arms stacked by the fire. Where each
 * stands, and how far it is pitched, is in Camps.
 */
public final class Tents {

    private static final int LINEN = 0xE6DEC8, SEAM = 0xCDC2A6, POLE = 0xA8987C, HEMP = 0xC4B48E, GOLD = 0xD8B04C, INSIDE = 0x3A332A, IRON = 0x86817A, BRAID = 0xD8B860, FRESH = 0xDCCCA6;
    private static final int[] HIDES = {0xB09A7E, 0x94806A, 0xA08C74};
    /** A ridge tent: half its length, half its width, its height. */
    static final float HALF = 2.40f, WIDE = 1.95f, TALL = 3.35f;
    /** The pavilion: its radius, the height of its wall and of its point. */
    static final float ROUND = 2.55f, EAVES = 2.70f, POINT = 5.15f;
    /** Levels of snow that are told apart. */
    private static final int WHITES = 4;
    private static final int PARTS = 4, HEAP = 0, POLES = 1, CLOTH = 2, STAYS = 3;

    private static final class Tent {
        final Node node = new Node("tent");
        final Geometry[] parts = new Geometry[PARTS];
        Geometry pennon, shade;
        int white = -1;
    }

    private interface Dye {
        float[] at(int along, int down);
    }

    private final AssetManager assets;
    private final BattleMap map;
    private final Node node = new Node("tents");
    private final Material[] cloths = new Material[WHITES];
    private final Map<String, Mesh> meshes = new HashMap<>();
    private final Map<Camps.Thing, Tent> all = new IdentityHashMap<>();
    private float time;

    public Tents(AssetManager assets, BattleMap map) {
        this.assets = assets;
        this.map = map;
        for (int k = 0; k < WHITES; k++) {
            cloths[k] = BridgeMesh.timber(assets, false);
            cloths[k].setBoolean("Turning", true);
        }
    }

    public Node node() {
        return node;
    }

    /** For tests: tents standing, corners of the largest mesh. */
    public int[] counts() {
        int most = 0;
        for (Mesh m : meshes.values()) {
            most = Math.max(most, m.getVertexCount());
        }
        return new int[]{all.size(), most};
    }

    public void light(float time, ColorRGBA tint, float clouds, float mist, Wind air, float snow, float wet, float blaze) {
        for (int k = 0; k < WHITES; k++) {
            BridgeMesh.light(cloths[k], time, tint, clouds, mist, air, snow * k / (WHITES - 1f), wet, blaze);
        }
    }

    public void fires(Vector4f[] fires, int count) {
        for (Material m : cloths) {
            BridgeMesh.fires(m, fires, count);
        }
    }

    static boolean shows(int kind) {
        return kind <= Camps.ARMS;
    }

    void update(List<Camps.Camp> camps, Wind air, float seconds) {
        time += seconds;
        Map<Camps.Thing, Boolean> now = new IdentityHashMap<>();
        for (Camps.Camp c : camps) {
            for (Camps.Thing t : c.things) {
                if (shows(t.kind) && t.up > 0f) {
                    now.put(t, true);
                    show(c, t, air);
                }
            }
        }
        for (Iterator<Map.Entry<Camps.Thing, Tent>> i = all.entrySet().iterator(); i.hasNext(); ) {
            Map.Entry<Camps.Thing, Tent> e = i.next();
            if (!now.containsKey(e.getKey())) {
                e.getValue().node.removeFromParent();
                e.getValue().shade.removeFromParent();
                i.remove();
            }
        }
    }

    private static float smooth(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return t * t * (3f - 2f * t);
    }

    private static void put(Spatial s, boolean on) {
        s.setCullHint(on ? Spatial.CullHint.Inherit : Spatial.CullHint.Always);
    }

    private void show(Camps.Camp c, Camps.Thing t, Wind air) {
        Tent q = all.get(t);
        if (q == null) {
            q = new Tent();
            all.put(t, q);
            node.attachChild(q.node);
            Faction f = t.kind == Camps.SHELTER ? null : c.faction;
            for (int k = 0; k < PARTS; k++) {
                q.parts[k] = BridgeMesh.unpicked("tent", cloths[0]);
                q.parts[k].setMesh(mesh(t.kind, k, f));
                q.parts[k].updateModelBound();
                q.node.attachChild(q.parts[k]);
            }
            float g = map.groundAt(t.x, t.z);
            q.node.setLocalTranslation(t.x, g, t.z);
            // Its door to the fire.
            q.node.setLocalRotation(new Quaternion().fromAngleAxis((float) Math.atan2(-(c.z - t.z), c.x - t.x), Vector3f.UNIT_Y));
            if (t.kind == Camps.PAVILION) {
                q.pennon = BridgeMesh.unpicked("pennon", cloths[0]);
                q.pennon.setMesh(mesh(t.kind, PARTS, f));
                q.pennon.updateModelBound();
                q.node.attachChild(q.pennon);
                q.pennon.setLocalTranslation(0f, POINT + 0.98f, 0f);
            }
            Shade dark = new Shade(map);
            float size = t.kind == Camps.PAVILION ? ROUND : t.kind == Camps.TENT ? 1.8f : t.kind == Camps.SHELTER ? 2.1f : 0.6f;
            dark.under(t.x, t.z, size, size * 1.1f, t.kind == Camps.SHELTER ? 0.58f : 0.38f);
            q.shade = dark.done(assets);
            node.attachChild(q.shade);
        }
        int white = Math.round(t.snow * (WHITES - 1));
        if (white != q.white) {
            q.white = white;
            for (Geometry g : q.parts) {
                g.setMaterial(cloths[white]);
            }
        }
        boolean arms = t.kind == Camps.ARMS;
        // Thrown down in a heap; then the poles are raised, the cloth hauled up over them, and last the ropes drawn.
        float poles = arms ? 1f : smooth((t.up - 0.16f) / 0.22f), cloth = smooth((t.up - 0.36f) / 0.46f);
        put(q.parts[HEAP], !arms && t.up < 0.40f);
        put(q.parts[POLES], arms ? t.up > 0.4f : poles > 0f);
        q.parts[POLES].setLocalScale(1f, Math.max(0.05f, poles), 1f);
        put(q.parts[CLOTH], !arms && cloth > 0f);
        float high = 0.16f + 0.84f * cloth, slack = 1f + 0.10f * (1f - cloth);
        q.parts[CLOTH].setLocalScale(slack, high, slack);
        put(q.parts[STAYS], !arms && t.up > 0.88f);
        put(q.shade, t.up > 0.5f);
        if (q.pennon != null) {
            put(q.pennon, t.up >= 1f);
            float turn = (float) Math.atan2(-air.dirZ(), air.dirX()), sway = 0.16f * (float) Math.sin(time * 2.1f + t.x) + 0.07f * (float) Math.sin(time * 5.3f);
            q.pennon.setLocalRotation(q.node.getLocalRotation().inverse().mult(new Quaternion().fromAngleAxis(turn + sway, Vector3f.UNIT_Y)));
        }
    }

    private Mesh mesh(int kind, int part, Faction f) {
        return meshes.computeIfAbsent(kind + ":" + part + ":" + (f == null ? "-" : f.name()), k -> {
            Carpentry c = new Carpentry();
            if (kind == Camps.PAVILION) {
                pavilion(c, part, f);
            } else if (kind == Camps.TENT) {
                ridge(c, part, f);
            } else if (kind == Camps.SHELTER) {
                shelter(c, part);
            } else if (part == POLES) {
                arms(c, f);
            }
            if (c.corners() == 0) {
                // Nothing of this kind here.
                c.corner(0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, Carpentry.CLOTH, 9f, Carpentry.dye(LINEN, 1f), 0f);
                c.corner(0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, Carpentry.CLOTH, 9f, Carpentry.dye(LINEN, 1f), 0f);
                c.corner(0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, Carpentry.CLOTH, 9f, Carpentry.dye(LINEN, 1f), 0f);
            }
            return c.mesh();
        });
    }

    // ------------------------------------------------------------- the making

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

    /** A sheet over a net of points, smooth from one to the next, its right side away from (mx, my, mz). */
    private static void sheet(Carpentry c, float[][][] p, float mx, float my, float mz, float own, Dye dye) {
        int n = p.length, m = p[0].length;
        float[][][] nor = new float[n][m][];
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < m; j++) {
                float[] a = p[Math.max(0, i - 1)][j], b = p[Math.min(n - 1, i + 1)][j], d = p[i][Math.max(0, j - 1)], e = p[i][Math.min(m - 1, j + 1)], o = p[i][j];
                float ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2], vx = e[0] - d[0], vy = e[1] - d[1], vz = e[2] - d[2];
                float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx, l = Math.max(1e-6f, (float) Math.sqrt(nx * nx + ny * ny + nz * nz));
                l = nx * (o[0] - mx) + ny * (o[1] - my) + nz * (o[2] - mz) < 0f ? -l : l;
                nor[i][j] = v(nx / l, ny / l, nz / l);
            }
        }
        for (int i = 0; i + 1 < n; i++) {
            for (int j = 0; j + 1 < m; j++) {
                float[] rgb = dye.at(i, j);
                if (rgb == null) {
                    continue;
                }
                for (int[] t : new int[][]{{0, 0}, {1, 0}, {1, 1}, {0, 0}, {1, 1}, {0, 1}}) {
                    float[] o = p[i + t[0]][j + t[1]], h = nor[i + t[0]][j + t[1]];
                    c.corner(o[0], o[1], o[2], h[0], h[1], h[2], (i + t[0]) * 0.25f, (j + t[1]) * 0.25f, Carpentry.CLOTH + own, 9f, rgb, 0f);
                }
            }
        }
    }

    private static void rope(Carpentry c, float[] a, float[] b, float r, int rgb) {
        c.log(a[0], a[1], a[2], b[0], b[1], b[2], r, r, Carpentry.ROPE, 0.4f, Carpentry.dye(rgb, 1f), 0f, 0f, 0f);
    }

    private static void pole(Carpentry c, float[] a, float[] b, float r0, float r1) {
        c.log(a[0], a[1], a[2], b[0], b[1], b[2], r0, r1, Carpentry.PILE, 0.4f, Carpentry.dye(POLE, 1f), 0f, 0.003f, -99f);
    }

    /** A stay to a peg, with the wooden runner that draws it tight. */
    private static void stay(Carpentry c, float[] from, float[] to) {
        rope(c, from, to, 0.017f, HEMP);
        float dx = to[0] - from[0], dz = to[2] - from[2], l = Math.max(0.01f, (float) Math.hypot(dx, dz));
        c.log(to[0] - dx / l * 0.05f, -0.16f, to[2] - dz / l * 0.05f, to[0] + dx / l * 0.07f, 0.19f, to[2] + dz / l * 0.07f, 0.026f, 0.034f, Carpentry.PILE, 0.4f, Carpentry.dye(FRESH, 0.95f), 0f, 0f, -99f);
        float[] a = new float[3], b = new float[3];
        for (int k = 0; k < 3; k++) {
            a[k] = from[k] + (to[k] - from[k]) * 0.68f;
            b[k] = from[k] + (to[k] - from[k]) * 0.73f;
        }
        c.log(a[0], a[1], a[2], b[0], b[1], b[2], 0.040f, 0.040f, Carpentry.PLANK, 0.4f, Carpentry.dye(FRESH, 1f), 0f, 0f, 0f);
    }

    /** The canvas as it is thrown down, folded, its poles and pegs by it. */
    private static void heap(Carpentry c, float size, int rgb) {
        int n = 14, m = 6;
        float[][][] p = new float[n + 1][m + 1][];
        for (int i = 0; i <= n; i++) {
            for (int j = 0; j <= m; j++) {
                float a = i * 6.2832f / n, t = j / (float) m, fold = 1f + 0.16f * sin(a * 5f + 2f * t) * t;
                p[i][j] = v(size * 1.15f * t * fold * cos(a), 0.46f * (float) Math.pow(1f - t * t, 0.6) + 0.05f * sin(a * 7f + t * 9f) * (1f - t) + 0.02f, size * 0.72f * t * fold * sin(a));
            }
        }
        sheet(c, p, 0f, -1f, 0f, 0.3f, (i, j) -> Carpentry.dye(rgb, 0.90f + 0.16f * hash(i, j, 701)));
        for (int k = 0; k < 3; k++) {
            pole(c, v(-1.5f, 0.07f, size * 0.95f + 0.16f * k), v(1.5f, 0.07f, size * 0.95f + 0.15f * k), 0.060f, 0.050f);
        }
        for (int k = 0; k < 7; k++) {
            c.log(-1.1f + 0.11f * k, 0.03f, size * 0.95f + 0.60f, -1.05f + 0.11f * k, 0.03f, size * 0.95f + 0.92f, 0.030f, 0.010f, Carpentry.PILE, 0.4f, Carpentry.dye(FRESH, 1f), 0f, 0f, -99f);
        }
    }

    // ------------------------------------------------------------ ridge tents

    /** How the cloth hangs in cross section, from the ridge to the ground: {out, up} as shares of half the width and the height. */
    private static float[] hang(float t) {
        // Straight it would be 1 - t; it falls in between the ridge and the ground.
        return new float[]{(float) Math.pow(t, 1.12), 1f - t - 0.045f * sin(Math.PI * t)};
    }

    private static float[] side(float u, float t, int e) {
        float[] h = hang(t);
        // Slack between the poles, and drawn out a little where a stay holds it.
        float sag = 0.10f * sin(Math.PI * u) * (1f - 0.7f * t), pull = 0.045f * Math.abs(cos(u * Math.PI * 3f)) * sin(Math.PI * t);
        return v(-HALF + 2f * HALF * u, Math.max(0f, TALL * h[1] - sag), e * (WIDE * h[0] + pull));
    }

    private static void ridge(Carpentry c, int part, Faction f) {
        float[] linen = Carpentry.dye(LINEN, 1f), worn = Carpentry.dye(LINEN, 0.975f), band = Carpentry.dye(Encampments.rgb(f), 1f);
        if (part == HEAP) {
            heap(c, 1.5f, LINEN);
        } else if (part == POLES) {
            pole(c, v(HALF, -0.2f, 0f), v(HALF, TALL + 0.24f, 0f), 0.075f, 0.062f);
            pole(c, v(-HALF, -0.2f, 0f), v(-HALF, TALL + 0.12f, 0f), 0.075f, 0.062f);
            pole(c, v(-HALF - 0.06f, TALL - 0.06f, 0f), v(HALF + 0.06f, TALL - 0.06f, 0f), 0.055f, 0.055f);
            Monuments.ball(c, HALF, TALL + 0.29f, 0f, 0.075f, GOLD);
            Monuments.ball(c, -HALF, TALL + 0.16f, 0f, 0.060f, GOLD);
        } else if (part == CLOTH) {
            int n = 24, m = 16;
            for (int e = -1; e <= 1; e += 2) {
                float[][][] p = new float[n + 1][m + 1][];
                for (int i = 0; i <= n; i++) {
                    for (int j = 0; j <= m; j++) {
                        p[i][j] = side(i / (float) n, j / (float) m, e);
                    }
                }
                sheet(c, p, 0f, 0.4f, 0f, 0.3f, (i, j) -> j < 2 || j == m - 1 ? band : i / 4 % 2 == 0 ? linen : worn);
                for (int i = 0; i < n; i++) {
                    // Dags along the edge of the coloured ridge, sewn down.
                    float[] a = lift(side(i / (float) n, 2f / m, e), e, 0.012f), b = lift(side((i + 1f) / n, 2f / m, e), e, 0.012f), d = lift(side((i + 0.5f) / n, 3.6f / m, e), e, 0.014f);
                    for (float[] o : new float[][]{a, b, d}) {
                        c.corner(o[0], o[1], o[2], 0f, 0.5f, 0.86f * e, o[0], o[1], Carpentry.CLOTH + 0.3f, 9f, band, 0f);
                    }
                }
                for (int i = 4; i < n; i += 4) {
                    for (int j = 2; j < m - 1; j++) {
                        rope(c, lift(side(i / (float) n, j / (float) m, e), e, 0.006f), lift(side(i / (float) n, (j + 1f) / m, e), e, 0.006f), 0.010f, SEAM);
                    }
                }
                // The far end, closed; the near one, its flaps tied back in rolls.
                end(c, -HALF, e, 0f, 1f, linen, band, -1f);
                end(c, HALF, e, 0.56f, 1f, linen, band, 1f);
                float[] top = v(HALF + 0.03f, TALL * 0.86f, e * 0.10f), foot = v(HALF + 0.07f, 0.05f, e * WIDE * 0.55f);
                c.log(top[0], top[1], top[2], foot[0], foot[1], foot[2], 0.050f, 0.090f, Carpentry.CLOTH, 0.5f, Carpentry.dye(LINEN, 1.04f), 0f, 0.02f, 0f);
                for (float q : new float[]{0.35f, 0.68f}) {
                    float x = top[0] + (foot[0] - top[0]) * q, y = top[1] + (foot[1] - top[1]) * q, z = top[2] + (foot[2] - top[2]) * q, r = 0.072f + 0.03f * q;
                    c.log(x, y + 0.03f, z - e * 0.009f, x, y - 0.03f, z + e * 0.009f, r, r, Carpentry.ROPE, 0.4f, Carpentry.dye(HEMP, 1f), 0f, 0f, 0f);
                }
            }
            // It is dark within.
            float dx = HALF - 0.55f;
            float[] dark = Carpentry.dye(INSIDE, 1f);
            c.cloth(new float[][]{{dx, 0f, -WIDE * 0.96f, 0f, 0f}, {dx, 0f, WIDE * 0.96f, 1f, 0f}, {dx, TALL * 0.95f, 0.03f, 0.5f, 1f}, {dx, TALL * 0.95f, -0.03f, 0.5f, 1f}}, 1f, 0f, 0f, 0.5f, dark);
            // A patch let into one side.
            float[][] corners = {{0.54f, 0.34f}, {0.64f, 0.34f}, {0.64f, 0.52f}, {0.54f, 0.52f}};
            float[][] q = new float[4][];
            for (int k = 0; k < 4; k++) {
                float[] a = lift(side(corners[k][0], corners[k][1], 1), 1, 0.014f), b = lift(side(corners[(k + 1) % 4][0], corners[(k + 1) % 4][1], 1), 1, 0.014f);
                q[k] = new float[]{a[0], a[1], a[2], k % 3 == 0 ? 0f : 0.4f, k < 2 ? 0f : 0.4f};
                rope(c, a, b, 0.012f, 0x7E6C50);
            }
            c.cloth(q, 0f, 0.5f, 0.86f, 0.7f, Carpentry.dye(0xCFC2A2, 1f));
        } else {
            for (int e = -1; e <= 1; e += 2) {
                for (int k = 0; k < 4; k++) {
                    float u = k / 3f;
                    float[] from = side(0.02f + 0.96f * u, 0.42f, e);
                    stay(c, from, v(from[0] + (k == 0 ? -0.35f : k == 3 ? 0.35f : 0f), 0f, e * (WIDE + 0.72f)));
                    Monuments.ball(c, from[0], from[1], from[2], 0.035f, 0xD8CCAC);
                }
                for (int k = 0; k <= 6; k++) {
                    // Pegged down along the hem.
                    float x = -HALF + 2f * HALF * k / 6f;
                    c.log(x, -0.12f, e * (WIDE + 0.03f), x, 0.12f, e * (WIDE + 0.09f), 0.022f, 0.030f, Carpentry.PILE, 0.4f, Carpentry.dye(FRESH, 0.9f), 0f, 0f, -99f);
                }
            }
            stay(c, v(HALF, TALL + 0.02f, 0f), v(HALF + 1.45f, 0f, 0.45f));
            stay(c, v(-HALF, TALL + 0.02f, 0f), v(-HALF - 1.45f, 0f, 0f));
            // By the door a bedroll, a shield, a helmet and a pack.
            c.log(HALF + 0.50f, 0.18f, -1.45f, HALF + 0.64f, 0.18f, -0.72f, 0.175f, 0.175f, Carpentry.CLOTH, 0.6f, Carpentry.dye(0xB09C7C, 1f), 0f, 0f, 0f);
            for (float q : new float[]{0.25f, 0.75f}) {
                float x = HALF + 0.50f + 0.14f * q, z = -1.45f + 0.73f * q;
                c.log(x - 0.005f, 0.18f, z - 0.025f, x + 0.005f, 0.18f, z + 0.025f, 0.185f, 0.185f, Carpentry.CAP, 0.4f, Carpentry.dye(0x6E5640, 1f), 0f, 0f, 0f);
            }
            Forts.shield(c, HALF + 0.20f, 0.46f, 1.22f, 1f, 0f, 0.40f, f);
            helmet(c, HALF + 0.55f, 0.66f);
            c.turned(-HALF + 0.9f, 0f, WIDE + 0.40f, new float[]{0.16f, 0.24f, 0.25f, 0.18f, 0.06f}, new float[]{0f, 0.06f, 0.26f, 0.42f, 0.50f}, 11, Carpentry.CLOTH + 0.4f, Carpentry.dye(0xA8926E, 1f), 0.05f);
        }
    }

    private static float[] lift(float[] p, int e, float by) {
        return v(p[0], p[1] + by * 0.6f, p[2] + e * by);
    }

    /** One half of an end of a ridge tent, from so near the middle at the ground out to its edge. */
    private static void end(Carpentry c, float x, int e, float from, float to, float[] linen, float[] band, float way) {
        int n = 6, m = 12;
        float[][][] p = new float[n + 1][m + 1][];
        for (int i = 0; i <= n; i++) {
            for (int j = 0; j <= m; j++) {
                float t = j / (float) m, s = from + (to - from) * i / n;
                float[] h = hang(t);
                p[i][j] = v(x + way * 0.035f * sin(Math.PI * t) * sin(Math.PI * s), TALL * h[1], e * WIDE * h[0] * s);
            }
        }
        sheet(c, p, x - way, 1f, 0f, 0.3f, (i, j) -> j == m - 1 ? band : linen);
    }

    private static void helmet(Carpentry c, float x, float z) {
        c.turned(x, 0f, z, new float[]{0.175f, 0.180f, 0.165f, 0.12f, 0.03f}, new float[]{0f, 0.06f, 0.15f, 0.25f, 0.31f}, 12, Carpentry.CAP + 0.5f, Carpentry.dye(0xA8ACB0, 1f), 0f);
        c.turned(x, 0.01f, z, new float[]{0.190f, 0.190f}, new float[]{0f, 0.045f}, 12, Carpentry.CAP + 0.5f, Carpentry.dye(IRON, 0.9f), 0f);
    }

    // ----------------------------------------------------------- the pavilion

    private static final int PANELS = 16, FINE = 5;

    private static float[] wall(float a, float t) {
        // Each breadth bellies out between its seams; the whole stands wider at the foot.
        double in = a / (Math.PI * 2) * PANELS, belly = Math.sin(Math.PI * (in - Math.floor(in)));
        float r = ROUND * (1.02f - 0.07f * t) * (1f + 0.022f * (float) belly * sin(Math.PI * (0.15 + 0.7 * t)));
        return v(r * cos(a), EAVES * t, r * sin(a));
    }

    private static float[] roof(float a, float t) {
        double in = a / (Math.PI * 2) * PANELS, dip = Math.sin(Math.PI * (in - Math.floor(in)));
        float r = Math.max(0.03f, 1.06f * (1f - t) - 0.26f * t * (1f - t));
        return v(ROUND * r * cos(a), EAVES + 0.02f + (POINT - EAVES) * t - 0.05f * (float) dip * (1f - t), ROUND * r * sin(a));
    }

    private static void pavilion(Carpentry c, int part, Faction f) {
        float[] linen = Carpentry.dye(LINEN, 1f), dyed = Carpentry.dye(f == null ? LINEN : Encampments.rgb(f), 1f), braid = Carpentry.dye(BRAID, 1.05f);
        int n = PANELS * FINE;
        // The door is half a breadth to either side of +x.
        if (part == HEAP) {
            heap(c, 2.0f, LINEN);
        } else if (part == POLES) {
            pole(c, v(0f, -0.2f, 0f), v(0f, POINT + 0.15f, 0f), 0.11f, 0.085f);
            pole(c, v(0f, POINT, 0f), v(0f, POINT + 1.05f, 0f), 0.042f, 0.034f);
            for (int k = 0; k < 8; k++) {
                float a = (k + 0.5f) * 0.7854f, r = ROUND * 0.93f;
                pole(c, v(r * cos(a), -0.1f, r * sin(a)), v(r * cos(a), EAVES, r * sin(a)), 0.045f, 0.040f);
            }
        } else if (part == CLOTH) {
            float[][][] w = new float[n + 1][7][], r = new float[n + 1][13][];
            for (int i = 0; i <= n; i++) {
                float a = i * 6.2832f / n;
                for (int j = 0; j <= 6; j++) {
                    w[i][j] = wall(a, j / 6f);
                }
                for (int j = 0; j <= 12; j++) {
                    r[i][j] = roof(a, j / 12f);
                }
            }
            sheet(c, w, 0f, EAVES / 2f, 0f, 0.3f, (i, j) -> i / FINE == 0 || i / FINE == PANELS - 1 ? null : i / FINE % 2 == 0 ? dyed : linen);
            sheet(c, r, 0f, 1f, 0f, 0.5f, (i, j) -> i / FINE % 2 == 0 ? dyed : linen);
            for (int k = 0; k < PANELS; k++) {
                float a = k * 6.2832f / PANELS;
                for (int j = 0; j < 12; j++) {
                    float[] p = roof(a, j / 12f), q = roof(a, (j + 1) / 12f);
                    c.log(p[0], p[1] + 0.008f, p[2], q[0], q[1] + 0.008f, q[2], 0.017f, 0.017f, Carpentry.ROPE, 0.4f, Carpentry.dye(0xC8B88C, 1f), 0f, 0f, 0f);
                }
            }
            // The valance, in tongues, bound with braid, a tassel to each.
            int cuts = 6;
            for (int k = 0; k < PANELS; k++) {
                float[] edge = k % 2 == 0 ? linen : dyed;
                for (int q = 0; q < cuts; q++) {
                    float a0 = (k + q / (float) cuts) * 6.2832f / PANELS, a1 = (k + (q + 1f) / cuts) * 6.2832f / PANELS, d0 = 0.13f + 0.27f * sin(Math.PI * q / cuts), d1 = 0.13f + 0.27f * sin(Math.PI * (q + 1) / cuts), far = ROUND * 1.068f, mid = (a0 + a1) / 2f;
                    float[] p = v(far * cos(a0), EAVES + 0.02f, far * sin(a0)), s = v(far * cos(a1), EAVES + 0.02f, far * sin(a1)), pl = v(p[0] * 1.012f, p[1] - d0, p[2] * 1.012f), sl = v(s[0] * 1.012f, s[1] - d1, s[2] * 1.012f);
                    c.cloth(new float[][]{{p[0], p[1], p[2], 0f, 0f}, {s[0], s[1], s[2], 0.15f, 0f}, {sl[0], sl[1], sl[2], 0.15f, 0.3f}, {pl[0], pl[1], pl[2], 0f, 0.3f}}, cos(mid), 0.1f, sin(mid), 0.3f, edge);
                    c.log(pl[0], pl[1], pl[2], sl[0], sl[1], sl[2], 0.017f, 0.017f, Carpentry.ROPE, 0.4f, braid, 0f, 0f, 0f);
                    c.log(p[0], p[1], p[2], s[0], s[1], s[2], 0.030f, 0.030f, Carpentry.ROPE, 0.6f, braid, 0f, 0f, 0f);
                    if (q == cuts / 2) {
                        c.log(pl[0], pl[1], pl[2], pl[0], pl[1] - 0.11f, pl[2], 0.016f, 0.032f, Carpentry.ROPE, 0.4f, braid, 0f, 0f, 0f);
                    }
                }
            }
            // Dark within, and the curtains of the door gathered at the waist to either side.
            c.cloth(new float[][]{{ROUND * 0.55f, 0f, -ROUND * 0.80f, 0f, 0f}, {ROUND * 0.55f, 0f, ROUND * 0.80f, 1f, 0f}, {ROUND * 0.55f, EAVES + 0.4f, ROUND * 0.70f, 1f, 1f}, {ROUND * 0.55f, EAVES + 0.4f, -ROUND * 0.70f, 0f, 1f}}, 1f, 0f, 0f, 0.5f, Carpentry.dye(INSIDE, 1f));
            float open = 6.2832f / PANELS;
            for (int e = -1; e <= 1; e += 2) {
                for (int k = 0; k < 8; k++) {
                    float at = e * open * (1f - 0.115f * k), in = e * open * (0.98f - 0.030f * k), low = e * open * (1f - 0.055f * k);
                    float[] p = wall(at, 0.995f), q = wall(in, 0.44f), s = wall(low, 0.01f), rgb = Carpentry.dye(Encampments.rgb(f == null ? Faction.NEUTRAL : f), k % 2 == 0 ? 1f : 0.82f);
                    float waist = 1.03f;
                    c.log(p[0], p[1], p[2], q[0] * waist, q[1], q[2] * waist, 0.085f, 0.048f, Carpentry.CLOTH, 0.1f * k, rgb, 0f, 0f, 0f);
                    c.log(q[0] * waist, q[1], q[2] * waist, s[0] * waist, s[1] + 0.03f, s[2] * waist, 0.048f, 0.080f, Carpentry.CLOTH, 0.1f * k, rgb, 0f, 0f, 0f);
                }
                float[] a = wall(e * open * 1.03f, 0.45f), b = wall(e * open * 0.72f, 0.43f);
                c.log(a[0] * 1.035f, a[1], a[2] * 1.035f, b[0] * 1.055f, b[1], b[2] * 1.055f, 0.040f, 0.040f, Carpentry.ROPE, 0.4f, braid, 0f, 0f, 0f);
            }
            c.turned(0f, POINT - 0.22f, 0f, new float[]{0.24f, 0.20f, 0.10f, 0.07f}, new float[]{0f, 0.10f, 0.24f, 0.30f}, 12, Carpentry.CAP + 0.4f, braid, 0f);
            Monuments.ball(c, 0f, POINT + 0.19f, 0f, 0.125f, GOLD);
        } else if (part == STAYS) {
            for (int k = 0; k < PANELS; k++) {
                float a = (k + 0.5f) * 6.2832f / PANELS;
                if (k % 2 == 1 || k == 0 || k == PANELS - 1) {
                    float[] p = roof(k * 6.2832f / PANELS, 0f);
                    float b = k * 6.2832f / PANELS;
                    if (k != 0) {
                        stay(c, p, v(ROUND * 1.55f * cos(b), 0f, ROUND * 1.55f * sin(b)));
                    }
                }
                c.log(ROUND * 1.03f * cos(a), -0.12f, ROUND * 1.03f * sin(a), ROUND * 1.06f * cos(a), 0.12f, ROUND * 1.06f * sin(a), 0.024f, 0.032f, Carpentry.PILE, 0.4f, Carpentry.dye(FRESH, 0.9f), 0f, 0f, -99f);
            }
            Monuments.ball(c, 0f, POINT + 1.07f, 0f, 0.055f, GOLD);
            // A carpet out of the door, with a border and a pattern; a chest beside it.
            float cx = ROUND + 0.25f;
            c.beam(cx, 0.045f, 0f, v(0.95f, 0f, 0f), v(0f, 0f, 0.56f), v(0f, 0.018f, 0f), 0.4f, Carpentry.dye(0xB0584C, 1f));
            for (int e = -1; e <= 1; e += 2) {
                c.beam(cx, 0.066f, 0.47f * e, v(0f, 0f, 0.030f), v(0.90f, 0f, 0f), v(0f, 0.004f, 0f), 0.4f, braid);
                c.beam(cx + 0.87f * e, 0.066f, 0f, v(0.030f, 0f, 0f), v(0f, 0f, 0.50f), v(0f, 0.004f, 0f), 0.4f, braid);
                for (int k = 0; k < 14; k++) {
                    float z = -0.53f + 1.06f * k / 13f;
                    c.log(cx + 0.94f * e, 0.045f, z, cx + 1.05f * e, 0.030f, z, 0.012f, 0.008f, Carpentry.ROPE, 0.4f, Carpentry.dye(HEMP, 1f), 0f, 0f, 0f);
                }
            }
            for (int k = -1; k <= 1; k++) {
                c.beam(cx + 0.55f * k, 0.066f, 0f, v(0.11f, 0f, 0.11f), v(-0.11f, 0f, 0.11f), v(0f, 0.004f, 0f), 0.4f, braid);
            }
            float x = ROUND + 0.12f, z = -1.45f;
            float[] wood = Carpentry.dye(0x9A7C5C, 1f), iron = Carpentry.dye(IRON, 0.9f);
            c.beam(x, 0.24f, z, v(0.25f, 0f, 0f), v(0f, 0f, 0.38f), v(0f, 0.22f, 0f), 0.4f, wood);
            c.log(x, 0.46f, z - 0.38f, x, 0.46f, z + 0.38f, 0.235f, 0.235f, Carpentry.LOG, 0.5f, wood, 0f, 0f, 0f);
            for (int e = -1; e <= 1; e += 2) {
                c.log(x, 0.46f, z + 0.22f * e - 0.03f, x, 0.46f, z + 0.22f * e + 0.03f, 0.245f, 0.245f, Carpentry.CAP, 0.5f, iron, 0f, 0f, 0f);
                c.beam(x + 0.255f, 0.24f, z + 0.22f * e, v(0f, 0f, 0.030f), v(0f, 0.21f, 0f), v(0.008f, 0f, 0f), 0.4f, iron);
            }
            c.beam(x + 0.262f, 0.42f, z, v(0f, 0f, 0.050f), v(0f, 0.065f, 0f), v(0.012f, 0f, 0f), 0.4f, Carpentry.dye(GOLD, 1f));
            Forts.shield(c, ROUND + 0.22f, 0.62f, 1.35f, 1f, 0f, 0.48f, f);
            pole(c, v(ROUND + 0.02f, 0f, 1.35f), v(ROUND + 0.16f, 1.15f, 1.35f), 0.030f, 0.028f);
        } else {
            // The pennon, forked, in ripples along +x.
            int long1 = 12;
            for (int half = 0; half < 2; half++) {
                float[][][] p = new float[long1 + 1][3][];
                for (int i = 0; i <= long1; i++) {
                    float t = i / (float) long1, wave = 0.11f * t * sin(t * 8.5), cut = Math.max(0f, (t - 0.5f) / 0.5f), in = -0.30f + (half == 0 ? 1f : -1f) * 0.24f * cut, out = half == 0 ? -0.05f * t : -0.60f + 0.05f * t;
                    for (int j = 0; j < 3; j++) {
                        p[i][j] = v(0.03f + 1.45f * t, out + (in - out) * j / 2f - 0.08f * t, wave);
                    }
                }
                sheet(c, p, 0f, 0f, -5f, 0.3f, (i, j) -> i == 1 ? linen : dyed);
            }
        }
    }

    // ------------------------------------------------------- outlaws' shelters

    private static final float OPEN = 2.75f;

    private static void shelter(Carpentry c, int part) {
        float front = 1.05f, back = -2.05f, wide = 2.05f;
        if (part == HEAP) {
            heap(c, 1.3f, HIDES[0]);
        } else if (part == POLES) {
            for (int e = -1; e <= 1; e += 2) {
                pole(c, v(front + 0.06f, -0.3f, e * (wide + 0.04f)), v(front, OPEN + 0.22f, e * wide), 0.085f, 0.070f);
                pole(c, v(front, OPEN, e * wide), v(back - 0.1f, 0f, e * (wide + 0.05f)), 0.065f, 0.060f);
                // The fork it lies in.
                pole(c, v(front, OPEN - 0.12f, e * wide), v(front + 0.03f, OPEN + 0.28f, e * (wide - 0.30f)), 0.050f, 0.034f);
                c.log(front - 0.02f, OPEN + 0.07f, e * (wide - 0.05f), front + 0.02f, OPEN - 0.07f, e * (wide + 0.05f), 0.115f, 0.115f, Carpentry.ROPE, 0.4f, Carpentry.dye(HEMP, 1f), 0f, 0f, 0f);
            }
            pole(c, v(front, OPEN + 0.02f, -wide - 0.28f), v(front, OPEN + 0.02f, wide + 0.28f), 0.070f, 0.062f);
        } else if (part == CLOTH) {
            for (int k = 0; k < 7; k++) {
                // Skins, one lapping the next, ragged, laced to the pole.
                float z0 = -wide - 0.05f + k * 0.585f, z1 = z0 + 0.68f, low = 0.06f + 0.16f * hash(k, 3f, 711), up = 0.022f * (k & 1);
                float[] rgb = Carpentry.dye(HIDES[k % 3], 0.92f + 0.16f * hash(k, 1f, 711)), under = Carpentry.dye(HIDES[k % 3], 0.78f);
                int n = 6, m = 12, skin = k;
                float[][][] p = new float[n + 1][m + 1][];
                for (int i = 0; i <= n; i++) {
                    for (int j = 0; j <= m; j++) {
                        float t = j / (float) m, s = i / (float) n, rag = i == 0 || i == n ? 0.07f * (hash(skin, j, 712 + i) - 0.5f) : 0f, end = j == m ? 0.16f * (hash(skin * 9 + i, 5f, 713) - 0.4f) : 0f;
                        float q = t + end / 3.5f;
                        p[i][j] = v(front + 0.04f + (back - front) * q, OPEN + 0.10f + (low - OPEN) * q - 0.12f * sin(Math.PI * t) + up + 0.03f * sin(Math.PI * s), z0 + (z1 - z0) * s + rag);
                    }
                }
                sheet(c, p, -1f, -3f, (z0 + z1) / 2f, 0.1f * k, (i, j) -> rgb);
                float mid = (z0 + z1) / 2f + 0.1f * (hash(k, 7f, 711) - 0.5f), drop = 0.36f + 0.22f * hash(k, 8f, 711);
                float[][] q = {{front + 0.05f, OPEN + 0.10f + up, z0}, {front + 0.05f, OPEN + 0.10f + up, z1}, {front + 0.10f, OPEN - drop, mid}};
                for (float[] o : q) {
                    c.corner(o[0], o[1], o[2], 0.98f, 0.17f, 0f, o[2], o[1], Carpentry.CLOTH + 0.4f, 9f, under, 0f);
                }
                c.log(front, OPEN + 0.02f, z0 + 0.03f, front, OPEN + 0.02f, z0 + 0.075f, 0.098f, 0.098f, Carpentry.ROPE, 0.4f, Carpentry.dye(HEMP, 1f), 0f, 0f, 0f);
            }
            // The underside of them, which the sky does not reach.
            float[] under = Carpentry.dye(0x6A5A4A, 1f);
            for (int j = 0; j < 8; j++) {
                float t = 0.01f + 0.97f * j / 8f, q = 0.01f + 0.97f * (j + 1) / 8f, x0 = front + (back - front) * t, x1 = front + (back - front) * q, y0 = Math.max(0.01f, OPEN * (1f - t) - 0.12f * sin(Math.PI * t) - 0.05f), y1 = Math.max(0.01f, OPEN * (1f - q) - 0.12f * sin(Math.PI * q) - 0.05f);
                c.cloth(new float[][]{{x0, y0, -wide, 0f, 0f}, {x0, y0, wide, 1f, 0f}, {x1, y1, wide, 1f, 0.3f}, {x1, y1, -wide, 0f, 0.3f}}, 0.66f, -0.75f, 0f, 0.4f, under);
            }
        } else {
            for (int k = 0; k < 9; k++) {
                // Boughs of fir over it all.
                float h = hash(k, 2f, 714), z = -1.85f + 0.46f * k, skew = 0.5f * (h - 0.5f);
                float[] top = v(front - 0.55f, OPEN * 0.86f, z), foot = v(back - 0.12f, 0.12f, z + skew);
                c.log(top[0], top[1], top[2], foot[0], foot[1], foot[2], 0.032f, 0.018f, Carpentry.LOG, h, Carpentry.dye(0x8A7458, 1f), 0f, 0.01f, 0f);
                for (int i = 0; i < 26; i++) {
                    float t = (i + 0.5f) / 26f, w = 0.34f * sin(Math.PI * (0.15 + 0.8 * t)), x = top[0] + (foot[0] - top[0]) * t, y = top[1] + (foot[1] - top[1]) * t + 0.04f, zz = top[2] + (foot[2] - top[2]) * t;
                    for (int e = -1; e <= 1; e += 2) {
                        float[] green = Carpentry.dye(0x7C9460, 0.78f + 0.4f * hash(i, k, 715 + e));
                        c.log(x, y, zz, x - 0.16f, y - 0.04f + 0.08f * hash(k, i, 717), zz + e * w, 0.024f, 0.008f, Carpentry.ROPE, 0.4f, green, 0f, 0f, 0f);
                    }
                }
            }
            c.barrel(front + 0.45f, 0f, -1.45f, 0.24f, 0.62f, 0.4f, Carpentry.dye(0xB49A78, 1f), Carpentry.dye(IRON, 0.8f));
            c.turned(front + 0.40f, 0f, 1.45f, new float[]{0.20f, 0.29f, 0.30f, 0.24f, 0.10f, 0.09f, 0.17f}, new float[]{0f, 0.08f, 0.34f, 0.60f, 0.72f, 0.76f, 0.88f}, 12, Carpentry.CLOTH + 0.4f, Carpentry.dye(0xC4B088, 1f), 0.05f);
            for (int k = 0; k < 90; k++) {
                float h = hash(k, 1f, 718), a = h * 9f, x = front - 1.1f + 1.2f * hash(k, 2f, 718), z = (hash(k, 3f, 718) - 0.5f) * 3.2f;
                c.leaf(x, 0.03f + 0.05f * h, z, cos(a), sin(a), 0.30f, 0.014f, 0.03f, 0.02f, h, Carpentry.dye(0xCCB47C, 0.8f + 0.3f * h));
            }
            for (int k = 0; k < 4; k++) {
                c.log(front + 0.50f - 0.07f * k, 0.03f, 0.10f + 0.2f * k, front + 0.60f + 0.04f * k, 0.035f, 0.30f + 0.2f * k, 0.022f, 0.022f, Carpentry.CAP, 0.4f, Carpentry.dye(0xE4DAC0, 1f), 0f, 0f, 0f);
            }
        }
    }

    // --------------------------------------------------------- stacked weapons

    /** Spears leaned together and bound, shields against their feet, helmets by them. */
    private static void arms(Carpentry c, Faction f) {
        int n = 7;
        float bind = 2.15f;
        for (int k = 0; k < n; k++) {
            float a = k * 6.2832f / n + 0.2f, h = hash(k, 1f, 721), foot = 0.74f + 0.06f * h, over = 0.36f + 0.05f * h, top = bind * (1f + over);
            float fx = foot * cos(a), fz = foot * sin(a), tx = -foot * over * cos(a + 0.35), tz = -foot * over * sin(a + 0.35);
            c.log(fx, 0f, fz, tx, top, tz, 0.032f, 0.028f, Carpentry.PILE, h, Carpentry.dye(0xB8A484, 0.9f + 0.2f * h), 0f, 0.002f, -99f);
            float dx = tx - fx, dz = tz - fz, l = (float) Math.sqrt(dx * dx + top * top + dz * dz);
            dx /= l;
            dz /= l;
            float dy = top / l;
            c.log(tx - dx * 0.10f, top - dy * 0.10f, tz - dz * 0.10f, tx + dx * 0.06f, top + dy * 0.06f, tz + dz * 0.06f, 0.040f, 0.034f, Carpentry.CAP, 0.5f, Carpentry.dye(IRON, 1f), 0f, 0f, 0f);
            c.log(tx + dx * 0.06f, top + dy * 0.06f, tz + dz * 0.06f, tx + dx * 0.16f, top + dy * 0.16f, tz + dz * 0.16f, 0.026f, 0.060f, Carpentry.CAP, 0.5f, Carpentry.dye(0xB0B4B8, 1f), 0f, 0f, 0f);
            c.log(tx + dx * 0.16f, top + dy * 0.16f, tz + dz * 0.16f, tx + dx * 0.44f, top + dy * 0.44f, tz + dz * 0.44f, 0.060f, 0.004f, Carpentry.CAP, 0.5f, Carpentry.dye(0xB8BCC0, 1f), 0f, 0f, 0f);
        }
        for (int k = 0; k < 4; k++) {
            c.turned(0f, bind - 0.12f + 0.055f * k, 0f, new float[]{0.125f, 0.135f, 0.125f}, new float[]{0f, 0.028f, 0.056f}, 10, Carpentry.ROPE + 0.4f, Carpentry.dye(HEMP, 0.94f + 0.04f * k), 0f);
        }
        for (int k = 0; k < 3; k++) {
            float a = -0.9f + 0.95f * k;
            Forts.shield(c, 0.86f * cos(a), 0.46f, 0.86f * sin(a), cos(a), sin(a), 0.40f, f);
        }
        helmet(c, 1.05f, -0.15f);
        helmet(c, 0.55f, 1.10f);
    }
}
