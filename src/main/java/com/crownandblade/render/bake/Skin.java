package com.crownandblade.render.bake;

/**
 * A hide drawn over what is under it: the bones and muscles are given as
 * limbs and balls, as they would be to a Raster, and the skin goes smoothly
 * from one to the next. It is laid in tubes along the body, the neck, the
 * head and each leg; as all of them lie on the same surface no seam is seen
 * where they meet.
 */
public final class Skin {

    /** A tube of skin as it was laid: its points ring after ring, the middle of each ring, how far round and down each is, and how much light reaches it. */
    public static final class Laid {
        public V[][] net;
        public V[] mid;
        public double[][] u, lit;
        public double[] v;
        /** Which way round each point of a ring is from the back, and how far along the line each ring, 0..1. */
        public double[] round, along;
    }

    /** How far the surface stands out at a place, as a factor: to the side, up, and along, 0..1. */
    public interface Relief {
        double at(double ux, double uy, double t);
    }

    /** What is drawn on, or null where only the skin itself is wanted; and how plain it may be. */
    private final Raster r;
    private final int plain;
    /** How far apart two things may be for the skin to go over the gap. */
    private final double soft;
    /** Limbs: both ends and both radii; balls: the middle, three axes as unit ways, and their lengths. */
    private final java.util.List<double[]> parts = new java.util.ArrayList<>();
    private double[][] near = new double[64][];
    private int many;

    /** @param plain as Raster.plainness */
    public Skin(int plain, double soft) {
        r = null;
        this.plain = plain;
        this.soft = soft;
    }

    Skin(Raster r, double soft) {
        this.r = r;
        plain = r.plainness();
        this.soft = soft;
    }

    public void capsule(V a, V b, double ra, double rb) {
        parts.add(new double[]{a.x, a.y, a.z, b.x - a.x, b.y - a.y, b.z - a.z, ra, rb});
    }

    public void sphere(V c, double rad) {
        capsule(c, c, rad, rad);
    }

    public void ellipsoid(V c, V a1, V a2, V a3) {
        double l1 = a1.len(), l2 = a2.len(), l3 = a3.len();
        parts.add(new double[]{c.x, c.y, c.z, a1.x / l1, a1.y / l1, a1.z / l1, a2.x / l2, a2.y / l2, a2.z / l2, a3.x / l3, a3.y / l3, a3.z / l3, l1, l2, l3});
    }

    /** How far a part is from a spot; less than nought within it. */
    private static double far(double[] q, double x, double y, double z) {
        x -= q[0];
        y -= q[1];
        z -= q[2];
        if (q.length == 8) {
            double bb = q[3] * q[3] + q[4] * q[4] + q[5] * q[5], h = bb < 1e-12 ? 0 : Math.max(0, Math.min(1, (x * q[3] + y * q[4] + z * q[5]) / bb));
            x -= q[3] * h;
            y -= q[4] * h;
            z -= q[5] * h;
            return Math.sqrt(x * x + y * y + z * z) - (q[6] + (q[7] - q[6]) * h);
        }
        double a = (x * q[3] + y * q[4] + z * q[5]) / q[12], b = (x * q[6] + y * q[7] + z * q[8]) / q[13], c = (x * q[9] + y * q[10] + z * q[11]) / q[14];
        double k0 = Math.sqrt(a * a + b * b + c * c);
        a /= q[12];
        b /= q[13];
        c /= q[14];
        double k1 = Math.sqrt(a * a + b * b + c * c);
        // Deep inside something long the sum thinks the surface farther than it is.
        double least = -Math.min(q[12], Math.min(q[13], q[14]));
        return k1 < 1e-9 ? least : Math.max(least, k0 * (k0 - 1) / k1);
    }

    /** What can matter within so far of a spot. */
    private void about(V c, double reach) {
        many = 0;
        if (near.length < parts.size()) {
            near = new double[parts.size()][];
        }
        for (double[] q : parts) {
            if (far(q, c.x, c.y, c.z) < reach + soft) {
                near[many++] = q;
            }
        }
    }

    private double deep(double x, double y, double z) {
        double d = 1e3;
        for (int i = 0; i < many; i++) {
            double e = far(near[i], x, y, z), h = Math.max(0, soft - Math.abs(d - e));
            d = Math.min(d, e) - h * h * 0.25 / soft;
        }
        return d;
    }

    /** The spot of the skin nearest to one near it, and so far off it. */
    public V onto(V q, double off) {
        about(q, 0.25);
        double e = 0.004;
        for (int k = 0; k < 3; k++) {
            double d = deep(q.x, q.y, q.z);
            V n = V.of(deep(q.x + e, q.y, q.z) - d, deep(q.x, q.y + e, q.z) - d, deep(q.x, q.y, q.z + e) - d);
            if (n.len() < 1e-9) {
                break;
            }
            q = q.add(n.norm(), off - d);
        }
        return q;
    }

    /** A strap from one spot to another, lying on the skin all the way. */
    void strap(V a, V b, double thick, Mat m) {
        int n = plain == 0 ? 5 : plain == 1 ? 3 : 1;
        V last = onto(a, thick * 0.35);
        for (int k = 1; k <= n; k++) {
            V next = onto(a.lerp(b, k / (double) n), thick * 0.35);
            r.capsule(last, next, thick, thick, m);
            last = next;
        }
    }

