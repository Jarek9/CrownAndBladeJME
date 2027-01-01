package com.crownandblade.render;

import com.crownandblade.audio.Sfx;
import com.crownandblade.render.bake.Animals;
import com.crownandblade.render.bake.Crops;
import com.crownandblade.render.bake.Figure;
import com.crownandblade.render.bake.Structures;
import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Faction;
import com.crownandblade.world.Fauna;
import com.crownandblade.world.Posture;
import com.crownandblade.world.Settlement;
import com.crownandblade.world.Settlements;
import com.crownandblade.world.Unit;
import com.crownandblade.world.Warband;
import com.jme3.asset.AssetManager;
import com.jme3.math.ColorRGBA;
import com.jme3.scene.Node;
import java.util.List;

/**
 * Everything drawn from the baked atlas: people, sheep, houses, wells,
 * monuments, banners, fire and smoke.
 *
 * Rebuilt at the animation rate. Each instance is a frame lookup and four
 * vertices, so a few hundred figures cost less than the vector sprites they
 * replace - and they move like people rather than like paper.
 */
public final class WorldSprites {

    /** How far each kind of thing is pushed toward the camera; see FrameBatch. */
    private static final float LIFT_FIGURE = 0.7f;
    /**
     * People are drawn a size larger than the houses would make them: at
     * a strategy game's distance a true-scale man is a speck, and the eye
     * should find the soldiers first. Stronghold and Age of Empires go
     * further still, about half again on a house, and so do we: a man
     * is drawn at roughly the height of a cottage's eaves.
     */
    public static final float FIGURE_SCALE = 1.7f;
    /** Animals take the same boost as people, a little less of it. */
    public static final float ANIMAL_SCALE = 1.25f;
    private static final float LIFT_HOUSE = 2.6f;
    private static final float LIFT_SMALL = 1.0f;

    private static final Figure.Anim[] ANIM = new Figure.Anim[Unit.Act.values().length];

    /** Model enums by world enum ordinal, so drawing never parses a name. */
    static final com.crownandblade.render.bake.Trees.Species[] SPECIES;
    private static final Structures.Kind[] KINDS;

    static {
        com.crownandblade.world.Vegetation.Species[] vs = com.crownandblade.world.Vegetation.Species.values();
        SPECIES = new com.crownandblade.render.bake.Trees.Species[vs.length];
        for (com.crownandblade.world.Vegetation.Species v : vs) {
            SPECIES[v.ordinal()] = com.crownandblade.render.bake.Trees.Species.valueOf(v.name());
        }
        Settlement.HouseKind[] hk = Settlement.HouseKind.values();
        KINDS = new Structures.Kind[hk.length];
        for (Settlement.HouseKind k : hk) {
            // The trade house has sprites of its own; see houseFrame.
            KINDS[k.ordinal()] = k == Settlement.HouseKind.HALL ? Structures.Kind.LONGHOUSE
                    : Structures.Kind.valueOf(k.name());
        }
    }

    static {
        for (Unit.Act a : Unit.Act.values()) {
            ANIM[a.ordinal()] = Figure.Anim.valueOf(a.name());
        }
    }

    /** Seconds a soul takes to rise out of sight. */
    private static final float SOUL_SECONDS = 3.6f;

    private final Sprites sprites;
    private final FrameBatch batch;
    /** What bends in the wind: corn low and all together, fruit trees like any other. */
    private final FrameBatch corn, fruitTrees;
    private final java.util.List<float[]> souls = new java.util.ArrayList<>();

    /** Releases a soul from where someone fell; it rises on real time. */
    public void addSoul(float x, float y, float z, float realTime) {
        souls.add(new float[]{x, y, z, realTime});
    }
    private final ColorRGBA work = new ColorRGBA();
    /** Reused every frame: one village's homespun at a time. */
    private final ColorRGBA clothWork = new ColorRGBA();
    private final float[] vent = new float[3];

    public WorldSprites(Sprites sprites, AssetManager assets, Node parent) {
        this.sprites = sprites;
        this.batch = new FrameBatch(sprites, assets, parent, "world-sprites");
        this.corn = new FrameBatch(sprites, assets, parent, "corn-sprites", true).limp();
        this.fruitTrees = new FrameBatch(sprites, assets, parent, "orchard-sprites", true);
    }

    public void detach() {
        batch.detach();
    }

    // -------------------------------------------------------------- lookup

    public static Figure.Item itemOf(Settlement.Weapon w) {
        if (w == null) {
            return Figure.Item.NONE;
        }
        switch (w) {
            case BOW:
                return Figure.Item.BOW;
            case SPEAR:
                return Figure.Item.SPEAR;
            case SWORD:
            default:
                return Figure.Item.SWORD;
        }
    }

    /** A hunter hunts with what he has: bow, spear or sword, or else a knife. */
    public static Figure.Item huntingItem(Settlement.Weapon w) {
        return w == null ? Figure.Item.KNIFE : itemOf(w);
    }

    /** What the craftsman at a trade house works with: a knife for fish and hides, the axe for wood, iron too. */
    private static Figure.Item benchTool(Settlement s) {
        Settlement.House h = s.hall();
        if (h == null || h.trade == null) {
            return Figure.Item.NONE;
        }
        switch (h.trade) {
            case FARMING:
                return Figure.Item.FLAIL;
            case MINING:
                return Figure.Item.HAMMER;
            case FISHING:
            case HUNTING:
                return Figure.Item.KNIFE;
            case TIMBER:
            default:
                return Figure.Item.AXE;
        }
    }

    /** Whether he is drawn at work: some tools are only ever seen in use. */
    private static boolean atWork(Unit u) {
        return (u.shownAct == null ? u.act : u.shownAct) == Unit.Act.WORK;
    }

    /** What a farmer holds for what he is about. */
    private static Figure.Item farmTool(Settlement.Villager v) {
        switch (v.toil) {
            case Settlement.Villager.MOWING:
                return Figure.Item.SCYTHE;
            case Settlement.Villager.GATHERING:
                // Stooping, a hand to the ground.
                return Figure.Item.KNIFE;
            case Settlement.Villager.CHORES:
                return Figure.Item.AXE;
            default:
                return Figure.Item.HOE;
        }
    }

    public static Figure.Item toolOf(Settlement.Job job) {
        switch (job) {
            case FARMER:
                return Figure.Item.HOE;
            case LUMBERJACK:
                return Figure.Item.AXE;
            case HUNTER:
                return Figure.Item.BOW;
            case SHEPHERD:
                return Figure.Item.CROOK;
            case FISHER:
            default:
                return Figure.Item.ROD;
        }
    }

    /** A merchant from beyond the region dresses like nobody in it: a dyed madder red. */
    public static final ColorRGBA PEDLAR_CLOTH = new ColorRGBA(0.62f, 0.22f, 0.18f, 1f);

    /** Every other villager is of the other look; under arms, or with work done by few, he is not told apart (Sprites). */
    private static Figure.Body lookOf(Settlement.Villager v) {
        boolean other = (v.variant & 1) == 1 && !v.militia;
        return v.female ? other ? Figure.Body.MAID : Figure.Body.WOMAN : other ? Figure.Body.NEIGHBOUR : Figure.Body.MAN;
    }

    private static final Figure.Body[] FOLK = {Figure.Body.MAN, Figure.Body.WOMAN, Figure.Body.NEIGHBOUR, Figure.Body.MAID};

    /** The frame a unit shows right now. */
    public Frame frameOf(Unit u) {
        if (u instanceof Warband.Captain && ((Warband.Captain) u).mounted()) {
            return riding(u, ((Warband.Captain) u).mount);
        }
        if (u instanceof Warband.Captain && u.alive() && ((Warband.Captain) u).mount != null) {
            com.crownandblade.world.Mounts.Mount m = ((Warband.Captain) u).mount;
            if (m.footX != 0f || m.footZ != 0f) {
                // Just off his horse: the last steps to where he is going.
                return sprites.figure(Figure.Body.CAPTAIN, Figure.Item.SWORD).frame(Figure.Anim.WALK,
                        Unit.direction(-m.footX, -m.footZ), m.steps * Unit.FRAMES_PER_UNIT);
            }
        }
        Figure.Body body;
        Figure.Item item;
        if (u instanceof Settlement.Villager) {
            Settlement.Villager v = (Settlement.Villager) u;
            body = lookOf(v);
            item = v.militia ? itemOf(v.weapon)
                    // Empty-handed: his load is in the cart.
                    : v.cart != null ? Figure.Item.NONE
                    : v.crafting && v.working && atWork(v) ? benchTool(v.home)
                    // Stooping for apples, then home with a basket.
                    : v.picking ? v.working ? Figure.Item.KNIFE : Figure.Item.HOE
                    : v.act == Unit.Act.CARRY && !v.carrying ? Figure.Item.HOE
                    : v.job == Settlement.Job.FARMER && v.working && atWork(v) ? farmTool(v)
                    : v.job == Settlement.Job.HUNTER ? huntingItem(v.weapon) : toolOf(v.job);
            if (v.female && (item == Figure.Item.SPEAR || item == Figure.Item.SWORD)) {
                item = Figure.Item.KNIFE;
            }
        } else if (u instanceof com.crownandblade.world.Pedlars.Pedlar) {
            // A pedlar: a man with a belt knife and a bundle on his back.
            body = Figure.Body.MAN;
            item = Figure.Item.KNIFE;
        } else if (u instanceof Warband.Captain) {
            body = Figure.Body.CAPTAIN;
            item = Figure.Item.SWORD;
        } else {
            // A man issued a wool cloak wears it.
            body = u instanceof Warband.Soldier && ((Warband.Soldier) u).cloak
                    ? Figure.Body.CLOAKED : Figure.Body.SOLDIER;
            item = itemOf(u.weapon);
        }
        Sprites.FigureSheet sheet = sprites.figure(body, item);
        if (u.showsReaction()) {
            Figure.Anim how = u.reaction == Unit.PARRY ? Figure.Anim.PARRY
                    : u.taken == 1 && sheet.has(Figure.Anim.BENT) ? Figure.Anim.BENT
                    : u.taken == 2 && sheet.has(Figure.Anim.LURCH) ? Figure.Anim.LURCH : Figure.Anim.HIT;
            if (sheet.has(how)) {
                return sheet.frame(how, Unit.heading(u.turned, u.facing), 7.99f * (1f - u.reacting));
            }
        }
        Unit.Act act = u.shownAct == null ? u.act : u.shownAct;
        if (u.sunkKnown && u.sunk > 0f && u.sunk < 1f && u.alive() && sheet.has(Figure.Anim.RISE)) {
            return sheet.frame(Figure.Anim.RISE, Unit.heading(u.turned, u.facing), (1f - u.sunk) * 8.99f);
        }
        if (act == Unit.Act.SIT && u instanceof Warband.Soldier) {
            Figure.Anim how = resting((Warband.Soldier) u);
            if (how != null) {
                // His weapon is with the others, stacked. No two keep time.
                int k = ((Warband.Soldier) u).rank & 63;
                return sprites.figure(body, Figure.Item.NONE).frame(how, Unit.heading(u.turned, u.facing),
                        lastRealTime * (how == Figure.Anim.SLEEP ? 1.1f : how == Figure.Anim.EAT ? 2.1f : 2.7f) + k * 2.63f);
            }
        }
        if (act == Unit.Act.DEATH && u.unhorsed && sheet.has(Figure.Anim.TUMBLE_LEFT)) {
            boolean left = u.onSide == 0 ? (System.identityHashCode(u) & 16) == 0 : u.onSide == 1;
            return sheet.frame(left ? Figure.Anim.TUMBLE_LEFT : Figure.Anim.TUMBLE_RIGHT, Unit.heading(u.turned, u.facing), u.animTime);
        }
        if (act == Unit.Act.DEATH && u.onSide != 0 && sheet.has(Figure.Anim.DEATH_LEFT)) {
            return sheet.frame(u.onSide == 1 ? Figure.Anim.DEATH_LEFT : Figure.Anim.DEATH_RIGHT,
                    Unit.heading(u.turned, u.facing), u.animTime);
        }
        if (act == Unit.Act.DEATH && u.onBack) {
            return sheet.frame(Figure.Anim.DEATH_BACK, Unit.heading(u.turned, u.facing), u.animTime);
        }
        if (u.ready > 0f && u.ready < 1f && sheet.has(Figure.Anim.READY)
                && (act == Unit.Act.IDLE || act == Unit.Act.ATTACK && Math.abs(u.sinceBlow()) > 1.6f)) {
            return sheet.frame(Figure.Anim.READY, Unit.heading(u.turned, u.facing), u.ready * 3.99f);
        }
        if (act == Unit.Act.ATTACK && sheet.has(Figure.Anim.FLOW)) {
            float k = u.flowing();
            if (k >= 0f) {
                return sheet.frame(u.flowsBack() ? Figure.Anim.FLOW_BACK : Figure.Anim.FLOW,
                        Unit.heading(u.turned, u.facing), Math.min(5.99f, k * 6f));
            }
        }
        if (act == Unit.Act.ATTACK && u.otherBlow() && sheet.has(Figure.Anim.ATTACK2)) {
            return sheet.frame(Figure.Anim.ATTACK2, Unit.heading(u.turned, u.facing), u.shownTime);
        }
        if (u instanceof Settlement.Villager && u.alive()) {
            Frame f = atHisWork((Settlement.Villager) u, sheet, body, act);
            if (f != null) {
                return f;
            }
        }
        if (act == Unit.Act.IDLE && u.alive()) {
            Frame f = stirring(sheet, System.identityHashCode(u), u.stood, Unit.heading(u.turned, u.facing));
            if (f != null) {
                return f;
            }
        }
        return sheet.frame(ANIM[act.ordinal()],
                Unit.finely(u.turned, u.facing), u.shownAct == null ? u.animTime : u.shownTime);
    }

    /** Seconds the gestures of someone standing about take; those against the cold, to get to and for a round of them. */
    private static final float EASES = 2.4f, FIDDLES = 2.5f, HUDDLES = 0.35f, STAMPS = 0.95f;
    /** Seconds after the last blow struck in sight before anybody stands at ease. */
    private static final float WARY = 8f;
    /** The clock of all this, which stands when the game does; and when on it the last blow was struck. */
    private float idleClock = 60f, lastBlow = -99f;

    /**
     * What someone standing about does now and then, or null while he merely
     * stands. Time is cut into spells, no two people's alike, and a die thrown
     * for each; a gesture is only begun by one who stood there before the
     * spell did, so nobody drops into the middle of one.
     */
    private Frame stirring(Sprites.FigureSheet sheet, int who, float stood, int dir) {
        if (stood < 0f || !sheet.has(Figure.Anim.EASE) || idleClock - lastBlow < WARY) {
            return null;
        }
        int seed = who * 0x9E3779B1;
        seed ^= seed >>> 15;
        float len = 5.6f + (seed & 15) * 0.16f, clock = idleClock + (seed >>> 4 & 255) * 0.1f;
        int spell = (int) (clock / len);
        float into = clock - spell * len;
        if (idleClock - stood < into + 0.7f) {
            return null;
        }
        int dice = (seed ^ spell * 0x85EBCA77) * 0xC2B2AE3D;
        dice = (dice >>> 17) % 100;
        boolean cold = season == com.crownandblade.core.GameClock.Season.WINTER || snowFalls > 0.1f;
        if (cold && dice >= 60) {
            float rounds = 3f * STAMPS;
            if (into < HUDDLES) {
                return sheet.frame(Figure.Anim.COLD, dir, into / HUDDLES * 6f);
            }
            if (into < HUDDLES + rounds) {
                return sheet.frame(Figure.Anim.COLD, dir, 6f + (into - HUDDLES) / STAMPS % 1f * 12f);
            }
            float left = 1f - (into - HUDDLES - rounds) / HUDDLES;
            return left > 0f ? sheet.frame(Figure.Anim.COLD, dir, left * 5.99f) : null;
        }
        if (dice < 24) {
            return into < EASES ? sheet.frame(Figure.Anim.EASE, dir, into / EASES * Figure.Anim.EASE.cycle) : null;
        }
        return dice < 38 && into < FIDDLES ? sheet.frame(Figure.Anim.FIDDLE, dir, into / FIDDLES * Figure.Anim.FIDDLE.cycle) : null;
    }

    /** Seconds to get a load up or down, and to lay a tool by. */
    private static final float HOIST = 0.75f, LAY = 0.22f;
    /** Ticks of the first stroke spent taking the tool up. */
    private static final float TAKES = (float) Figure.JOINS * 8f;

    /** What lies between a villager's walking, working and carrying, or null when he is in the middle of one. */
    private Frame atHisWork(Settlement.Villager v, Sprites.FigureSheet sheet, Figure.Body body, Unit.Act act) {
        int dir = Unit.heading(v.turned, v.facing);
        if (v.hoist > 0f) {
            // An orchard picker goes home as a farmer does, with a sack.
            Figure.Item with = v.picking ? Figure.Item.HOE : v.job == Settlement.Job.HUNTER
                    ? v.weapon == Settlement.Weapon.BOW ? Figure.Item.BOW : Figure.Item.KNIFE : toolOf(v.job);
            Sprites.FigureSheet up = sprites.figure(body, with);
            if (up.has(Figure.Anim.LIFT)) {
                float k = v.hoistUp ? 1f - v.hoist : v.hoist;
                return up.frame(Figure.Anim.LIFT, dir, Math.min(0.999f, k) * Figure.Anim.LIFT.cycle);
            }
        }
        if (v.laying > 0f && act == Unit.Act.IDLE && sheet.has(Figure.Anim.TAKE)) {
            return sheet.frame(Figure.Anim.TAKE, dir, 6f + 3.99f * (1f - v.laying));
        }
        if (v.watch > 0f && v.working && v.job == Settlement.Job.SHEPHERD && act == Unit.Act.IDLE && !v.militia && v.alive()
                && sheet.has(Figure.Anim.LEAN)) {
            return watching(v, sheet, dir);
        }
        if (act != Unit.Act.WORK || v.prey != null || v.hasBoat || v.militia || !sheet.has(Figure.Anim.TAKE)) {
            return null;
        }
        float at = v.shownTime;
        if (at < TAKES) {
            return sheet.frame(Figure.Anim.TAKE, dir, at / TAKES * 5.99f);
        }
        switch (v.stroke(at)) {
            case Unit.BREATHER:
                // Called away from it, he goes straight to laying the tool by.
                return v.act != Unit.Act.WORK ? sheet.frame(Figure.Anim.TAKE, dir, 7f)
                        : sheet.frame(Figure.Anim.PAUSE, dir, v.breather(at));
            case Unit.OTHER:
                return sheet.has(Figure.Anim.WORK2) ? sheet.frame(Figure.Anim.WORK2, dir, at) : null;
            default:
                return null;
        }
    }

    /** A shepherd by his flock: on his crook, whistling up the dog, or sitting with his pipe; and on his feet again in time. */
    private static Frame watching(Settlement.Villager v, Sprites.FigureSheet sheet, int dir) {
        float at = v.watch, left = v.watchLeft();
        if (v.pastime == Settlement.Villager.PIPES) {
            if (at < 9f) {
                return sheet.frame(Figure.Anim.RISE, dir, 8.99f - at);
            }
            if (left < 9f) {
                return left <= 0f ? sheet.frame(Figure.Anim.IDLE, dir, 0f) : sheet.frame(Figure.Anim.RISE, dir, 8.99f - left);
            }
            float in = Math.min(at - 9f, left - 9f);
            return in < 3f ? sheet.frame(Figure.Anim.PIPE_UP, dir, in) : sheet.frame(Figure.Anim.PIPING, dir, at - 12f);
        }
        if (left <= 0f) {
            return sheet.frame(Figure.Anim.IDLE, dir, 0f);
        }
        float in = Math.min(at, left);
        if (in < 3f) {
            return sheet.frame(Figure.Anim.LEAN_IN, dir, in);
        }
        float since = at - Settlement.Villager.WHISTLE_AT;
        if (v.pastime == Settlement.Villager.WHISTLES && since >= 0f && since < Figure.Anim.WHISTLE.cycle) {
            return sheet.frame(Figure.Anim.WHISTLE, dir, since);
        }
        return sheet.frame(Figure.Anim.LEAN, dir, since);
    }

    /** A fisher at work in his boat: with the rod, or drawing a net, and a drink before he changes about. */
    private static Frame fishing(Settlement.Villager v, Sprites.FigureSheet sheet) {
        int dir = v.facing;
        float at = v.animTime;
        int way = v.stroke(at);
        if (way == Unit.BREATHER) {
            float b = v.breather(at);
            if (b < 5f) {
                return sheet.frame(v.stroke(at - b - 1f) == Unit.OTHER ? Figure.Anim.LET_GO : Figure.Anim.STOW, dir, b);
            }
            return b < 19f ? sheet.frame(Figure.Anim.SWIG, dir, b - 5f)
                    : sheet.frame(v.stroke(at - b + 25f) == Unit.OTHER ? Figure.Anim.LET_GO : Figure.Anim.STOW, dir, Math.max(0f, 23.99f - b));
        }
        if (at < 8f) {
            return sheet.frame(way == Unit.OTHER ? Figure.Anim.LET_GO : Figure.Anim.STOW, dir, 4.99f - at * 0.623f);
        }
        if (way == Unit.OTHER) {
            return sheet.frame(Figure.Anim.HAUL, dir, at);
        }
        // A whole number of casts, so that it is over when he lays the rod down.
        float start = v.runStart(at), from = Math.max(8f, start), runs = start + v.runLength(at) - from, casts = Math.max(1, Math.round(runs / 24f));
        return sheet.frame(Figure.Anim.ANGLE, dir, (at - from) / runs * casts * Figure.Anim.ANGLE.cycle + 4f);
    }

    /** Watches for a load taken up or set down, and holds him where he stoops for it; {@code out} is where he is drawn. */
    private void loads(Settlement.Villager v, float[] out) {
        boolean fresh = lastRealTime - v.drawnAt < 0.5f;
        v.drawnAt = lastRealTime;
        boolean laden = v.carrying && !v.hasBoat && !v.militia && v.cart == null && v.tradeTo == null && v.fetching == null;
        // With the game run fast there is no time to be seen stooping.
        if (laden != v.laden && fresh && v.alive() && !v.hasBoat && !v.militia && v.cart == null && pace < 3f) {
            v.hoist = 1f;
            v.hoistUp = laden;
        }
        v.laden = laden;
        v.laying = Math.max(0f, v.laying - frameTime / LAY);
        if (!fresh || !v.alive() || v.militia || v.home.alarm > 0f || Math.hypot(v.holdX - v.x, v.holdZ - v.z) > 6.0) {
            v.hoist = 0f;
            v.holdX = v.x;
            v.holdZ = v.z;
            return;
        }
        if (v.hoist > 0f) {
            float was = v.hoist, low = v.hoistUp ? 0.54f : 0.46f;
            v.hoist = Math.max(0f, v.hoist - (halted ? 0f : frameTime * pace / HOIST));
            if (was > low && v.hoist <= low) {
                // The load leaves the ground, or comes to it, with his back at its lowest.
                hear(v.job == Settlement.Job.LUMBERJACK ? Sfx.Cue.LOGS : Sfx.Cue.SACK, v.x, v.z, v.hoistUp ? 0.4f : 1f);
            }
        } else {
            // On his way already: he makes up the ground at a brisk step.
            float dx = v.x - v.holdX, dz = v.z - v.holdZ, d = (float) Math.sqrt(dx * dx + dz * dz);
            float left = Math.max(0f, d - (halted ? 0f : frameTime * pace * Math.max(1.2f, d * 1.3f)));
            v.holdX = d < 1e-4f ? v.x : v.x - dx / d * left;
            v.holdZ = d < 1e-4f ? v.z : v.z - dz / d * left;
        }
        out[0] = v.holdX;
        out[1] = v.holdZ;
    }

    private final float[] drawnSpot = new float[2];

