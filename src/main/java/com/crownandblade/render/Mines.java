package com.crownandblade.render;

import com.crownandblade.audio.Sfx;
import com.crownandblade.world.BattleMap;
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
import java.util.List;

/**
 * The iron mines: an outcrop with a timbered way into it, a tub that is
 * pushed out along wooden rails and tipped onto the spoil heap, a shaft with
 * its windlass, and a clay bloomery where the ore is smelted.
 *
 * What is dug is reckoned by the villages; this only shows it. Each piece
 * goes where there is room and level ground for it, and is left out where
 * there is none.
 */
public final class Mines {

    private static final int ROCK = 0x8C877C, ORE = 0x7A5344, SPOIL = 0x75604E, BEAM = 0x86745C, BOARD = 0x97846A, IRON = 0x4A4844, CLAY = 0x93806B, ROPE = 0x9A875C, COAL = 0x26221F;
    /** Where the way in opens, before the middle of the outcrop; how far within the tub waits. */
    private static final float MOUTH = 2.15f, WITHIN = -1.5f;
    /** Height of the bloomery, of the windlass's axle, the reach of its crank and how far from it one stands: as Figure has them. */
    static final float STACK = 2.7f, AXLE = 1.56f, CRANK = 0.30f, BEFORE = 0.714f;
    private static final float HANDLE = 1.36f, GRIP = 1.80f, PRESS = 0.29f, PUMPS = 0.612f;
    private static final float WALKS = 0.95f, LONGEST = 7f, DEPTH = 1.55f;

    static final class Mine {
        final float x, z, dx, dz;
        final Settlement village;
        /** How far the rails go from the mouth, their height there and at the end; the side the tub is tipped to. */
        float length, y0, y1;
        int side = 1;
        /** {x, z} of the shaft; {x, z, x and z of where its fire is raked out} of the bloomery. */
        float[] shaft, stack;
        double axis, blows;
        /** Whether it is worked at all; how far its people are there; how hot the fire is. */
        boolean live, calm = true, rakes;
        float there, heat = 0.4f, shown = 1f;
        float clock, turns, blown, fire;
        /** {x, y, z, how far seen, facing, whether walking, how far walked}. */
        final float[] pusher = new float[7];
        float[] winder, blower, raker, lantern;
        final List<float[]> noises = new ArrayList<>();
        Node tub, drum, bucket;
        Geometry load, ore, rope, coals, lever, lid;
        private float was;
        private boolean tipped, up = true;
        private float waits;

        Mine(float x, float z, float dx, float dz, Settlement village) {
            this.x = x;
            this.z = z;
            this.dx = dx;
            this.dz = dz;
            this.village = village;
        }

        float[] at(float front, float right) {
            return new float[]{x + dx * front - dz * right, z + dz * front + dx * right};
        }
    }

    private final AssetManager assets;
    private final BattleMap map;
    private final Node node = new Node("mines");
    private final Material solid, moving;
    private final Geometry ground;
    private final List<Mine> mines = new ArrayList<>();
    private boolean sited;

    public Mines(AssetManager assets, BattleMap map) {
        this.assets = assets;
        this.map = map;
        solid = BridgeMesh.timber(assets, false);
        moving = BridgeMesh.timber(assets, false);
        moving.setBoolean("Turning", true);
        ground = BridgeMesh.unpicked("mines", solid);
        node.attachChild(ground);
    }

    public Node node() {
        return node;
    }

    List<Mine> all() {
        return mines;
    }

    /** For tests: mines, those with rails, with a shaft, with a bloomery, corners. */
    public int[] counts() {
        int[] n = {mines.size(), 0, 0, 0, ground.getMesh().getVertexCount()};
        for (Mine m : mines) {
            n[1] += m.length > 0f ? 1 : 0;
            n[2] += m.shaft != null ? 1 : 0;
            n[3] += m.stack != null ? 1 : 0;
        }
        return n;
    }

    /** For tests: where they are, {x, z}. */
    public List<float[]> places() {
        List<float[]> out = new ArrayList<>();
        for (Mine m : mines) {
            out.add(new float[]{m.x, m.z});
        }
        return out;
    }

    public void light(float time, ColorRGBA tint, float clouds, float mist, Wind air, float snow, float wet, float blaze) {
        BridgeMesh.light(solid, time, tint, clouds, mist, air, snow, wet, blaze);
        BridgeMesh.light(moving, time, tint, clouds, mist, air, snow * 0.5f, wet, blaze);
    }

    public void fires(Vector4f[] fires, int count) {
        BridgeMesh.fires(solid, fires, count);
        BridgeMesh.fires(moving, fires, count);
    }

    /** Lays them out, once, clear of what others have set up. */
    public void place(Settlements settlements, List<float[]> windmills, List<float[]> folds, List<float[]> kilns) {
        if (sited) {
            return;
        }
        sited = true;
        List<float[]> taken = new ArrayList<>();
        for (float[] p : windmills) {
            taken.add(new float[]{p[0], p[1], 7f});
        }
        for (float[] p : folds) {
            taken.add(new float[]{p[0], p[1], Pastures.REACH});
        }
        for (float[] p : kilns) {
            taken.add(new float[]{p[0], p[1], 6.5f});
        }
        Carpentry c = new Carpentry();
        for (float[] d : settlements.deposits()) {
            Mine m = lay(d[0], d[1], settlements, taken);
            mines.add(m);
            outcrop(c, m);
            if (m.length > 0f) {
                rails(c, m);
                tub(m);
            }
            if (m.shaft != null) {
                shaft(c, m);
            }
            if (m.stack != null) {
                bloomery(c, m);
            }
        }
        ground.setMesh(c.mesh());
        ground.updateModelBound();
        Shade dark = new Shade(map);
        for (Mine m : mines) {
            dark.under(m.x - 0.4f * m.dx, m.z - 0.4f * m.dz, 4.0f, 3.6f, 0.46f);
            if (m.shaft != null) {
                dark.under(m.shaft[0], m.shaft[1], 1.15f, 0.9f, 0.40f);
            }
            if (m.stack != null) {
                dark.under(m.stack[0], m.stack[1], 1.15f, 2.4f, 0.42f);
            }
        }
        node.attachChild(dark.done(assets));
    }

    // ----------------------------------------------------------------- moving

    /** @param seconds none while the game is halted */
    public void update(float seconds, float night, float foul) {
        for (Mine m : mines) {
            Settlement s = m.village;
            m.live = s.population() >= 3;
            boolean on = m.live && m.calm && s.alarm <= 0f && night < 0.45f && foul < 0.75f;
            m.there = Math.max(0f, Math.min(1f, m.there + (on ? seconds : -seconds) * 0.8f));
            if (m.length > 0f) {
                truck(m, seconds, on);
            }
            if (m.shaft != null) {
                wind(m, on ? seconds : 0f);
            }
            if (m.stack != null) {
                smelt(m, seconds, on);
            }
        }
    }

