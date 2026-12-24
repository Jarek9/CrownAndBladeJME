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
public final class Rival implements java.io.Serializable {
    private static final long serialVersionUID = 1L;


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
        winter = com.crownandblade.core.GameClock.seasonOf(day)
                == com.crownandblade.core.GameClock.Season.WINTER;
        // His ambition grows with the years he holds land: the longer a
        // rival is left alone, the bigger the army he keeps.
        want = cap + Math.min(cap, (int) (day / 40.0));

        // Dealings first: whatever village he stands in can serve him now.
        Settlement here = band.villageInReach(settlements);
        if (here != null && here.owner != band.faction && band.canTrade(here)) {
            // A neutral village, or one of a house he has a truce with: he
            // trades. Spare arms go for food when the packs are light; food
            // buys arms for bare-handed men when they are full.
            if (band.food < 25f) {
                band.sellArms(here);
            } else if (band.food > 45f && band.unarmed() > 0) {
                band.buyArms(here);
            }
        }
        if (here != null && here.owner == band.faction) {
            band.takeArms(here);
            if (band.food < 30f) {
                band.takeFood(here);
            }
            if (band.strength() < want) {
                band.recruit(here, 2);
            }
        }

        // A truce made since the order was given calls the attack off.
        if (band.enemy() != null && diplomacy.atPeace(band.faction, band.enemy().faction)) {
            band.orderCamp();
        }
        if (band.targetVillage() != null
                && diplomacy.atPeace(band.faction, band.targetVillage().owner)) {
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
        // The nearest army he is at war with - the player's or another
        // house's. Under a truce a side is simply off the board.
        Warband threat = nearestHostile();
        boolean playerUp = threat != null;
        float theirs = playerUp ? threat.might() : 0f;
        float distance = playerUp ? band.captain.distanceTo(threat.captain) : Float.MAX_VALUE;

        // Outnumbered, with a river between him and the enemy: he does not
        // meet them in the open but waits on his own bank of the crossing,
        // where every man who comes over has to come over wet and in file.
        if (holdCrossing(threat, mine, theirs)) {
            return;
        }
        // Outnumbered with an old fort close by: he gets behind its walls
        // before the enemy reaches him, and makes them come to him there.
        if (holdRuin(threat, mine, theirs)) {
            return;
        }
        // An enemy's fort left with nobody in it is there for the taking.
        if ((threat == null || band.captain.distanceTo(threat.captain) > 90f) && seizeFort()) {
            return;
        }
        // Short of food with a merchant on the road nearby: he takes the packs.
        if ((threat == null || distance > 70f) && robPedlar()) {
            return;
        }

        // Beaten, or bleeding: he breaks off and rides for his own land before
        // the fight takes him and his house with it. Living to fight again is
        // how a rival stays a rival.
        boolean hurt = band.captain.health < band.captain.maxHealth * 0.4f;
        if (threat != null && distance < 50f && (hurt || mine < theirs * 0.6f)) {
            if (!band.retreating) {
                Settlement refuge = farthestOwn(threat.x(), threat.z());
                float tx, tz;
                if (refuge != null) {
                    tx = refuge.x;
                    tz = refuge.z;
                } else {
                    float dx = band.x() - threat.x(), dz = band.z() - threat.z();
                    float d = (float) Math.max(1e-3, Math.hypot(dx, dz));
                    tx = band.x() + dx / d * 80f;
                    tz = band.z() + dz / d * 80f;
                }
                campSite = null;
                band.retreatTo(tx, tz);
            }
            burnBehind(threat);
            return;
        }
        if (band.retreating) {
            burnBehind(threat);
            return;
        }
        // Badly hurt with nobody chasing: he leaves the siege to heal in camp
        // rather than die under a militia's pitchforks.
        if (hurt && !band.isCamped() && campSite == null) {
            Settlement home = nearestOwn(band.x(), band.z());
            if (home != null) {
                goCamp(home);
            } else {
                band.pitchCamp();
            }
            return;
        }
        if (hurt) {
            if (campSite != null && (band.arrived() || band.order() == Warband.Order.CAMP)) {
                band.pitchCamp();
                campSite = null;
            }
            return;
        }

        // A village of his under attack is a call to arms, whoever attacks.
        for (Settlement s : settlements.all()) {
            // A beacon tells him before the first house burns.
            Warband raider = s.attacker != null || s.forewarned <= 0f ? s.attacker : marchingOn(s);
            if (s.owner == band.faction && raider != null && raider.alive()
                    && raider.faction != band.faction
                    && !diplomacy.atPeace(band.faction, raider.faction)
                    && mine >= raider.might() * 0.8f) {
                // Far off, he comes at a forced march: a village does not
                // hold out for long, and he would rather arrive tired than
                // arrive to ashes.
                if (band.enemy() != raider) {
                    band.posture = Warband.Posture.NEUTRAL;
                    if (band.captain.distanceTo(raider.captain) > 60f && band.food > band.strength() * 2f) {
                        band.orderForcedAttack(raider);
                    } else {
                        band.orderAttack(raider);
                    }
                }
                return;
            }
        }

        // Too weak to meet him head on, he does not leave the village to its
        // fate either: he waits off to one side of it, out of the way of the
        // approach, and falls on the attacker's flank once the man is busy
        // at the palisade.
        if (ambush(mine)) {
            return;
        }

        // Fight what comes close, run from what is plainly stronger. Early on
        // a rival minds his own expansion: a warlord who hunts the newcomer
        // down on the first morning leaves the player nothing to learn on.
        float edge = threat != null && threat.faction != Faction.PLAYER ? 1.05f : 1.3f;
        boolean bold = day > 25 ? mine >= theirs * edge : distance < 22f && mine >= theirs;
        if (playerUp && distance < 70f) {
            if (bold) {
                attack(threat);
                return;
            }
            if (distance < 45f) {
                Settlement refuge = farthestOwn(threat.x(), threat.z());
                if (refuge != null) {
                    moveTo(refuge);
                    return;
                }
            }
        }

        // A friend marching on an enemy army: he joins in from the other side,
        // so the enemy is caught between the two.
        if (pincer(mine)) {
            return;
        }

        // A friend fighting nearby is helped before anything else is done:
        // two bands that fight one at a time lose one at a time.
        Warband foe = allyInTrouble();
        if (foe != null && band.condition() > 0.45f && !diplomacy.atPeace(band.faction, foe.faction)) {
            campSite = null;
            attack(foe);
            return;
        }

        // Battered: fall back and camp until the wounds close. A rested band
        // heals three times as fast as one on the march.
        if (band.condition() < 0.55f && (distance > 60f || !playerUp)) {
            if (!band.isCamped() && campSite == null) {
                Settlement home = playerUp ? farthestOwn(threat.x(), threat.z()) : nearestOwn(band.x(), band.z());
                if (home != null) {
                    goCamp(home);
                } else {
                    band.pitchCamp();
                }
            } else if (campSite != null && (band.arrived() || band.order() == Warband.Order.CAMP)) {
                band.pitchCamp();
                campSite = null;
            }
            return;
        }

        // Hungry: go home to eat - or, with no larder near, hunt. A deer
        // on the hoof is closer than a village three valleys away.
        if (band.food < (band.strength() + 1) * 1.5f) {
            if (band.order() == Warband.Order.HUNT && band.quarry() != null) {
                return;
            }
            Settlement larder = richestOwn();
            if (larder == null || band.captain.distanceTo(larder.x, larder.z) > 110f) {
                Fauna.Sheep game = nearestGame();
                if (game != null) {
                    campSite = null;
                    band.orderHunt(game);
                    return;
                }
            }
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

        // The land itself: a lord who knows his region acts on it.
        if (regionSense(day, mine)) {
            return;
        }

        // Expand: unclaimed villages first, then the player's if he is weak.
        // An enemy lord's market with nobody watching it is worth a ride.
        if (raidMarket(day, mine)) {
            return;
        }
        if (raidHall(day, mine)) {
            return;
        }
        // Each candidate is weighed by distance, by how many men would stand
        // against him there, and by what it is worth - a big, rich village
        // is worth a longer ride; a well-defended one waits until he is
        // stronger.
        Settlement prey = null;
        float best = Float.MAX_VALUE;
        boolean mainlandLeft = false;
        boolean islandsLeft = false;
        for (Settlement s : settlements.all()) {
            if (s.owner != band.faction && !claimedByFriend(s)) {
                if (s.reachable) {
                    mainlandLeft = true;
                } else {
                    islandsLeft = true;
                }
            }
        }
        // Islands are planned for early: hulls are ordered from his shore
        // villages while he still fights on the mainland, so the fleet is
        // waiting when he needs it.
        if (islandsLeft && !band.canSail()) {
            orderHulls();
        }
        for (Settlement s : settlements.all()) {
            if (s.owner == band.faction || claimedByFriend(s) || s.sickDays > 0f) {
                // Nobody marches his army into a fever.
                continue;
            }
            if (s.repulsed == band.faction && s.repulsedDays > 0f) {
                // Beaten off these walls days ago by the lord's band: not
                // straight back to the same place, an easier one first.
                continue;
            }
            if (s == barred && day < barredUntil) {
                // The way there is held against him: somewhere else first.
                continue;
            }
            if (!s.reachable && !band.canSail() && mainlandLeft) {
                continue;
            }
            // Winter quarters: no long marches through the snow, only a
            // village close enough to take before the men freeze.
            if (winter && band.captain.distanceTo(s.x, s.z) > WINTER_REACH) {
                continue;
            }
            // An island is reachable only by boat: worth it when he has the
            // hulls, or a way to get them.
            if (!s.reachable && !band.canSail() && !boatsObtainable()) {
                continue;
            }
            // Lords' villages - the player's or another house's - are taken
            // only from a side he is at war with and stronger than.
            boolean playerOwned = s.owner.isLord();
            if (playerOwned) {
                if (diplomacy.atPeace(band.faction, s.owner)) {
                    continue;
                }
                // Against another house he needs only to be a match; against
                // the player he wants an edge. Either way a village whose lord
                // is far away is fair game - a raid, not a war.
                // In the alliance against him the player's land is the
                // common prize, and a house trusts its allies to back it.
                boolean allied = s.owner == Faction.PLAYER && diplomacy.coalition();
                float need = s.owner == Faction.PLAYER ? (allied ? 0.8f : 1.1f) : 0.85f;
                if (mine < sideMight(s.owner) * need && nearestArmyOf(s.owner, s.x, s.z) < 90f) {
                    continue;
                }
            }
            float defenders = band.map() == null ? defence(s) : band.map().landmarks().defence(s);
            if (defenders > band.strength() * 1.6f + 2) {
                continue;
            }
            float worth = 1f + s.population() * 0.04f + Math.min(1f, s.food / 80f) * 0.3f;
            // A mining village arms him with swords, a woodcutters' one with
            // bows and spears: those are worth a detour.
            if (s.craft == Settlement.Craft.MINING) {
                worth *= 1.35f;
            } else if (s.craft == Settlement.Craft.TIMBER) {
                worth *= 1.1f;
            }
            // A well-stocked village of the player's with his army far away
            // is a blow at his larder: take it, and his men go hungry.
            if (s.owner == Faction.PLAYER && s.food > 40f && nearestArmyOf(Faction.PLAYER, s.x, s.z) > 110f) {
                worth *= 1.5f;
            }
            // A village grown fat on its market is worth more still.
            worth *= 1f + 0.4f * s.prosperity;
            float risk = 1f + defenders / (float) (band.strength() + 1);
            // Allies pile on: a village of the player's already under an
            // ally's attack is the one to hit, so the alliance's strength
            // lands in one place instead of being spread over three.
            float pile = 1f;
            if (s.owner == Faction.PLAYER && diplomacy.coalition() && s.attacker != null
                    && s.attacker.alive() && s.attacker.faction != band.faction
                    && diplomacy.atPeace(band.faction, s.attacker.faction)) {
                pile = 0.55f;
            }
            float lordly = pile * (!playerOwned ? 1f
                    : s.owner == Faction.PLAYER && diplomacy.coalition() ? 0.9f : 1.4f);
            float d = band.captain.distanceTo(s.x, s.z) * lordly * risk / worth
                    * (s.reachable || band.canSail() ? 1f : 1.6f);
            if (d < best) {
                best = d;
                prey = s;
            }
        }
        if (prey != null && band.strength() >= 4 && !prey.reachable && !band.canSail() && !winter) {
            // An island first needs a fleet.
            campSite = null;
            fetchBoats();
            return;
        }
        if (prey != null && band.strength() >= 4) {
            campSite = null;
            if (band.targetVillage() != prey) {
                // A lord's village is scouted first: one rider goes ahead to
                // see what waits there, and the army follows only once he is
                // back - or once he has been gone too long to be coming back.
                if (prey.owner.isLord() && !band.isScouted(prey)) {
                    if (band.scoutTarget() != prey) {
                        band.sendScout(prey);
                    }
                    return;
                }
                if (silence(prey, day)) {
                    return;
                }
                band.posture = prey.owner.isLord()
                        ? Warband.Posture.AGGRESSIVE : Warband.Posture.NEUTRAL;
                band.orderAttack(prey);
            }
            if (!wayRound(prey.x, prey.z, mine)) {
                // Every way over is held by men he cannot shift: he gives it
                // up for a while and looks elsewhere.
                barred = prey;
                barredUntil = day + BARRED_DAYS;
                band.orderMove(band.x(), band.z());
            }
            return;
        }

        // Nothing left to take: make camp outside one of his villages, rest
        // his men, and now and then ride the bounds.
        idle();
    }

    /**
     * A captain at leisure camps in the open beside his land, not standing
     * in a village square with his whole army. Fires are lit where he can
     * see trouble coming; every so often he breaks camp and moves on.
     */
    /**
     * Spoils near at hand are worth a short ride: weapons arm his men and a
     * dead captain's baggage feeds them.
     */
    private boolean gatherSpoils() {
        if (settlements.remnants() == null) {
            return false;
        }
        Remnants.Loot best = null;
        float bestD = 60f;
        for (Remnants.Loot l : settlements.remnants().loot()) {
            if (l.kind == Remnants.Loot.Kind.WOOD) {
                continue;
            }
            float d = band.captain.distanceTo(l.x, l.z);
            if (d < bestD) {
                bestD = d;
                best = l;
            }
        }
        if (best == null) {
            return false;
        }
        campSite = null;
        band.orderFetch(best);
        return true;
    }

    private void idle() {
        if (gatherSpoils()) {
            return;
        }
        // Peace is for raising men: below his strength, he tours his villages
        // recruiting before he settles down - a rival left alone grows into a
        // real threat instead of waiting at the size he started.
        if (band.strength() < want && band.food > 20f && !winter) {
            Settlement depot = mostMen();
            if (depot != null && band.villageInReach(settlements) != depot) {
                campSite = null;
                moveTo(depot);
                return;
            }
        }
        // Men without arms and food to spare, by a village of his own: he has
        // some made.
        Settlement forge = band.unarmed() >= 2 && band.food > band.strength() * 5f + 30f
                ? band.villageInReach(settlements) : null;
        if (forge != null && forge.owner == band.faction) {
            band.orderArms(forge);
        }
        if (band.isCamped()) {
            if (!winter && rng.nextFloat() < 0.03f) {
                campSite = null;
                Settlement any = randomOwn();
                if (any != null) {
                    goCamp(any);
                }
            }
            return;
        }
        if (campSite != null) {
            if (band.arrived() || band.order() == Warband.Order.CAMP) {
                band.pitchCamp();
                campSite = null;
            }
            return;
        }
        Settlement near = nearestOwn(band.x(), band.z());
        if (near != null) {
            goCamp(near);
        } else {
            band.pitchCamp();
        }
    }

    private float[] campSite;
    /** It is winter: he keeps to his quarters unless trouble is close. */
    private boolean winter;
    /** How far a rival will march in winter for a village. */
    private static final float WINTER_REACH = 40f;

    /**
     * A lord with empty packs does not ask a passing merchant twice: he rides
     * him down. Only when hungry, and only close by - it costs him the good
     * word of his villages.
     */
    private transient Landmarks.Site raiding;
    private transient double raidSince;
    /** Days he gives a raid before he thinks better of it. */
    private static final double RAID_DAYS = 14;
    /** Day before which he plans no other raid on a market. */
    private double nextRaid;
    private static final double RAID_REST = 30, FIRST_RAID = 30;
    /** How far he rides for one, and how near a guard must stand to put him off. */
    private static final float RAID_REACH = 140f, WATCHED = 55f;

    /**
     * A market feeds the villages round it and pays its lord's name, and
     * nobody stands guard over it unless he is told to. Sacking one is
     * quicker than taking a village and hurts nearly as much; but he turns
     * back from one that is watched by men enough to stop him.
     */
    private boolean raidMarket(double day, float mine) {
        BattleMap map = band.map();
        if (map == null || winter) {
            return false;
        }
        if (raiding == null && (day < nextRaid || day < FIRST_RAID || band.strength() < 5
                || band.targetVillage() != null)) {
            return false;
        }
        Landmarks.Site best = null;
        float bestD = RAID_REACH;
        for (Landmarks.Site s : map.landmarks().all()) {
            if (s.kind != Landmarks.Kind.MARKET || s.owner == null || !s.owner.isLord() || s.owner == band.faction
                    || diplomacy.atPeace(band.faction, s.owner) || watched(s, mine)) {
                continue;
            }
            // The one he set out for, as long as it will do.
            float d = s == raiding ? 0f : s.distanceTo(band.x(), band.z());
            if (d < bestD) {
                bestD = d;
                best = s;
            }
        }
        if (best == null || raiding != null && day - raidSince > RAID_DAYS) {
            if (raiding != null) {
                // Sacked, guarded after all, or not to be reached: home, and no more of it for a while.
                raiding = null;
                nextRaid = day + RAID_REST;
                band.posture = Warband.Posture.NEUTRAL;
            }
            return false;
        }
        if (raiding == null) {
            raidSince = day;
        }
        raiding = best;
        campSite = null;
        band.posture = Warband.Posture.AGGRESSIVE;
        if (!band.headingFor(best.x, best.z)) {
            band.orderMove(best.x, best.z);
        }
        wayRound(best.x, best.z, mine);
        return true;
    }

    /** Day before which he plans no other raid on a trade house. */
    private double nextTorch;
    private static final double TORCH_REST = 30, FIRST_TORCH = 40;
    private static final float TORCH_CHANCE = 0.35f, TORCH_REACH = 130f;

    /**
     * An enemy lord's smithy arms his men and his granary feeds them. A
     * village too strong to take can still be hurt: in, fire to the roof of
     * its trade house, and out before its lord comes. A smithy first, and
     * one working to order before any other.
     */
    private boolean raidHall(double day, float mine) {
        Settlement now = band.targetVillage();
        if (now != null && band.raiding(now)) {
            if (!watched(now.x, now.z, now.owner, mine)) {
                return true;
            }
            // Their lord is there after all.
            band.endRaid();
            return true;
        }
        if (day < nextTorch || day < FIRST_TORCH || winter || band.strength() < 5 || now != null
                || band.condition() < 0.6f || rng.nextFloat() > TORCH_CHANCE) {
            return false;
        }
        Settlement best = null;
        float bestScore = 0f;
        for (Settlement s : settlements.all()) {
            Settlement.House h = s.hall();
            if (!s.owner.isLord() || s.owner == band.faction || diplomacy.atPeace(band.faction, s.owner) || !s.reachable
                    || h == null || !s.keeps(h.trade) || s.population() == 0 || s.sickDays > 0f
                    || watched(s.x, s.z, s.owner, mine) || s.defenders() > band.strength() * 1.5f) {
                continue;
            }
            float d = band.captain.distanceTo(s.x, s.z);
            float score = (h.trade == Settlement.Craft.MINING ? 2f : 1f) * (s.orderLeft > 0 ? 1.6f : 1f)
                    * (1f + 0.5f * s.prosperity) * (1f - d / TORCH_REACH);
            if (score > bestScore) {
                bestScore = score;
                best = s;
            }
        }
        if (best == null || !band.orderRaid(best)) {
            return false;
        }
        campSite = null;
        nextTorch = day + TORCH_REST;
        return true;
    }

    private boolean watched(Landmarks.Site s, float mine) {
        return watched(s.x, s.z, s.owner, mine);
    }

    private boolean watched(float x, float z, Faction owner, float mine) {
        float guard = 0f;
        for (Warband b : bands) {
            if (b.alive() && b.faction == owner && b.captain.distanceTo(x, z) < WATCHED) {
                guard += b.might();
            }
        }
        return guard > mine * 0.7f;
    }

    private boolean robPedlar() {
        if (!Pedlars.hungry(band) || band.lieutenant) {
            return false;
        }
        Pedlars.Pedlar p = null;
        float best = winter ? 40f : 80f;
        for (Pedlars.Pedlar q : settlements.pedlars().all()) {
            float d = band.captain.distanceTo(q);
            if (Pedlars.easyPrey(q) && d < best) {
                best = d;
                p = q;
            }
        }
        if (p == null) {
            return false;
        }
        band.orderMove(p.x, p.z);
        return true;
    }

    /** The nearest army of a side he is at war with, or null. */
    private Warband nearestHostile() {
        Warband best = null;
        float bestD = Float.MAX_VALUE;
        for (Warband b : bands) {
            if (b.faction == band.faction || !b.alive() || !b.captain.alive()
                    || diplomacy.atPeace(band.faction, b.faction)) {
                continue;
            }
            float d = band.captain.distanceTo(b.captain);
            // A band lying up in close wood goes unnoticed until it is near
            // - or fighting.
            BattleMap map = band.map();
            if (map != null && d > 30f && b.captain.target == null
                    && Concealment.inHiding(map, b.captain)) {
                continue;
            }
            if (d < bestD) {
                bestD = d;
                best = b;
            }
        }
        return best;
    }

    // ----------------------------------------------------------------- boats

    /** True when hulls can be had: in his villages' sheds, for sale, or to order. */
    private boolean boatsObtainable() {
        for (Settlement s : settlements.all()) {
            if (!s.reachable) {
                continue;
            }
            if (s.owner == band.faction && (s.boats > 0 || s.hasShore())) {
                return true;
            }
            if (s.owner != band.faction && settlements.friendly(band.faction, s.owner)
                    && (s.boats > 0 || (s.hasShore() && s.wood >= Settlement.HULL_WOOD))
                    && band.food >= Warband.BOAT_PRICE * 2) {
                return true;
            }
        }
        return false;
    }

    /** Asks his nearest shore village for the hulls the band lacks. */
    private void orderHulls() {
        int missing = band.boatsNeeded() - band.boats;
        if (missing <= 0) {
            return;
        }
        Settlement yard = null;
        float bestD = Float.MAX_VALUE;
        int ordered = 0;
        for (Settlement s : settlements.all()) {
            if (s.owner == band.faction && s.reachable && s.hasShore()) {
                ordered += s.boatOrders + s.boats;
                float d = band.captain.distanceTo(s.x, s.z);
                if (d < bestD) {
                    bestD = d;
                    yard = s;
                }
            }
        }
        if (yard != null && ordered < missing) {
            yard.boatOrders += missing - ordered;
        }
        // Hulls already built in one of his villages he picks up in passing.
        Settlement here = band.villageInReach(settlements);
        if (here != null && here.owner == band.faction) {
            band.takeBoats(here);
        }
    }

    /**
     * Gathers a fleet: the hulls lying in his own villages first, then any a
     * friendly village will sell, and failing both he has his shore villages
     * build them and waits nearby while they do.
     */
    private void fetchBoats() {
        Settlement here = band.villageInReach(settlements);
        if (here != null && here.owner == band.faction) {
            band.takeBoats(here);
        } else if (here != null && band.canTrade(here)) {
            while (band.boats < band.boatsNeeded() && band.food >= Warband.BOAT_PRICE + 10f
                    && band.buyBoat(here)) {
                // one hull per purchase
            }
        }
        if (band.canSail()) {
            return;
        }
        int missing = band.boatsNeeded() - band.boats;
        Settlement best = null;
        float bestD = Float.MAX_VALUE;
        for (Settlement s : settlements.all()) {
            if (!s.reachable || s == here) {
                continue;
            }
            boolean own = s.owner == band.faction && s.boats > 0;
            boolean sale = s.owner != band.faction && settlements.friendly(band.faction, s.owner)
                    && (s.boats > 0 || (s.hasShore() && s.wood >= Settlement.HULL_WOOD))
                    && band.food >= Warband.BOAT_PRICE + 10f;
            if (!own && !sale) {
                continue;
            }
            float d = band.captain.distanceTo(s.x, s.z) * (own ? 1f : 1.3f);
            if (d < bestD) {
                bestD = d;
                best = s;
            }
        }
        if (best != null) {
            moveTo(best);
            return;
        }
        // Nothing to take or buy: order hulls from his nearest shore village
        // and wait there for them.
        Settlement yard = null;
        bestD = Float.MAX_VALUE;
        for (Settlement s : settlements.all()) {
            if (s.owner == band.faction && s.reachable && s.hasShore()) {
                float d = band.captain.distanceTo(s.x, s.z);
                if (d < bestD) {
                    bestD = d;
                    yard = s;
                }
            }
        }
        if (yard == null) {
            return;
        }
        yard.boatOrders = Math.max(yard.boatOrders, missing);
        if (band.villageInReach(settlements) != yard) {
            moveTo(yard);
        } else if (!band.isCamped()) {
            band.pitchCamp();
        }
    }

    /** Distance from a point to the nearest army of a side. */
    private float nearestArmyOf(Faction f, float x, float z) {
        float best = Float.MAX_VALUE;
        for (Warband b : bands) {
            if (b.faction == f && b.alive()) {
                best = Math.min(best, b.captain.distanceTo(x, z));
            }
        }
        return best;
    }

    /** All the armies of one side together. */
    /**
     * How hard a village is to take, in men: those who would stand, a half
     * more for each of them with a weapon from the village's stores to hand,
     * and up to four fifths more again behind a finished palisade, where a
     * defender is hard to reach. A walled, armed village is not the same
     * prize as an open one with the same number of men.
     */
    static float defence(Settlement s) {
        int men = s.defenders();
        float armed = Math.min(men, s.armsCount());
        return (men + 0.5f * armed) * (1f + 0.8f * s.palisade);
    }

    private float sideMight(Faction f) {
        float m = 0f;
        for (Warband b : bands) {
            if (b.faction == f && b.alive()) {
                m += b.might();
            }
        }
        return m;
    }

    /** Every band in the region, to see where friends are and what they do. */
    private java.util.List<Warband> bands = java.util.Collections.emptyList();

    public void setBands(java.util.List<Warband> bands) {
        this.bands = bands;
    }

    /** A friendly band in a fight close enough to reach; null if none. */
    /** Where this rival lies in wait for an attacker, or null. */
    private float[] ambushAt;

    private boolean ambush(float mine) {
        for (Settlement s : settlements.all()) {
            if (s.owner != band.faction) {
                continue;
            }
            Warband foe = null;
            for (Warband b : bands) {
                if (b.alive() && b.faction != band.faction && b.faction.isLord()
                        && !diplomacy.atPeace(band.faction, b.faction)
                        && (b.targetVillage() == s || s.attacker == b)
                        && b.captain.distanceTo(s.x, s.z) < 90f) {
                    foe = b;
                }
            }
            if (foe == null || mine < foe.might() * 0.35f || mine >= foe.might() * 0.8f
                    || band.captain.distanceTo(s.x, s.z) > 130f) {
                continue;
            }
            // Off to the side of the line the enemy comes in on.
            float ax = s.x - foe.x(), az = s.z - foe.z();
            float len = (float) Math.max(1e-3, Math.hypot(ax, az));
            // Off to whichever side of the line has the thicker wood to
            // hide in - the cover is the whole of an ambush.
            float side = (band.rank() & 1) == 0 ? 1f : -1f;
            float px = s.x + (-az / len) * side * (s.radius + 14f);
            float pz = s.z + (ax / len) * side * (s.radius + 14f);
            BattleMap map = band.map();
            if (map != null && ambushAt == null) {
                float bestCover = Concealment.cover(map, px, pz) + 0.05f;
                for (int k = 0; k < 2; k++) {
                    float sd = k == 0 ? 1f : -1f;
                    for (float r = s.radius + 10f; r <= s.radius + 26f; r += 8f) {
                        for (float back = -8f; back <= 8f; back += 8f) {
                            float cx = s.x + (-az / len) * sd * r - ax / len * back;
                            float cz = s.z + (ax / len) * sd * r - az / len * back;
                            if (map.isWater(Math.round(cx), Math.round(cz))) {
                                continue;
                            }
                            float c = Concealment.cover(map, cx, cz);
                            if (c > bestCover) {
                                bestCover = c;
                                px = cx;
                                pz = cz;
                            }
                        }
                    }
                }
            } else if (ambushAt != null) {
                px = ambushAt[0];
                pz = ambushAt[1];
            }
            if (ambushAt == null || Math.hypot(ambushAt[0] - px, ambushAt[1] - pz) > 10f) {
                ambushAt = new float[]{px, pz};
                campSite = null;
                band.orderMove(px, pz);
                return true;
            }
            boolean busy = s.attacker == foe || foe.captain.distanceTo(s.x, s.z) < s.radius + 6f;
            if (busy || foe.captain.distanceTo(band.captain) < 16f) {
                ambushAt = null;
                attack(foe);
            } else if (band.captain.distanceTo(px, pz) < 5f && !band.holding) {
                // In position: hold still, no fire to give him away.
                band.orderHold();
            }
            return true;
        }
        ambushAt = null;
        return false;
    }

    /**
     * Another band of his side is marching on an enemy army: he closes from
     * the far side of the enemy, then strikes, so the two arrive together
     * from two directions.
     */
    private boolean pincer(float mine) {
        if (band.condition() < 0.5f) {
            return false;
        }
        for (Warband f : bands) {
            if (f == band || f.faction != band.faction || !f.alive()) {
                continue;
            }
            Warband foe = f.enemy();
            if (foe == null || !foe.alive() || diplomacy.atPeace(band.faction, foe.faction)
                    || band.captain.distanceTo(foe.captain) > 170f) {
                continue;
            }
            if (foe.captain.distanceTo(f.captain) < 25f || band.captain.distanceTo(foe.captain) < 25f) {
                // The fight is joined: straight in.
                attack(foe);
                return true;
            }
            // Round to the side of the enemy away from the friend.
            float dx = foe.x() - f.x(), dz = foe.z() - f.z();
            float len = (float) Math.max(1e-3, Math.hypot(dx, dz));
            float px = foe.x() + dx / len * 22f, pz = foe.z() + dz / len * 22f;
            campSite = null;
            if (band.captain.distanceTo(px, pz) > 8f) {
                band.orderMove(px, pz);
            } else {
                attack(foe);
            }
            return true;
        }
        return false;
    }

    private Warband allyInTrouble() {
        Warband best = null;
        float bestD = 130f;
        for (Warband f : bands) {
            if (f == band || f.faction != band.faction || !f.alive() || f.captain.target == null) {
                continue;
            }
            Warband foe = null;
            Unit t = f.captain.target;
            if (t instanceof Warband.Captain) {
                foe = ((Warband.Captain) t).band;
            } else if (t instanceof Warband.Soldier) {
                foe = ((Warband.Soldier) t).band;
            }
            if (foe == null || foe.faction == band.faction) {
                continue;
            }
            float d = band.captain.distanceTo(f.captain);
            if (d < bestD) {
                bestD = d;
                best = foe;
            }
        }
        return best;
    }

    /** True when another band of his side is already sent against it. */
    private boolean claimedByFriend(Settlement s) {
        for (Warband f : bands) {
            if (f != band && f.faction == band.faction && f.alive() && f.targetVillage() == s) {
                return true;
            }
        }
        return false;
    }
    private int want;

    /** Marches to open ground a little outside a village, to camp there. */
    // ------------------------------------------------------- crossings

    /** The crossing he is holding, as its own-bank point; null when none. */
    private transient float[] heldBank;

    private boolean holdCrossing(Warband threat, float mine, float theirs) {
        BattleMap map = band.map();
        if (threat == null || map == null || theirs < mine * 0.9f || mine < theirs * 0.35f
                || band.captain.distanceTo(threat.captain) > 130f) {
            if (heldBank != null) {
                heldBank = null;
                band.holding = false;
            }
            return false;
        }
        java.util.List<float[]> crossings = new java.util.ArrayList<>(map.allFords());
        crossings.addAll(map.bridges());
        float[] best = null;
        float[] way = null;
        float bestD = Float.MAX_VALUE;
        for (Settlement s : settlements.all()) {
            if (s.owner != band.faction) {
                continue;
            }
            float tv = (float) Math.hypot(threat.x() - s.x, threat.z() - s.z);
            for (float[] c : crossings) {
                float cv = (float) Math.hypot(c[0] - s.x, c[1] - s.z);
                float tc = (float) Math.hypot(threat.x() - c[0], threat.z() - c[1]);
                // The crossing has to lie between the enemy and the village,
                // and close enough to both to be the way he would come.
                if (cv > 90f || tc > 100f || cv >= tv || tc >= tv
                        || !map.riverBetween(threat.x(), threat.z(), s.x, s.z)) {
                    continue;
                }
                float nx = (s.x - c[0]) / cv, nz = (s.z - c[1]) / cv;
                float bx = c[0] + nx * 6f, bz = c[1] + nz * 6f;
                if (map.isWater(Math.round(bx), Math.round(bz))) {
                    continue;
                }
                if (tc < bestD) {
                    bestD = tc;
                    best = new float[]{bx, bz};
                    way = c;
                }
            }
        }
        if (best == null) {
            if (heldBank != null) {
                heldBank = null;
                band.holding = false;
            }
            return false;
        }
        campSite = null;
        if (band.guarding() == way && (band.barring() || band.order() == Warband.Order.MOVE)) {
            // On his way to the bank, or standing in line on it already.
            heldBank = best;
            return true;
        }
        if (!map.riverBetween(band.x(), band.z(), best[0], best[1]) && band.orderGuard(way)) {
            heldBank = best;
            return true;
        }
        if (band.captain.distanceTo(best[0], best[1]) < 3f) {
            if (!band.holding) {
                band.orderHold();
            }
        } else if (heldBank == null || Math.hypot(heldBank[0] - best[0], heldBank[1] - best[1]) > 1f
                || band.order() != Warband.Order.MOVE) {
            band.orderMove(best[0], best[1]);
        }
        heldBank = best;
        return true;
    }

    /** The enemy nearest to one of his villages of those bound for it, or null. */
    private Warband marchingOn(Settlement s) {
        Warband best = null;
        for (Warband b : bands) {
            if (b.alive() && b.targetVillage() == s && b.faction != band.faction
                    && (best == null || b.captain.distanceTo(s.x, s.z) < best.captain.distanceTo(s.x, s.z))) {
                best = b;
            }
        }
        return best;
    }

    /** The beacon he is out to pull down, and since when. */
    private transient Landmarks.Site silencing;
    private transient double silencingSince;
    /** Days he gives it before he marches on the village regardless. */
    private static final double SILENCE_DAYS = 9;

    /**
     * A lord's village under a beacon standing ready is warned long before he
     * gets there. When the hill is not far out of his way he goes there
     * first, without show of arms, and pulls the pyre apart.
     *
     * @return true while he is about it
     */
    private boolean silence(Settlement prey, double day) {
        BattleMap map = band.map();
        Landmarks.Site b = map == null || !prey.owner.isLord() ? null : map.landmarks().guarding(prey);
        if (b == null) {
            return false;
        }
        float out = b.distanceTo(band.x(), band.z());
        float direct = band.captain.distanceTo(prey.x, prey.z);
        if (b != silencing) {
            if (out + b.distanceTo(prey.x, prey.z) > direct + 70f || out > 160f) {
                return false;
            }
            silencing = b;
            silencingSince = day;
        }
        if (day - silencingSince > SILENCE_DAYS) {
            return false;
        }
        band.posture = Warband.Posture.NEUTRAL;
        if (band.order() != Warband.Order.MOVE || !band.headingFor(b.x, b.z)) {
            band.orderMove(b.x, b.z);
        }
        return true;
    }

    private transient Landmarks.Site heldRuin;

    /** Sets fire to a bridge for a band; given by the region. */
    private transient java.util.function.Function<Warband, float[]> burner;

    public void setBurner(java.util.function.Function<Warband, float[]> burner) {
        this.burner = burner;
    }

    /**
     * Over a bridge with the enemy on his heels: he fires it behind him, and
     * the river does the rest.
     */
    private void burnBehind(Warband threat) {
        BattleMap map = band.map();
        if (burner == null || map == null || threat == null || !threat.alive()) {
            return;
        }
        float[] bridge = map.bridgeNear(band.x(), band.z(), 6f);
        if (bridge != null && band.captain.distanceTo(threat.captain) < 70f
                && map.riverBetween(band.x(), band.z(), threat.x(), threat.z())) {
            burner.apply(band);
        }
    }

    private boolean seizeFort() {
        BattleMap map = band.map();
        if (map == null || band.strength() < 4) {
            return false;
        }
        Landmarks.Site best = null;
        float bestD = 140f;
        for (Landmarks.Site site : map.landmarks().all()) {
            if (!site.fortified() || site.owner == band.faction
                    || diplomacy.atPeace(band.faction, site.owner)) {
                continue;
            }
            boolean manned = false;
            for (Warband b : bands) {
                if (b.alive() && b.faction == site.owner && b.captain.distanceTo(site.x, site.z) < 40f) {
                    manned = true;
                    break;
                }
            }
            float d = site.distanceTo(band.x(), band.z());
            if (!manned && d < bestD) {
                bestD = d;
                best = site;
            }
        }
        if (best == null) {
            return false;
        }
        campSite = null;
        if (bestD < 3f) {
            if (!band.isCamped()) {
                band.pitchCamp();
            }
        } else if (band.order() != Warband.Order.MOVE) {
            band.orderMove(best.x, best.z);
        }
        return true;
    }

    private boolean holdRuin(Warband threat, float mine, float theirs) {
        BattleMap map = band.map();
        Landmarks.Site fort = map == null || threat == null ? null
                : map.landmarks().near(Landmarks.Kind.RUIN, band.x(), band.z(), 70f);
        boolean worth = fort != null && theirs >= mine * 1.1f && mine >= theirs * 0.3f
                && band.captain.distanceTo(threat.captain) < 120f
                // He has to get there first.
                && fort.distanceTo(band.x(), band.z()) + 6f < fort.distanceTo(threat.x(), threat.z());
        if (!worth && heldRuin != null && fort == heldRuin && threat != null
                && theirs >= mine * 1.1f && fort.distanceTo(band.x(), band.z()) < Landmarks.RUIN_REACH) {
            // Already inside: he stays, whoever is closer now.
            worth = true;
        }
        if (!worth) {
            if (heldRuin != null) {
                heldRuin = null;
                band.holding = false;
            }
            return false;
        }
        campSite = null;
        if (band.captain.distanceTo(fort.x, fort.z) < 3f) {
            if (!band.holding) {
                band.orderHold();
            }
        } else if (heldRuin != fort || band.order() != Warband.Order.MOVE) {
            band.orderMove(fort.x, fort.z);
        }
        heldRuin = fort;
        return true;
    }

    // ------------------------------------------------------- the region

    /** The region's character and today's sky, given by the region each day. */
    private transient RegionTraits traits;
    private transient boolean downpour;

    public void setConditions(RegionTraits traits, boolean downpour) {
        this.traits = traits;
        this.downpour = downpour;
    }

    /**
     * What a lord who knows this land does that a stranger would not:
     * in outlaw country he rides out to meet a gang before it reaches his
     * villages; in wolf country he hunts the packs that prowl his flocks;
     * where winters are hard he is in quarters by a full larder before the
     * snow; in a wet land he does not lead a company of archers out into a
     * downpour.
     *
     * @return true when the region gave him something to do
     */
    private boolean regionSense(double day, float mine) {
        if (traits == null) {
            return false;
        }
        if (traits.has(RegionTraits.Trait.OUTLAWS) && bands != null) {
            for (Warband gang : bands) {
                if (gang.faction != Faction.BANDIT || !gang.alive() || gang.dissolved
                        || mine < gang.might() * 0.9f) {
                    continue;
                }
                for (Settlement s : settlements.all()) {
                    if (s.owner == band.faction && gang.captain.distanceTo(s.x, s.z) < s.radius + 60f) {
                        campSite = null;
                        attack(gang);
                        return true;
                    }
                }
            }
        }
        if (traits.has(RegionTraits.Trait.WOLVES) && fauna != null
                && band.food < (band.strength() + 1) * 4f && band.order() != Warband.Order.HUNT) {
            for (Fauna.Sheep w : fauna.sheep()) {
                if (!w.wolf || w.claimed || band.captain.distanceTo(w.x, w.z) > 70f) {
                    continue;
                }
                for (Settlement s : settlements.all()) {
                    if (s.owner == band.faction && Math.hypot(w.x - s.x, w.z - s.z) < s.radius + 50f) {
                        campSite = null;
                        band.orderHunt(w);
                        return true;
                    }
                }
            }
        }
        int dayOfYear = (int) (day % 160.0);
        if (traits.has(RegionTraits.Trait.HARSH) && dayOfYear >= 130 && dayOfYear < 140) {
            // The last days of autumn: into winter quarters by the best larder.
            Settlement larder = richestOwn();
            if (larder != null) {
                if (band.isCamped() && band.captain.distanceTo(larder.x, larder.z) < larder.radius + 25f) {
                    return true;
                }
                if (campSite == null) {
                    goCamp(larder);
                } else if (band.arrived() || band.order() == Warband.Order.CAMP) {
                    band.pitchCamp();
                }
                return true;
            }
        }
        if (downpour && archerShare() > 0.4f && band.targetVillage() == null && band.enemy() == null) {
            // Bowstrings soak and arrows fly short: he waits it out.
            if (!band.isCamped()) {
                band.pitchCamp();
            }
            return true;
        }
        return false;
    }

    private float archerShare() {
        int bows = 0, men = 0;
        for (Warband.Soldier s : band.soldiers()) {
            if (s.deserted || !s.alive()) {
                continue;
            }
            men++;
            if (s.weapon == Settlement.Weapon.BOW) {
                bows++;
            }
        }
        return men == 0 ? 0f : bows / (float) men;
    }

    private void goCamp(Settlement s) {
        // A fort of his own within reach is the best camp there is.
        BattleMap map = band.map();
        Landmarks.Site fort = map == null ? null : map.landmarks().fortOf(band.faction, s.x, s.z, 100f);
        if (fort != null) {
            campSite = new float[]{fort.x, fort.z};
            band.orderMove(fort.x, fort.z);
            return;
        }
        float away = player != null && player.alive()
                ? (float) Math.atan2(s.z - player.z(), s.x - player.x())
                : rng.nextFloat() * (float) Math.PI * 2f;
        for (int i = 0; i < 12; i++) {
            float a = away + (rng.nextFloat() - 0.5f) * (0.6f + i * 0.35f);
            float r = s.radius + 12f + rng.nextFloat() * 6f;
            float tx = s.x + (float) Math.cos(a) * r, tz = s.z + (float) Math.sin(a) * r;
            if (Unit.passable(settlements.map(), tx, tz, false) && free(tx, tz)) {
                campSite = new float[]{tx, tz};
                band.orderMove(tx, tz);
                return;
            }
        }
        band.pitchCamp();
    }

    /** Clear of every village, so a camp is never pitched on a square. */
    private boolean free(float x, float z) {
        for (Settlement s : settlements.all()) {
            if (Math.hypot(s.x - x, s.z - z) < s.radius + 6f) {
                return false;
            }
        }
        return true;
    }

    private Settlement nearestOwn(float fromX, float fromZ) {
        Settlement best = null;
        float bestD = Float.MAX_VALUE;
        for (Settlement s : settlements.all()) {
            if (s.owner != band.faction) {
                continue;
            }
            float d = (s.x - fromX) * (s.x - fromX) + (s.z - fromZ) * (s.z - fromZ);
            if (d < bestD) {
                bestD = d;
                best = s;
            }
        }
        return best;
    }

    private void attack(Warband target) {
        if (band.enemy() != target) {
            band.posture = Warband.Posture.NEUTRAL;
            band.orderAttack(target);
        }
        wayRound(target.x(), target.z(), band.might());
    }

    /** A village he gave up on because the way to it was held, and until when. */
    private transient Settlement barred;
    private transient double barredUntil;
    private static final double BARRED_DAYS = 6;
    /** This much stronger than the guard, he forces the crossing. */
    private static final float STORM = 1.7f;

    /**
     * Before he puts his men into a river under spears he looks for another
     * way over: a second ford, a bridge downstream. If there is one not too
     * far off he takes it, and the men waiting on the bank find him behind
     * them.
     *
     * @return false when the way is held, there is no other, and he is not
     *         strong enough to force it
     */
    private boolean wayRound(float tx, float tz, float mine) {
        BattleMap map = band.map();
        Pathfinder paths = band.pathfinder();
        if (map == null || paths == null || map.riverCount() == 0 || band.canSail()) {
            return true;
        }
        java.util.List<float[]> way = paths.route(band.x(), band.z(), tx, tz);
        float[] c = Crossings.on(map, band.x(), band.z(), way);
        Warband guard = c == null ? null : Crossings.guard(c, band, bands, diplomacy::atPeace);
        if (guard == null || mine >= guard.might() * STORM) {
            band.goRound(null);
            return true;
        }
        java.util.List<float[]> other = paths.route(band.x(), band.z(), tx, tz, c);
        float[] over = Crossings.on(map, band.x(), band.z(), other);
        float far = Pathfinder.length(band.x(), band.z(), other);
        if (over == c || far > Pathfinder.length(band.x(), band.z(), way) * 2.5f + 90f || !reaches(other, tx, tz)) {
            band.goRound(null);
            return false;
        }
        band.goRound(c);
        return true;
    }

    private boolean reaches(java.util.List<float[]> way, float x, float z) {
        float[] end = way.isEmpty() ? new float[]{band.x(), band.z()} : way.get(way.size() - 1);
        return Math.hypot(end[0] - x, end[1] - z) < 12f;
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

    private transient Fauna fauna;

    /** The region's animals, for a hungry rival to hunt. */
    void setFauna(Fauna fauna) {
        this.fauna = fauna;
    }

    /** The best animal within a short ride: a deer feeds more than a sheep. */
    private Fauna.Sheep nearestGame() {
        if (fauna == null) {
            return null;
        }
        Fauna.Sheep best = null;
        float bestScore = Float.MAX_VALUE;
        for (Fauna.Sheep a : fauna.sheep()) {
            if (a.wolf || a.claimed) {
                continue;
            }
            float d = band.captain.distanceTo(a.x, a.z);
            if (d > 90f) {
                continue;
            }
            float score = d / (a.deer ? 1.8f : 1f);
            if (score < bestScore) {
                bestScore = score;
                best = a;
            }
        }
        return best;
    }

    private Settlement richestOwn() {
        Settlement best = null;
        for (Settlement s : settlements.all()) {
            // A larder with fever in the village is no place to quarter men.
            if (s.owner == band.faction && s.sickDays <= 0f && (best == null || s.food > best.food)) {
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
