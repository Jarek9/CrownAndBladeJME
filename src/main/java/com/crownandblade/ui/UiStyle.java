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
import com.simsilica.lemur.component.TbtQuadBackgroundComponent;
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
        if (GuiGlobals.getInstance() != null) {
            install(GuiGlobals.getInstance());
        }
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
        button.set("insets", insets(9f, 26f, 9f, 26f));
        // Without this the label hugs one edge of a stretched button, which is
        // what makes a menu column look ragged.
        button.set("textHAlignment", HAlignment.Center);
        button.set("textVAlignment", VAlignment.Center);

        Attributes label = styles.getSelector(Label.ELEMENT_ID, NAME);
        label.set("color", TEXT);

        Attributes container = styles.getSelector(Container.ELEMENT_ID, NAME);
        container.set("background", framed(PANEL));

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

    // -------------------------------------------------------------- sizes

    private static float unit = 1f;

    /** Tells how tall the screen is; everything measured in pixels was measured on one of 1080. */
    public static void fit(float screenHeight) {
        float now = Math.max(0.6f, screenHeight / 1080f);
        if (now != unit) {
            unit = now;
            bevel = null;
            frame = null;
            BOARDS.clear();
            GuiGlobals globals = GuiGlobals.getInstance();
            if (globals != null) {
                install(globals);
            }
        }
    }

    /** Pixels here to one on a full HD screen. */
    static float unit() {
        return unit;
    }

    /** So many pixels of a full HD screen, in whole ones of this screen and never less than one. */
    static float px(float v) {
        return Math.max(1f, Math.round(v * unit));
    }

    static Insets3f insets(float top, float left, float bottom, float right) {
        return new Insets3f(Math.round(top * unit), Math.round(left * unit), Math.round(bottom * unit), Math.round(right * unit));
    }

    // ------------------------------------------------------------ bevels

    private static com.jme3.texture.Texture2D bevel, frame;
    /** Corners of the two, in pixels of a full HD screen, and the size they are painted at. */
    private static final int CORNER = 6, FACE = 40;

    /** A bevelled face for a button in a theme colour; brighter than flat to make up for the shade. */
    public static TbtQuadBackgroundComponent bevelled(ColorRGBA colour) {
        if (bevel == null) {
            bevel = TitleBackdrop.texture(face());
        }
        return sliced(bevel, new ColorRGBA(Math.min(1f, colour.r * 1.35f), Math.min(1f, colour.g * 1.35f),
                Math.min(1f, colour.b * 1.35f), colour.a));
    }

    /** A dark panel within a thin gilt frame. */
    public static TbtQuadBackgroundComponent framed(ColorRGBA colour) {
        if (frame == null) {
            frame = TitleBackdrop.texture(border());
        }
        // The frame is painted in its own colour over a dark ground, and the panel's is mixed in by its paleness.
        TbtQuadBackgroundComponent b = sliced(frame, new ColorRGBA(1f, 1f, 1f, 1f));
        float most = Math.max(colour.r, Math.max(colour.g, colour.b));
        b.setColor(most <= 0f ? new ColorRGBA(1f, 1f, 1f, colour.a)
                : new ColorRGBA(0.55f + 0.45f * colour.r / most, 0.55f + 0.45f * colour.g / most, 0.55f + 0.45f * colour.b / most, colour.a));
        return b;
    }

    private static TbtQuadBackgroundComponent sliced(com.jme3.texture.Texture2D t, ColorRGBA colour) {
        int size = Math.round(FACE * unit), corner = Math.round(CORNER * unit);
        TbtQuadBackgroundComponent b = TbtQuadBackgroundComponent.create(t, 1f, corner, corner, size - corner, size - corner, 0.01f, false);
        b.setMargin(0f, 0f);
        b.setColor(colour);
        return b;
    }

    /** A button: a dark line round it, light along the top, a gentle fall of shade down the face. Grey, so that any colour tints it. */
    private static java.awt.image.BufferedImage face() {
        return Relief.fine(Math.round(FACE * unit), FACE, g -> {
            float n = FACE;
            g.setColor(new java.awt.Color(16, 14, 12, 235));
            g.fill(new java.awt.geom.RoundRectangle2D.Float(0, 0, n, n, 7, 7));
            g.setPaint(new java.awt.GradientPaint(0, 1, new java.awt.Color(248, 248, 248), 0, n - 1, new java.awt.Color(168, 168, 168)));
            g.fill(new java.awt.geom.RoundRectangle2D.Float(1, 1, n - 2, n - 2, 6, 6));
            g.setPaint(new java.awt.GradientPaint(0, 2, new java.awt.Color(238, 238, 238), 0, n - 2, new java.awt.Color(176, 176, 176)));
            g.fill(new java.awt.geom.RoundRectangle2D.Float(2, 2, n - 4, n - 4, 5, 5));
            g.setStroke(new java.awt.BasicStroke(1f));
            g.setColor(new java.awt.Color(255, 255, 255, 170));
            g.draw(new java.awt.geom.Line2D.Float(4, 1.5f, n - 4, 1.5f));
            g.setColor(new java.awt.Color(70, 70, 70, 190));
            g.draw(new java.awt.geom.Line2D.Float(4, n - 1.5f, n - 4, n - 1.5f));
        });
    }

    private static java.awt.image.BufferedImage border() {
        return Relief.fine(Math.round(FACE * unit), FACE, g -> {
            float n = FACE;
            g.setColor(new java.awt.Color(17, 14, 11));
            g.fill(new java.awt.geom.RoundRectangle2D.Float(0, 0, n, n, 6, 6));
            g.setStroke(new java.awt.BasicStroke(1f));
            g.setPaint(new java.awt.GradientPaint(0, 0, new java.awt.Color(206, 166, 92), 0, n, new java.awt.Color(120, 88, 42)));
            g.draw(new java.awt.geom.RoundRectangle2D.Float(1.5f, 1.5f, n - 3, n - 3, 5, 5));
            g.setColor(new java.awt.Color(58, 46, 30));
            g.draw(new java.awt.geom.RoundRectangle2D.Float(3.5f, 3.5f, n - 7, n - 7, 3, 3));
        });
    }

    private static com.jme3.texture.Texture2D tube;

    /** Light and shade across a bar that fills: a gleam near the top, dark toward the foot. */
    static com.jme3.texture.Texture2D tube() {
        if (tube == null) {
            java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(1, 32, java.awt.image.BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < 32; y++) {
                float v = (y + 0.5f) / 32f, d = (v - 0.28f) / 0.20f;
                int c = Math.max(0, Math.min(255, Math.round(255f * (0.80f - 0.32f * v * v + 0.34f * (float) Math.exp(-d * d)))));
                img.setRGB(0, y, 0xFF000000 | c << 16 | c << 8 | c);
            }
            tube = TitleBackdrop.texture(img);
        }
        return tube;
    }

    private static final java.util.Map<Long, com.jme3.texture.Texture2D> BOARDS = new java.util.HashMap<>();

    /** A strip of planed wood of just this size, in greys: grain along it, light at the top edge, darker to the foot and the ends. */
    static com.jme3.texture.Texture2D board(int w, int h) {
        return BOARDS.computeIfAbsent((long) w << 32 | h, k -> TitleBackdrop.texture(planed(w, h)));
    }

    static java.awt.image.BufferedImage planed(int w, int h) {
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        int[] row = new int[w];
        for (int y = 0; y < h; y++) {
            float v = y / unit, down = y / (float) h;
            for (int x = 0; x < w; x++) {
                float u = x / unit;
                // Long fibres that wander a little, broad bands of them, and pores.
                float bend = 5f * smooth(u * 0.011f, v * 0.02f, 3) + v;
                float grain = 0.55f * smooth(u * 0.012f, bend * 0.62f, 1) + 0.45f * smooth(u * 0.045f, bend * 1.7f, 2);
                float pore = smooth(u * 0.09f, bend * 2.6f, 4) > 0.80f ? -0.10f : 0f;
                float ends = Math.min(1f, Math.min(x, w - 1 - x) / (90f * unit));
                float g = 0.74f + 0.24f * grain + pore + 0.14f * (1f - down) * (1f - down) - 0.16f * down * down;
                g *= 0.80f + 0.20f * ends;
                if (y < unit) {
                    g += 0.20f;
                }
                int c = Math.max(0, Math.min(255, Math.round(g * 255f)));
                row[x] = 0xFF000000 | c << 16 | c << 8 | c;
            }
            img.setRGB(0, y, w, 1, row, 0, w);
        }
        return img;
    }

    private static float smooth(float x, float y, int salt) {
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y);
        float fx = x - ix, fy = y - iy;
        fx = fx * fx * (3f - 2f * fx);
        fy = fy * fy * (3f - 2f * fy);
        float a = dice(ix, iy, salt), b = dice(ix + 1, iy, salt), c = dice(ix, iy + 1, salt), d = dice(ix + 1, iy + 1, salt);
        return a + (b - a) * fx + (c - a + (a - b - c + d) * fx) * fy;
    }

    private static float dice(int x, int y, int salt) {
        int h = x * 0x9E3779B1 ^ y * 0x85EBCA6B ^ salt * 0xC2B2AE35;
        h ^= h >>> 15;
        h *= 0x2C1B3C6D;
        h ^= h >>> 13;
        return (h & 0xFFFF) / 65535f;
    }
}
