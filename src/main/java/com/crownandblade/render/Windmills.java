package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Settlement;
import com.crownandblade.world.Settlements;
import com.crownandblade.world.Unit;
import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.material.RenderState;
import com.jme3.math.ColorRGBA;
import com.jme3.math.FastMath;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.jme3.math.Vector4f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.Node;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * The windmill of a village that ploughs but has no stream for a water mill: a
 * boarded house on one great post, on a rise near by. The whole of it is
 * turned to face the wind, its sails go round as fast as it blows, and carry
 * less cloth in a gale and none by night.
 *
 * It is there to be looked at: who brings in how much corn is not changed.
 */
public final class Windmills {

    private static final int OAK = 0x8A7C68, BOARD = 0x9C8E78, SHINGLE = 0x7E7466, STONE = 0x928D82, CANVAS = 0xD9CDB0, SACKING = 0xC4AE84;
    /** From the middle: to the front and the sides of the body; its floor, its eaves and its ridge; as in the shadow's shader. */
    /** How large the mill below is built: a man is nearly three units tall, as high as a cottage's eaves. */
    static final float SIZE = 1.6f;
    private static final float DEEP = 1.0f, WIDE = 0.88f, FLOOR = 1.55f, EAVES = 3.72f, RIDGE = 4.60f;
    private static final float HUB_X = 1.32f, HUB_Y = 3.86f, TILT = 0.1047f, ARM = 3.25f;
    /** Where the steps come down behind, and the end of the pole it is turned by. */
    private static final float FOOT = 2.55f, STEPS = 0.42f, POLE = 3.25f, POLE_SIDE = -0.34f;
    /** The way the miller walks round it, and where his sacks are. */
    private static final float ROUND = 3.75f, SACKS = 4.35f;
    static final float REACH = 8.0f;
    /** So many fields want a mill even where farming is not the village's trade. */
    private static final int MANY = 8;
    static final float WALKS = 0.85f, PATCH = 15f;

    enum Act { REST, LIFT, IN, WITHIN, OUT, TO_POLE, PUSH, FROM_POLE }

    static final class Mill {
        final Settlement village;
        final float x, y, z;
        /** The way to the sacks. */
        final float side;
        float yaw, spin, speed, aim;
        /** How much of the cloth is set, and for how long it has stood still to be changed: seconds. */
        int cloth = -1;
        float still;
        /** The miller: what he is about, for how long or how far, and how far he is there. */
        Act act = Act.REST;
        float done, there, mx, my, mz, toward = 1f, letting;
        int facing;
        boolean pushing;
        final Node body = new Node("windmill");
        Geometry sails, shade;
        Material dark;

        Mill(Settlement village, float x, float y, float z, float side) {
            this.village = village;
            this.x = x;
            this.y = y;
            this.z = z;
            this.side = side;
        }

        /** The world about it, from its own front and right. */
        float[] at(float front, float right) {
            float c = (float) Math.cos(yaw), s = (float) Math.sin(yaw);
            return new float[]{x + (front * c + right * s) * SIZE, z + (right * c - front * s) * SIZE};
        }
    }

    private final BattleMap map;
    private final Node node = new Node("windmills");
    private final Material turning, bare;
    private final Material shadow;
    private int corners;
    private final Map<Settlement, Mill> mills = new IdentityHashMap<>();
    private final Mesh[] sets = new Mesh[3];
    private boolean sited;
    /** Mills one of whose sails has just gone by, {x, z, how fast}. */
    private final List<float[]> passed = new ArrayList<>();

    public Windmills(AssetManager assets, BattleMap map) {
        this.map = map;
        turning = BridgeMesh.timber(assets, false);
        turning.setBoolean("Turning", true);
        bare = BridgeMesh.timber(assets, false);
        bare.setBoolean("Turning", true);
        shadow = BridgeMesh.timber(assets, true);
        shadow.setVector4("Vanes", new Vector4f());
        shadow.setVector4("Mill", new Vector4f());
        shadow.setVector2("Throw", new Vector2f());
    }

    public Node node() {
        return node;
    }

    Mill of(Settlement s) {
        return mills.get(s);
    }

    /** Where they stand, {x, z}. */
    public List<float[]> places() {
        List<float[]> out = new ArrayList<>();
        for (Mill m : mills.values()) {
            out.add(new float[]{m.x, m.z});
        }
        return out;
    }

    /** For tests: corners of the feet of them all, of one body, and of one set of sails. */
    public int[] corners() {
        for (Mill m : mills.values()) {
            return new int[]{corners, ((Geometry) m.body.getChild(0)).getMesh().getVertexCount(), sets[2].getVertexCount()};
        }
        return new int[3];
    }

    public void light(float time, ColorRGBA tint, float clouds, float mist, Wind air, float snow, float wet, float blaze) {
        BridgeMesh.light(turning, time, tint, clouds, mist, air, snow, wet, blaze);
        // What goes round shakes the snow off.
        BridgeMesh.light(bare, time, tint, clouds, mist, air, snow * 0.35f, wet, blaze);
    }

    public void fires(Vector4f[] fires, int count) {
        BridgeMesh.fires(turning, fires, count);
        BridgeMesh.fires(bare, fires, count);
    }

