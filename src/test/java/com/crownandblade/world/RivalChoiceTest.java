package com.crownandblade.world;

import com.crownandblade.core.Campaign;
import java.lang.reflect.Method;

/**
 * Run with: gradlew rivalChoiceTest. Prints one line per case and OK or
 * FAIL n at the end; exits with status 1 on a failure.
 *
 * Rival target choice, headless: a strong, fed rival with one possible prey
 * (a weak village of the player's, his army far away) and every other village
 * his own. Each case changes one thing and checks whether the rival marches
 * on the prey within a few of his thinking turns.
 */
public class RivalChoiceTest {
    public static void main(String[] a) throws Exception {
        int fails = 0;
        fails += expect("plain prey", true, s -> { });
        fails += expect("repulsed by this rival", false, s -> { s.repulsed = RIVAL; s.repulsedDays = 3f; });
        fails += expect("repulsed memory expired", true, s -> { s.repulsed = RIVAL; s.repulsedDays = 0f; });
        fails += expect("repulsed another house", true, s -> { s.repulsed = Faction.BANDIT; s.repulsedDays = 3f; });
        fails += expect("fever in the village", false, s -> s.sickDays = 3f);
        fails += expect("truce with the player", false, s -> truce(RIVAL, Faction.PLAYER, 5f));
        // A full village against a middling band: open, he takes it;
        // walled and armed, it is more than he will try.
        RECRUITS = 0;
        fails += expect("full village, open", true, false, s -> { });
        fails += expect("full village, walled and armed", false, false, s -> {
            s.palisade = 1f;
            s.weapons[Settlement.Weapon.SPEAR.ordinal()] = 40;
        });
        RECRUITS = 10;
        System.out.println(fails == 0 ? "OK" : "FAIL " + fails);
        if (fails > 0) {
            System.exit(1);
        }
    }

    static Faction RIVAL;
    /** Men added to the rival's band before a case. */
    static int RECRUITS = 10;

    interface Setup { void apply(Settlement s) throws Exception; }

    static Region REGION;

    static void truce(Faction a, Faction b, float days) throws Exception {
        Method m = Diplomacy.class.getDeclaredMethod("setTruce", Faction.class, Faction.class, float.class);
        m.setAccessible(true);
        m.invoke(REGION.diplomacy, a, b, days);
    }

    static int expect(String name, boolean attacks, Setup setup) throws Exception {
        return expect(name, attacks, true, setup);
    }

    /**
     * @param few true to leave the prey only three people, so its men
     *     never decide the case
     */
    static int expect(String name, boolean attacks, boolean few, Setup setup) throws Exception {
        Campaign cp = new Campaign(12345L);
        int region = 12, diff = 3;
        WorldMap w = new WorldMap(cp.worldSeed());
        BattleMap m = new BattleMap(w, cp, region);
        Settlements st = new Settlements(m, cp.regionSeed(region), Region.villageCount(diff));
        Remnants rm = new Remnants();
        st.setRemnants(rm);
        Region r = new Region(m, st, rm, cp.regionSeed(region), diff);
        REGION = r;
        Rival rival = r.rivals.get(0);
        Warband band = rival.band();
        RIVAL = band.faction;
        // Strong and fed, so neither hunger nor thin ranks send him home.
        Method add = Warband.class.getDeclaredMethod("addSoldier", float.class, float.class,
                Settlement.Weapon.class, float.class);
        add.setAccessible(true);
        for (int i = 0; i < RECRUITS; i++) {
            add.invoke(band, band.captain.x + i * 0.5f, band.captain.z, null, 25 * 160f);
        }
        band.food = 300f;
        // The prey: the reachable village nearest him, the player's, few men.
        Settlement prey = null;
        float best = Float.MAX_VALUE;
        for (Settlement s : st.all()) {
            float d = band.captain.distanceTo(s.x, s.z);
            if (s.reachable && d < best) {
                best = d;
                prey = s;
            }
        }
        for (Settlement s : st.all()) {
            s.owner = s == prey ? Faction.PLAYER : RIVAL;
        }
        while (few && prey.population() > 3) {
            prey.villagers.remove(prey.villagers.size() - 1);
        }
        // The player's army far from it.
        Warband p = r.player;
        p.captain.x = 4f;
        p.captain.z = 4f;
        for (Warband.Soldier so : p.soldiers()) {
            so.x = 4f;
            so.z = 4f;
        }
        setup.apply(prey);
        boolean marched = false;
        for (int i = 0; i < 6 && !marched; i++) {
            rival.think(10.0 + i * 0.6);
            marched = band.targetVillage() == prey || band.scoutTarget() == prey;
        }
        boolean ok = marched == attacks;
        System.out.printf("%-32s band %2d defence %5.1f expected %-6s got %-6s %s%n", name, band.strength(), Rival.defence(prey), attacks ? "attack" : "keep", marched ? "attack" : "keep",
                ok ? "ok" : "WRONG (order " + band.order() + ")");
        return ok ? 0 : 1;
    }
}
