package com.crownandblade.render;

import com.crownandblade.core.GameClock;
import com.crownandblade.render.bake.Raster;
import com.crownandblade.render.bake.Skeps;
import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Settlement;
import com.crownandblade.world.Unit;
import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.material.RenderState;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.scene.VertexBuffer;
import com.jme3.texture.Image;
import com.jme3.texture.Texture;
import com.jme3.texture.Texture2D;
import com.jme3.texture.image.ColorSpace;
import com.jme3.util.BufferUtils;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Butterflies over the flowers, dragonflies and water striders on still
 * water, and bees about the hives by a village's orchard.
 *
 * As with the fireflies nothing is kept of them: which square of the land
 * has any, and where each of them is, follows from the time alone, so the
 * same meadow has the same ones however the camera comes and goes.
 */
public final class SmallLife {

    private static final int MAX = 1600, CELL = 7;
    /** Zoom at which they begin to be lost, and by which they are gone. */
    private static final float NEAR = 40f, FAR = 70f;
    /** Toward the viewer, by which they are lifted clear of what they sit on. */
    private static final float TX = 0.5486f, TY = 0.6309f, TZ = 0.5486f;
    private static final float RX = 0.70710678f, RZ = -0.70710678f;
    private static final float UX = -0.44612f, UY = 0.77586f, UZ = -0.44612f;

    /** Strips of ice the children slide on, for the next update: {x0, z0, x1, z1, how smooth 0..1}. */
    private List<float[]> slides = java.util.Collections.emptyList();

    public void setSlides(List<float[]> strips) {
        slides = strips;
    }

    /** Laid over the ground piece by piece, as it rises and falls. */
    private void ice(float[] s, float near) {
        float dx = s[2] - s[0], dz = s[3] - s[1], far = Math.max(0.1f, (float) Math.hypot(dx, dz)), wx = -dz / far * 0.30f, wz = dx / far * 0.30f;
        int n = 13;
        float a = Math.min(1f, s[4] * 1.4f) * near;
        for (int i = 0; i < n; i++) {
            float u0 = i / (float) n, u1 = (i + 1f) / n, x0 = s[0] + dx * u0, z0 = s[1] + dz * u0, x1 = s[0] + dx * u1, z1 = s[1] + dz * u1;
            float y0 = map.elevationAt(x0, z0), y1 = map.elevationAt(x1, z1);
            // Where along the whole of it a piece lies goes with it, for its ends to be round.
            quad((x0 + x1) / 2 + TX * 0.06f, (y0 + y1) / 2 + 0.03f + TY * 0.06f, (z0 + z1) / 2 + TZ * 0.06f, wx, 0f, wz,
                    (x1 - x0) / 2, (y1 - y0) / 2, (z1 - z0) / 2, ICE + (i + 0.5f) / n, n, 0.56f, 0.70f, 0.82f, 0.85f * a);
        }
    }

    private static final int ICE = 8;
    private static final int WING = 0, BODY = 1, BLUR = 2, TAIL = 3, SHADE = 4, BEE = 5, STRIDER = 6, RING = 7;
    /** Whites, brimstones, coppers, blues, a peacock; with the number that picks the pattern of the wing. */
    private static final float[][] WINGS = {{0.93f, 0.92f, 0.86f, 0.1f}, {0.95f, 0.86f, 0.28f, 0.2f}, {0.88f, 0.42f, 0.12f, 0.5f},
        {0.42f, 0.58f, 0.92f, 0.4f}, {0.70f, 0.22f, 0.14f, 0.85f}, {0.90f, 0.62f, 0.20f, 0.6f}};
    private static final float[][] TAILS = {{0.16f, 0.46f, 0.78f}, {0.16f, 0.62f, 0.36f}, {0.74f, 0.20f, 0.14f}};

    private final BattleMap map;
    private final Node node = new Node("small-life");
    private final Geometry geom, hives, shades;
    private final Texture2D plain, snowy;
    private final FloatBuffer pos, tex, col;
    private int count, butterflies, dragonflies, striders, bees;

    /** A village's hives. */
    private static final class Apiary {
        /** Null while there is no room for them. */
        float[] at;
        int houses = -1;
    }

