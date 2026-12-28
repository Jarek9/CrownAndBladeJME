package com.crownandblade.render;

import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.material.RenderState;
import com.jme3.math.ColorRGBA;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.VertexBuffer;
import com.jme3.util.BufferUtils;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;

/**
 * A rainbow over the land when the sun comes out behind a shower.
 *
 * A bow in the plane of the screen, standing over the country beyond where
 * the player was looking when the rain stopped; it stays there while the
 * camera moves, and fades within the minute. A fainter second bow stands
 * outside it with its colours the other way about.
 */
public final class Rainbow {

    private static final float LASTS = 48f, COMES = 9f, GOES = 18f;
    private static final int STEPS = 56, BANDS = 9;
    private static final float RADIUS = 40f, WIDTH = 4.6f;
    private static final float RX = 0.70710678f, RZ = -0.70710678f;
    private static final float UX = -0.44612f, UY = 0.77586f, UZ = -0.44612f;
    /** Inside to outside: violet to red, dark at either edge. */
    private static final float[][] HUES = {{0f, 0f, 0f}, {0.32f, 0.08f, 0.62f}, {0.12f, 0.18f, 0.85f}, {0.05f, 0.50f, 0.75f},
        {0.10f, 0.75f, 0.25f}, {0.55f, 0.80f, 0.08f}, {0.95f, 0.70f, 0.06f}, {1.0f, 0.36f, 0.05f}, {0.85f, 0.08f, 0.06f},
        {0f, 0f, 0f}};

    private final Geometry geom;
    private final Material material;
    private float age = LASTS;

    public Rainbow(AssetManager assets) {
        int verts = 2 * (STEPS + 1) * (BANDS + 1);
        FloatBuffer pos = BufferUtils.createFloatBuffer(verts * 3), col = BufferUtils.createFloatBuffer(verts * 4);
        IntBuffer idx = BufferUtils.createIntBuffer(2 * STEPS * BANDS * 6);
        for (int bow = 0; bow < 2; bow++) {
            float from = bow == 0 ? RADIUS : RADIUS * 1.26f, wide = bow == 0 ? WIDTH : WIDTH * 1.5f;
            int base = bow * (STEPS + 1) * (BANDS + 1);
            for (int i = 0; i <= STEPS; i++) {
                double a = Math.PI * i / STEPS;
                // It melts into the haze where it comes to the ground.
                float foot = (float) Math.min(1, Math.sin(a) * 2.2);
                foot = foot * foot * (3f - 2f * foot) * (bow == 0 ? 1f : 0.32f);
                for (int k = 0; k <= BANDS; k++) {
                    float r = from + wide * k / BANDS;
                    float across = (float) Math.cos(a) * r, up = (float) Math.sin(a) * r * 0.92f;
                    pos.put(RX * across + UX * up).put(UY * up).put(RZ * across + UZ * up);
                    float[] h = HUES[bow == 0 ? k : BANDS - k];
                    col.put(h[0]).put(h[1]).put(h[2]).put(foot);
                    if (i < STEPS && k < BANDS) {
                        int o = base + i * (BANDS + 1) + k;
                        idx.put(o).put(o + 1).put(o + BANDS + 1).put(o + 1).put(o + BANDS + 2).put(o + BANDS + 1);
                    }
                }
            }
        }
        pos.flip();
        col.flip();
        idx.flip();
        Mesh mesh = new Mesh();
        mesh.setBuffer(VertexBuffer.Type.Position, 3, pos);
        mesh.setBuffer(VertexBuffer.Type.Color, 4, col);
        mesh.setBuffer(VertexBuffer.Type.Index, 3, idx);
        mesh.updateBound();
        material = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
        material.setBoolean("VertexColor", true);
        material.setColor("Color", new ColorRGBA(1f, 1f, 1f, 0f));
        material.getAdditionalRenderState().setBlendMode(RenderState.BlendMode.AlphaAdditive);
        material.getAdditionalRenderState().setDepthWrite(false);
        material.getAdditionalRenderState().setDepthTest(false);
        material.getAdditionalRenderState().setFaceCullMode(RenderState.FaceCullMode.Off);
        geom = new Geometry("rainbow", mesh);
        geom.setMaterial(material);
        geom.setQueueBucket(RenderQueue.Bucket.Transparent);
        geom.setCullHint(com.jme3.scene.Spatial.CullHint.Always);
    }

    public Geometry geometry() {
        return geom;
    }

    public boolean showing() {
        return age < LASTS;
    }

    /** Raises one over the country beyond a point. */
    public void rise(float x, float y, float z) {
        age = 0f;
        geom.setLocalTranslation(x - 12f, y, z - 12f);
    }

    /** @param sun 0 no sun to make it .. 1 a clear day; close up it is not there at all */
    public void update(float tpf, float sun, float zoom) {
        if (age >= LASTS) {
            return;
        }
        age += tpf;
        float k = Math.min(1f, Math.min(age / COMES, (LASTS - age) / GOES)) * sun
                * Math.max(0f, Math.min(1f, (zoom - 18f) / 16f));
        if (k <= 0.01f) {
            geom.setCullHint(com.jme3.scene.Spatial.CullHint.Always);
            return;
        }
        material.setColor("Color", new ColorRGBA(1f, 1f, 1f, 0.17f * k));
        geom.setCullHint(com.jme3.scene.Spatial.CullHint.Inherit);
    }
}
