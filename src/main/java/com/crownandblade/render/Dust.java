package com.crownandblade.render;

import com.crownandblade.core.GameClock;
import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Unit;
import com.crownandblade.world.Warband;
import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.material.RenderState;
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

    private static final int MAX = 700;
    private static final int SEGMENTS = 7;
    /** Billboard axes, matching the battle camera like everything else that faces it. */
    private static final float RX = 0.70710678f, RZ = -0.70710678f;
    private static final float UX = -0.44612f, UY = 0.77586f, UZ = -0.44612f;
    /** The puff outline, worked out once: rebuilt every frame, it was hundreds of cos/sin calls. */
    private static final float[] COS = new float[SEGMENTS + 1], SIN = new float[SEGMENTS + 1];

    static {
        for (int k = 0; k <= SEGMENTS; k++) {
            COS[k] = (float) Math.cos(k * Math.PI * 2 / SEGMENTS);
            SIN[k] = (float) Math.sin(k * Math.PI * 2 / SEGMENTS) * 0.8f;
        }
    }

    private final float[] px = new float[MAX], py = new float[MAX], pz = new float[MAX];
    private final float[] age = new float[MAX], life = new float[MAX], size = new float[MAX];
    private int count;
    private final Random rng = new Random(77);
    private final Geometry geom;
    private final FloatBuffer pos, col;
    /** The degenerate triangle that keeps the mesh from ever being empty. */
    private static final float[] ZERO9 = new float[9], ZERO12 = new float[12];
    private final BattleMap map;
    private float spawnCarry;
    private boolean drawnEmpty;

    public Dust(AssetManager assets, BattleMap map) {
        this.map = map;
        Mesh mesh = new Mesh();
        pos = BufferUtils.createFloatBuffer(MAX * SEGMENTS * 3 * 3);
        col = BufferUtils.createFloatBuffer(MAX * SEGMENTS * 3 * 4);
        // Never an empty mesh: the UI's picking walks the scene.
        pos.put(new float[9]).flip();
        col.put(new float[12]).flip();
        mesh.setBuffer(VertexBuffer.Type.Position, 3, pos);
        mesh.setBuffer(VertexBuffer.Type.Color, 4, col);
        mesh.updateBound();
        Material m = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
        m.setBoolean("VertexColor", true);
        m.getAdditionalRenderState().setBlendMode(RenderState.BlendMode.Alpha);
        m.getAdditionalRenderState().setDepthWrite(false);
        m.getAdditionalRenderState().setFaceCullMode(RenderState.FaceCullMode.Off);
        geom = new Geometry("dust", mesh);
        geom.setMaterial(m);
        geom.setQueueBucket(RenderQueue.Bucket.Transparent);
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
                       float focusX, float focusZ, float reach, boolean paused) {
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
        for (int i = count - 1; i >= 0; i--) {
            age[i] += tpf;
            if (age[i] >= life[i]) {
                count--;
                px[i] = px[count];
                py[i] = py[count];
                pz[i] = pz[count];
                age[i] = age[count];
                life[i] = life[count];
                size[i] = size[count];
            } else {
                py[i] += tpf * 0.35f;
            }
        }
        // An empty sky stays empty: no need to refill the buffers each frame.
        if (count > 0 || !drawnEmpty) {
            rebuild(winter);
            drawnEmpty = count == 0;
        }
    }

    /** A burst of dust where someone has fallen, or a house come down. */
    public void puff(float x, float z, int n) {
        for (int k = 0; k < n && count < MAX; k++) {
            int i = count++;
            px[i] = x + (rng.nextFloat() - 0.5f) * 1.2f;
            pz[i] = z + (rng.nextFloat() - 0.5f) * 1.2f;
            py[i] = map.elevationAt(px[i], pz[i]) + 0.1f;
            age[i] = 0f;
            life[i] = 1.1f + rng.nextFloat() * 0.8f;
            size[i] = 0.5f + rng.nextFloat() * 0.35f;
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
    }

    private void rebuild(boolean winter) {
        pos.clear();
        col.clear();
        pos.put(ZERO9);
        col.put(ZERO12);
        float r = winter ? 0.95f : 0.68f, g = winter ? 0.97f : 0.60f, b = winter ? 1.0f : 0.46f;
        float peak = winter ? 0.42f : 0.26f;
        for (int i = 0; i < count; i++) {
            float t = age[i] / life[i];
            float a = peak * (t < 0.15f ? t / 0.15f : 1f - (t - 0.15f) / 0.85f);
            float rad = size[i] * (1f + t * 1.8f);
            for (int k = 0; k < SEGMENTS; k++) {
                float c0 = COS[k] * rad, s0 = SIN[k] * rad;
                float c1 = COS[k + 1] * rad, s1 = SIN[k + 1] * rad;
                pos.put(px[i]).put(py[i]).put(pz[i]);
                pos.put(px[i] + RX * c0 + UX * s0).put(py[i] + UY * s0).put(pz[i] + RZ * c0 + UZ * s0);
                pos.put(px[i] + RX * c1 + UX * s1).put(py[i] + UY * s1).put(pz[i] + RZ * c1 + UZ * s1);
                col.put(r).put(g).put(b).put(a);
                col.put(r).put(g).put(b).put(0f);
                col.put(r).put(g).put(b).put(0f);
            }
        }
        pos.flip();
        col.flip();
        Mesh m = geom.getMesh();
        m.getBuffer(VertexBuffer.Type.Position).updateData(pos);
        m.getBuffer(VertexBuffer.Type.Color).updateData(col);
        m.updateCounts();
        m.updateBound();
        m.clearCollisionData();
        geom.updateModelBound();
    }
}
