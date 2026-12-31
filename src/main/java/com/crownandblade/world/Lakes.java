package com.crownandblade.world;

import java.util.ArrayList;
import java.util.List;
import java.util.PriorityQueue;

/**
 * Lakes in the hollows of the land.
 *
 * Every hollow with no way out fills with water up to its lowest rim -
 * the standard "priority flood". Most hollows are shallow dents in the
 * noise and stay dry; the few that are both deep and wide become lakes, with
 * their water at their own level like the rivers, a flat bottom a man's
 * height or so under it, and a reed-fringed shore. Fish, a shore for the
 * fishermen, and one more thing an army has to march round.
 */
final class Lakes {

    /** A lake must hold water this deep, in elevation units, somewhere. */
    private static final float MIN_DEPTH = 1.2f;
    /** And cover at least this many vertices. */
    private static final int MIN_AREA = 220;
    /** No more lakes than this in a region. */
    private static final int MAX_LAKES = 2;
    /** A lake keeps at least this many vertices from the sea. */
    private static final int INLAND = 14;
    /** Depth of a lake's flat bed under its surface, in elevation units. */
    private static final float BED = 1.4f;

    private Lakes() {
    }

    /** One lake: its middle and its size in vertices. */
    static final class Lake implements java.io.Serializable {
        private static final long serialVersionUID = 1L;
        final float x, z;
        final int area;
        final String name;
        /** The vertices under its water. */
        final int[] cells;

        Lake(float x, float z, int area, String name, int[] cells) {
            this.x = x;
            this.z = z;
            this.area = area;
            this.name = name;
            this.cells = cells;
        }
    }

