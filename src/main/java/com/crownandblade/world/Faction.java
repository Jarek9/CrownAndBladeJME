package com.crownandblade.world;

import com.jme3.math.ColorRGBA;

/**
 * Sides in the campaign, and the colour each one wears.
 *
 * Colour lives with the faction rather than in the renderer because it is not
 * decoration: it is the one piece of information a player reads before any
 * other, from any distance, and it has to be identical on a villager's tunic,
 * on a banner over the square and later on a soldier's shield. One definition
 * makes that automatic; a colour chosen at each draw site does not.
 */
public enum Faction {

    /** Villages the player has taken. */
    PLAYER("owner.player", new ColorRGBA(0.24f, 0.40f, 0.78f, 1f)),

    /** Everyone the player has yet to conquer. */
    ENEMY("owner.enemy", new ColorRGBA(0.70f, 0.15f, 0.14f, 1f)),

    /** Unaligned - no banner, no quarrel. */
    NEUTRAL("owner.neutral", new ColorRGBA(0.48f, 0.46f, 0.38f, 1f));

    private final String key;
    private final ColorRGBA colour;

    Faction(String key, ColorRGBA colour) {
        this.key = key;
        this.colour = colour;
    }

    public String key() {
        return key;
    }

    public ColorRGBA colour() {
        return colour;
    }

    /** Darker shade for shadowed folds and the lower half of a banner. */
    public ColorRGBA shade() {
        return new ColorRGBA(colour.r * 0.62f, colour.g * 0.62f, colour.b * 0.62f, 1f);
    }
}