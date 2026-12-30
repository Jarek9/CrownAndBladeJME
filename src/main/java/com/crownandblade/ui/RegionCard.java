package com.crownandblade.ui;

import com.crownandblade.core.Campaign;
import com.crownandblade.core.I18n;
import com.crownandblade.world.Region;
import com.crownandblade.world.RegionTraits;
import com.crownandblade.world.WorldMap;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.texture.Texture2D;
import com.simsilica.lemur.Container;
import com.simsilica.lemur.HAlignment;
import com.simsilica.lemur.Insets3f;
import com.simsilica.lemur.Label;
import com.simsilica.lemur.VAlignment;
import com.simsilica.lemur.component.IconComponent;
import com.simsilica.lemur.component.QuadBackgroundComponent;
import java.util.HashMap;
import java.util.Map;

/**
 * The card beside the world map for the region under the cursor: the land
 * itself, drawn close, and what a march there would meet - how many
 * villages, how many rival houses, how hard, what the ground is made of and
 * what the region holds in store, each said in words. The chart's little
 * marks tell a player there is something; the card tells him what.
 */
final class RegionCard {

    /** Side of the preview, in texture pixels. */
    /** Most pixels a picture is painted with: it is wanted the moment the pointer comes over a region. */
    private static final int PREVIEW = 440;

    private final Container panel;
    private final WorldMap map;
    private final Campaign campaign;
    private final float fontSize, previewSize, maxWidth;
    private final float x, top;
    private final Map<Integer, Texture2D> previews = new HashMap<>();
    private int shown = -1;

    /**
     * @param x left edge of the card
     * @param top top edge of the card
     * @param maxWidth widest the card may grow
     */
    RegionCard(Node parent, WorldMap map, Campaign campaign, float x, float top, float maxWidth,
               float fontSize) {
        this.map = map;
        this.campaign = campaign;
        this.x = x;
        this.top = top;
        this.maxWidth = maxWidth;
        this.fontSize = fontSize;
        this.previewSize = Math.round(Math.min(maxWidth - UiStyle.px(72f), fontSize * 11f));
        panel = new Container();
        panel.setBackground(MenuPlaque.background());
        panel.setCullHint(Spatial.CullHint.Always);
        parent.attachChild(panel);
    }

    /** Shows the card for a region, or hides it for -1 and for land not yet open. */
    void show(int region) {
        if (region == shown) {
            return;
        }
        shown = region;
        if (region < 0 || !campaign.isUnlocked(region)) {
            panel.setCullHint(Spatial.CullHint.Always);
            return;
        }
        panel.clearChildren();
        int difficulty = Campaign.column(region) + Campaign.row(region);

        Label title = line(I18n.get("map.card.title", Campaign.label(region)), fontSize * 1.15f,
                new ColorRGBA(1f, 0.90f, 0.60f, 1f));
        title.setTextHAlignment(HAlignment.Center);

        Label picture = panel.addChild(new Label(""));
        picture.setBackground(null);
        IconComponent icon = new IconComponent(preview(region),
                new Vector2f(previewSize / picturePixels(), previewSize / picturePixels()), 0f, 0f, 0.1f, false);
        icon.setHAlignment(HAlignment.Center);
        icon.setVAlignment(VAlignment.Center);
        picture.setIcon(icon);
        picture.setInsets(UiStyle.insets(2f, 0f, 6f, 0f));

        ColorRGBA text = new ColorRGBA(0.96f, 0.91f, 0.78f, 1f);
        if (campaign.isConquered(region)) {
            line(I18n.get("map.card.conquered"), fontSize * 0.9f, text);
        } else {
            line(I18n.get("map.card.villages", Region.villageCount(difficulty))
                    + "    " + I18n.get("map.card.rivals", Region.rivalCount(difficulty)), fontSize * 0.9f, text);
            line(I18n.get("map.card.difficulty", I18n.get("map.card.diff" + level(difficulty))),
                    fontSize * 0.9f, text);
        }
        int[] ground = ground(region);
        line(I18n.get("map.card.terrain", ground[0], ground[1], ground[2]), fontSize * 0.9f, text);

        java.util.List<RegionTraits.Trait> traits = RegionTraits.of(campaign, region).list();
        if (traits.isEmpty()) {
            line(I18n.get("map.card.nomarks"), fontSize * 0.85f, new ColorRGBA(0.85f, 0.80f, 0.68f, 1f));
        }
        float iconSize = Math.round(fontSize * 1.1f);
        for (RegionTraits.Trait t : traits) {
            Label l = line(I18n.get(t.key()) + ": " + I18n.get(t.key() + ".desc"), fontSize * 0.85f,
                    t.blessing ? new ColorRGBA(0.92f, 0.88f, 0.60f, 1f) : new ColorRGBA(0.98f, 0.70f, 0.58f, 1f));
            IconComponent mark = new IconComponent(TitleBackdrop.texture(WorldMapArt.traitIcon(t, (int) iconSize)),
                    new Vector2f(1f, 1f), 0f, UiStyle.px(6f), 0.1f, false);
            mark.setHAlignment(HAlignment.Left);
            mark.setVAlignment(VAlignment.Center);
            l.setIcon(mark);
        }
        if (!campaign.isConquered(region)) {
            line(I18n.get("map.card.choose"), fontSize * 0.8f, new ColorRGBA(0.80f, 0.74f, 0.60f, 1f))
                    .setInsets(UiStyle.insets(6f, 4f, 0f, 4f));
        }
        Vector3f size = panel.getPreferredSize();
        panel.setLocalTranslation(x, top, 8f);
        if (size.y > top - UiStyle.px(8f)) {
            panel.setLocalTranslation(x, Math.max(size.y + UiStyle.px(8f), top), 8f);
        }
        panel.setCullHint(Spatial.CullHint.Inherit);
    }

    private Label line(String text, float size, ColorRGBA colour) {
        Label l = panel.addChild(new Label(text));
        Type.set(l, size);
        l.setColor(colour);
        l.setMaxWidth(maxWidth - UiStyle.px(72f));
        l.setInsets(UiStyle.insets(2f, 4f, 2f, 4f));
        l.setBackground(null);
        return l;
    }

    /** 0 easy, 1 moderate, 2 hard, 3 very hard, by distance from the first landing. */
    static int level(int difficulty) {
        return difficulty < 3 ? 0 : difficulty < 7 ? 1 : difficulty < 12 ? 2 : 3;
    }

    /** Shares of the region's ground in percent: water, forest, hills and mountains. */
    private int[] ground(int region) {
        int n = 48, water = 0, forest = 0, hills = 0;
        float c = Campaign.column(region), r = Campaign.row(region);
        for (int j = 0; j < n; j++) {
            for (int i = 0; i < n; i++) {
                float u = (c + (i + 0.5f) / n) / Campaign.GRID, v = (r + (j + 0.5f) / n) / Campaign.GRID;
                switch (map.terrainAt(u, v)) {
                    case DEEP:
                    case WATER:
                        water++;
                        break;
                    case FOREST:
                        forest++;
                        break;
                    case HILLS:
                    case MOUNTAIN:
                    case SNOW:
                        hills++;
                        break;
                    default:
                        break;
                }
            }
        }
        float all = n * n / 100f;
        return new int[] {Math.round(water / all), Math.round(forest / all), Math.round(hills / all)};
    }

    private int picturePixels() {
        return Math.min(PREVIEW, (int) previewSize);
    }

    private Texture2D preview(int region) {
        return previews.computeIfAbsent(region,
                r -> TitleBackdrop.texture(WorldMapArt.regionPreview(map, campaign, r, picturePixels())));
    }
}
