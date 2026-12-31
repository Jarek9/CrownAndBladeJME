package com.crownandblade.world;

import com.crownandblade.render.SpriteFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Living plant cover of a region: conifers, broadleaf trees and shrubs.
 *
 * Plants do not tick. Each one stores the day it sprouted, and its size is a
 * function of the current day, so growth costs nothing until something asks how
 * big a plant is. Only birth and death need visiting, and that happens once per
 * game day rather than once per simulation tick - at speed 40 the difference is
 * between five passes a second and four hundred.
 *
 * Density is capped per bucket rather than globally so a forest cannot collapse
 * into one solid mass while the rest of the region stays bare, and the total is
 * capped as well because everything here ends up as triangles.
 */
public final class Vegetation implements java.io.Serializable {
    private static final long serialVersionUID = 1L;


    public enum Species {
        CONIFER, BROADLEAF, SHRUB, REED;

        /** A tree: timber to fell, a trunk that falls when it dies. */
        public boolean woody() {
            return this == CONIFER || this == BROADLEAF;
        }
    }

    public static final class Plant implements java.io.Serializable {
        private static final long serialVersionUID = 1L;


        public float x, z;
        public Species species;
        public float birthDay;
        public float lifespan;
        public float vigour;
        public byte variant;
        public boolean claimed;
        /** 0 living, 1 withering, 2 a dead snag; updated once a day. */
        public byte stage;
    }

    /**
     * Distinct individual forms a plant can take; the renderer draws one per
     * value.
     */
    public static final int VARIANTS = 4;

    /**
     * Hard ceiling on plant count - the mesh has to draw all of them.
     */
    private static final int MAX_PLANTS = 4200;

    /**
     * Buckets across the map for the local density limit.
     */
    private static final int BUCKETS = 64;
    private static final int MAX_PER_BUCKET = 4;

    private static final int SEED_ATTEMPTS = 60000;

    private final BattleMap map;
    private final Random rng;
    private final long noiseSeed;
    private final List<Plant> plants = new ArrayList<>();
    private final short[] density = new short[BUCKETS * BUCKETS];

    /**
     * Chunks per side; the plant mesh is split so one birth is cheap.
     */
    public static final int CHUNKS = 8;

    private final boolean[] dirty = new boolean[CHUNKS * CHUNKS];
    private int revision;
    private double lastPassDay = -1;

    private final VillageMask mask;

    public Vegetation(BattleMap map, VillageMask mask, long seed) {
        this.map = map;
        this.mask = mask;
        this.rng = new Random(seed);
        this.noiseSeed = seed + 4801L;
        seedInitial();
    }

    public List<Plant> plants() {
        return plants;
    }

    public int count() {
        return plants.size();
    }

    /**
     * Bumped whenever the plant set changes, so the mesh knows to rebuild.
     */
    public int revision() {
        return revision;
    }

    private List<float[]> fallen = new ArrayList<>();

    /** Trees that came down since the last call, felled or of old age; for drawing only. */
    private transient List<Plant> toppled;

