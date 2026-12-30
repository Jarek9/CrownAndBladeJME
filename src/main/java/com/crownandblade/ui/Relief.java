package com.crownandblade.ui;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

/**
 * Makes a flat sign look struck in metal: rounded at its edges, lit from the
 * upper left as everything in the game is, brighter above than below, with a
 * dark rim round it and a shade under it.
 *
 * The sign is painted several times larger than it will be shown and brought
 * down to the very pixels it takes on the screen, so it is as sharp on a 4K
 * screen as on a small one.
 */
final class Relief {

    /** Paints a sign in a box of 64 by 64; {@code grow} thickens every stroke for the rim. */
    interface Sign {
        void draw(Graphics2D g, float grow);
    }

    private Relief() {
    }

    /**
     * @param px   how large it is shown
     * @param ink  the colour of the metal
     * @param edge the rim; {@code grow} how broad, in the units of the box
     */
    static BufferedImage strike(Sign sign, int px, Color ink, Color edge, float grow) {
        px = Math.max(8, px);
        return strike(sign, px, px, px / 64.0, Math.max(3, (int) Math.ceil(160.0 / px)), ink, edge, grow);
    }

    /**
     * The same of any shape.
     *
     * @param unit pixels to one unit the sign is drawn in; strokes of five or so of them take the light best
     * @param fold how many times larger it is painted first
     */
    static BufferedImage strike(Sign sign, int wide, int tall, double unit, int fold, Color ink, Color edge, float grow) {
        int w = wide * fold, h = tall * fold;
        float n = (float) (64 * unit * fold);
        int[] face = painted(sign, w, h, unit * fold, ink, 0f), rim = painted(sign, w, h, unit * fold, edge, grow);
        // How high the metal stands: full in the middle of a stroke, falling to its edge.
        float[] high = new float[w * h];
        for (int i = 0; i < high.length; i++) {
            high[i] = (face[i] >>> 24) / 255f;
        }
        int soft = Math.max(1, Math.round(n * 0.016f));
        high = blurred(blurred(high, w, h, soft), w, h, soft);
        float steep = n * 0.055f;
        float[] r = new float[wide * tall], g = new float[wide * tall], b = new float[wide * tall], a = new float[wide * tall];
        int drop = Math.max(1, Math.round(n * 0.022f));
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int i = y * w + x, to = y / fold * wide + x / fold;
                float fa = (face[i] >>> 24) / 255f, ra = (rim[i] >>> 24) / 255f;
                float sa = x < drop || y < drop ? 0f : (rim[i - drop * w - drop] >>> 24) / 255f * 0.35f;
                float cr = 0f, cg = 0f, cb = 0f, ca = sa;
                // The rim over the shade.
                cr = (rim[i] >> 16 & 255) * ra;
                cg = (rim[i] >> 8 & 255) * ra;
                cb = (rim[i] & 255) * ra;
                ca = ra + ca * (1f - ra);
                if (fa > 0f) {
                    float dx = high[y * w + Math.min(w - 1, x + 1)] - high[y * w + Math.max(0, x - 1)];
                    float dy = high[Math.min(h - 1, y + 1) * w + x] - high[Math.max(0, y - 1) * w + x];
                    float nx = -dx * steep, ny = -dy * steep, nz = 1f, len = (float) Math.sqrt(nx * nx + ny * ny + 1f);
                    float lit = (-0.50f * nx - 0.62f * ny + 0.60f * nz) / len;
                    float down = y / (float) h;
                    float shade = 0.58f + 0.62f * Math.max(0f, lit) + 0.10f * (0.5f - down);
                    float gleam = (float) Math.pow(Math.max(0f, lit), 14) * 70f;
                    // Metal goes warmer as it goes darker.
                    cr = cr * (1f - fa) + Math.min(255f, (face[i] >> 16 & 255) * shade + gleam) * fa;
                    cg = cg * (1f - fa) + Math.min(255f, (face[i] >> 8 & 255) * (shade - 0.05f * down) + gleam) * fa;
                    cb = cb * (1f - fa) + Math.min(255f, (face[i] & 255) * (shade - 0.12f * down) + gleam * 0.8f) * fa;
                    ca = fa + ca * (1f - fa);
                }
                r[to] += cr;
                g[to] += cg;
                b[to] += cb;
                a[to] += ca;
            }
        }
        BufferedImage out = new BufferedImage(wide, tall, BufferedImage.TYPE_INT_ARGB);
        float per = fold * fold;
        for (int i = 0; i < wide * tall; i++) {
            if (a[i] <= 0f) {
                continue;
            }
            out.setRGB(i % wide, i / wide, byteOf(a[i] / per * 255f) << 24 | byteOf(r[i] / a[i]) << 16 | byteOf(g[i] / a[i]) << 8
                    | byteOf(b[i] / a[i]));
        }
        return out;
    }

    /** A picture painted in a box of so many units, brought down smoothly to so many pixels. */
    static BufferedImage fine(int px, double box, java.util.function.Consumer<Graphics2D> paint) {
        px = Math.max(8, px);
        BufferedImage img = new BufferedImage(px, px, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = pen(img, px / box);
        paint.accept(g);
        g.dispose();
        return img;
    }

    private static Graphics2D pen(BufferedImage img, double scale) {
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.scale(scale, scale);
        return g;
    }

    private static int[] painted(Sign sign, int w, int h, double scale, Color colour, float grow) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = pen(img, scale);
        g.setColor(colour);
        sign.draw(g, grow);
        g.dispose();
        return img.getRGB(0, 0, w, h, null, 0, w);
    }

    /** Averaged over a square, first along the rows and then down them. */
    private static float[] blurred(float[] in, int w, int h, int reach) {
        float[] mid = new float[in.length], out = new float[in.length];
        float per = 1f / (reach * 2 + 1);
        for (int pass = 0; pass < 2; pass++) {
            float[] from = pass == 0 ? in : mid, to = pass == 0 ? mid : out;
            int along = pass == 0 ? 1 : w, over = pass == 0 ? w : 1, rows = pass == 0 ? h : w, n = pass == 0 ? w : h;
            for (int row = 0; row < rows; row++) {
                float sum = 0f;
                for (int k = 0; k <= reach && k < n; k++) {
                    sum += from[row * over + k * along];
                }
                for (int k = 0; k < n; k++) {
                    to[row * over + k * along] = sum * per;
                    int in1 = k + reach + 1, out1 = k - reach;
                    sum += (in1 >= n ? 0f : from[row * over + in1 * along]) - (out1 < 0 ? 0f : from[row * over + out1 * along]);
                }
            }
        }
        return out;
    }

    private static int byteOf(float v) {
        return Math.max(0, Math.min(255, Math.round(v)));
    }
}