    private static final float INSIDE = 6f, TIPS = 3.4f, ROUND = 1.6f;

    private void truck(Mine m, float seconds, boolean on) {
        float run = m.length - WITHIN, goes = run / WALKS, all = INSIDE + goes + TIPS + ROUND + goes;
        // It does not start again unless there is somebody to push; caught half way, it is left standing.
        if (on || m.clock < INSIDE) {
            m.clock = on ? m.clock + seconds : 0f;
        }
        if (m.clock >= all) {
            m.clock -= all;
            m.tipped = false;
        }
        float t = m.clock, s, tilt = 0f, man, aside = 0f;
        boolean out = t < INSIDE + goes + 0.5f * TIPS, walking = false;
        if (t < INSIDE) {
            s = WITHIN;
            man = s - 1.35f;
        } else if (t < INSIDE + goes) {
            s = WITHIN + (t - INSIDE) * WALKS;
            man = s - 1.35f;
            walking = true;
        } else if (t < INSIDE + goes + TIPS) {
            s = m.length;
            man = s - 1.35f;
            float k = (t - INSIDE - goes) / TIPS;
            tilt = 1.05f * smooth(k / 0.30f) * (1f - smooth((k - 0.65f) / 0.30f));
            if (k > 0.22f && !m.tipped) {
                m.tipped = true;
                float[] p = m.at(MOUTH + s, 1.5f * m.side);
                noise(m, Sfx.Cue.SPOIL, p[0], p[1], 1f);
            }
        } else if (t < INSIDE + goes + TIPS + ROUND) {
            // Round to the other end of it, on the side away from the heap.
            s = m.length;
            float k = (t - INSIDE - goes - TIPS) / ROUND;
            man = s - 1.35f + 2.7f * k;
            aside = -m.side * 1.15f * (float) Math.sin(Math.PI * k);
            walking = true;
        } else {
            s = m.length - (t - INSIDE - goes - TIPS - ROUND) * WALKS;
            man = s + 1.35f;
            walking = true;
        }
        boolean rolls = walking && aside == 0f;
        if (rolls && on && Math.floor(s / 1.1f) != Math.floor(m.was / 1.1f) && s > 0f) {
            float[] p = m.at(MOUTH + s, 0f);
            noise(m, Sfx.Cue.ROLL, p[0], p[1], 0.35f);
        }
        m.was = s;
        float[] p = m.at(MOUTH + s, 0f);
        float y = rail(m, s);
        m.tub.setLocalTranslation(p[0], y, p[1]);
        Quaternion q = new Quaternion().fromAngleAxis(FastMath.atan2(-m.dz, m.dx), Vector3f.UNIT_Y);
        m.tub.setLocalRotation(q);
        // Its box turns over on the rail of the side it is tipped to.
        Quaternion over = new Quaternion().fromAngleAxis(tilt * m.side, Vector3f.UNIT_X);
        Vector3f hinge = new Vector3f(0f, 0.42f, 0.36f * m.side);
        m.load.setLocalRotation(over);
        m.ore.setLocalRotation(over);
        Vector3f moved = hinge.subtract(over.mult(hinge));
        m.load.setLocalTranslation(moved);
        m.ore.setLocalTranslation(moved);
        m.ore.setCullHint(out && s > -0.9f ? com.jme3.scene.Spatial.CullHint.Inherit : com.jme3.scene.Spatial.CullHint.Always);
        float[] w = m.at(MOUTH + man, aside);
        m.pusher[0] = w[0];
        // On the sleepers between the rails; past their end, and beside them, down on the ground.
        float g = map.groundAt(w[0], w[1]), off = Math.min(1f, smooth((man - m.length - 0.4f) / 0.9f) + smooth(Math.abs(aside) / 0.8f));
        m.pusher[1] = g + Math.max(0f, rail(m, man) - 0.05f - g) * (1f - off);
        m.pusher[2] = w[1];
        // Not before he is out from under the rock.
        m.pusher[3] = smooth((man + 0.9f) / 0.9f);
        m.pusher[4] = t < INSIDE + goes + TIPS + 0.5f * ROUND ? Unit.direction(m.dx, m.dz) : Unit.direction(-m.dx, -m.dz);
        m.pusher[5] = walking && on ? 1f : 0f;
        m.pusher[6] = t * WALKS;
    }

    private static float smooth(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return t * t * (3f - 2f * t);
    }

    private static void noise(Mine m, Sfx.Cue cue, float x, float z, float loud) {
        if (m.noises.size() < 8) {
            m.noises.add(new float[]{cue.ordinal(), x, z, loud});
        }
    }

    /** Height of the rails so far along them. */
    private static float rail(Mine m, float s) {
        return m.y0 + (m.y1 - m.y0) * Math.max(0f, s) / Math.max(1f, m.length);
    }

    private static final float WOUND = 9f;

    /** Up with the full kibble, a pause to empty it, and down again. */
    private void wind(Mine m, float seconds) {
        float before = m.turns;
        if (m.waits > 0f) {
            m.waits -= seconds;
        } else {
            m.turns = Math.max(0f, Math.min(WOUND, m.turns + (m.up ? 0.50f : -0.75f) * seconds));
            if (m.up ? m.turns >= WOUND : m.turns <= 0f) {
                m.waits = m.up ? 2.6f : 1.6f;
                m.up = !m.up;
                if (!m.up) {
                    noise(m, Sfx.Cue.SPOIL, m.shaft[0], m.shaft[1], 0.45f);
                }
            }
        }
        if (Math.floor(before * 2f) != Math.floor(m.turns * 2f)) {
            noise(m, Sfx.Cue.WINCH, m.shaft[0], m.shaft[1], 0.7f);
        }
        float ax = (float) Math.cos(m.axis), az = -(float) Math.sin(m.axis), g = map.groundAt(m.shaft[0], m.shaft[1]);
        Quaternion q = new Quaternion().fromAngleAxis((float) m.axis, Vector3f.UNIT_Y);
        m.drum.setLocalRotation(q.mult(new Quaternion().fromAngleAxis((m.turns % 1f) * FastMath.TWO_PI, Vector3f.UNIT_X)));
        // The rope comes down on the far side of the drum.
        float fx = (float) Math.sin(m.axis), fz = (float) Math.cos(m.axis), hangs = -DEPTH + (AXLE - 0.87f + DEPTH) * m.turns / WOUND;
        m.bucket.setLocalTranslation(m.shaft[0] + fx * 0.17f, g + hangs, m.shaft[1] + fz * 0.17f);
        m.rope.setLocalTranslation(m.shaft[0] + fx * 0.17f, g + hangs + 0.62f, m.shaft[1] + fz * 0.17f);
        m.rope.setLocalScale(1f, Math.max(0.02f, AXLE - hangs - 0.62f), 1f);
        // What it brings up it leaves up there.
        m.bucket.getChild(1).setCullHint(m.up || m.waits > 1.3f ? com.jme3.scene.Spatial.CullHint.Inherit : com.jme3.scene.Spatial.CullHint.Always);
    }

