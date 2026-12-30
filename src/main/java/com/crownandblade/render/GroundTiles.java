package com.crownandblade.render;

import com.jme3.texture.Image;
import com.jme3.texture.Texture;
import com.jme3.texture.Texture2D;
import com.jme3.texture.image.ColorSpace;
import com.jme3.util.BufferUtils;
import java.nio.ByteBuffer;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;

/**
 * The grain of the ground, as fine as the sprites that stand on it.
 *
 * The painted ground holds four texels to a unit, which close up is a smooth
 * wash under figures of sixty. Here every kind of ground is drawn once, blade
 * by blade and stone by stone, on a square that repeats without a seam; the
 * terrain shader lays it over the paint, each kind where it belongs.
 *
 * Four kinds sit in the four channels of each texture. A channel is only
 * light and dark about a middle grey - the colour comes from the paint - so
 * from far off, where the graphics card reads its smaller copies, every one
 * of them fades to nothing by itself and nothing shimmers.
 *
 * Things that stand up are drawn as the camera sees them, leaning up the
 * screen, and lit from the upper left like the sprites.
 */
public final class GroundTiles {

    /** World units a tile covers, and its side in texels. */
    public static final float SPAN = 20f;
    private static final int SIZE = 2048;
    private static final float PER = SIZE / SPAN;

    /** Up the screen, and right on it, along the ground: see bake.View. */
    private static final float UP_X = -0.70711f, UP_Z = -0.70711f, RIGHT_X = 0.70711f, RIGHT_Z = -0.70711f;

    private static FutureTask<ByteBuffer[]> work;

    private GroundTiles() {
    }

    /** Starts drawing them in the background, once; every region has the same. */
    public static synchronized void prepare() {
        if (work == null) {
            work = new FutureTask<>(GroundTiles::draw);
            Thread t = new Thread(work, "ground-tiles");
            t.setDaemon(true);
            t.setPriority(Thread.NORM_PRIORITY - 1);
            t.start();
        }
    }

    /**
     * The four textures: grass, earth, sand, rock; cobbles, litter, the hue of
     * leaves, flowers; tussocks, clover, scree, mud; and of water the slope
     * of its ripples both ways, foam and weed.
     */
    static Texture2D[] textures() {
        prepare();
        ByteBuffer[] made;
        try {
            made = work.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        } catch (ExecutionException e) {
            throw new IllegalStateException(e.getCause());
        }
        Texture2D[] out = new Texture2D[made.length];
        for (int i = 0; i < made.length; i++) {
            out[i] = new Texture2D(new Image(Image.Format.RGBA8, SIZE, SIZE, made[i].duplicate(), ColorSpace.Linear));
            out[i].setMinFilter(Texture.MinFilter.Trilinear);
            out[i].setMagFilter(Texture.MagFilter.Bilinear);
            out[i].setAnisotropicFilter(8);
            out[i].setWrap(Texture.WrapMode.Repeat);
        }
        return out;
    }

