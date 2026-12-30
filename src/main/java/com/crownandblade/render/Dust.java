package com.crownandblade.render;

import com.crownandblade.core.GameClock;
import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Unit;
import com.crownandblade.world.Warband;
import com.jme3.asset.AssetManager;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.VertexBuffer;
import com.jme3.util.BufferUtils;
import java.nio.FloatBuffer;
import java.util.Random;

/**
 * Dust kicked up by marching feet, or snow in winter.
 *
 * Small soft puffs that rise a little, spread and fade. A column on a dry
 * summer road trails a haze you can follow across the map; in winter the
 * same feet throw up glittering snow. It is how the old strategy games made
 * an army feel heavy, and it costs a few hundred triangles.
 */
public final class Dust {

    private static final int MAX = 1100;

    private final float[] px = new float[MAX], py = new float[MAX], pz = new float[MAX];
    private final float[] age = new float[MAX], life = new float[MAX], size = new float[MAX];
    /** Each puff its own shape: the shader's noise is read from here. */
    private final float[] seed = new float[MAX];
    /** Grey off stones 1, sandy 0; and how pale it is. */
    private final float[] hue = new float[MAX], pale = new float[MAX];
    /** Breath rather than dust: the way it is blown, and how thick; no thickness for dust. */
    private final float[] outX = new float[MAX], outZ = new float[MAX], breath = new float[MAX];
    /** How many of the puffs may be breath: the dust of an army comes first. */
    private static final int BREATHS = 260;
    private int breaths;
    private int count;
    private final Random rng = new Random(77);
    private final Geometry geom;
    private final FloatBuffer pos, tex, col;
    private final BattleMap map;
    private float spawnCarry;
    private boolean drawnEmpty;

    public Dust(AssetManager assets, BattleMap map) {
        this.map = map;
        Mesh mesh = new Mesh();
        pos = BufferUtils.createFloatBuffer(MAX * 6 * 3);
        tex = BufferUtils.createFloatBuffer(MAX * 6 * 4);
        col = BufferUtils.createFloatBuffer(MAX * 6 * 4);
        mesh.setBuffer(VertexBuffer.Type.Position, 3, pos);
        mesh.setBuffer(VertexBuffer.Type.TexCoord, 4, tex);
        mesh.setBuffer(VertexBuffer.Type.Color, 4, col);
        geom = new Geometry("dust", mesh);
        geom.setMaterial(Smoke.material(assets));
        geom.setQueueBucket(RenderQueue.Bucket.Transparent);
        // Never an empty mesh: the UI's picking walks the scene.
        rebuild(false);
    }

    public Geometry geometry() {
        return geom;
    }

    /**
     * @param focusX centre of the view, so puffs are only raised where someone can see them
     * @param reach  how far from the centre the view goes
     * @param wet    rain on the ground: mud does not fly
     */
    public void update(float tpf, Iterable<Warband> bands, GameClock.Season season, boolean wet,
                       float focusX, float focusZ, float reach, boolean paused, Wind air) {
        tpf = Math.min(tpf, 0.1f);
        boolean winter = season == GameClock.Season.WINTER;
        float rate = winter ? 2.2f : (wet ? 0f : season == GameClock.Season.SPRING ? 0.8f : 1.8f);
        if (!paused && rate > 0f) {
            for (Warband b : bands) {
                if (!b.alive() || Math.abs(b.x() - focusX) > reach + 20f || Math.abs(b.z() - focusZ) > reach + 20f) {
                    continue;
                }
                kick(b.captain, rate * 1.3f, tpf);
                for (Warband.Soldier s : b.soldiers()) {
                    kick(s, rate, tpf);
                }
            }
        }
        breaths = 0;
        for (int i = count - 1; i >= 0; i--) {
            age[i] += tpf;
            breaths += breath[i] > 0f ? 1 : 0;
            if (age[i] >= life[i]) {
                count--;
                outX[i] = outX[count];
                outZ[i] = outZ[count];
                breath[i] = breath[count];
                px[i] = px[count];
                py[i] = py[count];
                pz[i] = pz[count];
                age[i] = age[count];
                life[i] = life[count];
                size[i] = size[count];
                seed[i] = seed[count];
                hue[i] = hue[count];
                pale[i] = pale[count];
            } else {
                py[i] += tpf * 0.35f;
                // Carried off downwind as it rises.
                float blow = air.strength() * 3.2f * Math.min(1f, age[i] / life[i] * 2f) * tpf;
                if (breath[i] > 0f) {
                    // Blown out ahead, and spent within a hand's breadth or two.
                    float puff = tpf * 1.5f * (1f - age[i] / life[i]);
                    px[i] += outX[i] * puff;
                    pz[i] += outZ[i] * puff;
                    blow *= 0.5f;
                } else {
                    // Rolls outwards along the ground until the air has stopped it.
                    float roll = tpf * (1f - age[i] / life[i]) * (1f - age[i] / life[i]);
                    px[i] += outX[i] * roll;
                    pz[i] += outZ[i] * roll;
                }
                px[i] += air.dirX() * blow;
                pz[i] += air.dirZ() * blow;
            }
        }
        // An empty sky stays empty: no need to refill the buffers each frame.
        if (count > 0 || !drawnEmpty) {
            rebuild(winter);
            drawnEmpty = count == 0;
        }
    }

