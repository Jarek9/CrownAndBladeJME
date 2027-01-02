package com.crownandblade.render;

import com.crownandblade.render.bake.Animals;
import com.crownandblade.render.bake.Animals.Anim;
import com.crownandblade.render.bake.Figure;
import com.crownandblade.render.bake.V;
import com.crownandblade.render.bake.View;
import com.crownandblade.world.BattleMap;
import com.jme3.asset.AssetManager;
import com.jme3.material.MatParamOverride;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;
import com.jme3.math.Vector4f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.shader.VarType;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import com.crownandblade.render.bake.Skin;

/**
 * Everyone who goes on two legs or four, as solids: beasts, the lords who ride, soldiers and villagers.
 *
 * Every moment of every movement is a mesh of its own, made when it is first
 * wanted and shared by all who go through it after. So a beast is one thing
 * to draw, and turns as smoothly as it likes. Where its joints are comes from
 * Gait.
 */
public final class Beasts {

    /** What there is: sheep, a brown one, a ram, a lamb; a pig, and one with black patches; a hind, a stag, a fawn; a wolf; dogs, by their coats. */
    static final int SHEEP = 0, BROWN = 1, RAM = 2, LAMB = 3, PIG = 4, SPOTTED = 5, HIND = 6, STAG = 7, FAWN = 8, WOLF = 9, DOG = 10,
        /** A mule with its packs and one in harness; a saddled horse, by its coat, and one with its lord on it; and from there on people, by who they are and what they hold. */
        MULE = 20, DRAUGHT = 21, HORSE = 22, RIDER = 24, PEOPLE = 64;
    /** In place of a movement: a stag roaring; and the pictures to it. */
    private static final int ROAR = 15, ROAR_FRAMES = 16;
    /** Black, brown, sandy and grey. */
    private static final int[] DOGS = {0x565254, 0x90786A, 0xC0AE98, 0x96969A};
    private static final int NEAR = 0, MID = 1, FAR = 2, TINY = 3;

    private final BattleMap map;
    private final Node node = new Node("beasts");
    private final Material hide, hull, dark;
    private final Underfoot shades;
    private final Flipbook book = new Flipbook();
    /** Plainer ones made at once since the last picture while the fine ones are in the making, and how many may be. */
    private int made;
    private static final int AT_ONCE = 5;
    /** How long a frame may be kept waiting for what is seen from afar, in nanoseconds. */
    private static final long LONGEST = 4_000_000L;
    private long began;
    private final List<Slot> pool = new ArrayList<>();
    private int used, last, level = MID;

    private static final Mesh NOTHING = new Clay().mesh();

    /** One thing shown, and what is peculiar to it. */
    private static final class Slot {
        Geometry body, rim;
        final Vector3f dye = new Vector3f();
        final MatParamOverride livery = new MatParamOverride(VarType.Vector3, "Livery", dye),
                there = new MatParamOverride(VarType.Vector2, "Fade", new com.jme3.math.Vector2f(1f, 0f)),
                struck = new MatParamOverride(VarType.Vector4, "Tint", ColorRGBA.White);
        boolean rimmed;
    }

    public Beasts(AssetManager assets, BattleMap map) {
        this.map = map;
        hide = BridgeMesh.timber(assets, false);
        hide.setBoolean("Turning", true);
        hide.setVector3("Livery", new Vector3f(0.3f, 0.3f, 0.3f));
        hull = BridgeMesh.timber(assets, false);
        hull.setBoolean("Turning", true);
        hull.setBoolean("Hull", true);
        Material dark = BridgeMesh.timber(assets, true);
        this.dark = dark;
        shades = new Underfoot(node, dark);
    }

    public Node node() {
        return node;
    }

    /** For tests: how many are shown, meshes made, corners in all of them, meshes waited for. */
    public int[] counts() {
        return new int[]{last, book.size(), book.corners(), book.waiting(), book.made()};
    }

    public void light(float time, ColorRGBA tint, float clouds, float mist, Wind air, float wet, float blaze) {
        this.tint = tint;
        BridgeMesh.light(hide, time, tint, clouds, mist, air, 0f, wet * 0.5f, blaze);
        BridgeMesh.light(dark, time, tint, clouds, mist, air, 0f, 0f, blaze);
    }

    public void fires(Vector4f[] fires, int count) {
        BridgeMesh.fires(hide, fires, count);
    }

    /** @param dots how many dots of the screen a unit takes */
    public void view(float dots) {
        level = dots > 20f * (level == NEAR ? 0.92f : 1f) ? NEAR : dots > 7.5f * (level <= MID ? 0.92f : 1f) ? MID : dots > 3f * (level <= FAR ? 0.92f : 1f) ? FAR : TINY;
    }

    // ------------------------------------------------------------ what is shown

    void begin() {
        used = 0;
        made = 0;
        book.collect();
        began = System.nanoTime();
    }

    /**
     * @param ticks  how far into the movement, in its own count; see Animals.Anim
     * @param turned the way it is turned, 0..8 round from toward the viewer; less than 0 for {@code facing}
     * @param gone   how far it has sunk away, 0..1
     */
    void show(int kind, Anim anim, float ticks, float x, float z, float turned, int facing, float size, float gone) {
        show(kind, anim, ticks, x, z, turned, facing, size, gone, 1f);
    }

    /** @param there how much of it is to be seen, 0..1 */
    void show(int kind, Anim anim, float ticks, float x, float z, float turned, int facing, float size, float gone, float there) {
        float y = map.elevationAt(x, z);
        place(beast(kind, anim, ticks), x, y - gone * 0.7f * size, z, turned < 0f ? facing & 7 : turned, size, 0f, true, null, there);
        if (gone < 0.3f) {
            shades.add(x, y, z, 0.16f * size, 0.62f * size, 0.58f * size, there);
        }
    }

    /** A stag in the rut. @param t how far through its roar, 0..1 */
    void roar(float t, float x, float z, float turned, int facing, float size) {
        int f = Math.max(0, Math.min(ROAR_FRAMES - 1, (int) (t * ROAR_FRAMES)));
        float y = map.elevationAt(x, z);
        place(moment(STAG, ROAR, f, ROAR_FRAMES), x, y, z, turned < 0f ? facing & 7 : turned, size, 0f, true, null, 1f);
        shades.add(x, y, z, 0.16f * size, 0.62f * size, 0.58f * size, 1f);
    }

    /** A horse or a mule; what it wears is in its lord's colours. */
    void horse(int kind, Anim anim, float ticks, float x, float y, float z, float turned, int facing, float size, ColorRGBA whose, float roll, float there) {
        place(beast(kind, anim, ticks), x, y, z, turned < 0f ? facing & 7 : turned, size, roll, roll == 0f, whose, there);
        if (roll == 0f) {
            shades.add(x, y, z, 0.24f * size, 0.72f * size, 0.60f * size, there);
        }
    }

    /** A lord in the saddle. @param a as for {@link #person} */
    void rider(int coat, Animals.Ride ride, float ticks, float x, float y, float z, float turned, int facing, float size, ColorRGBA whose, float a) {
        int f = Math.floorMod((int) Math.floor(ticks * ride.frames / ride.cycle), ride.frames);
        place(moment(RIDER + coat, ride.ordinal(), f, ride.frames), x, y, z, turned < 0f ? facing & 7 : turned, size, 0f, true, whose, a);
        shades.add(x, y, z, 0.50f * size, 0.95f * size, 0.58f * size, 1f);
    }

    /**
     * Someone on his own feet.
     *
     * @param a      below one he is only partly there; above it he blinks, for a blow
     * @param turned the way he is turned, 0..8; where that is not near what his frame says, as the frame says
     */
    void person(Frame who, float x, float y, float z, float size, float r, float g, float b, float a, float turned, float roll) {
        float way = (who.turned & 7) + (who.turned >> 3) * 0.5f;
        if (turned >= 0f) {
            float off = Math.abs(turned - way) % 8f;
            way = Math.min(off, 8f - off) < 0.8f ? turned : way;
        }
        boolean lies = who.anim.falls() || who.anim == Figure.Anim.SLEEP;
        whose.set(r, g, b, 1f);
        place(moment(PEOPLE + who.body.ordinal() * 16 + who.item.ordinal(), who.anim.ordinal(), who.moment, who.anim.frames), x, y, z, way, size, roll, lies, whose, a);
        float k = size * (float) who.body.scale, ground = map.elevationAt(x, z);
        if (who.anim == Figure.Anim.ROW || Math.abs(y - ground) > 0.7f || level == TINY) {
            return;
        }
        if (lies) {
            shades.add(x, y, z, 0.10f * k, 0.62f * k, 0.62f * k, Math.min(1f, a) * 0.8f);
        } else {
            shades.add(x, y, z, 0.40f * k, 0.60f * k, 0.25f * k, Math.min(1f, a));
        }
    }

    private final ColorRGBA whose = new ColorRGBA();

