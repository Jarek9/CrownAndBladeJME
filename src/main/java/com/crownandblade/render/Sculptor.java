package com.crownandblade.render;

import com.crownandblade.render.bake.Mat;
import com.crownandblade.render.bake.Raster;
import com.crownandblade.render.bake.V;
import com.crownandblade.render.bake.View;

/**
 * Takes what the painters of people and horses draw and makes it solid.
 *
 * A painter puts a figure together from balls, limbs, boxes and triangles and
 * hands them to a Raster. This one keeps the pieces instead of painting them,
 * so that whatever can be painted can stand in the world, in the same clothes
 * and the same poses. Everything is to be drawn for direction 0; here it is
 * turned to look along z.
 */
final class Sculptor extends Raster {

    /** What comes after these in Timber.frag: plain, then Mat.Grain in its order. */
    private static final float PLAIN = 29f, GRAINS = 30f;
    private static final V AHEAD = View.facing(0), LEFT = V.UP.cross(AHEAD).norm();

    private final Clay clay = new Clay();
    private final double[] tone = new double[3];
    /** World units to one of the painter's; the finest thing worth keeping, and how finely the round is cut. */
    private double least, fine;
    private int pieces, plain;

    Sculptor() {
        super(1, 1, 1, 0, 0);
    }

    /** @param level 0 from close by, 1 and 2 from farther off */
    Sculptor begin(int level) {
        clay.clear();
        pieces = 0;
        plain = level;
        least = level == 0 ? 0 : level == 1 ? 0.0165 : level == 2 ? 0.040 : 0.060;
        fine = level == 0 ? 0.78 : level == 1 ? 0.50 : level == 2 ? 0.34 : 0.10;
        grainFrom = null;
        grainSize = 1;
        return this;
    }

    Clay done() {
        return clay;
    }

    private static V own(V p) {
        return V.of(p.dot(LEFT), p.y, p.dot(AHEAD));
    }

    private int round(double r) {
        double n = r > 0.13 ? 18 : r > 0.07 ? 14 : r > 0.04 ? 11 : r > 0.02 ? 8 : r > 0.010 ? 6 : 4;
        return Math.max(4, (int) Math.round(n * fine));
    }

    private float own() {
        // Each piece a little different in its grain; never so near to one that it reads as the next kind.
        return 0.1f + 0.8f * (pieces * 0.618034f % 1f);
    }

    /** A corner at p, in the painter's own measures, looking along n. */
    private int put(V p, V n, Mat m, double u, double v, float kind) {
        if (m.paint != null) {
            m.paint.at(p.x, p.y, p.z, n.x, n.y, n.z, tone);
        } else {
            tone[0] = m.r;
            tone[1] = m.g;
            tone[2] = m.b;
        }
        if (m.team) {
            float k = (float) (Math.pow(tone[0], 1.2) * shaded);
            return clay.raw(own(p), own(n), k, k, k, -1f, u / grainSize, v / grainSize, kind, (float) m.spec);
        }
        // The painter's light is gentler than the one out here: paler, and a little less of a colour.
        double grey = (tone[0] + tone[1] + tone[2]) / 3;
        for (int i = 0; i < 3; i++) {
            tone[i] = Math.pow(Math.max(0, tone[i] + (grey - tone[i]) * 0.32), 0.80) * (m.spec > 0.3 ? 0.80 : 1);
        }
        return clay.raw(own(p), own(n), linear(tone[0]) * (float) shaded, linear(tone[1]) * (float) shaded, linear(tone[2]) * (float) shaded, m.emissive ? 1f : 0f, u / grainSize, v / grainSize, kind, (float) m.spec);
    }

    @Override
    public int plainness() {
        return plain;
    }

    @Override
    public void sheet(V[][] net, V[] mid, double[][] u, double[] v, double[][] lit, Mat m) {
        int rings = net.length, round = net[0].length - 1, from = clay.corners();
        float kind = kind(m);
        boolean closed = net[0][0].sub(net[0][round]).len() < 1e-6;
        for (int j = 0; j < rings; j++) {
            for (int e = 0; e <= round; e++) {
                int l = e > 0 ? e - 1 : closed ? round - 1 : 0, q = e < round ? e + 1 : closed ? 1 : round;
                V p = net[j][e], across = net[j][q].sub(net[j][l]), along = net[Math.min(rings - 1, j + 1)][e].sub(net[Math.max(0, j - 1)][e]), n = across.cross(along), out = p.sub(mid[j]);
                n = n.len() < 1e-10 ? (out.len() < 1e-6 ? V.UP : out.norm()) : n.norm();
                if (n.dot(out) < 0) {
                    n = n.mul(-1);
                }
                shaded = lit[j][e];
                put(p, n, m, u[j][e], v[j], kind);
            }
        }
        shaded = 1;
        clay.quads(from, round, rings - 1);
    }

    /** How much of the light reaches what is being put down. */
    private double shaded = 1;

    private static float linear(double c) {
        return Smoke.linear((float) Math.min(1, c));
    }

    private float kind(Mat m) {
        pieces++;
        return (m.grain == null ? PLAIN : GRAINS + m.grain.ordinal()) + own();
    }

