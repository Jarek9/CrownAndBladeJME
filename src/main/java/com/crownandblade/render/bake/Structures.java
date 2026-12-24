package com.crownandblade.render.bake;

/**
 * Buildings and village furniture, modelled as solids and baked like people.
 *
 * Walls are half-timbered daub, roofs thatch or planks, foundations stone. The
 * surface detail - beams, straw, boards, mortar - comes from small procedural
 * paints evaluated at the lit point, so a cottage is a dozen boxes and still
 * reads as built rather than as a coloured block.
 *
 * Model space as for figures: y up, the front door faces +z.
 */
public final class Structures {

    public enum Kind {
        COTTAGE, LONGHOUSE, BARN
    }

    private static final Mat BEAM = Mat.of(0x4A3220);
    private static final Mat DOOR = Mat.of(0x5A3A22);
    private static final Mat DARK = Mat.of(0x1C1612);
    private static final Mat SHUTTER = Mat.of(0x6E4A2A);
    private static final Mat WATER = Mat.of(0x2C4A5C);
    private static final Mat ROPE = Mat.of(0xB8A478);
    private static final Mat GOLD = Mat.metal(0xD8B048);
    private static final Mat POLE = Mat.of(0x7A5430);
    private static final Mat CHAR = Mat.of(0x2A2420);
    private static final Mat ASH = Mat.of(0x4C4640);

    private final Raster r;
    private final V fwd, left;

    /** Roofs carry snow when set. */
    private boolean snow;

    /**
     * A roof surface under snow: white where it faces the sky, the material
     * showing through at the steep edges and in a few thin patches.
     */
    private Mat snowy(Mat m) {
        if (!snow) {
            return m;
        }
        return Mat.paint((x, y, z, nx, ny, nz, out) -> {
            if (m.paint != null) {
                m.paint.at(x, y, z, nx, ny, nz, out);
            } else {
                out[0] = m.r;
                out[1] = m.g;
                out[2] = m.b;
            }
            double patch = noise(x * 2.3, y * 2.3, z * 2.3);
            double k = Math.max(0, Math.min(1, (ny - 0.25) * 2.6)) * (0.70 + 0.35 * patch);
            k = Math.min(1, k);
            out[0] += (0.93 - out[0]) * k;
            out[1] += (0.95 - out[1]) * k;
            out[2] += (0.99 - out[2]) * k;
        });
    }

    private Structures(Raster r, double yaw) {
        this.r = r;
        this.fwd = V.of(Math.sin(yaw), 0, Math.cos(yaw));
        this.left = V.UP.cross(fwd).norm();
    }

    /** Model yaw for one of eight baked orientations. */
    public static double yaw(int orientation) {
        V f = View.facing(orientation);
        return Math.atan2(f.x, f.z);
    }

    private V w(double x, double y, double z) {
        return left.mul(x).add(V.UP, y).add(fwd, z);
    }

    private V w(V p) {
        return w(p.x, p.y, p.z);
    }

    private V wd(double x, double y, double z) {
        return left.mul(x).add(V.UP, y).add(fwd, z);
    }

    private void box(double cx, double cy, double cz, double hx, double hy, double hz, Mat m) {
        r.box(w(cx, cy, cz), wd(hx, 0, 0), wd(0, hy, 0), wd(0, 0, hz), m);
    }

    private void quad(V a, V b, V c, V d, Mat m) {
        r.quad(w(a), w(b), w(c), w(d), m);
    }

    private void tri(V a, V b, V c, Mat m) {
        r.triangle(w(a), w(b), w(c), m);
    }

    // ------------------------------------------------------------- paints

    private static double hash(int x, int y, int z) {
        long h = x * 374761393L + y * 668265263L + z * 2147483647L;
        h = (h ^ (h >>> 13)) * 1274126177L;
        h ^= h >>> 16;
        return (h & 0xFFFF) / 65535.0;
    }

    private static double noise(double x, double y, double z) {
        int xi = (int) Math.floor(x), yi = (int) Math.floor(y), zi = (int) Math.floor(z);
        double fx = x - xi, fy = y - yi, fz = z - zi;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        fz = fz * fz * (3 - 2 * fz);
        double v = 0;
        for (int i = 0; i < 8; i++) {
            int dx = i & 1, dy = (i >> 1) & 1, dz = (i >> 2) & 1;
            double wgt = (dx == 1 ? fx : 1 - fx) * (dy == 1 ? fy : 1 - fy) * (dz == 1 ? fz : 1 - fz);
            v += wgt * hash(xi + dx, yi + dy, zi + dz);
        }
        return v;
    }

    private static void set(double[] out, int rgb, double k) {
        out[0] = ((rgb >> 16) & 255) / 255.0 * k;
        out[1] = ((rgb >> 8) & 255) / 255.0 * k;
        out[2] = (rgb & 255) / 255.0 * k;
    }

    /** Straw laid in courses down the slope. */
    private static Mat thatch(int rgb, double age) {
        return Mat.paint((x, y, z, nx, ny, nz, out) -> {
            double streak = noise(x * 9 + z * 9, y * 1.2, z * 9 - x * 9);
            double course = 0.5 + 0.5 * Math.sin(y * 26);
            double k = 0.80 + 0.28 * streak - 0.10 * course * course - age;
            set(out, rgb, k);
        });
    }

    /** Vertical boards with dark seams. */
    private static Mat planks(int rgb, double width) {
        return Mat.paint((x, y, z, nx, ny, nz, out) -> {
            double u = Math.abs(nx) > Math.abs(nz) ? z : x;
            double f = u / width - Math.floor(u / width);
            double seam = f < 0.08 ? 0.55 : 1.0;
            double grain = 0.9 + 0.15 * noise(u * 30, y * 3, 0.5);
            set(out, rgb, seam * grain);
        });
    }

    /** Lime-washed daub, slightly blotched. */
    private static Mat daub(int rgb) {
        return Mat.paint((x, y, z, nx, ny, nz, out) -> {
            double n = noise(x * 5, y * 5, z * 5) * 0.6 + noise(x * 17, y * 17, z * 17) * 0.4;
            set(out, rgb, 0.86 + 0.18 * n);
        });
    }

    /** Dressed stone in courses with mortar lines. */
    private static Mat stone(int rgb, double block) {
        return Mat.paint((x, y, z, nx, ny, nz, out) -> {
            double row = Math.floor(y / (block * 0.6));
            double u = (Math.abs(nx) > Math.abs(nz) ? z : x) + (row % 2) * block * 0.5;
            double fu = u / block - Math.floor(u / block);
            double fv = y / (block * 0.6) - row;
            boolean mortar = fu < 0.06 || fv < 0.09;
            double tone = 0.82 + 0.3 * hash((int) Math.floor(u / block), (int) row, 7);
            set(out, mortar ? 0xA49C8C : rgb, mortar ? 1.0 : tone);
        });
    }

    // -------------------------------------------------------------- houses

    /**
     * @param variant 0..3: colour and detail choices
     * @param ruined  burnt shell instead of a standing house
     */
    public static void house(Raster r, Kind kind, int variant, int orientation, boolean ruined) {
        house(r, kind, variant, orientation, ruined, false);
    }

    /** @param snowy winter: roofs under a layer of snow */
    public static void house(Raster r, Kind kind, int variant, int orientation, boolean ruined,
                             boolean snowy) {
        Structures s = new Structures(r, yaw(orientation));
        s.snow = snowy;
        r.ink = 0.55;
        if (ruined) {
            s.ruin(kind, variant);
            return;
        }
        switch (kind) {
            case LONGHOUSE:
                s.longhouse(variant);
                break;
            case BARN:
                s.barn(variant);
                break;
            case COTTAGE:
            default:
                s.cottage(variant);
                break;
        }
    }

    private static final int[] DAUB = {0xE2D4AE, 0xD8C49A, 0xE6DCC4, 0xCDB98E};
    private static final int[] THATCH = {0xC09A52, 0xB08A48, 0xC8A660, 0xA8844A};

