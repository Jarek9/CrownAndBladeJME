package com.crownandblade.render.bake;

/**
 * Three straw hives on a bench under a board against the rain, by the
 * orchard. Drawn as the region loads and not with the rest of the pictures:
 * there is only the one, and it is small.
 */
public final class Skeps {

    /** Half the width and the height of the canvas it needs, in world units. */
    public static final double HALF = 1.35, HIGH = 1.7;

    private static final Mat STRAW = Mat.of(0xCDA552).as(Mat.Grain.WOVEN), COIL = Mat.of(0xA97F38).as(Mat.Grain.WOVEN);
    private static final Mat POST = Mat.of(0x6E4C2C).as(Mat.Grain.TIMBER), BOARD = Mat.of(0x8E6A40).as(Mat.Grain.TIMBER);
    private static final Mat HOLE = Mat.of(0x17100A), STONE = Mat.of(0x8A857A);

    private Skeps() {
    }

    public static void draw(Raster r) {
        r.ink = 0.6;
        // Along the screen, the mouths to the front and a little aside.
        V along = V.of(View.RIGHT.x, 0, View.RIGHT.z).norm(), out = View.facing(0);
        for (int e = -1; e <= 1; e += 2) {
            for (int k = -1; k <= 1; k += 2) {
                V foot = along.mul(e * 0.88).add(out, k * 0.20);
                r.capsule(foot, foot.add(V.UP, k < 0 ? 1.28 : 0.34), 0.034, 0.030, POST);
            }
        }
        r.box(V.of(0, 0.36, 0), along.mul(0.98), V.of(0, 0.028, 0), out.mul(0.27), BOARD);
        // The board over them slopes to the back.
        V back = out.mul(-0.20);
        r.box(back.add(V.UP, 1.27).add(out, 0.10), along.mul(1.04), V.of(0, 0.022, 0), out.mul(0.30).add(V.UP, 0.05), BOARD.shade(0.92));
        r.sphere(back.add(V.UP, 1.36).add(along, -0.55).add(out, 0.05), 0.075, STONE);
        r.sphere(back.add(V.UP, 1.36).add(along, 0.62).add(out, 0.12), 0.065, STONE.shade(1.1));
        for (int i = -1; i <= 1; i++) {
            V at = along.mul(i * 0.60).add(out, 0.02 * (i & 1));
            double big = i == 0 ? 1.0 : 0.90;
            int coils = 9;
            for (int c = 0; c < coils; c++) {
                // A rope of straw wound into a dome.
                double u = c / (double) (coils - 1), rad = 0.235 * big * Math.sqrt(Math.max(0.02, 1 - u * u * 0.97)), y = 0.415 + 0.50 * big * u;
                int parts = 16;
                for (int k = 0; k < parts; k++) {
                    double a = k * 2 * Math.PI / parts, b = (k + 1) * 2 * Math.PI / parts;
                    r.capsule(at.add(along, Math.cos(a) * rad).add(out, Math.sin(a) * rad).add(V.UP, y),
                            at.add(along, Math.cos(b) * rad).add(out, Math.sin(b) * rad).add(V.UP, y + 0.003), 0.036, c % 2 == 0 ? STRAW : COIL);
                }
            }
            r.ellipsoid(at.add(V.UP, 0.62), along.mul(0.20 * big), V.of(0, 0.27 * big, 0), out.mul(0.20 * big), COIL);
            r.sphere(at.add(V.UP, 0.415 + 0.53 * big), 0.045, STRAW);
            V mouth = at.add(out, 0.262 * big).add(V.UP, 0.455);
            r.ellipsoid(mouth, along.mul(0.062), V.of(0, 0.040, 0), out.mul(0.022), HOLE);
            r.box(mouth.add(V.UP, -0.050).add(out, 0.03), along.mul(0.085), V.of(0, 0.008, 0), out.mul(0.045), BOARD.shade(1.15));
        }
    }
}
