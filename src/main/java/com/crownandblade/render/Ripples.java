package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Fauna;
import com.crownandblade.world.Settlement;
import com.crownandblade.world.Settlements;
import com.crownandblade.world.Unit;
import com.crownandblade.world.Warband;
import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.VertexBuffer;
import com.jme3.util.BufferUtils;
import java.nio.FloatBuffer;
import java.util.Random;

/**
 * What moves on the water leaves its mark on it.
 *
 * Rings run out from a leaping fish, an angler's float, a man wading a ford
 * and a boat riding at rest; a boat under oars draws foam behind it. Each is
 * a flat quad on the surface that swells and fades, its waves drawn by the
 * shader (Shaders/Ripple.frag).
 */
public final class Ripples {

    private static final int MAX = 420;
    private static final float[] QX = {-1, 1, 1, -1, 1, -1}, QZ = {-1, -1, 1, -1, 1, 1};
    /** Toward the camera, so a sloping bed does not cut the ring. */
    private static final float VX = 0.5487f, VY = 0.6310f, VZ = 0.5487f, LIFT = 0.5f;
    private static final float RING = 0f, FOAM = 1f;

    private final float[] px = new float[MAX], py = new float[MAX], pz = new float[MAX];
    private final float[] age = new float[MAX], life = new float[MAX];
    private final float[] from = new float[MAX], to = new float[MAX];
    private final float[] force = new float[MAX], kind = new float[MAX], seed = new float[MAX];
    private int count;
    private final Random rng = new Random(311);
    private final BattleMap map;
    private final Geometry geom;
    private final FloatBuffer pos, tex, col;
    private boolean drawnEmpty;
    private float oarTimer;
    private float[] oar;

    public Ripples(AssetManager assets, BattleMap map) {
        this.map = map;
        pos = BufferUtils.createFloatBuffer(MAX * 6 * 3);
        tex = BufferUtils.createFloatBuffer(MAX * 6 * 4);
        col = BufferUtils.createFloatBuffer(MAX * 6 * 4);
        Mesh mesh = new Mesh();
        mesh.setBuffer(VertexBuffer.Type.Position, 3, pos);
        mesh.setBuffer(VertexBuffer.Type.TexCoord, 4, tex);
        mesh.setBuffer(VertexBuffer.Type.Color, 4, col);
        geom = new Geometry("ripples", mesh);
        geom.setMaterial(new Material(assets, "MatDefs/Ripple.j3md"));
        geom.setQueueBucket(RenderQueue.Bucket.Transparent);
        rebuild();
    }

    public Geometry geometry() {
        return geom;
    }

    /** Something has struck the water: rings, one inside the other. */
    public void splash(float x, float z, float strength) {
        add(RING, x, z, 0.2f, 1.2f + 1.3f * strength, 1.5f + 0.6f * strength, 0.55f + 0.4f * strength);
        add(FOAM, x, z, 0.15f, 0.55f + 0.3f * strength, 0.6f, 0.6f * strength);
    }

