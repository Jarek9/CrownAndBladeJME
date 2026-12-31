package com.crownandblade.render;

import com.crownandblade.render.bake.Structures;
import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Course;
import com.crownandblade.world.Landmarks;
import com.crownandblade.world.Unit;
import com.crownandblade.world.Warband;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Who comes to the old places: pilgrims to a shrine, who kneel, light a
 * candle and go on their way, and the ravens that live in a ruin.
 *
 * Scenery, like the children in the yard. Nobody here is counted by any
 * village and nothing is saved; a place nobody has looked at yet starts out
 * as if it had been like this all day.
 */
final class Haunts {

    // ----------------------------------------------------------- the shrine

    static final class Pilgrim {
        final int look;
        final boolean staff;
        float x, z, seen, walked, turned = -1f;
        int facing;
        boolean walking;
        final Course course = new Course();
        /** Points he goes by; how far along he is; and seconds he has been at what he stopped for. */
        final List<float[]> way = new ArrayList<>();
        int next;
        float at;
        /** Which of the places before the shrine is his; -1 once he has left it. */
        int place;
        /** Seconds he prays, once down. */
        final float prays;
        Doing doing = Doing.COMES;
        boolean lit;

        Pilgrim(int look, boolean staff, int place, float prays) {
            this.look = look;
            this.staff = staff;
            this.place = place;
            this.prays = prays;
        }
    }

    enum Doing { COMES, KNEELS, TO_CANDLES, LIGHTS, GOES }

    static final class Shrine {
        final Landmarks.Site site;
        final List<Pilgrim> pilgrims = new ArrayList<>();
        /** Where they come from and go to, the likeliest first: {x, z}. */
        final List<float[]> ways = new ArrayList<>();
        /** Seconds each candle has yet to burn, 0 for one that is out. */
        final float[] candles = new float[Structures.CANDLES];
        /** The stone they stand on. */
        final float stoneX, stoneZ;
        final Random rng;
        float wait = 1f;

        Shrine(Landmarks.Site site, BattleMap map) {
            this.site = site;
            rng = new Random((long) (site.x * 7919) * 31 + (long) (site.z * 6151));
            float[] stone = Structures.spot(1, Monuments.SLAB_X, 0, Monuments.SLAB_Z);
            stoneX = site.x + stone[0];
            stoneZ = site.z + stone[2];
            for (int k = 0; k < 4; k++) {
                candles[k] = BURNS * (0.2f + 0.8f * rng.nextFloat());
            }
            ways(map);
        }

        private void ways(BattleMap map) {
            List<float[]> found = new ArrayList<>();
            for (int k = 0; k < 24; k++) {
                double a = k * Math.PI / 12;
                float dx = (float) Math.cos(a), dz = (float) Math.sin(a), road = 0f;
                boolean open = true;
                for (float d = 3.0f; d <= FAR && open; d += 0.7f) {
                    float px = site.x + dx * d, pz = site.z + dz * d;
                    open = Unit.passable(map, px, pz, false) && map.coverAt(px, pz) < 0.6f && !map.reservedAt(px, pz);
                    road += map.tracks().roadAt(px, pz);
                }
                if (open) {
                    found.add(new float[]{site.x + dx * FAR, site.z + dz * FAR, road});
                }
            }
            found.sort((p, q) -> Float.compare(q[2], p[2]));
            for (float[] f : found) {
                boolean apart = ways.size() < 4;
                for (float[] w : ways) {
                    apart &= Math.hypot(w[0] - f[0], w[1] - f[1]) > FAR * 0.7;
                }
                if (apart) {
                    ways.add(f);
                }
            }
        }

        int burning() {
            int n = 0;
            for (float c : candles) {
                n += c > 0f ? 1 : 0;
            }
            return n;
        }

        /** The spot before the shrine where the k-th of them kneels. */
        float[] place(int k) {
            float[] at = Structures.spot(1, k == 0 ? 0 : k == 1 ? 2.55 : -0.65, 0, k == 0 ? 2.5 : k == 1 ? 2.6 : 4.1);
            return new float[]{site.x + at[0], site.z + at[2]};
        }
    }

    /** Seconds one candle burns; how far off a pilgrim comes into sight; how fast he walks. */
    private static final float BURNS = 150f, FAR = 13f, WALK = 1.25f;
    /** Seconds it takes to get down on the knees, and to light a candle. */
    static final float DOWN = 1.3f, LIGHTING = 3.4f;

