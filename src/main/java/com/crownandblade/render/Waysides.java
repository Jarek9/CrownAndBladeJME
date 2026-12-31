package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Settlement;
import com.crownandblade.world.Settlements;
import com.crownandblade.world.Tracks;
import com.crownandblade.world.Unit;
import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector4f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * What stands by the roads: a signpost where they part, with an arm for each
 * village they lead to; a stone where the land of one village ends and that
 * of the next begins; a rail fence and an open gate where a road comes into
 * a village; and planks laid down where one is always wet.
 *
 * All of it is read off the roads as they lie on the ground, so it is right
 * for a loaded battle too, and it is worked out again when a new road is
 * laid - over a bridge or a causeway.
 */
public final class Waysides {

    private static final int SIZE = Tracks.SIZE, CELL = Tracks.CELL;
    private static final float CROWN = 0.5f, ARMS = 8f;
    private static final int POST = 0x7E6A50, BOARD = 0xA58C66, STONE = 0x9A958A, RAIL = 0x8C7A62, WET = 0x86745C;

    private final BattleMap map;
    private final Node node = new Node("waysides");
    private final Material solid;
    private final Geometry geom;
    private int stamp = Integer.MIN_VALUE, signs, arms, stones, gates, planks;
    /** Which village each cell of road belongs to, by its number in the list, -1 for none; and how far off it is, in cells. */
    private final int[] owner = new int[SIZE * SIZE], far = new int[SIZE * SIZE];
    private final List<float[]> taken = new ArrayList<>();
    /** The shadows being laid, and those that lie. */
    private Shade shade;
    private Geometry dark;
    private final AssetManager assets;

    public Waysides(AssetManager assets, BattleMap map) {
        this.assets = assets;
        this.map = map;
        solid = BridgeMesh.timber(assets, false);
        geom = BridgeMesh.unpicked("waysides", solid);
        node.attachChild(geom);
    }

    public Node node() {
        return node;
    }

    /** For tests: signposts, their arms, boundary stones, gates, wet places planked, corners. */
    public int[] counts() {
        return new int[]{signs, arms, stones, gates, planks, geom.getMesh().getVertexCount()};
    }

    /** For tests: where the signposts are. */
    public List<float[]> places() {
        return taken;
    }

    public void light(float time, ColorRGBA tint, float clouds, float mist, Wind air, float snow, float wet, float blaze) {
        BridgeMesh.light(solid, time, tint, clouds, mist, air, snow, wet, blaze);
    }

    public void fires(Vector4f[] fires, int count) {
        BridgeMesh.fires(solid, fires, count);
    }

    public void update(Settlements settlements) {
        int now = map.tracks().roadStamp() * 31 + map.causeways().size();
        if (now == stamp) {
            return;
        }
        stamp = now;
        signs = arms = stones = gates = planks = 0;
        taken.clear();
        Carpentry c = new Carpentry();
        shade = new Shade(map);
        if (map.tracks().hasRoads()) {
            List<Settlement> all = settlements.all();
            reckon(all);
            signposts(c, all);
            boundaries(c);
            for (Settlement s : all) {
                gates(c, s, settlements);
            }
            wetPlaces(c);
        }
        geom.setMesh(c.mesh());
        geom.updateModelBound();
        if (dark != null) {
            dark.removeFromParent();
        }
        dark = shade.done(assets);
        node.attachChild(dark);
    }

    private static float hash(float a, float b, int k) {
        return Churchyards.hash(a, b, k);
    }

    private static float mid(int cell) {
        return (cell + 0.5f) * CELL;
    }

    private boolean road(int cx, int cz) {
        return cx >= 0 && cz >= 0 && cx < SIZE && cz < SIZE && map.tracks().roadAt(mid(cx), mid(cz)) >= CROWN;
    }

