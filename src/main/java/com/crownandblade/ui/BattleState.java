package com.crownandblade.ui;

import com.crownandblade.audio.Ambience;
import com.crownandblade.audio.Sfx;
import com.crownandblade.core.Campaign;
import com.crownandblade.core.GameClock;
import com.crownandblade.core.I18n;
import com.crownandblade.core.ScreenManager;
import com.crownandblade.render.TerrainMesh;
import com.crownandblade.render.FaunaMesh;
import com.crownandblade.render.RemnantMesh;
import com.crownandblade.render.SettlementMesh;
import com.crownandblade.render.VegetationMesh;
import com.crownandblade.render.WarbandMesh;
import com.crownandblade.render.WeatherMesh;
import com.crownandblade.world.Fauna;
import com.crownandblade.world.Vegetation;
import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Faction;
import com.crownandblade.world.Remnants;
import com.crownandblade.world.Settlement;
import com.crownandblade.world.Settlements;
import com.crownandblade.world.Warband;
import com.crownandblade.world.Weather;
import com.crownandblade.world.WorldMap;
import com.jme3.app.Application;
import com.jme3.app.SimpleApplication;
import com.jme3.app.state.BaseAppState;
import com.jme3.input.InputManager;
import com.jme3.input.KeyInput;
import com.jme3.input.MouseInput;
import com.jme3.input.controls.ActionListener;
import com.jme3.input.controls.AnalogListener;
import com.jme3.input.controls.KeyTrigger;
import com.jme3.input.controls.MouseAxisTrigger;
import com.jme3.input.controls.MouseButtonTrigger;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.jme3.renderer.Camera;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.simsilica.lemur.Label;

/**
 * The playable region: isometric terrain, a game clock and a moving camera.
 *
 * Projection is orthographic with the camera fixed at an isometric angle - this
 * is the 2.5D contract. Nothing rotates the view, so sprites placed on the
 * terrain later can be flat quads facing the camera and will always sit
 * correctly against the ground.
 *
 * Terrain goes into rootNode as real geometry; the HUD stays in guiNode. That
 * split matters because the two use different cameras, and mixing them is what
 * makes UI drift when the view moves.
 */
public class BattleState extends BaseAppState {

    private static final String IN_BACK = "cnb-battle-back";
    private static final String IN_LEFT = "cnb-battle-left";
    private static final String IN_RIGHT = "cnb-battle-right";
    private static final String IN_FORWARD = "cnb-battle-forward";
    private static final String IN_BACKWARD = "cnb-battle-backward";
    private static final String IN_ZOOM_IN = "cnb-battle-zoom-in";
    private static final String IN_ZOOM_OUT = "cnb-battle-zoom-out";
    private static final String IN_PAUSE = "cnb-battle-pause";
    private static final String IN_FASTER = "cnb-battle-faster";
    private static final String IN_SLOWER = "cnb-battle-slower";
    private static final String IN_MINIMAP = "cnb-battle-minimap";
    private static final String IN_MUTE = "cnb-battle-mute";
    private static final String IN_FONT = "cnb-battle-font";

    private static final float PAN_SPEED = 420f;

    /**
     * Screen band, in pixels, that pushes the view when the cursor enters it.
     */
    private static final float EDGE_BAND = 24f;
    private static final float EDGE_SPEED = 320f;

    /**
     * Multiplicative step per wheel notch - constant felt speed at any zoom.
     */
    private static final float ZOOM_STEP = 1.6f;

    /**
     * How fast the view catches up with the target, per second.
     */
    private static final float ZOOM_SMOOTHING = 11f;

    /**
     * How fast the view slides toward a new focus, per second.
     */
    private static final float FOCUS_SMOOTHING = 9f;

    private static final float ZOOM_MIN = 6f;
    private static final float ZOOM_MAX = 420f;

    private final Campaign campaign;
    private final int region;
    private final GameClock clock = new GameClock();
    private final Ambience ambience = new Ambience();

