package com.crownandblade.render;

import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.VertexBuffer;
import com.jme3.util.BufferUtils;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;

/**
 * Fire as light, not as a picture: burning roofs, trees, bridges and the
 * campfire, each tongue a quad that faces the camera and is shaded on the
 * card (Shaders/Flame.frag) - a torn, licking teardrop, white at the root,
 * red at the tip, added onto the scene behind it.
 *
 * The baked fire sprites it replaces could only fade by dithering and only
 * change in whole frames twelve times a second; these flicker smoothly and
 * glow, and no two tongues move alike.
 *
 * Built like the smoke: begin, a tongue per flame, end - one mesh, one draw.
 */
public final class Flames {

    private static final int MAX = 2400;
    /** The camera's fixed axes, as the sprite batch uses them. */
    private static final float RX = 0.70710678f, RZ = -0.70710678f;
    private static final float UX, UY, UZ, TX, TY, TZ;

    static {
        double tx = 1, ty = 1.15, tz = 1;
        double tl = Math.sqrt(tx * tx + ty * ty + tz * tz);
        TX = (float) (tx / tl);
        TY = (float) (ty / tl);
        TZ = (float) (tz / tl);
        double ux = -TX * TY, uy = 1 - TY * TY, uz = -TZ * TY;
        double ul = Math.sqrt(ux * ux + uy * uy + uz * uz);
        UX = (float) (ux / ul);
        UY = (float) (uy / ul);
        UZ = (float) (uz / ul);
    }

    private final Geometry geom;
    private final Material material;
    private final FloatBuffer pos, tex;
    private int count;
    private boolean drawnEmpty;

    public Flames(AssetManager assets) {
        pos = BufferUtils.createFloatBuffer(MAX * 4 * 3);
        tex = BufferUtils.createFloatBuffer(MAX * 4 * 4);
        ShortBuffer idx = BufferUtils.createShortBuffer(MAX * 6);
        for (int i = 0; i < MAX; i++) {
            short b = (short) (i * 4);
            idx.put(b).put((short) (b + 1)).put((short) (b + 2));
            idx.put(b).put((short) (b + 2)).put((short) (b + 3));
        }
        idx.flip();
        Mesh mesh = new Mesh();
        mesh.setBuffer(VertexBuffer.Type.Position, 3, pos);
        mesh.setBuffer(VertexBuffer.Type.TexCoord, 4, tex);
        mesh.setBuffer(VertexBuffer.Type.Index, 3, idx);
        mesh.getBuffer(VertexBuffer.Type.Position).setUsage(VertexBuffer.Usage.Stream);
        mesh.getBuffer(VertexBuffer.Type.TexCoord).setUsage(VertexBuffer.Usage.Stream);
        material = new Material(assets, "MatDefs/Flame.j3md");
        material.setFloat("Time", 0f);
        geom = new Geometry("flames", mesh);
        geom.setMaterial(material);
        // After the smoke and the other blended things: a fire seen through
        // its own black smoke would be dimmed to nothing, and light added
        // last is what the eye expects of flame. The battle draws this bucket
        // through a TranslucentBucketFilter: left to itself it would be drawn
        // after the post-processing, with no scene depth to hide it, and a
        // fire behind a hill would show through the hill.
        geom.setQueueBucket(RenderQueue.Bucket.Translucent);
        // The quads are rewritten every frame; culling them by an old bound
        // would lose fires at the edge of the view.
        geom.setCullHint(com.jme3.scene.Spatial.CullHint.Never);
        begin();
        end(0f);
    }

    public Geometry geometry() {
        return geom;
    }

    /** 0 calm .. 1 a gale: flames bend and embers fly downwind. */
    public void setWind(Wind air) {
        this.wind = air.strength();
        this.dirX = air.dirX();
        this.dirZ = air.dirZ();
    }

    private float wind, dirX = 0.427f, dirZ = -0.904f;

    // ------------------------------------------------------------ hot air

