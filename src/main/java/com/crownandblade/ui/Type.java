package com.crownandblade.ui;

import com.jme3.asset.AssetManager;
import com.jme3.font.BitmapCharacter;
import com.jme3.font.BitmapCharacterSet;
import com.jme3.font.BitmapFont;
import com.jme3.material.Material;
import com.jme3.material.RenderState;
import com.jme3.texture.Image;
import com.jme3.texture.Texture;
import com.jme3.texture.Texture2D;
import com.jme3.texture.image.ColorSpace;
import com.jme3.util.BufferUtils;
import com.simsilica.lemur.GuiGlobals;
import com.simsilica.lemur.Label;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.font.LineMetrics;
import java.awt.font.TextAttribute;
import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * The letters of the interface, painted at the size they are shown at.
 *
 * The engine's own font is one picture of letters seventeen pixels high.
 * Blown up to the thirty of a full HD screen, let alone the sixty of a 4K
 * one, every word was a blur. Here each size asked for gets a picture of its
 * own from a book face the computer has, with a thin shade under the
 * letters, and is shown pixel for pixel.
 *
 * Nothing is shipped: the face is one of the system's. It is made as large
 * as it can be without its words growing wider than the old font's, or its
 * lines higher, so everything laid out for that one still fits.
 */
public final class Type {

    private static final Logger LOG = Logger.getLogger(Type.class.getName());

    /** Book faces, the first of them that is there; and failing all, whatever stands for a serif. */
    private static final String[] FACES = {"Palatino Linotype", "Book Antiqua", "Palatino", "TeX Gyre Pagella", "P052",
        "URW Palladio L", "Constantia", "Georgia", "Gelasio", "Libertinus Serif", "Noto Serif", "DejaVu Serif"};
    /** Words of the usual mixture of letters, to compare widths by. */
    private static final String SAMPLE = "The village of the lord and his men, 125 soldiers; Zolnierze wracaja do obozu nad rzeka (50%)";
    /** Of the old width: single words stray from the mean, and some of them have little room. */
    private static final float NARROW = 0.97f;
    private static final int FIRST = 32, LAST = 0x17F, MARGIN = 2;
    /** Pairs that stand too far apart in capitals and round letters. */
    private static final String PAIRS = "AVAWAYATLTLVLYTaTeToTrTuTyVaVeVoWaWeWoYaYeYoFaFoPaPor.r,y.y,v.v,w.w,T.T,V.V,P.P,11";

    private static final Map<Integer, BitmapFont> SIZES = new HashMap<>();
    private static Font face;
    private static boolean plain;

    private Type() {
    }

    /** Sets a label or a button in letters so many pixels high; what the engine's font would call that size. */
    public static void set(Label label, float size) {
        int px = Math.max(8, Math.round(size));
        BitmapFont f = at(px);
        if (f != null) {
            label.setFont(f);
            label.setFontSize(px);
        } else {
            label.setFontSize(size);
        }
    }

    /** How broad a line comes out in letters of that size. */
    static float width(String text, float size) {
        BitmapFont f = at(Math.max(8, Math.round(size)));
        com.jme3.font.BitmapText t = new com.jme3.font.BitmapText(f != null ? f
                : GuiGlobals.getInstance().loadFont("Interface/Fonts/Default.fnt"));
        t.setSize(f != null ? Math.max(8, Math.round(size)) : size);
        t.setText(text);
        return t.getLineWidth();
    }

    /** The letters of a size, or null where there is no painting any. */
    static synchronized BitmapFont at(int px) {
        if (plain) {
            return null;
        }
        BitmapFont f = SIZES.get(px);
        if (f == null) {
            try {
                BitmapFont old = GuiGlobals.getInstance().loadFont("Interface/Fonts/Default.fnt");
                f = paint(px, old, assets());
                SIZES.put(px, f);
            } catch (RuntimeException | Error e) {
                // No fonts, or no toolkit: the engine's will do.
                LOG.log(Level.WARNING, "No face to paint letters from", e);
                plain = true;
            }
        }
        return f;
    }