    private BattleMap map;
    private Vegetation vegetation;
    private Fauna fauna;
    private Settlements settlements;
    private Remnants remnants;
    private final Weather weather = new Weather();
    private Geometry weatherGeom;
    private Geometry remnantGeom;
    private int builtRemnantRevision = Integer.MIN_VALUE;
    private Geometry villageStructures, villageFields, villagePeople;
    private int builtFieldRevision = Integer.MIN_VALUE;
    private Node worldNode;
    private Node ui;
    private Geometry terrain, surround, animals;
    private Geometry[] plantChunks;
    private GameClock.Season builtSeason;
    private HudText header, clockLabel, hint;
    private Minimap minimap;
    private StatsPanel stats;
    private Picker.Pick selection;
    private float statsTimer;
    private float faunaTimer;

    private final Vector3f focus = new Vector3f();
    private final Vector3f focusTarget = new Vector3f();
    private boolean draggingMinimap;
    private float zoom = 150f;
    private float zoomTarget = 150f;
    private float width, height, fontSize;

    private GameClock.Season shownSeason;
    private String shownClockText = "";
    private long shownClockKey = Long.MIN_VALUE;

    private Warband band;
    private Geometry bandGeom;
    private boolean captainSelected;
    private float fireFrame;
    private static final String IN_ORDER = "cnb-battle-order";

    private final ActionListener actions = new ActionListener() {
        @Override
        public void onAction(String name, boolean pressed, float tpf) {
            if (IN_MINIMAP.equals(name)) {
                // Only a press that starts over the minimap begins a drag, so
                // releasing the button elsewhere never yanks the view.
                Vector2f cursor = getApplication().getInputManager().getCursorPosition();
                boolean overMinimap = minimap.contains(cursor.x, cursor.y);
                draggingMinimap = pressed && overMinimap;
                if (draggingMinimap) {
                    focusTarget.set(minimap.worldAt(cursor.x, cursor.y));
                } else if (pressed && !overMinimap) {
                    selection = Picker.pick(getApplication().getCamera(), cursor,
                            map, vegetation, fauna, settlements, band,
                            clock.days(), clock.season());
                    // Only the captain takes orders, so only his selection
                    // arms the right button.
                    captainSelected = selection.kind == Picker.Kind.CAPTAIN;
                    Sfx.play(selection.isEmpty() ? Sfx.Cue.HOVER : Sfx.Cue.CLICK);
                    refreshStats();
                }
                return;
            }
            if (IN_ORDER.equals(name) && pressed && captainSelected) {
                Vector2f cursor = getApplication().getInputManager().getCursorPosition();
                Picker.Pick hit = Picker.pick(getApplication().getCamera(), cursor,
                        map, vegetation, fauna, settlements, band,
                        clock.days(), clock.season());
                if (hit.kind == Picker.Kind.SHEEP) {
                    band.orderHunt(hit.sheep);
                } else {
                    band.orderMove(hit.x, hit.z);
                }
                Sfx.play(Sfx.Cue.CLICK);
                return;
            }
            if (!pressed) {
                return;
            }
            switch (name) {
                case IN_BACK:
                    getStateManager().getState(ScreenManager.class)
                            .switchTo(new WorldMapState(campaign));
                    break;
                case IN_PAUSE:
                    clock.togglePause();
                    break;
                case IN_FASTER:
                    clock.faster();
                    break;
                case IN_SLOWER:
                    clock.slower();
                    break;
                case IN_MUTE:
                    Sfx.setMuted(!Sfx.isMuted());
                    break;
                case IN_FONT:
                    UiStyle.cycleHud();
                    header.refreshColour();
                    clockLabel.refreshColour();
                    hint.refreshColour();
                    break;
                default:
                    break;
            }
        }
    };

    private final AnalogListener analog = new AnalogListener() {
        @Override
        public void onAnalog(String name, float value, float tpf) {
            switch (name) {
                case IN_ZOOM_IN:
                    zoomAtCursor((float) Math.exp(-value * ZOOM_STEP));
                    return;
                case IN_ZOOM_OUT:
                    zoomAtCursor((float) Math.exp(value * ZOOM_STEP));
                    return;
                default:
                    pan(name, value);
            }
        }
    };

