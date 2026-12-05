package com.crownandblade.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.Line2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.EnumMap;
import java.util.Map;

/**
 * Pictograms for the gauges on the selection card, in the same pale ink and
 * dark edge as the command dock's icons, so the card and the dock read as one
 * set. A heart for health, a crown for loyalty, a sheaf for food: the bar
 * beside each is recognised by its picture before its word.
 */
final class StatIcons {

    enum Icon {
        HEALTH, LOYALTY, PEOPLE, FOOD, WOOD, WALL, MORALE, HUNGER, GRASS, ARMY, WORK, AGE
    }

    static final int TEX = 48;
    private static final Color INK = new Color(246, 234, 206);
    private static final Color EDGE = new Color(20, 14, 10, 210);

    private static final Map<Icon, com.jme3.texture.Texture2D> CACHE = new EnumMap<>(Icon.class);

    private StatIcons() {
    }

    /** The icon's texture, painted on first use and kept. */
    static synchronized com.jme3.texture.Texture2D texture(Icon icon) {
        return CACHE.computeIfAbsent(icon, i -> TitleBackdrop.texture(paint(i)));
    }

    static BufferedImage paint(Icon icon) {
        BufferedImage img = new BufferedImage(TEX, TEX, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.scale(TEX / 64.0, TEX / 64.0);
        for (int pass = 0; pass < 2; pass++) {
            boolean edge = pass == 0;
            g.setColor(edge ? EDGE : INK);
            draw(g, icon, edge ? 3.4f : 0f);
        }
        g.dispose();
        return img;
    }

    private static void draw(Graphics2D g, Icon icon, float grow) {
        g.setStroke(new BasicStroke(5f + grow, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        switch (icon) {
            case HEALTH: {
                GeneralPath h = new GeneralPath();
                h.moveTo(32, 56);
                h.curveTo(4, 36, 6, 10, 20, 10);
                h.curveTo(27, 10, 31, 15, 32, 20);
                h.curveTo(33, 15, 37, 10, 44, 10);
                h.curveTo(58, 10, 60, 36, 32, 56);
                h.closePath();
                fill(g, h, grow);
                break;
            }
            case LOYALTY: {
                // A crown: three points over a band.
                GeneralPath c = new GeneralPath();
                c.moveTo(8, 48);
                c.lineTo(8, 18);
                c.lineTo(20, 32);
                c.lineTo(32, 12);
                c.lineTo(44, 32);
                c.lineTo(56, 18);
                c.lineTo(56, 48);
                c.closePath();
                fill(g, c, grow);
                fill(g, new Rectangle2D.Float(8, 50, 48, 6), grow);
                break;
            }
            case PEOPLE:
                // Two heads and shoulders, one behind the other.
                fill(g, new Ellipse2D.Float(30, 10, 16, 16), grow);
                fill(g, new Ellipse2D.Float(26, 28, 26, 30), grow);
                fill(g, new Ellipse2D.Float(14, 16, 16, 16), grow);
                fill(g, new Ellipse2D.Float(8, 34, 28, 30), grow);
                break;
            case FOOD:
                // A sheaf: stalks fanning up from a tie.
                for (int k = -2; k <= 2; k++) {
                    g.draw(new Line2D.Float(32, 56, 32 + k * 8, 18));
                    fill(g, new Ellipse2D.Float(28 + k * 8, 8, 8, 14), grow);
                }
                g.draw(new Line2D.Float(22, 40, 42, 40));
                break;
            case WOOD:
                // Three logs stacked, ends showing.
                for (int k = 0; k < 3; k++) {
                    float x = k == 2 ? 20 : 8 + k * 24, y = k == 2 ? 14 : 34;
                    fill(g, new Ellipse2D.Float(x, y, 22, 22), grow);
                }
                break;
            case WALL:
                // A palisade of sharpened stakes.
                for (int k = 0; k < 4; k++) {
                    GeneralPath p = new GeneralPath();
                    float x = 6 + k * 13;
                    p.moveTo(x, 56);
                    p.lineTo(x, 22);
                    p.lineTo(x + 5.5f, 10);
                    p.lineTo(x + 11, 22);
                    p.lineTo(x + 11, 56);
                    p.closePath();
                    fill(g, p, grow);
                }
                break;
            case MORALE: {
                // A pennant on its staff.
                g.draw(new Line2D.Float(14, 8, 14, 58));
                GeneralPath f = new GeneralPath();
                f.moveTo(16, 10);
                f.lineTo(56, 20);
                f.lineTo(16, 32);
                f.closePath();
                fill(g, f, grow);
                break;
            }
            case HUNGER: {
                // A bowl.
                GeneralPath b = new GeneralPath();
                b.moveTo(6, 28);
                b.lineTo(58, 28);
                b.curveTo(58, 48, 46, 56, 32, 56);
                b.curveTo(18, 56, 6, 48, 6, 28);
                b.closePath();
                fill(g, b, grow);
                g.draw(new Line2D.Float(40, 24, 54, 8));
                break;
            }
            case GRASS:
                for (int k = 0; k < 5; k++) {
                    float x = 10 + k * 11;
                    g.draw(new Line2D.Float(x, 56, x + (k - 2) * 3, 18 + (k % 2) * 10));
                }
                break;
            case ARMY:
                // Two crossed swords.
                g.draw(new Line2D.Float(12, 52, 50, 10));
                g.draw(new Line2D.Float(52, 52, 14, 10));
                g.draw(new Line2D.Float(8, 40, 22, 54));
                g.draw(new Line2D.Float(42, 54, 56, 40));
                break;
            case WORK: {
                // A hammer.
                g.draw(new Line2D.Float(18, 56, 38, 28));
                GeneralPath h = new GeneralPath();
                h.moveTo(26, 18);
                h.lineTo(44, 6);
                h.lineTo(58, 26);
                h.lineTo(40, 38);
                h.closePath();
                fill(g, h, grow);
                break;
            }
            case AGE:
            default:
                // An hourglass.
                GeneralPath a = new GeneralPath();
                a.moveTo(14, 8);
                a.lineTo(50, 8);
                a.lineTo(34, 32);
                a.lineTo(50, 56);
                a.lineTo(14, 56);
                a.lineTo(30, 32);
                a.closePath();
                fill(g, a, grow);
                break;
        }
    }

    private static void fill(Graphics2D g, java.awt.Shape s, float grow) {
        g.fill(s);
        if (grow > 0f) {
            g.draw(s);
        }
    }
}
