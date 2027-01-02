package com.crownandblade.render;

import com.crownandblade.core.GameClock;
import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Settlement;
import com.crownandblade.world.Settlements;
import com.crownandblade.world.VillageMask;
import com.jme3.asset.AssetManager;
import com.jme3.bounding.BoundingBox;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.jme3.math.Vector4f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.Node;
import com.jme3.scene.VertexBuffer;
import com.jme3.util.BufferUtils;

import java.nio.FloatBuffer;
import java.util.ArrayDeque;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * The grass of the open land: tufts of it, rank where nobody mows, seed heads
 * over it in summer, and what flowers among it. Each blade has the colour of
 * the painted ground it grows from, so that there is no edge to where it ends.
 *
 * It is seen from close by only, and made for squares of the map about the
 * view: what of it is free to grow on is looked up in the frame, a few
 * squares at a time, and the mesh is made on a thread of its own. Of the two
 * sorts of mesh the coarser has every so manieth tuft of the finer one, in
 * the same place, in fewer and broader blades.
 */
public final class Meadow {

    private static final int SIDE = 16, NEAR = 0, MID = 1;
    private static final int ACROSS = (BattleMap.VERTS - 1) / SIDE;
    /** Dots to a unit, and the height of the view, from which the finer sort is shown. */
    private static final float FINE = 20f, FINE_ZOOM = 31f;
    /** Dots to a unit, and the height of the view, between which all of it comes up. */
    private static final float[] SEEN = {9f, 12.5f}, LOW = {80f, 64f};
    /** Places for a tuft along a unit of the finer sort; the coarser has one in this many. */
    private static final float PLACES = 2.6f;
    private static final int ONE_IN = 3;
    private static final float BENDS = 20f;
    /** How long a frame may be kept waiting for this, in nanoseconds. */
    private static final long LONGEST = 1_200_000L;
    /** Frames out of view after which a square is let go of, and corners kept beyond which that is at once. */
    private static final int FORGOTTEN = 900, KEPT = 1_500_000;
    /** Seconds after which it is looked at again what has been trodden down. */
    private static final float AGAIN = 8f;
    private static final int WAITING = 24;

    /** The ground the grass stands on, out of the painted one: its colour, and what grows there, two to a unit. */
    public static final class Turf {
        private final int size;
        private final byte[] colour, grows;

        public Turf(TerrainTexture.Painter painted) {
            size = (int) BattleMap.span() * 2;
            colour = new byte[size * size * 3];
            grows = new byte[size * size * 3];
            byte[] from = painted.result(), kinds = painted.kinds(), wild = painted.wild();
            int full = painted.size(), per = full / size, half = full / 2, step = half / size;
            java.util.stream.IntStream.range(0, size).parallel().forEach(y -> {
                int[] sum = new int[3];
                for (int x = 0; x < size; x++) {
                    sum[0] = sum[1] = sum[2] = 0;
                    for (int j = 0; j < per; j++) {
                        for (int i = 0; i < per; i++) {
                            int o = ((y * per + j) * full + x * per + i) * 4;
                            for (int k = 0; k < 3; k++) {
                                sum[k] += from[o + k] & 255;
                            }
                        }
                    }
                    int at = (y * size + x) * 3, o = (y * step * half + x * step) * 4;
                    for (int k = 0; k < 3; k++) {
                        colour[at + k] = (byte) (sum[k] / (per * per));
                    }
                    grows[at] = kinds[o];
                    grows[at + 1] = wild[o + 1];
                    grows[at + 2] = wild[o + 3];
                }
            });
        }

        private static float at(byte[] of, int size, float x, float z, int k) {
            int cx = Math.max(0, Math.min(size - 1, (int) (x * 2f))), cz = Math.max(0, Math.min(size - 1, (int) (z * 2f)));
            return (of[(cz * size + cx) * 3 + k] & 255) / 255f;
        }

        /** 0..2 for red, green and blue as they are seen. */
        float colour(float x, float z, int k) {
            return at(colour, size, x, z, k);
        }

        /** 0 turf, 1 rank grass, 2 herbs. */
        float grows(float x, float z, int k) {
            return at(grows, size, x, z, k);
        }
    }

    /** A tuft or a flower about its foot. */
    private static final class Shape {
        float[] pos = new float[96], nor = new float[96];
        /** What the colour of the ground is multiplied by; or, where the fourth is 1, the colour itself. */
        float[] col = new float[128];
        int[] idx = new int[96];
        int n, k;

