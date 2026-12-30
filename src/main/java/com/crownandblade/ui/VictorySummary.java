package com.crownandblade.ui;

import com.crownandblade.core.I18n;
import com.crownandblade.world.Settlement;
import com.jme3.asset.AssetManager;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector3f;
import com.jme3.scene.Node;
import com.simsilica.lemur.Container;
import com.simsilica.lemur.HAlignment;
import com.simsilica.lemur.Insets3f;
import com.simsilica.lemur.Label;
import java.util.List;

/**
 * The account of a won region: how long it took, what it cost, what was
 * taken, and who marches on to the next one. A campaign is a string of
 * regions, and this is where one ends and the next begins - the moment the
 * player sees that the men he kept alive come with him.
 */
public final class VictorySummary {

    private final Node root = new Node("victory-summary");

    /** Takes the summary off the screen, for the band's march away. */
    public void hide() {
        root.removeFromParent();
    }

    /**
     * @param veterans each one's kills and weapon ordinal (-1 for none)
     */
    public VictorySummary(Node parent, AssetManager assets, float width, float height, float fontSize,
                          String region, int days, int villages, int total, int slain, int lost,
                          List<int[]> veterans, int renown) {
        root.attachChild(CommandBar.flat(assets, "victory-dim", 0, 0, width, height,
                new ColorRGBA(0f, 0f, 0f, 0.45f)));
        float size = Math.max(11f, Math.min(fontSize * 0.85f, height / 34f));
        Container panel = new Container();
        panel.setInsets(UiStyle.insets(16f, 26f, 16f, 26f));
        line(panel, I18n.get("battle.victory", region), size * 1.5f, UiStyle.TEXT_HOT, 12f);
        line(panel, I18n.get("summary.days", days), size, UiStyle.TEXT, 2f);
        line(panel, I18n.get("summary.villages", villages, total), size, UiStyle.TEXT, 2f);
        line(panel, I18n.get("summary.fighting", slain, lost), size, UiStyle.TEXT, 10f);
        if (veterans.isEmpty()) {
            line(panel, I18n.get("summary.noveterans"), size, UiStyle.TEXT, 2f);
        } else {
            line(panel, I18n.get("summary.veterans", veterans.size()), size, UiStyle.TEXT_HOT, 4f);
            StringBuilder b = new StringBuilder();
            for (int[] v : veterans) {
                if (b.length() > 0) {
                    b.append("   ");
                }
                String arm = v[1] < 0 ? I18n.get("summary.unarmed")
                        : I18n.get("loot." + Settlement.Weapon.values()[v[1]].name().toLowerCase(java.util.Locale.ROOT));
                b.append(I18n.get("summary.veteran", arm, v[0]));
            }
            line(panel, b.toString(), size * 0.9f, UiStyle.TEXT, 2f);
        }
        if (renown > 0) {
            line(panel, I18n.get("summary.renown", renown), size, UiStyle.TEXT, 2f);
        }
        line(panel, I18n.get("battle.continue"), size * 0.85f, CommandBar.DIM, 0f).setInsets(
                UiStyle.insets(12f, 0f, 0f, 0f));
        Vector3f s = panel.getPreferredSize();
        float scale = Math.min(1f, (width - 24f) / s.x);
        panel.setLocalScale(scale);
        panel.setLocalTranslation(Math.round(width * 0.5f - s.x * scale * 0.5f),
                Math.round(height * 0.55f + s.y * scale * 0.5f), 1f);
        root.attachChild(panel);
        root.setLocalTranslation(0f, 0f, 29f);
        parent.attachChild(root);
    }

    private static Label line(Container panel, String text, float size, ColorRGBA colour, float below) {
        Label l = panel.addChild(new Label(text));
        Type.set(l, size);
        l.setColor(colour);
        l.setTextHAlignment(HAlignment.Center);
        l.setInsets(UiStyle.insets(0f, 0f, below, 0f));
        return l;
    }
}