    /** The one shown last has a bright line round it. */
    void mark() {
        if (used == 0) {
            return;
        }
        Slot s = pool.get(used - 1);
        if (s.rim == null) {
            s.rim = BridgeMesh.unpicked("beast-rim", hull);
            node.attachChild(s.rim);
        }
        s.rim.setMesh(s.body.getMesh());
        s.rim.updateModelBound();
        s.rim.setLocalTransform(s.body.getLocalTransform());
        s.rim.setCullHint(Spatial.CullHint.Inherit);
        s.rimmed = true;
    }

    private ColorRGBA tint = ColorRGBA.White;

    private static float dyed(float c, float grey) {
        return Smoke.linear(c + (grey - c) * 0.24f) * 1.65f + 0.010f;
    }

    /** @param slopes whether it lies or stands with the slope, fore and aft; a man stands upright on it */
    private void place(Mesh m, float x, float y, float z, float turned, float size, float roll, boolean slopes, ColorRGBA dye, float a) {
        Slot s;
        if (used == pool.size()) {
            s = new Slot();
            s.body = BridgeMesh.unpicked("beast", hide);
            s.body.addMatParamOverride(s.livery);
            s.body.addMatParamOverride(s.there);
            s.body.addMatParamOverride(s.struck);
            pool.add(s);
            node.attachChild(s.body);
        } else {
            s = pool.get(used);
        }
        used++;
        Geometry g = s.body;
        if (g.getMesh() != m) {
            g.setMesh(m);
        }
        if (s.rimmed) {
            s.rim.setCullHint(Spatial.CullHint.Always);
            s.rim.setMesh(NOTHING);
            s.rimmed = false;
        }
        s.livery.setEnabled(dye != null);
        if (dye != null) {
            float grey = (dye.r + dye.g + dye.b) / 3f;
            s.dye.set(dyed(dye.r, grey), dyed(dye.g, grey), dyed(dye.b, grey));
        }
        s.there.setEnabled(a < 1f);
        if (a < 1f) {
            ((com.jme3.math.Vector2f) s.there.getValue()).x = a;
        }
        s.struck.setEnabled(a > 1f);
        if (a > 1f) {
            float k = Math.min(1f, a - 1f);
            s.struck.setValue(new ColorRGBA(tint.r * (1f + 1.1f * k) + 0.3f * k, tint.g * (1f + 1.1f * k) + 0.3f * k, tint.b * (1f + 1.1f * k) + 0.3f * k, 1f));
        }
        double w = turned * Math.PI / 4;
        float fx = (float) (0.70710678 * (Math.cos(w) + Math.sin(w))), fz = (float) (0.70710678 * (Math.cos(w) - Math.sin(w)));
        Quaternion way = new Quaternion().fromAngleAxis((float) Math.atan2(fx, fz), Vector3f.UNIT_Y);
        if (slopes) {
            float d = 0.5f * size, rise = (map.elevationAt(x + fx * d, z + fz * d) - map.elevationAt(x - fx * d, z - fz * d)) / (2f * d);
            way.multLocal(new Quaternion().fromAngleAxis(-(float) Math.atan(rise) * 0.85f, Vector3f.UNIT_X));
        }
        if (roll != 0f) {
            // Over with the boat, about the line of sight.
            way = new Quaternion().fromAngleAxis(roll, new Vector3f(0.7071f, 0f, 0.7071f)).mult(way);
        }
        g.setLocalRotation(way);
        g.setLocalTranslation(x, y, z);
        g.setLocalScale(size);
        g.setCullHint(Spatial.CullHint.Inherit);
    }

    void end() {
        for (int i = used; i < last; i++) {
            Slot s = pool.get(i);
            s.body.setCullHint(Spatial.CullHint.Always);
            // What it showed may be thrown out now.
            s.body.setMesh(NOTHING);
            if (s.rimmed) {
                s.rim.setCullHint(Spatial.CullHint.Always);
                s.rim.setMesh(NOTHING);
                s.rimmed = false;
            }
        }
        last = used;
        shades.lay(map);
    }

    // --------------------------------------------------- moments of a movement

    /** Pictures to a movement: for the gaits more than the painted ones had. */
    private static int frames(int kind, Anim anim) {
        return kind < MULE && (anim == Anim.WALK || anim == Anim.RUN) ? 32 : anim.frames;
    }

    private Mesh beast(int kind, Anim anim, float ticks) {
        int n = frames(kind, anim), f;
        if (anim == Anim.DEATH || anim == Anim.DOWN) {
            f = Math.max(0, Math.min(n - 1, (int) (ticks * n / anim.cycle)));
        } else if (anim == Anim.GRAZE || anim == Anim.HABIT) {
            // Into it once, and round the rest of it after.
            float into = anim == Anim.GRAZE ? 4f : 8f, t = ticks < into ? Math.max(0f, ticks) : into + (ticks - into) % (anim.cycle - into);
            f = Math.min(n - 1, (int) (t * n / anim.cycle));
        } else {
            f = Math.floorMod((int) Math.floor(ticks * n / anim.cycle), n);
        }
        return moment(kind, anim.ordinal(), f, n);
    }

    private static long key(int kind, int anim, int f, int level) {
        return ((kind * 128L + anim) * 64 + f) * 4 + level;
    }

    /** One moment out of {@code n}, or the nearest thing there is to it while it is being made. */
    private Mesh moment(int kind, int anim, int f, int n) {
        int level = this.level == TINY && kind < MULE ? FAR : this.level;
        long key = key(kind, anim, f, level);
        Mesh m = book.get(key);
        if (m != null) {
            return m;
        }
        if (level >= FAR) {
            for (int finer = FAR - 1; finer >= NEAR && System.nanoTime() - began > LONGEST; finer--) {
                // Enough for this frame: a finer one does as well, if there is one.
                m = book.get(key(kind, anim, f, finer));
                if (m != null) {
                    return m;
                }
            }
            return book.now(key, hands -> make(hands, kind, anim, f, n, level));
        }
        book.want(key, hands -> make(hands, kind, anim, f, n, level));
        for (int off = 1; off <= 4; off++) {
            m = f - off >= 0 ? book.get(key(kind, anim, f - off, level)) : null;
            if (m == null && f + off < n) {
                m = book.get(key(kind, anim, f + off, level));
            }
            if (m != null) {
                return m;
            }
        }
        for (int plain = level + 1; plain <= FAR; plain++) {
            m = book.get(key(kind, anim, f, plain));
            if (m != null) {
                return m;
            }
        }
        int plain = level == NEAR && ++made <= AT_ONCE ? MID : FAR;
        return book.now(key(kind, anim, f, plain), hands -> make(hands, kind, anim, f, n, plain));
    }

    private static Clay make(Sculptor hands, int kind, int anim, int f, int n, int level) {
        if (kind >= MULE) {
            return sculpted(hands, kind, anim, f, level);
        }
        if (anim == ROAR) {
            Clay c = new Clay();
            double t = f / (ROAR_FRAMES - 1.0);
            deer(c, Gait.roar(t), STAG, Gait.roaring(t), level);
            return c;
        }
        Anim a = Anim.values()[anim];
        return make(kind, a, f * (double) a.frames / n, level);
    }

    /** What a painter draws, made solid. */
    static Clay sculpted(Sculptor r, int kind, int anim, int f, int level) {
        r.begin(level);
        if (kind >= PEOPLE) {
            Figure.Body body = Figure.Body.values()[(kind - PEOPLE) / 16];
            Figure.Item item = Figure.Item.values()[(kind - PEOPLE) % 16];
            // His hair goes with who he is and what he does, not with the way he faces.
            Figure.draw(r, body, item, Figure.Anim.values()[anim], f, 0, item.ordinal() + body.ordinal() * 3);
        } else if (kind >= RIDER) {
            Animals.rider(r, Animals.Ride.values()[anim], f, 0, kind - RIDER);
        } else if (kind >= HORSE) {
            Animals.horse(r, Anim.values()[anim], f, 0, kind - HORSE);
        } else {
            Animals.mule(r, Anim.values()[anim], f, 0, kind == DRAUGHT);
        }
        return r.done();
    }

    // -------------------------------------------------------------- the making

    /** For tests too: one beast at one moment. */
    static Clay make(int kind, Anim anim, double frame, int level) {
        Clay c = new Clay();
        if (kind >= DOG) {
            dog(c, Gait.pose(Gait.DOG, anim, frame), DOGS[(kind - DOG) % DOGS.length], level);
        } else if (kind == WOLF) {
            wolf(c, Gait.pose(Gait.WOLF, anim, frame), level);
        } else if (kind >= HIND) {
            deer(c, Gait.pose(Gait.DEER, anim, frame), kind, 0, level);
        } else if (kind >= PIG) {
            pig(c, Gait.pose(Gait.PIG, anim, frame), kind == SPOTTED, level);
        } else {
            sheep(c, Gait.pose(Gait.SHEEP, anim, frame), kind, level);
        }
        return c;
    }

    private static Clay.Paint plain(int rgb) {
        return (ux, uy, uz, p, n) -> rgb;
    }

    private static int mix(int a, int b, double t) {
        t = Math.max(0, Math.min(1, t));
        int out = 0;
        for (int k = 16; k >= 0; k -= 8) {
            int x = a >> k & 255, y = b >> k & 255;
            out |= (int) Math.round(x + (y - x) * t) << k;
        }
        return out;
    }