    private final Map<Settlement, Apiary> yards = new IdentityHashMap<>();

    public SmallLife(AssetManager assets, BattleMap map) {
        this.map = map;
        pos = BufferUtils.createFloatBuffer(MAX * 18);
        tex = BufferUtils.createFloatBuffer(MAX * 24);
        col = BufferUtils.createFloatBuffer(MAX * 24);
        geom = geometry("small-life", new Material(assets, "MatDefs/Wing.j3md"), pos, tex, col);
        double scale = 72;
        Raster r = Raster.fitting(Skeps.HALF, 0, Skeps.HIGH, Skeps.HALF, scale);
        Skeps.draw(r);
        int n = r.width * r.height;
        int[] argb = new int[n];
        byte[] shadow = new byte[n];
        r.resolve(argb, new byte[n], shadow);
        plain = picture(argb, null, r.width, r.height);
        Raster s = Raster.fitting(Skeps.HALF, 0, Skeps.HIGH, Skeps.HALF, scale);
        s.snowed = true;
        Skeps.draw(s);
        s.resolve(argb, new byte[n], new byte[n]);
        snowy = picture(argb, null, r.width, r.height);
        left = (float) (-r.originX / scale);
        right = (float) ((r.width - r.originX) / scale);
        top = (float) (r.originY / scale);
        bottom = (float) ((r.originY - r.height) / scale);
        Material body = new Material(assets, "MatDefs/Picture.j3md");
        body.setTexture("ColorMap", plain);
        hives = geometry("hives", body, room(), room(), room());
        Material shade = new Material(assets, "MatDefs/Picture.j3md");
        shade.setTexture("ColorMap", picture(null, shadow, r.width, r.height));
        shade.setBoolean("Shade", true);
        shade.getAdditionalRenderState().setBlendMode(RenderState.BlendMode.Alpha);
        shade.getAdditionalRenderState().setDepthWrite(false);
        shades = geometry("hive-shadows", shade, room(), room(), room());
        node.attachChild(shades);
        node.attachChild(hives);
        node.attachChild(geom);
    }

    private final float left, right, top, bottom;

    private static FloatBuffer room() {
        return BufferUtils.createFloatBuffer(MOST_YARDS * 24);
    }

    private static final int MOST_YARDS = 24;

    private static Geometry geometry(String name, Material m, FloatBuffer pos, FloatBuffer tex, FloatBuffer col) {
        pos.put(new float[9]).flip();
        tex.put(new float[12]).flip();
        col.put(new float[12]).flip();
        Mesh mesh = new Mesh();
        mesh.setBuffer(VertexBuffer.Type.Position, 3, pos);
        mesh.setBuffer(VertexBuffer.Type.TexCoord, 4, tex);
        mesh.setBuffer(VertexBuffer.Type.Color, 4, col);
        mesh.updateBound();
        Geometry g = new Geometry(name, mesh);
        g.setMaterial(m);
        g.setQueueBucket(RenderQueue.Bucket.Transparent);
        g.setCullHint(Spatial.CullHint.Always);
        return g;
    }

    /** Rows bottom up, as the card wants them. */
    private static Texture2D picture(int[] argb, byte[] shadow, int w, int h) {
        ByteBuffer b = BufferUtils.createByteBuffer(w * h * 4);
        for (int y = h - 1; y >= 0; y--) {
            for (int x = 0; x < w; x++) {
                int p = argb == null ? (shadow[y * w + x] & 255) << 24 : argb[y * w + x];
                b.put((byte) (p >> 16)).put((byte) (p >> 8)).put((byte) p).put((byte) (p >>> 24));
            }
        }
        b.flip();
        Texture2D t = new Texture2D(new Image(Image.Format.RGBA8, w, h, b, ColorSpace.Linear));
        t.setMinFilter(Texture.MinFilter.Trilinear);
        t.setMagFilter(Texture.MagFilter.Bilinear);
        return t;
    }

    public Node node() {
        return node;
    }

    /** For tests: how many are to be seen, of butterflies, dragonflies, water striders and bees. */
    public int[] seen() {
        return new int[]{butterflies, dragonflies, striders, bees};
    }