    public BattleState(Campaign campaign, int region) {
        this.campaign = campaign;
        this.region = region;
    }

    @Override
    protected void initialize(Application app) {
        width = app.getCamera().getWidth();
        height = app.getCamera().getHeight();
        fontSize = Math.max(16f, height * 0.026f);

        WorldMap world = new WorldMap(campaign.worldSeed());
        map = new BattleMap(world, campaign, region);

        worldNode = new Node("battle-world");
        ((SimpleApplication) app).getRootNode().attachChild(worldNode);

        settlements = new Settlements(map, campaign.regionSeed(region), 3);

        band = new Warband(map, settlements, campaign.regionSeed(region), 6);

        terrain = TerrainMesh.build(app.getAssetManager(), map, settlements.mask());
        worldNode.attachChild(terrain);

        surround = TerrainMesh.buildSurround(app.getAssetManager(), world, campaign, region);
        worldNode.attachChild(surround);

        vegetation = new Vegetation(map, settlements.mask(), campaign.regionSeed(region));
        plantChunks = new Geometry[Vegetation.CHUNKS * Vegetation.CHUNKS];
        for (int i = 0; i < plantChunks.length; i++) {
            rebuildPlantChunk(i);
        }
        builtSeason = clock.season();

        fauna = new Fauna(map, campaign.regionSeed(region) ^ 0x51ED270BL);
        rebuildAnimals();

        remnants = new Remnants();
        settlements.setRemnants(remnants);
        villageStructures = SettlementMesh.buildStructures(app.getAssetManager(), map, settlements);
        worldNode.attachChild(villageStructures);
        rebuildFields();

        app.getViewPort().setBackgroundColor(new ColorRGBA(0.09f, 0.17f, 0.31f, 1f));

        float span = BattleMap.span();
        focus.set(span * 0.5f, 0f, span * 0.5f);
        focusTarget.set(focus);
        applyCamera();
        applySeasonTint();

        ui = new Node("battle-ui");
        ((SimpleApplication) app).getGuiNode().attachChild(ui);

        header = new HudText(ui, fontSize, 5f);
        header.setText(I18n.get("battle.region", Campaign.label(region)));
        header.setPosition(width * 0.03f, height * 0.97f);

        clockLabel = new HudText(ui, fontSize * 0.9f, 5f);
        clockLabel.setPosition(width * 0.03f, height * 0.93f);

        hint = new HudText(ui, fontSize * 0.72f, 5f);
        hint.setText(I18n.get("battle.hint"));
        hint.setPosition(width * 0.03f, height * 0.055f);
        refreshClockLabel();

        float mapSize = height * 0.24f;
        float margin = height * 0.03f;
        minimap = new Minimap(app.getAssetManager(), map,
                width - mapSize - margin, margin, mapSize);
        minimap.node().setLocalTranslation(0f, 0f, 10f);
        ui.attachChild(minimap.node());

        stats = new StatsPanel(ui, width * 0.03f, height * 0.86f, fontSize * 0.8f);
    }

    private Label label(String text, float size, ColorRGBA colour, float y) {
        Label l = new Label(text);
        l.setFontSize(size);
        l.setColor(colour);
        l.setLocalTranslation(width * 0.03f, y, 5f);
        ui.attachChild(l);
        return l;
    }

    // --------------------------------------------------------------- camera
    /**
     * Places the orthographic camera at the fixed isometric angle.
     */
    private void applyCamera() {
        Camera cam = getApplication().getCamera();
        float aspect = cam.getWidth() / (float) cam.getHeight();

        // Negative near plane: with parallel projection the camera sits inside
        // the scene bounds and a positive near would clip the nearest hills.
        cam.setParallelProjection(true);
        cam.setFrustum(-4000f, 4000f, -zoom * aspect, zoom * aspect, zoom, -zoom);

        Vector3f eye = focus.add(new Vector3f(1f, 1.15f, 1f).normalizeLocal().mult(1200f));
        cam.setLocation(eye);
        cam.lookAt(focus, Vector3f.UNIT_Y);
    }

