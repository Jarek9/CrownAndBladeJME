package com.crownandblade.world;

import com.crownandblade.core.Campaign;
import java.util.Arrays;

/**
 * The overview map of the whole world, generated from the campaign seed.
 *
 * Parameters were fitted against a measured reference: land share, inland water
 * share, lake and island counts, and coastline roughness. Four fields are
 * combined.
 *
 * The warp field bends the sampling grid, so coasts fold into bays and
 * peninsulas instead of running as smooth arcs. The land field shapes the
 * continent. The wetness field decides, smoothly across the map, how much
 * inland water a place gets - dry areas end up with a few lakes, wet ones break
 * into archipelagos. Wetness is a field rather than a per-region roll on
 * purpose: a per-region value would draw a visible seam along every grid line.
 * The water field carves the actual lakes and channels.
 *
 * Water line and terrain bands are taken from the height distribution of each
 * world rather than being fixed constants, so every world has the same land
 * share and a comparable terrain mix no matter how high its continent happened
 * to come out.
 *
 * A region made entirely of water would be unplayable, so each region's land
 * share is measured and short regions get their sea level pushed down. The
 * correction is stored per region but applied bilinearly interpolated, which
 * again avoids seams at the borders.
 *
 * heightAt() is the single source of truth: the battle map generator samples
 * the same field at BATTLE_CELLS resolution, so what the player sees on the
 * world map is what they get when they enter the region.
 */
public final class WorldMap {

    /**
     * Resolution of the overview map; divisible by Campaign.GRID.
     */
    public static final int CELLS = 240;

    /**
     * Resolution of one region's playable map.
     */
    public static final int BATTLE_CELLS = 512;

    private static final int CELLS_PER_REGION = CELLS / Campaign.GRID;

    /**
     * Share of the map that ends up dry, matched to the reference.
     */
    private static final float LAND_SHARE = 0.645f;

    /**
     * A region below this land share gets its sea level pushed down.
     */
    private static final float MIN_LAND = 0.32f;

    // Fitted generator constants.
    private static final int LAND_OCTAVES = 8;
    private static final float LAND_FREQ = 14.0f;
    private static final float LAND_PERSISTENCE = 0.58f;
    private static final int WATER_OCTAVES = 4;
    private static final float WATER_FREQ = 55.0f;
    private static final float WATER_PERSISTENCE = 0.5f;
    private static final float WARP_FREQ = 20.0f;
    private static final float WARP_AMOUNT = 0.10f;
    private static final float CUT_BASE = 0.40f;
    private static final float CUT_WET = 0.28f;
    private static final float CARVE = 2.3f;
    private static final float EDGE = 0.06f;

    public enum Terrain {
        DEEP(24, 44, 78),
        WATER(42, 78, 120),
        SAND(196, 178, 120),
        PLAINS(96, 132, 72),
        FOREST(56, 96, 54),
        HILLS(124, 118, 82),
        MOUNTAIN(152, 148, 142),
        SNOW(238, 242, 248);

        public final int r, g, b;

        Terrain(int r, int g, int b) {
            this.r = r;
            this.g = g;
            this.b = b;
        }
    }

    private final long seed;
    private final Perlin moisture;
    private final float[] adjust = new float[Campaign.REGIONS];
    private final Terrain[] cells = new Terrain[CELLS * CELLS];

    private float waterLine;
    private float sandFloor, waterFloor;
    private float forestFloor, hillsFloor, mountainFloor, snowFloor;

    public WorldMap(long seed) {
        this.seed = seed;
        this.moisture = new Perlin(seed ^ 0x51F3A2C7L);

        float[] raw = new float[CELLS * CELLS];
        for (int y = 0; y < CELLS; y++) {
            for (int x = 0; x < CELLS; x++) {
                raw[y * CELLS + x] = rawHeight(x / (float) CELLS, y / (float) CELLS);
            }
        }

        // Water line first, from the raw distribution: every world gets the
        // same land share regardless of how high its continent came out.
        waterLine = quantile(raw, 1f - LAND_SHARE);

        int perRegion = CELLS_PER_REGION * CELLS_PER_REGION;
        for (int pass = 0; pass < 8; pass++) {
            int[] land = new int[Campaign.REGIONS];
            for (int y = 0; y < CELLS; y++) {
                for (int x = 0; x < CELLS; x++) {
                    float h = raw[y * CELLS + x]
                            + adjustAt(x / (float) CELLS, y / (float) CELLS);
                    if (h >= waterLine) {
                        land[Campaign.index(x / CELLS_PER_REGION, y / CELLS_PER_REGION)]++;
                    }
                }
            }
            boolean settled = true;
            for (int r = 0; r < Campaign.REGIONS; r++) {
                float share = land[r] / (float) perRegion;
                if (share < MIN_LAND) {
                    adjust[r] += (MIN_LAND - share) * 0.5f;
                    settled = false;
                }
            }
            if (settled) {
                break;
            }
        }

        float[] heights = new float[CELLS * CELLS];
        for (int y = 0; y < CELLS; y++) {
            for (int x = 0; x < CELLS; x++) {
                heights[y * CELLS + x] = raw[y * CELLS + x]
                        + adjustAt(x / (float) CELLS, y / (float) CELLS);
            }
        }
        computeBands(heights);

        for (int y = 0; y < CELLS; y++) {
            for (int x = 0; x < CELLS; x++) {
                int i = y * CELLS + x;
                cells[i] = classify(heights[i],
                        moistureAt(x / (float) CELLS, y / (float) CELLS));
            }
        }
    }

