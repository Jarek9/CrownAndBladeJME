package com.crownandblade.world;

/**
 * Paths worn into the ground by feet.
 *
 * Every step anyone takes scuffs the cell under them a little; the grass
 * grows back slowly. Where villagers walk the same way every day - house to
 * field, field to woods, woods to the square - a footpath appears, and a
 * marching army leaves a churned road behind it that fades over the weeks.
 * Nobody draws these paths: they are a record of where the life of the
 * region actually goes.
 *
 * A worn path is also easier going. Walkers move a little faster on it, so
 * the routes a village uses become the routes an army prefers, as roads did.
 */
public final class Tracks implements java.io.Serializable {
    private static final long serialVersionUID = 1L;

    /** World units per wear cell: a path is about two units wide. */
    public static final int CELL = 2;
    public static final int SIZE = WorldMap.BATTLE_CELLS / CELL;

    /** Wear gained per unit of distance walked through a cell. */
    private static final float TREAD = 0.06f;
    /** Days for untrodden wear to fall to about a third. */
    private static final float REGROW_DAYS = 10f;
    /** How much faster the going is on a fully worn path. */
    private static final float PATH_PACE = 0.35f;

    private final float[] wear = new float[SIZE * SIZE];
    /**
     * Roads between the villages: wear that never grows over, because
     * somebody walks them every day of the year. Null in old saves.
     */
    private float[] road;
    private float regrowCarry;
    private transient int version, laid;
    /** How soaked the ground is, 0..1: mud takes the spring out of a path. */
    private transient float wet;

    public void setWet(float wet) {
        this.wet = wet;
    }

    /** Per cell, how much of the wear shows on the ground; null shows all. */
    private transient float[] shown;

    /**
     * Scuffs the ground along a step from (x0, z0) to (x1, z1). At high game
     * speed one step can cross several cells; stamping only its end left
     * paths as dotted lines.
     */
    public void tread(float x0, float z0, float x1, float z1) {
        float dx = x1 - x0, dz = z1 - z0;
        float len = (float) Math.sqrt(dx * dx + dz * dz);
        int parts = Math.max(1, (int) Math.ceil(len / (CELL * 0.5f)));
        float each = len / parts;
        for (int k = 1; k <= parts; k++) {
            float t = k / (float) parts;
            scuff(x0 + dx * t, z0 + dz * t, each);
        }
    }

    private void scuff(float x, float z, float distance) {
        int cx = (int) (x / CELL), cz = (int) (z / CELL);
        if (cx < 0 || cz < 0 || cx >= SIZE || cz >= SIZE) {
            return;
        }
        add(cz * SIZE + cx, distance * TREAD);
        // Feet stray a little either side, so a path has soft shoulders
        // rather than being one cell wide.
        float side = distance * TREAD * 0.3f;
        if (cx > 0) {
            add(cz * SIZE + cx - 1, side);
        }
        if (cx < SIZE - 1) {
            add(cz * SIZE + cx + 1, side);
        }
        if (cz > 0) {
            add((cz - 1) * SIZE + cx, side);
        }
        if (cz < SIZE - 1) {
            add((cz + 1) * SIZE + cx, side);
        }
    }

    private void add(int i, float amount) {
        float w = wear[i] + amount * (1f - wear[i] * 0.6f);
        wear[i] = w > 1f ? 1f : w;
    }

    /**
     * Ground that is already made - a paved square, a tilled field - shows no
     * worn path; feet do not turn cobbles or furrows into a dirt track.
     */
    public void setGround(VillageMask mask) {
        shown = new float[SIZE * SIZE];
        for (int cz = 0; cz < SIZE; cz++) {
            for (int cx = 0; cx < SIZE; cx++) {
                float x = (cx + 0.5f) * CELL, z = (cz + 0.5f) * CELL;
                float made = Math.max(mask.paving(x, z), mask.tilled(x, z));
                shown[cz * SIZE + cx] = 1f - Math.min(1f, made * 1.5f);
            }
        }
    }

