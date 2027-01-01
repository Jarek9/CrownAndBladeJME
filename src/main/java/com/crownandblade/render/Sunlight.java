package com.crownandblade.render;

import com.crownandblade.render.bake.View;
import com.jme3.material.Material;
import com.jme3.math.Matrix4f;
import com.jme3.math.Vector3f;
import com.jme3.math.Vector4f;
import com.jme3.post.SceneProcessor;
import com.jme3.profile.AppProfiler;
import com.jme3.renderer.Camera;
import com.jme3.renderer.RenderManager;
import com.jme3.renderer.ViewPort;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Node;
import com.jme3.texture.FrameBuffer;
import com.jme3.texture.Image;
import com.jme3.texture.Texture;
import com.jme3.texture.Texture2D;

/**
 * The shadows of everything that stands or goes about, as the sun throws them.
 *
 * Before the picture is drawn the world is looked at once from the sun, and
 * how far off each thing is from there is kept (Shaders/Cast.frag). Whatever
 * lies behind something else, seen so, is in its shade: the ground and all
 * that is made of the Timber material ask that for every dot of theirs
 * (Shaders/Shaded.glsllib).
 */
public final class Sunlight implements SceneProcessor {

    /** How high what throws a shadow may stand over the middle of the view, and how deep the ground go under it. */
    private static final float HIGH = 16f, DEEP = 9f, LONGER = 1.4f;

    /** Dots along a side of what the sun sees. */
    private final int size;
    private final Camera sun;
    private final Texture2D depth;
    private final Sieve sieve = new Sieve("Cast", null);
    private final Material ground;
    private RenderManager manager;
    private ViewPort view;
    private boolean ready, on;
    private float dark, grain = 1f;
    /** Half the height of the view above which it is drawn every other frame; the view it was last drawn for. */
    private static final float RESTING = 40f;
    private float atX, atZ, atHigh = 1f;
    private int turn;
    private final Vector4f how = new Vector4f();
    private final Matrix4f from = new Matrix4f();

    /** @param finest how many dots a side; -Dshadows.size goes before it */
    public Sunlight(RenderManager manager, Node world, Material ground, int finest) {
        size = Math.max(512, Math.min(8192, Integer.getInteger("shadows.size", finest)));
        sun = new Camera(size, size);
        depth = new Texture2D(size, size, Image.Format.Depth24);
        this.manager = manager;
        this.ground = ground;
        depth.setMagFilter(Texture.MagFilter.Nearest);
        depth.setMinFilter(Texture.MinFilter.NearestNoMipMaps);
        depth.setWrap(Texture.WrapMode.EdgeClamp);
        FrameBuffer seen = new FrameBuffer(size, size, 1);
        seen.setDepthTarget(FrameBuffer.FrameBufferTarget.newTarget(depth));
        // Nothing is painted, but some drivers want somewhere to paint.
        seen.addColorTarget(FrameBuffer.FrameBufferTarget.newTarget(new Texture2D(size, size, Image.Format.RGBA8)));
        sun.setParallelProjection(true);
        view = manager.createPreView("sunlight", sun);
        view.setClearFlags(true, true, false);
        view.setOutputFrameBuffer(seen);
        view.attachScene(world);
        view.addProcessor(this);
    }

