package com.crownandblade.world;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Random;

/**
 * A captain and the men who follow him - the player's, or a rival's.
 *
 * Only the captain takes orders. Soldiers have no destination of their own
 * while marching - they walk the ground he already covered, which is what
 * produces a column rather than a swarm and costs nothing in pathfinding. The
 * trail is a short queue of the captain's recent positions; each man walks the
 * one that is his rank's distance back. When fighting starts, every man picks
 * his own opponent and the column dissolves into a melee; when it ends, they
 * fall back in.
 *
 * Supplies sit with the captain alone. That is the Powermonger arrangement
 * and it is what makes distance dangerous: an army far from anything it can
 * eat is an army about to stop being an army.
 */
public final class Warband implements java.io.Serializable {
    private static final long serialVersionUID = 1L;


    /** World units a marching man covers in one game day. */
    public static final float MARCH_SPEED = 26f;

    /** Distance between ranks of the column, and between men in a rank. */
    // Room for men drawn at the larger figure scale: closer than this they
    // stand inside one another's outlines.
    private static final float RANK_SPACING = 2.7f;
    private static final float LANE_SPACING = 1.9f;
    private static final float TRAIL_STEP = 0.6f;
    private static final int TRAIL = 260;

    public static final float FOOD_PER_MAN_PER_DAY = 0.16f;
    private static final float START_FOOD = 40f;

    /** How close to a village the captain must stand to deal with it. */
    public static final float REACH = 30f;

    public static final int MAX_HEALTH = 100;
    public static final int CAPTAIN_HEALTH = 320;

    public enum Order {
        CAMP, MOVE, HUNT, ATTACK_BAND, ATTACK_VILLAGE
    }

    /**
     * How the band treats the people it meets - Powermonger's three moods.
     * Passive persuades and never strikes first; neutral fights those who
     * resist; aggressive kills everyone in its way and burns what they built.
     */
    public enum Posture {
        PASSIVE, NEUTRAL, AGGRESSIVE
    }

    public static final class Soldier extends Unit implements java.io.Serializable {
        private static final long serialVersionUID = 1L;


        public final Warband band;
        /** A wool cloak: winter marching bites him far less. */
        public boolean cloak;
        /** Game days he has been held up mid-march, to tell a check from a halt. */
        public float stillDays;
        public float ageDays;
        public float loyalty = 1f;
        public boolean deserted;
        public int rank;
        /** Where a deserter is heading to start a new life, or null. */
        public Settlement refuge;

        Soldier(Warband band) {
            this.band = band;
        }

        @Override
        public Faction faction() {
            return deserted ? Faction.NEUTRAL : band.faction;
        }

        /** Enemies this man has brought down. */
        public int kills;

        /** 0 a recruit, 1 blooded (two kills), 2 a veteran (six). */
        public int veterancy() {
            return kills >= 6 ? 2 : (kills >= 2 ? 1 : 0);
        }

        /** Drilled men hit harder than farmers with the same tool; old hands harder still. */
        @Override
        public int damage() {
            return Math.round(super.damage() * 1.3f * (1f + 0.12f * veterancy()));
        }

        /** A padded jack turns some of what a pitchfork does. */
        @Override
        public float armour() {
            return 0.25f;
        }
    }

    private boolean fleeingHurt() {
        return captain.health < captain.maxHealth * 0.6f;
    }

    /** Whether the lord rides hard: on a forced march, or getting away wounded. */
    public boolean spurred() {
        return forced || fleeingHurt();
    }

    public static final class Captain extends Unit implements java.io.Serializable {
        private static final long serialVersionUID = 1L;


        public final Warband band;
        public String name = "";
        /** His horse, or null for one who goes on foot; for show only (Mounts). */
        public transient Mounts.Mount mount;

        public boolean mounted() {
            return mount != null && mount.ridden && alive();
        }

        @Override
        protected boolean inSaddle() {
            return mount != null && mount.ridden && mount.climb >= 1f;
        }

        /** How far he is up in the saddle, 0..1. */
        public float raised() {
            return mounted() ? mount.climb : 0f;
        }

        /** Where he is seen: getting up or down, or stepping aside, he is a little off his place. */
        public float seenX() {
            return mount == null || !alive() ? x : mount.ridden ? mount.x : x + mount.footX;
        }

        public float seenZ() {
            return mount == null || !alive() ? z : mount.ridden ? mount.z : z + mount.footZ;
        }

        Captain(Warband band) {
            this.band = band;
        }

        /** Rival lords keep to the roads; the player's captain goes where he is sent. */
        @Override
        protected boolean followsPaths() {
            return band.faction != Faction.PLAYER;
        }

        @Override
        public Faction faction() {
            return band.faction;
        }

        @Override
        public int damage() {
            return 26;
        }

        @Override
        public float interval() {
            return 0.09f;
        }

        @Override
        public float armour() {
            return 0.4f;
        }
    }

    public final Faction faction;
    public final Captain captain;
    /** Where the band last made camp; deserters drift back to it. */
    public float rallyX, rallyZ;

    public float ageDays = 30f * 160f;
    public float food = START_FOOD;
    public boolean starving;
    /** Game days into the killing stroke at a hunted animal, or negative. */
    private float huntBlow = -1f;
    /** Game days from raising the blade to the animal falling. */
    private static final float HUNT_BLOW_LANDS = 0.07f;
    private boolean struck;
    private float followThrough;

    /** True once after the captain's blade has brought an animal down. */
    public boolean takeStruck() {
        boolean was = struck;
        struck = false;
        return was;
    }
    /**
     * Out in the open in winter: a band on the march then eats more, heals
     * not at all and grumbles. Camp, with fires, is the cure.
     */
    public boolean cold;
    public Posture posture = Posture.NEUTRAL;

    /** Burns until the captain first breaks camp, then never again. */
    public boolean campfireLit = true;

    /** Arms the captain holds but has not yet handed to anyone. */
    public final int[] stores = new int[Settlement.Weapon.values().length];

    /** Set once the fallen captain's body has gone to the corpse list. */
    public boolean captainBuried;

    /** Men who died since the last collection, for the corpse list. */
    public final List<Unit> fallen = new ArrayList<>();

    private final List<Soldier> soldiers = new ArrayList<>();
    private final Deque<float[]> trail = new ArrayDeque<>();
    private final Random rng;
    private final BattleMap map;

    private Order order = Order.CAMP;
    private float orderX, orderZ;
    private Fauna.Sheep quarry;
    private Warband enemy;
    private Settlement village;
    private double lastPassDay = -1;

    /** True while the captain covered ground in the last advance. */
    private boolean marching;

    private Pathfinder paths;
    private List<float[]> route = new ArrayList<>();
    private int routeIndex;
    private float routedX = Float.NaN, routedZ;
    private float routeAge;
    private float bestApproach = Float.MAX_VALUE;
    private float noProgress;

    /** Lets the captain plan marches around water instead of into it. */
    public void setPathfinder(Pathfinder paths) {
        this.paths = paths;
    }

    /** A new order: the old way, and whatever went with it, is forgotten. */
    private void forgetRoute() {
        replan();
        avoid = null;
        guarded = null;
        if (raid) {
            // However a raid ends, the men go back to the orders they had.
            raid = false;
            if (posture == Posture.AGGRESSIVE && before != null) {
                posture = before;
            }
        }
    }

    /** On a raid: in, fire to the trade house, and out again the way he came. */
    private boolean raid;
    private float raidFromX, raidFromZ;
    private Posture before;

    /**
     * Rides at a village not to take it but to burn the house of its trade.
     * The bell rings and the militia turns out as for any attack; once the
     * roof is alight the band makes off.
     *
     * @return false when there is nothing there to burn
     */
    public boolean orderRaid(Settlement s) {
        Settlement.House h = s.hall();
        if (h == null || h.ruined || h.burning > 0f || s.population() == 0) {
            return false;
        }
        if (raiding(s)) {
            return true;
        }
        Posture mood = posture;
        orderAttack(s);
        raid = true;
        before = mood;
        posture = Posture.AGGRESSIVE;
        raidFromX = captain.x;
        raidFromZ = captain.z;
        orderX = h.x;
        orderZ = h.z;
        return true;
    }

    public boolean raiding(Settlement s) {
        return raid && order == Order.ATTACK_VILLAGE && village == s;
    }

    /** The deed is done, by him or by someone else: away. */
    void endRaid() {
        retreatTo(raidFromX, raidFromZ);
    }

    private void replan() {
        routedX = Float.NaN;
        route.clear();
    }

    /** A crossing the march goes round, held by an enemy; null for none. */
    private float[] avoid;
    /** The crossing this band is holding, or on its way to hold; null for none. */
    private float[] guarded;

