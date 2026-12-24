package com.crownandblade.world;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Routes around water for anyone travelling further than a stone's throw.
 *
 * A coarse grid - four world units a cell - is enough: armies are not
 * threading corridors, they are going round lakes and along coasts. A* finds
 * the cell path, then the path is pulled taut by skipping every waypoint the
 * walker can see past, so a march across open country is still one straight
 * line and only bends where the land does.
 *
 * When the goal cannot be reached at all - an island, the far shore of the
 * sea - the route ends at the closest reachable cell instead of failing, so an
 * order always produces the most sensible walk there is.
 */
public final class Pathfinder implements java.io.Serializable {
    private static final long serialVersionUID = 1L;


    public static final int CELL = 4;

    private final BattleMap map;
    private final int size;
    private final boolean[] open;

    // Scratch, reused between searches.
    private final float[] cost;
    private final int[] from;
    private final int[] stamp;
    private int search;

    public Pathfinder(BattleMap map) {
        this.map = map;
        this.size = (BattleMap.VERTS - 1) / CELL;
        this.open = new boolean[size * size];
        for (int cz = 0; cz < size; cz++) {
            for (int cx = 0; cx < size; cx++) {
                open[cz * size + cx] = walkable(cx, cz);
            }
        }
        cost = new float[size * size];
        from = new int[size * size];
        stamp = new int[size * size];
        label = new int[size * size];
        labelComponents();
    }

    /**
     * Looks at the ground again after it changed - a bridge laid, say - and
     * re-labels the land masses, so routes start using it at once.
     */
    public void refresh() {
        stepCost = null;
        for (int cz = 0; cz < size; cz++) {
            for (int cx = 0; cx < size; cx++) {
                open[cz * size + cx] = walkable(cx, cz);
            }
        }
        java.util.Arrays.fill(label, 0);
        labelComponents();
    }

    /**
     * Re-reads only the cells round one spot - a bridge built or burnt -
     * instead of the whole map; the land masses are relabelled, which is
     * cheap, since a bridge can join two of them.
     */
    public void refresh(float x, float z, float radius) {
        stepCost = null;
        bogCost = null;
        int x0 = Math.max(0, (int) ((x - radius) / CELL)), x1 = Math.min(size - 1, (int) ((x + radius) / CELL));
        int z0 = Math.max(0, (int) ((z - radius) / CELL)), z1 = Math.min(size - 1, (int) ((z + radius) / CELL));
        for (int cz = z0; cz <= z1; cz++) {
            for (int cx = x0; cx <= x1; cx++) {
                open[cz * size + cx] = walkable(cx, cz);
            }
        }
        java.util.Arrays.fill(label, 0);
        labelComponents();
    }

    // ---------------------------------------------------------- components

    /** Connected land masses: 0 for water, otherwise a component number. */
    private final int[] label;
    private int mainComponent;

    private void labelComponents() {
        int next = 0;
        int bestSize = 0;
        int[] queue = new int[size * size];
        for (int i = 0; i < label.length; i++) {
            if (!open[i] || label[i] != 0) {
                continue;
            }
            next++;
            int head = 0, tail = 0;
            queue[tail++] = i;
            label[i] = next;
            while (head < tail) {
                int c = queue[head++];
                int cx = c % size, cz = c / size;
                for (int d = 0; d < 8; d++) {
                    int nx = cx + DX[d], nz = cz + DZ[d];
                    if (nx < 0 || nz < 0 || nx >= size || nz >= size) {
                        continue;
                    }
                    int n = nz * size + nx;
                    if (!open[n] || label[n] != 0) {
                        continue;
                    }
                    if (d >= 4 && (!open[cz * size + nx] || !open[nz * size + cx])) {
                        continue;
                    }
                    label[n] = next;
                    queue[tail++] = n;
                }
            }
            if (tail > bestSize) {
                bestSize = tail;
                mainComponent = next;
            }
        }
    }

