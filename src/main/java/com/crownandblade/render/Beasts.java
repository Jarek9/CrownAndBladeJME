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
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.scene.VertexBuffer;
import com.jme3.shader.VarType;
import com.jme3.util.BufferUtils;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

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
    private final Material hide, hull;
    private final Flipbook book = new Flipbook();
    /** Plainer ones made at once since the last picture while the fine ones are in the making, and how many may be. */
    private int made;
    private static final int AT_ONCE = 5;
    private final List<Slot> pool = new ArrayList<>();
    private int used, last, level = MID;

    private static final Mesh NOTHING = new Clay().mesh();

    /** One thing shown, and what is peculiar to it. */
    private static final class Slot {
        Geometry body, rim;
        final Vector3f dye = new Vector3f();
        final MatParamOverride livery = new MatParamOverride(VarType.Vector3, "Livery", dye),
                there = new MatParamOverride(VarType.Float, "Fade", 1f),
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
        shades = BridgeMesh.unpicked("beast-shades", dark);
        shades.setQueueBucket(RenderQueue.Bucket.Transparent);
        shades.setCullHint(Spatial.CullHint.Always);
        node.attachChild(shades);
        this.dark = dark;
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
        shaded = 0;
        book.collect();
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
            shade(x, y, z, 0.16f * size, 0.62f * size, 0.58f * size, there);
        }
    }

    /** A stag in the rut. @param t how far through its roar, 0..1 */
    void roar(float t, float x, float z, float turned, int facing, float size) {
        int f = Math.max(0, Math.min(ROAR_FRAMES - 1, (int) (t * ROAR_FRAMES)));
        float y = map.elevationAt(x, z);
        place(moment(STAG, ROAR, f, ROAR_FRAMES), x, y, z, turned < 0f ? facing & 7 : turned, size, 0f, true, null, 1f);
        shade(x, y, z, 0.16f * size, 0.62f * size, 0.58f * size, 1f);
    }

    /** A horse or a mule; what it wears is in its lord's colours. */
    void horse(int kind, Anim anim, float ticks, float x, float y, float z, float turned, int facing, float size, ColorRGBA whose, float roll, float there) {
        place(beast(kind, anim, ticks), x, y, z, turned < 0f ? facing & 7 : turned, size, roll, roll == 0f, whose, there);
        if (roll == 0f) {
            shade(x, y, z, 0.24f * size, 0.72f * size, 0.60f * size, there);
        }
    }

    /** A lord in the saddle. @param a as for {@link #person} */
    void rider(int coat, Animals.Ride ride, float ticks, float x, float y, float z, float turned, int facing, float size, ColorRGBA whose, float a) {
        int f = Math.floorMod((int) Math.floor(ticks * ride.frames / ride.cycle), ride.frames);
        place(moment(RIDER + coat, ride.ordinal(), f, ride.frames), x, y, z, turned < 0f ? facing & 7 : turned, size, 0f, true, whose, a);
        shade(x, y, z, 0.50f * size, 0.95f * size, 0.58f * size, 1f);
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
            shade(x, y, z, 0.10f * k, 0.62f * k, 0.62f * k, Math.min(1f, a) * 0.8f);
        } else {
            shade(x, y, z, 0.40f * k, 0.60f * k, 0.25f * k, Math.min(1f, a));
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
            g.updateModelBound();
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
            s.there.setValue(a);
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
        layShades();
    }

    // ------------------------------------------------------------- the shadows

    /** Corners round the edge of one, and the one in its middle. */
    private static final int EDGE = 10, EACH = EDGE + 1;
    private static final float[] COS = new float[EDGE], SIN = new float[EDGE];
    /** The way shadows fall. */
    private static final float SX, SZ;

    static {
        for (int i = 0; i < EDGE; i++) {
            COS[i] = (float) Math.cos(i * 2 * Math.PI / EDGE);
            SIN[i] = (float) Math.sin(i * 2 * Math.PI / EDGE);
        }
        double len = Math.hypot(View.SUN.x, View.SUN.z);
        SX = (float) (-View.SUN.x / len);
        SZ = (float) (-View.SUN.z / len);
    }

    private final Geometry shades;
    private final Material dark;
    private float[] spots = new float[64 * 7];
    private int shaded, room;
    private FloatBuffer places;

    /** What lies under one: {@code out} the way the sun throws it, so long and so wide. */
    private void shade(float x, float y, float z, float out, float len, float wide, float much) {
        if ((shaded + 1) * 7 > spots.length) {
            spots = java.util.Arrays.copyOf(spots, spots.length * 2);
        }
        int o = shaded++ * 7;
        spots[o] = x + SX * out;
        spots[o + 1] = y;
        spots[o + 2] = z + SZ * out;
        spots[o + 3] = len;
        spots[o + 4] = wide * (0.35f + 0.65f * much);
        spots[o + 5] = x;
        spots[o + 6] = z;
    }

    private void layShades() {
        if (shaded == 0) {
            shades.setCullHint(Spatial.CullHint.Always);
            return;
        }
        if (shaded > room) {
            room = Math.max(64, shaded * 3 / 2);
            int n = room * EACH;
            FloatBuffer ways = BufferUtils.createFloatBuffer(n * 3), what = BufferUtils.createFloatBuffer(n * 4), hue = BufferUtils.createFloatBuffer(n * 4);
            IntBuffer idx = BufferUtils.createIntBuffer(room * EDGE * 3);
            for (int i = 0; i < room; i++) {
                for (int k = 0; k < EACH; k++) {
                    ways.put(0f).put(1f).put(0f);
                    what.put(0f).put(k == 0 ? -0.33f : 1f).put(Carpentry.SHADOW).put(0f);
                    hue.put(0f).put(0f).put(0f).put(0.50f);
                }
                for (int k = 0; k < EDGE; k++) {
                    idx.put(i * EACH).put(i * EACH + 1 + k).put(i * EACH + 1 + (k + 1) % EDGE);
                }
            }
            places = BufferUtils.createFloatBuffer(n * 3);
            Mesh m = new Mesh();
            VertexBuffer at = new VertexBuffer(VertexBuffer.Type.Position);
            at.setupData(VertexBuffer.Usage.Stream, 3, VertexBuffer.Format.Float, places);
            m.setBuffer(at);
            m.setBuffer(VertexBuffer.Type.Normal, 3, (FloatBuffer) ways.flip());
            m.setBuffer(VertexBuffer.Type.TexCoord, 4, (FloatBuffer) what.flip());
            m.setBuffer(VertexBuffer.Type.Color, 4, (FloatBuffer) hue.flip());
            m.setBuffer(VertexBuffer.Type.Index, 3, (IntBuffer) idx.flip());
            m.updateCounts();
            shades.setMesh(m);
        }
        places.clear();
        for (int i = 0; i < shaded; i++) {
            int o = i * 7;
            float cx = spots[o], y = spots[o + 1] + 0.07f, cz = spots[o + 2], len = spots[o + 3], wide = spots[o + 4], x = spots[o + 5], z = spots[o + 6];
            // As steep as the ground is there.
            float ex = (map.elevationAt(x + 0.5f, z) - map.elevationAt(x - 0.5f, z)), ez = (map.elevationAt(x, z + 0.5f) - map.elevationAt(x, z - 0.5f));
            places.put(cx).put(y + ex * (cx - x) + ez * (cz - z)).put(cz);
            for (int k = 0; k < EDGE; k++) {
                float px = cx + SX * COS[k] * len - SZ * SIN[k] * wide, pz = cz + SZ * COS[k] * len + SX * SIN[k] * wide;
                places.put(px).put(y + ex * (px - x) + ez * (pz - z)).put(pz);
            }
        }
        for (int i = shaded * EACH * 3; i < room * EACH * 3; i++) {
            places.put(0f);
        }
        places.flip();
        shades.getMesh().getBuffer(VertexBuffer.Type.Position).updateData(places);
        // It is all over the place: not worth asking whether it is in view.
        shades.setCullHint(Spatial.CullHint.Never);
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

    private static void legs(Clay c, Gait.Pose p, double foreTop, double hindTop, double mid, double low, int rgb, int hoof, int level) {
        int round = level == NEAR ? 9 : level == MID ? 6 : 4;
        Clay.Paint coat = plain(rgb), horn = plain(hoof);
        for (int i = 0; i < 4; i++) {
            double top = i < 2 ? foreTop : hindTop;
            V hip = p.hip[i], joint = p.joint[i], foot = p.foot[i];
            if (level > MID) {
                c.limb(p.g(hip), p.g(foot), top, low * 1.3, round, coat);
                continue;
            }
            c.limb(p.g(hip), p.g(joint), top, mid, round, coat);
            c.limb(p.g(joint), p.g(foot.add(V.of(0, low * 0.7, 0))), mid * 0.95, low, round, coat);
            if (level == NEAR) {
                c.limb(p.g(hip.lerp(joint, 0.12).add(V.of(0, 0, i < 2 ? 0.012 : -0.020))), p.g(hip.lerp(joint, 0.62)), top * 1.10, mid * 1.02, round, coat);
                c.ball(p.g(joint), mid * 1.12, round, 5, coat);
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

    private static void sheep(Clay c, Gait.Pose p, int kind, int level) {
        boolean lamb = kind == LAMB, brown = kind == BROWN;
        int wool = brown ? 0xA88E78 : lamb ? 0xFAF6EC : 0xF0E8D8, deep = brown ? 0x6E5A4A : lamb ? 0xD8D0C0 : 0xB8AC98, face = brown ? 0x6A5648 : lamb ? 0x8A7C72 : 0x645A52, leg = brown ? 0x5E4E42 : lamb ? 0x7E7268 : 0x585048, hoof = 0x4A423C, ear = brown ? 0x7A6656 : 0x74685E;
        double fluff = lamb ? 0.84 : 1;
        legs(c, p, 0.042, 0.046, 0.030, 0.022, leg, hoof, level);
        int round = level == NEAR ? 9 : 6;
        Clay.Paint fleece = plain(wool);
        for (int i = 0; i < 4 && level <= MID; i++) {
            // Wool to the knees.
            c.limb(p.g(p.hip[i]), p.g(p.hip[i].lerp(p.joint[i], 0.62)), 0.078 * fluff, (lamb ? 0.036 : 0.055), round, fleece);
        }
        V mid = V.of(0, p.by + 0.145, -0.12);
        // One fleece over all of it: broad behind, and rising a little over the shoulders.
        c.ball(p.w(mid), p.d(0.262 * fluff, 0, 0), p.d(0, 0.245 * fluff, 0), p.d(0, 0.015, 0.415 * p.stretch * (lamb ? 0.94 : 1)), level == NEAR ? 30 : level == MID ? 14 : 8, level == NEAR ? 20 : level == MID ? 9 : 5,
                (ux, uy, uz, at, n) -> level > MID ? wool : mix(deep, wool, 0.30 + 0.75 * lock(ux, uy, uz)), level > MID ? null : (ux, uy, uz) -> 0.93 + 0.085 * lock(ux, uy, uz) + 0.05 * Math.max(0, uy) * (1 - uz * uz));
        V dock = V.of(0, p.by + 0.17, -0.47 * p.stretch);
        c.limb(p.w(dock), p.w(dock.add(V.of(0.04 * p.wag, -0.14, -0.03 - 0.05 * p.stream))), 0.05 * fluff, 0.034, round, fleece);
        // The neck, woolly to behind the ears.
        c.limb(p.w(p.neck), p.w(p.head.lerp(p.neck, 0.32)), 0.125 * fluff, 0.088 * fluff, level == NEAR ? 14 : 7, fleece);
        for (int k = 0; k < 14 && level == NEAR; k++) {
            double a = k * 2.4, u = k / 14.0;
            V at = p.neck.lerp(p.head, 0.74 * u);
            c.ball(p.w(at.add(V.of(Math.cos(a) * (0.100 - 0.03 * u) * fluff, Math.sin(a) * (0.095 - 0.03 * u) * fluff, 0))), 0.040 * fluff, 7, 5, plain(mix(deep, wool, 0.80 + 0.2 * Math.sin(k * 3.3))));
        }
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
        legs(c, p, 0.052, 0.062, 0.034, 0.026, skin, 0x5A4C44, level);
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
        c.ball(p.w(V.of(0, by + 0.10, -0.03)), p.d(0.178, 0, 0), p.d(0, 0.172, 0), p.d(0, 0, 0.395 * p.stretch), level == NEAR ? 22 : level == MID ? 12 : 7, level == NEAR ? 16 : level == MID ? 8 : 5, hide);
        Clay.Paint flesh = (ux, uy, uz, at, n) -> mix(skin, mud, (0.22 - at.y) * 3.0);
        for (int e = -1; e <= 1 && level <= MID; e += 2) {
            c.ball(p.w(V.of(e * 0.080, by + 0.05, 0.20)), p.d(0.082, 0, 0), p.d(0, 0.130, -0.02), p.d(0, 0.02, 0.100), round + 1, 7, flesh);
            c.ball(p.w(V.of(e * 0.078, by + 0.06, -0.26)), p.d(0.090, 0, 0), p.d(0, 0.142, 0.02), p.d(0, -0.02, 0.122), round + 1, 7, flesh);
        }
        for (int k = 0; k < 44 && level == NEAR; k++) {
            // Bristles stand along its back.
            V at = V.of(0.011 * (k % 3 - 1), by + 0.262 - 0.00014 * (k - 18) * (k - 18), 0.25 - 0.0136 * k);
            c.limb(p.w(at), p.w(at.add(V.of(0.006 * (k % 3 - 1), 0.026 + 0.006 * (k % 2), -0.040))), 0.013, 0.003, 4, plain(spotted ? 0x6A5A52 : 0xA48E80));
        }
        c.limb(p.w(p.neck), p.w(p.head), 0.130, 0.097, level == NEAR ? 14 : 7, flesh);
        c.ball(p.w(p.head), 0.097, level == NEAR ? 14 : 7, level == NEAR ? 9 : 5, flesh);
        c.limb(p.onHead(0, -0.010, 0.05), p.onHead(0, -0.030, 0.175), 0.061, 0.042, level == NEAR ? 12 : 6, flesh);
        if (level > MID) {
            return;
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

    /** Darker or lighter, by a factor. */
    private static int shade(int rgb, double k) {
        return mix(k < 1 ? 0 : 0xFFFFFF, rgb, k < 1 ? k : 2 - k);
    }

    /** @param open how wide its mouth is, 0..1 */
    private static void deer(Clay c, Gait.Pose p, int kind, double open, int level) {
        boolean stag = kind == STAG, fawn = kind == FAWN, near = level == NEAR;
        int hide = stag ? 0xB0947E : fawn ? 0xC6A48A : 0xBE9C84, pale = 0xE6DCCC, back = shade(hide, 0.62), leg = shade(hide, 0.84), nose = 0x3A322E;
        int round = near ? 9 : 6;
        legs(c, p, 0.050, 0.070, 0.030, 0.021, leg, 0x3E342C, level);
        double by = p.by, s = p.stretch;
        // Dark along the back, pale beneath and behind; a fawn is dappled.
        Clay.Paint coat = (ux, uy, uz, at, n) -> {
            int rgb = mix(hide, back, (uy - 0.80) * 3.2);
            // No coat is of one colour.
            rgb = shade(rgb, 1 + 0.06 * Math.sin(uz * 19 + uy * 7) * Math.sin(ux * 13 - uz * 31));
            rgb = mix(rgb, pale, (-0.42 - uy) * 3.0);
            return mix(rgb, pale, (-0.88 - uz) * 12);
        };
        c.ball(p.w(V.of(0, by + 0.10, -0.05)), p.d(0.172, 0, 0), p.d(0, 0.190, 0), p.d(0, 0.015, 0.455 * s), near ? 26 : level == MID ? 12 : 7, near ? 26 : level == MID ? 9 : 5, coat,
                level > MID ? null : (ux, uy, uz) -> 1 + 0.07 * uz * Math.abs(uz) - 0.10 * Math.max(0, -uy) * Math.exp(-(uz + 0.35) * (uz + 0.35) * 9));
        Clay.Paint flank = (ux, uy, uz, at, n) -> mix(hide, leg, -uy * 0.8);
        for (int e = -1; e <= 1 && level <= MID; e += 2) {
            c.ball(p.w(V.of(e * 0.090, by + 0.06, 0.27 * s)), p.d(0.072, 0, 0), p.d(0, 0.170, -0.03), p.d(0, 0.02, 0.100), round + 2, 8, flank);
            c.ball(p.w(V.of(e * 0.085, by + 0.07, -0.30 * s)), p.d(0.080, 0, 0), p.d(0, 0.175, 0.02), p.d(0, -0.03, 0.130), round + 2, 8, flank);
            // The pale patch under the tail.
            c.ball(p.w(V.of(e * 0.050, by + 0.105, -0.412 * s)), p.d(0.050, 0, 0), p.d(0, 0.115, -0.012), p.d(0, 0, 0.034), round, 6, plain(mix(pale, hide, 0.2)));
        }
        for (int k = 0; k < 34 && fawn && near; k++) {
            // Dappled, in rows along its sides.
            int e = k % 2 == 0 ? 1 : -1, row = k / 2 % 3;
            double high = 0.35 + 0.28 * row, along = -0.72 + 0.26 * (k / 6) + 0.08 * row, q = Math.sqrt(1 - along * along), x = e * Math.sqrt(1 - high * high) * q, y = high * q;
            c.ball(p.w(V.of(0.172 * x, by + 0.10 + 0.190 * y, -0.05 + 0.455 * along * s)), 0.0155, 6, 4, plain(0xF4ECDC));
        }
        // The scut goes up white when it runs.
        V scut = V.of(0, by + 0.20, -0.47 * s);
        c.limb(p.w(scut), p.w(scut.add(V.of(0.03 * p.wag, -0.06 + 0.15 * p.stream, -0.04))), 0.046, 0.032, round, plain(p.stream > 0.5 ? 0xFFFFFF : mix(pale, hide, 0.35)));
        Clay.Paint throat = (ux, uy, uz, at, n) -> mix(hide, stag ? back : pale, (-n.y - 0.35) * 1.4);
        c.limb(p.w(p.neck.add(V.of(0, -0.03, -0.03))), p.w(p.head.lerp(p.neck, 0.08)), stag ? 0.124 : 0.108, stag ? 0.064 : 0.054, near ? 14 : level == MID ? 7 : 5, throat);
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
        c.ball(p.w(p.head), p.headAxis(0.060, 0, 0), p.headAxis(0, 0.068, 0), p.headAxis(0, 0, 0.095), near ? 12 : 6, near ? 9 : 5, face);
        c.limb(p.onHead(0, 0.004, 0.04), p.onHead(0, -0.008, 0.120), 0.048, 0.030, near ? 12 : 5, (ux, uy, uz, at, n) -> mix(hide, back, 0.25 + 0.3 * uz));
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
    private static void paws(Clay c, Gait.Pose p, double foreTop, double hindTop, double mid, double end, int rgb, int low, int level) {
        int round = level == NEAR ? 9 : level == MID ? 6 : 4;
        Clay.Paint coat = plain(rgb), sock = plain(low);
        for (int i = 0; i < 4; i++) {
            double top = i < 2 ? foreTop : hindTop;
            V hip = p.hip[i], joint = p.joint[i], foot = p.foot[i];
            if (level > MID) {
                c.limb(p.g(hip), p.g(foot), top, end * 1.3, round, (ux, uy, uz, at, n) -> uz > 0.5 ? low : rgb);
                continue;
            }
            c.limb(p.g(hip), p.g(hip.lerp(joint, 0.6)), top * 1.16, mid * 1.16, round, coat);
            c.limb(p.g(hip.lerp(joint, 0.5)), p.g(joint), mid * 1.25, mid, round, coat);
            c.limb(p.g(joint), p.g(foot), mid * 0.95, end, round, sock);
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
    private static void shag(Clay c, Gait.Pose p, V mid, double wide, double high, double along, int n, double len, double thick, java.util.function.ToIntFunction<V> rgb) {
        for (int k = 0; k < n; k++) {
            V d = scattered(k, n);
            d = V.of(d.x, d.z, d.y);
            if (Math.abs(d.z) > 0.93) {
                continue;
            }
            V at = mid.add(V.of(d.x * wide * 0.90, d.y * high * 0.90, d.z * along * 0.95));
            double l = len * (0.8 + 0.4 * Math.abs(Math.sin(k * 7.7)));
            tuft(c, p, at, at.add(V.of(d.x * 0.008, d.y * 0.010 - 0.35 * l * (1 - Math.abs(d.y)), -l)), thick, rgb.applyAsInt(d));
        }
    }

    private static void wolf(Clay c, Gait.Pose p, int level) {
        boolean near = level == NEAR;
        int pelt = 0xA8A29A, saddle = 0x67625E, pale = 0xDAD4C6, tan = 0xB4A48E, nose = 0x2A2624, round = near ? 9 : 6;
        double by = p.by, s = p.stretch;
        paws(c, p, 0.050, 0.060, 0.031, 0.025, mix(pelt, tan, 0.5), mix(pale, tan, 0.5), level);
        java.util.function.ToIntFunction<V> fur = d -> shade(d.y > 0.55 ? saddle : d.y < -0.45 ? pale : mix(pelt, tan, 0.35 + 0.3 * Math.sin(d.z * 31 + d.x * 17)), 0.94 + 0.10 * Math.sin(d.z * 57 + d.x * 91));
        Clay.Paint coat = (ux, uy, uz, at, n) -> mix(mix(pelt, saddle, (uy - 0.35) * 2.4), pale, (-0.35 - uy) * 2.6);
        // Chest deep, loins narrow.
        V mid = V.of(0, by + 0.085, -0.02);
        c.ball(p.w(mid), p.d(0.158, 0, 0), p.d(0, 0.160, 0), p.d(0, 0, 0.42 * s), near ? 20 : level == MID ? 12 : 7, near ? 18 : level == MID ? 9 : 5, coat, level > MID ? null : (ux, uy, uz) -> 1 + 0.14 * uz * Math.abs(uz) * (1 - uz * uz * 0.5) - 0.10 * Math.max(0, -uy) * Math.max(0, 0.5 - uz));
        if (near) {
            shag(c, p, mid, 0.160, 0.162, 0.40 * s, 110, 0.085, 0.027, fur);
        }
        Clay.Paint thigh = (ux, uy, uz, at, n) -> mix(pelt, tan, 0.5 - 0.4 * uy);
        for (int e = -1; e <= 1 && level <= MID; e += 2) {
            c.ball(p.w(V.of(e * 0.092, by + 0.05, 0.22 * s)), p.d(0.070, 0, 0), p.d(0, 0.150, -0.02), p.d(0, 0.02, 0.095), round + 1, 7, thigh);
            c.ball(p.w(V.of(e * 0.085, by + 0.06, -0.27 * s)), p.d(0.075, 0, 0), p.d(0, 0.150, 0.02), p.d(0, -0.03, 0.125), round + 1, 7, thigh);
        }
        // The ruff stands out round the neck, and hackles go down the back.
        V ruff = p.neck.lerp(p.head, 0.12);
        for (int k = 0; k < (near ? 44 : 0); k++) {
            double a = k * 2.399, u = (k % 5) * 0.028 - 0.03;
            V out = V.of(Math.cos(a), Math.sin(a), 0), at = ruff.add(out.mul(0.090)).add(V.of(0, 0, -u));
            tuft(c, p, at, at.add(out.mul(0.034)).add(V.of(0, -0.010, -0.095)), 0.036, shade(out.y > 0.3 ? saddle : out.y < -0.3 ? pale : pelt, 0.92 + 0.05 * (k % 3)));
        }
        for (int k = 0; k < (near ? 20 : 0); k++) {
            V at = V.of(0.014 * (k % 3 - 1), by + 0.235 - 0.0018 * k, (0.19 - 0.029 * k) * s);
            tuft(c, p, at, at.add(V.of(0, 0.008, -0.070)), 0.022, shade(saddle, 0.86));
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
        c.limb(p.w(p.neck.add(V.of(0, -0.01, -0.06))), p.w(p.head), 0.128, 0.080, near ? 14 : level == MID ? 7 : 5, (ux, uy, uz, at, n) -> mix(mix(pelt, saddle, (n.y - 0.3) * 1.4), pale, (-n.y - 0.2) * 1.6));
        c.ball(p.w(p.head), 0.086, near ? 14 : 6, near ? 9 : 5, plain(pelt));
        c.limb(p.onHead(0, 0.010, 0.03), p.onHead(0, 0.006, 0.150), 0.048, 0.026, near ? 11 : 5, plain(mix(pelt, tan, 0.6)));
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
        paws(c, p, 0.042, 0.054, 0.028, 0.021, rgb, white, level);
        V mid = V.of(0, by + 0.075, -0.02);
        c.ball(p.w(mid), p.d(0.124, 0, 0), p.d(0, 0.125, 0), p.d(0, 0, 0.325 * s), near ? 18 : level == MID ? 11 : 7, near ? 14 : level == MID ? 8 : 5, (ux, uy, uz, at, n) -> mix(uy > 0.5 ? dark : rgb, white, (uz - 0.72 - 0.3 * uy) * 6), level > MID ? null : (ux, uy, uz) -> 1 + 0.10 * uz * Math.abs(uz));
        if (near) {
            shag(c, p, mid, 0.126, 0.126, 0.31 * s, 84, 0.064, 0.025, d -> d.z > 0.72 && d.y < 0.3 ? white : shade(d.y > 0.5 ? dark : rgb, 0.96 + 0.07 * Math.sin(d.z * 57 + d.x * 91)));
            for (int k = 0; k < 11; k++) {
                for (int e = -1; e <= 1; e += 2) {
                    // Feathering under the belly.
                    V at = V.of(e * 0.080, by + 0.005, (0.16 - 0.040 * k) * s);
                    tuft(c, p, at, at.add(V.of(e * 0.010, -0.070 + 0.003 * k, -0.030)), 0.022, shade(rgb, k % 2 == 0 ? 0.84 : 1.04));
                }
            }
        }
        // The white bib.
        c.ball(p.w(V.of(0, by + 0.065, 0.215 * s)), 0.100, near ? 12 : 6, near ? 8 : 4, plain(white));
        V ruff = p.neck.lerp(p.head, 0.10);
        for (int k = 0; k < (near ? 32 : 0); k++) {
            double a = k * 2.399;
            V out = V.of(Math.cos(a), Math.sin(a), 0), at = ruff.add(out.mul(0.068)).add(V.of(0, 0, 0.01 - 0.022 * (k % 4)));
            tuft(c, p, at, at.add(out.mul(0.022)).add(V.of(0, -0.020, -0.060)), 0.029, out.y < 0.1 ? shade(white, 0.94 + 0.03 * (k % 3)) : shade(rgb, 0.90 + 0.07 * (k % 3)));
        }
        // The tail up and waving, or streaming out behind.
        V root = V.of(0, by + 0.12, -0.30 * s), bend = root.add(V.of(0.07 * p.wag, 0.05 - 0.05 * p.stream, -0.13)), tip = root.add(V.of(0.17 * p.wag, 0.17 - 0.16 * p.stream, -0.19 - 0.08 * p.stream));
        c.limb(p.w(root), p.w(bend), 0.033, 0.044, round, plain(rgb));
        c.limb(p.w(bend), p.w(tip), 0.042, 0.014, round, plain(white));
        for (int k = 0; k < (near ? 12 : 0); k++) {
            V at = root.lerp(bend, 0.2 + 0.07 * k), end = bend.lerp(tip, 0.085 * k);
            tuft(c, p, at, end.add(V.of(0.016 * (k % 3 - 1), -0.060 + 0.030 * p.stream, -0.020)), 0.026, k > 6 ? white : shade(rgb, 0.9 + 0.08 * (k % 3)));
        }
        c.limb(p.w(p.neck.add(V.of(0, -0.01, -0.04))), p.w(p.head), 0.100, 0.066, near ? 13 : level == MID ? 7 : 5, (ux, uy, uz, at, n) -> mix(rgb, white, (-n.y - 0.1) * 5));
        c.ball(p.w(p.head), 0.076, near ? 14 : 6, near ? 9 : 5, plain(rgb));
        c.limb(p.onHead(0, 0.0, 0.03), p.onHead(0, -0.004, 0.125), 0.046, 0.027, near ? 11 : 5, plain(white));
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
