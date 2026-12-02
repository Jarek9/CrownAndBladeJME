package com.crownandblade.render;

import com.jme3.asset.AssetManager;
import com.jme3.math.ColorRGBA;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.Node;
import com.jme3.scene.VertexBuffer;
import com.jme3.util.BufferUtils;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;

/**
 * Draws baked frames as camera-facing quads, one draw call per atlas page.
 *
 * A quad faces the camera exactly because its image was rendered from the
 * camera's own direction; anything else would shear the picture. Each quad is
 * then pushed a little toward the viewer: the image shows a solid that has
 * depth, but the quad is flat through the anchor, so without the push the
 * ground in front of a figure's feet would cut through its boots and the
 * ground in front of a house would cut through its walls.
 *
 * Bodies are cut out against the alpha and need no sorting. Shadows are a
 * second, blended pass that never writes depth.
 */
public final class FrameBatch {

    private static final float RX = 0.70710678f, RY = 0f, RZ = -0.70710678f;
    private static final float UX, UY, UZ, TX, TY, TZ;

    static {
        double tx = 1, ty = 1.15, tz = 1;
        double tl = Math.sqrt(tx * tx + ty * ty + tz * tz);
        TX = (float) (tx / tl);
        TY = (float) (ty / tl);
        TZ = (float) (tz / tl);
        double ux = -TX * TY, uy = 1 - TY * TY, uz = -TZ * TY;
        double ul = Math.sqrt(ux * ux + uy * uy + uz * uz);
        UX = (float) (ux / ul);
        UY = (float) (uy / ul);
        UZ = (float) (uz / ul);
    }

    private final Sprites sprites;
    private final AssetManager assets;
    private final Node node;
    private final String name;

    private int count;
    private float[] data = new float[64 * 12];
    private Geometry[] bodies = new Geometry[0];
    private Geometry[] shadows = new Geometry[0];
    private int[] capacity = new int[0];
    private boolean[] fresh = new boolean[0];
    private FloatBuffer[] posBuf = new FloatBuffer[0];
    private FloatBuffer[] texBuf = new FloatBuffer[0];
    private FloatBuffer[] colBuf = new FloatBuffer[0];
    private IntBuffer[] idxBuf = new IntBuffer[0];

    public FrameBatch(Sprites sprites, AssetManager assets, Node parent, String name) {
        this.sprites = sprites;
        this.assets = assets;
        this.name = name;
        this.node = new Node(name);
        parent.attachChild(node);
    }

    public void clear() {
        count = 0;
    }

    /**
     * @param x,y,z  ground anchor in world space
     * @param size   scale against the baked size; 1 for nearly everything
     * @param team   faction colour; alpha fades the whole figure
     * @param lift   push toward the camera, in world units
     */
    public void add(Frame f, float x, float y, float z, float size, ColorRGBA team, float lift) {
        add(f, x, y, z, size, team.r, team.g, team.b, team.a, lift);
    }

    public void add(Frame f, float x, float y, float z, float size,
                    float r, float g, float b, float a, float lift) {
        if (f == null || a <= 0f) {
            return;
        }
        if ((count + 1) * 12 > data.length) {
            data = java.util.Arrays.copyOf(data, data.length * 2);
        }
        int o = count * 12;
        data[o] = f.page;
        data[o + 1] = x + TX * lift;
        data[o + 2] = y + TY * lift;
        data[o + 3] = z + TZ * lift;
        data[o + 4] = size;
        data[o + 5] = r;
        data[o + 6] = g;
        data[o + 7] = b;
        data[o + 8] = a;
        frames = ensure(frames, count + 1);
        frames[count] = f;
        count++;
    }

    private Frame[] frames = new Frame[64];

    private static Frame[] ensure(Frame[] a, int n) {
        return n <= a.length ? a : java.util.Arrays.copyOf(a, Math.max(n, a.length * 2));
    }

