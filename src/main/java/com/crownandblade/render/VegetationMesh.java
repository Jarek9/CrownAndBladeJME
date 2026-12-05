package com.crownandblade.render;

import com.crownandblade.core.GameClock;
import com.crownandblade.render.bake.Trees;
import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Vegetation;
import com.jme3.asset.AssetManager;
import com.jme3.scene.Node;

/**
 * Trees and shrubs, from the baked atlas, one batch per map chunk.
 *
 * Chunked because plants change one at a time - a sapling sprouts, a tree is
 * felled - and redrawing a sixty-fourth of the forest is cheap where
 * redrawing all of it was the stutter. A young plant is its grown frame drawn
 * smaller; per-plant vigour varies the size, so no two stands look stamped.
 */
public final class VegetationMesh {

    /** World height of a plant at full growth, per species. */
    public static final float CONIFER_HEIGHT = 4.2f;
    public static final float BROADLEAF_HEIGHT = 3.6f;
    public static final float SHRUB_HEIGHT = 1.1f;

    private final Sprites sprites;
    private final FrameBatch[] chunks;

    public VegetationMesh(Sprites sprites, AssetManager assets, Node parent) {
        this.sprites = sprites;
        this.chunks = new FrameBatch[Vegetation.CHUNKS * Vegetation.CHUNKS];
        for (int i = 0; i < chunks.length; i++) {
            chunks[i] = new FrameBatch(sprites, assets, parent, "vegetation-" + i, true);
        }
    }

    public void rebuild(int chunk, BattleMap map, Vegetation vegetation, double day,
                        GameClock.Season season) {
        FrameBatch batch = chunks[chunk];
        batch.clear();
        for (Vegetation.Plant p : vegetation.plants()) {
            if (Vegetation.chunkOf(p.x, p.z) != chunk) {
                continue;
            }
            float scale = vegetation.scaleOf(p, day);
            if (scale < 0.03f) {
                continue;
            }
            Frame f = frame(p, season);
            float ground = map.elevationAt(p.x, p.z);
            float shade = (0.86f + (p.vigour - 0.75f) * 0.55f)
                    * (0.74f + 0.26f * TerrainTexture.sunlight(map, p.x, p.z));
            batch.add(f, p.x, ground, p.z, scale, shade, shade, shade, 1f, lift(p.species) * scale);
        }
        batch.flush();
    }

    /**
     * Rebuilds several chunks in one pass over the plants, rather than one
     * pass per chunk: with ten thousand plants and sixty-four chunks, the
     * scan was most of the cost.
     */
    public void rebuild(int[] which, int count, BattleMap map, Vegetation vegetation, double day,
                        GameClock.Season season) {
        if (count == 1) {
            rebuild(which[0], map, vegetation, day, season);
            return;
        }
        int[] slot = new int[Vegetation.CHUNKS * Vegetation.CHUNKS];
        java.util.Arrays.fill(slot, -1);
        for (int k = 0; k < count; k++) {
            slot[which[k]] = k;
            chunks[which[k]].clear();
        }
        for (Vegetation.Plant p : vegetation.plants()) {
            int c = Vegetation.chunkOf(p.x, p.z);
            if (slot[c] < 0) {
                continue;
            }
            float scale = vegetation.scaleOf(p, day);
            if (scale < 0.03f) {
                continue;
            }
            Frame f = frame(p, season);
            float ground = map.elevationAt(p.x, p.z);
            float shade = (0.86f + (p.vigour - 0.75f) * 0.55f)
                    * (0.74f + 0.26f * TerrainTexture.sunlight(map, p.x, p.z));
            chunks[c].add(f, p.x, ground, p.z, scale, shade, shade, shade, 1f, lift(p.species) * scale);
        }
        for (int k = 0; k < count; k++) {
            chunks[which[k]].flush();
        }
    }

    public Frame frame(Vegetation.Plant p, GameClock.Season season) {
        return sprites.tree(WorldSprites.SPECIES[p.species.ordinal()], stateOf(p, season), p.variant);
    }

    /** Season frame for a living plant; withering and dead have their own. */
    public static int stateOf(Vegetation.Plant p, GameClock.Season season) {
        return p.stage == 2 ? com.crownandblade.render.bake.Trees.DEAD
                : p.stage == 1 ? com.crownandblade.render.bake.Trees.WITHERED : season.ordinal();
    }

    private static float lift(Vegetation.Species species) {
        return species.woody() ? 1.2f : 0.5f;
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
}
