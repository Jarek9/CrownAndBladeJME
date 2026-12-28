package com.crownandblade.render;

import com.crownandblade.core.GameClock;
import com.crownandblade.render.bake.Animals;
import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Settlement;
import com.crownandblade.world.Settlements;
import com.crownandblade.world.Unit;
import com.crownandblade.world.Warband;
import com.jme3.math.ColorRGBA;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Gulls along the shore, ducks on the lakes and the still reaches, an eagle
 * over the heights: birds that keep to one kind of country.
 *
 * Gulls wheel over the surf, follow a fisherman's boat, and settle on the
 * water or the beach for a while; ducks swim about and tip up to feed, and
 * fly off to other water when someone comes too near, and south for the
 * winter; an eagle sails in wide rings. Their voices come from where they
 * are. Scenery, as the flocks of {@link Birds} are, and drawn with them.
 */
final class Fowl {

    /** What a call is made by; the first number of each of {@link #drainCalls}. */
    static final int GULL = 0, DUCK = 1, EAGLE = 2;

    private static final float GULL_SPEED = 5.5f, DUCK_SPEED = 10f, EAGLE_SPEED = 5f;
    private static final float GULL_SCARE = 7f, DUCK_SCARE = 9f;
    private static final int GULLS = 5, DUCKS = 5, EAGLES = 2;
    /** How far apart the points of the land are looked at when it is first read. */
    private static final int GRAIN = 5;
    /** Over the water line a hill must stand for an eagle to care for it. */
    private static final float HIGH = 13f;

    private enum State { ALOFT, LANDING, DOWN }

    private static final class Bird {
        final Animals.Fowl kind;
        final float phase, rate, wide;
        float x, y, z, heading, turning;
        /** Its own place about the middle of the party. */
        float ox, oz;
        State state = State.ALOFT;
        /** Down on land rather than afloat. */
        boolean ashore;
        int pose = Animals.FOWL_AFLOAT;
        float poseLeft, beat;

        Bird(Animals.Fowl kind, Random r) {
            this.kind = kind;
            phase = r.nextFloat() * 6.2832f;
            rate = 0.88f + r.nextFloat() * 0.24f;
            wide = 0.7f + r.nextFloat() * 0.6f;
        }
    }

    private static final class Party {
        final int what;
        final List<Bird> birds = new ArrayList<>();
        /** The middle of it, and where that is going. */
        float x, z, tx, tz;
        boolean down, leaving;
        /** Seconds until it does something else, and until it is heard next. */
        float left, call;
        Settlement.Villager boat;

        Party(int what) {
            this.what = what;
        }
    }

    private final BattleMap map;
    private final Random rng;
    private final List<Party> parties = new ArrayList<>();
    /** Places that suit each: water by the shore, still water, high ground. */
    private final List<float[]> shores = new ArrayList<>(), waters = new ArrayList<>(), heights = new ArrayList<>();
    private final List<float[]> calls = new ArrayList<>(), rises = new ArrayList<>(), rings = new ArrayList<>();
    private boolean begun;
    private float spawn;

    Fowl(BattleMap map, long seed) {
        this.map = map;
        rng = new Random(seed ^ 0xF0517L);
        for (int z = 8; z < BattleMap.VERTS - 8; z += GRAIN) {
            for (int x = 8; x < BattleMap.VERTS - 8; x += GRAIN) {
                if (wide(x, z, 2)) {
                    boolean lake = map.isLake(x, z);
                    if (!lake && map.isOpenWater(x, z)) {
                        // The sea, but within a stone's throw of the land.
                        if (!wide(x, z, 9)) {
                            shores.add(new float[]{x, z});
                        }
                    } else if (lake || map.riverDepthAt(x, z) > 0.5f) {
                        waters.add(new float[]{x, z});
                    }
                } else if (!map.isWater(x, z) && map.groundAt(x, z) - map.waterLine() > HIGH) {
                    heights.add(new float[]{x, z});
                }
            }
        }
    }

    /** Water here and as far as {@code r} on every side. */
    private boolean wide(float x, float z, float r) {
        return water(x, z) && water(x + r, z) && water(x - r, z) && water(x, z + r) && water(x, z - r);
    }