    private void setZoomTarget(float value) {
        zoomTarget = Math.max(ZOOM_MIN, Math.min(ZOOM_MAX, value));
    }

    private void pan(String name, float value) {
        Camera cam = getApplication().getCamera();
        Vector3f forward = cam.getDirection().clone().setY(0f).normalizeLocal();
        Vector3f right = cam.getLeft().clone().setY(0f).normalizeLocal().negateLocal();

        // Pan speed follows zoom so the map moves at a constant screen rate.
        float step = value * PAN_SPEED * (zoom / 150f);
        switch (name) {
            case IN_FORWARD:
                focusTarget.addLocal(forward.mult(step));
                break;
            case IN_BACKWARD:
                focusTarget.addLocal(forward.mult(-step));
                break;
            case IN_RIGHT:
                focusTarget.addLocal(right.mult(step));
                break;
            case IN_LEFT:
                focusTarget.addLocal(right.mult(-step));
                break;
            default:
                return;
        }
        float span = BattleMap.span();
        focusTarget.x = Math.max(0f, Math.min(span, focusTarget.x));
        focusTarget.z = Math.max(0f, Math.min(span, focusTarget.z));
    }

    // --------------------------------------------------------------- season
    /**
     * Season shows as a global tint on the terrain material.
     *
     * A multiply cannot add snow - winter reads as cold and drained rather than
     * white. That is deliberate for now: real snow means rewriting the vertex
     * colours, which is worth doing once the biome decides what is growing
     * there, not twice.
     */
    private void applySeasonTint() {
        GameClock.Season season = clock.season();
        if (season == shownSeason) {
            return;
        }
        shownSeason = season;

        ColorRGBA tint;
        switch (season) {
            case SPRING:
                tint = new ColorRGBA(1.00f, 1.08f, 0.96f, 1f);
                break;
            case AUTUMN:
                tint = new ColorRGBA(1.12f, 0.94f, 0.74f, 1f);
                break;
            case WINTER:
                tint = new ColorRGBA(0.82f, 0.88f, 1.02f, 1f);
                break;
            case SUMMER:
            default:
                tint = ColorRGBA.White;
                break;
        }
        terrain.getMaterial().setColor("Color", tint);
        surround.getMaterial().setColor("Color", tint);
    }

    private void refreshClockLabel() {
        // MessageFormat on every frame is pure garbage generation; the label
        // can only change when one of these four values does.
        long key = (((long) (clock.days() * 4) * 64 + clock.speed()) * 2
                + (clock.isPaused() ? 1 : 0)) * 512 + fauna.sheepCount() * 512 + settlements.population();
        if (key == shownClockKey) {
            return;
        }
        shownClockKey = key;

        String text = I18n.get("hud.clock", clock.year(),
                I18n.get(clock.season().key()), clock.dayOfSeason())
                + "   " + I18n.get("hud.speed", clock.speed())
                + "   " + I18n.get("hud.plants", vegetation.count())
                + "   " + I18n.get("hud.sheep", fauna.sheepCount())
                + "   " + I18n.get("hud.folk", settlements.population())
                + (clock.isPaused() ? "   " + I18n.get("hud.paused") : "");
        if (!text.equals(shownClockText)) {
            shownClockText = text;
            clockLabel.setText(text);
            clockLabel.setPosition(width * 0.03f, height * 0.93f);
        }
    }