    private void smelt(Mine m, float seconds, boolean on) {
        float before = m.blown;
        m.fire = on ? (m.fire + seconds) % 30f : 0f;
        m.rakes = m.fire > 21f;
        float left = m.rakes ? Math.min(m.fire - 21f, 30f - m.fire) : Math.min(m.fire, 21f - m.fire);
        m.shown = Math.min(1f, left * 1.6f);
        boolean blows = on && !m.rakes;
        if (blows) {
            m.blown += seconds * 0.42f;
            if (Math.floor(before) != Math.floor(m.blown)) {
                noise(m, Sfx.Cue.BELLOWS, m.stack[0], m.stack[1], 0.8f);
            }
        }
        float down = (float) Math.sin(m.blown * FastMath.TWO_PI);
        float want = !m.live ? 0f : !on ? 0.22f : blows ? 0.72f + 0.28f * down : 0.5f;
        m.heat += (want - m.heat) * Math.min(1f, seconds * 2.5f);
        Quaternion q = new Quaternion().fromAngleAxis((float) m.blows, Vector3f.UNIT_Y);
        // The lever, on its fork; and the lid of the bellows, which hangs from the other end of it.
        float dip = (float) Math.asin(PRESS * down / 0.95f);
        m.lever.setLocalRotation(q.mult(new Quaternion().fromAngleAxis(-dip, Vector3f.UNIT_Z)));
        m.lid.setLocalRotation(q.mult(new Quaternion().fromAngleAxis(0.27f + 0.17f * down, Vector3f.UNIT_Z)));
        m.coals.setCullHint(m.live ? com.jme3.scene.Spatial.CullHint.Inherit : com.jme3.scene.Spatial.CullHint.Always);
    }

    // ----------------------------------------------------------------- siting

    /** Whether something may stand there. */
    private boolean clear(float x, float z, float room, Settlements settlements, List<float[]> taken) {
        if (x < 6 || z < 6 || x > BattleMap.VERTS - 7 || z > BattleMap.VERTS - 7 || map.landmarks().occupied(x, z, room)) {
            return false;
        }
        for (float[] t : taken) {
            if (Math.hypot(t[0] - x, t[1] - z) < t[2] + room) {
                return false;
            }
        }
        for (float[] b : map.boulders()) {
            if (Math.hypot(b[0] - x, b[1] - z) < room + b[3]) {
                return false;
            }
        }
        for (Settlement o : settlements.all()) {
            if (Math.hypot(o.x - x, o.z - z) < o.radius + room) {
                return false;
            }
            for (Settlement.Field f : o.fields) {
                if (Math.hypot(f.x - x, f.z - z) < Math.max(f.halfWidth, f.halfDepth) + room) {
                    return false;
                }
            }
        }
        for (int q = 0; q <= 8; q++) {
            float px = x + (q == 8 ? 0f : (float) Math.cos(q * Math.PI / 4) * room), pz = z + (q == 8 ? 0f : (float) Math.sin(q * Math.PI / 4) * room);
            if (!Unit.passable(map, px, pz, false) || map.riverDepthAt(px, pz) > 0.05f || map.marshAt(px, pz) > 0.15f || map.tracks().roadAt(px, pz) > 0.08f || map.reservedAt(px, pz) || map.coverAt(px, pz) > 0.42f) {
                return false;
            }
        }
        return true;
    }

    private float rough(float x, float z, float room) {
        float g = map.groundAt(x, z), most = 0f;
        for (int q = 0; q < 8; q++) {
            most = Math.max(most, Math.abs(map.groundAt(x + (float) Math.cos(q * Math.PI / 4) * room, z + (float) Math.sin(q * Math.PI / 4) * room) - g));
        }
        return most;
    }

    private Mine lay(float x, float z, Settlements settlements, List<float[]> taken) {
        Settlement near = null;
        for (Settlement s : settlements.all()) {
            if (near == null || Math.hypot(s.x - x, s.z - z) < Math.hypot(near.x - x, near.z - z)) {
                near = s;
            }
        }
        Mine best = null;
        float most = -Float.MAX_VALUE;
        for (int k = 0; k < 32; k++) {
            double a = k * Math.PI / 16;
            Mine m = new Mine(x, z, (float) Math.cos(a), (float) Math.sin(a), near);
            float[] p = m.at(MOUTH, 0f);
            m.y0 = map.groundAt(p[0], p[1]) + 0.12f;
            // As far as the ground lets it, no steeper down than a man can hold a full tub.
            for (float l = LONGEST; l >= 3.5f && m.length == 0f; l -= 0.5f) {
                float[] e = m.at(MOUTH + l, 0f);
                m.y1 = Math.max(m.y0 - 0.09f * l, Math.min(m.y0, map.groundAt(e[0], e[1]) + 0.12f));
                boolean fits = true;
                for (float t = 0f; t <= l + 1f && fits; t += 0.5f) {
                    float y = m.y0 + (m.y1 - m.y0) * Math.min(1f, t / l);
                    for (int b = -1; b <= 1; b++) {
                        float[] q = m.at(MOUTH + t, b * 0.8f);
                        float g = map.groundAt(q[0], q[1]);
                        fits &= g < y + 0.02f && g > y - (t > l - 0.8f ? 1.4f : 2.3f);
                    }
                    if (t % 1f == 0f && fits) {
                        float[] q = m.at(MOUTH + t, 0f);
                        fits = clear(q[0], q[1], 1.2f, settlements, taken);
                    }
                }
                if (!fits) {
                    continue;
                }
                for (int side = -1; side <= 1 && m.length == 0f; side += 2) {
                    int s = (m.dx - m.dz) > 0 ? side : -side;
                    float[] h = m.at(MOUTH + l, 2.3f * s);
                    if (clear(h[0], h[1], 1.6f, settlements, taken) && map.groundAt(h[0], h[1]) < m.y1 + 0.3f) {
                        m.length = l;
                        m.side = s;
                    }
                }
            }
            float[] f = m.at(5f, 0f);
            // Its mouth where it is seen, and down the hill.
            float good = 2.2f * (m.dx + m.dz) * 0.7071f + 0.55f * m.length - 0.5f * Math.max(0f, map.groundAt(f[0], f[1]) - m.y0) + (float) (0.4 * (m.dx * (near.x - x) + m.dz * (near.z - z)) / Math.max(1.0, Math.hypot(near.x - x, near.z - z)));
            if (good > most) {
                most = good;
                best = m;
            }
        }
        best.shaft = spot(best, 2.1f, null, 0f, settlements, taken);
        if (best.shaft != null) {
            // One of the eight ways a figure is drawn facing, across the view.
            best.axis = Math.PI / 4 * (Churchyards.hash(x, z, 81) < 0.5f ? 2 : 0);
        }
        float[] s = spot(best, 2.4f, best.shaft, 5.4f, settlements, taken);
        if (s != null) {
            best.stack = new float[]{s[0], s[1], s[0], s[1]};
        }
        return best;
    }

