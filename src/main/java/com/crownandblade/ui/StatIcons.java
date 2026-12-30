package com.crownandblade.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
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
        HEALTH, LOYALTY, PEOPLE, FOOD, WOOD, WALL, MORALE, HUNGER, GRASS, ARMY, WORK, AGE,
        SHIELD, SWORD, CLOAK, TREE, MOUNTAIN, BOAT, SCROLL, ANVIL, SACK, COIN, PATH, STAR,
        HORN, NOTE, DOOR, BOOK, BACK, PREV, NEXT, BELL
    }

    /** The metal of each: what is of one colour in everybody's mind wears it. */
    private static Color metal(Icon icon) {
        switch (icon) {
            case HEALTH:
                return new Color(232, 92, 74);
            case FOOD:
            case LOYALTY:
            case COIN:
            case STAR:
            case BELL:
            case HORN:
                return new Color(244, 204, 104);
            case WOOD:
            case WALL:
            case BOAT:
            case SACK:
            case DOOR:
                return new Color(206, 156, 100);
            case GRASS:
            case TREE:
                return new Color(156, 200, 104);
            case MORALE:
            case CLOAK:
                return new Color(216, 128, 100);
            case SWORD:
            case ARMY:
            case SHIELD:
            case ANVIL:
            case WORK:
            case MOUNTAIN:
                return new Color(206, 214, 226);
            default:
                return INK;
        }
    }

    private static final Color INK = new Color(246, 234, 206);
    private static final Color EDGE = new Color(20, 14, 10, 210);

    private static final Map<Icon, Map<Integer, com.jme3.texture.Texture2D>> CACHE = new EnumMap<>(Icon.class);

    private StatIcons() {
    }

    /** The icon's texture for showing it so large, pixel for pixel; painted on first use and kept. */
    static synchronized com.jme3.texture.Texture2D texture(Icon icon, float size) {
        return CACHE.computeIfAbsent(icon, i -> new java.util.HashMap<>())
                .computeIfAbsent(Math.round(size), px -> TitleBackdrop.texture(paint(icon, px)));
    }

    static BufferedImage paint(Icon icon, int px) {
        return Relief.strike((g, grow) -> draw(g, icon, grow), px, metal(icon), EDGE, 3.4f);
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
            case SHIELD: {
                GeneralPath sh = new GeneralPath();
                sh.moveTo(10, 10);
                sh.lineTo(54, 10);
                sh.lineTo(54, 30);
                sh.curveTo(54, 46, 42, 54, 32, 58);
                sh.curveTo(22, 54, 10, 46, 10, 30);
                sh.closePath();
                fill(g, sh, grow);
                break;
            }
            case SWORD:
                g.draw(new Line2D.Float(14, 50, 52, 12));
                g.draw(new Line2D.Float(12, 38, 26, 52));
                g.draw(new Line2D.Float(8, 56, 14, 50));
                break;
            case CLOAK: {
                // A cloak hanging from its clasp.
                GeneralPath c = new GeneralPath();
                c.moveTo(26, 8);
                c.lineTo(38, 8);
                c.lineTo(54, 56);
                c.lineTo(10, 56);
                c.closePath();
                fill(g, c, grow);
                break;
            }
            case TREE: {
                GeneralPath t = new GeneralPath();
                t.moveTo(32, 6);
                t.lineTo(54, 44);
                t.lineTo(10, 44);
                t.closePath();
                fill(g, t, grow);
                g.draw(new Line2D.Float(32, 44, 32, 58));
                break;
            }
            case MOUNTAIN: {
                GeneralPath m = new GeneralPath();
                m.moveTo(4, 54);
                m.lineTo(24, 16);
                m.lineTo(34, 32);
                m.lineTo(42, 22);
                m.lineTo(60, 54);
                m.closePath();
                fill(g, m, grow);
                break;
            }
            case BOAT: {
                GeneralPath b = new GeneralPath();
                b.moveTo(4, 34);
                b.lineTo(60, 34);
                b.lineTo(50, 50);
                b.lineTo(14, 50);
                b.closePath();
                fill(g, b, grow);
                g.draw(new Line2D.Float(26, 24, 46, 56));
                break;
            }
            case SCROLL:
                fill(g, new Rectangle2D.Float(14, 12, 36, 40), grow);
                fill(g, new Ellipse2D.Float(8, 6, 48, 12), grow);
                fill(g, new Ellipse2D.Float(8, 46, 48, 12), grow);
                break;
            case ANVIL: {
                GeneralPath a = new GeneralPath();
                a.moveTo(4, 18);
                a.lineTo(58, 18);
                a.lineTo(58, 30);
                a.lineTo(44, 34);
                a.lineTo(44, 44);
                a.lineTo(54, 56);
                a.lineTo(14, 56);
                a.lineTo(24, 44);
                a.lineTo(24, 34);
                a.curveTo(14, 32, 8, 26, 4, 18);
                a.closePath();
                fill(g, a, grow);
                break;
            }
            case SACK: {
                GeneralPath b = new GeneralPath();
                b.moveTo(24, 16);
                b.lineTo(40, 16);
                b.curveTo(58, 28, 58, 58, 32, 58);
                b.curveTo(6, 58, 6, 28, 24, 16);
                b.closePath();
                fill(g, b, grow);
                g.draw(new Line2D.Float(24, 10, 40, 10));
                break;
            }
            case COIN:
                fill(g, new Ellipse2D.Float(8, 8, 48, 48), grow);
                if (grow == 0f) {
                    g.setColor(new Color(90, 66, 30));
                    g.fill(new Rectangle2D.Float(29, 20, 6, 24));
                }
                break;
            case PATH:
                // Footprints leading on.
                for (int k = 0; k < 4; k++) {
                    fill(g, new Ellipse2D.Float(12 + (k % 2) * 18, 44 - k * 12, 12, 14), grow);
                }
                break;
            case STAR: {
                GeneralPath st = new GeneralPath();
                for (int k = 0; k < 10; k++) {
                    double ang = -Math.PI / 2 + k * Math.PI / 5;
                    double rad = k % 2 == 0 ? 28 : 12;
                    float px = (float) (32 + Math.cos(ang) * rad), py = (float) (34 + Math.sin(ang) * rad);
                    if (k == 0) {
                        st.moveTo(px, py);
                    } else {
                        st.lineTo(px, py);
                    }
                }
                st.closePath();
                fill(g, st, grow);
                break;
            }
            case HORN: {
                // A hunting horn, bell to the right.
                GeneralPath h = new GeneralPath();
                h.moveTo(6, 28);
                h.curveTo(20, 30, 36, 24, 50, 10);
                h.lineTo(58, 14);
                h.lineTo(58, 50);
                h.lineTo(50, 54);
                h.curveTo(36, 40, 20, 36, 6, 38);
                h.closePath();
                fill(g, h, grow);
                break;
            }
            case BELL: {
                // A church bell: crown, waisted body flaring to the lip, the
                // clapper showing under it.
                GeneralPath b = new GeneralPath();
                b.moveTo(26, 8);
                b.lineTo(38, 8);
                b.curveTo(48, 10, 48, 24, 48, 32);
                b.curveTo(48, 40, 52, 44, 56, 48);
                b.lineTo(8, 48);
                b.curveTo(12, 44, 16, 40, 16, 32);
                b.curveTo(16, 24, 16, 10, 26, 8);
                b.closePath();
                fill(g, b, grow);
                fill(g, new Ellipse2D.Float(27, 49, 10, 9), grow);
                break;
            }
            case NOTE:
                fill(g, new Ellipse2D.Float(10, 40, 18, 14), grow);
                fill(g, new Ellipse2D.Float(36, 34, 18, 14), grow);
                g.draw(new Line2D.Float(26, 46, 26, 12));
                g.draw(new Line2D.Float(52, 40, 52, 8));
                g.draw(new Line2D.Float(26, 12, 52, 8));
                break;
            case DOOR: {
                // An arched door, ajar.
                GeneralPath d = new GeneralPath();
                d.moveTo(14, 58);
                d.lineTo(14, 26);
                d.curveTo(14, 8, 50, 8, 50, 26);
                d.lineTo(50, 58);
                d.closePath();
                fill(g, d, grow);
                if (grow == 0f) {
                    g.setColor(new Color(60, 44, 30));
                    g.fill(new Ellipse2D.Float(38, 36, 6, 6));
                }
                break;
            }
            case BOOK: {
                GeneralPath b = new GeneralPath();
                b.moveTo(6, 14);
                b.curveTo(18, 8, 26, 10, 32, 16);
                b.curveTo(38, 10, 46, 8, 58, 14);
                b.lineTo(58, 54);
                b.curveTo(46, 48, 38, 50, 32, 56);
                b.curveTo(26, 50, 18, 48, 6, 54);
                b.closePath();
                fill(g, b, grow);
                if (grow == 0f) {
                    g.setColor(new Color(60, 44, 30));
                    g.setStroke(new BasicStroke(2.5f));
                    g.draw(new Line2D.Float(32, 18, 32, 52));
                }
                break;
            }
            case BACK: {
                // A curling arrow, back the way it came.
                g.draw(new java.awt.geom.Arc2D.Float(14, 14, 40, 36, -90, 180, java.awt.geom.Arc2D.OPEN));
                g.draw(new Line2D.Float(34, 50, 14, 50));
                GeneralPath a = new GeneralPath();
                a.moveTo(6, 50);
                a.lineTo(20, 40);
                a.lineTo(20, 60);
                a.closePath();
                fill(g, a, grow);
                break;
            }
            case PREV:
            case NEXT: {
                boolean left = icon == Icon.PREV;
                GeneralPath a = new GeneralPath();
                a.moveTo(left ? 14 : 50, 32);
                a.lineTo(left ? 44 : 20, 10);
                a.lineTo(left ? 44 : 20, 54);
                a.closePath();
                fill(g, a, grow);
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
