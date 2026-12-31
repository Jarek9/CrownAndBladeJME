package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Faction;
import com.crownandblade.world.Settlement;
import com.crownandblade.world.Settlements;
import com.crownandblade.world.Unit;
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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * The solid things of a camp: sharpened stakes driven in round it with a way
 * left open between two pennons, and among the tents racks of spears with the
 * shields against them, chests and sacks, a trestle table and firewood.
 *
 * Camps decides where the gear stands and when it is put out and packed; the
 * stakes are set here. Scenery: they stop nobody.
 */
public final class Encampments {

    private static final int ASH = 0xA89A82, OAK = 0x8E7A5E, FRESH = 0xCDB78C, IRON = 0x8C8E92, RUST = 0x4C4640, SACK = 0xC4AE84;
    private static final int PARTS = 14;
    /** Seconds in which one length of the stakes is driven in, or pulled out; and between one length and the next. */
    private static final float DRIVE = 1.8f, PULL = 0.6f, NEXT = 0.7f, NEXT_OUT = 0.08f;
    /** Only so large a band troubles to set stakes. */
    private static final int WORTH = 8;

    private static final class Works {
        final Node node = new Node("encampment");
        final Map<Camps.Thing, Geometry> gear = new IdentityHashMap<>();
        final Geometry[] stakes = new Geometry[PARTS];
        final float[] in = new float[PARTS];
        final float[][] middle = new float[PARTS][];
        final Node[] pennons = new Node[2];
        float since;
        boolean struck;
    }

    private final BattleMap map;
    private final Node node = new Node("encampments");
    private final Material solid;
    private final Map<Camps.Camp, Works> all = new IdentityHashMap<>();
    private final Map<Integer, Mesh> made = new HashMap<>();
    /** Where a stake was just struck, {x, z}. */
    final List<float[]> knocks = new ArrayList<>();
    private boolean begun;
    private float time;

    public Encampments(AssetManager assets, BattleMap map) {
        this.map = map;
        solid = BridgeMesh.timber(assets, false);
        solid.setBoolean("Turning", true);
    }

    public Node node() {
        return node;
    }

    /** For tests: camps, pieces of gear, lengths of stakes, corners of the stakes. */
    public int[] counts() {
        int[] n = {all.size(), 0, 0, 0};
        for (Works w : all.values()) {
            n[1] += w.gear.size();
            for (Geometry g : w.stakes) {
                n[2] += g == null ? 0 : 1;
                n[3] += g == null ? 0 : g.getMesh().getVertexCount();
            }
        }
        return n;
    }

    public void light(float time, ColorRGBA tint, float clouds, float mist, Wind air, float snow, float wet, float blaze) {
        BridgeMesh.light(solid, time, tint, clouds, mist, air, snow, wet, blaze);
    }

    public void fires(Vector4f[] fires, int count) {
        BridgeMesh.fires(solid, fires, count);
    }

