package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Settlement;
import com.crownandblade.world.Unit;
import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;
import com.jme3.math.Vector4f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * The cottages, in the four ways of building: timber frames and daub under
 * thatch, fieldstone under slate, wattle on piles under reed, and logs under
 * turf. Doors and shutters move, icicles grow, roofs burn off and are laid
 * again piece by piece. When each of it happens is in Household and
 * HouseWorks.
 *
 * Built in its own axes, the door toward +z; seen from there left is +x.
 */
public final class Cottages {

    /** How much broader and how much taller a cottage is than Structures draws it. */
    static final float BROAD = 1.18f, TALL = 1.45f;
    private static final int OAK = 0x8C7860, FRESH = 0xD6C096, BOARD = 0xA48E70, GREY = 0xB2ADA2, WARM = 0xB8AC98, IRON = 0x6E6A64, CHAR = 0x3A342E, GLASS = 0x46565E, LEAD = 0x7C8084, INSIDE = 0x2E2822, HEMP = 0xC4B48E, LOGS = 0xA08868;
    private static final int[] DAUB = {0xEADEC2, 0xE2D2B2, 0xEEE6D4, 0xDACAA8}, THATCH = {0xD4C09C, 0xC6B08C, 0xDCCAA6, 0xBEAA88}, SLATE = {0x8C96A0, 0x989298}, REED = {0xE6D6A4, 0xDCCC9C};
    private static final int WALLS = 0, PROPS = 1, ROOF = 2, DOOR = 3, ICE = 4, RAFTERS = 5, CHARRED = 6, SHELL = 7, RUIN = 8, SCAFFOLD = 9, SHUTTERS = 10, PART = 20;
    /** Pieces a roof burns off and is laid in, and steps of a shutter. */
    private static final int PIECES = 8, STEPS = 4;
    private static final int STRAW = Carpentry.HAY, PLASTER = 16;

    private static final class Home {
        final Node node = new Node("cottage");
        final Geometry[] parts = new Geometry[11];
        final Geometry[] pieces = new Geometry[PIECES];
        Geometry shade;
        int step = -1;
    }

    private final AssetManager assets;
    private final BattleMap map;
    private final Node node = new Node("cottages");
    private final Material walls;
    private final Map<Integer, Mesh> meshes = new HashMap<>();
    private final Map<Settlement.House, Home> all = new IdentityHashMap<>();

    public Cottages(AssetManager assets, BattleMap map) {
        this.assets = assets;
        this.map = map;
        walls = BridgeMesh.timber(assets, false);
        walls.setBoolean("Turning", true);
    }

    public Node node() {
        return node;
    }

    /** For tests: cottages standing, meshes made, corners of the heaviest whole one. */
    public int[] counts() {
        int most = 0;
        for (int style = 0; style < 4; style++) {
            for (int v = 0; v < forms(style); v++) {
                most = Math.max(most, mesh(style, v, WALLS).getVertexCount() + mesh(style, v, PROPS).getVertexCount() + mesh(style, v, ROOF).getVertexCount());
            }
        }
        return new int[]{all.size(), meshes.size(), most};
    }

    public void light(float time, ColorRGBA tint, float clouds, float mist, Wind air, float snow, float wet, float blaze) {
        BridgeMesh.light(walls, time, tint, clouds, mist, air, snow, wet, blaze);
    }

    public void fires(Vector4f[] fires, int count) {
        BridgeMesh.fires(walls, fires, count);
    }

    static boolean shows(Settlement.House h) {
        return h.kind == Settlement.HouseKind.COTTAGE;
    }

    private static int forms(int style) {
        return style == 0 ? 4 : 2;
    }

    // ------------------------------------------------------------ what is shown

    private static void put(Spatial s, boolean on) {
        if (s != null) {
            s.setCullHint(on ? Spatial.CullHint.Inherit : Spatial.CullHint.Always);
        }
    }

    private Geometry part(Home q, int style, int v, int what) {
        Geometry g = BridgeMesh.unpicked("cottage", walls);
        g.setMesh(mesh(style, v, what));
        g.updateModelBound();
        q.node.attachChild(g);
        return g;
    }

    private Geometry of(Home q, int style, int v, int what) {
        if (q.parts[what] == null) {
            q.parts[what] = part(q, style, v, what);
        }
        return q.parts[what];
    }

    private static float smooth(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return t * t * (3f - 2f * t);
    }

    /**
     * @param w     work on it, or null when it is whole or a plain ruin
     * @param ajar  how far its door is open, 0..1
     * @param shut  how far its shutters are closed, 0..1
     * @param ice   how long the icicles are, 0..1
     */
    void show(Settlement s, Settlement.House h, HouseWorks.Work w, float ajar, float shut, float ice) {
        int style = s.style == null ? 0 : s.style.ordinal(), v = h.variant & forms(style) - 1;
        Home q = all.get(h);
        if (q == null) {
            q = new Home();
            all.put(h, q);
            node.attachChild(q.node);
            float[] f = WorldSprites.ahead(Unit.direction(s.x - h.x, s.z - h.z));
            q.node.setLocalTranslation(h.x, map.groundAt(h.x, h.z), h.z);
            q.node.setLocalRotation(new Quaternion().fromAngleAxis((float) Math.atan2(f[0], f[1]), Vector3f.UNIT_Y));
            Shade dark = new Shade(map);
            dark.under(h.x, h.z, 1.95f, 3.2f, 0.42f);
            q.shade = dark.done(assets);
            node.attachChild(q.shade);
        }
        for (Geometry g : q.parts) {
            put(g, false);
        }
        for (Geometry g : q.pieces) {
            put(g, false);
        }
        if (w == null && h.ruined) {
            put(of(q, style, v, RUIN), true);
            q.parts[RUIN].setLocalScale(1f);
            return;
        }
        if (w != null) {
            work(q, style, v, w);
            return;
        }
        Geometry wall = of(q, style, v, WALLS);
        wall.setLocalScale(1f);
        put(wall, true);
        put(of(q, style, v, PROPS), true);
        put(of(q, style, v, ROOF), true);
        Geometry door = of(q, style, v, DOOR);
        float[] hinge = hinge(style);
        door.setLocalTranslation(hinge[0], hinge[1], hinge[2]);
        door.setLocalRotation(new Quaternion().fromAngleAxis(-1.75f * smooth(ajar), Vector3f.UNIT_Y));
        put(door, true);
        if (style != 2) {
            int step = Math.round(shut * STEPS);
            Geometry g = of(q, style, v, SHUTTERS);
            if (step != q.step) {
                q.step = step;
                g.setMesh(mesh(style, v, 40 + step));
                g.updateModelBound();
            }
            put(g, true);
        }
        if (ice > 0f) {
            Geometry g = of(q, style, v, ICE);
            g.setLocalTranslation(0f, eaves(style) - 0.10f, 0f);
            g.setLocalScale(1f, ice, 1f);
            put(g, true);
        }
    }

    /** Going up, or burning down, or being mended after a fire. */
    private void work(Home q, int style, int v, HouseWorks.Work w) {
        final float half = HouseWorks.ROOF;
        if (w.built < 1f) {
            if (!w.fresh && w.built < 0.32f) {
                // The ashes are cleared as the walls go up.
                Geometry old = of(q, style, v, RUIN);
                old.setLocalScale(1f, Math.max(0.05f, 1f - w.built / 0.32f), 1f);
                put(old, true);
            }
            Geometry wall = of(q, style, v, WALLS);
            wall.setLocalScale(1f, 0.06f + 0.94f * Math.min(1f, w.built / (half * 0.8f)), 1f);
            put(wall, true);
            put(of(q, style, v, SCAFFOLD), true);
            put(of(q, style, v, RAFTERS), w.built > half * 0.8f);
            roof(q, style, v, (w.built - half) / (1f - half));
            return;
        }
        Geometry wall = of(q, style, v, w.burnt < half * 0.5f ? WALLS : SHELL);
        float falls = smooth((w.burnt - half) / (1f - half));
        wall.setLocalScale(1f, 1f - 0.72f * falls, 1f);
        put(wall, w.burnt < 0.97f);
        put(of(q, style, v, CHARRED), w.burnt > 0.04f && w.burnt < half + 0.12f);
        roof(q, style, v, 1f - w.burnt / half);
        if (w.burnt > half) {
            Geometry ruin = of(q, style, v, RUIN);
            ruin.setLocalScale(1f, 0.3f + 0.7f * falls, 1f);
            put(ruin, true);
        }
    }

    /** So much of a roof, 0..1. */
    private void roof(Home q, int style, int v, float much) {
        for (int k = 0; k < PIECES; k++) {
            // Not one after another round the house, but here and there.
            boolean there = much > ((k * 5 + 2) % PIECES + 0.5f) / PIECES;
            if (there && q.pieces[k] == null) {
                q.pieces[k] = part(q, style, v, PART + k);
            }
            put(q.pieces[k], there);
        }
    }

    /** Takes down those that are something else now. */
    void update() {
        for (Iterator<Map.Entry<Settlement.House, Home>> i = all.entrySet().iterator(); i.hasNext(); ) {
            Map.Entry<Settlement.House, Home> e = i.next();
            if (!shows(e.getKey())) {
                e.getValue().node.removeFromParent();
                e.getValue().shade.removeFromParent();
                i.remove();
            }
        }
    }

    // --------------------------------------------------- what others need to know

    /** Where its smoke comes out: across, up, toward the door. */
    static float[] vent(int style, int variant) {
        return style == 2 ? new float[]{0f, 5.25f, 0f} : new float[]{chimney(variant), 5.32f, -0.30f};
    }

    private static float chimney(int variant) {
        return variant % 2 == 0 ? 0.90f : -0.90f;
    }

    private static final float RX = 0.70710678f, RZ = -0.70710678f, UX = -0.4462f, UY = 0.7758f, UZ = -0.4462f, TX = 0.5487f, TY = 0.6310f, TZ = 0.5487f;