    /** Where the hives of a village stand: {x, z}, or null. */
    public float[] hives(Settlement s) {
        Apiary y = yards.get(s);
        return y == null ? null : y.at;
    }

    /**
     * @param day  0 by night or in the wet .. 1 on a fair day
     * @param wind how strongly it blows, 0..1
     * @param snow how much of it lies, 0..1
     */
    public void update(float time, GameClock.Season season, float day, float wind, float snow, List<Settlement> villages,
                       float x, float z, float zoom) {
        count = butterflies = dragonflies = striders = bees = 0;
        pos.clear();
        tex.clear();
        col.clear();
        boolean spring = season == GameClock.Season.SPRING, summer = season == GameClock.Season.SUMMER;
        float warm = summer ? 1f : spring ? 0.75f : season == GameClock.Season.AUTUMN ? 0.25f : 0f;
        float near = Math.min(1f, (FAR - zoom) / (FAR - NEAR)), many = warm * day;
        apiaries(villages, x, z, zoom, snow, spring, near > 0f ? Math.min(1f, many * 1.4f) : 0f, time);
        for (float[] s : slides) {
            if (near > 0f && Math.abs(s[0] - x) < zoom * 2.2f && Math.abs(s[1] - z) < zoom * 2.2f) {
                ice(s, near);
            }
        }
        if (many > 0.02f && near > 0f) {
            int reach = (int) Math.ceil(zoom * 2.0f / CELL), cx = (int) Math.floor(x / CELL), cz = (int) Math.floor(z / CELL);
            // From the middle out, so that what is dropped at the limit is at the edge.
            for (int ring = 0; ring <= reach && count < MAX - 60; ring++) {
                for (int j = -ring; j <= ring; j++) {
                    int step = Math.abs(j) == ring ? 1 : Math.max(1, ring * 2);
                    for (int i = -ring; i <= ring; i += step) {
                        cell(cx + i, cz + j, time, many, near, wind, summer);
                    }
                }
            }
        }
        show(geom, pos, tex, col, count > 0);
    }

    private static void show(Geometry g, FloatBuffer pos, FloatBuffer tex, FloatBuffer col, boolean any) {
        if (!any) {
            g.setCullHint(Spatial.CullHint.Always);
            return;
        }
        pos.flip();
        tex.flip();
        col.flip();
        Mesh m = g.getMesh();
        m.getBuffer(VertexBuffer.Type.Position).updateData(pos);
        m.getBuffer(VertexBuffer.Type.TexCoord).updateData(tex);
        m.getBuffer(VertexBuffer.Type.Color).updateData(col);
        m.updateCounts();
        m.updateBound();
        g.updateModelBound();
        g.setCullHint(Spatial.CullHint.Inherit);
    }

    // ----------------------------------------------------------- the ground

    /** The noise of Clouds.glsllib, to the letter: the flowers are drawn with it. */
    private static float speck(float x, float y) {
        float a = fract(x * 123.34f), b = fract(y * 456.21f), d = a * (a + 45.32f) + b * (b + 45.32f);
        return fract((a + d) * (b + d));
    }

    private static float noise(float x, float y) {
        float i = (float) Math.floor(x), j = (float) Math.floor(y), u = x - i, v = y - j;
        u = u * u * (3f - 2f * u);
        v = v * v * (3f - 2f * v);
        float a = speck(i, j), b = speck(i + 1, j), c = speck(i, j + 1), d = speck(i + 1, j + 1);
        return (a + (b - a) * u) * (1f - v) + (c + (d - c) * u) * v;
    }

    /** How thick the flowers stand on a spot, 0..1, as the ground is painted (Terrain.frag). */
    float bloom(float x, float z) {
        int max = BattleMap.VERTS - 2;
        if (x < 2 || z < 2 || x > max || z > max || map.isWater(Math.round(x), Math.round(z))
                || map.terrain(Math.round(x), Math.round(z)) != com.crownandblade.world.WorldMap.Terrain.PLAINS) {
            return 0f;
        }
        float k = Math.max(0f, Math.min(1f, (noise(x * 0.09f + 31f, z * 0.09f + 31f) - 0.50f) / 0.12f));
        return k * k * (3f - 2f * k) * (1f - Math.min(1f, map.coverAt(x, z) * 1.6f));
    }