    private void cottage(int variant) {
        double hx = 1.55, hz = 1.15, wall = 1.55;
        // Stone footing, then half-timbered walls.
        box(0, 0.12, 0, hx + 0.06, 0.12, hz + 0.06, stone(0x8C8478, 0.32));
        box(0, 0.24 + wall / 2, 0, hx, wall / 2, hz, daub(DAUB[variant & 3]));
        frame(hx, hz, 0.24, wall);
        // Hip roof of thatch, thick and low as a real one is.
        double top = 0.24 + wall;
        roofHip(hx + 0.28, hz + 0.28, top - 0.08, 1.55, 0.55, thatch(THATCH[variant & 3], 0));
        // Door and windows on the front.
        door(0.0, hz);
        window(-0.95, 1.15, hz);
        window(0.95, 1.15, hz);
        sideWindow(hx, 1.15, 0.2);
        // Chimney through the thatch.
        double cx = variant % 2 == 0 ? 0.75 : -0.75;
        box(cx, top + 0.9, -0.25, 0.20, 0.75, 0.20, stone(0x7C746A, 0.22));
        box(cx, top + 1.67, -0.25, 0.24, 0.04, 0.24, stone(0x6A645C, 0.22));
    }

    private void longhouse(int variant) {
        double hx = 2.5, hz = 1.15, wall = 1.35;
        box(0, 0.12, 0, hx + 0.06, 0.12, hz + 0.06, stone(0x847C70, 0.32));
        box(0, 0.24 + wall / 2, 0, hx, wall / 2, hz, planks(variant % 2 == 0 ? 0x7C5634 : 0x6E4C2E, 0.22));
        // Corner posts.
        for (int i = 0; i < 4; i++) {
            double px = (i & 1) == 0 ? -hx : hx, pz = (i & 2) == 0 ? -hz : hz;
            box(px, 0.24 + wall / 2, pz, 0.09, wall / 2 + 0.02, 0.09, BEAM);
        }
        double top = 0.24 + wall;
        roofGable(hx + 0.30, hz + 0.32, top - 0.05, 1.45, thatch(THATCH[(variant + 1) & 3], 0.04), true);
        door(0.0, hz);
        window(-1.4, 1.0, hz);
        window(1.4, 1.0, hz);
        // Crossed gable finials, the longhouse's signature.
        double ridge = top - 0.05 + 1.45;
        for (int e = -1; e <= 1; e += 2) {
            V base = V.of(e * (hx + 0.30), ridge, 0);
            r.capsule(w(base), w(base.add(V.of(e * 0.15, 0.45, 0.25))), 0.05, 0.03, BEAM);
            r.capsule(w(base), w(base.add(V.of(e * 0.15, 0.45, -0.25))), 0.05, 0.03, BEAM);
        }
    }

    private void barn(int variant) {
        double hx = 2.2, hz = 1.7, wall = 2.0;
        box(0, 0.10, 0, hx + 0.06, 0.10, hz + 0.06, stone(0x80786C, 0.34));
        box(0, 0.20 + wall / 2, 0, hx, wall / 2, hz, planks(variant % 2 == 0 ? 0x8A4E30 : 0x7A5636, 0.26));
        double top = 0.20 + wall;
        roofGable(hx + 0.25, hz + 0.30, top - 0.05, 1.7, planks(0x5E4A3A, 0.18), false);
        // Big double doors with a cross brace.
        double dz = hz + 0.012;
        quad(V.of(-0.75, 0.2, dz), V.of(0.75, 0.2, dz), V.of(0.75, 1.75, dz), V.of(-0.75, 1.75, dz),
                planks(0x5C3C24, 0.25));
        r.capsule(w(-0.7, 0.3, dz + 0.02), w(0.7, 1.65, dz + 0.02), 0.045, BEAM);
        r.capsule(w(0.7, 0.3, dz + 0.02), w(-0.7, 1.65, dz + 0.02), 0.045, BEAM);
        // Hay showing through the loft door.
        quad(V.of(-0.4, 2.05, dz), V.of(0.4, 2.05, dz), V.of(0.4, 2.7, dz), V.of(-0.4, 2.7, dz),
                thatch(0xD0B060, 0));
    }

    /** Timber frame laid over daub: sills, plates, posts and braces. */
    private void frame(double hx, double hz, double base, double wall) {
        double t = 0.06;
        double top = base + wall;
        for (int face = 0; face < 4; face++) {
            boolean alongX = face < 2;
            double sign = face % 2 == 0 ? 1 : -1;
            double half = alongX ? hx : hz;
            double off = (alongX ? hz : hx) + 0.012;
            for (int k = -1; k <= 1; k++) {
                double u = k * half;
                V a = alongX ? V.of(u, base, sign * off) : V.of(sign * off, base, u);
                V b = alongX ? V.of(u, top, sign * off) : V.of(sign * off, top, u);
                r.capsule(w(a), w(b), t, BEAM);
            }
            V s0 = alongX ? V.of(-half, base + 0.04, sign * off) : V.of(sign * off, base + 0.04, -half);
            V s1 = alongX ? V.of(half, base + 0.04, sign * off) : V.of(sign * off, base + 0.04, half);
            r.capsule(w(s0), w(s1), t, BEAM);
            r.capsule(w(s0.add(V.of(0, wall - 0.08, 0))), w(s1.add(V.of(0, wall - 0.08, 0))), t, BEAM);
            // Brace from a corner up toward the middle post.
            V c0 = alongX ? V.of(-half, base + 0.1, sign * off) : V.of(sign * off, base + 0.1, -half);
            V c1 = alongX ? V.of(-half * 0.35, top - 0.1, sign * off) : V.of(sign * off, top - 0.1, -half * 0.35);
            r.capsule(w(c0), w(c1), t * 0.8, BEAM);
        }
    }

    private void door(double x, double hz) {
        double z = hz + 0.015;
        quad(V.of(x - 0.32, 0.24, z), V.of(x + 0.32, 0.24, z), V.of(x + 0.32, 1.35, z),
                V.of(x - 0.32, 1.35, z), planks(0x5A3A22, 0.16));
        r.sphere(w(x + 0.2, 0.8, z + 0.03), 0.04, GOLD);
    }

    private void window(double x, double y, double hz) {
        double z = hz + 0.015;
        quad(V.of(x - 0.22, y - 0.2, z), V.of(x + 0.22, y - 0.2, z), V.of(x + 0.22, y + 0.2, z),
                V.of(x - 0.22, y + 0.2, z), DARK);
        quad(V.of(x - 0.42, y - 0.22, z + 0.01), V.of(x - 0.24, y - 0.22, z + 0.01),
                V.of(x - 0.24, y + 0.22, z + 0.01), V.of(x - 0.42, y + 0.22, z + 0.01), SHUTTER);
        quad(V.of(x + 0.24, y - 0.22, z + 0.01), V.of(x + 0.42, y - 0.22, z + 0.01),
                V.of(x + 0.42, y + 0.22, z + 0.01), V.of(x + 0.24, y + 0.22, z + 0.01), SHUTTER);
    }

    private void sideWindow(double hx, double y, double z) {
        double x = hx + 0.015;
        quad(V.of(x, y - 0.2, z - 0.2), V.of(x, y - 0.2, z + 0.2), V.of(x, y + 0.2, z + 0.2),
                V.of(x, y + 0.2, z - 0.2), DARK);
        quad(V.of(-x, y - 0.2, z - 0.2), V.of(-x, y - 0.2, z + 0.2), V.of(-x, y + 0.2, z + 0.2),
                V.of(-x, y + 0.2, z - 0.2), DARK);
    }

    /** Hipped roof: four slopes up to a short ridge along x. */
    private void roofHip(double hx, double hz, double eave, double height, double ridgeHalfFrac, Mat roof) {
        Mat m = snowy(roof);
        double rx = hx * ridgeHalfFrac * 0.6;
        V a = V.of(-hx, eave, hz), b = V.of(hx, eave, hz), c = V.of(hx, eave, -hz), d = V.of(-hx, eave, -hz);
        V ra = V.of(-rx, eave + height, 0), rb = V.of(rx, eave + height, 0);
        quad(a, b, rb, ra, m);
        quad(c, d, ra, rb, m);
        tri(b, c, rb, m);
        tri(d, a, ra, m);
        // Thickness at the eaves so the thatch reads as a heavy mat.
        V up = V.of(0, 0.16, 0);
        quad(a.add(up.mul(-1)), b.add(up.mul(-1)), b, a, m.shade(0.7));
        quad(b.add(up.mul(-1)), c.add(up.mul(-1)), c, b, m.shade(0.7));
        quad(d.add(up.mul(-1)), a.add(up.mul(-1)), a, d, m.shade(0.7));
        r.capsule(w(ra), w(rb), 0.10, m.shade(0.85));
    }