    /** True when the cell under a point is itself walkable land. */
    public boolean openAt(float x, float z) {
        return open[cellOf(z) * size + cellOf(x)];
    }

    /**
     * Per cell, the share of a step's cost left on a road: the network the
     * villages wore is the way people go. Null without roads.
     */
    private float[] ease;
    /** The cheapest a step can be, so the estimate never overshoots. */
    private static final float ROAD_EASE = 0.72f;

    /**
     * Per cell, how much dearer a step is for the mire: 1 on firm ground, up
     * to twice as dear in deep bog - so routes skirt a fen unless going round
     * is much longer. Worked out on first use; old saves have none.
     */
    private transient float[] bogCost;

    private float bog(int cell) {
        long stamp = map.terrainStamp();
        float[] c = stepCost;
        if (c == null || stamp != costStamp) {
            c = buildStepCost();
            stepCost = c;
            costStamp = map.terrainStamp();
        }
        return c[cell];
    }

    /**
     * What a step costs in each cell for the ground itself: bog, wood,
     * flood, a drowned ford - all of which change only from day to day, so
     * they are worked out once for the whole grid instead of for every step
     * of every search. A road laid over the ground takes the drag away.
     */
    private float[] buildStepCost() {
        float[] b = bogCost;
        if (b == null) {
            b = new float[size * size];
            for (int cz = 0; cz < size; cz++) {
                for (int cx = 0; cx < size; cx++) {
                    float m = map.marshAt(cx * CELL + CELL * 0.5f, cz * CELL + CELL * 0.5f);
                    b[cz * size + cx] = 1f + m;
                }
            }
            bogCost = b;
        }
        float[] out = new float[size * size];
        for (int cell = 0; cell < out.length; cell++) {
            if (ease != null && ease[cell] <= ROAD_EASE + 1e-3f) {
                // A road through a fen with no causeway under it is a track
                // through the mud: better than the bog, worse than dry road.
                out[cell] = 1f + (b[cell] - 1f) * 0.5f;
                continue;
            }
            float cx = (cell % size) * CELL + CELL * 0.5f, cz = (cell / size) * CELL + CELL * 0.5f;
            float wood = map.coverAt(cx, cz);
            float cost = b[cell] * (1f + 0.3f * wood) * (1f + 2f * map.floodAt(cx, cz));
            // A drowned ford is as good as no ford: only the desperate try it.
            out[cell] = map.fordDrowned(cx, cz) ? cost * 6f : cost;
        }
        return out;
    }

    /** Ground cost per cell, and the state of the land it was worked out for. */
    private transient float[] stepCost;
    private transient long costStamp;

    /** Reads where the roads run, after they were laid or extended. */
    public void setRoads(Tracks tracks) {
        stepCost = null;
        if (!tracks.hasRoads()) {
            ease = null;
            return;
        }
        if (ease == null) {
            ease = new float[size * size];
        }
        for (int cz = 0; cz < size; cz++) {
            for (int cx = 0; cx < size; cx++) {
                float best = 0f;
                for (int k = 0; k < 4; k++) {
                    float x = cx * CELL + 1f + (k & 1) * 2f, z = cz * CELL + 1f + (k >> 1) * 2f;
                    best = Math.max(best, tracks.roadAt(x, z));
                }
                ease[cz * size + cx] = best >= Tracks.ROAD_CROWN ? ROAD_EASE : 1f - (1f - ROAD_EASE) * best * 0.5f;
            }
        }
    }

    /** The land mass a point belongs to, or 0 when it is water. */
    public int componentAt(float x, float z) {
        int c = nearestOpen(cellOf(x), cellOf(z));
        return c < 0 ? 0 : label[c];
    }

    /** The land mass armies live on: the one with the most villages. */
    public int mainComponent() {
        return mainComponent;
    }