    /** Numbers per source of hot air: x, y, z, radius, strength. */
    static final int HEAT_STRIDE = 5;
    private static final int MAX_HEAT = 128;
    private final float[] heats = new float[MAX_HEAT * HEAT_STRIDE];
    private int heatCount;
    private float time;

    /**
     * Hot air standing over a fire, for the picture to shimmer in.
     *
     * @param radius   about how wide the fire is, in world units
     * @param strength 0 none .. 1 a house ablaze
     */
    public void hotAir(float x, float y, float z, float radius, float strength) {
        if (heatCount >= MAX_HEAT || strength <= 0f) {
            return;
        }
        int o = heatCount++ * HEAT_STRIDE;
        heats[o] = x;
        heats[o + 1] = y;
        heats[o + 2] = z;
        heats[o + 3] = radius;
        heats[o + 4] = strength;
    }

    float[] heats() {
        return heats;
    }

    int heatCount() {
        return heatCount;
    }

    float time() {
        return time;
    }

    // ------------------------------------------------------------- embers

    /**
     * Embers off a fire: carried up on its heat, wandering in the eddies,
     * blown downwind, glowing red as they cool. Nothing is simulated - like
     * the smoke, each is a function of time, so the stream is the same at
     * any frame rate - and each is a short streak along its own path.
     *
     * @param n      embers in the air at once
     * @param spread how far from the middle they start
     * @param rise   how fast they climb, world units a second
     */
    public void embers(float x, float y, float z, int n, float spread, float rise, float seed, float now) {
        for (int k = 0; k < n; k++) {
            float rate = 0.42f + 0.38f * hash(k, seed, 1.7f);
            float clock = now * rate + hash(k, seed, 5.3f);
            float turn = (float) Math.floor(clock);
            float ph = clock - turn;
            // Every time round it is another ember, from another spot.
            float s = seed + (turn % 997f) * 0.137f;
            float angle = hash(k, s, 2.9f) * 6.2832f;
            float r = spread * (float) Math.sqrt(hash(k, s, 7.1f));
            float climb = rise * (0.7f + 0.6f * hash(k, s, 3.3f)) / rate;
            float bx = x + (float) Math.cos(angle) * r, bz = z + (float) Math.sin(angle) * r;
            float tail = Math.max(0f, ph - 0.035f);
            float glow = (1f - ph) * Math.min(1f, ph * 12f);
            glow *= 0.72f + 0.28f * (float) Math.sin(now * 21f + k * 2.3f);
            ember(bx + driftX(ph, rate, k, s), y + lift(ph, climb), bz + driftZ(ph, rate, k, s),
                    bx + driftX(tail, rate, k, s), y + lift(tail, climb), bz + driftZ(tail, rate, k, s),
                    (0.10f + 0.09f * hash(k, s, 8.8f)) * (1f - 0.45f * ph), glow);
        }
        // Over a big fire flakes of ash come down again, a good way off.
        for (int k = 0; k < (n >= 14 ? n / 2 : 0); k++) {
            float rate = 0.13f + 0.07f * hash(k, seed, 11.3f), clock = now * rate + hash(k, seed, 12.9f), turn = (float) Math.floor(clock), ph = clock - turn;
            float s = seed + (turn % 997f) * 0.211f, angle = hash(k, s, 13.7f) * 6.2832f, r = spread + 2.6f * ph * (0.4f + hash(k, s, 14.1f));
            float sway = (float) Math.sin(now * (1.3f + hash(k, s, 15.7f)) + k) * 0.35f;
            float up = rise * 1.15f * (0.6f + 0.5f * hash(k, s, 16.3f)) * (float) Math.sin(Math.min(1f, ph * 1.05f) * Math.PI);
            float fly = wind * 9f * ph;
            flake(x + (float) Math.cos(angle) * r + dirX * fly + sway * RX, y + up - 0.8f * ph, z + (float) Math.sin(angle) * r + dirZ * fly + sway * RZ,
                    0.045f + 0.05f * hash(k, s, 17.9f), Math.min(1f, (1f - ph) * 1.25f) * Math.min(1f, ph * 14f), hash(k, s, 18.1f));
        }
    }

