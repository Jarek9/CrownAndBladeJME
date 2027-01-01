package com.crownandblade.render.bake;

/**
 * People: a jointed body, the things they hold, and how they move.
 *
 * Every figure is the same skeleton - pelvis, spine, head, two-bone arms and
 * legs - posed per frame and dressed per body type. Animation is authored the
 * way an animator blocks it: feet and hands are placed where they should be,
 * and knees and elbows are solved to reach them. That is what keeps feet
 * planted during a stride and both hands on a hoe through a swing, which are
 * exactly the things hand-drawn frames of a procedural doll get wrong.
 *
 * Model space: y up, the figure faces +z, its left side is +x. Lengths are for
 * a 1.75 tall adult and scaled per body.
 */
public final class Figure {

    public enum Body {
        MAN(1.00), WOMAN(0.95), SOLDIER(1.04), CAPTAIN(1.16),
        /** A soldier in a wool cloak from the villages' flocks. */
        CLOAKED(1.04),
        /** Children of the village, dressed as their elders. */
        BOY(0.66), GIRL(0.64),
        /** Another man and another woman, so that a village is not all of one family. */
        NEIGHBOUR(0.97), MAID(0.93);

        /** The one whose place he takes: what is not drawn for him is taken from there. */
        public Body plain() {
            return this == NEIGHBOUR ? MAN : this == MAID ? WOMAN : this;
        }

        public final double scale;

        Body(double scale) {
            this.scale = scale;
        }
    }

    /** Things held for one gesture only. */
    private enum Prop { LUTE, TABOR, PIPE, MUG }

    public enum Item {
        NONE, HOE, AXE, BOW, ROD, SPEAR, SWORD,
        /** A hunter with no weapon finishes his kill with a belt knife. */
        KNIFE,
        /** Tools held only while at that work: at the harvest, on the threshing floor, at the anvil. */
        SCYTHE, FLAIL, HAMMER,
        /** A shepherd's: a long staff with a hook to it. */
        CROOK,
        /** Two pails on a yoke: empty on the way to the well, full on the way back. */
        PAILS
    }

    /**
     * Each animation is drawn in {@code frames} frames over a cycle that the
     * game measures in {@code cycle} ticks of its animation clock. The two
     * are kept apart so a cycle can be drawn finer - twenty frames of walk
     * instead of eight - without the men marching any faster or slower.
     */
    public enum Anim {
        IDLE(8, 4), WALK(24, 8), CARRY(20, 8), WORK(24, 8), ATTACK(24, 8), DEATH(19, 8), SIT(4, 4),
        ROW(16, 8), ANGLE(18, 8),
        /** The other blow: a backhand cut, an overhand thrust, the left fist. */
        ATTACK2(24, 8),
        /** Staggered by a blow, and turning one aside; both begin and end on guard. */
        HIT(11, 8), PARRY(11, 8),
        /** Knocked over on his back; DEATH goes down on the face. */
        DEATH_BACK(19, 8),
        /** Seen only at one place each, with what they work at: haggling, at a sawhorse, at the bellows, mending a net. */
        OFFER(20, 8), SAW(14, 8), PUMP(16, 8), MEND(14, 8),
        /** At the camp fire: hands held to it, a bowl of pottage, leaning back, putting an edge on a blade, asleep. */
        WARM(16, 8), EAT(22, 8), LOUNGE(8, 4), HONE(14, 8), SLEEP(8, 4),
        /** From sitting on the ground to standing, his weapon taken up; backwards, sitting down. */
        RISE(13, 9),
        /** Up a ladder hand over hand, a leg over the stakes, and down with a jump on the other side. */
        CLIMB(26, 14),
        /** Work again, but the other way about: from the other shoulder, or with a shorter pull. */
        WORK2(20, 8),
        /** A breather in the middle of it, over three strokes: a brow wiped, a back stretched, a blade whetted. */
        PAUSE(28, 24),
        /** Into the first stroke from standing, in the first six ticks; from the last one back, in the other four. */
        TAKE(14, 10),
        /** Down for the load and up with it on the shoulder; backwards, setting it down. */
        LIFT(17, 12),
        /** From the end of the one blow into the other, and back again, without a pause on guard. */
        FLOW(8, 6), FLOW_BACK(8, 6),
        /** From standing at ease to being on guard; backwards, letting the weapon sink. */
        READY(6, 4),
        /** Struck in the body, and from behind; HIT snaps the head back. */
        BENT(11, 8), LURCH(11, 8),
        /** Spun round and down on his left side or his right. */
        DEATH_LEFT(17, 8), DEATH_RIGHT(17, 8),
        /** Out of the saddle, dying, to his left or his right. */
        TUMBLE_LEFT(18, 8), TUMBLE_RIGHT(18, 8),
        /** Children at play: running, dancing sideways hand in hand, squatting over a game, feeding hens, waving. */
        RUN(18, 8), RING(10, 8), SQUAT(10, 8), SCATTER(16, 8), WAVE(6, 8),
        /** A shepherd at his watch: both hands on the crook, and into that; two fingers to his mouth and an arm out for the dog. */
        LEAN(8, 16), LEAN_IN(7, 3), WHISTLE(20, 14),
        /** Sitting in the grass with a pipe, and the pipe put to his mouth. */
        PIPING(12, 16), PIPE_UP(7, 3),
        /** A fisher in his boat: a net drawn in over the side; the rod laid down, the net let go; a drink in between. */
        HAUL(16, 8), STOW(8, 5), LET_GO(8, 5), SWIG(18, 14),
        /** At the crank of a well, both hands on it: one turn. */
        CRANK(20, 8),
        /** Standing about: the weight put on the other leg and a look to either side; and seeing to what he holds, or a stretch. Once through each. */
        EASE(20, 20), FIDDLE(24, 24),
        /** Blowing on his hands and stamping his feet: into it in the first six frames, and a round of twelve. */
        COLD(18, 18),
        /** Children in the snow: down for a handful, pressed, and thrown, once through; sliding along the ice; rolling a ball before them. */
        THROW(24, 24), GLIDE(8, 8), PUSH(24, 8),
        /** At a feast, eight ticks to two beats: dancing in a pair, hands joined; clapping; a mug raised and drunk from, once through. */
        SWING(16, 8), CLAP(8, 4), TOAST(24, 24),
        /** Those who play to it: on a lute, a tabor and a pipe. */
        STRUM(16, 8), DRUMMING(16, 8), TOOTLE(16, 8),
        /** Down on both knees, his staff laid by, in the first ten frames - backwards, up again - and fourteen of praying. */
        KNEEL(24, 24);

        /** A fall: it ends lying still. */
        public boolean falls() {
            return this == DEATH || this == DEATH_BACK || this == DEATH_LEFT || this == DEATH_RIGHT
                    || this == TUMBLE_LEFT || this == TUMBLE_RIGHT;
        }

        /** Most frames any animation has; the sheet's index stride. */
        public static final int MAX_FRAMES = 28;

        /** Pictures all round: twice as many for what is done on the move. */
        public int turns() {
            return this == WALK || this == CARRY || this == RUN ? View.FINE : 8;
        }

        public final int frames;
        public final int cycle;

        Anim(int frames, int cycle) {
            this.frames = frames;
            this.cycle = cycle;
        }
    }

    /** Height of the body this rig is written for, in world units. */
    public static final double HEIGHT = 1.75;

    // ------------------------------------------------------------ palette

    private static final Mat SKIN = Mat.of(0xE2AE86);
    private static final Mat LINEN_FOAM = Mat.of(0xEFE6D0), LUTE_BACK = Mat.of(0x8A5428).as(Mat.Grain.TIMBER), LUTE_FACE = Mat.of(0xD9AE68).as(Mat.Grain.TIMBER);
    private static final Mat TABOR_SIDE = Mat.of(0xA8402E);
    /** Of snow. */
    private static final Mat HANDFUL = Mat.of(0xEDF2F8);
    private static final Mat LIP = Mat.of(0xB0705A), EYE_WHITE = Mat.of(0xF0E8DC);
    private static final Mat HAIR_DARK = Mat.of(0x4E3220).as(Mat.Grain.HAIR);
    private static final Mat HAIR_FAIR = Mat.of(0x9A6A34).as(Mat.Grain.HAIR);
    private static final Mat SCARF = Mat.of(0xE6DDC4).as(Mat.Grain.CLOTH);
    private static final Mat TROUSERS = Mat.of(0x7E6A50).as(Mat.Grain.CLOTH);
    private static final Mat BOOTS = Mat.of(0x644830).as(Mat.Grain.HIDE), SOLE = Mat.of(0x1E1610), HOSE = Mat.of(0x86725A).as(Mat.Grain.CLOTH), CUFF = Mat.of(0x94694A).as(Mat.Grain.HIDE);
    private static final Mat BELT = Mat.of(0x3B2A1B).as(Mat.Grain.HIDE);
    private static final Mat WOOD = Mat.of(0x8E6034).as(Mat.Grain.TIMBER);
    private static final Mat WOOD_DARK = Mat.of(0x6A4526).as(Mat.Grain.TIMBER);
    private static final Mat STEEL = Mat.metal(0xB2B8C2), POLISHED = Mat.metal(0xC4CAD4).as(Mat.Grain.PLATE), FULLER = Mat.metal(0x7A828E);
    private static final Mat IRON = Mat.metal(0x7C828C).as(Mat.Grain.PLATE), IRON_DARK = Mat.metal(0x4C525A);
    private static final Mat HOT = Mat.glow(0xFF9A3C);
    private static final Mat MAIL = Mat.metal(0x9AA0A8).as(Mat.Grain.MAIL).shine(0.45);
    private static final Mat GOLD = Mat.metal(0xD8B048);
    private static final Mat LEATHER = Mat.of(0x6E4424).as(Mat.Grain.HIDE), GLOVE = Mat.of(0x5A3A20);
    private static final Mat GAMBESON = Mat.of(0xA8946C).as(Mat.Grain.QUILT), PALE = Mat.of(0xE4DCC4), FLETCH = Mat.of(0xD8D0C0);
    private static final Mat STRAW = Mat.of(0xDDB95E).as(Mat.Grain.WOVEN), WITHY = Mat.of(0xA87C46).as(Mat.Grain.WOVEN);
    private static final Mat FELT = Mat.of(0x6E553C).as(Mat.Grain.CLOTH), GREEN = Mat.of(0x55613A).as(Mat.Grain.CLOTH);
    private static final Mat WAXED = Mat.of(0x7C6A48).as(Mat.Grain.HIDE), SHEEPSKIN = Mat.of(0xE2D8C0).as(Mat.Grain.FLEECE);
    private static final Mat HAIR_RED = Mat.of(0x8A4422).as(Mat.Grain.HAIR), HAIR_GREY = Mat.of(0xA49C90).as(Mat.Grain.HAIR);
    private static final Mat RIBBON = Mat.team(1.0);
    private static final Mat STRING = Mat.of(0xD8CCA8);
    private static final Mat SACK = Mat.of(0xC9B286).as(Mat.Grain.WOVEN);
    private static final Mat BARK = Mat.of(0x6A4A2E).as(Mat.Grain.TIMBER);
    private static final Mat FISH = Mat.metal(0x8FA8B4);
    private static final Mat FLOAT = Mat.of(0xC8321E);
    private static final Mat WOOL = Mat.of(0xEDE6D4).as(Mat.Grain.FLEECE);
    private static final Mat APRON = Mat.of(0xE4DAC0).as(Mat.Grain.CLOTH);
    private static final Mat BLOOD = Mat.of(0x6A1410);
    private static final Mat EYE = Mat.of(0x2A1E18);
    private static final Mat TUNIC = Mat.team(0.86).as(Mat.Grain.CLOTH);
    private static final Mat TUNIC_DARK = Mat.team(0.62).as(Mat.Grain.CLOTH);
    private static final Mat TABARD = Mat.team(1.0).as(Mat.Grain.LIVERY), PAINTED = Mat.team(1.0);
    private static final Mat CLOAK = Mat.team(0.72).as(Mat.Grain.CLOTH);
    /** Undyed wool: the oatmeal grey-brown of the fleece it was spun from. */
    private static final Mat CLOTH_WOOL = Mat.paint((x, y, z, nx, ny, nz, out) -> {
        double weave = 0.92 + 0.08 * Math.sin(y * 260) * Math.sin(x * 210 + z * 190);
        out[0] = 0.47 * weave;
        out[1] = 0.39 * weave;
        out[2] = 0.29 * weave;
    });
    private static final Mat PLUME = Mat.team(1.1).as(Mat.Grain.HAIR);

    // ---------------------------------------------------------------- pose

    /** Everything an animation decides; the rig derives the rest. */
    private static final class Pose {
        V pelvis = V.of(0, 0.90, 0);
        double lean = 0.04;
        double twist = 0;
        double headPitch = 0;
        /** The head turned to his left, beyond what the body is. */
        double headYaw = 0;
        /** What he plays or drinks from; see render. */
        Prop prop = null;
        /** A ball of snow in his right hand, by its radius. */
        double ball = 0;
        V footL = V.of(0.11, 0.06, 0);
        V footR = V.of(-0.11, 0.06, 0);
        V handL = V.of(0.24, 0.74, 0.02);
        V handR = V.of(-0.24, 0.74, 0.02);
        /** Held item frame: base point, shaft direction, blade normal. */
        V itemBase;
        V itemDir;
        V itemUp;
        /** Bow string drawn to the right hand, and an arrow nocked. */
        boolean drawn;
        boolean arrow;
        /** Knees bend up and out rather than forward: sitting. */
        boolean kneesUp;
        /** In the saddle: the knees out round the horse, the cloak over its back. */
        boolean astride;
        /** Asleep under his cloak: how full his chest is, 0..1; below 0 awake. */
        double asleep = -1;
        /** Oar blade tips, when rowing; null otherwise. */
        V oarL, oarR;
        /** Oarlocks the oars pivot in. */
        V lockL, lockR;
        /** A float on the line where it meets the water. */
        boolean bobber;
        /** A fish on the hook, swinging out of the water. */
        boolean caught;
        /** The line wound round the rod, not hanging from it; and how long it is with a fish on it. */
        boolean reeled;
        double line = 0.55;
        /** A pipe at his mouth; a leather bottle in his right hand. */
        boolean piping, flask;
        /** A net coming in over the side of the boat, 0..1 through a pull; below 0 none. And how much of it is over. */
        double haul = -1, over = 1;
        /** Which way the loose end of a flail lies. */
        V swingle;
        /** How far over he has gone, for falling, and whether on his back or his face. */
        double fall;
        boolean back;
        /** How far over on his side, more than 0 for the left; instead of {@link #fall}. */
        double tilt;
        /** Blood pool size, 0..1. */
        double pool;
        Load load = Load.NONE;
        /** How far off the ground and to his left the whole of him is; null for not at all. */
        V off;
        /** How far the load is from where it is carried, while it is being lifted. */
        V loadOff;
    }

    private enum Load {
        NONE, SACK, LOG, BASKET, CARCASS,
        /** The shepherd's basket: cheeses and a jug of milk. */
        DAIRY
    }

    // ----------------------------------------------------------- transform

    private final Raster r;
    private final double s;
    private final V fwd, left;
    private double fallAngle, tilt;

    private Figure(Raster r, Body body, int direction) {
        this(r, body, View.facing(direction));
    }

    private Figure(Raster r, Body body, V fwd) {
        this.r = r;
        this.s = body.scale;
        this.fwd = fwd;
        this.left = V.UP.cross(fwd).norm();
    }

    /** What the head is turned about, and how far, while it is being drawn; null for the rest of him. */
    private V turnAt;
    private double turnBy;

    private V heady(V p) {
        double c = Math.cos(turnBy), n = Math.sin(turnBy);
        return V.of(p.x * c + p.z * n, p.y, p.z * c - p.x * n);
    }

    /** Local rig point to model space. */
    private V w(V p) {
        V q = turnAt == null ? p : heady(p.sub(turnAt)).add(turnAt);
        if (fallAngle != 0) {
            // On his face he goes over his toes, on his back over his heels:
            // turned about the side he lands on, he lies on the ground, not
            // half in it.
            double pz = fallAngle < 0 ? 0.14 : -0.14;
            double cy = Math.cos(fallAngle), sy = Math.sin(fallAngle);
            double y = q.y, z = q.z - pz;
            q = V.of(q.x, y * cy + z * sy, pz - y * sy + z * cy);
            q = V.of(q.x, Math.max(q.y, 0.0), q.z);
        }
        if (tilt != 0) {
            // Over the outer edge of the foot on that side.
            double px = tilt > 0 ? 0.15 : -0.15, c = Math.cos(tilt), n = Math.sin(tilt), x = q.x - px;
            q = V.of(px + x * c + q.y * n, Math.max(0, q.y * c - x * n), q.z);
        }
        V at = left.mul(q.x * s).add(V.UP, q.y * s).add(fwd, q.z * s);
        return seat == null ? at : at.add(seat);
    }

    /** Where the origin of the rig is carried to: a rider is lifted onto his horse. */
    private V seat;

    /**
     * A lord in the saddle; the horse is drawn by Animals.rider.
     *
     * @param at the seat of the saddle, in model space
     * @return his rein hand, in model space
     */
    static V ride(Raster r, V at, Animals.Ride ride, double t, int direction) {
        Figure f = new Figure(r, Body.CAPTAIN, direction);
        Pose p;
        double breath = Math.sin(t * 4 * Math.PI);
        switch (ride) {
            case CUT:
                p = cutDown(t);
                break;
            case CUT_NEAR:
                p = cutNear(t);
                break;
            case FLOW:
            case FLOW_BACK: {
                double k = ease((t * ride.frames + 1) / (ride.frames + 1.0));
                p = ride == Animals.Ride.FLOW ? blend(cutDown(FLOWS_FROM), cutNear(FLOWS_TO), k)
                        : blend(cutNear(FLOWS_FROM), cutDown(FLOWS_TO), k);
                break;
            }
            case READY:
                p = blend(shouldered(0.03), cutDown(0), ease((t * ride.frames + 1) / (ride.frames + 1.0)));
                break;
            case HIT:
                p = hit(Item.SWORD, t);
                break;
            case BENT:
                p = bent(Item.SWORD, t);
                break;
            case LURCH:
                p = lurch(Item.SWORD, t);
                break;
            case PARRY:
                p = parry(Body.CAPTAIN, Item.SWORD, t);
                break;
            case REAR: {
                // Forward over its neck as it goes up, and the sword up for all to see.
                double k = ease(t / 0.24) * (1 - ease((t - 0.72) / 0.28));
                Pose high = shouldered(0.34);
                high.handR = V.of(-0.20 + 0.03 * Math.sin(t * 6 * Math.PI), 1.86, 0.14);
                high.itemBase = high.handR;
                high.itemDir = V.of(0.06, 0.97, 0.20).norm();
                high.twist = 0.20;
                p = blend(shouldered(0.03), high, k);
                break;
            }
            default:
                p = shouldered(0);
                p.lean = ride == Animals.Ride.CANTER ? 0.20 + 0.05 * Math.sin(2 * Math.PI * (t + 0.1))
                        : ride == Animals.Ride.TROT ? 0.09 : 0.03 + 0.008 * breath;
                break;
        }
        p.pelvis = V.of(0, 0.90, 0);
        p.astride = true;
        p.footL = V.of(0.29, 0.36, 0.13);
        p.footR = V.of(-0.29, 0.36, 0.13);
        // The reins held short over the pommel, giving with the horse's head.
        double give = ride == Animals.Ride.CANTER ? 0.05 * Math.sin(2 * Math.PI * t) : 0;
        V rein = V.of(0.09, 1.12, 0.33 + give);
        if (ride != Animals.Ride.PARRY) {
            p.handL = rein;
        }
        f.seat = at.add(V.UP, -(p.pelvis.y - 0.05) * f.s);
        f.render(Body.CAPTAIN, Item.SWORD, p, 0);
        return f.w(rein);
    }

    /** Sword at the shoulder, on the march and at the halt. */
    private static Pose shouldered(double lean) {
        Pose p = idle(Item.SWORD, 0);
        p.lean = lean;
        p.handR = V.of(-0.27, 0.99, 0.17);
        p.itemBase = p.handR;
        p.itemDir = V.of(-0.10, 0.96, -0.22).norm();
        return p;
    }

    /** From the saddle, down and out to the side of the horse, over its shoulder. */
    private static Pose cutDown(double t) {
        Pose p = slash(Item.SWORD, t);
        double low = Math.max(0, 1 - Math.abs(t - 0.62) / 0.24);
        p.lean += 0.16 * low;
        p.handR = p.handR.add(V.of(-0.20 * low, -0.06 * low, 0));
        p.itemBase = p.handR;
        return p;
    }

    /** Across the horse's neck: drawn back over the rein arm, and out in front of it from the near side to the far. */
    private static Pose cutNear(double t) {
        Pose p = backhand(Item.SWORD, t);
        double over = Math.max(0, 1 - Math.abs(t - 0.50) / 0.30);
        p.lean += 0.12 * over;
        // Above the mane and the rein hand.
        p.handR = p.handR.add(V.of(0.03 * over, 0.17 * over, 0.02 * over));
        p.itemBase = p.handR;
        return p;
    }

    /** Struck out of the saddle: over sideways, a leg dragged after him, and down on that side. {@code to} is 1 for his left. */
    private static Pose tumble(double t, int to) {
        Pose from = shouldered(0.05);
        from.footL = V.of(0.29, 0.36, 0.13);
        from.footR = V.of(-0.29, 0.36, 0.13);
        double k = ease(t / 0.42), drop = Math.min(1, t / 0.50);
        Pose down = deathSide(Item.SWORD, Math.max(0, (t - 0.06) / 0.94), to), p = blend(from, down, k);
        p.tilt = down.tilt;
        p.pool = down.pool;
        p.astride = t < 0.16;
        // Sat on the horse he is that much higher than on his feet; he comes down clear of it.
        p.off = V.of(to * 0.50 * ease(drop), 0.27 * (1 - drop * drop) + 0.10 * Math.sin(Math.PI * drop), 0);
        return p;
    }

    /** Where the parts of a man getting up on his horse are, and when; see {@link #mount}. */
    private static final double[] WHEN = {0, 0.20, 0.45, 0.62, 0.80, 1};
    private static final V[] HIPS = {V.of(Animals.Ride.SIDE, 0.96, -0.04), V.of(0.50, 0.95, -0.04),
        V.of(0.36, 1.52, -0.06), V.of(0.18, 1.64, -0.05), V.of(0.03, 1.48, -0.03), V.of(0, 1.335, -0.02)};
    private static final V[] NEAR_FOOT = {V.of(0.48, 0.06, 0.12), V.of(0.31, 0.70, 0.12),
        V.of(0.30, 0.74, 0.13), V.of(0.30, 0.74, 0.14), V.of(0.31, 0.74, 0.14), V.of(0.31, 0.74, 0.14)};
    private static final V[] FAR_FOOT = {V.of(0.60, 0.06, -0.10), V.of(0.60, 0.06, -0.10),
        V.of(0.50, 0.78, -0.30), V.of(0.10, 1.48, -0.70), V.of(-0.36, 1.10, -0.28), V.of(-0.31, 0.74, 0.14)};
    private static final V[] NEAR_HAND = {V.of(0.30, 0.92, 0.10), V.of(0.07, 1.46, 0.26),
        V.of(0.05, 1.46, 0.26), V.of(0.05, 1.47, 0.26), V.of(0.06, 1.50, 0.28), V.of(0.10, 1.57, 0.33)};
    private static final V[] FAR_HAND = {V.of(0.62, 0.88, -0.10), V.of(0.04, 1.36, -0.20),
        V.of(0.03, 1.38, -0.18), V.of(-0.06, 1.44, 0.10), V.of(-0.16, 1.46, 0.16), V.of(-0.29, 1.43, 0.15)};
    /** How far he is turned toward the horse, and how far he bends over it. */
    private static final V[] TURN_LEAN = {V.of(1.15, 0.05, 0), V.of(1.15, 0.16, 0), V.of(0.85, 0.34, 0),
        V.of(0.35, 0.36, 0), V.of(0.05, 0.16, 0), V.of(0, 0.03, 0)};

    /** A smooth way through {@code at}, reached at the times {@link #WHEN}. */
    private static V along(V[] at, double t) {
        int i = 0;
        while (i < WHEN.length - 2 && t > WHEN[i + 1]) {
            i++;
        }
        double span = WHEN[i + 1] - WHEN[i], u = (t - WHEN[i]) / span;
        V in = i == 0 ? V.ZERO : at[i + 1].sub(at[i - 1]).mul(span / (WHEN[i + 1] - WHEN[i - 1]));
        V out = i + 2 >= at.length ? V.ZERO : at[i + 2].sub(at[i]).mul(span / (WHEN[i + 2] - WHEN[i]));
        double u2 = u * u, u3 = u2 * u;
        return at[i].mul(2 * u3 - 3 * u2 + 1).add(in, u3 - 2 * u2 + u)
                .add(at[i + 1], 3 * u2 - 2 * u3).add(out, u3 - u2);
    }

    /**
     * A lord getting up on his horse: near foot to the stirrup, a hand on the
     * pommel and one on the cantle, up, the far leg over the quarters, and
     * down into the saddle. The places are the horse's: to its left, up, and
     * forward.
     *
     * @param t 0 standing beside it, 1 in the saddle
     * @return his rein hand, in model space
     */
    static V mount(Raster r, V at, double t, int direction) {
        V ahead = View.facing(direction), near = V.UP.cross(ahead).norm();
        V bend = along(TURN_LEAN, t);
        V fwd = ahead.mul(Math.cos(bend.x)).add(near, -Math.sin(bend.x));
        Figure f = new Figure(r, Body.CAPTAIN, fwd);
        Pose p = new Pose();
        V hips = along(HIPS, t);
        // The last of it is measured from the saddle itself.
        double settle = Math.max(0, (t - 0.8) / 0.2);
        V pelvis = near.mul(hips.x).add(V.UP, hips.y).add(ahead, hips.z)
                .lerp(at.add(V.UP, 0.05 * f.s), settle * settle);
        f.seat = pelvis.add(V.UP, -p.pelvis.y * f.s);
        p.lean = bend.y;
        p.headPitch = 0.10 * Math.sin(Math.PI * t);
        p.astride = t > 0.5;
        p.footL = f.rig(along(NEAR_FOOT, t), near, ahead);
        p.footR = f.rig(along(FAR_FOOT, t), near, ahead);
        p.handL = f.rig(along(NEAR_HAND, t), near, ahead);
        p.handR = f.rig(along(FAR_HAND, t), near, ahead);
        if (t > 0.9) {
            p.itemBase = p.handR;
            p.itemDir = V.of(-0.10, 0.96, -0.22).norm();
        }
        f.render(Body.CAPTAIN, Item.SWORD, p, 0);
        return f.w(p.handL);
    }

    /** A place given by the horse, in this man's own measures. */
    private V rig(V q, V near, V ahead) {
        V at = near.mul(q.x).add(V.UP, q.y).add(ahead, q.z).sub(seat);
        return V.of(at.dot(left) / s, at.y / s, at.dot(fwd) / s);
    }

    /** Local direction to model space (no translation). */
    private V wd(V d) {
        V q = d;
        if (fallAngle != 0) {
            double cy = Math.cos(fallAngle), sy = Math.sin(fallAngle);
            q = V.of(q.x, q.y * cy + q.z * sy, -q.y * sy + q.z * cy);
        }
        if (tilt != 0) {
            double c = Math.cos(tilt), n = Math.sin(tilt);
            q = V.of(q.x * c + q.y * n, q.y * c - q.x * n, q.z);
        }
        return left.mul(q.x * s).add(V.UP, q.y * s).add(fwd, q.z * s);
    }

    private void cap(V a, V b, double ra, double rb, Mat m) {
        r.capsule(w(a), w(b), ra * s, rb * s, m);
    }

    private void ball(V c, double rad, Mat m) {
        r.sphere(w(c), rad * s, m);
    }

    private void ell(V c, V a1, V a2, V a3, Mat m) {
        if (turnAt != null) {
            r.ellipsoid(w(c), wd(heady(a1)), wd(heady(a2)), wd(heady(a3)), m);
            return;
        }
        r.ellipsoid(w(c), wd(a1), wd(a2), wd(a3), m);
    }

    // --------------------------------------------------------------- the cloth

    /**
     * A garment: rings of cloth about the body, one above the other, each
     * with its middle, how far it reaches to the side and to the front, and
     * how deep it is folded. Between them it runs smoothly.
     */
    private final class Drape {
        private final java.util.List<V[]> at = new java.util.ArrayList<>();
        private final java.util.List<double[]> how = new java.util.ArrayList<>();
        private final int pleats;
        private final double phase;

        Drape(int pleats, double phase) {
            this.pleats = pleats;
            this.phase = phase;
        }

        Drape ring(V mid, V side, V front, double wide, double deep, double fold) {
            at.add(new V[]{mid, side, front});
            how.add(new double[]{wide, deep, fold});
            return this;
        }

        private double smooth(double a, double b, double c, double d, double t) {
            // Through b and c, but never past them by much: cloth does not balloon.
            double m0 = (c - a) * 0.5, m1 = (d - b) * 0.5, t2 = t * t, t3 = t2 * t;
            return (2 * t3 - 3 * t2 + 1) * b + (t3 - 2 * t2 + t) * m0 + (3 * t2 - 2 * t3) * c + (t3 - t2) * m1;
        }

        /** -1 down in a fold .. 1 on top of it: broad on top, narrow below. */
        private double fold(double a) {
            double w = a + 0.13 * Math.sin(3 * a + phase) + 0.07 * Math.sin(2 * a - 2 * phase);
            return 2 * Math.pow(Math.abs(Math.cos(pleats * 0.5 * w + phase)), 0.75) - 1;
        }