    /**
     * Re-chooses the main land mass by where people live. The largest stretch
     * of land can be an empty moor while every village sits on the second
     * largest, and an army camped on the moor has nothing to march to.
     */
    public void preferPopulated(List<float[]> villages) {
        int[] counts = new int[label.length + 1];
        int best = mainComponent, bestCount = 0;
        for (float[] v : villages) {
            int c = componentAt(v[0], v[1]);
            if (c > 0) {
                counts[c]++;
                if (counts[c] > bestCount) {
                    bestCount = counts[c];
                    best = c;
                }
            }
        }
        if (bestCount > 0) {
            mainComponent = best;
        }
    }

    private boolean walkable(int cx, int cz) {
        int x0 = cx * CELL, z0 = cz * CELL;
        int dry = 0;
        for (int k = 0; k < 5; k++) {
            int x = x0 + (k == 0 ? CELL / 2 : (k & 1) * (CELL - 1));
            int z = z0 + (k == 0 ? CELL / 2 : ((k >> 1) & 1) * (CELL - 1));
            if (x < 1 || z < 1 || x >= BattleMap.VERTS - 2 || z >= BattleMap.VERTS - 2) {
                return false;
            }
            if (!map.isWater(x, z)) {
                dry++;
            }
        }
        return dry >= 4;
    }

    /**
     * Waypoints from a start to a goal, the goal itself last. Empty when the
     * start is the best one can do.
     */
    public List<float[]> route(float sx, float sz, float gx, float gz) {
        return route(sx, sz, gx, gz, null);
    }

    /** How long a way is, walked from (x, z). */
    static float length(float x, float z, List<float[]> way) {
        float sum = 0f;
        for (float[] w : way) {
            sum += (float) Math.hypot(w[0] - x, w[1] - z);
            x = w[0];
            z = w[1];
        }
        return sum;
    }

    /** How far round a place to be avoided a route keeps. */
    private static final float WIDE_BERTH = 11f;
    /** What a step through it costs: a very long way round is better. */
    private static final float SHUN = 400f;

    private static boolean shuns(float[] avoid, float x, float z) {
        return avoid != null && (x - avoid[0]) * (x - avoid[0]) + (z - avoid[1]) * (z - avoid[1])
                < WIDE_BERTH * WIDE_BERTH;
    }

    private static boolean passes(float[] avoid, float ax, float az, float bx, float bz) {
        if (avoid == null) {
            return false;
        }
        float t = Crossings.along(ax, az, bx, bz, avoid[0], avoid[1]);
        return shuns(avoid, ax + (bx - ax) * t, az + (bz - az) * t);
    }

