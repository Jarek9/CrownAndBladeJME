package com.crownandblade.render;

import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.material.RenderState.FaceCullMode;
import com.jme3.math.ColorRGBA;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.VertexBuffer;
import com.jme3.util.BufferUtils;
import java.util.Arrays;

/**
 * Collects sprite instances into a single mesh and hands back one geometry.
 *
 * The billboard plane is a constant because the camera never rotates: sprite x
 * runs along the camera's right vector, sprite y along world up. No per-frame
 * billboarding, no sorting, one draw call for thousands of objects.
 *
 * A shape's layer value becomes a shift along the view axis. Under parallel
 * projection that shift does not move anything on screen - it only changes
 * depth - so the painter's order recorded inside the shape survives into the
 * depth buffer. The shift is small and in world units rather than scaled with
 * the sprite, or a tall tree's own layering would push its crown in front of
 * trees genuinely standing closer to the camera.
 */
public final class SpriteBatch {

    /**
     * Camera right vector for the fixed isometric angle, normalized.
     */
    private static final float RIGHT_X = 0.70710678f;
    private static final float RIGHT_Z = -0.70710678f;

    /**
     * Unit vector from the scene toward the camera.
     */
    private static final float VIEW_X = 0.5487f;
    private static final float VIEW_Y = 0.6310f;
    private static final float VIEW_Z = 0.5487f;

    /**
     * World units of depth per unit of sprite layer.
     */
    private static final float DEPTH_SCALE = 0.06f;

    private float[] pos;
    private float[] col;
    private int[] idx;
    private int verts;
    private int indices;

    public SpriteBatch(int expectedVertices) {
        int capacity = Math.max(16, expectedVertices);
        pos = new float[capacity * 3];
        col = new float[capacity * 4];
        idx = new int[capacity * 3];
    }

    /**
     * @param x,y,z world position of the sprite base
     * @param size world height of one unit of sprite space
     * @param tint multiplied into every vertex colour
     */
    public void add(Shape shape, float x, float y, float z, float size, ColorRGBA tint) {
        add(shape, x, y, z, size, tint, false);
    }

    /**
     * @param flip mirrors the sprite across its vertical axis, so a subject
     * moving left on screen faces left
     */
    public void add(Shape shape, float x, float y, float z, float size,
            ColorRGBA tint, boolean flip) {
        int base = verts;
        ensureVertices(shape.vertexCount);
        ensureIndices(shape.index.length);

        float mirror = flip ? -1f : 1f;

        for (int v = 0; v < shape.vertexCount; v++) {
            float across = shape.xyz[v * 3] * size * mirror;
            float up = shape.xyz[v * 3 + 1] * size;
            float depth = shape.xyz[v * 3 + 2] * DEPTH_SCALE;

            int i = verts++;
            pos[i * 3] = x + RIGHT_X * across + VIEW_X * depth;
            pos[i * 3 + 1] = y + up + VIEW_Y * depth;
            pos[i * 3 + 2] = z + RIGHT_Z * across + VIEW_Z * depth;

            col[i * 4] = shape.rgba[v * 4] * tint.r;
            col[i * 4 + 1] = shape.rgba[v * 4 + 1] * tint.g;
            col[i * 4 + 2] = shape.rgba[v * 4 + 2] * tint.b;
            col[i * 4 + 3] = 1f;
        }
        for (int k = 0; k < shape.index.length; k++) {
            idx[indices++] = base + shape.index[k];
        }
    }

    public boolean isEmpty() {
        return indices == 0;
    }

    /**
     * One geometry per name, kept and refilled. These batches are rebuilt up
     * to every frame - arrows, rain, the animals - and making a new mesh,
     * three native buffers and a material each time churned native memory
     * that only a full garbage collection gives back. Refilling the same
     * buffers in place costs a copy and nothing else.
     */
    private static final java.util.Map<String, Geometry> POOL = new java.util.HashMap<>();
    private static AssetManager poolAssets;

    public Geometry build(AssetManager assets, String name) {
        if (poolAssets != assets) {
            POOL.clear();
            poolAssets = assets;
        }
        Geometry geom = POOL.get(name);
        if (geom == null) {
            Material mat = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
            mat.setBoolean("VertexColor", true);
            // Fans and lines wind either way depending on shape and rotation.
            mat.getAdditionalRenderState().setFaceCullMode(FaceCullMode.Off);
            geom = new Geometry(name, new Mesh());
            geom.setMaterial(mat);
            POOL.put(name, geom);
        }
        Mesh mesh = geom.getMesh();
        java.nio.FloatBuffer p = refill(mesh, VertexBuffer.Type.Position, pos, verts * 3);
        java.nio.FloatBuffer c = refill(mesh, VertexBuffer.Type.Color, col, verts * 4);
        VertexBuffer ib = mesh.getBuffer(VertexBuffer.Type.Index);
        java.nio.IntBuffer i = ib == null ? null : (java.nio.IntBuffer) ib.getData();
        if (i == null || i.capacity() < indices) {
            i = BufferUtils.createIntBuffer(Math.max(indices, 16) * 3 / 2);
            i.clear();
            i.put(idx, 0, indices).flip();
            mesh.setBuffer(VertexBuffer.Type.Index, 3, i);
        } else {
            i.clear();
            i.put(idx, 0, indices).flip();
            ib.updateData(i);
        }
        mesh.updateCounts();
        mesh.updateBound();
        mesh.clearCollisionData();
        geom.updateModelBound();
        return geom;
    }

    private static java.nio.FloatBuffer refill(Mesh mesh, VertexBuffer.Type type, float[] src, int n) {
        int comps = type == VertexBuffer.Type.Color ? 4 : 3;
        VertexBuffer vb = mesh.getBuffer(type);
        java.nio.FloatBuffer b = vb == null ? null : (java.nio.FloatBuffer) vb.getData();
        if (b == null || b.capacity() < n) {
            b = BufferUtils.createFloatBuffer(Math.max(n, 48) * 3 / 2);
            b.clear();
            b.put(src, 0, n).flip();
            mesh.setBuffer(type, comps, b);
        } else {
            b.clear();
            b.put(src, 0, n).flip();
            vb.updateData(b);
        }
        return b;
    }

    private void ensureVertices(int extra) {
        if ((verts + extra) * 3 <= pos.length) {
            return;
        }
        int capacity = Math.max((verts + extra) * 3, pos.length * 2);
        pos = Arrays.copyOf(pos, capacity);
        col = Arrays.copyOf(col, capacity / 3 * 4);
    }

    private void ensureIndices(int extra) {
        if (indices + extra <= idx.length) {
            return;
        }
        idx = Arrays.copyOf(idx, Math.max(indices + extra, idx.length * 2));
    }
}