        private V[] frame(double t, double[] out) {
            int n = at.size(), i = Math.max(0, Math.min(n - 2, (int) t)), h = Math.max(0, i - 1), k = Math.min(n - 1, i + 2);
            double f = Math.max(0, Math.min(1, t - i));
            for (int q = 0; q < 3; q++) {
                out[q] = Math.max(0, smooth(how.get(h)[q], how.get(i)[q], how.get(i + 1)[q], how.get(k)[q], f));
            }
            V a = at.get(h)[0], b = at.get(i)[0], c = at.get(i + 1)[0], d = at.get(k)[0];
            return new V[]{V.of(smooth(a.x, b.x, c.x, d.x, f), smooth(a.y, b.y, c.y, d.y, f), smooth(a.z, b.z, c.z, d.z, f)),
                at.get(i)[1].lerp(at.get(i + 1)[1], f), at.get(i)[2].lerp(at.get(i + 1)[2], f)};
        }

        /** A spot on it: how many rings down, which way round from the front, and how far off it. */
        V on(double t, double a, double off) {
            double[] h = new double[3];
            V[] q = frame(t, h);
            double k = 1 + h[2] * fold(a);
            return q[0].add(q[1], Math.sin(a) * (h[0] * k + off)).add(q[2], Math.cos(a) * (h[1] * k + off));
        }

        void sew(Mat m) {
            sew(0, at.size() - 1, -Math.PI, Math.PI, 0, m);
        }

        /** A part of it, from ring to ring and from one way round to another, lying so far out. */
        void sew(double t0, double t1, double a0, double a1, double off, Mat m) {
            int plain = r.plainness(), each = plain == 0 ? 3 : plain == 1 ? 2 : 1, rows = Math.max(1, (int) Math.ceil((t1 - t0) * each - 1e-6));
            double part = (a1 - a0) / (2 * Math.PI);
            // Cut more coarsely two cloths might come through one another.
            off *= plain == 0 ? 1 : plain == 1 ? 2.2 : 3;
            int round = Math.max(plain > 1 ? 2 : 4, (int) Math.round(part * (plain == 0 ? Math.max(20, pleats * 5) : plain == 1 ? Math.max(12, pleats * 2) : plain == 2 ? 9 : 5)));
            V[][] net = new V[rows + 1][round + 1];
            V[] mid = new V[rows + 1];
            double[][] u = new double[rows + 1][round + 1], lit = new double[rows + 1][round + 1];
            double[] v = new double[rows + 1], h = new double[3];
            for (int j = 0; j <= rows; j++) {
                double t = t0 + (t1 - t0) * j / rows;
                V[] q = frame(t, h);
                mid[j] = w(q[0]);
                v[j] = j == 0 ? 0 : v[j - 1] + mid[j].sub(mid[j - 1]).len();
                for (int e = 0; e <= round; e++) {
                    double a = a0 + (a1 - a0) * e / round, f = plain > 1 || pleats == 0 ? 0 : fold(a), k = 1 + h[2] * f;
                    net[j][e] = w(q[0].add(q[1], Math.sin(a) * (h[0] * k + off)).add(q[2], Math.cos(a) * (h[1] * k + off)));
                    double from = Math.abs(a0 + a1) < 1e-6 ? a : a - (a0 + a1) * 0.5;
                    u[j][e] = from * (h[0] + h[1]) * 0.5 * s;
                    lit[j][e] = 1 + (f < 0 ? 0.56 : 0.14) * f * Math.min(1, h[2] * 9);
                }
                if (a1 - a0 > 2 * Math.PI - 1e-6) {
                    net[j][round] = net[j][0];
                }
            }
            r.sheet(net, mid, u, v, lit, m);
        }
    }

    /**
     * A sleeve, a leg of a pair of trousers, or a bare arm: in one piece over
     * the joint, creased on the inside of it.
     *
     * @param thick how thick at the top, half way to the joint, at it, half way on, and at the end
     * @param creased how much it creases, 0 for what is no cloth
     */
    private void limb(V top, V joint, V end, double[] thick, double creased, Mat m) {
        V down = joint.sub(top).norm(), on = end.sub(joint).norm(), in = on.sub(down);
        double bent = Math.min(1, in.len());
        in = bent < 0.02 ? (Math.abs(down.y) < 0.9 ? V.UP : V.of(0, 0, 1)) : in.norm();
        int plain = r.plainness();
        // Along it: the way from the top to the end, more of it about the joint.
        double[] at = plain == 0 ? new double[]{0, 0.22, 0.45, 0.68, 0.82, 0.91, 1, 1.09, 1.18, 1.32, 1.55, 1.78, 2} : plain == 1 ? new double[]{0, 0.5, 0.85, 1, 1.15, 1.5, 2} : new double[]{0, 1, 2};
        int round = plain == 0 ? 14 : plain == 1 ? 9 : plain == 2 ? 6 : 4;
        V[][] net = new V[at.length][round + 1];
        V[] mid = new V[at.length];
        double[][] u = new double[at.length][round + 1], lit = new double[at.length][round + 1];
        double[] v = new double[at.length];
        for (int j = 0; j < at.length; j++) {
            double t = at[j], near = Math.max(0, 1 - Math.abs(t - 1) / 0.32);
            V c = t <= 1 ? top.lerp(joint, t) : joint.lerp(end, t - 1);
            // The bone turns a corner, the cloth goes round it.
            c = c.add(in, 0.016 * bent * near);
            V way = down.lerp(on, Math.max(0, Math.min(1, (t - 0.72) / 0.56)));
            way = way.len() < 0.05 ? down : way.norm();
            V fore = in.add(way, -in.dot(way));
            fore = fore.len() < 0.05 ? (Math.abs(way.x) < 0.9 ? V.of(1, 0, 0).cross(way).norm() : V.UP) : fore.norm();
            V aside = way.cross(fore);
            double q = t * 2;
            int i = Math.min(3, (int) q);
            double f = q - i, rad = thick[i] + (thick[i + 1] - thick[i]) * f * f * (3 - 2 * f);
            mid[j] = w(c);
            v[j] = j == 0 ? 0 : v[j - 1] + mid[j].sub(mid[j - 1]).len();
            for (int e = 0; e <= round; e++) {
                double a = e % round * 2 * Math.PI / round, ca = Math.cos(a), sa = Math.sin(a), k = 1, l = 1;
                if (creased > 0 && plain < 2) {
                    // Rings of crease in the crook, and long slanting ones up and down from it.
                    double crook = near * (0.35 + 0.65 * bent) * (0.5 + 0.5 * ca), ring = Math.cos(j * Math.PI), slant = Math.sin(2 * a + t * 5.2) * (1 - near) * 0.5;
                    k += creased * (0.085 * crook * ring + 0.050 * slant);
                    l += creased * (0.26 * Math.min(0, crook * ring) + 0.16 * Math.min(0, slant));
                }
                net[j][e] = w(c.add(fore, ca * rad * k).add(aside, sa * rad * k));
                u[j][e] = (e / (double) round - 0.5) * 2 * Math.PI * rad * s;
                lit[j][e] = l;
            }
            net[j][round] = net[j][0];
        }
        r.sheet(net, mid, u, v, lit, m);
    }

    private void tri(V a, V b, V c, Mat m) {
        r.triangle(w(a), w(b), w(c), m);
    }

    private void box(V c, V ex, V ey, V ez, Mat m) {
        r.box(w(c), wd(ex), wd(ey), wd(ez), m);
    }

    // --------------------------------------------------------------- entry

    /**
     * Renders one frame.
     *
     * @param variant small per-sheet variation (hair colour and the like)
     */
    public static void draw(Raster r, Body body, Item item, Anim anim, int frame,
                            int direction, int variant) {
        Figure f = new Figure(r, body, direction);
        double t = frame / (double) anim.frames;
        Pose p = pose(body, item, anim, t);
        if (item == Item.PAILS && anim != Anim.CRANK) {
            p.load = Load.NONE;
            steady(p, t, anim);
        }
        f.fallAngle = p.back ? p.fall : -p.fall;
        f.tilt = p.tilt;
        if (p.off != null) {
            f.seat = f.left.mul(p.off.x * f.s).add(V.UP, p.off.y * f.s);
        }
        r.grainSize = body.scale;
        f.render(body, item, p, variant);
        if (p.haul >= 0) {
            f.haulNet(p);
        }
        if (anim == Anim.SAW) {
            f.sawhorse(p);
        } else if (item == Item.PAILS && anim != Anim.CRANK) {
            f.yoke(p, t, anim);
        } else if (anim == Anim.PUMP) {
            f.bellows(p, t);
        } else if (anim == Anim.MEND) {
            f.net(p);
        } else if (anim == Anim.EAT) {
            f.bowl(p);
        } else if (anim == Anim.HONE) {
            f.whetstone(p);
        }
    }

    /** How far before her someone at the crank has its axle, its height, and the reach of its arm, before the scale of the figure. */
    static final double CRANK_AHEAD = 0.42;
    private static final double CRANK_UP = 0.918, CRANK_ARM = 0.176;

    /** Round with it, bent low where it goes down and up on her toes where it comes over the top. */
    private static Pose crank(double t) {
        Pose p = new Pose();
        double a = t * 2 * Math.PI, up = Math.cos(a), out = Math.sin(a);
        p.pelvis = V.of(0, 0.875 + 0.022 * up, -0.03 + 0.035 * out);
        p.lean = 0.24 - 0.12 * up + 0.05 * out;
        p.headPitch = 0.10 - 0.04 * up;
        p.footL = V.of(0.13, 0.06, 0.13);
        p.footR = V.of(-0.13, 0.06, -0.15);
        // It is a woman's work here, and she is a little smaller than the rig.
        V grip = V.of(0, CRANK_UP + CRANK_ARM * up, CRANK_AHEAD + CRANK_ARM * out).mul(1 / Body.WOMAN.scale);
        p.handL = grip.add(V.of(0.055, 0, 0));
        p.handR = grip.add(V.of(-0.055, 0, 0));
        return p;
    }

    /** Where a pail hangs below the end of the yoke, on the side {@code e}, swinging to her step. */
    private static final double YOKE = 0.50, SLUNG = 0.70;

    /** Her hands go to the ropes, to keep the pails from swinging. */
    private static void steady(Pose p, double t, Anim anim) {
        double sway = anim == Anim.IDLE ? 0 : 0.02 * Math.sin(t * 4 * Math.PI);
        p.handL = V.of(YOKE - 0.06, 1.02, 0.06 + sway);
        p.handR = V.of(-YOKE + 0.06, 1.02, 0.06 + sway);
        p.lean = anim == Anim.CARRY ? 0.10 : 0.05;
    }

    private void yoke(Pose p, double t, Anim anim) {
        boolean full = anim == Anim.CARRY;
        double dip = p.pelvis.y - 0.90, swing = anim == Anim.IDLE ? 0 : (full ? 0.045 : 0.075) * Math.sin(t * 4 * Math.PI + 0.8);
        V mid = V.of(0, 1.405 + dip, 0.0);
        for (int e = -1; e <= 1; e += 2) {
            // Hollowed for the neck, thinner to the ends, bowed under the load.
            V in = mid.add(V.of(e * 0.13, 0.010, -0.050)), end = mid.add(V.of(e * YOKE, full ? -0.045 : -0.010, 0.02));
            cap(mid.add(V.of(0, 0.0, -0.085)), in, 0.030, 0.032, WOOD);
            cap(in, end, 0.032, 0.020, WOOD);
            V pail = end.add(V.of(e * 0.015, -SLUNG, swing));
            cap(end, pail.add(V.of(0, 0.29, 0)), 0.009, 0.009, STRING);
            // Staves, two hoops, a bail, and water to a hand below the rim or none.
            cap(pail.add(V.of(0, 0.015, 0)), pail.add(V.of(0, 0.125, 0)), 0.082, 0.098, WOOD);
            for (int k = 0; k < 2; k++) {
                cap(pail.add(V.of(0, 0.022 + 0.085 * k, 0)), pail.add(V.of(0, 0.036 + 0.085 * k, 0)), 0.0865 + 0.0125 * k, 0.0885 + 0.0125 * k, IRON_DARK);
            }
            ell(pail.add(V.of(0, 0.196, 0)), V.of(0.090, 0, 0), V.of(0, 0.030, 0), V.of(0, 0, 0.090), full ? POOL : WOOD_DARK);
            for (int k = 0; k < 14; k++) {
                double a0 = k * Math.PI / 7, a1 = a0 + Math.PI / 7;
                cap(pail.add(V.of(0.097 * Math.cos(a0), 0.205, 0.097 * Math.sin(a0))), pail.add(V.of(0.097 * Math.cos(a1), 0.205, 0.097 * Math.sin(a1))), 0.013, 0.013, WOOD);
            }
            for (int k = -1; k <= 1; k += 2) {
                cap(pail.add(V.of(0, 0.29, 0)), pail.add(V.of(k * 0.094, 0.20, 0)), 0.007, 0.007, IRON_DARK);
            }
        }
    }

    private static final Mat POOL = Mat.of(0x6E98AC).shine(0.8);

    // ----------------------------------------------------- round the fire

    /** Hands to the fire, turned over and rubbed together. */
    private static Pose warm(double t) {
        Pose p = sit(Item.NONE, t);
        double rub = t < 0.45 ? Math.sin(t / 0.45 * Math.PI) : 0;
        double shake = rub * 0.035 * Math.sin(t * Math.PI * 26);
        p.lean = 0.30;
        p.headPitch = 0.05;
        p.handL = V.of(0.15 - 0.10 * rub, 0.56 + 0.05 * rub, 0.52 - 0.14 * rub + shake);
        p.handR = V.of(-0.15 + 0.10 * rub, 0.58 + 0.05 * rub, 0.52 - 0.14 * rub - shake);
        return p;
    }

    /** A bowl held under the chin; the spoon goes down and comes up twice a cycle. */
    private static Pose eat(double t) {
        Pose p = sit(Item.NONE, t);
        double u = (t * 2) % 1.0;
        double up = t < 0.5 ? Math.pow(Math.sin(Math.PI * u), 2) : Math.pow(Math.sin(Math.PI * Math.min(1, u * 1.6)), 2);
        p.lean = 0.24;
        p.headPitch = 0.12 - 0.10 * up;
        p.handL = V.of(0.10, 0.56, 0.33);
        p.handR = V.of(-0.09, 0.62, 0.33).lerp(V.of(-0.07, 0.88, 0.27), up);
        return p;
    }

    private void bowl(Pose p) {
        V at = p.handL.add(V.of(-0.05, 0.03, 0.05));
        ell(at, V.of(0.085, 0, 0), V.of(0, 0.050, 0), V.of(0, 0, 0.085), WOOD);
        ell(at.add(V.of(0, 0.035, 0)), V.of(0.070, 0, 0), V.of(0, 0.018, 0), V.of(0, 0, 0.070), POTTAGE);
        cap(p.handR, p.handR.add(V.of(0.05, -0.02, 0.06)), 0.010, 0.016, WOOD_DARK);
    }

    /** Legs stretched to the fire, propped on his hands behind him. */
    private static Pose lounge(double t) {
        Pose p = new Pose();
        double breath = Math.sin(t * Math.PI * 2);
        p.pelvis = V.of(0, 0.17, -0.06);
        p.lean = -0.52 + 0.012 * breath;
        p.headPitch = 0.42 + 0.02 * breath;
        p.kneesUp = false;
        p.footL = V.of(0.13, 0.07, 0.76);
        p.footR = V.of(0.02, 0.15, 0.74);
        p.handL = V.of(0.30, 0.05, -0.46);
        p.handR = V.of(-0.30, 0.05, -0.46);
        return p;
    }

    /** A blade across the knees, and a stone drawn along it and brought back. */
    private static Pose hone(double t) {
        Pose p = sit(Item.NONE, t);
        double go = t < 0.6 ? ease(t / 0.6) : 1 - ease((t - 0.6) / 0.4);
        double lift = t < 0.6 ? 0 : 0.07 * Math.sin((t - 0.6) / 0.4 * Math.PI);
        p.lean = 0.28;
        p.headPitch = 0.14;
        p.handL = V.of(0.24, 0.47, 0.30);
        p.handR = V.of(0.08 - 0.30 * go, 0.53 + lift + 0.03 * go, 0.34);
        return p;
    }

    private void whetstone(Pose p) {
        V hilt = V.of(0.30, 0.45, 0.30), tip = V.of(-0.46, 0.55, 0.36);
        V along = tip.sub(hilt).norm();
        cap(hilt.add(along, -0.10), hilt.add(along, 0.03), 0.020, 0.020, LEATHER);
        ball(hilt.add(along, -0.115), 0.026, GOLD);
        V mid = hilt.lerp(tip, 0.54);
        box(mid, V.of(0, 0.006, 0), V.of(0, 0, 0.030), tip.sub(hilt).mul(0.46), STEEL);
        box(p.handR.add(V.of(0, -0.035, 0)), V.of(0.050, 0, 0), V.of(0, 0.014, 0), V.of(0, 0, 0.022), IRON);
    }

    /** On his back with his feet to the fire, under his cloak. */
    private static Pose sleep(double t) {
        Pose p = new Pose();
        p.back = true;
        p.asleep = 0.5 + 0.5 * Math.sin(t * Math.PI * 2);
        p.fall = Math.toRadians(88);
        p.pelvis = V.of(0, 0.88, 0);
        p.lean = 0;
        p.headPitch = 0.10;
        p.footL = V.of(0.10, 0.06, 0.02);
        p.footR = V.of(-0.12, 0.09, 0.05);
        p.handL = V.of(0.08, 1.06, 0.16);
        p.handR = V.of(-0.08, 1.03, 0.16);
        return p;
    }

    /** One knee under him, a push off the ground, and up. */
    private static Pose kneel(Item item, double frame) {
        Pose from = idle(item, 0), p = new Pose();
        double t = Math.min(1, (frame + 1) / 10), pray = Math.max(0, frame - 10) / 14;
        // One knee first, then the other; the hands come together last.
        double one = ease(t / 0.55), both = ease((t - 0.40) / 0.45), join = ease((t - 0.50) / 0.50), u = ease(t);
        double bow = Math.max(0, Math.sin(2 * Math.PI * (pray - 0.18))), breath = Math.sin(4 * Math.PI * pray);
        p.pelvis = from.pelvis.lerp(V.of(0, 0.47, -0.10), u).add(V.of(0, 0, 0.05 * Math.sin(Math.PI * t)));
        p.lean = from.lean * (1 - u) + 0.05 * u + 0.16 * Math.sin(Math.PI * t) + 0.24 * bow;
        p.headPitch = 0.20 * join + 0.16 * bow;
        p.footR = from.footR.lerp(V.of(-0.11, 0.07, -0.44), one).add(V.of(0, 0.05 * Math.sin(Math.PI * one), 0));
        p.footL = from.footL.lerp(V.of(0.13, 0.06, 0.20), one * (1 - both)).lerp(V.of(0.11, 0.07, -0.44), both)
                .add(V.of(0, 0.05 * Math.sin(Math.PI * both), 0));
        V chest = V.of(0, 0.86 - 0.05 * bow + 0.004 * breath, 0.27 + 0.05 * bow);
        V restL = V.of(0.19, 0.60, 0.20), restR = V.of(-0.19, 0.60, 0.20);
        p.handL = from.handL.lerp(restL, u).lerp(chest.add(V.of(0.032, 0, 0)), join);
        p.handR = from.handR.lerp(restR, u).lerp(chest.add(V.of(-0.032, 0, 0)), join);
        if (item != Item.NONE && from.itemBase != null) {
            // The staff goes down on the grass at his right hand.
            double down = ease(t / 0.60);
            p.itemBase = from.itemBase.lerp(V.of(-0.46, 0.05, -0.75), down);
            p.itemDir = from.itemDir.lerp(V.of(0.06, 0, 1), down).norm();
            p.itemUp = from.itemUp == null ? null : from.itemUp.lerp(V.of(0, 1, 0), down).norm();
            p.handR = p.handR.lerp(p.itemBase.add(p.itemDir, 0.85), (1 - down) * 0.9);
        }
        return p;
    }

    private static Pose rise(Item item, double t) {
        Pose from = sit(item, 0), to = idle(item, 0), p = new Pose();
        double u = ease(t), knee = Math.sin(Math.PI * Math.min(1, t * 1.25));
        p.pelvis = from.pelvis.lerp(to.pelvis, ease(Math.max(0, (t - 0.15) / 0.85))).add(V.of(0, 0.04 * knee, 0.06 * knee));
        p.lean = from.lean + (to.lean - from.lean) * u + 0.42 * knee;
        p.kneesUp = t < 0.35;
        p.footL = from.footL.lerp(V.of(0.14, 0.06, 0.24), ease(t * 2.6)).lerp(to.footL, ease((t - 0.6) / 0.4));
        p.footR = from.footR.lerp(V.of(-0.13, 0.08, -0.16), ease(t * 2.6)).lerp(to.footR, ease((t - 0.6) / 0.4));
        p.handL = from.handL.lerp(V.of(0.24, 0.30, 0.34), ease(t * 3)).lerp(to.handL, ease((t - 0.35) / 0.65));
        p.handR = from.handR.lerp(V.of(-0.36, 0.14, 0.06), ease(t * 3)).lerp(to.handR, ease((t - 0.35) / 0.65));
        if (item != Item.NONE && to.itemBase != null && from.itemBase != null) {
            double take = ease((t - 0.30) / 0.60);
            p.itemBase = from.itemBase.lerp(to.itemBase, take);
            p.itemDir = from.itemDir.lerp(to.itemDir, take).norm();
            V up = from.itemUp == null || to.itemUp == null ? null : from.itemUp.lerp(to.itemUp, take);
            p.itemUp = up == null || up.len() < 1e-3 ? to.itemUp : up.norm();
        }
        return p;
    }

    private static Pose climb(double t) {
        Pose p = new Pose();
        double step = Math.sin(t / 0.68 * Math.PI * 4), leg = -step;
        p.pelvis = V.of(0.02 * step, 0.88, -0.02);
        p.lean = 0.16;
        p.headPitch = -0.22;
        p.handL = V.of(0.17, 1.52 + 0.20 * step, 0.40);
        p.handR = V.of(-0.17, 1.52 - 0.20 * step, 0.40);
        p.footL = V.of(0.13, 0.24 + 0.17 * leg, 0.24);
        p.footR = V.of(-0.13, 0.24 - 0.17 * leg, 0.24);
        // Over the top: down on one hand, his knees drawn up under him.
        double over = ease((t - 0.58) / 0.14);
        p.pelvis = p.pelvis.lerp(V.of(0, 0.78, 0.02), over);
        p.lean += (0.62 - p.lean) * over;
        p.headPitch += (0.05 - p.headPitch) * over;
        p.handL = p.handL.lerp(V.of(0.24, 0.52, 0.34), over);
        p.handR = p.handR.lerp(V.of(-0.42, 1.30, 0.20), over);
        p.footL = p.footL.lerp(V.of(0.16, 0.34, 0.34), over);
        p.footR = p.footR.lerp(V.of(-0.15, 0.40, -0.12), over);
        // And down: arms up, legs reaching for the ground, then giving under him.
        double drop = ease((t - 0.76) / 0.14), land = ease((t - 0.93) / 0.07);
        p.pelvis = p.pelvis.lerp(V.of(0, 0.90 - 0.18 * land, 0), drop);
        p.lean += (0.10 + 0.30 * land - p.lean) * drop;
        p.handL = p.handL.lerp(V.of(0.46, 1.45 - 0.55 * land, 0.10), drop);
        p.handR = p.handR.lerp(V.of(-0.46, 1.50 - 0.60 * land, 0.10), drop);
        p.footL = p.footL.lerp(V.of(0.14, 0.10, 0.16), drop);
        p.footR = p.footR.lerp(V.of(-0.14, 0.12, -0.04), drop);
        return p;
    }

    private static final Mat POTTAGE = Mat.of(0xB88A48);

    // ------------------------------------------------- work with its bench

    /** A hand held out over the goods, drawn back, and a nod. */
    private static Pose offer(double t) {
        Pose p = idle(Item.NONE, t);
        double out = ease(Math.min(1, t / 0.25)) * (1 - ease((t - 0.62) / 0.25));
        double beat = out * Math.sin(t * Math.PI * 8);
        p.lean = 0.05 + 0.13 * out;
        p.twist = 0.18 * out;
        p.headPitch = 0.05 + 0.10 * Math.max(0, Math.sin((t - 0.7) / 0.3 * Math.PI)) * (t > 0.7 ? 1 : 0);
        p.handR = V.of(-0.24, 0.82, 0.12).lerp(V.of(-0.14, 1.10 + 0.05 * beat, 0.46), out);
        p.handL = V.of(0.20, 0.92, 0.26);
        return p;
    }

    private static final double LOG_Y = 0.68, LOG_Z = 0.62;

    /** Both hands on a frame saw, the weight going to and fro with it. */
    private static Pose saw(double t) {
        Pose p = new Pose();
        double go = -Math.cos(t * Math.PI * 2);
        p.pelvis = V.of(0, 0.85, 0.03 * go);
        p.lean = 0.36 + 0.07 * go;
        p.footL = V.of(0.15, 0.06, 0.22);
        p.footR = V.of(-0.15, 0.06, -0.26);
        double z = 0.34 + 0.11 * go;
        p.handR = V.of(-0.05, 0.84, z);
        p.handL = V.of(0.07, 0.95, z + 0.03);
        return p;
    }

    /** A log across a pair of crossed legs, and the saw in it. */
    private void sawhorse(Pose p) {
        for (int e = -1; e <= 1; e += 2) {
            for (int k = -1; k <= 1; k += 2) {
                cap(V.of(e * 0.42, 0.02, LOG_Z - k * 0.24), V.of(e * 0.42, 0.84, LOG_Z + k * 0.13), 0.030, 0.026, WOOD_DARK);
            }
        }
        cap(V.of(-0.68, LOG_Y, LOG_Z), V.of(0.62, LOG_Y, LOG_Z), 0.095, 0.095, WOOD_DARK);
        ell(V.of(-0.75, LOG_Y, LOG_Z), V.of(0.05, 0, 0), V.of(0, 0.078, 0), V.of(0, 0, 0.078), WOOD);
        ell(V.of(0.69, LOG_Y, LOG_Z), V.of(0.05, 0, 0), V.of(0, 0.078, 0), V.of(0, 0, 0.078), WOOD);
        ell(V.of(0, 0.01, LOG_Z + 0.02), V.of(0.26, 0, 0), V.of(0, 0.035, 0), V.of(0, 0, 0.19), SAWDUST);
        double z = p.handR.z;
        V heel = V.of(0, 0.80, z), toe = V.of(0, 0.76, z + 0.78);
        box(heel.lerp(toe, 0.5).add(V.of(0, -0.03, 0)), V.of(0.007, 0, 0), V.of(0, 0.035, 0), toe.sub(heel).mul(0.5), STEEL);
        cap(V.of(0, 0.74, z), V.of(0, 1.02, z + 0.02), 0.022, 0.018, WOOD);
        cap(V.of(0, 0.70, z + 0.78), V.of(0, 0.96, z + 0.76), 0.020, 0.018, WOOD);
        cap(V.of(0, 0.99, z + 0.02), V.of(0, 0.94, z + 0.76), 0.013, 0.013, WOOD);
    }

    /** Leaning on the pole of the smith's bellows; it blows as he bears down. */
    private static Pose pump(double t) {
        Pose p = new Pose();
        double down = Math.sin(t * Math.PI * 2);
        p.pelvis = V.of(0, 0.89 - 0.03 * down, 0.01);
        p.lean = 0.12 + 0.11 * down;
        p.footL = V.of(0.12, 0.06, 0.14);
        p.footR = V.of(-0.13, 0.06, -0.14);
        V grip = V.of(0, 1.06 - 0.17 * down, 0.36);
        p.handL = grip.add(V.of(0.05, 0, 0.04));
        p.handR = grip.add(V.of(-0.05, 0.01, -0.03));
        return p;
    }

    private void bellows(Pose p, double t) {
        double down = Math.sin(t * Math.PI * 2);
        V grip = p.handL.lerp(p.handR, 0.5), pivot = V.of(0, 1.10, 0.86);
        V far = pivot.add(pivot.sub(grip).mul(0.45));
        cap(grip.add(grip.sub(pivot).norm(), 0.10), far, 0.026, 0.022, WOOD);
        cap(V.of(-0.13, 0, 0.86), pivot, 0.030, 0.026, WOOD_DARK);
        cap(V.of(0.13, 0, 0.86), pivot, 0.030, 0.026, WOOD_DARK);
        // The bag between its two boards, full as the pole comes up.
        double full = 0.10 + 0.045 * (1 - down);
        ell(V.of(0, 0.44 + full, 1.02), V.of(0.19, 0, 0), V.of(0, full, 0), V.of(0, 0, 0.27), LEATHER);
        ell(V.of(0, 0.44, 1.02), V.of(0.20, 0, 0), V.of(0, 0.025, 0), V.of(0, 0, 0.29), WOOD);
        ell(V.of(0, 0.44 + 2 * full, 1.02), V.of(0.18, 0, 0), V.of(0, 0.022, 0), V.of(0, 0, 0.26), WOOD);
        cap(V.of(0, 0.45 + 2 * full, 1.05), far, 0.010, 0.010, LEATHER);
        cap(V.of(0, 0.46, 1.27), V.of(0, 0.50, 1.46), 0.045, 0.022, IRON);
        cap(V.of(-0.14, 0, 0.94), V.of(-0.14, 0.42, 0.94), 0.026, 0.026, WOOD_DARK);
        cap(V.of(0.14, 0, 1.14), V.of(0.14, 0.42, 1.14), 0.026, 0.026, WOOD_DARK);
    }