    /** Finds each its place, once, clear of the sheepfolds and the charcoal burners. */
    public void place(Settlements settlements, List<float[]> folds, List<float[]> kilns, Wind wind) {
        if (sited) {
            return;
        }
        sited = true;
        List<float[]> taken = new ArrayList<>();
        for (float[] p : folds) {
            taken.add(new float[]{p[0], p[1], Pastures.REACH + 0.4f});
        }
        for (float[] p : kilns) {
            taken.add(new float[]{p[0], p[1], 10f});
        }
        Mesh house = null;
        for (Settlement s : settlements.all()) {
            Mill m = site(s, settlements, taken);
            if (m == null) {
                continue;
            }
            if (house == null) {
                house = house();
                for (int k = 0; k < 3; k++) {
                    sets[k] = sails(k);
                }
            }
            mills.put(s, m);
            Carpentry c = new Carpentry();
            feet(c, m);
            Geometry feet = BridgeMesh.unpicked("windmill feet", turning);
            feet.setMesh(c.mesh());
            feet.updateModelBound();
            feet.setLocalTranslation(m.x, m.y, m.z);
            feet.setLocalScale(SIZE);
            node.attachChild(feet);
            corners += feet.getMesh().getVertexCount();
            m.yaw = m.aim = facing(wind);
            m.spin = 6.28f * Churchyards.hash(m.x, m.z, 41);
            Geometry walls = BridgeMesh.unpicked("windmill body", turning);
            walls.setMesh(house);
            walls.updateModelBound();
            m.sails = BridgeMesh.unpicked("windmill sails", bare);
            m.sails.setMesh(sets[0]);
            m.sails.updateModelBound();
            m.sails.setLocalTranslation(HUB_X, HUB_Y, 0f);
            m.body.attachChild(walls);
            m.body.attachChild(m.sails);
            m.body.setLocalTranslation(m.x, m.y, m.z);
            m.body.setLocalScale(SIZE);
            node.attachChild(m.body);
            m.dark = shadow.clone();
            m.dark.getAdditionalRenderState().setBlendMode(RenderState.BlendMode.Alpha);
            m.dark.getAdditionalRenderState().setDepthWrite(false);
            m.shade = BridgeMesh.unpicked("windmill shadow", m.dark);
            m.shade.setQueueBucket(com.jme3.renderer.queue.RenderQueue.Bucket.Transparent);
            m.shade.setMesh(patch(m));
            m.shade.updateModelBound();
            node.attachChild(m.shade);
            rest(m);
        }
    }

    /** The turn that brings its front into the wind. */
    static float facing(Wind wind) {
        return FastMath.atan2(wind.dirZ(), -wind.dirX());
    }

    /**
     * @param seconds none while the game is halted
     * @param foul    how hard it rains or snows, 0..1
     * @param sun     how long, how far turned and how dark shadows are
     */
    public void update(float seconds, Wind wind, float night, float foul, Vector4f sun) {
        passed.clear();
        for (Mill m : mills.values()) {
            Settlement s = m.village;
            boolean open = s.population() > 0 && s.alarm <= 0f && night < 0.45f && foul < 0.7f;
            float blows = wind.at(m.x, m.z);
            if (m.act != Act.PUSH && m.act != Act.TO_POLE && Math.abs(FastMath.normalize(facing(wind) - m.yaw, -FastMath.PI, FastMath.PI)) > 0.38f) {
                m.pushing = true;
            }
            int want = !open ? 0 : wind.strength() > (m.cloth == 1 ? 0.55f : 0.68f) ? 1 : 2;
            if (m.cloth < 0) {
                m.cloth = want;
                m.sails.setMesh(sets[want]);
                m.speed = open ? speed(blows, want) : 0f;
            }
            boolean run = open && want == m.cloth && m.act != Act.PUSH && m.act != Act.TO_POLE && m.act != Act.FROM_POLE;
            float goal = run ? speed(blows, want) : 0f;
            // Slow to gather way; the brake is quicker.
            m.speed += Math.max(-0.42f * seconds, Math.min(0.22f * seconds, goal - m.speed));
            m.still = m.speed > 0.01f ? 0f : m.still + seconds;
            if (want != m.cloth && m.still > 3f) {
                m.cloth = want;
                m.sails.setMesh(sets[want]);
                m.still = 0f;
            }
            float before = m.spin;
            m.spin += m.speed * seconds;
            if (Math.floor(m.spin / FastMath.HALF_PI) != Math.floor(before / FastMath.HALF_PI)) {
                passed.add(new float[]{m.x, m.z, m.speed});
            }
            m.spin %= FastMath.TWO_PI;
            miller(m, seconds, open && foul < 0.5f, wind);
            m.body.setLocalRotation(new Quaternion().fromAngleAxis(m.yaw, Vector3f.UNIT_Y));
            m.sails.setLocalRotation(new Quaternion().fromAngleAxis(TILT, Vector3f.UNIT_Z).mult(new Quaternion().fromAngleAxis(m.spin, Vector3f.UNIT_X)));
            float[] cast = thrown(sun);
            m.dark.setVector4("Mill", new Vector4f(m.x, m.y, m.z, m.yaw));
            m.dark.setVector4("Vanes", new Vector4f(m.spin, m.cloth * 0.5f, 0.42f * sun.z, SIZE));
            m.dark.setVector2("Throw", new Vector2f(cast[0], cast[1]));
        }
    }

