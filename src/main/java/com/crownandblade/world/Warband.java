package com.crownandblade.world;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Random;

/**
 * The player's captain and the men who follow him.
 *
 * Only the captain takes orders. Soldiers have no destination of their own -
 * they walk the ground he already covered, which is what produces a column
 * rather than a swarm and costs nothing in pathfinding. The trail is a short
 * queue of the captain's own recent positions; each man walks the one that is
 * his rank's distance back.
 *
 * Supplies sit with the captain alone. That is the Powermonger arrangement and
 * it is what makes distance dangerous: an army far from anything it can eat is
 * an army about to stop being an army.
 */
public final class Warband {

    /**
     * World units a marching man covers in one game day.
     */
    private static final float MARCH_SPEED = 26f;

    /**
     * Spacing between men in the column, in world units.
     */
    private static final float FILE_SPACING = 2.6f;

    /**
     * Trail samples kept; enough for the longest column plus slack.
     */
    private static final int TRAIL = 220;

    private static final float FOOD_PER_MAN_PER_DAY = 0.16f;
    private static final float START_FOOD = 40f;

    public enum Order {
        CAMP, MOVE, HUNT
    }

    public static final class Soldier {

        public float x, z;
        public int health = 100;
        public float ageDays;
        public float loyalty = 1f;
        public Settlement.Weapon weapon;
        public boolean deserted;
        public int frame;
        public float strideCarry;
        public int rank;
    }

    public static final int MAX_HEALTH = 100;

    public final float rallyX, rallyZ;

    public float x, z;
    public int health = MAX_HEALTH;
    public float ageDays = 30f * 160f;
    public float food = START_FOOD;
    public boolean starving;

    /**
     * Burns until the captain first breaks camp, then never again.
     */
    public boolean campfireLit = true;

    private final List<Soldier> soldiers = new ArrayList<>();
    private final Deque<float[]> trail = new ArrayDeque<>();
    private final Random rng;
    private final BattleMap map;

    private Order order = Order.CAMP;
    private float orderX, orderZ;
    private Fauna.Sheep quarry;
    private int frame;
    private float strideCarry;
    private double lastPassDay = -1;

    public Warband(BattleMap map, Settlements settlements, long seed, int soldierCount) {
        this.map = map;
        this.rng = new Random(seed ^ 0x6A09E667L);

        float[] spot = findCamp(settlements);
        this.rallyX = spot[0];
        this.rallyZ = spot[1];
        this.x = rallyX;
        this.z = rallyZ;

        for (int i = 0; i < soldierCount; i++) {
            // A ring around the fire, which is also the order they will fall
            // into once he marches: rank decides place in the column.
            double a = Math.PI * 2 * i / soldierCount;
            Soldier s = new Soldier();
            s.rank = i;
            s.x = x + (float) Math.cos(a) * 4.5f;
            s.z = z + (float) Math.sin(a) * 4.5f;
            s.ageDays = (18 + rng.nextInt(20)) * 160f;
            // Unarmed. Arms come from what the captain takes and hands out,
            // which is the point of taking villages in the first place.
            soldiers.add(s);
        }
    }

    public List<Soldier> soldiers() {
        return soldiers;
    }

    public Order order() {
        return order;
    }

    public int frame() {
        return frame;
    }

    /**
     * Men still following; deserters are counted out.
     */
    public int strength() {
        int n = 0;
        for (Soldier s : soldiers) {
            if (!s.deserted) {
                n++;
            }
        }
        return n;
    }

    // --------------------------------------------------------------- orders
    public void orderMove(float tx, float tz) {
        order = Order.MOVE;
        orderX = tx;
        orderZ = tz;
        quarry = null;
        campfireLit = false;
    }

    /**
     * Sets the band on an animal. A captain hunts and fights; he does not fell
     * trees or fish, which is the whole reason he needs villages.
     */
    public void orderHunt(Fauna.Sheep sheep) {
        order = Order.HUNT;
        quarry = sheep;
        campfireLit = false;
    }

