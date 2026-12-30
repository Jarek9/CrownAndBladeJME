package com.crownandblade.ui;

import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Settlement;
import com.crownandblade.world.Settlements;
import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.material.RenderState;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector3f;
import com.jme3.renderer.Camera;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.scene.shape.Quad;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.Line2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/**
 * Badges over a village's square for what is wrong there: an army at the
 * gates, roofs on fire, fever, an empty larder, a village about to rise
 * against its lord. Until now all of that was only a line in the news; a
 * lord looking over his land should see at a glance which village needs
 * him. Every village shows them, his rivals' too - it is all to be seen
 * from a hilltop.
 *
 * Drawn on the screen over the square's projected position, so they stay
 * the same readable size at every zoom. The urgent ones - a siege, a fire -
 * pulse.
 */
public final class VillageMarkers {

    /** What a badge says, in order of urgency (most urgent first). */
    enum Trouble {
        SIEGE(new Color(200, 60, 45), true),
        FIRE(new Color(235, 130, 40), true),
        PLAGUE(new Color(120, 170, 60), false),
        HUNGER(new Color(205, 165, 70), false),
        UNREST(new Color(160, 80, 150), false);

        final Color rim;
        final boolean urgent;

        Trouble(Color rim, boolean urgent) {
            this.rim = rim;
            this.urgent = urgent;
        }
    }

    private static final int MAX = 48;
    /** How much smaller the sign of a trade is than a badge. */
    private static final float CRAFT = 0.75f;

    private final Node root = new Node("village-markers");
    private final Material[] materials = new Material[Trouble.values().length];
    /** A small plaque under the badges: what the village is known for. */
    private final Material[] crafts = new Material[Settlement.Craft.values().length];
    private final List<Geometry> pool = new ArrayList<>();
    private final Vector3f scratch = new Vector3f();
    /** At most three badges a village, most urgent first. */
    private final Trouble[] shown = new Trouble[3];
    private final float size;
    private float time;

    public VillageMarkers(Node parent, AssetManager assets, float screenHeight) {
        size = Math.max(24f, Math.round(screenHeight * 0.044f));
        for (Trouble t : Trouble.values()) {
            Material m = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
            m.setTexture("ColorMap", TitleBackdrop.texture(paint(t, (int) size)));
            m.setColor("Color", new ColorRGBA(1f, 1f, 1f, 1f));
            m.getAdditionalRenderState().setBlendMode(RenderState.BlendMode.Alpha);
            materials[t.ordinal()] = m;
        }
        for (Settlement.Craft c : Settlement.Craft.values()) {
            Material m = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
            m.setTexture("ColorMap", TitleBackdrop.texture(paint(c, Math.round(size * CRAFT))));
            m.setColor("Color", new ColorRGBA(1f, 1f, 1f, 0.92f));
            m.getAdditionalRenderState().setBlendMode(RenderState.BlendMode.Alpha);
            crafts[c.ordinal()] = m;
        }
        root.setLocalTranslation(0f, 0f, 2f);
        parent.attachChild(root);
    }