    /** @param seconds as the camps are pitched by; none while the game stands */
    void update(List<Camps.Camp> camps, Settlements settlements, Wind wind, float seconds) {
        time += seconds;
        for (Camps.Camp c : camps) {
            Works w = all.get(c);
            if (w == null) {
                w = begin(c, settlements);
                all.put(c, w);
                if (!begun) {
                    // It stood here before anyone looked.
                    java.util.Arrays.fill(w.in, 1f);
                    w.since = 99f;
                }
            }
            if (c.struck && !w.struck) {
                w.struck = true;
                w.since = 0f;
            }
            w.since += seconds;
            for (Map.Entry<Camps.Thing, Geometry> e : w.gear.entrySet()) {
                float up = e.getKey().up;
                e.getValue().setCullHint(up <= 0f ? com.jme3.scene.Spatial.CullHint.Always : com.jme3.scene.Spatial.CullHint.Inherit);
                e.getValue().setLocalScale(Math.max(0.01f, up * up * (3f - 2f * up)));
            }
            for (int k = 0; k < PARTS; k++) {
                if (w.stakes[k] == null) {
                    continue;
                }
                float before = w.in[k];
                if (w.struck) {
                    w.in[k] = w.since > NEXT_OUT * k ? Math.max(0f, before - seconds / PULL) : before;
                } else if (w.since > 2f + NEXT * k) {
                    w.in[k] = Math.min(1f, before + seconds / DRIVE);
                }
                float t = w.in[k];
                w.stakes[k].setCullHint(t <= 0f ? com.jme3.scene.Spatial.CullHint.Always : com.jme3.scene.Spatial.CullHint.Inherit);
                // Each blow sends them a hand's breadth down; pulled, they come straight out.
                float blow = t * 4f, whole = (float) Math.floor(blow), part = Math.min(1f, (blow - whole) * 5f), deep = w.struck ? t : (whole + part) / 5f + (t >= 1f ? 0.2f : 0f);
                w.stakes[k].setLocalTranslation(w.middle[k][0], w.middle[k][1] + 0.75f * (1f - Math.min(1f, deep)), w.middle[k][2]);
                if (!w.struck && Math.floor(before * 4f) != whole && knocks.size() < 16) {
                    knocks.add(new float[]{w.middle[k][0], w.middle[k][2]});
                }
            }
            float down = FastMath.atan2(-wind.dirZ(), wind.dirX());
            for (int k = 0; k < 2; k++) {
                if (w.pennons[k] != null) {
                    float t = w.in[k == 0 ? 0 : PARTS - 1], s = wind.strength();
                    w.pennons[k].setCullHint(t < 1f ? com.jme3.scene.Spatial.CullHint.Always : com.jme3.scene.Spatial.CullHint.Inherit);
                    // The cloth streams from the pole, and swings the more the harder it blows.
                    float swing = (0.10f + 0.22f * s) * (float) Math.sin(time * (2.1f + 2.6f * s) + k * 1.9f), hang = -0.95f * Math.max(0f, 1f - 2.4f * s);
                    w.pennons[k].getChild(1).setLocalRotation(new Quaternion().fromAngleAxis(down + swing, Vector3f.UNIT_Y).mult(new Quaternion().fromAngleAxis(hang + 0.3f * swing, Vector3f.UNIT_Z)));
                }
            }
        }
        begun = true;
        for (Iterator<Map.Entry<Camps.Camp, Works>> i = all.entrySet().iterator(); i.hasNext(); ) {
            Map.Entry<Camps.Camp, Works> e = i.next();
            if (!camps.contains(e.getKey())) {
                e.getValue().node.removeFromParent();
                i.remove();
            }
        }
    }

    // ----------------------------------------------------------------- laying

    private static float hash(float a, float b, int k) {
        return Churchyards.hash(a, b, k);
    }

    private Works begin(Camps.Camp c, Settlements settlements) {
        Works w = new Works();
        node.attachChild(w.node);
        float out = c.ring + 3.4f;
        for (Camps.Thing t : c.things) {
            out = Math.max(out, (float) Math.hypot(t.x - c.x, t.z - c.z) + (t.kind <= Camps.SHELTER ? 3.1f : 2.0f));
            if (t.kind <= Camps.STORES) {
                continue;
            }
            Geometry g = BridgeMesh.unpicked("camp gear", solid);
            int look = (int) (hash(t.x, t.z, 1) * 2.99f);
            g.setMesh(made.computeIfAbsent(t.kind * 100 + look * 1000 + c.faction.ordinal(), k -> gear(t.kind, look, c.faction)));
            g.updateModelBound();
            g.setLocalTranslation(t.x, map.groundAt(t.x, t.z), t.z);
            g.setLocalRotation(new Quaternion().fromAngleAxis(FastMath.atan2(-(c.z - t.z), c.x - t.x), Vector3f.UNIT_Y));
            w.gear.put(t, g);
            w.node.attachChild(g);
        }
        if (c.band.strength() < WORTH || Forts.within(map, c.x, c.z)) {
            return w;
        }
        boolean outlaws = c.faction == Faction.BANDIT;
        // The way in is on the side toward the viewer.
        float gate = (float) (Math.PI * 0.25 + 0.7 * (hash(c.x, c.z, 2) - 0.5)), gap = 1.9f / out, step = (float) (Math.PI * 2 - 2 * gap) / PARTS;
        for (int k = 0; k < PARTS; k++) {
            if (outlaws && hash(c.x + k, c.z, 3) < 0.55f) {
                continue;
            }
            float a0 = gate + gap + step * k, mid = a0 + step / 2f, mx = c.x + (float) Math.cos(mid) * out, mz = c.z + (float) Math.sin(mid) * out, my = map.groundAt(mx, mz);
            int n = Math.max(2, Math.round(step * out / (outlaws ? 0.95f : 0.66f)));
            Carpentry t = new Carpentry();
            for (int q = 0; q < n; q++) {
                float a = a0 + step * (q + 0.5f) / n, h = hash(c.x + q, c.z + k, 4), r = out + 0.25f * (h - 0.5f), ca = (float) Math.cos(a), sa = (float) Math.sin(a), x = c.x + ca * r, z = c.z + sa * r;
                if (open(x, z, settlements)) {
                    stake(t, x - mx, map.groundAt(x, z) - my, z - mz, ca, sa, h);
                }
            }
            if (t.corners() == 0) {
                continue;
            }
            Geometry g = BridgeMesh.unpicked("stakes", solid);
            g.setMesh(t.mesh());
            g.updateModelBound();
            w.stakes[k] = g;
            w.middle[k] = new float[]{mx, my, mz};
            w.node.attachChild(g);
        }
        for (int e = 0; e < 2 && !outlaws; e++) {
            float a = gate + (e == 0 ? gap : -gap) * 0.92f, x = c.x + (float) Math.cos(a) * out, z = c.z + (float) Math.sin(a) * out;
            if (!open(x, z, settlements) || w.stakes[e == 0 ? 0 : PARTS - 1] == null) {
                continue;
            }
            Node p = new Node("pennon");
            p.setLocalTranslation(x, map.groundAt(x, z), z);
            Geometry pole = BridgeMesh.unpicked("pennon pole", solid), cloth = BridgeMesh.unpicked("pennon cloth", solid);
            pole.setMesh(made.computeIfAbsent(1, k -> pole()));
            cloth.setMesh(made.computeIfAbsent(10 + c.faction.ordinal(), k -> pennon(c.faction)));
            pole.updateModelBound();
            cloth.updateModelBound();
            cloth.setLocalTranslation(0f, 4.15f, 0f);
            p.attachChild(pole);
            p.attachChild(cloth);
            w.pennons[e] = p;
            w.node.attachChild(p);
        }
        return w;
    }

