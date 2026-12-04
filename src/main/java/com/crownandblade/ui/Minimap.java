package com.crownandblade.ui;

import com.crownandblade.render.SpriteBatch;
import com.crownandblade.render.SpriteFactory;
import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Tracks;
import com.crownandblade.world.WorldMap;
import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.material.RenderState.BlendMode;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.jme3.renderer.Camera;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.Node;
import com.jme3.scene.VertexBuffer;
import com.jme3.scene.shape.Quad;
import com.jme3.texture.Image;
import com.jme3.texture.Texture;
import com.jme3.texture.Texture2D;
import com.jme3.texture.image.ColorSpace;
import com.jme3.util.BufferUtils;
import java.nio.FloatBuffer;

/**
 * Minimap of the playable region with an outline of what the camera sees.
 *
 * The map itself is drawn axis aligned, in the same orientation as the tile on
 * the world map - the player already learned that layout when choosing the
 * region, and rotating it here would make them learn a second one.
 *
 * The view outline is therefore not a rectangle. The camera looks along a
 * diagonal, so its footprint on the ground is a square standing on a corner,
 * and it is drawn from the four actual ground positions of the screen corners
 * rather than from an assumed shape. Faking it with an axis-aligned rectangle
 * would point the player at the wrong part of the map every time.
 */
public final class Minimap {

    /**
     * Texture resolution; a divisor of the map size keeps sampling exact.
     */
    private static final int RES = 128;

    private static final Vector3f LIGHT = new Vector3f(-0.5f, 0.75f, -0.42f).normalizeLocal();

    private final Node node = new Node("minimap");
    private final float x, y, size;

    private final Mesh outlineMesh = new Mesh();
    private final FloatBuffer outlineBuffer = BufferUtils.createFloatBuffer(12);

    private final AssetManager assets;
    private Geometry markers;

    public Minimap(AssetManager assets, BattleMap map, float x, float y, float size) {
        this.assets = assets;
        this.x = x;
        this.y = y;
        this.size = size;

        Geometry frame = new Geometry("minimap-frame", new Quad(size + 6f, size + 6f));
        Material frameMat = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
        frameMat.setColor("Color", new ColorRGBA(0.06f, 0.05f, 0.04f, 0.85f));
        frameMat.getAdditionalRenderState().setBlendMode(BlendMode.Alpha);
        frame.setMaterial(frameMat);
        frame.setLocalTranslation(x - 3f, y - 3f, 0f);
        node.attachChild(frame);

        Geometry surface = new Geometry("minimap-surface", new Quad(size, size));
        Material mat = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
        mat.setTexture("ColorMap", texture(map));
        surfaceMat = mat;
        surface.setMaterial(mat);
        surface.setLocalTranslation(x, y, 1f);
        node.attachChild(surface);

        outlineMesh.setMode(Mesh.Mode.LineLoop);
        outlineMesh.setBuffer(VertexBuffer.Type.Position, 3, outlineBuffer);
        outlineMesh.setDynamic();

        Geometry outline = new Geometry("minimap-view", outlineMesh);
        Material outlineMat = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
        outlineMat.setColor("Color", new ColorRGBA(1f, 0.95f, 0.65f, 1f));
        outlineMat.getAdditionalRenderState().setBlendMode(BlendMode.Alpha);
        outline.setMaterial(outlineMat);
        outline.setLocalTranslation(0f, 0f, 2f);
        node.attachChild(outline);
    }

    public Node node() {
        return node;
    }

    /**
     * Redraws the footprint outline from the camera's current position.
     */
    public void updateView(Camera cam) {
        float w = cam.getWidth();
        float h = cam.getHeight();

        outlineBuffer.rewind();
        putCorner(ground(cam, 0f, 0f));
        putCorner(ground(cam, w, 0f));
        putCorner(ground(cam, w, h));
        putCorner(ground(cam, 0f, h));
        outlineBuffer.rewind();

        outlineMesh.getBuffer(VertexBuffer.Type.Position).updateData(outlineBuffer);
        outlineMesh.updateBound();
    }

    /**
     * Where a screen point lands on the ground plane.
     */
    private static Vector3f ground(Camera cam, float sx, float sy) {
        Vector3f point = cam.getWorldCoordinates(new Vector2f(sx, sy), 0f);
        Vector3f dir = cam.getDirection();
        if (Math.abs(dir.y) < 1e-5f) {
            return point;
        }
        return point.add(dir.mult(-point.y / dir.y));
    }

