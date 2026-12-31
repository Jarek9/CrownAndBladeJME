package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Settlement;
import com.crownandblade.world.Unit;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * The people at the stalls: a seller behind each, and buyers who come up,
 * look the goods over, haggle and go off with a basket.
 *
 * Scenery, like the night watch: nobody the village counts, and nothing in
 * the world knows of them. WorldSprites draws them.
 */
final class Bazaar {

    /** Units a second they stroll. */
    private static final float PACE = 1.9f;
    /** Where the stall of a square stands from the middle of it, and the two of a market by the road. */
    static final float SQUARE_X = -4.4f, SQUARE_Z = 0.6f;
    static final float[][] MARKET = {{-0.9f, 2.1f}, {0.8f, -2.1f}};

    static final class Stall {
        /** Where the seller stands, and the middle of the counter's front. */
        final float x, z, sellerX, sellerZ, frontX, frontZ;

        Stall(float x, float z, float wide) {
            this.x = x;
            this.z = z;
            // A stall is open toward +x (Squares.booth). He keeps to the end of the counter, where the awning does not hide him.
            sellerX = x - 0.62f;
            sellerZ = z + wide - 0.30f;
            frontX = x + 1.85f;
            frontZ = z;
        }

        /** Buyers at the counter just now. */
        int served;
    }

    static final class Buyer {
        float x, z, turned = -1f, walked, seen, wait;
        int facing, look;
        boolean female, walking, bought;
        final com.crownandblade.world.Course course = new com.crownandblade.world.Course();
        private final List<float[]> way = new ArrayList<>();
        private Stall at;
        private int place;
    }

    static final class Crowd {
        final Stall[] stalls;
        final List<Buyer> buyers = new ArrayList<>();
        private final float x, z;
        private final Settlement village;
        private final Random rng;
        private float next;
        /** How far out from the counter one turns to it: less on a square, with the well close by. */
        private final float aside;

        private Crowd(float x, float z, Settlement village, Stall... stalls) {
            this.x = x;
            this.z = z;
            this.village = village;
            aside = village == null ? 1.2f : 0.35f;
            this.stalls = stalls;
            rng = new Random(Float.floatToIntBits(x) * 31L + Float.floatToIntBits(z));
        }
    }

    private final Map<Object, Crowd> all = new IdentityHashMap<>();

    /** The crowd at a market by the road, whose two stalls stand as Squares has them. */
    Crowd market(Object site, float x, float z) {
        return all.computeIfAbsent(site, k -> new Crowd(x, z, null,
                new Stall(x + MARKET[0][0], z + MARKET[0][1], Squares.WIDE), new Stall(x + MARKET[1][0], z + MARKET[1][1], Squares.WIDE)));
    }

    /** The crowd at the one stall on a village's square. */
    Crowd square(Settlement s, float x, float z) {
        return all.computeIfAbsent(s, k -> new Crowd(x, z, s, new Stall(x, z, Squares.room(s, x, z) ? Squares.WIDE : Squares.NARROW)));
    }

    /** @param most how many buyers there may be at once; those there go home when it is none */
    void update(Crowd c, float seconds, int most, BattleMap map) {
        c.next -= seconds;
        if (c.buyers.size() < most && c.next <= 0f) {
            c.next = 1.5f + c.rng.nextFloat() * 5f;
            arrive(c, map);
        }
        for (Stall s : c.stalls) {
            s.served = 0;
        }
        for (Iterator<Buyer> i = c.buyers.iterator(); i.hasNext(); ) {
            Buyer b = i.next();
            b.walking = false;
            if (!b.way.isEmpty()) {
                b.seen = Math.min(1f, b.seen + seconds * 1.2f);
                walk(b, PACE * seconds);
            } else if (b.at != null) {
                // Before the counter: faces the goods, and takes his time.
                b.at.served++;
                b.facing = Unit.direction(-1f, 0f);
                b.wait -= seconds;
                if (b.wait <= 0f || most == 0) {
                    leave(c, b, map);
                }
            } else {
                b.seen -= seconds * 1.2f;
                if (b.seen <= 0f) {
                    i.remove();
                }
            }
        }
    }

    private static void walk(Buyer b, float step) {
        float[] to = b.way.get(0);
        float dx = to[0] - b.x, dz = to[1] - b.z, far = (float) Math.hypot(dx, dz);
        if (far <= step) {
            b.x = to[0];
            b.z = to[1];
            b.way.remove(0);
            return;
        }
        b.x += dx / far * step;
        b.z += dz / far * step;
        b.walked += step;
        b.walking = true;
        b.facing = Unit.direction(dx, dz);
    }

