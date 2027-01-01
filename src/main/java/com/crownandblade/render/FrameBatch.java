package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.jme3.asset.AssetManager;
import com.jme3.bounding.BoundingBox;
import com.jme3.material.MatParamOverride;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.shader.VarType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Puts what frames tell of into the world: things here, people through
 * Beasts. Filled anew between {@link #clear} and {@link #flush}, every
 * picture or only when something has changed.
 */
public final class FrameBatch {

    /** Things are made to stand as seen for direction 0; see Sculptor. */
    private static final Quaternion STANDING = new Quaternion().fromAngleAxis((float) Math.PI / 4f, Vector3f.UNIT_Y);
    private static final Vector3f TOWARD = new Vector3f(1f, 1.15f, 1f).normalizeLocal(), RIGHT = new Vector3f(0.70710678f, 0f, -0.70710678f);
    private static final int EACH = 12;

    private final Sprites sprites;
    private final AssetManager assets;
    private final Node node;
    private final List<Slot> slots = new ArrayList<>();
    private Underfoot shades;
    private BattleMap ground;
    private boolean castShadows = true;

    private Frame[] frames = new Frame[32];
    private float[] data = new float[32 * EACH];
    private int count, shown;

    private static final class Slot {
        Geometry thing;
        Mesh mesh;
        /** What it was told the last time: much of it stands still. */
        final float[] told = new float[EACH];
        final Vector3f dye = new Vector3f();
        final MatParamOverride livery = new MatParamOverride(VarType.Vector3, "Livery", dye), there = new MatParamOverride(VarType.Vector2, "Fade", new com.jme3.math.Vector2f(1f, 0f));
    }

    public FrameBatch(Sprites sprites, AssetManager assets, Node parent, String name) {
        this.sprites = sprites;
        this.assets = assets;
        node = new Node(name);
        parent.attachChild(node);
    }

    public FrameBatch withoutShadows() {
        castShadows = false;
        return this;
    }

    /** The ground that shadows lie on; without it there are none. */
    void ground(BattleMap map) {
        ground = map;
    }

    /** Who makes people of what their frames say, and the way the next one is turned, 0..8; below 0 as his frame has it. */
    private Beasts people;
    private float heading = -1f;

    void people(Beasts all) {
        people = all;
    }

    void heading(float turned) {
        heading = turned;
    }

    public void clear() {
        count = 0;
    }

    /**
     * @param x,y,z where it stands
     * @param size  scale against how it is drawn
     * @param team  the colour of whoever it belongs to; alpha fades it. Red below zero for what gathers snow
     * @param lift  once how far a picture was pushed toward the viewer; a solid needs none
     */
    public void add(Frame f, float x, float y, float z, float size, ColorRGBA team, float lift) {
        add(f, x, y, z, size, team.r, team.g, team.b, team.a, lift, 0f);
    }

    public void add(Frame f, float x, float y, float z, float size, float r, float g, float b, float a, float lift) {
        add(f, x, y, z, size, r, g, b, a, lift, 0f);
    }

    /** @param roll how far it is turned about the line of sight, in radians, clockwise on the screen */
    public void add(Frame f, float x, float y, float z, float size, float r, float g, float b, float a, float lift, float roll) {
        if (f == null || a <= 0f) {
            return;
        }
        if (f.body != null) {
            if (people != null) {
                people.person(f, x, y, z, size, r, g, b, a, heading, roll);
            }
            return;
        }
        put(f, x, y, z, size, r, g, b, a);
        data[(count - 1) * EACH + 8] = roll;
    }

    /** One drawn lying along the screen from left to right, turned to fly that way. */
    void flying(Frame f, float x, float y, float z, float size, float dx, float dy, float dz, float a) {
        put(f, x, y, z, size, 1f, 1f, 1f, a);
        int o = (count - 1) * EACH;
        data[o + 9] = dx;
        data[o + 10] = dy;
        data[o + 11] = dz;
    }

    private void put(Frame f, float x, float y, float z, float size, float r, float g, float b, float a) {
        if (count == frames.length) {
            frames = Arrays.copyOf(frames, count * 2);
            data = Arrays.copyOf(data, count * 2 * EACH);
        }
        int o = count * EACH;
        data[o] = x;
        data[o + 1] = y;
        data[o + 2] = z;
        data[o + 3] = size;
        data[o + 4] = r;
        data[o + 5] = g;
        data[o + 6] = b;
        data[o + 7] = a;
        data[o + 8] = data[o + 9] = data[o + 10] = data[o + 11] = 0f;
        frames[count++] = f;
    }

    private static float dyed(float c, float grey) {
        return Smoke.linear(c + (grey - c) * 0.24f) * 1.65f + 0.010f;
    }

    public void flush() {
        for (int i = 0; i < count; i++) {
            int o = i * EACH;
            Frame f = frames[i];
            Slot s;
            if (i == slots.size()) {
                s = new Slot();
                s.thing = BridgeMesh.unpicked("thing", sprites.stuff(assets, false));
                s.thing.addMatParamOverride(s.livery);
                s.thing.addMatParamOverride(s.there);
                slots.add(s);
                node.attachChild(s.thing);
            } else {
                s = slots.get(i);
            }
            Material stuff = sprites.stuff(assets, f.gathersSnow && data[o + 4] < -0.5f);
            if (s.thing.getMaterial() != stuff) {
                s.thing.setMaterial(stuff);
            }
            Mesh m = sprites.mesh(f, sprites.level());
            if (s.mesh != m) {
                s.mesh = m;
                s.thing.setMesh(m);
            }
            float a = data[o + 7], size = data[o + 3];
            if (!Arrays.equals(s.told, 0, EACH, data, o, o + EACH)) {
                System.arraycopy(data, o, s.told, 0, EACH);
                float r = Math.max(0f, data[o + 4]), g = data[o + 5], b = data[o + 6], grey = (r + g + b) / 3f;
                s.dye.set(dyed(r, grey), dyed(g, grey), dyed(b, grey));
                s.there.setEnabled(a < 1f);
                if (a < 1f) {
                    ((com.jme3.math.Vector2f) s.there.getValue()).x = a;
                }
                Quaternion way = STANDING;
                if (data[o + 9] != 0f || data[o + 10] != 0f || data[o + 11] != 0f) {
                    way = onward(data[o + 9], data[o + 10], data[o + 11]).mult(STANDING);
                } else if (data[o + 8] != 0f) {
                    way = new Quaternion().fromAngleNormalAxis(-data[o + 8], TOWARD).mult(STANDING);
                }
                s.thing.setLocalRotation(way);
                s.thing.setLocalTranslation(data[o], data[o + 1], data[o + 2]);
                s.thing.setLocalScale(size);
            }
            s.thing.setCullHint(Spatial.CullHint.Inherit);
            if (castShadows && f.shades && ground != null && data[o + 8] == 0f) {
                if (shades == null) {
                    shades = new Underfoot(node, sprites.shade(assets));
                }
                BoundingBox box = (BoundingBox) m.getBound();
                float round = 0.5f * (box.getXExtent() + box.getZExtent()) * size, high = box.getYExtent() * 2f * size;
                shades.add(data[o], data[o + 1], data[o + 2], 0.26f * high, 0.26f * high + 0.85f * round, 0.85f * round, Math.min(1f, a));
            }
        }
        for (int i = count; i < shown; i++) {
            slots.get(i).thing.setCullHint(Spatial.CullHint.Always);
        }
        shown = count;
        if (shades != null) {
            shades.lay(ground);
        }
    }

    /** The turn that brings what points to the right to point that way. */
    private static Quaternion onward(float dx, float dy, float dz) {
        Vector3f to = new Vector3f(dx, dy, dz).normalizeLocal(), axis = RIGHT.cross(to);
        float turn = (float) Math.acos(Math.max(-1f, Math.min(1f, RIGHT.dot(to))));
        return axis.lengthSquared() < 1e-6f ? new Quaternion().fromAngleAxis(turn, Vector3f.UNIT_Y) : new Quaternion().fromAngleAxis(turn, axis);
    }

    public void detach() {
        node.removeFromParent();
    }
}