    /** Evenly scattered over a ball: the k-th of n directions. */
    private static V scattered(int k, int n) {
        double y = 1 - 2 * (k + 0.5) / n, q = Math.sqrt(1 - y * y), a = k * 2.399963;
        return V.of(Math.cos(a) * q, y, Math.sin(a) * q);
    }

    private static void legs(Clay c, Skin skin, Gait.Pose p, double foreTop, double hindTop, double mid, double low, int rgb, int hoof, int level) {
        int round = level == NEAR ? 9 : level == MID ? 6 : 4;
        Clay.Paint coat = plain(rgb), horn = plain(hoof);
        for (int i = 0; i < 4; i++) {
            double top = i < 2 ? foreTop : hindTop;
            V hip = p.hip[i], joint = p.joint[i], foot = p.foot[i];
            if (level > MID) {
                c.limb(p.g(hip), p.g(foot), top, low * 1.3, round, coat);
                continue;
            }
            bones(skin, p, i, top, mid, low, low * 0.9);
            if (level == NEAR) {
                for (int e = -1; e <= 1; e += 2) {
                    // Cloven.
                    V toe = foot.add(V.of(e * low * 0.55, 0, 0));
                    c.limb(p.g(toe.add(V.of(0, low * 1.0, -low * 0.3))), p.g(toe.add(V.of(0, -low * 0.1, low * 0.9))), low * 0.76, low * 0.62, 6, horn);
                }
            } else {
                c.limb(p.g(foot.add(V.of(0, low, 0))), p.g(foot.add(V.of(0, 0, low * 0.6))), low * 1.1, low * 0.9, 5, horn);
            }
        }
    }

    /** What is under the skin of a leg: the long muscle above the joint, the joint, the shin with its sinew. */
    private static void bones(Skin skin, Gait.Pose p, int i, double top, double mid, double low, double off) {
        V hip = p.hip[i], joint = p.joint[i], foot = p.foot[i].add(V.of(0, off, 0));
        skin.capsule(p.g(hip), p.g(joint), top, mid * 0.94);
        skin.capsule(p.g(hip.lerp(joint, 0.10).add(V.of(0, 0, i < 2 ? 0.014 : -0.024))), p.g(hip.lerp(joint, 0.62).add(V.of(0, 0, i < 2 ? 0.006 : -0.010))), top * 1.12, mid * 1.06);
        skin.sphere(p.g(joint.add(V.of(0, 0, i < 2 ? 0.004 : -0.007))), mid * 1.04);
        skin.capsule(p.g(joint), p.g(foot), mid * 0.84, low * 0.90);
        skin.capsule(p.g(joint.lerp(foot, 0.10).add(V.of(0, 0, -mid * 0.45))), p.g(joint.lerp(foot, 0.85).add(V.of(0, 0, -low * 0.55))), mid * 0.38, low * 0.42);
        skin.sphere(p.g(joint.lerp(foot, 0.84)), low * 1.06);
    }

    /** The skin of all four; what paints it is told in uz how far down it is, the joint half way. */
    private static void shanks(Clay c, Skin skin, Gait.Pose p, double fore, double hind, double off, Clay.Paint paint) {
        for (int i = 0; i < 4; i++) {
            V hip = p.hip[i], joint = p.joint[i], foot = p.foot[i].add(V.of(0, off, 0));
            c.skin(skin.laid(new V[]{p.g(hip), p.g(hip.lerp(joint, 0.5)), p.g(joint), p.g(joint.lerp(foot, 0.5)), p.g(foot)}, p.d(0, 0, 1), i < 2 ? fore : hind, 14, 12, false, true, null), paint);
        }
    }

    private static final int LOCKS = 110;

    /** Locks of wool all over a fleece, no two the same: how far it stands out, 0 between them and 1 on top of one. */
    private static double lock(double ux, double uy, double uz) {
        // The same places are asked for at every moment of every movement.
        long key = Math.round((ux + 2) * 8000) << 40 | Math.round((uy + 2) * 8000) << 20 | Math.round((uz + 2) * 8000);
        return WOOL.computeIfAbsent(key, k -> reckoned(ux, uy, uz));
    }

    private static final Map<Long, Double> WOOL = new java.util.concurrent.ConcurrentHashMap<>();

    private static double reckoned(double ux, double uy, double uz) {
        double best = 9;
        for (int k = 0; k < LOCKS; k++) {
            V d = scattered(k, LOCKS);
            double x = d.x - ux, y = d.y - uy, z = d.z - uz, q = (x * x + y * y + z * z) * (1 + 0.25 * Math.sin(k * 5.1));
            best = Math.min(best, q);
        }
        return Math.sqrt(Math.max(0, 1 - best / 0.048));
    }

    /** The locks of a fleece that is laid as a skin. */
    private static double tuffet(double ux, double uy, double t) {
        double z = 1.9 * t - 0.95, q = Math.sqrt(1 - z * z);
        return lock(ux * q, uy * q, z);
    }

    /** Wool so far down a leg, and short hair below. */
    private static Clay.Paint fleeced(int wool, int leg, double to) {
        return (ux, uy, t, at, n) -> t < to ? wool : leg;
    }

    private static void sheep(Clay c, Gait.Pose p, int kind, int level) {
        boolean lamb = kind == LAMB, brown = kind == BROWN;
        int wool = brown ? 0xA88E78 : lamb ? 0xFAF6EC : 0xF0E8D8, deep = brown ? 0x6E5A4A : lamb ? 0xD8D0C0 : 0xB8AC98, face = brown ? 0x6A5648 : lamb ? 0x8A7C72 : 0x645A52, leg = brown ? 0x5E4E42 : lamb ? 0x7E7268 : 0x585048, hoof = 0x4A423C, ear = brown ? 0x7A6656 : 0x74685E;
        double fluff = lamb ? 0.84 : 1;
        Skin skin = level > MID ? null : new Skin(level, 0.045);
        legs(c, skin, p, 0.042, 0.046, 0.030, 0.022, leg, hoof, level);
        int round = level == NEAR ? 9 : 6;
        Clay.Paint fleece = plain(wool);
        V dock = V.of(0, p.by + 0.17, -0.47 * p.stretch), mid = V.of(0, p.by + 0.145, -0.12);
        if (skin == null) {
            c.ball(p.w(mid), p.d(0.262 * fluff, 0, 0), p.d(0, 0.245 * fluff, 0), p.d(0, 0.015, 0.415 * p.stretch * (lamb ? 0.94 : 1)), 8, 5, fleece, null);
            c.limb(p.w(p.neck), p.w(p.head.lerp(p.neck, 0.32)), 0.125 * fluff, 0.088 * fluff, 7, fleece);
        } else {
            shanks(c, skin, p, 0.070, 0.075, 0.018, fleeced(wool, leg, lamb ? 0.20 : 0.34));
            // One fleece over all of it: broad behind, rising a little over the shoulders, and up the neck to behind the ears.
            double f = fluff, l = p.stretch * (lamb ? 0.94 : 1);
            Skin coat = new Skin(level, 0.075);
            coat.ellipsoid(p.w(mid), p.d(0.240 * f, 0, 0), p.d(0, 0.222 * f, 0), p.d(0, 0.015, 0.385 * l));
            coat.ellipsoid(p.w(mid.add(V.of(0, 0.020, -0.17 * l))), p.d(0.222 * f, 0, 0), p.d(0, 0.205 * f, 0), p.d(0, 0, 0.200));
            coat.ellipsoid(p.w(mid.add(V.of(0, 0.005, 0.20 * l))), p.d(0.196 * f, 0, 0), p.d(0, 0.212 * f, 0), p.d(0, 0, 0.165));
            for (int i = 0; i < 4; i++) {
                // Wool to the knees.
                coat.capsule(p.g(p.hip[i]), p.g(p.hip[i].lerp(p.joint[i], 0.45)), 0.082 * f, 0.056 * f);
            }
            coat.capsule(p.w(p.neck.add(V.of(0, -0.01, -0.05))), p.w(p.head.lerp(p.neck, 0.28)), 0.128 * f, 0.086 * f);
            V[] line = {p.w(mid.add(V.of(0, 0.01, -0.25 * l))), p.w(mid.add(V.of(0, 0.005, -0.10 * l))), p.w(mid.add(V.of(0, 0, 0.06 * l))), p.w(mid.add(V.of(0, 0.01, 0.20 * l))), p.w(p.neck), p.w(p.head.lerp(p.neck, 0.30))};
            c.skin(coat.laid(line, p.d(0, 1, 0), 0.34, 30, 34, true, true, (ux, uy, t) -> 0.965 + 0.075 * tuffet(ux, uy, t)), (ux, uy, t, at, n) -> mix(deep, wool, 0.34 + 0.72 * tuffet(ux, uy, t)));
        }
        c.limb(p.w(dock), p.w(dock.add(V.of(0.04 * p.wag, -0.14, -0.03 - 0.05 * p.stream))), 0.05 * fluff, 0.034, round, fleece);
        head(c, p, lamb ? 1.12 : 1, face, ear, level);
        for (int k = 0; k < (level == NEAR ? 7 : level == MID ? 1 : 0); k++) {
            // The topknot.
            double a = k * 0.9;
            c.ball(level == MID ? p.onHead(0, 0.066, -0.030) : p.onHead(0.038 * Math.cos(a), 0.066 + 0.012 * (k % 2), -0.035 + 0.034 * Math.sin(a)), level == MID ? 0.062 : 0.037, 7, 5, fleece);
        }
        if (kind == RAM) {
            horns(c, p, level);
        }
    }

