package com.crownandblade.render;

import com.crownandblade.render.bake.View;
import com.crownandblade.world.BattleMap;
import com.jme3.material.Material;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.scene.VertexBuffer;
import com.jme3.util.BufferUtils;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;

/** The soft shadows under whatever goes about or stands about, all of them in one mesh. */
final class Underfoot {

    private final Geometry shades;

    Underfoot(Node parent, Material dark) {
        shades = BridgeMesh.unpicked("shades", dark);
        shades.setQueueBucket(RenderQueue.Bucket.Transparent);
        shades.setCullHint(Spatial.CullHint.Always);
        parent.attachChild(shades);
    }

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

    private float[] spots = new float[64 * 7];
    private int shaded, room;
    private FloatBuffer places;

    /** What lies under one: {@code out} the way the sun throws it, so long and so wide. */
    void add(float x, float y, float z, float out, float len, float wide, float much) {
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

    /** To be called once all are added: lays them on the ground. */
    void lay(BattleMap map) {
        if (shaded == 0 || map == null) {
            shaded = 0;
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
        shaded = 0;
    }
}