    /** Marches on under the same order, but by another way than over this crossing. */
    public void goRound(float[] crossing) {
        if (avoid != crossing) {
            replan();
            avoid = crossing;
        }
    }

    /** The crossing the march goes round, or null. */
    public float[] goingRound() {
        return avoid;
    }

    Pathfinder pathfinder() {
        return paths;
    }

    /**
     * To the near bank of a crossing, to hold it: the men in a line across
     * the way up from the water, the bows behind them.
     *
     * @return false when there is no footing on this bank
     */
    public boolean orderGuard(float[] crossing) {
        float[] at = Crossings.bank(map, crossing, captain.x, captain.z);
        if (at == null) {
            return false;
        }
        orderMove(at[0], at[1]);
        guarded = crossing;
        return true;
    }

    /** The crossing this band is holding, or on its way to; null for none. */
    public float[] guarding() {
        return guarded;
    }

    /** Standing in line at a crossing, barring it. */
    public boolean barring() {
        return guarded != null && holding && captain.alive();
    }

    /**
     * Next point to walk to on the way to the order's target.
     *
     * The route is planned once and re-planned only when the target has moved
     * a few strides or the march has stalled, so a chase costs a search every
     * so often rather than every frame.
     */
    private float[] waypoint(float gameDays) {
        routeAge += gameDays;
        boolean moving = order == Order.ATTACK_BAND || order == Order.HUNT;
        boolean stale = Float.isNaN(routedX) || route.isEmpty()
                || Math.abs(routedX - orderX) + Math.abs(routedZ - orderZ) > 6f
                || (moving && routeAge > 0.8f);
        if (stale) {
            // With boats for everyone the band simply goes straight: water
            // is a road, not a wall.
            route = paths == null || canSail() ? new ArrayList<>(List.of(new float[]{orderX, orderZ}))
                    : paths.route(captain.x, captain.z, orderX, orderZ, avoid);
            routeIndex = 0;
            bestApproach = Float.MAX_VALUE;
            noProgress = 0f;
            routedX = orderX;
            routedZ = orderZ;
            routeAge = 0f;
        }
        if (route.isEmpty()) {
            return null;
        }
        while (routeIndex < route.size() - 1) {
            float[] w = route.get(routeIndex);
            if (captain.distanceTo(w[0], w[1]) > 2f) {
                break;
            }
            routeIndex++;
            bestApproach = Float.MAX_VALUE;
        }
        // Progress watchdog: sliding along a shore can keep him moving
        // without getting any closer. If the waypoint has not come nearer
        // in a while, plan again from where he actually stands, and let him
        // wade if that still does not help.
        float[] w = route.get(routeIndex);
        float d = captain.distanceTo(w[0], w[1]);
        if (d < bestApproach - 0.5f) {
            bestApproach = d;
            noProgress = 0f;
        } else {
            noProgress += gameDays;
            if (noProgress > 0.35f) {
                noProgress = 0f;
                bestApproach = Float.MAX_VALUE;
                captain.stuck = Math.max(captain.stuck, 0.8f);
                routedX = Float.NaN;
            }
        }
        return w;
    }

    public Warband(BattleMap map, Faction faction, float campX, float campZ, long seed,
                   int soldierCount) {
        this.map = map;
        this.faction = faction;
        this.rng = new Random(seed ^ 0x6A09E667L);
        this.rallyX = campX;
        this.rallyZ = campZ;
        this.captain = new Captain(this);
        captain.x = campX;
        captain.z = campZ;
        captain.health = CAPTAIN_HEALTH;
        captain.maxHealth = CAPTAIN_HEALTH;
        captain.weapon = Settlement.Weapon.SWORD;
        captain.facing = rng.nextInt(8);
        // The first camp's fire burns a couple of strides from the captain,
        // as every later one does - not under him, which sat him in the
        // flames until the player struck camp again.
        V2 spot = fireSpot();
        rallyX = spot.x;
        rallyZ = spot.z;
        captain.face(rallyX - captain.x, rallyZ - captain.z);
        for (int i = 0; i < soldierCount; i++) {
            addSoldier(campX, campZ, null, (18 + rng.nextInt(20)) * 160f);
        }
    }

    // ----------------------------------------------------------- lieutenants

    /** Health of a lieutenant: a veteran, less armoured than the lord. */
    public static final int LIEUTENANT_HEALTH = 220;

    /** Men a band needs before it can spare a lieutenant and his detachment. */
    public static final int MIN_TO_SPLIT = 6;

    /** True for a detachment under a lieutenant rather than the lord himself. */
    public boolean lieutenant;

    /** The band this lieutenant answers to; null for a lord. */
    public Warband leader;

    /** Set when a lieutenant's detachment has been folded back in. */
    public boolean dissolved;

    /**
     * Promotes the best man to lieutenant and gives him half the band.
     *
     * Powermonger's answer to a map larger than one army can hold: a second
     * captain who can take a village while the first one holds the field.
     * The veteran with most health and years is the one chosen; he takes a
     * fair share of the men and of the food.
     *
     * @return the new detachment, or null when the band is too small
     */
    public Warband split() {
        int men = strength();
        if (men < MIN_TO_SPLIT || !captain.alive()) {
            return null;
        }
        Soldier best = null;
        for (Soldier s : soldiers) {
            if (!s.deserted && (best == null || s.health + s.ageDays / 160f > best.health + best.ageDays / 160f)) {
                best = s;
            }
        }
        soldiers.remove(best);
        Warband d = new Warband(map, faction, best.x, best.z, rng.nextLong(), 0);
        d.lieutenant = true;
        d.leader = this;
        d.captain.health = LIEUTENANT_HEALTH;
        d.captain.maxHealth = LIEUTENANT_HEALTH;
        d.captain.facing = best.facing;
        d.campfireLit = false;
        d.posture = posture;
        d.paths = paths;
        d.settlements = settlements;
        int give = (men - 1) / 2;
        for (int i = soldiers.size() - 1; i >= 0 && give > 0; i--) {
            Soldier s = soldiers.get(i);
            if (s.deserted || s.target != null) {
                continue;
            }
            soldiers.remove(i);
            d.adopt(s);
            give--;
        }
        float share = food * d.strength() / Math.max(1f, strength() + d.strength() + 1f);
        food -= share;
        d.food = share;
        renumber();
        return d;
    }

    /**
     * Folds a lieutenant's detachment back in. He returns to the ranks as the
     * best-armed man in them; his men, food and spare arms come with him.
     */
    public void absorb(Warband d) {
        if (d == this || d.dissolved) {
            return;
        }
        for (Soldier s : new ArrayList<>(d.soldiers)) {
            if (!s.deserted) {
                d.soldiers.remove(s);
                adopt(s);
            }
        }
        if (d.captain.alive()) {
            Soldier vet = new Soldier(this);
            vet.x = d.captain.x;
            vet.z = d.captain.z;
            vet.health = Math.min(MAX_HEALTH, d.captain.health);
            vet.weapon = Settlement.Weapon.SWORD;
            vet.ageDays = 30f * 160f;
            vet.facing = d.captain.facing;
            soldiers.add(vet);
        }
        food += d.food;
        boats += d.boats;
        d.boats = 0;
        for (int i = 0; i < stores.length; i++) {
            stores[i] += d.stores[i];
            d.stores[i] = 0;
        }
        d.food = 0f;
        d.dissolved = true;
        renumber();
        distributeArms();
        shedSurplus(null);
    }

    /** Moves a man from another band into this one, keeping who he is. */
    private void adopt(Soldier from) {
        Soldier s = new Soldier(this);
        s.x = from.x;
        s.z = from.z;
        s.health = from.health;
        s.maxHealth = from.maxHealth;
        s.weapon = from.weapon;
        s.loyalty = from.loyalty;
        s.ageDays = from.ageDays;
        s.facing = from.facing;
        s.act = from.act;
        s.animTime = from.animTime;
        soldiers.add(s);
    }

    private void renumber() {
        for (int i = 0; i < soldiers.size(); i++) {
            soldiers.get(i).rank = i;
        }
    }

    private Soldier addSoldier(float x, float z, Settlement.Weapon weapon, float ageDays) {
        Soldier s = new Soldier(this);
        s.rank = soldiers.size();
        double a = Math.PI * 2 * rng.nextFloat();
        float r = 3.5f + rng.nextFloat() * 2.5f;
        s.x = x + (float) Math.cos(a) * r;
        s.z = z + (float) Math.sin(a) * r;
        if (!Unit.passable(map, s.x, s.z, false)) {
            s.x = x;
            s.z = z;
        }
        s.ageDays = ageDays;
        s.weapon = weapon;
        s.facing = Unit.direction(x - s.x, z - s.z);
        soldiers.add(s);
        return s;
    }