    /** Gable roof with the ridge along x; gable ends are walled. */
    private void roofGable(double hx, double hz, double eave, double height, Mat roof, boolean thick) {
        Mat m = snowy(roof);
        V a = V.of(-hx, eave, hz), b = V.of(hx, eave, hz), c = V.of(hx, eave, -hz), d = V.of(-hx, eave, -hz);
        V ra = V.of(-hx, eave + height, 0), rb = V.of(hx, eave + height, 0);
        quad(a, b, rb, ra, m);
        quad(c, d, ra, rb, m);
        // Gable walls sit inside the overhang.
        double gx = hx - 0.28;
        Mat gable = planks(0x6A4A2C, 0.2);
        tri(V.of(-gx, eave, hz - 0.3), V.of(-gx, eave, -hz + 0.3), V.of(-gx, eave + height - 0.1, 0), gable);
        tri(V.of(gx, eave, hz - 0.3), V.of(gx, eave, -hz + 0.3), V.of(gx, eave + height - 0.1, 0), gable);
        if (thick) {
            V up = V.of(0, 0.15, 0);
            quad(a.add(up.mul(-1)), b.add(up.mul(-1)), b, a, m.shade(0.7));
        }
        r.capsule(w(ra), w(rb), thick ? 0.09 : 0.06, m.shade(0.8));
        // Barge boards along the gable edges.
        r.capsule(w(a), w(ra), 0.05, BEAM);
        r.capsule(w(d), w(ra), 0.05, BEAM);
        r.capsule(w(b), w(rb), 0.05, BEAM);
        r.capsule(w(c), w(rb), 0.05, BEAM);
    }

    private void ruin(Kind kind, int variant) {
        double hx = kind == Kind.COTTAGE ? 1.55 : (kind == Kind.LONGHOUSE ? 2.5 : 2.2);
        double hz = kind == Kind.BARN ? 1.7 : 1.15;
        box(0, 0.12, 0, hx + 0.06, 0.12, hz + 0.06, stone(0x5A544C, 0.32));
        Mat burnt = daub(0x3E3630);
        // Broken wall stubs of uneven height.
        int segments = 6;
        for (int face = 0; face < 4; face++) {
            boolean alongX = face < 2;
            double sign = face % 2 == 0 ? 1 : -1;
            double half = alongX ? hx : hz;
            double off = alongX ? hz : hx;
            for (int k = 0; k < segments; k++) {
                double u0 = -half + 2 * half * k / segments;
                double u1 = -half + 2 * half * (k + 1) / segments;
                double h = 0.3 + 0.9 * hash(k, face, variant);
                double cu = (u0 + u1) / 2, hu = (u1 - u0) / 2;
                if (alongX) {
                    box(cu, 0.24 + h / 2, sign * off, hu, h / 2, 0.08, burnt);
                } else {
                    box(sign * off, 0.24 + h / 2, cu, 0.08, h / 2, hu, burnt);
                }
            }
        }
        // Fallen, charred beams and a heap of ash inside.
        r.capsule(w(-hx * 0.8, 0.35, -hz * 0.4), w(hx * 0.6, 0.9, hz * 0.3), 0.08, CHAR);
        r.capsule(w(-hx * 0.3, 0.3, hz * 0.6), w(hx * 0.7, 0.3, -hz * 0.5), 0.07, CHAR);
        r.ellipsoid(w(0, 0.24, 0), wd(hx * 0.7, 0, 0), wd(0, 0.18, 0), wd(0, 0, hz * 0.7), ASH);
        r.capsule(w(hx * 0.9, 0.24, -hz * 0.9), w(hx * 0.85, 1.9, -hz * 0.95), 0.09, CHAR);
    }

    // ------------------------------------------------------------- centres

    public static void well(Raster r) {
        Structures s = new Structures(r, yaw(1));
        r.ink = 0.55;
        Mat st = stone(0x8E877C, 0.28);
        int n = 18;
        double ro = 0.78, ri = 0.58, h = 0.75;
        for (int i = 0; i < n; i++) {
            double a0 = 2 * Math.PI * i / n, a1 = 2 * Math.PI * (i + 1) / n;
            V o0 = V.of(Math.cos(a0) * ro, 0, Math.sin(a0) * ro), o1 = V.of(Math.cos(a1) * ro, 0, Math.sin(a1) * ro);
            V n0 = V.of(Math.cos(a0), 0, Math.sin(a0)), n1 = V.of(Math.cos(a1), 0, Math.sin(a1));
            V t0 = o0.add(V.of(0, h, 0)), t1 = o1.add(V.of(0, h, 0));
            r.triangle(s.w(o0), s.w(o1), s.w(t1), s.wd(n0.x, 0, n0.z), s.wd(n1.x, 0, n1.z), s.wd(n1.x, 0, n1.z), st);
            r.triangle(s.w(o0), s.w(t1), s.w(t0), s.wd(n0.x, 0, n0.z), s.wd(n1.x, 0, n1.z), s.wd(n0.x, 0, n0.z), st);
            V i0 = V.of(Math.cos(a0) * ri, h, Math.sin(a0) * ri), i1 = V.of(Math.cos(a1) * ri, h, Math.sin(a1) * ri);
            s.quad(t0, t1, i1, i0, stone(0x9E978C, 0.2));
            V i0b = i0.add(V.of(0, -0.6, 0)), i1b = i1.add(V.of(0, -0.6, 0));
            s.quad(i0, i1, i1b, i0b, Mat.of(0x403A34));
        }
        r.ellipsoid(s.w(0, h - 0.25, 0), s.wd(ri, 0, 0), s.wd(0, 0.01, 0), s.wd(0, 0, ri), WATER);
        // Posts, little roof and the windlass.
        for (int e = -1; e <= 1; e += 2) {
            r.capsule(s.w(e * 0.7, 0.2, 0), s.w(e * 0.7, 1.75, 0), 0.06, POLE);
        }
        r.capsule(s.w(-0.8, 1.35, 0), s.w(0.8, 1.35, 0), 0.06, Mat.of(0x6A4A2A));
        r.capsule(s.w(0.1, 1.35, 0), s.w(0.1, 0.9, 0), 0.012, ROPE);
        r.box(s.w(0.1, 0.82, 0), s.wd(0.1, 0, 0), s.wd(0, 0.09, 0), s.wd(0, 0, 0.1), Mat.of(0x6A4A2A));
        s.roofGable(0.95, 0.75, 1.72, 0.55, thatch(0xB8924E, 0), true);
    }

