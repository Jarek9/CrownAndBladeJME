package com.crownandblade.render.bake;

/**
 * The fixed camera and sun every baked image is drawn for.
 *
 * Must match the battle camera exactly: a baked frame is only correct when it
 * is shown on a quad facing the same direction it was rendered from, and the
 * battle camera never rotates. Change the eye vector in BattleState and this
 * has to change with it.
 */
public final class View {

    /** Unit vector from the scene toward the camera. */
    public static final V TOWARD;
    /** Screen right, horizontal. */
    public static final V RIGHT;
    /** Screen up, tilted back with the view. */
    public static final V UP;

    /**
     * Unit vector toward the sun: high, from the upper left of the screen and a
     * little toward the viewer, so faces turned to the player are lit and
     * shadows fall right and slightly back - the painter's convention, and the
     * one that keeps figures readable.
     */
    public static final V SUN;

    static {
        TOWARD = new V(1, 1.15, 1).norm();
        RIGHT = new V(1, 0, -1).norm();
        UP = V.UP.add(TOWARD, -TOWARD.y).norm();
        V horizontalToward = new V(1, 0, 1).norm();
        V left = RIGHT.mul(-1);
        SUN = left.mul(0.62).add(horizontalToward, 0.30).add(V.UP, 1.25).norm();
    }

    private View() {
    }

    /** Pictures all round of whatever goes about, where the eight are not enough. */
    public static final int FINE = 16;

    /**
     * Horizontal direction a figure faces in screen direction d (0..7), or,
     * with 8 added, half way from that one to the next.
     */
    public static V facing(int direction) {
        double a = ((direction & 7) + (direction & 8) / 16.0) * Math.PI / 4.0;
        V h = new V(1, 0, 1).norm();
        return h.mul(Math.cos(a)).add(RIGHT, Math.sin(a));
    }

    /**
     * Screen direction index for a world-space heading.
     *
     * 0 faces the viewer, 2 screen right, 4 away, 6 screen left.
     */
    public static int direction(float dx, float dz) {
        double c = (dx + dz) * 0.70710678;
        double s = (dx - dz) * 0.70710678;
        if (c * c + s * s < 1e-10) {
            return 0;
        }
        double a = Math.atan2(s, c);
        int d = (int) Math.round(a / (Math.PI / 4.0));
        return ((d % 8) + 8) % 8;
    }
}