    public void update(float tpf, Settlements settlements, BattleMap map, Camera cam) {
        time += tpf;
        int used = 0;
        float pulse = 0.82f + 0.18f * (float) Math.sin(time * 6.0);
        for (Settlement s : settlements.all()) {
            if (used >= MAX) {
                break;
            }
            int troubles = 0;
            for (Trouble t : Trouble.values()) {
                if (troubles < shown.length && has(s, t)) {
                    shown[troubles++] = t;
                }
            }
            boolean known = s.craft != null && s.population() > 0;
            if (troubles == 0 && !known) {
                continue;
            }
            scratch.set(s.x, Math.max(0f, map.elevationAt(s.x, s.z)) + 7f, s.z);
            Vector3f sp = cam.getScreenCoordinates(scratch);
            if (sp.z < 0f || sp.z > 1f || sp.x < -size || sp.y < -size
                    || sp.x > cam.getWidth() + size || sp.y > cam.getHeight() + size) {
                continue;
            }
            if (known && used < MAX) {
                // Under the badges, smaller and steady: a sign over the
                // door rather than an alarm.
                Geometry g = marker(used++);
                g.setMaterial(crafts[s.craft.ordinal()]);
                float scale = CRAFT;
                g.setLocalScale(scale);
                g.setLocalTranslation(Math.round(sp.x - size * scale * 0.5f),
                        Math.round(sp.y - size * scale - UiStyle.px(3f)), 0f);
                g.setCullHint(Spatial.CullHint.Inherit);
            }
            if (troubles == 0) {
                continue;
            }
            float row = troubles * size + (troubles - 1) * UiStyle.px(4f);
            for (int k = 0; k < troubles && used < MAX; k++) {
                Geometry g = marker(used++);
                Trouble t = shown[k];
                g.setMaterial(materials[t.ordinal()]);
                float scale = t.urgent ? pulse : 1f;
                g.setLocalScale(scale);
                float x = sp.x - row * 0.5f + k * (size + UiStyle.px(4f)) + size * (1f - scale) * 0.5f;
                g.setLocalTranslation(Math.round(x), Math.round(sp.y + size * (1f - scale) * 0.5f), 0f);
                g.setCullHint(Spatial.CullHint.Inherit);
            }
        }
        for (int i = used; i < pool.size(); i++) {
            pool.get(i).setCullHint(Spatial.CullHint.Always);
        }
    }

    /** The most urgent trouble in a village, or null when all is well. */
    static Trouble worst(Settlement s) {
        for (Trouble t : Trouble.values()) {
            if (has(s, t)) {
                return t;
            }
        }
        return null;
    }

    private static boolean has(Settlement s, Trouble t) {
        if (s.population() == 0 && t != Trouble.FIRE) {
            return false;
        }
        switch (t) {
            case SIEGE:
                // Under attack, or the bell rung for an army on its way.
                return s.alarm > 0f || s.warning > 0f;
            case FIRE:
                for (Settlement.House h : s.houses) {
                    if (h.burning > 0f && !h.ruined) {
                        return true;
                    }
                }
                return false;
            case PLAGUE:
                return s.sickDays > 0f;
            case HUNGER:
                return s.food < s.population() * 0.4f;
            case UNREST:
            default:
                // Loyalty this low and the next lean week brings a revolt.
                return s.loyalty < 0.22f;
        }
    }

    private Geometry marker(int i) {
        while (pool.size() <= i) {
            Geometry g = new Geometry("village-marker", new Quad(size, size));
            g.setMaterial(materials[0]);
            root.attachChild(g);
            pool.add(g);
        }
        return pool.get(i);
    }

    // ------------------------------------------------------------ painting