    /**
     * Turns the sun to where it stands and to what is in view.
     *
     * @param falls how shadows fall; see Daylight.sun
     * @param wide  half the width of the view, {@code high} half its height
     */
    public void update(Vector4f falls, float x, float y, float z, float wide, float high, boolean wanted) {
        dark = falls.z;
        on = wanted && dark > 0.02f;
        view.setEnabled(on);
        if (!on) {
            how.set(0f, 0f, 0f, 0f);
            BridgeMesh.sunlit(null, null, null);
            if (ground.getParam("ShadeMap") != null) {
                ground.clearParam("ShadeMap");
            }
            return;
        }
        boolean rests = high > RESTING && ++turn % 2 == 1 && Math.abs(x - atX) + Math.abs(z - atZ) < high * 0.03f && Math.abs(high / atHigh - 1f) < 0.03f
                && ground.getParam("ShadeMap") != null;
        view.setEnabled(!rests);
        if (rests) {
            // From some way off the last one does for two frames: it knows itself where it was seen from.
            BridgeMesh.sunlit(depth, from, how);
            return;
        }
        atX = x;
        atZ = z;
        atHigh = high;
        // What a unit of height throws along the ground.
        float[] cast = Windmills.thrown(falls);
        // Drawn out a little: most of a shadow falls behind what throws it, where it is not seen.
        cast[0] *= LONGER;
        cast[1] *= LONGER;
        Vector3f way = new Vector3f(cast[0], -1f, cast[1]).normalizeLocal();
        Vector3f away = new Vector3f(-0.70710678f, 0f, -0.70710678f), left = away.cross(way).normalizeLocal(), up = way.cross(left).normalizeLocal();
        sun.setAxes(left, up, way);
        // All that can be seen, and what may throw a shadow into it.
        float w = wide * 1.07f + 8f, d = high * 1.585f * 1.07f + 12f, reach = (float) Math.hypot(cast[0], cast[1]) * HIGH;
        float l0 = Float.MAX_VALUE, l1 = -Float.MAX_VALUE, u0 = Float.MAX_VALUE, u1 = -Float.MAX_VALUE, n0 = Float.MAX_VALUE, n1 = -Float.MAX_VALUE;
        for (int i = 0; i < 8; i++) {
            float a = (i & 1) == 0 ? -w : w, b = (i & 2) == 0 ? -d : d, h = (i & 4) == 0 ? -DEEP : HIGH;
            float px = 0.70710678f * a + 0.70710678f * b, pz = -0.70710678f * a + 0.70710678f * b;
            float l = left.x * px + left.y * h + left.z * pz, u = up.x * px + up.y * h + up.z * pz, n = way.x * px + way.y * h + way.z * pz;
            l0 = Math.min(l0, l);
            l1 = Math.max(l1, l);
            u0 = Math.min(u0, u);
            u1 = Math.max(u1, u);
            n0 = Math.min(n0, n);
            n1 = Math.max(n1, n);
        }
        float halfL = (l1 - l0) * 0.5f, halfU = (u1 - u0) * 0.5f, dot = Math.max(halfL, halfU) * 2f / size;
        grain = dot;
        // In whole dots, or the edges would crawl as the view moves.
        Vector3f at = new Vector3f(x, y, z);
        float al = (float) Math.floor((at.dot(left) + (l0 + l1) * 0.5f) / dot) * dot, au = (float) Math.floor((at.dot(up) + (u0 + u1) * 0.5f) / dot) * dot, an = at.dot(way);
        sun.setLocation(left.mult(al).addLocal(up.mult(au)).addLocal(way.mult(an)));
        float far = Math.max(Math.abs(n0), Math.abs(n1)) + reach + 60f;
        sun.setFrustum(-far, far, -halfL, halfL, halfU, -halfU);
        sun.update();
        from.set(sun.getViewProjectionMatrix());
        how.set(dark, 1f / size, Math.max(0.055f, dot * 1.6f), (0.03f + dot * 1.2f) / far);
        BridgeMesh.sunlit(depth, from, how);
        ground.setTexture("ShadeMap", depth);
        ground.setMatrix4("ShadeView", from);
        ground.setVector4("ShadeHow", how);
    }

    /** For tests: how many things there were, and how many were drawn. */
    public int[] drawn() {
        return new int[]{sieve.came, sieve.passed};
    }

    public void stop() {
        BridgeMesh.sunlit(null, null, null);
        if (view != null) {
            view.clearProcessors();
            view.clearScenes();
            manager.removePreView(view);
            view = null;
            if (ground.getParam("ShadeMap") != null) {
                ground.clearParam("ShadeMap");
            }
        }
    }

    // ------------------------------------------------------------ the looking

    @Override
    public void initialize(RenderManager rm, ViewPort vp) {
        manager = rm;
        ready = true;
    }

    @Override
    public void reshape(ViewPort vp, int w, int h) {
    }

    @Override
    public boolean isInitialized() {
        return ready;
    }

    @Override
    public void preFrame(float tpf) {
        // Whatever has no such technique is not drawn at all.
        manager.setForcedTechnique("Cast");
    }

    @Override
    public void postQueue(RenderQueue rq) {
        sieve.sift(rq, grain);
    }

    @Override
    public void postFrame(FrameBuffer out) {
        manager.setForcedTechnique(null);
    }

    @Override
    public void cleanup() {
        ready = false;
    }

    @Override
    public void setProfiler(AppProfiler profiler) {
    }
}
