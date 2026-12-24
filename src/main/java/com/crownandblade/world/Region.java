package com.crownandblade.world;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * One region at war: its villages, the player's band, the rivals, and the
 * rules for winning and losing it.
 *
 * Conquest is counted the Powermonger way - by people, not by flags. The share
 * of the region's population living under the player's banner is the meter;
 * three quarters of it is a region won. A captain killed is a region lost.
 */
public final class Region implements java.io.Serializable {
    private static final long serialVersionUID = 1L;


    /** Share of the population that must be the player's to win. */
    public static final float VICTORY_SHARE = 0.75f;

    public final BattleMap map;
    public final Settlements settlements;
    public final Warband player;
    public final List<Warband> bands = new ArrayList<>();
    public final List<Rival> rivals = new ArrayList<>();
    public final Conflict conflict;
    public final int difficulty;
    public final Pathfinder paths;
    public final Diplomacy diplomacy = new Diplomacy();
    private final long seed;

    public Region(BattleMap map, Settlements settlements, Remnants remnants, long seed, int difficulty) {
        this.map = map;
        this.settlements = settlements;
        this.difficulty = difficulty;
        Random rng = new Random(seed ^ 0x3C6EF372L);

        Pathfinder paths = new Pathfinder(map);
        this.paths = paths;
        List<float[]> sites = new ArrayList<>();
        for (Settlement s : settlements.all()) {
            sites.add(new float[]{s.x, s.z});
        }
        paths.preferPopulated(sites);
        // The roads the villages wore between them long before any war.
        Roads.lay(map, paths, settlements.all());
        // And the places older than the villages: a ruin, the stones, a shrine.
        map.setLandmarks(Landmarks.place(map, paths, settlements.all(), seed));
        Beacons.place(map, paths, settlements.all(), seed);
        Set<String> used = new HashSet<>();
        for (Settlement s : settlements.all()) {
            String n;
            do {
                n = Names.village(rng);
            } while (!used.add(n));
            s.name = n;
            s.owner = Faction.NEUTRAL;
        }

        // Two houses contend for every region from the start, three in the
        // harder ones; they fight each other as well as the player.
        int rivalCount = rivalCount(difficulty);
        List<Settlement> pool = new ArrayList<>();
        for (Settlement s : settlements.all()) {
            s.reachable = paths.componentAt(s.x, s.z) == paths.mainComponent();
            if (s.reachable) {
                pool.add(s);
            }
        }
        int villagesEach = Math.max(1, (pool.size() + 1) / 2 / rivalCount);
        List<float[]> rivalCamps = new ArrayList<>();
        for (int r = 0; r < rivalCount && !pool.isEmpty(); r++) {
            Faction house = Faction.RIVALS[r % Faction.RIVALS.length];
            // Houses start apart: each home is the free village farthest
            // from the homes already taken.
            Settlement home = rivalCamps.isEmpty() ? pool.get(rng.nextInt(pool.size()))
                    : farthest(pool, rivalCamps);
            pool.remove(home);
            claim(home, house, difficulty, rng);
            for (int k = 1; k < villagesEach && !pool.isEmpty(); k++) {
                Settlement near = nearest(pool, home.x, home.z);
                pool.remove(near);
                claim(near, house, difficulty, rng);
            }
            rivalCamps.add(new float[]{home.x + home.radius + 10f, home.z});
        }

        float[] camp = null;
        for (float min : new float[]{150f, 120f, 90f, 60f}) {
            camp = Warband.findCamp(map, settlements, rng, min, Float.NaN, Float.NaN, paths);
            // Not inside an old fort: the player should choose to take it,
            // not wake up in it.
            if (farFromAll(camp, min) && map.landmarks().near(Landmarks.Kind.RUIN, camp[0], camp[1], 30f) == null) {
                break;
            }
        }
        player = new Warband(map, Faction.PLAYER, camp[0], camp[1], seed, 8);
        player.captain.name = "";
        bands.add(player);

        for (int r = 0; r < rivalCamps.size(); r++) {
            float[] want = rivalCamps.get(r);
            float[] at = Warband.findCamp(map, settlements, rng, 8f, want[0], want[1], paths);
            int men = Math.min(14, 4 + difficulty / 2);
            Warband rival = new Warband(map, Faction.RIVALS[r % Faction.RIVALS.length], at[0], at[1],
                    seed + 101L * (r + 1), men);
            rival.campfireLit = false;
            rival.captain.name = Names.captain(rng);
            float armed = Math.min(0.85f, 0.12f * difficulty);
            for (Warband.Soldier s : rival.soldiers()) {
                if (rng.nextFloat() < armed) {
                    float roll = rng.nextFloat();
                    s.weapon = roll < 0.45f ? Settlement.Weapon.SPEAR
                            : (roll < 0.75f ? Settlement.Weapon.BOW : Settlement.Weapon.SWORD);
                }
            }
            rival.food = 60f;
            bands.add(rival);
            Rival ai = new Rival(rival, settlements, player, seed * 31 + r, difficulty, diplomacy);
            ai.setBands(bands);
            rivals.add(ai);
        }

        for (Warband b : bands) {
            b.setPathfinder(paths);
            b.setSettlements(settlements);
        }
        rewire();
        conflict = new Conflict(map, settlements, bands, remnants, seed);
        conflict.setDiplomacy(diplomacy);
        diplomacy.setBands(bands);
        this.seed = seed;
    }