    public Terrain at(int x, int y) {
        return cells[y * CELLS + x];
    }

    /**
     * Height anywhere in the world, in normalized 0..1 map coordinates.
     */
    public float heightAt(float u, float v) {
        return rawHeight(u, v) + adjustAt(u, v);
    }

    public Terrain terrainAt(float u, float v) {
        return classify(heightAt(u, v), moistureAt(u, v));
    }

    public float waterLine() {
        return waterLine;
    }

    /** Below this the sea is deep: no wading. */
    public float waterFloor() {
        return waterFloor;
    }

    /** Where hills begin; rivers rise above it. */
    public float mountainFloor() {
        return mountainFloor;
    }

    public float hillsFloor() {
        return hillsFloor;
    }

    /**
     * Coarse form for callers with no moisture to hand, such as the surround.
     */
    public Terrain classify(float h) {
        return classify(h, 0.5f);
    }

    /**
     * Terrain from height and moisture together.
     *
     * Height alone lays a region out in concentric bands - plain, wood, hill,
     * peak, always in that order. Letting moisture decide between open ground
     * and woodland at the same altitude is what breaks the rings and makes one
     * hillside wooded while the next is bare.
     */
    public Terrain classify(float h, float moisture) {
        if (h >= snowFloor) {
            return Terrain.SNOW;
        }
        if (h >= mountainFloor) {
            return Terrain.MOUNTAIN;
        }
        if (h >= hillsFloor) {
            return moisture > 0.62f ? Terrain.FOREST : Terrain.HILLS;
        }
        if (h >= waterLine) {
            return moisture > 0.52f ? Terrain.FOREST : Terrain.PLAINS;
        }
        if (h >= sandFloor) {
            return Terrain.SAND;
        }
        if (h >= waterFloor) {
            return Terrain.WATER;
        }
        return Terrain.DEEP;
    }

    /**
     * Band edges from this world's own height distribution.
     */
    private void computeBands(float[] heights) {
        int landCount = 0;
        for (float h : heights) {
            if (h >= waterLine) {
                landCount++;
            }
        }
        float[] land = new float[landCount];
        float[] sea = new float[heights.length - landCount];
        int li = 0, si = 0;
        for (float h : heights) {
            if (h >= waterLine) {
                land[li++] = h;
            } else {
                sea[si++] = h;
            }
        }
        // forestFloor is no longer a band edge - moisture decides that now -
        // but the quantiles still set where hills and peaks begin.
        forestFloor = quantile(land, 0.45f);
        hillsFloor = quantile(land, 0.72f);
        mountainFloor = quantile(land, 0.91f);
        snowFloor = quantile(land, 0.985f);
        sandFloor = quantile(sea, 0.85f);
        waterFloor = quantile(sea, 0.45f);
    }

    private static float quantile(float[] values, float q) {
        if (values.length == 0) {
            return 0f;
        }
        float[] copy = values.clone();
        Arrays.sort(copy);
        int i = Math.round(q * (copy.length - 1));
        return copy[Math.max(0, Math.min(copy.length - 1, i))];
    }

    // ---------------------------------------------------------- generation
    private float rawHeight(float u, float v) {
        // Domain warp: folds coastlines into bays and peninsulas.
        float wu = u + (fbm(u, v, seed + 5501L, 3, WARP_FREQ, 0.5f) - 0.5f) * WARP_AMOUNT;
        float wv = v + (fbm(u, v, seed + 6607L, 3, WARP_FREQ, 0.5f) - 0.5f) * WARP_AMOUNT;

        float land = fbm(wu, wv, seed, LAND_OCTAVES, LAND_FREQ, LAND_PERSISTENCE);
        float wet = fbm(u, v, seed + 9001L, 2, 2.2f, 0.5f);
        float water = fbm(wu, wv, seed + 7717L, WATER_OCTAVES, WATER_FREQ, WATER_PERSISTENCE);

        float h = land * border(u, v);

        // Wetness squared so dry stays dry and only genuinely wet areas flood.
        float cut = CUT_BASE + wet * wet * CUT_WET;
        float depth = cut - water;
        if (depth > 0f) {
            h -= depth * CARVE;
        }
        return h;
    }

    /**
     * Per-region sea level correction, interpolated between region centres.
     */
    private float adjustAt(float u, float v) {
        float gx = u * Campaign.GRID - 0.5f;
        float gy = v * Campaign.GRID - 0.5f;
        int x0 = (int) Math.floor(gx);
        int y0 = (int) Math.floor(gy);
        float fx = gx - x0;
        float fy = gy - y0;

        float a00 = adjustOf(x0, y0);
        float a10 = adjustOf(x0 + 1, y0);
        float a01 = adjustOf(x0, y0 + 1);
        float a11 = adjustOf(x0 + 1, y0 + 1);

        float top = a00 + (a10 - a00) * fx;
        float bottom = a01 + (a11 - a01) * fx;
        return top + (bottom - top) * fy;
    }

