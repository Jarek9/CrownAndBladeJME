package com.crownandblade.render;

import com.crownandblade.core.GameClock;
import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Vegetation;
import com.jme3.asset.AssetManager;
import com.jme3.math.ColorRGBA;
import com.jme3.scene.Geometry;

/**
 * Places the region's plants into one sprite batch.
 *
 * All shape knowledge lives in SpriteFactory - this class only decides where a
 * plant stands, how big it is today and how its colour varies.
 */
public final class VegetationMesh {

    /**
     * World height of a plant at full growth, per species.
     */
    public static final float CONIFER_HEIGHT = 4.2f;
    public static final float BROADLEAF_HEIGHT = 3.6f;
    public static final float SHRUB_HEIGHT = 1.1f;

    private VegetationMesh() {
    }

    public static Geometry build(AssetManager assets, BattleMap map,
            Vegetation vegetation, int chunk, double day,
            GameClock.Season season) {
        // Sized for this chunk's share of the population, not the whole map:
        // over-allocating here was what produced the periodic stall.
        SpriteBatch batch = new SpriteBatch(vegetation.count() / Vegetation.CHUNKS + 64);

        for (Vegetation.Plant p : vegetation.plants()) {
            if (Vegetation.chunkOf(p.x, p.z) != chunk) {
                continue;
            }
            float scale = vegetation.scaleOf(p, day);
            if (scale < 0.03f) {
                continue;
            }
            Shape shape = SpriteFactory.plant(p.species, season, p.variant);
            float ground = map.elevation(Math.round(p.x), Math.round(p.z));
            batch.add(shape, p.x, ground, p.z, heightOf(p.species) * scale, tint(p));
        }
        return batch.build(assets, "vegetation-" + chunk);
    }

    public static float heightOf(Vegetation.Species species) {
        switch (species) {
            case CONIFER:
                return CONIFER_HEIGHT;
            case BROADLEAF:
                return BROADLEAF_HEIGHT;
            case SHRUB:
            default:
                return SHRUB_HEIGHT;
        }
    }

    /**
     * Per-plant brightness variation so a forest is not one flat colour.
     */
    private static ColorRGBA tint(Vegetation.Plant p) {
        float v = 0.86f + (p.vigour - 0.75f) * 0.55f;
        return new ColorRGBA(v, v, v, 1f);
    }
}