    private void putCorner(Vector3f world) {
        float span = BattleMap.span();
        float u = clamp01(world.x / span);
        float v = clamp01(world.z / span);
        outlineBuffer.put(x + u * size);
        // Screen Y grows upward while map Z grows downward, hence 1 - v.
        outlineBuffer.put(y + (1f - v) * size);
        outlineBuffer.put(0f);
    }

    /**
     * True when a screen point falls inside the minimap surface.
     */
    public boolean contains(float sx, float sy) {
        return sx >= x && sx <= x + size && sy >= y && sy <= y + size;
    }

    /**
     * The world position a screen point over the minimap refers to.
     */
    public Vector3f worldAt(float sx, float sy) {
        float span = BattleMap.span();
        float u = clamp01((sx - x) / size);
        float v = clamp01(1f - (sy - y) / size);
        return new Vector3f(u * span, 0f, v * span);
    }

    private static float clamp01(float v) {
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }

    private Material surfaceMat;

    /** Draws the ground again - after a bridge and its road changed it. */
    public void redraw(BattleMap map) {
        surfaceMat.setTexture("ColorMap", texture(map));
    }

    /** Colour of a road on the minimap: packed earth. */
    private static final float ROAD_R = 150f, ROAD_G = 118f, ROAD_B = 78f;

    private static Texture2D texture(BattleMap map) {
        int step = (BattleMap.VERTS - 1) / RES;
        byte[] rgba = new byte[RES * RES * 4];

        for (int j = 0; j < RES; j++) {
            for (int i = 0; i < RES; i++) {
                int mx = i * step;
                int mz = j * step;

                WorldMap.Terrain t = map.terrain(mx, mz);
                float shade = map.isWater(mx, mz) ? 0.95f : shadeAt(map, mx, mz, step);

                // Flip vertically so map row 0 shows at the top, as on the world map.
                int p = ((RES - 1 - j) * RES + i) * 4;
                float r = t.r, g = t.g, b = t.b;
                float road = 0f;
                for (int k = 0; k < 4; k++) {
                    road = Math.max(road, map.tracks().roadAt(mx + 1f + (k & 1) * 2f, mz + 1f + (k >> 1) * 2f));
                }
                float heath = map.moorAt(mx, mz);
                if (heath > 0.15f && !map.isWater(mx, mz)) {
                    float k = Math.min(1f, heath) * 0.55f;
                    r += (128f - r) * k;
                    g += (92f - g) * k;
                    b += (108f - b) * k;
                }
                float bog = map.marshAt(mx, mz);
                if (bog > 0.1f && !map.isWater(mx, mz)) {
                    float k = Math.min(1f, bog) * 0.7f;
                    r += (96f - r) * k;
                    g += (102f - g) * k;
                    b += (58f - b) * k;
                }
                if (road >= Tracks.ROAD_CROWN && !map.isWater(mx, mz)) {
                    r += (ROAD_R - r) * 0.75f;
                    g += (ROAD_G - g) * 0.75f;
                    b += (ROAD_B - b) * 0.75f;
                }
                rgba[p] = channel(r * shade);
                rgba[p + 1] = channel(g * shade);
                rgba[p + 2] = channel(b * shade);
                rgba[p + 3] = (byte) 255;
            }
        }
        // Bridges: a dark timber stroke across the river.
        if (map.bridges() != null) {
            for (float[] br : map.bridges()) {
                float half = br[4];
                for (float t = -half; t <= half; t += step * 0.5f) {
                    int i = Math.round((br[0] + br[2] * t) / step), j = Math.round((br[1] + br[3] * t) / step);
                    if (i < 0 || j < 0 || i >= RES || j >= RES) {
                        continue;
                    }
                    int p = ((RES - 1 - j) * RES + i) * 4;
                    rgba[p] = (byte) 92;
                    rgba[p + 1] = (byte) 64;
                    rgba[p + 2] = (byte) 38;
                }
            }
        }
        // Causeways: the same timber colour along the log road over the fen.
        for (float[] line : map.causeways()) {
            for (int k = 2; k + 1 < line.length; k += 2) {
                float x0 = line[k - 2], z0 = line[k - 1], x1 = line[k], z1 = line[k + 1];
                float len = (float) Math.hypot(x1 - x0, z1 - z0);
                for (float t = 0f; t <= len; t += step * 0.5f) {
                    float f = len <= 0f ? 0f : t / len;
                    int i = Math.round((x0 + (x1 - x0) * f) / step), j = Math.round((z0 + (z1 - z0) * f) / step);
                    if (i < 0 || j < 0 || i >= RES || j >= RES) {
                        continue;
                    }
                    int p = ((RES - 1 - j) * RES + i) * 4;
                    rgba[p] = (byte) 92;
                    rgba[p + 1] = (byte) 64;
                    rgba[p + 2] = (byte) 38;
                }
            }
        }

        Image image = new Image(Image.Format.RGBA8, RES, RES,
                BufferUtils.createByteBuffer(rgba), ColorSpace.sRGB);
        Texture2D tex = new Texture2D(image);
        tex.setMagFilter(Texture.MagFilter.Bilinear);
        tex.setMinFilter(Texture.MinFilter.BilinearNoMipMaps);
        return tex;
    }

