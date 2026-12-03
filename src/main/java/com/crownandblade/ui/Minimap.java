package com.crownandblade.ui;

import com.crownandblade.render.SpriteBatch;
import com.crownandblade.render.SpriteFactory;
import com.crownandblade.world.BattleMap;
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
                rgba[p] = channel(t.r * shade);
                rgba[p + 1] = channel(t.g * shade);
                rgba[p + 2] = channel(t.b * shade);
                rgba[p + 3] = (byte) 255;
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
