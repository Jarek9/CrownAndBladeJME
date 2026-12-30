package com.crownandblade.ui;

import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.material.RenderState.BlendMode;
import com.jme3.material.RenderState.FaceCullMode;
import com.jme3.math.ColorRGBA;
import com.jme3.math.FastMath;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.VertexBuffer;
import com.jme3.util.BufferUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Draws the game title as a single mesh of quads, one quad per letter stroke.
 *
 * Every run picks a palette, a slant and a per-letter jitter from the seed,
 * so the title has a different "handwriting" each time the game starts.
 * The dark outline is emitted first into the same mesh: the GUI bucket has
 * no depth test, so index order alone decides what covers what.
 *
 * The resulting geometry is centred on its own origin, both horizontally
 * and vertically - translate it to wherever it should sit on screen.
 */
public final class TitleBanner {

    private static final class Palette {

        final ColorRGBA top, bottom, outline;

        Palette(ColorRGBA top, ColorRGBA bottom, ColorRGBA outline) {
            this.top = top;
            this.bottom = bottom;
            this.outline = outline;
        }
    }

    private static final Palette[] PALETTES = {
        // gold
        new Palette(new ColorRGBA(1.00f, 0.92f, 0.62f, 1f),
                    new ColorRGBA(0.72f, 0.46f, 0.10f, 1f),
                    new ColorRGBA(0.12f, 0.08f, 0.03f, 1f)),
        // ice
        new Palette(new ColorRGBA(0.88f, 0.96f, 1.00f, 1f),
                    new ColorRGBA(0.26f, 0.50f, 0.78f, 1f),
                    new ColorRGBA(0.04f, 0.08f, 0.14f, 1f)),
        // ember
        new Palette(new ColorRGBA(1.00f, 0.80f, 0.46f, 1f),
                    new ColorRGBA(0.64f, 0.13f, 0.08f, 1f),
                    new ColorRGBA(0.14f, 0.03f, 0.02f, 1f)),
        // runic green
        new Palette(new ColorRGBA(0.82f, 1.00f, 0.74f, 1f),
                    new ColorRGBA(0.18f, 0.50f, 0.24f, 1f),
                    new ColorRGBA(0.03f, 0.10f, 0.04f, 1f))
    };

    /** A letter with its resolved position and jitter, shared by both passes. */
    private static final class Placed {

        char ch;
        float x, yBase, dx, dy, rot;
    }

    private final List<Float> pos = new ArrayList<>();
    private final List<Float> col = new ArrayList<>();
    private final List<Integer> idx = new ArrayList<>();

    private TitleBanner() {
    }

    /**
     * @param text      letters plus ' ' for a space and '|' for a line break
     * @param capHeight height of one capital letter, in pixels
     * @param seed      controls palette, slant and jitter
     */
    public static Geometry build(AssetManager am, String text, float capHeight, long seed) {
        try {
            return struck(am, text, capHeight, seed);
        } catch (RuntimeException | Error e) {
            // No faces to set it in: strokes will do.
            return new TitleBanner().make(am, text, capHeight, seed);
        }
    }

    /** The title in raised metal: capitals of a book face, a sword for a rule under them. */
    private static Geometry struck(AssetManager am, String text, float capHeight, long seed) {
        // The capitals of a book face are broader than strokes were, so they are cut a little lower.
        java.awt.image.BufferedImage img = paint(text, capHeight * 0.80f, seed);
        int w = img.getWidth(), h = img.getHeight();
        Geometry g = new Geometry("title-banner", new com.jme3.scene.shape.Quad(w, h));
        // Centred on its own origin, as the strokes are.
        g.getMesh().getBuffer(VertexBuffer.Type.Position).updateData(BufferUtils.createFloatBuffer(
                -w / 2f, -h / 2f, 0f, w / 2f, -h / 2f, 0f, w / 2f, h / 2f, 0f, -w / 2f, h / 2f, 0f));
        g.getMesh().updateBound();
        Material mat = new Material(am, "Common/MatDefs/Misc/Unshaded.j3md");
        mat.setTexture("ColorMap", TitleBackdrop.texture(img));
        mat.getAdditionalRenderState().setBlendMode(BlendMode.Alpha);
        g.setMaterial(mat);
        return g;
    }

