package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Carts;
import com.crownandblade.world.Dogs;
import com.crownandblade.world.Fauna;
import com.crownandblade.world.Mounts;
import com.crownandblade.world.Settlement;
import com.crownandblade.world.Settlements;
import com.crownandblade.world.Tracks;
import com.crownandblade.world.Unit;
import com.crownandblade.world.Warband;
import com.jme3.asset.AssetManager;
import com.jme3.collision.Collidable;
import com.jme3.collision.CollisionResults;
import com.jme3.material.Material;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.Spatial;
import com.jme3.scene.VertexBuffer;
import com.jme3.util.BufferUtils;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Prints left in snow, in mud after rain and in sand: boots, hooves and
 * paws, and the ruts of carts.
 *
 * Each is a small quad on the ground, its hollow shaded by the card
 * (Shaders/Print.frag). They are kept in a ring: when it is full the oldest
 * go, faded out before their turn. Nothing is rewritten as they age; the
 * card works that out from the snow that has blown or fallen in since. For
 * show only, and not saved.
 */
public final class Footprints {

    static final int MAX = 14000;
    static final float BOOT = 0f, HOOF = 1f, PAW = 2f, RUT = 3f, CLOVEN = 4f;
    /** From one foot to the next, matched to the baked walk. */
    private static final float STEP = 0.65f;
    /** Days for a print to fill with blown snow, and how much sooner under a snowfall. */
    private static final float FILL_DAYS = 7f, FALLING = 8f;
    /** Days for a print in earth to weather, and how much sooner under rain. */
    private static final float WEAR_DAYS = 3.5f, WASHED = 3f;
    private static final float UPLOAD_EVERY = 0.12f, FORGET = 4f;
    /** Toward the camera, so that rough ground does not cut a print. */
    private static final float VX = 0.5487f * 0.12f, VY = 0.6310f * 0.12f, VZ = 0.5487f * 0.12f;

    /** Where something last set its foot down. */
    private static final class Trail {
        float x, z, seen;
        boolean left;
    }

    private final Map<Object, Trail> trails = new IdentityHashMap<>();
    private final BattleMap map;
    private final Geometry geom;
    private final Material material;
    private final FloatBuffer pos, tex, look;
    private int next;
    private long made;
    private double fill, worn;
    private float snowLies, wet;
    private com.crownandblade.world.VillageMask mask;
    private float clock, sinceUpload;
    private boolean fresh;

    public Footprints(AssetManager assets, BattleMap map) {
        this(new Material(assets, "MatDefs/Print.j3md"), map);
    }

    Footprints(Material material, BattleMap map) {
        this.map = map;
        this.material = material;
        pos = BufferUtils.createFloatBuffer(MAX * 4 * 3);
        tex = BufferUtils.createFloatBuffer(MAX * 4 * 4);
        look = BufferUtils.createFloatBuffer(MAX * 4 * 4);
        IntBuffer index = BufferUtils.createIntBuffer(MAX * 6);
        for (int i = 0; i < MAX; i++) {
            int v = i * 4;
            index.put(v).put(v + 1).put(v + 2).put(v).put(v + 2).put(v + 3);
        }
        index.flip();
        Mesh mesh = new Mesh();
        mesh.setBuffer(VertexBuffer.Type.Position, 3, pos);
        mesh.setBuffer(VertexBuffer.Type.TexCoord, 4, tex);
        mesh.setBuffer(VertexBuffer.Type.Color, 4, look);
        mesh.setBuffer(VertexBuffer.Type.Index, 3, index);
        // Nobody clicks on a footprint, and looking through them all for one is slow.
        geom = new Geometry("footprints", mesh) {
            @Override
            public int collideWith(Collidable other, CollisionResults results) {
                return 0;
            }
        };
        if (material != null) {
            geom.setMaterial(material);
        }
        geom.setQueueBucket(RenderQueue.Bucket.Transparent);
        geom.setCullHint(Spatial.CullHint.Always);
    }

    public Geometry geometry() {
        return geom;
    }

    /** How many have been made since the battle began. */
    long made() {
        return made;
    }

    int trails() {
        return trails.size();
    }

