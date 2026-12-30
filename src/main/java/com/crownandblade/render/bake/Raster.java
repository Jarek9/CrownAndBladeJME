package com.crownandblade.render.bake;

import java.util.ArrayList;
import java.util.List;

/**
 * A tiny software renderer that turns solid primitives into one sprite frame.
 *
 * This is how Red Alert's infantry were made: simple 3D figures rendered from
 * the game's own camera into bitmaps, so on screen they are flat but have real
 * light, real volume and real motion. Here the figures are built from spheres,
 * swept capsules, ellipsoids and triangles, rendered with a depth buffer at
 * several samples per pixel, inked along silhouettes and creases, and given a
 * soft ground shadow cast from the same sun.
 *
 * Projection is the battle camera's: orthographic, fixed, never rotating. A
 * pixel therefore stands for a ray along the view axis, and every primitive
 * here is intersected with those rays analytically - no tessellation, so a
 * head is perfectly round at any size.
 */
public final class Raster {

    /** Samples per pixel along each axis. */
    private static final int SS = 3;

    /** Depth jump, in world units, that counts as one part in front of another. */
    private static final double CREASE_DEPTH = 0.16;

    private static final double SILHOUETTE_INK = 0.38;
    private static final double CREASE_INK = 0.66;

    /** Darkness of the ground shadow at full cover. */
    private static final double SHADOW_STRENGTH = 0.46;

    private static final V R = View.RIGHT;
    private static final V U = View.UP;
    private static final V T = View.TOWARD;
    private static final V L = View.SUN;
    private static final V HALF = View.SUN.add(View.TOWARD).norm();

    public final int width, height;
    public final double scale;
    /** Pixel position, in final pixels, where the model origin lands. */
    public final double originX, originY;

    private final int sw, sh;
    private final float[] depth;
    /**
     * Stands out of doors all winter: the faction mask, which nothing of the
     * kind has a use for, then says how readily each pixel gathers snow -
     * 1 a level ledge, white with the first fall, 0 a wall or the underside
     * of a bough. The shader lays the snow on by it (Sprite.frag).
     */
    public boolean weathered;

    /**
     * Drawn as it stands deep in winter, the snow painted on: for what wears
     * a faction's colours, and so has no room for how snow lies on it.
     */
    public boolean snowed;
    /** Everything above this height has been in a fire, and is the blacker the higher; nought for nothing. */
    public double scorch;

    private final float[] red, green, blue, team;
    private final boolean[] covered;

    /** Everything that throws a shadow, a few numbers each, end to end. */
    private final Numbers sphereOccluders, capsuleOccluders, ellipsoidOccluders, triangleOccluders;

    /** The part of the canvas drawn on so far, in samples; the rest is never looked at. */
    private int dx0 = Integer.MAX_VALUE, dy0 = Integer.MAX_VALUE, dx1 = -1, dy1 = -1;

    /** {@link #planeA} of every column of samples. */
    private final double[] columns;

    /**
     * Canvases kept from one frame to the next. There are tens of thousands
     * of frames to a set, and clearing new megabytes for each, and picking
     * them up again after, took as long as the drawing did.
     */
    private static final class Canvas {
        float[] depth = {}, red, green, blue, team, dark;
        boolean[] covered, mask = {};
        int[] owner, tries;
        double[] columns = {}, alpha = {}, cover;
        int[] tint;
        final Numbers spheres = new Numbers(), capsules = new Numbers(), ellipsoids = new Numbers(), triangles = new Numbers();
        boolean taken;

        void fit(int samples, int width) {
            if (depth.length > 2_000_000 && depth.length > samples * 1.6) {
                // What is left is smaller, and the room is wanted: for others' canvases, then for the pictures.
                depth = new float[0];
            }
            if (depth.length < samples) {
                depth = new float[samples];
                red = new float[samples];
                green = new float[samples];
                blue = new float[samples];
                team = new float[samples];
                dark = new float[samples];
                covered = new boolean[samples];
                owner = new int[samples];
                java.util.Arrays.fill(depth, Float.NEGATIVE_INFINITY);
                tries = null;
            }
            if (columns.length < width) {
                columns = new double[width];
            }
            spheres.size = 0;
            capsules.size = 0;
            ellipsoids.size = 0;
            triangles.size = 0;
        }

        /** Which sphere of a sweep shows where; -1 all over between sweeps. */
        int[] tried() {
            if (tries == null) {
                tries = new int[depth.length];
                java.util.Arrays.fill(tries, -1);
            }
            return tries;
        }

        void fitPixels(int pixels) {
            if (alpha.length < pixels) {
                alpha = new double[pixels];
                cover = new double[pixels];
                tint = new int[pixels];
                mask = new boolean[pixels * 4];
            }
            java.util.Arrays.fill(alpha, 0, pixels, 0.0);
        }
    }

    /** A growing row of numbers. */
    private static final class Numbers {
        double[] at = new double[1024];
        int size;

        /** Makes room for {@code n} more and returns where they start. */
        int more(int n) {
            if (size + n > at.length) {
                at = java.util.Arrays.copyOf(at, at.length * 2);
            }
            int start = size;
            size += n;
            return start;
        }
    }

    private static final ThreadLocal<Canvas> KEPT = ThreadLocal.withInitial(Canvas::new);

    /** Bytes a canvas takes for each unit of model area seen at a scale of one. */
    public static final double BYTES = 33.0 * SS * SS;

    /** Lets go of what this thread kept, once the last frame is drawn. */
    public static void forget() {
        KEPT.remove();
    }

    private final Canvas canvas;

    /** When false, primitives are drawn but cast no ground shadow. */
    public boolean castShadow = true;

    /** Ink strength multiplier; buildings take a lighter line than people. */
    public double ink = 1.0;

    /** Width of the lines at outlines and creases, in samples: three to a pixel. */
    public int inkReach = 2;

    /**
     * Width, in final pixels, of a dark contour drawn just outside the
     * silhouette; 0 for none. This is the line Stronghold and Age of Empires
     * put round every unit: it survives being shrunk on screen where an
     * inner line does not, and it keeps a man readable against any ground.
     */
    public double outline = 0.0;

    /**
     * Harder light: less fill, more sun, so a figure has a lit side and a
     * shadow side even at forty pixels tall rather than one flat pastel.
     */
    public boolean punch = false;

    public Raster(int width, int height, double scale, double originX, double originY) {
        this.width = width;
        this.height = height;
        this.scale = scale;
        this.originX = originX;
        this.originY = originY;
        this.sw = width * SS;
        this.sh = height * SS;
        int n = sw * sh;
        // One canvas to a thread; a second frame begun before the first is
        // resolved gets its own.
        Canvas c = KEPT.get();
        canvas = c.taken ? new Canvas() : c;
        canvas.taken = true;
        canvas.fit(n, sw);
        depth = canvas.depth;
        red = canvas.red;
        green = canvas.green;
        blue = canvas.blue;
        team = canvas.team;
        covered = canvas.covered;
        sphereOccluders = canvas.spheres;
        capsuleOccluders = canvas.capsules;
        ellipsoidOccluders = canvas.ellipsoids;
        triangleOccluders = canvas.triangles;
        columns = canvas.columns;
        for (int sx = 0; sx < sw; sx++) {
            columns[sx] = planeA(sx);
        }
    }

    /** Hands the canvas back, wiped where it was drawn on: nothing more can be drawn on this frame. */
    private void release() {
        for (int sy = dy0; sy <= dy1; sy++) {
            java.util.Arrays.fill(depth, sy * sw + dx0, sy * sw + dx1 + 1, Float.NEGATIVE_INFINITY);
            java.util.Arrays.fill(covered, sy * sw + dx0, sy * sw + dx1 + 1, false);
        }
        canvas.taken = false;
    }

    private void drawnOn(int x0, int y0, int x1, int y1) {
        dx0 = Math.min(dx0, x0);
        dy0 = Math.min(dy0, y0);
        dx1 = Math.max(dx1, x1);
        dy1 = Math.max(dy1, y1);
    }