    /** Level ground beside the rails and clear of them, the nearer the better. */
    private float[] spot(Mine m, float room, float[] other, float apart, Settlements settlements, List<float[]> taken) {
        float[] best = null;
        float most = -Float.MAX_VALUE;
        for (int k = 0; k < 170; k++) {
            double a = k * 2.39996;
            float d = 5.4f + 6.6f * k / 170f, x = m.x + (float) Math.cos(a) * d, z = m.z + (float) Math.sin(a) * d;
            float front = (x - m.x) * m.dx + (z - m.z) * m.dz, right = -(x - m.x) * m.dz + (z - m.z) * m.dx;
            float off = (float) Math.hypot(right, Math.max(0f, Math.max(-front, front - MOUTH - Math.max(4f, m.length) - 0.8f)));
            float heap = m.length > 0f ? (float) Math.hypot(front - MOUTH - m.length, right - 2.3f * m.side) : 9f;
            float level = rough(x, z, room);
            if (off < room + 1.1f || heap < room + 2.2f || other != null && Math.hypot(other[0] - x, other[1] - z) < apart || level > 0.62f || !clear(x, z, room, settlements, taken)) {
                continue;
            }
            float good = -2.2f * level - 0.22f * d + 0.16f * front + 0.10f * ((x - m.x) + (z - m.z));
            if (good > most) {
                most = good;
                best = new float[]{x, z};
            }
        }
        return best;
    }

    // ---------------------------------------------------------------- drawing

    private static float hash(float a, float b, int k) {
        return Churchyards.hash(a, b, k);
    }

    /** {front, right, up, across, high, deep}, the great ones first. */
    private static final float[][] ROCKS = {
        {-0.7f, 0f, 1.1f, 2.7f, 2.9f, 2.4f}, {0.0f, -2.15f, 0.8f, 1.55f, 2.3f, 1.9f}, {0.0f, 2.2f, 0.7f, 1.60f, 2.0f, 1.9f}, {0.35f, 0.1f, 3.15f, 2.0f, 1.05f, 1.55f},
        {-2.3f, -1.7f, 1.0f, 2.0f, 2.5f, 1.9f}, {-2.5f, 1.6f, 0.8f, 2.1f, 2.2f, 1.9f}, {-1.2f, 0.4f, 3.4f, 1.9f, 1.5f, 1.7f}, {1.2f, -3.1f, 0.2f, 0.95f, 0.9f, 0.8f},
        {1.1f, 3.2f, 0.2f, 1.05f, 0.8f, 0.9f}, {0.75f, -1.75f, 2.35f, 1.0f, 0.9f, 1.0f}, {0.7f, 1.85f, 2.2f, 1.05f, 0.85f, 1.0f}, {-3.6f, 0.2f, 0.3f, 1.5f, 1.3f, 1.2f}};

    /** Great rocks shouldered together, and between them the way in under its timbers. */
    private void outcrop(Carpentry c, Mine m) {
        float sx = -m.dz, sz = m.dx, y = m.y0 - 0.12f;
        for (int k = 0; k < ROCKS.length; k++) {
            float[] b = ROCKS[k], p = m.at(b[0], b[1]);
            float h = hash(m.x + k, m.z, 82), up = b[2] > 2f ? y : Math.min(map.groundAt(p[0], p[1]), y + 0.9f);
            c.crag(p[0], up + b[2], p[1], m.dx, m.dz, b[3] * (0.97f + 0.12f * h), b[4] * (0.94f + 0.14f * h), b[5], h, Carpentry.dye(ROCK, 0.84f + 0.26f * h), true);
        }
        for (int k = 0; k < 22; k++) {
            double a = k * 2.39996;
            float h = hash(m.x, m.z + k, 83), d = 3.5f + 1.7f * h, px = m.x + (float) Math.cos(a) * d, pz = m.z + (float) Math.sin(a) * d;
            float front = (px - m.x) * m.dx + (pz - m.z) * m.dz, right = -(px - m.x) * m.dz + (pz - m.z) * m.dx, r = 0.16f + 0.34f * hash(px, pz, 84);
            if (front > 0.8f && Math.abs(right) < 1.7f) {
                continue;
            }
            c.crag(px, map.groundAt(px, pz) + r * 0.35f, pz, (float) Math.cos(h * 6f), (float) Math.sin(h * 6f), r * 1.2f, r * 0.85f, r, h, Carpentry.dye(k % 5 == 0 ? ORE : ROCK, 0.80f + 0.3f * h), false);
        }
        float[] dark = Carpentry.dye(0x120F0D, 1f), beam = Carpentry.dye(BEAM, 0.92f);
        float[] p = m.at(MOUTH - 0.45f, 0f);
        c.beam(p[0], y + 1.0f, p[1], new float[]{sx * 0.86f, 0f, sz * 0.86f}, new float[]{0f, 1.15f, 0f}, new float[]{m.dx * 0.12f, 0f, m.dz * 0.12f}, 0.5f, dark);
        for (int set = 0; set < 2; set++) {
            float front = MOUTH - 0.22f + 0.40f * set, half = 0.86f + 0.09f * set, high = 2.0f + 0.13f * set;
            for (int e = -1; e <= 1; e += 2) {
                float[] f = m.at(front, half * e), g = m.at(front, (half - 0.10f) * e);
                c.log(f[0], y - 0.2f, f[1], g[0], y + high, g[1], 0.125f, 0.110f, Carpentry.LOG, hash(front, half * e, 85), beam, 1f, 0.01f, 0f);
                if (set == 1) {
                    float[] i = m.at(front + 0.05f, (half - 0.10f) * e), j = m.at(front + 0.05f, (half - 0.52f) * e);
                    c.log(i[0], y + high - 0.52f, i[1], j[0], y + high - 0.03f, j[1], 0.055f, 0.055f, Carpentry.LOG, 0.4f, beam, 1f, 0f, 0f);
                }
            }
            float[] l = m.at(front, -half - 0.28f), r = m.at(front, half + 0.28f);
            c.log(l[0], y + high + 0.09f, l[1], r[0], y + high + 0.09f, r[1], 0.135f, 0.125f, Carpentry.LOG, 0.2f + 0.3f * set, beam, 1f, 0f, 0f);
        }
        for (int k = 0; k < 9; k++) {
            // Boards laid over it, to catch what falls.
            float right = -1.08f + 0.27f * k, h = hash(m.x + k, m.z, 86);
            float[] b = m.at(MOUTH - 0.10f + 0.10f * h, right);
            c.beam(b[0], y + 2.36f + 0.02f * h, b[1], new float[]{sx * 0.125f, 0f, sz * 0.125f}, new float[]{m.dx * 0.62f, 0.05f, m.dz * 0.62f}, new float[]{0f, 0.026f, 0f}, h, Carpentry.dye(BOARD, 0.8f + 0.35f * h));
        }
        // A lantern on the post, and props leaned against the rock for the next set.
        float[] n = m.at(MOUTH + 0.36f, 0.95f);
        m.lantern = new float[]{n[0], y + 1.72f, n[1]};
        c.beam(n[0], y + 1.72f, n[1], new float[]{0.065f, 0f, 0f}, new float[]{0f, 0.095f, 0f}, new float[]{0f, 0f, 0.065f}, 0.5f, Carpentry.dye(0xE8B050, 1f));
        for (int e = -1; e <= 1; e += 2) {
            c.beam(n[0], y + 1.72f + 0.115f * e, n[1], new float[]{0.085f, 0f, 0f}, new float[]{0f, 0.018f, 0f}, new float[]{0f, 0f, 0.085f}, 0.5f, Carpentry.dye(IRON, 1f));
        }
        for (int k = 0; k < 5; k++) {
            float[] a = m.at(MOUTH + 0.15f - 0.10f * k, -2.0f - 0.27f * k), b = m.at(MOUTH - 0.75f, -1.75f - 0.24f * k);
            c.log(a[0], map.groundAt(a[0], a[1]) - 0.03f, a[1], b[0], y + 1.95f + 0.1f * (k % 3), b[1], 0.085f, 0.070f, Carpentry.LOG, 0.17f * k, Carpentry.dye(BEAM, 0.9f + 0.05f * k), 0f, 0.015f, 0f);
        }
    }

