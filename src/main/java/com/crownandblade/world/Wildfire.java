package com.crownandblade.world;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * A forest fire. After a long dry spell in summer a spark - lightning, a
 * careless charcoal burner - can catch in a wood, and the fire runs from
 * tree to tree for as long as there is dry wood ahead of it. Rain puts it
 * out. It leaves a stand of black snags that fall over the following weeks
 * and grow back slowly, and a village with its houses at the edge of the
 * wood can lose roofs to it.
 *
 * Nothing about it is saved: a fire burns for a day or two, and a game loaded
 * after it simply finds the snags it left.
 */
public final class Wildfire {

    /** How far a burning tree throws its heat onto the next one. */
    private static final float REACH = 5.5f;
    /** Days a tree burns before it is a snag. */
    private static final float BURN_MIN = 0.18f, BURN_MAX = 0.35f;
    /** Chance per day of catching from one burning neighbour, fresh fire. */
    private static final float CATCH = 5.0f;
    /** Days after which a fire has lost most of its force. */
    private static final float SPENT = 1.6f;
    /** Most trees alight at once: a big fire, not the whole map in one frame. */
    private static final int MAX_BURNING = 260;
    private static final int GRID = 64;

    private final Vegetation vegetation;
    private final Settlements settlements;
    private final Random rng;
    private final List<Vegetation.Plant> burning = new ArrayList<>();
    private final List<Float> fuel = new ArrayList<>();
    private final java.util.Set<Vegetation.Plant> lit =
            java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    private float age;
    private int scorched;
    private float originX, originZ;
    private boolean news, outNews;

    /** Scratch spatial index rebuilt each step while a fire burns. */
    private final List<List<Vegetation.Plant>> cells = new ArrayList<>();

    public Wildfire(Vegetation vegetation, Settlements settlements, long seed) {
        this.vegetation = vegetation;
        this.settlements = settlements;
        this.rng = new Random(seed ^ 0xF17EL);
        for (int i = 0; i < GRID * GRID; i++) {
            cells.add(new ArrayList<>());
        }
    }

    public boolean active() {
        return !burning.isEmpty();
    }

    public List<Vegetation.Plant> burning() {
        return burning;
    }

    /**
     * Tries to start a fire in a wood: a living tree with plenty of others
     * round it, away from any village square.
     *
     * @return true when one caught
     */
    public boolean spark(double day) {
        if (active()) {
            return false;
        }
        List<Vegetation.Plant> plants = vegetation.plants();
        if (plants.isEmpty()) {
            return false;
        }
        for (int attempt = 0; attempt < 40; attempt++) {
            Vegetation.Plant p = plants.get(rng.nextInt(plants.size()));
            if (p.stage != 0 || p.species == Vegetation.Species.SHRUB) {
                continue;
            }
            int near = 0;
            for (Vegetation.Plant o : plants) {
                if (o != p && o.stage == 0 && Math.abs(o.x - p.x) < 8f && Math.abs(o.z - p.z) < 8f) {
                    near++;
                }
            }
            if (near < 8) {
                continue;
            }
            boolean byVillage = false;
            for (Settlement s : settlements.all()) {
                if (Math.hypot(s.x - p.x, s.z - p.z) < s.radius + 25f) {
                    byVillage = true;
                    break;
                }
            }
            if (byVillage) {
                continue;
            }
            ignite(p);
            age = 0f;
            scorched = 0;
            originX = p.x;
            originZ = p.z;
            news = true;
            return true;
        }
        return false;
    }

    private void ignite(Vegetation.Plant p) {
        lit.add(p);
        burning.add(p);
        fuel.add(BURN_MIN + rng.nextFloat() * (BURN_MAX - BURN_MIN));
    }

    /**
     * Burns on.
     *
     * @param raining rain puts a fire out within hours
     */
    public void advance(float gameDays, double day, boolean raining) {
        if (burning.isEmpty() || gameDays <= 0f) {
            return;
        }
        age += gameDays;
        index();
        float force = (float) Math.exp(-age / SPENT);
        int n = burning.size();
        for (int i = 0; i < n; i++) {
            Vegetation.Plant p = burning.get(i);
            if (burning.size() >= MAX_BURNING || raining) {
                break;
            }
            float chance = CATCH * force * gameDays;
            int cx = cell(p.x), cz = cell(p.z);
            for (int gz = Math.max(0, cz - 1); gz <= Math.min(GRID - 1, cz + 1); gz++) {
                for (int gx = Math.max(0, cx - 1); gx <= Math.min(GRID - 1, cx + 1); gx++) {
                    for (Vegetation.Plant o : cells.get(gz * GRID + gx)) {
                        if (o.stage == 2 || lit.contains(o)) {
                            continue;
                        }
                        float dx = o.x - p.x, dz = o.z - p.z;
                        if (dx * dx + dz * dz > REACH * REACH) {
                            continue;
                        }
                        // Green growth catches less readily than a withering tree.
                        float c = o.stage == 1 ? chance * 1.6f : chance;
                        if (rng.nextFloat() < c) {
                            ignite(o);
                        }
                    }
                }
            }
        }
        for (int i = burning.size() - 1; i >= 0; i--) {
            float left = fuel.get(i) - gameDays * (raining ? 4f : 1f);
            Vegetation.Plant p = burning.get(i);
            if (left <= 0f) {
                vegetation.scorch(p, day);
                scorched++;
                lit.remove(p);
                burning.remove(i);
                fuel.remove(i);
                continue;
            }
            fuel.set(i, left);
            threatenHouses(p, gameDays);
        }
        if (burning.isEmpty()) {
            outNews = true;
        }
    }

    /** A house at the edge of a burning wood catches from the trees. */
    private void threatenHouses(Vegetation.Plant p, float gameDays) {
        for (Settlement s : settlements.all()) {
            if (Math.abs(s.x - p.x) > s.radius + 12f || Math.abs(s.z - p.z) > s.radius + 12f) {
                continue;
            }
            for (Settlement.House h : s.houses) {
                if (h.ruined || h.burning > 0f) {
                    continue;
                }
                float dx = h.x - p.x, dz = h.z - p.z;
                if (dx * dx + dz * dz < 4.5f * 4.5f && rng.nextFloat() < gameDays * 2f) {
                    h.burning = 2f;
                }
            }
        }
    }

    private void index() {
        for (List<Vegetation.Plant> c : cells) {
            c.clear();
        }
        for (Vegetation.Plant p : vegetation.plants()) {
            if (p.stage != 2) {
                cells.get(cell(p.z) * GRID + cell(p.x)).add(p);
            }
        }
    }

    private static int cell(float v) {
        int c = (int) (v / BattleMap.span() * GRID);
        return c < 0 ? 0 : (c >= GRID ? GRID - 1 : c);
    }

    /** A fire has started since the last call: where. Null otherwise. */
    public float[] drainStarted() {
        if (!news) {
            return null;
        }
        news = false;
        return new float[]{originX, originZ};
    }

    /** The fire has burnt out since the last call: how many trees it took, or -1. */
    public int drainOut() {
        if (!outNews) {
            return -1;
        }
        outNews = false;
        return scorched;
    }
}
