package com.crownandblade.render;

import com.crownandblade.core.GameClock;
import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Fauna;
import com.crownandblade.world.Unit;
import com.crownandblade.world.Warband;
import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.material.RenderState;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.Node;
import com.jme3.scene.VertexBuffer;
import com.jme3.util.BufferUtils;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Birds: flocks feeding in the fields that burst up when an army comes
 * through, wheel about and settle somewhere quieter; and crows, which find
 * every battlefield and circle it until the armies are gone and they can
 * come down among the dead.
 *
 * Scenery, not simulation: nothing here is saved, and the birds move on
 * real time like banners and smoke. What they add is a reading of the land
 * - a cloud of starlings lifting off a hill says someone is marching there
 * before the column is in view, and crows over a valley say where the
 * fighting was.
 */
public final class Birds {

    /** Something closer than this puts a resting flock to flight. */
    private static final float SCARE = 13f;
    private static final float FLY_SPEED = 8.5f;
    private static final float CRUISE = 7.5f;
    private static final float SPAN = 0.42f;
    private static final float BODY = 0.26f;

    private enum State { RESTING, FLYING, CIRCLING, LEAVING }

    private static final class Bird {
        float ox, oz, x, y, z, hx = 1f, hz;
        final float phase, rate;
        float peck;
        /** Ground pose: 0 standing, 1-2 pecking, 3 mid-hop. */
        int pose;
        float poseLeft;

        Bird(Random r) {
            phase = r.nextFloat() * 6.2832f;
            rate = 0.85f + r.nextFloat() * 0.3f;
        }
    }

    private static final class Flock {
        final boolean crows;
        final List<Bird> birds = new ArrayList<>();
        State state = State.RESTING;
        float cx, cz, tx, tz, height, timer, angle;
        float spread = 3f;

        Flock(boolean crows) {
            this.crows = crows;
        }
    }

    /** A flock that took off and how close it was to the listener, for sound. */
    public static final class Rise {
        public final float x, z;
        public final boolean crows;

        Rise(float x, float z, boolean crows) {
            this.x = x;
            this.z = z;
            this.crows = crows;
        }
    }

    private final BattleMap map;
    private final Random rng;
    private final List<Flock> flocks = new ArrayList<>();
    private final List<Rise> rises = new ArrayList<>();
    private final Node node = new Node("birds");
    private final Geometry shadows;
    private final Sprites sprites;
    private final FrameBatch batch;
    private FloatBuffer spos, scol;
    private int capacity;
    private float spawnTimer;
    private float cawTimer = 6f;
    private Flock crowFlock;
    private final Fowl fowl;
    private float focusX, focusZ, night, foul;
    private com.crownandblade.world.Settlements settlements;

    /**
     * Where the player is looking, and what the gulls and ducks go by.
     *
     * @param foul rain or snow coming down, 0..1
     */
    public void setScene(float x, float z, float night, float foul, com.crownandblade.world.Settlements settlements) {
        focusX = x;
        focusZ = z;
        this.night = night;
        this.foul = foul;
        this.settlements = settlements;
    }

    /** What {@link #drainCalls} says was heard. */
    public static final int GULL = Fowl.GULL, DUCK = Fowl.DUCK, EAGLE = Fowl.EAGLE;

    /** Voices of gulls, ducks and eagles since the last call: {who, x, z, how loud}. */
    public List<float[]> drainCalls() {
        return fowl.drainCalls();
    }

    /** Where they broke the water since the last call: {x, z, how hard}. */
    public List<float[]> drainRings() {
        return fowl.drainRings();
    }

