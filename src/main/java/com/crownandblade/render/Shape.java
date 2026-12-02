package com.crownandblade.render;

import com.jme3.math.ColorRGBA;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

/**
 * An immutable procedural vector sprite: indexed triangles with per-vertex
 * colour, in unit space with the base at y = 0.
 *
 * Ported from the All Our Winters sprite factory. The important part is the
 * builder: shapes are described with ellipses, arcs, gradient rectangles and
 * thick lines rather than raw triangles, which is what makes a hand-drawn
 * silhouette practical to write and to tweak.
 *
 * Every primitive advances a layer counter written into the z coordinate. Under
 * an orthographic camera a shift along the view axis does not move a point on
 * screen, only in the depth buffer - so that counter reproduces painter's order
 * inside one sprite without any sorting at draw time.
 */
public final class Shape {

    /**
     * Segments per full ellipse. AOW used 32 for sprites filling much of the
     * screen; here a tree is a few dozen pixels at normal zoom and thousands of
     * them share one mesh, so the segment count is the single biggest lever on
     * vertex cost. Nine is indistinguishable at play distance.
     */
    static final int ELLIPSE_SEGMENTS = 9;

    /**
     * Depth step between consecutive primitives, in sprite units.
     */
    static final double LAYER_STEP = 0.02;

    public final float[] xyz;
    public final float[] rgba;
    public final int[] index;
    public final int vertexCount;

    /**
     * Extents in unit space, so hit boxes match what is actually drawn.
     */
    public final float halfWidth;
    public final float top;

    Shape(float[] xyz, float[] rgba, int[] index, int vertexCount) {
        this.xyz = xyz;
        this.rgba = rgba;
        this.index = index;
        this.vertexCount = vertexCount;

        float w = 0f;
        float h = 0f;
        for (int v = 0; v < vertexCount; v++) {
            w = Math.max(w, Math.abs(xyz[v * 3]));
            h = Math.max(h, xyz[v * 3 + 1]);
        }
        this.halfWidth = w;
        this.top = h;
    }

    public int triangles() {
        return index.length / 3;
    }

    public static Builder builder() {
        return new Builder();
    }

    // ------------------------------------------------------ colour helpers
    public static ColorRGBA hsb(int hueDegrees, float saturation, float brightness) {
        Color c = Color.getHSBColor((((hueDegrees % 360) + 360) % 360) / 360f,
                clamp01(saturation), clamp01(brightness));
        return new ColorRGBA(c.getRed() / 255f, c.getGreen() / 255f, c.getBlue() / 255f, 1f);
    }

    public static ColorRGBA darker(ColorRGBA c) {
        return new ColorRGBA(c.r * 0.7f, c.g * 0.7f, c.b * 0.7f, c.a);
    }

    public static ColorRGBA lerp(ColorRGBA a, ColorRGBA b, float t) {
        return new ColorRGBA(a.r + (b.r - a.r) * t, a.g + (b.g - a.g) * t,
                a.b + (b.b - a.b) * t, 1f);
    }

    public static float clamp01(float v) {
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }

    /**
     * Deterministic 0..1 draw from a seed and a salt.
     */
    public static double rnd(long seed, int salt) {
        long h = seed + salt * 0x9E3779B97F4A7C15L;
        h ^= (h >>> 30);
        h *= 0xBF58476D1CE4E5B9L;
        h ^= (h >>> 27);
        h *= 0x94D049BB133111EBL;
        h ^= (h >>> 31);
        return ((h >>> 11) & 0x1FFFFFFFFFFFFFL) / (double) (1L << 53);
    }

    // ------------------------------------------------------------- builder
    public static final class Builder {

        private final List<Float> xyz = new ArrayList<>();
        private final List<Float> rgba = new ArrayList<>();
        private final List<Integer> index = new ArrayList<>();
        private int count;
        private double layer;
        private double rotCos = 1, rotSin = 0;

        private void nextLayer() {
            layer += LAYER_STEP;
        }

        private int vertex(double x, double y, ColorRGBA c) {
            double rx = x * rotCos - y * rotSin;
            double ry = x * rotSin + y * rotCos;
            xyz.add((float) rx);
            xyz.add((float) ry);
            xyz.add((float) layer);
            rgba.add(c.r);
            rgba.add(c.g);
            rgba.add(c.b);
            rgba.add(c.a);
            return count++;
        }

