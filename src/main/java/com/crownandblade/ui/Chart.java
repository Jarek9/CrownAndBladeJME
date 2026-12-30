package com.crownandblade.ui;

import com.crownandblade.world.WorldMap;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.Line2D;
import java.awt.image.BufferedImage;
import java.util.stream.IntStream;

/**
 * The world as a cartographer draws it: washes of colour under a pen. Peaks
 * with their one side in shade, rounded hills, woods tree by tree, lines
 * running along the coasts out into the water, waves on the open sea.
 *
 * Only the land itself: who holds what, and what is not yet known, is laid
 * over it by {@link WorldMapArt}. That changes with every region won, the
 * land never, so the last sheet drawn is kept.
 */
final class Chart {

    /** The sheet, or a window of it: colours, what each spot is, and how far it is from the coast in pixels. */
    final int w, h;
    final int[] colour;
    private final WorldMap.Terrain[] kind;
    private final float[] high, coast;
    private final int margin, gw, gh;
    /** The whole sheet's side; this window's corner on it; and pixels to one on a full HD screen. */
    private final int size, x0, y0;
    private final float unit;

    private static final Color PEN = new Color(58, 38, 22);

    private static Chart kept;
    private static float keptMark;

    /** The whole sheet; the last one drawn is given again. */
    static synchronized Chart whole(WorldMap map, int size) {
        float mark = map.heightAt(0.371f, 0.413f) * 31f + map.waterLine();
        if (kept == null || kept.size != size || keptMark != mark) {
            kept = new Chart(map, size, 0, 0, size, size, size / 756f, true);
            keptMark = mark;
        }
        return kept;
    }

    /** A part of a sheet of that size, seen close. */
    static Chart window(WorldMap map, int size, int x0, int y0, int side) {
        return new Chart(map, size, x0, y0, side, side, Math.max(0.8f, side / 308f), false);
    }

    private Chart(WorldMap map, int size, int x0, int y0, int w, int h, float unit, boolean ornaments) {
        this.size = size;
        this.x0 = x0;
        this.y0 = y0;
        this.w = w;
        this.h = h;
        this.unit = unit;
        margin = Math.round(18 * unit);
        gw = w + margin * 2;
        gh = h + margin * 2;
        kind = new WorldMap.Terrain[gw * gh];
        high = new float[gw * gh];
        coast = new float[gw * gh];
        survey(map);
        measure();
        colour = new int[w * h];
        wash();
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        img.setRGB(0, 0, w, h, colour, 0, w);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        waves(g);
        signs(g);
        if (ornaments) {
            ornaments(g);
        }
        g.dispose();
        img.getRGB(0, 0, w, h, colour, 0, w);
    }

    // -------------------------------------------------------------- the land

    private void survey(WorldMap map) {
        IntStream.range(0, gh).parallel().forEach(j -> {
            for (int i = 0; i < gw; i++) {
                float u = (x0 + i - margin + 0.5f) / size, v = (y0 + j - margin + 0.5f) / size;
                // Lookup wanders a little, so borders are hand-drawn, not stepped.
                float ju = in(u + (noise(u * 90f, v * 90f) - 0.5f) * 0.004f), jv = in(v + (noise(u * 90f + 31f, v * 90f + 7f) - 0.5f) * 0.004f);
                high[j * gw + i] = map.heightAt(ju, jv);
                kind[j * gw + i] = map.terrainAt(ju, jv);
            }
        });
    }

    private static boolean wet(WorldMap.Terrain t) {
        return t == WorldMap.Terrain.DEEP || t == WorldMap.Terrain.WATER;
    }

