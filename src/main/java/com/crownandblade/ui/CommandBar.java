package com.crownandblade.ui;

import com.crownandblade.audio.Sfx;
import com.crownandblade.core.I18n;
import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.material.RenderState;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector3f;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.shape.Quad;
import com.simsilica.lemur.Button;
import com.simsilica.lemur.HAlignment;
import com.simsilica.lemur.Insets3f;
import com.simsilica.lemur.Label;
import com.simsilica.lemur.VAlignment;
import com.simsilica.lemur.component.QuadBackgroundComponent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The command dock along the bottom of the battle screen.
 *
 * One panel, one style, three parts: on the left a card for the band under
 * command - who leads it, how hurt he is, how many men and how much food;
 * in the middle the orders, each a button with its key in a cap in the
 * corner; and across the top of the dock a single line that says what the
 * button under the mouse does, or how the mouse works when it is over the
 * map. Everything the old loose help line said now lives in that one place.
 */
public final class CommandBar {

    public enum Command {
        CAMP("cmd.camp", "C", 0),
        RECRUIT("cmd.recruit", "R", 0),
        FOOD("cmd.food", "G", 0),
        ARMS("cmd.arms", "E", 0),
        TRADE("cmd.trade", "T", 0),
        PIGEON("cmd.pigeon", "O", 0),
        FIND("cmd.find", "H", 0),
        HOLD("cmd.hold", "K", 0),
        PASSIVE("cmd.passive", "1", 1),
        NEUTRAL("cmd.neutral", "2", 1),
        AGGRESSIVE("cmd.aggressive", "3", 1),
        PROMOTE("cmd.promote", "P", 1),
        MERGE("cmd.merge", "J", 1),
        NEXT("cmd.next", "Tab", 1),
        NEWS("cmd.news", "L", 1),
        RETREAT("cmd.retreat", "B", 1);

        final String key;
        final String hotkey;
        /** Upper row: dealings; lower row: how the band behaves and who leads it. */
        final int row;

        Command(String key, String hotkey, int row) {
            this.key = key;
            this.hotkey = hotkey;
            this.row = row;
        }
    }

    // The theme's shared colours, so dock, top bar and menu change as one.
    static final ColorRGBA PANEL = UiStyle.DOCK;
    static final ColorRGBA RULE = UiStyle.RULE;
    static final ColorRGBA DIM = UiStyle.DIM;
    private static final ColorRGBA CAP = UiStyle.CAP;
    private static final ColorRGBA ACTIVE = UiStyle.ACTIVE;
    private static final ColorRGBA BUTTON = UiStyle.BUTTON;
    private static final ColorRGBA BUTTON_HOT = UiStyle.BUTTON_HOT;

    private final List<Button> buttons = new ArrayList<>();
    private final List<Label> caps = new ArrayList<>();
    private ColorRGBA bandColour = ColorRGBA.White;

    private final Node root = new Node("command-dock");
    private final Node parent;
    private final AssetManager assets;
    private final float height;
    private final float pad;
    private final Label tip;
    private String defaultTip = "";
    private final Label cardTitle, cardBody;
    private final Geometry hpFill;
    private final float hpWidth;
    private final List<Button> postureButtons = new ArrayList<>();

