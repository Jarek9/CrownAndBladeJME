package com.crownandblade.world;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;

/**
 * What the villages' traders make of the roads: the tolls they are asked for
 * at held crossings, the crossings they learn to go round, and the markets
 * that grow up where many of them pass.
 */
public final class TradeRoads implements java.io.Serializable {

    private static final long serialVersionUID = 1L;

    /** Share of a load asked at a held crossing; and by a band under aggressive orders. */
    public static final float TOLL = 0.2f, PLUNDER = 0.5f;
    /** A trader this close to a crossing is on it. */
    private static final float AT_CROSSING = 7f;
    /** Grudge at which traders look for another way over. */
    private static final float SHUNNED = 1.5f;
    /** How much of a grudge a day wears off; and where the band lets everyone by. */
    private static final float FORGET = 0.04f, FORGIVE = 0.25f;

    /** Traffic is counted over squares this wide. */
    private static final int SQUARE = 32;
    private static final int SIDE = BattleMap.VERTS / SQUARE + 1;
    /** Traders through one square, lately, that make a market worth setting up; and too few to keep it. */
    public static final float BUSY = 4f;
    private static final float QUIET = 0.8f;
    /** Share of the count that wears off in a day. */
    private static final float WEAR = 0.012f;
    /** Most markets in a region, and the least distance between two. */
    private static final int MOST = 3;
    private static final float APART = 90f;
    /** A trader or a raider this close to a market is at it. */
    public static final float AT_MARKET = 9f;
    /** What a stop at a market adds to a load, and the food it leaves the village that keeps it. */
    private static final float BARGAIN = 0.15f, STALLAGE = 1.5f;
    /** Traffic at which a market makes its village as rich as it will. */
    private static final float THRIVING = 6f;
    /** Game days a trader spends at the stalls. */
    private static final float BROWSE = 0.35f;
    /** Food an enemy finds in the stalls. */
    private static final float PLUNDERED = 10f;

    /** Something that happened on the roads, for the chronicle. */
    public static final class News {
        public enum Kind { TOLL, ROUND, FOUNDED, SACKED, CLOSED }

        public final Kind kind;
        public final float x, z;
        public final Settlement village;
        public final Landmarks.Site market;
        public final Warband band;
        /** Whose market it was, or null. */
        public final Faction owner;
        public final float food;

        News(Kind kind, float x, float z, Settlement village, Landmarks.Site market, Warband band, float food) {
            this.kind = kind;
            this.x = x;
            this.z = z;
            this.village = village;
            this.market = market;
            this.band = band;
            this.owner = market == null ? null : market.owner;
            this.food = food;
        }
    }

    /** What traders say of one crossing. */
    private static final class Grudge implements java.io.Serializable {
        private static final long serialVersionUID = 1L;
        float[] crossing;
        float weight;
        /** Whose men were asking, for the news that traders have had enough. */
        Warband by;
        boolean told;
    }

    private final List<Grudge> grudges = new ArrayList<>();
    private final float[] traffic = new float[SIDE * SIDE];
    private transient List<News> news;