    /** How far every spot is from the nearest one of the other sort, by two sweeps over the sheet. */
    private void measure() {
        float far = 1e6f, d1 = 1f, d2 = 1.4142f;
        java.util.Arrays.fill(coast, far);
        for (int j = 0; j < gh; j++) {
            for (int i = 0; i < gw; i++) {
                int at = j * gw + i;
                boolean here = wet(kind[at]);
                if (i > 0 && wet(kind[at - 1]) != here || i + 1 < gw && wet(kind[at + 1]) != here
                        || j > 0 && wet(kind[at - gw]) != here || j + 1 < gh && wet(kind[at + gw]) != here) {
                    coast[at] = 0.5f;
                }
            }
        }
        for (int j = 0; j < gh; j++) {
            for (int i = 0; i < gw; i++) {
                int at = j * gw + i;
                float d = coast[at];
                d = i > 0 ? Math.min(d, coast[at - 1] + d1) : d;
                if (j > 0) {
                    d = Math.min(d, coast[at - gw] + d1);
                    d = i > 0 ? Math.min(d, coast[at - gw - 1] + d2) : d;
                    d = i + 1 < gw ? Math.min(d, coast[at - gw + 1] + d2) : d;
                }
                coast[at] = d;
            }
        }
        for (int j = gh - 1; j >= 0; j--) {
            for (int i = gw - 1; i >= 0; i--) {
                int at = j * gw + i;
                float d = coast[at];
                d = i + 1 < gw ? Math.min(d, coast[at + 1] + d1) : d;
                if (j + 1 < gh) {
                    d = Math.min(d, coast[at + gw] + d1);
                    d = i + 1 < gw ? Math.min(d, coast[at + gw + 1] + d2) : d;
                    d = i > 0 ? Math.min(d, coast[at + gw - 1] + d2) : d;
                }
                coast[at] = d;
            }
        }
    }

    /** Whether there is water at a spot of the sheet, and how far off the coast is, in pixels. */
    boolean water(int x, int y) {
        return wet(kind[(y + margin) * gw + x + margin]);
    }

    float shore(int x, int y) {
        return coast[(y + margin) * gw + x + margin];
    }

    /** Colours as a brush lays them: terrain running a little into terrain, light over the slopes, ink along the coast. */
    private void wash() {
        int soft = Math.max(1, Math.round(1.4f * unit));
        // Heights fall by so much over a pixel of a full HD sheet.
        float steep = size / 756f * 4.2f;
        IntStream.range(0, h).parallel().forEach(y -> {
            for (int x = 0; x < w; x++) {
                int at = (y + margin) * gw + x + margin;
                WorldMap.Terrain t = kind[at];
                float d = coast[at], r = 0f, g = 0f, b = 0f;
                float u = (x0 + x) / unit, v = (y0 + y) / unit;
                if (wet(t)) {
                    float deep = Math.min(1f, d / (22f * unit)), swell = noise(u * 0.05f, v * 0.09f) - 0.5f;
                    float dark = t == WorldMap.Terrain.DEEP ? 1f : 0.55f;
                    r = mix(0.47f, 0.24f, deep * dark) + 0.03f * swell;
                    g = mix(0.62f, 0.38f, deep * dark) + 0.04f * swell;
                    b = mix(0.67f, 0.55f, deep * dark) + 0.05f * swell;
                    // Lines along the coast, each fainter than the last.
                    float ink = 0f;
                    for (int k = 0; k < 4; k++) {
                        float line = (2.6f + 3.1f * k + 0.35f * k * k) * unit;
                        ink = Math.max(ink, Math.max(0f, 1f - Math.abs(d - line) / (0.62f * unit)) * (0.44f - 0.09f * k));
                    }
                    r = mix(r, 0.13f, ink);
                    g = mix(g, 0.23f, ink);
                    b = mix(b, 0.34f, ink);
                } else {
                    int n = 0;
                    for (int q = -1; q <= 1; q++) {
                        for (int p = -1; p <= 1; p++) {
                            WorldMap.Terrain o = kind[at + q * soft * gw + p * soft];
                            if (!wet(o)) {
                                r += o.r;
                                g += o.g;
                                b += o.b;
                                n++;
                            }
                        }
                    }
                    // Paint lies thicker here than there.
                    float pigment = 1f + 0.16f * (noise(u * 0.13f, v * 0.13f) - 0.5f) + 0.10f * (noise(u * 0.51f, v * 0.51f) - 0.5f);
                    r = r / n / 255f * pigment;
                    g = g / n / 255f * pigment;
                    b = b / n / 255f * pigment;
                    int a = Math.max(1, Math.round(2f * unit)), c = Math.max(2, Math.round(6f * unit));
                    float near = (high[at + a] - high[at - a] + high[at + a * gw] - high[at - a * gw]) / a;
                    float broad = (high[at + c] - high[at - c] + high[at + c * gw] - high[at - c * gw]) / c;
                    float shade = 1f - (near * 0.55f + broad * 1.0f) * steep;
                    shade = Math.max(0.70f, Math.min(1.28f, shade));
                    r *= shade;
                    g *= shade;
                    b *= shade;
                }
                // The coast itself, in ink.
                float line = wet(t) ? 0f : Math.max(0f, Math.min(1f, 1.15f * unit + 0.5f - d));
                r = mix(r, 0.21f, line * 0.78f);
                g = mix(g, 0.14f, line * 0.78f);
                b = mix(b, 0.08f, line * 0.78f);
                colour[y * w + x] = 0xFF000000 | to255(r) << 16 | to255(g) << 8 | to255(b);
            }
        });
    }