    /** Sitting with a net over the knees: the needle goes through and is drawn out to arm's length. */
    private static Pose mend(double t) {
        Pose p = sit(Item.NONE, t);
        double out = t < 0.45 ? ease(t / 0.45) : 1 - ease((t - 0.45) / 0.55);
        p.lean = 0.24 - 0.05 * out;
        p.headPitch = 0.16;
        p.handL = V.of(0.10, 0.52, 0.34);
        p.handR = V.of(0.02, 0.54, 0.38).lerp(V.of(-0.34, 0.76, 0.28), out);
        return p;
    }

    private void net(Pose p) {
        // From the knees down over the feet and out along the ground.
        V[][] knot = new V[8][7];
        for (int i = 0; i < 8; i++) {
            for (int k = 0; k < 7; k++) {
                double u = k / 6.0, x = (i - 3.5) * (0.085 + 0.030 * u);
                double y = u < 0.55 ? 0.50 - 0.80 * u + 0.02 * Math.cos(i * 2.1) : 0.055 + 0.012 * Math.sin(i * 1.7 + k);
                knot[i][k] = V.of(x, Math.max(0.03, y), 0.30 + 0.62 * u);
            }
        }
        for (int i = 0; i < 8; i++) {
            for (int k = 0; k < 7; k++) {
                if (k < 6 && i + (k & 1) < 8) {
                    cap(knot[i][k], knot[Math.min(7, i + (k & 1))][k + 1], 0.011, 0.011, TWINE);
                }
                if (k < 6 && i > 0) {
                    cap(knot[i][k], knot[i - 1 + (k & 1)][k + 1], 0.011, 0.011, TWINE);
                }
            }
            if (i % 2 == 0) {
                ball(knot[i][6], 0.030, WOOD);
            }
        }
        cap(p.handR, p.handL.add(V.of(-0.03, 0, 0.03)), 0.007, 0.007, TWINE);
    }

    // ------------------------------------------------ shepherds and fishers

    /** Both hands on top of the crook and his weight on it, one foot over the other; he looks along the flock. */
    private static Pose leaning(double t) {
        Pose p = idle(Item.NONE, t);
        double look = Math.sin(t * 2 * Math.PI);
        V foot = V.of(0.03, 0.04, 0.42), d = V.of(-0.01, 1, -0.10).norm();
        p.itemBase = foot;
        p.itemDir = d;
        p.itemUp = V.of(0, 0, 1);
        p.handR = foot.add(d, 1.24);
        p.handL = foot.add(d, 1.33);
        p.pelvis = V.of(0.05, 0.875 - 0.004 * look, -0.02);
        p.lean = 0.17;
        p.headPitch = -0.10;
        p.twist = 0.17 * look;
        p.footL = V.of(0.10, 0.06, -0.02);
        p.footR = V.of(0.02, 0.07, 0.13);
        return p;
    }

    /** Two fingers to his mouth, twice; then the arm out, that way, round them. */
    private static Pose whistle(double t) {
        Pose p = leaning(0);
        double up = ease(t / 0.16) * (1 - ease((t - 0.52) / 0.12)), out = ease((t - 0.52) / 0.14) * (1 - ease((t - 0.82) / 0.18));
        double all = ease(t / 0.16) * (1 - ease((t - 0.82) / 0.18));
        double blow = Math.max(0, Math.sin((t - 0.16) / 0.36 * 2 * Math.PI)) * up;
        p.handR = p.handR.lerp(V.of(-0.03, 1.47, 0.21), up).lerp(V.of(-0.62, 1.42 + 0.05 * Math.sin(t * 8 * Math.PI), 0.34), out);
        p.lean -= 0.11 * all;
        p.headPitch -= 0.10 * blow;
        p.twist = -0.30 * out;
        p.footR = p.footR.lerp(V.of(-0.13, 0.06, 0.06), all);
        p.pelvis = p.pelvis.lerp(V.of(0, 0.90, 0), all);
        return p;
    }

    /** Cross-legged in the grass, the crook beside him, swaying a little to his own tune. */
    private static Pose piping(double t) {
        Pose p = sit(Item.CROOK, t);
        double sway = Math.sin(t * 2 * Math.PI), a = Math.max(0, Math.sin(t * 6 * Math.PI)), b = Math.max(0, -Math.sin(t * 6 * Math.PI));
        p.lean = 0.10 + 0.03 * sway;
        p.twist = 0.10 * sway;
        p.headPitch = 0.10;
        p.handL = V.of(0.045, 0.735 + 0.012 * a, 0.31);
        p.handR = V.of(-0.045, 0.66 + 0.012 * b, 0.38);
        p.piping = true;
        return p;
    }

    private static Pose pipeUp(double k) {
        Pose p = blend(sit(Item.CROOK, 0), piping(0), ease(k));
        p.kneesUp = true;
        p.piping = k > 0.6;
        return p;
    }

    /** A bite: the rod up, the fish swung in on the line, taken off the hook, and the line out again. */
    private static Pose land(double t) {
        double up = ease((t - 0.14) / 0.24) * (1 - ease((t - 0.70) / 0.22)), take = ease((t - 0.36) / 0.14) * (1 - ease((t - 0.68) / 0.12));
        Pose p = fish(0);
        V d = p.itemDir.lerp(V.of(0.05, 1.45, 0.62).norm(), up).add(V.of(0, t < 0.14 ? -0.16 * Math.sin(t / 0.14 * Math.PI) : 0, 0)).norm();
        p.itemDir = d;
        p.itemBase = p.itemBase.add(V.of(0, 0.05 * up, -0.02 * up));
        p.handR = p.itemBase.add(d, 0.10);
        p.caught = t > 0.24 && t < 0.70;
        p.reeled = t >= 0.70 && t < 0.86;
        p.line = 0.7 + 0.75 * up;
        V tip = p.itemBase.add(d, 1.9);
        p.handL = p.itemBase.add(d, 0.36).lerp(V.of(tip.x, Math.min(1.35, tip.y - p.line - 0.02), Math.min(0.60, tip.z)), take);
        p.lean = 0.06 - 0.12 * up + 0.10 * take;
        p.headPitch = 0.10 * take;
        p.footL = V.of(0.13, 0.06, 0.12);
        p.footR = V.of(-0.13, 0.06, -0.12);
        return p;
    }

    /** Seated in the boat with empty hands, the rod along the bottom of it. */
    private static Pose rested() {
        Pose p = sit(Item.NONE, 0);
        p.footL = V.of(0.12, 0.05, 0.40);
        p.footR = V.of(-0.12, 0.05, 0.36);
        p.lean = 0.12;
        p.itemBase = V.of(-0.24, 0.30, -0.30);
        p.itemDir = V.of(0.06, 0.13, 1).norm();
        p.itemUp = V.of(0, 1, 0);
        p.reeled = true;
        return p;
    }

    private static Pose stow(double k) {
        Pose p = blend(angle(0.5), rested(), ease(k));
        p.kneesUp = true;
        p.reeled = true;
        return p;
    }

    /** A pull from a leather bottle. */
    private static Pose swig(double t) {
        Pose p = rested();
        double up = ease(t / 0.30) * (1 - ease((t - 0.70) / 0.30));
        p.handR = p.handR.lerp(V.of(-0.05, 0.86, 0.20), up);
        p.headPitch = -0.24 * up;
        p.lean -= 0.10 * up;
        p.flask = true;
        return p;
    }

    /** Hand over hand, turned to the side it comes in over. */
    private static Pose haul(double t) {
        Pose p = rested();
        p.lean = 0.28 + 0.05 * Math.cos(4 * Math.PI * t);
        p.twist = 0.50 + 0.06 * Math.sin(2 * Math.PI * t);
        p.headPitch = 0.12;
        p.handL = pulled(t, 0.06);
        p.handR = pulled(t + 0.5, -0.10);
        p.haul = t;
        return p;
    }

    /** A hand drawing net from over the gunwale to his lap, and reaching out again above it. */
    private static V pulled(double t, double z) {
        double u = t - Math.floor(t), in = u < 0.55 ? ease(u / 0.55) : 1 - ease((u - 0.55) / 0.45);
        return V.of(0.50 - 0.30 * in, 0.50 + 0.03 * in + (u < 0.55 ? 0 : 0.11 * Math.sin((u - 0.55) / 0.45 * Math.PI)), 0.24 + z);
    }

    private static Pose letGo(double k) {
        Pose p = blend(haul(0), rested(), ease(k));
        p.kneesUp = true;
        p.reeled = true;
        p.haul = 0;
        p.over = 1 - k;
        return p;
    }

    /** From the water up the side, over it, and down in a heap by his feet, with what is in it. */
    private void haulNet(Pose p) {
        V[] way = {V.of(0.16, 0.26, 0.30), V.of(0.30, 0.44, 0.27), V.of(0.50, 0.45, 0.24), V.of(0.63, 0.24, 0.24), V.of(0.74, 0.015, 0.25)};
        int rows = 9;
        V[][] knot = new V[rows + 1][6];
        for (int k = 0; k <= rows; k++) {
            // Two rows come in to a pull, so that the last frame runs into the first.
            double u = Math.max(0, Math.min(1, (k - 2 * p.haul) / (rows - 2.0)));
            u = 1 - (1 - u) * p.over;
            double at = u * (way.length - 1);
            int i = Math.min(way.length - 2, (int) at);
            V c = way[i].lerp(way[i + 1], at - i);
            double half = 0.13 + 0.12 * u;
            for (int j = 0; j < 6; j++) {
                knot[k][j] = c.add(V.of(0, 0.012 * Math.cos(j * 2.3 + i), (j / 2.5 - 1) * half));
            }
        }
        for (int k = 0; k < rows; k++) {
            for (int j = 0; j < 6; j++) {
                int a = j + ((k & 1) == 0 ? 1 : -1);
                cap(knot[k][j], knot[k + 1][j], 0.010, 0.010, TWINE);
                if (a >= 0 && a < 6) {
                    cap(knot[k][j], knot[k + 1][a], 0.010, 0.010, TWINE);
                }
            }
            if ((k & 1) == 0) {
                ball(knot[k][0], 0.030, WOOD);
                ball(knot[k][5], 0.030, WOOD);
                V fish = knot[k][2].lerp(knot[k][3], 0.5).add(V.of(0.03, 0.02, 0));
                ell(fish, V.of(0.03, 0, 0), V.of(0, 0.045, 0), V.of(0, 0, 0.10), FISH);
            }
        }
        // What is in already.
        double heap = p.over;
        ell(V.of(0.13, 0.20, 0.30), V.of(0.13 * heap + 0.01, 0, 0), V.of(0, 0.08 * heap + 0.01, 0), V.of(0, 0, 0.15 * heap + 0.01), TWINE);
        ell(V.of(0.12, 0.20 + 0.08 * heap, 0.33), V.of(0.10 * heap + 0.01, 0, 0), V.of(0, 0.03, 0), V.of(0, 0, 0.035), FISH);
    }

    private static final Mat SAWDUST = Mat.of(0xD8B880), TWINE = Mat.of(0xC2B08A);

    // ---------------------------------------------------------- animation

    private static Pose pose(Body body, Item item, Anim anim, double t) {
        switch (anim) {
            case WALK:
                return walk(item, t, false);
            case CARRY:
                return walk(item, t, true);
            case WORK:
                return work(item, t);
            case ATTACK:
                return attack(item, t);
            case DEATH:
                return death(item, t);
            case SIT:
                return sit(item, t);
            case ATTACK2:
                return attack2(item, t);
            case HIT:
                return hit(item, t);
            case PARRY:
                return parry(body, item, t);
            case DEATH_BACK:
                return deathBack(item, t);
            case DEATH_LEFT:
                return deathSide(item, t, 1);
            case DEATH_RIGHT:
                return deathSide(item, t, -1);
            case FLOW:
            case FLOW_BACK:
                return flow(item, (t * anim.frames + 1) / (anim.frames + 1.0), anim == Anim.FLOW_BACK);
            case READY:
                return blend(idle(item, 0), guard(item), ease((t * anim.frames + 1) / (anim.frames + 1.0)));
            case BENT:
                return bent(item, t);
            case LURCH:
                return lurch(item, t);
            case TUMBLE_LEFT:
                return tumble(t, 1);
            case TUMBLE_RIGHT:
                return tumble(t, -1);
            case RUN:
                return run(t);
            case RING:
                return ring(t);
            case CRANK:
                return crank(t);
            case SQUAT:
                return squat(t);
            case THROW:
                return throwing((t * anim.frames + 1) / (anim.frames + 1.0));
            case GLIDE:
                return gliding(t);
            case SWING:
                return swinging(t);
            case CLAP: {
                Pose p = idle(Item.NONE, 0);
                double wide = 0.5 + 0.5 * Math.cos(2 * Math.PI * t), bob = Math.abs(Math.sin(Math.PI * t));
                p.handL = V.of(0.045 + 0.17 * wide, 1.18 + 0.03 * wide, 0.36);
                p.handR = V.of(-0.045 - 0.17 * wide, 1.18 + 0.03 * wide, 0.36);
                p.pelvis = p.pelvis.add(V.of(0, -0.025 * bob, 0));
                p.headPitch = 0.04 - 0.08 * bob;
                return p;
            }
            case TOAST:
                return toast(t);
            case STRUM:
            case DRUMMING:
            case TOOTLE:
                return playing(anim, t);
            case PUSH: {
                Pose p = walk(Item.NONE, t, false);
                p.lean = 0.62;
                p.headPitch = -0.34;
                p.pelvis = p.pelvis.add(V.of(0, -0.10, -0.06));
                p.handL = V.of(0.17, 0.80, 0.62);
                p.handR = V.of(-0.17, 0.80, 0.62);
                return p;
            }
            case SCATTER:
                return scatter(t);
            case WAVE:
                return wave(t);
            case ROW:
                return row(t);
            case ANGLE:
                return angle(t);
            case OFFER:
                return offer(t);
            case SAW:
                return saw(t);
            case PUMP:
                return pump(t);
            case MEND:
                return mend(t);
            case WARM:
                return warm(t);
            case EAT:
                return eat(t);
            case LOUNGE:
                return lounge(t);
            case HONE:
                return hone(t);
            case SLEEP:
                return sleep(t);
            case CLIMB:
                return climb(t);
            case WORK2:
                return workOther(item, t);
            case PAUSE:
                return pause(item, t);
            case TAKE:
                return take(item, t * Anim.TAKE.cycle);
            case LIFT:
                return lift(item, t * Anim.LIFT.frames / (Anim.LIFT.frames - 1.0));
            case LEAN:
                return leaning(t);
            case LEAN_IN:
                return blend(idle(item, 0), leaning(0), ease((t * anim.frames + 1) / (anim.frames + 1.0)));
            case WHISTLE:
                return whistle(t);
            case PIPING:
                return piping(t);
            case PIPE_UP:
                return pipeUp((t * anim.frames + 1) / (anim.frames + 1.0));
            case HAUL:
                return haul(t);
            case STOW:
                return stow((t * anim.frames + 1) / (anim.frames + 1.0));
            case LET_GO:
                return letGo((t * anim.frames + 1) / (anim.frames + 1.0));
            case SWIG:
                return swig(t);
            case RISE:
                return rise(item, t * Anim.RISE.frames / (Anim.RISE.frames - 1.0));
            case EASE:
                return easing(item, (t * anim.frames + 1) / (anim.frames + 1.0));
            case FIDDLE:
                return fiddle(item, (t * anim.frames + 1) / (anim.frames + 1.0));
            case COLD:
                return cold(item, t * anim.frames);
            case KNEEL:
                return kneel(item, t * anim.frames);
            case IDLE:
            default:
                return idle(item, t);
        }
    }

    // ------------------------------------------------------ standing about

    /** 0 outside a stretch of time, 1 within it, and {@code edge} to come and go. */
    private static double during(double t, double from, double to, double edge) {
        return ease((t - from) / edge) * ease((to - t) / edge);
    }

    /** On the one leg, the other foot eased out and set down again; a thumb in the belt; a look about. */
    private static Pose easing(Item item, double t) {
        Pose p = idle(item, 0);
        double on = during(t, 0, 1, 0.24), step = Math.sin(Math.PI * during(t, 0.04, 1.6, 0.26));
        double back = Math.sin(Math.PI * during(t, 0.72, 1.8, 0.24));
        p.pelvis = p.pelvis.add(V.of(0.050 * on, -0.014 * on, 0));
        p.lean += 0.02 * on;
        p.twist = -0.10 * on;
        p.footR = p.footR.add(V.of(-0.035 * on, 0.045 * Math.max(step, back), 0.085 * on));
        p.headYaw = 0.80 * during(t, 0.12, 0.50, 0.13) - 0.75 * during(t, 0.50, 0.90, 0.13);
        p.headPitch -= 0.03 * on;
        if (item != Item.BOW && item != Item.SWORD) {
            p.handL = p.handL.lerp(V.of(0.185, 0.985, 0.115), on);
        }
        return p;
    }

    /** Seeing to what is in his hands; with nothing in them, arms over his head and a good stretch. */
    private static Pose fiddle(Item item, double t) {
        Pose p = idle(item, 0);
        double on = during(t, 0, 1, 0.26);
        switch (item) {
            case HOE:
            case AXE:
            case ROD: {
                // Hitched up on the shoulder, twice, and a hand to the small of the back.
                double hitch = Math.sin(Math.PI * Math.max(0, Math.min(1, (t - 0.20) / 0.18))) + 0.7 * Math.sin(Math.PI * Math.max(0, Math.min(1, (t - 0.46) / 0.16)));
                V by = V.of(0, 0.085 * hitch, 0.030 * hitch);
                p.handR = p.handR.add(by);
                p.itemBase = p.itemBase.add(by);
                p.handL = p.handL.lerp(V.of(0.30, 0.92, -0.04), ease(t / 0.16)).lerp(V.of(0.15, 1.02, -0.15), during(t, 0.10, 0.90, 0.20));
                p.handL = p.handL.lerp(V.of(0.25, 0.75, 0.04), ease((t - 0.84) / 0.16));
                p.lean -= 0.12 * on;
                p.headPitch = -0.08 * on;
                break;
            }
            case CROOK:
            case SPEAR: {
                // The butt on the ground, both hands up the shaft and his weight on it.
                V d = V.of(0.10 * on, 1, 0.12 - 0.20 * on).norm(), foot = p.itemBase.add(V.of(0, -0.09 * on, 0.13 * on));
                p.itemBase = foot;
                p.itemDir = d;
                p.itemUp = V.of(0, -d.z, d.y).norm();
                p.handR = foot.add(d, 0.85 + 0.20 * on);
                p.handL = p.handL.lerp(foot.add(d, 1.22), on);
                p.pelvis = p.pelvis.add(V.of(-0.035 * on, -0.02 * on, 0));
                p.footL = p.footL.add(V.of(0.02 * on, 0, -0.06 * on));
                p.lean += 0.08 * on;
                p.headYaw = 0.35 * Math.sin(2 * Math.PI * t) * on;
                p.headPitch = 0.05 * on;
                break;
            }
            case SWORD: {
                // The blade brought across and turned over, an eye along its edge.
                double over = 0.9 * Math.sin(2 * Math.PI * Math.max(0, Math.min(1, (t - 0.28) / 0.44)));
                V d = V.of(0.80, 0.35, 0.49).norm(), flat = V.of(-0.40, 0.915, 0).norm(), edge = d.cross(flat).norm();
                p.handR = p.handR.lerp(V.of(-0.13, 1.10, 0.31), on);
                p.itemBase = p.handR;
                p.itemDir = turned(p.itemDir, d, on);
                p.itemUp = turned(p.itemUp, flat.mul(Math.cos(over)).add(edge, Math.sin(over)), on);
                p.headYaw = 0.40 * on;
                p.headPitch = 0.12 * on;
                p.lean += 0.03 * on;
                break;
            }
            case BOW: {
                // Held up before him, the string tried with two fingers, twice.
                double pull = Math.pow(Math.sin(Math.PI * Math.max(0, Math.min(1, (t - 0.26) / 0.48)) * 2), 2);
                p.handL = p.handL.lerp(V.of(0.10, 1.12, 0.40), on);
                p.itemBase = p.handL;
                p.handR = p.handR.lerp(p.handL.add(V.of(-0.02, 0.01, -0.17 - 0.07 * pull)), on);
                p.headPitch = 0.10 * on;
                p.headYaw = 0.12 * on;
                break;
            }
            default: {
                // Out to the sides and up, back bent, on his toes; and down the same way.
                double up = during(t, 0.14, 0.86, 0.24);
                for (int e = -1; e <= 1; e += 2) {
                    V out = V.of(e * 0.50, 1.22, 0.02), top = V.of(e * (0.17 + 0.03 * Math.sin(6 * Math.PI * t)), 1.85, -0.05);
                    V hand = V.of(e * 0.25, 0.75, 0.04).lerp(out, during(t, 0, 1, 0.20)).lerp(top, up);
                    if (e > 0) {
                        p.handL = hand;
                    } else {
                        p.handR = hand;
                    }
                }
                p.lean -= 0.17 * up;
                p.headPitch = -0.16 * up;
                p.pelvis = p.pelvis.add(V.of(0, 0.018 * up, 0.035 * up));
                p.twist = 0.10 * Math.sin(4 * Math.PI * t) * up;
                break;
            }
        }
        return p;
    }

    /** Hunched over his hands, or over the one that is free, and from foot to foot. */
    private static Pose cold(Item item, double frame) {
        Pose p = idle(item, 0);
        double on = ease((frame + 1) / 7), t = Math.max(0, frame - 6) / 12, beat = Math.sin(6 * Math.PI * t);
        double l = Math.max(0, Math.sin(2 * Math.PI * t)), q = Math.max(0, -Math.sin(2 * Math.PI * t));
        V mouth = V.of(0, 1.36, 0.27);
        if (item == Item.NONE || item == Item.KNIFE) {
            p.handL = p.handL.lerp(mouth.add(V.of(0.040, 0.022 * beat, 0.020 * beat)), on);
            p.handR = p.handR.lerp(mouth.add(V.of(-0.040, -0.022 * beat, -0.020 * beat)), on);
        } else if (item == Item.BOW) {
            p.handR = p.handR.lerp(mouth.add(V.of(-0.015, 0.012 * beat, -0.010)), on);
        } else {
            p.handL = p.handL.lerp(mouth.add(V.of(0.015, 0.012 * beat, -0.010)), on);
        }
        p.lean += 0.10 * on;
        p.headPitch = 0.10 * on;
        p.footL = p.footL.add(V.of(0, 0.085 * l, 0.02 * l));
        p.footR = p.footR.add(V.of(0, 0.085 * q, 0.02 * q));
        p.pelvis = p.pelvis.add(V.of(0.028 * (q - l), -0.020 * on + 0.012 * (l + q), 0));
        return p;
    }

    /**
     * Sitting cross-legged on the ground, hands on the knees, weapon laid
     * down beside - how men rest round a camp fire.
     */
    private static Pose sit(Item item, double t) {
        Pose p = new Pose();
        double breath = Math.sin(t * Math.PI * 2);
        p.pelvis = V.of(0, 0.24, -0.04);
        p.lean = 0.16 + 0.015 * breath;
        p.kneesUp = true;
        p.footL = V.of(-0.10, 0.05, 0.36);
        p.footR = V.of(0.10, 0.05, 0.30);
        p.handL = V.of(0.20, 0.42 + 0.006 * breath, 0.24);
        p.handR = V.of(-0.20, 0.42 + 0.006 * breath, 0.24);
        if (item != Item.NONE) {
            p.itemBase = V.of(-0.46, 0.05, -0.55);
            if (item == Item.BOW) {
                p.itemDir = V.of(0, 1, 0);
                p.itemUp = V.of(0, 0, 1);
                p.itemBase = V.of(-0.45, 0.03, 0.0);
            } else {
                p.itemDir = V.of(0.06, 0, 1).norm();
                p.itemUp = V.of(0, 1, 0);
            }
        }
        return p;
    }

    /**
     * Seated at the oars. The stroke is the whole body: reach forward with
     * the blades out of the water, drop them in, lean back and pull.
     */
    private static Pose row(double t) {
        Pose p = sit(Item.NONE, t);
        double ph = t * Math.PI * 2;
        double pull = Math.cos(ph);
        p.lean = 0.14 + 0.16 * pull;
        p.footL = V.of(0.12, 0.05, 0.42);
        p.footR = V.of(-0.12, 0.05, 0.42);
        double hz = 0.30 + 0.16 * pull;
        double hy = 0.46 + 0.05 * Math.sin(ph);
        p.handL = V.of(0.20, hy, hz);
        p.handR = V.of(-0.20, hy, hz);
        p.lockL = V.of(0.46, 0.34, 0.06);
        p.lockR = V.of(-0.46, 0.34, 0.06);
        p.oarL = oarTip(p.handL, p.lockL, Math.sin(ph));
        p.oarR = oarTip(p.handR, p.lockR, Math.sin(ph));
        return p;
    }

    private static V oarTip(V hand, V lock, double lift) {
        V d = lock.sub(hand).norm();
        V tip = lock.add(d, 0.95);
        // The blade dips in on the drive and clears the water on the return.
        double y = Math.max(0.02, tip.y + 0.12 + 0.12 * lift);
        return V.of(tip.x, y, tip.z);
    }

    /**
     * Fishing from a boat: cast, wait with the float bobbing, strike and
     * swing the catch out of the water. Eight frames, so the cast is quick
     * and the waiting is most of the loop, as it is in life.
     */
    private static Pose angle(double t) {
        Pose p = sit(Item.NONE, t);
        p.footL = V.of(0.12, 0.05, 0.40);
        p.footR = V.of(-0.12, 0.05, 0.36);
        V butt = V.of(-0.10, 0.38, 0.16);
        V d;
        if (t < 0.25) {
            // Rod swept up over the shoulder and flicked forward.
            double u = ease(t / 0.25);
            V back = V.of(0.0, 1.0, -0.35).norm();
            V out = V.of(0.03, 0.40, 1).norm();
            d = back.lerp(out, u).norm();
        } else if (t < 0.75) {
            double bob = Math.sin((t - 0.25) / 0.5 * Math.PI * 4);
            d = V.of(0.03, 0.40 + 0.02 * bob, 1).norm();
            p.bobber = true;
        } else {
            double u = ease((t - 0.75) / 0.25);
            d = V.of(0.03, 0.40, 1).norm().lerp(V.of(0.0, 1.1, 0.5).norm(), u).norm();
            p.caught = true;
        }
        p.lean = 0.12;
        p.itemBase = butt;
        p.itemDir = d;
        p.itemUp = V.of(0, 1, 0);
        p.handR = butt.add(d, 0.08);
        p.handL = butt.add(d, 0.34);
        return p;
    }

    private static Pose idle(Item item, double t) {
        Pose p = new Pose();
        double breath = Math.sin(t * Math.PI * 2);
        double sway = Math.sin(t * Math.PI * 2 + 0.7);
        // Breathing, and the weight drifting slowly from foot to foot.
        p.pelvis = V.of(0.012 * sway, 0.90 - 0.005 * breath, 0);
        p.lean = 0.03 + 0.012 * breath;
        p.headPitch = 0.02 * sway;
        p.footL = V.of(0.12, 0.06, 0.03);
        p.footR = V.of(-0.12, 0.06, -0.02);
        p.handL = V.of(0.25, 0.75 + 0.008 * breath, 0.04);
        p.handR = V.of(-0.25, 0.75 + 0.008 * breath, 0.04);
        restItem(p, item, 0);
        return p;
    }

    /** Where each tool sits when it is merely being carried. */
    private static void restItem(Pose p, Item item, double swing) {
        switch (item) {
            case HOE:
            case AXE:
            case ROD: {
                // Over the right shoulder, head behind.
                p.handR = V.of(-0.19, 1.30, 0.17 + swing * 0.02);
                V d = V.of(0.03, 0.42, -1).norm();
                double grip = item == Item.ROD ? 0.25 : 0.18;
                p.itemBase = p.handR.add(d, -grip);
                p.itemDir = d;
                p.itemUp = V.of(0, 1, 0.4).norm();
                p.reeled = item == Item.ROD;
                break;
            }
            case CROOK:
            case SPEAR: {
                p.handR = V.of(-0.24, 0.98, 0.14 + swing * 0.04);
                V d = V.of(0, 1, 0.12).norm();
                p.itemBase = p.handR.add(d, -0.85);
                p.itemDir = d;
                p.itemUp = V.of(0, 0, 1);
                break;
            }
            case SWORD: {
                // Point up and forward, at the ready.
                p.handR = V.of(-0.24, 0.86, 0.20 + swing * 0.03);
                p.itemBase = p.handR;
                p.itemDir = V.of(-0.05, 0.75, 0.66).norm();
                p.itemUp = V.of(1, 0, 0);
                p.handL = V.of(0.22, 0.98, 0.24);
                break;
            }
            case BOW: {
                p.handL = V.of(0.25, 0.80 + swing * 0.02, 0.06 - swing * 0.08);
                p.itemBase = p.handL;
                p.itemDir = V.of(0, 0, 1);
                p.itemUp = V.of(0, 1, 0.15).norm();
                break;
            }
            case KNIFE: {
                // In its sheath at the belt.
                p.itemBase = V.of(-0.18, 0.95, 0.06);
                p.itemDir = V.of(0, -1, 0.15).norm();
                p.itemUp = V.of(1, 0, 0);
                break;
            }
            case NONE:
            default:
                break;
        }
    }

