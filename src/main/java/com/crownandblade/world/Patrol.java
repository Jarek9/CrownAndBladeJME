package com.crownandblade.world;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;

/**
 * A band on its rounds: from one of its lord's villages and markets to the
 * next, a while at each, for as long as it is given no other order. Raiders
 * it meets on the way it takes on by itself, when it is a match for them.
 */
public final class Patrol implements java.io.Serializable {

    private static final long serialVersionUID = 1L;

    /** Places on one round at most, and how far off they may lie. */
    private static final int MOST = 5;
    private static final float ROUND = 150f;
    /** Game days at each place. */
    private static final float STAY = 0.7f;
    /** An enemy this close is gone for; one this far off the round is let go. */
    private static final float SIGHT = 70f, CHASE = 80f;
    /** How much stronger than all the enemies about he must be to go for one; and to keep at it. */
    private static final float MATCH = 1.25f, KEEP_AT = 0.9f;

    public final Warband band;
    /** The round, as {x, z, reach}: near enough to a place is there. */
    private final List<float[]> stops;
    private int at;
    private float waited;
    private boolean chasing;
    /** The enemy he last went for, and how long ago that was told. */
    private transient Warband engaged;
    private transient float sinceNews;
    /** Stronger enemies he has already reported. */
    private transient Warband reported;

    /** What a patrol has to say. */
    public static final class News {
        public final Warband band, foe;
        /** He goes for the enemy; false when he only reports one too strong for him. */
        public final boolean engages;

        News(Warband band, Warband foe, boolean engages) {
            this.band = band;
            this.foe = foe;
            this.engages = engages;
        }
    }

    private Patrol(Warband band, List<float[]> stops) {
        this.band = band;
        this.stops = stops;
    }

    /** The places of the round in order, as {x, z, reach}. */
    public List<float[]> stops() {
        return java.util.Collections.unmodifiableList(stops);
    }

    public int places() {
        return stops.size();
    }

    /**
     * Lays out a round of the places of the band's side nearest to it,
     * starting with {@code first} when given.
     *
     * @return the patrol, or null with fewer than two places to go between
     */
    static Patrol of(Warband band, BattleMap map, Settlements settlements, Landmarks.Site first) {
        float cx = first == null ? band.x() : first.x, cz = first == null ? band.z() : first.z;
        List<float[]> near = new ArrayList<>();
        for (Settlement s : settlements.all()) {
            if (s.owner == band.faction && s.population() > 0 && s.reachable) {
                near.add(new float[]{s.x, s.z, s.radius + 3f});
            }
        }
        for (Landmarks.Site l : map.landmarks().all()) {
            if (l.kind == Landmarks.Kind.MARKET && l.owner == band.faction) {
                near.add(new float[]{l.x, l.z, 6f});
            }
        }
        near.removeIf(p -> Math.hypot(p[0] - cx, p[1] - cz) > ROUND);
        near.sort((a, b) -> Double.compare(Math.hypot(a[0] - cx, a[1] - cz), Math.hypot(b[0] - cx, b[1] - cz)));
        List<float[]> stops = new ArrayList<>(near.subList(0, Math.min(MOST, near.size())));
        if (stops.size() < 2) {
            return null;
        }
        // Round in a ring, not back and forth across the middle.
        float mx = 0f, mz = 0f;
        for (float[] p : stops) {
            mx += p[0] / stops.size();
            mz += p[1] / stops.size();
        }
        float ox = mx, oz = mz;
        float[] start = stops.get(0);
        stops.sort((a, b) -> Double.compare(Math.atan2(a[1] - oz, a[0] - ox), Math.atan2(b[1] - oz, b[0] - ox)));
        Patrol p = new Patrol(band, stops);
        p.at = stops.indexOf(start);
        return p;
    }