        int corner(float x, float y, float z, float nx, float ny, float nz, float[] c, boolean itself) {
            if ((n + 1) * 4 > col.length) {
                pos = java.util.Arrays.copyOf(pos, pos.length * 2);
                nor = java.util.Arrays.copyOf(nor, nor.length * 2);
                col = java.util.Arrays.copyOf(col, col.length * 2);
            }
            float l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            pos[n * 3] = x;
            pos[n * 3 + 1] = y;
            pos[n * 3 + 2] = z;
            nor[n * 3] = nx / l;
            nor[n * 3 + 1] = ny / l;
            nor[n * 3 + 2] = nz / l;
            System.arraycopy(c, 0, col, n * 4, 3);
            col[n * 4 + 3] = itself ? 1f : 0f;
            return n++;
        }

        void face(int a, int b, int c) {
            if (k + 3 > idx.length) {
                idx = java.util.Arrays.copyOf(idx, idx.length * 2);
            }
            idx[k++] = a;
            idx[k++] = b;
            idx[k++] = c;
        }
    }

    private static final class Square {
        final int x, z;
        final Geometry[] shown = new Geometry[2];
        final long[] look = {Long.MIN_VALUE, Long.MIN_VALUE};
        final int[] corners = new int[2];
        final boolean[] asked = new boolean[2];
        int level = -1;
        long seen;
        float since;

        Square(int x, int z) {
            this.x = x;
            this.z = z;
        }
    }

    /** What the thread is given: the free ground of a square, one more each way than it has units. */
    private static final class Job {
        Square of;
        int level, season;
        long look;
        float grown, flowers;
        final float[] room = new float[(SIDE + 1) * (SIDE + 1)];
        Mesh made;
        int corners;
    }

    private final BattleMap map;
    private final Turf turf;
    private final Material stuff;
    private final Node node = new Node("meadow");
    private final Square[] squares = new Square[ACROSS * ACROSS];
    private final ArrayDeque<Job> waiting = new ArrayDeque<>();
    private final ConcurrentLinkedQueue<Job> done = new ConcurrentLinkedQueue<>();
    private final Vector2f fade = new Vector2f(0f, 0f);
    private Thread hand;
    private boolean closed;
    private int level = MID, kept, asked;
    private long clock;

    public Meadow(AssetManager assets, BattleMap map, Turf turf) {
        this.map = map;
        this.turf = turf;
        stuff = BridgeMesh.timber(assets, false);
        stuff.setBoolean("Turning", true);
        stuff.setBoolean("Sway", true);
        stuff.setVector2("Fade", fade);
        for (int i = 0; i < squares.length; i++) {
            squares[i] = new Square(i % ACROSS, i / ACROSS);
        }
    }

    public Node node() {
        return node;
    }

    public void light(float time, ColorRGBA tint, float clouds, float mist, Wind air, float snow, float wet, float blaze) {
        // The snow lies between the blades; their tips stand out of it.
        BridgeMesh.light(stuff, time, tint, clouds, mist, air, snow * 0.42f, wet, blaze);
        stuff.setFloat("Wind", air.strength());
        stuff.setVector2("Gusts", air.gusts());
        stuff.setFloat("Across", air.across());
    }

    public void fires(Vector4f[] fires, int count) {
        BridgeMesh.fires(stuff, fires, count);
    }

    public void parted(Parting by) {
        if (by.many() > 0) {
            stuff.setParam("Press", com.jme3.shader.VarType.Vector4Array, by.places());
        }
        stuff.setInt("PressCount", by.many());
    }

    // ------------------------------------------------------------ what is shown