    /** A round badge: dark disc, coloured rim, the sign in pale ink. */
    private static BufferedImage paint(Trouble t, int px) {
        BufferedImage img = new BufferedImage(px, px, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.scale(px / 64.0, px / 64.0);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setColor(new Color(0, 0, 0, 90));
        g.fill(new Ellipse2D.Float(4, 6, 58, 58));
        g.setPaint(new java.awt.GradientPaint(0, 3, new Color(74, 60, 48, 240), 0, 59, new Color(24, 18, 14, 240)));
        g.fill(new Ellipse2D.Float(3, 3, 56, 56));
        g.setStroke(new BasicStroke(5f));
        g.setColor(t.rim);
        g.draw(new Ellipse2D.Float(5.5f, 5.5f, 51, 51));
        // The rim is a ring of metal: lit above, dark below, an edge line on either side.
        g.setStroke(new BasicStroke(5f));
        g.setPaint(new java.awt.GradientPaint(12, 6, new Color(255, 250, 230, 120), 44, 56, new Color(0, 0, 0, 120)));
        g.draw(new Ellipse2D.Float(5.5f, 5.5f, 51, 51));
        g.setStroke(new BasicStroke(1.1f));
        g.setColor(new Color(0, 0, 0, 170));
        g.draw(new Ellipse2D.Float(2.6f, 2.6f, 56.8f, 56.8f));
        g.draw(new Ellipse2D.Float(8.2f, 8.2f, 45.6f, 45.6f));
        Color ink = new Color(245, 232, 205);
        g.setColor(ink);
        g.setStroke(new BasicStroke(4.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        float c = 31f;
        switch (t) {
            case SIEGE:
                // Crossed swords.
                sword(g, c - 12, c + 12, c + 12, c - 12);
                sword(g, c + 12, c + 12, c - 12, c - 12);
                break;
            case FIRE: {
                GeneralPath f = new GeneralPath();
                f.moveTo(c, c - 17);
                f.curveTo(c + 15, c - 2, c + 12, c + 15, c, c + 15);
                f.curveTo(c - 12, c + 15, c - 15, c - 1, c - 4, c - 8);
                f.curveTo(c - 3, c - 2, c - 1, c + 1, c + 2, c + 2);
                f.curveTo(c + 3, c - 5, c + 1, c - 10, c, c - 17);
                f.closePath();
                g.setColor(t.rim);
                g.fill(f);
                g.setColor(ink);
                g.setStroke(new BasicStroke(2.4f));
                g.draw(f);
                break;
            }
            case PLAGUE:
                // A skull.
                g.fill(new Ellipse2D.Float(c - 12, c - 15, 24, 22));
                g.fill(new RoundRectangle2D.Float(c - 8, c + 3, 16, 10, 4, 4));
                g.setColor(new Color(38, 30, 24));
                g.fill(new Ellipse2D.Float(c - 8, c - 7, 6.5f, 7));
                g.fill(new Ellipse2D.Float(c + 1.5f, c - 7, 6.5f, 7));
                g.setStroke(new BasicStroke(1.8f));
                g.draw(new Line2D.Float(c - 3, c + 6, c - 3, c + 12));
                g.draw(new Line2D.Float(c + 3, c + 6, c + 3, c + 12));
                break;
            case HUNGER: {
                // An empty bowl.
                GeneralPath bowl = new GeneralPath();
                bowl.moveTo(c - 16, c - 2);
                bowl.curveTo(c - 14, c + 14, c + 14, c + 14, c + 16, c - 2);
                bowl.closePath();
                g.fill(bowl);
                g.setColor(new Color(38, 30, 24));
                g.fill(new Ellipse2D.Float(c - 13, c - 5, 26, 6));
                g.setColor(ink);
                g.draw(new Line2D.Float(c + 6, c - 4, c + 15, c - 16));
                break;
            }
            case UNREST:
            default:
                // A pitchfork: the village is ready to rise.
                g.draw(new Line2D.Float(c, c + 18, c, c - 6));
                g.draw(new Line2D.Float(c - 10, c - 6, c + 10, c - 6));
                g.draw(new Line2D.Float(c - 10, c - 6, c - 10, c - 17));
                g.draw(new Line2D.Float(c, c - 6, c, c - 18));
                g.draw(new Line2D.Float(c + 10, c - 6, c + 10, c - 17));
                break;
        }
        g.dispose();
        return img;
    }

    /** A craft plaque: a rounded wooden sign with the trade's tool or catch. */
    private static BufferedImage paint(Settlement.Craft craft, int px) {
        BufferedImage img = new BufferedImage(px, px, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.scale(px / 64.0, px / 64.0);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setColor(new Color(0, 0, 0, 80));
        g.fill(new RoundRectangle2D.Float(5, 7, 56, 54, 16, 16));
        g.setPaint(new java.awt.GradientPaint(0, 3, new Color(142, 106, 68, 244), 0, 57, new Color(88, 62, 38, 244)));
        g.fill(new RoundRectangle2D.Float(3, 3, 56, 54, 16, 16));
        // Three boards, and their grain.
        g.setStroke(new BasicStroke(1.0f));
        for (int k = 1; k < 3; k++) {
            g.setColor(new Color(52, 34, 20, 170));
            g.draw(new Line2D.Float(5, 3 + 18 * k, 57, 3 + 18 * k));
            g.setColor(new Color(196, 154, 106, 90));
            g.draw(new Line2D.Float(5, 4.1f + 18 * k, 57, 4.1f + 18 * k));
        }
        g.setStroke(new BasicStroke(0.6f));
        for (int k = 0; k < 14; k++) {
            float gy = 6 + k * 3.7f, gx = 6 + k * 17 % 23;
            g.setColor(new Color(60, 40, 24, 70));
            g.draw(new Line2D.Float(gx, gy, gx + 16 + k * 5 % 13, gy + (k % 3 - 1) * 0.6f));
        }
        g.setStroke(new BasicStroke(3.5f));
        g.setColor(new Color(70, 50, 32));
        g.draw(new RoundRectangle2D.Float(4.5f, 4.5f, 53, 51, 14, 14));
        Color ink = new Color(248, 236, 208);
        g.setColor(ink);
        g.setStroke(new BasicStroke(4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        float c = 31f, m = 30f;
        switch (craft) {
            case FARMING:
                // A sheaf: three stalks with ears, bound at the waist.
                for (int k = -1; k <= 1; k++) {
                    g.draw(new Line2D.Float(c + k * 2, m + 16, c + k * 9, m - 8));
                    g.fill(new Ellipse2D.Float(c + k * 9 - 4, m - 18, 8, 13));
                }
                g.setColor(new Color(200, 160, 80));
                g.draw(new Line2D.Float(c - 7, m + 4, c + 7, m + 4));
                break;
            case FISHING: {
                GeneralPath fish = new GeneralPath();
                fish.moveTo(c - 16, m);
                fish.curveTo(c - 6, m - 12, c + 8, m - 10, c + 12, m);
                fish.curveTo(c + 8, m + 10, c - 6, m + 12, c - 16, m);
                fish.closePath();
                g.fill(fish);
                GeneralPath tail = new GeneralPath();
                tail.moveTo(c + 10, m);
                tail.lineTo(c + 20, m - 9);
                tail.lineTo(c + 20, m + 9);
                tail.closePath();
                g.fill(tail);
                g.setColor(new Color(112, 82, 52));
                g.fill(new Ellipse2D.Float(c - 11, m - 3, 4.5f, 4.5f));
                break;
            }
            case HUNTING: {
                // A bow, drawn.
                GeneralPath bow = new GeneralPath();
                bow.moveTo(c - 6, m - 18);
                bow.curveTo(c + 14, m - 10, c + 14, m + 10, c - 6, m + 18);
                g.draw(bow);
                g.setStroke(new BasicStroke(1.8f));
                g.draw(new Line2D.Float(c - 6, m - 18, c - 6, m + 18));
                g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(new Line2D.Float(c - 14, m, c + 16, m));
                g.draw(new Line2D.Float(c + 16, m, c + 10, m - 5));
                g.draw(new Line2D.Float(c + 16, m, c + 10, m + 5));
                break;
            }
            case TIMBER: {
                // An axe: a straight haft, a bearded blade to one side.
                g.draw(new Line2D.Float(c - 4, m + 18, c - 4, m - 16));
                GeneralPath head = new GeneralPath();
                head.moveTo(c - 4, m - 14);
                head.lineTo(c + 6, m - 12);
                head.curveTo(c + 16, m - 16, c + 18, m - 2, c + 16, m + 4);
                head.curveTo(c + 10, m, c + 6, m - 2, c - 4, m - 4);
                head.closePath();
                g.fill(head);
                break;
            }
            case MINING:
            default: {
                // A pick.
                g.draw(new Line2D.Float(c - 10, m + 17, c + 6, m - 9));
                GeneralPath pick = new GeneralPath();
                pick.moveTo(c - 14, m - 10);
                pick.curveTo(c - 2, m - 20, c + 12, m - 16, c + 18, m - 4);
                g.setStroke(new BasicStroke(5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(pick);
                break;
            }
        }
        g.dispose();
        return img;
    }

    private static void sword(Graphics2D g, float x0, float y0, float x1, float y1) {
        g.draw(new Line2D.Float(x0, y0, x1, y1));
        float dx = x1 - x0, dy = y1 - y0;
        float len = (float) Math.hypot(dx, dy);
        float ux = dx / len, uy = dy / len;
        // Crossguard a quarter of the way up from the hilt.
        float gx = x0 + dx * 0.25f, gy = y0 + dy * 0.25f;
        g.draw(new Line2D.Float(gx - uy * 6, gy + ux * 6, gx + uy * 6, gy - ux * 6));
    }
}