    private static float shadeAt(BattleMap map, int mx, int mz, int step) {
        int max = BattleMap.VERTS - 1;
        float left = map.elevation(Math.max(0, mx - step), mz);
        float right = map.elevation(Math.min(max, mx + step), mz);
        float up = map.elevation(mx, Math.max(0, mz - step));
        float down = map.elevation(mx, Math.min(max, mz + step));

        Vector3f normal = new Vector3f(left - right, 2f * step, up - down).normalizeLocal();
        return 0.62f + 0.48f * Math.max(0f, normal.dot(LIGHT));
    }

    private static byte channel(float v) {
        int i = (int) v;
        return (byte) (i < 0 ? 0 : Math.min(255, i));
    }

        /**
     * Redraws the dots for everything the player should see at a glance.
     *
     * Built here rather than through SpriteBatch because that projects onto
     * the isometric axes, and the minimap is flat screen space - a sprite
     * placed through it would land somewhere off the panel entirely.
     *
     * Order in the buffer is draw order: the GUI bucket does no depth test, so
     * later markers cover earlier ones. That is why the captain goes last.
     *
     * @param dots x, z, red, green, blue, radius in pixels
     */
    public void updateMarkers(java.util.List<float[]> dots) {
        if (markers != null) {
            markers.removeFromParent();
            markers = null;
        }
        if (dots.isEmpty()) {
            return;
        }

        float span = BattleMap.span();
        float[] pos = new float[dots.size() * 12];
        float[] col = new float[dots.size() * 16];
        int[] idx = new int[dots.size() * 6];

        int v = 0;
        int k = 0;
        for (float[] d : dots) {
            float cx = x + clamp01(d[0] / span) * size;
            float cy = y + (1f - clamp01(d[1] / span)) * size;
            float r = d[5];

            int base = v;
            addVertex(pos, col, v++, cx - r, cy - r, d);
            addVertex(pos, col, v++, cx + r, cy - r, d);
            addVertex(pos, col, v++, cx + r, cy + r, d);
            addVertex(pos, col, v++, cx - r, cy + r, d);

            idx[k++] = base;
            idx[k++] = base + 1;
            idx[k++] = base + 2;
            idx[k++] = base;
            idx[k++] = base + 2;
            idx[k++] = base + 3;
        }

        Mesh mesh = new Mesh();
        mesh.setBuffer(VertexBuffer.Type.Position, 3, BufferUtils.createFloatBuffer(pos));
        mesh.setBuffer(VertexBuffer.Type.Color, 4, BufferUtils.createFloatBuffer(col));
        mesh.setBuffer(VertexBuffer.Type.Index, 3, BufferUtils.createIntBuffer(idx));
        mesh.updateBound();

        Material mat = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
        mat.setBoolean("VertexColor", true);
        mat.getAdditionalRenderState().setBlendMode(BlendMode.Alpha);

        markers = new Geometry("minimap-markers", mesh);
        markers.setMaterial(mat);
        markers.setLocalTranslation(0f, 0f, 3f);
        node.attachChild(markers);
    }

    // ------------------------------------------------------------- captains

    private Geometry captains;
    private Material captainMat;