    /** Still or slow water: a lake, a pool of the fen, the edge of a river. */
    private boolean still(float x, float z) {
        int max = BattleMap.VERTS - 2;
        return x > 2 && z > 2 && x < max && z < max && (map.isLake(x, z) || map.riverDepthAt(x, z) > 0.12f || map.marshAt(x, z) > 0.75f);
    }

    private float over(float x, float z) {
        return Math.max(map.elevationAt(x, z), map.waterLevelAt(x, z));
    }

    // ------------------------------------------------------------- the air

    private static final byte NOTHING = 1, FLOWERS = 2, WATER = 4;
    private static final int SQUARES = BattleMap.VERTS / CELL + 2;
    /** What there is in a square, looked up the first time it comes into view; 0 not yet. */
    private final byte[] lies = new byte[SQUARES * SQUARES];

    private byte lie(int i, int j, float x, float z) {
        byte has = lies[j * SQUARES + i];
        if (has == 0) {
            has = NOTHING;
            for (int k = 0; k < 81; k++) {
                float px = x + (k % 9 - 4) * 1.02f, pz = z + (k / 9 - 4) * 1.02f;
                has |= bloom(px, pz) > 0.12f ? FLOWERS : 0;
                has |= still(px, pz) ? WATER : 0;
            }
            lies[j * SQUARES + i] = has;
        }
        return has;
    }

    private void cell(int i, int j, float time, float many, float near, float wind, boolean summer) {
        float x = (i + 0.5f) * CELL, z = (j + 0.5f) * CELL;
        int max = BattleMap.VERTS - 2;
        if (x < 3 || z < 3 || x > max - 1 || z > max - 1) {
            return;
        }
        byte has = lie(i, j, x, z);
        if (has == NOTHING) {
            return;
        }
        float dice = (has & FLOWERS) == 0 ? 1f : hash(i, j, 0);
        if (dice < 0.42f * many) {
            int n = 1 + (int) (hash(i, j, 1) * 3.2f);
            for (int k = 0; k < n; k++) {
                butterfly(i, j, k, x, z, time, near, wind);
            }
        }
        if ((has & WATER) != 0 && many > 0.3f && hash(i, j, 2) < 0.70f * many) {
            for (int k = 0; k < 2; k++) {
                dragonfly(i, j, k, x, z, time, near);
            }
        }
        if ((has & WATER) != 0 && many > 0.2f && hash(i, j, 3) < 0.55f) {
            for (int k = 0; k < 4; k++) {
                strider(i, j, k, x, z, time, near);
            }
        }
    }

    private final float[] here = new float[2], there = new float[2];

    /** The n-th flower one of them goes to: the best of three. False when there are none. */
    private boolean flower(int i, int j, int k, int n, float x, float z, float[] at) {
        float best = 0.12f;
        for (int t = 0; t < 3; t++) {
            float px = x + (hash(i * 31 + n, j, 40 + k * 7 + t) - 0.5f) * 8f, pz = z + (hash(i, j * 31 + n, 70 + k * 7 + t) - 0.5f) * 8f;
            float b = bloom(px, pz);
            if (b > best) {
                best = b;
                at[0] = px;
                at[1] = pz;
            }
        }
        return best > 0.12f;
    }

