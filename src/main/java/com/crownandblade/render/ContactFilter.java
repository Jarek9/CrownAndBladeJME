package com.crownandblade.render;

import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.math.Vector2f;
import com.jme3.post.Filter;
import com.jme3.renderer.Camera;
import com.jme3.renderer.RenderManager;
import com.jme3.renderer.ViewPort;

/**
 * Shade where things meet: ambient occlusion worked out from the depth of
 * the finished scene (Shaders/Post/Contact.frag).
 *
 * jMonkeyEngine's own SSAOFilter needs every material to draw its normals in
 * a pass of its own, which billboards have none of, and corrects for a
 * perspective this camera does not have.
 */
public final class ContactFilter extends Filter {

    private Material material;
    private Camera camera;
    private int height;
    private float strength = 0.75f;

    public ContactFilter() {
        super("Contact");
    }

    @Override
    protected boolean isRequiresDepthTexture() {
        return true;
    }

    @Override
    protected void initFilter(AssetManager manager, RenderManager renderManager, ViewPort vp, int w, int h) {
        material = new Material(manager, "MatDefs/Post/Contact.j3md");
        material.setVector2("Resolution", new Vector2f(w, h));
        camera = vp.getCamera();
        height = h;
    }

    @Override
    protected void preFrame(float tpf) {
        float high = Math.max(1e-3f, camera.getFrustumTop() - camera.getFrustumBottom());
        material.setFloat("Scale", height / high);
        material.setFloat("Strength", strength);
    }

    @Override
    protected Material getMaterial() {
        return material;
    }

    /** 0 none .. 1: how dark the deepest corner gets. */
    public void setStrength(float strength) {
        this.strength = strength;
    }
}
