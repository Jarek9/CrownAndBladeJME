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
    private Layer bodies, shadows;

    /** Plants: the tops of the quads bend with the wind. */
    private final boolean sway;
    /** The materials of everything that bends, for Parting; those of a battle that is over drop out by themselves. */
    private static final java.util.Set<com.jme3.material.Material> BENDING =
            java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    /** Where the corn and the bushes are being pushed aside just now. */
    static void press(com.jme3.math.Vector4f[] at, int many) {
        for (com.jme3.material.Material m : BENDING) {
            m.setParam("Press", com.jme3.shader.VarType.Vector4Array, at);
            m.setInt("PressCount", many);
        }
    }

    /** Of these, how many ask to bend like corn: all, or none. */
    private float limp;

    /** What is in it is all stalk, and bends far lower than a tree. */
    public FrameBatch limp() {
        limp = 10f;
        return this;
    }

    private float[] scratchBend = new float[0];
    /** Each corner from the anchor across and up the screen, the foot and the reach of the shadow. */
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
        if (f.body != null) {
            if (people != null) {
                people.person(f, x, y, z, size, r, g, b, a, heading, roll);
            }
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
        data[o + 10] = 0f;
        frames = ensure(frames, count + 1);
        frames[count] = f;
        count++;
    }

    /** People are no pictures: who makes them, and the way the next one is turned, 0..8; below 0 as his frame says. */
    private Beasts people;
    private float heading = -1f;

    void people(Beasts all) {
        people = all;
    }

    void heading(float turned) {
        heading = turned;
    }

    private Frame[] frames = new Frame[64];

    /**
     * Adds to the alpha of the frame added last: past three it asks the
     * sprite shader for a bright rim round the figure (see Sprite.frag).
     */
    public int size() {
        return count;
    }

    /** What {@link #part} does to a picture: eats it away as fire does, the same with the fire out, or shows only the lower part. */
    public static final float BURNING = 2f, SCORCHED = 6f, RISING = 4f;

    /**
     * Shows only a part of the frame added last, which must gather snow
     * (Sprites.SCENERY) and lies over another that casts the shadow.
     *
     * @param how    {@link #BURNING}, {@link #SCORCHED} or {@link #RISING}
     * @param amount how much of it is gone, or for a rising one is there, 0..1
     */
    public void part(float how, float amount) {
        if (count > 0) {
            data[(count - 1) * 12 + 10] = how + Math.max(0.001f, Math.min(0.999f, amount));
        }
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
        if (bodies == null) {
            bodies = new Layer(false);
            shadows = new Layer(true);
        }
        if (castShadows) {
            shadows.flush();
        }
        bodies.flush();
    }

    /**
     * The bodies, or the shadows, of everything in the batch: one mesh to a
     * page. They lie on pages of their own, and all the shadows go in one or
     * two draws however many pages the bodies take.
     */
    private final class Layer {
        private final boolean shade;
        private Geometry[] geoms = new Geometry[0];
        private int[] capacity = new int[0], perPage = new int[0];
        private boolean[] fresh = new boolean[0];
        private FloatBuffer[] posBuf = new FloatBuffer[0], texBuf = new FloatBuffer[0], colBuf = new FloatBuffer[0];
        private FloatBuffer[] bendBuf = new FloatBuffer[0], fallBuf = new FloatBuffer[0];
        private IntBuffer[] idxBuf = new IntBuffer[0];

        Layer(boolean shade) {
            this.shade = shade;
        }

        private void size(int pages) {
            geoms = java.util.Arrays.copyOf(geoms, pages);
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

        void flush() {
            int pages = shade ? sprites.shadowPageCount() : sprites.pageCount();
            if (geoms.length < pages) {
                size(pages);
            }
            java.util.Arrays.fill(perPage, 0);
            for (int i = 0; i < count; i++) {
                int p = shade ? frames[i].shadowPage : frames[i].page;
                if (p >= 0 && !(shade && data[i * 12 + 10] > 0f)) {
                    perPage[p]++;
                }
            }
            for (int p = 0; p < pages; p++) {
                if (perPage[p] == 0) {
                    if (geoms[p] != null) {
                        geoms[p].setCullHint(com.jme3.scene.Spatial.CullHint.Always);
                    }
                    continue;
                }
                fill(p, perPage[p]);
            }
        }

        private void room(int p, int n) {
            if (capacity[p] < n) {
                // Grow with headroom so a growing crowd does not reallocate
                // native buffers every refresh.
                capacity[p] = Math.max(n, capacity[p] * 2);
                posBuf[p] = BufferUtils.createFloatBuffer(capacity[p] * 4 * 3);
                texBuf[p] = BufferUtils.createFloatBuffer(capacity[p] * 4 * 2);
                colBuf[p] = BufferUtils.createFloatBuffer(capacity[p] * 4 * 4);
                fallBuf[p] = shade ? BufferUtils.createFloatBuffer(capacity[p] * 4 * 4) : null;
                bendBuf[p] = sway ? BufferUtils.createFloatBuffer(capacity[p] * 4 * 2) : null;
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
        }

        private void fill(int p, int n) {
            room(p, n);
            // Filled as plain arrays and copied to the native buffers in one
            // go each: a put per float into a direct buffer was the bulk of
            // the cost of drawing a crowd.
            float[] ps = scratchPos, ts = scratchTex, cs = scratchCol, bs = scratchBend;
            float[] fs = scratchFall;
            int pi = 0, ti = 0, ci = 0, bi = 0, fi = 0;
            for (int i = 0; i < count; i++) {
                Frame f = frames[i];
                if ((shade ? f.shadowPage : f.page) != p || shade && data[i * 12 + 10] > 0f) {
                    continue;
                }
                int o = i * 12;
                float ax = data[o + 1], ay = data[o + 2], az = data[o + 3], s = data[o + 4];
                float l, r, bt, tp, fu0, fu1, fv0, fv1;
                if (shade) {
                    l = f.shadowLeft * s;
                    r = f.shadowRight * s;
                    bt = f.shadowBottom * s;
                    tp = f.shadowTop * s;
                    fu0 = f.su0;
                    fu1 = f.su1;
                    fv0 = f.sv0;
                    fv1 = f.sv1;
                } else {
                    l = f.left * s;
                    r = f.right * s;
                    bt = f.bottom * s;
                    tp = f.top * s;
                    fu0 = f.u0;
                    fu1 = f.u1;
                    fv0 = f.v0;
                    fv1 = f.v1;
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
                }
                float roll = data[o + 9], upright = 1f;
                float c = 1f, n1 = 0f;
                if (roll != 0f) {
                    c = (float) Math.cos(roll);
                    n1 = (float) Math.sin(roll);
                    upright = Math.max(0f, c);
                }
                for (int k = 0; k < 4; k++) {
                    float a = k == 0 || k == 3 ? l : r, b = k < 2 ? bt : tp;
                    float across = a * c + b * n1, up = b * c - a * n1;
                    pi = corner(ps, pi, ax, ay, az, across, up);
                    if (shade) {
                        fs[fi] = across;
                        fs[fi + 1] = up;
                        fs[fi + 2] = f.foot * s;
                        fs[fi + 3] = f.reach * s;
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
                    float phase = (float) ((ax * 12.9898 + az * 78.233) % 1.0) + limp;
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
                float part = data[o + 10];
                for (int k = 0; k < 4; k++) {
                    if (part > 0f) {
                        // How high up the picture this corner is, and what is to be left of it.
                        cg = k < 2 ? bt : tp;
                        cb = part;
                    }
                    cs[ci] = cr;
                    cs[ci + 1] = cg;
                    cs[ci + 2] = cb;
                    cs[ci + 3] = ca;
                    ci += 4;
                }
            }
            IntBuffer idx = idxBuf[p];
            idx.clear();
            idx.limit(n * 6);
            if (geoms[p] == null) {
                geoms[p] = new Geometry(name + (shade ? "-shadow-" : "-body-") + p, new Quads());
                geoms[p].setMaterial(sway ? sprites.swayMaterial(assets, p, shade) : sprites.material(assets, p, shade));
                if (sway) {
                    BENDING.add(geoms[p].getMaterial());
                }
                if (shade) {
                    geoms[p].setQueueBucket(RenderQueue.Bucket.Transparent);
                }
                node.attachChild(geoms[p]);
            }
            Quads m = (Quads) geoms[p].getMesh();
            boolean anew = fresh[p] || m.getBuffer(VertexBuffer.Type.Position) == null;
            put(m, anew, VertexBuffer.Type.Position, 3, posBuf[p], ps, pi);
            put(m, anew, VertexBuffer.Type.TexCoord, 2, texBuf[p], ts, ti);
            put(m, anew, VertexBuffer.Type.Color, 4, colBuf[p], cs, ci);
            if (anew) {
                m.setBuffer(VertexBuffer.Type.Index, 3, idx);
            } else {
                m.getBuffer(VertexBuffer.Type.Index).updateData(idx);
            }
            if (shade) {
                put(m, anew, VertexBuffer.Type.TexCoord3, 4, fallBuf[p], fs, fi);
            }
            if (sway) {
                put(m, anew, VertexBuffer.Type.TexCoord2, 2, bendBuf[p], bs, bi);
            }
            m.updateCounts();
            // The bound is taken from the corners just written; jMonkeyEngine
            // would walk the native buffer for it.
            m.fit(ps, pi);
            geoms[p].updateModelBound();
            geoms[p].setCullHint(com.jme3.scene.Spatial.CullHint.Inherit);
            fresh[p] = false;
        }
    }

    private static void put(Mesh m, boolean anew, VertexBuffer.Type type, int parts, FloatBuffer to, float[] from, int n) {
        to.clear();
        to.put(from, 0, n).flip();
        if (anew) {
            m.setBuffer(type, parts, to);
        } else {
            m.getBuffer(type).updateData(to);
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