    // --------------------------------------------------------------- the pen

    private WorldMap.Terrain at(float x, float y) {
        int i = Math.max(0, Math.min(gw - 1, Math.round(x) + margin)), j = Math.max(0, Math.min(gh - 1, Math.round(y) + margin));
        return kind[j * gw + i];
    }

    private float off(float x, float y) {
        int i = Math.max(0, Math.min(gw - 1, Math.round(x) + margin)), j = Math.max(0, Math.min(gh - 1, Math.round(y) + margin));
        return coast[j * gw + i];
    }

    private static BasicStroke pen(float broad) {
        return new BasicStroke(broad, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    }

    /** Little waves by twos and threes, away from the lines of the coast. */
    private void waves(Graphics2D g) {
        float pitch = 25f * unit;
        g.setStroke(pen(0.75f * unit));
        g.setColor(new Color(24, 52, 82, 120));
        each(pitch, (cx, cy, dice, n) -> {
            if (dice > 0.55f || !wet(at(cx, cy)) || off(cx, cy) < 17f * unit) {
                return;
            }
            for (int k = 0; k < 2 + n % 2; k++) {
                float x = cx + (k - 1) * 3.4f * unit, y = cy + (k % 2) * 2.6f * unit, s = 2.6f * unit;
                GeneralPath p = new GeneralPath();
                p.moveTo(x - s, y);
                p.quadTo(x - s * 0.5f, y - s * 0.75f, x, y);
                p.quadTo(x + s * 0.5f, y - s * 0.75f, x + s, y);
                g.draw(p);
            }
        });
    }

    private interface Spot {
        void at(float x, float y, float dice, int n);
    }

    /** Spots scattered over the sheet about so far apart, from the top down; the same ones for any window on it. */
    private void each(float pitch, Spot spot) {
        int from = (int) Math.floor((y0 - margin) / pitch), to = (int) Math.ceil((y0 + h + margin) / pitch);
        int left = (int) Math.floor((x0 - margin) / pitch), right = (int) Math.ceil((x0 + w + margin) / pitch);
        for (int j = from; j <= to; j++) {
            for (int i = left; i <= right; i++) {
                float x = (i + ((j & 1) == 0 ? 0f : 0.5f) + 0.7f * (hash(i, j) - 0.5f)) * pitch - x0;
                float y = (j + 0.6f * (hash(i + 77, j) - 0.5f)) * pitch - y0;
                spot.at(x, y, hash(i, j + 191), (int) (hash(i + 13, j + 29) * 1000));
            }
        }
    }

    private void signs(Graphics2D g) {
        // Meadows first, a tuft here and there; then woods, hills and mountains, each over what lies behind it.
        g.setStroke(pen(0.65f * unit));
        each(13f * unit, (x, y, dice, n) -> {
            if (dice < 0.34f && at(x, y) == WorldMap.Terrain.PLAINS && off(x, y) > 5f * unit) {
                g.setColor(new Color(52, 78, 36, 130));
                for (int k = -1; k <= 1; k++) {
                    g.draw(new Line2D.Float(x + k * 1.1f * unit, y, x + k * 1.9f * unit, y - (k == 0 ? 2.8f : 2.0f) * unit));
                }
            }
        });
        each(5.2f * unit, (x, y, dice, n) -> {
            if (dice < 0.86f && at(x, y) == WorldMap.Terrain.FOREST && off(x, y) > 3.5f * unit) {
                tree(g, x, y, (0.85f + 0.4f * dice) * unit, n);
            }
        });
        each(10f * unit, (x, y, dice, n) -> {
            if (dice < 0.74f && at(x, y) == WorldMap.Terrain.HILLS && off(x, y) > 5f * unit) {
                hill(g, x, y, (0.8f + 0.45f * dice) * unit);
            }
        });
        each(8.4f * unit, (x, y, dice, n) -> {
            WorldMap.Terrain t = at(x, y);
            if (dice < 0.88f && (t == WorldMap.Terrain.MOUNTAIN || t == WorldMap.Terrain.SNOW) && off(x, y) > 4f * unit) {
                boolean snow = t == WorldMap.Terrain.SNOW;
                peak(g, x, y, ((snow ? 1.35f : 0.95f) + 0.40f * dice) * unit, snow, n);
            }
        });
    }

    private void tree(Graphics2D g, float x, float y, float s, int n) {
        g.setStroke(pen(0.55f * s));
        if (n % 5 < 2) {
            // A fir: two skirts and a point.
            GeneralPath p = new GeneralPath();
            p.moveTo(x, y - 5.6f * s);
            p.lineTo(x + 1.5f * s, y - 2.9f * s);
            p.lineTo(x + 0.9f * s, y - 2.9f * s);
            p.lineTo(x + 2.0f * s, y - 0.6f * s);
            p.lineTo(x - 2.0f * s, y - 0.6f * s);
            p.lineTo(x - 0.9f * s, y - 2.9f * s);
            p.lineTo(x - 1.5f * s, y - 2.9f * s);
            p.closePath();
            g.setColor(new Color(44 + n % 14, 78 + n % 18, 46));
            g.fill(p);
            g.setColor(new Color(24, 38, 20, 190));
            g.draw(p);
            g.draw(new Line2D.Float(x, y - 0.6f * s, x, y + 0.5f * s));
            return;
        }
        g.setColor(new Color(24, 34, 18, 70));
        g.fill(new Ellipse2D.Float(x - 1.6f * s, y - 0.5f * s, 4.4f * s, 1.5f * s));
        g.setColor(new Color(40, 28, 16, 210));
        g.draw(new Line2D.Float(x, y - 1.2f * s, x, y + 0.4f * s));
        g.setColor(new Color(58 + n % 22, 96 + n % 24, 48 + n % 10));
        Ellipse2D crown = new Ellipse2D.Float(x - 2.1f * s, y - 5f * s, 4.2f * s, 4.2f * s);
        g.fill(crown);
        g.setColor(new Color(140, 172, 92, 150));
        g.fill(new Ellipse2D.Float(x - 1.5f * s, y - 4.6f * s, 1.9f * s, 1.7f * s));
        g.setColor(new Color(26, 42, 20, 185));
        g.draw(crown);
    }

    private void hill(Graphics2D g, float x, float y, float s) {
        GeneralPath p = new GeneralPath();
        p.moveTo(x - 5f * s, y);
        p.curveTo(x - 3.4f * s, y - 5f * s, x + 1.8f * s, y - 5.4f * s, x + 5.2f * s, y);
        g.setPaint(new java.awt.GradientPaint(x - 4f * s, y - 4f * s, new Color(196, 184, 126, 215), x + 5f * s, y, new Color(98, 88, 56, 170)));
        g.fill(p);
        g.setStroke(pen(0.75f * s));
        g.setColor(new Color(PEN.getRed(), PEN.getGreen(), PEN.getBlue(), 200));
        g.draw(p);
        // Hatching down the side away from the light.
        g.setStroke(pen(0.45f * s));
        g.setColor(new Color(PEN.getRed(), PEN.getGreen(), PEN.getBlue(), 150));
        for (int k = 0; k < 4; k++) {
            float q = x + (1.2f + 0.85f * k) * s, top = y - (3.7f - 0.85f * k) * s;
            g.draw(new Line2D.Float(q, top, q + 0.7f * s, top + (1.9f - 0.3f * k) * s));
        }
    }

    private void peak(Graphics2D g, float x, float y, float s, boolean snow, int n) {
        float lean = (n % 7 - 3) * 0.22f * s, top = y - (8.6f + n % 4 * 0.7f) * s, l = x - 5.2f * s, r = x + 5.6f * s, tx = x + lean;
        float mx = x + lean * 0.3f + 0.8f * s, my = y - 3.4f * s;
        GeneralPath light = new GeneralPath(), dark = new GeneralPath(), line = new GeneralPath();
        light.moveTo(l, y);
        light.lineTo(l + 2.5f * s, y - 3.5f * s);
        light.lineTo(tx - 1.5f * s, top + 2.5f * s);
        light.lineTo(tx, top);
        light.lineTo(tx + 0.5f * s, top + 2.8f * s);
        light.lineTo(mx, my);
        light.lineTo(mx - 0.9f * s, y);
        light.closePath();
        dark.moveTo(tx, top);
        dark.lineTo(tx + 0.5f * s, top + 2.8f * s);
        dark.lineTo(mx, my);
        dark.lineTo(mx - 0.9f * s, y);
        dark.lineTo(r, y);
        dark.lineTo(r - 2.3f * s, y - 2.9f * s);
        dark.lineTo(tx + 1.9f * s, top + 2.9f * s);
        dark.closePath();
        g.setColor(new Color(202, 192, 174));
        g.fill(light);
        g.setColor(new Color(112, 100, 92));
        g.fill(dark);
        if (snow || n % 3 == 0) {
            float low = snow ? 4.6f : 2.8f;
            GeneralPath cap = new GeneralPath();
            cap.moveTo(tx, top);
            cap.lineTo(tx - 0.52f * low * s, top + low * 0.92f * s);
            cap.lineTo(tx - 0.20f * low * s, top + low * 0.66f * s);
            cap.lineTo(tx + 0.10f * low * s, top + low * s);
            cap.lineTo(tx + 0.34f * low * s, top + low * 0.68f * s);
            cap.lineTo(tx + 0.58f * low * s, top + low * 0.88f * s);
            cap.closePath();
            g.setColor(new Color(246, 246, 246));
            g.fill(cap);
        }
        g.setStroke(pen(0.42f * s));
        g.setColor(new Color(PEN.getRed(), PEN.getGreen(), PEN.getBlue(), 150));
        for (int k = 0; k < 4; k++) {
            float q = 0.30f + 0.17f * k, hx = tx + (r - tx) * q * 0.72f, hy = top + (y - top) * q;
            g.draw(new Line2D.Float(hx, hy, hx + 0.5f * s, hy + 2.1f * s));
        }
        line.moveTo(l, y);
        line.lineTo(l + 2.5f * s, y - 3.5f * s);
        line.lineTo(tx - 1.5f * s, top + 2.5f * s);
        line.lineTo(tx, top);
        line.lineTo(tx + 1.9f * s, top + 2.9f * s);
        line.lineTo(r - 2.3f * s, y - 2.9f * s);
        line.lineTo(r, y);
        g.setStroke(pen(0.80f * s));
        g.setColor(new Color(PEN.getRed(), PEN.getGreen(), PEN.getBlue(), 225));
        g.draw(line);
    }

    // --------------------------------------------------------- the ornaments

    /** A compass rose on the broadest water, a ship and a beast of the deep on the next broadest. */
    private void ornaments(Graphics2D g) {
        float[][] at = new float[3][];
        for (int k = 0; k < at.length; k++) {
            float best = 0f;
            for (int y = Math.round(40 * unit); y < h - 40 * unit; y += 3) {
                for (int x = Math.round(40 * unit); x < w - 40 * unit; x += 3) {
                    if (!water(x, y)) {
                        continue;
                    }
                    float d = Math.min(shore(x, y), 60f * unit);
                    for (int q = 0; q < k; q++) {
                        d = Math.min(d, (float) Math.hypot(at[q][0] - x, at[q][1] - y) - 60f * unit);
                    }
                    if (d > best) {
                        best = d;
                        at[k] = new float[]{x, y, d};
                    }
                }
            }
            if (at[k] == null || best < 14f * unit) {
                return;
            }
            float s = Math.min(best * 0.86f, 34f * unit);
            if (k == 0) {
                rose(g, at[k][0], at[k][1], s);
            } else if (k == 1) {
                ship(g, at[k][0], at[k][1], s * 0.75f);
            } else {
                serpent(g, at[k][0], at[k][1], s * 0.75f);
            }
        }
    }

    private void rose(Graphics2D g, float x, float y, float s) {
        g.setStroke(pen(Math.max(0.6f, s * 0.022f)));
        g.setColor(new Color(236, 222, 184, 120));
        g.fill(new Ellipse2D.Float(x - s * 0.62f, y - s * 0.62f, s * 1.24f, s * 1.24f));
        g.setColor(new Color(58, 38, 22, 210));
        g.draw(new Ellipse2D.Float(x - s * 0.62f, y - s * 0.62f, s * 1.24f, s * 1.24f));
        g.draw(new Ellipse2D.Float(x - s * 0.54f, y - s * 0.54f, s * 1.08f, s * 1.08f));
        for (int k = 0; k < 32; k++) {
            double a = k * Math.PI / 16;
            float c = (float) Math.cos(a), n = (float) Math.sin(a);
            g.draw(new Line2D.Float(x + c * s * 0.54f, y + n * s * 0.54f, x + c * s * 0.62f, y + n * s * 0.62f));
        }
        // Eight points, the four between first; each half light and half dark.
        for (int k = 7; k >= 0; k--) {
            int of = k < 4 ? k * 2 : (k - 4) * 2 + 1;
            double a = of * Math.PI / 4 - Math.PI / 2;
            float r = (of % 2 == 0 ? 1f : 0.60f) * s, in = 0.17f * s;
            for (int e = -1; e <= 1; e += 2) {
                double b = a + e * Math.PI / 4;
                GeneralPath p = new GeneralPath();
                p.moveTo(x, y);
                p.lineTo(x + Math.cos(a) * r, y + Math.sin(a) * r);
                p.lineTo(x + Math.cos(b) * in, y + Math.sin(b) * in);
                p.closePath();
                g.setColor(e < 0 ? new Color(238, 224, 186) : of % 2 == 0 ? new Color(134, 38, 26) : new Color(84, 60, 36));
                g.fill(p);
                g.setColor(new Color(58, 38, 22, 230));
                g.draw(p);
            }
        }
        // North has its flower.
        GeneralPath f = new GeneralPath();
        float t = y - s * 1.02f, u = s * 0.10f;
        f.moveTo(x, t - 2.6f * u);
        f.quadTo(x + 1.1f * u, t - 1.2f * u, x, t);
        f.quadTo(x - 1.1f * u, t - 1.2f * u, x, t - 2.6f * u);
        for (int e = -1; e <= 1; e += 2) {
            f.moveTo(x, t - 0.2f * u);
            f.curveTo(x + e * 0.8f * u, t - 1.6f * u, x + e * 2.0f * u, t - 1.9f * u, x + e * 1.9f * u, t - 0.8f * u);
            f.curveTo(x + e * 1.5f * u, t - 1.2f * u, x + e * 0.9f * u, t - 0.6f * u, x, t - 0.2f * u);
        }
        g.setColor(new Color(134, 38, 26));
        g.fill(f);
    }

    /** A cog under sail: clinkered hull, castles fore and aft, one square sail. */
    private void ship(Graphics2D g, float x, float y, float s) {
        Color ink = new Color(48, 30, 18, 235);
        float line = Math.max(0.6f, s * 0.035f);
        g.setStroke(pen(line));
        GeneralPath hull = new GeneralPath();
        hull.moveTo(x - 0.95f * s, y - 0.10f * s);
        hull.quadTo(x - 0.72f * s, y + 0.42f * s, x - 0.30f * s, y + 0.44f * s);
        hull.lineTo(x + 0.42f * s, y + 0.44f * s);
        hull.quadTo(x + 0.84f * s, y + 0.36f * s, x + 0.98f * s, y - 0.18f * s);
        hull.quadTo(x, y + 0.22f * s, x - 0.95f * s, y - 0.10f * s);
        hull.closePath();
        g.setColor(new Color(134, 88, 48));
        g.fill(hull);
        g.setColor(ink);
        g.draw(hull);
        g.setStroke(pen(line * 0.55f));
        for (int k = 1; k < 3; k++) {
            GeneralPath p = new GeneralPath();
            p.moveTo(x - (0.88f - 0.12f * k) * s, y + 0.11f * k * s);
            p.quadTo(x, y + (0.14f + 0.12f * k) * s, x + (0.92f - 0.08f * k) * s, y + 0.07f * k * s);
            g.draw(p);
        }
        g.setStroke(pen(line));
        g.draw(new Line2D.Float(x, y + 0.08f * s, x, y - 1.16f * s));
        GeneralPath sail = new GeneralPath();
        sail.moveTo(x - 0.52f * s, y - 1.0f * s);
        sail.lineTo(x + 0.46f * s, y - 1.0f * s);
        sail.quadTo(x + 0.80f * s, y - 0.56f * s, x + 0.52f * s, y - 0.20f * s);
        sail.quadTo(x + 0.02f * s, y - 0.10f * s, x - 0.50f * s, y - 0.20f * s);
        sail.quadTo(x - 0.26f * s, y - 0.60f * s, x - 0.52f * s, y - 1.0f * s);
        sail.closePath();
        g.setColor(new Color(240, 228, 196));
        g.fill(sail);
        java.awt.Shape clip = g.getClip();
        g.clip(sail);
        g.setColor(new Color(150, 44, 30));
        g.setStroke(new BasicStroke(0.15f * s));
        for (int k = 0; k < 3; k++) {
            float q = x + (-0.30f + 0.34f * k) * s;
            g.draw(new java.awt.geom.QuadCurve2D.Float(q, y - 1.05f * s, q + 0.22f * s, y - 0.6f * s, q + 0.02f * s, y - 0.1f * s));
        }
        g.setClip(clip);
        g.setStroke(pen(line));
        g.setColor(ink);
        g.draw(sail);
        g.setStroke(pen(line * 0.5f));
        g.draw(new Line2D.Float(x, y - 1.14f * s, x - 0.90f * s, y - 0.10f * s));
        g.draw(new Line2D.Float(x, y - 1.14f * s, x + 0.94f * s, y - 0.16f * s));
        GeneralPath flag = new GeneralPath();
        flag.moveTo(x, y - 1.18f * s);
        flag.lineTo(x + 0.40f * s, y - 1.10f * s);
        flag.lineTo(x, y - 1.02f * s);
        flag.closePath();
        g.setColor(new Color(150, 44, 30));
        g.fill(flag);
    }

    /** Three coils out of the water, a neck and a head with a crest. */
    private void serpent(Graphics2D g, float x, float y, float s) {
        Color skin = new Color(78, 116, 86), ink = new Color(30, 40, 30, 235);
        float line = Math.max(0.6f, s * 0.030f);
        for (int k = 0; k < 3; k++) {
            float r = (0.34f - 0.05f * k) * s, cx = x + (0.05f + 0.56f * k) * s;
            java.awt.geom.Arc2D arc = new java.awt.geom.Arc2D.Float(cx - r, y - r * 1.15f, r * 2, r * 2.3f, 0, 180, java.awt.geom.Arc2D.OPEN);
            g.setStroke(new BasicStroke((0.24f - 0.05f * k) * s, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
            g.setColor(ink);
            g.draw(arc);
            g.setStroke(new BasicStroke((0.24f - 0.05f * k) * s - line * 2, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
            g.setColor(skin);
            g.draw(arc);
            g.setStroke(pen(line * 0.8f));
            g.setColor(new Color(176, 192, 128));
            g.draw(new java.awt.geom.Arc2D.Float(cx - r * 0.86f, y - r * 1.0f, r * 1.72f, r * 2f, 15, 150, java.awt.geom.Arc2D.OPEN));
        }
        GeneralPath neck = new GeneralPath();
        neck.moveTo(x - 0.62f * s, y);
        neck.curveTo(x - 0.94f * s, y - 0.55f * s, x - 0.34f * s, y - 0.72f * s, x - 0.62f * s, y - 1.0f * s);
        g.setStroke(new BasicStroke(0.22f * s, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
        g.setColor(ink);
        g.draw(neck);
        g.setStroke(new BasicStroke(0.22f * s - line * 2, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
        g.setColor(skin);
        g.draw(neck);
        GeneralPath head = new GeneralPath();
        head.moveTo(x - 0.46f * s, y - 1.12f * s);
        head.quadTo(x - 0.72f * s, y - 1.26f * s, x - 1.12f * s, y - 0.98f * s);
        head.lineTo(x - 0.86f * s, y - 0.98f * s);
        head.lineTo(x - 1.06f * s, y - 0.86f * s);
        head.quadTo(x - 0.70f * s, y - 0.84f * s, x - 0.50f * s, y - 0.94f * s);
        head.closePath();
        g.fill(head);
        g.setStroke(pen(line));
        g.setColor(ink);
        g.draw(head);
        g.fill(new Ellipse2D.Float(x - 0.76f * s, y - 1.11f * s, 0.07f * s, 0.07f * s));
        g.setStroke(pen(line * 0.8f));
        g.setColor(new Color(224, 234, 232, 200));
        for (int k = 0; k < 7; k++) {
            float q = x + (-0.80f + 0.30f * k) * s;
            g.draw(new java.awt.geom.QuadCurve2D.Float(q, y + 0.03f * s, q + 0.10f * s, y - 0.06f * s, q + 0.22f * s, y + 0.03f * s));
        }
    }

    // --------------------------------------------------------------- helpers

    private static float mix(float a, float b, float k) {
        return a + (b - a) * k;
    }

    private static float in(float v) {
        return v < 0f ? 0f : Math.min(v, 0.9999f);
    }

    private static int to255(float v) {
        return Math.max(0, Math.min(255, Math.round(v * 255f)));
    }

    static float noise(float x, float y) {
        int xi = (int) Math.floor(x), yi = (int) Math.floor(y);
        float fx = x - xi, fy = y - yi;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        float a = hash(xi, yi), b = hash(xi + 1, yi), c = hash(xi, yi + 1), d = hash(xi + 1, yi + 1);
        return a + (b - a) * fx + (c + (d - c) * fx - a - (b - a) * fx) * fy;
    }

    static float hash(int x, int y) {
        int h = x * 374761393 + y * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xFFFFFF) / (float) 0xFFFFFF;
    }
}
