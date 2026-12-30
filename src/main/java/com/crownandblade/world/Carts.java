package com.crownandblade.world;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * The carts of the villages' own traders.
 *
 * A man with a sack on his back says little about what he is carrying. A
 * trader walks ahead with a mule on a halter, and the mule draws a two-wheeled
 * cart with his goods in it: grain, logs, ore or fleeces on the way out, and
 * what he was paid on the way home.
 *
 * Only for show: where a trader is, how fast he goes and what is robbed from
 * him is decided without the cart, so it is not saved.
 */
public final class Carts {

    /** What lies in a cart, in the order it is drawn in Structures.cart. */
    public static final int EMPTY = 0, GRAIN = 1, LOGS = 2, ORE = 3, FLEECES = 4;

    /** Length of the halter, in units. */
    private static final float HALTER = 2.3f;
    /** Game days without a pull before the mule counts as standing. */
    private static final float HALT = 0.06f;
    /** How far past the middle between two of the eight ways it must turn to be drawn the other way. */
    private static final float STICK = 0.12f;

    public static final class Cart {
        public final Settlement.Villager trader;
        /** The middle of the axle, and the mule. */
        public float x, z, muleX, muleZ;
        public int facing, muleFacing;
        public float turned = -1f, muleTurned = -1f;
        public final Course course = new Course(), muleCourse = new Course();
        /** Ground the wheels have rolled over. */
        public float rolled;
        public int load;
        /** 0..1: it comes and goes at the villages, where it is put away. */
        public float seen;
        public final Posture posture;

        private float still = 1f;

        Cart(Settlement.Villager trader) {
            this.trader = trader;
            posture = new Posture((int) (trader.x * 7351f) ^ (int) (trader.z * 5119f));
        }

        public boolean moving() {
            return still < HALT;
        }
    }

    /** From the axle to the middle of the mule; ticks of its legs to a unit of ground; round one wheel. */
    private final float shafts, ticks, wheel;
    private final Map<Settlement.Villager, Cart> carts = new IdentityHashMap<>();
    private final List<Cart> all = new ArrayList<>();
    private final List<float[]> creaks = new ArrayList<>();

    /** All as it is drawn: Structures.CART_SHAFTS and CART_WHEEL, Animals.ticks. */
    public Carts(float shafts, float ticks, float wheel) {
        this.shafts = shafts;
        this.ticks = ticks;
        this.wheel = wheel;
    }

    public List<Cart> all() {
        return all;
    }

    /** Where an axle creaked since the last call: {x, z}. */
    public List<float[]> drainCreaks() {
        if (creaks.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<float[]> out = new ArrayList<>(creaks);
        creaks.clear();
        return out;
    }

    public void advance(float gameDays, float seconds, Settlements settlements) {
        for (Settlement s : settlements.all()) {
            for (Settlement.Villager v : s.villagers) {
                if (v.tradeTo != null && v.alive() && !v.militia && !v.hasBoat && v.cart == null) {
                    Cart c = new Cart(v);
                    hitch(c);
                    v.cart = c;
                    carts.put(v, c);
                    all.add(c);
                }
            }
        }
        for (Iterator<Cart> i = all.iterator(); i.hasNext(); ) {
            Cart c = i.next();
            Settlement.Villager v = c.trader;
            boolean over = v.tradeTo == null || !v.alive() || v.militia || !v.home.villagers.contains(v);
            if (over) {
                // Unhitched and put away, or left standing on the road.
                v.cart = null;
                carts.remove(v);
                c.seen -= seconds * 0.6f;
                c.still = 1f;
                c.posture.update(seconds, false, false, 0f, false, 0f);
                if (c.seen <= 0f) {
                    i.remove();
                }
                continue;
            }
            c.seen = Math.min(1f, c.seen + seconds * 0.8f);
            c.load = load(v);
            follow(c, gameDays, seconds);
        }
    }

    /** What he has with him: his own goods out, the price of them home, or the goods again when nobody bought. */
    static int load(Settlement.Villager v) {
        if (v.load < 0.5f) {
            return EMPTY;
        }
        int kind = v.cargo;
        if (v.tradeBack) {
            // Timber and the rest are paid for in grain, grain in timber.
            kind = v.cargo == 0 ? 1 : v.cargo > 0 || v.cargo == Settlements.UNSOLD_FOOD ? 0 : -v.cargo;
        }
        return kind == 0 ? GRAIN : kind == 1 ? LOGS : kind == 2 ? ORE : FLEECES;
    }

    /** Lines the three up behind him, facing the way he means to go. */
    private void hitch(Cart c) {
        float dx = c.trader.targetX - c.trader.x, dz = c.trader.targetZ - c.trader.z;
        float far = (float) Math.hypot(dx, dz);
        dx = far < 0.1f ? 1f : dx / far;
        dz = far < 0.1f ? 0f : dz / far;
        c.muleX = c.trader.x - dx * HALTER;
        c.muleZ = c.trader.z - dz * HALTER;
        c.x = c.muleX - dx * shafts;
        c.z = c.muleZ - dz * shafts;
        c.facing = c.muleFacing = Unit.direction(dx, dz);
        c.turned = c.muleTurned = -1f;
    }

    private void follow(Cart c, float gameDays, float seconds) {
        float dx = c.trader.x - c.muleX, dz = c.trader.z - c.muleZ, far = (float) Math.hypot(dx, dz);
        if (far > 12f) {
            hitch(c);
            return;
        }
        float walked = 0f;
        c.still += gameDays;
        if (far > HALTER) {
            walked = far - HALTER;
            c.muleX += dx / far * walked;
            c.muleZ += dz / far * walked;
            c.still = 0f;
        }
        // The cart goes where its shafts are drawn, and turns after the mule.
        float sx = c.muleX - c.x, sz = c.muleZ - c.z, long_ = (float) Math.hypot(sx, sz);
        if (long_ > 1e-4f) {
            float pull = long_ - shafts;
            c.x += sx / long_ * pull;
            c.z += sz / long_ * pull;
            float before = c.rolled;
            c.rolled += pull;
            if (Math.floor(before / wheel) != Math.floor(c.rolled / wheel)) {
                creaks.add(new float[]{c.x, c.z});
            }
            c.facing = way(c.facing, sx, sz);
            // Between the shafts it cannot stand far across them.
            c.muleFacing = way(c.muleFacing, sx / long_ + 0.6f * dx / Math.max(far, 0.01f),
                    sz / long_ + 0.6f * dz / Math.max(far, 0.01f));
        }
        c.posture.update(seconds, c.moving(), false, walked * ticks, false, c.still > 0.3f ? 0.6f : 0f);
    }

    /** The nearest of the eight ways, but the one it has unless another is clearly nearer. */
    private static int way(int now, float dx, float dz) {
        double at = Math.atan2(dx - dz, dx + dz) / (Math.PI / 4);
        double off = at - now;
        off -= 8 * Math.rint(off / 8);
        return Math.abs(off) < 0.5 + STICK ? now : Unit.direction(dx, dz);
    }
}
