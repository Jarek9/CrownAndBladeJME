package com.crownandblade.ui;

import com.crownandblade.core.Campaign;
import com.crownandblade.world.WorldMap;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.stream.IntStream;

/**
 * The campaign map drawn as a chart on old parchment: land shaded by its
 * hills, coasts inked, the sea in washes of blue, the regions ruled off in
 * faded ink. Land not yet reached lies under the paper's own sepia, a
 * "here be dragons" blank; conquered regions carry a gold wash and a little
 * banner. The old map was the raw terrain grid, dark and pixel-blocky.
 */
public final class WorldMapArt {

    private WorldMapArt() {
    }

    public static BufferedImage paint(WorldMap map, Campaign campaign, int size) {
        return paint(map, campaign, size, -1);
    }

    /**
     * The chart, leaving out the marks of one region - its banner, or its
     * name while still open: the world map plants that region's banner
     * itself, falling, after it is won.
     */
    public static BufferedImage paint(WorldMap map, Campaign campaign, int size, int noBanner) {
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        int grid = Campaign.GRID;
        int[] px = new int[size * size];
        Chart land = Chart.whole(map, size);
        boolean[] open = new boolean[grid * grid], won = new boolean[grid * grid];
        for (int i = 0; i < open.length; i++) {
            open[i] = campaign.isUnlocked(i);
            won[i] = campaign.isConquered(i);
        }
        IntStream.range(0, size).parallel().forEach(y -> {
            for (int x = 0; x < size; x++) {
                float u = (x + 0.5f) / size, v = (y + 0.5f) / size;
                int region = Campaign.index(Math.min(grid - 1, (int) (u * grid)), Math.min(grid - 1, (int) (v * grid)));
                px[y * size + x] = aged(land.colour[y * size + x], u, v, open[region], won[region]);
            }
        });
        img.setRGB(0, 0, size, size, px, 0, size);

        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        // Region rules: thin faded ink.
        g.setColor(new Color(70, 48, 24, 105));
        g.setStroke(new BasicStroke(Math.max(1f, size / 700f), BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER,
                10f, new float[]{size / 120f, size / 200f}, 0f));
        for (int i = 1; i < grid; i++) {
            float p = i * size / (float) grid;
            g.draw(new java.awt.geom.Line2D.Float(p, 0, p, size));
            g.draw(new java.awt.geom.Line2D.Float(0, p, size, p));
        }
        // Banners over conquered regions, labels over the open ones.
        g.setStroke(new BasicStroke(Math.max(1f, size / 500f)));
        Font font = Type.face().deriveFont(Font.BOLD | Font.ITALIC, Math.max(9f, size / 58f));
        g.setFont(font);
        float cellPx = size / (float) grid;
        for (int region = 0; region < grid * grid; region++) {
            int col = Campaign.column(region), row = Campaign.row(region);
            float cx = (col + 0.5f) * cellPx, cy = (row + 0.5f) * cellPx;
            if (campaign.isConquered(region)) {
                if (region != noBanner) {
                    banner(g, cx, cy, cellPx);
                }
            } else if (campaign.isUnlocked(region) && region != noBanner) {
                String label = Campaign.label(region);
                java.awt.font.GlyphVector text = font.createGlyphVector(g.getFontRenderContext(), label);
                java.awt.geom.Rectangle2D box = text.getVisualBounds();
                java.awt.Shape name = text.getOutline((float) (cx - box.getCenterX()), (float) (cy - box.getCenterY()));
                // Paper left bare round the letters, so that they read over woods and peaks.
                g.setStroke(new BasicStroke(size / 170f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.setColor(new Color(244, 232, 200, 205));
                g.draw(name);
                g.setColor(new Color(60, 30, 14, 245));
                g.fill(name);
                // What the region holds, as little marks under its name, so
                // the next march can be chosen from the map itself.
                java.util.List<com.crownandblade.world.RegionTraits.Trait> traits =
                        com.crownandblade.world.RegionTraits.of(campaign, region).list();
                float icon = cellPx * 0.16f;
                float iy = cy + font.getSize() * 0.9f + icon * 0.6f;
                float ix0 = cx - (traits.size() - 1) * icon * 0.65f;
                for (int k = 0; k < traits.size(); k++) {
                    mark(g, traits.get(k), ix0 + k * icon * 1.3f, iy, icon);
                }
            }
        }
        frame(g, size, grid);
        g.dispose();
        return img;
    }

    /** The border of the sheet: a dark edge, a scale of light and dark lengths, a line inside it, and a boss at each corner. */
    private static void frame(Graphics2D g, int size, int grid) {
        float broad = size / 60f, edge = broad * 0.42f;
        g.setColor(new Color(52, 32, 18));
        for (int k = 0; k < 4; k++) {
            java.awt.geom.AffineTransform was = g.getTransform();
            g.rotate(k * Math.PI / 2, size / 2.0, size / 2.0);
            g.setColor(new Color(52, 32, 18));
            g.fill(new java.awt.geom.Rectangle2D.Float(0, 0, size, broad));
            int n = grid * 4;
            float from = broad, step = (size - broad * 2) / n;
            for (int i = 0; i < n; i++) {
                g.setColor(i % 2 == 0 ? new Color(226, 206, 156) : new Color(116, 78, 44));
                g.fill(new java.awt.geom.Rectangle2D.Float(from + i * step, edge, step, broad - edge * 1.6f));
            }
            g.setStroke(new BasicStroke(Math.max(1f, size / 700f)));
            g.setColor(new Color(150, 110, 60));
            g.draw(new java.awt.geom.Line2D.Float(edge * 0.6f, edge * 0.6f, size - edge * 0.6f, edge * 0.6f));
            g.setColor(new Color(40, 24, 12));
            g.draw(new java.awt.geom.Line2D.Float(broad, broad, size - broad, broad));
            g.setTransform(was);
        }
        float s = broad * 1.5f;
        for (int k = 0; k < 4; k++) {
            float x = (k & 1) == 0 ? broad * 0.56f : size - broad * 0.56f, y = k < 2 ? broad * 0.56f : size - broad * 0.56f;
            g.setPaint(new java.awt.RadialGradientPaint(x - s * 0.14f, y - s * 0.16f, s * 0.62f, new float[]{0f, 0.45f, 1f},
                    new Color[]{new Color(250, 226, 160), new Color(196, 148, 70), new Color(74, 46, 20)}));
            g.fill(new java.awt.geom.Ellipse2D.Float(x - s / 2, y - s / 2, s, s));
        }
    }

    /** The land's colour on old paper, and by what is known of it. */
    private static int aged(int c, float u, float v, boolean known, boolean won) {
        float r = (c >> 16 & 255) / 255f, g = (c >> 8 & 255) / 255f, b = (c & 255) / 255f;
        // Paper: a warm tone through everything, its fibres, stains, and the creases it was folded along.
        float fibre = Chart.noise(u * 520f, v * 70f) * 0.5f + Chart.noise(u * 70f + 9f, v * 520f) * 0.5f;
        float stain = Chart.noise(u * 9f + 3f, v * 9f) * 0.6f + Chart.noise(u * 23f, v * 23f + 5f) * 0.4f;
        float paper = 0.945f + 0.05f * fibre + 0.03f * Chart.noise(u * 400f, v * 400f) + 0.10f * (stain - 0.5f);
        paper += crease(u - 1f / 3f) + crease(u - 2f / 3f) + crease(v - 0.5f);
        r = (r * 0.78f + 0.20f) * paper;
        g = (g * 0.78f + 0.17f) * paper;
        b = (b * 0.78f + 0.10f) * paper;
        if (!known) {
            // Unknown land: the chart is there but faded to sepia, as if
            // copied from travellers' tales - coasts and hills, no colour.
            float lum = (r + g + b) / 3f;
            float sr = 0.30f + lum * 0.72f, sg = 0.24f + lum * 0.62f, sb = 0.14f + lum * 0.45f;
            // ...and half lost under the bare paper.
            r = (r * 0.2f + sr * 0.8f) * 0.6f + 0.80f * paper * 0.4f;
            g = (g * 0.2f + sg * 0.8f) * 0.6f + 0.70f * paper * 0.4f;
            b = (b * 0.2f + sb * 0.8f) * 0.6f + 0.52f * paper * 0.4f;
        } else if (won) {
            r = r * 0.8f + 0.95f * 0.2f;
            g = g * 0.8f + 0.78f * 0.2f;
            b = b * 0.8f + 0.35f * 0.2f;
        }
        // Darker toward the edges of the sheet, as old paper goes.
        float edge = Math.min(Math.min(u, 1f - u), Math.min(v, 1f - v));
        float burn = 1f - 0.35f * (1f - Math.min(1f, edge / (0.06f + 0.04f * stain)));
        return 0xFF000000 | to255(r * burn) << 16 | to255(g * burn) << 8 | to255(b * burn);
    }

    /** A fold: a dark hollow with light caught along one lip. */
    private static float crease(float off) {
        float d = off * 600f;
        return Math.abs(d) > 4f ? 0f : -0.10f * (float) Math.exp(-d * d * 1.6f) + 0.05f * (float) Math.exp(-(d - 1.4f) * (d - 1.4f) * 1.6f);
    }

    /**
     * The weather layer's mask, the same size as the chart: red for open
     * water (half in the shallows by a coast), green for land not yet
     * reached, feathered across region borders so the mist fades out.
     */
    public static BufferedImage paintMask(WorldMap map, Campaign campaign, int size) {
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        int grid = Campaign.GRID;
        boolean[] unknown = new boolean[grid * grid];
        for (int i = 0; i < unknown.length; i++) {
            unknown[i] = !campaign.isUnlocked(i);
        }
        Chart land = Chart.whole(map, size);
        int[] px = new int[size * size];
        IntStream.range(0, size).parallel().forEach(y -> {
            for (int x = 0; x < size; x++) {
                float u = (x + 0.5f) / size, v = (y + 0.5f) / size;
                float water = !land.water(x, y) ? 0f : land.shore(x, y) < 4.5f * size / 756f ? 0.5f : 1f;
                // Feathered: the share of nearby samples that fall on unknown ground.
                float fog = 0f;
                float reach = 0.22f / grid;
                for (int k = 0; k < 9; k++) {
                    float su = clamp01(u + ((k % 3) - 1) * reach), sv = clamp01(v + ((k / 3) - 1) * reach);
                    int cx = Math.min(grid - 1, (int) (su * grid)), cy = Math.min(grid - 1, (int) (sv * grid));
                    if (unknown[Campaign.index(cx, cy)]) {
                        fog += 1f / 9f;
                    }
                }
                px[y * size + x] = 0xFF000000 | (to255(water) << 16) | (to255(fog) << 8);
            }
        });
        img.setRGB(0, 0, size, size, px, 0, size);
        return img;
    }

    /**
     * A trait drawn as a cartographer would: an ink sign in a small disc,
     * green-gold for a blessing and rust-red for a curse.
     */
    /** One trait's mark alone, as on the chart, for the region card. */
    static BufferedImage traitIcon(com.crownandblade.world.RegionTraits.Trait t, int px) {
        BufferedImage img = new BufferedImage(px, px, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        mark(g, t, px * 0.5f, px * 0.5f, px * 0.86f);
        g.dispose();
        return img;
    }

    /**
     * One region drawn alone and close, in full colour, as the region card
     * shows it: the same chart, sampled finer, so a coast or a range of hills
     * can be made out before the march.
     */
    static BufferedImage regionPreview(WorldMap map, Campaign campaign, int region, int px) {
        int grid = Campaign.GRID;
        int size = px * grid;
        int x0 = Campaign.column(region) * px, y0 = Campaign.row(region) * px;
        BufferedImage img = new BufferedImage(px, px, BufferedImage.TYPE_INT_ARGB);
        Chart land = Chart.window(map, size, x0, y0, px);
        boolean known = campaign.isUnlocked(region), won = campaign.isConquered(region);
        int[] all = new int[px * px];
        for (int y = 0; y < px; y++) {
            for (int x = 0; x < px; x++) {
                // The paper's grain is the chart's, not twelve times as coarse.
                float u = 0.2f + 0.6f * x / px, v = 0.2f + 0.6f * y / px;
                all[y * px + x] = aged(land.colour[y * px + x], u + 0.11f, v + 0.07f, known, won);
            }
        }
        img.setRGB(0, 0, px, px, all, 0, px);
        Graphics2D g = img.createGraphics();
        float rim = Math.max(2f, px / 90f);
        g.setStroke(new BasicStroke(rim));
        g.setColor(new Color(60, 36, 16, 240));
        g.draw(new java.awt.geom.Rectangle2D.Float(rim / 2, rim / 2, px - rim, px - rim));
        g.setStroke(new BasicStroke(rim * 0.45f));
        g.setColor(new Color(196, 152, 82, 235));
        g.draw(new java.awt.geom.Rectangle2D.Float(rim * 1.2f, rim * 1.2f, px - rim * 2.4f, px - rim * 2.4f));
        g.dispose();
        return img;
    }

    private static void mark(Graphics2D g, com.crownandblade.world.RegionTraits.Trait t, float x, float y, float size) {
        float r = size * 0.5f;
        g.setColor(t.blessing ? new Color(214, 200, 120, 210) : new Color(196, 110, 86, 210));
        g.fill(new java.awt.geom.Ellipse2D.Float(x - r, y - r, size, size));
        g.setColor(new Color(60, 36, 16, 235));
        g.setStroke(new BasicStroke(Math.max(1f, size * 0.09f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new java.awt.geom.Ellipse2D.Float(x - r, y - r, size, size));
        float u = size * 0.28f;
        switch (t) {
            case FERTILE:
                // An ear of wheat.
                g.draw(new java.awt.geom.Line2D.Float(x, y + u * 1.3f, x, y - u * 1.2f));
                for (int k = 0; k < 3; k++) {
                    float yy = y - u * 0.9f + k * u * 0.7f;
                    g.draw(new java.awt.geom.Line2D.Float(x, yy + u * 0.3f, x - u * 0.6f, yy));
                    g.draw(new java.awt.geom.Line2D.Float(x, yy + u * 0.3f, x + u * 0.6f, yy));
                }
                break;
            case IRON:
                // An anvil.
                g.fill(new java.awt.geom.Rectangle2D.Float(x - u * 1.2f, y - u * 0.6f, u * 2.2f, u * 0.6f));
                g.fill(new java.awt.geom.Rectangle2D.Float(x - u * 0.4f, y, u * 0.8f, u * 0.6f));
                g.fill(new java.awt.geom.Rectangle2D.Float(x - u * 0.9f, y + u * 0.6f, u * 1.8f, u * 0.4f));
                break;
            case GAME:
                // Antlers.
                g.draw(new java.awt.geom.Line2D.Float(x - u * 0.3f, y + u, x - u, y - u));
                g.draw(new java.awt.geom.Line2D.Float(x + u * 0.3f, y + u, x + u, y - u));
                g.draw(new java.awt.geom.Line2D.Float(x - u * 0.7f, y - u * 0.2f, x - u * 1.2f, y - u * 0.4f));
                g.draw(new java.awt.geom.Line2D.Float(x + u * 0.7f, y - u * 0.2f, x + u * 1.2f, y - u * 0.4f));
                break;
            case LEAN:
                // Stones.
                for (int k = 0; k < 3; k++) {
                    float sx = x + (k - 1) * u * 0.8f, sy = y + (k == 1 ? -u * 0.4f : u * 0.3f);
                    g.fill(new java.awt.geom.Ellipse2D.Float(sx - u * 0.35f, sy - u * 0.28f, u * 0.7f, u * 0.56f));
                }
                break;
            case WOLVES:
                // A paw: four toes and a pad.
                g.fill(new java.awt.geom.Ellipse2D.Float(x - u * 0.6f, y - u * 0.1f, u * 1.2f, u * 1.0f));
                for (int k = 0; k < 4; k++) {
                    float tx = x + (k - 1.5f) * u * 0.55f, ty = y - u * (k == 0 || k == 3 ? 0.55f : 0.9f);
                    g.fill(new java.awt.geom.Ellipse2D.Float(tx - u * 0.22f, ty - u * 0.22f, u * 0.44f, u * 0.44f));
                }
                break;
            case OUTLAWS:
                // Crossed daggers.
                g.draw(new java.awt.geom.Line2D.Float(x - u, y - u, x + u, y + u));
                g.draw(new java.awt.geom.Line2D.Float(x + u, y - u, x - u, y + u));
                g.draw(new java.awt.geom.Line2D.Float(x - u * 0.9f, y + u * 0.4f, x - u * 0.4f, y + u * 0.9f));
                g.draw(new java.awt.geom.Line2D.Float(x + u * 0.9f, y + u * 0.4f, x + u * 0.4f, y + u * 0.9f));
                break;
            case WET:
                // Rain drops.
                for (int k = 0; k < 3; k++) {
                    float dx = x + (k - 1) * u * 0.8f, dy = y + (k == 1 ? u * 0.3f : -u * 0.2f);
                    g.draw(new java.awt.geom.Line2D.Float(dx + u * 0.2f, dy - u * 0.6f, dx - u * 0.15f, dy + u * 0.4f));
                }
                break;
            case HARSH:
            default:
                // A snowflake.
                for (int k = 0; k < 3; k++) {
                    double a = k * Math.PI / 3;
                    float ax = (float) Math.cos(a) * u * 1.2f, ay = (float) Math.sin(a) * u * 1.2f;
                    g.draw(new java.awt.geom.Line2D.Float(x - ax, y - ay, x + ax, y + ay));
                }
                break;
        }
    }

    /** A small gold pennant on a staff: this region is yours. */
    /**
     * One region's banner alone on a clear square, drawn as on the chart.
     *
     * @param cell the square's side, in pixels: one region
     * @param chart the side of the whole chart it belongs to, for the line width
     */
    static BufferedImage bannerImage(int cell, int chart) {
        BufferedImage img = new BufferedImage(cell, cell, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setStroke(new BasicStroke(Math.max(1f, chart / 500f)));
        banner(g, cell * 0.5f, cell * 0.5f, cell);
        g.dispose();
        return img;
    }

    /** A pennant in the wind on a staff with a gilt knob, and the staff's shadow on the paper. */
    private static void banner(Graphics2D g, float cx, float cy, float cell) {
        float s = cell * 0.022f, x = cx - 6 * s, foot = cy + 10 * s, top = cy - 13 * s;
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setStroke(new BasicStroke(1.3f * s, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(40, 24, 10, 90));
        g.draw(new java.awt.geom.Line2D.Float(x, foot, x + 11 * s, foot - 4 * s));
        g.setColor(new Color(40, 24, 10));
        g.draw(new java.awt.geom.Line2D.Float(x, foot, x, top));
        g.setStroke(new BasicStroke(0.5f * s));
        g.setColor(new Color(170, 122, 70));
        g.draw(new java.awt.geom.Line2D.Float(x - 0.25f * s, foot, x - 0.25f * s, top));
        java.awt.geom.GeneralPath p = new java.awt.geom.GeneralPath();
        p.moveTo(x, cy - 12 * s);
        p.curveTo(x + 5 * s, cy - 14 * s, x + 9 * s, cy - 9 * s, x + 16 * s, cy - 11 * s);
        p.lineTo(x + 12.5f * s, cy - 7.6f * s);
        p.lineTo(x + 16 * s, cy - 4 * s);
        p.curveTo(x + 9 * s, cy - 2 * s, x + 5 * s, cy - 6.5f * s, x, cy - 4 * s);
        p.closePath();
        // Folds: light where the cloth turns to it.
        g.setPaint(new java.awt.LinearGradientPaint(x, 0, x + 16 * s, 0, new float[]{0f, 0.28f, 0.55f, 0.8f, 1f},
                new Color[]{new Color(196, 148, 44), new Color(248, 212, 104), new Color(184, 132, 38), new Color(240, 200, 92), new Color(200, 150, 50)}));
        g.fill(p);
        g.setStroke(new BasicStroke(0.8f * s, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(84, 52, 16));
        g.draw(p);
        // A crown on it.
        java.awt.geom.GeneralPath c = new java.awt.geom.GeneralPath();
        float kx = x + 6.2f * s, ky = cy - 6.4f * s, q = 0.95f * s;
        c.moveTo(kx - 2.4f * q, ky);
        c.lineTo(kx - 2.6f * q, ky - 3.0f * q);
        c.lineTo(kx - 1.2f * q, ky - 1.6f * q);
        c.lineTo(kx, ky - 3.6f * q);
        c.lineTo(kx + 1.2f * q, ky - 1.6f * q);
        c.lineTo(kx + 2.6f * q, ky - 3.0f * q);
        c.lineTo(kx + 2.4f * q, ky);
        c.closePath();
        g.setColor(new Color(120, 28, 20));
        g.fill(c);
        g.setColor(new Color(250, 214, 116));
        g.fill(new java.awt.geom.Ellipse2D.Float(x - 1.3f * s, top - 1.8f * s, 2.6f * s, 2.6f * s));
        g.setStroke(new BasicStroke(0.4f * s));
        g.setColor(new Color(84, 52, 16));
        g.draw(new java.awt.geom.Ellipse2D.Float(x - 1.3f * s, top - 1.8f * s, 2.6f * s, 2.6f * s));
    }

    private static float clamp01(float v) {
        return v < 0f ? 0f : (v > 0.9999f ? 0.9999f : v);
    }

    private static int to255(float v) {
        int i = Math.round(v * 255f);
        return i < 0 ? 0 : (i > 255 ? 255 : i);
    }
}
