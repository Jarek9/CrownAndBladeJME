package com.crownandblade.ui;

import com.crownandblade.core.Campaign;
import com.crownandblade.core.I18n;
import com.crownandblade.world.RegionTraits;
import com.crownandblade.world.WorldMap;
import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.material.RenderState.BlendMode;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.shape.Quad;
import com.simsilica.lemur.Container;
import com.simsilica.lemur.GuiGlobals;
import com.simsilica.lemur.HAlignment;
import com.simsilica.lemur.Insets3f;
import com.simsilica.lemur.Label;
import com.simsilica.lemur.VAlignment;
import com.simsilica.lemur.component.IconComponent;

/**
 * What is on the screen while a region is built: the evening sky of the
 * title, and on an oak board the region itself - its name, the land drawn
 * close, what it holds in store - with a bar under it that fills stage by
 * stage and a line saying what is being done. The wait is spent reading
 * about the country about to be marched into, not staring at a frozen map.
 */
final class LoadingScreen {

    private static final int PREVIEW = 200;

    private final Node root = new Node("loading");
    private final TitleBackdrop backdrop;
    private final Label doing;
    private final Geometry fill;
    private final float barWidth;

    LoadingScreen(Node parent, AssetManager assets, float width, float height, float fontSize,
                  WorldMap world, Campaign campaign, int region, String first,
                  java.util.List<String> saved) {
        this.width = width;
        backdrop = new TitleBackdrop(assets, width, height, campaign.worldSeed());
        root.attachChild(backdrop.node());

        Container board = new Container();
        board.setBackground(MenuPlaque.background());
        Label title = board.addChild(new Label(I18n.get("map.card.title", Campaign.label(region))));
        title.setFontSize(fontSize * 1.4f);
        title.setColor(new ColorRGBA(1f, 0.90f, 0.60f, 1f));
        title.setTextHAlignment(HAlignment.Center);
        title.setBackground(null);

        float side = Math.min(height * 0.32f, width * 0.3f);
        Label picture = board.addChild(new Label(""));
        picture.setBackground(null);
        IconComponent icon = new IconComponent(TitleBackdrop.texture(
                WorldMapArt.regionPreview(world, campaign, region, PREVIEW)),
                new Vector2f(side / PREVIEW, side / PREVIEW), 0f, 0f, 0.1f, false);
        icon.setHAlignment(HAlignment.Center);
        icon.setVAlignment(VAlignment.Center);
        picture.setIcon(icon);
        picture.setInsets(new Insets3f(6f, 0f, 8f, 0f));

        // A resumed battle: where it stood when saved, before the region's character.
        for (int i = 0; i < saved.size(); i++) {
            Label l = board.addChild(new Label(saved.get(i)));
            l.setFontSize(fontSize * (i == 0 ? 0.95f : 0.85f));
            l.setColor(i == 0 ? new ColorRGBA(1f, 0.90f, 0.60f, 1f) : new ColorRGBA(0.96f, 0.91f, 0.78f, 1f));
            l.setTextHAlignment(HAlignment.Center);
            l.setBackground(null);
            l.setInsets(new Insets3f(1f, 4f, i == saved.size() - 1 ? 8f : 1f, 4f));
        }

        float iconSize = Math.round(fontSize * 1.1f);
        for (RegionTraits.Trait t : RegionTraits.of(campaign, region).list()) {
            Label l = board.addChild(new Label(I18n.get(t.key()) + ": " + I18n.get(t.key() + ".desc")));
            l.setFontSize(fontSize * 0.85f);
            l.setColor(t.blessing ? new ColorRGBA(0.92f, 0.88f, 0.60f, 1f) : new ColorRGBA(0.98f, 0.70f, 0.58f, 1f));
            l.setMaxWidth(width * 0.42f);
            l.setBackground(null);
            l.setInsets(new Insets3f(2f, 4f, 2f, 4f));
            IconComponent mark = new IconComponent(TitleBackdrop.texture(WorldMapArt.traitIcon(t, 48)),
                    new Vector2f(iconSize / 48f, iconSize / 48f), 0f, 6f, 0.1f, false);
            mark.setHAlignment(HAlignment.Left);
            mark.setVAlignment(VAlignment.Center);
            l.setIcon(mark);
        }
        Vector3f size = board.getPreferredSize();
        float boardTop = height * 0.5f + size.y * 0.5f + fontSize * 1.5f;
        board.setLocalTranslation(width * 0.5f - size.x * 0.5f, boardTop, 5f);
        root.attachChild(board);

        // The bar and the line under the board.
        barWidth = Math.round(Math.max(size.x, width * 0.3f));
        float barHeight = Math.max(8f, Math.round(fontSize * 0.5f));
        float barX = width * 0.5f - barWidth * 0.5f;
        float barY = boardTop - size.y - fontSize * 1.6f;
        root.attachChild(quad("loading-track", barX - 2f, barY - 2f, barWidth + 4f, barHeight + 4f,
                new ColorRGBA(0.06f, 0.05f, 0.04f, 0.85f), 6f));
        fill = quad("loading-fill", barX, barY, 1f, barHeight, new ColorRGBA(0.84f, 0.66f, 0.32f, 1f), 7f);
        root.attachChild(fill);
        doing = new Label("");
        doing.setFontSize(fontSize * 0.85f);
        doing.setColor(new ColorRGBA(0.95f, 0.88f, 0.70f, 1f));
        doing.setBackground(null);
        doing.setLocalTranslation(barX, barY - fontSize * 0.4f, 6f);
        root.attachChild(doing);

        // A word of advice under the bar, changed every few seconds.
        tipBox = new Container();
        tipBox.setBackground(null);
        tip = tipBox.addChild(new Label(""));
        tip.setFontSize(fontSize * 0.8f);
        tip.setColor(new ColorRGBA(0.86f, 0.80f, 0.68f, 1f));
        tip.setBackground(null);
        // A fixed box, the words centred and wrapped in it: two lines at most.
        tipWidth = Math.round(Math.max(barWidth, width * 0.5f));
        tip.setMaxWidth(tipWidth);
        tip.setTextHAlignment(HAlignment.Center);
        tipBox.setPreferredSize(new Vector3f(tipWidth, fontSize * 2.4f, 0f));
        root.attachChild(tipBox);
        tipY = barY - fontSize * 2.2f;
        tipIndex = new java.util.Random(System.nanoTime()).nextInt(TIPS);
        showTip();
        tipSince = System.nanoTime();
        this.barX = barX;
        this.doingY = barY - fontSize * 0.4f;

        parent.attachChild(root);
        progress(0f, first);
    }

