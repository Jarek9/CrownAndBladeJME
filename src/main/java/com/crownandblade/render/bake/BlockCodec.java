package com.crownandblade.render.bake;

import java.nio.ByteBuffer;
import java.util.stream.IntStream;

/**
 * Packs the sprite atlas into the block formats graphics cards read directly:
 * BC7 for colour and coverage, RGTC1 (BC4) for a mask.
 *
 * They take one byte a pixel and half a byte where the plain pages took four
 * and one. BC7 describes each square of 4x4 pixels as one or two short lines through
 * colour space and a position along them for every pixel. Four of its eight
 * modes are written here, those that suit sprites: 6 for smooth surfaces, 1
 * for two materials meeting, 7 for the edge of a figure against nothing, and
 * 5 where coverage and colour go separate ways. Each block takes whichever
 * comes out closest.
 *
 * The same class unpacks what it wrote, for cards that cannot.
 */
public final class BlockCodec {

    private BlockCodec() {
    }

    private static final int[] W2 = {0, 21, 43, 64};
    private static final int[] W3 = {0, 9, 18, 27, 37, 46, 55, 64};
    private static final int[] W4 = {0, 4, 9, 13, 17, 21, 26, 30, 34, 38, 43, 47, 51, 55, 60, 64};

    /** The format's 64 ways of cutting a block in two, two bits a pixel. */
    private static final int[] SPLITS = {
        0x50505050, 0x40404040, 0x54545454, 0x54505040, 0x50404000, 0x55545450, 0x55545040, 0x54504000,
        0x50400000, 0x55555450, 0x55544000, 0x54400000, 0x55555440, 0x55550000, 0x55555500, 0x55000000,
        0x55150100, 0x00004054, 0x15010000, 0x00405054, 0x00004050, 0x15050100, 0x05010000, 0x40505054,
        0x00404050, 0x05010100, 0x14141414, 0x05141450, 0x01155440, 0x00555500, 0x15014054, 0x05414150,
        0x44444444, 0x55005500, 0x11441144, 0x05055050, 0x05500550, 0x11114444, 0x41144114, 0x44111144,
        0x15055054, 0x01055040, 0x05041050, 0x05455150, 0x14414114, 0x50050550, 0x41411414, 0x00141400,
        0x00041504, 0x00105410, 0x10541000, 0x04150400, 0x50410514, 0x41051450, 0x05415014, 0x14054150,
        0x41050514, 0x41505014, 0x40011554, 0x54150140, 0x50505500, 0x00555050, 0x15151010, 0x54540404};
    /** The pixel of the second part whose index is written a bit short. */
    private static final int[] ANCHOR = {
        15, 15, 15, 15, 15, 15, 15, 15, 15, 15, 15, 15, 15, 15, 15, 15,
        15, 2, 8, 2, 2, 8, 8, 15, 2, 8, 2, 2, 8, 8, 2, 2,
        15, 15, 6, 8, 2, 8, 15, 15, 2, 8, 2, 2, 2, 15, 15, 6,
        6, 2, 6, 8, 15, 15, 2, 2, 15, 15, 15, 15, 15, 2, 2, 15};
    private static final int[] CUT = new int[64];

    static {
        for (int s = 0; s < 64; s++) {
            for (int i = 0; i < 16; i++) {
                CUT[s] |= (SPLITS[s] >>> (2 * i) & 1) << i;
            }
        }
    }

    // ------------------------------------------------------------ whole pages

    public static int levels(int w, int h) {
        return 32 - Integer.numberOfLeadingZeros(Math.max(w, h));
    }

    /** Bytes of each mip level, at a byte a pixel in whole blocks. */
    public static int[] levelSizes(int w, int h) {
        int[] out = new int[levels(w, h)];
        for (int i = 0; i < out.length; i++) {
            out[i] = (Math.max(1, w >> i) + 3) / 4 * ((Math.max(1, h >> i) + 3) / 4) * 16;
        }
        return out;
    }

    private static int total(int[] sizes) {
        int n = 0;
        for (int s : sizes) {
            n += s;
        }
        return n;
    }

    /** Packs a page of 0xAARRGGBB pixels with all its mip levels. Uses the common pool, or the one it runs in. */
    public static byte[] packColour(int[] argb, int w, int h) {
        return packColour(argb, w, h, () -> { });
    }

