package com.crownandblade.ui;

import com.crownandblade.audio.Sfx;
import com.crownandblade.core.I18n;
import com.crownandblade.core.Quality;
import com.jme3.asset.AssetManager;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.simsilica.lemur.Button;
import com.simsilica.lemur.Container;
import com.simsilica.lemur.HAlignment;
import com.simsilica.lemur.Insets3f;
import com.simsilica.lemur.Label;

/**
 * The menu Escape opens over a battle: resume, save, or leave for the world
 * map. The game is paused while it is open, and the map behind it is dimmed
 * so it reads as a menu and not as more HUD.
 */
public final class GameMenu {

    private final Node root = new Node("game-menu");
    private final Node parent;
    private final Label status;
    private final Container panel;
    private final float width, height;

    public GameMenu(Node parent, AssetManager assets, float width, float height, float fontSize,
                    Runnable resume, Runnable save, Runnable graphics, Runnable exit) {
        this.parent = parent;
        this.width = width;
        this.height = height;
        Geometry dim = CommandBar.flat(assets, "menu-dim", 0, 0, width, height,
                new ColorRGBA(0f, 0f, 0f, 0.45f));
        root.attachChild(dim);

        panel = new Container();
        // The same oak board as the title menu.
        panel.setBackground(MenuPlaque.background());
        Label title = panel.addChild(new Label(I18n.get("menu.title")));
        Type.set(title, fontSize * 1.25f);
        title.setColor(UiStyle.TEXT_HOT);
        title.setTextHAlignment(HAlignment.Center);
        titleLabel = title;
        title.setInsets(UiStyle.insets(0f, 0f, 12f, 0f));
        add(StatIcons.Icon.NEXT, I18n.get("menu.resume") + "  [Esc]", fontSize, resume);
        add(StatIcons.Icon.SCROLL, I18n.get("menu.save") + "  [F5]", fontSize, save);
        int at = buttons.size();
        add(StatIcons.Icon.STAR, Quality.label(), fontSize, () -> {
            Quality.next();
            graphics.run();
            buttons.get(at).setText(Quality.label());
        });
        add(StatIcons.Icon.DOOR, I18n.get("menu.exit"), fontSize, exit);
        status = panel.addChild(new Label(" "));
        Type.set(status, fontSize * 0.75f);
        status.setColor(CommandBar.DIM);
        status.setTextHAlignment(HAlignment.Center);
        status.setInsets(UiStyle.insets(10f, 0f, 0f, 0f));
        layout();
        root.attachChild(panel);
        root.setLocalTranslation(0f, 0f, 30f);
    }

    private void add(StatIcons.Icon icon, String text, float fontSize, Runnable action) {
        Button b = panel.addChild(new Button(text));
        buttons.add(b);
        Type.set(b, fontSize);
        UiStyle.decorate(b);
        float size = Math.round(fontSize * 1.25f);
        com.simsilica.lemur.component.IconComponent pic = new com.simsilica.lemur.component.IconComponent(
                StatIcons.texture(icon, size), new com.jme3.math.Vector2f(1f, 1f),
                8f, 0f, 0.1f, false);
        pic.setHAlignment(HAlignment.Left);
        pic.setVAlignment(com.simsilica.lemur.VAlignment.Center);
        b.setIcon(pic);
        b.setTextHAlignment(HAlignment.Left);
        // Lemur sizes the button for icon and text but not the gap between
        // them; without this the last letters run off the face.
        Vector3f pref = b.getPreferredSize();
        b.setPreferredSize(new Vector3f(pref.x + UiStyle.px(14f), pref.y, pref.z));
        b.setInsets(UiStyle.insets(8f, 30f, 8f, 30f));
        b.addCommands(Button.ButtonAction.HighlightOn, src -> Sfx.play(Sfx.Cue.HOVER));
        b.addClickCommands(src -> {
            Sfx.play(Sfx.Cue.CLICK);
            action.run();
        });
    }

    private void layout() {
        Vector3f s = panel.getPreferredSize();
        panel.setLocalTranslation(Math.round(width * 0.5f - s.x * 0.5f),
                Math.round(height * 0.5f + s.y * 0.5f), 1f);
    }

    private final java.util.List<Button> buttons = new java.util.ArrayList<>();
    private Label titleLabel;

    public void refreshColours() {
        for (Button b : buttons) {
            b.setColor(UiStyle.TEXT);
            b.setBackground(UiStyle.bevelled(UiStyle.BUTTON));
        }
        titleLabel.setColor(UiStyle.TEXT_HOT);
        status.setColor(CommandBar.DIM);
    }

    public void setStatus(String text) {
        status.setText(text);
        layout();
    }

    public boolean isOpen() {
        return root.getParent() != null;
    }

    public void open() {
        setStatus(" ");
        parent.attachChild(root);
    }

    public void close() {
        root.removeFromParent();
    }
}