    /**
     * @param wide how many times as wide as high the view is
     * @param dots how many dots of the screen a unit takes
     */
    public void update(float tpf, float x, float z, float zoom, float wide, float dots, Settlements settlements, Battlefield scars,
                       GameClock.Season season, float through) {
        clock++;
        float there = smooth((dots - SEEN[0]) / (SEEN[1] - SEEN[0])) * smooth((zoom - LOW[0]) / (LOW[1] - LOW[0]));
        fade.x = there >= 1f ? 1.1f : there;
        for (Job j = done.poll(); j != null; j = done.poll()) {
            take(j);
        }
        if (there <= 0f) {
            for (Square s : squares) {
                show(s, -1);
                forget(s, kept > KEPT);
            }
            return;
        }
        boolean was = level == NEAR;
        level = dots > FINE * (was ? 0.92f : 1f) && zoom < FINE_ZOOM * (was ? 1.08f : 1f) ? NEAR : MID;
        long began = System.nanoTime();
        int step = (int) (through * 4f);
        // How far up and across the screen it goes, and some way beyond.
        float across = zoom * wide + 13f, up = zoom * 1.585f + 15f, beyond = Math.min(18f, zoom * 0.5f);
        // The nearest first, those in view before those beyond.
        Square best = null;
        float least = Float.MAX_VALUE;
        for (Square s : squares) {
            float dx = (s.x + 0.5f) * SIDE - x, dz = (s.z + 0.5f) * SIDE - z, a = Math.abs(dx - dz) * 0.7071f, b = Math.abs(dx + dz) * 0.7071f;
            if (a > across + beyond || b > up + beyond) {
                show(s, -1);
                forget(s, kept > KEPT);
                continue;
            }
            s.seen = clock;
            s.since += tpf;
            show(s, s.shown[level] != null ? level : s.shown[1 - level] != null ? 1 - level : -1);
            if (s.asked[level]) {
                continue;
            }
            boolean none = s.look[level] == Long.MIN_VALUE;
            if (!none && s.since < AGAIN) {
                continue;
            }
            float far = (none ? 0f : 1e6f) + (a > across || b > up ? 1e4f : 0f) + a + b;
            if (far < least) {
                least = far;
                best = s;
            }
        }
        // One after another as long as there is time: the next is looked for in the next frame if none is missing.
        while (best != null && asked < WAITING) {
            ask(best, level, settlements, scars, season, step);
            if (least >= 1e6f || System.nanoTime() - began > LONGEST) {
                break;
            }
            best = null;
            least = 1e6f;
            for (Square s : squares) {
                if (s.seen != clock || s.asked[level] || s.look[level] != Long.MIN_VALUE) {
                    continue;
                }
                float dx = (s.x + 0.5f) * SIDE - x, dz = (s.z + 0.5f) * SIDE - z, a = Math.abs(dx - dz) * 0.7071f, b = Math.abs(dx + dz) * 0.7071f;
                float far = (a > across || b > up ? 1e4f : 0f) + a + b;
                if (far < least) {
                    least = far;
                    best = s;
                }
            }
        }
    }

    private static float smooth(float t) {
        float k = Math.max(0f, Math.min(1f, t));
        return k * k * (3f - 2f * k);
    }

    private void show(Square s, int level) {
        if (s.level == level) {
            return;
        }
        if (s.level >= 0 && s.shown[s.level] != null) {
            s.shown[s.level].removeFromParent();
        }
        s.level = level;
        if (level >= 0) {
            node.attachChild(s.shown[level]);
        }
    }

    private void forget(Square s, boolean atOnce) {
        if (s.level >= 0 || clock - s.seen < (atOnce ? 30 : FORGOTTEN)) {
            return;
        }
        for (int l = 0; l < 2; l++) {
            kept -= s.corners[l];
            s.corners[l] = 0;
            s.shown[l] = null;
            s.look[l] = Long.MIN_VALUE;
        }
    }

    private void take(Job j) {
        asked--;
        Square s = j.of;
        s.asked[j.level] = false;
        s.look[j.level] = j.look;
        kept += j.corners - s.corners[j.level];
        s.corners[j.level] = j.corners;
        if (s.level == j.level) {
            show(s, -1);
        }
        if (j.made == null) {
            s.shown[j.level] = null;
            return;
        }
        Geometry g = BridgeMesh.unpicked("meadow", stuff);
        // Too slight for a shadow or to be seen in water.
        g.setUserData(Sieve.SLIGHT, true);
        g.setMesh(j.made);
        g.updateModelBound();
        g.setLocalTranslation(s.x * SIDE, 0f, s.z * SIDE);
        s.shown[j.level] = g;
    }

    // ------------------------------------------------------- where it may grow