    /**
     * @param reserveRight screen width kept clear on the right, for the minimap
     */
    public CommandBar(Node parent, AssetManager assets, float screenWidth, float fontSize,
                      float reserveRight, Consumer<Command> action) {
        this.parent = parent;
        this.assets = assets;
        this.pad = Math.round(fontSize * 0.5f);
        float buttonFont = fontSize * 0.72f;
        float capFont = fontSize * 0.55f;
        float buttonH = Math.round(buttonFont * 2.0f);
        float gap = Math.round(fontSize * 0.25f);
        float tipFont = fontSize * 0.72f;
        float tipH = Math.round(tipFont * 1.7f);
        height = pad + tipH + 2 * buttonH + gap + pad;

        // Backing and the gold rule along its top edge.
        Geometry dockBg = quad("dock-bg", 0, 0, screenWidth, height, PANEL);
        // A faint fall of light down the dock: a panel, not a flat stripe.
        dockBg.getMaterial().setTexture("ColorMap", UiStyle.board(Math.round(screenWidth), Math.round(height)));
        root.attachChild(dockBg);
        root.attachChild(quad("dock-rule", 0, height, screenWidth, UiStyle.px(2f), RULE));
        root.attachChild(quad("dock-lip", 0, height - UiStyle.px(1f), screenWidth, UiStyle.px(1f), new ColorRGBA(0f, 0f, 0f, 0.55f)));

        // ---- card -------------------------------------------------------
        float cardW = Math.round(screenWidth * 0.19f);
        cardTitle = label("", fontSize * 0.86f, UiStyle.TEXT_HOT);
        cardTitle.setLocalTranslation(pad, height - pad, 1f);
        root.attachChild(cardTitle);
        hpWidth = cardW - 2 * pad;
        float hpY = height - pad - fontSize * 1.25f;
        root.attachChild(quad("hp-back", pad, hpY, hpWidth, UiStyle.px(5f), new ColorRGBA(0.25f, 0.05f, 0.04f, 1f)));
        hpFill = quad("hp-fill", pad, hpY, hpWidth, UiStyle.px(5f), new ColorRGBA(0.92f, 0.25f, 0.17f, 1f));
        hpFill.getMaterial().setTexture("ColorMap", UiStyle.tube());
        root.attachChild(hpFill);
        cardBody = label("", fontSize * 0.66f, UiStyle.TEXT);
        cardBody.setLocalTranslation(pad, hpY - gap, 1f);
        root.attachChild(cardBody);
        root.attachChild(quad("card-rule", cardW, pad, UiStyle.px(1f), height - 2 * pad, UiStyle.DIM));

        // ---- orders -----------------------------------------------------
        float left = cardW + pad * 2;
        float right = screenWidth - reserveRight - pad;
        int perRow = 8;
        float buttonW = Math.round((right - left - gap * (perRow - 1)) / perRow);
        tip = label("", tipFont, DIM);
        tip.setLocalTranslation(left, height - pad + 2f, 1f);
        root.attachChild(tip);

        int[] column = new int[2];
        for (Command c : Command.values()) {
            Button b = new Button(I18n.get(c.key));
            Type.set(b, buttonFont);
            b.setTextHAlignment(HAlignment.Left);
            b.setTextVAlignment(VAlignment.Center);
            b.setInsets(UiStyle.insets(0f, 0f, 0f, 0f));
            b.setBackground(UiStyle.bevelled(BUTTON));
            b.setColor(UiStyle.TEXT);
            b.setPreferredSize(new Vector3f(buttonW, buttonH, 0f));
            float x = left + column[c.row]++ * (buttonW + gap);
            float y = height - pad - tipH - c.row * (buttonH + gap);
            b.setLocalTranslation(x, y, 2f);

            // Its pictogram at the left, the word just after it.
            float icon = Math.round(buttonH * 0.62f);
            com.simsilica.lemur.component.IconComponent pic = new com.simsilica.lemur.component.IconComponent(
                    TitleBackdrop.texture(CommandIcons.paint(c, (int) icon)),
                    new com.jme3.math.Vector2f(1f, 1f),
                    UiStyle.px(5f), 0f, 0.1f, false);
            pic.setHAlignment(HAlignment.Left);
            pic.setVAlignment(VAlignment.Center);
            b.setIcon(pic);
            // Where the screen is narrow for its height a long word is set a little smaller, instead of over the edge.
            float room = buttonW - icon - 2f * UiStyle.px(5f);
            for (float px = Math.round(buttonFont); px > buttonFont * 0.65f && Type.width(I18n.get(c.key), px) > room; px--) {
                Type.set(b, px - 1f);
            }

            // The key in a small dark cap in the top right corner.
            Label cap = label(c.hotkey, capFont, DIM);
            cap.setBackground(new QuadBackgroundComponent(CAP));
            cap.setInsets(UiStyle.insets(1f, 4f, 1f, 4f));
            Vector3f cs = cap.getPreferredSize();
            cap.setLocalTranslation(buttonW - cs.x - UiStyle.px(3f), -UiStyle.px(3f), 1f);
            b.attachChild(cap);
            caps.add(cap);
            buttons.add(b);

            String help = I18n.get("tip." + c.name().toLowerCase(java.util.Locale.ROOT));
            String name = I18n.get(c.key);
            b.addCommands(Button.ButtonAction.HighlightOn, src -> {
                if (!isActive(src)) {
                    src.setBackground(UiStyle.bevelled(BUTTON_HOT));
                }
                src.setColor(UiStyle.TEXT_HOT);
                tip.setText(name + " [" + c.hotkey + "]  -  " + help);
                tip.setColor(UiStyle.TEXT);
            });
            b.addCommands(Button.ButtonAction.HighlightOff, src -> {
                if (!isActive(src)) {
                    src.setBackground(UiStyle.bevelled(BUTTON));
                }
                src.setColor(UiStyle.TEXT);
                tip.setText(defaultTip);
                tip.setColor(DIM);
            });
            b.addClickCommands(src -> {
                Sfx.play(Sfx.Cue.CLICK);
                action.accept(c);
            });
            if (c.row == 1 && c.ordinal() <= Command.AGGRESSIVE.ordinal()) {
                postureButtons.add(b);
            }
            root.attachChild(b);
        }

        root.setLocalTranslation(0f, 0f, 8f);
        parent.attachChild(root);
    }