    private static Pose walk(Item item, double t, boolean carry) {
        Pose p = new Pose();
        double stride = 0.32;
        // A real gait, not two feet sliding on sine waves: each foot is
        // planted for six tenths of the cycle and slides back under the
        // body as it moves forward, then lifts, swings through quickly and
        // reaches out to land again. Both feet are briefly down together
        // between steps, which is what makes a walk read as a walk.
        double zl = footZ(t, stride), zr = footZ(t + 0.5, stride);
        p.footL = V.of(0.10, 0.06 + footLift(t), zl);
        p.footR = V.of(-0.10, 0.06 + footLift(t + 0.5), zr);
        // The body rides highest over a planted foot and dips as the weight
        // passes from one foot to the other.
        p.pelvis = V.of(0, 0.890 + 0.020 * Math.cos(Math.PI * 2 * (2 * t - 0.6)), 0.02);
        p.lean = carry ? 0.14 : 0.08;
        // The shoulders turn against the hips.
        p.twist = 0.13 * (zl - zr) / (2 * stride);
        p.headPitch = -0.02 * Math.cos(Math.PI * 2 * (2 * t - 0.6));
        // Arms swing against the legs, the forward hand a little higher.
        double armL = zr / stride, armR = zl / stride;
        p.handL = V.of(0.24, 0.75 + 0.05 * Math.max(0, armL), 0.04 + 0.21 * armL);
        p.handR = V.of(-0.24, 0.75 + 0.05 * Math.max(0, armR), 0.04 + 0.21 * armR);
        double ph = t * Math.PI * 2;
        if (carry) {
            Load load = loadFor(item);
            p.load = load;
            if (load == Load.BASKET || load == Load.DAIRY) {
                p.handL = V.of(0.15, 0.92, 0.26);
                p.handR = V.of(-0.15, 0.92, 0.26);
            } else {
                p.handR = V.of(-0.16, 1.46, 0.10);
                p.handL = V.of(0.02, 1.46, 0.16);
            }
        } else {
            restItem(p, item, Math.sin(ph));
        }
        return p;
    }

    /** A child at a run: off the ground between steps, heels flying up behind, elbows going. */
    private static Pose run(double t) {
        Pose p = new Pose();
        V[] foot = new V[2];
        double[] ahead = new double[2];
        for (int i = 0; i < 2; i++) {
            double u = t + i * 0.5;
            u -= Math.floor(u);
            double z, y = 0.06;
            if (u < 0.36) {
                z = 0.40 - 0.80 * u / 0.36;
            } else {
                double k = (u - 0.36) / 0.64;
                z = -0.40 + 0.80 * ease(k);
                y += 0.34 * Math.sin(Math.PI * Math.pow(k, 0.75));
            }
            ahead[i] = z / 0.40;
            foot[i] = V.of(i == 0 ? 0.08 : -0.08, y, z);
        }
        p.footL = foot[0];
        p.footR = foot[1];
        p.pelvis = V.of(0, 0.87 + 0.04 * Math.cos(4 * Math.PI * (t - 0.43)), 0.04);
        p.lean = 0.24;
        p.headPitch = -0.12;
        p.twist = 0.12 * (ahead[0] - ahead[1]);
        p.handL = V.of(0.24, 1.06 + 0.12 * Math.max(0, ahead[1]), 0.12 + 0.28 * ahead[1]);
        p.handR = V.of(-0.24, 1.06 + 0.12 * Math.max(0, ahead[0]), 0.12 + 0.28 * ahead[0]);
        return p;
    }

    /** Hand in hand in a ring, sideways to the left: a step apart, a step together, with a hop in it. */
    private static Pose ring(double t) {
        Pose p = new Pose();
        double open = 0.5 - 0.5 * Math.cos(2 * Math.PI * t), hop = Math.abs(Math.sin(2 * Math.PI * t));
        p.footL = V.of(0.07 + 0.17 * open, 0.06 + (t < 0.5 ? 0.12 * hop : 0), 0.02);
        p.footR = V.of(-0.07 - 0.17 * open, 0.06 + (t < 0.5 ? 0 : 0.12 * hop), 0.02);
        p.pelvis = V.of(0, 0.87 + 0.04 * hop, 0);
        p.lean = -0.04;
        p.headPitch = -0.06;
        p.handL = V.of(0.50, 1.10 + 0.05 * hop, 0.10);
        p.handR = V.of(-0.50, 1.10 + 0.05 * hop, 0.10);
        return p;
    }

    /** Down on the heels over knucklebones: one hand on a knee, the other tossing and catching. */
    private static Pose squat(double t) {
        Pose p = new Pose();
        double toss = Math.max(0, Math.sin(2 * Math.PI * t));
        p.pelvis = V.of(0, 0.32, -0.10);
        p.lean = 0.52;
        p.headPitch = 0.14 - 0.30 * toss;
        p.footL = V.of(0.15, 0.06, 0.12);
        p.footR = V.of(-0.15, 0.06, 0.04);
        p.handL = V.of(0.18, 0.46, 0.26);
        p.handR = V.of(-0.10, 0.20 + 0.34 * toss, 0.46);
        return p;
    }

    /** A fold of the apron held up in one hand, grain taken from it and thrown out in a sweep. */
    /** Two steps and two hops to the bar, both hands held out to the other. */
    private static Pose swinging(double t) {
        Pose p = new Pose();
        double a = 2 * Math.PI * t, hop = Math.abs(Math.sin(a));
        p.footL = V.of(0.10 + 0.05 * Math.cos(a), 0.06 + (t < 0.5 ? 0.17 * hop : 0), 0.03 + (t < 0.5 ? 0.16 * hop : 0));
        p.footR = V.of(-0.10 - 0.05 * Math.cos(a), 0.06 + (t < 0.5 ? 0 : 0.17 * hop), 0.03 + (t < 0.5 ? 0 : 0.16 * hop));
        p.pelvis = V.of(0.02 * Math.sin(a), 0.87 + 0.05 * hop, 0);
        p.lean = -0.07;
        p.twist = 0.10 * Math.sin(a);
        p.headPitch = -0.04;
        p.headYaw = 0.16 * Math.sin(a);
        p.handL = V.of(0.20, 1.20 + 0.05 * hop, 0.46);
        p.handR = V.of(-0.20, 1.20 + 0.05 * hop, 0.46);
        return p;
    }

    /** The mug at his chest, held up to the company, drunk from with the head back, and down again. */
    private static Pose toast(double t) {
        Pose p = idle(Item.NONE, 0);
        double up = during(t, 0.10, 0.46, 0.13), drink = during(t, 0.42, 0.84, 0.13);
        V chest = V.of(-0.13, 1.06, 0.30);
        p.handR = chest.lerp(V.of(-0.16, 1.66, 0.40), up).lerp(V.of(-0.035, 1.42, 0.27), drink);
        p.handL = p.handL.lerp(V.of(0.185, 0.985, 0.115), 1);
        p.headPitch = -0.10 * up - 0.34 * drink;
        p.lean -= 0.10 * drink;
        p.prop = Prop.MUG;
        return p;
    }

    /** One of the players, keeping time with a knee. */
    private static Pose playing(Anim anim, double t) {
        Pose p = idle(Item.NONE, 0);
        double a = 2 * Math.PI * t, beat = Math.abs(Math.sin(a));
        p.pelvis = p.pelvis.add(V.of(0.015 * Math.sin(a), -0.020 * beat, 0));
        p.footR = p.footR.add(V.of(-0.03, 0.035 * Math.max(0, Math.sin(2 * a)), 0.07));
        p.twist = 0.06 * Math.sin(a);
        if (anim == Anim.STRUM) {
            double s = Math.sin(4 * a);
            p.handL = V.of(0.43, 1.30 + 0.012 * Math.sin(2 * a), 0.25);
            p.handR = V.of(-0.05 + 0.012 * s, 1.07 - 0.050 * s, 0.37);
            p.headYaw = 0.30;
            p.headPitch = 0.10;
            p.prop = Prop.LUTE;
        } else if (anim == Anim.DRUMMING) {
            // Long, short-short: the right hand on the beat, the left between.
            double r = Math.pow(Math.abs(Math.cos(a)), 3), l = Math.pow(Math.abs(Math.cos(2 * a)), 3) * (1 - r);
            p.handR = V.of(-0.05, 1.20 - 0.17 * r, 0.40);
            p.handL = V.of(0.24, 1.18 - 0.14 * l, 0.36);
            p.headPitch = 0.05 * beat;
            p.prop = Prop.TABOR;
        } else {
            double x = Math.max(0, Math.sin(3 * a)), y = Math.max(0, -Math.sin(3 * a));
            p.handL = V.of(0.045, 1.28 + 0.012 * x, 0.35);
            p.handR = V.of(-0.045, 1.19 + 0.012 * y, 0.41);
            p.headPitch = 0.08 - 0.08 * beat;
            p.lean += 0.04 * Math.sin(a);
            p.prop = Prop.PIPE;
        }
        return p;
    }

    /** Stooping, both hands in the snow; up with it, back with the arm, and it is gone. */
    private static Pose throwing(double t) {
        Pose p = idle(Item.NONE, 0);
        double down = during(t, 0, 0.40, 0.17), press = during(t, 0.30, 0.56, 0.10), back = during(t, 0.48, 0.76, 0.13);
        double cast = ease((t - 0.620) / 0.150) * (1 - ease((t - 0.80) / 0.20));
        p.pelvis = p.pelvis.add(V.of(0, -0.26 * down, -0.10 * down + 0.10 * cast));
        p.lean = p.lean * (1 - down) + 0.80 * down - 0.14 * back + 0.34 * cast;
        p.headPitch = -0.20 * down;
        V low = V.of(0.10, 0.26, 0.46), chest = V.of(0.04, 1.02, 0.26);
        p.handL = p.handL.lerp(low, down).lerp(chest, press).lerp(V.of(0.26, 1.18, 0.42), back).lerp(V.of(0.30, 0.84, -0.08), cast);
        p.handR = p.handR.lerp(V.of(-0.10, 0.26, 0.46), down).lerp(V.of(-0.04, 1.04, 0.26), press).lerp(V.of(-0.36, 1.50, -0.26), back)
                .lerp(V.of(-0.06, 1.10, 0.58), cast);
        p.twist = -0.42 * back + 0.40 * cast;
        p.footL = p.footL.add(V.of(0, 0, 0.16 * Math.max(back, cast)));
        p.footR = p.footR.add(V.of(0, 0, -0.10 * Math.max(back, cast)));
        p.ball = t > 0.20 && t < 0.71 ? 0.085 : 0;
        return p;
    }

    /** One foot before the other, knees bent, arms out and never quite steady. */
    private static Pose gliding(double t) {
        Pose p = idle(Item.NONE, 0);
        double s = Math.sin(2 * Math.PI * t), c = Math.cos(2 * Math.PI * t);
        p.pelvis = p.pelvis.add(V.of(0.012 * s, -0.12, -0.03));
        p.footL = p.footL.add(V.of(-0.04, 0, 0.22));
        p.footR = p.footR.add(V.of(0.02, 0, -0.18));
        p.lean = 0.12 + 0.03 * c;
        p.twist = -0.30 + 0.05 * s;
        p.handL = V.of(0.60, 1.18 + 0.10 * s, 0.06);
        p.handR = V.of(-0.60, 1.18 - 0.10 * s, 0.00);
        p.headYaw = 0.25;
        return p;
    }

    private static Pose scatter(double t) {
        Pose p = idle(Item.NONE, t);
        double dip = ease(t / 0.22) * (1 - ease((t - 0.34) / 0.16)), out = ease((t - 0.36) / 0.18) * (1 - ease((t - 0.70) / 0.28));
        p.handL = V.of(0.08, 0.92, 0.26);
        p.handR = V.of(-0.24, 0.78, 0.10).lerp(V.of(-0.02, 0.92, 0.27), dip).lerp(V.of(-0.42, 0.98, 0.42), out);
        p.twist = 0.12 * dip - 0.26 * out;
        p.lean = 0.08 + 0.12 * out;
        p.headPitch = 0.16;
        return p;
    }

    private static Pose wave(double t) {
        Pose p = idle(Item.NONE, t);
        p.handR = V.of(-0.30 + 0.12 * Math.sin(2 * Math.PI * t), 1.82, 0.10);
        p.headPitch = -0.10;
        p.pelvis = p.pelvis.add(V.of(0, 0.02 * Math.abs(Math.sin(2 * Math.PI * t)), 0));
        return p;
    }

    /** Where a foot is along the line of march at a point in its cycle. */
    private static double footZ(double t, double stride) {
        double u = t - Math.floor(t);
        if (u < STANCE) {
            return stride * (1 - 2 * u / STANCE);
        }
        double k = (u - STANCE) / (1 - STANCE);
        k = k * k * (3 - 2 * k);
        return -stride + 2 * stride * k;
    }

    /** How high a foot is lifted: only in the swing, highest midway. */
    private static double footLift(double t) {
        double u = t - Math.floor(t);
        if (u < STANCE) {
            return 0;
        }
        return 0.12 * Math.sin(Math.PI * (u - STANCE) / (1 - STANCE));
    }

    /** Share of the cycle each foot spends on the ground. */
    private static final double STANCE = 0.6;

    private static Load loadFor(Item item) {
        switch (item) {
            case AXE:
                return Load.LOG;
            case ROD:
                return Load.BASKET;
            case CROOK:
                return Load.DAIRY;
            case BOW:
            case SPEAR:
            case SWORD:
            case KNIFE:
                // Only hunters carry with these in hand: the load is game.
                return Load.CARCASS;
            default:
                return Load.SACK;
        }
    }

    private static Pose work(Item item, double t) {
        switch (item) {
            case HOE:
                return till(t);
            case AXE:
                return chop(t);
            case ROD:
                return fish(t);
            case BOW:
                return shoot(t);
            case SPEAR:
                // At an animal, not a man: the thrust goes down.
                return thrustDown(t);
            case KNIFE:
                return stab(t);
            case SCYTHE:
                return mow(t);
            case FLAIL:
                return thresh(t);
            case HAMMER:
                return forge(t);
            default:
                return attack(item, t);
        }
    }

    // ------------------------------------------- in and out of work, and round about it

    private static V between(V a, V b, double u) {
        return a == null ? b : b == null ? a : a.lerp(b, u);
    }

    private static V turned(V a, V b, double u) {
        if (a == null || b == null) {
            return a == null ? b : a;
        }
        V m = a.lerp(b, u);
        // Straight through the middle of a half turn there is no direction left.
        return m.len() < 0.05 ? (u < 0.5 ? a : b) : m.norm();
    }

    /** A pose on the way from one to another. */
    private static Pose blend(Pose a, Pose b, double u) {
        Pose p = new Pose();
        p.pelvis = a.pelvis.lerp(b.pelvis, u);
        p.lean = a.lean + (b.lean - a.lean) * u;
        p.twist = a.twist + (b.twist - a.twist) * u;
        p.headPitch = a.headPitch + (b.headPitch - a.headPitch) * u;
        p.footL = a.footL.lerp(b.footL, u);
        p.footR = a.footR.lerp(b.footR, u);
        p.handL = a.handL.lerp(b.handL, u);
        p.handR = a.handR.lerp(b.handR, u);
        p.itemBase = between(a.itemBase, b.itemBase, u);
        p.itemDir = turned(a.itemDir, b.itemDir, u);
        p.itemUp = turned(a.itemUp, b.itemUp, u);
        p.swingle = turned(a.swingle, b.swingle, u);
        p.reeled = u < 0.5 ? a.reeled : b.reeled;
        return p;
    }

    /** Where in the first stroke a man just come to his work joins it. */
    public static final double JOINS = 0.35;

    private static Pose take(Item item, double tick) {
        Pose stand = idle(item, 0);
        return tick < 6 ? blend(stand, work(item, JOINS * (tick + 1) / 7), ease((tick + 1) / 7))
                : blend(work(item, 0), stand, ease((tick - 5) / 5));
    }

    /** What begins and ends as a stroke of the usual kind does, so that the one can follow the other. */
    private static Pose eased(Item item, Pose p, double t, double edge) {
        double in = ease(t / edge) * ease((1 - t) / edge);
        return in >= 1 ? p : blend(work(item, 0), p, in);
    }

    /** The other way of working with a tool. */
    private static Pose workOther(Item item, double t) {
        switch (item) {
            case HOE:
                return eased(item, rake(t), t, 0.16);
            case AXE:
                return eased(item, mirrored(chop(t), true), t, 0.22);
            case FLAIL:
                return eased(item, mirrored(thresh(t), true), t, 0.22);
            case HAMMER:
                return eased(item, tap(t), t, 0.12);
            case KNIFE:
                return eased(item, pluck(t), t, 0.16);
            case ROD:
                return land(t);
            default:
                return work(item, t);
        }
    }

    /** Left for right: struck from the other shoulder, with the grip changed over. */
    private static Pose mirrored(Pose a, boolean lower) {
        Pose p = new Pose();
        p.pelvis = flip(a.pelvis);
        p.lean = a.lean + (lower ? 0.05 : 0);
        p.twist = -a.twist;
        p.headPitch = a.headPitch;
        p.footL = flip(a.footR);
        p.footR = flip(a.footL);
        p.handL = flip(a.handR);
        p.handR = flip(a.handL);
        p.itemBase = flip(a.itemBase);
        p.itemDir = flip(a.itemDir);
        p.itemUp = flip(a.itemUp);
        p.swingle = flip(a.swingle);
        return p;
    }

    private static V flip(V v) {
        return v == null ? null : V.of(-v.x, v.y, v.z);
    }

    /** Weeding: the hoe set down well in front and drawn in, low, without lifting it over the head. */
    private static Pose rake(double t) {
        Pose p = new Pose();
        double[] keys = {0.0, 0.50, 0.62, 1.0};
        V[] butt = {V.of(-0.06, 0.98, 0.10), V.of(-0.06, 1.08, 0.34), V.of(-0.06, 1.00, 0.34), V.of(-0.06, 0.98, 0.10)};
        V[] blade = {V.of(0.02, 0.05, 0.78), V.of(0.02, 0.22, 1.18), V.of(0.02, 0.03, 1.14), V.of(0.02, 0.05, 0.78)};
        int k = segment(keys, t);
        double u = ease((t - keys[k]) / (keys[k + 1] - keys[k]));
        V b = butt[k].lerp(butt[k + 1], u), d = blade[k].lerp(blade[k + 1], u).sub(b).norm();
        double out = (b.z - 0.10) / 0.24;
        p.itemBase = b;
        p.itemDir = d;
        p.itemUp = d.cross(V.of(1, 0, 0)).norm();
        p.handR = b.add(d, 0.08);
        p.handL = b.add(d, 0.46);
        p.lean = 0.24 + 0.16 * out;
        p.twist = -0.10 + 0.12 * out;
        p.pelvis = V.of(0, 0.85 - 0.02 * out, 0.05 * out);
        p.footL = V.of(0.12, 0.06, 0.20);
        p.footR = V.of(-0.13, 0.06, -0.16);
        return p;
    }

    /** Light quick blows, half the height, while the iron is turned over in the tongs. */
    private static Pose tap(double t) {
        double u = t < 0.62 ? t / 0.62 : (t - 0.62) / 0.38;
        Pose low = forge(0.62), p = blend(low, forge(0.44), 0.50 * Math.sin(Math.PI * u));
        p.handL = V.of(0.20, 0.70 + 0.05 * Math.sin(t * 2 * Math.PI), 0.24);
        p.headPitch = 0.06;
        return p;
    }

    /** Both hands down among the stalks, then across to what is gathered at his side. */
    private static Pose pluck(double t) {
        Pose p = stab(0.55);
        double over = ease((t - 0.45) / 0.22) * ease((1 - t) / 0.22), tug = Math.sin(Math.min(1, t / 0.45) * Math.PI);
        p.handL = V.of(0.10, 0.34 + 0.10 * tug, 0.56).lerp(V.of(0.34, 0.34, 0.24), over);
        p.handR = V.of(-0.08, 0.30 + 0.06 * tug, 0.56).lerp(V.of(-0.10, 0.44, 0.42), over);
        p.itemBase = p.handR;
        p.itemDir = V.of(0.10, -0.45, 1).norm();
        p.itemUp = V.of(1, 0, 0);
        p.lean = 0.50 - 0.14 * over;
        p.twist = 0.30 * over;
        return p;
    }

    /** Three strokes' worth of something else. */
    private static Pose pause(Item item, double t) {
        Pose p = idle(Item.NONE, t);
        double go = ease((t - 0.18) / 0.12) * ease((0.82 - t) / 0.12), beat = Math.sin(t * Math.PI * 14);
        switch (item) {
            case HOE:
            case FLAIL: {
                // The staff stood on the ground, a hand on top of it, the other sleeve across the brow.
                double tall = item == Item.HOE ? 1.15 : 0.98;
                V d = V.of(-0.06, 1, 0.02).norm(), foot = V.of(0.26, 0.04, 0.30);
                p.itemBase = item == Item.HOE ? foot.add(d, tall) : foot;
                p.itemDir = item == Item.HOE ? d.mul(-1) : d;
                p.itemUp = V.of(0, 0, 1);
                p.swingle = V.of(0.15, -1, 0.12).norm();
                p.handL = foot.add(d, tall - 0.04);
                p.handR = V.of(-0.22, 0.80, 0.10).lerp(V.of(-0.06 + 0.07 * beat, 1.60, 0.17), go);
                p.lean = 0.05;
                p.headPitch = 0.14 * go;
                p.pelvis = V.of(0.03, 0.89, 0);
                break;
            }
            case AXE: {
                // Its head on the ground, the haft against his leg; he spits in his hands and rubs them.
                p.itemBase = V.of(-0.20, 0.82, 0.18);
                p.itemDir = V.of(0.06, -1, 0.14).norm();
                p.itemUp = V.of(0, 0.14, 1).norm();
                V palms = V.of(0, 1.06, 0.30);
                p.handL = V.of(0.22, 0.78, 0.10).lerp(palms.add(V.of(0.045, 0.02 * beat, 0.03 * beat)), go);
                p.handR = V.of(-0.20, 0.84, 0.18).lerp(palms.add(V.of(-0.045, -0.02 * beat, -0.03 * beat)), go);
                p.lean = 0.10 + 0.04 * go;
                p.headPitch = 0.22 * go;
                break;
            }
            case ROD: {
                // The rod stood on its butt, and a hand over his eyes: along the water, one way and the other.
                V foot = V.of(0.27, 0.04, 0.24), d = V.of(-0.03, 1, 0.03).norm();
                p.itemBase = foot;
                p.itemDir = d;
                p.itemUp = V.of(0, 0, 1);
                p.reeled = true;
                p.handL = foot.add(d, 1.12);
                p.handR = V.of(-0.24, 0.78, 0.08).lerp(V.of(-0.08, 1.63, 0.21), go);
                p.twist = 0.30 * go * Math.sin((t - 0.18) / 0.64 * 2 * Math.PI);
                p.headPitch = -0.04 * go;
                break;
            }
            case SCYTHE: {
                // Stood on its end, and the stone passed along the blade, one side and the other.
                V foot = V.of(0.16, 0.05, 0.34), d = V.of(0, 1, 0.02).norm();
                p.itemBase = foot;
                p.itemDir = d;
                p.itemUp = V.of(-1, -0.10, 0.10).norm();
                p.handL = foot.add(d, 1.16);
                double along = 0.5 - 0.5 * Math.cos(t * Math.PI * 14);
                p.handR = V.of(-0.22, 0.86, 0.16).lerp(foot.add(d, 1.30).add(V.of(-0.14 - 0.34 * along, -0.02, 0.05 * (beat > 0 ? 1 : -1))), go);
                p.lean = 0.08;
                p.headPitch = 0.08 * go;
                break;
            }
            case HAMMER: {
                // The hammer let down, the arm across his brow; the iron stays where it is.
                Pose at = forge(0);
                p.itemDir = V.of(0.05, -0.75, 0.66).norm();
                p.itemUp = V.of(0, 0.66, 0.75).norm();
                p.handR = V.of(-0.26, 0.76, 0.14).lerp(V.of(-0.05 + 0.06 * beat, 1.60, 0.17), go);
                p.itemBase = p.handR;
                p.handL = at.handL;
                p.lean = 0.16;
                p.headPitch = 0.10 * go;
                p.pelvis = V.of(0, 0.87, -0.03);
                break;
            }
            case KNIFE:
            default: {
                // Up off his hams, a hand to the small of his back.
                p.handL = V.of(0.22, 0.80, 0.08).lerp(V.of(0.17, 1.00, -0.15), go);
                p.handR = V.of(-0.24, 0.80, 0.12);
                p.itemBase = p.handR;
                p.itemDir = V.of(0, -0.8, 0.6).norm();
                p.itemUp = V.of(1, 0, 0);
                p.lean = 0.04 - 0.16 * go;
                p.headPitch = -0.10 * go;
                break;
            }
        }
        return eased(item, p, t, 0.14);
    }

    /** Down on bent knees to what lies before him, a hold on it, and up. */
    private static Pose lift(Item item, double t) {
        Pose from = idle(Item.NONE, 0), to = walk(item, 0.30, true), p = new Pose();
        // The feet are put together for it, not in mid stride.
        to.footL = V.of(0.12, 0.06, 0.05);
        to.footR = V.of(-0.12, 0.06, -0.05);
        double down = ease(t / 0.34) * (1 - ease((t - 0.46) / 0.44)), up = ease((t - 0.46) / 0.54);
        // Off the ground, up along his front, and over onto the shoulder.
        boolean high = to.load != Load.BASKET && to.load != Load.DAIRY;
        V ground = high ? V.of(0.06, -1.40, 0.46) : V.of(0, -0.76, 0.14), chest = high ? V.of(0.06, -0.52, 0.44) : V.of(0, -0.30, 0.10);
        p.load = to.load;
        p.loadOff = up < 0.5 ? ground.lerp(chest, up * 2) : chest.lerp(V.ZERO, up * 2 - 1);
        p.pelvis = from.pelvis.lerp(to.pelvis, up).add(V.of(0, -0.36 * down, -0.12 * down));
        p.lean = from.lean + (to.lean - from.lean) * up + 0.62 * down;
        p.headPitch = 0.10 * down;
        p.footL = from.footL.lerp(to.footL, up);
        p.footR = from.footR.lerp(to.footR, up);
        double hold = ease(t / 0.36);
        V gl = high ? V.of(0.14, 1.46, 0.02) : to.handL, gr = high ? V.of(-0.18, 1.46, 0.02) : to.handR;
        V l = gl.add(p.loadOff).lerp(to.handL, ease((up - 0.6) / 0.4)), rr = gr.add(p.loadOff).lerp(to.handR, ease((up - 0.6) / 0.4));
        p.handL = from.handL.lerp(l, hold);
        p.handR = from.handR.lerp(rr, hold);
        return p;
    }

    /** A spear driven down at something on the ground in front. */
    private static Pose thrustDown(double t) {
        Pose p = new Pose();
        double pull;
        if (t < 0.40) {
            pull = ease(t / 0.40);
        } else if (t < 0.55) {
            pull = 1 - 1.8 * ease((t - 0.40) / 0.15);
        } else {
            pull = -0.8 + 0.8 * ease((t - 0.55) / 0.45);
        }
        double lunge = Math.max(0, -pull);
        V d = V.of(0.02, -0.42 - 0.10 * lunge, 1).norm();
        p.handR = V.of(-0.14, 1.10 + 0.08 * pull, -0.06 - 0.14 * pull);
        p.handL = p.handR.add(d, 0.36);
        p.itemBase = p.handR.add(d, -0.45);
        p.itemDir = d;
        p.itemUp = V.of(0, 1, 0);
        p.twist = -0.20 - 0.10 * pull;
        p.lean = 0.16 + 0.18 * lunge;
        p.pelvis = V.of(0, 0.86 - 0.06 * lunge, 0.05 * lunge);
        p.footL = V.of(0.11, 0.06, 0.22 + 0.08 * lunge);
        p.footR = V.of(-0.12, 0.06, -0.16);
        return p;
    }

    /**
     * Crouched over the animal, one hand holding it, the knife coming
     * down: how a hunter with nothing better finishes his kill.
     */
    private static Pose stab(double t) {
        Pose p = new Pose();
        double[] keys = {0.0, 0.40, 0.55, 0.75, 1.0};
        V[] hand = {V.of(-0.16, 0.80, 0.30), V.of(-0.18, 1.12, 0.18), V.of(-0.08, 0.38, 0.55),
            V.of(-0.08, 0.40, 0.52), V.of(-0.16, 0.80, 0.30)};
        V[] dir = {V.of(0, -0.4, 1), V.of(0, 0.2, 1), V.of(0, -1, 0.35), V.of(0, -1, 0.3), V.of(0, -0.4, 1)};
        int k = segment(keys, t);
        double u = ease((t - keys[k]) / (keys[k + 1] - keys[k]));
        p.handR = hand[k].lerp(hand[k + 1], u);
        V d = dir[k].norm().lerp(dir[k + 1].norm(), u).norm();
        p.itemBase = p.handR;
        p.itemDir = d;
        p.itemUp = V.of(1, 0, 0);
        p.handL = V.of(0.14, 0.42, 0.52);
        double strike = Math.max(0, 1 - Math.abs(t - 0.55) / 0.2);
        p.pelvis = V.of(0, 0.60, -0.05);
        p.lean = 0.42 + 0.10 * strike;
        p.footL = V.of(0.15, 0.06, 0.28);
        p.footR = V.of(-0.14, 0.06, -0.10);
        return p;
    }