    static java.awt.image.BufferedImage paint(String text, float capHeight, long seed) {
        Palette pal = PALETTES[new Random(seed).nextInt(PALETTES.length)];
        // Forty-four units to a capital: its stems are then some six across, which the light takes best.
        double unit = capHeight / 44.0;
        java.awt.Font face = Type.face().deriveFont(java.awt.Font.BOLD, 60f);
        java.awt.font.FontRenderContext ctx = new java.awt.font.FontRenderContext(null, true, true);
        double cap = face.createGlyphVector(ctx, "E").getVisualBounds().getHeight();
        face = face.deriveFont((float) (60.0 * 44.0 / cap));
        java.awt.geom.GeneralPath all = new java.awt.geom.GeneralPath();
        String[] lines = text.split("\\|");
        double widest = 0;
        java.awt.geom.GeneralPath[] set = new java.awt.geom.GeneralPath[lines.length];
        for (int i = 0; i < lines.length; i++) {
            java.awt.font.GlyphVector v = face.createGlyphVector(ctx, lines[i]);
            set[i] = new java.awt.geom.GeneralPath();
            for (int k = 0; k < v.getNumGlyphs(); k++) {
                // Set wide, as an inscription is.
                java.awt.Shape s = v.getGlyphOutline(k);
                set[i].append(java.awt.geom.AffineTransform.getTranslateInstance(k * 4.5, 0).createTransformedShape(s), false);
            }
            widest = Math.max(widest, set[i].getBounds2D().getWidth());
        }
        double margin = 12, wide = widest + margin * 2, tall = lines.length * 64 - 20 + 26 + margin * 2;
        for (int i = 0; i < lines.length; i++) {
            java.awt.geom.Rectangle2D b = set[i].getBounds2D();
            all.append(java.awt.geom.AffineTransform.getTranslateInstance(wide / 2 - b.getCenterX(), margin + 44 + i * 64).createTransformedShape(set[i]), false);
        }
        double cx = wide / 2, sy = margin + lines.length * 64 - 20 + 15, half = Math.min(widest * 0.47, 210);
        java.awt.geom.GeneralPath steel = new java.awt.geom.GeneralPath(), hilt = new java.awt.geom.GeneralPath();
        steel.moveTo(cx + half, sy);
        steel.lineTo(cx + half - 14, sy - 3.4);
        steel.lineTo(cx - half + 40, sy - 4.4);
        steel.lineTo(cx - half + 40, sy + 4.4);
        steel.lineTo(cx + half - 14, sy + 3.4);
        steel.closePath();
        hilt.append(new java.awt.geom.RoundRectangle2D.Double(cx - half + 34, sy - 14, 6, 28, 4, 4), false);
        hilt.append(new java.awt.geom.Ellipse2D.Double(cx - half + 33, sy - 17, 8, 8), false);
        hilt.append(new java.awt.geom.Ellipse2D.Double(cx - half + 33, sy + 9, 8, 8), false);
        hilt.append(new java.awt.geom.RoundRectangle2D.Double(cx - half + 9, sy - 3, 26, 6, 3, 3), false);
        hilt.append(new java.awt.geom.Ellipse2D.Double(cx - half - 1, sy - 6, 12, 12), false);
        java.awt.Color top = awt(pal.top), low = awt(pal.bottom), rim = awt(pal.outline);
        int pw = (int) Math.ceil(wide * unit), ph = (int) Math.ceil(tall * unit);
        return Relief.strike((g, grow) -> {
            if (grow > 0f) {
                g.setStroke(new java.awt.BasicStroke(grow * 2f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
                g.draw(all);
                g.draw(steel);
                g.draw(hilt);
                g.fill(all);
                g.fill(steel);
                g.fill(hilt);
                return;
            }
            for (int i = 0; i < lines.length; i++) {
                java.awt.Shape clip = g.getClip();
                g.clip(new java.awt.geom.Rectangle2D.Double(0, margin + i * 64 - 8, wide, 64));
                g.setPaint(new java.awt.LinearGradientPaint(0f, (float) (margin + i * 64), 0f, (float) (margin + i * 64 + 44), new float[]{0f, 0.48f, 0.52f, 1f},
                        new java.awt.Color[]{top, blend(top, low, 0.45f), blend(top, low, 0.72f), blend(top, low, 0.9f)}));
                g.fill(all);
                g.setClip(clip);
            }
            g.setColor(new java.awt.Color(214, 220, 232));
            g.fill(steel);
            g.setColor(blend(top, low, 0.35f));
            g.fill(hilt);
        }, pw, ph, unit, pw > 1400 ? 2 : 3, top, rim, 2.6f);
    }

    private static java.awt.Color awt(ColorRGBA c) {
        return new java.awt.Color(c.r, c.g, c.b);
    }

    private static java.awt.Color blend(java.awt.Color a, java.awt.Color b, float k) {
        return new java.awt.Color(Math.round(a.getRed() + (b.getRed() - a.getRed()) * k), Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * k),
                Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * k));
    }

