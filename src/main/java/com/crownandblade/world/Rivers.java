package com.crownandblade.world;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Rivers, cut into a region's ground when it is first laid out.
 *
 * Each one rises in the hills and runs downhill to the sea or off the edge
 * of the region, cutting a channel too deep to wade and a shallow valley
 * either side of it - so the land along it is low, damp and green. It can be
 * crossed only at its fords: shoals of sand where the water runs a hand deep.
 * That makes a river the first real piece of terrain to fight over. An army
 * on the wrong bank has to go round by a ford, a ford is where a small band
 * can hold a big one, and a village beside a river has water meadows and a
 * stream full of fish.
 *
 * Everything here runs once, on the height field, before anything else is
 * built on the map, and is deterministic from the region's seed.
 */
final class Rivers {

    /** A river's course and its crossings, kept for the game to read. */
    static final class River implements java.io.Serializable {
        private static final long serialVersionUID = 1L;
        final float[] xs, zs;
        final List<float[]> fords = new ArrayList<>();
        final String name;

        River(float[] xs, float[] zs, String name) {
            this.xs = xs;
            this.zs = zs;
            this.name = name;
        }
    }

    private static final float STEP = 1.5f;
    /** Half-width of the deep channel at the source and at the mouth. */
    private static final float WIDTH_SOURCE = 1.8f, WIDTH_MOUTH = 3.6f;
    /** How far the valley sides reach beyond the channel. */
    private static final float VALLEY = 10f;

    private Rivers() {
    }

    /**
     * Carves rivers into the height and moisture fields and returns them.
     *
     * @param ford     vertices made into fords are flagged here, so the map can
     *                 draw them as sand while they stand dry
     */
    static List<River> carve(float[] height, float[] moisture, boolean[] ford, float[] depth, float[] surfaceOut,
                             int verts, float waterLine, float waterFloor, float hillsFloor, long seed) {
        Random rng = new Random(seed ^ 0x52A7E5L);
        List<River> rivers = new ArrayList<>();
        int land = 0, high = 0;
        for (float h : height) {
            if (h >= waterLine) {
                land++;
            }
            if (h >= hillsFloor) {
                high++;
            }
        }
        // A region of sea and sandbanks, or one without any high ground for
        // a river to rise in, gets none.
        if (land < height.length / 4 || high < verts * 6) {
            return rivers;
        }
        int want = 1 + (rng.nextFloat() < 0.45f ? 1 : 0);
        for (int attempt = 0; attempt < 80 && rivers.size() < want; attempt++) {
            float[][] course = trace(height, verts, waterLine, hillsFloor, rng, rivers);
            if (course == null) {
                continue;
            }
            River r = new River(course[0], course[1], Names.river(rng));
            cut(height, moisture, depth, surfaceOut, verts, r, waterLine);
            placeFords(height, ford, depth, verts, r, rng);
            rivers.add(r);
        }
        return rivers;
    }

