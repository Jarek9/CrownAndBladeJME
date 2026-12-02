package com.crownandblade.render.bake;

/**
 * Trees and shrubs, through the seasons.
 *
 * A conifer is a trunk under stacked, drooping tiers of needles; a broadleaf
 * a forked trunk under a lumpy crown of leaf clumps; a shrub a few rounded
 * masses near the ground. Each comes in four individual forms and four
 * seasons: fresh green and blossom in spring, full green in summer, fire
 * colours in autumn, bare branches and snow in winter. Evergreens stay green
 * and only take the snow.
 *
 * Built at full-grown size; a young plant is the same frame drawn smaller.
 */
public final class Trees {

    public enum Species {
        CONIFER, BROADLEAF, SHRUB
    }

    public static final int SEASONS = 4;
    public static final int VARIANTS = 4;

    private static final int SPRING = 0, SUMMER = 1, AUTUMN = 2, WINTER = 3;

    private static final Mat BARK = Mat.paint((x, y, z, nx, ny, nz, out) -> {
        double streak = 0.85 + 0.2 * Math.sin(y * 23 + Math.sin(x * 40 + z * 40) * 2);
        out[0] = 0.33 * streak;
        out[1] = 0.24 * streak;
        out[2] = 0.16 * streak;
    });

    private final Raster r;
    private final long seed;

    private Trees(Raster r, long seed) {
        this.r = r;
        this.seed = seed;
    }

    public static void draw(Raster r, Species species, int season, int variant) {
        Trees t = new Trees(r, 0x9E3779B97F4A7C15L * (variant + 1) + species.ordinal() * 7919L);
        r.ink = 0.45;
        switch (species) {
            case CONIFER:
                t.conifer(season, variant);
                break;
            case BROADLEAF:
                t.broadleaf(season, variant);
                break;
            case SHRUB:
            default:
                t.shrub(season, variant);
                break;
        }
    }

    private double rnd(int salt) {
        long h = seed + salt * 0xBF58476D1CE4E5B9L;
        h ^= h >>> 31;
        h *= 0x94D049BB133111EBL;
        h ^= h >>> 29;
        return ((h >>> 11) & 0x1FFFFFFFFFFFFFL) / (double) (1L << 53);
    }

    private static double hash3(double x, double y, double z) {
        double v = Math.sin(x * 127.1 + y * 311.7 + z * 74.7) * 43758.5453;
        return v - Math.floor(v);
    }

    /** Value noise in 3D for clumps of leaves. */
    private static double noise(double x, double y, double z) {
        double xi = Math.floor(x), yi = Math.floor(y), zi = Math.floor(z);
        double fx = x - xi, fy = y - yi, fz = z - zi;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        fz = fz * fz * (3 - 2 * fz);
        double v = 0;
        for (int i = 0; i < 8; i++) {
            int dx = i & 1, dy = (i >> 1) & 1, dz = (i >> 2) & 1;
            double w = (dx == 1 ? fx : 1 - fx) * (dy == 1 ? fy : 1 - fy) * (dz == 1 ? fz : 1 - fz);
            v += w * hash3(xi + dx, yi + dy, zi + dz);
        }
        return v;
    }

    // ------------------------------------------------------------ conifer

    private void conifer(int season, int variant) {
        double lean = (rnd(1) - 0.5) * 0.12;
        double height = 4.2 * (0.9 + rnd(2) * 0.15);
        r.capsule(V.of(0, 0, 0), V.of(lean, 1.4, 0), 0.13, 0.08, BARK);
        int tiers = 5 + (int) (rnd(3) * 2);
        double base = 0.55;
        Mat needles = needles(season, variant);
        for (int i = 0; i < tiers; i++) {
            double t = i / (double) (tiers - 1);
            double y0 = base + (height - base - 0.9) * t;
            double radius = 1.35 * (1 - t * 0.78) * (0.92 + rnd(10 + i) * 0.16);
            double tierH = 1.05 - t * 0.35;
            V axis = V.of(lean * (y0 / height), y0, 0);
            cone(axis, radius, tierH, 14, rnd(20 + i) * 6.28, needles);
        }
        // Spire.
        cone(V.of(lean, height - 0.95, 0), 0.30, 1.0, 10, 0, needles);
    }