    /**
     * A camp well clear of every village, for the player's arrival.
     *
     * Spawning next to a settlement would hand the player a first conquest
     * before he has understood he commands anything.
     */
    public static float[] findCamp(BattleMap map, Settlements settlements, Random rng,
                                   float minDistance, float nearX, float nearZ,
                                   Pathfinder paths) {
        float bestX = Float.NaN;
        float bestZ = Float.NaN;
        float bestScore = -Float.MAX_VALUE;
        // Fallback when nothing satisfies the spacing: the farthest open
        // ground from any village that is still on the main land. Never the
        // map centre blindly - that can be the middle of a lake.
        float fallX = Float.NaN, fallZ = Float.NaN, fallD = -1f;
        for (int i = 0; i < 3000; i++) {
            float px = 30f + rng.nextFloat() * (BattleMap.span() - 60f);
            float pz = 30f + rng.nextFloat() * (BattleMap.span() - 60f);
            if (!Unit.passable(map, px, pz, false)) {
                continue;
            }
            // Never on an islet: a band that cannot walk anywhere is a band
            // that cannot play.
            if (paths != null && (!paths.openAt(px, pz)
                    || paths.componentAt(px, pz) != paths.mainComponent())) {
                continue;
            }
            float nearest = Float.MAX_VALUE;
            for (Settlement s : settlements.all()) {
                float dx = s.x - px;
                float dz = s.z - pz;
                nearest = Math.min(nearest, dx * dx + dz * dz);
            }
            if (nearest > fallD) {
                fallD = nearest;
                fallX = px;
                fallZ = pz;
            }
            if (nearest < minDistance * minDistance) {
                continue;
            }
            float flat = 0f;
            for (int k = 0; k < 6; k++) {
                double a = Math.PI * 2 * k / 6;
                flat += Math.abs(map.elevationAt(px + (float) Math.cos(a) * 6f,
                        pz + (float) Math.sin(a) * 6f) - map.elevationAt(px, pz));
            }
            float score = 1f / (1f + flat);
            if (!Float.isNaN(nearX)) {
                // Prefer ground near the requested spot.
                float d = (float) Math.sqrt((px - nearX) * (px - nearX) + (pz - nearZ) * (pz - nearZ));
                score -= d / 400f;
            }
            if (score > bestScore) {
                bestScore = score;
                bestX = px;
                bestZ = pz;
            }
        }
        if (Float.isNaN(bestX)) {
            bestX = Float.isNaN(fallX) ? BattleMap.span() * 0.5f : fallX;
            bestZ = Float.isNaN(fallZ) ? BattleMap.span() * 0.5f : fallZ;
        }
        return new float[]{bestX, bestZ};
    }

    // ------------------------------------------------------------- reading

    public List<Soldier> soldiers() {
        return soldiers;
    }

    public Order order() {
        return order;
    }

    public Warband enemy() {
        return order == Order.ATTACK_BAND ? enemy : null;
    }

    public Settlement targetVillage() {
        return order == Order.ATTACK_VILLAGE ? village : null;
    }

    public float x() {
        return captain.x;
    }

    public float z() {
        return captain.z;
    }

    public boolean alive() {
        return captain.alive();
    }

    /** Men still following; deserters are counted out. */
    public int strength() {
        int n = 0;
        for (Soldier s : soldiers) {
            if (!s.deserted) {
                n++;
            }
        }
        return n;
    }

    /**
     * Fighting weight, for the rivals' judgement. Armed men count more and
     * veterans more again; wounds, a shaken band and low spirits count
     * against it, and so do bows under rain. A lord who weighs it this way
     * picks his moment - falls on a band that has just been mauled, and
     * does not lead his archers out into a downpour.
     */
    public float might() {
        float m = captain.alive() ? 3f : 0f;
        float bow = wetBowstrings ? 1.15f : 1.6f;
        for (Soldier s : soldiers) {
            if (s.deserted || !s.alive()) {
                continue;
            }
            float man = s.weapon == null ? 1f : (s.weapon == Settlement.Weapon.BOW ? bow : 1.6f);
            man *= 1f + 0.15f * s.veterancy();
            // A man at a third of his health is not a whole man.
            man *= 0.5f + 0.5f * Math.min(1f, s.health / (float) Math.max(1, s.maxHealth));
            m += man;
        }
        return m * (0.75f + 0.25f * morale()) * (1f - 0.3f * Math.min(1f, shaken));
    }

    /** Rain on the field: bows draw badly. Set by the battle each frame. */
    private transient boolean wetBowstrings;

    public void setRain(boolean rain) {
        wetBowstrings = rain;
    }

    public int storedArms() {
        int total = 0;
        for (int n : stores) {
            total += n;
        }
        return total;
    }

    public boolean isMarching() {
        return marching;
    }

    // --------------------------------------------------------------- orders

    /**
     * Breaks off a fight and rides for a point: the captain stops trading
     * blows and goes, and his men follow as they get clear.
     */
    public void retreatTo(float tx, float tz) {
        orderMove(tx, tz);
        retreating = true;
        captain.target = null;
    }

    /** True while the band is pulling out of a fight. */
    public boolean retreating;

    /**
     * Holding its ground: the men keep close round the captain and strike
     * only what comes to them, instead of running out after every enemy.
     */
    public boolean holding;

    /** Recent losses weighing on the men; fades over a couple of days. */
    public float shaken;
    /** The player has been told this band is breaking; reset as it steadies. */
    public boolean routTold;

    // ------------------------------------------------------------ scouting

    /** Villages a rider of this band has seen with his own eyes, by id. */
    private java.util.HashSet<Integer> scouted;
    private Settlement scoutTarget;
    private Soldier scout;
    private float scoutDays;

    public boolean isScouted(Settlement s) {
        return scouted != null && scouted.contains(s.id);
    }

    /** Where the band's scout is riding, or null. */
    public Settlement scoutTarget() {
        return scoutTarget;
    }

    /** True for the man riding ahead: he looks, he does not fight. */
    public boolean isScout(Unit u) {
        return u != null && u == scout;
    }

    /** Sends one man ahead to look at a village; the rest stay where they are. */
    public void sendScout(Settlement target) {
        Soldier best = null;
        for (Soldier s : soldiers) {
            if (s.deserted || !s.alive()) {
                continue;
            }
            // The lightest-armed man goes: an archer or a bare-handed one.
            if (best == null || s.weapon == Settlement.Weapon.BOW || (s.weapon == null && best.weapon != Settlement.Weapon.BOW)) {
                best = s;
            }
        }
        if (best == null) {
            markScouted(target);
            return;
        }
        scout = best;
        scoutTarget = target;
        scoutDays = 0f;
        best.target = null;
    }

    private void markScouted(Settlement s) {
        if (scouted == null) {
            scouted = new java.util.HashSet<>();
        }
        scouted.add(s.id);
    }

    private void tendScout(float gameDays) {
        if (scoutTarget == null) {
            return;
        }
        scoutDays += gameDays;
        boolean lost = scout == null || !scout.alive() || scout.deserted || !soldiers.contains(scout);
        if (lost || scoutDays > 6f
                || scout.distanceTo(scoutTarget.x, scoutTarget.z) < scoutTarget.radius + 6f) {
            markScouted(scoutTarget);
            scoutTarget = null;
            scout = null;
        }
    }

    public BattleMap map() {
        return map;
    }

    /** Halts where it stands and holds: no camp, no chasing. */
    public void orderHold() {
        orderMove(captain.x, captain.z);
        holding = true;
    }

    /** Average spirit of the men still following, 0..1. */
    public float morale() {
        int n = 0;
        float sum = 0f;
        for (Soldier s : soldiers) {
            if (!s.deserted && s.alive()) {
                sum += s.morale;
                n++;
            }
        }
        return n == 0 ? 1f : sum / n;
    }

    /**
     * A forced march: forty per cent faster, at a price. The men eat half as
     * much again while it lasts, their spirits sag with every hour of it,
     * and stragglers drop out of the column's stride in the wounded. It is
     * for reaching a threatened village before the enemy does, not for
     * every journey.
     */
    public boolean forced;
    public static final float FORCED_PACE = 1.4f;

    public void orderForcedMove(float tx, float tz) {
        orderMove(tx, tz);
        forced = true;
    }

    /**
     * Something on the ground the captain was sent to pick up, or null.
     * Arms and stores are taken only on purpose: a band marching over a
     * battlefield leaves what lies there unless told to gather it.
     */
    public Remnants.Loot fetch;

    /** Sends the captain to pick up something lying on the ground. */
    public void orderFetch(Remnants.Loot l) {
        orderMove(l.x, l.z);
        fetch = l;
    }

