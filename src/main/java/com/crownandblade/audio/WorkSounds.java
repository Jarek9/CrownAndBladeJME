package com.crownandblade.audio;

import com.crownandblade.world.Settlement;
import com.crownandblade.world.Settlements;
import com.crownandblade.world.Unit;

/**
 * The sound of a village at its work, struck by the people seen doing it.
 *
 * Every tool is heard at the moment it is seen to land: the hoe biting the
 * soil, the axe in the trunk, the smith's hammer, the flail on the barn
 * floor. Near by one can pick out the man; from high up only a few of the
 * loudest are left, and then none.
 */
public final class WorkSounds {

    /** Where the listener is: how loud something is there, and from which side. */
    public interface Ear {
        float near(float x, float z);

        float pan(float x, float z);

        /** Every stroke that lands within earshot, whether it is given a voice or not. */
        void struck(Sfx.Cue tool, Settlement.Villager by);
    }

    /** Ticks of one stroke of work, and those at which each tool lands. */
    private static final float STROKE = 8f, SWUNG = 4.96f, STABBED = 4.4f, SWEPT = 3.1f, LANDED = 1.9f;
    /** Quieter than this is not worth a voice. */
    private static final float FAINT = 0.10f;
    /** Least time between two strokes of any kind, and of the same kind, in seconds. */
    private static final float GAP = 0.07f, SAME = 0.16f;
    /** A field full of hoes is a rhythm, not a rattle. */
    private static final float HOES = 0.38f;
    /** A fish out of the water, or a wet net, to a man falling into it. */
    private static final float FISHED = 0.32f;

    private float gap;
    private final float[] same = new float[Sfx.Cue.values().length];

    public void update(float tpf, Settlements settlements, float x, float z, float reach, Ear ear) {
        gap = Math.max(0f, gap - tpf);
        for (int i = 0; i < same.length; i++) {
            same[i] = Math.max(0f, same[i] - tpf);
        }
        Sfx.Cue best = null;
        Settlement.Villager who = null;
        float loudest = FAINT;
        for (Settlement s : settlements.all()) {
            if (Math.abs(s.x - x) > reach + 90f || Math.abs(s.z - z) > reach + 90f) {
                continue;
            }
            for (Settlement.Villager v : s.villagers) {
                float before = v.heard;
                v.heard = v.animTime;
                if (v.act != Unit.Act.WORK || !v.working || !v.alive() || v.hasBoat && v.job != Settlement.Job.FISHER || v.animTime <= before) {
                    continue;
                }
                Sfx.Cue cue = soundOf(s, v);
                if (cue == null || cue == Sfx.Cue.SPLASH && v.stroke(v.animTime) != Unit.OTHER) {
                    continue;
                }
                if (v.stroke(v.animTime) == Unit.BREATHER) {
                    // Nobody strikes with his tool stood by; but a mower whets his blade.
                    float into = v.breather(v.animTime);
                    if (cue != Sfx.Cue.MOW || into < 5f || into > 19f) {
                        continue;
                    }
                    cue = Sfx.Cue.WHET;
                }
                float lands = cue == Sfx.Cue.SCRAPE || cue == Sfx.Cue.WHET ? STABBED : cue == Sfx.Cue.MOW ? SWEPT : cue == Sfx.Cue.SPLASH ? LANDED : SWUNG;
                if (Math.floor((before - lands) / STROKE) == Math.floor((v.animTime - lands) / STROKE)) {
                    continue;
                }
                float near = ear.near(v.x, v.z) * (cue == Sfx.Cue.SPLASH ? FISHED : 1f);
                if (near > (cue == Sfx.Cue.SPLASH ? 0.03f : FAINT)) {
                    ear.struck(cue, v);
                }
                if (near > loudest && same[cue.ordinal()] <= 0f) {
                    loudest = near;
                    best = cue;
                    who = v;
                }
            }
        }
        if (best != null && gap <= 0f) {
            Sfx.play(best, loudest, ear.pan(who.x, who.z));
            gap = GAP;
            same[best.ordinal()] = best == Sfx.Cue.HOE ? HOES : SAME;
        }
    }

    /** What he is heard doing; null for quiet work. Must go with the tool he is drawn with. */
    static Sfx.Cue soundOf(Settlement s, Settlement.Villager v) {
        if (v.picking || v.militia) {
            return null;
        }
        if (v.crafting) {
            Settlement.House h = s.hall();
            if (h == null || h.trade == null) {
                return null;
            }
            switch (h.trade) {
                case MINING:
                    return Sfx.Cue.ANVIL;
                case TIMBER:
                    return Sfx.Cue.CHOP;
                case FARMING:
                    return Sfx.Cue.THRESH;
                default:
                    // Gutting fish, fleshing hides.
                    return Sfx.Cue.SCRAPE;
            }
        }
        switch (v.job) {
            case FARMER:
                switch (v.toil) {
                    case Settlement.Villager.MOWING:
                        return Sfx.Cue.MOW;
                    case Settlement.Villager.GATHERING:
                        return null;
                    case Settlement.Villager.CHORES:
                        return Sfx.Cue.CHOP;
                    default:
                        return Sfx.Cue.HOE;
                }
            case LUMBERJACK:
                return Sfx.Cue.CHOP;
            case FISHER:
                return Sfx.Cue.SPLASH;
            default:
                return null;
        }
    }
}