    /**
     * A water mill on a river bank: a timber mill house under a thatched
     * roof, and on the side facing the river a big undershot wheel of
     * spokes and paddles, its bottom in the stream.
     */
    public static void mill(Raster r, int orientation) {
        Structures s = new Structures(r, yaw(orientation));
        r.ink = 0.5;
        Mat plank = Mat.paint((x, y, z, nx, ny, nz, out) -> {
            double grain = 0.88 + 0.12 * Math.sin(y * 31 + Math.sin(x * 3 + z * 3) * 2);
            out[0] = 0.47 * grain;
            out[1] = 0.33 * grain;
            out[2] = 0.20 * grain;
        });
        Mat dark = Mat.of(0x3A2818);
        Mat st = stone(0x8E877C, 0.28);
        // Stone footing, timber house.
        s.box(0, 0.25, 0, 1.25, 0.25, 1.05, st);
        s.box(0, 1.2, -0.1, 1.15, 0.75, 0.9, plank);
        s.box(0, 0.75, -1.01, 0.32, 0.55, 0.02, dark);
        s.box(0.7, 1.45, -1.01, 0.18, 0.2, 0.02, dark);
        s.roofGable(1.4, 1.15, 1.95, 1.05, thatch(0xA88A50, 0), true);
        // The wheel stands out over the water on the river side, its axle
        // through the wall.
        double cz = 1.6, cy = 1.05, rad = 1.2;
        r.capsule(s.w(0, cy, 0.7), s.w(0, cy, cz + 0.25), 0.07, dark);
        int spokes = 8, rim = 16;
        for (int i = 0; i < spokes; i++) {
            double a = 2 * Math.PI * i / spokes;
            double y = cy + Math.sin(a) * rad, xo = Math.cos(a) * rad;
            // The wheel turns about the axle, which runs along local z;
            // spokes and paddles lie in the x-y plane round it.
            V hub = V.of(0, cy, cz);
            V tip = V.of(xo, y, cz);
            r.capsule(s.w(hub), s.w(tip), 0.04, plank);
            r.box(s.w(tip), s.wd(Math.cos(a) * 0.05, Math.sin(a) * 0.05, 0), s.wd(-Math.sin(a) * 0.22, Math.cos(a) * 0.22, 0),
                    s.wd(0, 0, 0.36), plank);
        }
        // A rim at front and back of the paddles.
        for (int k = -1; k <= 1; k += 2) {
            double zz = cz + k * 0.32;
            for (int i = 0; i < rim; i++) {
                double a0 = 2 * Math.PI * i / rim, a1 = 2 * Math.PI * (i + 1) / rim;
                r.capsule(s.w(Math.cos(a0) * rad, cy + Math.sin(a0) * rad, zz),
                        s.w(Math.cos(a1) * rad, cy + Math.sin(a1) * rad, zz), 0.045, plank);
            }
        }
    }

    /**
     * The ruin of an old hill fort: the stumps of a square keep and of a
     * curtain wall round it, broken to different heights, a fallen tower
     * and rubble in the grass. About twelve units across.
     */
    public static void ruin(Raster r) {
        Structures s = new Structures(r, yaw(1));
        r.ink = 0.5;
        Mat wall = stone(0x8A8478, 0.30);
        Mat top = stone(0x6E7A58, 0.25);
        // Curtain wall: a ring of segments, every so often broken down to
        // the footings, with its height wandering where it still stands.
        int segs = 16;
        double rad = 5.2;
        for (int i = 0; i < segs; i++) {
            double a0 = 2 * Math.PI * i / segs + 0.1, a1 = 2 * Math.PI * (i + 1) / segs + 0.1;
            double gap = hash(i * 13 + 7);
            if (gap < 0.22) {
                continue;
            }
            double h = gap < 0.4 ? 0.35 : 0.6 + hash(i * 5 + 1) * 1.5;
            double am = (a0 + a1) / 2;
            double len = rad * Math.sin((a1 - a0) / 2) * 1.02;
            V c = V.of(Math.cos(am) * rad, h / 2, Math.sin(am) * rad);
            V along = V.of(-Math.sin(am), 0, Math.cos(am)).mul(len);
            V out = V.of(Math.cos(am), 0, Math.sin(am)).mul(0.32);
            r.box(s.w(c), s.wd(along.x, 0, along.z), s.wd(0, h / 2, 0), s.wd(out.x, 0, out.z), wall);
            // Turf on the broken top.
            r.box(s.w(c.x, h + 0.04, c.z), s.wd(along.x * 0.95, 0, along.z * 0.95), s.wd(0, 0.05, 0),
                    s.wd(out.x * 1.05, 0, out.z * 1.05), top);
        }
        // The keep: three walls still standing to different heights, the
        // fourth gone, and a dark doorway.
        double k = 1.6;
        double[][] keep = {{0, -k, 3.4}, {k, 0, 2.6}, {0, k, 1.4}};
        for (int i = 0; i < keep.length; i++) {
            double[] w = keep[i];
            double h = w[2];
            boolean ew = w[0] == 0;
            s.box(w[0], h / 2, w[1], ew ? k + 0.3 : 0.3, h / 2, ew ? 0.3 : k + 0.3, wall);
            s.box(w[0], h + 0.04, w[1], ew ? k + 0.25 : 0.32, 0.05, ew ? 0.32 : k + 0.25, top);
        }
        s.box(0, 0.75, -k - 0.31, 0.45, 0.75, 0.02, DARK);
        // Windows in the tallest wall.
        s.box(-0.7, 2.6, -k - 0.31, 0.16, 0.3, 0.02, DARK);
        s.box(0.7, 2.6, -k - 0.31, 0.16, 0.3, 0.02, DARK);
        // A tower that fell outwards long ago, lying as a line of drums.
        for (int i = 0; i < 5; i++) {
            r.ellipsoid(s.w(3.2 + i * 0.75, 0.45, 2.6 + i * 0.45), s.wd(0.5, 0, 0.3), s.wd(0, 0.45, 0),
                    s.wd(-0.25, 0, 0.45), wall);
        }
        // Rubble.
        for (int i = 0; i < 22; i++) {
            double a = hash(i * 3 + 11) * Math.PI * 2;
            double d = 1.0 + hash(i * 7 + 3) * 5.0;
            double sz = 0.15 + hash(i * 11 + 5) * 0.3;
            r.sphere(s.w(Math.cos(a) * d, sz * 0.6, Math.sin(a) * d), sz, wall);
        }
    }

    /**
     * The ruin made good: the curtain wall built back up, its old breaches
     * stopped with a timber palisade, a gate of new planks, and the keep
     * roofed again. The same footprint as the ruin.
     */
    public static void fort(Raster r) {
        Structures s = new Structures(r, yaw(1));
        r.ink = 0.5;
        Mat wall = stone(0x8A8478, 0.30);
        Mat timber = Mat.of(0x6E4C2C);
        Mat stake = Mat.of(0x7A5634);
        int segs = 16;
        double rad = 5.2;
        for (int i = 0; i < segs; i++) {
            double a0 = 2 * Math.PI * i / segs + 0.1, a1 = 2 * Math.PI * (i + 1) / segs + 0.1;
            double am = (a0 + a1) / 2;
            double len = rad * Math.sin((a1 - a0) / 2) * 1.02;
            V along = V.of(-Math.sin(am), 0, Math.cos(am)).mul(len);
            V out = V.of(Math.cos(am), 0, Math.sin(am)).mul(0.32);
            double gap = hash(i * 13 + 7);
            if (i == 4) {
                // The gate: two timber posts and a plank door between them.
                V c = V.of(Math.cos(am) * rad, 1.1, Math.sin(am) * rad);
                r.box(s.w(c), s.wd(along.x * 0.9, 0, along.z * 0.9), s.wd(0, 1.1, 0), s.wd(out.x * 0.5, 0, out.z * 0.5), timber);
                for (int k = -1; k <= 1; k += 2) {
                    V p = c.add(along.mul(k * 1.05));
                    r.box(s.w(p.x, 1.4, p.z), s.wd(0.22, 0, 0), s.wd(0, 1.4, 0), s.wd(0, 0, 0.22), stake);
                }
                continue;
            }
            // Stone where the old wall stood; where it had fallen, a palisade.
            double stoneH = gap < 0.4 ? 0.5 : 1.7;
            V c = V.of(Math.cos(am) * rad, stoneH / 2, Math.sin(am) * rad);
            r.box(s.w(c), s.wd(along.x, 0, along.z), s.wd(0, stoneH / 2, 0), s.wd(out.x, 0, out.z), wall);
            int stakes = 5;
            for (int k = 0; k < stakes; k++) {
                double t = (k + 0.5) / stakes * 2 - 1;
                V p = c.add(along.mul(t));
                double top = stoneH + (gap < 0.4 ? 1.5 : 0.55) + hash(i * 31 + k) * 0.15;
                r.capsule(s.w(p.x, stoneH, p.z), s.w(p.x, top, p.z), 0.12, 0.06, stake);
            }
        }
        // The keep, its walls whole again under a new roof.
        double k = 1.6;
        s.box(0, 1.6, -k, k + 0.3, 1.6, 0.3, wall);
        s.box(k, 1.6, 0, 0.3, 1.6, k + 0.3, wall);
        s.box(0, 1.6, k, k + 0.3, 1.6, 0.3, wall);
        s.box(-k, 1.6, 0, 0.3, 1.6, k + 0.3, wall);
        s.box(0, 0.75, -k - 0.31, 0.45, 0.75, 0.02, DARK);
        s.box(-0.7, 2.4, -k - 0.31, 0.16, 0.3, 0.02, DARK);
        s.box(0.7, 2.4, -k - 0.31, 0.16, 0.3, 0.02, DARK);
        s.roofGable(k + 0.5, k + 0.5, 3.2, 1.6, thatch(0x7A6040, 0), true);
        // Timber and firewood stacked in the yard.
        for (int i = 0; i < 4; i++) {
            r.capsule(s.w(3.0, 0.18 + i * 0.05, -1.5 + i * 0.35), s.w(4.3, 0.18 + i * 0.05, -1.2 + i * 0.35), 0.16, timber);
        }
    }

