package com.crownandblade.world;

import java.util.ArrayList;
import java.util.List;

/**
 * Ground that people have taken over: squares, yards, fields and roads.
 *
 * One mask serves two consumers that would otherwise disagree. Vegetation asks
 * it where not to grow; the terrain mesh asks it what colour the ground is.
 * Keeping them on the same answer is the whole point - a road drawn on the
 * terrain with trees still standing in it looks like a bug, and a cleared strip
 * with no visible road looks like one too.
 *
 * Roads connect each village to its nearest neighbour, and only where the
 * straight line stays on land. There are no bridges yet, so a village across a
 * bay simply has no road to it - which is honest, and will matter once armies
 * march.
 */
public final class VillageMask implements java.io.Serializable {
    private static final long serialVersionUID = 1L;


    /**
     * Radius of the paved square, in world units.
     */
    private static final float PLAZA = 7.5f;

    /**
     * Cleared ground around each house.
     */
    private static final float YARD = 4.5f;

    /**
     * Half width of a road.
     */
    private static final float ROAD = 2.2f;

    /**
     * Extra ring beyond a feature where growth is merely thinned.
     */
    private static final float FADE = 4f;

    private static final class Disc implements java.io.Serializable {
        private static final long serialVersionUID = 1L;


        float x, z, radius;
        boolean paved;
    }

    private static final class Segment implements java.io.Serializable {
        private static final long serialVersionUID = 1L;


        float x0, z0, x1, z1;
    }

    /**
     * An oriented rectangle of tilled ground.
     */
    private static final class Plot implements java.io.Serializable {
        private static final long serialVersionUID = 1L;


        float x, z, cos, sin, halfWidth, halfDepth;
    }

    private final List<Disc> discs = new ArrayList<>();
    private final List<Segment> roads = new ArrayList<>();
    private final List<Plot> plots = new ArrayList<>();

    // ------------------------------------------------------------ index

    /** World units per index cell. */
    private static final int CELL = 16;
    /** How far past its own edge any query can feel a feature. */
    private static final float REACH = FADE + 1f;

    /**
     * Which features can touch each cell of the map. The ground painter asks
     * three questions of every one of four million texels; walking every
     * house yard, road and field for each was most of a region's load time.
     */
    private static final class Index {
        final int dim;
        final Disc[][] discs;
        final Segment[][] roads;
        final Plot[][] plots;

        Index(int dim) {
            this.dim = dim;
            discs = new Disc[dim * dim][];
            roads = new Segment[dim * dim][];
            plots = new Plot[dim * dim][];
        }
    }

    private transient volatile Index index;

    private Index index() {
        Index i = index;
        if (i == null) {
            i = buildIndex();
            index = i;
        }
        return i;
    }

    private Index buildIndex() {
        int dim = WorldMap.BATTLE_CELLS / CELL + 1;
        List<List<Disc>> d = buckets(dim);
        List<List<Segment>> r = buckets(dim);
        List<List<Plot>> p = buckets(dim);
        for (Disc disc : discs) {
            float e = disc.radius + REACH;
            file(d, dim, disc, disc.x - e, disc.z - e, disc.x + e, disc.z + e);
        }
        for (Segment seg : roads) {
            float e = ROAD + REACH;
            file(r, dim, seg, Math.min(seg.x0, seg.x1) - e, Math.min(seg.z0, seg.z1) - e,
                    Math.max(seg.x0, seg.x1) + e, Math.max(seg.z0, seg.z1) + e);
        }
        for (Plot plot : plots) {
            float e = (float) Math.sqrt(plot.halfWidth * plot.halfWidth + plot.halfDepth * plot.halfDepth) + REACH;
            file(p, dim, plot, plot.x - e, plot.z - e, plot.x + e, plot.z + e);
        }
        Index i = new Index(dim);
        for (int c = 0; c < dim * dim; c++) {
            i.discs[c] = d.get(c).toArray(new Disc[0]);
            i.roads[c] = r.get(c).toArray(new Segment[0]);
            i.plots[c] = p.get(c).toArray(new Plot[0]);
        }
        return i;
    }

