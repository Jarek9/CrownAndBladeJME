package com.crownandblade.ui;

import com.crownandblade.core.I18n;
import com.crownandblade.world.Settlement;
import com.crownandblade.world.Unit;
import com.crownandblade.world.Warband;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.scene.shape.Quad;
import com.simsilica.lemur.GuiGlobals;
import com.simsilica.lemur.HAlignment;
import com.simsilica.lemur.Label;
import java.util.HashMap;
import java.util.Map;

/**
 * The balance of a fight, at the top of the screen while the player's band
 * is in one: a bar split in the two sides' colours by how many men each
 * still has standing, the names and the counts at its ends. It answers the
 * one question a player has in the middle of a melee - are we winning? -
 * without counting heads on the field.
 *
 * The other side is whoever the player's men are actually fighting: the
 * band most of them have engaged, or the village whose militia they face.
 * The bar lingers a few seconds after the last blow, so the end of a fight
 * reads too, and slides to its new share rather than jumping.
 */
public final class ForceBar {

    private static final float LINGER = 3.5f;

    private final Node node = new Node("force-bar");
    private final Geometry back, ours, theirs, notch;
    private final Material oursMat, theirsMat;
    private final Label left, right;
    private final float width, height, cx, y;
    private float shown = 0.5f;
    private float visibleFor;

    public ForceBar(Node parent, float screenWidth, float y, float fontSize) {
        this.width = Math.round(fontSize * 18f);
        this.height = Math.max(8f, Math.round(fontSize * 0.55f));
        this.cx = screenWidth * 0.5f;
        this.y = y;
        back = quad("force-back", width + 2f * UiStyle.px(2f), height + 2f * UiStyle.px(2f), new ColorRGBA(0.06f, 0.05f, 0.04f, 0.85f));
        back.setLocalTranslation(cx - width * 0.5f - UiStyle.px(2f), y - height - UiStyle.px(2f), 0f);
        oursMat = GuiGlobals.getInstance().createMaterial(ColorRGBA.Blue, false).getMaterial();
        theirsMat = GuiGlobals.getInstance().createMaterial(ColorRGBA.Red, false).getMaterial();
        ours = new Geometry("force-ours", new Quad(1f, height));
        ours.setMaterial(oursMat);
        theirs = new Geometry("force-theirs", new Quad(1f, height));
        theirs.setMaterial(theirsMat);
        notch = quad("force-notch", UiStyle.px(2f), height + 2f * UiStyle.px(3f), new ColorRGBA(0.96f, 0.90f, 0.70f, 0.95f));
        for (Geometry g : new Geometry[] {back, ours, theirs, notch}) {
            g.setQueueBucket(RenderQueue.Bucket.Gui);
            node.attachChild(g);
        }
        ours.setLocalTranslation(cx - width * 0.5f, y - height, 1f);
        left = label(fontSize);
        right = label(fontSize);
        node.attachChild(left);
        node.attachChild(right);
        node.setCullHint(Spatial.CullHint.Always);
        parent.attachChild(node);
    }

    private static Geometry quad(String name, float w, float h, ColorRGBA colour) {
        Geometry g = new Geometry(name, new Quad(w, h));
        Material m = GuiGlobals.getInstance().createMaterial(colour, false).getMaterial();
        m.getAdditionalRenderState().setBlendMode(com.jme3.material.RenderState.BlendMode.Alpha);
        g.setMaterial(m);
        return g;
    }

    private static Label label(float fontSize) {
        Label l = new Label("");
        Type.set(l, fontSize * 0.9f);
        l.setColor(new ColorRGBA(1f, 0.96f, 0.86f, 1f));
        l.setShadowColor(new ColorRGBA(0f, 0f, 0f, 0.8f));
        l.setBackground(null);
        return l;
    }

