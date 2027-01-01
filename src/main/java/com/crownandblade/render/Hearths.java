package com.crownandblade.render;

import com.crownandblade.render.bake.Structures;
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
import com.jme3.scene.Spatial;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * What people gather round: the camp fire with a cauldron hung over it and
 * the ashes it leaves, and at a harvest home the bonfire, the tables laid
 * with food, the crown of corn on its pole and the garland with its lanterns.
 * The flames themselves are drawn by WorldSprites; who keeps the feast is in
 * Revel.
 */
public final class Hearths {

    private static final int GREY = 0xA8A298, WARM = 0xB09E88, CHAR = 0x3A342E, BARK = 0x92806A, POLE = 0xA8987C, IRON = 0x56524C, HEMP = 0xC4B48E, OAK = 0x94836A, BOARD = 0xB09C7C, LINEN = 0xECE4D0, EAR = 0xE2C272, HUSK = 0xC8A860, LEAF = 0x7E9660;
    private static final int[] RIBBONS = {0xC05A50, 0xE8DEC4, 0x5E84A8, 0xDCB45C};
    /** The bonfire at its foot and how high it is stacked. */
    static final float ROUND = 0.95f, STACK = 2.6f;
    /** Seconds the ashes of a bonfire are seen, and the last of them going. */
    private static final float ASHES = 45f, FADE = 8f;

    private static final int COLD = 0, GLOW = 1, TRIPOD = 2, LOGS = 3, EMBERS = 4, TABLE = 5, CROWN = 6, GARLAND = 7, LANTERNS = 8, DARK = 9, BURNT = 10;

    private static final class Camp {
        final Node node = new Node("hearth");
        Geometry cold, glow, tripod, shade;
    }

    private static final class Feast {
        final Node node = new Node("bonfire"), stack = new Node("stack");
        Geometry ash, shade;
        final Map<float[], Node> things = new IdentityHashMap<>();
        /** Seconds since it went out. */
        float gone;
        boolean now;
    }

    private final AssetManager assets;
    private final BattleMap map;
    private final Node node = new Node("hearths");
    private final Material solid;
    private final Map<Integer, Mesh> meshes = new HashMap<>();
    private final Map<Camps.Camp, Camp> camps = new IdentityHashMap<>();
    private final Map<Settlement, Feast> feasts = new IdentityHashMap<>();

    public Hearths(AssetManager assets, BattleMap map) {
        this.assets = assets;
        this.map = map;
        solid = BridgeMesh.timber(assets, false);
        solid.setBoolean("Turning", true);
    }

    public Node node() {
        return node;
    }

    /** For tests: camp fires, bonfires, corners of the largest mesh. */
    public int[] counts() {
        int most = 0;
        for (int k = COLD; k <= BURNT; k++) {
            most = Math.max(most, mesh(k).getVertexCount());
        }
        return new int[]{camps.size(), feasts.size(), most};
    }

    public void light(float time, ColorRGBA tint, float clouds, float mist, Wind air, float snow, float wet, float blaze) {
        // So near a fire it does not lie long.
        BridgeMesh.light(solid, time, tint, clouds, mist, air, snow * 0.25f, wet, blaze);
    }

    public void fires(Vector4f[] fires, int count) {
        BridgeMesh.fires(solid, fires, count);
    }

    // ------------------------------------------------------------ what is shown

    private Geometry part(Node to, int what) {
        Geometry g = BridgeMesh.unpicked("hearth", solid);
        g.setMesh(mesh(what));
        g.updateModelBound();
        to.attachChild(g);
        return g;
    }

    private static void put(Spatial s, boolean on) {
        s.setCullHint(on ? Spatial.CullHint.Inherit : Spatial.CullHint.Always);
    }

    private static float smooth(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return t * t * (3f - 2f * t);
    }

    /** All the camp fires there are. */
    void camps(List<Camps.Camp> all) {
        for (Camps.Camp c : all) {
            Camp q = camps.get(c);
            if (q == null) {
                q = new Camp();
                camps.put(c, q);
                node.attachChild(q.node);
                q.node.setLocalRotation(new Quaternion().fromAngleAxis(c.x * 3f + c.z, Vector3f.UNIT_Y));
                q.cold = part(q.node, COLD);
                q.glow = part(q.node, GLOW);
                q.tripod = part(q.node, TRIPOD);
                Shade dark = new Shade(map);
                dark.under(c.x, c.z, 1.1f, 0.3f, 0.45f);
                q.shade = dark.done(assets);
                node.attachChild(q.shade);
            }
            boolean lit = !c.struck && c.band.campfireLit;
            float there = c.struck ? c.ashes() : 1f;
            put(q.node, there > 0f);
            put(q.shade, there > 0.5f);
            put(q.glow, lit || c.struck && c.gone < 6f);
            put(q.tripod, !c.struck);
            // Grass and rain close over it in the end.
            q.node.setLocalTranslation(c.x, map.groundAt(c.x, c.z) - 0.42f * (1f - there), c.z);
        }
        if (camps.size() > all.size()) {
            for (Iterator<Map.Entry<Camps.Camp, Camp>> i = camps.entrySet().iterator(); i.hasNext(); ) {
                Map.Entry<Camps.Camp, Camp> e = i.next();
                if (!all.contains(e.getKey())) {
                    e.getValue().node.removeFromParent();
                    e.getValue().shade.removeFromParent();
                    i.remove();
                }
            }
        }
    }