    // ------------------------------------------------------------- the ruin

    static final class Raven {
        /** Which ledge he sits on or is flying to; 0 on it .. 1 just taken off. */
        int ledge;
        float x, y, z, hx = 1f, hz, fromX, fromY, fromZ;
        float air, last, beat, poseLeft, stays;
        /** How far he has risen to his place in the circle, 0..1. */
        float up;
        int pose;

        boolean flies() {
            return air > 0f;
        }
    }

    static final class Ruin {
        final float x, z;
        /** Where they may sit: {x, y, z} from the middle. */
        final List<float[]> ledges;
        final List<Raven> ravens = new ArrayList<>();
        final Random rng;
        /** Seconds more they stay up, frightened. */
        float alarm, call = 3f;
        /** How far they are up and circling, 0..1. */
        float up;
        float round;

        Ruin(float x, float z, List<float[]> ledges, int fewest) {
            this.x = x;
            this.z = z;
            this.ledges = ledges;
            rng = new Random((long) (x * 6151) * 31 + (long) (z * 7919));
            int n = Math.min(ledges.size() - 1, fewest + rng.nextInt(3));
            for (int k = 0; k < n; k++) {
                Raven r = new Raven();
                r.ledge = free(ledges.size());
                r.stays = 3f + 22f * rng.nextFloat();
                settle(r, ledges);
                double a = rng.nextFloat() * Math.PI * 2;
                r.hx = (float) Math.cos(a);
                r.hz = (float) Math.sin(a);
                ravens.add(r);
            }
        }

        private int free(int all) {
            for (int tries = 0; ; tries++) {
                int k = rng.nextInt(all);
                boolean taken = false;
                for (Raven r : ravens) {
                    taken |= r.ledge == k;
                }
                if (!taken || tries > 60) {
                    return k;
                }
            }
        }

        private void settle(Raven r, List<float[]> ledges) {
            float[] l = ledges.get(r.ledge);
            r.x = l[0];
            r.y = l[1];
            r.z = l[2];
        }
    }

    private final List<float[]> ledges = Structures.ledges();
    private final Map<Landmarks.Site, Shrine> shrines = new IdentityHashMap<>();
    private final Map<Landmarks.Site, Ruin> ruins = new IdentityHashMap<>();
    /** Ravens that called and those that took wing since the last call: {x, z, how loud}. */
    private final List<float[]> calls = new ArrayList<>();