    /**
     * Captains as little standing figures in their faction's colour - a head
     * and a cloaked body - rather than squares, so a lord reads as a person
     * among the dots of villages and soldiers. A dark outline keeps him
     * visible on any ground; the player's own wear a pale one.
     *
     * @param figures x, z, red, green, blue, height in pixels, 1 for the player's own
     */
    public void updateCaptains(java.util.List<float[]> figures) {
        if (captains != null) {
            captains.removeFromParent();
            captains = null;
        }
        if (figures.isEmpty()) {
            return;
        }
        float span = BattleMap.span();
        // Per figure: outline and fill, each a head (8 triangles) and a body
        // (2 triangles) - 20 triangles, 60 vertices.
        float[] pos = new float[figures.size() * 60 * 3];
        float[] col = new float[figures.size() * 60 * 4];
        int[] v = {0};
        for (float[] f : figures) {
            float cx = x + clamp01(f[0] / span) * size;
            float cy = y + (1f - clamp01(f[1] / span)) * size;
            float h = f[5];
            boolean own = f[6] > 0.5f;
            float or = own ? 1f : 0.06f, og = own ? 0.95f : 0.05f, ob = own ? 0.75f : 0.04f;
            figure(pos, col, v, cx, cy, h, 1.6f, or, og, ob);
            figure(pos, col, v, cx, cy, h, 0f, f[2], f[3], f[4]);
        }
        Mesh mesh = new Mesh();
        mesh.setBuffer(VertexBuffer.Type.Position, 3, BufferUtils.createFloatBuffer(pos));
        mesh.setBuffer(VertexBuffer.Type.Color, 4, BufferUtils.createFloatBuffer(col));
        mesh.updateBound();
        if (captainMat == null) {
            captainMat = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
            captainMat.setBoolean("VertexColor", true);
            captainMat.getAdditionalRenderState().setBlendMode(BlendMode.Alpha);
        }
        captains = new Geometry("minimap-captains", mesh);
        captains.setMaterial(captainMat);
        captains.setLocalTranslation(0f, 0f, 3.5f);
        node.attachChild(captains);
    }

    /**
     * One figure standing on (cx, cy): a cloak widening to the hem, and a
     * round head over it. {@code grow} pads it out for the outline pass.
     */
    private static void figure(float[] pos, float[] col, int[] v, float cx, float cy, float h,
                               float grow, float r, float g, float b) {
        float base = cy - h * 0.5f - grow;
        float shoulders = cy + h * 0.12f + grow * 0.5f;
        float hem = h * 0.30f + grow, top = h * 0.17f + grow;
        tri(pos, col, v, cx - hem, base, cx + hem, base, cx + top, shoulders, r, g, b);
        tri(pos, col, v, cx - hem, base, cx + top, shoulders, cx - top, shoulders, r, g, b);
        float hx = cx, hy = cy + h * 0.30f, hr = h * 0.19f + grow;
        for (int k = 0; k < 8; k++) {
            double a0 = Math.PI * 2 * k / 8, a1 = Math.PI * 2 * (k + 1) / 8;
            tri(pos, col, v, hx, hy, hx + (float) Math.cos(a0) * hr, hy + (float) Math.sin(a0) * hr,
                    hx + (float) Math.cos(a1) * hr, hy + (float) Math.sin(a1) * hr, r, g, b);
        }
    }

    private static void tri(float[] pos, float[] col, int[] v, float x0, float y0, float x1, float y1,
                            float x2, float y2, float r, float g, float b) {
        float[] xs = {x0, x1, x2}, ys = {y0, y1, y2};
        for (int k = 0; k < 3; k++) {
            int i = v[0]++;
            pos[i * 3] = xs[k];
            pos[i * 3 + 1] = ys[k];
            pos[i * 3 + 2] = 0f;
            col[i * 4] = r;
            col[i * 4 + 1] = g;
            col[i * 4 + 2] = b;
            col[i * 4 + 3] = 1f;
        }
    }

    // ---------------------------------------------------------------- pings

    /** Seconds a ping pulses for. */
    private static final float PING_SECONDS = 3f;
    private static final int RING = 20;

    // ---------------------------------------------------------- order line

    private Geometry orderLine;
    private final FloatBuffer orderBuffer = BufferUtils.createFloatBuffer(12);

    /**
     * The thin red line of Powermonger's map: from the selected captain to
     * the point under the cursor, showing where an order would send him.
     */
    public void showOrderLine(float fromX, float fromZ, float toX, float toZ) {
        if (orderLine == null) {
            Mesh mesh = new Mesh();
            mesh.setBuffer(VertexBuffer.Type.Position, 3, orderBuffer);
            mesh.setBuffer(VertexBuffer.Type.Index, 3, BufferUtils.createIntBuffer(new int[]{0, 1, 2, 0, 2, 3}));
            mesh.setDynamic();
            Material mat = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
            mat.setColor("Color", new ColorRGBA(0.95f, 0.12f, 0.08f, 0.95f));
            mat.getAdditionalRenderState().setBlendMode(BlendMode.Alpha);
            mat.getAdditionalRenderState().setFaceCullMode(com.jme3.material.RenderState.FaceCullMode.Off);
            orderLine = new Geometry("minimap-order", mesh);
            orderLine.setMaterial(mat);
            orderLine.setLocalTranslation(0f, 0f, 5f);
        }
        float span = BattleMap.span();
        float ax = x + clamp01(fromX / span) * size, ay = y + (1f - clamp01(fromZ / span)) * size;
        float bx = x + clamp01(toX / span) * size, by = y + (1f - clamp01(toZ / span)) * size;
        float dx = bx - ax, dy = by - ay;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        // A quad one pixel and a bit wide: line widths are not portable.
        float nx = len < 1e-3f ? 0f : -dy / len * 0.7f, ny = len < 1e-3f ? 0.7f : dx / len * 0.7f;
        orderBuffer.clear();
        orderBuffer.put(ax + nx).put(ay + ny).put(0f);
        orderBuffer.put(bx + nx).put(by + ny).put(0f);
        orderBuffer.put(bx - nx).put(by - ny).put(0f);
        orderBuffer.put(ax - nx).put(ay - ny).put(0f);
        orderBuffer.flip();
        orderLine.getMesh().getBuffer(VertexBuffer.Type.Position).updateData(orderBuffer);
        orderLine.getMesh().updateBound();
        orderLine.updateModelBound();
        if (orderLine.getParent() == null) {
            node.attachChild(orderLine);
        }
    }

