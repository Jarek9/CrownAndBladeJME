package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Matrix4f;
import com.jme3.math.Vector3f;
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
import com.jme3.texture.image.ColorSpace;
import com.jme3.util.BufferUtils;
import java.nio.ByteBuffer;

/**
 * What stands by the water or floats on it, seen in the water.
 *
 * The world is looked at from below, along the lines in which sight is
 * thrown back by a level surface. As the view is parallel those lines are the
 * same for water at any height, so one picture serves the sea, the lakes and
 * every reach of a river: where a line leaves the water says what is seen
 * there. With the colour goes how high the thing is, so that what lies lower
 * than the water does not show in it. The blending is in Shaders/Terrain.frag.
 */
public final class Reflections implements SceneProcessor {

    /** From so far up nothing of it could be made out. */
    private static final float FARTHEST = 170f;
    /** How much more than the view is drawn, for water higher or lower than its middle. */
    private static final float SPARE = 9f;
    private static final int LEVELS = 512;

    private final int across;
    private final Camera below;
    private final Texture2D seen;
    private final Sieve sieve;
    private final Material ground;
    private final Matrix4f from = new Matrix4f();
    private RenderManager manager;
    private ViewPort view;
    private boolean ready;
    private float grain = 1f;
    /** The view it was last drawn for. */
    private float atX, atZ, atHigh = 1f;
    private int turn;

    /** @param across how many dots wide the picture is */
    public Reflections(RenderManager manager, Node world, Material ground, BattleMap map, int across) {
        this.across = across;
        int down = across * 5 / 8;
        below = new Camera(across, down);
        seen = new Texture2D(across, down, Image.Format.RGBA16F);
        sieve = new Sieve("Mirror", map);
        this.manager = manager;
        this.ground = ground;
        seen.setMagFilter(Texture.MagFilter.Bilinear);
        seen.setMinFilter(Texture.MinFilter.BilinearNoMipMaps);
        seen.setWrap(Texture.WrapMode.EdgeClamp);
        FrameBuffer into = new FrameBuffer(across, down, 1);
        into.setDepthTarget(FrameBuffer.FrameBufferTarget.newTarget(Image.Format.Depth24));
        into.addColorTarget(FrameBuffer.FrameBufferTarget.newTarget(seen));
        below.setParallelProjection(true);
        view = manager.createPreView("reflections", below);
        view.setClearFlags(true, true, false);
        // Where there is nothing it is far below any water.
        view.setBackgroundColor(new ColorRGBA(0f, 0f, 0f, -1000f));
        view.setOutputFrameBuffer(into);
        view.attachScene(world);
        view.addProcessor(this);
        if (ground.getParam("LevelMap") == null) {
            ground.setTexture("LevelMap", levels(map));
        }
    }

    /** How high the water stands over each spot, in sixteen bits; on dry land the ground itself. */
    private static Texture2D levels(BattleMap map) {
        ByteBuffer bytes = BufferUtils.createByteBuffer(LEVELS * LEVELS * 8);
        float scale = (BattleMap.VERTS - 1) / (float) LEVELS;
        for (int y = 0; y < LEVELS; y++) {
            for (int x = 0; x < LEVELS; x++) {
                float px = (x + 0.5f) * scale, pz = (y + 0.5f) * scale;
                bytes.putShort(com.jme3.math.FastMath.convertFloatToHalf(Math.max(map.groundAt(px, pz), map.waterLevelAt(px, pz))));
                bytes.putShort((short) 0).putShort((short) 0).putShort((short) 0);
            }
        }
        bytes.flip();
        Texture2D t = new Texture2D(new Image(Image.Format.RGBA16F, LEVELS, LEVELS, bytes, ColorSpace.Linear));
        t.setMinFilter(Texture.MinFilter.BilinearNoMipMaps);
        t.setMagFilter(Texture.MagFilter.Bilinear);
        t.setWrap(Texture.WrapMode.EdgeClamp);
        return t;
    }

    /**
     * @param eye  the camera of the picture, and the spot on the ground it looks at
     * @param wide half the width of the view, {@code high} half its height
     */
    public void update(Camera eye, float x, float y, float z, float wide, float high, boolean wanted) {
        show(eye, x, y, z, wide, high, wanted && high < FARTHEST && watery(x, z, wide, high));
    }

    /** The same, whether there is water in view or not. */
    public void show(Camera eye, float x, float y, float z, float wide, float high, boolean on) {
        view.setEnabled(on);
        if (!on) {
            if (ground.getParam("MirrorMap") != null) {
                ground.clearParam("MirrorMap");
            }
            return;
        }
        boolean rests = ++turn % 2 == 0 && Math.abs(x - atX) + Math.abs(z - atZ) < high * 0.03f && Math.abs(high / atHigh - 1f) < 0.03f && ground.getParam("MirrorMap") != null;
        view.setEnabled(!rests);
        if (rests) {
            // Every other frame, in turn with the shadows: on moving water nobody can tell.
            return;
        }
        atX = x;
        atZ = z;
        atHigh = high;
        Vector3f way = eye.getDirection();
        below.setLocation(new Vector3f(x, y, z));
        below.lookAtDirection(new Vector3f(way.x, -way.y, way.z), Vector3f.UNIT_Y);
        float tall = high * 1.07f + SPARE, broad = wide * 1.07f;
        below.setFrustum(-1500f, 1500f, -broad, broad, tall, -tall);
        below.update();
        grain = 2f * wide / across;
        from.set(below.getViewProjectionMatrix());
        ground.setTexture("MirrorMap", seen);
        ground.setMatrix4("MirrorView", from);
        // Fainter from high up, and gone before it is left out.
        ground.setFloat("Mirror", 1f - Math.max(0f, Math.min(1f, (high - 110f) / (FARTHEST - 110f))));
    }

    /** Whether there is water anywhere in view: asked square by square, for the view lies across the map. */
    private boolean watery(float x, float z, float wide, float high) {
        int n = 14;
        float deep = high * 1.585f + 6f, a1 = (wide + 3f) / n * 0.70710678f, b1 = deep / n * 0.70710678f, half = a1 + b1;
        for (int i = -n; i <= n; i++) {
            for (int j = -n; j <= n; j++) {
                float px = x + a1 * i + b1 * j, pz = z - a1 * i + b1 * j;
                if (sieve.watery(px - half * 0.5f, pz - half * 0.5f, px + half * 0.5f, pz + half * 0.5f)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** For tests: how many things there were, and how many were drawn. */
    public int[] drawn() {
        return new int[]{sieve.came, sieve.passed};
    }

    public void stop() {
        if (view != null) {
            view.clearProcessors();
            view.clearScenes();
            manager.removePreView(view);
            view = null;
            if (ground.getParam("MirrorMap") != null) {
                ground.clearParam("MirrorMap");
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
        manager.setForcedTechnique("Mirror");
    }

    @Override
    public void postQueue(RenderQueue rq) {
        sieve.sift(rq, grain);
        // Flames are kept for after everything else, when this is over: here they are drawn with the rest.
        rq.renderQueue(RenderQueue.Bucket.Translucent, manager, below, true);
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
