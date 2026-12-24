package com.crownandblade.world;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.BiPredicate;

/**
 * Warning beacons: pyres on the hilltops, kept by the nearest village.
 *
 * A villager carries the wood up and the watch looks out over the country.
 * When an army comes on in plain sight, bound for one of their lord's
 * villages, the pyre is lit; the next hill sees it and lights its own. The
 * villages under a lit beacon are forewarned: they ring their bells sooner,
 * their people get away, and their men stand ready. What woods hide, the
 * watch does not see - and a pyre can be pulled down before it is lit.
 */
public final class Beacons {

    /** How far the watch sees an army on open ground. */
    public static final float SIGHT = 95f;
    /** How far off another beacon's fire can be made out. */
    public static final float RELAY = 280f;
    /** Villages this close to a beacon see its fire. */
    public static final float GUARD = 140f;
    /** A village this close keeps the beacon in wood. */
    public static final float KEEP = 130f;
    /** An enemy captain this close pulls the pyre apart. */
    public static final float PULL_DOWN = 7f;
    /** The player's captain this close to his own beacon can light it. */
    public static final float LIGHT_REACH = 12f;
    /** Game days a pyre burns. */
    public static final float BURN_DAYS = 2f;
    /** Game days a village stays on its guard after the fire was seen. */
    public static final float GUARD_DAYS = 4f;
    /** Wood in one villager's load, and how much of a pyre it makes. */
    public static final float LOAD = 3f, SHARE = 0.5f;
    /** Game days for one hill to see another's fire and answer it. */
    private static final float ANSWER_DAYS = 0.12f;
    /** The watch looks round this often, in game days. */
    private static final float LOOK_DAYS = 0.08f;

    /** Something that happened to a beacon, for the chronicle. */
    public static final class News {
        public enum Kind { SIGHTED, ANSWERED, CALLED, PULLED_DOWN, READY }

        public final Kind kind;
        public final Landmarks.Site site;
        /** Whose beacon it was at the time. */
        public final Faction owner;
        /** The army seen, or the one that pulled the pyre down; may be null. */
        public final Warband band;

        News(Kind kind, Landmarks.Site site, Warband band) {
            this.kind = kind;
            this.site = site;
            this.owner = site.owner;
            this.band = band;
        }
    }

    private final BattleMap map;
    private final Settlements settlements;
    private final BiPredicate<Faction, Faction> peace;
    private final List<News> news = new ArrayList<>();
    private float sinceLook;

    Beacons(BattleMap map, Settlements settlements, BiPredicate<Faction, Faction> peace) {
        this.map = map;
        this.settlements = settlements;
        this.peace = peace;
    }