    /** A long face, a Roman nose, a jaw that chews. */
    private static void head(Clay c, Gait.Pose p, double k, int face, int ear, int level) {
        int round = level == NEAR ? 12 : level == MID ? 7 : 5;
        Clay.Paint coat = plain(face), soft = plain(ear);
        c.ball(p.w(p.head), p.headAxis(0.070 * k, 0, 0), p.headAxis(0, 0.075 * k, 0), p.headAxis(0, 0, 0.105 * k), round, level == NEAR ? 9 : 5, coat);
        c.limb(p.onHead(0, 0.012, 0.04 * k), p.onHead(0, -0.012, 0.118 * k), 0.052 * k, 0.037 * k, round, coat);
        if (level > MID) {
            return;
        }
        c.limb(p.onHead(0, -0.040, 0.0), p.onHead(p.jawX, -0.036 - p.jawY, 0.095 * k), 0.042 * k, 0.027 * k, round, plain(mix(face, 0xFFFFFF, 0.10)));
        for (int e = -1; e <= 1; e += 2) {
            double f = p.ear(e);
            c.limb(p.onHead(e * 0.062 * k, 0.035, -0.04), p.onHead(e * 0.120 * k, 0.030 + 0.04 * f, -0.045), 0.020, 0.027, level == NEAR ? 8 : 5, soft);
            c.limb(p.onHead(e * 0.120 * k, 0.030 + 0.04 * f, -0.045), p.onHead(e * 0.170 * k, 0.005 + 0.075 * f, -0.055), 0.027, 0.009, level == NEAR ? 8 : 5, soft);
            if (level == NEAR) {
                c.ball(p.onHead(e * 0.017, 0.002, 0.151 * k), 0.0095, 6, 4, plain(0x3A3230));
                eye(c, p, e, 0.061 * k, 0.026 * k, 0.044 * k, 0.0140);
            }
        }
    }

    private static void eye(Clay c, Gait.Pose p, int e, double x, double y, double z, double size) {
        c.ball(p.onHead(e * x, y, z), size, 7, 5, plain(0x2C2420));
        c.ball(p.onHead(e * (x + size * 0.72), y + size * 0.42, z + size * 0.40), size * 0.36, 5, 4, plain(0xFFFFFF));
    }

    /** Curled round once beside the ears, ridged, thinner to the tip. */
    private static void horns(Clay c, Gait.Pose p, int level) {
        int n = level == NEAR ? 14 : level == MID ? 7 : 4;
        for (int e = -1; e <= 1; e += 2) {
            V was = null;
            double thick = 0.034;
            for (int k = 0; k <= n; k++) {
                double t = k / (double) n, a = 1.2 - 5.2 * t, q = 0.088 - 0.034 * t;
                V at = p.onHead(e * (0.050 + 0.075 * t), 0.020 + q * Math.sin(a), -0.052 - q * Math.cos(a) + 0.02);
                double now = 0.034 * (1 - 0.82 * t) * (level == NEAR && k % 2 == 0 ? 1.10 : 1);
                if (was != null) {
                    c.limb(was, at, thick, now, level == NEAR ? 8 : 5, plain(k % 2 == 0 ? 0xD0C0A0 : 0xB8A684));
                }
                was = at;
                thick = now;
            }
        }
    }

    private static void pig(Clay c, Gait.Pose p, boolean spotted, int level) {
        int skin = 0xE2C6B8, snout = 0xD8AEA2, bristle = 0xB09A8A, patch = 0x5A4C46, mud = 0x8E745C, round = level == NEAR ? 9 : 6;
        Skin under = level > MID ? null : new Skin(level, 0.050);
        legs(c, under, p, 0.052, 0.062, 0.034, 0.026, skin, 0x5A4C44, level);
        double by = p.by;
        // Dark along the back, mud to the elbows; black patches on some.
        Clay.Paint hide = (ux, uy, uz, at, n) -> {
            int rgb = mix(skin, bristle, Math.max(0, uy - 0.72) * 2.4 * (0.75 + 0.25 * Math.sin(uz * 40)));
            if (spotted) {
                double a = Math.hypot(Math.hypot(ux - 0.75, uy - 0.55), uz - 0.25), b = Math.hypot(Math.hypot(ux + 0.70, uy - 0.60), uz + 0.45), d = Math.hypot(Math.hypot(ux - 0.3, uy - 0.8), uz + 0.75);
                double near = Math.min(a / 0.52, Math.min(b / 0.60, d / 0.38)) + 0.07 * Math.sin(ux * 17 + uz * 23);
                rgb = mix(patch, rgb, (near - 0.94) * 9);
            }
            return mix(rgb, mud, (0.24 - at.y) * 3.2);
        };
        Clay.Paint flesh = (ux, uy, uz, at, n) -> mix(skin, mud, (0.22 - at.y) * 3.0);
        if (under == null) {
            c.ball(p.w(V.of(0, by + 0.10, -0.03)), p.d(0.178, 0, 0), p.d(0, 0.172, 0), p.d(0, 0, 0.395 * p.stretch), 7, 5, hide);
            c.limb(p.w(p.neck), p.w(p.head), 0.130, 0.097, 7, flesh);
            c.ball(p.w(p.head), 0.097, 7, 5, flesh);
            c.limb(p.onHead(0, -0.010, 0.05), p.onHead(0, -0.030, 0.175), 0.061, 0.042, 6, flesh);
            return;
        }
        double l = p.stretch;
        under.ellipsoid(p.w(V.of(0, by + 0.095, -0.03)), p.d(0.176, 0, 0), p.d(0, 0.172, 0), p.d(0, 0, 0.395 * l));
        // A belly that hangs, hams, shoulders.
        under.ellipsoid(p.w(V.of(0, by + 0.045, -0.05)), p.d(0.150, 0, 0), p.d(0, 0.145, 0), p.d(0, 0, 0.240 * l));
        for (int e = -1; e <= 1; e += 2) {
            under.ellipsoid(p.w(V.of(e * 0.080, by + 0.05, 0.20 * l)), p.d(0.084, 0, 0), p.d(0, 0.135, -0.02), p.d(0, 0.02, 0.105));
            under.ellipsoid(p.w(V.of(e * 0.082, by + 0.07, -0.26 * l)), p.d(0.092, 0, 0), p.d(0, 0.145, 0.02), p.d(0, -0.02, 0.128));
        }
        under.capsule(p.w(p.neck.add(V.of(0, 0, -0.04))), p.w(p.head), 0.138, 0.096);
        under.capsule(p.onHead(0, -0.010, 0.05), p.onHead(0, -0.030, 0.178), 0.062, 0.041);
        for (int e = -1; e <= 1; e += 2) {
            // Jowls.
            under.sphere(p.onHead(e * 0.040, -0.045, 0.000), 0.058);
        }
        V[] line = {p.w(V.of(0, by + 0.095, -0.30 * l)), p.w(V.of(0, by + 0.09, -0.15 * l)), p.w(V.of(0, by + 0.085, 0.02 * l)), p.w(V.of(0, by + 0.09, 0.17 * l)), p.w(p.neck), p.w(p.head)};
        c.skin(under.laid(line, p.d(0, 1, 0), 0.26, 26, 24, true, true, null), (ux, uy, t, at, n) -> {
            double z = Math.min(1, t * 2.5 - 1), q = Math.sqrt(Math.max(0, 1 - z * z));
            return t > 0.82 ? flesh.at(ux, uy, t, at, n) : hide.at(ux * Math.max(0.5, q), uy, z, at, n);
        });
        c.skin(under.laid(new V[]{p.onHead(0, 0, 0), p.onHead(0, -0.012, 0.09), p.onHead(0, -0.029, 0.185)}, p.headAxis(0, 1, 0), 0.13, 8, 18, true, true, null), flesh);
        shanks(c, under, p, 0.095, 0.105, 0.022, flesh);
        for (int k = 0; k < 44 && level == NEAR; k++) {
            // Bristles stand along its back.
            V at = V.of(0.011 * (k % 3 - 1), by + 0.262 - 0.00014 * (k - 18) * (k - 18), 0.25 - 0.0136 * k);
            V root = under.onto(p.w(at), -0.004);
            c.limb(root, root.add(p.d(0.006 * (k % 3 - 1), 0.020 + 0.005 * (k % 2), -0.040)), 0.008, 0.002, 4, plain(spotted ? 0x8A766C : 0xD4B8A8));
        }
        c.limb(p.onHead(0, -0.052, -0.02), p.onHead(p.jawX, -0.050 - p.jawY, 0.110), 0.060, 0.030, round, flesh);
        c.ball(p.onHead(0, -0.030, 0.204), p.headAxis(0.045, 0, 0), p.headAxis(0, 0.041, 0), p.headAxis(0, 0, 0.018), level == NEAR ? 12 : 6, level == NEAR ? 7 : 4, plain(snout));
        for (int e = -1; e <= 1; e += 2) {
            double f = 0.03 * p.ear(e);
            // Ears that hang forward over the eyes.
            V root = p.onHead(e * 0.058, 0.074, -0.012), tip = p.onHead(e * 0.098, 0.098 + f, 0.085), half = root.lerp(tip, 0.5).add(p.headAxis(e * 0.018, 0.012, 0));
            c.limb(root, half, 0.030, 0.034, level == NEAR ? 8 : 5, plain(snout));
            c.limb(half, tip, 0.034, 0.008, level == NEAR ? 8 : 5, plain(snout));
            if (level == NEAR) {
                c.ball(p.onHead(e * 0.016, -0.028, 0.219), 0.0100, 6, 4, plain(0x5A3A34));
                eye(c, p, e, 0.070, 0.030, 0.062, 0.0125);
                c.limb(p.onHead(-0.030 * e, 0.010 + 0.002 * e, 0.140 + 0.016 * e), p.onHead(0.034 * e, 0.010, 0.140 + 0.016 * e), 0.008, 0.008, 5, plain(0xB88478));
            }
        }
        // A curl of a tail.
        V was = V.of(0, by + 0.17, -0.40 * p.stretch);
        int n = level == NEAR ? 9 : 3;
        for (int k = 1; k <= n; k++) {
            double t = k / (double) n, a = t * 7.5;
            V at = V.of(0.030 * Math.sin(a) + 0.05 * p.wag * t, by + 0.17 + 0.030 * (1 - Math.cos(a)), (-0.40 - 0.085 * t) * p.stretch);
            c.limb(p.w(was), p.w(at), 0.015 * (1.15 - 0.6 * t), 0.014 * (1.0 - 0.6 * t), level == NEAR ? 6 : 4, plain(skin));
            was = at;
        }
    }

