package com.crownandblade.render;

import com.crownandblade.core.GameClock;
import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Settlement;
import com.crownandblade.world.Settlements;
import com.crownandblade.world.Unit;
import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector4f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * What a family keeps about its cottage: a kitchen garden behind a low
 * wattle fence, a shed for firewood with a block to split it on, a henhouse
 * on legs, a butt for the rain. The garden grows and is cleared with the
 * seasons, and the wood is laid in by the autumn and burnt by the spring.
 *
 * Scenery only. Each piece is left out where there is no room for it, and a
 * house that burns down loses them all.
 */
public final class Homesteads {

    private static final int HAZEL = 0xA09178, POST = 0x9A8B74, BOARD = 0xA99A80, SHINGLE = 0x9A9082, SOIL = 0x77634F, BARK = 0x948470, STRAW = 0xA69870;
    /** Half a garden, along its beds and across them. */
    private static final float LONG = 1.65f, DEEP = 1.30f, FENCE = 0.78f;

    /** A piece: its middle, the way it faces, and which it is. */
    static final class Piece {
        final int kind;
        final Settlement.House house;
        final float x, z, fx, fz, room;

        Piece(int kind, Settlement.House house, float x, float z, float fx, float fz, float room) {
            this.kind = kind;
            this.house = house;
            this.x = x;
            this.z = z;
            this.fx = fx;
            this.fz = fz;
            this.room = room;
        }

        float[] at(float front, float right) {
            return new float[]{x + fx * front - fz * right, z + fz * front + fx * right};
        }
    }

    static final int GARDEN = 0, SHED = 1, COOP = 2, BUTT = 3;

    static final class Place {
        final List<Piece> pieces = new ArrayList<>();
        Geometry geom, shade;
        long built = Long.MIN_VALUE;
        int stage = -1;
        /** Who is about, on what, how far he is there, and how long he has been at it. */
        Piece at;
        float there, done;
        int turn;
    }

    private final AssetManager assets;
    private final BattleMap map;
    private final Node node = new Node("homesteads");
    private final Material solid;
    private final Map<Settlement, Place> places = new IdentityHashMap<>();

    public Homesteads(AssetManager assets, BattleMap map) {
        this.assets = assets;
        this.map = map;
        solid = BridgeMesh.timber(assets, false);
    }

    public Node node() {
        return node;
    }

    Place of(Settlement s) {
        return places.get(s);
    }

    /** For tests: gardens, sheds, henhouses, butts, corners. */
    public int[] counts() {
        int[] n = new int[5];
        for (Place p : places.values()) {
            for (Piece q : p.pieces) {
                n[q.kind]++;
            }
            n[4] += p.geom == null ? 0 : p.geom.getMesh().getVertexCount();
        }
        return n;
    }

