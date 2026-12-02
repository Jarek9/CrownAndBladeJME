package com.crownandblade.ui;

import java.util.HashMap;
import java.util.Map;

/**
 * Letter shapes built from straight strokes inside a normalized box.
 * Coordinates run 0..1 on both axes: x to the right, y up, 0 = baseline.
 * Round letters are approximated with clipped corners so that every glyph
 * uses the same quad-per-stroke code path in TitleBanner.
 *
 * Only the letters needed by the game title are defined. Adding a letter
 * means one more put(...) call - no other class changes.
 */
public final class Glyphs {

    /** One stroke of a letter, in normalized glyph space. */
    public static final class Seg {

        public final float x1, y1, x2, y2;

        Seg(float x1, float y1, float x2, float y2) {
            this.x1 = x1;
            this.y1 = y1;
            this.x2 = x2;
            this.y2 = y2;
        }
    }

    private static final Map<Character, Seg[]> SHAPES = new HashMap<>();

    static {
        put('A', 0.00f, 0.00f, 0.50f, 1.00f,
                 0.50f, 1.00f, 1.00f, 0.00f,
                 0.17f, 0.34f, 0.83f, 0.34f);

        put('B', 0.00f, 0.00f, 0.00f, 1.00f,
                 0.00f, 1.00f, 0.70f, 1.00f,
                 0.70f, 1.00f, 0.94f, 0.82f,
                 0.94f, 0.82f, 0.94f, 0.68f,
                 0.94f, 0.68f, 0.70f, 0.52f,
                 0.70f, 0.52f, 0.00f, 0.52f,
                 0.70f, 0.52f, 1.00f, 0.34f,
                 1.00f, 0.34f, 1.00f, 0.18f,
                 1.00f, 0.18f, 0.70f, 0.00f,
                 0.70f, 0.00f, 0.00f, 0.00f);

        put('C', 0.92f, 1.00f, 0.28f, 1.00f,
                 0.28f, 1.00f, 0.00f, 0.74f,
                 0.00f, 0.74f, 0.00f, 0.26f,
                 0.00f, 0.26f, 0.28f, 0.00f,
                 0.28f, 0.00f, 0.92f, 0.00f);

        put('D', 0.00f, 0.00f, 0.00f, 1.00f,
                 0.00f, 1.00f, 0.66f, 1.00f,
                 0.66f, 1.00f, 1.00f, 0.72f,
                 1.00f, 0.72f, 1.00f, 0.28f,
                 1.00f, 0.28f, 0.66f, 0.00f,
                 0.66f, 0.00f, 0.00f, 0.00f);

        put('E', 0.00f, 0.00f, 0.00f, 1.00f,
                 0.00f, 1.00f, 0.90f, 1.00f,
                 0.00f, 0.52f, 0.70f, 0.52f,
                 0.00f, 0.00f, 0.90f, 0.00f);

        put('L', 0.00f, 1.00f, 0.00f, 0.00f,
                 0.00f, 0.00f, 0.90f, 0.00f);

        put('N', 0.00f, 0.00f, 0.00f, 1.00f,
                 0.00f, 1.00f, 1.00f, 0.00f,
                 1.00f, 0.00f, 1.00f, 1.00f);

        put('O', 0.28f, 1.00f, 0.72f, 1.00f,
                 0.72f, 1.00f, 1.00f, 0.74f,
                 1.00f, 0.74f, 1.00f, 0.26f,
                 1.00f, 0.26f, 0.72f, 0.00f,
                 0.72f, 0.00f, 0.28f, 0.00f,
                 0.28f, 0.00f, 0.00f, 0.26f,
                 0.00f, 0.26f, 0.00f, 0.74f,
                 0.00f, 0.74f, 0.28f, 1.00f);

        put('R', 0.00f, 0.00f, 0.00f, 1.00f,
                 0.00f, 1.00f, 0.70f, 1.00f,
                 0.70f, 1.00f, 1.00f, 0.80f,
                 1.00f, 0.80f, 1.00f, 0.66f,
                 1.00f, 0.66f, 0.70f, 0.48f,
                 0.70f, 0.48f, 0.00f, 0.48f,
                 0.42f, 0.48f, 1.00f, 0.00f);

        put('W', 0.00f, 1.00f, 0.20f, 0.00f,
                 0.20f, 0.00f, 0.50f, 0.66f,
                 0.50f, 0.66f, 0.80f, 0.00f,
                 0.80f, 0.00f, 1.00f, 1.00f);
    }

    private static void put(char c, float... v) {
        Seg[] segs = new Seg[v.length / 4];
        for (int i = 0; i < segs.length; i++) {
            int b = i * 4;
            segs[i] = new Seg(v[b], v[b + 1], v[b + 2], v[b + 3]);
        }
        SHAPES.put(c, segs);
    }

    /** Strokes of the given letter, or null when the glyph is not defined. */
    public static Seg[] get(char c) {
        return SHAPES.get(c);
    }

    private Glyphs() {
    }
}