    private final java.util.List<V[]> glass = new java.util.ArrayList<>();

    /** Notes a window, corners in order; {@code out} is the way it faces. */
    public void pane(V a, V b, V c, V d, V out) {
        glass.add(new V[]{a, b, c, d, out});
    }

    /** The part of the canvas that is wanted, in samples; none for all of it. */
    private int[] wanted;

    /** Notes a point that is to be in the finished picture with {@code room} round it: once any is noted, the rest is not worked out. */
    public void want(V p, double room) {
        int x0 = toSX(p.dot(R) - room), x1 = toSX(p.dot(R) + room), ya = toSY(p.dot(U) - room), yb = toSY(p.dot(U) + room);
        int y0 = Math.min(ya, yb), y1 = Math.max(ya, yb);
        if (wanted == null) {
            wanted = new int[]{x0, y0, x1, y1};
            return;
        }
        wanted[0] = Math.min(wanted[0], x0);
        wanted[1] = Math.min(wanted[1], y0);
        wanted[2] = Math.max(wanted[2], x1);
        wanted[3] = Math.max(wanted[3], y1);
    }

    /** The sill of the front door, on the ground, and the way it faces; null when there is none. */
    public V sill, sillOut;

    /** The windows noted that nothing drawn hides; see Sprites.panes. The frame is done with after. */
    public float[][] panes() {
        java.util.List<float[]> seen = new java.util.ArrayList<>();
        for (V[] g : glass) {
            V mid = g[0].lerp(g[2], 0.5);
            if (g[4].dot(T) < 0.15) {
                continue;
            }
            int sx = toSX(mid.dot(R)), sy = toSY(mid.dot(U));
            if (sx < 0 || sy < 0 || sx >= sw || sy >= sh || depth[sy * sw + sx] > mid.dot(T) + 0.12) {
                continue;
            }
            float[] p = new float[12];
            for (int i = 0; i < 4; i++) {
                p[i * 2] = (float) g[i].dot(R);
                p[i * 2 + 1] = (float) g[i].dot(U);
            }
            p[8] = (float) mid.x;
            p[9] = (float) mid.z;
            p[10] = (float) g[4].x;
            p[11] = (float) g[4].z;
            seen.add(p);
        }
        release();
        return seen.toArray(new float[0][]);
    }

    /**
     * A canvas that fits everything inside the given model-space box, plus
     * its shadow, at the given scale.
     */
    public static Raster fitting(double halfX, double minY, double maxY, double halfZ, double scale) {
        double minSX = Double.MAX_VALUE, maxSX = -Double.MAX_VALUE;
        double minSY = Double.MAX_VALUE, maxSY = -Double.MAX_VALUE;
        for (int i = 0; i < 8; i++) {
            V p = new V((i & 1) == 0 ? -halfX : halfX, (i & 2) == 0 ? minY : maxY,
                    (i & 4) == 0 ? -halfZ : halfZ);
            for (int s = 0; s < 2; s++) {
                V q = s == 0 ? p : p.add(L, -p.y / L.y);
                double a = q.dot(R);
                double b = q.dot(U);
                minSX = Math.min(minSX, a);
                maxSX = Math.max(maxSX, a);
                minSY = Math.min(minSY, b);
                maxSY = Math.max(maxSY, b);
            }
        }
        int w = (int) Math.ceil((maxSX - minSX) * scale) + 4;
        int h = (int) Math.ceil((maxSY - minSY) * scale) + 4;
        return new Raster(w, h, scale, -minSX * scale + 2, maxSY * scale + 2);
    }

    // ------------------------------------------------------------ mapping

    private double planeA(int sx) {
        return ((sx + 0.5) / SS - originX) / scale;
    }

    private double planeB(int sy) {
        return (originY - (sy + 0.5) / SS) / scale;
    }

    private int toSX(double a) {
        return (int) Math.floor((originX + a * scale) * SS);
    }

    private int toSY(double b) {
        return (int) Math.floor((originY - b * scale) * SS);
    }

    // --------------------------------------------------------- primitives

    public void sphere(V c, double r, Mat m) {
        sweep(c, c, r, r, 0, m);
    }

    /**
     * A limb: a sphere swept from a to b, its radius blending from ra to rb.
     *
     * Along a pixel's ray the surface of the sphere that has got to t stands
     * at w0 + t * uw + sqrt(q(t)), where q is a quadratic in t. That is a
     * hump with one top, found at a stroke: no need to try sphere after
     * sphere, of which a long thin limb had hundreds.
     */
    public void capsule(V a, V b, double ra, double rb, Mat m) {
        double ux = b.x - a.x, uy = b.y - a.y, uz = b.z - a.z, dr = rb - ra;
        double ua = ux * R.x + uy * R.y + uz * R.z, ub = ux * U.x + uy * U.y + uz * U.z, uw = ux * T.x + uy * T.y + uz * T.z;
        double qa = dr * dr - ua * ua - ub * ub;
        if (qa > -1e-7 || qa > -0.02 * (ua * ua + ub * ub + uw * uw) || Math.min(ra, rb) <= 0) {
            // Seen end on, or the one end hiding all the rest.
            double len = Math.sqrt(ux * ux + uy * uy + uz * uz);
            double step = Math.max(0.004, Math.min(ra, rb) * 0.42);
            sweep(a, b, ra, rb, Math.max(1, (int) Math.ceil(len / step)), m);
            return;
        }
        double a0 = a.x * R.x + a.y * R.y + a.z * R.z, b0 = a.x * U.x + a.y * U.y + a.z * U.z, w0 = a.x * T.x + a.y * T.y + a.z * T.z;
        double most = Math.max(ra, rb);
        int x0 = Math.max(0, toSX(Math.min(a0 - ra, a0 + ua - rb))), x1 = Math.min(sw - 1, toSX(Math.max(a0 + ra, a0 + ua + rb)) + 1);
        int y0 = Math.max(0, toSY(Math.max(b0 + ra, b0 + ub + rb))), y1 = Math.min(sh - 1, toSY(Math.min(b0 - ra, b0 + ub - rb)) + 1);
        if (castShadow) {
            int o = capsuleOccluders.more(8);
            double[] at = capsuleOccluders.at;
            put(at, o, a);
            at[o + 3] = ra;
            put(at, o + 4, b);
            at[o + 7] = rb;
        }
        if (x1 < x0 || y1 < y0) {
            return;
        }
        drawnOn(x0, y0, x1, y1);
        Round g = m.grain == null ? null : round(a, b);
        double inv = 1 / qa, spread = uw / Math.sqrt(qa * (qa - uw * uw));
        for (int sy = y0; sy <= y1; sy++) {
            double pb = planeB(sy), dy = pb - b0;
            // Only so much of the limb can reach this row, and only so far to either side.
            double t0 = 0, t1 = 1;
            if (Math.abs(ub) > 1e-9) {
                double p = (dy - most) / ub, q = (dy + most) / ub;
                t0 = Math.max(0, Math.min(p, q));
                t1 = Math.min(1, Math.max(p, q));
                if (t0 > t1) {
                    continue;
                }
            }
            int from = Math.max(x0, toSX(a0 + Math.min(ua * t0, ua * t1) - most)), to = Math.min(x1, toSX(a0 + Math.max(ua * t0, ua * t1) + most) + 1);
            int row = sy * sw;
            for (int sx = from; sx <= to; sx++) {
                double dx = columns[sx] - a0;
                double half = ra * dr + dx * ua + dy * ub, qc = ra * ra - dx * dx - dy * dy;
                double k = qc - half * half * inv;
                if (k <= 0) {
                    continue;
                }
                double t = -half * inv + spread * Math.sqrt(k);
                t = t < 0 ? 0 : t > 1 ? 1 : t;
                double q = qc + t * (2 * half + t * qa);
                if (q <= 0) {
                    continue;
                }
                double dz = Math.sqrt(q), z = w0 + t * uw + dz;
                int i = row + sx;
                if (z <= depth[i]) {
                    continue;
                }
                double r = ra + dr * t, ex = dx - t * ua, ey = dy - t * ub, by = 1 / r;
                double nx = (ex * R.x + ey * U.x + dz * T.x) * by;
                double ny = (ex * R.y + ey * U.y + dz * T.y) * by;
                double nz = (ex * R.z + ey * U.z + dz * T.z) * by;
                if (g != null) {
                    double px = a.x + ux * t + nx * r, py = a.y + uy * t + ny * r, pz = a.z + uz * t + nz * r;
                    grainU = turn(nx * g.rx + ny * g.ry + nz * g.rz, nx * g.qx + ny * g.qy + nz * g.qz) * r;
                    grainV = (px - a.x) * g.lx + (py - a.y) * g.ly + (pz - a.z) * g.lz;
                }
                write(i, z, nx, ny, nz, m);
            }
        }
    }