    private void ask(Square s, int level, Settlements settlements, Battlefield scars, GameClock.Season season, int step) {
        Job j = new Job();
        j.of = s;
        j.level = level;
        j.season = season.ordinal();
        boolean any = room(j, settlements, scars);
        // By eighths: a few steps more on a path do not change what grows by it.
        long look = season.ordinal() * 4L + step;
        for (float r : j.room) {
            look = look * 31L + Math.round(r * 8f);
        }
        look &= Long.MAX_VALUE;
        s.since = 0.5f * AGAIN * (Churchyards.hash(s.x, s.z, 1601) - 0.5f);
        if (look == s.look[level]) {
            return;
        }
        j.look = look;
        switch (season) {
            case SPRING:
                j.grown = 0.55f + 0.10f * step;
                j.flowers = 0.5f + 0.17f * step;
                break;
            case SUMMER:
                j.grown = 0.95f + 0.03f * step;
                j.flowers = 1f - 0.12f * step;
                break;
            case AUTUMN:
                j.grown = 0.92f - 0.07f * step;
                j.flowers = 0.30f - 0.09f * step;
                break;
            default:
                j.grown = 0.55f;
                j.flowers = 0f;
        }
        if (!any) {
            asked++;
            s.asked[level] = true;
            take(j);
            return;
        }
        asked++;
        s.asked[level] = true;
        synchronized (waiting) {
            waiting.addLast(j);
            if (hand == null) {
                hand = new Thread(this::work, "meadow");
                hand.setDaemon(true);
                hand.setPriority(Thread.NORM_PRIORITY - 1);
                hand.start();
            } else {
                waiting.notify();
            }
        }
    }

    /** Answers whether anything can grow in it at all. */
    private boolean room(Job j, Settlements settlements, Battlefield scars) {
        VillageMask mask = settlements.mask();
        float x0 = j.of.x * SIDE, z0 = j.of.z * SIDE, most = 0f;
        for (int i = 0; i <= SIDE; i++) {
            for (int k = 0; k <= SIDE; k++) {
                float x = x0 + k, z = z0 + i, r = turf.grows(x, z, 0) + 0.8f * turf.grows(x, z, 1);
                if (r > 0.05f) {
                    float taken = Math.max(mask.tilled(x, z), Math.max(mask.track(x, z), mask.paving(x, z)));
                    // Cropped short by sheep and feet about the houses, not gone.
                    r = Math.min(1f, r) * (1f - Math.min(1f, taken * 1.6f)) * (1f - 0.55f * mask.cleared(x, z));
                    float wear = wear(x, z);
                    r *= 1f - smooth((wear - 0.10f) / 0.35f);
                    if (scars != null) {
                        r *= scars.left(x, z);
                    }
                    if (r > 0.02f && map.landmarks().occupied(x, z, -0.5f)) {
                        r = 0f;
                    }
                }
                j.room[i * (SIDE + 1) + k] = r;
                most = Math.max(most, r);
            }
        }
        if (most <= 0.05f) {
            return false;
        }
        for (Settlement s : settlements.all()) {
            if (Math.abs(s.x - x0) > 140f || Math.abs(s.z - z0) > 140f) {
                continue;
            }
            for (Settlement.House h : s.houses) {
                if (h.x < x0 - 5f || h.z < z0 - 5f || h.x > x0 + SIDE + 5f || h.z > z0 + SIDE + 5f) {
                    continue;
                }
                for (int i = 0; i <= SIDE; i++) {
                    for (int k = 0; k <= SIDE; k++) {
                        float dx = x0 + k - h.x, dz = z0 + i - h.z;
                        if (dx * dx + dz * dz < 4.2f * 4.2f) {
                            j.room[i * (SIDE + 1) + k] = 0f;
                        }
                    }
                }
            }
        }
        return true;
    }

    /** How trodden it is, without the steps of the squares that is kept in. */
    private float wear(float x, float z) {
        int c = com.crownandblade.world.Tracks.CELL, last = com.crownandblade.world.Tracks.SIZE - 1;
        float u = x / c - 0.5f, v = z / c - 0.5f;
        int a = (int) Math.floor(u), b = (int) Math.floor(v);
        float fu = u - a, fv = v - b, sum = 0f;
        for (int i = 0; i < 4; i++) {
            int p = Math.max(0, Math.min(last, a + (i & 1))), q = Math.max(0, Math.min(last, b + (i >> 1)));
            sum += map.tracks().wearAt(p, q) * ((i & 1) == 0 ? 1f - fu : fu) * (i < 2 ? 1f - fv : fv);
        }
        return sum;
    }

    // -------------------------------------------------------------- the making

    private void work() {
        while (true) {
            Job j;
            synchronized (waiting) {
                if (waiting.isEmpty() && !closed) {
                    try {
                        waiting.wait(5000L);
                    } catch (InterruptedException e) {
                        closed = true;
                    }
                }
                j = closed ? null : waiting.pollFirst();
                if (j == null) {
                    hand = null;
                    return;
                }
            }
            try {
                make(j);
            } catch (RuntimeException e) {
                java.util.logging.Logger.getLogger(Meadow.class.getName()).log(java.util.logging.Level.WARNING, "A meadow could not be made", e);
            }
            done.add(j);
        }
    }