    /**
     * The panes of a cottage that are seen: for each what Glow.window wants,
     * and last how far toward the viewer it is.
     */
    static List<float[]> panes(int style, int dir) {
        List<float[]> out = new ArrayList<>();
        float[] f = WorldSprites.ahead(dir), l = {f[1], -f[0]};
        for (float[] w : windows(style)) {
            boolean side = w[3] > 0f;
            float nx = side ? l[0] : f[0], nz = side ? l[1] : f[1], ax = side ? -f[0] : l[0], az = side ? -f[1] : l[1];
            if (nx * TX + nz * TZ < 0.08f) {
                continue;
            }
            float cx = l[0] * w[0] + f[0] * w[2] + nx * 0.03f, cz = l[1] * w[0] + f[1] * w[2] + nz * 0.03f;
            float[] p = new float[13];
            float[][] at = {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}};
            for (int k = 0; k < 4; k++) {
                float x = cx + ax * at[k][0] * (GW - 0.03f), y = w[1] + at[k][1] * (GH - 0.03f), z = cz + az * at[k][0] * (GW - 0.03f);
                p[k * 2] = x * RX + z * RZ;
                p[k * 2 + 1] = x * UX + y * UY + z * UZ;
                p[12] = Math.max(p[12], x * TX + y * TY + z * TZ);
            }
            p[8] = cx;
            p[9] = cz;
            p[10] = nx;
            p[11] = nz;
            out.add(p);
        }
        return out;
    }

    /** Half the width and the height of a window. */
    private static final float GW = 0.27f, GH = 0.30f;
    /** Half the length and the depth of the house. */
    private static final float HX = 1.83f, HZ = 1.36f;

    private static float eaves(int style) {
        return style == 2 ? 2.32f : style == 3 ? 2.36f : style == 1 ? 2.48f : 2.46f;
    }

    private static float ridge(int style) {
        return style == 2 ? 5.05f : style == 3 ? 4.05f : style == 1 ? 4.45f : 4.72f;
    }

    /** Windows: across, up, out; and whether in the end wall. */
    private static float[][] windows(int style) {
        switch (style) {
            case 1:
                return new float[][]{{-1.12f, 1.62f, HZ + 0.04f, 0f}, {1.16f, 1.62f, HZ + 0.04f, 0f}};
            case 2:
                return new float[][]{};
            case 3:
                return new float[][]{{-1.18f, 1.50f, HZ + 0.13f, 0f}, {1.18f, 1.50f, HZ + 0.13f, 0f}};
            default:
                return new float[][]{{-1.12f, 1.68f, HZ, 0f}, {1.12f, 1.68f, HZ, 0f}, {HX, 1.68f, 0.24f, 1f}};
        }
    }

    /** The door: middle, sill, head, half its width, how far out. */
    private static float[] door(int style) {
        return style == 1 ? new float[]{0.05f, 0.30f, 2.22f, 0.42f, HZ + 0.05f} : style == 2 ? new float[]{0f, 0.78f, 2.36f, 0.42f, HZ - 0.02f} : style == 3 ? new float[]{0f, 0.28f, 2.16f, 0.42f, HZ + 0.15f} : new float[]{0f, 0.34f, 2.26f, 0.42f, HZ + 0.01f};
    }

    private static float[] hinge(int style) {
        float[] d = door(style);
        return new float[]{d[0] - d[3], d[1], d[4] + 0.035f};
    }

    // -------------------------------------------------------------- the making

    private Mesh mesh(int style, int v, int what) {
        return meshes.computeIfAbsent(style * 1000 + v * 100 + what, k -> {
            Carpentry c = new Carpentry();
            if (what >= 40) {
                shutters(c, style, (what - 40f) / STEPS);
            } else if (what >= PART) {
                roof(c, style, v, what - PART);
            } else {
                switch (what) {
                    case WALLS:
                        walls(c, style, v, 0f);
                        break;
                    case SHELL:
                        walls(c, style, v, 1f);
                        break;
                    case PROPS:
                        props(c, style, v);
                        break;
                    case ROOF:
                        roof(c, style, v, -1);
                        break;
                    case DOOR:
                        leaf(c, style);
                        break;
                    case SHUTTERS:
                        shutters(c, style, 0f);
                        break;
                    case ICE:
                        icicles(c, style);
                        break;
                    case RAFTERS:
                        rafters(c, style, false);
                        break;
                    case CHARRED:
                        rafters(c, style, true);
                        break;
                    case RUIN:
                        ruin(c, style, v);
                        break;
                    default:
                        scaffold(c);
                }
            }
            if (c.corners() == 0) {
                for (int i = 0; i < 3; i++) {
                    c.corner(0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, Carpentry.PLANK, 9f, Carpentry.dye(OAK, 1f), 0f);
                }
            }
            return c.mesh();
        });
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

    private static void quad(Carpentry c, float[] a, float[] b, float[] d, float[] e, float nx, float ny, float nz, float kind, float[] rgb, float worn) {
        float[][] p = {a, b, d, a, d, e};
        for (float[] o : p) {
            c.corner(o[0], o[1], o[2], nx, ny, nz, o[0] + o[2], o[1], kind, o[1], rgb, worn);
        }
    }

    /** A point of a wall: along it, up, and out of it; the walls 0 front, 1 back, 2 and 3 the ends at +x and -x. */
    private static float[] on(int wall, float u, float y, float out) {
        return wall == 0 ? v(u, y, HZ + out) : wall == 1 ? v(u, y, -HZ - out) : wall == 2 ? v(HX + out, y, u) : v(-HX - out, y, u);
    }

    private static float[] face(int wall, float k) {
        return wall == 0 ? v(0f, 0f, k) : wall == 1 ? v(0f, 0f, -k) : wall == 2 ? v(k, 0f, 0f) : v(-k, 0f, 0f);
    }

    /** A squared timber let into a wall, from (u0, y0) to (u1, y1). */
    private static void timber(Carpentry c, int wall, float u0, float y0, float u1, float y1, float wide, float proud, float[] rgb, float own) {
        float[] a = on(wall, u0, y0, 0.005f), b = on(wall, u1, y1, 0.005f);
        float dx = (b[0] - a[0]) / 2f, dy = (b[1] - a[1]) / 2f, dz = (b[2] - a[2]) / 2f, l = Math.max(1e-4f, (float) Math.sqrt(dx * dx + dy * dy + dz * dz));
        float[] n = face(wall, 1f);
        float sx = (dy * n[2] - dz * n[1]) / l, sy = (dz * n[0] - dx * n[2]) / l, sz = (dx * n[1] - dy * n[0]) / l;
        c.beam((a[0] + b[0]) / 2f, (a[1] + b[1]) / 2f, (a[2] + b[2]) / 2f, v(sx * wide, sy * wide, sz * wide), v(dx, dy, dz), face(wall, proud), own, rgb);
    }

    /** Stones laid in courses along all four walls, from one height to another. */
    private static void courses(Carpentry c, float low, float high, int rows, float out, float long1, float[][] holes, float soot, int salt) {
        for (int r = 0; r < rows; r++) {
            float half = (high - low) / rows / 2f, y = low + half * (2 * r + 1), black = soot * smooth((y - 0.3f) / 1.3f);
            for (int wall = 0; wall < 4; wall++) {
                float side = wall < 2 ? HX : HZ, from = -side - (wall < 2 ? out : 0f), to = -from;
                int n = Math.max(3, Math.round((to - from) / long1));
                float shift = r % 2 == 0 ? 0f : 0.5f;
                for (int k = 0; k < n + (r % 2); k++) {
                    float u0 = Math.max(from, from + (to - from) * (k - shift) / n), u1 = Math.min(to, from + (to - from) * (k + 1 - shift) / n), h = hash(k + 31 * wall, r + salt, 801);
                    if (holes != null && wall == 0) {
                        boolean gone = false;
                        for (float[] o : holes) {
                            if (y + half > o[2] && y - half < o[3] && u1 > o[0] && u0 < o[1]) {
                                // Cut back to the opening.
                                float left = o[0] - u0, right = u1 - o[1];
                                if (left > right) {
                                    u1 = o[0];
                                } else {
                                    u0 = o[1];
                                }
                                gone |= u1 - u0 < 0.05f;
                            }
                        }
                        if (gone) {
                            continue;
                        }
                    }
                    float[] m = on(wall, (u0 + u1) / 2f, y, out / 2f - 0.10f + 0.022f * h), t = face(wall, out / 2f + 0.10f), a = wall < 2 ? v((u1 - u0) / 2f * 0.985f, 0f, 0f) : v(0f, 0f, (u1 - u0) / 2f * 0.985f);
                    c.block(m[0], m[1], m[2], a, v(0f, half * 0.965f, 0f), t, h, Carpentry.dye(h < 0.3f ? WARM : GREY, (0.80f + 0.34f * hash(k, r + wall * 9, 802)) * (1f - 0.75f * black)));
                }
            }
        }
    }

    private static void walls(Carpentry c, int style, int v, float soot) {
        float top = eaves(style) + 0.14f;
        float[] d = door(style);
        float[][] holes = {{d[0] - d[3], d[0] + d[3], d[1], d[2]}};
        if (style == 1) {
            float[][] w = windows(style);
            holes = new float[][]{{d[0] - d[3] - 0.02f, d[0] + d[3] + 0.02f, d[1], d[2]}, {w[0][0] - GW, w[0][0] + GW, w[0][1] - GH, w[0][1] + GH}, {w[1][0] - GW, w[1][0] + GW, w[1][1] - GH, w[1][1] + GH}};
            courses(c, -0.9f, 0.1f, 2, 0.16f, 0.62f, null, soot, 5 + v);
            courses(c, 0.1f, top, 9, 0.07f, 0.48f, holes, soot, 20 + v);
            for (int k = 0; k < 4; k++) {
                // Dressed stones at the corners, long and short by turns.
                float ex = (k & 1) == 0 ? -1f : 1f, ez = (k & 2) == 0 ? -1f : 1f;
                for (int r = 0; r < 7; r++) {
                    float y = 0.1f + (top - 0.1f) * (r + 0.5f) / 7f, h = hash(k, r, 803), a = r % 2 == 0 ? 0.24f : 0.15f, b = r % 2 == 0 ? 0.15f : 0.24f;
                    c.block(ex * (HX + 0.10f - a), y, ez * (HZ + 0.10f - b), v(a, 0f, 0f), v(0f, (top - 0.1f) / 14f * 0.96f, 0f), v(0f, 0f, b), h, Carpentry.dye(0xCAC4B6, (0.90f + 0.16f * h) * (1f - 0.7f * soot * smooth((y - 0.3f) / 1.3f))));
                }
            }
            // The gables go on up in stone.
            for (int r = 0; r < 6; r++) {
                float y0 = top + (ridge(1) - top - 0.12f) * r / 6f, y1 = top + (ridge(1) - top - 0.12f) * (r + 1) / 6f, wide = HZ * (1f - (r + 0.5f) / 6.2f);
                int n = Math.max(1, Math.round(wide * 2f / 0.5f));
                for (int k = 0; k < n && soot == 0f; k++) {
                    for (int e = -1; e <= 1; e += 2) {
                        float h = hash(k, r * 2 + e, 804);
                        c.block(e * (HX - 0.08f), (y0 + y1) / 2f, -wide + 2f * wide * (k + 0.5f) / n, v(0f, 0f, wide / n * 0.98f), v(0f, (y1 - y0) / 2f * 0.97f, 0f), v(0.13f, 0f, 0f), h, Carpentry.dye(h < 0.3f ? WARM : GREY, 0.80f + 0.30f * h));
                    }
                }
            }
        } else if (style == 2) {
            reedWalls(c, v, soot, d);
        } else if (style == 3) {
            logWalls(c, v, soot, d, top);
        } else {
            framed(c, v, soot, d, top);
        }
        // Dark behind the door, its posts and head.
        float[] oak = Carpentry.dye(OAK, soot > 0f ? 0.4f : 0.96f);
        float z = d[4];
        quad(c, v(d[0] - d[3], d[1], z), v(d[0] + d[3], d[1], z), v(d[0] + d[3], d[2], z), v(d[0] - d[3], d[2], z), 0f, 0f, 1f, Carpentry.CAP + 0.4f, Carpentry.dye(INSIDE, 1f), 0f);
        for (int e = -1; e <= 1; e += 2) {
            c.beam(d[0] + (d[3] + 0.06f) * e, (d[1] + d[2]) / 2f, z + 0.01f, v(0.062f, 0f, 0f), v(0f, (d[2] - d[1]) / 2f, 0f), v(0f, 0f, 0.075f), 0.4f, oak);
        }
        c.beam(d[0], d[2] + 0.065f, z + 0.02f, v(0f, 0.070f, 0f), v(d[3] + 0.17f, 0f, 0f), v(0f, 0f, 0.085f), 0.4f, oak);
        if (style != 2) {
            c.block(d[0], d[1] * 0.30f - 0.05f, z + 0.30f, v(d[3] + 0.16f, 0f, 0f), v(0f, d[1] * 0.38f + 0.05f, 0f), v(0f, 0f, 0.24f), 0.5f, Carpentry.dye(0xC0BAAC, 1f));
            c.block(d[0] + 0.04f, -0.06f, z + 0.70f, v(d[3] + 0.06f, 0f, 0f), v(0f, 0.12f, 0f), v(0f, 0f, 0.20f), 0.2f, Carpentry.dye(GREY, 0.95f));
        }
        for (float[] w : windows(style)) {
            window(c, w, soot);
        }
        if (style != 2) {
            stack(c, style, v, soot);
        }
    }

    /** Posts, plates, rails and braces over daub, on a stone footing. */
    private static void framed(Carpentry c, int v, float soot, float[] d, float top) {
        float base = 0.34f;
        courses(c, -0.9f, base, 3, 0.09f, 0.52f, null, soot * 0.5f, 40 + v);
        float[] clay = Carpentry.dye(DAUB[v], 1f);
        for (int w = 0; w < 4; w++) {
            float side = w < 2 ? HX : HZ;
            float[] n = face(w, 1f);
            int cols = 6, rows = 4;
            for (int i = 0; i < cols; i++) {
                for (int j = 0; j < rows; j++) {
                    float u0 = -side + 2f * side * i / cols, u1 = -side + 2f * side * (i + 1) / cols, y0 = base + (top - base) * j / rows, y1 = base + (top - base) * (j + 1) / rows;
                    quad(c, on(w, u0, y0, 0f), on(w, u1, y0, 0f), on(w, u1, y1, 0f), on(w, u0, y1, 0f), n[0], n[1], n[2], PLASTER + 0.1f + 0.2f * v, clay, soot);
                }
            }
        }
        float t = 0.078f, proud = 0.036f, low = base + 0.76f, shade = soot > 0f ? 0.35f : 1f;
        for (int w = 0; w < 4; w++) {
            boolean long1 = w < 2;
            float side = long1 ? HX : HZ, mid = long1 ? 0.55f : 0.60f;
            float[] posts = long1 ? new float[]{-side + 0.05f, -mid, mid, side - 0.05f} : new float[]{-side + 0.05f, mid, side - 0.05f};
            float[] rgb = Carpentry.dye(OAK, 0.96f * shade), pale = Carpentry.dye(OAK, 1.08f * shade);
            for (int k = 0; k < posts.length; k++) {
                timber(c, w, posts[k], base, posts[k], top, t, proud, k % 2 == 0 ? rgb : pale, 0.2f * k + 0.05f * w);
            }
            timber(c, w, -side - 0.03f, base + 0.07f, side + 0.03f, base + 0.07f, t, proud + 0.008f, rgb, 0.3f);
            timber(c, w, -side - 0.03f, top - 0.12f, side + 0.03f, top - 0.12f, t, proud + 0.008f, rgb, 0.6f);
            for (int e = -1; e <= 1; e += 2) {
                float near = long1 ? mid * e : mid, far = (side - 0.05f) * e, lo = base + 0.14f, hi = top - 0.19f;
                if (long1 || e < 0) {
                    timber(c, w, near, low, far, low, t * 0.85f, proud - 0.006f, pale, 0.5f);
                }
                switch (v) {
                    case 0:
                        timber(c, w, far, lo, near + (far - near) * 0.35f, low, t * 0.75f, proud - 0.010f, pale, 0.1f);
                        timber(c, w, far, hi, far * 0.72f + near * 0.28f, hi - 0.50f, t * 0.75f, proud - 0.010f, pale, 0.7f);
                        break;
                    case 1:
                        timber(c, w, far, lo, near, low, t * 0.7f, proud - 0.010f, pale, 0.1f);
                        timber(c, w, near, lo, far, low, t * 0.7f, proud - 0.014f, pale, 0.7f);
                        break;
                    case 2:
                        for (int k = 1; k < 5; k++) {
                            float u = near + (far - near) * k / 5f;
                            timber(c, w, u, lo, u, low, t * 0.6f, proud - 0.010f, pale, 0.2f * k);
                        }
                        break;
                    default:
                        for (int k = 0; k < 3; k++) {
                            timber(c, w, near + (far - near) * (k + 0.2f) / 3f, low, near + (far - near) * (k + 0.9f) / 3f, lo, t * 0.6f, proud - 0.010f, pale, 0.3f * k);
                        }
                }
                for (float y : new float[]{base + 0.07f, low, top - 0.12f}) {
                    // Pegs where they meet.
                    float[] a = on(w, far - 0.02f * e, y, proud), b = on(w, far - 0.02f * e, y, proud + 0.022f);
                    c.log(a[0], a[1], a[2], b[0], b[1], b[2], 0.024f, 0.018f, Carpentry.PLANK, 0.4f, Carpentry.dye(0x6A5844, shade), 0f, 0f, 0f);
                }
            }
        }
    }

    /** Rods woven between stakes, on a floor that stands on piles. */
    private static void reedWalls(Carpentry c, int v, float soot, float[] d) {
        float floor = 0.74f, top = eaves(2) + 0.25f, shade = soot > 0f ? 0.35f : 1f;
        float[] pole = Carpentry.dye(0xA8987C, shade), clay = Carpentry.dye(0xA89470, 0.72f);
        for (int k = 0; k < 8; k++) {
            float x = (k % 4 - 1.5f) / 1.5f * (HX - 0.08f), z = k < 4 ? -HZ + 0.06f : HZ - 0.06f;
            c.log(x, -1.0f, z, x, floor, z, 0.125f, 0.115f, Carpentry.PILE, 0.12f * k, pole, 0f, 0.004f, -99f);
        }
        for (int k = 0; k < 9; k++) {
            float h = hash(k, v, 811);
            c.beam(0f, floor - 0.02f, -HZ - 0.22f + (2f * HZ + 0.44f) * (k + 0.5f) / 9f, v(0f, 0f, (HZ + 0.22f) / 9f * 0.95f), v(HX + 0.24f, 0f, 0f), v(0f, 0.045f, 0f), h, Carpentry.dye(BOARD, (0.82f + 0.3f * h) * shade));
        }
        for (int w = 0; w < 4; w++) {
            float side = (w < 2 ? HX : HZ) - 0.06f;
            float[] n = face(w, 1f);
            quad(c, on(w, -side, floor, -0.10f), on(w, side, floor, -0.10f), on(w, side, top, -0.10f), on(w, -side, top, -0.10f), n[0], n[1], n[2], PLASTER + 0.5f, clay, soot);
            int stakes = w < 2 ? 9 : 7, rows = 17;
            for (int k = 0; k < stakes; k++) {
                float u = -side + 2f * side * k / (stakes - 1f);
                float[] a = on(w, u, floor, -0.06f), b = on(w, u, top, -0.06f);
                c.log(a[0], a[1], a[2], b[0], b[1], b[2], 0.036f, 0.030f, Carpentry.PILE, 0.1f * k, pole, 0f, 0f, -99f);
            }
            for (int r = 0; r < rows; r++) {
                float y = floor + 0.07f + (top - floor - 0.10f) * r / (rows - 1f);
                for (int k = 0; k < stakes - 1; k++) {
                    float u0 = -side + 2f * side * k / (stakes - 1f), u1 = -side + 2f * side * (k + 1) / (stakes - 1f), h = hash(k + 20 * w, r + v * 30, 812);
                    if (w == 0 && u1 > d[0] - d[3] - 0.02f && u0 < d[0] + d[3] + 0.02f && y < d[2]) {
                        if (u0 >= d[0] - d[3] && u1 <= d[0] + d[3]) {
                            continue;
                        }
                        u0 = u0 < d[0] - d[3] ? u0 : d[0] + d[3];
                        u1 = u1 > d[0] + d[3] ? u1 : d[0] - d[3];
                    }
                    // Before one stake and behind the next.
                    float in = ((k + r) % 2 == 0 ? 1f : -1f) * 0.036f, off = -0.055f;
                    float[] a = on(w, u0, y, off + in), b = on(w, u1, y + 0.02f * (h - 0.5f), off - in);
                    c.log(a[0], a[1], a[2], b[0], b[1], b[2], 0.040f, 0.038f, Carpentry.PILE, h, Carpentry.dye(v == 0 ? 0xC2AC82 : 0xB6A27C, (0.78f + 0.36f * h) * shade), 0f, 0f, -99f);
                }
            }
        }
    }

    /** Round logs notched over one another at the corners, moss in the chinks. */
    private static void logWalls(Carpentry c, int v, float soot, float[] d, float top) {
        courses(c, -0.9f, 0.28f, 2, 0.14f, 0.6f, null, soot * 0.5f, 60 + v);
        float shade = soot > 0f ? 0.32f : 1f, r = 0.165f;
        int rows = 7;
        float step = (top - 0.30f) / rows;
        for (int w = 0; w < 4; w++) {
            float[] n = face(w, 1f);
            float side = w < 2 ? HX : HZ;
            quad(c, on(w, -side, 0.25f, 0f), on(w, side, 0.25f, 0f), on(w, side, top, 0f), on(w, -side, top, 0f), n[0], n[1], n[2], PLASTER + 0.5f, Carpentry.dye(0x6A5A48, shade), 0f);
        }
        for (int i = 0; i < rows; i++) {
            float y = 0.30f + r + step * i;
            for (int e = -1; e <= 1; e += 2) {
                float h = hash(i, e, 821), g = hash(i, e + 7, 821);
                float[] rgb = Carpentry.dye(LOGS, (0.86f + 0.26f * h) * (v == 0 ? 1f : 0.90f) * shade), two = Carpentry.dye(LOGS, (0.86f + 0.26f * g) * (v == 0 ? 1f : 0.90f) * shade), cut = Carpentry.dye(0xD0B48A, shade);
                float[][] runs = e > 0 && y > d[1] && y < d[2] + r ? new float[][]{{-HX - 0.26f, d[0] - d[3] - 0.03f}, {d[0] + d[3] + 0.03f, HX + 0.26f}} : new float[][]{{-HX - 0.26f, HX + 0.26f}};
                for (float[] q : runs) {
                    c.log(q[0], y, e * HZ, q[1], y, e * HZ, r, r * 0.95f, Carpentry.PILE, h, rgb, 0f, 0f, -99f);
                }
                c.log(e * HX, y + step * 0.5f, -HZ - 0.26f, e * HX, y + step * 0.5f, HZ + 0.26f, r, r * 0.95f, Carpentry.PILE, g, two, 0f, 0f, -99f);
                for (int f = -1; f <= 1; f += 2) {
                    c.log(f * (HX + 0.255f), y, e * HZ, f * (HX + 0.268f), y, e * HZ, r * 0.86f, r * 0.84f, Carpentry.PLANK, h, cut, 0f, 0f, 0f);
                    c.log(e * HX, y + step * 0.5f, f * (HZ + 0.255f), e * HX, y + step * 0.5f, f * (HZ + 0.268f), r * 0.86f, r * 0.84f, Carpentry.PLANK, g, cut, 0f, 0f, 0f);
                }
                for (int k = 0; k < 12 && soot == 0f && i > 0; k++) {
                    float x = -HX + 2f * HX * (k + hash(k, i * 2 + e, 822)) / 12f, yy = y - step * 0.5f;
                    if (e > 0 && Math.abs(x - d[0]) < d[3] + 0.15f) {
                        continue;
                    }
                    c.log(x - 0.10f, yy, e * (HZ + 0.105f), x + 0.12f, yy, e * (HZ + 0.105f), 0.034f, 0.022f, Carpentry.ROPE, 0.4f, Carpentry.dye(0x8C9A5C, 1f), 0f, 0f, 0f);
                }
            }
        }
    }

    private static void window(Carpentry c, float[] w, float soot) {
        boolean side = w[3] > 0f;
        float x = w[0], y = w[1], z = w[2];
        // Across it and out of it.
        float ax = side ? 0f : 1f, az = side ? -1f : 0f, nx = side ? 1f : 0f, nz = side ? 0f : 1f, shade = soot > 0f ? 0.35f : 1f;
        float[] oak = Carpentry.dye(OAK, 1.02f * shade), lead = Carpentry.dye(LEAD, shade);
        float ox = x + nx * 0.012f, oz = z + nz * 0.012f;
        quad(c, v(ox - ax * GW, y - GH, oz - az * GW), v(ox + ax * GW, y - GH, oz + az * GW), v(ox + ax * GW, y + GH, oz + az * GW), v(ox - ax * GW, y + GH, oz - az * GW), nx, 0f, nz, Carpentry.CAP + 0.4f, Carpentry.dye(soot > 0f ? INSIDE : GLASS, 1f), 0f);
        ox += nx * 0.012f;
        oz += nz * 0.012f;
        for (int k = -2; k <= 2 && soot == 0f; k++) {
            for (int e = -1; e <= 1; e += 2) {
                float u = 0.105f * k;
                c.log(ox + ax * (u - 0.06f * e), y - GH, oz + az * (u - 0.06f * e), ox + ax * (u + 0.06f * e), y + GH, oz + az * (u + 0.06f * e), 0.008f, 0.008f, Carpentry.CAP, 0.4f, lead, 0f, 0f, 0f);
            }
        }
        c.beam(ox, y, oz, v(ax * 0.022f, 0f, az * 0.022f), v(0f, GH, 0f), v(nx * 0.022f, 0f, nz * 0.022f), 0.4f, oak);
        for (int e = -1; e <= 1; e += 2) {
            c.beam(ox + ax * (GW + 0.02f) * e, y, oz + az * (GW + 0.02f) * e, v(ax * 0.036f, 0f, az * 0.036f), v(0f, GH + 0.04f, 0f), v(nx * 0.040f, 0f, nz * 0.040f), 0.3f, oak);
        }
        c.beam(ox + nx * 0.03f, y - GH - 0.05f, oz + nz * 0.03f, v(0f, 0.036f, 0f), v(ax * (GW + 0.10f), 0f, az * (GW + 0.10f)), v(nx * 0.075f, 0f, nz * 0.075f), 0.6f, oak);
        c.beam(ox, y + GH + 0.05f, oz, v(0f, 0.042f, 0f), v(ax * (GW + 0.09f), 0f, az * (GW + 0.09f)), v(nx * 0.055f, 0f, nz * 0.055f), 0.6f, oak);
    }

    /** Both shutters of every window, closed so far. */
    private static void shutters(Carpentry c, int style, float shut) {
        for (float[] w : windows(style)) {
            boolean side = w[3] > 0f;
            float ax = side ? 0f : 1f, az = side ? -1f : 0f, nx = side ? 1f : 0f, nz = side ? 0f : 1f;
            for (int e = -1; e <= 1; e += 2) {
                // From flat against the wall round to flat against the window.
                double a = Math.PI * shut;
                float dx = ax * e * cos(a) + nx * sin(a), dz = az * e * cos(a) + nz * sin(a), px = -dz, pz = dx;
                float hx = w[0] + ax * (GW + 0.055f) * e + nx * 0.065f, hz = w[2] + az * (GW + 0.055f) * e + nz * 0.065f, half = (GW + 0.035f) / 2f;
                for (int k = 0; k < 3; k++) {
                    float at = half * 2f * (k + 0.5f) / 3f, h = hash(k, e, 831);
                    c.beam(hx + dx * at, w[1], hz + dz * at, v(dx * half / 3f * 0.95f, 0f, dz * half / 3f * 0.95f), v(0f, GH + 0.03f, 0f), v(px * 0.014f, 0f, pz * 0.014f), h, Carpentry.dye(0x94806A, 0.88f + 0.22f * h));
                }
                for (int k = -1; k <= 1; k += 2) {
                    for (int f = -1; f <= 1; f += 2) {
                        c.beam(hx + dx * half + px * 0.022f * f, w[1] + 0.19f * k, hz + dz * half + pz * 0.022f * f, v(0f, 0.028f, 0f), v(dx * half * 0.94f, 0f, dz * half * 0.94f), v(px * 0.010f, 0f, pz * 0.010f), 0.4f, Carpentry.dye(0x7A684E, 1f));
                    }
                }
            }
        }
    }

    private static void leaf(Carpentry c, int style) {
        float[] d = door(style);
        float wide = d[3] * 2f, high = d[2] - d[1];
        float[] iron = Carpentry.dye(IRON, 1f);
        if (style == 2) {
            // A hurdle.
            for (int k = 0; k < 8; k++) {
                float x = 0.03f + (wide - 0.06f) * k / 7f;
                c.log(x, 0.02f, 0f, x, high - 0.02f, 0f, 0.030f, 0.026f, Carpentry.PILE, 0.1f * k, Carpentry.dye(0xB8A482, 1f), 0f, 0f, -99f);
            }
            for (int r = 0; r < 12; r++) {
                float y = 0.08f + (high - 0.16f) * r / 11f;
                for (int k = 0; k < 7; k++) {
                    float x0 = 0.03f + (wide - 0.06f) * k / 7f, x1 = 0.03f + (wide - 0.06f) * (k + 1) / 7f, in = ((k + r) % 2 == 0 ? 1f : -1f) * 0.030f;
                    c.log(x0, y, in, x1, y, -in, 0.028f, 0.026f, Carpentry.PILE, hash(k, r, 841), Carpentry.dye(0xC8B288, 0.84f + 0.3f * hash(k, r, 842)), 0f, 0f, -99f);
                }
            }
            return;
        }
        for (int k = 0; k < 4; k++) {
            float h = hash(k, style, 843);
            c.beam(wide * (k + 0.5f) / 4f, high / 2f, 0f, v(wide / 8f * 0.95f, 0f, 0f), v(0f, high / 2f - 0.01f, 0f), v(0f, 0f, 0.030f), h, Carpentry.dye(0x9A7C5A, 0.84f + 0.28f * h));
        }
        for (int f = -1; f <= 1; f += 2) {
            for (int k = 0; k < 2; k++) {
                float y = high * (0.20f + 0.58f * k);
                c.beam(wide * 0.38f, y, 0.036f * f, v(0f, 0.030f, 0f), v(wide * 0.36f, 0f, 0f), v(0f, 0f, 0.008f), 0.4f, iron);
                c.log(wide * 0.76f, y, 0.040f * f, wide * 0.76f, y, 0.052f * f, 0.044f, 0.030f, Carpentry.CAP, 0.4f, iron, 0f, 0f, 0f);
                for (int i = 0; i < 3; i++) {
                    c.log(wide * (0.10f + 0.22f * i), y, 0.040f * f, wide * (0.10f + 0.22f * i), y, 0.060f * f, 0.018f, 0.010f, Carpentry.CAP, 0.4f, Carpentry.dye(LEAD, 1f), 0f, 0f, 0f);
                }
            }
            for (int k = 0; k < 8; k++) {
                float a = k * 0.785f, b = a + 0.785f, x = wide * 0.84f, y = high * 0.50f;
                c.log(x + 0.055f * cos(a), y + 0.055f * sin(a), 0.048f * f, x + 0.055f * cos(b), y + 0.055f * sin(b), 0.048f * f, 0.011f, 0.011f, Carpentry.CAP, 0.4f, Carpentry.dye(0xC8A85C, 1f), 0f, 0f, 0f);
            }
        }
    }

    private static void stack(Carpentry c, int style, int v, float soot) {
        float x = chimney(v), z = -0.30f, low = eaves(style) - 0.1f, high = 5.02f, half = 0.255f;
        int rows = 11;
        for (int r = 0; r < rows; r++) {
            float y = low + (high - low) * (r + 0.5f) / rows, t = (high - low) / rows / 2f;
            for (int k = 0; k < 4; k++) {
                float h = hash(k, r + 11 * v, 851);
                // Two stones to a course each way, breaking joint.
                boolean along = r % 2 == 0;
                float sx = (k & 1) == 0 ? -0.5f : 0.5f, sz = (k & 2) == 0 ? -0.5f : 0.5f;
                c.block(x + sx * half + 0.008f * h, y, z + sz * half, v(half * (along ? 0.55f : 0.49f), 0f, 0f), v(0f, t * 0.95f, 0f), v(0f, 0f, half * (along ? 0.49f : 0.55f)), h, Carpentry.dye(h < 0.3f ? WARM : GREY, (0.72f + 0.34f * h) * (1f - 0.5f * soot)));
            }
        }
        c.block(x, high + 0.04f, z, v(half + 0.06f, 0f, 0f), v(0f, 0.05f, 0f), v(0f, 0f, half + 0.06f), 0.4f, Carpentry.dye(0xC0B8AA, 0.9f));
        c.turned(x, high + 0.08f, z, new float[]{0.145f, 0.13f, 0.12f, 0.145f, 0.11f, 0.10f}, new float[]{0f, 0.06f, 0.20f, 0.25f, 0.25f, 0.10f}, 12, Carpentry.CAP + 0.4f, Carpentry.dye(0xB8785A, 0.95f), 0f);
    }

    // --------------------------------------------------------------- the roofs

    private static boolean in(int piece, int which) {
        return piece < 0 || piece == which;
    }

    private static void roof(Carpentry c, int style, int v, int piece) {
        if (style == 1) {
            slates(c, v, piece);
        } else if (style == 3) {
            turf(c, v, piece);
        } else {
            thatch(c, style, v, piece);
        }
    }

    /** A point of a hipped roof of straw: so far round it, 0..1, and up it, 0 the eaves .. 1 the ridge. */
    private static float[] hip(int style, double round, float t, float out) {
        float a = HX + (style == 2 ? 0.50f : 0.38f), b = HZ + (style == 2 ? 0.52f : 0.38f), low = eaves(style), high = ridge(style);
        float ra = HX * (style == 2 ? 0.52f : 0.60f), q = (float) Math.pow(1f - t, 0.94);
        float hx = ra + (a - ra) * q + out, hz = 0.05f + (b - 0.05f) * q + out;
        // A rectangle with its corners well rounded, walked at an even pace.
        double w = round * 2 * Math.PI, co = Math.cos(w), si = Math.sin(w), p = 2.0 / (4.2 - 1.6 * t);
        float x = hx * (float) (Math.signum(co) * Math.pow(Math.abs(co), p)), z = hz * (float) (Math.signum(si) * Math.pow(Math.abs(si), p));
        return v(x, low + (high - low) * t + 0.05f * sin(Math.PI * t), z);
    }

    private static void thatch(Carpentry c, int style, int v, int piece) {
        int n = 96, courses = style == 2 ? 4 : 5, fine = 4, rgb = style == 2 ? REED[v] : THATCH[v];
        float thick = style == 2 ? 0.34f : 0.26f;
        float mid = eaves(style) + 0.6f;
        for (int i = 0; i < n; i++) {
            if (!in(piece, i * PIECES / n)) {
                continue;
            }
            double r0 = i / (double) n, r1 = (i + 1.0) / n;
            float h = hash(i, v, 861);
            for (int k = 0; k < courses; k++) {
                float from = k / (float) courses, to = Math.min(1f, (k + 1.12f) / courses);
                float[] shade = Carpentry.dye(rgb, 0.90f + 0.14f * hash(i / 3, k, 862)), dark = Carpentry.dye(rgb, 0.56f);
                float rag = 0.035f * (h - 0.5f), rag1 = 0.035f * (hash(i + 1, v, 861) - 0.5f);
                for (int j = 0; j < fine; j++) {
                    // Each course stands off at its foot over the one below.
                    float t0 = from + (to - from) * j / fine, t1 = from + (to - from) * (j + 1f) / fine, o0 = 0.075f * (1f - j / (float) fine), o1 = 0.075f * (1f - (j + 1f) / fine);
                    strip(c, hip(style, r0, t0 + (j == 0 ? rag : 0f), o0), hip(style, r1, t0 + (j == 0 ? rag1 : 0f), o0), hip(style, r1, t1, o1), hip(style, r0, t1, o1), mid, i, t0, t1, shade);
                }
                // The cut ends under it.
                float[] a = hip(style, r0, from + rag, 0.075f), b = hip(style, r1, from + rag1, 0.075f), d = hip(style, r1, from + rag1, k == 0 ? 0f : -0.03f), e = hip(style, r0, from + rag, k == 0 ? 0f : -0.03f);
                if (k == 0) {
                    float[] la = v(a[0] * 0.985f, a[1] - thick, a[2] * 0.985f), lb = v(b[0] * 0.985f, b[1] - thick, b[2] * 0.985f), ua = v(a[0] * 0.78f, a[1] - thick + 0.10f, a[2] * 0.72f), ub = v(b[0] * 0.78f, b[1] - thick + 0.10f, b[2] * 0.72f);
                    strip(c, la, lb, b, a, mid, i, 0f, 0.1f, Carpentry.dye(rgb, 0.80f));
                    float[][] q = {ua, ub, lb, ua, lb, la};
                    for (float[] p : q) {
                        c.corner(p[0], p[1], p[2], 0f, -1f, 0f, p[1], i * 0.05f, STRAW + 0.4f, 9f, dark, 0f);
                    }
                } else {
                    strip(c, e, d, b, a, mid, i, from, from + 0.02f, dark);
                }
            }
            for (int k = 0; k < 2; k++) {
                // Straws that stand out from the eaves.
                float g = hash(i * 2 + k, v, 863);
                float[] a = hip(style, r0 + (r1 - r0) * g, 0f, 0.05f), b = hip(style, r0 + (r1 - r0) * g, 0f, 0.13f);
                c.log(a[0], a[1] - thick * (0.3f + 0.6f * g), a[2], b[0], a[1] - thick - 0.05f - 0.08f * g, b[2], 0.017f, 0.006f, Carpentry.ROPE, g, Carpentry.dye(rgb, 0.85f + 0.25f * g), 0f, 0f, 0f);
            }
        }
        float ra = HX * (style == 2 ? 0.52f : 0.60f), y = ridge(style);
        if (in(piece, 1)) {
            // A roll along the ridge, pegged down crosswise with hazel.
            float[] roll = Carpentry.dye(rgb, 1.04f), hazel = Carpentry.dye(0xA08A68, 1f);
            c.log(-ra - 0.12f, y + 0.02f, 0f, ra + 0.12f, y + 0.02f, 0f, 0.17f, 0.17f, STRAW, 0.3f, roll, 0f, 0.002f, 0f);
            int m = 7;
            for (int e = -1; e <= 1; e += 2) {
                float z0 = 0.17f * e, z1 = 0.46f * e, y0 = y + 0.05f, y1 = y - 0.52f;
                for (int k = 0; k < m; k++) {
                    float x0 = -ra + 2f * ra * k / m, x1 = -ra + 2f * ra * (k + 1) / m;
                    c.log(x0, y0, z0, x1, y1, z1 + 0.05f * e, 0.015f, 0.015f, Carpentry.PILE, 0.4f, hazel, 0f, 0f, -99f);
                    c.log(x0, y1, z1 + 0.05f * e, x1, y0, z0, 0.015f, 0.015f, Carpentry.PILE, 0.4f, hazel, 0f, 0f, -99f);
                }
                for (float[] q : new float[][]{{y0, z0}, {y1, z1 + 0.05f * e}}) {
                    c.log(-ra - 0.05f, q[0], q[1], ra + 0.05f, q[0], q[1], 0.018f, 0.018f, Carpentry.PILE, 0.6f, hazel, 0f, 0f, -99f);
                }
            }
        }
    }

    /** A strip of straw between two lines round a roof; smooth across from one strip to the next. */
    private static void strip(Carpentry c, float[] a, float[] b, float[] d, float[] e, float mid, int i, float t0, float t1, float[] rgb) {
        float ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2], vx = e[0] - a[0], vy = e[1] - a[1], vz = e[2] - a[2];
        float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx, l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (l < 1e-7f) {
            vx = d[0] - b[0];
            vy = d[1] - b[1];
            vz = d[2] - b[2];
            nx = uy * vz - uz * vy;
            ny = uz * vx - ux * vz;
            nz = ux * vy - uy * vx;
            l = Math.max(1e-7f, (float) Math.sqrt(nx * nx + ny * ny + nz * nz));
        }
        l = nx * a[0] + ny * (a[1] - mid) + nz * a[2] < 0f ? -l : l;
        float[][] p = {a, b, d, a, d, e};
        float[] s = {i, i + 1, i + 1, i, i + 1, i}, t = {t0, t0, t1, t0, t1, t1};
        for (int k = 0; k < 6; k++) {
            c.corner(p[k][0], p[k][1], p[k][2], nx / l, ny / l, nz / l, t[k] * 3f, s[k] * 0.014f, STRAW + 0.4f, 9f, rgb, 0f);
        }
    }

    private static void slates(Carpentry c, int v, int piece) {
        float low = eaves(1) - 0.02f, high = ridge(1), run = HZ + 0.34f, slope = (high - low) / run, along = HX + 0.30f;
        int rows = 11, n = 17;
        for (int e = -1; e <= 1; e += 2) {
            for (int r = 0; r < rows; r++) {
                for (int k = 0; k < n; k++) {
                    if (!in(piece, (e > 0 ? 4 : 0) + Math.min(3, k * 4 / n))) {
                        continue;
                    }
                    float h = hash(k + 20 * r, e + 2 * v, 871), out = run * (r + 0.52f) / rows, x = -along + 2f * along * (k + (r % 2 == 0 ? 0.35f : 0.65f)) / n, half = run / rows * 0.74f;
                    c.block(x, high - out * slope + 0.045f + 0.014f * h, out * e, v(along / n * 0.965f, 0f, 0f), v(0f, -half * slope, half * e), v(0f, 0.015f, 0.015f * slope * e), h, Carpentry.dye(SLATE[v], 0.76f + 0.42f * h));
                }
            }
            for (int k = 0; k < 4; k++) {
                // Ends of the purlins under the verge.
                float q = 0.25f + 0.22f * k;
                if (in(piece, e > 0 ? 7 : 3)) {
                    c.beam(HX + 0.10f, high - run * q * slope - 0.10f, run * q * e, v(0f, 0.060f, 0f), v(0.17f, 0f, 0f), v(0f, 0f, 0.055f), 0.4f, Carpentry.dye(OAK, 0.9f));
                }
                if (in(piece, e > 0 ? 4 : 0)) {
                    c.beam(-HX - 0.10f, high - run * q * slope - 0.10f, run * q * e, v(0f, 0.060f, 0f), v(0.17f, 0f, 0f), v(0f, 0f, 0.055f), 0.4f, Carpentry.dye(OAK, 0.9f));
                }
            }
        }
        int m = 11;
        for (int k = 0; k < m && in(piece, 2); k++) {
            float h = hash(k, v, 872), x = -along + 2f * along * (k + 0.5f) / m;
            for (int e = -1; e <= 1; e += 2) {
                c.block(x, high + 0.045f, 0.085f * e, v(along / m * 0.98f, 0f, 0f), v(0f, -0.10f * slope * 0.75f, 0.10f * e), v(0f, 0.022f, 0.022f * e), h, Carpentry.dye(0xA8A49C, 0.84f + 0.24f * h));
            }
        }
    }

    private static void turf(Carpentry c, int v, int piece) {
        float low = eaves(3) - 0.06f, high = ridge(3), run = HZ + 0.50f, along = HX + 0.40f, slope = (high - low) / run;
        float[] soil = Carpentry.dye(0x8A7458, 1f), bark = Carpentry.dye(0xCFC4B0, 0.9f);
        int n = 16, m = 8;
        for (int e = -1; e <= 1; e += 2) {
            for (int i = 0; i < n; i++) {
                int which = (e > 0 ? 4 : 0) + i * 4 / n;
                if (!in(piece, which)) {
                    continue;
                }
                for (int j = 0; j < m; j++) {
                    for (int[] t : new int[][]{{0, 0}, {1, 0}, {1, 1}, {0, 0}, {1, 1}, {0, 1}}) {
                        float x = -along + 2f * along * (i + t[0]) / n, q = (j + t[1]) / (float) m, bump = 0.05f * hash(i + t[0], (j + t[1]) * e, 881);
                        c.corner(x, high - run * q * slope + 0.20f + bump - 0.08f * (1f - q) * (1f - q), run * q * e, 0.06f * (hash(i + t[0], j, 882) - 0.5f), 0.80f, 0.60f * e, x, q, Carpentry.SOIL + 0.2f + 0.3f * v, 9f, Carpentry.dye(v == 0 ? 0x969C78 : 0x9EA07C, 0.95f), 1f);
                    }
                }
                // Its edge at the eaves: earth, and birch bark under it, held by a log.
                float x0 = -along + 2f * along * i / n, x1 = -along + 2f * along * (i + 1) / n, z = run * e;
                quad(c, v(x0, low - 0.02f, z), v(x1, low - 0.02f, z), v(x1, low + 0.22f, z), v(x0, low + 0.22f, z), 0f, 0.2f, 0.98f * e, Carpentry.SOIL + 0.4f, soil, 0f);
                quad(c, v(x0, low - 0.03f, z + 0.03f * e), v(x1, low - 0.03f, z + 0.03f * e), v(x1, low - 0.06f, z * 0.72f), v(x0, low - 0.06f, z * 0.72f), 0f, -1f, 0f, Carpentry.CAP + 0.4f, bark, 0f);
                for (int k = 0; k < 22; k++) {
                    // Grass, and what has seeded itself in it.
                    float h = hash(i * 30 + k, e, 883), q = 0.03f + 0.97f * hash(i * 30 + k, e, 884), x = x0 + (x1 - x0) * h, a = h * 40f, y = high - run * q * slope + 0.20f;
                    c.leaf(x, y, run * q * e, cos(a), sin(a), 0.13f + 0.12f * h, 0.020f, 0.9f, 0.02f, h, Carpentry.dye(k % 3 == 0 ? 0xB0B08C : 0x92A078, 0.85f + 0.35f * h));
                    if (k == 7 && h > 0.35f) {
                        Monuments.ball(c, x, y + 0.20f, run * q * e, 0.034f, i % 2 == 0 ? 0xECDC78 : 0xF0ECE4);
                    }
                }
            }
            if (in(piece, e > 0 ? 5 : 1)) {
                c.log(-along - 0.05f, low + 0.06f, (run + 0.05f) * e, along + 0.05f, low + 0.06f, (run + 0.05f) * e, 0.085f, 0.080f, Carpentry.PILE, 0.4f, Carpentry.dye(LOGS, 0.95f), 0f, 0.003f, -99f);
            }
            for (int f = -1; f <= 1; f += 2) {
                if (in(piece, (e > 0 ? 4 : 0) + (f > 0 ? 3 : 0))) {
                    // Boards along the verge, crossing at the top; the gable behind them.
                    c.log(f * (along + 0.02f), high + 0.52f, -0.26f * e, f * (along + 0.02f), low - 0.02f, (run + 0.06f) * e, 0.085f, 0.085f, Carpentry.PLANK, 0.4f, Carpentry.dye(OAK, 1.05f), 0f, 0f, 0f);
                    float gx = f * (HX - 0.02f);
                    for (int k = 0; k < 5; k++) {
                        float z0 = HZ * k / 5f, z1 = HZ * (k + 1) / 5f, h = hash(k, e + 2 * f, 885), tall = (high - low) * (1f - (z0 + z1) / 2f / run);
                        c.beam(gx, low + tall / 2f, (z0 + z1) / 2f * e, v(0f, 0f, HZ / 10f * 0.96f), v(0f, tall / 2f + 0.1f, 0f), v(0.03f, 0f, 0f), h, Carpentry.dye(BOARD, 0.85f + 0.25f * h));
                    }
                }
            }
        }
    }

    /** The bare rafters, of new timber or what a fire has left of them. */
    private static void rafters(Carpentry c, int style, boolean burnt) {
        float low = eaves(style) + 0.02f, high = ridge(style) - 0.10f, hx = HX + 0.18f, hz = HZ + 0.24f, ridge = style == 0 || style == 2 ? HX * 0.58f : hx;
        int n = 8;
        for (int i = 0; i <= n; i++) {
            float x = -hx + 0.06f + (2f * hx - 0.12f) * i / n, top = Math.max(-ridge, Math.min(ridge, x));
            for (int e = -1; e <= 1; e += 2) {
                float h = hash(i, e, 891), k = burnt && hash(i, e + 5, 891) < 0.36f ? 0.30f + 0.4f * h : 1f;
                c.log(x, low, e * hz, x + (top - x) * k, low + (high - low) * k, e * hz * (1f - k), 0.072f, burnt && k < 1f ? 0.030f : 0.062f, burnt ? Carpentry.LOG : Carpentry.PILE, h, Carpentry.dye(burnt ? CHAR : FRESH, burnt ? 0.8f + 0.5f * h : 0.88f + 0.2f * h), 0f, 0.003f, burnt ? 0f : -99f);
                if (!burnt && i % 2 == 0 && e > 0) {
                    c.log(x + (top - x) * 0.45f, low + (high - low) * 0.45f, -hz * 0.55f, x + (top - x) * 0.45f, low + (high - low) * 0.45f, hz * 0.55f, 0.050f, 0.050f, Carpentry.PILE, h, Carpentry.dye(FRESH, 0.95f), 0f, 0f, -99f);
                }
            }
        }
        if (!burnt) {
            c.log(-ridge, high + 0.02f, 0f, ridge, high + 0.02f, 0f, 0.085f, 0.085f, Carpentry.PILE, 0.4f, Carpentry.dye(FRESH, 0.92f), 0f, 0f, -99f);
        } else {
            c.log(-ridge, high + 0.02f, 0f, -ridge * 0.2f, high - 0.18f, 0.04f, 0.085f, 0.040f, Carpentry.LOG, 0.4f, Carpentry.dye(CHAR, 1f), 0f, 0f, 0f);
            c.log(ridge, high, 0f, ridge * 0.25f, low + (high - low) * 0.55f, -0.06f, 0.085f, 0.040f, Carpentry.LOG, 0.7f, Carpentry.dye(CHAR, 1f), 0f, 0f, 0f);
        }
        c.beam(0f, low - 0.06f, 0f, v(0f, 0f, HZ - 0.12f), v(HX - 0.12f, 0f, 0f), v(0f, 0.02f, 0f), 0.4f, Carpentry.dye(burnt ? 0x4A423A : FRESH, burnt ? 1f : 0.85f));
    }

    private static void icicles(Carpentry c, int style) {
        float[] ice = Carpentry.dye(0xE2EEF6, 1.05f);
        for (int i = 0; i < 64; i++) {
            float h = hash(i, style, 901), len = 0.12f + 0.36f * h * h, x, z;
            if (style == 0 || style == 2) {
                float[] p = hip(style, (i + 0.5f * h) / 64.0, 0f, 0.05f);
                x = p[0];
                z = p[2];
            } else {
                float along = HX + 0.28f;
                x = -along + 2f * along * ((i >> 1) + h) / 32f;
                z = (HZ + (style == 1 ? 0.34f : 0.54f)) * ((i & 1) == 0 ? 1f : -1f);
            }
            float y = style == 2 ? -0.20f : style == 0 ? -0.14f : 0.06f;
            c.log(x, y, z, x, y - len, z, 0.032f, 0.003f, Carpentry.CAP, h, ice, 0f, 0f, 0f);
        }
    }

    // ------------------------------------------------------------ what is left

    private static void ruin(Carpentry c, int style, int v) {
        int salt = style * 40 + v * 7;
        if (style == 2) {
            for (int k = 0; k < 8; k++) {
                float x = (k % 4 - 1.5f) / 1.5f * (HX - 0.08f), z = k < 4 ? -HZ + 0.06f : HZ - 0.06f, h = hash(k, salt, 911);
                c.log(x, -1.0f, z, x + 0.1f * (h - 0.5f), 0.5f + 1.3f * h, z, 0.125f, 0.035f, Carpentry.LOG, h, Carpentry.dye(CHAR, 0.8f + 0.5f * h), 0f, 0.01f, 0f);
            }
        } else {
            courses(c, -0.9f, 0.32f, 3, 0.09f, 0.52f, null, 0.5f, salt);
        }
        // Ash and cinders over the floor.
        int n = 10, m = 8;
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < m; j++) {
                for (int[] t : new int[][]{{0, 0}, {1, 0}, {1, 1}, {0, 0}, {1, 1}, {0, 1}}) {
                    float x = (-1f + 2f * (i + t[0]) / n) * (HX - 0.05f), z = (-1f + 2f * (j + t[1]) / m) * (HZ - 0.05f), edge = (i + t[0]) % n == 0 || (j + t[1]) % m == 0 ? 0f : 1f;
                    c.corner(x, 0.20f + 0.26f * edge * hash(i + t[0], j + t[1] + salt, 912), z, 0.2f * (hash(i + t[0], j, 913) - 0.5f), 0.97f, 0.2f * (hash(i, j + t[1], 914) - 0.5f), x, z, Carpentry.SOIL + 0.4f, 9f, Carpentry.dye(hash(i, j, 915) < 0.5f ? 0x8A827A : 0x6A625A, 1f), 0f);
                }
            }
        }
        for (int w = 0; w < 4; w++) {
            float side = w < 2 ? HX : HZ;
            int posts = w < 2 ? 6 : 4;
            for (int k = 0; k <= posts; k++) {
                // What stands of the walls.
                float u = -side + 2f * side * k / posts, h = hash(k + 10 * w, salt, 916);
                boolean corner = k == 0 || k == posts;
                if (style == 1) {
                    if (k < posts && !(w == 0 && k == posts / 2)) {
                        int high = 1 + (int) ((corner ? 4.5f : 3.5f) * h);
                        for (int r = 0; r < high; r++) {
                            float[] p = on(w, u + side / posts, 0.44f + 0.25f * r, -0.06f);
                            float g = hash(k * 9 + r, salt + w, 917);
                            c.block(p[0], p[1], p[2], w < 2 ? v(side / posts * (0.95f - 0.08f * r), 0f, 0f) : v(0f, 0f, side / posts * (0.95f - 0.08f * r)), v(0f, 0.12f, 0f), face(w, 0.16f), g, Carpentry.dye(g < 0.3f ? WARM : GREY, (0.8f + 0.3f * g) * (1f - 0.13f * r)));
                        }
                    }
                    continue;
                }
                float tall = style == 2 ? 0.3f + 0.6f * h : corner ? 1.0f + 1.2f * h : 0.4f + 1.2f * h;
                float[] p = on(w, u, 0.3f, -0.05f);
                c.log(p[0], p[1], p[2], p[0] + 0.18f * (h - 0.5f), 0.34f + tall, p[2] + 0.16f * (hash(k, w, 918) - 0.5f), corner ? 0.11f : 0.08f, corner ? 0.055f : 0.042f, Carpentry.LOG, h, Carpentry.dye(CHAR, 0.75f + 0.6f * h), 0f, 0.008f, 0f);
                if (style == 0 && k < posts && h > 0.28f && !(w == 0 && k == posts / 2)) {
                    float u1 = u + 2f * side / posts, a = 0.25f + 0.75f * h, b = 0.20f + 0.75f * hash(k, w + salt, 919);
                    float[] f = face(w, 1f);
                    quad(c, on(w, u, 0.32f, -0.03f), on(w, u1, 0.32f, -0.03f), on(w, u1, 0.32f + b, -0.03f), on(w, u, 0.32f + a, -0.03f), f[0], f[1], f[2], PLASTER + 0.3f, Carpentry.dye(DAUB[v], 0.85f), 0.9f);
                    quad(c, on(w, u, 0.32f, -0.10f), on(w, u1, 0.32f, -0.10f), on(w, u1, 0.32f + b, -0.10f), on(w, u, 0.32f + a, -0.10f), -f[0], f[1], -f[2], PLASTER + 0.3f, Carpentry.dye(DAUB[v], 0.6f), 1f);
                }
            }
            for (int i = 0; i < 3 && style == 3; i++) {
                float h = hash(i, w + salt, 920);
                float[] a = on(w, -side - 0.2f, 0.46f + 0.33f * i, 0f), b = on(w, -side + 2f * side * (1.05f - 0.30f * i - 0.3f * h), 0.46f + 0.33f * i, 0f);
                c.log(a[0], a[1], a[2], b[0], b[1], b[2], 0.16f, 0.09f, Carpentry.LOG, h, Carpentry.dye(CHAR, 0.9f + 0.5f * h), 0f, 0.004f, 0f);
            }
        }
        for (int k = 0; k < 11; k++) {
            // Rafters fallen in across one another.
            float h = hash(k, salt, 921), a = h * 6.28f, x = (hash(k, salt, 922) - 0.5f) * HX * 1.3f, z = (hash(k, salt, 923) - 0.5f) * HZ * 1.2f, l = 0.7f + 0.6f * h, y = 0.38f + 0.06f * (k % 4);
            c.log(x - l * cos(a), y, z - l * sin(a) * 0.7f, x + l * cos(a), y + 0.5f * hash(k, salt, 924), z + l * sin(a) * 0.7f, 0.075f, 0.040f, Carpentry.LOG, h, Carpentry.dye(CHAR, 0.8f + 0.6f * h), 0f, 0.006f, 0f);
        }
        for (int k = 0; k < 34; k++) {
            float h = hash(k, salt, 925), a = k * 2.4f, d = 0.5f + 1.7f * hash(k, salt, 926), r = 0.07f + 0.10f * h;
            c.crag(d * cos(a) * 1.1f, r * 0.4f + (d < 1.3f ? 0.3f : 0f), d * sin(a) * 0.9f, cos(a), sin(a), r * 1.2f, r * 0.8f, r, h, Carpentry.dye(style == 0 && h < 0.5f ? 0xC8BCA0 : h < 0.3f ? WARM : 0x8A847C, 0.6f + 0.4f * h), true);
        }
        if (style == 1 || style == 3 || style == 0) {
            // The chimney outlasts the rest.
            float x = chimney(v);
            for (int r = 0; r < 12; r++) {
                for (int k = 0; k < 4; k++) {
                    float h = hash(k, r + salt, 927);
                    if (r > 8 && h < 0.18f * (r - 7)) {
                        continue;
                    }
                    c.block(x + ((k & 1) == 0 ? -0.15f : 0.15f), 0.34f + 0.25f * r, -0.30f + ((k & 2) == 0 ? -0.15f : 0.15f), v(r % 2 == 0 ? 0.16f : 0.145f, 0f, 0f), v(0f, 0.118f, 0f), v(0f, 0f, r % 2 == 0 ? 0.145f : 0.16f), h, Carpentry.dye(h < 0.3f ? WARM : GREY, (0.66f + 0.3f * h) * (r < 4 ? 0.7f : 1f)));
                }
            }
        }
    }

    /** Before a house that is going up: poles, a deck to stand on, a ladder, timber and shavings. */
    private static void scaffold(Carpentry c) {
        float z = HZ + 0.95f, deck = 1.55f;
        float[] pole = Carpentry.dye(0xB8A482, 1f), rope = Carpentry.dye(HEMP, 1f);
        for (int i = 0; i < 3; i++) {
            float x = -HX * 0.98f + HX * 0.98f * i;
            c.log(x, -0.3f, z, x + 0.04f, 3.3f + 0.4f * hash(i, 1f, 931), z, 0.068f, 0.052f, Carpentry.PILE, 0.3f * i, pole, 0f, 0.004f, -99f);
            c.log(x, deck - 0.07f, z + 0.10f, x, deck - 0.07f, HZ + 0.02f, 0.045f, 0.045f, Carpentry.PILE, 0.3f, pole, 0f, 0f, -99f);
            for (int k = 0; k < 3; k++) {
                c.turned(x, deck - 0.16f + 0.05f * k, z, new float[]{0.075f, 0.084f, 0.075f}, new float[]{0f, 0.022f, 0.044f}, 9, Carpentry.ROPE + 0.4f, rope, 0f);
            }
        }
        c.log(-HX * 1.08f, deck - 0.12f, z + 0.06f, HX * 1.02f, deck - 0.10f, z + 0.06f, 0.050f, 0.046f, Carpentry.PILE, 0.6f, pole, 0f, 0f, -99f);
        for (int k = 0; k < 3; k++) {
            c.beam(0f, deck, HZ + 0.24f + 0.24f * k, v(0f, 0f, 0.112f), v(HX * 0.99f, 0f, 0f), v(0f, 0.022f, 0f), 0.3f * k, Carpentry.dye(FRESH, 0.84f + 0.1f * k));
        }
        for (int k = 0; k < 6; k++) {
            float h = hash(k, 2f, 931);
            c.beam(HX + 0.85f + 0.25f * (k % 3), 0.11f + 0.22f * (k / 3), -0.1f + 0.1f * (k & 1), v(0.10f, 0f, 0f), v(0f, 0f, 1.35f), v(0f, 0.10f, 0f), h, Carpentry.dye(FRESH, 0.80f + 0.3f * h));
        }
        for (int k = 0; k < 30; k++) {
            float h = hash(k, 3f, 931), a = h * 20f, d = 0.3f + 0.7f * hash(k, 4f, 931), x = HX + 0.35f + d * cos(a), zz = HZ + 0.6f + d * 0.7f * sin(a);
            c.beam(x, 0.03f, zz, v(0.028f * cos(a * 3f), 0f, 0.028f * sin(a * 3f)), v(-0.07f * sin(a * 3f), 0.01f, 0.07f * cos(a * 3f)), v(0f, 0.008f, 0f), h, Carpentry.dye(0xE8D8B4, 0.9f + 0.2f * h));
        }
    }

    // ---------------------------------------------------------- what lies about

    private static void props(Carpentry c, int style, int v) {
        float z = HZ;
        if (style == 0) {
            switch (v) {
                case 0:
                    cask(c, -0.92f, z + 0.46f);
                    bench(c, 1.16f, z + 0.36f);
                    herbs(c, -1.45f, 2.30f, z + 0.16f);
                    break;
                case 1:
                    ladder(c, -1.62f, z);
                    wood(c, 1.25f, z + 0.34f, false);
                    blooms(c, -1.12f, 1.33f, z);
                    break;
                case 2:
                    blooms(c, -1.12f, 1.33f, z);
                    blooms(c, 1.12f, 1.33f, z);
                    bench(c, -1.18f, z + 0.36f);
                    herbs(c, 1.45f, 2.30f, z + 0.16f);
                    break;
                default:
                    wheel(c, 1.30f, z + 0.20f);
                    cask(c, -1.42f, z + 0.40f);
                    cask(c, -0.86f, z + 0.50f);
            }
        } else if (style == 1) {
            cask(c, -0.80f, z + 0.48f);
            bench(c, 1.22f, z + 0.40f);
            float e = v == 0 ? 1f : -1f;
            for (int k = 0; k < 260; k++) {
                // Ivy up one corner.
                float up = hash(k, 1f, 941), wide = 0.80f * (1f - 0.55f * up), u = hash(k, 2f, 941) * wide, h = hash(k, 4f, 941), y = 0.1f + 2.2f * up, a = h * 20f;
                boolean front = hash(k, 3f, 941) < 0.55f;
                float x = front ? e * (HX + 0.10f - u) : e * (HX + 0.10f), zz = front ? z + 0.09f : z + 0.08f - u;
                c.leaf(x, y, zz, front ? 0.6f * cos(a) : e * 0.5f, front ? 0.5f : 0.6f * cos(a), 0.13f, 0.055f, 0.02f, 0.10f, h, Carpentry.dye(k % 4 == 0 ? 0x94A868 : 0x748A54, 0.8f + 0.4f * h));
            }
            for (int k = 0; k < 14; k++) {
                // A dry-stone wall runs off one corner.
                float h = hash(k, v, 942), r = 0.19f + 0.07f * h, x = -HX - 0.35f - 0.24f * (k / 2), y = k % 2 == 0 ? 0.13f : 0.40f;
                c.crag(x + 0.1f * (k % 2), y, z - 0.10f + 0.06f * h, 1f, 0f, r * 1.1f, r * 0.8f, r * 0.85f, h, Carpentry.dye(h < 0.3f ? WARM : GREY, 0.78f + 0.35f * h), false);
            }
        } else if (style == 2) {
            // A plank up to the door, sheaves of cut reed, eel traps on the wall.
            for (int k = 0; k < 2; k++) {
                c.beam(-0.17f + 0.34f * k, 0.36f, z + 0.84f, v(0.16f, 0f, 0f), v(0f, -0.40f, 0.72f), v(0f, 0.03f, 0.016f), 0.3f * k, Carpentry.dye(BOARD, 0.95f + 0.1f * k));
            }
            for (int k = 0; k < 4; k++) {
                float at = -0.3f + 0.28f * k;
                c.beam(0f, 0.40f - 0.40f * (at / 0.72f) + 0.0f, z + 0.84f + at, v(0f, 0f, 0.022f), v(0.34f, 0f, 0f), v(0f, 0.045f, 0f), 0.4f, Carpentry.dye(BOARD, 0.8f));
            }
            for (int i = 0; i < 3; i++) {
                float x = (v == 0 ? 1.15f : -1.65f) + 0.28f * i;
                for (int k = 0; k < 22; k++) {
                    float a = k * 2.4f, r = 0.13f * (float) Math.sqrt((k + 0.5f) / 22f), h = hash(k, i, 943);
                    c.log(x + r * cos(a), 0f, z + 0.72f + r * sin(a), x * 0.97f + r * 0.8f * cos(a), 1.75f + 0.2f * h, z + 0.36f + r * 0.8f * sin(a), 0.022f, 0.008f, Carpentry.ROPE, h, Carpentry.dye(0xD8C896, 0.85f + 0.3f * h), 0f, 0f, 0f);
                }
                c.turned(x * 0.99f, 0.78f, z + 0.56f, new float[]{0.15f, 0.165f, 0.15f}, new float[]{0f, 0.03f, 0.06f}, 10, Carpentry.ROPE + 0.4f, Carpentry.dye(HEMP, 0.85f), 0f);
            }
            for (int i = 0; i < 2; i++) {
                float x = -0.80f - 0.42f * i;
                for (int k = 0; k < 9; k++) {
                    float r = 0.15f - 0.008f * k;
                    c.turned(x, 1.30f + 0.075f * k, z + 0.14f, new float[]{r, r + 0.010f, r - 0.006f}, new float[]{0f, 0.036f, 0.072f}, 12, Carpentry.ROPE + 0.1f * k, Carpentry.dye(0xB09A74, k % 2 == 0 ? 1f : 0.82f), 0f);
                }
            }
        } else {
            cask(c, -0.82f, z + 0.62f);
            wood(c, HX + 0.62f, -0.15f, true);
        }
    }

    private static void cask(Carpentry c, float x, float z) {
        c.barrel(x, 0f, z, 0.25f, 0.80f, 0.4f, Carpentry.dye(0xA88C68, 1f), Carpentry.dye(IRON, 0.9f));
        c.turned(x, 0.72f, z, new float[]{0.215f, 0.001f}, new float[]{0f, 0.004f}, 12, Carpentry.POOL + 0.4f, Carpentry.dye(0x3E5C68, 1f), 0f);
    }

    private static void bench(Carpentry c, float x, float z) {
        c.beam(x, 0.62f, z, v(0f, 0f, 0.16f), v(0.58f, 0f, 0f), v(0f, 0.035f, 0f), 0.4f, Carpentry.dye(BOARD, 1.02f));
        for (int e = -1; e <= 1; e += 2) {
            for (int f = -1; f <= 1; f += 2) {
                c.log(x + 0.44f * e, 0.60f, z + 0.07f * f, x + 0.50f * e, -0.05f, z + 0.13f * f, 0.040f, 0.036f, Carpentry.PILE, 0.4f, Carpentry.dye(0xA08C6E, 1f), 0f, 0f, -99f);
            }
        }
        c.turned(x + 0.30f, 0.655f, z, new float[]{0.08f, 0.12f, 0.115f, 0.10f, 0.02f}, new float[]{0f, 0.05f, 0.10f, 0.09f, 0.05f}, 11, Carpentry.CAP + 0.4f, Carpentry.dye(0xB0805E, 1f), 0f);
    }

    /** Bunches drying under the eaves. */
    private static void herbs(Carpentry c, float x, float y, float z) {
        for (int i = 0; i < 3; i++) {
            float bx = x + 0.17f * (i - 1);
            for (int k = 0; k < 12; k++) {
                float a = k * 2.4f, h = hash(k, i, 951);
                c.log(bx, y, z, bx + 0.07f * cos(a) * h, y - 0.26f - 0.10f * h, z + 0.06f * sin(a) * h, 0.010f, 0.016f, Carpentry.ROPE, h, Carpentry.dye(i == 1 ? 0xB09AB8 : 0x98A470, 0.8f + 0.4f * h), 0f, 0f, 0f);
            }
            c.log(bx, y + 0.03f, z, bx, y - 0.03f, z, 0.024f, 0.024f, Carpentry.ROPE, 0.4f, Carpentry.dye(HEMP, 1f), 0f, 0f, 0f);
        }
    }

    /** A box of flowers under a window. */
    private static void blooms(Carpentry c, float x, float y, float z) {
        c.beam(x, y - 0.10f, z + 0.17f, v(0f, 0.085f, 0f), v(0.33f, 0f, 0f), v(0f, 0f, 0.10f), 0.4f, Carpentry.dye(0x9A8262, 1f));
        int[] dye = {0xD06A5A, 0xECD070, 0xF0ECE2, 0xB07AB8};
        for (int k = 0; k < 15; k++) {
            float h = hash(k, x, 952), fx = x - 0.29f + 0.58f * k / 14f, fz = z + 0.17f + 0.12f * (h - 0.4f), fy = y + 0.03f + 0.10f * h;
            for (int i = 0; i < 3; i++) {
                float a = i * 2.1f + h * 9f;
                c.leaf(fx, y - 0.03f, fz, cos(a), sin(a), 0.13f, 0.026f, 0.07f, 0.02f, h, Carpentry.dye(0x86A060, 0.85f + 0.3f * h));
            }
            for (int i = 0; i < 5; i++) {
                float a = i * 1.2566f + h * 5f;
                c.leaf(fx, fy, fz, cos(a), sin(a), 0.055f, 0.024f, 0.02f, 0f, 0.4f, Carpentry.dye(dye[(int) (h * 3.99f)], 1f));
            }
        }
    }

    private static void ladder(Carpentry c, float x, float z) {
        for (int e = -1; e <= 1; e += 2) {
            c.log(x + 0.20f * e, 0f, z + 0.85f, x + 0.17f * e, 3.0f, z + 0.42f, 0.042f, 0.036f, Carpentry.PILE, 0.4f, Carpentry.dye(0xB8A482, 1f), 0f, 0.003f, -99f);
        }
        for (int k = 1; k < 9; k++) {
            float t = k / 9f;
            c.log(x - 0.22f, 3.0f * t, z + 0.85f - 0.43f * t, x + 0.22f, 3.0f * t, z + 0.85f - 0.43f * t, 0.026f, 0.026f, Carpentry.PILE, 0.1f * k, Carpentry.dye(0xB8A482, 0.95f), 0f, 0f, -99f);
        }
    }

    private static void wood(Carpentry c, float x, float z, boolean end) {
        for (int row = 0; row < 4; row++) {
            for (int k = 0; k < 6 - row % 2; k++) {
                float h = hash(k, row, 953), at = -0.50f + 0.20f * k + 0.10f * (row % 2), y = 0.11f + 0.19f * row, r = 0.088f + 0.016f * h;
                float x0 = end ? x - 0.34f : x + at, z0 = end ? z + at : z - 0.26f, x1 = end ? x + 0.34f : x + at, z1 = end ? z + at : z + 0.26f;
                c.log(x0, y, z0, x1, y, z1, r, r, Carpentry.LOG, h, Carpentry.dye(0x9C8668, 0.85f + 0.3f * h), 0f, 0f, 0f);
                c.log(x1, y, z1, x1 + (end ? 0.008f : 0f), y, z1 + (end ? 0f : 0.008f), r * 0.86f, r * 0.84f, Carpentry.PLANK, h, Carpentry.dye(0xDCC298, 0.95f + 0.1f * h), 0f, 0f, 0f);
            }
        }
    }

    private static void wheel(Carpentry c, float x, float z) {
        float r = 0.58f;
        float[] iron = Carpentry.dye(IRON, 1f);
        for (int k = 0; k < 24; k++) {
            float a = (k + 0.5f) * 0.2618f, half = r * 0.1309f * 1.05f, lean = 0.10f * (1f - cos(a));
            c.beam(x + (r - 0.05f) * sin(a), r + 0.01f + (r - 0.05f) * cos(a), z + lean, v(0f, 0f, 0.034f), v(cos(a) * half, -sin(a) * half, 0f), v(sin(a) * 0.042f, cos(a) * 0.042f, 0f), 0.1f * (k / 4), Carpentry.dye(0xA89070, 0.85f + 0.2f * hash(k / 4, 1f, 954)));
            c.beam(x + r * sin(a), r + 0.01f + r * cos(a), z + lean, v(0f, 0f, 0.036f), v(cos(a) * half, -sin(a) * half, 0f), v(sin(a) * 0.010f, cos(a) * 0.010f, 0f), 0.4f, iron);
        }
        for (int k = 0; k < 8; k++) {
            float a = k * 0.7854f;
            c.log(x, r, z + 0.10f, x + (r - 0.08f) * sin(a), r + (r - 0.08f) * cos(a), z + 0.10f * (1f - cos(a)), 0.030f, 0.022f, Carpentry.PILE, 0.1f * k, Carpentry.dye(0xB09876, 1f), 0f, 0f, -99f);
        }
        c.log(x, r, z + 0.02f, x, r, z + 0.20f, 0.095f, 0.075f, Carpentry.LOG, 0.4f, Carpentry.dye(0x8A745A, 1f), 0f, 0f, 0f);
    }
}
