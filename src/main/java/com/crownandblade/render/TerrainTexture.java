package com.crownandblade.render;

import com.crownandblade.render.bake.View;
import com.crownandblade.world.BattleMap;
import com.crownandblade.world.VillageMask;
import com.crownandblade.world.WorldMap;
import java.util.stream.IntStream;

/**
 * Paints the ground of a region into one large texture.
 *
 * Vertex colours on a one-unit grid gave every slope the same flat tint and
 * every border between grass and sand a staircase. Here each texel - four to a
 * world unit, or eight - is coloured from the terrain under a slightly jittered sample
 * point, so borders meander; then given texture of its own: patchy grass with
 * flecks of flowers, leaf litter under woods, rippled sand, banded rock on
 * steep ground, cobbles in the square, ruts in the tracks, furrows in fields;
 * then lit per texel from the same sun the sprites are baked under, so hills
 * and figures agree about where the light comes from.
 *
 * Alpha carries water: 1 on land, falling toward 0 with depth. The terrain
 * shader animates the surface wherever alpha is below one.
 */
public final class TerrainTexture {

    /** Texels per world unit: eight where there is memory for it, four on a small machine. */
    public static final int DENSITY = Runtime.getRuntime().maxMemory() >= 1800L << 20 ? 8 : 4;

    private TerrainTexture() {
    }

    /** Cached: values() hands back a fresh copy every call, and this runs per texel. */
    private static final WorldMap.Terrain[] TERRAINS = WorldMap.Terrain.values();

    public static byte[] paint(BattleMap map, VillageMask mask, int size) {
        Painter p = new Painter(map, mask, size);
        p.paint(size);
        return p.result();
    }

    /**
     * The painting done a band of rows at a time, so a loading screen can
     * show it advancing: the slow noises and the hill shadows are worked out
     * when it is made, the texels as the bands are asked for.
     */
    public static final class Painter {
        private final BattleMap map;
        private final VillageMask mask;
        private final int size;
        private final byte[] out;
        /** What the ground is made of, two texels to a unit: turf, trodden or tilled earth, sand, rock; the rest is litter. */
        private final byte[] kinds;
        /** What grows or lies on it beside that, in the same places: mud, rank grass, scree, clover. */
        private final byte[] wild;
        private final float span = BattleMap.span();
        private final float sunX = (float) View.SUN.x, sunY = (float) View.SUN.y, sunZ = (float) View.SUN.z;
        private final float waterLine;
        private final Low low;
        private final Shadows shadows;
        private int row;

        public Painter(BattleMap map, VillageMask mask, int size) {
            this.map = map;
            this.mask = mask;
            this.size = size;
            this.out = new byte[size * size * 4];
            this.kinds = new byte[(size / 2) * (size / 2) * 4];
            this.wild = new byte[kinds.length];
            this.waterLine = map.waterLine();
            this.low = new Low(map, span);
            this.shadows = shadowsOf(map);
        }

        /**
         * Paints up to the given number of further rows.
         *
         * @return true while rows remain
         */
        public boolean paint(int rows) {
            int end = Math.min(size, row + rows);
            IntStream.range(row, end).parallel().forEach(ty -> {
                float[] c = new float[3];
                float[] w = new float[TERRAINS.length];
                for (int tx = 0; tx < size; tx++) {
                    float x = (tx + 0.5f) / size * span;
                    float z = (ty + 0.5f) / size * span;
                    texel(map, mask, low, shadows, x, z, waterLine, sunX, sunY, sunZ, c, w, out, (ty * size + tx) * 4,
                            kinds, wild, (tx & ty & 1) == 1 ? ((ty >> 1) * (size / 2) + (tx >> 1)) * 4 : -1);
                }
            });
            row = end;
            return row < size;
        }

        /** Share of the rows painted, 0..1. */
        public float progress() {
            return row / (float) size;
        }

        public int size() {
            return size;
        }

        public byte[] result() {
            return out;
        }

        public byte[] kinds() {
            return kinds;
        }

        public byte[] wild() {
            return wild;
        }
    }

    /**
     * The broad, slow noises - meadow patches, the drift of the grass's hue,
     * dry spots - sampled once on a half-unit grid instead of for every one
     * of the sixteen texels in each square unit. They change over tens of
     * units, so reading them back bilinearly looks the same and saves most
     * of the noise work in painting a region.
     */
    private static final class Low {
        static final float STEP = 0.5f;
        final int n;
        final float[] patch, drift, dry;
        /** How far a border strays here, either way; how deep the place lies under its surroundings; how high they rise over it. */
        final float[] strayX, strayZ, cavity, over;