    /** A ring of standing stones, some leaning, one fallen, and a flat altar stone. */
    public static void stones(Raster r) {
        Structures s = new Structures(r, yaw(1));
        r.ink = 0.55;
        Mat grey = stone(0x8C8A82, 0.35);
        Mat lichen = Mat.paint((x, y, z, nx, ny, nz, out) -> {
            double n = Math.sin(x * 17 + Math.sin(z * 13) * 2) * Math.sin(y * 21 + Math.sin(x * 11) * 2);
            double moss = Math.max(0, n) * 0.5 + Math.max(0, ny - 0.5) * 0.6;
            double k = 0.85 + 0.15 * Math.sin(x * 51 + y * 37);
            out[0] = (0.55 - moss * 0.15) * k;
            out[1] = (0.54 + moss * 0.05) * k;
            out[2] = (0.50 - moss * 0.20) * k;
        });
        int n = 11;
        double rad = 3.4;
        for (int i = 0; i < n; i++) {
            double a = 2 * Math.PI * i / n;
            double h = 1.3 + hash(i * 17 + 3) * 1.1;
            double lean = (hash(i * 5 + 9) - 0.5) * 0.35;
            V base = V.of(Math.cos(a) * rad, 0, Math.sin(a) * rad);
            if (i == 4) {
                // Fallen: lying in the grass where it toppled outwards.
                r.box(s.w(Math.cos(a) * (rad + 1.0), 0.25, Math.sin(a) * (rad + 1.0)),
                        s.wd(Math.cos(a) * h * 0.5, 0, Math.sin(a) * h * 0.5), s.wd(0, 0.25, 0),
                        s.wd(-Math.sin(a) * 0.35, 0, Math.cos(a) * 0.35), lichen);
                continue;
            }
            V tangent = V.of(-Math.sin(a), 0, Math.cos(a));
            V up = V.of(Math.cos(a) * lean, 1, Math.sin(a) * lean).norm();
            V c = base.add(up.mul(h / 2));
            r.box(s.w(c), s.wd(tangent.x * 0.38, 0, tangent.z * 0.38), s.wd(up.x * h / 2, up.y * h / 2, up.z * h / 2),
                    s.wd(Math.cos(a) * 0.22, 0, Math.sin(a) * 0.22), i % 3 == 0 ? grey : lichen);
        }
        // The altar stone in the middle.
        s.box(0, 0.22, 0, 0.9, 0.22, 0.5, grey);
    }

    /**
     * A beacon: a ring of stones on a hilltop with a tall post in the middle
     * and logs leaned against it - none, half a pyre, or all of it.
     */
    public static void beacon(Raster r, int stage) {
        Structures s = new Structures(r, yaw(1));
        r.ink = 0.55;
        Mat st = stone(0x8E877C, 0.28);
        int ring = 13;
        for (int i = 0; i < ring; i++) {
            double a = 2 * Math.PI * i / ring;
            double w = 0.20 + 0.07 * hash(i * 5 + 3);
            r.ellipsoid(s.w(Math.cos(a) * 1.35, 0.10, Math.sin(a) * 1.35), s.wd(w, 0, 0),
                    s.wd(0, 0.17 + 0.05 * hash(i * 3 + 1), 0), s.wd(0, 0, w), st);
        }
        // Old ash inside the ring.
        r.ellipsoid(s.w(0, 0.02, 0), s.wd(1.15, 0, 0), s.wd(0, 0.04, 0), s.wd(0, 0, 1.15), ASH);
        r.capsule(s.w(0, 0, 0), s.w(0, 2.7, 0), 0.07, POLE);
        Mat[] logs = {Mat.of(0x7A5636), Mat.of(0x8A6440), Mat.of(0x684628)};
        int n = stage == 0 ? 0 : stage == 1 ? 7 : 15;
        for (int i = 0; i < n; i++) {
            double a = i * 2.39996;
            double foot = 0.75 + 0.22 * hash(i * 7 + 5);
            double top = (stage == 1 ? 1.35 : 2.05) + 0.35 * hash(i * 11 + 2);
            r.capsule(s.w(Math.cos(a) * foot, 0.06, Math.sin(a) * foot),
                    s.w(Math.cos(a) * 0.09, top, Math.sin(a) * 0.09), 0.085, logs[i % 3]);
        }
        if (stage == 2) {
            // Brushwood at the foot, and a rope to hold it all together.
            for (int i = 0; i < 10; i++) {
                double a = i * 0.628 + 0.2;
                r.sphere(s.w(Math.cos(a) * 0.86, 0.16, Math.sin(a) * 0.86), 0.17, Mat.of(0x5C5A30));
            }
            for (int i = 0; i < 12; i++) {
                double a0 = i * Math.PI / 6, a1 = (i + 1) * Math.PI / 6;
                r.capsule(s.w(Math.cos(a0) * 0.47, 1.25, Math.sin(a0) * 0.47),
                        s.w(Math.cos(a1) * 0.47, 1.25, Math.sin(a1) * 0.47), 0.03, ROPE);
            }
        }
    }

    /** A post at a ford: whitewashed bands, a wisp of straw tied at the top, stones packed round the foot. */
    public static void fordPost(Raster r) {
        Structures s = new Structures(r, yaw(1));
        r.ink = 0.5;
        Mat white = Mat.of(0xDCD6C4);
        r.capsule(s.w(0, 0, 0), s.w(0.04, 1.75, 0.02), 0.085, POLE);
        r.capsule(s.w(0.012, 0.62, 0.006), s.w(0.02, 0.92, 0.01), 0.095, white);
        r.capsule(s.w(0.028, 1.22, 0.014), s.w(0.036, 1.48, 0.018), 0.095, white);
        for (int i = 0; i < 5; i++) {
            double a = i * 1.257;
            r.capsule(s.w(0.04, 1.78, 0.02), s.w(0.04 + Math.cos(a) * 0.2, 1.62, 0.02 + Math.sin(a) * 0.2), 0.028, ROPE);
            r.ellipsoid(s.w(Math.cos(a) * 0.2, 0.05, Math.sin(a) * 0.2), s.wd(0.13, 0, 0), s.wd(0, 0.10, 0),
                    s.wd(0, 0, 0.12), stone(0x8E877C, 0.28));
        }
    }

    /** A wayside shrine: a stone plinth, a little gabled roof over a carved figure, a candle. */
    public static void shrine(Raster r) {
        Structures s = new Structures(r, yaw(1));
        r.ink = 0.55;
        Mat st = stone(0x9A9284, 0.25);
        s.box(0, 0.25, 0, 0.42, 0.25, 0.42, st);
        s.box(0, 0.95, 0, 0.12, 0.45, 0.12, Mat.of(0x6E4A2A));
        // The niche: a box on the post with a figure in it.
        s.box(0, 1.55, 0, 0.32, 0.28, 0.24, Mat.of(0x5A3A22));
        s.box(0, 1.55, 0.25, 0.22, 0.2, 0.01, DARK);
        r.capsule(s.w(0, 1.42, 0.24), s.w(0, 1.66, 0.24), 0.06, Mat.of(0xD8CCA8));
        r.sphere(s.w(0, 1.7, 0.24), 0.05, Mat.of(0xD8CCA8));
        s.roofGable(0.42, 0.34, 2.0, 0.22, thatch(0x7A5A3A, 0), true);
        // A candle and a posy at the foot.
        r.capsule(s.w(0.25, 0.5, 0.3), s.w(0.25, 0.62, 0.3), 0.03, Mat.of(0xF0E8D0));
        r.sphere(s.w(-0.22, 0.55, 0.32), 0.07, Mat.of(0xC8A040));
        r.sphere(s.w(-0.12, 0.55, 0.34), 0.05, Mat.of(0xB04848));
    }