    private Mat needles(int season, int variant) {
        double tone = 0.92 + variant * 0.04;
        return Mat.paint((x, y, z, nx, ny, nz, out) -> {
            double n = noise(x * 6, y * 6, z * 6);
            double tip = season == SPRING ? Math.max(0, ny) * 0.25 : 0;
            double k = (0.78 + 0.35 * n) * tone;
            out[0] = (0.15 + tip * 0.3) * k;
            out[1] = (0.33 + tip * 0.4) * k;
            out[2] = (0.19 + tip * 0.1) * k;
            if (season == WINTER) {
                double snow = Math.max(0, ny - 0.55) * 1.6 * (0.5 + 0.5 * n);
                snow = Math.min(1, snow);
                out[0] += (0.92 - out[0]) * snow;
                out[1] += (0.95 - out[1]) * snow;
                out[2] += (0.99 - out[2]) * snow;
            }
        });
    }

    /** A drooping cone of needles: apex on top, ragged rim below. */
    private void cone(V base, double radius, double height, int segments, double spin, Mat m) {
        V apex = base.add(V.of(0, height, 0));
        V[] rim = new V[segments];
        for (int i = 0; i < segments; i++) {
            double a = spin + i * Math.PI * 2 / segments;
            double rr = radius * (i % 2 == 0 ? 1.0 : 0.82);
            double droop = (i % 2 == 0 ? -0.12 : 0.02) * radius;
            rim[i] = base.add(V.of(Math.cos(a) * rr, droop, Math.sin(a) * rr));
        }
        for (int i = 0; i < segments; i++) {
            V a = rim[i], b = rim[(i + 1) % segments];
            V na = a.sub(base).norm().mul(height).add(V.UP, radius * 0.9).norm();
            V nb = b.sub(base).norm().mul(height).add(V.UP, radius * 0.9).norm();
            r.triangle(a, b, apex, na, nb, V.UP, m);
            // Underside, so the rim has thickness from below.
            V under = base.add(V.of(0, -0.18 * radius, 0));
            r.triangle(a, b, under, na.mul(-1).add(V.UP, -0.4).norm(), nb.mul(-1).add(V.UP, -0.4).norm(),
                    V.of(0, -1, 0), m.shade(0.55));
        }
    }

    // ---------------------------------------------------------- broadleaf

    private void broadleaf(int season, int variant) {
        double height = 3.6 * (0.9 + rnd(4) * 0.15);
        V crown = V.of((rnd(5) - 0.5) * 0.3, height * 0.66, (rnd(6) - 0.5) * 0.3);
        V fork = V.of(crown.x * 0.4, height * 0.38, crown.z * 0.4);
        r.capsule(V.of(0, 0, 0), fork, 0.19, 0.13, BARK);
        // Main limbs from the fork into the crown.
        int limbs = 3 + (int) (rnd(7) * 2);
        V[] tips = new V[limbs];
        for (int i = 0; i < limbs; i++) {
            double a = i * Math.PI * 2 / limbs + rnd(30 + i);
            tips[i] = crown.add(V.of(Math.cos(a) * 0.75, 0.25 + rnd(40 + i) * 0.35, Math.sin(a) * 0.75));
            r.capsule(fork, tips[i], 0.10, 0.05, BARK);
        }
        if (season == WINTER) {
            // Bare crown: twigs off every limb, a dusting of snow on top.
            for (int i = 0; i < limbs; i++) {
                for (int k = 0; k < 4; k++) {
                    double a = rnd(60 + i * 7 + k) * Math.PI * 2;
                    V end = tips[i].add(V.of(Math.cos(a) * 0.55, 0.25 + rnd(80 + i * 7 + k) * 0.4,
                            Math.sin(a) * 0.55));
                    r.capsule(tips[i], end, 0.035, 0.012, BARK);
                }
            }
            Mat snow = Mat.of(0xEEF2F8);
            for (int i = 0; i < limbs; i++) {
                r.capsule(tips[i], tips[i].lerp(fork, 0.4).add(V.UP, 0.05), 0.04, 0.03, snow);
            }
            return;
        }
        Mat leaves = leaves(season, variant);
        int clumps = 8 + (int) (rnd(8) * 4);
        for (int i = 0; i < clumps; i++) {
            double a = rnd(100 + i) * Math.PI * 2;
            double d = Math.sqrt(rnd(120 + i)) * 0.95;
            double y = (rnd(140 + i) - 0.35) * 1.0;
            V c = crown.add(V.of(Math.cos(a) * d, y, Math.sin(a) * d));
            double rad = 0.55 + rnd(160 + i) * 0.35;
            r.ellipsoid(c, V.of(rad, 0, 0), V.of(0, rad * 0.85, 0), V.of(0, 0, rad), leaves);
        }
        r.sphere(crown.add(V.UP, 0.35), 0.85, leaves);
    }