    /** A lord in the saddle: his blows as on foot, his legs the horse's. */
    private Frame riding(Unit u, com.crownandblade.world.Mounts.Mount m) {
        if (m.climb < 1f) {
            return sprites.rider(Animals.Ride.MOUNT, Unit.heading(m.turned, m.facing),
                    m.climb * (Animals.Ride.MOUNT.cycle - 0.01f), m.coat);
        }
        int dir = Unit.finely(u.turned, u.facing);
        if (u.showsReaction()) {
            return sprites.rider(u.reaction == Unit.PARRY ? Animals.Ride.PARRY : u.taken == 1 ? Animals.Ride.BENT
                    : u.taken == 2 ? Animals.Ride.LURCH : Animals.Ride.HIT, dir, 7.99f * (1f - u.reacting), m.coat);
        }
        Unit.Act act = u.shownAct == null ? u.act : u.shownAct;
        if (u.ready > 0f && u.ready < 1f && (act == Unit.Act.IDLE || act == Unit.Act.ATTACK && Math.abs(u.sinceBlow()) > 1.6f)) {
            return sprites.rider(Animals.Ride.READY, dir, u.ready * 2.99f, m.coat);
        }
        if (act == Unit.Act.ATTACK) {
            float k = u.flowing();
            return k >= 0f ? sprites.rider(u.flowsBack() ? Animals.Ride.FLOW_BACK : Animals.Ride.FLOW, dir, Math.min(5.99f, k * 6f), m.coat)
                    : sprites.rider(u.otherBlow() ? Animals.Ride.CUT_NEAR : Animals.Ride.CUT, dir,
                    u.shownAct == null ? u.animTime : u.shownTime, m.coat);
        }
        if (m.rearing > 0f) {
            return sprites.rider(Animals.Ride.REAR, dir, (1f - m.rearing) * 17.99f, m.coat);
        }
        switch (m.posture.show) {
            case WALK:
                return sprites.rider(Animals.Ride.TROT, dir, m.posture.at, m.coat);
            case RUN:
                return sprites.rider(Animals.Ride.CANTER, dir, m.posture.at, m.coat);
            case IDLE:
                return sprites.rider(Animals.Ride.STAND, dir, m.posture.at, m.coat);
            default:
                return sprites.rider(Animals.Ride.STAND, dir, 0f, m.coat);
        }
    }

    private com.crownandblade.world.Carts carts;

    public void setCarts(com.crownandblade.world.Carts carts) {
        this.carts = carts;
    }

    /** Traders' carts and mules, sized as they are drawn here. */
    public static com.crownandblade.world.Carts newCarts() {
        return new com.crownandblade.world.Carts((float) Structures.CART_SHAFTS * MULE_SCALE,
                Animals.ticks(Animals.Beast.MULE, false, MULE_SCALE), WHEEL_ROUND);
    }

    /** The way someone facing so looks, over level ground: {x, z}, of length one. */
    public static float[] ahead(int facing) {
        com.crownandblade.render.bake.V f = com.crownandblade.render.bake.View.facing(facing);
        return new float[]{(float) f.x, (float) f.z};
    }

    private void carts(BattleMap map) {
        if (carts == null) {
            return;
        }
        for (com.crownandblade.world.Carts.Cart c : carts.all()) {
            if (c.seen <= 0f || !seen(c.x, c.z, 5f)) {
                continue;
            }
            boolean rolls = c.moving();
            c.turned = c.course.turn(c.turned, c.facing, c.x, c.z, rolls, frameTime * 0.5f);
            c.muleTurned = c.muleCourse.turn(c.muleTurned, c.muleFacing, c.muleX, c.muleZ, rolls, frameTime * 0.5f);
            if (wagons != null) {
                if (c.seen > 0.35f) {
                    wagons.show(c, c.load, c.x, c.z, c.muleX - c.x, c.muleZ - c.z, c.rolled, false);
                }
            } else {
                batch.add(sprites.cart(c.load, Unit.finely(c.turned, c.facing), c.rolled / WHEEL_ROUND * 6f),
                    c.x, map.elevationAt(c.x, c.z), c.z, MULE_SCALE,
                    Sprites.SCENERY.r, Sprites.SCENERY.g, Sprites.SCENERY.b, c.seen, LIFT_FIGURE);
            }
            batch.add(sprites.draught(animOf(c.posture), Unit.finely(c.muleTurned, c.muleFacing), c.posture.at),
                    c.muleX, map.elevationAt(c.muleX, c.muleZ), c.muleZ, MULE_SCALE, 1f, 1f, 1f, c.seen, wagons != null ? ABOARD : LIFT_FIGURE);
        }
    }

    private com.crownandblade.world.Mounts mounts;

    /** Ticks of a lord's horse's leg cycle to a unit of ground. */
    public static float horseTicks(boolean canter) {
        return Animals.ticks(Animals.Beast.HORSE, canter, FIGURE_SCALE);
    }

    /** How far to the left of his horse a lord stands to mount, in world units. */
    public static float mountSide() {
        return (float) Animals.Ride.SIDE * FIGURE_SCALE;
    }

    public void setMounts(com.crownandblade.world.Mounts mounts) {
        this.mounts = mounts;
    }

    /** Lords' horses with nobody on them: by the camp fire, or running from a lost fight. */
    private void horses(BattleMap map) {
        if (mounts == null) {
            return;
        }
        for (com.crownandblade.world.Mounts.Mount m : mounts.all()) {
            if (m.ridden || m.gone || m.fade <= 0f || !seen(m.x, m.z, 4f)) {
                continue;
            }
            m.turned = m.course.turn(m.turned, m.facing, m.x, m.z, m.moving, frameTime);
            ColorRGBA c = m.faction.colour();
            batch.add(sprites.horse(animOf(m.posture), Unit.finely(m.turned, m.facing), m.posture.at, m.coat),
                    m.x, map.elevationAt(m.x, m.z), m.z, FIGURE_SCALE, c.r, c.g, c.b, m.fade, LIFT_FIGURE);
        }
    }

    public Frame treeFrame(com.crownandblade.world.Vegetation.Plant p,
                           com.crownandblade.core.GameClock.Season season) {
        return sprites.tree(SPECIES[p.species.ordinal()], VegetationMesh.stateOf(p, season), p.variant);
    }

    /** 0 calm .. 1 a gale; bends the chimney smoke over. */
    private float wind = 0.2f;
    private Wind air = new Wind(0L);
    private float rain;
    /** How much the hearths are burning: thick in winter, a wisp in summer. */
    private float hearth = 0.6f;

    /** @param rain how hard it rains, 0..1 */
    public void setAir(Wind air, float rain, float hearth) {
        this.air = air;
        this.wind = air.strength();
        this.rain = rain;
        this.hearth = hearth;
        if (smoke != null) {
            smoke.setAir(air, rain);
        }
    }

    /** Soft smoke drawn as blended puffs; null draws none. */
    private Smoke smoke;

    /** Firelight pools on the ground; null draws none. */
    private Glow glow;

    public void setGlow(Glow glow) {
        this.glow = glow;
    }

    private Flames flames;

    /** Where fire is drawn; without it the old baked fire sprites are used. */
    public void setFlames(Flames flames) {
        this.flames = flames;
    }

    /**
     * A fire of a few tongues round (x, z): the middle ones tallest, each on
     * its own seed so they lick out of step.
     */
    private void fire(float x, float y, float z, int tongues, float width, float height, float spread,
                      float heat, float lift, int seed) {
        for (int k = 0; k < tongues; k++) {
            double a = seed * 0.37 + k * 2.39996;
            float r = tongues == 1 ? 0f : spread * (0.35f + 0.65f * ((k * 0.618f) % 1f));
            float tall = 0.75f + 0.25f * (float) Math.cos(k * 1.3 + seed);
            flames.tongue(x + (float) Math.cos(a) * r, y, z + (float) Math.sin(a) * r * 0.8f,
                    width * (0.8f + 0.2f * tall), height * tall, (seed * 0.131f + k * 0.271f) % 1f, heat, lift);
        }
    }

    private final Bazaar bazaar = new Bazaar();

    /** Sellers behind the stalls and whoever has come to buy; nobody in the dark or in a downpour. */
    /** Whether anybody stands behind the stalls at this hour. */
    private boolean trades() {
        return 1.6f - night * 3f > 0.05f;
    }

    private void stallFolk(Bazaar.Crowd c, int most, ColorRGBA dress, BattleMap map, float realTime) {
        ColorRGBA cloth = dress.clone();
        float there = Math.max(0f, Math.min(1f, 1.6f - night * 3f));
        bazaar.update(c, frameTime, there < 0.6f || rain > 0.6f ? 0 : most, map);
        for (int k = 0; k < c.stalls.length && there > 0f; k++) {
            Bazaar.Stall s = c.stalls[k];
            Sprites.FigureSheet sheet = sprites.figure(k == 0 ? Figure.Body.WOMAN : Figure.Body.MAN, Figure.Item.NONE);
            batch.add(sheet.frame(s.served > 0 ? Figure.Anim.OFFER : Figure.Anim.IDLE, Unit.direction(1f, 0f),
                            s.served > 0 ? realTime * 2.6f + k * 3f : realTime * 1.6f + k * 1.3f),
                    s.sellerX, map.elevationAt(s.sellerX, s.sellerZ), s.sellerZ, FIGURE_SCALE,
                    fade(tint(cloth, k * 3 + 1), there), LIFT_FIGURE);
        }
        for (Bazaar.Buyer b : c.buyers) {
            if (b.seen <= 0f) {
                continue;
            }
            b.turned = b.course.turn(b.turned, b.facing, b.x, b.z, b.walking, frameTime);
            int dir = Unit.finely(b.turned, b.facing);
            Figure.Body body = b.female ? Figure.Body.WOMAN : Figure.Body.MAN;
            Frame f = b.walking
                    // Home with a full basket, if they agreed on the price.
                    ? sprites.figure(body, b.bought ? Figure.Item.HOE : Figure.Item.NONE)
                            .frame(b.bought ? Figure.Anim.CARRY : Figure.Anim.WALK, dir, b.walked * Unit.FRAMES_PER_UNIT)
                    : sprites.figure(body, Figure.Item.NONE).frame(((int) (b.wait / 3.1f) & 1) == 0 ? Figure.Anim.IDLE
                            : Figure.Anim.OFFER, dir, realTime * 2.2f + b.look);
            batch.add(f, b.x, map.elevationAt(b.x, b.z), b.z, FIGURE_SCALE, fade(tint(cloth, b.look), b.seen), LIFT_FIGURE);
        }
    }

    /** Strokes of a saw since the last call: {x, z}. */
    private final List<float[]> strokes = new java.util.ArrayList<>();