    public Birds(Sprites sprites, AssetManager assets, BattleMap map, long seed) {
        this.map = map;
        this.sprites = sprites;
        this.rng = new Random(seed ^ 0xB1AD5L);
        fowl = new Fowl(map, seed);
        // The birds themselves are baked sprites like every other creature;
        // only the soft shadows of birds on the wing are drawn here, on the
        // ground far below them.
        batch = new FrameBatch(sprites, assets, node, "bird-sprites");
        shadows = new Geometry("bird-shadows", new Mesh());
        Material sm = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
        sm.setBoolean("VertexColor", true);
        sm.getAdditionalRenderState().setFaceCullMode(RenderState.FaceCullMode.Off);
        sm.getAdditionalRenderState().setBlendMode(RenderState.BlendMode.Alpha);
        sm.getAdditionalRenderState().setDepthWrite(false);
        shadows.setMaterial(sm);
        shadows.setQueueBucket(RenderQueue.Bucket.Transparent);
        // Every mesh in the scene must have positions from the start: the
        // UI's mouse picking walks the whole scene and builds collision data
        // for each geometry it meets, and an empty mesh makes it throw.
        capacity = 16;
        spos = BufferUtils.createFloatBuffer(capacity * SHADOW_VERTS * 3);
        scol = BufferUtils.createFloatBuffer(capacity * SHADOW_VERTS * 4);
        spos.put(new float[9]).flip();
        scol.put(new float[12]).flip();
        upload(shadows.getMesh(), spos, scol);
        node.attachChild(shadows);
    }

    public Node node() {
        return node;
    }

