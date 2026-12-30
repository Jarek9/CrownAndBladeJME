package com.crownandblade.render;

import com.crownandblade.world.Weather;
import com.jme3.asset.AssetManager;
import com.jme3.bounding.BoundingBox;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.scene.VertexBuffer;
import com.jme3.util.BufferUtils;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;
import java.util.Random;

/**
 * Whatever is falling, drawn by the graphics card.
 *
 * It replaces a batch of a few hundred sprites rebuilt on the CPU every
 * frame, which was too sparse to read as a downpour and too costly to make
 * denser. Here the mesh is built once - thousands of quads, each just a few
 * random numbers - and the shader moves them (see Precip.vert). The weather
 * sets only how many fall, how fast and how bright: a drizzle is a few
 * streaks, a storm a grey veil of them, a blizzard a swirl of flakes.
 */
public final class Precipitation {

    /** Quads in each mesh; a downpour draws them all. */
    private static final int RAIN_DROPS = 15000;
    private static final int SNOW_FLAKES = 12000;

    private final Node node = new Node("precipitation");
    private final Geometry rain;
    private final Geometry snow;
    private final Material rainMat;
    private final Material snowMat;

    public Precipitation(AssetManager assets) {
        rainMat = new Material(assets, "MatDefs/Precip.j3md");
        rainMat.setColor("Color", new ColorRGBA(0.80f, 0.85f, 0.92f, 1f));
        rainMat.setFloat("Fall", 62f);
        rain = geometry("rain", RAIN_DROPS, 11L, rainMat);

        snowMat = new Material(assets, "MatDefs/Precip.j3md");
        snowMat.setBoolean("Snow", true);
        snowMat.setColor("Color", new ColorRGBA(0.97f, 0.98f, 1f, 1f));
        snowMat.setFloat("Fall", 8f);
        snow = geometry("snow", SNOW_FLAKES, 23L, snowMat);
        node.setCullHint(Spatial.CullHint.Always);
    }

    public Node node() {
        return node;
    }

    private Geometry geometry(String name, int count, long seed, Material mat) {
        // Over 65536 vertices would overflow a short index.
        if (count * 4 > 65536) {
            throw new IllegalStateException("too many particles for 16-bit indices");
        }
        Random r = new Random(seed);
        FloatBuffer pos = BufferUtils.createFloatBuffer(count * 4 * 3);
        FloatBuffer tex = BufferUtils.createFloatBuffer(count * 4 * 4);
        ShortBuffer idx = BufferUtils.createShortBuffer(count * 6);
        float[][] corners = {{-1f, -1f}, {1f, -1f}, {1f, 1f}, {-1f, 1f}};
        for (int i = 0; i < count; i++) {
            float sx = r.nextFloat(), sy = r.nextFloat(), sz = r.nextFloat();
            float density = r.nextFloat(), speed = r.nextFloat();
            for (float[] c : corners) {
                pos.put(sx).put(sy).put(sz);
                tex.put(c[0]).put(c[1]).put(density).put(speed);
            }
            int v = (i * 4) & 0xFFFF;
            idx.put((short) v).put((short) (v + 1)).put((short) (v + 2))
               .put((short) v).put((short) (v + 2)).put((short) (v + 3));
        }
        Mesh mesh = new Mesh();
        mesh.setBuffer(VertexBuffer.Type.Position, 3, pos);
        mesh.setBuffer(VertexBuffer.Type.TexCoord, 4, tex);
        mesh.setBuffer(VertexBuffer.Type.Index, 3, idx);
        // The positions are seeds, not places; the box is wherever the camera is.
        mesh.setBound(new BoundingBox(Vector3f.ZERO, 1e6f, 1e6f, 1e6f));
        Geometry g = new Geometry(name, mesh);
        g.setMaterial(mat);
        g.setQueueBucket(RenderQueue.Bucket.Transparent);
        g.setCullHint(Spatial.CullHint.Never);
        node.attachChild(g);
        return g;
    }

    /**
     * Each frame: what is falling, round which point, at what zoom.
     *
     * @param zoom half-height of the view in world units; the box and the
     *             streaks grow with it so the weather fills any view and a
     *             drop stays about a pixel wide
     */
    public void update(Weather weather, float time, float fx, float fy, float fz, float zoom, Wind air) {
        float step = Math.max(0f, Math.min(0.1f, time - lastTime));
        lastTime = time;
        float wind = air.at(fx, fz);
        boolean falling = weather.isFalling();
        node.setCullHint(falling ? Spatial.CullHint.Inherit : Spatial.CullHint.Always);
        if (!falling) {
            return;
        }
        boolean snowing = weather.kind() == Weather.Kind.SNOW;
        rain.setCullHint(snowing ? Spatial.CullHint.Always : Spatial.CullHint.Never);
        snow.setCullHint(snowing ? Spatial.CullHint.Never : Spatial.CullHint.Always);
        float k = weather.intensity();
        float box = Math.max(70f, zoom * 1.7f);
        Material m = snowing ? snowMat : rainMat;
        m.setFloat("Time", time);
        m.setVector3("Focus", new Vector3f(fx, fy, fz));
        m.setFloat("Box", box);
        m.setFloat("Height", Math.max(70f, zoom * 1.5f));
        // Particles per area stay the same as the box grows with the zoom,
        // so zoomed out the weather thins rather than piling up.
        float area = (70f * 70f) / (box * box);
        if (snowing) {
            m.setFloat("Density", Math.min(1f, (0.15f + 0.85f * k) * Math.max(0.35f, area)));
            blow(m, air, 3.5f + 10f * wind, step);
            m.setFloat("Width", 0.10f + zoom * 0.0062f);
            m.setFloat("Alpha", 0.85f);
        } else {
            m.setFloat("Density", Math.min(1f, (0.12f + 0.88f * k) * Math.max(0.35f, area)));
            blow(m, air, 5f + 19f * wind, step);
            m.setFloat("Width", 0.030f + zoom * 0.0022f);
            m.setFloat("Length", 1.0f + zoom * 0.024f);
            m.setFloat("Alpha", 0.17f + 0.20f * k);
        }
    }

    private float lastTime;
    private final Vector2f moved = new Vector2f();

    /**
     * Slants what falls downwind. How far it has drifted is added up: time
     * times the wind, as it was, threw every flake aside when the wind changed.
     */
    private void blow(Material m, Wind air, float speed, float step) {
        Vector2f drift = new Vector2f(air.dirX() * speed, air.dirZ() * speed);
        moved.addLocal(drift.x * step, drift.y * step);
        m.setVector2("Drift", drift);
        m.setVector2("Moved", moved.clone());
    }
}