    /** Once a frame, before feast: those that nobody asked for are burning down, and then cold. */
    void begin(float seconds) {
        for (Iterator<Feast> i = feasts.values().iterator(); i.hasNext(); ) {
            Feast f = i.next();
            if (!f.now) {
                f.gone += seconds;
                put(f.stack, false);
                for (Node n : f.things.values()) {
                    n.removeFromParent();
                }
                f.things.clear();
                float there = Math.min(1f, (ASHES - f.gone) / FADE);
                if (there <= 0f) {
                    f.node.removeFromParent();
                    f.shade.removeFromParent();
                    i.remove();
                    continue;
                }
                Vector3f at = f.ash.getLocalTranslation();
                f.ash.setLocalTranslation(at.x, -0.32f * (1f - there), at.z);
            }
            f.now = false;
        }
    }

    /** @param blazes how high the bonfire is, 0..1 */
    void bonfire(Settlement s, float blazes) {
        Feast f = feasts.get(s);
        float x = s.x + Settlement.FEAST_OFFSET, z = s.z + Settlement.FEAST_OFFSET;
        if (f == null) {
            f = new Feast();
            feasts.put(s, f);
            node.attachChild(f.node);
            f.node.setLocalTranslation(x, map.groundAt(x, z), z);
            f.node.attachChild(f.stack);
            part(f.stack, LOGS);
            part(f.stack, EMBERS);
            f.ash = part(f.node, BURNT);
            Shade dark = new Shade(map);
            dark.under(x, z, 1.25f, 1.4f, 0.45f);
            f.shade = dark.done(assets);
            node.attachChild(f.shade);
        }
        f.now = true;
        f.gone = 0f;
        put(f.stack, blazes > 0.02f);
        // It is stacked as they gather, and falls in as it burns down.
        f.stack.setLocalScale(1f + 0.12f * (1f - blazes), 0.18f + 0.82f * smooth(blazes), 1f + 0.12f * (1f - blazes));
        f.ash.setLocalTranslation(0f, 0f, 0f);
    }

    /** A table, the crown or the garland of a party. */
    void thing(Settlement s, float[] t, float laid, boolean lamps) {
        Feast f = feasts.get(s);
        if (f == null) {
            return;
        }
        int what = (int) t[2];
        Node n = f.things.get(t);
        if (n == null) {
            n = new Node("feast");
            f.things.put(t, n);
            node.attachChild(n);
            n.setLocalTranslation(t[0], map.groundAt(t[0], t[1]), t[1]);
            part(n, what == Structures.FEAST_CROWN ? CROWN : what == Structures.FEAST_GARLAND ? GARLAND : TABLE);
            if (what == Structures.FEAST_GARLAND) {
                part(n, LANTERNS);
                part(n, DARK);
            } else if (what != Structures.FEAST_CROWN) {
                float[] d = WorldSprites.ahead(what);
                n.setLocalRotation(new Quaternion().fromAngleAxis((float) Math.atan2(-d[1], d[0]), Vector3f.UNIT_Y));
            }
        }
        if (what == Structures.FEAST_GARLAND) {
            put(n.getChild(1), lamps);
            put(n.getChild(2), !lamps);
        }
        put(n, laid > 0.02f);
        n.setLocalScale(1f, Math.max(0.03f, smooth(laid)), 1f);
    }

    // -------------------------------------------------------------- the making