    /** @param row run after each row of blocks of the finest level, h / 4 times, on any thread */
    public static byte[] packColour(int[] argb, int w, int h, Runnable row) {
        int[] sizes = levelSizes(w, h);
        byte[] out = new byte[total(sizes)];
        int at = 0;
        int[] level = argb;
        for (int l = 0; l < sizes.length; l++) {
            int lw = Math.max(1, w >> l), lh = Math.max(1, h >> l), base = at;
            int across = (lw + 3) / 4;
            int[] src = level;
            IntStream.range(0, (lh + 3) / 4).parallel().forEach(by -> {
                Coder c = new Coder();
                for (int bx = 0; bx < across; bx++) {
                    for (int i = 0; i < 16; i++) {
                        int x = Math.min(lw - 1, bx * 4 + (i & 3)), y = Math.min(lh - 1, by * 4 + (i >> 2));
                        c.px[i] = src[y * lw + x];
                    }
                    c.encode(out, base + (by * across + bx) * 16);
                }
                if (src == argb) {
                    row.run();
                }
            });
            at += sizes[l];
            if (l + 1 < sizes.length) {
                level = half(level, lw, lh);
            }
        }
        return out;
    }

    /** Bytes of each mip level of a mask: half a byte a pixel. */
    public static int[] maskSizes(int w, int h) {
        int[] out = levelSizes(w, h);
        for (int i = 0; i < out.length; i++) {
            out[i] /= 2;
        }
        return out;
    }

    /** Packs a page of one byte a pixel with all its mip levels. */
    public static byte[] packMask(byte[] mask, int w, int h) {
        int[] sizes = maskSizes(w, h);
        byte[] out = new byte[total(sizes)];
        int at = 0;
        byte[] level = mask;
        for (int l = 0; l < sizes.length; l++) {
            int lw = Math.max(1, w >> l), lh = Math.max(1, h >> l), base = at;
            int across = (lw + 3) / 4;
            byte[] src = level;
            IntStream.range(0, (lh + 3) / 4).parallel().forEach(by -> {
                int[] v = new int[16];
                for (int bx = 0; bx < across; bx++) {
                    for (int i = 0; i < 16; i++) {
                        int x = Math.min(lw - 1, bx * 4 + (i & 3)), y = Math.min(lh - 1, by * 4 + (i >> 2));
                        v[i] = src[y * lw + x] & 255;
                    }
                    channel(v, out, base + (by * across + bx) * 8);
                }
            });
            at += sizes[l];
            if (l + 1 < sizes.length) {
                level = halfMask(level, lw, lh);
            }
        }
        return out;
    }

    /** The next mip level: each pixel the mean of four. */
    private static int[] half(int[] src, int w, int h) {
        int nw = Math.max(1, w / 2), nh = Math.max(1, h / 2);
        int[] out = new int[nw * nh];
        IntStream.range(0, nh).parallel().forEach(y -> {
            int y0 = Math.min(h - 1, y * 2) * w, y1 = Math.min(h - 1, y * 2 + 1) * w;
            for (int x = 0; x < nw; x++) {
                int x0 = Math.min(w - 1, x * 2), x1 = Math.min(w - 1, x * 2 + 1);
                int a = src[y0 + x0], b = src[y0 + x1], c = src[y1 + x0], d = src[y1 + x1];
                int v = 0;
                for (int s = 0; s < 32; s += 8) {
                    v |= ((a >>> s & 255) + (b >>> s & 255) + (c >>> s & 255) + (d >>> s & 255) + 2 >> 2) << s;
                }
                out[y * nw + x] = v;
            }
        });
        return out;
    }

    private static byte[] halfMask(byte[] src, int w, int h) {
        int nw = Math.max(1, w / 2), nh = Math.max(1, h / 2);
        byte[] out = new byte[nw * nh];
        IntStream.range(0, nh).parallel().forEach(y -> {
            int y0 = Math.min(h - 1, y * 2) * w, y1 = Math.min(h - 1, y * 2 + 1) * w;
            for (int x = 0; x < nw; x++) {
                int x0 = Math.min(w - 1, x * 2), x1 = Math.min(w - 1, x * 2 + 1);
                out[y * nw + x] = (byte) ((src[y0 + x0] & 255) + (src[y0 + x1] & 255)
                        + (src[y1 + x0] & 255) + (src[y1 + x1] & 255) + 2 >> 2);
            }
        });
        return out;
    }

