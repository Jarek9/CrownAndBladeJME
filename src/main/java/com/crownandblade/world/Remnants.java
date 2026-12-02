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
public final class Remnants {

    public enum Kind {
        STUMP, BONES
    }

    public static final class Remnant {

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