    public List<News> drainNews() {
        if (news.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<News> out = new ArrayList<>(news);
        news.clear();
        return out;
    }

    // ------------------------------------------------------------ placing

    /** Chooses the hills, when the region has none yet; also for older saves. */
    static void place(BattleMap map, Pathfinder paths, List<Settlement> villages, long seed) {
        Landmarks marks = map.landmarks();
        for (Landmarks.Site s : marks.all()) {
            if (s.kind == Landmarks.Kind.BEACON) {
                return;
            }
        }
        Random rng = new Random(seed ^ 0x42454143L);
        int main = paths.mainComponent();
        List<float[]> hills = new ArrayList<>();
        for (int k = 0; k < 1400; k++) {
            float x = 15f + rng.nextFloat() * (BattleMap.VERTS - 30f);
            float z = 15f + rng.nextFloat() * (BattleMap.VERTS - 30f);
            if (!Landmarks.firm(map, paths, main, x, z)) {
                continue;
            }
            float h = map.elevationAt(x, z), ring = 0f, top = 0f;
            for (int a = 0; a < 8; a++) {
                double ang = a * Math.PI / 4;
                float c = (float) Math.cos(ang), s = (float) Math.sin(ang);
                ring += map.elevationAt(x + c * 18f, z + s * 18f);
                top = Math.max(top, Math.abs(map.elevationAt(x + c * 2.5f, z + s * 2.5f) - h));
            }
            float prominence = h - ring / 8f;
            if (prominence < 0.5f || top > 1.6f || !Landmarks.roomFor(map, paths, main, x, z, 2.5f)) {
                continue;
            }
            float near = Landmarks.nearVillage(villages, x, z);
            if (near < 22f || near > KEEP - 25f || marks.nearest(x, z) < 30f) {
                continue;
            }
            int served = 0;
            for (Settlement v : villages) {
                if (Math.hypot(v.x - x, v.z - z) < GUARD) {
                    served++;
                }
            }
            hills.add(new float[]{x, z, Math.min(6f, prominence) + served * 0.8f});
        }
        // One hill for every two villages, spread out, and best of all where
        // it can see one that is already chosen.
        int want = Math.max(2, Math.min(5, (villages.size() + 1) / 2));
        List<Landmarks.Site> chosen = new ArrayList<>();
        while (chosen.size() < want) {
            float[] best = null;
            float bestScore = 0f;
            for (float[] c : hills) {
                float score = c[2];
                boolean crowded = false, linked = false;
                for (Landmarks.Site s : chosen) {
                    float d = s.distanceTo(c[0], c[1]);
                    crowded |= d < 85f;
                    linked |= d < RELAY && clear(map, s.x, s.z, c[0], c[1], 5f);
                }
                if (crowded) {
                    continue;
                }
                score += linked ? 4f : 0f;
                if (score > bestScore) {
                    bestScore = score;
                    best = c;
                }
            }
            if (best == null) {
                break;
            }
            Landmarks.Site s = new Landmarks.Site(Landmarks.Kind.BEACON, best[0], best[1],
                    Names.village(rng), rng.nextInt(8));
            s.work = 1f;
            chosen.add(s);
            marks.add(s);
        }
    }

    // ------------------------------------------------------------ keeping

    /** Once a day: whose each beacon is, by the village that keeps it. */
    void daily() {
        for (Settlement s : settlements.all()) {
            s.beaconDue = null;
        }
        for (Landmarks.Site site : map.landmarks().all()) {
            if (site.kind != Landmarks.Kind.BEACON) {
                continue;
            }
            Settlement k = keeper(site);
            site.owner = k == null ? null : k.owner;
            if (k == null) {
                // Nobody left to look after it: the wood rots.
                site.work = Math.max(0f, site.work - 0.03f);
            } else if (site.work < 1f && site.lit <= 0f && k.beaconDue == null) {
                k.beaconDue = site;
            }
        }
    }

    /** The village that keeps a beacon, or null. */
    public Settlement keeper(Landmarks.Site site) {
        Settlement best = null;
        float bestD = KEEP;
        for (Settlement s : settlements.all()) {
            float d = site.distanceTo(s.x, s.z);
            if (s.population() >= 4 && s.reachable && d < bestD) {
                bestD = d;
                best = s;
            }
        }
        return best;
    }

    /** A villager put his load on the pyre. */
    void stacked(Landmarks.Site site) {
        if (site.lit > 0f) {
            return;
        }
        boolean was = site.work >= 1f;
        site.work = Math.min(1f, site.work + SHARE);
        if (!was && site.work >= 1f) {
            news.add(new News(News.Kind.READY, site, null));
        }
    }

    // ------------------------------------------------------------ the watch

    void advance(float gameDays, List<Warband> bands) {
        for (Settlement s : settlements.all()) {
            s.forewarned = Math.max(0f, s.forewarned - gameDays);
        }
        sinceLook += gameDays;
        boolean look = sinceLook >= LOOK_DAYS;
        if (look) {
            sinceLook = 0f;
        }
        for (Landmarks.Site site : map.landmarks().all()) {
            if (site.kind != Landmarks.Kind.BEACON) {
                continue;
            }
            if (site.lit > 0f) {
                site.lit -= gameDays;
                if (site.lit <= 0f) {
                    site.lit = 0f;
                    site.work = 0f;
                }
                continue;
            }
            if (site.answer > 0f) {
                site.answer -= gameDays;
                if (site.answer <= 0f) {
                    site.answer = 0f;
                    light(site, News.Kind.ANSWERED, null);
                }
                continue;
            }
            if (look && site.owner != null && site.work > 0f) {
                watch(site, bands);
            }
        }
    }

    private void watch(Landmarks.Site site, List<Warband> bands) {
        for (Warband b : bands) {
            if (!b.alive() || b.faction == site.owner || b.posture == Warband.Posture.PASSIVE
                    || peace.test(b.faction, site.owner)) {
                continue;
            }
            float d = site.distanceTo(b.captain.x, b.captain.z);
            if (d > SIGHT) {
                continue;
            }
            Settlement bound = b.targetVillage();
            boolean coming = bound != null && bound.owner == site.owner;
            boolean fierce = b.posture == Warband.Posture.AGGRESSIVE && site.owner.isLord();
            if (site.stocked() && (coming || fierce) && !Concealment.inHiding(map, b.captain)
                    && clear(map, site.x, site.z, b.captain.x, b.captain.z, 1.6f)) {
                light(site, News.Kind.SIGHTED, b);
                return;
            }
            if (d < PULL_DOWN && (site.owner.isLord() || coming)) {
                // Nobody saw them come: the wood goes down the hill.
                site.work = 0f;
                news.add(new News(News.Kind.PULLED_DOWN, site, b));
                return;
            }
        }
    }

    /**
     * The captain sets light to his own beacon himself, to call his
     * lieutenants in and put his villages on their guard.
     *
     * @return the beacon, or null when none of his stands ready here
     */
    Landmarks.Site call(Warband by) {
        Landmarks.Site site = map.landmarks().near(Landmarks.Kind.BEACON, by.x(), by.z(), LIGHT_REACH);
        if (site == null || site.owner != by.faction || !site.stocked() || site.lit > 0f) {
            return null;
        }
        light(site, News.Kind.CALLED, by);
        return site;
    }

    private void light(Landmarks.Site site, News.Kind how, Warband band) {
        if (!site.stocked() || site.owner == null) {
            return;
        }
        site.lit = BURN_DAYS;
        news.add(new News(how, site, band));
        for (Settlement s : settlements.all()) {
            if (s.owner == site.owner && s.population() > 0 && site.distanceTo(s.x, s.z) < GUARD) {
                s.forewarned = GUARD_DAYS;
            }
        }
        for (Landmarks.Site o : map.landmarks().all()) {
            if (o.kind == Landmarks.Kind.BEACON && o != site && o.owner == site.owner && o.stocked()
                    && o.lit <= 0f && o.answer <= 0f && o.distanceTo(site.x, site.z) < RELAY
                    && clear(map, site.x, site.z, o.x, o.z, 5f)) {
                o.answer = ANSWER_DAYS;
            }
        }
    }

    /** Whether the land leaves a clear view from a hilltop pyre to a point {@code above} the ground. */
    static boolean clear(BattleMap map, float x0, float z0, float x1, float z1, float above) {
        float y0 = Math.max(0f, map.elevationAt(x0, z0)) + 5f;
        float y1 = Math.max(0f, map.elevationAt(x1, z1)) + above;
        float d = (float) Math.hypot(x1 - x0, z1 - z0);
        int n = Math.max(2, (int) (d / 4f));
        for (int i = 1; i < n; i++) {
            float t = i / (float) n;
            if (map.elevationAt(x0 + (x1 - x0) * t, z0 + (z1 - z0) * t) > y0 + (y1 - y0) * t) {
                return false;
            }
        }
        return true;
    }
}
