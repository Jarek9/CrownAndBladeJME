package com.crownandblade.world;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Carrier pigeons and the truces they carry.
 *
 * A captain may send a bird to his rival offering peace, with a tribute of
 * food tied to its leg if he can spare it. The rival weighs the offer against
 * the armies: a warlord who is plainly winning has no use for peace, one who
 * is not takes the breathing space. A truce holds both sides off each other's
 * men and villages for a season's worth of days - and the player can break it
 * at any time by ordering an attack, at the cost of the tribute and the trust.
 */
public final class Diplomacy implements java.io.Serializable {
    private static final long serialVersionUID = 1L;


    /** Game days a truce lasts. */
    public static final float TRUCE_DAYS = 25f;

    /** Game days between birds; a flood of offers is not diplomacy. */
    public static final float PIGEON_COOLDOWN = 3f;

    /** Food tied to the bird's leg when the sender can spare it. */
    public static final float TRIBUTE = 20f;

    public enum Outcome {
        ACCEPTED, REFUSED, BROKEN, EXPIRED, OFFERED, LAPSED
    }

    public static final class Pigeon implements java.io.Serializable {
        private static final long serialVersionUID = 1L;


        public float x0, z0, x1, z1;
        public float age;
        public final float duration;
        final Warband from, to;
        final float tribute;

        Pigeon(Warband from, Warband to, float tribute) {
            this.from = from;
            this.to = to;
            this.tribute = tribute;
            x0 = from.x();
            z0 = from.z();
            x1 = to.x();
            z1 = to.z();
            float d = (float) Math.sqrt((x1 - x0) * (x1 - x0) + (z1 - z0) * (z1 - z0));
            // A bird crosses the region in well under a day.
            duration = 0.12f + d / 900f;
        }

        public float progress() {
            return Math.min(1f, age / duration);
        }

        /** A bird carrying a lord's order to one of his own captains. */
        public static Pigeon courier(Warband from, Warband to) {
            return new Pigeon(from, to, 0f);
        }

        /**
         * Moves the bird on, homing on its captain wherever he has gone.
         *
         * @return true when it has landed
         */
        public boolean fly(float days, Warband target) {
            if (target.alive()) {
                x1 = target.x();
                z1 = target.z();
            }
            age += days;
            return age >= duration;
        }
    }

    private final List<Pigeon> pigeons = new ArrayList<>();
    private final List<Outcome> news = new ArrayList<>();
    /** Days of truce left between each pair of sides, by faction ordinal. */
    private final float[][] truce = new float[Faction.values().length][Faction.values().length];
    private float cooldown;

    /** A change between two rival houses, for the player's news. */
    public static final class Accord implements java.io.Serializable {
        private static final long serialVersionUID = 1L;

        public final Faction a, b;
        public final boolean peace;
        /** A truce made to stand together against the player. */
        public final boolean coalition;

        Accord(Faction a, Faction b, boolean peace) {
            this(a, b, peace, false);
        }

        Accord(Faction a, Faction b, boolean peace, boolean coalition) {
            this.a = a;
            this.b = b;
            this.peace = peace;
            this.coalition = coalition;
        }
    }

    private final List<Accord> accords = new ArrayList<>();

    /** Share of the land at which the houses unite against the player. */
    public static final float COALITION_ON = 0.4f;
    /** Below this share the alliance falls apart again. */
    public static final float COALITION_OFF = 0.28f;
    private boolean coalition;

    /** The rival houses stand together against the player. */
    public boolean coalition() {
        return coalition;
    }

    /** True while these two sides have a truce. Nobody makes peace with the unaligned. */
    public boolean atPeace(Faction a, Faction b) {
        return a != b && a.isLord() && b.isLord() && truce[a.ordinal()][b.ordinal()] > 0f;
    }

    /** Days of truce left between two sides. */
    public float truceLeft(Faction a, Faction b) {
        return truce[a.ordinal()][b.ordinal()];
    }