    // ------------------------------------------------------------ deer

    private static void tuft(Clay c, Gait.Pose p, V at, V to, double thick, int rgb) {
        c.limb(p.w(at), p.w(to), thick, thick * 0.12, 5, plain(rgb));
    }

    /** The same, rooted in the skin wherever that has come to lie. */
    private static void tuft(Clay c, Skin skin, Gait.Pose p, V at, V to, double thick, int rgb) {
        V from = p.w(at), root = skin.onto(from, -0.35 * thick), end = skin.onto(root.add(p.w(to).sub(from)), 0.25 * thick);
        c.limb(root, end, thick, thick * 0.12, 5, plain(rgb));
    }

    /** Darker or lighter, by a factor. */
    private static int shade(int rgb, double k) {
        return mix(k < 1 ? 0 : 0xFFFFFF, rgb, k < 1 ? k : 2 - k);
    }

    /** @param open how wide its mouth is, 0..1 */
    private static void deer(Clay c, Gait.Pose p, int kind, double open, int level) {
        boolean stag = kind == STAG, fawn = kind == FAWN, near = level == NEAR;
        int hide = stag ? 0xB0947E : fawn ? 0xC6A48A : 0xBE9C84, pale = 0xE6DCCC, back = shade(hide, 0.62), leg = shade(hide, 0.84), nose = 0x3A322E;
        int round = near ? 9 : 6;
        Skin skin = level > MID ? null : new Skin(level, 0.040);
        legs(c, skin, p, 0.050, 0.070, 0.030, 0.021, leg, 0x3E342C, level);
        double by = p.by, s = p.stretch;
        // Dark along the back, pale beneath and behind; a fawn is dappled.
        Clay.Paint coat = (ux, uy, uz, at, n) -> {
            int rgb = mix(hide, back, (uy - 0.80) * 3.2);
            // No coat is of one colour.
            rgb = shade(rgb, 1 + 0.06 * Math.sin(uz * 19 + uy * 7) * Math.sin(ux * 13 - uz * 31));
            rgb = mix(rgb, pale, (-0.42 - uy) * 3.0);
            return mix(rgb, pale, (-0.88 - uz) * 12);
        };
        if (skin == null) {
            c.ball(p.w(V.of(0, by + 0.10, -0.05)), p.d(0.172, 0, 0), p.d(0, 0.190, 0), p.d(0, 0.015, 0.455 * s), 7, 5, coat, null);
        } else {
            // A deep chest and a belly drawn up, the blades of the shoulders, round quarters.
            skin.ellipsoid(p.w(V.of(0, by + 0.105, -0.05)), p.d(0.158, 0, 0), p.d(0, 0.168, 0), p.d(0, 0.015, 0.440 * s));
            skin.ellipsoid(p.w(V.of(0, by + 0.085, 0.17 * s)), p.d(0.150, 0, 0), p.d(0, 0.190, 0), p.d(0, 0, 0.190));
            for (int e = -1; e <= 1; e += 2) {
                skin.ellipsoid(p.w(V.of(e * 0.092, by + 0.07, 0.24 * s)), p.d(0.072, 0, 0), p.d(0, 0.172, -0.045), p.d(0, 0.03, 0.095));
                skin.ellipsoid(p.w(V.of(e * 0.082, by + 0.09, -0.31 * s)), p.d(0.084, 0, 0), p.d(0, 0.172, 0.02), p.d(0, -0.03, 0.135));
                skin.sphere(p.w(V.of(e * 0.045, by + 0.02, 0.33 * s)), 0.070);
            }
            skin.capsule(p.w(p.neck.add(V.of(0, -0.035, -0.06))), p.w(p.head.lerp(p.neck, 0.45)), stag ? 0.136 : 0.116, stag ? 0.086 : 0.068);
            skin.capsule(p.w(p.head.lerp(p.neck, 0.45)), p.w(p.head), stag ? 0.086 : 0.068, 0.058);
            skin.ellipsoid(p.onHead(0, 0.002, 0), p.headAxis(0.058, 0, 0), p.headAxis(0, 0.066, 0), p.headAxis(0, 0, 0.085));
            skin.capsule(p.onHead(0, 0.004, 0.04), p.onHead(0, -0.008, 0.122), 0.047, 0.028);
            V[] line = {p.w(V.of(0, by + 0.11, -0.36 * s)), p.w(V.of(0, by + 0.105, -0.20 * s)), p.w(V.of(0, by + 0.10, -0.02 * s)), p.w(V.of(0, by + 0.095, 0.15 * s)), p.w(p.neck.add(V.of(0, -0.045, -0.05))), p.w(p.neck.lerp(p.head, 0.5)), p.w(p.head)};
            c.skin(skin.laid(line, p.d(0, 1, 0), 0.28, 32, 24, true, true, null), (ux, uy, t, at, n) -> {
                int rgb = mix(hide, back, (uy - 0.78) * 3.2);
                // No coat is of one colour.
                rgb = shade(rgb, 1 + 0.06 * Math.sin(t * 33 + uy * 7) * Math.sin(ux * 13 - t * 52));
                if (t > 0.62) {
                    return mix(rgb, stag ? back : pale, (-uy - 0.35) * 1.6 * Math.min(1, (t - 0.62) * 8));
                }
                rgb = mix(rgb, leg, Math.max(0, -uy) * 0.5);
                rgb = mix(rgb, pale, (-0.62 - uy) * 3.5);
                return mix(rgb, pale, (0.055 - t) * 30 * (uy < 0.75 ? 1 : 0));
            });
            c.skin(skin.laid(new V[]{p.onHead(0, 0, 0), p.onHead(0, 0.003, 0.06), p.onHead(0, -0.006, 0.120)}, p.headAxis(0, 1, 0), 0.10, 8, 16, true, true, null), (ux, uy, t, at, n) -> mix(mix(hide, back, 0.45 * t * Math.max(0.2, uy)), pale, (-uy - 0.45) * 2));
            shanks(c, skin, p, 0.085, 0.110, 0.019, (ux, uy, t, at, n) -> mix(hide, leg, t * 3));
        }
        for (int e = -1; e <= 1 && level <= MID; e += 2) {
            // The pale patch under the tail.
            c.ball(p.w(V.of(e * 0.046, by + 0.115, -0.425 * s)), p.d(0.046, 0, 0), p.d(0, 0.105, -0.012), p.d(0, 0, 0.028), round, 6, plain(mix(pale, hide, 0.2)));
        }
        for (int k = 0; k < 34 && fawn && near; k++) {
            // Dappled, in rows along its sides.
            int e = k % 2 == 0 ? 1 : -1, row = k / 2 % 3;
            double high = 0.35 + 0.28 * row, along = -0.72 + 0.26 * (k / 6) + 0.08 * row, q = Math.sqrt(1 - along * along), x = e * Math.sqrt(1 - high * high) * q, y = high * q;
            c.ball(skin.onto(p.w(V.of(0.172 * x, by + 0.10 + 0.190 * y, -0.05 + 0.455 * along * s)), -0.006), 0.0155, 6, 4, plain(0xF4ECDC));
        }
        // The scut goes up white when it runs.
        V scut = V.of(0, by + 0.20, -0.47 * s);
        c.limb(p.w(scut), p.w(scut.add(V.of(0.03 * p.wag, -0.06 + 0.15 * p.stream, -0.04))), 0.046, 0.032, round, plain(p.stream > 0.5 ? 0xFFFFFF : mix(pale, hide, 0.35)));
        Clay.Paint throat = (ux, uy, uz, at, n) -> mix(hide, stag ? back : pale, (-n.y - 0.35) * 1.4);
        if (skin == null) {
            c.limb(p.w(p.neck.add(V.of(0, -0.03, -0.03))), p.w(p.head.lerp(p.neck, 0.08)), stag ? 0.124 : 0.108, stag ? 0.064 : 0.054, 5, throat);
        }
        if (stag && near) {
            // The rough mane under a stag's throat.
            for (int k = 0; k < 34; k++) {
                double u = 0.04 + 0.025 * k, x = 0.066 * Math.sin(k * 2.1);
                V at = p.neck.lerp(p.head, u);
                tuft(c, p, at.add(V.of(x, -0.050 + 0.03 * u, 0.030)), at.add(V.of(x * 1.35, -0.150 + 0.06 * u, 0.030)), 0.030, shade(hide, 0.58 + 0.10 * (k % 3)));
            }
        } else if (stag && level == MID) {
            c.limb(p.w(p.neck.add(V.of(0, -0.07, 0.03))), p.w(p.head.lerp(p.neck, 0.35).add(V.of(0, -0.05, 0))), 0.085, 0.060, 6, plain(back));
        }
        // A fine wedge of a head, pale at the chin, wet at the nose.
        Clay.Paint face = plain(hide);
        if (skin == null) {
            c.ball(p.w(p.head), p.headAxis(0.060, 0, 0), p.headAxis(0, 0.068, 0), p.headAxis(0, 0, 0.095), 6, 5, face);
            c.limb(p.onHead(0, 0.004, 0.04), p.onHead(0, -0.008, 0.120), 0.048, 0.030, 5, (ux, uy, uz, at, n) -> mix(hide, back, 0.25 + 0.3 * uz));
        }
        if (stag) {
            antlers(c, p, level);
        }
        if (level > MID) {
            return;
        }
        double drop = 0.07 * open;
        c.limb(p.onHead(0, -0.036, 0.0), p.onHead(p.jawX, -0.030 - p.jawY - drop, 0.105 - 0.01 * open), 0.032, 0.020, round, plain(pale));
        if (open > 0.1) {
            c.limb(p.onHead(0, -0.020 - 0.2 * drop, 0.040), p.onHead(0, -0.016 - 0.6 * drop, 0.095), 0.020, 0.014, 6, plain(0xA86860));
        }
        c.ball(p.onHead(0, 0, 0.140), 0.023, near ? 8 : 5, near ? 6 : 4, plain(nose));
        for (int e = -1; e <= 1; e += 2) {
            double f = p.ear(e);
            V root = p.onHead(e * 0.048, 0.058, -0.06), tip = p.onHead(e * (0.160 - 0.05 * f), 0.125, -0.09 + 0.10 * f), half = root.lerp(tip, 0.5).add(p.headAxis(0, 0.010, 0));
            c.limb(root, half, 0.018, 0.031, near ? 8 : 5, face);
            c.limb(half, tip, 0.031, 0.006, near ? 8 : 5, face);
            if (near) {
                c.limb(root.lerp(half, 0.7).add(p.headAxis(0, -0.004, 0.016)), root.lerp(tip, 0.86).add(p.headAxis(0, 0, 0.010)), 0.019, 0.005, 6, plain(pale));
                eye(c, p, e, 0.050, 0.024, 0.032, 0.0150);
            }
        }
    }

