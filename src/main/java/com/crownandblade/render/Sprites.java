package com.crownandblade.render;

import com.crownandblade.render.bake.Animals;
import com.crownandblade.render.bake.Figure;
import com.crownandblade.render.bake.Raster;
import com.crownandblade.render.bake.Structures;
import com.crownandblade.render.bake.V;
import com.crownandblade.render.bake.View;
import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector3f;
import com.jme3.math.Vector4f;
import com.jme3.scene.Mesh;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Everyone and everything that is shown by what it is rather than built by a
 * class of its own: people in all they do, and the many small things.
 *
 * These were pictures once, painted at the first start of the game. Now a
 * frame is a recipe: how a thing is drawn, which Sculptor makes solid the
 * first time it is wanted. Nothing is painted and nothing is kept on disk.
 */
public final class Sprites {

    private static Sprites ready;

    public static synchronized Sprites get() {
        if (ready == null) {
            ready = new Sprites();
        }
        return ready;
    }

    private Sprites() {
        planFigures();
        planThings();
    }

    // --------------------------------------------------------------- recipes

    /** How a thing is drawn. */
    interface Draw {
        void into(Raster r);
    }

    /** What stands outside all winter and gathers snow; to be drawn with {@link #SCENERY}. */
    private static final Set<String> WEATHERED = new HashSet<>(Arrays.asList("stall", "well", "mine", "ruin", "mill", "fort", "boulder",
            "stones", "beacon", "market", "fordpost", "shrine", "monument", "stakes", "gate", "stump", "bones", "moored", "hauled", "votive"));
    /** What is broad enough and near enough to the ground to shade it. */
    private static final Set<String> SHADING = new HashSet<>(Arrays.asList("fordpost", "stakes", "gate", "ladder", "ram", "loot", "litter",
            "stump", "bones", "poultry", "snowman", "washing", "boulder", "stones", "beacon", "shrine", "monument"));

    /** The colour of whatever gathers snow: a red below zero, which no faction has. */
    public static final ColorRGBA SCENERY = new ColorRGBA(-1f, 1f, 1f, 1f);

    /** Ends the name of a sheet of things drawn under snow. */
    private static final String SNOWED = ":snow";

    private final Map<String, Frame[]> sheets = new HashMap<>();

    private void recipe(String key, int index, double halfX, double maxY, Draw draw) {
        Frame[] sheet = sheets.getOrDefault(key, new Frame[index + 1]);
        if (index >= sheet.length) {
            sheet = Arrays.copyOf(sheet, index + 1);
        }
        sheet[index] = Frame.thing(draw, (float) halfX, (float) maxY, WEATHERED.contains(key), SHADING.contains(key));
        sheets.put(key, sheet);
    }

    private static final int MANY = 6000;
    /** How long a frame may be kept waiting for things to be made, and how long it has been, in nanoseconds. */
    private static final long LONGEST = 2_000_000L;
    private long spent;
    private final Sculptor hands = new Sculptor();

    /** The thing itself, made when it is first asked for and kept from then on: there are not many. */
    Mesh mesh(Frame f, int level) {
        int k = Math.min(level, f.solid.length - 1);
        if (f.solid[k] == null) {
            if (spent > LONGEST) {
                // Enough for this frame: as it was seen from another distance, if it was.
                for (int i = f.solid.length - 1; i >= 0; i--) {
                    if (f.solid[i] != null) {
                        return f.solid[i];
                    }
                }
                k = f.solid.length - 1;
            }
            long began = System.nanoTime();
            hands.begin(k);
            f.draw.into(hands);
            if (k == 0 && hands.done().triangles() > MANY) {
                // Made of so many pieces that none needs to be as round as all that.
                hands.begin(1);
                f.draw.into(hands);
            }
            f.solid[k] = hands.done().mesh();
            spent += System.nanoTime() - began;
        }
        return f.solid[k];
    }

    // ------------------------------------------------------- what it is made of

    private AssetManager from;
    private Material plain, snowy, shade;
    private int level = 1;

    private void stuff(AssetManager assets) {
        if (from == assets) {
            return;
        }
        from = assets;
        plain = BridgeMesh.timber(assets, false);
        plain.setBoolean("Turning", true);
        plain.setVector3("Livery", new Vector3f(0.3f, 0.3f, 0.3f));
        snowy = BridgeMesh.timber(assets, false);
        snowy.setBoolean("Turning", true);
        snowy.setVector3("Livery", new Vector3f(0.3f, 0.3f, 0.3f));
        shade = BridgeMesh.timber(assets, true);
    }

    Material stuff(AssetManager assets, boolean gathersSnow) {
        stuff(assets);
        return gathersSnow ? snowy : plain;
    }

    Material shade(AssetManager assets) {
        stuff(assets);
        return shade;
    }

    int level() {
        return level;
    }

    /** @param dots how many dots of the screen a unit takes */
    public void view(float dots) {
        spent = 0L;
        level = dots > 20f * (level == 0 ? 0.92f : 1f) ? 0 : dots > 7.5f * (level <= 1 ? 0.92f : 1f) ? 1 : 2;
    }

    public void light(float time, ColorRGBA tint, float clouds, float mist, Wind air, float snow, float wet, float blaze) {
        if (from == null) {
            return;
        }
        BridgeMesh.light(plain, time, tint, clouds, mist, air, 0f, wet * 0.5f, blaze);
        BridgeMesh.light(snowy, time, tint, clouds, mist, air, snow, wet, blaze);
        BridgeMesh.light(shade, time, tint, clouds, mist, air, 0f, 0f, blaze);
    }