    /** Turns of the sails, in radians a second. */
    static float speed(float blows, int cloth) {
        return blows < 0.04f ? 0f : (cloth == 1 ? 1.20f : 1.45f) * (float) Math.sqrt(Math.min(1.3f, blows));
    }

    List<float[]> passed() {
        return passed;
    }

    /** What a unit of height throws on the ground, as BridgeMesh has it. */
    private static float[] thrown(Vector4f cast) {
        double sx = -com.crownandblade.render.bake.View.SUN.x / com.crownandblade.render.bake.View.SUN.y, sz = -com.crownandblade.render.bake.View.SUN.z / com.crownandblade.render.bake.View.SUN.y;
        double right = (sx - sz) * 0.7071, up = -(sx + sz) * 0.7071, ca = Math.cos(cast.y), sa = Math.sin(cast.y);
        double r2 = (right * ca - up * sa) * cast.x, u2 = (right * sa + up * ca) * cast.x;
        return new float[]{(float) ((r2 - u2) * 0.7071), (float) ((-r2 - u2) * 0.7071)};
    }

    // ------------------------------------------------------------- the miller

    private void miller(Mill m, float seconds, boolean out, Wind wind) {
        boolean behind = m.act == Act.WITHIN;
        // Out of sight behind the door; and home when it is late.
        m.there = Math.max(0f, Math.min(1f, m.there + (out && !behind ? seconds : -seconds) * 1.6f));
        if (!out && m.there <= 0f) {
            m.act = Act.REST;
            m.done = 0f;
            rest(m);
            return;
        }
        m.done += seconds;
        float way = m.act == Act.TO_POLE || m.act == Act.FROM_POLE ? along(m, POLE, POLE_SIDE) : along(m, FOOT, STEPS) + CLIMB;
        switch (m.act) {
            case REST:
                rest(m);
                if (m.pushing && m.done > 1.5f) {
                    next(m, Act.TO_POLE);
                } else if (m.done > 6f) {
                    next(m, Act.LIFT);
                }
                break;
            case LIFT:
                rest(m);
                if (m.done > LIFTS) {
                    next(m, Act.IN);
                }
                break;
            case IN:
                walk(m, Math.min(way, m.done * WALKS), true, true);
                if (m.done * WALKS >= way) {
                    next(m, Act.WITHIN);
                }
                break;
            case WITHIN:
                if (m.done > 7f) {
                    next(m, Act.OUT);
                }
                break;
            case OUT:
                walk(m, Math.max(0f, way - m.done * WALKS), true, false);
                if (m.done * WALKS >= way) {
                    next(m, Act.REST);
                }
                break;
            case TO_POLE:
                walk(m, Math.min(way, m.done * WALKS), false, true);
                if (m.done * WALKS >= way && m.speed < 0.01f) {
                    m.toward = Math.signum(FastMath.normalize(facing(wind) - m.yaw, -FastMath.PI, FastMath.PI));
                    next(m, Act.PUSH);
                }
                break;
            case PUSH: {
                float left = FastMath.normalize(facing(wind) - m.yaw, -FastMath.PI, FastMath.PI);
                m.yaw = FastMath.normalize(m.yaw + Math.signum(left) * Math.min(Math.abs(left), 0.19f * Math.min(1f, m.done) * seconds), -FastMath.PI, FastMath.PI);
                // From the end of the pole to the side of it he sets his shoulder to, and at last back again.
                float aside = 0.30f * m.toward * Math.min(1f, Math.min(m.done * 2f, m.pushing ? 1f : 1f - m.letting * 2f));
                float[] p = m.at(-POLE, POLE_SIDE + aside), q = m.at(-POLE, POLE_SIDE - m.toward);
                stand(m, p[0], p[1], q[0], q[1]);
                if (Math.abs(left) < 0.03f || Math.signum(left) != m.toward) {
                    m.pushing = false;
                }
                m.letting = m.pushing ? 0f : m.letting + seconds;
                if (m.letting > 0.5f) {
                    next(m, Act.FROM_POLE);
                }
                break;
            }
            case FROM_POLE:
            default:
                walk(m, Math.max(0f, way - m.done * WALKS), false, false);
                if (m.done * WALKS >= way) {
                    next(m, Act.REST);
                }
                break;
        }
    }

    static final float LIFTS = 1.5f;
    /** The length of the steps. */
    private static final float CLIMB = 2.05f;

    private static void next(Mill m, Act act) {
        m.act = act;
        m.done = 0f;
    }

    private void rest(Mill m) {
        float a = m.side;
        stand(m, m.x + (float) Math.cos(a) * ROUND * SIZE, m.z + (float) Math.sin(a) * ROUND * SIZE, m.x + (float) Math.cos(a) * SACKS * SIZE, m.z + (float) Math.sin(a) * SACKS * SIZE);
    }

    private void stand(Mill m, float x, float z, float tx, float tz) {
        m.mx = x;
        m.mz = z;
        m.my = map.groundAt(x, z);
        m.facing = Unit.direction(tx - x, tz - z);
    }

    /** How far round and in it is from the sacks to a place behind the mill. */
    private static float along(Mill m, float back, float right) {
        float[] f = m.at(-back, right);
        float turn = FastMath.normalize((float) Math.atan2(f[1] - m.z, f[0] - m.x) - m.side, -FastMath.PI, FastMath.PI);
        return Math.abs(turn) * ROUND + ROUND - (float) Math.hypot(back, right);
    }