        Low(BattleMap map, float span) {
            n = (int) (span / STEP) + 2;
            patch = new float[n * n];
            drift = new float[n * n];
            dry = new float[n * n];
            strayX = new float[n * n];
            strayZ = new float[n * n];
            cavity = new float[n * n];
            over = new float[n * n];
            float[] cos = new float[6], sin = new float[6];
            for (int k = 0; k < 6; k++) {
                cos[k] = (float) Math.cos(k * Math.PI / 3 + 0.4);
                sin[k] = (float) Math.sin(k * Math.PI / 3 + 0.4);
            }
            IntStream.range(0, n).parallel().forEach(j -> {
                float z = j * STEP;
                for (int i = 0; i < n; i++) {
                    float x = i * STEP;
                    int k = j * n + i;
                    patch[k] = fbm(x * 0.045f, z * 0.045f, 3);
                    drift[k] = fbm(x * 0.018f + 40f, z * 0.018f - 11f, 3);
                    dry[k] = fbm(x * 0.03f + 91f, z * 0.03f, 2);
                    strayX[k] = (fbm(x * 0.21f, z * 0.21f, 2) - 0.5f) * 2.4f;
                    strayZ[k] = (fbm(x * 0.21f + 31.7f, z * 0.21f + 7.3f, 2) - 0.5f) * 2.4f;
                    float h = map.elevationAt(x, z), near = 0f, far = 0f, most = 0f;
                    for (int q = 0; q < 6; q++) {
                        near += map.elevationAt(x + cos[q] * 2.5f, z + sin[q] * 2.5f);
                        float there = map.elevationAt(x + cos[q] * 7f, z + sin[q] * 7f);
                        far += there;
                        most = Math.max(most, there - h);
                    }
                    cavity[k] = (near / 6f - h) * 0.6f + (far / 6f - h) * 0.25f;
                    over[k] = most;
                }
            });
        }

        float at(float[] g, float x, float z) {
            float fx = x / STEP, fz = z / STEP;
            int i = Math.max(0, Math.min(n - 2, (int) fx)), j = Math.max(0, Math.min(n - 2, (int) fz));
            float tx = Math.max(0f, Math.min(1f, fx - i)), tz = Math.max(0f, Math.min(1f, fz - j));
            int k = j * n + i;
            float a = g[k] + (g[k + 1] - g[k]) * tx;
            float b = g[k + n] + (g[k + n + 1] - g[k + n]) * tx;
            return a + (b - a) * tz;
        }
    }

    /**
     * Shadows the hills cast, worked out once per vertex and read back
     * bilinearly. From each point a ray climbs toward the sun over the
     * height field; where the ground rises above it the point is in shade.
     * How close the ray passed to the ground, against how far it had come,
     * gives a soft edge: a crag casts a crisp shadow at its foot that blurs
     * as it reaches out, as sunlight through air does.
     */
    private static final java.util.Map<BattleMap, Shadows> SHADOWS = new java.util.WeakHashMap<>();

    /** The cast shadows over a map, worked out on first use and kept with it. */
    private static Shadows shadowsOf(BattleMap map) {
        synchronized (SHADOWS) {
            Shadows s = SHADOWS.get(map);
            if (s == null) {
                s = new Shadows(map, (float) View.SUN.x, (float) View.SUN.y, (float) View.SUN.z);
                SHADOWS.put(map, s);
            }
            return s;
        }
    }

    /**
     * How much of the sun reaches a point past the hills, 0 in full shadow
     * to 1 in the open: the same shadows the ground is painted with, so a
     * tree standing in them is shaded with them.
     */
    public static float sunlight(BattleMap map, float x, float z) {
        return shadowsOf(map).at(x, z);
    }

    private static final class Shadows {

        /** Vertices between samples: shadows are soft, so every other one is plenty. */
        private static final int STEP = 2;
        private final int n = (BattleMap.VERTS - 1) / STEP + 1;
        private final float[] lit = new float[n * n];