    /** Two beams with a brow tine, two more on the way, and a crown of three, white at the points. */
    private static void antlers(Clay c, Gait.Pose p, int level) {
        int round = level == NEAR ? 7 : level == MID ? 4 : 3;
        for (int e = -1; e <= 1; e += 2) {
            V base = V.of(e * 0.035, 0.07, -0.04), low = base.add(V.of(e * 0.060, 0.09, -0.055)), mid = base.add(V.of(e * 0.115, 0.20, -0.06)), high = mid.add(V.of(e * 0.045, 0.10, -0.005)), top = mid.add(V.of(e * 0.055, 0.19, 0.03));
            if (level > MID) {
                tine(c, p, base, mid, 0.022, 0.018, round, false);
                tine(c, p, mid, top, 0.018, 0.010, round, false);
                tine(c, p, low, low.add(V.of(0, 0.06, 0.13)), 0.014, 0.008, round, false);
                continue;
            }
            tine(c, p, base, low, 0.021, 0.019, round, false);
            tine(c, p, low, mid, 0.019, 0.017, round, false);
            tine(c, p, mid, high, 0.017, 0.014, round, false);
            tine(c, p, high, top, 0.014, 0.012, round, false);
            V brow = base.add(V.of(e * 0.012, 0.03, 0.01));
            bent(c, p, brow, V.of(e * 0.018, 0.015, 0.075), V.of(e * 0.022, 0.075, 0.140), 0.014, round);
            bent(c, p, low.lerp(mid, 0.25), V.of(e * 0.010, 0.020, 0.070), V.of(e * 0.012, 0.085, 0.125), 0.013, round);
            bent(c, p, mid, V.of(e * 0.018, 0.022, 0.062), V.of(e * 0.022, 0.090, 0.105), 0.013, round);
            bent(c, p, top, V.of(e * 0.040, 0.020, 0.010), V.of(e * 0.068, 0.075, 0.020), 0.012, round);
            bent(c, p, top, V.of(-e * 0.014, 0.038, 0.020), V.of(-e * 0.016, 0.095, 0.030), 0.012, round);
            bent(c, p, top, V.of(e * 0.012, 0.018, -0.044), V.of(e * 0.020, 0.068, -0.072), 0.012, round);
            if (level == NEAR) {
                c.ball(p.onHead(base.x, base.y, base.z), 0.029, 8, 5, plain(0xA89472));
            }
        }
    }

    private static void bent(Clay c, Gait.Pose p, V at, V half, V end, double thick, int round) {
        tine(c, p, at, at.add(half), thick, thick * 0.80, round, false);
        tine(c, p, at.add(half), at.add(end), thick * 0.80, thick * 0.30, round, true);
    }

    private static void tine(Clay c, Gait.Pose p, V a, V b, double ra, double rb, int round, boolean point) {
        c.limb(p.onHead(a.x, a.y, a.z), p.onHead(b.x, b.y, b.z), ra, rb, round, (ux, uy, uz, at, n) -> point && uz > 0.5 ? 0xF4ECD8 : 0xC4AE8A);
    }

    // --------------------------------------------------------- wolf and dog

    /** Legs that end in paws. @param low colour below the joint */
    private static void paws(Clay c, Skin skin, Gait.Pose p, double foreTop, double hindTop, double mid, double end, int rgb, int low, int level) {
        int round = level == NEAR ? 9 : level == MID ? 6 : 4;
        Clay.Paint sock = plain(low);
        for (int i = 0; i < 4; i++) {
            double top = i < 2 ? foreTop : hindTop;
            V hip = p.hip[i], joint = p.joint[i], foot = p.foot[i];
            if (level > MID) {
                c.limb(p.g(hip), p.g(foot), top, end * 1.3, round, (ux, uy, uz, at, n) -> uz > 0.5 ? low : rgb);
                continue;
            }
            bones(skin, p, i, top, mid, end, 0);
            if (level == MID) {
                c.limb(p.g(foot), p.g(foot.add(V.of(0, -0.004, 0.030))), end * 1.05, end * 0.8, 5, sock);
                continue;
            }
            for (int k = -1; k <= 1; k++) {
                V toe = foot.add(V.of(0.018 * k, -0.005, 0.034 - 0.006 * k * k));
                c.limb(p.g(foot.add(V.of(0.012 * k, 0, 0))), p.g(toe), 0.016, 0.0135, 6, sock);
                c.limb(p.g(toe.add(V.of(0, 0, 0.008))), p.g(toe.add(V.of(0, -0.007, 0.022))), 0.005, 0.0015, 4, plain(0x3A3430));
            }
        }
    }

    /** Hair that lies back along the sides of a body, lock over lock. */
    private static void shag(Clay c, Skin skin, Gait.Pose p, V mid, double wide, double high, double along, int n, double len, double thick, java.util.function.ToIntFunction<V> rgb) {
        for (int k = 0; k < n; k++) {
            V d = scattered(k, n);
            d = V.of(d.x, d.z, d.y);
            if (Math.abs(d.z) > 0.93) {
                continue;
            }
            V at = mid.add(V.of(d.x * wide * 0.90, d.y * high * 0.90, d.z * along * 0.95));
            double l = len * (0.8 + 0.4 * Math.abs(Math.sin(k * 7.7)));
            tuft(c, skin, p, at, at.add(V.of(d.x * 0.008, d.y * 0.010 - 0.35 * l * (1 - Math.abs(d.y)), -l)), thick, rgb.applyAsInt(d));
        }
    }