    private boolean open(float x, float z, Settlements settlements) {
        if (x < 4 || z < 4 || x > BattleMap.VERTS - 5 || z > BattleMap.VERTS - 5 || !Unit.passable(map, x, z, false) || map.riverDepthAt(x, z) > 0.02f || map.tracks().roadAt(x, z) > 0.25f || map.coverAt(x, z) > 0.6f) {
            return false;
        }
        if (Math.abs(map.groundAt(x + 0.6f, z) - map.groundAt(x - 0.6f, z)) + Math.abs(map.groundAt(x, z + 0.6f) - map.groundAt(x, z - 0.6f)) > 1.9f) {
            return false;
        }
        for (float[] b : map.boulders()) {
            if (Math.hypot(b[0] - x, b[1] - z) < 1.3f * b[3] + 0.2f) {
                return false;
            }
        }
        for (Settlement s : settlements.all()) {
            double d = Math.hypot(s.x - x, s.z - z);
            if (d > s.radius + 22f) {
                continue;
            }
            for (Settlement.House h : s.houses) {
                if (Math.hypot(h.x - x, h.z - z) < 3.2) {
                    return false;
                }
            }
            for (Settlement.Field f : s.fields) {
                if (Math.hypot(f.x - x, f.z - z) < Math.max(f.halfWidth, f.halfDepth) + 0.4f) {
                    return false;
                }
            }
        }
        return true;
    }

    // ---------------------------------------------------------------- drawing

    /** A pole as thick as an arm, hewn to a point, leaning out at whoever comes. */
    private static void stake(Carpentry c, float x, float y, float z, float dx, float dz, float own) {
        float len = 1.45f + 0.35f * own, lean = 0.62f + 0.14f * own, side = 0.16f * (own * 7f % 1f - 0.5f), r = 0.070f + 0.018f * own;
        float tx = x + (dx * lean - dz * side) * len, tz = z + (dz * lean + dx * side) * len, ty = y + len * 0.86f;
        c.log(x - dx * 0.35f, y - 0.45f, z - dz * 0.35f, tx, ty, tz, r * 1.08f, r, Carpentry.LOG, own, Carpentry.dye(OAK, 0.85f + 0.35f * own), 0.4f, 0.006f, 0f);
        float l = (float) Math.sqrt(lean * lean + 0.86f * 0.86f), k = 0.36f / l;
        c.log(tx, ty, tz, tx + dx * lean * k, ty + 0.86f * k, tz + dz * lean * k, r * 1.01f, 0.006f, Carpentry.PLANK, own, Carpentry.dye(FRESH, 0.92f + 0.15f * own), 0f, 0f, 0f);
    }