        Shadows(BattleMap map, float sunX, float sunY, float sunZ) {
            float flat = (float) Math.hypot(sunX, sunZ);
            float dx = sunX / flat, dz = sunZ / flat;
            // The shadows fall from the same bearing as the light but from
            // a lower sun - about 35 degrees instead of the sprites' 60.
            // Under the high sun only a sheer face would cast a shadow at
            // all; this lets a hillside throw one down into the valley, the
            // long afternoon shadow that gives a painted map its depth.
            float climb = Math.min(sunY / flat, 0.70f);
            int max = BattleMap.VERTS - 1;
            float top = Float.NEGATIVE_INFINITY;
            for (int z = 0; z <= max; z += STEP) {
                for (int x = 0; x <= max; x += STEP) {
                    top = Math.max(top, map.elevationAt(x, z));
                }
            }
            final float peak = top + 1f;
            IntStream.range(0, n).parallel().forEach(j -> {
                for (int i = 0; i < n; i++) {
                    float x = i * STEP, z = j * STEP;
                    float h = map.elevationAt(x, z) + 0.25f;
                    float res = 1f;
                    for (float t = 1.5f; t < 90f; t *= 1.12f) {
                        float ray = h + t * climb;
                        float px = x + dx * t, pz = z + dz * t;
                        if (ray > peak || px < 0f || pz < 0f || px > max || pz > max) {
                            break;
                        }
                        res = Math.min(res, 3.5f * (ray - map.elevationAt(px, pz)) / t);
                        if (res <= 0f) {
                            break;
                        }
                    }
                    lit[j * n + i] = Math.max(0f, res);
                }
            });
        }

        float at(float x, float z) {
            float cx = Math.max(0f, Math.min(n - 1.001f, x / STEP));
            float cz = Math.max(0f, Math.min(n - 1.001f, z / STEP));
            int x0 = (int) cx, z0 = (int) cz;
            float fx = cx - x0, fz = cz - z0;
            int i = z0 * n + x0;
            float upper = lit[i] + (lit[i + 1] - lit[i]) * fx;
            float lower = lit[i + n] + (lit[i + n + 1] - lit[i + n]) * fx;
            return upper + (lower - upper) * fz;
        }
    }

