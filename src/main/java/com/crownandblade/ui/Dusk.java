package com.crownandblade.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.LinearGradientPaint;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.Line2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.Random;
import java.util.stream.IntStream;

/**
 * The picture behind the title: an evening over hills, painted at the very
 * size of the screen. Snow on the far range still in the sun, woods along
 * the nearer ridges, a castle over a village with its lamps lit, firs in
 * front. Every slope is modelled in light from where the sun has gone down.
 */
final class Dusk {

    private final int w, h;
    private final int[] px;
    private final Random r;
    private final float horizon, sun;

    /** One range: how it stands, its colours in light and in shade, and how much air lies before it. */
    private static final class Range {
        final float base, tall, waves, rough, haze;
        final float[] lit, dark;
        /** Snow above this share of its height; above 1 for none. */
        final float snow;
        /** Height of the trees along its ridge, of the picture's. */
        final float wood;

        Range(float base, float tall, float waves, float rough, float haze, float snow, float wood, int lit, int dark) {
            this.base = base;
            this.tall = tall;
            this.waves = waves;
            this.rough = rough;
            this.haze = haze;
            this.snow = snow;
            this.wood = wood;
            this.lit = rgb(lit);
            this.dark = rgb(dark);
        }
    }

    private static final Range[] RANGES = {
        new Range(-0.075f, 0.225f, 3.2f, 1.0f, 0.46f, 0.42f, 0f, 0xE8A488, 0x7E5876),
        new Range(-0.015f, 0.165f, 4.4f, 0.9f, 0.30f, 0.74f, 0f, 0xC07E6C, 0x5C4062),
        new Range(0.045f, 0.110f, 5.0f, 0.6f, 0.17f, 2f, 0.007f, 0x8A5650, 0x3E2A48),
        new Range(0.105f, 0.095f, 5.3f, 0.45f, 0.09f, 2f, 0.010f, 0x6A4238, 0x281C34),
        new Range(0.215f, 0.070f, 3.6f, 0.35f, 0.03f, 2f, 0f, 0x38262A, 0x120C1A)};
    private static final int CASTLE = 3, FIRS = 4;

    static BufferedImage paint(int w, int h, Random r) {
        return new Dusk(w, h, r).picture();
    }

    private Dusk(int w, int h, Random r) {
        this.w = w;
        this.h = h;
        this.r = r;
        px = new int[w * h];
        horizon = h * 0.62f;
        sun = w * (0.64f + r.nextFloat() * 0.12f);
    }

    private BufferedImage picture() {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        sky();
        img.setRGB(0, 0, w, h, px, 0, w);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        stars(g);
        birds(g);
        float[][] ridge = new float[RANGES.length][];
        float cx = w * (0.20f + r.nextFloat() * 0.10f), cy = 0f;
        for (int k = 0; k < RANGES.length; k++) {
            ridge[k] = ridge(RANGES[k], r.nextInt(1 << 20), k == CASTLE ? cx : -1f);
        }
        cy = ridge[CASTLE][Math.round(cx)] + 0.002f * h;
        int salt = r.nextInt(1 << 20);
        for (int k = 0; k < RANGES.length; k++) {
            img.getRGB(0, 0, w, h, px, 0, w);
            slopes(RANGES[k], ridge[k], k + 1 < RANGES.length ? ridge[k + 1] : null, salt + k * 977);
            img.setRGB(0, 0, w, h, px, 0, w);
            if (k == CASTLE) {
                village(g, ridge[k], ridge[k + 1], cx);
                new Castle(g, h * 0.0088f, cx, cy).build();
            } else if (k == FIRS) {
                firs(g, ridge[k]);
            }
        }
        // Darker at the top, where the title stands, and at the very bottom.
        g.setPaint(new GradientPaint(0, 0, new Color(4, 4, 16, 110), 0, h * 0.35f, new Color(4, 4, 16, 0)));
        g.fillRect(0, 0, w, Math.round(h * 0.35f));
        g.setPaint(new GradientPaint(0, h * 0.8f, new Color(0, 0, 0, 0), 0, h, new Color(0, 0, 0, 150)));
        g.fillRect(0, Math.round(h * 0.8f), w, h);
        g.dispose();
        return img;
    }

    // --------------------------------------------------------------- the sky

    /** Where the board of the menu begins, as a share of the width; it ends as far from the other side. */
    private static final float MENU_FROM = 0.385f;

    private static final float[] AT = {0f, 0.32f, 0.58f, 0.80f, 0.94f, 1f};
    private static final float[][] SKY = {rgb(0x0C0E28), rgb(0x2A2150), rgb(0x67405E), rgb(0xB8644E), rgb(0xEDA060), rgb(0xFBC884)};

