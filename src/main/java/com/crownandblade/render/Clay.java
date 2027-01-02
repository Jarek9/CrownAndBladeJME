package com.crownandblade.render;

import com.crownandblade.render.bake.V;
import com.jme3.scene.Mesh;
import com.jme3.scene.VertexBuffer;
import com.jme3.util.BufferUtils;
import java.nio.ByteBuffer;
import java.nio.ShortBuffer;
import java.util.Arrays;

/**
 * Builds living things for the Timber shader: rounded bodies and limbs, whose
 * corners are shared, so that a whole beast is small enough to keep one for
 * every moment of its walk.
 */
final class Clay {

    /** What colour a surface is at a point of it. */
    interface Paint {
        /**
         * @param ux {@code uy uz} where on the piece, as a direction from its middle; along a limb uz is 0..1
         * @param p  the point, {@code n} the way it looks
         */
        int at(double ux, double uy, double uz, V p, V n);
    }

    /** How far a surface stands out at a place on it, as a factor. */
    interface Relief {
        double at(double ux, double uy, double uz);
    }

    private float[] pos = new float[3000], nor = new float[3000], col = new float[4000], tex = new float[4000];
    private int[] idx = new int[6000];
    private int n, k;
    /** What its surfaces are made of, of Carpentry's kinds. */
    float kind = Carpentry.CAP + 0.4f;

    int corners() {
        return n;
    }

    int triangles() {
        return k / 3;
    }

    /** As it is given: colour already as the card takes it, wear, what it is made of, and how polished. */
    int raw(V p, V m, float red, float green, float blue, float worn, double u, double v, float kind, float over) {
        int at = corner(p, m, 0, u, v), j = at * 4;
        float lit = (float) (0.80 + 0.24 * m.y);
        col[j] = red * lit;
        col[j + 1] = green * lit;
        col[j + 2] = blue * lit;
        col[j + 3] = worn;
        tex[j + 2] = kind;
        tex[j + 3] = over;
        return at;
    }

    void clear() {
        n = k = 0;
    }

    void face(int a, int b, int c) {
        if (k + 3 > idx.length) {
            idx = Arrays.copyOf(idx, idx.length * 2);
        }
        idx[k++] = a;
        idx[k++] = b;
        idx[k++] = c;
    }

    private int corner(V p, V m, int rgb, double u, double v) {
        if ((n + 1) * 3 > pos.length) {
            pos = Arrays.copyOf(pos, pos.length * 2);
            nor = Arrays.copyOf(nor, nor.length * 2);
            col = Arrays.copyOf(col, col.length * 2);
            tex = Arrays.copyOf(tex, tex.length * 2);
        }
        int i = n * 3, j = n * 4;
        pos[i] = (float) p.x;
        pos[i + 1] = (float) p.y;
        pos[i + 2] = (float) p.z;
        nor[i] = (float) m.x;
        nor[i + 1] = (float) m.y;
        nor[i + 2] = (float) m.z;
        float[] c = Carpentry.dye(rgb, 1f);
        // What looks down lies in the shade of the rest.
        float lit = (float) (0.80 + 0.24 * m.y);
        col[j] = c[0] * lit;
        col[j + 1] = c[1] * lit;
        col[j + 2] = c[2] * lit;
        col[j + 3] = 0f;
        tex[j] = (float) u;
        tex[j + 1] = (float) v;
        tex[j + 2] = kind;
        tex[j + 3] = 9f;
        return n++;
    }

    void quads(int from, int round, int rings) {
        int need = k + round * rings * 6;
        if (need > idx.length) {
            idx = Arrays.copyOf(idx, need * 2);
        }
        for (int j = 0; j < rings; j++) {
            for (int e = 0; e < round; e++) {
                int a = from + j * (round + 1) + e, b = a + 1, d = a + round + 1, f = d + 1;
                idx[k++] = a;
                idx[k++] = d;
                idx[k++] = f;
                idx[k++] = a;
                idx[k++] = f;
                idx[k++] = b;
            }
        }
    }

    /** A ball drawn out along three ways square to one another. */
    void ball(V c, V ax, V ay, V az, int round, int rings, Paint paint) {
        ball(c, ax, ay, az, round, rings, paint, null);
    }

    void ball(V c, V ax, V ay, V az, int round, int rings, Paint paint, Relief relief) {
        int from = n;
        double lx = Math.max(1e-6, ax.dot(ax)), ly = Math.max(1e-6, ay.dot(ay)), lz = Math.max(1e-6, az.dot(az));
        for (int j = 0; j <= rings; j++) {
            double b = Math.PI * j / rings, sb = Math.sin(b), cb = Math.cos(b);
            for (int e = 0; e <= round; e++) {
                // Its poles lie fore and aft.
                double a = e % round * 2 * Math.PI / round, ux = Math.cos(a) * sb, uy = Math.sin(a) * sb, uz = cb, out = relief == null ? 1 : relief.at(ux, uy, uz);
                V m = ax.mul(ux / lx).add(ay, uy / ly).add(az, uz / lz).norm();
                if (relief != null) {
                    // Turned by how it rises to either side.
                    double d = 0.06, ra = relief.at(Math.cos(a + d) * sb, Math.sin(a + d) * sb, cb) - relief.at(Math.cos(a - d) * sb, Math.sin(a - d) * sb, cb), rb = relief.at(Math.cos(a) * Math.sin(b + d), Math.sin(a) * Math.sin(b + d), Math.cos(b + d)) - relief.at(Math.cos(a) * Math.sin(b - d), Math.sin(a) * Math.sin(b - d), Math.cos(b - d));
                    V ta = ax.mul(-Math.sin(a)).add(ay, Math.cos(a)).norm(), tb = ax.mul(Math.cos(a) * cb).add(ay, Math.sin(a) * cb).add(az, -sb).norm();
                    m = m.add(ta, -ra / (2 * d) * 0.9 * Math.min(1, sb * 3)).add(tb, -rb / (2 * d) * 0.9).norm();
                }
                V p = c.add(ax, ux * out).add(ay, uy * out).add(az, uz * out);
                corner(p, m, paint.at(ux, uy, uz, p, m), 0.12 * ux, 0.12 * uz);
            }
        }
        quads(from, round, rings);
    }

