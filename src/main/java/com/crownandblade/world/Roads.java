package com.crownandblade.world;

import java.util.ArrayList;
import java.util.List;
import java.util.PriorityQueue;

/**
 * The roads between the villages of a region, laid when the region is first
 * made.
 *
 * Every village is joined to its neighbours the way people would have worn
 * the way over generations: round the steep ground rather than over it, over
 * a river only where it can be forded, and along an existing road wherever one
 * already goes the right way - so the roads gather into trunks that branch off
 * to the villages instead of a tangle of straight lines.
 *
 * A road is wear in {@link Tracks} that never grows over. It shows on the
 * ground, walkers go faster on it, and routes prefer it.
 */
public final class Roads {

    /** Steepness penalty: rising one unit costs this many units of level road. */
    private static final float CLIMB = 6f;
    /** How much dearer the deepest bog is to lay a road through. */
    private static final float BOG = 3f;
    /** Following an existing road costs this share of fresh ground. */
    private static final float ALONG_ROAD = 0.45f;
    /** Villages farther apart than this are not joined directly. */
    private static final float MAX_LINK = 220f;

    private Roads() {
    }

    /** Joins the villages of a region with roads. */
    public static int lay(BattleMap map, Pathfinder paths, List<Settlement> villages) {
        List<Settlement> live = new ArrayList<>();
        for (Settlement s : villages) {
            if (paths.componentAt(s.x, s.z) > 0) {
                live.add(s);
            }
        }
        // A spanning tree of the shortest links, so every village is on the
        // network, then a few extra links where two neighbours are close
        // but the tree took the long way round between them.
        List<int[]> links = new ArrayList<>();
        int n = live.size();
        boolean[] in = new boolean[n];
        if (n > 0) {
            in[0] = true;
        }
        for (int added = 1; added < n; added++) {
            int bi = -1, bj = -1;
            float best = Float.MAX_VALUE;
            for (int i = 0; i < n; i++) {
                if (!in[i]) {
                    continue;
                }
                for (int j = 0; j < n; j++) {
                    if (in[j] || !sameLand(paths, live.get(i), live.get(j))) {
                        continue;
                    }
                    float d = distance(live.get(i), live.get(j));
                    if (d < best && d < MAX_LINK) {
                        best = d;
                        bi = i;
                        bj = j;
                    }
                }
            }
            if (bj < 0) {
                // The rest are on another island or too far: start a new tree.
                for (int j = 0; j < n; j++) {
                    if (!in[j]) {
                        in[j] = true;
                        break;
                    }
                }
                continue;
            }
            in[bj] = true;
            links.add(new int[]{bi, bj});
        }
        for (int i = 0; i < n; i++) {
            int second = -1;
            float d1 = Float.MAX_VALUE, d2 = Float.MAX_VALUE;
            int first = -1;
            for (int j = 0; j < n; j++) {
                if (j == i || !sameLand(paths, live.get(i), live.get(j))) {
                    continue;
                }
                float d = distance(live.get(i), live.get(j));
                if (d < d1) {
                    d2 = d1;
                    second = first;
                    d1 = d;
                    first = j;
                } else if (d < d2) {
                    d2 = d;
                    second = j;
                }
            }
            if (second >= 0 && d2 < d1 * 1.4f && d2 < MAX_LINK * 0.6f && !linked(links, i, second)) {
                links.add(new int[]{i, second});
            }
        }
        // Shortest first: the trunks the later roads then join onto.
        links.sort((a, b) -> Float.compare(distance(live.get(a[0]), live.get(a[1])),
                distance(live.get(b[0]), live.get(b[1]))));
        int laid = 0;
        for (int[] l : links) {
            if (connect(map, paths, live.get(l[0]), live.get(l[1]))) {
                laid++;
            }
        }
        return laid;
    }

    /**
     * Carries a road over a new bridge: from the village that built it to
     * the deck, over the deck, and on to the nearest village on the far bank.
     *
     * @param site the bridge: {x, z, across-x, across-z, half-length}
     * @return the village the road reaches, or null when none was laid
     */
    public static Settlement connectAcross(BattleMap map, Pathfinder paths, Settlement from,
                                           float[] site, List<Settlement> villages) {
        float reach = site[4] + 3f;
        float ex = site[0] + site[2] * reach, ez = site[1] + site[3] * reach;
        float fx = site[0] - site[2] * reach, fz = site[1] - site[3] * reach;
        if (Math.hypot(ex - from.x, ez - from.z) > Math.hypot(fx - from.x, fz - from.z)) {
            float tx = ex, tz = ez;
            ex = fx;
            ez = fz;
            fx = tx;
            fz = tz;
        }
        Settlement best = null;
        float bestD = MAX_LINK;
        for (Settlement s : villages) {
            if (s == from || !map.riverBetween(from.x, from.z, s.x, s.z)) {
                continue;
            }
            float d = (float) Math.hypot(s.x - fx, s.z - fz);
            if (d < bestD) {
                bestD = d;
                best = s;
            }
        }
        List<float[]> near = search(map, paths, from.x, from.z, ex, ez);
        List<float[]> far = best == null ? null : search(map, paths, fx, fz, best.x, best.z);
        if (near == null) {
            return null;
        }
        // With no village over there the bridge still leads somewhere - to
        // the fields and woods - so the road runs to it and over it.
        lay(map, smooth(smooth(near)));
        map.tracks().layRoad(ex, ez, fx, fz);
        if (far != null) {
            lay(map, smooth(smooth(far)));
        } else {
            best = null;
        }
        paths.setRoads(map.tracks());
        return best;
    }