    private void sky() {
        IntStream.range(0, h).parallel().forEach(y -> {
            float t = Math.min(1f, y / horizon);
            int k = 0;
            while (k + 2 < AT.length && t > AT[k + 1]) {
                k++;
            }
            float f = Math.max(0f, Math.min(1f, (t - AT[k]) / (AT[k + 1] - AT[k])));
            f = f * f * (3f - 2f * f);
            for (int x = 0; x < w; x++) {
                float cr = mix(SKY[k][0], SKY[k + 1][0], f), cg = mix(SKY[k][1], SKY[k + 1][1], f), cb = mix(SKY[k][2], SKY[k + 1][2], f);
                // The light where the sun went down, broader than it is high; and beams fanning up from it.
                float dx = (x - sun) / h, dy = (y - horizon) / h, d = (float) Math.sqrt(dx * dx * 0.30f + dy * dy * 1.6f);
                float glow = (float) Math.exp(-d * 7.5f), near = (float) Math.exp(-d * 24f);
                double way = Math.atan2(dx, -dy);
                float beam = 0.5f + 0.5f * Chart.noise((float) way * 9f + 40f, 3.3f);
                float fan = (float) Math.exp(-d * 3.6f) * (beam - 0.5f) * 0.16f * Math.min(1f, Math.max(0f, -dy * 9f));
                cr += 0.46f * glow + 0.40f * near + fan;
                cg += 0.23f * glow + 0.36f * near + fan * 0.62f;
                cb += 0.05f * glow + 0.24f * near + fan * 0.30f;
                // High thin cloud, lit pink from beneath.
                float u = x / (float) h, v = y / (float) h;
                float wisp = fbm(u * 1.6f + 0.35f * Chart.noise(u * 2f, v * 9f), v * 13f, 4);
                wisp = Math.max(0f, wisp - 0.52f) * 2.6f * Math.max(0f, 1f - Math.abs(t - 0.62f) * 2.2f);
                cr = mix(cr, 1.00f, wisp * 0.42f);
                cg = mix(cg, 0.62f, wisp * 0.42f);
                cb = mix(cb, 0.52f, wisp * 0.42f);
                px[y * w + x] = dithered(cr, cg, cb, x, y);
            }
        });
    }

    private void stars(Graphics2D g) {
        int n = 520;
        float one = h / 1080f;
        for (int i = 0; i < n; i++) {
            float v = r.nextFloat(), x = r.nextFloat() * w, y = v * v * horizon * 0.62f, big = r.nextFloat();
            float a = (0.25f + 0.75f * r.nextFloat()) * (1f - y / (horizon * 0.64f));
            float s = (big > 0.96f ? 2.3f : big > 0.8f ? 1.6f : 1.05f) * one;
            Color c = i % 7 == 0 ? new Color(255, 214, 170) : i % 5 == 0 ? new Color(190, 210, 255) : new Color(255, 250, 238);
            if (big > 0.96f) {
                g.setPaint(new RadialGradientPaint(x, y, s * 3.4f, new float[]{0f, 1f}, new Color[]{alpha(c, a * 0.42f), alpha(c, 0f)}));
                g.fill(new Ellipse2D.Float(x - s * 3.4f, y - s * 3.4f, s * 6.8f, s * 6.8f));
            }
            g.setColor(alpha(c, a));
            g.fill(new Ellipse2D.Float(x - s / 2, y - s / 2, s, s));
        }
    }

    /** Geese going home in a wedge. */
    private void birds(Graphics2D g) {
        float x = w * (0.52f + r.nextFloat() * 0.18f), y = h * (0.235f + r.nextFloat() * 0.06f), gap = h * 0.017f;
        g.setColor(new Color(28, 16, 32, 215));
        for (int i = 0; i < 11; i++) {
            int rank = (i + 1) / 2, side = i % 2 == 0 ? 1 : -1;
            float bx = x + rank * gap * 1.25f, by = y + side * rank * gap * 0.55f + rank * gap * 0.12f, s = h * 0.0052f, beat = 0.35f + 0.65f * r.nextFloat();
            GeneralPath p = new GeneralPath();
            p.moveTo(bx - 1.5f * s, by - beat * 0.8f * s);
            p.quadTo(bx - 0.6f * s, by - beat * 0.9f * s, bx, by + 0.12f * s);
            p.quadTo(bx + 0.6f * s, by - beat * 0.9f * s, bx + 1.5f * s, by - beat * 0.8f * s);
            p.quadTo(bx + 0.6f * s, by - beat * 0.45f * s, bx, by + 0.42f * s);
            p.quadTo(bx - 0.6f * s, by - beat * 0.45f * s, bx - 1.5f * s, by - beat * 0.8f * s);
            g.fill(p);
        }
    }

    // ------------------------------------------------------------- the ranges

    /** The line of a range; the castle's is levelled for it to stand on. */
    private float[] ridge(Range k, int salt, float castle) {
        float[] y = new float[w + 1];
        float base = horizon + k.base * h, tall = k.tall * h;
        for (int x = 0; x <= w; x++) {
            y[x] = base - tall * jag(x / (float) w * k.waves, salt, k.rough);
        }
        if (castle >= 0f) {
            int c = Math.round(castle);
            float top = y[c] - h * 0.055f, half = h * 0.128f, shoulder = h * 0.17f;
            for (int x = 0; x <= w; x++) {
                float d = Math.abs(x - castle), q = Math.max(0f, Math.min(1f, (d - half) / shoulder));
                y[x] = top + (y[x] - top) * q * q * (3f - 2f * q);
            }
        }
        if (k.wood > 0f) {
            // Tree tops: points of every height, closer than one can count.
            float pitch = k.wood * h * 0.42f;
            for (int x = 0; x <= w; x++) {
                float most = 0f;
                int i = (int) Math.floor(x / pitch);
                for (int q = i - 1; q <= i + 2; q++) {
                    float at = (q + 0.7f * (Chart.hash(q, salt) - 0.5f)) * pitch, high = 0.45f + 0.75f * Chart.hash(q + 5000, salt);
                    most = Math.max(most, high - Math.abs(x - at) / pitch * 1.25f);
                }
                float open = Chart.noise(x / (float) h * 6f, salt % 97) > 0.36f ? 1f : 0.25f;
                float d = castle < 0f ? 1f : Math.max(0f, Math.min(1f, (Math.abs(x - castle) - h * 0.125f) / (h * 0.03f)));
                y[x] -= Math.max(0f, most) * k.wood * h * open * d;
            }
        }
        return y;
    }

