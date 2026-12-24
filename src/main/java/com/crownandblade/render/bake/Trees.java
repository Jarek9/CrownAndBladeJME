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
        CONIFER, BROADLEAF, SHRUB, REED
    }

    public static final int SEASONS = 4;
    /** The four seasons, then withering and dead: frames per variant. */
    public static final int STATES = 6;
    public static final int WITHERED = 4, DEAD = 5;
    public static final int VARIANTS = 4;

    private static final int SPRING = 0, SUMMER = 1, AUTUMN = 2, WINTER = 3;

    /** Weathered, barkless wood of a dead tree. */
    private static final Mat DEADWOOD = Mat.paint((x, y, z, nx, ny, nz, out) -> {
        double streak = 0.85 + 0.2 * Math.sin(y * 29 + Math.sin(x * 37 + z * 41) * 2);
        out[0] = 0.47 * streak;
        out[1] = 0.43 * streak;
        out[2] = 0.38 * streak;
    });
    private static final Mat DRY = Mat.paint((x, y, z, nx, ny, nz, out) -> {
        double n = noise(x * 6, y * 6, z * 6);
        double k = 0.75 + 0.4 * n;
        out[0] = 0.52 * k;
        out[1] = 0.38 * k;
        out[2] = 0.16 * k;
    });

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
        if (species == Species.REED) {
            t.reeds(season, variant);
            return;
        }
        if (season == DEAD) {
            t.snag(species);
            return;
        }
        if (season == WITHERED) {
            t.withered(species);
            return;
        }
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

    // --------------------------------------------------------- end of life

    /**
     * A tree in its last years: the same shape, but the foliage thin, dry
     * and brown, gaps in the crown where limbs have died back.
     */
    private void withered(Species species) {
        switch (species) {
            case CONIFER: {
                double lean = (rnd(1) - 0.5) * 0.12;
                double height = 4.2 * (0.9 + rnd(2) * 0.15);
                r.capsule(V.of(0, 0, 0), V.of(lean, height - 0.4, 0), 0.13, 0.04, BARK);
                int tiers = 5 + (int) (rnd(3) * 2);
                for (int i = 0; i < tiers; i++) {
                    // Every other tier has died back to bare whorls.
                    double t = i / (double) (tiers - 1);
                    double y0 = 0.55 + (height - 1.45) * t;
                    V at = V.of(lean * (y0 / height), y0, 0);
                    if (i % 2 == 1 || rnd(300 + i) < 0.3) {
                        for (int k = 0; k < 4; k++) {
                            double a = rnd(500 + i * 5 + k) * Math.PI * 2;
                            double len = 0.9 * (1 - t * 0.7);
                            r.capsule(at, at.add(V.of(Math.cos(a) * len, -0.15, Math.sin(a) * len)), 0.03, 0.01, BARK);
                        }
                        continue;
                    }
                    double radius = 0.95 * (1 - t * 0.78);
                    cone(at, radius, 0.7 - t * 0.25, 9, rnd(20 + i) * 6.28, DRY);
                }
                break;
            }
            case BROADLEAF: {
                double height = 3.6 * (0.9 + rnd(4) * 0.15);
                V crown = V.of((rnd(5) - 0.5) * 0.3, height * 0.66, (rnd(6) - 0.5) * 0.3);
                V fork = V.of(crown.x * 0.4, height * 0.38, crown.z * 0.4);
                r.capsule(V.of(0, 0, 0), fork, 0.19, 0.13, BARK);
                int limbs = 3 + (int) (rnd(7) * 2);
                for (int i = 0; i < limbs; i++) {
                    double a = i * Math.PI * 2 / limbs + rnd(30 + i);
                    V tip = crown.add(V.of(Math.cos(a) * 0.75, 0.25 + rnd(40 + i) * 0.35, Math.sin(a) * 0.75));
                    r.capsule(fork, tip, 0.10, 0.05, BARK);
                    // Only some limbs still carry leaves, and few at that.
                    if (rnd(320 + i) < 0.6) {
                        double rad = 0.35 + rnd(340 + i) * 0.2;
                        r.ellipsoid(tip, V.of(rad, 0, 0), V.of(0, rad * 0.7, 0), V.of(0, 0, rad), DRY);
                    } else {
                        r.capsule(tip, tip.add(V.of(Math.cos(a) * 0.4, 0.3, Math.sin(a) * 0.4)), 0.03, 0.01, BARK);
                    }
                }
                break;
            }
            case SHRUB:
            default: {
                for (int i = 0; i < 6; i++) {
                    double a = rnd(200 + i) * Math.PI * 2;
                    V end = V.of(Math.cos(a) * 0.45, 0.5 + rnd(210 + i) * 0.4, Math.sin(a) * 0.45);
                    r.capsule(V.of(0, 0, 0), end, 0.04, 0.01, BARK);
                }
                for (int i = 0; i < 2; i++) {
                    double a = rnd(220 + i) * Math.PI * 2;
                    r.sphere(V.of(Math.cos(a) * 0.2, 0.32, Math.sin(a) * 0.2), 0.25, DRY);
                }
                break;
            }
        }
    }

    /**
     * A dead tree: grey wood without bark or leaf, the top snapped off and
     * a few stubs where the limbs were. It stands a while, then it falls.
     */
    private void snag(Species species) {
        switch (species) {
            case CONIFER: {
                double lean = (rnd(1) - 0.5) * 0.18;
                double height = 4.2 * (0.55 + rnd(2) * 0.2);
                V top = V.of(lean, height, 0);
                r.capsule(V.of(0, 0, 0), top, 0.13, 0.06, DEADWOOD);
                for (int i = 0; i < 6; i++) {
                    double y = 0.9 + i * (height - 1.2) / 6;
                    double a = rnd(400 + i) * Math.PI * 2;
                    double len = 0.25 + rnd(410 + i) * 0.35;
                    V at = V.of(lean * (y / height), y, 0);
                    r.capsule(at, at.add(V.of(Math.cos(a) * len, -0.12, Math.sin(a) * len)), 0.035, 0.012, DEADWOOD);
                }
                break;
            }
            case BROADLEAF: {
                double height = 3.6 * (0.9 + rnd(4) * 0.15);
                V fork = V.of((rnd(5) - 0.5) * 0.12, height * 0.38, (rnd(6) - 0.5) * 0.12);
                r.capsule(V.of(0, 0, 0), fork, 0.19, 0.13, DEADWOOD);
                int limbs = 2 + (int) (rnd(7) * 2);
                for (int i = 0; i < limbs; i++) {
                    double a = i * Math.PI * 2 / limbs + rnd(30 + i);
                    // Snapped short: stubs, not limbs.
                    double len = 0.5 + rnd(420 + i) * 0.6;
                    V tip = fork.add(V.of(Math.cos(a) * len * 0.7, len, Math.sin(a) * len * 0.7));
                    r.capsule(fork, tip, 0.09, 0.05, DEADWOOD);
                    r.capsule(tip, tip.add(V.of(Math.cos(a + 1) * 0.25, 0.2, Math.sin(a + 1) * 0.25)),
                            0.03, 0.01, DEADWOOD);
                }
                break;
            }
            case SHRUB:
            default: {
                for (int i = 0; i < 7; i++) {
                    double a = rnd(200 + i) * Math.PI * 2;
                    V end = V.of(Math.cos(a) * 0.4, 0.35 + rnd(210 + i) * 0.3, Math.sin(a) * 0.4);
                    r.capsule(V.of(0, 0, 0), end, 0.035, 0.008, DEADWOOD);
                }
                break;
            }
        }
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

    /** Forms of an orchard tree, and its states: the four seasons, and autumn once the fruit is in. */
    public static final int FRUIT_VARIANTS = 3, FRUIT_STATES = 5;

    /** A low, round-headed apple tree: white with blossom in spring, hung with red in autumn. */
    public static void fruit(Raster r, int state, int variant) {
        Trees t = new Trees(r, 0x9E3779B97F4A7C15L * (variant + 11));
        r.ink = 0.45;
        double height = 1.0 + t.rnd(1) * 0.15;
        V fork = V.of((t.rnd(2) - 0.5) * 0.16, height, (t.rnd(3) - 0.5) * 0.16);
        r.capsule(V.of(0, 0, 0), fork, 0.13, 0.10, BARK);
        V[] tips = new V[5];
        for (int i = 0; i < tips.length; i++) {
            double a = i * Math.PI * 2 / tips.length + t.rnd(10 + i) * 0.7;
            tips[i] = fork.add(V.of(Math.cos(a) * 0.72, 0.62 + t.rnd(20 + i) * 0.35, Math.sin(a) * 0.72));
            r.capsule(fork, tips[i], 0.075, 0.035, BARK);
        }
        if (state == WINTER) {
            Mat snow = Mat.of(0xEEF2F8);
            for (int i = 0; i < tips.length; i++) {
                for (int k = 0; k < 4; k++) {
                    double a = t.rnd(60 + i * 7 + k) * Math.PI * 2;
                    r.capsule(tips[i], tips[i].add(V.of(Math.cos(a) * 0.36, 0.16 + t.rnd(80 + i * 7 + k) * 0.3,
                            Math.sin(a) * 0.36)), 0.028, 0.010, BARK);
                }
                r.capsule(tips[i], tips[i].lerp(fork, 0.4).add(V.UP, 0.04), 0.035, 0.025, snow);
            }
            return;
        }
        boolean blossom = state == SPRING;
        int leaf = blossom ? 0x7E9A4C : state == SUMMER ? 0x4E7A34 : 0x8A8A38;
        Mat crown = Mat.paint((x, y, z, nx, ny, nz, out) -> {
            double n = noise(x * 5 + variant * 9, y * 5, z * 5), f = noise(x * 17, y * 17 + variant, z * 17);
            boolean petal = blossom && f > 0.36;
            int rgb = petal ? (f > 0.62 ? 0xFBF2F2 : 0xF2CCD4) : leaf;
            double k = petal ? 0.90 + 0.14 * n : 0.70 + 0.5 * n;
            out[0] = ((rgb >> 16) & 255) / 255.0 * k;
            out[1] = ((rgb >> 8) & 255) / 255.0 * k;
            out[2] = (rgb & 255) / 255.0 * k;
        });
        V mid = fork.add(V.of(0, 0.75, 0));
        r.ellipsoid(mid, V.of(0.86, 0, 0), V.of(0, 0.62, 0), V.of(0, 0, 0.86), crown);
        for (V tip : tips) {
            double rad = 0.44 + t.rnd(40 + (int) (tip.x * 50)) * 0.12;
            r.ellipsoid(tip, V.of(rad, 0, 0), V.of(0, rad * 0.85, 0), V.of(0, 0, rad), crown);
        }
        if (state == AUTUMN) {
            // Apples over the crown, more of them on the side one sees, and
            // a few in the grass.
            for (int i = 0; i < 26; i++) {
                double a = t.rnd(200 + i) * Math.PI * 2, up = t.rnd(240 + i) * 1.1 - 0.25;
                double c = Math.sqrt(Math.max(0, 1 - up * up * 0.8));
                r.sphere(mid.add(V.of(Math.cos(a) * c * 1.12, up * 0.72, Math.sin(a) * c * 1.12)), 0.085,
                        Mat.of(i % 4 == 0 ? 0xE0A83C : 0xC43228));
            }
            for (int i = 0; i < 4; i++) {
                double a = t.rnd(300 + i) * Math.PI * 2;
                r.sphere(V.of(Math.cos(a) * 0.8, 0.07, Math.sin(a) * 0.8), 0.075, Mat.of(0xB83A2A));
            }
        }
    }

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

    // --------------------------------------------------------------- reeds

    /**
     * A clump of reeds: a fan of tall thin blades and a few brown seed
     * heads. Green in spring and summer, straw-gold in autumn, pale and
     * broken in winter; withered and dead clumps are short, grey stubble.
     */
    private void reeds(int season, int variant) {
        double[] base;
        if (season == SPRING) {
            base = new double[]{0.40, 0.56, 0.24};
        } else if (season == SUMMER) {
            base = new double[]{0.33, 0.48, 0.20};
        } else if (season == AUTUMN) {
            base = new double[]{0.66, 0.54, 0.26};
        } else if (season == WINTER) {
            base = new double[]{0.72, 0.66, 0.50};
        } else {
            base = new double[]{0.55, 0.50, 0.40};
        }
        final double[] tone = base;
        Mat blade = Mat.paint((x, y, z, nx, ny, nz, out) -> {
            double k = 0.70 + 0.30 * y / 1.6 + 0.12 * noise(x * 9, y * 3, z * 9);
            out[0] = tone[0] * k;
            out[1] = tone[1] * k;
            out[2] = tone[2] * k;
        });
        boolean stubble = season == WITHERED || season == DEAD;
        int blades = stubble ? 9 : 16 + variant * 2;
        for (int i = 0; i < blades; i++) {
            double a = rnd(500 + i) * Math.PI * 2;
            double d = Math.sqrt(rnd(510 + i)) * 0.42;
            V root = V.of(Math.cos(a) * d, 0, Math.sin(a) * d);
            double tall = stubble ? 0.35 + rnd(520 + i) * 0.3
                    : (season == WINTER ? 0.8 : 1.05) + rnd(520 + i) * 0.55;
            // Leaning out from the clump, a little more the taller.
            double lean = 0.12 + rnd(530 + i) * 0.22;
            V tip = root.add(V.of(Math.cos(a) * lean * tall, tall, Math.sin(a) * lean * tall));
            if (season == WINTER && rnd(540 + i) < 0.3) {
                // Snapped by the frost: bent over half way up.
                V knee = root.add(V.of(Math.cos(a) * lean * 0.5, tall * 0.55, Math.sin(a) * lean * 0.5));
                r.capsule(root, knee, 0.028, 0.02, blade);
                r.capsule(knee, knee.add(V.of(Math.cos(a) * 0.4, -0.15, Math.sin(a) * 0.4)), 0.02, 0.01, blade);
                continue;
            }
            r.capsule(root, tip, 0.03, 0.008, blade);
        }
        if (!stubble && season != SPRING) {
            Mat head = Mat.of(season == WINTER ? 0x6A5A48 : 0x5A3A22);
            for (int i = 0; i < 4 + variant; i++) {
                double a = rnd(560 + i) * Math.PI * 2;
                double d = rnd(570 + i) * 0.3;
                double y = 1.25 + rnd(580 + i) * 0.4;
                V c0 = V.of(Math.cos(a) * (d + 0.12), y, Math.sin(a) * (d + 0.12));
                r.capsule(c0, c0.add(V.of(0, 0.22, 0)), 0.055, 0.05, head);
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
