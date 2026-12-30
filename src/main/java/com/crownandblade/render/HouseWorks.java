package com.crownandblade.render;

import com.crownandblade.world.Settlement;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Houses burning down and going up, as the eye sees it.
 *
 * To the world a house stands, burns, is a ruin, and one day stands again.
 * Here the fire takes the roof first and the walls after, a house saved with
 * buckets keeps its scorched holes until they are mended, and a new one
 * rises course by course to its rafters before it is roofed. For show only:
 * nothing of it is saved, and nobody waits for it.
 */
final class HouseWorks {

    /** Days for a house to go up, and for one saved from a fire to be mended. */
    private static final float RAISING = 3f, MENDING = 2.5f;
    /** By when the roof is gone. */
    static final float ROOF = 0.55f;

    static final class Work {
        /** 0 whole .. 1 burnt out; 0 bare ground .. 1 finished. */
        float burnt, built = 1f;
        /** Put up where none stood: there are no ashes under it. */
        boolean fresh;
        boolean ruined;
        /** The builders by it: how far they are there, 0..1, and how long they have been at it. */
        float crew, struck;
        /** What came down since it was last asked: 1 the roof, 2 the walls; and how hot the ruin still is, 1..0. */
        int fell;
        float hot;
    }

    private final Map<Settlement.House, Work> works = new IdentityHashMap<>();
    private final Map<Settlement, Boolean> met = new IdentityHashMap<>();

    /** @param days that have gone by in the game, @param seconds on the clock on the wall */
    void update(Settlement s, float days, float seconds) {
        boolean first = met.put(s, Boolean.TRUE) == null;
        for (Settlement.House h : s.houses) {
            Work w = works.get(h);
            if (w == null) {
                w = new Work();
                w.ruined = h.ruined;
                w.burnt = h.ruined ? 1f : h.burning > 0f ? Math.max(0f, 1f - h.burning / 3.2f) : 0f;
                if (!first && !h.ruined && h.burning <= 0f) {
                    w.built = 0f;
                    w.fresh = true;
                }
                works.put(h, w);
            }
            float before = w.burnt;
            w.hot = Math.max(0f, w.hot - days);
            if (h.ruined) {
                // The end of it: what stands comes down at once.
                w.burnt = Math.min(1f, w.burnt + seconds * 0.6f);
                w.built = 1f;
                w.ruined = true;
                came(w, before);
                continue;
            }
            if (w.ruined) {
                w.ruined = false;
                w.burnt = 0f;
                w.built = 0f;
                w.fresh = false;
            }
            if (h.burning > 0f) {
                w.built = 1f;
                w.burnt = Math.min(0.95f, w.burnt + (1f - w.burnt) * Math.min(1f, days / (h.burning + 0.2f)));
                came(w, before);
            } else if (w.burnt > 0f) {
                w.burnt = Math.max(0f, w.burnt - days / MENDING);
            }
            if (w.built < 1f) {
                w.built = Math.min(1f, w.built + days / RAISING);
            }
        }
    }

    private static void came(Work w, float before) {
        if (before < ROOF && w.burnt >= ROOF) {
            w.fell = 1;
        }
        if (before < 1f && w.burnt >= 1f) {
            w.fell = 2;
            w.hot = 1f;
        }
    }

    Work of(Settlement.House h) {
        return works.get(h);
    }

    /** Whether it is neither whole nor a plain ruin. */
    static boolean busy(Settlement.House h, Work w) {
        return w != null && (w.built < 1f || w.burnt > 0f && !(h.ruined && w.burnt >= 1f));
    }
}
