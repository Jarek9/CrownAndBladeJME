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
        riverSurface = new float[VERTS * VERTS];
        java.util.Arrays.fill(riverSurface, NO_WATER);
        rivers = Rivers.carve(height, moisture, ford, riverDepth, riverSurface, VERTS, waterLine, world.waterFloor(),
                world.hillsFloor(), detailSeed);
        crossing = ford;
        // Level ground for the villages, before the water finds its places:
        // nothing may well up under them.
        shelves = Shelves.lay(height, riverDepth, ford, VERTS, waterLine, world.hillsFloor(), RELIEF,
                Region.villageCount(col + row), detailSeed);
        // Fens first, from the sea and the rivers: lakes in the hills are
        // clear tarns, not the heart of a bog.
        marsh = Marshes.grow(height, moisture, riverDepth, ford, VERTS, waterLine, RELIEF, detailSeed);
        Shelves.drain(marsh, VERTS, shelves);
        lakes = Lakes.fill(height, riverDepth, VERTS, waterLine, RELIEF, detailSeed, shelves);
        moor = Moors.grow(height, moisture, marsh, VERTS, world.hillsFloor(), world.mountainFloor(), RELIEF, detailSeed);
        for (int i = 0; i < terrain.length; i++) {
            // A ford stands dry but reads as the sand shoal it is; a river's
            // channel is too deep to wade.
            terrain[i] = ford[i] ? WorldMap.Terrain.SAND
                    : riverDepth[i] > RIVER_WATER ? WorldMap.Terrain.DEEP
                    : world.classify(height[i], moisture[i]);
        }
    }

    /** Where the villages stand; null in old saves. */
    private List<Shelves.Shelf> shelves;

    /** The level places made for villages, best first; empty when there are none. */
    List<Shelves.Shelf> shelves() {
        return shelves == null ? java.util.Collections.emptyList() : shelves;
    }

    /** The region's lakes; null in old saves. */
    private List<Lakes.Lake> lakes;

    public int lakeCount() {
        return lakes == null ? 0 : lakes.size();
    }

    public String lakeName(int i) {
        return lakes.get(i).name;
    }

    /** Which vertices are lake water; built on first use from the lakes. */
    private transient boolean[] lakeMask;

    /** Whether a point is on one of the lakes. */
    public boolean isLake(float x, float z) {
        if (lakes == null || lakes.isEmpty()) {
            return false;
        }
        boolean[] m = lakeMask;
        if (m == null) {
            m = new boolean[VERTS * VERTS];
            for (Lakes.Lake l : lakes) {
                if (l.cells != null) {
                    for (int c : l.cells) {
                        m[c] = true;
                    }
                }
            }
            lakeMask = m;
        }
        int ix = Math.round(x), iz = Math.round(z);
        return ix >= 0 && iz >= 0 && ix < VERTS && iz < VERTS && m[iz * VERTS + ix];
    }

    /**
     * Water a boat can fish and a fish can leap from: the open sea, or the
     * deep middle of a lake - not a river's narrow channel.
     */
    public boolean isFishingWater(float x, float z) {
        return isOpenWater(x, z) || (isLake(x, z) && riverDepthAt(x, z) > 0.8f);
    }

    /** {x, z} of a lake's middle. */
    public float[] lakeAt(int i) {
        return new float[]{lakes.get(i).x, lakes.get(i).z};
    }

    /** Fords and bridges: the only dry ways over a river. Null in old saves. */
    private boolean[] crossing;
    /** Bridges built by villagers: {x, z, across-x, across-z, half-length}. */
    private List<float[]> bridges;

    /** Whether a point is on a ford or a bridge. */
    public boolean isCrossing(float x, float z) {
        if (crossing == null) {
            return false;
        }
        int ix = Math.round(x), iz = Math.round(z);
        if (ix < 0 || iz < 0 || ix >= VERTS || iz >= VERTS) {
            return false;
        }
        return crossing[iz * VERTS + ix];
    }

    public List<float[]> bridges() {
        return bridges == null ? java.util.Collections.emptyList() : bridges;
    }

    /**
     * Where a bridge would serve: a point on a river, the river's heading
     * there, and how wide the water is. Null when no river runs within
     * {@code reach} of (x, z), or when a crossing is already close by.
     *
     * @return {x, z, across-x, across-z, half-length}
     */
    public float[] bridgeSite(float x, float z, float reach) {
        if (rivers == null) {
            return null;
        }
        float[] best = null;
        float bestD = reach * reach;
        for (Rivers.River r : rivers) {
            int n = r.xs.length;
            // Not at the spring, where it is a brook, nor where it meets the sea.
            for (int i = n / 6; i < n - n / 8; i++) {
                float dx = r.xs[i] - x, dz = r.zs[i] - z;
                float d = dx * dx + dz * dz;
                if (d >= bestD) {
                    continue;
                }
                float tx = r.xs[Math.min(n - 1, i + 2)] - r.xs[Math.max(0, i - 2)];
                float tz = r.zs[Math.min(n - 1, i + 2)] - r.zs[Math.max(0, i - 2)];
                float tl = (float) Math.hypot(tx, tz) + 1e-4f;
                bestD = d;
                best = new float[]{r.xs[i], r.zs[i], -tz / tl, tx / tl, 0f};
            }
        }
        if (best == null) {
            return null;
        }
        for (float[] f : allFords()) {
            if (Math.hypot(f[0] - best[0], f[1] - best[1]) < 45f) {
                return null;
            }
        }
        for (float[] b : bridges()) {
            if (Math.hypot(b[0] - best[0], b[1] - best[1]) < 45f) {
                return null;
            }
        }
        // Long enough to reach dry ground on both sides.
        float half = 2f;
        while (half < 9f && (riverDepthAt(best[0] + best[2] * half, best[1] + best[3] * half) > 0.05f
                || riverDepthAt(best[0] - best[2] * half, best[1] - best[3] * half) > 0.05f)) {
            half += 0.5f;
        }
        best[4] = half + 1f;
        return best;
    }

    /**
     * Lays a bridge: the water under the deck becomes a dry way across. The
     * deck itself is drawn by the renderer from {@link #bridges()}.
     */
    public void buildBridge(float[] site) {
        if (bridges == null) {
            bridges = new java.util.ArrayList<>();
        }
        if (crossing == null) {
            crossing = new boolean[VERTS * VERTS];
        }
        // The deck's level, worked out before the bridge is there: the
        // higher bank, a hand above it. The ground under it is left as it
        // was - the river still runs below - and walkers cross at the deck.
        float level = deckHeight(site);
        float[] kept = java.util.Arrays.copyOf(site, 6);
        kept[5] = level;
        bridges.add(kept);
        if (deck == null) {
            deck = new float[VERTS * VERTS];
        }
        float cx = site[0], cz = site[1], ax = site[2], az = site[3], half = site[4];
        int r = (int) Math.ceil(half) + 2;
        for (int z = (int) cz - r; z <= cz + r; z++) {
            for (int x = (int) cx - r; x <= cx + r; x++) {
                if (x < 0 || z < 0 || x >= VERTS || z >= VERTS) {
                    continue;
                }
                float rx = x - cx, rz = z - cz;
                float across = rx * ax + rz * az;
                float along = -rx * az + rz * ax;
                if (Math.abs(across) <= half + 0.5f && Math.abs(along) <= 1.6f) {
                    int v = z * VERTS + x;
                    crossing[v] = true;
                    deck[v] = Math.max(deck[v], level);
                }
            }
        }
    }

    /** The bridge whose deck is within {@code reach} of a point, or null. */
    public float[] bridgeNear(float x, float z, float reach) {
        if (bridges == null) {
            return null;
        }
        float[] best = null;
        float bestD = reach;
        for (float[] b : bridges) {
            // Distance to the deck's centre line, not just its middle.
            float rx = x - b[0], rz = z - b[1];
            float across = Math.max(0f, Math.abs(rx * b[2] + rz * b[3]) - b[4]);
            float along = Math.abs(-rx * b[3] + rz * b[2]);
            float d = (float) Math.hypot(across, along);
            if (d < bestD) {
                bestD = d;
                best = b;
            }
        }
        return best;
    }

    /**
     * Burns a bridge: the deck is gone and the river is a river again there.
     * The village that built it may in time build another.
     */
    public void burnBridge(float[] bridge) {
        if (bridges == null || !bridges.remove(bridge) || deck == null) {
            return;
        }
        float cx = bridge[0], cz = bridge[1], ax = bridge[2], az = bridge[3], half = bridge[4];
        int r = (int) Math.ceil(half) + 2;
        for (int z = (int) cz - r; z <= cz + r; z++) {
            for (int x = (int) cx - r; x <= cx + r; x++) {
                if (x < 0 || z < 0 || x >= VERTS || z >= VERTS) {
                    continue;
                }
                float rx = x - cx, rz = z - cz;
                float across = rx * ax + rz * az;
                float along = -rx * az + rz * ax;
                if (Math.abs(across) <= half + 0.5f && Math.abs(along) <= 1.6f) {
                    int v = z * VERTS + x;
                    crossing[v] = terrain[v] == WorldMap.Terrain.SAND && riverDepthAt(x, z) <= 0f;
                    deck[v] = 0f;
                }
            }
        }
    }

    /** Rendered height of bridge decks over each vertex, 0 where none; null without bridges. */
    private float[] deck;

    /** Height a bridge's deck is at: the stored level, or for a site, the higher bank. */
    public float deckLevel(float[] bridge) {
        return bridge.length > 5 ? bridge[5] : deckHeight(bridge);
    }

    /** Height a bridge deck rests at: the higher of its two banks. */
    public float deckHeight(float[] site) {
        float a = elevationAt(site[0] + site[2] * site[4], site[1] + site[3] * site[4]);
        float b = elevationAt(site[0] - site[2] * site[4], site[1] - site[3] * site[4]);
        return Math.max(a, b) + 0.15f;
    }

    /** Ruins, stones and shrines; null in old saves and before the region is laid out. */
    private Landmarks landmarks;
    private static final Landmarks NO_LANDMARKS = new Landmarks();

    public Landmarks landmarks() {
        return landmarks == null ? NO_LANDMARKS : landmarks;
    }

    void setLandmarks(Landmarks landmarks) {
        this.landmarks = landmarks;
    }

    /** The rivers' spring floods; set by the region, none in tests. */
    private transient Floods floods;

    public void setFloods(Floods floods) {
        this.floods = floods;
    }

    /**
     * Changes whenever the woods or the floods do: lets the pathfinder keep
     * its ground costs until the land under them has changed.
     */
    public long terrainStamp() {
        long w = woods == null ? 0 : woods.coverVersion();
        long f = floods == null ? 0 : floods.version();
        return w * 1000003L + f * 31L + (floods != null && floods.fordsDrowned() ? 1 : 0)
                + causeways().size() * 7919L;
    }

    /** How deep a flood lies here, 0 dry .. 1 well under water. */
    public float floodAt(float x, float z) {
        return floods == null ? 0f : floods.depthAt(x, z);
    }

    /**
     * For each cell of a grid of {@code size} squares over the map, how high
     * a river must rise to reach it: the height above the nearest river's
     * surface in elevation units, plus a little for the distance. Cells far
     * from any river, or out at sea, get infinity.
     */
    float[] floodPlain(int size) {
        float[] out = new float[size * size];
        java.util.Arrays.fill(out, Float.MAX_VALUE);
        if (riverDepth == null || rivers == null || rivers.isEmpty()) {
            return out;
        }
        int n = VERTS * VERTS;
        int[] dist = new int[n];
        float[] level = new float[n];
        java.util.Arrays.fill(dist, Integer.MAX_VALUE);
        java.util.ArrayDeque<Integer> queue = new java.util.ArrayDeque<>();
        for (int i = 0; i < n; i++) {
            if (riverDepth[i] > RIVER_WATER && height[i] >= waterLine) {
                dist[i] = 0;
                // The water's own level where it is known; the bed shape
                // under it does not change how high a flood must rise.
                level[i] = riverSurface != null && riverSurface[i] > NO_WATER
                        ? (riverSurface[i] - waterLine) * RELIEF - 0.2f
                        : (height[i] - waterLine) * RELIEF + riverDepth[i];
                queue.add(i);
            }
        }
        final int reach = 36;
        while (!queue.isEmpty()) {
            int i = queue.poll();
            if (dist[i] >= reach) {
                continue;
            }
            int x = i % VERTS, z = i / VERTS;
            for (int k = 0; k < 4; k++) {
                int nx = x + (k == 0 ? 1 : k == 1 ? -1 : 0), nz = z + (k == 2 ? 1 : k == 3 ? -1 : 0);
                if (nx < 0 || nz < 0 || nx >= VERTS || nz >= VERTS) {
                    continue;
                }
                int j = nz * VERTS + nx;
                if (dist[j] > dist[i] + 1) {
                    dist[j] = dist[i] + 1;
                    level[j] = level[i];
                    queue.add(j);
                }
            }
        }
        float cell = (VERTS - 1) / (float) size;
        for (int cz = 0; cz < size; cz++) {
            for (int cx = 0; cx < size; cx++) {
                int vx = Math.min(VERTS - 1, Math.round((cx + 0.5f) * cell));
                int vz = Math.min(VERTS - 1, Math.round((cz + 0.5f) * cell));
                int i = vz * VERTS + vx;
                if (dist[i] == 0 || dist[i] > reach || height[i] < waterLine) {
                    continue;
                }
                float above = (height[i] - waterLine) * RELIEF - level[i];
                out[cz * size + cx] = Math.max(0f, above) + dist[i] / 90f;
            }
        }
        return out;
    }

    /** The woods, for cover: set by whoever owns the vegetation; none in tests. */
    private transient Vegetation woods;

    public void setWoods(Vegetation woods) {
        this.woods = woods;
    }

    /** How close the woods are here, 0 open .. 1 dense forest. */
    public float coverAt(float x, float z) {
        return woods == null ? 0f : woods.coverAt(x, z);
    }

    /** Heather moor on each vertex, 0..1; null in old saves. */
    private float[] moor;
    /** Boulders lying about the uplands: {x, z, variant, size}. Laid out on first use. */
    private java.util.List<float[]> boulders;

    /** How much heather moor there is at a point, 0..1. */
    public float moorAt(float x, float z) {
        if (moor == null) {
            return 0f;
        }
        // Bilinear between the vertices: read the nearest one and the heath
        // is painted in one-unit squares, a staircase along every edge.
        int max = VERTS - 1;
        float cx = Math.max(0f, Math.min(max, x)), cz = Math.max(0f, Math.min(max, z));
        int x0 = (int) cx, z0 = (int) cz;
        int x1 = Math.min(max, x0 + 1), z1 = Math.min(max, z0 + 1);
        float fx = cx - x0, fz = cz - z0;
        float top = moor[z0 * VERTS + x0] + (moor[z0 * VERTS + x1] - moor[z0 * VERTS + x0]) * fx;
        float bot = moor[z1 * VERTS + x0] + (moor[z1 * VERTS + x1] - moor[z1 * VERTS + x0]) * fx;
        return top + (bot - top) * fz;
    }

    /** Share of the dry land that is heather moor, 0..1. */
    public float moorShare() {
        if (moor == null) {
            return 0f;
        }
        int land = 0, heath = 0;
        for (int i = 0; i < moor.length; i += 3) {
            if (height[i] >= waterLine) {
                land++;
                heath += moor[i] > 0.4f ? 1 : 0;
            }
        }
        return land == 0 ? 0f : heath / (float) land;
    }

    public java.util.List<float[]> boulders() {
        if (boulders == null) {
            boulders = moor == null ? new java.util.ArrayList<>()
                    : Moors.boulders(this, moor, VERTS, region * 0x9E3779B97F4A7C15L + 17L);
        }
        return boulders;
    }

    /** Causeways laid by villagers over the bog: each {x0, z0, x1, z1, ...}. */
    private List<float[]> causeways;

    public List<float[]> causeways() {
        return causeways == null ? java.util.Collections.emptyList() : causeways;
    }

    /**
     * Lays a causeway along a line of points: the bog under it and just
     * beside it becomes firm ground. The logs on top are drawn by the
     * renderer from {@link #causeways()}.
     */
    public void buildCauseway(float[] line) {
        if (causeways == null) {
            causeways = new java.util.ArrayList<>();
        }
        causeways.add(line);
        if (marsh == null) {
            return;
        }
        float minX = Float.MAX_VALUE, minZ = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxZ = -Float.MAX_VALUE;
        for (int k = 0; k < line.length; k += 2) {
            minX = Math.min(minX, line[k]);
            maxX = Math.max(maxX, line[k]);
            minZ = Math.min(minZ, line[k + 1]);
            maxZ = Math.max(maxZ, line[k + 1]);
        }
        int x0 = Math.max(0, (int) minX - 3), x1 = Math.min(VERTS - 1, (int) maxX + 3);
        int z0 = Math.max(0, (int) minZ - 3), z1 = Math.min(VERTS - 1, (int) maxZ + 3);
        for (int z = z0; z <= z1; z++) {
            for (int x = x0; x <= x1; x++) {
                float d = distanceToLine(line, x, z);
                if (d < 2.6f) {
                    // Dry along the fill, and wet again a step or two off it.
                    float keep = Math.max(0f, Math.min(1f, (d - 1.4f) / 1.2f));
                    marsh[z * VERTS + x] *= keep;
                }
            }
        }
    }

    /** Whether a point is on a causeway, within {@code reach} of its line. */
    public boolean onCauseway(float x, float z, float reach) {
        if (causeways == null) {
            return false;
        }
        for (float[] line : causeways) {
            if (distanceToLine(line, x, z) < reach) {
                return true;
            }
        }
        return false;
    }

    /** Shortest distance from a point to a polyline {x0, z0, x1, z1, ...}. */
    public static float distanceToLine(float[] line, float px, float pz) {
        float best = Float.MAX_VALUE;
        for (int k = 2; k + 1 < line.length; k += 2) {
            float ax = line[k - 2], az = line[k - 1], bx = line[k], bz = line[k + 1];
            float dx = bx - ax, dz = bz - az;
            float len2 = dx * dx + dz * dz;
            float t = len2 <= 0f ? 0f : Math.max(0f, Math.min(1f, ((px - ax) * dx + (pz - az) * dz) / len2));
            float ex = ax + dx * t - px, ez = az + dz * t - pz;
            best = Math.min(best, ex * ex + ez * ez);
        }
        return (float) Math.sqrt(best);
    }

    /** How boggy each vertex is, 0 firm ground .. 1 open bog; null in old saves. */
    private float[] marsh;

    /** How boggy the ground is at a point, 0..1. */
    public float marshAt(float x, float z) {
        if (marsh == null) {
            return 0f;
        }
        int max = VERTS - 1;
        float cx = Math.max(0f, Math.min(max, x)), cz = Math.max(0f, Math.min(max, z));
        int x0 = (int) cx, z0 = (int) cz;
        int x1 = Math.min(max, x0 + 1), z1 = Math.min(max, z0 + 1);
        float fx = cx - x0, fz = cz - z0;
        float top = marsh[z0 * VERTS + x0] + (marsh[z0 * VERTS + x1] - marsh[z0 * VERTS + x0]) * fx;
        float bot = marsh[z1 * VERTS + x0] + (marsh[z1 * VERTS + x1] - marsh[z1 * VERTS + x0]) * fx;
        return top + (bot - top) * fz;
    }

    /** Share of the dry land that is bog, 0..1: for the region's description. */
    public float marshShare() {
        if (marsh == null) {
            return 0f;
        }
        // Asked daily; changes only when a causeway dries a strip of it.
        if (marshShareCache >= 0f && marshShareStamp == causeways().size()) {
            return marshShareCache;
        }
        marshShareStamp = causeways().size();
        marshShareCache = countMarshShare();
        return marshShareCache;
    }

    private transient float marshShareCache = -1f;
    private transient int marshShareStamp = -1;

    private float countMarshShare() {
        int land = 0;
        float bog = 0f;
        for (int i = 0; i < marsh.length; i += 3) {
            if (height[i] >= waterLine) {
                land++;
                bog += marsh[i] > 0.4f ? 1f : 0f;
            }
        }
        return land == 0 ? 0f : bog / land;
    }

    /**
     * How freely someone walks here: bog drags at every step. 1 on firm
     * ground, down to about half in the deepest mire.
     */
    public float going(float x, float z) {
        // Undergrowth and roots: thick wood slows a walker by a fifth.
        float wood = 1f - 0.2f * coverAt(x, z);
        // Wading through flood water is slower than anything.
        wood *= 1f - 0.55f * floodAt(x, z);
        return marsh == null ? wood : wood * (1f - 0.5f * marshAt(x, z));
    }

    /** On the deck of a bridge, not in the water or on a ford. */
    public boolean onBridge(float x, float z) {
        if (deck == null) {
            return false;
        }
        int ix = Math.max(0, Math.min(VERTS - 1, Math.round(x)));
        int iz = Math.max(0, Math.min(VERTS - 1, Math.round(z)));
        return deck[iz * VERTS + ix] > 0f;
    }

    /** A ford with the river in spate over it: no way across here till it falls. */
    public boolean fordDrowned(float x, float z) {
        return floods != null && floods.fordsDrowned() && isCrossing(x, z) && !onBridge(x, z);
    }

    /** Depth of river water over each vertex, in elevation units; null in old saves. */
    private float[] riverDepth;
    /** River water deeper than this is water to walk round, not ground. */
    private static final float RIVER_WATER = 0.3f;

    /** River water depth here, bilinear; 0 off any river. */
    /** Whether a river runs across the straight line between two points. */
    public boolean riverBetween(float x0, float z0, float x1, float z1) {
        if (riverDepth == null) {
            return false;
        }
        float len = (float) Math.hypot(x1 - x0, z1 - z0);
        int steps = Math.max(1, (int) (len / 1.5f));
        for (int k = 1; k < steps; k++) {
            float t = k / (float) steps;
            if (riverDepthAt(x0 + (x1 - x0) * t, z0 + (z1 - z0) * t) > 0.3f) {
                return true;
            }
        }
        return false;
    }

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

    /** No water anywhere near: the level a dry vertex gets. */
    private static final float NO_WATER = -1e6f;
    /**
     * The level of the river or lake water over each vertex, in elevation
     * units, carried a couple of vertices out past the channel so it can be
     * interpolated across the bank; {@link #NO_WATER} elsewhere. Rebuilt on
     * load.
     */
    private transient float[] waterLevel;
    /** The rivers' water level over and beside each channel, in raw height; null in old saves. */
    private float[] riverSurface;

    /**
     * The level the river or lake water stands at over a point, or a very
     * low number away from all inland water. Where the ground lies below it
     * there is water: the shore is where the two meet, a smooth line across
     * the bank rather than the outline of the vertices inside the channel.
     */
    public float waterLevelAt(float x, float z) {
        if (riverDepth == null) {
            return NO_WATER;
        }
        float[] lv = waterLevel;
        if (lv == null) {
            lv = buildWaterLevel();
            waterLevel = lv;
        }
        int max = VERTS - 1;
        float cx = Math.max(0f, Math.min(max, x)), cz = Math.max(0f, Math.min(max, z));
        int x0 = (int) cx, z0 = (int) cz;
        int x1 = Math.min(max, x0 + 1), z1 = Math.min(max, z0 + 1);
        float a = lv[z0 * VERTS + x0], b = lv[z0 * VERTS + x1], c = lv[z1 * VERTS + x0], d = lv[z1 * VERTS + x1];
        if (a <= NO_WATER || b <= NO_WATER || c <= NO_WATER || d <= NO_WATER) {
            // At the outer edge of the carried level: the bank is well above
            // the water here anyway, so the highest neighbour will do.
            return Math.max(Math.max(a, b), Math.max(c, d));
        }
        float fx = cx - x0, fz = cz - z0;
        float top = a + (b - a) * fx, bot = c + (d - c) * fx;
        return top + (bot - top) * fz;
    }

    private float[] buildWaterLevel() {
        int n = VERTS * VERTS;
        float[] lv = new float[n];
        java.util.Arrays.fill(lv, NO_WATER);
        for (int i = 0; i < n; i++) {
            if (riverSurface != null && riverSurface[i] > NO_WATER && riverSurface[i] >= waterLine) {
                // A river: the level its course was cut at.
                lv[i] = (riverSurface[i] - waterLine) * RELIEF + 0.02f;
            }
            if (riverDepth[i] > 0.05f && height[i] >= waterLine) {
                // A lake, or a river in an old save: the bed plus the water over it.
                lv[i] = Math.max(lv[i], (height[i] - waterLine) * RELIEF + riverDepth[i]
                        + (riverSurface == null ? 0.2f : 0f));
            }
        }
        // Carry the level two vertices out over the banks, so it can be
        // interpolated to where the ground rises out of the water.
        for (int pass = 0; pass < 2; pass++) {
            float[] out = lv.clone();
            for (int z = 1; z < VERTS - 1; z++) {
                for (int x = 1; x < VERTS - 1; x++) {
                    int i = z * VERTS + x;
                    if (lv[i] > NO_WATER) {
                        continue;
                    }
                    float best = NO_WATER;
                    for (int dz = -1; dz <= 1; dz++) {
                        for (int dx = -1; dx <= 1; dx++) {
                            best = Math.max(best, lv[i + dz * VERTS + dx]);
                        }
                    }
                    out[i] = best;
                }
            }
            lv = out;
        }
        return lv;
    }

    /**
     * The direction the river flows over each vertex near a course, as
     * {dx, dz} pairs of unit length (zero where there is no river); for the
     * moving ripples of the water. Rebuilt on load.
     */
    private transient float[] flow;

    public float[] riverFlow() {
        if (flow != null) {
            return flow;
        }
        float[] out = new float[VERTS * VERTS * 2];
        float[] best = new float[VERTS * VERTS];
        java.util.Arrays.fill(best, Float.MAX_VALUE);
        if (rivers != null) {
            final float reach = 7f;
            for (Rivers.River r : rivers) {
                int m = r.xs.length;
                for (int i = 0; i < m; i++) {
                    int a = Math.max(0, i - 2), b = Math.min(m - 1, i + 2);
                    float tx = r.xs[b] - r.xs[a], tz = r.zs[b] - r.zs[a];
                    float tl = (float) Math.hypot(tx, tz);
                    if (tl < 1e-4f) {
                        continue;
                    }
                    tx /= tl;
                    tz /= tl;
                    int x0 = (int) Math.max(0, r.xs[i] - reach), x1 = (int) Math.min(VERTS - 1, r.xs[i] + reach);
                    int z0 = (int) Math.max(0, r.zs[i] - reach), z1 = (int) Math.min(VERTS - 1, r.zs[i] + reach);
                    for (int z = z0; z <= z1; z++) {
                        for (int x = x0; x <= x1; x++) {
                            float d = (float) Math.hypot(x - r.xs[i], z - r.zs[i]);
                            int v = z * VERTS + x;
                            if (d < reach && d < best[v]) {
                                best[v] = d;
                                out[v * 2] = tx;
                                out[v * 2 + 1] = tz;
                            }
                        }
                    }
                }
            }
        }
        flow = out;
        return out;
    }

    /** The point of a river's course nearest to (x, z) within {@code reach}, or null. */
    public float[] riverPointNear(float x, float z, float reach) {
        if (rivers == null) {
            return null;
        }
        float[] best = null;
        float bestD = reach * reach;
        for (Rivers.River r : rivers) {
            for (int i = 0; i < r.xs.length; i++) {
                float dx = r.xs[i] - x, dz = r.zs[i] - z;
                float d = dx * dx + dz * dz;
                if (d < bestD) {
                    bestD = d;
                    best = new float[]{r.xs[i], r.zs[i]};
                }
            }
        }
        return best;
    }

    /** Ground set aside where nothing wild takes root, as circles {x, z, radius}; laid out again on load. */
    private transient List<float[]> reserved;

    void reserve(float x, float z, float radius) {
        if (reserved == null) {
            reserved = new java.util.ArrayList<>();
        }
        reserved.add(new float[]{x, z, radius});
    }

    public boolean reservedAt(float x, float z) {
        if (reserved != null) {
            for (float[] c : reserved) {
                if ((c[0] - x) * (c[0] - x) + (c[1] - z) * (c[1] - z) < c[2] * c[2]) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Which way the river nearest to (x, z) runs there, as a unit vector; null with no river. */
    public float[] riverTangent(float x, float z) {
        if (rivers == null) {
            return null;
        }
        Rivers.River best = null;
        int at = 0;
        float bestD = Float.MAX_VALUE;
        for (Rivers.River r : rivers) {
            for (int i = 0; i < r.xs.length; i++) {
                float dx = r.xs[i] - x, dz = r.zs[i] - z;
                if (dx * dx + dz * dz < bestD) {
                    bestD = dx * dx + dz * dz;
                    best = r;
                    at = i;
                }
            }
        }
        if (best == null) {
            return null;
        }
        int a = Math.max(0, at - 3), b = Math.min(best.xs.length - 1, at + 3);
        float dx = best.xs[b] - best.xs[a], dz = best.zs[b] - best.zs[a];
        float len = (float) Math.hypot(dx, dz);
        return len < 1e-3f ? null : new float[]{dx / len, dz / len};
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

    /** The rivers from spring to mouth, each {xs, zs}; not to be written to. */
    public List<float[][]> courses() {
        List<float[][]> out = new java.util.ArrayList<>();
        if (rivers != null) {
            for (Rivers.River r : rivers) {
                out.add(new float[][]{r.xs, r.zs});
            }
        }
        return out;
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
        if (deck != null && deck[i] > 0f) {
            return false;
        }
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

    /** The ground itself between vertices, bilinearly: no bridge deck over it. */
    public float groundAt(float x, float z) {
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

        float ground = groundAt(x, z);
        if (deck != null) {
            float d = deck[Math.round(cz) * VERTS + Math.round(cx)];
            if (d > ground) {
                return d;
            }
        }
        return ground;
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
                // Heather and moor grass: thin soil, but sheep do well on it.
                return moor == null ? 0.25f : 0.25f + 0.5f * moor[y * VERTS + x];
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
