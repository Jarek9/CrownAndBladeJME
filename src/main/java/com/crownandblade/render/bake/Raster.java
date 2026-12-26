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

    private final float[] red, green, blue, team;
    private final boolean[] covered;

    private final List<double[]> sphereOccluders = new ArrayList<>();
    private final List<double[]> ellipsoidOccluders = new ArrayList<>();
    private final List<double[]> triangleOccluders = new ArrayList<>();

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
        depth = new float[n];
        red = new float[n];
        green = new float[n];
        blue = new float[n];
        team = new float[n];
        covered = new boolean[n];
        java.util.Arrays.fill(depth, Float.NEGATIVE_INFINITY);
    }

    private final java.util.List<V[]> glass = new java.util.ArrayList<>();

    /** Notes a window, corners in order; {@code out} is the way it faces. */
    public void pane(V a, V b, V c, V d, V out) {
        glass.add(new V[]{a, b, c, d, out});
    }

    /** The windows noted that nothing drawn hides; see Sprites.panes. */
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
        if (r <= 0) {
            return;
        }
        double ca = c.dot(R), cb = c.dot(U), cd = c.dot(T);
        int x0 = Math.max(0, toSX(ca - r)), x1 = Math.min(sw - 1, toSX(ca + r) + 1);
        int y0 = Math.max(0, toSY(cb + r)), y1 = Math.min(sh - 1, toSY(cb - r) + 1);
        double rr = r * r;
        for (int sy = y0; sy <= y1; sy++) {
            double dy = planeB(sy) - cb;
            for (int sx = x0; sx <= x1; sx++) {
                double dx = planeA(sx) - ca;
                double d2 = dx * dx + dy * dy;
                if (d2 >= rr) {
                    continue;
                }
                double dz = Math.sqrt(rr - d2);
                double z = cd + dz;
                int i = sy * sw + sx;
                if (z <= depth[i]) {
                    continue;
                }
                double nx = (dx * R.x + dy * U.x + dz * T.x) / r;
                double ny = (dx * R.y + dy * U.y + dz * T.y) / r;
                double nz = (dx * R.z + dy * U.z + dz * T.z) / r;
                write(i, z, c.x + nx * r, c.y + ny * r, c.z + nz * r, nx, ny, nz, m);
            }
        }
        if (castShadow) {
            sphereOccluders.add(new double[]{c.x, c.y, c.z, r});
        }
    }

    /** A limb: spheres swept from a to b, radius blending from ra to rb. */
    public void capsule(V a, V b, double ra, double rb, Mat m) {
        double len = b.sub(a).len();
        double step = Math.max(0.004, Math.min(ra, rb) * 0.42);
        int n = Math.max(1, (int) Math.ceil(len / step));
        for (int k = 0; k <= n; k++) {
            double t = k / (double) n;
            sphere(a.lerp(b, t), ra + (rb - ra) * t, m);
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

        for (int sy = y0; sy <= y1; sy++) {
            double b = planeB(sy);
            for (int sx = x0; sx <= x1; sx++) {
                double a = planeA(sx);
                double ox = a * R.x + b * U.x - c.x;
                double oy = a * R.y + b * U.y - c.y;
                double oz = a * R.z + b * U.z - c.z;
                double q1 = (ox * a1.x + oy * a1.y + oz * a1.z) / l1;
                double q2 = (ox * a2.x + oy * a2.y + oz * a2.z) / l2;
                double q3 = (ox * a3.x + oy * a3.y + oz * a3.z) / l3;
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
                double nx = p1 * a1.x / l1 + p2 * a2.x / l2 + p3 * a3.x / l3;
                double ny = p1 * a1.y / l1 + p2 * a2.y / l2 + p3 * a3.y / l3;
                double nz = p1 * a1.z / l1 + p2 * a2.z / l2 + p3 * a3.z / l3;
                double nl = Math.sqrt(nx * nx + ny * ny + nz * nz);
                double wx = a * R.x + b * U.x + t * T.x;
                double wy = a * R.y + b * U.y + t * T.y;
                double wz = a * R.z + b * U.z + t * T.z;
                write(i, t, wx, wy, wz, nx / nl, ny / nl, nz / nl, m);
            }
        }
        if (castShadow) {
            ellipsoidOccluders.add(new double[]{c.x, c.y, c.z, a1.x, a1.y, a1.z,
                a2.x, a2.y, a2.z, a3.x, a3.y, a3.z});
        }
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
        for (int sy = y0; sy <= y1; sy++) {
            double py = sy + 0.5;
            for (int sx = x0; sx <= x1; sx++) {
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
                write(i, z,
                        w0 * p0.x + w1 * p1.x + w2 * p2.x,
                        w0 * p0.y + w1 * p1.y + w2 * p2.y,
                        w0 * p0.z + w1 * p1.z + w2 * p2.z,
                        nx, ny, nz, m);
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
        quad(p[0], p[1], p[3], p[2], m); // -z
        quad(p[4], p[5], p[7], p[6], m); // +z
        quad(p[0], p[2], p[6], p[4], m); // -x
        quad(p[1], p[3], p[7], p[5], m); // +x
        quad(p[2], p[3], p[7], p[6], m); // +y
        quad(p[0], p[1], p[5], p[4], m); // -y
    }

    private void addTriangleOccluder(V p0, V p1, V p2) {
        if (!castShadow) {
            return;
        }
        double[] t = new double[6];
        V[] ps = {p0, p1, p2};
        for (int k = 0; k < 3; k++) {
            V g = ps[k].add(L, -ps[k].y / L.y);
            t[k * 2] = g.x;
            t[k * 2 + 1] = g.z;
        }
        triangleOccluders.add(t);
    }

    // ------------------------------------------------------------- shading

    private final double[] base = new double[3];

    private void write(int i, double z, double wx, double wy, double wz,
                       double nx, double ny, double nz, Mat m) {
        depth[i] = (float) z;
        covered[i] = true;
        if (m.paint != null) {
            m.paint.at(wx, wy, wz, nx, ny, nz, base);
        } else {
            base[0] = m.r;
            base[1] = m.g;
            base[2] = m.b;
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
        applyInk();
        double[] alpha = new double[width * height];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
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
                    argb[o] = 0;
                    teamMask[o] = 0;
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
            applyOutline(argb, teamMask, alpha);
        }
        resolveShadow(alpha, shadow);
    }

    /**
     * Lays a dark contour under the edge of the figure: each pixel takes
     * as much ink as the nearest solid neighbour within the outline width
     * allows, tinted by that neighbour so a red tunic gets a deep red line
     * and a face a brown one, the way a painter would ink it.
     */
    private void applyOutline(int[] argb, byte[] teamMask, double[] alpha) {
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
        double[] cover = new double[alpha.length];
        int[] tint = new int[alpha.length];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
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
        for (int o = 0; o < alpha.length; o++) {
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
        float[] dark = new float[covered.length];
        for (int sy = 0; sy < sh; sy++) {
            for (int sx = 0; sx < sw; sx++) {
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
        for (int i = 0; i < covered.length; i++) {
            if (covered[i]) {
                red[i] *= dark[i];
                green[i] *= dark[i];
                blue[i] *= dark[i];
                team[i] *= dark[i];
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
    private void resolveShadow(double[] alpha, byte[] shadow) {
        java.util.Arrays.fill(shadow, (byte) 0);
        final int sub = 2;
        int mw = width * sub, mh = height * sub;
        boolean[] mask = new boolean[mw * mh];

        for (double[] o : sphereOccluders) {
            double t = o[1] / L.y;
            double gx = o[0] - L.x * t, gz = o[2] - L.z * t;
            double reach = o[3] / L.y + 0.02;
            splat(mask, mw, mh, sub, gx - reach, gz - reach, gx + reach, gz + reach, (px, pz) -> {
                double wx = o[0] - px, wy = o[1], wz = o[2] - pz;
                double tt = wx * L.x + wy * L.y + wz * L.z;
                return tt > 0 && wx * wx + wy * wy + wz * wz - tt * tt < o[3] * o[3];
            });
        }
        for (double[] e : ellipsoidOccluders) {
            double rad = Math.sqrt(sq(e[3]) + sq(e[4]) + sq(e[5])) + Math.sqrt(sq(e[6]) + sq(e[7]) + sq(e[8]))
                    + Math.sqrt(sq(e[9]) + sq(e[10]) + sq(e[11]));
            double t = e[1] / L.y;
            double cx = e[0] - L.x * t, cz = e[2] - L.z * t;
            double reach = rad / L.y;
            double l1 = sq(e[3]) + sq(e[4]) + sq(e[5]);
            double l2 = sq(e[6]) + sq(e[7]) + sq(e[8]);
            double l3 = sq(e[9]) + sq(e[10]) + sq(e[11]);
            double d1 = (L.x * e[3] + L.y * e[4] + L.z * e[5]) / l1;
            double d2 = (L.x * e[6] + L.y * e[7] + L.z * e[8]) / l2;
            double d3 = (L.x * e[9] + L.y * e[10] + L.z * e[11]) / l3;
            double qa = d1 * d1 + d2 * d2 + d3 * d3;
            splat(mask, mw, mh, sub, cx - reach, cz - reach, cx + reach, cz + reach, (px, pz) -> {
                double ox = px - e[0], oy = -e[1], oz = pz - e[2];
                double q1 = (ox * e[3] + oy * e[4] + oz * e[5]) / l1;
                double q2 = (ox * e[6] + oy * e[7] + oz * e[8]) / l2;
                double q3 = (ox * e[9] + oy * e[10] + oz * e[11]) / l3;
                double qb = 2 * (q1 * d1 + q2 * d2 + q3 * d3);
                double qc = q1 * q1 + q2 * q2 + q3 * q3 - 1;
                double disc = qb * qb - 4 * qa * qc;
                return disc >= 0 && (-qb + Math.sqrt(disc)) > 0;
            });
        }
        for (double[] tr : triangleOccluders) {
            double minX = Math.min(tr[0], Math.min(tr[2], tr[4])), maxX = Math.max(tr[0], Math.max(tr[2], tr[4]));
            double minZ = Math.min(tr[1], Math.min(tr[3], tr[5])), maxZ = Math.max(tr[1], Math.max(tr[3], tr[5]));
            splat(mask, mw, mh, sub, minX, minZ, maxX, maxZ, (px, pz) -> inside(px, pz, tr));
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

    private interface GroundTest {
        boolean hit(double px, double pz);
    }

    /** Tests every mask sample whose ground point lies in the given box. */
    private void splat(boolean[] mask, int mw, int mh, int sub,
                       double minX, double minZ, double maxX, double maxZ, GroundTest test) {
        double sMinX = Double.MAX_VALUE, sMaxX = -Double.MAX_VALUE;
        double sMinY = Double.MAX_VALUE, sMaxY = -Double.MAX_VALUE;
        for (int k = 0; k < 4; k++) {
            double gx = (k & 1) == 0 ? minX : maxX, gz = (k & 2) == 0 ? minZ : maxZ;
            double sx = (originX + (gx * R.x + gz * R.z) * scale) * sub;
            double sy = (originY - (gx * U.x + gz * U.z) * scale) * sub;
            sMinX = Math.min(sMinX, sx);
            sMaxX = Math.max(sMaxX, sx);
            sMinY = Math.min(sMinY, sy);
            sMaxY = Math.max(sMaxY, sy);
        }
        int x0 = Math.max(0, (int) Math.floor(sMinX)), x1 = Math.min(mw - 1, (int) Math.ceil(sMaxX));
        int y0 = Math.max(0, (int) Math.floor(sMinY)), y1 = Math.min(mh - 1, (int) Math.ceil(sMaxY));
        for (int my = y0; my <= y1; my++) {
            double b = (originY - (my + 0.5) / sub) / scale;
            for (int mx = x0; mx <= x1; mx++) {
                int i = my * mw + mx;
                if (mask[i]) {
                    continue;
                }
                double a = ((mx + 0.5) / sub - originX) / scale;
                double wx = a * R.x + b * U.x;
                double wy = a * R.y + b * U.y;
                double wz = a * R.z + b * U.z;
                double t = -wy / T.y;
                if (test.hit(wx + T.x * t, wz + T.z * t)) {
                    mask[i] = true;
                }
            }
        }
    }

    private static boolean inside(double px, double pz, double[] t) {
        double d1 = (px - t[2]) * (t[1] - t[3]) - (t[0] - t[2]) * (pz - t[3]);
        double d2 = (px - t[4]) * (t[3] - t[5]) - (t[2] - t[4]) * (pz - t[5]);
        double d3 = (px - t[0]) * (t[5] - t[1]) - (t[4] - t[0]) * (pz - t[1]);
        boolean neg = d1 < 0 || d2 < 0 || d3 < 0;
        boolean pos = d1 > 0 || d2 > 0 || d3 > 0;
        return !(neg && pos);
    }

    private static int to255(double v) {
        int i = (int) Math.round(v * 255.0);
        return i < 0 ? 0 : (i > 255 ? 255 : i);
    }
}