    private static double hash(int i) {
        long h = i * 0x9E3779B97F4A7C15L;
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        return ((h >>> 11) & 0x1FFFFFFFFFFFFFL) / (double) (1L << 53);
    }

    /** A boulder lying in the heather: a weathered lump of grey stone, lichened, half sunk. */
    public static void boulder(Raster r, int variant) {
        Structures s = new Structures(r, yaw(variant * 2 + 1));
        r.ink = 0.5;
        Mat rock = Mat.paint((x, y, z, nx, ny, nz, out) -> {
            double n = Math.sin(x * 11 + Math.sin(z * 9) * 2) * Math.sin(y * 15 + Math.sin(x * 7) * 2);
            double f = Math.sin(x * 41 + z * 29) * Math.sin(y * 47 - x * 17);
            double k = 0.80 + 0.12 * n + 0.07 * f;
            double moss = Math.max(0, ny - 0.55) * (0.6 + 0.4 * n);
            out[0] = (0.56 - moss * 0.16) * k;
            out[1] = (0.55 + moss * 0.02) * k;
            out[2] = (0.51 - moss * 0.18) * k;
        });
        double w = 0.9 + hash(variant * 7 + 1) * 0.4;
        r.ellipsoid(s.w(0, 0.35, 0), s.wd(w, 0, 0), s.wd(0, 0.62 + hash(variant * 3 + 2) * 0.3, 0),
                s.wd(0, 0, 0.75), rock);
        if (variant % 2 == 1) {
            // A second, smaller stone shouldered against the first.
            r.ellipsoid(s.w(0.85, 0.22, 0.4), s.wd(0.5, 0, 0), s.wd(0, 0.4, 0), s.wd(0, 0, 0.42), rock);
        }
        if (variant >= 2) {
            r.sphere(s.w(-0.9, 0.1, 0.5), 0.22, rock);
        }
    }

    /**
     * An iron mine in the hillside: a mound of grey rock, a timbered adit
     * going into it, and a spoil heap of rust-red ore beside the mouth.
     */
    public static void mine(Raster r) {
        Structures s = new Structures(r, yaw(1));
        r.ink = 0.55;
        // Raw rock, mottled and lichened - not the dressed stone of a wall.
        Mat rock = Mat.paint((x, y, z, nx, ny, nz, out) -> {
            double n = Math.sin(x * 13 + Math.sin(z * 11) * 2) * Math.sin(y * 17 + Math.sin(x * 9) * 2);
            double f = Math.sin(x * 47 + z * 31) * Math.sin(y * 53 - x * 19);
            double k = 0.82 + 0.12 * n + 0.06 * f;
            double moss = Math.max(0, ny - 0.6) * (0.5 + 0.5 * n);
            out[0] = (0.50 - moss * 0.12) * k;
            out[1] = (0.48 + moss * 0.05) * k;
            out[2] = (0.45 - moss * 0.12) * k;
        });
        // The outcrop: a few great boulders shouldered together.
        double[][] stones = {{0, 0.55, -0.35, 1.05}, {-0.9, 0.38, -0.1, 0.72}, {0.95, 0.4, -0.2, 0.75},
            {0.35, 0.95, -0.7, 0.8}, {-0.45, 0.85, -0.75, 0.7}};
        for (double[] b : stones) {
            r.ellipsoid(s.w(b[0], b[1], b[2]), s.wd(b[3], 0, 0), s.wd(0, b[3] * 0.72, 0),
                    s.wd(0, 0, b[3] * 0.9), rock);
        }
        // The adit: a dark mouth under a timber frame.
        s.quad(V.of(-0.36, 0.0, 0.62), V.of(0.36, 0.0, 0.62), V.of(0.36, 0.78, 0.55), V.of(-0.36, 0.78, 0.55), DARK);
        for (int e = -1; e <= 1; e += 2) {
            r.capsule(s.w(e * 0.42, 0.0, 0.66), s.w(e * 0.42, 0.88, 0.62), 0.065, BEAM);
        }
        r.capsule(s.w(-0.55, 0.88, 0.63), s.w(0.55, 0.88, 0.63), 0.07, BEAM);
        // Spoil heap of ore, and a pick left against it.
        Mat ore = Mat.paint((x, y, z, nx, ny, nz, out) -> {
            double k = 0.75 + 0.35 * Math.sin(x * 41 + Math.sin(z * 37) * 3) * Math.sin(y * 33);
            out[0] = 0.52 * k;
            out[1] = 0.26 * k;
            out[2] = 0.16 * k;
        });
        for (int i = 0; i < 6; i++) {
            double a = i * 1.1;
            r.sphere(s.w(1.05 + Math.cos(a) * 0.25, 0.12 + (i % 3) * 0.05, 0.75 + Math.sin(a) * 0.2), 0.16, ore);
        }
        r.capsule(s.w(0.75, 0.05, 0.95), s.w(0.95, 0.65, 0.85), 0.03, POLE);
        r.capsule(s.w(0.82, 0.62, 0.86), s.w(1.08, 0.66, 0.86), 0.025, Mat.metal(0x7C828C));
    }

    public static void monument(Raster r) {
        Structures s = new Structures(r, yaw(1));
        r.ink = 0.55;
        s.box(0, 0.15, 0, 1.0, 0.15, 1.0, stone(0x8A8478, 0.35));
        s.box(0, 0.42, 0, 0.75, 0.12, 0.75, stone(0x948E82, 0.3));
        s.box(0, 0.64, 0, 0.5, 0.10, 0.5, stone(0x9C968A, 0.25));
        // Tapered obelisk.
        double b = 0.32, t = 0.18, y0 = 0.74, y1 = 3.4;
        Mat st = stone(0xA8A294, 0.3);
        V[] lo = {V.of(-b, y0, -b), V.of(b, y0, -b), V.of(b, y0, b), V.of(-b, y0, b)};
        V[] hi = {V.of(-t, y1, -t), V.of(t, y1, -t), V.of(t, y1, t), V.of(-t, y1, t)};
        for (int i = 0; i < 4; i++) {
            int j = (i + 1) % 4;
            s.quad(lo[i], lo[j], hi[j], hi[i], st);
        }
        V apex = V.of(0, y1 + 0.35, 0);
        for (int i = 0; i < 4; i++) {
            s.tri(hi[i], hi[(i + 1) % 4], apex, GOLD);
        }
    }

    // --------------------------------------------------------- animated bits

    public static final int BANNER_FRAMES = 8;

    /** A pole and a faction cloth, flapping. */
    public static void banner(Raster r, int frame) {
        r.ink = 0.7;
        double h = 3.6;
        r.capsule(V.of(0, 0, 0), V.of(0, h, 0), 0.05, 0.04, POLE);
        r.sphere(V.of(0, h + 0.05, 0), 0.08, GOLD);
        double phase = frame * 2 * Math.PI / BANNER_FRAMES;
        int cols = 10, rows = 5;
        double len = 1.9, ht = 1.15, top = h - 0.12;
        V along = View.RIGHT.mul(0.6).add(View.TOWARD.mul(-0.8)).add(V.UP, 0).norm();
        along = V.of(along.x, 0, along.z).norm();
        V side = V.UP.cross(along).norm();
        V[][] grid = new V[cols + 1][rows + 1];
        for (int i = 0; i <= cols; i++) {
            double u = i / (double) cols;
            double wave = Math.sin(phase - u * 5.0) * 0.16 * u;
            double sag = -0.12 * u * u;
            for (int j = 0; j <= rows; j++) {
                double v = j / (double) rows;
                // Swallow-tail: the fly end is notched.
                double tail = u > 0.82 ? Math.abs(v - 0.5) < (u - 0.82) * 1.6 ? -1 : 0 : 0;
                V p = along.mul(len * u).add(V.UP, top - ht * v + sag).add(side, wave);
                grid[i][j] = tail < 0 ? null : p;
            }
        }
        Mat cloth = Mat.team(1.25);
        for (int i = 0; i < cols; i++) {
            for (int j = 0; j < rows; j++) {
                V a = grid[i][j], b = grid[i + 1][j], c = grid[i + 1][j + 1], d = grid[i][j + 1];
                if (a == null || b == null || c == null || d == null) {
                    continue;
                }
                r.triangle(a, b, c, cloth);
                r.triangle(a, c, d, cloth);
            }
        }
    }

