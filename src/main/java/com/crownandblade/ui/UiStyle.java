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

    /**
     * The interface theme's colours. These objects are shared, never
     * replaced: a theme change rewrites them in place, so every panel and
     * rule whose material holds one changes with it.
     */
    public static final ColorRGBA DIM = new ColorRGBA();
    public static final ColorRGBA RULE = new ColorRGBA();
    public static final ColorRGBA DOCK = new ColorRGBA();
    public static final ColorRGBA CAP = new ColorRGBA();
    public static final ColorRGBA ACTIVE = new ColorRGBA();

    private static final ColorRGBA PANEL = new ColorRGBA(0.07f, 0.06f, 0.05f, 0.72f);
    public static final ColorRGBA BUTTON = new ColorRGBA(0.13f, 0.11f, 0.08f, 0.78f);
    public static final ColorRGBA BUTTON_HOT = new ColorRGBA(0.26f, 0.20f, 0.11f, 0.90f);

    /**
     * Interface themes: text, bright text, dim text, the rule along panel
     * edges, and the hue the dark panels lean toward. Gold is the house
     * style; the others for players who find it hard to read, or prefer
     * another mood.
     */
    private static final float[][][] THEMES = {
        // gold
        {{0.88f, 0.80f, 0.58f}, {1.00f, 0.94f, 0.72f}, {0.62f, 0.56f, 0.42f}, {0.66f, 0.53f, 0.29f}, {0.055f, 0.047f, 0.038f}},
        // silver
        {{0.86f, 0.88f, 0.92f}, {1.00f, 1.00f, 1.00f}, {0.58f, 0.61f, 0.66f}, {0.62f, 0.66f, 0.72f}, {0.045f, 0.048f, 0.055f}},
        // azure
        {{0.72f, 0.86f, 1.00f}, {0.90f, 0.96f, 1.00f}, {0.50f, 0.60f, 0.72f}, {0.32f, 0.52f, 0.78f}, {0.035f, 0.045f, 0.065f}},
        // ember
        {{1.00f, 0.74f, 0.52f}, {1.00f, 0.90f, 0.76f}, {0.70f, 0.50f, 0.38f}, {0.78f, 0.36f, 0.18f}, {0.065f, 0.040f, 0.032f}},
        // verdant
        {{0.78f, 0.92f, 0.70f}, {0.94f, 1.00f, 0.88f}, {0.54f, 0.64f, 0.48f}, {0.42f, 0.62f, 0.30f}, {0.038f, 0.052f, 0.036f}},
    };

    public static final String[] THEME_KEYS = {"theme.gold", "theme.silver", "theme.azure",
        "theme.ember", "theme.verdant"};

    public static String themeKey() {
        hud();
        return THEME_KEYS[hudIndex];
    }

    /** Writes the current theme into the shared colour objects. */
    private static void applyTheme() {
        float[][] t = THEMES[hudIndex];
        TEXT.set(t[0][0], t[0][1], t[0][2], 1f);
        TEXT_HOT.set(t[1][0], t[1][1], t[1][2], 1f);
        DIM.set(t[2][0], t[2][1], t[2][2], 1f);
        RULE.set(t[3][0], t[3][1], t[3][2], 1f);
        float[] p = t[4];
        DOCK.set(p[0], p[1], p[2], 0.90f);
        PANEL.set(p[0] * 1.2f, p[1] * 1.2f, p[2] * 1.2f, 0.72f);
        CAP.set(p[0] * 3.6f, p[1] * 3.6f, p[2] * 3.6f, 0.95f);
        BUTTON.set(p[0] * 2.4f, p[1] * 2.4f, p[2] * 2.4f, 0.92f);
        BUTTON_HOT.set(t[3][0] * 0.40f, t[3][1] * 0.40f, t[3][2] * 0.40f, 0.96f);
        ACTIVE.set(t[3][0] * 0.52f, t[3][1] * 0.50f, t[3][2] * 0.40f, 0.95f);
    }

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
            applyTheme();
        }
        return HUD_PALETTE[hudIndex];
    }

    /**
     * Steps to the next colour and remembers it between sessions.
     */
    public static void cycleHud() {
        hudIndex = clampIndex(hud() == null ? 0 : hudIndex + 1);
        applyTheme();
        Config.set(Config.KEY_HUD_COLOUR, Integer.toString(hudIndex));
        Config.save();
    }

    private static int clampIndex(int i) {
        return ((i % HUD_PALETTE.length) + HUD_PALETTE.length) % HUD_PALETTE.length;
    }

    private UiStyle() {
    }

    public static void install(GuiGlobals globals) {
        hud();
        Styles styles = globals.getStyles();

        Attributes button = styles.getSelector(Button.ELEMENT_ID, NAME);
        button.set("background", bevelled(BUTTON));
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
            src.setBackground(bevelled(BUTTON_HOT));
        });
        b.addCommands(Button.ButtonAction.HighlightOff, src -> {
            src.setColor(TEXT);
            src.setBackground(bevelled(BUTTON));
        });
    }

    // ------------------------------------------------------------ bevels

    private static com.jme3.texture.Texture2D bevel;

    /**
     * A soft bevel for buttons and panels: a lit top edge, a gentle fall
     * of shade down the face and a dark lip at the bottom. Greyscale, so
     * every theme colour tints it.
     */
    public static com.jme3.texture.Texture2D bevelTexture() {
        if (bevel == null) {
            int w = 4, h = 32;
            java.nio.ByteBuffer b = com.jme3.util.BufferUtils.createByteBuffer(w * h * 4);
            // Image rows run bottom-up in GL: row 0 is the bottom edge.
            for (int y = 0; y < h; y++) {
                float t = y / (float) (h - 1);
                float v = y == 0 ? 0.45f : (y == h - 1 ? 1.0f : (y == h - 2 ? 0.98f : 0.70f + 0.24f * t));
                byte c = (byte) Math.round(Math.min(1f, v) * 255f);
                for (int x = 0; x < w; x++) {
                    b.put(c).put(c).put(c).put((byte) 255);
                }
            }
            b.flip();
            com.jme3.texture.Image img = new com.jme3.texture.Image(com.jme3.texture.Image.Format.RGBA8, w, h, b,
                    com.jme3.texture.image.ColorSpace.Linear);
            bevel = new com.jme3.texture.Texture2D(img);
            bevel.setMagFilter(com.jme3.texture.Texture.MagFilter.Bilinear);
            bevel.setMinFilter(com.jme3.texture.Texture.MinFilter.BilinearNoMipMaps);
        }
        return bevel;
    }

    /** A bevelled background in a theme colour; brighter than flat to make up for the shade. */
    public static QuadBackgroundComponent bevelled(ColorRGBA colour) {
        QuadBackgroundComponent q = new QuadBackgroundComponent(bevelTexture());
        q.setColor(new ColorRGBA(Math.min(1f, colour.r * 1.35f), Math.min(1f, colour.g * 1.35f),
                Math.min(1f, colour.b * 1.35f), colour.a));
        return q;
    }
}