    /** So far along the way round, then in, then up the steps to the door. */
    private void walk(Mill m, float gone, boolean steps, boolean there) {
        float back = steps ? FOOT : POLE, right = steps ? STEPS : POLE_SIDE;
        float[] f = m.at(-back, right);
        float turn = FastMath.normalize((float) Math.atan2(f[1] - m.z, f[0] - m.x) - m.side, -FastMath.PI, FastMath.PI);
        float arc = Math.abs(turn) * ROUND, in = ROUND - (float) Math.hypot(back, right);
        float x, z, y, ox, oz;
        if (gone < arc) {
            double a = m.side + Math.signum(turn) * gone / ROUND;
            x = m.x + (float) Math.cos(a) * ROUND * SIZE;
            z = m.z + (float) Math.sin(a) * ROUND * SIZE;
            y = map.groundAt(x, z);
            ox = -(float) Math.sin(a) * Math.signum(turn);
            oz = (float) Math.cos(a) * Math.signum(turn);
        } else if (gone < arc + in || !steps) {
            double a = m.side + turn;
            float r = ROUND - (gone - arc);
            x = m.x + (float) Math.cos(a) * r * SIZE;
            z = m.z + (float) Math.sin(a) * r * SIZE;
            y = map.groundAt(x, z);
            ox = -(float) Math.cos(a);
            oz = -(float) Math.sin(a);
        } else {
            float t = Math.min(1f, (gone - arc - in) / CLIMB);
            float[] p = m.at(-FOOT + (FOOT - DEEP + 0.05f) * t, right), q = m.at(0f, right);
            x = p[0];
            z = p[1];
            float[] foot = m.at(-FOOT, right);
            float g = map.groundAt(foot[0], foot[1]);
            y = g + (m.y + FLOOR * SIZE - g) * t;
            ox = q[0] - x;
            oz = q[1] - z;
        }
        m.mx = x;
        m.mz = z;
        m.my = y;
        m.facing = there ? Unit.direction(ox, oz) : Unit.direction(-ox, -oz);
    }

    // ----------------------------------------------------------------- siting

    /** The highest open ground near by that is level enough to set it on. */
    private Mill site(Settlement s, Settlements settlements, List<float[]> taken) {
        if (s.mill != null || !s.keeps(Settlement.Craft.FARMING) && s.fields.size() < MANY || settlements.millSite(s) != null) {
            return null;
        }
        float[] best = null;
        float most = -Float.MAX_VALUE, home = map.groundAt(s.x, s.z);
        for (int k = 0; k < 260; k++) {
            double a = k * 2.39996 + s.id;
            float d = s.radius + 15f + 34f * (k / 260f), x = s.x + (float) Math.cos(a) * d, z = s.z + (float) Math.sin(a) * d;
            if (x < 14 || z < 14 || x > BattleMap.VERTS - 15 || z > BattleMap.VERTS - 15 || map.coverAt(x, z) > 0.15f || map.landmarks().occupied(x, z, REACH + 1f)) {
                continue;
            }
            boolean clear = true;
            for (float[] t : taken) {
                clear &= Math.hypot(t[0] - x, t[1] - z) > t[2] + REACH;
            }
            for (Settlement o : settlements.all()) {
                clear &= Math.hypot(o.x - x, o.z - z) > o.radius + 14f;
                Mill m = mills.get(o);
                clear &= m == null || Math.hypot(m.x - x, m.z - z) > 40;
                for (Settlement.Field f : o.fields) {
                    clear &= Math.hypot(f.x - x, f.z - z) > Math.max(f.halfWidth, f.halfDepth) + REACH;
                }
                clear &= o.mill == null || Math.hypot(o.mill[0] - x, o.mill[1] - z) > REACH + 3;
            }
            for (float[] d0 : settlements.deposits()) {
                clear &= Math.hypot(d0[0] - x, d0[1] - z) > REACH + 9;
            }
            float ground = map.groundAt(x, z), off = 0f, around = 0f;
            for (int q = 0; q < 24 && clear; q++) {
                double b = q * Math.PI / 4;
                float r = q < 8 ? 2.4f : q < 16 ? 5.4f : REACH, px = x + (float) Math.cos(b) * r, pz = z + (float) Math.sin(b) * r;
                clear = Unit.passable(map, px, pz, false) && map.riverDepthAt(px, pz) < 0.05f && map.marshAt(px, pz) < 0.1f && map.tracks().roadAt(px, pz) < 0.05f && !map.reservedAt(px, pz)
                        && map.coverAt(px, pz) < 0.35f;
                float diff = Math.abs(map.groundAt(px, pz) - ground);
                clear &= diff < (q < 8 ? 0.50f : q < 16 ? 1.10f : 2.6f);
                off = Math.max(off, q < 16 ? diff : 0f);
            }
            if (!clear) {
                continue;
            }
            for (int q = 0; q < 8; q++) {
                double b = q * Math.PI / 4;
                around += map.groundAt(x + (float) Math.cos(b) * 14f, z + (float) Math.sin(b) * 14f) / 8f;
            }
            float good = 1.0f * (ground - around) + 0.5f * Math.min(6f, ground - home) - 1.5f * off - 0.03f * (d - s.radius);
            if (good > most) {
                most = good;
                best = new float[]{x, ground, z, (float) Math.atan2(s.z - z, s.x - x)};
            }
        }
        return best == null ? null : new Mill(s, best[0], best[1], best[2], best[3]);
    }