    public void stop() {
        synchronized (waiting) {
            closed = true;
            waiting.clear();
            waiting.notifyAll();
        }
    }

    private static float hash(float a, float b, int k) {
        return Churchyards.hash(a, b, k);
    }

    /** Broad drifts of taller and shorter grass, 0..1. */
    private static float drift(float x, float z, int salt) {
        int a = (int) Math.floor(x), b = (int) Math.floor(z);
        float u = x - a, v = z - b;
        u = u * u * (3f - 2f * u);
        v = v * v * (3f - 2f * v);
        float top = hash(a, b, salt) + (hash(a + 1, b, salt) - hash(a, b, salt)) * u, low = hash(a, b + 1, salt) + (hash(a + 1, b + 1, salt) - hash(a, b + 1, salt)) * u;
        return top + (low - top) * v;
    }

    /** The tufts and flowers of both sorts of mesh. */
    private static final int TURF = 0, RANK = 1, SEEDS = 2, DAISY = 3, BUTTERCUP = 4, CLOVER = 5, CORNFLOWER = 6, POPPY = 7, SORTS = 8, FORMS = 4;
    private static final Shape[] SHAPES = new Shape[SORTS * FORMS * 2];

    private static synchronized Shape shape(int sort, int form, int level) {
        int key = (sort * FORMS + form) * 2 + level;
        if (SHAPES[key] == null) {
            SHAPES[key] = sort < DAISY ? tuft(sort, form, level) : flower(sort, form, level);
        }
        return SHAPES[key];
    }

    private static final float[] ROOT = {0.44f, 0.52f, 0.48f}, FOOT = {0.50f, 0.58f, 0.54f};

    private static Shape tuft(int sort, int form, int level) {
        Shape s = new Shape();
        int salt = 1610 + sort * 8 + form, blades = level == NEAR ? sort == TURF ? 7 : 9 : sort == TURF ? 3 : 4;
        float wide = level == NEAR ? 0.020f : 0.042f, spread = sort == TURF ? 0.13f : 0.16f;
        for (int i = 0; i < blades; i++) {
            float h = hash(i, 1f, salt), g = hash(i, 2f, salt), e = hash(i, 3f, salt), a = (i + 0.7f * h) * 6.2832f / blades;
            float dx = (float) Math.cos(a), dz = (float) Math.sin(a), tall = (0.62f + 0.38f * g) * (sort == TURF ? 1f : 1f), out = spread * (0.5f + e) + 0.16f * h * tall;
            float fx = dx * spread * 0.4f * e, fz = dz * spread * 0.4f * e, tone = 0.90f + 0.24f * e;
            float[] tip = {1.24f * tone, 1.20f * tone, 1.00f * tone}, mid = {0.84f * tone, 0.90f * tone, 0.80f * tone};
            blade(s, fx, fz, dx, dz, tall, out, wide * (0.8f + 0.4f * h), level == NEAR ? 2 : 1, level == NEAR ? ROOT : FOOT, mid, tip);
        }
        if (sort == SEEDS) {
            for (int i = 0; i < (level == NEAR ? 4 : 2); i++) {
                // Stalks over it with their heads, bleached.
                float h = hash(i, 5f, salt), a = (i + h) * 1.9f, dx = (float) Math.cos(a), dz = (float) Math.sin(a), tall = 1.25f + 0.35f * h, out = 0.10f + 0.16f * h;
                float[] stalk = {1.18f, 1.10f, 0.95f}, head = {1.26f, 1.13f, 1.04f};
                float w = wide * 0.45f, px = -0.7071f * w, pz = 0.7071f * w;
                int p = s.corner(-px, 0f, -pz, 0f, 1f, 0f, ROOT, false), q = s.corner(px, 0f, pz, 0f, 1f, 0f, ROOT, false), r = s.corner(dx * out, tall, dz * out, 0f, 1f, 0f, stalk, false);
                s.face(p, q, r);
                float k0 = 0.80f, k1 = 1.04f, fat = level == NEAR ? 0.020f : 0.024f, ox = -0.7071f * fat, oz = 0.7071f * fat;
                int b0 = s.corner(dx * out * k0, tall * k0, dz * out * k0, 0.2f, 0.9f, 0.2f, stalk, false), b1 = s.corner(dx * out * 0.93f - ox, tall * 0.91f, dz * out * 0.93f - oz, 0f, 0.9f, 0.3f, head, false);
                int b2 = s.corner(dx * out * k1, tall * k1, dz * out * k1, 0.2f, 0.9f, 0.2f, head, false), b3 = s.corner(dx * out * 0.93f + ox, tall * 0.91f, dz * out * 0.93f + oz, 0.3f, 0.9f, 0f, head, false);
                s.face(b0, b1, b2);
                s.face(b0, b2, b3);
            }
        }
        return s;
    }

