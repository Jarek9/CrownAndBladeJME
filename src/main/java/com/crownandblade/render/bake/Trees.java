package com.crownandblade.render.bake;

/**
 * Trees and shrubs, through the seasons.
 *
 * Every bough, spray and leaf is there: a conifer is whorls of branches
 * feathered with needles, or a pine with its tufts at the top; a broadleaf an
 * oak, a wild cherry, a birch or a beech; a shrub a thicket of stems in leaf.
 * Something grows at the foot of each. Each comes in four individual forms
 * and four seasons: fresh green and blossom in spring, full green in summer, fire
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

    /** Weathered, barkless wood of a dead tree: silver, split along the grain. */
    private static final Mat DEADWOOD = Mat.paint((x, y, z, nx, ny, nz, out) -> {
        double a = Math.atan2(nx, nz), split = noise(a * 5, y * 1.1, 3), fine = noise(a * 14, y * 3, 9);
        double k = (split < 0.30 ? 0.55 : 0.90) * (0.82 + 0.34 * fine);
        out[0] = 0.56 * k;
        out[1] = 0.52 * k;
        out[2] = 0.46 * k;
    });

    /** Furrowed bark: ridges running up it, broken across, lichen on one side and moss at the foot. */
    private static Mat furrowed(double red, double green, double blue) {
        return Mat.paint((x, y, z, nx, ny, nz, out) -> {
            double a = Math.atan2(nx, nz);
            double ridge = Math.abs(noise(a * 6 + 0.5 * noise(a * 2, y * 2, 5), y * 1.6, 1) - 0.5) * 2;
            double plate = noise(a * 9, y * 6.5, 7);
            double k = (ridge < 0.16 ? 0.46 : 0.82 + 0.42 * ridge) * (0.84 + 0.30 * plate);
            out[0] = red * k;
            out[1] = green * k;
            out[2] = blue * k;
            double moss = Math.max(0, noise(a * 2, y * 2, 11) - 0.42) * 2.6 * Math.max(0, 1 - y / 0.75);
            double lichen = noise(a * 5, y * 5, 17) > 0.76 ? 0.40 : 0;
            out[0] += (0.36 - out[0]) * moss + (0.62 - out[0]) * lichen * (1 - moss);
            out[1] += (0.44 - out[1]) * moss + (0.66 - out[1]) * lichen * (1 - moss);
            out[2] += (0.18 - out[2]) * moss + (0.54 - out[2]) * lichen * (1 - moss);
        });
    }

    private static final Mat BARK = furrowed(0.42, 0.32, 0.22);
    private static final Mat CHERRY_BARK = furrowed(0.44, 0.27, 0.22);
    private static final Mat BEECH_BARK = furrowed(0.52, 0.49, 0.44);
    /** The upper trunk of a pine: orange, flaking. */
    private static final Mat PINE_BARK = furrowed(0.66, 0.38, 0.22);
    private static final Mat BIRCH_BARK = Mat.paint((x, y, z, nx, ny, nz, out) -> {
        // White, with dark lips across it, black and cracked at the foot.
        double a = Math.atan2(nx, nz);
        double row = Math.floor(y / 0.085), lip = noise(a * 2.2 + row * 3.7, row, 5), f = y / 0.085 - row;
        boolean dark = lip > 0.60 && f < 0.36 || noise(a * 4, y * 3, 9) + Math.max(0, 0.55 - y) > 0.95;
        double k = 0.90 + 0.14 * noise(a * 6, y * 14, 2);
        out[0] = (dark ? 0.20 : 0.90) * k;
        out[1] = (dark ? 0.18 : 0.88) * k;
        out[2] = (dark ? 0.17 : 0.82) * k;
    });

    private final Raster r;
    private final long seed;

    private Trees(Raster r, long seed) {
        this.r = r;
        this.seed = seed;
    }

    public static void draw(Raster r, Species species, int season, int variant) {
        Trees t = new Trees(r, 0x9E3779B97F4A7C15L * (variant + 1) + species.ordinal() * 7919L);
        // Lightly: every leaf has an edge of its own.
        r.ink = 0.20;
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

    // ------------------------------------------------------- leaf and bough

    /** Seven tones of a colour, dark to light. */
    private static Mat[] tones(double red, double green, double blue) {
        Mat[] out = new Mat[7];
        for (int i = 0; i < out.length; i++) {
            double k = 0.66 + 0.105 * i, warm = 1 + 0.030 * (i - 3);
            out[i] = Mat.of(channel(red * k * warm) << 16 | channel(green * k) << 8 | channel(blue * k / warm));
        }
        return out;
    }

    private static int channel(double v) {
        return (int) Math.round(255 * Math.max(0, Math.min(1, v)));
    }

    /** A leaf: four-cornered, folded along the middle; {@code lit} is the way it takes the light. */
    static void leaf(Raster r, V at, V axis, V face, double len, double wide, V lit, Mat m) {
        V across = axis.cross(face);
        across = across.len() < 1e-4 ? axis.cross(V.of(0.3, 0.1, 0.9)).norm() : across.norm();
        V tip = at.add(axis, len), mid = at.add(axis, len * 0.42);
        V a = mid.add(across, wide), b = mid.add(across, -wide);
        V la = lit.add(across, 0.30).norm(), lb = lit.add(across, -0.30).norm();
        r.triangle(at, a, tip, la, la, la, m);
        r.triangle(at, tip, b, lb, lb, lb, m);
    }

    /**
     * A mass of leaves: a dark heart, and over it leaf upon leaf, those
     * underneath darker, all lit as the mass is and a little each its own way.
     */
    private void mass(V c, double rad, double flat, double size, Mat[] tone, int salt, Mat accent, double share) {
        r.ellipsoid(c, V.of(rad * 0.86, 0, 0), V.of(0, rad * flat * 0.84, 0), V.of(0, 0, rad * 0.86), tone[0].shade(0.72));
        int n = (int) (11.5 * rad * rad / (size * size));
        for (int i = 0; i < n; i++) {
            double y = 1 - 2 * (i + 0.5) / n, q = Math.sqrt(1 - y * y), a = i * 2.399963 + rnd(salt) * 6.28;
            V d = V.of(Math.cos(a) * q, y, Math.sin(a) * q);
            double j = rnd(salt + 7 * i + 1), h = rnd(salt + 7 * i + 2), g = rnd(salt + 7 * i + 3), out = 0.80 + 0.32 * j;
            // Lumps on the mass, so that it is not a ball.
            out *= 0.92 + 0.20 * noise(c.x * 3 + d.x * 2.6, c.y * 3 + d.y * 2.6, c.z * 3 + d.z * 2.6);
            V at = c.add(V.of(d.x * rad * out, d.y * rad * flat * out, d.z * rad * out));
            V axis = V.of(d.x * 0.55 + (h - 0.5) * 1.3, d.y * 0.25 - 0.40 + (g - 0.5) * 0.7, d.z * 0.55 + (j - 0.5) * 1.3).norm();
            V lit = V.of(d.x + (h - 0.5) * 0.75, d.y + 0.18 + (g - 0.5) * 0.65, d.z + (j - 0.5) * 0.75).norm();
            int shade = (int) (1.2 + 3.2 * (out - 0.74) / 0.42 + 1.4 * Math.max(-0.5, d.y) + 1.6 * (g - 0.4));
            boolean bloom = accent != null && h < share;
            Mat m = bloom ? accent : tone[Math.max(0, Math.min(6, shade))];
            leaf(r, at, axis, d, size * (0.80 + 0.45 * g), size * 0.34, lit, m);
        }
    }

    /** A bough in three bent lengths, from a to b, rising in the middle. */
    private void bough(V a, V b, double ra, double rb, double arch, int salt, Mat m) {
        V last = a;
        double len = b.sub(a).len();
        for (int i = 1; i <= 4; i++) {
            double u = i / 4.0;
            V next = i == 4 ? b : a.lerp(b, u).add(V.of((rnd(salt + i) - 0.5) * 0.16 * len, arch * Math.sin(Math.PI * u), (rnd(salt + 5 + i) - 0.5) * 0.16 * len));
            r.capsule(last, next, ra + (rb - ra) * (u - 0.25), ra + (rb - ra) * u, m);
            last = next;
        }
    }

    /** A trunk to {@code top}, bent a little, spread at the foot into roots. */
    private void trunk(V top, double foot, double head, Mat m, int salt) {
        V last = V.of(0, -0.02, 0);
        for (int i = 1; i <= 5; i++) {
            double u = i / 5.0, sway = 0.05 * Math.sin(u * Math.PI) * (rnd(salt) - 0.5) * 2;
            V next = V.of(top.x * u + sway, top.y * u, top.z * u - sway * 0.6);
            r.capsule(last, next, foot + (head - foot) * (u - 0.2), foot + (head - foot) * u, m);
            last = next;
        }
        int roots = 5 + (int) (rnd(salt + 1) * 3);
        for (int i = 0; i < roots; i++) {
            double a = i * Math.PI * 2 / roots + rnd(salt + 10 + i) * 0.7, out = foot * (1.9 + rnd(salt + 20 + i));
            V knee = V.of(Math.cos(a) * foot * 0.95, foot * 0.55, Math.sin(a) * foot * 0.95);
            r.capsule(V.of(Math.cos(a) * foot * 0.35, foot * 2.0, Math.sin(a) * foot * 0.35), knee, foot * 0.55, foot * 0.42, m);
            r.capsule(knee, V.of(Math.cos(a + 0.2) * out, -0.01, Math.sin(a + 0.2) * out), foot * 0.42, foot * 0.12, m);
        }
    }

    /** What grows under it: grass, ferns, in autumn toadstools and fallen leaves. */
    private void underfoot(int season, double wide, Mat[] fallen, int salt) {
        boolean cold = season == WINTER, dry = season >= WITHERED;
        Mat[] grass = cold || dry ? tones(0.56, 0.50, 0.30) : season == AUTUMN ? tones(0.50, 0.50, 0.22) : tones(0.32, 0.46, 0.18);
        int blades = cold ? 26 : 70;
        for (int i = 0; i < blades; i++) {
            double a = rnd(salt + i) * 6.283, d = wide * (0.35 + 0.65 * Math.sqrt(rnd(salt + 100 + i))), tall = 0.09 + 0.14 * rnd(salt + 200 + i);
            V at = V.of(Math.cos(a) * d, 0, Math.sin(a) * d);
            V axis = V.of(Math.cos(a) * 0.35 + (rnd(salt + 300 + i) - 0.5) * 0.7, 1, Math.sin(a) * 0.35).norm();
            leaf(r, at, axis, V.of(Math.cos(a), 0.2, Math.sin(a)), tall, 0.012, V.of(0.1, 0.95, 0.2).norm(), grass[1 + (i % 5)]);
        }
        if (!cold && !dry) {
            Mat[] fern = season == AUTUMN ? tones(0.62, 0.42, 0.16) : tones(0.28, 0.46, 0.18);
            double at0 = rnd(salt + 400) * 6.283;
            V root = V.of(Math.cos(at0) * wide * 0.72, 0, Math.sin(at0) * wide * 0.72);
            for (int f = 0; f < 8; f++) {
                double a = f * 0.785 + rnd(salt + 410 + f) * 0.5;
                for (int k = 1; k < 9; k++) {
                    double u = k / 9.0, out = 0.30 * u, up = 0.21 * Math.sin(u * 2.5);
                    V p = root.add(V.of(Math.cos(a) * out, up, Math.sin(a) * out));
                    for (int e = -1; e <= 1; e += 2) {
                        V side = V.of(-Math.sin(a) * e + Math.cos(a) * 0.5, -0.1, Math.cos(a) * e + Math.sin(a) * 0.5).norm();
                        leaf(r, p, side, V.UP, 0.105 * (1 - 0.8 * u) + 0.012, 0.016, V.UP, fern[2 + (k + f) % 4]);
                    }
                }
            }
        }
        if (season == AUTUMN) {
            for (int i = 0; i < 34 && fallen != null; i++) {
                double a = rnd(salt + 500 + i) * 6.283, d = wide * 1.35 * Math.sqrt(rnd(salt + 540 + i)), b = rnd(salt + 580 + i) * 6.283;
                leaf(r, V.of(Math.cos(a) * d, 0.02, Math.sin(a) * d), V.of(Math.cos(b), 0.12, Math.sin(b)).norm(), V.UP, 0.085, 0.030, V.UP, fallen[2 + i % 5]);
            }
            for (int i = 0; i < 3; i++) {
                double a = rnd(salt + 620) * 6.283 + 0.35 * i, d = wide * (0.62 + 0.12 * i), h = 0.07 + 0.03 * i;
                V at = V.of(Math.cos(a) * d, 0, Math.sin(a) * d);
                r.capsule(at, at.add(V.of(0, h, 0)), 0.017, 0.014, Mat.of(0xE8DEC8));
                r.ellipsoid(at.add(V.of(0, h, 0)), V.of(0.047, 0, 0), V.of(0, 0.030, 0), V.of(0, 0, 0.047), Mat.of(0xA8452C));
                r.sphere(at.add(V.of(0.018, h + 0.026, 0.020)), 0.008, Mat.of(0xF0E8D8));
            }
        }
    }

    // --------------------------------------------------------- end of life

    /**
     * A tree in its last years: the same shape, but the foliage thin, dry
     * and brown, gaps in the crown where limbs have died back.
     */
    private void withered(Species species) {
        Mat[] dry = tones(0.62, 0.46, 0.22);
        switch (species) {
            case CONIFER: {
                double lean = (rnd(1) - 0.5) * 0.12, height = 4.2 * (0.9 + rnd(2) * 0.15);
                trunk(V.of(lean, height - 0.4, 0), 0.14, 0.03, BARK, 700);
                whorls(lean, height, 0.60, 0.95, dry, 0.42, 0.45);
                break;
            }
            case BROADLEAF: {
                double height = 3.6 * (0.9 + rnd(4) * 0.15);
                V crown = V.of((rnd(5) - 0.5) * 0.3, height * 0.66, (rnd(6) - 0.5) * 0.3), fork = V.of(crown.x * 0.4, height * 0.38, crown.z * 0.4);
                trunk(fork, 0.20, 0.14, BARK, 700);
                int limbs = 5;
                for (int i = 0; i < limbs; i++) {
                    double a = i * Math.PI * 2 / limbs + rnd(30 + i);
                    V tip = crown.add(V.of(Math.cos(a) * 0.85, 0.25 + rnd(40 + i) * 0.50, Math.sin(a) * 0.85));
                    bough(fork, tip, 0.10, 0.045, 0.10, 720 + i * 11, BARK);
                    twigs(tip, a, 0.50, 5, 760 + i * 40, BARK, rnd(320 + i) < 0.65 ? dry : null, 0.085, 5);
                }
                break;
            }
            case SHRUB:
            default:
                for (int i = 0; i < 9; i++) {
                    double a = rnd(200 + i) * Math.PI * 2;
                    V end = V.of(Math.cos(a) * 0.42, 0.45 + rnd(210 + i) * 0.45, Math.sin(a) * 0.42);
                    bough(V.of(0, 0, 0), end, 0.035, 0.012, 0.05, 720 + i * 11, BARK);
                    twigs(end, a, 0.18, 3, 860 + i * 20, BARK, i % 2 == 0 ? dry : null, 0.060, 4);
                }
                break;
        }
        underfoot(WITHERED, species == Species.SHRUB ? 0.35 : 0.50, null, 900);
    }

    /**
     * A dead tree: grey wood without bark or leaf, the top snapped off and
     * a few stubs where the limbs were. It stands a while, then it falls.
     */
    private void snag(Species species) {
        switch (species) {
            case CONIFER: {
                double lean = (rnd(1) - 0.5) * 0.18, height = 4.2 * (0.55 + rnd(2) * 0.2);
                V top = V.of(lean, height, 0);
                trunk(top, 0.15, 0.075, DEADWOOD, 700);
                splinters(top, 0.075, 710);
                for (int i = 0; i < 15; i++) {
                    double y = 0.6 + i * (height - 0.8) / 15, a = i * 2.4 + rnd(400 + i), len = 0.18 + rnd(410 + i) * 0.42;
                    V at = V.of(lean * (y / height), y, 0), end = at.add(V.of(Math.cos(a) * len, -0.10 - 0.10 * len, Math.sin(a) * len));
                    r.capsule(at, end, 0.030, 0.010, DEADWOOD);
                    if (i % 3 == 0) {
                        r.capsule(end, end.add(V.of(Math.cos(a + 0.7) * 0.13, -0.02, Math.sin(a + 0.7) * 0.13)), 0.011, 0.005, DEADWOOD);
                    }
                }
                brackets(lean / height, 0.115, 730);
                break;
            }
            case BROADLEAF: {
                double height = 3.6 * (0.9 + rnd(4) * 0.15);
                V fork = V.of((rnd(5) - 0.5) * 0.12, height * 0.38, (rnd(6) - 0.5) * 0.12);
                trunk(fork, 0.21, 0.14, DEADWOOD, 700);
                int limbs = 3 + (int) (rnd(7) * 2);
                for (int i = 0; i < limbs; i++) {
                    double a = i * Math.PI * 2 / limbs + rnd(30 + i), len = 0.5 + rnd(420 + i) * 0.7;
                    V tip = fork.add(V.of(Math.cos(a) * len * 0.7, len, Math.sin(a) * len * 0.7));
                    bough(fork, tip, 0.095, 0.050, 0.06, 740 + i * 11, DEADWOOD);
                    splinters(tip, 0.050, 780 + i * 9);
                    V mid = fork.lerp(tip, 0.6);
                    r.capsule(mid, mid.add(V.of(Math.cos(a + 1) * 0.32, 0.20, Math.sin(a + 1) * 0.32)), 0.032, 0.010, DEADWOOD);
                }
                // A hollow, where an owl might be.
                r.ellipsoid(V.of(fork.x * 0.7 + 0.09, height * 0.27, 0.13), V.of(0.050, 0, -0.03), V.of(0, 0.085, 0), V.of(0.02, 0, 0.035), Mat.of(0x1C1612));
                brackets(0, 0.17, 730);
                break;
            }
            case SHRUB:
            default:
                for (int i = 0; i < 10; i++) {
                    double a = rnd(200 + i) * Math.PI * 2;
                    V end = V.of(Math.cos(a) * 0.4, 0.30 + rnd(210 + i) * 0.38, Math.sin(a) * 0.4);
                    bough(V.of(0, 0, 0), end, 0.030, 0.010, 0.04, 720 + i * 11, DEADWOOD);
                    twigs(end, a, 0.13, 2, 860 + i * 20, DEADWOOD, null, 0, 0);
                }
                break;
        }
        underfoot(DEAD, species == Species.SHRUB ? 0.35 : 0.50, null, 900);
    }

    /** Where wood has snapped. */
    private void splinters(V at, double rad, int salt) {
        for (int k = 0; k < 7; k++) {
            double a = k * 0.898, h = rad * (1.2 + 3.2 * rnd(salt + k));
            V foot = at.add(V.of(Math.cos(a) * rad * 0.6, 0, Math.sin(a) * rad * 0.6));
            r.capsule(foot, foot.add(V.of(Math.cos(a) * rad * 0.15, h, Math.sin(a) * rad * 0.15)), rad * 0.42, rad * 0.07, DEADWOOD);
        }
    }

    /** Shelves of fungus on a dead trunk. */
    private void brackets(double lean, double rad, int salt) {
        double a = rnd(salt) * 1.6 + 0.2;
        for (int k = 0; k < 4; k++) {
            double y = 0.42 + 0.17 * k, b = a + 0.35 * (k % 2);
            V at = V.of(lean * y + Math.cos(b) * rad, y, Math.sin(b) * rad);
            double size = 0.085 - 0.012 * k;
            r.ellipsoid(at, V.of(size, 0, 0), V.of(0, 0.022, 0), V.of(0, 0, size), Mat.of(0xB88A56));
            r.ellipsoid(at.add(V.UP, 0.010), V.of(size * 0.7, 0, 0), V.of(0, 0.020, 0), V.of(0, 0, size * 0.7), Mat.of(0x7A5432));
        }
    }

    /** Twigs off the end of a bough, forked, with leaves on them if any are given. */
    private void twigs(V tip, double heading, double len, int n, int salt, Mat wood, Mat[] leaves, double size, int each) {
        for (int k = 0; k < n; k++) {
            double a = heading + (k - (n - 1) / 2.0) * 1.0 + (rnd(salt + k) - 0.5) * 0.9, up = 0.25 + rnd(salt + 20 + k) * 0.85;
            V dir = V.of(Math.cos(a), up, Math.sin(a)).norm(), end = tip.add(dir, len * (0.7 + 0.5 * rnd(salt + 40 + k)));
            double rad = Math.max(0.011, len * 0.045);
            r.capsule(tip, end, rad, rad * 0.45, wood);
            for (int e = -1; e <= 1; e += 2) {
                V from = tip.lerp(end, 0.45 + 0.2 * rnd(salt + 60 + k)), d = dir.add(V.of(-Math.sin(a) * 0.7 * e, 0.15, Math.cos(a) * 0.7 * e)).norm();
                r.capsule(from, from.add(d, len * 0.50), rad * 0.62, rad * 0.28, wood);
                if (leaves != null) {
                    for (int q = 0; q < each; q++) {
                        double h = rnd(salt + 80 + k * 13 + q * 3 + (e > 0 ? 7 : 0));
                        V at = from.add(d, len * 0.50 * (q + 1.0) / each);
                        leaf(r, at, V.of(h - 0.5, -0.9, 0.5 - h * h).norm(), d, size, size * 0.34, V.of(h - 0.5, 0.75, 0.45).norm(), leaves[(int) (1 + h * 5.9)]);
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------ conifer

    private void conifer(int season, int variant) {
        double lean = (rnd(1) - 0.5) * 0.12, height = 4.2 * (0.9 + rnd(2) * 0.15);
        double tone = 0.94 + variant * 0.04;
        if (variant == 2) {
            pine(season, lean, height);
        } else {
            trunk(V.of(lean, height - 0.35, 0), 0.14, 0.025, BARK, 700);
            if (season == SPRING) {
                tone *= 1.14;
            }
            Mat[] needles = variant == 1 ? tones(0.20 * tone, 0.38 * tone, 0.28 * tone) : tones(0.20 * tone, 0.38 * tone, 0.20 * tone);
            whorls(lean, height, 0.42, 1.40, needles, 1, 0);
            cones(season, lean, height);
        }
        underfoot(season, 0.55, tones(0.50, 0.34, 0.18), 900);
    }

    private void cones(int season, double lean, double height) {
        if (season == AUTUMN || season == WINTER) {
            // Cones hung from the upper boughs.
            for (int i = 0; i < 11; i++) {
                double y = height * (0.62 + 0.27 * rnd(840 + i)), a = i * 2.4, out = 1.15 * (1 - y / height) * 1.05;
                V at = V.of(lean * y / height + Math.cos(a) * out, y - 0.08, Math.sin(a) * out);
                r.capsule(at, at.add(V.of(0, -0.13, 0)), 0.030, 0.018, Mat.of(0x8A5A34).as(Mat.Grain.FEATHER));
            }
        }
    }

    /**
     * The boughs of a spruce, whorl over whorl: each a spine that droops and
     * turns up at the end, feathered on both sides with sprays of needles.
     *
     * @param share how much of it still has needles, 1 all
     * @param bare  chance of a bough having lost them altogether
     */
    private void whorls(double lean, double height, double base, double wide, Mat[] tone, double share, double bare) {
        int rows = 17;
        for (int i = 0; i < rows; i++) {
            double t = i / (double) (rows - 1), y = base + (height - base - 0.16) * t;
            double radius = wide * Math.pow(1 - t, 0.82) * (0.90 + 0.18 * rnd(10 + i)) + 0.07;
            V axis = V.of(lean * (y / height), y, 0);
            if (share >= 1) {
                // The dark inside, so that one does not see through it.
                double deep = radius * 0.62;
                r.ellipsoid(axis.add(V.UP, -0.02), V.of(deep, 0, 0), V.of(0, 0.13, 0), V.of(0, 0, deep), tone[0].shade(0.55));
            }
            int boughs = 9 + (int) (radius * 5);
            for (int k = 0; k < boughs; k++) {
                double a = (k + 0.5 * (i & 1)) * Math.PI * 2 / boughs + rnd(20 + i) * 0.8, len = radius * (0.84 + 0.30 * rnd(600 + i * 23 + k));
                boolean gone = bare > 0 && rnd(1200 + i * 23 + k) < bare;
                V side = V.of(-Math.sin(a), 0, Math.cos(a)), last = axis;
                int nodes = Math.max(3, (int) (len / 0.095));
                for (int q = 1; q <= nodes; q++) {
                    double u = q / (double) nodes;
                    // Down with its own weight, and up again at the tip.
                    double drop = -0.34 * len * u + 0.17 * len * u * u * u;
                    V p = axis.add(V.of(Math.cos(a) * len * u, drop, Math.sin(a) * len * u));
                    r.capsule(last, p, 0.022 * (1 - 0.6 * u), 0.020 * (1 - 0.7 * u), BARK);
                    V out = p.sub(last).norm();
                    last = p;
                    if (gone || share < 1 && rnd(1800 + i * 97 + k * 11 + q) > share) {
                        continue;
                    }
                    double spray = 0.075 + 0.15 * len * Math.sin(Math.PI * Math.min(1, u * 0.80 + 0.12));
                    int shade = (int) Math.max(0, Math.min(6, 0.6 + 4.0 * u + 1.8 * (rnd(2400 + i * 31 + k * 7 + q) - 0.4)));
                    for (int e = -1; e <= 1; e += 2) {
                        V d = out.mul(0.80).add(side, 0.85 * e).add(V.UP, -0.16).norm();
                        V lit = V.of(Math.cos(a) * 0.55, 0.85, Math.sin(a) * 0.55).add(side, 0.25 * e).norm();
                        leaf(r, p, d, V.UP, spray, 0.024, lit, tone[shade]);
                        leaf(r, p.add(out, -0.040), d.add(V.UP, 0.10).norm(), V.UP, spray * 0.86, 0.020, lit, tone[Math.max(0, shade - 1)]);
                    }
                    if (q == nodes) {
                        // The youngest needles, at the end of it, paler.
                        leaf(r, p, out.add(V.UP, 0.10).norm(), V.UP, 0.10, 0.026, V.of(Math.cos(a) * 0.4, 0.9, Math.sin(a) * 0.4).norm(), tone[6]);
                    }
                }
            }
        }
        V top = V.of(lean, height - 0.36, 0);
        for (int k = 0; k < 26 && share >= 1; k++) {
            double a = k * 2.4, y = 0.40 * k / 26.0;
            leaf(r, top.add(V.of(0, y, 0)), V.of(Math.cos(a), 1.1 + y * 2, Math.sin(a)).norm(), V.of(Math.cos(a), 0, Math.sin(a)), 0.15 - 0.17 * y, 0.020, V.of(Math.cos(a) * 0.6, 0.8, Math.sin(a) * 0.6).norm(), tone[2 + k % 5]);
        }
    }

    /** A Scots pine: a tall bare trunk, red in its upper half, and flat clouds of needles on crooked boughs. */
    private void pine(int season, double lean, double height) {
        V top = V.of(lean * 2, height * 0.88, 0);
        trunk(top.mul(0.45), 0.15, 0.115, BARK, 700);
        bough(top.mul(0.44), top, 0.112, 0.045, 0.02, 705, PINE_BARK);
        Mat[] tone = season == SPRING ? tones(0.30, 0.47, 0.28) : tones(0.25, 0.41, 0.27);
        int clouds = 13;
        for (int i = 0; i < clouds; i++) {
            double t = i / (double) (clouds - 1), a = i * 2.399 + rnd(710 + i) * 0.6, out = (1.02 - 0.72 * t) * (0.72 + 0.45 * rnd(730 + i));
            V from = top.mul(0.62 + 0.36 * t), at = from.add(V.of(Math.cos(a) * out, 0.10 + 0.20 * rnd(750 + i), Math.sin(a) * out));
            bough(from, at, 0.040, 0.018, 0.05, 770 + i * 11, PINE_BARK);
            double rad = 0.40 + 0.16 * rnd(790 + i);
            r.ellipsoid(at.add(V.UP, 0.04), V.of(rad * 0.74, 0, 0), V.of(0, rad * 0.30, 0), V.of(0, 0, rad * 0.74), tone[0].shade(0.60));
            for (int k = 0; k < 44; k++) {
                // Tufts, each a brush of needles.
                double b = k * 2.399, d = rad * Math.sqrt((k + 0.5) / 44), up = rad * 0.42 * Math.sqrt(Math.max(0, 1 - d * d / (rad * rad)));
                V tuft = at.add(V.of(Math.cos(b) * d, up * (k % 5 == 0 ? -0.3 : 1) + 0.03, Math.sin(b) * d));
                for (int q = 0; q < 9; q++) {
                    double c = q * 0.698 + k;
                    V dir = V.of(Math.cos(c) * 0.9 + Math.cos(b) * 0.4 * d / rad, 0.75, Math.sin(c) * 0.9 + Math.sin(b) * 0.4 * d / rad).norm();
                    int shade = (int) Math.max(0, Math.min(6, 1.5 + 3.5 * up / (rad * 0.42) * rnd(1300 + i * 50 + k) + q % 3));
                    leaf(r, tuft, dir, V.of(-Math.sin(c), 0.2, Math.cos(c)), 0.115, 0.010, V.of(Math.cos(b) * d / rad, 1.0, Math.sin(b) * d / rad).norm(), tone[shade]);
                }
            }
        }
        for (int i = 0; i < 4; i++) {
            // Dead stubs on the trunk below.
            double y = height * (0.24 + 0.075 * i), a = i * 2.2 + rnd(820);
            V at = V.of(top.x * y / top.y, y, 0);
            r.capsule(at, at.add(V.of(Math.cos(a) * 0.30, 0.02, Math.sin(a) * 0.30)), 0.022, 0.008, BARK);
        }
    }

    // ---------------------------------------------------------- broadleaf

    /** Forms of an orchard tree, and its states: the four seasons, and autumn once the fruit is in. */
    public static final int FRUIT_VARIANTS = 3, FRUIT_STATES = 5;

    /** A low, round-headed apple tree: white with blossom in spring, hung with red in autumn. */
    public static void fruit(Raster r, int state, int variant) {
        Trees t = new Trees(r, 0x9E3779B97F4A7C15L * (variant + 11));
        r.ink = 0.45;
        r.ink = 0.20;
        double height = 1.0 + t.rnd(1) * 0.15;
        V fork = V.of((t.rnd(2) - 0.5) * 0.16, height, (t.rnd(3) - 0.5) * 0.16);
        t.trunk(fork, 0.14, 0.10, BARK, 700);
        V[] tips = new V[6];
        for (int i = 0; i < tips.length; i++) {
            double a = i * Math.PI * 2 / tips.length + t.rnd(10 + i) * 0.7;
            tips[i] = fork.add(V.of(Math.cos(a) * 0.72, 0.62 + t.rnd(20 + i) * 0.35, Math.sin(a) * 0.72));
            t.bough(fork, tips[i], 0.075, 0.035, 0.06, 720 + i * 11, BARK);
        }
        if (state == WINTER) {
            for (int i = 0; i < tips.length; i++) {
                t.twigs(tips[i], Math.atan2(tips[i].z - fork.z, tips[i].x - fork.x), 0.40, 6, 1000 + i * 120, BARK, null, 0, 0);
                t.twigs(fork.lerp(tips[i], 0.6), Math.atan2(tips[i].z - fork.z, tips[i].x - fork.x), 0.34, 3, 1060 + i * 120, BARK, null, 0, 0);
            }
            t.underfoot(WINTER, 0.50, null, 900);
            return;
        }
        boolean blossom = state == SPRING;
        Mat[] leaf = blossom ? tones(0.52, 0.64, 0.32) : state == SUMMER ? tones(0.42, 0.64, 0.28) : tones(0.70, 0.68, 0.28);
        Mat petal = blossom ? Mat.of(variant == 1 ? 0xF6D4DA : 0xFBF0F0) : null;
        V mid = fork.add(V.of(0, 0.72, 0));
        t.mass(mid, 0.80, 0.78, 0.095, leaf, 2000, petal, 0.80);
        for (int i = 0; i < tips.length; i++) {
            t.mass(tips[i], 0.44 + t.rnd(40 + i) * 0.12, 0.86, 0.092, leaf, 9000 + i * 5000, petal, 0.82);
        }
        if (state == AUTUMN) {
            // Apples over the crown, more of them on the side one sees, and a few in the grass.
            for (int i = 0; i < 34; i++) {
                double a = t.rnd(200 + i) * Math.PI * 2, up = t.rnd(240 + i) * 1.1 - 0.25, c = Math.sqrt(Math.max(0, 1 - up * up * 0.8));
                apple(r, mid.add(V.of(Math.cos(a) * c * 1.16, up * 0.76, Math.sin(a) * c * 1.16)), 0.074, i);
            }
            for (int i = 0; i < 7; i++) {
                double a = t.rnd(300 + i) * Math.PI * 2, d = 0.45 + 0.55 * t.rnd(320 + i);
                apple(r, V.of(Math.cos(a) * d, 0.06, Math.sin(a) * d), 0.066, i + 1);
            }
        }
        t.underfoot(state == 4 ? AUTUMN : state, 0.50, tones(0.66, 0.52, 0.20), 900);
    }

    /** Red on the sunny side, yellow on the other, with its stalk and a leaf. */
    private static void apple(Raster r, V at, double rad, int k) {
        r.sphere(at, rad, Mat.of(k % 4 == 0 ? 0xE0B040 : 0xD04030).shine(0.35));
        r.sphere(at.add(V.of(rad * 0.30, rad * 0.34, rad * 0.28)), rad * 0.62, Mat.of(k % 4 == 0 ? 0xE8903C : 0xB82A24).shine(0.35));
        r.capsule(at.add(V.UP, rad * 0.8), at.add(V.of(0.012, rad * 1.45, 0)), 0.009, 0.007, Mat.of(0x4A3420));
        leaf(r, at.add(V.UP, rad * 1.1), V.of(0.8, 0.35, 0.4).norm(), V.UP, 0.075, 0.024, V.UP, Mat.of(0x6E8E3A));
    }

    private static final int OAK = 0, CHERRY = 1, BIRCH = 2, BEECH = 3;

    private void broadleaf(int season, int variant) {
        double height = 3.6 * (0.9 + rnd(4) * 0.15);
        boolean birch = variant == BIRCH, oak = variant == OAK;
        Mat bark = birch ? BIRCH_BARK : variant == CHERRY ? CHERRY_BARK : variant == BEECH ? BEECH_BARK : BARK;
        V crown = V.of((rnd(5) - 0.5) * 0.3, height * 0.66, (rnd(6) - 0.5) * 0.3);
        V fork = V.of(crown.x * 0.4, height * (birch ? 0.46 : oak ? 0.33 : 0.38), crown.z * 0.4);
        trunk(fork, birch ? 0.13 : oak ? 0.24 : 0.19, birch ? 0.085 : oak ? 0.18 : 0.13, bark, 700);
        // Main limbs from the fork into the crown, and one going on up.
        int limbs = oak ? 7 : 6;
        double wide = birch ? 0.70 : oak ? 1.02 : 0.88;
        V[] tips = new V[limbs + 1];
        for (int i = 0; i < limbs; i++) {
            double a = i * Math.PI * 2 / limbs + rnd(30 + i) * 0.8;
            tips[i] = crown.add(V.of(Math.cos(a) * wide, (birch ? -0.25 : -0.10) + rnd(40 + i) * 0.70, Math.sin(a) * wide));
            bough(fork, tips[i], birch ? 0.055 : oak ? 0.115 : 0.090, birch ? 0.022 : 0.045, birch ? 0.22 : 0.12, 720 + i * 11, bark);
        }
        tips[limbs] = crown.add(V.of(0, birch ? 1.05 : 0.70, 0));
        bough(fork, tips[limbs], birch ? 0.075 : 0.11, 0.030, 0, 820, bark);
        if (season == WINTER) {
            // Bare: twigs off every limb. What snow lies on them the shader lays.
            Mat twig = birch ? Mat.of(0x5A4238) : bark;
            for (int i = 0; i <= limbs; i++) {
                double a = Math.atan2(tips[i].z - fork.z, tips[i].x - fork.x) + (i == limbs ? 1.5 : 0);
                twigs(tips[i], a, birch ? 0.46 : 0.56, 7, 1000 + i * 200, twig, null, 0, 0);
                twigs(fork.lerp(tips[i], 0.72), a, 0.46, 4, 1090 + i * 200, twig, null, 0, 0);
                twigs(fork.lerp(tips[i], 0.45), a + 0.6, 0.36, 3, 1150 + i * 200, twig, null, 0, 0);
            }
            underfoot(WINTER, 0.60, null, 900);
            return;
        }
        Mat[] leaves = leaves(season, variant);
        Mat bloom = season == SPRING && variant == CHERRY ? Mat.of(0xFAEAEE) : null;
        double size = birch ? 0.078 : oak ? 0.110 : 0.098;
        for (int i = 0; i <= limbs; i++) {
            double rad = (birch ? 0.40 : oak ? 0.62 : 0.56) + rnd(160 + i) * 0.16;
            mass(tips[i].add(V.UP, 0.06), rad, birch ? 1.05 : 0.80, size, leaves, 10000 + i * 9000, bloom, 0.72);
        }
        int more = birch ? 5 : 6;
        for (int i = 0; i < more; i++) {
            double a = rnd(100 + i) * Math.PI * 2, d = Math.sqrt(rnd(120 + i)) * wide * 0.80, y = (rnd(140 + i) - 0.25) * (birch ? 1.3 : 0.9);
            mass(crown.add(V.of(Math.cos(a) * d, y, Math.sin(a) * d)), (birch ? 0.38 : 0.55) + rnd(180 + i) * 0.18, 0.85, size, leaves, 90000 + i * 9000, bloom, 0.72);
        }
        if (birch) {
            // Its thin shoots hang.
            for (int i = 0; i < 26; i++) {
                double a = i * 2.399, d = wide * (0.75 + 0.45 * rnd(1500 + i));
                V at = crown.add(V.of(Math.cos(a) * d, -0.05 + 0.5 * rnd(1530 + i), Math.sin(a) * d)), end = at.add(V.of(Math.cos(a) * 0.10, -0.55, Math.sin(a) * 0.10));
                r.capsule(at, end, 0.012, 0.006, Mat.of(0x5A4238));
                for (int q = 1; q < 9; q++) {
                    double h = rnd(1560 + i * 9 + q);
                    leaf(r, at.lerp(end, q / 8.0), V.of(h - 0.5, -0.8, 0.5 - h).norm(), V.of(Math.cos(a), 0.2, Math.sin(a)), size, size * 0.36, V.of(Math.cos(a) * 0.7, 0.6, Math.sin(a) * 0.7).norm(), leaves[(int) (1 + h * 5.9)]);
                }
            }
        }
        underfoot(season, 0.60, leaves, 900);
    }

    private Mat[] leaves(int season, int variant) {
        // Every kind has its own green, and turns its own colour.
        double[][] green = {{0.37, 0.53, 0.24}, {0.39, 0.58, 0.28}, {0.46, 0.63, 0.29}, {0.35, 0.57, 0.26}};
        double[][] fall = {{0.70, 0.50, 0.22}, {0.78, 0.30, 0.17}, {0.90, 0.72, 0.24}, {0.86, 0.47, 0.18}};
        double[] c = season == AUTUMN ? fall[variant & 3] : green[variant & 3];
        return season == SPRING ? tones(c[0] * 1.32, c[1] * 1.28, c[2] * 1.14) : season == AUTUMN ? tones(c[0] * 1.16, c[1] * 1.14, c[2]) : tones(c[0], c[1] * 1.10, c[2]);
    }

    // -------------------------------------------------------------- shrub

    private void shrub(int season, int variant) {
        int stems = 11;
        for (int i = 0; i < stems; i++) {
            double a = i * 2.399 + rnd(200 + i);
            V foot = V.of(Math.cos(a) * 0.08, 0, Math.sin(a) * 0.08), end = V.of(Math.cos(a) * (0.30 + 0.22 * rnd(205 + i)), 0.55 + rnd(230 + i) * 0.45, Math.sin(a) * (0.30 + 0.22 * rnd(205 + i)));
            bough(foot, end, 0.030, 0.013, 0.08, 720 + i * 11, BARK);
            if (season == WINTER) {
                twigs(end, a, 0.17, 3, 1000 + i * 100, BARK, null, 0, 0);
                twigs(foot.lerp(end, 0.6), a, 0.15, 2, 1050 + i * 100, BARK, null, 0, 0);
            }
        }
        if (season == WINTER) {
            if ((variant & 1) == 1) {
                // Hips left on it for the birds.
                for (int i = 0; i < 9; i++) {
                    double a = rnd(260 + i) * 6.283;
                    r.sphere(V.of(Math.cos(a) * 0.42, 0.45 + rnd(270 + i) * 0.45, Math.sin(a) * 0.42), 0.026, Mat.of(0xA82A20).shine(0.4));
                }
            }
            underfoot(WINTER, 0.40, null, 900);
            return;
        }
        double[][] green = {{0.38, 0.53, 0.26}, {0.34, 0.50, 0.25}, {0.42, 0.56, 0.30}, {0.36, 0.52, 0.30}};
        double[][] fall = {{0.74, 0.54, 0.22}, {0.64, 0.28, 0.18}, {0.76, 0.44, 0.20}, {0.58, 0.46, 0.22}};
        double[] c = season == AUTUMN ? fall[variant] : green[variant];
        double fresh = season == SPRING ? 1.18 : 1;
        Mat[] leaves = tones(c[0] * fresh, c[1] * fresh, c[2] * fresh);
        Mat bloom = season == SPRING && variant != 0 ? Mat.of(variant == 1 ? 0xF6F0EC : variant == 2 ? 0xF0D040 : 0xF0B8C8) : null;
        int lumps = 5 + (int) (rnd(9) * 3);
        for (int i = 0; i < lumps; i++) {
            double a = i * 2.399 + rnd(220 + i), d = 0.10 + rnd(230 + i) * 0.30, rad = 0.27 + rnd(240 + i) * 0.13;
            mass(V.of(Math.cos(a) * d, rad * 0.9 + 0.08 + rnd(250 + i) * 0.28, Math.sin(a) * d), rad, 0.88, 0.070, leaves, 10000 + i * 5000, bloom, 0.34);
        }
        if ((season == SUMMER || season == AUTUMN) && (variant & 1) == 1) {
            Mat berry = Mat.of(season == AUTUMN ? 0xB02420 : 0x3C2A6A).shine(0.5);
            for (int i = 0; i < 16; i++) {
                double a = rnd(260 + i) * 6.283, up = rnd(270 + i), q = 0.30 + 0.28 * Math.sin(Math.PI * up);
                V at = V.of(Math.cos(a) * q, 0.28 + up * 0.55, Math.sin(a) * q);
                for (int k = 0; k < 4; k++) {
                    r.sphere(at.add(V.of(0.024 * Math.cos(k * 1.7), -0.018 * k, 0.024 * Math.sin(k * 1.7))), 0.023, berry);
                }
            }
        }
        underfoot(season, 0.42, leaves, 900);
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
        Mat[] tone = tones(base[0] * 0.92, base[1] * 0.92, base[2] * 0.92);
        boolean stubble = season == WITHERED || season == DEAD;
        int blades = stubble ? 22 : 52 + variant * 4;
        for (int i = 0; i < blades; i++) {
            double a = rnd(500 + i) * Math.PI * 2, d = Math.sqrt(rnd(600 + i)) * 0.42;
            V root = V.of(Math.cos(a) * d, 0, Math.sin(a) * d);
            double tall = stubble ? 0.25 + rnd(700 + i) * 0.35 : (season == WINTER ? 0.75 : 0.95) + rnd(700 + i) * 0.60;
            double lean = 0.10 + rnd(800 + i) * 0.26, turn = a + (rnd(900 + i) - 0.5) * 1.4;
            V out = V.of(Math.cos(turn), 0, Math.sin(turn)), side = V.of(-Math.sin(turn), 0, Math.cos(turn));
            boolean snapped = !stubble && rnd(1000 + i) < (season == WINTER ? 0.34 : 0.07);
            // A ribbon in five lengths, bending over toward the end.
            V last = root;
            double was = 0.017;
            for (int k = 1; k <= 5; k++) {
                double u = k / 5.0, up = tall * u, away = lean * tall * u * u * 1.5;
                if (snapped && u > 0.55) {
                    up = tall * (0.60 - 0.55 * (u - 0.60));
                    away = lean * tall * 0.5 + 0.75 * tall * (u - 0.55);
                }
                V next = root.add(out, away).add(V.UP, up);
                double now = k == 5 ? 0.002 : 0.019 * (1.05 - 0.55 * u);
                V lit = V.of(out.x * 0.5, 0.65, out.z * 0.5 + 0.35).norm();
                Mat m = tone[Math.min(6, (int) (u * 3.4 + rnd(1100 + i) * 3))];
                r.triangle(last.add(side, -was), last.add(side, was), next.add(side, now), lit, lit, lit, m);
                r.triangle(last.add(side, -was), next.add(side, now), next.add(side, -now), lit, lit, lit, m);
                last = next;
                was = now;
            }
        }
        if (!stubble && season != SPRING) {
            Mat head = Mat.of(season == WINTER ? 0x7E6A54 : 0x6A4428).as(Mat.Grain.FLEECE), stalk = tone[3];
            for (int i = 0; i < 5 + variant; i++) {
                double a = rnd(560 + i) * Math.PI * 2, d = rnd(570 + i) * 0.3, y = 1.20 + rnd(580 + i) * 0.22;
                V foot = V.of(Math.cos(a) * d, 0, Math.sin(a) * d), c0 = V.of(Math.cos(a) * (d + 0.12), y, Math.sin(a) * (d + 0.12));
                r.capsule(foot, c0, 0.013, 0.010, stalk);
                r.capsule(c0, c0.add(V.of(0, 0.17, 0)), 0.036, 0.033, head);
                r.capsule(c0.add(V.of(0, 0.19, 0)), c0.add(V.of(0, 0.29, 0)), 0.010, 0.004, stalk);
                if (season == WINTER) {
                    // Gone to down, on the side of the wind.
                    r.sphere(c0.add(V.of(0.030, 0.11, 0.012)), 0.036, Mat.of(0xD8CCB4).as(Mat.Grain.FLEECE));
                }
            }
        }
    }
}
