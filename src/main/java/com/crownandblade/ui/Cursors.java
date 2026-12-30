package com.crownandblade.ui;

import com.jme3.cursors.plugins.JmeCursor;
import com.jme3.util.BufferUtils;

/**
 * The mouse pointer, rasterized rather than loaded from an icon file.
 *
 * Same reasoning as the sprites and the sound: no asset to ship, no licence to
 * track, and the shape is a dozen lines of geometry. A cursor is one of the few
 * things a player looks at for the entire session, so a sword instead of a
 * system arrow is cheap characterisation.
 *
 * Drawn tip-first at the top left. That is where every pointer's hot spot
 * lives, and a sword pointing the other way would have its hot spot in the
 * middle of the blade, which feels wrong even when it is accurate.
 */
public final class Cursors {

    /** The sword is measured on a square of so many. */
    private static final int BOX = 32;
    /** Pixels across, and to one of those. */
    private static int size = BOX;
    private static float fold = 1f;

    private Cursors() {
    }

    /** @param scale how much larger than on a full HD screen */
    public static JmeCursor sword(float scale) {
        size = Math.max(BOX, Math.round(BOX * scale));
        fold = size / (float) BOX;
        int[] pixels = new int[size * size];

        // Dark outline first, drawn wider; every coloured stroke lands on top.
        stroke(pixels, 2, 2, 19, 19, 3.4f, 0xFF141110);
        stroke(pixels, 12, 22, 23, 11, 3.2f, 0xFF141110);
        stroke(pixels, 19, 19, 26, 26, 3.2f, 0xFF141110);
        disc(pixels, 27, 27, 3.0f, 0xFF141110);

        // Blade: a bright edge on the upper left, shaded on the lower right,
        // which is the same light direction the terrain and sprites use.
        stroke(pixels, 2, 2, 19, 19, 2.2f, 0xFF6E7480);
        stroke(pixels, 2, 3, 18, 19, 1.1f, 0xFFD8DEE8);

        // The fuller down the middle, seen where the pointer is large enough.
        stroke(pixels, 5, 5.4f, 16, 16.4f, 0.5f, 0xFF8E95A2);
        stroke(pixels, 2.6f, 1.9f, 19, 18.2f, 0.45f, 0xFFF6F8FC);
        // Crossguard, grip, pommel.
        stroke(pixels, 12, 22, 23, 11, 1.9f, 0xFFB08A34);
        stroke(pixels, 13, 21, 22, 12, 0.8f, 0xFFE6C368);
        stroke(pixels, 19, 19, 26, 26, 1.8f, 0xFF5A3E24);
        for (int k = 0; k < 4; k++) {
            // The grip bound with wire.
            stroke(pixels, 20.0f + 1.5f * k, 21.4f + 1.5f * k, 21.4f + 1.5f * k, 20.0f + 1.5f * k, 0.45f, 0xFFC09A58);
        }
        disc(pixels, 27, 27, 2.0f, 0xFFC8A044);
        disc(pixels, 26, 26, 0.9f, 0xFFF0DA9A);

        // Cursor rasters are read bottom up while the drawing above runs top
        // down, so the rows are reversed here rather than in every stroke.
        int[] flipped = new int[pixels.length];
        for (int y = 0; y < size; y++) {
            System.arraycopy(pixels, y * size, flipped, (size - 1 - y) * size, size);
        }

        JmeCursor cursor = new JmeCursor();
        cursor.setWidth(size);
        cursor.setHeight(size);
        cursor.setNumImages(1);
        // Blade tip, measured from the bottom like the raster.
        cursor.setxHotSpot(Math.round(fold));
        cursor.setyHotSpot(size - 1 - Math.round(fold));
        cursor.setImagesData(BufferUtils.createIntBuffer(flipped));
        return cursor;
    }

    /**
     * Thick line with a one-pixel soft edge.
     */
    private static void stroke(int[] pixels, float x0, float y0, float x1, float y1,
            float width, int argb) {
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                float d = distanceToSegment((x + 0.5f) / fold, (y + 0.5f) / fold, x0, y0, x1, y1) * fold;
                blend(pixels, x, y, argb, coverage(d, width * fold));
            }
        }
    }

    private static void disc(int[] pixels, float cx, float cy, float radius, int argb) {
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                float dx = x + 0.5f - cx * fold;
                float dy = y + 0.5f - cy * fold;
                float d = (float) Math.sqrt(dx * dx + dy * dy);
                blend(pixels, x, y, argb, coverage(d, radius * 2f * fold));
            }
        }
    }

    private static float coverage(float distance, float width) {
        float half = width * 0.5f;
        if (distance <= half - 0.5f) {
            return 1f;
        }
        if (distance >= half + 0.5f) {
            return 0f;
        }
        return (half + 0.5f - distance);
    }

    private static void blend(int[] pixels, int x, int y, int argb, float alpha) {
        if (alpha <= 0f) {
            return;
        }
        int index = y * size + x;
        int dst = pixels[index];
        float sa = alpha * (((argb >>> 24) & 0xFF) / 255f);
        float da = ((dst >>> 24) & 0xFF) / 255f;
        float outA = sa + da * (1f - sa);
        if (outA <= 0f) {
            pixels[index] = 0;
            return;
        }
        int r = mix((argb >> 16) & 0xFF, (dst >> 16) & 0xFF, sa, da, outA);
        int g = mix((argb >> 8) & 0xFF, (dst >> 8) & 0xFF, sa, da, outA);
        int b = mix(argb & 0xFF, dst & 0xFF, sa, da, outA);
        pixels[index] = (Math.round(outA * 255f) << 24) | (r << 16) | (g << 8) | b;
    }

    private static int mix(int src, int dst, float sa, float da, float outA) {
        float v = (src / 255f * sa + dst / 255f * da * (1f - sa)) / outA;
        return Math.max(0, Math.min(255, Math.round(v * 255f)));
    }

    private static float distanceToSegment(float px, float py,
            float x0, float y0, float x1, float y1) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float lengthSq = dx * dx + dy * dy;
        float t = lengthSq <= 0f ? 0f : ((px - x0) * dx + (py - y0) * dy) / lengthSq;
        t = Math.max(0f, Math.min(1f, t));
        float qx = x0 + dx * t;
        float qy = y0 + dy * t;
        return (float) Math.sqrt((px - qx) * (px - qx) + (py - qy) * (py - qy));
    }
}