    public void fires(Vector4f[] fires, int count) {
        if (from != null) {
            BridgeMesh.fires(plain, fires, count);
            BridgeMesh.fires(snowy, fires, count);
        }
    }

    // ---------------------------------------------------------------- people

    /**
     * What one body can do with one item in hand. These are not pictures any
     * more: a frame only says what is to be seen, and Beasts makes it.
     */
    public static final class FigureSheet {

        private final Figure.Body body;
        private final Figure.Item item;
        private final boolean[] can = new boolean[Figure.Anim.values().length];
        private final Frame[][] frames = new Frame[Figure.Anim.values().length][];

        FigureSheet(Figure.Body body, Figure.Item item) {
            this.body = body;
            this.item = item;
        }

        /**
         * @param direction as {@link View#facing} takes it
         * @param time any non-negative counter in frames; wraps per animation,
         *             except death, which holds on its last frame
         */
        public Frame frame(Figure.Anim anim, int direction, float time) {
            Figure.Anim a = resolve(anim);
            // The clock counts in cycle ticks; there may be more frames.
            int n = a.frames, step = (int) Math.floor(time * n / a.cycle);
            int i = a.falls() ? Math.min(Math.max(0, step), n - 1) : Math.floorMod(step, n);
            Frame[] set = frames[a.ordinal()];
            if (set == null) {
                set = frames[a.ordinal()] = new Frame[n * View.FINE];
            }
            int at = (direction & View.FINE - 1) * n + i;
            if (set[at] == null) {
                set[at] = Frame.person(body, item, a, i, direction & View.FINE - 1);
            }
            return set[at];
        }

        public boolean has(Figure.Anim anim) {
            return can[anim.ordinal()];
        }

        private Figure.Anim resolve(Figure.Anim anim) {
            if (has(anim)) {
                return anim;
            }
            switch (anim) {
                case CARRY:
                    return Figure.Anim.WALK;
                case DEATH_BACK:
                case DEATH_LEFT:
                case DEATH_RIGHT:
                    return Figure.Anim.DEATH;
                case BENT:
                case LURCH:
                    return resolve(Figure.Anim.HIT);
                case ATTACK2:
                    return resolve(Figure.Anim.ATTACK);
                case ATTACK:
                    return has(Figure.Anim.WORK) ? Figure.Anim.WORK : Figure.Anim.IDLE;
                case WORK:
                    return has(Figure.Anim.ATTACK) ? Figure.Anim.ATTACK : Figure.Anim.IDLE;
                default:
                    return Figure.Anim.IDLE;
            }
        }
    }

    private final Map<String, FigureSheet> figures = new HashMap<>();
    private FigureSheet[][] figureCache;

    /** The sheet for a body and what it holds; an array lookup after the first call. */
    public FigureSheet figure(Figure.Body body, Figure.Item item) {
        FigureSheet[][] cache = figureCache;
        if (cache == null) {
            cache = new FigureSheet[Figure.Body.values().length][Figure.Item.values().length];
            for (Figure.Body b : Figure.Body.values()) {
                for (Figure.Item i : Figure.Item.values()) {
                    cache[b.ordinal()][i.ordinal()] = findFigure(b, i);
                }
            }
            figureCache = cache;
        }
        return cache[body.ordinal()][item.ordinal()];
    }

    private FigureSheet findFigure(Figure.Body body, Figure.Item item) {
        FigureSheet s = figures.get(body + ":" + item);
        if (s == null) {
            s = figures.get(body.plain() + ":" + item);
        }
        if (s == null) {
            s = figures.get(Figure.Body.MAN + ":" + item);
        }
        if (s == null) {
            s = figures.get(body + ":" + Figure.Item.NONE);
        }
        if (s == null) {
            s = figures.get(Figure.Body.MAN + ":" + Figure.Item.NONE);
        }
        return s;
    }

    private final Map<String, float[]> sills = new HashMap<>();

    /**
     * Where the front door of a house is, on the ground from its middle, and
     * the way it faces: {x, z, dx, dz}; null for none.
     *
     * @param kind null for a trade house, its trade the variant
     */
    public float[] sill(Structures.Kind kind, int style, int variant, int orientation) {
        return sills.computeIfAbsent(kind + ":" + style + ":" + variant + ":" + (orientation & 7), k -> {
            hands.begin(2);
            hands.sill = null;
            Structures.fitted(hands, kind, style, variant, orientation & 7, -3);
            V at = hands.sill, out = hands.sillOut;
            return at == null ? new float[0] : new float[]{(float) at.x, (float) at.z, (float) out.x, (float) out.z};
        });
    }

    // ---------------------------------------------------------------- things

    public Frame mine() {
        return sheets.get("mine")[0];
    }

    /** Height of a torch on a stake, in world units. */
    static final float TORCH_STAKE = 2.1f;

    /** A torch: carried, or planted in the ground on a stake. */
    public Frame torch(boolean staked) {
        return sheets.get("torch")[staked ? 1 : 0];
    }

    public Frame boulder(int variant) {
        return sheets.get("boulder")[variant & 3];
    }

    /** The sprite of an old site: a ruined fort, standing stones, a shrine. */
    /** A water mill, its wheel toward {@code orientation}. */
    public Frame mill(int orientation) {
        return sheets.get("mill")[orientation & 7];
    }

    /** Its wheel, {@code eighths} of a turn round. */
    public Frame millWheel(int orientation, float eighths) {
        int turn = Math.floorMod((int) Math.floor(eighths * Structures.WHEEL_TURNS), Structures.WHEEL_TURNS);
        return sheets.get("millwheel")[(orientation & 7) * Structures.WHEEL_TURNS + turn];
    }

    /** A ruin rebuilt as a fort. */
    public Frame fort() {
        return sheets.get("fort")[0];
    }