    // ----------------------------------------------------------- causeways

    /** Bog deep enough that a causeway is laid over it. */
    public static final float CAUSEWAY_BOG = 0.25f;

    /**
     * The way a causeway would take from a village to a neighbour: the road
     * between them, where it runs through a fen - a road is laid round a bog
     * if at all possible, but sometimes there is no way round, and then it is
     * a track through the mud. Only the village nearer the bog lays it.
     *
     * @return {smoothed way, length of it over bog}, or null when the way is dry
     */
    public static Object[] causewayRoute(BattleMap map, Pathfinder paths, Settlement a, Settlement b) {
        List<float[]> found = search(map, paths, a.x, a.z, b.x, b.z, BOG);
        if (found == null) {
            return null;
        }
        List<float[]> way = smooth(smooth(found));
        float bog = 0f, sx = 0f, sz = 0f;
        for (int k = 1; k < way.size(); k++) {
            float[] p = way.get(k - 1), q = way.get(k);
            float mx = (p[0] + q[0]) * 0.5f, mz = (p[1] + q[1]) * 0.5f;
            if (map.marshAt(mx, mz) > CAUSEWAY_BOG) {
                float len = (float) Math.hypot(q[0] - p[0], q[1] - p[1]);
                bog += len;
                sx += mx * len;
                sz += mz * len;
            }
        }
        if (bog < 5f) {
            return null;
        }
        sx /= bog;
        sz /= bog;
        if (Math.hypot(sx - a.x, sz - a.z) > Math.hypot(sx - b.x, sz - b.z)) {
            return null;
        }
        return new Object[]{way, bog};
    }

    /**
     * Lays a causeway: the road along the way, and over the bog a log road
     * on firm fill that the map keeps as dry ground.
     *
     * @return the stretches over the bog, each {x0, z0, x1, z1, ...}
     */
    public static List<float[]> layCauseway(BattleMap map, Pathfinder paths, List<float[]> way) {
        // The bog stretches first, while the map still shows them as bog.
        List<float[]> spans = spans(map, way);
        lay(map, way);
        for (float[] sp : spans) {
            map.buildCauseway(sp);
        }
        paths.setRoads(map.tracks());
        return spans;
    }

    /** The stretches of a way that run through bog, a step of firm ground at either end: each {x0, z0, x1, z1, ...}. */
    public static List<float[]> spans(BattleMap map, List<float[]> way) {
        List<float[]> spans = new ArrayList<>();
        List<Float> run = new ArrayList<>();
        for (int k = 0; k < way.size(); k++) {
            float[] p = way.get(k);
            boolean wet = map.marshAt(p[0], p[1]) > CAUSEWAY_BOG * 0.6f;
            if (wet) {
                if (run.isEmpty() && k > 0) {
                    run.add(way.get(k - 1)[0]);
                    run.add(way.get(k - 1)[1]);
                }
                run.add(p[0]);
                run.add(p[1]);
            } else if (!run.isEmpty()) {
                run.add(p[0]);
                run.add(p[1]);
                spans.add(toArray(run));
                run.clear();
            }
        }
        if (!run.isEmpty()) {
            spans.add(toArray(run));
        }
        spans.removeIf(sp -> sp.length < 6);
        return spans;
    }

    private static float[] toArray(List<Float> run) {
        float[] out = new float[run.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = run.get(i);
        }
        return out;
    }

    private static float length(List<float[]> way) {
        float len = 0f;
        for (int k = 1; k < way.size(); k++) {
            len += (float) Math.hypot(way.get(k)[0] - way.get(k - 1)[0], way.get(k)[1] - way.get(k - 1)[1]);
        }
        return len;
    }

    private static void lay(BattleMap map, List<float[]> way) {
        Tracks tracks = map.tracks();
        for (int k = 1; k < way.size(); k++) {
            float[] p = way.get(k - 1), q = way.get(k);
            tracks.layRoad(p[0], p[1], q[0], q[1]);
        }
    }

    /** Finds and lays one road. False when no way was found. */
    static boolean connect(BattleMap map, Pathfinder paths, Settlement a, Settlement b) {
        List<float[]> way = search(map, paths, a.x, a.z, b.x, b.z);
        if (way == null) {
            return false;
        }
        lay(map, smooth(smooth(way)));
        paths.setRoads(map.tracks());
        return true;
    }

    private static List<float[]> search(BattleMap map, Pathfinder paths,
                                        float sx, float sz, float gx, float gz) {
        return search(map, paths, sx, sz, gx, gz, BOG);
    }