    /** Peaks for a rough range, soft downs for a smooth one, 0..1. */
    private static float jag(float x, int salt, float rough) {
        float s = 0f, a = 0.52f, all = 0f;
        for (int o = 0; o < 8; o++) {
            float n = Chart.noise(x + salt % 1013, o * 17.3f + salt % 71);
            float sharp = 1f - Math.abs(n * 2f - 1f);
            float q = rough * Math.min(1f, o * 0.45f);
            s += a * mix(n, sharp, q * 0.7f);
            all += a;
            x *= 2.07f;
            a *= o < 2 ? 0.50f : 0.38f + 0.12f * rough;
        }
        return s / all;
    }

    /** Lays a range in, as far down as the next one leaves it to be seen. */
    private void slopes(Range k, float[] ridge, float[] next, int salt) {
        float foot = horizon + k.base * h, tall = k.tall * h;
        float[] air = rgb(0xF0A070);
        IntStream.range(0, w).parallel().forEach(x -> {
            float top = ridge[x];
            int from = Math.max(0, (int) Math.floor(top)), to = next == null ? h - 1 : Math.min(h - 1, (int) Math.ceil(next[x] + 2f));
            // The nearer to where the sun went, the more of its colour.
            float toward = (float) Math.exp(-Math.abs(x - sun) / (w * 0.42f));
            for (int y = from; y <= to; y++) {
                float cover = Math.min(1f, y + 1 - top), u = x / (float) h, v = y / (float) h, below = (y - top) / h;
                // Spurs run down from the ridge, and gullies between them; the light comes level from the side of the sun.
                float f = 9f - 3.4f * k.rough, bend = 0.10f * (Chart.noise(u * 7f, v * 7f + salt % 53) - 0.5f);
                float a = field((u + bend) * f, v * f * 0.52f, salt), e = 0.055f;
                float dx = (field((u + bend) * f + e, v * f * 0.52f, salt) - a) / e, dy = (field((u + bend) * f, v * f * 0.52f + e, salt) - a) / e;
                // Turning over gently under the sun itself, or there would be a seam down the picture.
                float side = Math.max(-1f, Math.min(1f, (sun - x) / (w * 0.06f))), lit = 0.46f - side * dx * 0.42f * (0.5f + 0.5f * k.rough) - dy * 0.16f;
                lit = Math.max(0f, Math.min(1f, lit)) * (0.72f + 0.42f * toward);
                float cr = mix(k.dark[0], k.lit[0], lit), cg = mix(k.dark[1], k.lit[1], lit), cb = mix(k.dark[2], k.lit[2], lit);
                if (k.snow < 1f) {
                    float up = (foot - y) / tall, cap = up - k.snow + 0.26f * (a - 0.5f) + 0.05f * (Chart.noise(u * 60f, v * 60f) - 0.5f);
                    float white = Math.max(0f, Math.min(1f, cap * 16f)) * (1f - Math.max(0f, Math.abs(dx) - 1.1f) * 0.5f);
                    cr = mix(cr, mix(0.60f, 1.0f, lit), white * 0.88f);
                    cg = mix(cg, mix(0.52f, 0.84f, lit), white * 0.88f);
                    cb = mix(cb, mix(0.68f, 0.74f, lit), white * 0.88f);
                }
                if (k.wood > 0f) {
                    // Crowns of trees over the slope, finer the further off; meadows left open between them.
                    float grain = Chart.noise(u * 150f, v * 210f), wood = Chart.noise(u * 7f + 11f, v * 11f + salt % 31);
                    float dim = wood > 0.40f ? 0.66f + 0.42f * grain : 1.06f + 0.10f * grain;
                    cr *= dim;
                    cg *= dim;
                    cb *= dim;
                } else {
                    float grain = 0.93f + 0.14f * Chart.noise(u * 95f, v * 130f);
                    cr *= grain;
                    cg *= grain;
                    cb *= grain;
                }
                // Air before it, thickest along its foot.
                float low = Math.max(0f, Math.min(1f, 1f - (foot + h * 0.03f - y) / (tall * 0.9f + h * 0.05f)));
                float hz = Math.min(0.92f, k.haze * (0.72f + 1.05f * low * low) * (0.75f + 0.5f * toward));
                cr = mix(cr, air[0], hz);
                cg = mix(cg, mix(air[1] * 0.80f, air[1] * 1.08f, toward), hz);
                cb = mix(cb, mix(air[2] * 1.12f, air[2] * 0.92f, toward), hz);
                // The rim of the ridge catches the last of the light.
                float rim = (float) Math.exp(-below * 260f) * (0.10f + 0.34f * toward) * (k.haze > 0.05f ? 1f : 0.5f);
                cr += rim;
                cg += rim * 0.62f;
                cb += rim * 0.34f;
                int at = y * w + x;
                if (cover < 1f) {
                    int o = px[at];
                    cr = mix((o >> 16 & 255) / 255f, cr, cover);
                    cg = mix((o >> 8 & 255) / 255f, cg, cover);
                    cb = mix((o & 255) / 255f, cb, cover);
                }
                px[at] = dithered(cr, cg, cb, x, y);
            }
        });
    }

    /** The folds of a slope: ridges between gullies, 0..1. */
    private static float field(float x, float y, int salt) {
        float s = 0f, a = 0.56f;
        x += salt % 89;
        for (int o = 0; o < 4; o++) {
            s += a * (1f - Math.abs(Chart.noise(x, y + o * 11f) * 2f - 1f));
            x = x * 2.05f + 5.1f;
            y *= 1.9f;
            a *= 0.46f;
        }
        return s;
    }

