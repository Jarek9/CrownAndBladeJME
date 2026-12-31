package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Landmarks;
import com.crownandblade.world.Warband;
import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.material.RenderState;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.scene.VertexBuffer;
import com.jme3.util.BufferUtils;
import java.nio.FloatBuffer;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * What hangs about the old places after dark: mist lying in a ring of
 * standing stones and pale lights going round in it, which go out when
 * anybody comes near; and bats out of a ruin at dusk.
 *
 * All of it follows from the time alone but for how much of it there is, so
 * a ring looks the same however the camera comes and goes.
 */
public final class OldAir {

    private static final int BATS = 13, LIGHTS = 7, BANKS = 11, PLACES = 4;
    private static final int QUADS = PLACES * Math.max(BATS * 3, BANKS), DISCS = PLACES * LIGHTS * 3, SIDES = 12;
    private static final float RX = 0.70710678f, RZ = -0.70710678f;
    private static final float UX = -0.44612f, UY = 0.77586f, UZ = -0.44612f;
    private static final float TX = 0.5487f, TY = 0.6310f, TZ = 0.5487f;
    private static final float[] QX = {-1, 1, 1, -1, 1, -1}, QY = {-1, -1, 1, -1, 1, 1};
    /** Forms of Wing.frag. */
    private static final float SHADE = 4.5f, BAT = 9.5f;
    /** Zoom at which the bats and the lights begin to be lost, and by which they are gone. */
    private static final float NEAR = 45f, FAR = 85f;

    private static final class Layer {
        final Geometry geom;
        final FloatBuffer pos, tex, col;
        int count;

        Layer(String name, Material m, int corners, boolean textured) {
            pos = BufferUtils.createFloatBuffer(corners * 3);
            tex = textured ? BufferUtils.createFloatBuffer(corners * 4) : null;
            col = BufferUtils.createFloatBuffer(corners * 4);
            // Never an empty mesh: the mouse is picked against everything in the scene.
            pos.put(new float[9]).flip();
            col.put(new float[12]).flip();
            Mesh mesh = new Mesh();
            mesh.setBuffer(VertexBuffer.Type.Position, 3, pos);
            if (textured) {
                tex.put(new float[12]).flip();
                mesh.setBuffer(VertexBuffer.Type.TexCoord, 4, tex);
            }
            mesh.setBuffer(VertexBuffer.Type.Color, 4, col);
            mesh.updateBound();
            geom = new Geometry(name, mesh);
            geom.setMaterial(m);
            geom.setQueueBucket(RenderQueue.Bucket.Transparent);
            geom.setCullHint(Spatial.CullHint.Always);
        }

        void begin() {
            count = 0;
            pos.clear();
            col.clear();
            if (tex != null) {
                tex.clear();
            }
        }

        void end() {
            if (count == 0) {
                geom.setCullHint(Spatial.CullHint.Always);
                return;
            }
            pos.flip();
            col.flip();
            Mesh m = geom.getMesh();
            m.getBuffer(VertexBuffer.Type.Position).updateData(pos);
            m.getBuffer(VertexBuffer.Type.Color).updateData(col);
            if (tex != null) {
                tex.flip();
                m.getBuffer(VertexBuffer.Type.TexCoord).updateData(tex);
            }
            m.updateCounts();
            m.updateBound();
            geom.updateModelBound();
            geom.setCullHint(Spatial.CullHint.Inherit);
        }
    }

    private final BattleMap map;
    private final Node node = new Node("old-air");
    private final Layer bats, mist, lights;
    /** How much of it there is at each place, 0..1, and how far the bats are out. */
    private final Map<Landmarks.Site, float[]> there = new IdentityHashMap<>();
    private float last;

