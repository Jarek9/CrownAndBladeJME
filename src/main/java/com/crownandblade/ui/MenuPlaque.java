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
    /** Width of the rim, in texture pixels; the nine-slice keeps it unscaled. */
    private static final int RIM = 30;

    private static Texture2D texture;

    private MenuPlaque() {
    }

    /** A fresh background for one panel; the texture is shared. */
    static TbtQuadBackgroundComponent background() {
        if (texture == null) {
            texture = TitleBackdrop.texture(paint());
        }
        TbtQuadBackgroundComponent b = TbtQuadBackgroundComponent.create(texture, 1f,
                RIM, RIM, SIZE - RIM, SIZE - RIM, 0.01f, false);
        // Room inside the rim before the first button.
        b.setMargin(RIM - 8f, RIM - 10f);
        return b;
    }

    static BufferedImage paint() {
        BufferedImage img = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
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
        // Gilt rule inside the rim.
        g.setColor(new Color(214, 170, 84, 220));
        g.setStroke(new BasicStroke(2f));
        g.draw(new RoundRectangle2D.Float(in + 6, in + 6, SIZE - 2 * (in + 6), SIZE - 2 * (in + 6), 8, 8));
        // Iron studs at the corners.
        float[] at = {in + 1.5f, SIZE - in - 8.5f};
        for (float x : at) {
            for (float y : at) {
                g.setColor(new Color(20, 14, 10));
                g.fill(new Ellipse2D.Float(x - 1, y - 1, 9, 9));
                g.setColor(new Color(150, 140, 128));
                g.fill(new Ellipse2D.Float(x + 0.5f, y + 0.5f, 5, 5));
            }
        }
        g.dispose();
        return img;
    }
}