        /**
         * Rotates everything added afterwards around the sprite origin.
         */
        public Builder setRotation(double angle) {
            rotCos = Math.cos(angle);
            rotSin = Math.sin(angle);
            return this;
        }

        public Builder tri(double ax, double ay, double bx, double by,
                double cx, double cy, ColorRGBA c) {
            nextLayer();
            int i = vertex(ax, ay, c), j = vertex(bx, by, c), k = vertex(cx, cy, c);
            index.add(i);
            index.add(j);
            index.add(k);
            return this;
        }

        public Builder rect(double x, double y, double w, double h, ColorRGBA c) {
            return rectGrad(x, y, w, h, c, c);
        }

        public Builder rectGrad(double x, double y, double w, double h,
                ColorRGBA bottom, ColorRGBA top) {
            nextLayer();
            int a = vertex(x, y, bottom), b = vertex(x + w, y, bottom);
            int c = vertex(x + w, y + h, top), d = vertex(x, y + h, top);
            index.add(a);
            index.add(b);
            index.add(c);
            index.add(a);
            index.add(c);
            index.add(d);
            return this;
        }

        public Builder ellipse(double cx, double cy, double rx, double ry, ColorRGBA c) {
            return ellipseGrad(cx, cy, rx, ry, c, c);
        }

        public Builder ellipseGrad(double cx, double cy, double rx, double ry,
                ColorRGBA edge, ColorRGBA centre) {
            return arcGrad(cx, cy, rx, ry, 0, Math.PI * 2, edge, centre);
        }

        /**
         * Ellipse rotated about its own centre.
         */
        public Builder ellipseRot(double cx, double cy, double rx, double ry,
                double angle, ColorRGBA c) {
            nextLayer();
            double ca = Math.cos(angle), sa = Math.sin(angle);
            int centre = vertex(cx, cy, c);
            int prev = -1;
            for (int i = 0; i <= ELLIPSE_SEGMENTS; i++) {
                double a = Math.PI * 2 * (i / (double) ELLIPSE_SEGMENTS);
                double ex = Math.cos(a) * rx, ey = Math.sin(a) * ry;
                int v = vertex(cx + ex * ca - ey * sa, cy + ex * sa + ey * ca, c);
                if (prev >= 0) {
                    index.add(centre);
                    index.add(prev);
                    index.add(v);
                }
                prev = v;
            }
            return this;
        }

        public Builder arc(double cx, double cy, double rx, double ry,
                double from, double to, ColorRGBA c) {
            return arcGrad(cx, cy, rx, ry, from, to, c, c);
        }

        public Builder arcGrad(double cx, double cy, double rx, double ry,
                double from, double to, ColorRGBA edge, ColorRGBA centre) {
            nextLayer();
            int c0 = vertex(cx, cy, centre);
            int prev = -1;
            for (int i = 0; i <= ELLIPSE_SEGMENTS; i++) {
                double a = from + (to - from) * (i / (double) ELLIPSE_SEGMENTS);
                int v = vertex(cx + Math.cos(a) * rx, cy + Math.sin(a) * ry, edge);
                if (prev >= 0) {
                    index.add(c0);
                    index.add(prev);
                    index.add(v);
                }
                prev = v;
            }
            return this;
        }

        /**
         * Thick line, used for trunks, limbs, veins and rails.
         */
        public Builder line(double x0, double y0, double x1, double y1,
                double width, ColorRGBA c) {
            nextLayer();
            double dx = x1 - x0, dy = y1 - y0;
            double len = Math.hypot(dx, dy);
            if (len < 1e-6) {
                return this;
            }
            double nx = -dy / len * width * 0.5, ny = dx / len * width * 0.5;
            int a = vertex(x0 + nx, y0 + ny, c), b = vertex(x1 + nx, y1 + ny, c);
            int cc = vertex(x1 - nx, y1 - ny, c), d = vertex(x0 - nx, y0 - ny, c);
            index.add(a);
            index.add(b);
            index.add(cc);
            index.add(a);
            index.add(cc);
            index.add(d);
            return this;
        }

        public Shape build() {
            float[] p = new float[xyz.size()];
            for (int i = 0; i < p.length; i++) {
                p[i] = xyz.get(i);
            }
            float[] c = new float[rgba.size()];
            for (int i = 0; i < c.length; i++) {
                c[i] = rgba.get(i);
            }
            int[] ix = new int[index.size()];
            for (int i = 0; i < ix.length; i++) {
                ix[i] = index.get(i);
            }
            return new Shape(p, c, ix, count);
        }
    }
}