    /** Unpacks the finest level of a colour page to rows of RGBA bytes. */
    public static void unpackColour(byte[] packed, int w, int h, ByteBuffer rgba) {
        int across = (w + 3) / 4;
        IntStream.range(0, (h + 3) / 4).parallel().forEach(by -> {
            int[] px = new int[16];
            for (int bx = 0; bx < across; bx++) {
                decode(packed, (by * across + bx) * 16, px);
                for (int i = 0; i < 16; i++) {
                    int x = bx * 4 + (i & 3), y = by * 4 + (i >> 2);
                    if (x < w && y < h) {
                        int o = (y * w + x) * 4, p = px[i];
                        rgba.put(o, (byte) (p >> 16)).put(o + 1, (byte) (p >> 8)).put(o + 2, (byte) p)
                                .put(o + 3, (byte) (p >>> 24));
                    }
                }
            }
        });
    }

    /** Unpacks the finest level of a page of one mask to rows of bytes. */
    public static void unpackMask(byte[] packed, int w, int h, ByteBuffer mask) {
        int across = (w + 3) / 4;
        IntStream.range(0, (h + 3) / 4).parallel().forEach(by -> {
            int[] v = new int[16];
            for (int bx = 0; bx < across; bx++) {
                unchannel(packed, (by * across + bx) * 8, v);
                for (int i = 0; i < 16; i++) {
                    int x = bx * 4 + (i & 3), y = by * 4 + (i >> 2);
                    if (x < w && y < h) {
                        mask.put(y * w + x, (byte) v[i]);
                    }
                }
            }
        });
    }

    // ------------------------------------------------------------- one mask

    /** The eight levels two end values stand for: six between them, or four and the extremes. */
    private static void ramp(int a, int b, int[] out) {
        out[0] = a;
        out[1] = b;
        if (a > b) {
            for (int i = 1; i < 7; i++) {
                out[i + 1] = ((7 - i) * a + i * b + 3) / 7;
            }
        } else {
            for (int i = 1; i < 5; i++) {
                out[i + 1] = ((5 - i) * a + i * b + 2) / 5;
            }
            out[6] = 0;
            out[7] = 255;
        }
    }

    private static void channel(int[] v, byte[] out, int at) {
        int lo = 255, hi = 0, innerLo = 255, innerHi = 0;
        for (int x : v) {
            lo = Math.min(lo, x);
            hi = Math.max(hi, x);
            if (x != 0 && x != 255) {
                innerLo = Math.min(innerLo, x);
                innerHi = Math.max(innerHi, x);
            }
        }
        if (lo == hi) {
            out[at] = (byte) lo;
            out[at + 1] = (byte) lo;
            return;
        }
        int[] r = new int[8];
        ramp(hi, lo, r);
        long[] full = fit(v, r);
        int a = hi, b = lo;
        long best = full[0], bits = full[1];
        if (lo == 0 || hi == 255) {
            // The bare ends for free, the levels spent on what lies between.
            int p = Math.min(innerLo, innerHi), q = Math.max(innerLo, innerHi);
            if (innerLo > innerHi) {
                p = q = 128;
            }
            ramp(p, q, r);
            long[] ends = fit(v, r);
            if (ends[0] < best) {
                a = p;
                b = q;
                bits = ends[1];
            }
        }
        out[at] = (byte) a;
        out[at + 1] = (byte) b;
        for (int i = 0; i < 6; i++) {
            out[at + 2 + i] = (byte) (bits >>> (8 * i));
        }
    }

    private static long[] fit(int[] v, int[] r) {
        long err = 0, bits = 0;
        for (int i = 0; i < 16; i++) {
            int best = Integer.MAX_VALUE, k = 0;
            for (int j = 0; j < 8; j++) {
                int d = (v[i] - r[j]) * (v[i] - r[j]);
                if (d < best) {
                    best = d;
                    k = j;
                }
            }
            err += best;
            bits |= (long) k << (3 * i);
        }
        return new long[]{err, bits};
    }

    private static void unchannel(byte[] in, int at, int[] v) {
        int[] r = new int[8];
        ramp(in[at] & 255, in[at + 1] & 255, r);
        long bits = 0;
        for (int i = 0; i < 6; i++) {
            bits |= (in[at + 2 + i] & 255L) << (8 * i);
        }
        for (int i = 0; i < 16; i++) {
            v[i] = r[(int) (bits >>> (3 * i)) & 7];
        }
    }

    // --------------------------------------------------------- one BC7 block

    /** Encoder state for one block at a time; each thread has its own. */
    private static final class Coder {

        /** An error over a block that no one will see: about one level in every channel. */
        private static final float ENOUGH = 40f;
        /** How many of the 64 cuts are looked into. */
        private static final int TRIED = 14;

