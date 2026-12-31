package com.crownandblade.world;

import com.crownandblade.core.GameClock;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Every village on a region, and the work its people do.
 *
 * Placement is scored rather than random. A village needs flat dry ground for
 * its houses, grass around it for fields and grazing, and ideally water in
 * reach - the same things that decided where real villages went. Candidates are
 * sampled and the best kept, with a spacing rule so two villages never share
 * the same meadow.
 *
 * The work cycle is deliberately the same shape for every trade: walk out,
 * work, walk back, drop food. Only the target and the yield differ. That keeps
 * four occupations in one state machine and means adding a fifth later costs a
 * case label rather than a system.
 */
public final class Settlements implements java.io.Serializable {
    private static final long serialVersionUID = 1L;


    private static final int CANDIDATES = 900;

    /**
     * World units two villages must keep between them.
     */
    private static final float SPACING = 110f;

    /**
     * How far a worker will travel from home before giving up on a target.
     */
    private static final float WORK_RANGE = 70f;

    private static final float WALK_SPEED = 15f;

    private final BattleMap map;
    private final Random rng;
    private final List<Settlement> settlements = new ArrayList<>();

    private double lastPassDay = -1;
    private Remnants remnants;

    private transient java.util.function.BiPredicate<Faction, Faction> peace;

    public void setPeace(java.util.function.BiPredicate<Faction, Faction> peace) {
        this.peace = peace;
    }

    /** Villages that will deal with each other: same lord, the unaligned, or a truce. */
    public boolean friendly(Faction a, Faction b) {
        return a == b || a == Faction.NEUTRAL || b == Faction.NEUTRAL
                || (peace != null && peace.test(a, b));
    }

    /** Travelling merchants on the roads; null in old saves until first asked for. */
    private Pedlars pedlars;

    public Pedlars pedlars() {
        if (pedlars == null) {
            pedlars = new Pedlars(rng.nextLong());
        }
        return pedlars;
    }

    /** A caravan that reached its market since the last call. */
    public static final class Trade implements java.io.Serializable {
        private static final long serialVersionUID = 1L;


        public final Settlement from, to;
        public final float food, wood;
        /** What went out: 0 food paid in timber, 1 timber paid in food, 2 iron paid in food. */
        public final int cargo;

        Trade(Settlement from, Settlement to, float food, float wood) {
            this(from, to, food, wood, 0);
        }

        /** For timber and iron: {@code goods} went out, {@code food} came back. */
        Trade(Settlement from, Settlement to, float food, float goods, int cargo) {
            this.from = from;
            this.to = to;
            this.food = food;
            this.wood = goods;
            this.cargo = cargo;
        }
    }

    private final List<Trade> trades = new ArrayList<>();

