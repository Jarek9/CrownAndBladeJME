package com.crownandblade.ui;

import com.crownandblade.core.Config;
import com.jme3.math.ColorRGBA;
import com.simsilica.lemur.Button;
import com.simsilica.lemur.Container;
import com.simsilica.lemur.GuiGlobals;
import com.simsilica.lemur.HAlignment;
import com.simsilica.lemur.Insets3f;
import com.simsilica.lemur.Label;
import com.simsilica.lemur.VAlignment;
import com.simsilica.lemur.component.QuadBackgroundComponent;
import com.simsilica.lemur.style.Attributes;
import com.simsilica.lemur.style.Styles;

/**
 * The game's own interface style.
 *
 * Lemur ships a "glass" style, which is why so many jMonkeyEngine games look
 * alike - including the previous project. This replaces it with something the
 * title screen already implies: dark leather panels, aged gold lettering, no
 * gloss and no gradients.
 *
 * Defined in Java rather than in Lemur's Groovy stylesheet on purpose. The
 * Groovy path is what forces the --add-opens flags on modern JDKs, and a style
 * expressed as code can be read and refactored like the rest.
 */
public final class UiStyle {

    public static final String NAME = "cnb";

    /**
     * Aged gold, the same family as the title's default palette.
     */
    public static final ColorRGBA TEXT = new ColorRGBA(0.88f, 0.80f, 0.58f, 1f);
    public static final ColorRGBA TEXT_HOT = new ColorRGBA(1.00f, 0.94f, 0.72f, 1f);

    private static final ColorRGBA PANEL = new ColorRGBA(0.07f, 0.06f, 0.05f, 0.72f);
    private static final ColorRGBA BUTTON = new ColorRGBA(0.13f, 0.11f, 0.08f, 0.78f);
    private static final ColorRGBA BUTTON_HOT = new ColorRGBA(0.26f, 0.20f, 0.11f, 0.90f);

    /**
     * Colours offered for screen text, ordered from warm to cold.
     *
     * All of them are near-white in value rather than saturated: over a map
     * that is green, blue, grey and sand at once, brightness carries further
     * than hue, and a saturated colour only wins over the terrain it happens to
     * contrast with.
     */
    private static final ColorRGBA[] HUD_PALETTE = {
        new ColorRGBA(1.00f, 0.95f, 0.78f, 1f),
        new ColorRGBA(1.00f, 1.00f, 1.00f, 1f),
        new ColorRGBA(0.78f, 0.95f, 1.00f, 1f),
        new ColorRGBA(1.00f, 0.86f, 0.62f, 1f),
        new ColorRGBA(0.82f, 1.00f, 0.84f, 1f)
    };

    private static int hudIndex = -1;

    public static ColorRGBA hud() {
        if (hudIndex < 0) {
            hudIndex = clampIndex(Integer.parseInt(
                    Config.get(Config.KEY_HUD_COLOUR, "0")));
        }
        return HUD_PALETTE[hudIndex];
    }

    /**
     * Steps to the next colour and remembers it between sessions.
     */
    public static void cycleHud() {
        hudIndex = clampIndex(hud() == null ? 0 : hudIndex + 1);
        Config.set(Config.KEY_HUD_COLOUR, Integer.toString(hudIndex));
    }

    private static int clampIndex(int i) {
        return ((i % HUD_PALETTE.length) + HUD_PALETTE.length) % HUD_PALETTE.length;
    }

    private UiStyle() {
    }

    public static void install(GuiGlobals globals) {
        Styles styles = globals.getStyles();

        Attributes button = styles.getSelector(Button.ELEMENT_ID, NAME);
        button.set("background", new QuadBackgroundComponent(BUTTON));
        button.set("color", TEXT);
        button.set("insets", new Insets3f(9f, 26f, 9f, 26f));
        // Without this the label hugs one edge of a stretched button, which is
        // what makes a menu column look ragged.
        button.set("textHAlignment", HAlignment.Center);
        button.set("textVAlignment", VAlignment.Center);

        Attributes label = styles.getSelector(Label.ELEMENT_ID, NAME);
        label.set("color", TEXT);

        Attributes container = styles.getSelector(Container.ELEMENT_ID, NAME);
        container.set("background", new QuadBackgroundComponent(PANEL));

        styles.setDefaultStyle(NAME);
    }

    /**
     * Wires the hover reaction. Lemur's highlight is command driven rather than
     * a style state, so this cannot live in the selector above.
     */
    public static void decorate(Button b) {
        b.setTextHAlignment(HAlignment.Center);
        b.setTextVAlignment(VAlignment.Center);
        b.addCommands(Button.ButtonAction.HighlightOn, src -> {
            src.setColor(TEXT_HOT);
            src.setBackground(new QuadBackgroundComponent(BUTTON_HOT));
        });
        b.addCommands(Button.ButtonAction.HighlightOff, src -> {
            src.setColor(TEXT);
            src.setBackground(new QuadBackgroundComponent(BUTTON));
        });
    }
}