    private boolean water(float x, float z) {
        return SettlementMesh.afloat(map, x, z);
    }

    /** How many places the region has for gulls, ducks and eagles. */
    int[] places() {
        return new int[]{shores.size(), waters.size(), heights.size()};
    }

    /** Calls since the last time: {who, x, z, how loud}. */
    List<float[]> drainCalls() {
        return drain(calls);
    }

    /** Where a party went up in a hurry: {x, z}. */
    List<float[]> drainRises() {
        return drain(rises);
    }

    /** Where the water was broken: {x, z, how hard}. */
    List<float[]> drainRings() {
        return drain(rings);
    }

    private static List<float[]> drain(List<float[]> from) {
        if (from.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<float[]> out = new ArrayList<>(from);
        from.clear();
        return out;
    }

    /**
     * @param foul rain or snow coming down, 0..1
     */
    void update(float tpf, float focusX, float focusZ, GameClock.Season season, float night, float foul,
                List<Warband> bands, Settlements settlements) {
        populate(tpf, focusX, focusZ, season, night, foul);
        for (int i = parties.size() - 1; i >= 0; i--) {
            Party p = parties.get(i);
            if (p.leaving) {
                p.x += Math.signum(p.tx - p.x) * Math.min(Math.abs(p.tx - p.x), tpf * speed(p.what));
                p.z += Math.signum(p.tz - p.z) * Math.min(Math.abs(p.tz - p.z), tpf * speed(p.what));
                boolean gone = true;
                for (Bird b : p.birds) {
                    fly(b, p.x + b.ox, 12f, p.z + b.oz, speed(p.what), tpf);
                    gone &= b.x < -4f || b.z < -4f || b.x > BattleMap.VERTS + 4f || b.z > BattleMap.VERTS + 4f;
                }
                if (gone) {
                    parties.remove(i);
                }
                continue;
            }
            p.left -= tpf;
            float[] scare = p.down ? threat(p, bands, settlements) : null;
            if (scare != null) {
                rise(p, scare);
            } else if (p.what == EAGLE) {
                eagle(p, tpf, focusX, focusZ);
            } else if (p.down) {
                rest(p, tpf, focusX, focusZ, night, foul, settlements);
            } else {
                travel(p, tpf, focusX, focusZ, night, foul, settlements);
            }
            speak(p, tpf, night, foul, season);
        }
    }

    // ------------------------------------------------------------- numbers

    private void populate(float tpf, float fx, float fz, GameClock.Season season, float night, float foul) {
        boolean winter = season == GameClock.Season.WINTER;
        int[] want = {shores.isEmpty() ? 0 : Math.min(GULLS, 1 + shores.size() / 30),
            winter || waters.isEmpty() ? 0 : Math.min(DUCKS, 1 + waters.size() / 20),
            heights.size() < 8 || night > 0.6f || foul > 0.3f ? 0 : winter ? 1 : Math.min(EAGLES, 1 + heights.size() / 200)};
        int[] have = new int[3];
        for (Party p : parties) {
            if (!p.leaving && ++have[p.what] > want[p.what]) {
                leave(p);
            }
        }
        spawn -= tpf;
        if (begun && spawn > 0f) {
            return;
        }
        spawn = 1.5f;
        for (int what = 0; what < 3; what++) {
            for (int n = have[what]; n < want[what]; n++) {
                add(what, fx, fz);
                if (begun) {
                    break;
                }
            }
        }
        begun = true;
    }

    private void add(int what, float fx, float fz) {
        Party p = new Party(what);
        int n = what == GULL ? 3 + rng.nextInt(4) : what == DUCK ? 3 + rng.nextInt(4) : 1;
        for (int i = 0; i < n; i++) {
            p.birds.add(new Bird(what == GULL ? Animals.Fowl.GULL : what == EAGLE ? Animals.Fowl.EAGLE
                    : i % 3 == 0 ? Animals.Fowl.DRAKE : Animals.Fowl.DUCK, rng));
        }
        head(p, fx, fz);
        if (begun) {
            // From over the edge of the region, so that nothing pops into view.
            float m = BattleMap.VERTS, t = rng.nextFloat() * m;
            int side = rng.nextInt(4);
            p.x = side == 0 ? -6f : side == 1 ? m + 6f : t;
            p.z = side == 2 ? -6f : side == 3 ? m + 6f : t;
        } else {
            p.x = p.tx;
            p.z = p.tz;
        }
        p.call = 2f + rng.nextFloat() * 8f;
        for (Bird b : p.birds) {
            slot(b, what);
            b.x = p.x + b.ox;
            b.z = p.z + b.oz;
            b.y = Math.max(0f, map.elevationAt(b.x, b.z)) + 9f;
            b.heading = rng.nextFloat() * 6.2832f;
        }
        if (!begun && what == DUCK) {
            settle(p);
            for (Bird b : p.birds) {
                b.x = p.x + b.ox;
                b.z = p.z + b.oz;
                b.y = SettlementMesh.surface(map, b.x, b.z);
                b.state = State.DOWN;
            }
            rings.clear();
        }
        parties.add(p);
    }

    private void slot(Bird b, int what) {
        double a = rng.nextFloat() * Math.PI * 2;
        float r = (0.35f + 0.65f * rng.nextFloat()) * (what == GULL ? 3.4f : 2.0f);
        b.ox = (float) Math.cos(a) * r;
        b.oz = (float) Math.sin(a) * r;
    }

    private static float speed(int what) {
        return what == GULL ? GULL_SPEED : what == DUCK ? DUCK_SPEED : EAGLE_SPEED;
    }

    /** Picks where to go next: somewhere that suits it, more often than not where the player is looking. */
    private void head(Party p, float fx, float fz) {
        List<float[]> from = p.what == GULL ? shores : p.what == DUCK ? waters : heights;
        float[] best = null;
        float score = Float.MAX_VALUE;
        for (int i = 0; i < 14; i++) {
            float[] c = from.get(rng.nextInt(from.size()));
            float near = (float) Math.hypot(c[0] - fx, c[1] - fz);
            float s = Math.max(0f, near - 25f) * (0.3f + 1.4f * rng.nextFloat()) + rng.nextFloat() * 60f;
            for (Party o : parties) {
                // Not all of them to one place.
                if (o != p && o.what == p.what && Math.hypot(o.tx - c[0], o.tz - c[1]) < 28.0) {
                    s += 120f;
                }
            }
            if (s < score) {
                score = s;
                best = c;
            }
        }
        p.tx = best[0];
        p.tz = best[1];
    }

    private void leave(Party p) {
        p.leaving = true;
        p.down = false;
        float dx = p.x - BattleMap.VERTS / 2f, dz = p.z - BattleMap.VERTS / 2f;
        // The ducks go south; the rest by the nearest edge.
        if (p.what == DUCK) {
            p.tx = BattleMap.VERTS + 60f;
            p.tz = BattleMap.VERTS + 60f;
        } else if (Math.abs(dx) > Math.abs(dz)) {
            p.tx = dx > 0 ? BattleMap.VERTS + 60f : -60f;
            p.tz = p.z;
        } else {
            p.tx = p.x;
            p.tz = dz > 0 ? BattleMap.VERTS + 60f : -60f;
        }
        for (Bird b : p.birds) {
            b.state = State.ALOFT;
        }
    }

    // ------------------------------------------------------------ behaviour

    private void travel(Party p, float tpf, float fx, float fz, float night, float foul, Settlements settlements) {
        float speed = speed(p.what);
        if (p.boat != null) {
            // Where there is a net there are scraps.
            if (p.boat.alive() && p.boat.hasBoat && water(p.boat.x, p.boat.z)) {
                p.tx = p.boat.x;
                p.tz = p.boat.z;
            } else {
                p.boat = null;
            }
        }
        float dx = p.tx - p.x, dz = p.tz - p.z, d = (float) Math.hypot(dx, dz);
        if (d > 0.01f) {
            float v = Math.min(d, speed * 0.75f * tpf);
            p.x += dx / d * v;
            p.z += dz / d * v;
        }
        boolean there = d < 2.5f;
        if (there && p.what == DUCK || there && p.left <= 0f) {
            if (p.what == DUCK || night > 0.5f || foul > 0.5f || rng.nextFloat() < 0.55f) {
                settle(p);
            } else {
                next(p, fx, fz, settlements);
            }
            return;
        }
        for (Bird b : p.birds) {
            if (p.what == DUCK) {
                fly(b, p.x + b.ox + dx * 0.2f, Math.min(9f, 2f + d * 0.25f) + b.oz * 0.2f, p.z + b.oz + dz * 0.2f, speed * b.rate, tpf);
            } else {
                // Round and round the middle, each at its own distance and height.
                float r = 6.5f * b.wide * (p.boat != null ? 0.6f : 1f);
                float a = (float) Math.atan2(b.z - p.z, b.x - p.x) + (b.phase > 3.1416f ? 0.9f : -0.9f);
                float h = (p.boat != null ? 4f : 6f) + 2.2f * (float) Math.sin(clock * 0.35f * b.rate + b.phase);
                fly(b, p.x + (float) Math.cos(a) * r, h, p.z + (float) Math.sin(a) * r, speed * b.rate, tpf);
            }
        }
    }

    private float clock;

    void tick(float tpf) {
        clock += tpf;
    }

    private void next(Party p, float fx, float fz, Settlements settlements) {
        p.left = 18f + rng.nextFloat() * 30f;
        p.boat = null;
        if (settlements != null && rng.nextFloat() < 0.6f) {
            float best = 110f;
            for (Settlement s : settlements.all()) {
                for (Settlement.Villager v : s.villagers) {
                    float d = v.alive() && v.hasBoat && water(v.x, v.z) && !map.isLake(v.x, v.z)
                            ? (float) Math.hypot(v.x - p.x, v.z - p.z) : 999f;
                    if (d < best) {
                        best = d;
                        p.boat = v;
                    }
                }
            }
        }
        if (p.boat == null) {
            head(p, fx, fz);
        }
    }

    private void settle(Party p) {
        p.down = true;
        p.boat = null;
        p.left = p.what == DUCK ? 50f + rng.nextFloat() * 90f : 20f + rng.nextFloat() * 35f;
        for (Bird b : p.birds) {
            b.state = State.LANDING;
            place(p, b);
        }
    }

    /** A place for one of the party to come down on: the water, or for a gull level ground by it. */
    private void place(Party p, Bird b) {
        for (int i = 0; i < 12; i++) {
            slot(b, p.what);
            if (p.what == GULL && i < 6) {
                b.ox *= 2.2f;
                b.oz *= 2.2f;
            }
            float x = p.x + b.ox, z = p.z + b.oz;
            b.ashore = !water(x, z);
            if (!b.ashore ? wide(x, z, 0.8f) : p.what == GULL && map.elevationAt(x, z) - Math.max(0f, map.waterLevelAt(x, z)) < 2.5f
                    && !map.isWater(Math.round(x), Math.round(z)) && map.coverAt(x, z) < 0.2f) {
                return;
            }
        }
        b.ox *= 0.2f;
        b.oz *= 0.2f;
        b.ashore = !water(p.x + b.ox, p.z + b.oz);
    }

    private void rest(Party p, float tpf, float focusX, float focusZ, float night, float foul, Settlements settlements) {
        if (p.left <= 0f && night < 0.5f && foul < 0.5f) {
            // On to somewhere else, in their own time; ducks mostly stay.
            if (p.what == GULL || rng.nextFloat() < 0.25f) {
                rise(p, null);
                if (p.what == GULL) {
                    next(p, focusX, focusZ, settlements);
                }
                return;
            }
            p.left = 40f + rng.nextFloat() * 60f;
        }
        for (Bird b : p.birds) {
            float gx = p.x + b.ox, gz = p.z + b.oz;
            float surface = b.ashore ? map.elevationAt(b.x, b.z) : SettlementMesh.surface(map, b.x, b.z);
            if (b.state != State.DOWN) {
                float dx = gx - b.x, dz = gz - b.z, d = (float) Math.hypot(dx, dz), over = b.y - surface;
                if (d > 9f) {
                    fly(b, gx, 3f, gz, speed(p.what) * b.rate, tpf);
                    continue;
                }
                // The last of it straight in, slower and slower.
                float v = Math.min(d, (1.2f + d * 0.9f) * tpf);
                if (d > 0.01f) {
                    b.x += dx / d * v;
                    b.z += dz / d * v;
                    b.heading = turned(b.heading, (float) Math.atan2(dz, dx), tpf * 5f);
                }
                b.y -= over >= 0f ? Math.min(over, Math.min(6f, 0.8f + over * 1.1f) * tpf) : Math.max(over, -5f * tpf);
                b.beat += tpf * 11f * b.rate;
                if (d < 0.05f && Math.abs(over) < 0.05f) {
                    b.state = State.DOWN;
                    b.pose = b.ashore ? Animals.FOWL_STANDS : Animals.FOWL_AFLOAT;
                    b.poseLeft = 1f + rng.nextFloat() * 3f;
                    if (!b.ashore) {
                        rings.add(new float[]{b.x, b.z, 0.35f});
                    }
                }
                continue;
            }
            b.poseLeft -= tpf;
            if (b.poseLeft <= 0f) {
                pose(p, b, night);
            }
            if (!b.ashore) {
                swim(p, b, tpf, night);
                b.y = SettlementMesh.surface(map, b.x, b.z) + 0.02f * (float) Math.sin(clock * 1.7f + b.phase);
            }
        }
    }

    private void pose(Party p, Bird b, float night) {
        boolean asleep = night > 0.6f;
        b.poseLeft = 1.2f + rng.nextFloat() * 3.5f;
        if (b.ashore) {
            b.pose = asleep || rng.nextFloat() < 0.25f ? Animals.FOWL_PREENS : Animals.FOWL_STANDS;
            if (!asleep && rng.nextFloat() < 0.3f) {
                b.heading += (rng.nextFloat() - 0.5f) * 1.8f;
            }
        } else if (p.what == DUCK && !asleep && b.pose < Animals.FOWL_DABBLES && rng.nextFloat() < 0.4f) {
            b.pose = Animals.FOWL_DABBLES;
            b.poseLeft = 1.8f + rng.nextFloat() * 2f;
            rings.add(new float[]{b.x, b.z, 0.15f});
        } else {
            b.pose = rng.nextFloat() < 0.3f ? Animals.FOWL_LOOKS : Animals.FOWL_AFLOAT;
            if (!asleep && rng.nextFloat() < 0.6f) {
                place(p, b);
                if (b.ashore) {
                    // It is swimming now, not flying: the beach can wait.
                    b.ashore = false;
                    b.ox = b.x - p.x;
                    b.oz = b.z - p.z;
                }
            }
        }
    }

    private void swim(Party p, Bird b, float tpf, float night) {
        if (p.what == DUCK && b.pose >= Animals.FOWL_DABBLES) {
            return;
        }
        float dx = p.x + b.ox - b.x, dz = p.z + b.oz - b.z, d = (float) Math.hypot(dx, dz);
        if (d < 0.15f || night > 0.6f) {
            return;
        }
        b.heading = turned(b.heading, (float) Math.atan2(dz, dx), tpf * 1.6f);
        float v = Math.min(d, tpf * 0.55f), x = b.x + (float) Math.cos(b.heading) * v, z = b.z + (float) Math.sin(b.heading) * v;
        if (water(x, z)) {
            b.x = x;
            b.z = z;
        } else {
            b.ox = b.x - p.x;
            b.oz = b.z - p.z;
        }
    }

    private void eagle(Party p, float tpf, float fx, float fz) {
        float dx = p.tx - p.x, dz = p.tz - p.z, d = (float) Math.hypot(dx, dz);
        if (d > 0.01f) {
            float v = Math.min(d, 2.2f * tpf);
            p.x += dx / d * v;
            p.z += dz / d * v;
        } else if (p.left <= 0f) {
            p.left = 40f + rng.nextFloat() * 60f;
            head(p, fx, fz);
        }
        Bird b = p.birds.get(0);
        float r = 11f * b.wide + 4f;
        float a = (float) Math.atan2(b.z - p.z, b.x - p.x) + (b.phase > 3.1416f ? 0.5f : -0.5f);
        fly(b, p.x + (float) Math.cos(a) * r, 14f + 2f * (float) Math.sin(clock * 0.2f + b.phase), p.z + (float) Math.sin(a) * r,
                EAGLE_SPEED, tpf);
    }

    private void rise(Party p, float[] from) {
        p.down = false;
        p.left = 15f + rng.nextFloat() * 25f;
        for (Bird b : p.birds) {
            if (b.state == State.DOWN && !b.ashore) {
                rings.add(new float[]{b.x, b.z, 0.3f});
            }
            b.state = State.ALOFT;
            if (from != null) {
                b.heading = (float) Math.atan2(b.z - from[1], b.x - from[0]) + (rng.nextFloat() - 0.5f) * 0.8f;
            }
        }
        if (from != null) {
            rises.add(new float[]{p.x, p.z});
            p.call = Math.min(p.call, 0.2f);
        }
        // Somewhere the scare is not.
        for (int i = 0; i < 6; i++) {
            head(p, p.x, p.z);
            if (from == null || Math.hypot(p.tx - from[0], p.tz - from[1]) > 30.0) {
                break;
            }
        }
    }

    private float[] threat(Party p, List<Warband> bands, Settlements settlements) {
        float r = p.what == DUCK ? DUCK_SCARE : GULL_SCARE;
        for (Warband b : bands) {
            if (!b.alive() || b.captain.distanceTo(p.x, p.z) > 60f) {
                continue;
            }
            if (b.captain.distanceTo(p.x, p.z) < r) {
                return new float[]{b.captain.x, b.captain.z};
            }
            for (Warband.Soldier s : b.soldiers()) {
                if (s.alive() && Math.hypot(s.x - p.x, s.z - p.z) < r) {
                    return new float[]{s.x, s.z};
                }
            }
        }
        if (settlements != null) {
            // Villagers they are used to, but not to one nearly on top of them.
            for (Settlement s : settlements.all()) {
                if (Math.abs(s.x - p.x) > 120f || Math.abs(s.z - p.z) > 120f) {
                    continue;
                }
                for (Settlement.Villager v : s.villagers) {
                    if (v.alive() && Math.abs(v.x - p.x) < 4f && Math.abs(v.z - p.z) < 4f) {
                        return new float[]{v.x, v.z};
                    }
                }
            }
        }
        return null;
    }

    private void speak(Party p, float tpf, float night, float foul, GameClock.Season season) {
        p.call -= tpf * (p.boat != null ? 2f : p.down ? 0.45f : 1f) * (1f - 0.9f * night) * (1f - 0.5f * foul);
        if (p.call > 0f) {
            return;
        }
        p.call = p.what == GULL ? 5f + rng.nextFloat() * 9f : p.what == DUCK ? 6f + rng.nextFloat() * 12f : 15f + rng.nextFloat() * 19f;
        Bird b = p.birds.get(rng.nextInt(p.birds.size()));
        if (b.state == State.DOWN && b.ashore) {
            b.pose = Animals.FOWL_CALLS;
            b.poseLeft = 1.1f;
        }
        calls.add(new float[]{p.what, b.x, b.z, 0.55f + 0.45f * rng.nextFloat()});
    }

    /** On the wing toward a point, turning no faster than wings can; {@code h} over the ground or the water. */
    private void fly(Bird b, float gx, float h, float gz, float speed, float tpf) {
        float want = (float) Math.atan2(gz - b.z, gx - b.x), before = b.heading;
        b.heading = turned(b.heading, want, tpf * (b.kind == Animals.Fowl.EAGLE ? 0.7f : 1.9f));
        float turn = (float) Math.sin(b.heading - before) / Math.max(1e-4f, tpf);
        b.turning += (turn - b.turning) * Math.min(1f, tpf * 3f);
        b.x += (float) Math.cos(b.heading) * speed * tpf;
        b.z += (float) Math.sin(b.heading) * speed * tpf;
        // It sees a cliff coming, and is over it in time.
        float under = under(b.x, b.z), ahead = 0f;
        for (int i = 1; i <= 3; i++) {
            ahead = Math.max(ahead, under(b.x + (float) Math.cos(b.heading) * 3f * i, b.z + (float) Math.sin(b.heading) * 3f * i));
        }
        float to = Math.max(under + h, ahead + Math.min(h, 3f));
        float climb = Math.max(-2.2f, Math.min(b.y < Math.max(under, ahead) + 1f ? 9f : 3.2f, (to - b.y) * 1.2f));
        b.y += climb * tpf;
        boolean labours = climb > 0.9f;
        // A gull beats a few strokes and sails; a duck never sails at all; an eagle hardly beats.
        boolean sails = b.kind == Animals.Fowl.GULL ? Math.sin(clock * 0.8f * b.rate + b.phase) > -0.2
                : b.kind == Animals.Fowl.EAGLE && Math.sin(clock * 0.23f + b.phase) > -0.93;
        if (sails && !labours) {
            // Only from where the wings are level.
            float at = b.beat % 10f;
            b.beat = at < 0.6f || at > 9.4f ? 0f : b.beat + tpf * 11f;
        } else {
            b.beat = (b.beat < 1f ? 1f : b.beat) + tpf * (b.kind == Animals.Fowl.EAGLE ? 7f : b.kind == Animals.Fowl.GULL ? 15f : 34f) * b.rate;
        }
    }

    /** The ground or the water below. */
    private float under(float x, float z) {
        return Math.max(0f, map.elevationAt(Math.max(0f, Math.min(BattleMap.VERTS - 1, x)),
                Math.max(0f, Math.min(BattleMap.VERTS - 1, z))));
    }

    private static float turned(float from, float to, float most) {
        float d = (float) Math.IEEEremainder(to - from, Math.PI * 2);
        return from + Math.max(-most, Math.min(most, d));
    }

    // -------------------------------------------------------------- drawing

    interface Shadow {
        void at(float x, float y, float z, float radius);
    }

    int flying() {
        int n = 0;
        for (Party p : parties) {
            for (Bird b : p.birds) {
                n += b.state == State.DOWN ? 0 : 1;
            }
        }
        return n;
    }

    void draw(Sprites sprites, FrameBatch batch, Shadow shadow) {
        for (Party p : parties) {
            for (Bird b : p.birds) {
                int dir = Unit.direction((float) Math.cos(b.heading), (float) Math.sin(b.heading));
                if (b.state == State.DOWN) {
                    int f = b.pose;
                    if (p.what == DUCK && f >= Animals.FOWL_DABBLES) {
                        f = Animals.FOWL_DABBLES + ((int) (clock * 3f + b.phase) % 3 + 3) % 3;
                    }
                    batch.add(sprites.fowl(b.kind, dir, f), b.x, b.y, b.z, 1f, ColorRGBA.White, 0.3f);
                    continue;
                }
                int f = b.beat <= 0f ? Animals.FOWL_GLIDE : (int) (b.beat % Animals.FOWL_BEAT);
                if (b.kind == Animals.Fowl.EAGLE && f == Animals.FOWL_GLIDE && Math.abs(b.turning) > 0.16f) {
                    f = b.turning > 0f ? Animals.EAGLE_RIGHT : Animals.EAGLE_LEFT;
                }
                batch.add(sprites.fowl(b.kind, dir, f), b.x, b.y - (float) Animals.BIRD_FLY_Y, b.z, 1f, ColorRGBA.White, 0.3f);
                shadow.at(b.x, b.y, b.z, b.kind == Animals.Fowl.EAGLE ? 0.8f : 0.4f);
            }
        }
    }

    /** For tests: {party, kind, state, x, y, z, heading, ashore} of each. */
    List<float[]> dump() {
        List<float[]> out = new ArrayList<>();
        for (Party p : parties) {
            for (Bird b : p.birds) {
                out.add(new float[]{System.identityHashCode(b), b.kind.ordinal(), b.state.ordinal(), b.x, b.y, b.z, b.heading,
                    b.ashore ? 1 : 0, p.boat != null ? 1 : 0, p.leaving ? 1 : 0});
            }
        }
        return out;
    }
}