    /**
     * Hooks that are functions rather than data - who is at peace with whom
     * - and so are not saved; set again on creation and after loading.
     */
    /** Null in a save from before the traders kept count; see rewire. */
    private TradeRoads roads;

    public TradeRoads tradeRoads() {
        return roads;
    }

    private transient List<Object[]> delivered;

    /** Orders of arms handed over since the last call, as {band, village, how many}. */
    public List<Object[]> drainDeliveries() {
        if (delivered == null) {
            return java.util.Collections.emptyList();
        }
        List<Object[]> out = delivered;
        delivered = null;
        return out;
    }

    /** Arms made to order go to the first band of the buyer's side to come by. */
    private void orders() {
        for (Settlement s : settlements.all()) {
            if (s.orderedBy != null && s.orderReady > 0) {
                for (Warband b : bands) {
                    int n = b.alive() && !b.dissolved ? b.collectOrder(s) : 0;
                    if (n > 0) {
                        if (delivered == null) {
                            delivered = new ArrayList<>();
                        }
                        delivered.add(new Object[]{b, s, n});
                        break;
                    }
                }
            }
        }
    }

    /** Bands on their rounds; null when there are none. */
    private List<Patrol> patrols;
    private transient List<Patrol.News> patrolNews;

    /** Sends a band on a round of its side's places, by way of {@code first} when given; null when there are too few. */
    public Patrol startPatrol(Warband b, Landmarks.Site first) {
        endPatrol(b);
        Patrol p = Patrol.of(b, map, settlements, first);
        if (p != null) {
            if (patrols == null) {
                patrols = new ArrayList<>();
            }
            patrols.add(p);
        }
        return p;
    }

    /** Any other order ends a patrol. */
    public void endPatrol(Warband b) {
        if (patrols != null) {
            patrols.removeIf(p -> p.band == b);
        }
    }

    public boolean patrolling(Warband b) {
        return patrolOf(b) != null;
    }

    /** The round a band is on, or null. */
    public Patrol patrolOf(Warband b) {
        if (patrols != null) {
            for (Patrol p : patrols) {
                if (p.band == b) {
                    return p;
                }
            }
        }
        return null;
    }

    public List<Patrol.News> drainPatrolNews() {
        if (patrolNews == null) {
            return java.util.Collections.emptyList();
        }
        List<Patrol.News> out = patrolNews;
        patrolNews = null;
        return out;
    }

    private void patrols(float gameDays) {
        if (patrols == null || patrols.isEmpty()) {
            return;
        }
        patrols.removeIf(p -> !p.band.alive() || p.band.dissolved || !bands.contains(p.band));
        for (Patrol p : patrols) {
            Patrol.News n = p.advance(gameDays, bands, settlements, diplomacy::atPeace);
            if (n != null) {
                if (patrolNews == null) {
                    patrolNews = new ArrayList<>();
                }
                patrolNews.add(n);
            }
        }
    }