    public List<Plant> drainToppled() {
        if (toppled == null || toppled.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<Plant> out = toppled;
        toppled = null;
        return out;
    }

    private void topple(Plant p) {
        if (toppled == null) {
            toppled = new ArrayList<>();
        }
        // Nobody may be drawing: a village alone fells thousands in its time.
        if (toppled.size() < 64) {
            toppled.add(p);
        }
    }

    /** Where dead trees have fallen since the last call. */
    public List<float[]> drainFallen() {
        if (fallen == null) {
            fallen = new ArrayList<>();
        }
        if (fallen.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<float[]> out = new ArrayList<>(fallen);
        fallen.clear();
        return out;
    }

    /** Share of its life at the end in which a tree withers. */
    public static final float WITHER_SHARE = 0.12f;
    /** Days a dead tree stands as a bare snag before it falls and rots away. */
    public static final float SNAG_DAYS = 45f;

    /**
     * Growth curve, 0 at sprouting to 1 at maturity. A tree does not shrink
     * as it ages: it withers, stands dead a while, and then it is gone.
     */
    public float scaleOf(Plant p, double day) {
        float age = (float) (day - p.birthDay);
        if (age <= 0f) {
            return 0.02f;
        }
        float maturity = p.lifespan * 0.35f;
        float grown = age < maturity ? age / maturity : 1f;
        return Math.max(0.02f, grown) * p.vigour;
    }

    private static byte stageAt(Plant p, double day) {
        float age = (float) (day - p.birthDay);
        if (age >= p.lifespan) {
            return 2;
        }
        return age >= p.lifespan * (1f - WITHER_SHARE) ? (byte) 1 : (byte) 0;
    }

    // ----------------------------------------------------------- simulation
    /**
     * Runs birth and death at most once per game day.
     */
    public void simulate(double day) {
        if (lastPassDay >= 0 && day - lastPassDay < 1.0) {
            return;
        }
        cover = null;
        boolean first = lastPassDay < 0;
        lastPassDay = day;
        if (first) {
            return;
        }

        for (int i = plants.size() - 1; i >= 0; i--) {
            Plant p = plants.get(i);
            byte stage = stageAt(p, day);
            if (stage != p.stage) {
                p.stage = stage;
                dirty[chunkOf(p.x, p.z)] = true;
            }
            if (day - p.birthDay >= p.lifespan + SNAG_DAYS) {
                if (p.species.woody()) {
                    // The snag comes down; its stump stays a while longer.
                    if (fallen == null) {
                        fallen = new ArrayList<>();
                    }
                    fallen.add(new float[]{p.x, p.z});
                    topple(p);
                }
                bucketAdd(p.x, p.z, -1);
                dirty[chunkOf(p.x, p.z)] = true;
                plants.set(i, plants.get(plants.size() - 1));
                plants.remove(plants.size() - 1);
                revision++;
            }
        }

        if (plants.size() >= MAX_PLANTS) {
            return;
        }
        // A sample of the population tries to spread each day; visiting every
        // plant would make the cost of a day depend on how green the map is.
        // A little more often than before: a withering tree no longer seeds
        // and a standing snag holds its spot, so the living must make up for it.
        int tries = Math.max(24, plants.size() / 22);
        for (int i = 0; i < tries && plants.size() < MAX_PLANTS; i++) {
            Plant parent = plants.get(rng.nextInt(plants.size()));
            // Mature and still green: a withering or dead tree sets no seed.
            if (day - parent.birthDay < parent.lifespan * 0.35f || parent.stage != 0) {
                continue;
            }
            float reach = parent.species.woody() ? 22f : 9f;
            float nx = parent.x + (rng.nextFloat() - 0.5f) * 2f * reach;
            float nz = parent.z + (rng.nextFloat() - 0.5f) * 2f * reach;
            tryPlant(parent.species, nx, nz, (float) day);
        }
    }

    // ------------------------------------------------------------- placement
    private void seedInitial() {
        int max = BattleMap.VERTS - 2;
        for (int i = 0; i < SEED_ATTEMPTS && plants.size() < MAX_PLANTS; i++) {
            float x = rng.nextFloat() * max;
            float z = rng.nextFloat() * max;
            Species species = pickSpecies(x, z);
            if (species == null) {
                continue;
            }
            // Ages are spread backwards so the starting forest is mixed rather
            // than a plantation where every tree matures on the same day.
            float lifespan = lifespanOf(species);
            // A few start out already old - withering or dead - so the
            // first forest has its snags like any real one.
            float birth = -rng.nextFloat() * (lifespan * 0.95f + SNAG_DAYS * 0.3f);
            addPlant(species, x, z, birth, lifespan);
            if (!plants.isEmpty()) {
                Plant last = plants.get(plants.size() - 1);
                last.stage = stageAt(last, 0.0);
            }
        }
    }

    private void tryPlant(Species species, float x, float z, float day) {
        if (suitability(species, x, z) < rng.nextFloat()) {
            return;
        }
        addPlant(species, x, z, day, lifespanOf(species));
    }

    private void addPlant(Species species, float x, float z, float birthDay, float lifespan) {
        int max = BattleMap.VERTS - 2;
        if (x < 0f || z < 0f || x > max || z > max) {
            return;
        }
        if (bucketCount(x, z) >= MAX_PER_BUCKET) {
            return;
        }
        Plant p = new Plant();
        p.species = species;
        p.x = x;
        p.z = z;
        p.birthDay = birthDay;
        p.lifespan = lifespan;
        p.vigour = 0.75f + rng.nextFloat() * 0.5f;
        p.variant = (byte) rng.nextInt(VARIANTS);
        plants.add(p);
        bucketAdd(x, z, 1);
        dirty[chunkOf(x, z)] = true;
        revision++;
    }

    private Species pickSpecies(float x, float z) {
        float roll = rng.nextFloat();
        for (Species s : Species.values()) {
            float chance = suitability(s, x, z);
            if (roll < chance) {
                return s;
            }
            roll -= chance;
        }
        return null;
    }

    /**
     * How readily a species takes at a spot: altitude band, slope and local
     * moisture. Conifers climb higher and hold steeper ground, broadleaf wants
     * low damp land, shrubs fill what is left.
     */
    private float suitability(Species species, float x, float z) {
        int ix = Math.round(x);
        int iz = Math.round(z);
        int max = BattleMap.VERTS - 1;
        if (ix < 0 || iz < 0 || ix > max || iz > max || map.isWater(ix, iz)) {
            return 0f;
        }

        float altitude = map.height(ix, iz) - map.waterLine();
        float slope = slopeAt(ix, iz);
        float u = x / BattleMap.span();
        float v = z / BattleMap.span();
        // The same field the terrain was classified from, so woodland terrain
        // and actual trees agree instead of being two unrelated patterns.
        float moisture = map.moisture(ix, iz);

        // Woodland mask: without it trees spread evenly and the region ends up
        // wall to wall forest. Below the threshold is open ground - meadows and
        // clearings - where only shrubs take hold.
        float woodland = WorldMap.detail(u, v, noiseSeed + 313L, 3, 9f, 0.5f);
        float canopy = Math.max(0f, (woodland - 0.46f) / 0.30f);
        canopy = Math.min(1f, canopy);

        // Nothing grows on a square, a yard, a field or a road. This applies
        // to shrubs as well - a bush in the middle of the market is the same
        // mistake as a pine in it.
        float free = 1f - mask.cleared(x, z);
        // Nor on the roads between the villages, nor right at their edge.
        float road = Math.max(map.tracks().roadAt(x, z),
                Math.max(map.tracks().roadAt(x + 1.5f, z), map.tracks().roadAt(x - 1.5f, z)));
        road = Math.max(road, Math.max(map.tracks().roadAt(x, z + 1.5f), map.tracks().roadAt(x, z - 1.5f)));
        if (road > 0.1f || map.landmarks().occupied(x, z, 2f) || map.reservedAt(x, z)) {
            free = 0f;
        }
        if (free <= 0.02f) {
            return 0f;
        }
        canopy *= free;
        // The woods stand back from a village: its level ground is grazed and
        // cut over, a tree here and there, and no crown hides a roof.
        canopy *= 0.12f + 0.88f * Shelves.open(map.shelves(), x, z);
        // A fen carries reeds and sedge; trees drown in it and bushes thin out.
        float bog = map.marshAt(x, z);
        if (species == Species.REED) {
            return bog < 0.2f ? 0f : Math.min(1f, (bog - 0.2f) * 1.6f) * free * 0.55f;
        }
        canopy *= Math.max(0f, 1f - bog * 2.2f);
        // Heather moor: wind-bent and thin-soiled, a few pines at most, but
        // gorse and broom in plenty.
        float heath = map.moorAt(x, z);
        canopy *= 1f - heath * 0.85f;
        if (heath > 0.05f && nearBoulder(x, z)) {
            return 0f;
        }
        free *= Math.max(0f, 1f - bog * 1.4f);

        switch (species) {
            case CONIFER:
                return band(altitude, 0.10f, 0.34f) * (1f - moisture * 0.4f)
                        * Math.max(0.25f, 1f - slope * 0.5f) * canopy * 0.75f;
            case BROADLEAF:
                return band(altitude, 0.005f, 0.20f) * (0.35f + moisture * 0.75f)
                        * Math.max(0.15f, 1f - slope) * canopy * 0.80f;
            case SHRUB:
            default:
                return band(altitude, 0.002f, 0.36f) * Math.max(0.3f, 1f - slope * 0.6f)
                        * (1f - canopy * 0.55f) * free * 0.22f * (1f + heath * 1.2f);
        }
    }

    private boolean nearBoulder(float x, float z) {
        for (float[] b : map.boulders()) {
            if (Math.abs(b[0] - x) < 1.6f * b[3] && Math.abs(b[1] - z) < 1.6f * b[3]) {
                return true;
            }
        }
        return false;
    }

    /**
     * 1 in the middle of the band, fading to 0 at its edges.
     */
    private static float band(float value, float low, float high) {
        if (value <= low || value >= high) {
            return 0f;
        }
        float t = (value - low) / (high - low);
        return (float) Math.sin(t * Math.PI);
    }

    private float slopeAt(int x, int z) {
        int max = BattleMap.VERTS - 1;
        float dx = map.elevation(Math.min(max, x + 1), z) - map.elevation(Math.max(0, x - 1), z);
        float dz = map.elevation(x, Math.min(max, z + 1)) - map.elevation(x, Math.max(0, z - 1));
        return Math.min(1f, (float) Math.sqrt(dx * dx + dz * dz) / 12f);
    }

    private float lifespanOf(Species species) {
        switch (species) {
            case CONIFER:
                return 420f + rng.nextFloat() * 480f;
            case BROADLEAF:
                return 320f + rng.nextFloat() * 380f;
            case REED:
                return 140f + rng.nextFloat() * 120f;
            case SHRUB:
            default:
                return 90f + rng.nextFloat() * 120f;
        }
    }

    // --------------------------------------------------------------- density
    // ---------------------------------------------------------------- cover

    /** Canopy over each bucket, 0 open .. 1 close woodland; rebuilt daily. */
    private transient float[] cover;

    /**
     * How close the woods are at a point, 0 open ground .. 1 dense forest:
     * living trees in the bucket and round it. Shrubs and reeds give none.
     */
    /** Of the trees within {@code reach} of a point, how many are conifers, 0..1. */
    public float coniferShare(float x, float z, float reach) {
        int trees = 0, conifers = 0;
        for (Plant p : plants) {
            if (p.species.woody() && Math.abs(p.x - x) < reach && Math.abs(p.z - z) < reach) {
                trees++;
                if (p.species == Species.CONIFER) {
                    conifers++;
                }
            }
        }
        return trees == 0 ? 0f : conifers / (float) trees;
    }

    public float coverAt(float x, float z) {
        float[] c = cover;
        if (c == null) {
            c = buildCover();
            cover = c;
        }
        float fx = x / BattleMap.span() * BUCKETS - 0.5f, fz = z / BattleMap.span() * BUCKETS - 0.5f;
        int x0 = Math.max(0, Math.min(BUCKETS - 2, (int) Math.floor(fx)));
        int z0 = Math.max(0, Math.min(BUCKETS - 2, (int) Math.floor(fz)));
        float tx = Math.max(0f, Math.min(1f, fx - x0)), tz = Math.max(0f, Math.min(1f, fz - z0));
        float top = c[z0 * BUCKETS + x0] + (c[z0 * BUCKETS + x0 + 1] - c[z0 * BUCKETS + x0]) * tx;
        float bot = c[(z0 + 1) * BUCKETS + x0] + (c[(z0 + 1) * BUCKETS + x0 + 1] - c[(z0 + 1) * BUCKETS + x0]) * tx;
        return top + (bot - top) * tz;
    }

    /** Bumped each time the canopy is worked out afresh. */
    private transient int coverVersion;

    public int coverVersion() {
        return coverVersion;
    }

    private float[] buildCover() {
        coverVersion++;
        float[] raw = new float[BUCKETS * BUCKETS];
        for (Plant p : plants) {
            if (p.species.woody() && p.stage < 2) {
                raw[bucketIndex(p.x, p.z)] += p.stage == 0 ? 1f : 0.5f;
            }
        }
        float[] out = new float[raw.length];
        for (int z = 0; z < BUCKETS; z++) {
            for (int x = 0; x < BUCKETS; x++) {
                float sum = 0f, w = 0f;
                for (int dz = -1; dz <= 1; dz++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        int nx = x + dx, nz = z + dz;
                        if (nx < 0 || nz < 0 || nx >= BUCKETS || nz >= BUCKETS) {
                            continue;
                        }
                        float k = dx == 0 && dz == 0 ? 2f : 1f;
                        sum += raw[nz * BUCKETS + nx] * k;
                        w += k;
                    }
                }
                // Three living trees to a bucket is close wood.
                out[z * BUCKETS + x] = Math.min(1f, sum / w / 3f);
            }
        }
        return out;
    }

    private int bucketIndex(float x, float z) {
        int bx = (int) (x / BattleMap.span() * BUCKETS);
        int bz = (int) (z / BattleMap.span() * BUCKETS);
        bx = Math.max(0, Math.min(BUCKETS - 1, bx));
        bz = Math.max(0, Math.min(BUCKETS - 1, bz));
        return bz * BUCKETS + bx;
    }

    private int bucketCount(float x, float z) {
        return density[bucketIndex(x, z)];
    }

    private void bucketAdd(float x, float z, int delta) {
        int i = bucketIndex(x, z);
        density[i] = (short) Math.max(0, density[i] + delta);
    }

    public static int chunkOf(float x, float z) {
        int cx = (int) (x / BattleMap.span() * CHUNKS);
        int cz = (int) (z / BattleMap.span() * CHUNKS);
        cx = Math.max(0, Math.min(CHUNKS - 1, cx));
        cz = Math.max(0, Math.min(CHUNKS - 1, cz));
        return cz * CHUNKS + cx;
    }

    public boolean isDirty(int chunk) {
        return dirty[chunk];
    }

    public void clearDirty(int chunk) {
        dirty[chunk] = false;
    }

    public void markAllDirty() {
        java.util.Arrays.fill(dirty, true);
    }

    /**
     * Fells the nearest tree to a point, if one is close enough.
     *
     * @return position of the felled tree, or null when nothing was in reach
     */
    public float[] fellNear(float x, float z, float radius) {
        int best = -1;
        float bestDistance = radius * radius;
        for (int i = 0; i < plants.size(); i++) {
            Plant p = plants.get(i);
            if (!p.species.woody()) {
                continue;
            }
            float dx = p.x - x;
            float dz = p.z - z;
            float d = dx * dx + dz * dz;
            if (d < bestDistance) {
                bestDistance = d;
                best = i;
            }
        }
        if (best < 0) {
            return null;
        }
        Plant p = plants.get(best);
        float[] at = {p.x, p.z};
        bucketAdd(p.x, p.z, -1);
        dirty[chunkOf(p.x, p.z)] = true;
        plants.set(best, plants.get(plants.size() - 1));
        plants.remove(plants.size() - 1);
        revision++;
        return at;
    }

    /**
     * Nearest tree to a point, for a woodcutter choosing where to walk.
     */
    public float[] nearestTree(float x, float z, float radius) {
        float[] at = null;
        float bestDistance = radius * radius;
        for (Plant p : plants) {
            if (!p.species.woody()) {
                continue;
            }
            float dx = p.x - x;
            float dz = p.z - z;
            float d = dx * dx + dz * dz;
            if (d < bestDistance) {
                bestDistance = d;
                at = new float[]{p.x, p.z};
            }
        }
        return at;
    }

    /**
     * Claims the nearest unclaimed tree, so two woodcutters never walk to the
     * same trunk. Without this the first one fells it and the rest arrive at a
     * stump, chop air, and carry home timber that was never cut.
     */
    public float[] claimTreeNear(float x, float z, float radius) {
        Plant best = null;
        float bestDistance = radius * radius;
        for (Plant p : plants) {
            if (!p.species.woody() || p.claimed) {
                continue;
            }
            float dx = p.x - x;
            float dz = p.z - z;
            float d = dx * dx + dz * dz;
            // Woodcutters take the dead and dying first: seasoned wood,
            // and the living forest left to grow.
            if (p.stage != 0) {
                d *= 0.35f;
            }
            if (d < bestDistance) {
                bestDistance = d;
                best = p;
            }
        }
        if (best == null) {
            return null;
        }
        best.claimed = true;
        return new float[]{best.x, best.z};
    }

    /**
     * Releases a claim without felling - the worker gave up or died.
     */
    public void release(float x, float z) {
        for (Plant p : plants) {
            if (p.claimed && Math.abs(p.x - x) < 0.01f && Math.abs(p.z - z) < 0.01f) {
                p.claimed = false;
                return;
            }
        }
    }

    /**
     * Fells exactly the claimed tree at this spot; false when it is gone.
     */
    public boolean fellAt(float x, float z) {
        for (int i = 0; i < plants.size(); i++) {
            Plant p = plants.get(i);
            if (Math.abs(p.x - x) > 0.01f || Math.abs(p.z - z) > 0.01f) {
                continue;
            }
            topple(p);
            bucketAdd(p.x, p.z, -1);
            dirty[chunkOf(p.x, p.z)] = true;
            plants.set(i, plants.get(plants.size() - 1));
            plants.remove(plants.size() - 1);
            revision++;
            return true;
        }
        return false;
    }

    /**
     * Fire has been through: the plant stands dead from today, a blackened
     * snag that falls in its time like any other.
     */
    public void scorch(Plant p, double day) {
        p.lifespan = Math.max(0.01f, (float) (day - p.birthDay) - 0.01f);
        p.stage = 2;
        p.claimed = false;
        dirty[chunkOf(p.x, p.z)] = true;
        revision++;
    }

    /** Removes every plant within a radius, for a building plot. */
    public void clearAround(float x, float z, float radius) {
        for (int i = plants.size() - 1; i >= 0; i--) {
            Plant p = plants.get(i);
            float dx = p.x - x, dz = p.z - z;
            if (dx * dx + dz * dz > radius * radius || p.claimed) {
                continue;
            }
            bucketAdd(p.x, p.z, -1);
            dirty[chunkOf(p.x, p.z)] = true;
            plants.set(i, plants.get(plants.size() - 1));
            plants.remove(plants.size() - 1);
            revision++;
        }
    }
}
