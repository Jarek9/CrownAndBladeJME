package com.crownandblade.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.Line2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;

/**
 * A small pictogram for every order on the command dock, drawn once at
 * start-up: pale ink with a dark edge, so it reads on the dark wooden
 * buttons in every theme. The picture says what the order does before the
 * word is read - the way the old strategy games' icon bars worked.
 */
final class CommandIcons {

    private static final Color INK = new Color(246, 234, 206);
    private static final Color EDGE = new Color(20, 14, 10, 200);

    private CommandIcons() {
    }

    /** @param px how large it is shown, so that it is painted pixel for pixel */
    static BufferedImage paint(CommandBar.Command c, int px) {
        return Relief.strike((g, grow) -> draw(g, c, grow), px, metal(c), EDGE, 3.2f);
    }

    private static Color metal(CommandBar.Command c) {
        switch (c) {
            case FOOD:
            case PROMOTE:
            case TRADE:
                return new Color(244, 204, 104);
            case ARMS:
            case NEUTRAL:
                return new Color(206, 214, 226);
            case AGGRESSIVE:
                return new Color(236, 118, 92);
            case PASSIVE:
                return new Color(160, 202, 112);
            case HOLD:
                return new Color(222, 134, 104);
            default:
                return INK;
        }
    }

    /** One glyph; {@code grow} thickens every stroke and fill for the edge pass. */
    private static void draw(Graphics2D g, CommandBar.Command c, float grow) {
        float w = 4.5f + grow;
        g.setStroke(new BasicStroke(w, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        switch (c) {
            case CAMP: {
                // A tent with its door flap open.
                GeneralPath t = new GeneralPath();
                t.moveTo(8, 52);
                t.lineTo(32, 12);
                t.lineTo(56, 52);
                t.closePath();
                fill(g, t, grow);
                g.setColor(grow == 0f ? new Color(60, 44, 30) : EDGE);
                GeneralPath door = new GeneralPath();
                door.moveTo(32, 26);
                door.lineTo(24, 52);
                door.lineTo(40, 52);
                door.closePath();
                if (grow == 0f) {
                    g.fill(door);
                }
                break;
            }
            case RECRUIT:
                // A man, and a plus beside him.
                g.fill(new Ellipse2D.Float(14 - grow / 2, 10 - grow / 2, 14 + grow, 14 + grow));
                g.draw(new Line2D.Float(21, 26, 21, 42));
                g.draw(new Line2D.Float(21, 42, 14, 56));
                g.draw(new Line2D.Float(21, 42, 28, 56));
                g.draw(new Line2D.Float(11, 32, 31, 32));
                g.draw(new Line2D.Float(48, 22, 48, 42));
                g.draw(new Line2D.Float(38, 32, 58, 32));
                break;
            case FOOD:
                // A sheaf of grain, bound in the middle.
                for (int k = -1; k <= 1; k++) {
                    g.draw(new Line2D.Float(32 + k * 2, 56, 32 + k * 11, 22));
                    fill(g, new Ellipse2D.Float(32 + k * 11 - 5, 8, 10, 17), grow);
                }
                g.draw(new Line2D.Float(23, 42, 41, 42));
                break;
            case ARMS:
                // A sword over a round shield.
                g.draw(new Ellipse2D.Float(18, 20, 28, 28));
                g.draw(new Line2D.Float(12, 54, 50, 12));
                g.draw(new Line2D.Float(16, 42, 26, 52));
                break;
            case TRADE:
                // A balance with two pans.
                g.draw(new Line2D.Float(32, 10, 32, 54));
                g.draw(new Line2D.Float(22, 54, 42, 54));
                g.draw(new Line2D.Float(10, 18, 54, 18));
                g.draw(new Line2D.Float(10, 18, 6, 34));
                g.draw(new Line2D.Float(10, 18, 16, 34));
                g.draw(new Line2D.Float(54, 18, 48, 34));
                g.draw(new Line2D.Float(54, 18, 60, 34));
                g.draw(new Line2D.Float(5, 35, 17, 35));
                g.draw(new Line2D.Float(47, 35, 59, 35));
                break;
            case PIGEON: {
                // A bird in flight, wings up.
                GeneralPath b = new GeneralPath();
                b.moveTo(6, 34);
                b.curveTo(18, 14, 26, 24, 32, 36);
                b.curveTo(38, 24, 46, 14, 58, 34);
                g.draw(b);
                fill(g, new Ellipse2D.Float(25, 32, 14, 12), grow);
                g.draw(new Line2D.Float(32, 44, 32, 54));
                break;
            }
            case FIND:
                // An eye: find the captain.
                g.draw(new Ellipse2D.Float(8, 20, 48, 26));
                fill(g, new Ellipse2D.Float(24, 23, 16, 20), grow);
                break;
            case HOLD:
                // A banner planted in the ground.
                g.draw(new Line2D.Float(18, 8, 18, 56));
                g.draw(new Line2D.Float(10, 56, 30, 56));
                fill(g, new Rectangle2D.Float(20, 10, 30, 18), grow);
                break;
            case PASSIVE: {
                // A dove's branch: an olive sprig.
                g.draw(new Line2D.Float(12, 52, 52, 12));
                for (int k = 0; k < 3; k++) {
                    float x = 20 + k * 11, y = 44 - k * 11;
                    fill(g, new Ellipse2D.Float(x - 2, y - 13, 8, 12), grow);
                    fill(g, new Ellipse2D.Float(x + 4, y - 3, 12, 8), grow);
                }
                break;
            }
            case NEUTRAL:
                // A heater shield.
                fill(g, shield(), grow);
                break;
            case AGGRESSIVE:
                // Crossed swords.
                g.draw(new Line2D.Float(10, 54, 54, 10));
                g.draw(new Line2D.Float(54, 54, 10, 10));
                g.draw(new Line2D.Float(14, 40, 24, 50));
                g.draw(new Line2D.Float(50, 40, 40, 50));
                break;
            case PROMOTE: {
                // A crown.
                GeneralPath cr = new GeneralPath();
                cr.moveTo(8, 48);
                cr.lineTo(8, 18);
                cr.lineTo(20, 32);
                cr.lineTo(32, 12);
                cr.lineTo(44, 32);
                cr.lineTo(56, 18);
                cr.lineTo(56, 48);
                cr.closePath();
                fill(g, cr, grow);
                break;
            }
            case MERGE:
                // Two arrows meeting in one.
                g.draw(new Line2D.Float(8, 12, 30, 32));
                g.draw(new Line2D.Float(8, 52, 30, 32));
                g.draw(new Line2D.Float(30, 32, 56, 32));
                g.draw(new Line2D.Float(56, 32, 46, 22));
                g.draw(new Line2D.Float(56, 32, 46, 42));
                break;
            case NEXT:
                // Arrow to a bar: the next captain.
                g.draw(new Line2D.Float(8, 32, 44, 32));
                g.draw(new Line2D.Float(44, 32, 32, 20));
                g.draw(new Line2D.Float(44, 32, 32, 44));
                g.draw(new Line2D.Float(54, 14, 54, 50));
                break;
            case NEWS:
                // A scroll.
                fill(g, new RoundRectangle2D.Float(14, 12, 36, 40, 6, 6), grow);
                if (grow == 0f) {
                    g.setColor(new Color(60, 44, 30));
                    g.setStroke(new BasicStroke(2.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    for (int k = 0; k < 4; k++) {
                        g.draw(new Line2D.Float(20, 20 + k * 8, 44, 20 + k * 8));
                    }
                }
                break;
            case RETREAT:
            default:
                // A curved arrow turning back.
                GeneralPath r = new GeneralPath();
                r.moveTo(52, 50);
                r.curveTo(52, 20, 34, 16, 14, 22);
                g.draw(r);
                g.draw(new Line2D.Float(14, 22, 26, 12));
                g.draw(new Line2D.Float(14, 22, 24, 34));
                break;
        }
    }

    private static Shape shield() {
        GeneralPath s = new GeneralPath();
        s.moveTo(12, 10);
        s.lineTo(52, 10);
        s.lineTo(52, 30);
        s.curveTo(52, 44, 42, 52, 32, 57);
        s.curveTo(22, 52, 12, 44, 12, 30);
        s.closePath();
        return s;
    }

    /** Fills a shape; on the edge pass draws its outline thick as well. */
    private static void fill(Graphics2D g, Shape s, float grow) {
        g.fill(s);
        if (grow > 0f) {
            g.setStroke(new BasicStroke(grow * 2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(s);
            g.setStroke(new BasicStroke(4.5f + grow, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        }
    }
}
