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

    private static final Mat BEAM = Mat.of(0x553A24).as(Mat.Grain.TIMBER);
    private static final Mat DOOR = Mat.of(0x5A3A22);
    private static final Mat DARK = Mat.of(0x1C1612);
    private static final Mat SHUTTER = Mat.of(0x6E4A2A).as(Mat.Grain.TIMBER), IRONWORK = Mat.metal(0x4A4E54), PEG = Mat.of(0x2A1C12);
    private static final Mat GLASS = Mat.of(0x2A3A42).shine(0.5), LEAD = Mat.of(0x5C6064);
    private static final Mat WATER = Mat.of(0x2C4A5C);
    private static final Mat ROPE = Mat.of(0xB8A478);
    private static final Mat GOLD = Mat.metal(0xD8B048);
    private static final Mat POLE = Mat.of(0x7A5430).as(Mat.Grain.TIMBER);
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

    /** How far along a wall or a roof a point is, on the level, whichever way that faces. */
    private static double along(double x, double z, double nx, double nz) {
        double flat = Math.sqrt(nx * nx + nz * nz);
        return flat < 0.05 ? x : (x * nz - z * nx) / flat;
    }

    private static double smooth(double k) {
        k = Math.max(0, Math.min(1, k));
        return k * k * (3 - 2 * k);
    }

    /** Between two colours. */
    private static void mix(double[] out, int rgb, double k) {
        out[0] += (((rgb >> 16) & 255) / 255.0 - out[0]) * k;
        out[1] += (((rgb >> 8) & 255) / 255.0 - out[1]) * k;
        out[2] += ((rgb & 255) / 255.0 - out[2]) * k;
    }

    /**
     * Straw laid in courses down the slope: each ends in a ragged edge that
     * throws a shadow on the one below, every stalk of a tone of its own,
     * with old grey patches and moss where the wet stays.
     */
    private static Mat thatch(int rgb, double age) {
        return Mat.paint((x, y, z, nx, ny, nz, out) -> {
            double u = along(x, z, nx, nz);
            double stalk = noise(u * 34, y * 2.2, 3.1) * 0.6 + noise(u * 71, y * 4.5, 8.7) * 0.4;
            double c = (y + 0.05 * noise(u * 9, y * 1.5, 1.3) + 0.035 * noise(u * 31, 0.5, 2.9)) / 0.27, f = c - Math.floor(c);
            // f is 0 at the lower edge of a course, right above the shadow it throws.
            double edge = f > 0.86 ? 0.66 : 1.06 - 0.16 * f;
            set(out, rgb, (0.74 + 0.46 * stalk) * edge - age);
            double old = smooth((noise(u * 1.5, y * 1.8, 5.5) - 0.52) * 4);
            mix(out, 0x8E8468, 0.38 * old * stalk);
            double moss = smooth((noise(u * 2.7 + 9, y * 3.1, 7.7) - 0.66) * 6) * smooth((2.6 - y) * 0.9);
            mix(out, 0x66703A, 0.55 * moss);
        });
    }

    /** Upright boards, no two of a colour, with the grain in them, knots, and nails at the rails. */
    private static Mat planks(int rgb, double width) {
        return Mat.paint((x, y, z, nx, ny, nz, out) -> {
            double u = along(x, z, nx, nz), b = u / width, f = b - Math.floor(b);
            int board = (int) Math.floor(b);
            double tone = 0.84 + 0.30 * hash(board, 3, 11);
            double wave = 0.6 * noise(u * 4, y * 1.6, board), grain = 0.90 + 0.10 * Math.sin((u * 70 + wave * 26)) + 0.10 * noise(u * 40, y * 2.4, board);
            double k = tone * grain;
            if (f < 0.07 || f > 0.97) {
                k = 0.42;
            } else if (f < 0.15) {
                k *= 1.16;
            }
            double ky = y * 1.1 + hash(board, 5, 2) * 3, kf = ky - Math.floor(ky);
            double kx = (f - 0.35 - 0.3 * hash(board, (int) Math.floor(ky), 4)) * width, kv = (kf - 0.5) / 1.1, knot = Math.sqrt(kx * kx + kv * kv);
            if (hash(board, (int) Math.floor(ky), 9) > 0.55 && knot < 0.034) {
                k *= knot < 0.018 ? 0.50 : 0.78;
            }
            double ny0 = y / 0.62, nf = (ny0 - Math.floor(ny0)) * 0.62;
            if (Math.abs(nf - 0.10) < 0.016 && Math.abs(f - 0.5) * width < 0.016) {
                k = 0.30;
            }
            set(out, rgb, k);
            // Silvered by the weather high up, dark with splashed mud low down.
            mix(out, 0x8C8880, 0.16 * smooth(y - 0.8) * noise(u * 3, y * 2, 6));
            mix(out, 0x3A2C1E, 0.42 * smooth(1 - y / 0.55) * (0.5 + 0.5 * noise(u * 8, y * 8, 1)));
        });
    }

    /** Lime-washed daub: trowelled unevenly, streaked under the eaves, cracked, splashed at the foot. */
    private static Mat daub(int rgb) {
        return Mat.paint((x, y, z, nx, ny, nz, out) -> {
            double u = along(x, z, nx, nz);
            double n = noise(u * 5, y * 5, 2) * 0.6 + noise(u * 19, y * 19, 4) * 0.4;
            set(out, rgb, 0.88 + 0.17 * n);
            double run = smooth((noise(u * 7, y * 0.7, 9) - 0.56) * 5) * smooth((y - 0.7) * 1.1);
            mix(out, 0x8C7850, 0.26 * run);
            double crack = Math.abs(noise(u * 3.1, y * 3.1, 13) - 0.5);
            if (crack < 0.012 && noise(u * 1.3, y * 1.3, 17) > 0.52) {
                mix(out, 0x5A4A34, 0.55);
            }
            // A patch fallen away here and there, down to the wattle.
            double gone = noise(u * 1.9 + 31, y * 2.3, 21);
            if (gone > 0.80) {
                double row = Math.floor(y / 0.055), rod = Math.sin(u * 44 + (((long) row & 1) == 0 ? 0 : Math.PI));
                set(out, 0x8A6A42, gone < 0.815 ? 0.55 : 0.72 + 0.30 * rod);
            }
            mix(out, 0x6A5636, 0.45 * smooth(1 - (y - 0.2) / 0.42) * (0.4 + 0.6 * noise(u * 9, y * 9, 3)));
        });
    }

    /** Laid stone: every block of its own length and tone, rounded at the edges, the joints sunk, moss at the foot. */
    private static Mat stone(int rgb, double block) {
        double high = block * 0.6;
        return Mat.paint((x, y, z, nx, ny, nz, out) -> {
            boolean top = ny > 0.8;
            double u = top ? x : along(x, z, nx, nz), v = top ? z : y;
            int row = (int) Math.floor(v / high);
            double a = u / block + 0.5 * (row & 1) + 0.3 * hash(row, 1, 5);
            int col = (int) Math.floor(a);
            // The joint between this stone and the next is shifted by a share of its own.
            double l = col + 0.24 * hash(col, row, 3), h = col + 1 + 0.24 * hash(col + 1, row, 3);
            if (a < l) {
                h = l;
                col--;
                l = col + 0.24 * hash(col, row, 3);
            }
            double left = (a - l) * block, right = (h - a) * block, low = v - row * high, up = high - low;
            double rough = 0.010 * noise(u * 24, v * 24, 6);
            double in = Math.min(Math.min(left, right), Math.min(low, up)) - rough;
            if (in < 0.010) {
                set(out, 0x6E675A, 0.80 + 0.25 * noise(u * 30, v * 30, 2));
            } else {
                double tone = 0.78 + 0.36 * hash(col, row, 7), grit = 0.93 + 0.14 * noise(u * 33, v * 33, col);
                double lit = up < 0.045 || left < 0.030 ? 1.13 : low < 0.045 || right < 0.030 ? 0.80 : 1.0;
                set(out, rgb, tone * grit * lit);
                double hue = hash(col, row, 13);
                mix(out, hue < 0.33 ? 0x8A7458 : hue < 0.6 ? 0x74808A : rgb, 0.16);
            }
            double wet = smooth(1 - y / 0.45) * smooth((noise(u * 4, v * 4, 11) - 0.42) * 4);
            mix(out, 0x5A6A36, 0.50 * wet);
            if (noise(u * 6 + 5, v * 6, 19) > 0.82) {
                mix(out, 0xB4B48C, 0.35);
            }
        });
    }

    /** Slates or shingles in rows, each a little askew, some slipped, some patched. */
    private static Mat slates(int rgb, double wide, double high) {
        return Mat.paint((x, y, z, nx, ny, nz, out) -> {
            double u = along(x, z, nx, nz);
            int row = (int) Math.floor(y / high);
            double a = u / wide + 0.5 * (row & 1);
            int col = (int) Math.floor(a);
            double f = a - col, slip = 0.16 * hash(col, row, 5), g = y / high - row - slip;
            double k = 0.80 + 0.34 * hash(col, row, 3);
            if (g < 0) {
                k *= 0.52;
            } else if (g < 0.12) {
                k *= 1.18;
            } else if (g > 0.86) {
                k *= 0.70;
            }
            if (f < 0.06) {
                k *= 0.55;
            }
            set(out, rgb, k * (0.94 + 0.12 * noise(u * 30, y * 12, col)));
            double hue = hash(col, row, 17);
            mix(out, hue < 0.12 ? 0x8A7A62 : hue < 0.24 ? 0x4A5A66 : rgb, 0.45);
            mix(out, 0x6A7440, 0.55 * smooth((noise(u * 3, y * 4, 23) - 0.62) * 5));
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
        s.stand(kind, variant);
    }

    private void stand(Kind kind, int variant) {
        switch (kind) {
            case LONGHOUSE:
                longhouse(variant);
                break;
            case BARN:
                barn(variant);
                break;
            case COTTAGE:
            default:
                cottage(variant);
                break;
        }
    }

    /** What there is of a roof: all of it; burnt to the rafters; or the rafters of a new one, bare yet. */
    private static final int WHOLE = 0, BURNT = 1, RAISED = 2;
    private int bare = WHOLE;

    /**
     * A house between standing and fallen: the same as {@link #house},
     * {@link #styled} or {@link #hall} draw it, without a roof on it.
     *
     * @param kind   null for a trade house, whose trade is then the variant
     * @param raised going up, of new timber, with a scaffold; else burning down
     */
    public static void open(Raster r, Kind kind, int style, int variant, int orientation, boolean raised) {
        Structures s = new Structures(r, yaw(orientation));
        r.ink = 0.55;
        s.bare = raised ? RAISED : BURNT;
        r.scorch = raised ? 0 : 1.35;
        if (kind == null) {
            s.trade(variant);
        } else if (style > 0 && kind != Kind.BARN) {
            s.stand(kind, style, variant);
        } else {
            s.stand(kind, variant);
        }
        r.scorch = 0;
        if (raised) {
            double hx = kind == null || kind == Kind.BARN ? 2.2 : kind == Kind.LONGHOUSE ? 2.45 : 1.55;
            s.site(hx, kind == null || kind == Kind.BARN ? 1.7 : 1.15);
        }
    }

    /** The rafters of a roof with nothing on them; hipped when {@code ridge} is shorter than the eaves. */
    private void rafters(double hx, double hz, double eave, double height, double ridge) {
        boolean burnt = bare == BURNT;
        Mat raw = Mat.of(0xC09A62).as(Mat.Grain.TIMBER);
        // The loft under them: ash and cinders, or fresh boards.
        box(0, eave + 0.10, 0, hx - 0.36, 0.025, hz - 0.36, burnt ? RUBBLE_ASH : planks(0xB08C58, 0.2));
        int n = Math.max(4, (int) Math.round(hx * 2 / 0.46));
        for (int i = 0; i <= n; i++) {
            double x = -hx + 0.06 + (hx * 2 - 0.12) * i / n, top = Math.max(-ridge, Math.min(ridge, x));
            for (int e = -1; e <= 1; e += 2) {
                Mat m = burnt ? charred(0.85, i * 3 + e) : raw.shade(0.90 + 0.2 * hash(i, e + 2, 61));
                double k = burnt && hash(i, e + 5, 63) < 0.34 ? 0.30 + 0.40 * hash(i, e + 7, 65) : 1;
                double y1 = eave + (height - 0.03) * k, x1 = x + (top - x) * k, z1 = e * hz * (1 - k);
                if (burnt && k < 1) {
                    stick(x, eave - 0.04, e * hz, x1, y1, z1, 0.052, m);
                } else {
                    r.capsule(w(x, eave - 0.04, e * hz), w(x1, y1, z1), 0.052, 0.046, m);
                }
                if (!burnt && i % 2 == 0 && k == 1) {
                    // A collar across each other pair.
                    r.capsule(w(x + (top - x) * 0.45, eave + height * 0.45, -hz * 0.55), w(x + (top - x) * 0.45, eave + height * 0.45, hz * 0.55), 0.036, raw);
                }
            }
        }
        if (ridge < hx - 0.1) {
            for (int e = -1; e <= 1; e += 2) {
                for (int i = -1; i <= 1; i++) {
                    r.capsule(w(e * (hx - 0.04), eave - 0.04, i * hz * 0.5), w(e * ridge, eave + height - 0.05, 0), 0.05, 0.045, burnt ? charred(0.9, i + e * 5) : raw);
                }
            }
        }
        Mat beam = burnt ? charred(0.8, 77) : raw.shade(0.92);
        if (!burnt || hash((int) (hx * 10), 3, 67) < 0.5) {
            r.capsule(w(-ridge, eave + height, 0), w(ridge, eave + height, 0), 0.062, beam);
        } else {
            // The ridge has gone in the middle.
            stick(-ridge, eave + height, 0, -ridge * 0.2, eave + height - 0.12, 0.03, 0.062, beam);
            stick(ridge, eave + height, 0, ridge * 0.25, eave + height * 0.55, -0.05, 0.062, beam);
        }
        for (int e = -1; e <= 1; e += 2) {
            box(0, eave + 0.02, e * (hz - 0.30), hx - 0.22, 0.05, 0.05, beam);
            for (int k = 1; k <= 3; k++) {
                double q = k / 4.0, x = hx + (ridge - hx) * q - 0.02, from = burnt ? -x + x * 1.1 * hash(k, e + 3, 69) : -x, to = burnt ? x - x * 0.9 * hash(k, e + 6, 71) : x;
                r.capsule(w(from, eave + height * q + 0.05, e * hz * (1 - q)), w(to, eave + height * q + 0.05, e * hz * (1 - q)), 0.024, burnt ? charred(1, k) : raw.shade(1.08));
            }
        }
        if (burnt) {
            // Rags of the old covering cling along the eaves.
            Mat rag = Mat.of(0x3A3026);
            for (int i = 0; i < 46; i++) {
                double x = (hash(i, 1, 73) - 0.5) * 2 * hx, e = i % 2 == 0 ? 1 : -1, q = 0.22 * hash(i, 2, 73), len = 0.10 + 0.14 * hash(i, 3, 73);
                r.capsule(w(x, eave + height * q + 0.04, e * hz * (1 - q)), w(x + 0.06 * (hash(i, 4, 73) - 0.5), eave + height * q - len, e * (hz * (1 - q) + 0.09)), 0.034, 0.010, i % 5 == 0 ? Mat.of(0x7A6236) : rag);
            }
        }
    }

    /** What stands about where a house is going up: a scaffold before it, squared timber, a trestle, shavings. */
    private void site(double hx, double hz) {
        Mat pole = Mat.of(0xA88450).as(Mat.Grain.TIMBER), fresh = Mat.of(0xCCA870).as(Mat.Grain.TIMBER);
        double z = hz + 0.75, side = hx + 0.55;
        for (int i = 0; i < 3; i++) {
            double x = -hx * 0.95 + i * hx * 0.95;
            r.capsule(w(x, 0, z), w(x + 0.03, 2.65 + 0.25 * hash(i, 1, 81), z), 0.045, 0.036, pole);
            r.capsule(w(x, 1.42, z + 0.05), w(x, 1.46, hz + 0.02), 0.030, pole);
            for (int k = 0; k < 3; k++) {
                r.capsule(w(x - 0.05, 1.37 + k * 0.04, z + 0.045), w(x + 0.05, 1.40 + k * 0.04, z + 0.045), 0.014, ROPE);
            }
        }
        r.capsule(w(-hx * 1.05, 1.38, z - 0.02), w(hx * 0.98, 1.40, z - 0.02), 0.034, pole);
        for (int k = 0; k < 3; k++) {
            box(-hx * 0.02, 1.475, hz + 0.22 + k * 0.18, hx * 0.94, 0.018, 0.080, fresh.shade(0.86 + 0.12 * k));
        }
        r.capsule(w(-hx * 0.92, 0.05, z), w(0, 1.36, z + 0.03), 0.026, pole);
        // Squared beams, laid crosswise to dry.
        for (int k = 0; k < 6; k++) {
            box(side + 0.12 + 0.17 * (k % 3), 0.09 + 0.17 * (k / 3), -0.1 + 0.08 * (k & 1), 0.070, 0.070, 1.05, fresh.shade(0.80 + 0.30 * hash(k, 3, 83)));
        }
        for (int k = 0; k < 14; k++) {
            double a = hash(k, 5, 85) * 6.28, q = 0.25 + 0.55 * hash(k, 7, 85);
            V at = w(side - 0.45 + q * Math.cos(a), 0.02, hz + 0.45 + q * 0.7 * Math.sin(a));
            r.capsule(at, at.add(wd(0.07 * Math.sin(a), 0.015, 0.07 * Math.cos(a))), 0.016, 0.010, Mat.of(0xE0C898));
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
        s.stand(kind, style, variant);
    }

    private void stand(Kind kind, int style, int variant) {
        boolean tall = kind == Kind.LONGHOUSE;
        double hx = tall ? 2.4 : 1.55, hz = 1.15;
        switch (style) {
            case 1:
                stoneHouse(hx, hz, variant, tall);
                break;
            case 2:
                reedHouse(hx, hz, variant);
                break;
            case 3:
            default:
                logHouse(hx, hz, variant);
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
        Mat slate = slates(variant == 0 ? 0x66727E : 0x74707A, 0.20, 0.15);
        roofGable(hx + 0.22, hz + 0.26, wall - 0.05, 1.35, slate, false);
        door(tall ? -0.4 : 0.1, hz);
        window(-0.95, 1.1, hz);
        window(tall ? 1.35 : 0.98, 1.1, hz);
        double cx = variant == 0 ? 0.75 : -0.75;
        box(cx, 2.55, -0.25, 0.24, 0.95, 0.24, st);
        box(cx, 3.5, -0.25, 0.29, 0.05, 0.29, stone(0xB4AEA0, 0.22));
        flue(cx, 3.55, -0.25, 0.16);
        ivy(hx, hz, variant);
        barrel(tall ? 0.45 : -0.42, hz + 0.32);
        bench(tall ? -1.45 : 1.02, hz + 0.26);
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
        // A hurdle for a door, drawn aside; nets and eel traps on the wall.
        for (int i = 0; i < 6; i++) {
            r.capsule(w(0.40 + i * 0.075, lift + 0.10, z + 0.05), w(0.40 + i * 0.075, lift + 1.08, z + 0.05), 0.022, 0.018, POLE);
        }
        for (int i = 0; i < 5; i++) {
            r.capsule(w(0.36, lift + 0.18 + i * 0.20, z + 0.075), w(0.82, lift + 0.20 + i * 0.20, z + 0.075), 0.018, 0.018, ROPE);
        }
        for (int i = 0; i < 2; i++) {
            double tx = -0.66 - 0.34 * i;
            r.capsule(w(tx, lift + 0.42, z + 0.10), w(tx, lift + 0.86, z + 0.10), 0.105, 0.055, POLE.shade(1.25).as(Mat.Grain.WOVEN));
        }
        for (int e = -1; e <= 1; e += 2) {
            r.capsule(w(e * 0.36, lift + 0.05, z + 0.02), w(e * 0.36, lift + 1.14, z + 0.02), 0.045, POLE);
        }
        r.capsule(w(-0.42, lift + 1.14, z + 0.02), w(0.42, lift + 1.14, z + 0.02), 0.045, POLE);
        // The plank up to the door, sheaves of cut reed by it.
        r.box(w(0, 0.24, hz + 0.62), wd(0.3, 0, 0), wd(0, 0.03, 0.02), wd(0, -0.25, 0.5), planks(0x8A6E48, 0.15));
        for (int i = 0; i < 3; i++) {
            double x = (variant == 0 ? 1.0 : -1.4) + i * 0.24;
            r.capsule(w(x, 0, hz + 0.55), w(x * 0.96, 1.25, hz + 0.25), 0.13, 0.07, thatch(0xC8B878, 0));
        }
    }

    /** Round logs crossed at the corners under a roof of living turf. */
    private void logHouse(double hx, double hz, int variant) {
        Mat log = Mat.of(variant == 0 ? 0x7A5434 : 0x6A4A32).as(Mat.Grain.TIMBER), end = Mat.of(0xB48E5C);
        box(0, 0.1, 0, hx + 0.08, 0.1, hz + 0.08, stone(0x7C766A, 0.3));
        box(0, 0.9, 0, hx - 0.03, 0.72, hz - 0.03, Mat.of(0x4E3420));
        for (int i = 0; i < 6; i++) {
            double y = 0.32 + i * 0.23;
            for (int e = -1; e <= 1; e += 2) {
                r.capsule(w(-hx - 0.13, y, e * hz), w(hx + 0.13, y, e * hz), 0.12, log);
                r.capsule(w(e * hx, y + 0.115, -hz - 0.13), w(e * hx, y + 0.115, hz + 0.13), 0.12, log);
                r.sphere(w(e * (hx + 0.14), y, hz), 0.105, end);
                sawn(e * (hx + 0.245), y, hz, 0.075, true);
                // Moss stopped into the chinks.
                for (int k = 0; k < 9; k++) {
                    double mx = -hx + (k + hash(i, k, 5)) * hx * 2 / 9;
                    r.capsule(w(mx, y + 0.115, e * (hz + 0.075)), w(mx + 0.16, y + 0.115, e * (hz + 0.075)), 0.022, 0.014, Mat.of(0x5E6A34));
                }
            }
        }
        Mat turf = Mat.paint((x, y, z, nx, ny, nz, out) -> {
            double n = noise(x * 6, y * 6, z * 6) * 0.6 + noise(x * 19, y * 19, z * 19) * 0.4;
            set(out, n > 0.80 ? 0xC8B850 : variant == 0 ? 0x6E8442 : 0x7A8648, 0.72 + 0.42 * n);
        });
        spars = false;
        roofGable(hx + 0.32, hz + 0.40, 1.62, 1.15, turf, true);
        // Grass standing on it, and what has seeded itself there.
        for (int i = 0; i < (bare == WHOLE ? 110 : 0); i++) {
            double gx = -hx - 0.25 + hash(i, 1, 9) * (hx + 0.25) * 2, q = 0.04 + 0.92 * hash(i, 2, 9), e = hash(i, 3, 9) < 0.72 ? 1 : -1;
            double gy = 1.62 + 1.15 * (1 - q), gz = e * (hz + 0.40) * q, tall = 0.09 + 0.13 * hash(i, 4, 9);
            V foot = w(gx, gy, gz), tip = w(gx + 0.05 * (hash(i, 5, 9) - 0.5), gy + tall, gz + 0.04 * e);
            r.capsule(foot, tip, 0.020, 0.006, Mat.of(i % 3 == 0 ? 0x8E9C50 : i % 3 == 1 ? 0x5E7436 : 0x74883E));
            if (i % 9 == 0) {
                r.sphere(tip, 0.028, Mat.of(i % 2 == 0 ? 0xE8D860 : 0xE8E4DC));
            }
        }
        double z = hz + 0.13;
        quad(V.of(-0.32, 0.2, z), V.of(0.32, 0.2, z), V.of(0.32, 1.36, z), V.of(-0.32, 1.36, z), DOOR);
        doorway(0, 0.2, 1.36, 0.32, z);
        window(-1.0, 1.0, hz + 0.11);
        window(1.0, 1.0, hz + 0.11);
        double cx = variant == 0 ? 0.75 : -0.75;
        box(cx, 2.6, -0.25, 0.21, 0.75, 0.21, stone(0x7C746A, 0.22));
        flue(cx, 3.35, -0.25, 0.13);
        barrel(-0.55, hz + 0.40);
        // Firewood stacked at the end.
        for (int row = 0; row < 3; row++) {
            for (int i = 0; i < 4; i++) {
                r.capsule(w(hx + 0.42, 0.12 + row * 0.2, -0.6 + i * 0.28), w(hx + 0.85, 0.12 + row * 0.2, -0.6 + i * 0.28), 0.1, log);
                r.sphere(w(hx + 0.88, 0.12 + row * 0.2, -0.6 + i * 0.28), 0.088, end);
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
        frame(hx, hz, 0.24, wall, variant & 3);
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
        flue(cx, top + 1.71, -0.25, 0.13);
        // What lies about it, for each of the four a little different.
        switch (variant & 3) {
            case 0:
                barrel(-0.50, hz + 0.34);
                bench(0.98, hz + 0.28);
                herbs(-1.25, 1.62, hz + 0.16);
                break;
            case 1:
                ladder(-1.42, hz);
                woodpile(1.05, hz + 0.26);
                flowers(-0.95, 1.15, hz);
                break;
            case 2:
                flowers(-0.95, 1.15, hz);
                flowers(0.95, 1.15, hz);
                bench(-1.02, hz + 0.28);
                herbs(1.25, 1.62, hz + 0.16);
                break;
            case 3:
            default:
                wheel(1.12, hz + 0.16);
                barrel(-1.20, hz + 0.32);
                barrel(-0.78, hz + 0.40);
                break;
        }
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
        // A rail along the wall pegged to every board, hides and shields hung on it.
        for (int e = -1; e <= 1; e += 2) {
            box(0, 0.24 + wall - 0.24, e * (hz + 0.03), hx, 0.045, 0.03, BEAM);
            box(0, 0.42, e * (hz + 0.03), hx, 0.045, 0.03, BEAM);
        }
        for (int i = 0; i < 4; i++) {
            double sx = i < 2 ? -0.72 - 0.0 * i : 0.72, sy = 1.08;
            if ((i & 1) == 0) {
                r.ellipsoid(w(sx, sy, hz + 0.09), wd(0.17, 0, 0), wd(0, 0.17, 0), wd(0, 0, 0.035), Mat.of(((i >> 1) + variant) % 2 == 0 ? 0x9A4030 : 0x3E5E7A));
                r.ellipsoid(w(sx, sy, hz + 0.12), wd(0.055, 0, 0), wd(0, 0.055, 0), wd(0, 0, 0.03), IRONWORK);
                for (int k = 0; k < 12; k++) {
                    double a = k * Math.PI / 6, b = a + Math.PI / 6;
                    r.capsule(w(sx + 0.17 * Math.cos(a), sy + 0.17 * Math.sin(a), hz + 0.09), w(sx + 0.17 * Math.cos(b), sy + 0.17 * Math.sin(b), hz + 0.09), 0.015, IRONWORK);
                }
            }
        }
        // Raking props against the thrust of the roof.
        for (int i = 0; i < 6; i++) {
            double px = -hx + 0.1 + (i % 3) * (hx - 0.1) + (i % 3 == 1 ? (i < 3 ? 1.95 : 0.6) : 0), e = i < 3 ? 1 : -1;
            r.capsule(w(px, 0, e * (hz + 0.42)), w(px, 0.24 + wall - 0.1, e * (hz + 0.06)), 0.055, 0.045, BEAM);
        }
        if (variant % 2 == 0) {
            woodpile(-2.05, hz + 0.30);
            barrel(0.55, hz + 0.34);
        } else {
            bench(-0.95, hz + 0.28);
            wheel(2.0, hz + 0.18);
        }
        // Crossed gable finials, the longhouse's signature.
        double ridge = top - 0.05 + 1.45;
        for (int e = -1; e <= 1; e += 2) {
            V base = V.of(e * (hx + 0.30), ridge, 0);
            r.capsule(w(base), w(base.add(V.of(e * 0.15, 0.45, 0.25))), 0.05, 0.03, BEAM);
            r.capsule(w(base), w(base.add(V.of(e * 0.15, 0.45, -0.25))), 0.05, 0.03, BEAM);
            for (int f = -1; f <= 1; f += 2) {
                // Carved into a beast's head at the end: a jaw and a crest.
                V tip = base.add(V.of(e * 0.15, 0.45, 0.25 * f));
                r.ellipsoid(w(tip), wd(0.045, 0, 0), wd(0, 0.055, 0.035 * f), wd(0, -0.03 * f, 0.075), BEAM);
                r.capsule(w(tip.add(V.of(0, 0.02, 0.05 * f))), w(tip.add(V.of(0, 0.05, 0.14 * f))), 0.026, 0.010, BEAM);
                r.capsule(w(tip.add(V.of(0, 0.05, -0.02 * f))), w(tip.add(V.of(0, 0.12, -0.05 * f))), 0.020, 0.006, BEAM);
            }
        }
    }

    private void barn(int variant) {
        double hx = 2.2, hz = 1.7, wall = 2.0;
        box(0, 0.10, 0, hx + 0.06, 0.10, hz + 0.06, stone(0x80786C, 0.34));
        box(0, 0.20 + wall / 2, 0, hx, wall / 2, hz, planks(variant % 2 == 0 ? 0x8A4E30 : 0x7A5636, 0.26));
        double top = 0.20 + wall;
        roofGable(hx + 0.25, hz + 0.30, top - 0.05, 1.7, slates(0x6E5844, 0.17, 0.18), false);
        // Big double doors with a cross brace.
        double dz = hz + 0.012;
        quad(V.of(-0.75, 0.2, dz), V.of(0.75, 0.2, dz), V.of(0.75, 1.75, dz), V.of(-0.75, 1.75, dz),
                planks(0x5C3C24, 0.25));
        r.capsule(w(-0.7, 0.3, dz + 0.02), w(0.7, 1.65, dz + 0.02), 0.045, BEAM);
        r.capsule(w(0.7, 0.3, dz + 0.02), w(-0.7, 1.65, dz + 0.02), 0.045, BEAM);
        for (int e = -1; e <= 1; e += 2) {
            // Posts and strap hinges, and a bar across.
            box(e * 0.82, 0.98, hz + 0.04, 0.07, 0.80, 0.05, BEAM);
            for (int k = 0; k < 2; k++) {
                box(e * 0.52, 0.48 + k * 0.95, dz + 0.03, 0.22, 0.028, 0.012, IRONWORK);
                r.sphere(w(e * 0.30, 0.48 + k * 0.95, dz + 0.04), 0.035, IRONWORK);
            }
        }
        box(0, 1.80, hz + 0.05, 0.92, 0.07, 0.06, BEAM);
        box(0, 0.98, dz + 0.05, 0.60, 0.045, 0.03, BEAM);
        for (int e = -1; e <= 1; e += 2) {
            // Framing over the boards.
            box(e * hx * 0.99, 0.20 + wall / 2, hz * 0.99, 0.10, wall / 2, 0.10, BEAM);
            box(e * hx * 0.99, 0.20 + wall / 2, -hz * 0.99, 0.10, wall / 2, 0.10, BEAM);
            r.capsule(w(e * (hx - 0.05), 0.35, hz + 0.03), w(e * 0.95, wall + 0.05, hz + 0.03), 0.05, BEAM);
            box(e * (hx + 0.03), 1.25, 0, 0.03, 0.05, hz, BEAM);
        }
        // The hoist over the loft, its rope and hook.
        r.capsule(w(0, 2.95, hz - 0.2), w(0, 2.95, hz + 0.72), 0.055, BEAM);
        r.sphere(w(0, 2.86, hz + 0.62), 0.07, IRONWORK);
        r.capsule(w(0, 2.80, hz + 0.62), w(0, 1.95, hz + 0.62), 0.014, ROPE);
        r.capsule(w(0, 1.95, hz + 0.62), w(0.05, 1.86, hz + 0.62), 0.022, 0.012, IRONWORK);
        // Hay spilt before the doors, a fork in it, a wheel leaned on the wall.
        for (int i = 0; i < 46; i++) {
            double a = i * 2.399, d = 0.42 * Math.sqrt((i + 0.5) / 46), px = -1.35 + Math.cos(a) * d * 1.2, pz = hz + 0.45 + Math.sin(a) * d * 0.8;
            double up = 0.30 * (1 - d / 0.46);
            r.capsule(w(px - 0.10 * Math.cos(a * 1.9), up + 0.02, pz - 0.10 * Math.sin(a * 1.9)), w(px + 0.10 * Math.cos(a * 1.9), up + 0.06, pz + 0.10 * Math.sin(a * 1.9)),
                    0.030, 0.018, Mat.of(i % 3 == 0 ? 0xE4C874 : i % 3 == 1 ? 0xCFAE58 : 0xB8963E));
        }
        r.capsule(w(-1.30, 0.20, hz + 0.45), w(-1.12, 1.25, hz + 0.10), 0.022, POLE);
        wheel(1.45, hz + 0.16);
        // Hay showing through the loft door.
        quad(V.of(-0.4, 2.05, dz), V.of(0.4, 2.05, dz), V.of(0.4, 2.7, dz), V.of(-0.4, 2.7, dz),
                thatch(0xD0B060, 0));
    }

    /** A squared timber let into a wall, from a to b, {@code face} the way the wall looks. */
    private void beam(V a, V b, double wide, V face) {
        V d = b.sub(a), n = d.norm(), side = n.cross(face).norm();
        V c = a.lerp(b, 0.5);
        r.box(w(c), w(d.mul(0.5)), w(side.mul(wide)), w(face.mul(0.030)), BEAM);
    }

    /**
     * Timber frame laid over daub: sills, plates, posts, a rail, and the
     * braces set in one of four patterns, pegged where they meet.
     */
    private void frame(double hx, double hz, double base, double wall, int pattern) {
        double t = 0.060, top = base + wall;
        for (int f = 0; f < 4; f++) {
            boolean alongX = f < 2;
            double sign = f % 2 == 0 ? 1 : -1, half = alongX ? hx : hz, off = (alongX ? hz : hx) + 0.012;
            V face = alongX ? V.of(0, 0, sign) : V.of(sign, 0, 0);
            double mid = alongX ? 0.44 : 0.0;
            double[] posts = alongX ? new double[]{-half + 0.03, -mid, mid, half - 0.03} : new double[]{-half + 0.03, 0.52, half - 0.03};
            for (double u : posts) {
                beam(on(alongX, u, base, sign * off), on(alongX, u, top, sign * off), t, face);
            }
            for (double y : new double[]{base + 0.05, top - 0.08}) {
                beam(on(alongX, -half, y, sign * off), on(alongX, half, y, sign * off), t, face);
            }
            // The panels beside the door on the long sides, the whole of the short ones.
            for (int e = -1; e <= 1; e += 2) {
                double near = alongX ? mid * e : e < 0 ? 0.52 : 0.52, far = (half - 0.03) * e;
                double lo = base + 0.10, hi = top - 0.13, low = base + 0.52;
                if (alongX || e < 0) {
                    beam(on(alongX, near, low, sign * off), on(alongX, far, low, sign * off), t * 0.8, face);
                }
                switch (pattern) {
                    case 0:
                        beam(on(alongX, far, lo, sign * off), on(alongX, near + (far - near) * 0.35, low, sign * off), t * 0.7, face);
                        beam(on(alongX, far, hi, sign * off), on(alongX, far * 0.80 + near * 0.20, hi - 0.42, sign * off), t * 0.7, face);
                        break;
                    case 1:
                        beam(on(alongX, far, lo, sign * off), on(alongX, near, low, sign * off), t * 0.65, face);
                        beam(on(alongX, near, lo, sign * off), on(alongX, far, low, sign * off), t * 0.65, face);
                        break;
                    case 2:
                        for (int k = 1; k < 5; k++) {
                            double u = near + (far - near) * k / 5;
                            beam(on(alongX, u, lo, sign * off), on(alongX, u, low, sign * off), t * 0.55, face);
                        }
                        break;
                    default:
                        for (int k = 0; k < 3; k++) {
                            double u = near + (far - near) * (k + 0.2) / 3, v = near + (far - near) * (k + 0.9) / 3;
                            beam(on(alongX, u, low, sign * off), on(alongX, v, lo, sign * off), t * 0.55, face);
                        }
                        break;
                }
                for (double y : new double[]{base + 0.05, low, top - 0.08}) {
                    r.sphere(w(on(alongX, far - 0.02 * e, y, sign * (off + 0.032))), 0.017, PEG);
                    r.sphere(w(on(alongX, near, y, sign * (off + 0.032))), 0.017, PEG);
                }
            }
        }
    }

    private static V on(boolean alongX, double u, double y, double off) {
        return alongX ? V.of(u, y, off) : V.of(off, y, u);
    }

    /** Stages of a door on its way open, and of shutters on their way to. */
    public static final int AJAR = 3, SHUT = 2, ICE = AJAR + SHUT, FITTINGS = ICE + 1;
    /** How far the front door is open and the shutters closed, 0..1. */
    private double ajar, shut;
    /** Whether icicles hang from its eaves. */
    private boolean iced;
    /** Of what the picture is wanted: 1 the door, 2 the shutters, 3 the eaves, 0 all of it. */
    private int about;

    /**
     * A house as it stands but for its front door or its shutters; what
     * differs from the plain one is all that is kept of the picture.
     *
     * @param kind    null for a trade house, whose trade is then the variant
     * @param fitting a stage of the door, or after those one of the shutters, or ICE; -1 the plain
     *                house about its door, -2 about its windows, -3 all of it, -4 about its eaves
     */
    public static void fitted(Raster r, Kind kind, int style, int variant, int orientation, int fitting) {
        Structures s = new Structures(r, yaw(orientation));
        r.ink = 0.55;
        s.ajar = fitting < 0 || fitting >= AJAR ? 0 : (fitting + 1.0) / AJAR;
        s.shut = fitting < AJAR || fitting >= ICE ? 0 : (fitting - AJAR + 1.0) / SHUT;
        s.iced = fitting == ICE;
        s.about = fitting == -3 ? 0 : fitting == -4 || fitting == ICE ? 3 : fitting == -2 || fitting >= AJAR ? 2 : 1;
        if (kind == null) {
            s.trade(variant);
        } else if (style > 0 && kind != Kind.BARN) {
            s.stand(kind, style, variant);
        } else {
            s.stand(kind, variant);
        }
    }

    /** Whether anything of a stage can be seen on a house turned that way. */
    public static boolean fittingSeen(int orientation, int fitting) {
        if (fitting == ICE) {
            return true;
        }
        double front = View.facing(orientation).dot(View.TOWARD);
        return front > (fitting < AJAR ? -0.1 : 0.1);
    }

    private static final Mat ICICLE = Mat.of(0xD2E4F0).shine(0.9), ICICLE_DEEP = Mat.of(0xA9C6DA).shine(0.9);

    /** Icicles along an eave from a to b, in clusters as the melt runs down the thatch; {@code out} away from the wall. */
    private void icicles(V a, V b, V out, int salt) {
        if (about == 3) {
            r.want(w(a), 0.42);
            r.want(w(b), 0.42);
        }
        if (!iced) {
            return;
        }
        double far = b.sub(a).len();
        int n = (int) (far / 0.075);
        for (int i = 1; i < n; i++) {
            double at = (i + 0.7 * (hash(i, salt, 811) - 0.5)) / n;
            double cluster = 0.5 + 0.5 * Math.sin(at * far * 3.1 + salt * 2.3) * Math.cos(at * far * 1.3 + salt);
            double h = hash(i, salt, 812);
            if (h > 0.30 + 0.62 * cluster) {
                continue;
            }
            double len = 0.05 + (0.10 + 0.22 * cluster) * hash(i, salt, 813), thick = 0.011 + 0.045 * len;
            V top = a.lerp(b, at).add(out, 0.02 + 0.03 * hash(i, salt, 814));
            r.capsule(w(top), w(top.add(V.UP, -len * 0.55)), thick, thick * 0.62, hash(i, salt, 815) < 0.6 ? ICICLE : ICICLE_DEEP);
            r.capsule(w(top.add(V.UP, -len * 0.55)), w(top.add(V.UP, -len)), thick * 0.62, 0.004, ICICLE);
        }
    }

    /** Stages of a snowman: a ball, two, and all of him; before those a ball being rolled, small to large. */
    public static final int SNOW_BALLS = 4, SNOWMAN = SNOW_BALLS + 3, SNOW_LOOKS = 2;
    private static final Mat PACKED = Mat.of(0xEDF2F8), PACKED_LOW = Mat.of(0xD3DEEA);

    /** The radius of a ball that is being rolled. */
    public static double snowball(int stage) {
        return stage == 0 ? 0.055 : 0.10 + 0.085 * stage;
    }

    /** A lump of snow, rolled and patted, not quite round. */
    private static void lump(Raster r, V c, double rad, int salt) {
        r.sphere(c, rad, PACKED);
        for (int i = 0; i < 22; i++) {
            double y = 1 - 2 * (i + 0.5) / 22, a = i * 2.39996 + salt, q = Math.sqrt(1 - y * y);
            V d = V.of(Math.cos(a) * q, y, Math.sin(a) * q);
            r.sphere(c.add(d, rad * (0.80 + 0.05 * hash(i, salt, 821))), rad * 0.26, hash(i, salt, 822) < 0.7 ? PACKED : PACKED_LOW);
        }
    }

    /** What is set out for a feast: a laid table with its benches, four ways round; the harvest crown; a garland with lanterns. */
    public static final int FEAST_CROWN = 4, FEAST_GARLAND = 5, FEAST_THINGS = 6;

    public static void feast(Raster r, int thing) {
        r.ink = 0.55;
        if (thing == FEAST_CROWN) {
            crown(r);
            return;
        }
        if (thing == FEAST_GARLAND) {
            garland(r);
            return;
        }
        Structures s = new Structures(r, yaw(thing));
        Mat board = planks(0x94683A, 0.18), leg = Mat.of(0x6A4626).as(Mat.Grain.TIMBER), linen = Mat.of(0xE8DFC8).as(Mat.Grain.CLOTH);
        for (int e = -1; e <= 1; e += 2) {
            for (int k = -1; k <= 1; k += 2) {
                r.capsule(s.w(e * 0.82, 0, k * 0.30), s.w(e * 0.78, 0.70, -k * 0.16), 0.032, 0.030, leg);
                r.capsule(s.w(e * 0.80, 0, k * 0.84), s.w(e * 0.80, 0.38, k * 0.80), 0.034, 0.030, leg);
            }
            s.box(0, 0.40, e * 0.82, 1.02, 0.026, 0.13, board);
        }
        s.box(0, 0.73, 0, 1.12, 0.030, 0.40, board);
        // A runner of linen along it, hanging over the ends.
        s.box(0, 0.764, 0, 1.125, 0.006, 0.23, linen);
        for (int e = -1; e <= 1; e += 2) {
            s.box(e * 1.130, 0.62, 0, 0.007, 0.145, 0.23, linen.shade(0.92));
            s.box(e * 1.139, 0.53, 0, 0.004, 0.018, 0.23, Mat.of(0xA8402E));
        }
        double y = 0.775;
        Mat bread = Mat.of(0xB9793A), crust = Mat.of(0xD8A45C), cheese = Mat.of(0xE8C454), meat = Mat.of(0x8E4A26), pot = Mat.of(0x9C5A38), wood = Mat.of(0xB08A58).as(Mat.Grain.TIMBER);
        for (int i = 0; i < 3; i++) {
            double x = -0.92 + 0.17 * i, z = 0.10 * ((i & 1) * 2 - 1);
            r.ellipsoid(s.w(x, y + 0.055, z), s.wd(0.105, 0, 0.03), s.wd(0, 0.062, 0), s.wd(-0.02, 0, 0.075), bread);
            r.ellipsoid(s.w(x, y + 0.088, z), s.wd(0.070, 0, 0.02), s.wd(0, 0.034, 0), s.wd(-0.01, 0, 0.020), crust);
        }
        s.turnedRing(-0.40, 0.02, y, 0.115, y + 0.085, 0.112, cheese);
        r.ellipsoid(s.w(-0.40, y + 0.086, 0.02), s.wd(0.112, 0, 0), s.wd(0, 0.008, 0), s.wd(0, 0, 0.112), cheese.shade(1.08));
        // A roast on its platter, apples round it.
        r.ellipsoid(s.w(0.06, y + 0.012, 0), s.wd(0.25, 0, 0), s.wd(0, 0.016, 0), s.wd(0, 0, 0.17), wood);
        r.ellipsoid(s.w(0.05, y + 0.095, 0), s.wd(0.16, 0, 0), s.wd(0, 0.085, 0), s.wd(0, 0, 0.105), meat);
        r.capsule(s.w(0.17, y + 0.09, 0.05), s.w(0.27, y + 0.13, 0.08), 0.030, 0.016, meat.shade(1.15));
        r.capsule(s.w(0.17, y + 0.09, -0.05), s.w(0.27, y + 0.13, -0.08), 0.030, 0.016, meat.shade(1.15));
        for (int i = 0; i < 7; i++) {
            double a = i * 0.9;
            r.sphere(s.w(0.06 + Math.cos(a) * 0.205, y + 0.040, Math.sin(a) * 0.135), 0.030, i % 3 == 0 ? Mat.of(0x9DAE3E) : Mat.of(0xB8342A));
        }
        // Two jugs, and mugs and bowls down both sides.
        for (int i = 0; i < 2; i++) {
            double x = 0.50 + 0.30 * i, z = i == 0 ? 0.03 : -0.06;
            r.ellipsoid(s.w(x, y + 0.095, z), s.wd(0.078, 0, 0), s.wd(0, 0.100, 0), s.wd(0, 0, 0.078), i == 0 ? pot : pot.shade(0.82));
            r.capsule(s.w(x, y + 0.17, z), s.w(x, y + 0.235, z), 0.042, 0.050, i == 0 ? pot : pot.shade(0.82));
            r.capsule(s.w(x + 0.05, y + 0.21, z), s.w(x + 0.10, y + 0.14, z), 0.012, 0.012, pot.shade(0.9));
            r.capsule(s.w(x + 0.10, y + 0.14, z), s.w(x + 0.07, y + 0.07, z), 0.012, 0.012, pot.shade(0.9));
        }
        for (int i = 0; i < 8; i++) {
            double x = -0.90 + 0.52 * (i >> 1) + 0.07 * (i & 1), z = (i & 1) == 0 ? 0.30 : -0.30;
            r.ellipsoid(s.w(x, y + 0.012, z), s.wd(0.070, 0, 0), s.wd(0, 0.026, 0), s.wd(0, 0, 0.070), wood);
            r.capsule(s.w(x + 0.14, y, z), s.w(x + 0.14, y + 0.075, z), 0.031, 0.033, wood.shade(0.8));
        }
        s.cask(1.42, 0, -0.35, 0.20, 0.52, Mat.of(0xA87C4C));
    }

    /** A ring of a plain colour between two heights, round at the edge. */
    private void turnedRing(double x, double z, double y0, double r0, double y1, double r1, Mat m) {
        for (int i = 0; i < 18; i++) {
            turned(x, z, y0, r0, y1, r1, i * 2 * Math.PI / 18, (i + 1) * 2 * Math.PI / 18, m);
        }
    }

    /** The harvest crown: hoops bound with ears of corn and poppies, on a tall pole with ribbons. */
    private static void crown(Raster r) {
        Mat pole = Mat.of(0x7A5530).as(Mat.Grain.TIMBER), ear = Mat.of(0xDDB24A), husk = Mat.of(0xB98C30), poppy = Mat.of(0xC8342A), corn = Mat.of(0x4668B8);
        r.capsule(V.of(0, 0, 0), V.of(0, 2.55, 0), 0.045, 0.034, pole);
        int n = 30;
        for (int i = 0; i < n; i++) {
            double a = i * 2 * Math.PI / n;
            V c = V.of(Math.cos(a) * 0.40, 2.02, Math.sin(a) * 0.40), t = V.of(-Math.sin(a), 0.25 * ((i & 1) * 2 - 1), Math.cos(a)).norm();
            r.capsule(c.add(t, -0.075), c.add(t, 0.075), 0.046, 0.026, (i & 1) == 0 ? ear : husk);
            r.capsule(c, c.add(V.of(Math.cos(a) * 0.09, 0.03 * ((i % 3) - 1), Math.sin(a) * 0.09)), 0.022, 0.010, ear);
            if (i % 5 == 0) {
                r.sphere(c.add(V.of(Math.cos(a) * 0.05, 0.03, Math.sin(a) * 0.05)), 0.038, i % 10 == 0 ? poppy : corn);
            }
        }
        // Four bows from the hoop up to the top of the pole.
        for (int k = 0; k < 4; k++) {
            double a = k * Math.PI / 2 + 0.4;
            V last = null;
            for (int i = 0; i <= 9; i++) {
                double u = i / 9.0, q = 0.40 * Math.cos(u * Math.PI / 2);
                V p = V.of(Math.cos(a) * q, 2.02 + 0.50 * Math.sin(u * Math.PI / 2), Math.sin(a) * q);
                if (last != null) {
                    r.capsule(last, p, 0.040, i % 2 == 0 ? ear : husk);
                }
                last = p;
            }
        }
        r.sphere(V.of(0, 2.58, 0), 0.070, poppy);
        int[] dyes = {0xC8342A, 0xE6D9B8, 0x3E6A92, 0xD8A030};
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4 + 0.2;
            Mat m = Mat.of(dyes[k & 3]).as(Mat.Grain.CLOTH);
            V last = V.of(Math.cos(a) * 0.38, 1.97, Math.sin(a) * 0.38);
            for (int i = 1; i <= 6; i++) {
                V p = V.of(Math.cos(a) * (0.38 + 0.03 * Math.sin(i * 1.4 + k)), 1.97 - 0.125 * i, Math.sin(a) * (0.38 + 0.03 * Math.sin(i * 1.4 + k)));
                r.capsule(last, p, 0.020, m);
                last = p;
            }
        }
        for (int i = 0; i < 6; i++) {
            double a = i * Math.PI / 3;
            r.capsule(V.of(Math.cos(a) * 0.17, 0, Math.sin(a) * 0.17), V.of(0, 0.46, 0), 0.055, 0.030, husk);
            r.capsule(V.of(0, 0.44, 0), V.of(Math.cos(a) * 0.14, 0.72, Math.sin(a) * 0.14), 0.035, 0.042, ear);
        }
    }

    /** Two poles, a rope of green between them, pennants and paper lanterns. */
    private static void garland(Raster r) {
        V along = V.of(View.RIGHT.x, 0, View.RIGHT.z).norm(), out = View.facing(0);
        Mat pole = Mat.of(0x7A5530).as(Mat.Grain.TIMBER), leaf = Mat.of(0x4E7030);
        int[] dyes = {0xB8342A, 0xE0B040, 0x3E6A92, 0xE8DFC8};
        for (int e = -1; e <= 1; e += 2) {
            r.capsule(along.mul(1.55 * e), along.mul(1.55 * e).add(V.UP, 2.05), 0.042, 0.034, pole);
            r.sphere(along.mul(1.55 * e).add(V.UP, 2.09), 0.055, Mat.of(0xD8A030));
        }
        V last = null;
        for (int i = 0; i <= 32; i++) {
            double u = i / 32.0;
            V p = along.mul(1.55 * (2 * u - 1)).add(V.UP, 1.98 - 0.42 * 4 * u * (1 - u));
            if (last != null) {
                r.capsule(last, p, 0.024, leaf.shade(0.85 + 0.3 * hash(i, 3, 901)));
                r.capsule(p, p.add(V.UP, -0.05).add(along, 0.04 * (hash(i, 5, 902) - 0.5)), 0.018, 0.006, leaf);
            }
            if (i % 4 == 2) {
                Mat m = Mat.of(dyes[i / 4 & 3]).as(Mat.Grain.CLOTH);
                r.triangle(p.add(along, -0.075), p.add(along, 0.075), p.add(V.UP, -0.23), out, out, out, m);
            }
            if (i == 8 || i == 16 || i == 24) {
                V c = p.add(V.UP, -0.19);
                r.capsule(p, c.add(V.UP, 0.10), 0.006, 0.006, pole);
                r.ellipsoid(c, along.mul(0.088), V.of(0, 0.110, 0), out.mul(0.088), Mat.glow(0xF0B450));
                r.capsule(c.add(V.UP, 0.10), c.add(V.UP, 0.115), 0.040, 0.034, pole);
            }
            last = p;
        }
    }

    /** Something made of snow by the children: a ball below SNOW_BALLS, or how far their snowman has got. */
    public static void snowman(Raster r, int stage, int look) {
        r.ink = 0.45;
        if (stage < SNOW_BALLS) {
            double rad = snowball(stage);
            if (stage == 0) {
                r.sphere(V.of(0, rad, 0), rad, PACKED);
            } else {
                lump(r, V.of(0, rad * 0.94, 0), rad, stage);
            }
            return;
        }
        V out = V.of(View.TOWARD.x, 0, View.TOWARD.z).norm(), side = V.of(View.RIGHT.x, 0, View.RIGHT.z).norm();
        if (look == 1) {
            out = out.add(side, 0.5).norm();
            side = V.UP.cross(out).norm();
        }
        int parts = stage - SNOW_BALLS + 1;
        // Snow heaped about his foot.
        for (int i = 0; i < 9; i++) {
            double a = i * 0.7;
            r.ellipsoid(V.of(Math.cos(a) * 0.33, 0.02, Math.sin(a) * 0.33), V.of(0.14, 0, 0), V.of(0, 0.055, 0), V.of(0, 0, 0.14), PACKED_LOW);
        }
        lump(r, V.of(0, 0.31, 0), 0.355, 31 + look);
        if (parts > 1) {
            lump(r, V.of(0, 0.79, 0), 0.265, 33 + look);
        }
        if (parts < 3) {
            return;
        }
        V head = V.of(0, 1.16, 0);
        lump(r, head, 0.185, 35 + look);
        Mat coal = Mat.of(0x17140F), stick = Mat.of(0x5A4028).as(Mat.Grain.TIMBER);
        for (int e = -1; e <= 1; e += 2) {
            r.sphere(head.add(out, 0.170).add(side, 0.068 * e).add(V.UP, 0.050), 0.024, coal);
            V arm = V.of(0, 0.88, 0).add(side, 0.22 * e), hand = arm.add(side, 0.36 * e).add(V.UP, e > 0 ? 0.26 : 0.06).add(out, 0.08);
            r.capsule(arm, hand, 0.022, 0.014, stick);
            r.capsule(arm.lerp(hand, 0.72), hand.add(V.UP, 0.10).add(side, -0.03 * e), 0.011, 0.007, stick);
            r.capsule(arm.lerp(hand, 0.80), hand.add(side, 0.08 * e).add(V.UP, -0.03), 0.011, 0.007, stick);
        }
        r.capsule(head.add(out, 0.17), head.add(out, 0.36).add(V.UP, -0.01), 0.032, 0.007, Mat.of(0xD8702A));
        for (int i = -2; i <= 2; i++) {
            r.sphere(head.add(out, 0.176 - 0.006 * i * i).add(side, 0.034 * i).add(V.UP, -0.075 + 0.008 * i * i), 0.012, coal);
        }
        for (int i = 0; i < 3; i++) {
            r.sphere(V.of(0, 0.93 - 0.12 * i, 0).add(out, 0.235 + 0.028 * i), 0.024, coal);
        }
        if (look == 0) {
            // A bucket on his head, somewhat aside.
            V b = head.add(V.UP, 0.14), t = head.add(V.UP, 0.38).add(side, 0.05);
            Mat wood = Mat.of(0x8A6238).as(Mat.Grain.TIMBER);
            r.capsule(b, t, 0.150, 0.120, wood);
            r.capsule(b.lerp(t, 0.25).add(side, -0.002), b.lerp(t, 0.33), 0.156, 0.150, Mat.of(0x57534E));
        } else {
            // An old straw hat.
            Mat straw = Mat.of(0xC9A24E).as(Mat.Grain.WOVEN);
            r.ellipsoid(head.add(V.UP, 0.15), side.mul(0.29), V.of(0, 0.022, 0), out.mul(0.29), straw);
            r.ellipsoid(head.add(V.UP, 0.20), side.mul(0.155), V.of(0, 0.125, 0), out.mul(0.155), straw.shade(0.92));
        }
        // A rag of wool round his neck, an end of it hanging.
        Mat wool = Mat.of(look == 0 ? 0xA83C30 : 0x3E6A92).as(Mat.Grain.CLOTH);
        V last = null;
        for (int i = 0; i <= 14; i++) {
            double a = i * 2 * Math.PI / 14;
            V p = V.of(0, 1.005, 0).add(side, Math.cos(a) * 0.185).add(out, Math.sin(a) * 0.185);
            if (last != null) {
                r.capsule(last, p, 0.042, wool);
            }
            last = p;
        }
        V knot = V.of(0, 0.99, 0).add(side, 0.10).add(out, 0.17);
        r.capsule(knot, knot.add(V.UP, -0.27).add(out, 0.06), 0.040, 0.046, wool.shade(0.92));
    }

    /** What is behind an open door: a floor of trodden earth going back into the dark. */
    private static final Mat WITHIN = Mat.of(0x15100D), FLOOR = Mat.of(0x3A2C20);

    /** The leaf swung out on its hinges, and the dark of the room behind it. */
    private void leaf(double x, double low, double high, double half, double z) {
        double a = Math.toRadians(112 * ajar), wide = half - 0.012, mid = (low + high) / 2, tall = (high - low) / 2;
        quad(V.of(x - half, low, z + 0.006), V.of(x + half, low, z + 0.006), V.of(x + half, high, z + 0.006), V.of(x - half, high, z + 0.006), WITHIN);
        quad(V.of(x - half, low, z + 0.009), V.of(x + half, low, z + 0.009), V.of(x + half * 0.62, low + 0.17, z + 0.009), V.of(x - half * 0.62, low + 0.17, z + 0.009), FLOOR);
        // Along the leaf from its hinge, and out of its outer face.
        V d = V.of(Math.cos(a), 0, Math.sin(a)), n = V.of(-Math.sin(a), 0, Math.cos(a)), hinge = V.of(x - half + 0.01, mid, z + 0.030);
        V c = hinge.add(d, wide);
        r.box(w(c), wd(d.x * wide, 0, d.z * wide), wd(0, tall - 0.012, 0), wd(n.x * 0.022, 0, n.z * 0.022), planks(0x6E4A2C, 0.13));
        for (int e = -1; e <= 1; e += 2) {
            for (int k = 0; k < 2; k++) {
                V at = hinge.add(d, wide * 0.72).add(V.of(0, (high - low) * (0.20 + 0.58 * k) - tall, 0)).add(n, 0.026 * e);
                r.box(w(at), wd(d.x * wide * 0.66, 0, d.z * wide * 0.66), wd(0, 0.022, 0), wd(n.x * 0.008, 0, n.z * 0.008), e > 0 ? IRONWORK : BEAM);
            }
            r.sphere(w(hinge.add(d, wide * 1.62).add(n, 0.040 * e)), 0.024, GOLD);
        }
    }

    /** Jambs, a lintel, straps, a ring to pull it by, and a worn step. */
    private void doorway(double x, double low, double high, double half, double z) {
        r.sill = w(x, 0, z);
        r.sillOut = wd(0, 0, 1);
        if (about == 1) {
            for (int k = 0; k < 4; k++) {
                r.want(w(x + ((k & 1) == 0 ? -half : half), (k & 2) == 0 ? low : high, z), 0.75);
            }
        }
        for (int e = -1; e <= 1; e += 2) {
            box(x + e * (half + 0.045), (low + high) / 2, z + 0.02, 0.050, (high - low) / 2, 0.045, BEAM);
        }
        box(x, high + 0.045, z + 0.03, half + 0.13, 0.055, 0.055, BEAM);
        if (low < 0.4) {
            box(x, low * 0.36, z + 0.20, half + 0.10, low * 0.36, 0.17, stone(0x9A9284, 0.5));
        }
        if (ajar > 0) {
            leaf(x, low, high, half, z);
            return;
        }
        for (int k = 0; k < 2; k++) {
            double y = low + (high - low) * (0.20 + 0.58 * k);
            box(x - half * 0.32, y, z + 0.015, half * 0.62, 0.022, 0.010, IRONWORK);
            r.sphere(w(x + half * 0.28, y, z + 0.022), 0.030, IRONWORK);
            for (int i = 0; i < 3; i++) {
                r.sphere(w(x - half * 0.80 + i * half * 0.40, y, z + 0.028), 0.012, LEAD);
            }
        }
        double hy = low + (high - low) * 0.50;
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4, b = a + Math.PI / 4;
            r.capsule(w(x + half * 0.62 + 0.038 * Math.cos(a), hy + 0.038 * Math.sin(a), z + 0.035), w(x + half * 0.62 + 0.038 * Math.cos(b), hy + 0.038 * Math.sin(b), z + 0.035), 0.009, GOLD);
        }
    }

    private void door(double x, double hz) {
        double z = hz + 0.015;
        quad(V.of(x - 0.32, 0.24, z), V.of(x + 0.32, 0.24, z), V.of(x + 0.32, 1.35, z),
                V.of(x - 0.32, 1.35, z), planks(0x6E4A2C, 0.13));
        doorway(x, 0.24, 1.35, 0.32, z);
    }

    private void window(double x, double y, double hz) {
        double z = hz + 0.015;
        if (about == 2) {
            r.want(w(x - 0.40, y, z), 0.45);
            r.want(w(x + 0.40, y, z), 0.45);
        }
        quad(V.of(x - 0.22, y - 0.2, z), V.of(x + 0.22, y - 0.2, z), V.of(x + 0.22, y + 0.2, z),
                V.of(x - 0.22, y + 0.2, z), GLASS);
        r.pane(w(x - 0.20, y - 0.18, z), w(x + 0.20, y - 0.18, z), w(x + 0.20, y + 0.18, z),
                w(x - 0.20, y + 0.18, z), wd(0, 0, 1));
        // Small panes set in lead, in a frame with a mullion, a sill to it that throws off the rain.
        for (int k = -2; k <= 2; k++) {
            r.capsule(w(x + 0.085 * k - 0.05, y - 0.19, z + 0.008), w(x + 0.085 * k + 0.05, y + 0.19, z + 0.008), 0.007, LEAD);
            r.capsule(w(x + 0.085 * k + 0.05, y - 0.19, z + 0.008), w(x + 0.085 * k - 0.05, y + 0.19, z + 0.008), 0.007, LEAD);
        }
        box(x, y, z + 0.02, 0.018, 0.20, 0.018, BEAM);
        for (int e = -1; e <= 1; e += 2) {
            box(x + e * 0.225, y, z + 0.022, 0.028, 0.225, 0.026, BEAM);
            // A shutter folded back: three boards on two battens, with a heart cut in it.
            if (shut > 0) {
                shutter(x + e * 0.255, y, z + 0.034, e);
                continue;
            }
            double sx = x + e * 0.35;
            quad(V.of(sx - 0.095, y - 0.22, z + 0.030), V.of(sx + 0.095, y - 0.22, z + 0.030), V.of(sx + 0.095, y + 0.22, z + 0.030), V.of(sx - 0.095, y + 0.22, z + 0.030), SHUTTER);
            for (int k = -1; k <= 1; k += 2) {
                box(sx, y + 0.13 * k, z + 0.040, 0.095, 0.022, 0.010, SHUTTER.shade(0.74));
                r.capsule(w(sx + 0.032 * k, y - 0.21, z + 0.031), w(sx + 0.032 * k, y + 0.21, z + 0.031), 0.005, PEG);
            }
            r.sphere(w(sx, y + 0.02, z + 0.032), 0.020, PEG);
        }
        box(x, y - 0.235, z + 0.045, 0.27, 0.025, 0.055, BEAM);
        box(x, y + 0.235, z + 0.030, 0.26, 0.030, 0.035, BEAM);
    }

    /** A shutter on its way over the glass, hung at {@code hinge}. */
    private void shutter(double hinge, double y, double z, int e) {
        double a = Math.toRadians(180 * (1 - shut)), wide = 0.124;
        V d = V.of(-e * Math.cos(a), 0, Math.sin(a)), n = V.of(Math.sin(a) * e, 0, Math.cos(a));
        V c = V.of(hinge, y, z).add(d, wide);
        r.box(w(c), wd(d.x * wide, 0, d.z * wide), wd(0, 0.215, 0), wd(n.x * 0.011, 0, n.z * 0.011), SHUTTER);
        for (int face = -1; face <= 1; face += 2) {
            for (int k = -1; k <= 1; k += 2) {
                r.box(w(c.add(n, 0.014 * face).add(V.of(0, 0.13 * k, 0))), wd(d.x * wide * 0.92, 0, d.z * wide * 0.92), wd(0, 0.022, 0), wd(n.x * 0.007, 0, n.z * 0.007), SHUTTER.shade(0.74));
                V at = c.add(d, 0.040 * k).add(n, 0.012 * face);
                r.capsule(w(at.add(V.of(0, -0.205, 0))), w(at.add(V.of(0, 0.205, 0))), 0.005, PEG);
            }
            r.sphere(w(c.add(n, 0.010 * face).add(V.of(0, 0.02, 0))), 0.020, PEG);
        }
    }

    /** Pictures of a washing line in one round of the wind, how many things hang on it at most, and the ways it runs. */
    public static final int WASH_FRAMES = 8, WASH_CLOTHS = 4, WASH_WAYS = 4;
    /** Half its length. */
    public static final double WASH_HALF = 1.15;

    /** Washing out to dry between two posts: a sheet, a shirt, hose, a towel, as many of them as have been hung. */
    public static void washing(Raster r, int way, int cloths, int frame) {
        r.ink = 0.6;
        V along = View.facing(way), side = V.UP.cross(along).norm();
        double phase = frame * 2 * Math.PI / WASH_FRAMES, blown = side.dot(View.RIGHT) >= 0 ? 1 : -1;
        for (int e = -1; e <= 1; e += 2) {
            V foot = along.mul(e * WASH_HALF), top = foot.add(V.UP, 1.72).add(along, e * 0.05);
            r.capsule(foot, top, 0.040, 0.030, POLE);
            r.capsule(top.add(side, -0.13), top.add(side, 0.13), 0.024, 0.024, POLE);
            r.capsule(top.add(V.UP, -0.08), foot.add(along, e * 0.42), 0.012, 0.012, ROPE);
            r.capsule(foot.add(along, e * 0.42).add(V.UP, -0.02), foot.add(along, e * 0.44).add(V.UP, 0.10), 0.020, 0.016, POLE);
        }
        V last = null;
        for (int i = 0; i <= 14; i++) {
            V at = line(along, i / 14.0, cloths);
            if (last != null) {
                r.capsule(last, at, 0.011, ROPE);
            }
            last = at;
        }
        double[][] things = {{0.05, 0.33, 0.78}, {0.37, 0.56, 0.62}, {0.60, 0.73, 0.70}, {0.77, 0.94, 0.52}};
        int[] dyes = {0xEAE4D4, 0x8FA6B8, 0x9A7A54, 0xD8C08A};
        for (int k = 0; k < cloths; k++) {
            double u0 = things[k][0], u1 = things[k][1], drop = things[k][2];
            Mat m = Mat.of(dyes[k]).as(Mat.Grain.CLOTH);
            int cols = 10, rows = 10;
            V[][] at = new V[cols + 1][rows + 1];
            for (int i = 0; i <= cols; i++) {
                for (int j = 0; j <= rows; j++) {
                    double u = i / (double) cols, v = j / (double) rows, q = phase + k * 1.7;
                    double out = blown * 0.17 * v * v + v * (0.085 * Math.sin(q - v * 2.6 + u * 1.8) + 0.035 * Math.sin(2 * q - v * 4 + u * 5));
                    double lift = 0.10 * v * v * (0.5 + 0.5 * Math.sin(q - 1.1));
                    double in = k == 1 && v > 0.45 ? 0.16 * (u - 0.5) : 0;
                    at[i][j] = line(along, u0 + (u1 - u0) * (u - in), cloths).add(V.UP, -drop * v + lift).add(side, out);
                }
            }
            for (int i = 0; i < cols; i++) {
                for (int j = 0; j < rows; j++) {
                    if (k == 2 && j > 2 && (i == 4 || i == 5)) {
                        // The legs of the hose hang apart.
                        continue;
                    }
                    Mat of = k == 0 && (j == 8 || i == 0 || i == 9) ? m.shade(0.88) : k == 3 && (j == 7 || j == 8) ? Mat.of(0xA8483A).as(Mat.Grain.CLOTH) : m;
                    r.quad(at[i][j], at[i + 1][j], at[i + 1][j + 1], at[i][j + 1], of);
                }
            }
            if (k == 1) {
                // Its sleeves.
                for (int e = 0; e < 2; e++) {
                    V from = at[e * cols][1], to = from.add(V.UP, -0.36).add(along, (e == 0 ? -1 : 1) * 0.10).add(side, blown * 0.05 + 0.05 * Math.sin(phase + 1 + e));
                    r.capsule(from, to, 0.050, 0.040, m.shade(0.95));
                }
            }
            for (int e = 0; e < 2; e++) {
                V peg = at[e == 0 ? 1 : cols - 1][0];
                r.capsule(peg.add(V.UP, -0.045), peg.add(V.UP, 0.035), 0.013, 0.010, L_WOOD);
            }
        }
    }

    /** A point of the line, 0..1 from post to post; it sags the more the more hangs on it. */
    private static V line(V along, double u, int cloths) {
        return along.mul(WASH_HALF * (2 * u - 1)).add(V.UP, 1.66 - (0.05 + 0.022 * cloths) * 4 * u * (1 - u));
    }

    // ------------------------------------------------------- round the houses

    /** The open top of a chimney, black with soot, and pots on it. */
    private void flue(double x, double y, double z, double half) {
        box(x, y + 0.012, z, half, 0.012, half, CHAR);
        r.capsule(w(x, y, z), w(x, y + 0.13, z), half * 0.62, half * 0.52, Mat.of(0x9A5438).as(Mat.Grain.HIDE));
        r.ellipsoid(w(x, y + 0.13 + half * 0.36, z), wd(half * 0.44, 0, 0), wd(0, 0.03, 0), wd(0, 0, half * 0.44), DARK);
    }

    /** A water butt: staves, two hoops, water in it. */
    private void barrel(double x, double z) {
        Mat staves = planks(0x8A623C, 0.075);
        r.capsule(w(x, 0.10, z), w(x, 0.40, z), 0.165, staves);
        for (int k = 0; k < 2; k++) {
            r.capsule(w(x, 0.12 + 0.26 * k, z), w(x, 0.135 + 0.26 * k, z), 0.172, IRONWORK);
        }
        r.ellipsoid(w(x, 0.545, z), wd(0.140, 0, 0), wd(0, 0.022, 0), wd(0, 0, 0.140), BEAM);
        r.ellipsoid(w(x, 0.560, z), wd(0.116, 0, 0), wd(0, 0.014, 0), wd(0, 0, 0.116), WATER);
    }

    /** A plank on two legs by the wall, and something left on it. */
    private void bench(double x, double z) {
        box(x, 0.34, z, 0.36, 0.026, 0.105, planks(0x94703F, 0.4));
        for (int e = -1; e <= 1; e += 2) {
            box(x + e * 0.26, 0.17, z, 0.030, 0.16, 0.085, BEAM);
        }
        r.capsule(w(x + 0.16, 0.39, z), w(x + 0.16, 0.47, z), 0.055, 0.045, Mat.of(0x9A5A38));
        r.ellipsoid(w(x - 0.14, 0.41, z), wd(0.12, 0, 0), wd(0, 0.055, 0), wd(0, 0, 0.085), Mat.of(0xB08A50).as(Mat.Grain.WOVEN));
        for (int k = 0; k < 4; k++) {
            r.sphere(w(x - 0.20 + 0.04 * k, 0.455, z + 0.02 * (k % 2)), 0.034, Mat.of(k % 2 == 0 ? 0xB03A2A : 0x8E9C3C));
        }
    }

    /** Split logs stacked against the wall, an axe in the block before them. */
    private void woodpile(double x, double z) {
        for (int row = 0; row < 4; row++) {
            for (int i = 0; i < 6 - (row & 1); i++) {
                double px = x - 0.36 + i * 0.145 + 0.07 * (row & 1), py = 0.075 + row * 0.125;
                r.capsule(w(px, py, z - 0.14), w(px, py, z + 0.12), 0.068, Mat.of(0x6A4C32).as(Mat.Grain.TIMBER));
                r.ellipsoid(w(px, py, z + 0.185), wd(0.058, 0, 0), wd(0, 0.058, 0), wd(0, 0, 0.018), Mat.of((row + i) % 3 == 0 ? 0xB88E58 : 0xD0A66C));
                sawn(px, py, z + 0.200, 0.036, false);
            }
        }
        for (int e = -1; e <= 1; e += 2) {
            r.capsule(w(x + e * 0.46, 0, z), w(x + e * 0.47, 0.66, z), 0.030, POLE);
        }
    }

    /** Rings on the sawn end of a log; its end looks to the side or to the front. */
    private void sawn(double x, double y, double z, double rad, boolean aside) {
        for (int ring = 0; ring < 2; ring++) {
            double q = rad * (ring == 0 ? 1 : 0.5);
            for (int k = 0; k < 8; k++) {
                double a = k * Math.PI / 4, b = a + Math.PI / 4;
                V from = aside ? w(x, y + q * Math.sin(a), z + q * Math.cos(a)) : w(x + q * Math.cos(a), y + q * Math.sin(a), z);
                V to = aside ? w(x, y + q * Math.sin(b), z + q * Math.cos(b)) : w(x + q * Math.cos(b), y + q * Math.sin(b), z);
                r.capsule(from, to, 0.0065, Mat.of(0x7E5C38));
            }
        }
    }

    /** A cartwheel leaned on the wall. */
    private void wheel(double x, double z) {
        double rad = 0.36, cy = 0.38;
        for (int k = 0; k < 20; k++) {
            double a = k * Math.PI / 10, b = a + Math.PI / 10;
            V p = w(x + rad * Math.cos(a), cy + rad * Math.sin(a), z - 0.16 * (Math.sin(a) - 0.2)), q = w(x + rad * Math.cos(b), cy + rad * Math.sin(b), z - 0.16 * (Math.sin(b) - 0.2));
            r.capsule(p, q, 0.036, Mat.of(0x7A5836).as(Mat.Grain.TIMBER));
            r.capsule(p.lerp(w(x, cy, z), -0.10), q.lerp(w(x, cy, z), -0.10), 0.013, IRONWORK);
            if (k % 2 == 0) {
                r.capsule(w(x, cy, z + 0.03), p, 0.020, 0.017, POLE);
            }
        }
        r.capsule(w(x, cy, z - 0.02), w(x, cy, z + 0.07), 0.066, 0.052, BEAM);
        r.sphere(w(x, cy, z + 0.11), 0.030, IRONWORK);
    }

    /** A ladder up to the eaves. */
    private void ladder(double x, double hz) {
        for (int e = -1; e <= 1; e += 2) {
            r.capsule(w(x + 0.14 * e, 0, hz + 0.62), w(x + 0.12 * e, 1.98, hz + 0.33), 0.026, POLE);
        }
        for (int k = 0; k < 7; k++) {
            double t = (k + 0.7) / 7.4;
            r.capsule(w(x - 0.14, 1.98 * t, hz + 0.62 - 0.29 * t), w(x + 0.14, 1.98 * t, hz + 0.62 - 0.29 * t), 0.019, POLE);
        }
    }

    /** Onions and herbs in strings under the eaves. */
    private void herbs(double x, double y, double z) {
        for (int k = 0; k < 4; k++) {
            double px = x + (k - 1.5) * 0.105;
            r.capsule(w(px, y, z), w(px, y - 0.10, z + 0.01), 0.008, ROPE);
            for (int i = 0; i < 4; i++) {
                r.sphere(w(px + 0.016 * (i % 2 == 0 ? 1 : -1), y - 0.12 - 0.055 * i, z + 0.02), 0.032, Mat.of(k % 2 == 0 ? 0xC08A48 : 0x667A3A));
            }
        }
    }

    /** A box of flowers on the sill. */
    private void flowers(double x, double y, double hz) {
        double z = hz + 0.115;
        box(x, y - 0.27, z, 0.23, 0.045, 0.055, planks(0x7A5432, 0.12));
        int[] bloom = {0xC83A30, 0xE8C040, 0xE8E0E0, 0xA848A0};
        for (int k = 0; k < 13; k++) {
            double px = x - 0.21 + 0.035 * k;
            V tip = w(px, y - 0.17 + 0.05 * hash(k, 3, 8), z + 0.035 * (hash(k, 4, 8) - 0.3));
            r.capsule(w(px, y - 0.24, z), tip, 0.022, 0.014, Mat.of(k % 2 == 0 ? 0x56743A : 0x6A8A44));
            r.sphere(tip, 0.024, Mat.of(bloom[(k * 7 + (int) (x * 3)) & 3]));
        }
    }

    /** Ivy up one corner of the wall. */
    private void ivy(double hx, double hz, int variant) {
        double e = variant == 0 ? 1 : -1;
        for (int k = 0; k < 120; k++) {
            double up = hash(k, 1, 31), wide = 0.62 * (1 - 0.55 * up), u = hash(k, 2, 31) * wide;
            boolean front = hash(k, 3, 31) < 0.6;
            double y = 0.1 + 1.5 * up, px = front ? e * (hx + 0.12 - u) : e * (hx + 0.15), pz = front ? hz + 0.15 : hz + 0.12 - u;
            r.ellipsoid(w(px, y, pz), wd(0.055, 0, 0), wd(0, 0.050, 0), wd(0, 0, 0.045), Mat.of(k % 4 == 0 ? 0x6E8A3E : k % 4 == 1 ? 0x3E5A2A : 0x4E6C32));
        }
    }

    private void sideWindow(double hx, double y, double z) {
        double x = hx + 0.015;
        quad(V.of(x, y - 0.2, z - 0.2), V.of(x, y - 0.2, z + 0.2), V.of(x, y + 0.2, z + 0.2),
                V.of(x, y + 0.2, z - 0.2), DARK);
        quad(V.of(-x, y - 0.2, z - 0.2), V.of(-x, y - 0.2, z + 0.2), V.of(-x, y + 0.2, z + 0.2),
                V.of(-x, y + 0.2, z - 0.2), DARK);
        for (int e = -1; e <= 1; e += 2) {
            box(e * (x + 0.02), y, z, 0.018, 0.20, 0.016, BEAM);
            box(e * (x + 0.02), y, z, 0.018, 0.016, 0.20, BEAM);
            for (int k = -1; k <= 1; k += 2) {
                box(e * (x + 0.02), y, z + k * 0.215, 0.026, 0.225, 0.026, BEAM);
            }
            box(e * (x + 0.04), y - 0.225, z, 0.050, 0.025, 0.25, BEAM);
            box(e * (x + 0.03), y + 0.225, z, 0.030, 0.028, 0.25, BEAM);
        }
        for (int side = -1; side <= 1; side += 2) {
            r.pane(w(side * x, y - 0.18, z - 0.18), w(side * x, y - 0.18, z + 0.18), w(side * x, y + 0.18, z + 0.18),
                    w(side * x, y + 0.18, z - 0.18), wd(side, 0, 0));
        }
    }

    /** Whether a thick roof is of straw, sparred at the ridge; not so for turf. */
    private boolean spars = true;

    /** Butts of straw along an eave or a verge, from a to b, {@code out} the way they stick. */
    private void fringe(V a, V b, V out, Mat m, double gap) {
        int n = Math.max(2, (int) (b.sub(a).len() / gap));
        for (int i = 0; i <= n; i++) {
            V at = a.lerp(b, i / (double) n);
            double long1 = 0.10 + 0.09 * hash(i, n, 41), tone = 0.72 + 0.34 * hash(i, n, 43);
            r.capsule(w(at.add(out, -0.03)), w(at.add(out, long1)), 0.052, 0.030, m.shade(tone));
        }
    }

    /** The ridge of a straw roof: a second coat laid over it, cut in scallops, held down by hazel rods crossed over it. */
    private void sparred(V ra, V rb, double hz, double height, Mat m) {
        double len = rb.sub(ra).len();
        int n = Math.max(3, (int) (len / 0.075));
        for (int e = -1; e <= 1; e += 2) {
            V down = V.of(0, -height, hz * e).norm(), lift = V.of(0, hz, height * e).norm();
            for (int i = 0; i <= n; i++) {
                V top = ra.lerp(rb, i / (double) n).add(lift, 0.02);
                double drop = 0.27 + 0.085 * Math.abs(Math.sin(i * Math.PI / 5));
                r.capsule(w(top), w(top.add(down, drop)), 0.056, 0.048, m.shade(0.94 + 0.20 * hash(i, 7, 47)));
            }
            Mat rod = Mat.of(0x6E4E2C);
            for (double d : new double[]{0.10, 0.245}) {
                r.capsule(w(ra.add(down, d).add(lift, 0.072)), w(rb.add(down, d).add(lift, 0.072)), 0.013, rod);
            }
            int cross = Math.max(2, (int) (len / 0.20));
            for (int i = 0; i < cross; i++) {
                V p = ra.lerp(rb, i / (double) cross).add(lift, 0.074), q = ra.lerp(rb, (i + 1) / (double) cross).add(lift, 0.074);
                r.capsule(w(p.add(down, 0.10)), w(q.add(down, 0.245)), 0.010, rod);
                r.capsule(w(p.add(down, 0.245)), w(q.add(down, 0.10)), 0.010, rod);
            }
        }
    }

    /** Hipped roof: four slopes up to a short ridge along x. */
    private void roofHip(double hx, double hz, double eave, double height, double ridgeHalfFrac, Mat roof) {
        Mat m = roof;
        double rx = hx * ridgeHalfFrac * 0.6;
        if (bare != WHOLE) {
            rafters(hx, hz, eave, height, rx);
            return;
        }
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
        V low = V.of(0, -0.05, 0);
        fringe(a.add(low), b.add(low), V.of(0, -0.8, 0.45).norm(), m, 0.075);
        fringe(d.add(low), c.add(low), V.of(0, -0.8, -0.45).norm(), m, 0.075);
        fringe(b.add(low), c.add(low), V.of(0.45, -0.8, 0).norm(), m, 0.075);
        fringe(a.add(low), d.add(low), V.of(-0.45, -0.8, 0).norm(), m, 0.075);
        // Rolls of straw down the hips.
        for (V[] hip : new V[][]{{a, ra}, {b, rb}, {c, rb}, {d, ra}}) {
            for (int i = 0; i < 16; i++) {
                V p = hip[0].lerp(hip[1], i / 16.0), q = hip[0].lerp(hip[1], (i + 1.25) / 16.0);
                r.capsule(w(q), w(p.add(V.of(0, 0.015, 0))), 0.050, 0.074, m.shade(0.86 + 0.24 * hash(i, 5, 53)));
            }
        }
        sparred(ra, rb, hz, height, m);
        V hang = V.of(0, -0.155, 0);
        icicles(a.add(hang), b.add(hang), V.of(0, 0, 1), 1);
        icicles(d.add(hang), c.add(hang), V.of(0, 0, -1), 2);
        icicles(b.add(hang), c.add(hang), V.of(1, 0, 0), 3);
        icicles(a.add(hang), d.add(hang), V.of(-1, 0, 0), 4);
    }

    /** Gable roof with the ridge along x; gable ends are walled. */
    private void roofGable(double hx, double hz, double eave, double height, Mat roof, boolean thick) {
        if (bare != WHOLE) {
            rafters(hx, hz, eave, height, hx);
            return;
        }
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
            V low = V.of(0, -0.05, 0);
            fringe(a.add(low), b.add(low), V.of(0, -0.8, 0.45).norm(), m, 0.075);
            fringe(d.add(low), c.add(low), V.of(0, -0.8, -0.45).norm(), m, 0.075);
            for (int e = -1; e <= 1; e += 2) {
                V foot = e < 0 ? a : b, back = e < 0 ? d : c, peak = e < 0 ? ra : rb;
                fringe(foot, peak, V.of(0.55 * e, -0.25, 0).norm(), m, 0.085);
                fringe(back, peak, V.of(0.55 * e, -0.25, 0).norm(), m, 0.085);
            }
            if (spars) {
                sparred(ra, rb, hz, height, m);
            }
        } else {
            // Tiles or a board bent over the ridge, and the ends of the purlins under the gables.
            int n = (int) (hx * 2 / 0.24);
            for (int i = 0; i < n; i++) {
                double x0 = -hx + i * hx * 2 / n;
                r.capsule(w(x0 + 0.02, eave + height + 0.015, 0), w(x0 + hx * 2 / n - 0.03, eave + height + 0.005, 0), 0.078, 0.066, m.shade(0.88 + 0.22 * hash(i, 3, 59)));
            }
            for (int e = -1; e <= 1; e += 2) {
                for (int k = 0; k < 4; k++) {
                    double q = 0.30 + 0.45 * (k >> 1), zz = (k & 1) == 0 ? hz * q : -hz * q;
                    box(e * (hx - 0.12), eave + height * (1 - q) - 0.10, zz, 0.16, 0.045, 0.045, BEAM);
                }
            }
        }
        r.capsule(w(ra), w(rb), thick ? 0.09 : 0.06, m.shade(0.8));
        // Barge boards along the gable edges.
        r.capsule(w(a), w(ra), 0.05, BEAM);
        r.capsule(w(d), w(ra), 0.05, BEAM);
        r.capsule(w(b), w(rb), 0.05, BEAM);
        r.capsule(w(c), w(rb), 0.05, BEAM);
        V hang = V.of(0, thick ? -0.145 : -0.02, 0);
        icicles(a.add(hang), b.add(hang), V.of(0, 0, 1), 1);
        icicles(d.add(hang), c.add(hang), V.of(0, 0, -1), 2);
    }

    // --------------------------------------------------------------- ruins

    /** A house of one of the other ways of building, burnt out. */
    public static void styledRuin(Raster r, Kind kind, int style, int variant, int orientation) {
        Structures s = new Structures(r, yaw(orientation));
        r.ink = 0.55;
        double hx = kind == Kind.LONGHOUSE ? 2.4 : 1.55, hz = 1.15;
        int salt = style * 40 + variant * 7 + kind.ordinal();
        switch (style) {
            case 1:
                s.stoneRuin(hx, hz, variant, salt);
                break;
            case 2:
                s.reedRuin(hx, hz, variant, salt);
                break;
            case 3:
            default:
                s.logRuin(hx, hz, variant, salt);
                break;
        }
    }

    /** A surface the fire has licked: black from a height on, thinning below it, streaked upwards. */
    private static Mat sooty(Mat m, double from, double much, int salt) {
        return Mat.paint((x, y, z, nx, ny, nz, out) -> {
            if (m.paint != null) {
                m.paint.at(x, y, z, nx, ny, nz, out);
            } else {
                out[0] = m.r;
                out[1] = m.g;
                out[2] = m.b;
            }
            double u = along(x, z, nx, nz);
            double lick = (noise(u * 2.6, y * 0.7, salt) - 0.5) * 1.3 + (noise(u * 9, y * 2.5, salt + 3) - 0.5) * 0.4;
            double k = much * smooth((y - from) * 1.25 + 0.5 + lick);
            // Clay and stone baked red where it was hottest.
            mix(out, 0x8A4C34, 0.34 * smooth((noise(u * 2.1, y * 2.1, salt + 7) - 0.52) * 5));
            mix(out, 0x1C1816, k);
            // Ash has settled on whatever lies level.
            if (ny > 0.7) {
                mix(out, 0x8A8680, 0.45 * smooth((noise(x * 7, z * 7, salt + 9) - 0.42) * 4));
            }
        });
    }

    /** Burnt timber: cracked into scales like a crocodile's back, silvery at their edges, brown where the fire did not reach. */
    private static Mat charred(double burnt, int salt) {
        return Mat.paint((x, y, z, nx, ny, nz, out) -> {
            double u = along(x, z, nx, nz), n = noise(x * 5, y * 5, z * 5 + salt);
            double a = u * 13 + noise(u * 9, y * 9, salt) * 1.6, b = y * 10 + noise(u * 8, y * 8, salt + 4) * 1.6 + z * 6;
            double fa = a - Math.floor(a), fb = b - Math.floor(b), crack = Math.min(Math.min(fa, 1 - fa), Math.min(fb, 1 - fb));
            set(out, 0x2E2824, crack < 0.10 ? 0.45 : 0.85 + 0.65 * n);
            if (crack > 0.10 && crack < 0.20) {
                mix(out, 0x6E6A66, 0.35);
            }
            mix(out, 0x6A4A2C, (1 - burnt) * smooth((0.75 - n) * 3));
        });
    }

    private static final Mat RUBBLE_ASH = Mat.paint((x, y, z, nx, ny, nz, out) -> {
        double n = noise(x * 4, y * 4, z * 4) * 0.55 + noise(x * 17, y * 17, z * 17) * 0.45;
        set(out, 0x5C5650, 0.62 + 0.72 * n);
        mix(out, 0xA8A49C, 0.60 * smooth((noise(x * 2.3, 3.1, z * 2.3) - 0.50) * 5));
        if (hash((int) Math.floor(x * 26), (int) Math.floor(y * 26), (int) Math.floor(z * 26)) > 0.90) {
            set(out, 0x1C1816, 1);
        }
    });

    /** A stretch of wall left standing, its broken top going up and down in steps the breadth of a hand. */
    private void remains(double x0, double z0, double x1, double z1, double from, double low, double high, double half, int salt, double gapAt, double gapWide, Mat m) {
        double len = Math.hypot(x1 - x0, z1 - z0);
        int n = (int) Math.ceil(len / 0.13);
        boolean alongX = Math.abs(x1 - x0) > Math.abs(z1 - z0);
        for (int k = 0; k < n; k++) {
            double t = (k + 0.5) / n;
            if (Math.abs(t * len - gapAt) < gapWide) {
                continue;
            }
            double h = broken(t, len, low, high, salt);
            double cx = x0 + (x1 - x0) * t, cz = z0 + (z1 - z0) * t, hu = len / n / 2 + 0.002;
            box(cx, from + h / 2, cz, alongX ? hu : half, h / 2, alongX ? half : hu, m);
        }
    }

    /** How high a broken wall stands at a share of its length: highest at the corners, which hold each other up. */
    private static double broken(double t, double len, double low, double high, int salt) {
        double corner = Math.pow(Math.abs(2 * t - 1), 1.7), n = noise(t * len * 1.7 + salt * 3.7, salt, 0.5) * 0.65 + noise(t * len * 5.5, salt, 7.5) * 0.35;
        return low + (high - low) * Math.max(0, Math.min(1, 0.62 * corner + 0.95 * (n - 0.28)));
    }

    /** A burnt post or beam, thinner and pointed where it burnt through. */
    private void stick(double x0, double y0, double z0, double x1, double y1, double z1, double thick, Mat m) {
        V a = w(x0, y0, z0), b = w(x1, y1, z1), c = a.lerp(b, 0.82);
        r.capsule(a, c, thick, thick * 0.86, m);
        r.capsule(c, b, thick * 0.86, thick * 0.22, m);
    }

    private void rubble(double hx, double hz, int n, double size, int salt, Mat m) {
        for (int i = 0; i < n; i++) {
            // Mostly at the foot of the walls, within and without.
            double a = hash(i, salt, 3) * 2 * Math.PI, q = 0.72 + 0.62 * hash(i, salt, 5), c = Math.cos(a), sn = Math.sin(a);
            double k = 1 / Math.max(Math.abs(c), Math.abs(sn)), x = c * k * (hx + (q - 1) * 0.75), z = sn * k * (hz + (q - 1) * 0.75);
            double s0 = size * (0.45 + 0.85 * hash(i, salt, 7)), yaw = hash(i, salt, 11) * Math.PI;
            V ex = wd(s0 * Math.cos(yaw), 0, s0 * Math.sin(yaw)), ez = wd(-s0 * 0.7 * Math.sin(yaw), s0 * 0.25 * (hash(i, salt, 13) - 0.5), s0 * 0.7 * Math.cos(yaw));
            r.box(w(x, s0 * 0.35 + (q < 1 ? 0.16 : 0), z), ex, wd(0, s0 * 0.5, 0), ez, m.paint == null ? m.shade(0.8 + 0.4 * hash(i, salt, 17)) : m);
        }
    }

    private void ashes(double hx, double hz, int salt) {
        for (int i = 0; i < 4; i++) {
            double x = (hash(i, salt, 21) - 0.5) * hx * 1.1, z = (hash(i, salt, 23) - 0.5) * hz * 0.9, k = 0.55 + 0.5 * hash(i, salt, 25);
            r.ellipsoid(w(x, 0.20, z), wd(hx * 0.52 * k, 0, 0), wd(0, 0.10 + 0.16 * k, 0), wd(0, 0, hz * 0.58 * k), RUBBLE_ASH);
        }
    }

    /** Rafters and purlins come down across one another, some still leaning on a wall. */
    private void fallen(double hx, double hz, double lean, int n, int salt) {
        for (int i = 0; i < n; i++) {
            double x = -hx * 0.85 + hx * 1.7 * (i + hash(i, salt, 31)) / n, side = (i + salt) % 2 == 0 ? 1 : -1;
            boolean propped = hash(i, salt, 33) < 0.5;
            double y1 = propped ? lean * (0.75 + 0.4 * hash(i, salt, 35)) : 0.42 + 0.25 * hash(i, salt, 35);
            stick(x, 0.30 + 0.12 * hash(i, salt, 37), -side * hz * (0.2 + 0.6 * hash(i, salt, 39)), x + (hash(i, salt, 41) - 0.5) * 1.1, y1, side * hz * (propped ? 1.02 : 0.75),
                    0.055 + 0.03 * hash(i, salt, 43), charred(0.75 + 0.25 * hash(i, salt, 45), salt + i));
        }
        stick(-hx * 0.9, 0.42, hz * 0.25, hx * 0.72, 0.62 + lean * 0.25, -hz * 0.35, 0.095, charred(0.9, salt + 50));
    }

    /** What the fire left of a household: the hearth, an iron pot, a broken jar, the door thrown down outside. */
    private void household(double hx, double hz, int salt) {
        double x = (salt & 1) == 0 ? hx * 0.42 : -hx * 0.42;
        Mat st = stone(0x6E665C, 0.16);
        for (int i = 0; i < 9; i++) {
            double a = i * Math.PI * 2 / 9;
            r.ellipsoid(w(x + 0.30 * Math.cos(a), 0.30, -0.12 + 0.24 * Math.sin(a)), wd(0.085, 0, 0), wd(0, 0.085, 0), wd(0, 0, 0.075), sooty(st, 0.35, 0.6, salt));
        }
        r.ellipsoid(w(x, 0.46, -0.12), wd(0.16, 0, 0), wd(0, 0.14, 0), wd(0, 0, 0.16), IRONWORK);
        r.ellipsoid(w(x, 0.56, -0.12), wd(0.12, 0, 0), wd(0, 0.03, 0), wd(0, 0, 0.12), DARK);
        // The door, flat on the ground before the house, half burnt.
        double dx = -x * 0.55;
        r.box(w(dx, 0.05, hz + 0.62), wd(0.30, 0, 0.09), wd(0, 0.025, 0), wd(-0.12, 0.03, 0.46), sooty(planks(0x6A4A2C, 0.13), -0.05, 0.75, salt + 2));
        for (int e = -1; e <= 1; e += 2) {
            r.box(w(dx, 0.085, hz + 0.62 + e * 0.24), wd(0.27, 0, 0.08), wd(0, 0.010, 0), wd(0, 0, 0.022), IRONWORK);
        }
        // A jar in three pieces.
        Mat clay = Mat.of(0xA0623C);
        double jx = hx * 0.78 * (x > 0 ? 1 : -1);
        r.ellipsoid(w(jx, 0.10, hz + 0.38), wd(0.13, 0, 0), wd(0, 0.10, 0), wd(0, 0, 0.12), clay);
        r.ellipsoid(w(jx, 0.17, hz + 0.38), wd(0.10, 0, 0), wd(0, 0.035, 0), wd(0, 0, 0.09), DARK);
        r.box(w(jx - 0.24, 0.03, hz + 0.46), wd(0.07, 0, 0.02), wd(0, 0.014, 0), wd(0, 0.02, 0.05), clay.shade(1.12));
        r.box(w(jx - 0.12, 0.03, hz + 0.60), wd(0.05, 0, -0.02), wd(0, 0.014, 0), wd(0, 0.01, 0.04), clay.shade(0.88));
    }

    /** Timber, wattle and daub, burnt down to the posts; for a barn boards in place of the daub. */
    private void ruin(Kind kind, int variant) {
        boolean barn = kind == Kind.BARN;
        double hx = kind == Kind.COTTAGE ? 1.55 : (kind == Kind.LONGHOUSE ? 2.4 : 2.2);
        double hz = barn ? 1.7 : 1.15, high = barn ? 2.5 : 1.75;
        int salt = kind.ordinal() * 20 + variant;
        box(0, 0.10, 0, hx + 0.08, 0.10, hz + 0.08, sooty(stone(0x7A746A, 0.32), 0.25, 0.7, salt));
        box(0, 0.205, 0, hx - 0.06, 0.006, hz - 0.06, RUBBLE_ASH);
        int[] limes = {0xE0D4B4, 0xD8C49C, 0xE4DCC4, 0xCEBE9A};
        Mat skin = barn ? sooty(planks(0x7A5C3A, 0.19), 0.75, 0.94, salt) : sooty(daub(limes[variant & 3]), 0.95, 0.90, salt);
        double[][] walls = {{-hx, hz, hx, hz}, {-hx, -hz, hx, -hz}, {-hx, -hz, -hx, hz}, {hx, -hz, hx, hz}};
        // One end has kept its gable posts, whichever it was the wind blew from.
        int kept = (variant & 1) == 0 ? 2 : 3;
        for (int f = 0; f < 4; f++) {
            double[] q = walls[f];
            double len = Math.hypot(q[2] - q[0], q[3] - q[1]), door = f == 0 ? len * (barn ? 0.5 : 0.56) : -9;
            double low = 0.12, top = f == kept ? high * 0.92 : high * 0.62;
            remains(q[0], q[1], q[2], q[3], 0.2, low, top, 0.055, salt + f * 5, door, barn ? 0.62 : 0.36, skin);
            int posts = (int) Math.round(len / 0.78);
            for (int k = 0; k <= posts; k++) {
                double t = k / (double) posts, x = q[0] + (q[2] - q[0]) * t, z = q[1] + (q[3] - q[1]) * t;
                boolean corner = k == 0 || k == posts;
                double tall = high * (corner ? 0.72 + 0.34 * hash(k, f, salt) : 0.30 + 0.72 * hash(k, f, salt + 1));
                stick(x, 0.15, z, x + 0.10 * (hash(k, f, salt + 2) - 0.5), 0.2 + tall, z + 0.10 * (hash(k, f, salt + 3) - 0.5), corner ? 0.085 : 0.062, charred(0.85, salt + k));
            }
            if (!barn) {
                // Where the clay has dropped off, the rods it was put on stand bare.
                int rods = (int) (len / 0.13);
                for (int k = 0; k < rods; k++) {
                    double t = (k + 0.5) / rods, bare = 0.10 + 0.42 * hash(k, f, salt + 5);
                    if (hash(k, f, salt + 6) < 0.35 || Math.abs(t * len - door) < 0.42) {
                        continue;
                    }
                    double y0 = 0.15 + broken(t, len, low, top, salt + f * 5), x = q[0] + (q[2] - q[0]) * t, z = q[1] + (q[3] - q[1]) * t;
                    r.capsule(w(x, y0, z), w(x + 0.05 * (hash(k, f, 8) - 0.5), y0 + bare, z + 0.05 * (hash(k, f, 9) - 0.5)), 0.020, 0.008, Mat.of(hash(k, f, 10) < 0.6 ? 0x241E1A : 0x5E452C));
                    if (k % 2 == 0 && t < 0.92) {
                        double t2 = Math.min(1, t + 0.26 / len);
                        r.capsule(w(x, y0 + bare * 0.4, z), w(q[0] + (q[2] - q[0]) * t2, y0 + bare * 0.35, q[1] + (q[3] - q[1]) * t2), 0.014, 0.012, Mat.of(0x3A2C20));
                    }
                }
            }
        }
        // The two rafters of that gable still lean together over it.
        double gx = kept == 2 ? -hx : hx, eave = 0.2 + high * 0.86, peak = eave + (barn ? 1.25 : 1.0);
        stick(gx, eave, -hz, gx, peak, 0.10, 0.07, charred(0.9, salt + 60));
        stick(gx, eave, hz, gx * 0.99, peak - 0.22, 0.16, 0.07, charred(0.9, salt + 61));
        ashes(hx, hz, salt);
        fallen(hx, hz, high * 0.6, barn ? 8 : kind == Kind.LONGHOUSE ? 8 : 6, salt);
        // What is left of the thatch, matted and black, straw-coloured underneath.
        Mat old = sooty(thatch(0xB89C58, 0.06), 0.32, 0.92, salt + 8);
        double tx = -gx * 0.42;
        r.ellipsoid(w(tx, 0.30, -hz * 0.30), wd(hx * 0.42, 0.05, 0), wd(0, 0.24, 0), wd(0, 0.08, hz * 0.52), old);
        for (int i = 0; i < 16; i++) {
            double a = hash(i, salt, 71) * Math.PI * 2, q = 0.75 + 0.45 * hash(i, salt, 73);
            V at = w(tx + hx * 0.42 * q * Math.cos(a), 0.30, -hz * 0.30 + hz * 0.52 * q * Math.sin(a));
            r.capsule(at, at.add(wd(0.16 * Math.cos(a), 0.05, 0.16 * Math.sin(a))), 0.016, 0.006, Mat.of(i % 3 == 0 ? 0xB89C58 : 0x3A3024));
        }
        rubble(hx, hz, barn ? 14 : 22, 0.10, salt, barn ? charred(0.7, salt + 70) : sooty(daub(limes[variant & 3]), 0.2, 0.5, salt + 9));
        if (!barn) {
            household(hx, hz, salt);
        }
    }

    /** Fieldstone does not burn: the walls stand roofless, black over every opening, the chimney whole. */
    private void stoneRuin(double hx, double hz, int variant, int salt) {
        int rgb = variant == 0 ? 0x9A958A : 0x8A8C90;
        Mat st = sooty(stone(rgb, 0.34), 1.15, 0.80, salt), dressed = sooty(stone(0xB4AEA0, 0.26), 1.2, 0.7, salt + 1);
        box(0, 0.06, 0, hx + 0.05, 0.06, hz + 0.05, st);
        box(0, 0.125, 0, hx - 0.1, 0.006, hz - 0.1, RUBBLE_ASH);
        double door = hx + 0.1;
        remains(-hx, hz, hx, hz, 0, 0.35, 1.75, 0.13, salt, door, 0.36, st);
        remains(-hx, -hz, hx, -hz, 0, 0.55, 1.75, 0.13, salt + 5, -9, 0, st);
        double sideX = variant == 0 ? 1 : -1;
        remains(-sideX * hx, -hz, -sideX * hx, hz, 0, 0.30, 1.70, 0.13, salt + 9, -9, 0, st);
        // The gable next to the chimney has kept its point, all but the last courses.
        int n = 18;
        for (int k = 0; k < n; k++) {
            double z = -hz + (k + 0.5) * 2 * hz / n, up = 1.70 + 1.25 * (1 - Math.abs(z) / hz) - 0.34 * noise(k * 0.7, salt, 3) - (Math.abs(z) < 0.2 ? 0.18 : 0);
            box(sideX * hx, up / 2, z, 0.13, up / 2, hz / n + 0.002, st);
        }
        quad(V.of(sideX * (hx + 0.135), 1.0, -0.16), V.of(sideX * (hx + 0.135), 1.0, 0.16), V.of(sideX * (hx + 0.135), 1.46, 0.16), V.of(sideX * (hx + 0.135), 1.46, -0.16), DARK);
        for (int i = 0; i < 4; i++) {
            double x = (i & 1) == 0 ? -hx : hx, z = (i & 2) == 0 ? -hz : hz, up = x * sideX > 0 ? 1.72 : 1.0 + 0.6 * hash(i, salt, 81);
            box(x, up / 2, z, 0.145, up / 2, 0.145, dressed);
        }
        // Jambs and the lintel, which has cracked and dropped at one end.
        box(0.1 - 0.42, 0.68, hz, 0.07, 0.68, 0.15, dressed);
        box(0.1 + 0.42, 0.60, hz, 0.07, 0.60, 0.15, dressed);
        r.box(w(0.1, 1.34, hz), wd(0.50, -0.09, 0), wd(0.012, 0.075, 0), wd(0, 0, 0.15), dressed);
        double cx = variant == 0 ? 0.75 : -0.75;
        box(cx, 1.70, -0.25, 0.24, 1.70, 0.24, sooty(stone(rgb, 0.34), 1.9, 0.75, salt + 2));
        box(cx, 3.42, -0.25, 0.29, 0.05, 0.29, dressed);
        flue(cx, 3.47, -0.25, 0.16);
        // The hearth in its foot, open now to the sky.
        box(cx, 0.42, 0.0, 0.17, 0.24, 0.02, DARK);
        ashes(hx - 0.15, hz - 0.15, salt);
        fallen(hx - 0.15, hz - 0.1, 1.2, hx > 2 ? 7 : 5, salt);
        // Slates: slid off in a drift along the wall, and scattered.
        for (int i = 0; i < 70; i++) {
            double x = (hash(i, salt, 91) - 0.5) * 2 * hx, out = hash(i, salt, 93), z = i % 3 == 0 ? (hash(i, salt, 95) - 0.5) * 1.6 * hz : hz + 0.16 + 0.42 * out * out;
            double y = i % 3 == 0 ? 0.32 + 0.16 * hash(i, salt, 97) : 0.05 + 0.20 * (1 - out) * hash(i, salt, 97), yaw = hash(i, salt, 99) * 3.1, tip = (hash(i, salt, 101) - 0.5) * 0.12;
            if (Math.abs(x - 0.1) < 0.4 && i % 3 != 0) {
                continue;
            }
            r.box(w(x, y, z), wd(0.10 * Math.cos(yaw), tip, 0.10 * Math.sin(yaw)), wd(0, 0.010, 0), wd(-0.075 * Math.sin(yaw), tip * 0.7, 0.075 * Math.cos(yaw)),
                    Mat.of(variant == 0 ? 0x66727E : 0x74707A).shade(0.62 + 0.55 * hash(i, salt, 103)));
        }
        rubble(hx, hz, 20, 0.15, salt, Mat.of(rgb));
    }

    /** Nothing lasts of reed: the stilts, half a floor, and what fell through it. */
    private void reedRuin(double hx, double hz, int variant, int salt) {
        double lift = 0.5;
        ashes(hx * 0.95, hz * 0.95, salt);
        for (int i = 0; i < 6; i++) {
            double px = -hx + 0.1 + (i % 3) * (hx - 0.1), pz = i < 3 ? -hz + 0.1 : hz - 0.1;
            boolean tall = hash(i, salt, 111) < 0.55;
            stick(px, 0, pz, px + 0.08 * (hash(i, salt, 113) - 0.5), tall ? 1.15 + 0.75 * hash(i, salt, 115) : 0.42 + 0.3 * hash(i, salt, 115), pz, 0.095, charred(0.8, salt + i));
        }
        // Boards of the floor: whole at one end, gone in the middle, hanging at the edge of the hole.
        double whole = variant == 0 ? -1 : 1;
        int n = (int) (hx * 2 / 0.19);
        for (int i = 0; i < n; i++) {
            double x = -hx + (i + 0.5) * 2 * hx / n, t = (x * whole / hx + 1) / 2, left = t * 1.35 + 0.35 * (hash(i, salt, 121) - 0.5);
            if (left < 0.42) {
                continue;
            }
            double reach = Math.min(1, left), droop = left < 0.85 ? 0.30 * (0.85 - left) : 0;
            r.box(w(x, lift - droop * 0.5, -hz * (1 - reach) * (i % 2 == 0 ? 1 : -1)), wd(0.082, 0, 0), wd(0, 0.028, 0), wd(0, droop * (i % 2 == 0 ? 1 : -1), (hz + 0.12) * reach),
                    sooty(Mat.of(0x7E6240).shade(0.8 + 0.4 * hash(i, salt, 123)), left < 0.8 ? 0.1 : 0.75, 0.9, salt + i));
        }
        box(whole * hx * 0.5, lift - 0.08, -hz + 0.1, hx * 0.5, 0.045, 0.05, charred(0.6, salt + 21));
        box(whole * hx * 0.5, lift - 0.08, hz - 0.1, hx * 0.5, 0.045, 0.05, charred(0.6, salt + 22));
        // A panel of wattle still standing over the whole end.
        for (int k = 0; k < 15; k++) {
            double z = -hz * 0.85 + k * hz * 1.7 / 14, up = 0.25 + 0.95 * broken(k / 14.0, 2.0, 0.1, 1, salt);
            r.capsule(w(whole * (hx - 0.08), lift, z), w(whole * (hx - 0.08), lift + up, z), 0.026, 0.010, Mat.of(k % 4 == 0 ? 0x8E7648 : 0x342820));
            for (int row = 0; row < 7 && row * 0.12 < up - 0.05 && k < 14; row++) {
                double bulge = ((row + k) & 1) == 0 ? 0.03 : -0.03;
                r.capsule(w(whole * (hx - 0.08) + bulge, lift + 0.07 + row * 0.12, z), w(whole * (hx - 0.08) - bulge, lift + 0.07 + row * 0.12, z + hz * 1.7 / 14), 0.028, row < 3 ? Mat.of(0x9A8254) : Mat.of(0x4A3A28));
            }
        }
        fallen(hx, hz, 1.0, 5, salt);
        // The hood of reed, slumped off to one side: a black mat, pale where it lay underneath.
        Mat reed = sooty(thatch(variant == 0 ? 0xD0BC80 : 0xC4B078, 0.03), 0.26, 0.90, salt + 5);
        r.ellipsoid(w(-whole * hx * 0.45, 0.18, hz * 0.72), wd(hx * 0.50, 0, 0.10), wd(0, 0.24, 0), wd(-0.1, 0.04, hz * 0.52), reed);
        for (int i = 0; i < 26; i++) {
            double a = hash(i, salt, 131) * Math.PI * 2, q = 0.85 + 0.35 * hash(i, salt, 133);
            V at = w(-whole * hx * 0.45 + hx * 0.50 * q * Math.cos(a), 0.10, hz * 0.72 + hz * 0.52 * q * Math.sin(a));
            r.capsule(at, at.add(wd(0.22 * Math.cos(a), 0.05, 0.22 * Math.sin(a))), 0.015, 0.006, Mat.of(i % 3 == 0 ? 0xD0BC80 : i % 3 == 1 ? 0x8A7448 : 0x342A20));
        }
        household(hx, hz, salt);
    }

    /** Logs burn slowly and go out: courses of them left, eaten away from the top, round a chimney of stone. */
    private void logRuin(double hx, double hz, int variant, int salt) {
        box(0, 0.1, 0, hx + 0.08, 0.1, hz + 0.08, sooty(stone(0x7C766A, 0.3), 0.3, 0.6, salt));
        box(0, 0.206, 0, hx - 0.1, 0.006, hz - 0.1, RUBBLE_ASH);
        Mat end = Mat.of(0x8E6C44), core = Mat.of(0x1A1512);
        for (int wall = 0; wall < 4; wall++) {
            boolean front = wall < 2;
            double e = (wall & 1) == 0 ? 1 : -1, half = (front ? hx : hz) + 0.13;
            for (int i = 0; i < 6; i++) {
                double y = 0.32 + i * 0.23 + (front ? 0 : 0.115), keep = hash(i, wall, salt);
                Mat log = charred(Math.min(1, 0.12 + i * 0.24), salt + i * 5 + wall);
                // From either corner, less and less of each the higher it lies.
                for (int c = -1; c <= 1; c += 2) {
                    double reach = 2.35 - i * (0.34 + 0.14 * hash(wall, c + 2, salt)) - 0.55 * keep;
                    if (reach < 0.22) {
                        continue;
                    }
                    double to = c * half - c * Math.min(half * 2, reach * half), door = 0.36;
                    if (wall == 0) {
                        to = c < 0 ? Math.min(to, -door) : Math.max(to, door);
                    } else if (c * to < 0) {
                        to = 0;
                    }
                    double x0 = front ? c * half : e * hx, z0 = front ? e * hz : c * half, x1 = front ? to : e * hx, z1 = front ? e * hz : to;
                    double mx = x1 + (x0 - x1) * 0.14, mz = z1 + (z0 - z1) * 0.14;
                    r.capsule(w(x0, y, z0), w(mx, y, mz), 0.12, 0.112, log);
                    r.capsule(w(mx, y, mz), w(x1, y - 0.01, z1), 0.112, 0.045, charred(1, salt + i));
                    if (i < 4) {
                        r.sphere(w(front ? x0 + c * 0.012 : x0, y, front ? z0 : z0 + c * 0.012), 0.105, i < 2 ? end : core);
                    }
                }
            }
        }
        double cx = variant == 0 ? 0.75 : -0.75;
        box(cx, 1.60, -0.25, 0.21, 1.45, 0.21, sooty(stone(0x7C746A, 0.22), 1.6, 0.75, salt + 2));
        flue(cx, 3.05, -0.25, 0.13);
        box(cx, 0.46, -0.03, 0.15, 0.20, 0.02, DARK);
        ashes(hx - 0.1, hz - 0.1, salt);
        fallen(hx - 0.1, hz - 0.1, 1.1, hx > 2 ? 7 : 5, salt);
        // The turf of the roof smothered what it fell on, and is green in places yet.
        Mat turf = Mat.paint((x, y, z, nx, ny, nz, out) -> {
            double n = noise(x * 6, y * 6, z * 6) * 0.6 + noise(x * 19, y * 19, z * 19) * 0.4;
            set(out, noise(x * 2, 1, z * 2) > 0.55 ? 0x6E7C42 : 0x4A3C2C, 0.62 + 0.50 * n);
            mix(out, 0x1E1916, 0.55 * smooth((noise(x * 3, y * 3, z * 3 + 9) - 0.45) * 5));
        });
        for (int i = 0; i < 7; i++) {
            double x = (hash(i, salt, 141) - 0.5) * 1.6 * hx, z = (hash(i, salt, 143) - 0.5) * 1.5 * hz, q = 0.24 + 0.22 * hash(i, salt, 145), yaw = hash(i, salt, 147) * 3.1;
            r.ellipsoid(w(x, 0.34, z), wd(q * Math.cos(yaw), 0.04, q * Math.sin(yaw)), wd(0, 0.10, 0), wd(-q * 0.7 * Math.sin(yaw), 0, q * 0.7 * Math.cos(yaw)), turf);
        }
        rubble(hx, hz, 12, 0.10, salt, charred(0.8, salt + 70));
        household(hx, hz, salt);
    }

    /** What tells, in the ashes of a trade house, which trade it was. */
    private void relics(int trade) {
        switch (trade) {
            case 1:
                // The drying rack, and what hung on it.
                for (int e = -1; e <= 1; e += 2) {
                    stick(1.2 + e * 0.75, 0, 2.15, 1.2 + e * 0.70, 1.15 + 0.2 * e, 2.15, 0.05, charred(0.7, 5));
                }
                r.capsule(w(0.45, 0.82, 2.15), w(1.95, 1.12, 2.15), 0.030, charred(0.6, 6));
                for (int i = 0; i < 5; i++) {
                    r.capsule(w(0.65 + i * 0.27, 0.84 + i * 0.055, 2.16), w(0.65 + i * 0.27, 0.56 + i * 0.055, 2.18), 0.045, 0.012, Mat.of(i % 2 == 0 ? 0x4A4038 : 0x8A7A62));
                }
                break;
            case 2:
                // Antlers over what was the door, and hides on a frame.
                for (int e = -1; e <= 1; e += 2) {
                    V a = w(-0.6 + e * 0.05, 0.14, 2.2), b = w(-0.6 + e * 0.32, 0.36, 2.25), c = w(-0.6 + e * 0.40, 0.62, 2.15);
                    r.capsule(a, b, 0.030, 0.024, Mat.of(0xC8B890));
                    r.capsule(b, c, 0.024, 0.008, Mat.of(0xD8CAA4));
                    r.capsule(b, b.add(wd(e * 0.18, 0.12, 0.06)), 0.020, 0.006, Mat.of(0xD8CAA4));
                }
                r.ellipsoid(w(-0.6, 0.11, 2.2), wd(0.10, 0, 0), wd(0, 0.09, 0), wd(0, 0, 0.18), Mat.of(0xD0C4A8));
                break;
            case 3:
                // The great saw, out of its frame, and logs that were waiting for it.
                r.box(w(0.2, 0.30, 2.25), wd(0.95, 0.16, 0), wd(-0.018, 0.10, 0), wd(0, 0.0, 0.014), Mat.metal(0x7A6A5C));
                for (int i = 0; i < 15; i++) {
                    double x = -0.68 + i * 0.125;
                    r.capsule(w(x, 0.055 + (x + 0.75) * 0.168, 2.25), w(x + 0.03, 0.0 + (x + 0.75) * 0.168, 2.25), 0.024, 0.004, Mat.metal(0x8A7A6C));
                }
                for (int i = 0; i < 3; i++) {
                    r.capsule(w(-1.9, 0.16 + (i == 2 ? 0.26 : 0), 2.05 + (i == 2 ? 0.16 : i * 0.32)), w(-0.75, 0.16 + (i == 2 ? 0.26 : 0), 2.10 + (i == 2 ? 0.16 : i * 0.32)), 0.155, charred(0.35 + 0.2 * i, 9 + i));
                }
                break;
            case 4:
                // The anvil on its block has seen worse fires.
                r.capsule(w(0.5, 0, 2.15), w(0.5, 0.42, 2.15), 0.21, charred(0.5, 3));
                box(0.5, 0.52, 2.15, 0.12, 0.09, 0.09, IRONWORK);
                box(0.5, 0.66, 2.15, 0.27, 0.055, 0.105, IRONWORK.shade(1.25));
                r.capsule(w(0.76, 0.67, 2.15), w(1.02, 0.69, 2.15), 0.070, 0.015, IRONWORK.shade(1.25));
                box(-0.9, 0.62, -0.5, 0.52, 0.42, 0.42, sooty(stone(0x7A6E64, 0.24), 0.8, 0.85, 4));
                box(-0.9, 1.05, -0.5, 0.34, 0.02, 0.26, Mat.of(0x15110E));
                for (int i = 0; i < 4; i++) {
                    r.capsule(w(1.35 + i * 0.09, 0.04, 2.0), w(1.45 + i * 0.05, 0.04, 2.55), 0.018, Mat.metal(0x6A5A50));
                }
                break;
            case 0:
            default:
                // Grain, scorched on the heap and golden under it.
                Mat grain = sooty(Mat.paint((x, y, z, nx, ny, nz, out) -> set(out, 0xD0A448, 0.72 + 0.5 * noise(x * 38, y * 38, z * 38))), 0.62, 0.95, 12);
                r.ellipsoid(w(0.55, 0.16, 1.35), wd(0.95, 0, 0), wd(0, 0.44, 0), wd(0, 0, 0.85), grain);
                for (int i = 0; i < 2; i++) {
                    r.ellipsoid(w(-0.9 - i * 0.5, 0.17, 2.1 + i * 0.12), wd(0.24, 0, 0.05), wd(0, 0.17, 0), wd(0, 0, 0.19), sooty(L_SACK, 0.24, 0.8, 14 + i));
                }
                break;
        }
    }

    // ------------------------------------------------------------- centres

    /** Pictures to a turn of the well's crank; the first turn with the bucket empty, then with it down, then full. */
    public static final int CRANK_TURN = 20, WELL_FRAMES = CRANK_TURN * 3;
    /** The crank, in the well's own axes: how far out its handle is, the height of the axle, the reach of the arm. */
    private static final double CRANK_OUT = -0.98, AXLE = 1.30, CRANK = 0.25;
    /** The way someone faces who turns it. */
    public static final int WELL_FACES = 1;

    /** Where to stand to turn the crank of a well drawn so large, as an offset in the world: {x, z}. */
    public static double[] wellSide(double size, double figure) {
        V f = View.facing(WELL_FACES), l = V.UP.cross(f).norm(), at = l.mul(CRANK_OUT * size).add(f, -Figure.CRANK_AHEAD * figure);
        return new double[]{at.x, at.z};
    }

    /** @param frame of {@link #WELL_FRAMES}: the crank goes round one way as the bucket is let down */
    public static void well(Raster r, int frame) {
        double round = 2 * Math.PI * (frame % CRANK_TURN) / CRANK_TURN, let = frame % CRANK_TURN / (double) CRANK_TURN;
        boolean down = frame / CRANK_TURN == 1;
        Structures s = new Structures(r, yaw(1));
        r.ink = 0.55;
        Mat st = stone(0x8E877C, 0.28);
        double ro = 0.78, ri = 0.58, h = 0.72;
        // Flags laid round it, worn hollow, grass between them.
        for (int i = 0; i < 17; i++) {
            double a = i * 2 * Math.PI / 17, d = 1.02 + 0.09 * hash(i, 1, 141);
            r.ellipsoid(s.w(d * Math.cos(a), 0.0, d * Math.sin(a)), s.wd(0.19 * Math.cos(a), 0, 0.19 * Math.sin(a)), s.wd(0, 0.045, 0),
                    s.wd(-0.17 * Math.sin(a), 0, 0.17 * Math.cos(a)), Mat.of(0x9A9486).shade(0.80 + 0.30 * hash(i, 2, 141)).as(Mat.Grain.HIDE));
            for (int k = 0; k < 3; k++) {
                double b = a + 0.18 + 0.03 * k, g = 0.84 + 0.12 * hash(i, k, 143);
                r.capsule(s.w(g * Math.cos(b), 0.0, g * Math.sin(b)), s.w((g + 0.04) * Math.cos(b), 0.12 + 0.06 * hash(k, i, 143), (g + 0.04) * Math.sin(b)), 0.012, 0.004, Mat.of(k == 1 ? 0x7E9A48 : 0x5E7C38));
            }
        }
        s.drum(0, 0, 0, ro, ro - 0.02, h - 0.10, 0, false, st, null);
        int n = 13;
        for (int i = 0; i < n; i++) {
            // The coping: a ring of single stones, each worn its own way.
            double a0 = 2 * Math.PI * (i + 0.05) / n, a1 = 2 * Math.PI * (i + 0.95) / n, top = h + 0.025 * hash(i, 1, 145);
            Mat m = Mat.of(0xA8A294).shade(0.84 + 0.26 * hash(i, 2, 145)).as(Mat.Grain.HIDE);
            double o = ro + 0.055, in = ri - 0.02;
            s.turned(0, 0, h - 0.11, o, top, o, a0, a1, m);
            s.turned(0, 0, h - 0.50, in, top, in, a0, a1, Mat.of(0x4A443C));
            V p = V.of(Math.cos(a0), 0, Math.sin(a0)), q = V.of(Math.cos(a1), 0, Math.sin(a1)), up = V.of(0, top, 0);
            s.quad(p.mul(o).add(up), q.mul(o).add(up), q.mul(in).add(up), p.mul(in).add(up), m.shade(1.08));
        }
        r.ellipsoid(s.w(0, h - 0.30, 0), s.wd(ri, 0, 0), s.wd(0, 0.01, 0), s.wd(0, 0, ri), WATER.shine(0.6));
        s.band(0.05, h - 0.285, 0.04, 0.20, 0.006, Mat.of(0x7E9CAC));
        // Posts with knees, a windlass with its crank, the rope wound on it.
        for (int e = -1; e <= 1; e += 2) {
            s.box(e * 0.70, 0.98, 0, 0.055, 0.78, 0.065, BEAM);
            for (int k = -1; k <= 1; k += 2) {
                r.capsule(s.w(e * 0.70, 1.36, 0), s.w(e * 0.70, 1.70, k * 0.34), 0.034, BEAM);
            }
            r.sphere(s.w(e * 0.77, AXLE, 0), 0.040, IRONWORK);
        }
        r.capsule(s.w(-0.60, AXLE, 0), s.w(0.60, AXLE, 0), 0.075, Mat.of(0x8A6440).as(Mat.Grain.TIMBER));
        for (int k = 0; k < 6; k++) {
            // Staves let into the drum, so that one sees it turn.
            double a = k * Math.PI / 3 + round;
            r.capsule(s.w(-0.52, AXLE + 0.074 * Math.cos(a), 0.074 * Math.sin(a)), s.w(0.52, AXLE + 0.074 * Math.cos(a), 0.074 * Math.sin(a)), 0.014, Mat.of(k % 2 == 0 ? 0x5E4228 : 0xA47C50));
        }
        double hy = AXLE + CRANK * Math.cos(round), hz = CRANK * Math.sin(round);
        r.capsule(s.w(-0.60, AXLE, 0), s.w(CRANK_OUT + 0.08, AXLE, 0), 0.022, IRONWORK);
        r.capsule(s.w(CRANK_OUT + 0.08, AXLE, 0), s.w(CRANK_OUT + 0.08, hy, hz), 0.020, IRONWORK);
        r.capsule(s.w(CRANK_OUT + 0.08, hy, hz), s.w(CRANK_OUT - 0.09, hy, hz), 0.028, POLE);
        for (int k = 0; k < 9; k++) {
            hoop(r, s.w(-0.10 + 0.032 * k, 1.30, 0), s.wd(0.012, 0.088, 0), s.wd(0, 0, 0.088), 0.015, 12, ROPE.shade(0.88 + 0.06 * (k % 3)));
        }
        double hangs = down ? -0.4 : 0.70 - 1.10 * let;
        r.capsule(s.w(0.04, AXLE, 0.088), s.w(0.04, Math.max(0.42, hangs + 0.32), 0.03), 0.011, ROPE);
        if (hangs > 0.02) {
            s.bucket(0.04, hangs, 0.02, 1.0, frame >= CRANK_TURN * 2);
        }
        s.bucket(-1.02, 0.03, 0.74, 1.15, true);
        s.bucket(0.72, 0.03, 0.98, 1.05, false);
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
        Mat plank = Mat.of(0x7E5A36).as(Mat.Grain.TIMBER), wet = Mat.of(0x4E3E2A).as(Mat.Grain.TIMBER), dark = Mat.of(0x3A2818);
        Mat st = stone(0x8E877C, 0.28);
        // Stone footing, timber house.
        s.box(0, 0.25, 0, 1.25, 0.25, 1.05, st);
        s.box(0, 1.2, -0.1, 1.15, 0.75, 0.9, planks(0x8A6238, 0.15));
        for (int i = 0; i < 4; i++) {
            s.box((i & 1) == 0 ? -1.15 : 1.15, 1.2, (i & 2) == 0 ? -1.0 : 0.80, 0.07, 0.75, 0.07, BEAM);
        }
        for (int e = -1; e <= 1; e += 2) {
            s.box(0, 0.55, e < 0 ? -1.0 : 0.80, 1.20, 0.055, 0.045, BEAM);
            s.box(0, 1.32, e < 0 ? -1.0 : 0.80, 1.15, 0.040, 0.035, BEAM);
            s.box(e * 1.15, 0.55, -0.1, 0.045, 0.055, 0.92, BEAM);
            s.box(e * 1.15, 1.32, -0.1, 0.035, 0.040, 0.90, BEAM);
            r.capsule(s.w(e * 1.17, 0.62, -0.92), s.w(e * 1.17, 1.28, -0.30), 0.036, BEAM);
            r.capsule(s.w(e * 1.17, 0.62, 0.72), s.w(e * 1.17, 1.28, 0.10), 0.036, BEAM);
            // A window in each end, shuttered.
            s.box(e * 1.155, 1.62, -0.1, 0.012, 0.15, 0.15, GLASS);
            s.box(e * 1.175, 1.62, -0.1, 0.014, 0.15, 0.014, BEAM);
            s.box(e * 1.175, 1.62, -0.1, 0.014, 0.014, 0.15, BEAM);
            s.box(e * 1.18, 1.45, -0.1, 0.035, 0.022, 0.19, BEAM);
            for (int k = -1; k <= 1; k += 2) {
                s.box(e * 1.175, 1.62, -0.1 + k * 0.245, 0.018, 0.165, 0.080, SHUTTER);
            }
        }
        // The door side, away from the river: boards, straps, a step, sacks by it, an old stone leaned on the wall.
        s.box(0, 0.98, -1.02, 0.31, 0.46, 0.02, planks(0x5E3E24, 0.12));
        for (int k = 0; k < 2; k++) {
            s.box(0, 0.74 + 0.46 * k, -1.045, 0.26, 0.024, 0.010, IRONWORK);
        }
        for (int e = -1; e <= 1; e += 2) {
            s.box(e * 0.35, 0.98, -1.03, 0.045, 0.50, 0.04, BEAM);
        }
        s.box(0, 1.47, -1.03, 0.42, 0.045, 0.05, BEAM);
        s.box(0, 0.32, -1.18, 0.40, 0.09, 0.14, stone(0x9A9284, 0.5));
        s.box(0, 0.12, -1.34, 0.46, 0.12, 0.18, stone(0x9A9284, 0.5));
        s.box(0.74, 1.10, -1.01, 0.17, 0.17, 0.02, dark);
        s.sack(-0.72, 0, -1.30, 0.95, 0xD8CCB0);
        s.sack(-1.05, 0, -1.22, 0.85, 0xCABC9C);
        r.ellipsoid(s.w(1.0, 0.36, -1.18), s.wd(0.36, 0, 0), s.wd(0, 0.35, 0.09), s.wd(0, -0.02, 0.075), Mat.of(0xA49C8E).as(Mat.Grain.HIDE));
        r.sphere(s.w(1.0, 0.36, -1.25), 0.060, DARK);
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4;
            r.capsule(s.w(1.0 + 0.09 * Math.cos(a), 0.36 + 0.09 * Math.sin(a), -1.262 + 0.02 * Math.sin(a)), s.w(1.0 + 0.29 * Math.cos(a + 0.3), 0.36 + 0.29 * Math.sin(a + 0.3), -1.215 + 0.07 * Math.sin(a)), 0.009, Mat.of(0x6A6458));
        }
        s.roofGable(1.4, 1.15, 1.95, 1.05, thatch(0xA88A50, 0), true);
        // The axle of the wheel comes through the wall.
        r.capsule(s.w(0, 1.05, 0.7), s.w(0, 1.05, 1.24), 0.075, dark);
        hoop(r, s.w(0, 1.05, 0.92), s.wd(0.085, 0, 0), s.wd(0, 0.085, 0), 0.015, 14, IRONWORK);
    }

    /** Pictures of the mill wheel until it looks as it did, and how many of those there are to a full turn. */
    public static final int WHEEL_TURNS = 16, WHEEL_ALIKE = 8;
    /** How far out from the middle of the mill the wheel stands. */
    public static final double WHEEL_OUT = 1.6;

    /** The wheel of a mill by itself: out over the water on the river side, a picture for each part of its turn. */
    public static void millWheel(Raster r, int orientation, int turn) {
        Structures s = new Structures(r, yaw(orientation));
        r.ink = 0.5;
        Mat plank = Mat.of(0x7E5A36).as(Mat.Grain.TIMBER), wet = Mat.of(0x4E3E2A).as(Mat.Grain.TIMBER), dark = Mat.of(0x3A2818);
        double cz = WHEEL_OUT, cy = 1.05, rad = 1.2, round = 2 * Math.PI / WHEEL_ALIKE * turn / WHEEL_TURNS;
        r.capsule(s.w(0, cy, 1.24), s.w(0, cy, cz + 0.25), 0.075, dark);
        for (double z : new double[]{cz - 0.36, cz + 0.36}) {
            hoop(r, s.w(0, cy, z), s.wd(0.085, 0, 0), s.wd(0, 0.085, 0), 0.015, 14, IRONWORK);
        }
        int spokes = WHEEL_ALIKE, paddles = 16, rim = 32;
        for (int k = -1; k <= 1; k += 2) {
            double zz = cz + k * 0.32;
            for (int i = 0; i < spokes; i++) {
                double a = 2 * Math.PI * i / spokes + round;
                r.capsule(s.w(0, cy, zz), s.w(Math.cos(a) * rad, cy + Math.sin(a) * rad, zz), 0.032, plank);
            }
            // The shrouds, in lengths, bolted where they meet; dark where they go through the water.
            for (int i = 0; i < rim; i++) {
                double a0 = 2 * Math.PI * i / rim + round, a1 = 2 * Math.PI * (i + 1) / rim + round;
                // Alike every eighth of the way round, or the last picture would not run into the first.
                Mat m = wetted(a0, plank.shade(0.90 + 0.18 * hash(i % 4 / 2, k, 233)), wet);
                for (double q : new double[]{rad * 0.90, rad}) {
                    r.capsule(s.w(Math.cos(a0) * q, cy + Math.sin(a0) * q, zz), s.w(Math.cos(a1) * q, cy + Math.sin(a1) * q, zz), 0.040, m);
                }
                if (i % 4 == 0) {
                    r.sphere(s.w(Math.cos(a0) * rad * 0.95, cy + Math.sin(a0) * rad * 0.95, zz + k * 0.045), 0.022, IRONWORK);
                }
            }
        }
        for (int i = 0; i < paddles; i++) {
            // The wheel turns about the axle, which runs along local z.
            double a = 2 * Math.PI * i / paddles + round, c = Math.cos(a), sn = Math.sin(a);
            Mat m = wetted(a, plank.shade(0.84 + 0.28 * hash(i % 2, 1, 235)), wet);
            r.box(s.w(c * rad * 0.99, cy + sn * rad * 0.99, cz), s.wd(c * 0.15, sn * 0.15, 0), s.wd(-sn * 0.022, c * 0.022, 0), s.wd(0, 0, 0.33), m);
            // Weed trailing from it, and on the way up the water running off.
            for (int k = 0; k < 3; k++) {
                double z = cz - 0.22 + 0.20 * k + 0.05 * hash(i % 2, k, 237);
                V at = s.w(c * rad * 1.10, cy + sn * rad * 1.10, z);
                r.capsule(at, at.add(V.UP, -0.10 - 0.07 * hash(k, i % 2, 239)), 0.020, 0.007, Mat.of(k == 1 ? 0x6A8A3C : 0x4A6A34));
                double drips = rises(a);
                if (drips > 0.05) {
                    r.capsule(at.add(V.UP, -0.10), at.add(V.UP, -0.10 - 0.34 * drips), 0.012, 0.005, Mat.of(0xB8D0DC).shine(0.6));
                }
            }
        }
    }

    /** How wet what is so far round the wheel still is: out of the water it dries as it goes up and over. */
    private static Mat wetted(double a, Mat dry, Mat wet) {
        return Math.sin(a) < -0.35 || rises(a) > 0.35 ? wet : dry;
    }

    /** 1 just out of the water, on the side that comes up, .. 0 at the top; 0 on the side that goes down. */
    private static double rises(double a) {
        return Math.cos(a) <= 0 ? 0 : Math.max(0, Math.min(1, (0.55 - Math.sin(a)) / 1.2));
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
            // Courses still standing on it here and there, stones lying under them, ivy over the face.
            for (int k = 0; k < 6; k++) {
                double t = -0.85 + 0.34 * k, up = 0.10 + 0.22 * hash(i, k, 251);
                if (hash(i, k, 253) > 0.45) {
                    r.box(s.w(c.x + along.x * t, h + up / 2, c.z + along.z * t), s.wd(along.x * 0.16, 0, along.z * 0.16), s.wd(0, up / 2, 0), s.wd(out.x * 0.9, 0, out.z * 0.9), wall);
                }
                V lies = c.add(along.mul(t)).add(out.mul(1.6 + 1.2 * hash(i, k, 255)));
                double q = 0.08 + 0.09 * hash(i, k, 257), turn = 3.1 * hash(k, i, 259);
                r.box(s.w(lies.x, q * 0.6, lies.z), s.wd(q * 1.4 * Math.cos(turn), 0, q * 1.4 * Math.sin(turn)), s.wd(0, q * 0.8, 0), s.wd(-q * Math.sin(turn), 0, q * Math.cos(turn)), Mat.of(0x928C7E).shade(0.80 + 0.32 * hash(i, k, 261)).as(Mat.Grain.HIDE));
            }
            for (int k = 0; k < (i % 3 == 0 ? 90 : 26); k++) {
                double t = -0.9 + 1.8 * hash(i, k, 263), y = (h + 0.10) * hash(i, k, 265), side = k % 2 == 0 ? 1.04 : -1.04;
                V at = c.add(along.mul(t)).add(out.mul(side));
                r.ellipsoid(s.w(at.x, y, at.z), s.wd(0.060, 0, 0), s.wd(0, 0.055, 0), s.wd(0, 0, 0.060), Mat.of(k % 3 == 0 ? 0x708C40 : k % 3 == 1 ? 0x3E5A2A : 0x4E6C32));
            }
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
            r.box(s.w(Math.cos(a) * d, sz * 0.5, Math.sin(a) * d), s.wd(sz * Math.cos(a * 3), sz * 0.16, sz * Math.sin(a * 3)), s.wd(0, sz * 0.62, 0), s.wd(-sz * 0.74 * Math.sin(a * 3), 0, sz * 0.74 * Math.cos(a * 3)), wall);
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
        Mat timber = Mat.of(0x6E4C2C).as(Mat.Grain.TIMBER);
        Mat stake = Mat.of(0x80603A).as(Mat.Grain.TIMBER);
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
                r.box(s.w(c), s.wd(along.x * 0.9, 0, along.z * 0.9), s.wd(0, 1.1, 0), s.wd(out.x * 0.5, 0, out.z * 0.5), planks(0x7A5430, 0.18));
                for (int q = 0; q < 3; q++) {
                    r.box(s.w(c.x, 0.40 + 0.70 * q, c.z), s.wd(along.x * 0.88, 0, along.z * 0.88), s.wd(0, 0.055, 0), s.wd(out.x * 0.62, 0, out.z * 0.62), IRONWORK);
                }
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
                r.capsule(s.w(p.x, stoneH, p.z), s.w(p.x, top - 0.14, p.z), 0.12, 0.115, stake.shade(0.84 + 0.30 * hash(i, k, 267)));
                hewn(r, s.w(p.x, top - 0.14, p.z), V.UP, 0.117, 0.26, i * 5 + k);
            }
            for (int e = -1; e <= 1; e += 2) {
                V a = c.add(along.mul(-0.95)).add(out.mul(e * 0.40)), b = c.add(along.mul(0.95)).add(out.mul(e * 0.40));
                double y = stoneH + (gap < 0.4 ? 0.95 : 0.22);
                r.capsule(s.w(a.x, y, a.z), s.w(b.x, y, b.z), 0.036, LASHING);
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
        // The side that is seen: a door between dressed jambs, slits, a string course, a lord's shield over the way in.
        s.quad(V.of(-0.42, 0, k + 0.315), V.of(0.42, 0, k + 0.315), V.of(0.42, 1.45, k + 0.315), V.of(-0.42, 1.45, k + 0.315), planks(0x6A4628, 0.14));
        s.doorway(0, 0.02, 1.45, 0.42, k + 0.315);
        for (int e = -1; e <= 1; e += 2) {
            s.window(e * 1.05, 2.30, k + 0.31);
            s.sideWindow(k + 0.31, 1.75, e * 0.75);
            s.box(0, 1.72, e * (k + 0.02), k + 0.36, 0.05, 0.34, stone(0xA09A8C, 0.4));
            s.box(e * (k + 0.02), 1.72, 0, 0.34, 0.05, k + 0.36, stone(0xA09A8C, 0.4));
        }
        r.ellipsoid(s.w(0, 2.35, k + 0.35), s.wd(0.25, 0, 0), s.wd(0, 0.31, 0), s.wd(0, 0, 0.05), GOLD);
        r.ellipsoid(s.w(0, 2.35, k + 0.37), s.wd(0.21, 0, 0), s.wd(0, 0.27, 0), s.wd(0, 0, 0.05), Mat.of(0x8A2A28));
        s.roofGable(k + 0.5, k + 0.5, 3.2, 1.6, thatch(0x7A6040, 0), true);
        // Timber and firewood stacked in the yard.
        for (int i = 0; i < 4; i++) {
            r.capsule(s.w(3.0, 0.18 + i * 0.05, -1.5 + i * 0.35), s.w(4.3, 0.18 + i * 0.05, -1.2 + i * 0.35), 0.16, timber);
            s.sawnEnd(4.45, 0.18 + i * 0.05, -1.17 + i * 0.35, 0.13, true, i);
        }
    }

    /** A ring of standing stones, some leaning, one fallen, and a flat altar stone. */
    public static void stones(Raster r) {
        Structures s = new Structures(r, yaw(1));
        r.ink = 0.55;
        int n = 11;
        double rad = 3.4;
        for (int i = 0; i < n; i++) {
            double a = 2 * Math.PI * i / n;
            double h = 1.3 + hash(i * 17 + 3) * 1.1;
            double lean = (hash(i * 5 + 9) - 0.5) * 0.35;
            V out = V.of(Math.cos(a), 0, Math.sin(a)), tangent = V.of(-Math.sin(a), 0, Math.cos(a));
            if (i == 4) {
                // Fallen: lying in the grass where it toppled outwards.
                s.menhir(out.mul(rad + 1.0 - h * 0.5).add(V.UP, 0.24), out, tangent, V.UP, h, 0.37, 0.24, i);
                continue;
            }
            V up = V.of(out.x * lean, 1, out.z * lean).norm();
            s.menhir(out.mul(rad).add(V.UP, -0.05), up, tangent, out, h, 0.40, 0.24, i);
            // Grass round the foot of it, and a chip or two.
            for (int k = 0; k < 14; k++) {
                double b = k * 2 * Math.PI / 14;
                V foot = out.mul(rad).add(tangent, 0.44 * Math.cos(b)).add(out, 0.29 * Math.sin(b)), tip = foot.add(V.UP, 0.12 + 0.12 * hash(i, k, 241)).add(tangent, 0.06 * Math.cos(b)).add(out, 0.05 * Math.sin(b));
                r.capsule(s.w(foot), s.w(tip), 0.015, 0.004, Mat.of(k % 3 == 0 ? 0x86A04E : k % 3 == 1 ? 0x5E7E38 : 0x6E8E42));
            }
        }
        // The altar stone in the middle, on two others; offerings on it.
        for (int e = -1; e <= 1; e += 2) {
            s.menhir(V.of(e * 0.58, -0.05, 0), V.UP, V.of(0, 0, 1), V.of(1, 0, 0), 0.38, 0.40, 0.17, 20 + e);
        }
        s.menhir(V.of(-0.98, 0.40, 0), V.of(1, 0, 0), V.of(0, 0, 1), V.UP, 1.96, 0.54, 0.13, 30);
        s.drum(0.25, 0.51, 0.08, 0.075, 0.12, 0.08, 0.01, false, Mat.of(0x9A5A38).as(Mat.Grain.HIDE), Mat.of(0x5A1E1A));
        for (int i = 0; i < 9; i++) {
            double x = -0.42 + 0.36 * hash(i, 1, 243), z = -0.12 + 0.34 * hash(i, 2, 243);
            r.capsule(s.w(x, 0.52, z), s.w(x + 0.13, 0.54, z + 0.06), 0.008, Mat.of(0x5C7C3A));
            r.sphere(s.w(x + 0.14, 0.55, z + 0.065), 0.026, Mat.of(new int[]{0xE8C848, 0xC84038, 0xE8E4DC, 0x8A58B0}[i & 3]));
        }
    }

    /** Weathered stone: pitted, streaked by the rain, grey and orange lichen in rounds on it, moss on what looks up. */
    private static final Mat LICHENED = Mat.paint((x, y, z, nx, ny, nz, out) -> {
        double u = along(x, z, nx, nz), v = Math.abs(ny) > 0.8 ? z : y;
        double coarse = noise(u * 4, v * 3, 3), fine = noise(u * 23, v * 23, 5), pit = noise(u * 38, v * 38, 9);
        set(out, 0x8E8B82, (0.76 + 0.24 * coarse + 0.16 * fine) * (pit > 0.78 ? 0.74 : 1));
        mix(out, 0x5E5C56, 0.45 * smooth((noise(u * 9, y * 0.8, 13) - 0.56) * 6));
        mix(out, 0xBCC0A8, 0.60 * smooth((noise(u * 6 + 3, v * 6, 17) - 0.68) * 9));
        mix(out, 0xC08A3A, 0.55 * smooth((noise(u * 8 + 7, v * 8, 19) - 0.76) * 9));
        mix(out, 0x64783A, 0.70 * smooth((ny - 0.35) * 1.6) * smooth((fine + coarse - 0.75) * 3));
        mix(out, 0x5A6A38, 0.45 * smooth(1 - y / 0.35));
    });

    /** A rough stone from its foot along {@code up}: eight-sided, no two sides alike, broken off at the top. */
    private void menhir(V foot, V up, V wide, V deep, double tall, double hw, double hd, int salt) {
        int n = 9, rows = 5;
        V[][] p = new V[rows + 1][n];
        for (int k = 0; k <= rows; k++) {
            double t = k / (double) rows, slim = 1.04 - 0.30 * t * t - (k == rows ? 0.16 : 0);
            for (int i = 0; i < n; i++) {
                double a = i * 2 * Math.PI / n, c = Math.cos(a), q = Math.sin(a), sq = 1 / Math.max(Math.abs(c), Math.abs(q));
                double k1 = (0.55 + 0.45 * sq) * slim * (0.90 + 0.20 * hash(i, k, 247 + salt));
                p[k][i] = foot.add(up, tall * t + (k == rows ? tall * 0.09 * (hash(i, salt, 249) - 0.5) : 0)).add(wide, c * hw * k1).add(deep, q * hd * k1);
            }
        }
        for (int k = 0; k < rows; k++) {
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n;
                tri(p[k][i], p[k][j], p[k + 1][j], LICHENED);
                tri(p[k][i], p[k + 1][j], p[k + 1][i], LICHENED);
            }
        }
        V top = foot.add(up, tall * 1.04);
        for (int i = 0; i < n; i++) {
            tri(p[rows][i], p[rows][(i + 1) % n], top, LICHENED);
        }
    }

    /**
     * A beacon: a ring of stones on a hilltop with a tall post in the middle
     * and logs leaned against it - none, half a pyre, or all of it.
     */
    public static void beacon(Raster r, int stage) {
        Structures s = new Structures(r, yaw(1));
        r.ink = 0.55;
        for (int i = 0; i < 17; i++) {
            double a = 2 * Math.PI * i / 17, w = 0.19 + 0.07 * hash(i * 5 + 3);
            s.crag(V.of(Math.cos(a) * 1.35, 0.09, Math.sin(a) * 1.35), w, 0.16 + 0.06 * hash(i * 3 + 1), w * 0.9, LICHENED, i % 7);
            if (i % 2 == 0) {
                s.crag(V.of(Math.cos(a + 0.18) * 1.33, 0.27, Math.sin(a + 0.18) * 1.33), w * 0.72, 0.11, w * 0.70, LICHENED, i % 5 + 8);
            }
        }
        // Old ash inside the ring.
        r.ellipsoid(s.w(0, 0.02, 0), s.wd(1.15, 0, 0), s.wd(0, 0.04, 0), s.wd(0, 0, 1.15), ASH);
        for (int i = 0; i < 40; i++) {
            double a = i * 2.39996, q = 1.08 * Math.sqrt((i + 0.5) / 40);
            r.ellipsoid(s.w(q * Math.cos(a), 0.05, q * Math.sin(a)), s.wd(0.05 + 0.04 * hash(i, 1, 313), 0, 0), s.wd(0, 0.03, 0), s.wd(0, 0, 0.05), i % 3 == 0 ? CHAR : i % 3 == 1 ? ASH.shade(1.25) : ASH.shade(0.8));
        }
        // The post, with pegs to climb by, wedged at the foot, an iron basket on top for a watch fire.
        r.capsule(s.w(0, 0, 0), s.w(0, 2.7, 0), 0.07, POLE);
        for (int i = 0; i < 8; i++) {
            double e = i % 2 == 0 ? 1 : -1;
            r.capsule(s.w(-e * 0.02, 0.45 + 0.27 * i, 0.03), s.w(e * 0.19, 0.47 + 0.27 * i, 0.05), 0.020, POLE);
        }
        s.band(0, 2.64, 0, 0.115, 0.014, IRONWORK);
        s.band(0, 2.88, 0, 0.165, 0.016, IRONWORK);
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            r.capsule(s.w(0.10 * Math.cos(a), 2.62, 0.10 * Math.sin(a)), s.w(0.17 * Math.cos(a), 2.92, 0.17 * Math.sin(a)), 0.012, IRONWORK);
            r.capsule(s.w(0.09 * Math.cos(a * 2.4), 2.68, 0.09 * Math.sin(a * 2.4)), s.w(0.09 * Math.cos(a * 2.4 + 2), 2.82, 0.09 * Math.sin(a * 2.4 + 2)), 0.026, i % 2 == 0 ? CHAR : BEAM);
        }
        Mat[] logs = {Mat.of(0x7A5636).as(Mat.Grain.TIMBER), Mat.of(0x8A6440).as(Mat.Grain.TIMBER), Mat.of(0x684628).as(Mat.Grain.TIMBER)};
        int n = stage == 0 ? 0 : stage == 1 ? 7 : 15;
        for (int i = 0; i < n; i++) {
            double a = i * 2.39996;
            double foot = 0.75 + 0.22 * hash(i * 7 + 5);
            double top = (stage == 1 ? 1.35 : 2.05) + 0.35 * hash(i * 11 + 2);
            r.capsule(s.w(Math.cos(a) * foot, 0.06, Math.sin(a) * foot),
                    s.w(Math.cos(a) * 0.09, top, Math.sin(a) * 0.09), 0.085, logs[i % 3]);
            // The butt of it, sawn; a stub or two of branches left.
            V foot0 = V.of(Math.cos(a) * foot, 0.06, Math.sin(a) * foot), head = V.of(Math.cos(a) * 0.09, top, Math.sin(a) * 0.09), way = head.sub(foot0).norm();
            r.ellipsoid(s.w(head.add(way, 0.075)), s.w(way.cross(V.of(0, 0, 1)).norm().mul(0.070)), s.w(way.cross(way.cross(V.of(0, 0, 1))).norm().mul(0.070)), s.w(way.mul(0.018)), Mat.of(0xCBA068));
            for (int k = 0; k < 2; k++) {
                V at = foot0.lerp(head, 0.30 + 0.34 * k), off = V.of(Math.cos(a + 0.8 - 1.6 * k), 0.5, Math.sin(a + 0.8 - 1.6 * k)).norm();
                r.capsule(s.w(at.add(off, 0.06)), s.w(at.add(off, 0.15)), 0.026, 0.020, logs[i % 3]);
            }
        }
        if (stage == 2) {
            // Brushwood at the foot, and a rope to hold it all together.
            for (int i = 0; i < 150; i++) {
                double a = i * 2.39996, d = 0.80 + 0.20 * hash(i, 1, 315), up = 0.02 + 0.30 * hash(i, 2, 315), b = a + 1.2 + 0.8 * hash(i, 3, 315);
                V at = V.of(Math.cos(a) * d, up, Math.sin(a) * d);
                r.capsule(s.w(at), s.w(at.add(V.of(0.17 * Math.cos(b), 0.05 + 0.13 * hash(i, 4, 315), 0.17 * Math.sin(b)))), 0.013, 0.005, Mat.of(i % 4 == 0 ? 0x6E6A34 : i % 4 == 1 ? 0x5A4228 : i % 4 == 2 ? 0x7E5E38 : 0x4C5A2A));
            }
            s.cask(1.12, 0, 1.05, 0.13, 0.30, Mat.of(0x15110E));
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
        Mat plank = Mat.of(0x8A6440).as(Mat.Grain.TIMBER), cloth = Mat.of(0xE2D8BE).as(Mat.Grain.CLOTH);
        Mat dye = Mat.of(dyes[k]).as(Mat.Grain.CLOTH);
        for (int e = -1; e <= 1; e += 2) {
            r.capsule(w(x + e * 1.05, 0, z - 0.65), w(x + e * 1.05, 2.08, z - 0.65), 0.045, POLE);
            r.capsule(w(x + e * 1.05, 0, z + 0.65), w(x + e * 1.05, 1.64, z + 0.65), 0.045, POLE);
            r.capsule(w(x + e * 1.05, 2.02, z - 0.65), w(x + e * 1.05, 1.62, z + 0.65), 0.030, POLE);
            for (int q = -1; q <= 1; q += 2) {
                r.capsule(w(x + e * 0.75, 0.02, z + 0.1 + q * 0.34), w(x + e * 0.75, 0.70, z + 0.1 + q * 0.14), 0.032, plank);
            }
            r.capsule(w(x + e * 0.75, 0.30, z - 0.14), w(x + e * 0.75, 0.30, z + 0.34), 0.024, plank);
        }
        r.capsule(w(x - 1.12, 2.06, z - 0.65), w(x + 1.12, 2.06, z - 0.65), 0.034, POLE);
        r.capsule(w(x - 1.12, 1.62, z + 0.65), w(x + 1.12, 1.62, z + 0.65), 0.034, POLE);
        // The counter, five boards, and a cloth hung down before it.
        for (int i = 0; i < 5; i++) {
            box(x, 0.76, z - 0.26 + i * 0.18, 1.0, 0.030, 0.084, plank.shade(0.88 + 0.26 * hash(i, k, 153)));
        }
        for (int i = 0; i < 12; i++) {
            double x0 = x - 0.96 + i * 0.16, x1 = x0 + 0.16, f0 = 0.025 * Math.sin(i * 2.1), f1 = 0.025 * Math.sin((i + 1) * 2.1);
            quad(V.of(x0, 0.75, z + 0.555), V.of(x1, 0.75, z + 0.555), V.of(x1, 0.30, z + 0.58 + f1), V.of(x0, 0.30, z + 0.58 + f0), cloth.shade(0.80 + 0.14 * (i & 1)));
        }
        // The awning in nine strips, sagging between the rails, with a scalloped edge bound in a cord.
        for (int i = 0; i < 9; i++) {
            double x0 = x - 1.2 + i * 2.4 / 9, x1 = x0 + 2.4 / 9, mid = (x0 + x1) / 2;
            Mat m = i % 2 == 0 ? dye : cloth;
            V prev0 = null, prev1 = null;
            for (int j = 0; j <= 5; j++) {
                double q = j / 5.0, y = 2.13 - 0.52 * q - 0.10 * 4 * q * (1 - q) * 0.6;
                V a = V.of(x0, y, z - 0.8 + 1.7 * q), b = V.of(x1, y, z - 0.8 + 1.7 * q);
                if (prev0 != null) {
                    quad(prev0, a, b, prev1, m);
                }
                prev0 = a;
                prev1 = b;
            }
            for (int j = 0; j < 6; j++) {
                double a = Math.PI * j / 6, b = Math.PI * (j + 1) / 6, half = 1.2 / 9;
                V p = V.of(mid - half * Math.cos(a), 1.50 - 0.13 * Math.sin(a), z + 0.92), q = V.of(mid - half * Math.cos(b), 1.50 - 0.13 * Math.sin(b), z + 0.92);
                quad(V.of(p.x, 1.61, z + 0.9), V.of(q.x, 1.61, z + 0.9), q, p, m.shade(0.94));
                r.capsule(w(p), w(q), 0.011, Mat.of(0xD8B860));
            }
        }
        if (k == 0) {
            // Loaves scored on top, cheeses, a crate of apples, one of greens, sausages and onions hung up.
            for (int i = 0; i < 6; i++) {
                double gx = x - 0.80 + (i % 3) * 0.17, gz = z + 0.02 + (i / 3) * 0.24;
                Mat crust = Mat.of(i % 2 == 0 ? 0xB87E3C : 0xA86C30).as(Mat.Grain.HIDE);
                r.ellipsoid(w(gx, 0.84, gz), wd(0.075, 0, 0), wd(0, 0.060, 0), wd(0, 0, 0.105), crust);
                for (int c = -1; c <= 1; c++) {
                    r.capsule(w(gx - 0.035, 0.895 - 0.008 * Math.abs(c), gz + c * 0.045), w(gx + 0.035, 0.895 - 0.008 * Math.abs(c), gz + c * 0.045 + 0.02), 0.009, Mat.of(0xE4C68C));
                }
            }
            for (int i = 0; i < 3; i++) {
                double y = 0.79 + (i == 2 ? 0.09 : 0), gx = x - 0.20 + (i == 2 ? 0.08 : i * 0.17);
                drum(gx, y, z + 0.14, 0.088, 0.088, 0.085, 0.010, false, Mat.of(0xC88A30), Mat.of(0xE8C468));
            }
            quad(V.of(x - 0.18, 0.885, z + 0.24), V.of(x - 0.11, 0.885, z + 0.24), V.of(x - 0.11, 0.80, z + 0.245), V.of(x - 0.18, 0.80, z + 0.245), Mat.of(0xF0DC98));
            heap(x + 0.28, z + 0.13, new int[]{0xC03828, 0xB84A2C, 0xD8A03C, 0xA82C28}, 0.040);
            heap(x + 0.74, z + 0.13, new int[]{0x7E9A3C, 0x94AC50, 0x6A8834, 0xE0DCC0}, 0.052);
            for (int i = 0; i < 9; i++) {
                double gx = x - 0.80 + i * 0.19;
                for (int c = 0; c < 3; c++) {
                    if (i % 3 != 2) {
                        r.capsule(w(gx, 1.54 - 0.085 * c, z + 0.63), w(gx + 0.012, 1.49 - 0.085 * c, z + 0.64), 0.026, Mat.of(0x9A4632));
                    } else {
                        r.sphere(w(gx + 0.018 * (c - 1), 1.52 - 0.060 * c, z + 0.63), 0.034, Mat.of(0xC8924C));
                    }
                }
            }
        } else {
            // Bolts of cloth in rows, jugs and bowls, a pan or two hung up, a ribbon.
            int[] bolts = {0x4E7A4A, 0xB08A3A, 0x7A3A5A, 0x3A5A8C, 0xC8B898, 0xA84A34};
            for (int i = 0; i < 6; i++) {
                double gx = x - 0.80 + (i % 4) * 0.15 + (i > 3 ? 0.075 : 0), y = i > 3 ? 0.945 : 0.845;
                Mat m = Mat.of(bolts[i]).as(Mat.Grain.CLOTH);
                r.capsule(w(gx, y, z - 0.12), w(gx, y, z + 0.32), 0.062, m);
                for (double q : new double[]{0.030, 0.050}) {
                    hoop(r, w(gx, y, z + 0.380), wd(q, 0, 0), wd(0, q, 0), 0.006, 10, m.shade(0.62));
                }
            }
            for (int i = 0; i < 5; i++) {
                double gx = x - 0.02 + i * 0.20, gz = z + 0.02 + 0.22 * (i & 1);
                Mat clay = Mat.of(i % 3 == 0 ? 0xA8603A : i % 3 == 1 ? 0x6E7E5C : 0xC09868).as(Mat.Grain.HIDE).shine(0.3);
                drum(gx, 0.79, gz, 0.045, 0.036, 0.17, 0.042, false, clay, DARK);
                band(gx, 0.96, gz, 0.040, 0.012, clay.shade(1.12));
                band(gx, 0.88, gz, 0.080, 0.006, clay.shade(0.62));
                hoop(r, w(gx + 0.080, 0.90, gz), wd(0.032, 0, 0), wd(0, 0.042, 0), 0.010, 10, clay);
            }
            for (int i = 0; i < 4; i++) {
                double gx = x - 0.60 + i * 0.42;
                r.capsule(w(gx, 1.58, z + 0.63), w(gx, 1.42, z + 0.63), 0.009, IRONWORK);
                r.ellipsoid(w(gx, 1.35, z + 0.63), wd(0.078, 0, 0), wd(0, 0.078, 0), wd(0, 0, 0.022), Mat.metal(i % 2 == 0 ? 0xB87440 : 0x70767C));
            }
        }
    }

    /** A crate on the counter heaped with something round. */
    private void heap(double x, double z, int[] tones, double rad) {
        box(x, 0.825, z, 0.19, 0.045, 0.22, planks(0x9A7446, 0.09));
        box(x, 0.872, z, 0.165, 0.004, 0.195, DARK);
        for (int i = 0; i < 34; i++) {
            double a = i * 2.39996, q = Math.sqrt((i + 0.5) / 34);
            V at = w(x + 0.15 * q * Math.cos(a), 0.945 - 0.070 * q * q, z + 0.18 * q * Math.sin(a));
            r.sphere(at, rad * (0.88 + 0.2 * hash(i, 1, 157)), Mat.of(tones[(int) (hash(i, 2, 157) * 3.99)]).shine(0.2));
        }
    }

    /** A single stall, set up on the square of a village that does well by its market. */
    public static void stall(Raster r) {
        Structures s = new Structures(r, yaw(1));
        r.ink = 0.55;
        s.awning(0, 0, 0);
        s.sack(-0.92, 0, 1.10, 1.05, 0xC2AC7C);
        s.sack(-0.52, 0, 1.18, 0.90, 0xB49C6C);
        s.cask(1.02, 0, 1.05, 0.19, 0.50, Mat.of(0xA87C4C));
    }



    // ---------------------------------------------------- pieces of all kinds

    /** Flat round corners between two rings of points, lit as a round thing is. */
    private void turned(double x, double z, double y0, double r0, double y1, double r1, double a0, double a1, Mat m) {
        double c0 = Math.cos(a0), s0 = Math.sin(a0), c1 = Math.cos(a1), s1 = Math.sin(a1);
        double tilt = (r0 - r1) / Math.max(0.01, y1 - y0);
        V n0 = wd(c0, tilt, s0).norm(), n1 = wd(c1, tilt, s1).norm();
        V a = w(x + c0 * r0, y0, z + s0 * r0), b = w(x + c1 * r0, y0, z + s1 * r0), c = w(x + c1 * r1, y1, z + s1 * r1), d = w(x + c0 * r1, y1, z + s0 * r1);
        r.triangle(a, b, c, n0, n1, n1, m);
        r.triangle(a, c, d, n0, n1, n0, m);
    }

    /**
     * A round thing standing on its end, swelling by {@code belly} half way up.
     *
     * @param staved made of staves, no two of a tone
     * @param top    what is seen in the end of it, or null for nothing
     */
    private void drum(double x, double y, double z, double low, double high, double tall, double belly, boolean staved, Mat side, Mat top) {
        int n = 16, tiers = belly == 0 ? 1 : 4;
        for (int i = 0; i < n; i++) {
            double a0 = i * 2 * Math.PI / n, a1 = (i + 1) * 2 * Math.PI / n;
            Mat m = staved ? side.shade(0.80 + 0.34 * hash(i, 7, 83)) : side;
            for (int t = 0; t < tiers; t++) {
                double q0 = t / (double) tiers, q1 = (t + 1) / (double) tiers;
                turned(x, z, y + tall * q0, low + (high - low) * q0 + belly * 4 * q0 * (1 - q0),
                        y + tall * q1, low + (high - low) * q1 + belly * 4 * q1 * (1 - q1), a0, a1, m);
            }
            if (top != null) {
                tri(V.of(x, y + tall, z), V.of(x + Math.cos(a0) * high, y + tall, z + Math.sin(a0) * high),
                        V.of(x + Math.cos(a1) * high, y + tall, z + Math.sin(a1) * high), top);
            }
        }
    }

    /** A ring of rod about c, through c + a and c + b; the points are the baker's, not the building's. */
    private static void hoop(Raster r, V c, V a, V b, double thick, int n, Mat m) {
        for (int i = 0; i < n; i++) {
            double p = i * 2 * Math.PI / n, q = (i + 1) * 2 * Math.PI / n;
            r.capsule(c.add(a, Math.cos(p)).add(b, Math.sin(p)), c.add(a, Math.cos(q)).add(b, Math.sin(q)), thick, m);
        }
    }

    /** A hoop lying level. */
    private void band(double x, double y, double z, double rad, double thick, Mat m) {
        hoop(r, w(x, y, z), wd(rad, 0, 0), wd(0, 0, rad), thick, 16, m);
    }

    /** A cask on its end with iron round it; {@code top} is its lid, or what fills it. */
    private void cask(double x, double y, double z, double rad, double tall, Mat top) {
        drum(x, y, z, rad * 0.84, rad * 0.84, tall, rad * 0.16, true, Mat.of(0x8E663E).as(Mat.Grain.TIMBER), top);
        for (double q : new double[]{0.10, 0.32, 0.70, 0.92}) {
            band(x, y + tall * q, z, rad * (0.85 + 0.64 * q * (1 - q)), 0.013, IRONWORK);
        }
        band(x, y + tall, z, rad * 0.82, 0.016, BEAM);
    }

    /** A bucket with its bail. */
    private void bucket(double x, double y, double z, double k, boolean full) {
        drum(x, y, z, 0.095 * k, 0.125 * k, 0.21 * k, 0, true, Mat.of(0x9A7044).as(Mat.Grain.TIMBER), full ? WATER : DARK);
        band(x, y + 0.05 * k, z, 0.105 * k, 0.010, IRONWORK);
        band(x, y + 0.17 * k, z, 0.123 * k, 0.010, IRONWORK);
        for (int i = 0; i < 6; i++) {
            double a = i * Math.PI / 6, b = a + Math.PI / 6;
            r.capsule(w(x + 0.125 * k * Math.cos(a), y + (0.20 + 0.15 * Math.sin(a)) * k, z), w(x + 0.125 * k * Math.cos(b), y + (0.20 + 0.15 * Math.sin(b)) * k, z), 0.008, IRONWORK);
        }
    }

    /** A sack, tied at the neck, sagging where it stands. */
    private void sack(double x, double y, double z, double k, int rgb) {
        Mat m = Mat.of(rgb).as(Mat.Grain.CLOTH);
        r.ellipsoid(w(x, y + 0.15 * k, z), wd(0.21 * k, 0, 0), wd(0, 0.17 * k, 0), wd(0, 0, 0.18 * k), m.shade(0.95));
        r.ellipsoid(w(x, y + 0.27 * k, z), wd(0.17 * k, 0, 0), wd(0, 0.17 * k, 0), wd(0, 0, 0.145 * k), m);
        r.capsule(w(x, y + 0.40 * k, z), w(x, y + 0.45 * k, z), 0.055 * k, 0.048 * k, m.shade(0.9));
        band(x, y + 0.445 * k, z, 0.052 * k, 0.012, Mat.of(0x6E5636));
        for (int i = 0; i < 5; i++) {
            double a = i * 1.257;
            r.capsule(w(x, y + 0.46 * k, z), w(x + 0.075 * k * Math.cos(a), y + 0.53 * k, z + 0.075 * k * Math.sin(a)), 0.030 * k, 0.020 * k, m.shade(1.06));
        }
        // A seam down the front, and a miller's mark.
        r.capsule(w(x + 0.05 * k, y + 0.08 * k, z + 0.170 * k), w(x + 0.03 * k, y + 0.34 * k, z + 0.130 * k), 0.006, m.shade(0.62));
    }

    /** A rope or a line, hanging by {@code sag} in the middle. */
    private void line(V a, V b, double sag, double thick, Mat m) {
        V prev = a;
        int n = sag == 0 ? 1 : 7;
        for (int i = 1; i <= n; i++) {
            double t = i / (double) n;
            V at = a.lerp(b, t).add(V.UP, -4 * sag * t * (1 - t));
            r.capsule(w(prev), w(at), thick, m);
            prev = at;
        }
    }

    /** A sheaf stood on its butt, tied round the waist. */
    private void sheaf(double x, double y, double z, double tall) {
        for (int i = 0; i < 34; i++) {
            double a = i * 2.39996, q = Math.sqrt((i + 0.5) / 34), tone = 0.80 + 0.36 * hash(i, 3, 91);
            V foot = V.of(x + 0.17 * q * Math.cos(a), y, z + 0.17 * q * Math.sin(a)), waist = V.of(x + 0.075 * q * Math.cos(a), y + tall * 0.55, z + 0.075 * q * Math.sin(a)),
                    ear = V.of(x + 0.20 * q * Math.cos(a), y + tall * (1.02 - 0.12 * q), z + 0.20 * q * Math.sin(a));
            Mat m = Mat.of(0xD0AC56).shade(tone);
            r.capsule(w(foot), w(waist), 0.014, m);
            r.capsule(w(waist), w(ear), 0.012, m);
            r.capsule(w(ear), w(ear.add(ear.sub(waist).norm(), 0.07)), 0.022, 0.010, Mat.of(0xE0BC62).shade(tone));
        }
        band(x, y + tall * 0.55, z, 0.085, 0.020, Mat.of(0xA8843C));
    }

    /** The sawn end of a trunk: bark round it, rings, a split from the heart. */
    private void sawnEnd(double x, double y, double z, double rad, boolean aside, int salt) {
        Mat m = Mat.of(0xD0A468).shade(0.88 + 0.20 * hash(salt, 1, 97));
        r.ellipsoid(w(x, y, z), aside ? wd(0.016, 0, 0) : wd(rad, 0, 0), wd(0, rad, 0), aside ? wd(0, 0, rad) : wd(0, 0, 0.016), m);
        double off = 0.014;
        V a = aside ? wd(0, 0, 1) : wd(1, 0, 0), c = aside ? w(x + (x < 0 ? -off : off), y, z) : w(x, y, z + off);
        for (double q : new double[]{0.28, 0.54, 0.80}) {
            hoop(r, c, a.mul(rad * q), V.UP.mul(rad * q), 0.0055, 12, Mat.of(0x9A7242));
        }
        double s = salt * 1.7;
        r.capsule(c, c.add(a, Math.cos(s) * rad * 0.72).add(V.UP, Math.sin(s) * rad * 0.72), 0.008, 0.004, Mat.of(0x5A4028));
    }

    /** A grindstone in its frame, with the crank and the trough. */
    private void grindstone(double x, double z) {
        for (int e = -1; e <= 1; e += 2) {
            r.capsule(w(x + e * 0.13, 0, z - 0.20), w(x + e * 0.10, 0.46, z), 0.026, POLE);
            r.capsule(w(x + e * 0.13, 0, z + 0.20), w(x + e * 0.10, 0.46, z), 0.026, POLE);
        }
        for (int k = 0; k < 20; k++) {
            double a = k * Math.PI / 10, b = a + Math.PI / 10;
            r.capsule(w(x, 0.46 + 0.20 * Math.cos(a), z + 0.20 * Math.sin(a)), w(x, 0.46 + 0.20 * Math.cos(b), z + 0.20 * Math.sin(b)), 0.045, Mat.of(0xA8A090).shade(k % 5 == 0 ? 0.9 : 1));
        }
        r.ellipsoid(w(x, 0.46, z), wd(0.040, 0, 0), wd(0, 0.20, 0), wd(0, 0, 0.20), Mat.of(0x9C9484).as(Mat.Grain.HIDE));
        r.capsule(w(x - 0.16, 0.46, z), w(x + 0.22, 0.46, z), 0.018, IRONWORK);
        r.capsule(w(x + 0.22, 0.46, z), w(x + 0.22, 0.32, z + 0.07), 0.016, IRONWORK);
        r.capsule(w(x + 0.22, 0.32, z + 0.07), w(x + 0.32, 0.32, z + 0.07), 0.022, POLE);
    }

    /** An axe with its bit sunk in at {@code head}, the helve going off to {@code hand}. */
    private void axe(V head, V hand) {
        V d = hand.sub(head).norm(), flat = d.cross(V.of(0, 0, 1)).norm();
        r.capsule(w(head.add(d, -0.03)), w(hand), 0.019, 0.023, POLE);
        V a = head.add(d, 0.05), b = head.add(d, -0.05);
        double way = flat.y > 0 ? -1 : 1;
        quad(a, b, b.add(d, -0.04).add(flat, 0.15 * way), a.add(d, 0.04).add(flat, 0.15 * way), Mat.metal(0xA0A8B0));
        r.capsule(w(a), w(b), 0.026, IRONWORK);
    }

    /** Slats over a dark hole, to let the air through. */
    private void louvre(double x, double y, double z, double wide, double high) {
        quad(V.of(x - wide, y - high, z), V.of(x + wide, y - high, z), V.of(x + wide, y + high, z), V.of(x - wide, y + high, z), DARK);
        for (int k = 0; k < 5; k++) {
            double at = y - high + (k + 0.5) * high * 2 / 5;
            quad(V.of(x - wide, at + 0.03, z + 0.005), V.of(x + wide, at + 0.03, z + 0.005), V.of(x + wide, at - 0.025, z + 0.05), V.of(x - wide, at - 0.025, z + 0.05), SHUTTER);
        }
        for (int e = -1; e <= 1; e += 2) {
            box(x + e * (wide + 0.02), y, z + 0.02, 0.028, high + 0.04, 0.035, BEAM);
            box(x, y + e * (high + 0.02), z + 0.02, wide + 0.04, 0.028, 0.040, BEAM);
        }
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
            s.relics(trade);
            return;
        }
        s.trade(trade);
    }

    private void trade(int trade) {
        switch (trade) {
            case 1:
                fishHouse();
                break;
            case 2:
                lodge();
                break;
            case 3:
                sawmill();
                break;
            case 4:
                smithy();
                break;
            case 0:
            default:
                granary();
                break;
        }
    }

    /** A granary up on staddle stones, out of reach of rats, with two ricks beside it. */
    private void granary() {
        Mat st = stone(0x9A9284, 0.25);
        for (int i = 0; i < 6; i++) {
            double px = -1.2 + (i % 3) * 1.2, pz = i < 3 ? -0.8 : 0.8;
            drum(px, 0, pz, 0.18, 0.115, 0.44, 0, false, st, null);
            r.ellipsoid(w(px, 0.50, pz), wd(0.28, 0, 0), wd(0, 0.085, 0), wd(0, 0, 0.28), st);
        }
        double base = 0.62, wall = 1.5, hx = 1.45, hz = 1.02;
        box(0, base + 0.05, 0, 1.55, 0.06, 1.12, BEAM);
        for (int i = 0; i < 9; i++) {
            box(-1.4 + i * 0.35, base - 0.05, 0, 0.045, 0.045, 1.17, BEAM);
        }
        box(0, base + 0.1 + wall / 2, 0, hx, wall / 2, hz, planks(0xA8804C, 0.15));
        frame(hx, hz, base + 0.10, wall - 0.02, 0);
        roofGable(1.85, 1.42, base + wall + 0.05, 1.5, thatch(0xD0A850, 0.02), true);
        double z = hz + 0.035;
        quad(V.of(-0.34, base + 0.14, z), V.of(0.34, base + 0.14, z), V.of(0.34, base + 1.22, z), V.of(-0.34, base + 1.22, z), planks(0x7A5230, 0.12));
        doorway(0, base + 0.14, base + 1.22, 0.34, z);
        louvre(-0.94, base + 0.96, hz + 0.02, 0.20, 0.17);
        louvre(0.94, base + 0.96, hz + 0.02, 0.20, 0.17);
        // The ladder up to the door.
        for (int e = -1; e <= 1; e += 2) {
            r.capsule(w(e * 0.24, 0.02, 1.75), w(e * 0.24, 0.86, 1.12), 0.035, POLE);
        }
        for (int i = 0; i < 5; i++) {
            double t = (i + 0.7) / 5.2;
            box(0, 0.86 * t, 1.75 - 0.63 * t, 0.24, 0.016, 0.050, POLE);
        }
        // The threshing floor: straw strewn on trodden earth, the flail left on it, sheaves waiting their turn.
        r.ellipsoid(w(-1.0, 0.0, 1.70), wd(0.66, 0, 0), wd(0, 0.05, 0), wd(0, 0, 0.44), Mat.of(0x9C8252).as(Mat.Grain.HIDE));
        for (int i = 0; i < 80; i++) {
            double a = i * 2.399, d = 0.62 * Math.sqrt((i + 0.5) / 80), b = hash(i, 1, 71) * 6.28, len = 0.05 + 0.06 * hash(i, 2, 71);
            double sx = -1.0 + Math.cos(a) * d, sz = 1.70 + Math.sin(a) * d * 0.66;
            r.capsule(w(sx - len * Math.cos(b), 0.06, sz - len * Math.sin(b)), w(sx + len * Math.cos(b), 0.075, sz + len * Math.sin(b)), 0.010, 0.007,
                    Mat.of(0xD8B860).shade(0.82 + 0.34 * hash(i, 3, 71)));
        }
        r.capsule(w(-1.35, 0.10, 1.95), w(-0.72, 0.10, 1.62), 0.022, POLE);
        r.capsule(w(-0.72, 0.10, 1.62), w(-0.66, 0.10, 1.66), 0.012, ROPE);
        r.capsule(w(-0.66, 0.10, 1.66), w(-0.40, 0.10, 1.90), 0.034, POLE);
        sheaf(-1.62, 0, 1.34, 0.66);
        sheaf(-1.34, 0, 1.26, 0.70);
        sheaf(-1.06, 0, 1.30, 0.62);
        rick(-2.45, 0.5, 0.72);
        rick(2.4, -0.1, 0.62);
        // A fork stuck in the one, a wooden shovel against the other.
        r.capsule(w(-1.86, 0.03, 1.02), w(-2.02, 1.30, 0.78), 0.021, POLE);
        for (int e = -1; e <= 1; e++) {
            r.capsule(w(-2.02, 1.28, 0.78), w(-2.04 + e * 0.07, 1.52, 0.74), 0.012, 0.007, IRONWORK);
        }
        for (int i = 0; i < 4; i++) {
            sack(0.70 + i * 0.36, i == 3 ? 0.0 : 0.0, 1.62 - i * 0.10, 0.95 + 0.10 * hash(i, 3, 5), i % 2 == 0 ? 0xC2AC7C : 0xB49C6C);
        }
        sack(1.05, 0.40, 1.52, 0.90, 0xCAB688);
        // Corn spilt from a split seam.
        for (int i = 0; i < 26; i++) {
            r.sphere(w(0.55 + 0.20 * hash(i, 1, 73), 0.02 + 0.03 * hash(i, 2, 73), 1.78 + 0.16 * hash(i, 3, 73)), 0.014, Mat.of(0xE2BC5C));
        }
    }

    /** Straw stacked round a pole, layer on layer, a cap of thatch on top roped down with stones. */
    private void rick(double x, double z, double rad) {
        drum(x, 0, z, rad * 0.94, rad * 1.04, 0.95, 0, false, thatch(0xC8A44E, 0), null);
        drum(x, 0.92, z, rad * 1.10, 0.07, 1.28, 0.05, false, thatch(0xD8B860, 0), null);
        for (int ring = 0; ring < 6; ring++) {
            double y = ring < 3 ? 0.30 + ring * 0.30 : 0.98 + (ring - 3) * 0.36, q = ring < 3 ? rad * (0.96 + 0.03 * ring) : rad * (1.10 - 0.29 * (ring - 3));
            int n = (int) (q * 2 * Math.PI / 0.085);
            for (int i = 0; i < n; i++) {
                double a = i * 2 * Math.PI / n + ring, len = 0.10 + 0.09 * hash(i, ring, 61), c = Math.cos(a), s = Math.sin(a);
                r.capsule(w(x + c * (q - 0.01), y, z + s * (q - 0.01)), w(x + c * (q + 0.045), y - len, z + s * (q + 0.045)), 0.030, 0.013,
                        Mat.of(0xD4B258).shade(0.74 + 0.40 * hash(i, ring, 63)));
            }
        }
        for (int i = 0; i < 6; i++) {
            double a = i * Math.PI / 3 + 0.3, c = Math.cos(a), s = Math.sin(a);
            r.capsule(w(x + c * 0.09, 2.12, z + s * 0.09), w(x + c * rad * 1.16, 0.94, z + s * rad * 1.16), 0.012, ROPE);
            r.capsule(w(x + c * rad * 1.16, 0.94, z + s * rad * 1.16), w(x + c * rad * 1.17, 0.70, z + s * rad * 1.17), 0.011, ROPE);
            r.ellipsoid(w(x + c * rad * 1.17, 0.64, z + s * rad * 1.17), wd(0.055, 0, 0), wd(0, 0.065, 0), wd(0, 0, 0.055), Mat.of(0x8C877C));
        }
        r.capsule(w(x, 1.9, z), w(x, 2.34, z), 0.035, POLE);
        r.ellipsoid(w(x, 2.17, z), wd(0.10, 0, 0), wd(0, 0.075, 0), wd(0, 0, 0.10), Mat.of(0xB08C40).as(Mat.Grain.WOVEN));
    }

    /** A tarred net loft with fish drying on racks, nets hung out and a boat turned over. */
    private void fishHouse() {
        double hx = 1.35, hz = 1.0, wall = 1.45;
        box(0, 0.1, 0, hx + 0.06, 0.1, hz + 0.06, stone(0x8C8478, 0.3));
        // Boards laid one over the next, black with tar.
        box(0, 0.2 + wall / 2, 0, hx - 0.03, wall / 2, hz - 0.03, Mat.of(0x3A322C));
        for (int i = 0; i < 9; i++) {
            double y = 0.27 + i * 0.165;
            Mat m = Mat.of(0x50463C).as(Mat.Grain.TIMBER).shade(0.86 + 0.30 * hash(i, 1, 101));
            for (int e = -1; e <= 1; e += 2) {
                quad(V.of(-hx, y - 0.09, e * (hz + 0.030)), V.of(hx, y - 0.09, e * (hz + 0.030)), V.of(hx, y + 0.09, e * hz), V.of(-hx, y + 0.09, e * hz), m);
                quad(V.of(e * (hx + 0.030), y - 0.09, -hz), V.of(e * (hx + 0.030), y - 0.09, hz), V.of(e * hx, y + 0.09, hz), V.of(e * hx, y + 0.09, -hz), m);
                r.capsule(w(-hx, y - 0.09, e * (hz + 0.022)), w(hx, y - 0.09, e * (hz + 0.022)), 0.010, DARK);
                r.capsule(w(e * (hx + 0.022), y - 0.09, -hz), w(e * (hx + 0.022), y - 0.09, hz), 0.010, DARK);
            }
        }
        for (int i = 0; i < 4; i++) {
            box((i & 1) == 0 ? -hx : hx, 0.2 + wall / 2, (i & 2) == 0 ? -hz : hz, 0.07, wall / 2, 0.07, Mat.of(0xB8B09C).as(Mat.Grain.TIMBER));
        }
        roofGable(hx + 0.3, hz + 0.3, 0.15 + wall, 1.35, slates(0x828A90, 0.20, 0.17), false);
        door(-0.35, hz + 0.03);
        window(0.75, 1.05, hz + 0.03);
        // The rack: two trestles, rails, fish hung by the tail to dry in the wind.
        for (int e = 0; e < 2; e++) {
            double x = 1.85 + e * 1.35;
            r.capsule(w(x, 0, 0.95), w(x, 1.52, 0.52), 0.040, POLE);
            r.capsule(w(x, 0, 0.15), w(x, 1.52, 0.58), 0.040, POLE);
            r.capsule(w(x, 0.72, 0.34), w(x, 0.72, 0.76), 0.026, POLE);
            band(x, 1.42, 0.55, 0.062, 0.016, ROPE);
        }
        for (int row = 0; row < 2; row++) {
            double y = 1.40 - row * 0.54, z = row == 0 ? 0.55 : 0.74;
            r.capsule(w(1.7, y, z), w(3.3, y, z), 0.030, POLE);
            for (int i = 0; i < 9; i++) {
                hung(1.80 + i * 0.172, y - 0.02, z + 0.035, 0.92 + 0.20 * hash(i, row, 103), i + row * 9);
            }
        }
        // A net spread on poles on the other side, corks along the head of it and leads along the foot.
        Mat net = Mat.of(0xA89A78);
        for (int e = 0; e < 3; e++) {
            r.capsule(w(-1.75 - e * 0.72, 0, 0.45), w(-1.75 - e * 0.72, 1.60, 0.35), 0.038, POLE);
        }
        int wide = 14, deep = 10;
        for (int i = 0; i < wide; i++) {
            for (int k = 0; k < deep; k++) {
                r.capsule(w(mesh(i, k, wide, deep)), w(mesh(i + 1, k + 1, wide, deep)), 0.0065, net);
                r.capsule(w(mesh(i + 1, k, wide, deep)), w(mesh(i, k + 1, wide, deep)), 0.0065, net);
            }
            r.capsule(w(mesh(i, 0, wide, deep)), w(mesh(i + 1, 0, wide, deep)), 0.014, ROPE);
            r.capsule(w(mesh(i, deep, wide, deep)), w(mesh(i + 1, deep, wide, deep)), 0.012, ROPE);
            if (i % 2 == 0) {
                r.sphere(w(mesh(i + 0.5, 0, wide, deep)), 0.050, Mat.of(0xB8643C).as(Mat.Grain.HIDE));
            } else {
                r.sphere(w(mesh(i + 0.5, deep, wide, deep)), 0.026, LEAD);
            }
        }
        // The boat, keel up in front of the door side, its strakes lapped.
        double bx = 0.95, by = 0.12, bz = 1.95;
        Mat hull = Mat.of(0x86603C).as(Mat.Grain.TIMBER);
        r.ellipsoid(w(bx, by, bz), wd(1.15, 0, 0.12), wd(0, 0.42, 0), wd(-0.05, 0, 0.45), planks(0x7E5A38, 0.2));
        for (int s = 0; s < 5; s++) {
            double up = 0.06 + 0.19 * s, in = Math.sqrt(1 - up * up);
            for (int e = -1; e <= 1; e += 2) {
                V prev = null;
                for (int i = 0; i <= 14; i++) {
                    double t = -0.98 + 1.96 * i / 14, side = e * in * Math.sqrt(1 - t * t);
                    V at = V.of(bx + 1.15 * t * in - 0.05 * side, by + 0.42 * up, bz + 0.12 * t * in + 0.45 * side);
                    if (prev != null) {
                        r.capsule(w(prev), w(at), 0.017, hull.shade(s == 0 ? 0.7 : 0.80 + 0.10 * (s % 3)));
                    }
                    prev = at;
                }
            }
        }
        r.capsule(w(-0.18, 0.2, 1.84), w(0.95, 0.56, 1.95), 0.034, BEAM);
        r.capsule(w(0.95, 0.56, 1.95), w(2.08, 0.2, 2.07), 0.034, BEAM);
        // Oars against the wall, a cask of brine, one of fish, pots to catch crabs, an anchor.
        for (int k = 0; k < 2; k++) {
            double x = -0.98 - 0.16 * k;
            r.capsule(w(x, 0.02, hz + 0.40), w(x + 0.06, 1.62, hz + 0.12), 0.022, POLE);
            box(x + 0.055, 1.36, hz + 0.165, 0.055, 0.24, 0.012, Mat.of(k == 0 ? 0xB04A34 : 0xC8BC98));
        }
        cask(-1.02, 0, 1.62, 0.17, 0.46, WATER);
        cask(-1.42, 0, 1.56, 0.17, 0.42, Mat.of(0x8E989C));
        for (int i = 0; i < 9; i++) {
            double a = i * 2.4, d = 0.036 * Math.sqrt(i);
            r.ellipsoid(w(-1.42 + d * Math.cos(a), 0.44, 1.56 + d * Math.sin(a)), wd(0.065 * Math.cos(a), 0, 0.065 * Math.sin(a)), wd(0, 0.020, 0), wd(-0.022 * Math.sin(a), 0, 0.022 * Math.cos(a)),
                    Mat.of(i % 2 == 0 ? 0xB8C4CA : 0x7E8E98).shine(0.5));
        }
        for (int k = 0; k < 3; k++) {
            double x = -2.05 - 0.36 * (k % 2) + (k == 2 ? 0.18 : 0), y = k == 2 ? 0.34 : 0.02, z = 1.20 + (k == 1 ? 0.06 : 0);
            r.ellipsoid(w(x, y + 0.10, z), wd(0.175, 0, 0), wd(0, 0.20, 0), wd(0, 0, 0.175), Mat.of(0x9A7E4E).as(Mat.Grain.WOVEN));
            band(x, y + 0.05, z, 0.175, 0.016, BEAM);
            band(x, y + 0.20, z, 0.145, 0.013, BEAM);
            r.ellipsoid(w(x, y + 0.295, z), wd(0.055, 0, 0), wd(0, 0.014, 0), wd(0, 0, 0.055), DARK);
        }
        r.capsule(w(1.50, 0.05, 1.32), w(1.44, 0.66, 1.10), 0.024, IRONWORK);
        hoop(r, w(1.435, 0.71, 1.085), wd(0.045, 0, 0), wd(0, 0.045, 0), 0.012, 10, IRONWORK);
        r.capsule(w(1.33, 0.58, 1.13), w(1.56, 0.56, 1.13), 0.017, POLE);
        for (int e = -1; e <= 1; e += 2) {
            r.capsule(w(1.50, 0.05, 1.32), w(1.50 + e * 0.17, 0.12, 1.29), 0.022, IRONWORK);
            r.capsule(w(1.50 + e * 0.17, 0.12, 1.29), w(1.50 + e * 0.21, 0.24, 1.25), 0.026, 0.008, IRONWORK);
        }
        for (int k = 0; k < 4; k++) {
            band(0.30, 0.03 + 0.030 * k, 1.42, 0.15 - 0.012 * k, 0.018, ROPE);
        }
    }

    /** Where a knot of the net is that hangs beside the fish house. */
    private static V mesh(double i, double k, int wide, int deep) {
        double u = i / wide, v = k / deep, bay = u * 2 - Math.floor(u * 2);
        double sag = 0.16 * 4 * bay * (1 - bay);
        return V.of(-1.75 - 1.44 * u, 1.50 - sag - (1.18 - 0.5 * sag) * v, 0.37 + 0.10 * v + 0.05 * Math.sin(u * 19) * v);
    }

    /** A split fish on the rack, tail up. */
    private void hung(double x, double y, double z, double k, int salt) {
        Mat back = Mat.of(salt % 3 == 0 ? 0x8898A0 : salt % 3 == 1 ? 0xA89C84 : 0x7C8C94).shine(0.35), belly = Mat.of(0xD8D6CA).shine(0.25);
        r.capsule(w(x, y + 0.03, z - 0.03), w(x, y - 0.05, z), 0.008, ROPE);
        tri(V.of(x - 0.048 * k, y + 0.01, z), V.of(x + 0.048 * k, y + 0.01, z), V.of(x, y - 0.085 * k, z + 0.004), back.shade(0.8));
        r.ellipsoid(w(x, y - 0.205 * k, z), wd(0.047 * k, 0, 0), wd(0, 0.145 * k, 0), wd(0, 0, 0.026 * k), back);
        r.ellipsoid(w(x + 0.014 * k, y - 0.215 * k, z + 0.010), wd(0.026 * k, 0, 0), wd(0, 0.110 * k, 0), wd(0, 0, 0.022 * k), belly);
        r.ellipsoid(w(x, y - 0.325 * k, z), wd(0.036 * k, 0, 0), wd(0, 0.045 * k, 0), wd(0, 0, 0.026 * k), back.shade(0.72));
        r.sphere(w(x - 0.006, y - 0.325 * k, z + 0.026 * k), 0.008, DARK);
    }

    /** A lodge of round logs with antlers over the door and hides stretched to dry. */
    private void lodge() {
        double hx = 1.6, hz = 1.1;
        Mat bark = Mat.of(0x74502F).as(Mat.Grain.TIMBER), clay = Mat.of(0xA49678).as(Mat.Grain.HIDE);
        box(0, 0.1, 0, hx + 0.1, 0.1, hz + 0.1, stone(0x7C766A, 0.3));
        box(0, 0.95, 0, hx - 0.03, 0.78, hz - 0.03, Mat.of(0x4E3420));
        for (int i = 0; i < 7; i++) {
            double y = 0.32 + i * 0.22;
            for (int e = -1; e <= 1; e += 2) {
                Mat a = bark.shade(0.84 + 0.30 * hash(i, e, 107)), b = bark.shade(0.84 + 0.30 * hash(i, e, 109));
                r.capsule(w(-hx - 0.12, y, e * hz), w(hx + 0.12, y, e * hz), 0.113, a);
                r.capsule(w(e * hx, y + 0.11, -hz - 0.12), w(e * hx, y + 0.11, hz + 0.12), 0.113, b);
                // Moss and clay stuffed between the logs.
                r.capsule(w(-hx, y + 0.11, e * (hz + 0.055)), w(hx, y + 0.11, e * (hz + 0.055)), 0.034, clay);
                r.capsule(w(e * (hx + 0.055), y, -hz), w(e * (hx + 0.055), y, hz), 0.034, clay);
                for (int k = -1; k <= 1; k += 2) {
                    sawnEnd(k * (hx + 0.230), y, e * hz, 0.092, true, i * 5 + e + k);
                }
                sawnEnd(e * hx, y + 0.11, hz + 0.230, 0.092, false, i * 7 + e);
            }
        }
        roofGable(hx + 0.35, hz + 0.42, 1.78, 1.45, slates(0x6A5E3E, 0.17, 0.17), false);
        double z = hz + 0.13;
        quad(V.of(-0.34, 0.22, z), V.of(0.34, 0.22, z), V.of(0.34, 1.42, z), V.of(-0.34, 1.42, z), planks(0x6E4A2C, 0.13));
        doorway(0, 0.22, 1.42, 0.34, z);
        window(-1.05, 1.05, hz + 0.11);
        window(1.05, 1.05, hz + 0.11);
        // A stag's skull over the door with all its antlers, big enough to read from above.
        Mat horn = Mat.of(0xD8CAA8).as(Mat.Grain.HIDE), bone = Mat.of(0xE8E0CC);
        for (int e = -1; e <= 1; e += 2) {
            V a = V.of(e * 0.06, 1.80, z + 0.42), b = V.of(e * 0.30, 1.98, z + 0.46), c = V.of(e * 0.50, 2.24, z + 0.50), d = V.of(e * 0.50, 2.58, z + 0.52);
            r.capsule(w(a), w(b), 0.042, 0.038, horn);
            r.capsule(w(b), w(c), 0.038, 0.032, horn);
            r.capsule(w(c), w(d), 0.032, 0.010, horn);
            V[][] tines = {{a.lerp(b, 0.35), V.of(e * 0.12, 1.98, z + 0.70)}, {b, V.of(e * 0.26, 2.24, z + 0.62)}, {b.lerp(c, 0.6), V.of(e * 0.68, 2.18, z + 0.66)},
                {c, V.of(e * 0.74, 2.42, z + 0.56)}, {c.lerp(d, 0.4), V.of(e * 0.36, 2.60, z + 0.56)}};
            for (V[] t : tines) {
                r.capsule(w(t[0]), w(t[1]), 0.028, 0.008, horn);
            }
            r.ellipsoid(w(e * 0.055, 1.74, z + 0.50), wd(0.022, 0, 0), wd(0, 0.026, 0), wd(0, 0, 0.018), DARK);
        }
        r.ellipsoid(w(0, 1.75, z + 0.42), wd(0.085, 0, 0), wd(0, 0.095, 0), wd(0, 0, 0.085), bone);
        r.capsule(w(0, 1.70, z + 0.46), w(0, 1.52, z + 0.52), 0.055, 0.032, bone);
        stretched(-2.6, 0.55, 0xB88858, 1);
        stretched(2.55, 0.75, 0x96683E, 2);
        stretched(2.75, -0.75, 0xC8A070, 3);
        // By the wall: a bow and a quiver, spears for boar, firewood, a seat.
        for (int i = 0; i < 8; i++) {
            double t = -1 + i * 0.25, q = t + 0.25;
            r.capsule(w(0.50 + 0.13 * (1 - t * t), 0.86 + t * 0.44, z + 0.10), w(0.50 + 0.13 * (1 - q * q), 0.86 + q * 0.44, z + 0.10), 0.015, Mat.of(0x9A6A38));
        }
        r.capsule(w(0.50, 0.42, z + 0.10), w(0.50, 1.30, z + 0.10), 0.004, ROPE);
        woodpile(-1.12, hz + 0.48);
        bench(1.18, hz + 0.50);
        for (int k = 0; k < 2; k++) {
            r.capsule(w(-0.50 - 0.09 * k, 0.02, z + 0.42), w(-0.48 - 0.07 * k, 1.62, z + 0.12), 0.017, POLE);
            r.capsule(w(-0.48 - 0.07 * k, 1.62, z + 0.12), w(-0.48 - 0.07 * k, 1.84, z + 0.08), 0.032, 0.005, Mat.metal(0xB0B8C0));
            r.capsule(w(-0.545 - 0.07 * k, 1.60, z + 0.125), w(-0.415 - 0.07 * k, 1.60, z + 0.125), 0.010, IRONWORK);
        }
    }

    /** A hide laced into a frame of poles to dry. */
    private void stretched(double x, double z, int rgb, int salt) {
        for (int e = -1; e <= 1; e += 2) {
            r.capsule(w(x + e * 0.52, 0, z + 0.12), w(x + e * 0.52, 1.62, z - 0.12), 0.036, POLE);
            r.capsule(w(x - 0.62, e < 0 ? 0.24 : 1.50, z - e * 0.09), w(x + 0.62, e < 0 ? 0.24 : 1.50, z - e * 0.09), 0.033, POLE);
            for (int k = -1; k <= 1; k += 2) {
                r.sphere(w(x + e * 0.52, k < 0 ? 0.24 : 1.50, z - k * 0.10 + 0.02), 0.052, ROPE);
            }
        }
        // As it came off the beast: neck, four legs, tail.
        double[][] rim = {{0, 1.36}, {0.13, 1.30}, {0.17, 1.17}, {0.38, 1.28}, {0.40, 1.14}, {0.25, 1.00}, {0.27, 0.70}, {0.41, 0.52}, {0.37, 0.40}, {0.18, 0.50}, {0.05, 0.36}};
        Mat m = Mat.of(rgb).as(Mat.Grain.HIDE), lace = Mat.of(0xD8CCA8);
        int n = rim.length;
        V heart = V.of(x, 0.86, z + 0.035);
        for (int e = -1; e <= 1; e += 2) {
            for (int i = 0; i + 1 < n; i++) {
                V a = hide(x, z, e, rim[i], salt), b = hide(x, z, e, rim[i + 1], salt);
                tri(heart, a, b, m.shade(0.92 + 0.12 * hash(i, salt, e)));
                r.capsule(w(a), w(b), 0.013, m.shade(0.70));
            }
            for (int i : new int[]{1, 3, 4, 6, 7, 8}) {
                V a = hide(x, z, e, rim[i], salt);
                double y = Math.max(0.30, Math.min(1.46, a.y + (i == 1 ? 0.18 : i == 8 ? -0.15 : 0)));
                V to = i == 1 || i == 8 ? V.of(a.x, i == 1 ? 1.50 : 0.24, z + (i == 1 ? -0.09 : 0.09)) : V.of(x + e * 0.52, y, z + 0.12 - 0.148 * y);
                r.capsule(w(a), w(to), 0.0075, lace);
            }
        }
        r.capsule(w(x, 0.45, z + 0.062), w(x, 1.28, z - 0.050), 0.030, 0.022, m.shade(0.66));
    }

    private static V hide(double x, double z, int e, double[] p, int salt) {
        double k = 0.94 + 0.10 * hash((int) (p[0] * 100), (int) (p[1] * 100) + e, salt);
        return V.of(x + e * p[0] * k, p[1], z + 0.12 - 0.148 * p[1] + 0.012);
    }

    /** An open saw shed: a trunk on trestles under the roof, logs piled one side, boards the other. */
    private void sawmill() {
        Mat bark = BARK, board = Mat.of(0xC09458).as(Mat.Grain.TIMBER);
        for (int i = 0; i < 6; i++) {
            double px = -1.5 + (i % 3) * 1.5, pz = i < 3 ? -1.0 : 1.0;
            box(px, 0.06, pz, 0.15, 0.06, 0.15, stone(0x8E877C, 0.3));
            box(px, 0.98, pz, 0.085, 0.90, 0.085, BEAM);
            // Knees from the post up to the plate.
            for (int e = -1; e <= 1; e += 2) {
                if (Math.abs(px + e * 0.4) < 1.6) {
                    r.capsule(w(px, 1.42, pz), w(px + e * 0.36, 1.82, pz), 0.045, BEAM);
                }
            }
            r.capsule(w(px, 1.46, pz), w(px, 1.86, pz * 0.62), 0.045, BEAM);
        }
        for (int e = -1; e <= 1; e += 2) {
            box(0, 1.84, e * 1.0, 1.62, 0.065, 0.075, BEAM);
        }
        box(0, 0.62, -1.0, 1.42, 0.50, 0.04, planks(0x7E5C3A, 0.17));
        // Saws and a rope hung on the back wall.
        for (int k = 0; k < 2; k++) {
            quad(V.of(-1.1 + k * 1.3, 0.98, -0.945), V.of(-0.3 + k * 1.3, 0.98, -0.945), V.of(-0.35 + k * 1.3, 0.86, -0.945), V.of(-1.05 + k * 1.3, 0.80, -0.945), Mat.metal(0x9AA2AA));
            r.capsule(w(-1.12 + k * 1.3, 0.82, -0.93), w(-1.12 + k * 1.3, 1.04, -0.93), 0.022, POLE);
        }
        roofGable(1.95, 1.4, 1.85, 1.0, slates(0x9A7448, 0.18, 0.18), false);
        for (int e = -1; e <= 1; e += 2) {
            for (int k = -1; k <= 1; k += 2) {
                r.capsule(w(e * 0.8 - 0.25, 0, 0.35 + k * 0.13), w(e * 0.8 + 0.2, 0.80, 0.35 + k * 0.13), 0.040, POLE);
                r.capsule(w(e * 0.8 + 0.25, 0, 0.35 + k * 0.13), w(e * 0.8 - 0.2, 0.80, 0.35 + k * 0.13), 0.040, POLE);
            }
            r.capsule(w(e * 0.8, 0.40, 0.16), w(e * 0.8, 0.40, 0.54), 0.028, POLE);
        }
        r.capsule(w(-1.27, 0.84, 0.35), w(1.27, 0.84, 0.35), 0.17, bark);
        sawnEnd(1.435, 0.84, 0.35, 0.150, true, 3);
        sawnEnd(-1.435, 0.84, 0.35, 0.150, true, 4);
        // Squared as far as the saw has come.
        box(0.78, 0.985, 0.35, 0.60, 0.018, 0.135, Mat.of(0xDCB478).as(Mat.Grain.TIMBER));
        r.capsule(w(0.18, 1.005, 0.35), w(1.38, 1.005, 0.35), 0.008, Mat.of(0x7A5A34));
        // The saw, standing in the cut: a toothed blade strained in a wooden frame.
        quad(V.of(0.16, 0.42, 0.42), V.of(0.16, 0.42, 0.28), V.of(0.16, 1.50, 0.28), V.of(0.16, 1.50, 0.42), Mat.metal(0xB0B8C0));
        for (int i = 0; i < 18; i++) {
            double y = 0.45 + i * 0.058;
            tri(V.of(0.16, y, 0.42), V.of(0.16, y + 0.055, 0.42), V.of(0.16, y + 0.010, 0.475), Mat.metal(0xC8D0D8));
        }
        for (int e = -1; e <= 1; e += 2) {
            r.capsule(w(0.16, 0.96 + e * 0.56, 0.02), w(0.16, 0.96 + e * 0.56, 0.70), 0.034, POLE);
            r.capsule(w(0.16, 0.40, 0.36 + e * 0.32), w(0.16, 1.52, 0.36 + e * 0.32), 0.026, POLE);
        }
        // The log pile, ends toward the viewer, between two stakes.
        int k = 0;
        for (int row = 0; row < 3; row++) {
            for (int i = 0; i < 4 - row; i++, k++) {
                double x = 2.10 + (i + row * 0.5) * 0.40, y = 0.2 + row * 0.34, rad = 0.175 + 0.020 * hash(k, 1, 113);
                r.capsule(w(x, y, -0.85), w(x, y, 0.98), rad, bark);
                sawnEnd(x, y, 0.985 + rad, rad * 0.90, false, k);
                if (k % 3 == 1) {
                    r.capsule(w(x + 0.10, y + 0.12, 0.3), w(x + 0.17, y + 0.24, 0.34), 0.042, 0.034, bark);
                }
            }
        }
        r.capsule(w(1.84, 0, 0.6), w(1.82, 0.86, 0.6), 0.040, POLE);
        r.capsule(w(3.58, 0, 0.6), w(3.62, 0.86, 0.6), 0.040, POLE);
        // Boards stacked crosswise to season, no two of a tone, their ends uneven.
        for (int layer = 0; layer < 6; layer++) {
            double y = 0.09 + layer * 0.135;
            for (int i = 0; i < 5; i++) {
                double slip = 0.07 * (hash(layer, i, 117) - 0.5);
                box(-2.35 + slip, y, -0.48 + i * 0.215, 0.64, 0.030, 0.098, board.shade(0.82 + 0.34 * hash(i, layer, 119)));
                box(-2.35 + slip - 0.645, y, -0.48 + i * 0.215, 0.006, 0.028, 0.096, Mat.of(0xE0BC84));
                box(-2.35 + slip + 0.645, y, -0.48 + i * 0.215, 0.006, 0.028, 0.096, Mat.of(0xE0BC84));
            }
            for (int e = -1; e <= 1; e += 2) {
                box(-2.35 + e * 0.42, y + 0.068, -0.05, 0.035, 0.036, 0.54, POLE);
            }
        }
        // Sawdust under the trestles, shavings, slabs of bark, a stump with an axe in it.
        r.ellipsoid(w(0.2, 0.02, 0.6), wd(0.82, 0, 0), wd(0, 0.07, 0), wd(0, 0, 0.5), Mat.of(0xD8B880).as(Mat.Grain.HIDE));
        r.ellipsoid(w(0.16, 0.05, 0.42), wd(0.34, 0, 0), wd(0, 0.16, 0), wd(0, 0, 0.26), Mat.of(0xE2C48C).as(Mat.Grain.HIDE));
        for (int i = 0; i < 30; i++) {
            double x = -1.1 + 2.3 * hash(i, 1, 121), z = 0.75 + 0.85 * hash(i, 2, 121), a = 6.28 * hash(i, 3, 121);
            r.capsule(w(x, 0.03, z), w(x + 0.08 * Math.cos(a), 0.045, z + 0.08 * Math.sin(a)), 0.018, 0.008, Mat.of(i % 4 == 0 ? 0x7A5A3A : 0xE0C084));
        }
        drum(-1.2, 0, 1.75, 0.27, 0.22, 0.38, 0, false, bark, Mat.of(0xD0A468));
        for (double q : new double[]{0.07, 0.13, 0.185}) {
            band(-1.2, 0.382, 1.75, q, 0.006, Mat.of(0x9A7242));
        }
        axe(V.of(-1.16, 0.46, 1.75), V.of(-0.78, 0.98, 1.84));
        grindstone(-1.85, 1.35);
    }

    /** Where the forge's fire and its chimney are, in the smithy's own axes: x, y, z. */
    public static final double[] FORGE = {0.85, 0.72, 1.42}, FLUE = {0.95, 3.75, 0};

    /** A smithy of dark stone, its forge open to the square under a lean-to, anvil in front. */
    private void smithy() {
        double hx = 1.65, hz = 1.0, wall = 1.6;
        Mat st = stone(0x807A70, 0.3), slate = slates(0x5A626E, 0.22, 0.16), dressed = stone(0x938C80, 0.2), iron = Mat.metal(0x5A6068);
        box(0, wall / 2, 0, hx, wall / 2, hz, st);
        for (int i = 0; i < 4; i++) {
            // Quoins, long and short.
            for (int k = 0; k < 7; k++) {
                double wide = k % 2 == 0 ? 0.19 : 0.12, deep = k % 2 == 0 ? 0.12 : 0.19;
                box((i & 1) == 0 ? -hx + wide - 0.04 : hx - wide + 0.04, 0.12 + k * 0.228, (i & 2) == 0 ? -hz + deep - 0.04 : hz - deep + 0.04, wide, 0.108, deep,
                        Mat.of(0x989184).shade(0.88 + 0.22 * hash(i, k, 127)).as(Mat.Grain.HIDE));
            }
        }
        // The roof covers the house; a lean-to in front covers the forge.
        roofGable(hx + 0.28, hz + 0.28, wall - 0.05, 1.3, slate, false);
        quad(V.of(-0.15, 1.72, 1.15), V.of(-0.15, 1.35, 2.15), V.of(1.85, 1.35, 2.15), V.of(1.85, 1.72, 1.15), slate);
        quad(V.of(-0.15, 1.35, 2.15), V.of(1.85, 1.35, 2.15), V.of(1.85, 1.29, 2.14), V.of(-0.15, 1.29, 2.14), BEAM);
        for (int i = 0; i < 6; i++) {
            double x = -0.05 + i * 0.36;
            r.capsule(w(x, 1.66, 1.15), w(x, 1.27, 2.20), 0.028, BEAM);
        }
        for (int e = 0; e < 2; e++) {
            double x = e == 0 ? -0.05 : 1.75, way = e == 0 ? 1 : -1;
            box(x, 0.05, 2.05, 0.11, 0.05, 0.11, dressed);
            box(x, 0.70, 2.05, 0.055, 0.62, 0.055, BEAM);
            r.capsule(w(x, 0.98, 2.05), w(x + way * 0.30, 1.28, 2.05), 0.034, BEAM);
        }
        box(0.85, 1.29, 2.05, 0.95, 0.045, 0.045, BEAM);
        // Shoes, tongs and a chain hung along the beam.
        for (int i = 0; i < 4; i++) {
            double x = 0.36 + i * 0.15;
            for (int k = 0; k < 7; k++) {
                double a = Math.PI * (1.12 + k * 0.252 - 0.0), b = a + 0.252 * Math.PI * 0.86;
                r.capsule(w(x + 0.048 * Math.cos(a), 1.12 + 0.060 * Math.sin(a), 2.115), w(x + 0.048 * Math.cos(b), 1.12 + 0.060 * Math.sin(b), 2.115), 0.012, iron);
            }
        }
        for (int i = 0; i < 7; i++) {
            r.ellipsoid(w(1.30, 1.18 - 0.055 * i, 2.11), wd(i % 2 == 0 ? 0.024 : 0.010, 0, 0), wd(0, 0.034, 0), wd(0, 0, i % 2 == 0 ? 0.010 : 0.024), iron);
        }
        door(-0.95, hz);
        // The hearth: dressed stone under a hood, coals heaped in it, a bar left in the fire.
        box(0.85, 0.30, 1.40, 0.50, 0.30, 0.30, stone(0x5C574F, 0.24));
        box(0.85, 0.62, 1.40, 0.54, 0.030, 0.34, dressed);
        quad(V.of(0.42, 1.62, 1.12), V.of(1.28, 1.62, 1.12), V.of(1.34, 1.12, 1.28), V.of(0.36, 1.12, 1.28), Mat.of(0x4A4440).as(Mat.Grain.HIDE));
        r.ellipsoid(w(0.85, 0.66, 1.42), wd(0.36, 0, 0), wd(0, 0.055, 0), wd(0, 0, 0.20), Mat.of(0x3A2A22));
        for (int i = 0; i < 44; i++) {
            double a = i * 2.39996, q = Math.sqrt((i + 0.5) / 44);
            int c = q < 0.38 ? 0xFFE08C : q < 0.62 ? 0xFFB048 : q < 0.82 ? 0xE86828 : i % 2 == 0 ? 0x8A3018 : 0x2C2220;
            Mat m = Mat.of(c);
            r.sphere(w(0.85 + 0.33 * q * Math.cos(a), 0.775 - 0.10 * q * q, 1.42 + 0.17 * q * Math.sin(a)), 0.030 + 0.012 * hash(i, 1, 131), q < 0.82 ? m.glowing() : m);
        }
        r.capsule(w(0.92, 0.79, 1.44), w(0.62, 0.74, 1.86), 0.016, iron);
        r.capsule(w(0.92, 0.79, 1.44), w(0.85, 0.78, 1.53), 0.019, Mat.of(0xFFC060).glowing());
        // Bellows beside it, their nose in the coals.
        r.ellipsoid(w(1.50, 0.58, 1.50), wd(0.15, 0, 0), wd(0, 0.115, 0), wd(0, 0, 0.27), Mat.of(0x7A4A2C).as(Mat.Grain.QUILT));
        for (int e = -1; e <= 1; e += 2) {
            r.ellipsoid(w(1.50, 0.58 + e * 0.105, 1.50), wd(0.17, 0, 0), wd(0, 0.020, 0), wd(0, 0, 0.30), POLE);
            r.capsule(w(1.50, 0.58 + e * 0.105, 1.78), w(1.50, 0.58 + e * 0.13, 1.96), 0.020, POLE);
        }
        r.capsule(w(1.42, 0.60, 1.38), w(1.20, 0.68, 1.40), 0.040, 0.022, iron);
        box(1.50, 0.23, 1.50, 0.10, 0.23, 0.14, BEAM);
        // The great chimney.
        box(0.95, 1.75, 0, 0.36, 1.75, 0.36, st);
        box(0.95, 3.42, 0, 0.40, 0.05, 0.40, dressed);
        box(0.95, 3.55, 0, 0.45, 0.08, 0.45, dressed);
        box(0.95, 3.636, 0, 0.28, 0.008, 0.28, CHAR);
        // Anvil on its block: horn, heel and waist, with a hammer laid on it and tongs beside.
        drum(-0.6, 0, 2.2, 0.25, 0.22, 0.42, 0, false, BARK, Mat.of(0xB08A58));
        band(-0.6, 0.33, 2.2, 0.232, 0.016, IRONWORK);
        box(-0.6, 0.45, 2.2, 0.17, 0.035, 0.12, iron);
        box(-0.6, 0.55, 2.2, 0.095, 0.075, 0.075, iron);
        box(-0.58, 0.68, 2.2, 0.25, 0.060, 0.115, iron);
        box(-0.58, 0.742, 2.2, 0.24, 0.006, 0.105, Mat.metal(0x98A0A8));
        r.capsule(w(-0.80, 0.70, 2.2), w(-1.08, 0.72, 2.2), 0.062, 0.012, iron);
        r.capsule(w(-0.62, 0.77, 2.24), w(-0.34, 0.79, 2.30), 0.016, POLE);
        box(-0.63, 0.785, 2.235, 0.030, 0.036, 0.062, iron);
        for (int e = -1; e <= 1; e += 2) {
            r.capsule(w(-0.34, 0.02, 2.42), w(-0.40 + e * 0.035, 0.44, 2.30), 0.012, iron);
        }
        // Blades leaning on the wall, a quenching tub, a grindstone, a wheel to be tyred, a heap of charcoal.
        for (int i = 0; i < 3; i++) {
            double z = 0.05 + i * 0.28;
            V tip = V.of(-1.95 - i * 0.05, 0.05, z), guard = V.of(-1.78, 0.82, z);
            r.capsule(w(tip), w(guard), 0.012, 0.034, Mat.metal(0xC0C8D0));
            r.capsule(w(guard.add(V.of(0, 0, -0.085))), w(guard.add(V.of(0, 0, 0.085))), 0.015, iron);
            r.capsule(w(guard), w(-1.735, 1.02, z), 0.020, Mat.of(0x5A3420));
            r.sphere(w(-1.728, 1.05, z), 0.030, iron);
        }
        cask(0.3, 0, 2.42, 0.23, 0.44, WATER);
        r.capsule(w(0.38, 0.40, 2.42), w(0.52, 0.86, 2.36), 0.014, iron);
        grindstone(-1.35, 1.75);
        wheel(-0.25, hz + 0.24);
        for (int i = 0; i < 90; i++) {
            double a = i * 2.39996, q = Math.sqrt((i + 0.5) / 90);
            r.sphere(w(2.35 + 0.48 * q * Math.cos(a), 0.36 * (1 - q * q), 0.45 + 0.42 * q * Math.sin(a)), 0.060 + 0.030 * hash(i, 1, 137), Mat.of(i % 3 == 0 ? 0x3A3432 : 0x262220).shine(0.18));
        }
        r.capsule(w(2.05, 0.04, 0.95), w(2.30, 0.92, 0.62), 0.021, POLE);
        quad(V.of(1.96, 0.02, 0.98), V.of(2.12, 0.02, 1.02), V.of(2.14, 0.24, 0.93), V.of(1.99, 0.24, 0.88), iron);
    }

    /**
     * Stalls by the road: two striped awnings on poles over trestles laid
     * with goods, sacks and barrels between them.
     */
    public static void market(Raster r) {
        Structures s = new Structures(r, yaw(1));
        r.ink = 0.55;
        double[][] stalls = {{-1.35, -0.7}, {1.25, 0.55}};
        for (int k = 0; k < 2; k++) {
            s.awning(stalls[k][0], stalls[k][1], k);
        }
        for (int i = 0; i < 3; i++) {
            s.sack(-0.25 + i * 0.42 - (i == 2 ? 0.1 : 0), 0, 1.65 - i * 0.05, 1.05 + 0.10 * (i & 1), i == 1 ? 0xB49C6C : 0xC2AC7C);
        }
        s.cask(0.15, 0, -1.35, 0.21, 0.56, Mat.of(0xA87C4C));
        s.cask(0.65, 0, -1.20, 0.21, 0.56, Mat.of(0x6A2A34));
        // Baskets on the ground before the first stall, one of eggs, one of roots, and a crate of hens.
        int[][] fill = {{0xE8DCC0, 0xD8C4A0}, {0xC8703C, 0xD88848}};
        for (int k = 0; k < 2; k++) {
            double x = -1.85 + k * 0.48, z = 0.42;
            s.drum(x, 0, z, 0.13, 0.18, 0.20, 0, false, Mat.of(0x9A7A4A).as(Mat.Grain.WOVEN), DARK);
            s.band(x, 0.20, z, 0.18, 0.018, Mat.of(0x7E6238));
            for (int i = 0; i < 20; i++) {
                double a = i * 2.39996, q = Math.sqrt((i + 0.5) / 20);
                r.ellipsoid(s.w(x + 0.145 * q * Math.cos(a), 0.235 - 0.03 * q, z + 0.145 * q * Math.sin(a)), s.wd(0.030, 0, 0), s.wd(0, 0.028, 0), s.wd(0, 0, k == 0 ? 0.038 : 0.060), Mat.of(fill[k][i % 2]));
            }
        }
        s.box(-0.72, 0.14, 0.46, 0.22, 0.13, 0.16, Mat.of(0x3A2C20));
        for (int i = 0; i < 6; i++) {
            r.capsule(s.w(-0.93 + i * 0.084, 0.01, 0.63), s.w(-0.93 + i * 0.084, 0.28, 0.63), 0.013, POLE);
            r.capsule(s.w(-0.93 + i * 0.084, 0.285, 0.30), s.w(-0.93 + i * 0.084, 0.285, 0.63), 0.013, POLE);
        }
        for (int i = 0; i < 2; i++) {
            r.ellipsoid(s.w(-0.82 + i * 0.20, 0.15, 0.585), s.wd(0.07, 0, 0), s.wd(0, 0.075, 0), s.wd(0, 0, 0.04), Mat.of(i == 0 ? 0xD8C8A8 : 0x9A5A34).as(Mat.Grain.FEATHER));
            r.sphere(s.w(-0.79 + i * 0.20, 0.235, 0.60), 0.026, Mat.of(0xB83A2C));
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

    /** Where a point of a thing built to face {@code orientation} lies in the world, from its middle: {x, y, z}. */
    public static float[] spot(int orientation, double x, double y, double z) {
        double a = yaw(orientation);
        V fwd = V.of(Math.sin(a), 0, Math.cos(a)), p = V.UP.cross(fwd).norm().mul(x).add(V.UP, y).add(fwd, z);
        return new float[]{(float) p.x, (float) p.y, (float) p.z};
    }

    /** Where a raven may sit on the ruin, in its own measure: the tops of the walls, less those the keep stands before. */
    public static java.util.List<float[]> ledges() {
        java.util.List<float[]> out = new java.util.ArrayList<>();
        double[][] tops = {{-1.1, 3.45, -1.6}, {0.1, 3.45, -1.6}, {1.2, 3.45, -1.6}, {1.6, 2.65, -0.6}, {1.6, 2.65, 0.7}, {-0.8, 1.45, 1.6}, {0.7, 1.45, 1.6}};
        for (double[] t : tops) {
            out.add(spot(1, t[0], t[1], t[2]));
        }
        for (int i = 0; i < 16; i++) {
            double gap = hash(i * 13 + 7), h = 0.6 + hash(i * 5 + 1) * 1.5, a = 2 * Math.PI * (i + 0.5) / 16 + 0.1;
            if (gap < 0.4 || h < 0.8) {
                continue;
            }
            float[] at = spot(1, Math.cos(a) * 5.2, h + 0.08, Math.sin(a) * 5.2);
            boolean hidden = false;
            for (double q = 0.5; q < 7; q += 0.25) {
                double x = at[0] + 0.5486 * q, y = at[1] + 0.6309 * q, z = at[2] + 0.5486 * q;
                hidden |= Math.abs(x) < 2.1 && Math.abs(z) < 2.1 && y < 3.6;
            }
            if (!hidden) {
                out.add(at);
            }
        }
        return out;
    }

    /** Candles that can stand on the stone before a shrine; the most of them, and how high each wick is over the ground. */
    public static final int CANDLES = 7;
    private static final double[][] WAX = {{-0.02, 0.21, 0.04}, {0.19, 0.15, -0.05}, {-0.21, 0.17, -0.03}, {0.10, 0.11, 0.13},
        {-0.12, 0.12, 0.14}, {0.30, 0.10, 0.06}, {-0.32, 0.09, 0.09}};

    /** The wick of a candle: {x, y, z} in the world from the middle of the stone. */
    public static float[] wick(int candle) {
        double[] c = WAX[candle];
        return spot(1, c[0], 0.115 + c[1], c[2]);
    }

    /** A flat stone with votive candles on it and the wax of those before them. */
    public static void votive(Raster r, int candles) {
        Structures s = new Structures(r, yaw(1));
        r.ink = 0.55;
        s.menhir(V.of(-0.50, 0.055, 0), V.of(1, 0, 0), V.of(0, 0, 1), V.UP, 1.0, 0.27, 0.06, 41);
        Mat wax = Mat.of(0xEFE4C6), old = Mat.of(0xD8CBA6);
        for (int i = 0; i < 9; i++) {
            double x = -0.36 + 0.72 * hash(i, 5, 291), z = -0.13 + 0.28 * hash(i, 6, 291);
            r.ellipsoid(s.w(x, 0.118, z), s.wd(0.045 + 0.03 * hash(i, 7, 291), 0, 0), s.wd(0, 0.010, 0), s.wd(0, 0, 0.035), old);
        }
        for (int i = 0; i < candles; i++) {
            double[] c = WAX[i];
            r.capsule(s.w(c[0], 0.115, c[2]), s.w(c[0], 0.105 + c[1], c[2]), 0.027, 0.023, wax);
            // It has run down one side.
            r.capsule(s.w(c[0] + 0.022, 0.12, c[2] + 0.012), s.w(c[0] + 0.020, 0.115 + c[1] * 0.7, c[2] + 0.010), 0.011, 0.006, wax.shade(1.05));
            r.capsule(s.w(c[0], 0.105 + c[1], c[2]), s.w(c[0], 0.140 + c[1], c[2]), 0.006, Mat.of(0x2A2018));
        }
    }

    /** A wayside shrine: a stone plinth, a little gabled roof over a carved figure, a candle. */
    public static void shrine(Raster r) {
        Structures s = new Structures(r, yaw(1));
        r.ink = 0.55;
        Mat pale = Mat.of(0xB0AA9C).as(Mat.Grain.HIDE), wood = Mat.of(0x6E4A2A).as(Mat.Grain.TIMBER);
        s.box(0, 0.10, 0, 0.50, 0.10, 0.50, stone(0x8E887A, 0.30));
        s.box(0, 0.33, 0, 0.38, 0.14, 0.38, stone(0x9A9284, 0.25));
        s.box(0, 0.485, 0, 0.42, 0.025, 0.42, pale);
        // The post, with a collar and four knees under the box.
        s.box(0, 0.88, 0, 0.085, 0.40, 0.085, wood);
        s.box(0, 0.56, 0, 0.115, 0.05, 0.115, wood.shade(0.85));
        for (int i = 0; i < 4; i++) {
            double a = i * Math.PI / 2;
            r.capsule(s.w(0.08 * Math.cos(a), 1.02, 0.08 * Math.sin(a)), s.w(0.24 * Math.cos(a), 1.25, 0.20 * Math.sin(a)), 0.028, wood);
        }
        // The niche: a box with an arch, and in it a figure in a blue cloak with a gold ring round its head.
        s.box(0, 1.55, -0.02, 0.32, 0.29, 0.22, wood.shade(0.85));
        s.box(0, 1.55, 0.205, 0.22, 0.22, 0.006, Mat.of(0x2A3450));
        for (int e = -1; e <= 1; e += 2) {
            s.box(e * 0.25, 1.52, 0.235, 0.035, 0.24, 0.035, wood);
            r.capsule(s.w(e * 0.25, 1.70, 0.24), s.w(0, 1.80, 0.24), 0.030, wood);
            r.sphere(s.w(e * 0.25, 1.78, 0.25), 0.030, GOLD);
        }
        s.box(0, 1.30, 0.235, 0.31, 0.030, 0.060, wood);
        r.capsule(s.w(0, 1.36, 0.25), s.w(0, 1.56, 0.25), 0.075, 0.050, Mat.of(0x3E5C98).as(Mat.Grain.CLOTH));
        r.capsule(s.w(0, 1.38, 0.29), s.w(0, 1.55, 0.285), 0.030, 0.026, Mat.of(0xE0D8C4));
        r.sphere(s.w(0, 1.645, 0.26), 0.042, Mat.of(0xE0B890));
        hoop(r, s.w(0, 1.655, 0.235), s.wd(0.068, 0, 0), s.wd(0, 0.068, 0), 0.009, 14, GOLD);
        for (int e = -1; e <= 1; e += 2) {
            r.capsule(s.w(e * 0.055, 1.52, 0.27), s.w(0, 1.50, 0.325), 0.018, Mat.of(0xE0B890));
        }
        s.roofGable(0.42, 0.34, 1.96, 0.26, slates(0x7A5A3A, 0.11, 0.09), false);
        // Candles burnt down to different heights, a bowl, a jar of flowers, ribbons on the post.
        for (int i = 0; i < 3; i++) {
            double x = 0.20 + 0.075 * i, high = 0.15 - 0.045 * i;
            r.capsule(s.w(x, 0.51, 0.30 - 0.05 * i), s.w(x, 0.51 + high, 0.30 - 0.05 * i), 0.020, Mat.of(0xF0E8D0));
            r.ellipsoid(s.w(x, 0.51 + high + 0.045, 0.30 - 0.05 * i), s.wd(0.010, 0, 0), s.wd(0, 0.024, 0), s.wd(0, 0, 0.010), Mat.of(0xFFD070).glowing());
        }
        s.drum(-0.24, 0.51, 0.28, 0.045, 0.055, 0.10, 0.012, false, Mat.of(0xA8603A), DARK);
        for (int i = 0; i < 12; i++) {
            double a = i * 2.4, q = 0.10 * Math.sqrt((i + 0.5) / 12);
            V head = s.w(-0.24 + q * Math.cos(a), 0.76 - q * 0.5, 0.28 + q * Math.sin(a));
            r.capsule(s.w(-0.24, 0.60, 0.28), head, 0.007, Mat.of(0x5C7C3A));
            r.sphere(head, 0.024, Mat.of(new int[]{0xE8C848, 0xC84038, 0xE8E4DC, 0x8A58B0}[i & 3]));
        }
        for (int i = 0; i < 3; i++) {
            s.band(0, 0.80 + 0.07 * i, 0, 0.115, 0.010, Mat.of(new int[]{0xB83A34, 0xE0D8C0, 0x3E6E9C}[i]));
            r.capsule(s.w(0.09, 0.80 + 0.07 * i, 0.09), s.w(0.17, 0.66 + 0.07 * i, 0.15), 0.012, 0.007, Mat.of(new int[]{0xB83A34, 0xE0D8C0, 0x3E6E9C}[i]));
        }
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
    /** Canvas: the weave of it, rain marks running down, mud splashed up from the ground. */
    private static final Mat LINEN = Mat.paint((x, y, z, nx, ny, nz, out) -> {
        double u = along(x, z, nx, nz);
        double k = 0.93 + 0.05 * Math.sin(x * 5.1 + z * 3.3) * Math.sin(y * 4.3) + 0.05 * (noise(u * 26, y * 3, 5) - 0.5) + 0.05 * (noise(u * 55, y * 55, 7) - 0.5);
        out[0] = 0.84 * k;
        out[1] = 0.79 * k;
        out[2] = 0.66 * k;
        mix(out, 0xA08A60, 0.28 * smooth((noise(u * 5, y * 0.9, 9) - 0.55) * 5));
        mix(out, 0x6E5A3C, 0.42 * smooth(1 - y / 0.40) * (0.4 + 0.6 * noise(u * 8, y * 8, 3)));
    });

    /** Canvas not yet up: a heap with its poles beside it, or the bare poles. */
    private boolean raising(int stage, double tall, double half, Mat canvas) {
        if (stage == 0) {
            r.ellipsoid(w(0, 0.14, 0), wd(0.95, 0, 0), wd(0, 0.24, 0), wd(0, 0, 0.55), canvas);
            r.ellipsoid(w(0.35, 0.30, 0.1), wd(0.5, 0, 0), wd(0, 0.17, 0), wd(0, 0, 0.38), canvas);
            // Folds in the heap, a cord still round part of it.
            for (int i = 0; i < 9; i++) {
                double a = i * 0.70, q = 0.55 + 0.3 * hash(i, 1, 161);
                r.capsule(w(q * 0.9 * Math.cos(a), 0.20 + 0.10 * hash(i, 2, 161), q * 0.5 * Math.sin(a)), w(0.25 + 0.2 * Math.cos(a + 0.5), 0.38, 0.1 + 0.16 * Math.sin(a + 0.5)), 0.060, 0.030, canvas.shade(0.86 + 0.20 * hash(i, 3, 161)));
            }
            hoop(r, w(0.45, 0.24, 0.1), wd(0, 0.26, 0), wd(0, 0, 0.44), 0.014, 14, ROPE);
            r.capsule(w(-1.2, 0.06, 0.75), w(1.2, 0.06, 0.85), 0.045, POLE);
            r.capsule(w(-1.1, 0.06, 0.95), w(1.3, 0.06, 0.98), 0.045, POLE);
            for (int i = 0; i < 6; i++) {
                r.capsule(w(-0.9 + 0.08 * i, 0.03, 1.15 + 0.03 * (i % 2)), w(-0.84 + 0.08 * i, 0.03, 1.38), 0.020, 0.008, STAKE_TIP);
            }
            return true;
        }
        if (stage == 1) {
            r.capsule(w(0, 0, half), w(0, tall, half), 0.05, POLE);
            r.capsule(w(0, 0, -half), w(0, tall, -half), 0.05, POLE);
            r.capsule(w(0, tall, half), w(0, tall, -half), 0.04, POLE);
            for (int e = -1; e <= 1; e += 2) {
                hoop(r, w(0, tall - 0.03, e * half), wd(0.060, 0, 0), wd(0, 0.020, 0.060), 0.018, 10, ROPE);
                guy(V.of(0, tall, e * half), V.of(0.9, 0, e * (half + 0.45)));
                guy(V.of(0, tall, e * half), V.of(-0.9, 0, e * (half + 0.45)));
            }
            r.ellipsoid(w(0.4, 0.10, 0), wd(1.1, 0, 0), wd(0, 0.16, 0), wd(0, 0, 0.9), canvas);
            for (int i = 0; i < 7; i++) {
                double a = i * 0.9;
                r.capsule(w(0.4 + 0.9 * Math.cos(a), 0.12, 0.7 * Math.sin(a)), w(0.4 + 0.2 * Math.cos(a + 0.6), 0.24, 0.2 * Math.sin(a + 0.6)), 0.050, 0.025, canvas.shade(0.88 + 0.16 * hash(i, 5, 161)));
            }
            return true;
        }
        return false;
    }

    /** A rope drawn tight to a peg knocked in aslant. */
    private void guy(V from, V to) {
        r.capsule(w(from), w(to), 0.012, ROPE);
        V d = to.sub(from);
        V lean = V.of(d.x, 0, d.z).norm();
        r.capsule(w(to.add(V.UP, -0.02)), w(to.add(lean, 0.07).add(V.UP, 0.13)), 0.018, 0.024, STAKE_TIP);
        r.sphere(w(from.lerp(to, 0.72)), 0.024, POLE);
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
        Mat band = Mat.team(1.05).as(Mat.Grain.CLOTH), seam = Mat.of(0x9A8C6C);
        for (int e = -1; e <= 1; e += 2) {
            int strips = 10;
            for (int i = 0; i < strips; i++) {
                double z0 = -half + 2 * half * i / strips, z1 = -half + 2 * half * (i + 1) / strips;
                double sag0 = slack * Math.sin(Math.PI * i / strips), sag1 = slack * Math.sin(Math.PI * (i + 1) / strips);
                V a0 = V.of(0, h - sag0, z0), a1 = V.of(0, h - sag1, z1);
                V b0 = V.of(e * wide * 0.16, h * 0.86 - sag0, z0), b1 = V.of(e * wide * 0.16, h * 0.86 - sag1, z1);
                // The cloth falls in a little between the ridge and the ground.
                V m0 = V.of(e * wide * 0.52, h * 0.47 - sag0 * 0.6, z0), m1 = V.of(e * wide * 0.52, h * 0.47 - sag1 * 0.6, z1);
                V c0 = V.of(e * wide * 0.92, 0.18, z0), c1 = V.of(e * wide * 0.92, 0.18, z1);
                V d0 = V.of(e * wide, 0, z0), d1 = V.of(e * wide, 0, z1);
                s.quad(a0, a1, b1, b0, band);
                s.quad(b0, b1, m1, m0, LINEN);
                s.quad(m0, m1, c1, c0, LINEN);
                s.quad(c0, c1, d1, d0, band);
                // Dags along the edge of the coloured band, a seam down every breadth.
                V mid = b0.lerp(b1, 0.5);
                s.tri(b0.add(V.of(e * 0.012, 0.01, 0)), b1.add(V.of(e * 0.012, 0.01, 0)), V.of(mid.x + e * wide * 0.075 + e * 0.012, mid.y - h * 0.078 + 0.01, mid.z), band);
                if (i > 0 && i % 2 == 0) {
                    r.capsule(s.w(b0), s.w(m0), 0.010, seam);
                    r.capsule(s.w(m0), s.w(c0), 0.010, seam);
                }
            }
            // The far end is closed; at the near one the flaps are tied back.
            s.quad(V.of(0, h, -half), V.of(e * wide, 0, -half), V.of(0, 0, -half), V.of(0, h * 0.5, -half), LINEN);
            s.quad(V.of(0, h, half), V.of(e * wide, 0, half), V.of(e * wide * 0.60, 0, half + 0.05), V.of(e * 0.04, h * 0.82, half + 0.02), LINEN);
            // The flap rolled up along its edge, with two ties round the roll.
            V top = V.of(e * 0.05, h * 0.80, half + 0.05), foot = V.of(e * wide * 0.58, 0.05, half + 0.09);
            r.capsule(s.w(top), s.w(foot), 0.035, 0.055, LINEN.shade(1.04));
            for (double q : new double[]{0.35, 0.68}) {
                V at = top.lerp(foot, q);
                hoop(r, s.w(at), s.wd(0.055, 0.020, 0), s.wd(0, 0, 0.055), 0.012, 10, ROPE);
            }
            for (int k = 0; k < 4; k++) {
                double z = half * (-0.95 + 1.9 * k / 3), out = k == 0 ? -0.25 : k == 3 ? 0.25 : 0;
                double q = 0.70;
                s.guy(V.of(e * wide * (0.16 + 0.76 * q), 0.18 + (h * 0.86 - 0.18) * (1 - q) - 0.04, z), V.of(e * (wide + 0.45), 0, z + out));
            }
        }
        s.quad(V.of(-wide * 0.6, 0, half - 0.12), V.of(wide * 0.6, 0, half - 0.12), V.of(0.03, h * 0.82, half - 0.10), V.of(-0.03, h * 0.82, half - 0.10), DARK);
        r.capsule(s.w(0, 0, half), s.w(0, h + 0.16, half), 0.05, POLE);
        r.capsule(s.w(0, h + 0.01, -half - 0.04), s.w(0, h + 0.01, half + 0.04), 0.028, ROPE);
        r.sphere(s.w(0, h + 0.18, half), 0.055, GOLD);
        r.sphere(s.w(0, h + 0.05, -half - 0.02), 0.045, GOLD);
        s.guy(V.of(0, h, half), V.of(0, 0, half + 0.95));
        // A patch let into one side, stitched round.
        for (int k = 0; k < 4; k++) {
            double[][] p = {{0.40, 0.2}, {0.40, 0.62}, {0.62, 0.62}, {0.62, 0.2}};
            double[] a = p[k], b = p[(k + 1) % 4];
            r.capsule(s.w(wide * (0.16 + 0.76 * a[0]) + 0.02, 0.18 + (h * 0.86 - 0.18) * (1 - a[0]) - 0.03, a[1]), s.w(wide * (0.16 + 0.76 * b[0]) + 0.02, 0.18 + (h * 0.86 - 0.18) * (1 - b[0]) - 0.03, b[1]), 0.011, seam.shade(0.72));
        }
        if (stage == 4) {
            // A bedroll by the door, strapped; a shield and a helmet, and a pack.
            r.capsule(s.w(-1.0, 0.13, half + 0.42), s.w(-0.45, 0.13, half + 0.52), 0.13, Mat.of(0x7A6848).as(Mat.Grain.CLOTH));
            for (double q : new double[]{0.25, 0.75}) {
                hoop(r, s.w(-1.0 + 0.55 * q, 0.13, half + 0.42 + 0.10 * q), s.wd(0, 0.135, 0), s.wd(0, 0, 0.135), 0.014, 12, Mat.of(0x4A3020));
            }
            r.ellipsoid(s.w(0.88, 0.32, half + 0.17), s.wd(0.27, 0, 0), s.wd(0, 0.31, -0.10), s.wd(0, 0.02, 0.05), Mat.team(1.0));
            hoop(r, s.w(0.88, 0.32, half + 0.18), s.wd(0.27, 0, 0), s.wd(0, 0.31, -0.10), 0.018, 18, IRONWORK);
            r.sphere(s.w(0.88, 0.33, half + 0.23), 0.060, Mat.metal(0x9AA2AA));
            r.ellipsoid(s.w(0.42, 0.09, half + 0.40), s.wd(0.105, 0, 0), s.wd(0, 0.13, 0), s.wd(0, 0, 0.115), Mat.metal(0x8A929A));
            hoop(r, s.w(0.42, 0.05, half + 0.40), s.wd(0.112, 0, 0), s.wd(0, 0, 0.122), 0.013, 14, Mat.metal(0x70787F));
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
        Mat dyed = Mat.team(1.05).as(Mat.Grain.CLOTH), braid = Mat.of(0xD8B048);
        int panels = 16;
        for (int i = 0; i < panels; i++) {
            double a0 = i * 2 * Math.PI / panels, a1 = (i + 1) * 2 * Math.PI / panels;
            Mat m = i % 2 == 0 ? dyed : LINEN;
            // The door faces the fire, its two panels looped aside.
            boolean door = i == 3 || i == 4;
            if (!door) {
                // Each breadth bellies out between its seams.
                int n = 4;
                for (int q = 0; q < n; q++) {
                    double b0 = a0 + (a1 - a0) * q / n, b1 = a0 + (a1 - a0) * (q + 1) / n;
                    double o0 = 1 + 0.030 * Math.sin(Math.PI * q / n), o1 = 1 + 0.030 * Math.sin(Math.PI * (q + 1) / n);
                    s.quad(V.of(Math.cos(b0) * wide * o0, 0, Math.sin(b0) * wide * o0), V.of(Math.cos(b1) * wide * o1, 0, Math.sin(b1) * wide * o1),
                            V.of(Math.cos(b1) * wide * 0.94 * o1, eaves * k, Math.sin(b1) * wide * 0.94 * o1), V.of(Math.cos(b0) * wide * 0.94 * o0, eaves * k, Math.sin(b0) * wide * 0.94 * o0), m);
                }
            } else {
                V low0 = V.of(Math.cos(a0) * wide * 0.90, 0, Math.sin(a0) * wide * 0.90), low1 = V.of(Math.cos(a1) * wide * 0.90, 0, Math.sin(a1) * wide * 0.90);
                V e0 = V.of(Math.cos(a0) * wide * 0.89, eaves * k, Math.sin(a0) * wide * 0.89), e1 = V.of(Math.cos(a1) * wide * 0.89, eaves * k, Math.sin(a1) * wide * 0.89);
                s.quad(low0, low1, e1, e0, DARK);
                // The curtain: gathered in folds from the eaves to a cord at its waist, and falling loose below.
                double side = i == 3 ? a0 : a1, way = i == 3 ? 1 : -1;
                for (int f = 0; f < 6; f++) {
                    double at = side + way * (a1 - a0) * f * 0.15, in = side + way * (a1 - a0) * (0.04 + f * 0.035), low = side + way * (a1 - a0) * (0.02 + f * 0.065);
                    V p = V.of(Math.cos(at) * wide * 0.95, eaves * k, Math.sin(at) * wide * 0.95), waist = V.of(Math.cos(in) * wide * 1.00, eaves * k * 0.45, Math.sin(in) * wide * 1.00),
                            hem = V.of(Math.cos(low) * wide * 1.01, 0.03, Math.sin(low) * wide * 1.01);
                    r.capsule(s.w(p), s.w(waist), 0.055, 0.030, (f % 2 == 0 ? dyed : dyed.shade(0.84)));
                    r.capsule(s.w(waist), s.w(hem), 0.030, 0.050, (f % 2 == 0 ? dyed : dyed.shade(0.84)));
                }
                double mid = side + way * (a1 - a0) * 0.13;
                r.capsule(s.w(Math.cos(side) * wide * 1.03, eaves * k * 0.46, Math.sin(side) * wide * 1.03), s.w(Math.cos(mid + way * 0.05) * wide * 1.04, eaves * k * 0.45, Math.sin(mid + way * 0.05) * wide * 1.04), 0.026, braid);
            }
            V o0 = V.of(Math.cos(a0) * wide * 1.08, eaves * k + 0.02, Math.sin(a0) * wide * 1.08);
            V o1 = V.of(Math.cos(a1) * wide * 1.08, eaves * k + 0.02, Math.sin(a1) * wide * 1.08);
            // The roof hollows between the wall and the pole.
            V p0 = o0, p1 = o1;
            int rows = 5;
            for (int q = 1; q <= rows; q++) {
                double t = q / (double) rows, rad = 1.08 * (1 - t) - 0.13 * 4 * t * (1 - t) * 0.5, y = eaves + 0.02 + (tall - eaves - 0.02) * t;
                rad = Math.max(0.02, rad);
                V q0 = V.of(Math.cos(a0) * wide * rad, y * k, Math.sin(a0) * wide * rad), q1 = V.of(Math.cos(a1) * wide * rad, y * k, Math.sin(a1) * wide * rad);
                s.quad(p0, p1, q1, q0, m);
                r.capsule(s.w(p0), s.w(q0), 0.012, Mat.of(0xB8A478));
                p0 = q0;
                p1 = q1;
            }
            // The valance, cut in tongues, braided along the edge, a tassel to every one.
            Mat edge = i % 2 == 0 ? LINEN : dyed;
            int cuts = 6;
            V last = null;
            for (int q = 0; q <= cuts; q++) {
                double a = a0 + (a1 - a0) * q / cuts, drop = 0.10 + 0.19 * Math.sin(Math.PI * q / cuts);
                V up = V.of(Math.cos(a) * wide * 1.085, eaves * k + 0.01, Math.sin(a) * wide * 1.085), low = up.add(V.UP, -drop);
                if (last != null) {
                    double b = a0 + (a1 - a0) * (q - 1) / cuts;
                    V was = V.of(Math.cos(b) * wide * 1.085, eaves * k + 0.01, Math.sin(b) * wide * 1.085);
                    s.quad(was, up, low, last, edge);
                    r.capsule(s.w(last), s.w(low), 0.012, braid);
                    r.capsule(s.w(was), s.w(up), 0.022, braid);
                }
                if (q == cuts / 2) {
                    r.capsule(s.w(low), s.w(low.add(V.UP, -0.075)), 0.012, 0.022, braid);
                }
                last = low;
            }
            if (i % 2 == 0) {
                s.guy(o0, V.of(Math.cos(a0) * wide * 1.5, 0, Math.sin(a0) * wide * 1.5));
            }
        }
        r.capsule(s.w(0, tall * k - 0.1, 0), s.w(0, tall * k + 0.75, 0), 0.030, POLE);
        r.capsule(s.w(0, tall * k - 0.16, 0), s.w(0, tall * k - 0.02, 0), 0.12, 0.05, braid);
        r.sphere(s.w(0, tall * k + 0.05, 0), 0.085, GOLD);
        r.sphere(s.w(0, tall * k + 0.77, 0), 0.040, GOLD);
        if (stage == 4) {
            // The pennon, in ripples, forked at the end.
            Mat cloth = Mat.team(1.2);
            V a = V.of(0, tall + 0.72, 0), b = V.of(0, tall + 0.36, 0);
            for (int q = 1; q <= 8; q++) {
                double t = q / 8.0, high = 0.36 - 0.24 * t, dip = 0.10 * t;
                V c = V.of(0.86 * t, tall + 0.72 - dip, 0.075 * Math.sin(t * 8)), d = c.add(V.UP, -high);
                s.quad(a, c, d, b, cloth);
                a = c;
                b = d;
            }
            // A carpet before the door, a chest, and a shield on its stand.
            s.box(0, 0.015, wide + 0.32, 0.36, 0.015, 0.40, Mat.of(0x9A3430).as(Mat.Grain.WOVEN));
            for (int e = -1; e <= 1; e += 2) {
                s.box(e * 0.31, 0.034, wide + 0.32, 0.022, 0.004, 0.38, braid);
                s.box(0, 0.034, wide + 0.32 + e * 0.35, 0.33, 0.004, 0.022, braid);
            }
            s.box(-0.95, 0.15, wide + 0.12, 0.22, 0.13, 0.14, planks(0x7A4E2C, 0.11));
            r.capsule(s.w(-1.15, 0.29, wide + 0.12), s.w(-0.75, 0.29, wide + 0.12), 0.075, Mat.of(0x7A4E2C).as(Mat.Grain.TIMBER));
            for (int e = -1; e <= 1; e += 2) {
                s.box(-0.95 + e * 0.13, 0.17, wide + 0.265, 0.020, 0.14, 0.008, IRONWORK);
            }
            s.box(-0.95, 0.25, wide + 0.27, 0.032, 0.040, 0.010, GOLD);
        }
    }

    /** Outlaws' shelter: hides and boughs over a leaning frame. */
    public static void shelter(Raster r, int stage, int orientation) {
        Structures s = new Structures(r, yaw(orientation));
        r.ink = 0.55;
        Mat hide = Mat.of(0x7A5E40).as(Mat.Grain.HIDE), dark = Mat.of(0x5E4630).as(Mat.Grain.HIDE), shag = Mat.of(0x6E5844).as(Mat.Grain.SHAG);
        if (s.raising(stage, 1.7, 1.1, hide)) {
            return;
        }
        double h = stage == 2 ? 1.1 : stage == 3 ? 1.6 : 1.8;
        for (int e = -1; e <= 1; e += 2) {
            r.capsule(s.w(e * 1.45, 0, 0.75), s.w(e * 1.40, h + 0.14, 0.70), 0.050, POLE);
            r.capsule(s.w(e * 1.40, h, 0.70), s.w(e * 1.45, 0, -1.35), 0.040, POLE);
            r.capsule(s.w(e * 1.40, h, 0.70), s.w(e * 1.18, h + 0.20, 0.66), 0.035, 0.024, POLE);
            hoop(r, s.w(e * 1.40, h, 0.70), s.wd(0.075, 0.02, 0), s.wd(0, 0.075, 0.03), 0.018, 10, ROPE);
        }
        r.capsule(s.w(-1.6, h, 0.70), s.w(1.6, h, 0.70), 0.045, POLE);
        // Skins thrown over, one lapping the next, ragged at the edges, laced to the pole.
        for (int i = 0; i < 7; i++) {
            double x0 = -1.52 + i * 0.43, x1 = x0 + 0.50, low = 0.05 + 0.10 * hash(i + 3);
            Mat m = i % 3 == 1 ? dark : i % 3 == 2 ? shag : hide.shade(0.92 + 0.14 * hash(i, 1, 163));
            int rows = 5;
            V pa = V.of(x0, h + 0.05, 0.76), pb = V.of(x1, h + 0.05 + 0.012, 0.76);
            s.tri(pa, pb, V.of((x0 + x1) / 2 + 0.06 * (hash(i, 2, 163) - 0.5), h - 0.22 - 0.12 * hash(i, 3, 163), 0.80), m.shade(0.86));
            for (int q = 1; q <= rows; q++) {
                double t = q / (double) rows, y = h + 0.05 + (low - h - 0.05) * t - 0.05 * Math.sin(Math.PI * t), z = 0.74 - 2.09 * t;
                V a = V.of(x0 + 0.07 * (hash(i, q, 165) - 0.5), y + 0.012 * (i & 1), z), b = V.of(x1 + 0.07 * (hash(i, q, 167) - 0.5), y + 0.012 * (i & 1), z);
                s.quad(pa, pb, b, a, m);
                r.capsule(s.w(pb), s.w(b), 0.013, m.shade(0.70));
                pa = a;
                pb = b;
            }
            hoop(r, s.w(x0 + 0.02, h, 0.70), s.wd(0, 0.075, 0), s.wd(0, 0, 0.090), 0.012, 10, ROPE);
        }
        if (stage == 4) {
            // Boughs of fir laid over it all, the needles still on them.
            for (int i = 0; i < 8; i++) {
                double x = -1.4 + i * 0.40, skew = 0.35 * (hash(i) - 0.5);
                V top = V.of(x, h * 0.84, 0.32), foot = V.of(x + skew, 0.10, -1.45);
                r.capsule(s.w(top), s.w(foot), 0.022, 0.012, Mat.of(0x5E4630));
                for (int k = 0; k < 22; k++) {
                    double t = (k + 0.5) / 22, wide = 0.19 * Math.sin(Math.PI * (0.15 + 0.80 * t));
                    V at = top.lerp(foot, t).add(V.UP, 0.02);
                    for (int e = -1; e <= 1; e += 2) {
                        V tip = at.add(V.of(e * wide, 0.05 * hash(k, i, 169) - 0.06, -0.10));
                        r.capsule(s.w(at), s.w(tip), 0.016, 0.007, Mat.of(0x4E6A34).shade(0.78 + 0.44 * hash(k, i, 171 + e)));
                    }
                }
            }
            // What they have: a cask, a sack that is not theirs, bones by the bed.
            s.cask(1.02, 0, 0.98, 0.15, 0.38, Mat.of(0x9A7044));
            s.sack(-1.02, 0, 0.98, 0.85, 0xB49C6C);
            for (int i = 0; i < 3; i++) {
                r.capsule(s.w(0.2 + 0.14 * i, 0.03, 1.02 - 0.05 * i), s.w(0.32 + 0.14 * i, 0.04, 1.10 + 0.03 * i), 0.016, Mat.of(0xDCD2B8));
            }
        }
        r.ellipsoid(s.w(0, 0.03, -0.2), s.wd(1.2, 0, 0), s.wd(0, 0.09, 0), s.wd(0, 0, 0.65), Mat.of(0xA8904E).as(Mat.Grain.SHAG));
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
            V boss = c.add(out, 0.02);
            hoop(r, s.w(boss), s.wd(across.x * 0.49, 0, across.z * 0.49), s.wd(up.x * 0.49, up.y * 0.49, up.z * 0.49), 0.022, 26, IRONWORK);
            hoop(r, s.w(c.add(out, 0.075)), s.wd(across.x * 0.13, 0, across.z * 0.13), s.wd(up.x * 0.13, up.y * 0.13, up.z * 0.13), 0.014, 14, IRONWORK);
            for (int k = 0; k < 8; k++) {
                double b = k * Math.PI / 4 + 0.39;
                V in = c.add(out, 0.074).add(across, 0.17 * Math.cos(b)).add(up, 0.17 * Math.sin(b)), far = c.add(out, 0.036).add(across, 0.44 * Math.cos(b)).add(up, 0.44 * Math.sin(b));
                r.capsule(s.w(in), s.w(far), 0.013, i == 1 ? Mat.of(0x8A3A30) : Mat.of(0xE0D8C0));
                r.sphere(s.w(far), 0.021, LEAD);
            }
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
        Mat wood = Mat.of(0x8A6038).as(Mat.Grain.TIMBER), dark = Mat.of(0x5C3E24).as(Mat.Grain.TIMBER), board = Mat.of(0x9A7046).as(Mat.Grain.TIMBER), iron = Mat.metal(0x5A5C60);
        double hub = CART_WHEEL;
        for (int e = -1; e <= 1; e += 2) {
            double x = e * 0.35, roll = turn / (double) CART_TURNS * 2 * Math.PI / SPOKES;
            V c = local(l, f, x, hub, 0);
            // Felloes in six lengths, an iron tyre shrunk on them.
            for (int i = 0; i < 24; i++) {
                double a = i * Math.PI / 12 + roll, b = a + Math.PI / 12;
                V p = V.UP.mul(Math.cos(a)).add(f, Math.sin(a)), q = V.UP.mul(Math.cos(b)).add(f, Math.sin(b));
                r.capsule(c.add(p, hub - 0.036), c.add(q, hub - 0.036), 0.024, wood.shade(i % 4 == 0 ? 0.70 : 0.94 + 0.10 * hash(i / 4, e, 173)));
                r.capsule(c.add(p, hub - 0.010), c.add(q, hub - 0.010), 0.013, iron);
            }
            for (int i = 0; i < SPOKES; i++) {
                double a = i * 2 * Math.PI / SPOKES + roll;
                V p = V.UP.mul(Math.cos(a)).add(f, Math.sin(a));
                r.capsule(c.add(l, 0.012 * e), c.add(p, 0.285), 0.020, 0.014, wood);
            }
            r.capsule(c.add(l, -0.035 * e), c.add(l, 0.045 * e), 0.056, 0.044, dark);
            for (double q : new double[]{-0.020, 0.030}) {
                hoop(r, c.add(l, q * e), V.UP.mul(0.054), f.mul(0.054), 0.009, 12, iron);
            }
            r.sphere(c.add(l, 0.082 * e), 0.021, iron);
        }
        r.capsule(local(l, f, -0.35, hub, 0), local(l, f, 0.35, hub, 0), 0.028, dark);
        // The bed: five boards on two bearers, staves and two rails at the sides, a board at the head and a tail gate.
        for (int i = 0; i < 5; i++) {
            r.box(local(l, f, -0.216 + i * 0.108, 0.42, -0.04), l.mul(0.050), V.UP.mul(0.018), f.mul(0.52), board.shade(0.84 + 0.30 * hash(i, 1, 175)));
        }
        for (int k = -1; k <= 1; k += 2) {
            r.box(local(l, f, 0, 0.388, -0.04 + k * 0.34), l.mul(0.29), V.UP.mul(0.020), f.mul(0.026), dark);
        }
        for (int e = -1; e <= 1; e += 2) {
            for (int k = 0; k < 2; k++) {
                r.box(local(l, f, e * (0.272 + 0.010 * k), 0.485 + 0.105 * k, -0.04), l.mul(0.011), V.UP.mul(0.036), f.mul(0.53), board.shade(k == 0 ? 0.92 : 1.06));
            }
            for (int i = 0; i < 5; i++) {
                double z = -0.52 + i * 0.24;
                r.capsule(local(l, f, e * 0.286, 0.40, z), local(l, f, e * 0.304, i == 0 || i == 4 ? 0.71 : 0.66, z), 0.015, dark);
                r.sphere(local(l, f, e * 0.302, 0.59, z), 0.009, iron);
            }
            // Shafts, bent in a little, with the hooks for the traces.
            V a = local(l, f, e * 0.24, 0.41, 0.28), b = local(l, f, e * 0.245, 0.45, 0.72), c = local(l, f, e * 0.22, 0.50, CART_SHAFTS + 0.16);
            r.capsule(a, b, 0.026, 0.023, wood);
            r.capsule(b, c, 0.023, 0.017, wood);
            hoop(r, b, V.UP.mul(0.028), l.mul(0.028), 0.008, 10, iron);
        }
        r.box(local(l, f, 0, 0.53, 0.48), l.mul(0.27), V.UP.mul(0.09), f.mul(0.014), board);
        r.box(local(l, f, 0, 0.60, 0.48), l.mul(0.28), V.UP.mul(0.014), f.mul(0.020), dark);
        if (load != 2) {
            r.box(local(l, f, 0, 0.50, -0.565), l.mul(0.26), V.UP.mul(0.055), f.mul(0.012), board.shade(0.9));
        }
        // A pail hung under the tail, a lantern at the head.
        r.capsule(local(l, f, 0.10, 0.36, -0.46), local(l, f, 0.10, 0.27, -0.46), 0.006, ROPE);
        r.capsule(local(l, f, 0.10, 0.20, -0.46), local(l, f, 0.10, 0.25, -0.46), 0.042, 0.052, wood.shade(0.82));
        r.capsule(local(l, f, -0.29, 0.62, 0.50), local(l, f, -0.30, 0.78, 0.52), 0.010, iron);
        r.box(local(l, f, -0.30, 0.73, 0.555), l.mul(0.024), V.UP.mul(0.034), f.mul(0.024), Mat.of(0xD8B870).shine(0.5));
        r.box(local(l, f, -0.30, 0.772, 0.555), l.mul(0.030), V.UP.mul(0.010), f.mul(0.030), iron);
        switch (load) {
            case 1: {
                Mat sack = Mat.of(0xC8B282).as(Mat.Grain.CLOTH), tie = Mat.of(0x6E5636);
                double[][] at = {{-0.13, 0.55, 0.28}, {0.13, 0.55, 0.27}, {-0.13, 0.55, -0.06}, {0.13, 0.55, -0.08},
                    {0.0, 0.55, -0.38}, {0.02, 0.73, 0.10}};
                for (int i = 0; i < at.length; i++) {
                    Mat m = sack.shade(i % 2 == 0 ? 1.02 : 0.88);
                    V c = local(l, f, at[i][0], at[i][1], at[i][2]);
                    r.ellipsoid(c, l.mul(0.135), V.UP.mul(0.105), f.mul(0.175), m);
                    r.capsule(c.add(f, -0.15).add(V.UP, 0.04), c.add(f, -0.20).add(V.UP, 0.065), 0.040, 0.032, m);
                    hoop(r, c.add(f, -0.175).add(V.UP, 0.055), l.mul(0.036), V.UP.mul(0.036), 0.010, 10, tie);
                    for (int k = -1; k <= 1; k += 2) {
                        r.capsule(c.add(f, -0.20).add(V.UP, 0.065), c.add(f, -0.245).add(V.UP, 0.09).add(l, k * 0.035), 0.020, 0.013, m.shade(1.06));
                    }
                    r.capsule(c.add(V.UP, 0.104).add(f, 0.12), c.add(V.UP, 0.104).add(f, -0.09), 0.005, tie);
                }
                break;
            }
            case 2: {
                Mat bark = Mat.of(0x6A5036).as(Mat.Grain.TIMBER), cut = Mat.of(0xD8AE70);
                double[][] at = {{-0.17, 0.53}, {0.0, 0.53}, {0.17, 0.53}, {-0.085, 0.67}, {0.085, 0.67}};
                for (int i = 0; i < at.length; i++) {
                    double back = -0.74 + 0.06 * (i % 3), front = 0.42 + 0.03 * (i % 2);
                    r.capsule(local(l, f, at[i][0], at[i][1], back), local(l, f, at[i][0], at[i][1], front), 0.082, bark.shade(0.84 + 0.32 * hash(i, 1, 177)));
                    for (int e = -1; e <= 1; e += 2) {
                        V end = local(l, f, at[i][0], at[i][1], e < 0 ? back - 0.072 : front + 0.072);
                        r.ellipsoid(end, l.mul(0.066), V.UP.mul(0.066), f.mul(0.014), cut.shade(0.9 + 0.16 * hash(i, e, 179)));
                        for (double q : new double[]{0.020, 0.043}) {
                            hoop(r, end.add(f, e * 0.012), l.mul(q), V.UP.mul(q), 0.0045, 10, Mat.of(0x9A7242));
                        }
                    }
                    // A stub of a branch.
                    r.capsule(local(l, f, at[i][0], at[i][1] + 0.06, -0.34 + 0.13 * i), local(l, f, at[i][0] + 0.02, at[i][1] + 0.115, -0.31 + 0.13 * i), 0.022, 0.017, bark);
                }
                for (double z : new double[]{-0.36, 0.14}) {
                    r.capsule(local(l, f, -0.27, 0.60, z), local(l, f, -0.10, 0.758, z), 0.013, ROPE);
                    r.capsule(local(l, f, -0.10, 0.758, z), local(l, f, 0.10, 0.758, z), 0.013, ROPE);
                    r.capsule(local(l, f, 0.10, 0.758, z), local(l, f, 0.27, 0.60, z), 0.013, ROPE);
                }
                break;
            }
            case 3: {
                Mat basket = Mat.of(0x9A7A4A).as(Mat.Grain.WOVEN);
                for (int i = 0; i < 2; i++) {
                    double z = 0.22 - i * 0.48;
                    r.capsule(local(l, f, 0, 0.53, z), local(l, f, 0, 0.60, z), 0.20, 0.215, basket);
                    hoop(r, local(l, f, 0, 0.735, z), l.mul(0.178), f.mul(0.178), 0.020, 18, Mat.of(0x7E6238));
                    for (int e = -1; e <= 1; e += 2) {
                        hoop(r, local(l, f, e * 0.185, 0.755, z), f.mul(0.045), V.UP.mul(0.045), 0.012, 10, Mat.of(0x7E6238));
                    }
                    for (int k = 0; k < 30; k++) {
                        double a = k * 2.399, q = Math.sqrt((k + 0.5) / 30), d = 0.155 * q;
                        r.sphere(local(l, f, Math.cos(a) * d, 0.815 - 0.075 * q * q, z + Math.sin(a) * d), 0.030 + 0.016 * hash(k, i, 181),
                                Mat.of(k % 4 == 0 ? 0x9A5636 : k % 4 == 1 ? 0x5A5658 : k % 4 == 2 ? 0x6E3E2C : 0x7A6A62).shine(0.2));
                    }
                }
                break;
            }
            case 4: {
                Mat fleece = Mat.of(0xE8E0CC).as(Mat.Grain.FLEECE);
                for (int i = 0; i < 8; i++) {
                    double x = (i % 2 == 0 ? -0.12 : 0.12) * (i < 6 ? 1 : 0.4), z = 0.30 - (i / 2) * 0.30 + (i < 6 ? 0 : 0.42);
                    V c = local(l, f, x, i < 6 ? 0.56 : 0.72, z);
                    r.ellipsoid(c, l.mul(0.150), V.UP.mul(0.135), f.mul(0.158), i % 3 == 0 ? fleece.shade(0.9) : fleece);
                    // Rolled with the clean side out and tied with a twist of its own wool.
                    hoop(r, c, l.mul(0.151), V.UP.mul(0.137), 0.012, 14, Mat.of(0xB8A884));
                }
                r.capsule(local(l, f, -0.29, 0.63, 0.02), local(l, f, 0, 0.862, 0.02), 0.011, ROPE);
                r.capsule(local(l, f, 0, 0.862, 0.02), local(l, f, 0.29, 0.63, 0.02), 0.011, ROPE);
                break;
            }
            default:
                // A halter and an empty sack thrown in the bottom, straws of the last load.
                r.ellipsoid(local(l, f, 0.08, 0.46, 0.22), l.mul(0.14), V.UP.mul(0.03), f.mul(0.16), Mat.of(0xB49E70).as(Mat.Grain.CLOTH));
                for (int k = 0; k < 3; k++) {
                    hoop(r, local(l, f, -0.10, 0.450 + 0.012 * k, -0.16), l.mul(0.085 - 0.012 * k), f.mul(0.085 - 0.012 * k), 0.011, 12, ROPE);
                }
                for (int k = 0; k < 18; k++) {
                    double x = 0.44 * (hash(k, 1, 183) - 0.5), z = -0.52 + 0.94 * hash(k, 2, 183), a = 6.28 * hash(k, 3, 183);
                    r.capsule(local(l, f, x, 0.445, z), local(l, f, x + 0.05 * Math.cos(a), 0.447, z + 0.05 * Math.sin(a)), 0.0055, Mat.of(0xDCBC64));
                }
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
        Structures s = new Structures(r, yaw(variant * 2 + 1 & 7));
        r.ink = 0.5;
        double w = 0.9 + hash(variant * 7 + 1) * 0.4, h = 0.62 + hash(variant * 3 + 2) * 0.3;
        s.crag(V.of(0, 0.33, 0), w * 1.04, h * 1.04, 0.80, LICHENED, variant * 5);
        if (variant % 2 == 1) {
            // A second, smaller stone shouldered against the first.
            s.crag(V.of(0.85, 0.20, 0.4), 0.52, 0.42, 0.44, LICHENED, variant * 5 + 1);
        }
        if (variant >= 2) {
            s.crag(V.of(-0.9, 0.09, 0.5), 0.25, 0.22, 0.23, LICHENED, variant * 5 + 2);
        }
        // Chips the frost has broken off it, grass where the mower's scythe cannot come.
        for (int k = 0; k < 7; k++) {
            double a = k * 0.9 + variant, d = 0.92 + 0.22 * hash(k, variant, 271);
            s.crag(V.of(Math.cos(a) * w * d, 0.02, Math.sin(a) * 0.86 * d), 0.07 + 0.05 * hash(k, variant, 273), 0.06, 0.07, LICHENED, k + 40);
        }
        for (int k = 0; k < 46; k++) {
            double a = k * 2 * Math.PI / 46, d = 0.94 + 0.12 * hash(k, variant, 275), high = 0.12 + 0.17 * hash(k, variant, 277);
            V foot = V.of(Math.cos(a) * w * d, 0, Math.sin(a) * 0.80 * d);
            r.capsule(s.w(foot), s.w(foot.add(V.of(Math.cos(a) * 0.07, high, Math.sin(a) * 0.07))), 0.013, 0.004, Mat.of(k % 3 == 0 ? 0x8CA452 : k % 3 == 1 ? 0x5E7E38 : 0x6E8E42));
        }
    }

    /**
     * A rock: a lump with flat sides split off it, each in a plane of its
     * own, the edges between them a little worn; hx, hy and hz its half
     * lengths.
     */
    private void crag(V c, double hx, double hy, double hz, Mat m, int salt) {
        int planes = 15, around = 40, rows = 22;
        V[] n = new V[planes];
        double[] off = new double[planes];
        for (int i = 0; i < planes; i++) {
            double y = 1 - 2 * (i + 0.5) / planes + 0.10 * (hash(i, salt, 281) - 0.5), a = i * 2.39996 + 1.1 * hash(i, salt, 283) + salt;
            double q = Math.sqrt(Math.max(0, 1 - y * y));
            n[i] = V.of(q * Math.cos(a), y, q * Math.sin(a)).norm();
            off[i] = 0.80 + 0.20 * hash(i, salt, 285);
        }
        V[][] p = new V[rows + 1][around + 1], face = new V[rows + 1][around + 1];
        for (int j = 0; j <= rows; j++) {
            double lat = Math.PI * j / rows - Math.PI / 2;
            for (int i = 0; i <= around; i++) {
                double a = 2 * Math.PI * (i % around) / around;
                V d = V.of(Math.cos(lat) * Math.cos(a), Math.sin(lat), Math.cos(lat) * Math.sin(a));
                double best = 1.0, next = 9;
                int side = -1;
                for (int k = 0; k < planes; k++) {
                    double dot = d.dot(n[k]);
                    if (dot > 0.05) {
                        double at = off[k] / dot;
                        if (at < best) {
                            next = best;
                            best = at;
                            side = k;
                        } else if (at < next) {
                            next = at;
                        }
                    }
                }
                double worn = 0.035 * Math.max(0, 1 - (next - best) / 0.10), rough = 0.022 * (noise(d.x * 6 + salt, d.y * 6, d.z * 6) - 0.5);
                double k = best - worn + rough;
                p[j][i] = V.of(c.x + d.x * k * hx, c.y + d.y * k * hy, c.z + d.z * k * hz);
                V out = side < 0 ? d : n[side].mul(0.86).add(d, 0.14);
                face[j][i] = wd(out.x / hx, out.y / hy, out.z / hz).norm();
            }
        }
        for (int j = 0; j < rows; j++) {
            for (int i = 0; i < around; i++) {
                r.triangle(w(p[j][i]), w(p[j][i + 1]), w(p[j + 1][i + 1]), face[j][i], face[j][i + 1], face[j + 1][i + 1], m);
                r.triangle(w(p[j][i]), w(p[j + 1][i + 1]), w(p[j + 1][i]), face[j][i], face[j + 1][i + 1], face[j + 1][i], m);
            }
        }
    }

    /**
     * An iron mine in the hillside: a mound of grey rock, a timbered adit
     * going into it, and a spoil heap of rust-red ore beside the mouth.
     */
    public static void mine(Raster r) {
        Structures s = new Structures(r, yaw(1));
        r.ink = 0.55;
        // The outcrop: a few great boulders shouldered together.
        double[][] stones = {{0, 0.55, -0.35, 1.05}, {-0.9, 0.38, -0.1, 0.72}, {0.95, 0.4, -0.2, 0.75},
            {0.35, 0.95, -0.7, 0.8}, {-0.45, 0.85, -0.75, 0.7}};
        for (int i = 0; i < stones.length; i++) {
            double[] b = stones[i];
            s.crag(V.of(b[0], b[1], b[2]), b[3] * 1.03, b[3] * 0.76, b[3] * 0.94, LICHENED, 60 + i);
        }
        for (int i = 0; i < 9; i++) {
            double a = 0.3 + i * 0.75, d = 1.30 + 0.35 * hash(i, 1, 291);
            s.crag(V.of(Math.cos(a) * d, 0.03, Math.sin(a) * d * 0.72 - 0.1), 0.10 + 0.09 * hash(i, 2, 291), 0.10, 0.11, LICHENED, 70 + i);
        }
        // The adit: a dark mouth under squared timbers, a second frame seen further in, lagging boards over it.
        s.quad(V.of(-0.36, 0.0, 0.62), V.of(0.36, 0.0, 0.62), V.of(0.36, 0.78, 0.55), V.of(-0.36, 0.78, 0.55), DARK);
        for (int e = -1; e <= 1; e += 2) {
            s.box(e * 0.42, 0.44, 0.68, 0.062, 0.44, 0.062, BEAM);
            s.box(e * 0.29, 0.38, 0.635, 0.030, 0.36, 0.016, BEAM.shade(0.62));
            r.capsule(s.w(e * 0.40, 0.62, 0.74), s.w(e * 0.18, 0.84, 0.74), 0.032, BEAM);
            r.sphere(s.w(e * 0.42, 0.90, 0.76), 0.022, IRONWORK);
        }
        s.box(0, 0.72, 0.635, 0.30, 0.030, 0.016, BEAM.shade(0.62));
        s.box(0, 0.91, 0.69, 0.58, 0.068, 0.070, BEAM);
        for (int i = 0; i < 6; i++) {
            s.box(-0.44 + i * 0.176, 1.00, 0.60 + 0.02 * hash(i, 1, 293), 0.080, 0.022, 0.20, Mat.of(0x7A5836).as(Mat.Grain.TIMBER).shade(0.84 + 0.30 * hash(i, 2, 293)));
        }
        // Rails of wood out of it, a tub of ore on them, a lantern on the post.
        for (int e = -1; e <= 1; e += 2) {
            r.capsule(s.w(e * 0.17, 0.045, 0.60), s.w(e * 0.17, 0.045, 1.72), 0.020, POLE);
        }
        for (int i = 0; i < 6; i++) {
            s.box(0, 0.018, 0.78 + i * 0.18, 0.27, 0.016, 0.034, BEAM);
        }
        s.box(0, 0.26, 1.36, 0.20, 0.13, 0.25, planks(0x7E5A36, 0.10));
        s.box(0, 0.392, 1.36, 0.17, 0.004, 0.22, DARK);
        for (int k = -1; k <= 1; k += 2) {
            s.box(0, 0.26 + k * 0.09, 1.36, 0.210, 0.015, 0.260, IRONWORK);
            for (int e = -1; e <= 1; e += 2) {
                r.ellipsoid(s.w(e * 0.19, 0.095, 1.36 + k * 0.15), s.wd(0.022, 0, 0), s.wd(0, 0.068, 0), s.wd(0, 0, 0.068), IRONWORK);
            }
        }
        for (int i = 0; i < 26; i++) {
            double a = i * 2.39996, q = Math.sqrt((i + 0.5) / 26);
            s.crag(V.of(0.14 * q * Math.cos(a), 0.44 - 0.05 * q * q, 1.36 + 0.19 * q * Math.sin(a)), 0.045, 0.040, 0.045, Mat.of(i % 3 == 0 ? 0x8E4A2E : i % 3 == 1 ? 0x6E3A28 : 0x5E504A), i % 9);
        }
        s.box(0.545, 0.66, 0.77, 0.030, 0.045, 0.030, Mat.of(0xFFD070).glowing());
        s.box(0.545, 0.715, 0.77, 0.038, 0.012, 0.038, IRONWORK);
        // Spoil heap of ore, and a pick left against it.
        Mat ore = Mat.paint((x, y, z, nx, ny, nz, out) -> {
            double k = 0.75 + 0.35 * Math.sin(x * 41 + Math.sin(z * 37) * 3) * Math.sin(y * 33);
            out[0] = 0.52 * k;
            out[1] = 0.26 * k;
            out[2] = 0.16 * k;
        });
        for (int i = 0; i < 60; i++) {
            double a = i * 2.39996, q = Math.sqrt((i + 0.5) / 60);
            double k = 0.055 + 0.045 * hash(i, 1, 295);
            s.crag(V.of(1.08 + 0.42 * q * Math.cos(a), 0.30 * (1 - q * q) + 0.02, 0.78 + 0.34 * q * Math.sin(a)), k, k * 0.85, k, ore, i % 9);
        }
        r.capsule(s.w(0.75, 0.05, 0.95), s.w(0.95, 0.65, 0.85), 0.03, POLE);
        r.capsule(s.w(0.82, 0.62, 0.86), s.w(1.08, 0.66, 0.86), 0.025, Mat.metal(0x7C828C));
    }

    public static void monument(Raster r) {
        Structures s = new Structures(r, yaw(1));
        r.ink = 0.55;
        // Three steps, each stone of them seen, with a worn nosing.
        double[][] steps = {{0.98, 0.0, 0.17}, {0.80, 0.17, 0.17}, {0.62, 0.34, 0.15}};
        for (int k = 0; k < 3; k++) {
            double half = steps[k][0], y = steps[k][1], high = steps[k][2];
            s.box(0, y + high / 2, 0, half, high / 2, half, stone(0x8A8478 + 0x060606 * k, 0.34));
            for (int e = -1; e <= 1; e += 2) {
                r.capsule(s.w(-half, y + high - 0.018, e * half), s.w(half, y + high - 0.018, e * half), 0.026, Mat.of(0xA6A092).as(Mat.Grain.HIDE));
                r.capsule(s.w(e * half, y + high - 0.018, -half), s.w(e * half, y + high - 0.018, half), 0.026, Mat.of(0xA6A092).as(Mat.Grain.HIDE));
            }
        }
        // The die, with a moulding above and below and a bronze plate on each side seen.
        Mat pale = Mat.of(0xB4AE9E).as(Mat.Grain.HIDE), bronze = Mat.metal(0x9A7038), cut = Mat.of(0x5A5648);
        s.box(0, 0.53, 0, 0.50, 0.04, 0.50, pale.shade(0.92));
        s.box(0, 0.80, 0, 0.42, 0.24, 0.42, stone(0xA09A8C, 0.42));
        s.box(0, 1.06, 0, 0.47, 0.03, 0.47, pale);
        s.box(0, 1.11, 0, 0.51, 0.03, 0.51, pale.shade(1.05));
        for (int side = 0; side < 4; side++) {
            boolean front = side < 2;
            double e = side % 2 == 0 ? 1 : -1;
            for (int k = 0; k < 5; k++) {
                double y = 0.92 - k * 0.058, wide = k == 4 ? 0.13 : 0.22 - 0.02 * (k % 2);
                V a = front ? V.of(-wide, y, e * 0.445) : V.of(e * 0.445, y, -wide), b = front ? V.of(wide, y, e * 0.445) : V.of(e * 0.445, y, wide);
                r.capsule(s.w(a), s.w(b), 0.009, Mat.of(0xE0B860));
            }
            s.box(front ? 0 : e * 0.425, 0.80, front ? e * 0.425 : 0, front ? 0.29 : 0.012, 0.18, front ? 0.012 : 0.29, bronze);
            for (int k = 0; k < 4; k++) {
                double u = (k & 1) == 0 ? -0.26 : 0.26, y = 0.80 + ((k & 2) == 0 ? -0.15 : 0.15);
                r.sphere(s.w(front ? u : e * 0.442, y, front ? e * 0.442 : u), 0.016, GOLD);
            }
        }
        // The shaft: tapered, an arris on each edge, bands round it, a sword cut into two faces.
        double b = 0.30, t = 0.17, y0 = 1.14, y1 = 3.35;
        Mat st = stone(0xACA698, 0.44);
        V[] lo = {V.of(-b, y0, -b), V.of(b, y0, -b), V.of(b, y0, b), V.of(-b, y0, b)};
        V[] hi = {V.of(-t, y1, -t), V.of(t, y1, -t), V.of(t, y1, t), V.of(-t, y1, t)};
        for (int i = 0; i < 4; i++) {
            int j = (i + 1) % 4;
            s.quad(lo[i], lo[j], hi[j], hi[i], st);
            r.capsule(s.w(lo[i]), s.w(hi[i]), 0.018, 0.013, pale.shade(1.08));
        }
        for (double q : new double[]{0.02, 0.17, 0.90}) {
            double half = b + (t - b) * q + 0.018, y = y0 + (y1 - y0) * q;
            s.box(0, y, 0, half, 0.032, half, q == 0.90 ? GOLD : pale);
        }
        for (int side = 0; side < 2; side++) {
            V from = V.of(0, 1.68, b - (b - t) * 0.25 + 0.006), to = V.of(0, 2.62, b - (b - t) * 0.67 + 0.006), hilt = V.of(0, 2.92, b - (b - t) * 0.80 + 0.006);
            V guard = from.lerp(to, 1), wide = V.of(0.13, 0, 0);
            V[] p = {from, to, hilt, guard.add(wide), guard.sub(wide)};
            if (side == 1) {
                for (int i = 0; i < p.length; i++) {
                    p[i] = V.of(p[i].z, p[i].y, p[i].x);
                }
            }
            r.capsule(s.w(p[0]), s.w(p[1]), 0.010, 0.034, cut);
            r.capsule(s.w(p[1]), s.w(p[2]), 0.018, cut);
            r.capsule(s.w(p[3]), s.w(p[4]), 0.018, cut);
            r.sphere(s.w(p[2]), 0.032, cut);
        }
        s.box(0, y1 + 0.02, 0, t + 0.05, 0.025, t + 0.05, pale);
        V apex = V.of(0, y1 + 0.38, 0);
        for (int i = 0; i < 4; i++) {
            V up = V.of(0, 0.045, 0);
            s.tri(hi[i].add(up), hi[(i + 1) % 4].add(up), apex, GOLD);
        }
        // Wreaths and flowers laid on the steps, and moss in the corners.
        for (int k = 0; k < 2; k++) {
            V c = k == 0 ? V.of(-0.28, 0.44, 0.88) : V.of(0.88, 0.30, 0.20);
            for (int i = 0; i < 22; i++) {
                double a = i * 2 * Math.PI / 22;
                V at = k == 0 ? c.add(V.of(0.135 * Math.cos(a), 0.135 * Math.sin(a) - 0.05, -0.05 * Math.sin(a))) : c.add(V.of(-0.05 * Math.sin(a), 0.135 * Math.sin(a) + 0.02, 0.135 * Math.cos(a)));
                r.ellipsoid(s.w(at), s.wd(0.034, 0, 0), s.wd(0, 0.026, 0), s.wd(0, 0, 0.034), Mat.of(i % 3 == 0 ? 0x7C9A4A : 0x4C7034));
                if (i % 5 == 0) {
                    r.sphere(s.w(at.add(V.of(0.012, 0.012, 0.03))), 0.022, Mat.of(i % 2 == 0 ? 0xC03A34 : 0xE8E0D0));
                }
            }
        }
        for (int i = 0; i < 16; i++) {
            double x = 0.30 + 0.24 * hash(i, 1, 151), z = 0.86 + 0.09 * hash(i, 2, 151);
            V foot = s.w(x, 0.18, z), head = s.w(x + 0.05 * (hash(i, 3, 151) - 0.5), 0.27 + 0.05 * hash(i, 4, 151), z + 0.05);
            r.capsule(foot, head, 0.008, Mat.of(0x5C7C3A));
            r.sphere(head, 0.021, Mat.of(new int[]{0xE8C848, 0xC84038, 0xE8E4DC, 0x8A58B0}[i & 3]));
        }
    }

    // --------------------------------------------------------- animated bits

    public static final int BANNER_FRAMES = 8;

    /** A pole and a faction cloth, flapping. */
    public static void banner(Raster r, int frame) {
        r.ink = 0.7;
        double h = 3.6;
        Mat shaft = Mat.of(0x7A5430).as(Mat.Grain.TIMBER), thread = Mat.of(0xD8B048);
        r.capsule(V.of(0, 0, 0), V.of(0, h, 0), 0.05, 0.04, shaft);
        // A gilt spearhead on a collar, a cord with tassels, bands of iron where the shaft is spliced.
        r.capsule(V.of(0, h - 0.03, 0), V.of(0, h + 0.03, 0), 0.060, 0.060, GOLD);
        r.capsule(V.of(0, h + 0.05, 0), V.of(0, h + 0.13, 0), 0.030, 0.058, GOLD);
        r.capsule(V.of(0, h + 0.13, 0), V.of(0, h + 0.27, 0), 0.058, 0.006, GOLD);
        for (double y : new double[]{0.62, 0.70, 1.55, 1.63}) {
            hoop(r, V.of(0, y, 0), V.of(0.050, 0, 0), V.of(0, 0, 0.050), 0.012, 12, IRONWORK);
        }
        double phase = frame * 2 * Math.PI / BANNER_FRAMES;
        V along = View.RIGHT.mul(0.6).add(View.TOWARD.mul(-0.8));
        along = V.of(along.x, 0, along.z).norm();
        V side = V.UP.cross(along).norm();
        int cols = 30, rows = 14;
        V[][] at = new V[cols + 1][rows + 1], n = new V[cols + 1][rows + 1];
        for (int i = 0; i <= cols; i++) {
            for (int j = 0; j <= rows; j++) {
                double u = i / (double) cols, v = j / (double) rows;
                at[i][j] = flying(along, side, phase, u, v);
                n[i][j] = flying(along, side, phase, u + 0.01, v).sub(at[i][j]).cross(flying(along, side, phase, u, v + 0.01).sub(at[i][j])).norm();
            }
        }
        Mat cloth = Mat.team(1.25).as(Mat.Grain.CLOTH), hem = Mat.team(0.82).as(Mat.Grain.CLOTH);
        for (int i = 0; i < cols; i++) {
            for (int j = 0; j < rows; j++) {
                if (torn((i + 0.5) / cols, (j + 0.5) / rows)) {
                    continue;
                }
                Mat m = j == 0 || j == rows - 1 || i < 2 ? hem : cloth;
                r.triangle(at[i][j], at[i + 1][j], at[i + 1][j + 1], n[i][j], n[i + 1][j], n[i + 1][j + 1], m);
                r.triangle(at[i][j], at[i + 1][j + 1], at[i][j + 1], n[i][j], n[i + 1][j + 1], n[i][j + 1], m);
            }
        }
        // Gold braid along the edges, and the rings that hold it to the shaft.
        for (int i = 0; i < 36; i++) {
            double u = i / 36.0, w = (i + 1) / 36.0;
            r.capsule(flying(along, side, phase, u, 0.006), flying(along, side, phase, w, 0.006), 0.014, thread);
            r.capsule(flying(along, side, phase, u, 0.994), flying(along, side, phase, w, 0.994), 0.014, thread);
        }
        for (int i = 0; i < 12; i++) {
            double u = i / 12.0, w = (i + 1) / 12.0;
            for (int e = 0; e < 2; e++) {
                V a = flying(along, side, phase, 1 - 0.18 * u, e + (1 - 2 * e) * 0.5 * u), b = flying(along, side, phase, 1 - 0.18 * w, e + (1 - 2 * e) * 0.5 * w);
                r.capsule(a, b, 0.014, thread);
                r.capsule(a, a.add(along, 0.045).add(V.UP, -0.02), 0.009, 0.005, thread);
            }
        }
        for (int i = 0; i < 6; i++) {
            V ring = flying(along, side, phase, 0, 0.04 + 0.184 * i);
            hoop(r, V.of(0, ring.y, 0), V.of(0.056, 0, 0), V.of(0, 0, 0.056), 0.012, 12, i % 2 == 0 ? thread : IRONWORK);
        }
        // A sword and a crown over it, worked in gold thread on either face.
        double[][] lines = {{0.40, 0.90, 0.40, 0.42}, {0.31, 0.44, 0.49, 0.44}, {0.40, 0.42, 0.40, 0.335}, {0.28, 0.26, 0.52, 0.26}, {0.28, 0.21, 0.52, 0.21},
            {0.28, 0.26, 0.265, 0.09}, {0.265, 0.09, 0.335, 0.18}, {0.335, 0.18, 0.40, 0.06}, {0.40, 0.06, 0.465, 0.18}, {0.465, 0.18, 0.535, 0.09}, {0.535, 0.09, 0.52, 0.26}};
        for (int e = -1; e <= 1; e += 2) {
            for (int k = 0; k < lines.length; k++) {
                double[] q = lines[k];
                int parts = k == 0 ? 10 : 4;
                for (int i = 0; i < parts; i++) {
                    double a = i / (double) parts, b = (i + 1) / (double) parts;
                    V from = flying(along, side, phase, q[0] + (q[2] - q[0]) * a, q[1] + (q[3] - q[1]) * a), to = flying(along, side, phase, q[0] + (q[2] - q[0]) * b, q[1] + (q[3] - q[1]) * b);
                    double thick = k == 0 ? 0.012 + 0.024 * Math.min(1, (i + 0.5) / 3.0) : 0.018;
                    r.capsule(from.add(side, e * 0.006), to.add(side, e * 0.006), thick, k == 0 ? Mat.of(0xE8E4DC) : thread);
                }
            }
            for (double[] q : new double[][]{{0.40, 0.335}, {0.265, 0.09}, {0.40, 0.06}, {0.535, 0.09}}) {
                r.sphere(flying(along, side, phase, q[0], q[1]).add(side, e * 0.008), 0.027, thread);
            }
        }
        // The cord hangs from the collar and swings with the cloth.
        for (int e = 0; e < 2; e++) {
            V from = V.of(0, h - 0.02, 0), to = from.add(along, 0.10 + 0.08 * e + 0.03 * Math.sin(phase + e)).add(V.UP, -0.52 - 0.16 * e).add(side, 0.10 + 0.03 * Math.sin(phase + 1 + e));
            V mid = from.lerp(to, 0.5).add(along, 0.06);
            r.capsule(from, mid, 0.011, thread);
            r.capsule(mid, to, 0.011, thread);
            r.sphere(to, 0.028, thread);
            r.capsule(to, to.add(V.UP, -0.13), 0.022, 0.034, thread.shade(0.86));
        }
    }

    /** A point of the cloth on a banner's staff: u outward from it, v down, in the wind. */
    private static V flying(V along, V side, double phase, double u, double v) {
        double wave = Math.sin(phase - u * 5.0) * 0.16 * u + Math.sin(phase * 2 - u * 11.0 + v * 2.2) * 0.030 * u;
        double sag = -0.12 * u * u + 0.02 * u * Math.sin(phase - u * 4 + 1);
        return along.mul(1.9 * u + 0.05).add(V.UP, 3.48 - 1.15 * v + sag).add(side, wave);
    }

    /** Whether that point is in the notch of the swallow tail. */
    private static boolean torn(double u, double v) {
        return u > 0.82 && Math.abs(v - 0.5) < (u - 0.82) / 0.18 * 0.5;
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
        double band = (y * 9.0) - Math.floor(y * 9.0), u = along(x, z, nx, nz);
        double k = band < 0.16 ? 0.72 : 0.90 + 0.05 * Math.sin(y * 210 + 5 * noise(u * 3, y * 9, 3)) + 0.14 * (noise(u * 5, y * 30, 5) - 0.5);
        // Weed and wet at the water line.
        k *= 1 - 0.34 * smooth(1 - y / 0.13);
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
    private static final Mat GUNWALE = Mat.of(0x4A3018).as(Mat.Grain.TIMBER);
    private static final Mat THWART = Mat.of(0x9A7044).as(Mat.Grain.TIMBER);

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
        // The strakes lap: a dark line under each, and rivets in a row along it.
        for (int i = 0; i < nz; i++) {
            for (int seam : new int[]{1, 2, 3, nt - 3, nt - 2, nt - 1}) {
                V a = outer[i][seam], b = outer[i + 1][seam];
                if (!front || near(a, b, b)) {
                    r.capsule(a.add(nOut[i][seam], -0.004), b.add(nOut[i + 1][seam], -0.004), 0.010, Mat.of(0x2E2014));
                    r.sphere(a.lerp(b, 0.5).add(nOut[i][seam], 0.004).add(V.UP, 0.022), 0.0085, Mat.metal(0x8A8478));
                }
            }
        }
        if (!front) {
            // Ribs, boards on the bottom, a coil of line in the bow.
            for (int i = 2; i < nz - 1; i += 2) {
                for (int j = 0; j < nt; j++) {
                    r.capsule(inner[i][j].add(V.UP, 0.006), inner[i][j + 1].add(V.UP, 0.006), 0.019, Mat.of(0x7A5632).as(Mat.Grain.TIMBER));
                }
            }
            for (int k = -2; k <= 2; k++) {
                double end = length * (0.74 - 0.10 * Math.abs(k));
                r.box(local(left, fwd, k * width * 0.17, 0.035, 0), left.mul(width * 0.078), V.UP.mul(0.010), fwd.mul(end), Mat.of(0x8A6440).as(Mat.Grain.TIMBER).shade(0.80 + 0.26 * hash(k + 3, 7, 301)));
            }
            for (int k = 0; k < 4; k++) {
                hoop(r, local(left, fwd, 0, 0.075 + 0.022 * k, length * 0.70), left.mul(0.095 - 0.012 * k), fwd.mul(0.095 - 0.012 * k), 0.013, 14, ROPE.shade(0.86 + 0.07 * k));
            }
        }
        // Rims along both sheers, and the stem and stern posts.
        for (int i = 0; i < nz; i++) {
            for (int side : new int[]{0, nt}) {
                V a = outer[i][side], b = outer[i + 1][side];
                if (!front || near(a, b, b)) {
                    r.capsule(a, b, 0.035, GUNWALE);
                    r.capsule(a.add(V.UP, 0.026), b.add(V.UP, 0.026), 0.016, Mat.of(0x8E683E).as(Mat.Grain.TIMBER));
                }
            }
        }
        // Thole pins for the oars, with a strop of hide.
        for (int e = -1; e <= 1; e += 2) {
            for (double pin : new double[]{0.24, 0.35}) {
                double z = pin * length / BOAT_HALF_LENGTH, u = z / length, half = width * Math.pow(1 - Math.pow(Math.abs(u), 1.7), 0.65);
                V foot = local(left, fwd, e * half, 0.40 + 0.12 * u * u, z);
                if (!front || near(foot, foot, foot)) {
                    r.capsule(foot, foot.add(V.UP, 0.095), 0.014, 0.011, Mat.of(0xC0A070));
                    hoop(r, foot.add(V.UP, 0.055), left.mul(0.017), fwd.mul(0.017), 0.007, 8, TAR);
                }
            }
        }
        if (!front) {
            V stem = local(left, fwd, 0, 0.55, length * 1.02);
            r.capsule(local(left, fwd, 0, 0.1, length * 0.98), stem, 0.04, GUNWALE);
            r.capsule(stem, stem.add(V.UP, 0.075).add(fwd, 0.035), 0.040, 0.030, GUNWALE);
            hoop(r, stem.add(fwd, 0.035).add(V.UP, -0.06), V.UP.mul(0.036), left.mul(0.036), 0.010, 12, IRONWORK);
            r.capsule(local(left, fwd, 0, 0.1, -length * 0.98), local(left, fwd, 0, 0.56, -length * 1.01), 0.036, GUNWALE);
            // Two thwarts: the rower's bench amidships and one aft.
            for (double tz : thwarts) {
                double half = width * Math.pow(Math.max(0, 1 - Math.pow(Math.abs(tz / length), 2.6)), 0.65);
                r.box(local(left, fwd, 0, 0.26, tz), left.mul(half - 0.04), V.UP.mul(0.025), fwd.mul(0.09), THWART);
                r.box(local(left, fwd, 0, 0.292, tz - 0.075), left.mul(half - 0.05), V.UP.mul(0.006), fwd.mul(0.010), THWART.shade(0.62));
            }
        }
    }

    private static final Mat TAR = Mat.of(0x35281C), CORK = Mat.of(0xB88A50).as(Mat.Grain.HIDE), MESH = Mat.of(0x9A8862).as(Mat.Grain.WOVEN);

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

    private static final Mat OAR = Mat.of(0xA07A4C).as(Mat.Grain.TIMBER);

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
            for (int seam : new int[]{1, 2, 4, nt - 4, nt - 2, nt - 1}) {
                r.capsule(at[i][seam].add(n[i][seam], -0.004), at[i + 1][seam].add(n[i + 1][seam], -0.004), 0.008, Mat.of(0x2E2014));
                r.sphere(at[i][seam].lerp(at[i + 1][seam], 0.5).add(n[i][seam], 0.004).add(V.UP, 0.020), 0.0085, Mat.metal(0x8A8478));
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
        // A plank let in new, the mallet and the caulking iron by it, curls of shavings.
        for (int i = 6; i < 12; i++) {
            r.triangle(at[i][nt - 5].add(n[i][nt - 5], 0.006), at[i + 1][nt - 5].add(n[i + 1][nt - 5], 0.006), at[i + 1][nt - 4].add(n[i + 1][nt - 4], 0.006), n[i][nt - 5], n[i + 1][nt - 5], n[i + 1][nt - 4], Mat.of(0xD0A468));
            r.triangle(at[i][nt - 5].add(n[i][nt - 5], 0.006), at[i + 1][nt - 4].add(n[i + 1][nt - 4], 0.006), at[i][nt - 4].add(n[i][nt - 4], 0.006), n[i][nt - 5], n[i + 1][nt - 4], n[i][nt - 4], Mat.of(0xD0A468));
        }
        r.capsule(local(left, fwd, -0.70, 0.045, -0.34), local(left, fwd, -0.86, 0.045, -0.52), 0.016, POLE);
        r.capsule(local(left, fwd, -0.74, 0.050, -0.29), local(left, fwd, -0.64, 0.050, -0.37), 0.040, BEAM);
        r.capsule(local(left, fwd, -0.92, 0.030, -0.28), local(left, fwd, -0.84, 0.030, -0.16), 0.012, 0.018, IRONWORK);
        for (int i = 0; i < 12; i++) {
            double x = -0.58 - 0.34 * hash(i, 1, 303), z = -0.75 + 0.60 * hash(i, 2, 303);
            hoop(r, local(left, fwd, x, 0.025, z), left.mul(0.022), V.UP.mul(0.018), 0.006, 7, Mat.of(0xE0BE84));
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

    private static final Mat L_RUST = Mat.metal(0x8E7E74), L_HOLLOW = Mat.of(0x241C16), L_FLETCH = Mat.of(0xE0DCD0);

    /**
     * Gear broken in a fight: 0 half a shield, 1 a helmet, 2 a snapped shaft,
     * 3 the stump of a sword, 4 a bow with its string gone, 5 a quiver spilt,
     * 6 an axe off its haft, 7 a trampled banner, 8 a whole shield face
     * down, 9 a mail coat's sleeve and a glove.
     */
    public static void litter(Raster r, int kind, int direction) {
        V f = View.facing(direction);
        V l = V.UP.cross(f).norm();
        r.ink = 0.8;
        switch (kind) {
            case 0: {
                // Split down the grain, the raw wood showing along the break, the iron rim sprung loose.
                V prev = null;
                for (int k = 0; k < 7; k++) {
                    double x = 0.02 + k * 0.057, half = Math.sqrt(Math.max(0.012, 0.175 - x * x)) * (k == 0 ? 0.72 : k == 1 ? 0.92 : 1), up = 0.05 + 0.022 * k;
                    r.box(l.mul(x).add(V.UP, up).add(f, k == 0 ? 0.05 : 0), l.mul(0.0265).add(V.UP, 0.010), V.UP.mul(0.018), f.mul(half), k == 0 ? L_RAW : k == 3 ? Mat.team(0.62) : L_PAINT);
                    for (int e = -1; e <= 1; e += 2) {
                        if (k < 2) {
                            V tip = l.mul(x).add(V.UP, up).add(f, e * half + (k == 0 ? 0.05 : 0));
                            r.capsule(tip, tip.add(f, e * 0.09).add(l, -0.02), 0.022, 0.003, L_RAW);
                        }
                    }
                }
                for (int k = 0; k <= 12; k++) {
                    double a = -1.45 + k * 2.9 / 12;
                    V p = l.mul(0.425 * Math.cos(a)).add(f, 0.425 * Math.sin(a)).add(V.UP, 0.055 + 0.16 * Math.cos(a) + (k > 10 ? 0.07 * (k - 10) : 0));
                    if (prev != null) {
                        r.capsule(prev, p, 0.017, L_IRON);
                    }
                    prev = p;
                }
                r.sphere(l.mul(0.08).add(V.UP, 0.085), 0.075, L_STEEL);
                for (int k = 0; k < 4; k++) {
                    double a = 0.6 + k * 1.57;
                    r.sphere(l.mul(0.09 + 0.10 * Math.cos(a)).add(f, 0.10 * Math.sin(a)).add(V.UP, 0.105), 0.013, L_IRON);
                }
                r.box(l.mul(-0.24).add(V.UP, 0.03).add(f, 0.16), l.mul(0.03), V.UP.mul(0.015), f.mul(0.15).add(l, 0.05), L_RAW);
                r.box(l.mul(-0.33).add(V.UP, 0.03).add(f, -0.14), l.mul(0.026), V.UP.mul(0.014), f.mul(0.10).add(l, -0.06), L_PAINT);
                break;
            }
            case 1:
                // On its side, the hollow of it to one way, dented; a brow band, the nasal, a torn strap.
                r.ellipsoid(V.UP.mul(0.13), f.mul(0.17), V.UP.mul(0.13), l.mul(0.14), L_STEEL);
                r.ellipsoid(V.UP.mul(0.12).add(f, -0.10), f.mul(0.085), V.UP.mul(0.10), l.mul(0.11), L_HOLLOW);
                r.ellipsoid(V.UP.mul(0.215).add(f, 0.07).add(l, 0.05), f.mul(0.045), V.UP.mul(0.03), l.mul(0.04), L_IRON.shade(0.6));
                for (int k = 0; k < 16; k++) {
                    double a = k * Math.PI / 8, b = (k + 1) * Math.PI / 8;
                    r.capsule(f.mul(-0.085).add(l, 0.133 * Math.cos(a)).add(V.UP, 0.13 + 0.122 * Math.sin(a)), f.mul(-0.085).add(l, 0.133 * Math.cos(b)).add(V.UP, 0.13 + 0.122 * Math.sin(b)), 0.016, L_RUST);
                }
                r.capsule(V.UP.mul(0.25).add(f, -0.06), V.UP.mul(0.17).add(f, 0.15), 0.022, L_RUST);
                r.capsule(V.UP.mul(0.24).add(f, -0.09), V.UP.mul(0.22).add(f, -0.21), 0.026, 0.018, L_STEEL);
                r.capsule(V.UP.mul(0.05).add(f, -0.14).add(l, 0.08), V.UP.mul(0.02).add(f, -0.32).add(l, 0.12), 0.014, L_LEATHER);
                break;
            case 2: {
                V a = f.mul(-0.70).add(V.UP, 0.04), b = f.mul(-0.05).add(V.UP, 0.05);
                r.capsule(a, b, 0.03, L_WOOD);
                splinters(r, b, f, 0.028, 0.16, 3 + direction);
                V c = f.mul(0.16).add(l, 0.18).add(V.UP, 0.04), d = f.mul(0.52).add(l, 0.42).add(V.UP, 0.04), way = d.sub(c).norm(), side = V.UP.cross(way).norm();
                r.capsule(c, d, 0.03, L_WOOD);
                splinters(r, c, way.mul(-1), 0.026, 0.13, 7 + direction);
                // The head: a socket, a leaf with a rib down it, and the thong that bound it.
                r.capsule(d.add(way, -0.05), d.add(way, 0.05), 0.040, 0.030, L_IRON);
                V neck = d.add(way, 0.05), broad = d.add(way, 0.13), tip = d.add(way, 0.30);
                r.quad(neck, broad.add(side, 0.058), tip, broad.add(side, -0.058), L_STEEL);
                r.capsule(neck, tip, 0.014, 0.003, L_STEEL.shade(1.15));
                for (int k = 0; k < 3; k++) {
                    r.capsule(d.add(way, -0.08 - k * 0.022).add(side, -0.034).add(V.UP, 0.01), d.add(way, -0.08 - k * 0.022).add(side, 0.034).add(V.UP, 0.01), 0.010, L_LEATHER);
                }
                break;
            }
            case 3: {
                V a = f.mul(-0.32).add(V.UP, 0.05);
                r.capsule(a, a.add(f, 0.16), 0.034, L_LEATHER);
                for (int k = 0; k < 4; k++) {
                    r.capsule(a.add(f, 0.03 + k * 0.034).add(l, -0.034).add(V.UP, 0.012), a.add(f, 0.045 + k * 0.034).add(l, 0.034).add(V.UP, 0.012), 0.008, L_ROPE);
                }
                r.sphere(a, 0.045, L_GOLD);
                r.capsule(a.add(f, 0.18).add(l, -0.13), a.add(f, 0.18).add(l, 0.13), 0.03, L_GOLD);
                V s0 = a.add(f, 0.19), s1 = a.add(f, 0.47), t0 = a.add(f, 0.58).add(l, 0.10), t1 = a.add(f, 0.92).add(l, 0.20), across = l.mul(0.054);
                // The blade broke aslant, bright in the break; notched along the edge.
                r.quad(s0.sub(across), s0.add(across), s1.add(across).add(f, 0.05), s1.sub(across).add(f, -0.04), L_STEEL);
                r.capsule(s0, s1, 0.013, L_IRON);
                r.capsule(s1.add(across).add(f, 0.05), s1.sub(across).add(f, -0.04), 0.010, L_STEEL.shade(1.3));
                V bl = l.mul(0.048).add(f, -0.014);
                r.quad(t0.sub(bl).add(f, -0.03), t0.add(bl).add(f, 0.04), t1.add(bl.mul(0.55)), t1.sub(bl.mul(0.55)), L_STEEL);
                r.triangle(t1.add(bl.mul(0.55)), t1.add(f, 0.10).add(l, 0.03), t1.sub(bl.mul(0.55)), L_STEEL);
                r.capsule(t0, t1, 0.011, L_IRON);
                break;
            }
            case 4: {
                // Snapped at the grip; the string holds the halves together yet.
                V grip = l.mul(0.10).add(V.UP, 0.05), prevA = grip, prevB = grip.add(l, 0.07).add(f, 0.02);
                for (int k = 1; k <= 7; k++) {
                    double t = k / 7.0;
                    V a = grip.add(f, -0.66 * t).add(l, -0.30 * t * t), b = grip.add(l, 0.07 + 0.20 * t - 0.44 * t * t).add(f, 0.02 + 0.60 * t);
                    r.capsule(prevA, a, 0.032 - 0.0025 * k, L_WOOD);
                    r.capsule(prevB, b, 0.032 - 0.0025 * k, L_WOOD);
                    prevA = a;
                    prevB = b;
                }
                splinters(r, grip, f.add(l, 0.3).norm(), 0.024, 0.12, direction);
                r.capsule(grip.add(f, -0.03), grip.add(f, -0.13).add(l, -0.01), 0.036, L_LEATHER);
                V mid = f.mul(0.05).add(l, -0.34).add(V.UP, 0.02), last = prevA;
                for (int k = 1; k <= 10; k++) {
                    double t = k / 10.0;
                    V p = prevA.mul((1 - t) * (1 - t)).add(mid, 2 * t * (1 - t)).add(prevB, t * t);
                    r.capsule(last, p, 0.009, L_STRING);
                    last = p;
                }
                break;
            }
            case 5: {
                V a = f.mul(-0.34).add(V.UP, 0.09), b = f.mul(0.12).add(V.UP, 0.10);
                r.capsule(a, b, 0.085, 0.100, L_LEATHER);
                r.capsule(b.add(f, 0.055), b.add(f, 0.075), 0.088, L_HOLLOW);
                r.capsule(b.add(f, 0.03).add(l, -0.09), b.add(f, 0.03).add(l, 0.09).add(V.UP, 0.02), 0.022, L_LEATHER.shade(1.35));
                r.capsule(a.add(l, 0.07), a.add(l, 0.30).add(f, 0.16).add(V.UP, -0.07), 0.017, L_LEATHER.shade(0.8));
                r.capsule(a.add(l, 0.30).add(f, 0.16).add(V.UP, -0.07), b.add(l, 0.10).add(V.UP, -0.05), 0.017, L_LEATHER.shade(0.8));
                for (int k = 0; k < 7; k++) {
                    double turn = -0.55 + 0.19 * k + 0.12 * hash(k, 3, 7);
                    V way = f.mul(Math.cos(turn)).add(l, Math.sin(turn)), from = b.add(way, 0.02 + 0.10 * hash(k, 5, 7)).add(V.UP, -0.04 - 0.02 * (k & 1)), to = from.add(way, k % 3 == 0 ? 0.30 : 0.50);
                    r.capsule(from, to, 0.012, L_WOOD.shade(1.25));
                    if (k % 3 == 0) {
                        r.capsule(to, to.add(way, 0.06).add(l, 0.02), 0.010, 0.002, L_RAW);
                    } else {
                        // Laid in the quiver point down: the feathers are at this end.
                        V side = V.UP.cross(way).norm();
                        r.quad(to.add(way, -0.13), to.add(way, -0.11).add(side, 0.034), to.add(way, -0.01).add(side, 0.030), to, L_FLETCH);
                        r.quad(to.add(way, -0.13), to.add(way, -0.11).add(side, -0.034), to.add(way, -0.01).add(side, -0.030), to, k % 2 == 0 ? L_PAINT : L_FLETCH.shade(0.8));
                    }
                }
                break;
            }
            case 6: {
                V a = f.mul(-0.62).add(V.UP, 0.04), b = f.mul(0.14).add(l, 0.06).add(V.UP, 0.05);
                r.capsule(a, b, 0.030, 0.034, L_WOOD);
                splinters(r, b, f, 0.030, 0.14, 21 + direction);
                r.capsule(a.add(f, 0.03), a.add(f, 0.20).add(l, 0.014), 0.035, L_LEATHER);
                // The head, thrown clear: the eye, a flaring blade, the edge ground bright.
                V eye = f.mul(0.40).add(l, -0.16).add(V.UP, 0.05), out = l.mul(-0.75).add(f, 0.66).norm(), up = V.UP.cross(out).norm();
                r.box(eye, out.mul(0.055), up.mul(0.055), V.UP.mul(0.036), L_IRON);
                r.ellipsoid(eye.add(V.UP, 0.030), out.mul(0.026), up.mul(0.030), V.UP.mul(0.010), L_HOLLOW);
                V n0 = eye.add(out, 0.05).add(up, 0.045), n1 = eye.add(out, 0.05).add(up, -0.045), e0 = eye.add(out, 0.23).add(up, 0.150), e1 = eye.add(out, 0.23).add(up, -0.150), em = eye.add(out, 0.275);
                r.quad(n0.add(V.UP, 0.02), e0.add(V.UP, 0.01), em.add(V.UP, 0.01), n1.add(V.UP, 0.02), L_IRON);
                r.triangle(n1.add(V.UP, 0.02), em.add(V.UP, 0.01), e1.add(V.UP, 0.01), L_IRON);
                r.capsule(e0.add(V.UP, 0.01), em.add(V.UP, 0.01), 0.015, L_STEEL.shade(1.15));
                r.capsule(em.add(V.UP, 0.01), e1.add(V.UP, 0.01), 0.015, L_STEEL.shade(1.15));
                break;
            }
            case 7: {
                V a = f.mul(-0.78).add(V.UP, 0.04), b = f.mul(0.40).add(V.UP, 0.05);
                r.capsule(a, b, 0.028, L_WOOD);
                splinters(r, a, f.mul(-1), 0.025, 0.14, 31 + direction);
                r.capsule(b, b.add(f, 0.14), 0.040, 0.003, L_GOLD);
                // The cloth in folds on the ground, torn at the end, trodden with mud.
                int n = 13;
                for (int k = 0; k < n; k++) {
                    double u0 = k / (double) n, u1 = (k + 1.0) / n;
                    double y0 = 0.045 + 0.045 * Math.sin(u0 * 15 + 0.6), y1 = 0.045 + 0.045 * Math.sin(u1 * 15 + 0.6), torn = k > 9 ? 0.10 * hash(k, 1, direction) : 0;
                    V p0 = f.mul(0.34 - 0.10 * u0).add(l, 0.62 * u0).add(V.UP, y0), p1 = f.mul(0.34 - 0.10 * u1).add(l, 0.62 * u1).add(V.UP, y1);
                    V q1 = f.mul(-0.16 - 0.06 * u1 + torn).add(l, 0.60 * u1).add(V.UP, y1 * 0.8), q0 = f.mul(-0.16 - 0.06 * u0 + torn).add(l, 0.60 * u0).add(V.UP, y0 * 0.8);
                    V m0 = p0.lerp(q0, 0.42), m1 = p1.lerp(q1, 0.42), k0 = p0.lerp(q0, 0.58), k1 = p1.lerp(q1, 0.58);
                    double lit = 0.72 + 0.26 * Math.cos(u0 * 15 + 0.6);
                    r.quad(p0, p1, m1, m0, Mat.team(lit));
                    r.quad(m0, m1, k1, k0, L_FLETCH.shade(lit));
                    r.quad(k0, k1, q1, q0, k % 5 == 3 ? Mat.of(0x5A4630) : Mat.team(lit * 0.92));
                }
                break;
            }
            case 8: {
                // Face down: the boards of the back, the bar and the straps, a notch hewn in the edge.
                int boards = 9;
                for (int k = 0; k < boards; k++) {
                    double x = -0.40 + 0.80 * (k + 0.5) / boards, half = Math.sqrt(Math.max(0.01, 0.18 - x * x));
                    r.box(l.mul(x).add(V.UP, 0.10 - 0.30 * x * x).add(f, k == 6 ? -0.05 : 0), l.mul(0.0435).add(V.UP, -0.026 * x), V.UP.mul(0.014), f.mul(k == 6 ? half - 0.05 : half), L_WOOD.shade(0.82 + 0.36 * hash(k, 3, 5)));
                }
                V prev = null;
                for (int k = 0; k <= 24; k++) {
                    double a = k * Math.PI / 12;
                    V p = l.mul(0.425 * Math.cos(a)).add(f, 0.425 * Math.sin(a)).add(V.UP, 0.10 - 0.30 * Math.pow(0.425 * Math.cos(a), 2));
                    if (prev != null && k != 4) {
                        r.capsule(prev, p, 0.018, k % 3 == 0 ? L_PAINT : L_IRON);
                    }
                    prev = p;
                }
                r.box(V.UP.mul(0.125), l.mul(0.34), V.UP.mul(0.016), f.mul(0.030), L_WOOD.shade(1.2));
                r.ellipsoid(V.UP.mul(0.115), l.mul(0.085), V.UP.mul(0.014), f.mul(0.085), L_HOLLOW);
                r.capsule(l.mul(-0.07).add(V.UP, 0.145), l.mul(0.07).add(V.UP, 0.145), 0.022, L_LEATHER);
                r.capsule(l.mul(0.22).add(f, -0.13).add(V.UP, 0.11), l.mul(0.24).add(f, 0.13).add(V.UP, 0.15), 0.020, L_LEATHER);
                r.capsule(l.mul(-0.24).add(f, 0.14).add(V.UP, 0.10), l.mul(-0.50).add(f, 0.26).add(V.UP, 0.02), 0.018, L_LEATHER.shade(0.8));
                break;
            }
            default: {
                Mat mail = Mat.metal(0x8E949C).as(Mat.Grain.MAIL);
                r.ellipsoid(V.UP.mul(0.055).add(f, -0.06), f.mul(0.27), V.UP.mul(0.055), l.mul(0.20), mail);
                r.capsule(f.mul(0.10).add(l, 0.10).add(V.UP, 0.05), f.mul(0.36).add(l, 0.28).add(V.UP, 0.04), 0.075, 0.060, mail);
                r.ellipsoid(f.mul(0.41).add(l, 0.315).add(V.UP, 0.04), f.mul(0.020).add(l, 0.015), V.UP.mul(0.035), l.mul(0.038).add(f, -0.030), L_HOLLOW);
                // Links torn off along the hem.
                for (int k = 0; k < 9; k++) {
                    V p = f.mul(-0.32 - 0.10 * hash(k, 1, 3)).add(l, -0.18 + 0.045 * k).add(V.UP, 0.02);
                    r.capsule(p, p.add(l, 0.022), 0.010, Mat.metal(0xA0A6AE));
                }
                // The glove, palm up, its fingers half closed.
                V palm = f.mul(0.06).add(l, -0.36).add(V.UP, 0.05);
                r.ellipsoid(palm, f.mul(0.070), V.UP.mul(0.035), l.mul(0.055), L_LEATHER);
                r.capsule(palm.add(f, -0.06), palm.add(f, -0.17).add(l, -0.02), 0.052, 0.066, L_LEATHER.shade(0.82));
                for (int k = 0; k < 4; k++) {
                    V root = palm.add(f, 0.06).add(l, -0.045 + 0.030 * k);
                    r.capsule(root, root.add(f, 0.065).add(V.UP, 0.020), 0.017, L_LEATHER);
                    r.capsule(root.add(f, 0.065).add(V.UP, 0.020), root.add(f, 0.060).add(V.UP, 0.058), 0.015, 0.012, L_LEATHER);
                }
                r.capsule(palm.add(l, 0.05), palm.add(l, 0.10).add(f, 0.04).add(V.UP, 0.02), 0.018, 0.013, L_LEATHER);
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
            Mat log = Mat.of(0x80603A).as(Mat.Grain.TIMBER).shade(0.86 + 0.28 * hash(i, variant, 191));
            if (broken) {
                double left = 0.25 + 0.45 * rng.nextDouble();
                V stub = base.add(V.UP, left).add(out, 0.12 * (rng.nextDouble() - 0.5));
                r.capsule(base, stub, 0.155, 0.14, log);
                splinters(r, stub, V.UP, 0.125, 0.30, i * 11 + variant);
                V lies = base.add(out, 0.55 + 0.35 * i * (i % 2 == 0 ? 1 : -1)).add(V.UP, 0.13);
                V end = lies.add(out, (i % 2 == 0 ? 1 : -1) * 1.0).add(across, 0.7 * (rng.nextDouble() - 0.5));
                V d = end.sub(lies).norm();
                r.capsule(lies, end, 0.13, 0.12, log);
                splinters(r, lies, d.mul(-1), 0.105, 0.22, i * 13 + variant);
                hewn(r, end, d, 0.122, 0.27, i);
                hoop(r, end.add(d, -0.22), d.cross(V.UP).norm().mul(0.135), V.UP.mul(0.135), 0.022, 12, LASHING);
                continue;
            }
            V top = base.add(V.UP, h).add(across, lean);
            r.capsule(base, top, 0.155, 0.135, log);
            hewn(r, top, V.UP, 0.137, 0.32, i + variant);
            // Knots, a strip of bark left on, a split running down.
            for (int k = 0; k < 4; k++) {
                double y = 0.35 + 1.6 * hash(i * 4 + k, variant, 193), a = Math.PI * 2 * hash(i * 4 + k, variant, 195);
                V d = across.mul(Math.cos(a)).add(out, Math.sin(a)), at = base.lerp(top, y / h).add(d, 0.140);
                r.ellipsoid(at, across.mul(0.026), V.UP.mul(0.034), out.mul(0.026), Mat.of(0x4A3420));
            }
            for (int e = -1; e <= 1; e += 2) {
                double a = Math.PI / 2 * e + 0.9 * (hash(i, variant, 197 + e) - 0.5), y0 = 0.9 * hash(i, variant, 199 + e), y1 = y0 + 0.6 + 0.5 * hash(i, variant, 203 + e);
                V d = across.mul(Math.cos(a)).add(out, Math.sin(a));
                r.capsule(base.lerp(top, y0 / h).add(d, 0.150), base.lerp(top, y1 / h).add(d, 0.140), 0.014, 0.006, i % 2 == 0 ? Mat.of(0x3E2C1C) : Mat.of(0x5A4430));
            }
            // Bound to its neighbours: turns of cord round each log, above and below.
            for (double y : new double[]{0.65, 1.75}) {
                V at = base.lerp(top, y / h);
                for (int k = -1; k <= 1; k++) {
                    hoop(r, at.add(V.UP, k * 0.040), across.mul(0.162).add(V.UP, 0.012), out.mul(0.162), 0.019, 14, LASHING.shade(1.0 + 0.16 * k));
                }
            }
        }
        if (!broken) {
            for (int e = -1; e <= 1; e += 2) {
                V a = across.mul(-0.62).add(out, e * 0.165), b = across.mul(0.62).add(out, e * 0.165);
                r.capsule(a.add(V.UP, 1.75), b.add(V.UP, 1.75), 0.036, LASHING);
                r.capsule(a.add(V.UP, 0.65), b.add(V.UP, 0.65), 0.036, LASHING);
            }
        }
        // Earth trodden in at the foot, packing stones, grass.
        for (int i = 0; i < 14; i++) {
            double e = i % 2 == 0 ? 1 : -1, u = -0.58 + 1.16 * hash(i, variant, 205), d = 0.17 + 0.08 * hash(i, variant, 207);
            V at = across.mul(u).add(out, e * d);
            if (i % 3 == 0) {
                double q = 0.05 + 0.04 * hash(i, variant, 209);
                r.ellipsoid(at.add(V.UP, 0.02), across.mul(q * 1.3), V.UP.mul(q * 0.9), out.mul(q), Mat.of(0x8C877A).shade(0.84 + 0.3 * hash(i, 3, 211)));
            } else {
                for (int k = 0; k < 3; k++) {
                    V tip = at.add(across, 0.07 * (k - 1)).add(V.UP, 0.13 + 0.07 * hash(i, k, 213)).add(out, e * 0.03);
                    r.capsule(at, tip, 0.012, 0.004, Mat.of(k == 1 ? 0x7E9446 : 0x5E7638));
                }
            }
        }
    }

    /** The point of a stake, hewn with an axe in five flats, the wood pale where it is cut. */
    private static void hewn(Raster r, V at, V up, double rad, double high, int salt) {
        V a = Math.abs(up.y) > 0.9 ? V.of(1, 0, 0) : up.cross(V.UP).norm(), b = up.cross(a).norm();
        a = b.cross(up).norm();
        int n = 5;
        V tip = at.add(up, high).add(a, 0.03 * (hash(salt, 1, 215) - 0.5));
        for (int i = 0; i < n; i++) {
            double p = i * 2 * Math.PI / n + salt, q = (i + 1) * 2 * Math.PI / n + salt;
            V c = at.add(a, Math.cos(p) * rad).add(b, Math.sin(p) * rad).add(up, -0.02 - 0.05 * hash(salt, i, 217)), d = at.add(a, Math.cos(q) * rad).add(b, Math.sin(q) * rad).add(up, -0.02 - 0.05 * hash(salt, (i + 1) % n, 217));
            r.triangle(c, d, tip, STAKE_TIP.shade(0.86 + 0.22 * hash(salt, i, 219)));
        }
    }

    /** Where a log has been snapped: the wood torn into slivers. */
    private static void splinters(Raster r, V at, V up, double rad, double high, int salt) {
        V a = Math.abs(up.y) > 0.9 ? V.of(1, 0, 0) : up.cross(V.UP).norm(), b = up.cross(a).norm();
        for (int i = 0; i < 9; i++) {
            double p = i * 2.4, q = rad * Math.sqrt((i + 0.5) / 9), high1 = high * (0.35 + 0.65 * hash(salt, i, 221));
            V foot = at.add(a, Math.cos(p) * q).add(b, Math.sin(p) * q).add(up, 0.06);
            r.capsule(foot, foot.add(up, high1).add(a, 0.04 * (hash(salt, i, 223) - 0.5)), 0.038, 0.005, STAKE_TIP.shade(0.80 + 0.34 * hash(salt, i, 225)));
        }
    }

    /** The gate in a palisade: two stout posts, a beam over them, and its leaves shut or folded back. */
    /** Pictures of the leaves of a gate from open to shut. */
    public static final int GATE_STAGES = 9;

    /** @param stage 0 wide open .. {@link #GATE_STAGES} - 1 shut and barred */
    public static void palisadeGate(Raster r, int way, int stage) {
        boolean shut = stage == GATE_STAGES - 1;
        double ajar = 1 - stage / (GATE_STAGES - 1.0);
        r.ink = 0.6;
        V across = View.facing(way), out = V.UP.cross(across).norm();
        Mat post = Mat.of(0x80603A).as(Mat.Grain.TIMBER), wood = Mat.of(0x8A6440).as(Mat.Grain.TIMBER);
        for (int e = -1; e <= 1; e += 2) {
            V foot = across.mul(e * 1.45);
            r.capsule(foot, foot.add(V.UP, 3.35), 0.20, 0.18, post);
            hewn(r, foot.add(V.UP, 3.35), V.UP, 0.182, 0.37, e + 3);
            for (int k = 0; k < 7; k++) {
                double a = k * 2 * Math.PI / 7 + e;
                r.ellipsoid(foot.add(across, 0.25 * Math.cos(a)).add(out, 0.25 * Math.sin(a)).add(V.UP, 0.03), across.mul(0.10), V.UP.mul(0.085), out.mul(0.09), Mat.of(0x8C877A).shade(0.82 + 0.3 * hash(k, e, 227)));
            }
            // The leaf: six boards, ledges and a brace behind iron straps, all of it studded.
            // It turns on its post: from across the way to out along the road.
            double angle = ajar * Math.PI / 2, hinge = 1;
            V reach = across.mul(-e * Math.cos(angle)).add(out, Math.sin(angle));
            V mid = across.mul(e * (1.28 + 0.12 * ajar)).add(reach, 0.62).add(V.UP, 1.12);
            V wide = reach.mul(-1), thick = V.UP.cross(wide).norm();
            for (int k = 0; k < 6; k++) {
                r.box(mid.add(wide, -0.515 + k * 0.206).add(V.UP, 0.030 * (hash(k, e, 229) - 0.5)), wide.mul(0.098), V.UP.mul(1.02), thick.mul(0.050), wood.shade(0.80 + 0.32 * hash(k, e, 231)));
            }
            for (int side = -1; side <= 1; side += 2) {
                for (int k = -1; k <= 1; k += 2) {
                    V bar = mid.add(V.UP, k * 0.66).add(thick, side * 0.070);
                    r.box(bar, wide.mul(0.60), V.UP.mul(0.085), thick.mul(0.022), wood.shade(0.70));
                    r.box(bar.add(thick, side * 0.028).add(wide, hinge * 0.10), wide.mul(0.50), V.UP.mul(0.030), thick.mul(0.008), IRONWORK);
                    for (int q = 0; q < 6; q++) {
                        r.sphere(bar.add(thick, side * 0.040).add(wide, hinge * 0.10 - 0.44 + q * 0.176), 0.024, LEAD);
                    }
                }
                r.capsule(mid.add(V.UP, -0.58).add(wide, hinge * 0.50).add(thick, side * 0.075), mid.add(V.UP, 0.58).add(wide, -hinge * 0.50).add(thick, side * 0.075), 0.050, wood.shade(0.66));
                hoop(r, mid.add(wide, -hinge * 0.44).add(thick, side * 0.095).add(V.UP, 0.02), wide.mul(0.075), V.UP.mul(0.075), 0.016, 12, IRONWORK);
            }
            for (int k = -1; k <= 1; k += 2) {
                r.capsule(foot.add(V.UP, 1.12 + k * 0.66 - 0.07), foot.add(V.UP, 1.12 + k * 0.66 + 0.07), 0.205, IRONWORK);
            }
            // Lashing where the beams cross the post, and a knee under them.
            for (int k = 0; k < 5; k++) {
                hoop(r, foot.add(V.UP, 2.86 + 0.085 * k), across.mul(0.205).add(V.UP, 0.03), out.mul(0.205), 0.024, 14, ROPE.shade(0.80 + 0.07 * (k % 3)));
            }
            r.capsule(foot.add(V.UP, 2.40), across.mul(e * 0.92).add(V.UP, 2.90), 0.070, post);
        }
        if (shut) {
            r.box(V.UP.mul(1.12).add(out, -0.135), across.mul(1.05), V.UP.mul(0.075), out.mul(0.050), post);
        }
        V a = across.mul(-1.6).add(V.UP, 2.95), b = across.mul(1.6).add(V.UP, 2.95);
        r.capsule(a, b, 0.14, post);
        r.capsule(a.add(V.UP, 0.26), b.add(V.UP, 0.26), 0.11, post.shade(1.08));
        for (int e = -1; e <= 1; e += 2) {
            r.ellipsoid(across.mul(e * 1.735).add(V.UP, 2.95), across.mul(0.012), V.UP.mul(0.115), out.mul(0.115), STAKE_TIP);
            r.ellipsoid(across.mul(e * 1.705).add(V.UP, 3.21), across.mul(0.012), V.UP.mul(0.090), out.mul(0.090), STAKE_TIP);
        }
        // A pair of horns over the way in.
        for (int e = -1; e <= 1; e += 2) {
            V h0 = V.UP.mul(3.36), h1 = across.mul(e * 0.17).add(V.UP, 3.40), h2 = across.mul(e * 0.24).add(V.UP, 3.60);
            r.capsule(h0, h1, 0.040, 0.036, Mat.of(0xD8CCA8));
            r.capsule(h1, h2, 0.036, 0.008, Mat.of(0xB8A888));
        }
    }

    /** A scaling ladder: its foot at the origin, leaning the way it faces against stakes a stride and a half off. */
    public static void ladder(Raster r, int direction) {
        r.ink = 0.5;
        V f = View.facing(direction), l = V.UP.cross(f).norm();
        Mat pole = Mat.of(0xA07C4C).as(Mat.Grain.TIMBER), rung = Mat.of(0x86643A).as(Mat.Grain.TIMBER);
        V top = f.mul(1.42).add(V.UP, 3.05), up = top.norm(), out = l.cross(up).norm();
        for (int e = -1; e <= 1; e += 2) {
            V foot = l.mul(e * 0.30), head = top.add(l, e * 0.24);
            r.capsule(foot, head, 0.050, 0.042, pole);
            // Knots where the branches were, an iron spike below, a hook above to hold on the wall.
            for (int k = 0; k < 6; k++) {
                r.ellipsoid(foot.lerp(head, 0.08 + 0.15 * k + 0.05 * hash(k, e, 305)).add(out, 0.040 * (k % 2 == 0 ? 1 : -1)).add(l, 0.012 * e), l.mul(0.016), up.mul(0.022), out.mul(0.012), Mat.of(0x5A3E22));
            }
            r.capsule(foot.add(up, 0.10), foot.add(V.UP, 0.01), 0.056, 0.020, IRONWORK);
            V bend = head.add(f, 0.13).add(V.UP, 0.09);
            r.capsule(head.add(up, -0.12), head.add(up, 0.03), 0.050, IRONWORK);
            r.capsule(head, bend, 0.024, 0.020, IRONWORK);
            r.capsule(bend, bend.add(f, 0.04).add(V.UP, -0.16), 0.020, 0.006, IRONWORK);
        }
        for (int i = 1; i < 11; i++) {
            V mid = top.mul(i / 11.0);
            double w = 0.31 - 0.06 * i / 11.0, tilt = 0.02 * (hash(i, 1, 307) - 0.5);
            V a = mid.add(l, -w - 0.045).add(up, tilt), b = mid.add(l, w + 0.045).add(up, -tilt);
            r.capsule(a, b, 0.029, 0.026, rung.shade(0.86 + 0.30 * hash(i, 2, 307)));
            for (int e = -1; e <= 1; e += 2) {
                V at = mid.add(l, e * w).add(up, -e * tilt);
                // Lashed crosswise.
                r.capsule(at.add(up, 0.050).add(l, -0.045).add(out, 0.040), at.add(up, -0.050).add(l, 0.045).add(out, 0.040), 0.013, ROPE);
                r.capsule(at.add(up, 0.050).add(l, 0.045).add(out, 0.040), at.add(up, -0.050).add(l, -0.045).add(out, 0.040), 0.013, ROPE);
                hoop(r, at.add(l, -e * 0.045), up.mul(0.036), out.mul(0.036), 0.011, 10, ROPE.shade(0.85));
            }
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
        Mat beam = Mat.of(0x6E4E30).as(Mat.Grain.TIMBER), iron = Mat.metal(0x62666C);
        int[] skins = {0x7C5C3A, 0x6A4A2E, 0x886A48, 0x5C422C};
        double turn = rolling ? frame / (double) RAM_ROLL : 0;
        for (int e = -1; e <= 1; e += 2) {
            for (int k = -1; k <= 1; k += 2) {
                V hub = local(l, f, e * 0.98, 0.42, k * 1.05);
                // Three planks pegged together and sawn round, an iron tyre nailed on.
                r.ellipsoid(hub, l.mul(0.075), V.UP.mul(0.40), f.mul(0.40), beam.shade(1.12));
                V face = hub.add(l, e * 0.072);
                hoop(r, hub, V.UP.mul(0.395), f.mul(0.395), 0.034, 26, iron);
                for (int q = 0; q < 8; q++) {
                    double a = (turn + q * 0.5) * Math.PI / 2;
                    r.sphere(hub.add(V.UP, Math.cos(a) * 0.395).add(f, Math.sin(a) * 0.395).add(l, e * 0.034), 0.018, Mat.metal(0x9A9EA4));
                }
                double a0 = turn * Math.PI / 2 + 0.4;
                V grain = V.UP.mul(Math.cos(a0)).add(f, Math.sin(a0)), cross = V.UP.mul(-Math.sin(a0)).add(f, Math.cos(a0));
                for (int q = -1; q <= 1; q += 2) {
                    r.capsule(face.add(cross, q * 0.135).add(grain, -0.34).add(l, -e * 0.014), face.add(cross, q * 0.135).add(grain, 0.34).add(l, -e * 0.014), 0.010, DARK);
                    r.capsule(face.add(grain, q * 0.19).add(cross, -0.27), face.add(grain, q * 0.19).add(cross, 0.27), 0.034, beam.shade(0.74));
                    for (int n = -1; n <= 1; n += 2) {
                        r.sphere(face.add(grain, q * 0.19).add(cross, n * 0.20).add(l, e * 0.030), 0.017, PEG);
                    }
                }
                r.capsule(hub, hub.add(l, e * 0.13), 0.095, 0.075, beam.shade(0.85));
                hoop(r, hub.add(l, e * 0.10), V.UP.mul(0.088), f.mul(0.088), 0.014, 14, iron);
                r.capsule(hub.add(l, e * 0.16).add(V.UP, 0.05), hub.add(l, e * 0.16).add(V.UP, -0.05), 0.013, iron);
                r.capsule(local(l, f, e * 0.82, 0.5, k * 1.25), local(l, f, e * 0.74, 1.75, k * 1.20), 0.075, beam);
                // Feet, stepping as it rolls and braced as it strikes.
                double step = rolling ? 0.22 * Math.sin((turn + (e * k + 1) / 4.0) * Math.PI * 2) : 0.14 * k;
                r.capsule(local(l, f, e * 0.45, 0.10, k * 0.5 + step), local(l, f, e * 0.45, 0.85, k * 0.5), 0.09, Mat.of(0x4A3C30));
                r.capsule(local(l, f, e * 0.45, 0.07, k * 0.5 + step), local(l, f, e * 0.45, 0.06, k * 0.5 + step + 0.22), 0.075, Mat.of(0x2E2620));
            }
            r.capsule(local(l, f, e * 0.84, 0.50, -1.45), local(l, f, e * 0.84, 0.50, 1.45), 0.085, beam);
            // Plates and rafters, a brace in each bay, lashings where they cross.
            r.capsule(local(l, f, e * 0.74, 1.74, -1.42), local(l, f, e * 0.74, 1.74, 1.42), 0.062, beam);
            for (int k = -1; k <= 1; k += 2) {
                r.capsule(local(l, f, e * 0.82, 0.56, k * 0.40), local(l, f, e * 0.76, 1.62, k * 1.16), 0.046, beam.shade(0.90));
                r.capsule(local(l, f, 0, 2.50, k * 1.50), local(l, f, e * 1.12, 1.36, k * 1.50), 0.050, beam);
                for (int q = 0; q < 3; q++) {
                    hoop(r, local(l, f, e * 0.75, 1.66 + 0.045 * q, k * 1.20), l.mul(0.088), f.mul(0.088), 0.016, 12, ROPE.shade(0.84 + 0.08 * q));
                }
            }
        }
        // Raw hides over it in two rows, lapping, hair on some, ragged along the foot, sewn with thongs.
        for (int e = -1; e <= 1; e += 2) {
            for (int row = 0; row < 2; row++) {
                int n = 5 + row;
                for (int i = 0; i < n; i++) {
                    double z0 = -1.60 + i * 3.2 / n - 0.03, z1 = z0 + 3.2 / n + 0.07;
                    int salt = i * 7 + row * 31 + e * 3 + 40;
                    Mat m = Mat.of(skins[(int) (hash(salt, 1, 309) * 3.99)]).as(hash(salt, 2, 309) > 0.45 ? Mat.Grain.HIDE : Mat.Grain.SHAG).shade(0.88 + 0.22 * hash(salt, 3, 309));
                    double top = row == 0 ? 0.40 : -0.02, low = row == 0 ? 1.0 : 0.56, lift = row == 0 ? 0.0 : 0.028;
                    int cuts = 6;
                    V last = null, lastTop = null;
                    for (int c = 0; c <= cuts; c++) {
                        double z = z0 + (z1 - z0) * c / cuts, end = low + (row == 0 ? 0.05 : 0.03) * (hash(salt, c, 311) - 0.4);
                        double belly = 0.030 * Math.sin(Math.PI * c / cuts);
                        V a = eave(l, f, e, top, z, lift + belly * 0.4), b = eave(l, f, e, end, z, lift + belly);
                        if (last != null) {
                            r.quad(lastTop, a, b, last, m);
                            r.capsule(last, b, 0.013, m.shade(0.66));
                        }
                        last = b;
                        lastTop = a;
                    }
                    for (int c = 0; c < 4; c++) {
                        double q = top + (low - top) * (0.18 + 0.22 * c);
                        r.capsule(eave(l, f, e, q, z0 - 0.025, lift + 0.022), eave(l, f, e, q + 0.05, z0 + 0.055, lift + 0.022), 0.009, Mat.of(0xD8C8A0));
                    }
                }
            }
        }
        r.capsule(local(l, f, 0, 2.57, -1.62), local(l, f, 0, 2.57, 1.62), 0.06, beam);
        double y = 0.98 + 0.10 * swing * swing;
        // The trunk, hooped, with loops of rope to swing it by; and on the end of it a ram's head cast in iron.
        r.capsule(local(l, f, 0, y, -1.7 + swing), local(l, f, 0, y, 1.95 + swing), 0.20, 0.185, Mat.of(0x7A5A3A).as(Mat.Grain.TIMBER));
        r.ellipsoid(local(l, f, 0, y, -1.885 + swing), l.mul(0.165), V.UP.mul(0.165), f.mul(0.030), Mat.of(0xC89C64));
        for (double q : new double[]{0.055, 0.105, 0.145}) {
            hoop(r, local(l, f, 0, y, -1.912 + swing), l.mul(q), V.UP.mul(q), 0.007, 14, Mat.of(0x8E6A3E));
        }
        for (double z : new double[]{-1.35, -0.45, 0.45, 1.35, 1.68}) {
            for (int q = 0; q < 2; q++) {
                hoop(r, local(l, f, 0, y, z + swing + 0.045 * q), l.mul(0.200), V.UP.mul(0.200), 0.016, 18, iron);
            }
        }
        V skull = local(l, f, 0, y, 2.02 + swing);
        r.capsule(local(l, f, 0, y, 1.80 + swing), skull, 0.215, 0.205, iron);
        r.capsule(skull.add(V.UP, 0.02), skull.add(f, 0.20).add(V.UP, -0.07), 0.175, 0.120, iron);
        for (int e = -1; e <= 1; e += 2) {
            // Horns curled round once.
            V prev = null;
            for (int q = 0; q <= 12; q++) {
                double a = 1.9 - q * 0.50, rad = 0.165 - 0.007 * q;
                V at = skull.add(l, e * (0.155 + 0.011 * q)).add(V.UP, 0.055 + Math.sin(a) * rad).add(f, -0.03 + Math.cos(a) * rad);
                if (prev != null) {
                    r.capsule(prev, at, 0.056 - 0.0036 * q, 0.053 - 0.0036 * q, q % 2 == 0 ? iron.shade(1.15) : iron.shade(0.80));
                }
                prev = at;
            }
            r.sphere(skull.add(l, e * 0.105).add(f, 0.135).add(V.UP, 0.055), 0.026, DARK);
            r.sphere(skull.add(l, e * 0.045).add(f, 0.315).add(V.UP, -0.075), 0.016, DARK);
        }
        for (int k = -1; k <= 1; k += 2) {
            V hung = local(l, f, 0, y, k * 0.95 + swing);
            for (int q = 0; q < 3; q++) {
                hoop(r, hung.add(f, -0.045 + 0.045 * q), l.mul(0.212), V.UP.mul(0.212), 0.020, 18, ROPE.shade(0.86 + 0.07 * q));
            }
            for (int e = -1; e <= 1; e += 2) {
                r.capsule(local(l, f, e * 0.05, 2.45, k * 0.95), hung.add(l, e * 0.13).add(V.UP, 0.17), 0.022, ROPE);
                r.capsule(hung.add(l, e * 0.21).add(f, -0.22), hung.add(l, e * 0.30).add(f, -0.22).add(V.UP, -0.10), 0.016, ROPE);
            }
            r.sphere(local(l, f, 0, 2.44, k * 0.95), 0.060, ROPE);
        }
    }

    /** A point on the roof of the ram: q down its slope from the ridge, lifted off it by {@code lift}. */
    private static V eave(V l, V f, int e, double q, double z, double lift) {
        return local(l, f, e * (1.18 * q + lift * 0.7), 2.56 - 1.20 * q + lift, z);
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
        V f = View.facing(variant * 2 + 1 & 7);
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
