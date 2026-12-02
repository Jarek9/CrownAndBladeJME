package com.crownandblade.world;

import java.util.Random;

/**
 * Perlin gradient noise with fractal summing, ported from the All Our Winters
 * world generator.
 *
 * Kept alongside the value noise in WorldMap rather than replacing it. The two
 * do different jobs: the value noise was fitted against a measured reference
 * and decides where land ends and sea begins, and re-basing it would throw
 * that fitting away. This one shapes what grows on the land, where gradient
 * noise earns its keep - value noise interpolated between lattice points
 * clumps into blobs, while Perlin produces the drifting bands that make one
 * hillside wooded and the next one bare.
 */
public final class Perlin {

    private final int[] perm = new int[512];

    public Perlin(long seed) {
        int[] p = new int[256];
        for (int i = 0; i < 256; i++) {
            p[i] = i;
        }
        Random rng = new Random(seed);
        for (int i = 255; i > 0; i--) {
            int j = rng.nextInt(i + 1);
            int t = p[i];
            p[i] = p[j];
            p[j] = t;
        }
        for (int i = 0; i < 512; i++) {
            perm[i] = p[i & 255];
        }
    }

    public double noise(double x, double y) {
        int xi = (int) Math.floor(x) & 255;
        int yi = (int) Math.floor(y) & 255;
        double xf = x - Math.floor(x);
        double yf = y - Math.floor(y);
        double u = fade(xf);
        double v = fade(yf);

        int aa = perm[perm[xi] + yi];
        int ab = perm[perm[xi] + yi + 1];
        int ba = perm[perm[xi + 1] + yi];
        int bb = perm[perm[xi + 1] + yi + 1];

        double x1 = lerp(grad(aa, xf, yf), grad(ba, xf - 1, yf), u);
        double x2 = lerp(grad(ab, xf, yf - 1), grad(bb, xf - 1, yf - 1), u);
        return (lerp(x1, x2, v) + 1) / 2.0;
    }

    public double fbm(double x, double y, int octaves, double persistence, double lacunarity) {
        double total = 0, freq = 1, amp = 1, max = 0;
        for (int i = 0; i < octaves; i++) {
            total += noise(x * freq, y * freq) * amp;
            max += amp;
            amp *= persistence;
            freq *= lacunarity;
        }
        return total / max;
    }

    private static double fade(double t) {
        return t * t * t * (t * (t * 6 - 15) + 10);
    }

    private static double lerp(double a, double b, double t) {
        return a + t * (b - a);
    }

    private static double grad(int hash, double x, double y) {
        switch (hash & 3) {
            case 0:
                return x + y;
            case 1:
                return -x + y;
            case 2:
                return x - y;
            default:
                return -x - y;
        }
    }
}