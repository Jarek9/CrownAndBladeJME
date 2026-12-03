package com.crownandblade.world;

import java.util.ArrayList;
import java.util.List;

/**
 * What work leaves on the ground: stumps where trees were felled, bones where
 * sheep were taken.
 *
 * These are not decoration. A ring of stumps around a village is a readable
 * record of how long it has stood and how hard it has worked its land, and a
 * scatter of bones marks where a flock was hunted out. Both are information the
 * player gets for free, without a single number on screen.
 *
 * They decay. A stump that lasted forever would turn every mature region into a
 * graveyard of them, and the woods would never look like woods again.
 */
public final class Remnants implements java.io.Serializable {
    private static final long serialVersionUID = 1L;


    public enum Kind {
        STUMP, BONES
    }

    public static final class Remnant implements java.io.Serializable {
        private static final long serialVersionUID = 1L;


        public float x, z;
        public Kind kind;
        public float bornDay;
        public float lifespan;
        public byte variant;
    }

    /**
     * Ceiling on remnants; the oldest is dropped when it is reached.
     */
    private static final int MAX = 700;

    /**
     * Something worth picking up: a weapon dropped by the fallen, a load a
     * dead worker was carrying, the stores of a band whose captain died.
     * It lies where it fell until somebody walks over it, or rots away.
     */
    public static final class Loot implements java.io.Serializable {
        private static final long serialVersionUID = 1L;


        public enum Kind {
            SWORD, SPEAR, BOW, FOOD, WOOD
        }

        public final Kind kind;
        public final float x, z;
        public float amount;
        public float ageDays;
        public final int facing;
        /** A villager sent to fetch it, so two do not go. */
        public Settlement.Villager fetcher;

        Loot(Kind kind, float x, float z, float amount, int facing) {
            this.kind = kind;
            this.x = x;
            this.z = z;
            this.amount = amount;
            this.facing = facing;
        }

        public Settlement.Weapon weapon() {
            switch (kind) {
                case SWORD:
                    return Settlement.Weapon.SWORD;
                case SPEAR:
                    return Settlement.Weapon.SPEAR;
                case BOW:
                    return Settlement.Weapon.BOW;
                default:
                    return null;
            }
        }

        public static Kind of(Settlement.Weapon w) {
            switch (w) {
                case SWORD:
                    return Kind.SWORD;
                case SPEAR:
                    return Kind.SPEAR;
                case BOW:
                default:
                    return Kind.BOW;
            }
        }
    }

    /** Game days before food spoils and iron rusts into the grass. */
    public static final float LOOT_DAYS = 30f;

    private final List<Loot> loot = new ArrayList<>();

    public List<Loot> loot() {
        return loot;
    }

    public void drop(Loot.Kind kind, float x, float z, float amount) {
        if (amount <= 0.05f) {
            return;
        }
        // Scattered a little, so a heap of fallen is not one pixel of iron.
        float jx = ((nextVariant * 37) % 11 - 5) * 0.12f;
        float jz = ((nextVariant * 53) % 11 - 5) * 0.12f;
        loot.add(new Loot(kind, x + jx, z + jz, amount, nextVariant++ & 7));
    }

    /** Ages the loot by a game day's worth and clears what has rotted. */
    public void ageLoot(float gameDays) {
        for (int i = loot.size() - 1; i >= 0; i--) {
            Loot l = loot.get(i);
            l.ageDays += gameDays;
            if (l.ageDays > LOOT_DAYS) {
                loot.remove(i);
            }
        }
    }

    private final List<Remnant> remnants = new ArrayList<>();
    private int revision;
    private int nextVariant;

    public List<Remnant> all() {
        return remnants;
    }

    public int revision() {
        return revision;
    }

    public void add(Kind kind, float x, float z, double day) {
        Remnant r = new Remnant();
        r.kind = kind;
        r.x = x;
        r.z = z;
        r.bornDay = (float) day;
        // Bone weathers away faster than a stump rots.
        // Variation must come from the wrapped variant, not from the running
        // counter: with the counter the hundredth carcass outlived the first
        // by three hundred days and the field never cleared.
        byte form = (byte) (nextVariant++ & 3);
        r.lifespan = kind == Kind.STUMP ? 220f + form * 12f : 55f + form * 6f;
        r.variant = form;
        remnants.add(r);
        if (remnants.size() > MAX) {
            remnants.remove(0);
        }
        revision++;
    }

    /**
     * Drops what has rotted away; call once per game day.
     */
    public void simulate(double day) {
        for (int i = remnants.size() - 1; i >= 0; i--) {
            Remnant r = remnants.get(i);
            if (day - r.bornDay >= r.lifespan) {
                remnants.set(i, remnants.get(remnants.size() - 1));
                remnants.remove(remnants.size() - 1);
                revision++;
            }
        }
    }

    /**
     * 1 when fresh, fading to 0 at the end of life - drives how it is drawn.
     */
    public float freshness(Remnant r, double day) {
        float age = (float) (day - r.bornDay);
        return Math.max(0f, Math.min(1f, 1f - age / r.lifespan));
    }
}