    /**
     * Follows the ground down from a spring in the hills. A little inertia and
     * a slow wander keep it from running dead straight; where the ground goes
     * flat or a hollow would trap it, it keeps its heading and cuts on through.
     *
     * @return the course as {xs, zs}, or null when this spring makes no river
     */
    private static float[][] trace(float[] height, int verts, float waterLine, float hillsFloor,
                                   Random rng, List<River> others) {
        int margin = 24;
        float sx = margin + rng.nextFloat() * (verts - 2 * margin);
        float sz = margin + rng.nextFloat() * (verts - 2 * margin);
        float sh = sample(height, verts, sx, sz);
        if (sh < hillsFloor || sh > hillsFloor + (hillsFloor - waterLine) * 1.2f) {
            return null;
        }
        for (River o : others) {
            for (int i = 0; i < o.xs.length; i += 4) {
                if (Math.hypot(o.xs[i] - sx, o.zs[i] - sz) < 70f) {
                    return null;
                }
            }
        }
        List<float[]> pts = new ArrayList<>();
        float x = sx, z = sz;
        double heading = rng.nextDouble() * Math.PI * 2;
        double wander = rng.nextDouble() * 100;
        boolean reached = false;
        for (int step = 0; step < 700; step++) {
            pts.add(new float[]{x, z});
            if (x < 2 || z < 2 || x > verts - 3 || z > verts - 3
                    || sample(height, verts, x, z) < waterLine) {
                reached = true;
                break;
            }
            // Circling in a basin with no way out: not a river, a puddle.
            for (int i = 0; i < pts.size() - 25; i += 2) {
                float[] p = pts.get(i);
                if (Math.abs(p[0] - x) < 3.5f && Math.abs(p[1] - z) < 3.5f) {
                    return null;
                }
            }
            // Pick the lowest of a fan of directions ahead, biased to keep going.
            double best = heading;
            float bestScore = Float.MAX_VALUE;
            for (int k = -4; k <= 4; k++) {
                double a = heading + k * 0.32;
                float h = sample(height, verts, x + (float) Math.cos(a) * 4f, z + (float) Math.sin(a) * 4f);
                float score = h + Math.abs(k) * 0.0025f;
                if (score < bestScore) {
                    bestScore = score;
                    best = a;
                }
            }
            heading = heading * 0.55 + best * 0.45 + Math.sin(wander + step * 0.07) * 0.06;
            x += (float) Math.cos(heading) * STEP;
            z += (float) Math.sin(heading) * STEP;
            // Not into another river's course: two would merge into a lake.
            for (River o : others) {
                for (int i = 0; i < o.xs.length; i += 3) {
                    if (Math.abs(o.xs[i] - x) < 8f && Math.abs(o.zs[i] - z) < 8f) {
                        return null;
                    }
                }
            }
        }
        // It has to get somewhere - the sea, a lake, off the map - and be
        // long enough to matter.
        if (!reached || pts.size() < 80) {
            return null;
        }
        float[] xs = new float[pts.size()], zs = new float[pts.size()];
        for (int i = 0; i < xs.length; i++) {
            xs[i] = pts.get(i)[0];
            zs[i] = pts.get(i)[1];
        }
        return new float[][]{xs, zs};
    }

    /** Height units per world elevation unit. */
    private static final float UNIT = 1f / BattleMap.RELIEF;
    /** How far below its banks a river runs, and how deep its water stands. */
    private static final float BED = 1.3f * UNIT, WATER = 1.0f;
    /** Steepest the valley side rises from the water, in elevation per unit. */
    private static final float BANK_SLOPE = 0.45f * UNIT;