    /** Flocks that burst into the air since the last call. */
    public List<Rise> drainRises() {
        if (rises.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<Rise> out = new ArrayList<>(rises);
        rises.clear();
        return out;
    }

    /** True when a crow flock wants to be heard; one caw at most every few seconds. */
    public float[] caw(float tpf) {
        cawTimer -= tpf;
        if (crowFlock == null || cawTimer > 0f || crowFlock.state == State.LEAVING) {
            return null;
        }
        // Crows call now and then, not all the time: a voice over the
        // battlefield, not a clock.
        cawTimer = 14f + rng.nextFloat() * 22f;
        return new float[]{crowFlock.cx, crowFlock.cz};
    }

    public int count() {
        int n = 0;
        for (Flock f : flocks) {
            n += f.birds.size();
        }
        return n;
    }

    /**
     * @param bands   every band in the region; their men scare the birds
     * @param corpses the unburied dead, which draw the crows
     */
    public void update(float tpf, List<Warband> bands, List<? extends Unit> corpses, Fauna fauna,
                       GameClock.Season season) {
        tpf = Math.min(tpf, 0.1f);
        int want = season == GameClock.Season.WINTER ? 2
                : season == GameClock.Season.SUMMER ? 7 : 5;
        int field = 0;
        for (Flock f : flocks) {
            if (!f.crows) {
                field++;
            }
        }
        spawnTimer -= tpf;
        if (field < want && spawnTimer <= 0f) {
            spawnTimer = 2f;
            spawnField();
        }
        tendCrows(corpses);
        fowl.tick(tpf);
        fowl.update(tpf, focusX, focusZ, season, night, foul, bands, settlements);
        for (float[] at : fowl.drainRises()) {
            rises.add(new Rise(at[0], at[1], false));
        }

        for (int i = flocks.size() - 1; i >= 0; i--) {
            Flock f = flocks.get(i);
            step(f, tpf, bands, fauna);
            if (f.state == State.LEAVING && outside(f.cx, f.cz)) {
                flocks.remove(i);
                if (f == crowFlock) {
                    crowFlock = null;
                }
            }
        }
        rebuild();
    }

    // ------------------------------------------------------------ behaviour

    private void spawnField() {
        for (int tries = 0; tries < 20; tries++) {
            float x = 15f + rng.nextFloat() * (BattleMap.VERTS - 30f);
            float z = 15f + rng.nextFloat() * (BattleMap.VERTS - 30f);
            if (map.isOpenWater(x, z)) {
                continue;
            }
            Flock f = new Flock(false);
            int n = 6 + rng.nextInt(9);
            for (int k = 0; k < n; k++) {
                f.birds.add(new Bird(rng));
            }
            // New flocks fly in from outside, so nothing pops into view.
            float[] edge = edgePoint();
            f.cx = edge[0];
            f.cz = edge[1];
            f.height = CRUISE;
            f.tx = x;
            f.tz = z;
            f.state = State.FLYING;
            scatter(f, 2.5f);
            flocks.add(f);
            return;
        }
    }

    /** Crows gather where at least a few lie dead together. */
    private void tendCrows(List<? extends Unit> corpses) {
        float[] site = deadest(corpses);
        if (site == null) {
            if (crowFlock != null && crowFlock.state != State.LEAVING) {
                leave(crowFlock);
            }
            return;
        }
        if (crowFlock == null) {
            crowFlock = new Flock(true);
            int n = 5 + Math.min(10, (int) site[2]);
            for (int k = 0; k < n; k++) {
                crowFlock.birds.add(new Bird(rng));
            }
            float[] edge = edgePoint();
            crowFlock.cx = edge[0];
            crowFlock.cz = edge[1];
            crowFlock.height = CRUISE + 2f;
            crowFlock.state = State.FLYING;
            scatter(crowFlock, 3f);
            flocks.add(crowFlock);
        }
        crowFlock.tx = site[0];
        crowFlock.tz = site[1];
    }

    /** Centre and count of the biggest cluster of dead, or null. */
    private static float[] deadest(List<? extends Unit> corpses) {
        if (corpses == null || corpses.size() < 3) {
            return null;
        }
        float[] best = null;
        int bestN = 2;
        // Sampling a few seeds is plenty: battles leave their dead in heaps.
        int stride = Math.max(1, corpses.size() / 12);
        for (int i = 0; i < corpses.size(); i += stride) {
            Unit c = corpses.get(i);
            float sx = 0f, sz = 0f;
            int n = 0;
            for (Unit o : corpses) {
                if (Math.abs(o.x - c.x) < 14f && Math.abs(o.z - c.z) < 14f) {
                    sx += o.x;
                    sz += o.z;
                    n++;
                }
            }
            if (n > bestN) {
                bestN = n;
                best = new float[]{sx / n, sz / n, n};
            }
        }
        return best;
    }

    private void step(Flock f, float tpf, List<Warband> bands, Fauna fauna) {
        f.timer += tpf;
        switch (f.state) {
            case RESTING: {
                float[] threat = threat(f.cx, f.cz, bands, fauna);
                if (threat != null) {
                    takeOff(f, threat);
                } else if (!f.crows && f.timer > 40f + rng.nextFloat() * 400f) {
                    // Now and then a flock moves on of its own accord.
                    takeOff(f, new float[]{f.cx + rng.nextFloat() - 0.5f, f.cz + rng.nextFloat() - 0.5f});
                } else if (f.crows && Math.hypot(f.tx - f.cx, f.tz - f.cz) > 6f) {
                    f.state = State.FLYING;
                    f.timer = 0f;
                }
                break;
            }
            case FLYING: {
                f.height += (CRUISE + (f.crows ? 2f : 0f) - f.height) * Math.min(1f, tpf * 1.5f);
                float dx = f.tx - f.cx, dz = f.tz - f.cz;
                float d = (float) Math.hypot(dx, dz);
                if (d < 2f) {
                    if (f.crows) {
                        f.state = State.CIRCLING;
                        f.timer = 0f;
                    } else {
                        land(f, bands, fauna);
                    }
                    break;
                }
                float v = Math.min(d, FLY_SPEED * tpf);
                f.cx += dx / d * v;
                f.cz += dz / d * v;
                break;
            }
            case CIRCLING: {
                // Crows wheel over the field, lower and lower, and come down
                // once no living man is near.
                f.angle += tpf * 0.45f;
                f.cx += (f.tx + (float) Math.cos(f.angle) * 7f - f.cx) * Math.min(1f, tpf * 1.2f);
                f.cz += (f.tz + (float) Math.sin(f.angle) * 7f - f.cz) * Math.min(1f, tpf * 1.2f);
                boolean quiet = threat(f.tx, f.tz, bands, fauna) == null;
                f.height += ((quiet ? CRUISE - 2f : CRUISE + 3f) - f.height) * Math.min(1f, tpf * 0.6f);
                if (quiet && f.timer > 10f) {
                    f.cx = f.tx;
                    f.cz = f.tz;
                    land(f, bands, fauna);
                }
                break;
            }
            case LEAVING: {
                f.height += (CRUISE + 4f - f.height) * Math.min(1f, tpf);
                float dx = f.tx - f.cx, dz = f.tz - f.cz;
                float d = (float) Math.max(1e-3, Math.hypot(dx, dz));
                f.cx += dx / d * FLY_SPEED * tpf;
                f.cz += dz / d * FLY_SPEED * tpf;
                break;
            }
            default:
                break;
        }
        place(f, tpf);
    }

    private void takeOff(Flock f, float[] from) {
        f.timer = 0f;
        if (f.crows) {
            f.state = State.CIRCLING;
        } else {
            float dx = f.cx - from[0], dz = f.cz - from[1];
            float d = (float) Math.max(1e-3, Math.hypot(dx, dz));
            float far = 45f + rng.nextFloat() * 50f;
            float turn = (rng.nextFloat() - 0.5f) * 1.6f;
            float c = (float) Math.cos(turn), s = (float) Math.sin(turn);
            float ux = (dx / d) * c - (dz / d) * s, uz = (dx / d) * s + (dz / d) * c;
            f.tx = clamp(f.cx + ux * far);
            f.tz = clamp(f.cz + uz * far);
            f.state = State.FLYING;
            if (map.isOpenWater(f.tx, f.tz)) {
                // Nowhere to land that way: leave the region altogether.
                leave(f);
            }
        }
        rises.add(new Rise(f.cx, f.cz, f.crows));
    }

    private void land(Flock f, List<Warband> bands, Fauna fauna) {
        if (map.isOpenWater(f.cx, f.cz) || threat(f.cx, f.cz, bands, fauna) != null) {
            // Still not safe: carry on a bit further.
            f.tx = clamp(f.cx + (rng.nextFloat() - 0.5f) * 60f);
            f.tz = clamp(f.cz + (rng.nextFloat() - 0.5f) * 60f);
            f.state = State.FLYING;
            return;
        }
        f.state = State.RESTING;
        f.timer = 0f;
        scatter(f, f.crows ? 4f : 3f);
    }

    private void leave(Flock f) {
        float[] edge = edgePoint();
        f.tx = edge[0] + (edge[0] - BattleMap.VERTS / 2f) * 0.3f;
        f.tz = edge[1] + (edge[1] - BattleMap.VERTS / 2f) * 0.3f;
        f.state = State.LEAVING;
    }

    private float[] threat(float x, float z, List<Warband> bands, Fauna fauna) {
        for (Warband b : bands) {
            if (!b.alive() || b.captain.distanceTo(x, z) > 60f) {
                continue;
            }
            if (b.captain.distanceTo(x, z) < SCARE) {
                return new float[]{b.captain.x, b.captain.z};
            }
            for (Warband.Soldier s : b.soldiers()) {
                if (s.alive() && Math.abs(s.x - x) < SCARE && Math.abs(s.z - z) < SCARE
                        && Math.hypot(s.x - x, s.z - z) < SCARE) {
                    return new float[]{s.x, s.z};
                }
            }
        }
        if (fauna != null) {
            for (Fauna.Sheep w : fauna.sheep()) {
                if (w.wolf && Math.abs(w.x - x) < SCARE * 0.6f && Math.abs(w.z - z) < SCARE * 0.6f) {
                    return new float[]{w.x, w.z};
                }
            }
        }
        return null;
    }

    private void scatter(Flock f, float radius) {
        f.spread = radius;
        for (Bird b : f.birds) {
            double a = rng.nextFloat() * Math.PI * 2;
            float r = (float) Math.sqrt(rng.nextFloat()) * radius;
            b.ox = (float) Math.cos(a) * r;
            b.oz = (float) Math.sin(a) * r;
        }
    }

    /** Each bird's own position about the flock's centre. */
    private void place(Flock f, float tpf) {
        boolean down = f.state == State.RESTING;
        float t = f.timer;
        for (Bird b : f.birds) {
            float wx, wz, wy;
            if (down) {
                // Hopping and pecking: a short skip now and then.
                b.peck -= tpf;
                b.poseLeft -= tpf;
                if (b.poseLeft <= 0f) {
                    b.pose = 0;
                }
                if (b.peck <= 0f) {
                    b.peck = 0.6f + rng.nextFloat() * 2.5f;
                    // Mostly pecking where it stands, sometimes a hop on.
                    boolean hop = rng.nextFloat() < 0.35f;
                    b.pose = hop ? 3 : 1 + rng.nextInt(2);
                    b.poseLeft = hop ? 0.15f : 0.35f + rng.nextFloat() * 0.4f;
                    if (!hop) {
                        // Facing changes as it picks about.
                        double turn = rng.nextFloat() * Math.PI * 2;
                        b.hx = (float) Math.cos(turn);
                        b.hz = (float) Math.sin(turn);
                    }
                    b.ox += (rng.nextFloat() - 0.5f) * 0.5f;
                    b.oz += (rng.nextFloat() - 0.5f) * 0.5f;
                    float r = (float) Math.hypot(b.ox, b.oz);
                    if (r > f.spread) {
                        b.ox *= f.spread / r;
                        b.oz *= f.spread / r;
                    }
                }
                wx = f.cx + b.ox;
                wz = f.cz + b.oz;
                wy = map.elevationAt(wx, wz) + 0.12f;
            } else {
                // A loose, restless cloud: each bird swings about its slot.
                float sw = 1.1f;
                wx = f.cx + b.ox * 0.8f + (float) Math.sin(t * 1.3f * b.rate + b.phase) * sw;
                wz = f.cz + b.oz * 0.8f + (float) Math.cos(t * 1.1f * b.rate + b.phase * 1.7f) * sw;
                float ground = map.elevationAt(wx, wz);
                float climb = Math.min(1f, (f.timer + b.phase * 0.05f) * 1.4f);
                wy = Math.max(ground + 0.12f, Math.max(0f, ground) + f.height * climb
                        + (float) Math.sin(t * 0.9f + b.phase) * 0.7f);
            }
            float mx = wx - b.x, mz = wz - b.z;
            float m = (float) Math.hypot(mx, mz);
            if (m > 1e-3f && !down) {
                b.hx += (mx / m - b.hx) * Math.min(1f, tpf * 6f);
                b.hz += (mz / m - b.hz) * Math.min(1f, tpf * 6f);
            }
            b.x = wx;
            b.y = wy;
            b.z = wz;
        }
    }

    // ------------------------------------------------------------- drawing

    /** A shadow is a little fan of triangles, dark at the centre, clear at the rim. */
    private static final int SHADOW_SEGMENTS = 8;
    private static final int SHADOW_VERTS = SHADOW_SEGMENTS * 3;
    private static final float BIRD_SIZE = 1.1f;
    private static final com.jme3.math.ColorRGBA PLAIN = com.jme3.math.ColorRGBA.White;

    private void rebuild() {
        batch.clear();
        int flyingCount = fowl.flying();
        for (Flock f : flocks) {
            if (f.state != State.RESTING) {
                flyingCount += f.birds.size();
            }
        }
        if (flyingCount + 1 > capacity) {
            capacity = Math.max(flyingCount + 1, capacity * 2);
            spos = BufferUtils.createFloatBuffer(capacity * SHADOW_VERTS * 3);
            scol = BufferUtils.createFloatBuffer(capacity * SHADOW_VERTS * 4);
        }
        spos.clear();
        scol.clear();
        // Always at least one (invisible) triangle, for the same picking reason.
        spos.put(new float[9]);
        scol.put(new float[12]);
        float flyY = (float) com.crownandblade.render.bake.Animals.BIRD_FLY_Y * BIRD_SIZE;
        for (Flock f : flocks) {
            boolean flying = f.state != State.RESTING;
            for (Bird bird : f.birds) {
                int dir = Unit.direction(bird.hx, bird.hz);
                if (flying) {
                    // Flap, then sail for a moment with the wings level.
                    boolean glide = Math.sin(f.timer * 0.7f + bird.phase) > 0.55;
                    float beat = glide ? 0f : f.timer * 13f * bird.rate + bird.phase * 3f;
                    batch.add(sprites.bird(f.crows, true, dir, beat), bird.x, bird.y - flyY, bird.z,
                            BIRD_SIZE, PLAIN, 0.3f);
                    shadow(bird.x, bird.y, bird.z, f.crows ? 0.32f : 0.26f);
                } else {
                    batch.add(sprites.bird(f.crows, false, dir, bird.pose), bird.x, bird.y - 0.12f, bird.z,
                            BIRD_SIZE, PLAIN, 0.3f);
                }
            }
        }
        fowl.draw(sprites, batch, this::shadow);
        spos.flip();
        scol.flip();
        upload(shadows.getMesh(), spos, scol);
        shadows.updateModelBound();
        batch.flush();
    }

    private void shadow(float x, float y, float z, float rad) {
        float gy = Math.max(map.elevationAt(x, z), 0f) + 0.06f;
        float a = Math.max(0f, 0.30f - (y - gy) * 0.022f);
        for (int k = 0; k < SHADOW_SEGMENTS; k++) {
            double a0 = k * Math.PI * 2 / SHADOW_SEGMENTS, a1 = (k + 1) * Math.PI * 2 / SHADOW_SEGMENTS;
            spos.put(x).put(gy).put(z);
            spos.put(x + (float) Math.cos(a0) * rad).put(gy).put(z + (float) Math.sin(a0) * rad * 0.8f);
            spos.put(x + (float) Math.cos(a1) * rad).put(gy).put(z + (float) Math.sin(a1) * rad * 0.8f);
            scol.put(0f).put(0f).put(0f).put(a);
            scol.put(0f).put(0f).put(0f).put(0f);
            scol.put(0f).put(0f).put(0f).put(0f);
        }
    }

    private static void upload(Mesh m, FloatBuffer p, FloatBuffer c) {
        VertexBuffer pb = m.getBuffer(VertexBuffer.Type.Position);
        if (pb == null || pb.getData() != p) {
            m.setBuffer(VertexBuffer.Type.Position, 3, p);
            m.setBuffer(VertexBuffer.Type.Color, 4, c);
        } else {
            pb.updateData(p);
            m.getBuffer(VertexBuffer.Type.Color).updateData(c);
        }
        m.updateCounts();
        m.updateBound();
    }

    // -------------------------------------------------------------- helpers

    private float[] edgePoint() {
        float max = BattleMap.VERTS;
        float t = rng.nextFloat() * max;
        switch (rng.nextInt(4)) {
            case 0:
                return new float[]{t, -8f};
            case 1:
                return new float[]{t, max + 8f};
            case 2:
                return new float[]{-8f, t};
            default:
                return new float[]{max + 8f, t};
        }
    }

    private static boolean outside(float x, float z) {
        return x < -6f || z < -6f || x > BattleMap.VERTS + 6f || z > BattleMap.VERTS + 6f;
    }

    private static float clamp(float v) {
        return Math.max(10f, Math.min(BattleMap.VERTS - 10f, v));
    }
}