    // ---------------------------------------------------------------- input
    @Override
    protected void onEnable() {
        InputManager im = getApplication().getInputManager();
        im.addMapping(IN_BACK, new KeyTrigger(KeyInput.KEY_ESCAPE));
        im.addMapping(IN_FORWARD, new KeyTrigger(KeyInput.KEY_W), new KeyTrigger(KeyInput.KEY_UP));
        im.addMapping(IN_BACKWARD, new KeyTrigger(KeyInput.KEY_S), new KeyTrigger(KeyInput.KEY_DOWN));
        im.addMapping(IN_LEFT, new KeyTrigger(KeyInput.KEY_A), new KeyTrigger(KeyInput.KEY_LEFT));
        im.addMapping(IN_RIGHT, new KeyTrigger(KeyInput.KEY_D), new KeyTrigger(KeyInput.KEY_RIGHT));
        im.addMapping(IN_ZOOM_IN, new MouseAxisTrigger(MouseInput.AXIS_WHEEL, false));
        im.addMapping(IN_ZOOM_OUT, new MouseAxisTrigger(MouseInput.AXIS_WHEEL, true));
        im.addMapping(IN_PAUSE, new KeyTrigger(KeyInput.KEY_SPACE));
        im.addMapping(IN_FASTER, new KeyTrigger(KeyInput.KEY_EQUALS), new KeyTrigger(KeyInput.KEY_ADD));
        im.addMapping(IN_SLOWER, new KeyTrigger(KeyInput.KEY_MINUS), new KeyTrigger(KeyInput.KEY_SUBTRACT));
        im.addMapping(IN_MINIMAP, new MouseButtonTrigger(MouseInput.BUTTON_LEFT));
        im.addMapping(IN_MUTE, new KeyTrigger(KeyInput.KEY_M));
        im.addMapping(IN_FONT, new KeyTrigger(KeyInput.KEY_F));
        im.addMapping(IN_ORDER, new MouseButtonTrigger(MouseInput.BUTTON_RIGHT));

        im.addListener(actions, IN_BACK, IN_PAUSE, IN_FASTER, IN_SLOWER,
                IN_MINIMAP, IN_MUTE, IN_FONT, IN_ORDER);
        im.addListener(analog, IN_FORWARD, IN_BACKWARD, IN_LEFT, IN_RIGHT,
                IN_ZOOM_IN, IN_ZOOM_OUT);
    }

    @Override
    protected void onDisable() {
        InputManager im = getApplication().getInputManager();
        im.removeListener(actions);
        im.removeListener(analog);
        for (String name : new String[]{IN_BACK, IN_FORWARD, IN_BACKWARD, IN_LEFT,
            IN_RIGHT, IN_ZOOM_IN, IN_ZOOM_OUT, IN_PAUSE, IN_FASTER, IN_SLOWER,
            IN_MINIMAP, IN_MUTE, IN_FONT, IN_ORDER}) {
            if (im.hasMapping(name)) {
                im.deleteMapping(name);
            }
        }
    }