    /** True while the band is on its way to pick up the given thing. */
    public boolean fetching(Remnants.Loot l) {
        return fetch == l && order == Order.MOVE
                && Math.abs(orderX - l.x) < 0.5f && Math.abs(orderZ - l.z) < 0.5f;
    }

    /** True while the band's move order still points at the given spot. */
    public boolean headingFor(float x, float z) {
        return order == Order.MOVE && Math.abs(orderX - x) < 0.5f && Math.abs(orderZ - z) < 0.5f;
    }

    public void orderMove(float tx, float tz) {
        fetch = null;
        forced = false;
        retreating = false;
        holding = false;
        forgetRoute();
        order = Order.MOVE;
        orderX = tx;
        orderZ = tz;
        quarry = null;
        enemy = null;
        village = null;
        campfireLit = false;
    }

    /**
     * Halts and makes camp: a fire, the men round it, rest. A camped band
     * heals faster and eats less, which is what makes stopping a decision
     * rather than an absence of orders.
     */
    public void pitchCamp() {
        orderCamp();
        V2 spot = fireSpot();
        rallyX = spot.x;
        rallyZ = spot.z;
        campfireLit = true;
    }

    private V2 fireSpot() {
        // The fire goes a couple of strides in front of him, on dry ground.
        float fx = captain.x, fz = captain.z;
        for (int k = 0; k < 8; k++) {
            double a = Math.PI * 2 * k / 8;
            float tx = captain.x + (float) Math.cos(a) * 2.4f;
            float tz = captain.z + (float) Math.sin(a) * 2.4f;
            if (Unit.passable(map, tx, tz, false)) {
                fx = tx;
                fz = tz;
                break;
            }
        }
        return new V2(fx, fz);
    }

    private static final class V2 implements java.io.Serializable {
        private static final long serialVersionUID = 1L;

        final float x, z;

        V2(float x, float z) {
            this.x = x;
            this.z = z;
        }
    }

    /** Small stable number for staggering this band's animations. */
    public int rank() {
        return System.identityHashCode(this) & 7;
    }

    /** True once a move order has brought the captain to its point. */
    public boolean arrived() {
        return order == Order.MOVE && captain.distanceTo(orderX, orderZ) < 3.5f;
    }

    /** Average health of the men still following, 0..1. */
    public float condition() {
        int n = 0;
        float sum = captain.health / (float) captain.maxHealth;
        for (Soldier s : soldiers) {
            if (!s.deserted && s.alive()) {
                sum += s.health / (float) s.maxHealth;
                n++;
            }
        }
        return sum / (n + 1);
    }

    public boolean isCamped() {
        return order == Order.CAMP && campfireLit;
    }

    public void orderCamp() {
        retreating = false;
        holding = false;
        forgetRoute();
        order = Order.CAMP;
        orderX = captain.x;
        orderZ = captain.z;
        quarry = null;
        enemy = null;
        village = null;
    }

    /**
     * Sets the band on an animal. A captain hunts and fights; he does not fell
     * trees or fish, which is the whole reason he needs villages.
     */
    /** The animal this band is hunting, or null. */
    public Fauna.Sheep quarry() {
        return order == Order.HUNT ? quarry : null;
    }

    public void orderHunt(Fauna.Sheep sheep) {
        retreating = false;
        holding = false;
        forgetRoute();
        order = Order.HUNT;
        quarry = sheep;
        enemy = null;
        village = null;
        campfireLit = false;
    }

    /** Rides to the relief of something at a forced march, then fights. */
    public void orderForcedAttack(Warband other) {
        orderAttack(other);
        forced = other != null && other != this;
    }

    public void orderAttack(Warband other) {
        forced = false;
        retreating = false;
        holding = false;
        if (other == null || other == this) {
            return;
        }
        forgetRoute();
        order = Order.ATTACK_BAND;
        enemy = other;
        village = null;
        quarry = null;
        campfireLit = false;
    }

    public void orderAttack(Settlement target) {
        retreating = false;
        holding = false;
        forgetRoute();
        order = Order.ATTACK_VILLAGE;
        village = target;
        enemy = null;
        quarry = null;
        campfireLit = false;
        orderX = target.x;
        orderZ = target.z;
    }

    // ------------------------------------------------------------ dealings

    /** The nearest village within reach of the captain, or null. */
    public Settlement villageInReach(Settlements settlements) {
        Settlement best = null;
        float bestD = REACH;
        for (Settlement s : settlements.all()) {
            float d = captain.distanceTo(s.x, s.z) - s.radius;
            if (d < bestD) {
                bestD = d;
                best = s;
            }
        }
        return best;
    }

    /**
     * Takes able men from one of the band's own villages as soldiers.
     *
     * They bring their kit, and the village's store fills the empty hands.
     * Every man taken is one less worker and the village feels it.
     *
     * @return men recruited
     */
    /**
     * The lord's best men, for the campaign to carry into the next region:
     * most kills first, armed before unarmed.
     */
    public static java.util.List<int[]> veterans(java.util.List<Warband> bands, Faction side, int most) {
        java.util.List<Soldier> men = new ArrayList<>();
        for (Warband b : bands) {
            if (b.faction != side || b.dissolved) {
                continue;
            }
            for (Soldier s : b.soldiers) {
                if (s.alive() && !s.deserted) {
                    men.add(s);
                }
            }
        }
        men.sort((a, b) -> a.kills != b.kills ? Integer.compare(b.kills, a.kills)
                : Boolean.compare(b.weapon != null, a.weapon != null));
        java.util.List<int[]> out = new ArrayList<>();
        for (int i = 0; i < men.size() && i < most; i++) {
            Soldier s = men.get(i);
            out.add(new int[]{s.kills, s.weapon == null ? -1 : s.weapon.ordinal()});
        }
        return out;
    }

    /**
     * A new region's band takes in the men who came with the lord: they
     * stand in place of raw recruits with their kills and their arms, and a
     * lord with a name draws a few more to his banner besides.
     *
     * @return how many veterans joined
     */
    public int welcome(java.util.List<int[]> veterans, int renown) {
        int i = 0;
        for (int[] v : veterans) {
            Soldier s = i < soldiers.size() ? soldiers.get(i)
                    : addSoldier(captain.x, captain.z, null, (20 + rng.nextInt(15)) * 160f);
            s.kills = v[0];
            s.weapon = v[1] < 0 ? null : Settlement.Weapon.values()[v[1]];
            i++;
        }
        for (int k = 0; k < renown; k++) {
            addSoldier(captain.x, captain.z, null, (18 + rng.nextInt(20)) * 160f);
        }
        renumber();
        return veterans.size();
    }

    public int recruit(Settlement s, int wanted) {
        if (s == null || s.owner != faction) {
            return 0;
        }
        int taken = 0;
        // Leave enough people to keep the place alive. A farming village
        // has more hands than its fields strictly need, and spares more.
        int keep = Math.max(2, s.population() / (s.craft == Settlement.Craft.FARMING ? 4 : 3));
        for (int i = s.villagers.size() - 1; i >= 0 && taken < wanted; i--) {
            if (s.population() <= keep) {
                break;
            }
            Settlement.Villager v = s.villagers.get(i);
            if (v.female || v.militia || !v.alive()) {
                continue;
            }
            s.villagers.remove(i);
            if (v.prey != null) {
                v.prey.claimed = false;
                v.prey.hunted = false;
            }
            Settlement.Weapon w = v.weapon;
            if (w == null) {
                w = takeBest(s.weapons);
            }
            if (w == null) {
                w = tradeWeapon(s, v);
            }
            Soldier sol = addSoldier(v.x, v.z, w, v.ageDays);
            if (s.wool >= 1f) {
                // He goes to war in a cloak from the village's own wool.
                s.wool -= 1f;
                sol.cloak = true;
            }
            sol.x = v.x;
            sol.z = v.z;
            sol.health = Math.max(40, v.health);
            taken++;
        }
        if (taken > 0 && s.gratitudeDays <= 0f) {
            // A grateful village gives its sons freely for a while.
            s.loyalty = Math.max(0f, s.loyalty - 0.04f * taken);
        }
        return taken;
    }