    /**
     * Fills the deep hollows. Lake water goes into {@code depth} (the same
     * array as river water), and the bed is levelled in {@code height}.
     */
    static List<Lake> fill(float[] height, float[] depth, int verts, float waterLine, float relief, long seed,
                           List<Shelves.Shelf> dry) {
        int n = verts * verts;
        float[] filled = new float[n];
        boolean[] done = new boolean[n];
        PriorityQueue<long[]> queue = new PriorityQueue<>((a, b) -> Float.compare(
                Float.intBitsToFloat((int) a[0]), Float.intBitsToFloat((int) b[0])));
        // Water escapes over the map's edge, into the sea, and down a river -
        // and off the level ground of a village, which is never a lake's bed.
        for (int i = 0; i < n; i++) {
            int x = i % verts, z = i / verts;
            boolean edge = x == 0 || z == 0 || x == verts - 1 || z == verts - 1;
            if (edge || height[i] < waterLine || depth[i] > 0.3f || Shelves.on(dry, x, z)) {
                filled[i] = height[i];
                done[i] = true;
                queue.add(new long[]{Float.floatToIntBits(height[i]), i});
            }
        }
        while (!queue.isEmpty()) {
            long[] head = queue.poll();
            int i = (int) head[1];
            int x = i % verts, z = i / verts;
            for (int k = 0; k < 4; k++) {
                int nx = x + (k == 0 ? 1 : k == 1 ? -1 : 0), nz = z + (k == 2 ? 1 : k == 3 ? -1 : 0);
                if (nx < 0 || nz < 0 || nx >= verts || nz >= verts) {
                    continue;
                }
                int j = nz * verts + nx;
                if (done[j]) {
                    continue;
                }
                done[j] = true;
                filled[j] = Math.max(height[j], filled[i]);
                queue.add(new long[]{Float.floatToIntBits(filled[j]), j});
            }
        }

        // Group the flooded hollows and keep the big deep ones.
        int[] label = new int[n];
        List<int[]> members = new ArrayList<>();
        List<float[]> stats = new ArrayList<>();
        int[] stack = new int[n];
        for (int i = 0; i < n; i++) {
            if (label[i] != 0 || (filled[i] - height[i]) * relief < 0.05f) {
                continue;
            }
            int id = members.size() + 1;
            int top = 0, count = 0;
            stack[top++] = i;
            label[i] = id;
            float deepest = 0f, sx = 0f, sz = 0f;
            List<Integer> cells = new ArrayList<>();
            while (top > 0) {
                int c = stack[--top];
                cells.add(c);
                count++;
                int x = c % verts, z = c / verts;
                sx += x;
                sz += z;
                deepest = Math.max(deepest, (filled[c] - height[c]) * relief);
                for (int k = 0; k < 4; k++) {
                    int nx = x + (k == 0 ? 1 : k == 1 ? -1 : 0), nz = z + (k == 2 ? 1 : k == 3 ? -1 : 0);
                    if (nx < 0 || nz < 0 || nx >= verts || nz >= verts) {
                        continue;
                    }
                    int j = nz * verts + nx;
                    if (label[j] == 0 && (filled[j] - height[j]) * relief >= 0.05f) {
                        label[j] = id;
                        stack[top++] = j;
                    }
                }
            }
            int[] arr = new int[cells.size()];
            for (int k = 0; k < arr.length; k++) {
                arr[k] = cells.get(k);
            }
            members.add(arr);
            stats.add(new float[]{deepest, count, sx / count, sz / count});
        }
        // Hollows right behind the beach are lagoons and salt flats, not
        // lakes: a lake keeps well inland.
        int[] seaDist = new int[n];
        java.util.Arrays.fill(seaDist, Integer.MAX_VALUE);
        java.util.ArrayDeque<Integer> bfs = new java.util.ArrayDeque<>();
        for (int i = 0; i < n; i++) {
            if (height[i] < waterLine) {
                seaDist[i] = 0;
                bfs.add(i);
            }
        }
        while (!bfs.isEmpty()) {
            int c = bfs.poll();
            if (seaDist[c] >= INLAND) {
                continue;
            }
            int x = c % verts, z = c / verts;
            for (int k = 0; k < 4; k++) {
                int nx = x + (k == 0 ? 1 : k == 1 ? -1 : 0), nz = z + (k == 2 ? 1 : k == 3 ? -1 : 0);
                if (nx < 0 || nz < 0 || nx >= verts || nz >= verts) {
                    continue;
                }
                int j = nz * verts + nx;
                if (seaDist[j] > seaDist[c] + 1) {
                    seaDist[j] = seaDist[c] + 1;
                    bfs.add(j);
                }
            }
        }
        List<Integer> order = new ArrayList<>();
        for (int k = 0; k < members.size(); k++) {
            float[] st = stats.get(k);
            if (st[0] < MIN_DEPTH || st[1] < MIN_AREA) {
                continue;
            }
            boolean inland = true;
            for (int c : members.get(k)) {
                int x = c % verts, z = c / verts;
                if (seaDist[c] < INLAND || x < 8 || z < 8 || x > verts - 9 || z > verts - 9) {
                    inland = false;
                    break;
                }
            }
            if (inland) {
                order.add(k);
            }
        }
        order.sort((a, b) -> Float.compare(stats.get(b)[1], stats.get(a)[1]));
        java.util.Random rng = new java.util.Random(seed ^ 0x4C414B45L);
        List<Lake> lakes = new ArrayList<>();
        // Not every region has as many as it could: one, sometimes two.
        int want = rng.nextFloat() < 0.45f ? MAX_LAKES : 1;
        for (int k = 0; k < Math.min(want, order.size()); k++) {
            int[] cells = members.get(order.get(k));
            for (int c : cells) {
                float d = (filled[c] - height[c]) * relief;
                if (d > BED) {
                    // A flat bed: the lake reads as water, not a bowl.
                    height[c] = filled[c] - BED / relief;
                    d = BED;
                }
                depth[c] = Math.max(depth[c], d);
            }
            float[] st = stats.get(order.get(k));
            lakes.add(new Lake(st[2], st[3], (int) st[1], Names.river(rng), cells));
        }
        return lakes;
    }
}
