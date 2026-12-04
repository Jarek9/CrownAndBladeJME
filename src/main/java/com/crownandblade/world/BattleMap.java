package com.crownandblade.world;

import com.crownandblade.core.Campaign;
import java.util.List;

/**
 * The playable map of a single region, at BATTLE_CELLS resolution.
 *
 * Heights come from the same field the world map was drawn from, sampled over
 * this region's slice of the world domain, so the overview really is a
 * miniature of what the player walks on. On top of that comes a local detail
 * octave: the world map's noise cascade runs out of frequency long before
 * one-cell scale, and without it a region would be visibly smooth up close.
 *
 * Water is stored as a flat surface. Every vertex below the water line is
 * pinned to elevation zero, so lakes and sea render as one level plane without
 * a separate water mesh or a second draw pass.
 */
public final class BattleMap implements java.io.Serializable {
    private static final long serialVersionUID = 1L;


    /**
     * Vertices per side; one more than cells, as a heightmap needs corners.
     */
    public static final int VERTS = WorldMap.BATTLE_CELLS + 1;

    /**
     * World units per cell.
     */
    public static final float CELL = 1f;

    /**
     * Height units per unit of the normalized height field.
     */
    public static final float RELIEF = 70f;

    private final int region;
    private final float waterLine;
    private final float[] height = new float[VERTS * VERTS];
    private final float[] moisture = new float[VERTS * VERTS];
    private final WorldMap.Terrain[] terrain = new WorldMap.Terrain[VERTS * VERTS];
    /** Created on first use, so saves from before paths existed load fine. */
    private Tracks tracks;

    public BattleMap(WorldMap world, Campaign campaign, int region) {
        this.region = region;
        this.waterLine = world.waterLine();

        int col = Campaign.column(region);
        int row = Campaign.row(region);
        long detailSeed = campaign.regionSeed(region);

        for (int y = 0; y < VERTS; y++) {
            for (int x = 0; x < VERTS; x++) {
                float u = (col + x / (float) WorldMap.BATTLE_CELLS) / Campaign.GRID;
                float v = (row + y / (float) WorldMap.BATTLE_CELLS) / Campaign.GRID;

                float h = world.heightAt(u, v);
                // Continues the cascade past where the world map stopped.
                h += (WorldMap.detail(u, v, detailSeed, 4, 240f, 0.55f) - 0.5f) * 0.055f;

                int i = y * VERTS + x;
                height[i] = h;
                moisture[i] = world.moistureAt(u, v);
            }
        }
        boolean[] ford = new boolean[VERTS * VERTS];
        riverDepth = new float[VERTS * VERTS];
        rivers = Rivers.carve(height, moisture, ford, riverDepth, VERTS, waterLine, world.waterFloor(),
                world.hillsFloor(), detailSeed);
        for (int i = 0; i < terrain.length; i++) {
            // A ford stands dry but reads as the sand shoal it is; a river's
            // channel is too deep to wade.
            terrain[i] = ford[i] ? WorldMap.Terrain.SAND
                    : riverDepth[i] > RIVER_WATER ? WorldMap.Terrain.DEEP
                    : world.classify(height[i], moisture[i]);
        }
    }

    /** Depth of river water over each vertex, in elevation units; null in old saves. */
    private float[] riverDepth;
    /** River water deeper than this is water to walk round, not ground. */
    private static final float RIVER_WATER = 0.3f;

    /** River water depth here, bilinear; 0 off any river. */
    public float riverDepthAt(float x, float z) {
        if (riverDepth == null) {
            return 0f;
        }
        int max = VERTS - 1;
        float cx = Math.max(0f, Math.min(max, x)), cz = Math.max(0f, Math.min(max, z));
        int x0 = (int) cx, z0 = (int) cz;
        int x1 = Math.min(max, x0 + 1), z1 = Math.min(max, z0 + 1);
        float fx = cx - x0, fz = cz - z0;
        float top = riverDepth[z0 * VERTS + x0] + (riverDepth[z0 * VERTS + x1] - riverDepth[z0 * VERTS + x0]) * fx;
        float bot = riverDepth[z1 * VERTS + x0] + (riverDepth[z1 * VERTS + x1] - riverDepth[z1 * VERTS + x0]) * fx;
        return top + (bot - top) * fz;
    }

    /** The region's rivers; empty for a map saved before rivers existed. */
    private List<Rivers.River> rivers;

    /** How many rivers cross the region. */
    public int riverCount() {
        return rivers == null ? 0 : rivers.size();
    }

    public String riverName(int i) {
        return rivers.get(i).name;
    }

    /** Where the fords of a river are, as {x, z} pairs. */
    public List<float[]> fords(int i) {
        return rivers.get(i).fords;
    }