    @Override
    public void update(float tpf) {
        // Building the map blocks the main thread, so the first frame after it
        // carries the whole build time as tpf. Anything integrating movement
        // over that timestep produces garbage; clamp it before it spreads.
        if (tpf > 0.1f) {
            tpf = 0.1f;
        }

        if (draggingMinimap) {
            Vector2f cursor = getApplication().getInputManager().getCursorPosition();
            focusTarget.set(minimap.worldAt(cursor.x, cursor.y));
        } else {
            edgeScroll(tpf);
        }

        boolean moved = false;
        if (Math.abs(zoomTarget - zoom) > 0.01f) {
            // Exponential approach: identical feel at 30 and at 240 fps.
            zoom += (zoomTarget - zoom) * (1f - (float) Math.exp(-ZOOM_SMOOTHING * tpf));
            moved = true;
        }
        if (focus.distanceSquared(focusTarget) > 0.01f) {
            focus.interpolateLocal(focusTarget, 1f - (float) Math.exp(-FOCUS_SMOOTHING * tpf));
            moved = true;
        }
        if (moved) {
            applyCamera();
        }

        float elapsed = clock.elapsedDays(tpf);
        fauna.advance(elapsed);
        fauna.advanceVisuals(tpf, focus.x, focus.z);
        if (fauna.consumeSplash()) {
            Sfx.play(Sfx.Cue.SPLASH);
        }
        settlements.advance(elapsed);
        band.advance(elapsed, fauna);
        // The fire flickers on real time; it is scenery, not simulation.
        fireFrame += tpf * 9f;

        weather.advance(tpf, focus.x, focus.z);
        if (weatherGeom != null) {
            weatherGeom.removeFromParent();
            weatherGeom = null;
        }
        if (weather.isFalling()) {
            weatherGeom = WeatherMesh.build(getApplication().getAssetManager(), weather);
            worldNode.attachChild(weatherGeom);
        }

        faunaTimer += tpf;
        if (faunaTimer >= 1f / 30f) {
            faunaTimer = 0f;
            rebuildAnimals();
            rebuildPeople();
            if (bandGeom != null) {
                bandGeom.removeFromParent();
            }
            bandGeom = WarbandMesh.build(getApplication().getAssetManager(), map,
                    band, captainSelected, fireFrame);
            worldNode.attachChild(bandGeom);
            refreshMinimapMarkers();
            if (SettlementMesh.fieldRevision(settlements) != builtFieldRevision) {
                rebuildFields();
            }
            if (remnants.revision() != builtRemnantRevision) {
                builtRemnantRevision = remnants.revision();
                if (remnantGeom != null) {
                    remnantGeom.removeFromParent();
                }
                remnantGeom = RemnantMesh.build(getApplication().getAssetManager(),
                        map, remnants, clock.days());
                worldNode.attachChild(remnantGeom);
            }
        }

        int ticks = clock.advance(tpf);
        playNearbyWork();
        for (int i = 0; i < ticks; i++) {
            // The biome, settlements and armies step here. Every one of them
            // advances by GameClock.TICK_DAYS, never by tpf.
            tick();
        }

        if (clock.season() != builtSeason) {
            builtSeason = clock.season();
            vegetation.markAllDirty();
        }
        // At most two chunks a frame: a backlog costs a moment of stale
        // foliage, a burst costs a visible stutter.
        int rebuilt = 0;
        for (int i = 0; i < plantChunks.length && rebuilt < 2; i++) {
            if (vegetation.isDirty(i)) {
                rebuildPlantChunk(i);
                rebuilt++;
            }
        }

        applySeasonTint();
        refreshClockLabel();
        minimap.updateView(getApplication().getCamera());

        ambience.update(tpf, fauna, clock.season(), weather);

        statsTimer += tpf;
        if (statsTimer >= 0.4f) {
            statsTimer = 0f;
            refreshStats();
        }
    }

    private void tick() {
        vegetation.simulate(clock.days());
        fauna.simulate(clock.days(), clock.season());
        settlements.simulate(clock.days(), clock.season(), vegetation, fauna);
        remnants.simulate(clock.days());
        weather.simulate(clock.days(), clock.season());
        band.simulate(clock.days());
    }

    @Override
    protected void cleanup(Application app) {
        if (terrain != null) {
            terrain.removeFromParent();
            terrain = null;
        }
        if (worldNode != null) {
            worldNode.removeFromParent();
            worldNode = null;
        }
        surround = null;
        plantChunks = null;
        animals = null;
        vegetation = null;
        fauna = null;
        settlements = null;
        band = null;
        bandGeom = null;
        villageStructures = null;
        villageFields = null;
        villagePeople = null;
        if (ui != null) {
            ui.removeFromParent();
            ui = null;
        }
        Camera cam = app.getCamera();
        cam.setParallelProjection(false);
        cam.setFrustumPerspective(45f, cam.getWidth() / (float) cam.getHeight(), 1f, 4000f);
        header = null;
        clockLabel = null;
        hint = null;
        minimap = null;
        stats = null;
        selection = null;
        map = null;
    }