    // ---------------------------------------------------------------- drawing

    private static float hash(float a, float b, int k) {
        return Churchyards.hash(a, b, k);
    }

    /** The ground round it as it is drawn, for the shadow to lie on; at its rim there is none. */
    private Mesh patch(Mill m) {
        Carpentry c = new Carpentry();
        int cx = Math.round(m.x), cz = Math.round(m.z), n = (int) PATCH;
        int[][] tri = {{0, 0}, {1, 0}, {0, 1}, {1, 0}, {1, 1}, {0, 1}};
        float[] none = new float[3];
        for (int i = cx - n; i < cx + n; i++) {
            for (int j = cz - n; j < cz + n; j++) {
                if (i < 0 || j < 0 || i + 1 >= BattleMap.VERTS || j + 1 >= BattleMap.VERTS || Math.hypot(i + 0.5 - m.x, j + 0.5 - m.z) > PATCH + 0.5) {
                    continue;
                }
                for (int[] t : tri) {
                    float x = i + t[0], z = j + t[1], y = map.elevation(i + t[0], j + t[1]);
                    c.corner(x + 0.033f, y + 0.078f, z + 0.033f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, none, (float) Math.hypot(x - m.x, z - m.z) / PATCH);
                }
            }
        }
        return c.mesh();
    }

    /** The ground at a place about a mill, in the mill's own measure. */
    private float level(Mill m, float x, float z) {
        return (map.groundAt(m.x + x * SIZE, m.z + z * SIZE) - m.y) / SIZE;
    }

    /** What stays where it is: the piers, the crossed beams, the post and its props; a worn stone and the sacks. */
    private void feet(Carpentry c, Mill m) {
        float[] oak = Carpentry.dye(OAK, 0.82f);
        double turn = hash(m.x, m.z, 42) * Math.PI;
        for (int k = 0; k < 4; k++) {
            double a = turn + k * Math.PI / 2;
            float ca = (float) Math.cos(a), sa = (float) Math.sin(a), lift = (k % 2) * 0.20f, y = 0.42f + lift;
            float px = ca * 1.18f, pz = sa * 1.18f, g = level(m, px, pz);
            for (int q = 0; q < 7; q++) {
                // The pier, of field stones.
                float h = hash(px + q, pz, 43), b = (float) (q * 2.4);
                float yy = g - 0.05f + (y - 0.12f - g) * (q / 6f);
                c.stone(px + (float) Math.cos(b) * 0.13f, yy, pz + (float) Math.sin(b) * 0.13f, 0.21f, 0.12f, h, Carpentry.dye(STONE, 0.8f + 0.35f * h));
            }
            if (k < 2) {
                c.beam(0f, y, 0f, new float[]{-sa * 0.10f, 0f, ca * 0.10f}, new float[]{ca * 1.42f, 0f, sa * 1.42f}, new float[]{0f, 0.10f, 0f}, hash(px, pz, 44), oak);
            }
            c.log(px * 0.9f, y + 0.06f, pz * 0.9f, ca * 0.14f, 1.38f, sa * 0.14f, 0.075f, 0.065f, Carpentry.LOG, hash(px, pz, 45), oak, 1f, 0f, 0f);
        }
        c.log(0f, 0.45f, 0f, 0f, FLOOR + 0.05f, 0f, 0.20f, 0.17f, Carpentry.LOG, 0.3f, oak, 1f, 0f, 0f);
        // A millstone worn out, leaned on one of the piers.
        float a = m.side + 1.25f, sx = (float) Math.cos(a) * 4.3f, sz = (float) Math.sin(a) * 4.3f, g = level(m, sx, sz), ux = (float) Math.cos(a), uz = (float) Math.sin(a);
        c.log(sx - ux * 0.02f, g + 0.10f, sz - uz * 0.02f, sx + ux * 0.05f, g + 0.24f, sz + uz * 0.05f, 0.44f, 0.43f, Carpentry.STONE, 0.4f, Carpentry.dye(0xA8A296, 1f), 0f, 0f, 0f);
        c.log(sx + ux * 0.05f, g + 0.241f, sz + uz * 0.05f, sx + ux * 0.055f, g + 0.252f, sz + uz * 0.055f, 0.10f, 0.10f, Carpentry.PLANK, 0.4f, Carpentry.dye(0x2A2622, 1f), 0f, 0f, 0f);
        // Sacks on a few boards, out of the wet.
        float px = (float) Math.cos(m.side) * (SACKS + 0.25f), pz = (float) Math.sin(m.side) * (SACKS + 0.25f), ca = (float) Math.cos(m.side), sa = (float) Math.sin(m.side);
        for (int k = -1; k <= 1; k++) {
            float bx = px + ca * 0.24f * k, bz = pz + sa * 0.24f * k;
            c.beam(bx, level(m, px, pz) + 0.09f, bz, new float[]{ca * 0.11f, 0f, sa * 0.11f}, new float[]{-sa * 0.62f, 0f, ca * 0.62f}, new float[]{0f, 0.022f, 0f}, 0.2f + 0.2f * k, Carpentry.dye(BOARD, 0.9f));
        }
        for (int k = 0; k < 6; k++) {
            float side = k < 3 ? -0.40f + 0.38f * k : k < 5 ? -0.22f + 0.40f * (k - 3) : 0.02f, out = k < 3 ? 0.14f : k < 5 ? -0.16f : 0.02f, up = k == 5 ? 0.42f : 0f, h = hash(px + k, pz, 46);
            sack(c, px + ca * out - sa * side, level(m, px, pz) + 0.11f + up, pz + sa * out + ca * side, h);
        }
    }