    /** Broad side more or less to the eye, for it is thinner than a dot edge on. */
    private static void blade(Shape s, float x, float z, float dx, float dz, float tall, float out, float wide, int parts, float[] low, float[] mid, float[] high) {
        float px = -0.7071f + 0.35f * dz, pz = 0.7071f - 0.35f * dx, l = (float) Math.hypot(px, pz);
        px *= wide / l;
        pz *= wide / l;
        float nx = dx * 0.35f, nz = dz * 0.35f;
        int a = s.corner(x - px, 0f, z - pz, nx, 0.9f, nz, low, false), b = s.corner(x + px, 0f, z + pz, nx, 0.9f, nz, low, false);
        if (parts > 1) {
            float mx = x + dx * out * 0.32f, mz = z + dz * out * 0.32f, my = tall * 0.60f;
            int c = s.corner(mx - px * 0.85f, my, mz - pz * 0.85f, nx, 0.9f, nz, mid, false), d = s.corner(mx + px * 0.85f, my, mz + pz * 0.85f, nx, 0.9f, nz, mid, false);
            s.face(a, b, d);
            s.face(a, d, c);
            a = c;
            b = d;
        }
        s.face(a, b, s.corner(x + dx * out, tall, z + dz * out, nx * 1.3f, 0.9f, nz * 1.3f, high, false));
    }

    private static final int[] PETALS = {0xF4F2EA, 0xF2DC5C, 0xC79AC6, 0x7C98E6, 0xDC5A44}, EYES = {0xE8BC48, 0xDCA838, 0xA97CAE, 0x5A6CC0, 0x38282C};

    /** A few stems from one root, each with its flower held up to the light. */
    private static Shape flower(int sort, int form, int level) {
        Shape s = new Shape();
        int salt = 1690 + sort * 8 + form, stems = level == NEAR ? 3 : 2, at = sort - DAISY;
        float size = (sort == CLOVER ? 0.050f : sort == POPPY ? 0.075f : 0.058f) * (level == NEAR ? 1f : 1.35f);
        float[] petal = Carpentry.dye(PETALS[at], 0.96f), pale = Carpentry.dye(PETALS[at], 1.05f), eye = Carpentry.dye(EYES[at], 1f);
        for (int i = 0; i < stems; i++) {
            float h = hash(i, 1f, salt), g = hash(i, 2f, salt), a = (i + h) * 6.2832f / stems, dx = (float) Math.cos(a), dz = (float) Math.sin(a), tall = 0.80f + 0.35f * g, out = 0.10f + 0.16f * h;
            blade(s, 0f, 0f, dx, dz, tall, out, level == NEAR ? 0.011f : 0.018f, 1, ROOT, ROOT, new float[]{1f, 1.05f, 0.85f});
            float x = dx * out, z = dz * out, y = tall;
            int c = s.corner(x, y + 0.02f, z, 0f, 1f, 0f, eye, true), n = level == NEAR ? 6 : 4, first = s.n;
            for (int k = 0; k < n; k++) {
                float b = (k + g) * 6.2832f / n, r = size * (level == NEAR && k % 2 == 1 ? 0.82f : 1f), u = (float) Math.cos(b), v = (float) Math.sin(b);
                s.corner(x + u * r, y + (sort == CLOVER ? -0.03f : 0.035f), z + v * r, 0.25f * u, 0.95f, 0.25f * v, k % 2 == 0 ? pale : petal, true);
            }
            for (int k = 0; k < n; k++) {
                s.face(c, first + k, first + (k + 1) % n);
            }
        }
        return s;
    }

    /** What the light makes of a level leaf: the painted ground has been lit already. */
    private static final float[] STRAW = {1.14f, 0.98f, 0.70f};
    private static final float LIT = 1.02f;

    /** Room to lay a square in; only the thread has it. */
    private float[] pos = new float[30000], nor = new float[30000], tex = new float[40000], col = new float[40000];
    private int[] idx = new int[40000];
    private int n, k;

