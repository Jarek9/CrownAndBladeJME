package com.crownandblade.audio;

import com.crownandblade.world.Pedlars;
import com.crownandblade.world.Settlement;
import com.crownandblade.world.Settlements;
import com.crownandblade.world.Unit;
import com.crownandblade.world.Warband;

import java.util.List;

/**
 * The small sounds of whatever is seen close by: a foot set down on whatever
 * is under it, mail shifting on a soldier's back, a sack let go, a banner
 * slapping in the wind.
 *
 * They belong to the near view. From higher up only the loudest are left,
 * and from a height where nobody could tell one man from the next, none.
 */
public final class Foley {

    /** What somebody's feet are on. */
    public interface Floor {
        Ambience.Ground under(float x, float z);

        /** Planks rather than stone. */
        boolean planks(float x, float z);
    }

    /** Ticks of the eight of a stride from one foot coming down to the other. */
    private static final float STEP = 4f;
    /** Between these zooms the steps fade out. */
    private static final float CLOSE = 24f, FAR = 58f;
    private static final float FAINT = 0.12f;
    /** Least time between any two steps, in seconds: past that a crowd is one sound. */
    private static final float GAP = 0.085f;

    private static final Sfx.Cue[] CUES = Sfx.Cue.values();

    /** Seconds before each kind may be heard again. */
    private final float[] rest = new float[CUES.length];
    private final java.util.Random rng = new java.util.Random();
    private float gap, best;
    private Unit who;

    /**
     * @param close  how far the camera is out
     * @param marched a band whose march is heard as a whole already, or null
     * @param heard  what else was seen to make a sound: {cue, x, z, how loud}
     */
    public void update(float tpf, float close, Settlements settlements, List<Warband> bands, Warband marched,
                       List<float[]> heard, Floor floor, WorkSounds.Ear ear) {
        gap = Math.max(0f, gap - tpf);
        for (int i = 0; i < rest.length; i++) {
            rest[i] = Math.max(0f, rest[i] - tpf);
        }
        float nearness = nearness(close);
        others(heard, nearness, floor, ear);
        best = nearness <= 0f ? Float.MAX_VALUE : FAINT / nearness;
        who = null;
        for (Settlement s : settlements.all()) {
            for (Settlement.Villager v : s.villagers) {
                // The men in a boat, or on the bench of one, have no steps to be heard.
                step(v, v.hasBoat ? 0f : v.militia ? 1f : 0.75f, ear);
            }
        }
        for (Warband b : bands) {
            boolean alone = b != marched;
            for (Warband.Soldier s : b.soldiers()) {
                step(s, alone ? 1f : 0f, ear);
            }
            step(b.captain, alone && !b.captain.mounted() ? 1f : 0f, ear);
        }
        for (Pedlars.Pedlar p : settlements.pedlars().all()) {
            step(p, p.gone ? 0f : 0.75f, ear);
        }
        if (who == null || gap > 0f) {
            return;
        }
        float loud = Math.min(1f, best * nearness), side = ear.pan(who.x, who.z);
        Sfx.play(tread(who.x, who.z, floor), loud, side);
        gap = GAP;
        if (!(who instanceof Settlement.Villager) && !(who instanceof Pedlars.Pedlar) && rest[Sfx.Cue.MAIL.ordinal()] <= 0f) {
            Sfx.play(Sfx.Cue.MAIL, loud, side);
            rest[Sfx.Cue.MAIL.ordinal()] = 0.22f + 0.25f * rng.nextFloat();
        }
    }

    /** How much of what is small is heard with the camera so far out, 0..1. */
    public static float nearness(float close) {
        return Math.max(0f, Math.min(1f, (FAR - close) / (FAR - CLOSE)));
    }

    /** Heard from as far as the blows of a fight are. */
    private static boolean carries(Sfx.Cue cue) {
        return cue == Sfx.Cue.FALL || cue == Sfx.Cue.FALL_MAIL || cue == Sfx.Cue.ROLL
                || cue == Sfx.Cue.RAFTERS || cue == Sfx.Cue.COLLAPSE;
    }

    /** Watches his feet, and remembers him if he is the nearest to put one down just now. */
    private void step(Unit u, float weight, WorkSounds.Ear ear) {
        float before = u.trod, now = u.shownAct == Unit.Act.WALK ? u.shownTime : -1f;
        u.trod = now;
        // With the days flying by there are no single steps to be told apart.
        if (weight <= 0f || !stepped(before, now) || u.hidden || !u.alive()) {
            return;
        }
        float near = ear.near(u.x, u.z) * weight;
        if (near > best) {
            best = near;
            who = u;
        }
    }

    /** Whether a foot came down between these two moments of a walk; negative for not walking. */
    static boolean stepped(float before, float now) {
        return before >= 0f && now > before && now - before < STEP && Math.floor(before / STEP) != Math.floor(now / STEP);
    }

    static Sfx.Cue tread(float x, float z, Floor floor) {
        if (floor.planks(x, z)) {
            return Sfx.Cue.STEP_WOOD;
        }
        switch (floor.under(x, z)) {
            case STONE:
                return Sfx.Cue.STEP_STONE;
            case SNOW:
                return Sfx.Cue.STEP_SNOW;
            case MUD:
                return Sfx.Cue.STEP_MUD;
            case WATER:
                return Sfx.Cue.STEP_WATER;
            default:
                return Sfx.Cue.STEP;
        }
    }

    /** Of each kind the loudest of this moment, and not again until it could be told from the last. */
    private void others(List<float[]> heard, float nearness, Floor floor, WorkSounds.Ear ear) {
        if (heard.isEmpty()) {
            return;
        }
        float[] loudest = new float[rest.length];
        float[][] at = new float[rest.length][];
        for (float[] h : heard) {
            int cue = (int) h[0];
            float near = ear.near(h[1], h[2]) * h[3] * (carries(CUES[cue]) ? 1f : nearness);
            if (near > loudest[cue] && near > 0.07f && rest[cue] <= 0f) {
                loudest[cue] = near;
                at[cue] = h;
            }
        }
        for (Sfx.Cue cue : CUES) {
            float[] h = at[cue.ordinal()];
            if (h == null) {
                continue;
            }
            boolean falls = cue == Sfx.Cue.FALL || cue == Sfx.Cue.FALL_MAIL;
            Sfx.play(falls && floor.under(h[1], h[2]) == Ambience.Ground.WATER ? Sfx.Cue.STEP_WATER : cue, loudest[cue.ordinal()],
                    ear.pan(h[1], h[2]));
            rest[cue.ordinal()] = spell(cue);
        }
    }

    private static float spell(Sfx.Cue cue) {
        switch (cue) {
            case MILL:
                return 0.35f;
            case VANE:
            case BELLOWS:
                return 0.6f;
            case SPOIL:
                return 0.8f;
            case FLAP:
            case HULL:
                return 0.9f;
            case DRAWN:
            case WHET:
                return 0.5f;
            case ROLL:
                return 0.35f;
            case BEND:
                return 0.25f;
            case HAMMER:
                // The cue is four blows long: several houses going up are still one gang at work.
                return 1.3f;
            case ADZE:
                return 0.32f;
            case EMBERS:
                return 0.8f;
            case RAFTERS:
            case COLLAPSE:
                return 0.7f;
            default:
                return 0.12f;
        }
    }
}