    private void flake(float x, float y, float z, float half, float glow, float own) {
        if (count >= MAX || glow <= 0.01f) {
            return;
        }
        count++;
        square(pos, tex, x + TX * EMBER_LIFT, y + TY * EMBER_LIFT, z + TZ * EMBER_LIFT, half, ASH - own * 0.9f, glow);
    }

    /** What kind of quad it is, told to the shader by a seed below nought; for the last two its fraction is the quad's own number. */
    static final float EMBER = -1f, SPARK = -2f, FLASH = -3f, ASH = -5f, BOLT = -7f;

    /** A quad facing the camera. */
    static void square(FloatBuffer pos, FloatBuffer tex, float x, float y, float z, float half, float kind, float heat) {
        for (int c = 0; c < 4; c++) {
            float u = c == 1 || c == 2 ? 1f : 0f, v = c >= 2 ? 1f : 0f, px = (u * 2f - 1f) * half, py = (v * 2f - 1f) * half;
            pos.put(x + RX * px + UX * py).put(y + UY * py).put(z + RZ * px + UZ * py);
            tex.put(u).put(v).put(kind).put(heat);
        }
    }

    /** A streak ending at a point: the way it goes on the screen is (ax, ay). */
    static void streak(FloatBuffer pos, FloatBuffer tex, float x, float y, float z, float ax, float ay, float half, float length, float kind, float heat) {
        for (int c = 0; c < 4; c++) {
            float u = c == 1 || c == 2 ? 1f : 0f, v = c >= 2 ? 1f : 0f, across = (u * 2f - 1f) * half, fore = (v - 0.9f) * length;
            float px = ay * across + ax * fore, py = -ax * across + ay * fore;
            pos.put(x + RX * px + UX * py).put(y + UY * py).put(z + RZ * px + UZ * py);
            tex.put(u).put(v).put(kind).put(heat);
        }
    }

    /** Quick off the fire, slowing as the ember cools and the draught lets go. */
    private static float lift(float ph, float climb) {
        return climb * (ph - 0.38f * ph * ph);
    }

    private float driftX(float ph, float rate, int k, float s) {
        return dirX * wind * 3.3f * ph * ph / rate + ph * 0.7f * (float) Math.sin(ph * 9f + k * 1.9f + s);
    }

    private float driftZ(float ph, float rate, int k, float s) {
        return dirZ * wind * 3.3f * ph * ph / rate + ph * 0.7f * (float) Math.cos(ph * 7.5f + k * 2.7f + s);
    }

    private static float hash(int k, float a, float b) {
        double v = Math.sin(k * 12.9898 + a * 78.233 + b * 37.719) * 43758.5453;
        return (float) (v - Math.floor(v));
    }

    /** One ember as a streak from its tail to its head, facing the camera. */
    private void ember(float hx, float hy, float hz, float tx, float ty, float tz, float half, float glow) {
        if (count >= MAX || glow <= 0.01f) {
            return;
        }
        count++;
        // Its path as the screen sees it.
        float sx = (hx - tx) * RX + (hz - tz) * RZ;
        float sy = (hx - tx) * UX + (hy - ty) * UY + (hz - tz) * UZ;
        float len = (float) Math.sqrt(sx * sx + sy * sy);
        float ax = len > 1e-4f ? sx / len : 0f, ay = len > 1e-4f ? sy / len : 1f;
        float along = half + Math.min(len, 0.5f) * 0.5f;
        float cx = (hx + tx) * 0.5f + TX * EMBER_LIFT, cy = (hy + ty) * 0.5f + TY * EMBER_LIFT;
        float cz = (hz + tz) * 0.5f + TZ * EMBER_LIFT;
        for (int c = 0; c < 4; c++) {
            float u = c == 1 || c == 2 ? 1f : 0f, v = c >= 2 ? 1f : 0f;
            float across = (u * 2f - 1f) * half, fore = (v * 2f - 1f) * along;
            float px = ay * across + ax * fore, py = -ax * across + ay * fore;
            pos.put(cx + RX * px + UX * py).put(cy + UY * py).put(cz + RZ * px + UZ * py);
            // A negative seed tells the shader what this quad is.
            tex.put(u).put(v).put(EMBER).put(glow);
        }
    }

