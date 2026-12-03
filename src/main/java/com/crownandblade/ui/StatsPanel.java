package com.crownandblade.ui;

import com.jme3.math.ColorRGBA;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.simsilica.lemur.Container;
import com.simsilica.lemur.HAlignment;
import com.simsilica.lemur.Insets3f;
import com.simsilica.lemur.Label;
import com.simsilica.lemur.component.QuadBackgroundComponent;

/**
 * Panel of numbers about whatever the player selected.
 *
 * Two labels, not a rebuilt tree: a banner across the top and the rows below
 * it. The structure never changes, only the text and the banner's colour,
 * because a selected villager's numbers tick over a few times a second and
 * rebuilding a Lemur container at that rate churns the whole control tree for
 * nothing.
 *
 * The banner carries the faction colour. That makes allegiance the first thing
 * read off the panel, matching how it is read on the field - by colour, before
 * any word.
 */
public final class StatsPanel {

    private final Container panel;
    private final Label banner;
    private final Label body;
    private final QuadBackgroundComponent bannerBackground;
    private final float x, y;

    private String shownTitle = "";
    private String shownBody = "";

    public StatsPanel(Node parent, float x, float y, float fontSize) {
        this.x = x;
        this.y = y;

        panel = new Container();
        panel.setInsets(new Insets3f(0f, 0f, 8f, 0f));
        // Denser backing than the default panel: the stats sit over terrain,
        // not over an empty menu screen.
        panel.setBackground(new QuadBackgroundComponent(
                new ColorRGBA(0.05f, 0.045f, 0.04f, 0.86f)));

        bannerBackground = new QuadBackgroundComponent(new ColorRGBA(0.3f, 0.3f, 0.3f, 0.9f));
        banner = panel.addChild(new Label(""));
        banner.setFontSize(fontSize * 1.15f);
        banner.setColor(new ColorRGBA(1f, 0.97f, 0.88f, 1f));
        banner.setTextHAlignment(HAlignment.Center);
        banner.setInsets(new Insets3f(6f, 16f, 6f, 16f));
        banner.setBackground(bannerBackground);

        body = panel.addChild(new Label(""));
        body.setFontSize(fontSize);
        body.setColor(UiStyle.hud());
        body.setInsets(new Insets3f(8f, 14f, 4f, 14f));

        panel.setLocalTranslation(x, y, 12f);
        parent.attachChild(panel);
        setVisible(false);
    }

    /** Follows the interface theme: the panel's backing and its text. */
    public void refreshColours() {
        panel.setBackground(new QuadBackgroundComponent(UiStyle.DOCK));
        body.setColor(UiStyle.hud());
    }

    public void update(String title, String rows, ColorRGBA accent) {
        if (rows == null || rows.isEmpty()) {
            setVisible(false);
            return;
        }
        if (!title.equals(shownTitle)) {
            shownTitle = title;
            banner.setText(title);
        }
        if (!rows.equals(shownBody)) {
            shownBody = rows;
            body.setText(rows);
        }
        body.setColor(UiStyle.hud());
        // Slightly darkened so the pale banner text keeps its contrast against
        // the brighter faction colours.
        bannerBackground.setColor(new ColorRGBA(accent.r * 0.62f, accent.g * 0.62f,
                accent.b * 0.62f, 0.92f));
        panel.setLocalTranslation(x, y, 12f);
        setVisible(true);
    }

    private void setVisible(boolean visible) {
        panel.setCullHint(visible ? Spatial.CullHint.Inherit : Spatial.CullHint.Always);
    }
}