    private transient Beacons beacons;

    public Beacons beacons() {
        return beacons;
    }

    /**
     * The captain lights his own beacon: his villages are put on guard and
     * his lieutenants break off and march to him.
     *
     * @return how many lieutenants are coming, or -1 when there is nothing to light
     */
    public int callToBeacon(Warband by) {
        Landmarks.Site site = beacons.call(by);
        if (site == null) {
            return -1;
        }
        int n = 0;
        for (Warband b : bands) {
            if (b != by && b.faction == by.faction && b.alive() && !b.dissolved) {
                endPatrol(b);
                b.orderMove(site.x + 3f, site.z + 3f);
                n++;
            }
        }
        return n;
    }

    public void rewire() {
        settlements.deposits();
        settlements.ensureHalls();
        settlements.setPathfinder(paths);
        java.util.function.BiPredicate<Faction, Faction> peace = diplomacy::atPeace;
        for (Warband b : bands) {
            b.setPeace(peace);
        }
        settlements.setPeace(peace);
        // A save from before the beacons gets its hills here.
        Beacons.place(map, paths, settlements.all(), seed);
        beacons = new Beacons(map, settlements, peace);
        beacons.daily();
        settlements.setBeacons(beacons);
        if (roads == null) {
            roads = new TradeRoads();
        }
    }

    // ------------------------------------------------------------- outlaws

    public final List<Bandits> outlaws = new ArrayList<>();
    public final Petitions petitions = new Petitions();
    private transient Fauna fauna;
    private float banditTimer = 12f;
    /** From the region's traits: outlaw country breeds gangs faster and bigger. */
    private transient float outlawWait = 1f;
    private transient int outlawMen;

    private transient RegionTraits traits;
    private transient boolean downpour;

    public void setTraits(RegionTraits traits) {
        this.traits = traits;
        outlawWait = traits.outlawWait();
        outlawMen = traits.outlawMen();
    }

    public RegionTraits traits() {
        return traits;
    }

    /** Heavy rain falling now; the rivals' judgement takes it in. */
    public void setDownpour(boolean downpour) {
        this.downpour = downpour;
    }

    /** Gangs that formed since the last call, for the news. */
    private final List<Warband> gangs = new ArrayList<>();