    private Mat leaves(int season, int variant) {
        // Per-tree hue: autumn turns some trees red, some gold, some brown.
        double[] base;
        switch (season) {
            case SPRING:
                base = new double[]{0.38, 0.60, 0.24};
                break;
            case AUTUMN: {
                double[][] fall = {{0.70, 0.36, 0.12}, {0.74, 0.58, 0.18}, {0.58, 0.22, 0.12},
                    {0.58, 0.48, 0.18}};
                base = fall[variant & 3];
                break;
            }
            case SUMMER:
            default:
                base = new double[]{0.22, 0.45, 0.17};
                break;
        }
        boolean blossom = season == SPRING && (variant & 1) == 0;
        return Mat.paint((x, y, z, nx, ny, nz, out) -> {
            double clump = noise(x * 3.2, y * 3.2, z * 3.2);
            double fine = noise(x * 11, y * 11, z * 11);
            double k = 0.70 + 0.35 * clump + 0.15 * fine;
            out[0] = base[0] * k;
            out[1] = base[1] * k;
            out[2] = base[2] * k;
            if (blossom && fine > 0.72) {
                out[0] = 0.96;
                out[1] = 0.84;
                out[2] = 0.88;
            }
            if (season == AUTUMN && fine > 0.8) {
                out[0] *= 1.15;
                out[1] *= 1.05;
            }
        });
    }

    // -------------------------------------------------------------- shrub

    private void shrub(int season, int variant) {
        Mat leaves = season == WINTER ? null : shrubLeaves(season);
        int lumps = 3 + (int) (rnd(9) * 3);
        if (leaves == null) {
            for (int i = 0; i < 9; i++) {
                double a = rnd(200 + i) * Math.PI * 2;
                V end = V.of(Math.cos(a) * 0.5, 0.6 + rnd(210 + i) * 0.45, Math.sin(a) * 0.5);
                r.capsule(V.of(0, 0, 0), end, 0.04, 0.01, BARK);
            }
            return;
        }
        for (int i = 0; i < lumps; i++) {
            double a = rnd(220 + i) * Math.PI * 2;
            double d = rnd(230 + i) * 0.35;
            double rad = 0.32 + rnd(240 + i) * 0.18;
            r.sphere(V.of(Math.cos(a) * d, rad * 0.9 + rnd(250 + i) * 0.2, Math.sin(a) * d), rad, leaves);
        }
        if ((season == SUMMER || season == AUTUMN) && (variant & 1) == 1) {
            Mat berry = Mat.of(season == AUTUMN ? 0x8C1C1C : 0x3C2A6A);
            for (int i = 0; i < 7; i++) {
                double a = rnd(260 + i) * Math.PI * 2;
                r.sphere(V.of(Math.cos(a) * 0.42, 0.45 + rnd(270 + i) * 0.35, Math.sin(a) * 0.42), 0.05, berry);
            }
        }
    }

    private Mat shrubLeaves(int season) {
        double[] base = season == AUTUMN ? new double[]{0.55, 0.36, 0.14}
                : season == SPRING ? new double[]{0.34, 0.55, 0.22} : new double[]{0.24, 0.42, 0.18};
        return Mat.paint((x, y, z, nx, ny, nz, out) -> {
            double k = 0.72 + 0.38 * noise(x * 7, y * 7, z * 7);
            out[0] = base[0] * k;
            out[1] = base[1] * k;
            out[2] = base[2] * k;
        });
    }
}