    /** Every ford in the region. */
    public List<float[]> allFords() {
        List<float[]> out = new java.util.ArrayList<>();
        if (rivers != null) {
            for (Rivers.River r : rivers) {
                out.addAll(r.fords);
            }
        }
        return out;
    }

    /**
     * How close the nearest river runs, coarsely; for the water meadows that
     * make riverside fields richer. Infinity with no river.
     */
    public float riverDistance(float x, float z) {
        if (rivers == null || rivers.isEmpty()) {
            return Float.MAX_VALUE;
        }
        float best = Float.MAX_VALUE;
        for (Rivers.River r : rivers) {
            for (int i = 0; i < r.xs.length; i += 3) {
                float dx = r.xs[i] - x, dz = r.zs[i] - z;
                float d = dx * dx + dz * dz;
                if (d < best) {
                    best = d;
                }
            }
        }
        return (float) Math.sqrt(best);
    }

    /** The paths worn into this region's ground. */
    public Tracks tracks() {
        if (tracks == null) {
            tracks = new Tracks();
        }
        return tracks;
    }

    public int region() {
        return region;
    }

    public float waterLine() {
        return waterLine;
    }

    public float height(int x, int y) {
        return height[y * VERTS + x];
    }

    public WorldMap.Terrain terrain(int x, int y) {
        return terrain[y * VERTS + x];
    }

    public boolean isWater(int x, int y) {
        int i = y * VERTS + x;
        return height[i] < waterLine || (riverDepth != null && riverDepth[i] > RIVER_WATER);
    }

    /**
     * Rendered Y of a vertex; water is pinned flat at zero.
     */
    public float elevation(int x, int y) {
        float h = height[y * VERTS + x];
        return h < waterLine ? 0f : (h - waterLine) * RELIEF;
    }

    /**
     * Width of the map in world units.
     */
    public static float span() {
        return WorldMap.BATTLE_CELLS * CELL;
    }

    /**
     * Ground height between vertices, bilinearly interpolated.
     */
    public float elevationAt(float x, float z) {
        int max = VERTS - 1;
        float cx = Math.max(0f, Math.min(max, x));
        float cz = Math.max(0f, Math.min(max, z));
        int x0 = (int) cx;
        int z0 = (int) cz;
        int x1 = Math.min(max, x0 + 1);
        int z1 = Math.min(max, z0 + 1);
        float fx = cx - x0;
        float fz = cz - z0;

        float top = elevation(x0, z0) + (elevation(x1, z0) - elevation(x0, z0)) * fx;
        float bottom = elevation(x0, z1) + (elevation(x1, z1) - elevation(x0, z1)) * fx;
        return top + (bottom - top) * fz;
    }

    /**
     * How fast the ground rises going away from the camera, per world unit.
     *
     * The view runs along the diagonal, so this samples along that diagonal
     * rather than along an axis: a slope that climbs steeply northward but is
     * flat eastward hides nothing if the camera looks along the flat one.
     */
    public float slopeAwayFromView(float x, float z) {
        float step = 3f;
        // Away from the camera is -X and -Z for the fixed isometric angle.
        float ahead = elevationAt(x - step * 0.7071f, z - step * 0.7071f);
        return (ahead - elevationAt(x, z)) / step;
    }
    
        public float moisture(int x, int y) {
        return moisture[y * VERTS + x];
    }

    /**
     * Grass-carrying capacity of the ground, after the AOW soil model.
     * Rock, sand and snow carry little or nothing, which is what stops flocks
     * from grazing a mountainside.
     */
    public float soil(int x, int y) {
        switch (terrain[y * VERTS + x]) {
            case PLAINS:
            case FOREST:
                return 1f;
            case SAND:
                return 0.35f;
            case HILLS:
                return 0.25f;
            default:
                return 0f;
        }
    }
    
        /**
     * Water deep enough to look like water.
     *
     * isWater is a vertex test against the water line, and the sand band sits
     * immediately above it - so a beach reads as dry while still looking wet,
     * and the shallowest water reads as wet while being drawn as sand. Fish
     * and boats need the surface, not the threshold.
     */
    public boolean isOpenWater(float x, float z) {
        int max = VERTS - 1;
        int ix = Math.round(x);
        int iz = Math.round(z);
        if (ix < 1 || iz < 1 || ix > max - 1 || iz > max - 1) {
            return false;
        }
        // Sea and lakes only: a river runs above sea level and carries no boats.
        return (terrain(ix, iz) == WorldMap.Terrain.WATER
                || terrain(ix, iz) == WorldMap.Terrain.DEEP) && height(ix, iz) < waterLine;
    }
}