    private Geometry make(AssetManager am, String text, float capHeight, long seed) {
        Random rng = new Random(seed);
        Palette pal = PALETTES[rng.nextInt(PALETTES.length)];
        float slant = 0.05f + rng.nextFloat() * 0.09f;

        float letterW = capHeight * 0.62f;
        float advance = letterW + capHeight * 0.22f;
        float spaceAdv = capHeight * 0.45f;
        float lineStep = capHeight * 1.45f;
        float thick = capHeight * 0.12f;
        float jit = capHeight * 0.035f;

        String[] lines = text.split("\\|");
        float totalH = (lines.length - 1) * lineStep + capHeight;

        List<Placed> placed = new ArrayList<>();
        float widest = 0f;

        for (int li = 0; li < lines.length; li++) {
            String line = lines[li];
            float lineW = 0f;
            for (int i = 0; i < line.length(); i++) {
                lineW += (line.charAt(i) == ' ') ? spaceAdv : advance;
            }
            lineW -= (capHeight * 0.22f); // no gap after the last letter
            widest = Math.max(widest, lineW);

            float penX = -lineW * 0.5f;
            float yBase = totalH * 0.5f - capHeight - li * lineStep;

            for (int i = 0; i < line.length(); i++) {
                char ch = line.charAt(i);
                if (ch == ' ') {
                    penX += spaceAdv;
                    continue;
                }
                if (Glyphs.get(ch) == null) {
                    penX += advance;
                    continue;
                }
                Placed p = new Placed();
                p.ch = ch;
                p.x = penX;
                p.yBase = yBase;
                p.dx = (rng.nextFloat() - 0.5f) * jit;
                p.dy = (rng.nextFloat() - 0.5f) * jit;
                p.rot = (rng.nextFloat() - 0.5f) * 0.07f;
                placed.add(p);
                penX += advance;
            }
        }

        // Decorative rule below the last line.
        float ruleY = totalH * 0.5f - totalH - capHeight * 0.30f;
        float ruleHalf = widest * 0.46f;

        float outX = thick * 0.32f;
        float outY = thick * 0.38f;

        for (int pass = 0; pass < 2; pass++) {
            boolean outline = (pass == 0);
            float ox = outline ? outX : 0f;
            float oy = outline ? -outY : 0f;

            for (Placed p : placed) {
                for (Glyphs.Seg s : Glyphs.get(p.ch)) {
                    stroke(s.x1 * letterW, s.y1 * capHeight,
                           s.x2 * letterW, s.y2 * capHeight,
                           s.y1, s.y2,
                           p, letterW, capHeight, slant, thick,
                           ox, oy, pal, outline);
                }
            }
            absStroke(-ruleHalf, ruleY, ruleHalf, ruleY,
                      thick * 0.45f, ox, oy, pal, outline);
        }

        return finish(am, pal);
    }

