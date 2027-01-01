package com.crownandblade.render.bake;

/** What grows in the fields and how many stages it goes through; made in render.Tilth. */
public final class Crops {

    public enum Kind {
        WHEAT, ROOTS, FLAX
    }

    /** From sprouts to harvest. */
    public static final int STAGES = 5;

    private Crops() {
    }
}