    /** The post that marks a ford. */
    public Frame fordPost() {
        return sheets.get("fordpost")[0];
    }

    /** A hilltop beacon: 0 bare, 1 half a pyre, 2 ready to light. */
    public Frame beacon(int stage) {
        return sheets.get("beacon")[stage];
    }

    /** The stone before a shrine with so many candles on it. */
    public Frame votive(int candles) {
        return sheets.get("votive")[candles];
    }

    public Frame landmark(com.crownandblade.world.Landmarks.Kind kind) {
        switch (kind) {
            case RUIN:
                return sheets.get("ruin")[0];
            case STONES:
                return sheets.get("stones")[0];
            case BEACON:
                return beacon(2);
            case MARKET:
                return sheets.get("market")[0];
            case SHRINE:
            default:
                return sheets.get("shrine")[0];
        }
    }

    /** @param turns the crank has let out, 0 with the bucket at the top; {@code full} once it has been down */
    public Frame well(float turns, boolean full) {
        int at = (int) Math.floor(Math.max(0f, turns) * Structures.CRANK_TURN + 0.5f), turn = at % Structures.CRANK_TURN;
        return sheets.get("well")[(at >= Structures.CRANK_TURN ? 1 : full ? 2 : 0) * Structures.CRANK_TURN + turn];
    }

    public Frame monument() {
        return sheets.get("monument")[0];
    }

    public Frame banner(int frame) {
        return sheets.get("banner")[Math.floorMod(frame, Structures.BANNER_FRAMES)];
    }

    public Frame fire(int frame) {
        return sheets.get("fire")[Math.floorMod(frame, Structures.FIRE_FRAMES)];
    }

    public Frame soul(int frame) {
        return sheets.get("soul")[Math.floorMod(frame, Structures.SOUL_FRAMES)];
    }


    /** A run of palisade lying along {@code direction}, whole or broken down. */
    public Frame stakes(int variant, int direction, boolean broken) {
        return sheets.get("stakes")[((broken ? 1 : 0) * Structures.STAKE_WAYS + (direction & 3)) * Structures.STAKE_VARIANTS
                + Math.floorMod(variant, Structures.STAKE_VARIANTS)];
    }

    /** The gate in it. */
    /** @param shut 0 wide open .. 1 shut */
    public Frame palisadeGate(int direction, float shut) {
        int stage = Math.max(0, Math.min(Structures.GATE_STAGES - 1, Math.round(shut * (Structures.GATE_STAGES - 1))));
        return sheets.get("gate")[stage * Structures.STAKE_WAYS + (direction & 3)];
    }

    public Frame ladder(int direction) {
        return sheets.get("ladder")[direction & 7];
    }

    /** A ram: {@code swing} counts its blows while it strikes, below 0 it rolls and {@code rolled} counts quarter turns. */
    public Frame ram(int direction, float swing, float rolled) {
        int f = swing < 0f ? Math.floorMod((int) Math.floor(rolled * Structures.RAM_ROLL), Structures.RAM_ROLL)
                : Structures.RAM_ROLL + (int) ((swing - Math.floor(swing)) * Structures.RAM_SWING);
        return sheets.get("ram")[(direction & 7) * (Structures.RAM_ROLL + Structures.RAM_SWING) + f];
    }

    /** Broken gear on a battlefield, past picking up; kinds as in Battlefield. */
    public Frame litter(int kind, int direction) {
        return sheets.get("litter")[kind * 8 + (direction & 7)];
    }

    /** Something lying on the ground to be picked up. */
    public Frame loot(int kind, int direction) {
        return sheets.get("loot")[kind * 8 + (direction & 7)];
    }

    /** A rowing boat; the front layer is drawn over whoever sits in it. */
    public Frame boat(int direction, boolean front) {
        return sheets.get(front ? "boat:front" : "boat:back")[direction & 7];
    }

    /**
     * A bird on the wing or on the ground.
     *
     * @param time beat or peck counter; wraps
     */
    public Frame bird(boolean crow, boolean flying, int direction, float time) {
        int f = flying ? Math.floorMod((int) Math.floor(time * Animals.BIRD_FLY_FRAMES / Animals.BIRD_FLY_CYCLE),
                Animals.BIRD_FLY_FRAMES) : Math.floorMod((int) time, Animals.BIRD_REST_FRAMES);
        return sheets.get("bird")[(((crow ? 2 : 0) + (flying ? 1 : 0)) * 8 + (direction & 7)) * Animals.BIRD_STRIDE + f];
    }

    /** A bird of the yard; the frames are described in {@link Animals#poultry}. */
    public Frame poultry(Animals.Poultry kind, int direction, int frame) {
        return sheets.get("poultry")[(kind.ordinal() * 8 + (direction & 7)) * Animals.YARD_FRAMES + frame];
    }

    /** A gull, a duck or an eagle; the frames are described in {@link Animals#fowl}. */
    public Frame fowl(Animals.Fowl kind, int direction, int frame) {
        return sheets.get("fowl")[(kind.ordinal() * 8 + (direction & 7)) * Animals.FOWL_FRAMES + frame];
    }

    /** A courier pigeon in flight. */
    public Frame pigeon(int direction, float time) {
        int f = Math.floorMod((int) Math.floor(time * Animals.BIRD_FLY_FRAMES / Animals.BIRD_FLY_CYCLE),
                Animals.BIRD_FLY_FRAMES);
        return sheets.get("bird")[(5 * 8 + (direction & 7)) * Animals.BIRD_STRIDE + f];
    }

    public Frame stump(int variant) {
        return sheets.get("stump")[Math.floorMod(variant, Structures.REMNANT_VARIANTS)];
    }

