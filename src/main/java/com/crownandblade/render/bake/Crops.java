package com.crownandblade.render.bake;

/**
 * What grows in the fields, at five stages from sprouts to harvest.
 *
 * Each frame is one clump about two strides across; a field is rows of them.
 * Wheat goes from green blades to drooping golden ears, roots from small
 * rosettes to broad leaves over orange crowns, flax from fine blue-green
 * stems to a haze of blue flowers and then brown seed heads.
 */
public final class Crops {

    public enum Kind {
        WHEAT, ROOTS, FLAX
    }

    public static final int STAGES = 5;
    public static final int VARIANTS = 2;

    private final Raster r;
    private final long seed;

    private Crops(Raster r, long seed) {
        this.r = r;
        this.seed = seed;
    }

    public static void draw(Raster r, Kind kind, int stage, int variant) {
        Crops c = new Crops(r, 0x2545F4914F6CDD1DL * (variant + 3) + kind.ordinal() * 104729L);
        r.ink = 0.25;
        switch (kind) {
            case WHEAT:
                c.wheat(stage);
                break;
            case ROOTS:
                c.roots(stage);
                break;
            case FLAX:
            default:
                c.flax(stage);
                break;
        }
    }

    private double rnd(int salt) {
        long h = seed + salt * 0x9E3779B97F4A7C15L;
        h ^= h >>> 29;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 32;
        return ((h >>> 11) & 0x1FFFFFFFFFFFFFL) / (double) (1L << 53);
    }

    private static Mat blend(int a, int b, double t) {
        double[] x = Mat.rgb(a), y = Mat.rgb(b);
        int rr = (int) Math.round((x[0] + (y[0] - x[0]) * t) * 255);
        int gg = (int) Math.round((x[1] + (y[1] - x[1]) * t) * 255);
        int bb = (int) Math.round((x[2] + (y[2] - x[2]) * t) * 255);
        return Mat.of((rr << 16) | (gg << 8) | bb);
    }

    private void wheat(int stage) {
        double height = new double[]{0.18, 0.45, 0.75, 0.98, 1.02}[stage];
        double ripe = Math.max(0, (stage - 2) / 2.0);
        Mat stalk = blend(0x5E8C34, 0xC8A445, ripe);
        Mat ear = blend(0x8AA040, 0xE0BE5A, ripe);
        int stalks = 60;
        for (int i = 0; i < stalks; i++) {
            double a = rnd(i) * Math.PI * 2;
            double d = Math.sqrt(rnd(100 + i)) * 0.8;
            V base = V.of(Math.cos(a) * d, 0, Math.sin(a) * d);
            double h = height * (0.85 + rnd(200 + i) * 0.25);
            double lean = (rnd(300 + i) - 0.5) * 0.25 + (stage == 4 ? 0.12 : 0);
            V top = base.add(V.of(lean, h, lean * 0.4));
            r.capsule(base, top, 0.034, 0.02, stalk);
            if (stage >= 3) {
                // Ears nod over as they fill.
                V tip = top.add(V.of(0.06 + lean * 0.4, stage == 4 ? -0.05 : 0.10, 0.02));
                r.capsule(top, tip, 0.04, 0.03, ear);
            }
        }
    }

    private void roots(int stage) {
        double size = new double[]{0.12, 0.25, 0.38, 0.48, 0.52}[stage];
        Mat leaf = blend(0x4E8A3A, 0x3E7430, stage / 4.0);
        Mat crown = Mat.of(0xD0702A);
        for (int p = 0; p < 4; p++) {
            double a = rnd(p) * Math.PI * 2;
            double d = 0.25 + rnd(10 + p) * 0.5;
            V c = V.of(Math.cos(a) * d, 0, Math.sin(a) * d);
            int leaves = 5;
            for (int k = 0; k < leaves; k++) {
                double la = k * Math.PI * 2 / leaves + rnd(20 + p * 7 + k);
                V dir = V.of(Math.cos(la), 0.9, Math.sin(la)).norm();
                V mid = c.add(dir, size * 0.55);
                V side = V.UP.cross(dir).norm();
                r.ellipsoid(mid, dir.mul(size * 0.55), side.mul(size * 0.22), dir.cross(side).norm().mul(0.03), leaf);
            }
            if (stage >= 3) {
                r.sphere(c.add(V.of(0, 0.03, 0)), 0.07 + stage * 0.015, crown);
            }
        }
    }