    /**
     * @param days    game days since the last call
     * @param snow    how deep it lies, 0..1
     * @param falling how hard it snows, 0..1
     * @param wet     how soaked the ground is, 0..1
     * @param rain    how hard it rains, 0..1
     */
    public void update(float tpf, float days, float snow, float falling, float wet, float rain, Settlements settlements,
                       Iterable<Warband> bands, Fauna fauna, Dogs dogs, Mounts mounts, Carts carts,
                       float focusX, float focusZ, float reach) {
        snowLies = snow;
        this.wet = wet;
        mask = settlements.mask();
        worn += days / WEAR_DAYS * (1f + WASHED * rain);
        clock += tpf;
        sinceUpload += tpf;
        fill += days / FILL_DAYS * (1f + FALLING * falling);
        if (days > 0f) {
            walk(settlements, bands, fauna, dogs, mounts, carts, focusX, focusZ, reach + 25f);
        }
        if (made == 0) {
            return;
        }
        geom.setCullHint(Spatial.CullHint.Never);
        if (material != null) {
            material.setFloat("Snow", snow);
            material.setFloat("Fill", (float) fill);
            material.setFloat("Worn", (float) worn);
            material.setFloat("Wet", wet);
            material.setFloat("Newest", made);
        }
        if (fresh && sinceUpload >= UPLOAD_EVERY) {
            sinceUpload = 0f;
            fresh = false;
            Mesh m = geom.getMesh();
            m.getBuffer(VertexBuffer.Type.Position).updateData(pos);
            m.getBuffer(VertexBuffer.Type.TexCoord).updateData(tex);
            m.getBuffer(VertexBuffer.Type.Color).updateData(look);
        }
    }

    private void walk(Settlements settlements, Iterable<Warband> bands, Fauna fauna, Dogs dogs, Mounts mounts,
                      Carts carts, float fx, float fz, float reach) {
        for (Warband b : bands) {
            if (!b.alive() || Math.abs(b.x() - fx) > reach + 40f || Math.abs(b.z() - fz) > reach + 40f) {
                continue;
            }
            Warband.Captain c = b.captain;
            if (c.alive()) {
                boolean rides = c.mounted();
                step(c, c.seenX(), c.seenZ(), rides ? HOOF : BOOT, rides ? 0.55f : STEP, rides ? 0.17f : 0.13f,
                        rides ? 0.17f : 0.22f, fx, fz, reach);
            }
            for (Warband.Soldier s : b.soldiers()) {
                if (s.alive() && !s.hidden) {
                    step(s, s.x, s.z, BOOT, STEP, 0.13f, 0.22f, fx, fz, reach);
                }
            }
        }
        for (Settlement s : settlements.all()) {
            if (Math.abs(s.x - fx) > reach + 90f || Math.abs(s.z - fz) > reach + 90f) {
                continue;
            }
            for (Settlement.Villager v : s.villagers) {
                if (v.alive()) {
                    step(v, v.x, v.z, BOOT, STEP, 0.12f, 0.20f, fx, fz, reach);
                }
            }
        }
        for (Fauna.Sheep a : fauna.sheep()) {
            step(a, a.x, a.z, a.wolf ? PAW : CLOVEN, a.deer ? 0.5f : 0.36f, a.wolf ? 0.07f : 0.09f, a.deer ? 0.12f : 0.10f, fx, fz, reach);
        }
        if (mounts != null) {
            for (Mounts.Mount m : mounts.all()) {
                if (!m.ridden && !m.gone) {
                    step(m, m.x, m.z, HOOF, 0.55f, 0.17f, 0.17f, fx, fz, reach);
                }
            }
        }
        if (dogs != null) {
            for (Dogs.Dog d : dogs.all()) {
                step(d, d.x, d.z, PAW, 0.34f, 0.07f, 0.09f, fx, fz, reach);
            }
        }
        if (carts != null) {
            for (Carts.Cart c : carts.all()) {
                if (c.seen > 0.5f) {
                    step(c, c.x, c.z, RUT, 0.5f, 0.65f, 0.10f, fx, fz, reach);
                }
            }
        }
        if (clock > FORGET) {
            // Whoever has not been about for a while is let go of.
            for (Iterator<Trail> i = trails.values().iterator(); i.hasNext(); ) {
                Trail t = i.next();
                t.seen += clock;
                if (t.seen > FORGET * 2f) {
                    i.remove();
                }
            }
            clock = 0f;
        }
    }