    // ------------------------------------------------------------- the village

    /** Roofs under the castle hill, lamps in the windows and smoke going straight up. */
    private void village(Graphics2D g, float[] ridge, float[] next, float castle) {
        float s = h * 0.0088f;
        for (int k = 0; k < 13; k++) {
            // To either side of the castle, and never where the menu hangs: half a roof looks like a mistake.
            float x = castle + (k % 2 == 0 ? 1f : -1f) * h * (0.19f + 0.030f * (k / 2) + 0.012f * r.nextFloat());
            if (x < s * 4 || x > w * MENU_FROM) {
                continue;
            }
            float up = ridge[Math.round(x)] + h * 0.012f, down = next[Math.round(x)] - h * 0.006f;
            float y = up + (down - up) * (0.25f + 0.6f * r.nextFloat());
            if (down - up < h * 0.012f) {
                continue;
            }
            float b = s * (0.8f + 0.5f * r.nextFloat()), tall = b * (0.75f + 0.2f * r.nextFloat());
            if (k % 3 == 0) {
                float sx = x + b * 0.5f;
                for (int q = 0; q < 16; q++) {
                    float t = q / 16f, rad = b * (0.18f + 0.55f * t);
                    g.setColor(new Color(214, 160, 146, Math.round(34 * (1f - t))));
                    g.fill(new Ellipse2D.Float(sx + b * 0.5f * (float) Math.sin(t * 5f + k) * t - rad, y - tall * 1.9f - t * b * 6f - rad, rad * 2, rad * 2));
                }
            }
            g.setPaint(new GradientPaint(x - b, y, new Color(40, 26, 40), x + b, y, new Color(96, 58, 48)));
            g.fill(new Rectangle2D.Float(x - b, y - tall, b * 2, tall + b * 0.2f));
            GeneralPath roof = new GeneralPath();
            roof.moveTo(x - b * 1.25f, y - tall * 0.92f);
            roof.lineTo(x - b * 0.75f, y - tall * 1.95f);
            roof.lineTo(x + b * 0.75f, y - tall * 1.95f);
            roof.lineTo(x + b * 1.25f, y - tall * 0.92f);
            roof.closePath();
            g.setPaint(new GradientPaint(x, y - tall * 1.95f, new Color(126, 78, 58), x, y - tall * 0.92f, new Color(48, 30, 40)));
            g.fill(roof);
            for (int q = 0; q < 2; q++) {
                lamp(g, x + (q == 0 ? -0.5f : 0.4f) * b, y - tall * 0.42f, b * 0.26f, b * 0.32f, r.nextFloat() < 0.75f);
            }
        }
    }

    /** A window: a lamp behind it and its light on the evening, or dark. */
    private static void lamp(Graphics2D g, float x, float y, float wide, float tall, boolean lit) {
        if (!lit) {
            g.setColor(new Color(20, 12, 22));
            g.fill(new Rectangle2D.Float(x - wide / 2, y - tall / 2, wide, tall));
            return;
        }
        float far = tall * 3.4f;
        g.setPaint(new RadialGradientPaint(x, y, far, new float[]{0f, 0.3f, 1f},
                new Color[]{new Color(255, 190, 90, 120), new Color(255, 160, 70, 44), new Color(255, 140, 60, 0)}));
        g.fill(new Ellipse2D.Float(x - far, y - far, far * 2, far * 2));
        g.setColor(new Color(255, 222, 142));
        g.fill(new Rectangle2D.Float(x - wide / 2, y - tall / 2, wide, tall));
    }

    // -------------------------------------------------------------- the castle

    /** Built of drums and boxes, each lit on the side toward the sun; measured in units a wall is some five of high. */
    private final class Castle {

        private final Graphics2D g;
        private final float u, cx, ground;

        Castle(Graphics2D g, float u, float cx, float ground) {
            this.g = g;
            this.u = u;
            this.cx = cx;
            this.ground = ground;
        }

        private float x(double v) {
            return (float) (cx + v * u);
        }

        private float y(double v) {
            return (float) (ground - v * u);
        }

        void build() {
            rock();
            // The inner ward, over the outer wall: hall, chapel, and the keep with its four turrets.
            block(-5.6, 5.5, 3.4, 5.2, false);
            gable(-7.6, 7.0, 4.6, 7.6, 10.0);
            block(3.2, 5.2, 4.8, 6.8, false);
            spire(7.4, 5.0, 1.15, 9.6, 14.6);
            for (int e = -1; e <= 1; e += 2) {
                tower(-0.6 + e * 2.5, 5.0, 0.85, 14.6, 17.6);
            }
            block(-0.6, 5.0, 4.6, 13.2, true);
            for (int e = -1; e <= 1; e += 2) {
                tower(-0.6 + e * 2.15, 5.0, 0.72, 15.0, 18.4);
            }
            flag(-0.6, 13.2, 20.6, new Color(176, 34, 28), 1.0);
            flag(7.4, 14.6, 16.6, new Color(214, 170, 72), 0.55);
            for (int k = 0; k < 3; k++) {
                lamp(g, x(-1.7 + 1.1 * k), y(11.0), 0.34f * u, 0.80f * u, k != 1);
                lamp(g, x(-1.7 + 1.1 * k), y(8.4), 0.34f * u, 0.80f * u, k != 0);
            }
            lamp(g, x(-7.6), y(6.6), 0.40f * u, 1.0f * u, true);
            lamp(g, x(4.2), y(6.0), 0.36f * u, 0.7f * u, true);
            // The outer wall, its towers, and the gate between two of them.
            wall(-12.6, 12.6, 5.0);
            tower(-12.4, -0.8, 1.55, 7.4, 11.2);
            tower(-6.6, -1.0, 1.25, 6.8, 0);
            tower(12.4, -0.8, 1.55, 7.8, 11.8);
            tower(7.6, -1.0, 1.25, 6.8, 0);
            tower(-1.7, -1.1, 1.15, 7.2, 9.8);
            tower(2.1, -1.1, 1.15, 7.2, 9.8);
            gate();
            lamp(g, x(-12.4), y(4.6), 0.30f * u, 0.70f * u, true);
            lamp(g, x(12.4), y(5.2), 0.30f * u, 0.70f * u, true);
            lamp(g, x(-6.6), y(4.2), 0.26f * u, 0.60f * u, false);
            lamp(g, x(7.6), y(4.4), 0.26f * u, 0.60f * u, true);
            flag(-12.4, 11.2, 13.4, new Color(176, 34, 28), 0.6);
            flag(12.4, 11.8, 14.0, new Color(176, 34, 28), 0.6);
        }

