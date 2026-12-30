package com.crownandblade.world;

import com.crownandblade.core.GameClock;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Travelling merchants: a pedlar with a pack mule who comes into the region
 * from beyond its edge now and then, walks the roads from village to village
 * selling iron and blades and buying fleeces, and goes on his way.
 *
 * He brings what the land lacks - iron for a village with no mine, a sword
 * for a captain whose villages have none to sell - and he is the fattest
 * prize on any road. Outlaws go after him, and so does a hungry lord; an
 * army riding along beside him keeps them off, and a pedlar who came
 * through safely speaks well of the lord who kept the roads. A lord can rob
 * him too, but word of it spreads, and the next one is a long time coming.
 */
public final class Pedlars implements java.io.Serializable {
    private static final long serialVersionUID = 1L;

    /** Walking pace, a little brisker than a villager's: he lives on the road. */
    public static final float PACE = 17f;
    /** A robbed pedlar runs for the edge of the land. */
    private static final float FLIGHT = 1.5f;
    /** Within this of him, a band's captain lays hands on his packs. */
    private static final float GRAB = 2.5f;
    /** Within this of him, an army rides as his escort. */
    public static final float ESCORT = 22f;
    /** What a sword costs from his pack. */
    public static final int ARMS_PRICE = 10;
    /** Within this, a captain can deal with him. */
    public static final float REACH = 6f;
    /** Days he stays in each village on his way. */
    private static final float STAY = 1f;
    /** Days waited after a robbery before another comes: the word goes round. */
    private static final float WARY = 30f;

    public static final class Pedlar extends Unit implements java.io.Serializable {
        private static final long serialVersionUID = 1L;

        public final String name;
        /** Swords in his pack. */
        public int arms;
        /** Iron bars for the smiths. */
        public float iron;
        /** Food he took in payment: his purse. */
        public float purse;
        /** Fleeces he bought on the way. */
        public float wool;
        /** Villages still to visit, in order. */
        public final List<Settlement> route = new ArrayList<>();
        /** Where he leaves the land. */
        public float exitX, exitZ;
        /** Days left of his stay in the village he is at; 0 on the road. */
        public float staying;
        /** Robbed and fleeing. */
        public boolean robbed;
        /** Gone over the edge of the map: removed on the next pass. */
        public boolean gone;
        /** Days the player's army has walked beside him since his last stop. */
        public float escorted;
        /** The player's army is riding with him: nobody dares lay hands on him. */
        public transient boolean guarded;
        /** The mule plods a little behind him. */
        public float muleX, muleZ;
        public int muleFacing;
        /** The way it is drawn turned; see Unit.turned. */
        public transient float muleTurned = -1f;
        private transient Course muleCourse;

        /** Turns the mule as it is drawn, after the way it walks. */
        public void turnMule(float seconds) {
            if (muleCourse == null) {
                muleCourse = new Course();
            }
            muleTurned = muleCourse.turn(muleTurned, muleFacing, muleX, muleZ, muleMoving, seconds);
        }
        public float muleWalk;
        /** How the mule is seen to hold itself, and how much of its walk has been drawn. */
        public transient Posture mulePosture;
        public transient float muleDrawn;
        public boolean muleMoving;
        /** Game days the mule has stood still; it starts to graze after a while. */
        public float muleStill;

        Pedlar(String name, float x, float z) {
            this.name = name;
            this.x = x;
            this.z = z;
            muleX = x;
            muleZ = z;
        }

        @Override
        public Faction faction() {
            return Faction.NEUTRAL;
        }

        @Override
        protected boolean followsPaths() {
            return true;
        }

        /** Where he is going next: a village, or the edge of the land. */
        public Settlement next() {
            return robbed || route.isEmpty() ? null : route.get(0);
        }
    }

    /** Something that happened to a pedlar, for the news. */
    public static final class News {
        public enum Kind {
            ARRIVED, ROBBED, PRAISED, LEFT
        }

        public final Kind kind;
        public final Pedlar pedlar;
        public final Settlement village;
        public final Faction by;