    /**
     * What a man from a village known for its craft brings with him when the
     * store has nothing to hand out: its hunters their bows, its fishermen
     * their fish spears; the woodcutters' village cuts spears from its pile,
     * the miners' village forges swords from its own iron.
     */
    private static Settlement.Weapon tradeWeapon(Settlement s, Settlement.Villager v) {
        if (s.craft == null) {
            return null;
        }
        switch (s.craft) {
            case HUNTING:
                return v.job == Settlement.Job.HUNTER ? Settlement.Weapon.BOW : null;
            case FISHING:
                return v.job == Settlement.Job.FISHER ? Settlement.Weapon.SPEAR : null;
            case TIMBER:
                if (s.wood >= 2f) {
                    s.wood -= 2f;
                    return Settlement.Weapon.SPEAR;
                }
                return null;
            case MINING:
                if (s.iron >= 2f && s.wood >= 1f) {
                    s.iron -= 2f;
                    s.wood -= 1f;
                    return Settlement.Weapon.SWORD;
                }
                return null;
            case FARMING:
            default:
                return null;
        }
    }

    /**
     * Food from a village store into the captain's pack. A village's own
     * need is respected: the band takes the surplus, not the seed corn.
     */
    public float takeFood(Settlement s) {
        if (s == null || s.owner != faction) {
            return 0f;
        }
        float reserve = s.population() * 1.2f;
        float amount = Math.max(0f, Math.min(60f, s.food - reserve));
        if (amount <= 0f) {
            return 0f;
        }
        s.food -= amount;
        food += amount;
        s.loyalty = Math.max(0f, s.loyalty - amount * 0.002f);
        return amount;
    }

    /** All arms in a village's store, handed out where hands are empty. */
    // ---------------------------------------------------------------- boats

    /** Men one boat carries, captain included. */
    public static final int BOAT_CREW = 5;

    /** Hulls the band carries; with enough of them it crosses water. */
    public int boats;

    /**
     * True when there is a seat for every man: the band then goes by the
     * straightest way, over lakes and straits, and islands come into reach.
     */
    public boolean canSail() {
        return boats > 0 && boats * BOAT_CREW >= strength() + 1;
    }

    /** Boats a band of this size needs. */
    public int boatsNeeded() {
        return (strength() + 1 + BOAT_CREW - 1) / BOAT_CREW;
    }

    /** Takes the spare hulls from one of the band's own villages. */
    public int takeBoats(Settlement s) {
        if (s == null || s.owner != faction || s.boats <= 0) {
            return 0;
        }
        int n = Math.min(s.boats, Math.max(0, boatsNeeded() - boats));
        s.boats -= n;
        s.boatOrders = Math.max(0, s.boatOrders - n);
        boats += n;
        return n;
    }

    public static final int BOAT_PRICE = 14;

    /** Buys a hull, or has one built from the village's timber. */
    public boolean buyBoat(Settlement s) {
        if (!canTrade(s) || food < BOAT_PRICE) {
            return false;
        }
        if (s.boats > 0) {
            s.boats--;
        } else if (s.wood >= Settlement.HULL_WOOD && s.hasShore()) {
            s.wood -= Settlement.HULL_WOOD;
        } else {
            return false;
        }
        food -= BOAT_PRICE;
        s.food += BOAT_PRICE;
        boats++;
        return true;
    }

    /**
     * Spare arms the packs hold beyond what the men carry: enough to arm
     * the next few recruits, not an armoury. An army is men with weapons in
     * their hands, not mules under a hundred and eighty swords.
     */
    public int spareLimit() {
        return 2 + strength() / 3;
    }

    /** Whether picking this up is worth stopping for. */
    public boolean wants(Remnants.Loot l) {
        if (l.weapon() == null) {
            return l.kind == Remnants.Loot.Kind.FOOD;
        }
        return unarmed() > 0 || storedArms() < spareLimit();
    }

    /** Picked up from the ground: arms go to the men, food to the packs. */
    public void take(Remnants.Loot l) {
        Settlement.Weapon w = l.weapon();
        if (w != null) {
            stores[w.ordinal()]++;
            distributeArms();
            shedSurplus(null);
        } else if (l.kind == Remnants.Loot.Kind.FOOD) {
            food += l.amount;
        }
    }

    /**
     * Arms from one of his own villages: bare hands are filled first, then
     * the packs up to their spare allowance. Whatever he carried beyond that
     * is left in the store, where the village's militia can use it.
     *
     * @return weapons taken, net of any left behind
     */
    public int takeArms(Settlement s) {
        if (s == null || s.owner != faction) {
            return 0;
        }
        int before = storedArms() + armedMen();
        // The men first: an unarmed man is worth more than a spare blade.
        for (Soldier sol : soldiers) {
            if (sol.deserted || sol.weapon != null) {
                continue;
            }
            Settlement.Weapon w = takeBest(s.weapons);
            if (w == null) {
                break;
            }
            sol.weapon = w;
        }
        distributeArms();
        lastCloaks = issueCloaks(s);
        while (storedArms() < spareLimit()) {
            Settlement.Weapon w = takeBest(s.weapons);
            if (w == null) {
                break;
            }
            stores[w.ordinal()]++;
        }
        shedSurplus(s);
        return Math.max(0, storedArms() + armedMen() - before);
    }

    /** Cloaks handed out at the last visit to a village store. */
    public transient int lastCloaks;

    /** Cloaks from the village's wool for every man still without one. */
    private int issueCloaks(Settlement s) {
        int n = 0;
        for (Soldier sol : soldiers) {
            if (sol.deserted || sol.cloak) {
                continue;
            }
            if (s.wool < 1f) {
                break;
            }
            s.wool -= 1f;
            sol.cloak = true;
            n++;
        }
        return n;
    }

    /** Food for one wool cloak bought at a village not his own. */
    public static final int CLOAK_PRICE = 3;
    /** Food a village takes to get on with its bridge, causeway or mill. */
    public static final int WORKS_PRICE = 10;

    /**
     * Buys cloaks for the men still without one, as many as the village has
     * wool for and the packs have food to pay. A village of his own hands
     * them out for nothing at the arms store instead.
     *
     * @return cloaks bought
     */
    public int buyCloaks(Settlement s) {
        if (!canTrade(s)) {
            return 0;
        }
        int n = 0;
        for (Soldier sol : soldiers) {
            if (sol.deserted || sol.cloak || !sol.alive()) {
                continue;
            }
            if (s.wool < 1f || food < CLOAK_PRICE) {
                break;
            }
            s.wool -= 1f;
            food -= CLOAK_PRICE;
            s.food += CLOAK_PRICE;
            sol.cloak = true;
            n++;
        }
        return n;
    }

    /** Men in the ranks with a cloak against the winter. */
    public int cloaked() {
        int n = 0;
        for (Soldier sol : soldiers) {
            if (!sol.deserted && sol.alive() && sol.cloak) {
                n++;
            }
        }
        return n;
    }

    /**
     * Drops whatever the packs hold over the allowance - into a village's
     * store when there is one at hand, otherwise on the road. Worst first,
     * so the good blades are the ones kept.
     */
    private void shedSurplus(Settlement into) {
        Settlement.Weapon[] worstFirst = {Settlement.Weapon.BOW, Settlement.Weapon.SPEAR,
            Settlement.Weapon.SWORD};
        int over = storedArms() - spareLimit();
        for (Settlement.Weapon w : worstFirst) {
            while (over > 0 && stores[w.ordinal()] > 0) {
                stores[w.ordinal()]--;
                if (into != null) {
                    into.weapons[w.ordinal()]++;
                }
                over--;
            }
        }
    }

    /** Men in the ranks with a weapon in hand. */
    private int armedMen() {
        int n = 0;
        for (Soldier sol : soldiers) {
            if (!sol.deserted && sol.alive() && sol.weapon != null) {
                n++;
            }
        }
        return n;
    }

    // ---------------------------------------------------------------- trade

    public static final int ARMS_PRICE = 8;
    public static final int ARMS_RESALE = 5;
    public static final int GIFT = 15;

    /** Villages trade with their own lord and with anyone they are not at war with. */
    public boolean canTrade(Settlement s) {
        return s != null && (s.owner == faction || s.owner == Faction.NEUTRAL
                || (peace != null && peace.test(faction, s.owner)))
                && s.population() > 0 && captain.distanceTo(s.x, s.z) - s.radius < REACH;
    }

    /** Whether two sides are at peace; villages of a truce partner will trade. */
    private transient java.util.function.BiPredicate<Faction, Faction> peace;

    public void setPeace(java.util.function.BiPredicate<Faction, Faction> peace) {
        this.peace = peace;
    }

    /** Men in the ranks with nothing but their fists. */
    public int unarmed() {
        int n = 0;
        for (Soldier s : soldiers) {
            if (!s.deserted && s.alive() && s.weapon == null) {
                n++;
            }
        }
        return n;
    }