    private void setTruce(Faction a, Faction b, float days) {
        truce[a.ordinal()][b.ordinal()] = days;
        truce[b.ordinal()][a.ordinal()] = days;
    }

    /** Wars and truces between rival houses since the last call. */
    public List<Accord> drainAccords() {
        if (accords.isEmpty()) {
            return Collections.emptyList();
        }
        List<Accord> out = new ArrayList<>(accords);
        accords.clear();
        return out;
    }

    /**
     * Rival houses deal with each other once a day: a house losing a war
     * sues for peace, and the winner grants it if the war is costing him
     * too - or simply because a truce on one border frees his men for
     * another.
     */
    public void rivalsTalk(java.util.Random rng, float playerShare) {
        // A lord who holds too much of the land unites those he has not yet
        // beaten: the houses bury their quarrels while he is the bigger
        // danger, and fall out again once he is cut back down to size.
        int houses = 0;
        for (Faction f : Faction.RIVALS) {
            if (sideMight(f) > 0f) {
                houses++;
            }
        }
        if (!coalition && houses >= 2 && playerShare >= COALITION_ON) {
            coalition = true;
        } else if (coalition && (houses < 2 || playerShare < COALITION_OFF)) {
            coalition = false;
        }
        for (Faction a : Faction.RIVALS) {
            for (Faction b : Faction.RIVALS) {
                if (a.ordinal() >= b.ordinal() || atPeace(a, b)) {
                    continue;
                }
                float ma = sideMight(a), mb = sideMight(b);
                if (coalition && ma > 0f && mb > 0f && rng.nextFloat() < 0.2f) {
                    setTruce(a, b, TRUCE_DAYS * 1.5f);
                    accords.add(new Accord(a, b, true, true));
                    continue;
                }
                if (ma <= 0f || mb <= 0f || rng.nextFloat() > 0.03f) {
                    continue;
                }
                float weak = Math.min(ma, mb), strong = Math.max(ma, mb);
                if (weak >= strong * 0.55f || rng.nextFloat() < 0.3f) {
                    setTruce(a, b, TRUCE_DAYS * (0.8f + rng.nextFloat() * 0.8f));
                    accords.add(new Accord(a, b, true));
                }
            }
        }
    }

    public List<Pigeon> pigeons() {
        return pigeons;
    }

    /** True while the player has a truce with at least one house. */
    public boolean atPeace() {
        return truceLeft() > 0f;
    }

    /** Longest of the player's truces, in days. */
    public float truceLeft() {
        float m = 0f;
        for (Faction f : Faction.RIVALS) {
            m = Math.max(m, truce[Faction.PLAYER.ordinal()][f.ordinal()]);
        }
        return m;
    }

    public boolean canSend() {
        return cooldown <= 0f && pigeons.isEmpty();
    }

    /**
     * Sends a bird from one captain to another.
     *
     * @return false when a bird is already out or the last one was too recent
     */
    public boolean send(Warband from, Warband to) {
        if (!canSend() || to == null || !to.alive() || !from.alive()) {
            return false;
        }
        float tribute = from.food >= TRIBUTE * 2f ? TRIBUTE : 0f;
        from.food -= tribute;
        pigeons.add(new Pigeon(from, to, tribute));
        cooldown = PIGEON_COOLDOWN;
        return true;
    }

    /** The player ordered an attack on a house: whatever peace there was with it is over. */
    public void breakTruce(Faction with) {
        if (atPeace(Faction.PLAYER, with)) {
            setTruce(Faction.PLAYER, with, 0f);
            news.add(Outcome.BROKEN);
        }
    }