    private void flax(int stage) {
        double height = new double[]{0.15, 0.40, 0.70, 0.88, 0.90}[stage];
        Mat stem = blend(0x6A9A5A, 0x9A8A50, stage == 4 ? 1 : 0);
        Mat flower = Mat.of(0x6E8FE0);
        Mat seed = Mat.of(0x8A6A3A);
        for (int i = 0; i < 55; i++) {
            double a = rnd(i) * Math.PI * 2;
            double d = Math.sqrt(rnd(50 + i)) * 0.8;
            V base = V.of(Math.cos(a) * d, 0, Math.sin(a) * d);
            double h = height * (0.8 + rnd(80 + i) * 0.3);
            V top = base.add(V.of((rnd(90 + i) - 0.5) * 0.15, h, 0));
            r.capsule(base, top, 0.024, 0.014, stem);
            if (stage == 3) {
                r.sphere(top, 0.045, flower);
            } else if (stage == 4) {
                r.sphere(top, 0.035, seed);
            }
        }
    }

    /** What the scythe leaves standing: a hand's breadth of straw, in lines. */
    public static void stubble(Raster r, int variant) {
        r.ink = 0.25;
        Crops c = new Crops(r, 0x51ED270BL * (variant + 5));
        for (int i = 0; i < 46; i++) {
            double x = -0.75 + 1.5 * (i % 23) / 22.0 + (c.rnd(i) - 0.5) * 0.10;
            double z = (i / 23 - 0.5) * 0.8 + (c.rnd(60 + i) - 0.5) * 0.36;
            V base = V.of(x, 0, z);
            Mat straw = blend(0xB08E3E, 0xD8BC6C, c.rnd(120 + i));
            r.capsule(base, base.add(V.of((c.rnd(180 + i) - 0.5) * 0.07, 0.11 + 0.08 * c.rnd(240 + i), 0)),
                    0.030, 0.024, straw);
        }
        // Straws dropped flat between.
        for (int i = 0; i < 5; i++) {
            V at = V.of((c.rnd(300 + i) - 0.5) * 1.2, 0.03, (c.rnd(310 + i) - 0.5) * 1.0);
            double a = c.rnd(320 + i) * Math.PI;
            r.capsule(at, at.add(V.of(Math.cos(a) * 0.35, 0.01, Math.sin(a) * 0.35)), 0.022, 0.014, Mat.of(0xD2B260));
        }
    }

    /** A stook: sheaves bound at the waist and stood up against each other to dry. */
    public static void stook(Raster r, int variant) {
        r.ink = 0.45;
        Crops c = new Crops(r, 0x2C1B3C6DL * (variant + 7));
        int sheaves = 3 + variant % 2;
        for (int s = 0; s < sheaves; s++) {
            double a = Math.PI * 2 * s / sheaves + 0.5 + variant;
            V foot = V.of(Math.cos(a) * 0.30, 0, Math.sin(a) * 0.30);
            V head = V.of(Math.cos(a) * 0.05, 1.0, Math.sin(a) * 0.05);
            V waist = foot.lerp(head, 0.58);
            for (int i = 0; i < 16; i++) {
                double b = c.rnd(s * 40 + i) * Math.PI * 2, d = Math.sqrt(c.rnd(s * 40 + 400 + i));
                V off = V.of(Math.cos(b) * d, 0, Math.sin(b) * d);
                Mat straw = blend(0xB8963F, 0xDDBD62, c.rnd(s * 40 + 800 + i));
                V tie = waist.add(off, 0.07);
                r.capsule(foot.add(off, 0.17), tie, 0.032, 0.026, straw);
                V ear = head.add(off, 0.20);
                r.capsule(tie, ear, 0.026, 0.028, straw);
                r.capsule(ear, ear.add(off, 0.07).add(V.UP, -0.03), 0.042, 0.030, blend(0xD0A648, 0xEACB70, c.rnd(s * 40 + 1200 + i)));
            }
            r.ellipsoid(waist, V.of(0.105, 0, 0), V.of(0, 0.035, 0), V.of(0, 0, 0.105), Mat.of(0x9A7630));
        }
    }
}