    public Frame bones(int variant) {
        return sheets.get("bones")[Math.floorMod(variant, Structures.REMNANT_VARIANTS)];
    }

    /** A leaping fish, level, its tail at some point of its beat. */
    public Frame fish(boolean left, float beat) {
        return sheets.get("fish")[Math.floorMod((int) Math.floor(beat * Animals.FISH_FRAMES), Animals.FISH_FRAMES)
                + (left ? Animals.FISH_FRAMES : 0)];
    }

    /** An arrow in flight, pointing right across the screen. */
    public Frame arrow() {
        return sheets.get("arrow")[0];
    }

    public Frame arrowStuck(int direction) {
        return sheets.get("arrow:stuck")[direction & 7];
    }

    /** A tent going up, {@code up} 0..1, of one of the kinds Camps has. */
    public Frame tent(int kind, int direction, float up) {
        return tent(kind, direction, up, false);
    }

    /** The same, or as it stands under snow. */
    public Frame tent(int kind, int direction, float up, boolean snowed) {
        int stage = Math.max(0, Math.min(Structures.TENT_STAGES - 1, (int) (up * Structures.TENT_STAGES)));
        String under = snowed ? SNOWED : "";
        return kind == Camps.PAVILION ? sheets.get("pavilion" + under)[stage]
                : sheets.get((kind == Camps.TENT ? "tent" : "shelter") + under)[(direction & 7) * Structures.TENT_STAGES + stage];
    }

    /** A boat with nobody in it: at its mooring, or drawn up on the bank and turned over. */
    public Frame idleBoat(int direction, boolean ashore) {
        return sheets.get(ashore ? "hauled" : "moored")[direction & 7];
    }

    /** The stacked arms of a camp as they stand under snow. */
    public Frame snowedArms() {
        return sheets.get("camp" + SNOWED)[0];
    }

    /** Things about a camp: 0 the stacked arms, 1 the pot over the fire, 2 the ashes left behind. */
    public Frame camp(int kind) {
        return sheets.get("camp")[kind];
    }

    /** The broad boat a lord crosses in with his horse; {@code front} its near side alone. */
    public Frame barge(int direction, boolean front) {
        return sheets.get(front ? "barge:front" : "barge:back")[direction & 7];
    }

    /** What is set out for a feast; see Structures.feast. */
    public Frame feast(int thing) {
        return sheets.get("feast")[thing];
    }

    /** Of snow: a ball being rolled, or how far a snowman has got; see Structures.snowman. */
    public Frame snowman(int stage, int look) {
        return sheets.get("snowman")[look * Structures.SNOWMAN + stage];
    }

    /** Washing on a line; see Structures.washing. */
    public Frame washing(int way, int cloths, int frame) {
        return sheets.get("washing")[((way & Structures.WASH_WAYS - 1) * (Structures.WASH_CLOTHS + 1) + cloths) * Structures.WASH_FRAMES
                + (cloths == 0 ? 0 : Math.floorMod(frame, Structures.WASH_FRAMES))];
    }

    /** One market stall, for a village square. */
    public Frame stall() {
        return sheets.get("stall")[0];
    }


    private static final Figure.Anim[] TOOL_ANIMS = {Figure.Anim.IDLE, Figure.Anim.WALK,
        Figure.Anim.CARRY, Figure.Anim.WORK, Figure.Anim.DEATH};
    /** Fishers also row and fish seated in a boat. */
    private static final Figure.Anim[] FISHER_ANIMS = {Figure.Anim.IDLE, Figure.Anim.WALK,
        Figure.Anim.CARRY, Figure.Anim.WORK, Figure.Anim.DEATH, Figure.Anim.ROW, Figure.Anim.ANGLE};
    private static final Figure.Anim[] HUNT_FIGHT_ANIMS = {Figure.Anim.IDLE, Figure.Anim.WALK,
        Figure.Anim.CARRY, Figure.Anim.WORK, Figure.Anim.ATTACK, Figure.Anim.DEATH, Figure.Anim.SIT,
        Figure.Anim.ATTACK2, Figure.Anim.HIT, Figure.Anim.PARRY, Figure.Anim.DEATH_BACK};
    private static final Figure.Anim[] FIGHT_ANIMS = {Figure.Anim.IDLE, Figure.Anim.WALK,
        Figure.Anim.ATTACK, Figure.Anim.DEATH, Figure.Anim.SIT,
        Figure.Anim.ATTACK2, Figure.Anim.HIT, Figure.Anim.PARRY, Figure.Anim.DEATH_BACK};
    /** An archer shoots one way only and has nothing to parry with. */
    private static final Figure.Anim[] BOW_ANIMS = {Figure.Anim.IDLE, Figure.Anim.WALK,
        Figure.Anim.ATTACK, Figure.Anim.DEATH, Figure.Anim.SIT, Figure.Anim.HIT, Figure.Anim.DEATH_BACK};