    /** The ways round a swept piece, measured from its near side, and along it from its start. */
    private static final class Round {
        double lx, ly, lz, rx, ry, rz, qx, qy, qz;
    }

    private Round round(V a, V b) {
        V along = b.sub(a);
        along = along.len() < 1e-6 ? V.UP : along.norm();
        V round = along.cross(V.of(0.31, 0.12, 0.94));
        if (grainFrom != null) {
            round = grainFrom.add(along, -grainFrom.dot(along));
        }
        round = round.len() < 0.05 ? along.cross(V.of(1, 0, 0)).norm() : round.norm();
        V third = along.cross(round);
        Round g = new Round();
        g.lx = along.x;
        g.ly = along.y;
        g.lz = along.z;
        g.rx = round.x;
        g.ry = round.y;
        g.rz = round.z;
        g.qx = third.x;
        g.qy = third.y;
        g.qz = third.z;
        return g;
    }

    /** atan2, to a hundred thousandth: it only says where in a weave a point is, and the exact one took an eighth of the bake. */
    private static double turn(double y, double x) {
        double ax = Math.abs(x), ay = Math.abs(y);
        if (ax + ay < 1e-12) {
            return 0;
        }
        boolean steep = ay > ax;
        double q = steep ? ax / ay : ay / ax, s = q * q;
        double r = ((((((0.0028662257 * s - 0.0161657367) * s + 0.0429096138) * s - 0.0752896400) * s
                + 0.1065626393) * s - 0.1420889944) * s + 0.1999355085) * s - 0.3333314528;
        r = r * s * q + q;
        r = steep ? Math.PI / 2 - r : r;
        r = x < 0 ? Math.PI - r : r;
        return y < 0 ? -r : r;
    }

    /**
     * Spheres 0..n from a to b. Neighbours hide most of each other, so they
     * are first sorted out by depth alone, and only what is left showing is
     * coloured.
     */
    private void sweep(V a, V b, double ra, double rb, int n, Mat m) {
        int[] owner = canvas.tried();
        int bx0 = Integer.MAX_VALUE, by0 = Integer.MAX_VALUE, bx1 = -1, by1 = -1;
        for (int k = 0; k <= n; k++) {
            double t = n == 0 ? 0 : k / (double) n;
            double r = ra + (rb - ra) * t;
            if (r <= 0) {
                continue;
            }
            double px = a.x + (b.x - a.x) * t, py = a.y + (b.y - a.y) * t, pz = a.z + (b.z - a.z) * t;
            double ca = px * R.x + py * R.y + pz * R.z;
            double cb = px * U.x + py * U.y + pz * U.z;
            double cd = px * T.x + py * T.y + pz * T.z;
            int x0 = Math.max(0, toSX(ca - r)), x1 = Math.min(sw - 1, toSX(ca + r) + 1);
            int y0 = Math.max(0, toSY(cb + r)), y1 = Math.min(sh - 1, toSY(cb - r) + 1);
            double rr = r * r;
            for (int sy = y0; sy <= y1; sy++) {
                double dy = planeB(sy) - cb;
                double dy2 = dy * dy;
                int row = sy * sw;
                for (int sx = x0; sx <= x1; sx++) {
                    double dx = columns[sx] - ca;
                    double d2 = dx * dx + dy2;
                    if (d2 >= rr) {
                        continue;
                    }
                    double z = cd + Math.sqrt(rr - d2);
                    int i = row + sx;
                    if (z <= depth[i]) {
                        continue;
                    }
                    depth[i] = (float) z;
                    owner[i] = k;
                }
            }
            bx0 = Math.min(bx0, x0);
            by0 = Math.min(by0, y0);
            bx1 = Math.max(bx1, x1);
            by1 = Math.max(by1, y1);
            if (castShadow) {
                int o = sphereOccluders.more(4);
                double[] at = sphereOccluders.at;
                at[o] = px;
                at[o + 1] = py;
                at[o + 2] = pz;
                at[o + 3] = r;
            }
        }
        if (bx1 < bx0 || by1 < by0) {
            return;
        }
        drawnOn(bx0, by0, bx1, by1);
        // Round the piece is measured from its near side, along it from its start.
        Round g = m.grain == null ? null : round(a, b);
        int k = -1;
        double r = 0, px = 0, py = 0, pz = 0, ca = 0, cb = 0, cd = 0;
        for (int sy = by0; sy <= by1; sy++) {
            double pb = planeB(sy);
            int row = sy * sw;
            for (int sx = bx0; sx <= bx1; sx++) {
                int i = row + sx;
                int own = owner[i];
                if (own < 0) {
                    continue;
                }
                owner[i] = -1;
                if (own != k) {
                    k = own;
                    double t = n == 0 ? 0 : k / (double) n;
                    r = ra + (rb - ra) * t;
                    px = a.x + (b.x - a.x) * t;
                    py = a.y + (b.y - a.y) * t;
                    pz = a.z + (b.z - a.z) * t;
                    ca = px * R.x + py * R.y + pz * R.z;
                    cb = px * U.x + py * U.y + pz * U.z;
                    cd = px * T.x + py * T.y + pz * T.z;
                }
                double dx = columns[sx] - ca, dy = pb - cb;
                double dz = Math.sqrt(r * r - (dx * dx + dy * dy));
                double nx = (dx * R.x + dy * U.x + dz * T.x) / r;
                double ny = (dx * R.y + dy * U.y + dz * T.y) / r;
                double nz = (dx * R.z + dy * U.z + dz * T.z) / r;
                if (g != null) {
                    grainU = turn(nx * g.rx + ny * g.ry + nz * g.rz, nx * g.qx + ny * g.qy + nz * g.qz) * r;
                    grainV = (px + nx * r - a.x) * g.lx + (py + ny * r - a.y) * g.ly + (pz + nz * r - a.z) * g.lz;
                }
                write(i, cd + dz, nx, ny, nz, m);
            }
        }
    }

    public void capsule(V a, V b, double r, Mat m) {
        capsule(a, b, r, r, m);
    }

