package com.crownandblade.world;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The level ground villages stand on.
 *
 * A village used to take the gentlest spot it found, and in broken country
 * that was still a hillside: houses at different heights, half of them behind
 * a fold of the land, a stream through the fields. So the places are picked
 * while the land is still being shaped, well clear of rivers and the sea, and
 * a low shelf is laid under each: flat over the square, the houses and the
 * fields, falling away gently to the land as it was. Ground that rises beside
 * a shelf is eased back too, so no hill leans over the roofs.
 *
 * Runs once, after the rivers are cut and before fens, lakes and moors are
 * found, and is deterministic from the region's seed. The map keeps the
 * result; a battle saved before shelves existed keeps its land as it was.
 */
final class Shelves {

    /** A shelf: its middle, the height of its top, and how wide it is on average. */
    static final class Shelf implements java.io.Serializable {
        private static final long serialVersionUID = 1L;
        final float x, z, level;
        private final float phase;

        Shelf(float x, float z, float level, float phase) {
            this.x = x;
            this.z = z;
            this.level = level;
            this.phase = phase;
        }

        /** How far outside the rim a point lies; negative on the shelf. */
        float beyond(float px, float pz) {
            float dx = px - x, dz = pz - z;
            float d = (float) Math.sqrt(dx * dx + dz * dz);
            if (d > RADIUS + 90f) {
                return d - RADIUS;
            }
            double a = Math.atan2(dz, dx);
            // Not a coin: the rim wanders in and out.
            return d - RADIUS - 1.6f * (float) (Math.sin(a * 3 + phase) + 0.7 * Math.sin(a * 5 - phase * 2));
        }
    }

    /** Covers the outermost field of the widest village. */
    static final float RADIUS = 30f;
    /** Over this distance the shelf passes into the land around it. */
    private static final float APRON = 36f;
    /** Steepest the ground may climb, and drop, away from the rim before the apron lets go. */
    private static final float CLIMB = 0.24f, DROP = 0.36f;
    /** Clear of the map's edge, where the land has to meet the region beyond. */
    private static final float EDGE = 46f;
    private static final int TRIES = 3600;

    /** Pass by pass: room to the water, room to the next village, most earth moved, how high up. */
    private static final float[] TO_WATER = {33f, 33f, 33f, 30f, 28f, 25f};
    private static final float[] TO_VILLAGE = {110f, 110f, 96f, 85f, 74f, 66f};
    private static final float[] EARTH = {2.6f, 5.0f, 5.5f, 6.5f, 9f, 40f};
    private static final float[] UPLAND = {0f, 1f, 1.5f, 3f, 8f, 60f};

    private Shelves() {
    }

    /** Picks the sites and shapes the ground under them. */
    static List<Shelf> lay(float[] height, float[] depth, boolean[] ford, int verts, float waterLine,
                           float hillsFloor, float relief, int count, long seed) {
        Random rng = new Random(seed ^ 0x5348454C46L);
        int[] toWater = waterDistance(height, depth, ford, verts, waterLine);
        float hills = (hillsFloor - waterLine) * relief;
        float[][] tries = new float[TRIES][];
        for (int k = 0; k < TRIES; k++) {
            float x = EDGE + rng.nextFloat() * (verts - 1 - 2 * EDGE);
            float z = EDGE + rng.nextFloat() * (verts - 1 - 2 * EDGE);
            int wet = toWater[Math.round(z) * verts + Math.round(x)];
            if (wet < TO_WATER[TO_WATER.length - 1]) {
                continue;
            }
            float[] g = ground(height, verts, waterLine, relief, x, z);
            tries[k] = new float[]{x, z, wet, g[0], g[1]};
        }
        // Two villages in three is the fewest a region can be played with;
        // up to that the search gives way on everything but dry, level ground.
        int least = Math.max(3, (count * 2 + 2) / 3);
        List<Shelf> shelves = new ArrayList<>();
        for (int pass = 0; pass < EARTH.length; pass++) {
            int want = pass < 2 ? count : least;
            for (int k = 0; k < TRIES && shelves.size() < want; k++) {
                float[] t = tries[k];
                if (t == null || t[2] < TO_WATER[pass] || t[4] > EARTH[pass] || t[3] > hills + UPLAND[pass]
                        || nearest(shelves, t[0], t[1]) < TO_VILLAGE[pass]) {
                    continue;
                }
                // A little proud of the land around it - but just inside the
                // green country, where it is that close, not on the bare hill.
                float level = Math.min(t[3] + 0.8f, Math.max(t[3] - 2.5f, hills - 0.5f));
                // By the sea it comes down towards the beach, not to a cliff's edge.
                level = Math.min(level, 3f + 0.6f * Math.max(0f, toSea(height, verts, waterLine, t[0], t[1]) - 24f));
                level = Math.max(level, above(height, depth, verts, waterLine, relief, t[0], t[1]));
                shelves.add(new Shelf(t[0], t[1], level, rng.nextFloat() * 6.28f));
            }
        }
        for (Shelf s : shelves) {
            shape(height, toWater, verts, waterLine, relief, s, shelves);
        }
        return shelves;
    }