    private final float barX, doingY, width;

    /** Number of loadtip.N lines in the language files. */
    private static final int TIPS = 12;
    /** Seconds each tip stays up. Real time: the frames here are uneven. */
    private static final double TIP_SECONDS = 4.5;

    private final Label tip;
    private final Container tipBox;
    private final float tipY, tipWidth;
    private int tipIndex;
    private long tipSince;

    private void showTip() {
        tip.setText(I18n.get("loadtip." + (tipIndex + 1)));
        tipBox.setLocalTranslation(width * 0.5f - tipWidth * 0.5f, tipY, 6f);
    }

    static Geometry quad(String name, float x, float y, float w, float h, ColorRGBA colour, float z) {
        Geometry g = new Geometry(name, new Quad(w, h));
        Material m = GuiGlobals.getInstance().createMaterial(colour, false).getMaterial();
        m.getAdditionalRenderState().setBlendMode(BlendMode.Alpha);
        g.setMaterial(m);
        g.setLocalTranslation(x, y, z);
        return g;
    }

    /**
     * How far the build has got, 0..1, and what it is doing now. Each step
     * blocks its frame, so the bar is set at once rather than eased.
     */
    void progress(float done, String key, Object... args) {
        fill.setLocalScale(Math.max(0.001f, barWidth * Math.min(1f, done)), 1f, 1f);
        String text = I18n.get(key, args);
        if (!text.equals(doing.getText())) {
            doing.setText(text);
            float w = doing.getPreferredSize().x;
            doing.setLocalTranslation(width * 0.5f - w * 0.5f, doingY, 6f);
        }
    }

    void update(float tpf) {
        backdrop.update(Math.min(tpf, 0.05f));
        long now = System.nanoTime();
        if ((now - tipSince) / 1e9 >= TIP_SECONDS) {
            tipSince = now;
            tipIndex = (tipIndex + 1) % TIPS;
            showTip();
        }
    }

    void detach() {
        root.removeFromParent();
    }
}
