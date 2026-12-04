package com.crownandblade.world;

import java.util.ArrayDeque;

/**
 * Bogs and fens: wet, flat, low ground beside the sea and along the rivers,
 * where the water has nowhere to drain.
 *
 * A marsh is ground, not water - an army can cross it - but it drags at
 * every step, nothing taller than a reed grows in it, roads go round it, and
 * the villages beside it catch the marsh fever. It is what makes a low coast
 * different from a dry one, and a crossing through it a choice rather than
 * just a route.
 */
final class Marshes {

    /** How far from open water a bog can spread, in vertices. */
    private static final int REACH = 60;

    private Marshes() {
    }

    /**
     * @return per vertex, 0 firm ground .. 1 open bog
     */
    static float[] grow(float[] height, float[] moisture, float[] riverDepth, boolean[] ford,
                        int verts, float waterLine, float relief, long seed) {
        int n = verts * verts;
        // Distance to the nearest open water, and that water's level: a
        // river runs well above the sea, and a fen beside it sits at its
        // level, not at the sea's.
        int[] dist = new int[n];
        float[] level = new float[n];
        java.util.Arrays.fill(dist, Integer.MAX_VALUE);
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        for (int i = 0; i < n; i++) {
            boolean sea = height[i] < waterLine;
            boolean river = riverDepth != null && riverDepth[i] > 0.3f;
            if (sea || river) {
                dist[i] = 0;
                level[i] = sea ? 0f : (height[i] - waterLine) * relief + riverDepth[i];
                queue.add(i);
            }
        }
        while (!queue.isEmpty()) {
            int i = queue.poll();
            if (dist[i] >= REACH) {
                continue;
            }
            int x = i % verts, z = i / verts;
            for (int k = 0; k < 4; k++) {
                int nx = x + (k == 0 ? 1 : k == 1 ? -1 : 0), nz = z + (k == 2 ? 1 : k == 3 ? -1 : 0);
                if (nx < 0 || nz < 0 || nx >= verts || nz >= verts) {
                    continue;
                }
                int j = nz * verts + nx;
                if (dist[j] > dist[i] + 1) {
                    dist[j] = dist[i] + 1;
                    level[j] = level[i];
                    queue.add(j);
                }
            }
        }

        float[] bog = new float[n];
        for (int z = 1; z < verts - 1; z++) {
            for (int x = 1; x < verts - 1; x++) {
                int i = z * verts + x;
                if (dist[i] == 0 || dist[i] > REACH || ford[i]) {
                    continue;
                }
                float elev = (height[i] - waterLine) * relief;
                float above = elev - level[i];
                // Barely above the water: the ground stays wet.
                float low = 1f - smooth(1.0f, 5.0f, above);
                if (low <= 0f) {
                    continue;
                }
                float slope = Math.max(
                        Math.abs(height[i + 1] - height[i - 1]),
                        Math.abs(height[i + verts] - height[i - verts])) * relief * 0.5f;
                float flat = 1f - smooth(0.10f, 0.45f, slope);
                float near = 1f - smooth(REACH * 0.35f, REACH, dist[i]);
                float wet = smooth(0.30f, 0.62f, moisture[i]);
                float u = x / (float) (verts - 1), v = z / (float) (verts - 1);
                // Not every wet flat is a bog: patches, with firm ground
                // between them.
                float patch = smooth(0.40f, 0.56f, WorldMap.detail(u, v, seed ^ 0x6D617273L, 3, 7f, 0.55f));
                bog[i] = low * flat * near * wet * patch;
            }
        }
        // Soften the edges: a fen thins out into wet meadow, it does not stop at a line.
        for (int pass = 0; pass < 2; pass++) {
            float[] out = new float[n];
            for (int z = 1; z < verts - 1; z++) {
                for (int x = 1; x < verts - 1; x++) {
                    int i = z * verts + x;
                    out[i] = (bog[i] * 4f + bog[i - 1] + bog[i + 1] + bog[i - verts] + bog[i + verts]) / 8f;
                }
            }
            bog = out;
        }
        for (int i = 0; i < n; i++) {
            if (dist[i] == 0 || ford[i]) {
                bog[i] = 0f;
            } else {
                bog[i] = Math.min(1f, bog[i] * 1.6f);
            }
        }
        return bog;
    }

    private static float smooth(float a, float b, float v) {
        float t = Math.max(0f, Math.min(1f, (v - a) / (b - a)));
        return t * t * (3f - 2f * t);
    }
}
