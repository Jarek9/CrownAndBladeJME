package com.crownandblade.world;

/**
 * Rivers in spate.
 *
 * In spring the snow comes off the hills and the rivers rise over their
 * banks into the water meadows; a wet spell in any season can do the same
 * in a smaller way. While the water is out the low ground is a brown sheet
 * a man wades through, the fords are too deep to cross, and the riverside
 * fields stand drowned - and when it goes down it leaves the silt that
 * makes those fields the best in the region.
 *
 * The flood has one level for the whole region, rising and falling with
 * the season and the rain; how far it reaches is the river's own flood
 * plain - the ground barely above its surface.
 */
public final class Floods implements java.io.Serializable {
    private static final long serialVersionUID = 1L;

    /** Cells per side: the same grid as the worn paths, so the shader can share coordinates. */
    public static final int SIZE = Tracks.SIZE;
    /** Above this the fords are under water. */
    public static final float FORDS_DROWN = 0.35f;
    /** How fast the water rises or falls, per day. */
    private static final float RATE = 0.09f;

    /** How high the rivers stand: 0 in their banks .. 1 a great flood. */
    private float level;
    /** Days the region has been in spring, for the snowmelt. */
    private float springDays;
    private transient float[] plain;
    private transient int version;
    private transient BattleMap map;

    public boolean attached() {
        return map != null;
    }

    public void attach(BattleMap map) {
        this.map = map;
        plain = null;
        map.setFloods(this);
    }

    public float level() {
        return level;
    }

    public int version() {
        return version;
    }

    /** Whether the fords are drowned right now. */
    public boolean fordsDrowned() {
        return level > FORDS_DROWN;
    }

    /**
     * A day's rise or fall.
     *
     * @param rain   how hard it rained today, 0..1
     * @param wet    a wet region: higher floods
     */
    public void day(com.crownandblade.core.GameClock.Season season, float rain, boolean wet) {
        float target;
        if (season == com.crownandblade.core.GameClock.Season.SPRING) {
            springDays += 1f;
            // The melt comes in the first weeks of spring and tails off;
            // rain on top of it brings the real floods.
            float melt = Math.max(0f, 1f - springDays / 25f);
            target = 0.18f * melt + 0.38f * rain + (melt > 0f ? 0.05f : 0f);
        } else {
            springDays = 0f;
            target = season == com.crownandblade.core.GameClock.Season.WINTER ? 0f : 0.3f * rain;
        }
        if (wet) {
            target *= 1.35f;
        }
        target = Math.min(1f, target);
        float before = level;
        level += Math.max(-RATE, Math.min(RATE, target - level));
        if (Math.abs(level - before) > 1e-4f) {
            version++;
        }
    }

    /** How deep the flood is in a cell, 0 dry .. 1. */
    public float depthAt(float x, float z) {
        if (level <= 0.02f) {
            return 0f;
        }
        float[] p = plain();
        if (p == null) {
            return 0f;
        }
        int cx = (int) (x / Tracks.CELL), cz = (int) (z / Tracks.CELL);
        if (cx < 0 || cz < 0 || cx >= SIZE || cz >= SIZE) {
            return 0f;
        }
        return depth(p[cz * SIZE + cx]);
    }

    private float depth(float threshold) {
        // A flood of 1 reaches ground about one and a half units above the river.
        float reach = level * 1.5f;
        return threshold >= reach ? 0f : Math.min(1f, (reach - threshold) / 0.5f);
    }

    private float[] plain() {
        if (plain == null && map != null) {
            plain = map.floodPlain(SIZE);
        }
        return plain;
    }

    /** One byte per cell for the ground shader. */
    public void toBytes(java.nio.ByteBuffer out) {
        out.clear();
        float[] p = plain();
        for (int i = 0; i < SIZE * SIZE; i++) {
            float d = p == null || level <= 0.02f ? 0f : depth(p[i]);
            out.put((byte) Math.round(d * 255f));
        }
        out.flip();
    }
}