    private Mesh mesh(int what) {
        return meshes.computeIfAbsent(what, k -> {
            Carpentry c = new Carpentry();
            switch (k) {
                case COLD:
                    hearth(c, 0.98f, 11, 0.15f);
                    billets(c, 7, 0.78f, false);
                    break;
                case GLOW:
                    embers(c, 30, 0.56f, 0.075f);
                    billets(c, 7, 0.50f, true);
                    break;
                case TRIPOD:
                    tripod(c);
                    break;
                case LOGS:
                    stack(c);
                    break;
                case EMBERS:
                    embers(c, 70, 0.88f, 0.12f);
                    break;
                case BURNT:
                    hearth(c, 1.22f, 0, 0f);
                    for (int i = 0; i < 16; i++) {
                        float h = hash(i, 4f, 741), a = i * 2.4f, d = 0.95f * (float) Math.sqrt((i + 0.5f) / 16f), b = h * 9f;
                        c.log(d * cos(a), 0.08f, d * sin(a), d * cos(a) + 0.45f * cos(b), 0.11f + 0.05f * h, d * sin(a) + 0.45f * sin(b), 0.085f, 0.045f, Carpentry.LOG, h, Carpentry.dye(CHAR, 0.9f + 0.6f * h), 0f, 0f, 0f);
                    }
                    break;
                case TABLE:
                    table(c);
                    break;
                case CROWN:
                    crown(c);
                    break;
                case GARLAND:
                    garland(c);
                    break;
                default:
                    lanterns(c, k == LANTERNS);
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

    /** A patch of ash, grey in the middle and black about it, in a ring of stones if there are any. */
    private static void hearth(Carpentry c, float r, int stones, float size) {
        float[] black = Carpentry.dye(0x6A6058, 1f), grey = Carpentry.dye(0xC0BAB2, 1f);
        int n = 20;
        for (int q = 0; q < 4; q++) {
            for (int k = 0; k < n; k++) {
                for (int[] t : new int[][]{{0, 0}, {0, 1}, {1, 1}, {0, 0}, {1, 1}, {1, 0}}) {
                    int i = (k + t[1]) % n;
                    float u = (q + t[0]) / 4f, a = i * 6.2832f / n, d = r * u * (1f + 0.10f * (hash(i, 1f, 742) - 0.5f) * u);
                    c.corner(d * cos(a), 0.13f - 0.15f * u * u, d * sin(a), 0.25f * u * cos(a), 0.97f, 0.25f * u * sin(a), d * cos(a), d * sin(a), Carpentry.SOIL + 0.4f, 9f, u < 0.6f ? grey : black, 0f);
                }
            }
        }
        for (int k = 0; k < stones; k++) {
            float a = k * 6.2832f / stones, h = hash(k, 2f, 742), s = size * (0.9f + 0.5f * h);
            c.crag(r * cos(a), s * 0.45f, r * sin(a), cos(a), sin(a), s * 1.5f, s * 0.95f, s * 1.1f, h, Carpentry.dye(h < 0.35f ? WARM : GREY, 0.66f + 0.36f * h), false);
        }
    }

    /** Wood laid in a star, its inner ends burnt; or only those ends, alight. */
    private static void billets(Carpentry c, int n, float far, boolean alight) {
        for (int k = 0; k < n; k++) {
            float a = k * 6.2832f / n + 0.3f, h = hash(k, 3f, 743), y = 0.13f + 0.10f * (k % 3) / 2f, r = 0.066f + 0.02f * h;
            float ix = 0.10f * cos(a + 0.9f), iz = 0.10f * sin(a + 0.9f), mx = 0.40f * cos(a), mz = 0.40f * sin(a);
            int since = c.corners();
            if (alight) {
                c.log(ix, y + 0.17f, iz, mx, y + 0.07f, mz, r * 1.04f, r * 1.05f, Carpentry.LOG, h, Carpentry.dye(CHAR, 1f), 0f, 0.01f, 0f);
                c.kindle(since, Carpentry.COALS + h * 0.98f, 0.9f);
            } else {
                c.log(ix, y + 0.17f, iz, mx, y + 0.07f, mz, r, r, Carpentry.LOG, h, Carpentry.dye(CHAR, 1.1f), 0f, 0.01f, 0f);
                c.log(mx, y + 0.07f, mz, far * cos(a), y, far * sin(a), r, r * 1.05f, Carpentry.LOG, h, Carpentry.dye(BARK, 0.80f + 0.3f * h), 0f, 0.01f, 0f);
            }
        }
    }

    private static void embers(Carpentry c, int n, float far, float size) {
        for (int k = 0; k < n; k++) {
            float a = k * 2.39996f, d = far * (float) Math.sqrt((k + 0.5f) / n), h = hash(k, 5f, 744), s = size * (0.75f + 0.6f * h);
            int since = c.corners();
            c.crag(d * cos(a), 0.12f + 0.06f * h, d * sin(a), 1f, 0f, s * 1.2f, s * 0.8f, s, h, Carpentry.dye(CHAR, 1f), false);
            c.kindle(since, Carpentry.COALS + h * 0.98f, 1f);
        }
    }

    /** Three poles lashed at the top, a chain with its hook, the cauldron full, and a ladle in it. */
    private static void tripod(Carpentry c) {
        float[] iron = Carpentry.dye(IRON, 1f), pole = Carpentry.dye(POLE, 0.95f);
        float top = 3.15f;
        for (int k = 0; k < 3; k++) {
            float a = k * 2.0944f + 0.5f;
            c.log(1.30f * cos(a), -0.08f, 1.30f * sin(a), -0.13f * cos(a), top + 0.20f, -0.13f * sin(a), 0.062f, 0.046f, Carpentry.PILE, 0.2f + 0.3f * k, pole, 0f, 0.005f, -99f);
        }
        for (int k = 0; k < 4; k++) {
            c.turned(0f, top - 0.16f + 0.05f * k, 0f, new float[]{0.125f, 0.135f, 0.125f}, new float[]{0f, 0.025f, 0.05f}, 10, Carpentry.ROPE + 0.4f, Carpentry.dye(HEMP, 0.9f + 0.05f * k), 0f);
        }
        float hang = 2.16f;
        for (int k = 0; k < 9; k++) {
            // Links, one across the next.
            float y = top - 0.16f - (top - 0.16f - hang) * k / 9f, next = y - (top - 0.16f - hang) / 9f;
            for (int e = -1; e <= 1; e += 2) {
                float x = k % 2 == 0 ? 0.024f * e : 0f, z = k % 2 == 0 ? 0f : 0.024f * e;
                c.log(x, y + 0.012f, z, x, next - 0.012f, z, 0.011f, 0.011f, Carpentry.CAP, 0.4f, iron, 0f, 0f, 0f);
            }
        }
        float foot = 1.28f;
        c.turned(0f, foot, 0f, new float[]{0.03f, 0.24f, 0.38f, 0.435f, 0.42f, 0.375f, 0.395f, 0.43f, 0.43f, 0.385f, 0.36f}, new float[]{0f, 0.035f, 0.13f, 0.28f, 0.41f, 0.49f, 0.53f, 0.545f, 0.575f, 0.575f, 0.49f}, 20, Carpentry.CAP + 0.5f, iron, 0f);
        c.turned(0f, foot + 0.48f, 0f, new float[]{0.372f, 0.18f, 0.001f}, new float[]{0f, 0.012f, 0.014f}, 18, Carpentry.CAP + 0.3f, Carpentry.dye(0xB8905A, 1f), 0f);
        for (int k = 0; k < 11; k++) {
            float a = k * 2.4f, d = 0.29f * (float) Math.sqrt((k + 0.5f) / 11f), h = hash(k, 1f, 745);
            Monuments.ball(c, d * cos(a), foot + 0.495f, d * sin(a), 0.030f + 0.014f * h, h < 0.35f ? 0xD08A50 : h < 0.7f ? 0xE0D2A4 : 0x94A866);
        }
        for (int k = 0; k < 10; k++) {
            float a = k * 0.31416f, b = a + 0.31416f;
            c.log(0.42f * cos(a), foot + 0.53f + 0.36f * sin(a), 0f, 0.42f * cos(b), foot + 0.53f + 0.36f * sin(b), 0f, 0.017f, 0.017f, Carpentry.CAP, 0.4f, iron, 0f, 0f, 0f);
        }
        for (int k = 0; k < 3; k++) {
            float a = k * 2.0944f;
            c.log(0.22f * cos(a), foot + 0.05f, 0.22f * sin(a), 0.27f * cos(a), foot - 0.10f, 0.27f * sin(a), 0.030f, 0.020f, Carpentry.CAP, 0.4f, iron, 0f, 0f, 0f);
        }
        c.log(0.10f, foot + 0.46f, 0.16f, 0.50f, foot + 0.98f, 0.34f, 0.018f, 0.016f, Carpentry.PILE, 0.4f, Carpentry.dye(0xC0A67E, 1f), 0f, 0f, -99f);
    }

    /** The bonfire: lengths laid crosswise and others stood up against them, black where it has caught. */
    private static void stack(Carpentry c) {
        for (int row = 0; row < 5; row++) {
            for (int k = -1; k <= 1; k++) {
                float h = hash(row, k, 751), half = 0.78f - 0.07f * row, y = 0.18f + 0.23f * row, off = 0.44f * k * (1f - 0.09f * row), r = 0.105f + 0.02f * h;
                float[] rgb = Carpentry.dye(row < 3 ? CHAR : BARK, 0.9f + 0.4f * h);
                if (row % 2 == 0) {
                    c.log(-half, y, off, half, y, off, r, r * 0.95f, Carpentry.LOG, h, rgb, 0f, 0.006f, 0f);
                } else {
                    c.log(off, y, -half, off, y, half, r, r * 0.95f, Carpentry.LOG, h, rgb, 0f, 0.006f, 0f);
                }
            }
        }
        for (int k = 0; k < 15; k++) {
            float a = k * 2.39996f, h = hash(k, 2f, 751), foot = ROUND * (0.92f + 0.12f * h), high = STACK * (0.70f + 0.30f * hash(k, 3f, 751)), mid = 0.42f, r = 0.088f + 0.03f * h;
            float fx = foot * cos(a), fz = foot * sin(a), tx = -0.10f * cos(a), tz = -0.10f * sin(a), mx = fx + (tx - fx) * mid, my = high * mid, mz = fz + (tz - fz) * mid;
            c.log(fx, 0f, fz, mx, my, mz, r, r * 0.92f, Carpentry.LOG, h, Carpentry.dye(CHAR, 1f + 0.4f * h), 0f, 0.006f, 0f);
            c.log(mx, my, mz, tx, high, tz, r * 0.92f, r * 0.80f, Carpentry.LOG, h, Carpentry.dye(BARK, 0.72f + 0.34f * h), 0f, 0.006f, 0f);
        }
        for (int k = 0; k < 40; k++) {
            // Faggots of brushwood about the foot.
            float a = k * 2.39996f, h = hash(k, 6f, 751), d = ROUND * (0.85f + 0.25f * h), b = a + 1.3f + h;
            c.log(d * cos(a), 0.05f + 0.25f * h, d * sin(a), d * cos(a) + 0.34f * cos(b), 0.14f + 0.35f * h, d * sin(a) + 0.34f * sin(b), 0.018f, 0.007f, Carpentry.ROPE, h, Carpentry.dye(0x6E5E4C, 0.8f + 0.4f * h), 0f, 0f, 0f);
        }
    }

    // ---------------------------------------------------------------- the feast

    private static final float TOP = 1.27f, LONG = 1.68f, BROAD = 0.56f;

    /** A board on trestles, its length along z, benches to both sides of it, and the feast set out. */
    private static void table(Carpentry c) {
        float[] leg = Carpentry.dye(OAK, 0.95f), linen = Carpentry.dye(LINEN, 1f), red = Carpentry.dye(0xC0685A, 1f);
        for (int e = -1; e <= 1; e += 2) {
            for (int k = -1; k <= 1; k += 2) {
                c.log(0.46f * k, -0.1f, 1.20f * e, 0.12f * k, TOP - 0.07f, 1.20f * e, 0.054f, 0.048f, Carpentry.PILE, 0.4f, leg, 0f, 0f, -99f);
                c.log(1.02f * e, -0.1f, 1.30f * k, 1.02f * e, 0.64f, 1.24f * k, 0.056f, 0.052f, Carpentry.PILE, 0.5f, leg, 0f, 0f, -99f);
            }
            c.log(-0.42f, TOP - 0.07f, 1.20f * e, 0.42f, TOP - 0.07f, 1.20f * e, 0.050f, 0.050f, Carpentry.LOG, 0.7f, leg, 1f, 0f, 0f);
            c.beam(1.02f * e, 0.67f, 0f, v(0.18f, 0f, 0f), v(0f, 0f, 1.60f), v(0f, 0.042f, 0f), 0.3f + 0.3f * e, Carpentry.dye(BOARD, 0.94f));
        }
        c.log(0f, 0.45f, -1.20f, 0f, 0.45f, 1.20f, 0.040f, 0.040f, Carpentry.LOG, 0.3f, leg, 1f, 0f, 0f);
        for (int k = 0; k < 4; k++) {
            float h = hash(k, 1f, 761);
            c.beam(-0.42f + 0.28f * k, TOP - 0.02f, 0.03f * (h - 0.5f), v(0.135f, 0f, 0f), v(0f, 0f, LONG), v(0f, 0.026f, 0f), h, Carpentry.dye(BOARD, 0.88f + 0.25f * h));
        }
        // A runner of linen down it and over the ends, with a red border.
        float y = TOP + 0.012f, w = 0.33f;
        c.cloth(new float[][]{{-w, y, -LONG - 0.01f, 0f, 0f}, {w, y, -LONG - 0.01f, 0.6f, 0f}, {w, y, LONG + 0.01f, 0.6f, 3f}, {-w, y, LONG + 0.01f, 0f, 3f}}, 0f, 1f, 0f, 0.3f, linen);
        for (int e = -1; e <= 1; e += 2) {
            float z = (LONG + 0.012f) * e, low = (LONG + 0.05f) * e;
            c.cloth(new float[][]{{-w, y, z, 0f, 0f}, {w, y, z, 0.6f, 0f}, {w, y - 0.36f, low, 0.6f, 0.4f}, {-w, y - 0.36f, low, 0f, 0.4f}}, 0f, 0.1f, e, 0.3f, linen);
            c.cloth(new float[][]{{-w, y - 0.36f, low, 0f, 0f}, {w, y - 0.36f, low, 0.6f, 0f}, {w, y - 0.42f, low + 0.005f * e, 0.6f, 0.1f}, {-w, y - 0.42f, low + 0.005f * e, 0f, 0.1f}}, 0f, 0.1f, e, 0.3f, red);
        }
        y += 0.004f;
        for (int k = 0; k < 4; k++) {
            // Loaves, scored.
            float z = -1.42f + 0.24f * k, x = 0.13f * ((k & 1) * 2 - 1), h = hash(k, 2f, 761);
            c.mound(x, y - 0.02f, z, 0.8f, 0.6f, 0.18f, 0.12f, 0.15f, h, Carpentry.dye(0xC89C68, 1f), Carpentry.dye(0xB88A58, 1f), 1f, Carpentry.CAP);
            for (int i = -1; i <= 1; i++) {
                c.log(x + 0.07f * i - 0.03f, y + 0.120f, z - 0.03f, x + 0.07f * i + 0.03f, y + 0.120f, z + 0.05f, 0.011f, 0.011f, Carpentry.CAP, 0.4f, Carpentry.dye(0xEAD6AC, 1f), 0f, 0f, 0f);
            }
        }
        c.turned(0.02f, y, -0.46f, new float[]{0.165f, 0.175f, 0.175f, 0.16f, 0.001f}, new float[]{0f, 0.02f, 0.11f, 0.13f, 0.132f}, 18, Carpentry.CAP + 0.4f, Carpentry.dye(0xE8C476, 1f), 0f);
        roast(c, 0f, y, 0.20f);
        for (int i = 0; i < 2; i++) {
            jug(c, 0.05f - 0.14f * i, y, 0.86f + 0.42f * i, i == 0 ? 0xB47A5C : 0x9A8A6A);
        }
        for (int i = 0; i < 10; i++) {
            float z = -1.36f + 0.68f * (i >> 1), x = (i & 1) == 0 ? 0.42f : -0.42f, h = hash(i, 3f, 761);
            c.turned(x, y - 0.012f, z, new float[]{0.055f, 0.105f, 0.112f, 0.095f, 0.02f}, new float[]{0f, 0.035f, 0.062f, 0.055f, 0.030f}, 12, Carpentry.CAP + h, Carpentry.dye(0xC0A47C, 0.9f + 0.2f * h), 0f);
            mug(c, x * 0.97f, y - 0.012f, z + 0.22f, i % 3 == 0);
        }
        // Ears of corn and poppies strewn down the middle.
        for (int i = 0; i < 14; i++) {
            float h = hash(i, 4f, 761), z = -1.5f + 3.0f * i / 13f, x = (i % 2 == 0 ? 0.24f : -0.24f) + 0.05f * h, a = h * 9f;
            c.log(x - 0.07f * cos(a), y + 0.014f, z - 0.07f * sin(a), x + 0.07f * cos(a), y + 0.020f, z + 0.07f * sin(a), 0.010f, 0.026f, Carpentry.ROPE, h, Carpentry.dye(EAR, 1f), 0f, 0f, 0f);
            if (i % 4 == 1) {
                Monuments.ball(c, x, y + 0.022f, z + 0.09f, 0.026f, i % 8 == 1 ? 0xD05A4C : 0x6A86C4);
            }
        }
        c.barrel(0.35f, 0f, LONG + 0.62f, 0.33f, 0.86f, 0.4f, Carpentry.dye(0xB49A76, 1f), Carpentry.dye(IRON, 1.1f));
        c.log(0.66f, 0.26f, LONG + 0.62f, 0.80f, 0.25f, LONG + 0.62f, 0.026f, 0.022f, Carpentry.PILE, 0.4f, Carpentry.dye(0xD0B88E, 1f), 0f, 0f, -99f);
    }

    private static void roast(Carpentry c, float x, float y, float z) {
        // A roast on its platter, apples about it.
        c.turned(x, y, z, new float[]{0.20f, 0.30f, 0.31f, 0.27f, 0.02f}, new float[]{0f, 0.02f, 0.04f, 0.034f, 0.026f}, 20, Carpentry.CAP + 0.6f, Carpentry.dye(0xB8A07C, 1f), 0f);
        float[] meat = Carpentry.dye(0xB07448, 1f), dark = Carpentry.dye(0x9A6440, 1f);
        c.mound(x, y + 0.01f, z, 0f, 1f, 0.24f, 0.155f, 0.23f, 0.4f, meat, dark, 1f, Carpentry.CAP);
        for (int e = -1; e <= 1; e += 2) {
            c.log(x + 0.09f * e, y + 0.10f, z + 0.12f, x + 0.13f * e, y + 0.17f, z + 0.27f, 0.056f, 0.026f, Carpentry.CAP, 0.5f, meat, 0f, 0f, 0f);
            c.log(x + 0.13f * e, y + 0.17f, z + 0.27f, x + 0.14f * e, y + 0.20f, z + 0.33f, 0.016f, 0.020f, Carpentry.CAP, 0.4f, Carpentry.dye(0xECE2CC, 1f), 0f, 0f, 0f);
            c.log(x + 0.13f * e, y + 0.13f, z - 0.10f, x + 0.16f * e, y + 0.10f, z + 0.06f, 0.040f, 0.022f, Carpentry.CAP, 0.5f, dark, 0f, 0f, 0f);
        }
        for (int i = 0; i < 9; i++) {
            float a = i * 0.698f;
            Monuments.ball(c, x + 0.225f * cos(a), y + 0.068f, z + 0.265f * sin(a), 0.044f, i % 3 == 0 ? 0xB4C068 : 0xC8584A);
        }
    }

    private static void jug(Carpentry c, float x, float y, float z, int rgb) {
        float[] clay = Carpentry.dye(rgb, 1f);
        c.turned(x, y, z, new float[]{0.075f, 0.120f, 0.128f, 0.075f, 0.060f, 0.078f, 0.060f}, new float[]{0f, 0.06f, 0.14f, 0.25f, 0.30f, 0.345f, 0.335f}, 14, Carpentry.CAP + 0.4f, clay, 0f);
        for (int i = 0; i < 5; i++) {
            float a = -1.35f + 0.54f * i, b = a + 0.54f;
            c.log(x + 0.075f + 0.085f * cos(a), y + 0.21f + 0.095f * sin(a), z, x + 0.075f + 0.085f * cos(b), y + 0.21f + 0.095f * sin(b), z, 0.016f, 0.016f, Carpentry.CAP, 0.4f, clay, 0f, 0f, 0f);
        }
    }

    private static void mug(Carpentry c, float x, float y, float z, boolean foams) {
        float[] wood = Carpentry.dye(0xB49468, 1f);
        c.turned(x, y, z, new float[]{0.052f, 0.056f, 0.050f, 0.046f}, new float[]{0f, 0.125f, 0.125f, 0.095f}, 11, Carpentry.CAP + 0.4f, wood, 0f);
        c.turned(x, y + 0.03f, z, new float[]{0.057f, 0.058f}, new float[]{0f, 0.018f}, 11, Carpentry.CAP + 0.5f, Carpentry.dye(IRON, 1.2f), 0f);
        c.turned(x, y + (foams ? 0.122f : 0.10f), z, new float[]{0.049f, 0.030f, 0.001f}, new float[]{0f, foams ? 0.018f : 0.001f, foams ? 0.022f : 0.002f}, 10, Carpentry.CAP + 0.3f, Carpentry.dye(foams ? 0xF0EAD8 : 0xB88848, 1f), 0f);
        for (int i = 0; i < 4; i++) {
            float a = -1.2f + 0.6f * i, b = a + 0.6f;
            c.log(x, y + 0.065f + 0.038f * sin(a), z + 0.052f + 0.030f * cos(a), x, y + 0.065f + 0.038f * sin(b), z + 0.052f + 0.030f * cos(b), 0.009f, 0.009f, Carpentry.CAP, 0.4f, wood, 0f, 0f, 0f);
        }
    }

    private static void ear(Carpentry c, float x, float y, float z, float dx, float dy, float dz, float len, float h) {
        float[] gold = Carpentry.dye(h < 0.4f ? HUSK : EAR, 0.9f + 0.2f * h);
        c.log(x, y, z, x + dx * len * 0.35f, y + dy * len * 0.35f, z + dz * len * 0.35f, 0.022f, 0.042f, Carpentry.ROPE, h, gold, 0f, 0f, 0f);
        c.log(x + dx * len * 0.35f, y + dy * len * 0.35f, z + dz * len * 0.35f, x + dx * len, y + dy * len, z + dz * len, 0.042f, 0.010f, Carpentry.ROPE, h, gold, 0f, 0f, 0f);
    }

    /** The crown plaited of the last corn, on a pole, ribbons hung from it and sheaves about its foot. */
    private static void crown(Carpentry c) {
        float high = 3.30f, r = 0.66f;
        c.log(0f, -0.3f, 0f, 0f, 4.16f, 0f, 0.075f, 0.055f, Carpentry.PILE, 0.4f, Carpentry.dye(POLE, 1f), 0f, 0.002f, -99f);
        for (int k = 0; k < 2; k++) {
            c.log(-r * (k == 0 ? 1f : 0f), high, -r * (k == 0 ? 0f : 1f), r * (k == 0 ? 1f : 0f), high, r * (k == 0 ? 0f : 1f), 0.030f, 0.030f, Carpentry.PILE, 0.4f, Carpentry.dye(POLE, 0.9f), 0f, 0f, -99f);
        }
        int n = 56;
        for (int i = 0; i < n; i++) {
            float a = i * 6.2832f / n, h = hash(i, 1f, 771), up = 0.45f * ((i & 1) * 2 - 1), l = (float) Math.sqrt(1f + up * up);
            ear(c, r * cos(a) + 0.05f * sin(a), high - up * 0.06f, r * sin(a) - 0.05f * cos(a), -sin(a) / l + 0.25f * cos(a), up / l, cos(a) / l + 0.25f * sin(a), 0.24f, h);
            if (i % 7 == 0) {
                flower(c, (r + 0.075f) * cos(a), high + 0.03f, (r + 0.075f) * sin(a), i % 14 == 0 ? 0xD25A4C : 0x6C88C8);
            }
        }
        for (int k = 0; k < 4; k++) {
            // Bows from the hoop up to the top of the pole.
            float a = k * 1.5708f + 0.4f;
            for (int i = 0; i < 13; i++) {
                double u = i / 13.0 * Math.PI / 2, w = (i + 1) / 13.0 * Math.PI / 2;
                float q0 = r * cos(u), q1 = r * cos(w), y0 = high + 0.80f * sin(u), y1 = high + 0.80f * sin(w), h = hash(i, k, 772);
                c.log(q0 * cos(a), y0, q0 * sin(a), q1 * cos(a), y1, q1 * sin(a), 0.045f, 0.045f, Carpentry.ROPE, h, Carpentry.dye(HUSK, 1f), 0f, 0f, 0f);
                for (int e = -1; e <= 1; e += 2) {
                    ear(c, q0 * cos(a), y0, q0 * sin(a), 0.5f * cos(a) - 0.55f * e * sin(a), 0.62f, 0.5f * sin(a) + 0.55f * e * cos(a), 0.17f, hash(i, k * 2 + e, 773));
                }
            }
        }
        flower(c, 0f, 4.24f, 0f, 0xD25A4C);
        for (int k = 0; k < 12; k++) {
            float a = k * 0.5236f + 0.2f;
            float[] dye = Carpentry.dye(RIBBONS[k & 3], 1f);
            int m = 8;
            for (int i = 0; i < m; i++) {
                float b0 = 0.05f * sin(i * 1.1 + k), b1 = 0.05f * sin((i + 1) * 1.1 + k), x0 = (r + b0) * cos(a), z0 = (r + b0) * sin(a), x1 = (r + b1) * cos(a), z1 = (r + b1) * sin(a), y0 = high - 0.06f - 0.155f * i, y1 = y0 - 0.155f, w = 0.036f;
                c.cloth(new float[][]{{x0 - sin(a) * w, y0, z0 + cos(a) * w, 0f, i * 0.15f}, {x0 + sin(a) * w, y0, z0 - cos(a) * w, 0.07f, i * 0.15f}, {x1 + sin(a) * w, y1, z1 - cos(a) * w, 0.07f, i * 0.15f + 0.15f}, {x1 - sin(a) * w, y1, z1 + cos(a) * w, 0f, i * 0.15f + 0.15f}}, cos(a), 0.2f, sin(a), 0.3f, dye);
            }
        }
        for (int k = 0; k < 3; k++) {
            // Sheaves leaned together at the foot.
            float a = k * 2.0944f + 0.3f, x = 0.30f * cos(a), z = 0.30f * sin(a);
            for (int i = 0; i < 26; i++) {
                float h = hash(i, k, 774), b = i * 2.4f, q = 0.17f * (float) Math.sqrt((i + 0.5f) / 26f), fx = x + 1.25f * q * cos(b) + 0.16f * cos(a), fz = z + 1.25f * q * sin(b) + 0.16f * sin(a), tx = x * 0.72f + 1.5f * q * cos(b), tz = z * 0.72f + 1.5f * q * sin(b), mx = x * 0.85f + 0.55f * q * cos(b), mz = z * 0.85f + 0.55f * q * sin(b);
                c.log(fx, 0f, fz, mx, 0.62f, mz, 0.017f, 0.012f, Carpentry.ROPE, h, Carpentry.dye(HUSK, 0.9f + 0.25f * h), 0f, 0f, 0f);
                c.log(mx, 0.62f, mz, tx, 1.02f, tz, 0.012f, 0.011f, Carpentry.ROPE, h, Carpentry.dye(HUSK, 1f), 0f, 0f, 0f);
                ear(c, tx, 1.02f, tz, (tx - mx) * 1.6f, 0.9f, (tz - mz) * 1.6f, 0.20f, h);
            }
            c.turned(x * 0.85f, 0.57f, z * 0.85f, new float[]{0.108f, 0.122f, 0.108f}, new float[]{0f, 0.045f, 0.09f}, 11, Carpentry.ROPE + 0.5f, Carpentry.dye(HEMP, 0.85f), 0f);
        }
    }

    private static void flower(Carpentry c, float x, float y, float z, int rgb) {
        for (int k = 0; k < 6; k++) {
            float a = k * 1.0472f;
            c.leaf(x, y, z, cos(a), sin(a), 0.085f, 0.036f, 0.035f, 0.01f, 0.4f, Carpentry.dye(rgb, k % 2 == 0 ? 1f : 0.88f));
        }
        Monuments.ball(c, x, y + 0.025f, z, 0.024f, 0x8A7A4E);
    }

    /** Half the span between its poles and their height. */
    private static final float SPAN = 2.15f, POLES = 3.75f;

    private static float[] line(float u) {
        float along = SPAN * (2f * u - 1f) * 0.70710678f;
        return v(along, POLES - 0.12f - 0.62f * 4f * u * (1f - u), -along);
    }

    private static void garland(Carpentry c) {
        for (int e = -1; e <= 1; e += 2) {
            float x = SPAN * e * 0.70710678f, z = -x;
            c.log(x, -0.3f, z, x, POLES, z, 0.065f, 0.052f, Carpentry.PILE, 0.4f, Carpentry.dye(POLE, 1f), 0f, 0.003f, -99f);
            Monuments.ball(c, x, POLES + 0.06f, z, 0.085f, 0xE0B45C);
            for (int k = 0; k < 9; k++) {
                // A ribbon wound round the pole.
                float a = k * 1.1f, y = 0.4f + 0.36f * k, b = a + 1.1f;
                c.log(x + 0.068f * cos(a), y, z + 0.068f * sin(a), x + 0.064f * cos(b), y + 0.36f, z + 0.064f * sin(b), 0.022f, 0.022f, Carpentry.CLOTH, 0.4f, Carpentry.dye(RIBBONS[e < 0 ? 0 : 2], 1f), 0f, 0f, 0f);
            }
            for (int d = -1; d <= 1; d += 2) {
                c.log(x, POLES - 0.2f, z, x + (e * 0.7f + d * 0.6f) * 0.8f, 0f, z + (-e * 0.7f + d * 0.6f) * 0.8f, 0.013f, 0.013f, Carpentry.ROPE, 0.4f, Carpentry.dye(HEMP, 1f), 0f, 0f, 0f);
            }
        }
        int n = 44;
        for (int i = 0; i < n; i++) {
            float[] p = line(i / (float) n), q = line((i + 1f) / n);
            c.log(p[0], p[1], p[2], q[0], q[1], q[2], 0.032f, 0.032f, Carpentry.ROPE, hash(i, 1f, 781), Carpentry.dye(LEAF, 0.9f), 0f, 0f, 0f);
            for (int k = 0; k < 5; k++) {
                float a = k * 1.2566f + i, h = hash(i, k, 782);
                c.leaf(p[0], p[1], p[2], cos(a), sin(a), 0.14f + 0.05f * h, 0.042f, 0.05f * (h - 0.3f), 0.05f, h, Carpentry.dye(LEAF, 0.8f + 0.45f * h));
            }
            if (i % 11 == 5) {
                flower(c, p[0] + 0.03f, p[1] + 0.03f, p[2] + 0.03f, i % 2 == 0 ? 0xD25A4C : 0xE8C05C);
            }
            if (i % 4 == 2) {
                float w = 0.115f * 0.70710678f;
                float[] dye = Carpentry.dye(RIBBONS[i / 4 & 3], 1f);
                float[][] t = {{p[0] - w, p[1] - 0.01f, p[2] + w}, {p[0] + w, p[1] - 0.01f, p[2] - w}, {p[0] + 0.02f, p[1] - 0.36f, p[2] + 0.02f}};
                for (float[] o : t) {
                    c.corner(o[0], o[1], o[2], 0.70f, 0.12f, 0.70f, o[0], o[1], Carpentry.CLOTH + 0.3f, 9f, dye, 0f);
                }
            }
        }
    }

    /** Three lanterns on the garland, lit or not. */
    private static void lanterns(Carpentry c, boolean lit) {
        for (int k = 1; k <= 3; k++) {
            float[] p = line(k / 4f);
            float y = p[1] - 0.42f;
            c.log(p[0], p[1], p[2], p[0], y + 0.25f, p[2], 0.010f, 0.010f, Carpentry.ROPE, 0.4f, Carpentry.dye(HEMP, 1f), 0f, 0f, 0f);
            int since = c.corners();
            c.turned(p[0], y, p[2], new float[]{0.06f, 0.125f, 0.14f, 0.125f, 0.06f}, new float[]{0f, 0.055f, 0.12f, 0.185f, 0.24f}, 14, Carpentry.CAP + 0.3f, Carpentry.dye(0xF0DCA8, 1f), 0f);
            if (lit) {
                c.kindle(since, Carpentry.COALS + 0.5f, 1f);
            }
            for (int e = 0; e < 2; e++) {
                c.turned(p[0], y - 0.015f + 0.245f * e, p[2], new float[]{0.070f, 0.070f}, new float[]{0f, 0.025f}, 12, Carpentry.CAP + 0.4f, Carpentry.dye(0x8A7454, 1f), 0f);
            }
        }
    }
}