    private static void texel(BattleMap map, VillageMask mask, Low low, Shadows shadows, float x, float z, float waterLine,
                              float sunX, float sunY, float sunZ, float[] c, float[] w, byte[] out, int o, byte[] kinds, byte[] wild, int ko) {
        // Jittered lookup: borders between kinds of ground wander instead of
        // following the vertex grid.
        float jx = x + low.at(low.strayX, x, z) + (noise(x * 1.9f, z * 1.9f + 3f) - 0.5f) * 0.45f;
        float jz = z + low.at(low.strayZ, x, z) + (noise(x * 1.9f + 9f, z * 1.9f) - 0.5f) * 0.45f;
        weights(map, jx, jz, w);
        c[0] = c[1] = c[2] = 0f;
        for (WorldMap.Terrain t : TERRAINS) {
            float k = w[t.ordinal()];
            if (k > 0f) {
                c[0] += t.r / 255f * k;
                c[1] += t.g / 255f * k;
                c[2] += t.b / 255f * k;
            }
        }

        float raw = rawHeight(map, x, z);
        // A river is water at its own level, well above the sea's.
        // Measured as how far the ground lies under the water's level, so the
        // shore is a smooth line across the bank, not the outline of the
        // vertices that are inside the channel.
        float inland = (map.waterLevelAt(x, z) - map.groundAt(x, z)) * 3.0f;
        float depth = Math.max((waterLine - raw) * BattleMap.RELIEF, inland);
        boolean water = depth > 0f;
        float alpha = 1f;

        float grass = w[WorldMap.Terrain.PLAINS.ordinal()] + w[WorldMap.Terrain.FOREST.ordinal()];
        float forest = w[WorldMap.Terrain.FOREST.ordinal()];
        float sand = w[WorldMap.Terrain.SAND.ordinal()];
        float rocky = w[WorldMap.Terrain.HILLS.ordinal()] * 0.6f + w[WorldMap.Terrain.MOUNTAIN.ordinal()];
        float snow = w[WorldMap.Terrain.SNOW.ordinal()];

        // Ground normal from the height field.
        float e = 0.5f;
        float hl = map.elevationAt(x - e, z), hr = map.elevationAt(x + e, z);
        float hu = map.elevationAt(x, z - e), hd = map.elevationAt(x, z + e);
        float nx = hl - hr, ny = 2f * e, nz = hu - hd;
        float nl = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        nx /= nl;
        ny /= nl;
        nz /= nl;
        float slope = 1f - ny;
        if (ko >= 0) {
            float stony = Math.max(Math.min(1f, rocky * 0.9f + snow), smooth(0.30f, 0.58f, slope)) * (1f - sand);
            float heath = smooth(0.03f, 0.5f, map.moorAt(x, z)) * (1f - stony);
            float trodden = Math.max(mask.tilled(x, z), mask.track(x, z));
            float rest = (1f - stony) * (1f - trodden);
            // Under water it is sand, whatever it was before.
            float bed = water ? 1f : sand;
            kinds[ko] = to255((1f - bed) * rest * Math.max(0f, 1f - Math.max(forest * 0.85f, heath * 0.8f)));
            kinds[ko + 1] = to255((1f - bed) * trodden * (1f - stony));
            kinds[ko + 2] = to255(bed);
            kinds[ko + 3] = to255((1f - bed) * stony);
            float open = (1f - bed) * rest * (1f - mask.paving(x, z)), bog = map.marshAt(x, z);
            // Stones lie where a crag stands over the place, and about bare hills in patches.
            float strewn = Math.max(smooth(2.6f, 5.2f, low.at(low.over, x, z)), 0.55f * rocky * smooth(0.45f, 0.62f, noise(x * 0.16f + 3f, z * 0.16f)));
            float mire = smooth(0.25f, 0.8f, bog);
            // Rank grass where nobody mows: by the bog, on the moor, along the woods, in drifts over the wide meadows.
            float rank = Math.max(smooth(0.02f, 0.25f, bog) * (1f - 0.6f * mire), Math.max(heath * 0.55f, 3f * forest * (1f - forest)))
                    + 0.85f * smooth(0.55f, 0.66f, low.at(low.dry, x, z));
            float herbs = grass * smooth(0.52f, 0.64f, fbm(x * 0.075f + 7f, z * 0.075f + 19f, 2));
            wild[ko] = to255((1f - bed) * (1f - trodden) * mire);
            wild[ko + 1] = to255(open * Math.min(1f, rank) * (1f - mire * 0.5f));
            wild[ko + 2] = to255((1f - bed) * (1f - trodden) * strewn * (1f - forest * 0.5f) * (1f - snow));
            wild[ko + 3] = to255(open * herbs * (1f - Math.min(1f, rank)));
        }

        if (!water) {
            // Large soft patches, then fine grain - the two scales the eye
            // reads as "a meadow" rather than "a green plane".
            float patch = low.at(low.patch, x, z);
            float grain = noise(x * 1.7f, z * 1.7f);
            if (grass > 0f) {
                float k = grass * (1f - forest * 0.3f);
                float lift = (patch - 0.5f) * 0.36f + (grain - 0.5f) * 0.12f;
                // Hue drift across the meadow: lusher blue-green in the
                // hollows of the noise, sun-yellowed where it peaks.
                float drift = low.at(low.drift, x, z) - 0.5f;
                c[0] = mix(c[0], c[0] * (1f + drift * 0.45f), k);
                c[2] = mix(c[2], c[2] * (1f - drift * 0.55f), k);
                float dry = Math.max(0f, low.at(low.dry, x, z) - 0.55f) * 1.6f;
                c[0] = mix(c[0], c[0] * (1f + lift) + dry * 0.10f, k);
                c[1] = mix(c[1], c[1] * (1f + lift * 0.9f) + dry * 0.04f, k);
                c[2] = mix(c[2], c[2] * (1f + lift * 0.6f) - dry * 0.02f, k);
                // Flecks: a hint of flowers in open grass, for when it is too far off to see them stand.
                float fleck = hash(Math.round(x * 3f), Math.round(z * 3f));
                if (fleck > 0.985f && forest < 0.3f) {
                    float hue = hash(Math.round(x * 3f) + 7, Math.round(z * 3f));
                    float[] tint = hue < 0.4f ? new float[]{0.95f, 0.90f, 0.55f}
                            : hue < 0.7f ? new float[]{0.92f, 0.92f, 0.95f}
                            : new float[]{0.75f, 0.55f, 0.85f};
                    c[0] = mix(c[0], tint[0], 0.20f * k);
                    c[1] = mix(c[1], tint[1], 0.20f * k);
                    c[2] = mix(c[2], tint[2], 0.20f * k);
                }
            }
            if (forest > 0f) {
                // Leaf litter: brown mottling on a darker floor.
                float litter = Math.max(0f, noise(x * 0.9f + 13f, z * 0.9f) - 0.45f) * 1.4f;
                c[0] = mix(c[0], 0.30f, forest * litter * 0.45f);
                c[1] = mix(c[1], 0.24f, forest * litter * 0.45f);
                c[2] = mix(c[2], 0.12f, forest * litter * 0.45f);
            }
            if (sand > 0f) {
                float ripple = (float) Math.sin(x * 2.3f + z * 1.2f + fbm(x * 0.2f, z * 0.2f, 2) * 6f);
                float k = 1f + ripple * 0.045f + (grain - 0.5f) * 0.08f;
                c[0] = mix(c[0], c[0] * k, sand);
                c[1] = mix(c[1], c[1] * k, sand);
                c[2] = mix(c[2], c[2] * k, sand);
            }
            // Bare rock on steep ground whatever grows around it, banded
            // along the contours like real strata.
            float rock = Math.max(rocky * 0.55f, smooth(0.30f, 0.58f, slope)) * (1f - sand);
            if (rock > 0f) {
                float band = 0.5f + 0.5f * (float) Math.sin(map.elevationAt(x, z) * 2.2f
                        + fbm(x * 0.15f, z * 0.15f, 2) * 5f);
                float tone = 0.86f + 0.09f * band + (grain - 0.5f) * 0.14f;
                c[0] = mix(c[0], 0.55f * tone, rock);
                c[1] = mix(c[1], 0.52f * tone, rock);
                c[2] = mix(c[2], 0.47f * tone, rock);
            }
            if (snow > 0f) {
                c[0] = mix(c[0], 0.93f, snow * 0.9f);
                c[1] = mix(c[1], 0.95f, snow * 0.9f);
                c[2] = mix(c[2], 0.99f, snow * 0.9f);
            }
            // Heather moor: low purple-brown heather in clumps over a moss
            // floor; the gorse bushes on it are plants, not paint.
            float heath = map.moorAt(x, z);
            if (heath > 0.03f) {
                float k = smooth(0.03f, 0.5f, heath) * (1f - snow) * (1f - rock * 0.7f);
                float clump = noise(x * 0.9f + 17f, z * 0.9f - 5f) * 0.55f + grain * 0.45f;
                float bloom = smooth(0.45f, 0.75f, fbm(x * 0.07f - 23f, z * 0.07f + 8f, 2));
                float hR = mix(0.31f, 0.40f, bloom), hG = mix(0.27f, 0.22f, bloom), hB = mix(0.18f, 0.30f, bloom);
                c[0] = mix(c[0], hR * (0.82f + 0.36f * clump), k * 0.85f);
                c[1] = mix(c[1], hG * (0.82f + 0.36f * clump), k * 0.85f);
                c[2] = mix(c[2], hB * (0.82f + 0.36f * clump), k * 0.85f);
            }
            // Fen: dark sedge in tussocks, and in the wettest hollows small
            // still pools of peaty water with the sky caught in them.
            float bog = map.marshAt(x, z);
            if (bog > 0.02f) {
                float tussock = noise(x * 1.1f + 5f, z * 1.1f - 3f) * 0.6f + grain * 0.4f;
                float k = smooth(0.02f, 0.45f, bog);
                c[0] = mix(c[0], 0.25f + 0.07f * tussock, k * 0.85f);
                c[1] = mix(c[1], 0.27f + 0.06f * tussock, k * 0.85f);
                c[2] = mix(c[2], 0.14f + 0.03f * tussock, k * 0.85f);
                float hollow = hollow(x, z);
                float deep = smooth(0.5f, 0.85f, bog);
                float rim = smooth(0.60f, 0.63f, hollow) * deep;
                float pool = smooth(0.63f, 0.66f, hollow) * deep;
                if (rim > 0f) {
                    // Black mud round the water's edge.
                    c[0] = mix(c[0], 0.17f, rim * 0.8f);
                    c[1] = mix(c[1], 0.16f, rim * 0.8f);
                    c[2] = mix(c[2], 0.10f, rim * 0.8f);
                }
                if (pool > 0f) {
                    float sky = noise(x * 0.5f + 11f, z * 0.5f) * 0.5f + 0.25f;
                    c[0] = mix(c[0], 0.13f + 0.08f * sky, pool);
                    c[1] = mix(c[1], 0.17f + 0.10f * sky, pool);
                    c[2] = mix(c[2], 0.17f + 0.13f * sky, pool);
                }
            }
            // A dark wet band along every shore.
            float height = map.elevationAt(x, z);
            if (height < 0.6f) {
                float wet = 1f - height / 0.6f;
                c[0] *= 1f - 0.25f * wet;
                c[1] *= 1f - 0.22f * wet;
                c[2] *= 1f - 0.18f * wet;
            }
            village(mask, x, z, grain, c);
        } else {
            // Shallows show sand, depth turns it to dark water.
            float d = Math.min(1f, depth / 4f);
            c[0] = mix(0.50f, 0.07f, d);
            c[1] = mix(0.52f, 0.20f, d);
            c[2] = mix(0.40f, 0.30f, d);
            float swirl = (fbm(x * 0.06f, z * 0.06f, 3) - 0.5f) * 0.06f;
            c[1] += swirl;
            c[2] += swirl;
            alpha = 1f - Math.min(1f, 0.25f + depth * 0.3f);
            nx = 0f;
            ny = 1f;
            nz = 0f;
        }

        float lit = nx * sunX + ny * sunY + nz * sunZ;
        float r = c[0], g = c[1], bl = c[2];
        if (water) {
            r *= 0.95f;
            g *= 0.95f;
            bl *= 0.95f;
        } else {
            // Cavity: ground lower than its surroundings sits in shadow -
            // valley floors, gullies, the foot of a slope - and crests catch
            // the light. It is what makes relief read from straight above,
            // where slope shading alone leaves a plateau flat.
            float cavity = low.at(low.cavity, x, z);
            float occlusion = 1f - smooth(0f, 2.2f, cavity) * 0.28f + smooth(0f, 2.5f, -cavity) * 0.06f;
            // Warm where the sun strikes, cool in the shade: the painter's
            // trick that turns grey shading into light.
            // Cast shadow takes the sun away but not the sky: shaded ground
            // keeps its fill light and turns cool, it does not go black.
            float sun = Math.max(0f, lit) * (0.30f + 0.70f * shadows.at(x, z));
            float light = (0.46f + 0.70f * sun) * occlusion;
            float warm = smooth(0.55f, 1.0f, sun), cool = 1f - smooth(0.2f, 0.7f, sun);
            r *= light * (1f + 0.06f * warm - 0.08f * cool);
            g *= light * (1f + 0.02f * warm - 0.03f * cool);
            bl *= light * (1f - 0.06f * warm + 0.10f * cool);
        }
        out[o] = to255(r);
        out[o + 1] = to255(g);
        out[o + 2] = to255(bl);
        out[o + 3] = to255(alpha);
    }