    private static AssetManager assets;

    /** Must be called before the first label is made. */
    public static void install(AssetManager manager) {
        assets = manager;
    }

    private static AssetManager assets() {
        if (assets == null) {
            throw new IllegalStateException("Letters asked for before the assets");
        }
        return assets;
    }

    // ------------------------------------------------------------- the face

    static synchronized Font face() {
        if (face == null) {
            for (String name : FACES) {
                Font f = new Font(name, Font.PLAIN, 24);
                if (f.getFamily(java.util.Locale.ROOT).equalsIgnoreCase(name)) {
                    face = f;
                    break;
                }
            }
            if (face == null) {
                face = new Font(Font.SERIF, Font.PLAIN, 24);
            }
            LOG.log(Level.INFO, "Interface set in {0}", face.getFontName());
        }
        return face;
    }

    private static final FontRenderContext CONTEXT = new FontRenderContext(null, true, false);

    /** The width of a line in whole-pixel steps, as it will be set. */
    private static int width(Font f, String s) {
        int w = 0;
        for (int i = 0; i < s.length(); i++) {
            w += advance(f, s.charAt(i));
        }
        return w;
    }

    private static int advance(Font f, char c) {
        return Math.round(f.createGlyphVector(CONTEXT, new char[]{c}).getGlyphMetrics(0).getAdvance());
    }

    /** As large as fits the room the old font took at that size. */
    static Font fitted(int px, BitmapFont old) {
        BitmapCharacterSet set = old.getCharSet();
        float was = 0f, k = px / (float) set.getRenderedSize();
        for (int i = 0; i < SAMPLE.length(); i++) {
            BitmapCharacter c = set.getCharacter(SAMPLE.charAt(i));
            was += c == null ? 0f : c.getXAdvance() * k;
        }
        float high = set.getLineHeight() * k * 1.10f;
        Font best = face().deriveFont(px * 0.6f);
        for (float size = px * 0.6f; size <= px * 1.4f; size += 0.25f) {
            Font f = face().deriveFont(size);
            LineMetrics m = f.getLineMetrics(SAMPLE, CONTEXT);
            if (m.getAscent() + m.getDescent() > high || width(f, SAMPLE) > was * NARROW) {
                continue;
            }
            best = f;
        }
        return best;
    }

    // ----------------------------------------------------------- the picture

    static BitmapFont paint(int px, BitmapFont old, AssetManager assets) {
        BitmapCharacterSet was = old.getCharSet();
        float k = px / (float) was.getRenderedSize();
        Font f = fitted(px, old);
        // On the same line as the old letters stood, so that rows and icons stay level.
        BitmapCharacter h = was.getCharacter('H');
        int base = Math.round((h.getYOffset() + h.getHeight()) * k);
        int line = Math.round(was.getLineHeight() * k);
        int shade = Math.max(1, Math.round(px / 26f));

        StringBuilder all = new StringBuilder();
        for (char c = FIRST; c <= LAST; c++) {
            if ((c < 127 || c > 160) && f.canDisplay(c)) {
                all.append(c);
            }
        }
        LineMetrics m = f.getLineMetrics("Agj", CONTEXT);
        int up = (int) Math.ceil(m.getAscent()) + MARGIN, cell = up + (int) Math.ceil(m.getDescent()) + shade + MARGIN;
        // Laid in rows on a sheet as broad as is needed to keep it about square.
        double area = 0;
        for (int i = 0; i < all.length(); i++) {
            area += (double) (box(f, all.charAt(i)).width + MARGIN * 2 + shade + 1) * cell;
        }
        int broad = 128;
        while ((double) broad * broad < area * 1.1) {
            broad *= 2;
        }
        BitmapCharacterSet set = new BitmapCharacterSet();
        int x = 0, y = 0;
        int[][] at = new int[all.length()][];
        for (int i = 0; i < all.length(); i++) {
            java.awt.Rectangle b = box(f, all.charAt(i));
            int w = b.width + MARGIN * 2 + shade;
            if (x + w > broad) {
                x = 0;
                y += cell + 1;
            }
            at[i] = new int[]{x, y, w, b.x};
            x += w + 1;
        }
        int tall = 64;
        while (tall < y + cell) {
            tall *= 2;
        }
        BufferedImage ink = new BufferedImage(broad, tall, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = ink.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_OFF);
        g.setColor(Color.WHITE);
        g.setFont(f);
        for (int i = 0; i < all.length(); i++) {
            char c = all.charAt(i);
            g.drawGlyphVector(f.createGlyphVector(CONTEXT, new char[]{c}), at[i][0] + MARGIN - at[i][3], at[i][1] + up);
            BitmapCharacter b = new BitmapCharacter(c);
            b.setX(at[i][0]);
            b.setY(at[i][1]);
            b.setWidth(at[i][2]);
            b.setHeight(cell);
            b.setXOffset(at[i][3] - MARGIN);
            b.setYOffset(base - up);
            b.setXAdvance(advance(f, c));
            set.addCharacter(c, b);
        }
        g.dispose();
        kern(f, set);
        set.setRenderedSize(px);
        set.setLineHeight(line);
        set.setBase(Math.round(was.getBase() * k));
        set.setWidth(broad);
        set.setHeight(tall);

        BitmapFont out = new BitmapFont();
        out.setCharSet(set);
        Material mat = new Material(assets, "MatDefs/Gui/Letters.j3md");
        mat.setTexture("ColorMap", shaded(ink, shade));
        mat.setBoolean("VertexColor", true);
        mat.getAdditionalRenderState().setBlendMode(RenderState.BlendMode.Alpha);
        out.setPages(new Material[]{mat});
        return out;
    }