    private final java.util.Set<Button> active = new java.util.HashSet<>();

    private boolean isActive(Button b) {
        return active.contains(b);
    }

    /** Lights the button of the band's current posture. */
    public void showPosture(int ordinal) {
        active.clear();
        for (int i = 0; i < postureButtons.size(); i++) {
            Button b = postureButtons.get(i);
            boolean on = i == ordinal;
            if (on) {
                active.add(b);
            }
            b.setBackground(UiStyle.bevelled(on ? ACTIVE : BUTTON));
        }
    }

    /** The line shown when the mouse is not over a button. */
    public void setDefaultTip(String text) {
        boolean showing = tip.getText().equals(defaultTip);
        defaultTip = text;
        if (showing) {
            tip.setText(text);
        }
    }

    /**
     * The commanded band at a glance.
     *
     * @param health 0..1 of the captain's health
     */
    public void showBand(String title, ColorRGBA colour, float health, String body) {
        cardTitle.setText(title);
        bandColour = colour;
        cardTitle.setColor(colour.clone().interpolateLocal(ColorRGBA.White, 0.45f));
        float h = Math.max(0f, Math.min(1f, health));
        hpFill.setLocalScale(Math.max(0.001f, h), 1f, 1f);
        hpFill.setLocalTranslation(pad, hpFill.getLocalTranslation().y, 1.5f);
        cardBody.setText(body);
    }

    /** Repaints text and backgrounds after the theme changed. */
    public void refreshColours() {
        for (Button b : buttons) {
            b.setColor(UiStyle.TEXT);
            b.setBackground(UiStyle.bevelled(isActive(b) ? ACTIVE : BUTTON));
        }
        for (Label c : caps) {
            c.setColor(DIM);
            c.setBackground(new QuadBackgroundComponent(CAP));
        }
        tip.setColor(DIM);
        cardBody.setColor(UiStyle.TEXT);
    }

    public float height() {
        return height;
    }

    /** Shows or hides the dock; the hotkeys work either way. */
    public void setVisible(boolean visible) {
        if (visible && root.getParent() == null) {
            parent.attachChild(root);
        } else if (!visible) {
            root.removeFromParent();
        }
    }

    public boolean isVisible() {
        return root.getParent() != null;
    }

    public void detach() {
        root.removeFromParent();
    }

    // -------------------------------------------------------------- helpers

    private static Label label(String text, float size, ColorRGBA colour) {
        Label l = new Label(text);
        Type.set(l, size);
        l.setColor(colour);
        l.setBackground(null);
        return l;
    }

    private Geometry quad(String name, float x, float y, float w, float h, ColorRGBA colour) {
        return flat(assets, name, x, y, w, h, colour);
    }

    /** A flat coloured rectangle in screen space. */
    static Geometry flat(AssetManager assets, String name, float x, float y, float w, float h,
                         ColorRGBA colour) {
        Geometry g = new Geometry(name, new Quad(w, h));
        Material m = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
        m.setColor("Color", colour);
        if (colour.a < 1f) {
            m.getAdditionalRenderState().setBlendMode(RenderState.BlendMode.Alpha);
            g.setQueueBucket(RenderQueue.Bucket.Gui);
        }
        g.setMaterial(m);
        g.setLocalTranslation(x, y, 0f);
        return g;
    }
}
