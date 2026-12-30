package com.crownandblade.ui;

import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.material.RenderState;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.shape.Quad;
import com.jme3.texture.Image;
import com.jme3.texture.Texture;
import com.jme3.texture.Texture2D;
import com.jme3.texture.image.ColorSpace;
import com.jme3.util.BufferUtils;
import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.util.Random;

/**
 * The title screen's backdrop: a painted dusk over the hills ({@link Dusk}),
 * mist in the valleys and clouds drifting slowly across it all.
 *
 * Painted once at start-up in code, like everything else in the game, so it
 * costs nothing on disk and comes out a little different every time.
 */
public final class TitleBackdrop {

    private final Node node = new Node("title-backdrop");
    private final Geometry[] clouds = new Geometry[2];
    private final Geometry scene;
    /** Mist lying in the valleys between the ranges, drifting; a shader, not a picture. */
    private final Geometry mist;
    private final Material mistMat;
    private final float width, height;
    private float time;

    public TitleBackdrop(AssetManager assets, float width, float height, long seed) {
        this.width = width;
        this.height = height;
        int w = Math.max(320, Math.round(width)), h = Math.max(180, Math.round(height));
        Texture2D[] painted = painted(w, h, seed);
        scene = quad(assets, "backdrop", width, height, painted[0], false);
        scene.setLocalTranslation(0f, 0f, -20f);
        node.attachChild(scene);
        for (int i = 0; i < 2; i++) {
            clouds[i] = quad(assets, "clouds-" + i, width, height * 0.55f, painted[1], true);
            clouds[i].setLocalTranslation(i * width, height * 0.45f, -19f);
            node.attachChild(clouds[i]);
        }
        mistMat = new Material(assets, "MatDefs/Gui/TitleMist.j3md");
        mistMat.setFloat("Time", 0f);
        mistMat.setFloat("Aspect", width / height);
        // Lit by the dusk: warm, and thin enough that the pines show through.
        mistMat.setColor("Tint", new com.jme3.math.ColorRGBA(0.97f, 0.76f, 0.68f, 0.40f));
        mist = new Geometry("title-mist", new Quad(width, height * 0.40f));
        mist.setMaterial(mistMat);
        mist.setQueueBucket(RenderQueue.Bucket.Gui);
        mist.setLocalTranslation(0f, height * 0.10f, -19.5f);
        node.attachChild(mist);
    }

    private static Texture2D[] kept;
    private static String keptOf = "";

    /** The evening and its clouds; those of the last seed are kept, for the screens that share them follow one another. */
    private static synchronized Texture2D[] painted(int w, int h, long seed) {
        String of = w + "x" + h + ":" + seed;
        if (!of.equals(keptOf)) {
            Random r = new Random(seed);
            // Clouds are soft: half as many pixels do.
            kept = new Texture2D[]{texture(Dusk.paint(w, h, r)), texture(Dusk.clouds(w / 2, Math.round(h * 0.275f), r))};
            keptOf = of;
        }
        return kept;
    }

    public Node node() {
        return node;
    }

    /** Clouds drift and the view breathes very slowly, so the screen is never still. */
    public void update(float tpf) {
        time += tpf;
        mistMat.setFloat("Time", time);
        float drift = (time * width * 0.008f) % width;
        clouds[0].setLocalTranslation(-drift, height * 0.45f, -19f);
        clouds[1].setLocalTranslation(width - drift, height * 0.45f, -19f);
        float zoom = 1.0f + 0.025f * (0.5f - 0.5f * (float) Math.cos(time * 0.05f));
        scene.setLocalScale(zoom, zoom, 1f);
        scene.setLocalTranslation(-(zoom - 1f) * width * 0.5f, -(zoom - 1f) * height * 0.35f, -20f);
    }

    // -------------------------------------------------------------- helpers

    static Texture2D texture(BufferedImage img) {
        int w = img.getWidth(), h = img.getHeight();
        ByteBuffer b = BufferUtils.createByteBuffer(w * h * 4);
        int[] row = new int[w];
        for (int y = h - 1; y >= 0; y--) {
            img.getRGB(0, y, w, 1, row, 0, w);
            for (int c : row) {
                b.put((byte) (c >> 16)).put((byte) (c >> 8)).put((byte) c).put((byte) (c >>> 24));
            }
        }
        b.flip();
        // Painted in screen colours: tell the renderer so, or a gamma-correct
        // framebuffer lifts every dark tone into a washed-out pastel.
        Texture2D t = new Texture2D(new Image(Image.Format.RGBA8, w, h, b, ColorSpace.sRGB));
        t.setMagFilter(Texture.MagFilter.Bilinear);
        t.setMinFilter(Texture.MinFilter.BilinearNoMipMaps);
        t.setWrap(Texture.WrapMode.EdgeClamp);
        return t;
    }

    private static Geometry quad(AssetManager assets, String name, float w, float h, Texture2D t, boolean blend) {
        Geometry g = new Geometry(name, new Quad(w, h));
        Material m = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
        m.setTexture("ColorMap", t);
        if (blend) {
            m.getAdditionalRenderState().setBlendMode(RenderState.BlendMode.Alpha);
        }
        g.setMaterial(m);
        g.setQueueBucket(RenderQueue.Bucket.Gui);
        return g;
    }
}