    public OldAir(AssetManager assets, BattleMap map) {
        this.map = map;
        mist = new Layer("ring-mist", Smoke.material(assets), PLACES * BANKS * 6, true);
        bats = new Layer("bats", new Material(assets, "MatDefs/Wing.j3md"), QUADS * 6, true);
        Material m = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
        m.setBoolean("VertexColor", true);
        m.getAdditionalRenderState().setBlendMode(RenderState.BlendMode.AlphaAdditive);
        m.getAdditionalRenderState().setDepthWrite(false);
        m.getAdditionalRenderState().setFaceCullMode(RenderState.FaceCullMode.Off);
        lights = new Layer("ring-lights", m, DISCS * SIDES * 3, false);
        node.attachChild(mist.geom);
        node.attachChild(bats.geom);
        node.attachChild(lights.geom);
    }

    public Node node() {
        return node;
    }

    /** For tests: bats, banks of mist and lights to be seen. */
    public int[] seen() {
        return new int[]{bats.count / 3, mist.count, lights.count / 3};
    }

    /**
     * @param night how far into the night, 0..1
     * @param haze  how misty the morning is anyway, 0..1
     * @param dry   0 in the rain .. 1
     * @param warm  whether bats fly at this season
     * @param blaze how much brighter than by day light is drawn; see Daylight
     */
    public void update(float time, float night, float haze, float dry, boolean warm, float wind, float blaze,
                       List<Warband> bands, float x, float z, float zoom) {
        float seconds = Math.max(0f, Math.min(0.1f, time - last));
        last = time;
        bats.begin();
        mist.begin();
        lights.begin();
        float near = Math.max(0f, Math.min(1f, (FAR - zoom) / (FAR - NEAR)));
        int ruins = 0, rings = 0;
        for (Landmarks.Site l : map.landmarks().all()) {
            boolean ring = l.kind == Landmarks.Kind.STONES;
            if (!ring && l.kind != Landmarks.Kind.RUIN || Math.abs(l.x - x) > zoom * 2.2f + 8f || Math.abs(l.z - z) > zoom * 2.2f + 8f) {
                continue;
            }
            float[] much = there.get(l);
            boolean fresh = much == null;
            if (fresh) {
                much = new float[2];
                there.put(l, much);
            }
            if (ring && rings < PLACES) {
                rings++;
                float lies = Math.max(haze, Math.min(1f, night * 1.6f)) * dry * Math.max(0f, 1.1f - wind);
                float burns = Haunts.troubled(bands, l.x, l.z, 8f) ? 0f : Math.max(0f, night * 2f - 1f) * dry;
                much[0] = fresh ? lies : much[0] + (lies - much[0]) * Math.min(1f, seconds * 0.35f);
                much[1] = fresh ? burns : much[1] + Math.max(-seconds * 1.4f, Math.min(seconds * 0.25f, burns - much[1]));
                mist(l, much[0], time);
                lights(l, much[1] * near, time, blaze);
            } else if (!ring && ruins < PLACES) {
                ruins++;
                float out = warm && l.owner == null && dry > 0.5f && night > 0.22f ? 1f : 0f;
                much[0] = fresh ? out : much[0] + Math.max(-seconds * 0.12f, Math.min(seconds * 0.12f, out - much[0]));
                if (near > 0f) {
                    bats(l, much[0], time, near);
                }
            }
        }
        bats.end();
        mist.end();
        lights.end();
    }

    // -------------------------------------------------------------- the ring

    /** Low banks turning slowly between the stones, thickest round the altar. */
    private void mist(Landmarks.Site l, float thick, float time) {
        if (thick < 0.04f) {
            return;
        }
        for (int k = 0; k < BANKS; k++) {
            float a = hash(k, 1), b = hash(k, 2), c = hash(k, 3), way = time * (0.018f + 0.014f * b) + a * 6.2832f;
            float r = 4.6f * (float) Math.sqrt((k + 0.4f) / BANKS), x = l.x + (float) Math.cos(way) * r, z = l.z + (float) Math.sin(way) * r;
            float swell = 0.70f + 0.30f * (float) Math.sin(time * (0.07f + 0.05f * c) + c * 40f);
            float wide = 2.7f + 1.5f * b, high = wide * 0.36f, lift = 0.35f + 0.9f * c;
            float px = x + TX * lift, py = map.elevationAt(x, z) + 0.45f + TY * lift, pz = z + TZ * lift;
            float age = 0.32f + 0.12f * (float) Math.sin(time * 0.05f + b * 30f), alpha = 0.30f * thick * swell;
            mist.count++;
            for (int q = 0; q < 6; q++) {
                float s = QX[q] * wide, u = QY[q] * high;
                mist.pos.put(px + RX * s + UX * u).put(py + UY * u).put(pz + RZ * s + UZ * u);
                mist.tex.put(QX[q]).put(QY[q]).put(hash(k, 4)).put(age);
                // Below nought: mist, not smoke; see Haze.
                mist.col.put(0.80f).put(0f).put(alpha).put(-1f);
            }
        }
    }