    /**
     * Rebuilds one chunk of the plant mesh.
     *
     * Splitting the region into chunks is what keeps this off the frame budget:
     * a single sprouting tree used to force half a million vertices to be
     * rewritten, which is exactly the periodic stall. Now it touches one
     * sixty-fourth of that, and a season change spreads its full redraw over
     * the next second instead of landing in one frame.
     */
    private void rebuildPlantChunk(int chunk) {
        if (plantChunks[chunk] != null) {
            plantChunks[chunk].removeFromParent();
        }
        plantChunks[chunk] = VegetationMesh.build(getApplication().getAssetManager(),
                map, vegetation, chunk, clock.days(), clock.season());
        worldNode.attachChild(plantChunks[chunk]);
        vegetation.clearDirty(chunk);
    }

    /**
     * Rebuilds the animal mesh. Capped at thirty a second: animals move every
     * frame, but a hundred small sprites redrawn at monitor rate is wasted work
     * no eye can tell from thirty.
     */
    private void rebuildAnimals() {
        if (animals != null) {
            animals.removeFromParent();
        }
        animals = FaunaMesh.build(getApplication().getAssetManager(), map, fauna);
        worldNode.attachChild(animals);
    }

    /**
     * Refreshes the stats text. A selected sheep's hunger and the grass under
     * it keep changing, so the panel is re-read a few times a second rather
     * than only on selection - but not per frame, since the numbers are
     * integers and would not move anyway.
     */
    private void refreshStats() {
        if (selection == null) {
            stats.update("", "", com.jme3.math.ColorRGBA.Gray);
            return;
        }
        boolean gone = (selection.kind == Picker.Kind.SHEEP && selection.sheep != null
                && !fauna.sheep().contains(selection.sheep))
                || (selection.kind == Picker.Kind.VILLAGER && selection.villager != null
                && !selection.settlement.villagers.contains(selection.villager));
        if (gone) {
            // The subject died while selected; the panel must not keep
            // reporting an animal that is no longer in the world.
            selection = null;
            stats.update("", "", com.jme3.math.ColorRGBA.Gray);
            return;
        }
        Picker.Info info = Picker.info(selection, map, vegetation, fauna, clock.days());
        stats.update(info.title, info.rows, info.accent);
    }

    /**
     * Pushes the view when the cursor sits in the border band.
     *
     * The push is proportional to how deep into the band the cursor is, so the
     * map creeps at the edge and races in the corner instead of snapping to
     * full speed the moment the cursor crosses a line. Suppressed while
     * dragging the minimap, where the cursor legitimately sits near an edge.
     */
    private void edgeScroll(float tpf) {
        Vector2f cursor = getApplication().getInputManager().getCursorPosition();
        if (cursor.x < 0f || cursor.y < 0f || cursor.x > width || cursor.y > height) {
            return;
        }
        if (minimap != null && minimap.contains(cursor.x, cursor.y)) {
            return;
        }

        float pushX = 0f, pushY = 0f;
        if (cursor.x < EDGE_BAND) {
            pushX = -(EDGE_BAND - cursor.x) / EDGE_BAND;
        } else if (cursor.x > width - EDGE_BAND) {
            pushX = (cursor.x - (width - EDGE_BAND)) / EDGE_BAND;
        }
        if (cursor.y < EDGE_BAND) {
            pushY = -(EDGE_BAND - cursor.y) / EDGE_BAND;
        } else if (cursor.y > height - EDGE_BAND) {
            pushY = (cursor.y - (height - EDGE_BAND)) / EDGE_BAND;
        }
        if (pushX == 0f && pushY == 0f) {
            return;
        }

        Camera cam = getApplication().getCamera();
        Vector3f forward = cam.getDirection().clone().setY(0f).normalizeLocal();
        Vector3f right = cam.getLeft().clone().setY(0f).normalizeLocal().negateLocal();

        float step = tpf * EDGE_SPEED * (zoom / 150f);
        focusTarget.addLocal(right.mult(pushX * step));
        focusTarget.addLocal(forward.mult(pushY * step));

        float span = BattleMap.span();
        focusTarget.x = Math.max(0f, Math.min(span, focusTarget.x));
        focusTarget.z = Math.max(0f, Math.min(span, focusTarget.z));
    }

