package com.crownandblade.world;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Old places in the land, older than any of the villages: the ruin of a
 * hill fort, a ring of standing stones, a wayside shrine. Each is somewhere
 * worth knowing about - a lord who camps in the ruin is hard to dislodge,
 * men who rest among the stones take heart, and the villages round a shrine
 * keep faith with their lord more easily. They give a region places with a
 * name between its villages, and a reason to go to them.
 */
public final class Landmarks implements java.io.Serializable {
    private static final long serialVersionUID = 1L;

    public enum Kind {
        RUIN, STONES, SHRINE,
        /** A pyre on a hilltop, lit to warn of an enemy; see {@link Beacons}. */
        BEACON,
        /** Stalls by a busy road, come and gone with the traders; see {@link TradeRoads}. */
        MARKET;

        public String key() {
            return "landmark." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final class Site implements java.io.Serializable {
        private static final long serialVersionUID = 1L;

        public final Kind kind;
        public final float x, z;
        public final String name;
        /** Facing of the sprite, 0..7. */
        public final int orientation;
        /** A ruin made good: who holds it, or null while it lies empty. */
        public Faction owner;
        /** Rebuilding done, 0 a bare ruin .. 1 a fort with a palisade; of a beacon, how much wood is stacked; of a market, how many traders pass. */
        public float work;
        /** Game days a beacon has yet to burn. */
        public float lit;
        /** Game days until a beacon answers another's fire; 0 when it has seen none. */
        float answer;

        /** A beacon with wood enough to be lit. */
        public boolean stocked() {
            return kind == Kind.BEACON && work >= 1f;
        }

        /** Rebuilt and garrisoned by someone. */
        public boolean fortified() {
            return kind == Kind.RUIN && owner != null && work >= 1f;
        }

        Site(Kind kind, float x, float z, String name, int orientation) {
            this.kind = kind;
            this.x = x;
            this.z = z;
            this.name = name;
            this.orientation = orientation;
        }

        public float distanceTo(float px, float pz) {
            return (float) Math.hypot(px - x, pz - z);
        }
    }

    /** Within this of a ruin's centre a man stands behind its old walls. */
    public static final float RUIN_REACH = 9f;
    /** Within this of the stones, resting men take heart. */
    public static final float STONES_REACH = 18f;
    /** Villages this close to a shrine keep faith more easily. */
    public static final float SHRINE_REACH = 80f;

    private final List<Site> sites = new ArrayList<>();

    public List<Site> all() {
        return sites;
    }

    void add(Site site) {
        sites.add(site);
    }

    void remove(Site site) {
        sites.remove(site);
    }

    /** The beacon standing ready that would warn a village, the nearest to it, or null. */
    public Site guarding(Settlement s) {
        Site best = null;
        float bestD = Beacons.GUARD;
        for (Site b : sites) {
            if (b.stocked() && b.lit <= 0f && b.owner == s.owner && b.distanceTo(s.x, s.z) < bestD) {
                bestD = b.distanceTo(s.x, s.z);
                best = b;
            }
        }
        return best;
    }

    /** How hard a village is to take, in men, counting the warning a beacon would give it. */
    public float defence(Settlement s) {
        return Rival.defence(s) * (s.forewarned > 0f || guarding(s) != null ? 1.2f : 1f);
    }

    /** The nearest site of a kind within {@code reach} of a point, or null. */
    public Site near(Kind kind, float x, float z, float reach) {
        Site best = null;
        float bestD = reach;
        for (Site s : sites) {
            if (s.kind != kind) {
                continue;
            }
            float d = s.distanceTo(x, z);
            if (d < bestD) {
                bestD = d;
                best = s;
            }
        }
        return best;
    }

    /** A fort of a faction within {@code reach} of a point, or null. */
    public Site fortOf(Faction faction, float x, float z, float reach) {
        for (Site s : sites) {
            if (s.fortified() && s.owner == faction && s.distanceTo(x, z) < reach) {
                return s;
            }
        }
        return null;
    }

    /** Whether nothing should grow or be built here: the site itself. */
    public boolean occupied(float x, float z, float margin) {
        for (Site s : sites) {
            if (s.distanceTo(x, z) < footprint(s.kind) + margin) {
                return true;
            }
        }
        return false;
    }

    private static float footprint(Kind kind) {
        switch (kind) {
            case RUIN:
                return 8f;
            case STONES:
                return 4f;
            case MARKET:
                return 3.5f;
            case BEACON:
                return 2.5f;
            case SHRINE:
            default:
                return 1.5f;
        }
    }

    // ------------------------------------------------------------ placing

    /**
     * Places the region's old sites: a ruined fort on the best hilltop, a
     * ring of stones on open ground, a shrine beside a road between villages.
     * Called once, after the villages and their roads.
     */
    static Landmarks place(BattleMap map, Pathfinder paths, List<Settlement> villages, long seed) {
        Landmarks out = new Landmarks();
        Random rng = new Random(seed ^ 0x4C414E44L);
        int main = paths.mainComponent();
        int big = villages.size() >= 6 ? 2 : 1;

        // Ruins: the most commanding hilltops, away from the villages.
        for (int n = 0; n < big; n++) {
            float[] best = null;
            float bestScore = 0f;
            for (int k = 0; k < 700; k++) {
                float x = 20f + rng.nextFloat() * (BattleMap.VERTS - 40f);
                float z = 20f + rng.nextFloat() * (BattleMap.VERTS - 40f);
                if (!firm(map, paths, main, x, z) || nearVillage(villages, x, z) < 55f
                        || out.nearest(x, z) < 120f) {
                    continue;
                }
                float h = map.elevationAt(x, z);
                // Prominence over a ring round it, with a flat enough top to
                // have built on.
                float ring = 0f, top = 0f;
                for (int a = 0; a < 8; a++) {
                    double ang = a * Math.PI / 4;
                    ring += map.elevationAt(x + (float) Math.cos(ang) * 22f, z + (float) Math.sin(ang) * 22f);
                    top = Math.max(top, Math.abs(map.elevationAt(x + (float) Math.cos(ang) * 5f,
                            z + (float) Math.sin(ang) * 5f) - h));
                }
                float prominence = h - ring / 8f;
                if (prominence < 1.2f || top > 1.8f || !roomFor(map, paths, main, x, z, 7f)) {
                    continue;
                }
                float score = prominence - top * 0.5f;
                if (score > bestScore) {
                    bestScore = score;
                    best = new float[]{x, z};
                }
            }
            if (best != null) {
                out.sites.add(new Site(Kind.RUIN, best[0], best[1], Names.village(rng), rng.nextInt(8)));
            }
        }

        // Standing stones: open, gently sloping ground, nowhere near a village.
        for (int n = 0; n < big; n++) {
            float[] best = null;
            float bestScore = 0f;
            for (int k = 0; k < 500; k++) {
                float x = 20f + rng.nextFloat() * (BattleMap.VERTS - 40f);
                float z = 20f + rng.nextFloat() * (BattleMap.VERTS - 40f);
                if (!firm(map, paths, main, x, z) || nearVillage(villages, x, z) < 45f
                        || out.nearest(x, z) < 90f || !roomFor(map, paths, main, x, z, 5f)) {
                    continue;
                }
                float h = map.elevationAt(x, z);
                float rough = 0f;
                for (int a = 0; a < 6; a++) {
                    double ang = a * Math.PI / 3;
                    rough += Math.abs(map.elevationAt(x + (float) Math.cos(ang) * 6f,
                            z + (float) Math.sin(ang) * 6f) - h);
                }
                // Up on the downs rather than down by the shore, but level.
                float score = Math.min(1f, h / 8f) * (1f - Math.min(1f, rough / 3f)) * (0.6f + 0.4f * rng.nextFloat());
                if (score > bestScore) {
                    bestScore = score;
                    best = new float[]{x, z};
                }
            }
            if (best != null) {
                out.sites.add(new Site(Kind.STONES, best[0], best[1], Names.village(rng), rng.nextInt(8)));
            }
        }

        // A shrine by the road, half way between villages: where travellers
        // stop. Without roads, at the edge of the busiest village.
        Tracks tracks = map.tracks();
        float[] best = null;
        float bestScore = 0f;
        for (int k = 0; k < 2500 && tracks.hasRoads(); k++) {
            float x = 10f + rng.nextFloat() * (BattleMap.VERTS - 20f);
            float z = 10f + rng.nextFloat() * (BattleMap.VERTS - 20f);
            if (tracks.roadAt(x, z) < Tracks.ROAD_CROWN) {
                continue;
            }
            // Step off the road to its verge, onto firm ground.
            float sx = x + 3f, sz = z + 3f;
            if (!firm(map, paths, main, sx, sz) || tracks.roadAt(sx, sz) > 0.1f) {
                continue;
            }
            float d = nearVillage(villages, sx, sz);
            if (d < 40f || out.nearest(sx, sz) < 60f) {
                continue;
            }
            // Villages within reach of it on either side count for most.
            int served = 0;
            for (Settlement v : villages) {
                if (Math.hypot(v.x - sx, v.z - sz) < SHRINE_REACH) {
                    served++;
                }
            }
            float score = served + (d < 80f ? 0.5f : 0f) + rng.nextFloat() * 0.3f;
            if (score > bestScore) {
                bestScore = score;
                best = new float[]{sx, sz};
            }
        }
        if (best != null) {
            out.sites.add(new Site(Kind.SHRINE, best[0], best[1], Names.village(rng), rng.nextInt(8)));
        }
        return out;
    }

    float nearest(float x, float z) {
        float d = Float.MAX_VALUE;
        for (Site s : sites) {
            d = Math.min(d, s.distanceTo(x, z));
        }
        return d;
    }

    static boolean firm(BattleMap map, Pathfinder paths, int main, float x, float z) {
        return !map.isWater(Math.round(x), Math.round(z)) && map.marshAt(x, z) < 0.1f
                && paths.openAt(x, z) && paths.componentAt(x, z) == main;
    }

    static boolean roomFor(BattleMap map, Pathfinder paths, int main, float x, float z, float r) {
        Tracks tracks = map.tracks();
        for (int a = 0; a < 8; a++) {
            double ang = a * Math.PI / 4;
            float cx = (float) Math.cos(ang), cz = (float) Math.sin(ang);
            if (!firm(map, paths, main, x + cx * r, z + cz * r)) {
                return false;
            }
            // No road through it: the old site stands beside the way.
            for (float d = 0f; d <= r + 3f; d += 2f) {
                if (tracks.roadAt(x + cx * d, z + cz * d) > 0.1f) {
                    return false;
                }
            }
        }
        return true;
    }

    static float nearVillage(List<Settlement> villages, float x, float z) {
        float d = Float.MAX_VALUE;
        for (Settlement v : villages) {
            d = Math.min(d, (float) Math.hypot(v.x - x, v.z - z) - v.radius);
        }
        return d;
    }
}
