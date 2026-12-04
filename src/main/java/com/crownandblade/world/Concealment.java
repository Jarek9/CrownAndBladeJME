package com.crownandblade.world;

import java.util.List;

/**
 * What the woods hide from the player.
 *
 * A man standing still or creeping in close wood cannot be seen from afar:
 * only when one of the player's own people - his captain, a soldier, or a
 * village of his - comes near does he show. The moment he strikes a blow,
 * or the wood around him is felled or burnt, he is in plain view again. It
 * is what makes an ambush in the trees an ambush, and lets the player's
 * own band slip past a rival through the forest.
 */
public final class Concealment {

    /** Wood this close, or closer, hides a man. */
    public static final float HIDING_COVER = 0.55f;
    /** Within this of one of the player's people, nobody stays hidden. */
    private static final float SPOT_RANGE = 14f;

    private Concealment() {
    }

    /** Whether a man is in wood thick enough to vanish into. */
    public static boolean inHiding(BattleMap map, Unit u) {
        return cover(map, u.x, u.z) >= HIDING_COVER;
    }

    /**
     * How well a man can hide here: in close wood, or down among the reeds
     * of a fen, which hide a crouching man as well as any thicket.
     */
    public static float cover(BattleMap map, float x, float z) {
        float bog = map.marshAt(x, z);
        float reeds = bog > 0.35f ? Math.min(1f, bog * 1.3f) : 0f;
        return Math.max(map.coverAt(x, z), reeds);
    }

    /**
     * Marks every man of every band not the player's hidden or seen.
     * Cheap enough to run a few times a second.
     */
    public static void update(BattleMap map, List<Warband> bands, Warband player, Settlements settlements) {
        float[] eyes = eyes(player, settlements);
        for (Warband b : bands) {
            boolean own = b == player || (player != null && b.faction == player.faction);
            for (Warband.Soldier s : b.soldiers()) {
                s.hidden = !own && hides(map, s, eyes);
            }
            b.captain.hidden = !own && hides(map, b.captain, eyes);
        }
    }

    private static boolean hides(BattleMap map, Unit u, float[] eyes) {
        if (!u.alive() || u.target != null) {
            return false;
        }
        float cover = cover(map, u.x, u.z);
        if (cover < HIDING_COVER) {
            return false;
        }
        // The thinner the wood, the further off he is seen.
        float reach = SPOT_RANGE * (1.6f - cover * 0.6f);
        for (int i = 0; i < eyes.length; i += 2) {
            float dx = eyes[i] - u.x, dz = eyes[i + 1] - u.z;
            if (dx * dx + dz * dz < reach * reach) {
                return false;
            }
        }
        return true;
    }

    /** Where the player has eyes: his men, and his villages. */
    private static float[] eyes(Warband player, Settlements settlements) {
        int n = 0;
        if (player != null) {
            n += 1 + player.soldiers().size();
        }
        if (settlements != null) {
            n += settlements.all().size();
        }
        float[] out = new float[n * 2];
        int k = 0;
        if (player != null) {
            if (player.captain.alive()) {
                out[k++] = player.captain.x;
                out[k++] = player.captain.z;
            }
            for (Warband.Soldier s : player.soldiers()) {
                if (s.alive() && !s.deserted) {
                    out[k++] = s.x;
                    out[k++] = s.z;
                }
            }
        }
        if (settlements != null && player != null) {
            for (Settlement s : settlements.all()) {
                if (s.owner == player.faction && s.population() > 0) {
                    out[k++] = s.x;
                    out[k++] = s.z;
                }
            }
        }
        return java.util.Arrays.copyOf(out, k);
    }

    /** Whether every living man of a band is out of sight. */
    public static boolean allHidden(Warband b) {
        if (b.captain.alive() && !b.captain.hidden) {
            return false;
        }
        for (Warband.Soldier s : b.soldiers()) {
            if (s.alive() && !s.deserted && !s.hidden) {
                return false;
            }
        }
        return true;
    }
}