        private final float[] stops = {0f, 0.18f, 0.55f, 0.86f, 1f};
        private final Color[] stone = {new Color(34, 24, 40), new Color(46, 32, 50), new Color(82, 54, 62), new Color(176, 112, 86), new Color(150, 92, 76)};
        private final Color[] tile = {new Color(40, 22, 40), new Color(54, 28, 46), new Color(92, 46, 56), new Color(190, 98, 74), new Color(150, 76, 64)};

        /** Across something round, or a face half turned to the light; the picture mirrored when the sun is on the left. */
        private LinearGradientPaint across(double l, double r, Color[] of) {
            return sun > cx ? new LinearGradientPaint(x(l), 0, x(r), 0, stops, of) : new LinearGradientPaint(x(r), 0, x(l), 0, stops, of);
        }

        private void rock() {
            // Bare rock under the walls, cracked, running out into the hill.
            GeneralPath p = new GeneralPath();
            p.moveTo(x(-17), y(-3.4));
            double[][] line = {{-15.2, -1.6}, {-14.2, -0.2}, {-13.0, 0.4}, {-6, 0.1}, {0, 0.5}, {6, 0.1}, {13.0, 0.4}, {14.4, -0.4}, {15.6, -1.9}, {17.4, -3.4}, {10, -4.4}, {3, -3.7}, {-4, -4.6}, {-11, -3.9}};
            for (double[] q : line) {
                p.lineTo(x(q[0]), y(q[1]));
            }
            p.closePath();
            g.setPaint(new GradientPaint(x(0), y(0.4), new Color(110, 72, 66), x(0), y(-4.4), new Color(60, 38, 48, 0)));
            g.fill(p);
            g.setStroke(new BasicStroke(0.12f * u));
            g.setColor(new Color(30, 18, 30, 110));
            for (int k = 0; k < 17; k++) {
                double q = -14 + 1.75 * k, d = 0.6 + 1.5 * r.nextFloat();
                g.draw(new Line2D.Float(x(q), y(-0.1), x(q + 0.7 * (r.nextFloat() - 0.5)), y(-0.1 - d)));
            }
        }

        private void crenels(double l, double r1, double top, double each) {
            int n = Math.max(2, (int) Math.round((r1 - l) / each));
            double step = (r1 - l) / (n - 0.45);
            for (int k = 0; k < n; k++) {
                g.fill(new Rectangle2D.Double(x(l + k * step), y(top + 0.62), step * 0.55 * u, 0.70 * u));
            }
        }

        /** Courses of stone, a line here and a block there. */
        private void courses(double l, double r1, double low, double top) {
            g.setStroke(new BasicStroke(Math.max(0.5f, 0.05f * u)));
            for (double v = low + 0.55; v < top; v += 0.55) {
                g.setColor(new Color(20, 12, 24, 58));
                g.draw(new Line2D.Float(x(l), y(v), x(r1), y(v)));
                for (double q = l + 1.1 * r.nextFloat(); q < r1 - 0.2; q += 0.9 + 1.2 * r.nextFloat()) {
                    g.draw(new Line2D.Float(x(q), y(v), x(q), y(v - 0.55)));
                }
            }
        }

        private void block(double mid, double low, double wide, double top, boolean crowned) {
            double l = mid - wide / 2, r1 = mid + wide / 2;
            g.setPaint(across(l, r1, stone));
            g.fill(new Rectangle2D.Double(x(l), y(top), wide * u, (top - low) * u));
            courses(l, r1, low, top);
            if (crowned) {
                g.setPaint(across(l - 0.25, r1 + 0.25, stone));
                g.fill(new Rectangle2D.Double(x(l - 0.25), y(top + 0.1), (wide + 0.5) * u, 0.75 * u));
                crenels(l - 0.25, r1 + 0.25, top + 0.1, 0.95);
                g.setColor(new Color(20, 12, 24, 120));
                g.fill(new Rectangle2D.Double(x(l), y(top - 0.65), wide * u, 0.16 * u));
            }
        }