    @Override
    public void sphere(V c, double r, Mat m) {
        ellipsoid(c, V.of(r, 0, 0), V.of(0, r, 0), V.of(0, 0, r), m);
    }

    @Override
    public void capsule(V a, V b, double ra, double rb, Mat m) {
        double most = Math.max(ra, rb);
        if (most <= 0) {
            return;
        }
        V way = b.sub(a);
        double len = way.len();
        if (most < least) {
            // Of what is thin only the long is left: a spear, a sword, a hoe; and not so thin that it comes and goes.
            if (len < 0.45 || fine < 0.2) {
                return;
            }
            double k = Math.max(1, least * 0.5 / most);
            most *= k;
            ra *= k;
            rb *= k;
        }
        if (len < 1e-5) {
            sphere(a, most, m);
            return;
        }
        float kind = kind(m);
        way = way.mul(1 / len);
        V side = grainFrom != null ? grainFrom.add(way, -grainFrom.dot(way)) : (Math.abs(way.y) < 0.9 ? V.UP : AHEAD).cross(way);
        side = side.len() < 1e-4 ? LEFT : side.norm();
        V other = way.cross(side).norm();
        int round = round(most), from = clay.corners();
        double slope = (ra - rb) / len;
        // Rings: along the limb from a, out from its middle, and the normal's share along it.
        double[][] rings = most < (fine < 0.4 ? 0.07 : fine < 0.7 ? 0.035 : 0.014) ? new double[][]{{-ra, 0, -1}, {0, ra, 0}, {len, rb, 0}, {len + rb, 0, 1}}
                : most < 0.05 || fine < 0.7 ? new double[][]{{-ra, 0, -1}, {-0.62 * ra, 0.78 * ra, -0.7}, {0, ra, 0}, {len, rb, 0}, {len + 0.62 * rb, 0.78 * rb, 0.7}, {len + rb, 0, 1}}
                : new double[][]{{-ra, 0, -1}, {-0.87 * ra, 0.5 * ra, -0.87}, {-0.5 * ra, 0.87 * ra, -0.5}, {0, ra, 0}, {len, rb, 0}, {len + 0.5 * rb, 0.87 * rb, 0.5}, {len + 0.87 * rb, 0.5 * rb, 0.87}, {len + rb, 0, 1}};
        for (double[] q : rings) {
            for (int e = 0; e <= round; e++) {
                double w = (e / (double) round - 0.5) * 2 * Math.PI, out = Math.sqrt(Math.max(0, 1 - q[2] * q[2]));
                V d = side.mul(Math.sin(w)).add(other, -Math.cos(w));
                if (e == 0 || e == round) {
                    d = other;
                }
                put(a.add(way, q[0]).add(d, q[1]), d.mul(out).add(way, q[2] + slope * out).norm(), m, w * most, q[0], kind);
            }
        }
        clay.quads(from, round, rings.length - 1);
    }

    @Override
    public void ellipsoid(V c, V a1, V a2, V a3, Mat m) {
        double l1 = a1.len(), l2 = a2.len(), l3 = a3.len(), most = Math.max(l1, Math.max(l2, l3));
        if (most < least || most <= 0) {
            return;
        }
        // What is spilt lies on the ground, not half in it.
        if (l2 < 0.01 && c.y < 0.02) {
            c = c.add(V.UP, 0.03);
        }
        float kind = kind(m);
        V n1 = a1.mul(1 / (l1 * l1)), n2 = a2.mul(1 / (l2 * l2)), n3 = a3.mul(1 / (l3 * l3));
        int round = round(most), rings = Math.max(fine < 0.2 ? 2 : 3, (round + 1) / 2), from = clay.corners();
        for (int j = 0; j <= rings; j++) {
            double b = Math.PI * j / rings, sb = j == 0 || j == rings ? 0 : Math.sin(b), cb = Math.cos(b);
            for (int e = 0; e <= round; e++) {
                double a = (e / (double) round - 0.5) * 2 * Math.PI, x = Math.sin(a) * sb, z = Math.cos(a) * sb;
                if (e == 0 || e == round) {
                    x = 0;
                }
                put(c.add(a1, x).add(a2, cb).add(a3, z), n1.mul(x).add(n2, cb).add(n3, z).norm(), m, a * (l1 + l3) * 0.5, -cb * l2, kind);
            }
        }
        clay.quads(from, round, rings);
    }

    @Override
    public void triangle(V p0, V p1, V p2, V n0, V n1, V n2, Mat m) {
        float kind = kind(m);
        V x = p1.sub(p0), y = p2.sub(p0);
        if (x.len() < 1e-7) {
            return;
        }
        x = x.norm();
        y = y.add(x, -y.dot(x));
        y = y.len() < 1e-7 ? V.UP : y.norm();
        int a = put(p0, n0, m, 0, 0, kind), b = put(p1, n1, m, p1.sub(p0).dot(x), 0, kind), c = put(p2, n2, m, p2.sub(p0).dot(x), p2.sub(p0).dot(y), kind);
        clay.face(a, b, c);
    }
}