    /**
     * Mowing: the blade drawn back low to the right, then swept round to the
     * left through the standing corn, the whole body turning with it.
     */
    private static Pose mow(double t) {
        Pose p = new Pose();
        double[] keys = {0.0, 0.34, 0.62, 1.0};
        double[] sweep = {0.10, -1.15, 0.85, 0.10};
        // It rides a hand's breadth higher on the way back than in the cut.
        double[] height = {0.13, 0.10, 0.05, 0.13};
        int k = segment(keys, t);
        double u = ease((t - keys[k]) / (keys[k + 1] - keys[k]));
        double a = sweep[k] + (sweep[k + 1] - sweep[k]) * u;
        double y = height[k] + (height[k + 1] - height[k]) * u;
        V top = V.of(0.15 + 0.12 * Math.sin(a), 1.12, 0.06 + 0.06 * Math.cos(a));
        V heel = V.of(0.80 * Math.sin(a), y, 0.78 * Math.cos(a));
        V d = heel.sub(top).norm();
        p.itemBase = top;
        p.itemDir = d;
        // The blade, square to the shaft and hooked a little back to him.
        p.itemUp = V.of(Math.cos(a) - 0.30 * Math.sin(a), 0, -Math.sin(a) - 0.30 * Math.cos(a)).norm();
        p.handL = top.add(d, 0.16);
        p.handR = top.add(d, 0.58);
        p.twist = a * 0.55;
        p.lean = 0.26;
        p.pelvis = V.of(0.05 * Math.sin(a), 0.84, 0);
        p.footL = V.of(0.18, 0.06, 0.12);
        p.footR = V.of(-0.18, 0.06, -0.08);
        return p;
    }

    /** Threshing: the staff goes up over the shoulder, and the swingle comes down flat on the straw. */
    private static Pose thresh(double t) {
        Pose p = new Pose();
        double[] keys = {0.0, 0.42, 0.62, 1.0};
        V[] hand = {V.of(-0.12, 1.05, 0.28), V.of(-0.17, 1.44, 0.00), V.of(-0.08, 0.84, 0.36), V.of(-0.12, 1.05, 0.28)};
        V[] tip = {V.of(-0.03, 1.10, 1.08), V.of(-0.26, 2.12, -0.32), V.of(0.0, 0.16, 0.80), V.of(-0.03, 1.10, 1.08)};
        // On its thong the swingle hangs, trails behind, then slaps down level.
        V[] loose = {V.of(0, -1, 0.10), V.of(0.05, -0.55, -0.85), V.of(0.02, -0.10, 1), V.of(0, -1, 0.10)};
        int k = segment(keys, t);
        double u = ease((t - keys[k]) / (keys[k + 1] - keys[k]));
        p.handR = hand[k].lerp(hand[k + 1], u);
        V d = tip[k].lerp(tip[k + 1], u).sub(p.handR).norm();
        p.itemBase = p.handR.add(d, -0.08);
        p.itemDir = d;
        // It lags the staff going down, and only straightens at the floor.
        double lag = k == 1 ? u * u : u;
        p.swingle = loose[k].norm().lerp(loose[k + 1].norm(), lag).norm();
        p.itemUp = d.cross(V.of(1, 0, 0)).norm();
        p.handL = p.handR.add(d, 0.34);
        double strike = Math.max(0, 1 - Math.abs(t - 0.62) / 0.2);
        p.twist = -0.18 + 0.20 * strike;
        p.lean = 0.10 + 0.30 * strike;
        p.pelvis = V.of(0, 0.87 - 0.05 * strike, 0);
        p.footL = V.of(0.13, 0.06, 0.18);
        p.footR = V.of(-0.14, 0.06, -0.14);
        return p;
    }

    /** At the anvil: the left hand holds the iron in tongs, the right brings the hammer down on it. */
    private static Pose forge(double t) {
        Pose p = new Pose();
        double[] keys = {0.0, 0.44, 0.62, 0.72, 1.0};
        V[] hand = {V.of(-0.24, 0.98, 0.24), V.of(-0.30, 1.42, 0.02), V.of(-0.12, 0.70, 0.20),
            V.of(-0.15, 0.82, 0.22), V.of(-0.24, 0.98, 0.24)};
        V[] dir = {V.of(0.15, 0.55, 0.80), V.of(-0.05, 0.85, -0.50), V.of(0.22, -0.32, 0.92),
            V.of(0.18, 0.10, 0.98), V.of(0.15, 0.55, 0.80)};
        int k = segment(keys, t);
        double u = ease((t - keys[k]) / (keys[k + 1] - keys[k]));
        p.handR = hand[k].lerp(hand[k + 1], u);
        V d = dir[k].norm().lerp(dir[k + 1].norm(), u).norm();
        p.itemBase = p.handR;
        p.itemDir = d;
        p.itemUp = d.cross(V.of(1, 0, 0)).norm();
        p.handL = V.of(0.20, 0.70, 0.24);
        double strike = Math.max(0, 1 - Math.abs(t - 0.62) / 0.18);
        double raise = Math.max(0, 1 - Math.abs(t - 0.44) / 0.25);
        p.twist = -0.25 * raise + 0.15 * strike;
        p.lean = 0.36 - 0.14 * raise + 0.08 * strike;
        p.pelvis = V.of(0, 0.82, -0.03);
        p.footL = V.of(0.14, 0.06, 0.16);
        p.footR = V.of(-0.15, 0.06, -0.14);
        return p;
    }

    private static Pose till(double t) {
        Pose p = new Pose();
        // Keyframes: butt end and blade, in the body's own frame.
        double[] keys = {0.0, 0.45, 0.62, 1.0};
        V[] butt = {V.of(-0.05, 0.92, 0.36), V.of(-0.06, 1.30, 0.18), V.of(-0.05, 0.90, 0.40),
            V.of(-0.05, 0.92, 0.36)};
        V[] blade = {V.of(-0.03, 0.03, 1.10), V.of(-0.06, 2.20, -0.25), V.of(-0.03, 0.03, 1.12),
            V.of(-0.03, 0.03, 1.10)};
        int k = segment(keys, t);
        double u = ease((t - keys[k]) / (keys[k + 1] - keys[k]));
        V b = butt[k].lerp(butt[k + 1], u);
        V tip = blade[k].lerp(blade[k + 1], u);
        // Pull the blade back toward the body in the rest phase: a hoe drags.
        if (t > 0.62) {
            double drag = Math.sin((t - 0.62) / 0.38 * Math.PI) * 0.18;
            tip = tip.add(V.of(0, 0, -drag));
        }
        V d = tip.sub(b).norm();
        p.itemBase = b;
        p.itemDir = d;
        p.itemUp = d.cross(V.of(1, 0, 0)).norm();
        p.handR = b.add(d, 0.10);
        p.handL = b.add(d, 0.42);
        double raise = Math.max(0, 1 - Math.abs(t - 0.45) / 0.25);
        p.lean = 0.30 - 0.22 * raise;
        p.pelvis = V.of(0, 0.84 + 0.03 * raise, 0);
        p.footL = V.of(0.13, 0.06, 0.16);
        p.footR = V.of(-0.13, 0.06, -0.14);
        return p;
    }

    private static Pose chop(double t) {
        Pose p = new Pose();
        double[] keys = {0.0, 0.48, 0.62, 1.0};
        V[] hands = {V.of(-0.20, 1.40, 0.02), V.of(-0.22, 1.52, -0.06), V.of(0.02, 1.02, 0.36),
            V.of(-0.20, 1.40, 0.02)};
        V[] heads = {V.of(-0.42, 1.95, -0.40), V.of(-0.45, 2.05, -0.48), V.of(0.10, 0.98, 0.98),
            V.of(-0.42, 1.95, -0.40)};
        int k = segment(keys, t);
        double u = ease((t - keys[k]) / (keys[k + 1] - keys[k]));
        V hand = hands[k].lerp(hands[k + 1], u);
        V head = heads[k].lerp(heads[k + 1], u);
        V d = head.sub(hand).norm();
        p.itemBase = hand.add(d, -0.06);
        p.itemDir = d;
        p.itemUp = d.cross(V.of(0, 1, 0)).cross(d).norm();
        p.handR = hand;
        p.handL = hand.add(d, 0.14);
        double strike = Math.max(0, 1 - Math.abs(t - 0.62) / 0.2);
        p.twist = k == 0 ? -0.35 : (k == 1 ? -0.35 + 0.75 * u : 0.40 - 0.75 * u);
        p.lean = 0.10 + 0.22 * strike;
        p.pelvis = V.of(0, 0.86, 0);
        p.footL = V.of(0.15, 0.06, 0.12);
        p.footR = V.of(-0.14, 0.06, -0.12);
        return p;
    }

    private static Pose fish(double t) {
        Pose p = new Pose();
        double bob = Math.sin(t * Math.PI * 2);
        double jerk = t > 0.75 ? Math.sin((t - 0.75) / 0.25 * Math.PI) : 0;
        p.pelvis = V.of(0, 0.89, 0);
        p.lean = 0.06;
        p.footL = V.of(0.12, 0.06, 0.06);
        p.footR = V.of(-0.12, 0.06, -0.06);
        V butt = V.of(-0.10, 0.86, 0.12);
        V d = V.of(0.02, 0.55 + 0.05 * bob + 0.25 * jerk, 1).norm();
        p.itemBase = butt;
        p.itemDir = d;
        p.itemUp = V.of(0, 1, 0);
        p.handR = butt.add(d, 0.08);
        p.handL = butt.add(d, 0.34);
        return p;
    }

    private static Pose shoot(double t) {
        Pose p = new Pose();
        p.pelvis = V.of(0, 0.89, 0);
        // Side on, the bow shoulder toward the mark.
        p.twist = -0.70;
        p.lean = 0.02;
        p.footL = V.of(0.10, 0.06, 0.18);
        p.footR = V.of(-0.12, 0.06, -0.14);
        V bowHand = V.of(0.06, 1.36, 0.56);
        p.handL = bowHand;
        p.itemBase = bowHand;
        p.itemDir = V.of(0, 0, 1);
        p.itemUp = V.of(0, 1, 0.06).norm();
        V nock = V.of(0.02, 1.37, 0.44);
        V cheek = V.of(-0.06, 1.50, 0.02);
        V after = V.of(-0.20, 1.45, -0.12);
        if (t < 0.15) {
            p.handR = nock;
            p.arrow = true;
            p.drawn = true;
        } else if (t < 0.55) {
            double u = ease((t - 0.15) / 0.40);
            p.handR = nock.lerp(cheek, u);
            p.arrow = true;
            p.drawn = true;
        } else if (t < 0.70) {
            p.handR = cheek;
            p.arrow = true;
            p.drawn = true;
        } else if (t < 0.80) {
            p.handR = cheek.lerp(after, (t - 0.70) / 0.10);
        } else {
            p.handR = after.lerp(nock, ease((t - 0.80) / 0.20));
        }
        return p;
    }

    private static Pose attack(Item item, double t) {
        switch (item) {
            case SWORD:
            case AXE:
            case HOE:
                return slash(item, t);
            case SPEAR:
            case ROD:
                return thrust(t);
            case BOW:
                return shoot(t);
            case NONE:
            default:
                return punch(t);
        }
    }

    private static Pose slash(Item item, double t) {
        Pose p = new Pose();
        double[] keys = {0.0, 0.38, 0.55, 0.70, 1.0};
        V[] hand = {V.of(-0.24, 0.92, 0.22), V.of(-0.30, 1.62, -0.06), V.of(-0.02, 1.08, 0.50),
            V.of(0.12, 0.84, 0.36), V.of(-0.24, 0.92, 0.22)};
        V[] dir = {V.of(-0.05, 0.75, 0.66), V.of(-0.25, 0.45, -0.86), V.of(0.30, -0.10, 0.95),
            V.of(0.60, -0.62, 0.48), V.of(-0.05, 0.75, 0.66)};
        int k = segment(keys, t);
        double u = ease((t - keys[k]) / (keys[k + 1] - keys[k]));
        p.handR = hand[k].lerp(hand[k + 1], u);
        V d = dir[k].norm().lerp(dir[k + 1].norm(), u).norm();
        p.itemBase = item == Item.SWORD ? p.handR : p.handR.add(d, -0.1);
        p.itemDir = d;
        p.itemUp = d.cross(V.of(0, 1, 0)).norm();
        if (p.itemUp.len() < 0.5) {
            p.itemUp = V.of(1, 0, 0);
        }
        // The sword shoulder goes back with the arm and comes through with it.
        double[] tw = {-0.10, -0.48, 0.20, 0.42, -0.10};
        p.twist = tw[k] + (tw[k + 1] - tw[k]) * u;
        double lunge = Math.max(0, 1 - Math.abs(t - 0.6) / 0.25);
        p.lean = 0.06 + 0.16 * lunge;
        p.pelvis = V.of(0, 0.88 - 0.04 * lunge, 0.04 * lunge);
        p.footL = V.of(0.12, 0.06, 0.18);
        p.footR = V.of(-0.12, 0.06, -0.14);
        p.handL = V.of(0.22, 1.00, 0.26);
        return p;
    }

    private static Pose thrust(double t) {
        Pose p = new Pose();
        double pull;
        if (t < 0.40) {
            pull = ease(t / 0.40);
        } else if (t < 0.55) {
            pull = 1 - 1.8 * ease((t - 0.40) / 0.15);
        } else {
            pull = -0.8 + 0.8 * ease((t - 0.55) / 0.45);
        }
        double off = -0.16 * pull;
        V d = V.of(0.02, 0.10 - 0.04 * pull, 1).norm();
        p.handR = V.of(-0.14, 1.02, -0.04 + off);
        p.handL = p.handR.add(d, 0.36);
        p.itemBase = p.handR.add(d, -0.45);
        p.itemDir = d;
        p.itemUp = V.of(0, 1, 0);
        p.twist = -0.22 - 0.20 * pull;
        double lunge = Math.max(0, -pull);
        p.lean = 0.08 + 0.12 * lunge;
        p.pelvis = V.of(0, 0.88 - 0.05 * lunge, 0.05 * lunge);
        p.footL = V.of(0.11, 0.06, 0.20 + 0.08 * lunge);
        p.footR = V.of(-0.12, 0.06, -0.16);
        return p;
    }

    /** A straight right, from a guard with both fists up. */
    private static Pose punch(double t) {
        return jab(t, true);
    }

    private static Pose jab(double t, boolean right) {
        Pose p = new Pose();
        double cock = t < 0.40 ? ease(t / 0.40) : t < 0.55 ? 1 - ease((t - 0.40) / 0.15) : 0;
        double out = t < 0.40 ? 0 : t < 0.55 ? ease((t - 0.40) / 0.15) : 1 - ease((t - 0.55) / 0.40);
        V fist = V.of(0.12 - 0.09 * out, 1.30 + 0.08 * out - 0.05 * cock, 0.21 + 0.38 * out - 0.14 * cock);
        V guard = V.of(0.12, 1.32 + 0.04 * out, 0.22 - 0.03 * out);
        p.handR = right ? V.of(-fist.x, fist.y, fist.z) : V.of(-guard.x, guard.y, guard.z);
        p.handL = right ? guard : fist;
        p.twist = (0.38 * out - 0.24 * cock) * (right ? 1 : -1);
        p.lean = 0.10 + 0.10 * out;
        p.pelvis = V.of(0, 0.86 - 0.02 * out, 0.05 * out);
        p.footL = V.of(0.12, 0.06, 0.14);
        p.footR = V.of(-0.12, 0.06, -0.12);
        return p;
    }

    private static Pose attack2(Item item, double t) {
        switch (item) {
            case SWORD:
            case AXE:
            case HOE:
                return backhand(item, t);
            case SPEAR:
            case ROD:
                return overhand(t);
            case NONE:
                return jab(t, false);
            default:
                return attack(item, t);
        }
    }

    /** Wound up across the body, then a rising cut out to the right. */
    private static Pose backhand(Item item, double t) {
        Pose p = new Pose();
        double[] keys = {0.0, 0.36, 0.55, 0.72, 1.0};
        V[] hand = {V.of(-0.24, 0.92, 0.22), V.of(0.17, 1.06, 0.20), V.of(-0.06, 1.16, 0.50),
            V.of(-0.40, 1.40, 0.20), V.of(-0.24, 0.92, 0.22)};
        V[] dir = {V.of(-0.05, 0.75, 0.66), V.of(0.80, -0.10, -0.50), V.of(0.25, 0.12, 1.0),
            V.of(-0.85, 0.55, 0.10), V.of(-0.05, 0.75, 0.66)};
        int k = segment(keys, t);
        double u = ease((t - keys[k]) / (keys[k + 1] - keys[k]));
        p.handR = hand[k].lerp(hand[k + 1], u);
        V d = dir[k].norm().lerp(dir[k + 1].norm(), u).norm();
        p.itemBase = item == Item.SWORD ? p.handR : p.handR.add(d, -0.1);
        p.itemDir = d;
        p.itemUp = d.cross(V.of(0, 0, 1)).norm();
        if (p.itemUp.len() < 0.5) {
            p.itemUp = V.of(0, 1, 0);
        }
        double[] tw = {-0.10, 0.42, 0.05, -0.45, -0.10};
        p.twist = tw[k] + (tw[k + 1] - tw[k]) * u;
        double lunge = Math.max(0, 1 - Math.abs(t - 0.58) / 0.25);
        p.lean = 0.06 + 0.10 * lunge;
        p.pelvis = V.of(0, 0.88 - 0.03 * lunge, 0.05 * lunge);
        p.footL = V.of(0.12, 0.06, 0.18);
        p.footR = V.of(-0.12, 0.06, -0.14 + 0.06 * lunge);
        // The off arm opens as the blade goes the other way.
        p.handL = V.of(0.22 + 0.08 * lunge, 1.00, 0.26 - 0.08 * lunge);
        return p;
    }

    /** The spear shifted up over the shoulder and driven down over a guard. */
    private static Pose overhand(double t) {
        Pose from = thrust(0);
        double raise = t < 0.36 ? ease(t / 0.36) : t < 0.66 ? 1 : 1 - ease((t - 0.66) / 0.34);
        double out = t < 0.40 ? 0 : t < 0.55 ? ease((t - 0.40) / 0.15) : t < 0.62 ? 1 : 1 - ease((t - 0.62) / 0.30);
        V high = V.of(-0.21, 1.60, -0.12).lerp(V.of(-0.13, 1.40, 0.38), out);
        V d = from.itemDir.lerp(V.of(0.02, -0.06 - 0.26 * out, 1).norm(), raise).norm();
        Pose p = new Pose();
        p.handR = from.handR.lerp(high, raise);
        p.itemBase = p.handR.add(d, -0.45 - 0.35 * raise);
        p.itemDir = d;
        p.itemUp = V.of(0, 1, 0);
        p.handL = p.handR.add(d, 0.36).lerp(V.of(0.20, 1.12, 0.34), Math.min(1, raise * 1.6));
        p.twist = -0.22 - 0.22 * raise * (1 - out) + 0.40 * out;
        p.lean = 0.08 - 0.08 * raise * (1 - out) + 0.18 * out;
        p.pelvis = V.of(0, 0.88 - 0.05 * out, 0.06 * out);
        p.footL = V.of(0.11, 0.06, 0.20 + 0.06 * out);
        p.footR = V.of(-0.12, 0.06, -0.16);
        return p;
    }

    /** On guard, as every blow begins: where a stagger and a parry start from and return to. */
    private static Pose guard(Item item) {
        return item == Item.BOW ? idle(item, 0) : attack(item, 0);
    }

    /** Struck: the head snaps back, a knee gives, the arms fly out - then he finds his feet. */
    private static Pose hit(Item item, double t) {
        Pose p = guard(item);
        double k = t < 0.2 ? ease((t + 0.08) / 0.28) : 1 - ease((t - 0.2) / 0.8);
        p.pelvis = p.pelvis.add(V.of(0.02 * k, -0.07 * k, -0.08 * k));
        p.lean -= 0.36 * k;
        p.twist -= 0.34 * k;
        p.headPitch -= 0.30 * k;
        V arm = V.of(-0.07 * k, 0.03 * k, -0.15 * k), off = V.of(0.12 * k, 0.14 * k, -0.12 * k);
        p.handR = p.handR.add(arm);
        boolean both = item == Item.SPEAR || item == Item.ROD;
        p.handL = p.handL.add(both ? arm : off);
        if (p.itemBase != null) {
            p.itemBase = p.itemBase.add(item == Item.BOW ? off : arm);
            p.itemDir = p.itemDir.lerp(V.of(-0.25, 0.8, 0.35).norm(), item == Item.BOW ? 0 : 0.45 * k).norm();
        }
        if (both) {
            p.handL = p.handR.add(p.itemDir, 0.36);
            p.itemBase = p.handR.add(p.itemDir, -0.45);
        }
        p.footR = p.footR.add(V.of(-0.02 * k, 0, -0.10 * k));
        return p;
    }

    /** Turns a blow aside with what he has: shield, blade, shaft, or his forearms. */
    private static Pose parry(Body body, Item item, double t) {
        Pose p = guard(item);
        double k = t < 0.25 ? ease((t + 0.08) / 0.33) : t < 0.55 ? 1 : 1 - ease((t - 0.55) / 0.45);
        // The jar of it, in the middle.
        double jar = Math.max(0, 1 - Math.abs(t - 0.35) / 0.15) * 0.03;
        boolean shield = item == Item.SWORD && body.plain() != Body.MAN && body.plain() != Body.WOMAN;
        p.pelvis = p.pelvis.add(V.of(0, -0.06 * k, -0.05 * k - jar));
        p.lean -= 0.08 * k;
        if (shield) {
            p.handL = p.handL.lerp(V.of(0.02, 1.36, 0.38 - jar * 2), k);
            p.handR = p.handR.lerp(V.of(-0.32, 1.04, 0.0), k);
            p.itemBase = p.handR;
            p.itemDir = p.itemDir.lerp(V.of(-0.25, 0.92, 0.2).norm(), k).norm();
            p.twist -= 0.40 * k;
        } else if (item == Item.SWORD) {
            p.handR = p.handR.lerp(V.of(-0.24, 1.30, 0.40 - jar * 2), k);
            p.itemBase = p.handR;
            p.itemDir = p.itemDir.lerp(V.of(0.92, 0.36, 0.05).norm(), k).norm();
            p.itemUp = V.of(0, 0, 1);
            p.twist += 0.20 * k;
        } else if (item == Item.SPEAR || item == Item.ROD) {
            V d = p.itemDir.lerp(V.of(0.62, 0.74, 0.18).norm(), k).norm();
            p.handR = p.handR.lerp(V.of(-0.17, 1.06, 0.34 - jar * 2), k);
            p.handL = p.handR.add(d, 0.36 + 0.10 * k);
            p.itemBase = p.handR.add(d, -0.45 - 0.35 * k);
            p.itemDir = d;
        } else {
            p.handR = p.handR.lerp(V.of(-0.07, 1.50, 0.30 - jar * 2), k);
            p.handL = p.handL.lerp(V.of(0.09, 1.44, 0.34 - jar * 2), k);
            p.headPitch += 0.15 * k;
        }
        p.footL = p.footL.add(V.of(0, 0, 0.03 * k));
        p.footR = p.footR.add(V.of(0, 0, -0.06 * k));
        return p;
    }

    /** Struck off his feet from in front: knees go, arms fly up, he lands on his back. */
    private static Pose deathBack(Item item, double t) {
        Pose p = new Pose();
        double buckle = ease(Math.min(1, t * 4));
        double fall = ease(Math.max(0, Math.min(1, (t - 0.06) * 1.7)));
        // One small bounce of the shoulders as he hits the ground.
        double bounce = Math.max(0, 1 - Math.abs(t - 0.74) / 0.08) * 0.05;
        p.back = true;
        p.fall = (fall - bounce) * Math.toRadians(87);
        p.pelvis = V.of(0, 0.88 - 0.10 * buckle + 0.04 * fall, -0.02);
        p.lean = 0.02 - 0.30 * buckle + 0.26 * fall;
        p.headPitch = -0.35 * buckle * (1 - fall) - 0.05;
        p.twist = -0.25 * buckle + 0.10 * fall;
        // One knee stays drawn up.
        p.footL = V.of(0.13, 0.06 + 0.02 * fall, 0.10 * buckle);
        p.footR = V.of(-0.14, 0.06 + 0.20 * fall, 0.02 + 0.04 * fall);
        double up = Math.sin(Math.PI * Math.min(1, t * 1.6));
        p.handL = V.of(0.32 + 0.20 * fall, 0.92 + 0.36 * fall + 0.30 * up, 0.20 * (1 - fall) + 0.04);
        p.handR = V.of(-0.34 - 0.12 * fall, 0.90 + 0.62 * fall + 0.24 * up, 0.18 * (1 - fall) + 0.04);
        p.pool = Math.max(0, (t - 0.66) / 0.34);
        if (item == Item.BOW) {
            p.itemBase = p.handL;
            p.itemDir = V.of(0, 0, 1);
            p.itemUp = V.of(0, 1, 0);
        } else if (item != Item.NONE) {
            // It flies from the open hand and lies beside him.
            p.itemBase = p.handR.lerp(V.of(-0.58, 0.55, -0.10), fall);
            p.itemDir = V.of(-0.05, 0.75, 0.66).norm().lerp(V.of(-0.30, 0.95, 0).norm(), fall).norm();
            p.itemUp = V.of(0, 0, 1);
        }
        return p;
    }

    /** Cut down where he stands: to his knees first, and from there on his face. */
    private static Pose death(Item item, double t) {
        Pose p = new Pose();
        double kneel = ease(t / 0.30) * (1 - ease((t - 0.38) / 0.34)), fall = ease((t - 0.26) / 0.46);
        p.fall = fall * Math.toRadians(86);
        p.pelvis = V.of(0, 0.88 - 0.10 * fall - 0.36 * kneel, 0.04 * kneel);
        p.lean = 0.10 - 0.25 * fall + 0.22 * kneel;
        p.footL = V.of(0.14, 0.06, 0.12 * fall - 0.34 * kneel);
        p.footR = V.of(-0.10, 0.06 + 0.1 * fall, 0.18 * fall - 0.40 * kneel);
        // A hand to the wound, then both out before him, too late.
        p.handL = V.of(0.30 + 0.2 * fall, 0.90 + 0.45 * fall, 0.10).lerp(V.of(0.02, 0.82, 0.24), kneel);
        p.handR = V.of(-0.30 - 0.2 * fall, 0.85 + 0.40 * fall, 0.05).lerp(V.of(-0.30, 0.48, 0.16), kneel);
        p.headPitch = -0.4 * fall + 0.40 * kneel;
        p.pool = Math.max(0, (t - 0.66) / 0.34);
        if (item != Item.NONE && item != Item.BOW) {
            // The weapon falls away rather than staying welded to the hand.
            // Up along the body here is out along the ground once he is down.
            p.itemBase = V.of(-0.45, 0.65 - 0.35 * fall - 0.25 * kneel, 0.30 - 0.20 * fall);
            p.itemDir = V.of(0.15, 1 - 0.6 * kneel, 0.9 * (1 - fall)).norm();
            p.itemUp = V.of(0, 0, 1);
        } else if (item == Item.BOW) {
            p.itemBase = p.handL;
            p.itemDir = V.of(0, 0, 1);
            p.itemUp = V.of(0, 1, 0);
        }
        return p;
    }

    /** Spun round by the blow: a knee goes, and he drops on his side and draws his legs up. {@code to} is 1 for his left. */
    private static Pose deathSide(Item item, double t, int to) {
        Pose p = new Pose();
        double buckle = ease(t / 0.28), fall = ease((t - 0.10) / 0.50), curl = ease((t - 0.45) / 0.45);
        double bounce = Math.max(0, 1 - Math.abs(t - 0.64) / 0.07) * 0.05;
        p.tilt = (fall - bounce) * Math.toRadians(88);
        p.pelvis = V.of(0.03 * buckle, 0.88 - 0.20 * buckle + 0.08 * fall, 0);
        p.lean = 0.10 + 0.16 * buckle + 0.18 * curl;
        p.twist = 0.45 * buckle * (1 - 0.5 * fall);
        p.headPitch = 0.10 * buckle + 0.22 * curl;
        // The knee on the side he falls to gives first.
        p.footL = V.of(0.13, 0.06 + 0.14 * curl, 0.14 - 0.26 * buckle + 0.10 * curl);
        p.footR = V.of(-0.12 + 0.10 * fall, 0.06 + 0.24 * curl, -0.10 + 0.14 * fall);
        // The under arm flung out past his head, the other across his belly.
        p.handL = V.of(0.30, 0.86, 0.16).lerp(V.of(0.20, 1.72, 0.26), fall);
        p.handR = V.of(-0.26, 0.92, 0.18).lerp(V.of(0.02, 0.92, 0.30), Math.max(buckle * 0.6, fall));
        if (to < 0) {
            p = mirrored(p, false);
            p.tilt = -(fall - bounce) * Math.toRadians(88);
        }
        p.pool = Math.max(0, (t - 0.66) / 0.34);
        if (item == Item.BOW) {
            p.itemBase = p.handL.lerp(V.of(to * 0.15, 0.95, 0.52), fall);
            p.itemDir = V.of(0, 0, 1).lerp(V.of(0, 1, 0.1).norm(), fall).norm();
            p.itemUp = V.of(0, 1, 0).lerp(V.of(0, 0, 1), fall).norm();
        } else if (item != Item.NONE) {
            // Out of his hand, and flat on the ground before him. Across the body here is down once he lies.
            p.itemBase = p.handR.lerp(V.of(to * 0.14, 0.42, 0.46), ease(t / 0.55));
            p.itemDir = V.of(-0.05, 0.75, 0.66).norm().lerp(V.of(0, 0.96, 0.28).norm(), fall).norm();
            p.itemUp = V.of(0, 0, 1);
        }
        return p;
    }

