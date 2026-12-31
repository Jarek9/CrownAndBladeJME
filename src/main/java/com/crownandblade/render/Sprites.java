package com.crownandblade.render;

import com.crownandblade.render.bake.Animals;
import com.crownandblade.render.bake.BlockCodec;
import com.crownandblade.render.bake.Figure;
import com.crownandblade.render.bake.Raster;
import com.crownandblade.render.bake.Structures;
import com.crownandblade.render.bake.Trees;
import com.crownandblade.render.bake.View;
import com.crownandblade.render.bake.Crops;
import com.crownandblade.Main;
import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.material.RenderState.BlendMode;
import com.jme3.material.RenderState.FaceCullMode;
import com.jme3.math.ColorRGBA;
import com.jme3.texture.Image;
import com.jme3.texture.Texture;
import com.jme3.texture.Texture2D;
import com.jme3.texture.image.ColorSpace;
import com.jme3.util.BufferUtils;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.Future;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;

/**
 * Every baked sprite in the game, and the textures they live in.
 *
 * Baking takes a few seconds of CPU, so it starts on a background pool as soon
 * as the game launches and is normally finished long before the player has
 * picked a region. Only the GPU upload happens on the render thread, the first
 * time a battle asks for a material.
 */
public final class Sprites {

    private static final Logger LOG = Logger.getLogger(Sprites.class.getName());

    /** Whether there is memory enough to draw everything as finely as it can be seen. */
    private static final boolean FINE = Runtime.getRuntime().maxMemory() >= 3_600L << 20;
    /**
     * Atlas pixels per world unit, for buildings, trees and things: the
     * closest zoom shows 39 of them on a full-HD screen, 51 on one of 1440
     * lines and 77 on a 4K one. There are few of them beside the people, so
     * their fineness costs little.
     */
    public static final double SCALE = FINE ? 72.0 : 40.0;
    /**
     * People and animals are drawn larger than their model
     * (WorldSprites.FIGURE_SCALE), and at the closest zoom on a full-HD
     * screen a unit of it is 66 pixels. Drawn for less than that they are a
     * blur. A gigabyte of the card goes on it; with too little memory to
     * draw it in, half as fine has to do, and -Dsprites.figures sets it.
     */
    public static final double FIGURE_SCALE = figureScale();

    private static double figureScale() {
        String asked = System.getProperty("sprites.figures");
        if (asked != null) {
            try {
                return Math.max(24, Math.min(96, Double.parseDouble(asked)));
            } catch (NumberFormatException e) {
                LOG.log(Level.WARNING, "Not a number: -Dsprites.figures={0}", asked);
            }
        }
        return FINE ? 64.0 : 36.0;
    }

    /** Width of the dark contour round people and animals, in atlas pixels: finer than it was on the coarse ones. */
    private static final double CONTOUR = Math.max(1.6, FIGURE_SCALE * 0.034);

    private static final int PAGE = 4096;
    private static final int PAD = 3;
    /** Room round a picture drawn finer than it is mostly seen: its coarse mip levels reach further. */
    private static final int PAD_FINE = 6;

    private static Future<Sprites> pending;
    private static Sprites ready;

    /** Set while pictures are being drawn, not while they are read back from the last time. */
    private static volatile boolean drawing;
    /** Work done and in all, by the size of the canvases; see {@link #progress}. */
    private static final java.util.concurrent.atomic.AtomicLong DONE = new java.util.concurrent.atomic.AtomicLong();
    private static volatile long work = 1;
    /** Share of the wait that goes on drawing, as measured; the rest is packing the pages. */
    private static final float DRAWING = 0.68f;
    private static volatile float packing;

    /** True while the set is drawn anew: at the first launch, and after an update. */
    public static boolean drawing() {
        return drawing;
    }

    /** How far the drawing has got, 0..1. */
    public static float progress() {
        return DRAWING * Math.min(1f, DONE.get() / (float) work) + (1f - DRAWING) * packing;
    }

    /** The same in whole percents, never saying 100 before it is over. */
    public static int percent() {
        return Math.min(99, (int) (progress() * 100f));
    }

    /**
     * All the cores, but each giving way to anything else: the title screen
     * must stay smooth, and nothing else needs them while it is up.
     */
    private static ForkJoinPool pool() {
        // Each has a canvas of its own, of some eighty megabytes.
        int most = (int) Math.max(2, Runtime.getRuntime().maxMemory() / 4 / (80L << 20));
        return new ForkJoinPool(Math.min(most, Runtime.getRuntime().availableProcessors()), p -> {
            java.util.concurrent.ForkJoinWorkerThread t =
                    ForkJoinPool.defaultForkJoinWorkerThreadFactory.newThread(p);
            t.setName("sprites-" + t.getPoolIndex());
            t.setPriority(Thread.MIN_PRIORITY);
            return t;
        }, null, false);
    }

    /** Starts baking in the background; cheap to call more than once. */
    public static synchronized void prepareAsync() {
        if (pending != null || ready != null) {
            return;
        }
        ForkJoinPool pool = pool();
        pending = pool.submit(() -> {
            long t0 = System.nanoTime();
            File cache = new File(Main.dataDir(), "sprites.cache");
            long key = bakeKey();
            Sprites s = load(cache, key);
            if (s != null) {
                LOG.log(Level.INFO, "Loaded {0} sprite frames from cache in {1} ms",
                        new Object[]{s.frameCount, (System.nanoTime() - t0) / 1_000_000});
                return s;
            }
            drawing = true;
            try {
                s = new Sprites(pool);
            } finally {
                drawing = false;
            }
            LOG.log(Level.INFO, "Baked {0} sprite frames on {1} pages in {2} ms",
                    new Object[]{s.frameCount, s.pages.size(), (System.nanoTime() - t0) / 1_000_000});
            // Written on the side: the game can go on with what it has. The
            // lists are copied, since the pages leave them for the card.
            Sprites made = s;
            List<byte[]> colour = new ArrayList<>(s.pages), aux = new ArrayList<>(s.auxPages),
                    shade = new ArrayList<>(s.shadowPages);
            Thread save = new Thread(() -> made.save(cache, key, colour, aux, shade), "sprites-save");
            // Not cut short when the game is closed: the next start needs it.
            save.setDaemon(false);
            save.setPriority(Thread.NORM_PRIORITY);
            save.start();
            return s;
        });
    }

    /** The baked set, waiting for the bake if it is still running. */
    public static Sprites get() {
        synchronized (Sprites.class) {
            if (ready != null) {
                return ready;
            }
            prepareAsync();
        }
        try {
            Sprites s = pending.get();
            synchronized (Sprites.class) {
                ready = s;
            }
            return s;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Sprite bake interrupted", e);
        } catch (ExecutionException e) {
            throw new IllegalStateException("Sprite bake failed", e.getCause());
        }
    }

    public static boolean isReady() {
        synchronized (Sprites.class) {
            return ready != null || (pending != null && pending.isDone());
        }
    }

    // --------------------------------------------------------------- sheets

    /** Animations of one body with one item, by animation, direction, frame. */
    public static final class FigureSheet {

        private final Frame[][][] frames = new Frame[Figure.Anim.values().length][View.FINE][];

        /**
         * @param direction as {@link View#facing} takes it; a half way there is no picture of counts as the one before it
         * @param time any non-negative counter in frames; wraps per animation,
         *             except death, which holds on its last frame
         */
        public Frame frame(Figure.Anim anim, int direction, float time) {
            Figure.Anim a = resolve(anim);
            Frame[] set = frames[a.ordinal()][direction & a.turns() - 1];
            if (set == null) {
                a = Figure.Anim.IDLE;
                set = frames[a.ordinal()][direction & 7];
            }
            // The clock counts in cycle ticks; the sheet may have more frames.
            int step = (int) Math.floor(time * set.length / a.cycle);
            int i = a.falls() ? Math.min(Math.max(0, step), set.length - 1)
                    : Math.floorMod(step, set.length);
            return set[i];
        }

