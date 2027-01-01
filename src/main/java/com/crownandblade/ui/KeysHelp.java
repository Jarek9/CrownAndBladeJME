package com.crownandblade.ui;

import com.crownandblade.core.I18n;
import com.jme3.asset.AssetManager;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.simsilica.lemur.Container;
import com.simsilica.lemur.HAlignment;
import com.simsilica.lemur.Insets3f;
import com.simsilica.lemur.Label;

/**
 * Every key and click on one sheet, opened with F2 or "?": the map and the
 * camera on the left, the lord's orders on the right. The game holds still
 * while it is open, like the menu.
 */
public final class KeysHelp {

    /** Map and camera: key, then the message key for what it does. */
    private static final String[][] GENERAL = {
        {"help.key.rmb", "help.rmb"},
        {"help.key.shiftrmb", "help.shiftrmb"},
        {"help.key.lmb", "help.lmb"},
        {"help.key.scroll", "help.scroll"},
        {"help.key.wheel", "help.wheel"},
        {"help.key.space", "help.pause"},
        {"+ / -", "help.speed"},
        {"Y / N", "help.answer"},
        {"X", "help.burn"},
        {"V", "help.rescue"},
        {"U", "help.patrol"},
        {"M", "help.sound"},
        {"F", "help.theme"},
        {"F7", "help.fx"},
        {"F8", "help.counter"},
        {"F1", "help.panel"},
        {"F2 / ?", "help.help"},
        {"F5", "help.save"},
        {"Esc", "help.menu"},
    };

    /** The command bar: key and the command it gives. */
    private static final String[][] ORDERS = {
        {"C", "camp"}, {"R", "recruit"}, {"G", "food"}, {"E", "arms"},
        {"T", "trade"}, {"O", "pigeon"}, {"H", "find"}, {"K", "hold"},
        {"B", "retreat"}, {"1", "passive"}, {"2", "neutral"}, {"3", "aggressive"},
        {"P", "promote"}, {"J", "merge"}, {"Tab", "next"}, {"L", "news"},
    };

    private final Node root = new Node("keys-help");
    private final Node parent;

    public KeysHelp(Node parent, AssetManager assets, float width, float height, float fontSize) {
        this.parent = parent;
        root.attachChild(CommandBar.flat(assets, "help-dim", 0, 0, width, height,
                new ColorRGBA(0f, 0f, 0f, 0.55f)));
        // Smaller type on a small window, so both columns always fit.
        float size = Math.max(10f, Math.min(fontSize * 0.78f, height / 42f));
        Container panel = new Container();
        panel.setInsets(UiStyle.insets(12f, 20f, 12f, 20f));
        Label title = panel.addChild(new Label(I18n.get("help.title")), 0, 0);
        Type.set(title, size * 1.35f);
        title.setColor(UiStyle.TEXT_HOT);
        title.setInsets(UiStyle.insets(0f, 0f, 10f, 0f));
        int row = 1;
        for (String[] k : GENERAL) {
            String key = k[0].startsWith("help.") ? I18n.get(k[0]) : k[0];
            cell(panel, key, row, 0, size, true);
            cell(panel, I18n.get(k[1]), row, 1, size, false);
            row++;
        }
        row = 1;
        for (String[] o : ORDERS) {
            cell(panel, o[0], row, 2, size, true);
            cell(panel, I18n.get("cmd." + o[1]) + " - " + I18n.get("tip." + o[1]), row, 3, size, false);
            row++;
        }
        // Under the longer of the two columns, however many lines they have.
        int last = Math.max(GENERAL.length, ORDERS.length) + 1;
        Label close = panel.addChild(new Label(I18n.get("help.close")), last, 0);
        Type.set(close, size * 0.9f);
        close.setColor(CommandBar.DIM);
        close.setInsets(UiStyle.insets(10f, 0f, 0f, 0f));
        Vector3f s = panel.getPreferredSize();
        float scale = Math.min(1f, (width - 24f) / s.x);
        panel.setLocalScale(scale);
        float left = Math.round(width * 0.5f - s.x * scale * 0.5f);
        float top = Math.round(height * 0.5f + s.y * scale * 0.5f);
        panel.setLocalTranslation(left, top, 1f);
        // A dark board under the sheet, so the chronicle and the field behind
        // do not show through the lines.
        com.jme3.scene.Geometry board = CommandBar.flat(assets, "help-board", left, top - s.y * scale,
                s.x * scale, s.y * scale, new ColorRGBA(0.05f, 0.04f, 0.03f, 0.97f));
        board.setLocalTranslation(board.getLocalTranslation().x, board.getLocalTranslation().y, 0.5f);
        root.attachChild(board);
        root.attachChild(panel);
        root.setLocalTranslation(0f, 0f, 31f);
    }

    private static void cell(Container panel, String text, int row, int col, float size, boolean key) {
        Label l = panel.addChild(new Label(text), row, col);
        Type.set(l, size);
        l.setColor(key ? UiStyle.TEXT_HOT : UiStyle.TEXT);
        l.setTextHAlignment(key ? HAlignment.Right : HAlignment.Left);
        l.setInsets(UiStyle.insets(1f, col == 2 ? 28f : 4f, 1f, key ? 10f : 4f));
    }

    public boolean isOpen() {
        return root.getParent() != null;
    }

    public void open() {
        parent.attachChild(root);
    }

    public void close() {
        root.removeFromParent();
    }
}