    /** As above, going round the place {x, z} given unless there is no other way at all. */
    public List<float[]> route(float sx, float sz, float gx, float gz, float[] avoid) {
        List<float[]> out = new ArrayList<>();
        // A short walk goes straight; a long one looks for the road first.
        boolean longWay = ease != null && Math.hypot(gx - sx, gz - sz) > 60f;
        if (!longWay && clear(sx, sz, gx, gz) && !passes(avoid, sx, sz, gx, gz)) {
            out.add(new float[]{gx, gz});
            return out;
        }
        int start = nearestOpen(cellOf(sx), cellOf(sz));
        int goal = cellOf(gx) + cellOf(gz) * size;
        if (start < 0) {
            out.add(new float[]{gx, gz});
            return out;
        }
        int wanted = goal;
        if (!open[goal] || label[goal] != label[start]) {
            // The goal cannot be reached - in the water, or on another
            // shore. The search would flood the whole land mass before
            // settling for the cell nearest it; that cell can be found by
            // looking, and then searched for like any other goal.
            goal = nearestReachable(start, goal % size, goal / size);
        }
        search++;
        Heap queue = heap();
        queue.clear();
        cost[start] = 0f;
        from[start] = -1;
        stamp[start] = search;
        int gcx = goal % size, gcz = goal / size;
        queue.add(entry(heuristic(start, gcx, gcz), start));
        int best = start;
        float bestH = heuristic(start, gcx, gcz);
        int expanded = 0;
        while (!queue.isEmpty() && expanded < 40000) {
            int c = (int) (queue.poll() & CELL_MASK);
            expanded++;
            if (c == goal) {
                best = c;
                break;
            }
            float h = heuristic(c, gcx, gcz);
            if (h < bestH) {
                bestH = h;
                best = c;
            }
            int cx = c % size, cz = c / size;
            for (int d = 0; d < 8; d++) {
                int nx = cx + DX[d], nz = cz + DZ[d];
                if (nx < 0 || nz < 0 || nx >= size || nz >= size) {
                    continue;
                }
                int n = nz * size + nx;
                if (!open[n]) {
                    continue;
                }
                if (d >= 4 && (!open[cz * size + nx] || !open[nz * size + cx])) {
                    // No cutting corners across a shoreline.
                    continue;
                }
                float nc = cost[c] + (d >= 4 ? 1.4142f : 1f) * (ease == null ? 1f : ease[n]) * bog(n);
                if (avoid != null && shuns(avoid, centre(n)[0], centre(n)[1])) {
                    nc += SHUN;
                }
                if (stamp[n] == search && nc >= cost[n]) {
                    continue;
                }
                stamp[n] = search;
                cost[n] = nc;
                from[n] = c;
                queue.add(entry(nc + heuristic(n, gcx, gcz), n));
            }
        }
        List<float[]> cells = new ArrayList<>();
        for (int c = best; c >= 0; c = from[c]) {
            cells.add(0, centre(c));
            if (stamp[c] != search) {
                break;
            }
        }
        if (best == wanted) {
            cells.set(cells.size() - 1, new float[]{gx, gz});
        }
        // Pull the path taut - but not off a road it found: a stretch on the
        // road and a stretch across country are pulled straight separately.
        int[] runEnd = new int[cells.size()];
        for (int k = cells.size() - 1; k >= 0; k--) {
            boolean road = onRoad(cells.get(k));
            runEnd[k] = k + 1 < cells.size() && onRoad(cells.get(k + 1)) == road ? runEnd[k + 1] : k;
        }
        float px = sx, pz = sz;
        int i = 0;
        while (i < cells.size()) {
            int far = i;
            int reach = ease == null ? cells.size() - 1 : Math.min(cells.size() - 1, runEnd[i] + 1);
            if (onRoad(cells.get(i))) {
                // A road bends; a few cells at a time keeps to it.
                reach = Math.min(reach, i + 4);
            }
            for (int j = reach; j > i; j--) {
                if (clear(px, pz, cells.get(j)[0], cells.get(j)[1])
                        && !passes(avoid, px, pz, cells.get(j)[0], cells.get(j)[1])) {
                    far = j;
                    break;
                }
            }
            float[] w = cells.get(far);
            out.add(w);
            px = w[0];
            pz = w[1];
            i = far + 1;
        }
        return out;
    }

    /**
     * The cell on the start's land mass nearest a goal it cannot reach, by
     * the same estimate the search ranks cells with.
     */
    private int nearestReachable(int start, int gcx, int gcz) {
        int mass = label[start];
        int best = start;
        float bestH = heuristic(start, gcx, gcz);
        for (int c = 0; c < label.length; c++) {
            if (label[c] == mass) {
                float h = heuristic(c, gcx, gcz);
                if (h < bestH) {
                    bestH = h;
                    best = c;
                }
            }
        }
        return best;
    }

    private static final int[] DX = {1, -1, 0, 0, 1, 1, -1, -1};
    private static final int[] DZ = {0, 0, 1, -1, 1, -1, 1, -1};

    private float heuristic(int c, int gcx, int gcz) {
        float dx = Math.abs(c % size - gcx), dz = Math.abs(c / size - gcz);
        float h = Math.max(dx, dz) + 0.4142f * Math.min(dx, dz);
        return ease == null ? h : h * ROAD_EASE;
    }