    /** Pale lights that wander round the ring, now one way and now a little back, brightening and all but going out. */
    private void lights(Landmarks.Site l, float bright, float time, float blaze) {
        if (bright <= 0.01f) {
            return;
        }
        for (int k = 0; k < LIGHTS; k++) {
            float a = hash(k, 11), b = hash(k, 12), c = hash(k, 13);
            float way = a * 6.2832f + time * (0.10f + 0.06f * b) + 0.7f * (float) Math.sin(time * 0.17f + c * 20f);
            float r = 2.2f + 2.4f * b + 0.4f * (float) Math.sin(time * 0.31f + a * 30f);
            float x = l.x + (float) Math.cos(way) * r, z = l.z + (float) Math.sin(way) * r, ground = map.elevationAt(x, z);
            float y = ground + 0.95f + 0.7f * c + 0.22f * (float) Math.sin(time * 0.8f + b * 40f);
            // They kindle one after another.
            float own = Math.max(0f, Math.min(1f, bright * 2.2f - 1.2f * a));
            float glow = own * (0.55f + 0.45f * (float) Math.sin(time * (0.5f + 0.4f * c) + a * 50f));
            if (glow <= 0.01f) {
                continue;
            }
            float g = blaze * 0.9f;
            disc(x + TX * 1.4f, y + TY * 1.4f, z + TZ * 1.4f, 0.85f, false, 0.10f * g, 0.34f * g, 0.40f * g, 0.40f * glow);
            disc(x + TX * 1.4f, y + TY * 1.4f, z + TZ * 1.4f, 0.21f, false, 0.70f * g, 1.10f * g, 1.05f * g, glow);
            // The grass under it is lit a little.
            disc(x + TX * 0.1f, ground + 0.12f, z + TZ * 0.1f, 1.5f, true, 0.10f * g, 0.30f * g, 0.34f * g, 0.26f * glow);
        }
    }

    private void disc(float x, float y, float z, float r, boolean flat, float red, float green, float blue, float a) {
        lights.count++;
        for (int k = 0; k < SIDES; k++) {
            lights.pos.put(x).put(y).put(z);
            lights.col.put(red).put(green).put(blue).put(a);
            for (int e = 0; e < 2; e++) {
                double w = (k + e) * Math.PI * 2 / SIDES;
                float p = (float) Math.cos(w) * r, q = (float) Math.sin(w) * r;
                if (flat) {
                    lights.pos.put(x + p).put(y).put(z + q);
                } else {
                    lights.pos.put(x + RX * p + UX * q).put(y + UY * q).put(z + RZ * p + UZ * q);
                }
                lights.col.put(red).put(green).put(blue).put(0f);
            }
        }
    }

    // -------------------------------------------------------------- the bats