    /**
     * A breath seen in the cold.
     *
     * @param y      of the mouth
     * @param dx,dz  the way the face is turned
     * @param size   1 a man, more for a horse
     * @param strong how plainly it shows, 0..1
     */
    public void breathe(float x, float y, float z, float dx, float dz, float size, float strong) {
        if (breaths >= BREATHS || count >= MAX || strong <= 0f) {
            return;
        }
        breaths++;
        int i = count++;
        px[i] = x + dx * 0.32f * size;
        pz[i] = z + dz * 0.32f * size;
        py[i] = y;
        age[i] = 0f;
        life[i] = 0.9f + rng.nextFloat() * 0.5f;
        this.size[i] = 0.16f * size;
        seed[i] = rng.nextFloat();
        outX[i] = dx * size;
        outZ[i] = dz * size;
        breath[i] = strong;
    }

    int breaths() {
        return breaths;
    }

    /** A burst of dust where someone has fallen, or a house come down. */
    public void puff(float x, float z, int n) {
        int many = n + n / 2;
        for (int k = 0; k < many && count < MAX; k++) {
            int i = count++;
            double way = (k + rng.nextFloat()) / many * Math.PI * 2;
            float push = (0.5f + rng.nextFloat()) * (0.5f + 0.16f * n);
            outX[i] = (float) Math.cos(way) * push;
            outZ[i] = (float) Math.sin(way) * push;
            px[i] = x + (rng.nextFloat() - 0.5f) * 1.2f;
            pz[i] = z + (rng.nextFloat() - 0.5f) * 1.2f;
            py[i] = map.elevationAt(px[i], pz[i]) + 0.1f;
            age[i] = 0f;
            life[i] = 1.1f + rng.nextFloat() * 0.8f;
            size[i] = 0.5f + rng.nextFloat() * 0.35f;
            breath[i] = 0f;
            seed[i] = rng.nextFloat();
            ground(i);
        }
    }

    private void kick(Unit u, float rate, float tpf) {
        if (!u.alive() || (u.act != Unit.Act.WALK && u.act != Unit.Act.CARRY) || count >= MAX) {
            return;
        }
        if (rng.nextFloat() > rate * tpf) {
            return;
        }
        if (map.isWater(Math.round(u.x), Math.round(u.z))) {
            return;
        }
        int i = count++;
        px[i] = u.x + (rng.nextFloat() - 0.5f) * 0.6f;
        pz[i] = u.z + (rng.nextFloat() - 0.5f) * 0.6f;
        py[i] = map.elevationAt(px[i], pz[i]) + 0.15f;
        age[i] = 0f;
        life[i] = 0.9f + rng.nextFloat() * 0.9f;
        size[i] = 0.35f + rng.nextFloat() * 0.25f;
        breath[i] = 0f;
        seed[i] = rng.nextFloat();
        outX[i] = (rng.nextFloat() - 0.5f) * 0.5f;
        outZ[i] = (rng.nextFloat() - 0.5f) * 0.5f;
        ground(i);
    }

    /** The colour of the dust is that of the ground it came from. */
    private void ground(int i) {
        int last = BattleMap.VERTS - 1;
        switch (map.terrain(Math.max(0, Math.min(last, Math.round(px[i]))), Math.max(0, Math.min(last, Math.round(pz[i]))))) {
            case HILLS:
                hue[i] = 0.6f;
                pale[i] = 0.74f;
                break;
            case MOUNTAIN:
            case SNOW:
                hue[i] = 1f;
                pale[i] = 0.76f;
                break;
            case SAND:
                hue[i] = 0f;
                pale[i] = 0.82f;
                break;
            default:
                hue[i] = 0.12f;
                pale[i] = 0.72f;
                break;
        }
    }

    private void rebuild(boolean winter) {
        pos.clear();
        tex.clear();
        col.clear();
        float peak = winter ? 0.42f : 0.30f;
        for (int i = 0; i < count; i++) {
            float t = age[i] / life[i];
            float a = peak * (t < 0.15f ? t / 0.15f : 1f - (t - 0.15f) / 0.85f);
            float rad = size[i] * (1f + t * 1.8f);
            if (breath[i] > 0f) {
                float thin = 0.85f * breath[i] * Math.min(1f, t / 0.12f) * (1f - t);
                Smoke.quad(pos, tex, col, px[i], py[i], pz[i], rad * 1.25f, seed[i], t * 0.6f, Smoke.linear(0.80f), 0f, thin, 0f);
                continue;
            }
            Smoke.quad(pos, tex, col, px[i], py[i], pz[i], rad * 1.1f, seed[i], t,
                    Smoke.linear(winter ? 0.95f : pale[i]), winter ? 0f : hue[i], a, winter ? 0f : 1f);
        }
        if (count == 0) {
            Smoke.quad(pos, tex, col, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f);
        }
        pos.flip();
        tex.flip();
        col.flip();
        Mesh m = geom.getMesh();
        m.getBuffer(VertexBuffer.Type.Position).updateData(pos);
        m.getBuffer(VertexBuffer.Type.TexCoord).updateData(tex);
        m.getBuffer(VertexBuffer.Type.Color).updateData(col);
        m.updateCounts();
        m.updateBound();
        m.clearCollisionData();
        geom.updateModelBound();
    }
}