    public void advance(float gameDays) {
        cooldown = Math.max(0f, cooldown - gameDays);
        offerCooldown = Math.max(0f, offerCooldown - gameDays);
        if (offerFrom != null) {
            offerAge += gameDays;
            if (offerAge > OFFER_DAYS || !offerFrom.alive()) {
                offerFrom = null;
                offerCooldown = 8f;
                news.add(Outcome.LAPSED);
            }
        }
        int n = Faction.values().length;
        for (int i = 0; i < n; i++) {
            for (int j = i + 1; j < n; j++) {
                if (truce[i][j] <= 0f) {
                    continue;
                }
                float left = truce[i][j] - gameDays;
                if (left <= 0f) {
                    left = 0f;
                    Faction a = Faction.values()[i], b = Faction.values()[j];
                    if (a == Faction.PLAYER || b == Faction.PLAYER) {
                        news.add(Outcome.EXPIRED);
                    } else {
                        accords.add(new Accord(a, b, false));
                    }
                }
                truce[i][j] = left;
                truce[j][i] = left;
            }
        }
        for (int i = pigeons.size() - 1; i >= 0; i--) {
            Pigeon p = pigeons.get(i);
            if (p.to.alive()) {
                // The bird homes on the captain, wherever he has gone.
                p.x1 = p.to.x();
                p.z1 = p.to.z();
            }
            p.age += gameDays;
            if (p.age >= p.duration) {
                pigeons.remove(i);
                decide(p);
            }
        }
    }

    private void decide(Pigeon p) {
        if (!p.to.alive()) {
            news.add(Outcome.REFUSED);
            return;
        }
        float theirs = sideMight(p.from.faction);
        float mine = sideMight(p.to.faction);
        // A rival accepts when the sender is a match for him, or close to
        // one and paying for the privilege. He refuses when he is winning.
        boolean accept = theirs >= mine * 0.8f || (p.tribute > 0f && theirs >= mine * 0.5f);
        // Sworn to the alliance against him, a house will not make a
        // separate peace unless the player is plainly the stronger.
        if (coalition && p.from.faction == Faction.PLAYER) {
            accept = theirs >= mine * 1.3f;
        }
        if (accept) {
            p.to.food += p.tribute;
            setTruce(p.from.faction, p.to.faction, TRUCE_DAYS);
            news.add(Outcome.ACCEPTED);
        } else {
            // A refused tribute is not returned: it was eaten on the road.
            news.add(Outcome.REFUSED);
        }
    }

    private List<Warband> bands = Collections.emptyList();

    /** All bands in the region, so an offer is weighed side against side. */
    public void setBands(List<Warband> bands) {
        this.bands = bands;
    }

    private float sideMight(Faction f) {
        float m = 0f;
        for (Warband b : bands) {
            if (b.faction == f && b.alive() && !b.dissolved) {
                m += b.might();
            }
        }
        return m;
    }

    // ------------------------------------------------------------ offers

    /** A rival's offer waiting for the player's answer, or null. */
    private Warband offerFrom;
    private float offerAge;
    private float offerCooldown = 10f;

    /** Game days an offer waits for an answer before it lapses. */
    public static final float OFFER_DAYS = 3f;

    public Warband pendingOffer() {
        return offerFrom;
    }

    /**
     * A beaten rival asks for terms. He sends food with the bird; the player
     * keeps it only if he accepts.
     */
    public boolean rivalOffers(Warband rival) {
        if (offerFrom != null || atPeace(Faction.PLAYER, rival.faction) || offerCooldown > 0f
                || !pigeons.isEmpty()) {
            return false;
        }
        offerFrom = rival;
        offerAge = 0f;
        news.add(Outcome.OFFERED);
        return true;
    }

    /** The player's answer to a pending offer. */
    public void answer(boolean accept, Warband player) {
        if (offerFrom == null) {
            return;
        }
        if (accept) {
            float tribute = Math.min(TRIBUTE, offerFrom.food * 0.5f);
            offerFrom.food -= tribute;
            player.food += tribute;
            setTruce(Faction.PLAYER, offerFrom.faction, TRUCE_DAYS);
            news.add(Outcome.ACCEPTED);
        }
        offerFrom = null;
        offerCooldown = 12f;
    }

    public List<Outcome> drainNews() {
        if (news.isEmpty()) {
            return Collections.emptyList();
        }
        List<Outcome> out = new ArrayList<>(news);
        news.clear();
        return out;
    }
}
