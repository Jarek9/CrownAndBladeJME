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
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * The cottages, longhouses and barns, in the four ways of building: timber
 * frames and daub under thatch, fieldstone under slate, wattle on piles under
 * reed, and logs under turf; and the houses of the trades. How each is made is
 * in Joinery and Workshops. Doors and shutters move, icicles grow, roofs burn off and are laid
 * again piece by piece. When each of it happens is in Household and
 * HouseWorks.
 */
public final class Cottages {

    static final int WALLS = 0, PROPS = 1, ROOF = 2, DOOR = 3, ICE = 4, RAFTERS = 5, CHARRED = 6, SHELL = 7, RUIN = 8, SCAFFOLD = 9, SHUTTERS = 10, OTHER = 11, PART = 20, SHUT = 40, FAR = 60, FAR_RUIN = 61;
    /** Pieces a roof burns off and is laid in, and steps of a shutter. */
    static final int PIECES = 8, STEPS = 4;

    private static final class Home {
        final Node node = new Node("cottage");
        final Geometry[] parts = new Geometry[12];
        Joinery plan;
        final Geometry[] pieces = new Geometry[PIECES];
        Geometry shade, far;
        int step = -1;
        /** How far a barn stands open. */
        float open;
    }

    private final AssetManager assets;
    private final BattleMap map;
    private final Node node = new Node("cottages");
    private final Material walls;
    private static final Joinery[] PLANS = new Joinery[32];
    private float clock, passed;
    /** Seen from so far that the fine work would be lost. */
    private boolean afar;
    private final Map<Integer, Mesh> meshes = new HashMap<>();
    private final Map<Settlement.House, Home> all = new IdentityHashMap<>();

    public Cottages(AssetManager assets, BattleMap map) {
        this.assets = assets;
        this.map = map;
        walls = BridgeMesh.timber(assets, false);
        walls.setBoolean("Turning", true);
    }

    /** @param dots how many dots of the screen a unit takes */
    public void view(float dots) {
        // Not to and fro at the very edge of it.
        afar = dots < (afar ? NEAR * 1.1f : NEAR);
    }

    /** Dots to a unit below which a board is two dots wide. */
    private static final float NEAR = 7f;

    /** For tests: seen from afar. */
    boolean afar() {
        return afar;
    }

    public Node node() {
        return node;
    }

    /** For tests: cottages standing, meshes made, corners of the heaviest whole one. */
    public int[] counts() {
        int most = 0;
        for (int k = 0; k < 27; k++) {
            boolean longer = k >= 16;
            int style = k % 16;
            if (style > Workshops.SMITHY || longer && (style == 0 || style > 4)) {
                continue;
            }
            Joinery p = plan(style, longer);
            for (int v = 0; v < forms(style); v++) {
                most = Math.max(most, mesh(p, v, WALLS).getVertexCount() + mesh(p, v, PROPS).getVertexCount() + mesh(p, v, ROOF).getVertexCount());
            }
        }
        return new int[]{all.size(), meshes.size(), most};
    }

    private static Joinery plan(int style, boolean longer) {
        int k = style + (longer ? 16 : 0);
        if (PLANS[k] == null) {
            PLANS[k] = style >= Workshops.FIRST ? new Workshops(style - Workshops.FIRST) : new Joinery(style, longer);
        }
        return PLANS[k];
    }

    /** How a house is built, in a village that builds this way. */
    static Joinery plan(Settlement s, Settlement.House h) {
        int style = s.style == null ? 0 : s.style.ordinal();
        if (h.kind == Settlement.HouseKind.HALL && h.trade != null) {
            return plan(Workshops.FIRST + h.trade.ordinal(), false);
        }
        boolean longer = h.kind == Settlement.HouseKind.LONGHOUSE || h.kind == Settlement.HouseKind.HALL;
        return h.kind == Settlement.HouseKind.BARN ? plan(Joinery.BARN, false) : plan(longer && style == 0 ? Joinery.PLANKED : style, longer);
    }

    private Mesh mesh(Joinery p, int v, int what) {
        return meshes.computeIfAbsent(p.id() * 1000 + v * 100 + what, k -> p.mesh(v, what));
    }

    public void light(float time, ColorRGBA tint, float clouds, float mist, Wind air, float snow, float wet, float blaze) {
        passed = Math.max(0f, Math.min(0.1f, time - clock));
        clock = time;
        BridgeMesh.light(walls, time, tint, clouds, mist, air, snow, wet, blaze);
    }

