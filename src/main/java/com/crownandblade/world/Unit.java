package com.crownandblade.world;

/**
 * Anyone who walks, works, fights and dies: villagers, soldiers, captains.
 *
 * Holds what the renderer needs to pick a frame - what the body is doing, which
 * way it faces, how far into the motion it is - and what combat needs - health,
 * weapon, target, the beat between blows. Keeping that in one place is what
 * lets a farmer drop his hoe and fight beside a soldier under the same rules.
 */
public abstract class Unit implements java.io.Serializable {

    /** What the body is doing; the renderer maps it to an animation. */
    public enum Act {
        IDLE, WALK, CARRY, WORK, ATTACK, DEATH, SIT
    }

    /** Animation frames per world unit walked, matched to the baked stride. */
    public static final float FRAMES_PER_UNIT = 8f / 1.30f;

    /** Animation frames per game day for time-driven motions. */
    public static final float FRAMES_PER_DAY = 70f;

    /** Game days a corpse stays before it is reduced to bones. */
    public static final float CORPSE_DAYS = 5f;

    public float x, z;
    public int health = 100;
    public int maxHealth = 100;
    public Settlement.Weapon weapon;

    public Act act = Act.IDLE;
    public int facing;
    public float animTime;

    /** Combat: who is being fought, and the game days to the next blow. */
    public Unit target;
    public float attackTimer;

    /** Game days left running from a fight after losing heart. */
    public float fleeDays;

    /** Game days spent pressed against water; long enough, and they wade. */
    public float stuck;

    /** Negative while alive; otherwise game days since death. */
    public float deadDays = -1f;

    public abstract Faction faction();

    public boolean alive() {
        return deadDays < 0f;
    }

    /** Sets the act, restarting the motion when it changes. */
    public void setAct(Act next) {
        if (act != next) {
            act = next;
            animTime = 0f;
        }
    }

    public void face(float dx, float dz) {
        if (dx * dx + dz * dz > 1e-8f) {
            facing = direction(dx, dz);
        }
    }

    /**
     * Screen direction of a world heading: 0 toward the viewer, 2 screen
     * right, 4 away, 6 screen left. Must agree with the baker's View.
     */
    public static int direction(float dx, float dz) {
        double c = (dx + dz) * 0.70710678;
        double s = (dx - dz) * 0.70710678;
        int d = (int) Math.round(Math.atan2(s, c) / (Math.PI / 4.0));
        return ((d % 8) + 8) % 8;
    }

    /** Advances a walking motion by distance covered. */
    public void stride(float distance) {
        animTime += distance * FRAMES_PER_UNIT;
    }

    /** Advances a timed motion. */
    public void tick(float gameDays) {
        animTime += gameDays * FRAMES_PER_DAY;
    }

    public float distanceTo(Unit o) {
        float dx = o.x - x, dz = o.z - z;
        return (float) Math.sqrt(dx * dx + dz * dz);
    }

    public float distanceTo(float px, float pz) {
        float dx = px - x, dz = pz - z;
        return (float) Math.sqrt(dx * dx + dz * dz);
    }

    // --------------------------------------------------------------- combat

    /** Reach of this unit's attack, in world units. */
    public float range() {
        return weapon == Settlement.Weapon.BOW ? 15f
                : (weapon == Settlement.Weapon.SPEAR ? 2.1f : 1.5f);
    }

    /** Damage of one landed blow. */
    public int damage() {
        if (weapon == null) {
            return 7;
        }
        switch (weapon) {
            case SWORD:
                return 19;
            case SPEAR:
                return 15;
            case BOW:
            default:
                return 11;
        }
    }

    /** Game days between blows. */
    public float interval() {
        return weapon == Settlement.Weapon.BOW ? 0.16f : 0.11f;
    }

    /** Share of every blow that armour turns aside. */
    public float armour() {
        return 0f;
    }

    /** Applies a blow; true when it killed. */
    public boolean wound(int amount) {
        if (!alive()) {
            return false;
        }
        health -= Math.max(1, Math.round(amount * (1f - armour())));
        if (health <= 0) {
            health = 0;
            deadDays = 0f;
            target = null;
            setAct(Act.DEATH);
            return true;
        }
        return false;
    }

    /**
     * Walks toward a point; returns the distance actually covered.
     *
     * Water stops anyone without a boat. A blocked step is simply not taken,
     * which is enough for open country - the map has no walls, only shores.
     */
    public float walkToward(BattleMap map, float tx, float tz, float speed, float gameDays,
                            float stopAt, boolean canSwim) {
        float dx = tx - x, dz = tz - z;
        float dist = (float) Math.sqrt(dx * dx + dz * dz);
        if (dist <= stopAt) {
            return 0f;
        }
        float step = Math.min(dist - stopAt * 0.5f, speed * gameDays);
        if (step <= 0f) {
            return 0f;
        }
        float nx = x + dx / dist * step;
        float nz = z + dz / dist * step;
        // Someone held at a shore for a while wades the shallows rather than
        // standing there for ever: a stream a coarse route missed should cost
        // a soaking, not the campaign.
        if (!canSwim && stuck > 0.3f && wadeable(map, nx, nz)) {
            canSwim = true;
        }
        if (!passable(map, nx, nz, canSwim)) {
            // Try sliding along the shore rather than freezing against it.
            float sx = x + (dz / dist) * step, sz = z - (dx / dist) * step;
            if (passable(map, sx, sz, canSwim)) {
                nx = sx;
                nz = sz;
            } else {
                sx = x - (dz / dist) * step;
                sz = z + (dx / dist) * step;
                if (!passable(map, sx, sz, canSwim)) {
                    stuck += gameDays;
                    return 0f;
                }
                nx = sx;
                nz = sz;
            }
        }
        face(nx - x, nz - z);
        x = nx;
        z = nz;
        stride(step);
        if (!map.isWater(Math.round(x), Math.round(z))) {
            stuck = Math.max(0f, stuck - gameDays);
        }
        return step;
    }

    /** Water shallow enough to cross on foot: anything but the deeps. */
    public static boolean wadeable(BattleMap map, float px, float pz) {
        int max = BattleMap.VERTS - 1;
        int ix = Math.round(px), iz = Math.round(pz);
        if (ix < 1 || iz < 1 || ix > max - 1 || iz > max - 1) {
            return false;
        }
        return map.terrain(ix, iz) != WorldMap.Terrain.DEEP;
    }

    public static boolean passable(BattleMap map, float px, float pz, boolean canSwim) {
        int max = BattleMap.VERTS - 1;
        if (px < 1f || pz < 1f || px > max - 1f || pz > max - 1f) {
            return false;
        }
        return canSwim || !map.isWater(Math.round(px), Math.round(pz));
    }
}
