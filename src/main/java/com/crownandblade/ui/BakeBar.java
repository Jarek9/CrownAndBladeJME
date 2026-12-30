package com.crownandblade.ui;

import com.crownandblade.core.I18n;
import com.crownandblade.render.Sprites;
import com.jme3.math.ColorRGBA;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.simsilica.lemur.Label;

/**
 * A line and a bar low on the title screen while the pictures of people and
 * houses are drawn for the first time. It is only there for as long as that
 * takes, and the menu works all the while.
 */
final class BakeBar {

    private final Node root = new Node("bake-bar");
    private final Node parent;
    private final Geometry fill;
    private final Label text;
    private final float width, barWidth, textY;
    private int shown = -1;

    BakeBar(Node parent, float width, float height, float fontSize) {
        this.parent = parent;
        this.width = width;
        barWidth = Math.round(width * 0.26f);
        float barHeight = Math.max(5f, Math.round(fontSize * 0.28f));
        float x = Math.round(width * 0.5f - barWidth * 0.5f), y = Math.round(height * 0.150f);
        root.attachChild(LoadingScreen.quad("bake-track", x - UiStyle.px(2f), y - UiStyle.px(2f), barWidth + 2f * UiStyle.px(2f), barHeight + 2f * UiStyle.px(2f),
                new ColorRGBA(0.06f, 0.05f, 0.04f, 0.85f), 3f));
        fill = LoadingScreen.quad("bake-fill", x, y, 1f, barHeight, new ColorRGBA(0.84f, 0.66f, 0.32f, 1f), 4f);
        root.attachChild(fill);
        text = new Label("");
        Type.set(text, fontSize * 0.7f);
        text.setColor(new ColorRGBA(0.95f, 0.88f, 0.70f, 1f));
        text.setBackground(null);
        root.attachChild(text);
        textY = y + barHeight + fontSize * 1.15f;
        update();
    }

    void update() {
        if (!Sprites.drawing()) {
            if (shown >= 0) {
                root.removeFromParent();
                shown = -1;
            }
            return;
        }
        float done = Sprites.progress();
        fill.setLocalScale(Math.max(1f, barWidth * done), 1f, 1f);
        int percent = Sprites.percent();
        if (percent != shown) {
            text.setText(I18n.get("load.sprites", percent));
            text.setLocalTranslation(Math.round(width * 0.5f - text.getPreferredSize().x * 0.5f), textY, 4f);
            if (shown < 0) {
                parent.attachChild(root);
            }
            shown = percent;
        }
    }
}