    /** Rails of wood on sleepers, trestles under them where the ground falls away, and the heap at their end. */
    private void rails(Carpentry c, Mine m) {
        float sx = -m.dz, sz = m.dx;
        for (int e = -1; e <= 1; e += 2) {
            float[] a = m.at(MOUTH - 0.4f, 0.36f * e), b = m.at(MOUTH + m.length + 0.75f, 0.36f * e);
            c.log(a[0], m.y0 + 0.0f, a[1], b[0], m.y1, b[1], 0.050f, 0.050f, Carpentry.LOG, 0.3f + 0.2f * e, Carpentry.dye(BOARD, 0.85f), 1f, 0f, 0f);
            // What stops the tub at the end.
            float[] d = m.at(MOUTH + m.length + 0.78f, 0.36f * e);
            c.log(d[0], m.y1 - 0.4f, d[1], d[0], m.y1 + 0.42f, d[1], 0.085f, 0.080f, Carpentry.LOG, 0.6f, Carpentry.dye(BEAM, 0.9f), 1f, 0f, 0f);
        }
        float[] l = m.at(MOUTH + m.length + 0.78f, -0.6f), r = m.at(MOUTH + m.length + 0.78f, 0.6f);
        c.log(l[0], m.y1 + 0.32f, l[1], r[0], m.y1 + 0.32f, r[1], 0.085f, 0.085f, Carpentry.LOG, 0.8f, Carpentry.dye(BEAM, 0.9f), 1f, 0f, 0f);
        int n = Math.round((m.length + 0.9f) / 0.52f);
        for (int k = 0; k <= n; k++) {
            float s = -0.1f + (m.length + 0.8f) * k / n, y = rail(m, s) - 0.085f, h = hash(m.x + k, m.z, 87);
            float[] p = m.at(MOUTH + s, 0f);
            c.beam(p[0], y, p[1], new float[]{m.dx * 0.085f, 0f, m.dz * 0.085f}, new float[]{sx * (0.60f + 0.06f * h), 0f, sz * (0.60f + 0.06f * h)}, new float[]{0f, 0.045f, 0f}, h, Carpentry.dye(BEAM, 0.74f + 0.3f * h));
            if (k % 3 == 1 || k == n) {
                for (int e = -1; e <= 1; e += 2) {
                    float[] t = m.at(MOUTH + s, 0.46f * e), f = m.at(MOUTH + s, 0.66f * e);
                    float g = map.groundAt(f[0], f[1]);
                    if (y - g > 0.16f) {
                        c.log(t[0], y, t[1], f[0], g - 0.2f, f[1], 0.080f, 0.090f, Carpentry.LOG, h, Carpentry.dye(BEAM, 0.85f), 1f, 0f, 0f);
                    }
                }
                float[] a = m.at(MOUTH + s, -0.58f), b = m.at(MOUTH + s, 0.52f);
                if (y - map.groundAt(p[0], p[1]) > 0.75f) {
                    c.log(a[0], map.groundAt(a[0], a[1]) + 0.15f, a[1], b[0], y - 0.08f, b[1], 0.050f, 0.050f, Carpentry.LOG, h, Carpentry.dye(BEAM, 0.9f), 1f, 0f, 0f);
                }
            }
        }
        float[] h = m.at(MOUTH + m.length, 2.35f * m.side);
        heap(c, h[0], h[1], 2.05f, Math.max(0.55f, Math.min(1.7f, m.y1 + 0.30f - map.groundAt(h[0], h[1]))), SPOIL, 0f, 44, ORE);
    }