    /** @return what there is to tell, or null */
    News advance(float gameDays, List<Warband> bands, Settlements settlements, BiPredicate<Faction, Faction> peace) {
        if (!band.alive() || band.retreating) {
            return null;
        }
        float[] stop = stops.get(at);
        sinceNews += gameDays;
        boolean spent = band.condition() < 0.45f || band.captain.health < band.captain.maxHealth * 0.4f;
        if (chasing && spent) {
            // Getting the worst of it: he breaks off for the nearest place
            // on the round, and lets raiders be until the wounds close.
            chasing = false;
            at = nearestStop();
            stop = stops.get(at);
            band.retreatTo(stop[0], stop[1]);
            return null;
        }
        if (chasing) {
            Warband foe = band.enemy();
            if (foe != null && foe.alive() && !peace.test(band.faction, foe.faction)
                    && band.captain.distanceTo(stop[0], stop[1]) < ROUND + CHASE
                    && band.captain.distanceTo(foe.captain) < CHASE && band.might() >= against(foe, bands, peace) * KEEP_AT) {
                return null;
            }
            chasing = false;
        }
        Warband foe = spent ? null : foe(bands, peace);
        if (foe != null) {
            if (band.captain.distanceTo(foe.captain) < SIGHT * 0.7f
                    && band.might() >= against(foe, bands, peace) * MATCH) {
                chasing = true;
                band.orderAttack(foe);
                boolean again = foe == engaged && sinceNews < 6f;
                engaged = foe;
                sinceNews = 0f;
                return again ? null : new News(band, foe, true);
            }
            if (band.might() >= against(foe, bands, peace) * MATCH) {
                // One he could take, but not near enough yet to leave the round for.
                return march(gameDays, settlements, stop);
            }
            // Too strong: he keeps out of the way, toward whichever place on
            // the round is farthest from them.
            int away = farthestStop(foe);
            if (away != at) {
                at = away;
                waited = 0f;
                band.retreatTo(stops.get(at)[0], stops.get(at)[1]);
            }
            if (reported != foe) {
                reported = foe;
                return new News(band, foe, false);
            }
            stop = stops.get(at);
        }
        return march(gameDays, settlements, stop);
    }

    /** On to the next place, or the while he spends at this one. */
    private News march(float gameDays, Settlements settlements, float[] stop) {
        if (band.captain.distanceTo(stop[0], stop[1]) < stop[2]) {
            if (waited == 0f) {
                supply(settlements);
            }
            waited += gameDays;
            // A battered band rests where it is until it is fit to go on.
            if (waited >= STAY && band.condition() > 0.6f) {
                waited = 0f;
                at = (at + 1) % stops.size();
            }
            return null;
        }
        if (!band.headingFor(stop[0], stop[1])) {
            band.orderMove(stop[0], stop[1]);
        }
        return null;
    }

    /** The strength of an enemy and of every other enemy near enough to come to his help. */
    private float against(Warband foe, List<Warband> bands, BiPredicate<Faction, Faction> peace) {
        float sum = 0f;
        for (Warband b : bands) {
            if (b.alive() && b.faction != band.faction && !peace.test(band.faction, b.faction)
                    && b.captain.distanceTo(foe.captain) < 50f) {
                sum += b.might();
            }
        }
        return sum;
    }

    private int farthestStop(Warband foe) {
        int best = at;
        float bestD = -1f;
        for (int i = 0; i < stops.size(); i++) {
            float d = foe.captain.distanceTo(stops.get(i)[0], stops.get(i)[1])
                    - 0.5f * band.captain.distanceTo(stops.get(i)[0], stops.get(i)[1]);
            if (d > bestD) {
                bestD = d;
                best = i;
            }
        }
        return best;
    }

    private int nearestStop() {
        int best = at;
        float bestD = Float.MAX_VALUE;
        for (int i = 0; i < stops.size(); i++) {
            float d = band.captain.distanceTo(stops.get(i)[0], stops.get(i)[1]);
            if (d < bestD) {
                bestD = d;
                best = i;
            }
        }
        return best;
    }

    private Warband foe(List<Warband> bands, BiPredicate<Faction, Faction> peace) {
        Warband best = null;
        float bestD = SIGHT;
        for (Warband b : bands) {
            if (b.faction == band.faction || !b.alive() || b.dissolved || peace.test(band.faction, b.faction)
                    || Concealment.inHiding(band.map(), b.captain)) {
                continue;
            }
            float d = band.captain.distanceTo(b.captain);
            if (d < bestD) {
                bestD = d;
                best = b;
            }
        }
        return best;
    }

    /** In one of his lord's villages and short of food, he fills the bags. */
    private void supply(Settlements settlements) {
        if (band.food < (band.strength() + 1) * 3f) {
            Settlement s = band.villageInReach(settlements);
            if (s != null && s.owner == band.faction && s.food > s.population() * 3f) {
                band.takeFood(s);
            }
        }
    }
}