    private void butterfly(int i, int j, int k, float x, float z, float time, float near, float wind) {
        float a = hash(i, j, 10 + k), b = hash(i, j, 20 + k), turn = time / (5.5f + 3.5f * b) + a * 7f;
        int n = (int) Math.floor(turn);
        if (!flower(i, j, k, n, x, z, here) || !flower(i, j, k, n + 1, x, z, there)) {
            return;
        }
        float u = (turn - n) / 0.60f;
        boolean flies = u < 1f;
        u = Math.min(1f, u);
        float s = u * u * (3f - 2f * u), high = (float) Math.sin(Math.PI * u);
        float dx = there[0] - here[0], dz = there[1] - here[1], far = Math.max(0.1f, (float) Math.hypot(dx, dz));
        float q = time * 2.7f + a * 40f, side = high * (0.42f * (float) Math.sin(q) + 0.22f * (float) Math.sin(q * 2.3f + b * 9f));
        float px = here[0] + dx * s - dz / far * side, pz = here[1] + dz * s + dx / far * side;
        float ground = map.elevationAt(px, pz);
        float y = ground + 0.16f + high * (0.55f + 0.35f * b + 0.16f * (float) Math.sin(time * 6.1f + a * 30f)) * (1f - 0.4f * wind);
        double head = Math.atan2(dz, dx) + (flies ? 0.9 * high * Math.cos(q) : 0) + (b - 0.5) * 0.8;
        // Beating in the air, now and then a glide; on a flower slowly opening and closing.
        float beat = flies ? 0.35f + 0.95f * (float) Math.sin(time * 17f + a * 50f) * (Math.sin(q * 0.9f) > 0.75 ? 0.25f : 1f)
                : 0.85f + 0.55f * (float) Math.sin(time * 1.6f + a * 20f);
        float[] w = WINGS[(int) (hash(i, j, 30 + k) * WINGS.length)];
        float size = 0.155f + 0.045f * b;
        shade(px, ground, pz, size * (1.1f - 0.3f * high), y - ground, near);
        creature(px, y, pz, (float) Math.cos(head), (float) Math.sin(head), size, beat, w, near);
        butterflies++;
    }

    /** Two wings hinged along the body, each a quad standing at its own slant to the light. */
    private void creature(float x, float y, float z, float hx, float hz, float size, float raised, float[] w, float a) {
        float c = (float) Math.cos(raised), s = (float) Math.sin(raised), len = size * 0.95f;
        x += TX * 0.35f;
        y += TY * 0.35f;
        z += TZ * 0.35f;
        for (int e = -1; e <= 1; e += 2) {
            float ox = -hz * e * c * size, oy = s * size, oz = hx * e * c * size;
            // The light falls from the left of the view and above.
            float lit = Math.max(0f, Math.min(1f, 0.55f + 0.45f * c + 0.35f * e * s * (hz + hx) * 0.7f));
            quad(x + ox * 0.5f, y + oy * 0.5f, z + oz * 0.5f, ox * 0.5f, oy * 0.5f, oz * 0.5f, hx * len, 0f, hz * len,
                    WING + w[3], lit, w[0], w[1], w[2], a);
        }
        quad(x + TX * 0.02f, y + TY * 0.02f, z + TZ * 0.02f, -hz * size * 0.10f, 0f, hx * size * 0.10f, hx * len * 0.85f, 0f, hz * len * 0.85f,
                BODY + 0.5f, 1f, 0.16f, 0.12f, 0.09f, a);
    }

    private void dragonfly(int i, int j, int k, float x, float z, float time, float near) {
        float a = hash(i, j, 110 + k), b = hash(i, j, 120 + k), turn = time / (1.5f + 0.9f * b) + a * 9f;
        int n = (int) Math.floor(turn);
        if (!pool(i, j, k, n, x, z, here) || !pool(i, j, k, n + 1, x, z, there)) {
            return;
        }
        // A dart, and it hangs in the air on the spot.
        float u = Math.min(1f, (turn - n) / 0.26f), s = u * u * (3f - 2f * u);
        float dx = there[0] - here[0], dz = there[1] - here[1];
        float px = here[0] + dx * s + 0.03f * (float) Math.sin(time * 3f + a * 9f), pz = here[1] + dz * s + 0.03f * (float) Math.cos(time * 2.6f + a * 5f);
        float ground = over(px, pz), y = ground + 0.45f + 0.35f * b + 0.04f * (float) Math.sin(time * 4f + a * 20f);
        double head = Math.atan2(dz, dx);
        float hx = (float) Math.cos(head), hz = (float) Math.sin(head), size = 0.25f;
        shade(px, ground, pz, size * 0.8f, y - ground, near * 0.7f);
        px += TX * 0.4f;
        y += TY * 0.4f;
        pz += TZ * 0.4f;
        float[] t = TAILS[(int) (hash(i, j, 130 + k) * TAILS.length)];
        quad(px - hx * size * 0.45f, y, pz - hz * size * 0.45f, -hz * size * 0.15f, 0f, hx * size * 0.15f, hx * size, 0f, hz * size,
                TAIL + 0.5f, 1f, t[0], t[1], t[2], near);
        float glint = 0.5f + 0.5f * (float) Math.sin(time * 23f + a * 60f);
        quad(px + hx * size * 0.08f + TX * 0.02f, y + TY * 0.02f, pz + hz * size * 0.08f + TZ * 0.02f, -hz * size * 1.05f, 0.05f * size * (glint - 0.5f),
                hx * size * 1.05f, hx * size * 0.62f, 0f, hz * size * 0.62f, BLUR + 0.5f, glint, 1f, 1f, 1f, near);
        dragonflies++;
    }