    public List<Trade> drainTrades() {
        if (trades.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<Trade> out = new ArrayList<>(trades);
        trades.clear();
        return out;
    }

    /**
     * Villages trade their surplus. A village with more grain than it can eat
     * sends a carrier with a load of it to a hungry neighbour it is on good
     * terms with, and he comes back with timber in payment. A famine next
     * door is answered by the market, not only by the sword - and a war
     * between their lords closes the road.
     */
    private void sendCaravan(Settlement s) {
        int pop = s.population();
        if (pop < 4 || s.alarm > 0f) {
            return;
        }
        for (Settlement.Villager v : s.villagers) {
            if (v.tradeTo != null && v.alive()) {
                return;
            }
        }
        if (sendGoods(s)) {
            return;
        }
        if (s.food < pop * 4f) {
            return;
        }
        Settlement best = null;
        float bestNeed = 0f;
        for (Settlement o : settlements) {
            if (o == s || o.population() == 0 || o.alarm > 0f || !o.reachable
                    || !friendly(s.owner, o.owner)) {
                continue;
            }
            float d = (float) Math.hypot(o.x - s.x, o.z - s.z);
            float need = o.population() * 3.5f - o.food;
            if (d < 220f && need > 3f && need / (1f + d / 120f) > bestNeed) {
                bestNeed = need / (1f + d / 120f);
                best = o;
            }
        }
        if (best == null) {
            return;
        }
        for (Settlement.Villager v : s.villagers) {
            if (v.alive() && !v.female && !v.militia && !v.working && !v.carrying && v.fetching == null && v.stoking == null
                    && !v.crafting && !v.picking
                    && v.prey == null && Float.isNaN(v.claimX) && !v.hasBoat) {
                float load = Math.min(14f, s.food - pop * 3f);
                s.food -= load;
                v.tradeTo = best;
                v.tradeBack = false;
                v.carrying = true;
                v.load = load;
                v.hasWorkSite = true;
                v.targetX = best.x + 2f;
                v.targetZ = best.z + 2f;
                return;
            }
        }
    }

    /** Villages this close to their lord's fort keep faith more easily. */
    private static final float FORT_SWAY = 100f;

    /** Cargo of a carrier with fleeces. */
    private static final int WOOL = 4;
    /** Wool a village keeps for its own cloaks before it sells. */
    private static final float WOOL_KEEP = 10f;

    /** Cargo of a food carrier turned back before he sold it. */
    static final int UNSOLD_FOOD = -3;
    /** Timber a woodcutters' village keeps for itself before it sells. */
    private static final float TIMBER_KEEP = 14f;
    /** Iron a mining village keeps for its own smith. */
    private static final float IRON_KEEP = 6f;

    /**
     * A village known for timber or iron sends its surplus to a neighbour
     * short of it, for food: the woodcutters eat the farmers' grain, and the
     * farmers build and forge with the woodcutters' logs and the miners' ore.
     */
    private boolean sendGoods(Settlement s) {
        int cargo;
        float spare;
        if (s.craft == Settlement.Craft.TIMBER && s.wood > TIMBER_KEEP + 4f) {
            cargo = 1;
            spare = Math.min(10f, s.wood - TIMBER_KEEP);
        } else if (s.craft == Settlement.Craft.MINING && s.iron > IRON_KEEP + 2f) {
            cargo = 2;
            spare = Math.min(6f, s.iron - IRON_KEEP);
        } else if (s.wool > WOOL_KEEP + 4f) {
            // A flock village sells its fleeces to the villages without one.
            cargo = WOOL;
            spare = Math.min(8f, s.wool - WOOL_KEEP);
        } else {
            return false;
        }
        Settlement best = null;
        float bestNeed = 0f;
        for (Settlement o : settlements) {
            if (o == s || o.population() < 4 || o.alarm > 0f || !o.reachable
                    || !friendly(s.owner, o.owner) || (cargo != WOOL && o.craft == s.craft)) {
                continue;
            }
            float d = (float) Math.hypot(o.x - s.x, o.z - s.z);
            // Who wants it: a village with little of it and food to pay with.
            float stock = cargo == 1 ? o.wood : cargo == WOOL ? o.wool * 2f : o.iron * 3f;
            float need = (12f - stock) * Math.min(1f, (o.food - o.population() * 2f) / 10f);
            if (d < 220f && need > 2f && need / (1f + d / 120f) > bestNeed) {
                bestNeed = need / (1f + d / 120f);
                best = o;
            }
        }
        if (best == null) {
            return false;
        }
        for (Settlement.Villager v : s.villagers) {
            if (v.alive() && !v.female && !v.militia && !v.working && !v.carrying && v.fetching == null && v.stoking == null
                    && !v.crafting && !v.picking
                    && v.prey == null && Float.isNaN(v.claimX) && !v.hasBoat) {
                if (cargo == 1) {
                    s.wood -= spare;
                } else if (cargo == WOOL) {
                    s.wool -= spare;
                } else {
                    s.iron -= spare;
                }
                v.tradeTo = best;
                v.tradeBack = false;
                v.cargo = cargo;
                v.carrying = true;
                v.load = spare;
                v.hasWorkSite = true;
                v.targetX = best.x + 2f;
                v.targetZ = best.z + 2f;
                return true;
            }
        }
        return false;
    }

    /** Trees in an orchard, and the food each bears in a year. */
    private static final int ORCHARD_ROWS = 2, ORCHARD_FILES = 5;
    private static final float FRUIT_PER_TREE = 1.8f;
    /** A basketful, and the most people picking at once. */
    private static final float BASKET = 1.8f;
    private static final int PICKERS = 3;

    /**
     * Lays out an orchard beside a farming village: two rows of apple trees
     * on level open ground outside the ring of houses, clear of fields,
     * roads and other people's land.
     */
    private void plantOrchard(Settlement s) {
        s.orchardTried = true;
        Settlement.House hall = s.hall();
        boolean farms = hall != null && hall.trade == Settlement.Craft.FARMING;
        if (!farms && !(s.style == Settlement.Style.FRAMED && s.id % 2 == 0)) {
            return;
        }
        for (int k = 0; k < 48; k++) {
            double a = k * 2.39996;
            float d = s.radius + 21f + (k % 4) * 4f;
            float cx = s.x + (float) Math.cos(a) * d, cz = s.z + (float) Math.sin(a) * d;
            boolean clear = true;
            for (Settlement o : settlements) {
                clear &= o == s || Math.hypot(o.x - cx, o.z - cz) > o.radius + 26f;
                for (Settlement.Field f : o.fields) {
                    clear &= Math.hypot(f.x - cx, f.z - cz) > Math.max(f.halfWidth, f.halfDepth) + 8.5f;
                }
                for (Settlement.House h : o.houses) {
                    clear &= Math.hypot(h.x - cx, h.z - cz) > 11f;
                }
            }
            if (!clear || map.landmarks().occupied(cx, cz, 9f)) {
                continue;
            }
            // The rows run along the slope of the ring, square to the village.
            float ux = (float) -Math.sin(a), uz = (float) Math.cos(a), vx = (float) Math.cos(a), vz = (float) Math.sin(a);
            List<float[]> trees = new ArrayList<>();
            float low = Float.MAX_VALUE, high = -Float.MAX_VALUE;
            for (int row = 0; row < ORCHARD_ROWS; row++) {
                for (int file = 0; file < ORCHARD_FILES; file++) {
                    float along = (file - (ORCHARD_FILES - 1) * 0.5f) * 3.1f, across = (row - 0.5f) * 3.6f;
                    float x = cx + ux * along + vx * across, z = cz + uz * along + vz * across;
                    if (x < 4f || z < 4f || x > BattleMap.VERTS - 5 || z > BattleMap.VERTS - 5
                            || !Unit.passable(map, x, z, false) || map.marshAt(x, z) > 0.1f
                            || map.tracks().roadAt(x, z) > 0.05f || map.isCrossing(x, z)) {
                        clear = false;
                        break;
                    }
                    low = Math.min(low, map.elevationAt(x, z));
                    high = Math.max(high, map.elevationAt(x, z));
                    trees.add(new float[]{x, z, (row * 7 + file * 5 + s.id) % 3});
                }
            }
            if (!clear || high - low > 2.6f) {
                continue;
            }
            s.orchard = trees;
            s.orchardAt = new float[]{cx, cz, 9f};
            return;
        }
    }

    /** Fruit sets once a year, and what is not picked by winter is lost. */
    private void bear(Settlement s, double day) {
        if (s.orchard == null) {
            return;
        }
        int year = (int) (day / 160.0);
        if (season == GameClock.Season.AUTUMN && s.fruitYear != year) {
            s.fruitYear = year;
            s.fruit = s.orchard.size() * FRUIT_PER_TREE;
        } else if (season == GameClock.Season.WINTER) {
            s.fruit = 0f;
        }
    }

    /** Sends someone to pick apples, while there are any and not too many are at it. */
    private boolean toOrchard(Settlement s, Settlement.Villager v) {
        if (s.orchard == null || s.fruit < 1f || v.hasBoat || s.alarm > 0f || s.warning > 0f || s.sickDays > 0f) {
            return false;
        }
        int out = 0;
        for (Settlement.Villager o : s.villagers) {
            if (o.picking && o.alive()) {
                out++;
            }
        }
        if (out >= PICKERS) {
            return false;
        }
        float[] tree = s.orchard.get(rng.nextInt(s.orchard.size()));
        v.picking = true;
        v.hasWorkSite = true;
        v.targetX = tree[0] + 0.7f;
        v.targetZ = tree[1] + 0.7f;
        return true;
    }

    private boolean picking(Settlement s, Settlement.Villager v) {
        if (!v.picking) {
            return false;
        }
        if (v.working) {
            if (v.workLeft > 0f) {
                return true;
            }
            v.working = false;
            v.load = Math.min(BASKET, s.fruit);
            s.fruit -= v.load;
            v.carrying = v.load > 0f;
            v.targetX = s.x;
            v.targetZ = s.z;
            return true;
        }
        if (Math.abs(v.x - v.targetX) >= 2f || Math.abs(v.z - v.targetZ) >= 2f) {
            return true;
        }
        if (v.carrying || s.fruit <= 0f || Math.abs(v.targetX - s.x) + Math.abs(v.targetZ - s.z) < 1f) {
            if (v.carrying) {
                s.food += v.load;
                s.credit(Settlement.Craft.FARMING, v.load);
            }
            v.carrying = false;
            v.load = 0f;
            v.picking = false;
            v.hasWorkSite = false;
            return true;
        }
        v.working = true;
        v.workLeft = 0.5f;
        return true;
    }

    /** People at a fire at once; what one bucket does; and how fast they run with it. */
    private static final int BUCKETS = 8;
    private static final float BUCKET = 0.11f, RUN = 1.8f;
    private transient List<Object[]> fireNews;

    /** Fires put out since the last call as {village, house}; and buckets thrown as {null, x, z}. */
    public List<Object[]> drainFireNews() {
        if (fireNews == null) {
            return java.util.Collections.emptyList();
        }
        List<Object[]> out = fireNews;
        fireNews = null;
        return out;
    }

    /** One villager at a fire: to the well, to the flames and back, until it is out. */
    private void fightFire(Settlement s, Settlement.House h, Settlement.Villager v, int place, float gameDays) {
        v.working = false;
        double a = place * 0.785 + 0.4;
        float ring = v.bucket ? 3.4f : 1.5f;
        float gx = (v.bucket ? h.x : s.x) + (float) Math.cos(a) * ring;
        float gz = (v.bucket ? h.z : s.z) + (float) Math.sin(a) * ring;
        float moved = v.walkRouted(map, paths, gx, gz, WALK_SPEED * RUN, gameDays, 0.7f, false);
        if (moved > 0f) {
            v.setAct(v.bucket ? Unit.Act.CARRY : Unit.Act.WALK);
            return;
        }
        if (v.bucket) {
            v.face(h.x - v.x, h.z - v.z);
            if (v.distanceTo(h.x, h.z) < 6f) {
                h.doused += BUCKET;
                if (fireNews == null) {
                    fireNews = new ArrayList<>();
                }
                fireNews.add(new Object[]{null, v.x, v.z});
                if (h.doused >= 1f) {
                    h.burning = 0f;
                    h.doused = 0f;
                    fireNews.add(new Object[]{s, h});
                }
            }
        }
        v.bucket = !v.bucket;
    }

    /** Days the trade house stands empty before someone is taken off other work for it. */
    private static final float BENCH_WAIT = 2f;
    /** Days at the bench at a time. */
    private static final float BENCH_DAYS = 1.4f;

    /** Sends someone to work at the trade house, if it has stood empty for {@code wait} days. */
    private boolean toBench(Settlement s, Settlement.Villager v, float wait) {
        Settlement.House h = s.hall();
        if (h == null || s.benchIdle < wait || v.hasBoat || s.alarm > 0f || s.warning > 0f || s.sickDays > 0f
                || !s.keeps(h.trade)) {
            return false;
        }
        for (Settlement.Villager o : s.villagers) {
            if (o.crafting && o.alive()) {
                return false;
            }
        }
        float[] at = s.bench();
        if (!Unit.passable(map, at[0], at[1], false)) {
            return false;
        }
        s.benchIdle = 0f;
        v.crafting = true;
        v.hasWorkSite = true;
        v.targetX = at[0];
        v.targetZ = at[1];
        return true;
    }

    /** At the trade house: grain threshed, fish smoked, hides scraped, boards sawn, iron worked. */
    private boolean crafting(Settlement s, Settlement.Villager v) {
        if (!v.crafting) {
            return false;
        }
        Settlement.House h = s.hall();
        if (v.working) {
            if (v.workLeft > 0f) {
                return true;
            }
            v.working = false;
            if (h != null && s.keeps(h.trade)) {
                // About what he would have brought in from outside.
                switch (h.trade) {
                    case TIMBER:
                        s.wood += 1.5f;
                        s.credit(h.trade, 1.5f);
                        break;
                    case MINING:
                        s.iron = Math.min(30f, s.iron + 0.4f);
                        s.credit(h.trade, 1.6f);
                        break;
                    default:
                        s.food += 1.6f;
                        s.credit(h.trade, 1.6f);
                        break;
                }
            }
            v.crafting = false;
            v.hasWorkSite = false;
            return true;
        }
        if (Math.abs(v.x - v.targetX) >= 2f || Math.abs(v.z - v.targetZ) >= 2f) {
            return true;
        }
        float[] at = s.bench();
        if (at == null || !s.keeps(h.trade)) {
            v.crafting = false;
            v.hasWorkSite = false;
            return true;
        }
        v.face(at[2], at[3]);
        v.working = true;
        v.workLeft = BENCH_DAYS;
        return true;
    }

    /** Wood a village keeps for itself before it feeds a beacon. */
    private static final float BEACON_KEEP = 2f;

    private transient Beacons beacons;

    void setBeacons(Beacons beacons) {
        this.beacons = beacons;
    }

    /**
     * A man just home with his load goes up to the village's beacon with
     * wood from the store, when it stands short, there is wood to spare and
     * nobody is on the way already.
     */
    private boolean toBeacon(Settlement s, Settlement.Villager v) {
        Landmarks.Site site = s.beaconDue;
        if (site == null || v.female || v.hasBoat || s.alarm > 0f || s.warning > 0f || s.sickDays > 0f
                || s.wood < Beacons.LOAD + BEACON_KEEP) {
            return false;
        }
        for (Settlement.Villager o : s.villagers) {
            if (o.stoking != null && o.alive()) {
                return false;
            }
        }
        s.wood -= Beacons.LOAD;
        v.stoking = site;
        v.carrying = true;
        v.load = Beacons.LOAD;
        v.hasWorkSite = true;
        v.targetX = site.x + 1.6f;
        v.targetZ = site.z + 1.6f;
        return true;
    }

    /** Up the hill with the wood, a while stacking it, and home again. */
    private boolean stoking(Settlement s, Settlement.Villager v) {
        if (v.stoking == null) {
            return false;
        }
        if (v.working) {
            if (v.workLeft <= 0f) {
                v.working = false;
                v.targetX = s.x;
                v.targetZ = s.z;
            }
            return true;
        }
        if (Math.abs(v.x - v.targetX) >= 2f || Math.abs(v.z - v.targetZ) >= 2f) {
            return true;
        }
        if (v.carrying) {
            v.carrying = false;
            v.load = 0f;
            if (v.stoking.distanceTo(v.x, v.z) < 5f) {
                if (beacons != null) {
                    beacons.stacked(v.stoking);
                }
                v.face(v.stoking.x - v.x, v.stoking.z - v.z);
                v.working = true;
                v.workLeft = 0.7f;
                return true;
            }
            // The way was cut off: he brings the wood back.
            s.wood += Beacons.LOAD;
        }
        v.stoking = null;
        v.hasWorkSite = false;
        return true;
    }

    /** A carrier's day: deliver, take payment, come home, put it in the store. */
    private boolean trading(Settlement s, Settlement.Villager v) {
        if (v.tradeTo == null) {
            return false;
        }
        boolean there = Math.abs(v.x - v.targetX) < 2.5f && Math.abs(v.z - v.targetZ) < 2.5f;
        if (!there) {
            // The road closed - a war between their lords - and he turns back.
            if (!v.tradeBack && !friendly(s.owner, v.tradeTo.owner)) {
                turnBack(v);
                v.targetX = s.x;
                v.targetZ = s.z;
            }
            return true;
        }
        if (!v.tradeBack && v.cargo != 0) {
            // Timber or iron delivered; grain for the walk home. Iron is
            // dearer than logs.
            Settlement market = v.tradeTo;
            if (v.cargo == 1) {
                market.wood += v.load;
            } else if (v.cargo == WOOL) {
                market.wool = Math.min(Settlement.WOOL_CAP, market.wool + v.load);
            } else {
                market.iron += v.load;
            }
            float price = v.load * (v.cargo == 1 ? 0.9f : v.cargo == WOOL ? 1.5f : 2.5f);
            float pay = Math.max(0f, Math.min(price, market.food - market.population() * 2f));
            market.food -= pay;
            trades.add(new Trade(s, market, pay, v.load, v.cargo));
            v.load = pay;
            v.tradeBack = true;
            v.targetX = s.x;
            v.targetZ = s.z;
            return true;
        }
        if (!v.tradeBack) {
            Settlement market = v.tradeTo;
            market.food += v.load;
            float pay = Math.min(market.wood, v.load * 0.5f);
            market.wood -= pay;
            trades.add(new Trade(s, market, v.load, pay));
            v.load = pay;
            v.tradeBack = true;
            v.targetX = s.x;
            v.targetZ = s.z;
            return true;
        }
        unload(s, v);
        return true;
    }

    /** Calls a trader off his journey at home: what he carries goes into the store. */
    static void callOff(Settlement s, Settlement.Villager v) {
        if (!v.tradeBack) {
            turnBack(v);
        }
        unload(s, v);
    }

    /** Homeward without a sale: whatever he never sold comes home as it went out. */
    private static void turnBack(Settlement.Villager v) {
        v.tradeBack = true;
        v.cargo = v.cargo == 0 ? UNSOLD_FOOD : -v.cargo;
    }

    /** Home again: his load into the store, and the journey is over. */
    private static void unload(Settlement s, Settlement.Villager v) {
        if (v.cargo > 0 || v.cargo == UNSOLD_FOOD) {
            s.food += v.load;
        } else if (v.cargo == -2) {
            s.iron += v.load;
        } else if (v.cargo == -WOOL) {
            s.wool += v.load;
        } else {
            s.wood += v.load;
        }
        v.cargo = 0;
        v.load = 0f;
        v.carrying = false;
        v.tradeTo = null;
        v.tradeBack = false;
        v.tolled = false;
        v.leg = 0;
        v.browsing = 0f;
        v.hasWorkSite = false;
    }

    public Remnants remnants() {
        return remnants;
    }

    private Pathfinder paths;

    /** Hunters with bows stop this far off their quarry and shoot. */
    private static final float BOWSHOT = 7f;
    /** How near a river a field must lie to be a water meadow. */
    private static final float RIVER_MEADOW = 18f;
    /** How close a knife or a spear has to be to an animal to strike. */
    private static final float STAB_REACH = 0.8f;
    private final List<float[]> huntShots = new ArrayList<>();

    /** Arrows loosed by hunters since the last call, as {x0, z0, x1, z1}. */
    public List<float[]> drainHuntShots() {
        if (huntShots.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<float[]> out = new ArrayList<>(huntShots);
        huntShots.clear();
        return out;
    }

    /** Lets villagers walk round water instead of into it. */
    Pathfinder paths() {
        return paths;
    }

    public void setPathfinder(Pathfinder paths) {
        this.paths = paths;
    }

    public void setRemnants(Remnants remnants) {
        this.remnants = remnants;
    }

    private VillageMask mask;

    public Settlements(BattleMap map, long seed, int count) {
        this.map = map;
        this.rng = new Random(seed ^ 0x1D8E4C21L);
        place(count);
        mask = new VillageMask(map, settlements);
        placeDeposits(seed);
    }

    // ------------------------------------------------------------ iron ore

    /** Iron ore showing in the hills, as {x, z}: a mine for any village close by. */
    private List<float[]> deposits;
    /** A village within this of a deposit digs it. */
    public static final float MINE_REACH = 48f;

    public List<float[]> deposits() {
        if (deposits == null) {
            placeDeposits(settlements.size() * 977L);
        }
        return deposits;
    }

    /**
     * Outcrops in the hills beside about a third of the villages - ore is
     * where the ground rises, and a mine with no village near it is worth
     * nothing to anybody. Never two close together.
     */
    private void placeDeposits(long seed) {
        Random r = new Random(seed ^ 0x0BE5L);
        deposits = new ArrayList<>();
        List<Settlement> order = new ArrayList<>(settlements);
        java.util.Collections.shuffle(order, r);
        int want = Math.max(1, (settlements.size() + 1) / 3) + extraDeposits;
        for (Settlement v : order) {
            if (deposits.size() >= want) {
                break;
            }
            float bx = Float.NaN, bz = Float.NaN, bh = -Float.MAX_VALUE;
            for (int k = 0; k < 60; k++) {
                double a = r.nextDouble() * Math.PI * 2;
                float d = v.radius + 12f + r.nextFloat() * 22f;
                float x = v.x + (float) Math.cos(a) * d, z = v.z + (float) Math.sin(a) * d;
                if (x < 10 || z < 10 || x > BattleMap.VERTS - 10 || z > BattleMap.VERTS - 10
                        || map.isWater(Math.round(x), Math.round(z))) {
                    continue;
                }
                boolean clear = true;
                for (Settlement o : settlements) {
                    if (Math.hypot(o.x - x, o.z - z) < o.radius + 6f) {
                        clear = false;
                    }
                }
                for (float[] dep : deposits) {
                    if (Math.hypot(dep[0] - x, dep[1] - z) < 90f) {
                        clear = false;
                    }
                }
                float h = map.elevationAt(x, z);
                if (clear && h > bh) {
                    bh = h;
                    bx = x;
                    bz = z;
                }
            }
            if (!Float.isNaN(bx)) {
                deposits.add(new float[]{bx, bz});
            }
        }
        for (Settlement v : settlements) {
            v.mine = false;
            for (float[] d : deposits) {
                if (Math.hypot(d[0] - v.x, d[1] - v.z) < MINE_REACH) {
                    v.mine = true;
                }
            }
        }
    }

    private List<Settlement> forged = new ArrayList<>();

    /** Villages whose workshop made something since the last call. */
    public List<Settlement> drainForged() {
        if (forged == null || forged.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<Settlement> out = new ArrayList<>(forged);
        forged.clear();
        return out;
    }

    public VillageMask mask() {
        return mask;
    }

    public BattleMap map() {
        return map;
    }

    public List<Settlement> all() {
        return settlements;
    }

    public int population() {
        int total = 0;
        for (Settlement s : settlements) {
            total += s.population();
        }
        return total;
    }

    // ----------------------------------------------------------- placement
    /*
     * How choosy the placing is, pass by pass. The first pass wants dry,
     * level, low ground with room for a full village - most regions fill
     * with that alone, and are laid out exactly as before. A rugged or
     * watery region could come out with one village, or none, which left
     * the 75% needed to win out of reach; so the later passes settle for
     * steeper, higher, narrower sites, closer together, and smaller villages
     * - the hill hamlets and the crofts on a spit that such land really has.
     */
    private static final float[] MIN_SCORE = {0.55f, 0.32f, 0.12f};
    private static final float[] MAX_ALTITUDE = {0.24f, 0.40f, 0.62f};
    private static final int[] WET_SAMPLES = {2, 4, 6};
    private static final float[] PASS_SPACING = {SPACING, 85f, 62f};
    private static final int[] MIN_HOUSES = {5, 4, 3};
    /** The pass running now; score() reads it. */
    private transient int pass;

    private void place(int count) {
        for (Shelves.Shelf shelf : map.shelves()) {
            if (settlements.size() < count) {
                found(new Settlement(settlements.size(), shelf.x, shelf.z, map, rng));
            }
        }
        if (!settlements.isEmpty()) {
            return;
        }
        // No level place in the whole region - all islets, or a map from
        // before shelves were laid: the best of what there is.
        // Fewer than this after the strict pass and the region is too thin to play.
        int least = Math.max(3, (count * 2 + 2) / 3);
        for (pass = 0; pass < MIN_SCORE.length; pass++) {
            int want = pass == 0 ? count : least;
            if (settlements.size() >= want) {
                break;
            }
            placePass(want);
        }
        pass = 0;
    }

    private void placePass(int count) {
        for (int attempt = 0; attempt < CANDIDATES && settlements.size() < count; attempt++) {
            float x = 40f + rng.nextFloat() * (BattleMap.span() - 80f);
            float z = 40f + rng.nextFloat() * (BattleMap.span() - 80f);
            if (score(x, z) < MIN_SCORE[pass]) {
                continue;
            }
            boolean crowded = false;
            float spacing = PASS_SPACING[pass];
            for (Settlement s : settlements) {
                float dx = s.x - x, dz = s.z - z;
                if (dx * dx + dz * dz < spacing * spacing) {
                    crowded = true;
                    break;
                }
            }
            if (crowded) {
                continue;
            }
            Settlement s = new Settlement(settlements.size(), x, z, map, rng);
            // A village that lost buildings to water is a village with its
            // feet in the sea; reject the site rather than ship a ruin. The
            // later passes accept a smaller place, but never one without a field.
            int fieldsNeeded = pass == 0 ? s.houses.size() : Math.max(1, s.houses.size() - 2 * pass);
            if (s.houses.size() < MIN_HOUSES[pass] || s.fields.size() < fieldsNeeded) {
                continue;
            }
            found(s);
        }
    }

    private void found(Settlement s) {
        findShore(s);
        s.reedBeds = fenNear(s) > 0.12f;
        s.populate(rng);
        settlements.add(s);
    }

    /**
     * Dry, level ground with room around it scores highest.
     */
    private float score(float x, float z) {
        int max = BattleMap.VERTS - 1;
        int ix = Math.round(x);
        int iz = Math.round(z);
        if (ix < 0 || iz < 0 || ix > max || iz > max || map.isWater(ix, iz)) {
            return 0f;
        }
        float altitude = map.height(ix, iz) - map.waterLine();
        if (altitude > MAX_ALTITUDE[pass]) {
            return 0f;
        }

        // Sample a ring: a spot on a spit of land looks fine at its centre and
        // has nowhere to put houses.
        int dry = 0;
        int samples = 12;
        float flat = 0f;
        float base = map.elevationAt(x, z);
        for (int i = 0; i < samples; i++) {
            double a = Math.PI * 2 * i / samples;
            float sx = x + (float) Math.cos(a) * 26f;
            float sz = z + (float) Math.sin(a) * 26f;
            int jx = Math.round(sx);
            int jz = Math.round(sz);
            if (jx < 0 || jz < 0 || jx > max || jz > max || map.isWater(jx, jz)) {
                continue;
            }
            dry++;
            flat += Math.abs(map.elevationAt(sx, sz) - base);
        }
        if (dry < samples - WET_SAMPLES[pass]) {
            return 0f;
        }
        float roughness = flat / dry;
        // Nobody builds in a bog; a village stands on the firm ground beside it.
        float bog = map.marshAt(x, z);
        return Math.max(0f, 1f - roughness / 14f) * Math.max(0f, 1f - bog * 2.5f);
    }

    private void findShore(Settlement s) {
        float bestDistance = Float.MAX_VALUE;
        for (int i = 0; i < 1200; i++) {
            double a = rng.nextFloat() * Math.PI * 2;
            float r = 12f + rng.nextFloat() * WORK_RANGE;
            float sx = s.x + (float) Math.cos(a) * r;
            float sz = s.z + (float) Math.sin(a) * r;
            int ix = Math.round(sx);
            int iz = Math.round(sz);
            int max = BattleMap.VERTS - 1;
            if (ix < 1 || iz < 1 || ix >= max || iz >= max) {
                continue;
            }
            // The bank, not the water: a spot on land with water beside it.
            if (map.isWater(ix, iz)) {
                continue;
            }
            // Nudge onto the very lip of the bank: standing on the last dry
            // vertex still leaves a gap, because the water surface is flat and
            // the ground rises away from it.
            float nx = 0f, nz = 0f;
            if (map.isWater(ix + 1, iz)) {
                nx = 1f;
            } else if (map.isWater(ix - 1, iz)) {
                nx = -1f;
            } else if (map.isWater(ix, iz + 1)) {
                nz = 1f;
            } else if (map.isWater(ix, iz - 1)) {
                nz = -1f;
            } else {
                continue;
            }
            // Nearest bank, not the first one found: a random shore can be on
            // the far side of the village from every fisher who lives there.
            float bx = sx + nx * 0.8f;
            float bz = sz + nz * 0.8f;
            boolean crowded = false;
            for (float[] spot : s.shores) {
                if ((spot[0] - bx) * (spot[0] - bx) + (spot[1] - bz) * (spot[1] - bz) < 36f) {
                    crowded = true;
                    break;
                }
            }
            if (!crowded && s.shores.size() < 6) {
                s.shores.add(new float[]{bx, bz});
            }
            if (s.shores.size() >= 6) {
                return;
            }
        }
    }

    // ------------------------------------------------------------ movement
    // ----------------------------------------------------- level of detail

    private transient float focusX, focusZ, focusReach;
    private transient boolean focusSet;
    private transient int lodTick;
    private transient float[] lodCarry;

    /**
     * Where the camera looks. Villagers in villages well out of view walk
     * in coarser steps - a third as often, three times as far - which no
     * eye can see and which keeps a big region cheap. Unset, everything
     * runs at full detail.
     */
    /** A downpour: field hands shelter under their roofs until it passes. */
    private transient boolean downpour;

    public void setDownpour(boolean downpour) {
        this.downpour = downpour;
    }

    public void setFocus(float x, float z, float reach) {
        focusSet = true;
        focusX = x;
        focusZ = z;
        focusReach = reach;
    }

    public void advance(float gameDays) {
        if (gameDays <= 0f) {
            return;
        }
        lodTick++;
        if (lodCarry == null || lodCarry.length < settlements.size()) {
            lodCarry = new float[settlements.size() + 8];
        }
        float fullDays = gameDays;
        for (int si = 0; si < settlements.size(); si++) {
            Settlement s = settlements.get(si);
            gameDays = fullDays;
            if (focusSet && s.alarm <= 0f
                    && Math.abs(s.x - focusX) + Math.abs(s.z - focusZ) > focusReach * 1.4f + 80f) {
                lodCarry[si] += fullDays;
                if ((lodTick + si) % 3 != 0) {
                    continue;
                }
                gameDays = lodCarry[si];
            }
            lodCarry[si] = 0f;
            boolean alarmed = s.alarm > 0f || s.warning > 0f;
            if (!alarmed && s.wasAlarmed) {
                s.refugeX = Float.NaN;
                backToWork(s);
            }
            if (alarmed && Float.isNaN(s.refugeX)) {
                chooseRefuge(s);
            }
            s.wasAlarmed = alarmed;
            boolean feasting = !alarmed && s.feastLeft > 0f;
            if (feasting) {
                s.feastLeft = Math.max(0f, s.feastLeft - gameDays);
                if (s.feastLeft <= 0f) {
                    backToWork(s);
                }
            }
            int huddle = 0, buckets = 0;
            Settlement.House fire = alarmed ? null : s.alight();
            for (Settlement.Villager v : s.villagers) {
                if (v.militia) {
                    // Under arms: the fighting moves them, not the work cycle.
                    continue;
                }
                if (fire != null && fire.burning > 0f && buckets < BUCKETS && v.alive() && !v.hasBoat && v.tradeTo == null
                        && v.distanceTo(s.x, s.z) < s.radius + 30f) {
                    // Whatever they were about, a fire comes first.
                    fightFire(s, fire, v, buckets++, gameDays);
                    continue;
                }
                if (alarmed || (feasting && v.tradeTo == null && v.fetching == null)) {
                    // Everyone who is not fighting runs for the refuge - the
                    // lord's fort, the woods, or else the square - and keeps
                    // close there. On a feast day the same crowd gathers in a
                    // wider ring round the bonfire on the square.
                    v.working = false;
                    float cx = alarmed ? s.refugeX : s.x + Settlement.FEAST_OFFSET;
                    float cz = alarmed ? s.refugeZ : s.z + Settlement.FEAST_OFFSET;
                    double a = huddle++ * 2.399;
                    float r = alarmed ? 1.5f + (huddle % 3) * 1.1f : 3.2f + (huddle % 2) * 1.3f;
                    float hx = cx + (float) Math.cos(a) * r;
                    float hz = cz + (float) Math.sin(a) * r;
                    float moved = v.walkRouted(map, paths, hx, hz, WALK_SPEED * (alarmed ? 1.7f : 1f),
                            gameDays, 0.6f, v.hasBoat);
                    if (moved > 0f) {
                        v.setAct(Unit.Act.WALK);
                    } else {
                        v.setAct(Unit.Act.IDLE);
                        v.face(cx - v.x, cz - v.z);
                        v.tick(gameDays);
                    }
                    continue;
                }
                // A sheep walks away while the hunter walks toward it. Tracking
                // only once a day sends him to where it stood, which is what
                // made hunters mime a kill in an empty meadow.
                if (v.prey != null && !v.carrying && !v.working) {
                    v.targetX = v.prey.x;
                    v.targetZ = v.prey.z;
                    boolean bow = v.weapon == Settlement.Weapon.BOW;
                    float reach = bow ? BOWSHOT : STAB_REACH;
                    // An archer stops at bowshot; everyone else has to close.
                    // Within reach the kill starts at once - waiting for the
                    // next morning's round of jobs let the animal wander off
                    // and left the hunter stabbing at the air from yards away.
                    if (v.distanceTo(v.prey.x, v.prey.z) < reach) {
                        v.targetX = v.x;
                        v.targetZ = v.z;
                        v.face(v.prey.x - v.x, v.prey.z - v.z);
                        if (v.hasWorkSite) {
                            v.working = true;
                            // A knife or a spear at arm's length is quick
                            // work; arrows take a few shots.
                            v.workLeft = bow ? 0.35f + rng.nextFloat() * 0.3f : 0.12f + rng.nextFloat() * 0.08f;
                            v.prey.hunted = true;
                        }
                    }
                }
                if (v.working && v.prey != null && v.weapon != Settlement.Weapon.BOW
                        && v.distanceTo(v.prey.x, v.prey.z) > STAB_REACH * 1.6f) {
                    // The animal broke away mid-kill: after it, close in again.
                    v.working = false;
                }
                if (!v.working) {
                    v.watch = 0f;
                }
                if (v.working) {
                    v.workLeft -= gameDays;
                    if (v.job == Settlement.Job.SHEPHERD) {
                        watch(v, gameDays);
                    }
                    if (v.job == Settlement.Job.FARMER && !v.crafting && !v.picking && v.stoking == null) {
                        tend(s, v, gameDays);
                    }
                    if (v.prey != null && v.workLeft <= 0f && vegetationRef != null && faunaRef != null) {
                        // The kill is done: he shoulders the carcass and turns
                        // for home now, not tomorrow.
                        step(s, v, vegetationRef, faunaRef, lastPassDay);
                        continue;
                    }
                    // Work has its own beat, independent of ground covered.
                    // A shepherd's work is watching: he leans on his crook.
                    v.setAct(v.job == Settlement.Job.SHEPHERD ? Unit.Act.IDLE : Unit.Act.WORK);
                    if (v.prey != null) {
                        v.face(v.prey.x - v.x, v.prey.z - v.z);
                        if (v.weapon == Settlement.Weapon.BOW) {
                            // Arrows fly with the draw: one each time the
                            // shooting motion comes round to the release.
                            v.shotTimer -= gameDays;
                            if (v.shotTimer <= 0f) {
                                v.shotTimer = 8f / Unit.FRAMES_PER_DAY;
                                huntShots.add(new float[]{v.x, v.z, v.prey.x, v.prey.z});
                            }
                        }
                    }
                    v.tick(v.prey == null ? gameDays * v.tempo() : gameDays);
                    continue;
                }
                if (v.browsing > 0f) {
                    v.browsing -= gameDays;
                    v.setAct(Unit.Act.IDLE);
                    v.tick(gameDays);
                    continue;
                }
                float dx = v.targetX - v.x;
                float dz = v.targetZ - v.z;
                float dist = (float) Math.sqrt(dx * dx + dz * dz);
                // Closing on an animal he goes right up to it; anywhere else
                // near enough is near enough.
                if (dist < (v.prey != null && !v.carrying ? 0.4f : 1.2f)) {
                    v.setAct(Unit.Act.IDLE);
                    v.tick(gameDays);
                    continue;
                }
                float moved = v.walkRouted(map, paths, v.targetX, v.targetZ, WALK_SPEED, gameDays, 0f, v.hasBoat);
                if (moved <= 0f) {
                    v.targetX = v.x;
                    v.targetZ = v.z;
                    v.setAct(Unit.Act.IDLE);
                    continue;
                }
                v.setAct(v.carrying ? Unit.Act.CARRY : Unit.Act.WALK);
            }
        }
    }

    // ---------------------------------------------------------- simulation
    private GameClock.Season season = GameClock.Season.SUMMER;

    public void simulate(double day, GameClock.Season season,
            Vegetation vegetation, Fauna fauna) {
        this.season = season;
        if (lastPassDay >= 0 && day - lastPassDay < 1.0) {
            return;
        }
        boolean first = lastPassDay < 0;
        lastPassDay = day;
        if (first) {
            return;
        }

        vegetationRef = vegetation;
        faunaRef = fauna;
        plague(day);
        feasts(day);
        shepherds(fauna);
        bridge();
        mills();
        causeways(day);
        for (Settlement s : settlements) {
            s.commissioned = Math.max(0f, s.commissioned - 1f);
        }
        if (season != GameClock.Season.WINTER) {
            // Nothing is farmed under snow; a winter's tally would make
            // every village look like woodcutters.
            reckonCrafts();
        }
        for (Settlement s : settlements) {
            if (s.population() > 0 && s.owner.isLord()
                    && map.landmarks().fortOf(s.owner, s.x, s.z, FORT_SWAY) != null) {
                // A fort of their lord's within sight: the village feels held.
                s.loyalty = Math.min(1f, s.loyalty + 0.004f);
            }
            if (s.population() > 0 && map.landmarks().near(Landmarks.Kind.SHRINE, s.x, s.z,
                    Landmarks.SHRINE_REACH) != null) {
                // Prayers at the shrine on the road: a little more patience
                // with a lord's demands.
                s.loyalty = Math.min(1f, s.loyalty + 0.003f);
            }
            migrate(s);
            fetchLoot(s);
            sendCaravan(s);
            for (Settlement.Field f : s.fields) {
                f.pass(season == GameClock.Season.WINTER);
            }
            if (season != GameClock.Season.WINTER) {
                for (Settlement.Field f : s.fields) {
                    // Water meadows: a field down by a river grows a quarter faster.
                    float meadow = map.riverDistance(f.x, f.z) < RIVER_MEADOW ? 1.25f : 1f;
                    // Thin moorland soil: a field broken out of the heather grows slowly.
                    meadow *= 1f - 0.35f * map.moorAt(f.x, f.z);
                    float drowned = map.floodAt(f.x, f.z);
                    if (drowned > 0.3f) {
                        // Under water the crop rots a little each day.
                        f.growth = Math.max(0f, f.growth - 0.03f * drowned);
                        continue;
                    }
                    f.growth = Math.min(1f, f.growth + 0.045f * fertility * meadow);
                }
            }
            boolean alarmed = s.alarm > 0f;
            for (Settlement.Villager v : s.villagers) {
                v.ageDays += 1f;
                if (!alarmed && !v.militia) {
                    step(s, v, vegetation, fauna, day);
                }
            }
            burn(s);
            s.consume(rng, seasonConsumption());
            s.benchIdle += 1f;
            bear(s, day);
            if (s.orchardAt != null && !s.orchardCleared && vegetation != null) {
                s.orchardCleared = true;
                vegetation.clearAround(s.orchardAt[0], s.orchardAt[1], s.orchardAt[2]);
            }
            if (s.yardAt != null && !s.yardCleared && vegetation != null) {
                s.yardCleared = true;
                vegetation.clearAround(s.yardAt[0], s.yardAt[1], YARD_REACH);
            }
            s.gratitudeDays = Math.max(0f, s.gratitudeDays - 1f);
            s.repulsedDays = Math.max(0f, s.repulsedDays - 1f);
            if (s.madeToday) {
                if (forged == null) {
                    forged = new ArrayList<>();
                }
                forged.add(s);
            }
            if (season != GameClock.Season.WINTER && s.refit(rng)) {
                if (newHalls == null) {
                    newHalls = new ArrayList<>();
                }
                newHalls.add(s);
            }
            boolean wasRuined = false;
            for (Settlement.House h : s.houses) {
                wasRuined |= h.ruined;
            }
            int before = s.houses.size();
            Settlement.House raised = season == GameClock.Season.WINTER ? null : s.build(map, rng);
            if (raised != null) {
                if (vegetation != null) {
                    // The plot is cleared for it: trees on the spot come down,
                    // and on a new field behind it.
                    vegetation.clearAround(raised.x, raised.z, 3.5f);
                    if (s.houses.size() > before && !s.fields.isEmpty()) {
                        Settlement.Field f = s.fields.get(s.fields.size() - 1);
                        if (Math.abs(f.angle - raised.angle) < 1e-4f) {
                            vegetation.clearAround(f.x, f.z, Math.max(f.halfWidth, f.halfDepth) + 1f);
                        }
                    }
                }
                builds.add(new Build(s, raised, s.houses.size() > before));
            }
        }
    }

    /**
     * One decision per villager per day: arrive, work, or set off again.
     */
    private void step(Settlement s, Settlement.Villager v,
            Vegetation vegetation, Fauna fauna, double day) {
        if (trading(s, v) || stoking(s, v) || crafting(s, v) || picking(s, v)) {
            return;
        }
        if (downpour && shelter(s, v)) {
            return;
        }
        if (v.fetching != null) {
            // Out for something lying in the field: done when it is gone,
            // picked up by him or by anybody else.
            if (remnants == null || !remnants.loot().contains(v.fetching)) {
                v.fetching = null;
                v.hasWorkSite = false;
            } else if (Math.abs(v.x - v.targetX) < 2f && Math.abs(v.z - v.targetZ) < 2f) {
                v.fetching.fetcher = null;
                v.fetching = null;
                v.hasWorkSite = false;
            }
            return;
        }
        if (v.working) {
            if (v.workLeft > 0f) {
                return;
            }
            v.working = false;
            v.carrying = true;
            v.load = (v.job == Settlement.Job.LUMBERJACK
                    ? 1.4f : yieldOf(v.job) * seasonYield(v.job)) * s.skill(v.job);
            if (v.job == Settlement.Job.FARMER && s.mill != null) {
                // Ground at the mill, the grain goes further.
                v.load *= Settlement.MILL_YIELD;
            }
            harvest(s, v, vegetation, fauna, day);
            v.targetX = s.x;
            v.targetZ = s.z;
            return;
        }

        boolean atTarget = Math.abs(v.x - v.targetX) < 2f && Math.abs(v.z - v.targetZ) < 2f;
        if (!atTarget) {
            return;
        }

        if (!v.hasWorkSite) {
            v.hasWorkSite = sendToWork(s, v, vegetation, fauna);
            if (v.hasWorkSite) {
                v.idleDays = 0;
            } else {
                // Nothing for him out there today: he is of use at home.
                if (!toOrchard(s, v)) {
                    toBench(s, v, 0f);
                }
            }
            return;
        }

        if (v.carrying) {
            // Home with a load: the store is shared, not the carrier's own.
            if (v.job == Settlement.Job.LUMBERJACK) {
                s.wood += v.load;
            } else {
                s.food += v.load;
            }
            if (v.job == Settlement.Job.SHEPHERD) {
                // Shearing is a spring job; a little wool comes in all
                // summer from the fleeces caught on the gorse.
                float fleece = season == GameClock.Season.SPRING ? 1.4f
                        : season == GameClock.Season.SUMMER ? 0.6f
                        : season == GameClock.Season.AUTUMN ? 0.25f : 0f;
                s.wool = Math.min(Settlement.WOOL_CAP, s.wool + fleece * s.skill(v.job));
            }
            s.credit(Settlement.Craft.of(v.job), v.load);
            v.carrying = false;
            v.load = 0f;
            if (toBeacon(s, v) || toOrchard(s, v) || toBench(s, v, BENCH_WAIT)) {
                return;
            }
            v.hasWorkSite = sendToWork(s, v, vegetation, fauna);
            if (v.hasWorkSite) {
                v.idleDays = 0;
            }
            return;
        }
        if (v.prey != null) {
            // A hunter starts his kill when he is on the animal, which the
            // frame-by-frame chase sees to; the morning round leaves him be.
            return;
        }
        v.working = true;
        v.workLeft = 0.6f + rng.nextFloat() * 0.8f;
        if (v.job == Settlement.Job.LUMBERJACK && !Float.isNaN(v.claimX)) {
            chopEvents.add(new float[]{v.claimX, v.claimZ});
        }
        if (v.prey != null) {
            v.prey.hunted = true;
        }
    }

    /**
     * The danger has passed: everyone sent back to the fields, the woods and
     * the boats at once. Waiting for the next morning's round of jobs left
     * the whole village standing in its square for most of a day after an
     * army had gone by.
     */
    private void backToWork(Settlement s) {
        if (vegetationRef == null || faunaRef == null) {
            return;
        }
        for (Settlement.Villager v : s.villagers) {
            if (v.militia || !v.alive() || v.carrying || v.tradeTo != null || v.fetching != null) {
                continue;
            }
            v.working = false;
            v.stoking = null;
            v.crafting = false;
            v.picking = false;
            v.hasWorkSite = sendToWork(s, v, vegetationRef, faunaRef);
            if (v.hasWorkSite) {
                v.idleDays = 0;
            }
        }
    }

    /**
     * In a downpour nobody hoes a field or fells a tree: whoever is not
     * already on the way home with a load leaves the work where it is and
     * waits it out under the eaves of a house. Fishers fish on - they are
     * wet anyway - and the day's work is simply lost.
     *
     * @return true when he went to shelter
     */
    private boolean shelter(Settlement s, Settlement.Villager v) {
        if (v.carrying || v.fetching != null || s.houses.isEmpty()
                || (v.job != Settlement.Job.FARMER && v.job != Settlement.Job.LUMBERJACK)) {
            return false;
        }
        v.working = false;
        v.workLeft = 0f;
        v.hasWorkSite = false;
        if (!Float.isNaN(v.claimX)) {
            // Let go of the tree he had marked, so it is free when the sky clears.
            if (vegetationRef != null) {
                vegetationRef.release(v.claimX, v.claimZ);
            }
            v.claimX = Float.NaN;
            v.claimZ = Float.NaN;
        }
        // By the wall facing the square, out of the worst of it.
        toDoor(s, v);
        return true;
    }

    /** Sends a villager to the door of his own house, the one facing the square. */
    private void toDoor(Settlement s, Settlement.Villager v) {
        if (s.houses.isEmpty()) {
            v.targetX = s.x;
            v.targetZ = s.z;
            return;
        }
        int i = Math.max(0, s.villagers.indexOf(v));
        Settlement.House h = s.houses.get(i % s.houses.size());
        float dx = s.x - h.x, dz = s.z - h.z;
        float d = (float) Math.max(1e-3, Math.hypot(dx, dz));
        // A little to one side or the other, so a household does not stand
        // in one spot.
        float side = ((i / s.houses.size()) % 3 - 1) * 1.1f;
        v.targetX = h.x + dx / d * 2.2f - dz / d * side;
        v.targetZ = h.z + dz / d * 2.2f + dx / d * side;
    }

    /**
     * Takes from the world what the trade takes; not every trade does.
     */
    private void harvest(Settlement s, Settlement.Villager v,
            Vegetation vegetation, Fauna fauna, double day) {
        if (v.job == Settlement.Job.LUMBERJACK) {
            if (vegetation != null && !Float.isNaN(v.claimX)
                    && vegetation.fellAt(v.claimX, v.claimZ)) {
                if (remnants != null) {
                    remnants.add(Remnants.Kind.STUMP, v.claimX, v.claimZ, day);
                }
            } else {
                // The tree was gone - no timber for a trip spent chopping air.
                v.load = 0f;
            }
            v.claimX = Float.NaN;
            v.claimZ = Float.NaN;
            return;
        }
        if (v.job != Settlement.Job.HUNTER || fauna == null) {
            return;
        }
        // Kill the animal that was actually stalked, not whichever one happens
        // to be nearby when the work timer runs out. A deer is a bigger
        // carcass than a sheep.
        if (v.prey != null && v.prey.deer) {
            v.load *= 1.8f;
        }
        if (v.prey != null && v.prey.wolf) {
            // Lean meat; what the village gains is its flocks left in peace.
            v.load *= 0.4f;
        }
        if (v.prey != null && fauna.slaughter(v.prey)) {
            v.prey = null;
            return;
        }
        if (v.prey != null) {
            v.prey.hunted = false;
            v.prey.claimed = false;
        }
        v.load = 0f;
        v.prey = null;
    }

    /**
     * @return false when there is nothing to work at, so the caller does not
     * mistake standing about for being on the job. Without this a hunter with
     * no game left still marched out, mimed a kill and carried home an empty
     * load.
     */
    private boolean sendToWork(Settlement s, Settlement.Villager v,
            Vegetation vegetation, Fauna fauna) {
        if (v.summerJob != null && season != GameClock.Season.WINTER) {
            // Spring: back to the plough.
            v.job = v.summerJob;
            v.summerJob = null;
            v.fieldIndex = -1;
        }
        switch (v.job) {
            case FARMER: {
                if (season == GameClock.Season.WINTER) {
                    Settlement.Job other = winterTrade(s, v, vegetation, fauna);
                    if (other != null) {
                        // Nothing grows under snow, so a farmer turns his hand
                        // to what the winter still gives: fish through the
                        // ice, game in the bare woods, or firewood. (The flock
                        // keeps its one shepherd; a second would only stand
                        // where the first does.) The store still runs down - one pair of
                        // hands feeds less than a harvest - but slower.
                        v.summerJob = Settlement.Job.FARMER;
                        v.job = other;
                        return sendToWork(s, v, vegetation, fauna);
                    }
                }
                if (s.fields.isEmpty() || season == GameClock.Season.WINTER) {
                    // Nothing to be had at all: chores at his own door -
                    // mending, wood to split - rather than standing in the square.
                    toDoor(s, v);
                    return true;
                }
                // Each farmer keeps his own plot for life. Drawing at random
                // sends two of them to one field and leaves another fallow.
                if (v.fieldIndex < 0 || v.fieldIndex >= s.fields.size()) {
                    v.fieldIndex = s.villagers.indexOf(v) % s.fields.size();
                }
                Settlement.Field f = s.fields.get(v.fieldIndex);
                // The field used to be bare from the moment he left home; now
                // the crop stands until it is mown (tend).
                float[] spot = f.ripe() && firstOn(s, v) ? f.edge() : plotSpot(s, v, f);
                v.targetX = spot[0];
                v.targetZ = spot[1];
                return true;
            }
            case SHEPHERD: {
                float[] flock = flockNear(s, fauna, SHEPHERD_RANGE);
                if (flock == null) {
                    idle(s, v);
                    return false;
                }
                // He stands on the village side of the flock, where he can
                // see it and the way home.
                float dx = s.x - flock[0], dz = s.z - flock[1];
                float d = Math.max(1f, (float) Math.hypot(dx, dz));
                v.targetX = flock[0] + dx / d * 4f;
                v.targetZ = flock[1] + dz / d * 4f;
                return true;
            }
            case FISHER:
                if (s.hasShore()) {
                    if (!v.hasBoat && s.boats > 0) {
                        s.boats--;
                        v.hasBoat = true;
                    }
                    if (v.hasBoat) {
                        // With a boat he works open water instead of the bank.
                        float[] spot = openWater(s);
                        if (spot != null) {
                            v.targetX = spot[0];
                            v.targetZ = spot[1];
                            return true;
                        }
                    }
                    // One of the surveyed bank spots, all of which are known to
                    // be dry ground with water beside them.
                    float[] spot = bankSpot(s, v);
                    v.targetX = spot[0];
                    v.targetZ = spot[1];
                    return true;
                }
                idle(s, v);
                return false;
            case HUNTER: {
                Fauna.Sheep best = null;
                float bestDist = WORK_RANGE * WORK_RANGE;
                // An armed hunter goes after wolves prowling near the village
                // before anything else: the flocks and the children come first.
                if (fauna != null && v.weapon != null) {
                    float wolfReach = (s.radius + 45f) * (s.radius + 45f);
                    for (Fauna.Sheep w : fauna.sheep()) {
                        if (!w.wolf || w.claimed) {
                            continue;
                        }
                        float dv = (w.x - s.x) * (w.x - s.x) + (w.z - s.z) * (w.z - s.z);
                        float dh = (w.x - v.x) * (w.x - v.x) + (w.z - v.z) * (w.z - v.z);
                        if (dv < wolfReach && dh < bestDist) {
                            bestDist = dh;
                            best = w;
                        }
                    }
                    if (best != null) {
                        v.prey = best;
                        best.claimed = true;
                        v.targetX = best.x;
                        v.targetZ = best.z;
                        return true;
                    }
                }
                if (fauna != null) {
                    // A thinned flock or herd is left to breed back.
                    int deerLeft = fauna.deerCount(), sheepLeft = fauna.sheepCount();
                    for (Fauna.Sheep sheep : fauna.sheep()) {
                        // A few deer left are a herd's last breeding stock;
                        // hunters leave them be until it has grown back.
                        if (sheep.claimed || sheep.wolf || (sheep.deer ? deerLeft < 8 : sheepLeft < 25)
                                || (!sheep.deer && fauna.guarded(sheep.x, sheep.z)
                                    && s.food > s.population() * 3f)) {
                            continue;
                        }
                        float dx = sheep.x - v.x;
                        float dz = sheep.z - v.z;
                        float d = dx * dx + dz * dz;
                        // Sheep first: deer are warier and further, worth
                        // the walk only when the flock is far away.
                        if (sheep.deer) {
                            d *= 2.2f;
                        }
                        if (d < bestDist) {
                            bestDist = d;
                            best = sheep;
                        }
                    }
                }
                v.prey = best;
                if (best != null) {
                    best.claimed = true;
                }
                if (best != null) {
                    v.targetX = best.x;
                    v.targetZ = best.z;
                    return true;
                }
                idle(s, v);
                return false;
            }
            case LUMBERJACK:
            default: {
                float[] tree = vegetation == null ? null
                        : vegetation.claimTreeNear(v.x, v.z, WORK_RANGE);
                if (tree != null) {
                    v.claimX = tree[0];
                    v.claimZ = tree[1];
                    v.targetX = tree[0];
                    v.targetZ = tree[1];
                    return true;
                }
                idle(s, v);
                return false;
            }
        }
    }

    /**
     * A spot in the woods around home, on land.
     */
    private void wander(Settlement s, Settlement.Villager v) {
        for (int i = 0; i < 12; i++) {
            double a = rng.nextFloat() * Math.PI * 2;
            float r = 22f + rng.nextFloat() * (WORK_RANGE - 22f);
            float tx = s.x + (float) Math.cos(a) * r;
            float tz = s.z + (float) Math.sin(a) * r;
            if (onMap(tx, tz) && !map.isWater(clamp(tx), clamp(tz))) {
                v.targetX = tx;
                v.targetZ = tz;
                return;
            }
        }
        v.targetX = s.x;
        v.targetZ = s.z;
    }

    /** Where a shepherd whistled {0, x, z} or began a phrase on his pipe {1, x, z} since the last call. */
    public List<float[]> drainPipes() {
        if (pipes == null || pipes.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<float[]> out = new ArrayList<>(pipes);
        pipes.clear();
        return out;
    }

    private transient List<float[]> pipes;
    private transient int watches;

    /** How a shepherd passes his time by the flock; to be seen and heard only. */
    private void watch(Settlement.Villager v, float gameDays) {
        if (pipes == null) {
            pipes = new ArrayList<>();
        }
        float was = v.watch;
        if (was <= 0f) {
            // Not from the generator the world runs on.
            int h = (System.identityHashCode(v) * 0x9E3779B1 ^ ++watches * 0x85EBCA6B) >>> 9 & 15;
            boolean sits = !downpour && GameClock.seasonOf(lastPassDay) != GameClock.Season.WINTER;
            v.pastime = h < 6 ? Settlement.Villager.WHISTLES : h < 12 && sits ? Settlement.Villager.PIPES : Settlement.Villager.LEANS;
        }
        v.watch += gameDays * Unit.FRAMES_PER_DAY;
        if (v.pastime == Settlement.Villager.WHISTLES && was < Settlement.Villager.HEARD_AT && v.watch >= Settlement.Villager.HEARD_AT) {
            v.whistles++;
            pipes.add(new float[]{0f, v.x, v.z});
        } else if (v.pastime == Settlement.Villager.PIPES && v.watchLeft() > 24f
                && Math.floor((was - Settlement.Villager.PIPE_AT) / Settlement.Villager.PHRASE)
                < Math.floor((v.watch - Settlement.Villager.PIPE_AT) / Settlement.Villager.PHRASE)) {
            pipes.add(new float[]{1f, v.x, v.z});
        }
    }

    private static float yieldOf(Settlement.Job job) {
        switch (job) {
            case FARMER:
                return 1.6f;
            case FISHER:
                return 1.3f;
            case HUNTER:
                return 2.1f;
            case SHEPHERD:
                // Milk and cheese, a day's watch at a time.
                return 0.9f;
            case LUMBERJACK:
            default:
                // Timber is not food; the woodcutter's load is handled apart.
                return 0f;
        }
    }

    private static int clamp(float v) {
        int i = Math.round(v);
        return i < 0 ? 0 : Math.min(BattleMap.VERTS - 1, i);
    }

    /**
     * Clamping an index is not a bounds test: a point past the edge lands on
     * the border cell, which is usually dry, so the step was accepted and the
     * walker strolled out of the world.
     */
    private static boolean onMap(float x, float z) {
        float max = BattleMap.VERTS - 1;
        return x >= 1f && z >= 1f && x <= max - 1f && z <= max - 1f;
    }

    private float seasonConsumption() {
        return season == GameClock.Season.WINTER ? 1.5f * winterHunger : 1f;
    }

    // ---------------------------------------------------------------- mills

    /** Timber a mill takes, laid by a little at a time. */
    public static final float MILL_WOOD = 14f;

    /** Villages that finished a mill since the last call. */
    private transient List<Settlement> builtMills;

    public List<Settlement> drainMills() {
        if (builtMills == null || builtMills.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<Settlement> out = new ArrayList<>(builtMills);
        builtMills.clear();
        return out;
    }

    /**
     * A farming village by a river puts up a water mill: timber is laid by
     * for it over some weeks, and when it is done the village's grain goes
     * further. The mill stands on the bank nearest the village with its
     * wheel in the stream.
     */
    private void mills() {
        for (Settlement s : settlements) {
            if (s.mill != null || s.population() < minBuilders(s) || s.fields.size() < 2 || s.alarm > 0f
                    || s.sickDays > 0f || (s.wood < 1f && s.millTimber < MILL_WOOD && s.commissioned <= 0f)) {
                continue;
            }
            float[] site = millSite(s);
            if (site == null) {
                continue;
            }
            float laid = Math.min(s.wood, 1.2f);
            s.wood -= laid;
            s.millTimber += laid + paidFelling(s, 3);
            if (s.millTimber < MILL_WOOD) {
                continue;
            }
            s.millTimber = 0f;
            endCommission(s, 3);
            s.mill = site;
            if (vegetationRef != null) {
                vegetationRef.clearAround(site[0], site[1], 3f);
            }
            if (builtMills == null) {
                builtMills = new ArrayList<>();
            }
            builtMills.add(s);
        }
    }

    /** Where a village would put its mill: {x, z, the water its wheel stands in}; null for nowhere. */
    public float[] millSite(Settlement s) {
        float[] river = map.riverPointNear(s.x, s.z, s.radius + 45f);
        if (river == null) {
            return null;
        }
        float dx = s.x - river[0], dz = s.z - river[1];
        float d = Math.max(1f, (float) Math.hypot(dx, dz));
        // Step back from the channel until the ground is dry, firm and free.
        for (float back = 2f; back <= 14f; back += 0.5f) {
            float x = river[0] + dx / d * back, z = river[1] + dz / d * back;
            // Up on the bank: no river water under the house or just round it.
            boolean dry = true;
            for (int k = 0; k < 8 && dry; k++) {
                double a = k * Math.PI / 4;
                dry = map.riverDepthAt(x + (float) Math.cos(a) * 1.8f, z + (float) Math.sin(a) * 1.8f) <= 0f;
            }
            if (!dry || map.isWater(clamp(x), clamp(z)) || map.marshAt(x, z) > 0.3f || map.isCrossing(x, z)
                    || map.bridgeNear(x, z, 8f) != null) {
                continue;
            }
            // The wheel faces the nearest water, not the middle of the stream.
            float[] edge = {river[0], river[1]};
            for (float t = back; t >= 0f; t -= 0.5f) {
                float ex = river[0] + dx / d * t, ez = river[1] + dz / d * t;
                if (map.riverDepthAt(ex, ez) > 0.2f) {
                    edge = new float[]{ex, ez};
                    break;
                }
            }
            river = edge;
            for (Settlement.House h : s.houses) {
                if (Math.hypot(h.x - x, h.z - z) < 4.5f) {
                    return null;
                }
            }
            return new float[]{x, z, river[0], river[1]};
        }
        return null;
    }

    // ---------------------------------------------------------------- refuge

    /** Villages whose people fled the square since the last call. */
    private transient List<Settlement> fledNews;

    public List<Settlement> drainFled() {
        if (fledNews == null || fledNews.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<Settlement> out = new ArrayList<>(fledNews);
        fledNews.clear();
        return out;
    }

    /**
     * When the alarm rings, where the people who cannot fight should run: a
     * fort of their own lord close by, then the thick woods on the side away
     * from the attackers, and only failing both the square, as before.
     */
    private void chooseRefuge(Settlement s) {
        s.refugeX = s.x;
        s.refugeZ = s.z;
        s.refugeIsFort = false;
        if (s.owner.isLord()) {
            Landmarks.Site fort = map.landmarks().fortOf(s.owner, s.x, s.z, 90f);
            if (fort != null) {
                s.refugeX = fort.x;
                s.refugeZ = fort.z;
                s.refugeIsFort = true;
                news(s);
                return;
            }
        }
        float ax = 0f, az = 0f;
        if (s.attacker != null && s.attacker.alive()) {
            float dx = s.attacker.x() - s.x, dz = s.attacker.z() - s.z;
            float d = Math.max(1f, (float) Math.hypot(dx, dz));
            ax = dx / d;
            az = dz / d;
        }
        float best = 0.55f;
        for (int k = 0; k < 16; k++) {
            double a = k * Math.PI / 8;
            for (float r = s.radius + 14f; r <= s.radius + 40f; r += 13f) {
                float px = s.x + (float) Math.cos(a) * r, pz = s.z + (float) Math.sin(a) * r;
                if (!onMap(px, pz) || map.isWater(clamp(px), clamp(pz)) || !paths.openAt(px, pz)) {
                    continue;
                }
                // Into the trees, and not toward the men coming in.
                float toward = (float) (Math.cos(a) * ax + Math.sin(a) * az);
                float score = map.coverAt(px, pz) - 0.35f * Math.max(0f, toward);
                if (score > best) {
                    best = score;
                    s.refugeX = px;
                    s.refugeZ = pz;
                }
            }
        }
        if (s.fled()) {
            news(s);
        }
    }

    private void news(Settlement s) {
        if (fledNews == null) {
            fledNews = new ArrayList<>();
        }
        fledNews.add(s);
    }

    // ---------------------------------------------------------------- feasts

    /** Villages that began their harvest feast since the last call. */
    private transient List<Settlement> feastNews;

    public List<Settlement> drainFeasts() {
        if (feastNews == null || feastNews.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<Settlement> out = new ArrayList<>(feastNews);
        feastNews.clear();
        return out;
    }

    /**
     * The harvest home: once a year, late in autumn, a village with its
     * barns full and nobody at the gate lights a bonfire on the square and
     * keeps the evening. It eats well into the store and leaves the village
     * a good deal fonder of the lord who let it keep its harvest.
     */
    private void feasts(double day) {
        int year = (int) (day / 160.0);
        double doy = day - year * 160.0;
        if (doy < 118.0 || doy >= 140.0) {
            return;
        }
        for (Settlement s : settlements) {
            int pop = s.population();
            if (s.feastYear == year || pop < 4 || s.alarm > 0f || s.sickDays > 0f
                    || s.food < pop * 8f || rng.nextFloat() > 0.18f) {
                continue;
            }
            s.feastYear = year;
            s.feastLeft = 0.45f;
            s.food -= pop * 0.6f;
            s.loyalty = Math.min(1f, s.loyalty + 0.08f);
            if (feastNews == null) {
                feastNews = new ArrayList<>();
            }
            feastNews.add(s);
        }
    }

    // ---------------------------------------------------------------- shepherds

    /** How far out a village will send someone to watch a flock. */
    private static final float SHEPHERD_RANGE = 110f;

    /**
     * The centre of the nearest flock of wild sheep within reach of a
     * village - the sheep close round the one nearest to it - or null when
     * there are too few to be worth a shepherd.
     */
    private float[] flockNear(Settlement s, Fauna fauna, float reach) {
        if (fauna == null) {
            return null;
        }
        Fauna.Sheep nearest = null;
        float best = reach * reach;
        for (Fauna.Sheep o : fauna.sheep()) {
            if (o.deer || o.wolf) {
                continue;
            }
            float dx = o.x - s.x, dz = o.z - s.z;
            float d = dx * dx + dz * dz;
            if (d < best) {
                best = d;
                nearest = o;
            }
        }
        if (nearest == null) {
            return null;
        }
        float sx = 0f, sz = 0f;
        int n = 0;
        for (Fauna.Sheep o : fauna.sheep()) {
            if (o.deer || o.wolf) {
                continue;
            }
            if (Math.abs(o.x - nearest.x) < 25f && Math.abs(o.z - nearest.z) < 25f) {
                sx += o.x;
                sz += o.z;
                n++;
            }
        }
        return n < 4 ? null : new float[]{sx / n, sz / n};
    }

    /**
     * Each morning: a village with a flock of wild sheep grazing near it puts
     * one of its people to watching them - for the milk and the wool, and so
     * the wolves keep off and the village's own hunters leave that flock
     * alone to breed. When the flock is gone he goes back to other work.
     */
    private void shepherds(Fauna fauna) {
        if (fauna == null) {
            return;
        }
        List<float[]> guards = new ArrayList<>();
        for (Settlement s : settlements) {
            Settlement.Villager shepherd = null;
            for (Settlement.Villager v : s.villagers) {
                if (v.alive() && v.job == Settlement.Job.SHEPHERD) {
                    shepherd = v;
                    break;
                }
            }
            float[] flock = s.population() >= 5 ? flockNear(s, fauna, SHEPHERD_RANGE) : null;
            if (shepherd != null) {
                if (flock == null) {
                    shepherd.job = Settlement.Job.FARMER;
                    s.retrain(shepherd, true, true, rng);
                    continue;
                }
                if (shepherd.working || shepherd.hasWorkSite) {
                    guards.add(flock);
                }
                continue;
            }
            if (flock == null || s.alarm > 0f) {
                continue;
            }
            // Someone who can be spared: a woodcutter or hunter, not a
            // farmer with a field to keep.
            for (Settlement.Villager v : s.villagers) {
                if (v.alive() && !v.militia && v.tradeTo == null && !v.carrying && !v.working
                        && v.prey == null && !v.hasBoat
                        && (v.job == Settlement.Job.LUMBERJACK || v.job == Settlement.Job.HUNTER)) {
                    if (!Float.isNaN(v.claimX) && vegetationRef != null) {
                        vegetationRef.release(v.claimX, v.claimZ);
                    }
                    v.claimX = Float.NaN;
                    v.claimZ = Float.NaN;
                    v.job = Settlement.Job.SHEPHERD;
                    v.fieldIndex = -1;
                    v.hasWorkSite = false;
                    break;
                }
            }
        }
        fauna.setGuards(guards);
    }

    // ---------------------------------------------------------------- bridges

    /** Timber a bridge takes, laid by a little at a time. */
    public static final float BRIDGE_WOOD = 20f;
    /** Timber a village can spare for the bridge in a day. */
    private static final float BRIDGE_DAILY = 1.5f;

    /** Bridges finished since the last call, for the news: village, site. */
    private transient List<Object[]> builtBridges;

    public List<Object[]> drainBridges() {
        if (builtBridges == null || builtBridges.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<Object[]> out = new ArrayList<>(builtBridges);
        builtBridges.clear();
        return out;
    }

    /**
     * A village beside a river, grown big enough and at peace, bridges it -
     * so its people can reach the fields and woods on the far bank, and so
     * the land gets a crossing that was not there before. Timber is laid by
     * for it a little each day, between the houses and the weapons that also
     * want it, and the bridge goes up when there is enough. None is built
     * close to a ford or another bridge.
     */
    private void bridge() {
        for (Settlement s : settlements) {
            if (s.population() < minBuilders(s) || s.alarm > 0f || s.sickDays > 0f
                    || (s.wood < 1f && s.bridgeTimber < BRIDGE_WOOD && s.commissioned <= 0f)) {
                continue;
            }
            float[] site = map.bridgeSite(s.x, s.z, s.radius + 55f);
            if (site == null) {
                s.bridgeTimber = 0f;
                continue;
            }
            float laid = Math.min(s.wood, BRIDGE_DAILY);
            s.wood -= laid;
            s.bridgeTimber += laid + paidFelling(s, 1);
            if (s.bridgeTimber < BRIDGE_WOOD) {
                continue;
            }
            s.bridgeTimber = 0f;
            endCommission(s, 1);
            map.buildBridge(site);
            if (paths != null) {
                paths.refresh(site[0], site[1], site[4] + 8f);
                // A road comes over the new bridge to the nearest village
                // on the far bank.
                Roads.connectAcross(map, paths, s, site, settlements);
            }
            if (builtBridges == null) {
                builtBridges = new ArrayList<>();
            }
            builtBridges.add(new Object[]{s, site});
            return;
        }
    }

    // ------------------------------------------------------------- causeways

    /** Timber a causeway takes per unit of bog it crosses, and its bounds. */
    private static final float CAUSEWAY_PER_UNIT = 0.7f, CAUSEWAY_MIN = 8f, CAUSEWAY_MAX = 28f;
    /** Timber a village can spare for it in a day. */
    private static final float CAUSEWAY_DAILY = 1.2f;

    /** Causeways finished since the last call: village, the village it reaches, the spans. */
    private transient List<Object[]> builtCauseways;

    public List<Object[]> drainCauseways() {
        if (builtCauseways == null || builtCauseways.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<Object[]> out = new ArrayList<>(builtCauseways);
        builtCauseways.clear();
        return out;
    }

    /**
     * Where the road between two neighbours goes the long way round a fen,
     * the bigger village lays a causeway straight over it: brushwood and
     * earth for a bed, logs across the top. It takes weeks of timber, and
     * once it is down the way is short and dry - for carts, for the
     * neighbours, and for any army that comes. One village a day looks for
     * such a way, so the search costs little.
     */
    private void causeways(double day) {
        if (paths == null || settlements.isEmpty() || map.marshShare() <= 0f) {
            return;
        }
        Settlement planner = settlements.get((int) day % settlements.size());
        // A village that looked and found no fen on its roads looks again
        // only after a month: the search is the dearest thing done in a day.
        if (planner.causewayPlan == null && planner.population() >= 8 && day - planner.causewayLooked > 30) {
            planCauseway(planner);
            if (planner.causewayPlan == null) {
                planner.causewayLooked = day;
            }
        }
        for (Settlement s : settlements) {
            if (s.causewayPlan == null || s.population() < Math.min(6, minBuilders(s)) || s.alarm > 0f
                    || s.sickDays > 0f || (s.wood < 1f && s.causewayTimber < s.causewayCost && s.commissioned <= 0f)) {
                continue;
            }
            float laid = Math.min(s.wood, CAUSEWAY_DAILY);
            s.wood -= laid;
            s.causewayTimber += laid + paidFelling(s, 2);
            if (s.causewayTimber < s.causewayCost) {
                continue;
            }
            List<float[]> way = new ArrayList<>();
            for (int k = 0; k + 1 < s.causewayPlan.length; k += 2) {
                way.add(new float[]{s.causewayPlan[k], s.causewayPlan[k + 1]});
            }
            s.causewayPlan = null;
            s.causewayTimber = 0f;
            endCommission(s, 2);
            List<float[]> spans = Roads.layCauseway(map, paths, way);
            if (spans.isEmpty()) {
                continue;
            }
            Settlement to = null;
            float[] end = way.get(way.size() - 1);
            for (Settlement t : settlements) {
                if (t != s && Math.hypot(t.x - end[0], t.z - end[1]) < 2f) {
                    to = t;
                }
            }
            for (float[] sp : spans) {
                float minX = Float.MAX_VALUE, minZ = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxZ = -Float.MAX_VALUE;
                for (int k = 0; k + 1 < sp.length; k += 2) {
                    minX = Math.min(minX, sp[k]);
                    maxX = Math.max(maxX, sp[k]);
                    minZ = Math.min(minZ, sp[k + 1]);
                    maxZ = Math.max(maxZ, sp[k + 1]);
                    if (vegetationRef != null) {
                        vegetationRef.clearAround(sp[k], sp[k + 1], 2.2f);
                    }
                }
                float cx = (minX + maxX) * 0.5f, cz = (minZ + maxZ) * 0.5f;
                paths.refresh(cx, cz, (float) Math.hypot(maxX - minX, maxZ - minZ) * 0.5f + 8f);
            }
            if (builtCauseways == null) {
                builtCauseways = new ArrayList<>();
            }
            builtCauseways.add(new Object[]{s, to, spans});
            // Another village may have planned the same way over: let it look again.
            for (Settlement t : settlements) {
                t.wood += t.causewayTimber;
                t.causewayPlan = null;
                t.causewayTimber = 0f;
            }
            return;
        }
    }

    /** Looks for a causeway from a village to one of its nearest neighbours. */
    private void planCauseway(Settlement s) {
        List<Settlement> near = new ArrayList<>(settlements);
        near.remove(s);
        near.sort((a, b) -> Float.compare((float) Math.hypot(a.x - s.x, a.z - s.z),
                (float) Math.hypot(b.x - s.x, b.z - s.z)));
        float bestBog = 0f;
        List<float[]> best = null;
        for (int i = 0; i < Math.min(3, near.size()); i++) {
            Settlement t = near.get(i);
            if (Math.hypot(t.x - s.x, t.z - s.z) > 180f || paths.componentAt(t.x, t.z) != paths.componentAt(s.x, s.z)) {
                continue;
            }
            Object[] route = Roads.causewayRoute(map, paths, s, t);
            if (route == null) {
                continue;
            }
            float bog = (Float) route[1];
            if (best == null || bog < bestBog) {
                @SuppressWarnings("unchecked")
                List<float[]> way = (List<float[]>) route[0];
                best = way;
                bestBog = bog;
            }
        }
        if (best == null) {
            return;
        }
        float[] flat = new float[best.size() * 2];
        for (int k = 0; k < best.size(); k++) {
            flat[k * 2] = best.get(k)[0];
            flat[k * 2 + 1] = best.get(k)[1];
        }
        s.causewayPlan = flat;
        s.causewayCost = Math.max(CAUSEWAY_MIN, Math.min(CAUSEWAY_MAX, bestBog * CAUSEWAY_PER_UNIT));
        s.causewayTimber = 0f;
    }

    // ------------------------------------------------------- commissions

    /** Days a paid job keeps the village at it. */
    public static final float COMMISSION_DAYS = 30f;
    /** Timber the payment buys at once: men taken off the fields to fell trees. */
    public static final float COMMISSION_TIMBER = 6f;
    /** Timber felled for a paid job each day, whatever the store holds. */
    private static final float COMMISSION_DAILY = 0.8f;

    /** What a village is building or could build: 1 bridge, 2 causeway, 3 mill, 0 nothing. */
    public int works(Settlement s) {
        boolean bridge = map.bridgeSite(s.x, s.z, s.radius + 55f) != null;
        // Whatever is already under way comes first.
        if (s.bridgeTimber > 0f && bridge) {
            return 1;
        }
        if (s.causewayPlan != null) {
            return 2;
        }
        if (s.millTimber > 0f && s.mill == null && millSite(s) != null) {
            return 3;
        }
        if (bridge) {
            return 1;
        }
        if (paths != null && map.marshShare() > 0f) {
            planCauseway(s);
            if (s.causewayPlan != null) {
                return 2;
            }
        }
        if (s.mill == null && s.fields.size() >= 2 && millSite(s) != null) {
            return 3;
        }
        return 0;
    }

    /** How far along a village's works are, 0..1; 0 when it has none. */
    public float worksProgress(Settlement s, int works) {
        switch (works) {
            case 1:
                return Math.min(1f, s.bridgeTimber / BRIDGE_WOOD);
            case 2:
                return Math.min(1f, s.causewayTimber / Math.max(1f, s.causewayCost));
            case 3:
                return Math.min(1f, s.millTimber / MILL_WOOD);
            default:
                return 0f;
        }
    }

    /**
     * A lord pays a village to get on with its works: the payment buys a
     * few days of felling at once, and for some weeks after the village
     * fells timber for the job every day and starts it even while small.
     *
     * @return the works paid for (see {@link #works}), 0 when there are none
     */
    public int commission(Settlement s) {
        int works = works(s);
        if (works == 0) {
            return 0;
        }
        s.commissioned = COMMISSION_DAYS;
        s.commissionedWorks = works;
        switch (works) {
            case 1:
                s.bridgeTimber += COMMISSION_TIMBER;
                break;
            case 2:
                s.causewayTimber += COMMISSION_TIMBER;
                break;
            default:
                s.millTimber += COMMISSION_TIMBER;
                break;
        }
        return works;
    }

    /** The paid job is done: the village goes back to its own work. */
    private static void endCommission(Settlement s, int works) {
        if (s.commissionedWorks == works) {
            s.commissioned = 0f;
            s.commissionedWorks = 0;
        }
    }

    /** Smallest village that sets about building: a paid one starts sooner. */
    private static int minBuilders(Settlement s) {
        return s.commissioned > 0f ? 4 : 8;
    }

    /**
     * Timber a paid village fells for the job each day on top of what it
     * spares from its store: men taken off other work to see it done.
     */
    private static float paidFelling(Settlement s, int works) {
        return s.commissioned > 0f && s.commissionedWorks == works ? COMMISSION_DAILY : 0f;
    }

    // ---------------------------------------------------------------- crafts

    /** Villages that became known for something since the last call. */
    private transient List<Settlement> newCrafts;

    public List<Settlement> drainCrafts() {
        if (newCrafts == null || newCrafts.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<Settlement> out = new ArrayList<>(newCrafts);
        newCrafts.clear();
        return out;
    }

    /** Villages whose trade house changed since the last call. */
    private transient List<Settlement> newHalls;

    public List<Settlement> drainHalls() {
        if (newHalls == null) {
            return java.util.Collections.emptyList();
        }
        List<Settlement> out = newHalls;
        newHalls = null;
        return out;
    }

    /**
     * Gives every village without one its trade house, by what the land about
     * it is good for: a mine, a shore, woods, open fields. A trade that many
     * neighbours have already counts for less, so that the villages of a
     * region do not all look alike. Runs again after loading, for saves from
     * before there were any.
     */
    void ensureHalls() {
        Settlement.Craft[] crafts = Settlement.Craft.values();
        int[] used = new int[crafts.length];
        for (Settlement s : settlements) {
            Settlement.House h = s.hall();
            if (h != null) {
                used[h.trade.ordinal()]++;
            }
        }
        for (Settlement s : settlements) {
            if (s.hall() != null && s.style != null || s.houses.isEmpty()) {
                continue;
            }
            int wooded = 0, hilly = 0, land = 0;
            for (int k = 0; k < 96; k++) {
                double a = k * 2.39996;
                float r = s.radius + 6f + 44f * (k / 96f);
                int ix = Math.round(s.x + (float) Math.cos(a) * r), iz = Math.round(s.z + (float) Math.sin(a) * r);
                if (ix < 1 || iz < 1 || ix > BattleMap.VERTS - 2 || iz > BattleMap.VERTS - 2 || map.isWater(ix, iz)) {
                    continue;
                }
                land++;
                WorldMap.Terrain t = map.terrain(ix, iz);
                wooded += t == WorldMap.Terrain.FOREST ? 1 : 0;
                hilly += t == WorldMap.Terrain.HILLS || t == WorldMap.Terrain.MOUNTAIN ? 1 : 0;
            }
            float wood = wooded / (float) Math.max(1, land), hill = hilly / (float) Math.max(1, land);
            if (s.style == null) {
                s.style = s.reedBeds ? Settlement.Style.REED
                        : hill > 0.28f && hill >= wood ? Settlement.Style.STONE
                        : wood > 0.28f ? Settlement.Style.LOG : Settlement.Style.FRAMED;
            }
            if (s.hall() != null) {
                continue;
            }
            float[] score = new float[crafts.length];
            score[Settlement.Craft.FARMING.ordinal()] = 0.9f + 0.9f * s.fields.size() / s.houses.size();
            score[Settlement.Craft.FISHING.ordinal()] = s.hasShore() ? 1.5f + 0.2f * s.shores.size() : -9f;
            score[Settlement.Craft.TIMBER.ordinal()] = 0.7f + 2.6f * wood;
            score[Settlement.Craft.HUNTING.ordinal()] = 0.8f + 1.3f * wood + 1.2f * hill;
            score[Settlement.Craft.MINING.ordinal()] = s.mine ? 3f : -9f;
            if (s.craft != null) {
                // It has a name already: that settles it.
                score[s.craft.ordinal()] += 20f;
            }
            int best = 0;
            for (int c = 0; c < crafts.length; c++) {
                score[c] -= 0.9f * used[c];
                if (score[c] > score[best]) {
                    best = c;
                }
            }
            used[best]++;
            float nx = Float.NaN, nz = Float.NaN;
            if (crafts[best] == Settlement.Craft.FISHING && s.hasShore()) {
                nx = s.shores.get(0)[0];
                nz = s.shores.get(0)[1];
            } else if (crafts[best] == Settlement.Craft.MINING) {
                for (float[] d : deposits()) {
                    if (Float.isNaN(nx) || Math.hypot(d[0] - s.x, d[1] - s.z) < Math.hypot(nx - s.x, nz - s.z)) {
                        nx = d[0];
                        nz = d[1];
                    }
                }
            }
            s.settleHall(crafts[best], nx, nz);
        }
        for (Settlement s : settlements) {
            if (!s.orchardTried) {
                plantOrchard(s);
            }
            if (s.orchardAt != null) {
                map.reserve(s.orchardAt[0], s.orchardAt[1], s.orchardAt[2]);
            }
        }
        for (Settlement s : settlements) {
            if (!s.yardTried) {
                layYard(s);
            }
            if (s.yardAt != null) {
                map.reserve(s.yardAt[0], s.yardAt[1], YARD_REACH);
            }
        }
    }

    /** From the middle of a churchyard to its corners. */
    private static final float YARD_REACH = 4.8f;

    /**
     * Finds the churchyard's place: level ground just outside the village,
     * clear of houses, fields, roads and the orchard. It is only there to be
     * seen, and nothing in the village depends on it.
     */
    private void layYard(Settlement s) {
        s.yardTried = true;
        for (int k = 0; k < 90; k++) {
            double a = s.id * 1.7 + k * 2.39996;
            float d = s.radius + 9f + (k / 15) * 3f, cx = s.x + (float) Math.cos(a) * d, cz = s.z + (float) Math.sin(a) * d;
            boolean clear = !map.landmarks().occupied(cx, cz, YARD_REACH) && !map.reservedAt(cx, cz);
            for (Settlement o : settlements) {
                clear &= o.yardAt == null || Math.hypot(o.yardAt[0] - cx, o.yardAt[1] - cz) > 2 * YARD_REACH;
                clear &= o.orchardAt == null || Math.hypot(o.orchardAt[0] - cx, o.orchardAt[1] - cz) > o.orchardAt[2] + YARD_REACH;
                clear &= o.mill == null || Math.hypot(o.mill[0] - cx, o.mill[1] - cz) > 8f;
                for (Settlement.Field f : o.fields) {
                    clear &= Math.hypot(f.x - cx, f.z - cz) > Math.max(f.halfWidth, f.halfDepth) + YARD_REACH - 0.4f;
                }
                for (Settlement.House h : o.houses) {
                    clear &= Math.hypot(h.x - cx, h.z - cz) > YARD_REACH + 2.6f;
                }
            }
            for (float[] d0 : deposits()) {
                clear &= Math.hypot(d0[0] - cx, d0[1] - cz) > 9f;
            }
            if (!clear) {
                continue;
            }
            float low = Float.MAX_VALUE, high = -Float.MAX_VALUE;
            for (int i = 0; i < 25 && clear; i++) {
                float x = cx + (i % 5 - 2) * 2.1f, z = cz + (i / 5 - 2) * 2.1f;
                clear = x > 4f && z > 4f && x < BattleMap.VERTS - 5 && z < BattleMap.VERTS - 5 && Unit.passable(map, x, z, false)
                        && map.marshAt(x, z) < 0.1f && map.tracks().roadAt(x, z) < 0.05f && !map.isCrossing(x, z);
                if (clear) {
                    low = Math.min(low, map.elevationAt(x, z));
                    high = Math.max(high, map.elevationAt(x, z));
                }
            }
            if (clear && high - low < 1.5f) {
                s.yardAt = new float[]{cx, cz, (float) -Math.sin(a), (float) Math.cos(a)};
                return;
            }
        }
    }

    /**
     * Settles what each village is known for: the craft it does markedly more
     * of than the region as a whole. Everyone farms, so farming marks a
     * village only where it farms well beyond the rest; a shore, a mine or
     * deep woods show up at once. A reputation sticks: a village keeps its
     * craft until another clearly overtakes it.
     */
    private void reckonCrafts() {
        Settlement.Craft[] crafts = Settlement.Craft.values();
        float[] region = new float[crafts.length];
        float regionTotal = 0f;
        for (Settlement s : settlements) {
            s.forgetOutput();
            for (Settlement.Craft c : crafts) {
                region[c.ordinal()] += s.output(c);
                regionTotal += s.output(c);
            }
        }
        if (regionTotal <= 0f) {
            return;
        }
        for (Settlement s : settlements) {
            float total = 0f;
            for (Settlement.Craft c : crafts) {
                total += s.output(c);
            }
            if (total < 60f || s.population() < 4) {
                continue;
            }
            float currentLift = 0f;
            if (s.craft != null) {
                currentLift = s.output(s.craft) / total
                        / Math.max(0.08f, region[s.craft.ordinal()] / regionTotal);
                if (currentLift < 0.9f) {
                    // No better at it than anyone else any more: the name
                    // fades with the work.
                    s.craft = null;
                    currentLift = 0f;
                }
            }
            Settlement.Craft best = null;
            float bestLift = 0f;
            for (Settlement.Craft c : crafts) {
                float share = s.output(c) / total;
                float regionShare = region[c.ordinal()] / regionTotal;
                float lift = share / Math.max(0.08f, regionShare);
                if (share >= 0.12f && lift > bestLift) {
                    bestLift = lift;
                    best = c;
                }
            }
            if (best == null || best == s.craft) {
                continue;
            }
            // A new reputation has to stand clear of the region, and of the old one.
            if (bestLift >= 1.5f && bestLift > currentLift * 1.4f) {
                s.craft = best;
                if (newCrafts == null) {
                    newCrafts = new ArrayList<>();
                }
                newCrafts.add(s);
            }
        }
    }

    // ---------------------------------------------------------------- plague

    /** How prone the region is to sickness; a wet land breeds fevers. */
    private transient float plagueRisk = 1f;

    /** A village fell sick, spread it, or got over it: for the news. */
    public static final class Outbreak {
        public final Settlement village;
        /** 0 broke out, 1 spread here from a neighbour, 2 passed. */
        public final int kind;
        public final int dead;

        Outbreak(Settlement village, int kind, int dead) {
            this.village = village;
            this.kind = kind;
            this.dead = dead;
        }
    }

    private transient List<Outbreak> outbreaks;

    public List<Outbreak> drainOutbreaks() {
        if (outbreaks == null || outbreaks.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<Outbreak> out = new ArrayList<>(outbreaks);
        outbreaks.clear();
        return out;
    }

    private void tell(Settlement s, int kind, int dead) {
        if (outbreaks == null) {
            outbreaks = new ArrayList<>();
        }
        outbreaks.add(new Outbreak(s, kind, dead));
    }

    /**
     * Sickness, once a day. A crowded village in the damp seasons can fall
     * ill; while it is sick its people weaken, some die, nobody trusts the
     * lord who lets it happen, and the fever creeps to neighbouring villages
     * along the roads. After a couple of weeks it passes and the survivors
     * are spared for a season. Armies do well to keep away (see Warband).
     */
    private void plague(double day) {
        boolean damp = season == GameClock.Season.SPRING || season == GameClock.Season.AUTUMN;
        for (Settlement s : settlements) {
            if (s.immuneDays > 0f) {
                s.immuneDays -= 1f;
            }
            if (s.sickDays > 0f) {
                s.sickDays -= 1f;
                for (Settlement.Villager v : s.villagers) {
                    v.health = Math.max(8, v.health - 7);
                }
                if (!s.villagers.isEmpty() && rng.nextFloat() < 0.18f) {
                    Settlement.Villager dead = s.villagers.remove(rng.nextInt(s.villagers.size()));
                    if (dead.prey != null) {
                        dead.prey.claimed = false;
                        dead.prey.hunted = false;
                    }
                    dead.wound(dead.health + 1);
                    s.fallen.add(dead);
                    s.plagueDead++;
                }
                s.loyalty = Math.max(0f, s.loyalty - 0.012f);
                if (s.sickDays <= 0f) {
                    s.sickDays = 0f;
                    s.immuneDays = 80f;
                    tell(s, 2, s.plagueDead);
                    s.plagueDead = 0;
                }
                continue;
            }
            if (s.immuneDays > 0f || s.population() < 6) {
                continue;
            }
            // Catching it from a sick neighbour down the road.
            for (Settlement o : settlements) {
                if (o != s && o.sickDays > 1f && Math.hypot(o.x - s.x, o.z - s.z) < 120f
                        && rng.nextFloat() < 0.035f) {
                    s.sickDays = 9f + rng.nextInt(6);
                    tell(s, 1, 0);
                    break;
                }
            }
            if (s.sickDays > 0f) {
                continue;
            }
            float crowd = s.capacity > 0 ? s.population() / (float) s.capacity : 1f;
            // Marsh fever: a village beside a fen breathes its summer air.
            float fen = fenNear(s);
            boolean warm = season != GameClock.Season.WINTER;
            float chance = 0.0007f * plagueRisk * (damp ? 1.6f : 1f) * (crowd > 0.9f ? 2f : 1f)
                    * (warm ? 1f + 3f * fen : 1f);
            if (rng.nextFloat() < chance) {
                s.sickDays = 10f + rng.nextInt(6);
                tell(s, 0, 0);
            }
        }
    }

    /** How much fen lies round a village, 0..1, from a ring just outside its houses. */
    public float fenNear(Settlement s) {
        float sum = 0f;
        for (int k = 0; k < 12; k++) {
            double a = k * Math.PI / 6;
            float r = s.radius + (k % 2 == 0 ? 12f : 30f);
            sum += map.marshAt(s.x + (float) Math.cos(a) * r, s.z + (float) Math.sin(a) * r);
        }
        return Math.min(1f, sum / 12f * 1.5f);
    }

    /** The region's soil and winters, from its traits. */
    private transient float fertility = 1f, winterHunger = 1f;
    /** Extra ore outcrops to place, if they have not been placed yet. */
    private transient int extraDeposits;

    public void setTraits(RegionTraits traits) {
        fertility = traits.fertility();
        winterHunger = traits.winterHunger();
        extraDeposits = traits.extraDeposits();
        plagueRisk = traits.has(RegionTraits.Trait.WET) ? 2.2f : 1f;
    }

    /**
     * Season multiplier on what a trip brings home. Hunting and fishing are
     * left alone - a deer in autumn is still a deer. Only what grows follows
     * the calendar.
     */
    private float seasonYield(Settlement.Job job) {
        if (job != Settlement.Job.FARMER) {
            return 1f;
        }
        switch (season) {
            case SPRING:
                return 1.5f * fertility;
            case SUMMER:
                return 1.8f * fertility;
            case AUTUMN:
                return 1.2f * fertility;
            case WINTER:
            default:
                return 0f;
        }
    }

    /**
     * Fires burn down over a few days; a burnt house shelters nobody, so a
     * razed village shrinks as well as changing hands.
     */
    private void burn(Settlement s) {
        for (Settlement.House h : s.houses) {
            if (h.burning > 0f) {
                h.burning -= 1f;
                if (h.burning <= 0f) {
                    h.burning = 0f;
                    h.doused = 0f;
                    h.ruined = true;
                }
            }
        }
    }

    /** A house put up since the last drain: new, or rebuilt from ashes. */
    public static final class Build implements java.io.Serializable {
        private static final long serialVersionUID = 1L;


        public final Settlement village;
        public final Settlement.House house;
        public final boolean fresh;

        Build(Settlement village, Settlement.House house, boolean fresh) {
            this.village = village;
            this.house = house;
            this.fresh = fresh;
        }
    }

    private final List<Build> builds = new ArrayList<>();

    public List<Build> drainBuilds() {
        if (builds.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<Build> out = new ArrayList<>(builds);
        builds.clear();
        return out;
    }

    private final List<float[]> chopEvents = new ArrayList<>();

    /**
     * Work worth hearing, with where it happened.
     *
     * Returned rather than played here: this class knows nothing about the
     * camera, and a chop on the far side of the region must not be audible. The
     * caller decides what is in earshot.
     */
    public List<float[]> drainChopEvents() {
        if (chopEvents.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<float[]> out = new ArrayList<>(chopEvents);
        chopEvents.clear();
        return out;
    }

    /**
     * A patch of water off the village's shore, for a fisher with a boat.
     */
    private float[] openWater(Settlement s) {
        for (int i = 0; i < 60; i++) {
            double a = rng.nextFloat() * Math.PI * 2;
            float r = 8f + rng.nextFloat() * 26f;
            float[] from = s.shores.get(rng.nextInt(s.shores.size()));
            float wx = from[0] + (float) Math.cos(a) * r;
            float wz = from[1] + (float) Math.sin(a) * r;
            if (onMap(wx, wz) && map.isFishingWater(wx, wz)) {
                return new float[]{wx, wz};
            }
        }
        return null;
    }

    /** Whether he is the one of those sharing a plot who mows it. */
    private static boolean firstOn(Settlement s, Settlement.Villager v) {
        for (Settlement.Villager o : s.villagers) {
            if (o.alive() && o.job == Settlement.Job.FARMER && o.fieldIndex == v.fieldIndex) {
                return o == v;
            }
        }
        return false;
    }

    /** Paces a mower gets along his swathe in a game day: one good step to a stroke. */
    private static final float MOWS = 13f;

    /**
     * A farmer at his work: hoeing while the crop grows, and once it is ripe
     * bringing it in, swathe by swathe over several days. One mows; whoever
     * shares the plot with him gathers up behind.
     */
    private void tend(Settlement s, Settlement.Villager v, float gameDays) {
        v.toil = Settlement.Villager.HOEING;
        Settlement.Field f = v.fieldIndex >= 0 && v.fieldIndex < s.fields.size() ? s.fields.get(v.fieldIndex) : null;
        if (f == null || season == GameClock.Season.WINTER
                || v.distanceTo(f.x, f.z) > f.halfWidth + f.halfDepth + 3f) {
            v.toil = Settlement.Villager.CHORES;
            return;
        }
        if (!f.ripe()) {
            return;
        }
        if (!firstOn(s, v)) {
            v.toil = f.cut > 0.15f ? Settlement.Villager.GATHERING : Settlement.Villager.HOEING;
            return;
        }
        v.toil = f.crop == Settlement.Crop.WHEAT ? Settlement.Villager.MOWING
                : f.crop == Settlement.Crop.ROOTS ? Settlement.Villager.DIGGING : Settlement.Villager.GATHERING;
        f.cut += gameDays * MOWS / f.swathe();
        if (f.cut >= 1f) {
            f.cut = 1f;
            f.growth = 0f;
            return;
        }
        // He goes along with the edge of the standing crop.
        float[] at = f.edge();
        float dx = at[0] - v.x, dz = at[1] - v.z;
        float d = (float) Math.sqrt(dx * dx + dz * dz), step = Math.min(d, gameDays * MOWS * 1.8f);
        if (d > 1e-3f) {
            v.x += dx / d * step;
            v.z += dz / d * step;
        }
        v.targetX = v.x;
        v.targetZ = v.z;
        v.face(at[2], at[3]);
    }

    /**
     * Where on his plot a farmer works. Two or three to a field stand side by
     * side along its rows, a couple of paces apart, instead of all on its
     * middle one inside another.
     */
    private float[] plotSpot(Settlement s, Settlement.Villager v, Settlement.Field f) {
        int rank = 0, sharing = 0;
        for (Settlement.Villager o : s.villagers) {
            if (!o.alive() || o.job != Settlement.Job.FARMER || o.fieldIndex != v.fieldIndex) {
                continue;
            }
            if (o == v) {
                rank = sharing;
            }
            sharing++;
        }
        if (sharing <= 1) {
            return new float[] {f.x, f.z};
        }
        float gap = 2.8f;
        int across = Math.max(1, Math.min(sharing, (int) (f.halfWidth * 2f / gap)));
        int rows = (sharing + across - 1) / across;
        int col = rank % across, row = rank / across;
        float u = (col - (Math.min(across, sharing) - 1) * 0.5f) * gap;
        float w = (row - (rows - 1) * 0.5f) * gap;
        u = Math.max(-f.halfWidth + 0.8f, Math.min(f.halfWidth - 0.8f, u));
        w = Math.max(-f.halfDepth + 0.8f, Math.min(f.halfDepth - 0.8f, w));
        float ca = (float) Math.cos(f.angle), sa = (float) Math.sin(f.angle);
        return new float[] {f.x + u * ca - w * sa, f.z + u * sa + w * ca};
    }

    /**
     * A place on the bank for a fisher: the surveyed spot fewest others are
     * already fishing from, and if every one has someone, a couple of paces
     * along from him on dry ground - not standing in the same boots.
     */
    private float[] bankSpot(Settlement s, Settlement.Villager v) {
        int n = s.shores.size();
        int start = rng.nextInt(n);
        float[] best = null;
        int fewest = Integer.MAX_VALUE;
        for (int k = 0; k < n; k++) {
            float[] spot = s.shores.get((start + k) % n);
            int there = 0;
            for (Settlement.Villager o : s.villagers) {
                if (o != v && o.alive() && o.job == Settlement.Job.FISHER && !o.hasBoat
                        && Math.abs(o.targetX - spot[0]) < 1.5f && Math.abs(o.targetZ - spot[1]) < 1.5f) {
                    there++;
                }
            }
            if (there < fewest) {
                fewest = there;
                best = spot;
                if (there == 0) {
                    break;
                }
            }
        }
        if (fewest == 0) {
            return best;
        }
        for (int tries = 0; tries < 8; tries++) {
            double a = rng.nextFloat() * Math.PI * 2;
            float r = 1.8f + 0.6f * Math.min(4, fewest);
            float x = best[0] + (float) Math.cos(a) * r, z = best[1] + (float) Math.sin(a) * r;
            if (onMap(x, z) && !map.isWater(clamp(x), clamp(z))) {
                return new float[] {x, z};
            }
        }
        return best;
    }

    /**
     * What a farmer can do in winter, of what the village's land offers;
     * the farmers share themselves out over it by their place in the village.
     * Null when there is nothing at all.
     */
    private Settlement.Job winterTrade(Settlement s, Settlement.Villager v, Vegetation vegetation, Fauna fauna) {
        java.util.List<Settlement.Job> open = new ArrayList<>(4);
        if (s.hasShore()) {
            open.add(Settlement.Job.FISHER);
        }
        if (fauna != null && !fauna.sheep().isEmpty()) {
            open.add(Settlement.Job.HUNTER);
        }
        if (vegetation != null) {
            float[] tree = vegetation.claimTreeNear(s.x, s.z, WORK_RANGE);
            if (tree != null) {
                vegetation.release(tree[0], tree[1]);
                open.add(Settlement.Job.LUMBERJACK);
            }
        }
        if (open.isEmpty()) {
            return null;
        }
        return open.get(Math.max(0, s.villagers.indexOf(v)) % open.size());
    }

    /**
     * No work to be had: stay on the square and try again tomorrow.
     */
    private void idle(Settlement s, Settlement.Villager v) {
        v.targetX = s.x;
        v.targetZ = s.z;
        v.load = 0f;
        // Not stuck for ever on the square: after a couple of empty days he
        // takes up whatever trade still has work, and on the way home he
        // steps aside so the square does not turn into a crowd.
        if (++v.idleDays >= 2) {
            float[] tree = vegetationRef == null ? null
                    : vegetationRef.claimTreeNear(v.x, v.z, WORK_RANGE);
            boolean trees = tree != null;
            if (trees) {
                vegetationRef.release(tree[0], tree[1]);
            }
            boolean game = faunaRef != null && !faunaRef.sheep().isEmpty();
            s.retrain(v, trees, game, rng);
        }
        double a = rng.nextFloat() * Math.PI * 2;
        float r = 2.5f + rng.nextFloat() * Math.max(1f, s.radius - 4f);
        float tx = s.x + (float) Math.cos(a) * r, tz = s.z + (float) Math.sin(a) * r;
        if (onMap(tx, tz) && !map.isWater(clamp(tx), clamp(tz))) {
            v.targetX = tx;
            v.targetZ = tz;
        }
    }

    private Vegetation vegetationRef;
    private Fauna faunaRef;

    /**
     * Timber lying near the village is carried in by whoever is free. Arms
     * and food are left where they fell for a captain to pick up. Only in
     * peace: nobody goes out while the alarm is ringing.
     */
    private void fetchLoot(Settlement s) {
        if (remnants == null || s.alarm > 0f || remnants.loot().isEmpty()) {
            return;
        }
        float reach = s.radius + 35f;
        for (Remnants.Loot l : remnants.loot()) {
            // Arms and food lying on the field are the lord's to take or
            // leave; the villagers only carry in timber.
            if (l.kind != Remnants.Loot.Kind.WOOD) {
                continue;
            }
            if (l.fetcher != null && l.fetcher.alive() && l.fetcher.fetching == l) {
                continue;
            }
            if (Math.hypot(l.x - s.x, l.z - s.z) > reach) {
                continue;
            }
            for (Settlement.Villager v : s.villagers) {
                if (v.alive() && !v.militia && !v.working && !v.carrying && v.fetching == null && v.stoking == null
                    && !v.crafting && !v.picking
                        && v.prey == null && Float.isNaN(v.claimX)
                        && !(v.hasBoat && map.isWater(clamp(v.x), clamp(v.z)))) {
                    v.fetching = l;
                    l.fetcher = v;
                    v.targetX = l.x;
                    v.targetZ = l.z;
                    return;
                }
            }
            return;
        }
    }

    /**
     * People move from a full village to a neighbour with empty houses, the
     * same lord's or nobody's - which is how a village emptied by war fills
     * again instead of standing as a ghost town for the rest of the game.
     */
    private void migrate(Settlement from) {
        if (from.hasRoom() || from.alarm > 0f || from.population() < 4
                || from.food < from.population() * 1.2f) {
            return;
        }
        Settlement best = null;
        float bestD = 160f;
        for (Settlement to : settlements) {
            if (to == from || !to.hasRoom() || to.alarm > 0f || !to.reachable) {
                continue;
            }
            boolean welcome = to.owner == from.owner
                    || (to.population() == 0 && to.owner == Faction.NEUTRAL);
            float d = (float) Math.hypot(to.x - from.x, to.z - from.z);
            if (welcome && d < bestD) {
                bestD = d;
                best = to;
            }
        }
        if (best == null || rng.nextFloat() > 0.35f) {
            return;
        }
        for (Settlement.Villager v : from.villagers) {
            if (v.alive() && !v.militia && !v.working && !v.carrying && v.weapon == null
                    && v.prey == null && Float.isNaN(v.claimX)) {
                v.deadDays = Float.MAX_VALUE; // leaves without a corpse
                from.villagers.remove(v);
                if (best.population() == 0 && best.owner == Faction.NEUTRAL) {
                    best.owner = from.owner;
                }
                best.adopt(v.x, v.z, null, v.health, v.ageDays, rng);
                Settlement.Villager moved = best.villagers.get(best.villagers.size() - 1);
                moved.female = v.female;
                moved.variant = v.variant;
                return;
            }
        }
    }
}
