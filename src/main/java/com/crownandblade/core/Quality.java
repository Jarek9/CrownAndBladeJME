package com.crownandblade.core;

/**
 * How much the graphics card is asked to do: how fine shadows and reflections
 * are, whether there are any, and how close a thing must be to be drawn in
 * all its detail. Kept in the settings.
 */
public enum Quality {
    LOW(0, 0, 0.5f), MEDIUM(2048, 640, 0.75f), HIGH(4096, 1280, 1f);

    private static final String KEY = "graphics", KEY_COUNTER = "frameCounter";
    private static Quality now;
    private static Boolean counter;

    /** Dots along a side of the map of shadows, and across the picture of what is in the water; 0 for none. */
    public final int shadows, mirror;
    /** What the size of things on the screen is taken times when it is settled how much detail they get. */
    public final float detail;

    Quality(int shadows, int mirror, float detail) {
        this.shadows = shadows;
        this.mirror = mirror;
        this.detail = detail;
    }

    public static Quality now() {
        if (now == null) {
            now = HIGH;
            for (Quality q : values()) {
                if (q.name().equalsIgnoreCase(Config.get(KEY, ""))) {
                    now = q;
                }
            }
        }
        return now;
    }

    /** The next one, from the highest round to the lowest. */
    public static Quality next() {
        now = values()[(now().ordinal() + 1) % values().length];
        Config.set(KEY, now.name().toLowerCase(java.util.Locale.ROOT));
        return now;
    }

    /** What it is called, for a button. */
    public static String label() {
        return I18n.get("gfx.quality", I18n.get("gfx." + now().name().toLowerCase(java.util.Locale.ROOT)));
    }

    /** Whether frames per second are shown. */
    public static boolean counted() {
        if (counter == null) {
            counter = Boolean.parseBoolean(Config.get(KEY_COUNTER, "false"));
        }
        return counter;
    }

    public static void count(boolean on) {
        counter = on;
        Config.set(KEY_COUNTER, Boolean.toString(on));
    }
}