    /**
     * Buys the best weapon the village has for food. A village with timber
     * but an empty armoury makes one to order.
     */
    /** Pays a village to make {@link Settlement#ORDER} weapons of the kind it is best at; false when it cannot be. */
    public boolean orderArms(Settlement s) {
        Settlement.Weapon w = s.speciality();
        int price = Settlement.orderPrice(w);
        if (!canTrade(s) || food < price || s.orderLeft > 0 || s.orderReady > 0) {
            return false;
        }
        food -= price;
        s.food += price;
        s.ordered = w;
        s.orderLeft = Settlement.ORDER;
        s.orderedBy = faction;
        return true;
    }

    /** Takes over what has been made to this side's order; returns how many weapons. */
    int collectOrder(Settlement s) {
        if (s.orderReady <= 0 || s.orderedBy != faction || !canTrade(s)) {
            return 0;
        }
        int n = s.orderReady;
        s.orderReady = 0;
        receiveArms(s.ordered, n);
        distributeArms();
        return n;
    }

    public boolean buyArms(Settlement s) {
        if (!canTrade(s) || food < ARMS_PRICE) {
            return false;
        }
        Settlement.Weapon w = takeBest(s.weapons);
        if (w == null) {
            if (s.wood < 3f) {
                return false;
            }
            s.wood -= 3f;
            w = Settlement.Weapon.SPEAR;
        }
        food -= ARMS_PRICE;
        s.food += ARMS_PRICE;
        stores[w.ordinal()]++;
        distributeArms();
        return true;
    }

    /** Weapons come into the pack from elsewhere - a merchant's - and go to bare hands. */
    public void receiveArms(Settlement.Weapon w, int n) {
        stores[w.ordinal()] += n;
        distributeArms();
    }

    /** Sells a spare weapon from the pack for food. */
    public boolean sellArms(Settlement s) {
        if (!canTrade(s) || s.food < ARMS_RESALE + s.population()) {
            return false;
        }
        for (Settlement.Weapon w : Settlement.Weapon.values()) {
            if (stores[w.ordinal()] > 0) {
                stores[w.ordinal()]--;
                s.weapons[w.ordinal()]++;
                s.food -= ARMS_RESALE;
                food += ARMS_RESALE;
                return true;
            }
        }
        return false;
    }

    /**
     * Food as a gift. To his own village it buys loyalty; to an unaligned one
     * it buys goodwill, and enough goodwill brings the village over without a
     * blow struck.
     *
     * @return true when the gift made the village join
     */
    public boolean gift(Settlement s) {
        if (!canTrade(s) || food < GIFT) {
            return false;
        }
        food -= GIFT;
        s.food += GIFT;
        if (s.owner == faction) {
            s.loyalty = Math.min(1f, s.loyalty + 0.10f);
            return false;
        }
        s.persuasion += 0.22f / (1f + s.population() * 0.04f);
        if (s.persuasion >= 1f) {
            s.surrender(faction, 0.75f);
            return true;
        }
        return false;
    }

    private static Settlement.Weapon takeBest(int[] store) {
        Settlement.Weapon[] order = {Settlement.Weapon.SWORD, Settlement.Weapon.SPEAR,
            Settlement.Weapon.BOW};
        for (Settlement.Weapon w : order) {
            if (store[w.ordinal()] > 0) {
                store[w.ordinal()]--;
                return w;
            }
        }
        return null;
    }

    /**
     * Hands out what he is carrying, best weapon first.
     *
     * Surplus stays with him rather than being discarded: five bows among three
     * men means three armed men and two bows still in the pack, ready for the
     * next recruits.
     */
    public void distributeArms() {
        for (Soldier s : soldiers) {
            if (s.deserted || s.weapon != null) {
                continue;
            }
            s.weapon = takeBest(stores);
            if (s.weapon == null) {
                break;
            }
        }
    }

    // -------------------------------------------------------------- movement

    public void advance(float gameDays, Fauna fauna, float speedFactor) {
        marching = false;
        tendScout(gameDays);
        shaken = Math.max(0f, shaken - gameDays * 0.35f);
        if (shaken < 0.05f) {
            routTold = false;
        }
        if (gameDays <= 0f || !captain.alive()) {
            followTrail(gameDays);
            return;
        }
        if (forced && (order == Order.MOVE ? false
                : order != Order.ATTACK_BAND || enemy == null
                || captain.distanceTo(enemy.captain) < 18f)) {
            // Arrived, turned to something else, or in sight of the enemy:
            // the march is over and the men catch their breath to fight.
            forced = false;
        }
        resolveOrderTarget(fauna);

        float stopAt;
        switch (order) {
            case ATTACK_VILLAGE:
                // The captain directs from the edge; his men do the fighting.
                // He rides into the village with his men; only a peaceful
                // persuader waits at the edge.
                stopAt = village == null ? 1.2f : raid ? 4f
                        : (village.population() == 0 ? 1.5f
                        : (posture == Posture.PASSIVE ? village.radius + 14f : village.radius * 0.6f));
                break;
            case ATTACK_BAND:
                stopAt = 12f;
                break;
            case HUNT:
                stopAt = 0f;
                break;
            default:
                stopAt = 1.2f;
                break;
        }

        if (retreating) {
            captain.target = null;
            if (captain.distanceTo(orderX, orderZ) < 4f) {
                retreating = false;
            }
        }
        if (captain.target != null) {
            // Fighting: the battle moves him, not his orders.
            marching = false;
        } else if (order != Order.CAMP) {
            float before = captain.distanceTo(orderX, orderZ);
            if (order == Order.HUNT && quarry != null && (before < 1.7f || (huntBlow >= 0f && before < 2.6f))) {
                // Within reach: he strikes. The animal falls when the blade
                // comes down, not when he arrives - the same swing he uses on
                // a man, so a hunt reads as a hunt.
                marching = false;
                captain.face(quarry.x - captain.x, quarry.z - captain.z);
                if (huntBlow < 0f) {
                    huntBlow = 0f;
                    captain.setAct(Unit.Act.ATTACK);
                    captain.animTime = 0f;
                } else {
                    captain.tick(gameDays);
                }
                huntBlow += gameDays;
                if (huntBlow >= HUNT_BLOW_LANDS) {
                    boolean deer = quarry.deer, wolf = quarry.wolf;
                    fauna.slaughter(quarry);
                    struck = true;
                    // A carcass feeds a band for days; this is the only food a
                    // captain can gather himself. A wolf is lean eating, but it
                    // is one fewer at the flocks.
                    food += deer ? 16f : (wolf ? 4f : 9f);
                    quarry = null;
                    huntBlow = -1f;
                    followThrough = 0.04f;
                    order = Order.MOVE;
                    orderX = captain.x;
                    orderZ = captain.z;
                }
            } else if (before > stopAt) {
                huntBlow = -1f;
                float[] w = waypoint(gameDays);
                float moved = 0f;
                if (w != null) {
                    boolean last = routeIndex >= route.size() - 1;
                    // A wounded captain spurs his horse: retreat has to be
                    // possible, or every lost skirmish ends the campaign.
                    float spur = fleeingHurt() ? 1.5f : 1f;
                    if (forced) {
                        spur = Math.max(spur, FORCED_PACE);
                    }
                    moved = captain.walkToward(map, w[0], w[1], MARCH_SPEED * speedFactor * spur,
                            gameDays, last ? stopAt : 0f, canSail());
                }
                if (moved > 0f) {
                    marching = true;
                    captain.setAct(Unit.Act.WALK);
                    pushTrail();
                } else if (w == null || routeIndex >= route.size() - 1) {
                    if (order == Order.MOVE) {
                        // As close as the land allows: stop rather than walk
                        // on the spot.
                        orderCamp();
                    }
                } else {
                    replan();
                }
            }
        }
        if (huntBlow >= 0f && (order != Order.HUNT || quarry == null)) {
            huntBlow = -1f;
        }
        captain.hunting = huntBlow >= 0f || followThrough > 0f;
        if (followThrough > 0f) {
            // The swing finishes after the animal has dropped.
            followThrough -= gameDays;
            captain.tick(gameDays);
            if (followThrough <= 0f && captain.target == null && captain.act == Unit.Act.ATTACK) {
                captain.setAct(Unit.Act.IDLE);
            }
        }
        if (!marching && captain.target == null && captain.act != Unit.Act.ATTACK) {
            if (isCamped()) {
                // The captain sits at the fire with his men.
                captain.face(rallyX - captain.x, rallyZ - captain.z);
                captain.setAct(Unit.Act.SIT);
            } else {
                captain.setAct(Unit.Act.IDLE);
            }
            captain.tick(gameDays);
        }
        if (forced && marching) {
            strain(gameDays);
        }
        if (guarded != null && !holding && order == Order.MOVE && captain.distanceTo(orderX, orderZ) < 2f) {
            // At the bank: the line forms.
            holding = true;
        }
        if (barring() && !marching && captain.target == null && captain.act == Unit.Act.IDLE) {
            captain.face(guarded[0] - captain.x, guarded[1] - captain.z);
        }
        followTrail(gameDays * speedFactor);
    }