    /** Rewrites the meshes from what was added since the last clear. */
    public void flush() {
        int pages = sprites.pageCount();
        if (bodies.length < pages) {
            bodies = java.util.Arrays.copyOf(bodies, pages);
            shadows = java.util.Arrays.copyOf(shadows, pages);
            capacity = java.util.Arrays.copyOf(capacity, pages);
            fresh = java.util.Arrays.copyOf(fresh, pages);
            posBuf = java.util.Arrays.copyOf(posBuf, pages);
            texBuf = java.util.Arrays.copyOf(texBuf, pages);
            colBuf = java.util.Arrays.copyOf(colBuf, pages);
            idxBuf = java.util.Arrays.copyOf(idxBuf, pages);
        }
        int[] perPage = new int[pages];
        for (int i = 0; i < count; i++) {
            perPage[frames[i].page]++;
        }
        for (int p = 0; p < pages; p++) {
            int n = perPage[p];
            if (n == 0) {
                if (bodies[p] != null) {
                    bodies[p].setCullHint(com.jme3.scene.Spatial.CullHint.Always);
                    shadows[p].setCullHint(com.jme3.scene.Spatial.CullHint.Always);
                }
                continue;
            }
            if (capacity[p] < n) {
                // Grow with headroom so a growing crowd does not reallocate
                // native buffers every refresh.
                capacity[p] = Math.max(n, capacity[p] * 2);
                posBuf[p] = BufferUtils.createFloatBuffer(capacity[p] * 4 * 3);
                texBuf[p] = BufferUtils.createFloatBuffer(capacity[p] * 4 * 2);
                colBuf[p] = BufferUtils.createFloatBuffer(capacity[p] * 4 * 4);
                idxBuf[p] = BufferUtils.createIntBuffer(capacity[p] * 6);
                fresh[p] = true;
            }
            FloatBuffer pos = posBuf[p];
            FloatBuffer tex = texBuf[p];
            FloatBuffer col = colBuf[p];
            IntBuffer idx = idxBuf[p];
            pos.clear();
            tex.clear();
            col.clear();
            idx.clear();
            int v = 0;
            for (int i = 0; i < count; i++) {
                Frame f = frames[i];
                if (f.page != p) {
                    continue;
                }
                int o = i * 12;
                float ax = data[o + 1], ay = data[o + 2], az = data[o + 3], s = data[o + 4];
                corner(pos, ax, ay, az, f.left * s, f.bottom * s);
                corner(pos, ax, ay, az, f.right * s, f.bottom * s);
                corner(pos, ax, ay, az, f.right * s, f.top * s);
                corner(pos, ax, ay, az, f.left * s, f.top * s);
                tex.put(f.u0).put(f.v0).put(f.u1).put(f.v0).put(f.u1).put(f.v1).put(f.u0).put(f.v1);
                for (int k = 0; k < 4; k++) {
                    col.put(data[o + 5]).put(data[o + 6]).put(data[o + 7]).put(data[o + 8]);
                }
                idx.put(v).put(v + 1).put(v + 2).put(v).put(v + 2).put(v + 3);
                v += 4;
            }
            pos.flip();
            tex.flip();
            col.flip();
            idx.flip();
            if (bodies[p] == null) {
                bodies[p] = new Geometry(name + "-body-" + p, new Mesh());
                bodies[p].setMaterial(sprites.material(assets, p, false));
                shadows[p] = new Geometry(name + "-shadow-" + p, new Mesh());
                shadows[p].setMaterial(sprites.material(assets, p, true));
                shadows[p].setQueueBucket(RenderQueue.Bucket.Transparent);
                node.attachChild(shadows[p]);
                node.attachChild(bodies[p]);
            }
            for (Geometry g : new Geometry[]{bodies[p], shadows[p]}) {
                Mesh m = g.getMesh();
                if (fresh[p] || m.getBuffer(VertexBuffer.Type.Position) == null) {
                    m.setBuffer(VertexBuffer.Type.Position, 3, pos);
                    m.setBuffer(VertexBuffer.Type.TexCoord, 2, tex);
                    m.setBuffer(VertexBuffer.Type.Color, 4, col);
                    m.setBuffer(VertexBuffer.Type.Index, 3, idx);
                } else {
                    m.getBuffer(VertexBuffer.Type.Position).updateData(pos);
                    m.getBuffer(VertexBuffer.Type.TexCoord).updateData(tex);
                    m.getBuffer(VertexBuffer.Type.Color).updateData(col);
                    m.getBuffer(VertexBuffer.Type.Index).updateData(idx);
                }
                m.updateCounts();
                m.updateBound();
                g.updateModelBound();
                g.setCullHint(com.jme3.scene.Spatial.CullHint.Inherit);
            }
            fresh[p] = false;
        }
    }

    private static void corner(FloatBuffer pos, float ax, float ay, float az, float sx, float sy) {
        pos.put(ax + RX * sx + UX * sy).put(ay + RY * sx + UY * sy).put(az + RZ * sx + UZ * sy);
    }

    public Node node() {
        return node;
    }

    public void detach() {
        node.removeFromParent();
    }

    // ----------------------------------------------------------- picking

    /** World point of a quad corner offset, for screen-space hit tests. */
    public static float[] screenAxes() {
        return new float[]{RX, RY, RZ, UX, UY, UZ, TX, TY, TZ};
    }
}