    private static void sack(Carpentry c, float x, float y, float z, float own) {
        c.turned(x, y, z, new float[]{0.12f, 0.175f, 0.185f, 0.15f, 0.055f, 0.085f, 0.02f}, new float[]{0f, 0.07f, 0.24f, 0.36f, 0.43f, 0.49f, 0.50f}, 10, Carpentry.CLOTH + own, Carpentry.dye(SACKING, 0.88f + 0.2f * own), 0.012f);
    }

    /** The body, about its post, its front toward +x: boards on a frame, a roof of shingles, the steps and the pole behind. */
    private static Mesh house() {
        Carpentry c = new Carpentry();
        float[] oak = Carpentry.dye(OAK, 0.88f), in = Carpentry.dye(0x1C1712, 1f);
        // Dark within, so that no light comes through the seams.
        c.beam(0f, (FLOOR + EAVES) / 2f, 0f, new float[]{DEEP - 0.07f, 0f, 0f}, new float[]{0f, (EAVES - FLOOR) / 2f, 0f}, new float[]{0f, 0f, WIDE - 0.07f}, 0.5f, in);
        c.beam(0f, FLOOR - 0.03f, 0f, new float[]{0f, 0f, WIDE + 0.04f}, new float[]{DEEP + 0.04f, 0f, 0f}, new float[]{0f, 0.07f, 0f}, 0.2f, oak);
        c.beam(0f, FLOOR - 0.14f, 0f, new float[]{0f, 0f, 0.13f}, new float[]{DEEP + 0.10f, 0f, 0f}, new float[]{0f, 0.08f, 0f}, 0.7f, oak);
        for (int face = 0; face < 4; face++) {
            boolean end = face < 2;
            float s = face % 2 == 0 ? 1f : -1f, half = end ? WIDE : DEEP;
            int n = end ? 9 : 10;
            for (int k = 0; k < n; k++) {
                float at = -half + (k + 0.5f) * 2f * half / n, h = hash(face * 7 + k, 3f, 51);
                float top = end ? Math.min(RIDGE - 0.10f, EAVES + (WIDE - Math.abs(at)) * 0.97f) : EAVES;
                boolean door = face == 1 && Math.abs(at - DOOR) < 0.30f;
                float from = door ? FLOOR + 1.22f : FLOOR - 0.10f - 0.05f * h, mid = (from + top) / 2f, hy = (top - from) / 2f, w = half / n * 0.965f, out = 0.012f * (h - 0.5f);
                float[] dye = Carpentry.dye(BOARD, 0.80f + 0.34f * h);
                if (end) {
                    c.beam(s * (DEEP + out), mid, at, new float[]{0f, 0f, w}, new float[]{0f, hy, 0f}, new float[]{0.028f, 0f, 0f}, h, dye);
                } else {
                    c.beam(at, mid, s * (WIDE + out), new float[]{w, 0f, 0f}, new float[]{0f, hy, 0f}, new float[]{0f, 0f, 0.028f}, h, dye);
                }
            }
            for (int e = -1; e <= 1; e += 2) {
                if (end) {
                    c.beam(s * (DEEP + 0.02f), (FLOOR + EAVES) / 2f, e * (WIDE + 0.02f), new float[]{0f, 0f, 0.055f}, new float[]{0f, (EAVES - FLOOR) / 2f + 0.08f, 0f}, new float[]{0.055f, 0f, 0f}, 0.1f * face + 0.05f, oak);
                }
            }
            // A rail across the boards half way up.
            if (!end) {
                c.beam(0f, 2.62f, s * (WIDE + 0.045f), new float[]{0f, 0.05f, 0f}, new float[]{DEEP, 0f, 0f}, new float[]{0f, 0f, 0.02f}, 0.35f, oak);
                c.beam(-0.28f, 3.18f, s * (WIDE + 0.04f), new float[]{0.15f, 0f, 0f}, new float[]{0f, 0.15f, 0f}, new float[]{0f, 0f, 0.012f}, 0.5f, in);
                for (int e = -1; e <= 1; e += 2) {
                    c.beam(-0.28f + 0.17f * e, 3.18f, s * (WIDE + 0.05f), new float[]{0.028f, 0f, 0f}, new float[]{0f, 0.20f, 0f}, new float[]{0f, 0f, 0.022f}, 0.5f, oak);
                    c.beam(-0.28f, 3.18f + 0.18f * e, s * (WIDE + 0.05f), new float[]{0f, 0.028f, 0f}, new float[]{0.20f, 0f, 0f}, new float[]{0f, 0f, 0.022f}, 0.5f, oak);
                }
            }
        }
        // The door, open against the wall, and its frame.
        for (int e = -1; e <= 1; e += 2) {
            c.beam(-DEEP - 0.03f, FLOOR + 0.62f, DOOR + 0.31f * e, new float[]{0f, 0f, 0.035f}, new float[]{0f, 0.64f, 0f}, new float[]{0.035f, 0f, 0f}, 0.6f, oak);
        }
        c.beam(-DEEP - 0.03f, FLOOR + 1.26f, DOOR, new float[]{0f, 0.04f, 0f}, new float[]{0f, 0f, 0.40f}, new float[]{0.04f, 0f, 0f}, 0.6f, oak);
        for (int k = 0; k < 3; k++) {
            c.beam(-DEEP - 0.14f - 0.17f * k, FLOOR + 0.61f, DOOR - 0.36f - 0.045f * k, new float[]{0.080f, 0f, 0.021f}, new float[]{0f, 0.59f, 0f}, new float[]{0.005f, 0f, -0.018f}, 0.3f * k, Carpentry.dye(0x7C6040, 1f));
        }
        roof(c);
        // The steps, on two strings, and a rail to hold on to.
        for (int e = -1; e <= 1; e += 2) {
            c.log(-DEEP - 0.02f, FLOOR - 0.04f, STEPS + 0.29f * e, -FOOT, 0.06f, STEPS + 0.29f * e, 0.050f, 0.050f, Carpentry.LOG, 0.4f, oak, 1f, 0f, 0f);
        }
        for (int k = 0; k < 7; k++) {
            float t = (k + 0.5f) / 7f;
            c.beam(-DEEP - (FOOT - DEEP) * t, FLOOR - 0.02f - (FLOOR - 0.06f) * t, STEPS, new float[]{0.10f, 0f, 0f}, new float[]{0f, 0f, 0.31f}, new float[]{0f, 0.018f, 0f}, 0.13f * k, Carpentry.dye(BOARD, 0.95f));
        }
        for (int k = 0; k < 2; k++) {
            float t = 0.12f + 0.74f * k, px = -DEEP - (FOOT - DEEP) * t, py = FLOOR - FLOOR * t;
            c.log(px, py, STEPS + 0.31f, px, py + 0.66f, STEPS + 0.31f, 0.028f, 0.024f, Carpentry.LOG, 0.7f, oak, 1f, 0f, 0f);
        }
        c.log(-DEEP, FLOOR + 0.68f, STEPS + 0.31f, -FOOT, 0.72f, STEPS + 0.31f, 0.026f, 0.024f, Carpentry.LOG, 0.2f, oak, 1f, 0f, 0f);
        // The pole it is turned by, held up by a rope from the gable.
        c.log(-0.4f, FLOOR - 0.12f, POLE_SIDE, -POLE - 0.05f, 0.62f, POLE_SIDE, 0.085f, 0.055f, Carpentry.LOG, 0.9f, oak, 1f, 0.02f, 0f);
        c.log(-DEEP - 0.05f, EAVES - 0.1f, POLE_SIDE, -POLE + 0.35f, 0.76f, POLE_SIDE, 0.012f, 0.012f, Carpentry.ROPE, 0.4f, Carpentry.dye(0x9A875C, 1f), 0f, 0f, 0f);
        // The shaft coming out under the gable.
        c.log(DEEP - 0.1f, HUB_Y - 0.03f, 0f, HUB_X - 0.05f, HUB_Y, 0f, 0.15f, 0.14f, Carpentry.LOG, 0.5f, oak, 1f, 0f, 0f);
        c.beam(DEEP + 0.05f, HUB_Y - 0.24f, 0f, new float[]{0f, 0.07f, 0f}, new float[]{0f, 0f, 0.42f}, new float[]{0.07f, 0f, 0f}, 0.5f, oak);
        return c.mesh();
    }

