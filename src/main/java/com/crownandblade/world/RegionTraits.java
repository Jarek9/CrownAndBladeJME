package com.crownandblade.world;

import com.crownandblade.core.Campaign;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * What sets one region apart from the next: its soil, its wildlife, its
 * weather, who haunts its woods. Every region has one or two, fixed by the
 * campaign's seed, shown on the world map before the player picks it, and
 * each one bends a system that already runs - the fields, the packs, the
 * outlaws, the rain - rather than adding a rule of its own.
 *
 * The early regions get a single trait; from the third ring outward each
 * region gets one blessing and one curse, so the choice of where to march
 * next is a choice between kinds of trouble.
 */
public final class RegionTraits {

    public enum Trait {
        /** Deep soil: fields grow faster and bring more home. */
        FERTILE(true),
        /** Ore in the hills: more outcrops, so more forges and more arms. */
        IRON(true),
        /** Deer in every wood: hunters never come home empty. */
        GAME(true),
        /** Thin, stony soil: fields grow slowly and yield little. */
        LEAN(false),
        /** Wolf country: more packs from the first day. */
        WOLVES(false),
        /** Outlaw country: gangs form sooner, again and again, and bigger. */
        OUTLAWS(false),
        /** A wet land: rain comes often - poor archery, mud, lost field days. */
        WET(false),
        /** Hard winters: villages eat deep into their stores when it snows. */
        HARSH(false);

        public final boolean blessing;

        Trait(boolean blessing) {
            this.blessing = blessing;
        }

        public String key() {
            return "trait." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    private static final Trait[] BLESSINGS = {Trait.FERTILE, Trait.IRON, Trait.GAME};
    private static final Trait[] CURSES = {Trait.LEAN, Trait.WOLVES, Trait.OUTLAWS, Trait.WET, Trait.HARSH};

    private final List<Trait> traits;

    private RegionTraits(List<Trait> traits) {
        this.traits = traits;
    }

    /** The traits of a region; the same every time for the same campaign. */
    public static RegionTraits of(Campaign campaign, int region) {
        Random r = new Random(campaign.regionSeed(region) ^ 0x7A1735L);
        int ring = Campaign.column(region) + Campaign.row(region);
        List<Trait> t = new ArrayList<>(2);
        if (ring < 2) {
            // The first regions teach the game: one trait, more likely kind.
            t.add(r.nextFloat() < 0.6f ? BLESSINGS[r.nextInt(BLESSINGS.length)]
                    : CURSES[r.nextInt(CURSES.length)]);
        } else {
            Trait good = BLESSINGS[r.nextInt(BLESSINGS.length)];
            Trait bad = CURSES[r.nextInt(CURSES.length)];
            if (good == Trait.FERTILE && bad == Trait.LEAN) {
                bad = Trait.WOLVES;
            }
            t.add(good);
            t.add(bad);
        }
        return new RegionTraits(t);
    }

    public List<Trait> list() {
        return traits;
    }

    public boolean has(Trait t) {
        return traits.contains(t);
    }

    /** Multiplier on how fast fields grow and what a harvest brings home. */
    public float fertility() {
        return has(Trait.FERTILE) ? 1.35f : has(Trait.LEAN) ? 0.72f : 1f;
    }

    /** Multiplier on what villages eat in winter. */
    public float winterHunger() {
        return has(Trait.HARSH) ? 1.3f : 1f;
    }

    /** Multiplier on the chance of a wet spell starting. */
    public float rainfall() {
        return has(Trait.WET) ? 1.7f : 1f;
    }

    /** Multiplier on the wait between outlaw gangs. */
    public float outlawWait() {
        return has(Trait.OUTLAWS) ? 0.45f : 1f;
    }

    /** Extra men in every gang that forms. */
    public int outlawMen() {
        return has(Trait.OUTLAWS) ? 2 : 0;
    }

    /** Extra wolf packs when the region is first entered. */
    public int extraPacks() {
        return has(Trait.WOLVES) ? 2 : 0;
    }

    /** Extra deer when the region is first entered. */
    public int extraDeer() {
        return has(Trait.GAME) ? 14 : 0;
    }

    /** Extra ore outcrops beyond the usual third of the villages. */
    public int extraDeposits() {
        return has(Trait.IRON) ? 2 : 0;
    }
}