    private boolean pool(int i, int j, int k, int n, float x, float z, float[] at) {
        for (int t = 0; t < 4; t++) {
            float px = x + (hash(i * 17 + n, j, 140 + k * 5 + t) - 0.5f) * 6.5f, pz = z + (hash(i, j * 17 + n, 160 + k * 5 + t) - 0.5f) * 6.5f;
            if (still(px, pz)) {
                at[0] = px;
                at[1] = pz;
                return true;
            }
        }
        return false;
    }

    private void strider(int i, int j, int k, float x, float z, float time, float near) {
        float cx = x + (hash(i, j, 200 + k) - 0.5f) * 5f, cz = z + (hash(i, j, 210 + k) - 0.5f) * 5f;
        if (!map.isLake(cx, cz) && !(map.marshAt(cx, cz) > 0.4f && map.isWater(Math.round(cx), Math.round(cz)))) {
            return;
        }
        float a = hash(i, j, 220 + k), turn = time / (0.8f + 0.8f * a) + a * 5f;
        int n = (int) Math.floor(turn);
        float x0 = cx + (hash(i + n, j, 230 + k) - 0.5f) * 1.1f, z0 = cz + (hash(i, j + n, 240 + k) - 0.5f) * 1.1f;
        float x1 = cx + (hash(i + n + 1, j, 230 + k) - 0.5f) * 1.1f, z1 = cz + (hash(i, j + n + 1, 240 + k) - 0.5f) * 1.1f;
        float t = turn - n, u = Math.min(1f, t / 0.18f), s = 1f - (1f - u) * (1f - u);
        float px = x0 + (x1 - x0) * s, pz = z0 + (z1 - z0) * s, y = over(px, pz) + 0.04f;
        double head = Math.atan2(z1 - z0, x1 - x0);
        float hx = (float) Math.cos(head), hz = (float) Math.sin(head), size = 0.12f, r = 0.30f;
        // Rings run out from where it kicked off.
        quad(x0 + TX * 0.1f, over(x0, z0) + 0.03f + TY * 0.1f, z0 + TZ * 0.1f, r, 0f, 0f, 0f, 0f, r, RING + 0.5f, Math.min(1f, t * 1.2f), 0.72f, 0.82f, 0.88f, 0.55f * near);
        quad(px + TX * 0.14f, y + TY * 0.14f, pz + TZ * 0.14f, -hz * size, 0f, hx * size, hx * size, 0f, hz * size, STRIDER + 0.5f, 1f, 0.12f, 0.10f, 0.08f, near);
        striders++;
    }

    // -------------------------------------------------------------- the bees

    private void apiaries(List<Settlement> villages, float x, float z, float zoom, float snow, boolean spring, float busy, float time) {
        FloatBuffer[] a = buffers(hives), b = buffers(shades);
        int shown = 0;
        for (Settlement s : villages) {
            if (s.orchard == null || s.orchard.isEmpty()) {
                continue;
            }
            Apiary y = yards.computeIfAbsent(s, k -> new Apiary());
            if (y.houses != s.houses.size()) {
                y.houses = s.houses.size();
                y.at = place(s);
            }
            if (y.at == null || s.population() == 0 || shown >= MOST_YARDS || Math.abs(y.at[0] - x) > zoom * 2.2f || Math.abs(y.at[1] - z) > zoom * 2.2f) {
                continue;
            }
            shown++;
            float ground = map.elevationAt(y.at[0], y.at[1]);
            card(a, y.at[0], ground, y.at[1], 1.0f, 1f);
            card(b, y.at[0], ground, y.at[1], 0.12f, 1f);
            if (busy > 0.05f) {
                swarm(s, y.at, ground, spring, busy, time);
            }
        }
        hives.getMaterial().setTexture("ColorMap", snow > 0.35f ? snowy : plain);
        show(hives, a[0], a[1], a[2], shown > 0);
        show(shades, b[0], b[1], b[2], shown > 0);
    }