    static int rgb(Faction f) {
        // Paint and dye a shade paler than the colour on the map, as the tents have it.
        ColorRGBA c = f.colour();
        return Math.round(Math.min(1f, 0.14f + 0.92f * c.r) * 255f) << 16 | Math.round(Math.min(1f, 0.14f + 0.92f * c.g) * 255f) << 8 | Math.round(Math.min(1f, 0.14f + 0.92f * c.b) * 255f);
    }

    private static Mesh pole() {
        Carpentry c = new Carpentry();
        c.log(0f, -0.4f, 0f, 0f, 4.25f, 0f, 0.060f, 0.040f, Carpentry.LOG, 0.4f, Carpentry.dye(ASH, 1f), 0.3f, 0f, 0f);
        c.log(0f, 4.25f, 0f, 0f, 4.36f, 0f, 0.060f, 0.055f, Carpentry.PLANK, 0.4f, Carpentry.dye(IRON, 1f), 0f, 0f, 0f);
        c.log(0f, 4.36f, 0f, 0f, 4.62f, 0f, 0.052f, 0.004f, Carpentry.PLANK, 0.4f, Carpentry.dye(IRON, 1.1f), 0f, 0f, 0f);
        return c.mesh();
    }

    /** Two-tailed, in long ripples, from the pole along +x. */
    private static Mesh pennon(Faction f) {
        Carpentry c = new Carpentry();
        float[] dye = Carpentry.dye(rgb(f), 1f), trim = Carpentry.dye(0xE4DCC4, 1f);
        int n = 8;
        float len = 1.75f, high = 0.78f;
        for (int k = 0; k < n; k++) {
            for (int half = 0; half < 2; half++) {
                float[][] q = new float[4][];
                for (int v = 0; v < 4; v++) {
                    float t = (k + (v == 1 || v == 2 ? 1 : 0)) / (float) n, wave = 0.10f * t * (float) Math.sin(t * 8.5f);
                    // Each tail ends in a point of its own.
                    float top = half == 0 ? 0f : -high * 0.5f, low = half == 0 ? -high * 0.5f : -high, cut = Math.max(0f, (t - 0.55f) / 0.45f);
                    float inner = -high * 0.5f + (half == 0 ? 1f : -1f) * high * 0.40f * cut, outer = (half == 0 ? top - 0.06f * t : low + 0.06f * t);
                    q[v] = new float[]{0.04f + len * t, v < 2 ? outer : inner, wave, t * len, v < 2 ? 0.3f : 0f};
                }
                float slope = 0.10f * (float) Math.cos((k + 0.5f) / n * 8.5f) * 8.5f * (k + 0.5f) / n / len, l = (float) Math.sqrt(1f + slope * slope);
                c.cloth(q, -slope / l, 0f, 1f / l, 0.3f, k == 1 ? trim : dye);
            }
        }
        return c.mesh();
    }

    /** One of the things that Camps puts out, about its own foot, its front toward +x. */
    static Mesh gear(int kind, int look, Faction f) {
        Carpentry c = new Carpentry();
        switch (kind) {
            case Camps.RACK:
                rack(c, look, f);
                break;
            case Camps.CHESTS:
                chests(c, look);
                break;
            case Camps.TABLE:
                table(c, look);
                break;
            default:
                wood(c, look);
        }
        return c.mesh();
    }

