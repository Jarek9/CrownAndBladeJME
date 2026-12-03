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
public final class Region {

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
        Set<String> used = new HashSet<>();
        for (Settlement s : settlements.all()) {
            String n;
            do {
                n = Names.village(rng);
            } while (!used.add(n));
            s.name = n;
            s.owner = Faction.NEUTRAL;
        }

        int rivalCount = difficulty >= 7 ? 2 : 1;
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
            Settlement home = pool.remove(rng.nextInt(pool.size()));
            claim(home, difficulty, rng);
            for (int k = 1; k < villagesEach && !pool.isEmpty(); k++) {
                Settlement near = nearest(pool, home.x, home.z);
                pool.remove(near);
                claim(near, difficulty, rng);
            }
            rivalCamps.add(new float[]{home.x + home.radius + 10f, home.z});
        }

        float[] camp = null;
        for (float min : new float[]{150f, 120f, 90f, 60f}) {
            camp = Warband.findCamp(map, settlements, rng, min, Float.NaN, Float.NaN, paths);
            if (farFromAll(camp, min)) {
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
            Warband rival = new Warband(map, Faction.ENEMY, at[0], at[1], seed + 101L * (r + 1), men);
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
            rivals.add(new Rival(rival, settlements, player, seed * 31 + r, difficulty));
        }

        for (Warband b : bands) {
            b.setPathfinder(paths);
            b.setSettlements(settlements);
        }
        conflict = new Conflict(map, settlements, bands, remnants, seed);
    }

    /** Villages on islets nobody can walk to do not count toward conquest. */
    public boolean reachable(Settlement s) {
        return s.reachable;
    }

    private static void claim(Settlement s, int difficulty, Random rng) {
        s.owner = Faction.ENEMY;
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
        for (Warband b : bands) {
            b.advance(gameDays, fauna, marchFactor);
        }
        conflict.advance(gameDays, day);
    }

    /** Once-a-day and twice-a-day decisions. */
    public void simulate(double day) {
        for (Warband b : bands) {
            b.simulate(day);
        }
        for (Rival r : rivals) {
            r.think(day);
        }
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
        return total == 0 ? 0f : ours / (float) total;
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

    private static float sq(float v) {
        return v * v;
    }
}