        private void gable(double mid, double low, double wide, double eaves, double top) {
            block(mid, low - 2.5, wide, eaves, false);
            GeneralPath p = new GeneralPath();
            p.moveTo(x(mid - wide / 2 - 0.35), y(eaves - 0.15));
            p.lineTo(x(mid - wide / 2 + 0.5), y(top));
            p.lineTo(x(mid + wide / 2 - 0.5), y(top));
            p.lineTo(x(mid + wide / 2 + 0.35), y(eaves - 0.15));
            p.closePath();
            g.setPaint(new GradientPaint(0, y(top), new Color(158, 84, 68), 0, y(eaves), new Color(66, 34, 50)));
            g.fill(p);
            g.setStroke(new BasicStroke(Math.max(0.5f, 0.06f * u)));
            g.setColor(new Color(30, 14, 28, 90));
            for (int k = 1; k < 5; k++) {
                double v = eaves + (top - eaves) * k / 5;
                g.draw(new Line2D.Float(x(mid - wide / 2 + 0.17 * k - 0.3), y(v), x(mid + wide / 2 - 0.17 * k + 0.3), y(v)));
            }
        }

        private void wall(double l, double r1, double top) {
            // Long and straight: one side of it has no more light than the other.
            g.setPaint(new GradientPaint(0, y(top), new Color(112, 72, 70), 0, y(-0.8), new Color(48, 32, 46)));
            g.fill(new Rectangle2D.Double(x(l), y(top), (r1 - l) * u, (top + 0.9) * u));
            courses(l, r1, -0.6, top);
            g.setColor(new Color(118, 76, 72));
            crenels(l, r1, top, 1.05);
            g.setColor(new Color(22, 13, 26, 130));
            g.fill(new Rectangle2D.Double(x(l), y(top - 0.45), (r1 - l) * u, 0.13 * u));
            for (double q = l + 2; q < r1 - 1; q += 2.3) {
                g.fill(new Rectangle2D.Double(x(q), y(top - 1.7), 0.16 * u, 0.85 * u));
            }
        }

        /** Round, broader at the head on corbels, under a cone or open to the sky ({@code peak} 0). */
        private void tower(double mid, double low, double half, double top, double peak) {
            double l = mid - half, r1 = mid + half, o = half * 0.22;
            g.setPaint(across(l, r1, stone));
            g.fill(new Rectangle2D.Double(x(l), y(top), half * 2 * u, (top - low) * u));
            g.fill(new Ellipse2D.Double(x(l), y(low + half * 0.22), half * 2 * u, half * 0.44 * u));
            courses(l, r1, low, top - 0.8);
            g.setColor(new Color(20, 12, 24, 150));
            for (double q = l; q < r1; q += half * 0.4) {
                g.fill(new Rectangle2D.Double(x(q + half * 0.1), y(top - 0.62), half * 0.18 * u, 0.40 * u));
            }
            g.setPaint(across(l - o, r1 + o, stone));
            g.fill(new Rectangle2D.Double(x(l - o), y(top + 0.25), (half + o) * 2 * u, 0.88 * u));
            crenels(l - o, r1 + o, top + 0.25, half * 0.72);
            if (peak > 0) {
                roof(mid, half + o * 0.4, top + 0.45, peak);
            }
        }

        private void spire(double mid, double low, double half, double top, double peak) {
            tower(mid, low, half, top, peak);
        }

        private void roof(double mid, double half, double low, double peak) {
            GeneralPath p = new GeneralPath();
            p.moveTo(x(mid - half * 1.12), y(low));
            p.quadTo(x(mid - half * 0.42), y(low + (peak - low) * 0.42), x(mid), y(peak));
            p.quadTo(x(mid + half * 0.42), y(low + (peak - low) * 0.42), x(mid + half * 1.12), y(low));
            p.quadTo(x(mid), y(low - half * 0.34), x(mid - half * 1.12), y(low));
            p.closePath();
            g.setPaint(across(mid - half, mid + half, tile));
            g.fill(p);
            java.awt.Shape clip = g.getClip();
            g.clip(p);
            g.setStroke(new BasicStroke(Math.max(0.5f, 0.05f * u)));
            g.setColor(new Color(24, 10, 24, 80));
            for (double v = low; v < peak; v += 0.42) {
                g.draw(new java.awt.geom.QuadCurve2D.Float(x(mid - half * 1.2), y(v), x(mid), y(v - half * 0.34), x(mid + half * 1.2), y(v)));
            }
            g.setClip(clip);
        }

        private void gate() {
            g.setPaint(new GradientPaint(0, y(6.0), new Color(120, 78, 72), 0, y(-1), new Color(60, 40, 52)));
            g.fill(new Rectangle2D.Double(x(-0.8), y(5.9), 2.0 * u, 6.9 * u));
            g.setColor(new Color(124, 80, 74));
            crenels(-0.8, 1.2, 5.9, 0.7);
            GeneralPath arch = new GeneralPath();
            arch.moveTo(x(-0.55), y(-0.9));
            arch.lineTo(x(-0.55), y(1.7));
            arch.quadTo(x(-0.45), y(2.9), x(0.2), y(3.2));
            arch.quadTo(x(0.85), y(2.9), x(0.95), y(1.7));
            arch.lineTo(x(0.95), y(-0.9));
            arch.closePath();
            g.setPaint(new RadialGradientPaint(x(0.2), y(0.2), 3.2f * u, new float[]{0f, 0.5f, 1f},
                    new Color[]{new Color(255, 196, 104), new Color(190, 96, 44), new Color(50, 22, 26)}));
            g.fill(arch);
            // The portcullis half down.
            java.awt.Shape clip = g.getClip();
            g.clip(arch);
            g.setStroke(new BasicStroke(0.11f * u));
            g.setColor(new Color(22, 12, 18));
            for (double q = -0.5; q < 1; q += 0.27) {
                g.draw(new Line2D.Float(x(q), y(3.3), x(q), y(1.55)));
            }
            for (double v = 1.8; v < 3.2; v += 0.36) {
                g.draw(new Line2D.Float(x(-0.6), y(v), x(1.0), y(v)));
            }
            g.setClip(clip);
            lamp(g, x(-0.95), y(2.2), 0.22f * u, 0.34f * u, true);
            lamp(g, x(1.35), y(2.2), 0.22f * u, 0.34f * u, true);
            // The light of the gate on the road, winding down from it.
            GeneralPath road = new GeneralPath();
            road.moveTo(x(-0.5), y(-0.8));
            road.curveTo(x(-1.0), y(-2.2), x(3.4), y(-2.6), x(2.6), y(-4.0));
            road.curveTo(x(2.0), y(-5.2), x(-2.6), y(-5.4), x(-2.2), y(-7.0));
            road.lineTo(x(-0.6), y(-7.0));
            road.curveTo(x(-0.8), y(-5.8), x(4.2), y(-5.6), x(4.3), y(-4.0));
            road.curveTo(x(4.6), y(-2.4), x(0.7), y(-2.2), x(0.9), y(-0.8));
            road.closePath();
            g.setPaint(new GradientPaint(0, y(-0.8), new Color(236, 166, 104, 215), 0, y(-7), new Color(120, 74, 62, 0)));
            g.fill(road);
        }