    private static final float DOOR = STEPS;

    private static void roof(Carpentry c) {
        float over = 0.16f, run = WIDE + 0.17f, drop = RIDGE - EAVES, l = (float) Math.hypot(WIDE, drop), dy = drop / l, dz = WIDE / l, length = DEEP + over;
        int rows = 8, across = 13;
        float slope = run / WIDE * l;
        for (int s = -1; s <= 1; s += 2) {
            for (int r = 0; r < rows; r++) {
                for (int k = 0; k <= across; k++) {
                    float h = hash(r * 3 + k, s, 61), w = length / across;
                    float x = -length + (k + 0.5f * (r % 2)) * 2f * w, down = slope * (r + 0.62f) / rows, half = slope / rows * 0.86f;
                    if (x > length) {
                        continue;
                    }
                    // Each lies on the one below, so it tips a little out of the slope.
                    float ny = dz, nz = dy * s, up = 0.028f + 0.010f * h;
                    float[] b = {0f, -dy * half - ny * -0.012f, dz * s * half + nz * 0.012f};
                    c.beam(x, RIDGE + 0.02f - dy * down + ny * up, dz * s * down + nz * up, new float[]{w * (0.88f + 0.10f * h), 0f, 0f}, b, new float[]{0f, ny * 0.012f, nz * 0.012f}, h, Carpentry.dye(SHINGLE, 0.74f + 0.42f * h));
                }
            }
            // Barge boards along the gables.
            for (int e = -1; e <= 1; e += 2) {
                c.beam((length + 0.01f) * e, RIDGE - dy * slope * 0.5f - 0.03f, dz * s * slope * 0.5f, new float[]{0f, dz * 0.065f, dy * s * 0.065f}, new float[]{0f, -dy * slope * 0.52f, dz * s * slope * 0.52f}, new float[]{0.02f, 0f, 0f}, 0.4f,
                        Carpentry.dye(OAK, 0.95f));
            }
        }
        c.beam(0f, RIDGE + 0.06f, 0f, new float[]{0f, 0f, 0.075f}, new float[]{length + 0.03f, 0f, 0f}, new float[]{0f, 0.03f, 0f}, 0.3f, Carpentry.dye(OAK, 0.85f));
    }