    public void fires(Vector4f[] fires, int count) {
        BridgeMesh.fires(walls, fires, count);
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

    private Geometry part(Home q, int v, int what) {
        Geometry g = BridgeMesh.unpicked("cottage", walls);
        g.setMesh(mesh(q.plan, v, what));
        g.updateModelBound();
        q.node.attachChild(g);
        return g;
    }

    private Geometry of(Home q, int v, int what) {
        if (q.parts[what] == null) {
            q.parts[what] = part(q, v, what);
        }
        return q.parts[what];
    }

    static float smooth(float t) {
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
        Joinery plan = plan(s, h);
        int style = plan.style, v = h.variant & forms(style) - 1;
        Home q = all.get(h);
        if (q != null && q.plan != plan) {
            // Made over for a trade.
            q.node.removeFromParent();
            q.shade.removeFromParent();
            q = null;
        }
        if (q == null) {
            q = new Home();
            q.plan = plan;
            all.put(h, q);
            node.attachChild(q.node);
            float[] f = WorldSprites.ahead(Unit.direction(s.x - h.x, s.z - h.z));
            q.node.setLocalTranslation(h.x, map.groundAt(h.x, h.z), h.z);
            q.node.setLocalRotation(new Quaternion().fromAngleAxis((float) Math.atan2(f[0], f[1]), Vector3f.UNIT_Y));
            Shade dark = new Shade(map);
            if (plan.halfX > 2f) {
                // Longer than it is deep.
                for (int e = -1; e <= 1; e += 2) {
                    float off = (plan.halfX - plan.halfZ * 0.9f) * e;
                    dark.under(h.x + f[1] * off, h.z - f[0] * off, plan.halfZ * 1.38f, style == Joinery.BARN ? 4.0f : 3.2f, 0.32f);
                }
            } else {
                dark.under(h.x, h.z, 1.95f, 3.2f, 0.42f);
            }
            for (float[] o : plan.shades()) {
                dark.under(h.x + f[1] * o[0] + f[0] * o[1], h.z - f[0] * o[0] + f[1] * o[1], o[2], o[3], 0.34f);
            }
            q.shade = dark.done(assets);
            node.attachChild(q.shade);
        }
        for (Geometry g : q.parts) {
            put(g, false);
        }
        for (Geometry g : q.pieces) {
            put(g, false);
        }
        put(q.far, false);
        if (w == null && afar) {
            if (q.far == null) {
                q.far = part(q, v, FAR);
            }
            Mesh shape = mesh(plan, v, h.ruined ? FAR_RUIN : FAR);
            if (q.far.getMesh() != shape) {
                q.far.setMesh(shape);
                q.far.updateModelBound();
            }
            put(q.far, true);
            return;
        }
        if (w == null && h.ruined) {
            put(of(q, v, RUIN), true);
            q.parts[RUIN].setLocalScale(1f);
            return;
        }
        if (w != null) {
            work(q, v, w);
            return;
        }
        Geometry wall = of(q, v, WALLS);
        wall.setLocalScale(1f);
        put(wall, true);
        put(of(q, v, PROPS), true);
        put(of(q, v, ROOF), true);
        Geometry door = of(q, v, DOOR);
        float[] hinge = plan.hinge();
        if (style == Joinery.BARN) {
            // Open while there is light to work by; both leaves, one wider than the other.
            q.open = q.open < ajar ? Math.min(ajar, q.open + passed * 0.35f) : Math.max(ajar, q.open - passed * 0.35f);
            ajar = q.open * 0.62f;
            Geometry other = of(q, v, OTHER);
            other.setLocalTranslation(-hinge[0], hinge[1], hinge[2]);
            other.setLocalRotation(new Quaternion().fromAngleAxis((float) Math.PI + 1.75f * smooth(q.open), Vector3f.UNIT_Y));
            put(other, true);
        }
        door.setLocalTranslation(hinge[0], hinge[1], hinge[2]);
        door.setLocalRotation(new Quaternion().fromAngleAxis(-1.75f * smooth(ajar), Vector3f.UNIT_Y));
        put(door, true);
        if (style != 2 && style != Joinery.BARN) {
            int step = Math.round(shut * STEPS);
            Geometry g = of(q, v, SHUTTERS);
            if (step != q.step) {
                q.step = step;
                g.setMesh(mesh(plan, v, SHUT + step));
                g.updateModelBound();
            }
            put(g, true);
        }
        if (ice > 0f) {
            Geometry g = of(q, v, ICE);
            g.setLocalTranslation(0f, plan.eaves() - 0.10f, 0f);
            g.setLocalScale(1f, ice, 1f);
            put(g, true);
        }
    }

    /** Going up, or burning down, or being mended after a fire. */
    private void work(Home q, int v, HouseWorks.Work w) {
        final float half = HouseWorks.ROOF;
        if (w.built < 1f) {
            if (!w.fresh && w.built < 0.32f) {
                // The ashes are cleared as the walls go up.
                Geometry old = of(q, v, RUIN);
                old.setLocalScale(1f, Math.max(0.05f, 1f - w.built / 0.32f), 1f);
                put(old, true);
            }
            Geometry wall = of(q, v, WALLS);
            wall.setLocalScale(1f, 0.06f + 0.94f * Math.min(1f, w.built / (half * 0.8f)), 1f);
            put(wall, true);
            put(of(q, v, SCAFFOLD), true);
            put(of(q, v, RAFTERS), w.built > half * 0.8f);
            roof(q, v, (w.built - half) / (1f - half));
            return;
        }
        Geometry wall = of(q, v, w.burnt < half * 0.5f ? WALLS : SHELL);
        float falls = smooth((w.burnt - half) / (1f - half));
        wall.setLocalScale(1f, 1f - 0.72f * falls, 1f);
        put(wall, w.burnt < 0.97f);
        put(of(q, v, CHARRED), w.burnt > 0.04f && w.burnt < half + 0.12f);
        roof(q, v, 1f - w.burnt / half);
        if (w.burnt > half) {
            Geometry ruin = of(q, v, RUIN);
            ruin.setLocalScale(1f, 0.3f + 0.7f * falls, 1f);
            put(ruin, true);
        }
    }

    /** So much of a roof, 0..1. */
    private void roof(Home q, int v, float much) {
        for (int k = 0; k < PIECES; k++) {
            // Not one after another round the house, but here and there.
            boolean there = much > ((k * 5 + 2) % PIECES + 0.5f) / PIECES;
            if (there && q.pieces[k] == null) {
                q.pieces[k] = part(q, v, PART + k);
            }
            put(q.pieces[k], there);
        }
    }
}