    /** Crossing water, everyone lays down his arms and rows. */
    private static final Figure.Anim[] ROW_ONLY = {Figure.Anim.ROW};
    /** Round a camp fire. */
    private static final Figure.Anim[] REST_ANIMS = {Figure.Anim.WARM, Figure.Anim.EAT, Figure.Anim.LOUNGE,
        Figure.Anim.HONE, Figure.Anim.SLEEP};
    private static final Figure.Anim[] CLIMB_ONLY = {Figure.Anim.CLIMB};
    private static final Figure.Anim[] RISE_ONLY = {Figure.Anim.RISE};
    /** At the stalls and beside the craftsmen. */
    private static final Figure.Anim[] BENCH_ANIMS = {Figure.Anim.OFFER, Figure.Anim.SAW, Figure.Anim.PUMP, Figure.Anim.MEND};
    private static final Figure.Anim[] OFFER_ONLY = {Figure.Anim.OFFER};
    private static final Figure.Anim[] WORK_ONLY = {Figure.Anim.WORK};
    /** What goes with work: another way of doing it, a breather, taking up and laying by, and the load. */
    private static final Figure.Anim[] ROUND_WORK = {Figure.Anim.WORK2, Figure.Anim.PAUSE, Figure.Anim.TAKE};
    private static final Figure.Anim[] MOWERS = {Figure.Anim.PAUSE, Figure.Anim.TAKE};
    /** What fighters have besides: blows run together, more ways to be struck and to fall. */
    private static final Figure.Anim[] CLOSE_ANIMS = {Figure.Anim.FLOW, Figure.Anim.FLOW_BACK, Figure.Anim.READY,
        Figure.Anim.BENT, Figure.Anim.LURCH, Figure.Anim.DEATH_LEFT, Figure.Anim.DEATH_RIGHT};
    private static final Figure.Anim[] STRUCK_ANIMS = {Figure.Anim.BENT, Figure.Anim.LURCH, Figure.Anim.DEATH_LEFT,
        Figure.Anim.DEATH_RIGHT};
    private static final Figure.Anim[] TUMBLE_ANIMS = {Figure.Anim.TUMBLE_LEFT, Figure.Anim.TUMBLE_RIGHT};
    private static final Figure.Anim[] CHILD_ANIMS = {Figure.Anim.IDLE, Figure.Anim.WALK, Figure.Anim.RUN, Figure.Anim.RING,
        Figure.Anim.SQUAT, Figure.Anim.SCATTER, Figure.Anim.WAVE, Figure.Anim.THROW, Figure.Anim.GLIDE, Figure.Anim.PUSH};
    private static final Figure.Anim[] SHEPHERD_ANIMS = {Figure.Anim.IDLE, Figure.Anim.WALK, Figure.Anim.CARRY, Figure.Anim.DEATH,
        Figure.Anim.LIFT, Figure.Anim.RISE, Figure.Anim.LEAN, Figure.Anim.LEAN_IN, Figure.Anim.WHISTLE, Figure.Anim.PIPING,
        Figure.Anim.PIPE_UP};
    private static final Figure.Anim[] BOAT_ANIMS = {Figure.Anim.HAUL, Figure.Anim.STOW, Figure.Anim.LET_GO, Figure.Anim.SWIG};
    /** For water, with a yoke. */
    private static final Figure.Anim[] WATER_ANIMS = {Figure.Anim.IDLE, Figure.Anim.WALK, Figure.Anim.CARRY, Figure.Anim.CRANK};
    private static final Figure.Anim[] STILL_ANIMS = {Figure.Anim.EASE, Figure.Anim.FIDDLE, Figure.Anim.COLD};
    private static final Figure.Anim[] FEAST_ANIMS = {Figure.Anim.RING, Figure.Anim.SWING, Figure.Anim.CLAP, Figure.Anim.TOAST};
    private static final Figure.Anim[] PLAYERS = {Figure.Anim.STRUM, Figure.Anim.DRUMMING, Figure.Anim.TOOTLE};
    private static final Figure.Anim[] KNEEL_ONLY = {Figure.Anim.KNEEL};
    private static final Figure.Anim[] LIFT_ONLY = {Figure.Anim.LIFT};