    public static final int FIRE_FRAMES = 8;

    /** One tongue of flame, about a unit tall. */
    public static void fire(Raster r, int frame) {
        r.castShadow = false;
        r.ink = 0.0;
        double ph = frame * 2 * Math.PI / FIRE_FRAMES;
        Mat outer = flame(0.0);
        Mat mid = flame(0.35);
        Mat core = flame(0.75);
        for (int k = 0; k < 5; k++) {
            double a = k * 1.7 + ph * (k % 2 == 0 ? 1 : -1);
            double hgt = 0.55 + 0.35 * (0.5 + 0.5 * Math.sin(ph * 2 + k * 2.1));
            double x = Math.cos(k * 2.4) * 0.22, z = Math.sin(k * 2.4) * 0.22;
            V base = V.of(x, 0.1, z);
            V tip = V.of(x + 0.08 * Math.sin(a), hgt, z + 0.08 * Math.cos(a));
            r.capsule(base, tip, 0.17, 0.02, outer);
        }
        r.capsule(V.of(0, 0.08, 0), V.of(0.05 * Math.sin(ph), 0.6 + 0.12 * Math.sin(ph * 3), 0), 0.15, 0.03, mid);
        r.capsule(V.of(0, 0.06, 0), V.of(0, 0.32, 0), 0.10, 0.03, core);
    }

    public static final int SOUL_FRAMES = 4;

    /**
     * A departing soul: a small pale figure trailing into a wisp, arms raised.
     * Powermonger let the dead rise to the sky, and it is the one touch that
     * makes a skirmish read as lives lost rather than units removed.
     */
    public static void soul(Raster r, int frame) {
        r.castShadow = false;
        r.ink = 0.25;
        double sway = Math.sin(frame * Math.PI * 2 / SOUL_FRAMES);
        Mat glow = Mat.paint((x, y, z, nx, ny, nz, out) -> {
            double facing = Math.max(0, nx * View.TOWARD.x + ny * View.TOWARD.y + nz * View.TOWARD.z);
            double k = 0.72 + 0.28 * facing;
            out[0] = 0.78 * k;
            out[1] = 0.90 * k;
            out[2] = 1.00 * k;
        }).glowing();
        V right = View.RIGHT;
        r.capsule(V.of(0, 0.05, 0).add(right, 0.10 * sway), V.of(0, 0.55, 0), 0.02, 0.17, glow);
        r.capsule(V.of(0, 0.55, 0), V.of(0, 1.15, 0), 0.19, 0.12, glow);
        r.sphere(V.of(0, 1.32, 0), 0.11, glow);
        for (int side = -1; side <= 1; side += 2) {
            V shoulder = V.of(0, 1.12, 0).add(right, side * 0.12);
            V hand = shoulder.add(right, side * (0.22 + 0.04 * sway)).add(V.UP, 0.32 + 0.05 * side * sway);
            r.capsule(shoulder, hand, 0.05, 0.035, glow);
        }
    }

    /** Emissive flame colour, hotter at the root and toward the core. */
    private static Mat flame(double heat) {
        Mat m = Mat.paint((x, y, z, nx, ny, nz, out) -> {
            double h = Math.max(0, Math.min(1, heat + 0.6 - y * 0.9));
            double rim = 0.75 + 0.25 * Math.max(0, nx * View.TOWARD.x + ny * View.TOWARD.y + nz * View.TOWARD.z);
            out[0] = Math.min(1, (0.85 + 0.15 * h) * rim);
            out[1] = Math.min(1, (0.22 + 0.68 * h * h) * rim);
            out[2] = Math.min(1, 0.05 + 0.35 * h * h * h);
        });
        return m.glowing();
    }

    /** A soft grey puff for chimney and burning smoke. */
    public static void smoke(Raster r) {
        r.castShadow = false;
        r.ink = 0.0;
        Mat m = Mat.of(0x8C8884);
        r.sphere(V.of(0, 0.4, 0), 0.32, m);
        r.sphere(V.of(0.18, 0.5, 0.05), 0.24, m.shade(1.08));
        r.sphere(V.of(-0.16, 0.48, -0.06), 0.22, m.shade(0.95));
    }

    // ---------------------------------------------------------------- boat

    private static final Mat PLANK = Mat.paint((x, y, z, nx, ny, nz, out) -> {
        // Clinker strakes: overlapping planks read as bands along the hull.
        double band = (y * 9.0) - Math.floor(y * 9.0);
        double k = band < 0.16 ? 0.72 : 0.92 + 0.06 * Math.sin(z * 13 + y * 5);
        out[0] = 0.55 * k;
        out[1] = 0.37 * k;
        out[2] = 0.20 * k;
    });
    private static final Mat HOLD = Mat.paint((x, y, z, nx, ny, nz, out) -> {
        double band = (z * 4.0) - Math.floor(z * 4.0);
        double k = band < 0.08 ? 0.75 : 0.95;
        out[0] = 0.42 * k;
        out[1] = 0.28 * k;
        out[2] = 0.16 * k;
    });
    private static final Mat GUNWALE = Mat.of(0x4A3018);
    private static final Mat THWART = Mat.of(0x9A7044);

    /** Hull length, beam and height of the sheer above the water. */
    public static final double BOAT_HALF_LENGTH = 1.25;

    /**
     * A clinker-built rowing boat, bow along +z. Everything below the water
     * line falls outside the raster and so is simply not drawn.
     *
     * @param front true for the near side only - the planks and rim between
     *              the viewer and whoever sits inside, drawn over him
     */
    public static void boat(Raster r, int direction, boolean front) {
        V fwd = View.facing(direction);
        V left = V.UP.cross(fwd).norm();
        r.ink = 0.5;
        int nz = 22, nt = 10;
        V[][] outer = new V[nz + 1][nt + 1];
        V[][] inner = new V[nz + 1][nt + 1];
        V[][] nOut = new V[nz + 1][nt + 1];
        for (int i = 0; i <= nz; i++) {
            double u = -1 + 2.0 * i / nz;
            double au = Math.abs(u);
            // Pointed bow, fuller stern; the sheer sweeps up at both ends.
            double half = 0.52 * Math.pow(Math.max(0, 1 - Math.pow(au, u > 0 ? 1.7 : 2.6)), 0.65);
            double sheer = 0.40 + 0.12 * u * u;
            double z = u * BOAT_HALF_LENGTH;
            for (int j = 0; j <= nt; j++) {
                double th = Math.PI * j / nt; // 0 = port rim, pi = starboard rim
                double c = Math.cos(th), sn = Math.sin(th);
                double x = half * c;
                double y = sheer - (sheer + 0.12) * Math.pow(sn, 0.7);
                outer[i][j] = local(left, fwd, x, y, z);
                double shrink = Math.max(0, half - 0.05) / Math.max(1e-6, half);
                inner[i][j] = local(left, fwd, x * shrink, y + 0.05 * sn, z * 0.97);
                nOut[i][j] = left.mul(c).add(V.UP, -sn * 0.8).add(fwd, u * 0.3).norm();
            }
        }
        for (int i = 0; i < nz; i++) {
            for (int j = 0; j < nt; j++) {
                V a = outer[i][j], b = outer[i + 1][j], c = outer[i + 1][j + 1], d = outer[i][j + 1];
                if (!front || near(a, b, c)) {
                    r.triangle(a, b, c, nOut[i][j], nOut[i + 1][j], nOut[i + 1][j + 1], PLANK);
                    r.triangle(a, c, d, nOut[i][j], nOut[i + 1][j + 1], nOut[i][j + 1], PLANK);
                }
                if (!front) {
                    V ia = inner[i][j], ib = inner[i + 1][j], ic = inner[i + 1][j + 1], id = inner[i][j + 1];
                    V up = V.UP;
                    r.triangle(ia, ib, ic, nOut[i][j].mul(-1).add(up, 0.6).norm(),
                            nOut[i + 1][j].mul(-1).add(up, 0.6).norm(),
                            nOut[i + 1][j + 1].mul(-1).add(up, 0.6).norm(), HOLD);
                    r.triangle(ia, ic, id, nOut[i][j].mul(-1).add(up, 0.6).norm(),
                            nOut[i + 1][j + 1].mul(-1).add(up, 0.6).norm(),
                            nOut[i][j + 1].mul(-1).add(up, 0.6).norm(), HOLD);
                }
            }
        }
        // Rims along both sheers, and the stem and stern posts.
        for (int i = 0; i < nz; i++) {
            for (int side : new int[]{0, nt}) {
                V a = outer[i][side], b = outer[i + 1][side];
                if (!front || near(a, b, b)) {
                    r.capsule(a, b, 0.035, GUNWALE);
                }
            }
        }
        if (!front) {
            V stem = local(left, fwd, 0, 0.55, BOAT_HALF_LENGTH * 1.02);
            r.capsule(local(left, fwd, 0, 0.1, BOAT_HALF_LENGTH * 0.98), stem, 0.04, GUNWALE);
            // Two thwarts: the rower's bench amidships and one aft.
            for (double tz : new double[]{0.05, -0.75}) {
                double half = 0.52 * Math.pow(Math.max(0, 1 - Math.pow(Math.abs(tz / BOAT_HALF_LENGTH), 2.6)), 0.65);
                r.box(local(left, fwd, 0, 0.26, tz), left.mul(half - 0.04), V.UP.mul(0.025), fwd.mul(0.09), THWART);
            }
        }
    }

