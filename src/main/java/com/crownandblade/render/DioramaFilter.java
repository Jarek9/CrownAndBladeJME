package com.crownandblade.render;

import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.jme3.math.Vector4f;
import com.jme3.post.Filter;
import com.jme3.renderer.Camera;
import com.jme3.renderer.RenderManager;
import com.jme3.renderer.ViewPort;
import com.jme3.shader.VarType;

/**
 * The finishing pass over the battle view: a tilt-shift softening of the
 * near and far ground round a crisp middle, so the land reads as a model on
 * a table, and a light colour grade. See {@code Shaders/Post/Diorama.frag}.
 */
public final class DioramaFilter extends Filter {

    private Material material;
    private float focusDistance = 1200f;
    private float focusSpan = 150f;
    private float strength = 1f;
    private float warmth = 0.5f;
    private float saturation = 1.06f;
    private float maxBlur = 3f;
    private final Vector2f resolution = new Vector2f(1280, 720);

    public DioramaFilter() {
        super("Diorama");
        for (int k = 0; k < MAX_HEAT; k++) {
            heat[k] = new Vector4f();
        }
    }

    @Override
    protected boolean isRequiresDepthTexture() {
        return true;
    }

    @Override
    protected void initFilter(AssetManager manager, RenderManager renderManager, ViewPort vp, int w, int h) {
        material = new Material(manager, "MatDefs/Post/Diorama.j3md");
        resolution.set(w, h);
        camera = vp.getCamera();
        // The blur is measured in pixels of a 720-line screen.
        maxBlur = 2.2f * h / 720f;
    }

    // ---------------------------------------------------------------- heat

    /** Most columns of hot air drawn at once; the shader's array is this long. */
    private static final int MAX_HEAT = 8;

    private Camera camera;
    private Flames flames;
    private final Vector4f[] heat = new Vector4f[MAX_HEAT];
    private final Vector3f world = new Vector3f(), screen = new Vector3f();

    /** The fires whose hot air makes the picture tremble. */
    public void setFlames(Flames flames) {
        this.flames = flames;
    }

    /**
     * Before each frame: finds the strongest fires in view and hands the
     * shader where they are on the screen. Done here, not when the fires are
     * drawn, because the camera has its final place for the frame only now.
     */
    @Override
    protected void preFrame(float tpf) {
        int n = 0;
        if (flames != null && camera != null) {
            float[] h = flames.heats();
            float high = camera.getFrustumTop() - camera.getFrustumBottom();
            float aspect = resolution.x / resolution.y;
            for (int k = 0; k < flames.heatCount(); k++) {
                int o = k * Flames.HEAT_STRIDE;
                world.set(h[o], h[o + 1], h[o + 2]);
                camera.getScreenCoordinates(world, screen);
                float u = screen.x / camera.getWidth(), v = screen.y / camera.getHeight();
                float radius = h[o + 3] / high;
                // Off the screen, or so small that nothing could be seen to move.
                if (radius * resolution.y < 5f || u < -radius * 2f / aspect || u > 1f + radius * 2f / aspect
                        || v < -radius * 3.2f || v > 1f + radius) {
                    continue;
                }
                float weight = radius * h[o + 4];
                // Kept sorted, strongest first; the weakest falls off the end.
                int at = n;
                while (at > 0 && heat[at - 1].z * heat[at - 1].w < weight) {
                    at--;
                }
                if (at >= MAX_HEAT) {
                    continue;
                }
                Vector4f slot = n < MAX_HEAT ? heat[n++] : heat[MAX_HEAT - 1];
                for (int j = n - 1; j > at; j--) {
                    heat[j] = heat[j - 1];
                }
                heat[at] = slot.set(u, v, radius, h[o + 4]);
            }
        }
        if (n > 0) {
            material.setParam("Heat", VarType.Vector4Array, heat);
            material.setInt("HeatCount", MAX_HEAT);
            for (int k = n; k < MAX_HEAT; k++) {
                heat[k].set(-9f, -9f, 1f, 0f);
            }
            material.setFloat("Time", flames.time());
        } else if (material.getParam("HeatCount") != null) {
            // Without fires the shader is built without the shimmer at all.
            material.clearParam("Heat");
            material.clearParam("HeatCount");
            material.clearParam("Time");
        }
    }

    @Override
    protected Material getMaterial() {
        material.setFloat("FocusDistance", focusDistance);
        material.setFloat("FocusSpan", focusSpan);
        material.setFloat("Strength", strength);
        material.setFloat("Warmth", warmth);
        material.setFloat("Saturation", saturation);
        material.setFloat("MaxBlur", maxBlur);
        material.setVector2("Resolution", resolution);
        material.setFloat("Flash", flash);
        material.setVector3("Light", light);
        material.setFloat("Night", night);
        return material;
    }

    /**
     * @param distance depth of the ground at the middle of the view, along the camera
     * @param span     depth over which the picture goes from sharp to soft
     */
    public void setFocus(float distance, float span) {
        focusDistance = distance;
        focusSpan = span;
    }

    private final Vector3f light = new Vector3f(1f, 1f, 1f);
    private float night;

    /** The light of the hour over the whole picture, and how far into the night it is; see Daylight. */
    public void setLight(Vector3f light, float night) {
        this.light.set(light);
        this.night = night;
    }

    private float flash;

    /** Lightning over the land: 0 none .. 1. */
    public void setFlash(float flash) {
        this.flash = flash;
    }

    public void setStrength(float strength) {
        this.strength = strength;
    }

    /** Warmth of the light, -1 cold .. 1 warm, and the colour saturation. */
    public void setGrade(float warmth, float saturation) {
        this.warmth = warmth;
        this.saturation = saturation;
    }
}