    /** Square, tracks and fields, painted into the ground itself. */
    private static void village(VillageMask mask, float x, float z, float grain, float[] c) {
        float paved = mask.paving(x, z);
        float track = mask.track(x, z);
        float tilled = mask.tilled(x, z);
        if (tilled > 0f) {
            float furrow = 0.5f + 0.5f * (float) Math.sin((x + z) * 4.2f);
            float tone = 0.80f + 0.22f * furrow + (grain - 0.5f) * 0.1f;
            c[0] = mix(c[0], 0.36f * tone, tilled);
            c[1] = mix(c[1], 0.26f * tone, tilled);
            c[2] = mix(c[2], 0.16f * tone, tilled);
        }
        if (track > 0f) {
            float rut = 0.85f + 0.15f * noise(x * 2.5f, z * 2.5f);
            float k = track * (1f - paved);
            c[0] = mix(c[0], 0.45f * rut, k);
            c[1] = mix(c[1], 0.36f * rut, k);
            c[2] = mix(c[2], 0.24f * rut, k);
        }
        if (paved > 0f) {
            // Paving: the wear of the square in patches as wide as a stride.
            float cx = x * 1.05f, cz = z * 1.05f;
            int ix = (int) Math.floor(cx), iz = (int) Math.floor(cz);
            float best = 9f, second = 9f;
            int id = 0;
            for (int dz = -1; dz <= 1; dz++) {
                for (int dx = -1; dx <= 1; dx++) {
                    float px = ix + dx + hash(ix + dx, iz + dz);
                    float pz = iz + dz + hash(ix + dx + 17, iz + dz + 5);
                    float d = (px - cx) * (px - cx) + (pz - cz) * (pz - cz);
                    if (d < best) {
                        second = best;
                        best = d;
                        id = (ix + dx) * 73 + (iz + dz);
                    } else if (d < second) {
                        second = d;
                    }
                }
            }
            float edge = (float) (Math.sqrt(second) - Math.sqrt(best));
            float mortarK = 1f - smooth(0.06f, 0.16f, edge);
            float stone = hash(id, 3), warm = hash(id, 11);
            // Only patches of tone: the stones themselves are laid over them, see GroundTiles.
            float tone = (0.88f + 0.16f * stone) * (1f - 0.10f * mortarK);
            // Each stone its own shade: some grey, some sandy, a few dark.
            c[0] = mix(c[0], (0.56f + 0.08f * warm) * tone, paved);
            c[1] = mix(c[1], (0.53f + 0.04f * warm) * tone, paved);
            c[2] = mix(c[2], (0.49f - 0.03f * warm) * tone, paved);
        }
    }

