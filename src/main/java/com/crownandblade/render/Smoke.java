package com.crownandblade.render;

import com.crownandblade.render.bake.View;
import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.math.Vector2f;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.VertexBuffer;
import com.jme3.util.BufferUtils;
import java.nio.FloatBuffer;

/**
 * Smoke from chimneys, campfires and burning roofs, as billowing puffs.
 *
 * Each puff is a quad facing the camera, shaded on the card
 * (Shaders/Smoke.frag): a ball with noise eating into its rim, lit on the
 * side of the sun, and from below by the fire it rises from. A column so
 * drawn rolls and breaks into rags; as plain soft discs, which it used to
 * be, it read as a string of beads.
 *
 * Nothing is simulated: each column is a function of the smoke's own clock.
 * A puff is born at the vent, swells, drifts downwind and thins away, and
 * the next one is already rising behind it.
 */
public final class Smoke {

    private static final int MAX_PUFFS = 1600;
    /** Two triangles, as corners of the quad. */
    private static final float[] QX = {-1, 1, 1, -1, 1, -1}, QY = {-1, -1, 1, -1, 1, 1};
    private static final float RX = 0.70710678f, RZ = -0.70710678f;
    private static final float UX = -0.44612f, UY = 0.77586f, UZ = -0.44612f;

    private final Geometry geom;
    private final Material material;
    private final FloatBuffer pos, tex, col;
    private int puffs;
    private boolean drawnEmpty;
    private Wind air = new Wind(0L);
    /** How hard it rains on the smoke, 0..1. */
    private float rain;

    /**
     * How far the smoke has risen since the battle began, in puff lifetimes.
     * Added up frame by frame: worked out as time times speed, every change
     * of the wind would have moved all the smoke there is by the whole
     * battle's worth of the difference, and the columns jumped.
     */
    private double clock;
    private float time, lastTime = Float.NaN;

    public Smoke(AssetManager assets) {
        pos = BufferUtils.createFloatBuffer(MAX_PUFFS * 6 * 3);
        tex = BufferUtils.createFloatBuffer(MAX_PUFFS * 6 * 4);
        col = BufferUtils.createFloatBuffer(MAX_PUFFS * 6 * 4);
        Mesh mesh = new Mesh();
        mesh.setBuffer(VertexBuffer.Type.Position, 3, pos);
        mesh.setBuffer(VertexBuffer.Type.TexCoord, 4, tex);
        mesh.setBuffer(VertexBuffer.Type.Color, 4, col);
        material = material(assets);
        geom = new Geometry("smoke", mesh);
        geom.setMaterial(material);
        geom.setQueueBucket(RenderQueue.Bucket.Transparent);
        begin(0f);
        end();
    }

    /** The billowing shader, set to the sun's place; the dust is drawn with it too. */
    static Material material(AssetManager assets) {
        Material m = new Material(assets, "MatDefs/Smoke.j3md");
        m.setFloat("Time", 0f);
        double right = View.SUN.x * RX + View.SUN.z * RZ;
        double up = View.SUN.x * UX + View.SUN.y * UY + View.SUN.z * UZ;
        double len = Math.max(1e-6, Math.hypot(right, up));
        m.setVector2("Sun", new Vector2f((float) (right / len), (float) (up / len)));
        return m;
    }

    /** Writes one puff's quad: six corners of position, texture and colour. */
    static void quad(FloatBuffer pos, FloatBuffer tex, FloatBuffer col, float x, float y, float z,
                     float half, float seed, float age, float grey, float fire, float alpha, float dust) {
        for (int c = 0; c < 6; c++) {
            float r = QX[c] * half, u = QY[c] * half;
            pos.put(x + RX * r + UX * u).put(y + UY * u).put(z + RZ * r + UZ * u);
            tex.put(QX[c]).put(QY[c]).put(seed).put(age);
            col.put(grey).put(fire).put(alpha).put(dust);
        }
    }

    public Geometry geometry() {
        return geom;
    }

    /** @param rain how hard it rains, 0 dry .. 1 a downpour: it beats the smoke down and washes it out */
    public void setAir(Wind air, float rain) {
        this.air = air;
        this.rain = rain;
    }

    /** @param realTime seconds since the battle began, as the screen counts them */
    public void begin(float realTime) {
        float step = Float.isNaN(lastTime) ? 0f : Math.max(0f, Math.min(0.25f, realTime - lastTime));
        lastTime = realTime;
        time = realTime;
        clock += step * (0.22 + air.strength() * 0.2);
        puffs = 0;
        pos.clear();
        tex.clear();
        col.clear();
    }