        public boolean has(Figure.Anim anim) {
            return frames[anim.ordinal()][0] != null;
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
    private final Map<String, Frame[]> sheets = new HashMap<>();
    /**
     * The pages as the card reads them (BlockCodec), bottom row first, every
     * mip level after the last: colour with coverage, and where the faction
     * colour or the snow goes.
     */
    private final List<byte[]> pages = new ArrayList<>();
    private final List<byte[]> auxPages = new ArrayList<>();
    private final List<Integer> pageHeights = new ArrayList<>();
    /** The shadows, one mask at half the size. */
    private final List<byte[]> shadowPages = new ArrayList<>();
    private final List<Integer> shadowHeights = new ArrayList<>();
    private int frameCount;

    private Material[] bodyMaterials;
    private Material[] shadowMaterials;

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

    public Frame house(Structures.Kind kind, int variant, int orientation, boolean ruined) {
        Frame[][][] cache = houseSheets;
        if (cache == null) {
            cache = new Frame[Structures.Kind.values().length][2][];
            String[] states = {"false", "true"};
            for (Structures.Kind k : Structures.Kind.values()) {
                for (int st = 0; st < 2; st++) {
                    cache[k.ordinal()][st] = sheets.get("house:" + k + ":" + states[st]);
                }
            }
            houseSheets = cache;
        }
        return cache[kind.ordinal()][ruined ? 1 : 0][(variant & 3) * 8 + (orientation & 7)];
    }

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

    public Frame stubble(int variant) {
        return sheets.get("stubble")[variant & 1];
    }

    public Frame stook(int variant) {
        return sheets.get("stook")[variant & 1];
    }

    public Frame crop(Crops.Kind kind, float growth, int variant) {
        int stage = Math.max(0, Math.min(Crops.STAGES - 1, (int) (growth * Crops.STAGES)));
        return sheets.get("crop:" + kind)[stage * Crops.VARIANTS + (variant & 1)];
    }

    public Frame tree(Trees.Species species, int season, int variant) {
        // Looked up thousands of times a frame: an array by ordinal, not a
        // string built and hashed for every tree.
        Frame[][] cache = treeSheets;
        if (cache == null) {
            cache = new Frame[Trees.Species.values().length][];
            for (Trees.Species sp : Trees.Species.values()) {
                cache[sp.ordinal()] = sheets.get("tree:" + sp);
            }
            treeSheets = cache;
        }
        int state = season < 0 || season >= Trees.STATES ? 0 : season;
        return cache[species.ordinal()][state * Trees.VARIANTS + (variant & 3)];
    }

    private Frame[][] treeSheets;
    private Frame[][][] houseSheets;

    public Frame smoke() {
        return sheets.get("smoke")[0];
    }

    public Frame sheep(Animals.Anim anim, int direction, float time) {
        return sheets.get("sheep")[beast(anim.ordinal(), anim, direction, time)];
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

    public Frame pig(Animals.Anim anim, int direction, float time) {
        return sheets.get("pig")[beast(anim.ordinal(), anim, direction, time)];
    }

    /** A gull, a duck or an eagle; the frames are described in {@link Animals#fowl}. */
    public Frame fowl(Animals.Fowl kind, int direction, int frame) {
        return sheets.get("fowl")[(kind.ordinal() * 8 + (direction & 7)) * Animals.FOWL_FRAMES + frame];
    }

    /** A stag roaring, {@code t} 0..1 through it. */
    public Frame roar(int direction, float t) {
        return sheets.get("roar")[(direction & 7) * Animals.ROAR_FRAMES
                + Math.max(0, Math.min(Animals.ROAR_FRAMES - 1, (int) (t * Animals.ROAR_FRAMES)))];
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

    public Frame mule(Animals.Anim anim, int direction, float time) {
        return sheets.get("mule")[beast(anim.ordinal(), anim, direction, time)];
    }

    /** A mule in harness. */
    public Frame draught(Animals.Anim anim, int direction, float time) {
        return sheets.get("draught")[beast(anim.ordinal(), anim, direction, time)];
    }

    /** A trader's cart; {@code spokes} counts how many have come round. */
    public Frame cart(int load, int direction, float spokes) {
        int turn = Math.floorMod((int) Math.floor(spokes * Structures.CART_TURNS), Structures.CART_TURNS);
        return sheets.get("cart")[(load * View.FINE + (direction & View.FINE - 1)) * Structures.CART_TURNS + turn];
    }

    public Frame dog(Animals.Anim anim, int direction, float time) {
        return sheets.get("dog")[beast(anim.ordinal(), anim, direction, time)];
    }

    /** A lord's horse without him. */
    public Frame horse(Animals.Anim anim, int direction, float time, int coat) {
        return sheets.get("horse")[coat * Animals.Anim.values().length * View.FINE * Animals.Anim.MAX_FRAMES
                + beast(anim.ordinal(), anim, direction, time)];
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

    /** A lord on his horse; {@code time} counts in ticks of the ride's cycle. */
    public Frame rider(Animals.Ride ride, int direction, float time, int coat) {
        int f = Math.floorMod((int) Math.floor(time * ride.frames / ride.cycle), ride.frames);
        return sheets.get("rider")[riderIndex(ride, direction, f, coat)];
    }

    private static int riderIndex(Animals.Ride ride, int direction, int frame, int coat) {
        return ((coat * Animals.Ride.values().length + ride.ordinal()) * View.FINE + (direction & ride.turns() - 1)) * Animals.Ride.MAX_FRAMES + frame;
    }

    public Frame wolf(Animals.Anim anim, int direction, float time) {
        return sheets.get("wolf")[beast(anim.ordinal(), anim, direction, time)];
    }

    public Frame deer(Animals.Anim anim, int direction, float time, boolean stag) {
        int a = (stag ? Animals.Anim.values().length : 0) + anim.ordinal();
        return sheets.get("deer")[beast(a, anim, direction, time)];
    }

    /** Index into an animal's sheet; {@code time} counts in the ticks of the animation's cycle. */
    private static int beast(int row, Animals.Anim anim, int direction, float time) {
        int step = (int) Math.floor(time * anim.frames / anim.cycle);
        int f = anim == Animals.Anim.DEATH ? Math.max(0, Math.min(step, anim.frames - 1))
                : Math.floorMod(step, anim.frames);
        return (row * View.FINE + (direction & anim.turns() - 1)) * Animals.Anim.MAX_FRAMES + f;
    }

    // ----------------------------------------------------------------- bake

    private interface Draw {
        void into(Raster r);
    }

    private static final java.util.Set<String> WEATHERED = new java.util.HashSet<>(java.util.Arrays.asList(
            "styled", "hall", "shell", "raised", "fruit", "stall", "well", "mine", "ruin", "mill", "fort", "boulder", "stones",
            "beacon", "market", "fordpost", "shrine", "monument", "stakes", "gate", "stump", "bones", "stubble", "stook", "cart",
            "moored", "hauled", "fitting", "votive"));

    /**
     * The instance colour of whatever gathers snow: a red below zero, which
     * no faction has, tells the shader that the mask is not a faction's.
     */
    public static final ColorRGBA SCENERY = new ColorRGBA(-1f, 1f, 1f, 1f);

    /** Ends the name of a sheet of things drawn under snow. */
    private static final String SNOWED = ":snow";

    private static final class Job {
        final String key;
        final int index;
        final double halfX, maxY, scale;
        final Draw draw;
        /** What this is laid over: only what differs from it is kept. Null for a picture of its own. */
        Draw over;
        String overKey;
        int w, h;
        /** The picture, colour and mask, squeezed: all of them at once as they are would be gigabytes. */
        byte[] picture;
        byte[] shadow;
        /** What the two boil down to, to find equal ones by. */
        int print, shadowPrint;
        /** Whether the picture is on its page, and only kept to compare others with. */
        boolean laid;
        double originX, originY;
        /** The shadow at half the size: its measure, and the anchor from its corner in pixels of the full one. */
        int sw, sh;
        double shadowX, shadowY;
        int shadowPage = -1, atX, atY;
        int hitX0, hitX1, hitY0, hitY1;
        Frame frame;

        /** People and beasts take the contour and the harder light. */
        boolean living() {
            return key.startsWith("fig:") || key.equals("sheep") || key.equals("wolf") || key.equals("dog") || key.equals("litter") || key.equals("horse") || key.equals("rider")
                    || key.equals("mule") || key.equals("draught") || key.equals("cart") || key.equals("deer") || key.equals("roar")
                    || key.equals("pig") || key.equals("poultry");
        }

        /**
         * What stands outside all winter and gathers snow. These wear no
         * one's colours, and must be drawn with {@link #SCENERY}, or as plants.
         */
        boolean weathered() {
            return WEATHERED.contains(key) || key.startsWith("house:") || key.startsWith("tree:");
        }

        Job(String key, int index, double halfX, double maxY, double scale, Draw draw) {
            this.key = key;
            this.index = index;
            this.halfX = halfX;
            this.maxY = maxY;
            this.scale = scale;
            this.draw = draw;
        }

        /** Lets the picture go, once it is on a page. */
        void empty() {
            picture = null;
        }

        /** Lays the picture down on a page. */
        void unfold(int[] colour, byte[] aux, int ox, int oy) {
            int n = w * h * 5;
            byte[] room = new byte[n];
            Inflater inflater = new Inflater();
            inflater.setInput(picture);
            try {
                for (int at = 0; at < n; ) {
                    int got = inflater.inflate(room, at, n - at);
                    if (got == 0) {
                        throw new IllegalStateException("Sprite cut short: " + key);
                    }
                    at += got;
                }
            } catch (java.util.zip.DataFormatException e) {
                throw new IllegalStateException(e);
            } finally {
                inflater.end();
            }
            int px = w * h;
            for (int y = 0; y < h; y++) {
                int to = (oy + y) * PAGE + ox;
                for (int x = 0, i = y * w; x < w; x++, i++) {
                    colour[to + x] = (room[i] & 255) << 24 | (room[px + i] & 255) << 16 | (room[px * 2 + i] & 255) << 8 | room[px * 3 + i] & 255;
                }
                System.arraycopy(room, px * 4 + y * w, aux, to, w);
            }
        }

        /** Its four colours one after another, which squeeze better so, and the mask. */
        private static byte[] fold(int[] full, byte[] t, int width, int x0, int y0, int w, int h) {
            byte[] plain = new byte[w * h * 5];
            int px = w * h;
            for (int y = 0; y < h; y++) {
                int from = (y + y0) * width + x0;
                for (int x = 0, i = y * w; x < w; x++, i++) {
                    int p = full[from + x];
                    plain[i] = (byte) (p >>> 24);
                    if (p >>> 24 == 0) {
                        continue;
                    }
                    plain[px + i] = (byte) (p >> 16);
                    plain[px * 2 + i] = (byte) (p >> 8);
                    plain[px * 3 + i] = (byte) p;
                }
                System.arraycopy(t, from, plain, px * 4 + y * w, w);
            }
            Deflater d = new Deflater(Deflater.BEST_SPEED);
            try {
                d.setInput(plain);
                d.finish();
                byte[] out = new byte[plain.length + 64 + plain.length / 1000];
                int n = 0;
                while (!d.finished()) {
                    if (n == out.length) {
                        out = java.util.Arrays.copyOf(out, n * 2);
                    }
                    n += d.deflate(out, n, out.length - n);
                }
                return java.util.Arrays.copyOf(out, n);
            } finally {
                d.end();
            }
        }

        /** Roughly how long it takes to draw, in no particular unit. */
        long cost() {
            long area = (long) (halfX * (halfX + maxY) * scale * scale);
            // Walls and trees are many more pieces, and grained, than a man is.
            return 2000 + (scale == SCALE ? area * 8 : area);
        }

        /** How large a canvas it wants, in bytes; see Raster.fitting. */
        double room() {
            double broad = 2 * halfX * 1.42 + maxY * 0.55, high = 2 * halfX * 0.90 + maxY * 0.80;
            return broad * high * scale * scale * Raster.BYTES;
        }

        /** The last few pictures laid over, so that each is drawn once or twice and not for every stage. */
        private static final Map<String, int[][]> UNDER = new java.util.LinkedHashMap<String, int[][]>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, int[][]> eldest) {
                return size() > 6;
            }
        };

        private int[][] under(int width, int height) {
            synchronized (UNDER) {
                int[][] had = UNDER.get(overKey);
                if (had != null && had[0].length == width * height) {
                    return had;
                }
            }
            Raster r = Raster.fitting(halfX, 0, maxY, halfX, scale);
            r.weathered = weathered();
            r.inkReach = FINE ? 5 : 4;
            over.into(r);
            int[] full = new int[width * height];
            byte[] t = new byte[full.length];
            r.resolve(full, t, new byte[full.length]);
            int[] mask = new int[t.length];
            for (int i = 0; i < t.length; i++) {
                mask[i] = t[i];
            }
            int[][] made = {full, mask};
            synchronized (UNDER) {
                UNDER.put(overKey, made);
            }
            return made;
        }

        void bake() {
            Raster r = Raster.fitting(halfX, 0, maxY, halfX, scale);
            if (living()) {
                r.outline = CONTOUR;
                r.punch = true;
            }
            r.weathered = weathered();
            r.snowed = key.endsWith(SNOWED);
            if (scale == SCALE) {
                r.inkReach = FINE ? 5 : 4;
            }
            draw.into(r);
            int[] full = new int[r.width * r.height];
            byte[] t = new byte[full.length];
            byte[] s = new byte[full.length];
            r.resolve(full, t, s);
            if (over != null) {
                int[][] plain = under(r.width, r.height);
                for (int i = 0; i < full.length; i++) {
                    if (full[i] == plain[0][i] && t[i] == (byte) plain[1][i]) {
                        full[i] = 0;
                        t[i] = 0;
                    }
                }
                java.util.Arrays.fill(s, (byte) 0);
            }
            // Tight crop: the canvas is generous, the content is not.
            // Body and shadow part here: a shadow is as broad again as the
            // man, and together they were mostly empty corners.
            int x0 = r.width, y0 = r.height, x1 = -1, y1 = -1;
            int bx0 = r.width, by0 = r.height, bx1 = -1, by1 = -1;
            int sx0 = r.width, sy0 = r.height, sx1 = -1, sy1 = -1;
            for (int y = 0; y < r.height; y++) {
                for (int x = 0; x < r.width; x++) {
                    int i = y * r.width + x;
                    if ((full[i] >>> 24) > 0) {
                        x0 = Math.min(x0, x);
                        y0 = Math.min(y0, y);
                        x1 = Math.max(x1, x);
                        y1 = Math.max(y1, y);
                    }
                    if (s[i] != 0) {
                        sx0 = Math.min(sx0, x);
                        sy0 = Math.min(sy0, y);
                        sx1 = Math.max(sx1, x);
                        sy1 = Math.max(sy1, y);
                    }
                    if ((full[i] >>> 24) >= 128) {
                        bx0 = Math.min(bx0, x);
                        by0 = Math.min(by0, y);
                        bx1 = Math.max(bx1, x);
                        by1 = Math.max(by1, y);
                    }
                }
            }
            if (x1 < 0) {
                x0 = y0 = 0;
                x1 = y1 = 0;
            }
            if (bx1 < 0) {
                bx0 = x0;
                by0 = y0;
                bx1 = x1;
                by1 = y1;
            }
            w = x1 - x0 + 1;
            h = y1 - y0 + 1;
            picture = fold(full, t, r.width, x0, y0, w, h);
            print = java.util.Arrays.hashCode(picture);
            if (sx1 >= 0) {
                // Of one colour and seen lying on the ground: at half the size only its edge is a little softer.
                sw = (sx1 - sx0) / 2 + 1;
                sh = (sy1 - sy0) / 2 + 1;
                shadow = new byte[sw * sh];
                for (int y = 0; y < sh; y++) {
                    for (int x = 0; x < sw; x++) {
                        int sum = 0;
                        for (int k = 0; k < 4; k++) {
                            int px = sx0 + x * 2 + (k & 1), py = sy0 + y * 2 + (k >> 1);
                            sum += px < r.width && py < r.height ? s[py * r.width + px] & 255 : 0;
                        }
                        shadow[y * sw + x] = (byte) (sum + 2 >> 2);
                    }
                }
                shadowPrint = java.util.Arrays.hashCode(shadow);
                shadowX = r.originX - sx0;
                shadowY = r.originY - sy0;
            }
            originX = r.originX - x0;
            originY = r.originY - y0;
            hitX0 = bx0 - x0;
            hitX1 = bx1 - x0 + 1;
            hitY0 = by0 - y0;
            hitY1 = by1 - y0 + 1;
        }
    }

    private Sprites() {
    }

    private Sprites(ForkJoinPool pool) throws InterruptedException, ExecutionException {
        List<Job> jobs = new ArrayList<>();
        planFigures(jobs);
        planStructures(jobs);
        long all = 0;
        for (Job j : jobs) {
            all += j.cost();
        }
        DONE.set(0);
        work = all;
        // One after another off a common list, each to whoever is free, the
        // largest first: shared out beforehand, the houses all fell to one
        // core and the others stood by. It also has the great canvases done
        // with before the pictures fill the memory.
        List<Job> order = new ArrayList<>(jobs);
        order.sort(Comparator.comparingDouble((Job j) -> -j.room()));
        java.util.concurrent.atomic.AtomicInteger next = new java.util.concurrent.atomic.AtomicInteger(),
                hands = new java.util.concurrent.atomic.AtomicInteger();
        double spare = Runtime.getRuntime().maxMemory() / 3.0;
        pool.submit(() -> java.util.stream.IntStream.range(0, pool.getParallelism()).parallel().forEach(k -> {
            int hand = hands.getAndIncrement();
            while (true) {
                // The canvas of a house takes a quarter of a gigabyte: only as many
                // work on such at a time as there is memory for, the others wait
                // until it comes to smaller things.
                int ahead = next.get();
                if (ahead < order.size() && hand > 0 && (hand + 1) * order.get(ahead).room() > spare) {
                    java.util.concurrent.locks.LockSupport.parkNanos(10_000_000L);
                    continue;
                }
                int i = next.getAndIncrement();
                if (i >= order.size()) {
                    break;
                }
                Job j = order.get(i);
                j.bake();
                DONE.addAndGet(j.cost());
            }
        })).get();
        pack(jobs);
        publish(jobs);
        frameCount = jobs.size();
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

    private void planFigures(List<Job> jobs) {
        for (Figure.Body body : new Figure.Body[]{Figure.Body.MAN, Figure.Body.WOMAN}) {
            for (Figure.Item item : new Figure.Item[]{Figure.Item.SCYTHE, Figure.Item.FLAIL, Figure.Item.HAMMER}) {
                planFigure(jobs, body, item, WORK_ONLY);
                planFigure(jobs, body, item, item == Figure.Item.SCYTHE ? MOWERS : ROUND_WORK);
            }
            planFigure(jobs, body, Figure.Item.CROOK, SHEPHERD_ANIMS);
            planFigure(jobs, body, Figure.Item.ROD, BOAT_ANIMS);
            for (Figure.Item item : new Figure.Item[]{Figure.Item.HOE, Figure.Item.AXE, Figure.Item.KNIFE, Figure.Item.ROD}) {
                planFigure(jobs, body, item, ROUND_WORK);
            }
            for (Figure.Item item : new Figure.Item[]{Figure.Item.HOE, Figure.Item.AXE, Figure.Item.ROD, Figure.Item.KNIFE, Figure.Item.BOW}) {
                planFigure(jobs, body, item, LIFT_ONLY);
            }
        }
        for (Figure.Body body : new Figure.Body[]{Figure.Body.NEIGHBOUR, Figure.Body.MAID}) {
            // The commonest work only; for the rest, and under arms, they look as the others do.
            planFigure(jobs, body, Figure.Item.NONE, new Figure.Anim[]{Figure.Anim.IDLE, Figure.Anim.WALK, Figure.Anim.DEATH, Figure.Anim.SIT});
            for (Figure.Item item : new Figure.Item[]{Figure.Item.HOE, Figure.Item.AXE, Figure.Item.KNIFE}) {
                planFigure(jobs, body, item, TOOL_ANIMS);
                planFigure(jobs, body, item, ROUND_WORK);
                planFigure(jobs, body, item, LIFT_ONLY);
            }
            for (Figure.Item item : new Figure.Item[]{Figure.Item.SCYTHE, Figure.Item.FLAIL}) {
                planFigure(jobs, body, item, WORK_ONLY);
                planFigure(jobs, body, item, item == Figure.Item.SCYTHE ? MOWERS : ROUND_WORK);
            }
        }
        Figure.Item[] tools = {Figure.Item.HOE, Figure.Item.AXE, Figure.Item.BOW, Figure.Item.ROD};
        for (Figure.Body body : new Figure.Body[]{Figure.Body.MAN, Figure.Body.WOMAN}) {
            for (Figure.Item item : tools) {
                planFigure(jobs, body, item, item == Figure.Item.ROD ? FISHER_ANIMS : TOOL_ANIMS);
            }
        }
        for (Figure.Item item : new Figure.Item[]{Figure.Item.NONE, Figure.Item.BOW, Figure.Item.SPEAR, Figure.Item.SWORD}) {
            for (Figure.Body body : new Figure.Body[]{Figure.Body.SOLDIER, Figure.Body.CLOAKED}) {
                planFigure(jobs, body, item, item == Figure.Item.BOW ? STRUCK_ANIMS : CLOSE_ANIMS);
            }
            if (item != Figure.Item.BOW) {
                planFigure(jobs, Figure.Body.MAN, item, CLOSE_ANIMS);
            }
        }
        planFigure(jobs, Figure.Body.CAPTAIN, Figure.Item.SWORD, CLOSE_ANIMS);
        planFigure(jobs, Figure.Body.CAPTAIN, Figure.Item.SWORD, TUMBLE_ANIMS);
        // Men under arms; a spear or sword also hunts, so those two carry
        // the work and carry poses as well.
        for (Figure.Item item : new Figure.Item[]{Figure.Item.SPEAR, Figure.Item.SWORD}) {
            planFigure(jobs, Figure.Body.MAN, item, HUNT_FIGHT_ANIMS);
        }
        planFigure(jobs, Figure.Body.MAN, Figure.Item.NONE, FIGHT_ANIMS);
        planFigure(jobs, Figure.Body.MAN, Figure.Item.KNIFE, TOOL_ANIMS);
        // No woman is called to arms: a huntress has her bow, or a knife.
        planFigure(jobs, Figure.Body.WOMAN, Figure.Item.KNIFE, TOOL_ANIMS);
        planFigure(jobs, Figure.Body.WOMAN, Figure.Item.NONE,
                new Figure.Anim[]{Figure.Anim.IDLE, Figure.Anim.WALK, Figure.Anim.DEATH, Figure.Anim.SIT});
        for (Figure.Item item : new Figure.Item[]{Figure.Item.NONE, Figure.Item.BOW,
            Figure.Item.SPEAR, Figure.Item.SWORD}) {
            planFigure(jobs, Figure.Body.SOLDIER, item, item == Figure.Item.BOW ? BOW_ANIMS : FIGHT_ANIMS);
            planFigure(jobs, Figure.Body.CLOAKED, item, item == Figure.Item.BOW ? BOW_ANIMS : FIGHT_ANIMS);
        }
        planFigure(jobs, Figure.Body.CAPTAIN, Figure.Item.SWORD, FIGHT_ANIMS);
        for (Figure.Body body : new Figure.Body[]{Figure.Body.SOLDIER, Figure.Body.CLOAKED}) {
            planFigure(jobs, body, Figure.Item.NONE, ROW_ONLY);
        }
        planFigure(jobs, Figure.Body.CAPTAIN, Figure.Item.SWORD, ROW_ONLY);
        for (Figure.Body body : new Figure.Body[]{Figure.Body.SOLDIER, Figure.Body.CLOAKED}) {
            planFigure(jobs, body, Figure.Item.NONE, REST_ANIMS);
            planFigure(jobs, body, Figure.Item.NONE, CLIMB_ONLY);
            for (Figure.Item item : new Figure.Item[]{Figure.Item.NONE, Figure.Item.BOW, Figure.Item.SPEAR, Figure.Item.SWORD}) {
                planFigure(jobs, body, item, RISE_ONLY);
            }
        }
        planFigure(jobs, Figure.Body.CAPTAIN, Figure.Item.SWORD, RISE_ONLY);
        planFigure(jobs, Figure.Body.MAN, Figure.Item.NONE, CLIMB_ONLY);
        planFigure(jobs, Figure.Body.MAN, Figure.Item.NONE, BENCH_ANIMS);
        planFigure(jobs, Figure.Body.WOMAN, Figure.Item.NONE, OFFER_ONLY);
        planFigure(jobs, Figure.Body.BOY, Figure.Item.NONE, CHILD_ANIMS);
        planFigure(jobs, Figure.Body.GIRL, Figure.Item.NONE, CHILD_ANIMS);
        planFigure(jobs, Figure.Body.WOMAN, Figure.Item.PAILS, WATER_ANIMS);
        for (Figure.Body body : new Figure.Body[]{Figure.Body.MAN, Figure.Body.WOMAN, Figure.Body.NEIGHBOUR, Figure.Body.MAID}) {
            planFigure(jobs, body, Figure.Item.NONE, FEAST_ANIMS);
            planFigure(jobs, body, Figure.Item.NONE, KNEEL_ONLY);
        }
        planFigure(jobs, Figure.Body.MAN, Figure.Item.CROOK, KNEEL_ONLY);
        planFigure(jobs, Figure.Body.WOMAN, Figure.Item.CROOK, KNEEL_ONLY);
        planFigure(jobs, Figure.Body.MAN, Figure.Item.NONE, PLAYERS);
        planFigure(jobs, Figure.Body.NEIGHBOUR, Figure.Item.NONE, PLAYERS);
        // Standing about, for all who are seen to stand about.
        for (Figure.Body body : new Figure.Body[]{Figure.Body.MAN, Figure.Body.WOMAN, Figure.Body.NEIGHBOUR, Figure.Body.MAID}) {
            for (Figure.Item item : new Figure.Item[]{Figure.Item.NONE, Figure.Item.HOE, Figure.Item.AXE, Figure.Item.KNIFE}) {
                planFigure(jobs, body, item, STILL_ANIMS);
            }
        }
        for (Figure.Body body : new Figure.Body[]{Figure.Body.SOLDIER, Figure.Body.CLOAKED}) {
            for (Figure.Item item : new Figure.Item[]{Figure.Item.NONE, Figure.Item.BOW, Figure.Item.SPEAR, Figure.Item.SWORD}) {
                planFigure(jobs, body, item, STILL_ANIMS);
            }
        }
        for (Figure.Item item : new Figure.Item[]{Figure.Item.BOW, Figure.Item.SPEAR, Figure.Item.SWORD}) {
            planFigure(jobs, Figure.Body.MAN, item, STILL_ANIMS);
        }
        planFigure(jobs, Figure.Body.WOMAN, Figure.Item.BOW, STILL_ANIMS);
        planFigure(jobs, Figure.Body.CAPTAIN, Figure.Item.SWORD, STILL_ANIMS);
    }

    private void planFigure(List<Job> jobs, Figure.Body body, Figure.Item item, Figure.Anim[] anims) {
        String key = body + ":" + item;
        double reach = (anims == ROW_ONLY || anims == TUMBLE_ANIMS || anims == BENCH_ANIMS || anims == REST_ANIMS || item == Figure.Item.ROD || item == Figure.Item.SPEAR || item == Figure.Item.CROOK) ? 2.4 : 1.6;
        for (Figure.Anim anim : anims) {
            for (int dir = 0; dir < anim.turns(); dir++) {
                for (int f = 0; f < anim.frames; f++) {
                    final int d = dir, fr = f;
                    int index = (anim.ordinal() * View.FINE + dir) * Figure.Anim.MAX_FRAMES + f;
                    // The variant goes with the sheet, not the direction: it
                    // used to be the facing, so a man's hair changed colour
                    // as he turned.
                    final int variant = item.ordinal() + body.ordinal() * 3;
                    jobs.add(new Job("fig:" + key, index, reach * body.scale, 2.8 * body.scale, FIGURE_SCALE,
                            r -> Figure.draw(r, body, item, anim, fr, d, variant)));
                }
            }
        }
    }

    /** A cottage or longhouse in one of the ways of building, standing or burnt out; barns look alike everywhere. */
    public Frame house(Structures.Kind kind, int style, int variant, int orientation, boolean ruined) {
        if (style <= 0 || kind == Structures.Kind.BARN) {
            return house(kind, variant, orientation, ruined);
        }
        return sheets.get("styled")[styledIndex(kind.ordinal(), style, variant, orientation) + (ruined ? STYLED : 0)];
    }

    /** Pictures of standing houses in the other styles; as many of their ruins come after them. */
    private static final int STYLED = (Structures.STYLES - 1) * 2 * Structures.STYLE_VARIANTS * 8;

    private static int styledIndex(int kind, int style, int variant, int orientation) {
        int v = variant & (Structures.STYLE_VARIANTS - 1);
        return (((style - 1) * 2 + kind) * Structures.STYLE_VARIANTS + v) * 8 + (orientation & 7);
    }

    /** Pictures of a house without its roof, before those in other styles, and before the trade houses. */
    private static final int OPEN_STYLED = Structures.Kind.values().length * 32, OPEN_HALLS = OPEN_STYLED + STYLED;

    /**
     * A house with no roof on it: burnt to the rafters, or going up.
     *
     * @param kind null for a trade house, its trade the variant
     */
    public Frame open(Structures.Kind kind, int style, int variant, int orientation, boolean raised) {
        int i = openIndex(kind, style, variant, orientation);
        return sheets.get(raised ? "raised" : "shell")[i];
    }

    /** A door on its way open, or shutters on their way to, to lay over the house; null when nothing of it is seen from here. */
    public Frame fitting(Structures.Kind kind, int style, int variant, int orientation, int stage) {
        if (!Structures.fittingSeen(orientation, stage)) {
            return null;
        }
        Frame[] sheet = sheets.get("fitting");
        int i = openIndex(kind, style, variant, orientation) * Structures.FITTINGS + stage;
        return sheet == null || i >= sheet.length ? null : sheet[i];
    }

    private static int openIndex(Structures.Kind kind, int style, int variant, int orientation) {
        return kind == null ? OPEN_HALLS + variant * 8 + (orientation & 7)
                : style > 0 && kind != Structures.Kind.BARN ? OPEN_STYLED + styledIndex(kind.ordinal(), style, variant, orientation)
                : kind.ordinal() * 32 + (variant & 3) * 8 + (orientation & 7);
    }

    private void planFittings(List<Job> jobs, Structures.Kind kind, int style, int variants) {
        for (int v = 0; v < variants; v++) {
            for (int o = 0; o < 8; o++) {
                for (int f = 0; f < Structures.FITTINGS; f++) {
                    if (!Structures.fittingSeen(o, f)) {
                        continue;
                    }
                    final int vv = v, oo = o, ff = f, at = openIndex(kind, style, v, o);
                    Job j = new Job("fitting", at * Structures.FITTINGS + f, kind == null ? 4.3 : style > 0 ? 3.8 : 3.5, 5.0, SCALE,
                            r -> Structures.fitted(r, kind, style, vv, oo, ff));
                    final int plain = f == Structures.ICE ? -4 : f < Structures.AJAR ? -1 : -2;
                    j.over = r -> Structures.fitted(r, kind, style, vv, oo, plain);
                    j.overKey = "fitting" + at + plain;
                    jobs.add(j);
                }
            }
        }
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

    private void planOpen(List<Job> jobs) {
        for (Structures.Kind kind : new Structures.Kind[]{Structures.Kind.COTTAGE, Structures.Kind.LONGHOUSE}) {
            planFittings(jobs, kind, 0, 4);
            for (int st = 1; st < Structures.STYLES; st++) {
                planFittings(jobs, kind, st, Structures.STYLE_VARIANTS);
            }
        }
        planFittings(jobs, null, 0, Structures.TRADES);
        for (int th = 0; th < Structures.FEAST_THINGS; th++) {
            final int what = th;
            jobs.add(new Job("feast", th, 1.9, 2.8, SCALE, r -> Structures.feast(r, what)));
        }
        for (int n = 0; n <= Structures.CANDLES; n++) {
            final int many = n;
            jobs.add(new Job("votive", n, 0.7, 0.6, SCALE, r -> Structures.votive(r, many)));
        }
        for (int look = 0; look < Structures.SNOW_LOOKS; look++) {
            for (int st = 0; st < Structures.SNOWMAN; st++) {
                final int kk = look, ss = st;
                jobs.add(new Job("snowman", look * Structures.SNOWMAN + st, 0.95, 1.8, SCALE, r -> Structures.snowman(r, ss, kk)));
            }
        }
        for (int way = 0; way < Structures.WASH_WAYS; way++) {
            for (int c = 0; c <= Structures.WASH_CLOTHS; c++) {
                for (int f = 0; f < (c == 0 ? 1 : Structures.WASH_FRAMES); f++) {
                    final int ww = way, cc = c, ff = f;
                    jobs.add(new Job("washing", (way * (Structures.WASH_CLOTHS + 1) + c) * Structures.WASH_FRAMES + f, 1.8, 2.0, SCALE,
                            r -> Structures.washing(r, ww, cc, ff)));
                }
            }
        }

        for (int w = 0; w < 2; w++) {
            final boolean raised = w == 1;
            String key = raised ? "raised" : "shell";
            for (Structures.Kind kind : Structures.Kind.values()) {
                for (int i = 0; i < 32; i++) {
                    final int v = i >> 3, o = i & 7;
                    jobs.add(new Job(key, kind.ordinal() * 32 + i, 4.3, 5.0, SCALE, r -> Structures.open(r, kind, 0, v, o, raised)));
                }
            }
            for (int i = 0; i < STYLED; i++) {
                final int o = i & 7, v = i / 8 % Structures.STYLE_VARIANTS, rest = i / 8 / Structures.STYLE_VARIANTS, style = (rest >> 1) + 1;
                final Structures.Kind kind = (rest & 1) == 0 ? Structures.Kind.COTTAGE : Structures.Kind.LONGHOUSE;
                jobs.add(new Job(key, OPEN_STYLED + i, 4.3, 5.0, SCALE, r -> Structures.open(r, kind, style, v, o, raised)));
            }
            for (int i = 0; i < Structures.TRADES * 8; i++) {
                final int o = i & 7, t = i >> 3;
                jobs.add(new Job(key, OPEN_HALLS + i, 4.6, 5.0, SCALE, r -> Structures.open(r, null, 0, t, o, raised)));
            }
        }
    }

    /** A village's trade house; {@code trade} counts as Settlement.Craft does. */
    public Frame hall(int trade, int orientation, boolean ruined) {
        return sheets.get("hall")[((ruined ? 1 : 0) * Structures.TRADES + trade) * 8 + (orientation & 7)];
    }

    /** A tree of a village orchard; {@code state} as in Trees.fruit. */
    public Frame fruit(int state, int variant) {
        return sheets.get("fruit")[state * Trees.FRUIT_VARIANTS + Math.floorMod(variant, Trees.FRUIT_VARIANTS)];
    }

    /** One market stall, for a village square. */
    public Frame stall() {
        return sheets.get("stall")[0];
    }

    private void planStructures(List<Job> jobs) {
        planOpen(jobs);
        for (int i = 0; i < STYLED; i++) {
            int o = i & 7, v = i / 8 % Structures.STYLE_VARIANTS, rest = i / 8 / Structures.STYLE_VARIANTS;
            Structures.Kind kind = (rest & 1) == 0 ? Structures.Kind.COTTAGE : Structures.Kind.LONGHOUSE;
            int style = (rest >> 1) + 1;
            jobs.add(new Job("styled", i, 3.8, 5.0, SCALE,
                    r -> Structures.styled(r, kind, style, v, o)));
            jobs.add(new Job("styled", STYLED + i, 3.8, 5.0, SCALE,
                    r -> Structures.styledRuin(r, kind, style, v, o)));
        }
        for (int st = 0; st < 2; st++) {
            for (int t = 0; t < Structures.TRADES; t++) {
                for (int o = 0; o < 8; o++) {
                    final int state = st, trade = t, oo = o;
                    jobs.add(new Job("hall", (st * Structures.TRADES + t) * 8 + o, 4.3, 5.0, SCALE,
                            r -> Structures.hall(r, trade, oo, state == 1)));
                }
            }
        }
        for (int st = 0; st < Trees.FRUIT_STATES; st++) {
            for (int v = 0; v < Trees.FRUIT_VARIANTS; v++) {
                final int state = st, vv = v;
                jobs.add(new Job("fruit", st * Trees.FRUIT_VARIANTS + v, 1.8, 3.6, SCALE,
                        r -> Trees.fruit(r, state, vv)));
            }
        }
        for (int k = 0; k < Structures.STAKE_WAYS * Structures.GATE_STAGES; k++) {
            final int way = k % Structures.STAKE_WAYS, shut = k / Structures.STAKE_WAYS;
            jobs.add(new Job("gate", k, 2.6, 4.2, SCALE, r -> Structures.palisadeGate(r, way, shut)));
        }
        for (int d = 0; d < 8; d++) {
            final int dir = d;
            jobs.add(new Job("ladder", d, 2.0, 3.6, SCALE, r -> Structures.ladder(r, dir)));
            for (int f = 0; f < Structures.RAM_ROLL + Structures.RAM_SWING; f++) {
                final int fr = f;
                jobs.add(new Job("ram", d * (Structures.RAM_ROLL + Structures.RAM_SWING) + f, 3.4, 3.2, FIGURE_SCALE,
                        r -> Structures.ram(r, fr, dir)));
            }
        }
        for (int st = 0; st < Structures.TENT_STAGES; st++) {
            final int stage = st;
            jobs.add(new Job("pavilion", st, 3.6, 5.4, SCALE, r -> Structures.pavilion(r, stage)));
            jobs.add(new Job("pavilion" + SNOWED, st, 3.6, 5.4, SCALE, r -> Structures.pavilion(r, stage)));
        }
        jobs.add(new Job("camp", 0, 1.8, 4.0, SCALE, Structures::armsStack));
        jobs.add(new Job("camp" + SNOWED, 0, 1.8, 4.0, SCALE, Structures::armsStack));
        jobs.add(new Job("camp", 1, 1.6, 3.0, SCALE, Structures::pot));
        jobs.add(new Job("camp", 2, 1.7, 1.0, SCALE, Structures::ashes));
        jobs.add(new Job("stall", 0, 1.9, 2.8, SCALE, Structures::stall));
        for (Structures.Kind kind : Structures.Kind.values()) {
            for (String state : new String[]{"false", "true"}) {
                boolean ruined = state.equals("true");
                for (int v = 0; v < 4; v++) {
                    for (int o = 0; o < 8; o++) {
                        final int vv = v, oo = o;
                        jobs.add(new Job("house:" + kind + ":" + state, v * 8 + o, 3.5, 5.0, SCALE,
                                r -> Structures.house(r, kind, vv, oo, ruined)));
                    }
                }
            }
        }
        for (int f = 0; f < Structures.WELL_FRAMES; f++) {
            final int fr = f;
            jobs.add(new Job("well", f, 1.6, 2.6, SCALE, r -> Structures.well(r, fr)));
        }
        jobs.add(new Job("mine", 0, 2.4, 2.6, SCALE, Structures::mine));
        jobs.add(new Job("ruin", 0, 7.4, 4.2, SCALE, Structures::ruin));
        for (int o = 0; o < 8; o++) {
            final int oo = o;
            jobs.add(new Job("mill", o, 3.0, 3.6, SCALE, r -> Structures.mill(r, oo)));
            for (int t = 0; t < Structures.WHEEL_TURNS; t++) {
                final int turn = t;
                jobs.add(new Job("millwheel", o * Structures.WHEEL_TURNS + t, 3.0, 2.6, SCALE, r -> Structures.millWheel(r, oo, turn)));
            }
        }
        jobs.add(new Job("fort", 0, 7.4, 5.4, SCALE, Structures::fort));
        for (int k = 0; k < 2; k++) {
            final double tall = k == 0 ? 0.95 : TORCH_STAKE;
            jobs.add(new Job("torch", k, 0.4, 2.6, SCALE, r -> Structures.torch(r, tall)));
        }
        for (int v = 0; v < 4; v++) {
            final int vv = v;
            jobs.add(new Job("boulder", v, 1.6, 1.4, SCALE, r -> Structures.boulder(r, vv)));
        }
        jobs.add(new Job("stones", 0, 5.2, 3.0, SCALE, Structures::stones));
        for (int st = 0; st < 3; st++) {
            final int stage = st;
            jobs.add(new Job("beacon", st, 1.9, 3.2, SCALE, r -> Structures.beacon(r, stage)));
        }
        jobs.add(new Job("market", 0, 3.4, 3.4, SCALE, Structures::market));
        jobs.add(new Job("fordpost", 0, 0.6, 2.2, SCALE, Structures::fordPost));
        jobs.add(new Job("shrine", 0, 1.0, 2.6, SCALE, Structures::shrine));
        jobs.add(new Job("monument", 0, 1.6, 4.0, SCALE, Structures::monument));
        for (int f = 0; f < Structures.BANNER_FRAMES; f++) {
            final int ff = f;
            jobs.add(new Job("banner", f, 2.2, 4.0, SCALE, r -> Structures.banner(r, ff)));
        }
        for (int f = 0; f < Structures.FIRE_FRAMES; f++) {
            final int ff = f;
            jobs.add(new Job("fire", f, 0.8, 1.3, SCALE, r -> Structures.fire(r, ff)));
        }
        jobs.add(new Job("smoke", 0, 0.8, 1.0, SCALE, Structures::smoke));
        for (int v = 0; v < Crops.VARIANTS; v++) {
            final int vv = v;
            jobs.add(new Job("stubble", v, 1.1, 0.6, SCALE, r -> Crops.stubble(r, vv)));
            jobs.add(new Job("stook", v, 1.0, 1.5, SCALE, r -> Crops.stook(r, vv)));
        }
        for (Crops.Kind kind : Crops.Kind.values()) {
            for (int stage = 0; stage < Crops.STAGES; stage++) {
                for (int v = 0; v < Crops.VARIANTS; v++) {
                    final int st = stage, vv = v;
                    jobs.add(new Job("crop:" + kind, stage * Crops.VARIANTS + v, 1.1, 1.4, SCALE,
                            r -> Crops.draw(r, kind, st, vv)));
                }
            }
        }
        for (Trees.Species sp : Trees.Species.values()) {
            boolean shrub = sp == Trees.Species.SHRUB || sp == Trees.Species.REED;
            for (int season = 0; season < Trees.STATES; season++) {
                for (int v = 0; v < Trees.VARIANTS; v++) {
                    final int ss = season, vv = v;
                    jobs.add(new Job("tree:" + sp, season * Trees.VARIANTS + v, shrub ? 1.0 : 2.2,
                            shrub ? 1.5 : 5.0, SCALE, r -> Trees.draw(r, sp, ss, vv)));
                }
            }
        }
        for (int f = 0; f < Structures.SOUL_FRAMES; f++) {
            final int ff = f;
            jobs.add(new Job("soul", f, 0.8, 1.8, SCALE, r -> Structures.soul(r, ff)));
        }
        for (Animals.Anim anim : Animals.Anim.values()) {
            for (int dir = 0; dir < anim.turns(); dir++) {
                for (int f = 0; f < anim.frames; f++) {
                    final int d = dir, fr = f;
                    jobs.add(new Job("sheep", (anim.ordinal() * View.FINE + dir) * Animals.Anim.MAX_FRAMES + f, 1.1, 1.4, FIGURE_SCALE,
                            r -> Animals.sheep(r, anim, fr, d)));
                }
            }
        }
        for (int v = 0; v < Structures.STAKE_VARIANTS; v++) {
            final int vv = v;
            for (int k = 0; k < Structures.STAKE_WAYS * 2; k++) {
                final int way = k % Structures.STAKE_WAYS;
                final boolean broken = k >= Structures.STAKE_WAYS;
                jobs.add(new Job("stakes", k * Structures.STAKE_VARIANTS + v, 2.4, 3.2, SCALE,
                        r -> Structures.stakes(r, vv, way, broken)));
            }
        }
        for (int kind = 0; kind < 5; kind++) {
            for (int dir = 0; dir < 8; dir++) {
                final int k = kind, d = dir;
                jobs.add(new Job("loot", kind * 8 + dir, 1.3, 0.7, SCALE, r -> Structures.loot(r, k, d)));
            }
        }
        for (int kind = 0; kind < Battlefield.KINDS; kind++) {
            for (int dir = 0; dir < 8; dir++) {
                final int k = kind, d = dir;
                jobs.add(new Job("litter", kind * 8 + dir, 1.2, 0.8, SCALE, r -> Structures.litter(r, k, d)));
            }
        }
        for (int v = 0; v < Structures.REMNANT_VARIANTS; v++) {
            final int vv = v;
            jobs.add(new Job("stump", v, 0.8, 0.9, FIGURE_SCALE, r -> Structures.stump(r, vv)));
            jobs.add(new Job("bones", v, 0.8, 0.6, FIGURE_SCALE, r -> Structures.bones(r, vv)));
        }
        for (int f = 0; f < Animals.FISH_FRAMES * 2; f++) {
            final int fr = f % Animals.FISH_FRAMES;
            final boolean left = f >= Animals.FISH_FRAMES;
            jobs.add(new Job("fish", f, 0.9, 0.8, FIGURE_SCALE, r -> Animals.fish(r, fr, left)));
        }
        jobs.add(new Job("arrow", 0, 0.8, 0.5, FIGURE_SCALE, Structures::arrow));
        for (int dir = 0; dir < 8; dir++) {
            final int d = dir;
            jobs.add(new Job("arrow:stuck", dir, 0.8, 0.9, FIGURE_SCALE, r -> Structures.arrowStuck(r, d)));
        }
        for (int dir = 0; dir < 8; dir++) {
            final int d = dir;
            jobs.add(new Job("moored", dir, 2.4, 1.0, SCALE, r -> Structures.moored(r, d)));
            jobs.add(new Job("hauled", dir, 1.7, 1.2, SCALE, r -> Structures.hauled(r, d)));
            jobs.add(new Job("boat:back", dir, 1.5, 1.0, SCALE, r -> Structures.boat(r, d, false)));
            jobs.add(new Job("boat:front", dir, 1.5, 1.0, SCALE, r -> Structures.boat(r, d, true)));
            for (int st = 0; st < Structures.TENT_STAGES; st++) {
                final int stage = st;
                jobs.add(new Job("tent", d * Structures.TENT_STAGES + st, 3.0, 3.2, SCALE, r -> Structures.tent(r, stage, d)));
                jobs.add(new Job("tent" + SNOWED, d * Structures.TENT_STAGES + st, 3.0, 3.2, SCALE, r -> Structures.tent(r, stage, d)));
                jobs.add(new Job("shelter" + SNOWED, d * Structures.TENT_STAGES + st, 2.6, 2.8, SCALE, r -> Structures.shelter(r, stage, d)));
                jobs.add(new Job("shelter", d * Structures.TENT_STAGES + st, 2.6, 2.8, SCALE, r -> Structures.shelter(r, stage, d)));
            }
            jobs.add(new Job("barge:back", dir, 2.4, 1.0, SCALE, r -> Structures.barge(r, d, false)));
            jobs.add(new Job("barge:front", dir, 2.4, 1.0, SCALE, r -> Structures.barge(r, d, true)));
        }
        for (Animals.Anim anim : Animals.Anim.values()) {
            for (int dir = 0; dir < anim.turns(); dir++) {
                for (int f = 0; f < anim.frames; f++) {
                    final int d = dir, fr = f;
                    jobs.add(new Job("wolf", (anim.ordinal() * View.FINE + dir) * Animals.Anim.MAX_FRAMES + f, 1.4, 1.5, FIGURE_SCALE,
                            r -> Animals.wolf(r, anim, fr, d)));
                }
            }
        }
        for (Animals.Poultry kind : Animals.Poultry.values()) {
            boolean goose = kind == Animals.Poultry.GOOSE;
            for (int i = 0; i < 8 * Animals.YARD_FRAMES; i++) {
                final int dir = i / Animals.YARD_FRAMES, fr = i % Animals.YARD_FRAMES;
                jobs.add(new Job("poultry", kind.ordinal() * 8 * Animals.YARD_FRAMES + i, goose ? 0.85 : 0.6, goose ? 1.3 : 0.8,
                        FIGURE_SCALE, r -> Animals.poultry(r, kind, fr, dir)));
            }
        }
        for (Animals.Anim anim : new Animals.Anim[]{Animals.Anim.WALK, Animals.Anim.GRAZE, Animals.Anim.IDLE, Animals.Anim.DOWN,
            Animals.Anim.LIE, Animals.Anim.SHAKE, Animals.Anim.HABIT}) {
            for (int i = 0; i < anim.turns() * anim.frames; i++) {
                final int dir = i / anim.frames, fr = i % anim.frames;
                jobs.add(new Job("pig", (anim.ordinal() * View.FINE + dir) * Animals.Anim.MAX_FRAMES + fr, 1.0, 1.0, FIGURE_SCALE,
                        r -> Animals.pig(r, anim, fr, dir)));
            }
        }
        for (Animals.Fowl kind : Animals.Fowl.values()) {
            double reach = kind.reach() + 0.12;
            for (int i = 0; i < 8 * Animals.FOWL_FRAMES; i++) {
                final int dir = i / Animals.FOWL_FRAMES, fr = i % Animals.FOWL_FRAMES;
                if (kind == Animals.Fowl.EAGLE && fr >= Animals.EAGLE_FRAMES) {
                    continue;
                }
                jobs.add(new Job("fowl", kind.ordinal() * 8 * Animals.FOWL_FRAMES + i, reach, 1.3 + reach * 0.4, SCALE,
                        r -> Animals.fowl(r, kind, fr, dir)));
            }
        }
        for (int i = 0; i < 8 * Animals.ROAR_FRAMES; i++) {
            final int dir = i / Animals.ROAR_FRAMES, fr = i % Animals.ROAR_FRAMES;
            jobs.add(new Job("roar", i, 1.6, 2.6, FIGURE_SCALE, r -> Animals.roar(r, fr, dir)));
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
                    jobs.add(new Job("bird", (kind * 8 + dir) * Animals.BIRD_STRIDE + f, 0.7, 0.9, SCALE,
                            r -> Animals.bird(r, crow, dove, flying, fr, d)));
                }
            }
        }
        for (Animals.Anim anim : Animals.Anim.values()) {
            // The dogs do not die: they are only for show.
            if (anim == Animals.Anim.DEATH) {
                continue;
            }
            for (int dir = 0; dir < anim.turns(); dir++) {
                for (int f = 0; f < anim.frames; f++) {
                    final int d = dir, fr = f;
                    jobs.add(new Job("dog", (anim.ordinal() * View.FINE + dir) * Animals.Anim.MAX_FRAMES + f, 1.1, 1.2, FIGURE_SCALE,
                            r -> Animals.dog(r, anim, fr, d)));
                }
            }
        }
        for (Animals.Anim anim : new Animals.Anim[]{Animals.Anim.WALK, Animals.Anim.GRAZE, Animals.Anim.IDLE, Animals.Anim.SHAKE,
            Animals.Anim.HABIT}) {
            for (int dir = 0; dir < anim.turns(); dir++) {
                for (int f = 0; f < anim.frames; f++) {
                    final int d = dir, fr = f;
                    jobs.add(new Job("mule", (anim.ordinal() * View.FINE + dir) * Animals.Anim.MAX_FRAMES + f, 1.2, 1.6, FIGURE_SCALE,
                            r -> Animals.mule(r, anim, fr, d)));
                    jobs.add(new Job("draught", (anim.ordinal() * View.FINE + dir) * Animals.Anim.MAX_FRAMES + f, 1.2, 1.6, FIGURE_SCALE,
                            r -> Animals.mule(r, anim, fr, d, true)));
                }
            }
        }
        for (int i = 0; i < Structures.CART_LOADS * View.FINE * Structures.CART_TURNS; i++) {
            final int turn = i % Structures.CART_TURNS, dir = i / Structures.CART_TURNS % View.FINE,
                    load = i / Structures.CART_TURNS / View.FINE;
            jobs.add(new Job("cart", i, 1.6, 1.3, FIGURE_SCALE, r -> Structures.cart(r, load, turn, dir)));
        }
        for (int coat = 0; coat < Animals.COATS; coat++) {
            final int c = coat;
            for (int dir = 0; dir < View.FINE; dir++) {
                final int d = dir;
                for (Animals.Ride ride : Animals.Ride.values()) {
                    for (int f = 0; dir < ride.turns() && f < ride.frames; f++) {
                        final int fr = f;
                        jobs.add(new Job("rider", riderIndex(ride, dir, f, coat), 1.9, ride == Animals.Ride.REAR ? 4.1 : 3.4, FIGURE_SCALE,
                                r -> Animals.rider(r, ride, fr, d, c)));
                    }
                }
                for (Animals.Anim anim : new Animals.Anim[]{Animals.Anim.WALK, Animals.Anim.RUN,
                    Animals.Anim.GRAZE, Animals.Anim.IDLE, Animals.Anim.SHAKE, Animals.Anim.HABIT}) {
                    for (int f = 0; dir < anim.turns() && f < anim.frames; f++) {
                        final int fr = f;
                        jobs.add(new Job("horse", ((coat * Animals.Anim.values().length + anim.ordinal()) * View.FINE + dir)
                                * Animals.Anim.MAX_FRAMES + f, 1.7, 2.2, FIGURE_SCALE, r -> Animals.horse(r, anim, fr, d, c)));
                    }
                }
            }
        }
        for (int stag = 0; stag < 2; stag++) {
            final boolean st = stag == 1;
            for (Animals.Anim anim : Animals.Anim.values()) {
                for (int dir = 0; dir < anim.turns(); dir++) {
                    for (int f = 0; f < anim.frames; f++) {
                        final int d = dir, fr = f;
                        int a = (st ? Animals.Anim.values().length : 0) + anim.ordinal();
                        jobs.add(new Job("deer", (a * View.FINE + dir) * Animals.Anim.MAX_FRAMES + f, 1.6, 2.6, FIGURE_SCALE,
                                r -> Animals.deer(r, anim, fr, d, st)));
                    }
                }
            }
        }
    }

    // ----------------------------------------------------------------- pack

    private void pack(List<Job> jobs) {
        List<Job> order = new ArrayList<>(jobs);
        order.sort(Comparator.comparingInt((Job j) -> -j.h).thenComparingInt(j -> -j.w));
        int page = -1, x = PAGE, y = 0, shelf = 0;
        // One sheet, wiped for each page; and the pictures that have a place on the present one.
        int[] colour = new int[PAGE * PAGE];
        byte[] aux = new byte[PAGE * PAGE];
        List<Job> here = new ArrayList<>();
        // The same picture is kept once: a man lying dead looks alike in the
        // last frames of his fall, a barn alike in two of its forms. Equal
        // ones have equal sizes, so the sort has brought them together, and
        // with each new size the ones before can go: all the pictures at once
        // take more memory than a small computer gives the game.
        Map<Long, List<Job>> kept = new HashMap<>();
        int placed = 0;
        // Laying out is quick and packing a page is not, so the progress is
        // told by the area that has gone to each page as it is packed.
        double all = 0, laid = 0;
        for (Job j : order) {
            all += (double) j.w * j.h;
        }
        for (Job j : order) {
            if (placed > 0 && (order.get(placed - 1).w != j.w || order.get(placed - 1).h != j.h)) {
                for (List<Job> done : kept.values()) {
                    for (Job o : done) {
                        if (o.laid) {
                            o.empty();
                        }
                    }
                }
                kept.clear();
            }
            placed++;
            double before = laid;
            laid += (double) j.w * j.h;
            List<Job> alike = kept.computeIfAbsent((long) j.print, k -> new ArrayList<>(1));
            Job twin = null;
            for (Job o : alike) {
                if (o.w == j.w && o.h == j.h && java.util.Arrays.equals(o.picture, j.picture)) {
                    twin = o;
                    break;
                }
            }
            if (twin != null) {
                j.frame = twin.frame;
                j.empty();
                continue;
            }
            alike.add(j);
            int pad = j.scale >= 40 ? PAD_FINE : PAD;
            int w = j.w + pad * 2, h = j.h + pad * 2;
            if (x + w > PAGE) {
                x = 0;
                y += shelf;
                shelf = 0;
            }
            if (page < 0 || y + h > PAGE) {
                if (page >= 0) {
                    lay(here, colour, aux);
                    seal(colour, aux, Math.min(PAGE, y + shelf), (float) (before / all));
                    for (Job o : here) {
                        // Those of the present size are still wanted, to compare with.
                        if (o.w != j.w || o.h != j.h) {
                            o.empty();
                        }
                    }
                    here.clear();
                }
                page++;
                x = 0;
                y = 0;
                shelf = 0;
            }
            int ox = x + pad, oy = y + pad;
            here.add(j);
            j.frame = new Frame(page, ox, oy, ox + j.w, oy + j.h, 0, 0, 0, 0, 0, 0, 0, 0, 0, -1, null);
            x += w;
            shelf = Math.max(shelf, h);
        }
        lay(here, colour, aux);
        for (Job j : order) {
            j.empty();
        }
        seal(colour, aux, Math.min(PAGE, y + shelf), 1f);
        packShadows(jobs);
    }

    /** Lays the pictures of a page down on a clean sheet. */
    private static void lay(List<Job> here, int[] colour, byte[] aux) {
        java.util.stream.IntStream.range(0, PAGE).parallel().forEach(row -> {
            java.util.Arrays.fill(colour, row * PAGE, (row + 1) * PAGE, 0);
            java.util.Arrays.fill(aux, row * PAGE, (row + 1) * PAGE, (byte) 0);
        });
        here.parallelStream().forEach(j -> {
            j.unfold(colour, aux, (int) j.frame.u0, (int) j.frame.v0);
            j.laid = true;
        });
    }

    /** Room round a shadow, in its own half-size pixels. */
    private static final int PAD_SHADOW = 2;

    /** The shadows on pages of their own, equal ones once: a man casts much the same one whatever he wears. */
    private void packShadows(List<Job> jobs) {
        List<Job> order = new ArrayList<>();
        for (Job j : jobs) {
            if (j.shadow != null) {
                order.add(j);
            }
        }
        order.sort(Comparator.comparingInt((Job j) -> -j.sh).thenComparingInt(j -> -j.sw));
        Map<Long, List<Job>> kept = new HashMap<>();
        byte[] page = new byte[PAGE * PAGE];
        int x = 0, y = 0, shelf = 0;
        for (Job j : order) {
            List<Job> alike = kept.computeIfAbsent(31L * j.shadowPrint + j.sw, k -> new ArrayList<>(1));
            Job twin = null;
            for (Job o : alike) {
                if (o.sw == j.sw && o.sh == j.sh && java.util.Arrays.equals(o.shadow, j.shadow)) {
                    twin = o;
                    break;
                }
            }
            if (twin != null) {
                j.shadowPage = twin.shadowPage;
                j.atX = twin.atX;
                j.atY = twin.atY;
                continue;
            }
            alike.add(j);
            int w = j.sw + PAD_SHADOW * 2, h = j.sh + PAD_SHADOW * 2;
            if (x + w > PAGE) {
                x = 0;
                y += shelf;
                shelf = 0;
            }
            if (y + h > PAGE) {
                sealShadows(page, y + shelf);
                page = new byte[PAGE * PAGE];
                x = 0;
                y = 0;
                shelf = 0;
            }
            j.shadowPage = shadowPages.size();
            j.atX = x + PAD_SHADOW;
            j.atY = y + PAD_SHADOW;
            for (int row = 0; row < j.sh; row++) {
                System.arraycopy(j.shadow, row * j.sw, page, (j.atY + row) * PAGE + j.atX, j.sw);
            }
            x += w;
            shelf = Math.max(shelf, h);
        }
        for (Job j : order) {
            j.shadow = null;
        }
        sealShadows(page, Math.max(4, y + shelf));
    }

    private void sealShadows(byte[] page, int height) {
        int h = Math.min(PAGE, height + 3 & ~3);
        byte[] a = new byte[PAGE * h];
        for (int row = 0; row < h; row++) {
            System.arraycopy(page, row * PAGE, a, (h - 1 - row) * PAGE, PAGE);
        }
        shadowHeights.add(h);
        shadowPages.add(BlockCodec.packMask(a, PAGE, h));
    }

    /**
     * Packs a finished page for the card; the plain pixels are not kept.
     *
     * @param share how much of the packing is over when this page is
     */
    private void seal(int[] colour, byte[] aux, int height, float share) {
        pageHeights.add(height);
        int h = textureHeight(pageHeights.size() - 1);
        // Image rows run bottom-up in GL; the page is flipped so that v = 1
        // is its first row. In place: a second sheet would be eighty megabytes.
        java.util.stream.IntStream.range(0, h / 2).parallel().forEach(row -> {
            int one = row * PAGE, two = (h - 1 - row) * PAGE;
            for (int i = 0; i < PAGE; i++) {
                int c = colour[one + i];
                colour[one + i] = colour[two + i];
                colour[two + i] = c;
                byte a = aux[one + i];
                aux[one + i] = aux[two + i];
                aux[two + i] = a;
            }
        });
        float from = packing;
        java.util.concurrent.atomic.AtomicInteger rows = new java.util.concurrent.atomic.AtomicInteger();
        pages.add(BlockCodec.packColour(colour, PAGE, h,
                () -> packing = from + (share - from) * Math.min(1f, rows.incrementAndGet() * 4f / h)));
        packing = share;
        auxPages.add(BlockCodec.packMask(aux, PAGE, h));
    }

    /** Converts pixel rectangles to texture coordinates and world extents. */
    private void publish(List<Job> jobs) {
        Map<String, Integer> sizes = new HashMap<>();
        for (Job j : jobs) {
            sizes.merge(j.key, j.index + 1, Math::max);
        }
        for (Job j : jobs) {
            int pageH = textureHeight(j.frame.page);
            float px0 = j.frame.u0, py0 = j.frame.v0, px1 = j.frame.u1, py1 = j.frame.v1;
            // Rows are uploaded top-down, so v runs downward from 1.
            float u0 = px0 / PAGE, u1 = px1 / PAGE;
            float v0 = 1f - py1 / pageH, v1 = 1f - py0 / pageH;
            float s = (float) j.scale;
            float left = (float) (-j.originX / s), right = (float) ((j.w - j.originX) / s);
            float top = (float) (j.originY / s), bottom = (float) ((j.originY - j.h) / s);
            Frame f = new Frame(j.frame.page, u0, v0, u1, v1, left, right, bottom, top,
                    (float) ((j.hitX0 - j.originX) / s), (float) ((j.hitX1 - j.originX) / s),
                    (float) ((j.originY - j.hitY1) / s), (float) ((j.originY - j.hitY0) / s), footOf(j.key),
                    j.shadowPage, shadowOf(j));
            register(j.key, j.index, sizes.get(j.key), f);
        }
    }

    /** Where a shadow lies on its page and how far it goes from the anchor, as {@link Frame} takes it; null for none. */
    private float[] shadowOf(Job j) {
        if (j.shadowPage < 0) {
            return null;
        }
        float pageH = shadowHeights.get(j.shadowPage), s = (float) j.scale;
        return new float[]{j.atX / (float) PAGE, 1f - (j.atY + j.sh) / pageH, (j.atX + j.sw) / (float) PAGE, 1f - j.atY / pageH,
            (float) (-j.shadowX / s), (float) ((j.sw * 2 - j.shadowX) / s), (float) ((j.shadowY - j.sh * 2) / s), (float) (j.shadowY / s)};
    }

    private final List<String> keys = new ArrayList<>();
    private final List<int[]> slots = new ArrayList<>();
    private final List<Frame> frames = new ArrayList<>();

    private void register(String key, int index, int size, Frame f) {
        keys.add(key);
        slots.add(new int[]{index, size});
        frames.add(f);
        if (key.startsWith("fig:")) {
            FigureSheet sheet = figures.computeIfAbsent(key.substring(4), k -> new FigureSheet());
            int stride = Figure.Anim.MAX_FRAMES;
            int anim = index / (View.FINE * stride), dir = (index / stride) % View.FINE, fr = index % stride;
            Frame[] set = sheet.frames[anim][dir];
            if (set == null) {
                set = new Frame[Figure.Anim.values()[anim].frames];
                sheet.frames[anim][dir] = set;
            }
            set[fr] = f;
        } else {
            sheets.computeIfAbsent(key, k -> new Frame[size])[index] = f;
        }
    }

    // ---------------------------------------------------------------- cache

    private static final int MAGIC = 0x434E4255;

    /**
     * Identifies one version of everything that decides how sprites look.
     *
     * The bytecode of the modelling classes is hashed, so any change to a
     * figure, a building or the renderer invalidates the cache by itself -
     * there is no version number to forget to bump.
     */
    private static long bakeKey() {
        long h = 1469598103934665603L;
        Class<?>[] sources = {Sprites.class, Figure.Anim.class, Figure.Body.class, Animals.Anim.class, Raster.class, Figure.class, Structures.class,
            Animals.class, Animals.Ride.class, Trees.class, Crops.class, BlockCodec.class, com.crownandblade.render.bake.Mat.class,
            com.crownandblade.render.bake.View.class, com.crownandblade.render.bake.V.class};
        for (Class<?> c : sources) {
            String res = "/" + c.getName().replace('.', '/') + ".class";
            try (InputStream in = Sprites.class.getResourceAsStream(res)) {
                if (in == null) {
                    continue;
                }
                byte[] b = in.readAllBytes();
                for (byte x : b) {
                    h = (h ^ (x & 0xFF)) * 1099511628211L;
                }
            } catch (IOException e) {
                return 0L;
            }
        }
        return h ^ Double.doubleToLongBits(SCALE) ^ Double.doubleToLongBits(FIGURE_SCALE) * 31;
    }

    private void save(File file, long key, List<byte[]> pages, List<byte[]> auxPages, List<byte[]> shadowPages) {
        if (key == 0L) {
            return;
        }
        File tmp = new File(file.getPath() + ".tmp");
        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(
                new DeflaterOutputStream(new FileOutputStream(tmp), new Deflater(Deflater.BEST_SPEED), 1 << 16),
                1 << 16))) {
            out.writeInt(MAGIC);
            out.writeLong(key);
            out.writeInt(pages.size());
            for (int p = 0; p < pages.size(); p++) {
                int h = pageHeights.get(p);
                out.writeInt(h);
                out.writeInt(pages.get(p).length);
                out.write(pages.get(p));
                out.write(auxPages.get(p));
            }
            out.writeInt(shadowPages.size());
            for (int p = 0; p < shadowPages.size(); p++) {
                out.writeInt(shadowHeights.get(p));
                out.writeInt(shadowPages.get(p).length);
                out.write(shadowPages.get(p));
            }
            out.writeInt(frames.size());
            for (int i = 0; i < frames.size(); i++) {
                Frame f = frames.get(i);
                out.writeUTF(keys.get(i));
                out.writeInt(slots.get(i)[0]);
                out.writeInt(slots.get(i)[1]);
                out.writeInt(f.page);
                float[] v = {f.u0, f.v0, f.u1, f.v1, f.left, f.right, f.bottom, f.top,
                    f.hitLeft, f.hitRight, f.hitBottom, f.hitTop,
                    f.su0, f.sv0, f.su1, f.sv1, f.shadowLeft, f.shadowRight, f.shadowBottom, f.shadowTop};
                out.writeInt(f.shadowPage);
                for (float x : v) {
                    out.writeFloat(x);
                }
            }
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Cannot write sprite cache", e);
            tmp.delete();
            return;
        }
        if (file.exists() && !file.delete()) {
            tmp.delete();
            return;
        }
        if (!tmp.renameTo(file)) {
            tmp.delete();
        }
    }