    private void planFigures() {
        for (Figure.Body body : new Figure.Body[]{Figure.Body.MAN, Figure.Body.WOMAN}) {
            for (Figure.Item item : new Figure.Item[]{Figure.Item.SCYTHE, Figure.Item.FLAIL, Figure.Item.HAMMER}) {
                planFigure(body, item, WORK_ONLY);
                planFigure(body, item, item == Figure.Item.SCYTHE ? MOWERS : ROUND_WORK);
            }
            planFigure(body, Figure.Item.CROOK, SHEPHERD_ANIMS);
            planFigure(body, Figure.Item.ROD, BOAT_ANIMS);
            for (Figure.Item item : new Figure.Item[]{Figure.Item.HOE, Figure.Item.AXE, Figure.Item.KNIFE, Figure.Item.ROD}) {
                planFigure(body, item, ROUND_WORK);
            }
            for (Figure.Item item : new Figure.Item[]{Figure.Item.HOE, Figure.Item.AXE, Figure.Item.ROD, Figure.Item.KNIFE, Figure.Item.BOW}) {
                planFigure(body, item, LIFT_ONLY);
            }
        }
        for (Figure.Body body : new Figure.Body[]{Figure.Body.NEIGHBOUR, Figure.Body.MAID}) {
            // The commonest work only; for the rest, and under arms, they look as the others do.
            planFigure(body, Figure.Item.NONE, new Figure.Anim[]{Figure.Anim.IDLE, Figure.Anim.WALK, Figure.Anim.DEATH, Figure.Anim.SIT});
            for (Figure.Item item : new Figure.Item[]{Figure.Item.HOE, Figure.Item.AXE, Figure.Item.KNIFE}) {
                planFigure(body, item, TOOL_ANIMS);
                planFigure(body, item, ROUND_WORK);
                planFigure(body, item, LIFT_ONLY);
            }
            for (Figure.Item item : new Figure.Item[]{Figure.Item.SCYTHE, Figure.Item.FLAIL}) {
                planFigure(body, item, WORK_ONLY);
                planFigure(body, item, item == Figure.Item.SCYTHE ? MOWERS : ROUND_WORK);
            }
        }
        Figure.Item[] tools = {Figure.Item.HOE, Figure.Item.AXE, Figure.Item.BOW, Figure.Item.ROD};
        for (Figure.Body body : new Figure.Body[]{Figure.Body.MAN, Figure.Body.WOMAN}) {
            for (Figure.Item item : tools) {
                planFigure(body, item, item == Figure.Item.ROD ? FISHER_ANIMS : TOOL_ANIMS);
            }
        }
        for (Figure.Item item : new Figure.Item[]{Figure.Item.NONE, Figure.Item.BOW, Figure.Item.SPEAR, Figure.Item.SWORD}) {
            for (Figure.Body body : new Figure.Body[]{Figure.Body.SOLDIER, Figure.Body.CLOAKED}) {
                planFigure(body, item, item == Figure.Item.BOW ? STRUCK_ANIMS : CLOSE_ANIMS);
            }
            if (item != Figure.Item.BOW) {
                planFigure(Figure.Body.MAN, item, CLOSE_ANIMS);
            }
        }
        planFigure(Figure.Body.CAPTAIN, Figure.Item.SWORD, CLOSE_ANIMS);
        planFigure(Figure.Body.CAPTAIN, Figure.Item.SWORD, TUMBLE_ANIMS);
        // Men under arms; a spear or sword also hunts, so those two carry
        // the work and carry poses as well.
        for (Figure.Item item : new Figure.Item[]{Figure.Item.SPEAR, Figure.Item.SWORD}) {
            planFigure(Figure.Body.MAN, item, HUNT_FIGHT_ANIMS);
        }
        planFigure(Figure.Body.MAN, Figure.Item.NONE, FIGHT_ANIMS);
        planFigure(Figure.Body.MAN, Figure.Item.KNIFE, TOOL_ANIMS);
        // No woman is called to arms: a huntress has her bow, or a knife.
        planFigure(Figure.Body.WOMAN, Figure.Item.KNIFE, TOOL_ANIMS);
        planFigure(Figure.Body.WOMAN, Figure.Item.NONE,
                new Figure.Anim[]{Figure.Anim.IDLE, Figure.Anim.WALK, Figure.Anim.DEATH, Figure.Anim.SIT});
        for (Figure.Item item : new Figure.Item[]{Figure.Item.NONE, Figure.Item.BOW,
            Figure.Item.SPEAR, Figure.Item.SWORD}) {
            planFigure(Figure.Body.SOLDIER, item, item == Figure.Item.BOW ? BOW_ANIMS : FIGHT_ANIMS);
            planFigure(Figure.Body.CLOAKED, item, item == Figure.Item.BOW ? BOW_ANIMS : FIGHT_ANIMS);
        }
        planFigure(Figure.Body.CAPTAIN, Figure.Item.SWORD, FIGHT_ANIMS);
        for (Figure.Body body : new Figure.Body[]{Figure.Body.SOLDIER, Figure.Body.CLOAKED}) {
            planFigure(body, Figure.Item.NONE, ROW_ONLY);
        }
        planFigure(Figure.Body.CAPTAIN, Figure.Item.SWORD, ROW_ONLY);
        for (Figure.Body body : new Figure.Body[]{Figure.Body.SOLDIER, Figure.Body.CLOAKED}) {
            planFigure(body, Figure.Item.NONE, REST_ANIMS);
            planFigure(body, Figure.Item.NONE, CLIMB_ONLY);
            for (Figure.Item item : new Figure.Item[]{Figure.Item.NONE, Figure.Item.BOW, Figure.Item.SPEAR, Figure.Item.SWORD}) {
                planFigure(body, item, RISE_ONLY);
            }
        }
        planFigure(Figure.Body.CAPTAIN, Figure.Item.SWORD, RISE_ONLY);
        planFigure(Figure.Body.MAN, Figure.Item.NONE, CLIMB_ONLY);
        planFigure(Figure.Body.MAN, Figure.Item.NONE, BENCH_ANIMS);
        planFigure(Figure.Body.WOMAN, Figure.Item.NONE, OFFER_ONLY);
        planFigure(Figure.Body.BOY, Figure.Item.NONE, CHILD_ANIMS);
        planFigure(Figure.Body.GIRL, Figure.Item.NONE, CHILD_ANIMS);
        planFigure(Figure.Body.WOMAN, Figure.Item.PAILS, WATER_ANIMS);
        for (Figure.Body body : new Figure.Body[]{Figure.Body.MAN, Figure.Body.WOMAN, Figure.Body.NEIGHBOUR, Figure.Body.MAID}) {
            planFigure(body, Figure.Item.NONE, FEAST_ANIMS);
            planFigure(body, Figure.Item.NONE, KNEEL_ONLY);
        }
        planFigure(Figure.Body.MAN, Figure.Item.CROOK, KNEEL_ONLY);
        planFigure(Figure.Body.WOMAN, Figure.Item.CROOK, KNEEL_ONLY);
        planFigure(Figure.Body.MAN, Figure.Item.NONE, PLAYERS);
        planFigure(Figure.Body.NEIGHBOUR, Figure.Item.NONE, PLAYERS);
        // Standing about, for all who are seen to stand about.
        for (Figure.Body body : new Figure.Body[]{Figure.Body.MAN, Figure.Body.WOMAN, Figure.Body.NEIGHBOUR, Figure.Body.MAID}) {
            for (Figure.Item item : new Figure.Item[]{Figure.Item.NONE, Figure.Item.HOE, Figure.Item.AXE, Figure.Item.KNIFE}) {
                planFigure(body, item, STILL_ANIMS);
            }
        }
        for (Figure.Body body : new Figure.Body[]{Figure.Body.SOLDIER, Figure.Body.CLOAKED}) {
            for (Figure.Item item : new Figure.Item[]{Figure.Item.NONE, Figure.Item.BOW, Figure.Item.SPEAR, Figure.Item.SWORD}) {
                planFigure(body, item, STILL_ANIMS);
            }
        }
        for (Figure.Item item : new Figure.Item[]{Figure.Item.BOW, Figure.Item.SPEAR, Figure.Item.SWORD}) {
            planFigure(Figure.Body.MAN, item, STILL_ANIMS);
        }
        planFigure(Figure.Body.WOMAN, Figure.Item.BOW, STILL_ANIMS);
        planFigure(Figure.Body.CAPTAIN, Figure.Item.SWORD, STILL_ANIMS);
    }