    /** From one blow into the other without coming back on guard: the end of this one is the wind-up of that. */
    private static Pose flow(Item item, double t, boolean back) {
        double k = ease(t);
        Pose p = back ? blend(attack2(item, FLOWS_FROM), attack(item, FLOWS_TO), k)
                : blend(attack(item, FLOWS_FROM), attack2(item, FLOWS_TO), k);
        // The weight goes over from foot to foot, with a short step.
        double step = Math.sin(Math.PI * t);
        p.pelvis = p.pelvis.add(V.of(0, -0.035 * step, 0.03 * step));
        p.footR = p.footR.add(V.of(0, 0.05 * step, 0.12 * step));
        p.lean += 0.05 * step;
        return p;
    }

    /** Where in a swing it goes over into the next, and where in that one it comes in. */
    public static final double FLOWS_FROM = 0.70, FLOWS_TO = 0.36;

    /** Struck in the body: he folds over it, an arm pressed to the place. */
    private static Pose bent(Item item, double t) {
        Pose p = guard(item);
        double k = t < 0.22 ? ease((t + 0.08) / 0.30) : 1 - ease((t - 0.30) / 0.70);
        p.pelvis = p.pelvis.add(V.of(0, -0.10 * k, -0.12 * k));
        p.lean += 0.52 * k;
        p.headPitch += 0.16 * k;
        p.twist += 0.16 * k;
        boolean both = item == Item.SPEAR || item == Item.ROD;
        V down = V.of(-0.05 * k, -0.20 * k, -0.02 * k);
        p.handR = p.handR.add(down);
        if (p.itemBase != null) {
            p.itemDir = p.itemDir.lerp(V.of(0.10, -0.35, 0.93).norm(), item == Item.BOW ? 0 : 0.6 * k).norm();
            p.itemBase = item == Item.BOW ? p.itemBase.add(down) : both ? p.handR.add(p.itemDir, -0.45) : p.handR;
        }
        p.handL = both ? p.handR.add(p.itemDir, 0.36) : item == Item.BOW ? p.handL.add(down)
                : p.handL.lerp(V.of(-0.02, 0.86, 0.26), k);
        p.footL = p.footL.add(V.of(0.03 * k, 0, 0.02 * k));
        p.footR = p.footR.add(V.of(-0.03 * k, 0, -0.08 * k));
        return p;
    }

    /** Struck from behind: thrown forward, his back arched, a foot shot out to catch him. */
    private static Pose lurch(Item item, double t) {
        Pose p = guard(item);
        double k = t < 0.24 ? ease((t + 0.08) / 0.32) : 1 - ease((t - 0.28) / 0.72);
        p.pelvis = p.pelvis.add(V.of(0, -0.08 * k, 0.16 * k));
        p.lean -= 0.20 * k;
        p.headPitch -= 0.34 * k;
        V arm = V.of(-0.12 * k, 0.10 * k, -0.10 * k), off = V.of(0.16 * k, 0.12 * k, -0.10 * k);
        boolean both = item == Item.SPEAR || item == Item.ROD;
        p.handR = p.handR.add(arm);
        p.handL = p.handL.add(both ? arm : off);
        if (p.itemBase != null) {
            p.itemBase = p.itemBase.add(item == Item.BOW ? off : arm);
        }
        p.footL = p.footL.add(V.of(0, 0, 0.24 * k));
        p.footR = p.footR.add(V.of(0, 0.05 * k, -0.02 * k));
        return p;
    }

    private static int segment(double[] keys, double t) {
        for (int i = 0; i < keys.length - 2; i++) {
            if (t < keys[i + 1]) {
                return i;
            }
        }
        return keys.length - 2;
    }

    private static double ease(double u) {
        u = Math.max(0, Math.min(1, u));
        return u * u * (3 - 2 * u);
    }

    // ------------------------------------------------------------- solving

    /**
     * Two-bone inverse kinematics: elbow or knee for a root, a target and a
     * bend hint. Out-of-reach targets are met at full stretch.
     */
    private static V solve(V root, V target, double l1, double l2, V pole) {
        V to = target.sub(root);
        double d = to.len();
        double max = l1 + l2 - 1e-4;
        double min = Math.abs(l1 - l2) + 1e-4;
        d = Math.max(min, Math.min(max, d));
        V dir = to.norm();
        double a = (l1 * l1 - l2 * l2 + d * d) / (2 * d);
        double h = Math.sqrt(Math.max(0, l1 * l1 - a * a));
        V side = pole.add(dir, -pole.dot(dir));
        if (side.len() < 1e-6) {
            side = V.of(0, 0, 1).add(dir, -dir.z);
        }
        return root.add(dir, a).add(side.norm(), h);
    }

    private static V clampReach(V root, V target, double reach) {
        V to = target.sub(root);
        double d = to.len();
        return d <= reach ? target : root.add(to.norm(), reach);
    }

    /** Rotates a local vector by the torso's lean (pitch) and twist (yaw). */
    private static V torso(V v, double lean, double twist) {
        double cl = Math.cos(lean), sl = Math.sin(lean);
        double y = v.y * cl - v.z * sl;
        double z = v.y * sl + v.z * cl;
        double ct = Math.cos(twist), st = Math.sin(twist);
        return V.of(v.x * ct + z * st, y, -v.x * st + z * ct);
    }

    // ------------------------------------------------------------ dressing

    private void render(Body body, Item item, Pose p, int variant) {
        boolean child = body == Body.BOY || body == Body.GIRL;
        boolean woman = body == Body.WOMAN || body == Body.GIRL || body == Body.MAID;
        // A child's head is large for the rest of him.
        double hk = child ? 1.30 : 1;
        boolean armoured = body == Body.SOLDIER || body == Body.CAPTAIN || body == Body.CLOAKED;

        if (p.pool > 0) {
            boolean shadow = r.castShadow;
            r.castShadow = false;
            double fall = fallAngle, over = tilt;
            fallAngle = tilt = 0;
            double k = 0.14 + 0.22 * p.pool;
            ell(over != 0 ? V.of(Math.signum(over) * 1.0, 0.004, 0.10) : V.of(0.05, 0.004, p.back ? -0.95 : 0.95), V.of(k, 0, 0), V.of(0, 0.004, 0), V.of(0, 0, k * 0.75), BLOOD);
            fallAngle = fall;
            tilt = over;
            r.castShadow = shadow;
        }

        if (p.asleep >= 0) {
            // The cloak over him, and a bundle under his head. Up along the
            // body is out along the ground here.
            double full = 0.012 * p.asleep;
            ell(V.of(0, 0.62, 0.05), V.of(0.27, 0, 0), V.of(0, 0.60, 0), V.of(0, 0, 0.145), CLOAK);
            ell(V.of(0, 1.08, 0.06), V.of(0.25, 0, 0), V.of(0, 0.22, 0), V.of(0, 0, 0.165 + full), CLOAK);
            ell(V.of(0, 1.27, 0.10), V.of(0.21, 0, 0), V.of(0, 0.035, 0), V.of(0, 0, 0.09 + full), TUNIC_DARK);
            ell(V.of(0, 1.60, -0.05), V.of(0.20, 0, 0), V.of(0, 0.12, 0), V.of(0, 0, 0.09), LEATHER);
        }

        V pelvis = p.pelvis;
        V hipL = pelvis.add(V.of(0.095, -0.04, 0));
        V hipR = pelvis.add(V.of(-0.095, -0.04, 0));
        V chest = pelvis.add(torso(V.of(0, 0.46, 0), p.lean, p.twist));
        V shoulderL = pelvis.add(torso(V.of(0.185, 0.43, 0), p.lean, p.twist));
        V shoulderR = pelvis.add(torso(V.of(-0.185, 0.43, 0), p.lean, p.twist));
        V neck = pelvis.add(torso(V.of(0, 0.52, 0.01), p.lean, p.twist));
        V head = pelvis.add(torso(V.of(0, 0.665 + 0.10 * (hk - 1), 0.015), p.lean + p.headPitch, p.twist * 0.5));
        V up = torso(V.of(0, 1, 0), p.lean, p.twist);
        V side = torso(V.of(1, 0, 0), p.lean, p.twist);
        V front = torso(V.of(0, 0, 1), p.lean, p.twist);

        // Legs.
        double thigh = 0.43, shin = 0.42;
        V ankleL = clampReach(hipL, p.footL, thigh + shin);
        V ankleR = clampReach(hipR, p.footR, thigh + shin);
        V kneeL = solve(hipL, ankleL, thigh, shin, p.kneesUp ? V.of(0.8, 1, 0.3)
                : p.astride ? V.of(0.55, 0.3, 1) : V.of(0.15, 0, 1));
        V kneeR = solve(hipR, ankleR, thigh, shin, p.kneesUp ? V.of(-0.8, 1, 0.3)
                : p.astride ? V.of(-0.55, 0.3, 1) : V.of(-0.15, 0, 1));
        Mat legs = armoured ? HOSE : TROUSERS;
        Mat shins = armoured ? BOOTS : TROUSERS.shade(0.92);
        for (int sideIx = 0; sideIx < 2; sideIx++) {
            V hip = sideIx == 0 ? hipL : hipR;
            V knee = sideIx == 0 ? kneeL : kneeR;
            V ankle = sideIx == 0 ? ankleL : ankleR;
            if (!woman) {
                if (armoured) {
                    cap(knee, ankle, 0.060, 0.046, shins);
                    limb(hip, knee, knee.lerp(ankle, 0.34), new double[]{0.084, 0.077, 0.060, 0.056, 0.052}, 0.6, legs);
                } else {
                    limb(hip, knee, ankle, new double[]{0.086, 0.079, 0.063, 0.057, 0.045}, 0.8, legs);
                }
                ball(hip, 0.080, legs);
                V down = ankle.sub(knee).norm(), ahead = V.of(0, 0, 1).add(down, -down.z).norm();
                if (body == Body.CAPTAIN) {
                    // Plate from the knee down, ridged in front, and a winged cap over the knee.
                    cap(knee.add(down, 0.06).add(ahead, 0.012), ankle.add(down, -0.05).add(ahead, 0.010), 0.058, 0.046, POLISHED);
                    cap(knee.add(down, 0.07).add(ahead, 0.066), ankle.add(down, -0.06).add(ahead, 0.052), 0.008, 0.006, STEEL);
                    ball(knee.add(ahead, 0.022), 0.060, POLISHED);
                    ball(knee.add(ahead, 0.076), 0.016, GOLD);
                } else if (armoured) {
                    // Boots to the calf, the tops turned down, a strap at the instep and one under the knee.
                    V top = knee.lerp(ankle, 0.34);
                    cap(top.add(down, -0.012), top.add(down, 0.030), 0.066, 0.062, CUFF);
                    cap(knee.add(down, 0.050), knee.add(down, 0.062), 0.0625, 0.0615, LEATHER);
                    ball(ankle.add(down, -0.03).add(ahead, 0.044), 0.014, IRON);
                } else {
                    // Strips of cloth wound up the shin.
                    double over = r.plainness() == 0 ? 0 : 0.006;
                    for (int k = 0; k < 4; k++) {
                        V at = knee.lerp(ankle, 0.40 + 0.16 * k);
                        cap(at, at.add(down, 0.012), 0.0675 - 0.0043 * k + over, 0.0665 - 0.0043 * k + over, SCARF.shade(k % 2 == 0 ? 0.84 : 0.72));
                    }
                }
            } else if (p.kneesUp) {
                // Seated, the skirt lies over her lap and falls over her
                // shins to the ankle; standing, the legs are not drawn at
                // all, so nothing of them shows below the hem but the shoes.
                cap(hip, knee, 0.095, 0.09, TUNIC);
                cap(knee, ankle.add(V.of(0, 0.07, 0)), 0.088, 0.10, TUNIC);
            }
            V toe = ankle.add(V.of(0, -0.025, 0.12));
            cap(ankle.add(V.of(0, -0.01, -0.02)), toe, 0.048, 0.040, body == Body.CAPTAIN ? POLISHED : BOOTS);
            if (ankle.y < 0.12) {
                cap(ankle.add(V.of(0, -0.040, -0.035)), toe.add(V.of(0, -0.016, 0.004)), 0.030, 0.028, SOLE);
            }
        }

        // Hips and skirt or dress.
        Drape skirt = null;
        if (woman) {
            V hem = V.of((p.footL.x + p.footR.x) * 0.4, 0.11, (p.footL.z + p.footR.z) * 0.5 + 0.02);
            // A fitted bodice, the waist drawn in by the belt, and a skirt
            // that flares from the hips - not the bottle it used to be.
            // The bell ends in a flat hem a hand above the ground rather
            // than a round one that swallowed the feet: the shoes peep out
            // under it and step forward of it as she walks.
            double t = pelvis.y - hem.y > 0.05
                    ? Math.max(0, Math.min(1, (pelvis.y - 0.30) / (pelvis.y - hem.y))) : 1.0;
            V bell = pelvis.lerp(hem, t);
            bell = V.of(bell.x, Math.max(bell.y, 0.30), bell.z);
            if (p.kneesUp) {
                r.capsule(w(pelvis), w(bell), 0.145 * s, 0.21 * s, TUNIC);
                ell(V.of(hem.x, 0.165, hem.z), V.of(0.232, 0, 0), V.of(0, 0.075, 0), V.of(0, 0, 0.232), TUNIC);
                ell(V.of(hem.x, 0.115, hem.z), V.of(0.24, 0, 0), V.of(0, 0.026, 0), V.of(0, 0, 0.24), TUNIC_DARK);
            } else {
                // Gathered at the belt and falling in folds from there, the
                // stride pushing it out before and behind; a linen shift shows
                // under it. Her apron lies on it and folds as it does.
                double stride = Math.min(0.07, Math.abs(p.footL.z - p.footR.z) * 0.16), low = hem.y, high = Math.max(low + 0.12, pelvis.y);
                V e1 = V.of(1, 0, 0), e3 = V.of(0, 0, 1);
                skirt = new Drape(11, variant * 0.7 + 0.4);
                skirt.ring(pelvis.add(up, 0.055), side, front, 0.140, 0.108, 0.02)
                        .ring(pelvis.add(V.of(0, -0.05, 0)), side.lerp(e1, 0.5), front.lerp(e3, 0.5), 0.168, 0.146, 0.055)
                        .ring(pelvis.lerp(V.of(hem.x, low, hem.z), 0.45), e1, e3, 0.196, 0.190 + stride * 0.5, 0.095)
                        .ring(V.of(hem.x, low + (high - low) * 0.16, hem.z), e1, e3, 0.226, 0.226 + stride, 0.125)
                        .ring(V.of(hem.x, low - 0.006, hem.z), e1, e3, 0.240, 0.240 + stride, 0.135)
                        .ring(V.of(hem.x, low + 0.012, hem.z), e1, e3, 0.205, 0.205 + stride, 0.10);
                skirt.sew(TUNIC);
                skirt.sew(3.62, 4.0, -Math.PI, Math.PI, 0.004, TUNIC_DARK);
                ell(V.of(hem.x, 0.086, hem.z), V.of(0.212, 0, 0), V.of(0, 0.022, 0), V.of(0, 0, 0.212 + stride), SCARF);
            }
            if (p.kneesUp) {
                // Seated, the apron lies along her lap instead of ending in
                // a pale ball in front of her.
                V lap = kneeL.lerp(kneeR, 0.5).add(V.of(0, 0.07, 0));
                cap(pelvis.add(V.of(0, 0.04, 0.10)), lap, 0.085, 0.10, APRON);
            } else {
                skirt.sew(0.1, 3.45, -0.78, 0.78, 0.011, APRON);
                // Two bands worked along its edge, and a pocket.
                for (int k = -4; k <= 4; k++) {
                    for (int row = 0; row < 2; row++) {
                        ball(skirt.on(3.38 - 0.16 * row, k * 0.175, 0.013), 0.0095, row == 0 ? TUNIC_DARK : k % 2 == 0 ? FLOAT : TUNIC_DARK);
                    }
                }
                V pocket = skirt.on(1.35, 0.26, 0.016);
                ell(pocket, V.of(0.036, 0, 0), V.of(0, 0.040, 0.004), V.of(0, 0, 0.012), APRON.shade(0.86));
                cap(pocket.add(V.of(-0.034, 0.036, 0.006)), pocket.add(V.of(0.034, 0.036, 0.004)), 0.006, 0.006, LEATHER);
            }
        } else {
            ell(pelvis.add(V.of(0, 0.0, 0)), V.of(0.155, 0, 0), V.of(0, 0.11, 0), V.of(0, 0, 0.115),
                    armoured ? MAIL : TUNIC_DARK);
            V skirtLow = pelvis.add(V.of(0, -0.20, 0.0));
            // The thighs push the cloth along with them, as far as it hangs.
            boolean hangs = Math.max(kneeL.y, kneeR.y) < pelvis.y - 0.22;
            double swing = hangs ? (kneeL.z + kneeR.z) * 0.5 - pelvis.z : 0, stride = hangs ? Math.min(0.06, Math.abs(kneeL.z - kneeR.z) * 0.16) : 0;
            V low = skirtLow.add(V.of(0, 0, Math.max(-0.05, Math.min(0.07, swing * 0.4)))), hip = pelvis.add(V.of(0, -0.07, 0));
            if (armoured) {
                // The skirt of the mail shirt shows a hand below the coat.
                new Drape(0, 0).ring(pelvis.add(up, 0.07), side, front, 0.160, 0.118, 0).ring(hip, side, front, 0.172, 0.150, 0)
                        .ring(low.add(V.of(0, -0.068, 0)), side, front, 0.184, 0.172 + stride, 0).ring(low.add(V.of(0, -0.040, 0)), side, front, 0.150, 0.140 + stride, 0).sew(MAIL);
            }
            Drape coat = new Drape(armoured ? 7 : 9, variant * 0.9 + 0.2);
            double more = armoured ? 0.010 : 0;
            coat.ring(pelvis.add(up, 0.065), side, front, 0.156 + more, 0.114 + more, 0.012)
                    .ring(hip, side, front, 0.176 + more, 0.154 + more, 0.06)
                    .ring(low.add(V.of(0, 0.055, 0)), side, front, 0.188 + more, 0.176 + more + stride * 0.7, 0.115)
                    .ring(low.add(V.of(0, -0.018, 0)), side, front, 0.198 + more, 0.188 + more + stride, 0.14)
                    .ring(low.add(V.of(0, 0.004, 0)), side, front, 0.165, 0.155 + stride, 0.10);
            coat.sew(armoured ? TABARD : TUNIC);
            // A band at the hem: of gold thread for a lord, and a dark one for the rest.
            coat.sew(2.62, 3.0, -Math.PI, Math.PI, 0.004, body == Body.CAPTAIN ? GOLD : TUNIC_DARK);
            if (armoured) {
                // Slit in front for riding.
                cap(coat.on(2.95, 0, 0.003), coat.on(1.3, 0, 0.003), 0.006, 0.004, IRON_DARK);
            }
        }

        // Torso.
        Mat body1 = armoured ? TABARD : TUNIC;
        V ribs = pelvis.add(up.mul(0.36));
        double slim = woman ? 0.93 : 1;
        // In one piece from the belt to the neck, a little of it pulled up over the belt.
        Drape shirt = new Drape(armoured ? 0 : 7, variant * 1.3);
        shirt.ring(pelvis.add(up, 0.545), side, front, 0.046, 0.046, 0)
                .ring(pelvis.add(up, 0.505), side, front, 0.100 * slim, 0.064, 0)
                .ring(pelvis.add(up, 0.450), side, front, 0.172 * slim, 0.094, 0.012)
                .ring(ribs, side, front, 0.186 * slim, 0.118, 0.014)
                .ring(pelvis.add(up, 0.235), side, front, 0.170 * slim, 0.120, 0.028)
                .ring(pelvis.add(up, 0.115), side, front, 0.166 * slim, 0.126, 0.050)
                .ring(pelvis.add(up, 0.050), side, front, 0.148 * slim, 0.112, 0.020);
        shirt.sew(armoured ? MAIL : body1);
        if (armoured) {
            // Tabard over mail, front and back, open at the sides.
            Drape tabard = new Drape(7, variant * 0.9 + 0.2);
            tabard.ring(pelvis.add(up, 0.500), side, front, 0.112, 0.080, 0)
                    .ring(pelvis.add(up, 0.445), side, front, 0.184, 0.108, 0.008)
                    .ring(ribs, side, front, 0.198, 0.130, 0.014)
                    .ring(pelvis.add(up, 0.230), side, front, 0.184, 0.133, 0.030)
                    .ring(pelvis.add(up, 0.110), side, front, 0.178, 0.137, 0.050)
                    .ring(pelvis.add(up, 0.050), side, front, 0.160, 0.122, 0.020);
            tabard.sew(0, 5, -1.02, 1.02, 0, TABARD);
            tabard.sew(0, 5, Math.PI - 1.02, Math.PI + 1.02, 0, TABARD);
            // Its badge: a pale cross on the breast.
            if (body != Body.CAPTAIN) {
                box(pelvis.add(up, 0.345).add(front, 0.141), side.mul(0.014), up.mul(0.060), front.mul(0.006), PALE);
                box(pelvis.add(up, 0.360).add(front, 0.141), side.mul(0.046), up.mul(0.014), front.mul(0.006), PALE);
            } else {
                // A collar of gold links, and a pendant.
                for (int k = -4; k <= 4; k++) {
                    double a = k * 0.27;
                    ball(pelvis.add(up, 0.475 - 0.085 * Math.cos(a)).add(side, 0.105 * Math.sin(a * 1.2)).add(front, 0.118 * Math.cos(a * 0.6)), 0.014, GOLD);
                }
                ball(pelvis.add(up, 0.355).add(front, 0.130), 0.022, GOLD);
                ball(pelvis.add(up, 0.355).add(front, 0.148), 0.010, Mat.of(0xA01820).shine(0.9));
            }
        } else if (!woman) {
            // A slit at the neck, laced.
            cap(pelvis.add(up, 0.47).add(front, 0.088), pelvis.add(up, 0.36).add(front, 0.120), 0.007, 0.004, IRON_DARK);
            for (int k = 0; k < 3; k++) {
                V at = pelvis.add(up, 0.455 - 0.032 * k).add(front, 0.099 + 0.010 * k);
                cap(at.add(side, -0.018), at.add(side, 0.018), 0.005, 0.005, STRING);
            }
        }
        ell(pelvis.add(up.mul(0.06)), side.mul(0.168), up.mul(0.03), front.mul(0.125), BELT);
        // Buckle, and for a working man a pouch on the hip.
        V clasp = pelvis.add(up.mul(0.06)).add(front, 0.128);
        Mat brass = armoured ? GOLD : IRON;
        for (int e = -1; e <= 1; e += 2) {
            cap(clasp.add(side, 0.022 * e).add(up, -0.022), clasp.add(side, 0.022 * e).add(up, 0.022), 0.007, 0.007, brass);
            cap(clasp.add(side, -0.022).add(up, 0.022 * e), clasp.add(side, 0.022).add(up, 0.022 * e), 0.007, 0.007, brass);
        }
        cap(clasp, clasp.add(side, 0.024), 0.005, 0.005, brass);
        // The end of the belt tucked through and hanging.
        cap(clasp.add(side, -0.034), clasp.add(side, -0.044).add(up, -0.12).add(front, 0.026), 0.013, 0.010, BELT);
        if (!armoured && !woman) {
            ell(pelvis.add(up.mul(0.0)).add(side, 0.15).add(front, 0.05), side.mul(0.035), up.mul(0.055),
                    front.mul(0.035), LEATHER);
            ell(pelvis.add(up.mul(0.030)).add(side, 0.156).add(front, 0.055), side.mul(0.034), up.mul(0.026), front.mul(0.036), CUFF);
            ball(pelvis.add(up.mul(0.006)).add(side, 0.186).add(front, 0.064), 0.009, IRON);
        }
        if (armoured && item == Item.SWORD) {
            // The scabbard hangs at the left hip.
            V top = pelvis.add(up.mul(0.04)).add(side, 0.17).add(front, 0.03);
            cap(top, top.add(up.mul(-0.44)).add(front, -0.14), 0.026, 0.020, LEATHER);
            ball(top.add(up.mul(-0.44)).add(front, -0.14), 0.024, brass);
            V along = up.mul(-0.44).add(front, -0.14);
            cap(top, top.add(along, 0.05), 0.031, 0.030, brass);
            cap(top.add(along, 0.22), top.add(along, 0.25), 0.029, 0.029, brass);
            // Hung from the belt by two straps.
            cap(top.add(along, 0.04), pelvis.add(up, 0.06).add(side, 0.10).add(front, 0.115), 0.009, 0.009, BELT);
            cap(top.add(along, 0.24), pelvis.add(up, 0.05).add(side, 0.165).add(front, -0.03), 0.009, 0.009, BELT);
        }
        if (woman) {
            // The bib of the apron, and the two bands that hold it up.
            shirt.sew(2.7, 5.8, -0.62, 0.62, 0.010, APRON);
            for (int e = -1; e <= 1; e += 2) {
                cap(shirt.on(2.75, 0.52 * e, 0.010), shirt.on(1.25, 0.62 * e, 0.008), 0.010, 0.010, APRON);
            }
        }

        if (body == Body.CAPTAIN) {
            // Cloak: a broad fold hanging from the shoulders down the back.
            V top = neck.add(front.mul(-0.10));
            V low = p.astride ? V.of(0, 0.78, -0.42) : V.of(0, 0.40, -0.26);
            V mid = top.lerp(low, 0.5).add(V.of(0, 0, -0.04));
            ell(mid, side.mul(0.24), top.sub(low).mul(0.5), front.mul(0.05), CLOAK);
            ell(top, side.mul(0.22), up.mul(0.05), front.mul(0.10), CLOAK);
            // Deep folds down it, an edge of gold, and fur about the shoulders.
            for (int k = -2; k <= 2; k++) {
                V a = top.add(side, 0.075 * k).add(front, -0.045).add(up, -0.05), b = low.add(side, 0.092 * k).add(V.of(0, 0.03, -0.045));
                cap(a, a.lerp(b, 0.5).add(V.of(0, 0, -0.055)), 0.020, 0.028, CLOAK.shade(k % 2 == 0 ? 1.12 : 0.88));
                cap(a.lerp(b, 0.5).add(V.of(0, 0, -0.055)), b, 0.028, 0.026, CLOAK.shade(k % 2 == 0 ? 1.12 : 0.88));
                ball(b.add(V.of(0, -0.030, 0)), 0.024, GOLD);
            }
            for (int k = -5; k <= 5; k++) {
                double a = k * 0.32;
                V fur = neck.add(side, 0.165 * Math.sin(a)).add(front, 0.035 - 0.125 * Math.cos(a)).add(up, -0.030);
                ball(fur, 0.040, WOOL);
                ball(fur.add(up, -0.030).add(side, 0.012 * Math.sin(a)).add(front, -0.022 * Math.cos(a)), 0.011, EYE);
            }
            ball(neck.add(front, 0.105).add(up, -0.030).add(side, 0.085), 0.024, GOLD);
            ball(neck.add(front, 0.105).add(up, -0.030).add(side, -0.085), 0.024, GOLD);
        }
        if (body == Body.CLOAKED) {
            // A wool cloak: a short mantle over the shoulders and upper arms,
            // seen from any side, a hood gathered at the nape, and the heavy
            // cloth falling down the back to the knees; pinned at the throat.
            V top = neck.add(front.mul(-0.05));
            V low = pelvis.add(V.of(0, -0.36, -0.20));
            V mid = top.lerp(low, 0.5).add(front.mul(-0.08));
            ell(mid, side.mul(0.25), top.sub(low).mul(0.52), front.mul(0.07), CLOTH_WOOL);
            ell(low.add(V.of(0, 0.04, 0)), side.mul(0.235), up.mul(0.05), front.mul(0.065), CLOTH_WOOL.shade(0.85));
            V mantle = pelvis.add(up.mul(0.40));
            ell(mantle, side.mul(0.25), up.mul(0.13), front.mul(0.165), CLOTH_WOOL.shade(1.05));
            ell(mantle.add(up.mul(-0.10)), side.mul(0.235), up.mul(0.06), front.mul(0.155), CLOTH_WOOL.shade(0.9));
            // The folds of the hood behind the neck.
            ell(neck.add(front.mul(-0.10)).add(up, 0.03), side.mul(0.12), up.mul(0.07), front.mul(0.07), CLOTH_WOOL.shade(0.92));
            ball(neck.add(front, 0.10).add(up, -0.04), 0.026, IRON);
            cap(neck.add(front, 0.118).add(up, -0.065).add(side, -0.03), neck.add(front, 0.118).add(up, -0.015).add(side, 0.03), 0.006, 0.006, STEEL);
            // The folds it hangs in.
            for (int k = -2; k <= 2; k++) {
                V a = mantle.add(side, 0.085 * k).add(front, -0.145), b = low.add(side, 0.092 * k).add(front, -0.045);
                cap(a, b, 0.022, 0.030, CLOTH_WOOL.shade(k % 2 == 0 ? 1.10 : 0.80));
            }
        }
        if (item == Item.BOW) {
            // Quiver across the back.
            V qa = pelvis.add(up.mul(0.15)).add(front, -0.15).add(side, 0.06);
            V qb = pelvis.add(up.mul(0.52)).add(front, -0.17).add(side, -0.10);
            cap(qa, qb, 0.045, 0.05, LEATHER);
            cap(qb.add(up, -0.015), qb.add(up, 0.005), 0.054, 0.054, CUFF);
            cap(qa, qa.add(up, 0.015), 0.049, 0.049, CUFF);
            for (int k = 0; k < 5; k++) {
                double a = k * 1.2566;
                V nock = qb.add(up, 0.085 + 0.012 * (k % 3)).add(side, -0.022 + 0.026 * Math.cos(a)).add(front, 0.026 * Math.sin(a));
                cap(qb.add(side, 0.022 * Math.cos(a)).add(front, 0.022 * Math.sin(a)), nock, 0.006, 0.006, WOOD);
                cap(nock.add(up, -0.045), nock.add(up, -0.008), 0.015, 0.011, k % 2 == 0 ? FLETCH : SCARF.shade(0.72));
            }
            // Its strap across the breast.
            V last = null;
            for (int k = 0; k <= 6; k++) {
                double a = k / 6.0;
                V at = pelvis.add(up, 0.50 - 0.40 * a).add(side, -0.135 + 0.27 * a).add(front, 0.065 + 0.075 * Math.sin(Math.PI * a));
                if (last != null) {
                    cap(last, at, 0.013, 0.013, LEATHER);
                }
                last = at;
            }
        }

        // Neck and head.
        cap(neck, head.add(up.mul(-0.07)), 0.045, 0.045, SKIN);
        turnBy = p.headYaw;
        turnAt = turnBy == 0 ? null : head;
        if (armoured) {
            // A mail coif round the neck, under the helmet.
            ell(neck.add(up.mul(0.01)), side.mul(0.085), up.mul(0.05), front.mul(0.085), MAIL);
            ell(neck.add(up.mul(-0.035)), side.mul(0.135), up.mul(0.050), front.mul(0.120), MAIL);
            // And up round the face, under the helmet.
            ell(head.add(front, -0.030).add(up, -0.020), side.mul(0.116), up.mul(0.118), front.mul(0.104), MAIL);
            cap(head.add(side, -0.070).add(up, -0.078).add(front, 0.040), head.add(side, 0.070).add(up, -0.078).add(front, 0.040), 0.042, 0.042, MAIL);
        }
        ball(head, 0.105 * hk, SKIN);
        // A face, so a head reads as a head and shows which way it looks:
        // ears, a nose, two dark eyes under the brow.
        ball(head.add(side, 0.100 * hk).add(up, -0.005), 0.024 * hk, SKIN.shade(0.9));
        ball(head.add(side, -0.100 * hk).add(up, -0.005), 0.024 * hk, SKIN.shade(0.9));
        cap(head.add(front, 0.094 * hk).add(up, 0.020 * hk), head.add(front, 0.108 * hk).add(up, -0.020 * hk), 0.012, 0.019, SKIN.shade(0.97));
        // Jaw and cheeks, so that it is not a ball with features on it.
        ell(head.add(front, 0.030 * hk).add(up, -0.052 * hk), side.mul(0.080 * hk), up.mul(0.060 * hk), front.mul(0.076 * hk), SKIN);
        Mat hair = hairOf(body, item, variant);
        for (int e = -1; e <= 1; e += 2) {
            V eye = head.add(front, 0.086 * hk).add(up, 0.017 * hk).add(side, 0.038 * hk * e);
            ball(eye, 0.0165 * hk, EYE_WHITE);
            ball(eye.add(front, 0.0095 * hk), 0.0105 * hk, EYE);
            cap(eye.add(up, 0.021 * hk).add(side, 0.017 * hk * e).add(front, 0.002), eye.add(up, 0.023 * hk).add(side, -0.014 * hk * e).add(front, 0.009),
                    0.0065 * hk, 0.0070 * hk, child ? hair.shade(0.8) : hair);
            ball(head.add(front, 0.074 * hk).add(up, -0.022 * hk).add(side, 0.050 * hk * e), 0.026 * hk, woman || child ? SKIN.shade(1.02) : SKIN.shade(0.97));
        }
        cap(head.add(front, 0.100 * hk).add(up, -0.052 * hk).add(side, 0.021 * hk), head.add(front, 0.100 * hk).add(up, -0.052 * hk).add(side, -0.021 * hk), 0.0075 * hk, 0.0075 * hk, LIP);
        if (body == Body.SOLDIER && variant % 2 == 1 || body == Body.CAPTAIN) {
            // A moustache, and for a lord a trimmed beard.
            for (int e = -1; e <= 1; e += 2) {
                cap(head.add(front, 0.106).add(up, -0.039).add(side, 0.004 * e), head.add(front, 0.092).add(up, -0.050).add(side, 0.036 * e), 0.010, 0.006, hair);
            }
            if (body == Body.CAPTAIN) {
                ell(head.add(front, 0.074).add(up, -0.088), side.mul(0.050), up.mul(0.032), front.mul(0.032), hair);
            }
        }
        if (body == Body.NEIGHBOUR || body == Body.MAN && (item == Item.AXE || item == Item.HAMMER || item == Item.ROD)) {
            // Bearded: to the collar, with the moustache over it.
            ell(head.add(front, 0.062).add(up, -0.070), side.mul(0.074), up.mul(0.060), front.mul(0.046), hair);
            ell(head.add(front, 0.080).add(up, -0.115), side.mul(0.044), up.mul(0.040), front.mul(0.030), hair);
            for (int e = -1; e <= 1; e += 2) {
                cap(head.add(front, 0.110).add(up, -0.037).add(side, 0.004 * e), head.add(front, 0.094).add(up, -0.052).add(side, 0.042 * e), 0.011, 0.007, hair.shade(1.12));
            }
        } else if (body == Body.MAN && item == Item.CROOK) {
            // The old man who has the sheep: long and grey.
            ell(head.add(front, 0.064).add(up, -0.085), side.mul(0.066), up.mul(0.075), front.mul(0.042), hair);
            cap(head.add(front, 0.080).add(up, -0.12), head.add(front, 0.078).add(up, -0.20), 0.034, 0.012, hair);
        }
        headwear(body, item, hair, head, up, front, side);
        turnAt = null;
        if (p.ball > 0) {
            ball(p.handR.add(V.of(0, 0.02, 0.03)), p.ball, HANDFUL);
        }
        if (!armoured) {
            trade(body, item, p, pelvis, neck, head, up, front, side);
        }

        // Arms.
        double upper = 0.29, fore = 0.27;
        V handL = clampReach(shoulderL, p.handL, upper + fore);
        V handR = clampReach(shoulderR, p.handR, upper + fore);
        V elbowL = solve(shoulderL, handL, upper, fore, V.of(0.5, -0.4, -1));
        V elbowR = solve(shoulderR, handR, upper, fore, V.of(-0.5, -0.4, -1));
        Mat sleeve = armoured ? MAIL : body1;
        Mat forearm = armoured ? MAIL : (woman ? body1 : SKIN);
        arm(shoulderL, elbowL, handL, side, sleeve, forearm);
        hand(handL, elbowL, gripOf(item, p, handL), 1, armoured ? GLOVE : SKIN);
        arm(shoulderR, elbowR, handR, side.mul(-1), sleeve, forearm);
        hand(handR, elbowR, gripOf(item, p, handR), -1, armoured ? GLOVE : SKIN);
        for (int e = -1; e <= 1; e += 2) {
            V shoulder = e > 0 ? shoulderL : shoulderR, elbow = e > 0 ? elbowL : elbowR, hand = e > 0 ? handL : handR;
            V out = elbow.sub(shoulder).norm(), on = hand.sub(elbow).norm();
            if (armoured) {
                // A cap of plate over each shoulder, a second lame under it, its edge turned; the cuff of the glove.
                Mat plate = body == Body.CAPTAIN ? POLISHED : IRON;
                ball(shoulder.add(up, 0.008), 0.071, plate);
                cap(shoulder.add(out, 0.045), shoulder.add(out, 0.060), 0.0665, 0.0655, body == Body.CAPTAIN ? GOLD : IRON_DARK);
                cap(shoulder.add(out, 0.070), shoulder.add(out, 0.095), 0.0630, 0.0600, plate);
                ball(shoulder.add(up, 0.030).add(side, 0.058 * e), 0.010, body == Body.CAPTAIN ? GOLD : STEEL);
                ball(elbow, 0.053, plate);
                cap(hand.add(on, -0.085), hand.add(on, -0.040), 0.050, 0.040, body == Body.CAPTAIN ? POLISHED : LEATHER);
            } else if (!woman) {
                // The sleeve rolled up over the elbow.
                cap(elbow.add(out, -0.030), elbow.add(out, -0.005), 0.055, 0.054, TUNIC_DARK);
            } else {
                cap(hand.add(on, -0.060), hand.add(on, -0.048), 0.042, 0.042, SCARF);
            }
        }

        // Shield on the off arm for a fighter with a one-handed weapon.
        if (armoured && item == Item.SWORD) {
            V arm = handL.sub(elbowL).norm();
            V face = front.mul(0.7).add(side, 0.5).norm();
            V c = elbowL.lerp(handL, 0.55).add(face, 0.05);
            V a1 = face.cross(V.UP).norm().mul(0.225);
            V a2 = face.cross(a1).norm().mul(0.225);
            // Limewood painted in his lord's colours, halved as his coat is, with a pale cross; bound in iron and riveted.
            ell(c, a1, a2, face.mul(0.035), TABARD);
            V n1 = a1.norm(), n2 = a2.norm();
            for (int k = -5; k <= 5; k++) {
                double z = 0.0345 * Math.sqrt(1 - k * k * 0.0325);
                ball(c.add(n1, 0.036 * k).add(face, z), 0.017, PALE);
                ball(c.add(n2, 0.036 * k).add(face, z), 0.017, PALE);
            }
            V last = null;
            for (int k = 0; k <= 20; k++) {
                double a = k * Math.PI / 10;
                V rim = c.add(n1, 0.228 * Math.cos(a)).add(n2, 0.228 * Math.sin(a)).add(face, 0.002);
                if (last != null) {
                    cap(last, rim, 0.013, 0.013, body == Body.CAPTAIN ? GOLD : IRON);
                }
                if (k % 2 == 0) {
                    ball(c.add(n1, 0.196 * Math.cos(a)).add(n2, 0.196 * Math.sin(a)).add(face, 0.019), 0.009, STEEL);
                }
                last = rim;
            }
            ell(c.add(face, 0.030), n1.mul(0.074), n2.mul(0.074), face.mul(0.012), IRON_DARK);
            ell(c.add(face, 0.036), n1.mul(0.056), n2.mul(0.056), face.mul(0.038), IRON);
            ell(c.add(face, -0.010), a1.mul(1.0), a2.mul(1.0), face.mul(0.022), WOOD_DARK);
        }

        if (p.oarL != null) {
            drawOar(handL, p.lockL, p.oarL);
            drawOar(handR, p.lockR, p.oarR);
        } else {
            drawItem(item, p, handL, handR);
        }
        if (p.prop == Prop.MUG) {
            V at = p.handR.add(V.of(0, 0, 0.045)), axis = V.of(0, 1, p.headPitch < -0.2 ? -0.9 : 0).norm();
            cap(at.add(axis, -0.05), at.add(axis, 0.055), 0.042, 0.047, WOOD);
            ball(at.add(axis, 0.082), 0.036, LINEN_FOAM);
        } else if (p.prop == Prop.LUTE) {
            // Its round back to his chest, the neck out along the left arm.
            V bowl = V.of(-0.05, 1.07, 0.27), neckEnd = p.handL.add(V.of(0.03, 0.02, 0.01)), d = neckEnd.sub(bowl).norm(), n = V.of(0, 0.10, 1).norm(), u = n.cross(d).norm();
            ell(bowl, d.mul(0.185), u.mul(0.130), n.mul(0.070), LUTE_BACK);
            ell(bowl.add(n, 0.030), d.mul(0.172), u.mul(0.120), n.mul(0.045), LUTE_FACE);
            ball(bowl.add(n, 0.068).add(d, 0.035), 0.026, LEATHER);
            cap(bowl.add(d, 0.15).add(n, 0.035), neckEnd.add(n, 0.02), 0.024, 0.018, LUTE_BACK);
            cap(neckEnd.add(n, 0.02), neckEnd.add(n, -0.09).add(u, 0.02), 0.022, 0.016, LUTE_BACK);
            for (int i = -1; i <= 1; i++) {
                cap(bowl.add(n, 0.078).add(d, -0.10).add(u, 0.014 * i), neckEnd.add(n, 0.042).add(u, 0.006 * i), 0.0035, 0.0035, LINEN_FOAM);
            }
        } else if (p.prop == Prop.TABOR) {
            V c = V.of(0.10, 0.93, 0.30), n = V.of(-0.10, 0.90, 0.42).norm(), e1 = n.cross(V.of(1, 0, 0)).norm(), e2 = n.cross(e1).norm();
            for (int i = 0; i < 14; i++) {
                double a = i * 2 * Math.PI / 14, b = (i + 1) * 2 * Math.PI / 14;
                V p0 = c.add(e1, Math.cos(a) * 0.150).add(e2, Math.sin(a) * 0.150), p1 = c.add(e1, Math.cos(b) * 0.150).add(e2, Math.sin(b) * 0.150);
                cap(p0.add(n, 0.075), p1.add(n, 0.075), 0.015, 0.015, LUTE_BACK);
                cap(p0.add(n, -0.075), p1.add(n, -0.075), 0.015, 0.015, LUTE_BACK);
                cap(p0.add(n, -0.075), p1.add(n, 0.075), 0.007, 0.007, LINEN_FOAM);
            }
            ell(c, e1.mul(0.146), e2.mul(0.146), n.mul(0.070), TABOR_SIDE);
            ell(c.add(n, 0.060), e1.mul(0.142), e2.mul(0.142), n.mul(0.022), LINEN_FOAM);
            cap(p.handR, p.handR.add(V.of(0.13, -0.10, 0.02)), 0.010, 0.013, WOOD);
            cap(V.of(0.16, 1.36, 0.10), c.add(e1, 0.14).add(n, 0.05), 0.012, 0.012, LEATHER);
        }
        if (p.piping || p.prop == Prop.PIPE) {
            V mouth = head.add(front, 0.105).add(up, -0.055), end = p.handR.lerp(p.handL, 0.5).sub(mouth).norm();
            cap(mouth, mouth.add(end, 0.40), 0.013, 0.019, WOOD);
        }
        if (p.flask) {
            V neckAt = head.add(front, 0.10).add(up, -0.05).sub(p.handR), to = neckAt.len() < 0.35 ? neckAt.norm() : V.of(0, 1, 0.1).norm();
            ell(p.handR.add(to, -0.02).add(V.of(0, 0, 0.03)), V.of(0.045, 0, 0), V.of(0, 0.07, 0), V.of(0, 0, 0.045), LEATHER);
            cap(p.handR.add(V.of(0, 0, 0.03)), p.handR.add(V.of(0, 0, 0.03)).add(to, 0.11), 0.018, 0.014, LEATHER);
        }
        if (p.loadOff != null) {
            V o = p.loadOff, sat = seat;
            seat = left.mul(o.x * s).add(V.UP, o.y * s).add(fwd, o.z * s);
            drawLoad(p, up, front, side, head);
            seat = sat;
        } else {
            drawLoad(p, up, front, side, head);
        }
    }