    // ------------------------------------------------------------- helpers

    /** Share of each terrain kind at a point, bilinearly from the vertices. */
    private static void weights(BattleMap map, float x, float z, float[] w) {
        int max = BattleMap.VERTS - 1;
        float cx = Math.max(0f, Math.min(max, x)), cz = Math.max(0f, Math.min(max, z));
        int x0 = Math.min(max - 1, (int) cx), z0 = Math.min(max - 1, (int) cz);
        float fx = cx - x0, fz = cz - z0;
        java.util.Arrays.fill(w, 0f);
        w[map.terrain(x0, z0).ordinal()] += (1 - fx) * (1 - fz);
        w[map.terrain(x0 + 1, z0).ordinal()] += fx * (1 - fz);
        w[map.terrain(x0, z0 + 1).ordinal()] += (1 - fx) * fz;
        w[map.terrain(x0 + 1, z0 + 1).ordinal()] += fx * fz;
    }

    private static float rawHeight(BattleMap map, float x, float z) {
        int max = BattleMap.VERTS - 1;
        float cx = Math.max(0f, Math.min(max, x)), cz = Math.max(0f, Math.min(max, z));
        int x0 = Math.min(max - 1, (int) cx), z0 = Math.min(max - 1, (int) cz);
        float fx = cx - x0, fz = cz - z0;
        float a = map.height(x0, z0) + (map.height(x0 + 1, z0) - map.height(x0, z0)) * fx;
        float b = map.height(x0, z0 + 1) + (map.height(x0 + 1, z0 + 1) - map.height(x0, z0 + 1)) * fx;
        return a + (b - a) * fz;
    }