    /**
     * Ellipsoid with three orthogonal semi-axes, each given as a vector.
     */
    public void ellipsoid(V c, V a1, V a2, V a3, Mat m) {
        double ex = Math.sqrt(sq(a1.dot(R)) + sq(a2.dot(R)) + sq(a3.dot(R)));
        double ey = Math.sqrt(sq(a1.dot(U)) + sq(a2.dot(U)) + sq(a3.dot(U)));
        double ca = c.dot(R), cb = c.dot(U);
        int x0 = Math.max(0, toSX(ca - ex)), x1 = Math.min(sw - 1, toSX(ca + ex) + 1);
        int y0 = Math.max(0, toSY(cb + ey)), y1 = Math.min(sh - 1, toSY(cb - ey) + 1);

        double l1 = a1.dot(a1), l2 = a2.dot(a2), l3 = a3.dot(a3);
        double d1 = T.dot(a1) / l1, d2 = T.dot(a2) / l2, d3 = T.dot(a3) / l3;
        double qa = d1 * d1 + d2 * d2 + d3 * d3;
        double n1 = Math.sqrt(l1), n2 = Math.sqrt(l2), i1 = 1 / l1, i2 = 1 / l2, i3 = 1 / l3;

        if (x1 >= x0 && y1 >= y0) {
            drawnOn(x0, y0, x1, y1);
        }
        for (int sy = y0; sy <= y1; sy++) {
            double b = planeB(sy);
            for (int sx = x0; sx <= x1; sx++) {
                double a = columns[sx];
                double ox = a * R.x + b * U.x - c.x;
                double oy = a * R.y + b * U.y - c.y;
                double oz = a * R.z + b * U.z - c.z;
                double q1 = (ox * a1.x + oy * a1.y + oz * a1.z) * i1;
                double q2 = (ox * a2.x + oy * a2.y + oz * a2.z) * i2;
                double q3 = (ox * a3.x + oy * a3.y + oz * a3.z) * i3;
                double qb = 2 * (q1 * d1 + q2 * d2 + q3 * d3);
                double qc = q1 * q1 + q2 * q2 + q3 * q3 - 1;
                double disc = qb * qb - 4 * qa * qc;
                if (disc < 0) {
                    continue;
                }
                double t = (-qb + Math.sqrt(disc)) / (2 * qa);
                int i = sy * sw + sx;
                if (t <= depth[i]) {
                    continue;
                }
                double p1 = q1 + t * d1, p2 = q2 + t * d2, p3 = q3 + t * d3;
                double nx = p1 * a1.x * i1 + p2 * a2.x * i2 + p3 * a3.x * i3;
                double ny = p1 * a1.y * i1 + p2 * a2.y * i2 + p3 * a3.y * i3;
                double nz = p1 * a1.z * i1 + p2 * a2.z * i2 + p3 * a3.z * i3;
                double nl = Math.sqrt(nx * nx + ny * ny + nz * nz);
                if (m.grain != null) {
                    // Its first axis is across, its second up it, its third toward the front.
                    grainU = turn(p1, Math.abs(p3) + 1e-9) * n1;
                    grainV = p2 * n2;
                }
                write(i, t, nx / nl, ny / nl, nz / nl, m);
            }
        }
        if (castShadow) {
            int o = ellipsoidOccluders.more(12);
            double[] at = ellipsoidOccluders.at;
            put(at, o, c);
            put(at, o + 3, a1);
            put(at, o + 6, a2);
            put(at, o + 9, a3);
        }
    }

    private static void put(double[] at, int o, V v) {
        at[o] = v.x;
        at[o + 1] = v.y;
        at[o + 2] = v.z;
    }

    /** Flat-shaded triangle, lit from whichever side faces the camera. */
    public void triangle(V p0, V p1, V p2, Mat m) {
        V n = p1.sub(p0).cross(p2.sub(p0)).norm();
        triangle(p0, p1, p2, n, n, n, m);
    }

    /** Smooth-shaded triangle with per-corner normals. */
    public void triangle(V p0, V p1, V p2, V n0, V n1, V n2, Mat m) {
        double ax = (originX + p0.dot(R) * scale) * SS, ay = (originY - p0.dot(U) * scale) * SS;
        double bx = (originX + p1.dot(R) * scale) * SS, by = (originY - p1.dot(U) * scale) * SS;
        double cx = (originX + p2.dot(R) * scale) * SS, cy = (originY - p2.dot(U) * scale) * SS;
        double area = (bx - ax) * (cy - ay) - (by - ay) * (cx - ax);
        if (Math.abs(area) < 1e-9) {
            addTriangleOccluder(p0, p1, p2);
            return;
        }
        double z0 = p0.dot(T), z1 = p1.dot(T), z2 = p2.dot(T);
        int x0 = Math.max(0, (int) Math.floor(Math.min(ax, Math.min(bx, cx))));
        int x1 = Math.min(sw - 1, (int) Math.ceil(Math.max(ax, Math.max(bx, cx))));
        int y0 = Math.max(0, (int) Math.floor(Math.min(ay, Math.min(by, cy))));
        int y1 = Math.min(sh - 1, (int) Math.ceil(Math.max(ay, Math.max(by, cy))));
        if (x1 >= x0 && y1 >= y0) {
            drawnOn(x0, y0, x1, y1);
        }
        // Along a row each weight changes evenly, so each says from where to where it is not below nought.
        double e0 = (by - cy) / area, e1 = (cy - ay) / area, e2 = -e0 - e1;
        for (int sy = y0; sy <= y1; sy++) {
            double py = sy + 0.5;
            double s0 = (bx * (cy - py) - (by - py) * cx) / area, s1 = (cx * (ay - py) - (cy - py) * ax) / area, s2 = 1 - s0 - s1;
            double lo = x0, hi = x1;
            for (int k = 0; k < 3; k++) {
                double e = k == 0 ? e0 : k == 1 ? e1 : e2, at = k == 0 ? s0 : k == 1 ? s1 : s2;
                if (e > 1e-12) {
                    lo = Math.max(lo, -at / e - 1.5);
                } else if (e < -1e-12) {
                    hi = Math.min(hi, -at / e + 0.5);
                }
            }
            for (int sx = (int) Math.max(x0, Math.floor(lo)), last = (int) Math.min(x1, Math.ceil(hi)); sx <= last; sx++) {
                double px = sx + 0.5;
                double w0 = ((bx - px) * (cy - py) - (by - py) * (cx - px)) / area;
                double w1 = ((cx - px) * (ay - py) - (cy - py) * (ax - px)) / area;
                double w2 = 1 - w0 - w1;
                if (w0 < -1e-9 || w1 < -1e-9 || w2 < -1e-9) {
                    continue;
                }
                double z = w0 * z0 + w1 * z1 + w2 * z2;
                int i = sy * sw + sx;
                if (z <= depth[i]) {
                    continue;
                }
                double nx = w0 * n0.x + w1 * n1.x + w2 * n2.x;
                double ny = w0 * n0.y + w1 * n1.y + w2 * n2.y;
                double nz = w0 * n0.z + w1 * n1.z + w2 * n2.z;
                double nl = Math.sqrt(nx * nx + ny * ny + nz * nz);
                if (nl < 1e-9) {
                    continue;
                }
                nx /= nl;
                ny /= nl;
                nz /= nl;
                if (nx * T.x + ny * T.y + nz * T.z < 0) {
                    nx = -nx;
                    ny = -ny;
                    nz = -nz;
                }
                if (m.grain != null) {
                    // On a flat piece: across it on the level, and up it, or along the ground.
                    double gx = w0 * p0.x + w1 * p1.x + w2 * p2.x, gz = w0 * p0.z + w1 * p1.z + w2 * p2.z;
                    double flat = Math.sqrt(nx * nx + nz * nz);
                    grainU = flat < 0.05 ? gx : (gx * nz - gz * nx) / flat;
                    grainV = flat < 0.05 ? gz : w0 * p0.y + w1 * p1.y + w2 * p2.y;
                }
                write(i, z, nx, ny, nz, m);
            }
        }
        addTriangleOccluder(p0, p1, p2);
    }

    public void quad(V a, V b, V c, V d, Mat m) {
        triangle(a, b, c, m);
        triangle(a, c, d, m);
    }

    /**
     * Oriented box: centre, and three half-extent vectors.
     */
    public void box(V c, V ex, V ey, V ez, Mat m) {
        V[] p = new V[8];
        for (int i = 0; i < 8; i++) {
            p[i] = c.add(ex, (i & 1) == 0 ? -1 : 1).add(ey, (i & 2) == 0 ? -1 : 1)
                    .add(ez, (i & 4) == 0 ? -1 : 1);
        }
        // The sides toward the camera first: they hide the rest, which is
        // then never coloured.
        double fx = ex.dot(T), fy = ey.dot(T), fz = ez.dot(T);
        for (int pass = 0; pass < 2; pass++) {
            boolean front = pass == 0;
            if (fz < 0 == front) {
                quad(p[0], p[1], p[3], p[2], m); // -z
            }
            if (fz >= 0 == front) {
                quad(p[4], p[5], p[7], p[6], m); // +z
            }
            if (fx < 0 == front) {
                quad(p[0], p[2], p[6], p[4], m); // -x
            }
            if (fx >= 0 == front) {
                quad(p[1], p[3], p[7], p[5], m); // +x
            }
            if (fy >= 0 == front) {
                quad(p[2], p[3], p[7], p[6], m); // +y
            }
            if (fy < 0 == front) {
                quad(p[0], p[1], p[5], p[4], m); // -y
            }
        }
    }