    /**
     * Zooms while holding the point under the cursor still.
     *
     * Under parallel projection the visible extent scales exactly with zoom, so
     * keeping a world point fixed on screen is one multiplication: move the
     * focus toward or away from that point by the same ratio the zoom changed.
     * Zooming about the screen centre instead makes the player chase whatever
     * they were looking at.
     */
    private void zoomAtCursor(float factor) {
        float before = zoomTarget;
        setZoomTarget(zoomTarget * factor);
        float ratio = zoomTarget / before;
        if (Math.abs(ratio - 1f) < 1e-4f) {
            return;
        }

        Vector2f cursor = getApplication().getInputManager().getCursorPosition();
        if (minimap != null && minimap.contains(cursor.x, cursor.y)) {
            return;
        }
        Vector3f anchor = Picker.groundPoint(getApplication().getCamera(), cursor, map);
        if (anchor == null) {
            return;
        }

        focusTarget.x = anchor.x + (focusTarget.x - anchor.x) * ratio;
        focusTarget.z = anchor.z + (focusTarget.z - anchor.z) * ratio;

        float span = BattleMap.span();
        focusTarget.x = Math.max(0f, Math.min(span, focusTarget.x));
        focusTarget.z = Math.max(0f, Math.min(span, focusTarget.z));
    }

    private void rebuildFields() {
        if (villageFields != null) {
            villageFields.removeFromParent();
        }
        villageFields = SettlementMesh.buildFields(
                getApplication().getAssetManager(), map, settlements);
        worldNode.attachChild(villageFields);
        builtFieldRevision = SettlementMesh.fieldRevision(settlements);
    }

    private void rebuildPeople() {
        if (villagePeople != null) {
            villagePeople.removeFromParent();
        }
        villagePeople = SettlementMesh.buildPeople(
                getApplication().getAssetManager(), map, settlements);
        worldNode.attachChild(villagePeople);
    }

    /**
     * Plays work sounds only for work the player can see.
     *
     * Earshot is tied to the view rather than to a fixed distance: zoomed out
     * over the whole region, every woodcutter chopping at once is a rattle, and
     * zoomed in on one village its own woodcutter should be audible.
     */
    private void playNearbyWork() {
        for (float[] at : settlements.drainChopEvents()) {
            float dx = at[0] - focus.x;
            float dz = at[1] - focus.z;
            if (dx * dx + dz * dz < zoom * zoom) {
                Sfx.play(Sfx.Cue.CHOP);
                return;
            }
        }
    }

    /**
     * Collects what belongs on the minimap.
     *
     * Faction colour rather than a legend: the player already reads red and
     * blue on the field, and a second vocabulary for the same information would
     * be one to learn for nothing. Sizes carry importance - a captain has to be
     * findable without hunting for him.
     */
    private void refreshMinimapMarkers() {
        java.util.List<float[]> dots = new java.util.ArrayList<>();

        for (Settlement s : settlements.all()) {
            ColorRGBA c = s.owner.colour();
            dots.add(new float[]{s.x, s.z, c.r, c.g, c.b, 4.5f});
        }
        for (Settlement s : settlements.all()) {
            ColorRGBA c = s.owner.colour();
            for (Settlement.Villager v : s.villagers) {
                dots.add(new float[]{v.x, v.z, c.r * 0.8f, c.g * 0.8f, c.b * 0.8f, 1.6f});
            }
        }
        ColorRGBA own = Faction.PLAYER.colour();
        for (Warband.Soldier s : band.soldiers()) {
            if (s.deserted) {
                dots.add(new float[]{s.x, s.z, 0.55f, 0.55f, 0.55f, 2.0f});
            } else {
                dots.add(new float[]{s.x, s.z, own.r, own.g, own.b, 2.2f});
            }
        }
        dots.add(new float[]{band.x, band.z, 1.0f, 0.88f, 0.22f, 4.0f});

        minimap.updateMarkers(dots);
    }
}