        final int[] px = new int[16];
        /** Pixels by channel - red, green, blue, coverage - and what an error in each is worth. */
        private final float[][] p = new float[16][4];
        private final float[][] weight = new float[16][4];

        /** A line fitted to some of the pixels: its ends as written and as read, and the indices. */
        private final class Line {
            final int[][] code = new int[2][4];
            final int[] low = new int[2];
            final int[][] end = new int[2][4];
            final int[] index = new int[16];
            float error;

            void take(Line o) {
                for (int e = 0; e < 2; e++) {
                    System.arraycopy(o.code[e], 0, code[e], 0, 4);
                    System.arraycopy(o.end[e], 0, end[e], 0, 4);
                    low[e] = o.low[e];
                }
                System.arraycopy(o.index, 0, index, 0, 16);
                error = o.error;
            }
        }

        private final Line trial = new Line(), a = new Line(), b = new Line(), c = new Line(), d = new Line(),
                e = new Line();
        private final float[] mean = new float[4], axis = new float[4], next = new float[4];
        private final float[][] ends = new float[2][4];
        private final float[] cov = new float[10], part = new float[15], whole = new float[15];
        private final float[][] sums = new float[16][15];

        /** The bits being written. */
        private long lo, hi;
        private int at;

        private void put(int value, int bits) {
            if (at < 64) {
                lo |= (long) value << at;
                if (at + bits > 64) {
                    hi |= (long) value >>> (64 - at);
                }
            } else {
                hi |= (long) value << (at - 64);
            }
            at += bits;
        }

        void encode(byte[] out, int o) {
            boolean same = true, solid = true;
            for (int i = 0; i < 16; i++) {
                int v = px[i];
                same &= v == px[0];
                solid &= v >>> 24 == 255;
                p[i][0] = v >> 16 & 255;
                p[i][1] = v >> 8 & 255;
                p[i][2] = v & 255;
                p[i][3] = v >>> 24;
                // Where nothing is drawn the colour only counts as far as
                // filtering carries it over the edge.
                float seen = v >>> 24 == 0 ? 0.15f : 0.35f + 0.65f * (v >>> 24) / 255f;
                weight[i][0] = 0.9f * seen;
                weight[i][1] = 1.3f * seen;
                weight[i][2] = 0.8f * seen;
                weight[i][3] = 1.2f;
            }
            lo = hi = 0;
            at = 0;
            if (same && px[0] == 0) {
                put(64, 7);
                write(out, o);
                return;
            }
            // 6: one line, sixteen steps.
            line(0xFFFF, 0, 4, 7, 1, W4, a);
            float best = a.error;
            int mode = 6, split = 0;
            if (best > ENOUGH && !same) {
                int cut = cut(solid ? 3 : 4);
                if (solid) {
                    line(0xFFFF & ~CUT[cut], 0, 3, 6, 2, W3, b);
                    rest(b, best, CUT[cut], 0, 3, 6, 2, W3, c);
                } else {
                    line(0xFFFF & ~CUT[cut], 0, 4, 5, 1, W2, b);
                    rest(b, best, CUT[cut], 0, 4, 5, 1, W2, c);
                }
                if (b.error + c.error < best) {
                    best = b.error + c.error;
                    mode = solid ? 1 : 7;
                    split = cut;
                }
                if (!solid) {
                    line(0xFFFF, 0, 3, 7, 0, W2, d);
                    rest(d, best, 0xFFFF, 3, 4, 8, 0, W2, e);
                    if (d.error + e.error < best) {
                        mode = 5;
                    }
                }
            }
            if (mode == 6) {
                anchor(a, 0, 0xFFFF, 15);
                put(64, 7);
                colours(a, null, 4, 7);
                put(a.low[0], 1);
                put(a.low[1], 1);
                indices(a, a, 0, 0, 4);
            } else if (mode == 5) {
                anchor(d, 0, 0xFFFF, 3);
                anchor(e, 0, 0xFFFF, 3);
                put(32, 6);
                put(0, 2);
                colours(d, null, 3, 7);
                put(e.code[0][3], 8);
                put(e.code[1][3], 8);
                indices(d, d, 0, 0, 2);
                indices(e, e, 0, 0, 2);
            } else {
                int top = mode == 1 ? 7 : 3;
                anchor(b, 0, 0xFFFF & ~CUT[split], top);
                anchor(c, ANCHOR[split], CUT[split], top);
                if (mode == 1) {
                    put(2, 2);
                    put(split, 6);
                    colours(b, c, 3, 6);
                    put(b.low[0], 1);
                    put(c.low[0], 1);
                    indices(b, c, CUT[split], ANCHOR[split], 3);
                } else {
                    put(128, 8);
                    put(split, 6);
                    colours(b, c, 4, 5);
                    put(b.low[0], 1);
                    put(b.low[1], 1);
                    put(c.low[0], 1);
                    put(c.low[1], 1);
                    indices(b, c, CUT[split], ANCHOR[split], 2);
                }
            }
            write(out, o);
        }

