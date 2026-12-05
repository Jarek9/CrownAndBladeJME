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
            if (!pressed || hovered < 0) {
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
        this.campaign = campaign;
    }

    @Override
    protected void initialize(Application app) {
        Soundtrack.play(Soundtrack.Mood.MAP);
        width = app.getCamera().getWidth();
        height = app.getCamera().getHeight();
        fontSize = Math.max(16f, height * 0.026f);

        map = new WorldMap(campaign.worldSeed());

        mapSize = height * 0.70f;
        mapX = width * 0.5f - mapSize * 0.5f;
        mapY = height * 0.20f;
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
        header.setFontSize(fontSize * 1.3f);
        header.setColor(new ColorRGBA(0.95f, 0.88f, 0.66f, 1f));
        ui.attachChild(header);
        centre(header, height * 0.95f);

        status = new Label("");
        status.setFontSize(fontSize * 0.85f);
        status.setColor(new ColorRGBA(0.88f, 0.82f, 0.60f, 1f));
        ui.attachChild(status);
        setStatus("");

        Container back = new Container();
        Button b = back.addChild(new Button(I18n.get("btn.back")));
        b.setFontSize(fontSize);
        UiStyle.decorate(b);
        b.addCommands(Button.ButtonAction.HighlightOn, src -> Sfx.play(Sfx.Cue.HOVER));
        b.addClickCommands(src -> {
            Sfx.play(Sfx.Cue.CLICK);
            getStateManager().getState(ScreenManager.class).switchTo(new TitleState());
        });
        Vector3f pref = back.getPreferredSize();
        back.setLocalTranslation(width * 0.5f - pref.x * 0.5f, height * 0.11f, 5f);
        ui.attachChild(back);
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
        updateMap(tpf);
    }

    private float mapTime;

    private void updateMap(float tpf) {
        Vector2f cursor = getApplication().getInputManager().getCursorPosition();
        int region = regionAt(cursor.x, cursor.y);
        if (region == hovered) {
            return;
        }
        hovered = region;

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
        getStateManager().getState(ScreenManager.class)
                .switchTo(new BattleState(campaign, region));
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
    private void refreshTexture() {
        // Drawn as a parchment chart at about the size it is shown.
        int size = Math.max(256, Math.min(1024, Math.round(mapSize)));
        mapMat.setTexture("ColorMap", TitleBackdrop.texture(WorldMapArt.paint(map, campaign, size)));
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