    /**
     * @param stride from one print to the next
     * @param apart  how far to the side of the middle a foot comes down
     * @param half   half the length of the print
     */
    private void step(Object who, float x, float z, float kind, float stride, float apart, float half,
                      float fx, float fz, float reach) {
        if (Math.abs(x - fx) > reach || Math.abs(z - fz) > reach) {
            return;
        }
        Trail t = trails.get(who);
        if (t == null) {
            t = new Trail();
            t.x = x;
            t.z = z;
            trails.put(who, t);
            return;
        }
        t.seen = 0f;
        float dx = x - t.x, dz = z - t.z, far = (float) Math.sqrt(dx * dx + dz * dz);
        if (far < stride) {
            return;
        }
        if (far > stride * 14f) {
            // Carried there, not walked.
            t.x = x;
            t.z = z;
            return;
        }
        dx /= far;
        dz /= far;
        for (float at = stride; at <= far; at += stride) {
            float px = t.x + dx * stride, pz = t.z + dz * stride;
            t.x = px;
            t.z = pz;
            t.left = !t.left;
            soft = softness(px, pz);
            if (soft < 0f) {
                continue;
            }
            if (kind == RUT) {
                // Both wheels, each a length of rut that meets the last.
                print(px - dz * apart, pz + dx * apart, dx, dz, stride * 0.62f, half, kind);
                print(px + dz * apart, pz - dx * apart, dx, dz, stride * 0.62f, half, kind);
            } else {
                float side = t.left ? apart : -apart;
                print(px - dz * side, pz + dx * side, dx, dz, half, half * (kind == BOOT ? 0.52f : kind == CLOVEN ? 0.72f : 0.85f), kind + (t.left ? 0.25f : 0f));
            }
        }
    }

    private float soft;

    /** How well the ground takes a print: 0 it is in snow, up to 0.9 in earth, below nought not at all. */
    private float softness(float x, float z) {
        if (x < 1f || z < 1f || x > BattleMap.VERTS - 2 || z > BattleMap.VERTS - 2 || map.isWater(Math.round(x), Math.round(z))
                || map.isCrossing(x, z)) {
            return -1f;
        }
        int cx = Math.min(Tracks.SIZE - 1, (int) (x / Tracks.CELL)), cz = Math.min(Tracks.SIZE - 1, (int) (z / Tracks.CELL));
        float wear = map.tracks().wearAt(cx, cz);
        if (snowLies > 0.2f) {
            // Not on a path already beaten to slush.
            return wear < 0.45f ? 0f : -1f;
        }
        if (mask != null && mask.paving(x, z) > 0.3f) {
            return -1f;
        }
        float k = map.terrain(Math.round(x), Math.round(z)) == com.crownandblade.world.WorldMap.Terrain.SAND ? 0.55f + 0.2f * wet
                : Math.max(0.30f * wet, Math.max(0.90f * wet * Math.min(1f, wear * 2.5f), 0.85f * map.marshAt(x, z)));
        if (mask != null) {
            k = Math.max(k, mask.tilled(x, z) * (0.45f + 0.4f * wet));
        }
        return k < 0.15f ? -1f : Math.min(0.9f, k);
    }

    private void print(float x, float z, float dx, float dz, float along, float across, float kind) {
        int v = next * 4;
        next = (next + 1) % MAX;
        made++;
        fresh = true;
        for (int c = 0; c < 4; c++) {
            float u = c == 1 || c == 2 ? 1f : -1f, w = c >= 2 ? 1f : -1f;
            float px = x + dx * along * u - dz * across * w, pz = z + dz * along * u + dx * across * w;
            int p = (v + c) * 3, t = (v + c) * 4;
            pos.put(p, px + VX).put(p + 1, map.elevationAt(px, pz) + VY).put(p + 2, pz + VZ);
            boolean earth = soft > 0f;
            tex.put(t, u).put(t + 1, w).put(t + 2, kind + (earth ? 10f * Math.max(1, Math.round(soft * 10f)) : 0f)).put(t + 3, (float) (earth ? worn : fill));
            look.put(t, dx).put(t + 1, dz).put(t + 2, made).put(t + 3, along / across);
        }
    }
}