        /** The second line of a pair, unless the first alone is already no better than what there is. */
        private void rest(Line first, float best, int mask, int from, int to, int bits, int extra, int[] steps,
                          Line second) {
            if (first.error >= best) {
                second.error = Float.MAX_VALUE;
            } else {
                line(mask, from, to, bits, extra, steps, second);
            }
        }

        private void write(byte[] out, int o) {
            for (int i = 0; i < 8; i++) {
                out[o + i] = (byte) (lo >>> (8 * i));
                out[o + 8 + i] = (byte) (hi >>> (8 * i));
            }
        }

        private void colours(Line one, Line two, int channels, int bits) {
            for (int k = 0; k < channels; k++) {
                put(one.code[0][k], bits);
                put(one.code[1][k], bits);
                if (two != null) {
                    put(two.code[0][k], bits);
                    put(two.code[1][k], bits);
                }
            }
        }

        private void indices(Line one, Line two, int cut, int second, int bits) {
            for (int i = 0; i < 16; i++) {
                boolean other = (cut >> i & 1) != 0;
                boolean small = i == 0 || cut != 0 && i == second;
                put((other ? two : one).index[i], small ? bits - 1 : bits);
            }
        }

        /** The index of the anchor pixel has no top bit: turns the line round when it would need one. */
        private void anchor(Line l, int pixel, int mask, int top) {
            if (l.index[pixel] <= top / 2) {
                return;
            }
            int[] s = l.code[0];
            for (int k = 0; k < 4; k++) {
                int t = s[k];
                s[k] = l.code[1][k];
                l.code[1][k] = t;
            }
            int t = l.low[0];
            l.low[0] = l.low[1];
            l.low[1] = t;
            for (int i = 0; i < 16; i++) {
                if ((mask >> i & 1) != 0) {
                    l.index[i] = top - l.index[i];
                }
            }
        }

        /** The cuts by how many pixels they put on the other side than the block itself would. */
        private final long[] alike = new long[9];

        /** Which cut leaves the least of the block off its two lines. */
        private int cut(int channels) {
            java.util.Arrays.fill(whole, 0f);
            for (int i = 0; i < 16; i++) {
                float[] s = sums[i];
                float w = weight[i][1];
                int n = 5;
                s[4] = w;
                for (int j = 0; j < 4; j++) {
                    float v = j < channels ? p[i][j] : 0f;
                    s[j] = v * w;
                    for (int k = j; k < 4; k++) {
                        s[n++] = v * w * (k < channels ? p[i][k] : 0f);
                    }
                }
                for (int k = 0; k < 15; k++) {
                    whole[k] += s[k];
                }
            }
            int best = 0;
            float least = Float.MAX_VALUE;
            // The block falls into two of itself, at the middle of its one
            // line; the cuts most like that are worth trying, the rest are not.
            int halves = 0;
            for (int i = 0; i < 16; i++) {
                if (a.index[i] > 7) {
                    halves |= 1 << i;
                }
            }
            java.util.Arrays.fill(alike, 0);
            for (int s = 0; s < 64; s++) {
                int differ = Integer.bitCount(CUT[s] ^ halves);
                alike[Math.min(differ, 16 - differ)] |= 1L << s;
            }
            int tried = 0, near = 0;
            long left0 = alike[0];
            while (tried < TRIED) {
                if (left0 == 0) {
                    if (++near > 8) {
                        break;
                    }
                    left0 = alike[near];
                    continue;
                }
                int s = Long.numberOfTrailingZeros(left0);
                left0 &= left0 - 1;
                tried++;
                java.util.Arrays.fill(part, 0f);
                for (int m = CUT[s]; m != 0; m &= m - 1) {
                    float[] q = sums[Integer.numberOfTrailingZeros(m)];
                    for (int k = 0; k < 15; k++) {
                        part[k] += q[k];
                    }
                }
                float left = off(part, least);
                if (left >= least) {
                    continue;
                }
                for (int k = 0; k < 15; k++) {
                    part[k] = whole[k] - part[k];
                }
                left += off(part, least - left);
                if (left < least) {
                    least = left;
                    best = s;
                }
            }
            return best;
        }