    // -------------------------------------------------------------- movement
    public void advance(float gameDays, Fauna fauna) {
        if (gameDays <= 0f) {
            return;
        }
        if (order == Order.HUNT && quarry != null) {
            if (!fauna.sheep().contains(quarry)) {
                quarry = null;
                order = Order.MOVE;
            } else {
                quarry.hunted = distanceTo(quarry.x, quarry.z) < 14f;
                orderX = quarry.x;
                orderZ = quarry.z;
            }
        }

        if (order != Order.CAMP) {
            float dx = orderX - x;
            float dz = orderZ - z;
            float dist = (float) Math.sqrt(dx * dx + dz * dz);

            if (order == Order.HUNT && quarry != null && dist < 3f) {
                fauna.remove(quarry);
                // A carcass feeds a band for days; this is the only food a
                // captain can gather himself.
                food += 9f;
                quarry = null;
                order = Order.MOVE;
            } else if (dist > 1.2f) {
                float step = Math.min(dist, MARCH_SPEED * gameDays);
                float nx = x + dx / dist * step;
                float nz = z + dz / dist * step;
                if (passable(nx, nz)) {
                    x = nx;
                    z = nz;
                    strideCarry += step;
                    if (strideCarry >= 1.5f) {
                        strideCarry = 0f;
                        frame = (frame + 1) & 3;
                    }
                    pushTrail();
                } else {
                    order = Order.MOVE;
                    orderX = x;
                    orderZ = z;
                }
            }
        }
        followTrail(gameDays);
    }

    /**
     * Records where the captain has been, at a fixed spacing.
     */
    private void pushTrail() {
        float[] last = trail.peekFirst();
        if (last != null) {
            float dx = last[0] - x;
            float dz = last[1] - z;
            if (dx * dx + dz * dz < 0.6f * 0.6f) {
                return;
            }
        }
        trail.addFirst(new float[]{x, z});
        while (trail.size() > TRAIL) {
            trail.removeLast();
        }
    }

    private void followTrail(float gameDays) {
        float[][] path = trail.toArray(new float[0][]);
        int following = 0;

        for (Soldier s : soldiers) {
            if (s.deserted) {
                walkTo(s, rallyX, rallyZ, gameDays);
                continue;
            }
            following++;
            // Distance back along the trail, in samples. Rank keeps the file
            // stable so men do not swap places every time the captain turns.
            int back = (int) ((following * FILE_SPACING) / 0.6f);
            if (path.length == 0 || back >= path.length) {
                walkTo(s, x, z, gameDays);
            } else {
                walkTo(s, path[back][0], path[back][1], gameDays);
            }
        }
    }

    private void walkTo(Soldier s, float tx, float tz, float gameDays) {
        float dx = tx - s.x;
        float dz = tz - s.z;
        float dist = (float) Math.sqrt(dx * dx + dz * dz);
        if (dist < 0.8f) {
            return;
        }
        // A shade faster than the captain, so a column closes up rather than
        // stringing out further with every step he takes.
        float step = Math.min(dist, MARCH_SPEED * 1.12f * gameDays);
        float nx = s.x + dx / dist * step;
        float nz = s.z + dz / dist * step;
        if (!passable(nx, nz)) {
            return;
        }
        s.x = nx;
        s.z = nz;
        s.strideCarry += step;
        if (s.strideCarry >= 1.5f) {
            s.strideCarry = 0f;
            s.frame = (s.frame + 1) & 3;
        }
    }

