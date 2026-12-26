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

    /** Plants: the tops of the quads bend with the wind. */
    private final boolean sway;
    private FloatBuffer[] bendBuf = new FloatBuffer[0];
    private float[] scratchBend = new float[0];
    /** Each corner from the anchor across and up the screen, the foot and the reach of the shadow. */
    private FloatBuffer[] fallBuf = new FloatBuffer[0];
    private float[] scratchFall = new float[0];

    public FrameBatch(Sprites sprites, AssetManager assets, Node parent, String name) {
        this(sprites, assets, parent, name, false);
    }

    public FrameBatch(Sprites sprites, AssetManager assets, Node parent, String name, boolean sway) {
        this.sway = sway;
        this.sprites = sprites;
        this.assets = assets;
        this.name = name;
        this.node = new Node(name);
        parent.attachChild(node);
    }

    private boolean castShadows = true;

    /** Leaves out the baked ground shadows: they belong to a thing standing up. */
    public FrameBatch withoutShadows() {
        castShadows = false;
        return this;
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
        add(f, x, y, z, size, r, g, b, a, lift, 0f);
    }

    /**
     * @param roll turn of the picture about its anchor, in radians, clockwise
     *             on the screen: a tree going over, a boat rocking
     */
    public void add(Frame f, float x, float y, float z, float size,
                    float r, float g, float b, float a, float lift, float roll) {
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
        data[o + 9] = roll;
        frames = ensure(frames, count + 1);
        frames[count] = f;
        count++;
    }

    private Frame[] frames = new Frame[64];

    /**
     * Adds to the alpha of the frame added last: past three it asks the
     * sprite shader for a bright rim round the figure (see Sprite.frag).
     */
    public int size() {
        return count;
    }

    public void markLast(float add) {
        if (count > 0) {
            data[(count - 1) * 12 + 8] += add;
        }
    }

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
            bendBuf = java.util.Arrays.copyOf(bendBuf, pages);
            fallBuf = java.util.Arrays.copyOf(fallBuf, pages);
            perPage = new int[pages];
        }
        java.util.Arrays.fill(perPage, 0);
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
                fallBuf[p] = castShadows ? BufferUtils.createFloatBuffer(capacity[p] * 4 * 4) : null;
                if (sway) {
                    bendBuf[p] = BufferUtils.createFloatBuffer(capacity[p] * 4 * 2);
                }
                // The index pattern never changes: written once for the whole
                // capacity, and only its length moves from frame to frame.
                IntBuffer ib = BufferUtils.createIntBuffer(capacity[p] * 6);
                for (int q = 0, v = 0; q < capacity[p]; q++, v += 4) {
                    ib.put(v).put(v + 1).put(v + 2).put(v).put(v + 2).put(v + 3);
                }
                idxBuf[p] = ib;
                fresh[p] = true;
            }
            if (scratchPos.length < n * 12) {
                int room = Math.max(n, capacity[p]);
                scratchPos = new float[room * 12];
                scratchTex = new float[room * 8];
                scratchCol = new float[room * 16];
                scratchBend = new float[room * 8];
                scratchFall = new float[room * 16];
            }
            // Filled as plain arrays and copied to the native buffers in one
            // go each: a put per float into a direct buffer was the bulk of
            // the cost of drawing a crowd.
            float[] ps = scratchPos, ts = scratchTex, cs = scratchCol, bs = scratchBend;
            float[] fs = scratchFall;
            int pi = 0, ti = 0, ci = 0, bi = 0, fi = 0;
            for (int i = 0; i < count; i++) {
                Frame f = frames[i];
                if (f.page != p) {
                    continue;
                }
                int o = i * 12;
                float ax = data[o + 1], ay = data[o + 2], az = data[o + 3], s = data[o + 4];
                float l = f.left * s, r = f.right * s, bt = f.bottom * s, tp = f.top * s;
                float fu0 = f.u0, fu1 = f.u1, fv0 = f.v0, fv1 = f.v1;
                if (data[o + 8] >= 2.5f) {
                    // Outlined: the quad grows a little into the transparent
                    // margin round the frame, so the rim is not cut off at
                    // the head and feet. Image and quad grow together.
                    float g = 0.03f;
                    float dw = (r - l) * g, dh = (tp - bt) * g;
                    float du = (fu1 - fu0) * g, dv = (fv1 - fv0) * g;
                    l -= dw;
                    r += dw;
                    bt -= dh;
                    tp += dh;
                    fu0 -= du;
                    fu1 += du;
                    fv0 -= dv;
                    fv1 += dv;
                }
                float roll = data[o + 9], upright = 1f;
                if (roll == 0f) {
                    pi = corner(ps, pi, ax, ay, az, l, bt);
                    pi = corner(ps, pi, ax, ay, az, r, bt);
                    pi = corner(ps, pi, ax, ay, az, r, tp);
                    pi = corner(ps, pi, ax, ay, az, l, tp);
                } else {
                    float c = (float) Math.cos(roll), n1 = (float) Math.sin(roll);
                    upright = Math.max(0f, c);
                    pi = corner(ps, pi, ax, ay, az, l * c + bt * n1, bt * c - l * n1);
                    pi = corner(ps, pi, ax, ay, az, r * c + bt * n1, bt * c - r * n1);
                    pi = corner(ps, pi, ax, ay, az, r * c + tp * n1, tp * c - r * n1);
                    pi = corner(ps, pi, ax, ay, az, l * c + tp * n1, tp * c - l * n1);
                }
                if (castShadows) {
                    float foot = f.foot * s, reach = f.reach * s;
                    float c = roll == 0f ? 1f : (float) Math.cos(roll), n1 = roll == 0f ? 0f : (float) Math.sin(roll);
                    for (int k = 0; k < 4; k++) {
                        float a = k == 0 || k == 3 ? l : r, b = k < 2 ? bt : tp;
                        fs[fi] = a * c + b * n1;
                        fs[fi + 1] = b * c - a * n1;
                        fs[fi + 2] = foot;
                        fs[fi + 3] = reach;
                        fi += 4;
                    }
                }
                ts[ti] = fu0;
                ts[ti + 1] = fv0;
                ts[ti + 2] = fu1;
                ts[ti + 3] = fv0;
                ts[ti + 4] = fu1;
                ts[ti + 5] = fv1;
                ts[ti + 6] = fu0;
                ts[ti + 7] = fv1;
                ti += 8;
                if (sway) {
                    // How far each corner stands above the foot, and a phase
                    // of its own for every plant so a wood does not wave in step.
                    float phase = (float) ((ax * 12.9898 + az * 78.233) % 1.0);
                    float lo = Math.max(0f, bt) * upright, hi = Math.max(0f, tp) * upright;
                    bs[bi] = lo;
                    bs[bi + 1] = phase;
                    bs[bi + 2] = lo;
                    bs[bi + 3] = phase;
                    bs[bi + 4] = hi;
                    bs[bi + 5] = phase;
                    bs[bi + 6] = hi;
                    bs[bi + 7] = phase;
                    bi += 8;
                }
                float cr = data[o + 5], cg = data[o + 6], cb = data[o + 7], ca = data[o + 8];
                for (int k = 0; k < 4; k++) {
                    cs[ci] = cr;
                    cs[ci + 1] = cg;
                    cs[ci + 2] = cb;
                    cs[ci + 3] = ca;
                    ci += 4;
                }
            }
            FloatBuffer pos = posBuf[p];
            FloatBuffer tex = texBuf[p];
            FloatBuffer col = colBuf[p];
            IntBuffer idx = idxBuf[p];
            pos.clear();
            pos.put(ps, 0, pi).flip();
            tex.clear();
            tex.put(ts, 0, ti).flip();
            col.clear();
            col.put(cs, 0, ci).flip();
            idx.clear();
            idx.limit(n * 6);
            FloatBuffer bend = sway ? bendBuf[p] : null;
            if (bend != null) {
                bend.clear();
                bend.put(bs, 0, bi).flip();
            }
            FloatBuffer fall = fallBuf[p];
            if (fall != null) {
                fall.clear();
                fall.put(fs, 0, fi).flip();
            }
            if (bodies[p] == null) {
                // Body and shadow are one mesh drawn with two materials, so
                // the quads are built and uploaded once, not twice.
                Mesh shared = new Quads();
                bodies[p] = new Geometry(name + "-body-" + p, shared);
                bodies[p].setMaterial(sway ? sprites.swayMaterial(assets, p, false) : sprites.material(assets, p, false));
                shadows[p] = new Geometry(name + "-shadow-" + p, shared);
                shadows[p].setMaterial(sway ? sprites.swayMaterial(assets, p, true) : sprites.material(assets, p, true));
                shadows[p].setQueueBucket(RenderQueue.Bucket.Transparent);
                node.attachChild(shadows[p]);
                node.attachChild(bodies[p]);
            }
            Mesh m = bodies[p].getMesh();
            if (fresh[p] || m.getBuffer(VertexBuffer.Type.Position) == null) {
                m.setBuffer(VertexBuffer.Type.Position, 3, pos);
                m.setBuffer(VertexBuffer.Type.TexCoord, 2, tex);
                m.setBuffer(VertexBuffer.Type.Color, 4, col);
                m.setBuffer(VertexBuffer.Type.Index, 3, idx);
                if (fall != null) {
                    m.setBuffer(VertexBuffer.Type.TexCoord3, 4, fall);
                }
                if (bend != null) {
                    m.setBuffer(VertexBuffer.Type.TexCoord2, 2, bend);
                }
            } else {
                m.getBuffer(VertexBuffer.Type.Position).updateData(pos);
                m.getBuffer(VertexBuffer.Type.TexCoord).updateData(tex);
                m.getBuffer(VertexBuffer.Type.Color).updateData(col);
                m.getBuffer(VertexBuffer.Type.Index).updateData(idx);
                if (fall != null) {
                    m.getBuffer(VertexBuffer.Type.TexCoord3).updateData(fall);
                }
                if (bend != null) {
                    m.getBuffer(VertexBuffer.Type.TexCoord2).updateData(bend);
                }
            }
            m.updateCounts();
            // The bound is taken from the corners just written, once for both
            // geometries; jMonkeyEngine would walk the native buffer for each.
            ((Quads) m).fit(ps, pi);
            bodies[p].updateModelBound();
            shadows[p].updateModelBound();
            bodies[p].setCullHint(com.jme3.scene.Spatial.CullHint.Inherit);
            shadows[p].setCullHint(castShadows ? com.jme3.scene.Spatial.CullHint.Inherit
                    : com.jme3.scene.Spatial.CullHint.Always);
            fresh[p] = false;
        }
    }

    /** A mesh told its bound instead of having to look for it. */
    private static final class Quads extends Mesh {
        void fit(float[] pos, int n) {
            float x0 = Float.MAX_VALUE, y0 = Float.MAX_VALUE, z0 = Float.MAX_VALUE;
            float x1 = -Float.MAX_VALUE, y1 = -Float.MAX_VALUE, z1 = -Float.MAX_VALUE;
            for (int i = 0; i < n; i += 3) {
                float x = pos[i], y = pos[i + 1], z = pos[i + 2];
                x0 = Math.min(x0, x);
                x1 = Math.max(x1, x);
                y0 = Math.min(y0, y);
                y1 = Math.max(y1, y);
                z0 = Math.min(z0, z);
                z1 = Math.max(z1, z);
            }
            // With room for the long shadows of the evening.
            setBound(new com.jme3.bounding.BoundingBox(new com.jme3.math.Vector3f(x0 - 4f, y0, z0 - 4f),
                    new com.jme3.math.Vector3f(x1 + 4f, y1, z1 + 4f)));
        }

        @Override
        public void updateBound() {
            // See fit.
        }
    }

    private int[] perPage = new int[0];
    private float[] scratchPos = new float[0], scratchTex = new float[0], scratchCol = new float[0];

    private static int corner(float[] out, int i, float ax, float ay, float az, float sx, float sy) {
        out[i] = ax + RX * sx + UX * sy;
        out[i + 1] = ay + RY * sx + UY * sy;
        out[i + 2] = az + RZ * sx + UZ * sy;
        return i + 3;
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