    /** The pixels a letter covers, from where it is set. */
    private static java.awt.Rectangle box(Font f, char c) {
        return f.createGlyphVector(CONTEXT, new char[]{c}).getPixelBounds(CONTEXT, 0f, 0f);
    }

    private static void kern(Font f, BitmapCharacterSet set) {
        Font close = f.deriveFont(Collections.singletonMap(TextAttribute.KERNING, TextAttribute.KERNING_ON));
        for (int i = 0; i + 1 < PAIRS.length(); i += 2) {
            char[] two = {PAIRS.charAt(i), PAIRS.charAt(i + 1)};
            GlyphVector v = close.layoutGlyphVector(CONTEXT, two, 0, 2, Font.LAYOUT_LEFT_TO_RIGHT);
            if (v.getNumGlyphs() != 2) {
                continue;
            }
            int by = (int) Math.round(v.getGlyphPosition(1).getX()) - advance(f, two[0]);
            BitmapCharacter first = set.getCharacter(two[0]);
            if (by < 0 && first != null) {
                first.addKerning(two[1], by);
            }
        }
    }

    /** White letters, which take whatever colour is asked for, over a black shade a little down and to the right. */
    private static Texture2D shaded(BufferedImage ink, int off) {
        int w = ink.getWidth(), h = ink.getHeight();
        int[] p = ink.getRGB(0, 0, w, h, null, 0, w);
        ByteBuffer b = BufferUtils.createByteBuffer(w * h * 4);
        // The engine reads a font from its foot up.
        for (int y = h - 1; y >= 0; y--) {
            for (int x = 0; x < w; x++) {
                float a = (p[y * w + x] >>> 24) / 255f;
                float s = x < off || y < off ? 0f : (p[(y - off) * w + x - off] >>> 24) / 255f * 0.62f;
                float all = a + s * (1f - a);
                byte v = (byte) Math.round(all <= 0f ? 255f : 255f * a / all);
                b.put(v).put(v).put(v).put((byte) Math.round(255f * all));
            }
        }
        b.flip();
        Texture2D t = new Texture2D(new Image(Image.Format.RGBA8, w, h, b, ColorSpace.sRGB));
        t.setMagFilter(Texture.MagFilter.Bilinear);
        t.setMinFilter(Texture.MinFilter.BilinearNoMipMaps);
        t.setWrap(Texture.WrapMode.EdgeClamp);
        return t;
    }
}