    /** A skin laid over bones; what paints it is told which way round from the back a point is, and in uz how far along, 0..1. */
    void skin(com.crownandblade.render.bake.Skin.Laid l, Paint paint) {
        int rings = l.net.length, round = l.net[0].length - 1, from = n;
        for (int j = 0; j < rings; j++) {
            for (int e = 0; e <= round; e++) {
                int a = e > 0 ? e - 1 : round - 1, b = e < round ? e + 1 : 1;
                V p = l.net[j][e], across = l.net[j][b].sub(l.net[j][a]), along = l.net[Math.min(rings - 1, j + 1)][e].sub(l.net[Math.max(0, j - 1)][e]), m = across.cross(along), out = p.sub(l.mid[j]);
                m = m.len() < 1e-10 ? (out.len() < 1e-6 ? V.UP : out.norm()) : m.norm();
                if (m.dot(out) < 0) {
                    m = m.mul(-1);
                }
                double ux = Math.sin(l.round[e]), uy = Math.cos(l.round[e]), t = l.along[j];
                int q = corner(p, m, paint.at(ux, uy, t, p, m), 0.12 * ux, 0.12 * (2 * t - 1)) * 4;
                for (int i = 0; i < 3; i++) {
                    col[q + i] *= (float) l.lit[j][e];
                }
            }
        }
        quads(from, round, rings - 1);
    }

    void ball(V c, double r, int round, int rings, Paint paint) {
        ball(c, V.of(r, 0, 0), V.of(0, r, 0), V.of(0, 0, r), round, rings, paint);
    }

    /** A limb from one point to another, rounded at both ends. */
    void limb(V a, V b, double ra, double rb, int round, Paint paint) {
        V way = b.sub(a);
        double len = way.len();
        way = len < 1e-6 ? V.UP : way.mul(1 / len);
        V side = (Math.abs(way.y) < 0.9 ? V.UP : V.of(0, 0, 1)).cross(way).norm(), other = way.cross(side).norm();
        double slope = len < 1e-6 ? 0 : (ra - rb) / len;
        double[][] rings = {{-1, 0}, {-0.62, 0.78}, {0, 1}, {1, 1}, {1.62, 0.78}, {2, 0}};
        int from = n;
        for (double[] q : rings) {
            boolean end = q[0] >= 1;
            double r = end ? rb : ra, out = q[0] < 0 ? q[0] * ra : q[0] > 1 ? (q[0] - 1) * rb : 0, t = end ? 1 : 0;
            V at = a.add(way, end ? len + out : out);
            for (int e = 0; e <= round; e++) {
                double w = e % round * 2 * Math.PI / round;
                V d = side.mul(Math.cos(w)).add(other, Math.sin(w)), m = d.mul(q[1]).add(way, (q[0] < 0 ? q[0] : q[0] > 1 ? q[0] - 1 : 0) + slope * q[1]).norm(), p = at.add(d, r * q[1]);
                corner(p, m, paint.at(Math.cos(w), Math.sin(w), t, p, m), 0.1 * Math.cos(w), 0.2 * t);
            }
        }
        quads(from, round, rings.length - 1);
    }

    Mesh mesh() {
        Mesh m = new Mesh();
        m.setBuffer(VertexBuffer.Type.Position, 3, BufferUtils.createFloatBuffer(Arrays.copyOf(pos, n * 3)));
        // Ways and hues take a part of the room they might: there are hundreds of these.
        ByteBuffer ways = BufferUtils.createByteBuffer(n * 4);
        for (int i = 0; i < n; i++) {
            for (int a = 0; a < 3; a++) {
                ways.put((byte) Math.round(Math.max(-1f, Math.min(1f, nor[i * 3 + a])) * 127f));
            }
            ways.put((byte) 0);
        }
        ways.flip();
        VertexBuffer way = new VertexBuffer(VertexBuffer.Type.Normal);
        way.setupData(VertexBuffer.Usage.Static, 4, VertexBuffer.Format.Byte, ways);
        way.setNormalized(true);
        m.setBuffer(way);
        ShortBuffer hues = BufferUtils.createShortBuffer(n * 4);
        for (int i = 0; i < n * 4; i++) {
            hues.put((short) Math.round(Math.max(-1f, Math.min(1f, col[i])) * 32767f));
        }
        hues.flip();
        VertexBuffer hue = new VertexBuffer(VertexBuffer.Type.Color);
        hue.setupData(VertexBuffer.Usage.Static, 4, VertexBuffer.Format.Short, hues);
        hue.setNormalized(true);
        m.setBuffer(hue);
        m.setBuffer(VertexBuffer.Type.TexCoord, 4, BufferUtils.createFloatBuffer(Arrays.copyOf(tex, n * 4)));
        if (n < 65536) {
            short[] small = new short[k];
            for (int i = 0; i < k; i++) {
                small[i] = (short) idx[i];
            }
            m.setBuffer(VertexBuffer.Type.Index, 3, BufferUtils.createShortBuffer(small));
        } else {
            m.setBuffer(VertexBuffer.Type.Index, 3, BufferUtils.createIntBuffer(Arrays.copyOf(idx, k)));
        }
        m.updateCounts();
        m.updateBound();
        return m;
    }
}