    private void addTriangleOccluder(V p0, V p1, V p2) {
        if (!castShadow) {
            return;
        }
        int o = triangleOccluders.more(6);
        double[] at = triangleOccluders.at;
        for (int k = 0; k < 3; k++) {
            V p = k == 0 ? p0 : k == 1 ? p1 : p2;
            double down = -p.y / L.y;
            at[o + k * 2] = p.x + L.x * down;
            at[o + k * 2 + 1] = p.z + L.z * down;
        }
    }

    // ------------------------------------------------------------- shading

    private final double[] base = new double[3];
    /** Where on its piece the point being written is, for a material with a grain; see Mat.Grain. */
    private double grainU, grainV;
    /** The side of a swept piece its grain is measured from the middle of, or null for any. */
    public V grainFrom;
    /** Model units to one of the rig's, so that a child's cloth is no coarser than a man's. */
    public double grainSize = 1;

    /**
     * Notes what shows at a sample: of what stuff, which way it faces, where
     * on its piece it is. What it looks like is worked out only once all is
     * drawn, since half of it is hidden again by what comes after.
     */
    private void write(int i, double z, double nx, double ny, double nz, Mat m) {
        if (m != stuff) {
            stuff = m;
            stuffs.add(m);
        }
        depth[i] = (float) z;
        covered[i] = true;
        canvas.owner[i] = stuffs.size() - 1;
        red[i] = (float) nx;
        green[i] = (float) ny;
        blue[i] = (float) nz;
        if (m.grain != null) {
            team[i] = (float) (grainU / grainSize);
            canvas.dark[i] = (float) (grainV / grainSize);
        }
    }

    /** The materials in the order drawn with, and the last of them. */
    private final java.util.ArrayList<Mat> stuffs = new java.util.ArrayList<>();
    private Mat stuff;

    /** Colours and lights every sample there is, and leaves the notes of what it was. */
    private void shade() {
        int[] owner = canvas.owner;
        float[] dark = canvas.dark;
        for (int sy = Math.max(0, dy0); sy <= dy1; sy++) {
            double b = planeB(sy);
            for (int sx = dx0, i = sy * sw + dx0; sx <= dx1; sx++, i++) {
                if (covered[i]) {
                    Mat m = stuffs.get(owner[i]);
                    double a = columns[sx], z = depth[i];
                    shade(i, a * R.x + b * U.x + z * T.x, a * R.y + b * U.y + z * T.y, a * R.z + b * U.z + z * T.z,
                            red[i], green[i], blue[i], team[i], dark[i], m);
                }
            }
        }
    }

    private void shade(int i, double wx, double wy, double wz, double nx, double ny, double nz, double u, double v, Mat m) {
        if (m.paint != null) {
            m.paint.at(wx, wy, wz, nx, ny, nz, base);
        } else {
            base[0] = m.r;
            base[1] = m.g;
            base[2] = m.b;
        }
        if (m.grain != null) {
            double k = m.grain.at(u, v);
            base[0] *= k;
            base[1] *= k;
            base[2] *= k;
        }
        if (scorch > 0 && !m.emissive) {
            double wave = 0.22 * Math.sin(wx * 5.1 + 1.7 * Math.sin(wz * 3.3)) + 0.16 * Math.sin(wz * 7.3 - wx * 4.1 + wy * 2.0) + 0.10 * Math.sin(wx * 17 + wz * 13 + wy * 6);
            double k = Math.max(0, Math.min(1, (wy - scorch) * 0.85 + 0.35 + wave));
            k = 0.90 * k * k * (3 - 2 * k);
            base[0] += (0.095 - base[0]) * k;
            base[1] += (0.082 - base[1]) * k;
            base[2] += (0.074 - base[2]) * k;
        }
        if (m.emissive) {
            red[i] = (float) base[0];
            green[i] = (float) base[1];
            blue[i] = (float) base[2];
            team[i] = 0f;
            return;
        }
        double ndl = nx * L.x + ny * L.y + nz * L.z;
        // Wrapped diffuse: the terminator is softened, so the unlit side of a
        // small figure still shows form instead of going flat black.
        double wrap = punch ? 0.12 : 0.30;
        double diffuse = Math.max(0, (ndl + wrap) / (1.0 + wrap));
        double sky = 0.5 + 0.5 * ny;
        // Contact darkening: the bottom few centimetres pick up the ground's
        // shade, which plants a figure better than any outline does.
        double contact = wy < 0.12 ? 0.72 + 0.28 * Math.max(0, wy) / 0.12 : 1.0;
        double light = punch ? (0.18 + 0.14 * sky + 0.92 * diffuse) * contact
                : (0.30 + 0.20 * sky + 0.78 * diffuse) * contact;
        double spec = 0;
        if (m.spec > 0) {
            double ndh = Math.max(0, nx * HALF.x + ny * HALF.y + nz * HALF.z);
            // Under the harder light a broad highlight turns a helmet into a
            // white ball; a smaller, dimmer one reads as polish instead.
            spec = punch ? m.spec * Math.pow(ndh, 30) * 0.55 : m.spec * Math.pow(ndh, 18) * 0.9;
        }
        if (m.team) {
            team[i] = (float) (light * base[0]);
            red[i] = (float) spec;
            green[i] = (float) spec;
            blue[i] = (float) spec;
        } else {
            team[i] = weathered ? (float) gathers(wx, wy, wz, ny) : 0f;
            red[i] = (float) (base[0] * light + spec);
            green[i] = (float) (base[1] * light + spec);
            blue[i] = (float) (base[2] * light + spec);
        }
        if (snowed) {
            // The dyed cloth is kept clearer, so that it can still be told whose it is.
            double k = Math.max(0, Math.min(1, (gathers(wx, wy, wz, ny) - (m.team ? 0.50 : 0.22)) / 0.20)) * 0.96;
            team[i] *= (float) (1 - k);
            red[i] += (float) ((0.76 * light - red[i]) * k);
            green[i] += (float) ((0.80 * light - green[i]) * k);
            blue[i] += (float) ((0.86 * light - blue[i]) * k);
        }
    }

    /** How readily snow lies on a surface, by its slope, broken up so that it comes in patches. */
    private static double gathers(double x, double y, double z, double ny) {
        double level = Math.max(0, Math.min(1, (ny - 0.20) * 1.75));
        if (level == 0) {
            return 0;
        }
        double patch = 0.5 + 0.25 * Math.sin(x * 4.1 + Math.sin(z * 3.3 + y * 1.7) * 1.4)
                + 0.25 * Math.sin(z * 5.3 + Math.sin(x * 2.9 - y * 2.3) * 1.6);
        return level * (0.58 + 0.42 * patch);
    }

    private static double sq(double v) {
        return v * v;
    }

    // ------------------------------------------------------------- output

