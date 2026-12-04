package com.crownandblade.world;

/**
 * Heath and moor: the open, thin-soiled uplands between the farmed valleys
 * and the bare rock, where heather and gorse grow instead of trees. Poor
 * ground for the plough but good grazing, and the scattered boulders on it
 * and on the crags above are the region's bones showing through.
 */
final class Moors {

    private Moors() {
    }

    /**
     * @return per vertex, 0 none .. 1 open heather moor
     */
    static float[] grow(float[] height, float[] moisture, float[] marsh, int verts,
                        float hillsFloor, float mountainFloor, float relief, long seed) {
        int n = verts * verts;
        float[] moor = new float[n];
        float band = Math.max(0.01f, mountainFloor - hillsFloor);
        for (int z = 1; z < verts - 1; z++) {
            for (int x = 1; x < verts - 1; x++) {
                int i = z * verts + x;
                float h = height[i];
                // From a little below the hill line up to just short of the crags.
                float up = smooth(hillsFloor - band * 0.35f, hillsFloor + band * 0.05f, h)
                        * (1f - smooth(mountainFloor - band * 0.15f, mountainFloor + band * 0.1f, h));
                if (up <= 0f) {
                    continue;
                }
                // Too wet and it is woodland or bog; too dry, bare grass.
                float m = moisture[i];
                float damp = smooth(0.26f, 0.38f, m) * (1f - smooth(0.56f, 0.64f, m));
                float slope = Math.max(Math.abs(height[i + 1] - height[i - 1]),
                        Math.abs(height[i + verts] - height[i - verts])) * relief * 0.5f;
                float lie = 1f - smooth(0.45f, 0.9f, slope);
                float u = x / (float) (verts - 1), v = z / (float) (verts - 1);
                float patch = smooth(0.42f, 0.56f, WorldMap.detail(u, v, seed ^ 0x6D6F6F72L, 3, 5f, 0.55f));
                float bog = marsh == null ? 0f : marsh[i];
                moor[i] = up * damp * lie * patch * (1f - bog);
            }
        }
        for (int pass = 0; pass < 2; pass++) {
            float[] out = new float[n];
            for (int z = 1; z < verts - 1; z++) {
                for (int x = 1; x < verts - 1; x++) {
                    int i = z * verts + x;
                    out[i] = (moor[i] * 4f + moor[i - 1] + moor[i + 1] + moor[i - verts] + moor[i + verts]) / 8f;
                }
            }
            moor = out;
        }
        for (int i = 0; i < n; i++) {
            moor[i] = Math.min(1f, moor[i] * 1.5f);
        }
        return moor;
    }

    /**
     * Boulders: grey stones lying where the ground is steep or the soil thin
     * - on crags, on moor, along the tops. Each is {x, z, variant, size}.
     */
    static java.util.List<float[]> boulders(BattleMap map, float[] moor, int verts, long seed) {
        java.util.Random rng = new java.util.Random(seed ^ 0x524F434BL);
        java.util.List<float[]> out = new java.util.ArrayList<>();
        for (int k = 0; k < 9000 && out.size() < 220; k++) {
            float x = 6f + rng.nextFloat() * (verts - 12f);
            float z = 6f + rng.nextFloat() * (verts - 12f);
            int ix = Math.round(x), iz = Math.round(z);
            if (map.isWater(ix, iz) || map.marshAt(x, z) > 0.1f) {
                continue;
            }
            float slope = Math.abs(map.elevationAt(x + 1.5f, z) - map.elevationAt(x - 1.5f, z))
                    + Math.abs(map.elevationAt(x, z + 1.5f) - map.elevationAt(x, z - 1.5f));
            WorldMap.Terrain t = map.terrain(ix, iz);
            float rocky = t == WorldMap.Terrain.MOUNTAIN ? 0.7f : t == WorldMap.Terrain.HILLS ? 0.3f : 0f;
            float chance = rocky + moor[iz * verts + ix] * 0.45f + (rocky > 0f ? Math.min(0.25f, slope * 0.03f) : 0f);
            if (t == WorldMap.Terrain.SNOW || rng.nextFloat() > chance * 0.35f) {
                continue;
            }
            boolean clear = true;
            for (float[] b : out) {
                if (Math.abs(b[0] - x) < 4f && Math.abs(b[1] - z) < 4f) {
                    clear = false;
                    break;
                }
            }
            if (clear) {
                out.add(new float[]{x, z, rng.nextInt(4), 0.7f + rng.nextFloat() * 0.6f});
            }
        }
        return out;
    }

    private static float smooth(float a, float b, float v) {
        float t = Math.max(0f, Math.min(1f, (v - a) / (b - a)));
        return t * t * (3f - 2f * t);
    }
}