    // ------------------------------------------------------------ simulation
    /**
     * Rations, mood and desertion; once per game day.
     */
    public void simulate(double day) {
        if (lastPassDay >= 0 && day - lastPassDay < 1.0) {
            return;
        }
        boolean first = lastPassDay < 0;
        lastPassDay = day;
        if (first) {
            return;
        }

        ageDays += 1f;
        float needed = (1 + strength()) * FOOD_PER_MAN_PER_DAY;
        starving = food < needed;

        if (starving) {
            food = 0f;
            health = Math.max(10, health - 2);
            for (Soldier s : soldiers) {
                if (s.deserted) {
                    continue;
                }
                s.ageDays += 1f;
                s.health = Math.max(10, s.health - 3);
                // Loyalty is what an empty pack costs, and it costs it slowly
                // enough that the player can still reach a village in time.
                s.loyalty -= 0.10f;
                if (s.loyalty <= 0f) {
                    s.loyalty = 0f;
                    s.deserted = true;
                }
            }
            return;
        }

        food -= needed;
        health = Math.min(MAX_HEALTH, health + 1);
        for (Soldier s : soldiers) {
            s.ageDays += 1f;
            if (s.deserted) {
                continue;
            }
            s.health = Math.min(MAX_HEALTH, s.health + 2);
            s.loyalty = Math.min(1f, s.loyalty + 0.03f);
        }
    }

    // --------------------------------------------------------------- helpers
    private float distanceTo(float tx, float tz) {
        float dx = tx - x;
        float dz = tz - z;
        return (float) Math.sqrt(dx * dx + dz * dz);
    }

    private boolean passable(float px, float pz) {
        int max = BattleMap.VERTS - 1;
        int ix = Math.round(px);
        int iz = Math.round(pz);
        if (ix < 1 || iz < 1 || ix > max - 1 || iz > max - 1) {
            return false;
        }
        return !map.isWater(ix, iz);
    }

    /**
     * A camp well clear of every village.
     *
     * Spawning next to a settlement would hand the player a first conquest
     * before he has understood he commands anything.
     */
    private float[] findCamp(Settlements settlements) {
        float bestX = BattleMap.span() * 0.5f;
        float bestZ = BattleMap.span() * 0.5f;
        float bestScore = -1f;

        for (int i = 0; i < 3000; i++) {
            float px = 30f + rng.nextFloat() * (BattleMap.span() - 60f);
            float pz = 30f + rng.nextFloat() * (BattleMap.span() - 60f);
            if (!passable(px, pz)) {
                continue;
            }
            float nearest = Float.MAX_VALUE;
            for (Settlement s : settlements.all()) {
                float dx = s.x - px;
                float dz = s.z - pz;
                nearest = Math.min(nearest, dx * dx + dz * dz);
            }
            if (nearest < 140f * 140f) {
                continue;
            }
            float flat = 0f;
            for (int k = 0; k < 6; k++) {
                double a = Math.PI * 2 * k / 6;
                flat += Math.abs(map.elevationAt(px + (float) Math.cos(a) * 6f,
                        pz + (float) Math.sin(a) * 6f) - map.elevationAt(px, pz));
            }
            float score = 1f / (1f + flat);
            if (score > bestScore) {
                bestScore = score;
                bestX = px;
                bestZ = pz;
            }
        }
        return new float[]{bestX, bestZ};
    }

    /**
     * Arms the captain holds but has not yet handed to anyone.
     */
    public final int[] stores = new int[Settlement.Weapon.values().length];

    public int storedArms() {
        int total = 0;
        for (int n : stores) {
            total += n;
        }
        return total;
    }

    /**
     * Hands out what he is carrying, best weapon first.
     *
     * Surplus stays with him rather than being discarded: five bows among three
     * men means three armed men and two bows still in the pack, ready for the
     * next recruits.
     */
    public void distributeArms() {
        Settlement.Weapon[] order = {Settlement.Weapon.SWORD,
            Settlement.Weapon.SPEAR, Settlement.Weapon.BOW};
        for (Soldier s : soldiers) {
            if (s.deserted || s.weapon != null) {
                continue;
            }
            for (Settlement.Weapon w : order) {
                if (stores[w.ordinal()] > 0) {
                    stores[w.ordinal()]--;
                    s.weapon = w;
                    break;
                }
            }
        }
    }
}