    private static FloatBuffer[] buffers(Geometry g) {
        FloatBuffer[] f = {(FloatBuffer) g.getMesh().getBuffer(VertexBuffer.Type.Position).getData(),
            (FloatBuffer) g.getMesh().getBuffer(VertexBuffer.Type.TexCoord).getData(), (FloatBuffer) g.getMesh().getBuffer(VertexBuffer.Type.Color).getData()};
        for (FloatBuffer b : f) {
            b.clear();
        }
        return f;
    }

    private void card(FloatBuffer[] f, float x, float y, float z, float lift, float a) {
        for (int k = 0; k < 6; k++) {
            float u = (QX[k] + 1f) / 2f, v = (QY[k] + 1f) / 2f, p = left + (right - left) * u, q = bottom + (top - bottom) * v;
            f[0].put(x + RX * p + UX * q + TX * lift).put(y + UY * q + TY * lift).put(z + RZ * p + UZ * q + TZ * lift);
            f[1].put(u).put(v).put(0f).put(0f);
            f[2].put(1f).put(1f).put(1f).put(a);
        }
    }

    /** On the edge of the orchard, clear of its trees, the houses and the fields; nearest the village first. */
    private float[] place(Settlement s) {
        float cx = 0f, cz = 0f;
        for (float[] t : s.orchard) {
            cx += t[0] / s.orchard.size();
            cz += t[1] / s.orchard.size();
        }
        double home = Math.atan2(s.z - cz, s.x - cx);
        for (int ring = 0; ring < 4; ring++) {
            for (int k = 0; k < 16; k++) {
                double a = home + ((k & 1) == 0 ? 1 : -1) * ((k + 1) / 2) * Math.PI / 8, r = 4.5 + 1.5 * ring;
                float x = cx + (float) (Math.cos(a) * r), z = cz + (float) (Math.sin(a) * r);
                if (clear(s, x, z)) {
                    return new float[]{x, z};
                }
            }
        }
        return null;
    }

    private boolean clear(Settlement s, float x, float z) {
        if (x < 4 || z < 4 || x > BattleMap.VERTS - 5 || z > BattleMap.VERTS - 5 || !Unit.passable(map, x, z, false)
                || !Yard.open(s, map, true, x, z, 1.2f) || map.coverAt(x, z) > 0.45f) {
            return false;
        }
        for (float[] t : s.orchard) {
            if (Math.hypot(t[0] - x, t[1] - z) < 2.1) {
                return false;
            }
        }
        for (Settlement.Field f : s.fields) {
            if (Math.hypot(f.x - x, f.z - z) < Math.hypot(f.halfWidth, f.halfDepth) + 1.0) {
                return false;
            }
        }
        return s.mill == null || Math.hypot(s.mill[0] - x, s.mill[1] - z) > 4;
    }