    private void arrive(Crowd c, BattleMap map) {
        Stall s = c.stalls[c.rng.nextInt(c.stalls.length)];
        int place = free(c, s);
        if (place < 0) {
            return;
        }
        float px = s.frontX, pz = s.frontZ + (place - 0.5f) * 1.5f;
        for (int k = 0; k < 6; k++) {
            float[] from = start(c);
            if (from == null || !open(c, map, from[0], from[1], px + c.aside, pz)) {
                continue;
            }
            Buyer b = new Buyer();
            b.x = from[0];
            b.z = from[1];
            b.female = c.rng.nextInt(5) < 3;
            b.look = c.rng.nextInt(12);
            b.at = s;
            b.place = place;
            b.wait = 4f + c.rng.nextFloat() * 7f;
            // Round to the front of it, then up to the counter.
            b.way.add(new float[]{px + c.aside, pz});
            b.way.add(new float[]{px, pz});
            c.buyers.add(b);
            return;
        }
    }

    /** One of the two places at a counter that nobody has or is walking to; -1 for none. */
    private static int free(Crowd c, Stall s) {
        for (int place = 0; place < 2; place++) {
            boolean taken = false;
            for (Buyer b : c.buyers) {
                taken |= b.at == s && b.place == place;
            }
            if (!taken) {
                return place;
            }
        }
        return -1;
    }

    /** Where someone comes from: a door of the village, or down the road. */
    private static float[] start(Crowd c) {
        if (c.village == null) {
            double a = -1.2 + 2.4 * c.rng.nextFloat();
            float r = 8f + 3f * c.rng.nextFloat();
            return new float[]{c.x + (float) Math.cos(a) * r, c.z + (float) Math.sin(a) * r};
        }
        List<Settlement.House> houses = c.village.houses;
        if (houses.isEmpty()) {
            return null;
        }
        Settlement.House h = houses.get(c.rng.nextInt(houses.size()));
        float dx = c.village.x - h.x, dz = c.village.z - h.z, far = Math.max(0.1f, (float) Math.hypot(dx, dz));
        return h.ruined ? null : new float[]{h.x + dx / far * 2.9f, h.z + dz / far * 2.9f};
    }

    private void leave(Crowd c, Buyer b, BattleMap map) {
        b.at = null;
        b.bought = c.rng.nextInt(3) > 0;
        // Off by the way he came or another like it.
        b.way.add(new float[]{b.x + c.aside, b.z});
        for (int k = 0; k < 8; k++) {
            float[] to = start(c);
            if (to != null && open(c, map, b.x + c.aside, b.z, to[0], to[1])) {
                b.way.add(to);
                return;
            }
        }
    }

    private static boolean open(Crowd c, BattleMap map, float ax, float az, float bx, float bz) {
        for (int k = 0; k <= 6; k++) {
            int ix = Math.round(ax + (bx - ax) * k / 6f), iz = Math.round(az + (bz - az) * k / 6f);
            if (ix < 1 || iz < 1 || ix >= BattleMap.VERTS - 1 || iz >= BattleMap.VERTS - 1 || map.isWater(ix, iz)) {
                return false;
            }
        }
        return clear(c, ax, az, bx, bz);
    }

    /** Whether a straight walk keeps off the walls, the well, and the backs of the stalls. */
    private static boolean clear(Crowd c, float ax, float az, float bx, float bz) {
        for (Stall s : c.stalls) {
            if (near(s.x, s.z, ax, az, bx, bz) < 1.7f) {
                return false;
            }
        }
        if (c.village == null) {
            return true;
        }
        if (near(c.village.x, c.village.z, ax, az, bx, bz) < 1.6f) {
            return false;
        }
        for (Settlement.House h : c.village.houses) {
            if (near(h.x, h.z, ax, az, bx, bz) < 2.4f) {
                return false;
            }
        }
        return true;
    }

    /** Distance of a point from a stretch of path. */
    private static float near(float x, float z, float ax, float az, float bx, float bz) {
        float dx = bx - ax, dz = bz - az, len = dx * dx + dz * dz;
        float t = len < 1e-6f ? 0f : Math.max(0f, Math.min(1f, ((x - ax) * dx + (z - az) * dz) / len));
        return (float) Math.hypot(ax + dx * t - x, az + dz * t - z);
    }
}
