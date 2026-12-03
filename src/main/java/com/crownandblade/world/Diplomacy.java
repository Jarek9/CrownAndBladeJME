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
public final class Diplomacy {

    /** Game days a truce lasts. */
    public static final float TRUCE_DAYS = 25f;

    /** Game days between birds; a flood of offers is not diplomacy. */
    public static final float PIGEON_COOLDOWN = 3f;

    /** Food tied to the bird's leg when the sender can spare it. */
    public static final float TRIBUTE = 20f;

    public enum Outcome {
        ACCEPTED, REFUSED, BROKEN, EXPIRED, OFFERED, LAPSED
    }

    public static final class Pigeon {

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
    }

    private final List<Pigeon> pigeons = new ArrayList<>();
    private final List<Outcome> news = new ArrayList<>();
    private float truceDays;
    private float cooldown;

    public List<Pigeon> pigeons() {
        return pigeons;
    }

    /** True while the player and the rivals are not at war. */
    public boolean atPeace() {
        return truceDays > 0f;
    }

    public float truceLeft() {
        return truceDays;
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

    /** The player ordered an attack on the rivals: whatever peace there was is over. */
    public void breakTruce() {
        if (truceDays > 0f) {
            truceDays = 0f;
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
        if (truceDays > 0f) {
            truceDays -= gameDays;
            if (truceDays <= 0f) {
                truceDays = 0f;
                news.add(Outcome.EXPIRED);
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
        if (accept) {
            p.to.food += p.tribute;
            truceDays = TRUCE_DAYS;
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
        if (offerFrom != null || atPeace() || offerCooldown > 0f || !pigeons.isEmpty()) {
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
            truceDays = TRUCE_DAYS;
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