    /**
     * Cuts the channel and its banks. A river runs at the level of the
     * ground it crosses - it is drawn as water at that level, not dropped to
     * the sea - always downhill: where the ground ahead rises it cuts on at
     * the level it had, so the water never climbs, and the valley sides fall
     * gently to it rather than in cliffs.
     */
    private static void cut(float[] height, float[] moisture, float[] depth, float[] surfaceOut, int verts,
                            River r, float waterLine) {
        int n = r.xs.length;
        // The water's level along the course: never rising.
        float[] level = new float[n];
        float prev = Float.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            // The ground under the course, smoothed a little so the level
            // does not catch on every bump.
            float g = 0f;
            int c = 0;
            for (int k = -3; k <= 3; k++) {
                int j = Math.max(0, Math.min(n - 1, i + k));
                g += sample(height, verts, r.xs[j], r.zs[j]);
                c++;
            }
            g /= c;
            prev = Math.min(prev - 0.02f * UNIT, g);
            level[i] = prev;
        }
        float reach = WIDTH_MOUTH + VALLEY * 1.6f + 1f;
        float[] dist = new float[verts * verts];
        int[] at = new int[verts * verts];
        java.util.Arrays.fill(dist, Float.MAX_VALUE);
        for (int i = 0; i < n; i++) {
            int x0 = (int) Math.max(0, r.xs[i] - reach), x1 = (int) Math.min(verts - 1, r.xs[i] + reach);
            int z0 = (int) Math.max(0, r.zs[i] - reach), z1 = (int) Math.min(verts - 1, r.zs[i] + reach);
            for (int z = z0; z <= z1; z++) {
                for (int x = x0; x <= x1; x++) {
                    float d = (float) Math.hypot(x - r.xs[i], z - r.zs[i]);
                    int v = z * verts + x;
                    if (d < dist[v]) {
                        dist[v] = d;
                        at[v] = i;
                    }
                }
            }
        }
        for (int v = 0; v < dist.length; v++) {
            float d = dist[v];
            if (d == Float.MAX_VALUE) {
                continue;
            }
            int i = at[v];
            float w = WIDTH_SOURCE + (WIDTH_MOUTH - WIDTH_SOURCE) * i / (float) (n - 1);
            float surface = level[i];
            float h = height[v];
            if (h < waterLine) {
                // Where it has reached the sea, the sea takes over.
                continue;
            }
            if (surfaceOut != null && d < w + 2.5f) {
                surfaceOut[v] = Math.max(surfaceOut[v], surface);
            }
            if (d < w) {
                float k = d / w;
                // The bed rises to meet the bank at the water's edge: no step
                // there, or the bank is a jagged wall along the vertex grid.
                height[v] = Math.min(h, surface - BED * (1f - k * k));
                depth[v] = Math.max(depth[v], WATER * (1f - 0.45f * k * k));
            } else if (d < w + VALLEY * 1.6f) {
                // The valley side, easing back into the untouched hills
                // beyond instead of meeting them in a cliff.
                float side = surface + (d - w) * BANK_SLOPE;
                float t = Math.max(0f, Math.min(1f, (d - w - VALLEY * 0.6f) / VALLEY));
                t = t * t * (3f - 2f * t);
                height[v] = Math.min(h, side + (h - side) * t);
            }
            if (d < w + VALLEY * 1.6f) {
                // Water meadows: the low ground along a river is wet.
                float wet = 1f - d / (w + VALLEY * 1.6f);
                moisture[v] = Math.min(1f, moisture[v] + 0.28f * wet);
            }
        }
    }

    /**
     * Fords: a shoal across the channel where the bed rises to the water's
     * surface, at one or two points along the middle reaches - never at the
     * spring, where nobody needs one, nor in the estuary.
     */
    private static void placeFords(float[] height, boolean[] ford, float[] depth, int verts, River r,
                                   Random rng) {
        int n = r.xs.length;
        int count = n > 220 ? 2 : 1;
        for (int f = 0; f < count; f++) {
            float t = count == 1 ? 0.35f + rng.nextFloat() * 0.3f
                    : (f == 0 ? 0.25f + rng.nextFloat() * 0.15f : 0.6f + rng.nextFloat() * 0.15f);
            int i = Math.max(2, Math.min(n - 3, Math.round(t * (n - 1))));
            float cx = r.xs[i], cz = r.zs[i];
            // Across the stream: perpendicular to the course here.
            float dx = r.xs[i + 2] - r.xs[i - 2], dz = r.zs[i + 2] - r.zs[i - 2];
            float len = (float) Math.hypot(dx, dz) + 1e-4f;
            float ax = dx / len, az = dz / len;
            float bank = sample(height, verts, cx + az * (WIDTH_MOUTH + 2f), cz - ax * (WIDTH_MOUTH + 2f));
            int span = 7;
            for (int z = (int) cz - span; z <= cz + span; z++) {
                for (int x = (int) cx - span; x <= cx + span; x++) {
                    if (x < 1 || z < 1 || x >= verts - 1 || z >= verts - 1) {
                        continue;
                    }
                    float rx = x - cx, rz = z - cz;
                    float downstream = Math.abs(rx * ax + rz * az);
                    float across = Math.abs(-rx * az + rz * ax);
                    // A causeway five wide, long enough to reach both banks.
                    int v = z * verts + x;
                    if (downstream <= 4.2f && across <= span && depth[v] > 0f) {
                        // The shoal slopes down into the deep water on either
                        // side instead of ending in a step.
                        float k = Math.max(0f, Math.min(1f, (4.2f - downstream) / 1.6f));
                        k = k * k * (3f - 2f * k);
                        // Its crown just breaks the surface: a dry shoal.
                        float top = Math.min(bank, height[v] + BED) + 0.05f * UNIT;
                        height[v] = Math.max(height[v], height[v] + (top - height[v]) * k);
                        if (downstream <= 2.6f) {
                            depth[v] = 0f;
                            ford[v] = true;
                        }
                    }
                }
            }
            r.fords.add(new float[]{cx, cz});
        }
    }

    private static float sample(float[] height, int verts, float x, float z) {
        int ix = Math.max(0, Math.min(verts - 1, Math.round(x)));
        int iz = Math.max(0, Math.min(verts - 1, Math.round(z)));
        return height[iz * verts + ix];
    }
}