    private static <T> List<List<T>> buckets(int dim) {
        List<List<T>> b = new ArrayList<>(dim * dim);
        for (int c = 0; c < dim * dim; c++) {
            b.add(new ArrayList<>(2));
        }
        return b;
    }

    private static <T> void file(List<List<T>> b, int dim, T item, float x0, float z0, float x1, float z1) {
        int cx0 = cellOf(x0, dim), cz0 = cellOf(z0, dim), cx1 = cellOf(x1, dim), cz1 = cellOf(z1, dim);
        for (int cz = cz0; cz <= cz1; cz++) {
            for (int cx = cx0; cx <= cx1; cx++) {
                b.get(cz * dim + cx).add(item);
            }
        }
    }

    private static int cellOf(float v, int dim) {
        int c = (int) Math.floor(v / CELL);
        return c < 0 ? 0 : (c >= dim ? dim - 1 : c);
    }

    private int cellAt(float x, float z) {
        int dim = index().dim;
        return cellOf(z, dim) * dim + cellOf(x, dim);
    }

    public VillageMask(BattleMap map, List<Settlement> settlements) {
        for (Settlement s : settlements) {
            add(s.x, s.z, PLAZA, true);
            for (Settlement.House h : s.houses) {
                add(h.x, h.z, YARD, false);
            }
            for (Settlement.Field f : s.fields) {
                Plot p = new Plot();
                p.x = f.x;
                p.z = f.z;
                p.cos = (float) Math.cos(f.angle);
                p.sin = (float) Math.sin(f.angle);
                p.halfWidth = f.halfWidth;
                p.halfDepth = f.halfDepth;
                plots.add(p);
            }
        }
        connect(map, settlements);
    }

    /**
     * Links every village to its nearest neighbour that it can reach dry.
     */
    private void connect(BattleMap map, List<Settlement> settlements) {
        for (int i = 0; i < settlements.size(); i++) {
            Settlement a = settlements.get(i);
            Settlement best = null;
            float bestDistance = Float.MAX_VALUE;
            for (int j = 0; j < settlements.size(); j++) {
                if (i == j) {
                    continue;
                }
                Settlement b = settlements.get(j);
                float d = (a.x - b.x) * (a.x - b.x) + (a.z - b.z) * (a.z - b.z);
                if (d < bestDistance) {
                    bestDistance = d;
                    best = b;
                }
            }
            if (best == null || !dryPath(map, a.x, a.z, best.x, best.z)) {
                continue;
            }
            Segment s = new Segment();
            s.x0 = a.x;
            s.z0 = a.z;
            s.x1 = best.x;
            s.z1 = best.z;
            roads.add(s);
        }
    }

    private static boolean dryPath(BattleMap map, float x0, float z0, float x1, float z1) {
        float dx = x1 - x0;
        float dz = z1 - z0;
        int steps = (int) (Math.sqrt(dx * dx + dz * dz) / 2f) + 1;
        for (int i = 0; i <= steps; i++) {
            float t = i / (float) steps;
            int ix = Math.round(x0 + dx * t);
            int iz = Math.round(z0 + dz * t);
            int max = BattleMap.VERTS - 1;
            if (ix < 0 || iz < 0 || ix > max || iz > max || map.isWater(ix, iz)) {
                return false;
            }
        }
        return true;
    }

    private void add(float x, float z, float radius, boolean paved) {
        Disc d = new Disc();
        d.x = x;
        d.z = z;
        d.radius = radius;
        d.paved = paved;
        discs.add(d);
    }