    public List<float[]> drainStrokes() {
        if (strokes.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<float[]> out = new java.util.ArrayList<>(strokes);
        strokes.clear();
        return out;
    }

    /** How much of a craftsman's helper is there, 0..1, and how long he has been at it. */
    private final java.util.Map<Settlement, float[]> helpers = new java.util.IdentityHashMap<>();
    private final float[] aside = new float[3];

    /**
     * While someone works at the trade house he has a hand with him: a man
     * sawing logs, one at the smith's bellows, an old fisher mending a net,
     * a woman gathering up behind the flail.
     */
    private void helper(Settlement s, Settlement.House h, BattleMap map, float realTime, float seed) {
        float[] k = helpers.computeIfAbsent(s, x -> new float[3]);
        if (h.trade == Settlement.Craft.MINING) {
            quench(s, h, k);
        }
        boolean on = s.craftsman() != null && h.trade != Settlement.Craft.HUNTING;
        k[0] = Math.max(0f, Math.min(1f, k[0] + (on ? frameTime : -frameTime) * 0.9f));
        if (k[0] <= 0f) {
            return;
        }
        double[] at;
        double[] look;
        Figure.Body body = Figure.Body.MAN;
        Figure.Item item = Figure.Item.NONE;
        Figure.Anim anim;
        float time, before = k[1];
        k[1] += frameTime;
        switch (h.trade) {
            case TIMBER:
                at = SAW_AT;
                look = SAW_LOOK;
                anim = Figure.Anim.SAW;
                time = k[1] * 8.5f;
                break;
            case MINING:
                at = PUMP_AT;
                look = PUMP_LOOK;
                anim = Figure.Anim.PUMP;
                // In time with the fire: see atWork.
                time = (realTime * 2.4f + seed * 6f) / 6.2832f * 8f;
                break;
            case FISHING:
                at = MEND_AT;
                look = MEND_LOOK;
                anim = Figure.Anim.MEND;
                time = k[1] * 3.4f;
                break;
            default:
                at = GLEAN_AT;
                look = GLEAN_LOOK;
                body = Figure.Body.WOMAN;
                item = Figure.Item.KNIFE;
                anim = Figure.Anim.WORK;
                time = k[1] * 4.5f;
                break;
        }
        place(s, h, look, aside);
        int dir = Unit.direction(aside[0], aside[2]);
        place(s, h, at, aside);
        float x = h.x + aside[0], z = h.z + aside[2];
        if (map.isWater(Math.round(x), Math.round(z))) {
            return;
        }
        if (anim == Figure.Anim.SAW && Math.floor(before * 8.5f / 8f) != Math.floor(time / 8f)) {
            strokes.add(new float[]{x, z});
        }
        batch.add(sprites.figure(body, item).frame(anim, dir, time), x, map.elevationAt(x, z), z, FIGURE_SCALE,
                fade(tint(villagerCloth(s.owner), s.id + 2), k[0]), LIFT_FIGURE);
    }

    /** The smith stops hammering and puts the iron in the tub. */
    private void quench(Settlement s, Settlement.House h, float[] k) {
        Settlement.Villager smith = s.craftsman();
        float into = smith != null && smith.shownAct == Unit.Act.WORK && smith.stroke(smith.shownTime) == Unit.BREATHER
                ? smith.breather(smith.shownTime) : 0f;
        if (k[2] < QUENCHES && into >= QUENCHES && into < QUENCHES + 4f) {
            place(s, h, solid(h) ? Workshops.TUB : TUB, aside);
            steams.add(new float[]{h.x + aside[0], aside[1], h.z + aside[2]});
        }
        k[2] = into;
    }

    /** Ticks into his breather, and where the tub is. */
    private static final float QUENCHES = 7f;
    private static final double[] TUB = {0.3, 0.55, 2.42};

    /** Where the helpers stand and which way they look, in the house's own axes: across, up, out to the front. */
    private static final double[] SAW_AT = {-0.7, 0, 3.7}, SAW_LOOK = {1, 0, 0},
            PUMP_AT = {3.4, 0, 1.7}, PUMP_LOOK = {-1, 0, 0},
            MEND_AT = {-2.2, 0, 3.0}, MEND_LOOK = {0.5, 0, 1},
            GLEAN_AT = {-2.9, 0, 3.4}, GLEAN_LOOK = {1, 0, -0.4};

    /** Marker posts at the fords, as {x, z}; worked out once a map. */
    private List<float[]> posts;
    private BattleMap postsOf;

    /**
     * A pair of whitewashed posts on either bank shows where a river can be
     * waded, so a ford is found by looking and not only on the minimap.
     */
    private void fordPosts(BattleMap map) {
        if (postsOf != map) {
            postsOf = map;
            posts = new java.util.ArrayList<>();
            for (float[] f : map.allFords()) {
                float[] flow = map.riverTangent(f[0], f[1]);
                for (int bank = -1; bank <= 1 && flow != null; bank += 2) {
                    float[] at = com.crownandblade.world.Crossings.bank(map, f,
                            f[0] - flow[1] * bank * 10f, f[1] + flow[0] * bank * 10f);
                    if (at == null) {
                        continue;
                    }
                    // At the water's edge, one to either side of the way down.
                    float ex = at[0] + (f[0] - at[0]) * 0.3f, ez = at[1] + (f[1] - at[1]) * 0.3f;
                    for (int side = -1; side <= 1; side += 2) {
                        float px = ex + flow[0] * side * 2.6f, pz = ez + flow[1] * side * 2.6f;
                        if (Unit.passable(map, px, pz, false)) {
                            posts.add(new float[]{px, pz});
                        }
                    }
                }
            }
        }
        for (float[] p : posts) {
            if (seen(p[0], p[1], 3f)) {
                batch.add(sprites.fordPost(), p[0], map.elevationAt(p[0], p[1]), p[1], 1f, Sprites.SCENERY,
                        LIFT_HOUSE * 0.5f);
            }
        }
    }

    /** A pyre ablaze on its hill: tall enough, and smoking enough, to be read from the next one. */
    private void beaconFire(com.crownandblade.world.Landmarks.Site l, float ground, float realTime) {
        // It catches quickly and dies down over its last quarter day.
        float up = Math.min(1f, Math.min((com.crownandblade.world.Beacons.BURN_DAYS - l.lit) * 12f + 0.15f,
                l.lit * 4f + 0.1f));
        float seed = (l.x * 0.05f) % 1f;
        if (flames != null) {
            fire(l.x, ground + 0.3f, l.z, 11, 1.9f, 6.2f * up, 1.05f, up, LIFT_HOUSE + 0.6f, (int) (l.x * 7));
            flames.embers(l.x, ground + 2f, l.z, (int) (26 * up), 0.7f, 5f, seed, realTime);
            flames.hotAir(l.x, ground + 4.6f, l.z, 3.2f, up);
        } else {
            batch.add(sprites.fire((int) (air.flap() * 1.2f)), l.x, ground + 0.3f, l.z, 1.8f, ColorRGBA.White, LIFT_HOUSE + 0.3f);
        }
        if (glow != null) {
            glow.pool(l.x, ground, l.z, 13f, 0.65f * up, realTime, seed);
        }
        if (smoke != null) {
            smoke.column(l.x, ground + 5.2f, l.z, 1.4f, seed, 16, 2.0f, 0.62f * up, 0.34f, 0.8f);
        }
    }

    public void setSmoke(Smoke smoke) {
        this.smoke = smoke;
        smoke.setAir(air, rain);
    }

    public Frame landmarkFrame(com.crownandblade.world.Landmarks.Site site) {
        if (site.kind == com.crownandblade.world.Landmarks.Kind.BEACON) {
            return sprites.beacon(site.work >= 1f ? 2 : site.work > 0.1f ? 1 : 0);
        }
        return site.fortified() ? sprites.fort() : sprites.landmark(site.kind);
    }

    public Frame houseFrame(Settlement s, Settlement.House h) {
        int orientation = Unit.direction(s.x - h.x, s.z - h.z);
        if (h.kind == Settlement.HouseKind.HALL && h.trade != null) {
            return sprites.hall(h.trade.ordinal(), orientation, h.ruined);
        }
        return sprites.house(KINDS[h.kind.ordinal()], s.style == null ? 0 : s.style.ordinal(), h.variant, orientation, h.ruined);
    }

    public Frame frameOf(Fauna.Sheep s) {
        int dir = Unit.finely(s.turned, s.facing);
        Animals.Anim anim = s.posture == null ? Animals.Anim.IDLE : animOf(s.posture);
        float at = s.posture == null ? 0f : s.posture.at;
        if (s.roar > 0f && s.stag()) {
            return sprites.roar(dir, 1f - s.roar / com.crownandblade.audio.BeastSounds.ROAR);
        }
        return s.wolf ? sprites.wolf(anim, dir, at) : s.deer ? sprites.deer(anim, dir, at, s.stag())
                : sprites.sheep(anim, dir, at);
    }

    private static Animals.Anim animOf(Posture p) {
        switch (p.show) {
            case WALK:
                return Animals.Anim.WALK;
            case RUN:
                return Animals.Anim.RUN;
            case GRAZE:
                return Animals.Anim.GRAZE;
            case DOWN:
                return Animals.Anim.DOWN;
            case LIE:
                return Animals.Anim.LIE;
            case SHAKE:
                return Animals.Anim.SHAKE;
            case HABIT:
                return Animals.Anim.HABIT;
            default:
                return Animals.Anim.IDLE;
        }
    }

    /** Share of its time on its feet that each kind has its head down. */
    private static final float SHEEP_FEEDS = 0.75f, DEER_FEEDS = 0.5f, WOLF_SNIFFS = 0.25f, MULE_FEEDS = 0.6f;
    /** A dog stands as high as a man's knee. */
    private static final float DOG_SCALE = 1.2f, MULE_SCALE = FIGURE_SCALE * 1.1f;
    /** Ground covered in one turn of a cart's wheel. */
    private static final float WHEEL_ROUND = (float) (2 * Math.PI * Structures.CART_WHEEL) * MULE_SCALE;
    private static final ColorRGBA[] COATS = {new ColorRGBA(0.16f, 0.15f, 0.16f, 1f), new ColorRGBA(0.44f, 0.27f, 0.15f, 1f),
        new ColorRGBA(0.62f, 0.46f, 0.27f, 1f), new ColorRGBA(0.40f, 0.40f, 0.42f, 1f)};
    private com.crownandblade.world.Dogs dogs;

    public void setDogs(com.crownandblade.world.Dogs dogs) {
        this.dogs = dogs;
    }

    private final List<float[]> shakes = new java.util.ArrayList<>();

    /** Where beasts have begun to shake the rain out of their coats since the last call: {x, z}. */
    public List<float[]> drainShakes() {
        List<float[]> out = new java.util.ArrayList<>(shakes);
        shakes.clear();
        return out;
    }

    private void shaken(Posture p, float x, float z) {
        p.wet = rain > 0.25f;
        if (p.shook() && p.wet && shakes.size() < 32) {
            shakes.add(new float[]{x, z});
        }
    }

    private Beasts solid;

    public void setBeasts(Beasts all) {
        solid = all;
    }

    /** One in a dozen is brown; of the rest one in five is a ram. */
    private static int fleece(int coat, boolean lamb) {
        return lamb ? Beasts.LAMB : coat > 54 ? Beasts.BROWN : coat > 43 ? Beasts.RAM : Beasts.SHEEP;
    }

    private static int beast(boolean wolf, boolean deer, boolean stag, boolean adult, int coat) {
        return wolf ? Beasts.WOLF : !deer ? fleece(coat, !adult) : stag ? Beasts.STAG : adult ? Beasts.HIND : Beasts.FAWN;
    }

    private void beasts(BattleMap map, Fauna fauna) {
        for (Fauna.Sheep s : fauna.sheep()) {
            float size = (s.adult() ? 1f : 0.68f) * ANIMAL_SCALE;
            s.turn(frameTime);
            if (s.posture == null) {
                s.posture = new Posture((int) (s.x * 7351f) ^ (int) (s.z * 5119f) ^ s.variant);
                s.drawn = s.walk;
            }
            Animals.Beast kind = s.wolf ? Animals.Beast.WOLF : s.deer ? Animals.Beast.DEER : Animals.Beast.SHEEP;
            boolean running = s.running();
            s.posture.update(frameTime, s.moving, running, (s.walk - s.drawn) * Animals.ticks(kind, running, size),
                    s.atRest() || night > 0.7f && !s.moving && !s.wolf && !s.hunted, s.wolf ? WOLF_SNIFFS : s.deer ? DEER_FEEDS : SHEEP_FEEDS);
            shaken(s.posture, s.x, s.z);
            s.posture.pace = s.wolf ? 0.5f : 1f;
            s.drawn = s.walk;
            if (solid != null) {
                if (!seen(s.x, s.z, 3f)) {
                    continue;
                }
                if (s.roar > 0f && s.stag()) {
                    solid.roar(1f - s.roar / com.crownandblade.audio.BeastSounds.ROAR, s.x, s.z, s.turned, s.facing, size);
                } else {
                    solid.show(beast(s.wolf, s.deer, s.stag(), s.adult(), s.coat), animOf(s.posture), s.posture.at, s.x, s.z, s.turned, s.facing, size, 0f);
                }
                continue;
            }
            batch.add(frameOf(s), s.x, map.elevationAt(s.x, s.z), s.z, size, ColorRGBA.White, LIFT_FIGURE * size);
        }
        if (dogs == null) {
            return;
        }
        for (com.crownandblade.world.Dogs.Dog d : dogs.all()) {
            if (!seen(d.x, d.z, 3f)) {
                d.drawn = d.walk;
                continue;
            }
            d.turned = d.course.turn(d.turned, d.facing, d.x, d.z, d.moving, frameTime);
            d.posture.update(frameTime, d.moving, d.running,
                    (d.walk - d.drawn) * Animals.ticks(Animals.Beast.DOG, d.running, DOG_SCALE), (d.resting || night > 0.7f) && !d.moving, 0.3f);
            shaken(d.posture, d.x, d.z);
            d.posture.pace = 2f;
            d.drawn = d.walk;
            if (solid != null) {
                if (d.seen > 0.5f) {
                    solid.show(Beasts.DOG + d.coat % COATS.length, animOf(d.posture), d.posture.at, d.x, d.z, d.turned, d.facing, DOG_SCALE, 0f);
                }
                continue;
            }
            ColorRGBA c = COATS[d.coat % COATS.length];
            batch.add(sprites.dog(animOf(d.posture), Unit.finely(d.turned, d.facing), d.posture.at),
                    d.x, map.elevationAt(d.x, d.z), d.z, DOG_SCALE, c.r, c.g, c.b, d.seen, LIFT_FIGURE * DOG_SCALE);
        }
    }

    private static final com.jme3.math.Vector4f[] NO_FIRES = new com.jme3.math.Vector4f[0];

    /** The fires that light what stands about them, for what is not a sprite; see Glow. */
    public com.jme3.math.Vector4f[] fires() {
        return glow == null ? NO_FIRES : glow.lights();
    }

    public int firesLit() {
        return glow == null ? 0 : glow.lit();
    }

    /** Bridges burning or smouldering: {x, z, seconds since lit}; kept by the battle screen. */
    public final List<float[]> burning = new java.util.ArrayList<>();

    // -------------------------------------------------------------- build

    public void update(BattleMap map, Settlements settlements, List<Warband> bands,
                       List<Unit> corpses, Fauna fauna, float realTime) {
        frameTime = Math.max(0f, Math.min(0.1f, realTime - lastRealTime));
        idleClock += halted ? 0f : frameTime;
        lastRealTime = realTime;
        airs();
        batch.clear();
        corn.clear();
        if (solid != null) {
            solid.begin();
        }
        fruitTrees.clear();
        torchesLit = 0;
        greenLit = false;
        if (smoke != null) {
            smoke.begin(realTime);
        }
        if (flames != null) {
            flames.begin();
            flames.setWind(air);
        }
        if (glow != null) {
            glow.begin(viewX, viewZ);
        }

        walls.update(settlements, bands, map, Math.min(0.25f, gameSeconds));
        gameSeconds = 0f;
        for (float[] d : settlements.deposits()) {
            if (!seen(d[0], d[1], 4f)) {
                continue;
            }
            if (mines == null) {
                batch.add(sprites.mine(), d[0], map.elevationAt(d[0], d[1]), d[1], 1f, Sprites.SCENERY, LIFT_HOUSE);
            }
        }
        for (float[] b : rocky ? java.util.Collections.<float[]>emptyList() : map.boulders()) {
            if (!seen(b[0], b[1], 3f)) {
                continue;
            }
            batch.add(sprites.boulder((int) b[2]), b[0], map.elevationAt(b[0], b[1]), b[1], b[3],
                    Sprites.SCENERY, LIFT_HOUSE * 0.5f);
        }
        fordPosts(map);
        if (forts != null) {
            forts.update(bands, halted ? 0f : frameTime * Math.min(2f, pace));
            for (float[] g : forts.gates) {
                hear(Sfx.Cue.DOOR, g[0], g[1], 1f);
            }
            forts.gates.clear();
        }
        if (monuments != null) {
            monuments.update();
        }
        if (fleet != null) {
            fleet.begin();
        }
        if (wagons != null) {
            wagons.begin();
        }
        if (hearths != null) {
            hearths.begin(halted ? 0f : frameTime * Math.min(3f, pace));
        }
        if (squares != null) {
            squares.update();
        }
        for (com.crownandblade.world.Landmarks.Site l : map.landmarks().all()) {
            // A burning beacon's smoke stands well above it.
            if (!seen(l.x, l.z, l.lit > 0f ? 30f : 12f)) {
                continue;
            }
            float size = l.kind == com.crownandblade.world.Landmarks.Kind.SHRINE ? 1.4f : 1f;
            boolean beacon = l.kind == com.crownandblade.world.Landmarks.Kind.BEACON;
            if (beacon && l.lit > 0f) {
                beaconFire(l, map.elevationAt(l.x, l.z), realTime);
            }
            if (l.owner != null && !beacon) {
                // The holder's standard over the gate, rebuilt or not.
                if (flaps) {
                    hear(Sfx.Cue.FLAP, l.x, l.z, 1f);
                }
                Forts.Fort f = forts != null && l.fortified() ? forts.of(l) : null;
                if (f != null) {
                    batch.add(sprites.banner((int) air.flap() + (int) l.x), f.tx + 1.2f, f.walk(), f.tz - 1.2f, 1.25f, l.owner.colour(), 0.6f);
                } else {
                    batch.add(sprites.banner((int) air.flap() + (int) l.x), l.x + 0.5f,
                            map.elevationAt(l.x, l.z) + (l.fortified() ? 3.3f : l.kind == com.crownandblade.world.Landmarks.Kind.MARKET && squares != null ? 0f : 1.8f), l.z - 0.5f, 0.9f,
                            l.owner.colour(), LIFT_HOUSE + 0.5f);
                }
            }
            boolean fair = squares != null && l.kind == com.crownandblade.world.Landmarks.Kind.MARKET;
            if (fair) {
                squares.market(l, trades());
            }
            if (l.kind == com.crownandblade.world.Landmarks.Kind.MARKET) {
                stallFolk(bazaar.market(l, l.x, l.z), 1 + Math.min(3, (int) (l.work / 2f)), villagerCloth(l.owner), map, realTime);
            }
            boolean solid = forts != null && Forts.cleared(l), stands = fair || monuments != null && Monuments.shows(l);
            if (!solid && stands) {
                // Built of solid stone and wood; see Monuments and Squares.
            } else if (!solid) {
                batch.add(landmarkFrame(l), l.x, map.elevationAt(l.x, l.z), l.z, size, Sprites.SCENERY,
                        LIFT_HOUSE);
            } else {
                garrison(map, l, realTime);
            }
            if (l.kind == com.crownandblade.world.Landmarks.Kind.SHRINE) {
                pilgrims(map, haunts.shrine(l, map, bands, halted ? 0f : frameTime * Math.min(2f, pace), night, Math.max(rain, snowFalls)), realTime);
            } else if (l.kind == com.crownandblade.world.Landmarks.Kind.RUIN && !solid) {
                ravens(map, haunts.ruin(l, bands, halted ? 0f : frameTime * Math.min(1.5f, pace), night));
            }
        }
        crews(map);
        colliers(map, bands, realTime);
        miners(map, bands, realTime);
        skerries(bands);
        graves(map, settlements.all(), realTime);
        float passed = daysPassed;
        daysPassed = 0f;
        for (Settlement s : settlements.all()) {
            works.update(s, passed, frameTime);
            for (Settlement.House h : s.houses) {
                HouseWorks.Work w = works.of(h);
                if (w.fell > 0) {
                    hear(w.fell == 1 ? Sfx.Cue.RAFTERS : Sfx.Cue.COLLAPSE, h.x, h.z, 1f);
                    if (collapses.size() < 64) {
                        collapses.add(new float[]{h.x, h.z, w.fell});
                    }
                    w.fell = 0;
                } else if (w.hot > 0f && h.ruined && !halted && Math.random() < frameTime * 0.55f * w.hot) {
                    hear(Sfx.Cue.EMBERS, h.x, h.z, 0.5f + 0.5f * w.hot);
                }
            }
            followFires(s);
            // The village itself only when it is in view; its people one by
            // one, since they work far out in the woods and on the water.
            boolean near = seen(s.x, s.z, s.radius + 34f);
            if (near) {
                fields(map, s);
                structures(map, s, realTime);
            }
            landing(map, s);
            jetty(map, s, bands, realTime);
            fold(map, s, bands, realTime);
            windmill(s, realTime);
            homestead(map, s, realTime);
            if (s.orchard != null) {
                orchard(map, s);
            }
            float shut = closed(s);
            if (watermills != null && s.mill != null && seen(s.mill[0], s.mill[1], 6f)) {
                watermills.show(s, Unit.direction(s.mill[2] - s.mill[0], s.mill[3] - s.mill[1]), millRound + s.id * 0.37f, shut);
            } else if (s.mill != null && seen(s.mill[0], s.mill[1], 4f)) {
                int o = Unit.direction(s.mill[2] - s.mill[0], s.mill[3] - s.mill[1]);
                float my = map.elevationAt(s.mill[0], s.mill[1]);
                batch.add(sprites.mill(o), s.mill[0], my, s.mill[1], 1f, Sprites.SCENERY, LIFT_HOUSE);
                if (shut < 1f) {
                    batch.part(FrameBatch.RISING, 0.10f + 0.90f * shut);
                }
            }
            if (s.mill != null && shut >= 1f && seen(s.mill[0], s.mill[1], 4f)) {
                int o = Unit.direction(s.mill[2] - s.mill[0], s.mill[3] - s.mill[1]);
                float my = map.elevationAt(s.mill[0], s.mill[1]);
                // On the river side of the walls: before them, or behind.
                float round = millRound + s.id * 0.37f;
                boolean before = o <= 2 || o >= 6;
                if (watermills == null) {
                    batch.add(sprites.millWheel(o, round), s.mill[0], my, s.mill[1], 1f, ColorRGBA.White, LIFT_HOUSE + (before ? 0.3f : -0.3f));
                }
                // Two paddles to an eighth of the way round.
                if (Math.floor(round * 2f) != Math.floor((round - milled) * 2f)) {
                    float[] way = ahead(o);
                    float out = watermills != null ? Watermills.OUT : (float) Structures.WHEEL_OUT;
                    float wx = s.mill[0] + way[0] * out, wz = s.mill[1] + way[1] * out;
                    paddles.add(new float[]{wx, wz});
                    hear(Sfx.Cue.MILL, wx, wz, 1f);
                }
            }
            Revel.Party party = revel.of(s);
            float blazes = s.feastLeft > 0f ? 1f : party == null ? 0f : party.laid;
            if (near && blazes > 0f && s.alarm <= 0f) {
                // The harvest bonfire, bigger than any camp fire.
                float fx = s.x + Settlement.FEAST_OFFSET, fz = s.z + Settlement.FEAST_OFFSET;
                float gy = map.elevationAt(fx, fz);
                if (hearths != null) {
                    hearths.bonfire(s, blazes);
                }
                if (flames != null && hearths != null) {
                    fire(fx, gy + 0.15f, fz, 6, 0.95f, 0.6f + 3.0f * blazes, 0.75f, blazes * 0.9f, 0.9f, (int) (fx * 7));
                    flames.embers(fx, gy + 1.8f, fz, 16, 0.6f, 3.6f, (fx * 0.05f) % 1f, realTime);
                    flames.hotAir(fx, gy + 2.6f, fz, 1.8f, 0.8f);
                } else if (flames != null) {
                    fire(fx, gy, fz, 5, 1.0f, 0.5f + 1.8f * blazes, 0.55f, blazes, 0.3f, (int) (fx * 7));
                    flames.embers(fx, gy + 1.2f, fz, 14, 0.5f, 3.0f, (fx * 0.05f) % 1f, realTime);
                    flames.hotAir(fx, gy + 1.8f, fz, 1.5f, 0.8f);
                } else {
                    batch.add(sprites.fire((int) (air.flap() * 1.2f)), fx, gy, fz, 1.3f, ColorRGBA.White, 0.3f);
                }
                if (glow != null) {
                    glow.pool(fx, gy, fz, 7.5f, 0.55f * blazes, realTime, (fx * 0.05f) % 1f);
                }
                if (smoke != null) {
                    smoke.column(fx, gy + (hearths != null ? 3f : 2f), fz, 1f, (fx * 0.05f) % 1f, 6, 0.6f, 0.4f, 0.75f, 0.7f);
                }
            }
            ColorRGBA cloth = villagerCloth(s.owner);
            if (near) {
                yard(map, s, bands, cloth);
                if (party != null) {
                    revel(map, party, villagerCloth(s.owner), realTime);
                }
                cloth = villagerCloth(s.owner);
                afterDark(map, s, cloth, realTime);
            }
            for (Settlement.Villager v : s.villagers) {
                if (!seen(v.x, v.z, 3f)) {
                    continue;
                }
                if (v.hasBoat && SettlementMesh.afloat(map, v.x, v.z)) {
                    // Afloat, a fisher sits in his boat: at the oars while
                    // he moves, rod out while he works.
                    ColorRGBA c = v.militia ? s.owner.colour() : tint(cloth, v.variant);
                    Sprites.FigureSheet sheet = sprites.figure(v.female ? Figure.Body.WOMAN : Figure.Body.MAN,
                            Figure.Item.ROD);
                    Frame f = v.act == Unit.Act.WORK
                            ? fishing(v, sheet)
                            : sheet.frame(Figure.Anim.ROW, v.facing,
                                    v.act == Unit.Act.IDLE ? 0f : v.animTime * 0.6f);
                    inBoat(map, v.x, v.z, v, f, c);
                    continue;
                }
                figure(v, map.elevationAt(v.x, v.z),
                        v.militia ? s.owner.colour() : tint(cloth, v.variant), 1f);
            }
        }

        camps(map, settlements, bands, realTime);
        for (Warband b : bands) {
            if (b.campfireLit) {
                float gy = map.elevationAt(b.rallyX, b.rallyZ);
                if (flames != null) {
                    fire(b.rallyX, gy, b.rallyZ, 3, 0.55f, 1.15f, 0.22f, 0.75f, 0.3f, (int) (b.rallyX * 7));
                    flames.embers(b.rallyX, gy + 0.6f, b.rallyZ, 5, 0.2f, 1.9f, (b.rallyX * 0.05f) % 1f, realTime);
                    flames.hotAir(b.rallyX, gy + 0.9f, b.rallyZ, 0.8f, 0.6f);
                } else {
                    batch.add(sprites.fire((int) (air.flap() * 1.2f)), b.rallyX,
                            gy, b.rallyZ, 0.75f, ColorRGBA.White, 0.3f);
                }
                if (glow != null) {
                    glow.pool(b.rallyX, gy, b.rallyZ, 4.4f, 0.40f, realTime, (b.rallyX * 0.05f) % 1f);
                }
                if (smoke != null) {
                    smoke.column(b.rallyX, gy + 1.2f, b.rallyZ, 1f, (b.rallyX * 0.05f) % 1f,
                            4, 0.35f, 0.30f, 0.80f, 0.4f);
                }
            }
            ColorRGBA colour = b.faction.colour();
            boolean sailing = b.canSail();
            torches(map, b, realTime);
            for (Warband.Soldier s : b.soldiers()) {
                if (s.hidden || !seen(s.x, s.z, 3f)) {
                    continue;
                }
                ColorRGBA c = s.deserted ? Faction.NEUTRAL.colour() : colour;
                if (sailing && s.alive() && SettlementMesh.afloat(map, s.x, s.z)) {
                    inBoat(map, s.x, s.z, s, rowing(s), c);
                    continue;
                }
                figure(s, groundOrHull(map, s.x, s.z, sailing), c, 1f, b == outlined && !s.deserted);
                if (s.shownAct == Unit.Act.SIT && resting(s) == Figure.Anim.HONE) {
                    // A blade over his knees, the stone along it with every stroke.
                    float beat = (lastRealTime * 2.7f + (s.rank & 63) * 2.63f) % 8f;
                    if (beat < frameTime * 2.7f) {
                        hear(Sfx.Cue.WHET, s.x, s.z, 1f);
                    }
                }
            }
            if (b.captain.alive() && !b.captain.hidden && seen(b.captain.x, b.captain.z, 4f)) {
                float cx = b.captain.seenX(), cz = b.captain.seenZ();
                float g = groundOrHull(map, cx, cz, sailing);
                if (sailing && SettlementMesh.afloat(map, b.captain.x, b.captain.z)) {
                    if (b.captain.mount != null && b.captain.mount.aboard) {
                        inBarge(map, b.captain, colour);
                    } else {
                        inBoat(map, b.captain.x, b.captain.z, b.captain, rowing(b.captain), colour);
                    }
                    g = SettlementMesh.surface(map, b.captain.x, b.captain.z);
                } else {
                    figure(b.captain, g, colour, 1f, b == outlined);
                }
                // His standard, carried just behind him: the one thing that
                // finds a captain in a crowd from any zoom.
                if (flaps) {
                    hear(Sfx.Cue.FLAP, cx, cz, b.lieutenant ? 0.7f : 1f);
                }
                float size = (b.lieutenant ? 0.62f : 0.78f + 0.17f * b.captain.raised()) * FIGURE_SCALE / 1.3f;
                batch.add(sprites.banner((int) air.flap() + b.rank()), cx - 0.6f, g,
                        cz - 0.6f, size, colour, LIFT_FIGURE - 0.2f);
            }
        }

        for (com.crownandblade.world.Pedlars.Pedlar p : settlements.pedlars().all()) {
            if (p.gone || !seen(p.x, p.z, 4f)) {
                continue;
            }
            // The legs step with the ground covered. Halted it stands, looks
            // about, and only after a while at a stop drops its head to feed.
            p.turnMule(frameTime);
            if (p.mulePosture == null) {
                p.mulePosture = new Posture((int) (p.muleX * 7351f) ^ (int) (p.muleZ * 5119f));
                p.muleDrawn = p.muleWalk;
            }
            p.mulePosture.update(frameTime, p.muleMoving, false,
                    (p.muleWalk - p.muleDrawn) * Animals.ticks(Animals.Beast.MULE, false, MULE_SCALE),
                    false, p.muleStill > 0.5f ? MULE_FEEDS : 0f);
            p.muleDrawn = p.muleWalk;
            Frame mule = sprites.mule(animOf(p.mulePosture), Unit.finely(p.muleTurned, p.muleFacing), p.mulePosture.at);
            batch.add(mule, p.muleX, map.elevationAt(p.muleX, p.muleZ), p.muleZ, MULE_SCALE,
                    ColorRGBA.White, LIFT_FIGURE);
            figure(p, map.elevationAt(p.x, p.z), PEDLAR_CLOTH, 1f);
        }

        for (Unit c : corpses) {
            if (!seen(c.x, c.z, 3f)) {
                continue;
            }
            float left = Unit.CORPSE_DAYS - c.deadDays;
            float alpha = Math.max(0f, Math.min(1f, left));
            ColorRGBA colour = c.faction().colour();
            if (c instanceof Settlement.Villager && !((Settlement.Villager) c).militia) {
                colour = tint(villagerCloth(c.faction()), ((Settlement.Villager) c).variant);
            }
            figure(c, map.elevationAt(c.x, c.z), colour, alpha);
        }

        if (settlements.remnants() != null) {
            for (com.crownandblade.world.Remnants.Loot l : settlements.remnants().loot()) {
                // Fades over its last days, so it is not simply gone.
                float left = com.crownandblade.world.Remnants.LOOT_DAYS - l.ageDays;
                float alpha = Math.min(1f, left / 3f);
                batch.add(lootFrame(l), l.x, map.elevationAt(l.x, l.z), l.z, 1f, 1f, 1f, 1f, alpha, LIFT_SMALL);
            }
        }

        for (Fauna.Carcass c : fauna.carcasses()) {
            float size = (c.adult ? 1f : 0.68f) * ANIMAL_SCALE;
            float alpha = Math.min(1f, (Fauna.CARCASS_DAYS - c.ageDays) * 2f);
            float ft = c.ageDays * 40f;
            Frame fallen = c.wolf ? sprites.wolf(Animals.Anim.DEATH, c.facing, ft)
                    : c.deer ? sprites.deer(Animals.Anim.DEATH, c.facing, ft, c.stag)
                    : sprites.sheep(Animals.Anim.DEATH, c.facing, ft);
            if (solid != null) {
                solid.show(beast(c.wolf, c.deer, c.stag, c.adult, c.coat), Animals.Anim.DEATH, ft, c.x, c.z, -1f, c.facing, size, 1f - alpha);
                continue;
            }
            batch.add(fallen,
                    c.x, map.elevationAt(c.x, c.z), c.z, size, 1f, 1f, 1f, alpha, LIFT_FIGURE * size);
        }

        for (int i = souls.size() - 1; i >= 0; i--) {
            float[] s = souls.get(i);
            float t = (realTime - s[3]) / SOUL_SECONDS;
            if (t >= 1f || t < 0f) {
                souls.remove(i);
                continue;
            }
            // Rises slowly at first, then faster, swaying as it goes.
            float rise = 0.6f + t * t * 9f + t * 3f;
            float sway = (float) Math.sin((realTime - s[3]) * 2.6f + i) * 0.5f * t;
            float alpha = t < 0.15f ? t / 0.15f : 1f - (t - 0.15f) / 0.85f;
            batch.add(sprites.soul((int) ((realTime - s[3]) * 6f)), s[0] + sway * 0.7f, s[1] + rise,
                    s[2] - sway * 0.7f, 0.9f, 1f, 1f, 1f, alpha * 0.9f, LIFT_FIGURE + 1f);
        }

        beasts(map, fauna);
        carts(map);
        horses(map);

        treeFires(map, realTime);
        for (float[] f : burning) {
            // A bridge on fire: flame low on the water, black smoke going up.
            float g = Math.max(0f, map.elevationAt(f[0], f[1])) + 0.6f;
            float strength = Math.max(0.2f, 1f - f[2] / 40f);
            if (smoke != null) {
                smoke.column(f[0], g + 1f, f[1], 1.5f, (f[0] * 0.07f) % 1f, 6,
                        1.1f * strength, 0.55f * strength, 0.22f, f[2] < 25f ? 0.8f * strength : 0f);
            }
            if (glow != null && f[2] < 25f) {
                glow.pool(f[0], g, f[1], 6f, 0.4f * strength, realTime, (f[0] * 0.07f) % 1f);
            }
            if (flames != null && f[2] < 25f) {
                // Low flames along the burning planks while they last.
                fire(f[0], g - 0.2f, f[1], 4, 0.9f, 1.7f * strength, 1.1f, strength, 0.4f, (int) (f[0] * 7));
                flames.embers(f[0], g + 0.8f, f[1], 8, 1.1f, 2.6f * strength, (f[0] * 0.07f) % 1f, realTime);
                flames.hotAir(f[0], g + 1.2f, f[1], 1.8f, 0.8f * strength);
            }
        }
        batch.flush();
        if (solid != null) {
            solid.end();
        }
        corn.flush();
        fruitTrees.flush();
        if (smoke != null) {
            smoke.end();
        }
        if (flames != null) {
            flames.end(realTime);
        }
        if (glow != null) {
            glow.end();
            sprites.setFires(glow.lights(), glow.lit());
        }
    }

    /** Crops in rows across each plot, at the stage the field has reached. */
    private com.crownandblade.core.GameClock.Season season = com.crownandblade.core.GameClock.Season.SUMMER;

    public void setSeason(com.crownandblade.core.GameClock.Season season) {
        this.season = season;
    }

    private Orchards orchards;

    public void setOrchards(Orchards all) {
        orchards = all;
    }

    private void orchard(BattleMap map, Settlement s) {
        if (orchards != null) {
            orchards.show(s, season);
            return;
        }
        int state = season.ordinal();
        if (season == com.crownandblade.core.GameClock.Season.AUTUMN && s.fruit < 1f) {
            state = com.crownandblade.render.bake.Trees.FRUIT_STATES - 1;
        }
        for (float[] t : s.orchard) {
            if (seen(t[0], t[1], 4f)) {
                fruitTrees.add(sprites.fruit(state, (int) t[2]), t[0], map.elevationAt(t[0], t[1]), t[1], 1f,
                        ColorRGBA.White, LIFT_SMALL);
            }
        }
    }

    /** Where the corn is down: stubble, and stooks standing on it until the field is carted. */
    private void reaped(BattleMap map, Settlement.Field f, int r, int c, float x, float z) {
        if (f.crop == Settlement.Crop.ROOTS) {
            return;
        }
        float y = map.elevationAt(x, z);
        batch.add(sprites.stubble(r + c), x, y, z, 1f, Sprites.SCENERY, 0.6f);
        boolean carted = f.cut >= 1f && (f.growth > 0.06f || season == com.crownandblade.core.GameClock.Season.WINTER);
        if (!carted && (r * 2 + c * 3 + f.variant) % 5 == 0) {
            batch.add(sprites.stook(r + c + f.variant), x, y, z, 1f, Sprites.SCENERY, 0.8f);
        }
    }

    private Tilth tilth;

    public void setTilth(Tilth all) {
        tilth = all;
    }

    private void fields(BattleMap map, Settlement s) {
        if (tilth != null) {
            tilth.show(s, season);
            return;
        }
        for (Settlement.Field f : s.fields) {
            float ca = (float) Math.cos(f.angle), sa = (float) Math.sin(f.angle);
            Crops.Kind kind = Crops.Kind.valueOf(f.crop.name());
            int cols = f.columns(), rows = f.rows();
            for (int r = 0; r < rows; r++) {
                for (int c = 0; c < cols; c++) {
                    float lx = -f.halfWidth + (c + 0.5f) * (2f * f.halfWidth / cols);
                    float lz = -f.halfDepth + (r + 0.5f) * (2f * f.halfDepth / rows);
                    float wx = f.x + ca * lx - sa * lz, wz = f.z + sa * lx + ca * lz;
                    if (f.down(r, c)) {
                        reaped(map, f, r, c, wx, wz);
                        continue;
                    }
                    Frame fr = sprites.crop(kind, f.growth, f.variant + r + c);
                    corn.add(fr, wx, map.elevationAt(wx, wz), wz, 1f, ColorRGBA.White, 0.6f);
                }
            }
        }
    }

    /** On open water a man sits in a boat; the hull is drawn by the vector layer. */
    private static float groundOrHull(BattleMap map, float x, float z, boolean boats) {
        boolean hull = boats ? SettlementMesh.afloat(map, x, z) : map.isOpenWater(x, z);
        return hull ? 0.25f : map.elevationAt(x, z);
    }

    public Frame lootFrame(com.crownandblade.world.Remnants.Loot l) {
        return sprites.loot(l.kind.ordinal(), l.facing);
    }

    /**
     * The stake wall: clusters round the village at a stride apart, as many
     * as have been built so far, with a gap for the gate facing the
     * nearest road out. Stakes are not set in water.
     */
    private static float smooth01(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return t * t * (3f - 2f * t);
    }

    private final Walls walls = new Walls();
    private float gameSeconds;

    /** What was heard at the palisades since the last call: {x, z, kind}, see Walls. */
    public List<float[]> drainWalls() {
        return walls.drain();
    }

    private void palisade(BattleMap map, Settlement s) {
        Walls.Ring w = walls.of(s);
        if (bulwarks != null) {
            bulwarks.show(s, w, halted ? 0f : frameTime * Math.min(2f, pace));
        }
        if (w == null) {
            return;
        }
        if (w.ram != null && (w.ram.rolled - w.ram.heard > 1.1f || w.ram.rolled < w.ram.heard)) {
            w.ram.heard = w.ram.rolled;
            hear(Sfx.Cue.ROLL, w.ram.x, w.ram.z, 1f);
        }
        if (bulwarks != null) {
            return;
        }
        for (int i = 0; i < w.state.length; i++) {
            if (w.state[i] == Walls.OPEN) {
                continue;
            }
            double a = w.angle(i);
            float x = s.x + (float) Math.cos(a) * w.r, z = s.z + (float) Math.sin(a) * w.r;
            batch.add(sprites.stakes(i + s.id, Unit.direction((float) -Math.sin(a), (float) Math.cos(a)), w.state[i] == Walls.BROKEN),
                    x, map.elevationAt(x, z), z, 1f, Sprites.SCENERY, LIFT_SMALL);
        }
        if (s.palisade >= 0.5f) {
            double a = w.gate();
            float x = s.x + (float) Math.cos(a) * w.r, z = s.z + (float) Math.sin(a) * w.r;
            if (!map.isWater(Math.round(x), Math.round(z))) {
                batch.add(sprites.palisadeGate(Unit.direction((float) -Math.sin(a), (float) Math.cos(a)), Math.max(0f, w.closed)),
                        x, map.elevationAt(x, z), z, 1f, Sprites.SCENERY, LIFT_SMALL);
            }
        }
        for (Walls.Ladder l : w.ladders) {
            batch.add(sprites.ladder(l.dir), l.x, map.elevationAt(l.x, l.z), l.z, 0.75f + 0.25f * l.seen,
                    1f, 1f, 1f, Math.max(0f, l.seen), LIFT_SMALL + 0.1f);
        }
        if (w.ram != null) {
            Walls.Ram m = w.ram;
            batch.add(sprites.ram(m.dir, m.striking ? m.swing : -1f, m.rolled / 0.66f), m.x, map.elevationAt(m.x, m.z), m.z,
                    1.15f, 1f, 1f, 1f, Math.max(0f, m.seen), LIFT_FIGURE);
        }
    }

    /** Scale of a boat against the people in it. */
    private static final float BOAT_SIZE = 0.85f * FIGURE_SCALE / 1.3f;

    /**
     * Someone in a boat: the hull behind him, him, then the near side of the
     * hull over his legs, so he sits in it rather than on it.
     */
    private void inBoat(BattleMap map, float x, float z, Unit who, Frame body, ColorRGBA colour) {
        // It rides the swell: up and down, and over from one side to the
        // other in its own time, more in a wind. Man and hull go together.
        float own = (who.hashCode() & 1023) * 0.0061f;
        float swell = 0.6f + 1.1f * wind;
        float y = SettlementMesh.surface(map, x, z) + 0.05f * swell * (float) Math.sin(lastRealTime * 1.7f + own);
        float roll = 0.045f * swell * (float) (Math.sin(lastRealTime * 1.25f + own * 1.7f)
                + 0.4 * Math.sin(lastRealTime * 2.9f + own));
        if (fleet != null) {
            // Soldiers come many together, and in smaller ones.
            float size = who instanceof Warband.Soldier ? 0.78f : 1f;
            fleet.put(Fleet.BOAT, x, y, z, fleet.heading(who, who.facing, frameTime), roll, size);
            batch.add(body, x, y + 0.10f, z, FIGURE_SCALE, colour.r, colour.g, colour.b, 1f, ABOARD, roll);
            return;
        }
        batch.add(sprites.boat(who.facing, false), x, y, z, BOAT_SIZE, 1f, 1f, 1f, 1f, LIFT_FIGURE - 0.45f, roll);
        batch.add(body, x, y + 0.02f, z, FIGURE_SCALE, colour.r, colour.g, colour.b, 1f, LIFT_FIGURE, roll);
        batch.add(sprites.boat(who.facing, true), x, y, z, BOAT_SIZE, 1f, 1f, 1f, 1f, LIFT_FIGURE + 0.45f, roll);
    }

    /** Where in the broad boat the horse stands and its lord sits, along it from the middle. */
    private static final float HORSE_AT = 0.42f, LORD_AT = -1.12f;

    /**
     * A lord crossing with his horse: he rows from the stern of a broad boat,
     * and it stands before him with its head over the bow.
     */
    private void inBarge(BattleMap map, Warband.Captain c, ColorRGBA colour) {
        float own = (c.hashCode() & 1023) * 0.0061f;
        // Heavier than the others: slower on the swell, and it rolls less.
        float swell = 0.6f + 1.1f * wind;
        float y = SettlementMesh.surface(map, c.x, c.z) + 0.04f * swell * (float) Math.sin(lastRealTime * 1.4f + own);
        float roll = 0.028f * swell * (float) (Math.sin(lastRealTime * 1.0f + own * 1.7f)
                + 0.4 * Math.sin(lastRealTime * 2.3f + own));
        com.crownandblade.world.Mounts.Mount m = c.mount;
        c.turned = m.turned = Unit.turn(c.turned, c.facing, frameTime);
        int dir = Unit.heading(c.turned, c.facing);
        com.crownandblade.render.bake.V ahead = com.crownandblade.render.bake.View.facing(dir);
        if (fleet != null) {
            fleet.put(Fleet.BARGE, c.x, y, c.z, fleet.heading(c, dir, frameTime * 3f), roll, 1f);
        } else {
            batch.add(sprites.barge(dir, false), c.x, y, c.z, BOAT_SIZE, 1f, 1f, 1f, 1f, LIFT_FIGURE - 0.45f, roll);
        }
        // Head up, looking about: in a boat there is nothing to graze.
        Frame horse = sprites.horse(Animals.Anim.IDLE, dir, m.posture.show == Posture.Show.IDLE ? m.posture.at : 0f, m.coat);
        aboard(horse, c, fleet != null ? y + 0.14f : y, fleet != null ? 0.75f : HORSE_AT * BOAT_SIZE, ahead, dir, colour, roll);
        aboard(rowing(c), c, fleet != null ? y + 0.10f : y + 0.02f, fleet != null ? -1.95f : LORD_AT * BOAT_SIZE, ahead, dir, colour, roll);
        if (fleet == null) {
            batch.add(sprites.barge(dir, true), c.x, y, c.z, BOAT_SIZE, 1f, 1f, 1f, 1f, LIFT_FIGURE + 0.45f, roll);
        }
    }

    /** Someone standing off the middle of a boat: goes over with it, and stays between its two sides. */
    private void aboard(Frame f, Warband.Captain c, float y, float off, com.crownandblade.render.bake.V ahead,
                        int dir, ColorRGBA colour, float roll) {
        float ox = (float) ahead.x * off, oz = (float) ahead.z * off;
        float across = (float) ahead.dot(com.crownandblade.render.bake.View.RIGHT) * off;
        float toward = (float) ahead.dot(com.crownandblade.render.bake.View.TOWARD) * off;
        // The nearer of the two is a little before the other.
        float order = 0.2f * Math.signum(toward) * Math.min(1f, Math.abs(toward) * 4f);
        batch.add(f, c.x + ox, y - across * roll, c.z + oz, FIGURE_SCALE, colour.r, colour.g, colour.b, 1f,
                fleet != null ? ABOARD : LIFT_FIGURE + order - toward, roll);
    }

    /** Someone at the oars for a crossing; they rest when he does. */
    private Frame rowing(Unit u) {
        Figure.Body body = u instanceof Warband.Captain ? Figure.Body.CAPTAIN
                : (u instanceof Warband.Soldier && ((Warband.Soldier) u).cloak ? Figure.Body.CLOAKED : Figure.Body.SOLDIER);
        Figure.Item item = u instanceof Warband.Captain ? Figure.Item.SWORD : Figure.Item.NONE;
        return sprites.figure(body, item).frame(Figure.Anim.ROW, Unit.heading(u.turned, u.facing),
                u.act == Unit.Act.WALK ? u.animTime * 0.5f : 0f);
    }

    /** The ground in view: what lies beyond it is not drawn at all. */
    private float viewX, viewZ, viewR = Float.MAX_VALUE;

    /**
     * Where the camera looks and how far round it the picture reaches, in
     * world units. Everything outside is skipped when the sprites are built.
     */
    public void setView(float x, float z, float radius) {
        viewX = x;
        viewZ = z;
        viewR = radius;
    }

    private boolean seen(float x, float z, float margin) {
        float dx = x - viewX, dz = z - viewZ, r = viewR + margin;
        return dx * dx + dz * dz < r * r;
    }

    /** The band whose men are drawn with a bright rim: the player's, when selected. */
    private Warband outlined;

    public void setOutlined(Warband band) {
        outlined = band;
    }

    /** Draws a figure, rimmed in light when it is one of the selected band. */
    private void figure(Unit u, float ground, ColorRGBA colour, float alpha, boolean rim) {
        int before = batch.size();
        figure(u, ground, colour, alpha);
        if (rim && batch.size() > before) {
            batch.markLast(3f);
        }
    }

    /** Seconds it takes to sit down and to get up. */
    private static final float SIT_DOWN = 0.55f, GET_UP = 0.26f;

    /** Someone who sits down by the fire, or gets up from it, does so by degrees. */
    private void sink(Unit u) {
        if (!(u instanceof Warband.Soldier || u instanceof Warband.Captain)) {
            return;
        }
        boolean sits = u.alive() && u.shownAct == Unit.Act.SIT;
        if (u instanceof Warband.Captain) {
            Warband.Captain c = (Warband.Captain) u;
            sits &= !c.mounted() && c.seenX() == c.x && c.seenZ() == c.z;
            if (c.mounted()) {
                u.sunk = 0f;
            }
        }
        if (!u.sunkKnown || !u.alive() || u.act == Unit.Act.ATTACK || u.showsReaction()) {
            u.sunk = sits ? 1f : 0f;
            u.sunkKnown = true;
        }
        u.sunk = sits ? Math.min(1f, u.sunk + frameTime / SIT_DOWN) : Math.max(0f, u.sunk - frameTime / GET_UP);
    }

    /**
     * What a man does by the fire, by his place in the ranks: some eat, some
     * warm their hands or lean back, one sees to his blade; by night most
     * sleep and the rest sit up. Null to sit as he is, his weapon by him.
     */
    private Figure.Anim resting(Warband.Soldier s) {
        int k = s.rank & 0x7FFFFFFF;
        if (night > 0.50f + 0.05f * (k % 9) && k % 4 != 0) {
            return Figure.Anim.SLEEP;
        }
        switch (k % 7) {
            case 0:
            case 4:
                return Figure.Anim.WARM;
            case 1:
            case 5:
                return Figure.Anim.EAT;
            case 2:
                return snowLies > 0.3f || rain > 0.3f ? Figure.Anim.WARM : Figure.Anim.LOUNGE;
            case 3:
                return s.weapon == Settlement.Weapon.SWORD || s.weapon == Settlement.Weapon.SPEAR ? Figure.Anim.HONE : Figure.Anim.WARM;
            default:
                return null;
        }
    }

    private final Landing landing = new Landing();

    /** The boats of a village that nobody is out in. */
    private void landing(BattleMap map, Settlement s) {
        if (s.shores.isEmpty() || !seen(s.x, s.z, 130f)) {
            return;
        }
        List<Landing.Berth> berths = landing.of(s, map, halted ? 0f : frameTime);
        for (int i = 0; i < berths.size(); i++) {
            Landing.Berth b = berths.get(i);
            if (b.shown <= 0f || !seen(b.x, b.z, 3f)) {
                continue;
            }
            float y, roll = 0f;
            if (b.ashore) {
                y = map.elevationAt(b.x, b.z);
            } else {
                // On its rope it lies quieter than a boat that is under way, and held fast in the ice of deep winter.
                if (lifts && b.shown >= 1f) {
                    hear(Sfx.Cue.HULL, b.x, b.z, Math.min(1f, 0.5f + wind));
                }
                float own = b.x * 1.7f + b.z, swell = (0.5f + 0.8f * wind) * (1f - 0.9f * snowLies);
                y = SettlementMesh.surface(map, b.x, b.z) + 0.04f * swell * (float) Math.sin(lastRealTime * 1.5f + own);
                roll = 0.028f * swell * (float) (Math.sin(lastRealTime * 1.1f + own * 1.7f) + 0.4 * Math.sin(lastRealTime * 2.7f + own));
            }
            if (fleet != null) {
                fleet.lie(b, y, roll);
                continue;
            }
            batch.add(sprites.idleBoat(b.dir, b.ashore), b.x, y, b.z, BOAT_SIZE, Sprites.SCENERY.r, Sprites.SCENERY.g,
                    Sprites.SCENERY.b, b.shown, LIFT_FIGURE - 0.45f, roll);
        }
    }

    private final Camps camps = new Camps();
    private boolean halted;

    /** Whether the game stands still, and how fast it goes: camps are pitched by its clock when that is fast. */
    public void setPace(float gameDays, float seconds) {
        halted = gameDays <= 0f;
        daysPassed += Math.max(0f, gameDays);
        // A day is eight seconds at the slowest pace.
        gameSeconds = Math.max(0f, gameDays * 8f);
        pace = seconds <= 0f ? 1f : Math.max(1f, gameDays * 8f / seconds);
    }

    private float pace = 1f;

    /** Seconds gone by since the last frame for those who are only looked at: none while the game stands, at most twice as fast. */
    public float lively() {
        return halted ? 0f : frameTime * Math.min(2f, pace);
    }

    /** Where tents went up or came down since the last call: {x, z}. */
    public List<float[]> drainCampWork() {
        return camps.drainWork();
    }

    private Encampments encampments;

    public void setEncampments(Encampments all) {
        encampments = all;
    }

    private void camps(BattleMap map, Settlements settlements, List<Warband> bands, float realTime) {
        camps.update(bands, settlements, map, halted ? 0f : frameTime * pace, snowLies, snowFalls);
        if (!halted) {
            revel.update(frameTime * Math.min(2f, pace), gameSeconds / 8f, Math.max(rain, snowFalls), map);
        }
        if (hearths != null) {
            hearths.camps(camps.all());
        }
        if (tents != null) {
            tents.update(camps.all(), air, halted ? 0f : frameTime * Math.min(2f, pace));
        }
        if (encampments != null) {
            encampments.update(camps.all(), settlements, air, halted ? 0f : frameTime * pace);
            for (float[] k : encampments.knocks) {
                hear(Sfx.Cue.HAMMER, k[0], k[1], 0.7f);
            }
            encampments.knocks.clear();
        }
        for (Camps.Camp c : camps.all()) {
            if (!seen(c.x, c.z, 14f)) {
                continue;
            }
            float gy = map.elevationAt(c.x, c.z);
            ColorRGBA colour = c.faction.colour();
            if (!c.struck && hearths != null) {
                // Of solid wood and iron; see Hearths.
            } else if (!c.struck) {
                batch.add(sprites.camp(1), c.x, gy, c.z, 1f, ColorRGBA.White, 0.15f);
            } else if (c.ashes() > 0f) {
                if (hearths == null) {
                    batch.add(sprites.camp(2), c.x, gy, c.z, 1f, fade(ColorRGBA.White, c.ashes()), 0.1f);
                }
                if (smoke != null && c.gone < 20f) {
                    smoke.column(c.x, gy + 0.2f, c.z, 1f, (c.x * 0.05f) % 1f, 3, 0.25f, 0.30f * (1f - c.gone / 20f), 0.85f, 0f);
                }
            }
            for (Camps.Thing t : c.things) {
                if (t.up <= 0f || t.kind > Camps.STORES) {
                    continue;
                }
                float ty = map.elevationAt(t.x, t.z);
                if (t.kind == Camps.STORES && wagons != null) {
                    if (t.up > 0.5f) {
                        wagons.show(t, com.crownandblade.world.Carts.GRAIN, t.x, t.z, c.x - t.x, c.z - t.z, 0f, true);
                    }
                } else if (tents != null && t.kind <= Camps.ARMS) {
                    if (t.kind == Camps.PAVILION && glow != null && lamps > 0.1f && t.up >= 1f) {
                        float gx = c.x - t.x, gz = c.z - t.z, far = Math.max(0.1f, (float) Math.hypot(gx, gz));
                        glow.pool(t.x + gx / far * 2.9f, ty, t.z + gz / far * 2.9f, 3.0f, 0.26f * lamps, realTime, 0.3f);
                    }
                } else if (t.kind == Camps.STORES) {
                    batch.add(sprites.cart(com.crownandblade.world.Carts.GRAIN, 2, 0f), t.x, ty, t.z, MULE_SCALE,
                            Sprites.SCENERY.r, Sprites.SCENERY.g, Sprites.SCENERY.b, Math.min(1f, t.up * 2f), LIFT_FIGURE);
                } else if (t.kind == Camps.ARMS) {
                    batch.add(t.snow >= 1f ? sprites.snowedArms() : sprites.camp(0), t.x, ty, t.z, 1f,
                            fade(colour, Math.min(1f, t.up * 2f)), LIFT_FIGURE);
                    if (t.snow > 0.02f && t.snow < 1f) {
                        batch.add(sprites.snowedArms(), t.x, ty, t.z, 1f, fade(colour, t.snow), LIFT_FIGURE + 0.03f);
                    }
                } else {
                    float size = t.kind == Camps.PAVILION ? 1.1f : 1.15f;
                    batch.add(sprites.tent(t.kind, t.dir, t.up, t.snow >= 1f), t.x, ty, t.z, size, colour, LIFT_FIGURE);
                    if (t.snow > 0.02f && t.snow < 1f) {
                        // Turning white grain by grain.
                        batch.add(sprites.tent(t.kind, t.dir, t.up, true), t.x, ty, t.z, size, fade(colour, t.snow),
                                LIFT_FIGURE + 0.03f);
                    }
                    if (t.kind == Camps.PAVILION && glow != null && lamps > 0.1f && t.up >= 1f) {
                        glow.pool(t.x + 1.2f, ty, t.z + 1.2f, 2.6f, 0.22f * lamps, realTime, 0.3f);
                    }
                }
            }
        }
    }

    private float lastRealTime, frameTime;

    /** What was seen to make a sound since the last call: {cue, x, z, how loud}; see audio.Foley. */
    public List<float[]> drainHeard() {
        if (heard.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<float[]> out = new java.util.ArrayList<>(heard);
        heard.clear();
        return out;
    }

    private final List<float[]> heard = new java.util.ArrayList<>();
    /** Seconds until the wind next slaps a banner out, or lifts a moored hull; and whether it does just now. */
    private float flapWait = 1f, hullWait = 2f;
    private boolean flaps, lifts;

    /** Something heard that is not drawn here, to be mixed with the rest. */
    public void overhear(Sfx.Cue cue, float x, float z, float loud) {
        hear(cue, x, z, loud);
    }

    private void hear(Sfx.Cue cue, float x, float z, float loud) {
        if (!halted && heard.size() < 256) {
            heard.add(new float[]{cue.ordinal(), x, z, loud});
        }
    }

    /** Eighths of a turn the mill wheels have made, and how many of them just now. */
    private float millRound, milled;
    private final List<float[]> paddles = new java.util.ArrayList<>(), steams = new java.util.ArrayList<>();
    private final WellSide wellSide = new WellSide();

    /** Where a paddle of a mill wheel went into the water since the last call: {x, z}. */
    public List<float[]> drainPaddles() {
        List<float[]> out = new java.util.ArrayList<>(paddles);
        paddles.clear();
        return out;
    }

    /** Where hot iron went into the tub since the last call: {x, height above the ground, z}. */
    public List<float[]> drainSteams() {
        List<float[]> out = new java.util.ArrayList<>(steams);
        steams.clear();
        return out;
    }

    /** The well on the square, and whoever has come to it for water. */
    private void well(BattleMap map, Settlement s) {
        boolean quiet = night < 0.45f && rain < 0.5f && snowFalls < 0.5f && s.alarm <= 0f && s.feastLeft <= 0f && s.population() > 0;
        WellSide.Well w = wellSide.of(s, map, halted ? 0f : frameTime * Math.min(2f, pace), quiet);
        if (squares != null) {
            squares.well(s, w.turns, w.full);
        } else {
            batch.add(sprites.well(w.turns, w.full), s.x, map.elevationAt(s.x, s.z), s.z, WellSide.SIZE, Sprites.SCENERY, LIFT_SMALL);
        }
        for (float[] n : wellSide.noises) {
            hear(n[2] == 0f ? Sfx.Cue.WINCH : Sfx.Cue.STEP_WATER, n[0], n[1], 1f);
        }
        wellSide.noises.clear();
        WellSide.Carrier c = w.who;
        if (c == null || c.seen <= 0f) {
            return;
        }
        c.turned = c.course.turn(c.turned, c.facing, c.x, c.z, c.walking, frameTime);
        Sprites.FigureSheet sheet = sprites.figure(Figure.Body.WOMAN, Figure.Item.PAILS);
        int dir = Unit.finely(c.turned, c.facing);
        boolean there = c.doing != WellSide.Doing.COMING && c.doing != WellSide.Doing.LEAVING;
        Frame f = there ? sheet.frame(Figure.Anim.CRANK, dir, w.turns * Figure.Anim.CRANK.cycle)
                : sheet.frame(c.poured > 0f ? Figure.Anim.CARRY : Figure.Anim.WALK, dir, c.walked * Unit.FRAMES_PER_UNIT);
        batch.add(f, c.x, map.elevationAt(c.x, c.z), c.z, FIGURE_SCALE, fade(tint(villagerCloth(s.owner), c.look), c.seen),
                LIFT_FIGURE + (there ? 0.6f : 0f));
    }

    private void airs() {
        // The stream drives it, until it is held fast in the ice.
        milled = halted || frameTime <= 0f ? 0f : frameTime * 0.85f * Math.max(0f, 1f - 1.25f * snowLies);
        millRound = (millRound + milled) % 8f;
        milled = Math.min(milled, 0.4f);
        flapWait -= frameTime * Math.max(0f, wind - 0.10f) * 2.2f;
        flaps = flapWait <= 0f;
        if (flaps) {
            flapWait = 0.7f + (float) Math.random() * 1.1f;
        }
        hullWait -= frameTime * (0.5f + wind) * (snowLies > 0.5f ? 0f : 1f);
        lifts = hullWait <= 0f;
        if (lifts) {
            hullWait = 1.6f + (float) Math.random() * 2.4f;
        }
    }

    /** What a fight and its end sound like from someone in it, beside the blows. */
    private void arms(Unit u, boolean fights) {
        if (!u.alive()) {
            // He is on the ground some two thirds of the way through his fall.
            if (!u.down && u.animTime >= DOWN_AT) {
                u.down = true;
                if (u.animTime < DOWN_AT + 2.5f) {
                    boolean mailed = u instanceof Warband.Soldier || u instanceof Warband.Captain;
                    hear(mailed ? Sfx.Cue.FALL_MAIL : Sfx.Cue.FALL, u.x, u.z, 1f);
                }
            }
            return;
        }
        if (fights && u.weapon == Settlement.Weapon.SWORD || fights && u instanceof Warband.Captain) {
            if (lastRealTime - u.bared > SHEATHED) {
                hear(Sfx.Cue.DRAWN, u.x, u.z, 1f);
            }
            u.bared = lastRealTime;
        }
        float draw = u.weapon == Settlement.Weapon.BOW && u.shownAct == Unit.Act.ATTACK ? u.shownTime % 8f : 0f;
        if (u.drew < DRAWS && draw >= DRAWS && draw < DRAWS + 2f) {
            hear(Sfx.Cue.BEND, u.x, u.z, 1f);
        }
        u.drew = draw;
    }

    /** Ticks into a fall and into a shot at which it is heard, and seconds after a fight before a blade is put up. */
    private static final float DOWN_AT = 5.3f, DRAWS = 2.0f, SHEATHED = 9f;

    /** How far a blow knocks a man back at the height of the stagger, in world units. */
    private static final float KNOCK = 0.55f;
    /** How far he goes in with a blow. */
    private static final float LUNGE = 0.26f;
    /** Seconds to come on guard, and to let the weapon sink again. */
    private static final float ON_GUARD = 0.16f, AT_EASE = 0.28f;
    /** How far a man struck down falls back from where he stood. */
    private static final float FALL = 0.9f;

    private void figure(Unit u, float ground, ColorRGBA colour, float alpha) {
        // A blow rocks the man back a step and he comes forward again, a
        // little lower at the worst of it, as knees give; a killing blow
        // throws him back as he falls. Drawing only: where he stands in the
        // fight does not move.
        float px = u.x, pz = u.z, py = ground;
        if (u instanceof Warband.Captain) {
            Warband.Captain c = (Warband.Captain) u;
            px = c.seenX();
            pz = c.seenZ();
            if (c.mounted() && c.mount.climb < 1f) {
                c.mount.turned = Unit.turn(c.mount.turned, c.mount.facing, frameTime);
            }
        }
        u.settle(frameTime);
        sink(u);
        if (u instanceof Settlement.Villager) {
            drawnSpot[0] = px;
            drawnSpot[1] = pz;
            loads((Settlement.Villager) u, drawnSpot);
            px = drawnSpot[0];
            pz = drawnSpot[1];
        }
        if (u.alive()) {
            u.turn(u.act == Unit.Act.WALK, frameTime);
        }
        boolean fights = u.shownAct == Unit.Act.ATTACK && !u.hunting;
        arms(u, fights);
        if (fights && u.alive()) {
            lastBlow = idleClock;
        }
        boolean alarmed = u instanceof Settlement.Villager && ((Settlement.Villager) u).home.alarm > 0f;
        if (u.shownAct != Unit.Act.IDLE || u.ready > 0f || u.showsReaction() || alarmed) {
            u.stood = -1f;
        } else if (u.stood < 0f) {
            u.stood = idleClock;
        }
        u.ready = u.shownAct == Unit.Act.WALK ? 0f : fights ? Math.min(1f, u.ready + frameTime / ON_GUARD)
                : Math.max(0f, u.ready - frameTime / AT_EASE);
        if (fights && u.alive() && u.target != null && u.weapon != Settlement.Weapon.BOW
                && !(u instanceof Warband.Captain && ((Warband.Captain) u).mounted())) {
            // Into the blow with his whole weight and out of its reach again,
            // and never quite still between: a little to this side and that.
            float dx = u.target.x - u.x, dz = u.target.z - u.z, d = (float) Math.sqrt(dx * dx + dz * dz);
            if (d > 0.3f) {
                float at = u.sinceBlow();
                float in = at < -1.6f || at > 2.8f ? 0f : at < 0f ? smooth01(1f + at / 1.6f) : 1f - smooth01(at / 2.8f);
                float back = at > -3.4f && at < -1.2f ? (float) Math.sin((at + 3.4f) / 2.2f * Math.PI) : 0f;
                float along = (LUNGE * in - 0.10f * back) * u.ready / d;
                float side = 0.13f * u.ready * (float) Math.sin(lastRealTime * 1.3f + (System.identityHashCode(u) & 63)) / d;
                px += dx * along - dz * side;
                pz += dz * along + dx * side;
            }
        }
        if (u.alive()) {
            if (u.recoil > 0f) {
                float k = (float) Math.sin(Math.PI * (1f - u.recoil));
                px += u.recoilX * KNOCK * k;
                pz += u.recoilZ * KNOCK * k;
                py -= 0.10f * k;
                u.recoil = Math.max(0f, u.recoil - frameTime * 3.2f);
            }
        } else if (u.recoilX != 0f || u.recoilZ != 0f) {
            float p = Math.min(1f, u.deadDays / 0.06f);
            float fall = FALL * p * (2f - p);
            px += u.recoilX * fall;
            pz += u.recoilZ * fall;
        }
        if (u.reacting > 0f) {
            u.reacting = Math.max(0f, u.reacting - frameTime * (u.reaction == Unit.PARRY ? 3.0f : 2.6f));
        }
        // A figure just struck blinks pale: alpha past one tells the sprite
        // shader how much (see Sprite.frag). Not while fading away.
        float a = alpha;
        if (u.flash > 0f) {
            if (alpha >= 1f) {
                a = 1f + u.flash * 0.85f;
            }
            u.flash = Math.max(0f, u.flash - 0.18f);
        }
        Frame shown = null;
        Walls.Over over = u.alive() && !(u instanceof Warband.Captain) ? walls.of(u) : null;
        if (over != null) {
            px += over.dx;
            pz += over.dz;
            py += over.up;
            if (over.over >= 0f && !u.showsReaction()) {
                Figure.Body body = u instanceof Settlement.Villager ? Figure.Body.MAN
                        : u instanceof Warband.Soldier && ((Warband.Soldier) u).cloak ? Figure.Body.CLOAKED : Figure.Body.SOLDIER;
                shown = sprites.figure(body, Figure.Item.NONE).frame(Figure.Anim.CLIMB, Unit.heading(u.turned, u.facing),
                        over.over * Figure.Anim.CLIMB.cycle);
            }
        }
        batch.add(shown != null ? shown : frameOf(u), px, py, pz, FIGURE_SCALE,
                colour.r, colour.g, colour.b, a, LIFT_FIGURE);
    }

    /** Villages just taken, and the real time each was taken at. */
    private final java.util.Map<Settlement, Float> taken = new java.util.HashMap<>();
    /** How long the captor's pennants fly from the roofs, in seconds. */
    private static final float CELEBRATE = 25f;

    /**
     * Marks a village as just taken: its banner is run up the pole afresh
     * in the new colours, and pennants fly from every roof for a while.
     */
    public void celebrate(Settlement s, float realTime) {
        taken.put(s, realTime);
    }

    private void structures(BattleMap map, Settlement s, float realTime) {
        if (s.centre == Settlement.Centre.WELL) {
            well(map, s);
        } else if (squares != null) {
            squares.monument(s);
        } else {
            batch.add(sprites.monument(), s.x, map.elevationAt(s.x, s.z), s.z, 1f, Sprites.SCENERY, LIFT_SMALL);
        }

        Float since = taken.get(s);
        float age = since == null ? Float.MAX_VALUE : realTime - since;
        if (age > CELEBRATE) {
            taken.remove(s);
            age = Float.MAX_VALUE;
        }
        if (s.owner != Faction.NEUTRAL) {
            float bx = s.x + 3.2f, bz = s.z + 3.2f;
            // Run up afresh: the new banner climbs the pole over two seconds.
            float raise = age == Float.MAX_VALUE ? 1f : smooth01(age / 2f);
            batch.add(sprites.banner((int) air.flap() + s.id * 3), bx, map.elevationAt(bx, bz), bz,
                    Math.max(0.05f, raise), s.owner.colour(), 0.4f);
            if (age != Float.MAX_VALUE) {
                // Pennants on the roofs, put up one house after another,
                // taken down together at the end.
                float down = 1f - smooth01((age - (CELEBRATE - 3f)) / 3f);
                int k = 0;
                for (Settlement.House h : s.houses) {
                    if (h.ruined || h.burning > 0f) {
                        continue;
                    }
                    float up = smooth01((age - 1.2f - k * 0.35f) / 0.8f) * down;
                    k++;
                    if (up <= 0.02f) {
                        continue;
                    }
                    float roof = solid(h) ? Cottages.plan(s, h).top() : h.kind == Settlement.HouseKind.COTTAGE ? 2.7f : 3.5f;
                    batch.add(sprites.banner((int) (air.flap() * 1.2f) + k * 5), h.x, map.elevationAt(h.x, h.z) + roof,
                            h.z, 0.55f * up, s.owner.colour(), 0.6f);
                }
            }
        }

        palisade(map, s);
        boolean sells = s.prosperity > 0.4f && s.population() > 0;
        if (squares != null) {
            // In an alarm the goods are carried in; the stall stays where it is.
            squares.stall(s, sells, s.alarm <= 0f && trades());
        }
        if (sells && s.alarm <= 0f) {
            // A village doing well by its market has a stall on its own square.
            float sx = s.x + Bazaar.SQUARE_X, sz = s.z + Bazaar.SQUARE_Z;
            if (squares == null) {
                batch.add(sprites.stall(), sx, map.elevationAt(sx, sz), sz, 1f, Sprites.SCENERY, LIFT_SMALL);
            }
            stallFolk(bazaar.square(s, sx, sz), s.prosperity > 0.7f ? 2 : 1, villagerCloth(s.owner), map, realTime);
        }

        household(map, s);
        for (Settlement.House h : s.houses) {
            float ground = map.elevationAt(h.x, h.z);
            HouseWorks.Work work = works.of(h);
            boolean busy = HouseWorks.busy(h, work);
            if (solid(h)) {
                Household.Home home = busy || h.ruined ? null : household.home(s, h);
                float ice = h.burning > 0f ? 0f : Math.max(0f, Math.min(1f, (snowLies - 0.30f) * 3f)), shut = home == null ? 0f : home.shut;
                cottages.show(s, h, busy ? work : null, h.kind == Settlement.HouseKind.BARN ? lamps < 0.1f && s.population() > 0 ? 1f : 0f : home == null ? 0f : home.ajar, shut, ice);
                if (busy && work.built < 1f) {
                    builders(s, h, work, map);
                } else if (!busy && !h.ruined) {
                    doorLight(h, home, ground, realTime);
                    windows(s, h, ground, shut);
                }
            } else if (busy) {
                between(s, h, work, ground, map);
            } else {
                batch.add(houseFrame(s, h), h.x, ground, h.z, 1f, Sprites.SCENERY, LIFT_HOUSE);
                float shut = h.ruined ? 0f : fittings(s, h, ground, realTime);
                windows(s, h, ground, shut);
            }
            // How high it burns is kept by followFires, in view or not.
            float up = blaze.isEmpty() ? 0f : blaze.getOrDefault(h, 0f);
            if (up > 0.02f) {
                flames(s, h, ground, realTime, up, work == null ? 0f : work.burnt);
            } else if (busy) {
                // Nobody has lit a hearth in it yet.
                continue;
            } else if (h.kind == Settlement.HouseKind.HALL) {
                atWork(s, h, ground, realTime, map);
            } else if (!h.ruined && (h.kind == Settlement.HouseKind.COTTAGE || h.kind == Settlement.HouseKind.LONGHOUSE && solid(h)) && smoke != null) {
                // Hearth smoke from the chimney itself: a thin wisp on a
                // summer noon, a thick column over every roof in winter,
                // laid flat in a gale.
                chimney(s, h, vent);
                if (solid(h)) {
                    float[] from = Cottages.plan(s, h).vent(h.variant & 3);
                    place(s, h, new double[]{from[0], from[1], from[2]}, vent);
                }
                smoke.column(h.x + vent[0], ground + vent[1], h.z + vent[2], 1f,
                        (h.variant * 0.37f + s.id * 0.13f + h.x * 0.01f) % 1f,
                        hearth > 0.75f ? 6 : 5, 0.55f + 0.30f * hearth,
                        0.38f + 0.37f * hearth, 0.88f, 0f);
            }
        }
    }

    private final HouseWorks works = new HouseWorks();
    private final List<float[]> collapses = new java.util.ArrayList<>();

    /** Roofs and walls come down in fires since the last call: {x, z, 1 a roof or 2 the walls}. */
    public List<float[]> drainCollapses() {
        List<float[]> out = new java.util.ArrayList<>(collapses);
        collapses.clear();
        return out;
    }

    private float daysPassed;

    private Frame openFrame(Settlement s, Settlement.House h, boolean raised) {
        int orientation = Unit.direction(s.x - h.x, s.z - h.z);
        return h.kind == Settlement.HouseKind.HALL && h.trade != null ? sprites.open(null, 0, h.trade.ordinal(), orientation, raised)
                : sprites.open(KINDS[h.kind.ordinal()], s.style == null ? 0 : s.style.ordinal(), h.variant, orientation, raised);
    }

    private Frame wholeFrame(Settlement s, Settlement.House h, boolean ruined) {
        int orientation = Unit.direction(s.x - h.x, s.z - h.z);
        return h.kind == Settlement.HouseKind.HALL && h.trade != null ? sprites.hall(h.trade.ordinal(), orientation, ruined)
                : sprites.house(KINDS[h.kind.ordinal()], s.style == null ? 0 : s.style.ordinal(), h.variant, orientation, ruined);
    }

    /**
     * A house on its way down or up: one picture whole, and over it what is
     * left, or there is already, of another.
     */
    private void between(Settlement s, Settlement.House h, HouseWorks.Work w, float ground, BattleMap map) {
        final float over = LIFT_HOUSE + 0.04f, half = 0.55f;
        if (w.built < 1f) {
            boolean roofing = w.built >= half;
            Frame under = roofing ? openFrame(s, h, true) : null;
            if (under != null) {
                batch.add(under, h.x, ground, h.z, 1f, Sprites.SCENERY, LIFT_HOUSE);
                batch.add(wholeFrame(s, h, false), h.x, ground, h.z, 1f, Sprites.SCENERY, over);
                batch.part(FrameBatch.RISING, 0.34f + 0.66f * (w.built - half) / (1f - half));
            } else {
                if (!w.fresh) {
                    // The ashes are cleared as the walls go up.
                    batch.add(wholeFrame(s, h, true), h.x, ground, h.z, 1f, Sprites.SCENERY, LIFT_HOUSE - 0.04f);
                    batch.part(FrameBatch.SCORCHED, w.built / half);
                }
                batch.add(openFrame(s, h, true), h.x, ground, h.z, 1f, Sprites.SCENERY, over);
                batch.part(FrameBatch.RISING, 0.10f + 0.90f * w.built / half);
            }
            builders(s, h, w, map);
            return;
        }
        float how = h.burning > 0f || h.ruined ? FrameBatch.BURNING : FrameBatch.SCORCHED;
        boolean roof = w.burnt < half;
        batch.add(roof ? openFrame(s, h, false) : wholeFrame(s, h, true), h.x, ground, h.z, 1f, Sprites.SCENERY, LIFT_HOUSE);
        batch.add(roof ? wholeFrame(s, h, false) : openFrame(s, h, false), h.x, ground, h.z, 1f, Sprites.SCENERY, over);
        batch.part(how, roof ? w.burnt / half : (w.burnt - half) / (1f - half));
    }

    /** Where the builders stand, in the house's own axes, and which way they face. */
    private static final double[][] BUILD_AT = {{-0.9, 0, 2.9}, {3.0, 0, 1.3}}, BUILD_LOOK = {{0.2, 0, -1}, {-1, 0, -0.2}};

    private void builders(Settlement s, Settlement.House h, HouseWorks.Work w, BattleMap map) {
        boolean on = s.population() > 0 && s.alarm <= 0f && s.feastLeft <= 0f;
        w.crew = Math.max(0f, Math.min(1f, w.crew + (on ? frameTime : -frameTime) * 0.9f));
        if (w.crew <= 0f) {
            return;
        }
        float before = w.struck;
        w.struck += halted ? 0f : frameTime;
        for (int k = 0; k < Math.min(2, s.population()); k++) {
            place(s, h, BUILD_LOOK[k], aside);
            int dir = Unit.direction(aside[0], aside[2]);
            double[] stand = BUILD_AT[k];
            if (solid(h)) {
                Joinery plan = Cottages.plan(s, h);
                stand = new double[]{stand[0] + (k == 1 ? plan.halfX - 1.83 : 0), 0, stand[2] + plan.halfZ - 1.36};
            }
            place(s, h, stand, aside);
            float x = h.x + aside[0], z = h.z + aside[2];
            if (map.isWater(Math.round(x), Math.round(z))) {
                continue;
            }
            // Eight ticks to a stroke of the hammer; the two are not in step.
            float speed = 7.2f + 1.1f * k, off = 3.7f * k, time = w.struck * speed + off;
            if (Math.floor((before * speed + off) / 8f) != Math.floor(time / 8f)) {
                hear(k == 0 ? Sfx.Cue.HAMMER : Sfx.Cue.ADZE, x, z, k == 0 ? 0.40f : 0.8f);
            }
            batch.add(sprites.figure(Figure.Body.MAN, k == 0 ? Figure.Item.HAMMER : Figure.Item.AXE).frame(Figure.Anim.WORK, dir, time), x, map.elevationAt(x, z), z, FIGURE_SCALE,
                    fade(tint(villagerCloth(s.owner), s.id + 5 + k), w.crew), LIFT_FIGURE);
        }
    }

    private Churchyards churchyards;
    private final Mourners mourners = new Mourners();

    public void setChurchyards(Churchyards yards) {
        churchyards = yards;
    }

    /** Strokes of the bell at a funeral since the last call: {x, z}. */
    public List<float[]> drainTolls() {
        return mourners.drainTolls();
    }

    /** For tests: at the funeral of a village which part it is at, -1 for none; mourners; visitors at the graves. */
    public int[] mourning(Settlement s) {
        Churchyards.Yard y = churchyards.of(s);
        Mourners.Grief g = y == null ? null : mourners.update(y, null, 0f, true, 0f, 1f, 1f);
        return g == null ? new int[]{-2, 0, 0} : new int[]{g.funeral == null ? -1 : g.funeral.part, g.funeral == null ? 0 : g.funeral.people.size(), g.visitors.size()};
    }

    /** What people wear to a funeral. */
    private static final ColorRGBA BLACK = new ColorRGBA(0.20f, 0.19f, 0.21f, 1f);

    private void graves(BattleMap map, List<Settlement> villages, float realTime) {
        if (churchyards == null) {
            return;
        }
        boolean autumn = season == com.crownandblade.core.GameClock.Season.AUTUMN;
        float seconds = halted ? 0f : frameTime * Math.min(2f, pace);
        Mourners.Funeral shown = null;
        for (Settlement s : villages) {
            Churchyards.Yard y = churchyards.of(s);
            if (y == null) {
                continue;
            }
            boolean near = seen(y.x, y.z, 14f);
            Mourners.Grief g = mourners.update(y, map, seconds, near, night, Math.max(rain, snowFalls), autumn ? 2f : 1f);
            if (!near) {
                continue;
            }
            if (g.funeral != null) {
                shown = g.funeral.carried ? g.funeral : shown;
                for (Mourners.Person p : g.funeral.people) {
                    boolean kneels = p.kneels && g.funeral.part == 1 && !p.walking;
                    mourner(map, p, BLACK, kneels ? Math.min(p.at / Haunts.DOWN, 1f) * 9.99f + (p.at > Haunts.DOWN ? 0.01f + (p.at - Haunts.DOWN) * 3.2f % 14f : 0f) : -1f, realTime);
                }
            }
            for (Mourners.Person p : g.visitors) {
                float up = 2 * Haunts.DOWN + p.stays - p.at;
                mourner(map, p, villagerCloth(s.owner), p.walking || p.at <= 0f || p.back ? -1f : p.at < Haunts.DOWN ? p.at / Haunts.DOWN * 9.99f
                        : up < Haunts.DOWN ? Math.max(0f, up) / Haunts.DOWN * 9.99f : 10f + (p.at - Haunts.DOWN) * 3.2f % 14f, realTime);
            }
            if (night > 0.15f && flames != null && rain < 0.5f) {
                // A light or two on the graves; in autumn on nearly all that have a lamp.
                int lit = 0;
                for (float[] l : churchyards.lamps(y)) {
                    if (l[3] * 17f % 1f > (autumn ? 0.85f : 0.30f) || !seen(l[0], l[2], 1f)) {
                        continue;
                    }
                    lit++;
                    float k = Math.min(1f, (night - 0.15f) * 4f);
                    flames.tongue(l[0], l[1], l[2], 0.10f, 0.17f * k * (1f + 0.12f * (float) Math.sin(realTime * 7f + l[3] * 40f)), l[3], 0.45f, 0.35f);
                }
                if (lit > 0 && glow != null) {
                    glow.pool(y.x, map.elevationAt(y.x, y.z), y.z, 2.2f + 0.14f * lit, Math.min(0.42f, 0.10f + 0.03f * lit) * Math.min(1f, night * 1.5f), realTime, (y.x * 0.07f) % 1f);
                }
            }
        }
        if (shown != null) {
            churchyards.bier(shown.bx, map.elevationAt(shown.bx, shown.bz), shown.bz, shown.dx, shown.dz, shown.up, true);
        } else if (bierShown) {
            churchyards.bier(0f, 0f, 0f, 1f, 0f, 0f, false);
        }
        bierShown = shown != null;
    }

    private boolean bierShown;

    /** @param kneels the picture of kneeling he is at, below nought for none */
    private void mourner(BattleMap map, Mourners.Person p, ColorRGBA cloth, float kneels, float realTime) {
        if (p.seen <= 0f) {
            return;
        }
        p.turned = p.course.turn(p.turned, p.facing, p.x, p.z, p.walking, frameTime);
        Figure.Anim anim = p.walking ? Figure.Anim.WALK : kneels >= 0f ? Figure.Anim.KNEEL : Figure.Anim.IDLE;
        float time = p.walking ? p.walked * Unit.FRAMES_PER_UNIT : kneels >= 0f ? kneels : realTime * 1.4f + p.look;
        batch.add(sprites.figure(FOLK[p.look & 3], Figure.Item.NONE).frame(anim, Unit.finely(p.turned, p.facing), time), p.x, map.elevationAt(p.x, p.z), p.z, FIGURE_SCALE,
                fade(tint(cloth, p.look), Math.min(1f, p.seen)), LIFT_FIGURE);
    }

    private final Crews crews = new Crews();
    private BridgeMesh timberwork;
    /** Chips off an adze since the last call: {x, z, how high over the ground, how many}. */
    private final List<float[]> chips = new java.util.ArrayList<>();

    /** What is going up in timber, for the men at work on it. */
    public void setTimberwork(BridgeMesh mesh) {
        timberwork = mesh;
    }

    public List<float[]> drainChips() {
        if (chips.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<float[]> out = new java.util.ArrayList<>(chips);
        chips.clear();
        return out;
    }

    private void crews(BattleMap map) {
        if (timberwork == null) {
            return;
        }
        for (Crews.Gang g : crews.update(timberwork.works(), halted ? 0f : frameTime * Math.min(2f, pace), night > 0.55f || Math.max(rain, snowFalls) > 0.7f)) {
            if (g.there <= 0f) {
                continue;
            }
            ColorRGBA cloth = villagerCloth(g.village.owner);
            float before = g.struck - (halted ? 0f : frameTime * Math.min(2f, pace));
            for (int k = 0; k < 2; k++) {
                float[] at = k == 0 ? g.work.strikes : g.work.hews;
                if (at == null || !seen(at[0], at[2], 3f)) {
                    continue;
                }
                float speed = 7.0f + 0.9f * k + 0.1f * (g.look % 5), off = 3.7f * k + g.look, time = g.struck * speed + off;
                int dir = Unit.direction(at[3], at[4]);
                // A few strokes, and a look at what he has done.
                float round = time / 8f % (k == 0 ? 7f : 9f);
                boolean rests = round > (k == 0 ? 5f : 7f);
                if (!rests && g.there > 0.5f && Math.floor((before * speed + off) / 8f) != Math.floor(time / 8f)) {
                    hear(k == 0 ? Sfx.Cue.HAMMER : Sfx.Cue.ADZE, at[0], at[2], k == 0 ? 0.40f : 0.8f);
                    if (chips.size() < 32) {
                        chips.add(new float[]{at[0] + at[3] * 0.62f, at[2] + at[4] * 0.62f, k == 0 ? at[1] - map.groundAt(at[0], at[2]) + 0.15f : 0.62f, k == 0 ? 1f : 3f});
                    }
                }
                Figure.Item tool = k == 0 ? Figure.Item.HAMMER : Figure.Item.AXE;
                Frame f = rests && k == 1 ? sprites.figure(Figure.Body.MAN, tool).frame(Figure.Anim.IDLE, dir, g.struck * 1.6f)
                        : rests ? sprites.figure(Figure.Body.MAN, tool).frame(Figure.Anim.WORK, dir, 0f)
                        : sprites.figure(Figure.Body.MAN, tool).frame(Figure.Anim.WORK, dir, time);
                batch.add(f, at[0], at[1], at[2], FIGURE_SCALE, fade(tint(cloth, g.look + k), g.there), LIFT_FIGURE);
            }
            if (g.work.haul.size() < 2 || !seen(g.x, g.z, 3f)) {
                continue;
            }
            g.turned = g.course.turn(g.turned, g.facing, g.x, g.z, g.walking, frameTime);
            Sprites.FigureSheet sheet = sprites.figure(Figure.Body.MAN, Figure.Item.AXE);
            int dir = Unit.finely(g.turned, g.facing);
            Frame f;
            if (g.walking) {
                f = sheet.frame(g.back ? Figure.Anim.WALK : Figure.Anim.CARRY, dir, g.walked * Unit.FRAMES_PER_UNIT);
            } else {
                // Up from the stack onto the shoulder; at the other end the same backwards.
                float t = Math.max(0f, Math.min(1f, 1f - g.stands / Crews.LIFTS));
                f = sheet.frame(Figure.Anim.LIFT, dir, (g.gone > 0.5f ? 1f - t : t) * 11.99f);
            }
            batch.add(f, g.x, g.y, g.z, FIGURE_SCALE, fade(tint(cloth, g.look + 2), g.there), LIFT_FIGURE);
        }
    }

    /** Mills whose walls are closing over their frame: seconds since. */
    private final java.util.Map<Settlement, Float> closing = new java.util.IdentityHashMap<>();
    private final java.util.Map<Settlement, Boolean> hadMill = new java.util.IdentityHashMap<>();

    /** How far a mill has closed over its frame, 0..1; 1 for one that was there before anybody looked. */
    private float closed(Settlement s) {
        Boolean had = hadMill.put(s, s.mill != null);
        if (s.mill == null) {
            return 0f;
        }
        if (had != null && !had) {
            closing.put(s, 0f);
        }
        Float t = closing.get(s);
        if (t == null) {
            return 1f;
        }
        t += halted ? 0f : frameTime / 4f;
        if (t >= 1f) {
            closing.remove(s);
            return 1f;
        }
        closing.put(s, t);
        return t;
    }

    private final Yard yard = new Yard();

    /** Voices of the hens, geese and pigs since the last call: {0 hen, 1 goose or 2 pig, x, z, how loud}. */
    public List<float[]> drainYardCalls() {
        return yard.drainCalls();
    }

    /** Children and beasts about the square of a village in view. */
    private void yard(BattleMap map, Settlement s, List<Warband> bands, ColorRGBA cloth) {
        boolean stall = s.prosperity > 0.4f && s.alarm <= 0f && s.population() > 0;
        Yard.Life l = yard.update(s, map, halted ? 0f : frameTime * Math.min(2f, pace), stall, night, Math.max(rain, snowFalls * 0.7f),
                snowLies, bands, dogs);
        for (int i = 0; i < l.children.size(); i++) {
            Yard.Child c = l.children.get(i);
            if (c.seen <= 0f) {
                continue;
            }
            if (l.in || c.seen < 1f) {
                // In or out by the nearest door.
                Settlement.House by = null;
                double near = 3.4;
                for (Settlement.House h : s.houses) {
                    double d = Math.hypot(h.x - c.x, h.z - c.z);
                    if (d < near && !h.ruined && h.burning <= 0f) {
                        near = d;
                        by = h;
                    }
                }
                if (by != null) {
                    household.knock(s, by);
                }
            }
            c.turned = c.course.turn(c.turned, c.facing, c.x, c.z, c.running || c.moving && !(l.on && l.game == Yard.Game.RING), frameTime);
            Sprites.FigureSheet sheet = sprites.figure(c.girl ? Figure.Body.GIRL : Figure.Body.BOY, Figure.Item.NONE);
            Figure.Anim anim = Figure.Anim.IDLE;
            float time = lastRealTime * 3f + c.look;
            if (c.act == Yard.Act.THROW) {
                anim = Figure.Anim.THROW;
                time = Math.min(0.999f, c.at / Yard.THROWS) * Figure.Anim.THROW.cycle;
            } else if (c.act == Yard.Act.GLIDE) {
                anim = Figure.Anim.GLIDE;
                time = lastRealTime * 7f + c.look;
            } else if (c.act == Yard.Act.PUSH) {
                anim = Figure.Anim.PUSH;
                time = c.ran * Unit.FRAMES_PER_UNIT / (0.66f * c.size);
            } else if (l.on && l.game == Yard.Game.RING) {
                anim = Figure.Anim.RING;
                time = (l.spin > 0f ? c.ran : -c.ran) * 9f + 8000f;
            } else if (c.running) {
                anim = Figure.Anim.RUN;
                // Two steps of four fifths of his reach, and the flight between them.
                time = c.ran * 8f / (2.35f * c.size);
            } else if (c.moving) {
                anim = Figure.Anim.WALK;
                time = c.ran * Unit.FRAMES_PER_UNIT / (0.66f * c.size);
            } else if (l.on && l.game == Yard.Game.BONES && i < 3) {
                anim = Figure.Anim.SQUAT;
                time = lastRealTime * 6f + i * 2.7f;
            } else if (l.on && l.game == Yard.Game.HENS && i == 0) {
                anim = Figure.Anim.SCATTER;
                time = lastRealTime * 4.5f;
            } else if (l.on && l.game == Yard.Game.WATCH && (c.look & 1) == 0 && ((int) (lastRealTime * 0.4f) + c.look) % 4 == 0) {
                anim = Figure.Anim.WAVE;
                time = lastRealTime * 9f;
            }
            batch.add(sheet.frame(anim, Unit.finely(c.turned, c.facing), time), c.x, map.elevationAt(c.x, c.z), c.z,
                    FIGURE_SCALE * c.size, fade(tint(cloth, c.look), c.seen), LIFT_FIGURE * 0.7f);
        }
        snowWork(map, l);
        for (Yard.Bird b : l.birds) {
            if (b.seen <= 0f) {
                continue;
            }
            b.turned = Unit.turn(b.turned, b.facing, frameTime);
            int beat = (int) (lastRealTime * 5f + b.phase);
            int f = b.fright > 0f && b.moving ? Animals.YARD_FLAPS + ((int) (lastRealTime * 16f + b.phase) & 1)
                    : b.moving ? (int) (b.walked * (b.kind == Animals.Poultry.GOOSE ? 11f : 17f)) % Animals.YARD_WALK
                    : b.pecks ? Animals.YARD_PECK + (beat & 3) : (beat / 7 & 1) == 0 ? Animals.YARD_STANDS : Animals.YARD_LOOKS;
            batch.add(sprites.poultry(b.kind, Unit.heading(b.turned, b.facing), f), b.x, map.elevationAt(b.x, b.z), b.z, b.size * 1.15f,
                    1f, 1f, 1f, b.seen, LIFT_FIGURE * 0.5f);
        }
        for (Yard.Pig p : l.pigs) {
            p.turned = p.course.turn(p.turned, p.facing, p.x, p.z, p.moving, frameTime);
            p.posture.pace = 0.5f;
            p.posture.update(frameTime, p.moving, false, (p.walked - p.drawn) * 13f / p.size, p.rests && !p.moving, 0.7f);
            p.drawn = p.walked;
            if (solid != null) {
                solid.show(l.pigs.indexOf(p) % 2 == 0 ? Beasts.PIG : Beasts.SPOTTED, animOf(p.posture), p.posture.at, p.x, p.z, p.turned, p.facing, 1.45f * p.size, 0f);
                continue;
            }
            batch.add(sprites.pig(animOf(p.posture), Unit.finely(p.turned, p.facing), p.posture.at), p.x, map.elevationAt(p.x, p.z), p.z,
                    1.45f * p.size, 1f, 1f, 1f, 1f, LIFT_FIGURE);
        }
    }

    private final Haunts haunts = new Haunts();

    /** For tests: what is to be seen at an old place; see Haunts. */
    public int[] haunting(com.crownandblade.world.Landmarks.Site site) {
        return haunts.seen(site);
    }

    /** Undyed wool and what the road has made of it. */
    private static final ColorRGBA HABIT = new ColorRGBA(0.58f, 0.50f, 0.40f, 1f);

    private void pilgrims(BattleMap map, Haunts.Shrine s, float realTime) {
        float ground = map.elevationAt(s.stoneX, s.stoneZ);
        int standing = 0;
        for (int k = 0; k < Structures.CANDLES; k++) {
            standing = s.candles[k] > 0f ? k + 1 : standing;
        }
        float size = monuments == null ? 1.3f : Monuments.SLAB;
        if (monuments == null) {
            batch.add(sprites.votive(standing), s.stoneX, ground, s.stoneZ, size, Sprites.SCENERY, LIFT_HOUSE + 0.3f);
        } else {
            monuments.candles(s.site, standing);
        }
        for (int k = 0; k < standing && flames != null; k++) {
            if (s.candles[k] <= 0f) {
                continue;
            }
            // The last of the wax gutters.
            float[] w = Structures.wick(k);
            float left = Math.min(1f, s.candles[k] / 6f), high = (0.21f + 0.03f * (float) Math.sin(realTime * 7f + k * 2.3f)) * (0.45f + 0.55f * left);
            flames.tongue(s.stoneX + w[0] * size, ground + w[1] * size, s.stoneZ + w[2] * size, 0.085f * size, high * size / 1.3f, (k * 0.37f + 0.1f) % 1f, 0.5f, LIFT_HOUSE + 0.6f);
        }
        int burning = s.burning();
        if (glow != null && lamps > 0.05f && burning > 0) {
            glow.pool(s.stoneX, ground, s.stoneZ, 2.0f + 0.22f * burning, (0.16f + 0.035f * burning) * lamps, realTime, (s.stoneX * 0.07f) % 1f);
        }
        for (Haunts.Pilgrim p : s.pilgrims) {
            if (p.seen <= 0f) {
                continue;
            }
            p.turned = p.course.turn(p.turned, p.facing, p.x, p.z, p.walking, frameTime);
            Figure.Body body = p.staff ? (p.look & 1) == 0 ? Figure.Body.MAN : Figure.Body.WOMAN : FOLK[p.look & 3];
            if (!p.staff && p.doing == Haunts.Doing.LIGHTS) {
                // Only these two have the reaching out of a hand.
                body = (p.look & 1) == 0 ? Figure.Body.MAN : Figure.Body.WOMAN;
            }
            Figure.Anim anim = Figure.Anim.IDLE;
            float time = realTime * 1.6f + p.look;
            if (p.walking) {
                anim = Figure.Anim.WALK;
                time = p.walked * Unit.FRAMES_PER_UNIT;
            } else if (p.doing == Haunts.Doing.KNEELS) {
                anim = Figure.Anim.KNEEL;
                float up = 2 * Haunts.DOWN + p.prays - p.at;
                time = p.at < Haunts.DOWN ? p.at / Haunts.DOWN * 9.99f : up < Haunts.DOWN ? Math.max(0f, up) / Haunts.DOWN * 9.99f
                        : 10f + (p.at - Haunts.DOWN) * 3.2f % 14f;
            } else if (p.doing == Haunts.Doing.LIGHTS) {
                anim = Figure.Anim.OFFER;
                time = p.at * 2.4f;
            }
            batch.add(sprites.figure(body, p.staff ? Figure.Item.CROOK : Figure.Item.NONE).frame(anim, Unit.finely(p.turned, p.facing), time),
                    p.x, map.elevationAt(p.x, p.z), p.z, FIGURE_SCALE, fade(tint(HABIT, p.look), Math.min(1f, p.seen)), LIFT_FIGURE);
        }
    }

    private void ravens(BattleMap map, Haunts.Ruin r) {
        float ground = map.elevationAt(r.x, r.z), flyY = (float) Animals.BIRD_FLY_Y * RAVEN;
        for (Haunts.Raven v : r.ravens) {
            int dir = Unit.direction(v.hx, v.hz);
            float x = r.x + v.x, y = ground + v.y, z = r.z + v.z;
            if (v.flies()) {
                boolean glide = Math.sin(v.beat * 0.9f + v.ledge) > 0.45 && r.up > 0.5f;
                batch.add(sprites.bird(true, true, dir, glide ? 0f : v.beat * 11f), x, y - flyY, z, RAVEN, ColorRGBA.White, LIFT_HOUSE + 0.8f);
            } else {
                batch.add(sprites.bird(true, false, dir, v.pose), x, y - 0.06f, z, RAVEN, ColorRGBA.White, LIFT_HOUSE + 0.8f);
            }
        }
        for (float[] c : haunts.drainCalls()) {
            hear(Sfx.Cue.RAVEN, c[0], c[1], c[2]);
        }
    }

    private static final float RAVEN = 1.35f;

    private Pastures pastures;

    public void setPastures(Pastures all) {
        pastures = all;
    }

    /** The sheep in a village's fold, and the old man who minds them. */
    private void fold(BattleMap map, Settlement s, List<Warband> bands, float realTime) {
        Pastures.Fold f = pastures == null ? null : pastures.of(s);
        if (f == null || !seen(f.x, f.z, 7f)) {
            return;
        }
        float seconds = halted ? 0f : frameTime * Math.min(2f, pace);
        boolean trouble = s.population() == 0 || Haunts.troubled(bands, f.x, f.z, 12f), late = night > 0.45f;
        f.live(seconds, s.population() == 0 ? 0 : late || snowLies > 0.3f || Math.max(rain, snowFalls) > 0.6f ? 7 : 3, night > 0.7f);
        for (Pastures.Ewe e : f.flock) {
            if (e.seen <= 0f) {
                e.drawn = e.walked;
                continue;
            }
            float size = (e.lamb ? 0.62f : 1f) * ANIMAL_SCALE;
            e.turned = e.course.turn(e.turned, e.facing, e.x, e.z, e.moving, frameTime);
            e.posture.update(seconds, e.moving, false, (e.walked - e.drawn) * Animals.ticks(Animals.Beast.SHEEP, false, size), late && !e.moving, 0.6f);
            e.drawn = e.walked;
            if (solid != null) {
                if (e.seen > 0.5f) {
                    solid.show(e.lamb ? Beasts.LAMB : f.flock.indexOf(e) == 1 ? Beasts.RAM : f.flock.indexOf(e) == 4 ? Beasts.BROWN : Beasts.SHEEP, animOf(e.posture), e.posture.at, e.x, e.z, e.turned, e.facing, size, 0f);
                }
                continue;
            }
            batch.add(sprites.sheep(animOf(e.posture), Unit.finely(e.turned, e.facing), e.posture.at), e.x, map.elevationAt(e.x, e.z), e.z, size, fade(ColorRGBA.White, Math.min(1f, e.seen)),
                    LIFT_FIGURE * size);
        }
        f.call -= seconds;
        if (f.call <= 0f) {
            f.call = 7f + 16f * f.rng.nextFloat();
            if (!late && s.population() > 0) {
                hear(Sfx.Cue.BLEAT, f.x, f.z, 0.45f);
            }
        }
        boolean out = !trouble && !late && s.alarm <= 0f && Math.max(rain, snowFalls) < 0.6f;
        f.there = Math.max(0f, Math.min(1f, f.there + (out ? seconds : -seconds) * 0.7f));
        if (f.there > 0f) {
            // Now leaning on his crook at the gate, now sitting by it with his pipe.
            float round = (realTime + s.id * 13f) % 70f;
            boolean sits = round > 40f;
            float in = Math.min(1f, Math.min(sits ? round - 40f : round, sits ? 70f - round : 40f - round) * 1.4f);
            float[] p = f.at(Pastures.PEN + 0.75f, sits ? -1.5f : -0.85f);
            int dir = Unit.direction(f.x - p[0], f.z - p[1]);
            batch.add(sprites.figure(Figure.Body.MAN, Figure.Item.CROOK).frame(sits ? Figure.Anim.PIPING : Figure.Anim.LEAN, dir, realTime * (sits ? 4.5f : 2.2f)), p[0], map.elevationAt(p[0], p[1]), p[1], FIGURE_SCALE,
                    fade(tint(villagerCloth(s.owner), s.id + 4), f.there * in), LIFT_FIGURE);
        }
    }

    private Windmills windmills;

    public void setWindmills(Windmills all) {
        windmills = all;
    }

    /** The miller at his windmill, white with flour: sacks to carry up, and the whole mill to turn when the wind goes round. */
    private void windmill(Settlement s, float realTime) {
        Windmills.Mill m = windmills == null ? null : windmills.of(s);
        if (m == null || !seen(m.x, m.z, 11f)) {
            return;
        }
        for (float[] p : windmills.passed()) {
            if (p[0] == m.x && p[1] == m.z) {
                hear(Sfx.Cue.VANE, m.x, m.z, Math.min(1f, 0.35f + 0.45f * p[2]));
            }
        }
        if (m.there <= 0f) {
            return;
        }
        Frame f;
        float steps = m.done * Windmills.WALKS * Windmills.SIZE * Unit.FRAMES_PER_UNIT;
        Sprites.FigureSheet with = sprites.figure(Figure.Body.MAN, Figure.Item.HOE), bare = sprites.figure(Figure.Body.MAN, Figure.Item.NONE);
        switch (m.act) {
            case LIFT:
                f = with.frame(Figure.Anim.LIFT, m.facing, Math.min(11.99f, m.done / Windmills.LIFTS * 11.99f));
                break;
            case IN:
            case WITHIN:
                f = with.frame(Figure.Anim.CARRY, m.facing, steps);
                break;
            case REST:
                f = bare.frame(Figure.Anim.IDLE, m.facing, realTime * 3f);
                break;
            case PUSH:
                f = bare.frame(Figure.Anim.WALK, m.facing, m.done * 0.95f * Unit.FRAMES_PER_UNIT);
                break;
            default:
                f = bare.frame(Figure.Anim.WALK, m.facing, steps);
        }
        batch.add(f, m.mx, m.my, m.mz, FIGURE_SCALE, fade(FLOURY, m.there), LIFT_FIGURE);
    }

    private static final ColorRGBA FLOURY = new ColorRGBA(0.95f, 0.92f, 0.86f, 1f);

    private Mines mines;

    public void setMines(Mines all) {
        mines = all;
    }

    /** At an iron mine: one behind the tub, one at the windlass, one who feeds the bloomery its wind and rakes it out. */
    private void miners(BattleMap map, List<Warband> bands, float realTime) {
        if (mines == null) {
            return;
        }
        for (Mines.Mine m : mines.all()) {
            if (!seen(m.x, m.z, 14f)) {
                continue;
            }
            m.calm = !Haunts.troubled(bands, m.x, m.z, 14f);
            float seed = (m.x * 0.071f) % 1f;
            ColorRGBA cloth = villagerCloth(m.village.owner);
            if (m.lantern != null && glow != null && lamps > 0.05f && m.live) {
                glow.pool(m.lantern[0], map.groundAt(m.lantern[0], m.lantern[2]), m.lantern[2], 3.4f, 0.30f * lamps, realTime, seed);
            }
            for (float[] n : m.noises) {
                hear(Sfx.Cue.values()[(int) n[0]], n[1], n[2], n[3]);
            }
            m.noises.clear();
            if (m.there > 0f && m.pusher[3] > 0f) {
                float[] p = m.pusher;
                batch.add(sprites.figure(Figure.Body.MAN, Figure.Item.NONE).frame(p[5] > 0f ? Figure.Anim.WALK : Figure.Anim.IDLE, (int) p[4], p[5] > 0f ? p[6] * Unit.FRAMES_PER_UNIT : realTime * 3f), p[0], p[1], p[2],
                        FIGURE_SCALE, fade(tint(EARTHY, m.village.id + 1), m.there * p[3]), LIFT_FIGURE);
            }
            if (m.shaft != null && m.there > 0f) {
                float[] p = m.winder;
                batch.add(sprites.figure(Figure.Body.WOMAN, Figure.Item.PAILS).frame(Figure.Anim.CRANK, (int) p[2], m.turns * Figure.Anim.CRANK.cycle), p[0], map.groundAt(p[0], p[1]), p[1], FIGURE_SCALE,
                        fade(tint(cloth, m.village.id + 2), m.there), LIFT_FIGURE + 0.3f);
            }
            if (m.stack == null) {
                continue;
            }
            float ground = map.groundAt(m.stack[0], m.stack[1]);
            if (m.live) {
                float top = ground + Mines.STACK;
                if (smoke != null) {
                    smoke.column(m.stack[0], top + 0.3f, m.stack[1], 1.1f, seed, 10, 0.95f, 0.30f + 0.35f * m.there, 0.42f, 0.25f * lamps);
                }
                if (flames != null) {
                    fire(m.stack[0], top - 0.12f, m.stack[1], 3, 0.42f, 0.55f + 0.65f * m.heat, 0.16f, 0.55f + 0.45f * m.heat, 0.4f, (int) (m.x * 7));
                    if (m.heat > 0.6f) {
                        flames.embers(m.stack[0], top + 0.2f, m.stack[1], 5, 0.2f, 2.4f, seed, realTime);
                    }
                }
                if (glow != null) {
                    glow.pool(m.stack[2], ground, m.stack[3], 3.6f, (0.10f + 0.34f * lamps) * (0.5f + 0.5f * m.heat), realTime, seed);
                }
            }
            if (m.there > 0f) {
                float[] p = m.rakes ? m.raker : m.blower;
                batch.add(sprites.figure(Figure.Body.MAN, m.rakes ? Figure.Item.HOE : Figure.Item.NONE).frame(m.rakes ? Figure.Anim.WORK : Figure.Anim.PUMP, (int) p[2], m.rakes ? realTime * 5.2f : m.blown * Figure.Anim.PUMP.cycle), p[0],
                        map.groundAt(p[0], p[1]), p[1], FIGURE_SCALE, fade(SOOT, m.there * m.shown), LIFT_FIGURE);
            }
        }
    }

    private static final ColorRGBA EARTHY = new ColorRGBA(0.62f, 0.47f, 0.38f, 1f);

    private Woodland woodland;

    public void setWoodland(Woodland woods) {
        woodland = woods;
    }

    /** The charcoal burners: a white smoke by day and night, a glow at the foot of the stack, and a man who may not leave it. */
    private void colliers(BattleMap map, List<Warband> bands, float realTime) {
        if (woodland == null) {
            return;
        }
        for (Woodland.Kiln k : woodland.kilns()) {
            float ground = map.elevationAt(k.x, k.z), seed = (k.x * 0.071f) % 1f;
            if (seen(k.x, k.z, 30f) && smoke != null) {
                smoke.column(k.x, ground + 2.05f, k.z, 0.85f, seed, 12, 1.25f, 0.50f, 0.86f, 0f);
                smoke.column(k.x + 1.4f, ground + 1.1f, k.z - 0.8f, 0.6f, (seed + 0.4f) % 1f, 3, 0.35f, 0.22f, 0.86f, 0f);
            }
            if (!seen(k.x, k.z, 9f)) {
                continue;
            }
            if (glow != null && lamps > 0.05f) {
                glow.pool(k.x, ground, k.z, 4.0f, 0.17f * lamps, realTime, seed);
            }
            boolean on = !Haunts.troubled(bands, k.x, k.z, 11f);
            k.there = Math.max(0f, Math.min(1f, k.there + (halted ? 0f : on ? frameTime : -frameTime) * 0.8f));
            if (k.there <= 0f) {
                continue;
            }
            // He rakes the earth over it where the fire is coming through, and sits down again.
            float round = (realTime + seed * 60f) % 44f;
            boolean rakes = round < 24f && Math.max(rain, snowFalls) < 0.7f;
            float[] p = rakes ? k.by(1.95f, -0.35f) : k.by(0.6f, -2.15f);
            float in = Math.min(1f, Math.min(round < 24f ? round : round - 24f, round < 24f ? 24f - round : 44f - round) * 1.5f);
            int dir = Unit.direction(k.x - p[0], k.z - p[1]);
            batch.add(sprites.figure(Figure.Body.MAN, rakes ? Figure.Item.HOE : Figure.Item.NONE).frame(rakes ? Figure.Anim.WORK : Figure.Anim.SIT, dir, rakes ? realTime * 5.2f : realTime * 1.2f), p[0],
                    map.elevationAt(p[0], p[1]), p[1], FIGURE_SCALE, fade(SOOT, k.there * in), LIFT_FIGURE);
        }
    }

    private static final ColorRGBA SOOT = new ColorRGBA(0.30f, 0.27f, 0.25f, 1f);

    private Jetties jetties;

    public void setJetties(Jetties all) {
        jetties = all;
    }

    /** At a village's jetty: an angler at the end of it, one mending nets on the bank, gulls on the piles. */
    private void jetty(BattleMap map, Settlement s, List<Warband> bands, float realTime) {
        if (jetties == null) {
            return;
        }
        float seconds = halted ? 0f : frameTime * Math.min(2f, pace);
        boolean out = s.population() > 2 && s.alarm <= 0f && s.feastLeft <= 0f && s.sickDays <= 0f && night < 0.4f && Math.max(rain, snowFalls) < 0.5f && snowLies < 0.4f;
        for (Jetties.Jetty j : jetties.of(s)) {
            if (!seen(j.x + j.ox * 3f, j.z + j.oz * 3f, 8f)) {
                continue;
            }
            j.angler = Math.max(0f, Math.min(1f, j.angler + (out ? seconds : -seconds) * 0.7f));
            j.mender = Math.max(0f, Math.min(1f, j.mender + (out && j.rack != null ? seconds : -seconds) * 0.7f));
            ColorRGBA cloth = villagerCloth(s.owner);
            if (j.angler > 0f) {
                float[] p = j.at(j.length - 0.32f, 0f);
                batch.add(sprites.figure(Figure.Body.MAN, Figure.Item.ROD).frame(Figure.Anim.WORK, Unit.direction(j.ox, j.oz), realTime * 2.2f + s.id), p[0], j.deck, p[1], FIGURE_SCALE,
                        fade(tint(cloth, s.id + 7), j.angler), LIFT_FIGURE);
            }
            if (j.mender > 0f) {
                // On the land side of the nets, his face to them and the water.
                float x = j.rack[0] - j.ox * 1.10f, z = j.rack[1] - j.oz * 1.10f;
                batch.add(sprites.figure(Figure.Body.MAN, Figure.Item.NONE).frame(Figure.Anim.MEND, Unit.direction(j.ox, j.oz), realTime * 3.4f + s.id), x, map.elevationAt(x, z), z, FIGURE_SCALE,
                        fade(tint(cloth, s.id + 9), j.mender), LIFT_FIGURE);
            }
            roost(j, j.x, j.water, j.z, j.heads, bands, seconds);
        }
        for (float[] c : haunts.drainCries()) {
            hear(Sfx.Cue.GULL, c[0], c[1], c[2] * 0.6f);
        }
    }

    /** Gulls on whatever stands in the water: two or three, up when somebody comes. */
    private void roost(Object at, float x0, float y0, float z0, List<float[]> heads, List<Warband> bands, float seconds) {
        Haunts.Ruin gulls = haunts.gulls(at, x0, z0, heads, bands, seconds, night);
        if (gulls == null) {
            return;
        }
        for (Haunts.Raven v : gulls.ravens) {
            int dir = Unit.direction(v.hx, v.hz);
            float x = x0 + v.x, y = y0 + v.y, z = z0 + v.z;
            if (v.flies()) {
                int f = Math.sin(v.beat * 0.8f + v.ledge) > 0.1 && gulls.up > 0.5f ? Animals.FOWL_GLIDE : (int) (v.beat * 13f % Animals.FOWL_BEAT);
                batch.add(sprites.fowl(Animals.Fowl.GULL, dir, f), x, y - (float) Animals.BIRD_FLY_Y, z, 1f, ColorRGBA.White, 0.9f);
            } else {
                int f = night > 0.5f ? Animals.FOWL_PREENS : v.pose == 2 ? Animals.FOWL_CALLS : v.pose == 1 ? Animals.FOWL_PREENS : Animals.FOWL_STANDS;
                batch.add(sprites.fowl(Animals.Fowl.GULL, dir, f), x, y, z, 1f, ColorRGBA.White, 0.9f);
            }
        }
    }

    /** How much nearer than the middle of his boat someone in it is drawn: before its far side, behind the near one. */
    private static final float ABOARD = 0.12f;
    private Fleet fleet;
    private Watermills watermills;

    public void setFleet(Fleet all) {
        fleet = all;
    }

    public void setWatermills(Watermills all) {
        watermills = all;
    }

    private Cottages cottages;
    private final java.util.Map<Integer, List<float[]>> cottagePanes = new java.util.HashMap<>();

    public void setCottages(Cottages all) {
        cottages = all;
    }

    private boolean solid(Settlement.House h) {
        return cottages != null;
    }

    private Hearths hearths;

    public void setHearths(Hearths all) {
        hearths = all;
    }

    private Tents tents;
    private Wagons wagons;

    public void setTents(Tents all) {
        tents = all;
    }

    public void setWagons(Wagons all) {
        wagons = all;
    }

    /** How much larger a cart is than in Structures.cart. */
    public static float cartSize() {
        return MULE_SCALE;
    }

    private Bulwarks bulwarks;

    public void setBulwarks(Bulwarks all) {
        bulwarks = all;
    }

    private Squares squares;

    public void setSquares(Squares all) {
        squares = all;
    }

    private Monuments monuments;

    public void setMonuments(Monuments all) {
        monuments = all;
    }

    private Forts forts;

    public void setForts(Forts all) {
        forts = all;
    }

    /** The lookout on the tower of a fort that is held, and the fire up there by night. */
    private void garrison(BattleMap map, com.crownandblade.world.Landmarks.Site l, float realTime) {
        Forts.Fort f = forts.of(l);
        if (f == null || !l.fortified() || !f.kept) {
            return;
        }
        float[] p = Forts.lookout(f);
        Figure.Anim anim = f.walks ? Figure.Anim.WALK : Figure.Anim.IDLE;
        batch.add(sprites.figure(Figure.Body.MAN, Figure.Item.SPEAR).frame(anim, Unit.direction(p[3], p[4]), f.walks ? f.round * Unit.FRAMES_PER_UNIT : realTime * 3f), p[0], p[1], p[2], FIGURE_SCALE, villagerCloth(l.owner), 0.2f);
        if (lamps > 0.1f && Math.max(rain, snowFalls) < 0.8f) {
            float x = f.tx - 0.9f, y = f.walk() + 1.3f, z = f.tz - 0.9f;
            if (flames != null) {
                fire(x, y, z, 4, 0.5f, 0.5f + 0.9f * lamps, 0.18f, lamps, 0.3f, (int) (l.x * 7));
                flames.embers(x, y + 0.6f, z, 6, 0.2f, 2.2f, (l.x * 0.05f) % 1f, realTime);
            }
            if (glow != null) {
                glow.pool(l.x, map.elevationAt(l.x, l.z), l.z, 7f, 0.22f * lamps, realTime, (l.x * 0.03f) % 1f);
            }
        }
    }

    private Fens fens;

    public void setFens(Fens all) {
        fens = all;
    }

    /** The lights over the fens, seen from so near. */
    public void wander(List<Warband> bands, float time, float many, float blaze, float x, float z, float reach) {
        if (fens != null) {
            fens.wander(bands, time, lively(), many, blaze, x, z, reach);
        }
    }

    private Shores shores;

    public void setShores(Shores all) {
        shores = all;
    }

    /** Gulls on the rocks off the coast. */
    private void skerries(List<Warband> bands) {
        if (shores == null) {
            return;
        }
        float seconds = halted ? 0f : frameTime * Math.min(2f, pace);
        for (Shores.Skerry s : shores.skerries()) {
            if (seen(s.x, s.z, 6f)) {
                roost(s, s.x, 0f, s.z, s.heads, bands, seconds);
            }
        }
        for (float[] c : haunts.drainCries()) {
            hear(Sfx.Cue.GULL, c[0], c[1], c[2] * 0.6f);
        }
    }

    private final Revel revel = new Revel();

    /** A village keeps its harvest home; see Revel. */
    public void feast(Settlement s) {
        revel.begin(s);
    }

    /** How loud the players of a village are at their own fire, 0..1. */
    public float feastMusic(Settlement s) {
        Revel.Party p = revel.of(s);
        return p == null ? 0f : Revel.music(p);
    }

    private static final Figure.Anim[] PLAYERS = {Figure.Anim.STRUM, Figure.Anim.TOOTLE, Figure.Anim.DRUMMING};

    private void revel(BattleMap map, Revel.Party p, ColorRGBA cloth, float realTime) {
        for (float[] t : p.things) {
            int what = (int) t[2];
            float ground = map.elevationAt(t[0], t[1]);
            if (hearths != null) {
                hearths.thing(p.village, t, p.laid, lamps > 0.05f);
            } else {
                batch.add(sprites.feast(what), t[0], ground, t[1], 1.25f, fade(ColorRGBA.White, p.laid), LIFT_SMALL * 0.6f);
            }
            if (glow != null && lamps > 0.05f && what == Structures.FEAST_GARLAND) {
                glow.pool(t[0], ground, t[1], 3.2f, 0.30f * lamps * p.laid, realTime, (t[0] * 0.07f) % 1f);
            }
        }
        // Two beats to a step, for all of them alike.
        float beat = p.time / Revel.STEP * 8f;
        for (Revel.Guest g : p.guests) {
            if (g.seen <= 0f) {
                continue;
            }
            Figure.Body body = g.role == Revel.Role.PLAYER ? (g.number & 1) == 0 ? Figure.Body.MAN : Figure.Body.NEIGHBOUR
                    : g.role == Revel.Role.DANCER ? (g.number & 1) == 0 ? (g.look & 1) == 0 ? Figure.Body.MAN : Figure.Body.NEIGHBOUR
                    : (g.look & 1) == 0 ? Figure.Body.WOMAN : Figure.Body.MAID : FOLK[g.look & 3];
            g.turned = g.course.turn(g.turned, g.facing, g.x, g.z, g.moving, frameTime);
            if (g.role == Revel.Role.DANCER && g.there) {
                // Round and round is turned by the dance, not by degrees.
                g.turned = g.facing;
            }
            Figure.Anim anim;
            float time = beat;
            if (g.moving) {
                anim = Figure.Anim.WALK;
                time = g.walked * Unit.FRAMES_PER_UNIT;
            } else if (g.role == Revel.Role.PLAYER) {
                anim = PLAYERS[g.number];
            } else if (g.role == Revel.Role.DANCER) {
                anim = p.time < 4f ? Figure.Anim.IDLE : p.pairs ? Figure.Anim.SWING : Figure.Anim.RING;
            } else if (g.role == Revel.Role.CLAPPER) {
                anim = Figure.Anim.CLAP;
            } else {
                anim = Figure.Anim.TOAST;
                // One toast in five or six seconds, each in his own time; between them the mug rests at his chest.
                float each = 5.2f + 0.37f * (g.look % 4), into = (p.time + g.look * 1.3f) % each;
                time = into < 3.6f ? into / 3.6f * 23.9f : 0f;
            }
            batch.add(sprites.figure(body, Figure.Item.NONE).frame(anim, Unit.finely(g.turned, g.facing), time), g.x, map.elevationAt(g.x, g.z), g.z,
                    FIGURE_SCALE, fade(tint(cloth, g.look), Math.min(1f, g.seen)), LIFT_FIGURE);
        }
    }

    /** Slides seen since the last call, for the ground: {x0, z0, x1, z1, how smooth 0..1}. */
    private final List<float[]> slides = new java.util.ArrayList<>();
    private final List<float[]> snowHits = new java.util.ArrayList<>();

    public List<float[]> drainSlides() {
        List<float[]> out = new java.util.ArrayList<>(slides);
        slides.clear();
        return out;
    }

    /** Snowballs burst since the last call: {x, z, how high}. */
    public List<float[]> drainSnowHits() {
        List<float[]> out = new java.util.ArrayList<>(snowHits);
        snowHits.clear();
        return out;
    }

    /** What the children have made of the snow. */
    private void snowWork(BattleMap map, Yard.Life l) {
        for (float[] h : yard.drainHits()) {
            hear(Sfx.Cue.SNOWBALL, h[0], h[1], 1f);
            if (snowHits.size() < 32) {
                snowHits.add(h);
            }
        }
        for (Yard.Ball b : l.balls) {
            batch.add(sprites.snowman(0, 0), b.x, map.elevationAt(b.x, b.z) + b.up, b.z, 1.1f, ColorRGBA.White, LIFT_FIGURE * 0.8f);
        }
        if (l.ice != null && l.polish > 0f) {
            slides.add(new float[]{l.ice[0], l.ice[1], l.ice[2], l.ice[3], l.polish});
        }
        Yard.Snowman m = l.man;
        if (m == null) {
            return;
        }
        // He sinks as it thaws.
        float left = Math.max(0f, Math.min(1f, (snowLies - 0.10f) / 0.30f)), size = 0.55f + 0.45f * left;
        float ground = map.elevationAt(m.x, m.z);
        if (m.done > 0) {
            batch.add(sprites.snowman(Structures.SNOW_BALLS + m.done - 1, m.look), m.x, ground, m.z, size, fade(ColorRGBA.White, Math.min(1f, left * 4f)), LIFT_SMALL * 0.5f);
        }
        if (m.rolled >= 0f && m.rolled < 1f) {
            int stage = 1 + Math.min(2, (int) (m.rolled * 3f));
            batch.add(sprites.snowman(stage, 0), m.bx, map.elevationAt(m.bx, m.bz), m.bz, (0.9f + 0.1f * (m.rolled * 3f % 1f)) * (m.done == 2 ? 0.8f : 1f),
                    ColorRGBA.White, LIFT_FIGURE * 0.7f);
        }
    }

    private float lamps, night, snowLies, wetness, snowFalls;

    /** How hard it is snowing, 0..1. */
    public void setSnowfall(float falling) {
        snowFalls = falling;
    }

    /** How much brighter than by day fire is drawn; see Daylight. */
    public void setBlaze(float value) {
        if (smoke != null) {
            smoke.setBlaze(value);
        }
        if (flames != null) {
            flames.setBlaze(value);
        }
        if (glow != null) {
            glow.setBlaze(value);
        }
    }

    /** The hour: share of windows lit, how far into the night, and what lies on the ground to catch the light. */
    public void setHour(float lamps, float night, float snow, float wet) {
        this.lamps = lamps;
        this.night = night;
        this.snowLies = snow;
        this.wetness = wet;
    }

    private final NightWatch watch = new NightWatch();
    private int torchesLit;

    /** Torches lit at once: past this many, the light of a host is light enough. */
    private static final int MAX_TORCHES = 44;

    /** How dark it has to be before torches are lit: 0 not yet .. 1 night. */
    private float torchlight() {
        return Math.max(0f, Math.min(1f, (night - 0.25f) / 0.35f));
    }

    /** Where watchmen struck their clappers since the last call: {x, z}. */
    public List<float[]> drainClaps() {
        return watch.drainClaps();
    }

    /** How near a point is to a fire burning on a village green, by the given ear. */
    public float greenFire(com.crownandblade.audio.WorkSounds.Ear ear) {
        return greenLit ? ear.near(greenX, greenZ) : 0f;
    }

    private boolean greenLit;
    private float greenX, greenZ;

    /** The fire on the green and those who sit round it; the watchman on his rounds. */
    private void afterDark(BattleMap map, Settlement s, ColorRGBA cloth, float realTime) {
        if (night <= 0f && lamps <= 0f) {
            return;
        }
        NightWatch.Watch w = watch.of(s, map);
        // They sit out from dusk until most of the lamps are out, unless it rains.
        float evening = rain > 0.25f || lamps < 0.45f ? 0f : Math.min(1f, night * 2f);
        watch.update(w, frameTime, evening, torchlight(), map);
        if (w.fire > 0.02f) {
            float gy = map.elevationAt(w.fireX, w.fireZ), k = w.fire;
            int seed = (int) (w.fireX * 7);
            if (flames != null) {
                fire(w.fireX, gy, w.fireZ, 3, 0.5f + 0.2f * k, 0.5f + 0.9f * k, 0.25f, 0.45f + 0.4f * k, 0.3f, seed);
                flames.embers(w.fireX, gy + 0.6f, w.fireZ, 6, 0.2f, 2.0f, (w.fireX * 0.05f) % 1f, realTime);
                flames.hotAir(w.fireX, gy + 0.9f, w.fireZ, 0.8f, 0.6f * k);
            } else {
                batch.add(sprites.fire((int) (air.flap() * 1.2f)), w.fireX, gy, w.fireZ, 0.75f * k, ColorRGBA.White, 0.3f);
            }
            if (glow != null) {
                glow.pool(w.fireX, gy, w.fireZ, 4.8f, 0.42f * k, realTime, (w.fireX * 0.05f) % 1f);
            }
            if (!greenLit || distance(w.fireX, w.fireZ) < distance(greenX, greenZ)) {
                greenLit = true;
                greenX = w.fireX;
                greenZ = w.fireZ;
            }
            int folk = Math.min(5, 2 + s.population() / 6);
            for (int i = 0; i < folk; i++) {
                // Round the far side of it and the flanks, the near side left
                // open to look in by; they come one after another.
                double a = Math.PI * (0.62 + 1.26 * (i + 0.5) / folk);
                float x = w.fireX + (float) Math.cos(a) * 1.9f, z = w.fireZ + (float) Math.sin(a) * 1.9f;
                float here = Math.max(0f, Math.min(1f, k * (folk + 1) - i));
                if (here <= 0f) {
                    continue;
                }
                Figure.Body body = FOLK[i + seed & 3];
                batch.add(sprites.figure(body, Figure.Item.NONE).frame(Figure.Anim.SIT,
                                Unit.direction(w.fireX - x, w.fireZ - z), realTime * 1.1f + i * 1.3f),
                        x, map.elevationAt(x, z), z, FIGURE_SCALE, fade(tint(cloth, (byte) (i * 5 + seed)), here), LIFT_FIGURE);
            }
        }
        if (w.out > 0.02f && seen(w.x, w.z, 3f)) {
            w.turned = Unit.turn(w.turned, w.facing, frameTime);
            int dir = Unit.heading(w.turned, w.facing);
            float gy = map.elevationAt(w.x, w.z);
            Sprites.FigureSheet sheet = sprites.figure(Figure.Body.MAN, Figure.Item.SPEAR);
            w.stood = w.walking ? -1f : w.stood < 0f ? idleClock : w.stood;
            Frame stirs = stirring(sheet, s.id * 31 + 7, w.stood, dir);
            batch.add(w.walking ? sheet.frame(Figure.Anim.WALK, dir, w.walked * Unit.FRAMES_PER_UNIT)
                            : stirs != null ? stirs : sheet.frame(Figure.Anim.IDLE, dir, realTime * 1.6f),
                    w.x, gy, w.z, FIGURE_SCALE, fade(cloth, w.out), LIFT_FIGURE);
            carried(w.x, gy, w.z, dir, w.out, s.id, realTime);
        }
    }

    private float distance(float x, float z) {
        return (x - viewX) * (x - viewX) + (z - viewZ) * (z - viewZ);
    }

    private static ColorRGBA fade(ColorRGBA c, float alpha) {
        return new ColorRGBA(c.r, c.g, c.b, alpha);
    }

    /**
     * A band by night: every fourth man carries a torch, and a camp has
     * three planted round it. Men lying in wait show no light.
     */
    private void torches(BattleMap map, Warband b, float realTime) {
        float k = torchlight();
        if (k <= 0f || !b.captain.alive()) {
            return;
        }
        if (b.isCamped() && !b.captain.hidden && seen(b.rallyX, b.rallyZ, 8f)) {
            for (int i = 0; i < 3; i++) {
                double a = Math.PI * (0.25 + i * 2 / 3.0) + Math.PI / 3;
                float x = b.rallyX + (float) Math.cos(a) * 6.5f, z = b.rallyZ + (float) Math.sin(a) * 6.5f;
                if (torchesLit < MAX_TORCHES && !SettlementMesh.afloat(map, x, z)) {
                    float gy = map.elevationAt(x, z);
                    batch.add(sprites.torch(true), x, gy, z, 1f, fade(ColorRGBA.White, k), LIFT_FIGURE);
                    alight(x, gy, z, Sprites.TORCH_STAKE, 0f, k, i + b.rallyX, realTime);
                }
            }
        }
        int i = 0;
        for (Warband.Soldier s : b.soldiers()) {
            if ((i++ & 3) != 1 || s.hidden || s.deserted || !s.alive() || s.act == Unit.Act.SIT || s.act == Unit.Act.ATTACK
                    || s.weapon == Settlement.Weapon.BOW || !seen(s.x, s.z, 3f) || SettlementMesh.afloat(map, s.x, s.z)) {
                continue;
            }
            carried(s.x, map.elevationAt(s.x, s.z), s.z, Unit.heading(s.turned, s.facing), k, i, realTime);
        }
    }

    /** A torch held up in the left hand of someone facing {@code dir}. */
    private void carried(float x, float ground, float z, int dir, float k, float seed, float realTime) {
        if (torchesLit >= MAX_TORCHES) {
            return;
        }
        double a = dir * Math.PI / 4;
        float fx = (float) (Math.cos(a) + Math.sin(a)) * 0.70710678f, fz = (float) (Math.cos(a) - Math.sin(a)) * 0.70710678f;
        float px = x + (fz * 0.36f + fx * 0.16f) * FIGURE_SCALE, pz = z + (-fx * 0.36f + fz * 0.16f) * FIGURE_SCALE;
        float hold = 0.92f * FIGURE_SCALE;
        batch.add(sprites.torch(false), px, ground + hold, pz, 1f, fade(ColorRGBA.White, k), LIFT_FIGURE);
        alight(px, ground, pz, hold + 0.95f, 0.1f, k, seed, realTime);
    }

    /** The flame of a torch and the ring of light it goes about in. */
    private void alight(float x, float ground, float z, float height, float lift, float k, float seed, float realTime) {
        torchesLit++;
        // Rain beats it down; wind tears at it.
        float burn = k * (1f - 0.35f * rain);
        if (flames != null) {
            flames.tongue(x, ground + height - 0.12f, z, 0.42f * burn, 0.85f * burn, (seed * 0.271f) % 1f, 0.7f,
                    LIFT_FIGURE + 0.15f + lift);
            flames.embers(x, ground + height + 0.3f, z, 2, 0.08f, 1.5f, (seed * 0.37f) % 1f, realTime);
        }
        if (glow != null) {
            glow.pool(x, ground, z, 2.9f, 0.24f * burn, realTime, (seed * 0.17f) % 1f);
        }
    }

    private final Household household = new Household();

    /** The door and shutters of a house, wherever they are not as in its picture; how far the shutters are to. */
    private float fittings(Settlement s, Settlement.House h, float ground, float realTime) {
        Household.Home home = household.home(s, h);
        float ice = h.burning > 0f || h.kind == Settlement.HouseKind.BARN ? 0f : Math.max(0f, Math.min(1f, (snowLies - 0.30f) * 3f));
        if (home == null || home.ajar <= 0f && home.shut <= 0f && ice <= 0f) {
            return 0f;
        }
        boolean hall = h.kind == Settlement.HouseKind.HALL && h.trade != null;
        Structures.Kind kind = hall ? null : KINDS[h.kind.ordinal()];
        int style = hall || s.style == null ? 0 : s.style.ordinal(), variant = hall ? h.trade.ordinal() : h.variant;
        int o = Unit.direction(s.x - h.x, s.z - h.z);
        int door = Math.round(home.ajar * Structures.AJAR), shutters = Math.round(home.shut * Structures.SHUT);
        Frame hang = ice <= 0f ? null : sprites.fitting(kind, style, variant, o, Structures.ICE);
        if (hang != null) {
            batch.add(hang, h.x, ground, h.z, 1f, fade(Sprites.SCENERY, ice), LIFT_HOUSE + 0.01f);
        }
        Frame f = shutters == 0 ? null : sprites.fitting(kind, style, variant, o, Structures.AJAR + shutters - 1);
        if (f != null) {
            batch.add(f, h.x, ground, h.z, 1f, Sprites.SCENERY, LIFT_HOUSE + 0.02f);
        }
        f = door == 0 ? null : sprites.fitting(kind, style, variant, o, door - 1);
        if (f != null) {
            batch.add(f, h.x, ground, h.z, 1f, Sprites.SCENERY, LIFT_HOUSE + 0.03f);
        }
        doorLight(h, home, ground, realTime);
        return home.shut;
    }

    private void doorLight(Settlement.House h, Household.Home home, float ground, float realTime) {
        if (home != null && glow != null && lamps > 0.1f && home.ajar > 0f && home.sill != null) {
            // Firelight falls out over the step.
            glow.pool(home.sill[0] + home.sill[2] * 0.7f, ground, home.sill[1] + home.sill[3] * 0.7f, 1.7f, 0.20f * home.ajar * lamps, realTime,
                    (h.x * 0.13f) % 1f);
        }
    }

    private float[] sill(Settlement of, Settlement.House h) {
        boolean hall = h.kind == Settlement.HouseKind.HALL && h.trade != null;
        float[] at = h.kind == Settlement.HouseKind.BARN ? null : sprites.sill(hall ? null : KINDS[h.kind.ordinal()],
                hall || of.style == null ? 0 : of.style.ordinal(), hall ? h.trade.ordinal() : h.variant, Unit.direction(of.x - h.x, of.z - h.z));
        if (at == null || !solid(h)) {
            return at;
        }
        // Left of the way it faces is {z, -x} of that.
        float[] door = Cottages.plan(of, h).step();
        return new float[]{at[3] * door[0] + at[2] * door[1], -at[2] * door[0] + at[3] * door[1], at[2], at[3]};
    }

    /** Whether the boulders are laid out as solid rock elsewhere. */
    private boolean rocky;

    public void setRocky(boolean on) {
        rocky = on;
    }

    private Homesteads homesteads;

    public void setHomesteads(Homesteads all) {
        homesteads = all;
        household.homesteads = all;
        revel.homesteads = all;
    }

    /** Lets the gardens and sheds follow the houses and the seasons. */
    public void tend(Settlements settlements, com.crownandblade.core.GameClock.Season now, float through) {
        if (homesteads != null) {
            homesteads.update(settlements, now, through, this::sill);
        }
    }

    private static final float AT_HOME = 34f;

    /** One of the village about the houses: splitting wood at a shed, or hoeing between the beds. */
    private void homestead(BattleMap map, Settlement s, float realTime) {
        Homesteads.Place p = homesteads == null ? null : homesteads.of(s);
        if (p == null || p.pieces.isEmpty()) {
            return;
        }
        float seconds = halted ? 0f : frameTime * Math.min(2f, pace);
        boolean out = s.population() > 3 && s.alarm <= 0f && s.feastLeft <= 0f && s.sickDays <= 0f && night < 0.4f && Math.max(rain, snowFalls) < 0.5f, cold = snowLies > 0.3f || season == com.crownandblade.core.GameClock.Season.WINTER;
        if (p.at == null || p.done > AT_HOME && p.there <= 0f) {
            // On to the next that wants seeing to; nobody hoes in the snow.
            p.at = null;
            p.done = 0f;
            for (int k = 0; k < p.pieces.size() && p.at == null; k++) {
                Homesteads.Piece q = p.pieces.get(++p.turn % p.pieces.size());
                p.at = q.kind == Homesteads.SHED || q.kind == Homesteads.GARDEN && !cold ? q : null;
            }
            if (p.at == null) {
                return;
            }
        }
        p.done += out ? seconds : AT_HOME;
        p.there = Math.max(0f, Math.min(1f, p.there + (out && p.done < AT_HOME ? seconds : -seconds) * 0.9f));
        if (p.there <= 0f || !seen(p.at.x, p.at.z, 4f)) {
            return;
        }
        boolean wood = p.at.kind == Homesteads.SHED;
        float[] at = wood ? p.at.at(1.35f + 0.95f, 0.35f) : p.at.at(0f, p.done % 16f < 8f ? -0.75f : 0.75f), to = wood ? p.at.at(1.35f, 0.35f) : p.at.at(0.66f * (p.done % 8f < 4f ? 1f : -1f), p.done % 16f < 8f ? -0.75f : 0.75f);
        float time = p.done * 6.2f;
        if (wood && Math.floor((time - 4f) / Figure.Anim.WORK.cycle) != Math.floor((time - seconds * 6.2f - 4f) / Figure.Anim.WORK.cycle)) {
            hear(Sfx.Cue.CHOP, at[0], at[1], 0.6f);
        }
        batch.add(sprites.figure(wood ? Figure.Body.MAN : Figure.Body.WOMAN, wood ? Figure.Item.AXE : Figure.Item.HOE).frame(Figure.Anim.WORK, Unit.direction(to[0] - at[0], to[1] - at[1]), time), at[0], map.elevationAt(at[0], at[1]), at[1],
                FIGURE_SCALE, fade(tint(villagerCloth(s.owner), s.id + 5), p.there), LIFT_FIGURE);
    }

    /** Those who step out of their doors, and the washing they hang out. */
    private void household(BattleMap map, Settlement s) {
        boolean cold = season == com.crownandblade.core.GameClock.Season.WINTER || snowLies > 0.2f;
        Household.Life l = household.update(s, map, halted ? 0f : frameTime * Math.min(2f, pace), night, Math.max(rain, snowFalls), cold,
                this::sill);
        for (float[] d : household.drainDoors()) {
            hear(Sfx.Cue.DOOR, d[0], d[1], 1f);
        }
        for (Household.Line line : l.lines) {
            if (line.house.ruined || cold && line.cloths == 0) {
                continue;
            }
            batch.add(sprites.washing(line.way, line.cloths, (int) (air.flap() * 0.8f) + (int) (line.x * 3f)), line.x, map.elevationAt(line.x, line.z),
                    line.z, 1f, ColorRGBA.White, LIFT_SMALL);
        }
        ColorRGBA cloth = villagerCloth(s.owner);
        for (Household.Person p : l.out) {
            if (p.seen <= 0f) {
                continue;
            }
            p.turned = p.course.turn(p.turned, p.facing, p.x, p.z, p.walking, frameTime);
            Figure.Body body = p.female ? (p.look & 1) == 0 ? Figure.Body.WOMAN : Figure.Body.MAID
                    : (p.look & 1) == 0 ? Figure.Body.MAN : Figure.Body.NEIGHBOUR;
            Sprites.FigureSheet sheet = sprites.figure(body, Figure.Item.NONE);
            int dir = Unit.heading(p.turned, p.facing);
            Frame f;
            if (p.walking) {
                f = sheet.frame(Figure.Anim.WALK, Unit.finely(p.turned, p.facing), p.walked * Unit.FRAMES_PER_UNIT);
            } else if (p.line != null && p.at > 0f) {
                // Both arms up to the line, and down for the next thing.
                f = sheet.frame(Figure.Anim.FIDDLE, dir, p.at / Household.HANGS * (Figure.Anim.FIDDLE.cycle - 0.01f));
            } else {
                p.stood = p.stood < 0f ? idleClock : p.stood;
                f = stirring(sheet, System.identityHashCode(p), p.stood, dir);
                f = f != null ? f : sheet.frame(Figure.Anim.IDLE, dir, lastRealTime * 1.6f + p.look);
            }
            batch.add(f, p.x, map.elevationAt(p.x, p.z), p.z, FIGURE_SCALE, fade(tint(cloth, p.look), p.seen), LIFT_FIGURE);
        }
    }

    /** Lamplight behind the shutters of the houses people live in. */
    private void windows(Settlement s, Settlement.House h, float ground, float shut) {
        if (lamps <= 0f || glow == null || h.ruined || h.kind == Settlement.HouseKind.BARN
                || s.population() == 0 || blaze.containsKey(h)) {
            return;
        }
        // Three to a house: a village half empty has dark houses in it.
        int at = s.houses.indexOf(h);
        if (at > 1 + s.population() / 2) {
            return;
        }
        int o = Unit.direction(s.x - h.x, s.z - h.z);
        final int style = s.style == null ? 0 : s.style.ordinal();
        boolean whole = solid(h);
        float[][] panes = whole ? cottagePanes.computeIfAbsent(Cottages.plan(s, h).id() * 8 + (o & 7), k -> Cottages.plan(s, h).panes(o)).toArray(new float[0][])
                : h.kind == Settlement.HouseKind.HALL && h.trade != null ? sprites.panes(h.trade.ordinal(), o)
                : sprites.panes(KINDS[h.kind.ordinal()], style, h.variant, o);
        for (int i = 0; i < panes.length; i++) {
            // Each its own hour to be lit and put out.
            float turn = Math.abs((float) Math.sin(h.x * 12.99f + h.z * 78.23f + i * 3.7f) * 437.58f) % 1f;
            float lit = Math.max(0f, Math.min(1f, (lamps - turn * 0.85f) / 0.12f));
            // Through closed shutters only a chink of it is seen.
            lit *= 1f - 0.7f * shut;
            if (lit > 0f) {
                glow.window(panes[i], h.x, ground, h.z, whole ? panes[i][12] + 0.06f : LIFT_HOUSE + 0.05f, lit, snowLies, wetness);
            }
        }
    }

    /** Trees alight in a forest fire; null or empty when there is none. */
    private List<com.crownandblade.world.Vegetation.Plant> fires;

    public void setFires(List<com.crownandblade.world.Vegetation.Plant> fires) {
        this.fires = fires;
    }

    /** A burning tree: flames up the trunk, a glow on the ground, dark smoke. */
    private void treeFires(BattleMap map, float realTime) {
        if (fires == null) {
            return;
        }
        int smoking = 0;
        for (int i = 0; i < fires.size(); i++) {
            com.crownandblade.world.Vegetation.Plant p = fires.get(i);
            float up = catching(p, 1f);
            if (!seen(p.x, p.z, 10f)) {
                // A forest fire can be hundreds of trees; only those in view
                // take up room among the flames.
                continue;
            }
            float ground = map.elevationAt(p.x, p.z);
            int seed = (int) (p.x * 13 + p.z * 7);
            // Flames up the whole tree, the crown burning hardest.
            for (int k = 0; k < 3; k++) {
                float tx = p.x + (float) Math.cos(seed + k * 2.1) * 0.45f;
                float tz = p.z + (float) Math.sin(seed + k * 2.1) * 0.35f;
                if (flames != null) {
                    // Up the trunk into the crown, the crown burning widest.
                    // Caught at the foot, it climbs: each storey flares up
                    // after the one below it.
                    float here = smooth01(up * 2.2f - k * 0.6f);
                    if (here > 0.02f) {
                        fire(tx, ground + 0.3f + k * 1.9f, tz, 2, (1.2f + 0.5f * k) * (0.5f + 0.5f * here),
                                (2.6f + 0.5f * k) * here, 0.55f, 0.85f, LIFT_HOUSE, seed + k * 5);
                    }
                } else {
                    batch.add(sprites.fire((int) (realTime * 12f) + seed + k * 5), tx, ground + 0.5f + k * 1.25f,
                            tz, 1.5f + 0.35f * k, ColorRGBA.White, LIFT_HOUSE);
                }
            }
            if (flames != null) {
                flames.embers(p.x, ground + 4.2f, p.z, 5, 0.8f, 3.2f * up, (p.x * 0.07f) % 1f, realTime);
                flames.hotAir(p.x, ground + 5.0f, p.z, 2.4f, 0.8f * up);
            }
            if (glow != null) {
                glow.pool(p.x, ground, p.z, 6.5f, 0.38f * up, realTime, (p.x * 0.07f) % 1f);
            }
            // Counted among those in view: by its place in the list, a tree
            // late to catch would never have smoked.
            if (smoke != null && smoking++ < 60) {
                smoke.column(p.x, ground + 6f, p.z, 1.7f, (p.x * 0.07f) % 1f, 5, 1.2f, 0.55f * up, 0.25f, 0.8f * up);
            }
        }
    }

    /** How high each house and tree in view is burning just now, 0..1. */
    private final java.util.Map<Object, Float> blaze = new java.util.IdentityHashMap<>();

    /**
     * Moves a fire's height toward where it should be: a second or two to
     * take hold, a little longer to die down. A fire at nothing is forgotten.
     */
    private float catching(Object what, float target) {
        float now = blaze.getOrDefault(what, 0f);
        float step = frameTime * (target > now ? 0.6f : 0.35f);
        now = target > now ? Math.min(target, now + step) : Math.max(target, now - step);
        if (now <= 0f && target <= 0f) {
            blaze.remove(what);
        } else {
            blaze.put(what, now);
        }
        return now;
    }

    /**
     * Keeps every burning house's fire going whether it is in view or not,
     * so one the camera comes upon is already ablaze. It burns low on its
     * last day; burnt out, the flames sink over the ruin instead of
     * vanishing between two frames.
     */
    private void followFires(Settlement s) {
        for (Settlement.House h : s.houses) {
            if (h.burning > 0f || (!blaze.isEmpty() && blaze.containsKey(h))) {
                catching(h, h.burning > 1f ? 1f : h.burning > 0f ? 0.7f : 0f);
            }
        }
    }

    private void flames(Settlement s, Settlement.House h, float ground, float realTime, float up, float burnt) {
        float broad = solid(h) ? Cottages.plan(s, h).halfX / 1.83f : 1f, rise = solid(h) ? Cottages.plan(s, h).eaves() - 0.15f : 1.3f;
        int seed = (int) (h.x * 13 + h.z * 7);
        // Tongues of flame along the roof, each leaping and sinking on its
        // own clock; the middle ones the tallest.
        for (int k = 0; k < 6; k++) {
            float ox = (float) Math.cos(seed + k * 1.9) * 1.2f;
            float oz = (float) Math.sin(seed + k * 1.9) * 1.0f;
            float leap = 0.85f + 0.25f * (float) Math.sin(realTime * (6.5f + k * 1.3f) + k * 2.1f);
            float y = ground + rise + (k % 2) * 0.9f + (k == 2 || k == 3 ? 0.4f : 0f);
            float size = (1.05f + 0.3f * (k % 3)) * leap;
            if (flames != null) {
                // The shader does the leaping; the size here only sets the
                // tongue, the middle ones the tallest.
                // Spread along the roof as the screen sees it (left to right),
                // so the tongues stand side by side instead of one behind the
                // other, and burn up from the ridge.
                float tall = 1.0f + 0.25f * (k % 3) + (k == 2 || k == 3 ? 0.4f : 0f);
                // It catches at one end and spreads along; as the roof goes the
                // flames sink with it, down between the walls.
                float reach = Math.min(1f, 0.30f + burnt * 3.2f), end = (seed & 1) == 0 ? -1f : 1f;
                float across = ((k / 5f - 0.5f) * reach + (1f - reach) * 0.5f * end) * 3.4f * broad;
                y -= 1.5f * smooth01((burnt - 0.35f) / 0.5f);
                float depth = (float) Math.sin(seed + k * 1.9) * 0.4f;
                flames.tongue(h.x + across * 0.7071f + depth, y - 0.7f, h.z - across * 0.7071f + depth,
                        1.35f * tall * (0.5f + 0.5f * up), 2.9f * tall * up, (seed * 0.131f + k * 0.271f) % 1f, 1f, LIFT_HOUSE + 2.5f);
            } else {
                batch.add(sprites.fire((int) (realTime * 12f) + k * 3), h.x + ox, y, h.z + oz,
                        size, ColorRGBA.White, LIFT_HOUSE + 0.6f);
            }
        }
        if (glow != null) {
            // The fire lights the ground round it, and the light breathes.
            glow.pool(h.x, ground, h.z, 11f, 0.62f * up, realTime, (h.x * 0.07f) % 1f);
        }
        // Smoke and embers start at the front of the roof, where the flames
        // are drawn, so the house picture does not hide them.
        float fx = h.x + 0.55f * LIFT_HOUSE * 0.6f, fy = ground + 0.63f * LIFT_HOUSE * 0.6f;
        float fz = h.z + 0.55f * LIFT_HOUSE * 0.6f;
        if (smoke != null) {
            // A burning roof throws up a thick black column, and a browner
            // one beside it.
            float seedF = (h.x * 0.07f) % 1f;
            smoke.column(fx, fy + 3.0f, fz, 1.4f, seedF, 15, 1.7f, 0.95f * up, 0.16f, up);
            smoke.column(fx + 0.8f, fy + 2.6f, fz - 0.5f, 1.2f, (seedF + 0.37f) % 1f, 10, 1.3f, 0.85f * up, 0.26f, 0.8f * up);
        }
        if (flames != null) {
            flames.embers(fx, fy + 2.2f, fz, Math.round(26 * up), 1.5f, 3.6f, (h.x * 0.07f) % 1f, realTime);
            flames.hotAir(h.x, ground + 3.6f, h.z, 3.2f, up);
        }
    }

    /**
     * Where a cottage's chimney top is, from the house's centre: the baked
     * model puts it 0.75 to one side (by variant) and 0.25 back, turned to
     * the way the house faces.
     */
    /** Life about a trade house: the smith's fire and black smoke, the pale smoke of the fish house. */
    private void atWork(Settlement s, Settlement.House h, float ground, float realTime, BattleMap map) {
        if (h.ruined || h.trade == null || s.population() == 0 || s.alarm > 0f) {
            return;
        }
        float seed = (s.id * 0.17f + h.x * 0.01f) % 1f;
        helper(s, h, map, realTime, seed);
        if (h.trade == Settlement.Craft.MINING) {
            if (smoke != null) {
                place(s, h, solid(h) ? Workshops.FLUE : Structures.FLUE, vent);
                smoke.column(h.x + vent[0], ground + vent[1], h.z + vent[2], 1f, seed, 7, 0.8f, 0.6f, 0.45f, 0.15f);
            }
            place(s, h, solid(h) ? Workshops.FORGE : Structures.FORGE, vent);
            float fx = h.x + vent[0], fz = h.z + vent[2];
            // The bellows: the fire swells and sinks.
            float blow = 0.72f + 0.28f * (float) Math.sin(realTime * 2.4f + seed * 6f);
            if (glow != null) {
                glow.pool(fx, ground, fz, 2.8f, 0.45f * blow, realTime, seed);
            }
            if (flames != null && vent[0] + vent[2] > 0.3f) {
                // Only where the forge is on the near side of the walls.
                fire(fx, ground + vent[1], fz, 2, 0.24f, 0.55f * blow, 0.12f, 0.9f, solid(h) ? 0.25f : LIFT_HOUSE + 0.2f, s.id * 7);
                if (blow > 0.9f) {
                    flames.embers(fx, ground + vent[1] + 0.2f, fz, 4, 0.12f, 1.3f, seed, realTime);
                }
            }
        } else if (h.trade == Settlement.Craft.FISHING && smoke != null) {
            smoke.column(h.x, ground + (solid(h) ? (float) Workshops.VENT[1] : 3.0f), h.z, 1f, seed, 5, 0.6f, 0.34f, 0.92f, 0f);
        }
    }

    /** A point in a house's own axes, turned as the house stands, as an offset in the world. */
    private static void place(Settlement s, Settlement.House h, double[] at, float[] out) {
        double a = Unit.direction(s.x - h.x, s.z - h.z) * Math.PI / 4.0;
        double fx = (Math.cos(a) + Math.sin(a)) * 0.70710678, fz = (Math.cos(a) - Math.sin(a)) * 0.70710678;
        out[0] = (float) (fz * at[0] + fx * at[2]);
        out[1] = (float) at[1];
        out[2] = (float) (-fx * at[0] + fz * at[2]);
    }

    private static void chimney(Settlement s, Settlement.House h, float[] out) {
        if (s.style == Settlement.Style.REED) {
            // No chimney in a reed hut: the smoke finds its way out at the ridge.
            out[0] = 0f;
            out[1] = 3.5f;
            out[2] = 0f;
            return;
        }
        int orientation = Unit.direction(s.x - h.x, s.z - h.z);
        double a = orientation * Math.PI / 4.0;
        // View.facing: the diagonal toward the viewer, turned by a.
        double fx = Math.cos(a) * 0.70710678 + Math.sin(a) * 0.70710678;
        double fz = Math.cos(a) * 0.70710678 - Math.sin(a) * 0.70710678;
        double lx = fz, lz = -fx;
        double cx = (h.variant & 3) % 2 == 0 ? 0.75 : -0.75;
        out[0] = (float) (lx * cx - fx * 0.25);
        out[1] = 3.55f;
        out[2] = (float) (lz * cx - fz * 0.25);
    }

    // ------------------------------------------------------------- colour

    /**
     * Villagers wear homespun with a hint of their lord's colour rather than
     * full livery: a village is a population, not a regiment, and the
     * soldiers among them should stand out.
     */
    private ColorRGBA villagerCloth(Faction owner) {
        ColorRGBA f = owner.colour();
        return clothWork.set(f.r * 0.45f + 0.30f, f.g * 0.45f + 0.24f, f.b * 0.45f + 0.16f, 1f);
    }

    private ColorRGBA tint(ColorRGBA base, int variant) {
        float k = 0.86f + 0.09f * (variant % 4);
        work.set(Math.min(1f, base.r * k), Math.min(1f, base.g * k), Math.min(1f, base.b * k), 1f);
        return work;
    }
}
