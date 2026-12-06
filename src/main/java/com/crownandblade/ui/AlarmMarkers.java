package com.crownandblade.ui;

import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Faction;
import com.crownandblade.world.Settlement;
import com.jme3.material.Material;
import com.jme3.material.RenderState.BlendMode;
import com.jme3.math.ColorRGBA;
import com.jme3.math.FastMath;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;
import com.jme3.renderer.Camera;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.scene.shape.Quad;
import com.jme3.texture.Texture2D;
import com.simsilica.lemur.GuiGlobals;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.GeneralPath;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Where a village of the player's is ringing its bell out of sight: a bell
 * on a disc in the village's colours at the edge of the screen, on the line
 * from the middle of the view toward it, with a point showing the way. It
 * swings in time with nothing in particular, enough to catch the eye. A
 * click on it takes the camera there.
 */
final class AlarmMarkers {

    /** Most markers shown at once. */
    private static final int MAX = 4;

    private final Node root = new Node("alarm-markers");
    private final float width, height, size;
    private final List<Node> pool = new ArrayList<>();
    private final List<Material> discs = new ArrayList<>();
    private final List<Geometry> bells = new ArrayList<>();
    private final List<Settlement> shown = new ArrayList<>();
    private static Texture2D discTexture, pointTexture;

    AlarmMarkers(Node parent, float width, float height, float fontSize) {
        this.width = width;
        this.height = height;
        this.size = Math.round(fontSize * 2.4f);
        if (discTexture == null) {
            discTexture = TitleBackdrop.texture(disc());
            pointTexture = TitleBackdrop.texture(point());
        }
        for (int i = 0; i < MAX; i++) {
            Node m = new Node("alarm-marker");
            Geometry point = quad("alarm-point", size * 1.9f, pointTexture, ColorRGBA.White, 0f);
            m.attachChild(point);
            Material discMat = GuiGlobals.getInstance().createMaterial(ColorRGBA.White, false).getMaterial();
            discMat.setTexture("ColorMap", discTexture);
            discMat.getAdditionalRenderState().setBlendMode(BlendMode.Alpha);
            Geometry disc = new Geometry("alarm-disc", new Quad(size, size));
            disc.setMaterial(discMat);
            disc.setLocalTranslation(-size * 0.5f, -size * 0.5f, 0.1f);
            m.attachChild(disc);
            Geometry bell = quad("alarm-bell", size * 0.62f, StatIcons.texture(StatIcons.Icon.BELL),
                    ColorRGBA.White, 0.2f);
            m.attachChild(bell);
            m.setCullHint(Spatial.CullHint.Always);
            root.attachChild(m);
            pool.add(m);
            discs.add(discMat);
            bells.add(bell);
        }
        parent.attachChild(root);
    }

    private static Geometry quad(String name, float side, Texture2D tex, ColorRGBA colour, float z) {
        Material mat = GuiGlobals.getInstance().createMaterial(colour, false).getMaterial();
        mat.setTexture("ColorMap", tex);
        mat.getAdditionalRenderState().setBlendMode(BlendMode.Alpha);
        Geometry g = new Geometry(name, new Quad(side, side));
        g.setMaterial(mat);
        // Centred on the marker's origin; turned about its middle each frame.
        g.setLocalTranslation(-side * 0.5f, -side * 0.5f, z);
        return g;
    }