    private static void wolf(Clay c, Gait.Pose p, int level) {
        boolean near = level == NEAR;
        int pelt = 0xA8A29A, saddle = 0x67625E, pale = 0xDAD4C6, tan = 0xB4A48E, nose = 0x2A2624, round = near ? 9 : 6;
        double by = p.by, s = p.stretch;
        Skin skin = level > MID ? null : new Skin(level, 0.042);
        paws(c, skin, p, 0.050, 0.060, 0.031, 0.025, mix(pelt, tan, 0.5), mix(pale, tan, 0.5), level);
        java.util.function.ToIntFunction<V> fur = d -> shade(d.y > 0.55 ? saddle : d.y < -0.45 ? pale : mix(pelt, tan, 0.35 + 0.3 * Math.sin(d.z * 31 + d.x * 17)), 0.94 + 0.10 * Math.sin(d.z * 57 + d.x * 91));
        Clay.Paint coat = (ux, uy, uz, at, n) -> mix(mix(pelt, saddle, (uy - 0.35) * 2.4), pale, (-0.35 - uy) * 2.6);
        // Chest deep, loins narrow.
        V mid = V.of(0, by + 0.085, -0.02);
        if (skin == null) {
            c.ball(p.w(mid), p.d(0.158, 0, 0), p.d(0, 0.160, 0), p.d(0, 0, 0.42 * s), 7, 5, coat, null);
        } else {
            skin.ellipsoid(p.w(V.of(0, by + 0.100, -0.03)), p.d(0.132, 0, 0), p.d(0, 0.136, 0), p.d(0, 0, 0.400 * s));
            skin.ellipsoid(p.w(V.of(0, by + 0.070, 0.16 * s)), p.d(0.146, 0, 0), p.d(0, 0.172, 0), p.d(0, 0, 0.190));
            for (int e = -1; e <= 1; e += 2) {
                skin.ellipsoid(p.w(V.of(e * 0.092, by + 0.06, 0.21 * s)), p.d(0.070, 0, 0), p.d(0, 0.152, -0.030), p.d(0, 0.02, 0.092));
                skin.ellipsoid(p.w(V.of(e * 0.080, by + 0.07, -0.27 * s)), p.d(0.076, 0, 0), p.d(0, 0.148, 0.02), p.d(0, -0.03, 0.122));
            }
            skin.capsule(p.w(p.neck.add(V.of(0, -0.01, -0.07))), p.w(p.head), 0.134, 0.080);
            skin.sphere(p.w(p.head), 0.084);
            skin.capsule(p.onHead(0, 0.010, 0.03), p.onHead(0, 0.006, 0.150), 0.047, 0.025);
            V[] line = {p.w(V.of(0, by + 0.10, -0.31 * s)), p.w(V.of(0, by + 0.10, -0.16 * s)), p.w(V.of(0, by + 0.095, 0)), p.w(V.of(0, by + 0.085, 0.15 * s)), p.w(p.neck.add(V.of(0, -0.01, -0.02))), p.w(p.head)};
            c.skin(skin.laid(line, p.d(0, 1, 0), 0.25, 28, 22, true, true, null), (ux, uy, t, at, n) -> mix(mix(mix(pelt, tan, 0.25 * (1 - uy)), saddle, (uy - 0.35) * 2.4), pale, (-0.45 - uy) * 2.6));
            c.skin(skin.laid(new V[]{p.onHead(0, 0, 0), p.onHead(0, 0.006, 0.07), p.onHead(0, 0.006, 0.148)}, p.headAxis(0, 1, 0), 0.11, 8, 16, true, true, null), (ux, uy, t, at, n) -> mix(mix(mix(pelt, saddle, (uy - 0.5) * 0.9 * (1 - t)), tan, t * 0.9), pale, (-uy - 0.25) * 2));
            shanks(c, skin, p, 0.085, 0.100, 0, (ux, uy, t, at, n) -> mix(mix(pelt, tan, 0.5), mix(pale, tan, 0.5), (t - 0.42) * 8));
        }
        if (near) {
            shag(c, skin, p, mid, 0.160, 0.162, 0.40 * s, 190, 0.078, 0.021, fur);
        }
        // The ruff stands out round the neck, and hackles go down the back.
        V ruff = p.neck.lerp(p.head, 0.12);
        for (int k = 0; k < (near ? 44 : 0); k++) {
            double a = k * 2.399, u = (k % 5) * 0.028 - 0.03;
            V out = V.of(Math.cos(a), Math.sin(a), 0), at = ruff.add(out.mul(0.090)).add(V.of(0, 0, -u));
            tuft(c, skin, p, at, at.add(out.mul(0.034)).add(V.of(0, -0.010, -0.095)), 0.036, shade(out.y > 0.3 ? saddle : out.y < -0.3 ? pale : pelt, 0.92 + 0.05 * (k % 3)));
        }
        for (int k = 0; k < (near ? 20 : 0); k++) {
            V at = V.of(0.014 * (k % 3 - 1), by + 0.235 - 0.0018 * k, (0.19 - 0.029 * k) * s);
            tuft(c, skin, p, at, at.add(V.of(0, 0.008, -0.070)), 0.022, shade(saddle, 0.86));
        }
        // Tail low and bushy, swinging with the gait, straight out at a run.
        V root = V.of(0, by + 0.12, -0.38 * s), tip = root.add(V.of(0.08 * p.wag, -0.30 + 0.27 * p.stream, -0.24 - 0.14 * p.stream));
        V half = root.lerp(tip, 0.55);
        c.limb(p.g(Gait.grounded(p.rocked(root))), p.g(Gait.grounded(p.rocked(half))), 0.040, 0.056, round, plain(pelt));
        c.limb(p.g(Gait.grounded(p.rocked(half))), p.g(Gait.grounded(p.rocked(tip))), 0.056, 0.014, round, (ux, uy, uz, at, n) -> uz > 0.5 ? saddle : pelt);
        for (int k = 0; k < (near ? 22 : 0); k++) {
            double u = 0.10 + 0.037 * k, a = k * 2.4;
            V out = V.of(Math.cos(a), 0.8 * Math.sin(a), 0), at = root.lerp(tip, u).add(out.mul(0.024)), end = root.lerp(tip, Math.min(1.14, u + 0.25)).add(out.mul(0.060 * (1.1 - u)));
            c.limb(p.g(Gait.grounded(p.rocked(at))), p.g(Gait.grounded(p.rocked(end))), 0.030, 0.005, 5, plain(k > 15 ? 0x4E4A48 : shade(out.y > 0.2 ? saddle : pelt, 0.94 + 0.05 * (k % 3))));
        }
        if (skin == null) {
            c.limb(p.w(p.neck.add(V.of(0, -0.01, -0.06))), p.w(p.head), 0.128, 0.080, 5, (ux, uy, uz, at, n) -> mix(mix(pelt, saddle, (n.y - 0.3) * 1.4), pale, (-n.y - 0.2) * 1.6));
            c.ball(p.w(p.head), 0.086, 6, 5, plain(pelt));
            c.limb(p.onHead(0, 0.010, 0.03), p.onHead(0, 0.006, 0.150), 0.048, 0.026, 5, plain(mix(pelt, tan, 0.6)));
        }
        if (level > MID) {
            for (int e = -1; e <= 1; e += 2) {
                c.limb(p.onHead(e * 0.05, 0.06, -0.03), p.onHead(e * 0.07, 0.16, -0.04), 0.032, 0.006, 4, plain(saddle));
            }
            return;
        }
        c.limb(p.onHead(0, -0.026, 0.02), p.onHead(0, -0.020 - 0.085 * p.gape, 0.135 - 0.030 * p.gape), 0.036, 0.018, round, plain(pale));
        if (p.gape > 0.1) {
            c.limb(p.onHead(0, -0.012 - 0.020 * p.gape, 0.05), p.onHead(0, -0.012 - 0.062 * p.gape, 0.125), 0.020, 0.012, 6, plain(0xC07068));
        }
        c.ball(p.onHead(0, 0.012, 0.168), 0.0195, near ? 8 : 5, near ? 6 : 4, plain(nose));
        for (int e = -1; e <= 1; e += 2) {
            // Ears laid back at a run.
            double back = 0.05 * p.stream + 0.04 * p.ear(e);
            c.limb(p.onHead(e * 0.048, 0.060, -0.03), p.onHead(e * 0.068, 0.165 - back, -0.04 - back), 0.033, 0.005, near ? 7 : 5, plain(mix(pelt, saddle, 0.4)));
            if (!near) {
                continue;
            }
            c.limb(p.onHead(e * 0.053, 0.082, -0.008), p.onHead(e * 0.067, 0.142 - back, -0.022 - back), 0.016, 0.004, 6, plain(0x6A5A52));
            c.limb(p.onHead(e * 0.036, -0.010, 0.060), p.onHead(e * 0.020, -0.006, 0.150), 0.0065, 0.005, 4, plain(nose));
            c.limb(p.onHead(e * 0.021, -0.006, 0.130), p.onHead(e * 0.021, -0.028, 0.133), 0.0055, 0.0015, 4, plain(0xF8F4EC));
            for (int k = 0; k < 5; k++) {
                // Pale cheeks.
                V at = p.head.add(p.side, e * 0.062).add(p.crown, 0.004 - 0.016 * k).add(p.look, 0.014);
                tuft(c, p, at, at.add(p.side, e * 0.036).add(p.crown, -0.022).add(p.look, -0.066), 0.024, shade(pale, 1 - 0.05 * k));
            }
            c.ball(p.onHead(e * 0.045, 0.030, 0.064), 0.0135, 7, 5, plain(0xF0CC60));
            c.ball(p.onHead(e * 0.049, 0.031, 0.075), 0.0066, 6, 4, plain(nose));
            c.limb(p.onHead(e * 0.056, 0.049, 0.046), p.onHead(e * 0.030, 0.041, 0.078), 0.0095, 0.006, 5, plain(saddle));
        }
    }