    /** Mean height under a site, and how much earth it takes to level it and its surroundings. */
    private static float[] ground(float[] height, int verts, float waterLine, float relief, float x, float z) {
        float sum = 0f;
        int n = 0;
        float[] at = new float[49];
        for (int ring = 0; ring < 4; ring++) {
            int spokes = ring == 0 ? 1 : 16;
            for (int a = 0; a < spokes; a++) {
                at[n] = elevation(height, verts, waterLine, relief, x, z, a * 6.2832f / 16f, ring * 9f);
                sum += at[n++];
            }
        }
        float mean = sum / n, earth = 0f;
        for (float h : at) {
            earth += Math.abs(h - mean);
        }
        earth /= n;
        // A cliff over the roofs costs as much as a slope under them.
        float lean = 0f;
        for (int a = 0; a < 16; a++) {
            float h = elevation(height, verts, waterLine, relief, x, z, a * 6.2832f / 16f, RADIUS + 22f);
            lean += Math.max(0f, Math.abs(h - mean) - 7f);
        }
        return new float[]{mean, earth + lean / 16f * 0.6f};
    }

    private static float elevation(float[] height, int verts, float waterLine, float relief,
                                   float x, float z, float angle, float r) {
        int ix = Math.max(0, Math.min(verts - 1, Math.round(x + (float) Math.cos(angle) * r)));
        int iz = Math.max(0, Math.min(verts - 1, Math.round(z + (float) Math.sin(angle) * r)));
        return Math.max(0f, (height[iz * verts + ix] - waterLine) * relief);
    }

    /** How far the open sea is from a site, looked for only as far as the apron's end. */
    private static float toSea(float[] height, int verts, float waterLine, float x, float z) {
        int r = (int) (RADIUS + APRON);
        float best = r * r;
        for (int iz = Math.max(0, (int) z - r); iz <= Math.min(verts - 1, z + r); iz += 2) {
            for (int ix = Math.max(0, (int) x - r); ix <= Math.min(verts - 1, x + r); ix += 2) {
                if (height[iz * verts + ix] < waterLine) {
                    best = Math.min(best, (ix - x) * (ix - x) + (iz - z) * (iz - z));
                }
            }
        }
        return (float) Math.sqrt(best);
    }

    /** The lowest a shelf may lie: out of reach of the sea and of any river near it in spate. */
    private static float above(float[] height, float[] depth, int verts, float waterLine, float relief,
                               float x, float z) {
        float level = 2.6f;
        int r = (int) RADIUS + 16;
        for (int iz = (int) z - r; iz <= z + r; iz += 2) {
            for (int ix = (int) x - r; ix <= x + r; ix += 2) {
                if (ix < 0 || iz < 0 || ix >= verts || iz >= verts || depth[iz * verts + ix] < 0.3f) {
                    continue;
                }
                int i = iz * verts + ix;
                level = Math.max(level, (height[i] - waterLine) * relief + depth[i] + 1.8f);
            }
        }
        return level;
    }

