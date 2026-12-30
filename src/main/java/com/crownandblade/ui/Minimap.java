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

    private static final Vector3f LIGHT = new Vector3f(-0.5f, 0.75f, -0.42f).normalizeLocal();

    private final Node node = new Node("minimap");
    private final float x, y, size;

    private final Mesh outlineMesh = new Mesh();
    private final FloatBuffer outlineBuffer = BufferUtils.createFloatBuffer(4 * 4 * 3);
    private final float[] corners = new float[8];

    private final AssetManager assets;
    private Geometry markers;

    public Minimap(AssetManager assets, BattleMap map, float x, float y, float size) {
        this.assets = assets;
        // On whole pixels, or the chart would be smeared over two.
        this.x = Math.round(x);
        this.y = Math.round(y);
        this.size = Math.round(size);
        x = this.x;
        y = this.y;
        size = this.size;

        float rim = UiStyle.px(RIM);
        int whole = Math.round(size + rim * 2f);
        Geometry frame = new Geometry("minimap-frame", new Quad(whole, whole));
        Material frameMat = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
        frameMat.setTexture("ColorMap", TitleBackdrop.texture(frame(whole, (int) rim)));
        frameMat.getAdditionalRenderState().setBlendMode(BlendMode.Alpha);
        frame.setMaterial(frameMat);
        frame.setLocalTranslation(x - rim, y - rim, 0f);
        node.attachChild(frame);

        Geometry surface = new Geometry("minimap-surface", new Quad(size, size));
        Material mat = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
        mat.setTexture("ColorMap", TitleBackdrop.texture(chart(map, Math.round(size))));
        surfaceMat = mat;
        surface.setMaterial(mat);
        surface.setLocalTranslation(x, y, 1f);
        node.attachChild(surface);

        outlineMesh.setBuffer(VertexBuffer.Type.Position, 3, outlineBuffer);
        outlineMesh.setBuffer(VertexBuffer.Type.Index, 3, BufferUtils.createIntBuffer(sides(4)));
        outlineMesh.setDynamic();

        Geometry outline = new Geometry("minimap-view", outlineMesh);
        Material outlineMat = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
        outlineMat.setColor("Color", new ColorRGBA(1f, 0.95f, 0.65f, 1f));
        outlineMat.getAdditionalRenderState().setBlendMode(BlendMode.Alpha);
        outlineMat.getAdditionalRenderState().setFaceCullMode(com.jme3.material.RenderState.FaceCullMode.Off);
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

        putCorner(0, ground(cam, 0f, 0f));
        putCorner(1, ground(cam, w, 0f));
        putCorner(2, ground(cam, w, h));
        putCorner(3, ground(cam, 0f, h));
        outlineBuffer.rewind();
        float half = 0.75f * UiStyle.unit();
        for (int k = 0; k < 4; k++) {
            side(outlineBuffer, corners[k * 2], corners[k * 2 + 1], corners[(k + 1) % 4 * 2], corners[(k + 1) % 4 * 2 + 1], half);
        }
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

    private void putCorner(int k, Vector3f world) {
        float span = BattleMap.span();
        float u = clamp01(world.x / span);
        float v = clamp01(world.z / span);
        corners[k * 2] = x + u * size;
        // Screen Y grows upward while map Z grows downward, hence 1 - v.
        corners[k * 2 + 1] = y + (1f - v) * size;
    }

    /** A line as a thin quad, its ends drawn out by half its breadth: line widths are not portable, and one pixel is lost on a 4K screen. */
    private static void side(FloatBuffer to, float ax, float ay, float bx, float by, float half) {
        float dx = bx - ax, dy = by - ay, len = (float) Math.sqrt(dx * dx + dy * dy);
        dx = len < 1e-3f ? half : dx / len * half;
        dy = len < 1e-3f ? 0f : dy / len * half;
        to.put(ax - dx - dy).put(ay - dy + dx).put(0f);
        to.put(ax - dx + dy).put(ay - dy - dx).put(0f);
        to.put(bx + dx + dy).put(by + dy - dx).put(0f);
        to.put(bx + dx - dy).put(by + dy + dx).put(0f);
    }

    private static int[] sides(int n) {
        int[] idx = new int[n * 6];
        for (int k = 0; k < n; k++) {
            int[] of = {0, 1, 2, 0, 2, 3};
            for (int j = 0; j < 6; j++) {
                idx[k * 6 + j] = k * 4 + of[j];
            }
        }
        return idx;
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
        surfaceMat.setTexture("ColorMap", TitleBackdrop.texture(chart(map, Math.round(size))));
    }

    /** Colour of a road on the minimap: packed earth. */
    private static final float ROAD_R = 150f, ROAD_G = 118f, ROAD_B = 78f;

    /** Breadth of the frame, in pixels of a full HD screen. */
    private static final float RIM = 7f;

    /**
     * The ground seen from above, a pixel of the picture to a pixel of the
     * screen: lit from the upper left, the sea paler toward the shore and a
     * bright line along it, woods in crowns of trees, roads and rivers no
     * broader than they are.
     */
    static java.awt.image.BufferedImage chart(BattleMap map, int n) {
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(n, n, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        float span = BattleMap.span(), step = span / n;
        // On a small screen a pixel is more than a pace across: several looks at each.
        int looks = step > 1.3f ? 2 : 1;
        java.util.stream.IntStream.range(0, n).parallel().forEach(j -> {
            float[] c = new float[3], sum = new float[3];
            int[] row = new int[n];
            for (int i = 0; i < n; i++) {
                sum[0] = sum[1] = sum[2] = 0f;
                for (int k = 0; k < looks * looks; k++) {
                    ground(map, (i + (k % looks + 0.5f) / looks) * step, (j + (k / looks + 0.5f) / looks) * step, step, c);
                    for (int q = 0; q < 3; q++) {
                        sum[q] += c[q];
                    }
                }
                float per = 1f / (looks * looks);
                row[i] = 0xFF000000 | channel(sum[0] * per) << 16 | channel(sum[1] * per) << 8 | channel(sum[2] * per);
            }
            synchronized (img) {
                img.setRGB(0, j, n, 1, row, 0, n);
            }
        });
        java.awt.Graphics2D g = img.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(java.awt.RenderingHints.KEY_STROKE_CONTROL, java.awt.RenderingHints.VALUE_STROKE_PURE);
        double k = n / (double) span;
        // Bridges and log roads: dark timber with a pale edge.
        if (map.bridges() != null) {
            for (float[] br : map.bridges()) {
                timber(g, (br[0] - br[2] * br[4]) * k, (br[1] - br[3] * br[4]) * k, (br[0] + br[2] * br[4]) * k, (br[1] + br[3] * br[4]) * k);
            }
        }
        for (float[] line : map.causeways()) {
            for (int p = 2; p + 1 < line.length; p += 2) {
                timber(g, line[p - 2] * k, line[p - 1] * k, line[p] * k, line[p + 1] * k);
            }
        }
        g.dispose();
        return img;
    }

    private static void timber(java.awt.Graphics2D g, double x0, double y0, double x1, double y1) {
        float u = UiStyle.unit();
        g.setStroke(new java.awt.BasicStroke(3.4f * u, java.awt.BasicStroke.CAP_BUTT, java.awt.BasicStroke.JOIN_ROUND));
        g.setColor(new java.awt.Color(48, 32, 18));
        g.draw(new java.awt.geom.Line2D.Double(x0, y0, x1, y1));
        g.setStroke(new java.awt.BasicStroke(1.8f * u, java.awt.BasicStroke.CAP_BUTT, java.awt.BasicStroke.JOIN_ROUND));
        g.setColor(new java.awt.Color(150, 108, 66));
        g.draw(new java.awt.geom.Line2D.Double(x0, y0, x1, y1));
    }

    /** The colour of one spot; {@code step} is how far off the next one is. */
    private static void ground(BattleMap map, float wx, float wz, float step, float[] c) {
        int last = BattleMap.VERTS - 1, mx = Math.max(0, Math.min(last, Math.round(wx))), mz = Math.max(0, Math.min(last, Math.round(wz)));
        WorldMap.Terrain t = map.terrain(mx, mz);
        float r = t.r, g = t.g, b = t.b;
        if (map.isWater(mx, mz)) {
            // How much land lies about, near and further off: the shallows.
            int near = 0, far = 0;
            for (int k = 0; k < 8; k++) {
                float dx = (float) Math.cos(k * Math.PI / 4), dz = (float) Math.sin(k * Math.PI / 4);
                near += dry(map, wx + dx * 1.6f, wz + dz * 1.6f) ? 1 : 0;
                far += dry(map, wx + dx * 6f, wz + dz * 6f) ? 1 : 0;
            }
            float shoal = Math.min(1f, far / 4f) * 0.35f;
            r += (126f - r) * shoal;
            g += (172f - g) * shoal;
            b += (178f - b) * shoal;
            if (near > 0) {
                float foam = 0.30f + 0.05f * near;
                r += (222f - r) * foam;
                g += (230f - g) * foam;
                b += (222f - b) * foam;
            }
            float swell = 0.95f + 0.05f * (float) Math.sin(wx * 0.55f + 2.2f * Math.sin(wz * 0.13f)) * (near > 0 ? 0f : 1f);
            c[0] = r * swell;
            c[1] = g * swell;
            c[2] = b * swell;
            return;
        }
        float heath = map.moorAt(mx, mz);
        if (heath > 0.15f) {
            float k = Math.min(1f, heath) * 0.55f;
            r += (128f - r) * k;
            g += (92f - g) * k;
            b += (108f - b) * k;
        }
        float bog = map.marshAt(mx, mz);
        if (bog > 0.1f) {
            float k = Math.min(1f, bog) * 0.7f;
            // Pools between the tussocks.
            boolean pool = mix(mx >> 1, mz >> 1) > 0.72f;
            r += ((pool ? 74f : 100f) - r) * k;
            g += ((pool ? 96f : 106f) - g) * k;
            b += ((pool ? 92f : 58f) - b) * k;
        }
        float shade = shadeAt(map, wx, wz, Math.max(1f, step));
        float wood = map.coverAt(wx, wz);
        if (wood > 0.12f) {
            // Crowns, each a cell of its own size and tone, lit on the one side and dark on the other.
            float cell = 4.6f, u = wx / cell, v = wz / cell;
            float best = 9f, bx = 0f, bz = 0f, tone = 0f;
            int iu = (int) Math.floor(u), iv = (int) Math.floor(v);
            for (int dz = -1; dz <= 1; dz++) {
                for (int dx = -1; dx <= 1; dx++) {
                    float px = iu + dx + 0.2f + 0.6f * mix(iu + dx, iv + dz), pz = iv + dz + 0.2f + 0.6f * mix(iv + dz + 57, iu + dx);
                    float d = (px - u) * (px - u) + (pz - v) * (pz - v);
                    if (d < best && mix(iu + dx + 91, iv + dz) < 0.25f + wood) {
                        best = d;
                        bx = u - px;
                        bz = v - pz;
                        tone = mix(iu + dx, iv + dz + 33);
                    }
                }
            }
            float round = Math.max(0f, 1f - best / 0.42f), k = Math.min(1f, round * 2.2f) * (0.55f + 0.45f * Math.min(1f, wood * 1.6f));
            float lit = 0.86f - 0.55f * (bx + bz) + 0.16f * tone;
            r += (56f * lit - r) * k;
            g += (90f * lit - g) * k;
            b += (42f * lit - b) * k;
        }
        float road = 0f;
        for (int k = 0; k < 5; k++) {
            float off = 0.45f * step;
            road = Math.max(road, map.tracks().roadAt(wx + (k == 1 ? off : k == 2 ? -off : 0f), wz + (k == 3 ? off : k == 4 ? -off : 0f)));
        }
        if (road >= Tracks.ROAD_CROWN) {
            r += (ROAD_R - r) * 0.80f;
            g += (ROAD_G - g) * 0.80f;
            b += (ROAD_B - b) * 0.80f;
        } else if (road > Tracks.ROAD_CROWN * 0.35f) {
            r += (ROAD_R * 0.80f - r) * 0.35f;
            g += (ROAD_G * 0.80f - g) * 0.35f;
            b += (ROAD_B * 0.80f - b) * 0.35f;
        }
        c[0] = r * shade;
        c[1] = g * shade;
        c[2] = b * shade;
    }

    private static boolean dry(BattleMap map, float x, float z) {
        int last = BattleMap.VERTS - 1, ix = Math.round(x), iz = Math.round(z);
        return ix >= 0 && iz >= 0 && ix <= last && iz <= last && !map.isWater(ix, iz);
    }

    private static float mix(int x, int z) {
        int h = x * 0x9E3779B1 ^ z * 0x85EBCA6B;
        h ^= h >>> 15;
        h *= 0x2C1B3C6D;
        h ^= h >>> 12;
        return (h & 0xFFFF) / 65535f;
    }

    /** Light on the slope: the lie of the country, and over it the small folds. */
    private static float shadeAt(BattleMap map, float x, float z, float step) {
        float broad = lit(map, x, z, 4f), fine = lit(map, x, z, step);
        return 0.58f + 0.36f * broad + 0.18f * fine;
    }

    private static float lit(BattleMap map, float x, float z, float step) {
        float max = BattleMap.VERTS - 1;
        float left = map.elevationAt(Math.max(0f, x - step), z), right = map.elevationAt(Math.min(max, x + step), z);
        float up = map.elevationAt(x, Math.max(0f, z - step)), down = map.elevationAt(x, Math.min(max, z + step));
        float nx = left - right, ny = 2f * step, nz = up - down, len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        return Math.max(0f, (nx * LIGHT.x + ny * LIGHT.y + nz * LIGHT.z) / len);
    }

    private static int channel(float v) {
        return Math.max(0, Math.min(255, Math.round(v)));
    }

    /** An oak frame with a gilt lip toward the map and a stud at each corner. */
    static java.awt.image.BufferedImage frame(int n, int rim) {
        return Relief.fine(n, n, g -> {
            for (int k = 0; k < 4; k++) {
                // Four mitred boards: the upper and the left one in the light.
                java.awt.geom.GeneralPath p = new java.awt.geom.GeneralPath();
                p.moveTo(0, 0);
                p.lineTo(n, 0);
                p.lineTo(n - rim, rim);
                p.lineTo(rim, rim);
                p.closePath();
                java.awt.geom.AffineTransform turn = java.awt.geom.AffineTransform.getRotateInstance(k * Math.PI / 2, n / 2.0, n / 2.0);
                java.awt.Shape s = turn.createTransformedShape(p);
                int[] tone = {118, 74, 58, 100};
                int t = tone[k];
                g.setColor(new java.awt.Color(t, Math.round(t * 0.70f), Math.round(t * 0.44f)));
                g.fill(s);
                g.setStroke(new java.awt.BasicStroke(Math.max(0.6f, rim / 14f)));
                for (int q = 1; q < 4; q++) {
                    double at = rim * q / 4.0;
                    g.setColor(new java.awt.Color(30, 18, 10, 70 + 20 * (q & 1)));
                    g.draw(turn.createTransformedShape(new java.awt.geom.Line2D.Double(at, at, n - at, at)));
                }
            }
            float line = Math.max(1f, rim / 6f);
            g.setStroke(new java.awt.BasicStroke(line));
            g.setColor(new java.awt.Color(16, 10, 6));
            g.draw(new java.awt.geom.Rectangle2D.Float(line / 2, line / 2, n - line, n - line));
            g.setPaint(new java.awt.GradientPaint(0, 0, new java.awt.Color(236, 196, 112), n, n, new java.awt.Color(150, 108, 50)));
            float in = rim - line * 1.5f;
            g.draw(new java.awt.geom.Rectangle2D.Float(in, in, n - in * 2, n - in * 2));
            g.setColor(new java.awt.Color(14, 9, 5));
            in = rim - line / 2;
            g.draw(new java.awt.geom.Rectangle2D.Float(in, in, n - in * 2, n - in * 2));
            float stud = rim * 0.62f;
            for (int k = 0; k < 4; k++) {
                float cx = (k & 1) == 0 ? rim * 0.45f : n - rim * 0.45f, cy = k < 2 ? rim * 0.45f : n - rim * 0.45f;
                g.setPaint(new java.awt.RadialGradientPaint(cx - stud * 0.15f, cy - stud * 0.18f, stud * 0.62f, new float[]{0f, 0.4f, 1f},
                        new java.awt.Color[]{new java.awt.Color(250, 236, 196), new java.awt.Color(196, 152, 78), new java.awt.Color(70, 46, 20)}));
                g.fill(new java.awt.geom.Ellipse2D.Float(cx - stud / 2, cy - stud / 2, stud, stud));
            }
        });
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
            float r = d[5] * UiStyle.unit();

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
            float h = f[5] * UiStyle.unit();
            boolean own = f[6] > 0.5f;
            float or = own ? 1f : 0.06f, og = own ? 0.95f : 0.05f, ob = own ? 0.75f : 0.04f;
            figure(pos, col, v, cx, cy, h, 1.6f * UiStyle.unit(), or, og, ob);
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
    private static final int RING = 28;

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
        float line = 0.75f * UiStyle.unit(), nx = len < 1e-3f ? 0f : -dy / len * line, ny = len < 1e-3f ? line : dx / len * line;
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
        FloatBuffer pos = BufferUtils.createFloatBuffer(rings * RING * 4 * 3);
        float[] col = new float[rings * RING * 4 * 4];
        int v = 0;
        for (float[] p : pings) {
            float cx = x + clamp01(p[0] / span) * size;
            float cy = y + (1f - clamp01(p[1] / span)) * size;
            for (int k = 0; k < 2; k++) {
                float t = ((p[2] + k * 0.5f) % 1f);
                float radius = 2f * UiStyle.unit() + t * size * 0.09f;
                float alpha = (1f - t) * Math.min(1f, (PING_SECONDS - p[2]) / 0.8f);
                for (int s = 0; s < RING; s++) {
                    double a0 = Math.PI * 2 * s / RING, a1 = Math.PI * 2 * (s + 1) / RING;
                    side(pos, cx + (float) Math.cos(a0) * radius, cy + (float) Math.sin(a0) * radius,
                            cx + (float) Math.cos(a1) * radius, cy + (float) Math.sin(a1) * radius, 0.7f * UiStyle.unit());
                    for (int e = 0; e < 4; e++) {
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
        pos.flip();
        mesh.setBuffer(VertexBuffer.Type.Position, 3, pos);
        mesh.setBuffer(VertexBuffer.Type.Index, 3, BufferUtils.createIntBuffer(sides(rings * RING)));
        mesh.setBuffer(VertexBuffer.Type.Color, 4, BufferUtils.createFloatBuffer(col));
        mesh.updateBound();
        if (pingMat == null) {
            // One material for every frame's rings, not a new one per frame.
            pingMat = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
            pingMat.setBoolean("VertexColor", true);
            pingMat.getAdditionalRenderState().setBlendMode(BlendMode.Alpha);
            pingMat.getAdditionalRenderState().setFaceCullMode(com.jme3.material.RenderState.FaceCullMode.Off);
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
