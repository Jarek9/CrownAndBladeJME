package com.crownandblade.ui;

import com.crownandblade.audio.Ambience;
import com.crownandblade.audio.Sfx;
import com.crownandblade.audio.Soundtrack;
import com.crownandblade.core.Campaign;
import com.crownandblade.core.Config;
import com.crownandblade.core.GameClock;
import com.crownandblade.core.I18n;
import com.crownandblade.core.ScreenManager;
import com.crownandblade.render.ProjectileMesh;
import com.crownandblade.render.Sprites;
import com.crownandblade.render.TerrainMesh;
import com.crownandblade.render.FaunaMesh;
import com.crownandblade.render.WorldSprites;
import com.crownandblade.render.RemnantMesh;
import com.crownandblade.render.SettlementMesh;
import com.crownandblade.render.VegetationMesh;
import com.crownandblade.render.WarbandMesh;
import com.crownandblade.render.Precipitation;
import com.crownandblade.world.Fauna;
import com.crownandblade.world.RegionTraits;
import com.crownandblade.world.Vegetation;
import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Faction;
import com.crownandblade.world.Conflict;
import com.crownandblade.world.Region;
import com.crownandblade.world.Remnants;
import com.crownandblade.world.Settlement;
import com.crownandblade.world.Settlements;
import com.crownandblade.world.Snapshot;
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
    private static final String IN_FX = "cnb-battle-fx";
    private static final String IN_COUNTER = "cnb-battle-counter";
    /** The finishing pass, kept on or off for the whole session. */
    private static boolean lookEffects = true;
    private com.jme3.post.FilterPostProcessor post;
    private com.crownandblade.render.DioramaFilter diorama;
    private com.crownandblade.render.ContactFilter contact;
    private com.jme3.post.filters.SoftBloomFilter bloom;
    /** How thick the ground mist lies, 0..1, eased toward the season's. */
    private float mist;
    private static final String IN_CAMP = "cnb-battle-camp";
    private static final String IN_RECRUIT = "cnb-battle-recruit";
    private static final String IN_FOOD = "cnb-battle-food";
    private static final String IN_ARMS = "cnb-battle-arms";
    private static final String IN_PASSIVE = "cnb-battle-passive";
    private static final String IN_NEUTRAL = "cnb-battle-neutral";
    private static final String IN_AGGRESSIVE = "cnb-battle-aggressive";
    private static final String IN_FIND = "cnb-battle-find";
    private static final String IN_CONFIRM = "cnb-battle-confirm";
    private static final String IN_TRADE = "cnb-battle-trade";
    private static final String IN_PROMOTE = "cnb-battle-promote";
    private static final String IN_MERGE = "cnb-battle-merge";
    private static final String IN_NEXT = "cnb-battle-next";
    private static final String IN_NEWS = "cnb-battle-news";
    private static final String IN_HOLD = "cnb-battle-hold";
    private static final String IN_RESCUE = "cnb-battle-rescue";
    private static final String IN_PATROL = "cnb-battle-patrol";
    private static final String IN_RETREAT = "cnb-battle-retreat";
    private static final String IN_BURN = "cnb-battle-burn";
    private static final String IN_PIGEON = "cnb-battle-pigeon";
    private static final String IN_YES = "cnb-battle-yes";
    private static final String IN_MENU = "cnb-battle-menu";
    private static final String IN_NO = "cnb-battle-no";
    private static final String IN_HELP = "cnb-battle-help";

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

    /**
     * Closest zoom. Baked sprites are sharp up to about twice their native
     * size; nearer than this they would only get blurrier.
     */
    private static final float ZOOM_MIN = 14f;
    private static final float ZOOM_MAX = 420f;

    private final Campaign campaign;
    private final int region;
    private GameClock clock = new GameClock();
    private final Ambience ambience = new Ambience();

    private BattleMap map;
    private Vegetation vegetation;
    private Fauna fauna;
    private Settlements settlements;
    private Remnants remnants;
    private Weather weather = new Weather();
    private com.crownandblade.render.Birds birds;
    private com.crownandblade.render.Dust dust;
    private com.crownandblade.render.OrderMarker markers;
    private com.crownandblade.render.HealthBars healthBars;
    private com.crownandblade.render.Sparks sparks;
    private com.crownandblade.render.Battlefield battlefield;
    private float campTread;
    private com.crownandblade.render.Fireflies fireflies;
    private com.crownandblade.render.Haze haze;
    private com.crownandblade.render.Rainbow rainbow;
    /** Standing water, which is seen for longer than a short game day of drying; and how hard it has rained. */
    private float puddles, shower;
    /** Chips, clods, snow and spray knocked loose in a fight. */
    private com.crownandblade.render.Debris debris;
    /** Chance for the look of things only; nothing in the world depends on it. */
    private final java.util.Random fxRng = new java.util.Random();
    private static final ColorRGBA ATTACK_MARK = new ColorRGBA(0.95f, 0.15f, 0.10f, 1f);
    private com.crownandblade.render.Leaves leaves;
    private com.crownandblade.render.SmallLife smallLife;
    private com.crownandblade.render.OldAir oldAir;
    private float dryAir = 1f;
    /** Strength of the cloud shadows now shown, eased toward the weather's. */
    private float clouds = 0.22f;
    private com.crownandblade.render.Wind wind = new com.crownandblade.render.Wind(System.nanoTime());
    /** Rain and snow, moved on the card; built on the first frame. */
    private Precipitation precipitation;
    private RemnantMesh remnantMesh;
    private int builtRemnantRevision = Integer.MIN_VALUE;
    private ProjectileMesh arrows;
    private com.crownandblade.render.TreeFall treeFall;
    private com.crownandblade.render.Ripples ripples;
    private com.crownandblade.render.Storm storm;
    private com.crownandblade.render.Bolt bolt;
    private final com.crownandblade.render.Parting parting = new com.crownandblade.render.Parting();
    private com.crownandblade.render.Splashes splashes;
    private float arrowCooldown;
    private Node worldNode;
    private Node ui;
    private Node terrain;
    private com.jme3.material.Material ground;
    private Geometry surround;
    private FaunaMesh wildlife;
    private com.crownandblade.render.TrackTexture trackTexture;
    private com.crownandblade.render.FloodTexture floodTexture;
    /** The flood news already given: 0 none, 1 the rivers are up. */
    private int floodNews;
    private VegetationMesh forest;
    private GameClock.Season builtSeason;
    private TopBar topBar;
    private float tipTimer;
    private int tipIndex;
    private Minimap minimap;
    private StatsPanel stats;
    /** The balance of the fight the player's band is in. */
    private ForceBar forces;
    private Picker.Pick selection;
    private float statsTimer;
    private float faunaTimer;

    private final Vector3f focus = new Vector3f();
    private final Vector3f focusTarget = new Vector3f();
    private boolean draggingMinimap;
    private float zoom = 45f;
    /** Terrain height under the focus, eased; the camera looks at it. */
    private float focusGround;
    private float zoomTarget = 45f;
    private float width, height, fontSize;

    private GameClock.Season shownSeason;
    private long shownClockKey = Long.MIN_VALUE;

    private Region regionState;
    private Warband band;
    private Geometry bandGeom;
    /**
     * A captain of his is selected. Right-click orders go to the commanded
     * band only while it is: a click on empty ground lets go of him, and
     * from then on the right button does nothing until he is picked again.
     * A new game starts with the lord in hand.
     */
    private boolean captainSelected = true;
    /** Real time of the last "pick a captain first" hint, to not repeat it. */
    private float noCaptainHintAt = -10f;

    /** The band orders go to: the lord's own, or a lieutenant's. */
    private Warband commanded;
    private float realTime;
    private Sprites sprites;
    private WorldSprites worldSprites;
    private CommandBar commandBar;
    private TradePanel trade;
    private MessageLog log;
    private HudText outcome, outcomeHint;
    private boolean finished;
    private float soundCooldown, clashCooldown, punchCooldown;
    private static final String IN_ORDER = "cnb-battle-order";
    private static final String IN_SHIFT = "cnb-battle-shift";
    /** Shift held: a right-click move becomes a forced march. */
    private boolean shiftHeld;

    private final ActionListener actions = new ActionListener() {
        @Override
        public void onAction(String name, boolean pressed, float tpf) {
            if (IN_SHIFT.equals(name)) {
                shiftHeld = pressed;
                return;
            }
            if (intro >= 0f) {
                // Any key or click during the opening flight ends it; that
                // press does nothing else.
                if (pressed) {
                    endIntro();
                }
                return;
            }
            // While the menu is up, the map behind it does not take clicks;
            // nor does it under the dock or the top bar.
            if ((IN_MINIMAP.equals(name) || IN_ORDER.equals(name)) && pressed && overInterface()) {
                return;
            }
            // A click on a news line with a place goes there.
            if ((IN_MINIMAP.equals(name) || IN_ORDER.equals(name)) && pressed) {
                Vector2f c = getApplication().getInputManager().getCursorPosition();
                float[] at = log.placeAt(c.x, c.y);
                if (at != null) {
                    if (IN_MINIMAP.equals(name)) {
                        focusTarget.set(at[0], 0f, at[1]);
                        Sfx.play(Sfx.Cue.CLICK);
                    }
                    return;
                }
            }
            if (IN_MINIMAP.equals(name)) {
                // Only a press that starts over the minimap begins a drag, so
                // releasing the button elsewhere never yanks the view.
                Vector2f cursor = getApplication().getInputManager().getCursorPosition();
                // A bell marker at the edge: go and see.
                Settlement ringing = pressed && alarms != null ? alarms.hit(cursor.x, cursor.y) : null;
                if (ringing != null) {
                    focusTarget.set(ringing.x, 0f, ringing.z);
                    Sfx.play(Sfx.Cue.CLICK);
                    return;
                }
                boolean overMinimap = minimap.contains(cursor.x, cursor.y);
                draggingMinimap = pressed && overMinimap;
                if (draggingMinimap) {
                    focusTarget.set(minimap.worldAt(cursor.x, cursor.y));
                } else if (pressed && !overMinimap) {
                    selection = pickAt(cursor);
                    // Clicking one of his own captains - the lord or a
                    // lieutenant - puts that band under command.
                    // Only one of his own captains counts: with a rival's
                    // captain picked to look at, the right button must not
                    // still be steering the lord.
                    captainSelected = selection.kind == Picker.Kind.CAPTAIN
                            && selection.band != null && selection.band.faction == band.faction;
                    if (captainSelected) {
                        commanded = selection.band;
                    }
                    Sfx.play(selection.isEmpty() ? Sfx.Cue.HOVER : Sfx.Cue.CLICK);
                    refreshStats();
                }
                return;
            }
            if (IN_ORDER.equals(name) && pressed && !finished && band.alive()) {
                if (!captainSelected) {
                    if (realTime - noCaptainHintAt > 4f) {
                        noCaptainHintAt = realTime;
                        log.post(I18n.get("msg.nocaptain"));
                    }
                    return;
                }
                Vector2f cursor = getApplication().getInputManager().getCursorPosition();
                if (minimap.contains(cursor.x, cursor.y)) {
                    Vector3f at = minimap.worldAt(cursor.x, cursor.y);
                    Warband to = commanded();
                    markers.mark(at.x, at.z, to.faction.colour());
                    dispatch(to, () -> {
                        if (to.alive() && !to.dissolved) {
                            regionState.endPatrol(to);
                            to.orderMove(at.x, at.z);
                        }
                    });
                } else {
                    order(pickAt(cursor));
                }
                Sfx.play(Sfx.Cue.CLICK);
                return;
            }
            if (!pressed) {
                return;
            }
            switch (name) {
                case IN_HELP:
                    if (help.isOpen()) {
                        closeHelp();
                    } else if (!menu.isOpen() && !finished) {
                        openHelp();
                    }
                    break;
                case IN_BACK:
                    if (help.isOpen()) {
                        closeHelp();
                    } else if (trade.isOpen()) {
                        trade.close();
                    } else if (finished) {
                        leave();
                    } else if (menu.isOpen()) {
                        closeMenu();
                    } else {
                        openMenu();
                    }
                    break;
                case IN_SAVE:
                    if (!finished) {
                        saveBattle();
                    }
                    break;
                case IN_PROMOTE:
                    command(CommandBar.Command.PROMOTE);
                    break;
                case IN_MERGE:
                    command(CommandBar.Command.MERGE);
                    break;
                case IN_NEWS:
                    command(CommandBar.Command.NEWS);
                    break;
                case IN_HOLD:
                    command(CommandBar.Command.HOLD);
                    break;
                case IN_PATROL:
                    if (!finished && commanded() != null) {
                        Warband rider = commanded();
                        dispatch(rider, () -> patrol(rider, null));
                    }
                    break;
                case IN_RESCUE:
                    rescue();
                    break;
                case IN_BURN:
                    burnBridge();
                    break;
                case IN_RETREAT:
                    command(CommandBar.Command.RETREAT);
                    break;
                case IN_NEXT:
                    command(CommandBar.Command.NEXT);
                    break;
                case IN_PIGEON:
                    command(CommandBar.Command.PIGEON);
                    break;
                case IN_YES:
                case IN_NO:
                    if (regionState.diplomacy.pendingOffer() != null) {
                        boolean yes = IN_YES.equals(name);
                        regionState.diplomacy.answer(yes, band);
                        if (!yes) {
                            log.post(I18n.get("msg.offerdeclined"));
                        }
                    }
                    break;
                case IN_TRADE:
                    if (trade.isOpen()) {
                        trade.close();
                    } else {
                        command(CommandBar.Command.TRADE);
                    }
                    break;
                case IN_PAUSE:
                    clock.togglePause();
                    break;
                case IN_MENU: {
                    // The command buttons with their keys, shown or hidden;
                    // the choice is remembered between games.
                    boolean show = !commandBar.isVisible();
                    commandBar.setVisible(show);
                    Config.set(KEY_MENU, Boolean.toString(show));
                    Config.save();
                    break;
                }
                case IN_FASTER:
                    clock.faster();
                    break;
                case IN_SLOWER:
                    clock.slower();
                    break;
                case IN_MUTE:
                    Sfx.setMuted(!Sfx.isMuted());
                    break;
                case IN_COUNTER:
                    com.crownandblade.core.Quality.count(!com.crownandblade.core.Quality.counted());
                    break;
                case IN_FX:
                    // F7: the finishing pass on or off - for slow machines,
                    // or for anyone who wants the plain picture.
                    lookEffects = !lookEffects;
                    if (diorama != null) {
                        diorama.setEnabled(lookEffects);
                        contact.setEnabled(lookEffects);
                        bloom.setEnabled(lookEffects);
                    }
                    log.post(I18n.get(lookEffects ? "msg.fx.on" : "msg.fx.off"));
                    break;
                case IN_FONT:
                    // F steps through the interface themes: every panel,
                    // rule and line of text changes together.
                    UiStyle.cycleHud();
                    log.refreshColour();
                    outcome.refreshColour();
                    outcomeHint.refreshColour();
                    commandBar.refreshColours();
                    topBar.refreshColour();
                    menu.refreshColours();
                    stats.refreshColours();
                    log.post(I18n.get("msg.theme", I18n.get(UiStyle.themeKey())));
                    break;
                case IN_CAMP:
                    command(CommandBar.Command.CAMP);
                    break;
                case IN_RECRUIT:
                    command(CommandBar.Command.RECRUIT);
                    break;
                case IN_FOOD:
                    command(CommandBar.Command.FOOD);
                    break;
                case IN_ARMS:
                    command(CommandBar.Command.ARMS);
                    break;
                case IN_PASSIVE:
                    command(CommandBar.Command.PASSIVE);
                    break;
                case IN_NEUTRAL:
                    command(CommandBar.Command.NEUTRAL);
                    break;
                case IN_AGGRESSIVE:
                    command(CommandBar.Command.AGGRESSIVE);
                    break;
                case IN_FIND:
                    command(CommandBar.Command.FIND);
                    break;
                case IN_CONFIRM:
                    if (finished) {
                        leave();
                    }
                    break;
                default:
                    break;
            }
        }
    };

    private final AnalogListener analog = new AnalogListener() {
        @Override
        public void onAnalog(String name, float value, float tpf) {
            if (intro >= 0f) {
                endIntro();
                return;
            }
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
        this(campaign, region, null);
    }

    /** A battle resumed from a save, exactly where it was left. */
    public BattleState(Campaign campaign, int region, Snapshot resume) {
        this.campaign = campaign;
        this.region = region;
        this.resume = resume;
    }

    private final Snapshot resume;
    private GameMenu menu;
    private boolean pausedByMenu;
    private static final String IN_SAVE = "cnb-battle-save";

    @Override
    protected void initialize(Application app) {
        width = app.getCamera().getWidth();
        height = app.getCamera().getHeight();
        UiStyle.fit(height);
        fontSize = Math.max(16f, height * 0.026f);
        Soundtrack.play(Soundtrack.Mood.BATTLE);

        // The region is built over several frames behind a loading screen,
        // one stage a frame, so the screen can say how far it has got
        // instead of the window hanging on the world map for seconds.
        world = new WorldMap(campaign.worldSeed());
        loader = new LoadingScreen(((SimpleApplication) app).getGuiNode(), app.getAssetManager(),
                width, height, fontSize, world, campaign, region, STAGES[0], savedState());
        loadStage = -1;
    }

    /**
     * For a battle resumed from a save, how it stood when it was saved - the
     * date, the share of the land won, the villages held and the band - so
     * the loading screen reminds the player where he left off. Empty for a
     * new battle.
     */
    private java.util.List<String> savedState() {
        java.util.List<String> lines = new java.util.ArrayList<>();
        if (resume == null || resume.state == null || resume.clock == null) {
            return lines;
        }
        GameClockFacts c = new GameClockFacts(resume);
        lines.add(I18n.get("load.saved", I18n.get("hud.clock", c.year, I18n.get(c.seasonKey), c.day)));
        lines.add(I18n.get("hud.conquest", Math.round(resume.state.conquest() * 100f),
                Math.round(Region.VICTORY_SHARE * 100f)));
        int held = 0, total = 0;
        for (Settlement s : resume.settlements.all()) {
            if (resume.state.reachable(s)) {
                total++;
                if (s.owner == Faction.PLAYER) {
                    held++;
                }
            }
        }
        lines.add(I18n.get("summary.villages", held, total));
        Warband b = resume.state.player;
        if (b != null && b.alive()) {
            lines.add(I18n.get("load.savedband", b.strength(), Math.round(b.food)));
        }
        // The top bar's phrases start in lower case; on the board each is a line of its own.
        lines.replaceAll(l -> l.isEmpty() ? l : Character.toUpperCase(l.charAt(0)) + l.substring(1));
        return lines;
    }

    /** The saved clock's date, read once. */
    private static final class GameClockFacts {
        final int year, day;
        final String seasonKey;

        GameClockFacts(com.crownandblade.world.Snapshot s) {
            year = s.clock.year();
            day = s.clock.dayOfSeason();
            seasonKey = s.clock.season().key();
        }
    }

    /** What the loading screen says each stage is doing, and its share of the wait. */
    private static final String[] STAGES = {"load.land", "load.shadows", "load.terrain", "load.tracks",
        "load.scenery", "load.band"};

    /**
     * Each stage's share of the wait, as measured: painting the ground is
     * most of it, so it runs a band of rows a frame and the bar moves on
     * through it rather than stopping.
     */
    private static final float[] STAGE_WEIGHTS = {0.22f, 0.05f, 0.50f, 0.06f, 0.15f, 0.02f};

    /** Rows of the ground's texture painted in one frame while loading. */
    private static final int PAINT_ROWS = 160;

    /** The ground's texture being painted while loading. */
    private com.crownandblade.render.TerrainTexture.Painter groundPainter;

    /** The campaign chart, needed while the region is built. */
    private WorldMap world;
    /** Shown while the region is built; null once it is ready. */
    private LoadingScreen loader;
    /** The stage just run; -1 before the first. */
    private int loadStage;

    // ---------------------------------------------------------------- intro

    /*
     * A new battle opens with the camera high over the whole region, the
     * way a general first sees a country on the map, and glides down onto
     * the player's band in a couple of seconds: the lie of the land first,
     * then the men. Any key, click or turn of the wheel lands it at once.
     */
    private static final float INTRO_SECONDS = 2.4f;
    private static final float INTRO_ZOOM = 300f;

    /** Seconds into the opening flight; negative when there is none. */
    private float intro = -1f;
    private float introZoomEnd;

    private void startIntro() {
        intro = 0f;
        introZoomEnd = zoomTarget;
        float half = BattleMap.span() * 0.5f;
        focus.set(half, 0f, half);
        focusTarget.set(focus);
        zoom = zoomTarget = INTRO_ZOOM;
        focusGround = Math.max(0f, map.elevationAt(half, half));
        applyCamera();
        showIntroNames();
        ambience.setAltitude(1f);
        Sfx.play(Sfx.Cue.GUST, 0.8f);
    }

    /** The villages' names over the land during the opening flight, as on a chart. */
    private final java.util.List<Label> introNames = new java.util.ArrayList<>();
    private final java.util.List<Settlement> introPlaces = new java.util.ArrayList<>();

    private void showIntroNames() {
        for (Settlement s : settlements.all()) {
            Label l = new Label(s.name);
            Type.set(l, fontSize * 1.05f);
            l.setInsets(UiStyle.insets(2f, 8f, 2f, 8f));
            l.setBackground(new com.simsilica.lemur.component.QuadBackgroundComponent(
                    new ColorRGBA(0.05f, 0.04f, 0.03f, 0.5f)));
            ui.attachChild(l);
            introNames.add(l);
            introPlaces.add(s);
        }
    }

    /**
     * Places the names over their villages and fades them: in over the
     * first moments, out as the camera comes down, gone on landing.
     */
    private void placeIntroNames(float t) {
        float alpha = Math.min(1f, intro / 0.35f) * (1f - smooth(0.55f, 0.9f, t));
        Camera cam = getApplication().getCamera();
        Vector3f at = new Vector3f();
        for (int i = 0; i < introNames.size(); i++) {
            Label l = introNames.get(i);
            Settlement s = introPlaces.get(i);
            at.set(s.x, Math.max(0f, map.elevationAt(s.x, s.z)) + 6f, s.z);
            Vector3f sp = cam.getScreenCoordinates(at);
            float low = commandBar != null && commandBar.isVisible() ? commandBar.height() : 0f;
            float high = height - (topBar != null ? topBar.height() : 0f);
            if (alpha <= 0.01f || sp.z < 0f || sp.z > 1f || sp.y < low + fontSize * 0.5f
                    || sp.y + fontSize * 2.5f > high) {
                l.setCullHint(com.jme3.scene.Spatial.CullHint.Always);
                continue;
            }
            l.setCullHint(com.jme3.scene.Spatial.CullHint.Inherit);
            // The owner's colour, lightened so it reads against the land.
            ColorRGBA c = s.owner.colour();
            l.setColor(new ColorRGBA(Math.min(1f, 0.38f + c.r * 0.8f), Math.min(1f, 0.38f + c.g * 0.8f),
                    Math.min(1f, 0.38f + c.b * 0.8f), alpha));
            l.setShadowColor(new ColorRGBA(0f, 0f, 0f, 0.85f * alpha));
            ((com.simsilica.lemur.component.QuadBackgroundComponent) l.getBackground())
                    .setColor(new ColorRGBA(0.05f, 0.04f, 0.03f, 0.5f * alpha));
            Vector3f size = l.getPreferredSize();
            l.setLocalTranslation(Math.round(sp.x - size.x * 0.5f), Math.round(sp.y + size.y), 9f);
        }
    }

    private void clearIntroNames() {
        for (Label l : introNames) {
            l.removeFromParent();
        }
        introNames.clear();
        introPlaces.clear();
    }

    private static float smooth(float a, float b, float x) {
        float t = Math.max(0f, Math.min(1f, (x - a) / (b - a)));
        return t * t * (3f - 2f * t);
    }

    private void stepIntro(float tpf) {
        intro += Math.min(tpf, 0.05f);
        float t = Math.min(1f, intro / INTRO_SECONDS);
        float e = t * t * (3f - 2f * t);
        float half = BattleMap.span() * 0.5f;
        Warband b = commanded();
        float bx = b.captain.alive() ? b.x() : half, bz = b.captain.alive() ? b.z() : half;
        // Zoom falls along a log curve, so the descent feels even all the
        // way down instead of crawling at the end; the view slides across
        // a little ahead of it, so the band is in the middle on landing.
        float slide = Math.min(1f, e * 1.25f);
        focus.set(half + (bx - half) * slide, 0f, half + (bz - half) * slide);
        focusTarget.set(focus);
        zoom = zoomTarget = (float) (INTRO_ZOOM * Math.pow(introZoomEnd / INTRO_ZOOM, e));
        applyCamera();
        placeIntroNames(t);
        ambience.setAltitude(1f - e);
        if (t >= 1f) {
            intro = -1f;
            clearIntroNames();
            ambience.setAltitude(0f);
        }
    }

    private void endIntro() {
        intro = -1f;
        clearIntroNames();
        ambience.setAltitude(0f);
        Warband b = commanded();
        if (b.captain.alive()) {
            focusTarget.set(b.x(), 0f, b.z());
        }
        zoomTarget = introZoomEnd;
    }

    /** True until the region is built and the battle takes input. */
    public boolean isLoading() {
        return !isInitialized() || loader != null;
    }

    /**
     * One step of building the region, run once a frame while the loading
     * screen is up. The first frame only shows the screen.
     *
     * @return true while there is more to build
     */
    private boolean loadStep() {
        Application app = getApplication();
        boolean again = false;
        if (loadStage >= 0 && loadStage < STAGES.length) {
            switch (loadStage) {
                case 0:
                    loadLand(app);
                    break;
                case 1:
                    groundPainter = TerrainMesh.painter(map, settlements.mask());
                    break;
                case 2:
                    again = groundPainter.paint(PAINT_ROWS);
                    break;
                case 3:
                    loadTerrain(app);
                    break;
                case 4:
                    loadScenery(app);
                    break;
                default:
                    loadBand(app);
                    break;
            }
        }
        if (!again && loadStage < STAGES.length) {
            loadStage++;
        }
        if (loadStage >= STAGES.length) {
            if (prime()) {
                return true;
            }
            loader.detach();
            loader = null;
            world = null;
            bindInputs();
            if (resume == null) {
                startIntro();
            }
            return false;
        }
        float done = before(loadStage);
        if (loadStage == 2 && groundPainter != null) {
            done += STAGE_WEIGHTS[2] * groundPainter.progress();
        }
        loader.progress(done, STAGES[loadStage]);
        return true;
    }

    private com.crownandblade.render.Primer primer;
    private int primed;

    /** Has the card compile every shader the game will want, a few frames long, before the loading screen goes. */
    private boolean prime() {
        if (primed >= 5) {
            primer.node().removeFromParent();
            primer = null;
            return false;
        }
        if (primer == null) {
            primer = new com.crownandblade.render.Primer(getApplication().getAssetManager());
            worldNode.attachChild(primer.node());
        }
        // With shadows and without, with something to see in the water and without.
        Camera eye = getApplication().getCamera();
        if (sunlight != null) {
            sunlight.update(new com.jme3.math.Vector4f(1f, 0f, 0.5f, 0f), focus.x, focusGround, focus.z, zoom, zoom, primed < 3);
        }
        if (reflections != null) {
            reflections.show(eye, focus.x, focusGround, focus.z, zoom, zoom, primed < 2 || primed == 4);
        }
        primed++;
        return true;
    }

    /** The share of the wait that is over when a stage begins. */
    private static float before(int stage) {
        float done = 0f;
        for (int k = 0; k < stage; k++) {
            done += STAGE_WEIGHTS[k];
        }
        return done;
    }

    /** The map, the villages, the houses and the bands. */
    private void loadLand(Application app) {
        map = new BattleMap(world, campaign, region);

        worldNode = new Node("battle-world");
        ((SimpleApplication) app).getRootNode().attachChild(worldNode);

        int difficulty = Campaign.column(region) + Campaign.row(region);
        traits = RegionTraits.of(campaign, region);
        if (resume != null) {
            // The saved world as it was: same map object, same villages,
            // same armies; only the function hooks are wired again.
            map = resume.map;
            settlements = resume.settlements;
            remnants = resume.remnants;
            regionState = resume.state;
            regionState.rewire();
            clock = resume.clock;
            weather = resume.weather;
        } else {
            settlements = new Settlements(map, campaign.regionSeed(region), Region.villageCount(difficulty));
            // Before the region is laid out: its traits decide how many ore
            // outcrops it has.
            settlements.setTraits(traits);
            remnants = new Remnants();
            settlements.setRemnants(remnants);
            regionState = new Region(map, settlements, remnants, campaign.regionSeed(region), difficulty);
            // A new battle here supersedes whatever battle the slot held.
            Campaign.battleFile(campaign.slot()).delete();
        }
        band = regionState.player;
        if (resume == null) {
            // Veterans of the last region, and men drawn by the lord's name:
            // one more for every two regions taken, up to four.
            int renown = Math.min(4, campaign.conqueredCount() / 2);
            int came = band.welcome(campaign.retinue(), renown);
            arrivals = new int[]{came, renown};
            // The band marches in from the side it came from on the world
            // map and makes camp where it was to wake up.
            float[] way = campaign.approach(region);
            marchingIn = regionState.marchIn(way[0], way[1]);
        }
        // The region's character, set again on every load: it bends the
        // soil, the winters, the rain and the outlaws while the game runs.
        settlements.setTraits(traits);
        regionState.setTraits(traits);
        weather.setRainfall(traits.rainfall());

    }

    /** The ground: its mesh, its wear, its floods and streams. */
    private void loadTerrain(Application app) {
        terrain = TerrainMesh.build(app.getAssetManager(), map, groundPainter);
        ground = TerrainMesh.paint(terrain);
        meadow = new com.crownandblade.render.Meadow(app.getAssetManager(), map, new com.crownandblade.render.Meadow.Turf(groundPainter));
        worldNode.attachChild(meadow.node());
        groundPainter = null;
        trackTexture = new com.crownandblade.render.TrackTexture();
        map.tracks().setGround(settlements.mask());
        trackTexture.update(0f, map.tracks(), settlements, false);
        ground.setTexture("WearMap", trackTexture.texture());
        if (map.riverCount() > 0) {
            // Rivers can rise over their meadows: the ground shader draws the water.
            floodTexture = new com.crownandblade.render.FloodTexture();
            floodTexture.update(regionState.floods());
            ground.setTexture("FloodMap", floodTexture.texture());
            // And they run downhill: the ripples drift with the stream.
            ground.setTexture("FlowMap", com.crownandblade.render.FlowTexture.build(map));
        }
        worldNode.attachChild(terrain);

    }

    /** The land round the region, the woods and the animals. */
    private void loadScenery(Application app) {
        surround = TerrainMesh.buildSurround(app.getAssetManager(), world, campaign, region);
        worldNode.attachChild(surround);

        // Normally finished in the background long before this point.
        sprites = Sprites.get();

        vegetation = resume != null ? resume.vegetation
                : new Vegetation(map, settlements.mask(), campaign.regionSeed(region));
        map.setWoods(vegetation);
        wildfire = new com.crownandblade.world.Wildfire(vegetation, settlements, campaign.regionSeed(region));
        forest = new VegetationMesh();
        tilth = new com.crownandblade.render.Tilth(app.getAssetManager(), map);
        worldNode.attachChild(tilth.node());
        wildwood = new com.crownandblade.render.Wildwood(app.getAssetManager(), map, tilth);
        worldNode.attachChild(wildwood.node());
        forest.setWood(wildwood);
        rebuildAllPlants();
        builtSeason = clock.season();

        if (resume != null) {
            fauna = resume.fauna;
        } else {
            fauna = new Fauna(map, campaign.regionSeed(region) ^ 0x51ED270BL);
            fauna.settle(traits);
        }
    }

    /** The people on the field, the effects, the camera and the interface. */
    private void loadBand(Application app) {
        worldSprites = new WorldSprites(sprites, app.getAssetManager(), worldNode);
        worldSprites.setDogs(dogs);
        worldSprites.setMounts(mounts);
        worldSprites.setCarts(carts);
        com.crownandblade.render.Smoke smoke = new com.crownandblade.render.Smoke(app.getAssetManager());
        worldNode.attachChild(smoke.geometry());
        worldSprites.setSmoke(smoke);
        com.crownandblade.render.Flames flames = new com.crownandblade.render.Flames(app.getAssetManager());
        worldNode.attachChild(flames.geometry());
        worldSprites.setFlames(flames);
        com.crownandblade.render.Glow glow = new com.crownandblade.render.Glow(app.getAssetManager());
        worldNode.attachChild(glow.geometry());
        worldSprites.setGlow(glow);
        worldSprites.setFires(wildfire.burning());
        Sfx.setListener(app.getListener());
        wildlife = new FaunaMesh(sprites, app.getAssetManager(), worldNode);
        remnantMesh = new RemnantMesh(sprites, app.getAssetManager(), worldNode);
        battlefield = new com.crownandblade.render.Battlefield(sprites, app.getAssetManager(), worldNode, map);
        ground.setTexture("ScarMap", battlefield.texture());
        // Marks are not saved: the ground under a ruin was burnt before now.
        for (Settlement s : settlements.all()) {
            for (Settlement.House h : s.houses) {
                if (h.ruined) {
                    battlefield.scorch(h.x, h.z, 3.6f, 0.7f, false);
                }
            }
        }
        arrows = new ProjectileMesh(sprites, app.getAssetManager(), worldNode, map);
        treeFall = new com.crownandblade.render.TreeFall(wildwood, worldNode, map);
        ripples = new com.crownandblade.render.Ripples(app.getAssetManager(), map);
        worldNode.attachChild(ripples.geometry());
        storm = new com.crownandblade.render.Storm();
        bolt = new com.crownandblade.render.Bolt(app.getAssetManager());
        worldNode.attachChild(bolt.geometry());
        splashes = new com.crownandblade.render.Splashes(app.getAssetManager(), map);
        worldNode.attachChild(splashes.geometry());
        birds = new com.crownandblade.render.Birds(sprites, app.getAssetManager(), map, campaign.regionSeed(region));
        worldNode.attachChild(birds.node());
        dust = new com.crownandblade.render.Dust(app.getAssetManager(), map);
        worldNode.attachChild(dust.geometry());
        footprints = new com.crownandblade.render.Footprints(app.getAssetManager(), map);
        worldNode.attachChild(footprints.geometry());
        markers = new com.crownandblade.render.OrderMarker(app.getAssetManager(), map);
        worldNode.attachChild(markers.geometry());
        sparks = new com.crownandblade.render.Sparks(app.getAssetManager(), map);
        worldNode.attachChild(sparks.geometry());
        fireflies = new com.crownandblade.render.Fireflies(app.getAssetManager(), map);
        worldNode.attachChild(fireflies.geometry());
        haze = new com.crownandblade.render.Haze(app.getAssetManager(), map);
        worldNode.attachChild(haze.geometry());
        rainbow = new com.crownandblade.render.Rainbow(app.getAssetManager());
        worldNode.attachChild(rainbow.geometry());
        debris = new com.crownandblade.render.Debris(app.getAssetManager(), map);
        worldNode.attachChild(debris.geometry());
        healthBars = new com.crownandblade.render.HealthBars(app.getAssetManager(), map);
        worldNode.attachChild(healthBars.geometry());
        leaves = new com.crownandblade.render.Leaves(app.getAssetManager(), map);
        worldNode.attachChild(leaves.geometry());
        bridgeMesh = new com.crownandblade.render.BridgeMesh(app.getAssetManager(), map);
        worldNode.attachChild(bridgeMesh.node());
        worldSprites.setTimberwork(bridgeMesh);
        churchyards = new com.crownandblade.render.Churchyards(app.getAssetManager(), map);
        worldNode.attachChild(churchyards.node());
        worldSprites.setChurchyards(churchyards);
        woodland = new com.crownandblade.render.Woodland(app.getAssetManager(), map);
        worldNode.attachChild(woodland.node());
        worldSprites.setWoodland(woodland);
        pastures = new com.crownandblade.render.Pastures(app.getAssetManager(), map);
        worldNode.attachChild(pastures.node());
        worldSprites.setPastures(pastures);
        windmills = new com.crownandblade.render.Windmills(app.getAssetManager(), map);
        worldNode.attachChild(windmills.node());
        worldSprites.setWindmills(windmills);
        mines = new com.crownandblade.render.Mines(app.getAssetManager(), map);
        worldNode.attachChild(mines.node());
        worldSprites.setMines(mines);
        homesteads = new com.crownandblade.render.Homesteads(app.getAssetManager(), map);
        worldNode.attachChild(homesteads.node());
        worldSprites.setHomesteads(homesteads);
        rocks = new com.crownandblade.render.Rocks(app.getAssetManager(), map);
        worldNode.attachChild(rocks.node());
        worldSprites.setRocky(true);
        encampments = new com.crownandblade.render.Encampments(app.getAssetManager(), map);
        worldNode.attachChild(encampments.node());
        worldSprites.setEncampments(encampments);
        shores = new com.crownandblade.render.Shores(app.getAssetManager(), map);
        worldNode.attachChild(shores.node());
        worldSprites.setShores(shores);
        fens = new com.crownandblade.render.Fens(app.getAssetManager(), map);
        worldNode.attachChild(fens.node());
        worldSprites.setFens(fens);
        forts = new com.crownandblade.render.Forts(app.getAssetManager(), map);
        worldNode.attachChild(forts.node());
        worldSprites.setForts(forts);
        monuments = new com.crownandblade.render.Monuments(app.getAssetManager(), map);
        worldNode.attachChild(monuments.node());
        worldSprites.setMonuments(monuments);
        squares = new com.crownandblade.render.Squares(app.getAssetManager(), map);
        worldNode.attachChild(squares.node());
        worldSprites.setSquares(squares);
        bulwarks = new com.crownandblade.render.Bulwarks(app.getAssetManager(), map);
        worldNode.attachChild(bulwarks.node());
        worldSprites.setBulwarks(bulwarks);
        fleet = new com.crownandblade.render.Fleet(app.getAssetManager(), map);
        worldNode.attachChild(fleet.node());
        worldSprites.setFleet(fleet);
        watermills = new com.crownandblade.render.Watermills(app.getAssetManager(), map);
        worldNode.attachChild(watermills.node());
        worldSprites.setWatermills(watermills);
        tents = new com.crownandblade.render.Tents(app.getAssetManager(), map);
        worldNode.attachChild(tents.node());
        worldSprites.setTents(tents);
        wagons = new com.crownandblade.render.Wagons(app.getAssetManager(), map, WorldSprites.cartSize(), (float) com.crownandblade.render.bake.Structures.CART_WHEEL);
        worldNode.attachChild(wagons.node());
        worldSprites.setWagons(wagons);
        hearths = new com.crownandblade.render.Hearths(app.getAssetManager(), map);
        worldNode.attachChild(hearths.node());
        worldSprites.setHearths(hearths);
        cottages = new com.crownandblade.render.Cottages(app.getAssetManager(), map);
        worldNode.attachChild(cottages.node());
        worldSprites.setCottages(cottages);
        worldSprites.setTilth(tilth);
        beasts = new com.crownandblade.render.Beasts(app.getAssetManager(), map);
        worldNode.attachChild(beasts.node());
        worldSprites.setBeasts(beasts);
        com.crownandblade.render.Orchards orchards = new com.crownandblade.render.Orchards(app.getAssetManager(), map, tilth);
        worldNode.attachChild(orchards.node());
        worldSprites.setOrchards(orchards);
        waysides = new com.crownandblade.render.Waysides(app.getAssetManager(), map);
        worldNode.attachChild(waysides.node());
        jetties = new com.crownandblade.render.Jetties(app.getAssetManager(), map);
        worldNode.attachChild(jetties.node());
        worldSprites.setJetties(jetties);
        streams = new com.crownandblade.render.Streams(app.getAssetManager(), map);
        worldNode.attachChild(streams.node());
        oldAir = new com.crownandblade.render.OldAir(app.getAssetManager(), map);
        worldNode.attachChild(oldAir.node());
        smallLife = new com.crownandblade.render.SmallLife(app.getAssetManager(), map);
        worldNode.attachChild(smallLife.node());

        app.getViewPort().setBackgroundColor(new ColorRGBA(0.09f, 0.17f, 0.31f, 1f));
        // The finishing pass: smoothed edges, the model-on-a-table softening
        // and the colour grade.
        post = new com.jme3.post.FilterPostProcessor(app.getAssetManager());
        // Shade in the corners first, so that light added after it stays light.
        contact = new com.crownandblade.render.ContactFilter();
        contact.setEnabled(lookEffects);
        post.addFilter(contact);
        // Fire is drawn last of the world but before the finishing passes,
        // against the scene's own depth, so hills and houses hide it and it
        // is smoothed and graded with everything else.
        post.addFilter(new com.jme3.post.filters.TranslucentBucketFilter());
        // The scene is kept in floating point, so fire, sparks and glints are
        // brighter than white; this spreads that light round them.
        bloom = new com.jme3.post.filters.SoftBloomFilter();
        bloom.setGlowFactor(0.07f);
        bloom.setEnabled(lookEffects);
        post.addFilter(bloom);
        com.jme3.post.filters.FXAAFilter fxaa = new com.jme3.post.filters.FXAAFilter();
        fxaa.setSubPixelShift(1f / 4f);
        fxaa.setReduceMul(1f / 8f);
        post.addFilter(fxaa);
        diorama = new com.crownandblade.render.DioramaFilter();
        diorama.setEnabled(lookEffects);
        diorama.setFlames(flames);
        post.addFilter(diorama);
        app.getViewPort().addProcessor(post);
passes();

        // Open on the player's own camp: the first thing to see is what he
        // commands, not the middle of an empty map.
        focus.set(band.x(), 0f, band.z());
        if (resume != null) {
            focus.set(resume.focusX, 0f, resume.focusZ);
            zoom = zoomTarget = resume.zoom;
        }
        focusTarget.set(focus);
        focusGround = Math.max(0f, map.elevationAt(focus.x, focus.z));
        applyCamera();
        applySeasonTint();

        ui = new Node("battle-ui");
        ((SimpleApplication) app).getGuiNode().attachChild(ui);
        ui.attachChild(vignette(app.getAssetManager(), width, height));

        // One interface, one style: a strip across the top for the region and
        // the time, a dock along the bottom for the band and its orders, the
        // map in the corner, messages and selection in the open space between.
        topBar = new TopBar(ui, app.getAssetManager(), width, height, fontSize,
                Region.VICTORY_SHARE, Faction.PLAYER.colour());
        topBar.setRegion(I18n.get("battle.region", Campaign.label(region)));

        float mapSize = height * 0.24f;
        float margin = height * 0.02f;
        commandBar = new CommandBar(ui, app.getAssetManager(), width, fontSize,
                mapSize + margin * 2f, this::command);
        commandBar.setDefaultTip(I18n.get("tip.map"));
        boolean showDock = Boolean.parseBoolean(Config.get(KEY_MENU, "true"));
        commandBar.setVisible(showDock);

        // HudText hangs down from its position, so the log starts a line up.
        log = new MessageLog(ui, width * 0.02f, commandBar.height() + margin + fontSize * 1.1f, fontSize * 0.74f);

        trade = new TradePanel(ui, width, height, fontSize * 0.8f, text -> log.post(text));
        trade.setWorks(settlements);
        outcome = new HudText(ui, fontSize * 2.2f, 20f);
        outcomeHint = new HudText(ui, fontSize, 20f);
        refreshClockLabel();
        StringBuilder names = new StringBuilder();
        for (com.crownandblade.world.Rival r : regionState.rivals) {
            if (names.length() > 0) {
                names.append(", ");
            }
            names.append(r.band().captain.name).append(" (")
                    .append(I18n.get(r.band().faction.key())).append(')');
        }
        log.post(I18n.get("msg.start", names.toString()));
        if (arrivals != null && arrivals[0] > 0) {
            log.post(I18n.get("msg.retinue", arrivals[0], arrivals[1]));
        } else if (arrivals != null && arrivals[1] > 0) {
            log.post(I18n.get("msg.renown", arrivals[1]));
        }
        for (int i = 0; i < map.riverCount(); i++) {
            // The rivers, and where they can be crossed: the first thing a
            // general wants to know about a country.
            java.util.List<float[]> fords = map.fords(i);
            Settlement near = fords.isEmpty() ? null : nearestVillage(fords.get(0)[0], fords.get(0)[1]);
            log.post(I18n.get("msg.river", map.riverName(i), fords.size(), near == null ? "-" : near.name),
                    fords.isEmpty() ? -1f : fords.get(0)[0], fords.isEmpty() ? -1f : fords.get(0)[1]);
        }
        for (int i = 0; i < map.lakeCount(); i++) {
            float[] at = map.lakeAt(i);
            Settlement near = nearestVillage(at[0], at[1]);
            log.post(I18n.get("msg.lake", map.lakeName(i), near == null ? "-" : near.name), at[0], at[1]);
        }
        int beaconCount = 0;
        for (com.crownandblade.world.Landmarks.Site l : map.landmarks().all()) {
            if (l.kind == com.crownandblade.world.Landmarks.Kind.BEACON) {
                beaconCount++;
                continue;
            }
            // The old places: worth knowing before the first march.
            Settlement near = nearestVillage(l.x, l.z);
            log.post(I18n.get(l.kind.key() + ".found", l.name, near == null ? "-" : near.name), l.x, l.z);
        }
        if (beaconCount > 0) {
            log.post(I18n.get("msg.beacons", beaconCount));
        }
        int moors = Math.round(map.moorShare() * 100f);
        if (moors >= 4) {
            // Heather uplands: poor for the plough, good for sheep.
            log.post(I18n.get("msg.moor", moors));
        }
        int fens = Math.round(map.marshShare() * 100f);
        if (fens >= 2) {
            // Bogs: where an army slows, roads bend round, and summers bring fever.
            log.post(I18n.get("msg.marsh", fens));
        }
        for (RegionTraits.Trait t : traits.list()) {
            log.post(I18n.get("msg.trait", I18n.get(t.key()), I18n.get(t.key() + ".desc")));
        }

        alarms = new AlarmMarkers(ui, width, height, fontSize);
        minimap = new Minimap(app.getAssetManager(), map,
                width - mapSize - margin, margin, mapSize);

        // The fords flash once at the start: where this land can be crossed.

        for (float[] f : map.allFords()) {

            minimap.ping(f[0], f[1], new ColorRGBA(0.85f, 0.78f, 0.5f, 1f));

        }
        minimap.node().setLocalTranslation(0f, 0f, 10f);
        log.setOnPlaced(at -> minimap.ping(at[0], at[1], UiStyle.TEXT_HOT));
        log.setOnNewPlace(() -> newsBack = 0);
        ui.attachChild(minimap.node());

        stats = new StatsPanel(ui, width * 0.02f, height - topBar.height() - margin, fontSize * 0.8f);
        forces = new ForceBar(ui, width, height - topBar.height() - margin * 1.6f, fontSize * 0.85f);

        help = new KeysHelp(ui, app.getAssetManager(), width, height, fontSize);
        troubles = new VillageMarkers(ui, app.getAssetManager(), height);
        counter = new HudText(ui, fontSize * 0.75f, 6f);
        counter.setPosition(width * 0.5f, height - topBar.height() - margin * 0.3f);
        menu = new GameMenu(ui, app.getAssetManager(), width, height, fontSize,
                this::closeMenu, this::saveBattle, this::passes, () -> {
                    closeMenu();
                    leave();
                });
        if (resume != null) {
            log.post(I18n.get("msg.resumed"));
        }
    }

    private Label label(String text, float size, ColorRGBA colour, float y) {
        Label l = new Label(text);
        Type.set(l, size);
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

        // Look at the ground under the focus, not at sea level: on a high
        // plateau the old way put whatever the player centred on well up
        // toward the top of the screen.
        Vector3f look = new Vector3f(focus.x, focusGround, focus.z);
        Vector3f eye = look.add(new Vector3f(1f, 1.15f, 1f).normalizeLocal().mult(1200f));
        cam.setLocation(eye);
        cam.lookAt(look, Vector3f.UNIT_Y);
        if (diorama != null) {
            // Sharp at the ground in the middle of the view; the softening
            // scales with the zoom, so the look is the same at any height.
            diorama.setFocus(1200f, zoom * 1.25f);
        }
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
        ground.setColor("Color", tint);
        groundTint = tint;
        surround.getMaterial().setColor("Color", tint);
        bridgeTint = new ColorRGBA(0.5f + tint.r * 0.5f, 0.5f + tint.g * 0.5f, 0.5f + tint.b * 0.5f, 1f);
    }

    /**
     * How much snow lies: none outside winter, settling over its first days
     * and thawing over its last.
     */
    private float snowCover() {
        if (clock.season() != GameClock.Season.WINTER) {
            return 0f;
        }
        float p = clock.seasonProgress();
        return Math.min(1f, p * 5f) * Math.min(1f, (1f - p) * 6f);
    }

    private com.crownandblade.render.Footprints footprints;
    private final java.util.Random breathing = new java.util.Random(91);

    /**
     * Breath in the cold, close enough to be seen: all winter, and on the
     * frosty nights and mornings before it. Those who work, march or fight
     * breathe harder.
     */
    private void breathe(float tpf) {
        float cold = clock.season() == GameClock.Season.WINTER ? 0.65f + 0.35f * daylight.night()
                : clock.season() == GameClock.Season.AUTUMN ? frost(0f) * Math.max(daylight.night(), daylight.dawn()) : 0f;
        if (cold < 0.1f || clock.isPaused() || zoom > 62f) {
            return;
        }
        float reach = zoom * 1.2f, tall = com.crownandblade.render.WorldSprites.FIGURE_SCALE;
        for (Warband b : regionState.bands) {
            if (!b.alive() || Math.abs(b.x() - focus.x) > reach + 30f || Math.abs(b.z() - focus.z) > reach + 30f) {
                continue;
            }
            Warband.Captain c = b.captain;
            exhale(c, c.seenX(), c.seenZ(), c.mounted() ? 2.45f * tall : 1.62f * tall, cold, reach, tpf);
            for (Warband.Soldier s : b.soldiers()) {
                if (!s.hidden) {
                    exhale(s, s.x, s.z, 1.62f * tall, cold, reach, tpf);
                }
            }
        }
        for (Settlement s : settlements.all()) {
            if (Math.abs(s.x - focus.x) > reach + 90f || Math.abs(s.z - focus.z) > reach + 90f) {
                continue;
            }
            for (Settlement.Villager v : s.villagers) {
                exhale(v, v.x, v.z, 1.58f * tall, cold, reach, tpf);
            }
        }
        for (com.crownandblade.world.Mounts.Mount m : mounts.all()) {
            if (!m.gone && Math.abs(m.x - focus.x) < reach && Math.abs(m.z - focus.z) < reach && breathing.nextFloat() < tpf * 0.45f) {
                float[] way = com.crownandblade.render.WorldSprites.ahead(m.facing);
                dust.breathe(m.x + way[0] * 1.8f, map.elevationAt(m.x, m.z) + 1.45f * tall, m.z + way[1] * 1.8f,
                        way[0], way[1], 1.8f, cold);
            }
        }
    }

    private void exhale(com.crownandblade.world.Unit u, float x, float z, float mouth, float cold, float reach, float tpf) {
        if (!u.alive() || Math.abs(x - focus.x) > reach || Math.abs(z - focus.z) > reach) {
            return;
        }
        float often;
        switch (u.act) {
            case ATTACK:
            case WORK:
            case CARRY:
                often = 0.75f;
                break;
            case WALK:
                often = 0.6f;
                break;
            default:
                often = 0.35f;
                break;
        }
        if (breathing.nextFloat() >= tpf * often) {
            return;
        }
        if (u.act == com.crownandblade.world.Unit.Act.SIT) {
            mouth *= 0.62f;
        }
        float[] way = com.crownandblade.render.WorldSprites.ahead(u.facing);
        dust.breathe(x, map.elevationAt(x, z) + mouth, z, way[0], way[1], 1f, cold);
    }

    /**
     * Hoar frost on the grass: the cold nights of late autumn whiten it
     * before any snow falls, and in winter it shows wherever the snow lies
     * thin - at the start and the thaw.
     */
    private float frost(float snow) {
        float p = clock.seasonProgress();
        switch (clock.season()) {
            case AUTUMN:
                return Math.max(0f, (p - 0.65f) / 0.35f) * 0.7f;
            case WINTER:
                return 0.75f * (1f - snow * 0.8f);
            default:
                return 0f;
        }
    }

    private void refreshClockLabel() {
        // MessageFormat on every frame is pure garbage generation; the label
        // can only change when one of these four values does.
        long key = (((long) (clock.days() * 4) * 64 + clock.speed()) * 2
                + (clock.isPaused() ? 1 : 0)) * 512 + fauna.sheepCount() * 512 + settlements.population()
                + (long) (regionState.conquest() * 1000) * 31 + commanded().strength() * 7919L
                + (long) commanded().food * 104729L + commanded().boats * 7L + commanded().posture.ordinal() * 15485863L
                + System.identityHashCode(commanded()) * 31L
                + (long) regionState.diplomacy.truceLeft() * 999983L
                + (regionState.diplomacy.coalition() ? 104723L : 0L)
                + commanded().captain.health * 1000003L + Math.round(commanded().morale() * 20f) * 7907L
                + (commanded().holding ? 15731L : 0L) + (commanded().guarding() != null ? 24593L : 0L)
                + (regionState.patrolling(commanded()) ? 49157L : 0L) + (commanded().cold ? 7919L : 0L)
                + (commanded().forced ? 6271L : 0L) + armsKey(commanded()) * 92821L
                + groundState().hashCode() * 31L;
        if (key == shownClockKey) {
            return;
        }
        shownClockKey = key;

        Warband b = commanded();
        String clockText = I18n.get("hud.clock", clock.year(),
                I18n.get(clock.season().key()), clock.dayOfSeason())
                + "    " + I18n.get("hud.speed", clock.speed());
        String ground = groundState();
        if (!ground.isEmpty()) {
            clockText += "    " + I18n.get(ground);
        }
        String warn = clock.isPaused() ? I18n.get("hud.paused")
                : (regionState.diplomacy.atPeace() ? I18n.get("hud.truce",
                        Math.round(regionState.diplomacy.truceLeft())) : "");
        if (regionState.diplomacy.coalition() && !clock.isPaused()) {
            warn = warn.isEmpty() ? I18n.get("hud.coalition") : warn + "   " + I18n.get("hud.coalition");
        }
        topBar.update(clockText, regionState.conquest() / 1f,
                I18n.get("hud.conquest", Math.round(regionState.conquest() * 100f),
                        Math.round(Region.VICTORY_SHARE * 100f)), warn);

        String who = b.captain.name.isEmpty() ? I18n.get(b.lieutenant ? "stats.lieutenant" : "stats.captain")
                : b.captain.name;
        // The posture is lit on its button below, so its line makes way for
        // what the men carry - which otherwise took a click on every soldier:
        // the arms in hand on one line, the bare hands and spares on the next.
        int[] arms = armsCount(b);
        String extra = (arms[3] > 0 ? I18n.get("hud.unarmed", arms[3]) : "")
                + (b.storedArms() > 0 ? (arms[3] > 0 ? ", " : "") + I18n.get("hud.spare", b.storedArms()) : "");
        String body = I18n.get("hud.army", b.strength(), Math.round(b.food))
                + ", " + I18n.get("hud.morale", Math.round(b.morale() * 100f))
                + "\n" + joinLines(armsLine(arms), extra)
                + (regionState.patrolling(b) ? "\n" + I18n.get("hud.patrol") : "")
                + (b.guarding() != null ? "\n" + I18n.get("hud.guarding") : b.holding ? "\n" + I18n.get("hud.holding") : "")
                + (b.boats > 0 ? "\n" + I18n.get("hud.boats", b.boats, b.boatsNeeded()) : "")
                + (b.cold ? "\n" + I18n.get("hud.cold") : "")
                + (b.forced ? "\n" + I18n.get("hud.forced") : "");
        commandBar.showBand(who, b.faction.colour(), b.captain.health / (float) b.captain.maxHealth, body);
        commandBar.showPosture(b.posture.ordinal());
    }

    /**
     * "swords 3, spears 2, bows 1" for the army card: the kind first and the
     * count after, so one word fits every number.
     */
    private static String armsLine(int[] n) {
        StringBuilder line = new StringBuilder();
        Settlement.Weapon[] order = {Settlement.Weapon.SWORD, Settlement.Weapon.SPEAR, Settlement.Weapon.BOW};
        for (Settlement.Weapon w : order) {
            if (n[w.ordinal()] > 0) {
                line.append(line.length() == 0 ? "" : ", ")
                        .append(I18n.get("weapon." + w.name().toLowerCase(java.util.Locale.ROOT)))
                        .append(' ').append(n[w.ordinal()]);
            }
        }
        return line.toString();
    }

    /** The arms line and the bare-hands line, without an empty one between. */
    private static String joinLines(String armed, String rest) {
        if (armed.isEmpty()) {
            return rest.isEmpty() ? I18n.get("hud.noarms") : rest;
        }
        return rest.isEmpty() ? armed : armed + "\n" + rest;
    }

    /** Swords, spears, bows in hand, then the unarmed: one count each. */
    private static int[] armsCount(Warband b) {
        int[] n = new int[4];
        for (Warband.Soldier s : b.soldiers()) {
            if (s.deserted || !s.alive()) {
                continue;
            }
            n[s.weapon == null ? 3 : s.weapon.ordinal()]++;
        }
        return n;
    }

    private static long armsKey(Warband b) {
        int[] n = armsCount(b);
        return n[0] + n[1] * 37L + n[2] * 1369L + n[3] * 50653L + b.storedArms() * 1874161L;
    }

    // ---------------------------------------------------------------- input
    @Override
    protected void onEnable() {
        if (loader == null && map != null) {
            bindInputs();
        }
    }

    /** The keys and the mouse, once the region is built. */
    private void bindInputs() {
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
        im.addMapping(IN_FX, new KeyTrigger(KeyInput.KEY_F7));
        im.addMapping(IN_COUNTER, new KeyTrigger(KeyInput.KEY_F8));
        im.addMapping(IN_ORDER, new MouseButtonTrigger(MouseInput.BUTTON_RIGHT));
        im.addMapping(IN_CAMP, new KeyTrigger(KeyInput.KEY_C));
        im.addMapping(IN_RECRUIT, new KeyTrigger(KeyInput.KEY_R));
        im.addMapping(IN_FOOD, new KeyTrigger(KeyInput.KEY_G));
        im.addMapping(IN_ARMS, new KeyTrigger(KeyInput.KEY_E));
        im.addMapping(IN_PASSIVE, new KeyTrigger(KeyInput.KEY_1));
        im.addMapping(IN_NEUTRAL, new KeyTrigger(KeyInput.KEY_2));
        im.addMapping(IN_AGGRESSIVE, new KeyTrigger(KeyInput.KEY_3));
        im.addMapping(IN_FIND, new KeyTrigger(KeyInput.KEY_H), new KeyTrigger(KeyInput.KEY_HOME));
        im.addMapping(IN_CONFIRM, new KeyTrigger(KeyInput.KEY_RETURN), new KeyTrigger(KeyInput.KEY_NUMPADENTER));
        im.addMapping(IN_TRADE, new KeyTrigger(KeyInput.KEY_T));
        im.addMapping(IN_PROMOTE, new KeyTrigger(KeyInput.KEY_P));
        im.addMapping(IN_MERGE, new KeyTrigger(KeyInput.KEY_J));
        im.addMapping(IN_NEXT, new KeyTrigger(KeyInput.KEY_TAB));
        im.addMapping(IN_NEWS, new KeyTrigger(KeyInput.KEY_L));
        im.addMapping(IN_HOLD, new KeyTrigger(KeyInput.KEY_K));
        im.addMapping(IN_RESCUE, new KeyTrigger(KeyInput.KEY_V));
        im.addMapping(IN_PATROL, new KeyTrigger(KeyInput.KEY_U));
        im.addMapping(IN_RETREAT, new KeyTrigger(KeyInput.KEY_B));
        im.addMapping(IN_BURN, new KeyTrigger(KeyInput.KEY_X));
        im.addMapping(IN_SHIFT, new KeyTrigger(KeyInput.KEY_LSHIFT), new KeyTrigger(KeyInput.KEY_RSHIFT));
        im.addMapping(IN_PIGEON, new KeyTrigger(KeyInput.KEY_O));
        im.addMapping(IN_YES, new KeyTrigger(KeyInput.KEY_Y));
        im.addMapping(IN_MENU, new KeyTrigger(KeyInput.KEY_F1));
        im.addMapping(IN_HELP, new KeyTrigger(KeyInput.KEY_F2), new KeyTrigger(KeyInput.KEY_SLASH));
        im.addMapping(IN_SAVE, new KeyTrigger(KeyInput.KEY_F5));
        im.addMapping(IN_NO, new KeyTrigger(KeyInput.KEY_N));

        im.addListener(actions, IN_BACK, IN_PAUSE, IN_FASTER, IN_SLOWER,
                IN_MINIMAP, IN_MUTE, IN_FONT, IN_FX, IN_COUNTER, IN_ORDER, IN_CAMP, IN_RECRUIT, IN_FOOD,
                IN_ARMS, IN_PASSIVE, IN_NEUTRAL, IN_AGGRESSIVE, IN_FIND, IN_CONFIRM, IN_TRADE,
                IN_PROMOTE, IN_MERGE, IN_NEXT, IN_NEWS, IN_HOLD, IN_RESCUE, IN_PATROL, IN_RETREAT, IN_BURN, IN_PIGEON, IN_YES, IN_NO, IN_MENU, IN_SAVE, IN_SHIFT, IN_HELP);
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
            IN_MINIMAP, IN_MUTE, IN_FONT, IN_ORDER, IN_CAMP, IN_RECRUIT, IN_FOOD,
            IN_ARMS, IN_PASSIVE, IN_NEUTRAL, IN_AGGRESSIVE, IN_FIND, IN_CONFIRM, IN_TRADE,
            IN_PROMOTE, IN_MERGE, IN_NEXT, IN_NEWS, IN_HOLD, IN_RESCUE, IN_PATROL, IN_RETREAT, IN_BURN, IN_PIGEON, IN_YES, IN_NO, IN_MENU, IN_SAVE, IN_SHIFT, IN_HELP}) {
            if (im.hasMapping(name)) {
                im.deleteMapping(name);
            }
        }
    }

    @Override
    public void update(float tpf) {
        if (loader != null) {
            loader.update(tpf);
            loadStep();
            return;
        }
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

        if (intro >= 0f) {
            stepIntro(tpf);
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
        // The height under the focus is eased, so panning across a cliff
        // glides instead of jumping.
        float groundWant = Math.max(0f, map.elevationAt(focus.x, focus.z));
        if (Math.abs(groundWant - focusGround) > 0.01f) {
            focusGround += (groundWant - focusGround) * Math.min(1f, tpf * 3f);
            moved = true;
        }
        if (moved) {
            applyCamera();
        }

        float elapsed = clock.elapsedDays(tpf);
        // Deer bolt from armies: everyone under a banner is a threat.
        threats.clear();
        for (Warband b : regionState.bands) {
            if (b.captain.alive()) {
                threats.add(b.captain);
            }
            for (Warband.Soldier sol : b.soldiers()) {
                if (!sol.deserted) {
                    threats.add(sol);
                }
            }
        }
        fauna.setThreats(threats);
        fauna.advance(elapsed);
        fauna.advanceVisuals(tpf, focus.x, focus.z);
        birds.setScene(focus.x, focus.z, daylight.night(), weather.isFalling() ? weather.intensity() : 0f, settlements);
        birds.update(tpf, regionState.bands, regionState.conflict.corpses(), fauna, clock.season());
        markers.update(tpf);
        sparks.update(tpf);
        debris.update(tpf);
        concealTimer -= tpf;
        if (concealTimer <= 0f) {
            concealTimer = 0.2f;
            com.crownandblade.world.Concealment.update(map, regionState.bands, band, settlements);
            spotHidden();
        }
        healthBars.update(regionState.bands, settlements, focus.x, focus.z, zoom * 1.4f);
        troubles.update(tpf, settlements, map, getApplication().getCamera());
        dust.update(tpf, regionState.bands, clock.season(),
                weather.kind() == Weather.Kind.RAIN && weather.isFalling(),
                focus.x, focus.z, zoom * 1.4f, clock.isPaused(), wind);
        breathe(tpf);
        for (com.crownandblade.world.Fauna.Sheep s : beastSounds.drainRoars()) {
            // Its breath steams in the autumn cold.
            float[] way = com.crownandblade.render.WorldSprites.ahead(s.facing);
            for (int i = 0; i < 3 && zoom < 62f; i++) {
                dust.breathe(s.x + way[0] * (1.1f + 0.2f * i), map.elevationAt(s.x, s.z) + 1.85f, s.z + way[1] * (1.1f + 0.2f * i),
                        way[0], way[1], 1.5f, 0.35f + 0.65f * Math.max(daylight.night(), daylight.dawn()));
            }
        }
        leaves.update(tpf, vegetation, clock.season(), wind, settlements.all(),
                focus.x, focus.z, zoom * 1.2f);
        for (com.crownandblade.render.Birds.Rise r : birds.drainRises()) {
            float near = earshot(r.x, r.z);
            if (near > 0.05f) {
                Sfx.play(Sfx.Cue.WING, near * 0.9f, panOf(r.x, r.z));
            }
        }
        for (float[] call : birds.drainCalls()) {
            float near = earshot(call[1], call[2]);
            if (near > 0.01f) {
                // High, clear voices: they carry further than most.
                Sfx.play(call[0] == com.crownandblade.render.Birds.GULL ? Sfx.Cue.GULL
                        : call[0] == com.crownandblade.render.Birds.DUCK ? Sfx.Cue.DUCK : Sfx.Cue.EAGLE,
                        call[3] * (0.15f + 0.85f * (float) Math.sqrt(near)), panOf(call[1], call[2]));
            }
        }
        for (float[] call : worldSprites.drainYardCalls()) {
            float near = earshot(call[1], call[2]);
            if (near > 0.02f) {
                Sfx.play(call[0] == 0f ? Sfx.Cue.CLUCK : call[0] == 1f ? Sfx.Cue.HONK : Sfx.Cue.GRUNT, call[3] * near,
                        panOf(call[1], call[2]));
            }
        }
        pipeRest = Math.max(0f, pipeRest - tpf);
        for (float[] at : settlements.drainPipes()) {
            float near = earshot(at[1], at[2]);
            boolean pipe = at[0] == 1f;
            if (near > 0.03f && !(pipe && pipeRest > 0f)) {
                Sfx.play(pipe ? Sfx.Cue.PIPE : Sfx.Cue.WHISTLE, near, panOf(at[1], at[2]));
                if (pipe) {
                    // One pipe at a time, and one phrase, however fast the days go.
                    pipeRest = 3.6f;
                }
            }
        }
        for (float[] at : birds.drainRings()) {
            if (earshot(at[0], at[1]) > 0f) {
                ripples.splash(at[0], at[1], at[2]);
            }
        }
        float[] caw = birds.caw(tpf);
        if (caw != null) {
            float near = earshot(caw[0], caw[1]);
            if (near > 0.05f) {
                Sfx.play(Sfx.Cue.CAW, near, panOf(caw[0], caw[1]));
            }
        }
        for (float[] at : fauna.drainSplashes()) {
            Sfx.play(Sfx.Cue.SPLASH, earshot(at[0], at[1]), panOf(at[0], at[1]));
            ripples.splash(at[0], at[1], 0.7f);
        }
        settlements.setFocus(focus.x, focus.z, zoom * 1.4f);
        boolean downpour = weather.kind() == Weather.Kind.RAIN && weather.isFalling()
                && weather.intensity() > 0.7f;
        settlements.setDownpour(downpour);
        regionState.setDownpour(downpour);
        regionState.conflict.setRain(weather.kind() == Weather.Kind.RAIN && weather.isFalling());
        fauna.setFocus(focus.x, focus.z, zoom * 1.4f);
        settlements.advance(elapsed);
        dogs.advance(elapsed, tpf, settlements, fauna, map, focus.x, focus.z, zoom * 1.4f);
        flyCouriers(elapsed);
        regionState.advance(elapsed, clock.days(), fauna, clock.marchSpeedFactor());
        mounts.advance(elapsed, tpf, regionState.bands, map);
        carts.advance(elapsed, tpf, settlements);
        worldSprites.setPace(elapsed, tpf);
        float falls = weather.kind() == Weather.Kind.SNOW && weather.isFalling() ? weather.intensity() : 0f;
        worldSprites.setSnowfall(falls);
        footprints.update(tpf, elapsed, snowCover(), falls, wetness, weather.kind() == Weather.Kind.RAIN && weather.isFalling() ? weather.intensity() : 0f, settlements, regionState.bands, fauna, dogs, mounts, carts,
                // From far up a print is less than a pixel, and an army's would crowd out the rest.
                focus.x, focus.z, Math.min(70f, zoom * 1.4f));
        beastSounds.setRut(clock.season() == GameClock.Season.AUTUMN && !clock.isPaused()
                ? 0.45f + 0.55f * Math.max(daylight.night(), daylight.dawn()) : 0f);
        beastSounds.setClose(com.crownandblade.audio.Foley.nearness(zoom));
        beastSounds.update(tpf, fauna, settlements.pedlars().all(), dogs, mounts, ear);
        map.tracks().advance(elapsed);
        soak(elapsed);
        marksOfWar(elapsed, tpf);
        trackTexture.update(tpf, map.tracks(), settlements, clock.isPaused());
        if (floodTexture != null) {
            com.crownandblade.world.Floods floods = regionState.floods();
            floodTexture.update(floods);
            if (floodNews == 0 && floods.level() > 0.3f) {
                floodNews = 1;
                log.post(I18n.get(floods.fordsDrowned() ? "msg.flood.fords" : "msg.flood.rise", map.riverName(0)));
            } else if (floodNews == 1 && floods.level() < 0.1f) {
                floodNews = 0;
                log.post(I18n.get("msg.flood.fall", map.riverName(0)));
            }
        }
        // Banners, flames and smoke move on real time; they are scenery, not
        // simulation, and should not freeze when the game is paused.
        realTime += tpf;
        ground.setFloat("Time", realTime);
        ground.setFloat("Zoom", zoom);
        wind.update(tpf, airWind());
        ground.setVector2("Air", wind.air());
        ground.setVector2("Gusts", wind.gusts());
        if (!clock.isPaused()) {
            parting.update(tpf, settlements, regionState.bands, focus.x, focus.z, zoom);
        }
        hourOfLight(clock.isPaused() ? 0f : tpf);
        // Fair-weather cumulus throw patches of shade that sail over the
        // land; under rain or snow the sky is one grey lid and they go.
        float wantClouds = weather.isFalling() ? 0.22f * (1f - Math.min(1f, weather.intensity())) : 0.22f;
        clouds += (wantClouds - clouds) * Math.min(1f, tpf * 0.3f);
        ground.setFloat("Clouds", clouds);
        // Mist lies in the low ground after rain, and on most autumn and
        // winter days; summer burns it off.
        float wantMist;
        switch (clock.season()) {
            case AUTUMN:
                wantMist = 0.55f;
                break;
            case WINTER:
                wantMist = 0.40f;
                break;
            case SPRING:
                wantMist = 0.20f;
                break;
            default:
                wantMist = 0.0f;
                break;
        }
        wantMist = Math.min(0.8f, wantMist + wetness * 0.45f);
        mist += (wantMist - mist) * Math.min(1f, tpf * 0.2f);
        ground.setFloat("Mist", mist);
        float snow = snowCover();
        ground.setFloat("Snow", snow);
        ground.setFloat("Frost", frost(snow));
        worldSprites.setSeason(clock.season());
        worldSprites.setAir(wind, weather.kind() == Weather.Kind.RAIN && weather.isFalling() ? weather.intensity() : 0f,
                hearthFires());
        // Trees and grass move with the same wind as the chimney smoke.
        float windNow = 0.3f + 0.7f * wind.strength();
        ground.setFloat("Wind", windNow);
        soundCooldown = Math.max(0f, soundCooldown - tpf);
        clashCooldown = Math.max(0f, clashCooldown - tpf);
        arrowCooldown = Math.max(0f, arrowCooldown - tpf);
        punchCooldown = Math.max(0f, punchCooldown - tpf);
        handleEvents();
        for (float[] shot : settlements.drainHuntShots()) {
            regionState.conflict.visualArrow(shot[0], shot[1], shot[2], shot[3]);
            float ear = earshot(shot[0], shot[1]);
            if (ear > 0.03f) {
                Sfx.play(Sfx.Cue.SHOT, ear * 0.7f, panOf(shot[0], shot[1]));
            }
        }
        for (Warband b : regionState.bands) {
            if (b.takeStruck()) {
                float ear = earshot(b.captain.x, b.captain.z);
                if (ear > 0.03f) {
                    Sfx.play(Sfx.Cue.THUD, ear * 0.8f, panOf(b.captain.x, b.captain.z));
                }
            }
        }
        diplomacyNews();
        for (Settlement s : settlements.drainForged()) {
            float ear = earshot(s.x, s.z);
            if (ear > 0.05f) {
                Sfx.play(Sfx.Cue.HAMMER, ear * 0.7f, panOf(s.x, s.z));
            }
        }
        for (float[] stump : vegetation.drainFallen()) {
            // Some fallen trees leave a stump; most rot into the leaf litter.
            if (((int) (stump[0] * 7f + stump[1] * 13f) & 3) == 0) {
                remnants.add(Remnants.Kind.STUMP, stump[0], stump[1], clock.days());
            }
        }
        for (float[] bones : fauna.drainPicked()) {
            remnants.add(Remnants.Kind.BONES, bones[0], bones[1], clock.days());
        }
        arrows.update(regionState.conflict.arrows(), clock.isPaused() ? 0f : tpf);
        wildlife.update(map, fauna, allPigeons(), realTime);
        fallingTrees(tpf);
        ripples.update(tpf, settlements, regionState.bands, fauna, focus.x, focus.z, zoom * 1.5f, clock.isPaused());
        if (!clock.isPaused()) {
            work.update(tpf, settlements, focus.x, focus.z, zoom * 1.4f, ear);
            ironRest -= tpf * (0.4f + 1.2f * wind.gustAt(focus.x, focus.z));
            if (ironRest <= 0f) {
                // Something left on the field shifts in a gust.
                ironRest = 2.2f + 4f * fxRng.nextFloat();
                float[] iron = battlefield.iron(focus.x, focus.z, zoom * 0.9f);
                if (iron != null) {
                    worldSprites.overhear(Sfx.Cue.LOOSE_IRON, iron[0], iron[1], 1f);
                }
            }
            foley.update(tpf, zoom, settlements, regionState.bands, band != null && band.isMarching() ? band : null,
                    worldSprites.drainHeard(), floor, ear);
        }
        float[] oar = ripples.drainOar();
        if (oar != null) {
            float near = earshot(oar[0], oar[1]);
            if (near > 0.2f) {
                Sfx.play(Sfx.Cue.OAR, near, panOf(oar[0], oar[1]));
            }
        }
        lightning(tpf);
        log.update(tpf);
        Vector2f mouse = getApplication().getInputManager().getCursorPosition();
        log.hover(mouse.x, mouse.y);
        if (captainSelected && !finished && commanded().alive() && minimap.contains(mouse.x, mouse.y)
                && !menu.isOpen()) {
            Vector3f to = minimap.worldAt(mouse.x, mouse.y);
            Warband.Captain c = commanded().captain;
            minimap.showOrderLine(c.x, c.z, to.x, to.z);
        } else {
            minimap.hideOrderLine();
        }
        checkOutcome();

        weather.advance(tpf);
        if (precipitation == null) {
            precipitation = new Precipitation(getApplication().getAssetManager());
            worldNode.attachChild(precipitation.node());
        }
        precipitation.update(weather, realTime, focus.x, map.groundAt(focus.x, focus.z), focus.z, zoom, wind);
        splashes.update(realTime, weather.isFalling() && weather.kind() == Weather.Kind.RAIN ? weather.intensity() : 0f, focus.x, focus.z, zoom);

        for (java.util.Iterator<float[]> it = worldSprites.burning.iterator(); it.hasNext();) {
            float[] f = it.next();
            f[2] += clock.isPaused() ? 0f : tpf;
            if (f[2] > 60f) {
                it.remove();
            }
        }
        remnantWait -= tpf;
        faunaTimer += tpf;
        if (faunaTimer >= 1f / 30f) {
            faunaTimer = 0f;
            worldSprites.setOutlined(captainSelected ? commanded() : null);
            {
                // What the camera can see, with room for tall things standing
                // just outside it and for the camera moving before the next
                // rebuild.
                Camera cam = getApplication().getCamera();
                float aspect = cam.getWidth() / (float) cam.getHeight();
                float reach = zoom * Math.max(aspect, 1f) * 1.35f + 30f;
                worldSprites.setView(focus.x, focus.z, reach);
            }
            worldSprites.update(map, settlements, regionState.bands,
                    regionState.conflict.corpses(), fauna, realTime);
            if (bandGeom != null) {
                bandGeom.removeFromParent();
            }
            bandGeom = WarbandMesh.build(getApplication().getAssetManager(), map,
                    commanded(), captainSelected);
            worldNode.attachChild(bandGeom);
            refreshMinimapMarkers();
            // Stumps and bones change a few at a time as trees fall and the
            // dead are left: redrawing them all once a second is plenty.
            if (remnants.revision() != builtRemnantRevision && remnantWait <= 0f) {
                remnantWait = 1f;
                builtRemnantRevision = remnants.revision();
                remnantMesh.rebuild(map, remnants, clock.days());
            }
        }

        int ticks = clock.advance(tpf);
        playNearbyWork();
        announceBuilds();
        wolves(tpf);
        announceTrades(tpf);
        announceDisasters();
        refreshBridges();
        for (com.crownandblade.world.Pedlars.News n : settlements.pedlars().drainNews()) {
            com.crownandblade.world.Pedlars.Pedlar p = n.pedlar;
            switch (n.kind) {
                case ARRIVED:
                    log.post(I18n.get("msg.pedlar.arrived", p.name, n.village.name), p.x, p.z);
                    minimap.ping(p.x, p.z, new ColorRGBA(0.62f, 0.22f, 0.18f, 1f));
                    break;
                case ROBBED:
                    log.post(I18n.get("msg.pedlar.robbed", p.name, n.village == null ? "-" : n.village.name,
                            I18n.get(n.by.key())), p.x, p.z);
                    minimap.ping(p.x, p.z, new ColorRGBA(0.9f, 0.2f, 0.1f, 1f));
                    Sfx.play(Sfx.Cue.HORN, earshot(p.x, p.z));
                    break;
                case PRAISED:
                    log.post(I18n.get("msg.pedlar.praised", p.name, n.village.name), n.village.x, n.village.z);
                    break;
                case LEFT:
                default:
                    log.post(I18n.get("msg.pedlar.left", p.name));
                    break;
            }
        }
        for (Settlement s : settlements.drainMills()) {
            log.post(I18n.get("msg.mill", s.name), s.mill[0], s.mill[1]);
            Sfx.play(Sfx.Cue.HAMMER, earshot(s.mill[0], s.mill[1]));
        }
        for (Settlement s : settlements.drainFeasts()) {
            worldSprites.feast(s);
            if (s.owner == band.faction || earshot(s.x, s.z) > 0.05f) {
                log.post(I18n.get("msg.feast", s.name), s.x, s.z);
            }
        }
        for (Settlement s : settlements.drainFled()) {
            if (s.owner == band.faction) {
                log.post(I18n.get(s.refugeIsFort ? "msg.fled.fort" : "msg.fled.woods", s.name), s.x, s.z);
            }
        }
        for (Object[] f : regionState.drainBurnt()) {
            float[] site = (float[]) f[0];
            Faction who = (Faction) f[1];
            log.post(I18n.get("msg.bridgeburnt", I18n.get(who.key())), site[0], site[1]);
            Sfx.play(Sfx.Cue.FIRE, earshot(site[0], site[1]));
            worldSprites.burning.add(new float[]{site[0], site[1], 0f});
            bridgeMesh.burn(getApplication().getAssetManager(), site);
        }
        for (com.crownandblade.world.Patrol.News n : regionState.drainPatrolNews()) {
            if (n.band.faction == Faction.PLAYER) {
                String who = n.foe.captain.name.isEmpty() ? I18n.get(n.foe.faction.key()) : n.foe.captain.name;
                log.post(I18n.get(n.engages ? "msg.patrol.engages" : "msg.patrol.sees", n.band.captain.name, who),
                        n.foe.x(), n.foe.z());
                minimap.ping(n.foe.x(), n.foe.z(), BELL_RED);
            }
        }
        roadNews();
        beaconNews();
        for (Object[] f : regionState.drainFortNews()) {
            com.crownandblade.world.Landmarks.Site site = (com.crownandblade.world.Landmarks.Site) f[0];
            Faction who = (Faction) f[1];
            boolean taken = (Boolean) f[2];
            log.post(I18n.get(taken ? "msg.fort.taken" : "msg.fort.built", I18n.get(who.key()), site.name),
                    site.x, site.z);
            if (who == band.faction) {
                Sfx.play(taken ? Sfx.Cue.CHEER : Sfx.Cue.HAMMER, earshot(site.x, site.z));
            }
        }
        for (float[] h : worldSprites.drainSnowHits()) {
            if (earshot(h[0], h[1]) > 0f) {
                debris.burst(com.crownandblade.render.Debris.Kind.SNOW, h[0], h[1], h[2], 8);
            }
        }
        for (float[] w : worldSprites.drainShakes()) {
            if (earshot(w[0], w[1]) > 0f) {
                debris.burst(com.crownandblade.render.Debris.Kind.WATER, w[0], w[1], 0.7f, 9);
            }
        }
        for (float[] c : worldSprites.drainCollapses()) {
            // What comes down throws up what it lands in.
            if (earshot(c[0], c[1]) > 0f) {
                dust.puff(c[0], c[1], c[2] == 1f ? 8 : 18);
                debris.burst(com.crownandblade.render.Debris.Kind.SPLINTER, c[0], c[1], 1.6f, c[2] == 1f ? 6 : 10);
                sparks.clash(c[0], c[1]);
            }
        }
        for (Object[] f : settlements.drainFireNews()) {
            if (f[0] == null) {
                float fx = (Float) f[1], fz = (Float) f[2];
                Sfx.play(Sfx.Cue.HISS, earshot(fx, fz), panOf(fx, fz));
                continue;
            }
            Settlement s = (Settlement) f[0];
            Settlement.House h = (Settlement.House) f[1];
            dust.puff(h.x, h.z, 14);
            if (s.owner == Faction.PLAYER) {
                log.post(I18n.get("msg.firesaved", s.name), h.x, h.z);
            }
        }
        for (Object[] f : regionState.conflict.drainRaids()) {
            Settlement s = (Settlement) f[0];
            Warband by = (Warband) f[1];
            if (s.owner == Faction.PLAYER || by.faction == Faction.PLAYER) {
                String house = I18n.get("hall." + s.hall().trade.name().toLowerCase(java.util.Locale.ROOT));
                log.post(I18n.get(by.faction == Faction.PLAYER ? "msg.raid.done" : "msg.raid.suffered", s.name, house),
                        s.x, s.z);
                minimap.ping(s.x, s.z, BELL_RED);
            }
        }
        for (Object[] d : regionState.drainDeliveries()) {
            Warband to = (Warband) d[0];
            Settlement from = (Settlement) d[1];
            if (to.faction == Faction.PLAYER) {
                log.post(I18n.get("msg.delivered", from.name, to.captain.name, d[2]), from.x, from.z);
                Sfx.play(Sfx.Cue.TRADE, earshot(from.x, from.z));
            }
        }
        for (Settlement s : settlements.drainHalls()) {
            Settlement.House h = s.hall();
            if (h != null && h.trade != null) {
                log.post(I18n.get("msg.hall", s.name, I18n.get("hall." + h.trade.name().toLowerCase(java.util.Locale.ROOT))), h.x, h.z);
                dust.puff(h.x, h.z, 12);
                Sfx.play(Sfx.Cue.HAMMER, earshot(h.x, h.z));
            }
        }
        for (Settlement s : settlements.drainCrafts()) {
            if (s.craft == null) {
                continue;
            }
            log.post(I18n.get("msg.craft", s.name, I18n.get(s.craft.key() + ".village")), s.x, s.z);
        }
        announcePalisades();
        // The dock's idle line takes turns between the parts of the
        // controls, so none has to be squeezed to fit.
        tipTimer += tpf;
        if (tipTimer > 9f) {
            tipTimer = 0f;
            tipIndex = (tipIndex + 1) % 3;
            commandBar.setDefaultTip(I18n.get(tipIndex == 0 ? "tip.map" : tipIndex == 1 ? "tip.keys" : "tip.forced"));
        }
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
        // Up to four now that the dirty chunks share one pass over the plants.
        // Chunks in view first; one out of view every half second, since a
        // forest nobody is looking at can wait for its saplings.
        int rebuilt = 0;
        offscreenWait -= tpf;
        float chunkSize = BattleMap.span() / Vegetation.CHUNKS;
        float reach = zoom * 2.6f + chunkSize;
        for (int i = 0; i < Vegetation.CHUNKS * Vegetation.CHUNKS && rebuilt < dirtyChunks.length; i++) {
            if (!vegetation.isDirty(i)) {
                continue;
            }
            float cx = (i % Vegetation.CHUNKS + 0.5f) * chunkSize, cz = (i / Vegetation.CHUNKS + 0.5f) * chunkSize;
            boolean inView = Math.abs(cx - focus.x) < reach && Math.abs(cz - focus.z) < reach;
            if (inView) {
                dirtyChunks[rebuilt++] = i;
            } else if (offscreenWait <= 0f) {
                offscreenWait = 0.5f;
                dirtyChunks[rebuilt++] = i;
            }
        }
        if (rebuilt > 0) {
            forest.rebuild(dirtyChunks, rebuilt, vegetation, clock.days(), clock.season());
            for (int k = 0; k < rebuilt; k++) {
                vegetation.clearDirty(dirtyChunks[k]);
            }
        }

        applySeasonTint();
        refreshClockLabel();
        minimap.updateView(getApplication().getCamera());
        minimap.updatePings(tpf);

        // The mix follows the camera: how close it is, and what is in earshot.
        heat = Math.max(0f, heat - tpf * 0.07f);
        Soundtrack.setIntensity(heat);
        Soundtrack.setThreat(threat);
        Soundtrack.setSeason(clock.season());
        float close = 1f - (float) (Math.log(zoom / ZOOM_MIN) / Math.log(ZOOM_MAX / ZOOM_MIN));
        ambience.setCloseness(close);
        ambience.setWind(wind.strength(), wind.gustAt(focus.x, focus.z));
        ambience.setBattle(heat);
        boolean alive = band != null && band.captain.alive();
        // A camp fire and the one on a village green crackle; houses on fire roar, from wherever most of them burn.
        float fireEar = 0f, firePan = 0f, fires = 0f;
        for (Settlement s : settlements.all()) {
            for (Settlement.House h : s.houses) {
                if (h.burning > 0f) {
                    float near = earshot(h.x, h.z);
                    fireEar = Math.max(fireEar, near * 1.4f);
                    firePan += near * panOf(h.x, h.z);
                    fires += near;
                }
            }
        }
        // Five houses are louder than one, though not five times.
        fireEar = Math.min(1f, fireEar * (1f + 0.12f * Math.min(4f, Math.max(0f, fires - 1f))));
        ambience.setBlaze(fireEar, fires > 0f ? firePan / fires : 0f);
        ambience.setCamp(Math.max(worldSprites.greenFire(ear) * 0.8f, alive && band.isCamped() ? earshot(band.rallyX, band.rallyZ) : 0f));
        ambience.setMarch(alive && band.isMarching() ? earshot(band.captain.x, band.captain.z) : 0f,
                alive ? groundUnder(band.captain.x, band.captain.z) : com.crownandblade.audio.Ambience.Ground.GRASS);
        clashDust -= tpf;
        placeTimer -= tpf;
        if (placeTimer <= 0f) {
            placeTimer = 0.4f;
            surveyPlace();
            surveyEcho();
            surveyThreat();
        }
        ambience.update(tpf, fauna, clock.season(), weather);
        Sfx.update(tpf);
        if (forces != null) {
            forces.update(tpf, commanded());
        }
        updateMarchIn();
        updateOutro(tpf);
        if (!clock.isPaused() && !finished) {
            ringBells(tpf);
        }
        if (alarms != null) {
            if (finished || intro >= 0f) {
                alarms.hide();
            } else {
                float low = commandBar != null && commandBar.isVisible() ? commandBar.height() : 0f;
                float high = height - (topBar != null ? topBar.height() : 0f);
                alarms.update(getApplication().getCamera(), map, bellDue.keySet(), realTime, low, high);
            }
        }

        statsTimer += tpf;
        if (statsTimer >= 0.4f) {
            statsTimer = 0f;
            refreshStats();
            trade.refresh();
        }
    }

    // --------------------------------------------------------------- orders

    private Picker.Pick pickAt(Vector2f cursor) {
        return Picker.pick(getApplication().getCamera(), cursor, map, vegetation, fauna,
                settlements, regionState.bands, worldSprites, clock.days(), clock.season(), realTime);
    }

    /**
     * Right click means "go and deal with that": an animal is hunted, an
     * enemy is attacked, a village not yet ours is taken in whatever manner
     * the posture says, anything else is walked to.
     */
    private void order(Picker.Pick hit) {
        Warband to = commanded();
        if (hit.kind == Picker.Kind.NONE) {
            return;
        }
        boolean hostile = (hit.band != null && hit.band.faction != to.faction)
                || (hit.settlement != null && hit.settlement.owner != to.faction
                && hit.settlement.population() > 0);
        float mx = hit.band != null ? hit.band.x() : hit.settlement != null ? hit.settlement.x : hit.x;
        float mz = hit.band != null ? hit.band.z() : hit.settlement != null ? hit.settlement.z : hit.z;
        markers.mark(mx, mz, hostile ? ATTACK_MARK : to.faction.colour());
        boolean forced = shiftHeld;
        dispatch(to, () -> order(to, hit, forced));
    }

    private void order(Warband band, Picker.Pick hit, boolean forced) {
        if (!band.alive() || band.dissolved) {
            return;
        }
        regionState.endPatrol(band);
        switch (hit.kind) {
            case LANDMARK:
                if (hit.landmark.kind == com.crownandblade.world.Landmarks.Kind.MARKET && hit.landmark.owner != null) {
                    // One of his own is worth keeping an eye on; an enemy's
                    // is sacked, but only by men told to be rough.
                    if (hit.landmark.owner == band.faction) {
                        patrol(band, hit.landmark);
                        return;
                    }
                    if (band.posture != Warband.Posture.AGGRESSIVE) {
                        log.post(I18n.get("msg.market.hint"), hit.x, hit.z);
                    }
                }
                break;
            case SHEEP:
                band.orderHunt(hit.sheep);
                log.post(I18n.get("msg.hunt"));
                return;
            case LOOT:
                band.orderFetch(hit.loot);
                log.post(I18n.get("msg.fetch",
                        I18n.get("loot." + hit.loot.kind.name().toLowerCase(java.util.Locale.ROOT))));
                return;
            case CAPTAIN:
            case SOLDIER:
                if (hit.band != null && hit.band.alive() && hit.band != band && hit.band.faction != band.faction
                        && (hit.soldier == null || !hit.soldier.deserted)) {
                    breakTruce(hit.band.faction);
                    band.orderAttack(hit.band);
                    log.post(I18n.get("msg.attackband", hit.band.captain.name));
                    return;
                }
                break;
            case VILLAGER:
            case VILLAGE:
                if (hit.settlement != null && hit.settlement.owner != band.faction) {
                    boolean empty = hit.settlement.population() == 0;
                    if (hit.settlement.owner.isRival() && !empty) {
                        breakTruce(hit.settlement.owner);
                    }
                    if (forced && !empty) {
                        // With Shift: not to take the place, only to burn its trade house.
                        boolean off = band.orderRaid(hit.settlement);
                        log.post(I18n.get(off ? "msg.raid" : "msg.noraid", hit.settlement.name), hit.x, hit.z);
                        return;
                    }
                    band.orderAttack(hit.settlement);
                    log.post(I18n.get(empty ? "msg.claimempty"
                            : band.posture == Warband.Posture.PASSIVE
                            ? "msg.persuade" : "msg.attackvillage", hit.settlement.name));
                    return;
                }
                break;
            default:
                break;
        }
        if (hit.kind != Picker.Kind.NONE) {
            if (forced) {
                band.orderForcedMove(hit.x, hit.z);
                log.post(I18n.get("msg.forced"));
            } else {
                band.orderMove(hit.x, hit.z);
            }
        }
    }

    /** The band makes the rounds of its lord's places until told otherwise. */
    private void patrol(Warband b, com.crownandblade.world.Landmarks.Site first) {
        if (!b.alive() || b.dissolved) {
            return;
        }
        com.crownandblade.world.Patrol p = regionState.startPatrol(b, first);
        if (p == null) {
            if (first != null) {
                b.orderMove(first.x, first.z);
            }
            log.post(I18n.get("msg.nopatrol"));
            Sfx.play(Sfx.Cue.HOVER);
            return;
        }
        Sfx.play(Sfx.Cue.HORN, 0.7f);
        log.post(I18n.get("msg.patrol", b.captain.name, p.places()), b.x(), b.z());
    }

    private void command(CommandBar.Command c) {
        if (finished || band == null || !band.alive()) {
            return;
        }
        Warband to = commanded();
        switch (c) {
            case CAMP:
            case HOLD:
            case RETREAT:
            case RECRUIT:
            case FOOD:
            case ARMS:
            case PASSIVE:
            case NEUTRAL:
            case AGGRESSIVE:
                // Orders a captain must carry out where he stands go by bird.
                dispatch(to, () -> {
                    if (to.alive() && !to.dissolved) {
                        execute(c, to);
                    }
                });
                return;
            default:
                execute(c, to);
        }
    }

    private void execute(CommandBar.Command c, Warband band) {
        Settlement here = band.villageInReach(settlements);
        boolean ours = here != null && here.owner == band.faction;
        switch (c) {
            case CAMP:
                regionState.endPatrol(band);
                band.pitchCamp();
                log.post(I18n.get("msg.camp"));
                break;
            case RECRUIT: {
                if (!ours) {
                    log.post(I18n.get("msg.noownvillage"));
                    break;
                }
                int n = band.recruit(here, 4);
                log.post(n > 0 ? I18n.get("msg.recruited", n, here.name)
                        : I18n.get("msg.norecruits", here.name));
                if (n > 0 && here.gratitudeDays > 0f) {
                    log.post(I18n.get("msg.gratefulrecruit"));
                }
                break;
            }
            case FOOD: {
                if (!ours) {
                    log.post(I18n.get("msg.noownvillage"));
                    break;
                }
                float f = band.takeFood(here);
                log.post(f > 0f ? I18n.get("msg.food", Math.round(f), here.name)
                        : I18n.get("msg.nofood", here.name));
                break;
            }
            case ARMS: {
                if (!ours) {
                    log.post(I18n.get("msg.noownvillage"));
                    break;
                }
                int inStore = 0;
                for (int k : here.weapons) {
                    inStore += k;
                }
                int n = band.takeArms(here);
                int hulls = band.takeBoats(here);
                log.post(n > 0 ? I18n.get("msg.arms", n, here.name)
                        : inStore > 0 ? I18n.get("msg.armsfull", here.name)
                        : I18n.get("msg.noarms", here.name));
                if (hulls > 0) {
                    log.post(I18n.get("msg.boats", hulls, band.boats, band.boatsNeeded()));
                }
                if (band.lastCloaks > 0) {
                    log.post(I18n.get("msg.cloaks", band.lastCloaks, here.name, band.cloaked(), band.strength()));
                }
                break;
            }
            case TRADE: {
                com.crownandblade.world.Pedlars.Pedlar pedlar = settlements.pedlars().near(
                        band.captain.x, band.captain.z, com.crownandblade.world.Pedlars.REACH);
                if (pedlar != null && !pedlar.robbed
                        && (here == null || pedlar.distanceTo(band.captain) < band.captain.distanceTo(here.x, here.z))) {
                    int n = settlements.pedlars().sellArms(pedlar, band);
                    if (n > 0) {
                        Sfx.play(Sfx.Cue.TRADE);
                        log.post(I18n.get("msg.pedlar.bought", n, pedlar.name, band.unarmed()));
                    } else {
                        log.post(I18n.get("msg.pedlar.nothing", pedlar.name, pedlar.arms,
                                com.crownandblade.world.Pedlars.ARMS_PRICE));
                    }
                    break;
                }
                if (here == null) {
                    log.post(I18n.get("msg.notrade"));
                } else if (!band.canTrade(here)) {
                    log.post(I18n.get("trade.war", here.name));
                } else {
                    trade.open(band, here);
                }
                break;
            }
            case PROMOTE: {
                Warband d = regionState.promote(band);
                if (d == null) {
                    log.post(I18n.get("msg.nopromote", Warband.MIN_TO_SPLIT, Region.MAX_LIEUTENANTS));
                } else {
                    Sfx.play(Sfx.Cue.HORN);
                    log.post(I18n.get("msg.promoted", d.captain.name, d.strength()), d.x(), d.z());
                    commanded = d;
                    captainSelected = true;
                }
                break;
            }
            case MERGE: {
                if (!band.lieutenant) {
                    log.post(I18n.get("msg.mergewho"));
                } else if (regionState.merge(band)) {
                    log.post(I18n.get("msg.merged", band.captain.name));
                    commanded = band.leader;
                } else {
                    log.post(I18n.get("msg.mergefar"));
                }
                break;
            }
            case NEXT:
                cycleCommand();
                break;
            case HOLD:
                regionState.endPatrol(band);
                // At a ford or a bridge the order is to bar it; given again
                // there, or anywhere else, to stand where they are.
                float[] over = com.crownandblade.world.Crossings.near(map, band.x(), band.z(), GUARD_REACH);
                if (over != null && band.guarding() != over && band.orderGuard(over)) {
                    markers.mark(over[0], over[1], band.faction.colour());
                    log.post(I18n.get("msg.guard"), over[0], over[1]);
                    break;
                }
                band.orderHold();
                log.post(I18n.get("msg.hold"));
                break;
            case RETREAT: {
                regionState.endPatrol(band);
                // Back to the nearest of his own villages that is not itself
                // under attack; with none, away from the nearest enemy.
                float[] to = fallBackPoint(band);
                band.retreatTo(to[0], to[1]);
                markers.mark(to[0], to[1], band.faction.colour());
                log.post(I18n.get("msg.retreat"), to[0], to[1]);
                break;
            }
            case NEWS: {
                // Powermonger's "where was that?": the camera goes to the
                // latest news that had a place, then the one before, and so on.
                float[] at = log.recentPlace(newsBack++);
                if (at == null) {
                    newsBack = 0;
                    at = log.recentPlace(newsBack++);
                }
                if (at != null) {
                    focusTarget.set(at[0], 0f, at[1]);
                }
                break;
            }
            case PIGEON: {
                Warband rival = nearestRival(band);
                if (rival == null && regionState.diplomacy.atPeace()) {
                    log.post(I18n.get("msg.alreadypeace", Math.round(regionState.diplomacy.truceLeft())));
                } else if (rival == null) {
                    log.post(I18n.get("msg.norival"));
                } else if (!regionState.diplomacy.send(band, rival)) {
                    log.post(I18n.get("msg.pigeonwait"));
                } else {
                    log.post(I18n.get("msg.pigeonsent", rival.captain.name));
                    Sfx.play(Sfx.Cue.WING);
                    Sfx.play(Sfx.Cue.COO, 0.7f);
                }
                break;
            }
            case PASSIVE:
                band.posture = Warband.Posture.PASSIVE;
                log.post(I18n.get("msg.posture", I18n.get("posture.passive")));
                break;
            case NEUTRAL:
                band.posture = Warband.Posture.NEUTRAL;
                log.post(I18n.get("msg.posture", I18n.get("posture.neutral")));
                break;
            case AGGRESSIVE:
                band.posture = Warband.Posture.AGGRESSIVE;
                log.post(I18n.get("msg.posture", I18n.get("posture.aggressive")));
                break;
            case FIND:
                focusTarget.set(band.x(), 0f, band.z());
                captainSelected = true;
                break;
            default:
                break;
        }
    }

    // ------------------------------------------------------------ couriers

    /**
     * As in Powermonger, a lord's word reaches a distant captain only as fast
     * as a pigeon can carry it. Orders to the lord's own band are instant;
     * to a lieutenant beyond shouting distance they fly, and the captain acts
     * when the bird lands - which is why a good lord keeps his captains near
     * or gives them their orders early.
     */
    private static final class Courier {
        final Warband to;
        final Runnable order;
        final com.crownandblade.world.Diplomacy.Pigeon bird;

        Courier(Warband to, Runnable order, com.crownandblade.world.Diplomacy.Pigeon bird) {
            this.to = to;
            this.order = order;
            this.bird = bird;
        }
    }

    /** Within this distance of the lord a lieutenant hears him directly. */
    private static final float SHOUT = 25f;
    private final java.util.List<Courier> couriers = new java.util.ArrayList<>();

    private void dispatch(Warband to, Runnable order) {
        if (to == band || !band.alive() || band.captain.distanceTo(to.captain) < SHOUT) {
            order.run();
            return;
        }
        couriers.add(new Courier(to, order, com.crownandblade.world.Diplomacy.Pigeon.courier(band, to)));
        Sfx.play(Sfx.Cue.COO, 0.5f);
        log.post(I18n.get("msg.courier", to.captain.name), to.x(), to.z());
    }

    /** Flies the couriers on game time; each order is carried out on landing. */
    private void flyCouriers(float days) {
        for (int i = couriers.size() - 1; i >= 0; i--) {
            Courier c = couriers.get(i);
            if (!c.to.alive() || c.to.dissolved) {
                couriers.remove(i);
                continue;
            }
            if (c.bird.fly(days, c.to)) {
                couriers.remove(i);
                c.order.run();
            }
        }
    }

    /** Diplomatic birds and couriers together, for drawing. */
    private java.util.List<com.crownandblade.world.Diplomacy.Pigeon> allPigeons() {
        if (couriers.isEmpty()) {
            return regionState.diplomacy.pigeons();
        }
        java.util.List<com.crownandblade.world.Diplomacy.Pigeon> all =
                new java.util.ArrayList<>(regionState.diplomacy.pigeons());
        for (Courier c : couriers) {
            all.add(c.bird);
        }
        return all;
    }

    private float[] fallBackPoint(Warband b) {
        Settlement home = null;
        float best = Float.MAX_VALUE;
        for (Settlement s : settlements.all()) {
            if (s.owner == b.faction && s.attacker == null && s.population() > 0) {
                float d = b.captain.distanceTo(s.x, s.z);
                if (d < best) {
                    best = d;
                    home = s;
                }
            }
        }
        if (home != null) {
            return new float[]{home.x, home.z};
        }
        Warband foe = null;
        float fd = Float.MAX_VALUE;
        for (Warband o : regionState.bands) {
            if (o.alive() && o.faction != b.faction && o.faction != Faction.NEUTRAL) {
                float d = b.captain.distanceTo(o.captain);
                if (d < fd) {
                    fd = d;
                    foe = o;
                }
            }
        }
        float dx = foe == null ? 1f : b.x() - foe.x(), dz = foe == null ? 0f : b.z() - foe.z();
        float len = (float) Math.max(1e-3, Math.hypot(dx, dz));
        float tx = Math.max(10f, Math.min(BattleMap.VERTS - 10f, b.x() + dx / len * 60f));
        float tz = Math.max(10f, Math.min(BattleMap.VERTS - 10f, b.z() + dz / len * 60f));
        return new float[]{tx, tz};
    }

    /**
     * The edges of the view darkened a little, as through a lens: it pulls
     * the eye to the middle of the screen, where the action is.
     */
    private static com.jme3.scene.Geometry vignette(com.jme3.asset.AssetManager assets, float w, float h) {
        int n = 128;
        java.nio.ByteBuffer b = com.jme3.util.BufferUtils.createByteBuffer(n * n * 4);
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                float dx = (x + 0.5f) / n * 2f - 1f, dy = (y + 0.5f) / n * 2f - 1f;
                float d = (float) Math.sqrt(dx * dx * 0.8f + dy * dy * 1.1f);
                float a = Math.max(0f, Math.min(1f, (d - 0.62f) / 0.7f));
                a = a * a * (3 - 2 * a) * 0.42f;
                b.put((byte) 8).put((byte) 6).put((byte) 4).put((byte) Math.round(a * 255f));
            }
        }
        b.flip();
        com.jme3.texture.Texture2D t = new com.jme3.texture.Texture2D(new com.jme3.texture.Image(
                com.jme3.texture.Image.Format.RGBA8, n, n, b, com.jme3.texture.image.ColorSpace.Linear));
        t.setMagFilter(com.jme3.texture.Texture.MagFilter.Bilinear);
        t.setMinFilter(com.jme3.texture.Texture.MinFilter.BilinearNoMipMaps);
        com.jme3.scene.Geometry g = new com.jme3.scene.Geometry("vignette", new com.jme3.scene.shape.Quad(w, h));
        com.jme3.material.Material m = new com.jme3.material.Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
        m.setTexture("ColorMap", t);
        m.getAdditionalRenderState().setBlendMode(com.jme3.material.RenderState.BlendMode.Alpha);
        g.setMaterial(m);
        g.setQueueBucket(com.jme3.renderer.queue.RenderQueue.Bucket.Gui);
        g.setLocalTranslation(0f, 0f, -5f);
        return g;
    }

    /** The band under command; falls back to the lord when it is gone. */
    private Warband commanded() {
        if (commanded == null || !commanded.alive() || commanded.dissolved
                || !regionState.bands.contains(commanded)) {
            commanded = band;
        }
        return commanded;
    }

    /** Tab: lord, then each lieutenant in turn. */
    private void cycleCommand() {
        java.util.List<Warband> mine = new java.util.ArrayList<>();
        for (Warband b : regionState.bands) {
            if (b.faction == band.faction && b.alive() && !b.dissolved) {
                mine.add(b);
            }
        }
        if (mine.isEmpty()) {
            return;
        }
        int i = mine.indexOf(commanded());
        commanded = mine.get((i + 1) % mine.size());
        captainSelected = true;
        focusTarget.set(commanded.x(), 0f, commanded.z());
        log.post(commanded.lieutenant ? I18n.get("msg.commandlt", commanded.captain.name)
                : I18n.get("msg.commandlord"));
    }

    private Warband nearestRival(Warband from) {
        Warband best = null;
        float bestD = Float.MAX_VALUE;
        for (Warband b : regionState.bands) {
            if (b.faction != from.faction && b.faction.isLord() && b.alive() && !b.lieutenant
                    && !regionState.diplomacy.atPeace(from.faction, b.faction)) {
                float d = from.captain.distanceTo(b.captain);
                if (d < bestD) {
                    bestD = d;
                    best = b;
                }
            }
        }
        return best;
    }

    private void breakTruce(Faction with) {
        regionState.diplomacy.breakTruce(with);
    }

    private void diplomacyNews() {
        for (com.crownandblade.world.Petitions.News n : regionState.petitions.drainNews()) {
            Settlement v = n.petition.village;
            String what = I18n.get("request." + n.petition.kind.name().toLowerCase(java.util.Locale.ROOT));
            if (n.opened) {
                Sfx.play(Sfx.Cue.HORN, 0.5f);
                log.post(I18n.get("msg.petition", v.name, what,
                        Math.round(com.crownandblade.world.Petitions.PATIENCE)), v.x, v.z);
            } else if (n.granted) {
                Sfx.play(Sfx.Cue.CHEER, 0.6f);
                log.post(I18n.get("msg.petitiondone", v.name), v.x, v.z);
            } else {
                log.post(I18n.get("msg.petitionfailed", v.name), v.x, v.z);
            }
        }
        for (Warband gang : regionState.drainGangs()) {
            log.post(I18n.get("msg.bandits", gang.captain.name), gang.x(), gang.z());
        }
        for (Warband lord : regionState.drainRisen()) {
            Sfx.play(Sfx.Cue.HORN, earshot(lord.x(), lord.z()), panOf(lord.x(), lord.z()));
            log.post(I18n.get("msg.newlord", lord.captain.name, I18n.get(lord.faction.key())),
                    lord.x(), lord.z());
        }
        for (com.crownandblade.world.Diplomacy.Accord a : regionState.diplomacy.drainAccords()) {
            if (a.coalition) {
                Sfx.play(Sfx.Cue.HORN);
            }
            log.post(I18n.get(a.coalition ? "msg.coalition" : a.peace ? "msg.rivalpeace" : "msg.rivalwar",
                    I18n.get(a.a.key()), I18n.get(a.b.key())));
        }
        for (com.crownandblade.world.Diplomacy.Outcome o : regionState.diplomacy.drainNews()) {
            switch (o) {
                case ACCEPTED:
                    Sfx.play(Sfx.Cue.HORN);
                    log.post(I18n.get("msg.truce", Math.round(com.crownandblade.world.Diplomacy.TRUCE_DAYS)));
                    break;
                case REFUSED:
                    log.post(I18n.get("msg.refused"));
                    break;
                case OFFERED: {
                    Warband from = regionState.diplomacy.pendingOffer();
                    Sfx.play(Sfx.Cue.HORN);
                    if (from != null) {
                        log.post(I18n.get("msg.peaceoffer", from.captain.name), from.x(), from.z());
                    }
                    break;
                }
                case LAPSED:
                    log.post(I18n.get("msg.offerlapsed"));
                    break;
                case BROKEN:
                    log.post(I18n.get("msg.trucebroken"));
                    break;
                case EXPIRED:
                default:
                    log.post(I18n.get("msg.truceover"));
                    break;
            }
        }
    }

    private final java.util.List<com.crownandblade.world.Unit> threats = new java.util.ArrayList<>();

    private static final String KEY_MENU = "commandMenu";

    /** Fighting heard recently, 0..1; drives the war music and the din. */
    private float heat;

    /**
     * How loud something at a point should be, 0..1. Earshot scales with
     * the view: zoomed out the whole region is audible but faint, zoomed in
     * only what is on screen, at full strength.
     */
    /**
     * Where a sound sits left to right: -1 at the left edge of the view, 1 at
     * the right. A clash off to the right of the screen is heard on the right.
     */
    private float panOf(float x, float z) {
        // Screen right in the world is (1, 0, -1) / sqrt 2.
        float right = ((x - focus.x) - (z - focus.z)) * 0.70710678f;
        return Math.max(-1f, Math.min(1f, right / Math.max(10f, zoom * 0.9f)));
    }

    private float placeTimer;

    private final float[] echoProfile = new float[Sfx.REFLECTIONS * 3];

    /** Listens for walls round the middle of the view; see {@link Echoes}. */
    private void surveyEcho() {
        com.crownandblade.audio.Echoes.survey(map, focus.x, focus.z, echoProfile);
        Sfx.setEcho(echoProfile);
        ambience.setWalls(echoProfile[1], echoProfile[2]);
    }

    private float threat;

    /**
     * How near trouble is, for the music: an enemy band close to the
     * player's own that he can see, or the alarm raised in one of his
     * villages. Men lying in wait are not given away.
     */
    private void surveyThreat() {
        float most = 0f;
        for (Warband b : regionState.bands) {
            if (!b.alive() || b.captain.hidden || band == null || b.faction == band.faction
                    || regionState.diplomacy.atPeace(band.faction, b.faction)) {
                continue;
            }
            for (Warband own : regionState.bands) {
                if (own.faction == band.faction && own.alive()) {
                    most = Math.max(most, (72f - own.captain.distanceTo(b.captain)) / 42f);
                }
            }
        }
        for (Settlement s : settlements.all()) {
            if (s.owner == Faction.PLAYER && (s.alarm > 0f && s.attacker != null || s.warning > 0f)) {
                most = Math.max(most, 0.45f + 0.35f * earshot(s.x, s.z));
            }
        }
        threat = Math.max(0f, Math.min(1f, most));
    }

    /** Water at a point, the map's edge counting as more sea. */
    private boolean waterAt(float x, float z) {
        int max = BattleMap.VERTS - 1;
        int ix = Math.round(x), iz = Math.round(z);
        if (ix < 0 || iz < 0 || ix > max || iz > max) {
            return true;
        }
        return map.isWater(ix, iz);
    }

    /** Until the wind next stirs what lies on a battlefield, in seconds. */
    private float ironRest = 3f;

    /**
     * Looks over the ground in view for what it should sound like: a shore
     * with the sea on it, a river, woods, fen, and a village near the middle.
     * Samples a coarse grid over the visible ground, a few times a second.
     */
    private void surveyPlace() {
        Camera cam = getApplication().getCamera();
        Vector3f right = cam.getLeft().clone().setY(0f).normalizeLocal().negateLocal();
        Vector3f fwd = cam.getDirection().clone().setY(0f).normalizeLocal();
        float aspect = cam.getWidth() / (float) cam.getHeight();
        int n = 7, total = 0;
        float shore = 0f, river = 0f, woods = 0f, fen = 0f;
        // Where across the screen each is, weighted, for the stereo image.
        float ps = 0f, pr = 0f, pw = 0f, pf = 0f;
        float heights = 0f, ph = 0f, open = 0f, po = 0f, coast = 0f, rocky = 0f;
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                float a = (i / (n - 1f)) * 2f - 1f, b = (j / (n - 1f)) * 2f - 1f;
                float x = focus.x + right.x * a * zoom * aspect * 0.9f + fwd.x * b * zoom * 1.2f;
                float z = focus.z + right.z * a * zoom * aspect * 0.9f + fwd.z * b * zoom * 1.2f;
                if (x < 0f || z < 0f || x > BattleMap.VERTS - 1 || z > BattleMap.VERTS - 1) {
                    continue;
                }
                total++;
                if (map.isOpenWater(Math.round(x), Math.round(z))) {
                    // Sea counts as surf only where it meets land.
                    float r = 6f;
                    if (!waterAt(x + r, z) || !waterAt(x - r, z) || !waterAt(x, z + r) || !waterAt(x, z - r)) {
                        shore += 1f;
                        ps += a;
                        coast += 1f;
                        // A cliff or a steep bank over it, not a beach.
                        float over = 0f;
                        for (int q = 0; q < 8; q++) {
                            float cx = Math.max(0f, Math.min(BattleMap.VERTS - 1, x + (float) Math.cos(q * Math.PI / 4) * 10f));
                            float cz = Math.max(0f, Math.min(BattleMap.VERTS - 1, z + (float) Math.sin(q * Math.PI / 4) * 10f));
                            over = Math.max(over, map.groundAt(cx, cz) - map.waterLine());
                        }
                        rocky += Math.max(0f, Math.min(1f, (over - 4f) / 4f));
                    } else {
                        shore += 0.12f;
                        ps += a * 0.12f;
                    }
                    continue;
                }
                if (map.riverDepthAt(x, z) > 0.3f && !map.isLake(x, z)) {
                    river += 1f;
                    pr += a;
                } else if (map.riverDepthAt(x + 3f, z) > 0.3f || map.riverDepthAt(x, z + 3f) > 0.3f) {
                    river += 0.5f;
                    pr += a * 0.5f;
                }
                float wood = map.coverAt(x, z), bog = Math.min(1f, map.marshAt(x, z) * 1.5f);
                woods += wood;
                pw += a * wood;
                float up = map.groundAt(x, z) - map.waterLine();
                com.crownandblade.world.WorldMap.Terrain kind = map.terrain(Math.round(x), Math.round(z));
                float bare = kind == com.crownandblade.world.WorldMap.Terrain.MOUNTAIN
                        || kind == com.crownandblade.world.WorldMap.Terrain.SNOW ? 1f
                        : Math.max(0f, Math.min(1f, (up - 17f) / 10f));
                bare *= 1f - 0.7f * wood;
                heights += bare;
                ph += a * bare;
                float field = Math.max(0f, 1f - wood * 2.5f - bog - bare);
                open += field;
                po += a * field;
                fen += bog;
                pf += a * bog;
            }
        }
        if (total == 0) {
            ambience.setPlace(0f, 0f, 0f, 0f, 0f);
            ambience.setMarket(0f, 0f);
            ambience.setLand(0f, 0f, 0f, 0f, 0f, 0f, 0f);
            return;
        }
        // A river is narrow: a few samples on it are the whole of it.
        float k = 1f / total;
        float village = 0f, pv = 0f;
        for (Settlement s : settlements.all()) {
            float d = (float) Math.hypot(s.x - focus.x, s.z - focus.z);
            float v = 1f - d / Math.max(30f, zoom * 1.4f);
            if (v > village) {
                village = v;
                pv = panOf(s.x, s.z);
            }
        }
        float stalls = 0f, ps2 = 0f;
        // Corn ripe and not yet cut, as much of it as lies round the middle of the view.
        float corn = 0f, pc = 0f, cornReach = Math.max(26f, zoom * 1.3f);
        for (Settlement s : settlements.all()) {
            for (Settlement.Field f : s.fields) {
                float v = 1f - (float) Math.hypot(f.x - focus.x, f.z - focus.z) / cornReach;
                if (v > 0f && f.growth >= 0.55f && f.cut < 1f) {
                    v *= Math.min(1f, (f.growth - 0.45f) / 0.4f) * (1f - f.cut) * f.halfWidth * f.halfDepth / 40f;
                    corn += v;
                    pc += v * panOf(f.x, f.z);
                }
            }
        }
        ambience.setCorn(corn, corn > 0f ? pc / corn : 0f);
        for (com.crownandblade.world.Landmarks.Site l : map.landmarks().all()) {
            if (l.kind == com.crownandblade.world.Landmarks.Kind.MARKET) {
                float v = 1.15f - (float) Math.hypot(l.x - focus.x, l.z - focus.z) / Math.max(24f, zoom * 1.1f);
                if (v > stalls) {
                    stalls = v;
                    ps2 = panOf(l.x, l.z);
                }
            }
        }
        ambience.setMarket(stalls, ps2);
        // The woodland right round the middle of the view, for the tail
        // sounds take on under trees: the listener's own spot, not the
        // forest at the screen's edge.
        float under = 0f;
        int near = 0;
        for (int i = -1; i <= 1; i++) {
            for (int j = -1; j <= 1; j++) {
                float x = focus.x + i * 9f, z = focus.z + j * 9f;
                if (x >= 0f && z >= 0f && x <= BattleMap.VERTS - 1 && z <= BattleMap.VERTS - 1) {
                    under += map.coverAt(x, z);
                    near++;
                }
            }
        }
        Sfx.setForest(near == 0 ? 0f : Math.min(1f, under / near * 1.4f));
        float conifers = vegetation.coniferShare(focus.x, focus.z, Math.max(20f, zoom * 1.2f));
        float wooded = Math.min(1f, woods * k * 1.6f), woodSide = pw / Math.max(1e-3f, woods);
        ambience.setLand(wooded * conifers, woodSide, Math.min(1f, heights * k * 1.5f), ph / Math.max(1e-3f, heights),
                Math.min(1f, open * k * 1.3f), po / Math.max(1e-3f, open), coast == 0f ? 0f : rocky / coast);
        ambience.setPlacePans(ps / Math.max(1e-3f, shore), pr / Math.max(1e-3f, river),
                pw / Math.max(1e-3f, woods), pf / Math.max(1e-3f, fen), pv);
        ambience.setPlace(Math.min(1f, shore * k * 3f), Math.min(1f, river * k * 6f), Math.min(1f, woods * k * 1.6f),
                Math.min(1f, fen * k * 2.5f), village);
    }

    /** The lord who took the place, if he is by, has his horse up on its hind legs. */
    private void salute(Faction side, float x, float z) {
        com.crownandblade.world.Warband.Captain by = null;
        double near = 34;
        for (com.crownandblade.world.Warband b : regionState.bands) {
            double far = Math.hypot(b.captain.x - x, b.captain.z - z);
            if (b.faction == side && b.captain.mounted() && far < near) {
                near = far;
                by = b.captain;
            }
        }
        if (by != null) {
            mounts.salute(by);
        }
    }

    private Settlement nearestSettlement(float x, float z) {
        Settlement best = null;
        float bd = 40f * 40f;
        for (Settlement s : settlements.all()) {
            float d = (s.x - x) * (s.x - x) + (s.z - z) * (s.z - z);
            if (d < bd) {
                bd = d;
                best = s;
            }
        }
        return best;
    }

    /** What flies up where something strikes the ground. */
    private com.crownandblade.render.Debris.Kind groundDebris(float x, float z) {
        return groundDebris(groundUnder(x, z));
    }

    /** What flies up from under the feet of fighting men: dust off dry ground, mud off wet, snow off snow. */
    private void churned(float x, float z, int n) {
        com.crownandblade.audio.Ambience.Ground under = groundUnder(x, z);
        if (under == com.crownandblade.audio.Ambience.Ground.GRASS && wetness < 0.25f
                || under == com.crownandblade.audio.Ambience.Ground.STONE && wetness < 0.25f) {
            dust.puff(x, z, n);
        } else if (under == com.crownandblade.audio.Ambience.Ground.WATER) {
            debris.burst(com.crownandblade.render.Debris.Kind.WATER, x, z, 0.1f, n * 2);
        } else {
            debris.burst(under == com.crownandblade.audio.Ambience.Ground.SNOW ? com.crownandblade.render.Debris.Kind.SNOW
                    : com.crownandblade.render.Debris.Kind.MUD, x, z, 0.1f, n + 1);
        }
    }

    /** Blood where a man was cut down, and what was broken with him. The starved leave neither. */
    private void fallenGear(Conflict.Event e, float ear) {
        if (!e.armed) {
            return;
        }
        battlefield.trample(e.x, e.z, 1.8f, 0.25f);
        battlefield.bleed(e.x, e.z, true);
        boolean lord = e.kind == Conflict.EventKind.CAPTAIN_FELL;
        int fell = 0;
        if (e.mailed && fxRng.nextFloat() < (lord ? 1f : 0.35f)) {
            battlefield.drop(com.crownandblade.render.Battlefield.HELMET, e.x, e.z, e.dirX, e.dirZ, e.faction);
            fell++;
        }
        if (e.shielded && e.mailed && fxRng.nextFloat() < (lord ? 1f : 0.45f)) {
            // As often thrown down whole as split.
            battlefield.drop(fxRng.nextBoolean() ? com.crownandblade.render.Battlefield.SHIELD : com.crownandblade.render.Battlefield.WHOLE_SHIELD,
                    e.x, e.z, e.dirX, e.dirZ, e.faction);
            fell++;
        }
        if (e.mailed && fxRng.nextFloat() < 0.18f) {
            battlefield.drop(com.crownandblade.render.Battlefield.MAIL, e.x, e.z, e.dirX, e.dirZ, e.faction);
        }
        if (lord) {
            battlefield.drop(com.crownandblade.render.Battlefield.BANNER, e.x, e.z, -e.dirX, -e.dirZ, e.faction);
        }
        if (e.weapon == Settlement.Weapon.SPEAR && fxRng.nextFloat() < 0.35f) {
            battlefield.drop(com.crownandblade.render.Battlefield.SHAFT, e.x, e.z, e.dirX, e.dirZ, e.faction);
        } else if (e.weapon == Settlement.Weapon.SWORD && fxRng.nextFloat() < 0.22f) {
            battlefield.drop(fxRng.nextFloat() < 0.65f ? com.crownandblade.render.Battlefield.BLADE : com.crownandblade.render.Battlefield.AXE,
                    e.x, e.z, e.dirX, e.dirZ, e.faction);
        } else if (e.weapon == Settlement.Weapon.BOW && fxRng.nextFloat() < 0.40f) {
            battlefield.drop(fxRng.nextBoolean() ? com.crownandblade.render.Battlefield.BOW : com.crownandblade.render.Battlefield.QUIVER,
                    e.x, e.z, e.dirX, e.dirZ, e.faction);
        }
        if (fell > 0 && ear > 0f) {
            Sfx.play(Sfx.Cue.CLATTER, ear, panOf(e.x, e.z));
        }
    }

    private float burnTread;

    /** Lets the marks heal with the weather, and wears the ground round a camp fire. */
    private void marksOfWar(float elapsed, float tpf) {
        campTread += elapsed;
        if (campTread > 0.4f) {
            campTread = 0f;
            for (Warband b : regionState.bands) {
                if (b.alive() && b.isCamped()) {
                    double a = fxRng.nextFloat() * Math.PI * 2;
                    float r = 1.5f + fxRng.nextFloat() * 3f;
                    battlefield.trample(b.rallyX + (float) Math.cos(a) * r, b.rallyZ + (float) Math.sin(a) * r, 1.6f, 0.06f);
                }
            }
        }
        burnTread += elapsed;
        if (burnTread > 0.04f) {
            burnTread = 0f;
            for (Settlement s : settlements.all()) {
                for (Settlement.House h : s.houses) {
                    if (h.burning > 0f) {
                        // Falling thatch carries it a good way round the walls.
                        double a = fxRng.nextFloat() * Math.PI * 2;
                        float r = fxRng.nextFloat() * 2.2f;
                        battlefield.scorch(h.x, h.z, 3.4f, 0.06f, true);
                        battlefield.scorch(h.x + (float) Math.cos(a) * r, h.z + (float) Math.sin(a) * r, 1.2f + fxRng.nextFloat(), 0.10f, true);
                    }
                }
            }
            for (com.crownandblade.world.Vegetation.Plant p : wildfire.burning()) {
                battlefield.scorch(p.x, p.z, 1.9f, 0.10f, true);
            }
            for (Warband b : regionState.bands) {
                if (b.alive() && b.isCamped() && b.campfireLit) {
                    battlefield.scorch(b.rallyX, b.rallyZ, 0.9f, 0.05f, true);
                }
            }
        }
        float growing = clock.season() == GameClock.Season.WINTER ? 0f : clock.season() == GameClock.Season.AUTUMN ? 0.4f : 1f;
        float falling = weather.isFalling() ? weather.intensity() : 0f;
        boolean rain = weather.kind() == Weather.Kind.RAIN;
        battlefield.update(elapsed, tpf, growing, rain ? falling : 0f, rain ? 0f : falling);
    }

    private com.crownandblade.render.Debris.Kind groundDebris(com.crownandblade.audio.Ambience.Ground under) {
        switch (under) {
            case WATER:
                return com.crownandblade.render.Debris.Kind.WATER;
            case SNOW:
                return com.crownandblade.render.Debris.Kind.SNOW;
            case MUD:
                return com.crownandblade.render.Debris.Kind.MUD;
            case STONE:
                return com.crownandblade.render.Debris.Kind.EARTH;
            default:
                return com.crownandblade.render.Debris.Kind.EARTH;
        }
    }

    /** What the captain's feet are on, for the sound of the column's. */
    private com.crownandblade.audio.Ambience.Ground groundUnder(float x, float z) {
        if (map.onBridge(x, z) || map.onCauseway(x, z, 1.5f) || settlements.mask().paving(x, z) > 0.4f) {
            return com.crownandblade.audio.Ambience.Ground.STONE;
        }
        int ix = Math.max(0, Math.min(BattleMap.VERTS - 1, Math.round(x)));
        int iz = Math.max(0, Math.min(BattleMap.VERTS - 1, Math.round(z)));
        if (map.riverDepthAt(x, z) > 0.12f || map.isWater(ix, iz)) {
            return com.crownandblade.audio.Ambience.Ground.WATER;
        }
        if (snowCover() > 0.35f) {
            return com.crownandblade.audio.Ambience.Ground.SNOW;
        }
        if (map.marshAt(x, z) > 0.35f || wetness > 0.45f) {
            return com.crownandblade.audio.Ambience.Ground.MUD;
        }
        return com.crownandblade.audio.Ambience.Ground.GRASS;
    }

    private float earshot(float x, float z) {
        float dx = x - focus.x, dz = z - focus.z;
        float d = (float) Math.sqrt(dx * dx + dz * dz);
        float reach = zoom * 1.4f;
        if (d >= reach) {
            return 0f;
        }
        float near = 1f - d / reach;
        // Further out, everything is quieter: the camera is up in the sky.
        float height = 0.45f + 0.55f * (float) Math.min(1.0, 60.0 / zoom);
        return near * near * height;
    }

    private float clashDust;
    private float battlePan;

    // ------------------------------------------------------------ alarm bells

    /*
     * A village under attack rings its bell: single strokes while the
     * people gather, quicker as more of them take up arms, from where the
     * village stands. A bell carries further than a fight, so it is heard
     * from well off-screen - the first news, often, that a rival is at one
     * of the player's villages. Real seconds, not game time, so speed forty
     * does not turn it into a rattle.
     */
    private final java.util.Map<Settlement, Float> bellDue = new java.util.HashMap<>();
    /** The player's village whose bell began most recently; for the call to help. */
    private Settlement lastAlarm;

    /**
     * To the rescue (V): the band under command goes to the player's village
     * ringing its bell - the one that began last, or failing that the
     * nearest still ringing - and falls on whoever is at its gates.
     */
    private void rescue() {
        Warband b = commanded();
        if (finished || b == null || !b.alive()) {
            return;
        }
        Settlement to = null;
        if (lastAlarm != null && ringingOurs(lastAlarm)) {
            to = lastAlarm;
        } else {
            float best = Float.MAX_VALUE;
            for (Settlement s : bellDue.keySet()) {
                float d = b.captain.distanceTo(s.x, s.z);
                if (ringingOurs(s) && d < best) {
                    best = d;
                    to = s;
                }
            }
        }
        if (to == null) {
            log.post(I18n.get("msg.norescue"));
            Sfx.play(Sfx.Cue.HOVER);
            return;
        }
        Warband foe = to.attacker;
        regionState.endPatrol(b);
        if (foe != null && foe.alive() && foe.captain.alive()) {
            b.orderAttack(foe);
        } else {
            b.orderMove(to.x, to.z);
        }
        markers.mark(to.x, to.z, b.faction.colour());
        Sfx.play(Sfx.Cue.HORN, 0.7f);
        log.post(I18n.get("msg.rescue", to.name), to.x, to.z);
    }

    private boolean ringingOurs(Settlement s) {
        return s.owner == Faction.PLAYER && s.attacker != null && s.alarm > 0f && bellDue.containsKey(s);
    }

    private static final ColorRGBA BELL_RED = new ColorRGBA(0.95f, 0.18f, 0.12f, 1f);

    /** Markers at the screen's edge for the player's villages ringing out of sight. */
    private AlarmMarkers alarms;

    /** How loud a bell at this spot is from the camera, 0..1; it reaches twice as far as a fight. */
    private float bellEar(float x, float z) {
        float dx = x - focus.x, dz = z - focus.z;
        float d = (float) Math.sqrt(dx * dx + dz * dz);
        float reach = zoom * 2.8f + 60f;
        if (d >= reach) {
            return 0f;
        }
        float near = 1f - d / reach;
        float height = 0.5f + 0.5f * (float) Math.min(1.0, 60.0 / zoom);
        return near * height;
    }

    private void ringBells(float realTpf) {
        int rung = 0;
        for (Settlement s : settlements.all()) {
            boolean alarmed = s.attacker != null && s.alarm > 0f && s.population() > 0;
            if (!alarmed) {
                bellDue.remove(s);
                continue;
            }
            Float was = bellDue.get(s);
            if (was == null && s.owner == Faction.PLAYER) {
                lastAlarm = s;
                // The first stroke at one of ours: the chronicle names who came.
                Warband by = s.attacker;
                String who = by.captain.name.isEmpty() ? I18n.get(by.faction.key()) : by.captain.name;
                log.post(I18n.get("msg.alarm", s.name, who), s.x, s.z);
            }
            float due = (was == null ? 0.3f : was) - realTpf;
            if (due <= 0f) {
                // Each stroke shows on the minimap as a ring, the player's
                // own villages in red, wherever the camera is.
                if (s.owner == Faction.PLAYER) {
                    minimap.ping(s.x, s.z, BELL_RED);
                }
                float ear = bellEar(s.x, s.z);
                // No more than two bells at once: a third adds only noise.
                if (ear > 0.02f && rung < 2) {
                    Sfx.play(Sfx.Cue.BELL, Math.max(0.08f, ear), panOf(s.x, s.z));
                    rung++;
                }
                // From a slow toll to a hurried peal as the militia musters.
                float armed = s.population() == 0 ? 0f : s.defenders() / (float) s.population();
                due = 2.4f - 1.7f * Math.min(1f, armed * 1.5f);
            }
            bellDue.put(s, due);
        }
    }

    /** Sounds for what the player can hear, news for what matters anywhere. */
    private void handleEvents() {
        for (Conflict.Event e : regionState.conflict.drainEvents()) {
            float ear = earshot(e.x, e.z);
            switch (e.kind) {
                case CLASH:
                    heat = Math.min(1f, heat + 0.05f * Math.max(0.3f, ear));
                    if (ear > 0f) {
                        // The din of the fighting comes from where it is.
                        battlePan += (panOf(e.x, e.z) - battlePan) * 0.15f;
                        ambience.setBattlePan(battlePan);
                    }
                    // Separate beats per sound, so a volley of arrows does not
                    // drown out the swords.
                    if (e.armed && ear > 0f && (e.parried || (e.mailed && fxRng.nextFloat() < 0.25f))) {
                        // Only what meets steel or wood sparks and splinters.
                        if (e.weapon == Settlement.Weapon.SPEAR) {
                            // Ash shafts and shield rims splinter; steel sparks.
                            debris.burst(com.crownandblade.render.Debris.Kind.SPLINTER, e.x, e.z, 1.3f, 3);
                            if (fxRng.nextFloat() < 0.4f) {
                                sparks.clash(e.x, e.z);
                            }
                        } else {
                            sparks.clash(e.x, e.z);
                            if (fxRng.nextFloat() < 0.3f) {
                                // A sword bites the edge of a shield too.
                                debris.burst(com.crownandblade.render.Debris.Kind.SPLINTER, e.x, e.z, 1.3f, 2);
                            }
                        }
                    }
                    battlefield.trample(e.x, e.z, 1.5f, 0.07f);
                    if (ear > 0f && clashDust <= 0f) {
                        // Feet scuffing the ground where men close.
                        churned(e.x, e.z, 2);
                        clashDust = 0.13f;
                    }
                    if (e.armed && !e.parried) {
                        if (fxRng.nextFloat() < 0.35f) {
                            battlefield.bleed(e.x + e.dirX, e.z + e.dirZ, false);
                        }
                        if (ear > 0f && !e.mailed || ear > 0f && fxRng.nextFloat() < 0.4f) {
                            debris.burst(com.crownandblade.render.Debris.Kind.BLOOD, e.x + e.dirX, e.z + e.dirZ, 1.5f, 3);
                        }
                    } else if (e.armed && fxRng.nextFloat() < 0.02f) {
                        // Now and then wood has had enough: his shield, or the spear itself.
                        boolean shaft = e.weapon == Settlement.Weapon.SPEAR && !(e.shielded && fxRng.nextBoolean());
                        if (shaft || e.shielded) {
                            battlefield.drop(shaft ? com.crownandblade.render.Battlefield.SHAFT
                                    : com.crownandblade.render.Battlefield.SHIELD, e.x + e.dirX * 0.5f, e.z + e.dirZ * 0.5f,
                                    e.dirX, e.dirZ, shaft || e.struck == null ? e.faction : e.struck);
                            debris.burst(com.crownandblade.render.Debris.Kind.SPLINTER, e.x, e.z, 1.4f, 8);
                            if (ear > 0f) {
                                Sfx.play(Sfx.Cue.SNAP, ear, panOf(e.x, e.z));
                            }
                        }
                    }
                    if (e.armed && clashCooldown <= 0f && ear > 0f) {
                        // Heard as it is seen: a blow turned aside rings on
                        // steel or knocks on a shield, one that gets through
                        // does neither.
                        Sfx.Cue sound;
                        if (!e.parried && (e.mailed || fxRng.nextFloat() < 0.6f)) {
                            sound = e.mailed ? Sfx.Cue.WOUND : Sfx.Cue.PUNCH;
                        } else {
                            boolean wood = fxRng.nextFloat() < (e.shielded ? 0.75f
                                    : e.weapon == Settlement.Weapon.SPEAR ? 0.6f : 0.15f);
                            sound = wood ? Sfx.Cue.SHIELD : Sfx.Cue.CLASH;
                        }
                        Sfx.play(sound, ear, panOf(e.x, e.z));
                        clashCooldown = 0.09f;
                    } else if (!e.armed && punchCooldown <= 0f && ear > 0f) {
                        Sfx.play(Sfx.Cue.PUNCH, ear, panOf(e.x, e.z));
                        punchCooldown = 0.10f;
                    }
                    break;
                case SHOT:
                    heat = Math.min(1f, heat + 0.02f * Math.max(0.3f, ear));
                    if (soundCooldown <= 0f && ear > 0f) {
                        Sfx.play(Sfx.Cue.SHOT, ear, panOf(e.x, e.z));
                        soundCooldown = 0.08f;
                    }
                    break;
                case DEATH:
                    worldSprites.addSoul(e.x, map.elevationAt(e.x, e.z), e.z, realTime);
                    fallenGear(e, ear);
                    if (ear > 0f) {
                        churned(e.x, e.z, 5);
                        // The ground takes the fall: clods, a spray of snow, a splash.
                        debris.burst(groundDebris(e.x, e.z), e.x, e.z, 0.2f, 6);
                    }
                    Sfx.play(Sfx.Cue.DEATH, ear, panOf(e.x, e.z));
                    break;
                case BURN:
                    Sfx.play(Sfx.Cue.FIRE, ear, panOf(e.x, e.z));
                    break;
                case IMPACT: {
                    boolean water = !e.armed && groundUnder(e.x, e.z) == Ambience.Ground.WATER;
                    if (water) {
                        ripples.splash(e.x, e.z, 0.35f);
                    } else if (!e.armed) {
                        arrows.stick(e.x, e.z, e.dirX, e.dirZ);
                    }
                    if (ear > 0f) {
                        // A shaft that strikes a man snaps on his shield or
                        // mail; one that misses throws up the ground.
                        if (e.armed) {
                            debris.burst(com.crownandblade.render.Debris.Kind.SPLINTER, e.x, e.z, 1.2f, 2);
                        } else {
                            debris.burst(groundDebris(e.x, e.z), e.x, e.z, 0.05f, 3);
                        }
                        if (arrowCooldown <= 0f) {
                            Sfx.play(water ? Sfx.Cue.SPLASH : Sfx.Cue.ARROW_HIT, ear, panOf(e.x, e.z));
                            arrowCooldown = 0.06f;
                        }
                    }
                    break;
                }
                case SURRENDER: {
                    Settlement won = nearestSettlement(e.x, e.z);
                    if (won != null) {
                        worldSprites.celebrate(won, realTime);
                    }
                    salute(e.faction, e.x, e.z);
                    if (e.faction == Faction.PLAYER) {
                        // Ours: horns and the men cheering, from where it is.
                        Sfx.play(Sfx.Cue.CAPTURE, Math.max(0.6f, ear), panOf(e.x, e.z));
                        Sfx.play(Sfx.Cue.CHEER, 0.6f);
                        Soundtrack.triumph();
                    } else {
                        Sfx.play(Sfx.Cue.HORN);
                        if (e.from == Faction.PLAYER) {
                            Soundtrack.lament();
                        }
                    }
                    log.post(e.faction == Faction.PLAYER ? I18n.get("msg.surrendered", e.subject)
                            : I18n.get("msg.takenby", e.subject, I18n.get(e.faction.key())), e.x, e.z);
                    break;
                }
                case JOINED:
                    Sfx.play(Sfx.Cue.HORN);
                    if (e.faction == Faction.PLAYER) {
                        Sfx.play(Sfx.Cue.CHEER, 0.8f);
                        Soundtrack.triumph();
                    } else if (e.from == Faction.PLAYER) {
                        Soundtrack.lament();
                    }
                    log.post(e.faction == Faction.PLAYER ? I18n.get("msg.joined", e.subject)
                            : I18n.get("msg.takenby", e.subject, I18n.get(e.faction.key())), e.x, e.z);
                    break;
                case RELIEVED: {
                    // The siege lifted with the band at hand: banners up
                    // over the roofs, a cheer, and the elders' thanks.
                    Settlement saved = nearestSettlement(e.x, e.z);
                    if (saved != null) {
                        worldSprites.celebrate(saved, realTime);
                    }
                    salute(e.faction, e.x, e.z);
                    Sfx.play(Sfx.Cue.CHEER, Math.max(0.5f, ear), panOf(e.x, e.z));
                    log.post(I18n.get("msg.relieved", e.subject), e.x, e.z);
                    break;
                }
                case REVOLT:
                    if (e.from == Faction.PLAYER) {
                        Soundtrack.lament();
                    }
                    log.post(I18n.get("msg.revolt", e.subject), e.x, e.z);
                    break;
                case RAIDED:
                    Sfx.play(Sfx.Cue.HORN, ear, panOf(e.x, e.z));
                    log.post(I18n.get(e.faction == Faction.PLAYER ? "msg.raidedours" : "msg.raided",
                            e.subject, Math.round(e.amount)), e.x, e.z);
                    break;
                case ROBBED:
                    if (e.faction == Faction.PLAYER) {
                        log.post(I18n.get("msg.robbed", e.subject), e.x, e.z);
                    }
                    break;
                case LOOTED:
                    if (e.faction == Faction.PLAYER) {
                        String what = I18n.get("loot." + e.subject.toLowerCase(java.util.Locale.ROOT));
                        log.post(e.subject.equals("FOOD")
                                ? I18n.get("msg.lootfood", Math.round(e.amount))
                                : I18n.get("msg.looted", what), e.x, e.z);
                        Sfx.play(e.subject.equals("FOOD") ? Sfx.Cue.TRADE : Sfx.Cue.CLICK, ear);
                    }
                    break;
                case ROUT:
                    if (e.faction == band.faction) {
                        Sfx.play(Sfx.Cue.HORN, 0.6f);
                        log.post(e.subject == null || e.subject.isEmpty() ? I18n.get("msg.routmine")
                                : I18n.get("msg.rout", e.subject), e.x, e.z);
                    }
                    break;
                case CAPTAIN_FELL:
                    fallenGear(e, ear);
                    worldSprites.addSoul(e.x, map.elevationAt(e.x, e.z), e.z, realTime);
                    Sfx.play(Sfx.Cue.HORN);
                    if (e.faction != Faction.PLAYER) {
                        log.post(I18n.get("msg.rivalfell", e.subject), e.x, e.z);
                    }
                    break;
                default:
                    break;
            }
        }
    }

    /** Ends the battle once it is won or lost. */
    /** How far back the news key has stepped; new news starts it over. */
    private int newsBack;
    private boolean warnedStarving, warnedWounded, warnedCold;
    private int knownDeserters;

    /** Tells the player about trouble in his own band, once per spell of it. */
    private void watchBand() {
        if (band == null || !band.alive()) {
            return;
        }
        if (band.starving && !warnedStarving) {
            log.post(I18n.get("msg.starving"), band.x(), band.z());
        }
        warnedStarving = band.starving;
        if (band.cold && !warnedCold) {
            log.post(I18n.get("msg.cold"), band.x(), band.z());
        }
        warnedCold = band.cold;
        Warband.Captain c = band.captain;
        if (c.health < c.maxHealth * 0.4f && !warnedWounded) {
            warnedWounded = true;
            Sfx.play(Sfx.Cue.HORN);
            log.post(I18n.get("msg.wounded"), band.x(), band.z());
        } else if (c.health > c.maxHealth * 0.7f) {
            warnedWounded = false;
        }
        int deserters = 0;
        for (Warband.Soldier s : band.soldiers()) {
            if (s.deserted) {
                deserters++;
            }
        }
        if (deserters > knownDeserters) {
            log.post(I18n.get("msg.deserted", deserters - knownDeserters));
        }
        knownDeserters = deserters;
    }

    private void checkOutcome() {
        if (finished) {
            return;
        }
        watchBand();
        boolean won = regionState.won();
        boolean lost = regionState.lost();
        if (!won && !lost) {
            return;
        }
        // The world keeps running behind the banner: the fallen captain has
        // to finish falling, and a won region should look alive, not frozen.
        finished = true;
        if (won) {
            // His best men go on with him to the next region.
            campaign.setRetinue(Warband.veterans(regionState.bands, Faction.PLAYER, Campaign.RETINUE));
            campaign.conquer(region);
            campaign.save(Campaign.slotFile(campaign.slot()));
            // The battle is over; its save, if any, is spent.
            Campaign.battleFile(campaign.slot()).delete();
            Sfx.play(Sfx.Cue.FANFARE);
            int held = 0, total = 0;
            for (Settlement s : settlements.all()) {
                total++;
                if (s.owner == Faction.PLAYER) {
                    held++;
                }
            }
            // The men form up and march off toward the next region while
            // the summary is read; leaving follows them out.
            regionState.marchOut();
            marchingIn = null;
            summary = new VictorySummary(ui, getApplication().getAssetManager(), width, height, fontSize,
                    Campaign.label(region), (int) clock.days(), held, total,
                    regionState.conflict.playerSlain, regionState.conflict.playerLost,
                    campaign.retinue(), Math.min(4, campaign.conqueredCount() / 2));
            outcomeHint.setText("");
            return;
        } else {
            Sfx.play(Sfx.Cue.DIRGE);
            // The men who followed him fell or scattered with him.
            campaign.setRetinue(java.util.Collections.emptyList());
            campaign.save(Campaign.slotFile(campaign.slot()));
            Campaign.battleFile(campaign.slot()).delete();
            outcome.setText(I18n.get("battle.defeat"));
        }
        outcome.centreOn(width * 0.5f, height * 0.62f);
        outcomeHint.setText(I18n.get("battle.continue"));
        outcomeHint.centreOn(width * 0.5f, height * 0.55f);
    }

    /** True when the cursor is over the menu, the dock or the top bar. */
    private boolean overInterface() {
        if (help != null && help.isOpen()) {
            return true;
        }
        if (menu != null && menu.isOpen()) {
            return true;
        }
        Vector2f c = getApplication().getInputManager().getCursorPosition();
        if (minimap.contains(c.x, c.y)) {
            return false;
        }
        boolean dock = commandBar != null && commandBar.isVisible() && c.y < commandBar.height();
        boolean top = topBar != null && c.y > height - topBar.height();
        return dock || top;
    }

    private KeysHelp help;
    /** Trouble badges over the villages: siege, fire, fever, hunger, unrest. */
    private VillageMarkers troubles;
    /** What sets this region apart; see {@link RegionTraits}. */
    private RegionTraits traits;
    /** Veterans and volunteers who joined at the start, for the opening news. */
    private int[] arrivals;

    /** The camp ground the band is marching in to, or null once there or turned aside. */
    private float[] marchingIn;

    /** Pitches camp when the band that marched in reaches its ground. */
    private void updateMarchIn() {
        if (marchingIn == null) {
            return;
        }
        if (!band.headingFor(marchingIn[0], marchingIn[1]) || !band.captain.alive()) {
            marchingIn = null;
        } else if (band.captain.distanceTo(marchingIn[0], marchingIn[1]) < 3.5f) {
            band.pitchCamp();
            marchingIn = null;
        }
    }
    private boolean pausedByHelp;

    private void openHelp() {
        pausedByHelp = !clock.isPaused();
        if (pausedByHelp) {
            clock.togglePause();
        }
        help.open();
    }

    private void closeHelp() {
        help.close();
        if (pausedByHelp && clock.isPaused()) {
            clock.togglePause();
        }
        pausedByHelp = false;
    }

    private void openMenu() {
        pausedByMenu = !clock.isPaused();
        if (pausedByMenu) {
            clock.togglePause();
        }
        menu.open();
    }

    private void closeMenu() {
        menu.close();
        if (pausedByMenu && clock.isPaused()) {
            clock.togglePause();
        }
        pausedByMenu = false;
    }

    /**
     * Writes the whole battle to the campaign's slot. On the title screen,
     * loading that slot comes straight back here.
     */
    private void saveBattle() {
        Snapshot s = new Snapshot();
        s.region = region;
        s.clock = clock;
        s.map = map;
        s.settlements = settlements;
        s.remnants = remnants;
        s.state = regionState;
        s.vegetation = vegetation;
        s.fauna = fauna;
        s.weather = weather;
        s.focusX = focus.x;
        s.focusZ = focus.z;
        s.zoom = zoom;
        String text;
        try {
            campaign.save(Campaign.slotFile(campaign.slot()));
            s.write(Campaign.battleFile(campaign.slot()));
            text = I18n.get("msg.saved", campaign.slot());
            Sfx.play(Sfx.Cue.TRADE);
        } catch (Exception e) {
            java.util.logging.Logger.getLogger(BattleState.class.getName())
                    .log(java.util.logging.Level.WARNING, "Save failed", e);
            text = I18n.get("msg.savefailed");
        }
        log.post(text);
        if (menu.isOpen()) {
            menu.setStatus(text);
        }
    }

    /** The summary on the screen after a win, or null. */
    private VictorySummary summary;

    /** Seconds the camera still follows the band marching away; negative when not leaving. */
    private float outro = -1f;

    /** Length of the farewell: the summary gone, the camera on the column. */
    private static final float OUTRO_SECONDS = 2.6f;

    /** Follows the band marching off after a win, then goes to the world map. */
    private void updateOutro(float tpf) {
        if (outro < 0f) {
            return;
        }
        if (band.captain.alive()) {
            focusTarget.set(band.x(), 0f, band.z());
        }
        outro -= tpf;
        if (outro < 0f) {
            outro = 0f;
            leave();
        }
    }

    private void leave() {
        if (summary != null && outro < 0f && band.captain.alive()) {
            // First the column marching away, then the map.
            summary.hide();
            outro = OUTRO_SECONDS;
            zoomTarget = Math.max(zoomTarget * 0.8f, ZOOM_MIN);
            return;
        }
        int landed = summary != null ? region : -1;
        getStateManager().getState(ScreenManager.class).switchTo(new WorldMapState(campaign, landed));
    }

    private void tick() {
        vegetation.simulate(clock.days());
        fauna.simulate(clock.days(), clock.season());
        settlements.simulate(clock.days(), clock.season(), vegetation, fauna);
        remnants.simulate(clock.days());
        weather.simulate(clock.days(), clock.season());
        regionState.simulate(clock.days());
        boolean raining = weather.kind() == Weather.Kind.RAIN && weather.isFalling();
        int today = (int) clock.days();
        if (today != dryCheckedDay) {
            dryCheckedDay = today;
            drought(raining, today);
        }
        wildfire.advance(com.crownandblade.core.GameClock.TICK_DAYS, clock.days(), raining);
    }

    /** The bridges' mesh, rebuilt when the villagers have built one more. */
    private com.crownandblade.render.BridgeMesh bridgeMesh;
    private com.crownandblade.render.Streams streams;
    private com.crownandblade.render.Churchyards churchyards;
    private com.crownandblade.render.Jetties jetties;
    private com.crownandblade.render.Woodland woodland;
    private com.crownandblade.render.Pastures pastures;
    private com.crownandblade.render.Windmills windmills;
    private com.crownandblade.render.Mines mines;
    private com.crownandblade.render.Homesteads homesteads;
    private com.crownandblade.render.Rocks rocks;
    private com.crownandblade.render.Shores shores;
    private com.crownandblade.render.Fens fens;
    private com.crownandblade.render.Forts forts;
    private com.crownandblade.render.Monuments monuments;
    private com.crownandblade.render.Squares squares;
    private com.crownandblade.render.Bulwarks bulwarks;
    private com.crownandblade.render.Fleet fleet;
    private com.crownandblade.render.Tents tents;
    private com.crownandblade.render.Hearths hearths;
    private com.crownandblade.render.Cottages cottages;
    private com.crownandblade.render.Tilth tilth;
    private com.crownandblade.render.Meadow meadow;
    private com.crownandblade.render.Beasts beasts;
    private com.crownandblade.render.Wildwood wildwood;
    private com.crownandblade.render.Wagons wagons;
    private com.crownandblade.render.Watermills watermills;
    private com.crownandblade.render.Encampments encampments;
    private com.crownandblade.render.Waysides waysides;
    private ColorRGBA bridgeTint = ColorRGBA.White, groundTint = ColorRGBA.White;
    private int builtBridges = -1;

    private float concealTimer;
    /** Seconds until the remains may be redrawn again. */
    private float remnantWait;
    /** Bands that were wholly out of sight in the woods at the last look. */
    private final java.util.Set<Warband> unseen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    /**
     * A band that was lost in the trees and now shows close by: the men cry
     * out, so the player is not left to notice it himself.
     */
    private void spotHidden() {
        for (Warband b : regionState.bands) {
            if (b == band || !b.alive()) {
                unseen.remove(b);
                continue;
            }
            boolean hidden = com.crownandblade.world.Concealment.allHidden(b);
            if (hidden) {
                unseen.add(b);
            } else if (unseen.remove(b) && band.alive() && band.captain.distanceTo(b.captain) < 45f
                    && !regionState.diplomacy.atPeace(band.faction, b.faction)) {
                log.post(I18n.get("msg.spotted", I18n.get(b.faction.key())), b.x(), b.z());
                Sfx.play(Sfx.Cue.HORN, earshot(b.x(), b.z()));
            }
        }
    }

    /** X: the commanded band fires the bridge it stands at. */
    private void burnBridge() {
        Warband b = commanded != null && commanded.alive() ? commanded : band;
        if (!b.alive()) {
            return;
        }
        int coming = regionState.callToBeacon(b);
        if (coming >= 0) {
            log.post(I18n.get("msg.beacon.called", coming), b.x(), b.z());
            Sfx.play(Sfx.Cue.HORN);
            return;
        }
        if (regionState.burnBridge(b) == null) {
            log.post(I18n.get("msg.nobridge"));
        }
    }

    /** The hold order this close to a crossing means the crossing. */
    private static final float GUARD_REACH = 22f;

    private static final ColorRGBA BEACON_ORANGE = new ColorRGBA(1f, 0.55f, 0.12f, 1f);

    private static final ColorRGBA MARKET_GOLD = new ColorRGBA(0.95f, 0.80f, 0.35f, 1f);

    /** Tolls, detours and markets since the last frame. */
    private void roadNews() {
        for (com.crownandblade.world.TradeRoads.News n : regionState.tradeRoads().drainNews()) {
            boolean mine = n.band != null && n.band.faction == Faction.PLAYER;
            boolean ours = n.owner == Faction.PLAYER;
            String market = n.market == null ? "" : n.market.name;
            switch (n.kind) {
                case TOLL:
                    if (mine) {
                        log.post(I18n.get("msg.toll", n.village.name, Math.max(1, Math.round(n.food))), n.x, n.z);
                        Sfx.play(Sfx.Cue.TRADE, earshot(n.x, n.z));
                    }
                    break;
                case ROUND:
                    if (mine) {
                        log.post(I18n.get("msg.toll.round"), n.x, n.z);
                    }
                    break;
                case FOUNDED:
                    log.post(I18n.get("msg.market.founded", market), n.x, n.z);
                    minimap.ping(n.x, n.z, MARKET_GOLD);
                    Sfx.play(Sfx.Cue.HAMMER, earshot(n.x, n.z));
                    break;
                case SACKED:
                    if (mine || ours) {
                        log.post(mine ? I18n.get("msg.market.sacked", market, Math.round(n.food))
                                : I18n.get("msg.market.lost", market), n.x, n.z);
                    }
                    if (ours) {
                        minimap.ping(n.x, n.z, BELL_RED);
                    }
                    dust.puff(n.x, n.z, 14);
                    Sfx.play(Sfx.Cue.THUD, earshot(n.x, n.z));
                    break;
                case CLOSED:
                default:
                    if (ours) {
                        log.post(I18n.get("msg.market.closed", market), n.x, n.z);
                    }
                    break;
            }
        }
    }

    /** Beacons lit, answered, pulled down and stacked again since the last frame. */
    private void beaconNews() {
        for (com.crownandblade.world.Beacons.News n : regionState.beacons().drainNews()) {
            float x = n.site.x, z = n.site.z;
            boolean ours = n.owner == Faction.PLAYER;
            Warband by = n.band;
            switch (n.kind) {
                case SIGHTED:
                    Sfx.play(Sfx.Cue.FIRE, earshot(x, z));
                    if (ours) {
                        String who = by.captain.name.isEmpty() ? I18n.get(by.faction.key()) : by.captain.name;
                        log.post(I18n.get("msg.beacon.sighted", n.site.name, who), by.x(), by.z());
                        minimap.ping(by.x(), by.z(), BELL_RED);
                        minimap.ping(x, z, BEACON_ORANGE);
                        Sfx.play(Sfx.Cue.HORN, 0.7f);
                    } else if (by == band || by != null && by.faction == Faction.PLAYER) {
                        log.post(I18n.get("msg.beacon.seen", n.site.name), x, z);
                        minimap.ping(x, z, BEACON_ORANGE);
                    }
                    break;
                case ANSWERED:
                    Sfx.play(Sfx.Cue.FIRE, earshot(x, z));
                    if (ours) {
                        minimap.ping(x, z, BEACON_ORANGE);
                    }
                    break;
                case CALLED:
                    Sfx.play(Sfx.Cue.FIRE, earshot(x, z));
                    minimap.ping(x, z, BEACON_ORANGE);
                    break;
                case PULLED_DOWN:
                    if (ours || by != null && by.faction == Faction.PLAYER) {
                        log.post(I18n.get(ours ? "msg.beacon.lost" : "msg.beacon.pulled", n.site.name), x, z);
                        Sfx.play(Sfx.Cue.THUD, earshot(x, z));
                    }
                    dust.puff(x, z, 10);
                    break;
                case READY:
                default:
                    if (ours) {
                        log.post(I18n.get("msg.beacon.ready", n.site.name), x, z);
                    }
                    break;
            }
        }
    }

    private void refreshBridges() {
        for (Object[] b : settlements.drainBridges()) {
            Settlement s = (Settlement) b[0];
            float[] site = (float[]) b[1];
            log.post(I18n.get("msg.bridge", s.name), site[0], site[1]);
            minimap.ping(site[0], site[1], new ColorRGBA(0.85f, 0.65f, 0.4f, 1f));
            Sfx.play(Sfx.Cue.HAMMER, earshot(site[0], site[1]));
        }
        for (Object[] c : settlements.drainCauseways()) {
            Settlement s = (Settlement) c[0];
            Settlement to = (Settlement) c[1];
            @SuppressWarnings("unchecked")
            float[] span = ((java.util.List<float[]>) c[2]).get(0);
            float mx = span[span.length / 4 * 2], mz = span[span.length / 4 * 2 + 1];
            log.post(to == null ? I18n.get("msg.causeway", s.name)
                    : I18n.get("msg.causeway.to", s.name, to.name), mx, mz);
            minimap.ping(mx, mz, new ColorRGBA(0.85f, 0.65f, 0.4f, 1f));
            Sfx.play(Sfx.Cue.HAMMER, earshot(mx, mz));
        }
        int n = map.bridges().size() + map.causeways().size() * 1000;
        if (n == builtBridges) {
            return;
        }
        builtBridges = n;
        minimap.redraw(map);
    }

    /** Forest fires and sickness, as they start and end. */
    private void announceDisasters() {
        float[] fire = wildfire.drainStarted();
        if (fire != null) {
            Settlement near = nearestVillage(fire[0], fire[1]);
            log.post(I18n.get("msg.wildfire", near == null ? "-" : near.name), fire[0], fire[1]);
            minimap.ping(fire[0], fire[1], new ColorRGBA(1f, 0.45f, 0.1f, 1f));
            Sfx.play(Sfx.Cue.FIRE, 0.6f);
        }
        int burnt = wildfire.drainOut();
        if (burnt >= 0) {
            log.post(I18n.get("msg.wildfireout", burnt));
        }
        for (Settlements.Outbreak o : settlements.drainOutbreaks()) {
            Settlement v = o.village;
            String key = o.kind == 0 ? "msg.plague" : o.kind == 1 ? "msg.plaguespread" : "msg.plagueover";
            if (o.kind == 2) {
                log.post(I18n.get(key, v.name, o.dead), v.x, v.z);
            } else {
                log.post(I18n.get(key, v.name), v.x, v.z);
                minimap.ping(v.x, v.z, new ColorRGBA(0.6f, 0.8f, 0.2f, 1f));
            }
        }
    }

    private Settlement nearestVillage(float x, float z) {
        Settlement best = null;
        float bd = Float.MAX_VALUE;
        for (Settlement s : settlements.all()) {
            float d = (float) Math.hypot(s.x - x, s.z - z);
            if (d < bd) {
                bd = d;
                best = s;
            }
        }
        return best;
    }

    /** Days without rain; a long dry spell in summer is when woods catch fire. */
    private int dryDays, dryCheckedDay = -1;
    private com.crownandblade.world.Wildfire wildfire;

    private void drought(boolean raining, int today) {
        if (raining || weather.kind() == Weather.Kind.SNOW) {
            dryDays = 0;
            return;
        }
        dryDays++;
        if (clock.season() != com.crownandblade.core.GameClock.Season.SUMMER || dryDays < 10) {
            return;
        }
        // The longer the drought, the likelier a spark catches; a wet land
        // rarely gets that dry in the first place.
        float chance = 0.025f * Math.min(3f, (dryDays - 9) / 4f);
        if (new java.util.Random(campaign.regionSeed(region) ^ today * 31L).nextFloat() < chance) {
            wildfire.spark(clock.days());
        }
    }

    @Override
    protected void cleanup(Application app) {
        if (loader != null) {
            loader.detach();
            loader = null;
        }
        ambience.stop();
        Sfx.setEcho(null);
        Sfx.setForest(0f);
        stopPasses();
        if (post != null) {
            app.getViewPort().removeProcessor(post);
            post = null;
            diorama = null;
            contact = null;
            bloom = null;
        }
        if (terrain != null) {
            terrain.removeFromParent();
            terrain = null;
        }
        if (worldNode != null) {
            worldNode.removeFromParent();
            worldNode = null;
        }
        if (meadow != null) {
            meadow.stop();
            meadow = null;
        }
        surround = null;
        forest = null;
        wildlife = null;
        vegetation = null;
        fauna = null;
        settlements = null;
        band = null;
        regionState = null;
        bandGeom = null;
        if (worldSprites != null) {
            worldSprites.detach();
            worldSprites = null;
        }
        commandBar = null;
        log = null;
        if (ui != null) {
            ui.removeFromParent();
            ui = null;
        }
        Camera cam = app.getCamera();
        cam.setParallelProjection(false);
        cam.setFrustumPerspective(45f, cam.getWidth() / (float) cam.getHeight(), 1f, 4000f);
        topBar = null;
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
    private final int[] dirtyChunks = new int[4];
    private float offscreenWait;

    /** Every chunk of the forest in one pass over the plants. */
    private void rebuildAllPlants() {
        int n = Vegetation.CHUNKS * Vegetation.CHUNKS;
        int[] all = new int[n];
        for (int i = 0; i < n; i++) {
            all[i] = i;
        }
        forest.rebuild(all, n, vegetation, clock.days(), clock.season());
        for (int i = 0; i < n; i++) {
            vegetation.clearDirty(i);
        }
    }


    /** Trees coming down in view: the crack as they go, dust and boughs as they land. */
    private void fallingTrees(float tpf) {
        for (com.crownandblade.world.Vegetation.Plant p : vegetation.drainToppled()) {
            if (Math.abs(p.x - focus.x) < zoom * 1.6f && Math.abs(p.z - focus.z) < zoom * 1.6f) {
                treeFall.add(p, vegetation.scaleOf(p, clock.days()), clock.season());
            }
        }
        treeFall.update(tpf);
        for (float[] at : treeFall.drainCracks()) {
            float ear = earshot(at[0], at[1]);
            if (ear > 0.05f && treeCooldown <= 0f) {
                Sfx.play(Sfx.Cue.TREE_FALL, ear * Math.min(1f, 0.4f + 0.6f * at[2]), panOf(at[0], at[1]));
                // At high speed a whole wood may go at once; one is heard for all.
                treeCooldown = 0.7f;
            }
        }
        treeCooldown = Math.max(0f, treeCooldown - tpf);
        for (float[] at : treeFall.drainCrashes()) {
            // Thrown up all along the trunk, most where the crown strikes.
            for (int k = 1; k <= 3; k++) {
                float t = 0.3f * k;
                float x = at[0] + (at[2] - at[0]) * t, z = at[1] + (at[3] - at[1]) * t;
                dust.puff(x, z, k + 1);
                debris.burst(k == 2 ? com.crownandblade.render.Debris.Kind.SPLINTER : groundDebris(x, z), x, z, 0.3f, 4);
            }
        }
    }

    private float treeCooldown;

    /** The villages' dogs: for show, and so not part of the saved world. */
    private final com.crownandblade.world.Dogs dogs = new com.crownandblade.world.Dogs();
    private final com.crownandblade.world.Carts carts = com.crownandblade.render.WorldSprites.newCarts();
    /** Seconds before another creak or stroke of a saw may be heard. */
    private float creakGap, strokeGap, canvasGap;

    /** The loudest of a few like sounds, not oftener than it can be told apart. */
    private boolean loudest(Sfx.Cue cue, java.util.List<float[]> at, float gap) {
        float[] best = null;
        float near = 0.08f;
        for (float[] p : at) {
            float n = ear.near(p[0], p[1]);
            if (n > near) {
                near = n;
                best = p;
            }
        }
        if (best == null || gap > 0f) {
            return false;
        }
        Sfx.play(cue, near, ear.pan(best[0], best[1]));
        return true;
    }

    /** Seconds until a shepherd's pipe may be heard again. */
    private float pipeRest;
    private final com.crownandblade.world.Mounts mounts = new com.crownandblade.world.Mounts(
            com.crownandblade.render.WorldSprites.horseTicks(false), com.crownandblade.render.WorldSprites.horseTicks(true),
            com.crownandblade.render.WorldSprites.mountSide());
    private final com.crownandblade.audio.BeastSounds beastSounds = new com.crownandblade.audio.BeastSounds();
    private final com.crownandblade.audio.WorkSounds work = new com.crownandblade.audio.WorkSounds();
    private final com.crownandblade.audio.Foley foley = new com.crownandblade.audio.Foley();
    private final com.crownandblade.audio.Foley.Floor floor = new com.crownandblade.audio.Foley.Floor() {
        @Override
        public com.crownandblade.audio.Ambience.Ground under(float x, float z) {
            return groundUnder(x, z);
        }

        @Override
        public boolean planks(float x, float z) {
            return map.onBridge(x, z) || map.onCauseway(x, z, 1.5f);
        }
    };
    private final com.crownandblade.audio.WorkSounds.Ear ear = new com.crownandblade.audio.WorkSounds.Ear() {
        @Override
        public float near(float x, float z) {
            return earshot(x, z);
        }

        @Override
        public float pan(float x, float z) {
            return panOf(x, z);
        }

        @Override
        public void struck(Sfx.Cue tool, Settlement.Villager by) {
            double a = by.facing * Math.PI / 4.0;
            float dx = (float) (Math.cos(a) + Math.sin(a)) * 0.70710678f;
            float dz = (float) (Math.cos(a) - Math.sin(a)) * 0.70710678f;
            float at = tool == Sfx.Cue.ANVIL ? 0.8f : 1.4f;
            float x = by.x + dx * at, z = by.z + dz * at;
            switch (tool) {
                case ANVIL:
                    sparks.clash(x, z);
                    break;
                case CHOP:
                    debris.burst(com.crownandblade.render.Debris.Kind.SPLINTER, x, z, 0.9f, 2);
                    break;
                case SPLASH: {
                    // Where the net comes in over his left side, or the fish out at the end of the line.
                    boolean net = by.hasBoat;
                    ripples.splash(net ? by.x + dz * 1.0f : by.x + dx * 2.6f, net ? by.z - dx * 1.0f : by.z + dz * 2.6f, net ? 0.30f : 0.45f);
                    break;
                }
                case HOE:
                    debris.burst(groundDebris(x, z), x, z, 0.05f, 1);
                    break;
                case MOW:
                    debris.burst(com.crownandblade.render.Debris.Kind.CHAFF, x, z, 0.3f, 2);
                    break;
                case THRESH:
                    debris.burst(com.crownandblade.render.Debris.Kind.CHAFF, x, z, 0.1f, 4);
                    break;
                default:
                    break;
            }
        }
    };

    /** Mist on the water, pools in the fields, and a bow when the sun breaks through. */
    private void afterRain(float tpf) {
        boolean falling = weather.isFalling(), raining = falling && weather.kind() == Weather.Kind.RAIN;
        puddles = Math.max(clock.season() == GameClock.Season.WINTER ? 0f : wetness, puddles - tpf / 60f);
        ground.setFloat("Puddle", puddles);
        float bySeason;
        switch (clock.season()) {
            case AUTUMN:
                bySeason = 1f;
                break;
            case WINTER:
                bySeason = 0.55f;
                break;
            case SPRING:
                bySeason = 0.85f;
                break;
            default:
                bySeason = 0.65f;
                break;
        }
        // Wind scatters it and rain beats it down; a wet field steams a little.
        float want = falling ? 0f : bySeason * Math.max(0f, 1.15f - 1.5f * wind.strength())
                * Math.min(1f, daylight.haze() + 0.35f * puddles);
        hazeNow += (want - hazeNow) * Math.min(1f, tpf * 0.4f);
        haze.update(realTime, hazeNow, wind, focus.x, focus.z, zoom);
        if (raining) {
            shower = Math.max(shower, weather.intensity());
        } else if (shower > 0f) {
            if (!falling && shower > 0.35f && daylight.night() < 0.1f && daylight.lamps() < 0.1f
                    && fxRng.nextFloat() < 0.7f) {
                rainbow.rise(focus.x, Math.max(0f, map.elevationAt(focus.x, focus.z)), focus.z);
            }
            shower = 0f;
        }
        rainbow.update(tpf, raining ? 0f : 1f - Math.min(1f, daylight.night() * 3f), zoom);
        ambience.setDrip(raining ? 0f : puddles);
    }

    private float hazeNow;
    private com.crownandblade.render.Sunlight sunlight;
    private com.crownandblade.render.Reflections reflections;

    /** What looks at the world once more before the picture is drawn, as fine as the settings have it. */
    private void passes() {
        stopPasses();
        com.crownandblade.core.Quality q = com.crownandblade.core.Quality.now();
        com.jme3.renderer.RenderManager rm = getApplication().getRenderManager();
        if (q.shadows > 0) {
            sunlight = new com.crownandblade.render.Sunlight(rm, worldNode, ground, q.shadows);
        }
        if (q.mirror > 0) {
            reflections = new com.crownandblade.render.Reflections(rm, worldNode, ground, map, q.mirror);
        }
    }

    private void stopPasses() {
        if (sunlight != null) {
            sunlight.stop();
            sunlight = null;
        }
        if (reflections != null) {
            reflections.stop();
            reflections = null;
        }
    }

    /** Dots of the screen to a unit of the world, less where less detail is asked for. */
    private float dots() {
        return getApplication().getCamera().getHeight() / (2f * zoom) * com.crownandblade.core.Quality.now().detail;
    }

    private HudText counter;
    private float counted, slowest;
    private int frames;

    /** Frames in the last second, and how long the slowest of them took. */
    private void countFrames(float tpf) {
        counter.setVisible(com.crownandblade.core.Quality.counted());
        counted += tpf;
        slowest = Math.max(slowest, tpf);
        frames++;
        if (counted >= 1f) {
            counter.setText(Math.round(frames / counted) + " FPS   max " + Math.round(slowest * 1000f) + " ms");
            counted = slowest = 0f;
            frames = 0;
        }
    }

    private final com.crownandblade.render.Daylight daylight = new com.crownandblade.render.Daylight();

    /** Moves the light on and hands it to everything that shines, casts a shadow or sleeps. */
    private void hourOfLight(float tpf) {
        daylight.update(tpf, lookEffects && diorama != null);
        float blaze = daylight.blaze(), overcast = weather.isFalling() ? weather.intensity() : 0f;
        worldSprites.setBlaze(blaze);
        worldSprites.setHour(daylight.lamps(), daylight.night(), snowCover(), wetness);
        sparks.setBlaze(blaze);
        ground.setFloat("Blaze", blaze);
        float warm = clock.season() == GameClock.Season.SUMMER ? 1f : clock.season() == GameClock.Season.SPRING ? 0.3f : 0f;
        fireflies.update(realTime, warm * Math.max(0f, daylight.night() * 1.5f - 0.5f) * (weather.isFalling() ? 0f : 1f),
                focus.x, focus.z, zoom, blaze);
        // The lights over the fens want a still, dark night, and no frost.
        float eerie = clock.season() == GameClock.Season.WINTER ? 0f : Math.max(0f, Math.min(1f, daylight.night() * 2f - 1f)) * Math.max(0f, 1f - 1.1f * wind.strength()) * (weather.isFalling() ? 0f : 1f);
        worldSprites.wander(regionState.bands, realTime, eerie, blaze, focus.x, focus.z, zoom * 2.4f + 10f);
        // They go to shelter one after another as the rain begins, and come out again after it.
        dryAir = Math.max(0f, Math.min(1f, dryAir + (weather.isFalling() ? -tpf / 3f : tpf / 6f)));
        float fair = Math.max(0f, 1f - daylight.night() * 3f) * dryAir;
        bridgeMesh.update(getApplication().getAssetManager(), tpf, settlements, daylight.sun(overcast));
        Camera eye = getApplication().getCamera();
        if (sunlight != null) {
            sunlight.update(daylight.sun(overcast), focus.x, focusGround, focus.z, zoom * eye.getWidth() / eye.getHeight(), zoom, lookEffects);
        }
        if (reflections != null) {
            reflections.update(eye, focus.x, focusGround, focus.z, zoom * eye.getWidth() / eye.getHeight(), zoom, lookEffects);
        }
        countFrames(getApplication().getTimer().getTimePerFrame());
        bridgeMesh.light(realTime, bridgeTint, clouds, mist, wind, snowCover(), wetness, blaze);
        bridgeMesh.fires(worldSprites.fires(), worldSprites.firesLit());
        streams.update();
        streams.light(realTime, bridgeTint, clouds, mist, wind, snowCover(), wetness, blaze);
        streams.fires(worldSprites.fires(), worldSprites.firesLit());
        woodland.update(vegetation, settlements, clock.season(), focus.x, focus.z, zoom);
        woodland.light(realTime, bridgeTint, clouds, mist, wind, snowCover(), wetness, blaze);
        woodland.fires(worldSprites.fires(), worldSprites.firesLit());
        pastures.update(settlements, clock.season(), clock.seasonProgress(), woodland.places());
        pastures.light(realTime, bridgeTint, clouds, mist, wind, snowCover(), wetness, blaze);
        pastures.fires(worldSprites.fires(), worldSprites.firesLit());
        windmills.place(settlements, pastures.places(), woodland.places(), wind);
        windmills.update(worldSprites.lively(), wind, daylight.night(), weather.isFalling() ? weather.intensity() : 0f, daylight.sun(overcast));
        windmills.light(realTime, bridgeTint, clouds, mist, wind, snowCover(), wetness, blaze);
        windmills.fires(worldSprites.fires(), worldSprites.firesLit());
        mines.place(settlements, windmills.places(), pastures.places(), woodland.places());
        mines.update(worldSprites.lively(), daylight.night(), weather.isFalling() ? weather.intensity() : 0f);
        mines.light(realTime, bridgeTint, clouds, mist, wind, snowCover(), wetness, blaze);
        mines.fires(worldSprites.fires(), worldSprites.firesLit());
        rocks.light(realTime, bridgeTint, clouds, mist, wind, snowCover(), wetness, blaze);
        rocks.fires(worldSprites.fires(), worldSprites.firesLit());
        encampments.light(realTime, bridgeTint, clouds, mist, wind, snowCover(), wetness, blaze);
        encampments.fires(worldSprites.fires(), worldSprites.firesLit());
        shores.update(settlements);
        shores.light(realTime, bridgeTint, clouds, mist, wind, snowCover(), wetness, blaze);
        shores.fires(worldSprites.fires(), worldSprites.firesLit());
        fens.update(settlements, clock.season(), clock.seasonProgress());
        fens.light(realTime, bridgeTint, clouds, mist, wind, snowCover(), wetness, blaze);
        fens.fires(worldSprites.fires(), worldSprites.firesLit());
        forts.light(realTime, bridgeTint, clouds, mist, wind, snowCover(), wetness, blaze);
        forts.fires(worldSprites.fires(), worldSprites.firesLit());
        monuments.light(realTime, bridgeTint, clouds, mist, wind, snowCover(), wetness, blaze);
        monuments.fires(worldSprites.fires(), worldSprites.firesLit());
        squares.light(realTime, bridgeTint, clouds, mist, wind, snowCover(), wetness, blaze);
        squares.fires(worldSprites.fires(), worldSprites.firesLit());
        bulwarks.light(realTime, bridgeTint, clouds, mist, wind, snowCover(), wetness, blaze);
        bulwarks.fires(worldSprites.fires(), worldSprites.firesLit());
        fleet.light(realTime, bridgeTint, clouds, mist, wind, snowCover(), wetness, blaze);
        fleet.fires(worldSprites.fires(), worldSprites.firesLit());
        watermills.light(realTime, bridgeTint, clouds, mist, wind, snowCover(), wetness, blaze);
        watermills.fires(worldSprites.fires(), worldSprites.firesLit());
        tents.light(realTime, bridgeTint, clouds, mist, wind, snowCover(), wetness, blaze);
        tents.fires(worldSprites.fires(), worldSprites.firesLit());
        wagons.light(realTime, bridgeTint, clouds, mist, wind, snowCover(), wetness, blaze);
        wagons.fires(worldSprites.fires(), worldSprites.firesLit());
        hearths.light(realTime, bridgeTint, clouds, mist, wind, snowCover(), wetness, blaze);
        hearths.fires(worldSprites.fires(), worldSprites.firesLit());
        tilth.view(dots());
        tilth.light(realTime, bridgeTint, clouds, mist, wind, snowCover(), wetness, blaze);
        tilth.fires(worldSprites.fires(), worldSprites.firesLit());
        tilth.parted(parting);
        meadow.update(Math.min(0.1f, getApplication().getTimer().getTimePerFrame()), focus.x, focus.z, zoom, getApplication().getCamera().getWidth() / (float) getApplication().getCamera().getHeight(), dots(),
                settlements, battlefield, clock.season(), clock.seasonProgress());
        meadow.light(realTime, groundTint, clouds, mist, wind, snowCover(), wetness, blaze);
        meadow.fires(worldSprites.fires(), worldSprites.firesLit());
        meadow.parted(parting);
        beasts.view(dots());
        beasts.light(realTime, bridgeTint, clouds, mist, wind, wetness, blaze);
        beasts.fires(worldSprites.fires(), worldSprites.firesLit());
        sprites.view(dots());
        sprites.light(realTime, bridgeTint, clouds, mist, wind, snowCover(), wetness, blaze);
        sprites.fires(worldSprites.fires(), worldSprites.firesLit());
        wildwood.update(focus.x, focus.z, zoom, dots());
        wildwood.light(realTime, bridgeTint, clouds, mist, wind, snowCover(), wetness, blaze);
        cottages.view(dots());
        cottages.light(realTime, bridgeTint, clouds, mist, wind, snowCover(), wetness, blaze);
        cottages.fires(worldSprites.fires(), worldSprites.firesLit());
        worldSprites.tend(settlements, clock.season(), clock.seasonProgress());
        homesteads.light(realTime, bridgeTint, clouds, mist, wind, snowCover(), wetness, blaze);
        homesteads.fires(worldSprites.fires(), worldSprites.firesLit());
        waysides.update(settlements);
        rocks.update(settlements, waysides.places());
        waysides.light(realTime, bridgeTint, clouds, mist, wind, snowCover(), wetness, blaze);
        waysides.fires(worldSprites.fires(), worldSprites.firesLit());
        jetties.update(settlements.all());
        jetties.light(realTime, bridgeTint, clouds, mist, wind, snowCover(), wetness, blaze);
        jetties.fires(worldSprites.fires(), worldSprites.firesLit());
        churchyards.update(settlements.all(), clock.days());
        churchyards.light(realTime, bridgeTint, clouds, mist, wind, snowCover(), wetness, blaze);
        churchyards.fires(worldSprites.fires(), worldSprites.firesLit());
        for (float[] at : worldSprites.drainTolls()) {
            // One slow stroke at a time, and softer than the alarm.
            Sfx.play(Sfx.Cue.BELL, ear.near(at[0], at[1]) * 0.35f, ear.pan(at[0], at[1]));
        }
        float roar = 0f, roarPan = 0f;
        for (float[] at : streams.loud()) {
            float near = earshot(at[0], at[1]) * at[2];
            if (near > roar) {
                roar = near;
                roarPan = panOf(at[0], at[1]);
            }
        }
        ambience.setRapids(roar, roarPan);
        for (float[] f : bridgeMesh.drainFalls()) {
            // What is left of the deck goes into the river.
            Sfx.play(Sfx.Cue.COLLAPSE, ear.near(f[0], f[1]) * 0.8f, ear.pan(f[0], f[1]));
            for (float t = -f[2] * 0.7f; t <= f[2] * 0.7f; t += 1.1f) {
                float px = f[0] + f[3] * t, pz = f[1] + f[4] * t;
                ripples.splash(px, pz, 0.9f);
                debris.burst(com.crownandblade.render.Debris.Kind.SPLINTER, px, pz, 0.9f, 7);
                dust.puff(px, pz, 2);
            }
        }
        oldAir.update(realTime, daylight.night(), hazeNow, dryAir, clock.season() != GameClock.Season.WINTER, Math.min(1f, wind.strength()), blaze,
                regionState.bands, focus.x, focus.z, zoom);
        smallLife.setSlides(worldSprites.drainSlides());
        smallLife.update(realTime, clock.season(), fair, Math.min(1f, wind.strength()), snowCover(), settlements.all(), focus.x, focus.z, zoom);
        float hum = 0f, humPan = 0f;
        for (Settlement s : settlements.all()) {
            float[] at = smallLife.hives(s);
            float near = at == null || s.population() == 0 ? 0f : earshot(at[0], at[1]);
            if (near > hum) {
                hum = near;
                humPan = panOf(at[0], at[1]);
            }
        }
        ambience.setHives(hum * fair, humPan);
        // The players at a harvest home: heard from their fire, and the music of the region gives way to them.
        float tune = 0f, tunePan = 0f;
        for (Settlement s : settlements.all()) {
            float plays = worldSprites.feastMusic(s);
            plays = plays <= 0f ? 0f : plays * earshot(s.x + Settlement.FEAST_OFFSET, s.z + Settlement.FEAST_OFFSET);
            if (plays > tune) {
                tune = plays;
                tunePan = panOf(s.x, s.z);
            }
        }
        ambience.setFeast(tune, tunePan);
        com.crownandblade.audio.Soundtrack.giveWay(tune);
        afterRain(tpf);
        creakGap -= tpf;
        strokeGap -= tpf;
        if (loudest(Sfx.Cue.CART, carts.drainCreaks(), creakGap)) {
            creakGap = 0.45f;
        }
        if (loudest(Sfx.Cue.SAW, worldSprites.drainStrokes(), strokeGap)) {
            strokeGap = 0.4f;
        }
        for (float[] at : worldSprites.drainChips()) {
            if (zoom < 60f) {
                debris.burst(com.crownandblade.render.Debris.Kind.SPLINTER, at[0], at[1], at[2], (int) at[3]);
            }
        }
        for (float[] at : worldSprites.drainPaddles()) {
            ripples.splash(at[0], at[1], 0.12f);
        }
        for (float[] at : worldSprites.drainSteams()) {
            float near = ear.near(at[0], at[2]), ground = map.elevationAt(at[0], at[2]);
            Sfx.play(Sfx.Cue.HISS, near * 0.6f, ear.pan(at[0], at[2]));
            for (int i = 0; i < 5 && zoom < 62f; i++) {
                float a = fxRng.nextFloat() * 6.2832f;
                dust.breathe(at[0], ground + at[1] + 0.12f * i, at[2], 0.35f * (float) Math.cos(a), 0.35f * (float) Math.sin(a), 2.0f, 1f);
            }
        }
        for (float[] at : worldSprites.drainWalls()) {
            float near = ear.near(at[0], at[1]);
            if (at[2] == 2f) {
                Sfx.play(Sfx.Cue.LADDER, near, ear.pan(at[0], at[1]));
                continue;
            }
            if (at[2] == 3f) {
                Sfx.play(Sfx.Cue.GATE, near, ear.pan(at[0], at[1]));
                continue;
            }
            Sfx.play(at[2] == 0f ? Sfx.Cue.RAM : Sfx.Cue.SNAP, near, ear.pan(at[0], at[1]));
            debris.burst(com.crownandblade.render.Debris.Kind.SPLINTER, at[0], at[1], 1.3f, at[2] == 0f ? 7 : 22);
            dust.puff(at[0], at[1], at[2] == 0f ? 5 : 12);
        }
        if (loudest(Sfx.Cue.CANVAS, worldSprites.drainCampWork(), canvasGap)) {
            canvasGap = 0.5f;
        }
        canvasGap -= tpf;
        for (float[] at : worldSprites.drainClaps()) {
            float near = ear.near(at[0], at[1]);
            if (near > 0.06f) {
                Sfx.play(Sfx.Cue.CLAPPER, near, ear.pan(at[0], at[1]));
            }
        }
        healthBars.setBlaze(blaze);
        if (diorama != null) {
            diorama.setLight(daylight.light(), daylight.night());
        }
        ambience.setHour(daylight.night(), daylight.dawn());
        Soundtrack.setNight(daylight.night());
    }

    /** Brings a bolt down about the middle of the view, on the highest of a few places. */
    private void strikeBolt() {
        com.jme3.renderer.Camera cam = getApplication().getCamera();
        float bx = 0f, bz = 0f, by = Float.NEGATIVE_INFINITY, wide = cam.getWidth() / (float) cam.getHeight();
        int last = BattleMap.VERTS - 1;
        for (int k = 0; k < 6; k++) {
            float up = zoom * (0.65f * (float) Math.random() - 0.15f), side = zoom * wide * 1.6f * ((float) Math.random() - 0.5f);
            float x = focus.x - 0.7071f * up + 0.7071f * side, z = focus.z - 0.7071f * up - 0.7071f * side;
            if (x < 2f || z < 2f || x > last - 2 || z > last - 2) {
                continue;
            }
            float y = Math.max(map.elevationAt(x, z), map.waterLine());
            if (y > by) {
                bx = x;
                bz = z;
                by = y;
            }
        }
        if (by > Float.NEGATIVE_INFINITY) {
            bolt.strike(bx, by, bz, zoom);
        }
    }

    /** Lightning and thunder at the height of a downpour. */
    private void lightning(float tpf) {
        boolean stormy = weather.kind() == Weather.Kind.RAIN && weather.isFalling() && weather.intensity() > 0.62f;
        storm.update(tpf, stormy, weather.intensity());
        if (storm.drainStrike()) {
            strikeBolt();
        }
        bolt.shine(lookEffects ? storm.bolt() : 0f);
        if (diorama != null) {
            diorama.setFlash(storm.flash());
        }
        float[] clap = storm.drainClap();
        if (clap != null) {
            Sfx.play(clap[0] > 0.62f ? Sfx.Cue.THUNDER : Sfx.Cue.THUNDER_FAR, clap[0], clap[1]);
        }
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
                || (selection.kind == Picker.Kind.SOLDIER && selection.band != null
                && !selection.band.soldiers().contains(selection.soldier))
                || (selection.kind == Picker.Kind.VILLAGER && selection.villager != null
                && !selection.settlement.villagers.contains(selection.villager))
                || (selection.kind == Picker.Kind.PEDLAR && selection.pedlar != null
                && (selection.pedlar.gone || !settlements.pedlars().all().contains(selection.pedlar)));
        if (gone) {
            // The subject died while selected; the panel must not keep
            // reporting an animal that is no longer in the world.
            selection = null;
            stats.update("", "", com.jme3.math.ColorRGBA.Gray);
            return;
        }
        Picker.Info info = Picker.info(selection, map, vegetation, fauna, clock.days());
        stats.update(info.title, info.rows, info.accent, info.gauges);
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

    /**
     * Plays work sounds only for work the player can see.
     *
     * Earshot is tied to the view rather than to a fixed distance: zoomed out
     * over the whole region, every woodcutter chopping at once is a rattle, and
     * zoomed in on one village its own woodcutter should be audible.
     */
    private float howlTimer = 20f;
    private float wolfNewsCooldown;

    /**
     * Wolves: howling from the pack in the cold seasons, and word when they
     * take animals near one of our villages - once in a while, not per kill.
     */
    private int knownWolves = -1;

    private void wolves(float tpf) {
        wolfNewsCooldown = Math.max(0f, wolfNewsCooldown - tpf);
        int count = fauna.wolfCount();
        if (count > 0 && knownWolves == 0) {
            for (Fauna.Sheep w : fauna.sheep()) {
                if (w.wolf) {
                    log.post(I18n.get("msg.wolvesarrive"), w.x, w.z);
                    break;
                }
            }
        }
        knownWolves = count;
        for (float[] k : fauna.drainWolfKills()) {
            if (wolfNewsCooldown > 0f) {
                continue;
            }
            for (Settlement s : settlements.all()) {
                if (s.owner == Faction.PLAYER && Math.hypot(s.x - k[0], s.z - k[1]) < 70) {
                    log.post(I18n.get("msg.wolves", s.name), k[0], k[1]);
                    wolfNewsCooldown = 90f;
                    break;
                }
            }
        }
        howlTimer -= tpf;
        if (howlTimer > 0f) {
            return;
        }
        howlTimer = 25f + (float) Math.random() * 30f;
        GameClock.Season season = clock.season();
        if (season != GameClock.Season.AUTUMN && season != GameClock.Season.WINTER) {
            return;
        }
        Fauna.Sheep nearest = null;
        float best = Float.MAX_VALUE;
        for (Fauna.Sheep w : fauna.sheep()) {
            if (w.wolf) {
                float d = (w.x - focus.x) * (w.x - focus.x) + (w.z - focus.z) * (w.z - focus.z);
                if (d < best) {
                    best = d;
                    nearest = w;
                }
            }
        }
        if (nearest != null) {
            // Howls carry: heard well beyond the view, faint at the edge.
            float d = (float) Math.sqrt(best);
            float gain = Math.max(0.15f, 1f - d / (zoom * 4f));
            Sfx.play(Sfx.Cue.HOWL, gain);
        }
    }

    private float tradeNewsCooldown;

    /** Caravans arriving in or sent from our villages, reported now and then. */
    private void announceTrades(float tpf) {
        tradeNewsCooldown = Math.max(0f, tradeNewsCooldown - tpf);
        for (Settlements.Trade t : settlements.drainTrades()) {
            Sfx.play(Sfx.Cue.TRADE, earshot(t.to.x, t.to.z), panOf(t.to.x, t.to.z));
            boolean ours = t.from.owner == Faction.PLAYER || t.to.owner == Faction.PLAYER;
            if (ours && tradeNewsCooldown <= 0f) {
                String key = t.cargo == 1 ? "msg.caravan.timber" : t.cargo == 2 ? "msg.caravan.iron"
                        : t.cargo == 4 ? "msg.caravan.wool" : "msg.caravan";
                log.post(I18n.get(key, t.from.name, t.to.name, Math.round(t.food),
                        Math.round(t.wood)), t.to.x, t.to.z);
                tradeNewsCooldown = 45f;
            }
        }
    }

    /** How wet the ground is: soaks under rain, dries over a couple of days. */
    private float wetness;

    /**
     * What the weather is doing to the field, for the top bar: a downpour
     * (workers indoors, bows poor), rain (bows poor), or mud after it (slow
     * going). Empty when none of it matters.
     */
    private String groundState() {
        boolean raining = weather.kind() == Weather.Kind.RAIN && weather.isFalling();
        if (raining) {
            return weather.intensity() > 0.7f ? "hud.downpour" : "hud.rain";
        }
        return wetness > 0.4f ? "hud.mud" : "";
    }

    private void soak(float days) {
        boolean raining = weather.kind() == Weather.Kind.RAIN && weather.isFalling();
        if (raining) {
            float want = Math.min(1f, 0.35f + weather.intensity());
            wetness += (want - wetness) * Math.min(1f, days * 2.5f);
        } else {
            // Summer sun dries it in a day; spring and autumn take longer.
            float dry = clock.season() == GameClock.Season.SUMMER ? 1.2f : 0.5f;
            wetness = Math.max(0f, wetness - days * dry);
        }
        if (clock.season() == GameClock.Season.WINTER) {
            // Under snow the ground is frozen, not muddy.
            wetness = Math.max(0f, wetness - days * 2f);
        }
        map.tracks().setWet(wetness);
        ground.setFloat("Wet", wetness);
        ground.setFloat("Rain", raining ? Math.min(1f, weather.intensity() + 0.3f) : 0f);
        if (diorama != null) {
            // Warm light in summer and autumn, cold in winter; rain greys it all.
            float warmth;
            switch (clock.season()) {
                case SPRING:
                    warmth = 0.3f;
                    break;
                case SUMMER:
                    warmth = 0.6f;
                    break;
                case AUTUMN:
                    warmth = 0.9f;
                    break;
                default:
                    warmth = -0.7f;
                    break;
            }
            float grey = weather.isFalling() ? 0.5f + 0.5f * weather.intensity() : 0f;
            diorama.setGrade(warmth * (1f - 0.6f * grey), 1.08f - 0.16f * grey);
        }
    }

    /** Wind for the chimney smoke: brisk under rain or snow, light otherwise. */
    private float airWind() {
        float base = clock.season() == GameClock.Season.AUTUMN ? 0.3f : 0.15f;
        return weather.isFalling() ? Math.min(1f, base + 0.25f + 0.45f * weather.intensity()) : base;
    }

    /** How hard the hearths burn: for warmth in the cold months, for the pot in summer. */
    private float hearthFires() {
        switch (clock.season()) {
            case WINTER:
                return 1f;
            case AUTUMN:
                return 0.7f;
            case SPRING:
                return 0.55f;
            default:
                return 0.35f;
        }
    }

    /** Finished palisades round our villages are worth a line in the log. */
    private void announcePalisades() {
        for (Settlement s : settlements.all()) {
            if (s.palisadeDone) {
                s.palisadeDone = false;
                if (s.owner == Faction.PLAYER) {
                    log.post(I18n.get("msg.palisade", s.name), s.x, s.z);
                }
            }
        }
    }

    /** New and rebuilt houses: heard where they go up, reported if ours. */
    private void announceBuilds() {
        for (Settlements.Build b : settlements.drainBuilds()) {
            Sfx.play(Sfx.Cue.HAMMER, earshot(b.house.x, b.house.z), panOf(b.house.x, b.house.z));
            if (b.village.owner == Faction.PLAYER) {
                log.post(I18n.get(b.fresh ? "msg.built" : "msg.rebuilt", b.village.name),
                        b.house.x, b.house.z);
            }
        }
    }

    private void playNearbyWork() {
        for (float[] at : settlements.drainChopEvents()) {
            float ear = earshot(at[0], at[1]);
            if (ear > 0.05f) {
                Sfx.play(Sfx.Cue.CHOP, ear, panOf(at[0], at[1]));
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
        java.util.List<float[]> figures = new java.util.ArrayList<>();

        com.crownandblade.world.Patrol round = commanded() == null ? null : regionState.patrolOf(commanded());
        if (round != null) {
            // The round of the band under command, dotted from place to place.
            java.util.List<float[]> stops = round.stops();
            ColorRGBA c = commanded().faction.colour();
            for (int i = 0; i < stops.size(); i++) {
                float[] a = stops.get(i), b = stops.get((i + 1) % stops.size());
                int n = Math.max(1, Math.round((float) Math.hypot(b[0] - a[0], b[1] - a[1]) / 9f));
                for (int k = 1; k < n; k++) {
                    float t = k / (float) n;
                    dots.add(new float[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t,
                        0.4f + 0.6f * c.r, 0.4f + 0.6f * c.g, 0.4f + 0.6f * c.b, 1.5f});
                }
            }
        }
        for (com.crownandblade.world.Landmarks.Site l : map.landmarks().all()) {
            if (l.lit > 0f) {
                // A burning beacon beats in fire colours.
                float beat = 0.5f + 0.5f * (float) Math.sin(realTime * 7f);
                dots.add(new float[]{l.x, l.z, 0.35f, 0.08f, 0.02f, 6.2f + beat});
                dots.add(new float[]{l.x, l.z, 1f, 0.55f + 0.3f * beat, 0.12f, 4.4f + beat});
                continue;
            }
            // The old places as small stone-grey marks, under everything else.
            dots.add(new float[]{l.x, l.z, 0.12f, 0.10f, 0.08f, 3.4f});
            ColorRGBA held = l.owner == null ? null : l.owner.colour();
            dots.add(held == null ? new float[]{l.x, l.z, 0.80f, 0.78f, 0.70f, 2.4f}
                    : new float[]{l.x, l.z, held.r, held.g, held.b, l.fortified() ? 3.0f : 2.4f});
        }
        for (Settlement s : settlements.all()) {
            // A village in trouble wears a frame in the trouble's colour
            // under its dot, so it shows even when it is off the screen.
            // Sieges and fires beat like the badges over the square.
            VillageMarkers.Trouble t = VillageMarkers.worst(s);
            if (t != null) {
                float beat = t.urgent ? 0.8f + 0.8f * (0.5f + 0.5f * (float) Math.sin(realTime * 6f)) : 0.8f;
                dots.add(new float[]{s.x, s.z, 0.05f, 0.04f, 0.03f, 7.6f + beat});
                dots.add(new float[]{s.x, s.z, t.rim.getRed() / 255f, t.rim.getGreen() / 255f,
                    t.rim.getBlue() / 255f, 6.4f + beat});
            }
            ColorRGBA c = s.owner.colour();
            dots.add(new float[]{s.x, s.z, c.r, c.g, c.b, 4.5f});
        }
        for (com.crownandblade.world.Pedlars.Pedlar p : settlements.pedlars().all()) {
            if (!p.gone) {
                dots.add(new float[]{p.x, p.z, 0.05f, 0.04f, 0.03f, 4.2f});
                dots.add(new float[]{p.x, p.z, 0.85f, 0.32f, 0.22f, 3.2f});
            }
        }
        for (Settlement s : settlements.all()) {
            ColorRGBA c = s.owner.colour();
            for (Settlement.Villager v : s.villagers) {
                dots.add(new float[]{v.x, v.z, c.r * 0.8f, c.g * 0.8f, c.b * 0.8f, 1.6f});
            }
        }
        for (Warband b : regionState.bands) {
            ColorRGBA own = b.faction.colour();
            for (Warband.Soldier s : b.soldiers()) {
                if (s.hidden) {
                    continue;
                }
                if (s.deserted) {
                    dots.add(new float[]{s.x, s.z, 0.55f, 0.55f, 0.55f, 2.0f});
                } else {
                    dots.add(new float[]{s.x, s.z, own.r, own.g, own.b, 2.2f});
                }
            }
            if (b.alive() && !b.captain.hidden) {
                // Lords as figures in their faction's colour, over everything else.
                ColorRGBA c = b.faction.colour();
                figures.add(new float[]{b.x(), b.z(), c.r, c.g, c.b, b.lieutenant ? 9f : 12f,
                    b.faction == band.faction ? 1f : 0f});
            }
        }
        minimap.updateMarkers(dots);
        minimap.updateCaptains(figures);
    }
}
