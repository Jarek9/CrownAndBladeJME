package com.crownandblade.render;

import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.math.Vector2f;
import com.jme3.post.Filter;
import com.jme3.renderer.RenderManager;
import com.jme3.renderer.ViewPort;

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
    }

    @Override
    protected boolean isRequiresDepthTexture() {
        return true;
    }

    @Override
    protected void initFilter(AssetManager manager, RenderManager renderManager, ViewPort vp, int w, int h) {
        material = new Material(manager, "MatDefs/Post/Diorama.j3md");
        resolution.set(w, h);
        // The blur is measured in pixels of a 720-line screen.
        maxBlur = 2.2f * h / 720f;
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

    public void setStrength(float strength) {
        this.strength = strength;
    }

    /** Warmth of the light, -1 cold .. 1 warm, and the colour saturation. */
    public void setGrade(float warmth, float saturation) {
        this.warmth = warmth;
        this.saturation = saturation;
    }
}
