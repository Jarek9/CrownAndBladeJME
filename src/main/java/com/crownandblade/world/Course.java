package com.crownandblade.world;

/**
 * The way somebody is seen to be going, finer than the eight ways the game
 * reckons with: taken from the ground he covers. Someone walking a little
 * across one of the eight used to be drawn sliding sideways along it.
 *
 * Kept for drawing alone; nothing in the game is decided by it.
 */
public final class Course {

    /** Ground covered before a heading is taken from it, and how much is no walking but being put elsewhere. */
    private static final float COVERED = 0.08f, PLACED = 3f;
    /** How far past the middle between two pictures the heading has to be before the other is taken, in eighths. */
    private static final float STICK = 0.09f;

    private float x, z, at = -1f;
    private boolean going;

    /**
     * Moves the drawn heading on.
     *
     * @param from   the way he is drawn turned, 0..8; negative if not yet seen
     * @param facing the way he faces for the game, 0..7
     * @param walks  whether he is covering ground; if not, he turns to {@code facing}
     * @return the way he is drawn turned now
     */
    public float turn(float from, int facing, float nx, float nz, boolean walks, float seconds) {
        if (!walks || !going) {
            going = walks;
            x = nx;
            z = nz;
            at = -1f;
            return Unit.turn(from, facing, seconds);
        }
        float dx = nx - x, dz = nz - z, far = dx * dx + dz * dz;
        if (far >= COVERED * COVERED) {
            at = far > PLACED * PLACED ? -1f : exactly(dx, dz);
            x = nx;
            z = nz;
        }
        // Going one way and looking another, he backs away from something.
        if (at < 0f || Math.abs(apart(at, facing)) > 1.05f) {
            return Unit.turn(from, facing, seconds);
        }
        float shown = Math.round(from * 2f) / 2f;
        return Unit.turn(from, from >= 0f && Math.abs(apart(at, shown)) < 0.25f + STICK ? shown : Math.round(at * 2f) / 2f, seconds);
    }

    /** A heading in eighths of a turn, 0..8, counted as {@link Unit#direction} does. */
    static float exactly(float dx, float dz) {
        double a = Math.atan2(dx - dz, dx + dz) / (Math.PI / 4);
        return (float) (a < 0 ? a + 8 : a);
    }

    /** From {@code b} to {@code a} the short way round. */
    private static float apart(float a, float b) {
        float d = a - b;
        return d - 8f * Math.round(d / 8f);
    }
}