    /**
     * A man's place in the line that bars a crossing: blades and spears
     * shoulder to shoulder in front of the captain, bows behind him.
     *
     * @return false when the ground there will not do
     */
    private boolean linePlace(Soldier s, float[] out) {
        boolean bow = s.weapon == Settlement.Weapon.BOW;
        int place = 0;
        for (Soldier o : soldiers) {
            if (o == s) {
                break;
            }
            if (!o.deserted && o.alive() && o != scout && (o.weapon == Settlement.Weapon.BOW) == bow) {
                place++;
            }
        }
        float fx = guarded[0] - captain.x, fz = guarded[1] - captain.z;
        float len = Math.max(1e-3f, (float) Math.hypot(fx, fz));
        fx /= len;
        fz /= len;
        int file = place % LINE_FILES, row = place / LINE_FILES;
        // From the middle outward: 0, 1, -1, 2, -2 ...
        float side = ((file + 1) / 2) * (file % 2 == 0 ? -1f : 1f) * LINE_SPACING
                + (row % 2) * LINE_SPACING * 0.5f;
        float ahead = bow ? -1.8f - row * 1.4f : 2.2f - row * 1.3f;
        out[0] = captain.x + fx * ahead - fz * side;
        out[1] = captain.z + fz * ahead + fx * side;
        return Unit.passable(map, out[0], out[1], false);
    }

    private static final int LINE_FILES = 7;
    private static final float LINE_SPACING = 1.25f;

    /** What a forced march takes out of the men while it goes on. */
    private void strain(float gameDays) {
        // Half as much food again as a day's ration, eaten on the move.
        food = Math.max(0f, food - (1 + strength()) * FOOD_PER_MAN_PER_DAY * 0.5f * gameDays);
        for (Soldier s : soldiers) {
            if (s.deserted || !s.alive()) {
                continue;
            }
            // Spirits sag hour by hour; a night's rest gives them back.
            s.morale = Math.max(0.35f, s.morale - 0.45f * gameDays);
        }
    }

    private void resolveOrderTarget(Fauna fauna) {
        switch (order) {
            case HUNT:
                if (quarry == null || !fauna.sheep().contains(quarry)) {
                    quarry = null;
                    orderCamp();
                } else {
                    quarry.hunted = captain.distanceTo(quarry.x, quarry.z) < 14f;
                    orderX = quarry.x;
                    orderZ = quarry.z;
                }
                break;
            case ATTACK_BAND:
                if (enemy == null || (!enemy.captain.alive() && enemy.strength() == 0)) {
                    orderCamp();
                } else if (enemy.captain.alive()) {
                    orderX = enemy.captain.x;
                    orderZ = enemy.captain.z;
                } else {
                    for (Soldier s : enemy.soldiers) {
                        if (!s.deserted) {
                            orderX = s.x;
                            orderZ = s.z;
                            break;
                        }
                    }
                }
                break;
            case ATTACK_VILLAGE:
                // An empty village is still worth taking: walk in and it is
                // yours, and settlers will follow.
                if (village == null || village.owner == faction) {
                    orderCamp();
                }
                break;
            default:
                break;
        }
    }

    /** Records where the captain has been, at a fixed spacing. */
    private void pushTrail() {
        float[] last = trail.peekFirst();
        if (last != null) {
            float dx = last[0] - captain.x;
            float dz = last[1] - captain.z;
            if (dx * dx + dz * dz < TRAIL_STEP * TRAIL_STEP) {
                return;
            }
        }
        trail.addFirst(new float[]{captain.x, captain.z});
        while (trail.size() > TRAIL) {
            trail.removeLast();
        }
    }

    /** Game days the captain has stood still; at rest the men ring him. */
    private float restDays;

    private final List<Soldier> settled = new ArrayList<>();
    private Settlements settlements;

    /** Lets deserters find somewhere to go. */
    public void setSettlements(Settlements settlements) {
        this.settlements = settlements;
    }

    private Settlement refugeFor(Soldier s) {
        if (settlements == null) {
            return null;
        }
        Settlement best = null;
        float bestD = Float.MAX_VALUE;
        for (Settlement v : settlements.all()) {
            // Only where there is a roof for him: a village does not swell
            // past its houses because an army fell apart next to it.
            if (!v.reachable || !v.hasRoom() || v.alarm > 0f) {
                continue;
            }
            float d = s.distanceTo(v.x, v.z);
            if (d < bestD) {
                bestD = d;
                best = v;
            }
        }
        return best;
    }

    /** Scratch for the column's trail lookups. */
    private transient float[] spot;

    /**
     * The point {@code distance} behind the captain measured along the trail
     * he has walked, interpolated between markers.
     *
     * @return false when the trail is shorter than that
     */
    private boolean trailPoint(float[][] path, float distance, float[] out) {
        float px = captain.x, pz = captain.z;
        float left = distance;
        for (float[] p : path) {
            float dx = p[0] - px, dz = p[1] - pz;
            float seg = (float) Math.sqrt(dx * dx + dz * dz);
            if (seg >= left && seg > 1e-4f) {
                float t = left / seg;
                out[0] = px + dx * t;
                out[1] = pz + dz * t;
                return true;
            }
            left -= seg;
            px = p[0];
            pz = p[1];
        }
        return false;
    }

    private void followTrail(float gameDays) {
        if (gameDays <= 0f) {
            return;
        }
        settleDeserters();
        if (spot == null) {
            spot = new float[2];
        }
        restDays = marching ? 0f : restDays + gameDays;
        boolean ring = restDays > 0.15f;
        float[][] path = trail.toArray(new float[0][]);
        int following = 0;
        for (Soldier s : soldiers) {
            if (s.target != null) {
                continue;
            }
            float tx, tz;
            if (s == scout && scoutTarget != null) {
                // The scout rides out alone, round the water like anyone.
                float moved = s.walkRouted(map, paths, scoutTarget.x, scoutTarget.z, MARCH_SPEED * 1.4f,
                        gameDays, scoutTarget.radius + 4f, false);
                s.setAct(moved > 0f ? Unit.Act.WALK : Unit.Act.IDLE);
                if (moved <= 0f) {
                    s.tick(gameDays);
                }
                continue;
            }
            if (s.deserted) {
                // A deserter does not loiter: he walks to the nearest village
                // that will have him and settles there.
                if (s.refuge == null || !s.refuge.hasRoom()) {
                    s.refuge = refugeFor(s);
                }
                if (s.refuge == null) {
                    // Nowhere will have him: he walks out of the region.
                    float[] edge = nearestEdge(s.x, s.z);
                    tx = edge[0];
                    tz = edge[1];
                    if (s.distanceTo(tx, tz) < 3f) {
                        gone.add(s);
                        continue;
                    }
                } else {
                    tx = s.refuge.x;
                    tz = s.refuge.z;
                    if (s.distanceTo(tx, tz) < s.refuge.radius) {
                        settled.add(s);
                        continue;
                    }
                }
            } else {
                following++;
                // A column, not a file: men march two or three abreast in
                // ranks behind the captain, closing to single file only
                // where the ground beside the track is water.
                int abreast = strength() >= 9 ? 3 : (strength() >= 4 ? 2 : 1);
                int rankNo = (following - 1) / abreast + 1;
                int lane = (following - 1) % abreast;
                int back = (int) ((rankNo * RANK_SPACING) / TRAIL_STEP);
                boolean onTrail = !ring && path.length > 0 && back < path.length && captain.alive()
                        && trailPoint(path, rankNo * RANK_SPACING, spot);
                if (barring() && !marching && linePlace(s, spot)) {
                    tx = spot[0];
                    tz = spot[1];
                } else if (!onTrail) {
                    // Halted, or no trail yet: a loose ring around the
                    // captain, which puts his men between him and whoever
                    // comes at him.
                    boolean fire = isCamped();
                    float cx = fire ? rallyX : captain.x, cz = fire ? rallyZ : captain.z;
                    // Round a fire the men sit in one even circle; round a
                    // halted captain they stand in a looser guard.
                    int n = Math.max(1, strength());
                    // Round the fire the captain has his own place in the
                    // circle; his men fill the rest of it.
                    double seat = Math.atan2(captain.z - rallyZ, captain.x - rallyX);
                    double a = fire ? seat + Math.PI * 2 * following / (n + 1) : s.rank * 2.399;
                    float r = fire ? 3.2f + n * 0.17f : 3.2f + (s.rank % 3) * 1.6f;
                    tx = cx + (float) Math.cos(a) * r;
                    tz = cz + (float) Math.sin(a) * r;
                } else {
                    // A point that slides smoothly along the trail as the
                    // captain moves, not the nearest trail marker: a target
                    // that jumped from marker to marker made every man take
                    // a step, stop, and take another.
                    tx = spot[0];
                    tz = spot[1];
                    back = Math.min(back, path.length - 1);
                    float side = (lane - (abreast - 1) * 0.5f) * LANE_SPACING;
                    if (side != 0f) {
                        // Across the line of march at this point of the trail.
                        int a0 = Math.max(0, back - 2), a1 = Math.min(path.length - 1, back + 2);
                        float dx = path[a0][0] - path[a1][0], dz = path[a0][1] - path[a1][1];
                        float len = (float) Math.sqrt(dx * dx + dz * dz);
                        if (len > 1e-3f) {
                            float px = -dz / len, pz = dx / len;
                            for (float k : new float[]{1f, 0.5f}) {
                                float ox = tx + px * side * k, oz = tz + pz * side * k;
                                if (Unit.passable(map, ox, oz, false)) {
                                    tx = ox;
                                    tz = oz;
                                    break;
                                }
                            }
                        }
                    }
                }
            }
            // A shade faster than the captain, so a column closes up rather
            // than stringing out further with every step he takes.
            // Deserters go their own way and find it round the water; the men
            // in the column follow the captain's trail, which already does.
            // In the column a man keeps right on his point (a short stop
            // distance), so he moves every frame the captain does instead
            // of halting short of his place and starting again.
            boolean inColumn = !s.deserted && marching && !ring;
            float moved = s.deserted
                    ? s.walkRouted(map, paths, tx, tz, MARCH_SPEED * 1.15f, gameDays, 0.7f, false)
                    : s.walkToward(map, tx, tz, MARCH_SPEED * 1.15f * (forced ? FORCED_PACE : 1f), gameDays,
                            inColumn ? 0.08f : 0.7f, canSail());
            if (moved > 0f) {
                s.stillDays = 0f;
                s.setAct(Unit.Act.WALK);
            } else if (s.act == Unit.Act.WALK && inColumn && (s.stillDays += gameDays) < 0.04f) {
                // A moment's check in the stride is not a halt: switching to
                // standing and back restarted the walk cycle on its first
                // frame, which read as a shuffle.
            } else if (s.act != Unit.Act.ATTACK || s.target == null) {
                if (isCamped() && !s.deserted) {
                    // In camp everyone sits down facing the fire.
                    s.face(rallyX - s.x, rallyZ - s.z);
                    s.setAct(Unit.Act.SIT);
                } else {
                    s.setAct(Unit.Act.IDLE);
                    if (captain.alive() && !s.deserted) {
                        // At rest, the men face where their captain faces.
                        s.facing = captain.facing;
                    }
                }
                s.tick(gameDays);
            }
        }
    }