    private static V local(V left, V fwd, double x, double y, double z) {
        return left.mul(x).add(V.UP, y).add(fwd, z);
    }

    /** Closer to the viewer than the keel line: the side facing the camera. */
    private static boolean near(V a, V b, V c) {
        V m = a.add(b).add(c).mul(1.0 / 3);
        V flat = V.of(m.x, 0, m.z);
        return flat.dot(View.TOWARD) > 0.03;
    }

    // ---------------------------------------------------------------- loot

    private static final Mat L_STEEL = Mat.metal(0xC2C8D0);
    private static final Mat L_IRON = Mat.metal(0x7C828C);
    private static final Mat L_WOOD = Mat.of(0x8E6034);
    private static final Mat L_LEATHER = Mat.of(0x6E4424);
    private static final Mat L_GOLD = Mat.metal(0xD8B048);
    private static final Mat L_STRING = Mat.of(0xD8CCA8);
    private static final Mat L_SACK = Mat.of(0xC9B286);
    private static final Mat L_ROPE = Mat.of(0x8A7048);
    private static final Mat L_BARK = Mat.of(0x6A4A2E);
    private static final Mat L_CUT = Mat.of(0xD8B888);

    /**
     * Something lying in the grass: a dropped weapon, a sack of food, a
     * couple of logs. Drawn a touch larger than life and given a strong
     * outline, so it reads as "pick me up" from a battle camera.
     *
     * @param kind 0 sword, 1 spear, 2 bow, 3 food, 4 wood
     */
    public static void loot(Raster r, int kind, int direction) {
        V f = View.facing(direction);
        V l = V.UP.cross(f).norm();
        r.ink = 0.8;
        switch (kind) {
            case 0: {
                V a = f.mul(-0.55).add(V.UP, 0.05);
                V b = f.mul(0.55).add(V.UP, 0.05);
                r.box(a.lerp(b, 0.62), f.mul(0.40), V.UP.mul(0.02), l.mul(0.055), L_STEEL);
                r.capsule(a.add(f, 0.18).add(l, -0.13), a.add(f, 0.18).add(l, 0.13), 0.03, L_GOLD);
                r.capsule(a, a.add(f, 0.16), 0.035, L_LEATHER);
                r.sphere(a, 0.045, L_GOLD);
                break;
            }
            case 1: {
                V a = f.mul(-0.95).add(V.UP, 0.04);
                V b = f.mul(0.85).add(V.UP, 0.04);
                r.capsule(a, b, 0.03, L_WOOD);
                r.capsule(b, b.add(f, 0.22), 0.06, 0.004, L_STEEL);
                break;
            }
            case 2: {
                // A bow lies on its side: a shallow arc with the string across.
                V prev = null;
                for (int i = 0; i <= 10; i++) {
                    double t = -1 + i / 5.0;
                    V p = f.mul(t * 0.7).add(l, 0.22 * (1 - t * t)).add(V.UP, 0.04);
                    if (prev != null) {
                        r.capsule(prev, p, 0.03, L_WOOD);
                    }
                    prev = p;
                }
                r.capsule(f.mul(-0.7).add(V.UP, 0.04), f.mul(0.7).add(V.UP, 0.04), 0.008, L_STRING);
                r.capsule(l.mul(0.25).add(V.UP, 0.05), l.mul(0.25).add(f, 0.6).add(V.UP, 0.05), 0.012, L_WOOD);
                break;
            }
            case 3: {
                // A tied sack and a loaf beside it.
                r.ellipsoid(V.UP.mul(0.22), l.mul(0.24), V.UP.mul(0.22), f.mul(0.20), L_SACK);
                r.sphere(V.UP.mul(0.45), 0.07, L_SACK);
                r.capsule(V.UP.mul(0.40).add(l, -0.06), V.UP.mul(0.40).add(l, 0.06), 0.03, L_ROPE);
                r.ellipsoid(l.mul(0.34).add(V.UP, 0.07), l.mul(0.12), V.UP.mul(0.07), f.mul(0.08),
                        Mat.of(0xB07838));
                break;
            }
            default: {
                for (int k = 0; k < 3; k++) {
                    double y = k < 2 ? 0.09 : 0.24;
                    double off = k == 0 ? -0.10 : (k == 1 ? 0.10 : 0.0);
                    V c = l.mul(off).add(V.UP, y);
                    r.capsule(c.add(f, -0.5), c.add(f, 0.5), 0.09, L_BARK);
                    r.sphere(c.add(f, 0.5), 0.085, L_CUT);
                }
                break;
            }
        }
    }

    // ------------------------------------------------------------- palisade

    private static final Mat STAKE = Mat.paint((x, y, z, nx, ny, nz, out) -> {
        double grain = 0.9 + 0.1 * Math.sin(y * 37 + x * 11);
        out[0] = 0.50 * grain;
        out[1] = 0.36 * grain;
        out[2] = 0.22 * grain;
    });
    private static final Mat STAKE_TIP = Mat.of(0xC8A878);
    private static final Mat LASHING = Mat.of(0x6A5434);

    /** Number of stake clusters baked; drawn in turn round a village. */
    public static final int STAKE_VARIANTS = 4;

    /**
     * A short run of palisade: four sharpened logs side by side, lashed
     * together near the top, a little uneven. Drawn every couple of strides
     * round a village they read as one wall.
     */
    public static void stakes(Raster r, int variant) {
        r.ink = 0.6;
        java.util.Random rng = new java.util.Random(variant * 7919L + 3);
        V across = View.RIGHT;
        for (int i = 0; i < 4; i++) {
            double off = (i - 1.5) * 0.30;
            double h = 1.7 + rng.nextDouble() * 0.35;
            double lean = (rng.nextDouble() - 0.5) * 0.08;
            V base = across.mul(off);
            V top = base.add(V.UP, h).add(across, lean);
            r.capsule(base, top, 0.14, 0.12, STAKE);
            r.capsule(top, top.add(V.UP, 0.28), 0.12, 0.01, STAKE_TIP);
        }
        V a = across.mul(-0.55).add(V.UP, 1.35);
        V b = across.mul(0.55).add(V.UP, 1.35);
        r.capsule(a, b, 0.04, LASHING);
        r.capsule(a.add(V.UP, -0.9), b.add(V.UP, -0.9), 0.04, LASHING);
    }
}