    private static void shape(float[] height, int[] toWater, int verts, float waterLine, float relief,
                              Shelf s, List<Shelf> all) {
        int r = (int) (RADIUS + APRON) + 5;
        for (int z = Math.max(0, (int) s.z - r); z <= Math.min(verts - 1, s.z + r); z++) {
            for (int x = Math.max(0, (int) s.x - r); x <= Math.min(verts - 1, s.x + r); x++) {
                int i = z * verts + x;
                if (toWater[i] == 0) {
                    continue;
                }
                float t = s.beyond(x, z);
                if (t >= APRON) {
                    continue;
                }
                float h = (height[i] - waterLine) * relief;
                float out = Math.max(0f, t);
                // A trace of the old unevenness stays, or it looks poured.
                float wanted = s.level + Math.max(-0.22f, Math.min(0.22f, (h - s.level) * 0.05f));
                wanted = Math.max(wanted - DROP * out, Math.min(wanted + CLIMB * out, h));
                float hold = 1f - smooth(out / APRON);
                // Banks, shores and the region's edge are left alone.
                hold *= smooth((toWater[i] - 1f) / 10f);
                hold *= smooth(Math.min(Math.min(x, z), Math.min(verts - 1 - x, verts - 1 - z)) / 20f);
                for (Shelf o : all) {
                    if (o != s) {
                        hold *= smooth(o.beyond(x, z) / 18f);
                    }
                }
                height[i] = waterLine + (h + (wanted - h) * hold) / relief;
            }
        }
    }

    /** Fens drain away from a village: its ground is firm, and wet only well outside the rim. */
    static void drain(float[] marsh, int verts, List<Shelf> shelves) {
        for (Shelf s : shelves) {
            int r = (int) RADIUS + 16;
            for (int z = Math.max(0, (int) s.z - r); z <= Math.min(verts - 1, s.z + r); z++) {
                for (int x = Math.max(0, (int) s.x - r); x <= Math.min(verts - 1, s.x + r); x++) {
                    marsh[z * verts + x] *= smooth(s.beyond(x, z) / 10f);
                }
            }
        }
    }

    /** Whether a point is on a shelf or on its lip, where no lake may gather. */
    static boolean on(List<Shelf> shelves, float x, float z) {
        for (Shelf s : shelves) {
            if (s.beyond(x, z) < 7f) {
                return true;
            }
        }
        return false;
    }

    /** How far a point is from any shelf, 0 on one .. 1 well past the rim: where the woods may close in. */
    static float open(List<Shelf> shelves, float x, float z) {
        float open = 1f;
        for (Shelf s : shelves) {
            float dx = x - s.x, dz = z - s.z, d = dx * dx + dz * dz;
            if (d < (RADIUS + 10f) * (RADIUS + 10f)) {
                open = Math.min(open, smooth(((float) Math.sqrt(d) - RADIUS + 5f) / 15f));
            }
        }
        return open;
    }

    private static float nearest(List<Shelf> shelves, float x, float z) {
        float best = Float.MAX_VALUE;
        for (Shelf s : shelves) {
            best = Math.min(best, (float) Math.hypot(s.x - x, s.z - z));
        }
        return best;
    }

    /** How far it is to the nearest sea, river or ford, in cells. */
    private static int[] waterDistance(float[] height, float[] depth, boolean[] ford, int verts, float waterLine) {
        int n = verts * verts;
        // Two sweeps with straight and diagonal steps, in tenths.
        int[] d = new int[n];
        for (int i = 0; i < n; i++) {
            d[i] = height[i] < waterLine || depth[i] > 0.3f || ford[i] ? 0 : 1 << 20;
        }
        for (int z = 0; z < verts; z++) {
            for (int x = 0; x < verts; x++) {
                int i = z * verts + x;
                if (x > 0) {
                    d[i] = Math.min(d[i], d[i - 1] + 10);
                }
                if (z > 0) {
                    d[i] = Math.min(d[i], d[i - verts] + 10);
                    if (x > 0) {
                        d[i] = Math.min(d[i], d[i - verts - 1] + 14);
                    }
                    if (x < verts - 1) {
                        d[i] = Math.min(d[i], d[i - verts + 1] + 14);
                    }
                }
            }
        }
        for (int z = verts - 1; z >= 0; z--) {
            for (int x = verts - 1; x >= 0; x--) {
                int i = z * verts + x;
                if (x < verts - 1) {
                    d[i] = Math.min(d[i], d[i + 1] + 10);
                }
                if (z < verts - 1) {
                    d[i] = Math.min(d[i], d[i + verts] + 10);
                    if (x < verts - 1) {
                        d[i] = Math.min(d[i], d[i + verts + 1] + 14);
                    }
                    if (x > 0) {
                        d[i] = Math.min(d[i], d[i + verts - 1] + 14);
                    }
                }
            }
        }
        for (int i = 0; i < n; i++) {
            d[i] = (d[i] + 5) / 10;
        }
        return d;
    }

    private static float smooth(float t) {
        float c = Math.max(0f, Math.min(1f, t));
        return c * c * (3f - 2f * c);
    }
}