        /**
         * How much of a group's spread is not along its longest axis; when
         * that is sure to be more than {@code enough}, something above it.
         */
        private float off(float[] s, float enough) {
            if (s[4] <= 0f) {
                return 0f;
            }
            float inv = 1f / s[4];
            int n = 5, m = 0;
            float trace = 0f, squares = 0f;
            for (int j = 0; j < 4; j++) {
                for (int k = j; k < 4; k++) {
                    float v = s[n++] - s[j] * s[k] * inv;
                    cov[m++] = v;
                    if (k == j) {
                        trace += v;
                        squares += v * v;
                    } else {
                        squares += 2f * v * v;
                    }
                }
            }
            // The longest axis holds no more than this, and it is much
            // sooner worked out: most cuts are ruled out here.
            float rest = trace * 0.99999f - (float) Math.sqrt(squares) * 1.00001f;
            if (rest > enough) {
                return rest;
            }
            return Math.max(0f, trace - longest(3));
        }

        /** Largest eigenvalue of {@link #cov}, its direction left in {@link #axis}. */
        private float longest(int rounds) {
            float g = cov[0], h = cov[4], i = cov[7], j = cov[9];
            float x, y, z, w;
            if (g >= h && g >= i && g >= j) {
                x = g; y = cov[1]; z = cov[2]; w = cov[3];
            } else if (h >= i && h >= j) {
                x = cov[1]; y = h; z = cov[5]; w = cov[6];
            } else if (i >= j) {
                x = cov[2]; y = cov[5]; z = i; w = cov[8];
            } else {
                x = cov[3]; y = cov[6]; z = cov[8]; w = j;
            }
            float len = 0f;
            for (int r = 0; r <= rounds; r++) {
                float n = (float) Math.sqrt(x * x + y * y + z * z + w * w);
                if (n < 1e-6f) {
                    axis[0] = axis[1] = axis[2] = axis[3] = 0.5f;
                    return 0f;
                }
                x /= n;
                y /= n;
                z /= n;
                w /= n;
                len = r == 0 ? 0f : n;
                if (r == rounds) {
                    break;
                }
                float nx = cov[0] * x + cov[1] * y + cov[2] * z + cov[3] * w;
                float ny = cov[1] * x + cov[4] * y + cov[5] * z + cov[6] * w;
                float nz = cov[2] * x + cov[5] * y + cov[7] * z + cov[8] * w;
                float nw = cov[3] * x + cov[6] * y + cov[8] * z + cov[9] * w;
                x = nx;
                y = ny;
                z = nz;
                w = nw;
            }
            axis[0] = x;
            axis[1] = y;
            axis[2] = z;
            axis[3] = w;
            return len;
        }

        /**
         * Fits a line to the pixels in {@code mask} over channels from..to.
         *
         * @param bits  of each end and channel as written
         * @param extra 0 no low bit, 1 a low bit for each end, 2 one shared by both
         */
        private void line(int mask, int from, int to, int bits, int extra, int[] steps, Line best) {
            java.util.Arrays.fill(mean, 0f);
            java.util.Arrays.fill(cov, 0f);
            float sum = 0f;
            for (int m = mask; m != 0; m &= m - 1) {
                int i = Integer.numberOfTrailingZeros(m);
                float w = from == 3 ? 1f : weight[i][1];
                sum += w;
                for (int k = from; k < to; k++) {
                    mean[k] += p[i][k] * w;
                }
            }
            for (int k = from; k < to; k++) {
                mean[k] /= sum;
            }
            for (int m = mask; m != 0; m &= m - 1) {
                int i = Integer.numberOfTrailingZeros(m);
                float w = from == 3 ? 1f : weight[i][1];
                int n = 0;
                for (int j = 0; j < 4; j++) {
                    float v = j >= from && j < to ? (p[i][j] - mean[j]) * w : 0f;
                    for (int k = j; k < 4; k++) {
                        cov[n++] += k >= from && k < to ? v * (p[i][k] - mean[k]) : 0f;
                    }
                }
            }
            longest(8);
            float min = 0f, max = 0f;
            for (int m = mask; m != 0; m &= m - 1) {
                int i = Integer.numberOfTrailingZeros(m);
                float t = 0f;
                for (int k = from; k < to; k++) {
                    t += (p[i][k] - mean[k]) * axis[k];
                }
                min = Math.min(min, t);
                max = Math.max(max, t);
            }
            for (int k = 0; k < 4; k++) {
                ends[0][k] = mean[k] + axis[k] * min;
                ends[1][k] = mean[k] + axis[k] * max;
            }
            best.error = Float.MAX_VALUE;
            for (int round = 0; round < 3; round++) {
                quantise(from, to, bits, extra, trial);
                index(mask, from, to, steps, trial);
                if (trial.error >= best.error) {
                    break;
                }
                best.take(trial);
                if (trial.error < 4f || !refit(mask, from, to, steps, trial)) {
                    break;
                }
            }
        }