    private static List<float[]> search(BattleMap map, Pathfinder paths,
                                        float sx, float sz, float gx, float gz, float bogCost) {
        final int cell = Pathfinder.CELL;
        final int size = (BattleMap.VERTS - 1) / cell;
        int scx = clamp((int) (sx / cell), size), scz = clamp((int) (sz / cell), size);
        int gcx = clamp((int) (gx / cell), size), gcz = clamp((int) (gz / cell), size);
        int start = scz * size + scx, goal = gcz * size + gcx;
        float[] cost = new float[size * size];
        int[] from = new int[size * size];
        java.util.Arrays.fill(cost, Float.MAX_VALUE);
        cost[start] = 0f;
        from[start] = -1;
        boolean[] open = new boolean[size * size];
        float[] elev = new float[size * size];
        for (int cz = 0; cz < size; cz++) {
            for (int cx = 0; cx < size; cx++) {
                float x = cx * cell + cell * 0.5f, z = cz * cell + cell * 0.5f;
                int i = cz * size + cx;
                open[i] = paths.openAt(x, z);
                elev[i] = map.elevationAt(x, z);
            }
        }
        // The village squares themselves are always passable, whatever the
        // grid made of a well or a wall there.
        open[start] = true;
        open[goal] = true;
        Tracks tracks = map.tracks();
        PriorityQueue<float[]> queue = new PriorityQueue<>((p, q) -> Float.compare(p[0], q[0]));
        queue.add(new float[]{0f, start});
        int expanded = 0;
        while (!queue.isEmpty() && expanded < 60000) {
            float[] head = queue.poll();
            int c = (int) head[1];
            if (c == goal) {
                break;
            }
            expanded++;
            int cx = c % size, cz = c / size;
            for (int d = 0; d < 8; d++) {
                int nx = cx + DX[d], nz = cz + DZ[d];
                if (nx < 0 || nz < 0 || nx >= size || nz >= size) {
                    continue;
                }
                int nIdx = nz * size + nx;
                if (!open[nIdx] || (d >= 4 && (!open[cz * size + nx] || !open[nz * size + cx]))) {
                    continue;
                }
                float step = (d >= 4 ? 1.4142f : 1f) * cell;
                float rise = Math.abs(elev[nIdx] - elev[c]);
                float x = nx * cell + cell * 0.5f, z = nz * cell + cell * 0.5f;
                float onRoad = tracks.roadAt(x, z) >= Tracks.ROAD_CROWN ? ALONG_ROAD : 1f;
                // Round a fen if at all possible: a causeway is a last resort.
                float bog = 1f + map.marshAt(x, z) * bogCost;
                float nc = cost[c] + (step + rise * CLIMB) * onRoad * bog;
                if (nc >= cost[nIdx]) {
                    continue;
                }
                cost[nIdx] = nc;
                from[nIdx] = c;
                float h = (float) Math.hypot(nx - gcx, nz - gcz) * cell * ALONG_ROAD;
                queue.add(new float[]{nc + h, nIdx});
            }
        }
        if (cost[goal] == Float.MAX_VALUE) {
            return null;
        }
        List<float[]> way = new ArrayList<>();
        way.add(new float[]{gx, gz});
        for (int c = from[goal]; c >= 0 && c != start; c = from[c]) {
            way.add(0, new float[]{(c % size) * cell + cell * 0.5f, (c / size) * cell + cell * 0.5f});
        }
        way.add(0, new float[]{sx, sz});
        return way;
    }

    /** One pass of corner cutting, so a road bends instead of zig-zagging along the grid. */
    private static List<float[]> smooth(List<float[]> way) {
        if (way.size() < 3) {
            return way;
        }
        List<float[]> out = new ArrayList<>();
        out.add(way.get(0));
        for (int k = 0; k < way.size() - 1; k++) {
            float[] p = way.get(k), q = way.get(k + 1);
            out.add(new float[]{p[0] * 0.75f + q[0] * 0.25f, p[1] * 0.75f + q[1] * 0.25f});
            out.add(new float[]{p[0] * 0.25f + q[0] * 0.75f, p[1] * 0.25f + q[1] * 0.75f});
        }
        out.add(way.get(way.size() - 1));
        return out;
    }

    private static final int[] DX = {1, -1, 0, 0, 1, 1, -1, -1};
    private static final int[] DZ = {0, 0, 1, -1, 1, -1, 1, -1};

    private static int clamp(int v, int size) {
        return Math.max(0, Math.min(size - 1, v));
    }

    private static boolean sameLand(Pathfinder paths, Settlement a, Settlement b) {
        return paths.componentAt(a.x, a.z) == paths.componentAt(b.x, b.z);
    }

    private static boolean linked(List<int[]> links, int i, int j) {
        for (int[] l : links) {
            if ((l[0] == i && l[1] == j) || (l[0] == j && l[1] == i)) {
                return true;
            }
        }
        return false;
    }

    private static float distance(Settlement a, Settlement b) {
        return (float) Math.hypot(a.x - b.x, a.z - b.z);
    }
}