        private void flag(double mid, double low, double top, Color c, double size) {
            g.setStroke(new BasicStroke((float) Math.max(0.8, 0.12 * u)));
            g.setColor(new Color(34, 20, 30));
            g.draw(new Line2D.Float(x(mid), y(low), x(mid), y(top)));
            GeneralPath p = new GeneralPath();
            double s = 3.6 * size, t = 1.5 * size;
            p.moveTo(x(mid), y(top));
            p.curveTo(x(mid + s * 0.35), y(top + t * 0.30), x(mid + s * 0.6), y(top - t * 0.30), x(mid + s), y(top));
            p.lineTo(x(mid + s * 0.8), y(top - t * 0.5));
            p.lineTo(x(mid + s), y(top - t));
            p.curveTo(x(mid + s * 0.6), y(top - t * 1.30), x(mid + s * 0.35), y(top - t * 0.70), x(mid), y(top - t));
            p.closePath();
            g.setPaint(new LinearGradientPaint(x(mid), 0, x(mid + s), 0, new float[]{0f, 0.35f, 0.65f, 1f},
                    new Color[]{c.darker(), c.brighter(), c.darker(), c}));
            g.fill(p);
        }
    }

    // ---------------------------------------------------------------- the firs

    /** Firs along the near ridge, and a few great ones at either side that frame it all. */
    private void firs(Graphics2D g, float[] ridge) {
        int n = 34;
        float[][] at = new float[n + 7][];
        for (int i = 0; i < n; i++) {
            float x = r.nextFloat(), deep = r.nextFloat();
            // None behind the menu, with its foot sticking out below.
            x = x < 0.5f ? x * 2f * w * MENU_FROM : w * (1f - MENU_FROM) + (x * 2f - 1f) * w * MENU_FROM;
            at[i] = new float[]{x, ridge[Math.min(w, Math.round(x))] + h * (0.004f + 0.05f * deep), h * (0.055f + 0.07f * r.nextFloat()) * (0.8f + 0.6f * deep)};
        }
        for (int i = 0; i < 7; i++) {
            float x = i < 4 ? w * (0.005f + 0.036f * i) : w * (0.995f - 0.040f * (i - 4));
            at[n + i] = new float[]{x, h * (1.02f + 0.02f * r.nextFloat()), h * (0.50f - 0.065f * (i < 4 ? i : i - 4) + 0.05f * r.nextFloat())};
        }
        java.util.Arrays.sort(at, java.util.Comparator.comparingDouble(a -> a[1]));
        for (float[] a : at) {
            fir(g, a[0], a[1], a[2]);
        }
    }