    List<float[]> drainCalls() {
        if (calls.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<float[]> was = new ArrayList<>(calls);
        calls.clear();
        return was;
    }

    /** Whether anyone under arms is within {@code reach} of a place. */
    static boolean troubled(List<Warband> bands, float x, float z, float reach) {
        for (Warband b : bands) {
            if (!b.alive() || b.captain.distanceTo(x, z) > 60f) {
                continue;
            }
            if (b.captain.distanceTo(x, z) < reach) {
                return true;
            }
            for (Warband.Soldier s : b.soldiers()) {
                if (s.alive() && s.distanceTo(x, z) < reach) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * @param night how far into the night, 0..1
     * @param foul  rain or snow coming down, 0..1
     */
    Shrine shrine(Landmarks.Site site, BattleMap map, List<Warband> bands, float seconds, float night, float foul) {
        Shrine s = shrines.computeIfAbsent(site, k -> new Shrine(k, map));
        boolean trouble = troubled(bands, site.x, site.z, 12f);
        for (int k = 0; k < s.candles.length; k++) {
            // Rain puts them out one by one. By night somebody has always left a couple burning.
            boolean vigil = k < 2 && night > 0.3f && foul < 0.5f;
            s.candles[k] = vigil ? Math.max(s.candles[k], 5f) : Math.max(0f, s.candles[k] - seconds * (foul > 0.6f ? 12f + 5f * k : 1f));
        }
        s.wait -= seconds;
        if (s.wait <= 0f) {
            s.wait = 5f + 13f * s.rng.nextFloat();
            if (!trouble && night < 0.35f && foul < 0.4f && !s.ways.isEmpty()) {
                come(s);
            }
        }
        for (int i = s.pilgrims.size() - 1; i >= 0; i--) {
            Pilgrim p = s.pilgrims.get(i);
            if (trouble && p.doing != Doing.GOES) {
                p.at = p.doing == Doing.KNEELS ? Math.max(p.at, DOWN + p.prays) : p.at;
                if (p.doing != Doing.KNEELS) {
                    go(s, p);
                }
            }
            if (live(s, p, seconds, trouble)) {
                s.pilgrims.remove(i);
            }
        }
        return s;
    }

    private static void come(Shrine s) {
        int place = -1;
        for (int k = 0; k < 3 && place < 0; k++) {
            boolean taken = false;
            for (Pilgrim p : s.pilgrims) {
                taken |= p.place == k;
            }
            place = taken ? -1 : k;
        }
        if (place < 0) {
            return;
        }
        Pilgrim p = new Pilgrim(s.rng.nextInt(12), s.rng.nextFloat() < 0.5f, place, 6f + 8f * s.rng.nextFloat());
        float[] from = s.ways.get(Math.min(s.ways.size() - 1, (int) (s.rng.nextFloat() * s.rng.nextFloat() * s.ways.size())));
        p.x = from[0];
        p.z = from[1];
        lead(s, p, s.place(place));
        s.pilgrims.add(p);
    }

    /** How near the middle of a shrine, and of the slab with the candles, nobody walks. */
    private static final float PLINTH = 1.4f, STONE = 1.02f;

    /** Sets him on his way to a point by the shortest way that leads neither over the shrine nor over the slab with the candles. */
    private static void lead(Shrine s, Pilgrim p, float[] to) {
        p.way.clear();
        p.next = 0;
        List<float[]> at = new ArrayList<>();
        at.add(new float[]{p.x, p.z});
        at.add(to);
        for (int k = 0; k < 24; k++) {
            float a = k % 12 * 0.5236f, r = k < 12 ? PLINTH * 1.12f : STONE * 1.12f;
            float x = (k < 12 ? s.site.x : s.stoneX) + (float) Math.cos(a) * r, z = (k < 12 ? s.site.z : s.stoneZ) + (float) Math.sin(a) * r;
            if (Math.hypot(x - s.site.x, z - s.site.z) > PLINTH && Math.hypot(x - s.stoneX, z - s.stoneZ) > STONE) {
                at.add(new float[]{x, z});
            }
        }
        int n = at.size();
        float[] far = new float[n];
        int[] by = new int[n];
        boolean[] done = new boolean[n];
        java.util.Arrays.fill(far, 1e9f);
        far[0] = 0f;
        for (int round = 0; round < n; round++) {
            int k = -1;
            for (int i = 0; i < n; i++) {
                k = !done[i] && (k < 0 || far[i] < far[k]) ? i : k;
            }
            done[k] = true;
            float[] q = at.get(k);
            for (int i = 0; i < n; i++) {
                float[] o = at.get(i);
                float way = far[k] + (float) Math.hypot(o[0] - q[0], o[1] - q[1]);
                if (!done[i] && way < far[i] && !meets(q, o, s.site.x, s.site.z, PLINTH) && !meets(q, o, s.stoneX, s.stoneZ, STONE)) {
                    far[i] = way;
                    by[i] = k;
                }
            }
        }
        for (int k = far[1] < 1e8f ? by[1] : 0; k != 0; k = by[k]) {
            p.way.add(0, at.get(k));
        }
        p.way.add(to);
    }

    /** Whether the way from a to b leads nearer to a point than so much. */
    private static boolean meets(float[] a, float[] b, float x, float z, float room) {
        float dx = b[0] - a[0], dz = b[1] - a[1], l = Math.max(1e-6f, dx * dx + dz * dz), t = Math.max(0f, Math.min(1f, ((x - a[0]) * dx + (z - a[1]) * dz) / l));
        return Math.hypot(a[0] + dx * t - x, a[1] + dz * t - z) < room;
    }

    private static void go(Shrine s, Pilgrim p) {
        p.doing = Doing.GOES;
        p.at = 0f;
        p.place = -1;
        lead(s, p, s.ways.get(s.rng.nextInt(s.ways.size())));
    }

    /** True once he is out of sight. */
    private static boolean live(Shrine s, Pilgrim p, float seconds, boolean hurry) {
        if (p.next < p.way.size()) {
            float[] to = p.way.get(p.next);
            float dx = to[0] - p.x, dz = to[1] - p.z, far = (float) Math.hypot(dx, dz);
            float step = Math.min(far, seconds * WALK * (hurry ? 1.9f : 1f));
            if (far > 1e-3f) {
                p.x += dx / far * step;
                p.z += dz / far * step;
                p.walked += step;
                p.facing = Unit.direction(dx, dz);
            }
            p.walking = true;
            if (far - step < 0.03f) {
                p.next++;
            }
            boolean leaves = p.doing == Doing.GOES && p.next >= p.way.size() - 1 && Math.hypot(p.x - s.site.x, p.z - s.site.z) > FAR - 1.8f;
            p.seen = leaves ? Math.max(0f, p.seen - seconds * 0.8f) : Math.min(1f, p.seen + seconds * 0.8f);
            return leaves && p.seen <= 0f;
        }
        p.walking = false;
        switch (p.doing) {
            case COMES:
                p.doing = Doing.KNEELS;
                p.at = 0f;
                break;
            case KNEELS:
                p.facing = Unit.direction(s.site.x - p.x, s.site.z - p.z);
                p.at += seconds;
                if (p.at > 2 * DOWN + p.prays) {
                    if (p.staff || hurry) {
                        go(s, p);
                    } else {
                        p.doing = Doing.TO_CANDLES;
                        p.place = -1;
                        float[] at = Structures.spot(1, Monuments.SLAB_X - 0.25, 0, Monuments.SLAB_Z + 1.35);
                        lead(s, p, new float[]{s.site.x + at[0], s.site.z + at[2]});
                    }
                }
                break;
            case TO_CANDLES:
                p.doing = Doing.LIGHTS;
                p.at = 0f;
                break;
            case LIGHTS:
                p.facing = Unit.direction(s.stoneX - p.x, s.stoneZ - p.z);
                p.at += seconds;
                if (!p.lit && p.at > LIGHTING * 0.55f) {
                    p.lit = true;
                    int k = 0;
                    for (int c = 1; c < s.candles.length; c++) {
                        k = s.candles[c] < s.candles[k] ? c : k;
                    }
                    s.candles[k] = BURNS;
                }
                if (p.at > LIGHTING) {
                    go(s, p);
                }
                break;
            case GOES:
            default:
                p.seen = Math.max(0f, p.seen - seconds);
                return p.seen <= 0f;
        }
        return false;
    }

    // ------------------------------------------------------------ the ravens

    Ruin ruin(Landmarks.Site site, List<Warband> bands, float seconds, float night) {
        Ruin r = ruins.computeIfAbsent(site, k -> new Ruin(k.x, k.z, ledges, 4));
        flock(r, troubled(bands, site.x, site.z, 13f) || site.owner != null, seconds, night, calls);
        return r;
    }

    private final Map<Object, Ruin> roosts = new IdentityHashMap<>();
    private final List<float[]> cries = new ArrayList<>();

    /** Gulls on the piles of a jetty, two or three where there is room; they live as the ravens of a ruin do. */
    Ruin gulls(Object jetty, float x, float z, List<float[]> heads, List<Warband> bands, float seconds, float night) {
        if (heads.size() < 2) {
            return null;
        }
        Ruin r = roosts.computeIfAbsent(jetty, k -> new Ruin(x, z, heads, 1));
        flock(r, troubled(bands, x, z, 9f), seconds, night, cries);
        return r;
    }

    /** Gulls heard since the last call: {x, z, how loud}. */
    List<float[]> drainCries() {
        if (cries.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<float[]> was = new ArrayList<>(cries);
        cries.clear();
        return was;
    }

    private void flock(Ruin r, boolean troubled, float seconds, float night, List<float[]> calls) {
        boolean was = r.alarm > 0f;
        r.alarm = troubled ? 7f : Math.max(0f, r.alarm - seconds);
        boolean fright = r.alarm > 0f;
        if (fright && !was) {
            calls.add(new float[]{r.x, r.z, 1f});
        }
        r.up = Math.max(0f, Math.min(1f, r.up + (fright ? seconds * 0.55f : -seconds * 0.4f)));
        r.round += seconds;
        r.call -= seconds;
        if (r.call <= 0f) {
            r.call = 9f + 22f * r.rng.nextFloat();
            if (night < 0.5f && r.up <= 0f) {
                calls.add(new float[]{r.x, r.z, 0.7f});
            }
        }
        for (int k = 0; k < r.ravens.size(); k++) {
            fly(r, r.ravens.get(k), k, seconds, night);
        }
    }

    private static void fly(Ruin r, Raven v, int number, float seconds, float night) {
        List<float[]> ledges = r.ledges;
        v.beat += seconds;
        if (!v.flies()) {
            v.poseLeft -= seconds;
            if (v.poseLeft <= 0f) {
                v.pose = 0;
                v.poseLeft = 0.6f + 2.4f * r.rng.nextFloat();
                if (night < 0.5f && r.rng.nextFloat() < 0.5f) {
                    // A look about him, or something picked at between the stones.
                    if (r.rng.nextFloat() < 0.45f) {
                        double a = Math.atan2(v.hz, v.hx) + (r.rng.nextFloat() - 0.5) * 2.4;
                        v.hx = (float) Math.cos(a);
                        v.hz = (float) Math.sin(a);
                    } else {
                        v.pose = 1 + r.rng.nextInt(2);
                        v.poseLeft = 0.3f + 0.4f * r.rng.nextFloat();
                    }
                }
            }
            v.stays -= night < 0.5f ? seconds : 0f;
            boolean flees = r.up > 0.06f * number && r.alarm > 0f;
            if (flees || v.stays <= 0f && r.up <= 0f) {
                v.stays = 7f + 26f * r.rng.nextFloat();
                v.fromX = v.x;
                v.fromY = v.y;
                v.fromZ = v.z;
                v.ledge = r.free(ledges.size());
                float[] to = ledges.get(v.ledge);
                v.last = 0.9f + 0.30f * (float) Math.hypot(to[0] - v.x, to[2] - v.z);
                v.air = 1f;
            }
        }
        if (!v.flies()) {
            return;
        }
        // In the air till he is where he is going - and that is nowhere while they are frightened.
        boolean aloft = r.alarm > 0f && r.up > 0.06f * number;
        v.up = Math.max(0f, Math.min(1f, v.up + (aloft ? seconds * 0.6f : -seconds * 0.45f)));
        v.air = Math.max(v.up > 0f ? Math.min(v.air, 0.35f) : 0f, v.air - seconds / v.last);
        float t = 1f - v.air, s = t * t * (3f - 2f * t);
        float[] to = ledges.get(v.ledge);
        float px = v.fromX + (to[0] - v.fromX) * s, pz = v.fromZ + (to[2] - v.fromZ) * s;
        float py = v.fromY + (to[1] - v.fromY) * s + 1.5f * (float) Math.sin(Math.PI * t);
        // Up and round, each on his own circle.
        float a = r.round * (0.95f - 0.05f * number) + number * 2.4f, wide = 5.2f + 0.7f * (number % 4), k = v.up * v.up * (3f - 2f * v.up);
        px += ((float) Math.cos(a) * wide - px) * k;
        pz += ((float) Math.sin(a) * wide - pz) * k;
        py += (5.6f + 0.55f * (number % 5) + 0.3f * (float) Math.sin(r.round * 1.3f + number) - py) * k;
        float dx = px - v.x, dz = pz - v.z, moved = (float) Math.hypot(dx, dz);
        if (moved > 1e-3f) {
            v.hx = dx / moved;
            v.hz = dz / moved;
        }
        v.x = px;
        v.y = py;
        v.z = pz;
        if (v.air <= 0f) {
            r.settle(v, ledges);
            v.pose = 0;
            v.poseLeft = 0.8f;
        }
    }

    /** For tests: pilgrims there, those on their knees, candles burning, ravens in the air. */
    int[] seen(Landmarks.Site site) {
        Shrine s = shrines.get(site);
        Ruin r = ruins.get(site);
        int kneel = 0, air = 0;
        if (s != null) {
            for (Pilgrim p : s.pilgrims) {
                kneel += p.doing == Doing.KNEELS ? 1 : 0;
            }
        }
        if (r != null) {
            for (Raven v : r.ravens) {
                air += v.flies() ? 1 : 0;
            }
        }
        return new int[]{s == null ? 0 : s.pilgrims.size(), kneel, s == null ? 0 : s.burning(), air};
    }
}