    public void update(float tpf, Settlements settlements, Iterable<Warband> bands, Fauna fauna,
                       float focusX, float focusZ, float reach, boolean paused) {
        tpf = Math.min(tpf, 0.1f);
        oarTimer -= tpf;
        if (!paused) {
            for (Settlement s : settlements.all()) {
                if (Math.abs(s.x - focusX) > reach + 90f || Math.abs(s.z - focusZ) > reach + 90f) {
                    continue;
                }
                for (Settlement.Villager v : s.villagers) {
                    trail(v, v.hasBoat, tpf, focusX, focusZ, reach);
                }
            }
            for (Warband b : bands) {
                if (!b.alive() || Math.abs(b.x() - focusX) > reach + 40f || Math.abs(b.z() - focusZ) > reach + 40f) {
                    continue;
                }
                boolean sailing = b.canSail();
                trail(b.captain, sailing, tpf, focusX, focusZ, reach);
                for (Warband.Soldier s : b.soldiers()) {
                    if (!s.hidden) {
                        trail(s, sailing, tpf, focusX, focusZ, reach);
                    }
                }
            }
            for (Fauna.Jumper j : fauna.jumpers()) {
                // The water it broke on the way out closes over.
                if (j.phase < 0.12f && rng.nextFloat() < tpf * 9f) {
                    add(RING, j.x, j.z, 0.15f, 1.3f, 1.3f, 0.5f);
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
                from[i] = from[count];
                to[i] = to[count];
                force[i] = force[count];
                kind[i] = kind[count];
                seed[i] = seed[count];
            }
        }
        if (count > 0 || !drawnEmpty) {
            rebuild();
            drawnEmpty = count == 0;
        }
    }

    private void trail(Unit u, boolean boat, float tpf, float focusX, float focusZ, float reach) {
        if (!u.alive() || Math.abs(u.x - focusX) > reach || Math.abs(u.z - focusZ) > reach) {
            return;
        }
        boolean moving = u.act == Unit.Act.WALK || u.act == Unit.Act.CARRY;
        double a = u.facing * Math.PI / 4.0;
        float c = (float) Math.cos(a) * 0.70710678f, s = (float) Math.sin(a) * 0.70710678f;
        float fx = c + s, fz = c - s;
        if (boat && SettlementMesh.afloat(map, u.x, u.z)) {
            if (moving) {
                if (rng.nextFloat() < tpf * 7f) {
                    // Foam off the stern, a little to one side or the other.
                    float off = (rng.nextFloat() - 0.5f) * 0.7f;
                    add(FOAM, u.x - fx * 1.0f + fz * off, u.z - fz * 1.0f - fx * off, 0.25f, 0.95f,
                            1.6f + rng.nextFloat() * 0.8f, 0.55f);
                }
                if (rng.nextFloat() < tpf * 2.2f) {
                    // An oar dips, port or starboard.
                    float side = rng.nextBoolean() ? 0.95f : -0.95f;
                    add(RING, u.x + fz * side, u.z - fx * side, 0.1f, 0.85f, 1.0f, 0.6f);
                    if (oarTimer <= 0f) {
                        oarTimer = 0.9f + rng.nextFloat() * 0.5f;
                        oar = new float[]{u.x, u.z};
                    }
                }
            } else if (rng.nextFloat() < tpf * 0.55f) {
                add(RING, u.x, u.z, 0.7f, 2.0f, 2.4f, 0.32f);
            } else if (u.act == Unit.Act.WORK && rng.nextFloat() < tpf * 0.5f) {
                add(RING, u.x + fx * 2.1f, u.z + fz * 2.1f, 0.05f, 0.6f, 1.2f, 0.55f);
            }
        } else if (moving && wading(u.x, u.z) && rng.nextFloat() < tpf * 3.2f) {
            add(RING, u.x, u.z, 0.15f, 0.95f, 0.9f, 0.6f);
            if (rng.nextFloat() < 0.4f) {
                add(FOAM, u.x - fx * 0.3f, u.z - fz * 0.3f, 0.12f, 0.4f, 0.6f, 0.5f);
            }
        }
    }

    private boolean wading(float x, float z) {
        return SettlementMesh.afloat(map, x, z) || map.riverDepthAt(x, z) > 0.05f;
    }

    /** Where an oar was heard since the last call, or null. */
    public float[] drainOar() {
        float[] at = oar;
        oar = null;
        return at;
    }

    public int count() {
        return count;
    }

    private void add(float what, float x, float z, float start, float end, float seconds, float strength) {
        if (count >= MAX) {
            return;
        }
        int i = count++;
        px[i] = x;
        pz[i] = z;
        py[i] = SettlementMesh.surface(map, x, z) + 0.05f;
        age[i] = 0f;
        life[i] = seconds;
        from[i] = start;
        to[i] = end;
        force[i] = Math.min(1f, strength);
        kind[i] = what;
        seed[i] = rng.nextFloat();
    }

    private void rebuild() {
        pos.clear();
        tex.clear();
        col.clear();
        for (int i = 0; i < Math.max(1, count); i++) {
            boolean none = count == 0;
            float t = none ? 1f : age[i] / life[i];
            // A ring slows as it spreads.
            float half = none ? 0f : from[i] + (to[i] - from[i]) * (1f - (1f - t) * (1f - t));
            float ox = none ? 0f : px[i] + VX * LIFT, oy = none ? 0f : py[i] + VY * LIFT, oz = none ? 0f : pz[i] + VZ * LIFT;
            for (int c = 0; c < 6; c++) {
                pos.put(ox + QX[c] * half).put(oy).put(oz + QZ[c] * half);
                tex.put(QX[c]).put(QZ[c]).put(none ? 0f : seed[i]).put(t);
                col.put(none ? 0f : force[i]).put(none ? 0f : kind[i]).put(half).put(0f);
            }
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