    /** Four arms about the hub, seen from the front turning against the clock; with none, half or all of the cloth set. */
    private static Mesh sails(int cloth) {
        Carpentry c = new Carpentry();
        float[] oak = Carpentry.dye(OAK, 0.95f), lath = Carpentry.dye(0xA49478, 1f);
        c.log(-0.12f, 0f, 0f, 0.16f, 0f, 0f, 0.17f, 0.15f, Carpentry.LOG, 0.5f, oak, 1f, 0f, 0f);
        for (int k = 0; k < 4; k++) {
            double a = k * Math.PI / 2;
            float ry = (float) Math.cos(a), rz = (float) Math.sin(a), ty = -rz, tz = ry;
            float at = 0.05f - 0.05f * (k % 2);
            c.beam(at, ry * ARM * 0.5f, rz * ARM * 0.5f, new float[]{0f, ty * 0.048f, tz * 0.048f}, new float[]{0f, ry * ARM * 0.5f, rz * ARM * 0.5f}, new float[]{0.040f, 0f, 0f}, 0.2f + 0.2f * k, oak);
            float from = 0.62f, to = ARM - 0.03f;
            int bars = 11;
            float[][] rim = new float[bars][], mid = new float[bars][], root = new float[bars][];
            for (int q = 0; q < bars; q++) {
                float t = q / (bars - 1f), r = from + (to - from) * t;
                // The edge that follows lies back out of the wind, less toward the tip.
                double lie = Math.toRadians(20 - 14 * t);
                float back = (float) Math.sin(lie), side = -(float) Math.cos(lie);
                root[q] = new float[]{at, ry * r, rz * r};
                mid[q] = new float[]{at - back * 0.32f, ry * r + ty * side * 0.32f, rz * r + tz * side * 0.32f};
                rim[q] = new float[]{at - back * 0.62f, ry * r + ty * side * 0.62f, rz * r + tz * side * 0.62f};
                c.log(root[q][0], root[q][1], root[q][2], rim[q][0], rim[q][1], rim[q][2], 0.017f, 0.014f, Carpentry.LOG, 0.1f * q, lath, 1f, 0f, 0f);
            }
            for (int q = 0; q + 1 < bars; q++) {
                c.log(rim[q][0], rim[q][1], rim[q][2], rim[q + 1][0], rim[q + 1][1], rim[q + 1][2], 0.017f, 0.017f, Carpentry.LOG, 0.3f, lath, 1f, 0f, 0f);
                c.log(mid[q][0], mid[q][1], mid[q][2], mid[q + 1][0], mid[q + 1][1], mid[q + 1][2], 0.013f, 0.013f, Carpentry.LOG, 0.6f, lath, 1f, 0f, 0f);
            }
            float[] sheet = Carpentry.dye(CANVAS, 0.96f + 0.05f * k);
            int set = cloth == 2 ? bars - 1 : cloth == 1 ? 5 : 0;
            for (int q = 0; q < set; q++) {
                for (int e = 0; e < 2; e++) {
                    float[][] p = {e == 0 ? root[q] : mid[q], e == 0 ? root[q + 1] : mid[q + 1], e == 0 ? mid[q + 1] : rim[q + 1], e == 0 ? mid[q] : rim[q]};
                    float[][] g = new float[4][];
                    for (int v = 0; v < 4; v++) {
                        // On the windward side of the laths, pressed in a little between them.
                        g[v] = new float[]{p[v][0] + 0.030f - ((v == 1 || v == 2 ? q + 1 : q) % 2) * 0.012f, p[v][1], p[v][2], from + (to - from) * (v == 1 || v == 2 ? q + 1 : q) / (bars - 1f), 0.31f * (e + (v >= 2 ? 1 : 0))};
                    }
                    float[] u = {g[1][0] - g[0][0], g[1][1] - g[0][1], g[1][2] - g[0][2]}, w = {g[3][0] - g[0][0], g[3][1] - g[0][1], g[3][2] - g[0][2]};
                    float nx = u[1] * w[2] - u[2] * w[1], ny = u[2] * w[0] - u[0] * w[2], nz = u[0] * w[1] - u[1] * w[0], l = Math.max(1e-6f, (float) Math.sqrt(nx * nx + ny * ny + nz * nz));
                    c.cloth(g, nx / l, ny / l, nz / l, 0.2f * k, sheet);
                }
            }
            if (cloth < 2) {
                // What is not set hangs rolled along the whip.
                float r0 = cloth == 1 ? 1.95f : 0.66f;
                c.log(at + 0.055f, ry * r0 + ty * -0.03f, rz * r0 + tz * -0.03f, at + 0.055f, ry * (to - 0.1f) + ty * -0.03f, rz * (to - 0.1f) + tz * -0.03f, 0.052f, 0.040f, Carpentry.CLOTH, 0.3f, sheet, 0f, 0.012f, 0f);
            }
        }
        return c.mesh();
    }
}
