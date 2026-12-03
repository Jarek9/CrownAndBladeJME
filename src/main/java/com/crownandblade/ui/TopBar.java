package com.crownandblade.ui;

import com.jme3.asset.AssetManager;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.simsilica.lemur.Label;

/**
 * The strip across the top of the battle screen: where you are, when it is,
 * how fast time runs, and how far the conquest has got.
 *
 * The conquest is a bar, not a number among numbers - it is the one figure
 * the whole region is played for, with a notch where victory lies.
 */
public final class TopBar {

    private final Node root = new Node("top-bar");
    private final Label region, clock, conquest, status;
    private final Geometry fill;
    private final float barX, barW, height, width, pad;
    private String shownClock = "", shownConquest = "", shownStatus = "";

    public TopBar(Node parent, AssetManager assets, float screenWidth, float screenHeight,
                  float fontSize, float victoryShare, ColorRGBA ours) {
        this.width = screenWidth;
        this.screenTop = screenHeight;
        this.pad = Math.round(fontSize * 0.5f);
        float textFont = fontSize * 0.78f;
        height = Math.round(fontSize * 1.65f);
        float top = screenHeight;
        root.attachChild(CommandBar.flat(assets, "top-bg", 0, top - height, screenWidth, height,
                CommandBar.PANEL));
        root.attachChild(CommandBar.flat(assets, "top-rule", 0, top - height - 2f, screenWidth, 2f,
                CommandBar.RULE));

        region = label(fontSize * 0.86f, UiStyle.TEXT_HOT);
        root.attachChild(region);
        clock = label(textFont, UiStyle.TEXT);
        root.attachChild(clock);
        status = label(textFont, new ColorRGBA(1f, 0.62f, 0.38f, 1f));
        root.attachChild(status);

        barW = Math.round(screenWidth * 0.16f);
        barX = screenWidth - pad - barW;
        float barH = Math.round(fontSize * 0.42f);
        float barY = top - height * 0.5f - barH * 0.5f;
        root.attachChild(CommandBar.flat(assets, "conquest-back", barX - 1, barY - 1, barW + 2, barH + 2,
                UiStyle.DIM));
        root.attachChild(CommandBar.flat(assets, "conquest-well", barX, barY, barW, barH,
                new ColorRGBA(0.10f, 0.09f, 0.07f, 1f)));
        fill = CommandBar.flat(assets, "conquest-fill", barX, barY, barW, barH, ours);
        root.attachChild(fill);
        // The notch where the region is won.
        root.attachChild(CommandBar.flat(assets, "conquest-goal", barX + barW * victoryShare - 1f,
                barY - 3f, 2f, barH + 6f, UiStyle.TEXT_HOT));
        conquest = label(textFont, UiStyle.TEXT);
        root.attachChild(conquest);

        root.setLocalTranslation(0f, 0f, 8f);
        parent.attachChild(root);
    }

    public float height() {
        return height + 2f;
    }

    public void setRegion(String text) {
        region.setText(text);
        region.setLocalTranslation(pad, rowTop(region), 1f);
    }

    /**
     * @param share conquest so far, 0..1
     * @param warn  a short alert shown in the middle (paused, truce), or ""
     */
    public void update(String clockText, float share, String conquestText, String warn) {
        if (!clockText.equals(shownClock)) {
            shownClock = clockText;
            clock.setText(clockText);
            Vector3f s = clock.getPreferredSize();
            clock.setLocalTranslation(Math.round(width * 0.5f - s.x * 0.5f), rowTop(clock), 1f);
        }
        if (!warn.equals(shownStatus)) {
            shownStatus = warn;
            status.setText(warn);
            Vector3f s = status.getPreferredSize();
            float cx = width * 0.5f + clock.getPreferredSize().x * 0.5f + pad * 2;
            status.setLocalTranslation(Math.round(cx), rowTop(status), 1f);
            if (s.x <= 0f) {
                status.setText("");
            }
        }
        fill.setLocalScale(Math.max(0.001f, Math.min(1f, share)), 1f, 1f);
        if (!conquestText.equals(shownConquest)) {
            shownConquest = conquestText;
            conquest.setText(conquestText);
            Vector3f s = conquest.getPreferredSize();
            conquest.setLocalTranslation(Math.round(barX - pad - s.x), rowTop(conquest), 1f);
        }
    }

    public void refreshColour() {
        clock.setColor(UiStyle.TEXT);
        conquest.setColor(UiStyle.TEXT);
        region.setColor(UiStyle.TEXT_HOT);
    }

    /** Vertical placement that centres a label's text in the strip. */
    private float rowTop(Label l) {
        float top = rootTop();
        float h = l.getPreferredSize().y;
        return Math.round(top - (height - h) * 0.5f);
    }

    private float screenTop;

    private float rootTop() {
        return screenTop;
    }

    private static Label label(float size, ColorRGBA colour) {
        Label l = new Label("");
        l.setFontSize(size);
        l.setColor(colour);
        l.setBackground(null);
        return l;
    }
}