    /** Dry ground beside the road with nothing on it. */
    private boolean free(float x, float z, float room) {
        if (x < 4 || z < 4 || x > BattleMap.VERTS - 5 || z > BattleMap.VERTS - 5 || !Unit.passable(map, x, z, false) || map.isWater(Math.round(x), Math.round(z))
                || map.riverDepthAt(x, z) > 0.02f || map.tracks().roadAt(x, z) >= CROWN || map.isCrossing(x, z) || map.reservedAt(x, z)
                || map.landmarks().occupied(x, z, 1f) || map.coverAt(x, z) > 0.7f || map.bridgeNear(x, z, 4f) != null || map.onCauseway(x, z, 2f)) {
            return false;
        }
        for (float[] t : taken) {
            if (Math.hypot(t[0] - x, t[1] - z) < room) {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------ whose road

    /** Walks out along the roads from every village at once: each cell falls to the one that reaches it first. */
    private void reckon(List<Settlement> all) {
        Arrays.fill(owner, -1);
        Arrays.fill(far, Integer.MAX_VALUE);
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        for (int k = 0; k < all.size(); k++) {
            Settlement s = all.get(k);
            int r = (int) (s.radius / CELL) + 1, mx = (int) (s.x / CELL), mz = (int) (s.z / CELL);
            for (int cz = mz - r; cz <= mz + r; cz++) {
                for (int cx = mx - r; cx <= mx + r; cx++) {
                    if (road(cx, cz) && owner[cz * SIZE + cx] < 0 && Math.hypot(mid(cx) - s.x, mid(cz) - s.z) < s.radius) {
                        owner[cz * SIZE + cx] = k;
                        far[cz * SIZE + cx] = 0;
                        queue.add(cz * SIZE + cx);
                    }
                }
            }
        }
        while (!queue.isEmpty()) {
            int i = queue.poll(), x = i % SIZE, z = i / SIZE;
            for (int k = 0; k < 8; k++) {
                int nx = x + STEP_X[k], nz = z + STEP_Z[k];
                if (road(nx, nz) && owner[nz * SIZE + nx] < 0) {
                    owner[nz * SIZE + nx] = owner[i];
                    far[nz * SIZE + nx] = far[i] + 1;
                    queue.add(nz * SIZE + nx);
                }
            }
        }
    }

    private static final int[] STEP_X = {1, -1, 0, 0, 1, 1, -1, -1}, STEP_Z = {0, 0, 1, -1, 1, -1, 1, -1};

    // ------------------------------------------------------------- signposts

    /** The ways a road goes off from a point, as angles. */
    private List<Double> ways(float x, float z) {
        List<Double> out = new ArrayList<>();
        int n = 72;
        boolean[] on = new boolean[n];
        int start = -1;
        for (int k = 0; k < n; k++) {
            double a = k * Math.PI * 2 / n;
            on[k] = map.tracks().roadAt(x + (float) Math.cos(a) * ARMS, z + (float) Math.sin(a) * ARMS) >= CROWN;
            start = !on[k] ? k : start;
        }
        if (start < 0) {
            return out;
        }
        for (int k = 0, run = 0; k <= n; k++) {
            if (k < n && on[(start + k) % n]) {
                run++;
            } else if (run > 0) {
                out.add((start + k - (run + 1) / 2.0) * Math.PI * 2 / n);
                run = 0;
            }
        }
        return out;
    }

    /** The village a road comes to that leaves (x, z) by one of its ways, without turning back; -1 for none. */
    private int leads(float x, float z, double way) {
        int sx = (int) ((x + Math.cos(way) * ARMS) / CELL), sz = (int) ((z + Math.sin(way) * ARMS) / CELL);
        boolean[] been = new boolean[SIZE * SIZE];
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        if (!road(sx, sz)) {
            return -1;
        }
        been[sz * SIZE + sx] = true;
        queue.add(sz * SIZE + sx);
        while (!queue.isEmpty()) {
            int i = queue.poll(), cx = i % SIZE, cz = i / SIZE;
            if (far[i] == 0) {
                return owner[i];
            }
            for (int k = 0; k < 8; k++) {
                int nx = cx + STEP_X[k], nz = cz + STEP_Z[k];
                if (road(nx, nz) && !been[nz * SIZE + nx] && Math.hypot(mid(nx) - x, mid(nz) - z) > ARMS - 2.2) {
                    been[nz * SIZE + nx] = true;
                    queue.add(nz * SIZE + nx);
                }
            }
        }
        return -1;
    }

    private void signposts(Carpentry c, List<Settlement> all) {
        // Where three ways or more meet; of a knot of such cells, the one with most road about it.
        List<float[]> knots = new ArrayList<>();
        for (int cz = 5; cz < SIZE - 5; cz++) {
            for (int cx = 5; cx < SIZE - 5; cx++) {
                if (!road(cx, cz)) {
                    continue;
                }
                float x = mid(cx), z = mid(cz);
                boolean apart = true;
                for (Settlement s : all) {
                    apart &= Math.hypot(s.x - x, s.z - z) > s.radius + 13f;
                }
                if (!apart || ways(x, z).size() < 3) {
                    continue;
                }
                int thick = 0;
                for (int k = 0; k < 25; k++) {
                    thick += road(cx + k % 5 - 2, cz + k / 5 - 2) ? 1 : 0;
                }
                knots.add(new float[]{x, z, thick});
            }
        }
        knots.sort((a, b) -> Float.compare(b[2], a[2]));
        List<float[]> done = new ArrayList<>();
        for (float[] k : knots) {
            boolean fresh = true;
            for (float[] d : done) {
                fresh &= Math.hypot(d[0] - k[0], d[1] - k[1]) > 20;
            }
            if (!fresh) {
                continue;
            }
            List<Double> ways = ways(k[0], k[1]);
            List<double[]> to = new ArrayList<>();
            for (double w : ways) {
                int v = leads(k[0], k[1], w);
                boolean told = v < 0;
                for (double[] t : to) {
                    told |= (int) t[1] == v;
                }
                if (!told) {
                    to.add(new double[]{w, v});
                }
            }
            if (to.size() < 2) {
                continue;
            }
            // In the widest corner between two ways.
            double best = 0, widest = 0;
            for (int i = 0; i < ways.size(); i++) {
                double a = ways.get(i), b = i + 1 < ways.size() ? ways.get(i + 1) : ways.get(0) + Math.PI * 2;
                if (b - a > widest) {
                    widest = b - a;
                    best = (a + b) / 2;
                }
            }
            for (float out = 2.4f; out < 5f; out += 0.5f) {
                float x = k[0] + (float) Math.cos(best) * out, z = k[1] + (float) Math.sin(best) * out;
                if (free(x, z, 3f)) {
                    done.add(k);
                    taken.add(new float[]{x, z});
                    signpost(c, x, z, to);
                    // A log to sit on, for those who are not sure.
                    float bx = x + (float) Math.cos(best) * 1.7f, bz = z + (float) Math.sin(best) * 1.7f, g = map.groundAt(bx, bz), h0 = hash(bx, bz, 3);
                    if (h0 < 0.7f && free(bx, bz, 0f)) {
                        float ox = (float) -Math.sin(best) * 1.15f, oz = (float) Math.cos(best) * 1.15f;
                        c.log(bx - ox, map.groundAt(bx - ox, bz - oz) + 0.22f, bz - oz, bx + ox, map.groundAt(bx + ox, bz + oz) + 0.22f, bz + oz, 0.28f, 0.26f, Carpentry.LOG, h0, Carpentry.dye(0x857460, 1f), 0.9f,
                                0.02f, 0f);
                    }
                    break;
                }
            }
        }
    }

    private void signpost(Carpentry c, float x, float z, List<double[]> to) {
        signs++;
        float g = map.groundAt(x, z), own = hash(x, z, 5);
        int since = c.corners();
        float[] wood = Carpentry.dye(POST, 1f);
        c.log(x, g - 0.2f, z, x + 0.03f, g + 2.12f, z, 0.075f, 0.062f, Carpentry.LOG, own, wood, 1f, 0.006f, 0f);
        c.log(x + 0.03f, g + 2.12f, z, x + 0.03f, g + 2.24f, z, 0.075f, 0.012f, Carpentry.LOG, own, Carpentry.dye(POST, 1.2f), 1f, 0f, 0f);
        for (int k = 0; k < 5; k++) {
            double a = k * 1.2566 + own;
            float sx = x + (float) Math.cos(a) * 0.17f, sz = z + (float) Math.sin(a) * 0.17f;
            c.stone(sx, map.groundAt(sx, sz), sz, 0.12f, 0.11f, hash(sx, sz, 6), Carpentry.dye(STONE, 0.9f));
        }
        for (int k = 0; k < to.size(); k++) {
            arms++;
            float dx = (float) Math.cos(to.get(k)[0]), dz = (float) Math.sin(to.get(k)[0]), y = g + 1.78f - 0.24f * k, h0 = hash(x + k, z, 7);
            c.pointer(x + dx * 0.05f, y, z + dz * 0.05f, dx, dz, 0.72f + 0.10f * h0, 0.175f, 0.020f, h0, Carpentry.dye(BOARD, 0.88f + 0.22f * h0));
            // The name cut into it and rubbed with soot, on both sides.
            float[] soot = Carpentry.dye(0x2C241C, 1f);
            int letters = 4 + (int) (h0 * 4f);
            for (int l = 0; l < letters; l++) {
                float t = 0.15f + 0.062f * l, h1 = hash(x + k, z + l, 8);
                c.slab(x + dx * t, y, z + dz * t, dx, dz, 0.008f + 0.010f * h1, 0.12f + 0.02f * h1, 0.0225f, 0f, false, true, Carpentry.PLANK + 0.5f, soot, 0f, 0.05f);
                if (h1 > 0.4f) {
                    c.slab(x + dx * (t + 0.018f), y, z + dz * (t + 0.018f), dx, dz, 0.020f, 0.085f + 0.03f * h1, 0.0225f, 0f, false, true, Carpentry.PLANK + 0.5f, soot, 0f, 0.070f + 0.03f * h1);
                }
            }
        }
        c.grow(since, x, g, z, 1.6f);
        shade.under(x, z, 0.55f, 1.6f, 0.36f);
    }

    // ------------------------------------------------------------ boundaries

    private void boundaries(Carpentry c) {
        for (int i = 0; i < owner.length; i++) {
            if (owner[i] < 0 || far[i] < 7) {
                continue;
            }
            int cx = i % SIZE, cz = i / SIZE;
            for (int k = 0; k < 8; k++) {
                int nx = cx + STEP_X[k], nz = cz + STEP_Z[k];
                if (nx < 0 || nz < 0 || nx >= SIZE || nz >= SIZE || owner[nz * SIZE + nx] <= owner[i]) {
                    continue;
                }
                float x = mid(cx), z = mid(cz), dx = STEP_X[k], dz = STEP_Z[k], l = (float) Math.hypot(dx, dz);
                dx /= l;
                dz /= l;
                for (int side = 0; side < 2; side++) {
                    float s = (hash(x, z, 11) < 0.5f) == (side == 0) ? 1f : -1f, px = x - dz * 2.3f * s, pz = z + dx * 2.3f * s;
                    if (free(px, pz, 14f)) {
                        stone(c, px, pz, dx, dz);
                        break;
                    }
                }
                break;
            }
        }
    }

    /** A squared stone with a mark on either face, one for each village, and smaller ones packed about it. */
    private void stone(Carpentry c, float x, float z, float dx, float dz) {
        stones++;
        taken.add(new float[]{x, z});
        float g = map.groundAt(x, z), own = hash(x, z, 13);
        int since = c.corners();
        c.slab(x, g - 0.12f, z, -dz, dx, 0.19f, 1.02f + 0.12f * own, 0.115f, 0.10f * (own - 0.5f), true, false, Carpentry.STONE + own, Carpentry.dye(STONE, 0.95f + 0.15f * own), 0f, 0f);
        float[] cut = Carpentry.dye(0x4A463E, 1f);
        c.slab(x, g + 0.42f, z, -dz, dx, 0.012f, 0.27f, 0.128f, 0f, false, true, Carpentry.STONE + own, cut, 0f, 0f);
        c.slab(x, g + 0.42f, z, -dz, dx, 0.075f, 0.185f, 0.128f, 0f, false, true, Carpentry.STONE + own, cut, 0f, 0.160f);
        for (int k = 0; k < 6; k++) {
            double a = k * 1.047 + own * 3;
            float r = 0.27f + 0.08f * hash(x + k, z, 14), sx = x + (float) Math.cos(a) * r, sz = z + (float) Math.sin(a) * r;
            c.stone(sx, map.groundAt(sx, sz), sz, 0.10f + 0.05f * hash(x, z + k, 15), 0.10f, hash(sx, sz, 16), Carpentry.dye(STONE, 0.85f + 0.2f * own));
        }
        c.grow(since, x, g, z, 1.7f);
        shade.under(x, z, 0.65f, 1.0f, 0.38f);
    }

    // ----------------------------------------------------------------- gates

    /** A fence either side of the road some way outside the houses, and a gate that stands open. */
    private void gates(Carpentry c, Settlement s, Settlements settlements) {
        List<Double> done = new ArrayList<>();
        for (float ring = s.radius + 12f; ring < s.radius + 19f; ring += 1.5f) {
            for (int k = 0; k < 120; k++) {
                double a = k * Math.PI / 60;
                float x = s.x + (float) Math.cos(a) * ring, z = s.z + (float) Math.sin(a) * ring;
                boolean had = false;
                for (double d : done) {
                    had |= Math.abs(Math.IEEEremainder(d - a, Math.PI * 2)) < 0.55;
                }
                if (had || map.tracks().roadAt(x, z) < CROWN) {
                    continue;
                }
                // The middle of the road here, and the way it runs: from where it is a little nearer in to a little farther out.
                float[] in = middle(x, z, s, ring - 3f), at = middle(x, z, s, ring), out = middle(x, z, s, ring + 3f);
                if (in == null || at == null || out == null) {
                    continue;
                }
                float dx = out[0] - in[0], dz = out[1] - in[1], l = (float) Math.hypot(dx, dz);
                if (l < 3f) {
                    continue;
                }
                if (gate(c, at[0], at[1], dx / l, dz / l, settlements)) {
                    done.add(a);
                }
            }
        }
    }

    /** The middle of the road that crosses a ring about a village near a point of it. */
    private float[] middle(float x, float z, Settlement s, float ring) {
        double a = Math.atan2(z - s.z, x - s.x), sum = 0;
        int n = 0;
        for (int k = -14; k <= 14; k++) {
            double b = a + k * 0.02;
            if (map.tracks().roadAt(s.x + (float) Math.cos(b) * ring, s.z + (float) Math.sin(b) * ring) >= CROWN) {
                sum += b;
                n++;
            }
        }
        return n == 0 ? null : new float[]{s.x + (float) Math.cos(sum / n) * ring, s.z + (float) Math.sin(sum / n) * ring};
    }

    private static final float BAY = 1.30f, HALF = 1.75f;

    private boolean gate(Carpentry c, float x, float z, float dx, float dz, Settlements settlements) {
        float ax = -dz, az = dx;
        int[] bays = new int[2];
        for (int side = 0; side < 2; side++) {
            float s = side * 2 - 1;
            for (int k = 0; k <= 4; k++) {
                float px = x + ax * s * (HALF + BAY * k), pz = z + az * s * (HALF + BAY * k);
                if (!free(px, pz, 3.5f) || k > 0 && settlements.mask().cleared(px, pz) > 0.3f || Math.abs(map.groundAt(px, pz) - map.groundAt(x, z)) > 1.6f) {
                    break;
                }
                bays[side] = k;
            }
        }
        if (bays[0] < 2 || bays[1] < 2) {
            return false;
        }
        gates++;
        for (int side = 0; side < 2; side++) {
            float s = side * 2 - 1;
            float[] was = null;
            for (int k = 0; k <= bays[side]; k++) {
                float px = x + ax * s * (HALF + BAY * k), pz = z + az * s * (HALF + BAY * k), g = map.groundAt(px, pz), h0 = hash(px, pz, 21);
                float high = k == 0 ? 2.25f : 1.40f + 0.12f * h0, r = k == 0 ? 0.135f : 0.080f;
                c.log(px, g - 0.2f, pz, px + 0.05f * (h0 - 0.5f), g + high, pz + 0.05f * (h0 - 0.5f), r, r * 0.9f, Carpentry.LOG, h0, Carpentry.dye(POST, 0.9f + 0.25f * h0), 1f, 0.006f, 0f);
                if (k == 0) {
                    c.log(px, g + high, pz, px, g + high + 0.10f, pz, r * 1.25f, 0.02f, Carpentry.LOG, h0, Carpentry.dye(POST, 1.15f), 1f, 0f, 0f);
                }
                if (was != null) {
                    for (int q = 0; q < 3; q++) {
                        float y = 0.36f + 0.42f * q, h1 = hash(px + q, pz, 22);
                        // One rail in a dozen has come down at one end.
                        float slip = h1 > 0.92f ? y - 0.05f : 0f, o = 0.06f;
                        c.log(was[0] - ax * s * 0.12f + dx * o, was[2] + y + 0.03f * (h1 - 0.5f), was[1] - az * s * 0.12f + dz * o, px + ax * s * 0.12f + dx * o, g + y - slip, pz + az * s * 0.12f + dz * o,
                                0.054f, 0.044f, Carpentry.LOG, h1, Carpentry.dye(RAIL, 0.85f + 0.3f * h1), 0.8f, 0.016f, 0f);
                    }
                }
                was = new float[]{px, pz, g};
            }
        }
        // The gate swings outward on the one post and has stood open since anybody can remember.
        float s = hash(x, z, 23) < 0.5f ? -1f : 1f, hx = x + ax * s * HALF, hz = z + az * s * HALF, g = map.groundAt(hx, hz);
        float ox = dx * 0.94f + ax * s * 0.34f, oz = dz * 0.94f + az * s * 0.34f, len = 2.35f, sag = map.groundAt(hx + ox * len, hz + oz * len) - g - 0.04f;
        float[] wood = Carpentry.dye(RAIL, 1.05f);
        for (int q = 0; q < 4; q++) {
            float y = 0.34f + 0.38f * q;
            c.log(hx + ox * 0.10f, g + y, hz + oz * 0.10f, hx + ox * len, g + y + sag, hz + oz * len, 0.046f, 0.040f, Carpentry.LOG, 0.2f + 0.2f * q, wood, 1f, 0.006f, 0f);
        }
        for (int e = 0; e < 2; e++) {
            float t = e == 0 ? 0.14f : len - 0.06f, b = g + sag * t / len;
            c.log(hx + ox * t, b + 0.20f, hz + oz * t, hx + ox * t, b + 1.66f, hz + oz * t, 0.056f, 0.050f, Carpentry.LOG, 0.4f, wood, 1f, 0f, 0f);
        }
        c.log(hx + ox * 0.16f, g + 0.34f, hz + oz * 0.16f, hx + ox * (len - 0.1f), g + 1.48f + sag, hz + oz * (len - 0.1f), 0.042f, 0.040f, Carpentry.LOG, 0.7f, wood, 1f, 0f, 0f);
        return true;
    }

    // ------------------------------------------------------------ wet places

    /** Two lines of planks on sleepers, where the road goes through soft ground that is no bog yet. */
    private void wetPlaces(Carpentry c) {
        for (int cz = 2; cz < SIZE - 2; cz++) {
            for (int cx = 2; cx < SIZE - 2; cx++) {
                float x = mid(cx), z = mid(cz), bog = map.marshAt(x, z);
                if (bog < 0.10f || !road(cx, cz) || map.onCauseway(x, z, 2.5f) || map.isCrossing(x, z) || map.isWater(Math.round(x), Math.round(z)) || map.bridgeNear(x, z, 4f) != null) {
                    continue;
                }
                // The way the road runs, by where the rest of it lies.
                float xx = 0f, xz = 0f, zz = 0f;
                for (int oz = -2; oz <= 2; oz++) {
                    for (int ox = -2; ox <= 2; ox++) {
                        if (road(cx + ox, cz + oz)) {
                            xx += ox * ox;
                            xz += ox * oz;
                            zz += oz * oz;
                        }
                    }
                }
                double a = 0.5 * Math.atan2(2 * xz, xx - zz);
                float dx = (float) Math.cos(a), dz = (float) Math.sin(a);
                planks++;
                for (int side = -1; side <= 1; side += 2) {
                    float h0 = hash(x + side, z, 31), px = x - dz * 0.34f * side + dx * 0.2f * (h0 - 0.5f), pz = z + dx * 0.34f * side + dz * 0.2f * (h0 - 0.5f);
                    float g = map.groundAt(px, pz), rise = 0f;
                    c.plank(px, g + 0.085f, pz, -dz, dx, dx, dz, 0.15f, 1.10f, 0.022f, rise, h0, Carpentry.dye(WET, 0.85f + 0.3f * h0), 0.12f);
                }
                for (int e = -1; e <= 1; e += 2) {
                    float px = x + dx * 0.7f * e, pz = z + dz * 0.7f * e, g = map.groundAt(px, pz) + 0.03f;
                    c.log(px + dz * 0.62f, g, pz - dx * 0.62f, px - dz * 0.62f, g, pz + dx * 0.62f, 0.050f, 0.046f, Carpentry.LOG, hash(px, pz, 32), Carpentry.dye(POST, 0.8f), 0f, 0.01f, 0f);
                }
            }
        }
    }
}