    /**
     * Resolves the samples into final pixels.
     *
     * @param argb   colour with coverage alpha, not premultiplied
     * @param teamMask faction-colour weight per pixel, 0..255
     * @param shadow ground-shadow opacity per pixel, 0..255
     */
    public void resolve(int[] argb, byte[] teamMask, byte[] shadow) {
        int[] drawn = {dx0, dy0, dx1, dy1};
        if (wanted != null) {
            // On whole pixels.
            dx0 = Math.max(dx0, Math.max(0, wanted[0]) / SS * SS);
            dy0 = Math.max(dy0, Math.max(0, wanted[1]) / SS * SS);
            dx1 = Math.min(dx1, wanted[2] / SS * SS + SS - 1);
            dy1 = Math.min(dy1, wanted[3] / SS * SS + SS - 1);
        }
        shade();
        applyInk();
        canvas.fitPixels(width * height);
        double[] alpha = canvas.alpha;
        java.util.Arrays.fill(argb, 0);
        java.util.Arrays.fill(teamMask, (byte) 0);
        // The pixels drawn on; there is nothing to gather outside them.
        int px0 = dx1 < 0 ? 0 : dx0 / SS, px1 = dx1 < 0 ? -1 : dx1 / SS;
        int py0 = dx1 < 0 ? 0 : dy0 / SS, py1 = dx1 < 0 ? -1 : dy1 / SS;
        for (int y = py0; y <= py1; y++) {
            for (int x = px0; x <= px1; x++) {
                int count = 0;
                double r = 0, g = 0, b = 0, t = 0;
                for (int sy = 0; sy < SS; sy++) {
                    int row = (y * SS + sy) * sw + x * SS;
                    for (int sx = 0; sx < SS; sx++) {
                        int i = row + sx;
                        if (covered[i]) {
                            count++;
                            r += red[i];
                            g += green[i];
                            b += blue[i];
                            t += team[i];
                        }
                    }
                }
                int o = y * width + x;
                if (count == 0) {
                    continue;
                }
                double a = count / (double) (SS * SS);
                alpha[o] = a;
                argb[o] = (to255(a) << 24) | (to255(r / count) << 16)
                        | (to255(g / count) << 8) | to255(b / count);
                teamMask[o] = (byte) to255(t / count);
            }
        }
        if (outline > 0) {
            applyOutline(argb, teamMask, alpha, px0, py0, px1, py1);
        }
        if (wanted == null) {
            resolveShadow(shadow);
        }
        dx0 = drawn[0];
        dy0 = drawn[1];
        dx1 = drawn[2];
        dy1 = drawn[3];
        release();
    }

    /**
     * Lays a dark contour under the edge of the figure: each pixel takes
     * as much ink as the nearest solid neighbour within the outline width
     * allows, tinted by that neighbour so a red tunic gets a deep red line
     * and a face a brown one, the way a painter would ink it.
     */
    private void applyOutline(int[] argb, byte[] teamMask, double[] alpha,
                              int px0, int py0, int px1, int py1) {
        int reach = (int) Math.ceil(outline + 0.5);
        // Offsets and weights of the brush, spread out from every solid
        // pixel: the figure covers a small part of its canvas, so pushing
        // ink from it is far cheaper than searching round every empty one.
        int side = reach * 2 + 1;
        int[] ox = new int[side * side], oy = new int[side * side];
        double[] ow = new double[side * side];
        int taps = 0;
        for (int dy = -reach; dy <= reach; dy++) {
            for (int dx = -reach; dx <= reach; dx++) {
                double w = Math.min(1.0, outline + 0.5 - Math.sqrt(dx * dx + dy * dy));
                if ((dx == 0 && dy == 0) || w <= 0) {
                    continue;
                }
                ox[taps] = dx;
                oy[taps] = dy;
                ow[taps++] = w;
            }
        }
        double[] cover = canvas.cover;
        java.util.Arrays.fill(cover, 0, width * height, 0.0);
        int[] tint = canvas.tint;
        for (int y = py0; y <= py1; y++) {
            for (int x = px0; x <= px1; x++) {
                int n = y * width + x;
                double an = alpha[n];
                if (an <= 0) {
                    continue;
                }
                for (int k = 0; k < taps; k++) {
                    int tx = x + ox[k], ty = y + oy[k];
                    if (tx < 0 || ty < 0 || tx >= width || ty >= height) {
                        continue;
                    }
                    int o = ty * width + tx;
                    double c = an * ow[k];
                    if (c > cover[o] && alpha[o] < 0.999) {
                        cover[o] = c;
                        tint[o] = argb[n];
                    }
                }
            }
        }
        for (int o = 0; o < width * height; o++) {
            double c = cover[o];
            if (c <= 0) {
                continue;
            }
            double a = alpha[o];
            double add = c * (1 - a);
            double na = a + add;
            int p = argb[o], q = tint[o];
            double inkR = 0.035 + 0.22 * ((q >> 16) & 255) / 255.0;
            double inkG = 0.030 + 0.22 * ((q >> 8) & 255) / 255.0;
            double inkB = 0.030 + 0.22 * (q & 255) / 255.0;
            double r = (((p >> 16) & 255) / 255.0 * a + inkR * add) / na;
            double g = (((p >> 8) & 255) / 255.0 * a + inkG * add) / na;
            double b = ((p & 255) / 255.0 * a + inkB * add) / na;
            argb[o] = (to255(na) << 24) | (to255(r) << 16) | (to255(g) << 8) | to255(b);
            teamMask[o] = (byte) to255((teamMask[o] & 255) / 255.0 * a / na);
            alpha[o] = na;
        }
    }

    private void applyInk() {
        int k = inkReach;
        float[] dark = canvas.dark;
        for (int sy = Math.max(0, dy0); sy <= dy1; sy++) {
            for (int sx = dx0; sx <= dx1; sx++) {
                int i = sy * sw + sx;
                if (!covered[i]) {
                    continue;
                }
                double f = 1.0;
                for (int n = 0; n < 4; n++) {
                    int nx = sx + (n == 0 ? k : n == 1 ? -k : 0);
                    int ny = sy + (n == 2 ? k : n == 3 ? -k : 0);
                    if (nx < 0 || ny < 0 || nx >= sw || ny >= sh) {
                        f = Math.min(f, SILHOUETTE_INK);
                        continue;
                    }
                    int j = ny * sw + nx;
                    if (!covered[j]) {
                        f = Math.min(f, SILHOUETTE_INK);
                    } else if (depth[j] - depth[i] > CREASE_DEPTH) {
                        // Only the farther surface takes the line, so a crease
                        // is drawn once, on the part being overlapped.
                        f = Math.min(f, CREASE_INK);
                    }
                }
                dark[i] = (float) (1.0 - (1.0 - f) * ink);
            }
        }
        for (int sy = Math.max(0, dy0); sy <= dy1; sy++) {
            for (int i = sy * sw + dx0, end = sy * sw + dx1; i <= end; i++) {
                if (covered[i]) {
                    red[i] *= dark[i];
                    green[i] *= dark[i];
                    blue[i] *= dark[i];
                    team[i] *= dark[i];
                }
            }
        }
    }