    private void planFigure(Figure.Body body, Figure.Item item, Figure.Anim[] anims) {
        FigureSheet sheet = figures.computeIfAbsent(body + ":" + item, k -> new FigureSheet(body, item));
        for (Figure.Anim anim : anims) {
            sheet.can[anim.ordinal()] = true;
        }
    }

    private void planThings() {
        for (int th = 0; th < Structures.FEAST_THINGS; th++) {
            final int what = th;
            recipe("feast", th, 1.9, 2.8, r -> Structures.feast(r, what));
        }
        for (int n = 0; n <= Structures.CANDLES; n++) {
            final int many = n;
            recipe("votive", n, 0.7, 0.6, r -> Structures.votive(r, many));
        }
        for (int look = 0; look < Structures.SNOW_LOOKS; look++) {
            for (int st = 0; st < Structures.SNOWMAN; st++) {
                final int kk = look, ss = st;
                recipe("snowman", look * Structures.SNOWMAN + st, 0.95, 1.8, r -> Structures.snowman(r, ss, kk));
            }
        }
        for (int way = 0; way < Structures.WASH_WAYS; way++) {
            for (int c = 0; c <= Structures.WASH_CLOTHS; c++) {
                for (int f = 0; f < (c == 0 ? 1 : Structures.WASH_FRAMES); f++) {
                    final int ww = way, cc = c, ff = f;
                    recipe("washing", (way * (Structures.WASH_CLOTHS + 1) + c) * Structures.WASH_FRAMES + f, 1.8, 2.0, r -> Structures.washing(r, ww, cc, ff));
                }
            }
        }

        for (int k = 0; k < Structures.STAKE_WAYS * Structures.GATE_STAGES; k++) {
            final int way = k % Structures.STAKE_WAYS, shut = k / Structures.STAKE_WAYS;
            recipe("gate", k, 2.6, 4.2, r -> Structures.palisadeGate(r, way, shut));
        }
        for (int d = 0; d < 8; d++) {
            final int dir = d;
            recipe("ladder", d, 2.0, 3.6, r -> Structures.ladder(r, dir));
            for (int f = 0; f < Structures.RAM_ROLL + Structures.RAM_SWING; f++) {
                final int fr = f;
                recipe("ram", d * (Structures.RAM_ROLL + Structures.RAM_SWING) + f, 3.4, 3.2, r -> Structures.ram(r, fr, dir));
            }
        }
        for (int st = 0; st < Structures.TENT_STAGES; st++) {
            final int stage = st;
            recipe("pavilion", st, 3.6, 5.4, r -> Structures.pavilion(r, stage));
            recipe("pavilion" + SNOWED, st, 3.6, 5.4, r -> Structures.pavilion(r, stage));
        }
        recipe("camp", 0, 1.8, 4.0, Structures::armsStack);
        recipe("camp" + SNOWED, 0, 1.8, 4.0, Structures::armsStack);
        recipe("camp", 1, 1.6, 3.0, Structures::pot);
        recipe("camp", 2, 1.7, 1.0, Structures::ashes);
        recipe("stall", 0, 1.9, 2.8, Structures::stall);
        for (int f = 0; f < Structures.WELL_FRAMES; f++) {
            final int fr = f;
            recipe("well", f, 1.6, 2.6, r -> Structures.well(r, fr));
        }
        recipe("mine", 0, 2.4, 2.6, Structures::mine);
        recipe("ruin", 0, 7.4, 4.2, Structures::ruin);
        for (int o = 0; o < 8; o++) {
            final int oo = o;
            recipe("mill", o, 3.0, 3.6, r -> Structures.mill(r, oo));
            for (int t = 0; t < Structures.WHEEL_TURNS; t++) {
                final int turn = t;
                recipe("millwheel", o * Structures.WHEEL_TURNS + t, 3.0, 2.6, r -> Structures.millWheel(r, oo, turn));
            }
        }
        recipe("fort", 0, 7.4, 5.4, Structures::fort);
        for (int k = 0; k < 2; k++) {
            final double tall = k == 0 ? 0.95 : TORCH_STAKE;
            recipe("torch", k, 0.4, 2.6, r -> Structures.torch(r, tall));
        }
        for (int v = 0; v < 4; v++) {
            final int vv = v;
            recipe("boulder", v, 1.6, 1.4, r -> Structures.boulder(r, vv));
        }
        recipe("stones", 0, 5.2, 3.0, Structures::stones);
        for (int st = 0; st < 3; st++) {
            final int stage = st;
            recipe("beacon", st, 1.9, 3.2, r -> Structures.beacon(r, stage));
        }
        recipe("market", 0, 3.4, 3.4, Structures::market);
        recipe("fordpost", 0, 0.6, 2.2, Structures::fordPost);
        recipe("shrine", 0, 1.0, 2.6, Structures::shrine);
        recipe("monument", 0, 1.6, 4.0, Structures::monument);
        for (int f = 0; f < Structures.BANNER_FRAMES; f++) {
            final int ff = f;
            recipe("banner", f, 2.2, 4.0, r -> Structures.banner(r, ff));
        }
        for (int f = 0; f < Structures.FIRE_FRAMES; f++) {
            final int ff = f;
            recipe("fire", f, 0.8, 1.3, r -> Structures.fire(r, ff));
        }
        for (int f = 0; f < Structures.SOUL_FRAMES; f++) {
            final int ff = f;
            recipe("soul", f, 0.8, 1.8, r -> Structures.soul(r, ff));
        }
        for (int v = 0; v < Structures.STAKE_VARIANTS; v++) {
            final int vv = v;
            for (int k = 0; k < Structures.STAKE_WAYS * 2; k++) {
                final int way = k % Structures.STAKE_WAYS;
                final boolean broken = k >= Structures.STAKE_WAYS;
                recipe("stakes", k * Structures.STAKE_VARIANTS + v, 2.4, 3.2, r -> Structures.stakes(r, vv, way, broken));
            }
        }
        for (int kind = 0; kind < 5; kind++) {
            for (int dir = 0; dir < 8; dir++) {
                final int k = kind, d = dir;
                recipe("loot", kind * 8 + dir, 1.3, 0.7, r -> Structures.loot(r, k, d));
            }
        }
        for (int kind = 0; kind < Battlefield.KINDS; kind++) {
            for (int dir = 0; dir < 8; dir++) {
                final int k = kind, d = dir;
                recipe("litter", kind * 8 + dir, 1.2, 0.8, r -> Structures.litter(r, k, d));
            }
        }
        for (int v = 0; v < Structures.REMNANT_VARIANTS; v++) {
            final int vv = v;
            recipe("stump", v, 0.8, 0.9, r -> Structures.stump(r, vv));
            recipe("bones", v, 0.8, 0.6, r -> Structures.bones(r, vv));
        }
        for (int f = 0; f < Animals.FISH_FRAMES * 2; f++) {
            final int fr = f % Animals.FISH_FRAMES;
            final boolean left = f >= Animals.FISH_FRAMES;
            recipe("fish", f, 0.9, 0.8, r -> Animals.fish(r, fr, left));
        }
        recipe("arrow", 0, 0.8, 0.5, Structures::arrow);
        for (int dir = 0; dir < 8; dir++) {
            final int d = dir;
            recipe("arrow:stuck", dir, 0.8, 0.9, r -> Structures.arrowStuck(r, d));
        }
        for (int dir = 0; dir < 8; dir++) {
            final int d = dir;
            recipe("moored", dir, 2.4, 1.0, r -> Structures.moored(r, d));
            recipe("hauled", dir, 1.7, 1.2, r -> Structures.hauled(r, d));
            recipe("boat:back", dir, 1.5, 1.0, r -> Structures.boat(r, d, false));
            recipe("boat:front", dir, 1.5, 1.0, r -> Structures.boat(r, d, true));
            for (int st = 0; st < Structures.TENT_STAGES; st++) {
                final int stage = st;
                recipe("tent", d * Structures.TENT_STAGES + st, 3.0, 3.2, r -> Structures.tent(r, stage, d));
                recipe("tent" + SNOWED, d * Structures.TENT_STAGES + st, 3.0, 3.2, r -> Structures.tent(r, stage, d));
                recipe("shelter" + SNOWED, d * Structures.TENT_STAGES + st, 2.6, 2.8, r -> Structures.shelter(r, stage, d));
                recipe("shelter", d * Structures.TENT_STAGES + st, 2.6, 2.8, r -> Structures.shelter(r, stage, d));
            }
            recipe("barge:back", dir, 2.4, 1.0, r -> Structures.barge(r, d, false));
            recipe("barge:front", dir, 2.4, 1.0, r -> Structures.barge(r, d, true));
        }
        for (Animals.Poultry kind : Animals.Poultry.values()) {
            boolean goose = kind == Animals.Poultry.GOOSE;
            for (int i = 0; i < 8 * Animals.YARD_FRAMES; i++) {
                final int dir = i / Animals.YARD_FRAMES, fr = i % Animals.YARD_FRAMES;
                recipe("poultry", kind.ordinal() * 8 * Animals.YARD_FRAMES + i, goose ? 0.85 : 0.6, goose ? 1.3 : 0.8,
                        r -> Animals.poultry(r, kind, fr, dir));
            }
        }
        for (Animals.Fowl kind : Animals.Fowl.values()) {
            double reach = kind.reach() + 0.12;
            for (int i = 0; i < 8 * Animals.FOWL_FRAMES; i++) {
                final int dir = i / Animals.FOWL_FRAMES, fr = i % Animals.FOWL_FRAMES;
                if (kind == Animals.Fowl.EAGLE && fr >= Animals.EAGLE_FRAMES) {
                    continue;
                }
                recipe("fowl", kind.ordinal() * 8 * Animals.FOWL_FRAMES + i, reach, 1.3 + reach * 0.4, r -> Animals.fowl(r, kind, fr, dir));
            }
        }
        for (int kind = 0; kind < 6; kind++) {
            // Starlings, crows, and the white pigeon, which is only ever seen on the wing.
            final boolean crow = kind >> 1 == 1, dove = kind >> 1 == 2, flying = (kind & 1) == 1;
            if (dove && !flying) {
                continue;
            }
            int frames = flying ? Animals.BIRD_FLY_FRAMES : Animals.BIRD_REST_FRAMES;
            for (int dir = 0; dir < 8; dir++) {
                for (int f = 0; f < frames; f++) {
                    final int d = dir, fr = f;
                    recipe("bird", (kind * 8 + dir) * Animals.BIRD_STRIDE + f, 0.7, 0.9, r -> Animals.bird(r, crow, dove, flying, fr, d));
                }
            }
        }
    }
}