    private void make(Job j) {
        n = k = 0;
        float x0 = j.of.x * SIDE, z0 = j.of.z * SIDE, low = Float.MAX_VALUE, high = -Float.MAX_VALUE;
        int places = Math.round(SIDE * PLACES);
        GameClock.Season season = GameClock.Season.values()[j.season];
        float[] ground = new float[3];
        for (int q = 0; q < places; q++) {
            for (int p = 0; p < places; p++) {
                float ix = j.of.x * places + p, iz = j.of.z * places + q, one = hash(ix, iz, 1602);
                // The same every third of them, whichever sort of mesh.
                if (j.level == MID && one > 1f / ONE_IN) {
                    continue;
                }
                float lx = (p + hash(ix, iz, 1603)) * SIDE / places, lz = (q + hash(ix, iz, 1604)) * SIDE / places, x = x0 + lx, z = z0 + lz;
                float room = room(j.room, lx, lz);
                if (room < 0.05f) {
                    continue;
                }
                float rank = turf.grows(x, z, 1), herbs = turf.grows(x, z, 2), deep = drift(x * 0.11f, z * 0.11f, 1605) * 0.65f + drift(x * 0.37f, z * 0.37f, 1606) * 0.35f;
                // Thick in some places and thin in others, so that the turf between is seen too.
                float thick = room * Math.min(1f, 0.16f + 1.5f * smooth((deep - 0.36f) / 0.34f) * 0.55f + 0.62f * rank + 0.22f * herbs), chance = hash(ix, iz, 1607);
                if (chance > thick * (season == GameClock.Season.WINTER ? 0.45f : 1f)) {
                    continue;
                }
                float h = hash(ix, iz, 1608), size = (0.30f + 0.24f * h * h + 0.18f * deep + 0.36f * rank) * j.grown * (0.55f + 0.45f * room);
                // Thinner toward the edge, and lower.
                size *= 0.72f + 0.28f * Math.min(1f, (thick - chance) * 4f);
                int sort = rank > 0.45f && (season == GameClock.Season.SUMMER || season == GameClock.Season.AUTUMN) && hash(ix, iz, 1609) < 0.42f ? SEEDS : rank > 0.35f ? RANK : TURF;
                int form = (int) (hash(ix, iz, 1610) * FORMS);
                // Here and there a tussock that stands over the rest, darker at its heart.
                boolean tussock = one < 0.055f && room > 0.5f;
                if (tussock) {
                    sort = RANK;
                    size *= 1.75f;
                }
                for (int c = 0; c < 3; c++) {
                    ground[c] = turf.colour(x, z, c);
                }
                // Some greener and some drier; all of it straw by the end of the year.
                float dry = (h - 0.5f) * 0.16f + 0.07f * rank + (season == GameClock.Season.AUTUMN ? 0.16f : season == GameClock.Season.WINTER ? 0.22f : season == GameClock.Season.SPRING ? -0.05f : 0f);
                ground[0] *= 1f + dry;
                ground[2] *= 1f - 0.5f * dry;
                float straw = season == GameClock.Season.WINTER ? 0.75f : season == GameClock.Season.AUTUMN ? 0.12f + 0.45f * h * h : 0f, grey = 0.30f * ground[0] + 0.59f * ground[1] + 0.11f * ground[2];
                for (int c = 0; c < 3; c++) {
                    ground[c] += (grey * STRAW[c] - ground[c]) * straw;
                    ground[c] *= (tussock ? 0.86f : 1f) / LIT;
                }
                float y = map.groundAt(x, z), turn = hash(ix, iz, 1611) * 6.2832f;
                low = Math.min(low, y);
                high = Math.max(high, y);
                lay(shape(sort, form, j.level), lx, y - 0.02f, lz, turn, size, 0.75f + 0.55f * size + (tussock ? 0.35f : 0f), ground, h * 0.9f);
                // Each kind in company, here the one and there another.
                float bloom = j.flowers * (0.05f + 0.30f * herbs + 0.06f * rank) * (0.3f + 1.4f * drift(x * 0.21f, z * 0.21f, 1612));
                if (hash(ix, iz, 1613) < bloom * (j.level == MID ? 1.6f : 1f)) {
                    float which = drift(x * 0.055f, z * 0.055f, 1614) * 0.72f + hash(ix, iz, 1615) * 0.28f;
                    int kind = which < 0.36f ? BUTTERCUP : which < 0.52f ? DAISY : which < 0.68f ? CLOVER : which < 0.76f ? CORNFLOWER : season == GameClock.Season.SPRING ? DAISY : POPPY;
                    lay(shape(kind, form, j.level), lx + 0.12f, y - 0.02f, lz - 0.10f, -turn, size * 1.05f + 0.06f, 1f, ground, h * 0.9f);
                }
            }
        }
        if (k == 0) {
            return;
        }
        Mesh m = new Mesh();
        m.setBuffer(VertexBuffer.Type.Position, 3, buffer(pos, n * 3));
        m.setBuffer(VertexBuffer.Type.Normal, 3, buffer(nor, n * 3));
        m.setBuffer(VertexBuffer.Type.TexCoord, 4, buffer(tex, n * 4));
        m.setBuffer(VertexBuffer.Type.Color, 4, buffer(col, n * 4));
        if (n < 65536) {
            java.nio.ShortBuffer out = BufferUtils.createShortBuffer(k);
            for (int i = 0; i < k; i++) {
                out.put((short) idx[i]);
            }
            out.flip();
            m.setBuffer(VertexBuffer.Type.Index, 3, out);
        } else {
            java.nio.IntBuffer out = BufferUtils.createIntBuffer(k);
            out.put(idx, 0, k).flip();
            m.setBuffer(VertexBuffer.Type.Index, 3, out);
        }
        m.updateCounts();
        m.setBound(new BoundingBox(new Vector3f(-0.5f, low - 0.1f, -0.5f), new Vector3f(SIDE + 0.5f, high + 1.6f, SIDE + 0.5f)));
        j.made = m;
        j.corners = n;
    }

