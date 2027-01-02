package com.crownandblade.render;

import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.jme3.math.Vector4f;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;

/**
 * One of everything the Timber shader can be made into, drawn while the
 * loading screen is still up. A graphics card compiles a shader when it is
 * first drawn with, which takes it from a tenth of a second to a whole one:
 * better there than in the middle of the game.
 */
public final class Primer {

    private final Node node = new Node("primer");

    public Primer(AssetManager assets) {
        for (int k = 0; k < 11; k++) {
            boolean afloat = k >= 7 && k < 10;
            Material m = BridgeMesh.timber(assets, afloat);
            if (k > 0 && k < 7 || k == 8 || k == 10) {
                m.setBoolean("Turning", true);
            }
            if (k >= 2 && k <= 4) {
                m.setVector3("Livery", new Vector3f(0.3f, 0.3f, 0.3f));
            }
            if (k == 3 || k == 5 || k == 10) {
                m.setVector2("Fade", new Vector2f(0.5f, 0f));
            }
            if (k == 4) {
                m.setBoolean("Sway", true);
                m.clearParam("Livery");
            }
            if (k == 10) {
                // Grass.
                m.setBoolean("Sway", true);
            }
            if (k == 6) {
                m.setBoolean("Hull", true);
            }
            if (k == 9) {
                m.setVector4("Vanes", new Vector4f());
            }
            Geometry g = BridgeMesh.unpicked("primer", m);
            g.setCullHint(Spatial.CullHint.Never);
            if (afloat) {
                g.setQueueBucket(RenderQueue.Bucket.Transparent);
            }
            node.attachChild(g);
        }
    }

    public Node node() {
        return node;
    }
}
