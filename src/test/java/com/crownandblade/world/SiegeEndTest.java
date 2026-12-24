package com.crownandblade.world;

import com.crownandblade.core.Campaign;
import com.crownandblade.core.GameClock;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Run with: gradlew siegeEndTest. Prints one line per case and OK or FAIL n
 * at the end; exits with status 1 on a failure.
 *
 * Sieges, headless: a rival stands in a village with one man left who could
 * fight, and that man is somewhere he used to block the village's fall for
 * ever. The last case lets whole regions run and times every siege.
 */
public class SiegeEndTest {
    /** No siege in the long run may last longer than this, in game days. */
    private static final double LONGEST = 14;
    private static final float DT = 0.05f;

    private static Region region;
    private static Settlements settlements;
    private static Vegetation vegetation;
    private static Fauna fauna;
    private static double day;

    public static void main(String[] a) {
        int fails = 0;
        fails += siege("trader caught at home", 2f, true);
        fails += siege("trader far down the road", 90f, true);
        fails += siege("man cut off far from home", 90f, false);
        fails += load();
        fails += longRun(12345L, 7, 200);
        fails += longRun(7L, 2, 200);
        fails += longRun(42L, 0, 200);
        System.out.println(fails == 0 ? "OK" : "FAIL " + fails);
        if (fails > 0) {
            System.exit(1);
        }
    }

    private static void start(long seed, int index) {
        Campaign campaign = new Campaign(seed);
        long rs = campaign.regionSeed(index);
        int difficulty = Campaign.column(index) + Campaign.row(index);
        BattleMap map = new BattleMap(new WorldMap(campaign.worldSeed()), campaign, index);
        RegionTraits traits = RegionTraits.of(campaign, index);
        settlements = new Settlements(map, rs, Region.villageCount(difficulty));
        settlements.setTraits(traits);
        Remnants remnants = new Remnants();
        settlements.setRemnants(remnants);
        region = new Region(map, settlements, remnants, rs, difficulty);
        region.setTraits(traits);
        vegetation = new Vegetation(map, settlements.mask(), rs);
        map.setWoods(vegetation);
        fauna = new Fauna(map, rs ^ 0x51ED270BL);
        fauna.settle(traits);
        region.player.orderCamp();
        day = 0;
    }

    private static void tick() {
        day += DT;
        GameClock.Season season = GameClock.seasonOf(day);
        fauna.advance(DT);
        settlements.advance(DT);
        region.advance(DT, day, fauna, 1f);
        vegetation.simulate(day);
        fauna.simulate(day, season);
        settlements.simulate(day, season, vegetation, fauna);
        region.simulate(day);
    }

    /** A village with one man left, and a band of the player's standing in it. */
    private static Settlement besieged() {
        start(12345L, 12);
        Settlement s = null;
        for (Settlement o : settlements.all()) {
            if (o.reachable && o.owner == Faction.NEUTRAL && (s == null || o.population() > s.population())) {
                s = o;
            }
        }
        boolean one = false;
        for (Settlement.Villager v : s.villagers) {
            v.female = one;
            one = true;
        }
        Warband b = region.player;
        b.captain.x = s.x;
        b.captain.z = s.z;
        for (Warband.Soldier man : b.soldiers()) {
            man.x = s.x + 1f;
            man.z = s.z;
        }
        b.food = 300f;
        b.posture = Warband.Posture.NEUTRAL;
        b.orderAttack(s);
        return s;
    }

    private static void sendTrading(Settlement s, Settlement.Villager v) {
        for (Settlement o : settlements.all()) {
            if (o != s) {
                v.tradeTo = o;
            }
        }
        v.carrying = true;
        v.load = 10f;
        v.targetX = v.tradeTo.x;
        v.targetZ = v.tradeTo.z;
    }

    private static int siege(String name, float away, boolean trader) {
        Settlement s = besieged();
        Settlement.Villager v = s.villagers.get(0);
        if (trader) {
            sendTrading(s, v);
        }
        place(s, v, away);
        while (day < 8 && s.owner != Faction.PLAYER) {
            if (away > 50f && v.alive()) {
                // Held where he is, as by open water.
                place(s, v, away);
            }
            tick();
        }
        return say(name, s.owner == Faction.PLAYER, String.format("%s after %.1f days", s.owner, day));
    }

    private static void place(Settlement s, Settlement.Villager v, float away) {
        float side = s.x > BattleMap.VERTS / 2f ? -1f : 1f;
        v.x = s.x + side * away;
        v.z = s.z;
    }

    /** What a trader called to arms was carrying goes back into the store. */
    private static int load() {
        Settlement s = besieged();
        Settlement.Villager v = s.villagers.get(0);
        place(s, v, 2f);
        sendTrading(s, v);
        float before = s.food;
        for (int i = 0; i < 4 && v.tradeTo != null; i++) {
            tick();
        }
        return say("his load is back in the store", v.tradeTo == null && !v.carrying && s.food > before + 5f,
                String.format("food %.1f to %.1f", before, s.food));
    }

    private static int longRun(long seed, int index, int days) {
        start(seed, index);
        Map<Settlement, Warband> who = new IdentityHashMap<>();
        Map<Settlement, Double> since = new IdentityHashMap<>();
        double longest = 0;
        int sieges = 0;
        while (day < days) {
            tick();
            for (Settlement s : settlements.all()) {
                if (s.attacker != who.get(s)) {
                    who.put(s, s.attacker);
                    since.put(s, day);
                    sieges += s.attacker == null ? 0 : 1;
                } else if (s.attacker != null) {
                    longest = Math.max(longest, day - since.get(s));
                }
            }
        }
        return say("campaign " + seed + " region " + index, longest <= LONGEST,
                String.format("%d sieges, longest %.1f days", sieges, longest));
    }

    private static int say(String name, boolean ok, String what) {
        System.out.printf("%-32s %-34s %s%n", name, what, ok ? "ok" : "WRONG");
        return ok ? 0 : 1;
    }
}
