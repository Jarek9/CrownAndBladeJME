package com.crownandblade.render.bake;

/**
 * Surface description for the baker.
 *
 * Colour is linear 0..1. A team surface stores no colour of its own: its lit
 * brightness goes into the team mask and the shader adds the faction colour at
 * draw time, so one baked army serves every side.
 */
public final class Mat {

    /** Optional procedural colour, given the surface point in model space. */
    public interface Paint {
        /** Writes linear rgb into out. */
        void at(double x, double y, double z, double nx, double ny, double nz, double[] out);
    }

    public final double r, g, b;
    public final double spec;
    public final boolean team;
    public final boolean emissive;
    public final Paint paint;

    private Mat(double r, double g, double b, double spec, boolean team, boolean emissive, Paint paint) {
        this.r = r;
        this.g = g;
        this.b = b;
        this.spec = spec;
        this.team = team;
        this.emissive = emissive;
        this.paint = paint;
    }

    public static Mat of(int rgb) {
        return new Mat(((rgb >> 16) & 255) / 255.0, ((rgb >> 8) & 255) / 255.0,
                (rgb & 255) / 255.0, 0, false, false, null);
    }

    public static Mat metal(int rgb) {
        Mat m = of(rgb);
        return new Mat(m.r, m.g, m.b, 0.9, false, false, null);
    }

    /** Faction-coloured cloth; brightness scales the faction colour. */
    public static Mat team(double brightness) {
        return new Mat(brightness, brightness, brightness, 0, true, false, null);
    }

    public static Mat glow(int rgb) {
        Mat m = of(rgb);
        return new Mat(m.r, m.g, m.b, 0, false, true, null);
    }

    public static Mat paint(Paint p) {
        return new Mat(1, 1, 1, 0, false, false, p);
    }

    /** The same surface, unlit: used for fire and anything else that glows. */
    public Mat glowing() {
        return new Mat(r, g, b, spec, team, true, paint);
    }

    public Mat shade(double k) {
        return new Mat(r * k, g * k, b * k, spec, team, emissive, paint);
    }

    /** Hex helper for palettes written as 0xRRGGBB. */
    public static double[] rgb(int c) {
        return new double[]{((c >> 16) & 255) / 255.0, ((c >> 8) & 255) / 255.0, (c & 255) / 255.0};
    }
}