    /** Loose stuff thrown down in one place: it lies on the ground as that runs, and lumps of it have rolled to the edge. */
    private void heap(Carpentry c, float x, float z, float r, float high, int rgb, float green, int lumps, int lump) {
        int round = 20, rings = 6;
        float own = hash(x, z, 88);
        float[][][] p = new float[rings + 1][round + 1][];
        for (int j = 0; j <= rings; j++) {
            for (int e = 0; e <= round; e++) {
                double a = (e % round) * Math.PI * 2 / round;
                float t = j / (float) rings, w = r * (1f + 0.10f * (float) (Math.sin(a * 3 + own * 9) + 0.6 * Math.sin(a * 5 + own * 21)));
                float px = x + (float) Math.cos(a) * w * t, pz = z + (float) Math.sin(a) * w * t;
                float up = high * (float) Math.pow(1f - t, 0.85) * (0.93f + 0.14f * hash(j, e % round, 89));
                p[j][e] = new float[]{px, map.groundAt(px, pz) + (j == rings ? -0.06f : up), pz};
            }
        }
        int[][] tri = {{0, 0}, {1, 0}, {1, 1}, {0, 0}, {1, 1}, {0, 1}};
        for (int j = 0; j < rings; j++) {
            for (int e = 0; e < round; e++) {
                for (int s = 0; s < 6; s += 3) {
                    float[] a = p[j + tri[s][0]][e + tri[s][1]], b = p[j + tri[s + 1][0]][e + tri[s + 1][1]], d = p[j + tri[s + 2][0]][e + tri[s + 2][1]];
                    float ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2], vx = d[0] - a[0], vy = d[1] - a[1], vz = d[2] - a[2];
                    float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx, l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                    if (l < 1e-7f) {
                        continue;
                    }
                    l = ny < 0f ? -l : l;
                    for (float[] q : new float[][]{a, b, d}) {
                        c.corner(q[0], q[1], q[2], nx / l, ny / l, nz / l, 0f, 0f, Carpentry.SOIL + own, 9f, Carpentry.dye(rgb, 1f), green);
                    }
                }
            }
        }
        for (int k = 0; k < lumps; k++) {
            double a = k * 2.39996;
            float h = hash(x + k, z, 90), t = (float) Math.sqrt((k + 0.5) / lumps) * 1.12f, px = x + (float) Math.cos(a) * r * t, pz = z + (float) Math.sin(a) * r * t, s = r * (0.050f + 0.055f * h);
            float up = t < 1f ? high * (float) Math.pow(1f - t, 0.85) : 0f;
            c.crag(px, map.groundAt(px, pz) + up + s * 0.25f, pz, (float) Math.cos(h * 7), (float) Math.sin(h * 7), s * 1.15f, s * 0.85f, s, h, Carpentry.dye(k % 3 == 0 ? lump : rgb, 0.80f + 0.45f * h), false);
        }
    }

    private Geometry part(Carpentry c, Node to) {
        Geometry g = BridgeMesh.unpicked("mine", moving);
        g.setMesh(c.mesh());
        g.updateModelBound();
        to.attachChild(g);
        return g;
    }

    /** The tub, about a point on the rails under it, going along +x. */
    private void tub(Mine m) {
        m.tub = new Node("tub");
        node.attachChild(m.tub);
        float[] iron = Carpentry.dye(IRON, 1f), wood = Carpentry.dye(0x8A6844, 1f);
        Carpentry c = new Carpentry();
        c.beam(0f, 0.30f, 0f, new float[]{0f, 0f, 0.30f}, new float[]{0.70f, 0f, 0f}, new float[]{0f, 0.055f, 0f}, 0.3f, Carpentry.dye(BEAM, 0.8f));
        for (int e = -1; e <= 1; e += 2) {
            for (int k = -1; k <= 1; k += 2) {
                c.log(0.42f * k, 0.20f, 0.31f * e, 0.42f * k, 0.20f, 0.41f * e, 0.17f, 0.17f, Carpentry.END, 0.4f, iron, 0f, 0f, 0f);
            }
        }
        for (int k = -1; k <= 1; k += 2) {
            c.log(0.42f * k, 0.20f, -0.40f, 0.42f * k, 0.20f, 0.40f, 0.035f, 0.035f, Carpentry.LOG, 0.2f, iron, 0f, 0f, 0f);
        }
        part(c, m.tub);
        c = new Carpentry();
        c.beam(0f, 0.40f, 0f, new float[]{0f, 0f, 0.36f}, new float[]{0.68f, 0f, 0f}, new float[]{0f, 0.03f, 0f}, 0.6f, wood);
        for (int b = 0; b < 4; b++) {
            float y = 0.50f + 0.155f * b, h = 0.21f * b, o = 0.008f * (b % 2);
            for (int e = -1; e <= 1; e += 2) {
                c.beam(0f, y, (0.36f + 0.03f * b + o) * e, new float[]{0f, 0.074f, 0.012f * e}, new float[]{0.74f, 0f, 0f}, new float[]{0f, 0f, 0.024f}, h, Carpentry.dye(0x8A6844, 0.88f + 0.08f * b));
                c.beam((0.71f + o) * e, y, 0f, new float[]{0f, 0.074f, 0f}, new float[]{0f, 0f, 0.34f + 0.03f * b}, new float[]{0.024f, 0f, 0f}, h, Carpentry.dye(0x8A6844, 0.82f + 0.08f * b));
            }
        }
        for (int e = -1; e <= 1; e += 2) {
            for (int k = -1; k <= 1; k++) {
                c.beam(0.52f * k, 0.73f, 0.435f * e, new float[]{0.035f, 0f, 0f}, new float[]{0f, 0.33f, 0.052f * e}, new float[]{0f, 0f, 0.012f}, 0.4f, iron);
            }
        }
        m.load = part(c, m.tub);
        c = new Carpentry();
        for (int k = 0; k < 30; k++) {
            double a = k * 2.39996;
            float q = (float) Math.sqrt((k + 0.5) / 30), h = hash(k, 3f, 91);
            c.crag(0.56f * q * (float) Math.cos(a), 1.03f - 0.14f * q * q + 0.05f * h, 0.30f * q * (float) Math.sin(a), 1f, 0f, 0.15f, 0.12f, 0.14f, h, Carpentry.dye(k % 3 == 0 ? ROCK : ORE, 0.75f + 0.4f * h), false);
        }
        c.beam(0f, 0.90f, 0f, new float[]{0f, 0f, 0.38f}, new float[]{0.66f, 0f, 0f}, new float[]{0f, 0.03f, 0f}, 0.6f, Carpentry.dye(ORE, 0.5f));
        m.ore = part(c, m.tub);
    }

    /** A crib of logs round the hole, two forked posts, the drum with its crank, and a kibble on the rope. */
    private void shaft(Carpentry c, Mine m) {
        float x = m.shaft[0], z = m.shaft[1], g = map.groundAt(x, z), ax = (float) Math.cos(m.axis), az = -(float) Math.sin(m.axis), fx = (float) Math.sin(m.axis), fz = (float) Math.cos(m.axis);
        float[] beam = Carpentry.dye(BEAM, 0.9f);
        for (int row = 0; row < 4; row++) {
            boolean along = row % 2 == 0;
            float y = g - 0.10f + 0.19f * row;
            for (int e = -1; e <= 1; e += 2) {
                float ox = (along ? fx : ax) * 0.68f * e, oz = (along ? fz : az) * 0.68f * e, lx = (along ? ax : fx) * 0.88f, lz = (along ? az : fz) * 0.88f;
                c.log(x + ox - lx, y, z + oz - lz, x + ox + lx, y, z + oz + lz, 0.105f, 0.095f, Carpentry.LOG, hash(row, e, 92), beam, 0f, 0.01f, 0f);
                // Earth packed behind the logs shuts the gaps between them.
                c.beam(x + ox * 0.93f, y + 0.02f, z + oz * 0.93f, new float[]{0f, 0.20f, 0f}, new float[]{lx * 0.72f, 0f, lz * 0.72f}, new float[]{(along ? fx : ax) * 0.02f, 0f, (along ? fz : az) * 0.02f}, 0.3f, Carpentry.dye(0x2A231C, 1f));
            }
        }
        c.beam(x, g + 0.13f, z, new float[]{ax * 0.62f, 0f, az * 0.62f}, new float[]{fx * 0.62f, 0f, fz * 0.62f}, new float[]{0f, 0.01f, 0f}, 0.5f, Carpentry.dye(0x0C0A09, 1f));
        for (int e = -1; e <= 1; e += 2) {
            float px = x + ax * 0.98f * e, pz = z + az * 0.98f * e, gg = map.groundAt(px, pz);
            c.log(px, gg - 0.2f, pz, px, g + AXLE - 0.04f, pz, 0.105f, 0.095f, Carpentry.LOG, 0.4f + 0.2f * e, beam, 1f, 0f, 0f);
            for (int k = -1; k <= 1; k += 2) {
                c.log(px + fx * 0.04f * k, g + AXLE - 0.12f, pz + fz * 0.04f * k, px + fx * 0.15f * k, g + AXLE + 0.17f, pz + fz * 0.15f * k, 0.045f, 0.035f, Carpentry.LOG, 0.5f, beam, 1f, 0f, 0f);
                float bx = px + fx * 0.75f * k, bz = pz + fz * 0.75f * k;
                c.log(px, g + 1.0f, pz, bx, map.groundAt(bx, bz) - 0.05f, bz, 0.055f, 0.060f, Carpentry.LOG, 0.7f, beam, 1f, 0f, 0f);
            }
        }
        // What has come up lies on the side away from her who winds.
        float hx = x + fx * 1.75f - ax * 0.5f, hz = z + fz * 1.75f - az * 0.5f;
        heap(c, hx, hz, 0.95f, 0.55f, ORE, 0f, 18, ROCK);
        m.drum = new Node("windlass");
        m.drum.setLocalTranslation(x, g + AXLE, z);
        node.attachChild(m.drum);
        Carpentry d = new Carpentry();
        d.log(-1.15f, 0f, 0f, HANDLE - 0.17f, 0f, 0f, 0.125f, 0.120f, Carpentry.LOG, 0.3f, Carpentry.dye(BOARD, 0.9f), 1f, 0f, 0f);
        for (int k = 0; k < 9; k++) {
            float at = -0.26f + 0.065f * k;
            d.log(at - 0.034f, 0f, 0f, at + 0.034f, 0f, 0f, 0.165f, 0.165f, Carpentry.ROPE, 0.1f * k, Carpentry.dye(ROPE, 0.9f + 0.02f * k), 0f, 0f, 0f);
        }
        float[] iron = Carpentry.dye(IRON, 1.1f);
        d.log(HANDLE - 0.19f, 0f, 0f, HANDLE - 0.19f, CRANK + 0.02f, 0f, 0.036f, 0.034f, Carpentry.LOG, 0.3f, iron, 0f, 0f, 0f);
        d.log(HANDLE - 0.20f, CRANK, 0f, HANDLE + 0.20f, CRANK, 0f, 0.034f, 0.034f, Carpentry.LOG, 0.8f, Carpentry.dye(BOARD, 1.05f), 1f, 0f, 0f);
        part(d, m.drum);
        m.bucket = new Node("kibble");
        node.attachChild(m.bucket);
        d = new Carpentry();
        d.barrel(0f, 0f, 0f, 0.23f, 0.40f, 0.3f, Carpentry.dye(0x8A6844, 0.95f), iron);
        for (int e = -1; e <= 1; e += 2) {
            d.log(0.21f * e, 0.36f, 0f, 0f, 0.63f, 0f, 0.016f, 0.016f, Carpentry.LOG, 0.4f, iron, 0f, 0f, 0f);
        }
        part(d, m.bucket);
        d = new Carpentry();
        for (int k = 0; k < 9; k++) {
            double a = k * 2.39996;
            float q = 0.14f * (float) Math.sqrt((k + 0.5) / 9), h = hash(k, 7f, 93);
            d.crag(q * (float) Math.cos(a), 0.40f + 0.03f * h, q * (float) Math.sin(a), 1f, 0f, 0.085f, 0.075f, 0.080f, h, Carpentry.dye(k % 3 == 0 ? ROCK : ORE, 0.8f + 0.4f * h), false);
        }
        part(d, m.bucket);
        d = new Carpentry();
        d.log(0f, 0f, 0f, 0f, 1f, 0f, 0.022f, 0.022f, Carpentry.ROPE, 0.4f, Carpentry.dye(ROPE, 1f), 0f, 0f, 0f);
        m.rope = part(d, node);
        float ox = x + ax * HANDLE - fx * BEFORE, oz = z + az * HANDLE - fz * BEFORE;
        m.winder = new float[]{ox, oz, Unit.direction(fx, fz)};
    }

    /** A stack of clay bound with withies, open where it is raked out; beside it the bellows, charcoal and slag. */
    private void bloomery(Carpentry c, Mine m) {
        float x = m.stack[0], z = m.stack[1], g = map.groundAt(x, z);
        // It is raked out toward the viewer's left, and blown from his right.
        float tx = 0f, tz = 1f, bx = 1f, bz = 0f;
        m.blows = 0f;
        float[] clay = Carpentry.dye(CLAY, 1f);
        float low = Math.min(map.groundAt(x + 1f, z), Math.min(map.groundAt(x - 1f, z), Math.min(map.groundAt(x, z + 1f), map.groundAt(x, z - 1f)))) - g - 0.1f;
        c.turned(x, g, z, new float[]{0.98f, 0.94f, 0.88f, 0.70f, 0.56f, 0.52f, 0.55f, 0.40f}, new float[]{Math.min(-0.1f, low), 0.10f, 0.62f, 1.35f, 2.05f, 2.45f, STACK, STACK + 0.02f}, 20, Carpentry.SOIL + 0.3f, clay, 0.030f);
        for (int k = 0; k < 4; k++) {
            // The withies, and cracks burnt dark above the opening.
            float up = 0.42f + 0.52f * k, r = up < 0.62f ? 0.92f : up < 1.35f ? 0.88f - (up - 0.62f) * 0.246f : 0.70f - (up - 1.35f) * 0.20f;
            for (int q = 0; q < 16; q++) {
                double a = q * Math.PI / 8, b = (q + 1) * Math.PI / 8;
                if (k == 0 && Math.abs(Math.IEEEremainder((a + b) / 2 - Math.PI / 2, Math.PI * 2)) < 0.5) {
                    continue;
                }
                float o = r + 0.045f;
                c.log(x + (float) Math.cos(a) * o, g + up, z + (float) Math.sin(a) * o, x + (float) Math.cos(b) * o, g + up, z + (float) Math.sin(b) * o, 0.030f, 0.030f, Carpentry.ROPE, 0.2f * k, Carpentry.dye(0x6E5A40, 1f), 0f, 0f, 0f);
            }
        }
        // Stones about its foot, and the arch where it is opened.
        for (int k = 0; k < 15; k++) {
            double a = Math.PI / 2 + 0.55 + k * (Math.PI * 2 - 1.1) / 14;
            float h = hash(x + k, z, 94), px = x + (float) Math.cos(a) * 1.02f, pz = z + (float) Math.sin(a) * 1.02f;
            c.stone(px, map.groundAt(px, pz) + 0.05f, pz, 0.20f, 0.15f, h, Carpentry.dye(ROCK, 0.75f + 0.35f * h));
        }
        for (int k = 0; k < 7; k++) {
            double a = k * Math.PI / 6;
            float h = hash(x, z + k, 95);
            c.stone(x + (float) Math.cos(a) * 0.36f, g + 0.34f + (float) Math.sin(a) * 0.40f, z + 0.93f, 0.13f, 0.13f, h, Carpentry.dye(0x6E5A4C, 0.75f + 0.3f * h));
        }
        c.beam(x, g + 0.34f, z + 0.84f, new float[]{0.28f, 0f, 0f}, new float[]{0f, 0.36f, 0f}, new float[]{0f, 0f, 0.09f}, 0.5f, Carpentry.dye(0x16100C, 1f));
        // The fire itself: in the opening, in the throat of the stack, and what has been raked out.
        Carpentry f = new Carpentry();
        float[] coal = Carpentry.dye(COAL, 1f);
        for (int k = 0; k < 14; k++) {
            double a = k * 2.39996;
            float q = (float) Math.sqrt((k + 0.5) / 14), h = hash(k, x, 96);
            ember(f, x + 0.24f * q * (float) Math.cos(a), g + 0.14f + 0.16f * h, z + 0.94f + 0.05f * (float) Math.sin(a), 0.085f, h, coal, 1.0f);
            ember(f, x + 0.30f * q * (float) Math.cos(a), g + STACK - 0.02f, z + 0.30f * q * (float) Math.sin(a), 0.11f, h, coal, 1.0f);
            if (k < 9) {
                float px = x + 0.34f * q * (float) Math.cos(a), pz = z + 1.42f + 0.26f * q * (float) Math.sin(a);
                ember(f, px, map.groundAt(px, pz) + 0.03f, pz, 0.075f, h, coal, 0.55f);
            }
        }
        m.coals = BridgeMesh.unpicked("mine coals", solid);
        m.coals.setMesh(f.mesh());
        m.coals.updateModelBound();
        node.attachChild(m.coals);
        for (int k = 0; k < 16; k++) {
            // Slag, black and glassy, thrown to the side.
            float h = hash(x + k, z, 97), px = x - 1.15f - 0.75f * h, pz = z + 1.05f + 0.85f * hash(x, z + k, 98), s = 0.08f + 0.10f * hash(k, x, 99);
            c.crag(px, map.groundAt(px, pz) + s * 0.4f, pz, 1f, 0f, s * 1.2f, s * 0.8f, s, h, Carpentry.dye(0x3C3A3E, 0.7f + 0.6f * h), false);
        }
        heap(c, x - 1.75f, z - 0.65f, 0.85f, 0.62f, COAL, 0f, 20, 0x35302C);
        // The bellows: a board on blocks, the lid that rises and falls, leather between; and the lever on its fork.
        float y = g + 0.42f;
        c.log(x + 0.80f, g + 0.36f, z, x + 1.32f, y + 0.06f, z, 0.055f, 0.075f, Carpentry.LOG, 0.4f, Carpentry.dye(IRON, 1f), 0f, 0f, 0f);
        c.beam(x + 1.85f, y, z, new float[]{0f, 0f, 0.36f}, new float[]{0.58f, 0f, 0f}, new float[]{0f, 0.035f, 0f}, 0.3f, Carpentry.dye(BOARD, 0.9f));
        for (int e = -1; e <= 1; e += 2) {
            c.log(x + 1.85f + 0.36f * e, g - 0.1f, z, x + 1.85f + 0.36f * e, y, z, 0.12f, 0.11f, Carpentry.LOG, 0.5f + 0.2f * e, Carpentry.dye(BEAM, 0.85f), 0f, 0f, 0f);
            float px = x + 2.70f, pz = z + 0.16f * e;
            c.log(px, map.groundAt(px, pz + 0.12f * e) - 0.2f, pz + 0.12f * e, px, g + GRIP + 0.14f, pz - 0.03f * e, 0.070f, 0.055f, Carpentry.LOG, 0.3f, Carpentry.dye(BEAM, 0.95f), 1f, 0f, 0f);
        }
        Carpentry d = new Carpentry();
        d.beam(0.58f, 0.03f, 0f, new float[]{0f, 0f, 0.36f}, new float[]{0.58f, 0f, 0f}, new float[]{0f, 0.03f, 0f}, 0.7f, Carpentry.dye(BOARD, 1f));
        for (int k = 1; k <= 4; k++) {
            // The folds of hide close under it as it comes down.
            d.beam(0.60f, -0.075f * k, 0f, new float[]{0f, 0f, 0.35f - 0.02f * (k % 2)}, new float[]{0.55f - 0.07f * k, 0f, 0f}, new float[]{0f, 0.036f, 0f}, 0.2f * k, Carpentry.dye(0x5E4030, 0.9f + 0.25f * (k % 2)));
        }
        d.log(1.05f, 0.02f, 0f, 1.05f, 0.34f, 0f, 0.020f, 0.020f, Carpentry.ROPE, 0.4f, Carpentry.dye(ROPE, 1f), 0f, 0f, 0f);
        m.lid = part(d, node);
        m.lid.setLocalTranslation(x + 1.28f, y + 0.08f, z);
        d = new Carpentry();
        d.log(-0.55f, 0f, 0f, 1.12f, 0f, 0f, 0.055f, 0.045f, Carpentry.LOG, 0.6f, Carpentry.dye(BOARD, 1f), 1f, 0f, 0f);
        m.lever = part(d, node);
        m.lever.setLocalTranslation(x + 2.70f, g + GRIP, z);
        m.blower = new float[]{x + 2.70f + 0.95f + PUMPS, z, Unit.direction(-bx, -bz)};
        m.raker = new float[]{x + tx * 2.75f + 0.1f, z + tz * 2.75f, Unit.direction(-tx, -tz)};
        m.stack[2] = x + tx * 1.4f;
        m.stack[3] = z + tz * 1.4f;
    }

    private static void ember(Carpentry c, float x, float y, float z, float r, float own, float[] rgb, float bright) {
        int since = c.corners();
        c.crag(x, y, z, 1f, 0f, r * 1.15f, r * 0.85f, r, own, rgb, false);
        c.kindle(since, Carpentry.COALS + own, bright);
    }
}