    // ------------------------------------------------------------ simulation

    /** Rations, mood and desertion; once per game day. */
    public void simulate(double day) {
        if (lastPassDay >= 0 && day - lastPassDay < 1.0) {
            return;
        }
        boolean first = lastPassDay < 0;
        lastPassDay = day;
        if (first) {
            return;
        }

        ageDays += 1f;
        boolean camped = isCamped();
        // Winter campaigning, as it was: men marching through snow burn food
        // and goodwill, and the wounded do not mend. A band in winter quarters
        // round its fires gets through the season as well as in any other.
        cold = !camped && com.crownandblade.core.GameClock.seasonOf(day)
                == com.crownandblade.core.GameClock.Season.WINTER;
        float needed = (1 + strength()) * FOOD_PER_MAN_PER_DAY * (camped ? 0.75f : 1f) * (cold ? 1.3f : 1f);
        starving = food < needed;

        if (starving) {
            food = 0f;
            // The captain goes hungry with his men but is never starved to
            // death: he falls in battle or not at all.
            for (Soldier s : soldiers) {
                if (s.deserted) {
                    continue;
                }
                s.ageDays += 1f;
                s.health = Math.max(10, s.health - 3);
                // Loyalty is what an empty pack costs, and it costs it slowly
                // enough that the player can still reach a village in time.
                s.loyalty -= 0.10f;
                if (s.loyalty <= 0f) {
                    s.loyalty = 0f;
                    s.deserted = true;
                    s.target = null;
                }
            }
            return;
        }

        food -= needed;
        captain.health = Math.min(captain.maxHealth, captain.health + (camped ? 14 : cold ? 0 : 4));
        if (nearSickness()) {
            // Camped by a village with fever in it: the men sicken too. Nobody
            // dies of it here, but a band that lingers is fit for nothing.
            for (Soldier s : soldiers) {
                if (!s.deserted) {
                    s.health = Math.max(15, s.health - 9);
                }
            }
            return;
        }
        for (Soldier s : soldiers) {
            s.ageDays += 1f;
            if (s.deserted) {
                continue;
            }
            if (cold) {
                // Frost bites the weakest first; nobody dies of it outright,
                // but a long winter march leaves a band fit for little - and
                // in a land of hard winters it bites twice as deep. A man in
                // a good wool cloak feels a fraction of it.
                int bite = harshWinters ? 4 : 2;
                float sour = harshWinters ? 0.045f : 0.025f;
                if (s.cloak) {
                    bite = Math.max(1, bite / 2);
                    sour /= 3f;
                }
                s.health = Math.max(20, s.health - bite);
                s.loyalty -= sour;
                if (s.loyalty <= 0f) {
                    s.loyalty = 0f;
                    s.deserted = true;
                    s.target = null;
                }
                continue;
            }
            // In a fort of their own the wounded lie under a roof, by a fire.
            boolean fort = camped && map != null
                    && map.landmarks().fortOf(faction, captain.x, captain.z, Landmarks.RUIN_REACH + 2f) != null;
            s.health = Math.min(s.maxHealth, s.health + (fort ? 14 : camped ? 9 : 3));
            s.loyalty = Math.min(1f, s.loyalty + 0.03f);
        }
    }

    /** The region has hard winters: marching in the snow costs double. */
    private transient boolean harshWinters;

    public void setHarshWinters(boolean harsh) {
        harshWinters = harsh;
    }

    private boolean nearSickness() {
        if (settlements == null) {
            return false;
        }
        for (Settlement v : settlements.all()) {
            if (v.sickDays > 0f && captain.distanceTo(v.x, v.z) < v.radius + 18f) {
                return true;
            }
        }
        return false;
    }

    private void settleDeserters() {
        for (Soldier s : settled) {
            if (s.refuge != null && s.refuge.adopt(s.x, s.z, s.weapon, s.health, s.ageDays, rng)) {
                soldiers.remove(s);
            } else {
                s.refuge = null;
            }
        }
        settled.clear();
        soldiers.removeAll(gone);
        gone.clear();
    }

    private final List<Soldier> gone = new ArrayList<>();

    /** Closest point on the playable border, a little inside it. */
    private static float[] nearestEdge(float x, float z) {
        float max = BattleMap.VERTS - 3f;
        float[][] c = {{2f, z}, {max, z}, {x, 2f}, {x, max}};
        float[] best = c[0];
        float bestD = Float.MAX_VALUE;
        for (float[] p : c) {
            float d = Math.abs(p[0] - x) + Math.abs(p[1] - z);
            if (d < bestD) {
                bestD = d;
                best = p;
            }
        }
        return best;
    }

    /** Hands a deserter over to whoever will have him; false if he is not ours. */
    public boolean release(Soldier s) {
        return s.band == this && s.deserted && soldiers.remove(s);
    }

    /** Takes a man in where he stands, with what he carries. */
    public void enlist(Soldier from) {
        Soldier s = addSoldier(from.x, from.z, from.weapon, from.ageDays);
        s.x = from.x;
        s.z = from.z;
        s.health = Math.max(30, from.health);
        s.loyalty = 0.6f;
    }

    /** A villager who left home to join: he brings whatever he holds. */
    public void enlist(Settlement.Villager v) {
        Soldier s = addSoldier(v.x, v.z, v.weapon, v.ageDays);
        s.x = v.x;
        s.z = v.z;
        s.health = Math.max(40, v.health);
    }

    /** Leaderless men scatter: a band is its captain. */
    public void disband() {
        for (Soldier s : soldiers) {
            s.deserted = true;
            s.target = null;
        }
    }

    /** Removes the dead from the ranks and hands them to the corpse list. */
    void collectDead() {
        for (int i = soldiers.size() - 1; i >= 0; i--) {
            Soldier s = soldiers.get(i);
            if (!s.alive()) {
                soldiers.remove(i);
                fallen.add(s);
            }
        }
        for (int i = 0; i < soldiers.size(); i++) {
            soldiers.get(i).rank = i;
        }
    }
}