        private void quantise(int from, int to, int bits, int extra, Line l) {
            if (extra == 2) {
                float least = Float.MAX_VALUE;
                int pick = 0;
                for (int low = 0; low < 2; low++) {
                    float err = quantise(0, from, to, bits, low, l) + quantise(1, from, to, bits, low, l);
                    if (err < least) {
                        least = err;
                        pick = low;
                    }
                }
                quantise(0, from, to, bits, pick, l);
                quantise(1, from, to, bits, pick, l);
                return;
            }
            for (int e = 0; e < 2; e++) {
                if (extra == 0) {
                    quantise(e, from, to, bits, -1, l);
                } else if (quantise(e, from, to, bits, 0, l) <= quantise(e, from, to, bits, 1, l)) {
                    quantise(e, from, to, bits, 0, l);
                }
            }
        }

        private float quantise(int e, int from, int to, int bits, int low, Line l) {
            int max = (1 << bits) - 1, wide = low < 0 ? bits : bits + 1;
            float err = 0f, top = (1 << wide) - 1;
            for (int k = from; k < to; k++) {
                float v = Math.max(0f, Math.min(255f, ends[e][k])) * top / 255f;
                int q = low < 0 ? Math.round(v) : Math.round((v - low) * 0.5f);
                q = Math.max(0, Math.min(max, q));
                l.code[e][k] = q;
                l.end[e][k] = widen(low < 0 ? q : q << 1 | low, wide);
                float miss = l.end[e][k] - ends[e][k];
                err += miss * miss;
            }
            l.low[e] = Math.max(0, low);
            return err;
        }

        private void index(int mask, int from, int to, int[] steps, Line l) {
            // All four channels written out, those not asked for weighing nothing.
            int[] e0 = l.end[0], e1 = l.end[1];
            float m0 = from == 0 ? 1f : 0f, m1 = m0, m2 = m0, m3 = to == 4 ? 1f : 0f;
            float a0 = e0[0], a1 = e0[1], a2 = e0[2], a3 = e0[3];
            float d0 = (e1[0] - a0) * m0, d1 = (e1[1] - a1) * m1, d2 = (e1[2] - a2) * m2, d3 = (e1[3] - a3) * m3;
            float len = d0 * d0 + d1 * d1 + d2 * d2 + d3 * d3, all = 0f;
            int top = steps.length - 1;
            float per = len == 0f ? 0f : top / len;
            for (int s = 0; s <= top; s++) {
                float[] c = tones[s];
                c[0] = blend(e0[0], e1[0], steps[s]);
                c[1] = blend(e0[1], e1[1], steps[s]);
                c[2] = blend(e0[2], e1[2], steps[s]);
                c[3] = blend(e0[3], e1[3], steps[s]);
            }
            for (int m = mask; m != 0; m &= m - 1) {
                int i = Integer.numberOfTrailingZeros(m);
                float[] q = p[i], w = weight[i];
                float q0 = q[0], q1 = q[1], q2 = q[2], q3 = q[3], w0 = w[0] * m0, w1 = w[1] * m1, w2 = w[2] * m2, w3 = w[3] * m3;
                float t = ((q0 - a0) * d0 + (q1 - a1) * d1 + (q2 - a2) * d2 + (q3 - a3) * d3) * per;
                // It lies between two steps: the one or the other is nearest.
                int low = Math.max(0, Math.min(top - 1, (int) t));
                float[] c = tones[low], n = tones[low + 1];
                float x0 = c[0] - q0, x1 = c[1] - q1, x2 = c[2] - q2, x3 = c[3] - q3;
                float y0 = n[0] - q0, y1 = n[1] - q1, y2 = n[2] - q2, y3 = n[3] - q3;
                float x = x0 * x0 * w0 + x1 * x1 * w1 + x2 * x2 * w2 + x3 * x3 * w3;
                float y = y0 * y0 * w0 + y1 * y1 * w1 + y2 * y2 * w2 + y3 * y3 * w3;
                l.index[i] = y < x ? low + 1 : low;
                all += Math.min(x, y);
            }
            l.error = all;
        }