    /** Which way the shaft or the hilt in a hand runs, or null when there is none in it. */
    private static V gripOf(Item item, Pose p, V hand) {
        if (p.oarL != null) {
            return null;
        }
        if (item == Item.NONE || p.itemDir == null || p.itemBase == null) {
            return null;
        }
        V d = item == Item.BOW ? (p.itemUp == null ? V.UP : p.itemUp) : p.itemDir;
        V to = hand.sub(p.itemBase);
        return to.sub(d.mul(to.dot(d))).len() < 0.075 ? d.norm() : null;
    }

    /** From inside the shoulder to the wrist, in a whole sleeve or one rolled up over the elbow. */
    private void arm(V shoulder, V elbow, V hand, V out, Mat sleeve, Mat fore) {
        ball(shoulder.add(out, -0.006), 0.064, sleeve);
        if (fore == sleeve) {
            limb(shoulder, elbow, hand, new double[]{0.064, 0.060, 0.051, 0.050, 0.041}, sleeve == MAIL ? 0.5 : 1.2, sleeve);
            return;
        }
        limb(elbow.lerp(shoulder, 0.25), elbow, hand, new double[]{0.042, 0.043, 0.043, 0.043, 0.030}, 0, fore);
        limb(shoulder, shoulder.lerp(elbow, 0.62), elbow.lerp(hand, 0.03), new double[]{0.064, 0.063, 0.058, 0.055, 0.053}, 1.2, sleeve);
    }

    /** A hand: closed round what it holds, or hanging half open. {@code e} is 1 for the left. */
    private void hand(V at, V elbow, V grip, int e, Mat m) {
        V a = at.sub(elbow).norm();
        Mat shade = m.shade(0.90);
        if (grip != null && Math.abs(a.dot(grip)) < 0.97) {
            V n = a.add(grip, -a.dot(grip)).norm(), t = grip.cross(n).norm();
            if (t.dot(V.of(1, 0, 0)) * e > 0) {
                t = t.mul(-1);
            }
            ell(at.add(n, -0.020), grip.mul(0.044), n.mul(0.028), t.mul(0.032), m);
            for (int k = 0; k < 4; k++) {
                V c = at.add(grip, (k - 1.5) * 0.0215), knuckle = c.add(n, 0.030).add(t, -0.018);
                cap(c.add(n, -0.012).add(t, -0.030), knuckle, 0.0125, 0.0125, m);
                cap(knuckle, c.add(n, 0.024).add(t, 0.024), 0.0120, 0.0110, k % 2 == 0 ? m : shade);
            }
            cap(at.add(n, -0.024).add(t, 0.018).add(grip, 0.020), at.add(n, 0.010).add(t, 0.034).add(grip, 0.036), 0.0140, 0.0115, m);
            return;
        }
        V across = a.cross(V.of(1, 0, 0));
        across = across.len() < 0.1 ? V.of(0, 0, 1) : across.norm();
        V palm = a.cross(across).norm();
        if (palm.x * e > 0) {
            palm = palm.mul(-1);
        }
        ell(at, a.mul(0.040), across.mul(0.036), palm.mul(0.022), m);
        for (int k = 0; k < 4; k++) {
            V root = at.add(a, 0.028).add(across, (k - 1.5) * 0.0185);
            V bend = root.add(a, 0.026).add(palm, 0.008);
            cap(root, bend, 0.0115, 0.0110, m);
            cap(bend, bend.add(a, 0.016).add(palm, 0.018), 0.0108, 0.0095, k % 2 == 0 ? m : shade);
        }
        cap(at.add(across, 0.030).add(a, -0.008), at.add(across, 0.042).add(a, 0.026).add(palm, 0.014), 0.0135, 0.0105, m);
    }

    /** An oar from the hand through its lock, ending in a flat blade. */
    private void drawOar(V hand, V lock, V tip) {
        V grip = hand.add(lock.sub(hand).norm(), -0.08);
        cap(grip, tip, 0.022, 0.02, WOOD);
        V d = tip.sub(lock).norm();
        V across = d.cross(V.UP).norm();
        box(tip.add(d, -0.12), across.mul(0.012), V.UP.mul(0.07).add(across, 0.0), d.mul(0.16), WOOD_DARK);
    }

    /** At work in the fields, in the sun all day. */
    private static boolean inTheField(Item item) {
        // With a knife too: that is how he stoops to gather and to pick.
        return item == Item.HOE || item == Item.SCYTHE || item == Item.FLAIL || item == Item.KNIFE;
    }

    private static Mat hairOf(Body body, Item item, int variant) {
        switch (body) {
            case NEIGHBOUR:
                return item == Item.AXE ? HAIR_GREY : HAIR_FAIR;
            case MAID:
                return item == Item.AXE ? HAIR_RED : HAIR_FAIR;
            case MAN:
                return item == Item.CROOK || item == Item.ROD ? HAIR_GREY : item == Item.AXE ? HAIR_RED : HAIR_DARK;
            case WOMAN:
                return item == Item.CROOK ? HAIR_GREY : HAIR_DARK;
            default:
                return variant % 2 == 0 ? HAIR_DARK : HAIR_FAIR;
        }
    }

    /** A broad hat, its brim {@code wide}, plaited of straw or beaten of felt, with a band. */
    private void broadHat(V head, V up, V front, V side, double wide, Mat of, Mat band) {
        V at = head.add(up, 0.062).add(front, -0.014);
        ell(at, side.mul(wide), up.mul(0.015).add(front, 0.0), front.mul(wide * 0.95), of);
        for (int k = 0; k < 20; k++) {
            double a = k * Math.PI / 10, b = a + Math.PI / 10;
            // The brim dips and lifts a little as it goes round.
            cap(at.add(side, wide * Math.cos(a)).add(front, wide * 0.95 * Math.sin(a)).add(up, 0.008 * Math.cos(3 * a)),
                    at.add(side, wide * Math.cos(b)).add(front, wide * 0.95 * Math.sin(b)).add(up, 0.008 * Math.cos(3 * b)), 0.009, 0.009, of.shade(0.84));
        }
        ell(at.add(up, 0.030), side.mul(0.112), up.mul(0.078), front.mul(0.112), of);
        ell(at.add(up, 0.022), side.mul(0.117), up.mul(0.016), front.mul(0.117), band);
    }

    /** A hood with a cape to it and a point hanging behind; the face is left open. */
    private void hood(V head, V neck, V up, V front, V side, Mat of) {
        ell(head.add(front, -0.030).add(up, 0.004), side.mul(0.122), up.mul(0.130), front.mul(0.108), of);
        for (int e = -1; e <= 1; e += 2) {
            cap(head.add(front, 0.056).add(up, 0.104), head.add(front, 0.060).add(side, 0.100 * e).add(up, 0.020), 0.024, 0.024, of.shade(1.10));
            cap(head.add(front, 0.060).add(side, 0.100 * e).add(up, 0.020), head.add(front, 0.066).add(side, 0.052 * e).add(up, -0.110), 0.024, 0.024, of.shade(1.10));
        }
        V tip = head.add(front, -0.115).add(up, 0.055);
        cap(tip, tip.add(front, -0.080).add(up, -0.090), 0.046, 0.026, of);
        cap(tip.add(front, -0.080).add(up, -0.090), tip.add(front, -0.072).add(up, -0.210), 0.026, 0.012, of);
        ell(neck.add(up, -0.055), side.mul(0.205), up.mul(0.075), front.mul(0.145), of);
        // Cut in points along the edge.
        for (int k = 0; k < 14; k++) {
            double a = k * Math.PI / 7;
            V at = neck.add(up, -0.075).add(side, 0.198 * Math.cos(a)).add(front, 0.140 * Math.sin(a));
            cap(at, at.add(up, -0.038).add(side, 0.012 * Math.cos(a)), 0.024, 0.006, of.shade(0.88));
        }
    }

    /** A scarf over the hair, rolled at the brow and tied behind. */
    private void scarf(V head, V up, V front, V side, Mat of, Mat hair) {
        ell(head.add(up, 0.026).add(front, 0.012), side.mul(0.110), up.mul(0.086), front.mul(0.103), hair);
        ell(head.add(up, 0.026).add(front, -0.020), side.mul(0.120), up.mul(0.106), front.mul(0.114), of);
        for (int k = -4; k < 4; k++) {
            double a = k * 0.36, b = a + 0.36;
            cap(head.add(side, 0.120 * Math.sin(a)).add(up, 0.020 + 0.092 * Math.cos(a)).add(front, 0.048 * Math.cos(a)),
                    head.add(side, 0.120 * Math.sin(b)).add(up, 0.020 + 0.092 * Math.cos(b)).add(front, 0.048 * Math.cos(b)), 0.015, 0.015, of.shade(1.06));
        }
        V knot = head.add(front, -0.118).add(up, -0.045);
        ball(knot, 0.030, of);
        cap(knot, knot.add(up, -0.120).add(side, 0.030).add(front, -0.030), 0.028, 0.020, of);
        cap(knot, knot.add(up, -0.100).add(side, -0.034).add(front, -0.024), 0.026, 0.018, of.shade(0.90));
    }

    /** What his trade puts on a villager over his shirt; what he has in hand says which it is. */
    private void trade(Body body, Item item, Pose p, V pelvis, V neck, V head, V up, V front, V side) {
        boolean child = body == Body.BOY || body == Body.GIRL, woman = body.plain() == Body.WOMAN || body == Body.GIRL;
        boolean hunts = item == Item.BOW;
        // The linen of the shirt at the neck.
        ell(neck.add(up, -0.012), side.mul(0.068), up.mul(0.022), front.mul(0.070), SCARF);
        if (child) {
            return;
        }
        if (woman) {
            // Laced up the front, and a string of beads for the younger.
            for (int k = 0; k < 4; k++) {
                V at = pelvis.add(up, 0.155 + 0.034 * k).add(front, 0.137 - 0.002 * k);
                cap(at.add(side, -0.026), at.add(side, 0.026).add(up, 0.020), 0.0055, 0.0055, k % 2 == 0 ? LEATHER : FELT);
            }
            for (int k = -4; k <= 4 && body == Body.MAID; k++) {
                double a = k * 0.30;
                ball(neck.add(up, -0.020 - 0.050 * Math.cos(a)).add(side, 0.080 * Math.sin(a)).add(front, 0.088 * Math.cos(a * 0.7)), 0.0115, k % 2 == 0 ? FLOAT : GOLD);
            }
        }
        if (hunts) {
            hood(head, neck, up, front, side, GREEN);
            cap(pelvis.add(up, 0.02).add(side, -0.150).add(front, 0.06), pelvis.add(up, -0.16).add(side, -0.165).add(front, 0.05), 0.022, 0.014, LEATHER);
        } else if (item == Item.AXE && !woman) {
            // A jerkin of hide, open in front, belted over the tunic.
            for (int e = -1; e <= 1; e += 2) {
                ell(pelvis.add(up, 0.285).add(side, 0.092 * e).add(front, 0.002), side.mul(0.102), up.mul(0.215), front.mul(0.140), LEATHER);
                cap(pelvis.add(up, 0.44).add(side, 0.030 * e).add(front, 0.112), pelvis.add(up, 0.10).add(side, 0.028 * e).add(front, 0.138), 0.012, 0.012, CUFF);
            }
            ell(pelvis.add(up, 0.060), side.mul(0.180), up.mul(0.026), front.mul(0.142), BELT);
        } else if (item == Item.ROD || item == Item.HAMMER) {
            // An apron of waxed cloth or of hide, from the breast to the knee.
            Mat of = item == Item.ROD ? WAXED : LEATHER;
            ell(pelvis.add(up, 0.250).add(front, 0.045), side.mul(0.125), up.mul(0.150), front.mul(0.098), of);
            if (!p.kneesUp) {
                cap(pelvis.add(up, 0.03).add(front, 0.075), pelvis.add(V.of(0, -0.30, 0.02)).add(front, 0.100), 0.100, 0.112, of);
            }
            for (int e = -1; e <= 1; e += 2) {
                cap(pelvis.add(up, 0.375).add(front, 0.118).add(side, 0.062 * e), neck.add(up, -0.030).add(side, 0.072 * e).add(front, 0.030), 0.012, 0.012, of.shade(0.8));
            }
            ell(pelvis.add(up, 0.066), side.mul(0.172), up.mul(0.016), front.mul(0.142), of.shade(0.75));
        } else if (item == Item.CROOK) {
            // A sheepskin over his shoulders, pinned, and a bag at his side.
            ell(neck.add(up, -0.085), side.mul(0.225), up.mul(0.105), front.mul(0.165), SHEEPSKIN);
            ell(pelvis.add(up, 0.27).add(front, -0.075), side.mul(0.185), up.mul(0.190), front.mul(0.085), SHEEPSKIN);
            ball(neck.add(up, -0.055).add(front, 0.150), 0.020, IRON);
            ell(pelvis.add(up, -0.06).add(side, 0.190).add(front, 0.020), side.mul(0.042), up.mul(0.080), front.mul(0.080), LEATHER);
            ell(pelvis.add(up, -0.030).add(side, 0.204).add(front, 0.022), side.mul(0.036), up.mul(0.050), front.mul(0.078), CUFF);
            cap(pelvis.add(up, 0.01).add(side, 0.188).add(front, 0.055), pelvis.add(up, 0.40).add(side, 0.03).add(front, 0.150), 0.012, 0.012, LEATHER);
        } else if (!woman && (item == Item.SPEAR || item == Item.SWORD)) {
            // Called to arms: a padded coat over what he had on, and a studded belt.
            ell(pelvis.add(up, 0.285), side.mul(0.200), up.mul(0.225), front.mul(0.142), GAMBESON);
            ell(pelvis.add(up, 0.060), side.mul(0.182), up.mul(0.028), front.mul(0.143), BELT);
            for (int k = -3; k <= 3; k++) {
                double a = k * 0.42;
                ball(pelvis.add(up, 0.062).add(side, 0.180 * Math.sin(a)).add(front, 0.143 * Math.cos(a)), 0.009, STEEL);
            }
        } else if (!woman) {
            // A patch on the skirt of the tunic, and its stitches.
            V at = pelvis.add(V.of(0, -0.115, 0)).add(side, body == Body.MAN ? 0.075 : -0.070).add(front, 0.156);
            ell(at, side.mul(0.036), up.mul(0.038), front.mul(0.016), body == Body.MAN ? SACK : FELT);
            for (int e = -1; e <= 1; e += 2) {
                cap(at.add(side, 0.036 * e).add(up, 0.016), at.add(side, 0.045 * e).add(up, 0.016), 0.005, 0.005, STRING);
                cap(at.add(side, 0.036 * e).add(up, -0.016), at.add(side, 0.045 * e).add(up, -0.016), 0.005, 0.005, STRING);
            }
            if (inTheField(item)) {
                // A cloth round the neck against the sweat.
                ell(neck.add(up, -0.020), side.mul(0.092), up.mul(0.030), front.mul(0.090), body == Body.MAN ? FLOAT.shade(0.80) : SCARF.shade(0.85));
                ball(neck.add(up, -0.045).add(front, 0.092), 0.020, body == Body.MAN ? FLOAT.shade(0.80) : SCARF.shade(0.85));
            }
        }
    }