    public List<News> drainNews() {
        if (news == null || news.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<News> out = news;
        news = null;
        return out;
    }

    private void tell(News n) {
        if (news == null) {
            news = new ArrayList<>();
        }
        news.add(n);
    }

    /** Traders through the square round a point, lately. */
    public float trafficAt(float x, float z) {
        return traffic[square(x, z)];
    }

    /** The same for the road a market stands beside, which may run in the next square. */
    private float trafficBy(Landmarks.Site site) {
        float most = 0f;
        for (int k = 0; k < 9; k++) {
            most = Math.max(most, trafficAt(site.x + (k % 3 - 1) * AT_MARKET, site.z + (k / 3 - 1) * AT_MARKET));
        }
        return most;
    }

    private static int square(float x, float z) {
        int cx = Math.max(0, Math.min(SIDE - 1, (int) (x / SQUARE)));
        int cz = Math.max(0, Math.min(SIDE - 1, (int) (z / SQUARE)));
        return cz * SIDE + cx;
    }

    // -------------------------------------------------------------- travel

    void advance(BattleMap map, Pathfinder paths, Settlements settlements, List<Warband> bands,
                 BiPredicate<Faction, Faction> peace) {
        for (Settlement s : settlements.all()) {
            for (Settlement.Villager v : s.villagers) {
                if (v.tradeTo == null || !v.alive() || v.militia) {
                    continue;
                }
                byte leg = (byte) (v.tradeBack ? 2 : 1);
                if (v.leg != leg) {
                    v.leg = leg;
                    v.bargained = false;
                    v.lastSquare = -1;
                    chooseWay(map, paths, v);
                }
                int at = square(v.x, v.z);
                if (at != v.lastSquare) {
                    v.lastSquare = at;
                    traffic[at] += 1f;
                    if (traffic[at] >= BUSY) {
                        found(map, paths, settlements, v);
                    }
                }
                stopAtMarket(map, settlements, v);
                toll(s, v, bands);
            }
        }
        sack(map, settlements, bands, peace);
    }

    /** Before setting out, a trader thinks which crossing to use. */
    private void chooseWay(BattleMap map, Pathfinder paths, Settlement.Villager v) {
        v.shun(null);
        if (grudges.isEmpty() || map.riverCount() == 0) {
            return;
        }
        List<float[]> way = paths.route(v.x, v.z, v.targetX, v.targetZ);
        float[] c = Crossings.on(map, v.x, v.z, way);
        Grudge g = c == null ? null : grudge(c, false);
        if (g == null || g.weight < SHUNNED) {
            return;
        }
        List<float[]> other = paths.route(v.x, v.z, v.targetX, v.targetZ, c);
        float[] end = other.isEmpty() ? null : other.get(other.size() - 1);
        if (end == null || Math.hypot(end[0] - v.targetX, end[1] - v.targetZ) > 8f
                || Crossings.on(map, v.x, v.z, other) == c
                || Pathfinder.length(v.x, v.z, other) > Pathfinder.length(v.x, v.z, way) * 2f + 60f) {
            // No other way worth the walk: he pays.
            return;
        }
        v.shun(c);
        if (!g.told) {
            g.told = true;
            tell(new News(News.Kind.ROUND, c[0], c[1], v.home, null, g.by, 0f));
        }
    }

    private Grudge grudge(float[] crossing, boolean make) {
        for (Grudge g : grudges) {
            if (g.crossing == crossing) {
                return g;
            }
        }
        if (!make) {
            return null;
        }
        Grudge g = new Grudge();
        g.crossing = crossing;
        grudges.add(g);
        return g;
    }

    /**
     * Whoever holds a crossing takes his due from other lords' traders, once
     * a journey and paid in food: a fifth of the load, or half of it when his
     * orders are aggressive. A band under passive orders lets them by. Their
     * village thinks the less of its own lord, who could not keep the road
     * free, and the traders remember the place.
     */
    private void toll(Settlement s, Settlement.Villager v, List<Warband> bands) {
        if (v.tolled || v.load < 1f) {
            return;
        }
        for (Warband b : bands) {
            if (s.owner == b.faction || b.posture == Warband.Posture.PASSIVE || !b.barring()) {
                continue;
            }
            float[] c = b.guarding();
            if (v.distanceTo(c[0], c[1]) > AT_CROSSING) {
                continue;
            }
            boolean fierce = b.posture == Warband.Posture.AGGRESSIVE;
            v.tolled = true;
            float cut = v.load * (fierce ? PLUNDER : TOLL);
            v.load -= cut;
            // Logs and ore are worth what the market gives for them.
            boolean food = v.cargo == 0 ? !v.tradeBack : v.cargo > 0 && v.tradeBack;
            float paid = food ? cut : cut * (Math.abs(v.cargo) == 2 ? 2f : 0.9f);
            b.food += paid;
            s.loyalty = Math.max(0f, s.loyalty - (fierce ? 0.05f : 0.02f));
            Grudge g = grudge(c, true);
            g.weight = Math.min(4f, g.weight + (fierce ? 2f : 1f));
            g.by = b;
            tell(new News(News.Kind.TOLL, c[0], c[1], s, null, b, paid));
            return;
        }
    }

    // -------------------------------------------------------------- markets

    private static int count(BattleMap map) {
        int n = 0;
        for (Landmarks.Site s : map.landmarks().all()) {
            if (s.kind == Landmarks.Kind.MARKET) {
                n++;
            }
        }
        return n;
    }

    /** Sets up stalls beside the road where a trader is walking, if the place will do. */
    private void found(BattleMap map, Pathfinder paths, Settlements settlements, Settlement.Villager v) {
        Landmarks marks = map.landmarks();
        if (count(map) >= MOST || Landmarks.nearVillage(settlements.all(), v.x, v.z) < 38f) {
            return;
        }
        Landmarks.Site other = marks.near(Landmarks.Kind.MARKET, v.x, v.z, APART);
        if (other != null) {
            return;
        }
        int main = paths.mainComponent();
        for (int k = 0; k < 16; k++) {
            double a = k * Math.PI / 8;
            float r = k % 2 == 0 ? 6f : 8f;
            float x = v.x + (float) Math.cos(a) * r, z = v.z + (float) Math.sin(a) * r;
            if (marks.occupied(x, z, 5f) || map.coverAt(x, z) > 0.12f || !Landmarks.roomFor(map, paths, main, x, z, 2f)
                    || Math.abs(map.elevationAt(x + 1.5f, z) - map.elevationAt(x - 1.5f, z)) > 0.9f) {
                continue;
            }
            Settlement keeper = keeper(settlements, x, z);
            if (keeper == null) {
                return;
            }
            Landmarks.Site site = new Landmarks.Site(Landmarks.Kind.MARKET, x, z, keeper.name, k % 8);
            site.owner = keeper.owner;
            site.work = 1f;
            marks.add(site);
            tell(new News(News.Kind.FOUNDED, x, z, keeper, site, null, 0f));
            return;
        }
    }

    /** The village that keeps a market: the nearest with people in it. */
    private static Settlement keeper(Settlements settlements, float x, float z) {
        Settlement best = null;
        float bestD = Float.MAX_VALUE;
        for (Settlement s : settlements.all()) {
            float d = (float) Math.hypot(s.x - x, s.z - z);
            if (s.population() > 0 && s.reachable && d < bestD) {
                bestD = d;
                best = s;
            }
        }
        return best;
    }

    /** Once a way, passing a market, a trader does a little better out of his load. */
    private void stopAtMarket(BattleMap map, Settlements settlements, Settlement.Villager v) {
        if (v.bargained || v.load < 1f) {
            return;
        }
        Landmarks.Site site = map.landmarks().near(Landmarks.Kind.MARKET, v.x, v.z, AT_MARKET);
        if (site == null) {
            return;
        }
        v.bargained = true;
        // He puts the load down for a while and looks the stalls over.
        v.browsing = BROWSE;
        v.face(site.x - v.x, site.z - v.z);
        v.load *= 1f + BARGAIN;
        Settlement keeper = keeper(settlements, site.x, site.z);
        if (keeper != null) {
            keeper.food += STALLAGE;
        }
    }

    /** An enemy of its lord with aggressive orders does not walk past a market. */
    private void sack(BattleMap map, Settlements settlements, List<Warband> bands, BiPredicate<Faction, Faction> peace) {
        for (Warband b : bands) {
            if (!b.alive() || b.posture != Warband.Posture.AGGRESSIVE) {
                continue;
            }
            Landmarks.Site site = map.landmarks().near(Landmarks.Kind.MARKET, b.captain.x, b.captain.z, AT_MARKET);
            if (site == null || site.owner == b.faction || peace.test(b.faction, site.owner)) {
                continue;
            }
            b.food += PLUNDERED;
            Settlement keeper = keeper(settlements, site.x, site.z);
            if (keeper != null && keeper.owner == site.owner) {
                keeper.loyalty = Math.max(0f, keeper.loyalty - 0.06f);
            }
            close(map, site);
            tell(new News(News.Kind.SACKED, site.x, site.z, keeper, site, b, PLUNDERED));
        }
    }

    private void close(BattleMap map, Landmarks.Site site) {
        map.landmarks().remove(site);
        // It takes a while before anyone cares to set up there again.
        for (int k = 0; k < 9; k++) {
            traffic[square(site.x + (k % 3 - 1) * AT_MARKET, site.z + (k / 3 - 1) * AT_MARKET)] = 0f;
        }
    }

    /** Once a day: memories fade, and markets nobody visits are packed up. */
    void daily(BattleMap map, Settlements settlements, List<Warband> bands) {
        for (int i = 0; i < traffic.length; i++) {
            traffic[i] *= 1f - WEAR;
        }
        for (int i = grudges.size() - 1; i >= 0; i--) {
            Grudge g = grudges.get(i);
            boolean open = false;
            for (Warband b : bands) {
                open |= b.barring() && b.guarding() == g.crossing && b.posture == Warband.Posture.PASSIVE;
            }
            g.weight -= open ? FORGIVE : FORGET;
            if (g.weight <= 0f) {
                grudges.remove(i);
            }
        }
        java.util.Map<Settlement, Float> trade = new java.util.IdentityHashMap<>();
        for (Landmarks.Site site : new ArrayList<>(map.landmarks().all())) {
            if (site.kind != Landmarks.Kind.MARKET) {
                continue;
            }
            Settlement keeper = keeper(settlements, site.x, site.z);
            float busy = trafficBy(site);
            if (keeper == null || busy < QUIET) {
                tell(new News(News.Kind.CLOSED, site.x, site.z, keeper, site, null, 0f));
                close(map, site);
                continue;
            }
            site.owner = keeper.owner;
            site.work = busy;
            trade.merge(keeper, Math.min(1f, busy / THRIVING), Math::max);
        }
        // Good years are slow to come and slow to go.
        for (Settlement s : settlements.all()) {
            float want = trade.getOrDefault(s, 0f);
            float step = want > s.prosperity ? 0.03f : 0.015f;
            s.prosperity += Math.max(-step, Math.min(step, want - s.prosperity));
        }
    }
}