    /**
     * How thoroughly the ground here is taken: 1 inside a feature, fading to 0
     * over the next few units. Vegetation multiplies its chances by what is
     * left over.
     */
    public float cleared(float x, float z) {
        Index ix = index();
        int c = cellAt(x, z);
        float best = 0f;
        for (Disc d : ix.discs[c]) {
            float distance = (float) Math.sqrt((d.x - x) * (d.x - x) + (d.z - z) * (d.z - z));
            best = Math.max(best, falloff(distance, d.radius));
            if (best >= 1f) {
                return 1f;
            }
        }
        for (Segment s : ix.roads[c]) {
            best = Math.max(best, falloff(distanceToSegment(x, z, s), ROAD));
            if (best >= 1f) {
                return 1f;
            }
        }
        for (Plot p : ix.plots[c]) {
            best = Math.max(best, falloff(distanceToPlot(x, z, p), 0f));
            if (best >= 1f) {
                return 1f;
            }
        }
        return best;
    }

    /**
     * Strength of tilled earth underfoot - the fields themselves.
     */
    public float tilled(float x, float z) {
        float best = 0f;
        for (Plot p : index().plots[cellAt(x, z)]) {
            best = Math.max(best, hard(distanceToPlot(x, z, p), 0f));
        }
        return best;
    }

    /**
     * Distance to a rotated rectangle: rotate the point into the plot's own
     * frame, then it is a plain axis-aligned box test.
     */
    private static float distanceToPlot(float px, float pz, Plot p) {
        float dx = px - p.x;
        float dz = pz - p.z;
        float lx = Math.abs(dx * p.cos + dz * p.sin) - p.halfWidth;
        float lz = Math.abs(-dx * p.sin + dz * p.cos) - p.halfDepth;
        if (lx <= 0f && lz <= 0f) {
            return 0f;
        }
        float ox = Math.max(0f, lx);
        float oz = Math.max(0f, lz);
        return (float) Math.sqrt(ox * ox + oz * oz);
    }

    /**
     * Strength of paving underfoot, for the terrain's colour.
     */
    public float paving(float x, float z) {
        float best = 0f;
        for (Disc d : index().discs[cellAt(x, z)]) {
            if (!d.paved) {
                continue;
            }
            float distance = (float) Math.sqrt((d.x - x) * (d.x - x) + (d.z - z) * (d.z - z));
            best = Math.max(best, hard(distance, d.radius));
        }
        return best;
    }

    /**
     * Strength of beaten earth underfoot - roads and yards.
     */
    public float track(float x, float z) {
        Index ix = index();
        int c = cellAt(x, z);
        float best = 0f;
        for (Segment s : ix.roads[c]) {
            best = Math.max(best, hard(distanceToSegment(x, z, s), ROAD));
        }
        for (Disc d : ix.discs[c]) {
            if (d.paved) {
                continue;
            }
            float distance = (float) Math.sqrt((d.x - x) * (d.x - x) + (d.z - z) * (d.z - z));
            best = Math.max(best, hard(distance, d.radius * 0.55f) * 0.7f);
        }
        return best;
    }

    private static float falloff(float distance, float radius) {
        if (distance <= radius) {
            return 1f;
        }
        if (distance >= radius + FADE) {
            return 0f;
        }
        return 1f - (distance - radius) / FADE;
    }

    /**
     * Sharper edge than falloff: paving has a kerb, growth does not.
     */
    private static float hard(float distance, float radius) {
        if (distance <= radius - 1f) {
            return 1f;
        }
        if (distance >= radius + 1f) {
            return 0f;
        }
        return (radius + 1f - distance) * 0.5f;
    }

    private static float distanceToSegment(float px, float pz, Segment s) {
        float dx = s.x1 - s.x0;
        float dz = s.z1 - s.z0;
        float lengthSq = dx * dx + dz * dz;
        float t = lengthSq <= 0f ? 0f : ((px - s.x0) * dx + (pz - s.z0) * dz) / lengthSq;
        t = Math.max(0f, Math.min(1f, t));
        float qx = s.x0 + dx * t;
        float qz = s.z0 + dz * t;
        return (float) Math.sqrt((px - qx) * (px - qx) + (pz - qz) * (pz - qz));
    }
}