    private void fir(Graphics2D g, float x, float y, float tall) {
        int tiers = Math.max(7, Math.min(30, Math.round(tall / (h * 0.0105f))));
        float broad = tall * (0.19f + 0.05f * r.nextFloat()), side = x < sun ? 1f : -1f;
        GeneralPath body = new GeneralPath(), light = new GeneralPath();
        float[][] ends = new float[tiers * 2][];
        for (int e = -1; e <= 1; e += 2) {
            for (int k = 0; k < tiers; k++) {
                float t = (k + 0.4f) / tiers, reach = broad * (float) Math.pow(t, 0.85) * (0.72f + 0.5f * r.nextFloat());
                ends[(e < 0 ? 0 : tiers) + k] = new float[]{x + e * reach, y - tall + tall * 0.94f * t + reach * 0.34f, y - tall + tall * 0.94f * t};
            }
        }
        body.moveTo(x, y - tall);
        for (int k = 0; k < tiers; k++) {
            branch(body, x, ends[tiers + k], tall / tiers, true);
        }
        body.lineTo(x + tall * 0.022f, y + tall * 0.05f);
        body.lineTo(x - tall * 0.022f, y + tall * 0.05f);
        for (int k = tiers - 1; k >= 0; k--) {
            branch(body, x, ends[k], tall / tiers, false);
        }
        body.closePath();
        // The dark it stands in, so that it does not hang over the slope.
        java.awt.geom.AffineTransform flat = g.getTransform();
        g.translate(x, y + tall * 0.02f);
        g.scale(1.0, 0.22);
        g.setPaint(new RadialGradientPaint(0f, 0f, broad * 1.5f, new float[]{0f, 0.55f, 1f}, new Color[]{new Color(10, 7, 14, 235), new Color(10, 7, 14, 170), new Color(10, 7, 14, 0)}));
        g.fill(new Ellipse2D.Float(-broad * 1.5f, -broad * 1.5f, broad * 3f, broad * 3f));
        g.setTransform(flat);
        g.setPaint(new GradientPaint(0, y - tall, new Color(30, 20, 34), 0, y, new Color(10, 7, 14)));
        g.fill(body);
        // The tips on the side of the sun are edged with its light.
        g.setStroke(new BasicStroke(Math.max(0.6f, tall * 0.0032f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (int k = 0; k < tiers; k++) {
            float[] a = ends[(side > 0 ? tiers : 0) + k];
            float dx = a[0] - x;
            g.setColor(new Color(206, 116, 78, Math.round(96 * Math.max(0f, 1f - (tall > h * 0.2f ? 1.9f : 0.9f) * k / tiers))));
            light.reset();
            light.moveTo(x + dx * 0.45f, a[2] + (a[1] - a[2]) * 0.30f);
            light.quadTo(x + dx * 0.75f, a[2] + (a[1] - a[2]) * 0.55f, a[0], a[1]);
            g.draw(light);
        }
    }

    /** Out along the top of a bough to its tip, and back beneath it over the hanging twigs; or the same the other way round. */
    private void branch(GeneralPath p, float x, float[] end, float gap, boolean out) {
        float dx = end[0] - x, top = end[2], tip = end[1], twig = gap * 0.75f;
        float[][] q = {{x + dx * 0.30f, top + (tip - top) * 0.18f}, {end[0], tip}, {x + dx * 0.80f, tip + twig * 0.35f}, {x + dx * 0.72f, tip + twig * 1.0f},
            {x + dx * 0.55f, tip + twig * 0.35f}, {x + dx * 0.46f, tip + twig * 0.95f}, {x + dx * 0.26f, tip + twig * 0.30f}};
        for (int i = 0; i < q.length; i++) {
            float[] a = q[out ? i : q.length - 1 - i];
            p.lineTo(a[0], a[1]);
        }
    }

    // ------------------------------------------------------------- the clouds

    /**
     * Banks of evening cloud that join onto themselves from side to side,
     * for drifting: warm beneath, where the light still reaches, cold above.
     */
    static BufferedImage clouds(int w, int h, Random r) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        int salt = r.nextInt(1 << 16);
        int[] px = new int[w * h];
        int round = 7;
        float tall = round * (h / (float) w) * 2.6f, step = 0.030f;
        IntStream.range(0, h).parallel().forEach(y -> {
            float v = y / (float) h, band = Math.min(1f, v * 5f) * Math.min(1f, (1f - v) * 4f);
            for (int x = 0; x < w; x++) {
                float a = x / (float) w * round, b = v * tall;
                float d = tile(a, b, round, salt), under = tile(a, b + step * tall, round, salt);
                float want = 0.545f + 0.07f * (1f - v), thick = Math.max(0f, Math.min(1f, (d - want) * 6.5f));
                thick = thick * thick * (3f - 2f * thick) * band;
                if (thick <= 0.004f) {
                    continue;
                }
                float lit = Math.max(0f, Math.min(1f, 0.40f + (d - under) * 5.5f + 0.25f * (v - 0.5f)));
                int cr = Math.round(mix(88f, 255f, lit)), cg = Math.round(mix(66f, 178f, lit)), cb = Math.round(mix(112f, 128f, lit));
                px[y * w + x] = Math.round(150f * thick) << 24 | cr << 16 | cg << 8 | cb;
            }
        });
        img.setRGB(0, 0, w, h, px, 0, w);
        return img;
    }

    /** Noise that comes round again after so many cells. */
    private static float tile(float x, float y, int round, int salt) {
        float s = 0f, a = 0.5f;
        int n = round;
        for (int o = 0; o < 6; o++) {
            int xi = (int) Math.floor(x), yi = (int) Math.floor(y);
            float fx = x - xi, fy = y - yi;
            fx = fx * fx * (3f - 2f * fx);
            fy = fy * fy * (3f - 2f * fy);
            int l = Math.floorMod(xi, n), m = Math.floorMod(xi + 1, n), k = salt + o * 131;
            float top = mix(Chart.hash(l, yi + k), Chart.hash(m, yi + k), fx), low = mix(Chart.hash(l, yi + 1 + k), Chart.hash(m, yi + 1 + k), fx);
            s += a * mix(top, low, fy);
            x *= 2f;
            y *= 2f;
            n *= 2;
            a *= 0.5f;
        }
        return s;
    }

    // --------------------------------------------------------------- helpers

    private static float fbm(float x, float y, int octaves) {
        float s = 0f, a = 0.5f;
        for (int o = 0; o < octaves; o++) {
            s += a * Chart.noise(x + o * 19.7f, y + o * 7.3f);
            x *= 2.1f;
            y *= 2.1f;
            a *= 0.5f;
        }
        return s / (1f - a * 2f);
    }

    private static float mix(float a, float b, float k) {
        return a + (b - a) * k;
    }

    private static float[] rgb(int c) {
        return new float[]{(c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f};
    }

    private static Color alpha(Color c, float a) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.max(0, Math.min(255, Math.round(a * 255f))));
    }

    /** To whole steps of colour, a little up or down by chance, so that no bands show in the sky. */
    private static int dithered(float cr, float cg, float cb, int x, int y) {
        float d = Chart.hash(x, y);
        return 0xFF000000 | step(cr, d) << 16 | step(cg, d) << 8 | step(cb, d);
    }

    private static int step(float v, float d) {
        return Math.max(0, Math.min(255, (int) (v * 255f + d)));
    }
}