    /** Two forked posts and a bar; spears stood against it, shields against their feet, toward +x. */
    private static void rack(Carpentry c, int look, Faction f) {
        float[] post = Carpentry.dye(OAK, 1f), iron = Carpentry.dye(IRON, 1f);
        for (int e = -1; e <= 1; e += 2) {
            c.log(0f, -0.3f, 1.25f * e, 0f, 1.62f, 1.25f * e, 0.070f, 0.060f, Carpentry.LOG, 0.4f, post, 1f, 0.006f, 0f);
            for (int k = -1; k <= 1; k += 2) {
                c.log(0.02f * k, 1.55f, 1.25f * e, 0.12f * k, 1.82f, 1.25f * e, 0.036f, 0.028f, Carpentry.LOG, 0.6f, post, 1f, 0f, 0f);
            }
            c.log(-0.05f, 1.05f, 1.25f * e, -0.75f, -0.1f, 1.25f * e, 0.050f, 0.050f, Carpentry.LOG, 0.8f, post, 1f, 0f, 0f);
        }
        c.log(0f, 1.68f, -1.42f, 0f, 1.68f, 1.42f, 0.055f, 0.050f, Carpentry.LOG, 0.2f, post, 1f, 0.006f, 0f);
        int n = 7;
        for (int k = 0; k < n; k++) {
            float h = hash(k, look, 11), z = -1.02f + 2.04f * k / (n - 1f), lean = 0.10f * (h - 0.5f), high = 3.05f + 0.30f * h, bx = 0.42f, tx = -0.36f;
            c.log(bx, 0.02f, z, tx, high, z + lean, 0.030f, 0.026f, Carpentry.PLANK, h, Carpentry.dye(ASH, 0.85f + 0.3f * h), 0f, 0f, 0f);
            // Socket and blade: narrow at both ends, two flat sides.
            float ux = (tx - bx) / high, uz = lean / high;
            c.log(tx, high - 0.02f, z + lean, tx + ux * 0.12f, high + 0.12f, z + lean + uz * 0.12f, 0.036f, 0.028f, Carpentry.PLANK, h, iron, 0f, 0f, 0f);
            c.beam(tx + ux * 0.20f, high + 0.20f, z + lean + uz * 0.2f, new float[]{0f, 0f, 0.062f}, new float[]{ux * 0.09f, 0.09f, uz * 0.09f}, new float[]{0.012f, 0f, 0f}, h, iron);
            c.log(tx + ux * 0.28f, high + 0.28f, z + lean + uz * 0.28f, tx + ux * 0.52f, high + 0.52f, z + lean + uz * 0.52f, 0.058f, 0.003f, Carpentry.PLANK, h, iron, 0f, 0f, 0f);
        }
        for (int k = 0; k < 3; k++) {
            shield(c, 0.62f + 0.05f * k, -0.86f + 0.84f * k + 0.08f * look, f, k + look);
        }
    }

    /** A round shield leaned back, its face out: boards painted in the lord's colour, a rim and a boss. */
    private static void shield(Carpentry c, float x, float z, Faction f, int look) {
        float r = 0.56f, lean = 0.34f, up = (float) Math.cos(lean), in = (float) Math.sin(lean), y = r * up + 0.02f;
        float[] paint = Carpentry.dye(rgb(f), 0.95f), pale = Carpentry.dye(0xD8CEB4, 1f), iron = Carpentry.dye(IRON, 1f);
        int round = 16;
        for (int k = 0; k < round; k++) {
            double a = k * Math.PI * 2 / round, b = (k + 1) * Math.PI * 2 / round;
            boolean second = look % 3 == 1 ? k / 4 % 2 == 0 : look % 3 == 2 && k < round / 2;
            for (int ring = 0; ring < 3; ring++) {
                float r0 = ring == 0 ? 0f : ring == 1 ? r * 0.45f : r * 0.90f, r1 = ring == 0 ? r * 0.45f : ring == 1 ? r * 0.90f : r, d0 = 0.10f * (1f - r0 / r), d1 = 0.10f * (1f - r1 / r);
                float[][] q = {{r0, (float) a, d0}, {r1, (float) a, d1}, {r1, (float) b, d1}, {r0, (float) b, d0}}, p = new float[4][];
                for (int v = 0; v < 4; v++) {
                    float side = q[v][0] * (float) Math.cos(q[v][1]), high = q[v][0] * (float) Math.sin(q[v][1]), out = q[v][2];
                    p[v] = new float[]{x - in * high + up * out, y + up * high + in * out, z + side, high / r, side / r};
                }
                c.board(p, up, in, 0f, 0.13f * look + 0.2f, ring == 2 ? Carpentry.dye(0x6A5238, 1f) : second ? pale : paint);
            }
        }
        int since = c.corners();
        c.turned(x, y, z, new float[]{0.15f, 0.13f, 0.07f, 0.005f}, new float[]{0f, 0.06f, 0.11f, 0.125f}, 10, Carpentry.CAP + 0.4f, iron, 0f);
        c.tip(since, x, y, z, up, in, 0.09f);
    }

