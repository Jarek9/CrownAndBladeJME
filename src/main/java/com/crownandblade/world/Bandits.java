package com.crownandblade.world;

import java.util.List;
import java.util.Random;

/**
 * The mind of an outlaw gang.
 *
 * Outlaws want food and to stay alive, in that order. They keep a hideout
 * in the wild, far from any village; from it they waylay carriers on the
 * roads between villages and strip villages too weak to fight them off.
 * Anything like a real army sends them running back to the woods. They
 * never rule a village and never make peace - but every man who deserts
 * an army nearby is a recruit.
 */
public final class Bandits implements java.io.Serializable {
    private static final long serialVersionUID = 1L;


    private final Warband gang;
    private final Settlements settlements;
    private final List<Warband> bands;
    private final Random rng;
    private final float[] hideout;
    private double lastThought = -1;

    public Bandits(Warband gang, Settlements settlements, List<Warband> bands, float[] hideout, long seed) {
        this.gang = gang;
        this.settlements = settlements;
        this.bands = bands;
        this.hideout = hideout;
        this.rng = new Random(seed);
    }

    public Warband band() {
        return gang;
    }

    private transient Fauna fauna;

    /** The animals, for a hungry gang to poach; set each day by the region. */
    public void setFauna(Fauna fauna) {
        this.fauna = fauna;
    }

    /** Days the gang has been down to its leader alone. */
    private float alone;

    /** True once the gang has broken up: a leader with no men is nobody. */
    public boolean brokenUp(float days) {
        alone = gang.strength() == 0 ? alone + days : 0f;
        return alone > 8f;
    }

