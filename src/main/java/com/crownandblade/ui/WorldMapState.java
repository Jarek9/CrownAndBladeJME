package com.crownandblade.ui;

import com.crownandblade.audio.Sfx;
import com.crownandblade.audio.Soundtrack;
import com.crownandblade.core.Campaign;
import com.crownandblade.core.I18n;
import com.crownandblade.core.ScreenManager;
import com.crownandblade.world.WorldMap;
import com.jme3.app.Application;
import com.jme3.app.SimpleApplication;
import com.jme3.app.state.BaseAppState;
import com.jme3.input.InputManager;
import com.jme3.input.KeyInput;
import com.jme3.input.MouseInput;
import com.jme3.input.controls.ActionListener;
import com.jme3.input.controls.KeyTrigger;
import com.jme3.input.controls.MouseButtonTrigger;
import com.jme3.material.Material;
import com.jme3.material.RenderState.BlendMode;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial.CullHint;
import com.jme3.scene.shape.Quad;
import com.jme3.texture.Image;
import com.jme3.texture.Texture;
import com.jme3.texture.Texture2D;
import com.jme3.texture.image.ColorSpace;
import com.jme3.util.BufferUtils;
import com.simsilica.lemur.Button;
import com.simsilica.lemur.Container;
import com.simsilica.lemur.Insets3f;
import com.simsilica.lemur.Label;

/**
 * World map screen: pick the region to play next.
 *
 * The map is one textured quad. Region state is baked into that texture, so
 * conquering a region is a texture rebuild rather than a scene graph edit - at
 * 192x192 pixels that is far below a frame's budget.
 *
 * Mouse handling deliberately does not go through Lemur: the map is not a grid
 * of controls but a single surface, and turning 36 regions into 36 pickable
 * panels would cost more than the arithmetic it replaces.
 */
public class WorldMapState extends BaseAppState {

    private static final String IN_CLICK = "cnb-map-click";
    private static final String IN_CONQUER = "cnb-map-conquer";

    private final Campaign campaign;

    private WorldMap map;
    private Node ui;
    private Geometry mapGeom, highlight;
    private Material mapMat, highlightMat;
    private Label header, status;

    private float width, height, fontSize;
    private float mapX, mapY, mapSize, cell;
    private int hovered = -1;

    private final ActionListener input = new ActionListener() {
        @Override
        public void onAction(String name, boolean pressed, float tpf) {
            if (!pressed) {
                return;
            }
            if (march != null) {
                // A second click skips the march and goes straight in.
                if (IN_CLICK.equals(name)) {
                    march.time = MARCH_SECONDS;
                }
                return;
            }
            if (hovered < 0) {
                return;
            }
            if (IN_CLICK.equals(name)) {
                onSelect(hovered);
            } else if (IN_CONQUER.equals(name)) {
                onConquerForTesting(hovered);
            }
        }
    };

    public WorldMapState(Campaign campaign) {
        this(campaign, -1);
    }

    /**
     * @param landed the region just won, whose banner is planted on the
     *     chart as the map opens; -1 for none
     */
    public WorldMapState(Campaign campaign, int landed) {
        this.campaign = campaign;
        this.landed = landed >= 0 && campaign.isConquered(landed) ? landed : -1;
    }

    // -------------------------------------------------------------- landing

    /*
     * Back from a won region, the map opens with the region's banner still
     * in the air: it drops onto the chart, lands with a drum stroke and a
     * puff of dust, and only then is the map the player's to choose from.
     */
    private int landed;
    private RegionCard card;
    private Geometry landFlag, landDust;
    private Material dustMat;
    private float landTime;
    private boolean landThud;
    private static final float LAND_DELAY = 0.45f, LAND_FALL = 0.55f, LAND_SETTLE = 0.5f;

