package com.crownandblade.render;

import com.crownandblade.core.GameClock;
import com.crownandblade.render.bake.Trees;
import com.crownandblade.world.Vegetation;

/**
 * Hands the plants of a part of the map to Wildwood, which draws them.
 *
 * By chunks, because plants change one at a time - a sapling sprouts, a tree
 * is felled - and redrawing a sixty-fourth of the forest is cheap where
 * redrawing all of it was the stutter.
 */
public final class VegetationMesh {

    /** World height of a plant at full growth, per species. */
    public static final float CONIFER_HEIGHT = 4.2f;
    public static final float BROADLEAF_HEIGHT = 3.6f;
    public static final float SHRUB_HEIGHT = 1.1f;

    private Wildwood wood;

    public void setWood(Wildwood all) {
        wood = all;
    }

    /**
     * Rebuilds several chunks in one pass over the plants, rather than one
     * pass per chunk: with ten thousand plants and sixty-four chunks, the
     * scan was most of the cost.
     */
    public void rebuild(int[] which, int count, Vegetation vegetation, double day, GameClock.Season season) {
        boolean[] anew = new boolean[Vegetation.CHUNKS * Vegetation.CHUNKS];
        for (int k = 0; k < count; k++) {
            anew[which[k]] = true;
            wood.clear(which[k]);
        }
        for (Vegetation.Plant p : vegetation.plants()) {
            int c = Vegetation.chunkOf(p.x, p.z);
            if (!anew[c]) {
                continue;
            }
            float scale = vegetation.scaleOf(p, day);
            if (scale >= 0.03f) {
                wood.plant(c, p, scale, stateOf(p, season));
            }
        }
    }

    /** Season frame for a living plant; withering and dead have their own. */
    public static int stateOf(Vegetation.Plant p, GameClock.Season season) {
        return p.stage == 2 ? com.crownandblade.render.bake.Trees.DEAD
                : p.stage == 1 ? com.crownandblade.render.bake.Trees.WITHERED : season.ordinal();
    }

    public static float heightOf(Vegetation.Species species) {
        switch (species) {
            case CONIFER:
                return CONIFER_HEIGHT * Wildwood.GROWN;
            case BROADLEAF:
                return BROADLEAF_HEIGHT * Wildwood.GROWN;
            case SHRUB:
            default:
                return SHRUB_HEIGHT;
        }
    }
}
