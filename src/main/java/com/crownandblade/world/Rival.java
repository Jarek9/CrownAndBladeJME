package com.crownandblade.world;

import java.util.Random;

/**
 * A rival captain's mind: twice a game day it looks at its larder, its army,
 * the player and the villages around it, and picks one thing to do.
 *
 * Deliberately simple and readable rather than clever. Powermonger's rivals
 * were not strategists; they were other warlords doing the same job as the
 * player - feed the men, grow the band, take what is weakly held, fight what
 * comes close - and that is enough to make a region feel contested.
 */
public final class Rival {

    private final Warband band;
    private final Settlements settlements;
    private final Warband player;
    private final Random rng;
    private final int cap;
    private double lastThought = -1;

    private final Diplomacy diplomacy;

    public Rival(Warband band, Settlements settlements, Warband player, long seed, int difficulty,
                 Diplomacy diplomacy) {
        this.diplomacy = diplomacy;
        this.cap = 6 + difficulty / 2;
        this.band = band;
        this.settlements = settlements;
        this.player = player;
        this.rng = new Random(seed);
    }

    public Warband band() {
        return band;
    }

    public void think(double day) {
        if (!band.alive() || day - lastThought < 0.5) {
            return;
        }
        lastThought = day;

        // Dealings first: whatever village he stands in can serve him now.
        Settlement here = band.villageInReach(settlements);
        if (here != null && here.owner == band.faction) {
            band.takeArms(here);
            if (band.food < 30f) {
                band.takeFood(here);
            }
            if (band.strength() < cap) {
                band.recruit(here, 2);
            }
        }

        if (diplomacy.atPeace() && band.enemy() != null && band.enemy().faction == Faction.PLAYER) {
            band.orderCamp();
        }
        if (diplomacy.atPeace() && band.targetVillage() != null
                && band.targetVillage().owner == Faction.PLAYER) {
            band.orderCamp();
        }
        // Losing badly, a rival asks for terms rather than waiting to be
        // finished off.
        if (player != null && player.alive() && !band.lieutenant
                && band.might() < player.might() * 0.45f
                && band.captain.distanceTo(player.captain) < 140f) {
            diplomacy.rivalOffers(band);
        }
        float mine = band.might();
        // Under a truce the player and his villages are simply off the board.
        boolean playerUp = player != null && player.alive() && !diplomacy.atPeace();
        float theirs = playerUp ? player.might() : 0f;
        float distance = playerUp ? band.captain.distanceTo(player.captain) : Float.MAX_VALUE;

        // A village of his under attack by the player is a call to arms.
        if (playerUp) {
            for (Settlement s : settlements.all()) {
                if (s.owner == band.faction && s.attacker == player
                        && mine >= theirs * 0.8f) {
                    attack(player);
                    return;
                }
            }
        }

        // Fight what comes close, run from what is plainly stronger. Early on
        // a rival minds his own expansion: a warlord who hunts the newcomer
        // down on the first morning leaves the player nothing to learn on.
        boolean bold = day > 25 ? mine >= theirs * 1.3f : distance < 22f && mine >= theirs;
        if (playerUp && distance < 70f) {
            if (bold) {
                attack(player);
                return;
            }
            if (distance < 45f) {
                Settlement refuge = farthestOwn(player.x(), player.z());
                if (refuge != null) {
                    moveTo(refuge);
                    return;
                }
            }
        }

        // Hungry: go home to eat.
        if (band.food < (band.strength() + 1) * 1.5f) {
            Settlement larder = richestOwn();
            if (larder != null) {
                moveTo(larder);
                return;
            }
        }

        // Thin ranks: fetch men.
        if (band.strength() < 5) {
            Settlement depot = mostMen();
            if (depot != null) {
                moveTo(depot);
                return;
            }
        }

        // Expand: unclaimed villages first, then the player's if he is weak.
        Settlement prey = null;
        float best = Float.MAX_VALUE;
        for (Settlement s : settlements.all()) {
            if (s.owner == band.faction || s.population() == 0 || !s.reachable) {
                continue;
            }
            boolean playerOwned = s.owner == Faction.PLAYER;
            if (playerOwned && (diplomacy.atPeace() || (playerUp && mine < theirs * 1.25f))) {
                continue;
            }
            float d = band.captain.distanceTo(s.x, s.z) * (playerOwned ? 1.4f : 1f);
            if (d < best) {
                best = d;
                prey = s;
            }
        }
        if (prey != null && band.strength() >= 4) {
            if (band.targetVillage() != prey) {
                band.posture = prey.owner == Faction.PLAYER
                        ? Warband.Posture.AGGRESSIVE : Warband.Posture.NEUTRAL;
                band.orderAttack(prey);
            }
            return;
        }

        // Nothing to do: drift between his own villages.
        if (band.order() == Warband.Order.CAMP && rng.nextFloat() < 0.3f) {
            Settlement any = randomOwn();
            if (any != null) {
                moveTo(any);
            }
        }
    }

    private void attack(Warband target) {
        if (band.enemy() != target) {
            band.posture = Warband.Posture.NEUTRAL;
            band.orderAttack(target);
        }
    }

    private void moveTo(Settlement s) {
        float tx = s.x + (rng.nextFloat() - 0.5f) * s.radius;
        float tz = s.z + (rng.nextFloat() - 0.5f) * s.radius;
        if (band.order() == Warband.Order.MOVE && band.villageInReach(settlements) == s) {
            return;
        }
        band.orderMove(tx, tz);
    }

    private Settlement farthestOwn(float fromX, float fromZ) {
        Settlement best = null;
        float bestD = -1f;
        for (Settlement s : settlements.all()) {
            if (s.owner != band.faction) {
                continue;
            }
            float d = (s.x - fromX) * (s.x - fromX) + (s.z - fromZ) * (s.z - fromZ);
            if (d > bestD) {
                bestD = d;
                best = s;
            }
        }
        return best;
    }

    private Settlement richestOwn() {
        Settlement best = null;
        for (Settlement s : settlements.all()) {
            if (s.owner == band.faction && (best == null || s.food > best.food)) {
                best = s;
            }
        }
        return best != null && best.food > best.population() * 1.5f ? best : null;
    }

    private Settlement mostMen() {
        Settlement best = null;
        int bestN = 2;
        for (Settlement s : settlements.all()) {
            if (s.owner == band.faction && s.fighters() > bestN) {
                bestN = s.fighters();
                best = s;
            }
        }
        return best;
    }

    private Settlement randomOwn() {
        java.util.List<Settlement> own = new java.util.ArrayList<>();
        for (Settlement s : settlements.all()) {
            if (s.owner == band.faction) {
                own.add(s);
            }
        }
        return own.isEmpty() ? null : own.get(rng.nextInt(own.size()));
    }
}
