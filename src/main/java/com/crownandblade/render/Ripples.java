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
 * and a boat riding at rest; a boat under oars draws foam behind it, and
 * whatever moves through the water pushes a wake before it. Each is
 * a flat quad on the surface that swells and fades, its waves drawn by the
 * shader (Shaders/Ripple.frag).
 */
public final class Ripples {

    private static final int MAX = 420;
    private static final float[] QX = {-1, 1, 1, -1, 1, -1}, QZ = {-1, -1, 1, -1, 1, 1};
    /** Toward the camera, so a sloping bed does not cut the ring. */
    private static final float VX = 0.5487f, VY = 0.6310f, VZ = 0.5487f, LIFT = 0.5f, DEEP = 0.05f;
    /** How far each is lifted: over deep water hardly at all, or it would be seen inside the boats. */
    private final float[] lift = new float[MAX];
    private static final float RING = 0f, FOAM = 1f, WAKE = 2f;
    private static final int MOST_WAKES = 110;

    /** The water someone pushes along: it swells as he gets under way and dies down when he stops. */
    private static final class Wake {
        float x, z, wayX = 1f, wayZ, much, gone, narrow = 1f;
        boolean boat, now;
        float seed;
    }

    private final java.util.Map<Unit, Wake> wakes = new java.util.IdentityHashMap<>();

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
        pos = BufferUtils.createFloatBuffer((MAX + MOST_WAKES) * 6 * 3);
        tex = BufferUtils.createFloatBuffer((MAX + MOST_WAKES) * 6 * 4);
        col = BufferUtils.createFloatBuffer((MAX + MOST_WAKES) * 6 * 4);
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
                lift[i] = lift[count];
            }
        }
        for (java.util.Iterator<Wake> i = wakes.values().iterator(); i.hasNext(); ) {
            Wake w = i.next();
            w.much += w.now ? (1f - w.much) * Math.min(1f, tpf * 2.2f) : -tpf * 0.9f;
            // While the game stands still so does the water.
            w.now = paused && w.now;
            if (w.much <= 0f) {
                i.remove();
            }
        }
        if (count + wakes.size() > 0 || !drawnEmpty) {
            rebuild();
            drawnEmpty = count + wakes.size() == 0;
        }
    }

    private void push(Unit u, boolean boat, float fx, float fz) {
        Wake w = wakes.get(u);
        if (w == null) {
            if (wakes.size() >= MOST_WAKES) {
                return;
            }
            w = new Wake();
            w.x = u.x;
            w.z = u.z;
            w.wayX = fx;
            w.wayZ = fz;
            w.much = 0.01f;
            w.seed = rng.nextFloat();
            wakes.put(u, w);
        }
        w.now = true;
        w.boat = boat;
        float dx = u.x - w.x, dz = u.z - w.z, far = (float) Math.sqrt(dx * dx + dz * dz);
        if (far > 3f) {
            // Put elsewhere, not gone there.
            w.much = 0.01f;
        } else if (far > 1e-4f) {
            // Turns after the course really made, not in eighths of a circle.
            float k = Math.min(1f, far * 1.6f);
            w.wayX += (dx / far - w.wayX) * k;
            w.wayZ += (dz / far - w.wayZ) * k;
            float len = Math.max(1e-3f, (float) Math.sqrt(w.wayX * w.wayX + w.wayZ * w.wayZ));
            w.wayX /= len;
            w.wayZ /= len;
            w.gone = (w.gone + far * 0.8f) % 500f;
        }
        w.x = u.x;
        w.z = u.z;
        if (boat) {
            // In a narrow stream the arms are cut short at the banks.
            float bx = u.x - w.wayX * 2.4f, bz = u.z - w.wayZ * 2.4f, side = 1.7f;
            boolean room = SettlementMesh.afloat(map, bx - w.wayZ * side, bz + w.wayX * side) && SettlementMesh.afloat(map, bx + w.wayZ * side, bz - w.wayX * side);
            w.narrow += ((room ? 1f : 0.45f) - w.narrow) * 0.08f;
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
                push(u, true, fx, fz);
                if (rng.nextFloat() < tpf * 7f) {
                    // Foam off the stern, a little to one side or the other.
                    float off = (rng.nextFloat() - 0.5f) * 0.7f;
                    add(FOAM, u.x - fx * 2.2f + fz * off, u.z - fz * 2.2f - fx * off, 0.25f, 0.95f,
                            1.6f + rng.nextFloat() * 0.8f, 0.55f);
                }
                if (rng.nextFloat() < tpf * 2.2f) {
                    // An oar dips, port or starboard.
                    float side = rng.nextBoolean() ? 1.35f : -1.35f;
                    add(RING, u.x + fz * side, u.z - fx * side, 0.1f, 0.85f, 1.0f, 0.6f);
                    if (oarTimer <= 0f) {
                        oarTimer = 0.9f + rng.nextFloat() * 0.5f;
                        oar = new float[]{u.x, u.z};
                    }
                }
            } else if (rng.nextFloat() < tpf * 0.55f) {
                add(RING, u.x, u.z, 1.2f, 3.0f, 2.4f, 0.32f);
            } else if (u.act == Unit.Act.WORK && rng.nextFloat() < tpf * 0.5f) {
                add(RING, u.x + fx * 2.1f, u.z + fz * 2.1f, 0.05f, 0.6f, 1.2f, 0.55f);
            }
        } else if (moving && wading(u.x, u.z)) {
            push(u, false, fx, fz);
            if (rng.nextFloat() >= tpf * 3.2f) {
                return;
            }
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

    public int wakes() {
        return wakes.size();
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
        lift[i] = SettlementMesh.afloat(map, x, z) ? DEEP : LIFT;
        seed[i] = rng.nextFloat();
    }

    private void rebuild() {
        pos.clear();
        tex.clear();
        col.clear();
        for (Wake w : wakes.values()) {
            // From a little before the bow to well behind the stern.
            float along = w.boat ? 4.2f : 0.75f, across = w.boat ? 2.5f * w.narrow : 0.55f, back = along - (w.boat ? 2.0f : 0.30f);
            float up = w.boat ? DEEP : LIFT, cx = w.x - w.wayX * back + VX * up, cz = w.z - w.wayZ * back + VZ * up;
            float y = SettlementMesh.surface(map, w.x, w.z) + 0.04f + VY * up, much = w.much * (w.boat ? 0.85f : 0.70f);
            for (int c = 0; c < 6; c++) {
                float a = QX[c] * along, b = QZ[c] * across;
                pos.put(cx + w.wayX * a - w.wayZ * b).put(y).put(cz + w.wayZ * a + w.wayX * b);
                tex.put(QX[c]).put(QZ[c]).put(w.seed).put(w.gone);
                col.put(much).put(WAKE).put(along).put(0f);
            }
        }
        for (int i = 0; i < (count == 0 && wakes.isEmpty() ? 1 : count); i++) {
            boolean none = count == 0;
            float t = none ? 1f : age[i] / life[i];
            // A ring slows as it spreads.
            float half = none ? 0f : from[i] + (to[i] - from[i]) * (1f - (1f - t) * (1f - t));
            float ox = none ? 0f : px[i] + VX * lift[i], oy = none ? 0f : py[i] + VY * lift[i], oz = none ? 0f : pz[i] + VZ * lift[i];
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
