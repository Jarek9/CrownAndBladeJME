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
    private final Container body;
    private final List<Label> lines = new ArrayList<>();
    private final List<StatIcons.Icon> lineIcons = new ArrayList<>();
    private final float fontSize;
    private final Node parent;
    /** The note beside the card while the cursor rests on a gauge. */
    private final Label tip;
    private GaugeRow hovered;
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
        String hint = "";

        GaugeRow(float fontSize) {
            caption = new Label("");
            Type.set(caption, fontSize);
            caption.setColor(UiStyle.hud());
            caption.setTextVAlignment(VAlignment.Center);
            caption.setInsets(UiStyle.insets(4f, 12f, 0f, 14f));

            // The panel only reserves the room; track and fill are drawn as
            // plain quads in it, indented to start under the words, since a
            // layout would stretch a background to the card's full width.
            float indent = UiStyle.px(12f) + iconSize + UiStyle.px(6f), hair = UiStyle.px(1f);
            bar = new Panel(indent + barWidth + UiStyle.px(14f), barHeight + UiStyle.px(5f));
            bar.setBackground(null);
            Geometry track = new Geometry("gauge-track", new Quad(barWidth, barHeight));
            track.setMaterial(GuiGlobals.getInstance().createMaterial(
                    new ColorRGBA(0f, 0f, 0f, 0.6f), false).getMaterial());
            track.getMaterial().getAdditionalRenderState().setBlendMode(
                    com.jme3.material.RenderState.BlendMode.Alpha);
            track.setLocalTranslation(indent, -(barHeight + hair), 0.3f);
            bar.attachChild(track);
            fillMaterial = GuiGlobals.getInstance().createMaterial(ColorRGBA.Green, false).getMaterial();
            fill = new Geometry("gauge", new Quad(1f, barHeight - 2f * hair));
            fill.setMaterial(fillMaterial);
            fill.setLocalTranslation(indent + hair, -barHeight, 0.5f);
            // Rounded like a tube of glass, whatever colour is in it.
            fillMaterial.setTexture("ColorMap", UiStyle.tube());
            bar.attachChild(fill);

            // Resting the cursor on a gauge explains it in a note beside
            // the card: what is measured, and what a full bar means.
            com.simsilica.lemur.event.DefaultMouseListener hover = new com.simsilica.lemur.event.DefaultMouseListener() {
                @Override
                public void mouseEntered(com.jme3.input.event.MouseMotionEvent event,
                        Spatial target, Spatial capture) {
                    hovered = GaugeRow.this;
                    showTip();
                }

                @Override
                public void mouseExited(com.jme3.input.event.MouseMotionEvent event,
                        Spatial target, Spatial capture) {
                    if (hovered == GaugeRow.this) {
                        hovered = null;
                        showTip();
                    }
                }
            };
            com.simsilica.lemur.event.MouseEventControl.addListenersToSpatial(caption, hover);
            com.simsilica.lemur.event.MouseEventControl.addListenersToSpatial(bar, hover);
        }

        void show(Picker.Gauge g) {
            if (g.icon != icon) {
                icon = g.icon;
                caption.setIcon(icon(icon));
            }
            if (!g.hint.equals(hint)) {
                hint = g.hint;
                if (hovered == this) {
                    showTip();
                }
            }
            if (!g.text.equals(text)) {
                text = g.text;
                caption.setText(text);
            }
            caption.setColor(UiStyle.hud());
            fill.setLocalScale(Math.max(0.001f, (barWidth - 2f * UiStyle.px(1f)) * g.value), 1f, 1f);
            fillMaterial.setColor("Color", g.colour);
        }
    }

    private IconComponent icon(StatIcons.Icon icon) {
        IconComponent pic = new IconComponent(StatIcons.texture(icon, iconSize),
                new Vector2f(1f, 1f), UiStyle.px(4f), 0f, 0.1f, false);
        pic.setHAlignment(HAlignment.Left);
        pic.setVAlignment(VAlignment.Center);
        return pic;
    }

    public StatsPanel(Node parent, float x, float y, float fontSize) {
        this.x = x;
        this.y = y;
        this.fontSize = fontSize;
        this.parent = parent;

        panel = new Container();
        panel.setInsets(UiStyle.insets(0f, 0f, 8f, 0f));
        // Denser backing than the default panel: the stats sit over terrain,
        // not over an empty menu screen.
        panel.setBackground(UiStyle.framed(new ColorRGBA(0.05f, 0.045f, 0.04f, 0.88f)));

        bannerBackground = new QuadBackgroundComponent(new ColorRGBA(0.3f, 0.3f, 0.3f, 0.9f));
        banner = panel.addChild(new Label(""));
        Type.set(banner, fontSize * 1.15f);
        banner.setColor(new ColorRGBA(1f, 0.97f, 0.88f, 1f));
        banner.setTextHAlignment(HAlignment.Center);
        banner.setInsets(UiStyle.insets(6f, 16f, 6f, 16f));
        banner.setBackground(bannerBackground);

        iconSize = Math.round(fontSize * 1.35f);
        barWidth = Math.round(fontSize * 12f);
        barHeight = Math.max(7f, Math.round(fontSize * 0.5f));
        gaugeBox = panel.addChild(new Container());
        gaugeBox.setBackground(null);
        gaugeBox.setInsets(UiStyle.insets(4f, 0f, 0f, 0f));
        for (int i = 0; i < MAX_GAUGES; i++) {
            rows.add(new GaugeRow(fontSize));
        }

        body = panel.addChild(new Container());
        body.setBackground(null);
        body.setInsets(UiStyle.insets(6f, 0f, 2f, 0f));

        tip = new Label("");
        Type.set(tip, fontSize * 0.92f);
        tip.setColor(new ColorRGBA(1f, 0.96f, 0.86f, 1f));
        tip.setInsets(UiStyle.insets(5f, 9f, 5f, 9f));
        tip.setBackground(UiStyle.framed(new ColorRGBA(0.10f, 0.08f, 0.05f, 0.94f)));
        tip.setMaxWidth(fontSize * 20f);
        tip.setCullHint(Spatial.CullHint.Always);
        parent.attachChild(tip);

        panel.setLocalTranslation(x, y, 12f);
        parent.attachChild(panel);
        setVisible(false);
    }

    /** Places the hovered gauge's note to the right of the card, level with it. */
    private void showTip() {
        boolean on = hovered != null && !hovered.hint.isEmpty()
                && panel.getCullHint() != Spatial.CullHint.Always;
        if (!on) {
            tip.setCullHint(Spatial.CullHint.Always);
            return;
        }
        tip.setText(hovered.hint);
        com.jme3.math.Vector3f at = hovered.caption.getWorldTranslation();
        tip.setLocalTranslation(x + panel.getSize().x + UiStyle.px(8f), at.y, 14f);
        tip.setCullHint(Spatial.CullHint.Inherit);
    }

    /**
     * The rows under the gauges, one label each, so a row can carry its
     * pictogram. A row arrives as text, or as mark, icon name, mark, text.
     */
    private void showLines(String rows) {
        String[] parts = rows.split("\n");
        float indent = 12f + (iconSize + UiStyle.px(4f)) / UiStyle.unit();
        while (lines.size() < parts.length) {
            Label l = new Label("");
            l.setInsets(UiStyle.insets(1f, indent, 1f, 14f));
            Type.set(l, fontSize);
            l.setTextVAlignment(VAlignment.Center);
            lines.add(l);
            lineIcons.add(null);
        }
        if (body.getLayout().getChildren().size() != parts.length) {
            body.clearChildren();
            for (int i = 0; i < parts.length; i++) {
                body.addChild(lines.get(i));
            }
        }
        for (int i = 0; i < parts.length; i++) {
            Label l = lines.get(i);
            String text = parts[i];
            StatIcons.Icon icon = null;
            if (text.length() > 2 && text.charAt(0) == Picker.ICON_MARK) {
                int end = text.indexOf(Picker.ICON_MARK, 1);
                icon = StatIcons.Icon.valueOf(text.substring(1, end));
                text = text.substring(end + 1);
            }
            if (icon != lineIcons.get(i)) {
                lineIcons.set(i, icon);
                l.setIcon(icon == null ? null : icon(icon));
                // A row without a picture still lines its words up with the rest.
                l.setInsets(UiStyle.insets(1f, icon == null ? indent : 12f, 1f, 14f));
            }
            if (!text.equals(l.getText())) {
                l.setText(text);
            }
            l.setColor(UiStyle.hud());
        }
    }

    /** Follows the interface theme: the panel's backing and its text. */
    public void refreshColours() {
        panel.setBackground(UiStyle.framed(UiStyle.DOCK));
        for (Label l : lines) {
            l.setColor(UiStyle.hud());
        }
    }

    public void update(String title, String rows, ColorRGBA accent) {
        update(title, rows, accent, java.util.Collections.emptyList());
    }

    public void update(String title, String rows, ColorRGBA accent, List<Picker.Gauge> gauges) {
        showGauges(gauges);
        if (rows == null || rows.isEmpty()) {
            setVisible(false);
            hovered = null;
            showTip();
            return;
        }
        if (!title.equals(shownTitle)) {
            shownTitle = title;
            banner.setText(title);
        }
        if (!rows.equals(shownBody)) {
            shownBody = rows;
            showLines(rows);
        }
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
