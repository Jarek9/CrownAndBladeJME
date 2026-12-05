package com.crownandblade.ui;

import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector2f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.scene.shape.Quad;
import com.simsilica.lemur.Container;
import com.simsilica.lemur.GuiGlobals;
import com.simsilica.lemur.HAlignment;
import com.simsilica.lemur.Insets3f;
import com.simsilica.lemur.Label;
import com.simsilica.lemur.Panel;
import com.simsilica.lemur.VAlignment;
import com.simsilica.lemur.component.IconComponent;
import com.simsilica.lemur.component.QuadBackgroundComponent;
import java.util.ArrayList;
import java.util.List;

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
 *
 * Under the banner sit the gauges: health, loyalty, morale, food - each an
 * icon, its words and a bar coloured from red through amber to green, the way
 * Stronghold's and Age of Empires' unit cards show them. A bar is read at a
 * glance where "Loyalty: 37%" has to be read. The rows below hold what has no
 * natural scale: names, trades, stores, orders.
 */
public final class StatsPanel {

    private final Container panel;
    private final Label banner;
    private final Label body;
    private final QuadBackgroundComponent bannerBackground;
    private final float x, y;

    /** Most gauges any card shows. */
    private static final int MAX_GAUGES = 4;

    private final Container gaugeBox;
    private final List<GaugeRow> rows = new ArrayList<>();
    private final float iconSize, barWidth, barHeight;
    private int shownGauges = -1;

    private String shownTitle = "";
    private String shownBody = "";

    /** One gauge: the icon and words on a line, the bar under them. */
    private final class GaugeRow {

        final Label caption;
        final Panel bar;
        final Geometry fill;
        final Material fillMaterial;
        StatIcons.Icon icon;
        String text = "";

        GaugeRow(float fontSize) {
            caption = new Label("");
            caption.setFontSize(fontSize);
            caption.setColor(UiStyle.hud());
            caption.setTextVAlignment(VAlignment.Center);
            caption.setInsets(new Insets3f(4f, 12f, 0f, 14f));

            // The panel only reserves the room; track and fill are drawn as
            // plain quads in it, indented to start under the words, since a
            // layout would stretch a background to the card's full width.
            float indent = 12f + iconSize + 6f;
            bar = new Panel(indent + barWidth + 14f, barHeight + 5f);
            bar.setBackground(null);
            Geometry track = new Geometry("gauge-track", new Quad(barWidth, barHeight));
            track.setMaterial(GuiGlobals.getInstance().createMaterial(
                    new ColorRGBA(0f, 0f, 0f, 0.6f), false).getMaterial());
            track.getMaterial().getAdditionalRenderState().setBlendMode(
                    com.jme3.material.RenderState.BlendMode.Alpha);
            track.setLocalTranslation(indent, -(barHeight + 1f), 0.3f);
            bar.attachChild(track);
            fillMaterial = GuiGlobals.getInstance().createMaterial(ColorRGBA.Green, false).getMaterial();
            fill = new Geometry("gauge", new Quad(1f, barHeight - 2f));
            fill.setMaterial(fillMaterial);
            fill.setLocalTranslation(indent + 1f, -barHeight, 0.5f);
            bar.attachChild(fill);
        }

        void show(Picker.Gauge g) {
            if (g.icon != icon) {
                icon = g.icon;
                IconComponent pic = new IconComponent(StatIcons.texture(icon),
                        new Vector2f(iconSize / StatIcons.TEX, iconSize / StatIcons.TEX), 0f, 0f, 0.1f, false);
                pic.setHAlignment(HAlignment.Left);
                pic.setVAlignment(VAlignment.Center);
                pic.setMargin(0f, 0f);
                caption.setIcon(pic);
            }
            if (!g.text.equals(text)) {
                text = g.text;
                caption.setText(text);
            }
            caption.setColor(UiStyle.hud());
            fill.setLocalScale(Math.max(0.001f, (barWidth - 2f) * g.value), 1f, 1f);
            fillMaterial.setColor("Color", g.colour);
        }
    }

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

        iconSize = Math.round(fontSize * 1.35f);
        barWidth = Math.round(fontSize * 12f);
        barHeight = Math.max(7f, Math.round(fontSize * 0.5f));
        gaugeBox = panel.addChild(new Container());
        gaugeBox.setBackground(null);
        gaugeBox.setInsets(new Insets3f(4f, 0f, 0f, 0f));
        for (int i = 0; i < MAX_GAUGES; i++) {
            rows.add(new GaugeRow(fontSize));
        }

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
        update(title, rows, accent, java.util.Collections.emptyList());
    }

    public void update(String title, String rows, ColorRGBA accent, List<Picker.Gauge> gauges) {
        showGauges(gauges);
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

    private void showGauges(List<Picker.Gauge> gauges) {
        int n = Math.min(MAX_GAUGES, gauges.size());
        if (n != shownGauges) {
            // Only when the count changes is the box rebuilt: a new kind of
            // selection, not every refresh.
            gaugeBox.clearChildren();
            for (int i = 0; i < n; i++) {
                gaugeBox.addChild(this.rows.get(i).caption);
                gaugeBox.addChild(this.rows.get(i).bar);
            }
            shownGauges = n;
        }
        for (int i = 0; i < n; i++) {
            this.rows.get(i).show(gauges.get(i));
        }
    }

    private void setVisible(boolean visible) {
        panel.setCullHint(visible ? Spatial.CullHint.Inherit : Spatial.CullHint.Always);
    }
}