    private static FloatBuffer buffer(float[] of, int length) {
        FloatBuffer out = BufferUtils.createFloatBuffer(length);
        out.put(of, 0, length).flip();
        return out;
    }

    private static float room(float[] of, float x, float z) {
        int a = Math.min(SIDE - 1, (int) x), b = Math.min(SIDE - 1, (int) z), o = b * (SIDE + 1) + a;
        float u = x - a, v = z - b, top = of[o] + (of[o + 1] - of[o]) * u, low = of[o + SIDE + 1] + (of[o + SIDE + 2] - of[o + SIDE + 1]) * u;
        return top + (low - top) * v;
    }

    private void lay(Shape s, float x, float y, float z, float turn, float tall, float broad, float[] ground, float own) {
        // Turned by a little only: the blades have their broad sides to the eye.
        float a = (turn / 6.2832f - 0.5f) * 1.3f, ca = (float) Math.cos(a) * broad, sa = (float) Math.sin(a) * broad, cn = ca / broad, sn = sa / broad;
        if ((n + s.n) * 4 > tex.length) {
            int more = Math.max(tex.length * 2, (n + s.n) * 4);
            tex = java.util.Arrays.copyOf(tex, more);
            col = java.util.Arrays.copyOf(col, more);
            pos = java.util.Arrays.copyOf(pos, more / 4 * 3);
            nor = java.util.Arrays.copyOf(nor, more / 4 * 3);
        }
        if (k + s.k > idx.length) {
            idx = java.util.Arrays.copyOf(idx, Math.max(idx.length * 2, k + s.k));
        }
        for (int i = 0; i < s.n; i++) {
            int p = (n + i) * 3, t = (n + i) * 4, f = i * 3, g = i * 4;
            float up = s.pos[f + 1] * tall;
            pos[p] = x + ca * s.pos[f] - sa * s.pos[f + 2];
            pos[p + 1] = y + up;
            pos[p + 2] = z + sa * s.pos[f] + ca * s.pos[f + 2];
            nor[p] = cn * s.nor[f] - sn * s.nor[f + 2];
            nor[p + 1] = s.nor[f + 1];
            nor[p + 2] = sn * s.nor[f] + cn * s.nor[f + 2];
            tex[t] = 0.1f;
            tex[t + 1] = 0.1f;
            tex[t + 2] = Carpentry.CAP + own;
            tex[t + 3] = BENDS + up;
            boolean itself = s.col[g + 3] > 0.5f;
            for (int c = 0; c < 3; c++) {
                col[t + c] = itself ? s.col[g + c] : s.col[g + c] * ground[c];
            }
            col[t + 3] = 0f;
        }
        for (int i = 0; i < s.k; i++) {
            idx[k + i] = n + s.idx[i];
        }
        n += s.n;
        k += s.k;
    }

    /** For tests: corners held just now. */
    public int kept() {
        return kept;
    }
}
