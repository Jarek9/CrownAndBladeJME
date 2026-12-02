package com.crownandblade.render;

import java.util.ArrayList;
import java.util.List;

/**
 * A procedural vector sprite: a flat silhouette built from coloured triangles.
 *
 * Coordinates are in unit space - the base sits at y = 0 and a sprite of
 * nominal size reaches y = 1, with x running across the billboard plane at
 * the same scale. An instance then only needs a position and a size.
 *
 * Vector rather than a rasterized atlas, for one concrete reason: the camera
 * zooms across a range of roughly forty to one. A bitmap sharp enough at full
 * zoom-in would cost a frame per species, per season, per growth stage, and
 * per tint; triangles stay crisp at every distance and take a colour multiply
 * for free.
 */
public final class Sprite {

    private final float[] xy;
    private final float[] rgb;

    private Sprite(float[] xy, float[] rgb) {
        this.xy = xy;
        this.rgb = rgb;
    }

    public int triangles() {
        return rgb.length / 3;
    }

    float x(int triangle, int corner) {
        return xy[triangle * 6 + corner * 2];
    }

    float y(int triangle, int corner) {
        return xy[triangle * 6 + corner * 2 + 1];
    }

    float red(int triangle) {
        return rgb[triangle * 3];
    }

    float green(int triangle) {
        return rgb[triangle * 3 + 1];
    }

    float blue(int triangle) {
        return rgb[triangle * 3 + 2];
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        private final List<float[]> tris = new ArrayList<>();
        private final List<float[]> colours = new ArrayList<>();

        public Builder tri(float ax, float ay, float bx, float by, float cx, float cy,
                           float r, float g, float b) {
            tris.add(new float[]{ax, ay, bx, by, cx, cy});
            colours.add(new float[]{r, g, b});
            return this;
        }

        /** Axis-aligned box, the usual trunk or beam. */
        public Builder box(float cx, float bottom, float halfWidth, float top,
                           float r, float g, float b) {
            tri(cx - halfWidth, bottom, cx + halfWidth, bottom, cx + halfWidth, top, r, g, b);
            tri(cx - halfWidth, bottom, cx + halfWidth, top, cx - halfWidth, top, r, g, b);
            return this;
        }

        /** Regular fan, used for crowns and rounded bodies. */
        public Builder disc(float cx, float cy, float radiusX, float radiusY, int sides,
                            float r, float g, float b) {
            for (int i = 0; i < sides; i++) {
                double a0 = Math.PI * 2 * i / sides;
                double a1 = Math.PI * 2 * (i + 1) / sides;
                tri(cx, cy,
                        cx + (float) Math.cos(a0) * radiusX, cy + (float) Math.sin(a0) * radiusY,
                        cx + (float) Math.cos(a1) * radiusX, cy + (float) Math.sin(a1) * radiusY,
                        r, g, b);
            }
            return this;
        }

        public Sprite build() {
            float[] xy = new float[tris.size() * 6];
            float[] rgb = new float[colours.size() * 3];
            for (int i = 0; i < tris.size(); i++) {
                System.arraycopy(tris.get(i), 0, xy, i * 6, 6);
                System.arraycopy(colours.get(i), 0, rgb, i * 3, 3);
            }
            return new Sprite(xy, rgb);
        }
    }
}