    private void headwear(Body body, Item item, Mat hair, V head, V up, V front, V side) {
        switch (body) {
            case WOMAN:
                scarf(head, up, front, side, item == Item.CROOK ? FELT.shade(1.25) : item == Item.AXE ? SACK : SCARF, hair);
                if (inTheField(item)) {
                    broadHat(head.add(up, 0.022), up, front, side, 0.180, STRAW, TUNIC_DARK);
                }
                break;
            case MAID: {
                // Bareheaded: parted in the middle, and a plait over each shoulder tied with a ribbon.
                ell(head.add(up, 0.030).add(front, -0.022), side.mul(0.116), up.mul(0.096), front.mul(0.112), hair);
                cap(head.add(up, 0.125).add(front, 0.030), head.add(up, 0.110).add(front, -0.090), 0.006, 0.006, SKIN.shade(0.88));
                for (int e = -1; e <= 1; e += 2) {
                    ell(head.add(side, 0.070 * e).add(up, 0.048).add(front, 0.040), side.mul(0.052), up.mul(0.050), front.mul(0.052), hair);
                    V a = head.add(side, 0.104 * e).add(up, -0.050).add(front, -0.020), b = a.add(up, -0.250).add(front, 0.115).add(side, -0.010 * e);
                    for (int k = 0; k <= 9; k++) {
                        ball(a.lerp(b, k / 9.0).add(side, 0.008 * (k % 2 == 0 ? 1 : -1)), 0.029 - 0.0010 * k, k % 2 == 0 ? hair : hair.shade(0.88));
                    }
                    ball(b.add(up, -0.018), 0.019, RIBBON);
                    cap(b.add(up, -0.030), b.add(up, -0.070), 0.018, 0.008, hair);
                }
                if (inTheField(item)) {
                    broadHat(head.add(up, 0.016), up, front, side, 0.172, STRAW, RIBBON);
                } else {
                    // A ribbon round her head.
                    ell(head.add(up, 0.056).add(front, -0.016), side.mul(0.1185), up.mul(0.011), front.mul(0.1170), RIBBON);
                }
                break;
            }
            case SOLDIER:
            case CLOAKED:
                // Kettle hat: dome and a wide brim.
                ell(head.add(up.mul(0.040)), side.mul(0.122), up.mul(0.105), front.mul(0.122), IRON);
                ell(head.add(up.mul(0.042)), side.mul(0.170), up.mul(0.016), front.mul(0.158), IRON);
                // A band round the dome, riveted; a ridge over it from front to back; a turned edge.
                ell(head.add(up.mul(0.062)), side.mul(0.126), up.mul(0.013), front.mul(0.126), IRON_DARK);
                for (int k = 0; k < 12; k++) {
                    double a = k * Math.PI / 6;
                    ball(head.add(up, 0.063).add(side, 0.126 * Math.cos(a)).add(front, 0.126 * Math.sin(a)), 0.0085, STEEL);
                }
                for (int k = 0; k < 24; k++) {
                    double a = k * Math.PI / 12, b = a + Math.PI / 12;
                    cap(head.add(up, 0.040).add(side, 0.168 * Math.cos(a)).add(front, 0.156 * Math.sin(a)),
                            head.add(up, 0.040).add(side, 0.168 * Math.cos(b)).add(front, 0.156 * Math.sin(b)), 0.0075, 0.0075, STEEL);
                }
                for (int k = -4; k < 4; k++) {
                    double a = k * 0.34, b = a + 0.34;
                    cap(head.add(up, 0.040 + 0.106 * Math.cos(a)).add(front, 0.123 * Math.sin(a)),
                            head.add(up, 0.040 + 0.106 * Math.cos(b)).add(front, 0.123 * Math.sin(b)), 0.009, 0.009, STEEL);
                }
                // The strap under his chin.
                for (int e = -1; e <= 1; e += 2) {
                    cap(head.add(side, 0.104 * e).add(up, 0.010).add(front, 0.030), head.add(side, 0.050 * e).add(up, -0.108).add(front, 0.052), 0.007, 0.007, LEATHER);
                }
                break;
            case CAPTAIN: {
                ell(head.add(up.mul(0.04)), side.mul(0.122), up.mul(0.104), front.mul(0.122), POLISHED);
                ell(head.add(up.mul(0.022)), side.mul(0.127), up.mul(0.017), front.mul(0.127), GOLD);
                // The band is a crown: points all round it, and a stone in every other one.
                for (int k = 0; k < 10; k++) {
                    double a = k * Math.PI / 5 + Math.PI / 2;
                    V at = head.add(up, 0.030).add(side, 0.125 * Math.cos(a)).add(front, 0.125 * Math.sin(a));
                    cap(at, at.add(up, 0.048), 0.013, 0.004, GOLD);
                    if (k % 2 == 0) {
                        ball(at.add(up, -0.006).add(side, 0.012 * Math.cos(a)).add(front, 0.012 * Math.sin(a)), 0.008, Mat.of(k % 4 == 0 ? 0xA01820 : 0x2040A0).shine(0.9));
                    }
                }
                // Cheek pieces.
                for (int e = -1; e <= 1; e += 2) {
                    ell(head.add(side, 0.098 * e).add(up, -0.050).add(front, 0.030), side.mul(0.016), up.mul(0.060), front.mul(0.042), POLISHED);
                }
                // Nasal guard down over the nose.
                cap(head.add(up.mul(0.05)).add(front, 0.118), head.add(up.mul(-0.03)).add(front, 0.122),
                        0.014, 0.011, STEEL);
                // Crest plume in the band's colour, the one thing that finds
                // the commander in a crowd.
                V base = head.add(up.mul(0.13));
                cap(base, base.add(up.mul(0.10)).add(front, -0.16), 0.05, 0.035, PLUME);
                cap(base.add(front, -0.05), base.add(up.mul(0.04)).add(front, -0.26), 0.04, 0.02, PLUME);
                break;
            }
            case BOY:
                ell(head.add(up.mul(0.045)).add(front, -0.028), side.mul(0.145), up.mul(0.112), front.mul(0.143), HAIR_FAIR);
                // A mop of it over the brow.
                for (int k = -3; k <= 3; k++) {
                    V at = head.add(up, 0.110).add(side, 0.036 * k).add(front, 0.085 - 0.006 * k * k);
                    cap(at, at.add(up, -0.046).add(front, 0.024).add(side, 0.010), 0.024, 0.009, HAIR_FAIR.shade(k % 2 == 0 ? 1.1 : 0.92));
                }
                break;
            case GIRL: {
                // Bareheaded, two plaits down her back.
                ell(head.add(up.mul(0.045)).add(front, -0.030), side.mul(0.146), up.mul(0.112), front.mul(0.144), HAIR_DARK);
                for (int e = -1; e <= 1; e += 2) {
                    V root = head.add(side, 0.105 * e).add(front, -0.09).add(up, -0.05);
                    cap(root, root.add(up.mul(-0.24)).add(side, 0.03 * e).add(front, -0.03), 0.036, 0.024, HAIR_DARK);
                    ball(root.add(up.mul(-0.26)).add(side, 0.03 * e).add(front, -0.03), 0.028, SCARF);
                }
                break;
            }
            case MAN:
            case NEIGHBOUR:
            default:
                if (item == Item.BOW) {
                    // Under his hood; see trade.
                    break;
                }
                // Cut round at the ears.
                ell(head.add(up.mul(0.030)).add(front, -0.026), side.mul(0.115), up.mul(0.092), front.mul(0.112), hair);
                ell(head.add(up.mul(-0.030)).add(front, -0.052), side.mul(0.108), up.mul(0.060), front.mul(0.076), hair);
                for (int k = -3; k <= 3; k++) {
                    V at = head.add(up, 0.092).add(side, 0.027 * k).add(front, 0.070 - 0.004 * k * k);
                    cap(at, at.add(up, -0.028).add(front, 0.018), 0.020, 0.009, hair.shade(k % 2 == 0 ? 1.12 : 0.92));
                }
                if (item == Item.CROOK) {
                    broadHat(head.add(up, 0.016), up, front, side, 0.195, FELT, LEATHER);
                } else if (item == Item.HAMMER) {
                    // A band against the sweat.
                    ell(head.add(up, 0.046).add(front, -0.010), side.mul(0.1165), up.mul(0.015), front.mul(0.1165), SCARF.shade(0.85));
                } else if (item == Item.ROD || item == Item.AXE) {
                    // A knitted cap, turned up at the edge.
                    Mat of = item == Item.ROD ? FLOAT.shade(0.72).as(Mat.Grain.WOVEN) : FELT.shade(1.15);
                    ell(head.add(up, 0.068).add(front, -0.020), side.mul(0.116), up.mul(0.082), front.mul(0.114), of);
                    ell(head.add(up, 0.050).add(front, -0.018), side.mul(0.123), up.mul(0.022), front.mul(0.121), of.shade(1.22));
                    ball(head.add(up, 0.150).add(front, -0.045), 0.022, of);
                } else if (item == Item.SPEAR || item == Item.SWORD) {
                    // A cap of boiled leather bound with iron.
                    ell(head.add(up, 0.046).add(front, -0.006), side.mul(0.122), up.mul(0.100), front.mul(0.122), LEATHER);
                    ell(head.add(up, 0.036).add(front, -0.006), side.mul(0.126), up.mul(0.014), front.mul(0.126), IRON);
                    for (int k = -4; k < 4; k++) {
                        double a = k * 0.34, b = a + 0.34;
                        cap(head.add(up, 0.046 + 0.101 * Math.cos(a)).add(front, -0.006 + 0.122 * Math.sin(a)),
                                head.add(up, 0.046 + 0.101 * Math.cos(b)).add(front, -0.006 + 0.122 * Math.sin(b)), 0.011, 0.011, IRON);
                    }
                } else if (inTheField(item) && body == Body.MAN) {
                    broadHat(head.add(up, 0.016), up, front, side, 0.190, STRAW, TUNIC_DARK);
                } else if (body == Body.NEIGHBOUR) {
                    // A linen coif, its strings undone.
                    ell(head.add(up, 0.040).add(front, -0.022), side.mul(0.121), up.mul(0.098), front.mul(0.116), SCARF);
                    for (int e = -1; e <= 1; e += 2) {
                        ell(head.add(side, 0.104 * e).add(up, -0.010).add(front, -0.006), side.mul(0.018), up.mul(0.052), front.mul(0.052), SCARF);
                        cap(head.add(side, 0.108 * e).add(up, -0.055).add(front, 0.014), head.add(side, 0.098 * e).add(up, -0.150).add(front, 0.050), 0.007, 0.005, SCARF);
                    }
                }
                break;
        }
    }

    private void drawItem(Item item, Pose p, V handL, V handR) {
        if (item == Item.NONE || p.itemDir == null) {
            return;
        }
        V b = p.itemBase;
        V d = p.itemDir;
        V u = p.itemUp == null ? V.of(0, 1, 0) : p.itemUp;
        V sd = d.cross(u).norm();
        u = sd.cross(d).norm();
        switch (item) {
            case HOE: {
                V tip = b.add(d, 1.15);
                cap(b, tip, 0.021, 0.019, WOOD);
                // A socket on the shaft, and the blade forged broad and a little hollow, bright where it bites.
                cap(tip.add(d, -0.060), tip.add(d, 0.010), 0.028, 0.030, IRON_DARK);
                box(tip.add(u, -0.050), sd.mul(0.046), u.mul(0.036), d.mul(0.012), IRON);
                box(tip.add(u, -0.105).add(d, -0.006), sd.mul(0.076), u.mul(0.032), d.mul(0.010), IRON);
                box(tip.add(u, -0.142).add(d, -0.012), sd.mul(0.080), u.mul(0.009), d.mul(0.006), STEEL);
                break;
            }
            case AXE: {
                V tip = b.add(d, 0.78);
                cap(b, tip, 0.022, 0.024, WOOD);
                V head = tip.add(d, -0.04);
                box(head, sd.mul(0.026), u.mul(0.040), d.mul(0.040), IRON_DARK);
                box(head.add(u, 0.05), sd.mul(0.013), u.mul(0.075), d.mul(0.034), IRON);
                // Bearded: the edge runs down toward the hand.
                V hi = head.add(u, 0.148).add(d, 0.062), lo = head.add(u, 0.142).add(d, -0.098), in = head.add(u, 0.070);
                for (int e = -1; e <= 1; e += 2) {
                    V z = sd.mul(0.012 * e);
                    tri(in.add(d, 0.034).add(z), hi, in.add(d, -0.040).add(z), IRON);
                    tri(in.add(d, -0.040).add(z), hi, lo, IRON);
                }
                cap(hi, head.add(u, 0.158).add(d, -0.020), 0.007, 0.007, STEEL);
                cap(head.add(u, 0.158).add(d, -0.020), lo, 0.007, 0.006, STEEL);
                ball(tip.add(d, 0.004), 0.018, PALE);
                break;
            }
            case ROD: {
                V tip = b.add(d, 1.9);
                cap(b, tip, 0.024, 0.008, WOOD);
                if (p.caught) {
                    // The catch hangs from the line, bent and silver.
                    V fish = V.of(tip.x, Math.max(0.12, tip.y - p.line), tip.z);
                    cap(tip, fish, 0.006, 0.006, STRING);
                    ell(fish.add(V.of(0, -0.10, 0)), V.of(0.035, 0, 0), V.of(0, 0.12, 0),
                            V.of(0, 0, 0.05), FISH);
                    cap(fish.add(V.of(0, -0.22, 0)), fish.add(V.of(0, -0.28, 0.05)), 0.03, 0.01, FISH);
                } else if (p.reeled) {
                    // Wound along it, with the float hooked in by the grip.
                    cap(b.add(d, 0.45).add(u, -0.02), tip, 0.006, 0.004, STRING);
                    ball(b.add(d, 0.50).add(u, -0.035), 0.030, FLOAT);
                } else {
                    V water = V.of(tip.x, 0.0, tip.z + 0.25);
                    cap(tip, water, 0.006, 0.006, STRING);
                    if (p.bobber) {
                        ball(water.add(V.of(0, 0.04, 0)), 0.05, FLOAT);
                        ball(water.add(V.of(0, 0.09, 0)), 0.028, SCARF);
                    }
                }
                break;
            }
            case KNIFE: {
                // Drawn a size larger than life, or at the game's scale it
                // would be a pixel.
                cap(b.add(d, -0.03), b.add(d, 0.10), 0.022, 0.022, LEATHER);
                V b0 = b.add(d, 0.10), b1 = b.add(d, 0.38);
                V w = sd.mul(0.034);
                tri(b0.add(w), b0.add(w, -1), b1.add(w, -0.3), STEEL);
                tri(b0.add(w), b1.add(w, -0.3), b1.add(d, 0.04), STEEL);
                break;
            }
            case SCYTHE: {
                // The shaft reaches from his elbow to the ground, whatever its slope.
                double len = d.y > 0.3 ? 1.32 : Math.min(1.7, Math.max(0.6, (b.y - 0.06) / Math.max(0.2, -d.y)));
                V heel = b.add(d, len);
                cap(b, heel, 0.024, 0.022, WOOD);
                V left = b.add(d, 0.16), right = b.add(d, 0.58);
                cap(left, left.add(V.of(0, 0.07, 0.07)), 0.018, 0.016, WOOD_DARK);
                cap(right, right.add(V.of(0, 0.07, 0.07)), 0.018, 0.016, WOOD_DARK);
                if (d.y > 0.3) {
                    // The whetstone.
                    ball(handR.add(V.of(0, 0.05, 0.02)), 0.03, IRON);
                }
                V blade = p.itemUp, back = V.of(-blade.z, 0, blade.x);
                if (back.z * heel.z + back.x * heel.x > 0) {
                    back = back.mul(-1);
                }
                V prev = heel;
                for (int i = 1; i <= 6; i++) {
                    double q = i / 6.0;
                    V next = heel.add(blade, 0.66 * q).add(back, 0.17 * q * q);
                    cap(prev, next, 0.034 * (1 - 0.75 * (i - 1) / 6.0), 0.034 * (1 - 0.75 * q), STEEL);
                    prev = next;
                }
                break;
            }
            case FLAIL: {
                V tip = b.add(d, 0.98);
                cap(b, tip, 0.022, 0.020, WOOD);
                V loose = p.swingle == null ? V.of(0, -1, 0) : p.swingle;
                V from = tip.add(loose, 0.07);
                cap(tip, from, 0.010, 0.010, LEATHER);
                V to = from.add(loose, 0.48);
                cap(V.of(from.x, Math.max(0.035, from.y), from.z), V.of(to.x, Math.max(0.035, to.y), to.z),
                        0.032, 0.034, WOOD_DARK);
                break;
            }
            case HAMMER: {
                V head = b.add(d, 0.34);
                cap(b.add(d, -0.05), head, 0.020, 0.020, WOOD);
                box(head, sd.mul(0.040), u.mul(0.085), d.mul(0.040), IRON);
                // The tongs, and the piece on the anvil, straight from the fire.
                V jaw = V.of(0.06, 0.52, 0.45);
                cap(handL.add(V.of(0.05, 0.05, -0.08)), jaw, 0.014, 0.014, IRON);
                cap(jaw, V.of(-0.13, 0.52, 0.52), 0.026, 0.020, HOT);
                break;
            }
            case CROOK: {
                // The hook is steamed round: up over the end of the staff and back on itself.
                V tip = b.add(d, 1.55), last = tip;
                cap(b, tip, 0.022, 0.019, WOOD);
                for (int i = 1; i <= 7; i++) {
                    double a = Math.toRadians(210) * i / 7;
                    V next = tip.add(d, 0.105 * Math.sin(a)).add(u, 0.105 * (1 - Math.cos(a)));
                    cap(last, next, 0.019, i == 7 ? 0.013 : 0.018, WOOD_DARK);
                    last = next;
                }
                break;
            }
            case SPEAR: {
                V tip = b.add(d, 1.95);
                cap(b, tip, 0.021, 0.019, WOOD);
                cap(b, b.add(d, 0.06), 0.023, 0.023, IRON);
                // A binding where he holds it, a socket with two lugs, and a leaf of steel ridged down the middle.
                for (int k = 0; k < 4; k++) {
                    cap(b.add(d, 0.80 + 0.07 * k), b.add(d, 0.82 + 0.07 * k), 0.0235, 0.0235, LEATHER);
                }
                cap(tip.add(d, -0.12), tip, 0.024, 0.027, IRON);
                cap(tip.add(d, -0.030).add(sd, -0.055), tip.add(d, -0.030).add(sd, 0.055), 0.010, 0.010, IRON);
                V wide = tip.add(d, 0.075), end = tip.add(d, 0.26), edge = sd.mul(0.044), ridge = u.mul(0.013);
                for (int e = -1; e <= 1; e += 2) {
                    V z = ridge.mul(e);
                    tri(tip.add(z), wide.add(edge), wide.add(z), STEEL);
                    tri(tip.add(z), wide.add(edge, -1), wide.add(z), POLISHED);
                    tri(wide.add(z), wide.add(edge), end, STEEL);
                    tri(wide.add(z), wide.add(edge, -1), end, POLISHED);
                }
                cap(tip, end.add(d, -0.05), 0.011, 0.004, FULLER);
                break;
            }
            case SWORD: {
                cap(b.add(d, -0.07), b.add(d, 0.08), 0.022, 0.022, LEATHER);
                ball(b.add(d, -0.085), 0.03, GOLD);
                for (int k = 0; k < 4; k++) {
                    cap(b.add(d, -0.055 + 0.036 * k), b.add(d, -0.045 + 0.036 * k), 0.0245, 0.0245, CUFF);
                }
                cap(b.add(d, 0.09).add(sd, -0.10), b.add(d, 0.09).add(sd, 0.10), 0.014, 0.014, IRON);
                ball(b.add(d, 0.095).add(sd, -0.105), 0.019, GOLD);
                ball(b.add(d, 0.095).add(sd, 0.105), 0.019, GOLD);
                // The groove down the blade, on either face of it.
                cap(b.add(d, 0.11).add(u, 0.002), b.add(d, 0.56).add(u, 0.002), 0.0085, 0.0050, FULLER);
                cap(b.add(d, 0.11).add(u, -0.002), b.add(d, 0.56).add(u, -0.002), 0.0085, 0.0050, FULLER);
                V b0 = b.add(d, 0.10);
                V b1 = b.add(d, 0.74);
                V w = sd.mul(0.034);
                tri(b0.add(w), b0.add(w, -1), b1.add(w, -1), STEEL);
                tri(b0.add(w), b1.add(w, -1), b1.add(w), STEEL);
                tri(b1.add(w), b1.add(w, -1), b1.add(d, 0.09), STEEL);
                break;
            }
            case BOW: {
                // A recurve in the plane of up and forward, grip in the hand.
                V prev = null;
                for (int i = 0; i <= 10; i++) {
                    double k = -1 + i / 5.0;
                    V pt = b.add(u, 0.58 * k).add(d, -0.10 * (1 - k * k) + 0.03 * k * k * k * k);
                    if (prev != null) {
                        cap(prev, pt, 0.020 - 0.008 * Math.abs(k), 0.020 - 0.008 * Math.abs(k), WOOD_DARK);
                    }
                    prev = pt;
                }
                // Bound at the grip, and tipped with horn.
                cap(b.add(u, -0.055).add(d, -0.099), b.add(u, 0.055).add(d, -0.099), 0.0245, 0.0245, LEATHER);
                for (int e = -1; e <= 1; e += 2) {
                    cap(b.add(u, 0.545 * e).add(d, 0.015), b.add(u, 0.600 * e).add(d, 0.050), 0.014, 0.008, PALE);
                    cap(b.add(u, 0.300 * e).add(d, -0.070), b.add(u, 0.325 * e).add(d, -0.066), 0.0195, 0.0190, SCARF);
                }
                V top = b.add(u, 0.58).add(d, 0.03);
                V low = b.add(u, -0.58).add(d, 0.03);
                if (p.drawn) {
                    cap(top, handR, 0.004, 0.004, STRING);
                    cap(low, handR, 0.004, 0.004, STRING);
                } else {
                    cap(top, low, 0.004, 0.004, STRING);
                }
                if (p.arrow) {
                    V tail = p.drawn ? handR : b.add(d, -0.1);
                    V aim = b.sub(tail).norm();
                    cap(tail, b.add(aim, 0.16), 0.010, 0.010, WOOD);
                    cap(b.add(aim, 0.16), b.add(aim, 0.24), 0.02, 0.002, STEEL);
                    for (int k = 0; k < 3; k++) {
                        V fin = aim.cross(u).norm().mul(Math.cos(k * 2.09)).add(u, Math.sin(k * 2.09)).mul(0.020);
                        tri(tail.add(aim, 0.02).add(fin), tail.add(aim, 0.10), tail.add(aim, 0.02), FLETCH);
                    }
                }
                break;
            }
            default:
                break;
        }
    }

    private void drawLoad(Pose p, V up, V front, V side, V head) {
        switch (p.load) {
            case SACK: {
                V c = V.of(-0.13, 1.56, -0.02);
                ell(c, V.of(0.16, 0, 0), V.of(0, 0.12, 0), V.of(0, 0, 0.19), SACK);
                ball(c.add(V.of(0.0, 0.10, 0.16)), 0.04, SACK.shade(0.8));
                // Gathered at the neck and tied; a seam down it, and it sags over the shoulder.
                ell(c.add(V.of(0.02, -0.055, 0.02)), V.of(0.15, 0, 0), V.of(0, 0.085, 0), V.of(0, 0, 0.16), SACK.shade(0.94));
                cap(c.add(V.of(0.0, 0.085, 0.135)), c.add(V.of(0.0, 0.100, 0.150)), 0.046, 0.040, LEATHER);
                for (int k = 0; k < 5; k++) {
                    double a = k * 1.256;
                    cap(c.add(V.of(0, 0.112, 0.172)), c.add(V.of(0.040 * Math.cos(a), 0.140 + 0.026 * Math.sin(a), 0.205)), 0.022, 0.012, SACK.shade(k % 2 == 0 ? 1.05 : 0.85));
                }
                for (int k = -3; k <= 3; k++) {
                    double a = k * 0.36;
                    cap(c.add(V.of(-0.012, 0.121 * Math.cos(a), 0.191 * Math.sin(a))), c.add(V.of(0.012, 0.121 * Math.cos(a), 0.191 * Math.sin(a) + 0.008)), 0.006, 0.006, LEATHER);
                }
                break;
            }
            case LOG: {
                V a = V.of(-0.17, 1.52, -0.55);
                V b = V.of(-0.16, 1.55, 0.42);
                cap(a, b, 0.075, 0.07, BARK);
                ball(b.add(V.of(0, 0, 0.03)), 0.06, Mat.of(0xD0A86C));
                // The rings at the sawn end, the stubs of boughs, a tongue of torn bark.
                for (int k = 0; k < 2; k++) {
                    double q = 0.022 + 0.020 * k;
                    for (int j = 0; j < 10; j++) {
                        double a0 = j * Math.PI / 5, a1 = a0 + Math.PI / 5;
                        cap(b.add(V.of(q * Math.cos(a0), q * Math.sin(a0), 0.091 - 0.010 * k)), b.add(V.of(q * Math.cos(a1), q * Math.sin(a1), 0.091 - 0.010 * k)), 0.004, 0.004, WOOD_DARK);
                    }
                }
                cap(a.lerp(b, 0.30).add(V.of(-0.03, 0.05, 0)), a.lerp(b, 0.36).add(V.of(-0.06, 0.12, 0)), 0.024, 0.018, BARK);
                ball(a.lerp(b, 0.36).add(V.of(-0.062, 0.128, 0.002)), 0.015, Mat.of(0xD0A86C));
                cap(a.lerp(b, 0.66).add(V.of(0.04, 0.04, 0)), a.lerp(b, 0.71).add(V.of(0.10, 0.08, 0)), 0.020, 0.014, BARK);
                break;
            }
            case BASKET:
            case DAIRY: {
                V c = V.of(0, 0.88, 0.34);
                ell(c, V.of(0.17, 0, 0), V.of(0, 0.09, 0), V.of(0, 0, 0.13), WITHY);
                ell(c.add(V.of(0, 0.07, 0)), V.of(0.13, 0, 0), V.of(0, 0.03, 0), V.of(0, 0, 0.09), WOOD_DARK);
                // A plaited rim, a handle at either end, and the catch heaped in it.
                for (int k = 0; k < 18; k++) {
                    double a0 = k * Math.PI / 9, a1 = a0 + Math.PI / 9;
                    cap(c.add(V.of(0.158 * Math.cos(a0), 0.052, 0.120 * Math.sin(a0))), c.add(V.of(0.158 * Math.cos(a1), 0.052, 0.120 * Math.sin(a1))), 0.016, 0.016, k % 2 == 0 ? WITHY : WOOD_DARK);
                }
                for (int e = -1; e <= 1; e += 2) {
                    cap(c.add(V.of(0.160 * e, 0.060, -0.040)), c.add(V.of(0.178 * e, 0.105, 0)), 0.012, 0.012, WOOD_DARK);
                    cap(c.add(V.of(0.178 * e, 0.105, 0)), c.add(V.of(0.160 * e, 0.060, 0.040)), 0.012, 0.012, WOOD_DARK);
                }
                if (p.load == Load.DAIRY) {
                    for (int k = 0; k < 3; k++) {
                        V at = c.add(V.of(-0.080 + 0.062 * k, 0.085 + 0.016 * (k & 1), 0.024 - 0.050 * (k & 1)));
                        cap(at.add(V.of(0, -0.012, 0)), at.add(V.of(0, 0.012, 0)), 0.044, 0.044, Mat.of(0xE0BC62));
                        ell(at.add(V.of(0, 0.050, 0)), V.of(0.036, 0, 0), V.of(0, 0.008, 0), V.of(0, 0, 0.036), Mat.of(0xF0D890));
                    }
                    V jug = c.add(V.of(0.110, 0.070, 0.010));
                    cap(jug, jug.add(V.of(0, 0.060, 0)), 0.040, 0.028, Mat.of(0x9A5A38));
                    cap(jug.add(V.of(0, 0.080, 0)), jug.add(V.of(0, 0.095, 0)), 0.026, 0.030, SCARF);
                    break;
                }
                for (int k = 0; k < 6; k++) {
                    double z = -0.060 + 0.024 * k, lie = k % 2 == 0 ? 1 : -1;
                    V at = c.add(V.of(0.010 * lie, 0.088 + 0.008 * (k % 3), z));
                    ell(at, V.of(0.085, 0.006 * lie, 0.010), V.of(-0.002, 0.024, 0), V.of(-0.002, 0, 0.018), k == 3 ? FISH.shade(0.80) : FISH);
                    tri(at.add(V.of(-0.078 * lie, 0, 0)), at.add(V.of(-0.118 * lie, 0.026, 0)), at.add(V.of(-0.118 * lie, -0.012, 0.012)), FISH);
                    ball(at.add(V.of(0.068 * lie, 0.012, 0.010)), 0.006, EYE);
                }
                break;
            }
            case CARCASS: {
                V c = V.of(0, 1.52, -0.08);
                ell(c, V.of(0.30, 0, 0), V.of(0, 0.13, 0), V.of(0, 0, 0.14), WOOL);
                ball(V.of(0.32, 1.46, -0.04), 0.06, Mat.of(0x3A3430));
                break;
            }
            default:
                break;
        }
    }
}
