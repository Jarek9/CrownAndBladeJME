package com.crownandblade.core;

/**
 * Game time, deliberately decoupled from frame time.
 *
 * Simulation runs on a fixed tick of TICK_DAYS game days. At speed 40 that is
 * hundreds of ticks per real second, and at 15 fps it is dozens per frame -
 * either way each tick advances the world by exactly the same amount. Tying
 * simulation to tpf instead would make trees grow and sheep breed at a rate
 * that depends on the frame rate, and the faster the game runs the worse the
 * drift gets.
 *
 * Ticks per frame are capped. If a frame takes far too long - a map build, a
 * garbage collection, a dragged window - the backlog is dropped rather than
 * repaid, because repaying it costs even more time and the game spirals.
 *
 * Speed moves along a ladder rather than by one: stepping from 1 to 40 in
 * single increments would be forty keypresses.
 */
public final class GameClock implements java.io.Serializable {
    private static final long serialVersionUID = 1L;


    /**
     * One simulation tick, in game days.
     */
    public static final float TICK_DAYS = 0.05f;

    /**
     * Game days that pass per real second at speed 1.
     */
    private static final float DAYS_PER_SECOND = 0.125f;

    /**
     * Season lengths in game days, in the proportions the 3D build settled on:
     * a long summer, a short hard winter. Equal seasons make winter feel like a
     * quarter of the year spent watching a village not work, which is a
     * different game from one where winter is a snap to survive.
     */
    private static final int[] SEASON_DAYS = {40, 60, 40, 20};
    private static final int DAYS_PER_YEAR = 160;

    /**
     * Backlog beyond this many ticks in one frame is discarded.
     */
    private static final int MAX_TICKS_PER_FRAME = 80;

    private static final int[] SPEEDS = {1, 2, 3, 5, 8, 9, 10, 11, 12, 20, 30, 40};

    public enum Season {
        SPRING("season.spring"),
        SUMMER("season.summer"),
        AUTUMN("season.autumn"),
        WINTER("season.winter");

        private final String key;

        Season(String key) {
            this.key = key;
        }

        public String key() {
            return key;
        }
    }

    private double days;
    private float accumulator;
    private int speedIndex;
    private boolean paused;

    /**
     * Advances game time and reports how many fixed ticks the simulation owes.
     *
     * @param tpf real seconds since the previous frame
     * @return number of ticks to run, already capped
     */
    public int advance(float tpf) {
        if (paused) {
            return 0;
        }
        accumulator += tpf * speed() * DAYS_PER_SECOND;

        int ticks = 0;
        while (accumulator >= TICK_DAYS && ticks < MAX_TICKS_PER_FRAME) {
            accumulator -= TICK_DAYS;
            days += TICK_DAYS;
            ticks++;
        }
        if (ticks == MAX_TICKS_PER_FRAME) {
            accumulator = 0f;
        }
        return ticks;
    }

    public double days() {
        return days;
    }

    public int year() {
        return (int) (days / DAYS_PER_YEAR) + 1;
    }

    private int dayOfYear() {
        return (int) (days % DAYS_PER_YEAR);
    }

    public Season season() {
        return seasonOf(days);
    }

    /** The season on a given game day, for code that has the day but no clock. */
    public static Season seasonOf(double days) {
        int day = (int) (days % DAYS_PER_YEAR);
        for (int i = 0; i < SEASON_DAYS.length; i++) {
            if (day < SEASON_DAYS[i]) {
                return Season.values()[i];
            }
            day -= SEASON_DAYS[i];
        }
        return Season.WINTER;
    }

    /**
     * Day within the current season, counting from one.
     */
    public int dayOfSeason() {
        int day = dayOfYear();
        for (int length : SEASON_DAYS) {
            if (day < length) {
                return day + 1;
            }
            day -= length;
        }
        return 1;
    }

    /**
     * How far through the current season, 0..1 - for blending visuals.
     */
    public float seasonProgress() {
        int day = dayOfYear();
        for (int length : SEASON_DAYS) {
            if (day < length) {
                return day / (float) length;
            }
            day -= length;
        }
        return 1f;
    }

    /**
     * Fields lie fallow under snow.
     */
    public boolean canFarm() {
        return season() != Season.WINTER;
    }

    /**
     * How much a day's labour yields. Taken from the 3D build's balance rather
     * than invented: spring and summer well above one, autumn tapering, winter
     * nothing at all.
     */
    public float foodProductionModifier() {
        switch (season()) {
            case SPRING:
                return 1.5f;
            case SUMMER:
                return 1.8f;
            case AUTUMN:
                return 1.2f;
            case WINTER:
            default:
                return 0f;
        }
    }

    /**
     * Cold costs more to survive, which is what makes stores matter.
     */
    public float foodConsumptionModifier() {
        return season() == Season.WINTER ? 1.5f : 1f;
    }

    /**
     * Movement multiplier for armies. Winter is the only season that slows
     * them, and this is the single place that rule lives.
     */
    public float marchSpeedFactor() {
        return season() == Season.WINTER ? 0.6f : 1f;
    }

    public int speed() {
        return SPEEDS[speedIndex];
    }

    public void faster() {
        if (speedIndex < SPEEDS.length - 1) {
            speedIndex++;
        }
    }

    public void slower() {
        if (speedIndex > 0) {
            speedIndex--;
        }
    }

    public boolean isPaused() {
        return paused;
    }

    public void togglePause() {
        paused = !paused;
    }

    /**
     * Game days that will elapse over one frame of the given length.
     *
     * Movement integrates in this rather than in ticks: a tick is nearly half a
     * real second at speed one, and animals stepping at that rate look broken.
     * Distance per game day comes out the same either way.
     */
    public float elapsedDays(float tpf) {
        return paused ? 0f : tpf * speed() * DAYS_PER_SECOND;
    }
}