    private void swarm(Settlement s, float[] at, float ground, boolean spring, float busy, float time) {
        int many = Math.round(16 * busy);
        for (int k = 0; k < many && count < MAX - 20; k++) {
            float a = hash(s.id, k, 300), b = hash(s.id, k, 301);
            float mouth = (k % 3 - 1) * 0.60f, mx = at[0] + RX * mouth + 0.20f, mz = at[1] + RZ * mouth + 0.20f, my = ground + 0.46f;
            float x, y, z;
            if (k % 3 == 0) {
                // About the mouth of the hive, in a knot.
                float q = time * (2.2f + a) + a * 30f;
                x = mx + 0.34f * (float) Math.sin(q) + 0.10f * (float) Math.sin(q * 3.1f);
                z = mz + 0.34f * (float) Math.cos(q * 0.83f + b * 9f) + 0.10f * (float) Math.cos(q * 2.7f);
                y = my + 0.12f + 0.20f * (float) Math.sin(q * 1.27f + b * 5f);
            } else {
                // Out to a flower, busy there a while, and home again.
                float turn = time / (8f + 6f * b) + a * 11f;
                int n = (int) Math.floor(turn);
                float u = turn - n, fx, fz, fy;
                if (spring) {
                    float[] t = s.orchard.get((int) (hash(s.id + n, k, 302) * s.orchard.size()));
                    fx = t[0] + 0.9f + 0.7f * (hash(s.id + n, k, 303) - 0.5f);
                    fz = t[1] + 0.9f + 0.7f * (hash(s.id + n, k, 304) - 0.5f);
                    fy = map.elevationAt(t[0], t[1]) + 2.9f + 1.0f * hash(s.id + n, k, 305);
                } else {
                    double w = hash(s.id + n, k, 306) * Math.PI * 2;
                    float r = 2.5f + 5f * hash(s.id + n, k, 307);
                    fx = at[0] + (float) Math.cos(w) * r;
                    fz = at[1] + (float) Math.sin(w) * r;
                    fy = map.elevationAt(fx, fz) + 0.15f;
                }
                float out = u < 0.28f ? u / 0.28f : u < 0.70f ? 1f : (1f - u) / 0.30f, e = out * out * (3f - 2f * out), q = time * 5f + a * 40f;
                float loose = 0.10f + 0.30f * (float) Math.sin(Math.PI * out);
                x = mx + (fx - mx) * e + loose * (float) Math.sin(q);
                z = mz + (fz - mz) * e + loose * (float) Math.cos(q * 0.8f + b * 4f);
                y = my + (fy - my) * e + (0.7f + 0.5f * b) * (float) Math.sin(Math.PI * out) + 0.06f * (float) Math.sin(q * 1.7f);
            }
            float r = 0.062f;
            x += TX * 1.3f;
            y += TY * 1.3f;
            z += TZ * 1.3f;
            quad(x, y, z, RX * r, 0f, RZ * r, UX * r, UY * r, UZ * r, BEE + 0.5f, 1f, 0.86f, 0.58f, 0.14f, 1f);
            bees++;
        }
    }

    // --------------------------------------------------------------- drawing

    private void shade(float x, float ground, float z, float size, float up, float a) {
        float s = size * (1f + 0.5f * up);
        quad(x + 0.10f * up + TX * 0.08f, ground + 0.02f + TY * 0.08f, z - 0.25f * up + TZ * 0.08f, s, 0f, 0f, 0f, 0f, s * 0.7f, SHADE + 0.5f, 1f,
                0f, 0f, 0f, 0.30f * a / (1f + up));
    }

    private static final float[] QX = {-1, 1, 1, -1, 1, -1}, QY = {-1, -1, 1, -1, 1, 1};

    /** A quad about a point, by its half axes: across, and along. */
    private void quad(float x, float y, float z, float ax, float ay, float az, float bx, float by, float bz, float form, float lit,
                      float r, float g, float b, float a) {
        if (count >= MAX) {
            return;
        }
        count++;
        r = Smoke.linear(r);
        g = Smoke.linear(g);
        b = Smoke.linear(b);
        for (int k = 0; k < 6; k++) {
            float p = QX[k], q = QY[k];
            pos.put(x + ax * p + bx * q).put(y + ay * p + by * q).put(z + az * p + bz * q);
            tex.put(p).put(q).put(form).put(lit);
            col.put(r).put(g).put(b).put(a);
        }
    }

    private static float fract(float v) {
        return v - (float) Math.floor(v);
    }

    private static float hash(int i, int j, int k) {
        int h = i * 0x9E3779B1 ^ j * 0x85EBCA77 ^ k * 0xC2B2AE3D;
        h ^= h >>> 15;
        h *= 0x2C1B3C6D;
        h ^= h >>> 12;
        h *= 0x297A2D39;
        h ^= h >>> 15;
        return (h & 0xFFFFFF) / (float) 0x1000000;
    }
}