    private static V between(V[] p, double t) {
        int i = Math.max(0, Math.min(p.length - 2, (int) t));
        double f = t - i;
        V a = p[Math.max(0, i - 1)], b = p[i], c = p[i + 1], d = p[Math.min(p.length - 1, i + 2)];
        V m0 = c.sub(a).mul(0.5), m1 = d.sub(b).mul(0.5);
        double f2 = f * f, f3 = f2 * f;
        return b.mul(2 * f3 - 3 * f2 + 1).add(m0, f3 - 2 * f2 + f).add(c, 3 * f2 - 2 * f3).add(m1, f3 - f2);
    }

    /**
     * Lays the skin along a line through the middle of a part of the body.
     *
     * @param up     which way the back of it is; the seam runs along the other side
     * @param reach  how far from the line the surface can be: what is farther belongs to another part
     * @param rings  how many rings of it, and {@code round} how many points to each, from close by
     * @param shut   whether it is closed at the one end, and {@code ended} at the other
     */
    void lay(V[] line, V up, double reach, int rings, int round, boolean shut, boolean ended, Mat m) {
        Laid l = laid(line, up, reach, rings, round, shut, ended, null);
        r.sheet(l.net, l.mid, l.u, l.v, l.lit, m);
    }

    /** The same, for somebody else to draw; {@code relief} may be null. */
    public Laid laid(V[] line, V up, double reach, int rings, int round, boolean shut, boolean ended, Relief relief) {
        double less = plain == 0 ? 1 : plain == 1 ? 0.62 : plain == 2 ? 0.42 : 0.28;
        rings = Math.max(line.length > 3 ? 5 : 2, (int) Math.round(rings * less));
        round = Math.max(4, (int) Math.round(round * less));
        int cap = plain == 0 ? 4 : plain == 1 ? 3 : 2, before = shut ? cap : 0, after = ended ? cap : 0, all = before + rings + 1 + after;
        V[][] net = new V[all][round + 1];
        V[] mid = new V[all];
        double[][] u = new double[all][round + 1], lit = new double[all][round + 1];
        double[] v = new double[all];
        for (int j = 0; j < all; j++) {
            double t = Math.max(0, Math.min(rings, j - before)) / (double) rings * (line.length - 1);
            V c = between(line, t), way = between(line, Math.min(line.length - 1, t + 0.05)).sub(between(line, Math.max(0, t - 0.05))).norm();
            // At the ends the same middle looks out farther and farther along the line.
            double over = j < before ? (before - j) / (double) before : j > before + rings ? -(j - before - rings) / (double) after : 0;
            double ca = Math.cos(over * Math.PI / 2), sa = -Math.sin(over * Math.PI / 2);
            V top = up.sub(way.mul(up.dot(way)));
            top = top.len() < 1e-3 ? (Math.abs(way.y) < 0.9 ? V.UP.cross(way).norm() : V.of(1, 0, 0).cross(way).norm()) : top.norm();
            V aside = way.cross(top);
            about(c, reach);
            mid[j] = c.add(way, sa * 0.02);
            v[j] = j == 0 ? 0 : v[j - 1] + (over == 0 ? c.sub(between(line, Math.max(0, t - (line.length - 1.0) / rings))).len() : 0.03);
            for (int e = 0; e < round; e++) {
                double a = (e / (double) round - 0.5) * 2 * Math.PI;
                V d = top.mul(Math.cos(a) * ca).add(aside, Math.sin(a) * ca).add(way, sa);
                double out = 0;
                for (int k = 0; k < 10 && out < reach * 1.5; k++) {
                    double q = deep(c.x + d.x * out, c.y + d.y * out, c.z + d.z * out);
                    out -= q;
                    if (Math.abs(q) < 5e-4) {
                        break;
                    }
                }
                out = Math.max(0.004, Math.min(reach, out));
                if (relief != null) {
                    out *= relief.at(Math.sin(a) * ca, Math.cos(a) * ca, t / (line.length - 1));
                }
                net[j][e] = c.add(d, out);
                u[j][e] = a * 0.15;
                // Between two muscles, and where a leg meets the belly, less light comes.
                double q = 0.045, open = plain > 1 ? 1 : deep(c.x + d.x * (out + q), c.y + d.y * (out + q), c.z + d.z * (out + q)) / q;
                lit[j][e] = 0.66 + 0.34 * Math.max(0, Math.min(1, open * 1.1));
            }
            net[j][round] = net[j][0];
            u[j][round] = Math.PI * 0.15;
            lit[j][round] = lit[j][0];
        }
        Laid l = new Laid();
        l.net = net;
        l.mid = mid;
        l.u = u;
        l.v = v;
        l.lit = lit;
        l.round = new double[round + 1];
        for (int e = 0; e <= round; e++) {
            l.round[e] = (e / (double) round - 0.5) * 2 * Math.PI;
        }
        l.along = new double[all];
        for (int j = 0; j < all; j++) {
            l.along[j] = Math.max(0, Math.min(rings, j - before)) / (double) rings;
        }
        return l;
    }
}
