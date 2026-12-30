package com.crownandblade.ui;

import com.jme3.texture.Texture2D;
import com.simsilica.lemur.component.TbtQuadBackgroundComponent;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.Random;

/**
 * The board the title menu hangs on: dark oak planks with a gilt rule inside
 * an iron-studded rim, painted once in code. Drawn as a nine-slice so the
 * rim and studs keep their size however tall the menu grows, the way the
 * menus of Stronghold and Age of Empires sit on a carved frame instead of a
 * grey box.
 */
final class MenuPlaque {

    private static final int SIZE = 128;
    /** Width of the rim, in pixels of a full HD screen; the nine-slice keeps it unscaled. */
    private static final int RIM = 30;

    private static Texture2D texture;
    private static float painted;

    private MenuPlaque() {
    }

    /** A fresh background for one panel; the texture is shared. */
    static TbtQuadBackgroundComponent background() {
        float k = UiStyle.unit();
        if (texture == null || painted != k) {
            painted = k;
            texture = TitleBackdrop.texture(paint(k));
        }
        int rim = Math.round(RIM * k), size = Math.round(SIZE * k);
        TbtQuadBackgroundComponent b = TbtQuadBackgroundComponent.create(texture, 1f,
                rim, rim, size - rim, size - rim, 0.01f, false);
        // Room inside the rim before the first button.
        b.setMargin((RIM - 8f) * k, (RIM - 10f) * k);
        return b;
    }

    /** @param scale how much larger than on a full HD screen */
    static BufferedImage paint(float scale) {
        int px = Math.round(SIZE * scale);
        BufferedImage img = new BufferedImage(px, px, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.scale(px / (double) SIZE, px / (double) SIZE);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        Random r = new Random(7);

        // Rim: a dark rounded frame.
        g.setColor(new Color(36, 22, 12, 240));
        g.fill(new RoundRectangle2D.Float(1, 1, SIZE - 2, SIZE - 2, 22, 22));
        // Planks inside it, lit from above.
        int in = 9;
        g.setPaint(new GradientPaint(0, in, new Color(92, 60, 34, 236), 0, SIZE - in, new Color(58, 36, 20, 236)));
        g.fill(new RoundRectangle2D.Float(in, in, SIZE - 2 * in, SIZE - 2 * in, 12, 12));
        // Grain: long faint strokes, darker and lighter.
        for (int k = 0; k < 60; k++) {
            float y = in + 2 + r.nextFloat() * (SIZE - 2 * in - 4);
            g.setColor(r.nextBoolean() ? new Color(40, 24, 12, 40) : new Color(140, 100, 60, 26));
            g.setStroke(new BasicStroke(0.8f + r.nextFloat()));
            g.draw(new Line2D.Float(in + 2, y, SIZE - in - 2, y + (r.nextFloat() - 0.5f) * 3f));
        }
        // The rim is planed off to the planks: light along its outer edge, a dark step inside.
        g.setStroke(new BasicStroke(1f));
        g.setPaint(new GradientPaint(0, 2, new Color(150, 108, 66, 200), 0, SIZE - 2, new Color(20, 12, 6, 200)));
        g.draw(new RoundRectangle2D.Float(2, 2, SIZE - 4, SIZE - 4, 20, 20));
        g.setPaint(new GradientPaint(0, in, new Color(10, 6, 3, 220), 0, SIZE - in, new Color(128, 90, 54, 160)));
        g.draw(new RoundRectangle2D.Float(in - 0.5f, in - 0.5f, SIZE - 2 * in + 1, SIZE - 2 * in + 1, 13, 13));
        // Gilt rule inside the rim: a rounded wire, with its shade under it.
        float at0 = in + 6, wide = SIZE - 2 * at0;
        g.setStroke(new BasicStroke(3.4f));
        g.setColor(new Color(20, 12, 6, 130));
        g.draw(new RoundRectangle2D.Float(at0 + 0.5f, at0 + 0.9f, wide, wide, 8, 8));
        g.setStroke(new BasicStroke(2f));
        g.setPaint(new GradientPaint(0, at0, new Color(240, 200, 116, 235), 0, SIZE - at0, new Color(176, 128, 56, 235)));
        g.draw(new RoundRectangle2D.Float(at0, at0, wide, wide, 8, 8));
        g.setStroke(new BasicStroke(0.6f));
        g.setColor(new Color(255, 240, 190, 170));
        g.draw(new RoundRectangle2D.Float(at0 - 0.5f, at0 - 0.5f, wide, wide, 8, 8));
        // Iron studs at the corners.
        float[] at = {in + 1.5f, SIZE - in - 8.5f};
        for (float x : at) {
            for (float y : at) {
                g.setColor(new Color(20, 14, 10));
                g.fill(new Ellipse2D.Float(x - 1, y - 1, 9, 9));
                g.setPaint(new java.awt.RadialGradientPaint(x + 2.2f, y + 2f, 6f, new float[]{0f, 0.35f, 1f},
                        new Color[]{new Color(236, 230, 216), new Color(158, 148, 134), new Color(52, 46, 42)}));
                g.fill(new Ellipse2D.Float(x, y, 7, 7));
            }
        }
        g.dispose();
        return img;
    }
}