    private void bats(Landmarks.Site l, float out, float time, float near) {
        if (out <= 0f) {
            return;
        }
        // The doorway of the keep, black by day too.
        float[] door = com.crownandblade.render.bake.Structures.spot(1, 0, 0.9, -1.6);
        for (int k = 0; k < BATS; k++) {
            float own = Math.max(0f, Math.min(1f, out * 2.4f - 1.4f * k / BATS));
            if (own <= 0f) {
                continue;
            }
            float s = own * own * (3f - 2f * own);
            float[] p = path(k, time), q = path(k, time + 0.05f);
            float x = l.x + door[0] + (p[0] - door[0]) * s, z = l.z + door[2] + (p[2] - door[2]) * s;
            float ground = Math.max(0f, map.elevationAt(l.x, l.z)), y = ground + door[1] + (p[1] - door[1]) * s;
            float hx = q[0] - p[0], hz = q[2] - p[2], h = Math.max(1e-4f, (float) Math.hypot(hx, hz));
            hx /= h;
            hz /= h;
            float under = Math.max(0f, map.elevationAt(x, z));
            // Quick beats and a short glide, never two alike.
            float beat = 0.15f + 0.95f * (float) Math.sin(time * (21f + 5f * hash(k, 21)) + k * 2f)
                    * (Math.sin(time * 1.7f + k * 1.9f) > 0.6 ? 0.25f : 1f);
            float a = near * Math.min(1f, own * 6f), size = 0.40f + 0.08f * hash(k, 22);
            quad(x + TX * 0.1f, under + 0.07f, z + TZ * 0.1f, 0.30f, 0f, 0f, 0f, 0f, 0.24f, SHADE, 1f, 0f, 0f, 0f,
                    0.20f * a * Math.max(0f, 1f - (y - under) * 0.10f));
            float lift = 2.8f, c = (float) Math.cos(beat), u = (float) Math.sin(beat);
            float bx = x + TX * lift, by = y + TY * lift, bz = z + TZ * lift;
            for (int e = -1; e <= 1; e += 2) {
                float ox = -hz * e * c * size * 0.5f, oy = u * size * 0.5f, oz = hx * e * c * size * 0.5f;
                quad(bx + ox, by + oy, bz + oz, ox, oy, oz, hx * size * 0.52f, 0f, hz * size * 0.52f, BAT, 0.5f + 0.5f * c, 0.13f, 0.10f, 0.10f, a);
            }
        }
    }

    private static final float[] SWAY = {0.9f, 1.31f, 0.73f, 1.13f};

    /** Loops about the walls, with the sudden turns of a bat after a moth: {x, y, z} from the middle of the ruin. */
    private static float[] path(int k, float time) {
        float a = hash(k, 23) * 40f, b = hash(k, 24), t = time * (0.85f + 0.3f * b) + a;
        float w = 3.6f + 3.4f * b;
        return new float[]{
            w * (float) Math.sin(t * SWAY[k & 3]) + 1.5f * (float) Math.sin(t * 2.9f + a) + 0.5f * (float) Math.sin(t * 6.3f),
            3.9f + 1.4f * hash(k, 25) + 1.0f * (float) Math.sin(t * 1.9f + a * 2f) + 0.35f * (float) Math.sin(t * 5.1f + a),
            w * (float) Math.cos(t * SWAY[k + 1 & 3]) + 1.5f * (float) Math.cos(t * 2.6f + a * 3f) + 0.5f * (float) Math.cos(t * 5.7f)};
    }

    private void quad(float x, float y, float z, float ax, float ay, float az, float bx, float by, float bz, float form, float lit,
                      float r, float g, float b, float a) {
        bats.count++;
        r = Smoke.linear(r);
        g = Smoke.linear(g);
        b = Smoke.linear(b);
        for (int k = 0; k < 6; k++) {
            float p = QX[k], q = QY[k];
            bats.pos.put(x + ax * p + bx * q).put(y + ay * p + by * q).put(z + az * p + bz * q);
            bats.tex.put(p).put(q).put(form).put(lit);
            bats.col.put(r).put(g).put(b).put(a);
        }
    }

    private static float hash(int i, int k) {
        int h = i * 0x9E3779B1 ^ k * 0x85EBCA77;
        h ^= h >>> 15;
        h *= 0x2C1B3C6D;
        h ^= h >>> 12;
        h *= 0x297A2D39;
        h ^= h >>> 15;
        return (h & 0xFFFFFF) / (float) 0x1000000;
    }
}