    private static float hash(int x, int y) {
        int h = x * 374761393 + y * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xFFFFFF) / (float) 0xFFFFFF;
    }

    private static float noise(float x, float z) {
        // A cast and a correction for negatives: Math.floor goes through
        // doubles, and this runs tens of millions of times per region.
        int xi = (int) x, zi = (int) z;
        if (x < xi) {
            xi--;
        }
        if (z < zi) {
            zi--;
        }
        float fx = x - xi, fz = z - zi;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        float a = hash(xi, zi), b = hash(xi + 1, zi), c = hash(xi, zi + 1), d = hash(xi + 1, zi + 1);
        return (a + (b - a) * fx) + ((c + (d - c) * fx) - (a + (b - a) * fx)) * fz;
    }

    /** How low a fen lies at a place: above 0.65 there is water in it. */
    static float hollow(float x, float z) {
        return fbm(x * 0.24f + 71f, z * 0.24f - 29f, 3);
    }

    private static float fbm(float x, float z, int octaves) {
        float sum = 0f, amp = 0.5f, norm = 0f;
        for (int i = 0; i < octaves; i++) {
            sum += noise(x, z) * amp;
            norm += amp;
            x = x * 2.03f + 17.1f;
            z = z * 2.03f + 9.7f;
            amp *= 0.5f;
        }
        return sum / norm;
    }

    private static float mix(float a, float b, float t) {
        return a + (b - a) * Math.max(0f, Math.min(1f, t));
    }

    private static float smooth(float e0, float e1, float v) {
        float t = Math.max(0f, Math.min(1f, (v - e0) / (e1 - e0)));
        return t * t * (3 - 2 * t);
    }

    private static byte to255(float v) {
        int i = Math.round(v * 255f);
        return (byte) (i < 0 ? 0 : (i > 255 ? 255 : i));
    }
}