    /**
     * Each frame: works out who the band is fighting and shows the balance.
     *
     * @param band the player's band, or null
     */
    public void update(float tpf, Warband band) {
        Side foe = band == null || !band.alive() ? null : foeOf(band);
        if (foe != null) {
            visibleFor = LINGER;
            int mine = standing(band);
            int theirs = foe.standing();
            float share = mine + theirs == 0 ? 0.5f : mine / (float) (mine + theirs);
            shown += (share - shown) * Math.min(1f, tpf * 4f);
            show(band.faction.colour(), foe.colour, I18n.get("hud.you") + "  " + mine,
                    theirs + "  " + foe.name);
            lastFoe = foe;
        } else if (visibleFor > 0f && lastFoe != null && band != null) {
            // The fight is over: show how it ended for a moment, then go.
            visibleFor -= tpf;
            int mine = standing(band);
            int theirs = lastFoe.standing();
            float share = mine + theirs == 0 ? 0.5f : mine / (float) (mine + theirs);
            shown += (share - shown) * Math.min(1f, tpf * 4f);
            show(band.faction.colour(), lastFoe.colour, I18n.get("hud.you") + "  " + mine,
                    theirs + "  " + lastFoe.name);
        }
        node.setCullHint(visibleFor > 0f ? Spatial.CullHint.Inherit : Spatial.CullHint.Always);
    }

    private Side lastFoe;

    private void show(ColorRGBA a, ColorRGBA b, String leftText, String rightText) {
        float split = Math.max(0f, Math.min(1f, shown)) * width;
        ours.setLocalScale(Math.max(0.001f, split), 1f, 1f);
        theirs.setLocalScale(Math.max(0.001f, width - split), 1f, 1f);
        theirs.setLocalTranslation(cx - width * 0.5f + split, y - height, 1f);
        notch.setLocalTranslation(cx - width * 0.5f + split - UiStyle.px(2f) * 0.5f, y - height - UiStyle.px(3f), 2f);
        oursMat.setColor("Color", a);
        theirsMat.setColor("Color", b);
        if (!leftText.equals(left.getText())) {
            left.setText(leftText);
        }
        if (!rightText.equals(right.getText())) {
            right.setText(rightText);
        }
        float lw = left.getPreferredSize().x;
        float th = left.getPreferredSize().y;
        left.setLocalTranslation(cx - width * 0.5f - UiStyle.px(10f) - lw, y + th * 0.5f - height * 0.5f, 3f);
        right.setLocalTranslation(cx + width * 0.5f + UiStyle.px(10f), y + th * 0.5f - height * 0.5f, 3f);
    }

    /** Men still on their feet in a band: the captain and the soldiers who have not run. */
    private static int standing(Warband b) {
        int n = b.captain.alive() ? 1 : 0;
        for (Warband.Soldier s : b.soldiers()) {
            if (s.alive() && !s.deserted) {
                n++;
            }
        }
        return n;
    }

    /** The other side of a fight. */
    private static final class Side {
        final Warband band;
        final Settlement village;
        final String name;
        final ColorRGBA colour;

        Side(Warband band) {
            this.band = band;
            this.village = null;
            this.name = band.captain.name.isEmpty() ? I18n.get(band.faction.key()) : band.captain.name;
            this.colour = band.faction.colour();
        }

        Side(Settlement village) {
            this.band = null;
            this.village = village;
            this.name = village.name;
            this.colour = village.owner.colour();
        }

        int standing() {
            if (band != null) {
                return ForceBar.standing(band);
            }
            int n = 0;
            for (Settlement.Villager v : village.villagers) {
                if (v.alive() && v.militia) {
                    n++;
                }
            }
            return n;
        }
    }

    /** The band or village most of the player's men are fighting now, or null. */
    private static Side foeOf(Warband band) {
        Map<Object, Integer> votes = new HashMap<>();
        tally(votes, band.captain);
        for (Warband.Soldier s : band.soldiers()) {
            if (s.alive() && !s.deserted) {
                tally(votes, s);
            }
        }
        Object best = null;
        int most = 0;
        for (Map.Entry<Object, Integer> e : votes.entrySet()) {
            if (e.getValue() > most) {
                most = e.getValue();
                best = e.getKey();
            }
        }
        if (best instanceof Warband) {
            return new Side((Warband) best);
        }
        if (best instanceof Settlement) {
            return new Side((Settlement) best);
        }
        return null;
    }

    private static void tally(Map<Object, Integer> votes, Unit u) {
        Unit t = u.alive() ? u.target : null;
        if (t == null || !t.alive()) {
            return;
        }
        Object side = null;
        if (t instanceof Warband.Soldier) {
            side = ((Warband.Soldier) t).band;
        } else if (t instanceof Warband.Captain) {
            side = ((Warband.Captain) t).band;
        } else if (t instanceof Settlement.Villager) {
            side = ((Settlement.Villager) t).home;
        }
        if (side != null) {
            votes.merge(side, 1, Integer::sum);
        }
    }
}