    /** Whether something of a village's stands within so far of a point. */
    boolean stands(Settlement s, float x, float z, float within) {
        Place p = places.get(s);
        if (p != null) {
            for (Piece q : p.pieces) {
                if (Math.hypot(q.x - x, q.z - z) < q.room + within) {
                    return true;
                }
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

    /** @param through how far into the season it is, 0..1 */
    void update(Settlements settlements, GameClock.Season season, float through, Household.Sills doors) {
        int stage = season.ordinal() * 4 + Math.min(3, (int) (through * 4f));
        for (Settlement s : settlements.all()) {
            Place p = places.computeIfAbsent(s, k -> new Place());
            long now = s.fields.size();
            for (Settlement.House h : s.houses) {
                now = now * 31 + (h.ruined || h.burning > 0f ? 7 : 3) + Math.round(h.x * 8f);
            }
            if (now == p.built && stage == p.stage) {
                continue;
            }
            boolean first = p.geom == null;
            if (now != p.built) {
                settle(p, s, settlements, doors);
                p.built = now;
            }
            p.stage = stage;
            if (first) {
                p.geom = BridgeMesh.unpicked("homesteads", solid);
                node.attachChild(p.geom);
            }
            float t = (stage % 4 + 0.5f) / 4f;
            Carpentry c = new Carpentry();
            for (Piece q : p.pieces) {
                if (q.kind == GARDEN) {
                    garden(c, q, season, t);
                } else if (q.kind == SHED) {
                    shed(c, q, wood(season, t));
                } else if (q.kind == COOP) {
                    coop(c, q);
                } else {
                    butt(c, q);
                }
            }
            p.geom.setMesh(c.mesh());
            p.geom.updateModelBound();
            if (!first) {
                // One village a frame.
                return;
            }
        }
    }

    /** Firewood in the shed, 0..1. */
    static float wood(GameClock.Season season, float through) {
        switch (season) {
            case SUMMER:
                return 0.30f + 0.55f * through;
            case AUTUMN:
                return 0.85f + 0.15f * through;
            case WINTER:
                return 1f - 0.65f * through;
            default:
                return 0.35f - 0.10f * through;
        }
    }

    // ----------------------------------------------------------------- siting

    private void settle(Place p, Settlement s, Settlements all, Household.Sills doors) {
        p.pieces.clear();
        p.at = null;
        p.there = 0f;
        for (Settlement.House h : s.houses) {
            if (h.kind != Settlement.HouseKind.COTTAGE || h.ruined || h.burning > 0f) {
                continue;
            }
            float[] sill = doors.of(s, h);
            if (sill == null) {
                continue;
            }
            float fx = sill[2], fz = sill[3];
            int e = hash(h.x, h.z, 1) < 0.5f ? 1 : -1;
            if (hash(h.x, h.z, 2) < 0.80f) {
                // Beside the house or behind it: {to the front, to the side, whether its beds run along the back wall}.
                float[][] spots = {{-0.4f, 4.35f, 0}, {-0.4f, -4.35f, 0}, {-4.4f, 0f, 1}, {-4.4f, 1.8f, 1}, {-4.4f, -1.8f, 1}, {-1.8f, 4.5f, 0}, {-1.8f, -4.5f, 0}, {-5.2f, 0f, 1}, {-3.9f, 3.7f, 0}, {-3.9f, -3.7f, 0}};
                boolean planted = false;
                for (float[] q : spots) {
                    float right = q[1] * e, x = h.x + fx * q[0] - fz * right, z = h.z + fz * q[0] + fx * right;
                    // The way in is on the side of the house.
                    float gx = q[2] > 0 ? fx : fz * Math.signum(right), gz = q[2] > 0 ? fz : -fx * Math.signum(right);
                    if (add(p, s, all, GARDEN, h, x, z, gx, gz, DEEP + 0.12f, LONG + 0.12f)) {
                        planted = true;
                        break;
                    }
                }
                for (int k = 0; k < 60 && !planted; k++) {
                    // Then wherever there is a corner for it, nearest first.
                    double a = Math.atan2(fz, fx) + e * (1.2 + 0.32 * (k % 12));
                    float d = 4.5f + 0.7f * (k / 12), gx = -(float) Math.cos(a), gz = -(float) Math.sin(a);
                    planted = add(p, s, all, GARDEN, h, h.x - gx * d, h.z - gz * d, gx, gz, DEEP + 0.12f, LONG + 0.12f);
                }
            }
            if (hash(h.x, h.z, 3) < 0.70f) {
                float[][] spots = {{-3.2f, 0.4f, 1}, {-3.2f, -0.8f, 1}, {-0.3f, -3.25f, 0}, {-0.3f, 3.25f, 0}, {-3.5f, 1.8f, 1}, {-3.5f, -2.0f, 1}, {-1.4f, -3.4f, 0}, {-1.4f, 3.4f, 0}};
                for (float[] q : spots) {
                    float right = q[1] * e, x = h.x + fx * q[0] - fz * right, z = h.z + fz * q[0] + fx * right;
                    // Open away from the wall.
                    float gx = q[2] > 0 ? -fx : -fz * Math.signum(right), gz = q[2] > 0 ? -fz : fx * Math.signum(right);
                    if (add(p, s, all, SHED, h, x, z, gx, gz, 0.60f, 1.10f)) {
                        break;
                    }
                }
            }
            if (hash(h.x, h.z, 4) < 0.50f) {
                for (int k = 0; k < 32; k++) {
                    double a = Math.atan2(fz, fx) + e * (1.45 + 0.21 * (k % 16));
                    float d = 3.5f + 0.45f * (k % 4) + 1.5f * (k / 16), x = h.x + (float) Math.cos(a) * d, z = h.z + (float) Math.sin(a) * d;
                    if (add(p, s, all, COOP, h, x, z, 0.7071f, 0.7071f, 0.85f, 0.75f)) {
                        break;
                    }
                }
            }
            for (int k = 0; k < 2; k++) {
                float right = (k == 0 ? 2.50f : -2.50f) * e, x = h.x + fx * 0.9f - fz * right, z = h.z + fz * 0.9f + fx * right;
                if (hash(h.x, h.z, 5) < 0.75f && add(p, s, all, BUTT, h, x, z, fx, fz, 0.32f, 0.32f)) {
                    break;
                }
            }
        }
        if (p.shade != null) {
            p.shade.removeFromParent();
        }
        Shade dark = new Shade(map);
        for (Piece q : p.pieces) {
            if (q.kind != GARDEN) {
                dark.under(q.x, q.z, q.kind == SHED ? 1.05f : q.kind == COOP ? 0.80f : 0.38f, q.kind == SHED ? 1.8f : q.kind == COOP ? 1.6f : 0.8f, 0.36f);
            }
        }
        p.shade = dark.done(assets);
        node.attachChild(p.shade);
    }

    /** Puts a piece there if it fits: half so deep and half so wide. */
    private boolean add(Place p, Settlement s, Settlements all, int kind, Settlement.House h, float x, float z, float fx, float fz, float deep, float wide) {
        Piece q = new Piece(kind, h, x, z, fx, fz, (float) Math.hypot(deep, wide) * 0.9f);
        for (Piece o : p.pieces) {
            if (Math.hypot(o.x - x, o.z - z) < (kind == BUTT || o.kind == BUTT ? 0.8f : 0.92f) * (o.room + q.room)) {
                return false;
            }
        }
        float low = Float.MAX_VALUE, high = -Float.MAX_VALUE, square = (float) Math.hypot(h.x - s.x, h.z - s.z) - 1.9f;
        for (int i = -2; i <= 2; i++) {
            for (int j = -2; j <= 2; j++) {
                float[] a = q.at(deep * i / 2f, wide * j / 2f);
                if (!free(a[0], a[1], s, all, h, kind == BUTT) || Math.hypot(a[0] - s.x, a[1] - s.z) < square) {
                    return false;
                }
                float g = map.groundAt(a[0], a[1]);
                low = Math.min(low, g);
                high = Math.max(high, g);
            }
        }
        if (high - low > (kind == GARDEN ? 0.75f : 0.45f)) {
            return false;
        }
        // Not where they go out to the fields.
        for (Settlement.Field f : s.fields) {
            float dx = f.x - s.x, dz = f.z - s.z, t = Math.max(0f, Math.min(1f, ((x - s.x) * dx + (z - s.z) * dz) / Math.max(1f, dx * dx + dz * dz)));
            if (Math.hypot(s.x + dx * t - x, s.z + dz * t - z) < q.room * 0.8f + 0.35f) {
                return false;
            }
        }
        p.pieces.add(q);
        return true;
    }

    private boolean free(float x, float z, Settlement s, Settlements all, Settlement.House own, boolean close) {
        if (x < 4 || z < 4 || x > BattleMap.VERTS - 5 || z > BattleMap.VERTS - 5 || !Unit.passable(map, x, z, false) || map.riverDepthAt(x, z) > 0.02f || map.marshAt(x, z) > 0.2f || map.tracks().roadAt(x, z) > 0.12f
                || map.landmarks().occupied(x, z, 0.8f) || map.coverAt(x, z) > 0.5f) {
            return false;
        }
        for (Settlement.House h : s.houses) {
            float room = h == own ? close ? 2.15f : 2.58f : h.kind == Settlement.HouseKind.HALL ? 4.4f : h.kind == Settlement.HouseKind.COTTAGE ? 3.0f : 3.6f;
            if (Math.hypot(h.x - x, h.z - z) < room) {
                return false;
            }
        }
        for (Settlement.Field f : s.fields) {
            // In the field's own axes, whichever way round it is laid.
            float c = (float) Math.cos(f.angle), n = (float) Math.sin(f.angle), dx = x - f.x, dz = z - f.z;
            if (Math.abs(dx * c + dz * n) < f.halfWidth + 0.45f && Math.abs(dz * c - dx * n) < f.halfDepth + 0.45f) {
                return false;
            }
        }
        if (s.orchard != null) {
            for (float[] t : s.orchard) {
                if (Math.hypot(t[0] - x, t[1] - z) < 1.7) {
                    return false;
                }
            }
        }
        for (Settlement o : all.all()) {
            if (o.yardAt != null && Math.hypot(o.yardAt[0] - x, o.yardAt[1] - z) < 5.2 || o.mill != null && Math.hypot(o.mill[0] - x, o.mill[1] - z) < 4) {
                return false;
            }
        }
        for (float[] shore : s.shores) {
            if (Math.hypot(shore[0] - x, shore[1] - z) < 3.2) {
                return false;
            }
        }
        return true;
    }

    // ---------------------------------------------------------------- drawing

    private static float hash(float a, float b, int k) {
        return Churchyards.hash(a, b, k);
    }

    /** Stakes with hazel woven through them, so high, from one place to another. */
    private void wattle(Carpentry c, float[] a, float[] b, float high) {
        float len = (float) Math.hypot(b[0] - a[0], b[1] - a[1]), dx = (b[0] - a[0]) / len, dz = (b[1] - a[1]) / len;
        int bays = Math.max(1, Math.round(len / 0.55f)), rows = 5;
        for (int k = 0; k <= bays; k++) {
            float t = len * k / bays, x = a[0] + dx * t, z = a[1] + dz * t, g = map.groundAt(x, z), h = hash(x, z, 11);
            c.log(x, g - 0.1f, z, x + 0.05f * (h - 0.5f), g + high * (1.05f + 0.16f * h), z, 0.036f, 0.028f, Carpentry.LOG, h, Carpentry.dye(HAZEL, 0.85f + 0.3f * h), 0.4f, 0f, 0f);
            if (k == bays) {
                continue;
            }
            float u = len * (k + 1) / bays, qx = a[0] + dx * u, qz = a[1] + dz * u, qg = map.groundAt(qx, qz);
            for (int r = 0; r < rows; r++) {
                float e = (k + r) % 2 == 0 ? 0.032f : -0.032f, y = high * (0.12f + 0.88f * r / (rows - 0.5f)), h1 = hash(x + r, z, 12);
                c.log(x - dz * e, g + y, z + dx * e, qx + dz * e, qg + y, qz - dx * e, 0.026f, 0.023f, Carpentry.LOG, h1, Carpentry.dye(HAZEL, 0.70f + 0.45f * h1), 0.2f, 0f, 0f);
            }
        }
    }

    /** What grows in a bed: heads of cabbage, beans on poles, pumpkins, leeks. */
    private static final int CABBAGE = 0, BEANS = 1, PUMPKIN = 2, LEEK = 3;

    private void garden(Carpentry c, Piece q, GameClock.Season season, float t) {
        float[] a = q.at(-DEEP, -LONG), b = q.at(-DEEP, LONG), d = q.at(DEEP, LONG), e = q.at(DEEP, -LONG), in = q.at(DEEP, -0.45f), out = q.at(DEEP, 0.45f);
        wattle(c, a, b, FENCE);
        wattle(c, b, d, FENCE);
        wattle(c, d, out, FENCE);
        wattle(c, in, e, FENCE);
        wattle(c, e, a, FENCE);
        // How far everything is up, and how much of it has been taken in.
        float up = season == GameClock.Season.SPRING ? 0.10f + 0.40f * t : season == GameClock.Season.SUMMER ? 0.55f + 0.45f * t : 1f, gone = season == GameClock.Season.AUTUMN ? Math.max(0f, t * 1.25f - 0.25f) : season == GameClock.Season.WINTER ? 1f : 0f;
        int before = -1;
        for (int bed = -1; bed <= 1; bed += 2) {
            float across = 0.66f * bed;
            bed(c, q, across);
            int crop = (int) (hash(q.x, q.z, 21 + bed) * 3.999f);
            crop = crop == before ? (crop + 1) % 4 : crop;
            before = crop;
            int n = crop == CABBAGE ? 5 : crop == BEANS ? 4 : crop == PUMPKIN ? 3 : 11;
            for (int k = 0; k < n; k++) {
                float along = -LONG + 0.42f + (2f * LONG - 0.84f) * (k + 0.5f) / n;
                float[] p = q.at(across + (crop == LEEK ? 0.13f * (k % 2 * 2 - 1) : 0.05f * (hash(k, q.x, 22) - 0.5f)), along);
                float h = hash(p[0], p[1], 23), g = map.groundAt(p[0], p[1]) + 0.10f;
                boolean taken = h * 0.98f < gone;
                switch (crop) {
                    case CABBAGE:
                        cabbage(c, p[0], g, p[1], up, taken, h);
                        break;
                    case BEANS:
                        beans(c, p[0], g, p[1], q, up, gone, h);
                        break;
                    case PUMPKIN:
                        pumpkin(c, p[0], g, p[1], up, taken, season == GameClock.Season.WINTER ? 1f : gone, h);
                        break;
                    default:
                        if (!taken) {
                            for (int l = 0; l < 5; l++) {
                                double w = l * 1.2566 + h * 6;
                                c.leaf(p[0], g, p[1], (float) Math.cos(w), (float) Math.sin(w), 0.16f + 0.20f * up, 0.030f + 0.020f * up, 0.75f * up, -0.18f * up, h, Carpentry.dye(0x6C8A62, 0.85f + 0.3f * h));
                            }
                        }
                }
            }
        }
    }

    /** Dug earth, raised a little above the path, its long sides ragged. */
    private void bed(Carpentry c, Piece q, float across) {
        int n = 7;
        for (int k = 0; k < n; k++) {
            float along = -LONG + 0.35f + (2f * LONG - 0.70f) * k / (n - 1f);
            float[] p = q.at(across, along);
            float h = hash(p[0], p[1], 24);
            float[] soil = Carpentry.dye(SOIL, 0.85f + 0.25f * h);
            c.mound(p[0], map.groundAt(p[0], p[1]) - 0.01f, p[1], q.fx, q.fz, 0.40f + 0.05f * h, 0.36f, 0.13f, h, soil, soil, 0f);
        }
    }

    private static void cabbage(Carpentry c, float x, float y, float z, float up, boolean taken, float own) {
        float s = 0.10f + 0.24f * up;
        if (taken) {
            // A stalk is left.
            c.log(x, y - 0.03f, z, x, y + 0.09f, z, 0.035f, 0.030f, Carpentry.LOG, own, Carpentry.dye(0x9AA27C, 1f), 0f, 0f, 0f);
            return;
        }
        for (int l = 0; l < 9; l++) {
            double a = l * 2.39996 + own * 6;
            float in = l < 5 ? 1f : 0.72f;
            c.leaf(x, y + (l < 5 ? 0f : 0.03f), z, (float) Math.cos(a), (float) Math.sin(a), s * 1.15f * in, s * 0.52f * in, s * (l < 5 ? 0.75f : 1.5f), s * 0.05f, (own + l * 0.1f) % 1f, Carpentry.dye(l < 5 ? 0x5F7F55 : 0x7C9A66, 0.85f + 0.25f * own));
        }
        if (up > 0.55f) {
            float r = 0.17f * up;
            c.turned(x, y, z, new float[]{r * 0.5f, r, r * 0.92f, r * 0.45f, 0.01f}, new float[]{0f, r * 0.6f, r * 1.25f, r * 1.70f, r * 1.78f}, 9, Carpentry.CAP + own, Carpentry.dye(0xA3B986, 0.95f), 0f);
        }
    }

    /** Three poles tied at the top and what climbs them. */
    private static void beans(Carpentry c, float x, float y, float z, Piece q, float up, float gone, float own) {
        float high = 1.75f;
        for (int k = 0; k < 3; k++) {
            double a = k * 2.0944 + own;
            float bx = x + (float) Math.cos(a) * 0.24f, bz = z + (float) Math.sin(a) * 0.24f, tx = x - (float) Math.cos(a) * 0.05f, tz = z - (float) Math.sin(a) * 0.05f;
            c.log(bx, y - 0.1f, bz, tx, y + high, tz, 0.022f, 0.018f, Carpentry.LOG, own, Carpentry.dye(HAZEL, 1f), 0.5f, 0f, 0f);
            int leaves = (int) (9 * up * (1f - gone));
            for (int l = 0; l < leaves; l++) {
                float t = (l + 0.6f) / 9.5f, h = hash(bx + l, bz, 25);
                double w = l * 2.39996 + k;
                boolean dry = gone > 0.3f && h < 0.6f;
                c.leaf(bx + (tx - bx) * t, y + high * t, bz + (tz - bz) * t, (float) Math.cos(w), (float) Math.sin(w), 0.22f, 0.095f, 0.05f, 0.09f, h, Carpentry.dye(dry ? 0x9C8E56 : 0x5E7E48, 0.85f + 0.35f * h));
                if (up > 0.75f && h > 0.55f) {
                    // A pod.
                    float px = bx + (tx - bx) * t + 0.06f * (float) Math.cos(w + 1), pz = bz + (tz - bz) * t + 0.06f * (float) Math.sin(w + 1);
                    c.log(px, y + high * t, pz, px, y + high * t - 0.15f, pz, 0.016f, 0.012f, Carpentry.ROPE, h, Carpentry.dye(0x86A35A, 1f), 0f, 0f, 0f);
                }
            }
        }
    }

    private static void pumpkin(Carpentry c, float x, float y, float z, float up, boolean taken, float gone, float own) {
        int leaves = (int) (7 * up * (1f - gone));
        for (int l = 0; l < leaves; l++) {
            double a = l * 2.39996 + own * 9;
            float d = 0.12f + 0.30f * up * (l % 3) / 2f, s = 0.14f + 0.16f * up;
            c.leaf(x + (float) Math.cos(a) * d, y + 0.03f, z + (float) Math.sin(a) * d, (float) Math.cos(a), (float) Math.sin(a), s, s * 0.52f, 0.30f * up, 0.02f, (own + l * 0.13f) % 1f, Carpentry.dye(gone > 0.3f ? 0x8C8654 : 0x5C7A48, 0.85f + 0.3f * own));
        }
        if (taken || up < 0.7f) {
            return;
        }
        float r = 0.13f + 0.15f * (up - 0.5f) * 1.4f * (0.8f + 0.4f * own);
        // Ribs: eight cheeks close together about the stalk.
        int rgb = up < 0.95f ? 0x93954E : 0xB8743A;
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4 + own;
            c.mound(x + (float) Math.cos(a) * r * 0.48f, y - 0.01f, z + (float) Math.sin(a) * r * 0.48f, (float) Math.cos(a), (float) Math.sin(a), r * 0.62f, r * 0.42f, r * 1.25f, own, Carpentry.dye(rgb, 0.92f + 0.10f * (k % 2)), Carpentry.dye(rgb, 0.85f), 1f, Carpentry.CAP);
        }
        c.log(x, y + r * 0.95f, z, x + 0.03f, y + r * 1.45f, z, 0.024f, 0.018f, Carpentry.LOG, own, Carpentry.dye(0x70683E, 1f), 0f, 0f, 0f);
    }

    /** A roof on four posts leaned to nothing, split logs under it with their ends out, a block with an axe in it. */
    private void shed(Carpentry c, Piece q, float full) {
        float g = map.groundAt(q.x, q.z), sx = -q.fz, sz = q.fx, own = hash(q.x, q.z, 31);
        float[] post = Carpentry.dye(POST, 0.95f);
        for (int e = -1; e <= 1; e += 2) {
            float[] f = q.at(0.46f, 1.02f * e), b = q.at(-0.46f, 1.02f * e);
            c.log(f[0], map.groundAt(f[0], f[1]) - 0.15f, f[1], f[0], g + 2.08f, f[1], 0.068f, 0.060f, Carpentry.LOG, 0.3f, post, 1f, 0.006f, 0f);
            c.log(b[0], map.groundAt(b[0], b[1]) - 0.15f, b[1], b[0], g + 1.66f, b[1], 0.068f, 0.060f, Carpentry.LOG, 0.6f, post, 1f, 0.006f, 0f);
        }
        for (int k = 0; k < 2; k++) {
            float[] l = q.at(k == 0 ? 0.46f : -0.46f, -1.18f), r = q.at(k == 0 ? 0.46f : -0.46f, 1.18f);
            float y = g + (k == 0 ? 2.10f : 1.68f);
            c.log(l[0], y, l[1], r[0], y, r[1], 0.055f, 0.050f, Carpentry.LOG, 0.5f, post, 1f, 0f, 0f);
        }
        for (int row = 0; row < 4; row++) {
            for (int k = 0; k < 8; k++) {
                float h = hash(q.x + k, q.z + row, 32), front = -0.60f + 0.40f * row, right = -1.12f + 0.32f * k + 0.10f * (row % 2);
                float[] p = q.at(front, right);
                c.beam(p[0], g + 1.95f + 0.44f * front + 0.018f * row, p[1], new float[]{sx * 0.150f, 0f, sz * 0.150f}, new float[]{q.fx * 0.25f, 0.095f, q.fz * 0.25f}, new float[]{0f, 0.014f, 0f}, h, Carpentry.dye(SHINGLE, 0.76f + 0.4f * h));
            }
        }
        int rows = Math.round(7 * full);
        for (int row = 0; row < rows; row++) {
            for (int k = 0; k < 8; k++) {
                float h = hash(q.x + k, q.z + row, 33), right = -0.82f + 0.234f * k + 0.10f * (row % 2) * 0.5f, y = g + 0.13f + 0.205f * row;
                if (row == rows - 1 && h < 0.35f) {
                    continue;
                }
                float[] a = q.at(-0.38f, right), b = q.at(0.36f + 0.08f * h, right);
                c.log(a[0], y, a[1], b[0], y, b[1], 0.108f, 0.100f + 0.012f * h, Carpentry.LOG, h, Carpentry.dye(BARK, 0.8f + 0.4f * h), 0f, 0f, 0f);
            }
        }
        // The block, and chips about it.
        float[] b = q.at(1.35f, 0.35f);
        float bg = map.groundAt(b[0], b[1]);
        c.log(b[0], bg - 0.05f, b[1], b[0], bg + 0.50f, b[1], 0.27f, 0.25f, Carpentry.LOG, own, Carpentry.dye(BARK, 1f), 0f, 0f, 0f);
        for (int k = 0; k < 12; k++) {
            double a = k * 2.39996;
            float h = hash(b[0] + k, b[1], 34), d = 0.35f + 0.45f * h, x = b[0] + (float) Math.cos(a) * d, z = b[1] + (float) Math.sin(a) * d;
            c.beam(x, map.groundAt(x, z) + 0.02f, z, new float[]{(float) Math.sin(h * 9) * 0.035f, 0f, (float) Math.cos(h * 9) * 0.035f}, new float[]{(float) Math.cos(h * 9) * 0.08f, 0f, -(float) Math.sin(h * 9) * 0.08f}, new float[]{0f, 0.012f, 0f}, h, Carpentry.dye(0xB8A17A, 0.9f + 0.2f * h));
        }
    }

    /** On legs, out of the fox's reach; the ladder is taken in at night by those who remember. */
    private void coop(Carpentry c, Piece q) {
        float g = map.groundAt(q.x, q.z), sx = -q.fz, sz = q.fx, low = 0.55f, eaves = 1.35f, half = 0.52f;
        float[] post = Carpentry.dye(POST, 0.9f), dark = Carpentry.dye(0x18130F, 1f);
        for (int k = 0; k < 4; k++) {
            float[] p = q.at(k < 2 ? 0.44f : -0.44f, k % 2 == 0 ? 0.52f : -0.52f);
            c.log(p[0], map.groundAt(p[0], p[1]) - 0.15f, p[1], p[0], g + eaves, p[1], 0.050f, 0.045f, Carpentry.LOG, 0.2f * k, post, 1f, 0f, 0f);
        }
        c.beam(q.x, g + (low + eaves) / 2f, q.z, new float[]{sx * 0.54f, 0f, sz * 0.54f}, new float[]{0f, (eaves - low) / 2f, 0f}, new float[]{q.fx * 0.44f, 0f, q.fz * 0.44f}, 0.5f, dark);
        for (int face = 0; face < 4; face++) {
            boolean end = face < 2;
            float s = face % 2 == 0 ? 1f : -1f, w = end ? 0.58f : 0.48f;
            for (int k = 0; k < 5; k++) {
                float at = -w + (k + 0.5f) * 2f * w / 5f, h = hash(q.x + k, q.z + face, 41);
                boolean hole = face == 0 && k == 2;
                float bottom = hole ? low + 0.42f : low - 0.03f * h, top = eaves + (end ? (0.58f - Math.abs(at)) * 0.75f : 0f), mid = (bottom + top) / 2f;
                float[] p = end ? q.at(0.47f * s, at) : q.at(at, 0.57f * s);
                float ax = end ? sx : q.fx, az = end ? sz : q.fz, tx = end ? q.fx : sx, tz = end ? q.fz : sz;
                c.beam(p[0], g + mid, p[1], new float[]{ax * w / 5f * 0.95f, 0f, az * w / 5f * 0.95f}, new float[]{0f, (top - bottom) / 2f, 0f}, new float[]{tx * 0.02f, 0f, tz * 0.02f}, h, Carpentry.dye(BOARD, 0.8f + 0.35f * h));
            }
        }
        for (int e = -1; e <= 1; e += 2) {
            for (int k = 0; k < 5; k++) {
                float h = hash(q.x + k, q.z + e, 42), down = 0.12f + 0.155f * k;
                float[] p = q.at(0f, e * down);
                c.beam(p[0], g + eaves + 0.52f - 0.75f * down + 0.012f * k, p[1], new float[]{sx * 0.105f * e, -0.079f, sz * 0.105f * e}, new float[]{q.fx * 0.64f, 0f, q.fz * 0.64f}, new float[]{0f, 0.030f, 0f}, h, Carpentry.dye(STRAW, 0.80f + 0.25f * h));
            }
        }
        // The ladder.
        float[] top = q.at(0.50f, 0f), foot = q.at(1.12f, 0f);
        float fg = map.groundAt(foot[0], foot[1]) + 0.02f;
        c.beam((top[0] + foot[0]) / 2f, (g + low + fg) / 2f, (top[1] + foot[1]) / 2f, new float[]{sx * 0.11f, 0f, sz * 0.11f}, new float[]{q.fx * 0.31f, (fg - g - low) / 2f, q.fz * 0.31f}, new float[]{0f, 0.015f, 0f}, 0.4f, Carpentry.dye(BOARD, 1f));
        for (int k = 0; k < 5; k++) {
            float t = (k + 0.5f) / 5f, x = top[0] + (foot[0] - top[0]) * t, z = top[1] + (foot[1] - top[1]) * t, y = g + low + (fg - g - low) * t + 0.03f;
            c.log(x - sx * 0.12f, y, z - sz * 0.12f, x + sx * 0.12f, y, z + sz * 0.12f, 0.016f, 0.016f, Carpentry.LOG, 0.3f, post, 0f, 0f, 0f);
        }
        // Straw trodden about.
        c.mound(q.at(1.0f, 0.5f)[0], map.groundAt(q.at(1.0f, 0.5f)[0], q.at(1.0f, 0.5f)[1]), q.at(1.0f, 0.5f)[1], q.fx, q.fz, 0.34f, 0.24f, 0.05f, 0.4f, Carpentry.dye(STRAW, 1f), Carpentry.dye(STRAW, 1f), 1f, Carpentry.HAY);
    }

    private void butt(Carpentry c, Piece q) {
        float g = map.groundAt(q.x, q.z), h = hash(q.x, q.z, 51);
        c.barrel(q.x, g, q.z, 0.29f, 0.84f, h, Carpentry.dye(0x8A7048, 0.85f + 0.2f * h), Carpentry.dye(0x3E3B36, 1f));
        c.turned(q.x, g + 0.79f, q.z, new float[]{0.245f, 0.001f}, new float[]{0f, 0.004f}, 12, Carpentry.POOL + 0.4f, Carpentry.dye(0x3E5C68, 1f), 0f);
    }
}