    private boolean onRoad(float[] p) {
        return ease != null && ease[cellOf(p[1]) * size + cellOf(p[0])] <= ROAD_EASE + 1e-3f;
    }

    // --------------------------------------------------------------- heap

    /*
     * The open list. It used to be a PriorityQueue of two-element arrays,
     * one allocated per push and compared through a lambda - most of the
     * cost of a search. Now each entry is one long, the priority in the high
     * bits and the cell in the low ones, in a plain binary heap reused from
     * search to search: no allocation, and a comparison is a subtraction.
     */
    private static final int CELL_BITS = 16;
    private static final long CELL_MASK = (1L << CELL_BITS) - 1;
    private transient Heap heap;

    private Heap heap() {
        if (heap == null) {
            heap = new Heap();
        }
        return heap;
    }

    private static long entry(float priority, int cell) {
        return ((long) (priority * 1024f) << CELL_BITS) | cell;
    }

    /** A min-heap of longs. */
    private static final class Heap {

        private long[] items = new long[1024];
        private int count;

        void clear() {
            count = 0;
        }

        boolean isEmpty() {
            return count == 0;
        }

        void add(long v) {
            if (count == items.length) {
                items = java.util.Arrays.copyOf(items, count * 2);
            }
            int i = count++;
            while (i > 0) {
                int parent = (i - 1) >>> 1;
                long p = items[parent];
                if (p <= v) {
                    break;
                }
                items[i] = p;
                i = parent;
            }
            items[i] = v;
        }

        long poll() {
            long top = items[0];
            long last = items[--count];
            int i = 0;
            int half = count >>> 1;
            while (i < half) {
                int child = 2 * i + 1;
                long c = items[child];
                int right = child + 1;
                if (right < count && items[right] < c) {
                    child = right;
                    c = items[right];
                }
                if (last <= c) {
                    break;
                }
                items[i] = c;
                i = child;
            }
            items[i] = last;
            return top;
        }
    }

    private int cellOf(float v) {
        return Math.max(0, Math.min(size - 1, (int) (v / CELL)));
    }

    private float[] centre(int c) {
        return new float[]{(c % size) * CELL + CELL * 0.5f, (c / size) * CELL + CELL * 0.5f};
    }

    private int nearestOpen(int cx, int cz) {
        for (int r = 0; r < 12; r++) {
            for (int dz = -r; dz <= r; dz++) {
                for (int dx = -r; dx <= r; dx++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) {
                        continue;
                    }
                    int x = cx + dx, z = cz + dz;
                    if (x >= 0 && z >= 0 && x < size && z < size && open[z * size + x]) {
                        return z * size + x;
                    }
                }
            }
        }
        return -1;
    }

    /**
     * True when a straight walk between two points stays on dry land, with a
     * little room to either side - a line that grazes a shore is one a walker
     * nudged half a step off course will not manage.
     */
    public boolean clear(float ax, float az, float bx, float bz) {
        float dx = bx - ax, dz = bz - az;
        float len = (float) Math.sqrt(dx * dx + dz * dz);
        if (len < 1e-4f) {
            return true;
        }
        float px = -dz / len * 0.9f, pz = dx / len * 0.9f;
        int steps = Math.max(1, (int) (len / 0.8f));
        for (int i = 1; i <= steps; i++) {
            float t = i / (float) steps;
            float x = ax + dx * t, z = az + dz * t;
            if (!Unit.passable(map, x, z, false)
                    || !Unit.passable(map, x + px, z + pz, false)
                    || !Unit.passable(map, x - px, z - pz, false)) {
                return false;
            }
        }
        return true;
    }

    /** For tests and the curious: how much of the region can be walked. */
    public float openShare() {
        int n = 0;
        for (boolean b : open) {
            if (b) {
                n++;
            }
        }
        return n / (float) open.length;
    }

    @Override
    public String toString() {
        return "Pathfinder[" + size + "x" + size + ", open " + Arrays.hashCode(open) + "]";
    }
}