    /** A shepherd's dog: long in the coat, a white chest, blaze and socks, half-pricked ears and a plume of a tail. */
    private static void dog(Clay c, Gait.Pose p, int rgb, int level) {
        boolean near = level == NEAR;
        int white = 0xF0EADC, dark = shade(rgb, 0.80), round = near ? 9 : 6;
        double by = p.by, s = p.stretch;
        Skin skin = level > MID ? null : new Skin(level, 0.038);
        paws(c, skin, p, 0.042, 0.054, 0.028, 0.021, rgb, white, level);
        V mid = V.of(0, by + 0.075, -0.02);
        if (skin == null) {
            c.ball(p.w(mid), p.d(0.124, 0, 0), p.d(0, 0.125, 0), p.d(0, 0, 0.325 * s), 7, 5, (ux, uy, uz, at, n) -> mix(uy > 0.5 ? dark : rgb, white, (uz - 0.72 - 0.3 * uy) * 6), null);
            c.ball(p.w(V.of(0, by + 0.065, 0.215 * s)), 0.100, 6, 4, plain(white));
            c.limb(p.w(p.neck.add(V.of(0, -0.01, -0.04))), p.w(p.head), 0.100, 0.066, 5, (ux, uy, uz, at, n) -> mix(rgb, white, (-n.y - 0.1) * 5));
            c.ball(p.w(p.head), 0.076, 6, 5, plain(rgb));
            c.limb(p.onHead(0, 0.0, 0.03), p.onHead(0, -0.004, 0.125), 0.046, 0.027, 5, plain(white));
        } else {
            skin.ellipsoid(p.w(V.of(0, by + 0.085, -0.02)), p.d(0.108, 0, 0), p.d(0, 0.110, 0), p.d(0, 0, 0.315 * s));
            skin.ellipsoid(p.w(V.of(0, by + 0.065, 0.13 * s)), p.d(0.112, 0, 0), p.d(0, 0.134, 0), p.d(0, 0, 0.145));
            for (int e = -1; e <= 1; e += 2) {
                skin.ellipsoid(p.w(V.of(e * 0.070, by + 0.05, 0.16 * s)), p.d(0.056, 0, 0), p.d(0, 0.118, -0.022), p.d(0, 0.015, 0.074));
                skin.ellipsoid(p.w(V.of(e * 0.064, by + 0.06, -0.20 * s)), p.d(0.062, 0, 0), p.d(0, 0.120, 0.015), p.d(0, -0.02, 0.096));
            }
            skin.capsule(p.w(p.neck.add(V.of(0, -0.01, -0.045))), p.w(p.head), 0.104, 0.066);
            skin.sphere(p.w(p.head), 0.075);
            skin.capsule(p.onHead(0, 0.0, 0.03), p.onHead(0, -0.004, 0.125), 0.045, 0.026);
            V[] line = {p.w(V.of(0, by + 0.085, -0.24 * s)), p.w(V.of(0, by + 0.085, -0.12 * s)), p.w(V.of(0, by + 0.08, 0)), p.w(V.of(0, by + 0.075, 0.12 * s)), p.w(p.neck.add(V.of(0, -0.01, -0.01))), p.w(p.head)};
            // The white bib runs up under the throat.
            c.skin(skin.laid(line, p.d(0, 1, 0), 0.20, 26, 20, true, true, null), (ux, uy, t, at, n) -> mix(mix(rgb, dark, (uy - 0.35) * 3), white, t < 0.52 || t > 0.97 ? 0 : (0.12 - uy) * 6 * Math.min(1, (t - 0.52) * 12)));
            c.skin(skin.laid(new V[]{p.onHead(0, 0, 0), p.onHead(0, 0.001, 0.06), p.onHead(0, -0.003, 0.124)}, p.headAxis(0, 1, 0), 0.10, 8, 16, true, true, null), (ux, uy, t, at, n) -> mix(rgb, white, Math.max((t - 0.42) * 8, Math.max((-uy - 0.3) * 5, (uy - 0.93) * 40))));
            shanks(c, skin, p, 0.070, 0.085, 0, (ux, uy, t, at, n) -> mix(rgb, white, (t - 0.46) * 9));
        }
        if (near) {
            shag(c, skin, p, mid, 0.126, 0.126, 0.31 * s, 150, 0.060, 0.019, d -> d.z > 0.72 && d.y < 0.3 ? white : shade(d.y > 0.5 ? dark : rgb, 0.96 + 0.07 * Math.sin(d.z * 57 + d.x * 91)));
            for (int k = 0; k < 11; k++) {
                for (int e = -1; e <= 1; e += 2) {
                    // Feathering under the belly.
                    V at = V.of(e * 0.080, by + 0.005, (0.16 - 0.040 * k) * s);
                    tuft(c, p, at, at.add(V.of(e * 0.010, -0.070 + 0.003 * k, -0.030)), 0.022, shade(rgb, k % 2 == 0 ? 0.84 : 1.04));
                }
            }
        }
        V ruff = p.neck.lerp(p.head, 0.10);
        for (int k = 0; k < (near ? 32 : 0); k++) {
            double a = k * 2.399;
            V out = V.of(Math.cos(a), Math.sin(a), 0), at = ruff.add(out.mul(0.068)).add(V.of(0, 0, 0.01 - 0.022 * (k % 4)));
            tuft(c, skin, p, at, at.add(out.mul(0.022)).add(V.of(0, -0.020, -0.060)), 0.029, out.y < 0.1 ? shade(white, 0.94 + 0.03 * (k % 3)) : shade(rgb, 0.90 + 0.07 * (k % 3)));
        }
        // The tail up and waving, or streaming out behind.
        V root = V.of(0, by + 0.12, -0.30 * s), bend = root.add(V.of(0.07 * p.wag, 0.05 - 0.05 * p.stream, -0.13)), tip = root.add(V.of(0.17 * p.wag, 0.17 - 0.16 * p.stream, -0.19 - 0.08 * p.stream));
        c.limb(p.w(root), p.w(bend), 0.033, 0.044, round, plain(rgb));
        c.limb(p.w(bend), p.w(tip), 0.042, 0.014, round, plain(white));
        for (int k = 0; k < (near ? 12 : 0); k++) {
            V at = root.lerp(bend, 0.2 + 0.07 * k), end = bend.lerp(tip, 0.085 * k);
            tuft(c, p, at, end.add(V.of(0.016 * (k % 3 - 1), -0.060 + 0.030 * p.stream, -0.020)), 0.026, k > 6 ? white : shade(rgb, 0.9 + 0.08 * (k % 3)));
        }
        for (int e = -1; e <= 1; e += 2) {
            double back = 0.03 * p.stream + 0.03 * p.ear(e);
            V prick = p.onHead(e * 0.065, 0.115 - back, -0.025 - back);
            c.limb(p.onHead(e * 0.045, 0.050, -0.02), prick, 0.028, 0.015, near ? 7 : 4, plain(dark));
            if (level > MID) {
                continue;
            }
            // Folded over at the tip.
            c.limb(prick, p.onHead(e * 0.076, 0.088 - back, 0.022 - back), 0.015, 0.006, near ? 7 : 4, plain(dark));
            if (near) {
                eye(c, p, e, 0.043, 0.030, 0.056, 0.0130);
                c.limb(p.onHead(e * 0.036, -0.016, 0.050), p.onHead(e * 0.018, -0.014, 0.126), 0.005, 0.004, 4, plain(0x3A3230));
            }
        }
        if (level > MID) {
            return;
        }
        c.limb(p.onHead(0, -0.026, 0.03), p.onHead(0, -0.026, 0.108), 0.028, 0.016, round, plain(white));
        c.limb(p.onHead(0, 0.070, 0.0), p.onHead(0, 0.040, 0.055), 0.014, 0.016, round, plain(white));
        c.ball(p.onHead(0, 0.006, 0.146), 0.0185, near ? 8 : 5, near ? 6 : 4, plain(0x2C2826));
        if (near) {
            // A bit of red tongue.
            c.limb(p.onHead(0.006, -0.036, 0.100), p.onHead(0.010, -0.060, 0.120), 0.0115, 0.0095, 6, plain(0xD88078));
        }
    }
}