    private static void chests(Carpentry c, int look) {
        chest(c, 0.1f, 0f, -0.75f, 0.62f, look == 1);
        if (look != 2) {
            chest(c, -0.65f, 0f, 0.35f, 0.55f, false);
        }
        c.barrel(-0.5f, 0f, 1.25f - 0.2f * look, 0.36f, 0.98f, 0.3f, Carpentry.dye(0xA08E72, 1f), Carpentry.dye(RUST, 1f));
        c.barrel(0.28f, 0f, 1.32f, 0.34f, 0.92f, 0.7f, Carpentry.dye(0x9A886C, 1f), Carpentry.dye(RUST, 1f));
        float[][] at = {{0.45f, 0f, 0.35f}, {0.55f, 0f, 0.02f}, {0.15f, 0f, 0.42f}, {0.40f, 0.42f, 0.25f}};
        for (int k = 0; k < at.length; k++) {
            float h = hash(k, look, 12);
            c.turned(at[k][0], at[k][1], at[k][2], new float[]{0.17f, 0.27f, 0.29f, 0.23f, 0.08f, 0.13f, 0.03f}, new float[]{0f, 0.10f, 0.34f, 0.54f, 0.64f, 0.73f, 0.74f}, 10, Carpentry.CLOTH + h, Carpentry.dye(SACK, 0.88f + 0.2f * h), 0.016f);
        }
    }

    /** Bound with iron, its lid arched; sometimes thrown open. */
    private static void chest(Carpentry c, float x, float y, float z, float s, boolean open) {
        float w = 1.05f * s, d = 0.62f * s, high = 0.78f * s;
        float[] wood = Carpentry.dye(0xA48E70, 1f), iron = Carpentry.dye(RUST, 1.1f);
        for (int b = 0; b < 3; b++) {
            float yy = y + high * (b + 0.5f) / 3f, t = high / 6f * 0.96f;
            for (int e = -1; e <= 1; e += 2) {
                c.beam(x + d * e, yy, z, new float[]{0f, t, 0f}, new float[]{0f, 0f, w}, new float[]{0.022f, 0f, 0f}, 0.2f * b + 0.1f, Carpentry.dye(0xA48E70, 0.88f + 0.09f * b));
                c.beam(x, yy, z + w * e, new float[]{0f, t, 0f}, new float[]{d, 0f, 0f}, new float[]{0f, 0f, 0.022f}, 0.2f * b + 0.3f, Carpentry.dye(0xA48E70, 0.84f + 0.09f * b));
            }
        }
        c.beam(x, y + high * (open ? 0.55f : 0.9f), z, new float[]{d * 0.97f, 0f, 0f}, new float[]{0f, 0f, w * 0.97f}, new float[]{0f, 0.02f, 0f}, 0.5f, open ? Carpentry.dye(0xB8A070, 1f) : wood);
        for (int k = 0; k < 5; k++) {
            // The lid, of staves; open, it stands up behind.
            double a = Math.PI * (k + 0.5) / 5;
            float px = d * 1.02f * (float) Math.cos(a), py = 0.30f * s * (float) Math.sin(a), nx = 0.30f * (float) Math.cos(a), ny = 0.62f * (float) Math.sin(a), l = (float) Math.hypot(nx, ny);
            nx /= l;
            ny /= l;
            float half = 0.26f * s;
            if (open) {
                c.beam(x - d - py - 0.03f, y + high + d + px, z, new float[]{-nx * half, ny * half, 0f}, new float[]{0f, 0f, w}, new float[]{-ny * 0.02f, nx * 0.02f, 0f}, 0.17f * k, wood);
            } else {
                c.beam(x + px, y + high + py, z, new float[]{-ny * half, nx * half, 0f}, new float[]{0f, 0f, w}, new float[]{nx * 0.02f, ny * 0.02f, 0f}, 0.17f * k, wood);
            }
        }
        for (int e = -1; e <= 1; e += 2) {
            c.beam(x + d + 0.028f, y + high / 2f, z + w * 0.62f * e, new float[]{0f, 0f, 0.045f}, new float[]{0f, high / 2f, 0f}, new float[]{0.008f, 0f, 0f}, 0.4f, iron);
        }
        c.beam(x + d + 0.04f, y + high * 0.86f, z, new float[]{0f, 0f, 0.075f}, new float[]{0f, 0.095f, 0f}, new float[]{0.018f, 0f, 0f}, 0.4f, iron);
    }

