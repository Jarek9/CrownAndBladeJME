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
        int stalks = 105;
        Mat blade = blend(0x6E9C3E, 0xB89A48, ripe), awn = blend(0xA8B858, 0xF0D888, ripe);
        for (int i = 0; i < stalks; i++) {
            double a = rnd(i) * Math.PI * 2, d = Math.sqrt(rnd(200 + i)) * 0.8;
            V base = V.of(Math.cos(a) * d, 0, Math.sin(a) * d);
            double h = height * (0.85 + rnd(400 + i) * 0.25), lean = (rnd(600 + i) - 0.5) * 0.25 + (stage == 4 ? 0.12 : 0);
            V top = base.add(V.of(lean, h, lean * 0.4)), knee = base.lerp(top, 0.55).add(V.of(-lean * 0.18, 0, 0));
            Mat straw = stalk.shade(0.84 + 0.30 * rnd(800 + i));
            r.capsule(base, knee, 0.017, 0.014, straw);
            r.capsule(knee, top, 0.014, 0.011, straw);
            // A joint in the straw, and a blade or two from it.
            r.sphere(knee, 0.018, straw.shade(0.82));
            for (int k = 0; k < (stage < 2 ? 3 : 2); k++) {
                double b = rnd(1000 + i * 3 + k) * 6.283, len = height * (stage < 2 ? 0.75 : 0.34);
                V at = base.lerp(top, stage < 2 ? 0.05 : 0.30 + 0.28 * k), axis = V.of(Math.cos(b) * 0.7, stage < 2 ? 1.2 : 0.8, Math.sin(b) * 0.7).norm();
                Trees.leaf(r, at, axis, V.of(-Math.sin(b), 0.3, Math.cos(b)), len, 0.015, V.of(0.1, 0.8, 0.5).norm(), blade.shade(0.80 + 0.35 * rnd(1400 + i * 3 + k)));
            }
            if (stage >= 3) {
                // The ear: grains in two rows, a beard to it, nodding as it fills.
                V dir = stage == 4 ? V.of(0.75 + lean, 0.10 - 0.6 * rnd(1800 + i), 0.25).norm() : V.of(0.30 + lean, 0.95, 0.1).norm(), side = dir.cross(V.of(0.2, 0.3, 0.9)).norm();
                Mat grain = ear.shade(0.88 + 0.24 * rnd(2000 + i));
                for (int k = 0; k < 5; k++) {
                    V at = top.add(dir, 0.010 + 0.024 * k);
                    for (int e = -1; e <= 1; e += 2) {
                        V g = at.add(side, 0.013 * e);
                        r.ellipsoid(g, dir.mul(0.021).add(side, 0.006 * e), side.mul(0.012), dir.cross(side).norm().mul(0.013), k % 2 == 0 ? grain : grain.shade(0.90));
                        if (k % 2 == 0) {
                            r.capsule(g, g.add(dir, 0.085).add(side, 0.030 * e), 0.0055, 0.002, awn);
                        }
                    }
                }
                r.sphere(top.add(dir, 0.130), 0.013, grain);
            }
        }
        weeds(stage, 0xC83A2C, 0x5A78D8);
    }

    /** Poppies and cornflowers in among it, while it is green or turning. */
    private void weeds(int stage, int one, int two) {
        if (stage < 2) {
            return;
        }
        double tall = 0.72;
        for (int i = 0; i < 3; i++) {
            double a = rnd(3000 + i) * 6.283, d = 0.35 + 0.42 * rnd(3010 + i);
            V foot = V.of(Math.cos(a) * d, 0, Math.sin(a) * d), top = foot.add(V.of(0.05, tall + 0.22 * rnd(3020 + i) + (stage > 2 ? 0.18 : 0), 0.05));
            r.capsule(foot, top, 0.010, 0.008, Mat.of(0x5E8038));
            Mat petal = Mat.of(i == 1 ? two : one);
            for (int k = 0; k < 5; k++) {
                double b = k * 1.2566;
                Trees.leaf(r, top, V.of(Math.cos(b), 0.35, Math.sin(b)).norm(), V.UP, 0.062, 0.030, V.of(Math.cos(b) * 0.4, 0.9, Math.sin(b) * 0.4).norm(), k % 2 == 0 ? petal : petal.shade(0.86));
            }
            r.sphere(top.add(V.UP, 0.012), 0.014, Mat.of(0x241C1C));
        }
    }

    private void roots(int stage) {
        double size = new double[]{0.12, 0.25, 0.38, 0.48, 0.52}[stage];
        Mat leaf = blend(0x5E9A44, 0x4C8438, stage / 4.0), vein = Mat.of(0xB8CC88), soil = Mat.of(0x6A4E34), purple = Mat.of(0x9A4A7A), pale = Mat.of(0xEADFCB);
        for (int p = 0; p < 5; p++) {
            double a = p * 1.2566 + rnd(p) * 0.9, d = 0.30 + rnd(10 + p) * 0.42;
            V c = V.of(Math.cos(a) * d, 0, Math.sin(a) * d);
            // Earthed up round the plant.
            r.ellipsoid(c.add(V.UP, -0.01), V.of(0.19, 0, 0), V.of(0, 0.055, 0), V.of(0, 0, 0.17), soil);
            for (int k = 0; k < 6; k++) {
                double b = rnd(700 + p * 9 + k) * 6.283;
                r.sphere(c.add(V.of(Math.cos(b) * 0.16, 0.030, Math.sin(b) * 0.15)), 0.026, soil.shade(0.80 + 0.4 * rnd(760 + p * 9 + k)));
            }
            int leaves = 6 + Math.min(4, stage * 2);
            for (int k = 0; k < leaves; k++) {
                double la = k * 2.399 + rnd(20 + p * 11 + k), up = 0.55 + 0.75 * (k / (double) leaves), len = size * (0.80 + 0.35 * rnd(120 + p * 11 + k));
                V out = V.of(Math.cos(la), 0, Math.sin(la)), side = V.of(-Math.sin(la), 0, Math.cos(la)), last = c.add(V.UP, 0.05);
                double was = 0.012;
                Mat m = leaf.shade(0.80 + 0.36 * rnd(220 + p * 11 + k));
                for (int q = 1; q <= 6; q++) {
                    // Rising from the crown and arching over, its edge crimped.
                    double u = q / 6.0, bend = Math.sin(u * 1.9) / Math.sin(1.9);
                    V next = c.add(V.UP, 0.05).add(out, len * u * (1.15 - 0.35 * up)).add(V.UP, len * up * bend * (1.15 - 0.45 * u * u));
                    double now = size * 0.21 * Math.sin(Math.PI * Math.min(1, 0.18 + u * 0.82)) * (q % 2 == 0 ? 1.12 : 0.90) + 0.002;
                    V lit = V.of(out.x * (u - 0.3), 0.85, out.z * (u - 0.3)).norm(), l = lit.add(side, 0.35).norm(), n = lit.add(side, -0.35).norm();
                    r.triangle(last, last.add(side, was), next.add(side, now), l, l, l, m);
                    r.triangle(last, next.add(side, now), next, l, l, l, m);
                    r.triangle(last, next, next.add(side, -now), n, n, n, m.shade(0.92));
                    r.triangle(last, next.add(side, -now), last.add(side, -was), n, n, n, m.shade(0.92));
                    r.capsule(last.add(V.UP, 0.004), next.add(V.UP, 0.004), 0.0085 * (1.2 - u), 0.0075 * (1.2 - u), q < 3 && stage >= 2 ? purple : vein);
                    last = next;
                    was = now;
                }
            }
            if (stage >= 3) {
                // The root shouldering out of the ground.
                double rad = 0.070 + stage * 0.015;
                r.sphere(c.add(V.of(0, 0.025, 0)), rad, pale);
                r.ellipsoid(c.add(V.of(0, 0.052, 0)), V.of(rad * 0.98, 0, 0), V.of(0, rad * 0.72, 0), V.of(0, 0, rad * 0.98), purple);
            }
        }
    }

    private void flax(int stage) {
        double height = new double[]{0.15, 0.40, 0.70, 0.88, 0.90}[stage];
        Mat stem = blend(0x6A9A5A, 0x9A8A50, stage == 4 ? 1 : 0);
        Mat flower = Mat.of(0x6E8FE0);
        Mat seed = Mat.of(0x8A6A3A);
        Mat eye = Mat.of(0xF0E8B0), leaf = blend(0x7EAA66, 0xA8965A, stage == 4 ? 1 : 0);
        for (int i = 0; i < 84; i++) {
            double a = rnd(i) * Math.PI * 2, d = Math.sqrt(rnd(100 + i)) * 0.8;
            V base = V.of(Math.cos(a) * d, 0, Math.sin(a) * d);
            double h = height * (0.8 + rnd(200 + i) * 0.3);
            V top = base.add(V.of((rnd(300 + i) - 0.5) * 0.15, h, (rnd(350 + i) - 0.5) * 0.10));
            Mat m = stem.shade(0.86 + 0.28 * rnd(400 + i));
            r.capsule(base, top, 0.012, 0.009, m);
            for (int k = 0; k < 6; k++) {
                // Narrow leaves all the way up.
                double b = k * 2.399 + i;
                Trees.leaf(r, base.lerp(top, 0.12 + 0.14 * k), V.of(Math.cos(b) * 0.7, 0.8, Math.sin(b) * 0.7).norm(), V.of(-Math.sin(b), 0.2, Math.cos(b)), 0.075, 0.009, V.of(0.1, 0.85, 0.4).norm(), leaf.shade(0.84 + 0.30 * rnd(500 + i * 6 + k)));
            }
            for (int k = 0; k < 3 && stage >= 2; k++) {
                double b = k * 2.094 + rnd(1100 + i) * 6.283;
                V end = top.add(V.of(Math.cos(b) * 0.055, 0.045 + 0.02 * k, Math.sin(b) * 0.055));
                r.capsule(top.add(V.UP, -0.03), end, 0.007, 0.006, m);
                if (stage == 3 && rnd(1200 + i * 3 + k) < 0.72) {
                    for (int q = 0; q < 5; q++) {
                        double c = q * 1.2566 + k;
                        Trees.leaf(r, end, V.of(Math.cos(c), 0.45, Math.sin(c)).norm(), V.UP, 0.040, 0.017, V.of(Math.cos(c) * 0.4, 0.9, Math.sin(c) * 0.4).norm(), q % 2 == 0 ? flower : flower.shade(1.14));
                    }
                    r.sphere(end.add(V.UP, 0.010), 0.0085, eye);
                } else {
                    // Buds first, and the round bolls at the end.
                    r.sphere(end, stage == 4 ? 0.021 : 0.012, stage == 4 ? seed.shade(0.90 + 0.25 * rnd(1500 + i * 3 + k)) : leaf);
                }
            }
        }
    }

    /** What the scythe leaves standing: a hand's breadth of straw, in lines. */
    public static void stubble(Raster r, int variant) {
        r.ink = 0.25;
        Crops c = new Crops(r, 0x51ED270BL * (variant + 5));
        for (int i = 0; i < 92; i++) {
            double x = -0.75 + 1.5 * (i % 23) / 22.0 + (c.rnd(i) - 0.5) * 0.10;
            double z = (i / 23 % 2 - 0.5) * 0.8 + (c.rnd(600 + i) - 0.5) * 0.36;
            V base = V.of(x, 0, z);
            Mat straw = blend(0xB08E3E, 0xD8BC6C, c.rnd(120 + i));
            r.capsule(base, base.add(V.of((c.rnd(180 + i) - 0.5) * 0.07, 0.11 + 0.08 * c.rnd(240 + i), 0)),
                    0.017, 0.015, straw);
        }
        // Straws dropped flat between.
        for (int i = 0; i < 24; i++) {
            V at = V.of((c.rnd(300 + i) - 0.5) * 1.2, 0.03, (c.rnd(310 + i) - 0.5) * 1.0);
            double a = c.rnd(320 + i) * Math.PI;
            r.capsule(at, at.add(V.of(Math.cos(a) * 0.35, 0.01, Math.sin(a) * 0.35)), 0.012, 0.008, Mat.of(i % 2 == 0 ? 0xD2B260 : 0xBE9C4C));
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
            for (int i = 0; i < 38; i++) {
                double b = c.rnd(s * 40 + i) * Math.PI * 2, d = Math.sqrt(c.rnd(s * 40 + 400 + i));
                V off = V.of(Math.cos(b) * d, 0, Math.sin(b) * d);
                Mat straw = blend(0xB8963F, 0xDDBD62, c.rnd(s * 40 + 800 + i));
                V tie = waist.add(off, 0.07);
                r.capsule(foot.add(off, 0.18), tie, 0.017, 0.014, straw);
                V ear = head.add(off, 0.20);
                r.capsule(tie, ear, 0.014, 0.013, straw);
                Mat gold = blend(0xD0A648, 0xEACB70, c.rnd(s * 40 + 1200 + i));
                V nod = V.of(off.x * 0.9, 0.35 - 0.8 * d, off.z * 0.9).norm();
                for (int k = 0; k < 4; k++) {
                    r.sphere(ear.add(nod, 0.026 * k), 0.021 - 0.002 * k, k % 2 == 0 ? gold : gold.shade(0.88));
                }
                r.capsule(ear.add(nod, 0.07), ear.add(nod, 0.16).add(V.UP, 0.02), 0.006, 0.002, gold);
            }
            r.ellipsoid(waist, V.of(0.105, 0, 0), V.of(0, 0.035, 0), V.of(0, 0, 0.105), Mat.of(0x9A7630));
            // The band, twisted of straw, its ends tucked under.
            for (int k = 0; k < 12; k++) {
                double b0 = k * Math.PI / 6, b1 = b0 + Math.PI / 6;
                r.capsule(waist.add(V.of(Math.cos(b0) * 0.108, 0.010 * (k % 2), Math.sin(b0) * 0.108)), waist.add(V.of(Math.cos(b1) * 0.108, 0.010 * ((k + 1) % 2), Math.sin(b1) * 0.108)), 0.015, Mat.of(k % 2 == 0 ? 0xC8A048 : 0x8A6628));
            }
        }
    }
}