    /**
     * Shows a marker for each ringing village of the player's that is off
     * the screen.
     *
     * @param low lowest screen y a marker may sit at (above the dock)
     * @param high highest screen y (under the top bar)
     */
    void update(Camera cam, BattleMap map, Collection<Settlement> ringing, float time, float low, float high) {
        shown.clear();
        int used = 0;
        float margin = size * 0.75f;
        float cx = width * 0.5f, cy = (low + high) * 0.5f;
        Vector3f at = new Vector3f();
        for (Settlement s : ringing) {
            if (used >= MAX || s.owner != Faction.PLAYER) {
                continue;
            }
            at.set(s.x, Math.max(0f, map.elevationAt(s.x, s.z)) + 3f, s.z);
            Vector3f sp = cam.getScreenCoordinates(at);
            boolean behind = sp.z > 1f || sp.z < 0f;
            float dx = sp.x - cx, dy = sp.y - cy;
            if (behind) {
                dx = -dx;
                dy = -dy;
            } else if (sp.x > margin && sp.x < width - margin && sp.y > low + margin && sp.y < high - margin) {
                continue;
            }
            // Out along the line from the middle until it meets the frame.
            float hw = cx - margin, hh = (high - low) * 0.5f - margin;
            float k = Math.min(Math.abs(dx) < 1e-3f ? Float.MAX_VALUE : hw / Math.abs(dx),
                    Math.abs(dy) < 1e-3f ? Float.MAX_VALUE : hh / Math.abs(dy));
            float x = cx + dx * k, y = cy + dy * k;
            Node m = pool.get(used);
            m.setLocalTranslation(Math.round(x), Math.round(y), 13f);
            // The point turns to face the village; the bell swings.
            float angle = FastMath.atan2(dy, dx);
            Geometry point = (Geometry) m.getChild("alarm-point");
            point.setLocalRotation(new Quaternion().fromAngleAxis(angle, Vector3f.UNIT_Z));
            float half = size * 0.95f;
            float c = FastMath.cos(angle), sn = FastMath.sin(angle);
            point.setLocalTranslation(-half * c + half * sn, -half * sn - half * c, 0f);
            Geometry bell = bells.get(used);
            float swing = 0.35f * FastMath.sin(time * 9f + used);
            float b = size * 0.31f;
            bell.setLocalRotation(new Quaternion().fromAngleAxis(swing, Vector3f.UNIT_Z));
            float bc = FastMath.cos(swing), bs = FastMath.sin(swing);
            bell.setLocalTranslation(-b * bc + b * bs, -b * bs - b * bc, 0.2f);
            ColorRGBA own = s.owner.colour();
            float pulse = 0.85f + 0.15f * FastMath.sin(time * 6f);
            discs.get(used).setColor("Color", new ColorRGBA(own.r * pulse, own.g * pulse, own.b * pulse, 0.95f));
            m.setCullHint(Spatial.CullHint.Inherit);
            shown.add(s);
            used++;
        }
        for (int i = used; i < MAX; i++) {
            pool.get(i).setCullHint(Spatial.CullHint.Always);
        }
    }

    /** The village whose marker is under the cursor, or null. */
    Settlement hit(float x, float y) {
        for (int i = 0; i < shown.size(); i++) {
            Vector3f p = pool.get(i).getLocalTranslation();
            if (Math.abs(x - p.x) < size * 0.6f && Math.abs(y - p.y) < size * 0.6f) {
                return shown.get(i);
            }
        }
        return null;
    }

    void hide() {
        shown.clear();
        for (Node m : pool) {
            m.setCullHint(Spatial.CullHint.Always);
        }
    }

    /** A round shield-like disc: dark rim, the face left white to take the village colour. */
    private static BufferedImage disc() {
        int n = 64;
        BufferedImage img = new BufferedImage(n, n, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new java.awt.Color(25, 18, 12, 235));
        g.fillOval(1, 1, n - 2, n - 2);
        g.setColor(new java.awt.Color(255, 255, 255, 255));
        g.fillOval(6, 6, n - 12, n - 12);
        g.setColor(new java.awt.Color(255, 230, 160, 200));
        g.setStroke(new java.awt.BasicStroke(2f));
        g.drawOval(5, 5, n - 10, n - 10);
        g.dispose();
        return img;
    }

    /** A wedge pointing right, toward +x, to be turned. */
    private static BufferedImage point() {
        int n = 64;
        BufferedImage img = new BufferedImage(n, n, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        GeneralPath p = new GeneralPath();
        p.moveTo(n - 2, n * 0.5f);
        p.lineTo(n * 0.62f, n * 0.30f);
        p.lineTo(n * 0.62f, n * 0.70f);
        p.closePath();
        g.setColor(new java.awt.Color(25, 18, 12, 235));
        g.fill(p);
        g.setColor(new java.awt.Color(255, 220, 140, 255));
        g.setStroke(new java.awt.BasicStroke(1.5f));
        g.draw(p);
        g.dispose();
        return img;
    }
}