    /**
     * One rising column.
     *
     * @param pace     how fast it rises: 1 a hearth, more over a blaze
     * @param seed     keeps neighbouring chimneys out of step
     * @param count    puffs in the column at once
     * @param scale    size of a puff at birth
     * @param opacity  how thick the smoke is
     * @param grey     its colour on the screen, 0 black .. 1 white: pale for a hearth, dark for a burning roof
     * @param fire     light of the flames under it, 0 none .. 1 a house ablaze
     */
    public void column(float x, float y, float z, float pace, float seed, int count,
                       float scale, float opacity, float grey, float fire) {
        // A gust going by lays the whole column over.
        float wind = Math.min(1f, air.at(x, z));
        float lean = 0.6f + wind * 5.5f;
        float rise = (5.5f - wind * 3f) * Math.max(0.6f, scale) * (1f - 0.38f * rain);
        // Rain washes thin smoke out of the air; off a blaze it steams, paler
        // and no thinner.
        opacity *= 1f - 0.45f * rain * (1f - fire);
        grey += (0.72f - grey) * 0.40f * rain * fire;
        for (int k = 0; k < count && puffs < MAX_PUFFS; k++) {
            double at = clock * pace + seed + k / (double) count;
            float phase = (float) (at - Math.floor(at));
            // The next puff in this place is another one, not the same again.
            float own = fract(seed * 3.7f + k * 0.618f + (float) (Math.floor(at) % 512.0) * 0.377f);
            // A little sideways waver, different for every puff.
            float waver = (float) Math.sin((seed * 7f + k) * 2.3f + time * 0.9f) * 0.25f * phase;
            waver += (own - 0.5f) * 0.7f * phase * scale;
            float px = x + phase * lean * air.dirX() + waver;
            float pz = z + phase * lean * air.dirZ() + waver * 0.5f;
            float py = y + phase * rise;
            float rad = scale * (0.35f + phase * (1.1f + wind * 0.6f + rain * 0.5f)) * (0.9f + 0.3f * own);
            // Fades in over the first moments, then thins out as it climbs.
            // Over a blaze it stays dense most of the way, and goes at the top.
            float gone = phase < 0.12f ? 0f : (phase - 0.12f) / 0.88f;
            gone = gone * (1f - fire) + gone * gone * gone * fire;
            float a = opacity * Math.min(1f, phase / 0.12f) * (1f - gone) * (HEARTH + (1f - HEARTH) * fire);
            float g = linear(grey + (1f - grey) * 0.25f * phase);
            // The firelight reaches the first third of the way up.
            float near = Math.max(0f, 1f - phase * 2.6f);
            puff(px, py, pz, rad, own, phase, g, fire * near * near, a);
        }
    }

    /**
     * A grey as the eye sees it, to one the light sums are done in. Handed
     * over as it was, the near-black of a burning roof came out of the
     * card's own conversion a middling grey, and hardly showed.
     */
    static float linear(float grey) {
        return (float) Math.pow(grey, 2.2);
    }

    private static float fract(float v) {
        return v - (float) Math.floor(v);
    }

    /**
     * The shaded puff is solid in the middle where the old disc was a cone;
     * a little wider to give the rags room, and over a hearth thinner, so
     * that it hides about as much of the field as the disc did. Smoke of a
     * burning house keeps its full thickness.
     */
    private static final float WIDER = 1.1f, HEARTH = 0.78f;

    private void puff(float x, float y, float z, float rad, float seed, float age,
                      float grey, float fire, float alpha) {
        puffs++;
        quad(pos, tex, col, x, y, z, rad * WIDER, seed, age, grey, fire, alpha, 0f);
    }

    public void end() {
        material.setFloat("Time", time % 1000f);
        if (puffs == 0) {
            // One triangle of nothing keeps the buffers valid.
            for (int c = 0; c < 3; c++) {
                pos.put(0f).put(0f).put(0f);
                tex.put(0f).put(0f).put(0f).put(0f);
                col.put(0f).put(0f).put(0f).put(0f);
            }
        }
        pos.flip();
        tex.flip();
        col.flip();
        if (puffs == 0 && drawnEmpty) {
            return;
        }
        drawnEmpty = puffs == 0;
        Mesh m = geom.getMesh();
        m.getBuffer(VertexBuffer.Type.Position).updateData(pos);
        m.getBuffer(VertexBuffer.Type.TexCoord).updateData(tex);
        m.getBuffer(VertexBuffer.Type.Color).updateData(col);
        m.updateCounts();
        m.updateBound();
        m.clearCollisionData();
        geom.updateModelBound();
    }

    /** How much brighter than by day fire is drawn; see Daylight. */
    public void setBlaze(float blaze) {
        material.setFloat("Blaze", blaze);
    }
}