        /** The colours along the line being tried. */
        private final float[][] tones = new float[16][4];

        /** Moves the ends to where they serve the chosen indices best. */
        private boolean refit(int mask, int from, int to, int[] steps, Line l) {
            float aa = 0f, ab = 0f, bb = 0f;
            for (int k = from; k < to; k++) {
                mean[k] = 0f;
                next[k] = 0f;
            }
            for (int m = mask; m != 0; m &= m - 1) {
                int i = Integer.numberOfTrailingZeros(m);
                float w = from == 3 ? 1f : weight[i][1];
                float t = steps[l.index[i]] / 64f, u = 1f - t;
                aa += u * u * w;
                ab += u * t * w;
                bb += t * t * w;
                for (int k = from; k < to; k++) {
                    mean[k] += u * p[i][k] * w;
                    next[k] += t * p[i][k] * w;
                }
            }
            float det = aa * bb - ab * ab;
            if (Math.abs(det) < 1e-4f) {
                return false;
            }
            for (int k = from; k < to; k++) {
                ends[0][k] = (mean[k] * bb - next[k] * ab) / det;
                ends[1][k] = (next[k] * aa - mean[k] * ab) / det;
            }
            return true;
        }
    }

    private static int blend(int a, int b, int w) {
        return ((64 - w) * a + w * b + 32) >> 6;
    }

    /** Spreads a value of so many bits over eight. */
    private static int widen(int v, int bits) {
        return bits == 8 ? v : (v << (8 - bits) | v >> (2 * bits - 8)) & 255;
    }

    private static int bits(byte[] in, int o, int at, int n) {
        int v = 0;
        for (int i = 0; i < n; i++) {
            v |= (in[o + (at + i >> 3)] >> (at + i & 7) & 1) << i;
        }
        return v;
    }

    /** Reads back a block in one of the four modes written above. */
    private static void decode(byte[] in, int o, int[] px) {
        int mode = Integer.numberOfTrailingZeros(in[o] & 255 | 256);
        int parts = mode == 1 || mode == 7 ? 2 : 1;
        int channels = mode == 1 || mode == 5 ? 3 : 4;
        int wide = mode == 1 ? 6 : mode == 7 ? 5 : 7;
        int depth = mode == 1 ? 3 : mode == 6 ? 4 : 2;
        int[] steps = depth == 2 ? W2 : depth == 3 ? W3 : W4;
        int at = mode + 1, split = 0;
        if (parts == 2) {
            split = bits(in, o, at, 6);
            at += 6;
        } else if (mode == 5) {
            at += 2;
        }
        int[][] end = new int[parts * 2][4];
        for (int k = 0; k < channels; k++) {
            for (int e = 0; e < parts * 2; e++) {
                end[e][k] = bits(in, o, at, wide);
                at += wide;
            }
        }
        if (mode == 5) {
            for (int e = 0; e < 2; e++) {
                end[e][3] = bits(in, o, at, 8);
                at += 8;
            }
        }
        int lows = mode == 1 || mode == 6 ? 2 : mode == 7 ? 4 : 0;
        for (int e = 0; e < parts * 2; e++) {
            int low = lows == 0 ? 0 : bits(in, o, at + (mode == 1 ? e / 2 : e), 1);
            for (int k = 0; k < channels; k++) {
                end[e][k] = lows == 0 ? widen(end[e][k], wide) : widen(end[e][k] << 1 | low, wide + 1);
            }
            if (mode == 1) {
                end[e][3] = 255;
            }
        }
        at += lows;
        int cut = parts == 2 ? CUT[split] : 0;
        for (int i = 0; i < 16; i++) {
            boolean small = i == 0 || parts == 2 && i == ANCHOR[split];
            int n = small ? depth - 1 : depth;
            int w = steps[bits(in, o, at, n)];
            at += n;
            int e = (cut >> i & 1) * 2;
            px[i] = blend(end[e][3], end[e + 1][3], w) << 24 | blend(end[e][0], end[e + 1][0], w) << 16
                    | blend(end[e][1], end[e + 1][1], w) << 8 | blend(end[e][2], end[e + 1][2], w);
        }
        if (mode == 5) {
            for (int i = 0; i < 16; i++) {
                int n = i == 0 ? 1 : 2;
                px[i] = px[i] & 0xFFFFFF | blend(end[0][3], end[1][3], W2[bits(in, o, at, n)]) << 24;
                at += n;
            }
        }
    }
}
