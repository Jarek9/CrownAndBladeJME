package com.crownandblade.render;

import com.crownandblade.render.bake.Structures;
import com.crownandblade.render.bake.View;
import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Settlement;
import com.crownandblade.world.Settlements;
import com.crownandblade.world.Unit;
import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.material.RenderState;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector3f;
import com.jme3.math.Vector4f;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.Node;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Timber bridges over the rivers and causeways of logs over the fens.
 *
 * Each is built as it would have been: piles driven into the bed in pairs
 * with a cap across them and braces between, three beams from one to the
 * next, planks nailed over those, and rails of peeled poles lashed to posts.
 * A bridge, a causeway or a mill a village is still saving timber for stands
 * there as far as it has got, with the rest stacked by it, a beam on trestles
 * and the carpenters at their places (Crews); one that was burnt leaves its
 * charred piles in the river. The river heaps up before the piles and trails
 * foam and weed behind them, and the deck throws its shadow on the water.
 *
 * Everything stands in one mesh, made again only when something is built,
 * and is drawn by the Timber shader.
 */
public final class BridgeMesh {

    private static final int SAWN = 0xB59A74, FRESH = 0xD2B384, POLE = 0x927A5A, BEAM = 0x7C664C, DRIVEN = 0x6E5C48, BARK = 0x8E7C64,
        HEMP = 0xB09A6A, STONES = 0x8E887C;
    /** Half the width of a deck; how far out the rails stand; width of a board with its gap. */
    private static final float WIDE = 1.35f, RAIL = 1.22f, BOARD = 0.31f;
    /** Between the logs of a causeway. */
    private static final float LOG_STEP = 0.36f;
    /** Seconds a bridge burns before only its piles are left. */
    private static final float BURNS = 24f;
    private static final float TX = 0.5487f, TY = 0.6310f, TZ = 0.5487f;

    static final int BRIDGE = 0, MILL = 1, CAUSEWAY = 2;

    /** Something that is going up: where, how much of it stands, 0..1, and where the men are at work on it. */
    static final class Work {
        final Settlement village;
        final int kind;
        final float[] site;
        final float share;
        /** Which bank the timber lies on; or which of eight ways a mill faces. */
        final int from;
        /** The stretches of a causeway, from the village out. */
        List<float[]> spans;
        /** Where one stands hammering and another hewing: {x, y, z, the way he looks}; null for no room. */
        float[] strikes, hews;
        /** From the stack to where the timber is wanted, for the one who carries it: {x, y, z} after {x, y, z}. */
        final List<float[]> haul = new ArrayList<>();

        Work(Settlement village, int kind, float[] site, float share, int from) {
            this.village = village;
            this.kind = kind;
            this.site = site;
            this.share = share;
            this.from = from;
        }
    }

    /** A bridge on fire or burnt down. */
    private static final class Pyre {
        final float[] site;
        final Geometry geom;
        float age;
        boolean fell;

        Pyre(float[] site, Geometry geom) {
            this.site = site;
            this.geom = geom;
        }
    }

    private final BattleMap map;
    private final Node node = new Node("bridges");
    private final Material timber, water;
    private final Geometry built, rising, afloat, shade;
    private final List<Pyre> pyres = new ArrayList<>();
    private final List<Material> all = new ArrayList<>();
    private final List<Work> works = new ArrayList<>();
    /** Mills just finished: the frame stays for a moment, while the walls close over it. */
    private final Map<Settlement, Integer> closing = new IdentityHashMap<>();
    private final List<float[]> falls = new ArrayList<>();
    private int stamp = -1, worksStamp, worksBuilt;
    private float look;
    private final Vector3f cast = new Vector3f(Float.NaN, 0f, 0f);

    public BridgeMesh(AssetManager assets, BattleMap map) {
        this.map = map;
        timber = material(assets, false);
        water = material(assets, true);
        built = unpicked("timber", timber);
        rising = unpicked("timber-rising", timber);
        node.attachChild(rising);
        shade = unpicked("bridge-shadows", water);
        afloat = unpicked("bridge-foam", water);
        for (Geometry g : new Geometry[]{shade, afloat}) {
            g.setQueueBucket(RenderQueue.Bucket.Transparent);
        }
        node.attachChild(built);
        node.attachChild(shade);
        node.attachChild(afloat);
    }

    /** What a geometry starts with, until it is given something. */
    private static final Mesh NOTHING = new Carpentry().mesh();

    /** A geometry the mouse goes through: nothing here is clicked on, and the interface asks every triangle of a scene otherwise. */
    static Geometry unpicked(String name, Material material) {
        Geometry g = new Geometry(name, NOTHING) {
            @Override
            public int collideWith(com.jme3.collision.Collidable other, com.jme3.collision.CollisionResults results) {
                return 0;
            }
        };
        g.setMaterial(material);
        return g;
    }

    private Material material(AssetManager assets, boolean floating) {
        Material m = timber(assets, floating);
        all.add(m);
        return m;
    }

    static Material timber(AssetManager assets, boolean floating) {
        Material m = new Material(assets, "MatDefs/Timber.j3md");
        m.setVector3("Sun", new Vector3f((float) View.SUN.x, (float) View.SUN.y, (float) View.SUN.z));
        if (floating) {
            m.setBoolean("Afloat", true);
            m.getAdditionalRenderState().setBlendMode(RenderState.BlendMode.Alpha);
            m.getAdditionalRenderState().setDepthWrite(false);
        }
        ALL.add(m);
        return m;
    }

    /** Every material of this kind, for what goes to all of them; those nobody uses any more drop out by themselves. */
    private static final java.util.Set<Material> ALL = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    /** What the sun sees, from where and how to read it; see Sunlight. Null for no shadows. */
    static void sunlit(com.jme3.texture.Texture2D depth, com.jme3.math.Matrix4f from, Vector4f how) {
        for (Material m : ALL) {
            if (depth == null) {
                if (m.getParam("ShadeMap") != null) {
                    m.clearParam("ShadeMap");
                }
                continue;
            }
            m.setTexture("ShadeMap", depth);
            m.setMatrix4("ShadeView", from);
            m.setVector4("ShadeHow", how);
        }
    }

    public Node node() {
        return node;
    }