    public void think(double day) {
        if (!gang.alive() || day - lastThought < 0.5) {
            return;
        }
        lastThought = day;
        gang.posture = Warband.Posture.NEUTRAL;
        recruitDeserters();
        if (day - lastHunger >= 1.0) {
            lastHunger = day;
            recruitHungry();
        }

        // Winter keeps outlaws close to their fires: a raid is a short dash
        // from the hideout, not a march across frozen country.
        boolean winter = com.crownandblade.core.GameClock.seasonOf(day)
                == com.crownandblade.core.GameClock.Season.WINTER;
        float mine = gang.might();
        Warband danger = null;
        float dangerD = 55f;
        for (Warband b : bands) {
            if (b == gang || b.faction == Faction.BANDIT || !b.alive()) {
                continue;
            }
            float d = gang.captain.distanceTo(b.captain);
            if (d < dangerD && b.might() > mine * 0.75f) {
                dangerD = d;
                danger = b;
            }
        }
        boolean hurt = gang.captain.health < gang.captain.maxHealth * 0.5f;
        if (danger != null || hurt || gang.strength() < 2) {
            // Back to the woods - a gang that stands against an army is no
            // longer a gang.
            if (gang.captain.distanceTo(hideout[0], hideout[1]) > 8f) {
                if (!gang.retreating) {
                    gang.retreatTo(hideout[0], hideout[1]);
                }
            } else if (!gang.isCamped()) {
                gang.pitchCamp();
            }
            return;
        }
        if (gang.retreating) {
            return;
        }
        if (gang.order() == Warband.Order.ATTACK_VILLAGE) {
            return;
        }

        // A carrier on the road is the easiest meal there is.
        Settlement.Villager mark = null;
        float markD = 130f;
        for (Settlement s : settlements.all()) {
            for (Settlement.Villager v : s.villagers) {
                if (v.alive() && v.tradeTo != null && v.carrying && !v.tradeBack) {
                    float d = gang.captain.distanceTo(v);
                    if (d < markD) {
                        markD = d;
                        mark = v;
                    }
                }
            }
        }
        // A pedlar with a laden mule is worth more than any carrier.
        Pedlars.Pedlar rich = null;
        float richD = winter ? 80f : 170f;
        for (Pedlars.Pedlar p : settlements.pedlars().all()) {
            float d = gang.captain.distanceTo(p);
            if (Pedlars.easyPrey(p) && d < richD) {
                richD = d;
                rich = p;
            }
        }
        if (rich != null) {
            gang.orderMove(rich.x, rich.z);
            return;
        }
        if (mark != null) {
            gang.orderMove(mark.x, mark.z);
            return;
        }

        // Hungry, they raid: the weakest village in reach that has something
        // in its store and has not been stripped lately.
        if (gang.food < 30f + gang.strength() * 2f) {
            Settlement prey = null;
            float best = Float.MAX_VALUE;
            for (Settlement s : settlements.all()) {
                if (!s.reachable || s.raidedDays < 20f || s.food < 10f || s.population() == 0) {
                    continue;
                }
                int defenders = s.defenders();
                // Outlaws do not storm walls.
                if (defenders > gang.strength() * 0.9f || s.palisade >= 0.5f) {
                    continue;
                }
                // A village with its lord's army close by is not worth it.
                boolean guarded = false;
                for (Warband b : bands) {
                    if (b.faction == s.owner && b.alive() && b.captain.distanceTo(s.x, s.z) < 70f) {
                        guarded = true;
                    }
                }
                if (guarded) {
                    continue;
                }
                float d = gang.captain.distanceTo(s.x, s.z) * (1f + defenders * 0.2f) / (1f + s.food / 60f);
                if (d < best && gang.captain.distanceTo(s.x, s.z) < (winter ? 90f : 220f)) {
                    best = d;
                    prey = s;
                }
            }
            if (prey != null) {
                gang.orderAttack(prey);
                return;
            }
        }

        // Nothing to rob and the packs empty: they poach.
        if (gang.food < 15f && fauna != null && gang.order() != Warband.Order.HUNT) {
            Fauna.Sheep best = null;
            float bestD = winter ? 70f : 150f;
            for (Fauna.Sheep a : fauna.sheep()) {
                if (a.wolf || a.claimed) {
                    continue;
                }
                float d = gang.captain.distanceTo(a.x, a.z);
                if (d < bestD) {
                    bestD = d;
                    best = a;
                }
            }
            if (best != null) {
                gang.orderHunt(best);
                return;
            }
        }
        if (gang.order() == Warband.Order.HUNT) {
            return;
        }

        // Nothing doing: lie low at the hideout.
        if (gang.captain.distanceTo(hideout[0], hideout[1]) > 8f) {
            if (gang.order() != Warband.Order.MOVE) {
                gang.orderMove(hideout[0], hideout[1]);
            }
        } else if (!gang.isCamped()) {
            gang.pitchCamp();
        }
    }

    private double lastHunger = -1;

    /**
     * Hunger breeds outlaws: from a village that is starving and has lost
     * faith in its lord, now and then a man walks off to the woods. Feed
     * and keep your villages, and the gangs stay small.
     */
    private void recruitHungry() {
        if (gang.strength() >= 12) {
            return;
        }
        for (Settlement s : settlements.all()) {
            int pop = s.population();
            if (pop < 4 || s.food > pop * 0.5f || s.loyalty > 0.45f || s.alarm > 0f
                    || rng.nextFloat() > 0.25f) {
                continue;
            }
            for (int i = s.villagers.size() - 1; i >= 0; i--) {
                Settlement.Villager v = s.villagers.get(i);
                if (v.alive() && !v.female && !v.militia && !v.carrying && v.tradeTo == null) {
                    s.villagers.remove(i);
                    if (v.prey != null) {
                        v.prey.claimed = false;
                        v.prey.hunted = false;
                    }
                    gang.enlist(v);
                    return;
                }
            }
        }
    }

    /** Deserters wandering near the gang are taken in, arms and all. */
    private void recruitDeserters() {
        for (Warband b : bands) {
            if (b == gang) {
                continue;
            }
            for (Warband.Soldier s : new java.util.ArrayList<>(b.soldiers())) {
                if (s.deserted && s.alive() && s.distanceTo(gang.captain) < 45f && gang.strength() < 14
                        && b.release(s)) {
                    gang.enlist(s);
                }
            }
        }
    }
}