        News(Kind kind, Pedlar pedlar, Settlement village, Faction by) {
            this.kind = kind;
            this.pedlar = pedlar;
            this.village = village;
            this.by = by;
        }
    }

    private final List<Pedlar> active = new ArrayList<>();
    private float nextArrival;
    private final Random rng;
    private transient List<News> news;

    Pedlars(long seed) {
        rng = new Random(seed ^ 0x5045444CL);
        nextArrival = 10f + rng.nextFloat() * 12f;
    }

    public List<Pedlar> all() {
        return active;
    }

    public List<News> drainNews() {
        if (news == null || news.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<News> out = new ArrayList<>(news);
        news.clear();
        return out;
    }

    private void tell(News.Kind kind, Pedlar p, Settlement village, Faction by) {
        if (news == null) {
            news = new ArrayList<>();
        }
        news.add(new News(kind, p, village, by));
    }

    /** The pedlar within {@code reach} of a point, or null. */
    public Pedlar near(float x, float z, float reach) {
        Pedlar best = null;
        float bestD = reach;
        for (Pedlar p : active) {
            float d = p.distanceTo(x, z);
            if (!p.gone && d < bestD) {
                bestD = d;
                best = p;
            }
        }
        return best;
    }

    /** Worth riding after: on the road, laden, and nobody's army beside him. */
    public static boolean easyPrey(Pedlar p) {
        return !p.robbed && !p.gone && !p.guarded;
    }

    /** A band hungry enough that its lord would rob a merchant on the road. */
    public static boolean hungry(Warband b) {
        return b.food < 12f + b.strength() * 1.5f;
    }

    // ------------------------------------------------------------ the day

    /** Once a day: someone new on the road, and the trading at each stop. */
    void simulate(double day, Settlements settlements, BattleMap map, Pathfinder paths) {
        active.removeIf(p -> p.gone);
        if (active.isEmpty() && paths != null) {
            nextArrival -= 1f;
            boolean winter = GameClock.seasonOf(day) == GameClock.Season.WINTER;
            if (nextArrival <= 0f && !winter) {
                Pedlar p = arrive(settlements, map, paths);
                nextArrival = p == null ? 5f : 25f + rng.nextFloat() * 15f;
            }
        }
    }

    private Pedlar arrive(Settlements settlements, BattleMap map, Pathfinder paths) {
        List<Settlement> open = new ArrayList<>();
        for (Settlement s : settlements.all()) {
            if (s.reachable && s.population() >= 3 && s.alarm <= 0f) {
                open.add(s);
            }
        }
        if (open.size() < 2) {
            return null;
        }
        Settlement first = open.get(rng.nextInt(open.size()));
        float[] entry = edgeNear(map, paths, first.x, first.z);
        if (entry == null) {
            return null;
        }
        Pedlar p = new Pedlar(Names.captain(rng), entry[0], entry[1]);
        p.arms = 3 + rng.nextInt(3);
        p.iron = 6f + rng.nextFloat() * 5f;
        // His round: from the first village on to the nearest unvisited one,
        // two or three in all.
        p.route.add(first);
        open.remove(first);
        int stops = 2 + rng.nextInt(2);
        while (p.route.size() < stops && !open.isEmpty()) {
            Settlement last = p.route.get(p.route.size() - 1);
            Settlement next = null;
            float best = Float.MAX_VALUE;
            for (Settlement s : open) {
                float d = (float) Math.hypot(s.x - last.x, s.z - last.z);
                if (d < best && paths.componentAt(s.x, s.z) == paths.componentAt(last.x, last.z)) {
                    best = d;
                    next = s;
                }
            }
            if (next == null || best > 260f) {
                break;
            }
            p.route.add(next);
            open.remove(next);
        }
        Settlement last = p.route.get(p.route.size() - 1);
        float[] exit = edgeNear(map, paths, last.x, last.z);
        p.exitX = exit == null ? entry[0] : exit[0];
        p.exitZ = exit == null ? entry[1] : exit[1];
        active.add(p);
        tell(News.Kind.ARRIVED, p, first, null);
        return p;
    }

    /** A dry, reachable point on the edge of the map nearest to (x, z). */
    private static float[] edgeNear(BattleMap map, Pathfinder paths, float x, float z) {
        int main = paths.mainComponent();
        float max = BattleMap.VERTS - 1;
        float[] best = null;
        float bestD = Float.MAX_VALUE;
        for (float t = 8f; t < max - 8f; t += 6f) {
            float[][] candidates = {{6f, t}, {max - 6f, t}, {t, 6f}, {t, max - 6f}};
            for (float[] c : candidates) {
                if (!paths.openAt(c[0], c[1]) || paths.componentAt(c[0], c[1]) != main
                        || map.isWater(Math.round(c[0]), Math.round(c[1]))) {
                    continue;
                }
                float d = (float) Math.hypot(c[0] - x, c[1] - z);
                if (d < bestD) {
                    bestD = d;
                    best = c;
                }
            }
        }
        return best;
    }

    // ----------------------------------------------------------- the road

    /** Every frame: walking, trading at the stops, and the dangers of the road. */
    void advance(float gameDays, Settlements settlements, BattleMap map, Pathfinder paths,
                 List<Warband> bands, Warband player) {
        for (Pedlar p : active) {
            if (p.gone) {
                continue;
            }
            float px = p.x, pz = p.z;
            Settlement next = p.next();
            if (next != null && p.distanceTo(next.x, next.z) < 4f) {
                // At the market: a day of trade, then on.
                if (p.staying <= 0f) {
                    p.staying = STAY;
                    trade(p, next, player);
                }
                p.staying -= gameDays;
                p.setAct(Unit.Act.IDLE);
                p.tick(gameDays);
                if (p.staying <= 0f) {
                    p.route.remove(0);
                }
            } else {
                float tx = next == null ? p.exitX : next.x + 2.5f;
                float tz = next == null ? p.exitZ : next.z + 2.5f;
                float moved = p.walkRouted(map, paths, tx, tz, PACE * (p.robbed ? FLIGHT : 1f), gameDays, 0.5f, false);
                p.setAct(moved > 0f ? Unit.Act.CARRY : Unit.Act.IDLE);
                if (moved <= 0f) {
                    p.tick(gameDays);
                }
                if (next == null && p.distanceTo(p.exitX, p.exitZ) < 2f) {
                    p.gone = true;
                    if (!p.robbed) {
                        tell(News.Kind.LEFT, p, null, null);
                    }
                    continue;
                }
            }
            p.guarded = player != null && player.alive() && !p.robbed && player.strength() >= 3
                    && player.captain.distanceTo(p.x, p.z) < ESCORT;
            if (p.guarded && p.staying <= 0f) {
                p.escorted += gameDays;
            }
            followMule(p, px, pz, gameDays);
            if (!p.robbed) {
                waylay(p, settlements, bands, player);
            }
        }
    }

    /** The mule keeps a couple of paces behind on a short halter. */
    private static void followMule(Pedlar p, float px, float pz, float gameDays) {
        float dx = p.x - p.muleX, dz = p.z - p.muleZ;
        float d = (float) Math.hypot(dx, dz);
        if (d > 1.6f) {
            float pull = d - 1.6f;
            p.muleX += dx / d * pull;
            p.muleZ += dz / d * pull;
            p.muleFacing = Unit.direction(dx, dz);
            p.muleWalk += pull;
            p.muleStill = 0f;
        } else {
            p.muleStill += gameDays;
        }
        // Walking while it was pulled along a moment ago; a short stop at
        // the edge of a frame is not a halt, or the legs would stutter.
        p.muleMoving = p.muleStill < 0.06f;
    }

    /** Selling and buying in a village on his round. */
    private void trade(Pedlar p, Settlement s, Warband player) {
        if (p.robbed || s.population() == 0) {
            return;
        }
        float spare = Math.max(0f, s.food - s.population() * 2f);
        // Iron for a village that has no mine of its own.
        if (s.craft != Settlement.Craft.MINING && s.iron < 6f && p.iron > 0f) {
            float bars = Math.min(p.iron, Math.min(6f - s.iron, spare / 2.5f));
            if (bars > 0.5f) {
                s.iron += bars;
                p.iron -= bars;
                s.food -= bars * 2.5f;
                p.purse += bars * 2.5f;
                spare -= bars * 2.5f;
            }
        }
        // A blade for a village with too few to arm its men.
        if (p.arms > 0 && s.armsCount() < s.population() / 4 && spare >= 6f) {
            p.arms--;
            s.weapons[Settlement.Weapon.SWORD.ordinal()]++;
            s.food -= 6f;
            p.purse += 6f;
        }
        // Fleeces from a flock village, paid in food.
        if (s.wool > 14f) {
            float fleeces = Math.min(6f, s.wool - 10f);
            s.wool -= fleeces;
            p.wool += fleeces;
            s.food += fleeces * 1.5f;
        }
        // Brought safe through by a lord's army: he says so in the village.
        if (p.escorted >= 0.5f && player != null) {
            if (s.owner == player.faction) {
                s.loyalty = Math.min(1f, s.loyalty + 0.06f);
                tell(News.Kind.PRAISED, p, s, player.faction);
            } else if (s.owner == Faction.NEUTRAL) {
                s.persuasion = Math.min(0.95f, s.persuasion + 0.1f);
                tell(News.Kind.PRAISED, p, s, player.faction);
            }
        }
        p.escorted = 0f;
    }

    /** Outlaws, or a lord short of food, help themselves to his packs. */
    private void waylay(Pedlar p, Settlements settlements, List<Warband> bands, Warband player) {
        for (Warband b : bands) {
            if (!b.alive() || b.dissolved || b.captain.distanceTo(p.x, p.z) > GRAB) {
                continue;
            }
            boolean robs;
            if (b.faction == Faction.BANDIT) {
                robs = true;
            } else if (b == player || (player != null && b.faction == player.faction)) {
                // The player's men only lay hands on him when told to be rough.
                robs = b.posture == Warband.Posture.AGGRESSIVE;
            } else {
                robs = b.faction.isLord() && hungry(b);
            }
            // An escort keeps everyone else's hands off him.
            robs &= !p.guarded || b.faction == player.faction;
            if (!robs) {
                continue;
            }
            b.food += p.purse + 12f;
            if (p.arms > 0) {
                b.receiveArms(Settlement.Weapon.SWORD, p.arms);
            }
            p.purse = 0f;
            p.arms = 0;
            p.iron = 0f;
            p.wool = 0f;
            p.robbed = true;
            p.route.clear();
            p.clearRoute();
            nextArrival = Math.max(nextArrival, WARY + rng.nextFloat() * 15f);
            // Word spreads: the robber's own villages think less of him.
            if (b.faction.isLord()) {
                for (Settlement s : settlements.all()) {
                    if (s.owner == b.faction) {
                        s.loyalty = Math.max(0f, s.loyalty - 0.05f);
                    }
                }
            }
            Settlement near = null;
            float nd = Float.MAX_VALUE;
            for (Settlement s : settlements.all()) {
                float d = (float) Math.hypot(s.x - p.x, s.z - p.z);
                if (d < nd) {
                    nd = d;
                    near = s;
                }
            }
            tell(News.Kind.ROBBED, p, near, b.faction);
            return;
        }
    }

    /**
     * The player buys swords from the pedlar's pack for his bare-handed men.
     *
     * @return how many he bought
     */
    public int sellArms(Pedlar p, Warband band) {
        if (p.robbed || p.gone || band.captain.distanceTo(p.x, p.z) > REACH) {
            return 0;
        }
        int n = 0;
        while (p.arms > 0 && band.food >= ARMS_PRICE && band.unarmed() - n > 0) {
            p.arms--;
            band.food -= ARMS_PRICE;
            p.purse += ARMS_PRICE;
            n++;
        }
        if (n > 0) {
            band.receiveArms(Settlement.Weapon.SWORD, n);
        }
        return n;
    }
}