    private void startLanding() {
        int chart = Math.max(256, Math.min(2048, Math.round(mapSize)));
        int px = Math.max(16, Math.round(cell * 2f));
        landFlag = new Geometry("land-flag", new Quad(cell, cell));
        Material m = new Material(getApplication().getAssetManager(), "Common/MatDefs/Misc/Unshaded.j3md");
        m.setTexture("ColorMap", TitleBackdrop.texture(WorldMapArt.bannerImage(px, chart * 2)));
        m.getAdditionalRenderState().setBlendMode(BlendMode.Alpha);
        landFlag.setMaterial(m);
        landFlag.setCullHint(CullHint.Always);
        ui.attachChild(landFlag);
        landDust = new Geometry("land-dust", new Quad(1f, 1f));
        dustMat = new Material(getApplication().getAssetManager(), "Common/MatDefs/Misc/Unshaded.j3md");
        dustMat.setTexture("ColorMap", TitleBackdrop.texture(dust()));
        dustMat.getAdditionalRenderState().setBlendMode(BlendMode.Alpha);
        landDust.setMaterial(dustMat);
        landDust.setCullHint(CullHint.Always);
        ui.attachChild(landDust);
        setStatus(I18n.get("map.conquered", Campaign.label(landed)));
    }

    /** @return true while the banner is still coming down */
    private boolean stepLanding(float tpf) {
        if (landFlag == null) {
            return false;
        }
        // The chart is painted on the first frame, which then arrives as one
        // long step; the fall must not happen inside it.
        landTime += Math.min(tpf, 0.05f);
        float cx = mapX + (Campaign.column(landed) + 0.5f) * cell;
        float cy = mapY + (Campaign.GRID - 1 - Campaign.row(landed) + 0.5f) * cell;
        float t = landTime - LAND_DELAY;
        if (t < 0f) {
            return true;
        }
        landFlag.setCullHint(CullHint.Inherit);
        float drop, scale;
        if (t < LAND_FALL) {
            // Falling as a thing falls: slow at first, fast at the end, and
            // shrinking from near the eye down onto the paper.
            float f = t / LAND_FALL;
            drop = (1f - f * f) * cell * 1.8f;
            scale = 1f + (1f - f * f) * 0.9f;
        } else {
            if (!landThud) {
                landThud = true;
                Sfx.play(Sfx.Cue.THUD, 0.8f);
            }
            float f = Math.min(1f, (t - LAND_FALL) / LAND_SETTLE);
            // A small bounce that dies out.
            drop = (float) Math.abs(Math.sin(f * Math.PI * 2f)) * (1f - f) * cell * 0.12f;
            scale = 1f;
            float r = cell * (0.35f + f * 0.9f);
            landDust.setCullHint(f < 1f ? CullHint.Inherit : CullHint.Always);
            landDust.setLocalScale(r * 2f, r * 0.9f, 1f);
            landDust.setLocalTranslation(cx - r, cy - cell * 0.22f - r * 0.45f, 2f);
            dustMat.setColor("Color", new ColorRGBA(1f, 1f, 1f, 0.95f * (1f - f)));
        }
        float s = cell * scale;
        landFlag.setLocalScale(scale);
        landFlag.setLocalTranslation(cx - s * 0.5f, cy - s * 0.5f + drop, 4f);
        if (t >= LAND_FALL + LAND_SETTLE) {
            revealTime = 0f;
            landDust.removeFromParent();
            landDust = null;
            // The banner stays where it fell; the chart under it has none.
            Geometry keep = landFlag;
            landFlag = null;
            keep.setLocalScale(1f);
            keep.setLocalTranslation(cx - cell * 0.5f, cy - cell * 0.5f, 4f);
            return false;
        }
        return true;
    }

    /** Seconds the newly opened land takes to come out of the mist. */
    private static final float REVEAL_SECONDS = 2.8f;

    /** Seconds into the reveal; negative before it starts or once done. */
    private float revealTime = -1f;

    /** The chart as it was before the conquest, for the reveal to fade from. */
    private void paintBefore() {
        int size = chartSize();
        Campaign was = campaign.before(landed);
        mapMat.setTexture("ColorPrev", TitleBackdrop.texture(WorldMapArt.paint(map, was, size, landed)));
        com.jme3.texture.Texture2D mask = TitleBackdrop.texture(WorldMapArt.paintMask(map, was, size));
        mask.getImage().setColorSpace(com.jme3.texture.image.ColorSpace.Linear);
        mapMat.setTexture("MaskPrev", mask);
        mapMat.setFloat("Reveal", 0f);
    }

