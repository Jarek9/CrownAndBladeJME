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

    private static final int MAX = 400;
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
        // last is what the eye expects of flame.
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

    public void begin() {
        count = 0;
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
        pos.put(bx + rx + ux + dx).put(by + uy + dy).put(bz + rz + uz + dz);
        pos.put(bx - rx + ux + dx).put(by + uy + dy).put(bz - rz + uz + dz);
        tex.put(0f).put(0f).put(seed).put(heat);
        tex.put(1f).put(0f).put(seed).put(heat);
        tex.put(1f).put(1f).put(seed).put(heat);
        tex.put(0f).put(1f).put(seed).put(heat);
    }

    public void end(float time) {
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
}