    /**
     * Ground shadow, splatted per occluder into a 2x2 supersampled mask.
     *
     * Ground is the plane y = 0, and the map from ground to screen is affine,
     * so each occluder's shadow footprint can be bounded on screen and only
     * those pixels tested - rather than testing every pixel against every
     * occluder, which was most of the bake time.
     */
    private void resolveShadow(byte[] shadow) {
        java.util.Arrays.fill(shadow, (byte) 0);
        final int sub = 2;
        int mw = width * sub, mh = height * sub;
        boolean[] mask = canvas.mask;
        java.util.Arrays.fill(mask, 0, mw * mh, false);

        double[] limb = capsuleOccluders.at;
        for (int k = 0; k < capsuleOccluders.size; k += 8) {
            splatCapsule(mask, mw, mh, sub, limb, k);
        }
        double[] ball = sphereOccluders.at;
        for (int k = 0; k < sphereOccluders.size; k += 4) {
            splatSphere(mask, mw, mh, sub, ball[k], ball[k + 1], ball[k + 2], ball[k + 3]);
        }
        double[] e = ellipsoidOccluders.at;
        for (int k = 0; k < ellipsoidOccluders.size; k += 12) {
            splatEllipsoid(mask, mw, mh, sub, e, k);
        }
        double[] tr = triangleOccluders.at;
        for (int k = 0; k < triangleOccluders.size; k += 6) {
            double ax = tr[k], az = tr[k + 1], bx = tr[k + 2], bz = tr[k + 3], cx = tr[k + 4], cz = tr[k + 5];
            splatTriangle(mask, mw, mh, sub, ax, az, bx, bz, cx, cz);
        }

        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int o = y * width + x;
                // Under the body too: when the sun is low the shader draws the
                // shadow out, and what the body hid comes from behind it.
                int hits = 0;
                for (int sy = 0; sy < sub; sy++) {
                    for (int sx = 0; sx < sub; sx++) {
                        if (mask[(y * sub + sy) * mw + x * sub + sx]) {
                            hits++;
                        }
                    }
                }
                if (hits > 0) {
                    double v = hits / (double) (sub * sub) * SHADOW_STRENGTH;
                    shadow[o] = (byte) to255(v);
                }
            }
        }
    }

    /**
     * The shadow of one ellipsoid. Along a row of samples it is the stretch
     * between the roots of a quadratic, so that is worked out for each row
     * and only the samples in it are tried.
     */
    private void splatEllipsoid(boolean[] mask, int mw, int mh, int sub, double[] e, int k) {
        double cx = e[k], cy = e[k + 1], cz = e[k + 2];
        double a1 = e[k + 3], a2 = e[k + 4], a3 = e[k + 5];
        double b1 = e[k + 6], b2 = e[k + 7], b3 = e[k + 8];
        double c1 = e[k + 9], c2 = e[k + 10], c3 = e[k + 11];
        double l1 = sq(a1) + sq(a2) + sq(a3);
        double l2 = sq(b1) + sq(b2) + sq(b3);
        double l3 = sq(c1) + sq(c2) + sq(c3);
        double d1 = (L.x * a1 + L.y * a2 + L.z * a3) / l1;
        double d2 = (L.x * b1 + L.y * b2 + L.z * b3) / l2;
        double d3 = (L.x * c1 + L.y * c2 + L.z * c3) / l3;
        double qa = d1 * d1 + d2 * d2 + d3 * d3;

        double t = cy / L.y;
        double gx = cx - L.x * t, gz = cz - L.z * t;
        double reach = (Math.sqrt(l1) + Math.sqrt(l2) + Math.sqrt(l3)) / L.y;
        double midY = (originY - (gx * U.x + gz * U.z) * scale) * sub;
        double high = (Math.abs(U.x) + Math.abs(U.z)) * reach * scale * sub;
        int y0 = Math.max(0, (int) Math.floor(midY - high)), y1 = Math.min(mh - 1, (int) Math.ceil(midY + high));

        // One sample to the right moves the ground point by (ix, iz).
        double da = 1.0 / sub / scale;
        double lift = -da * R.y / T.y;
        double ix = da * R.x + T.x * lift, iz = da * R.z + T.z * lift;
        double s1 = (ix * a1 + iz * a3) / l1, s2 = (ix * b1 + iz * b3) / l2, s3 = (ix * c1 + iz * c3) / l3;
        double along = s1 * d1 + s2 * d2 + s3 * d3;
        double qa2 = along * along - qa * (s1 * s1 + s2 * s2 + s3 * s3);
        for (int my = y0; my <= y1; my++) {
            double b = (originY - (my + 0.5) / sub) / scale;
            double a0 = (0.5 / sub - originX) / scale;
            double t0 = -(a0 * R.y + b * U.y) / T.y;
            double ox0 = a0 * R.x + b * U.x + T.x * t0 - cx, oz0 = a0 * R.z + b * U.z + T.z * t0 - cz;
            double p1 = (ox0 * a1 - cy * a2 + oz0 * a3) / l1;
            double p2 = (ox0 * b1 - cy * b2 + oz0 * b3) / l2;
            double p3 = (ox0 * c1 - cy * c2 + oz0 * c3) / l3;
            double start = p1 * d1 + p2 * d2 + p3 * d3;
            double qb2 = start * along - qa * (p1 * s1 + p2 * s2 + p3 * s3);
            double qc2 = start * start - qa * (p1 * p1 + p2 * p2 + p3 * p3 - 1);
            int x0 = 0, x1 = mw - 1;
            if (qa2 < -1e-12) {
                double disc = qb2 * qb2 - qa2 * qc2;
                // A sample to spare at either end, so that rounding here
                // never decides whether one is in the shadow.
                double root = Math.sqrt(Math.max(0, disc));
                double from = (-qb2 + root) / qa2, to = (-qb2 - root) / qa2;
                if (to < -1 || from > mw) {
                    continue;
                }
                x0 = Math.max(0, (int) Math.floor(from) - 1);
                x1 = Math.min(mw - 1, (int) Math.ceil(to) + 1);
            }
            for (int mx = x0; mx <= x1; mx++) {
                int i = my * mw + mx;
                if (mask[i]) {
                    continue;
                }
                double a = ((mx + 0.5) / sub - originX) / scale;
                double tt = -(a * R.y + b * U.y) / T.y;
                double ox = a * R.x + b * U.x + T.x * tt - cx, oy = -cy, oz = a * R.z + b * U.z + T.z * tt - cz;
                double q1 = (ox * a1 + oy * a2 + oz * a3) / l1;
                double q2 = (ox * b1 + oy * b2 + oz * b3) / l2;
                double q3 = (ox * c1 + oy * c2 + oz * c3) / l3;
                double qb = 2 * (q1 * d1 + q2 * d2 + q3 * d3);
                double qc = q1 * q1 + q2 * q2 + q3 * q3 - 1;
                double disc = qb * qb - 4 * qa * qc;
                if (disc >= 0 && (-qb + Math.sqrt(disc)) > 0) {
                    mask[i] = true;
                }
            }
        }
    }

    /** The shadow of a triangle, a triangle itself: each row is tried only between its sides. */
    private void splatTriangle(boolean[] mask, int mw, int mh, int sub,
                               double ax, double az, double bx, double bz, double cx, double cz) {
        double k = scale * sub;
        double sax = originX * sub + (ax * R.x + az * R.z) * k, say = originY * sub - (ax * U.x + az * U.z) * k;
        double sbx = originX * sub + (bx * R.x + bz * R.z) * k, sby = originY * sub - (bx * U.x + bz * U.z) * k;
        double scx = originX * sub + (cx * R.x + cz * R.z) * k, scy = originY * sub - (cx * U.x + cz * U.z) * k;
        int y0 = Math.max(0, (int) Math.floor(Math.min(say, Math.min(sby, scy))) - 1);
        int y1 = Math.min(mh - 1, (int) Math.ceil(Math.max(say, Math.max(sby, scy))));
        for (int my = y0; my <= y1; my++) {
            // Where the sides pass the band of this row, with a sample to
            // spare; the exact test below has the last word.
            double lo = my - 0.5, hi = my + 1.5;
            double from = Double.MAX_VALUE, to = -Double.MAX_VALUE;
            for (int e = 0; e < 3; e++) {
                double px = e == 0 ? sax : e == 1 ? sbx : scx, py = e == 0 ? say : e == 1 ? sby : scy;
                double qx = e == 0 ? sbx : e == 1 ? scx : sax, qy = e == 0 ? sby : e == 1 ? scy : say;
                if (Math.max(py, qy) < lo || Math.min(py, qy) > hi) {
                    continue;
                }
                double t0 = 0, t1 = 1;
                if (Math.abs(qy - py) > 1e-9) {
                    double u = (lo - py) / (qy - py), v = (hi - py) / (qy - py);
                    t0 = Math.max(0, Math.min(u, v));
                    t1 = Math.min(1, Math.max(u, v));
                }
                double x0 = px + (qx - px) * t0, x1 = px + (qx - px) * t1;
                from = Math.min(from, Math.min(x0, x1));
                to = Math.max(to, Math.max(x0, x1));
            }
            if (to < from || to < -1 || from > mw + 1) {
                continue;
            }
            int x0 = Math.max(0, (int) Math.floor(from) - 1), x1 = Math.min(mw - 1, (int) Math.ceil(to) + 1);
            double b = (originY - (my + 0.5) / sub) / scale;
            for (int mx = x0; mx <= x1; mx++) {
                int i = my * mw + mx;
                if (mask[i]) {
                    continue;
                }
                double a = ((mx + 0.5) / sub - originX) / scale;
                double t = -(a * R.y + b * U.y) / T.y;
                if (inside(a * R.x + b * U.x + T.x * t, a * R.z + b * U.z + T.z * t, ax, az, bx, bz, cx, cz)) {
                    mask[i] = true;
                }
            }
        }
    }

    /** Two ways across the sunbeams: seen along them, the shadow of a sphere is a plain circle. */
    private static final V SIDE = V.UP.cross(L).norm(), RISE = L.cross(SIDE).norm();

    /** The shadow of a limb, which along the sunbeams is a disc swept from one end to the other. */
    private void splatCapsule(boolean[] mask, int mw, int mh, int sub, double[] at, int o) {
        double ax = at[o], ay = at[o + 1], az = at[o + 2], ra = at[o + 3];
        double ux = at[o + 4] - ax, uy = at[o + 5] - ay, uz = at[o + 6] - az, dr = at[o + 7] - ra;
        double s0 = ax * SIDE.x + ay * SIDE.y + az * SIDE.z, h0 = ax * RISE.x + ay * RISE.y + az * RISE.z, w0 = ax * L.x + ay * L.y + az * L.z;
        double us = ux * SIDE.x + uy * SIDE.y + uz * SIDE.z, uh = ux * RISE.x + uy * RISE.y + uz * RISE.z, uw = ux * L.x + uy * L.y + uz * L.z;
        double qa = dr * dr - us * us - uh * uh, most = Math.max(ra, ra + dr);
        // Where a sample lies: the ground under it, seen along the beams.
        double da = 1.0 / sub / scale, lift = -da * R.y / T.y, drop = -da * U.y / T.y;
        double ix = da * R.x + T.x * lift, iz = da * R.z + T.z * lift, jx = da * U.x + T.x * drop, jz = da * U.z + T.z * drop;
        double is = ix * SIDE.x + iz * SIDE.z, ih = ix * RISE.x + iz * RISE.z, iw = ix * L.x + iz * L.z;
        double js = jx * SIDE.x + jz * SIDE.z, jh = jx * RISE.x + jz * RISE.z, jw = jx * L.x + jz * L.z;
        // The same turned about: the sample over which a point across the beams lies, and how far a circle reaches there.
        double det = is * jh - ih * js, reach = Math.sqrt(is * is + ih * ih) / Math.abs(det), wide = Math.sqrt(js * js + jh * jh) / Math.abs(det);
        double ma = (s0 * jh - h0 * js) / det, na = (is * h0 - ih * s0) / det, mu = (us * jh - uh * js) / det, nu = (is * uh - ih * us) / det;
        // Samples count from the origin, columns to the right and rows upward.
        double zeroX = originX * sub - 0.5, zeroY = originY * sub - 0.5;
        double lowest = Math.min(na, na + nu) - most * reach, highest = Math.max(na, na + nu) + most * reach;
        int y0 = Math.max(0, (int) Math.floor(zeroY - highest)), y1 = Math.min(mh - 1, (int) Math.ceil(zeroY - lowest));
        double lean = -(is * js + ih * jh) / (is * is + ih * ih);
        for (int my = y0; my <= y1; my++) {
            double n = zeroY - my, t0 = 0, t1 = 1;
            if (Math.abs(nu) > 1e-9) {
                double p = (n - na - most * reach) / nu, q = (n - na + most * reach) / nu;
                t0 = Math.max(0, Math.min(p, q));
                t1 = Math.min(1, Math.max(p, q));
                if (t0 > t1) {
                    continue;
                }
            }
            // The middle of a circle's stretch of this row, for the first and the last circle that reach it.
            double p = ma + mu * t0 + lean * (n - na - nu * t0), q = ma + mu * t1 + lean * (n - na - nu * t1), half = most / Math.sqrt(is * is + ih * ih);
            int x0 = Math.max(0, (int) Math.floor(zeroX + Math.min(p, q) - half) - 1), x1 = Math.min(mw - 1, (int) Math.ceil(zeroX + Math.max(p, q) + half) + 1);
            for (int mx = x0; mx <= x1; mx++) {
                int i = my * mw + mx;
                if (mask[i]) {
                    continue;
                }
                double m = mx - zeroX;
                double ds = m * is + n * js - s0, dh = m * ih + n * jh - h0;
                double b = ra * dr + ds * us + dh * uh, c = ra * ra - ds * ds - dh * dh;
                double t = qa < -1e-12 ? -b / qa : b > 0 ? 1 : 0;
                t = t < 0 ? 0 : t > 1 ? 1 : t;
                if (c + t * (2 * b + t * qa) > 0 && w0 + t * uw - (m * iw + n * jw) > 0) {
                    mask[i] = true;
                }
            }
        }
    }

    /** The shadow of a sphere, row by row like that of an ellipsoid. */
    private void splatSphere(boolean[] mask, int mw, int mh, int sub, double cx, double cy, double cz, double r) {
        double t = cy / L.y;
        double gx = cx - L.x * t, gz = cz - L.z * t;
        double reach = r / L.y + 0.02;
        double midY = (originY - (gx * U.x + gz * U.z) * scale) * sub;
        double high = (Math.abs(U.x) + Math.abs(U.z)) * reach * scale * sub;
        int y0 = Math.max(0, (int) Math.floor(midY - high)), y1 = Math.min(mh - 1, (int) Math.ceil(midY + high));
        double da = 1.0 / sub / scale;
        double lift = -da * R.y / T.y;
        double ix = da * R.x + T.x * lift, iz = da * R.z + T.z * lift;
        double il = ix * L.x + iz * L.z;
        double qa = ix * ix + iz * iz - il * il;
        double a0 = (0.5 / sub - originX) / scale;
        for (int my = y0; my <= y1; my++) {
            double b = (originY - (my + 0.5) / sub) / scale;
            double t0 = -(a0 * R.y + b * U.y) / T.y;
            double ox = a0 * R.x + b * U.x + T.x * t0 - cx, oz = a0 * R.z + b * U.z + T.z * t0 - cz;
            double ol = ox * L.x - cy * L.y + oz * L.z;
            double qb = ox * ix + oz * iz - ol * il;
            double qc = ox * ox + cy * cy + oz * oz - ol * ol - r * r;
            int x0 = 0, x1 = mw - 1;
            if (qa > 1e-12) {
                // With a sample to spare at either end; the test has the last word.
                double root = Math.sqrt(Math.max(0, qb * qb - qa * qc));
                double from = (-qb - root) / qa, to = (-qb + root) / qa;
                if (to < -1 || from > mw) {
                    continue;
                }
                x0 = Math.max(0, (int) Math.floor(from) - 1);
                x1 = Math.min(mw - 1, (int) Math.ceil(to) + 1);
            }
            for (int mx = x0; mx <= x1; mx++) {
                int i = my * mw + mx;
                if (mask[i]) {
                    continue;
                }
                double a = ((mx + 0.5) / sub - originX) / scale;
                double u = -(a * R.y + b * U.y) / T.y;
                double wx = cx - (a * R.x + b * U.x + T.x * u), wz = cz - (a * R.z + b * U.z + T.z * u);
                double tt = wx * L.x + cy * L.y + wz * L.z;
                if (tt > 0 && wx * wx + cy * cy + wz * wz - tt * tt < r * r) {
                    mask[i] = true;
                }
            }
        }
    }

    private static boolean inside(double px, double pz, double ax, double az, double bx, double bz,
                                  double cx, double cz) {
        double d1 = (px - bx) * (az - bz) - (ax - bx) * (pz - bz);
        double d2 = (px - cx) * (bz - cz) - (bx - cx) * (pz - cz);
        double d3 = (px - ax) * (cz - az) - (cx - ax) * (pz - az);
        boolean neg = d1 < 0 || d2 < 0 || d3 < 0;
        boolean pos = d1 > 0 || d2 > 0 || d3 > 0;
        return !(neg && pos);
    }

    private static int to255(double v) {
        int i = (int) Math.round(v * 255.0);
        return i < 0 ? 0 : (i > 255 ? 255 : i);
    }
}
