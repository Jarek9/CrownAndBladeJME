package com.crownandblade.ui;

import com.crownandblade.core.Campaign;
import com.crownandblade.world.WorldMap;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Polygon;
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
        IntStream.range(0, size).parallel().forEach(y -> {
            for (int x = 0; x < size; x++) {
                px[y * size + x] = texel(map, campaign, x, y, size, grid);
            }
        });
        img.setRGB(0, 0, size, size, px, 0, size);

        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        // Region rules: thin faded ink.
        g.setColor(new Color(70, 48, 24, 90));
        g.setStroke(new BasicStroke(Math.max(1f, size / 700f), BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER,
                10f, new float[]{size / 120f, size / 200f}, 0f));
        for (int i = 1; i < grid; i++) {
            int p = i * size / grid;
            g.drawLine(p, 0, p, size);
            g.drawLine(0, p, size, p);
        }
        // Banners over conquered regions, labels over the open ones.
        g.setStroke(new BasicStroke(Math.max(1f, size / 500f)));
        Font font = new Font(Font.SERIF, Font.BOLD | Font.ITALIC, Math.max(9, size / 64));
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
                int tw = g.getFontMetrics().stringWidth(label);
                g.setColor(new Color(250, 240, 210, 160));
                g.drawString(label, cx - tw / 2f + 1, cy + font.getSize() / 3f + 1);
                g.setColor(new Color(60, 36, 16, 230));
                g.drawString(label, cx - tw / 2f, cy + font.getSize() / 3f);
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
        // A worn frame round the whole chart.
        g.setStroke(new BasicStroke(size / 90f));
        g.setColor(new Color(60, 38, 20));
        g.drawRect(0, 0, size - 1, size - 1);
        g.setStroke(new BasicStroke(Math.max(1f, size / 400f)));
        g.setColor(new Color(150, 110, 60));
        int inset = Math.round(size / 60f);
        g.drawRect(inset, inset, size - 1 - 2 * inset, size - 1 - 2 * inset);
        g.dispose();
        return img;
    }

    private static int texel(WorldMap map, Campaign campaign, int x, int y, int size, int grid) {
        float u = (x + 0.5f) / size, v = (y + 0.5f) / size;
        // Lookup wanders a little, so terrain borders are hand-drawn, not stepped.
        float ju = u + (noise(u * 90f, v * 90f) - 0.5f) * 0.004f;
        float jv = v + (noise(u * 90f + 31f, v * 90f + 7f) - 0.5f) * 0.004f;
        WorldMap.Terrain t = map.terrainAt(clamp01(ju), clamp01(jv));
        boolean water = t == WorldMap.Terrain.DEEP || t == WorldMap.Terrain.WATER;
        float r = t.r / 255f, g = t.g / 255f, b = t.b / 255f;
        if (!water) {
            // Hill shading from the height field, light from the north-west.
            float e = 1f / size * 2f;
            float hx = map.heightAt(clamp01(u + e), v) - map.heightAt(clamp01(u - e), v);
            float hy = map.heightAt(u, clamp01(v + e)) - map.heightAt(u, clamp01(v - e));
            // Gentler than it was: at full strength every small rise drew a
            // line and the chart read as crumpled paper rather than hills.
            // Unknown land is copied from travellers' tales: its hills are
            // sketched, not surveyed, so it takes only a hint of shading.
            int cell = Campaign.index(Math.min(grid - 1, (int) (u * grid)), Math.min(grid - 1, (int) (v * grid)));
            float relief = campaign.isUnlocked(cell) ? 4.5f : 1.6f;
            float shade = 1f - (hx + hy) * relief;
            shade = Math.max(0.72f, Math.min(1.25f, shade));
            r *= shade;
            g *= shade;
            b *= shade;
            // Inked coast: dark where the sea is a step away.
            float step = 1.3f / size;
            boolean coast = isWater(map, u + step, v) || isWater(map, u - step, v)
                    || isWater(map, u, v + step) || isWater(map, u, v - step);
            if (coast) {
                r = r * 0.35f + 0.22f * 0.65f;
                g = g * 0.35f + 0.16f * 0.65f;
                b = b * 0.35f + 0.10f * 0.65f;
            }
        } else {
            // Washes of blue, paler in the shallows along the coast.
            float step = 4f / size;
            boolean shallow = !isWater(map, u + step, v) || !isWater(map, u - step, v)
                    || !isWater(map, u, v + step) || !isWater(map, u, v - step);
            float wave = 0.5f + 0.5f * (float) Math.sin((u + v) * 220f + noise(u * 30f, v * 30f) * 6f);
            r = shallow ? 0.42f : 0.27f + 0.03f * wave;
            g = shallow ? 0.58f : 0.42f + 0.03f * wave;
            b = shallow ? 0.66f : 0.58f + 0.03f * wave;
        }
        // Paper: a warm tone through everything and a faint grain.
        float paper = 0.95f + 0.04f * noise(u * 400f, v * 400f) + 0.05f * (noise(u * 12f, v * 12f) - 0.5f);
        r = (r * 0.78f + 0.20f) * paper;
        g = (g * 0.78f + 0.17f) * paper;
        b = (b * 0.78f + 0.10f) * paper;

        int region = Campaign.index(Math.min(grid - 1, (int) (u * grid)), Math.min(grid - 1, (int) (v * grid)));
        if (!campaign.isUnlocked(region)) {
            // Unknown land: the chart is there but faded to sepia, as if
            // copied from travellers' tales - coasts and hills, no colour.
            float lum = (r + g + b) / 3f;
            float sr = 0.30f + lum * 0.72f, sg = 0.24f + lum * 0.62f, sb = 0.14f + lum * 0.45f;
            // ...and half lost under the bare paper.
            r = (r * 0.2f + sr * 0.8f) * 0.6f + 0.80f * paper * 0.4f;
            g = (g * 0.2f + sg * 0.8f) * 0.6f + 0.70f * paper * 0.4f;
            b = (b * 0.2f + sb * 0.8f) * 0.6f + 0.52f * paper * 0.4f;
        } else if (campaign.isConquered(region)) {
            r = r * 0.8f + 0.95f * 0.2f;
            g = g * 0.8f + 0.78f * 0.2f;
            b = b * 0.8f + 0.35f * 0.2f;
        }
        // Darker toward the edges of the sheet, as old paper goes.
        float edge = Math.min(Math.min(u, 1f - u), Math.min(v, 1f - v));
        float burn = 1f - 0.35f * (1f - Math.min(1f, edge / 0.08f));
        r *= burn;
        g *= burn;
        b *= burn;
        return 0xFF000000 | (to255(r) << 16) | (to255(g) << 8) | to255(b);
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
        int[] px = new int[size * size];
        IntStream.range(0, size).parallel().forEach(y -> {
            for (int x = 0; x < size; x++) {
                float u = (x + 0.5f) / size, v = (y + 0.5f) / size;
                float water = 0f;
                if (isWater(map, u, v)) {
                    float step = 4f / size;
                    boolean shallow = !isWater(map, u + step, v) || !isWater(map, u - step, v)
                            || !isWater(map, u, v + step) || !isWater(map, u, v - step);
                    water = shallow ? 0.5f : 1f;
                }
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

    private static boolean isWater(WorldMap map, float u, float v) {
        WorldMap.Terrain t = map.terrainAt(clamp01(u), clamp01(v));
        return t == WorldMap.Terrain.DEEP || t == WorldMap.Terrain.WATER;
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
        int[] all = new int[px * px];
        IntStream.range(0, px).parallel().forEach(y -> {
            for (int x = 0; x < px; x++) {
                all[y * px + x] = texel(map, campaign, x0 + x, y0 + y, size, grid);
            }
        });
        img.setRGB(0, 0, px, px, all, 0, px);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(60, 36, 16, 230));
        g.setStroke(new BasicStroke(2f));
        g.drawRect(1, 1, px - 3, px - 3);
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

    private static void banner(Graphics2D g, float cx, float cy, float cell) {
        float s = cell * 0.022f;
        g.setColor(new Color(50, 30, 12));
        g.drawLine(Math.round(cx - 6 * s), Math.round(cy + 10 * s), Math.round(cx - 6 * s), Math.round(cy - 12 * s));
        Polygon p = new Polygon();
        p.addPoint(Math.round(cx - 6 * s), Math.round(cy - 12 * s));
        p.addPoint(Math.round(cx + 9 * s), Math.round(cy - 8 * s));
        p.addPoint(Math.round(cx - 6 * s), Math.round(cy - 3 * s));
        g.setColor(new Color(214, 170, 60));
        g.fillPolygon(p);
        g.setColor(new Color(90, 60, 20));
        g.drawPolygon(p);
    }

    private static float clamp01(float v) {
        return v < 0f ? 0f : (v > 0.9999f ? 0.9999f : v);
    }

    private static int to255(float v) {
        int i = Math.round(v * 255f);
        return i < 0 ? 0 : (i > 255 ? 255 : i);
    }

    private static float noise(float x, float y) {
        int xi = (int) Math.floor(x), yi = (int) Math.floor(y);
        float fx = x - xi, fy = y - yi;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        float a = hash(xi, yi), b = hash(xi + 1, yi), c = hash(xi, yi + 1), d = hash(xi + 1, yi + 1);
        return (a + (b - a) * fx) + ((c + (d - c) * fx) - (a + (b - a) * fx)) * fy;
    }

    private static float hash(int x, int y) {
        int h = x * 374761393 + y * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xFFFFFF) / (float) 0xFFFFFF;
    }
}
