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
        Structures s = new Structures(r, yaw(orientation));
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

    /** Ways of building in the order of Settlement.Style, the first drawn by {@link #house}. */
    public static final int STYLES = 4;
    /** Forms of a cottage or longhouse in each of the other styles. */
    public static final int STYLE_VARIANTS = 2;

    /** A cottage or longhouse built as they build in the hills (1), the fens (2) or the woods (3). */
    public static void styled(Raster r, Kind kind, int style, int variant, int orientation) {
        Structures s = new Structures(r, yaw(orientation));
        r.ink = 0.55;
        boolean tall = kind == Kind.LONGHOUSE;
        double hx = tall ? 2.4 : 1.55, hz = 1.15;
        switch (style) {
            case 1:
                s.stoneHouse(hx, hz, variant, tall);
                break;
            case 2:
                s.reedHouse(hx, hz, variant);
                break;
            case 3:
            default:
                s.logHouse(hx, hz, variant);
                break;
        }
    }

    /** Fieldstone to the eaves, a slate roof, a chimney at the gable. */
    private void stoneHouse(double hx, double hz, int variant, boolean tall) {
        double wall = 1.75;
        Mat st = stone(variant == 0 ? 0x9A958A : 0x8A8C90, 0.34);
        box(0, wall / 2, 0, hx, wall / 2, hz, st);
        for (int i = 0; i < 4; i++) {
            // Dressed corner stones, paler than the wall.
            box((i & 1) == 0 ? -hx : hx, wall / 2, (i & 2) == 0 ? -hz : hz, 0.13, wall / 2, 0.13, stone(0xB4AEA0, 0.26));
        }
        Mat slate = Mat.paint((x, y, z, nx, ny, nz, out) -> {
            double row = Math.floor(y / 0.17);
            double f = (x + (((long) row & 1) == 0 ? 0 : 0.14)) / 0.28;
            boolean seam = y / 0.17 - row < 0.16 || f - Math.floor(f) < 0.09;
            set(out, variant == 0 ? 0x5E6874 : 0x6A6670, (seam ? 0.72 : 0.92) + 0.18 * hash((int) Math.floor(f), (int) row, 3));
        });
        roofGable(hx + 0.22, hz + 0.26, wall - 0.05, 1.35, slate, false);
        door(tall ? -0.4 : 0.1, hz);
        window(-0.95, 1.1, hz);
        window(tall ? 1.35 : 0.98, 1.1, hz);
        double cx = variant == 0 ? 0.75 : -0.75;
        box(cx, 2.55, -0.25, 0.24, 0.95, 0.24, st);
        box(cx, 3.5, -0.25, 0.29, 0.05, 0.29, stone(0xB4AEA0, 0.22));
        // A dry-stone wall runs off one corner.
        for (int i = 0; i < 5; i++) {
            r.ellipsoid(w(-hx - 0.35 - i * 0.3, 0.2, hz - 0.1 + (i % 2) * 0.06), wd(0.2, 0, 0), wd(0, 0.24, 0), wd(0, 0, 0.17), st);
        }
    }

    /** Wattle walls on short piles, and a great pale hood of reed over them. */
    private void reedHouse(double hx, double hz, int variant) {
        double lift = 0.5, wall = 1.2;
        for (int i = 0; i < 6; i++) {
            double px = -hx + 0.1 + (i % 3) * (hx - 0.1), pz = i < 3 ? -hz + 0.1 : hz - 0.1;
            r.capsule(w(px, 0, pz), w(px, lift, pz), 0.09, POLE);
        }
        box(0, lift, 0, hx + 0.18, 0.06, hz + 0.18, planks(0x7E6240, 0.24));
        Mat wattle = Mat.paint((x, y, z, nx, ny, nz, out) -> {
            double u = Math.abs(nx) > Math.abs(nz) ? z : x;
            double row = Math.floor(y / 0.12);
            double weave = Math.sin(u * 14 + (((long) row & 1) == 0 ? 0 : Math.PI));
            set(out, variant == 0 ? 0xB09868 : 0xA48C62, 0.84 + 0.16 * weave);
        });
        box(0, lift + 0.06 + wall / 2, 0, hx - 0.05, wall / 2, hz - 0.05, wattle);
        roofHip(hx + 0.42, hz + 0.44, lift + wall - 0.12, 1.95, 0.6, thatch(variant == 0 ? 0xE0CC8C : 0xD6C284, 0));
        double z = hz - 0.03;
        quad(V.of(-0.32, lift + 0.08, z), V.of(0.32, lift + 0.08, z), V.of(0.32, lift + 1.1, z), V.of(-0.32, lift + 1.1, z), DARK);
        // The plank up to the door, sheaves of cut reed by it.
        r.box(w(0, 0.24, hz + 0.62), wd(0.3, 0, 0), wd(0, 0.03, 0.02), wd(0, -0.25, 0.5), planks(0x8A6E48, 0.15));
        for (int i = 0; i < 3; i++) {
            double x = (variant == 0 ? 1.0 : -1.4) + i * 0.24;
            r.capsule(w(x, 0, hz + 0.55), w(x * 0.96, 1.25, hz + 0.25), 0.13, 0.07, thatch(0xC8B878, 0));
        }
    }

    /** Round logs crossed at the corners under a roof of living turf. */
    private void logHouse(double hx, double hz, int variant) {
        Mat log = Mat.of(variant == 0 ? 0x7A5434 : 0x6A4A32), end = Mat.of(0xB48E5C);
        box(0, 0.1, 0, hx + 0.08, 0.1, hz + 0.08, stone(0x7C766A, 0.3));
        box(0, 0.9, 0, hx - 0.03, 0.72, hz - 0.03, Mat.of(0x4E3420));
        for (int i = 0; i < 6; i++) {
            double y = 0.32 + i * 0.23;
            for (int e = -1; e <= 1; e += 2) {
                r.capsule(w(-hx - 0.13, y, e * hz), w(hx + 0.13, y, e * hz), 0.12, log);
                r.capsule(w(e * hx, y + 0.115, -hz - 0.13), w(e * hx, y + 0.115, hz + 0.13), 0.12, log);
                r.sphere(w(e * (hx + 0.14), y, hz), 0.105, end);
            }
        }
        Mat turf = Mat.paint((x, y, z, nx, ny, nz, out) -> {
            double n = noise(x * 6, y * 6, z * 6) * 0.6 + noise(x * 19, y * 19, z * 19) * 0.4;
            set(out, n > 0.80 ? 0xC8B850 : variant == 0 ? 0x6E8442 : 0x7A8648, 0.72 + 0.42 * n);
        });
        roofGable(hx + 0.32, hz + 0.40, 1.62, 1.15, turf, true);
        double z = hz + 0.13;
        quad(V.of(-0.32, 0.2, z), V.of(0.32, 0.2, z), V.of(0.32, 1.36, z), V.of(-0.32, 1.36, z), DOOR);
        window(-1.0, 1.0, hz + 0.11);
        window(1.0, 1.0, hz + 0.11);
        double cx = variant == 0 ? 0.75 : -0.75;
        box(cx, 2.6, -0.25, 0.21, 0.75, 0.21, stone(0x7C746A, 0.22));
        // Firewood stacked at the end.
        for (int row = 0; row < 3; row++) {
            for (int i = 0; i < 4; i++) {
                r.capsule(w(hx + 0.42, 0.12 + row * 0.2, -0.6 + i * 0.28), w(hx + 0.85, 0.12 + row * 0.2, -0.6 + i * 0.28), 0.1, end);
            }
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
        r.pane(w(x - 0.20, y - 0.18, z), w(x + 0.20, y - 0.18, z), w(x + 0.20, y + 0.18, z),
                w(x - 0.20, y + 0.18, z), wd(0, 0, 1));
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
        for (int side = -1; side <= 1; side += 2) {
            r.pane(w(side * x, y - 0.18, z - 0.18), w(side * x, y - 0.18, z + 0.18), w(side * x, y + 0.18, z + 0.18),
                    w(side * x, y + 0.18, z - 0.18), wd(side, 0, 0));
        }
    }

    /** Hipped roof: four slopes up to a short ridge along x. */
    private void roofHip(double hx, double hz, double eave, double height, double ridgeHalfFrac, Mat roof) {
        Mat m = roof;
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
        Mat m = roof;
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

    /** One stall under a striped awning: food on the first, cloth and pots on the second. */
    private void awning(double x, double z, int k) {
        int[] dyes = {0xA84034, 0x3E6E8C};
        Mat plank = Mat.of(0x8A6440), cloth = Mat.of(0xE2D8BE);
        Mat dye = Mat.of(dyes[k]);
        for (int e = -1; e <= 1; e += 2) {
            r.capsule(w(x + e * 1.05, 0, z - 0.65), w(x + e * 1.05, 2.05, z - 0.65), 0.055, POLE);
            r.capsule(w(x + e * 1.05, 0, z + 0.65), w(x + e * 1.05, 1.6, z + 0.65), 0.055, POLE);
            box(x + e * 0.75, 0.36, z + 0.1, 0.05, 0.36, 0.35, plank);
        }
        box(x, 0.76, z + 0.1, 1.0, 0.05, 0.45, plank);
        // The awning in seven strips, sloping to the front, with a scalloped edge.
        for (int i = 0; i < 7; i++) {
            double x0 = x - 1.2 + i * 2.4 / 7, x1 = x0 + 2.4 / 7;
            Mat m = i % 2 == 0 ? dye : cloth;
            quad(V.of(x0, 2.12, z - 0.8), V.of(x0, 1.58, z + 0.9), V.of(x1, 1.58, z + 0.9), V.of(x1, 2.12, z - 0.8), m);
            quad(V.of(x0, 1.58, z + 0.9), V.of(x0, 1.36, z + 0.92), V.of(x1, 1.36, z + 0.92), V.of(x1, 1.58, z + 0.9), m);
        }
        // Loaves and apples on one, bolts of cloth and pots on the other.
        for (int i = 0; i < 9; i++) {
            double gx = x - 0.8 + i * 0.2, gz = z + 0.02 + 0.26 * hash(i * 5 + k);
            if (k == 0) {
                r.sphere(w(gx, 0.88, gz), 0.09, Mat.of(i % 3 == 0 ? 0xB8863C : i % 3 == 1 ? 0xB03A2A : 0x7E9A3C));
            } else if (i % 2 == 0) {
                box(gx, 0.88, gz, 0.09, 0.07, 0.22, Mat.of(i % 4 == 0 ? 0x4E7A4A : 0xB08A3A));
            } else {
                r.ellipsoid(w(gx, 0.92, gz), wd(0.09, 0, 0), wd(0, 0.12, 0), wd(0, 0, 0.09), Mat.of(0xA0603C));
            }
        }
    }

    /** A single stall, set up on the square of a village that does well by its market. */
    public static void stall(Raster r) {
        Structures s = new Structures(r, yaw(1));
        r.ink = 0.55;
        s.awning(0, 0, 0);
        r.ellipsoid(s.w(-0.9, 0.22, 1.1), s.wd(0.2, 0, 0), s.wd(0, 0.26, 0), s.wd(0, 0, 0.18), Mat.of(0xC2AC7C));
        r.capsule(s.w(1.05, 0.18, 1.05), s.w(1.05, 0.46, 1.05), 0.19, plank2());
    }

    private static Mat plank2() {
        return Mat.of(0x7E5A38);
    }

    // ------------------------------------------------------ trade houses

    /** Trade houses in the order of Settlement.Craft: granary, fish house, lodge, sawmill, smithy. */
    public static final int TRADES = 5;

    /** The house of a village's trade, which tells one village from another at a glance. */
    public static void hall(Raster r, int trade, int orientation, boolean ruined) {
        Structures s = new Structures(r, yaw(orientation));
        r.ink = 0.55;
        if (ruined) {
            s.ruin(Kind.BARN, trade);
            return;
        }
        switch (trade) {
            case 1:
                s.fishHouse();
                break;
            case 2:
                s.lodge();
                break;
            case 3:
                s.sawmill();
                break;
            case 4:
                s.smithy();
                break;
            case 0:
            default:
                s.granary();
                break;
        }
    }

    /** A granary up on staddle stones, out of reach of rats, with two ricks beside it. */
    private void granary() {
        Mat st = stone(0x9A9284, 0.25);
        for (int i = 0; i < 6; i++) {
            double px = -1.2 + (i % 3) * 1.2, pz = i < 3 ? -0.8 : 0.8;
            r.capsule(w(px, 0, pz), w(px, 0.42, pz), 0.16, 0.11, st);
            r.ellipsoid(w(px, 0.52, pz), wd(0.27, 0, 0), wd(0, 0.09, 0), wd(0, 0, 0.27), st);
        }
        double base = 0.62, wall = 1.5;
        box(0, base + 0.05, 0, 1.55, 0.06, 1.12, BEAM);
        box(0, base + 0.1 + wall / 2, 0, 1.45, wall / 2, 1.02, planks(0xA8804C, 0.2));
        for (int i = 0; i < 4; i++) {
            box((i & 1) == 0 ? -1.45 : 1.45, base + 0.1 + wall / 2, (i & 2) == 0 ? -1.02 : 1.02, 0.08, wall / 2, 0.08, BEAM);
        }
        roofGable(1.85, 1.42, base + wall + 0.05, 1.5, thatch(0xD0A850, 0.02), true);
        double z = 1.035;
        quad(V.of(-0.4, base + 0.12, z), V.of(0.4, base + 0.12, z), V.of(0.4, base + 1.25, z), V.of(-0.4, base + 1.25, z), DOOR);
        // The ladder up to the door.
        for (int e = -1; e <= 1; e += 2) {
            r.capsule(w(e * 0.24, 0.02, 1.75), w(e * 0.24, 0.8, 1.12), 0.035, POLE);
        }
        for (int i = 0; i < 4; i++) {
            double t = (i + 0.7) / 4.4;
            r.capsule(w(-0.24, 0.8 * t, 1.75 - 0.63 * t), w(0.24, 0.8 * t, 1.75 - 0.63 * t), 0.028, POLE);
        }
        // The threshing floor: straw strewn on trodden earth before the ladder.
        r.ellipsoid(w(-1.0, 0.0, 1.65), wd(0.62, 0, 0), wd(0, 0.05, 0), wd(0, 0, 0.42), Mat.of(0x9C8252));
        for (int i = 0; i < 26; i++) {
            double a = i * 2.399, d = 0.55 * Math.sqrt((i + 0.5) / 26);
            double sx = -1.0 + Math.cos(a) * d, sz = 1.65 + Math.sin(a) * d * 0.7;
            r.capsule(w(sx - 0.14 * Math.cos(a * 1.7), 0.07, sz - 0.14 * Math.sin(a * 1.7)),
                    w(sx + 0.14 * Math.cos(a * 1.7), 0.09, sz + 0.14 * Math.sin(a * 1.7)), 0.024, 0.018,
                    Mat.of(i % 3 == 0 ? 0xE4C874 : 0xCFAE58));
        }
        // Ricks: straw stacked round a pole, a cap of thatch on top.
        double[][] ricks = {{-2.45, 0.5, 0.72}, {2.4, -0.1, 0.62}};
        for (double[] k : ricks) {
            Mat hay = thatch(0xD8B860, 0);
            r.capsule(w(k[0], 0.35, k[1]), w(k[0], 0.75, k[1]), k[2], k[2] * 0.95, thatch(0xC8A44E, 0));
            r.capsule(w(k[0], 1.0, k[1]), w(k[0], 1.95, k[1]), k[2] * 0.92, 0.08, hay);
            r.capsule(w(k[0], 1.9, k[1]), w(k[0], 2.3, k[1]), 0.04, POLE);
        }
        for (int i = 0; i < 3; i++) {
            r.ellipsoid(w(0.75 + i * 0.36, 0.2, 1.5 - i * 0.1), wd(0.18, 0, 0), wd(0, 0.24, 0), wd(0, 0, 0.16), Mat.of(0xC2AC7C));
        }
    }

    /** A tarred net loft with fish drying on racks, nets hung out and a boat turned over. */
    private void fishHouse() {
        double hx = 1.35, hz = 1.0, wall = 1.45;
        box(0, 0.1, 0, hx + 0.06, 0.1, hz + 0.06, stone(0x8C8478, 0.3));
        box(0, 0.2 + wall / 2, 0, hx, wall / 2, hz, planks(0x4A4038, 0.24));
        roofGable(hx + 0.3, hz + 0.3, 0.15 + wall, 1.35, planks(0x7A8086, 0.2), false);
        door(-0.35, hz);
        window(0.75, 1.05, hz);
        // The rack: two trestles, two rails, fish hung by the tail.
        Mat fish = Mat.of(0xB8C0C4);
        for (int e = 0; e < 2; e++) {
            double x = 1.85 + e * 1.35;
            r.capsule(w(x, 0, 0.95), w(x, 1.45, 0.55), 0.045, POLE);
            r.capsule(w(x, 0, 0.15), w(x, 1.45, 0.55), 0.045, POLE);
        }
        for (int row = 0; row < 2; row++) {
            double y = 1.38 - row * 0.52, z = row == 0 ? 0.55 : 0.72;
            r.capsule(w(1.7, y, z), w(3.3, y, z), 0.035, POLE);
            for (int i = 0; i < 7; i++) {
                double x = 1.84 + i * 0.22;
                r.capsule(w(x, y - 0.05, z + 0.03), w(x, y - 0.30, z + 0.05), 0.035, 0.06, fish);
            }
        }
        // A net spread on poles on the other side.
        Mat net = Mat.of(0x9A8C6C);
        for (int e = 0; e < 3; e++) {
            r.capsule(w(-1.75 - e * 0.72, 0, 0.45), w(-1.75 - e * 0.72, 1.55, 0.35), 0.045, POLE);
        }
        for (int i = 0; i <= 8; i++) {
            double x = -1.75 - i * 0.18;
            r.capsule(w(x, 1.45, 0.36), w(x - 0.02, 0.35, 0.44), 0.014, net);
        }
        for (int i = 0; i <= 6; i++) {
            double y = 1.45 - i * 0.18;
            r.capsule(w(-1.75, y, 0.37), w(-3.19, y - 0.05, 0.37), 0.014, net);
        }
        for (int i = 0; i < 4; i++) {
            r.sphere(w(-1.9 - i * 0.38, 1.42, 0.40), 0.07, Mat.of(0xB05A34));
        }
        // The boat, keel up in front of the door side.
        Mat hull = planks(0x7E5A38, 0.2);
        r.ellipsoid(w(0.95, 0.12, 1.95), wd(1.15, 0, 0.12), wd(0, 0.42, 0), wd(-0.05, 0, 0.45), hull);
        r.capsule(w(-0.18, 0.2, 1.84), w(0.95, 0.56, 1.95), 0.04, BEAM);
        r.capsule(w(0.95, 0.56, 1.95), w(2.08, 0.2, 2.07), 0.04, BEAM);
        for (int i = 0; i < 2; i++) {
            r.capsule(w(-0.95 - i * 0.34, 0.1, 1.45), w(-0.95 - i * 0.34, 0.34, 1.45), 0.15, Mat.of(0x8A6440));
        }
    }

    /** A lodge of round logs with antlers over the door and hides stretched to dry. */
    private void lodge() {
        double hx = 1.6, hz = 1.1;
        Mat log = Mat.of(0x6E4A2C), pale = Mat.of(0xB08A58);
        box(0, 0.1, 0, hx + 0.1, 0.1, hz + 0.1, stone(0x7C766A, 0.3));
        box(0, 0.95, 0, hx - 0.03, 0.78, hz - 0.03, Mat.of(0x4E3420));
        for (int i = 0; i < 7; i++) {
            double y = 0.32 + i * 0.22;
            for (int e = -1; e <= 1; e += 2) {
                r.capsule(w(-hx - 0.14, y, e * hz), w(hx + 0.14, y, e * hz), 0.115, log);
                r.capsule(w(e * hx, y + 0.11, -hz - 0.14), w(e * hx, y + 0.11, hz + 0.14), 0.115, log);
                r.sphere(w(e * (hx + 0.15), y, hz), 0.10, pale);
            }
        }
        roofGable(hx + 0.35, hz + 0.42, 1.78, 1.45, planks(0x5A5238, 0.3), false);
        double z = hz + 0.13;
        quad(V.of(-0.34, 0.22, z), V.of(0.34, 0.22, z), V.of(0.34, 1.42, z), V.of(-0.34, 1.42, z), DOOR);
        window(-1.05, 1.05, hz + 0.11);
        window(1.05, 1.05, hz + 0.11);
        // Antlers over the door, big enough to read from above.
        Mat horn = Mat.of(0xE2D6B8);
        for (int e = -1; e <= 1; e += 2) {
            V a = V.of(e * 0.06, 1.72, z + 0.42), b = V.of(e * 0.42, 2.05, z + 0.50), c = V.of(e * 0.58, 2.5, z + 0.46);
            r.capsule(w(a), w(b), 0.045, horn);
            r.capsule(w(b), w(c), 0.04, 0.02, horn);
            r.capsule(w(b), w(V.of(e * 0.72, 2.16, z + 0.62)), 0.035, 0.015, horn);
            r.capsule(w(V.of(e * 0.26, 1.9, z + 0.46)), w(V.of(e * 0.24, 2.3, z + 0.6)), 0.035, 0.015, horn);
        }
        r.sphere(w(0, 1.7, z + 0.42), 0.1, horn);
        // Hides laced into frames, one to either side.
        int[] hides = {0xB88858, 0x96683E, 0xC8A070};
        double[][] frames = {{-2.6, 0.55}, {2.55, 0.75}, {2.75, -0.75}};
        for (int i = 0; i < frames.length; i++) {
            double x = frames[i][0], fz = frames[i][1];
            for (int e = -1; e <= 1; e += 2) {
                r.capsule(w(x + e * 0.52, 0, fz + 0.12), w(x + e * 0.52, 1.6, fz - 0.12), 0.045, POLE);
                r.capsule(w(x - 0.6, e < 0 ? 0.28 : 1.48, fz - e * 0.09), w(x + 0.6, e < 0 ? 0.28 : 1.48, fz - e * 0.09), 0.04, POLE);
            }
            Mat hide = Mat.of(hides[i]);
            quad(V.of(-0.3 + x, 0.4, fz + 0.1), V.of(0.3 + x, 0.4, fz + 0.1), V.of(0.42 + x, 0.9, fz + 0.03), V.of(-0.42 + x, 0.9, fz + 0.03), hide);
            quad(V.of(-0.42 + x, 0.9, fz + 0.03), V.of(0.42 + x, 0.9, fz + 0.03), V.of(0.26 + x, 1.38, fz - 0.05), V.of(-0.26 + x, 1.38, fz - 0.05), hide);
        }
    }

    /** An open saw shed: a trunk on trestles under the roof, logs piled one side, boards the other. */
    private void sawmill() {
        Mat bark = Mat.of(0x5E4630), cut = Mat.of(0xD0A468), board = Mat.of(0xC09458);
        for (int i = 0; i < 6; i++) {
            double px = -1.5 + (i % 3) * 1.5, pz = i < 3 ? -1.0 : 1.0;
            box(px, 0.95, pz, 0.09, 0.95, 0.09, BEAM);
        }
        box(0, 0.55, -1.0, 1.5, 0.5, 0.05, planks(0x7E5C3A, 0.2));
        roofGable(1.95, 1.4, 1.85, 1.0, planks(0x9A7448, 0.24), false);
        for (int e = -1; e <= 1; e += 2) {
            r.capsule(w(e * 0.8 - 0.25, 0, 0.35), w(e * 0.8 + 0.2, 0.75, 0.35), 0.05, POLE);
            r.capsule(w(e * 0.8 + 0.25, 0, 0.35), w(e * 0.8 - 0.2, 0.75, 0.35), 0.05, POLE);
        }
        r.capsule(w(-1.35, 0.82, 0.35), w(1.35, 0.82, 0.35), 0.17, bark);
        r.sphere(w(1.42, 0.82, 0.35), 0.15, cut);
        // The saw, standing in the cut.
        quad(V.of(0.16, 0.45, 0.62), V.of(0.16, 0.45, 0.05), V.of(0.16, 1.45, 0.05), V.of(0.16, 1.45, 0.62), Mat.metal(0xA8B0B8));
        r.capsule(w(0.16, 1.48, 0.0), w(0.16, 1.48, 0.68), 0.045, POLE);
        // The log pile, ends toward the viewer.
        int k = 0;
        for (int row = 0; row < 3; row++) {
            for (int i = 0; i < 4 - row; i++, k++) {
                double x = 2.15 + (i + row * 0.5) * 0.40 - 0.05, y = 0.2 + row * 0.34;
                r.capsule(w(x, y, -0.85), w(x, y, 1.0), 0.195, bark);
                r.ellipsoid(w(x, y, 1.12), wd(0.165, 0, 0), wd(0, 0.165, 0), wd(0, 0, 0.09), k % 3 == 0 ? cut.shade(0.88) : cut);
            }
        }
        // Boards stacked crosswise to season.
        for (int layer = 0; layer < 5; layer++) {
            for (int i = 0; i < 3; i++) {
                box(-2.35, 0.1 + layer * 0.16, -0.35 + i * 0.36, 0.62, 0.045, 0.15, layer % 2 == 0 ? board : board.shade(0.9));
            }
            box(-2.35 - 0.4, 0.18 + layer * 0.16, 0.0, 0.05, 0.035, 0.55, POLE);
            box(-2.35 + 0.4, 0.18 + layer * 0.16, 0.0, 0.05, 0.035, 0.55, POLE);
        }
        // Sawdust under the trestles, a stump with an axe in it.
        r.ellipsoid(w(0.2, 0.02, 0.6), wd(0.8, 0, 0), wd(0, 0.07, 0), wd(0, 0, 0.5), Mat.of(0xD8B880));
        r.capsule(w(-1.2, 0, 1.75), w(-1.2, 0.34, 1.75), 0.24, bark);
        r.ellipsoid(w(-1.2, 0.42, 1.75), wd(0.22, 0, 0), wd(0, 0.12, 0), wd(0, 0, 0.22), cut);
        r.capsule(w(-1.2, 0.5, 1.75), w(-0.85, 1.02, 1.85), 0.032, POLE);
    }

    /** Where the forge's fire and its chimney are, in the smithy's own axes: x, y, z. */
    public static final double[] FORGE = {0.85, 0.72, 1.42}, FLUE = {0.95, 3.75, 0};

    /** A smithy of dark stone, its forge open to the square under a lean-to, anvil in front. */
    private void smithy() {
        double hx = 1.65, hz = 1.0, wall = 1.6;
        Mat st = stone(0x77726A, 0.3), slate = planks(0x4E5560, 0.26);
        box(0, wall / 2, 0, hx, wall / 2, hz, st);
        for (int i = 0; i < 4; i++) {
            box((i & 1) == 0 ? -hx : hx, wall / 2, (i & 2) == 0 ? -hz : hz, 0.12, wall / 2 + 0.02, 0.12, stone(0x938C80, 0.2));
        }
        // The roof covers the house; a lean-to in front covers the forge.
        roofGable(hx + 0.28, hz + 0.28, wall - 0.05, 1.3, slate, false);
        Mat lean = slate;
        quad(V.of(-0.15, 1.72, 1.15), V.of(-0.15, 1.35, 2.15), V.of(1.85, 1.35, 2.15), V.of(1.85, 1.72, 1.15), lean);
        for (int e = 0; e < 2; e++) {
            r.capsule(w(e == 0 ? -0.05 : 1.75, 0, 2.05), w(e == 0 ? -0.05 : 1.75, 1.37, 2.05), 0.06, BEAM);
        }
        door(-0.95, hz);
        // The hearth: a stone block with coals in it.
        box(0.85, 0.33, 1.4, 0.48, 0.33, 0.28, stone(0x5C574F, 0.3));
        r.ellipsoid(w(0.85, 0.67, 1.42), wd(0.34, 0, 0), wd(0, 0.09, 0), wd(0, 0, 0.17), Mat.of(0xF08030));
        r.ellipsoid(w(0.85, 0.72, 1.42), wd(0.18, 0, 0), wd(0, 0.07, 0), wd(0, 0, 0.09), Mat.of(0xFFD070));
        // The great chimney.
        box(0.95, 1.75, 0, 0.36, 1.75, 0.36, st);
        box(0.95, 3.55, 0, 0.44, 0.08, 0.44, stone(0x938C80, 0.2));
        // Anvil on its block.
        Mat iron = Mat.metal(0x5A6068);
        r.capsule(w(-0.6, 0, 2.2), w(-0.6, 0.4, 2.2), 0.22, Mat.of(0x6A4A2E));
        box(-0.6, 0.56, 2.2, 0.13, 0.08, 0.1, iron);
        box(-0.6, 0.70, 2.2, 0.32, 0.07, 0.13, iron);
        r.capsule(w(-0.9, 0.71, 2.2), w(-1.17, 0.73, 2.2), 0.07, 0.02, iron);
        // Blades leaning on the wall, a quenching tub, a heap of charcoal.
        for (int i = 0; i < 3; i++) {
            r.capsule(w(-1.95 - i * 0.05, 0.05, 0.05 + i * 0.28), w(-1.72, 1.05, 0.05 + i * 0.28), 0.035, 0.015, Mat.metal(0xB8C0C8));
        }
        r.capsule(w(0.3, 0.1, 2.35), w(0.3, 0.42, 2.35), 0.24, Mat.of(0x7E5A38));
        r.ellipsoid(w(0.3, 0.66, 2.35), wd(0.2, 0, 0), wd(0, 0.02, 0), wd(0, 0, 0.2), WATER);
        r.ellipsoid(w(2.35, 0.1, 0.4), wd(0.5, 0, 0), wd(0, 0.32, 0), wd(0, 0, 0.45), CHAR);
        r.sphere(w(2.15, 0.2, 0.75), 0.13, CHAR);
    }

    /**
     * Stalls by the road: two striped awnings on poles over trestles laid
     * with goods, sacks and barrels between them.
     */
    public static void market(Raster r) {
        Structures s = new Structures(r, yaw(1));
        r.ink = 0.55;
        Mat plank = Mat.of(0x8A6440), sack = Mat.of(0xC2AC7C);
        double[][] stalls = {{-1.35, -0.7}, {1.25, 0.55}};
        for (int k = 0; k < 2; k++) {
            s.awning(stalls[k][0], stalls[k][1], k);
        }
        for (int i = 0; i < 3; i++) {
            r.ellipsoid(s.w(-0.25 + i * 0.42, 0.24, 1.55 - i * 0.2), s.wd(0.22, 0, 0), s.wd(0, 0.28, 0), s.wd(0, 0, 0.2), sack);
        }
        for (int i = 0; i < 2; i++) {
            double bx = 0.15 + i * 0.5, bz = -1.35 + i * 0.15;
            r.capsule(s.w(bx, 0.2, bz), s.w(bx, 0.5, bz), 0.21, plank);
            r.capsule(s.w(bx, 0.33, bz), s.w(bx, 0.37, bz), 0.225, DARK);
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

    /** Pictures of a tent from a bundle on the ground to standing. */
    public static final int TENT_STAGES = 5;
    private static final Mat LINEN = Mat.paint((x, y, z, nx, ny, nz, out) -> {
        double k = 0.93 + 0.05 * Math.sin(x * 5.1 + z * 3.3) * Math.sin(y * 4.3) + 0.03 * Math.sin(y * 17 + x * 2);
        out[0] = 0.84 * k;
        out[1] = 0.79 * k;
        out[2] = 0.66 * k;
    });

    /** Canvas not yet up: a heap with its poles beside it, or the bare poles. */
    private boolean raising(int stage, double tall, double half, Mat canvas) {
        if (stage == 0) {
            r.ellipsoid(w(0, 0.14, 0), wd(0.95, 0, 0), wd(0, 0.24, 0), wd(0, 0, 0.55), canvas);
            r.ellipsoid(w(0.35, 0.30, 0.1), wd(0.5, 0, 0), wd(0, 0.17, 0), wd(0, 0, 0.38), canvas);
            r.capsule(w(-1.2, 0.06, 0.75), w(1.2, 0.06, 0.85), 0.045, POLE);
            r.capsule(w(-1.1, 0.06, 0.95), w(1.3, 0.06, 0.98), 0.045, POLE);
            return true;
        }
        if (stage == 1) {
            r.capsule(w(0, 0, half), w(0, tall, half), 0.05, POLE);
            r.capsule(w(0, 0, -half), w(0, tall, -half), 0.05, POLE);
            r.capsule(w(0, tall, half), w(0, tall, -half), 0.04, POLE);
            r.ellipsoid(w(0.4, 0.10, 0), wd(1.1, 0, 0), wd(0, 0.16, 0), wd(0, 0, 0.9), canvas);
            return true;
        }
        return false;
    }

    /** A soldiers' ridge tent, its open end to the front; the ridge and the hem in the lord's colour. */
    public static void tent(Raster r, int stage, int orientation) {
        Structures s = new Structures(r, yaw(orientation));
        r.ink = 0.5;
        double tall = 2.35, half = 1.75, wide = 1.45;
        if (s.raising(stage, tall, half, LINEN)) {
            return;
        }
        // It hangs slack until the ropes are drawn.
        double h = stage == 2 ? 1.45 : stage == 3 ? 2.15 : tall, slack = stage == 2 ? 0.30 : stage == 3 ? 0.13 : 0.06;
        Mat band = Mat.team(1.05);
        for (int e = -1; e <= 1; e += 2) {
            int strips = 7;
            for (int i = 0; i < strips; i++) {
                double z0 = -half + 2 * half * i / strips, z1 = -half + 2 * half * (i + 1) / strips;
                double sag0 = slack * Math.sin(Math.PI * i / strips), sag1 = slack * Math.sin(Math.PI * (i + 1) / strips);
                V a0 = V.of(0, h - sag0, z0), a1 = V.of(0, h - sag1, z1);
                V b0 = V.of(e * wide * 0.16, h * 0.86 - sag0, z0), b1 = V.of(e * wide * 0.16, h * 0.86 - sag1, z1);
                V c0 = V.of(e * wide * 0.92, 0.18, z0), c1 = V.of(e * wide * 0.92, 0.18, z1);
                V d0 = V.of(e * wide, 0, z0), d1 = V.of(e * wide, 0, z1);
                s.quad(a0, a1, b1, b0, band);
                s.quad(b0, b1, c1, c0, LINEN);
                s.quad(c0, c1, d1, d0, band);
            }
            // The far end is closed; at the near one the flaps are tied back.
            s.quad(V.of(0, h, -half), V.of(e * wide, 0, -half), V.of(0, 0, -half), V.of(0, h * 0.5, -half), LINEN);
            s.quad(V.of(0, h, half), V.of(e * wide, 0, half), V.of(e * wide * 0.60, 0, half + 0.05), V.of(e * 0.04, h * 0.82, half + 0.02), LINEN);
            r.capsule(s.w(e * wide * 0.8, 0.45, half * 0.95), s.w(e * (wide + 0.45), 0, half + 0.25), 0.014, ROPE);
            r.capsule(s.w(e * wide * 0.8, 0.45, -half * 0.95), s.w(e * (wide + 0.45), 0, -half - 0.25), 0.014, ROPE);
        }
        s.quad(V.of(-wide * 0.6, 0, half - 0.12), V.of(wide * 0.6, 0, half - 0.12), V.of(0.03, h * 0.82, half - 0.10), V.of(-0.03, h * 0.82, half - 0.10), DARK);
        r.capsule(s.w(0, 0, half), s.w(0, h + 0.16, half), 0.05, POLE);
        r.capsule(s.w(0, h, half), s.w(0, 0, half + 0.95), 0.014, ROPE);
        if (stage == 4) {
            // A bedroll by the door.
            r.capsule(s.w(-1.0, 0.13, half + 0.42), s.w(-0.45, 0.13, half + 0.52), 0.13, Mat.of(0x7A6848));
        }
    }

    /** A lord's round pavilion, panelled in his colour, a pennon at the top. */
    public static void pavilion(Raster r, int stage) {
        Structures s = new Structures(r, yaw(1));
        r.ink = 0.5;
        double tall = 3.9, eaves = 1.75, wide = 1.95;
        if (s.raising(stage, 2.9, 0.9, LINEN)) {
            return;
        }
        double k = stage == 2 ? 0.55 : stage == 3 ? 0.88 : 1;
        Mat dyed = Mat.team(1.05);
        int panels = 16;
        for (int i = 0; i < panels; i++) {
            double a0 = i * 2 * Math.PI / panels, a1 = (i + 1) * 2 * Math.PI / panels, mid = (a0 + a1) / 2;
            Mat m = i % 2 == 0 ? dyed : LINEN;
            V low0 = V.of(Math.cos(a0) * wide, 0, Math.sin(a0) * wide), low1 = V.of(Math.cos(a1) * wide, 0, Math.sin(a1) * wide);
            V e0 = V.of(Math.cos(a0) * wide * 0.94, eaves * k, Math.sin(a0) * wide * 0.94);
            V e1 = V.of(Math.cos(a1) * wide * 0.94, eaves * k, Math.sin(a1) * wide * 0.94);
            // The door faces the fire, one panel looped aside.
            boolean door = i == 3 || i == 4;
            if (!door) {
                s.quad(low0, low1, e1, e0, m);
            } else {
                s.quad(low0.mul(0.90), low1.mul(0.90), e1.mul(0.95), e0.mul(0.95), DARK);
            }
            V o0 = V.of(Math.cos(a0) * wide * 1.08, eaves * k + 0.02, Math.sin(a0) * wide * 1.08);
            V o1 = V.of(Math.cos(a1) * wide * 1.08, eaves * k + 0.02, Math.sin(a1) * wide * 1.08);
            // The roof hollows a little between the wall and the pole.
            V c0 = V.of(Math.cos(a0) * wide * 0.44, (eaves + (tall - eaves) * 0.46) * k, Math.sin(a0) * wide * 0.44);
            V c1 = V.of(Math.cos(a1) * wide * 0.44, (eaves + (tall - eaves) * 0.46) * k, Math.sin(a1) * wide * 0.44);
            V top = V.of(0, tall * k, 0);
            s.quad(o0, o1, c1, c0, m);
            s.quad(c0, c1, top, top, m);
            V drop = V.of(Math.cos(mid) * wide * 1.09, eaves * k - 0.26, Math.sin(mid) * wide * 1.09);
            s.quad(o0, o1, drop, drop, i % 2 == 0 ? LINEN : dyed);
            if (i % 2 == 0) {
                r.capsule(s.w(o0.x, o0.y, o0.z), s.w(Math.cos(a0) * wide * 1.5, 0, Math.sin(a0) * wide * 1.5), 0.014, ROPE);
            }
        }
        r.capsule(s.w(0, tall * k - 0.1, 0), s.w(0, tall * k + 0.75, 0), 0.035, POLE);
        r.sphere(s.w(0, tall * k + 0.02, 0), 0.10, Mat.of(0xD8B048));
        if (stage == 4) {
            s.quad(V.of(0, tall + 0.72, 0), V.of(0.75, tall + 0.60, 0.1), V.of(0.75, tall + 0.52, 0.1), V.of(0, tall + 0.36, 0), Mat.team(1.2));
        }
    }

    /** Outlaws' shelter: hides and boughs over a leaning frame. */
    public static void shelter(Raster r, int stage, int orientation) {
        Structures s = new Structures(r, yaw(orientation));
        r.ink = 0.55;
        Mat hide = Mat.of(0x7A5E40), dark = Mat.of(0x5E4630);
        if (s.raising(stage, 1.7, 1.1, hide)) {
            return;
        }
        double h = stage == 2 ? 1.1 : stage == 3 ? 1.6 : 1.8;
        for (int e = -1; e <= 1; e += 2) {
            r.capsule(s.w(e * 1.45, 0, 0.75), s.w(e * 1.40, h + 0.1, 0.70), 0.055, POLE);
            r.capsule(s.w(e * 1.40, h, 0.70), s.w(e * 1.45, 0, -1.35), 0.045, POLE);
        }
        r.capsule(s.w(-1.6, h, 0.70), s.w(1.6, h, 0.70), 0.05, POLE);
        for (int i = 0; i < 6; i++) {
            double x0 = -1.5 + i * 0.5, x1 = x0 + 0.52, low = 0.05 + 0.10 * hash(i + 3);
            Mat m = i % 3 == 1 ? dark : i % 3 == 2 ? hide.shade(0.86) : hide;
            s.quad(V.of(x0, h + 0.05, 0.74), V.of(x1, h + 0.05, 0.74), V.of(x1, low, -1.35), V.of(x0, low, -1.35), m);
        }
        for (int i = 0; i < 7 && stage == 4; i++) {
            double x = -1.4 + i * 0.46;
            r.capsule(s.w(x, h * 0.78, 0.25), s.w(x + 0.25 * (hash(i) - 0.5), 0.08, -1.45), 0.05, 0.02, Mat.of(0x5A6234));
        }
        r.ellipsoid(s.w(0, 0.03, -0.2), s.wd(1.2, 0, 0), s.wd(0, 0.09, 0), s.wd(0, 0, 0.65), Mat.of(0xA8904E));
    }

    private static final Mat SNOW = Mat.of(0xE4EAF2);

    /** Spears stood together in a cone, shields leaned against them. */
    public static void armsStack(Raster r) {
        Structures s = new Structures(r, yaw(1));
        r.ink = 0.5;
        for (int i = 0; i < 7; i++) {
            double a = i * 2 * Math.PI / 7 + 0.2, lean = 0.62;
            V foot = V.of(Math.cos(a) * lean, 0, Math.sin(a) * lean), head = V.of(-Math.cos(a) * 0.28, 3.05, -Math.sin(a) * 0.28);
            r.capsule(s.w(foot.x, 0, foot.z), s.w(head.x, head.y, head.z), 0.036, POLE);
            V tip = head.add(head.sub(foot).norm(), 0.34);
            r.capsule(s.w(head.x, head.y, head.z), s.w(tip.x, tip.y, tip.z), 0.07, 0.008, Mat.metal(0xC0C8D0));
        }
        r.capsule(s.w(-0.12, 2.05, 0), s.w(0.12, 2.12, 0), 0.10, ROPE);
        for (int i = 0; i < 3; i++) {
            double a = -0.2 + i * 1.05;
            V c = V.of(Math.cos(a) * 0.80, 0.52, Math.sin(a) * 0.80), out = V.of(Math.cos(a) * 0.93, 0.36, Math.sin(a) * 0.93);
            V across = V.of(-Math.sin(a), 0, Math.cos(a)), up = V.of(-Math.cos(a) * 0.36, 0.93, -Math.sin(a) * 0.36);
            r.ellipsoid(s.w(c.x, c.y, c.z), s.wd(across.x * 0.50, 0, across.z * 0.50), s.wd(up.x * 0.50, up.y * 0.50, up.z * 0.50),
                    s.wd(out.x * 0.07, out.y * 0.07, out.z * 0.07), i == 1 ? Mat.of(0xD8CEB0) : Mat.team(1.0));
            r.sphere(s.w(c.x + out.x * 0.07, c.y + out.y * 0.07, c.z + out.z * 0.07), 0.11, Mat.metal(0x8A9098));
            if (r.snowed) {
                // A ridge along the upper rim, and what slid off it.
                for (int k = -3; k <= 3; k++) {
                    double b = k * 0.24, sn = Math.sin(b) * 0.50, cs = Math.cos(b) * 0.50;
                    r.sphere(s.w(c.x + across.x * sn + up.x * cs, c.y + up.y * cs + 0.025, c.z + across.z * sn + up.z * cs), 0.075 - 0.010 * Math.abs(k), SNOW);
                }
                r.ellipsoid(s.w(c.x * 1.30, 0.02, c.z * 1.30), s.wd(0.42, 0, 0), s.wd(0, 0.11, 0), s.wd(0, 0, 0.42), SNOW);
            }
        }
        if (r.snowed) {
            r.ellipsoid(s.w(0, 0.02, 0), s.wd(0.80, 0, 0), s.wd(0, 0.15, 0), s.wd(0, 0, 0.80), SNOW);
            r.ellipsoid(s.w(0, 2.20, 0), s.wd(0.20, 0, 0), s.wd(0, 0.10, 0), s.wd(0, 0, 0.17), SNOW);
        }
    }

    /** Three poles over the fire and a pot hung from them. */
    public static void pot(Raster r) {
        Structures s = new Structures(r, yaw(1));
        r.ink = 0.5;
        for (int i = 0; i < 3; i++) {
            double a = i * 2 * Math.PI / 3 + 0.5;
            r.capsule(s.w(Math.cos(a) * 1.05, 0, Math.sin(a) * 1.05), s.w(-Math.cos(a) * 0.10, 2.35, -Math.sin(a) * 0.10), 0.045, 0.035, POLE);
        }
        Mat iron = Mat.of(0x34302E);
        r.capsule(s.w(0, 2.2, 0), s.w(0, 1.68, 0), 0.018, iron);
        r.ellipsoid(s.w(0, 1.32, 0), s.wd(0.36, 0, 0), s.wd(0, 0.30, 0), s.wd(0, 0, 0.36), iron);
        r.ellipsoid(s.w(0, 1.54, 0), s.wd(0.33, 0, 0), s.wd(0, 0.045, 0), s.wd(0, 0, 0.33), Mat.of(0x57504A));
        r.ellipsoid(s.w(0, 1.57, 0), s.wd(0.27, 0, 0), s.wd(0, 0.035, 0), s.wd(0, 0, 0.27), Mat.of(0xB08040));
    }

    /** Where a fire was: a ring of blackened earth, charred ends, a few stones. */
    public static void ashes(Raster r) {
        Structures s = new Structures(r, yaw(1));
        r.ink = 0.25;
        r.castShadow = false;
        r.ellipsoid(s.w(0, 0, 0), s.wd(1.15, 0, 0), s.wd(0, 0.03, 0), s.wd(0, 0, 1.05), Mat.of(0x3A322A));
        r.ellipsoid(s.w(0.05, 0.02, 0), s.wd(0.72, 0, 0), s.wd(0, 0.05, 0), s.wd(0, 0, 0.66), Mat.of(0x77706A));
        for (int i = 0; i < 6; i++) {
            double a = i * 1.1;
            r.capsule(s.w(Math.cos(a) * 0.25, 0.08, Math.sin(a) * 0.25), s.w(Math.cos(a + 0.3) * 0.85, 0.06, Math.sin(a + 0.3) * 0.85), 0.055, Mat.of(0x1E1A18));
        }
        for (int i = 0; i < 8; i++) {
            double a = i * 0.785 + 0.15 * hash(i);
            r.ellipsoid(s.w(Math.cos(a) * 1.12, 0.07, Math.sin(a) * 1.05), s.wd(0.17, 0, 0), s.wd(0, 0.11, 0), s.wd(0, 0, 0.14), stone(0x77706A, 0.25));
        }
    }

    /** Of a cart, in its own measures: from the axle to the middle of the mule, and the wheel's radius. */
    public static final double CART_SHAFTS = 1.17, CART_WHEEL = 0.33;
    /** Loads as world.Carts counts them; and the pictures of a wheel from one spoke to the next. */
    public static final int CART_LOADS = 5, CART_TURNS = 4;
    private static final int SPOKES = 6;

    /** A trader's two-wheeled cart, its shafts reaching forward to the mule; the origin is under the axle. */
    public static void cart(Raster r, int load, int turn, int direction) {
        V f = View.facing(direction), l = V.UP.cross(f).norm();
        Mat wood = Mat.of(0x8A6038), dark = Mat.of(0x5C3E24), board = planks(0x9A7046, 0.09), tyre = Mat.of(0x4A4038);
        double hub = CART_WHEEL;
        for (int e = -1; e <= 1; e += 2) {
            double x = e * 0.35;
            V prev = null;
            for (int i = 0; i <= 18; i++) {
                double a = i * Math.PI / 9;
                V at = local(l, f, x, hub + Math.cos(a) * (hub - 0.022), Math.sin(a) * (hub - 0.022));
                if (prev != null) {
                    r.capsule(prev, at, 0.026, tyre);
                }
                prev = at;
            }
            for (int i = 0; i < SPOKES; i++) {
                double a = (i + turn / (double) CART_TURNS) * 2 * Math.PI / SPOKES;
                r.capsule(local(l, f, x, hub, 0), local(l, f, x, hub + Math.cos(a) * 0.30, Math.sin(a) * 0.30), 0.017, wood);
            }
            r.capsule(local(l, f, x - 0.03, hub, 0), local(l, f, x + 0.05 * e, hub, 0), 0.052, dark);
        }
        r.capsule(local(l, f, -0.35, hub, 0), local(l, f, 0.35, hub, 0), 0.028, dark);
        // The bed, railed at the sides, a board at the head.
        r.box(local(l, f, 0, 0.42, -0.04), l.mul(0.27), V.UP.mul(0.022), f.mul(0.52), board);
        for (int e = -1; e <= 1; e += 2) {
            r.box(local(l, f, e * 0.27, 0.51, -0.04), l.mul(0.016), V.UP.mul(0.055), f.mul(0.52), board);
            for (int i = 0; i < 3; i++) {
                r.capsule(local(l, f, e * 0.285, 0.40, -0.50 + i * 0.46), local(l, f, e * 0.30, 0.66, -0.50 + i * 0.46), 0.020, dark);
            }
            r.capsule(local(l, f, e * 0.24, 0.41, 0.30), local(l, f, e * 0.22, 0.50, CART_SHAFTS + 0.16), 0.024, wood);
        }
        r.box(local(l, f, 0, 0.53, 0.48), l.mul(0.27), V.UP.mul(0.09), f.mul(0.016), board);
        switch (load) {
            case 1: {
                Mat sack = Mat.of(0xC8B282), tie = Mat.of(0x6E5636);
                double[][] at = {{-0.13, 0.55, 0.28}, {0.13, 0.55, 0.27}, {-0.13, 0.55, -0.06}, {0.13, 0.55, -0.08},
                    {0.0, 0.55, -0.38}, {0.02, 0.73, 0.10}};
                for (int i = 0; i < at.length; i++) {
                    r.ellipsoid(local(l, f, at[i][0], at[i][1], at[i][2]), l.mul(0.135), V.UP.mul(0.105), f.mul(0.175),
                            i % 2 == 0 ? sack : sack.shade(0.9));
                    r.sphere(local(l, f, at[i][0] * 1.1, at[i][1] + 0.05, at[i][2] - 0.17), 0.036, tie);
                }
                break;
            }
            case 2: {
                Mat bark = Mat.of(0x5E4630), cut = Mat.of(0xD8AE70);
                double[][] at = {{-0.17, 0.53}, {0.0, 0.53}, {0.17, 0.53}, {-0.085, 0.67}, {0.085, 0.67}};
                for (int i = 0; i < at.length; i++) {
                    double back = -0.74 + 0.06 * (i % 3), front = 0.42 + 0.03 * (i % 2);
                    r.capsule(local(l, f, at[i][0], at[i][1], back), local(l, f, at[i][0], at[i][1], front), 0.082, bark);
                    r.ellipsoid(local(l, f, at[i][0], at[i][1], back - 0.055), l.mul(0.070), V.UP.mul(0.070), f.mul(0.045), cut);
                }
                r.capsule(local(l, f, -0.27, 0.60, -0.2), local(l, f, 0, 0.765, -0.2), 0.016, ROPE);
                r.capsule(local(l, f, 0, 0.765, -0.2), local(l, f, 0.27, 0.60, -0.2), 0.016, ROPE);
                break;
            }
            case 3: {
                Mat basket = Mat.of(0x9A7A4A);
                for (int i = 0; i < 2; i++) {
                    double z = 0.22 - i * 0.48;
                    r.capsule(local(l, f, 0, 0.53, z), local(l, f, 0, 0.60, z), 0.20, 0.215, basket);
                    for (int k = 0; k < 9; k++) {
                        double a = k * 2.399, d = 0.055 * Math.sqrt(k);
                        r.sphere(local(l, f, Math.cos(a) * d, 0.80 - 0.012 * k, z + Math.sin(a) * d), 0.062,
                                Mat.of(k % 3 == 0 ? 0x8A4E34 : k % 3 == 1 ? 0x5A5658 : 0x6E3E2C));
                    }
                }
                break;
            }
            case 4: {
                Mat fleece = Mat.of(0xE8E0CC);
                for (int i = 0; i < 8; i++) {
                    double x = (i % 2 == 0 ? -0.12 : 0.12) * (i < 6 ? 1 : 0.4), z = 0.30 - (i / 2) * 0.30 + (i < 6 ? 0 : 0.42);
                    r.sphere(local(l, f, x, i < 6 ? 0.56 : 0.72, z), 0.155, i % 3 == 0 ? fleece.shade(0.9) : fleece);
                }
                break;
            }
            default:
                // A halter and an empty sack thrown in the bottom.
                r.ellipsoid(local(l, f, 0.08, 0.46, 0.22), l.mul(0.14), V.UP.mul(0.03), f.mul(0.16), Mat.of(0xB49E70));
                break;
        }
    }

    /** A torch: a stick with pitched rag bound round its head; the flame is drawn over it. */
    public static void torch(Raster r, double tall) {
        r.capsule(V.of(0, 0, 0), V.of(0.02, tall, 0), 0.045, 0.055, Mat.of(0x6A4526));
        r.capsule(V.of(0.02, tall - 0.22, 0), V.of(0.02, tall, 0), 0.095, 0.115, Mat.of(0x241A14));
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
        boat(r, direction, front, BOAT_HALF_LENGTH, 0.52, new double[]{0.05, -0.75});
    }

    /** Half the length of the broad boat a lord crosses in with his horse. */
    public static final double BARGE_HALF_LENGTH = 2.05;

    /** That boat: one bench in the stern, and room before it for the horse to stand. */
    public static void barge(Raster r, int direction, boolean front) {
        boat(r, direction, front, BARGE_HALF_LENGTH, 0.66, new double[]{-1.30});
    }

    private static void boat(Raster r, int direction, boolean front, double length, double width, double[] thwarts) {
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
            double half = width * Math.pow(Math.max(0, 1 - Math.pow(au, u > 0 ? 1.7 : 2.6)), 0.65);
            double sheer = 0.40 + 0.12 * u * u;
            double z = u * length;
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
            V stem = local(left, fwd, 0, 0.55, length * 1.02);
            r.capsule(local(left, fwd, 0, 0.1, length * 0.98), stem, 0.04, GUNWALE);
            // Two thwarts: the rower's bench amidships and one aft.
            for (double tz : thwarts) {
                double half = width * Math.pow(Math.max(0, 1 - Math.pow(Math.abs(tz / length), 2.6)), 0.65);
                r.box(local(left, fwd, 0, 0.26, tz), left.mul(half - 0.04), V.UP.mul(0.025), fwd.mul(0.09), THWART);
            }
        }
    }

    private static final Mat TAR = Mat.of(0x35281C), CORK = Mat.of(0xB88A50), MESH = Mat.of(0x9A8862);

    /**
     * Nobody's just now: the oars laid in along the benches, a net dropped
     * in the bow, a bailer aft, and a rope from the stem to a stake.
     */
    public static void moored(Raster r, int direction) {
        boat(r, direction, false);
        V fwd = View.facing(direction), left = V.UP.cross(fwd).norm();
        for (int e = -1; e <= 1; e += 2) {
            V grip = local(left, fwd, e * 0.16, 0.34, -0.92), neck = local(left, fwd, e * 0.23, 0.36, 0.42);
            r.capsule(grip, neck, 0.022, OAR);
            // The blade lies flat, broadest near its end.
            r.ellipsoid(local(left, fwd, e * 0.25, 0.37, 0.66), left.mul(0.060), V.UP.mul(0.014), fwd.mul(0.25), OAR);
            // Rowlocks.
            r.capsule(local(left, fwd, e * 0.515, 0.40, 0.24), local(left, fwd, e * 0.515, 0.49, 0.24), 0.016, TAR);
            r.capsule(local(left, fwd, e * 0.515, 0.40, 0.34), local(left, fwd, e * 0.515, 0.49, 0.34), 0.016, TAR);
        }
        r.ellipsoid(local(left, fwd, 0, 0.22, 0.86), left.mul(0.20), V.UP.mul(0.12), fwd.mul(0.20), MESH);
        for (int i = 0; i < 7; i++) {
            double a = i * 0.9;
            r.sphere(local(left, fwd, 0.17 * Math.cos(a), 0.29 - 0.02 * (i % 3), 0.86 + 0.17 * Math.sin(a)), 0.030, CORK);
            r.capsule(local(left, fwd, 0.18 * Math.cos(a), 0.26, 0.86 + 0.18 * Math.sin(a)),
                    local(left, fwd, 0.05 * Math.cos(a + 2), 0.35, 0.86 + 0.05 * Math.sin(a + 2)), 0.010, TAR);
        }
        r.capsule(local(left, fwd, 0.14, 0.10, -0.46), local(left, fwd, 0.14, 0.20, -0.46), 0.075, 0.085, CORK);
        r.ellipsoid(local(left, fwd, 0.14, 0.275, -0.46), left.mul(0.065), V.UP.mul(0.012), fwd.mul(0.065), TAR);
        // The stake on the bank, and the rope sagging to it.
        V ring = local(left, fwd, 0, 0.46, BOAT_HALF_LENGTH * 1.02), stake = local(left, fwd, 0.10, 0.34, 2.02);
        r.capsule(local(left, fwd, 0.10, 0, 2.02), local(left, fwd, 0.12, 0.56, 2.06), 0.045, 0.038, POLE);
        V last = ring;
        for (int i = 1; i <= 6; i++) {
            double u = i / 6.0;
            V next = ring.lerp(stake, u).add(V.UP, -0.16 * Math.sin(Math.PI * u));
            r.capsule(last, next, 0.016, ROPE);
            last = next;
        }
        r.capsule(stake.add(V.UP, -0.03).add(left, -0.05), stake.add(V.UP, 0.03).add(left, 0.05), 0.030, ROPE);
    }

    private static final Mat OAR = Mat.of(0xA07A4C);

    /** Drawn up for repair or for the winter: keel to the sky across two logs, tarred along the seams, the oars leaned on it. */
    public static void hauled(Raster r, int direction) {
        V fwd = View.facing(direction), left = V.UP.cross(fwd).norm();
        r.ink = 0.5;
        int nz = 22, nt = 14;
        double top = 0.66, length = BOAT_HALF_LENGTH;
        V[][] at = new V[nz + 1][nt + 1], n = new V[nz + 1][nt + 1];
        for (int i = 0; i <= nz; i++) {
            double u = -1 + 2.0 * i / nz, au = Math.abs(u);
            double half = 0.52 * Math.pow(Math.max(0, 1 - Math.pow(au, u > 0 ? 1.7 : 2.6)), 0.65);
            double sheer = 0.40 + 0.12 * u * u;
            for (int j = 0; j <= nt; j++) {
                double th = Math.PI * j / nt, c = Math.cos(th), sn = Math.sin(th);
                double y = sheer - (sheer + 0.12) * Math.pow(sn, 0.7);
                at[i][j] = local(left, fwd, half * c, top - y, u * length);
                n[i][j] = left.mul(c).add(V.UP, sn * 0.8 + 0.05).add(fwd, u * 0.3).norm();
            }
        }
        for (int i = 0; i < nz; i++) {
            for (int j = 0; j < nt; j++) {
                r.triangle(at[i][j], at[i + 1][j], at[i + 1][j + 1], n[i][j], n[i + 1][j], n[i + 1][j + 1], PLANK);
                r.triangle(at[i][j], at[i + 1][j + 1], at[i][j + 1], n[i][j], n[i + 1][j + 1], n[i][j + 1], PLANK);
            }
            for (int side : new int[]{0, nt}) {
                r.capsule(at[i][side], at[i + 1][side], 0.035, GUNWALE);
            }
            // Two seams payed with tar.
            for (int seam : new int[]{3, nt - 3}) {
                r.capsule(at[i][seam].add(n[i][seam], -0.004), at[i + 1][seam].add(n[i + 1][seam], -0.004), 0.012, TAR);
            }
        }
        // The keel, and the stem running down from it.
        r.capsule(local(left, fwd, 0, top + 0.13, -length * 0.93), local(left, fwd, 0, top + 0.13, length * 0.90), 0.034, GUNWALE);
        r.capsule(local(left, fwd, 0, top + 0.13, length * 0.90), local(left, fwd, 0, 0.14, length * 1.02), 0.036, GUNWALE);
        r.capsule(local(left, fwd, 0, top + 0.13, -length * 0.93), local(left, fwd, 0, 0.18, -length * 1.00), 0.036, GUNWALE);
        for (int e = -1; e <= 1; e += 2) {
            r.capsule(local(left, fwd, -0.74, 0.085, e * 0.62), local(left, fwd, 0.74, 0.085, e * 0.62), 0.085, 0.075, POLE);
        }
        for (int e = 0; e < 2; e++) {
            double z = -0.30 + 0.22 * e;
            V foot = local(left, fwd, 0.80 + 0.05 * e, 0.04, z - 0.72), head = local(left, fwd, 0.40, 0.50, z + 0.42);
            r.capsule(foot, head, 0.022, OAR);
            V d = foot.sub(head).norm();
            r.ellipsoid(foot.add(d, -0.20), left.mul(0.03).add(V.UP, 0.052), V.UP.mul(0.012).add(left, -0.008), d.mul(0.23), OAR);
        }
        // The tar pot, left standing.
        r.ellipsoid(local(left, fwd, -0.86, 0.12, 0.10), left.mul(0.12), V.UP.mul(0.12), fwd.mul(0.12), Mat.of(0x34302E));
        r.ellipsoid(local(left, fwd, -0.86, 0.21, 0.10), left.mul(0.10), V.UP.mul(0.02), fwd.mul(0.10), Mat.of(0x15110E));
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

    private static final Mat L_PAINT = Mat.team(0.9);
    private static final Mat L_RAW = Mat.of(0xC9A06A);

    /** Gear broken in a fight: 0 half a shield, 1 a helmet, 2 a snapped shaft, 3 the stump of a sword. */
    public static void litter(Raster r, int kind, int direction) {
        V f = View.facing(direction);
        V l = V.UP.cross(f).norm();
        r.ink = 0.8;
        switch (kind) {
            case 0: {
                // Split down the grain, the raw wood showing along the break.
                for (int k = 0; k < 5; k++) {
                    double x = 0.04 + k * 0.075, half = Math.sqrt(Math.max(0.01, 0.17 - x * x)) * (k == 0 ? 0.8 : 1);
                    r.box(l.mul(x).add(V.UP, 0.05 + 0.03 * k).add(f, k == 0 ? 0.05 : 0), l.mul(0.036).add(V.UP, 0.012),
                            V.UP.mul(0.02), f.mul(half), k == 0 ? L_RAW : L_PAINT);
                }
                r.sphere(l.mul(0.10).add(V.UP, 0.10), 0.07, L_STEEL);
                r.box(l.mul(-0.24).add(V.UP, 0.03).add(f, 0.16), l.mul(0.03), V.UP.mul(0.015), f.mul(0.15).add(l, 0.05), L_RAW);
                break;
            }
            case 1:
                // On its side, the hollow of it to one way, dented.
                r.ellipsoid(V.UP.mul(0.13), f.mul(0.17), V.UP.mul(0.13), l.mul(0.14), L_STEEL);
                r.ellipsoid(V.UP.mul(0.12).add(f, -0.10), f.mul(0.085), V.UP.mul(0.10), l.mul(0.11), Mat.of(0x241C16));
                r.capsule(V.UP.mul(0.25).add(f, -0.06), V.UP.mul(0.17).add(f, 0.15), 0.022, L_STEEL);
                r.capsule(V.UP.mul(0.05).add(f, -0.14).add(l, 0.08), V.UP.mul(0.02).add(f, -0.32).add(l, 0.12), 0.014, L_LEATHER);
                break;
            case 2: {
                V a = f.mul(-0.70).add(V.UP, 0.04), b = f.mul(-0.05).add(V.UP, 0.05);
                r.capsule(a, b, 0.03, L_WOOD);
                r.capsule(b, b.add(f, 0.12).add(V.UP, 0.05), 0.024, 0.005, L_RAW);
                V c = f.mul(0.16).add(l, 0.18).add(V.UP, 0.04), d = f.mul(0.52).add(l, 0.42).add(V.UP, 0.04);
                r.capsule(c, d, 0.03, L_WOOD);
                r.capsule(c, c.add(f, -0.09).add(l, -0.05), 0.022, 0.005, L_RAW);
                r.capsule(d, d.add(f, 0.16).add(l, 0.11), 0.055, 0.004, L_STEEL);
                break;
            }
            default: {
                V a = f.mul(-0.32).add(V.UP, 0.05);
                r.capsule(a, a.add(f, 0.16), 0.034, L_LEATHER);
                r.sphere(a, 0.045, L_GOLD);
                r.capsule(a.add(f, 0.18).add(l, -0.13), a.add(f, 0.18).add(l, 0.13), 0.03, L_GOLD);
                r.box(a.add(f, 0.34), f.mul(0.15), V.UP.mul(0.02), l.mul(0.055), L_STEEL);
                r.box(a.add(f, 0.74).add(l, 0.14), f.mul(0.16).add(l, 0.05), V.UP.mul(0.018), l.mul(0.045), L_STEEL);
                break;
            }
        }
    }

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
    public static final int STAKE_VARIANTS = 3;
    /** Ways a run of stakes can lie, an eighth of a turn apart. */
    public static final int STAKE_WAYS = 4;

    /**
     * A short run of palisade: four sharpened logs side by side, lashed
     * together near the top, a little uneven. Drawn every couple of strides
     * round a village, each turned along the ring, they read as one wall.
     *
     * @param broken snapped off low, the tops lying about
     */
    public static void stakes(Raster r, int variant, int way, boolean broken) {
        r.ink = 0.6;
        java.util.Random rng = new java.util.Random(variant * 7919L + 3);
        V across = View.facing(way), out = V.UP.cross(across).norm();
        for (int i = 0; i < 4; i++) {
            double off = (i - 1.5) * 0.31;
            double h = 2.15 + rng.nextDouble() * 0.35;
            double lean = (rng.nextDouble() - 0.5) * 0.10;
            V base = across.mul(off);
            if (broken) {
                double left = 0.25 + 0.45 * rng.nextDouble();
                V stub = base.add(V.UP, left).add(out, 0.12 * (rng.nextDouble() - 0.5));
                r.capsule(base, stub, 0.155, 0.14, STAKE);
                r.capsule(stub, stub.add(V.UP, 0.16).add(across, 0.05), 0.09, 0.01, STAKE_TIP);
                V lies = base.add(out, 0.55 + 0.35 * i * (i % 2 == 0 ? 1 : -1)).add(V.UP, 0.13);
                V end = lies.add(out, (i % 2 == 0 ? 1 : -1) * 1.0).add(across, 0.7 * (rng.nextDouble() - 0.5));
                r.capsule(lies, end, 0.13, 0.12, STAKE);
                r.capsule(end, end.add(end.sub(lies).norm(), 0.26), 0.12, 0.01, STAKE_TIP);
                continue;
            }
            V top = base.add(V.UP, h).add(across, lean);
            r.capsule(base, top, 0.155, 0.135, STAKE);
            r.capsule(top, top.add(V.UP, 0.30), 0.135, 0.01, STAKE_TIP);
        }
        if (!broken) {
            for (int e = -1; e <= 1; e += 2) {
                V a = across.mul(-0.62).add(out, e * 0.13), b = across.mul(0.62).add(out, e * 0.13);
                r.capsule(a.add(V.UP, 1.75), b.add(V.UP, 1.75), 0.045, LASHING);
                r.capsule(a.add(V.UP, 0.65), b.add(V.UP, 0.65), 0.045, LASHING);
            }
        }
    }

    /** The gate in a palisade: two stout posts, a beam over them, and its leaves shut or folded back. */
    public static void palisadeGate(Raster r, int way, boolean shut) {
        r.ink = 0.6;
        V across = View.facing(way), out = V.UP.cross(across).norm();
        Mat plank = planks(0x8A6440, 0.16);
        for (int e = -1; e <= 1; e += 2) {
            V foot = across.mul(e * 1.45);
            r.capsule(foot, foot.add(V.UP, 3.35), 0.20, 0.18, STAKE);
            r.capsule(foot.add(V.UP, 3.35), foot.add(V.UP, 3.70), 0.18, 0.02, STAKE_TIP);
            V mid = shut ? across.mul(e * 0.66).add(V.UP, 1.12) : across.mul(e * 1.40).add(out, 0.62).add(V.UP, 1.12);
            V wide = shut ? across.mul(0.62) : out.mul(0.62), thick = shut ? out.mul(0.06) : across.mul(0.06);
            r.box(mid, wide, V.UP.mul(1.02), thick, plank);
            for (int k = -1; k <= 1; k += 2) {
                V bar = mid.add(V.UP, k * 0.62);
                r.box(bar, wide.mul(0.98), V.UP.mul(0.075), thick.mul(1.9), LASHING);
            }
        }
        V a = across.mul(-1.6).add(V.UP, 2.95), b = across.mul(1.6).add(V.UP, 2.95);
        r.capsule(a, b, 0.14, STAKE);
        r.capsule(a.add(V.UP, 0.26), b.add(V.UP, 0.26), 0.11, STAKE);
    }

    /** A scaling ladder: its foot at the origin, leaning the way it faces against stakes a stride and a half off. */
    public static void ladder(Raster r, int direction) {
        r.ink = 0.5;
        V f = View.facing(direction), l = V.UP.cross(f).norm();
        Mat pole = Mat.of(0xA07C4C), rung = Mat.of(0x86643A);
        V top = f.mul(1.42).add(V.UP, 3.05);
        for (int e = -1; e <= 1; e += 2) {
            r.capsule(l.mul(e * 0.30), top.add(l, e * 0.24), 0.050, 0.042, pole);
        }
        for (int i = 1; i < 9; i++) {
            V mid = top.mul(i / 9.0);
            double w = 0.31 - 0.06 * i / 9.0;
            r.capsule(mid.add(l, -w), mid.add(l, w), 0.032, rung);
        }
    }

    /** Pictures of a ram: its wheels from spoke to spoke, then one swing of the log. */
    public static final int RAM_ROLL = 3, RAM_SWING = 9;

    /**
     * A ram: an iron-shod trunk slung from ropes under a roof of raw hides on
     * four solid wheels. Its men are inside, and only their feet are seen.
     */
    public static void ram(Raster r, int frame, int direction) {
        r.ink = 0.55;
        V f = View.facing(direction), l = V.UP.cross(f).norm();
        boolean rolling = frame < RAM_ROLL;
        double t = rolling ? 0 : (frame - RAM_ROLL) / (double) RAM_SWING;
        // Drawn slowly back, let go, and home at two thirds.
        double swing = rolling ? 0 : t < 0.45 ? -0.62 * Math.sin(t / 0.45 * Math.PI / 2)
                : t < 0.66 ? -0.62 + 1.12 * Math.pow((t - 0.45) / 0.21, 1.6) : 0.50 * (1 - (t - 0.66) / 0.34);
        Mat beam = Mat.of(0x6E4E30), hide = Mat.paint((x, y, z, nx, ny, nz, out) -> {
            double k = 0.88 + 0.12 * Math.sin(x * 3.1 + y * 2.2) * Math.sin(z * 2.7 - y * 1.3);
            double patch = Math.sin(x * 1.7 + 2) * Math.sin(z * 1.9 + 1) > 0.1 ? 1 : 0.80;
            out[0] = 0.56 * k * patch;
            out[1] = 0.41 * k * patch;
            out[2] = 0.27 * k * patch;
        });
        double turn = rolling ? frame / (double) RAM_ROLL : 0;
        for (int e = -1; e <= 1; e += 2) {
            for (int k = -1; k <= 1; k += 2) {
                V hub = local(l, f, e * 0.98, 0.42, k * 1.05);
                r.ellipsoid(hub, l.mul(0.09), V.UP.mul(0.42), f.mul(0.42), beam.shade(1.15));
                r.ellipsoid(hub.add(l, e * 0.05), l.mul(0.08), V.UP.mul(0.13), f.mul(0.13), Mat.of(0x3A3430));
                for (int q = 0; q < 2; q++) {
                    double a = (turn + q) * Math.PI / 2 + 0.4;
                    V arm = V.UP.mul(Math.cos(a) * 0.36).add(f, Math.sin(a) * 0.36);
                    r.capsule(hub.add(l, e * 0.08).sub(arm), hub.add(l, e * 0.08).add(arm), 0.045, beam.shade(0.7));
                }
                r.capsule(local(l, f, e * 0.82, 0.5, k * 1.25), local(l, f, e * 0.74, 1.75, k * 1.20), 0.075, beam);
                // Feet, stepping as it rolls and braced as it strikes.
                double step = rolling ? 0.22 * Math.sin((turn + (e * k + 1) / 4.0) * Math.PI * 2) : 0.14 * k;
                r.capsule(local(l, f, e * 0.45, 0.10, k * 0.5 + step), local(l, f, e * 0.45, 0.85, k * 0.5), 0.09, Mat.of(0x4A3C30));
                r.capsule(local(l, f, e * 0.45, 0.07, k * 0.5 + step), local(l, f, e * 0.45, 0.06, k * 0.5 + step + 0.22), 0.075, Mat.of(0x2E2620));
            }
            r.capsule(local(l, f, e * 0.84, 0.50, -1.45), local(l, f, e * 0.84, 0.50, 1.45), 0.085, beam);
        }
        for (int i = 0; i < 6; i++) {
            double z0 = -1.55 + i * 3.1 / 6, z1 = z0 + 3.1 / 6 + 0.02;
            for (int e = -1; e <= 1; e += 2) {
                double sag = 0.05 * (i % 2);
                V a0 = local(l, f, 0, 2.55, z0), a1 = local(l, f, 0, 2.55, z1);
                V b0 = local(l, f, e * 1.18, 1.38 - sag, z0), b1 = local(l, f, e * 1.18, 1.38 - sag, z1);
                r.quad(a0, a1, b1, b0, i % 2 == 0 ? hide : hide.shade(0.9));
            }
        }
        r.capsule(local(l, f, 0, 2.57, -1.62), local(l, f, 0, 2.57, 1.62), 0.06, beam);
        double y = 0.98 + 0.10 * swing * swing;
        r.capsule(local(l, f, 0, y, -1.7 + swing), local(l, f, 0, y, 2.0 + swing), 0.21, 0.19, Mat.of(0x7A5A3A));
        r.capsule(local(l, f, 0, y, 1.80 + swing), local(l, f, 0, y, 2.18 + swing), 0.24, 0.17, Mat.metal(0x5A5E64));
        for (int k = -1; k <= 1; k += 2) {
            r.capsule(local(l, f, 0, 2.45, k * 0.95), local(l, f, 0, y + 0.2, k * 0.95 + swing), 0.028, ROPE);
        }
    }

    // ------------------------------------------------- what is left behind

    /** Forms of a stump and of a heap of bones. */
    public static final int REMNANT_VARIANTS = 4;

    private static final Mat BARK = Mat.paint((x, y, z, nx, ny, nz, out) -> {
        double a = Math.atan2(z, x);
        double furrow = 0.80 + 0.20 * Math.sin(a * 13 + Math.sin(y * 17) * 0.8);
        // Moss creeps up the side the sun does not reach.
        double moss = Math.max(0, Math.min(1, (nx * 0.7 - nz * 0.4) * 1.6 - y * 1.8 + 0.2));
        out[0] = (0.40 * (1 - moss) + 0.27 * moss) * furrow;
        out[1] = (0.29 * (1 - moss) + 0.38 * moss) * furrow;
        out[2] = (0.18 * (1 - moss) + 0.17 * moss) * furrow;
    });
    private static final Mat HEARTWOOD = Mat.paint((x, y, z, nx, ny, nz, out) -> {
        double d = Math.hypot(x, z);
        double ring = 0.90 + 0.10 * Math.sin(d * 105 + Math.sin(Math.atan2(z, x) * 3) * 0.7);
        double dry = 1.0 - 0.35 * Math.max(0, d - 0.12) / 0.16;
        out[0] = 0.80 * ring * dry;
        out[1] = 0.63 * ring * dry;
        out[2] = 0.39 * ring * dry;
    });
    private static final Mat BONE = Mat.of(0xB9AB8C);
    private static final Mat BONE_OLD = Mat.of(0x8F8064);
    private static final Mat SOCKET = Mat.of(0x2C241A);

    /** What the axe leaves: a barked butt, its cut face, roots gripping the ground. */
    public static void stump(Raster r, int variant) {
        r.ink = 0.7;
        java.util.Random rng = new java.util.Random(41L + variant * 977L);
        double rad = 0.21 + 0.02 * variant, h = 0.26 + rng.nextDouble() * 0.16;
        double lean = 0.10 * (rng.nextDouble() - 0.5);
        int n = 18;
        V top = V.of(lean, h, 0);
        for (int i = 0; i < n; i++) {
            double a0 = Math.PI * 2 * i / n, a1 = Math.PI * 2 * (i + 1) / n;
            V d0 = V.of(Math.cos(a0), 0, Math.sin(a0)), d1 = V.of(Math.cos(a1), 0, Math.sin(a1));
            // The butt flares to the ground.
            V b0 = d0.mul(rad * 1.35), b1 = d1.mul(rad * 1.35);
            V t0 = top.add(d0, rad).add(V.UP, 0.03 * Math.cos(a0 - 0.6)), t1 = top.add(d1, rad).add(V.UP, 0.03 * Math.cos(a1 - 0.6));
            r.triangle(b0, b1, t1, d0, d1, d1, BARK);
            r.triangle(b0, t1, t0, d0, d1, d0, BARK);
            r.triangle(top, t0, t1, V.UP, V.UP, V.UP, HEARTWOOD);
        }
        // The splinter left standing where the trunk tore off the last inch.
        V hinge = top.add(V.of(-0.5 * rad, 0, 0.6 * rad));
        for (int i = 0; i < 3; i++) {
            V at = hinge.add(V.of(0.05 * i, 0, 0.03 * i));
            r.capsule(at, at.add(V.UP, 0.05 + 0.05 * rng.nextDouble()), 0.018, 0.004, L_CUT);
        }
        int roots = 4 + variant % 2;
        for (int i = 0; i < roots; i++) {
            double a = Math.PI * 2 * (i + 0.4 * rng.nextDouble()) / roots;
            V d = V.of(Math.cos(a), 0, Math.sin(a));
            r.capsule(d.mul(rad * 0.9).add(V.UP, 0.07), d.mul(rad * 1.35 + 0.16 + 0.08 * rng.nextDouble()),
                    0.075, 0.018, BARK);
        }
    }

    /** A picked carcass: the spine with its ribs, a skull, a leg bone or two. */
    public static void bones(Raster r, int variant) {
        r.ink = 0.8;
        java.util.Random rng = new java.util.Random(53L + variant * 613L);
        V f = View.facing(variant * 2 + 1);
        V l = V.UP.cross(f).norm();
        V prev = null;
        for (int i = 0; i <= 9; i++) {
            double t = i / 9.0;
            V p = f.mul(-0.34 + 0.62 * t).add(l, 0.05 * Math.sin(t * 5 + variant)).add(V.UP, 0.06 + 0.05 * Math.sin(Math.PI * t));
            r.sphere(p, 0.026, i % 2 == 0 ? BONE : BONE_OLD);
            if (prev != null) {
                r.capsule(prev, p, 0.016, BONE_OLD);
            }
            prev = p;
            if (i >= 2 && i <= 7) {
                // Ribs arch out of the spine; one side has mostly fallen in.
                for (int side = -1; side <= 1; side += 2) {
                    if (side < 0 && rng.nextDouble() < 0.45) {
                        continue;
                    }
                    double wide = 0.20 * Math.sin(Math.PI * (t * 0.8 + 0.12));
                    V a = p.add(l, side * wide * 0.7).add(V.UP, 0.13);
                    V b = p.add(l, side * wide * 1.15).add(V.UP, side < 0 ? 0.0 : 0.05);
                    r.capsule(p, a, 0.014, 0.012, BONE);
                    r.capsule(a, V.of(b.x, 0.01, b.z), 0.012, 0.007, BONE);
                }
            }
        }
        V skull = f.mul(0.46).add(l, 0.10 * (rng.nextDouble() - 0.5)).add(V.UP, 0.075);
        r.ellipsoid(skull, f.mul(0.095), V.UP.mul(0.07), l.mul(0.062), BONE);
        r.ellipsoid(skull.add(f, 0.10).add(V.UP, -0.025), f.mul(0.08), V.UP.mul(0.035), l.mul(0.035), BONE);
        r.sphere(skull.add(f, 0.045).add(l, 0.052).add(V.UP, 0.015), 0.021, SOCKET);
        r.sphere(skull.add(f, 0.045).add(l, -0.052).add(V.UP, 0.015), 0.021, SOCKET);
        for (int i = 0; i < 2; i++) {
            V at = l.mul(i == 0 ? 0.34 : -0.30).add(f, -0.12 + 0.3 * rng.nextDouble()).add(V.UP, 0.02);
            V along = f.mul(0.8 - rng.nextDouble()).add(l, 0.5).norm().mul(0.13);
            r.capsule(at.sub(along), at.add(along), 0.017, BONE);
            r.sphere(at.sub(along), 0.028, BONE);
            r.sphere(at.add(along), 0.028, BONE);
        }
    }

    private static final Mat GOOSE = Mat.of(0xE8E2D2);
    private static final Mat GOOSE_COCK = Mat.of(0xA8402E);

    private static void fletch(Raster r, V tail, V along, V a, V b) {
        // Three feathers bound to the shaft: two white, the cock feather red.
        V[] out = {a, a.mul(-0.5).add(b, 0.87), a.mul(-0.5).add(b, -0.87)};
        for (int k = 0; k < 3; k++) {
            V n = View.TOWARD;
            r.triangle(tail.add(along, 0.02), tail.add(out[k], 0.095).add(along, 0.03),
                    tail.add(along, 0.24), n, n, n, k == 0 ? GOOSE_COCK : GOOSE);
        }
    }

    /** An arrow lying level along the screen, about its middle; the drawing turns it. */
    public static void arrow(Raster r) {
        r.castShadow = false;
        r.ink = 0.6;
        V d = View.RIGHT;
        r.capsule(d.mul(-0.5), d.mul(0.42), 0.026, L_WOOD);
        r.capsule(d.mul(0.40), d.mul(0.56), 0.042, 0.004, L_STEEL);
        fletch(r, d.mul(-0.5), d, View.UP, View.TOWARD);
        r.castShadow = true;
    }

    /** An arrow standing in the ground, flown that way; its head is out of sight. */
    public static void arrowStuck(Raster r, int direction) {
        r.ink = 0.6;
        V f = View.facing(direction);
        V d = f.mul(0.62).add(V.UP, -0.78).norm();
        V tail = d.mul(-0.62);
        r.capsule(tail, d.mul(0.01), 0.030, L_WOOD);
        V a = V.UP.cross(f).norm();
        fletch(r, tail, d, a, d.cross(a).norm());
        // The turf it broke.
        r.ellipsoid(V.of(0, 0.0, 0), V.of(0.06, 0, 0), V.of(0, 0.03, 0), V.of(0, 0, 0.06), SOCKET);
    }
}
