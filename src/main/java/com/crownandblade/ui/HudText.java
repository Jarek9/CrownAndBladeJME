package com.crownandblade.ui;

import com.jme3.math.ColorRGBA;
import com.jme3.scene.Node;
import com.simsilica.lemur.Label;

/**
 * Screen text that stays readable over anything.
 *
 * A brighter colour alone does not solve this: gold vanishes over sand, dark
 * text vanishes over water, and no single colour survives a map that contains
 * both. A near-black copy of the label offset two pixels behind the real one
 * does, because the eye reads the edge rather than the fill - the same reason
 * subtitles have outlines.
 *
 * Two labels rather than a panel behind the text, because a filled panel over
 * the battle map hides the thing the player is looking at.
 */
public final class HudText {

    /** The letters carry a thin shade of their own; this is the wider one behind it. */
    private final float offset = UiStyle.px(1.6f);

    private final Label shadow;
    private final Label text;

    private float x, y, z;

    private final Node parent;

    /** Shows or hides both layers of the text. */
    public void setVisible(boolean visible) {
        if (visible && text.getParent() == null) {
            parent.attachChild(shadow);
            parent.attachChild(text);
        } else if (!visible) {
            shadow.removeFromParent();
            text.removeFromParent();
        }
    }

    public HudText(Node parent, float fontSize, float z) {
        this.parent = parent;
        this.z = z;

        shadow = new Label("");
        Type.set(shadow, fontSize);
        shadow.setColor(new ColorRGBA(0f, 0f, 0f, 0.85f));
        parent.attachChild(shadow);

        text = new Label("");
        Type.set(text, fontSize);
        text.setColor(UiStyle.hud());
        parent.attachChild(text);
    }

    public void setText(String value) {
        shadow.setText(value);
        text.setText(value);
    }

    public void setPosition(float x, float y) {
        this.x = x;
        this.y = y;
        shadow.setLocalTranslation(x + offset, y - offset, z);
        text.setLocalTranslation(x, y, z + 0.1f);
    }

    /** A colour of its own, for a line that stands out from the rest. */
    public void setColour(ColorRGBA colour) {
        text.setColor(colour);
    }

    /** Re-reads the player's chosen colour; the shadow never changes. */
    public void refreshColour() {
        text.setColor(UiStyle.hud());
    }

    public float width() {
        return text.getPreferredSize().x;
    }

    public void centreOn(float centreX, float y) {
        setPosition(centreX - width() * 0.5f, y);
    }
}