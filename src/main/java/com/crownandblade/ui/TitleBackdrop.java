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
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.util.Random;

/**
 * The title screen's backdrop: a painted dusk over the hills, a castle on a
 * far ridge with its windows lit, ranges fading into the haze behind, pines
 * black against the sky in front - and clouds drifting slowly across it all.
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
        Random r = new Random(seed);
        scene = quad(assets, "backdrop", width, height, texture(paintScene(w, h, r)), false);
        scene.setLocalTranslation(0f, 0f, -20f);
        node.attachChild(scene);
        Texture2D cloudTex = texture(paintClouds(w, Math.round(h * 0.55f), r));
        for (int i = 0; i < 2; i++) {
            clouds[i] = quad(assets, "clouds-" + i, width, height * 0.55f, cloudTex, true);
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

    // ----------------------------------------------------------- painting

    private static BufferedImage paintScene(int w, int h, Random r) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);

        // Sky: night above, dusk at the horizon.
        float horizon = h * 0.62f;
        g.setPaint(new GradientPaint(0, 0, new Color(16, 18, 44), 0, horizon * 0.55f, new Color(70, 44, 82)));
        g.fillRect(0, 0, w, Math.round(horizon * 0.55f) + 1);
        g.setPaint(new GradientPaint(0, horizon * 0.55f, new Color(70, 44, 82), 0, horizon, new Color(236, 142, 72)));
        g.fillRect(0, Math.round(horizon * 0.55f), w, Math.round(horizon * 0.45f) + 1);
        g.setColor(new Color(236, 142, 72));
        g.fillRect(0, Math.round(horizon), w, h);
        // Stars, thinning toward the glow.
        for (int i = 0; i < w * h / 900; i++) {
            int x = r.nextInt(w), y = r.nextInt(Math.round(horizon * 0.45f));
            int a = (int) (60 + r.nextInt(150) * (1f - y / (horizon * 0.45f)));
            g.setColor(new Color(255, 250, 235, Math.max(0, Math.min(255, a))));
            g.fillRect(x, y, 1, 1);
        }
        // The sun, gone just below the hills, and its glow.
        float sx = w * (0.62f + r.nextFloat() * 0.12f);
        g.setPaint(new RadialGradientPaint(sx, horizon, w * 0.45f, new float[]{0f, 0.12f, 1f},
                new Color[]{new Color(255, 236, 170, 235), new Color(255, 190, 110, 140), new Color(255, 150, 80, 0)}));
        g.fillRect(0, 0, w, h);

        // Ranges, far to near, each darker and less hazed than the last.
        Color[] tones = {new Color(196, 120, 112), new Color(136, 82, 104), new Color(84, 52, 82), new Color(42, 28, 48)};
        float[] bases = {horizon - h * 0.07f, horizon - h * 0.01f, horizon + h * 0.08f, horizon + h * 0.2f};
        float[] amps = {h * 0.20f, h * 0.15f, h * 0.10f, h * 0.07f};
        float[] freq = {3.4f, 4.6f, 5.5f, 4.0f};
        int castleLayer = 2;
        float castleX = w * (0.2f + r.nextFloat() * 0.12f);
        for (int layer = 0; layer < 4; layer++) {
            long salt = r.nextLong();
            Polygon p = new Polygon();
            p.addPoint(0, h);
            float castleY = 0;
            for (int x = 0; x <= w; x += 2) {
                float t = x / (float) w;
                float y = bases[layer] - amps[layer] * ridge(t * freq[layer], salt);
                if (layer == castleLayer) {
                    // The castle stands on a broad, level hilltop - a mesa
                    // with sloping shoulders - not balanced on a peak.
                    float flatTop = bases[layer] - amps[layer] * ridge(castleX / w * freq[layer], salt) - h * 0.06f;
                    float half = h * 0.11f, shoulder = h * 0.16f;
                    float d = Math.abs(x - castleX);
                    if (d < half) {
                        y = flatTop;
                    } else if (d < half + shoulder) {
                        float k = (d - half) / shoulder;
                        k = k * k * (3 - 2 * k);
                        y = flatTop + (y - flatTop) * k;
                    }
                }
                if (layer == castleLayer && Math.abs(x - castleX) < 2) {
                    castleY = y;
                }
                p.addPoint(x, Math.round(y));
            }
            p.addPoint(w, h);
            g.setColor(tones[layer]);
            g.fillPolygon(p);
            // Haze over the foot of each range.
            // Only in a band along the foot: below it the range is solid.
            java.awt.Shape clip = g.getClip();
            g.setClip(p);
            float hz0 = bases[layer] - amps[layer] * 0.4f, hz1 = bases[layer] + h * 0.05f;
            g.setPaint(new GradientPaint(0, hz0, new Color(255, 180, 140, 0),
                    0, hz1, new Color(255, 170, 130, layer < 3 ? 80 : 25)));
            g.fillRect(0, Math.round(hz0), w, Math.round(hz1 - hz0));
            g.setPaint(new GradientPaint(0, hz1, new Color(255, 170, 130, layer < 3 ? 80 : 25),
                    0, hz1 + h * 0.06f, new Color(255, 170, 130, 0)));
            g.fillRect(0, Math.round(hz1), w, Math.round(h * 0.06f) + 1);
            g.setClip(clip);
            if (layer == castleLayer) {
                castle(g, castleX, castleY, h, tones[layer].darker(), r);
            }
            if (layer == 3) {
                pines(g, w, h, p, r);
            }
        }
        // A few birds going home.
        g.setColor(new Color(30, 20, 30, 200));
        for (int i = 0; i < 6; i++) {
            float bx = w * (0.5f + r.nextFloat() * 0.3f), by = h * (0.18f + r.nextFloat() * 0.15f);
            float s = 2f + r.nextFloat() * 2f;
            g.drawLine(Math.round(bx - s), Math.round(by - s * 0.5f), Math.round(bx), Math.round(by));
            g.drawLine(Math.round(bx), Math.round(by), Math.round(bx + s), Math.round(by - s * 0.5f));
        }
        // Darker at the top, where the title stands, and at the very bottom.
        g.setPaint(new GradientPaint(0, 0, new Color(0, 0, 0, 90), 0, h * 0.35f, new Color(0, 0, 0, 0)));
        g.fillRect(0, 0, w, h);
        g.setPaint(new GradientPaint(0, h * 0.8f, new Color(0, 0, 0, 0), 0, h, new Color(0, 0, 0, 140)));
        g.fillRect(0, 0, w, h);
        g.dispose();
        return img;
    }

    private static void castle(Graphics2D g, float cx, float groundY, int h, Color c, Random r) {
        float u = h * 0.0075f;
        g.setColor(c);
        // Footings: the walls go down into the hill, on a broad plinth of
        // rock, so the whole stands square on its hilltop.
        Polygon plinth = new Polygon();
        plinth.addPoint(Math.round(cx - 13 * u), Math.round(groundY + 3 * u));
        plinth.addPoint(Math.round(cx + 13 * u), Math.round(groundY + 3 * u));
        plinth.addPoint(Math.round(cx + 11.5f * u), Math.round(groundY - 0.5f * u));
        plinth.addPoint(Math.round(cx - 11.5f * u), Math.round(groundY - 0.5f * u));
        g.fillPolygon(plinth);
        // Curtain wall, keep and towers.
        rect(g, cx - 9 * u, groundY - 5 * u, 18 * u, 6 * u);
        rect(g, cx - 3 * u, groundY - 12 * u, 6 * u, 13 * u);
        rect(g, cx - 11 * u, groundY - 8 * u, 4 * u, 9 * u);
        rect(g, cx + 7 * u, groundY - 8 * u, 4 * u, 9 * u);
        // Crenels.
        for (float x = cx - 9 * u; x < cx + 9 * u; x += 2 * u) {
            rect(g, x, groundY - 6 * u, u, u);
        }
        for (float x = cx - 3 * u; x < cx + 3 * u; x += 2 * u) {
            rect(g, x, groundY - 13 * u, u, u);
        }
        // Conical roofs on the towers.
        for (float tx : new float[]{cx - 9 * u, cx + 9 * u}) {
            Polygon roof = new Polygon();
            roof.addPoint(Math.round(tx - 2.6f * u), Math.round(groundY - 8 * u));
            roof.addPoint(Math.round(tx + 2.6f * u), Math.round(groundY - 8 * u));
            roof.addPoint(Math.round(tx), Math.round(groundY - 13 * u));
            g.fillPolygon(roof);
        }
        // A banner on the keep.
        g.drawLine(Math.round(cx), Math.round(groundY - 13 * u), Math.round(cx), Math.round(groundY - 18 * u));
        g.setColor(new Color(170, 30, 30));
        Polygon flag = new Polygon();
        flag.addPoint(Math.round(cx), Math.round(groundY - 18 * u));
        flag.addPoint(Math.round(cx + 4 * u), Math.round(groundY - 17 * u));
        flag.addPoint(Math.round(cx), Math.round(groundY - 16 * u));
        g.fillPolygon(flag);
        // Lit windows.
        g.setColor(new Color(255, 210, 120));
        for (int i = 0; i < 5; i++) {
            float wx = cx + (r.nextFloat() - 0.5f) * 16 * u, wy = groundY - (2 + r.nextFloat() * 8) * u;
            if (Math.abs(wx - cx) > 3 * u && wy < groundY - 5.5 * u) {
                continue;
            }
            rect(g, wx, wy, Math.max(1, u * 0.6f), Math.max(1, u * 0.9f));
        }
    }

    private static void pines(Graphics2D g, int w, int h, Polygon ridge, Random r) {
        g.setColor(new Color(22, 14, 26));
        for (int i = 0; i < 26; i++) {
            float x = r.nextFloat() * w;
            int idx = Math.min(ridge.npoints - 2, 1 + Math.round(x / 2f));
            float y = ridge.ypoints[idx] + 2;
            float th = h * (0.05f + r.nextFloat() * 0.06f), tw = th * 0.35f;
            for (int tier = 0; tier < 4; tier++) {
                float ty = y - th * tier / 4f;
                float ww = tw * (1f - tier * 0.2f);
                Polygon p = new Polygon();
                p.addPoint(Math.round(x - ww), Math.round(ty));
                p.addPoint(Math.round(x + ww), Math.round(ty));
                p.addPoint(Math.round(x), Math.round(ty - th * 0.45f));
                g.fillPolygon(p);
            }
        }
    }

    private static BufferedImage paintClouds(int w, int h, Random r) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        for (int i = 0; i < 9; i++) {
            float cx = r.nextFloat() * w, cy = h * (0.35f + r.nextFloat() * 0.55f);
            float cw = w * (0.14f + r.nextFloat() * 0.18f), ch = cw * (0.07f + r.nextFloat() * 0.05f);
            for (int k = 0; k < 7; k++) {
                float ox = (r.nextFloat() - 0.5f) * cw, oy = (r.nextFloat() - 0.5f) * ch * 0.6f;
                float rw = cw * (0.3f + r.nextFloat() * 0.4f), rh = ch * (0.6f + r.nextFloat() * 0.5f);
                // Lit from below by the sunset: warm under, cool above.
                for (int wrap = -1; wrap <= 1; wrap++) {
                    float x = cx + ox + wrap * w;
                    g.setPaint(new GradientPaint(0, cy + oy - rh / 2, new Color(120, 90, 140, 40),
                            0, cy + oy + rh / 2, new Color(255, 170, 120, 85)));
                    g.fill(new Ellipse2D.Float(x - rw / 2, cy + oy - rh / 2, rw, rh));
                }
            }
        }
        g.dispose();
        return img;
    }

    /** A ridgeline: a few octaves of smooth noise, 0..1. */
    private static float ridge(float x, long salt) {
        float s = 0f, a = 0.55f;
        for (int o = 0; o < 5; o++) {
            s += a * smoothNoise(x, salt + o * 7919L);
            x *= 2.1f;
            a *= 0.5f;
        }
        return s;
    }

    private static float smoothNoise(float x, long salt) {
        int i = (int) Math.floor(x);
        float f = x - i;
        float u = f * f * (3 - 2 * f);
        return hash(i, salt) * (1 - u) + hash(i + 1, salt) * u;
    }

    private static float hash(int i, long salt) {
        long h = i * 0x9E3779B97F4A7C15L + salt;
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        return ((h >>> 11) & 0xFFFFFF) / (float) 0xFFFFFF;
    }

    private static void rect(Graphics2D g, float x, float y, float w, float h) {
        g.fillRect(Math.round(x), Math.round(y), Math.max(1, Math.round(w)), Math.max(1, Math.round(h)));
    }

    // -------------------------------------------------------------- helpers

    static Texture2D texture(BufferedImage img) {
        int w = img.getWidth(), h = img.getHeight();
        ByteBuffer b = BufferUtils.createByteBuffer(w * h * 4);
        for (int y = h - 1; y >= 0; y--) {
            for (int x = 0; x < w; x++) {
                int c = img.getRGB(x, y);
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