    /** All sixteen channels, four buffers of four. */
    static ByteBuffer[] draw() {
        java.util.List<Callable<float[]>> jobs = java.util.Arrays.asList(
                GroundTiles::grass, GroundTiles::earth, GroundTiles::sand, GroundTiles::rock,
                GroundTiles::cobbles, () -> litter(false), () -> litter(true), GroundTiles::flowers,
                GroundTiles::tussocks, GroundTiles::clover, GroundTiles::scree, GroundTiles::mud,
                () -> ripples(true), () -> ripples(false), GroundTiles::foam, GroundTiles::weeds);
        byte[][] done = new byte[jobs.size()][];
        java.util.concurrent.atomic.AtomicInteger next = new java.util.concurrent.atomic.AtomicInteger();
        Callable<Void> hand = () -> {
            for (int i = next.getAndIncrement(); i < done.length; i = next.getAndIncrement()) {
                done[i] = bytes(jobs.get(i).call(), i == 7 || i >= 12);
            }
            return null;
        };
        // A few at a time: at the first launch the sprites are being drawn as well, and need the memory.
        int hands = Math.max(1, Math.min(3, Runtime.getRuntime().availableProcessors() / 2));
        java.util.List<FutureTask<Void>> others = new java.util.ArrayList<>();
        for (int k = 0; k < hands; k++) {
            FutureTask<Void> other = new FutureTask<>(hand);
            others.add(other);
            Thread more = new Thread(other, "ground-tiles-" + (k + 2));
            more.setDaemon(true);
            more.start();
        }
        try {
            hand.call();
            for (FutureTask<Void> other : others) {
                other.get();
            }
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        ByteBuffer[] out = new ByteBuffer[jobs.size() / 4];
        byte[] four = new byte[SIZE * SIZE * 4];
        for (int t = 0; t < out.length; t++) {
            for (int c = 0; c < 4; c++) {
                byte[] from = done[t * 4 + c];
                for (int i = 0; i < from.length; i++) {
                    four[i * 4 + c] = from[i];
                }
            }
            out[t] = BufferUtils.createByteBuffer(four);
        }
        return out;
    }

    /** To bytes, with the middle of it brought to middle grey unless it is a mask. */
    private static byte[] bytes(float[] v, boolean mask) {
        double sum = 0;
        for (float f : v) {
            sum += f;
        }
        float shift = mask ? 0f : 0.5f - (float) (sum / v.length);
        byte[] out = new byte[v.length];
        for (int i = 0; i < v.length; i++) {
            out[i] = (byte) Math.round(255f * Math.max(0f, Math.min(1f, v[i] + shift)));
        }
        return out;
    }

    // -------------------------------------------------------------- the kinds

    /** Turf: blades in tufts, dark at the root and light at the tip, broader leaves of weeds among them. */
    private static float[] grass() {
        float[] t = ground(0.30f, 0.10f, 5);
        int n = 74000;
        for (int turn = 0; turn < n + n / 10; turn++) {
            // From the top of the screen down, so that what is nearer lies over what is behind;
            // past the end of the lap the first rows once more, ever fewer, or their edge would show.
            int k = turn % n;
            if (turn >= n && hash(k, 9) < (turn - n) * 10f / n) {
                continue;
            }
            float[] p = place(k, n, 11);
            float x = p[0], z = p[1];
            float thick = periodic(x, z, 10, 3), tall = 0.13f + 0.17f * hash(k, 1) * (0.5f + thick);
            float lean = (hash(k, 2) - 0.5f) * 1.3f, tone = 0.86f + 0.26f * hash(k, 3) + 0.20f * (periodic(x, z, 24, 7) - 0.5f);
            if (hash(k, 4) < 0.045f) {
                weed(t, x, z, k, tone);
                continue;
            }
            blade(t, x, z, tall, lean, 0.013f + 0.007f * hash(k, 5), 0.24f * tone, 0.80f * tone);
        }
        return t;
    }

    /** Trodden earth: clods, small stones each with its light and its shadow, cracks where it has dried. */
    private static float[] earth() {
        float[] t = ground(0.50f, 0.16f, 9);
        cracks(t, 34, 0.030f, 0.20f, 21);
        for (int k = 0; k < 9000; k++) {
            stone(t, hash(k, 31) * SPAN, hash(k, 32) * SPAN, 0.012f + 0.020f * hash(k, 33), 0.42f + 0.22f * hash(k, 34), 0.18f, k);
        }
        for (int k = 0; k < 1500; k++) {
            float big = hash(k, 35);
            stone(t, hash(k, 36) * SPAN, hash(k, 37) * SPAN, 0.030f + 0.055f * big * big, 0.52f + 0.24f * hash(k, 38), 0.26f, k + 9000);
        }
        // Straws, and a blade here and there that has held on.
        for (int k = 0; k < 2200; k++) {
            float x = hash(k, 39) * SPAN, z = hash(k, 40) * SPAN, a = hash(k, 41) * 6.283f, len = 0.04f + 0.10f * hash(k, 42);
            stroke(t, x, z, x + len * (float) Math.cos(a), z + len * (float) Math.sin(a), 0.008f, 0.004f, 0.74f, 0.66f, 0.8f);
        }
        return t;
    }

    /** Sand in ripples, grain by grain; shells, bits of weed and pebbles left by the water. */
    private static float[] sand() {
        float[] t = new float[SIZE * SIZE];
        for (int j = 0; j < SIZE; j++) {
            for (int i = 0; i < SIZE; i++) {
                float x = i / PER, z = j / PER;
                // Whole waves across the tile either way, bent by a noise that repeats with it.
                double bend = 5.0 * periodic(x, z, 5, 45) + 1.6 * periodic(x, z, 16, 46);
                double wave = (x * 24 + z * 10) / SPAN + bend, f = wave - Math.floor(wave);
                float crest = (float) (f < 0.72 ? f / 0.72 : (1 - f) / 0.28);
                float calm = smooth(0.35f, 0.60f, periodic(x, z, 6, 47));
                t[j * SIZE + i] = 0.5f + (crest - 0.5f) * 0.24f * calm + (hash(i, j) - 0.5f) * 0.16f + (periodic(x, z, 90, 48) - 0.5f) * 0.10f;
            }
        }
        for (int k = 0; k < 1700; k++) {
            float s = hash(k, 51);
            stone(t, hash(k, 52) * SPAN, hash(k, 53) * SPAN, 0.014f + 0.036f * s * s, hash(k, 54) < 0.4f ? 0.80f : 0.34f + 0.20f * hash(k, 55), 0.20f, k + 20000);
        }
        for (int k = 0; k < 220; k++) {
            shell(t, hash(k, 56) * SPAN, hash(k, 57) * SPAN, 0.035f + 0.030f * hash(k, 58), hash(k, 59) * 6.283f);
        }
        return t;
    }

    /** Bare rock: slabs split along joints, the light on their upper left edges, pits and lichen on them. */
    private static float[] rock() {
        float[] t = cells(17, 61, 0.055f, 0.30f, 0.42f, 0.20f);
        float[] fine = cells(46, 62, 0.022f, 0.12f, 0.14f, 0.10f);
        for (int j = 0; j < SIZE; j++) {
            for (int i = 0; i < SIZE; i++) {
                float x = i / PER, z = j / PER;
                int o = j * SIZE + i;
                float broken = smooth(0.45f, 0.62f, periodic(x, z, 9, 63));
                t[o] += (fine[o] - 0.5f) * broken + (periodic(x, z, 70, 64) - 0.5f) * 0.14f + (periodic(x, z, 180, 65) - 0.5f) * 0.12f;
                float lichen = periodic(x, z, 40, 66);
                t[o] += 0.12f * smooth(0.70f, 0.76f, lichen);
            }
        }
        return t;
    }

    /** Cobbles set in rows that wander: each domed, worn, of its own tone, sand and moss in the joints. */
    private static float[] cobbles() {
        float[] t = cells(56, 71, 0.050f, 0.34f, 0.44f, 0.26f);
        for (int j = 0; j < SIZE; j++) {
            for (int i = 0; i < SIZE; i++) {
                t[j * SIZE + i] += (periodic(i / PER, j / PER, 150, 72) - 0.5f) * 0.12f;
            }
        }
        return t;
    }

    /** The floor of a wood: leaf over leaf, twigs, a cone, moss between; or the hue of each leaf, in the same places. */
    private static float[] litter(boolean hue) {
        float[] t = hue ? new float[SIZE * SIZE] : ground(0.34f, 0.16f, 81);
        if (hue) {
            java.util.Arrays.fill(t, 0.42f);
        }
        int n = 15000;
        for (int k = 0; k < n; k++) {
            float x = hash(k, 82) * SPAN, z = hash(k, 83) * SPAN, a = hash(k, 84) * 6.283f;
            if (periodic(x, z, 12, 85) < 0.36f + 0.2f * hash(k, 86)) {
                continue;
            }
            fallen(t, x, z, a, 0.045f + 0.045f * hash(k, 87), 0.52f + 0.34f * hash(k, 88), hue ? hash(k, 89) : -1f);
        }
        for (int k = 0; k < 900; k++) {
            float x = hash(k, 91) * SPAN, z = hash(k, 92) * SPAN, a = hash(k, 93) * 6.283f, len = 0.10f + 0.35f * hash(k, 94);
            float dx = (float) Math.cos(a) * len, dz = (float) Math.sin(a) * len;
            if (hue) {
                stroke(t, x, z, x + dx, z + dz, 0.014f, 0.006f, 0.5f, 0.5f, 1f);
                continue;
            }
            stroke(t, x + 0.02f, z + 0.005f, x + dx + 0.02f, z + dz + 0.005f, 0.016f, 0.008f, 0.12f, 0.12f, 0.7f);
            stroke(t, x, z, x + dx, z + dz, 0.014f, 0.006f, 0.62f, 0.50f, 1f);
            stroke(t, x + dx * 0.5f, z + dz * 0.5f, x + dx * 0.75f - dz * 0.3f, z + dz * 0.75f + dx * 0.3f, 0.009f, 0.004f, 0.58f, 0.50f, 1f);
        }
        if (!hue) {
            for (int k = 0; k < 9000; k++) {
                float[] p = place(k, 9000, 95);
                if (periodic(p[0], p[1], 12, 85) < 0.46f) {
                    blade(t, p[0], p[1], 0.07f + 0.10f * hash(k, 96), (hash(k, 97) - 0.5f) * 1.4f, 0.012f, 0.24f, 0.72f);
                }
            }
        }
        return t;
    }

    /** Heads of flowers over the grass, nought where there is none; the middle of each a little less than its petals. */
    private static float[] flowers() {
        float[] t = new float[SIZE * SIZE];
        for (int k = 0; k < 2600; k++) {
            float x = hash(k, 101) * SPAN, z = hash(k, 102) * SPAN;
            if (periodic(x, z, 14, 103) < 0.50f) {
                continue;
            }
            float rad = 0.022f + 0.016f * hash(k, 104), turn = hash(k, 105) * 6.283f;
            int petals = 5 + (k % 3);
            for (int q = 0; q < petals; q++) {
                float a = turn + q * 6.283f / petals;
                // Seen aslant, a round head is wider than it is high on the screen.
                dab(t, x + rad * (float) Math.cos(a), z + rad * (float) Math.sin(a), rad * 0.52f, 0.86f + 0.14f * hash(k, 106 + q), 1f);
            }
            dab(t, x, z, rad * 0.40f, 0.55f, 1f);
        }
        return t;
    }

    /** Rank grass in tussocks, each a sheaf of long blades falling outwards, its shadow at its foot; short grass between. */
    private static float[] tussocks() {
        float[] t = ground(0.26f, 0.12f, 121);
        int low = 30000;
        for (int k = 0; k < low; k++) {
            float[] p = place(k, low, 122);
            blade(t, p[0], p[1], 0.08f + 0.10f * hash(k, 123), (hash(k, 124) - 0.5f) * 1.5f, 0.012f, 0.22f, 0.60f + 0.16f * hash(k, 125));
        }
        int n = 1500;
        for (int turn = 0; turn < n + n / 12; turn++) {
            int k = turn % n;
            float[] p = place(k, n, 126);
            float big = 0.55f + 0.45f * hash(k, 128), wide = 0.085f * big;
            stroke(t, p[0] + 0.05f * RIGHT_X, p[1] + 0.05f * RIGHT_Z, p[0] + 0.20f * big * RIGHT_X - 0.02f * UP_X, p[1] + 0.20f * big * RIGHT_Z - 0.02f * UP_Z,
                    wide * 1.1f, wide * 0.6f, 0.10f, 0.14f, 0.62f);
            int blades = 34 + (int) (34 * big);
            for (int b = 0; b < blades; b++) {
                int s = k * 131 + b;
                // From the back of the sheaf to the front of it.
                float side = (hash(s, 129) - 0.5f) * 2f, back = 0.5f - b / (float) blades;
                float x = p[0] + side * wide * RIGHT_X + back * wide * UP_X, z = p[1] + side * wide * RIGHT_Z + back * wide * UP_Z;
                float tall = big * (0.22f + 0.22f * hash(s, 130)) * (1f - 0.35f * Math.max(0f, -back));
                float dead = hash(s, 131) < 0.16f ? 0.16f : 0f;
                blade(t, x, z, tall, side * 0.85f + (hash(s, 132) - 0.5f) * 0.7f, 0.011f + 0.006f * hash(s, 133), 0.12f + dead, 0.74f + dead + 0.20f * hash(s, 134));
            }
        }
        return t;
    }

    /** A sward of clover: three leaves to a stalk, a pale mark across each; round heads here and there. */
    private static float[] clover() {
        float[] t = ground(0.20f, 0.10f, 141);
        int n = 21000;
        for (int turn = 0; turn < n + n / 40; turn++) {
            int k = turn % n;
            float[] p = place(k, n, 142);
            float x = p[0], z = p[1], size = 0.018f + 0.016f * hash(k, 144), a = hash(k, 145) * 6.283f, tone = 0.46f + 0.34f * hash(k, 146);
            dab(t, x + size * 0.8f, z + size * 0.3f, size * 1.5f, 0.12f, 0.45f);
            for (int q = 0; q < 3; q++) {
                float c = (float) Math.cos(a + q * 2.094f), s = (float) Math.sin(a + q * 2.094f);
                float lit = 1f + 0.20f * (-(c * RIGHT_X + s * RIGHT_Z) * 0.7f + (c * UP_X + s * UP_Z) * 0.7f);
                stroke(t, x + c * size * 0.55f, z + s * size * 0.55f, x + c * size * 1.15f, z + s * size * 1.15f, size * 0.42f, size * 0.62f, tone * lit * 0.86f, tone * lit, 1f);
                stroke(t, x + c * size * 1.0f - s * size * 0.4f, z + s * size * 1.0f + c * size * 0.4f, x + c * size * 1.0f + s * size * 0.4f, z + s * size * 1.0f - c * size * 0.4f,
                        0.003f, 0.003f, tone * lit + 0.18f, tone * lit + 0.18f, 0.8f);
            }
            if (hash(k, 147) < 0.030f) {
                float rad = 0.024f + 0.010f * hash(k, 148);
                dab(t, x + 0.018f, z + 0.008f, rad, 0.14f, 0.5f);
                dab(t, x, z, rad, 0.84f, 1f);
                dab(t, x + UP_X * rad * 0.35f - RIGHT_X * rad * 0.2f, z + UP_Z * rad * 0.35f - RIGHT_Z * rad * 0.2f, rad * 0.55f, 1f, 0.9f);
            }
        }
        return t;
    }

    /** What has come down from the crags: chips, stones over them, and blocks a man could sit on. */
    private static float[] scree() {
        float[] t = ground(0.40f, 0.20f, 151);
        for (int k = 0; k < 15000; k++) {
            stone(t, hash(k, 152) * SPAN, hash(k, 153) * SPAN, 0.014f + 0.030f * hash(k, 154), 0.40f + 0.26f * hash(k, 155), 0.22f, k + 40000);
        }
        for (int k = 0; k < 4200; k++) {
            stone(t, hash(k, 156) * SPAN, hash(k, 157) * SPAN, 0.045f + 0.055f * hash(k, 158), 0.44f + 0.26f * hash(k, 159), 0.27f, k + 60000);
        }
        for (int k = 0; k < 420; k++) {
            float big = hash(k, 160), x = hash(k, 161) * SPAN, z = hash(k, 162) * SPAN, rad = 0.12f + 0.15f * big * big;
            stone(t, x, z, rad, 0.52f + 0.20f * hash(k, 163), 0.32f, k + 70000);
            // Split: a dark line over it, and lichen.
            float a = hash(k, 164) * 3.14f, c = (float) Math.cos(a) * rad * 0.7f, s = (float) Math.sin(a) * rad * 0.7f;
            stroke(t, x - c, z - s, x + c * 0.2f, z + s * 0.4f, 0.004f, 0.008f, 0.26f, 0.26f, 0.8f);
            stroke(t, x + c * 0.2f, z + s * 0.4f, x + c, z + s * 0.8f, 0.008f, 0.003f, 0.26f, 0.26f, 0.8f);
            for (int q = 0; q < 4; q++) {
                dab(t, x + (hash(k * 5 + q, 165) - 0.5f) * rad, z + (hash(k * 5 + q, 166) - 0.5f) * rad, 0.010f + 0.020f * hash(k * 5 + q, 167), 0.82f, 0.45f);
            }
        }
        return t;
    }

    /** Mud: smooth, printed by hooves and boots, drying to plates in places; a stone or a sprout in it. */
    private static float[] mud() {
        float[] t = ground(0.52f, 0.13f, 171);
        cracks(t, 40, 0.034f, 0.34f, 172);
        for (int k = 0; k < 2600; k++) {
            // A print: pressed in, so that its light is on the far side, a rim squeezed up round it.
            float x = hash(k, 175) * SPAN, z = hash(k, 176) * SPAN, a = hash(k, 177) * 6.283f, c = (float) Math.cos(a), s = (float) Math.sin(a);
            if (periodic(x, z, 7, 178) < 0.45f) {
                continue;
            }
            boolean hoof = hash(k, 179) < 0.6f;
            float len = hoof ? 0.030f : 0.055f, wide = hoof ? 0.017f : 0.026f;
            for (int q = hoof ? -1 : 0; q < 2; q += 2) {
                float ox = x - s * wide * 1.25f * q, oz = z + c * wide * 1.25f * q;
                stroke(t, ox + 0.012f, oz + 0.004f, ox + c * len + 0.012f, oz + s * len + 0.004f, wide * 1.25f, wide * 1.1f, 0.68f, 0.68f, 0.7f);
                stroke(t, ox, oz, ox + c * len, oz + s * len, wide, wide * 0.8f, 0.24f, 0.32f, 0.9f);
            }
        }
        for (int k = 0; k < 1300; k++) {
            float s = hash(k, 180);
            stone(t, hash(k, 181) * SPAN, hash(k, 182) * SPAN, 0.014f + 0.030f * s * s, 0.50f + 0.24f * hash(k, 183), 0.24f, k + 80000);
        }
        for (int k = 0; k < 2600; k++) {
            float[] p = place(k, 2600, 184);
            if (periodic(p[0], p[1], 9, 186) > 0.55f) {
                blade(t, p[0], p[1], 0.07f + 0.12f * hash(k, 187), (hash(k, 188) - 0.5f) * 1.3f, 0.011f, 0.24f, 0.74f);
            }
        }
        return t;
    }

    /**
     * Small waves on open water, the slope of them along x or along z, level
     * at middle grey. Many trains of waves that each go a whole number of
     * times into the tile, sharpened at the crest as wind does.
     */
    private static float[] ripples(boolean alongX) {
        int trains = 26;
        int[] wx = new int[trains], wz = new int[trains];
        float[] tall = new float[trains], at = new float[trains];
        for (int k = 0; k < trains; k++) {
            double many = 9 * Math.pow(1.105, k), way = 0.9 + 2.3 * (hash(k, 191) - 0.5);
            wx[k] = (int) Math.round(many * Math.cos(way));
            wz[k] = (int) Math.round(many * Math.sin(way));
            tall[k] = (float) (1.0 / Math.pow(Math.max(1.0, Math.hypot(wx[k], wz[k])), 0.72));
            at[k] = hash(k, 192) * 6.283f;
        }
        float[] t = new float[SIZE * SIZE];
        float turn = 6.2831853f / SIZE;
        // Each train is a product of waves along the sides, so a row of it needs two sines and a table.
        float[] table = new float[SIZE];
        for (int i = 0; i < SIZE; i++) {
            table[i] = (float) Math.sin(i * turn);
        }
        double sum = 0;
        for (int j = 0; j < SIZE; j++) {
            for (int i = 0; i < SIZE; i++) {
                float slope = 0f;
                // Bent by a slow noise, or the trains would show as straight lines.
                int bend = (int) (SIZE * 0.05f * periodic(i / PER, j / PER, 6, 193));
                for (int k = 0; k < trains; k++) {
                    int phase = (int) (at[k] / turn) + wx[k] * i + wz[k] * j + bend * 4;
                    float s = table[phase & SIZE - 1], c = table[phase + SIZE / 4 & SIZE - 1];
                    // The crest is narrower than the trough.
                    float steep = (float) c * (0.70f + 0.30f * s);
                    slope += steep * tall[k] * (alongX ? wx[k] : wz[k]);
                }
                t[j * SIZE + i] = slope;
                sum += slope * slope;
            }
        }
        float one = 0.19f / (float) Math.sqrt(sum / t.length);
        for (int i = 0; i < t.length; i++) {
            t[i] = 0.5f + t[i] * one;
        }
        return t;
    }

    /** Foam: a lace of bubbles, great and small. The share of it above a value is one less that value. */
    private static float[] foam() {
        float[] wide = middles(38, 201), fine = middles(120, 202), t = new float[SIZE * SIZE];
        java.util.stream.IntStream.range(0, SIZE).parallel().forEach(j -> {
            for (int i = 0; i < SIZE; i++) {
                float x = i / PER, z = j / PER;
                float bx = x + 0.30f * (periodic(x, z, 30, 203) - 0.5f), bz = z + 0.30f * (periodic(x, z, 30, 204) - 0.5f);
                float a = near(bx, bz, 38, wide, 201)[0], b = near(bx, bz, 120, fine, 202)[0];
                t[j * SIZE + i] = 1.0f * (float) Math.exp(-a * 15f) + 0.55f * (float) Math.exp(-b * 40f) + 0.55f * periodic(x, z, 22, 205);
            }
        });
        // To even shares.
        int steps = 4096;
        int[] count = new int[steps + 1];
        for (float v : t) {
            count[Math.min(steps - 1, (int) (v / 2.2f * steps)) + 1]++;
        }
        for (int k = 1; k <= steps; k++) {
            count[k] += count[k - 1];
        }
        for (int i = 0; i < t.length; i++) {
            t[i] = count[Math.min(steps - 1, (int) (t[i] / 2.2f * steps))] / (float) t.length;
        }
        return t;
    }

    /** Weed on the bottom, long ribbons lying with the stream; nought where there is none. */
    private static float[] weeds() {
        float[] t = new float[SIZE * SIZE];
        int n = 2400;
        for (int k = 0; k < n; k++) {
            float[] p = place(k, n, 211);
            if (periodic(p[0], p[1], 9, 213) < 0.42f) {
                continue;
            }
            for (int b = 0; b < 9; b++) {
                int s = k * 17 + b;
                blade(t, p[0] + (hash(s, 214) - 0.5f) * 0.10f, p[1] + (hash(s, 215) - 0.5f) * 0.10f, 0.18f + 0.26f * hash(s, 216), (hash(s, 217) - 0.5f) * 1.6f,
                        0.014f + 0.010f * hash(s, 218), 0.35f, 0.70f + 0.30f * hash(s, 219));
            }
        }
        return t;
    }

    // ------------------------------------------------------------- the pieces

    /** The place of the k-th of n things, spread evenly and in order down the screen. */
    private static float[] place(int k, int n, int salt) {
        // Rows run across the screen: x + z grows towards the viewer. One lap of the tile is two spans of it.
        float down = (k + hash(k, salt)) / n * SPAN, across = hash(k, salt + 1) * SPAN;
        return new float[]{wrap(down + across), wrap(down - across)};
    }

    private static void blade(float[] t, float x, float z, float tall, float lean, float wide, float root, float tip) {
        float px = x, pz = z;
        int steps = 4;
        for (int i = 1; i <= steps; i++) {
            float q = i / (float) steps, side = lean * tall * q * q, up = tall * (q - 0.18f * Math.abs(lean) * q * q);
            float nx = x + UP_X * up + RIGHT_X * side, nz = z + UP_Z * up + RIGHT_Z * side;
            float w0 = wide * (1.1f - 0.8f * (q - 0.25f)), w1 = wide * (1.1f - 0.8f * q);
            // Leaning to the right it turns its face from the light.
            float turn = 1f - 0.12f * Math.max(-1f, Math.min(1f, lean * q * 1.4f));
            stroke(t, px, pz, nx, nz, w0, w1, (root + (tip - root) * (q - 0.25f)) * turn, (root + (tip - root) * q) * turn, 1f);
            px = nx;
            pz = nz;
        }
    }

    /** A weed: a round of broad leaves, a rib down each. */
    private static void weed(float[] t, float x, float z, int k, float tone) {
        int n = 5 + (int) (hash(k, 6) * 4);
        float rad = 0.050f + 0.055f * hash(k, 7);
        for (int i = 0; i < n; i++) {
            float a = (i + hash(k, 8)) * 6.283f / n, c = (float) Math.cos(a) * rad, s = (float) Math.sin(a) * rad;
            stroke(t, x + 0.014f, z + 0.010f, x + c + 0.014f, z + s + 0.010f, 0.020f, 0.014f, 0.14f, 0.14f, 0.55f);
            float lit = 1f + 0.16f * (-c * RIGHT_X - s * RIGHT_Z + (c * UP_X + s * UP_Z) * 0.5f) / rad;
            stroke(t, x + c * 0.15f, z + s * 0.15f, x + c, z + s, 0.010f, 0.021f, 0.44f * tone * lit, 0.66f * tone * lit, 1f);
            stroke(t, x + c * 0.2f, z + s * 0.2f, x + c * 1.05f, z + s * 1.05f, 0.004f, 0.002f, 0.80f * tone, 0.80f * tone, 0.9f);
        }
    }

    /** A leaf lying on the ground: pointed, ribbed, its shadow under it. Given a hue it leaves only that. */
    private static void fallen(float[] t, float x, float z, float a, float len, float tone, float hue) {
        float c = (float) Math.cos(a), s = (float) Math.sin(a);
        for (int pass = hue >= 0f ? 1 : 0; pass < 2; pass++) {
            float ox = pass == 0 ? 0.016f : 0f, oz = pass == 0 ? 0.006f : 0f;
            int r = (int) Math.ceil(len * PER) + 1, ci = Math.round((x + ox) * PER), cj = Math.round((z + oz) * PER);
            for (int j = -r; j <= r; j++) {
                for (int i = -r; i <= r; i++) {
                    float u = (i * c + j * s) / PER / len, v = (-i * s + j * c) / PER / len;
                    if (u < -1f || u > 1f) {
                        continue;
                    }
                    float half = 0.46f * (1f - u * u) * (1f - 0.25f * u);
                    if (Math.abs(v) > half) {
                        continue;
                    }
                    int o = at(ci + i, cj + j);
                    if (hue >= 0f) {
                        t[o] = hue;
                    } else if (pass == 0) {
                        t[o] *= 0.62f;
                    } else {
                        boolean rib = Math.abs(v) < 0.045f || Math.abs((Math.abs(v) * 1.1f - u * 0.5f + 4f) % 0.34f) < 0.05f;
                        // Curled: one half is turned to the light.
                        float lit = (v * (c * UP_X + s * UP_Z) > 0f ? 1.10f : 0.90f) * (rib ? 0.80f : 1f) * (0.94f + 0.10f * u);
                        t[o] = tone * lit;
                    }
                }
            }
        }
    }

    /** A pebble: its own outline, light on the upper left, dark below, a shadow to the right of it. */
    private static void stone(float[] t, float x, float z, float rad, float tone, float relief, int salt) {
        int r = (int) Math.ceil(rad * 1.9f * PER) + 1, ci = Math.round(x * PER), cj = Math.round(z * PER);
        float squash = 0.70f + 0.30f * hash(salt, 111), turn = hash(salt, 112) * 3.14f, c = (float) Math.cos(turn), s = (float) Math.sin(turn);
        for (int j = -r; j <= r; j++) {
            for (int i = -r; i <= r; i++) {
                float px = i / PER / rad, pz = j / PER / rad;
                float d = rim(px, pz, c, s, squash, salt), shade = rim(px - 0.55f * RIGHT_X - 0.10f, pz - 0.55f * RIGHT_Z - 0.10f, c, s, squash, salt);
                int o = at(ci + i, cj + j);
                if (d < 1f) {
                    // The slope of its dome against the light.
                    float right = px * RIGHT_X + pz * RIGHT_Z, up = px * UP_X + pz * UP_Z;
                    float lit = (-right * 0.75f + up * 0.65f) * d;
                    float edge = smooth(1f, 0.80f, d);
                    float v = tone + relief * lit + 0.05f * (hash(salt * 31 + i, j) - 0.5f);
                    t[o] += (v - t[o]) * Math.min(1f, edge + 0.35f);
                } else if (shade < 1f) {
                    t[o] *= 1f - 0.34f * smooth(1f, 0.6f, shade);
                }
            }
        }
    }

    private static float rim(float px, float pz, float c, float s, float squash, int salt) {
        float u = px * c + pz * s, v = (-px * s + pz * c) / squash;
        double a = Math.atan2(v, u);
        return (float) (Math.sqrt(u * u + v * v) / (0.92 + 0.08 * Math.sin(a * 3 + salt) + 0.05 * Math.sin(a * 5 + salt * 1.7)));
    }

    /** Half a cockle, its ribs spread like a fan. */
    private static void shell(float[] t, float x, float z, float rad, float turn) {
        int r = (int) Math.ceil(rad * 1.4f * PER), ci = Math.round(x * PER), cj = Math.round(z * PER);
        float c = (float) Math.cos(turn), s = (float) Math.sin(turn);
        for (int j = -r; j <= r; j++) {
            for (int i = -r; i <= r; i++) {
                float px = i / PER / rad, pz = j / PER / rad, u = px * c + pz * s, v = -px * s + pz * c;
                float d = (float) Math.sqrt(u * u + v * v), a = (float) Math.atan2(v, u + 0.6f);
                int o = at(ci + i, cj + j);
                if (d < 1f && u > -0.75f) {
                    t[o] = 0.80f + 0.12f * (float) Math.sin(a * 17f) - 0.16f * smooth(0.75f, 1f, d);
                } else if (d < 1.3f) {
                    t[o] *= 0.88f;
                }
            }
        }
    }

    /** Dry cracks along the edges of irregular cells, wide ones and hair-thin ones, broken off here and there. */
    private static void cracks(float[] t, int across, float wide, float dark, int salt) {
        float[] at = middles(across, salt);
        for (int j = 0; j < SIZE; j++) {
            for (int i = 0; i < SIZE; i++) {
                float x = i / PER, z = j / PER;
                float there = smooth(0.52f, 0.66f, periodic(x, z, 8, salt + 1));
                if (there > 0f) {
                    float edge = near(x + 0.10f * periodic(x, z, 60, salt + 2), z, across, at, salt)[0];
                    t[j * SIZE + i] -= dark * there * (1f - smooth(0f, wide, edge));
                }
            }
        }
    }

    /**
     * Stones fitted together: {@code across} of them on a side, a joint of
     * {@code joint} units between, rounded off and lit from the upper left.
     */
    private static float[] cells(int across, int salt, float joint, float dark, float relief, float tones) {
        float[] t = new float[SIZE * SIZE];
        float cell = SPAN / across;
        float[] at = middles(across, salt);
        java.util.stream.IntStream.range(0, SIZE).parallel().forEach(j -> {
            for (int i = 0; i < SIZE; i++) {
                float x = i / PER, z = j / PER;
                float wob = 0.12f * cell;
                float[] q = near(x + wob * (periodic(x, z, across * 3, salt + 3) - 0.5f), z + wob * (periodic(x, z, across * 3, salt + 4) - 0.5f), across, at, salt);
                float round = smooth(joint * 0.4f, joint * 2.2f, q[0]), in = smooth(joint * 0.3f, joint * 0.8f, q[0]);
                // Which side of the stone this is, towards the light or from it.
                float right = (q[1] * RIGHT_X + q[2] * RIGHT_Z) / cell, up = (q[1] * UP_X + q[2] * UP_Z) / cell;
                float lit = (-right * 0.75f + up * 0.65f) * (1.25f - 0.75f * round);
                float v = 0.55f + tones * (q[3] - 0.5f) + relief * lit;
                t[j * SIZE + i] = v * in + (0.55f - dark) * (1f - in);
            }
        });
        return t;
    }

    /** To the nearest joint of irregular cells; from the middle of this one, in x and z; and a number of its own. */
    private static float[] near(float x, float z, int across, float[] at, int salt) {
        float cx = x / SPAN * across, cz = z / SPAN * across;
        int ix = (int) Math.floor(cx), iz = (int) Math.floor(cz);
        float best = 99f, bx = 0f, bz = 0f;
        int bi = 0, bj = 0;
        for (int j = -1; j <= 1; j++) {
            for (int i = -1; i <= 1; i++) {
                int o = (lap(iz + j, across) * across + lap(ix + i, across)) * 2;
                float px = ix + i + at[o], pz = iz + j + at[o + 1];
                float d = (px - cx) * (px - cx) + (pz - cz) * (pz - cz);
                if (d < best) {
                    best = d;
                    bx = px;
                    bz = pz;
                    bi = i;
                    bj = j;
                }
            }
        }
        // The true distance to the line half way to each neighbour, so that joints are of one width.
        float edge = 99f;
        for (int j = bj - 2; j <= bj + 2; j++) {
            for (int i = bi - 2; i <= bi + 2; i++) {
                if (i == bi && j == bj) {
                    continue;
                }
                int o = (lap(iz + j, across) * across + lap(ix + i, across)) * 2;
                float px = ix + i + at[o], pz = iz + j + at[o + 1];
                float dx = px - bx, dz = pz - bz, len = (float) Math.sqrt(dx * dx + dz * dz);
                edge = Math.min(edge, ((px + bx) * 0.5f - cx) * dx / len + ((pz + bz) * 0.5f - cz) * dz / len);
            }
        }
        float unit = SPAN / across;
        return new float[]{edge * unit, (cx - bx) * unit, (cz - bz) * unit,
            hash(Math.floorMod(ix + bi, across) * 7 + salt, Math.floorMod(iz + bj, across) * 13)};
    }

    /** Where in its square each stone of a pattern has its middle. */
    private static float[] middles(int across, int salt) {
        float[] at = new float[across * across * 2];
        for (int j = 0; j < across; j++) {
            for (int i = 0; i < across; i++) {
                at[(j * across + i) * 2] = 0.14f + 0.72f * hash(i + salt * 57, j);
                at[(j * across + i) * 2 + 1] = 0.14f + 0.72f * hash(i, j + salt * 91);
            }
        }
        return at;
    }

    private static int lap(int i, int n) {
        return i < 0 ? i + n : i >= n ? i - n : i;
    }

    /** A straight stroke, tapering and changing tone along it, soft by half a texel. */
    private static void stroke(float[] t, float x0, float z0, float x1, float z1, float w0, float w1, float v0, float v1, float much) {
        float ax = x0 * PER, az = z0 * PER, dx = (x1 - x0) * PER, dz = (z1 - z0) * PER, len2 = Math.max(1e-4f, dx * dx + dz * dz);
        float r0 = w0 * PER, r1 = w1 * PER, r = Math.max(r0, r1) + 1f;
        int i0 = (int) Math.floor(Math.min(ax, ax + dx) - r), i1 = (int) Math.ceil(Math.max(ax, ax + dx) + r);
        int j0 = (int) Math.floor(Math.min(az, az + dz) - r), j1 = (int) Math.ceil(Math.max(az, az + dz) + r);
        for (int j = j0; j <= j1; j++) {
            for (int i = i0; i <= i1; i++) {
                float q = Math.max(0f, Math.min(1f, ((i - ax) * dx + (j - az) * dz) / len2));
                float ex = i - ax - dx * q, ez = j - az - dz * q;
                float cover = (r0 + (r1 - r0) * q) + 0.5f - (float) Math.sqrt(ex * ex + ez * ez);
                if (cover > 0f) {
                    int o = at(i, j);
                    t[o] += (v0 + (v1 - v0) * q - t[o]) * Math.min(1f, cover) * much;
                }
            }
        }
    }

    private static void dab(float[] t, float x, float z, float rad, float v, float much) {
        stroke(t, x, z, x, z, rad, rad, v, v, much);
    }

    /** Uneven bare ground to draw on. */
    private static float[] ground(float middle, float much, int salt) {
        float[] t = new float[SIZE * SIZE];
        for (int j = 0; j < SIZE; j++) {
            for (int i = 0; i < SIZE; i++) {
                float x = i / PER, z = j / PER;
                t[j * SIZE + i] = middle + much * (periodic(x, z, 20, salt) - 0.5f) + much * (periodic(x, z, 80, salt + 1) - 0.5f)
                        + much * (periodic(x, z, 250, salt + 2) - 0.5f);
            }
        }
        return t;
    }

    // ---------------------------------------------------------------- numbers

    private static int at(int i, int j) {
        return (j & SIZE - 1) * SIZE + (i & SIZE - 1);
    }

    private static float wrap(float v) {
        return v - SPAN * (float) Math.floor(v / SPAN);
    }

    private static float smooth(float e0, float e1, float v) {
        float q = Math.max(0f, Math.min(1f, (v - e0) / (e1 - e0)));
        return q * q * (3f - 2f * q);
    }

    private static float hash(int x, int y) {
        int h = x * 374761393 + y * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xFFFFFF) / (float) 0x1000000;
    }

    /** Smooth noise with {@code waves} cells across the tile, the same on opposite sides of it. */
    private static float periodic(float x, float z, int waves, int salt) {
        float cx = x / SPAN * waves, cz = z / SPAN * waves;
        int ix = (int) Math.floor(cx), iz = (int) Math.floor(cz);
        float fx = cx - ix, fz = cz - iz;
        fx = fx * fx * (3f - 2f * fx);
        fz = fz * fz * (3f - 2f * fz);
        int x0 = Math.floorMod(ix, waves), z0 = Math.floorMod(iz, waves), x1 = (x0 + 1) % waves, z1 = (z0 + 1) % waves, s = salt * 7919;
        float a = hash(x0 + s, z0), b = hash(x1 + s, z0), c = hash(x0 + s, z1), d = hash(x1 + s, z1);
        return a + (b - a) * fx + (c + (d - c) * fx - a - (b - a) * fx) * fz;
    }
}