    /** Boards on trestles, with what was left of supper. */
    private static void table(Carpentry c, int look) {
        float[] leg = Carpentry.dye(OAK, 0.95f);
        for (int e = -1; e <= 1; e += 2) {
            for (int k = -1; k <= 1; k += 2) {
                c.log(0.42f * k, -0.1f, 0.90f * e, 0.10f * k, 1.16f, 0.90f * e, 0.050f, 0.045f, Carpentry.LOG, 0.4f, leg, 1f, 0f, 0f);
            }
            c.log(-0.40f, 1.16f, 0.90f * e, 0.40f, 1.16f, 0.90f * e, 0.050f, 0.050f, Carpentry.LOG, 0.7f, leg, 1f, 0f, 0f);
            // Benches, split logs on pegs.
            c.beam(0.98f * e, 0.66f, 0f, new float[]{0.17f, 0f, 0f}, new float[]{0f, 0f, 1.15f}, new float[]{0f, 0.045f, 0f}, 0.3f + 0.3f * e, Carpentry.dye(ASH, 0.92f));
            for (int k = -1; k <= 1; k += 2) {
                c.log(0.98f * e, -0.1f, 0.85f * k, 0.98f * e, 0.62f, 0.80f * k, 0.055f, 0.050f, Carpentry.LOG, 0.5f, leg, 1f, 0f, 0f);
            }
        }
        for (int k = 0; k < 4; k++) {
            float h = hash(k, look, 13);
            c.beam(-0.405f + 0.27f * k, 1.235f, 0.03f * (h - 0.5f), new float[]{0.128f, 0f, 0f}, new float[]{0f, 0f, 1.32f}, new float[]{0f, 0.026f, 0f}, h, Carpentry.dye(ASH, 0.88f + 0.25f * h));
        }
        for (int k = 0; k < 5; k++) {
            float h = hash(k, look, 14), x = (k % 2 == 0 ? 0.24f : -0.26f), z = -0.95f + 0.46f * k, y = 1.262f;
            if (k == 1 + look % 2) {
                c.turned(x, y, z, new float[]{0.10f, 0.145f, 0.12f, 0.065f, 0.080f}, new float[]{0f, 0.12f, 0.24f, 0.32f, 0.38f}, 12, Carpentry.CAP + h, Carpentry.dye(0xA8806A, 1f), 0f);
            } else if (k == 4 - look) {
                for (int q = 0; q < 3; q++) {
                    c.mound(x + 0.10f * q - 0.08f, y - 0.01f, z + 0.13f * q - 0.10f, 0.7f, 0.7f, 0.15f, 0.10f, 0.12f, h, Carpentry.dye(0xC4A67C, 1f), Carpentry.dye(0xA88A62, 1f), 1f, Carpentry.CAP);
                }
            } else {
                c.turned(x, y, z, new float[]{0.07f, 0.13f, 0.14f, 0.12f, 0.02f}, new float[]{0f, 0.05f, 0.085f, 0.075f, 0.045f}, 12, Carpentry.CAP + h, Carpentry.dye(0xB09468, 1f), 0f);
            }
        }
    }

    private static void wood(Carpentry c, int look) {
        int row = 0, left = 5 + look % 2;
        while (left > 0) {
            for (int k = 0; k < left; k++) {
                float h = hash(k, row + look * 7, 15), x = (k - (left - 1) / 2f) * 0.25f, y = 0.12f + 0.205f * row;
                c.log(x, y, -0.68f - 0.10f * h, x, y, 0.70f - 0.10f * h, 0.122f, 0.112f, Carpentry.LOG, h, Carpentry.dye(0x9A8A74, 0.8f + 0.4f * h), 0f, 0.008f, 0f);
            }
            row++;
            left--;
        }
        c.log(1.15f, -0.05f, 0.35f, 1.15f, 0.52f, 0.35f, 0.29f, 0.27f, Carpentry.LOG, 0.4f, Carpentry.dye(0x9A8A74, 1f), 0f, 0f, 0f);
        // The axe left in the block.
        c.log(1.10f, 0.60f, 0.30f, 0.86f, 1.22f, -0.10f, 0.026f, 0.030f, Carpentry.PLANK, 0.6f, Carpentry.dye(ASH, 1f), 0f, 0f, 0f);
        c.beam(1.14f, 0.60f, 0.35f, new float[]{0.05f, 0.05f, 0.05f}, new float[]{0.05f, -0.12f, 0.07f}, new float[]{0.015f, 0f, -0.012f}, 0.6f, Carpentry.dye(IRON, 1f));
    }
}