    private static Sprites load(File file, long key) {
        if (key == 0L || !file.isFile()) {
            return null;
        }
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(
                new InflaterInputStream(new FileInputStream(file), new Inflater(), 1 << 16), 1 << 16))) {
            if (in.readInt() != MAGIC || in.readLong() != key) {
                return null;
            }
            Sprites s = new Sprites();
            int n = in.readInt();
            for (int p = 0; p < n; p++) {
                int h = in.readInt();
                byte[] colour = new byte[in.readInt()];
                in.readFully(colour);
                byte[] aux = new byte[colour.length / 2];
                in.readFully(aux);
                s.pages.add(colour);
                s.auxPages.add(aux);
                s.pageHeights.add(h);
            }
            n = in.readInt();
            for (int p = 0; p < n; p++) {
                s.shadowHeights.add(in.readInt());
                byte[] shade = new byte[in.readInt()];
                in.readFully(shade);
                s.shadowPages.add(shade);
            }
            int count = in.readInt();
            for (int i = 0; i < count; i++) {
                String k = in.readUTF();
                int index = in.readInt();
                int size = in.readInt();
                int page = in.readInt();
                int shadowPage = in.readInt();
                float[] v = new float[20];
                for (int j = 0; j < v.length; j++) {
                    v[j] = in.readFloat();
                }
                s.register(k, index, size, new Frame(page, v[0], v[1], v[2], v[3], v[4], v[5],
                        v[6], v[7], v[8], v[9], v[10], v[11], footOf(k), shadowPage,
                        java.util.Arrays.copyOfRange(v, 12, 20)));
            }
            s.frameCount = count;
            return s;
        } catch (IOException | RuntimeException e) {
            LOG.log(Level.WARNING, "Sprite cache unreadable, baking again", e);
            return null;
        }
    }

    /** Half the depth of what a thing stands on: a house has walls a pace and a half out, a man only his feet. */
    private static float footOf(String key) {
        if (key.startsWith("house:") || key.equals("styled") || key.equals("hall") || key.equals("shell") || key.equals("raised") || key.equals("fitting")) {
            return 1.4f;
        }
        switch (key) {
            case "ruin":
            case "fort":
                return 5f;
            case "stones":
                return 4f;
            case "mill":
            case "millwheel":
            case "mine":
            case "market":
                return 1.6f;
            case "stall":
            case "boulder":
            case "well":
            case "beacon":
            case "moored":
            case "hauled":
            case "boat:back":
            case "boat:front":
                return 0.9f;
            case "stook":
            case "shrine":
            case "monument":
            case "loot":
                return 0.4f;
            default:
                return key.startsWith("crop") || key.equals("stubble") || key.equals("bones") ? 0.8f : 0.12f;
        }
    }

    private int textureHeight(int page) {
        // Rounded up to a multiple of four so every row stays word aligned.
        return (pageHeights.get(page) + 3) & ~3;
    }

    // --------------------------------------------------------------- upload

    public int pageCount() {
        return pages.size();
    }

    public int shadowPageCount() {
        return shadowPages.size();
    }

    /**
     * The material for one page of bodies, or of shadows, created on first use on the render
     * thread.
     */
    public Material material(AssetManager assets, int page, boolean shadow) {
        if (bodyMaterials == null) {
            upload(assets);
        }
        return shadow ? shadowMaterials[page] : bodyMaterials[page];
    }

    /** Copies of the page materials that bend in the wind, for plants. */
    private Material[] swayBodies, swayShadows;
    private final java.util.List<Material> swaying = new java.util.ArrayList<>();
    private float wind = 0.3f;

    /**
     * The material for a page whose quads sway in the wind: the top of each
     * plant moves, its foot stays put. Shares the textures of the plain one.
     */
    public Material swayMaterial(AssetManager assets, int page, boolean shadow) {
        if (bodyMaterials == null) {
            upload(assets);
        }
        if (swayBodies == null || swayBodies.length < bodyMaterials.length) {
            swayBodies = new Material[bodyMaterials.length];
            swayShadows = new Material[shadowMaterials.length];
        }
        Material[] set = shadow ? swayShadows : swayBodies;
        if (set[page] == null) {
            Material m = (shadow ? shadowMaterials[page] : bodyMaterials[page]).clone();
            m.setBoolean("Sway", true);
            m.setFloat("Wind", wind);
            set[page] = m;
            swaying.add(m);
        }
        return set[page];
    }

    /** How hard the wind blows the plants about, 0 still .. 1 a gale. */
    public void setWind(float value) {
        wind = value;
        for (Material m : swaying) {
            m.setFloat("Wind", value);
        }
    }

    /** Where the clouds and the gusts have got to, and how the wind blows across the screen. */
    public void setAir(Wind air) {
        if (bodyMaterials == null) {
            return;
        }
        com.jme3.math.Vector2f clouds = air.air(), gusts = air.gusts();
        for (Material m : bodyMaterials) {
            m.setVector2("Air", clouds);
        }
        for (Material m : swaying) {
            m.setVector2("Air", clouds);
            m.setVector2("Gusts", gusts);
            m.setFloat("Across", air.across());
        }
    }

    /** How the shadows fall (Daylight.sun), and how much brighter fire is drawn. */
    public void setLight(com.jme3.math.Vector4f sun, float blaze) {
        if (bodyMaterials == null) {
            return;
        }
        for (Material m : bodyMaterials) {
            m.setFloat("Blaze", blaze);
        }
        for (Material m : shadowMaterials) {
            m.setVector4("Sun", sun);
        }
        for (Material m : swaying) {
            m.setFloat("Blaze", blaze);
            m.setVector4("Sun", sun);
        }
    }

    // --------------------------------------------------------------- windows

    private final Map<String, float[][]> panes = new HashMap<>();

    /**
     * The windows of a house that can be seen, each as twelve numbers: its
     * four corners across and up the screen from the anchor, then on the
     * ground where it stands below the window, and which way that faces.
     * Worked out from the model the first time a kind of house is lit.
     */
    public float[][] panes(Structures.Kind kind, int style, int variant, int orientation) {
        boolean plain = style <= 0 || kind == Structures.Kind.BARN;
        int v = plain ? variant & 3 : variant & (Structures.STYLE_VARIANTS - 1);
        return panes.computeIfAbsent(kind + ":" + (plain ? 0 : style) + ":" + v + ":" + (orientation & 7), k -> {
            Raster r = Raster.fitting(3.8, 0, 5.0, 3.8, 14);
            if (plain) {
                Structures.house(r, kind, v, orientation & 7, false);
            } else {
                Structures.styled(r, kind, style, v, orientation & 7);
            }
            return r.panes();
        });
    }

    /** The same for a village's trade house. */
    public float[][] panes(int trade, int orientation) {
        return panes.computeIfAbsent("hall:" + trade + ":" + (orientation & 7), k -> {
            Raster r = Raster.fitting(4.3, 0, 5.0, 4.3, 14);
            Structures.hall(r, trade, orientation & 7, false);
            return r.panes();
        });
    }

    private final Map<String, float[]> sills = new HashMap<>();

    /** Where the front door of a house is, on the ground from its middle, and the way it faces: {x, z, dx, dz}; null for none. */
    public float[] sill(Structures.Kind kind, int style, int variant, int orientation) {
        String key = openIndex(kind, style, variant, orientation) + "";
        if (!sills.containsKey(key)) {
            Raster r = Raster.fitting(4.3, 0, 5.0, 4.3, 14);
            Structures.fitted(r, kind, style, variant, orientation & 7, -3);
            r.panes();
            sills.put(key, r.sill == null ? null : new float[]{(float) r.sill.x, (float) r.sill.z, (float) r.sillOut.x, (float) r.sillOut.z});
        }
        return sills.get(key);
    }

    /** Season tint applied to every sprite, matching the terrain's. */
    public void setTint(ColorRGBA tint) {
        if (bodyMaterials == null) {
            return;
        }
        for (Material m : bodyMaterials) {
            m.setColor("Tint", tint);
        }
        if (swayBodies != null) {
            for (Material m : swayBodies) {
                if (m != null) {
                    m.setColor("Tint", tint);
                }
            }
        }
    }

    /**
     * Drifting cloud shadows on every sprite, matching the terrain's.
     *
     * @param amount how much a cloud darkens what is under it, 0 for none
     */
    public void setClouds(float time, float amount) {
        setClouds(time, amount, 0f);
    }

    /** Cloud shade and ground mist over the figures, as over the ground. */
    public void setClouds(float time, float amount, float mist) {
        if (bodyMaterials == null) {
            return;
        }
        for (Material m : bodyMaterials) {
            m.setFloat("Time", time);
            m.setFloat("Clouds", amount);
            m.setFloat("Mist", mist);
        }
        for (Material m : swaying) {
            m.setFloat("Time", time);
            m.setFloat("Clouds", amount);
            m.setFloat("Mist", mist);
        }
    }

    /** Snow on roofs and trees, 0 none .. 1 deep winter. */
    public void setSnow(float snow) {
        if (bodyMaterials == null) {
            return;
        }
        for (Material m : bodyMaterials) {
            m.setFloat("Snow", snow);
        }
        for (Material m : swaying) {
            m.setFloat("Snow", snow);
        }
    }

    /**
     * The fires whose light falls on everyone and everything about them.
     *
     * @param fires {@link Glow#LIGHTS} of them: place, and reach and strength in one
     * @param count how many of them burn
     */
    public void setFires(com.jme3.math.Vector4f[] fires, int count) {
        if (bodyMaterials == null) {
            return;
        }
        for (Material m : bodyMaterials) {
            light(m, fires, count);
        }
        for (Material m : swaying) {
            light(m, fires, count);
        }
    }

    private static void light(Material m, com.jme3.math.Vector4f[] fires, int count) {
        if (count > 0) {
            m.setParam("Fires", com.jme3.shader.VarType.Vector4Array, fires);
        }
        m.setInt("FireCount", count);
    }

    /** Whether the card reads the packed pages as they are. */
    private boolean packed;

    /**
     * Told what the card can do before the first material is made. All made
     * in the last dozen years read the packed pages; for the rest, and with
     * -Dsprites.plain=true, they are unpacked to three times the size.
     */
    public void fit(java.util.Set<com.jme3.renderer.Caps> caps) {
        boolean colour = caps.contains(com.jme3.renderer.Caps.OpenGL42)
                || caps.contains(com.jme3.renderer.Caps.TextureCompressionBPTC);
        boolean masks = caps.contains(com.jme3.renderer.Caps.OpenGL30)
                || caps.contains(com.jme3.renderer.Caps.TextureCompressionRGTC);
        packed = colour && masks && !Boolean.getBoolean("sprites.plain");
        LOG.log(Level.INFO, "Sprite atlas goes to the card {0}", packed ? "packed" : "unpacked");
    }

    private static ByteBuffer direct(byte[] data) {
        ByteBuffer b = BufferUtils.createByteBuffer(data.length);
        b.put(data).flip();
        return b;
    }

    private void upload(AssetManager assets) {
        int n = pages.size();
        bodyMaterials = new Material[n];
        shadowMaterials = new Material[shadowPages.size()];
        for (int p = 0; p < n; p++) {
            int h = textureHeight(p);
            Texture2D ct, at;
            if (packed) {
                int[] levels = BlockCodec.levelSizes(PAGE, h);
                ct = texture(new Image(Image.Format.BC7_UNORM, PAGE, h, direct(pages.get(p)), levels, ColorSpace.Linear));
                at = mask(auxPages.get(p), h);
            } else {
                ByteBuffer cb = BufferUtils.createByteBuffer(PAGE * h * 4);
                BlockCodec.unpackColour(pages.get(p), PAGE, h, cb);
                ct = texture(new Image(Image.Format.RGBA8, PAGE, h, cb, ColorSpace.Linear));
                at = mask(auxPages.get(p), h);
            }

            Material body = new Material(assets, "MatDefs/Sprite.j3md");
            body.setVector2("Texel", new com.jme3.math.Vector2f(1f / PAGE, 1f / h));
            body.setTexture("ColorMap", ct);
            body.setTexture("AuxMap", at);
            body.setColor("Tint", ColorRGBA.White);
            body.getAdditionalRenderState().setFaceCullMode(FaceCullMode.Off);
            body.getAdditionalRenderState().setBlendMode(BlendMode.Off);
            bodyMaterials[p] = body;
        }
        for (int p = 0; p < shadowMaterials.length; p++) {
            Material shade = new Material(assets, "MatDefs/Sprite.j3md");
            shade.setTexture("AuxMap", mask(shadowPages.get(p), shadowHeights.get(p)));
            shade.setBoolean("ShadowPass", true);
            shade.getAdditionalRenderState().setFaceCullMode(FaceCullMode.Off);
            shade.getAdditionalRenderState().setBlendMode(BlendMode.Alpha);
            shade.getAdditionalRenderState().setDepthWrite(false);
            shadowMaterials[p] = shade;
        }
        // The CPU copies are no longer needed once the images own the data.
        pages.replaceAll(a -> new byte[0]);
        auxPages.replaceAll(a -> new byte[0]);
        shadowPages.replaceAll(a -> new byte[0]);
    }

    /** A page of one mask, read as red either way. */
    private Texture2D mask(byte[] page, int h) {
        if (packed) {
            return texture(new Image(Image.Format.RGTC1, PAGE, h, direct(page), BlockCodec.maskSizes(PAGE, h), ColorSpace.Linear));
        }
        ByteBuffer b = BufferUtils.createByteBuffer(PAGE * h);
        BlockCodec.unpackMask(page, PAGE, h, b);
        return texture(new Image(Image.Format.Luminance8, PAGE, h, b, ColorSpace.Linear));
    }

    private static Texture2D texture(Image image) {
        Texture2D t = new Texture2D(image);
        t.setMinFilter(Texture.MinFilter.Trilinear);
        t.setMagFilter(Texture.MagFilter.Bilinear);
        t.setWrap(Texture.WrapMode.EdgeClamp);
        return t;
    }
}