    /** One stroke of a letter: glyph space -> rotate -> translate -> shear. */
    private void stroke(float ax, float ay, float bx, float by,
                        float ta, float tb, Placed p,
                        float letterW, float capHeight, float slant, float thick,
                        float ox, float oy, Palette pal, boolean outline) {

        float dx = bx - ax;
        float dy = by - ay;
        float len = FastMath.sqrt(dx * dx + dy * dy);
        if (len < 0.0001f) {
            return;
        }
        dx /= len;
        dy /= len;

        float h = thick * 0.5f;
        // Extend both ends by half the thickness so corners join without notches.
        float sax = ax - dx * h, say = ay - dy * h;
        float sbx = bx + dx * h, sby = by + dy * h;
        float nx = -dy * h, ny = dx * h;

        float[] c = {
            sax + nx, say + ny,
            sax - nx, say - ny,
            sbx - nx, sby - ny,
            sbx + nx, sby + ny
        };

        float cx = letterW * 0.5f;
        float cy = capHeight * 0.5f;
        float cos = FastMath.cos(p.rot);
        float sin = FastMath.sin(p.rot);

        for (int i = 0; i < 4; i++) {
            float lx = c[i * 2] - cx;
            float ly = c[i * 2 + 1] - cy;
            float rx = lx * cos - ly * sin + cx;
            float ry = lx * sin + ly * cos + cy;
            float wy = p.yBase + p.dy + ry;
            float wx = p.x + p.dx + rx + ry * slant;
            c[i * 2] = wx + ox;
            c[i * 2 + 1] = wy + oy;
        }

        ColorRGBA ca = outline ? pal.outline : mix(pal, ta);
        ColorRGBA cb = outline ? pal.outline : mix(pal, tb);
        quad(c, ca, ca, cb, cb);
    }

    /** A stroke already expressed in banner coordinates (ornaments). */
    private void absStroke(float ax, float ay, float bx, float by, float thick,
                           float ox, float oy, Palette pal, boolean outline) {
        float h = thick * 0.5f;
        float[] c = {
            ax + ox, ay + h + oy,
            ax + ox, ay - h + oy,
            bx + ox, by - h + oy,
            bx + ox, by + h + oy
        };
        ColorRGBA k = outline ? pal.outline : mix(pal, 0.35f);
        quad(c, k, k, k, k);
    }

    private static ColorRGBA mix(Palette pal, float t) {
        float k = FastMath.clamp(t, 0f, 1f);
        return new ColorRGBA(
                pal.bottom.r + (pal.top.r - pal.bottom.r) * k,
                pal.bottom.g + (pal.top.g - pal.bottom.g) * k,
                pal.bottom.b + (pal.top.b - pal.bottom.b) * k,
                1f);
    }

    private void quad(float[] c, ColorRGBA c0, ColorRGBA c1, ColorRGBA c2, ColorRGBA c3) {
        int base = pos.size() / 3;
        ColorRGBA[] cc = {c0, c1, c2, c3};
        for (int i = 0; i < 4; i++) {
            pos.add(c[i * 2]);
            pos.add(c[i * 2 + 1]);
            pos.add(0f);
            col.add(cc[i].r);
            col.add(cc[i].g);
            col.add(cc[i].b);
            col.add(cc[i].a);
        }
        idx.add(base);
        idx.add(base + 1);
        idx.add(base + 2);
        idx.add(base);
        idx.add(base + 2);
        idx.add(base + 3);
    }

    private Geometry finish(AssetManager am, Palette pal) {
        float[] p = new float[pos.size()];
        for (int i = 0; i < p.length; i++) {
            p[i] = pos.get(i);
        }
        float[] c = new float[col.size()];
        for (int i = 0; i < c.length; i++) {
            c[i] = col.get(i);
        }
        int[] ix = new int[idx.size()];
        for (int i = 0; i < ix.length; i++) {
            ix[i] = idx.get(i);
        }

        Mesh mesh = new Mesh();
        mesh.setBuffer(VertexBuffer.Type.Position, 3, BufferUtils.createFloatBuffer(p));
        mesh.setBuffer(VertexBuffer.Type.Color, 4, BufferUtils.createFloatBuffer(c));
        mesh.setBuffer(VertexBuffer.Type.Index, 3, BufferUtils.createIntBuffer(ix));
        mesh.updateBound();

        Material mat = new Material(am, "Common/MatDefs/Misc/Unshaded.j3md");
        mat.setBoolean("VertexColor", true);
        // Stroke quads wind both ways depending on segment direction - never cull.
        mat.getAdditionalRenderState().setFaceCullMode(FaceCullMode.Off);
        mat.getAdditionalRenderState().setBlendMode(BlendMode.Alpha);

        Geometry geom = new Geometry("title-banner", mesh);
        geom.setMaterial(mat);
        return geom;
    }
}