    /** Pace multiplier for someone walking here: faster on a path, slower in mud. */
    public float pace(float x, float z) {
        int cx = (int) (x / CELL), cz = (int) (z / CELL);
        if (cx < 0 || cz < 0 || cx >= SIZE || cz >= SIZE) {
            return 1f;
        }
        float w = wear[cz * SIZE + cx];
        // Soaked ground drags at every foot, and a beaten path turns to mud
        // - the busier it was, the worse.
        float mud = 1f - 0.12f * wet;
        // Only a real path helps; a few scuffs in the grass do not.
        return w < 0.25f ? mud
                : mud * (1f + PATH_PACE * (1f - wet * 0.9f) * Math.min(1f, (w - 0.25f) / 0.5f));
    }

    /**
     * Lays a stretch of road from (x0, z0) to (x1, z1): a beaten crown about
     * two units wide with softer verges, worn at once and kept worn.
     */
    public void layRoad(float x0, float z0, float x1, float z1) {
        if (road == null) {
            road = new float[SIZE * SIZE];
        }
        float dx = x1 - x0, dz = z1 - z0;
        float len = (float) Math.sqrt(dx * dx + dz * dz);
        int parts = Math.max(1, (int) Math.ceil(len / (CELL * 0.5f)));
        for (int k = 0; k <= parts; k++) {
            float t = k / (float) parts;
            int cx = (int) ((x0 + dx * t) / CELL), cz = (int) ((z0 + dz * t) / CELL);
            for (int oz = -1; oz <= 1; oz++) {
                for (int ox = -1; ox <= 1; ox++) {
                    int x = cx + ox, z = cz + oz;
                    if (x < 0 || z < 0 || x >= SIZE || z >= SIZE) {
                        continue;
                    }
                    float level = ox == 0 && oz == 0 ? ROAD_CROWN : (ox == 0 || oz == 0) ? ROAD_VERGE : 0f;
                    int i = z * SIZE + x;
                    road[i] = Math.max(road[i], level);
                    wear[i] = Math.max(wear[i], level);
                }
            }
        }
        version++;
        laid++;
    }

    /** How much road there is under a point, 0 none .. ROAD_CROWN on the crown. */
    public float roadAt(float x, float z) {
        if (road == null) {
            return 0f;
        }
        int cx = (int) (x / CELL), cz = (int) (z / CELL);
        if (cx < 0 || cz < 0 || cx >= SIZE || cz >= SIZE) {
            return 0f;
        }
        return road[cz * SIZE + cx];
    }

    /** Changes when a road is laid, and not otherwise. */
    public int roadStamp() {
        return laid;
    }

    public boolean hasRoads() {
        return road != null;
    }

    /** Wear of a road's crown: a well-trodden path, not yet bare earth. */
    public static final float ROAD_CROWN = 0.8f;
    private static final float ROAD_VERGE = 0.2f;

    public float wearAt(int cx, int cz) {
        return wear[cz * SIZE + cx];
    }

    /**
     * Lets the grass come back. Applied in steps of a quarter day, since the
     * whole field is touched each time.
     */
    public void advance(float days) {
        regrowCarry += days;
        if (regrowCarry < 0.25f) {
            return;
        }
        float keep = (float) Math.exp(-regrowCarry / REGROW_DAYS);
        regrowCarry = 0f;
        for (int i = 0; i < wear.length; i++) {
            float w = wear[i];
            if (w > 0f) {
                w *= keep;
                w = w < 0.004f ? 0f : w;
                wear[i] = road != null && road[i] > w ? road[i] : w;
            }
        }
        version++;
    }

    /** Changes whenever the grass has regrown, so a renderer knows to re-upload. */
    public int version() {
        return version;
    }

    /** Copies the wear into a byte per cell, for the ground shader. */
    public void toBytes(java.nio.ByteBuffer out) {
        out.clear();
        for (int i = 0; i < wear.length; i++) {
            float w = shown == null ? wear[i] : wear[i] * shown[i];
            out.put((byte) Math.round(w * 255f));
        }
        out.flip();
    }
}