    /** Bridges that have just fallen in: {x, z, half its length, the way across}. */
    public List<float[]> drainFalls() {
        if (falls.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<float[]> out = new ArrayList<>(falls);
        falls.clear();
        return out;
    }

    /** For tests: corners of the timber and of what floats, bridges going up, and burnt. */
    public int[] counts() {
        return new int[]{built.getMesh().getVertexCount() + rising.getMesh().getVertexCount(), afloat.getMesh().getVertexCount(), works.size(), pyres.size()};
    }

    // ------------------------------------------------------------ the light

    /** The same light, snow, cloud and mist as the sprites have. */
    public void light(float time, ColorRGBA tint, float clouds, float mist, Wind air, float snow, float wet, float blaze) {
        for (Material m : all) {
            light(m, time, tint, clouds, mist, air, snow, wet, blaze);
        }
    }

    static void light(Material m, float time, ColorRGBA tint, float clouds, float mist, Wind air, float snow, float wet, float blaze) {
        m.setFloat("Time", time % 1000f);
        m.setColor("Tint", tint);
        m.setFloat("Clouds", clouds);
        m.setFloat("Mist", mist);
        m.setVector2("Air", air.air());
        m.setFloat("Snow", snow);
        m.setFloat("Wet", wet);
        m.setFloat("Blaze", blaze);
    }

    public void fires(Vector4f[] fires, int count) {
        for (Material m : all) {
            fires(m, fires, count);
        }
    }

    static void fires(Material m, Vector4f[] fires, int count) {
        if (count > 0) {
            m.setParam("Fires", com.jme3.shader.VarType.Vector4Array, fires);
        }
        m.setInt("FireCount", count);
    }

    // ---------------------------------------------------------- what stands

    /**
     * @param sun how the shadows fall; see Daylight
     */
    public void update(AssetManager assets, float seconds, Settlements settlements, Vector4f sun) {
        look -= seconds;
        if (look <= 0f) {
            look = 1.5f;
            survey(settlements);
        }
        int now = map.bridges().size() + map.causeways().size() * 1000;
        boolean anew = now != stamp;
        if (anew || worksBuilt != worksStamp) {
            stamp = now;
            worksBuilt = worksStamp;
            pyres.removeIf(p -> {
                boolean again = taken(p.site);
                if (again) {
                    p.geom.removeFromParent();
                    all.remove(p.geom.getMaterial());
                }
                return again;
            });
            rebuild(anew);
            cast.x = Float.NaN;
        }
        if (Float.isNaN(cast.x) || Math.abs(cast.x - sun.x) > 0.02f || Math.abs(cast.y - sun.y) > 0.02f || Math.abs(cast.z - sun.z) > 0.03f) {
            cast.set(sun.x, sun.y, sun.z);
            shadows();
        }
        for (Pyre p : pyres) {
            if (p.age < BURNS) {
                p.age = Math.min(BURNS, p.age + seconds);
                p.geom.getMaterial().setFloat("Burn", Math.max(0.02f, p.age / BURNS));
                if (!p.fell && p.age > BURNS * 0.55f) {
                    p.fell = true;
                    falls.add(new float[]{p.site[0], p.site[1], p.site[4], p.site[2], p.site[3]});
                }
            }
        }
    }

    /** Whether a bridge stands, or is going up, where another was. */
    private boolean taken(float[] site) {
        for (float[] b : map.bridges()) {
            if (Math.hypot(b[0] - site[0], b[1] - site[1]) < 6) {
                return true;
            }
        }
        for (Work w : works) {
            if (w.kind == BRIDGE && Math.hypot(w.site[0] - site[0], w.site[1] - site[1]) < 6) {
                return true;
            }
        }
        return false;
    }

    /** What stands half finished, for those who work on it. */
    List<Work> works() {
        return works;
    }

    /** What the villages have in hand, and how far they have got. */
    private void survey(Settlements settlements) {
        List<Work> before = new ArrayList<>(works);
        works.clear();
        int seen = 0;
        for (Settlement s : settlements.all()) {
            if (s.bridgeTimber > 0f) {
                float[] site = map.bridgeSite(s.x, s.z, s.radius + 55f);
                int steps = (int) (Math.min(1f, s.bridgeTimber / Settlements.BRIDGE_WOOD) * 14f);
                if (site != null && !taken(site) && !ruined(site, steps)) {
                    int from = (s.x - site[0]) * site[2] + (s.z - site[1]) * site[3] > 0f ? 1 : -1;
                    Work w = new Work(s, BRIDGE, site, Math.max(0.05f, steps / 14f), from);
                    atBridge(w);
                    works.add(w);
                    seen = seen * 31 + steps + 1 + s.id * 17;
                }
            }
            float[] mill = s.mill;
            int stays = closing.getOrDefault(s, 0);
            if (mill == null && s.millTimber > 0f) {
                mill = settlements.millSite(s);
            } else if (mill != null && stays == 0) {
                for (Work w : before) {
                    stays = w.kind == MILL && w.village == s && w.share < 1f ? 4 : stays;
                }
            }
            if (mill != null && (s.mill == null || stays > 1)) {
                int steps = s.mill != null ? 14 : Math.min(13, (int) (s.millTimber / Settlements.MILL_WOOD * 14f));
                Work w = new Work(s, MILL, mill, Math.max(0.04f, steps / 14f), Unit.direction(mill[2] - mill[0], mill[3] - mill[1]));
                if (s.mill == null) {
                    atMill(w);
                }
                works.add(w);
                seen = seen * 31 + steps + 40 + s.id * 19;
            }
            if (stays > 0) {
                closing.put(s, stays - 1);
                if (stays == 1) {
                    closing.remove(s);
                }
            }
            if (s.causewayPlan != null && s.causewayTimber > 0f) {
                List<float[]> way = new ArrayList<>();
                for (int k = 0; k + 1 < s.causewayPlan.length; k += 2) {
                    way.add(new float[]{s.causewayPlan[k], s.causewayPlan[k + 1]});
                }
                int steps = (int) (Math.min(1f, s.causewayTimber / Math.max(1f, s.causewayCost)) * 30f);
                Work w = new Work(s, CAUSEWAY, s.causewayPlan, steps / 30f, 0);
                w.spans = com.crownandblade.world.Roads.spans(map, way);
                if (!w.spans.isEmpty()) {
                    atCauseway(w);
                    works.add(w);
                    seen = seen * 31 + steps + 90 + s.id * 23;
                }
            }
        }
        worksStamp = seen;
    }

    // ------------------------------------------------------- the building yard

    private boolean firm(float x, float z) {
        return Unit.passable(map, x, z, false) && map.riverDepthAt(x, z) < 0.05f;
    }

    private float[] stand(float x, float y, float z, float lookX, float lookZ) {
        return new float[]{x, y, z, lookX, lookZ};
    }

    private float[] point(float x, float z) {
        return new float[]{x, map.groundAt(x, z), z};
    }

    /** The bench: a beam on trestles; {x, z} of its middle, and he stands across it from {@code (tx, tz)}. */
    private float[] hewer(float x, float z, float tx, float tz) {
        float px = x - tx * 0.62f, pz = z - tz * 0.62f;
        return firm(px, pz) && firm(x, z) ? stand(px, map.groundAt(px, pz), pz, tx, tz) : null;
    }

    private void atBridge(Work w) {
        float[] b = w.site;
        float ax = b[2] * w.from, az = b[3] * w.from, bx = -b[3], bz = b[2], half = b[4], y = map.deckHeight(b);
        float laid = Math.max(0f, (w.share - 0.60f) / 0.40f) * half * 2f, bank = half + 0.75f;
        float t = laid > 1f ? half - laid + 0.55f : bank;
        float x = b[0] + ax * t + bx * 0.45f, z = b[1] + az * t + bz * 0.45f;
        w.strikes = laid > 1f || firm(x, z) ? stand(x, laid > 1f ? y : map.groundAt(x, z), z, -ax, -az) : null;
        float hx = b[0] + ax * (half + 4.4f) - bx * 1.2f, hz = b[1] + az * (half + 4.4f) - bz * 1.2f;
        w.hews = hewer(hx, hz, -bx, -bz);
        float sx = b[0] + ax * (half + 2.6f) + bx * 0.45f, sz = b[1] + az * (half + 2.6f) + bz * 0.45f;
        if (firm(sx, sz)) {
            w.haul.add(point(sx, sz));
            w.haul.add(point(b[0] + ax * (half + 0.9f) - bx * 0.45f, b[1] + az * (half + 0.9f) - bz * 0.45f));
            if (laid > 1.8f) {
                w.haul.add(new float[]{b[0] + ax * half - bx * 0.45f, y, b[1] + az * half - bz * 0.45f});
                w.haul.add(new float[]{b[0] + ax * (t + 0.7f) - bx * 0.45f, y, b[1] + az * (t + 0.7f) - bz * 0.45f});
            }
        }
    }

    private static final float STACK_X = 3.4f, STACK_Z = -3.3f;

    private void atMill(Work w) {
        // In the mill's own axes the river is before it: the yard is behind.
        float[] at = yard(w, -2.45f, -1.0f), look = Structures.spot(w.from, 1, 0, 0.1);
        w.strikes = firm(at[0], at[1]) ? stand(at[0], map.groundAt(at[0], at[1]), at[1], look[0], look[2]) : null;
        float[] bench = yard(w, -2.9f, -3.9f), toward = Structures.spot(w.from, 0, 0, 1);
        w.hews = hewer(bench[0], bench[1], toward[0], toward[2]);
        float[] from = yard(w, STACK_X - 1.5f, STACK_Z - 0.3f), to = yard(w, 0.5f, -2.35f);
        if (firm(from[0], from[1]) && firm(to[0], to[1])) {
            w.haul.add(point(from[0], from[1]));
            w.haul.add(point(to[0], to[1]));
        }
    }

    private static float[] yard(Work w, float x, float z) {
        float[] p = Structures.spot(w.from, x, 0, z);
        return new float[]{w.site[0] + p[0], w.site[1] + p[2]};
    }

    private static float length(float[] line) {
        float all = 0f;
        for (int k = 2; k + 1 < line.length; k += 2) {
            all += (float) Math.hypot(line[k] - line[k - 2], line[k + 1] - line[k - 1]);
        }
        return all;
    }

    /** {x, z, the way it goes on} so far along a line. */
    private static float[] along(float[] line, float far) {
        for (int k = 2; k + 1 < line.length; k += 2) {
            float dx = line[k] - line[k - 2], dz = line[k + 1] - line[k - 1], len = Math.max(1e-4f, (float) Math.hypot(dx, dz));
            if (far <= len || k + 3 >= line.length) {
                float t = Math.max(0f, Math.min(len, far));
                return new float[]{line[k - 2] + dx / len * t, line[k - 1] + dz / len * t, dx / len, dz / len};
            }
            far -= len;
        }
        return new float[]{line[0], line[1], 1f, 0f};
    }

    /** How much of each stretch is laid: which one is being worked on, and how far along it they are. */
    private static float[] reached(Work w) {
        float all = 0f;
        for (float[] sp : w.spans) {
            all += length(sp);
        }
        float left = all * w.share;
        for (int k = 0; k < w.spans.size(); k++) {
            float len = length(w.spans.get(k));
            if (left < len || k == w.spans.size() - 1) {
                return new float[]{k, Math.min(len, left)};
            }
            left -= len;
        }
        return new float[]{0f, 0f};
    }

    /** Where the timber for a causeway lies: beside the first step of the stretch in hand. */
    private float[] heap(float[] span) {
        float[] a = along(span, 0f);
        for (int side = 1; side >= -1; side -= 2) {
            float x = a[0] - a[2] * 1.6f - a[3] * 2.3f * side, z = a[1] - a[3] * 1.6f + a[2] * 2.3f * side;
            if (firm(x, z)) {
                return new float[]{x, z, a[2], a[3], side};
            }
        }
        return null;
    }

    private void atCauseway(Work w) {
        float[] now = reached(w), span = w.spans.get((int) now[0]), at = along(span, Math.max(0f, now[1] - 0.5f));
        w.strikes = stand(at[0] - at[3] * 0.4f, map.groundAt(at[0], at[1]) + 0.16f, at[1] + at[2] * 0.4f, at[2], at[3]);
        float[] heap = heap(span);
        if (heap == null) {
            return;
        }
        float hx = heap[0] - heap[2] * 2.3f, hz = heap[1] - heap[3] * 2.3f;
        w.hews = hewer(hx, hz, -heap[3] * heap[4], heap[2] * heap[4]);
        w.haul.add(point(heap[0] + heap[3] * 1.5f * heap[4], heap[1] - heap[2] * 1.5f * heap[4]));
        for (float t = 0f; t < now[1] - 1.4f; t += 2f) {
            float[] p = along(span, t);
            w.haul.add(new float[]{p[0] + p[3] * 0.4f, map.groundAt(p[0], p[1]) + 0.16f, p[1] - p[2] * 0.4f});
        }
    }

    /** Whether burnt piles are still in the way: they are drawn out only once there is timber enough for new ones. */
    private boolean ruined(float[] site, int steps) {
        for (Pyre p : pyres) {
            if (Math.hypot(p.site[0] - site[0], p.site[1] - site[1]) < 6 && (p.age < BURNS || steps < 5)) {
                return true;
            }
        }
        return false;
    }

    /** Sets a bridge alight; it is no longer on the map. */
    public void burn(AssetManager assets, float[] site) {
        Carpentry c = new Carpentry();
        bridge(c, null, site, site.length > 5 ? site[5] : map.deckHeight(site), 1f, 0);
        Material m = material(assets, false);
        m.setFloat("Burn", 0.02f);
        Geometry g = unpicked("burnt-bridge", m);
        g.setMesh(c.mesh());
        g.updateModelBound();
        node.attachChild(g);
        pyres.add(new Pyre(site, g));
        stamp = -1;
    }

    /** @param anew whether anything finished has changed, too */
    private void rebuild(boolean anew) {
        Carpentry wood = anew ? new Carpentry() : null, begun = new Carpentry(), foam = new Carpentry();
        for (float[] b : map.bridges()) {
            bridge(wood, foam, b, map.deckLevel(b), 1f, 0);
        }
        for (Work w : works) {
            if (w.kind == BRIDGE) {
                bridge(begun, foam, w.site, map.deckHeight(w.site), w.share, w.from);
            } else if (w.kind == MILL) {
                mill(begun, w);
            } else {
                begun(begun, w);
            }
            if (w.hews != null) {
                bench(begun, w.hews);
            }
        }
        rising.setMesh(begun.mesh());
        rising.updateModelBound();
        for (Pyre p : pyres) {
            bridge(null, foam, p.site, p.site.length > 5 ? p.site[5] : map.deckHeight(p.site), 1f, 0);
        }
        if (anew) {
            for (float[] line : map.causeways()) {
                causeway(wood, line, Float.MAX_VALUE);
            }
            built.setMesh(wood.mesh());
            built.updateModelBound();
        }
        afloat.setMesh(foam.mesh());
        afloat.updateModelBound();
    }

    // ----------------------------------------------------------- the bridge

    private static float hash(float a, float b, int k) {
        double s = Math.sin(a * 12.9898 + b * 78.233 + k * 37.719) * 43758.5453;
        return (float) (s - Math.floor(s)) * 0.98f + 0.01f;
    }

    /** How far apart the pairs of piles stand, from the middle: where along the crossing each does. */
    private static float[] trestles(float half) {
        int n = Math.max(2, Math.round((half * 2f - 0.6f) / 2.3f));
        float[] at = new float[n];
        for (int k = 0; k < n; k++) {
            at[k] = (-1f + (2f * k + 1f) / n) * (half - 0.45f);
        }
        return at;
    }

    /**
     * @param wood  null for only what floats
     * @param foam  null for only the timber
     * @param share how much of it stands, 1 for all
     * @param from  the bank it is built from, -1 or 1
     */
    private void bridge(Carpentry wood, Carpentry foam, float[] b, float y, float share, int from) {
        float cx = b[0], cz = b[1], ax = b[2], az = b[3], half = b[4], bx = -az, bz = ax;
        float[] rows = trestles(half);
        float driven = Math.min(1f, share / 0.40f), beams = Math.max(0f, Math.min(1f, (share - 0.40f) / 0.20f)),
            decked = Math.max(0f, Math.min(1f, (share - 0.60f) / 0.40f));
        for (int k = 0; k < rows.length; k++) {
            // From the near bank outward.
            int order = from > 0 ? rows.length - 1 - k : k;
            for (int side = -1; side <= 1; side += 2) {
                if ((order * 2 + (side + 1) / 2 + 0.5f) / (rows.length * 2) > driven) {
                    continue;
                }
                float h0 = hash(cx + k, cz, side + 3), foot = side * (1.16f + 0.10f * h0), head = side * 0.98f, lean = 0.10f * (h0 - 0.5f);
                float fx = cx + ax * (rows[k] + lean) + bx * foot, fz = cz + az * (rows[k] + lean) + bz * foot, bed = map.groundAt(fx, fz);
                float tx = cx + ax * rows[k] + bx * head, tz = cz + az * rows[k] + bz * head, r = 0.125f + 0.03f * h0;
                if (wood != null) {
                    boolean raw = share < 1f && beams <= 0f;
                    wood.log(fx, bed - 0.35f, fz, tx, y - (raw ? 0.05f + 0.25f * h0 : 0.30f), tz, r * 1.08f, r * 0.92f, Carpentry.PILE, h0,
                            Carpentry.dye(DRIVEN, 0.9f + 0.2f * h0), 0f, 0.02f, bed);
                }
                if (foam != null && map.riverDepthAt(fx, fz) > 0.22f) {
                    stream(foam, fx, fz, h0);
                }
            }
            if (wood == null || beams <= 0f) {
                continue;
            }
            float mx = cx + ax * rows[k], mz = cz + az * rows[k], h1 = hash(cx, cz + k, 11);
            // The cap over the pair, and two braces crossing under it.
            wood.log(mx - bx * 1.36f, y - 0.37f, mz - bz * 1.36f, mx + bx * 1.36f, y - 0.37f, mz + bz * 1.36f, 0.115f, 0.105f, Carpentry.LOG, h1,
                    Carpentry.dye(BEAM, 1f), 0f, 0.01f, 0f);
            float low = Math.max(map.groundAt(mx, mz) + 0.30f, y - 1.35f);
            if (y - low > 0.75f) {
                for (int side = -1; side <= 1; side += 2) {
                    float ox = ax * 0.13f * side, oz = az * 0.13f * side;
                    wood.log(mx + bx * 1.05f * side + ox, low, mz + bz * 1.05f * side + oz, mx - bx * 0.95f * side + ox, y - 0.50f, mz - bz * 0.95f * side + oz,
                            0.045f, 0.040f, Carpentry.LOG, hash(cx, k, side + 20), Carpentry.dye(POLE, 0.92f), 0f, 0.01f, 0f);
                }
            }
        }
        if (wood == null) {
            return;
        }
        // Beams from bank to bank.
        for (int k = 0; k < 3; k++) {
            if ((k + 0.5f) / 3f > beams) {
                break;
            }
            float o = (k - 1) * 0.95f, h0 = hash(cx + k, cz, 31);
            wood.log(cx - ax * (half + 0.25f) + bx * o, y - 0.19f, cz - az * (half + 0.25f) + bz * o, cx + ax * (half + 0.25f) + bx * o, y - 0.19f,
                    cz + az * (half + 0.25f) + bz * o, 0.105f, 0.095f, Carpentry.LOG, h0, Carpentry.dye(BEAM, 1.05f), 0f, 0.012f, 0f);
        }
        int boards = Math.max(6, Math.round(half * 2f / BOARD));
        float step = half * 2f / boards;
        for (int i = 0; i < boards; i++) {
            if (share < 1f && ((from > 0 ? boards - 1 - i : i) + 0.5f) / boards > decked) {
                continue;
            }
            board(wood, cx, cz, ax, az, bx, bz, -half + (i + 0.5f) * step, y, 0f, step, i, share < 1f);
        }
        if (share < 1f) {
            stack(wood, b, from, 1f - share);
            return;
        }
        // Down to the bank at either end, where it lies lower than the deck.
        for (int end = -1; end <= 1; end += 2) {
            float ex = cx + ax * (half + 1.3f) * end, ez = cz + az * (half + 1.3f) * end;
            float ground = map.groundAt(ex, ez) + 0.05f, drop = Math.max(0f, Math.min(1.1f, y - ground));
            for (int i = 0; i < 4; i++) {
                float t = (i + 0.5f) / 4f;
                board(wood, cx, cz, ax, az, bx, bz, (half + 1.25f * t) * end, y - drop * t, -drop / 4f * 0.5f * end, 0.3125f, 100 + i + end * 10, false);
            }
            // Stones packed round the foot of it.
            for (int i = 0; i < 9; i++) {
                float h0 = hash(cx + i, cz + end, 41), h1 = hash(cx + i, cz + end, 42), side = i % 2 == 0 ? 1f : -1f;
                float along = half - 0.35f + 1.7f * h0, out = side * (1.42f + 0.42f * h1);
                float px = cx + ax * along * end + bx * out, pz = cz + az * along * end + bz * out;
                if (map.riverDepthAt(px, pz) < 0.5f) {
                    wood.stone(px, map.groundAt(px, pz), pz, 0.17f + 0.17f * h1, 0.15f + 0.16f * h0, h0, Carpentry.dye(STONES, 0.82f + 0.35f * h1));
                }
            }
        }
        rails(wood, cx, cz, ax, az, bx, bz, half, y);
    }

    private static void board(Carpentry wood, float cx, float cz, float ax, float az, float bx, float bz, float t, float y, float rise, float step,
                              int i, boolean fresh) {
        float h0 = hash(cx + i, cz, 51), h1 = hash(cx, cz + i, 52), h2 = hash(cx + i, cz + i, 53);
        // No two cut to one length, none laid dead straight; now and then a new one between the old.
        float turn = (h0 - 0.5f) * 0.05f, len = WIDE + 0.10f * (h1 - 0.5f), out = 0.07f * (h2 - 0.5f);
        float dx = bx + ax * turn, dz = bz + az * turn, l = (float) Math.hypot(dx, dz);
        dx /= l;
        dz /= l;
        boolean mended = fresh || h2 > 0.93f;
        wood.plank(cx + ax * t + bx * out, y - 0.045f + 0.018f * (h1 - 0.5f), cz + az * t + bz * out, dz, -dx, dx, dz, step * (0.455f + 0.03f * h1), len, 0.045f,
                rise * (dz * ax - dx * az), h0, Carpentry.dye(mended ? FRESH : SAWN, (mended ? 0.92f : 0.74f) + 0.26f * h1), mended ? 0.45f : 1f);
    }

    /** Posts with a rail of peeled poles from one to the next, lashed on, and a lower one between. */
    private void rails(Carpentry wood, float cx, float cz, float ax, float az, float bx, float bz, float half, float y) {
        int bays = Math.max(2, Math.round(half * 2f / 1.55f));
        for (int side = -1; side <= 1; side += 2) {
            float[] was = null;
            for (int k = 0; k <= bays; k++) {
                float t = -half + 0.12f + k * (half * 2f - 0.24f) / bays, h0 = hash(cx + k, cz, 61 + side), h1 = hash(cx, cz + k, 63 + side);
                float px = cx + ax * t + bx * RAIL * side, pz = cz + az * t + bz * RAIL * side, high = 0.98f + 0.10f * h0;
                float lx = (h0 - 0.5f) * 0.07f, lz = (h1 - 0.5f) * 0.07f;
                wood.log(px, y - 0.42f, pz, px + lx, y + high - 0.09f, pz + lz, 0.066f, 0.058f, Carpentry.LOG, h0, Carpentry.dye(POLE, 0.9f + 0.2f * h1), 0.6f, 0.008f, 0f);
                // Its head cut to a point, for the rain to run off.
                wood.log(px + lx, y + high - 0.09f, pz + lz, px + lx, y + high + 0.02f, pz + lz, 0.058f, 0.012f, Carpentry.LOG, h1, Carpentry.dye(POLE, 1.15f), 1f, 0f, 0f);
                float top = y + 0.80f + 0.03f * (h1 - 0.5f), mid = y + 0.43f + 0.05f * (h0 - 0.5f);
                float ix = -bx * side * 0.085f, iz = -bz * side * 0.085f;
                wood.log(px + lx * 0.8f, top - 0.055f, pz + lz * 0.8f, px + lx * 0.8f, top + 0.060f, pz + lz * 0.8f, 0.083f, 0.083f, Carpentry.ROPE, h1,
                        Carpentry.dye(HEMP, 0.95f), 0f, 0f, 0f);
                if (was != null) {
                    float over = 0.11f;
                    wood.log(was[0] + ix - ax * over, was[1], was[2] + iz - az * over, px + ix + ax * over, top + 0.02f, pz + iz + az * over, 0.050f, 0.040f,
                            Carpentry.LOG, h0, Carpentry.dye(POLE, 1.10f), 1f, 0.018f, 0f);
                    wood.log(was[0] + ix * 0.8f, was[3], was[2] + iz * 0.8f, px + ix * 0.8f, mid, pz + iz * 0.8f, 0.036f, 0.032f,
                            Carpentry.LOG, h1, Carpentry.dye(POLE, 1.0f), 0.8f, 0.015f, 0f);
                }
                was = new float[]{px, top, pz, mid};
            }
        }
    }

    /** Timber waiting on the bank for a bridge that is going up: logs in a heap and sawn boards crosswise by them. */
    private void stack(Carpentry wood, float[] b, int from, float left) {
        float ax = b[2], az = b[3], bx = -az, bz = ax, t = (b[4] + 2.6f) * from;
        heaped(wood, b[0] + ax * t + bx * 1.9f, b[1] + az * t + bz * 1.9f, ax, az, left);
        sheets(wood, b[0] + ax * t - bx * 1.7f, b[1] + az * t - bz * 1.7f, ax, az, left);
    }

    /** Logs in a heap, lying along {@code -a, a} turned by a quarter. */
    private void heaped(Carpentry wood, float x, float z, float ax, float az, float left) {
        float bx = -az, bz = ax, g = map.groundAt(x, z);
        if (map.riverDepthAt(x, z) > 0.05f) {
            return;
        }
        int logs = Math.round(9 * left), i = 0;
        for (int row = 0, wide = 4; i < logs && wide > 0; row++, wide--) {
            for (int k = 0; k < wide && i < logs; k++, i++) {
                float o = (k - (wide - 1) / 2f) * 0.25f, h0 = hash(x + i, z, 71), y = g + 0.11f + row * 0.21f, j = 0.12f * (h0 - 0.5f);
                wood.log(x + ax * o - bx * (1.05f + j), y, z + az * o - bz * (1.05f + j), x + ax * o + bx * (1.05f - j), y, z + az * o + bz * (1.05f - j),
                        0.125f, 0.110f, Carpentry.LOG, h0, Carpentry.dye(BARK, 0.9f + 0.25f * h0), 0f, 0.012f, 0f);
            }
        }
    }

    /** Sawn boards, two and two. */
    private void sheets(Carpentry wood, float sx, float sz, float ax, float az, float left) {
        int sheets = Math.round(8 * left);
        float bx = -az, bz = ax, sg = map.groundAt(sx, sz);
        if (map.riverDepthAt(sx, sz) > 0.05f) {
            return;
        }
        for (int k = 0; k < sheets; k++) {
            float h0 = hash(sx, sz + k, 73);
            wood.plank(sx + ax * ((k & 1) * 0.31f - 0.155f), sg + 0.08f + (k >> 1) * 0.085f, sz + az * ((k & 1) * 0.31f - 0.155f), bz + ax * 0f, -bx, bx, bz, 0.145f,
                    1.2f + 0.1f * h0, 0.038f, 0f, h0, Carpentry.dye(FRESH, 0.88f + 0.2f * h0), 0.05f);
        }
    }

    // ----------------------------------------------------------- the water

    /** What the river does at a pile: heaps up before it, parts, and trails foam and weed behind. */
    private void stream(Carpentry foam, float x, float z, float own) {
        float[] flow = map.riverFlow();
        int v = Math.round(z) * BattleMap.VERTS + Math.round(x);
        float dx = flow[v * 2], dz = flow[v * 2 + 1];
        if (dx == 0f && dz == 0f) {
            return;
        }
        float strength = Math.min(1f, map.riverDepthAt(x, z) * 1.3f);
        float[] white = {0.80f, 0.86f, 0.88f}, green = {0.030f, 0.062f, 0.012f};
        lay(foam, x, z, dx, dz, -0.62f, 0.62f, 0.52f, -1f, 1f, Carpentry.COLLAR + own, white, 0.85f * strength);
        lay(foam, x, z, dx, dz, 0.12f, 1.25f, 0.62f, 0f, 0.45f, Carpentry.WAKE + own, white, 0.72f * strength);
        lay(foam, x, z, dx, dz, 1.25f, 2.60f, 0.62f, 0.45f, 1f, Carpentry.WAKE + own, white, 0.72f * strength);
        if (own > 0.35f) {
            lay(foam, x, z, dx, dz, 0.10f, 0.85f, 0.15f, 0f, 1f, Carpentry.WEED + own, green, 0.85f);
        }
    }

    /** A piece lying on the river from {@code from} to {@code to} downstream of a point. */
    private void lay(Carpentry foam, float x, float z, float dx, float dz, float from, float to, float wide, float v0, float v1, float what, float[] rgb, float a) {
        float[] q = {-1, 0, 1, 0, 1, 1, -1, 0, 1, 1, -1, 1};
        for (int k = 0; k < 6; k++) {
            float p = q[k * 2], t = q[k * 2 + 1], s = from + (to - from) * t;
            float px = x + dx * s - dz * p * wide, pz = z + dz * s + dx * p * wide;
            // Up the sloping bed it would dip into the bank: the height is that of midstream.
            float y = Math.max(map.groundAt(px, pz), map.groundAt(x + dx * s, z + dz * s)) + 0.05f;
            foam.corner(px + TX * 0.12f, y + TY * 0.12f, pz + TZ * 0.12f, 0f, 1f, 0f, p, v0 + (v1 - v0) * t, what, 0f, rgb, a);
        }
    }

    /** The decks' shadows, on whatever lies under them, by the sun as it stands. */
    private void shadows() {
        Carpentry c = new Carpentry();
        for (float[] b : map.bridges()) {
            shadow(c, b, map.deckLevel(b), -b[4], b[4]);
        }
        for (Work w : works) {
            float decked = w.kind != BRIDGE ? 0f : Math.max(0f, (w.share - 0.60f) / 0.40f) * 2f * w.site[4];
            if (decked > 0.4f) {
                shadow(c, w.site, map.deckHeight(w.site), w.from > 0 ? w.site[4] - decked : -w.site[4], w.from > 0 ? w.site[4] : -w.site[4] + decked);
            }
        }
        shade.setMesh(c.mesh());
        shade.updateModelBound();
    }

    private void shadow(Carpentry c, float[] b, float y, float t0, float t1) {
        // On the ground, a unit of height throws this much; the painted sun, drawn out and turned as the sprites' shadows are.
        double sx = -View.SUN.x / View.SUN.y, sz = -View.SUN.z / View.SUN.y;
        double right = (sx - sz) * 0.7071, up = -(sx + sz) * 0.7071, ca = Math.cos(cast.y), sa = Math.sin(cast.y);
        double r2 = (right * ca - up * sa) * cast.x, u2 = (right * sa + up * ca) * cast.x;
        float fx = (float) ((r2 - u2) * 0.7071), fz = (float) ((-r2 - u2) * 0.7071);
        int along = Math.max(4, Math.round((t1 - t0) / 0.6f)), across = 6;
        float[][][] g = new float[along + 1][across + 1][];
        for (int i = 0; i <= along; i++) {
            for (int j = 0; j <= across; j++) {
                float t = t0 + (t1 - t0) * i / along, v = -1.2f + 2.4f * j / across;
                float ox = b[0] + b[2] * t - b[3] * v * WIDE, oz = b[1] + b[3] * t + b[2] * v * WIDE, px = ox, pz = oz, drop = 0f;
                for (int k = 0; k < 4; k++) {
                    drop = Math.max(0f, y - 0.1f - map.groundAt(px, pz));
                    px = ox + fx * drop;
                    pz = oz + fz * drop;
                }
                // Against the bank itself there is no room for one.
                g[i][j] = new float[]{px + TX * 0.06f, map.groundAt(px, pz) + 0.04f + TY * 0.06f, pz + TZ * 0.06f, v, 0.5f * Math.max(0f, 1f - drop / 0.35f)};
            }
        }
        float[] black = new float[3];
        for (int i = 0; i < along; i++) {
            for (int j = 0; j < across; j++) {
                float[][] q = {g[i][j], g[i + 1][j], g[i + 1][j + 1], g[i][j], g[i + 1][j + 1], g[i][j + 1]};
                for (float[] p : q) {
                    c.corner(p[0], p[1], p[2], 0f, 1f, 0f, p[3], p[4], Carpentry.SHADOW, 0f, black, 0.42f * cast.z);
                }
            }
        }
    }

    // --------------------------------------------------------- the causeway

    /**
     * Logs side by side across the way, half sunk in the bed they were laid
     * on, a pole along either edge to hold them down, pinned by stakes, and
     * brushwood sticking out from under.
     */
    private void causeway(Carpentry wood, float[] line, float upto) {
        float carry = 0f, gone = 0f;
        int n = 0;
        float[][] was = new float[2][];
        for (int k = 2; k + 1 < line.length; k += 2) {
            float x0 = line[k - 2], z0 = line[k - 1], x1 = line[k], z1 = line[k + 1], len = (float) Math.hypot(x1 - x0, z1 - z0);
            if (carry >= len) {
                carry -= len;
                gone += len;
                continue;
            }
            float ax = (x1 - x0) / len, az = (z1 - z0) / len, bx = -az, bz = ax;
            for (float t = carry; t < len; t += LOG_STEP, n++) {
                if (gone + t > upto) {
                    return;
                }
                float x = x0 + ax * t, z = z0 + az * t, y = map.elevationAt(x, z);
                float h0 = hash(x, z, 81), h1 = hash(x, z, 82), h2 = hash(x, z, 83);
                float r = 0.130f + 0.045f * h0, reach = 1.22f + 0.22f * h1, off = 0.16f * (h2 - 0.5f), skew = 0.09f * (h0 - 0.5f), sunk = y + 0.03f + 0.05f * h2;
                wood.log(x - bx * (reach - off) - ax * skew, sunk, z - bz * (reach - off) - az * skew, x + bx * (reach + off) + ax * skew, sunk + 0.02f * (h1 - 0.5f),
                        z + bz * (reach + off) + az * skew, r, r * (0.86f + 0.1f * h1), Carpentry.LOG, h1, Carpentry.dye(n % 5 == 2 ? DRIVEN : BARK, 0.80f + 0.32f * h2), 0.9f, 0.015f, 0f);
                if (n % 2 == 0) {
                    // Brushwood.
                    float s = h1 < 0.5f ? -1f : 1f;
                    for (int q = 0; q < 3; q++) {
                        float a = hash(x + q, z, 84), w = (a - 0.5f) * 0.7f, l = 0.35f + 0.35f * hash(x, z + q, 85);
                        float gx = x + bx * s * 1.2f, gz = z + bz * s * 1.2f, ox = bx * s * l + ax * w * l, oz = bz * s * l + az * w * l;
                        wood.log(gx, y + 0.02f, gz, gx + ox, map.elevationAt(gx + ox, gz + oz) + 0.05f + 0.10f * a, gz + oz, 0.022f, 0.008f, Carpentry.LOG, a,
                                Carpentry.dye(BEAM, 0.75f + 0.4f * a), 0f, 0f, 0f);
                    }
                }
                if (n % 6 == 0) {
                    for (int side = 0; side < 2; side++) {
                        float s = side * 2 - 1, h3 = hash(x, z, 86 + side), o = 1.06f * s;
                        float ex = x + bx * o, ez = z + bz * o, ey = map.elevationAt(ex, ez) + 0.25f;
                        if (was[side] != null) {
                            wood.log(was[side][0], was[side][1], was[side][2], ex + ax * 0.18f, ey, ez + az * 0.18f, 0.070f, 0.058f, Carpentry.LOG, h3,
                                    Carpentry.dye(POLE, 0.85f + 0.2f * h3), 0.5f, 0.03f, 0f);
                        }
                        was[side] = new float[]{ex - ax * 0.10f, ey, ez - az * 0.10f};
                        wood.log(ex + bx * s * 0.13f, y - 0.2f, ez + bz * s * 0.13f, ex + bx * s * 0.17f, ey + 0.24f + 0.10f * h3, ez + bz * s * 0.17f, 0.052f, 0.046f, Carpentry.LOG, h3,
                                Carpentry.dye(DRIVEN, 1.0f), 0f, 0.006f, 0f);
                    }
                }
                carry = t + LOG_STEP - len;
            }
            gone += len;
        }
    }

    /** A causeway in hand: logs as far as they have got, brushwood strewn before them, and stakes to show the way. */
    private void begun(Carpentry wood, Work w) {
        float[] now = reached(w);
        for (int k = 0; k < w.spans.size(); k++) {
            float[] span = w.spans.get(k);
            float len = length(span), laid = k < (int) now[0] ? len : k > (int) now[0] ? 0f : now[1];
            if (laid > 0.2f) {
                causeway(wood, span, laid);
            }
            for (float t = laid + 0.3f; t < Math.min(len, laid + 3.4f) && k == (int) now[0]; t += 0.22f) {
                float[] p = along(span, t);
                for (int q = 0; q < 3; q++) {
                    float a = hash(p[0] + q, p[1], 91), c = hash(p[0], p[1] + q, 92), o = (a - 0.5f) * 2.2f, turn = (c - 0.5f) * 1.2f;
                    float dx = -p[3] + p[2] * turn, dz = p[2] + p[3] * turn, x = p[0] - p[3] * o, z = p[1] + p[2] * o, y = map.groundAt(x, z) + 0.03f + 0.05f * c;
                    wood.log(x - dx * 0.45f, y, z - dz * 0.45f, x + dx * 0.45f, y + 0.04f * a, z + dz * 0.45f, 0.026f, 0.010f, Carpentry.LOG, a, Carpentry.dye(BEAM, 0.75f + 0.4f * a),
                            0f, 0.03f, 0f);
                }
            }
            for (float t = laid + 1.2f; t < len; t += 2.6f) {
                float[] p = along(span, t);
                for (int side = -1; side <= 1; side += 2) {
                    float h0 = hash(p[0], p[1], 95 + side), x = p[0] - p[3] * 1.2f * side, z = p[1] + p[2] * 1.2f * side, y = map.groundAt(x, z);
                    wood.log(x, y - 0.2f, z, x + 0.08f * (h0 - 0.5f), y + 0.62f + 0.16f * h0, z + 0.06f * h0, 0.042f, 0.036f, Carpentry.LOG, h0, Carpentry.dye(FRESH, 0.85f + 0.15f * h0), 0.8f, 0f, 0f);
                }
            }
        }
        float[] heap = heap(w.spans.get((int) now[0]));
        if (heap != null) {
            heaped(wood, heap[0], heap[1], -heap[3], heap[2], 1f - 0.8f * w.share);
        }
    }

    // ------------------------------------------------------------ the bench

    /** A beam on two trestles, squared as far as he has got, and the ground white with chips. */
    private void bench(Carpentry wood, float[] stand) {
        float tx = stand[3], tz = stand[4], x = stand[0] + tx * 0.62f, z = stand[2] + tz * 0.62f, ax = -tz, az = tx, g = map.groundAt(x, z), own = hash(x, z, 101);
        for (int e = -1; e <= 1; e += 2) {
            float ex = x + ax * 0.62f * e, ez = z + az * 0.62f * e;
            for (int s = -1; s <= 1; s += 2) {
                wood.log(ex - tx * 0.24f * s, g - 0.05f, ez - tz * 0.24f * s, ex + tx * 0.13f * s, g + 0.56f, ez + tz * 0.13f * s, 0.036f, 0.032f, Carpentry.LOG, own, Carpentry.dye(POLE, 0.95f), 0.5f, 0f, 0f);
            }
        }
        wood.plank(x + ax * 0.45f, g + 0.52f, z + az * 0.45f, tx, tz, ax, az, 0.095f, 0.65f, 0.09f, 0f, own, Carpentry.dye(FRESH, 1.0f), 0.05f);
        wood.log(x - ax * 0.20f, g + 0.52f, z - az * 0.20f, x - ax * 1.15f, g + 0.52f, z - az * 1.15f, 0.115f, 0.110f, Carpentry.LOG, own, Carpentry.dye(BARK, 1f), 0f, 0.008f, 0f);
        for (int k = 0; k < 34; k++) {
            float a = hash(x + k, z, 103) * 6.2832f, d = 0.25f + 1.05f * hash(x, z + k, 104), c = hash(x + k, z + k, 105);
            float px = x + (float) Math.cos(a) * d, pz = z + (float) Math.sin(a) * d, ca = (float) Math.cos(a * 3f), sa = (float) Math.sin(a * 3f);
            wood.plank(px, map.groundAt(px, pz) + 0.022f, pz, ca, sa, -sa, ca, 0.022f + 0.018f * c, 0.045f + 0.05f * c, 0.006f, 0.012f * c, c, Carpentry.dye(0xE2C898, 0.85f + 0.2f * c), 0.05f);
        }
    }

    // ------------------------------------------------------------- the mill

    /** A point of the mill in the world, in its own axes: across, up, and toward the river. */
    private float[] of(Work w, double x, double y, double z) {
        float[] p = Structures.spot(w.from, x * Watermills.SIZE, y * Watermills.SIZE, z * Watermills.SIZE);
        return new float[]{w.site[0] + p[0], map.groundAt(w.site[0], w.site[1]) + p[1], w.site[1] + p[2]};
    }

    private void beam(Carpentry wood, Work w, double x0, double y0, double z0, double x1, double y1, double z1, float r, int salt) {
        float[] a = of(w, x0, y0, z0), b = of(w, x1, y1, z1);
        float h0 = hash(w.site[0] + salt, w.site[1], 111);
        wood.log(a[0], a[1], a[2], b[0], b[1], b[2], r * 1.3f, r * 1.2f, Carpentry.LOG, h0, Carpentry.dye(FRESH, 0.78f + 0.16f * h0), 1f, 0.006f, 0f);
    }

    /** How far a stage has got between two shares of the whole. */
    private static float stage(float share, float from, float to) {
        return Math.max(0f, Math.min(1f, (share - from) / (to - from)));
    }

    /** The mill as it goes up, to the measure of the finished one: footing, frame, rafters, boards and last the wheel. */
    private void mill(Carpentry wood, Work w) {
        float footing = stage(w.share, 0f, 0.22f), frame = stage(w.share, 0.20f, 0.48f), roof = stage(w.share, 0.48f, 0.68f), walls = stage(w.share, 0.66f, 0.96f);
        int stones = 46, put = Math.round(stones * footing);
        for (int i = 0; i < put; i++) {
            // Twice round, the second course over the joints of the first.
            float t = (i % 23 + (i >= 23 ? 0.5f : 0f)) / 23f * 9.2f, h0 = hash(w.site[0] + i, w.site[1], 121);
            float x = t < 2.5f ? t - 1.25f : t < 4.6f ? 1.25f : t < 7.1f ? 5.85f - t : -1.25f, z = t < 2.5f ? -1.05f : t < 4.6f ? t - 3.55f : t < 7.1f ? 1.05f : 8.15f - t;
            float[] p = of(w, x, i >= 23 ? 0.27 : 0.05, z);
            wood.stone(p[0], p[1], p[2], 0.31f + 0.07f * h0, 0.31f + 0.05f * h0, h0, Carpentry.dye(STONES, 0.85f + 0.3f * h0));
        }
        double[] xs = {-1.15, 0, 1.15}, zs = {-1.0, 0.80};
        int pieces = Math.round(frame * 20), n = 0;
        for (double z : zs) {
            if (n++ < pieces) {
                beam(wood, w, -1.25, 0.55, z, 1.25, 0.55, z, 0.075f, n);
            }
        }
        for (double x : new double[]{-1.15, 1.15}) {
            if (n++ < pieces) {
                beam(wood, w, x, 0.56, -1.05, x, 0.56, 0.85, 0.070f, n);
            }
        }
        for (double x : xs) {
            for (double z : zs) {
                if (n++ < pieces) {
                    beam(wood, w, x, 0.55, z, x, 1.93, z, 0.070f, n);
                }
            }
        }
        for (double z : zs) {
            if (n++ < pieces) {
                beam(wood, w, -1.32, 1.95, z, 1.32, 1.95, z, 0.072f, n);
            }
        }
        for (double x : xs) {
            if (n++ < pieces) {
                beam(wood, w, x, 1.96, -1.12, x, 1.96, 0.92, 0.066f, n);
            }
        }
        for (int e = -1; e <= 1; e += 2) {
            for (double z : zs) {
                if (n++ < pieces) {
                    beam(wood, w, e * 1.12, 1.25, z, e * 0.55, 1.90, z, 0.042f, n);
                }
            }
        }
        int pairs = Math.round(roof * 6);
        for (int k = 0; k < pairs; k++) {
            double x = -1.35 + 0.54 * k;
            for (int e = -1; e <= 1; e += 2) {
                beam(wood, w, x, 1.90, -0.1 + e * 1.12, x, 3.0, -0.1 - e * 0.03, 0.045f, 30 + k * 2 + e);
            }
        }
        if (roof > 0.8f) {
            beam(wood, w, -1.42, 2.98, -0.1, 1.42, 2.98, -0.1, 0.050f, 50);
        }
        int courses = Math.round(walls * 9);
        for (int k = 0; k < courses; k++) {
            float y = 0.70f + 0.148f * k;
            for (int side = 0; side < 4; side++) {
                boolean end = side < 2;
                double off = side % 2 == 0 ? -1 : 1;
                float h0 = hash(w.site[0] + k, w.site[1] + side, 131);
                float[] m = end ? of(w, off * 1.21, y, -0.1) : of(w, 0, y, off < 0 ? -1.07 : 0.87), a = Structures.spot(w.from, end ? 1 : 0, 0, end ? 0 : 1);
                // The door is left open on the side away from the river.
                boolean door = side == 2 && k < 6;
                for (int half = door ? -1 : 0; half <= (door ? 1 : 0); half += 2) {
                    float[] c = door ? of(w, half * 0.78, y, -1.07) : m;
                    wood.plank(c[0], c[1], c[2], a[0], a[2], -a[2], a[0], 0.033f, (door ? 0.42f : end ? 0.93f : 1.20f) * Watermills.SIZE, 0.105f, 0f, h0, Carpentry.dye(FRESH, 0.80f + 0.22f * h0), 0.05f);
                    if (!door) {
                        break;
                    }
                }
            }
        }
        if (w.share < 1f) {
            float left = 1f - w.share;
            float[] a = yard(w, STACK_X, STACK_Z), d = Structures.spot(w.from, 0, 0, 1), s = yard(w, STACK_X - 0.2f, STACK_Z - 2.1f);
            heaped(wood, a[0], a[1], d[0], d[2], left);
            sheets(wood, s[0], s[1], d[0], d[2], left);
        }
        if (w.share > 0.45f && w.share < 1f) {
            // The wheel is made meanwhile, and leans on the wall till it is wanted.
            int cut = Math.round(stage(w.share, 0.45f, 0.85f) * 12);
            for (int k = 0; k < cut; k++) {
                double p = k * Math.PI / 6, q = (k + 1) * Math.PI / 6, r = 0.88;
                double x = 1.62, tilt = 0.20;
                beam(wood, w, x - tilt * Math.sin(p), 0.95 + r * Math.sin(p), -0.1 + r * Math.cos(p), x - tilt * Math.sin(q), 0.95 + r * Math.sin(q), -0.1 + r * Math.cos(q), 0.045f, 60 + k);
                if (k % 2 == 0) {
                    beam(wood, w, x, 0.95, -0.1, x - tilt * Math.sin(p), 0.95 + r * Math.sin(p), -0.1 + r * Math.cos(p), 0.034f, 80 + k);
                }
            }
        }
    }
}