    private void stepReveal(float tpf) {
        if (revealTime < 0f) {
            return;
        }
        if (revealTime == 0f) {
            Sfx.play(Sfx.Cue.GUST);
        }
        revealTime += Math.min(tpf, 0.05f);
        float k = Math.min(1f, revealTime / REVEAL_SECONDS);
        mapMat.setFloat("Reveal", k * k * (3f - 2f * k));
        if (k >= 1f) {
            endReveal();
        }
    }

    private void endReveal() {
        revealTime = -1f;
        mapMat.clearParam("ColorPrev");
        mapMat.clearParam("MaskPrev");
        mapMat.clearParam("Reveal");
    }

    /** A soft ring of dust, brown on clear. */
    private static java.awt.image.BufferedImage dust() {
        int n = 64;
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(n, n,
                java.awt.image.BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                float dx = (x + 0.5f) / n * 2f - 1f, dy = (y + 0.5f) / n * 2f - 1f;
                float d = (float) Math.sqrt(dx * dx + dy * dy);
                float a = Math.max(0f, 1f - Math.abs(d - 0.7f) / 0.3f);
                int alpha = Math.round(a * a * 200f);
                img.setRGB(x, y, (alpha << 24) | (92 << 16) | (64 << 8) | 36);
            }
        }
        return img;
    }

    @Override
    protected void initialize(Application app) {
        Soundtrack.setProgress(campaign.conqueredCount());
        Soundtrack.play(Soundtrack.Mood.MAP);
        width = app.getCamera().getWidth();
        height = app.getCamera().getHeight();
        UiStyle.fit(height);
        fontSize = Math.max(16f, height * 0.026f);

        map = new WorldMap(campaign.worldSeed());

        mapSize = Math.round(height * 0.70f);
        mapX = Math.round(width * 0.5f - mapSize * 0.5f);
        mapY = Math.round(height * 0.20f);
        cell = mapSize / Campaign.GRID;

        ui = new Node("worldmap-ui");
        ((SimpleApplication) app).getGuiNode().attachChild(ui);
        backdrop = new TitleBackdrop(app.getAssetManager(), width, height, campaign.worldSeed());
        ui.attachChild(backdrop.node());

        mapMat = new Material(app.getAssetManager(), "MatDefs/Gui/WorldMap.j3md");
        mapMat.setFloat("Time", 0f);
        mapGeom = new Geometry("worldmap", new Quad(mapSize, mapSize));
        mapGeom.setMaterial(mapMat);
        mapGeom.setLocalTranslation(mapX, mapY, 0f);
        ui.attachChild(mapGeom);
        refreshTexture();

        highlightMat = new Material(app.getAssetManager(), "Common/MatDefs/Misc/Unshaded.j3md");
        highlightMat.getAdditionalRenderState().setBlendMode(BlendMode.Alpha);
        highlight = new Geometry("worldmap-highlight", new Quad(cell, cell));
        highlight.setMaterial(highlightMat);
        highlight.setCullHint(CullHint.Always);
        ui.attachChild(highlight);

        header = new Label(I18n.get("map.title"));
        Type.set(header, fontSize * 1.3f);
        header.setColor(new ColorRGBA(0.95f, 0.88f, 0.66f, 1f));
        ui.attachChild(header);
        centre(header, height * 0.95f);

        status = new Label("");
        Type.set(status, fontSize * 0.85f);
        status.setColor(new ColorRGBA(0.88f, 0.82f, 0.60f, 1f));
        ui.attachChild(status);
        setStatus("");

        Container back = new Container();
        Button b = back.addChild(new Button(I18n.get("btn.back")));
        Type.set(b, fontSize);
        UiStyle.decorate(b);
        b.addCommands(Button.ButtonAction.HighlightOn, src -> Sfx.play(Sfx.Cue.HOVER));
        b.addClickCommands(src -> {
            Sfx.play(Sfx.Cue.CLICK);
            getStateManager().getState(ScreenManager.class).switchTo(new TitleState());
        });
        Vector3f pref = back.getPreferredSize();
        back.setLocalTranslation(width * 0.5f - pref.x * 0.5f, height * 0.11f, 5f);
        ui.attachChild(back);
        // The card for the region under the cursor, to the right of the chart.
        float cardX = mapX + mapSize + fontSize * 1.2f;
        card = new RegionCard(ui, map, campaign, cardX, mapY + mapSize, width - cardX - fontSize, fontSize * 0.85f);
        if (landed >= 0) {
            paintBefore();
            startLanding();
        }
    }

    // ---------------------------------------------------------------- input
    @Override
    protected void onEnable() {
        InputManager im = getApplication().getInputManager();
        im.addMapping(IN_CLICK, new MouseButtonTrigger(MouseInput.BUTTON_LEFT));
        im.addMapping(IN_CONQUER, new KeyTrigger(KeyInput.KEY_C));
        im.addListener(input, IN_CLICK, IN_CONQUER);
    }

    @Override
    protected void onDisable() {
        InputManager im = getApplication().getInputManager();
        im.removeListener(input);
        if (im.hasMapping(IN_CLICK)) {
            im.deleteMapping(IN_CLICK);
        }
        if (im.hasMapping(IN_CONQUER)) {
            im.deleteMapping(IN_CONQUER);
        }
    }

    private TitleBackdrop backdrop;

    @Override
    public void update(float tpf) {
        if (backdrop != null) {
            backdrop.update(tpf);
        }
        mapTime += tpf;
        if (mapMat != null) {
            mapMat.setFloat("Time", mapTime);
        }
        if (march != null) {
            stepMarch(tpf);
            return;
        }
        stepReveal(tpf);
        if (stepLanding(tpf)) {
            return;
        }
        updateMap(tpf);
    }

    // ---------------------------------------------------------------- march

    /*
     * Choosing a region does not cut straight to the battle: the band's
     * pennant sets out from the nearest land already won (from the coast,
     * for the first region) and marches across the chart to it, leaving a
     * dotted trail as an old map shows a route, to a horn call and a drum.
     * Then the battle loads. A click skips it.
     */
    private static final float MARCH_SECONDS = 1.8f;
    private static final int MAX_DOTS = 60;

    private static final class March {
        int region;
        float x0, y0, x1, y1;
        float time;
        Node node;
        Geometry flag;
        Geometry[] dots;
        boolean drummed;
    }

    private March march;

    private void startMarch(int region) {
        March m = new March();
        m.region = region;
        float tx = mapX + (Campaign.column(region) + 0.5f) * cell;
        float ty = mapY + (Campaign.GRID - 1 - Campaign.row(region) + 0.5f) * cell;
        // From the nearest region already held; with none, from below and
        // to the left, kept on the chart. Rows run down the screen.
        float[] way = campaign.approach(region);
        float edge = cell * 0.15f, size = cell * Campaign.GRID;
        m.x0 = Math.max(mapX + edge, Math.min(mapX + size - edge, tx + way[0] * cell));
        m.y0 = Math.max(mapY + edge, Math.min(mapY + size - edge, ty - way[1] * cell));
        m.x1 = tx;
        m.y1 = ty;
        m.node = new Node("march");
        ColorRGBA ink = new ColorRGBA(0.45f, 0.08f, 0.05f, 0.95f);
        float dot = Math.max(4f, cell * 0.10f);
        // Dots a little more than their own size apart, however long the road.
        float length = (float) Math.hypot(m.x1 - m.x0, m.y1 - m.y0) * 1.05f;
        int count = Math.max(6, Math.min(MAX_DOTS, Math.round(length / (dot * 2.2f))));
        m.dots = new Geometry[count];
        for (int i = 0; i < count; i++) {
            Geometry g = new Geometry("march-dot", new Quad(dot, dot));
            Material mat = new Material(getApplication().getAssetManager(), "Common/MatDefs/Misc/Unshaded.j3md");
            mat.setColor("Color", ink);
            mat.getAdditionalRenderState().setBlendMode(BlendMode.Alpha);
            g.setMaterial(mat);
            g.setCullHint(CullHint.Always);
            float[] p = trail(m, (i + 0.5f) / count);
            g.setLocalTranslation(p[0] - dot * 0.5f, p[1] - dot * 0.5f, 3f);
            m.node.attachChild(g);
            m.dots[i] = g;
        }
        float fs = cell * 0.75f;
        m.flag = new Geometry("march-flag", new Quad(fs, fs));
        Material fm = new Material(getApplication().getAssetManager(), "Common/MatDefs/Misc/Unshaded.j3md");
        fm.setTexture("ColorMap", TitleBackdrop.texture(pennant(com.crownandblade.world.Faction.PLAYER.colour())));
        fm.getAdditionalRenderState().setBlendMode(BlendMode.Alpha);
        m.flag.setMaterial(fm);
        m.node.attachChild(m.flag);
        ui.attachChild(m.node);
        march = m;
        card.show(-1);
        highlight.setCullHint(CullHint.Always);
        setStatus(I18n.get("map.marching", Campaign.label(region)));
        Sfx.play(Sfx.Cue.HORN);
    }

    /** A point on the route: a gentle arc, not a ruled line. */
    private static float[] trail(March m, float t) {
        float dx = m.x1 - m.x0, dy = m.y1 - m.y0;
        float bow = 0.18f * (float) Math.sin(Math.PI * t);
        return new float[] {m.x0 + dx * t - dy * bow, m.y0 + dy * t + dx * bow};
    }

    private void stepMarch(float tpf) {
        March m = march;
        m.time += tpf;
        float t = Math.min(1f, m.time / (MARCH_SECONDS - 0.3f));
        float eased = t * t * (3f - 2f * t);
        for (int i = 0; i < m.dots.length; i++) {
            m.dots[i].setCullHint((i + 0.5f) / m.dots.length <= eased ? CullHint.Inherit : CullHint.Always);
        }
        float[] p = trail(m, eased);
        // The pennant bobs as it is carried.
        float bob = (float) Math.abs(Math.sin(m.time * 11.0)) * cell * 0.04f * (1f - t);
        float fs = cell * 0.75f;
        m.flag.setLocalTranslation(p[0] - fs * 0.15f, p[1] + bob, 4f);
        if (!m.drummed && t >= 1f) {
            m.drummed = true;
            Sfx.play(Sfx.Cue.THUD, 0.6f);
        }
        if (m.time >= MARCH_SECONDS) {
            int region = m.region;
            march = null;
            getStateManager().getState(ScreenManager.class)
                    .switchTo(new BattleState(campaign, region));
        }
    }

    /** A swallow-tailed pennant on a short pole, in the band's colour. */
    private static java.awt.image.BufferedImage pennant(ColorRGBA c) {
        int n = 64;
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(n, n,
                java.awt.image.BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D g = img.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
        java.awt.Color edge = new java.awt.Color(30, 18, 10, 230);
        java.awt.geom.GeneralPath f = new java.awt.geom.GeneralPath();
        f.moveTo(14, 6);
        f.lineTo(58, 12);
        f.lineTo(46, 20);
        f.lineTo(58, 28);
        f.lineTo(14, 32);
        f.closePath();
        g.setColor(edge);
        g.setStroke(new java.awt.BasicStroke(4f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
        g.draw(f);
        g.drawLine(12, 4, 12, 62);
        g.setColor(new java.awt.Color(Math.min(1f, c.r * 1.1f), Math.min(1f, c.g * 1.1f), Math.min(1f, c.b * 1.1f)));
        g.fill(f);
        g.setColor(new java.awt.Color(110, 80, 50));
        g.setStroke(new java.awt.BasicStroke(2.5f));
        g.drawLine(12, 4, 12, 62);
        g.dispose();
        return img;
    }

    private float mapTime;

    private void updateMap(float tpf) {
        Vector2f cursor = getApplication().getInputManager().getCursorPosition();
        int region = regionAt(cursor.x, cursor.y);
        if (region == hovered) {
            return;
        }
        hovered = region;

        card.show(region);
        if (region < 0) {
            highlight.setCullHint(CullHint.Always);
            setStatus("");
            return;
        }
        highlight.setLocalTranslation(
                mapX + Campaign.column(region) * cell,
                mapY + (Campaign.GRID - 1 - Campaign.row(region)) * cell,
                1f);
        highlight.setCullHint(CullHint.Inherit);
        Sfx.play(Sfx.Cue.HOVER);
        highlightMat.setColor("Color", campaign.isUnlocked(region)
                ? new ColorRGBA(1.00f, 0.90f, 0.50f, 0.22f)
                : new ColorRGBA(0.85f, 0.25f, 0.20f, 0.20f));
        setStatus(I18n.get(stateKey(region), Campaign.label(region)) + traitsOf(region));
    }

    /** "   Fertile soil, Wolf country" - what the region holds in store. */
    private String traitsOf(int region) {
        StringBuilder b = new StringBuilder();
        for (com.crownandblade.world.RegionTraits.Trait t
                : com.crownandblade.world.RegionTraits.of(campaign, region).list()) {
            b.append(b.length() == 0 ? "   " : ", ").append(I18n.get(t.key()));
        }
        return b.toString();
    }

    private int regionAt(float x, float y) {
        if (x < mapX || x >= mapX + mapSize || y < mapY || y >= mapY + mapSize) {
            return -1;
        }
        int col = (int) ((x - mapX) / cell);
        int row = Campaign.GRID - 1 - (int) ((y - mapY) / cell);
        return Campaign.index(col, row);
    }

    private String stateKey(int region) {
        if (campaign.isConquered(region)) {
            return "map.conquered";
        }
        return campaign.isUnlocked(region) ? "map.available" : "map.locked";
    }

    // ------------------------------------------------------------- commands
    private void onSelect(int region) {
        Sfx.play(Sfx.Cue.TILE);
        if (!campaign.isUnlocked(region)) {
            setStatus(I18n.get("map.lockedhint", Campaign.label(region)));
            return;
        }
        startMarch(region);
    }

    /**
     * Development shortcut: key C takes the region under the cursor so the
     * unlock rules can be exercised without a playable battle map. Remove this
     * once regions are won by playing them.
     */
    private void onConquerForTesting(int region) {
        if (!campaign.isUnlocked(region)) {
            return;
        }
        campaign.conquer(region);
        refreshTexture();
        setStatus(I18n.get("map.conquered", Campaign.label(region)));
    }

    // -------------------------------------------------------------- helpers
    private int chartSize() {
        return Math.max(256, Math.min(2048, Math.round(mapSize)));
    }

    private void refreshTexture() {
        if (revealTime >= 0f || mapMat.getParam("ColorPrev") != null) {
            endReveal();
        }
        // Drawn as a parchment chart at about the size it is shown.
        int size = chartSize();
        mapMat.setTexture("ColorMap", TitleBackdrop.texture(WorldMapArt.paint(map, campaign, size, landed)));
        // The mask is data, not colour: read linearly, or the sRGB decode
        // would bend every feathered edge.
        com.jme3.texture.Texture2D mask = TitleBackdrop.texture(WorldMapArt.paintMask(map, campaign, size));
        mask.getImage().setColorSpace(com.jme3.texture.image.ColorSpace.Linear);
        mapMat.setTexture("MaskMap", mask);
    }

    private void centre(Label label, float y) {
        Vector3f pref = label.getPreferredSize();
        label.setLocalTranslation(width * 0.5f - pref.x * 0.5f, y, 5f);
    }

    private void setStatus(String text) {
        status.setText(text);
        centre(status, height * 0.055f);
    }

    @Override
    protected void cleanup(Application app) {
        if (ui != null) {
            ui.removeFromParent();
            ui = null;
        }
        mapGeom = null;
        highlight = null;
        header = null;
        status = null;
    }
}