    public void hideOrderLine() {
        if (orderLine != null && orderLine.getParent() != null) {
            orderLine.removeFromParent();
        }
    }

    private final java.util.List<float[]> pings = new java.util.ArrayList<>();
    private Geometry pingGeom;
    private Material pingMat;

    /**
     * Marks where news has just happened: rings spread out from the spot
     * and fade, so an event off the edge of the view is seen to happen.
     */
    public void ping(float worldX, float worldZ, ColorRGBA colour) {
        pings.add(new float[]{worldX, worldZ, 0f, colour.r, colour.g, colour.b});
        while (pings.size() > 8) {
            pings.remove(0);
        }
    }

    /** Advances and redraws the pings; cheap enough to run every frame. */
    public void updatePings(float tpf) {
        if (pingGeom != null) {
            pingGeom.removeFromParent();
            pingGeom = null;
        }
        for (int i = pings.size() - 1; i >= 0; i--) {
            pings.get(i)[2] += tpf;
            if (pings.get(i)[2] > PING_SECONDS) {
                pings.remove(i);
            }
        }
        if (pings.isEmpty()) {
            return;
        }
        float span = BattleMap.span();
        // Two rings per ping, half a pulse apart.
        int rings = pings.size() * 2;
        float[] pos = new float[rings * RING * 2 * 3];
        float[] col = new float[rings * RING * 2 * 4];
        int v = 0;
        for (float[] p : pings) {
            float cx = x + clamp01(p[0] / span) * size;
            float cy = y + (1f - clamp01(p[1] / span)) * size;
            for (int k = 0; k < 2; k++) {
                float t = ((p[2] + k * 0.5f) % 1f);
                float radius = 2f + t * size * 0.09f;
                float alpha = (1f - t) * Math.min(1f, (PING_SECONDS - p[2]) / 0.8f);
                for (int s = 0; s < RING; s++) {
                    for (int e = 0; e < 2; e++) {
                        double a = Math.PI * 2 * (s + e) / RING;
                        pos[v * 3] = cx + (float) Math.cos(a) * radius;
                        pos[v * 3 + 1] = cy + (float) Math.sin(a) * radius;
                        pos[v * 3 + 2] = 0f;
                        col[v * 4] = p[3];
                        col[v * 4 + 1] = p[4];
                        col[v * 4 + 2] = p[5];
                        col[v * 4 + 3] = alpha;
                        v++;
                    }
                }
            }
        }
        Mesh mesh = new Mesh();
        mesh.setMode(Mesh.Mode.Lines);
        mesh.setBuffer(VertexBuffer.Type.Position, 3, BufferUtils.createFloatBuffer(pos));
        mesh.setBuffer(VertexBuffer.Type.Color, 4, BufferUtils.createFloatBuffer(col));
        mesh.updateBound();
        if (pingMat == null) {
            // One material for every frame's rings, not a new one per frame.
            pingMat = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
            pingMat.setBoolean("VertexColor", true);
            pingMat.getAdditionalRenderState().setBlendMode(BlendMode.Alpha);
        }
        pingGeom = new Geometry("minimap-pings", mesh);
        pingGeom.setMaterial(pingMat);
        pingGeom.setLocalTranslation(0f, 0f, 4f);
        node.attachChild(pingGeom);
    }

    private static void addVertex(float[] pos, float[] col, int i,
                                  float px, float py, float[] dot) {
        pos[i * 3] = px;
        pos[i * 3 + 1] = py;
        pos[i * 3 + 2] = 0f;
        col[i * 4] = dot[2];
        col[i * 4 + 1] = dot[3];
        col[i * 4 + 2] = dot[4];
        col[i * 4 + 3] = 1f;
    }
}