    private float adjustOf(int col, int row) {
        int c = Math.max(0, Math.min(Campaign.GRID - 1, col));
        int r = Math.max(0, Math.min(Campaign.GRID - 1, row));
        return adjust[Campaign.index(c, r)];
    }

    // ------------------------------------------------------------- painting
    /**
     * @return CELLS x CELLS RGBA bytes, first row at the bottom (texture order)
     */
    public byte[] toRgba(Campaign campaign) {
        byte[] out = new byte[CELLS * CELLS * 4];

        for (int y = 0; y < CELLS; y++) {
            for (int x = 0; x < CELLS; x++) {
                Terrain t = cells[y * CELLS + x];
                float r = t.r, g = t.g, b = t.b;

                int region = Campaign.index(x / CELLS_PER_REGION, y / CELLS_PER_REGION);
                if (!campaign.isUnlocked(region)) {
                    // Locked land: dark and drained of colour, still readable.
                    float grey = (r + g + b) / 3f;
                    r = (r * 0.25f + grey * 0.75f) * 0.42f;
                    g = (g * 0.25f + grey * 0.75f) * 0.42f;
                    b = (b * 0.25f + grey * 0.75f) * 0.42f;
                } else if (campaign.isConquered(region)) {
                    r = r * 0.78f + 205f * 0.22f;
                    g = g * 0.78f + 172f * 0.22f;
                    b = b * 0.78f + 92f * 0.22f;
                }

                // Flip vertically: row 0 of the map is the top row on screen.
                int p = ((CELLS - 1 - y) * CELLS + x) * 4;
                out[p] = (byte) clamp(r);
                out[p + 1] = (byte) clamp(g);
                out[p + 2] = (byte) clamp(b);
                out[p + 3] = (byte) 255;
            }
        }
        return out;
    }

    private static int clamp(float v) {
        return v < 0f ? 0 : (v > 255f ? 255 : (int) v);
    }

    /**
     * Noise access for generators that continue this cascade at finer scale.
     */
    public static float detail(float u, float v, long seed, int octaves,
            float frequency, float persistence) {
        return fbm(u, v, seed, octaves, frequency, persistence);
    }

    // ---------------------------------------------------------------- noise
    private static float fbm(float x, float y, long seed, int octaves,
            float frequency, float persistence) {
        float sum = 0f;
        float amp = 1f;
        float total = 0f;
        float freq = frequency;
        for (int octave = 0; octave < octaves; octave++) {
            sum += noise(x * freq, y * freq, seed + octave * 7919L) * amp;
            total += amp;
            amp *= persistence;
            freq *= 2f;
        }
        return sum / total;
    }

    private static float noise(float x, float y, long seed) {
        int x0 = (int) Math.floor(x);
        int y0 = (int) Math.floor(y);
        float fx = smooth(x - x0);
        float fy = smooth(y - y0);

        float n00 = hash(x0, y0, seed);
        float n10 = hash(x0 + 1, y0, seed);
        float n01 = hash(x0, y0 + 1, seed);
        float n11 = hash(x0 + 1, y0 + 1, seed);

        float top = n00 + (n10 - n00) * fx;
        float bottom = n01 + (n11 - n01) * fx;
        return top + (bottom - top) * fy;
    }

    private static float smooth(float t) {
        return t * t * (3f - 2f * t);
    }

    private static float hash(int x, int y, long seed) {
        long h = seed + x * 341873128712L + y * 132897987541L;
        h ^= (h >>> 33);
        h *= 0xff51afd7ed558ccdL;
        h ^= (h >>> 33);
        h *= 0xc4ceb9fe1a85ec53L;
        h ^= (h >>> 33);
        return (h >>> 40) / (float) (1 << 24);
    }

    /**
     * Fades the outer edge of the map into the sea.
     */
    private static float border(float u, float v) {
        float d = Math.min(Math.min(u, 1f - u), Math.min(v, 1f - v));
        if (d >= EDGE) {
            return 1f;
        }
        if (d <= 0f) {
            return 0f;
        }
        return smooth(d / EDGE);
    }

    /**
     * Moisture, 0..1, at any point in the world.
     *
     * Two scales summed. The slow one decides whether a whole region tends wet
     * or dry, so neighbouring regions differ in character. The fast one varies
     * within a region, so a single map has both wooded valleys and open
     * pasture. One scale alone gives either uniform regions or noise.
     */
    public float moistureAt(float u, float v) {
        double broad = moisture.fbm(u * 3.0, v * 3.0, 3, 0.5, 2.0);
        double local = moisture.fbm(u * 26.0 + 11.3, v * 26.0 + 7.1, 3, 0.5, 2.0);
        return (float) (broad * 0.55 + local * 0.45);
    }
}