    /** Drawn just in front of the flames they come out of. */
    private static final float EMBER_LIFT = 5.4f;

    public void begin() {
        count = 0;
        heatCount = 0;
        pos.clear();
        tex.clear();
    }

    /**
     * One tongue of flame standing on (x, y, z).
     *
     * @param width  across, in world units
     * @param height root to tip
     * @param seed   keeps neighbouring tongues out of step
     * @param heat   0 a dying fire .. 1 a roaring one
     * @param lift   moved this far toward the camera, as sprites are, so the
     *               picture of what is burning does not hide it
     */
    public void tongue(float x, float y, float z, float width, float height, float seed, float heat, float lift) {
        if (count >= MAX) {
            return;
        }
        count++;
        float bx = x + TX * lift, by = y + TY * lift, bz = z + TZ * lift;
        float hw = width * 0.5f;
        float rx = RX * hw, rz = RZ * hw;
        float ux = UX * height, uy = UY * height, uz = UZ * height;
        // Root slightly below the ground point, so the base is not cut flat.
        float dx = -UX * height * 0.06f, dy = -UY * height * 0.06f, dz = -UZ * height * 0.06f;
        pos.put(bx - rx + dx).put(by + dy).put(bz - rz + dz);
        pos.put(bx + rx + dx).put(by + dy).put(bz + rz + dz);
        // The tip bends downwind, the way the smoke above it goes.
        float bend = height * wind * 0.45f;
        ux += bend * dirX;
        uz += bend * dirZ;
        pos.put(bx + rx + ux + dx).put(by + uy + dy).put(bz + rz + uz + dz);
        pos.put(bx - rx + ux + dx).put(by + uy + dy).put(bz - rz + uz + dz);
        // With them goes, in whole numbers, how tall it is and how far it was
        // moved toward the eye: seen in the water it must stand where it burns.
        float s = (float) Math.floor(height * 16f) + Math.min(0.999f, seed - (float) Math.floor(seed));
        float h = (float) Math.floor(Math.max(0f, lift) * 16f) + Math.max(0f, Math.min(0.999f, heat));
        tex.put(0f).put(0f).put(s).put(h);
        tex.put(1f).put(0f).put(s).put(h);
        tex.put(1f).put(1f).put(s).put(h);
        tex.put(0f).put(1f).put(s).put(h);
    }

    public void end(float time) {
        this.time = time % 1000f;
        material.setFloat("Time", time % 1000f);
        if (count == 0 && drawnEmpty) {
            pos.flip();
            tex.flip();
            return;
        }
        drawnEmpty = count == 0;
        if (count == 0) {
            // One degenerate quad keeps the buffers valid.
            for (int k = 0; k < 4; k++) {
                pos.put(0f).put(-1000f).put(0f);
                tex.put(0f).put(0f).put(0f).put(0f);
            }
        }
        pos.flip();
        tex.flip();
        Mesh m = geom.getMesh();
        m.getBuffer(VertexBuffer.Type.Position).updateData(pos);
        m.getBuffer(VertexBuffer.Type.TexCoord).updateData(tex);
        // Draw only the quads written this frame.
        // The index buffer must go up again when its length changes: the
        // card keeps the length it was last sent, and would go on drawing
        // only the first tongue.
        VertexBuffer index = m.getBuffer(VertexBuffer.Type.Index);
        index.getData().limit(Math.max(1, count) * 6);
        index.setUpdateNeeded();
        m.updateCounts();
        m.updateBound();
    }

    /** How much brighter than by day fire is drawn; see Daylight. */
    public void setBlaze(float blaze) {
        material.setFloat("Blaze", blaze);
    }
}