    public List<Warband> drainGangs() {
        if (gangs.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<Warband> out = new ArrayList<>(gangs);
        gangs.clear();
        return out;
    }

    /**
     * Outlaws: one gang at a time haunts a region. When it is wiped out
     * another forms in the wilds a month or so later, out of the hungry and
     * the deserters every war leaves behind.
     */
    private void outlaws(double day) {
        for (Bandits b : outlaws) {
            b.setFauna(fauna);
            b.think(day);
            if (b.band().alive() && b.brokenUp(1f)) {
                b.band().dissolved = true;
            }
        }
        outlaws.removeIf(b -> b.band().dissolved
                || (!b.band().alive() && b.band().soldiers().isEmpty()));
        // Outlaw country can carry two gangs at once; elsewhere one is plenty.
        if (outlaws.size() >= (outlawMen > 0 ? 2 : 1)) {
            return;
        }
        banditTimer -= 1f;
        if (banditTimer > 0f) {
            return;
        }
        Random rng = new Random(seed ^ (long) (day * 7919));
        banditTimer = (30f + rng.nextFloat() * 20f) * outlawWait;
        // Outlaws den up where the wood is thickest: a dozen likely spots,
        // the most hidden one taken.
        float[] den = Warband.findCamp(map, settlements, rng, 80f, Float.NaN, Float.NaN, paths);
        float denCover = Concealment.cover(map, den[0], den[1]);
        for (int k = 0; k < 12; k++) {
            float[] other = Warband.findCamp(map, settlements, rng, 80f, Float.NaN, Float.NaN, paths);
            float c = Concealment.cover(map, other[0], other[1]);
            if (c > denCover) {
                denCover = c;
                den = other;
            }
        }
        int men = Math.min(8, 4 + difficulty / 2) + outlawMen;
        Warband gang = new Warband(map, Faction.BANDIT, den[0], den[1], seed + (long) day * 37L, men);
        gang.captain.name = Names.captain(rng);
        gang.food = 20f;
        for (Warband.Soldier s : gang.soldiers()) {
            if (rng.nextFloat() < 0.45f) {
                s.weapon = rng.nextBoolean() ? Settlement.Weapon.SPEAR : Settlement.Weapon.BOW;
            }
        }
        gang.setPathfinder(paths);
        gang.setSettlements(settlements);
        gang.setPeace(diplomacy::atPeace);
        gang.campfireLit = false;
        bands.add(gang);
        outlaws.add(new Bandits(gang, settlements, bands, den, seed ^ (long) day));
        gangs.add(gang);
    }

    /** Days a leaderless house waits before a new lord comes forward. */
    private static final float INTERREGNUM = 6f;
    private final float[] leaderless = new float[Faction.values().length];

    /** New lords raised since the last call, for the news. */
    private final List<Warband> risen = new ArrayList<>();

    public List<Warband> drainRisen() {
        if (risen.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<Warband> out = new ArrayList<>(risen);
        risen.clear();
        return out;
    }

    /**
     * A house that still holds villages but has lost every captain does not
     * simply stop: after a few days a new lord rises in its biggest village
     * and gathers men from it. A house ends when its last village falls.
     */
    private void successions(double day) {
        for (Faction f : Faction.RIVALS) {
            boolean led = false;
            for (Warband b : bands) {
                if (b.faction == f && b.alive() && !b.dissolved) {
                    led = true;
                    break;
                }
            }
            Settlement seat = null;
            for (Settlement s : settlements.all()) {
                if (s.owner == f && s.reachable && (seat == null || s.population() > seat.population())) {
                    seat = s;
                }
            }
            if (led || seat == null || seat.population() < 5) {
                leaderless[f.ordinal()] = 0f;
                continue;
            }
            leaderless[f.ordinal()] += 1f;
            if (leaderless[f.ordinal()] < INTERREGNUM) {
                continue;
            }
            leaderless[f.ordinal()] = 0f;
            Random rng = new Random(seed ^ (long) (day * 977));
            float[] at = Warband.findCamp(map, settlements, rng, 6f, seat.x + seat.radius + 6f, seat.z, paths);
            Warband lord = new Warband(map, f, at[0], at[1], seed + (long) day * 131L, 0);
            lord.captain.name = Names.captain(rng);
            lord.food = Math.min(40f, seat.food * 0.5f);
            seat.food -= lord.food;
            lord.setPathfinder(paths);
            lord.setSettlements(settlements);
            lord.setPeace(diplomacy::atPeace);
            lord.recruit(seat, 4);
            bands.add(lord);
            Rival ai = new Rival(lord, settlements, player, seed * 31 + (long) day, difficulty, diplomacy);
            ai.setBands(bands);
            rivals.add(ai);
            risen.add(lord);
        }
    }

    /** Villages a region of this difficulty is founded with. */
    /** Houses that contend for a region from the start: two, three in the harder ones. */
    public static int rivalCount(int difficulty) {
        return difficulty >= 4 ? 3 : 2;
    }

    public static int villageCount(int difficulty) {
        // Room for two or three houses and still land left to win.
        return 6 + Math.min(3, difficulty / 2);
    }

    /** Villages on islets nobody can walk to do not count toward conquest. */
    public boolean reachable(Settlement s) {
        return s.reachable;
    }

    private static Settlement farthest(List<Settlement> list, List<float[]> from) {
        Settlement best = null;
        float bestD = -1f;
        for (Settlement s : list) {
            float d = Float.MAX_VALUE;
            for (float[] f : from) {
                d = Math.min(d, (s.x - f[0]) * (s.x - f[0]) + (s.z - f[1]) * (s.z - f[1]));
            }
            if (d > bestD) {
                bestD = d;
                best = s;
            }
        }
        return best;
    }

    private static void claim(Settlement s, Faction house, int difficulty, Random rng) {
        s.owner = house;
        s.loyalty = 0.7f;
        int arms = difficulty / 3 + rng.nextInt(2);
        for (int i = 0; i < arms; i++) {
            s.weapons[rng.nextInt(Settlement.Weapon.values().length)]++;
        }
    }

    private static Settlement nearest(List<Settlement> list, float x, float z) {
        Settlement best = null;
        float bestD = Float.MAX_VALUE;
        for (Settlement s : list) {
            float d = (s.x - x) * (s.x - x) + (s.z - z) * (s.z - z);
            if (d < bestD) {
                bestD = d;
                best = s;
            }
        }
        return best;
    }

    /** Farthest from its camp the player's band starts, marching in. */
    private static final float ENTRY_REACH = 55f;

    /**
     * Brings the player's band in from the side it came from instead of
     * finding it already camped: the men are set down on that side, up to
     * {@link #ENTRY_REACH} off (at the edge of the map when it is nearer),
     * in a short column, and ordered to march to the camp ground chosen for
     * them. The camp itself does not move.
     *
     * @param dx direction toward where the band came from, along x
     * @param dz the same along z
     * @return the camp ground the band marches to, or null when it was
     *     left where it stood
     */
    public float[] marchIn(float dx, float dz) {
        float len = (float) Math.hypot(dx, dz);
        if (len < 1e-3f || !player.captain.alive()) {
            return null;
        }
        dx /= len;
        dz /= len;
        float cx = player.captain.x, cz = player.captain.z;
        float span = BattleMap.span(), margin = 4f;
        // How far the ray from the camp runs before it leaves the map.
        float edge = Float.MAX_VALUE;
        if (dx > 1e-4f) {
            edge = Math.min(edge, (span - margin - cx) / dx);
        } else if (dx < -1e-4f) {
            edge = Math.min(edge, (margin - cx) / dx);
        }
        if (dz > 1e-4f) {
            edge = Math.min(edge, (span - margin - cz) / dz);
        } else if (dz < -1e-4f) {
            edge = Math.min(edge, (margin - cz) / dz);
        }
        int home = paths.componentAt(cx, cz);
        for (float d = Math.min(ENTRY_REACH, edge); d > 14f; d -= 2f) {
            float x = cx + dx * d, z = cz + dz * d;
            if (!Unit.passable(map, x, z, false) || paths.componentAt(x, z) != home) {
                continue;
            }
            player.captain.x = x;
            player.captain.z = z;
            player.captain.face(-dx, -dz);
            // The men in pairs behind him, on dry ground or at his heels.
            int k = 0;
            for (Warband.Soldier s : player.soldiers()) {
                float back = 1.6f + (k / 2) * 1.3f;
                float side = (k % 2 == 0 ? -0.7f : 0.7f);
                float sx = x + dx * back - dz * side, sz = z + dz * back + dx * side;
                if (!Unit.passable(map, sx, sz, false)) {
                    sx = x;
                    sz = z;
                }
                s.x = sx;
                s.z = sz;
                s.face(-dx, -dz);
                k++;
            }
            player.orderMove(cx, cz);
            return new float[] {cx, cz};
        }
        return null;
    }

    /**
     * Sends the player's band off the field once the region is won: to the
     * nearest edge of the map, or as far toward it as dry ground the band can
     * reach goes, so the victory ends with the men marching away in column
     * toward the next region instead of standing about.
     *
     * @return the point the band marches to, or null when it stays
     */
    public float[] marchOut() {
        if (!player.captain.alive()) {
            return null;
        }
        float cx = player.captain.x, cz = player.captain.z;
        float span = BattleMap.span(), margin = 3f;
        // The nearest side: left, right, top or bottom.
        float[][] sides = {{-1f, 0f, cx}, {1f, 0f, span - cx}, {0f, -1f, cz}, {0f, 1f, span - cz}};
        float[] side = sides[0];
        for (float[] s : sides) {
            if (s[2] < side[2]) {
                side = s;
            }
        }
        int home = paths.componentAt(cx, cz);
        for (float d = side[2] - margin; d > 8f; d -= 2f) {
            float x = cx + side[0] * d, z = cz + side[1] * d;
            if (Unit.passable(map, x, z, false) && paths.componentAt(x, z) == home) {
                player.orderMove(x, z);
                return new float[] {x, z};
            }
        }
        return null;
    }

    private boolean farFromAll(float[] p, float min) {
        for (Settlement s : settlements.all()) {
            float dx = s.x - p[0], dz = s.z - p[1];
            if (dx * dx + dz * dz < min * min) {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------- running

    public void advance(float gameDays, double day, Fauna fauna, float marchFactor) {
        this.fauna = fauna;
        if (fauna != null) {
            fauna.setPathfinder(paths);
        }
        patrols(gameDays);
        for (Warband b : bands) {
            b.advance(gameDays, fauna, marchFactor);
        }
        conflict.advance(gameDays, day);
        beacons.advance(gameDays, bands);
        roads.advance(map, paths, settlements, bands, diplomacy::atPeace);
        diplomacy.advance(gameDays);
        settlements.pedlars().advance(gameDays, settlements, map, paths, bands, player);
    }

    // --------------------------------------------------------- lieutenants

    /** Player lieutenants allowed at once, as in Powermonger. */
    public static final int MAX_LIEUTENANTS = 3;

    public int lieutenantsOf(Warband lord) {
        int n = 0;
        for (Warband b : bands) {
            if (b.leader == lord && b.alive() && !b.dissolved) {
                n++;
            }
        }
        return n;
    }

    /**
     * Splits a band under a new lieutenant.
     *
     * @return the detachment, or null when the band is too small or the lord
     *         already has as many lieutenants as he can keep
     */
    public Warband promote(Warband lord) {
        Warband top = lord.lieutenant && lord.leader != null ? lord.leader : lord;
        if (lieutenantsOf(top) >= MAX_LIEUTENANTS) {
            return null;
        }
        Warband d = lord.split();
        if (d == null) {
            return null;
        }
        d.leader = top;
        d.captain.name = Names.captain(new java.util.Random(seed + bands.size() * 7919L));
        bands.add(d);
        return d;
    }

    /** Folds a lieutenant back into his lord's band; they must be close. */
    public boolean merge(Warband lieutenant) {
        if (lieutenant == null || !lieutenant.lieutenant || lieutenant.leader == null
                || !lieutenant.leader.alive()
                || lieutenant.captain.distanceTo(lieutenant.leader.captain) > 16f) {
            return false;
        }
        lieutenant.leader.absorb(lieutenant);
        bands.remove(lieutenant);
        return true;
    }

    /**
     * Winter quarters, in any season: a band camped beside one of its own
     * villages is fed from that village's store - a cart a day, as much as
     * the village can spare without going hungry itself. Quartering is a
     * burden, though, and a village that feeds an army grumbles a little.
     */
    /**
     * A village with its lord's army close by sleeps easier: loyalty creeps
     * up for every day the banner stands near it. Holding a region is then
     * also a matter of being seen in it, not only of having taken it once.
     */
    private void garrisons() {
        for (Settlement s : settlements.all()) {
            if (s.population() == 0 || s.alarm > 0f) {
                continue;
            }
            for (Warband b : bands) {
                if (b.alive() && !b.dissolved && b.faction == s.owner
                        && b.captain.distanceTo(s.x, s.z) < s.radius + 28f) {
                    s.loyalty = Math.min(1f, s.loyalty + 0.02f);
                    break;
                }
            }
        }
    }

    private void quarters() {
        for (Warband b : bands) {
            if (!b.alive() || b.dissolved || !b.faction.isLord() || !b.isCamped()) {
                continue;
            }
            float daily = (1 + b.strength()) * 0.16f;
            float want = daily * 10f - b.food;
            if (want <= 0f) {
                continue;
            }
            Settlement best = null;
            float bestD = Float.MAX_VALUE;
            for (Settlement s : settlements.all()) {
                if (s.owner != b.faction || s.population() == 0) {
                    continue;
                }
                float d = b.captain.distanceTo(s.x, s.z);
                if (d < s.radius + 22f && d < bestD) {
                    bestD = d;
                    best = s;
                }
            }
            if (best == null) {
                continue;
            }
            float spare = best.food - best.population() * 1.5f;
            if (spare <= 0f) {
                continue;
            }
            float give = Math.min(want, Math.max(daily, spare * 0.25f));
            give = Math.min(give, spare);
            best.food -= give;
            b.food += give;
            best.loyalty = Math.max(0f, best.loyalty - 0.004f);
        }
    }

    /** Once-a-day and twice-a-day decisions. */
    private double lastTalk = -1;
    private final Random talk = new Random();

    // ---------------------------------------------------------------- burning bridges

    /** Bridges burnt since the last call: {site, faction}. */
    private transient List<Object[]> burnt;

    public List<Object[]> drainBurnt() {
        if (burnt == null || burnt.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<Object[]> out = new ArrayList<>(burnt);
        burnt.clear();
        return out;
    }

    /**
     * Fires the bridge nearest a band's captain, if he stands at one: the
     * deck burns, the river is a barrier again, and routes find another way.
     *
     * @return the bridge burnt, or null when there was none close enough
     */
    public float[] burnBridge(Warband b) {
        float[] bridge = map.bridgeNear(b.x(), b.z(), 8f);
        if (bridge == null) {
            return null;
        }
        map.burnBridge(bridge);
        paths.refresh(bridge[0], bridge[1], bridge[4] + 8f);
        if (burnt == null) {
            burnt = new ArrayList<>();
        }
        burnt.add(new Object[]{bridge, b.faction});
        return bridge;
    }

    // ---------------------------------------------------------------- floods

    /** The rivers in spate; made on first use so old saves get them too. */
    private Floods floods;

    public Floods floods() {
        if (floods == null) {
            floods = new Floods();
        }
        if (!floods.attached()) {
            floods.attach(map);
        }
        return floods;
    }

    // ---------------------------------------------------------------- forts

    /** Days of work for eight men to make a ruin a fort. */
    private static final float FORT_DAYS = 6f;

    /** Forts raised or taken since the last call: {site, faction, taken?}. */
    private transient List<Object[]> fortNews;

    public List<Object[]> drainFortNews() {
        if (fortNews == null || fortNews.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<Object[]> out = new ArrayList<>(fortNews);
        fortNews.clear();
        return out;
    }

    /**
     * A band that camps or holds in a ruin and has it to itself puts its men
     * to work: the walls are made good and a palisade goes up along the gaps.
     * Eight men take about six days. A fort with nobody of its own in it
     * passes to whoever camps in it next.
     */
    private void fortify() {
        for (Landmarks.Site site : map.landmarks().all()) {
            if (site.kind != Landmarks.Kind.RUIN) {
                continue;
            }
            Warband here = null;
            boolean contested = false;
            boolean ownerPresent = false;
            for (Warband b : bands) {
                if (!b.alive() || b.captain.distanceTo(site.x, site.z) > Landmarks.RUIN_REACH + 2f) {
                    continue;
                }
                if (b.faction == site.owner) {
                    ownerPresent = true;
                }
                if (b.faction == Faction.BANDIT || !(b.isCamped() || b.holding)) {
                    continue;
                }
                if (here != null && here.faction != b.faction) {
                    contested = true;
                }
                here = b;
            }
            if (here == null || contested) {
                continue;
            }
            if (site.owner != null && site.owner != here.faction) {
                if (ownerPresent) {
                    continue;
                }
                // Walls with nobody on them change hands without a blow.
                boolean wasFort = site.fortified();
                site.owner = here.faction;
                if (wasFort) {
                    news(site, here.faction, true);
                }
                continue;
            }
            site.owner = here.faction;
            if (site.work < 1f) {
                float men = Math.max(1, here.strength());
                site.work = Math.min(1f, site.work + men / (8f * FORT_DAYS));
                // Hungry work: the men eat more while they dig and haul.
                here.food = Math.max(0f, here.food - men * 0.15f);
                if (site.work >= 1f) {
                    news(site, here.faction, false);
                }
            }
        }
    }

    private void news(Landmarks.Site site, Faction faction, boolean taken) {
        if (fortNews == null) {
            fortNews = new ArrayList<>();
        }
        fortNews.add(new Object[]{site, faction, taken});
    }

    public void simulate(double day) {
        boolean harsh = traits != null && traits.has(RegionTraits.Trait.HARSH);
        for (Warband b : bands) {
            b.setHarshWinters(harsh);
            b.simulate(day);
        }
        if (day - lastTalk >= 1.0) {
            lastTalk = day;
            diplomacy.rivalsTalk(talk, conquest());
            successions(day);
            outlaws(day);
            settlements.pedlars().simulate(day, settlements, map, paths);
            petitions.daily(settlements, bands, fauna);
            quarters();
            garrisons();
            fortify();
            orders();
            beacons.daily();
            roads.daily(map, settlements, bands);
            floods().day(com.crownandblade.core.GameClock.seasonOf(day), downpour ? 1f : 0f,
                    traits != null && traits.has(RegionTraits.Trait.WET));
        }
        java.util.List<Rival> born = new ArrayList<>();
        for (Rival r : rivals) {
            r.setFauna(fauna);
            r.setBurner(this::burnBridge);
            r.setConditions(traits, downpour);
            r.think(day);
            // A rival grown strong sends a lieutenant off to take villages
            // while he holds his ground.
            Warband b = r.band();
            if (b.alive() && !b.lieutenant && b.strength() >= 12 && lieutenantsOf(b) == 0) {
                Warband d = promote(b);
                if (d != null) {
                    d.setPeace(diplomacy::atPeace);
                    Rival ai = new Rival(d, settlements, player, seed + day2seed(day), difficulty, diplomacy);
                    ai.setBands(bands);
                    born.add(ai);
                }
            }
        }
        rivals.addAll(born);
        rivals.removeIf(r -> r.band().dissolved || (!r.band().alive() && r.band().lieutenant));
        bands.removeIf(b -> b.dissolved || (b != player && !b.alive() && b.soldiers().isEmpty()
                && b.captainBuried && !conflict.corpses().contains(b.captain)));
        rivals.removeIf(r -> !bands.contains(r.band()));
        conflict.collectRevolts();
    }

    // ------------------------------------------------------------- scoring

    /** Share of living villagers under the player's banner, 0..1. */
    public float conquest() {
        int total = 0, ours = 0;
        for (Settlement s : settlements.all()) {
            if (!reachable(s)) {
                continue;
            }
            int p = s.population();
            total += p;
            if (s.owner == Faction.PLAYER) {
                ours += p;
            }
        }
        // Nobody left to hold out - no reachable village, or all of them
        // emptied by war and plague - is a region with nothing to conquer,
        // not one that can never be won.
        return total == 0 ? 1f : ours / (float) total;
    }

    public boolean won() {
        return player.alive() && conquest() >= VICTORY_SHARE;
    }

    public boolean lost() {
        return !player.alive();
    }

    public int villagesOwned(Faction f) {
        int n = 0;
        for (Settlement s : settlements.all()) {
            if (s.owner == f) {
                n++;
            }
        }
        return n;
    }

    /** The band whose captain or soldier is closest to a point, or null. */
    public Warband bandNear(float x, float z, float radius) {
        Warband best = null;
        float bestD = radius * radius;
        for (Warband b : bands) {
            if (b.captain.alive()) {
                float d = sq(b.captain.x - x) + sq(b.captain.z - z);
                if (d < bestD) {
                    bestD = d;
                    best = b;
                }
            }
        }
        return best;
    }

    private static long day2seed(double day) {
        return (long) (day * 1000.0);
    }

    private static float sq(float v) {
        return v * v;
    }
}
