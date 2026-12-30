package com.crownandblade.render.bake;

/**
 * The beasts, rigged like the people: a body on four two-bone legs.
 *
 * Model space: y up, facing +z, left +x. Adult proportions; lambs are the
 * same frames drawn smaller.
 */
public final class Animals {

    /** As with the figures: drawn in {@code frames}, timed in {@code cycle} ticks. */
    public enum Anim {
        WALK(20, 8),
        /** Head going down in the first four frames, feeding in a loop of the other eight. */
        GRAZE(24, 12),
        DEATH(20, 4),
        /** A gallop or a bound. */
        RUN(16, 8),
        /** Looking round: ahead to the left in the first four ticks, to the right in the rest. */
        IDLE(16, 8),
        /** From standing to lying. */
        DOWN(12, 6),
        /** Lying awake, a loop of four ticks, and in the other four the head going down to sleep. */
        LIE(16, 8),
        /** Shaking itself from the shoulders to the tail, four times over and back. */
        SHAKE(20, 8),
        /** What its kind does standing about, see {@link Habit}: getting to it in the first eight frames, and a loop of sixteen. */
        HABIT(24, 24);

        /** Most frames any animation has; the sheets' index stride. */
        public static final int MAX_FRAMES = 24;

        /** Pictures all round: twice as many for a beast on the move. */
        public int turns() {
            return this == WALK || this == RUN ? View.FINE : 8;
        }

        public final int frames;
        public final int cycle;

        Anim(int frames, int cycle) {
            this.frames = frames;
            this.cycle = cycle;
        }
    }

    /**
     * How far a stricken animal has gone over, 0..1: slowly at first, then
     * faster as its weight takes it, and one small rebound off the ground.
     */
    private static double topple(double t) {
        double k = t * 1.7;
        if (k < 1) {
            return k * k;
        }
        double b = (t - 1 / 1.7) / 0.25;
        return b < 1 ? 1 - 0.07 * Math.sin(Math.PI * b) : 1;
    }

    private static final Mat WOOL = Mat.paint((x, y, z, nx, ny, nz, out) -> {
        double curl = 0.5 + 0.5 * Math.sin(x * 61 + Math.sin(y * 47) * 2) * Math.sin(z * 57 + Math.sin(x * 39) * 2);
        double k = 0.86 + 0.16 * curl;
        out[0] = 0.93 * k;
        out[1] = 0.90 * k;
        out[2] = 0.83 * k;
    }).as(Mat.Grain.FLEECE);
    private static final Mat FACE = Mat.of(0x453C36).as(Mat.Grain.COAT);
    private static final Mat LEG = Mat.of(0x3A322C).as(Mat.Grain.COAT);
    private static final Mat EAR = Mat.of(0x4A4038);

    private Animals() {
    }

    // ------------------------------------------------------------- carriage

    private static final int WALKING = 0, TROTTING = 1;

    /** Pawing the ground; nibbling at an itch on the flank; bowing in a stretch, with a yawn; sitting; sitting to scratch. */
    private enum Habit { PAW, FLANK, STRETCH, SIT, SCRATCH }

    /** The build of a kind of beast: how it stands, steps, feeds and lies. */
    private static final class Build {
        /** Height of the body standing and lying; how far it drops dead, and how far over. */
        double stand, lie, drop, over;
        /** Where the legs join, fore pair and hind pair: half the width between them, and along the body. */
        double foreX, foreZ, hindX, hindZ;
        /** Half a step, share of the cycle a foot is down, and how high it is picked up. */
        double step, down, lift;
        double leap, leapDown, leapLift, bounce, rock;
        int gait = WALKING;
        /** Bend of the knee and of the hock, forward positive. */
        double knee, hock;
        /** Lies on its elbows with its paws out, and goes down hind end first. */
        boolean paws;
        /** Nodding of the head to the step. */
        double nod;
        /** Neck and head carried, from the height of the body; feeding and asleep, from the ground. */
        V neck, carry, feed, sleep;
        V look, feedLook, sleepLook;
        Habit habit = Habit.PAW;
        /** How far its body rolls when it shakes itself, in radians; and where its head comes to at its flank, from the height of the body. */
        double shake = 0.12;
        V flank;
    }

    /** How one frame of a beast is held; body parts go through {@link #w}, legs through {@link #g}. */
    private static final class Pose {
        final V fwd, left;
        final Build b;
        double by, pitch, fall;
        /** Drawn out at the leap, gathered under it: a factor on the body's length. */
        double stretch = 1;
        /** The tail's swing to the side, -1..1, and how far it streams out behind, 0..1. */
        double wag, stream;
        /** The left ear's twitch. */
        double flick;
        /** Body rolled about its length, a little later the further back; the ears flung to one side; the mouth open, 0..1. */
        double roll, rollBack, fling, gape;
        /** The jaw from under the teeth: to the side, and down. */
        double jawX, jawY;
        final V[] hip = new V[4], joint = new V[4], foot = new V[4];
        V neck, head, look, side, crown;

        Pose(Build b, int direction) {
            this.b = b;
            fwd = View.facing(direction);
            left = V.UP.cross(fwd).norm();
        }

        /** Rocks a point with the body, nose up or down about its middle. */
        V rocked(V p) {
            double c = Math.cos(pitch), s = Math.sin(pitch);
            return V.of(p.x, (p.y - by) * c + p.z * s + by, p.z * c - (p.y - by) * s);
        }

        /** How far one ear is flung up: 1 the left, -1 the right. */
        double ear(int e) {
            return (e > 0 ? flick : 0) + Math.max(0, e * fling);
        }

        V rolled(V p, double z) {
            if (roll == 0 && rollBack == 0) {
                return p;
            }
            // From the shoulders, z about 0.3, to the rump at -0.4.
            double k = Math.max(0, Math.min(1, (0.3 - z) / 0.7)), a = roll + (rollBack - roll) * k;
            double c = Math.cos(a), s = Math.sin(a);
            return V.of(p.x * c - p.y * s, p.x * s + p.y * c, p.z);
        }

        V turned(V p) {
            double c = Math.cos(fall), s = Math.sin(fall);
            return V.of(p.x * c - p.y * s, p.x * s + p.y * c, p.z);
        }

        V g(V p) {
            V q = turned(p);
            double x = q.x, y = q.y;
            if (fall != 0) {
                y = Math.max(y, 0.02);
                x += b.over * Math.sin(fall);
            }
            return left.mul(x).add(V.UP, y).add(fwd, q.z);
        }

        V w(V p) {
            V axis = V.of(0, by + 0.08, 0);
            return g(rolled(rocked(p).sub(axis), p.z).add(axis));
        }

        /** A direction, or the axis of an ellipsoid. */
        V d(V p) {
            double c = Math.cos(pitch), s = Math.sin(pitch);
            V q = turned(rolled(V.of(p.x, p.y * c + p.z * s, p.z * c - p.y * s), 0));
            return left.mul(q.x).add(V.UP, q.y).add(fwd, q.z);
        }

        V d(double x, double y, double z) {
            return d(V.of(x, y, z));
        }

        /** A point on the head: to its left, above it, and out along the muzzle. */
        V onHead(double x, double y, double z) {
            return w(head.add(side, x).add(crown, y).add(look, z));
        }

        V headAxis(double x, double y, double z) {
            return d(side.mul(x).add(crown, y).add(look, z));
        }
    }

    private static double ease(double x) {
        double k = Math.max(0, Math.min(1, x));
        return k * k * (3 - 2 * k);
    }

    private static V swing(V p, double yaw) {
        double c = Math.cos(yaw), s = Math.sin(yaw);
        return V.of(p.x * c + p.z * s, p.y, p.z * c - p.x * s);
    }

    /** When in the cycle each foot comes down: left fore, right fore, left hind, right hind. */
    private static final double[][] FOOTFALL = {
        // A walk is four beats, hind foot then the fore on the same side.
        {0.25, 0.75, 0.00, 0.50},
        // A trot is two, the legs moving in diagonal pairs.
        {0.00, 0.50, 0.50, 0.00}};
    /** A gallop: the hind pair, then the fore pair, then nothing on the ground. */
    private static final double[] GALLOP = {0.44, 0.54, 0.00, 0.09};

    /** Model units covered in one cycle of the legs, so that a foot on the ground stays where it is. */
    private static double ground(Build b, boolean running) {
        return running ? 2 * b.leap / b.leapDown : 2 * b.step / b.down;
    }

    /** Kinds of beast, for {@link #ticks}. */
    public enum Beast { SHEEP, DEER, WOLF, DOG, MULE, HORSE }

    /** Ticks of the leg cycle to a unit of ground for a beast drawn at the given size. */
    public static float ticks(Beast kind, boolean running, float size) {
        Build b = kind == Beast.SHEEP ? SHEEP : kind == Beast.DEER ? DEER : kind == Beast.WOLF ? WOLF
                : kind == Beast.DOG ? DOG : kind == Beast.HORSE ? HORSE_BUILD : MULE_BUILD;
        return (float) (Anim.WALK.cycle / (ground(b, running) * size));
    }

    /** @param frame of the animation, or anywhere between two of them */
    private static Pose pose(Build b, Anim anim, double frame, int direction) {
        Pose p = new Pose(b, direction);
        double t = frame / anim.frames, tick = t * anim.cycle;
        double fore = 0, hind = 0;
        double step = 0, down = 1, lift = 0;
        double[] falls = FOOTFALL[b.gait];
        double low = 0, sleep = 0, yaw = 0;
        V nibble = V.ZERO;
        // How far into its habit, 0..1 and out again; the head's own roll; the foot at work, by its number.
        double on = 0, tilt = 0, round = 0;
        p.by = b.stand;
        switch (anim) {
            case WALK:
                step = b.step;
                down = b.down;
                lift = b.lift;
                // The body rises over each supporting leg, twice a cycle,
                // and rolls the tail from side to side.
                p.by += b.lift * 0.16 * Math.cos(4 * Math.PI * (t - 0.06));
                p.wag = 0.6 * Math.sin(2 * Math.PI * t);
                nibble = V.of(0, -b.nod * Math.cos(4 * Math.PI * (t - 0.32)), b.nod * 0.5 * Math.sin(4 * Math.PI * t));
                break;
            case RUN: {
                step = b.leap;
                down = b.leapDown;
                lift = b.leapLift;
                falls = GALLOP;
                p.by += b.bounce * (0.5 + 0.5 * Math.cos(2 * Math.PI * (t - 0.90)));
                p.pitch = b.rock * Math.sin(2 * Math.PI * (t + 0.05));
                p.stretch = 1 + 0.07 * Math.cos(2 * Math.PI * (t - 0.40));
                p.stream = 1;
                nibble = V.of(0, -b.nod * Math.sin(2 * Math.PI * (t + 0.05)), 0.03 * Math.cos(2 * Math.PI * (t - 0.40)));
                break;
            }
            case GRAZE:
                if (tick < 4) {
                    low = ease((tick + 1) / 5);
                } else {
                    // Head down: a tuft here, a tuft there, a tug at each.
                    double k = (tick - 4) / 8 * 2 * Math.PI;
                    low = 1;
                    nibble = V.of(0.06 * Math.sin(k), 0.018 * Math.cos(2 * k), 0.02 * Math.sin(2 * k));
                    p.wag = Math.sin(2 * k);
                    p.jawX = 0.012 * Math.sin(4 * k);
                    p.jawY = 0.010 * (1 + Math.cos(4 * k));
                }
                break;
            case IDLE: {
                double k = Math.min(1, tick % 4 / 3);
                yaw = (tick < 4 ? 1 : -1) * 0.75 * ease(k);
                p.flick = (int) tick % 4 == 1 ? 1 : 0;
                p.wag = tick < 4 ? k : -k;
                break;
            }
            case DOWN: {
                double k = (frame + 1) / (anim.frames + 1.0);
                double first = ease(k * 1.7), second = ease((k - 0.35) * 1.55);
                fore = b.paws ? second : first;
                hind = b.paws ? first : second;
                break;
            }
            case LIE:
                fore = 1;
                hind = 1;
                if (tick < 4) {
                    // Chewing the cud, or panting.
                    nibble = V.of(0.012 * Math.sin(tick * Math.PI / 2), 0.012 * Math.cos(tick * Math.PI / 2), 0);
                    p.jawX = 0.020 * Math.sin(tick * Math.PI / 2);
                    p.jawY = 0.012 * (1 + Math.cos(tick * Math.PI / 2));
                    p.flick = (int) tick == 2 ? 1 : 0;
                } else {
                    sleep = ease(Math.min(1, (tick - 3) / 4));
                }
                break;
            case SHAKE: {
                double much = Math.sqrt(Math.max(0, Math.sin(Math.PI * t))), beat = 8 * Math.PI * t;
                p.roll = b.shake * much * Math.sin(beat);
                p.rollBack = b.shake * much * Math.sin(beat - 1.3);
                p.fling = much * Math.sin(beat + 0.6);
                p.wag = 1.2 * much * Math.sin(beat - 2.2);
                p.by -= 0.025 * much;
                tilt = -0.55 * much * Math.sin(beat + 0.9);
                nibble = V.of(0, -0.05 * much, 0);
                break;
            }
            case HABIT:
                on = ease(Math.min(1, (tick + 1) / 9));
                round = Math.max(0, tick - 8) / 16;
                switch (b.habit) {
                    case PAW:
                        low = 0.40 * on;
                        p.wag = Math.sin(2 * Math.PI * round);
                        break;
                    case STRETCH:
                        fore = 0.72 * on;
                        p.gape = Math.pow(0.5 - 0.5 * Math.cos(2 * Math.PI * round), 0.7);
                        p.wag = 0.7 * Math.sin(4 * Math.PI * round);
                        break;
                    case SIT:
                        hind = on;
                        yaw = 0.55 * Math.sin(2 * Math.PI * round);
                        p.wag = Math.sin(4 * Math.PI * round);
                        break;
                    case SCRATCH:
                        hind = (tick + 1) / 8.5 > 1 ? 1 : 0.35 * ease((tick + 1) / 8.5) + 0.65 * (tick + 1) / 8.5;
                        break;
                    default:
                        break;
                }
                break;
            case DEATH:
                p.fall = topple(t) * Math.PI / 2 * 0.95;
                p.by -= b.drop * topple(t);
                break;
            default:
                break;
        }
        double foreY = b.stand + (b.lie - b.stand) * fore, hindY = b.stand + (b.lie - b.stand) * hind;
        if (fore + hind > 0) {
            p.by = (foreY + hindY) / 2;
            p.pitch = Math.asin(Math.max(-0.7, Math.min(0.7, (foreY - hindY) / (b.foreZ - b.hindZ))));
        }

        for (int i = 0; i < 4; i++) {
            boolean front = i < 2;
            double sideX = (i % 2 == 0 ? 1 : -1) * (front ? b.foreX : b.hindX);
            double hz = front ? b.foreZ : b.hindZ;
            double folded = front ? fore : hind;
            double z = 0, up = 0;
            if (step > 0) {
                double u = t - falls[i];
                u -= Math.floor(u);
                if (u < down) {
                    z = step * (1 - 2 * u / down);
                } else {
                    double q = (u - down) / (1 - down);
                    z = step * (2 * ease(q) - 1);
                    up = lift * Math.sin(Math.PI * q);
                }
            }
            V hip = p.rocked(V.of(sideX, p.by - 0.05, hz * p.stretch));
            V foot = V.of(sideX * 0.92, 0.03 + up, hz * p.stretch + z);
            // The more a leg is picked up, the more it bends.
            double bend = 1 + 3 * up;
            V joint = hip.lerp(foot, 0.5).add(V.of(0, up * 0.35, (front ? b.knee : b.hock) * bend));
            if (folded > 0) {
                V lyingFoot, lyingJoint;
                if (b.paws && front) {
                    lyingFoot = V.of(sideX * 1.05, 0.03, hz + 0.24);
                    lyingJoint = V.of(sideX * 1.25, 0.05, hz + 0.02);
                } else if (front) {
                    // Knees forward, the hooves tucked back under the chest.
                    lyingFoot = V.of(sideX * 0.8, 0.03, hz - 0.02);
                    lyingJoint = V.of(sideX * 1.2, 0.05, hz + 0.16);
                } else {
                    lyingFoot = V.of(sideX * 1.9, 0.03, hz + 0.24);
                    lyingJoint = V.of(sideX * 1.8, 0.07, hz + 0.02);
                }
                foot = foot.lerp(lyingFoot, folded);
                joint = joint.lerp(lyingJoint, folded);
            }
            if (on > 0 && b.habit == Habit.PAW && i == 0) {
                // Up and forward, a hard scrape back over the turf, and up again: twice round.
                double u = round * 2 % 1, reach = 0.30 * b.stand, pick, along;
                if (u < 0.40) {
                    pick = Math.sin(Math.PI * u / 0.40);
                    along = ease(u / 0.40);
                } else if (u < 0.80) {
                    pick = 0;
                    along = 1 - 1.6 * (u - 0.40) / 0.40;
                } else {
                    pick = 0.35 * Math.sin(Math.PI * (u - 0.80) / 0.20);
                    along = -0.6 * (1 - ease((u - 0.80) / 0.20));
                }
                foot = V.of(foot.x, 0.03 + 0.26 * b.stand * pick, hz + reach * along);
                joint = hip.lerp(foot, 0.5).add(V.of(0, 0.10 * b.stand * pick, b.knee + 0.16 * b.stand * pick));
            }
            if (on > 0 && b.habit == Habit.SCRATCH && i == 2) {
                // The hind foot at the neck, going like a drumstick.
                double up2 = ease((tick - 3.5) / 4.5), beat = Math.sin(8 * Math.PI * round);
                foot = foot.lerp(V.of(0.150, 0.36 + 0.035 * beat, 0.09 + 0.030 * beat), up2);
                joint = joint.lerp(V.of(0.215, 0.19 + 0.012 * beat, -0.09), up2);
                tilt = 0.45 * up2;
                nibble = V.of(0.045 * up2, -0.030 * up2 + 0.006 * beat * up2, 0);
                p.flick = up2 * Math.max(0, beat);
            }
            p.hip[i] = hip;
            p.joint[i] = joint;
            p.foot[i] = foot;
        }

        p.neck = V.of(b.neck.x, p.by + b.neck.y, b.neck.z * p.stretch);
        V head = V.of(b.carry.x, p.by + b.carry.y, b.carry.z * p.stretch);
        V look = b.look;
        if (low > 0) {
            head = head.lerp(b.feed, low);
            look = look.lerp(b.feedLook, low).norm();
        }
        if (sleep > 0) {
            head = head.lerp(b.sleep, sleep);
            look = look.lerp(b.sleepLook, sleep).norm();
        }
        if (yaw != 0) {
            head = p.neck.add(swing(head.sub(p.neck), yaw * 0.55));
            look = swing(look, yaw);
        }
        if (on > 0 && b.habit == Habit.FLANK) {
            // Round by the shoulder and in at the wool, with small quick bites.
            double bite = Math.sin(8 * Math.PI * round);
            head = head.lerp(V.of(b.flank.x, p.by + b.flank.y, b.flank.z), on);
            head = head.add(V.of(0.10 * Math.sin(Math.PI * on), 0, 0));
            look = swing(look, 3.5 * on);
            nibble = V.of(0.010 * bite * on, 0.014 * bite * on, 0);
            p.jawY = 0.014 * Math.max(0, bite) * on;
            p.flick = on > 0.9 ? Math.max(0, -bite) : 0;
        }
        if (on > 0 && p.pitch != 0) {
            // Whatever the body does, it looks out level.
            double c = Math.cos(0.85 * p.pitch), s = Math.sin(0.85 * p.pitch);
            look = V.of(look.x, look.y * c - look.z * s, look.z * c + look.y * s).norm();
        }
        p.head = head.add(nibble);
        p.look = look;
        p.side = V.UP.cross(look).norm();
        p.crown = look.cross(p.side).norm();
        if (tilt != 0) {
            V side = p.side;
            p.side = side.mul(Math.cos(tilt)).add(p.crown, Math.sin(tilt));
            p.crown = p.crown.mul(Math.cos(tilt)).add(side, -Math.sin(tilt));
        }
        return p;
    }

    /**
     * Four legs: the muscle at the top of each, the joints, and a cloven
     * hoof, or a paw where there is none.
     */
    private static void legs(Raster r, Pose p, double foreTop, double hindTop, double mid, double low, Mat m, Mat hoof) {
        for (int i = 0; i < 4; i++) {
            double top = i < 2 ? foreTop : hindTop;
            V hip = p.hip[i], joint = p.joint[i], foot = p.foot[i];
            r.capsule(p.g(hip), p.g(joint), top, mid, m);
            // The forearm, or the gaskin: full above, and gone before the joint.
            r.capsule(p.g(hip.lerp(joint, 0.12).add(V.of(0, 0, i < 2 ? 0.012 : -0.020))), p.g(hip.lerp(joint, 0.62)), top * 1.10, mid * 1.02, m);
            r.sphere(p.g(joint), mid * 1.10, m);
            r.capsule(p.g(joint), p.g(foot), mid * 0.92, low, m);
            r.sphere(p.g(joint.lerp(foot, 0.82)), low * 1.14, m);
            if (hoof != null) {
                for (int e = -1; e <= 1; e += 2) {
                    V toe = foot.add(V.of(e * low * 0.55, 0, 0));
                    r.capsule(p.g(toe.add(V.of(0, low * 0.9, -low * 0.2))), p.g(toe.add(V.of(0, 0, low * 0.8))), low * 0.72, low * 0.66, hoof);
                }
            } else {
                for (int k = -1; k <= 1; k++) {
                    r.capsule(p.g(foot.add(V.of(k * low * 0.65, 0, 0))), p.g(foot.add(V.of(k * low * 0.80, -low * 0.15, low * 1.5))), low * 0.62, low * 0.50, m);
                }
            }
        }
    }

    /** An eye: dark, with a light in it, a lid over it. */
    private static void eye(Raster r, Pose p, double x, double y, double z, double size, Mat iris, Mat lid) {
        for (int e = -1; e <= 1; e += 2) {
            r.sphere(p.onHead(e * x, y, z), size, iris);
            r.sphere(p.onHead(e * (x + size * 0.72), y + size * 0.42, z + size * 0.40), size * 0.36, GLINT);
            r.capsule(p.onHead(e * x, y + size * 0.95, z - size * 1.1), p.onHead(e * x, y + size * 0.90, z + size * 1.1), size * 0.52, size * 0.42, lid);
        }
    }

    /** Hair standing out from a body in a tuft, from {@code at} toward {@code to}. */
    private static void tuft(Raster r, Pose p, V at, V to, double thick, Mat m) {
        r.capsule(p.w(at), p.w(to), thick, thick * 0.22, m);
    }

    /** Evenly scattered over a ball: the k-th of n directions. */
    private static V scattered(int k, int n) {
        double y = 1 - 2 * (k + 0.5) / n, q = Math.sqrt(1 - y * y), a = k * 2.399963;
        return V.of(Math.cos(a) * q, y, Math.sin(a) * q);
    }

    // ---------------------------------------------------------------- sheep

    private static final Build SHEEP = new Build();

    static {
        Build b = SHEEP;
        b.habit = Habit.FLANK;
        b.shake = 0.26;
        b.flank = V.of(0.30, 0.17, 0.08);
        b.stand = 0.52;
        b.lie = 0.11;
        b.drop = 0.18;
        b.over = 0.25;
        b.foreX = b.hindX = 0.12;
        b.foreZ = 0.08;
        b.hindZ = -0.33;
        b.step = 0.15;
        b.down = 0.62;
        b.lift = 0.08;
        b.leap = 0.23;
        b.leapDown = 0.38;
        b.leapLift = 0.13;
        b.bounce = 0.09;
        b.rock = 0.13;
        b.knee = 0.035;
        b.hock = -0.04;
        b.nod = 0.018;
        b.neck = V.of(0, 0.24, 0.20);
        b.carry = V.of(0, 0.36, 0.38);
        b.feed = V.of(0, 0.16, 0.46);
        b.sleep = V.of(0.10, 0.17, 0.40);
        b.look = V.of(0, -0.30, 0.95).norm();
        b.feedLook = V.of(0, -0.75, 0.66).norm();
        b.sleepLook = V.of(0.45, -0.35, 0.80).norm();
    }

    public static void sheep(Raster r, Anim anim, int frame, int direction) {
        Pose p = pose(SHEEP, anim, frame, direction);
        legs(r, p, 0.042, 0.046, 0.03, 0.022, LEG, HOOF);
        for (int i = 0; i < 4; i++) {
            // Wool to the knees.
            r.capsule(p.g(p.hip[i]), p.g(p.hip[i].lerp(p.joint[i], 0.62)), 0.075, 0.055, WOOL);
        }
        // Body and fleece.
        V c = V.of(0, p.by + 0.12, -0.12);
        r.ellipsoid(p.w(c), p.d(0.24, 0, 0), p.d(0, 0.21, 0), p.d(0, 0, 0.38 * p.stretch), WOOL);
        r.sphere(p.w(c.add(V.of(0, 0.12, 0.12))), 0.17, WOOL);
        r.sphere(p.w(c.add(V.of(0, 0.10, -0.18))), 0.16, WOOL);
        // The fleece stands in locks all over it, no two the same.
        int locks = 96;
        for (int k = 0; k < locks; k++) {
            V d = scattered(k, locks);
            double size = 0.036 + 0.014 * Math.sin(k * 5.1);
            V at = c.add(V.of(d.x * 0.225, d.y * 0.200 + (d.y > 0 ? 0.055 * (1 - d.z * d.z) : 0), d.z * 0.370 * p.stretch));
            r.sphere(p.w(at), size, WOOL.shade(0.93 + 0.10 * Math.sin(k * 2.7)));
        }
        V dock = V.of(0, p.by + 0.17, -0.47 * p.stretch);
        r.capsule(p.w(dock), p.w(dock.add(V.of(0.04 * p.wag, -0.13, -0.03 - 0.05 * p.stream))), 0.05, 0.035, WOOL);
        r.capsule(p.w(p.neck), p.w(p.head.lerp(p.neck, 0.3)), 0.11, 0.08, WOOL);
        for (int k = 0; k < 12; k++) {
            double a = k * 2.4, u = k / 12.0;
            V at = p.neck.lerp(p.head, 0.75 * u);
            r.sphere(p.w(at.add(V.of(Math.cos(a) * (0.095 - 0.03 * u), Math.sin(a) * (0.090 - 0.03 * u), 0))), 0.034, WOOL.shade(0.95 + 0.08 * Math.sin(k * 3.3)));
        }
        // A long face, a Roman nose, a jaw.
        r.ellipsoid(p.w(p.head), p.headAxis(0.070, 0, 0), p.headAxis(0, 0.075, 0), p.headAxis(0, 0, 0.105), FACE);
        r.capsule(p.onHead(0, 0.012, 0.04), p.onHead(0, -0.012, 0.118), 0.052, 0.036, FACE);
        r.capsule(p.onHead(0, -0.040, 0.0), p.onHead(p.jawX, -0.036 - p.jawY, 0.095), 0.042, 0.026, FACE);
        for (int e = -1; e <= 1; e += 2) {
            r.sphere(p.onHead(e * 0.017, 0.004, 0.150), 0.0085, NOSE);
        }
        eye(r, p, 0.060, 0.026, 0.042, 0.0125, DARK_EYE, FACE);
        for (int k = 0; k < 7; k++) {
            // The topknot.
            double a = k * 0.9;
            r.sphere(p.onHead(0.038 * Math.cos(a), 0.070 + 0.012 * (k % 2), -0.035 + 0.034 * Math.sin(a)), 0.036, WOOL);
        }
        for (int e = -1; e <= 1; e += 2) {
            double f = p.ear(e);
            r.capsule(p.onHead(e * 0.07, 0.035, -0.04), p.onHead(e * 0.12, 0.030 + 0.04 * f, -0.045), 0.020, 0.026, EAR);
            r.capsule(p.onHead(e * 0.12, 0.030 + 0.04 * f, -0.045), p.onHead(e * 0.165, 0.005 + 0.075 * f, -0.055), 0.026, 0.009, EAR);
        }
    }

    // ----------------------------------------------------------------- deer

    private static final Mat HIDE = Mat.paint((x, y, z, nx, ny, nz, out) -> {
        // Red-brown coat, paler under the belly and toward the rump.
        double belly = Math.max(0, -ny) * 0.35;
        double dapple = 0.04 * Math.sin(x * 23 + z * 17) * Math.sin(y * 19);
        out[0] = 0.55 + belly * 0.5 + dapple;
        out[1] = 0.35 + belly * 0.45 + dapple;
        out[2] = 0.20 + belly * 0.4 + dapple;
    }).as(Mat.Grain.COAT);
    private static final Mat RUMP = Mat.of(0xE8DCC8).as(Mat.Grain.COAT);
    private static final Mat HOOF = Mat.of(0x2A221C);
    private static final Mat ANTLER = Mat.of(0xBFA982).as(Mat.Grain.TIMBER), TINE = Mat.of(0xE6D8B8), DARK_EYE = Mat.of(0x15110E).shine(0.8), GLINT = Mat.of(0xF4F0E8);
    private static final Mat MUZZLE = Mat.of(0x2B2420);

    private static final Build DEER = new Build();

    static {
        Build b = DEER;
        b.habit = Habit.FLANK;
        b.shake = 0.2;
        b.flank = V.of(0.27, 0.24, 0.10);
        b.stand = 0.86;
        b.lie = 0.12;
        b.drop = 0.42;
        b.over = 0.35;
        b.foreX = b.hindX = 0.10;
        b.foreZ = 0.30;
        b.hindZ = -0.32;
        b.step = 0.24;
        b.down = 0.62;
        b.lift = 0.13;
        b.leap = 0.40;
        b.leapDown = 0.32;
        b.leapLift = 0.26;
        b.bounce = 0.20;
        b.rock = 0.17;
        b.knee = 0.05;
        b.hock = -0.12;
        b.nod = 0.03;
        b.neck = V.of(0, 0.22, 0.34);
        b.carry = V.of(0, 0.62, 0.55);
        b.feed = V.of(0, 0.18, 0.70);
        b.sleep = V.of(0.20, 0.36, 0.48);
        b.look = V.of(0, -0.25, 1).norm();
        b.feedLook = V.of(0, -0.6, 0.8).norm();
        b.sleepLook = V.of(0.9, -0.35, 0.15).norm();
    }

    /**
     * A red deer on long two-bone legs. Taller and slighter than a sheep,
     * neck carried high; a stag wears antlers. It walks on four beats and
     * runs in bounds, all four feet off the ground at the top.
     */
    public static void deer(Raster r, Anim anim, int frame, int direction, boolean stag) {
        deer(r, pose(DEER, anim, frame, direction), stag, 0);
    }

    /** Frames of a stag's roar: the head going up and out, three of the call itself, and down again. */
    public static final int ROAR_FRAMES = 8;

    /** A stag in the rut, neck stretched and mouth open. */
    public static void roar(Raster r, int frame, int direction) {
        Pose p = pose(DEER, Anim.IDLE, 0, direction);
        double k = ease(Math.min((frame + 1) / 3.0, (ROAR_FRAMES - frame) / 3.0));
        double shake = k >= 1 ? 0.018 * Math.cos(frame * Math.PI) : 0;
        p.head = p.head.lerp(V.of(0, p.by + 0.52 + shake, 0.80), k);
        p.look = p.look.lerp(V.of(0, 0.52 + shake * 3, 0.85), k).norm();
        p.side = V.UP.cross(p.look).norm();
        p.crown = p.look.cross(p.side).norm();
        deer(r, p, true, k);
    }

    /** @param open how wide its mouth is, 0..1 */
    private static void deer(Raster r, Pose p, boolean stag, double open) {
        // The hind leg's zig-zag is what reads as a deer and not a horse.
        legs(r, p, 0.05, 0.07, 0.03, 0.021, HIDE, HOOF);
        // Body: deep chest, tucked waist.
        double by = p.by, s = p.stretch;
        r.ellipsoid(p.w(V.of(0, by + 0.10, -0.02)), p.d(0.17, 0, 0), p.d(0, 0.19, 0), p.d(0, 0, 0.44 * s), HIDE);
        r.sphere(p.w(V.of(0, by + 0.12, 0.26 * s)), 0.17, HIDE);
        r.sphere(p.w(V.of(0, by + 0.12, -0.36 * s)), 0.14, RUMP);
        for (int e = -1; e <= 1; e += 2) {
            // Shoulder and haunch stand out from the barrel; the flank is drawn in between them.
            r.ellipsoid(p.w(V.of(e * 0.095, by + 0.06, 0.27 * s)), p.d(0.070, 0, 0), p.d(0, 0.165, -0.03), p.d(0, 0.02, 0.095), HIDE);
            r.ellipsoid(p.w(V.of(e * 0.085, by + 0.07, -0.30 * s)), p.d(0.078, 0, 0), p.d(0, 0.170, 0.02), p.d(0, -0.03, 0.125), HIDE);
            r.capsule(p.w(V.of(e * 0.075, by + 0.22, -0.40 * s)), p.w(V.of(e * 0.070, by - 0.02, -0.455 * s)), 0.046, 0.030, RUMP);
        }
        // A pale belly, a dark line along the back.
        r.ellipsoid(p.w(V.of(0, by - 0.015, -0.03)), p.d(0.120, 0, 0), p.d(0, 0.095, 0), p.d(0, 0, 0.34 * s), RUMP.shade(0.90));
        r.capsule(p.w(V.of(0, by + 0.282, 0.22 * s)), p.w(V.of(0, by + 0.270, -0.34 * s)), 0.016, 0.014, MUZZLE.shade(1.8));
        // The scut goes up white when it runs.
        V scut = V.of(0, by + 0.20, -0.47 * s);
        r.capsule(p.w(scut), p.w(scut.add(V.of(0.03 * p.wag, -0.06 + 0.15 * p.stream, -0.04))), 0.05, 0.04, RUMP);
        // Neck up and forward; grazing brings the muzzle to the grass.
        r.capsule(p.w(p.neck), p.w(p.head.lerp(p.neck, 0.08)), 0.10, 0.055, HIDE);
        // A fine wedge of a head, pale at the chin and throat, wet at the nose.
        r.ellipsoid(p.w(p.head), p.headAxis(0.060, 0, 0), p.headAxis(0, 0.068, 0), p.headAxis(0, 0, 0.095), HIDE);
        r.capsule(p.onHead(0, 0.004, 0.04), p.onHead(0, -0.008, 0.120), 0.048, 0.030, HIDE);
        r.capsule(p.onHead(0, -0.036, 0.0), p.onHead(p.jawX, -0.030 - p.jawY, 0.105), 0.032, 0.021, RUMP);
        r.sphere(p.onHead(0, 0, 0.140), 0.024, MUZZLE);
        eye(r, p, 0.050, 0.024, 0.030, 0.0145, DARK_EYE, HIDE);
        if (stag) {
            // The rough mane under a stag's throat.
            for (int k = 0; k < 14; k++) {
                double u = 0.08 + 0.06 * k, x = 0.050 * Math.sin(k * 2.1);
                V at = p.neck.lerp(p.head, u);
                tuft(r, p, at.add(V.of(x, -0.040, 0.030)), at.add(V.of(x * 1.5, -0.150 + 0.05 * u, 0.045)), 0.036, HIDE.shade(0.74 + 0.12 * (k % 3)));
            }
        }
        if (open > 0) {
            // The jaw dropped, and the rough mane of the season under the throat.
            r.capsule(p.onHead(0, -0.04, 0.02), p.onHead(0, -0.05 - 0.07 * open, 0.13), 0.032, 0.024, MUZZLE);
            r.capsule(p.w(p.neck.add(V.of(0, -0.07, 0.03))), p.w(p.head.lerp(p.neck, 0.35).add(V.of(0, -0.05, 0))), 0.09, 0.07, HIDE);
        }
        for (int e = -1; e <= 1; e += 2) {
            double f = p.ear(e);
            r.capsule(p.onHead(e * 0.05, 0.06, -0.06), p.onHead(e * (0.15 - 0.05 * f), 0.12, -0.09 + 0.10 * f),
                    0.030, 0.010, HIDE);
            r.capsule(p.onHead(e * 0.062, 0.070, -0.045), p.onHead(e * (0.130 - 0.045 * f), 0.112, -0.070 + 0.10 * f), 0.017, 0.006, RUMP);
        }
        if (stag) {
            for (int e = -1; e <= 1; e += 2) {
                V base = V.of(e * 0.035, 0.07, -0.04);
                V mid = base.add(V.of(e * 0.10, 0.20, -0.06));
                V top = mid.add(V.of(e * 0.06, 0.18, 0.02));
                V fork = mid.lerp(base, 0.4);
                antler(r, p, base, mid, 0.02, 0.016);
                antler(r, p, mid, top, 0.016, 0.01);
                antler(r, p, fork, fork.add(V.of(0, 0.06, 0.12)), 0.012, 0.008);
                antler(r, p, mid, mid.add(V.of(e * 0.02, 0.07, 0.10)), 0.012, 0.008);
                // Brow tine, and a crown of three at the top; all worn white at the points.
                V brow = base.add(V.of(e * 0.012, 0.03, 0.02)), tip = brow.add(V.of(e * 0.02, 0.05, 0.13));
                antler(r, p, brow, tip, 0.014, 0.007);
                r.sphere(p.onHead(base.x, base.y, base.z), 0.027, ANTLER);
                V[] ends = {top, top.add(V.of(e * 0.065, 0.055, 0.02)), top.add(V.of(-e * 0.015, 0.085, 0.03)), top.add(V.of(e * 0.02, 0.05, -0.07))};
                for (int k = 1; k < 4; k++) {
                    antler(r, p, top, ends[k], 0.0115, 0.006);
                    r.sphere(p.onHead(ends[k].x, ends[k].y, ends[k].z), 0.0075, TINE);
                }
                r.sphere(p.onHead(tip.x, tip.y, tip.z), 0.0085, TINE);
            }
        }
    }

    private static void antler(Raster r, Pose p, V a, V b, double ra, double rb) {
        r.capsule(p.onHead(a.x, a.y, a.z), p.onHead(b.x, b.y, b.z), ra, rb, ANTLER);
    }

    // ----------------------------------------------------------------- mule

    private static final Mat MULE = Mat.paint((x, y, z, nx, ny, nz, out) -> {
        // Mouse-grey coat, pale muzzle and belly, a dark stripe down the back.
        double belly = Math.max(0, -ny) * 0.22;
        double stripe = Math.max(0, ny) > 0.85 ? -0.10 : 0;
        double k = 0.46 + belly + stripe + 0.03 * Math.sin(x * 29 + z * 13);
        out[0] = k * 1.05;
        out[1] = k * 0.98;
        out[2] = k * 0.90;
    }).as(Mat.Grain.COAT);
    private static final Mat PANNIER = Mat.paint((x, y, z, nx, ny, nz, out) -> {
        // Wicker: a weave of light and dark bands.
        double weave = 0.5 + 0.5 * Math.sin(y * 90) * Math.sin(z * 70 + x * 40);
        double k = 0.82 + 0.18 * weave;
        out[0] = 0.62 * k;
        out[1] = 0.47 * k;
        out[2] = 0.26 * k;
    });
    private static final Mat BALE = Mat.of(0x9C8862).as(Mat.Grain.CLOTH), CORD = Mat.of(0xD0BE90);
    private static final Mat STRAP = Mat.of(0x4A3322).as(Mat.Grain.HIDE);
    private static final Mat BRASS = Mat.metal(0xC79A3C);

    private static final Build MULE_BUILD = new Build();

    static {
        Build b = MULE_BUILD;
        b.habit = Habit.PAW;
        b.shake = 0.11;
        b.stand = 0.70;
        b.lie = 0.12;
        b.drop = 0.30;
        b.foreX = b.hindX = 0.11;
        b.foreZ = 0.26;
        b.hindZ = -0.30;
        b.step = 0.21;
        b.down = 0.64;
        b.lift = 0.10;
        b.leap = 0.30;
        b.leapDown = 0.38;
        b.leapLift = 0.16;
        b.bounce = 0.08;
        b.rock = 0.08;
        b.knee = 0.03;
        b.hock = -0.05;
        b.nod = 0.045;
        b.neck = V.of(0, 0.18, 0.32);
        b.carry = V.of(0, 0.40, 0.56);
        b.feed = V.of(0, 0.20, 0.66);
        b.sleep = V.of(0, 0.60, 0.62);
        b.look = V.of(0, -0.35, 1).norm();
        b.feedLook = V.of(0, -0.7, 0.7).norm();
        b.sleepLook = V.of(0, -0.6, 0.8).norm();
    }

    /**
     * A pedlar's pack mule: a stocky little horse with long ears, short
     * sturdy legs and a wicker pannier slung on either side, a bale roped on
     * top. It plods on four beats, nodding, and its load rolls with it.
     */
    public static void mule(Raster r, Anim anim, int frame, int direction) {
        mule(r, anim, frame, direction, false);
    }

    /** @param harness a collar and traces, for a cart, in place of the packs */
    public static void mule(Raster r, Anim anim, int frame, int direction, boolean harness) {
        Pose p = pose(MULE_BUILD, anim, frame, direction);
        double by = p.by;
        legs(r, p, 0.058, 0.066, 0.042, 0.032, MULE, HOOF);
        // Barrel of a body.
        r.ellipsoid(p.w(V.of(0, by + 0.10, -0.02)), p.d(0.19, 0, 0), p.d(0, 0.19, 0), p.d(0, 0, 0.42), MULE);
        for (int e = -1; e <= 1; e += 2) {
            r.ellipsoid(p.w(V.of(e * 0.105, by + 0.07, 0.26)), p.d(0.080, 0, 0), p.d(0, 0.170, -0.03), p.d(0, 0.02, 0.105), MULE);
            r.ellipsoid(p.w(V.of(e * 0.100, by + 0.09, -0.29)), p.d(0.088, 0, 0), p.d(0, 0.175, 0.02), p.d(0, -0.02, 0.135), MULE);
        }
        // The dark stripe down the back, and the cross of it over the shoulders.
        r.capsule(p.w(V.of(0, by + 0.288, 0.20)), p.w(V.of(0, by + 0.270, -0.36)), 0.018, 0.016, MUZZLE);
        r.capsule(p.w(V.of(-0.14, by + 0.17, 0.24)), p.w(V.of(0, by + 0.284, 0.22)), 0.014, 0.016, MUZZLE);
        r.capsule(p.w(V.of(0, by + 0.284, 0.22)), p.w(V.of(0.14, by + 0.17, 0.24)), 0.016, 0.014, MUZZLE);
        // Neck carried low and forward, a big head with long ears.
        r.capsule(p.w(p.neck), p.w(p.head), 0.11, 0.08, MULE);
        r.capsule(p.w(p.head), p.onHead(0, 0, 0.18), 0.080, 0.056, MULE);
        r.ellipsoid(p.onHead(0, -0.030, 0.02), p.headAxis(0.066, 0, 0), p.headAxis(0, 0.070, 0), p.headAxis(0, 0, 0.085), MULE);
        r.ellipsoid(p.onHead(0, -0.004, 0.215), p.headAxis(0.054, 0, 0), p.headAxis(0, 0.052, 0), p.headAxis(0, 0, 0.056), RUMP);
        for (int e = -1; e <= 1; e += 2) {
            r.sphere(p.onHead(e * 0.028, 0.016, 0.258), 0.0115, NOSE);
        }
        r.capsule(p.onHead(-0.034, -0.026, 0.252), p.onHead(0.034, -0.026, 0.252), 0.0065, MUZZLE);
        eye(r, p, 0.068, 0.030, 0.050, 0.0155, DARK_EYE, MULE);
        // A stiff mane, clipped short.
        for (int k = 0; k < 13; k++) {
            V at = p.neck.add(V.of(0, 0.085, -0.045)).lerp(p.head.add(V.of(0, 0.070, -0.045)), k / 12.0);
            tuft(r, p, at, at.add(V.of(0.008 * (k % 2 == 0 ? 1 : -1), 0.070, -0.022)), 0.024, MUZZLE);
        }
        // The halter.
        for (int e = -1; e <= 1; e += 2) {
            r.capsule(p.onHead(e * 0.074, 0.050, -0.010), p.onHead(e * 0.066, -0.004, 0.120), 0.011, STRAP);
            r.sphere(p.onHead(e * 0.068, -0.004, 0.120), 0.017, BRASS);
        }
        r.capsule(p.onHead(-0.064, 0.012, 0.122), p.onHead(0, 0.066, 0.118), 0.011, STRAP);
        r.capsule(p.onHead(0, 0.066, 0.118), p.onHead(0.064, 0.012, 0.122), 0.011, STRAP);
        for (int e = -1; e <= 1; e += 2) {
            double f = p.ear(e);
            r.capsule(p.onHead(e * 0.05, 0.05, -0.04), p.onHead(e * (0.11 + 0.06 * f), 0.25 - 0.06 * f, -0.08 - 0.08 * f),
                    0.030, 0.012, MULE);
            r.capsule(p.onHead(e * 0.058, 0.080, -0.022), p.onHead(e * (0.106 + 0.055 * f), 0.205 - 0.05 * f, -0.054 - 0.07 * f), 0.017, 0.006, RUMP.shade(0.82));
        }
        // The bell under its throat, which is heard before the pedlar is seen.
        V throat = p.neck.lerp(p.head, 0.55).add(V.of(0, -0.13, 0.02));
        r.sphere(p.w(throat), 0.035, BRASS);
        r.capsule(p.w(V.of(0, by + 0.12, -0.42)), p.w(V.of(0.11 * p.wag, by - 0.18, -0.50)), 0.025, 0.04, MUZZLE);
        if (harness) {
            for (int i = 0; i < 12; i++) {
                double a0 = i * Math.PI / 6, a1 = (i + 1) * Math.PI / 6;
                r.capsule(p.w(V.of(Math.cos(a0) * 0.165, by + 0.12 + Math.sin(a0) * 0.20, 0.30 + 0.05 * Math.sin(a0))),
                        p.w(V.of(Math.cos(a1) * 0.165, by + 0.12 + Math.sin(a1) * 0.20, 0.30 + 0.05 * Math.sin(a1))), 0.034, STRAP);
            }
            for (int e = -1; e <= 1; e += 2) {
                r.capsule(p.w(V.of(e * 0.18, by + 0.06, 0.29)), p.w(V.of(e * 0.215, by + 0.03, -0.40)), 0.016, STRAP);
            }
            // The back band that carries the shafts.
            r.ellipsoid(p.w(V.of(0, by + 0.105, -0.02)), p.d(0.198, 0, 0), p.d(0, 0.198, 0), p.d(0, 0, 0.055), STRAP);
            return;
        }
        // Panniers either side, the bale between them, a strap round the girth.
        double roll = anim == Anim.WALK ? 0.018 * p.wag : 0;
        for (int e = -1; e <= 1; e += 2) {
            V c = V.of(e * 0.27, by + 0.02 + e * roll, -0.02);
            r.box(p.w(c), p.d(0.07, 0, 0), p.d(0, 0.14, 0), p.d(0, 0, 0.17), PANNIER);
            // A plaited rim and corner withies; what he sells shows at the top.
            for (int k = -1; k <= 1; k += 2) {
                r.capsule(p.w(c.add(V.of(0.072 * k, 0.142, -0.17))), p.w(c.add(V.of(0.072 * k, 0.142, 0.17))), 0.019, STRAP);
                r.capsule(p.w(c.add(V.of(-0.072, 0.142, 0.17 * k))), p.w(c.add(V.of(0.072, 0.142, 0.17 * k))), 0.019, STRAP);
                r.capsule(p.w(c.add(V.of(0.072 * e, -0.14, 0.168 * k))), p.w(c.add(V.of(0.072 * e, 0.14, 0.168 * k))), 0.015, STRAP);
                r.capsule(p.w(c.add(V.of(0.074 * e, 0.0, 0.075 * k))), p.w(c.add(V.of(-0.20 * e, 0.30, 0.075 * k))), 0.012, CORD);
            }
            int[] wares = {0xA8483A, 0x3E6A86, 0xC8A24A, 0x9A5A38};
            for (int k = 0; k < 4; k++) {
                V at = c.add(V.of(0.012 * (k % 2 == 0 ? 1 : -1), 0.150, -0.115 + 0.076 * k));
                r.ellipsoid(p.w(at), p.d(0.046, 0, 0), p.d(0, 0.044, 0), p.d(0, 0, 0.038), Mat.of(wares[(k + (e > 0 ? 2 : 0)) & 3]).as(Mat.Grain.CLOTH));
            }
        }
        r.ellipsoid(p.w(V.of(roll, by + 0.33, -0.02)), p.d(0.15, 0, 0), p.d(0, 0.09, 0), p.d(0, 0, 0.20), BALE);
        for (int k = -1; k <= 1; k++) {
            // Corded round, and a blanket rolled on top.
            for (int i = 0; i < 6; i++) {
                double a0 = i * Math.PI / 6, a1 = a0 + Math.PI / 6;
                double q = Math.sqrt(1 - 0.30 * k * k);
                r.capsule(p.w(V.of(roll + 0.155 * q * Math.cos(a0), by + 0.33 + 0.095 * q * Math.sin(a0), -0.02 + 0.105 * k)),
                        p.w(V.of(roll + 0.155 * q * Math.cos(a1), by + 0.33 + 0.095 * q * Math.sin(a1), -0.02 + 0.105 * k)), 0.011, CORD);
            }
        }
        r.capsule(p.w(V.of(roll - 0.13, by + 0.445, -0.02)), p.w(V.of(roll + 0.13, by + 0.445, -0.02)), 0.045, Mat.of(0x7A3A34).as(Mat.Grain.CLOTH));
        r.capsule(p.w(V.of(0.2, by + 0.12, 0.10)), p.w(V.of(-0.2, by + 0.12, 0.10)), 0.02, STRAP);
    }

    // ---------------------------------------------------------------- horse

    /** A lord's horse with him on it: what the two of them do together. */
    public enum Ride {
        /** Standing: the horse looks about as in {@link Anim#IDLE}. */
        STAND(10, 8), TROT(20, 8), CANTER(16, 8),
        /** A cut down from the saddle, timed as Figure.Anim.ATTACK; and rocked by a blow. */
        CUT(18, 8), HIT(10, 8),
        /** Getting up, from standing at the horse's near side to sitting; backwards, getting down. */
        MOUNT(18, 16),
        /** The cut on the other side of the horse's neck, and from either into the other as Figure.Anim.FLOW. */
        CUT_NEAR(18, 8), FLOW(8, 6), FLOW_BACK(8, 6),
        /** The sword coming down from the shoulder to be ready; backwards, going up again. */
        READY(4, 3),
        /** A blow taken on the shield, one in the body and one from behind. */
        PARRY(10, 8), BENT(10, 8), LURCH(10, 8),
        /** The horse up on its hind legs, pawing, his sword held high: for a victory. */
        REAR(20, 18);

        /** How far to the horse's left he stands in the first frame of {@link #MOUNT}. */
        public static final double SIDE = 0.54;

        /** Most frames any of them has; the sheet's index stride. */
        public static final int MAX_FRAMES = 20;

        /** Pictures all round: twice as many for riding. */
        public int turns() {
            return this == TROT || this == CANTER ? View.FINE : 8;
        }

        public final int frames;
        public final int cycle;

        Ride(int frames, int cycle) {
            this.frames = frames;
            this.cycle = cycle;
        }
    }

    public static final int COATS = 2;

    private static Mat coat(double red, double green, double blue, double mottle) {
        return Mat.paint((x, y, z, nx, ny, nz, out) -> {
            double belly = Math.max(0, -ny) * 0.10;
            double k = 1 + mottle * Math.sin(x * 19 + z * 23) * Math.sin(y * 21 + z * 9) + belly;
            // A sheen along the back and the quarters of a groomed horse.
            k += 0.10 * Math.max(0, ny - 0.4);
            out[0] = red * k;
            out[1] = green * k;
            out[2] = blue * k;
        });
    }

    /** Bay, and grey; body, mane and tail, lower legs. */
    private static final Mat[][] HORSE = {
        {coat(0.47, 0.26, 0.14, 0.03).as(Mat.Grain.COAT), Mat.of(0x2A1E18).as(Mat.Grain.HAIR), Mat.of(0x2C201A).as(Mat.Grain.COAT)},
        {coat(0.78, 0.77, 0.76, 0.03).as(Mat.Grain.DAPPLE), Mat.of(0x9A9896).as(Mat.Grain.HAIR), Mat.of(0x74727A).as(Mat.Grain.COAT)}};
    private static final Mat SADDLE = Mat.of(0x6E4020).as(Mat.Grain.HIDE), SADDLE_EDGE = Mat.of(0x3A2012);
    private static final Mat CLOTH = Mat.team(0.95).as(Mat.Grain.CLOTH);
    private static final Mat CLOTH_EDGE = Mat.team(0.62);
    private static final Mat REIN = Mat.of(0x3C281A), STIRRUP = Mat.metal(0x9098A2);

    private static final Build HORSE_BUILD = horse(new Build());
    /** The same horse in a fight: it treads the ground and tosses its head, and goes nowhere. */
    private static final Build WAR_HORSE = horse(new Build());

    static {
        WAR_HORSE.step = 0.075;
        WAR_HORSE.down = 0.56;
        WAR_HORSE.lift = 0.13;
        WAR_HORSE.nod = 0.055;
        WAR_HORSE.carry = V.of(0, 0.64, 0.66);
    }

    private static Build horse(Build b) {
        b.stand = 0.92;
        b.lie = 0.16;
        b.drop = 0.45;
        b.foreX = b.hindX = 0.12;
        b.foreZ = 0.34;
        b.hindZ = -0.38;
        b.step = 0.34;
        b.down = 0.46;
        b.lift = 0.17;
        b.gait = TROTTING;
        b.leap = 0.50;
        b.leapDown = 0.34;
        b.leapLift = 0.26;
        b.bounce = 0.12;
        b.rock = 0.10;
        b.knee = 0.05;
        b.hock = -0.09;
        b.nod = 0.025;
        b.neck = V.of(0, 0.18, 0.40);
        b.carry = V.of(0, 0.62, 0.70);
        b.feed = V.of(0, 0.19, 0.84);
        b.sleep = V.of(0, 0.60, 0.80);
        b.look = V.of(0, -0.60, 0.80).norm();
        b.feedLook = V.of(0, -0.75, 0.66).norm();
        b.sleepLook = V.of(0, -0.7, 0.7).norm();
        return b;
    }

    /** Up on the hind legs: the quarters sink, the fore hooves are folded and strike out by turns. */
    private static Pose reared(double t, int direction) {
        Pose p = pose(HORSE_BUILD, Anim.IDLE, 0, direction);
        double k = ease(t / 0.24) * (1 - ease((t - 0.72) / 0.28));
        if (k <= 0) {
            return p;
        }
        Build b = HORSE_BUILD;
        p.pitch = 0.72 * k;
        p.by = b.stand + 0.38 * Math.sin(p.pitch) - 0.10 * k;
        p.wag = 0.8 * Math.sin(t * 4 * Math.PI) * k;
        p.stream = 0.35 * k;
        for (int i = 0; i < 4; i++) {
            boolean fore = i < 2;
            double side = p.hip[i].x < 0 ? -1 : 1;
            V hip = p.rocked(V.of(side * (fore ? b.foreX : b.hindX), p.by - 0.05, fore ? b.foreZ : b.hindZ));
            V joint, foot;
            if (fore) {
                double paw = Math.sin(t * 6 * Math.PI + (side > 0 ? 0 : Math.PI)) * k;
                joint = hip.add(V.of(0, -0.13 + 0.09 * paw, 0.27 + 0.03 * paw));
                foot = joint.add(V.of(0, -0.27 + 0.05 * paw, -0.09 + 0.17 * paw));
            } else {
                foot = V.of(side * b.hindX * 1.15, 0.03, hip.z + 0.05);
                joint = hip.lerp(foot, 0.5).add(V.of(0, 0, -0.15));
            }
            // Out of the way it stood, and back to it.
            p.hip[i] = hip;
            p.joint[i] = p.joint[i].lerp(joint, k);
            p.foot[i] = p.foot[i].lerp(foot, k);
        }
        p.neck = V.of(0, p.by + b.neck.y, b.neck.z);
        p.head = V.of(0, p.by + b.carry.y, b.carry.z).lerp(V.of(0, p.by + 0.44, 0.84), k);
        return p;
    }

    /** A saddled riding horse with nobody on it. */
    public static void horse(Raster r, Anim anim, int frame, int direction, int coat) {
        Pose p = pose(HORSE_BUILD, anim, frame, direction);
        saddled(r, p, coat);
        // The reins knotted on its neck.
        rein(r, p, p.w(V.of(0, p.by + 0.36, 0.34)));
    }

    /** A lord in the saddle, in his colours, the horse's cloth in them too. */
    public static void rider(Raster r, Ride ride, int frame, int direction, int coat) {
        double t = frame / (double) ride.frames;
        Pose p;
        switch (ride) {
            case TROT:
                p = pose(HORSE_BUILD, Anim.WALK, t * Anim.WALK.frames, direction);
                break;
            case CANTER:
                p = pose(HORSE_BUILD, Anim.RUN, t * Anim.RUN.frames, direction);
                break;
            case STAND:
                p = pose(HORSE_BUILD, Anim.IDLE, t * Anim.IDLE.frames, direction);
                break;
            case CUT:
            case CUT_NEAR:
                p = pose(WAR_HORSE, Anim.WALK, t * Anim.WALK.frames, direction);
                break;
            case FLOW:
            case FLOW_BACK: {
                // It treads on in time while the one blow runs into the next.
                double at = Figure.FLOWS_FROM + (1 + Figure.FLOWS_TO - Figure.FLOWS_FROM) * (frame + 1) / (ride.frames + 1.0);
                p = pose(WAR_HORSE, Anim.WALK, at % 1 * Anim.WALK.frames, direction);
                break;
            }
            case HIT:
            case PARRY:
            case BENT:
            case LURCH:
                p = pose(WAR_HORSE, Anim.WALK, t * Anim.WALK.frames, direction);
                break;
            case REAR:
                p = reared(frame / (ride.frames - 1.0), direction);
                break;
            default:
                p = pose(HORSE_BUILD, Anim.IDLE, 0, direction);
                break;
        }
        saddled(r, p, coat);
        // He rises to every other beat of the trot, and rides the canter from the hips.
        double rise = ride == Ride.TROT ? 0.035 * (1 + Math.cos(2 * Math.PI * (t - 0.2))) : 0;
        V seat = p.w(V.of(0, p.by + 0.36 + rise, -0.02));
        if (ride == Ride.MOUNT) {
            rein(r, p, Figure.mount(r, seat, frame / (double) (ride.frames - 1), direction));
            return;
        }
        rein(r, p, Figure.ride(r, seat, ride, t, direction));
    }

    private static void rein(Raster r, Pose p, V hand) {
        for (int e = -1; e <= 1; e += 2) {
            V bit = p.onHead(e * 0.062, -0.015, 0.17), sag = bit.lerp(hand, 0.5).add(V.UP, -0.05);
            r.capsule(bit, sag, 0.012, REIN);
            r.capsule(sag, hand, 0.012, REIN);
        }
    }

    private static void saddled(Raster r, Pose p, int coat) {
        Mat hide = HORSE[coat][0], mane = HORSE[coat][1], shin = HORSE[coat][2];
        double by = p.by, s = p.stretch;
        for (int i = 0; i < 4; i++) {
            boolean fore = i < 2;
            V hip = p.hip[i], joint = p.joint[i], foot = p.foot[i], pastern = foot.add(V.of(0, 0.05, 0));
            r.capsule(p.g(hip), p.g(joint), fore ? 0.085 : 0.115, fore ? 0.050 : 0.055, hide);
            // Forearm and gaskin, swelling out and drawn in to the knee and the hock.
            r.capsule(p.g(hip.lerp(joint, 0.10).add(V.of(0, 0, fore ? 0.022 : -0.030))), p.g(hip.lerp(joint, 0.66).add(V.of(0, 0, fore ? 0.008 : -0.012))),
                    fore ? 0.088 : 0.118, fore ? 0.058 : 0.064, hide);
            r.sphere(p.g(joint.add(V.of(0, 0, fore ? 0.008 : -0.008))), 0.054, fore ? shin : hide);
            r.capsule(p.g(joint), p.g(joint.lerp(pastern, 0.78)), 0.043, 0.030, shin);
            // The sinew behind the cannon bone, the fetlock, and the hair at the heel.
            r.capsule(p.g(joint.lerp(pastern, 0.12).add(V.of(0, 0, -0.026))), p.g(joint.lerp(pastern, 0.78).add(V.of(0, 0, -0.022))), 0.016, 0.014, shin);
            boolean sock = coat == 0 && (i == 2 || i == 1);
            V fetlock = joint.lerp(pastern, 0.80);
            r.sphere(p.g(fetlock), 0.041, sock ? SOCKS : shin);
            r.capsule(p.g(fetlock), p.g(foot.add(V.of(0, 0.035, 0.010))), 0.034, 0.036, sock ? SOCKS : shin);
            for (int k = -1; k <= 1; k++) {
                r.capsule(p.g(fetlock.add(V.of(0.014 * k, 0, -0.026))), p.g(foot.add(V.of(0.020 * k, 0.030, -0.052))), 0.017, 0.006, sock ? SOCKS : mane);
            }
            r.capsule(p.g(foot.add(V.of(0, 0.040, -0.004))), p.g(foot.add(V.of(0, 0.002, 0.022))), 0.038, 0.050, HOOF);
        }
        // A deep chest, a round barrel, strong quarters.
        r.ellipsoid(p.w(V.of(0, by + 0.09, -0.02)), p.d(0.205, 0, 0), p.d(0, 0.215, 0), p.d(0, 0, 0.47 * s), hide);
        r.sphere(p.w(V.of(0, by + 0.10, 0.28 * s)), 0.200, hide);
        r.sphere(p.w(V.of(0, by + 0.13, -0.32 * s)), 0.195, hide);
        for (int e = -1; e <= 1; e += 2) {
            // The blade of the shoulder and the arm under it, the breast, the two halves of the croup, the thigh.
            r.ellipsoid(p.w(V.of(e * 0.112, by + 0.10, 0.27 * s)), p.d(0.098, 0, 0), p.d(0, 0.205, -0.070), p.d(0, 0.035, 0.110), hide);
            r.ellipsoid(p.w(V.of(e * 0.120, by - 0.03, 0.34 * s)), p.d(0.080, 0, 0), p.d(0, 0.095, 0.020), p.d(0, -0.02, 0.100), hide);
            r.sphere(p.w(V.of(e * 0.072, by + 0.03, 0.425 * s)), 0.092, hide);
            r.ellipsoid(p.w(V.of(e * 0.082, by + 0.175, -0.34 * s)), p.d(0.118, 0, 0), p.d(0, 0.150, 0.03), p.d(0, -0.04, 0.180), hide);
            r.ellipsoid(p.w(V.of(e * 0.115, by + 0.02, -0.37 * s)), p.d(0.092, 0, 0), p.d(0, 0.180, 0.035), p.d(0, -0.03, 0.135), hide);
            // Ribs just showing behind the saddle cloth.
            for (int k = 0; k < 3; k++) {
                double z = -0.205 - 0.032 * k;
                r.capsule(p.w(V.of(e * 0.170, by + 0.17, z * s)), p.w(V.of(e * 0.178, by + 0.01, (z + 0.018) * s)), 0.021, 0.015, hide);
            }
        }
        r.capsule(p.w(V.of(0, by + 0.265, 0.20 * s)), p.w(V.of(0, by + 0.285, 0.10 * s)), 0.062, 0.040, hide);
        // An arched neck, thick at the root, the windpipe under it.
        V crest = p.neck.lerp(p.head, 0.55).add(V.of(0, 0.05, -0.03));
        r.capsule(p.w(p.neck.add(V.of(0, -0.02, -0.06))), p.w(crest), 0.165, 0.105, hide);
        r.capsule(p.w(crest), p.w(p.head), 0.105, 0.078, hide);
        r.capsule(p.w(p.neck.add(V.of(0, -0.08, 0.075))), p.w(p.head.add(V.of(0, -0.075, -0.035))), 0.075, 0.046, hide);
        // A long dry head: round jaw, straight nose, wide nostrils, lips.
        r.capsule(p.w(p.head), p.onHead(0, 0.006, 0.185), 0.076, 0.046, hide);
        for (int e = -1; e <= 1; e += 2) {
            r.ellipsoid(p.onHead(e * 0.036, -0.030, 0.012), p.headAxis(0.036, 0, 0), p.headAxis(0, 0.072, 0), p.headAxis(0, 0, 0.076), hide);
            r.capsule(p.onHead(e * 0.030, 0.050, 0.035), p.onHead(e * 0.022, 0.034, 0.165), 0.022, 0.016, hide);
        }
        r.ellipsoid(p.onHead(0, -0.002, 0.212), p.headAxis(0.048, 0, 0), p.headAxis(0, 0.047, 0), p.headAxis(0, 0, 0.050), shin);
        r.sphere(p.onHead(p.jawX, -0.042 - 0.7 * p.jawY, 0.196), 0.026, shin);
        r.capsule(p.onHead(-0.030, -0.026, 0.236), p.onHead(0.030, -0.026, 0.236), 0.0065, NOSE);
        r.capsule(p.onHead(0, 0.066, 0.02), p.onHead(0, 0.050, 0.17), 0.018, 0.012, coat == 0 ? SOCKS : hide);
        eye(r, p, 0.064, 0.030, 0.052, 0.0165, DARK_EYE, hide);
        for (int e = -1; e <= 1; e += 2) {
            double f = p.ear(e) + 0.7 * p.stream;
            V root = V.of(e * 0.040, 0.070, -0.050), tip = V.of(e * (0.055 + 0.03 * f), 0.170 - 0.03 * f, -0.05 - 0.07 * f);
            r.capsule(p.onHead(root.x, root.y, root.z), p.onHead(tip.x, tip.y, tip.z), 0.028, 0.007, hide);
            r.capsule(p.onHead(root.x, root.y + 0.018, root.z + 0.018), p.onHead(tip.x, tip.y - 0.022, tip.z + 0.012), 0.014, 0.005, shin);
            r.sphere(p.onHead(e * 0.030, 0.012, 0.246), 0.0125, NOSE);
        }
        // The mane falls to the off side in locks, with one or two astray; a forelock between the ears.
        V low = p.neck.add(V.of(0, 0.12, -0.12)), high = crest.add(V.of(0, 0.09, -0.03)), poll = p.head.add(V.of(0, 0.08, -0.05));
        for (int i = 0; i <= 17; i++) {
            double u = i / 17.0, wave = Math.sin(i * 2.3);
            V at = u < 0.6 ? low.lerp(high, u / 0.6) : high.lerp(poll, (u - 0.6) / 0.4);
            V mid = at.add(V.of(-0.075, -0.055, -0.015 - 0.050 * p.stream + 0.008 * wave));
            V end = at.add(V.of(-0.105 - 0.012 * wave, -0.185 - 0.020 * wave, -0.025 - 0.120 * p.stream + 0.020 * wave));
            Mat lock = i % 3 == 1 ? mane.shade(1.28) : mane;
            r.capsule(p.w(at.add(V.of(0.012, 0, 0))), p.w(mid), 0.027, 0.023, lock);
            r.capsule(p.w(mid), p.w(end), 0.023, 0.006, lock);
        }
        for (int k = -1; k <= 1; k++) {
            r.capsule(p.onHead(0.006 * k, 0.088, -0.045), p.onHead(0.018 * k, 0.074, 0.060 - 0.012 * Math.abs(k)), 0.020, 0.006, k == 0 ? mane.shade(1.2) : mane);
        }
        // Tail: down and swinging, or streaming behind, thick at the dock and parted at the end.
        V dock = V.of(0, by + 0.22, -0.52 * s);
        V fall = dock.add(V.of(0.05 * p.wag, -0.10 + 0.08 * p.stream, -0.11));
        V end = dock.add(V.of(0.13 * p.wag, -0.60 + 0.40 * p.stream, -0.13 - 0.32 * p.stream));
        r.capsule(p.w(dock), p.w(fall), 0.036, 0.050, mane);
        for (int k = 0; k < 7; k++) {
            double a = k * 0.898, x = 0.030 * Math.cos(a), z = 0.030 * Math.sin(a);
            V mid = fall.lerp(end, 0.48).add(V.of(x * 1.35, 0, z * 1.35));
            r.capsule(p.w(fall.add(V.of(x * 0.6, 0, z * 0.6))), p.w(mid), 0.034, 0.028, k % 3 == 0 ? mane.shade(1.25) : mane);
            r.capsule(p.w(mid), p.w(end.add(V.of(x * 1.1, 0.045 * (k % 3), z * 1.1))), 0.028, 0.006, k % 3 == 0 ? mane.shade(1.25) : mane);
        }
        tack(r, p);
    }

    /** Cloth, saddle and stirrups, breast strap and crupper hung with bosses, and the bridle. */
    private static void tack(Raster r, Pose p) {
        double by = p.by, s = p.stretch;
        // The cloth in its lord's colours, with a dark hem worked in gold and a fringe.
        r.ellipsoid(p.w(V.of(0, by + 0.085, -0.05)), p.d(0.230, 0, 0), p.d(0, 0.225, 0), p.d(0, 0, 0.25), CLOTH_EDGE);
        r.ellipsoid(p.w(V.of(0, by + 0.095, -0.05)), p.d(0.236, 0, 0), p.d(0, 0.224, 0), p.d(0, 0, 0.215), CLOTH);
        for (int e = -1; e <= 1; e += 2) {
            for (int k = 0; k <= 8; k++) {
                double z = -0.05 + 0.185 * (k / 4.0 - 1), q = Math.sqrt(Math.max(0, 1 - Math.pow((z + 0.05) / 0.25, 2)));
                V hem = V.of(e * 0.226 * q, by + 0.035, z);
                r.sphere(p.w(hem), 0.0105, BRASS);
                r.capsule(p.w(hem.add(V.of(0, -0.020, 0))), p.w(hem.add(V.of(e * 0.004, -0.072, 0))), 0.013, 0.007, k % 2 == 0 ? BRASS : CLOTH_EDGE);
            }
            // His badge on it: a lozenge.
            V at = V.of(e * 0.228, by + 0.135, -0.155);
            r.ellipsoid(p.w(at), p.d(0.012, 0, 0), p.d(0, 0.036, 0.036), p.d(0, -0.022, 0.022), SOCKS);
        }
        // A war saddle, high before and behind, edged and studded.
        r.ellipsoid(p.w(V.of(0, by + 0.29, -0.03)), p.d(0.125, 0, 0), p.d(0, 0.055, 0), p.d(0, 0, 0.17), SADDLE);
        for (int k = -2; k <= 2; k++) {
            double x = 0.046 * k, drop = 0.010 * k * k;
            r.capsule(p.w(V.of(x, by + 0.30 - drop, -0.180)), p.w(V.of(x * 1.05, by + 0.385 - drop, -0.215)), 0.030, 0.026, SADDLE);
            r.sphere(p.w(V.of(x * 1.05, by + 0.408 - drop, -0.222)), 0.015, SADDLE_EDGE);
            r.capsule(p.w(V.of(x * 0.8, by + 0.29 - drop, 0.115)), p.w(V.of(x * 0.75, by + 0.375 - drop, 0.140)), 0.027, 0.022, SADDLE);
            r.sphere(p.w(V.of(x * 0.75, by + 0.395 - drop, 0.144)), 0.013, SADDLE_EDGE);
            r.sphere(p.w(V.of(x, by + 0.355 - drop, -0.236)), 0.008, BRASS);
        }
        for (int e = -1; e <= 1; e += 2) {
            // The flap, the leather, and the iron with a foot's room in it.
            r.ellipsoid(p.w(V.of(e * 0.222, by + 0.135, 0.015)), p.d(0.022, 0.010 * e, 0), p.d(0, 0.115, 0), p.d(0, 0, 0.085), SADDLE);
            V top = V.of(e * 0.256, by + 0.06, 0.055), low = V.of(e * 0.290, by - 0.120, 0.100);
            r.capsule(p.w(V.of(e * 0.225, by + 0.22, 0.03)), p.w(top), 0.013, REIN);
            r.capsule(p.w(top), p.w(low), 0.013, REIN);
            V a = low.add(V.of(-0.050, -0.105, 0)), b = low.add(V.of(0.050, -0.105, 0));
            r.capsule(p.w(low), p.w(a), 0.010, STIRRUP);
            r.capsule(p.w(low), p.w(b), 0.010, STIRRUP);
            r.capsule(p.w(a), p.w(b), 0.013, STIRRUP);
            // Girth, breast strap, crupper.
            r.capsule(p.w(V.of(e * 0.212, by + 0.02, 0.075)), p.w(V.of(e * 0.090, by - 0.125, 0.085)), 0.017, REIN);
            V chest = V.of(e * 0.10, by + 0.06, 0.505 * s), side = V.of(e * 0.215, by + 0.12, 0.25 * s);
            r.capsule(p.w(V.of(e * 0.215, by + 0.17, 0.10 * s)), p.w(side), 0.016, REIN);
            r.capsule(p.w(side), p.w(chest), 0.018, REIN);
            r.capsule(p.w(chest), p.w(V.of(0, by + 0.035, 0.525 * s)), 0.018, REIN);
            for (int k = 0; k < 3; k++) {
                V at = side.lerp(chest, 0.25 + 0.30 * k);
                r.capsule(p.w(at.add(V.of(e * 0.010, -0.010, 0.006))), p.w(at.add(V.of(e * 0.014, -0.048, 0.008))), 0.008, 0.006, REIN);
                r.sphere(p.w(at.add(V.of(e * 0.016, -0.062, 0.010))), 0.019, BRASS);
            }
            V hip = V.of(e * 0.200, by + 0.175, -0.36 * s), tail = V.of(e * 0.045, by + 0.215, -0.525 * s);
            r.capsule(p.w(V.of(e * 0.216, by + 0.20, -0.20 * s)), p.w(hip), 0.014, REIN);
            r.capsule(p.w(hip), p.w(tail), 0.014, REIN);
            for (int k = 0; k < 2; k++) {
                V at = hip.lerp(tail, 0.45 * k);
                r.sphere(p.w(at.add(V.of(e * 0.010, 0, -0.004))), 0.017, BRASS);
                r.capsule(p.w(at.add(V.of(e * 0.012, -0.018, -0.006))), p.w(at.add(V.of(e * 0.012, -0.075, -0.010))), 0.014, 0.007, CLOTH);
            }
            // The bridle: cheek strap, brow band, nose band, and the ring of the bit.
            r.capsule(p.onHead(e * 0.070, 0.062, -0.020), p.onHead(e * 0.066, -0.008, 0.150), 0.0095, REIN);
            r.capsule(p.onHead(e * 0.070, 0.056, 0.012), p.onHead(0, 0.086, 0.016), 0.0095, REIN);
            r.capsule(p.onHead(e * 0.058, 0.006, 0.120), p.onHead(0, 0.058, 0.118), 0.0095, REIN);
            r.capsule(p.onHead(e * 0.072, 0.040, -0.010), p.onHead(e * 0.030, -0.092, 0.0), 0.0085, REIN);
            r.sphere(p.onHead(e * 0.070, 0.056, 0.012), 0.015, BRASS);
            for (int k = 0; k < 6; k++) {
                double a0 = k * Math.PI / 3, a1 = a0 + Math.PI / 3;
                r.capsule(p.onHead(e * 0.062, -0.015 + 0.021 * Math.sin(a0), 0.170 + 0.021 * Math.cos(a0)),
                        p.onHead(e * 0.062, -0.015 + 0.021 * Math.sin(a1), 0.170 + 0.021 * Math.cos(a1)), 0.0065, BRASS);
            }
        }
        r.sphere(p.onHead(0, 0.080, 0.040), 0.018, BRASS);
        r.sphere(p.w(V.of(0, by + 0.030, 0.540 * s)), 0.032, BRASS);
    }

    // ------------------------------------------------------- wolf and dog

    private static final Mat PELT = Mat.paint((x, y, z, nx, ny, nz, out) -> {
        // Grey with a darker saddle and a pale belly and throat.
        double saddle = Math.max(0, ny) * 0.25;
        double belly = Math.max(0, -ny) * 0.30;
        double grizzle = 0.05 * Math.sin(x * 71 + z * 53) * Math.sin(y * 61 + x * 17);
        double k = 0.52 - saddle + belly + grizzle;
        out[0] = k * 1.02;
        out[1] = k * 0.98;
        out[2] = k * 0.92;
    }).as(Mat.Grain.SHAG);
    private static final Mat NOSE = Mat.of(0x1C1A18);
    private static final Mat EYE = Mat.of(0xD8B040);

    private static final Build WOLF = new Build();

    static {
        Build b = WOLF;
        b.habit = Habit.STRETCH;
        b.shake = 0.32;
        b.stand = 0.56;
        b.lie = 0.10;
        b.drop = 0.26;
        b.over = 0.25;
        b.foreX = b.hindX = 0.09;
        b.foreZ = 0.27;
        b.hindZ = -0.30;
        b.step = 0.22;
        b.down = 0.50;
        b.lift = 0.10;
        b.gait = TROTTING;
        b.leap = 0.37;
        b.leapDown = 0.32;
        b.leapLift = 0.16;
        b.bounce = 0.08;
        b.rock = 0.13;
        b.knee = 0.04;
        b.hock = -0.09;
        b.paws = true;
        b.nod = 0.015;
        b.neck = V.of(0, 0.16, 0.34);
        b.carry = V.of(0, 0.30, 0.56);
        b.feed = V.of(0, 0.20, 0.62);
        b.sleep = V.of(0.04, 0.12, 0.60);
        b.look = V.of(0, -0.15, 1).norm();
        b.feedLook = V.of(0, -0.7, 0.7).norm();
        b.sleepLook = V.of(0.15, -0.05, 1).norm();
    }

    /**
     * A grey wolf: long low body, deep chest, pointed ears and muzzle, the
     * tail carried low. It travels at a trot, gallops at its prey, and
     * GRAZE is head down, feeding or following a scent.
     */
    public static void wolf(Raster r, Anim anim, int frame, int direction) {
        Pose p = pose(WOLF, anim, frame, direction);
        double by = p.by, s = p.stretch;
        legs(r, p, 0.05, 0.06, 0.03, 0.025, PELT, null);
        // Chest deep, loins narrow; a ruff over the shoulders.
        r.ellipsoid(p.w(V.of(0, by + 0.08, 0.0)), p.d(0.17, 0, 0), p.d(0, 0.16, 0), p.d(0, 0, 0.42 * s), PELT);
        r.sphere(p.w(V.of(0, by + 0.11, 0.24 * s)), 0.19, PELT);
        for (int e = -1; e <= 1; e += 2) {
            r.ellipsoid(p.w(V.of(e * 0.095, by + 0.05, 0.22 * s)), p.d(0.070, 0, 0), p.d(0, 0.150, -0.02), p.d(0, 0.02, 0.095), PELT);
            r.ellipsoid(p.w(V.of(e * 0.085, by + 0.06, -0.27 * s)), p.d(0.075, 0, 0), p.d(0, 0.150, 0.02), p.d(0, -0.03, 0.125), PELT);
        }
        // Hackles: the ruff stands out round the neck, and a dark ridge goes down the back.
        V ruff = p.neck.lerp(p.head, 0.12);
        for (int k = 0; k < 22; k++) {
            double a = k * 2.399, u = (k % 4) * 0.030;
            V out = V.of(Math.cos(a), Math.sin(a), 0);
            V at = ruff.add(out.mul(0.085)).add(V.of(0, 0, -u));
            tuft(r, p, at, at.add(out.mul(0.070)).add(V.of(0, -0.010, -0.090)), 0.040, PELT.shade(out.y > 0.3 ? 0.70 : out.y < -0.3 ? 1.22 : 0.95));
        }
        for (int k = 0; k < 9; k++) {
            V at = V.of(0.010 * (k % 2 == 0 ? 1 : -1), by + 0.235 - 0.004 * k, (0.17 - 0.062 * k) * s);
            tuft(r, p, at, at.add(V.of(0, 0.030, -0.075)), 0.030, PELT.shade(0.60));
        }
        // Tail low and bushy, swinging with the gait, straight out at a run.
        V root = V.of(0, by + 0.12, -0.38 * s);
        V tip = root.add(V.of(0.08 * p.wag, -0.30 + 0.27 * p.stream, -0.24 - 0.14 * p.stream));
        r.capsule(p.w(root), p.g(grounded(p.rocked(tip))), 0.05, 0.035, PELT);
        for (int k = 0; k < 10; k++) {
            double u = 0.10 + 0.085 * k, a = k * 2.4;
            V at = root.lerp(tip, u), end = root.lerp(tip, Math.min(1.12, u + 0.30)).add(V.of(0.055 * Math.cos(a), 0.045 * Math.sin(a), 0));
            r.capsule(p.g(grounded(p.rocked(at))), p.g(grounded(p.rocked(end))), 0.044, 0.010, PELT.shade(k > 7 ? 0.45 : 0.82 + 0.16 * (k % 3)));
        }
        // Head: forward and level, or down at the ground.
        r.capsule(p.w(p.neck), p.w(p.head), 0.10, 0.08, PELT);
        r.sphere(p.w(p.head), 0.09, PELT);
        r.capsule(p.onHead(0, 0.010, 0.03), p.onHead(0, 0.006, 0.150), 0.046, 0.026, PELT);
        // Pale cheeks and lower jaw, the line of the mouth, a fang.
        r.capsule(p.onHead(0, -0.026, 0.02), p.onHead(0, -0.020 - 0.085 * p.gape, 0.135 - 0.030 * p.gape), 0.036, 0.018, PELT.shade(1.45));
        if (p.gape > 0.1) {
            r.capsule(p.onHead(0, -0.012 - 0.020 * p.gape, 0.05), p.onHead(0, -0.012 - 0.062 * p.gape, 0.120), 0.020, 0.012, COMB);
        }
        r.sphere(p.onHead(0, 0.010, 0.166), 0.020, NOSE);
        for (int e = -1; e <= 1; e += 2) {
            r.capsule(p.onHead(e * 0.034, -0.012, 0.060), p.onHead(e * 0.018, -0.008, 0.150), 0.0065, 0.005, NOSE);
            r.capsule(p.onHead(e * 0.021, -0.008, 0.128), p.onHead(e * 0.021, -0.028, 0.130), 0.0055, 0.002, GLINT);
            for (int k = 0; k < 3; k++) {
                r.capsule(p.onHead(e * 0.066, -0.010 - 0.022 * k, 0.0), p.onHead(e * 0.100, -0.040 - 0.026 * k, -0.062), 0.028, 0.006, PELT.shade(1.30 - 0.12 * k));
            }
        }
        for (int e = -1; e <= 1; e += 2) {
            // Ears laid back at a run.
            double back = 0.05 * p.stream + 0.04 * p.ear(e);
            r.capsule(p.onHead(e * 0.05, 0.07, -0.03), p.onHead(e * 0.07, 0.16 - back, -0.04 - back), 0.03, 0.006, PELT);
            r.capsule(p.onHead(e * 0.054, 0.085, -0.012), p.onHead(e * 0.068, 0.140 - back, -0.024 - back), 0.015, 0.004, PELT.shade(0.55));
            r.sphere(p.onHead(e * 0.045, 0.030, 0.062), 0.0135, EYE);
            r.sphere(p.onHead(e * 0.049, 0.031, 0.073), 0.0065, NOSE);
            r.capsule(p.onHead(e * 0.056, 0.048, 0.046), p.onHead(e * 0.030, 0.040, 0.076), 0.0095, 0.007, PELT.shade(0.62));
        }
    }

    /** A tail does not hang through the ground when its owner lies down. */
    private static V grounded(V v) {
        return V.of(v.x, Math.max(0.04, v.y), v.z);
    }

    /** Coat of the dog, coloured as it is drawn: no two villages keep quite the same one. */
    private static final Mat COAT = Mat.team(0.92).as(Mat.Grain.SHAG);
    private static final Mat SOCKS = Mat.of(0xE6E0D2).as(Mat.Grain.COAT);

    private static final Build DOG = new Build();

    static {
        Build b = DOG;
        b.habit = Habit.SCRATCH;
        b.shake = 0.36;
        b.stand = 0.44;
        b.lie = 0.07;
        b.drop = 0.20;
        b.over = 0.2;
        b.foreX = b.hindX = 0.075;
        b.foreZ = 0.20;
        b.hindZ = -0.23;
        b.step = 0.17;
        b.down = 0.50;
        b.lift = 0.08;
        b.gait = TROTTING;
        b.leap = 0.30;
        b.leapDown = 0.32;
        b.leapLift = 0.13;
        b.bounce = 0.08;
        b.rock = 0.15;
        b.knee = 0.03;
        b.hock = -0.07;
        b.paws = true;
        b.nod = 0.015;
        b.neck = V.of(0, 0.13, 0.25);
        b.carry = V.of(0, 0.30, 0.39);
        b.feed = V.of(0, 0.15, 0.46);
        b.sleep = V.of(0.03, 0.10, 0.46);
        b.look = V.of(0, -0.12, 1).norm();
        b.feedLook = V.of(0, -0.75, 0.66).norm();
        b.sleepLook = V.of(0.1, -0.05, 1).norm();
    }

    /**
     * A shepherd's dog: half the wolf it keeps away, long in the coat, with
     * a white chest, blaze and socks, half-pricked ears and a plume of a tail.
     */
    public static void dog(Raster r, Anim anim, int frame, int direction) {
        Pose p = pose(DOG, anim, frame, direction);
        double by = p.by, s = p.stretch;
        for (int i = 0; i < 4; i++) {
            r.capsule(p.g(p.hip[i]), p.g(p.joint[i]), i < 2 ? 0.042 : 0.052, 0.028, COAT);
            r.capsule(p.g(p.joint[i]), p.g(p.foot[i]), 0.026, 0.021, SOCKS);
            r.capsule(p.g(p.hip[i]), p.g(p.hip[i].lerp(p.joint[i], 0.6)), i < 2 ? 0.050 : 0.066, 0.034, COAT);
            for (int k = -1; k <= 1; k++) {
                r.capsule(p.g(p.foot[i].add(V.of(0.013 * k, 0, 0))), p.g(p.foot[i].add(V.of(0.016 * k, -0.004, 0.030))), 0.014, 0.011, SOCKS);
            }
        }
        r.ellipsoid(p.w(V.of(0, by + 0.07, -0.01)), p.d(0.13, 0, 0), p.d(0, 0.125, 0), p.d(0, 0, 0.32 * s), COAT);
        r.sphere(p.w(V.of(0, by + 0.09, 0.17 * s)), 0.135, COAT);
        // The white bib.
        r.sphere(p.w(V.of(0, by + 0.06, 0.225 * s)), 0.105, SOCKS);
        // Long in the coat: a collar of it, feathering under the belly and behind the thighs.
        V ruff = p.neck.lerp(p.head, 0.10);
        for (int k = 0; k < 18; k++) {
            double a = k * 2.399;
            V out = V.of(Math.cos(a), Math.sin(a), 0), at = ruff.add(out.mul(0.066)).add(V.of(0, 0, -0.025 * (k % 3)));
            tuft(r, p, at, at.add(out.mul(0.050)).add(V.of(0, -0.020, -0.055)), 0.030, out.y < -0.15 ? SOCKS : COAT);
        }
        for (int k = 0; k < 8; k++) {
            for (int e = -1; e <= 1; e += 2) {
                V at = V.of(e * 0.085, by + 0.005, (0.15 - 0.052 * k) * s);
                tuft(r, p, at, at.add(V.of(e * 0.012, -0.075 + 0.004 * k, -0.030)), 0.028, COAT.shade(k % 2 == 0 ? 0.86 : 1.06));
            }
        }
        // The tail up and waving, or streaming out behind.
        V root = V.of(0, by + 0.12, -0.30 * s);
        V mid = root.add(V.of(0.07 * p.wag, 0.05 - 0.05 * p.stream, -0.13));
        V tip = root.add(V.of(0.17 * p.wag, 0.17 - 0.16 * p.stream, -0.19 - 0.08 * p.stream));
        r.capsule(p.w(root), p.w(mid), 0.035, 0.045, COAT);
        r.capsule(p.w(mid), p.w(tip), 0.040, 0.016, SOCKS);
        for (int k = 0; k < 7; k++) {
            V at = root.lerp(mid, 0.3 + 0.10 * k), end = mid.lerp(tip, 0.12 * k);
            tuft(r, p, at, end.add(V.of(0.016 * (k % 2 == 0 ? 1 : -1), -0.060 + 0.030 * p.stream, -0.020)), 0.034, k > 3 ? SOCKS : COAT);
        }
        r.capsule(p.w(p.neck), p.w(p.head), 0.085, 0.065, COAT);
        r.sphere(p.w(p.head), 0.078, COAT);
        r.capsule(p.onHead(0, 0.0, 0.03), p.onHead(0, -0.004, 0.125), 0.046, 0.027, SOCKS);
        r.capsule(p.onHead(0, -0.026, 0.03), p.onHead(0, -0.024, 0.108), 0.028, 0.016, SOCKS);
        r.capsule(p.onHead(0, 0.072, 0.0), p.onHead(0, 0.044, 0.055), 0.013, 0.016, SOCKS);
        r.sphere(p.onHead(0, 0.004, 0.145), 0.019, NOSE);
        eye(r, p, 0.043, 0.030, 0.056, 0.0125, DARK_EYE, COAT);
        // A bit of red tongue.
        r.capsule(p.onHead(0.006, -0.036, 0.100), p.onHead(0.010, -0.058, 0.118), 0.0115, 0.0095, COMB);
        for (int e = -1; e <= 1; e += 2) {
            double back = 0.03 * p.stream + 0.03 * p.ear(e);
            V prick = V.of(e * 0.065, 0.115 - back, -0.025 - back);
            r.capsule(p.onHead(e * 0.045, 0.055, -0.02), p.onHead(prick.x, prick.y, prick.z), 0.026, 0.014, COAT);
            r.capsule(p.onHead(prick.x, prick.y, prick.z), p.onHead(e * 0.075, 0.09 - back, 0.02 - back), 0.014, 0.008, COAT);
        }
    }

    // ---------------------------------------------------------------- birds

    /** Frames in a wingbeat, and in a bout of pecking on the ground. */
    public static final int BIRD_FLY_FRAMES = 12;
    /** Ticks of the wing beat's clock to one full beat. */
    public static final int BIRD_FLY_CYCLE = 6;
    /** Index stride of the bird sheet. */
    public static final int BIRD_STRIDE = 12;
    public static final int BIRD_REST_FRAMES = 4;
    /** Height of a flying bird's body above the sprite's anchor. */
    public static final double BIRD_FLY_Y = 0.35;

    private static final Mat STARLING = Mat.paint((x, y, z, nx, ny, nz, out) -> {
        // Dark, oily plumage flecked with pale spots.
        double fleck = Math.sin(x * 173 + Math.sin(z * 131) * 3) * Math.sin(y * 157 + Math.sin(x * 97) * 3);
        double k = fleck > 0.82 ? 1.9 : 1.0;
        out[0] = 0.16 * k;
        out[1] = 0.15 * k;
        out[2] = 0.17 * k;
    });
    private static final Mat STARLING_WING = Mat.of(0x2A2622).as(Mat.Grain.FEATHER);
    private static final Mat DOVE = Mat.of(0xE9E9EE).as(Mat.Grain.FEATHER);
    private static final Mat DOVE_WING = Mat.of(0xD2D4DE).as(Mat.Grain.FEATHER);
    private static final Mat CROW = Mat.of(0x22222A).as(Mat.Grain.FEATHER);
    private static final Mat CROW_WING = Mat.of(0x101014).as(Mat.Grain.FEATHER);
    private static final Mat BILL_YELLOW = Mat.of(0xC8A030);
    private static final Mat BILL_BLACK = Mat.of(0x1A1A1A);
    private static final Mat BIRD_LEG = Mat.of(0x5A4030);

    /** Tail strokes in a leaping fish's wriggle. */
    public static final int FISH_FRAMES = 6;

    private static final Mat FISH = Mat.paint((x, y, z, nx, ny, nz, out) -> {
        // Dark back, silver flank, pale belly, and a glint of scales.
        double up = Math.max(-1, Math.min(1, ny));
        double k = 0.5 + 0.5 * up;
        double row = Math.floor(y / 0.022), a = (x - z) / 0.040 + ((long) row & 1) * 0.5, u = a - Math.floor(a) - 0.5, v = y / 0.022 - row - 0.5;
        double scale = u * u + v * v > 0.20 ? 0.82 : 1.06 + 0.10 * v;
        // Spots along the back, like a trout's.
        if (up > 0.05 && Math.sin((x - z) * 61 + y * 40) * Math.sin(y * 97 - (x - z) * 17) > 0.80) {
            scale *= 0.55;
        }
        out[0] = (0.86 - 0.58 * k) * scale;
        out[1] = (0.90 - 0.48 * k) * scale;
        out[2] = (0.95 - 0.38 * k) * scale;
    });
    private static final Mat FISH_FIN = Mat.of(0x6E8696);
    private static final Mat FISH_EYE = Mat.of(0x14161C);

    /**
     * A fish out of the water, seen from the side and lying level: the
     * drawing turns it along its leap. Its tail beats from side to side.
     */
    public static void fish(Raster r, int frame, boolean left) {
        r.castShadow = false;
        V fwd = View.RIGHT.mul(left ? -1 : 1);
        V side = V.UP.cross(fwd).norm();
        double ph = frame / (double) FISH_FRAMES * 2 * Math.PI;
        // Built of rings along a spine that bends more toward the tail.
        int rings = 26, round = 18;
        V[][] p = new V[rings + 1][round + 1], n = new V[rings + 1][round + 1];
        V tail = V.ZERO;
        for (int i = 0; i <= rings; i++) {
            double u = i / (double) rings;
            double along = 0.44 - 0.80 * u;
            double bend = 0.16 * u * u * Math.sin(ph - u * 1.6);
            double tall = 0.17 * Math.pow(Math.sin(Math.PI * Math.min(1, 0.06 + u * 0.88)), 0.8) + 0.012;
            V c = fwd.mul(along).add(side, bend);
            tail = c;
            for (int j = 0; j <= round; j++) {
                double a = Math.PI * 2 * j / round;
                V out = V.UP.mul(Math.sin(a) * tall).add(side, Math.cos(a) * tall * 0.55);
                p[i][j] = c.add(out);
                n[i][j] = V.UP.mul(Math.sin(a) * 0.7).add(side, Math.cos(a)).norm();
            }
        }
        for (int i = 0; i < rings; i++) {
            for (int j = 0; j < round; j++) {
                r.triangle(p[i][j], p[i + 1][j], p[i + 1][j + 1], n[i][j], n[i + 1][j], n[i + 1][j + 1], FISH);
                r.triangle(p[i][j], p[i + 1][j + 1], p[i][j + 1], n[i][j], n[i + 1][j + 1], n[i][j + 1], FISH);
            }
        }
        V sweep = fwd.mul(-0.20).add(side, 0.14 * Math.sin(ph - 2.0));
        V root = tail.add(fwd, 0.03), lit = View.TOWARD;
        r.triangle(root, tail.add(sweep).add(V.UP, 0.17), tail.add(sweep.mul(0.55)), lit, lit, lit, FISH_FIN);
        r.triangle(root, tail.add(sweep).add(V.UP, -0.15), tail.add(sweep.mul(0.55)), lit, lit, lit, FISH_FIN);
        r.triangle(fwd.mul(0.10).add(V.UP, 0.15), fwd.mul(-0.10).add(V.UP, 0.27), fwd.mul(-0.16).add(V.UP, 0.12),
                lit, lit, lit, FISH_FIN);
        // Rays in the fins, the gill, a fin at the breast and one under the belly.
        for (int i = 0; i < 6; i++) {
            double u = i / 5.0;
            r.capsule(root, tail.add(sweep).add(V.UP, 0.165 - 0.315 * u).lerp(tail.add(sweep.mul(0.55)), 0.5 - Math.abs(u - 0.5)), 0.007, 0.003, FISH_FIN.shade(0.72));
            r.capsule(fwd.mul(0.09 - 0.24 * u).add(V.UP, 0.145), fwd.mul(-0.09 - 0.06 * u).add(V.UP, 0.262 - 0.13 * u), 0.006, 0.003, FISH_FIN.shade(0.72));
        }
        for (int e = -1; e <= 1; e += 2) {
            for (int i = 0; i < 6; i++) {
                double a = -1.1 + 0.44 * i, b = a + 0.44;
                r.capsule(fwd.mul(0.235 - 0.045 * Math.cos(a)).add(V.UP, 0.095 * Math.sin(a)).add(side, e * (0.082 - 0.03 * Math.abs(a))),
                        fwd.mul(0.235 - 0.045 * Math.cos(b)).add(V.UP, 0.095 * Math.sin(b)).add(side, e * (0.082 - 0.03 * Math.abs(b))), 0.007, FISH_FIN.shade(0.6));
            }
            r.triangle(fwd.mul(0.17).add(V.UP, -0.03).add(side, e * 0.095), fwd.mul(0.02).add(V.UP, -0.02).add(side, e * 0.15), fwd.mul(0.04).add(V.UP, -0.10).add(side, e * 0.13), lit, lit, lit, FISH_FIN);
        }
        r.triangle(fwd.mul(-0.06).add(V.UP, -0.14), fwd.mul(-0.20).add(V.UP, -0.22), fwd.mul(-0.20).add(V.UP, -0.10), lit, lit, lit, FISH_FIN);
        r.capsule(fwd.mul(0.435).add(V.UP, -0.012), fwd.mul(0.375).add(V.UP, -0.035).add(side, 0.03), 0.007, FISH_EYE);
        V eye = fwd.mul(0.33).add(V.UP, 0.035);
        r.sphere(eye.add(side, 0.052), 0.030, Mat.of(0xD8C070));
        r.sphere(eye.add(side, -0.052), 0.030, Mat.of(0xD8C070));
        r.sphere(eye.add(side, 0.06), 0.022, FISH_EYE);
        r.sphere(eye.add(side, -0.06), 0.022, FISH_EYE);
        r.castShadow = true;
    }

    /** One flat triangle of a wing, lit as if seen from its upper side. */
    private static void blade(Raster r, java.util.function.Function<V, V> w, V a, V b, V c, Mat m) {
        V p0 = w.apply(a), p1 = w.apply(b), p2 = w.apply(c);
        V n = p1.sub(p0).cross(p2.sub(p0)).norm();
        if (n.y < 0) {
            n = n.mul(-1);
        }
        r.triangle(p0, p1, p2, n, n, n, m);
    }

    /** One feather, lying flat: a vane tapering to a rounded end, and the shaft down the middle of a large one. */
    private static void feather(Raster r, java.util.function.Function<V, V> w, V root, V way, double len, double wide, Mat m, Mat end, double from) {
        V d = way.norm(), across = V.of(d.z, 0, -d.x).norm().mul(wide * 0.5);
        V a = root.add(d, len * from), b = root.add(d, len * 0.86), tip = root.add(d, len);
        V foot = across.mul(0.55);
        blade(r, w, root.add(foot), a.add(across), a.sub(across), m);
        blade(r, w, root.add(foot), a.sub(across), root.sub(foot), m);
        blade(r, w, a.add(across), b.add(across.mul(0.92)), b.sub(across.mul(0.92)), end);
        blade(r, w, a.add(across), b.sub(across.mul(0.92)), a.sub(across), end);
        blade(r, w, b.add(across.mul(0.92)), tip.add(across.mul(0.25)), b.sub(across.mul(0.92)), end);
        blade(r, w, tip.add(across.mul(0.25)), tip.sub(across.mul(0.25)), b.sub(across.mul(0.92)), end);
        if (wide > 0.045) {
            r.capsule(w.apply(root.add(V.UP, 0.003)), w.apply(b.add(V.UP, 0.003)), 0.0045, 0.002, end.shade(1.5));
        }
    }

    /**
     * A spread wing, feather by feather: the secondaries hang back from the
     * arm, the primaries fan out from the hand, and shorter coverts lie over
     * the roots of both.
     *
     * @param s     shoulder, then the wrist and the end of the hand, along the front edge
     * @param chord length of the feathers at the shoulder and at the wrist
     * @param hand  length of the longest primary
     * @param dark  from where along a primary it is of the tip's colour; 1 for nowhere
     * @param slit  how far the fingers stand apart, 0 closed
     */
    private static void plumage(Raster r, java.util.function.Function<V, V> w, V s, V wrist, V end, double chord0, double chord1, double hand,
                                int arm, int fingers, Mat coverts, Mat flight, Mat tip, double dark, double slit) {
        V back = V.of(0, 0, -1), out = end.sub(wrist).norm();
        double thick = 0.09 * chord0;
        double pitch = wrist.sub(s).len() / arm;
        for (int i = 0; i < arm; i++) {
            double u = (i + 0.3) / arm;
            Mat m = flight.shade(i % 2 == 0 ? 1.0 : 0.86);
            feather(r, w, s.lerp(wrist, u), back.add(out, 0.05 + 0.10 * u), chord0 + (chord1 - chord0) * u, pitch * 1.35, m, m, 0.5);
        }
        for (int i = 0; i < fingers; i++) {
            double u = i / (double) (fingers - 1);
            V way = back.mul(1 - u * 0.93).add(out, 0.12 + 1.05 * u * u + 0.35 * u);
            double len = chord1 + (hand - chord1) * Math.sin(Math.PI * 0.5 * Math.min(1, u * 1.25)) * (u > 0.9 ? 0.94 : 1);
            V root = wrist.lerp(end, 0.55 * u);
            // Lifted at the ends by the air they press on.
            V lift = V.of(0, 0.04 * slit * u, 0);
            Mat m = flight.shade(i % 2 == 0 ? 0.98 : 0.84);
            feather(r, w, root, way.add(lift), len, (hand * 0.19) * (1 - 0.35 * slit * u), m, dark < 1 ? tip.shade(i % 2 == 0 ? 1.1 : 0.9) : m, dark < 1 ? dark : 0.5);
        }
        for (int row = 0; row < 2; row++) {
            int n = arm + 1 + row * 2;
            for (int i = 0; i < n; i++) {
                double u = (i + 0.5) / n;
                V root = u < 0.72 ? s.lerp(wrist, u / 0.72) : wrist.lerp(end, (u - 0.72) / 0.28 * 0.45);
                double len = (chord0 + (chord1 - chord0) * Math.min(1, u)) * (row == 0 ? 0.56 : 0.32);
                Mat m = coverts.shade((row == 0 ? 0.94 : 1.08) * (i % 2 == 0 ? 1.03 : 0.93));
                feather(r, w, root.add(V.of(0, 0.006 + 0.006 * row, 0.004)), back.add(out, 0.10 + 0.55 * Math.max(0, u - 0.6)), len, pitch * 1.25, m, m, 0.5);
            }
        }
        // The arm itself, rounded over with small feathers.
        r.capsule(w.apply(s), w.apply(wrist), thick, thick * 0.72, coverts.shade(1.05));
        r.capsule(w.apply(wrist), w.apply(wrist.lerp(end, 0.62)), thick * 0.72, thick * 0.30, coverts.shade(1.02));
    }

    /** A spread tail: feathers side by side, the outer ones aslant. */
    private static void fan(Raster r, java.util.function.Function<V, V> w, V root, double len, double half, int n, Mat m, Mat end, double from) {
        for (int i = 0; i < n; i++) {
            // From the outside in, so that the middle ones lie on top.
            int k = i % 2 == 0 ? i / 2 : n - 1 - i / 2;
            double u = 2.0 * k / (n - 1) - 1;
            V way = V.of(Math.sin(u * half), 0, -Math.cos(u * half));
            feather(r, w, root.add(V.of(u * len * 0.06, 0.002 * (1 - Math.abs(u)), 0)), way, len * (1 - 0.10 * Math.abs(u)), len * half * 2.5 / n + 0.010,
                    m.shade(k % 2 == 0 ? 1.0 : 0.87), end.shade(k % 2 == 0 ? 1.0 : 0.87), from);
        }
    }

    /** A foot: three toes before and one behind, webbed or not. */
    private static void toes(Raster r, java.util.function.Function<V, V> w, V heel, double len, Mat m, boolean webbed) {
        V last = null;
        for (int t = -1; t <= 1; t++) {
            V tip = heel.add(V.of(t * len * 0.55, -0.004, len * (1 - 0.15 * Math.abs(t))));
            r.capsule(w.apply(heel), w.apply(tip), 0.0075, 0.005, m);
            if (webbed && last != null) {
                blade(r, w, heel, last.lerp(heel, 0.08), tip.lerp(heel, 0.08), m.shade(0.86));
            }
            last = tip;
        }
        r.capsule(w.apply(heel), w.apply(heel.add(V.of(0, -0.003, -len * 0.5))), 0.0065, 0.004, m);
    }

    /**
     * A small bird, a starling or a crow, either on the wing or on the
     * ground. On the wing it is drawn high above its anchor and casts no
     * shadow of its own: the flock's shadows are laid on the ground
     * separately, where they belong.
     */
    public static void bird(Raster r, boolean crow, boolean flying, int frame, int direction) {
        bird(r, crow, false, flying, frame, direction);
    }

    /** @param dove a white courier pigeon, of a crow's build but a small bird's size */
    public static void bird(Raster r, boolean crow, boolean dove, boolean flying, int frame, int direction) {
        V fwd = View.facing(direction);
        V left = V.UP.cross(fwd).norm();
        double k = crow ? 1.35 : 1.0;
        Mat body = dove ? DOVE : crow ? CROW : STARLING;
        Mat wing = dove ? DOVE_WING : crow ? CROW_WING : STARLING_WING;
        java.util.function.Function<V, V> w = p -> left.mul(p.x * k).add(V.UP, p.y * k).add(fwd, p.z * k);
        java.util.function.Function<V, V> d = p -> left.mul(p.x * k).add(V.UP, p.y * k).add(fwd, p.z * k);
        if (flying) {
            r.castShadow = false;
            double ph = frame / (double) BIRD_FLY_FRAMES * 2 * Math.PI;
            double y = BIRD_FLY_Y / k;
            double flap = 0.85 * Math.sin(ph);
            // Body bobs against the beat, as it does in life.
            y -= 0.02 * Math.sin(ph);
            r.ellipsoid(w.apply(V.of(0, y, 0)), d.apply(V.of(0.07, 0, 0)), d.apply(V.of(0, 0.06, 0)),
                    d.apply(V.of(0, 0, 0.17)), body);
            r.sphere(w.apply(V.of(0, y + 0.02, 0.16)), 0.06 * k, body);
            r.capsule(w.apply(V.of(0, y + 0.015, 0.21)), w.apply(V.of(0, y, crow ? 0.30 : 0.27)),
                    0.022 * k, 0.006 * k, crow ? BILL_BLACK : BILL_YELLOW);
            // A glint in the eye, a rounded brow, and the tail spread behind.
            for (int side = -1; side <= 1; side += 2) {
                r.sphere(w.apply(V.of(side * 0.043, y + 0.035, 0.195)), 0.013 * k, FOWL_EYE);
                r.sphere(w.apply(V.of(side * 0.046, y + 0.040, 0.198)), 0.005 * k, Mat.of(0xE8E8E8));
            }
            r.ellipsoid(w.apply(V.of(0, y - 0.012, 0.075)), d.apply(V.of(0.058, 0, 0)), d.apply(V.of(0, 0.052, 0)), d.apply(V.of(0, 0, 0.085)), body.shade(dove ? 1.02 : 1.25));
            fan(r, w, V.of(0, y + 0.006, -0.13), crow ? 0.165 : dove ? 0.155 : 0.125, crow ? 0.34 : dove ? 0.52 : 0.26, dove ? 9 : 7, wing, dove ? wing.shade(0.90) : wing, 0.6);
            for (int side = -1; side <= 1; side += 2) {
                // Each wing a flat, swept blade in two panels, the outer one
                // lagging the inner on the beat so the wing bends rather than
                // flips like a board; a crow's tip is broad and fingered, a
                // starling's narrow and pointed.
                double a1 = flap;
                double a2 = flap + 0.45 * Math.sin(ph - 0.9);
                double span1 = 0.15, span2 = crow ? 0.20 : 0.18;
                V shoulderF = V.of(side * 0.05, y + 0.025, 0.07);
                V out1 = V.of(side * Math.cos(a1), Math.sin(a1), 0.12).mul(span1);
                V wrist = shoulderF.add(out1);
                V out2 = V.of(side * Math.cos(a2), Math.sin(a2), 0).mul(span2 * 0.62);
                V end = wrist.add(out2).add(V.of(0, 0, crow ? -0.015 : -0.045));
                plumage(r, w, shoulderF, wrist, end, 0.135, crow ? 0.145 : 0.125, crow ? 0.185 : 0.165, 5, crow ? 7 : 6, body.shade(crow ? 1.25 : dove ? 1.0 : 1.35),
                        wing, wing, 1, crow ? 1 : 0.15);
            }
            r.castShadow = true;
            return;
        }
        // On the ground: hopping and pecking. Frames 1 and 2 have the head
        // down at the soil, frame 3 a small hop.
        double hop = frame == 3 ? 0.04 : 0.0;
        double y = 0.11 + hop;
        boolean peck = frame == 1 || frame == 2;
        for (int side = -1; side <= 1; side += 2) {
            r.capsule(w.apply(V.of(side * 0.025, y - 0.03, 0.0)), w.apply(V.of(side * 0.03, hop, 0.02)),
                    0.008 * k, 0.006 * k, BIRD_LEG);
            toes(r, w, V.of(side * 0.03, hop + 0.008, 0.02), 0.040, BIRD_LEG, false);
        }
        double tilt = peck ? 0.35 : 0.0;
        r.ellipsoid(w.apply(V.of(0, y + 0.03, 0)), d.apply(V.of(0.06, 0, 0)),
                d.apply(V.of(0, 0.055, -0.02 - tilt * 0.05)), d.apply(V.of(0, -tilt * 0.04, 0.12)), body);
        for (int side = -1; side <= 1; side += 2) {
            // Folded wings along the flanks, the long feathers crossed over the tail.
            r.ellipsoid(w.apply(V.of(side * 0.045, y + 0.045, 0.00)), d.apply(V.of(0.018, 0, 0)),
                    d.apply(V.of(0, 0.032, 0)), d.apply(V.of(0, 0.01, 0.075)), body.shade(crow ? 1.3 : 1.4));
            for (int i = 0; i < 5; i++) {
                double u = i / 4.0;
                r.capsule(w.apply(V.of(side * (0.058 - 0.006 * u), y + 0.060 - 0.034 * u, 0.02 - 0.02 * u)), w.apply(V.of(side * (0.014 + 0.010 * u), y + 0.062 - 0.010 * u + tilt * 0.03, -0.165 + 0.045 * u)),
                        0.011 * k, 0.006 * k, wing.shade(i % 2 == 0 ? 1.0 : 1.35));
            }
        }
        for (int i = -2; i <= 2; i++) {
            r.capsule(w.apply(V.of(0.008 * i, y + 0.045 + tilt * 0.02, -0.10)), w.apply(V.of(0.015 * i, y + 0.052 + tilt * 0.05, -0.215 + 0.008 * Math.abs(i))), 0.012 * k, 0.009 * k, wing.shade(i % 2 == 0 ? 1.0 : 1.3));
        }
        V head = peck ? V.of(0, 0.07, 0.15) : V.of(0, y + 0.10, 0.11);
        r.capsule(w.apply(V.of(0, y + 0.045, 0.075)), w.apply(head), 0.045 * k, 0.040 * k, body);
        r.sphere(w.apply(head), 0.05 * k, body);
        for (int side = -1; side <= 1; side += 2) {
            r.sphere(w.apply(head.add(V.of(side * 0.036, 0.012, 0.026))), 0.011 * k, FOWL_EYE);
            r.sphere(w.apply(head.add(V.of(side * 0.040, 0.016, 0.029))), 0.0045 * k, Mat.of(0xE8E8E8));
        }
        V bill = peck ? V.of(0, 0.015, 0.2) : head.add(V.of(0, -0.01, crow ? 0.1 : 0.08));
        r.capsule(w.apply(head.add(V.of(0, 0, 0.03))), w.apply(bill), 0.018 * k, 0.005 * k,
                crow ? BILL_BLACK : BILL_YELLOW);
    }

    // ----------------------------------------------------- gulls, ducks, eagles

    /** The bigger birds, each a creature of its own country. */
    public enum Fowl {
        GULL, DRAKE, DUCK, EAGLE;

        /** Half the span of its wings, in world units; the measure of its canvas. */
        public double reach() {
            return this == EAGLE ? 1.30 : this == GULL ? 0.78 : 0.56;
        }
    }

    /** Frames of a fowl: the beat, a glide, and what it does when it is down; an eagle leans to either side instead. */
    public static final int FOWL_BEAT = 10, FOWL_GLIDE = 10, FOWL_AFLOAT = 11, FOWL_LOOKS = 12, FOWL_STANDS = 13,
            FOWL_PREENS = 14, FOWL_CALLS = 15, FOWL_FRAMES = 16;
    /** A duck feeding with its tail in the air, its feet paddling. */
    public static final int FOWL_DABBLES = 13;
    public static final int EAGLE_LEFT = 11, EAGLE_RIGHT = 12, EAGLE_FRAMES = 13;

    private static final Mat GULL_WHITE = Mat.of(0xEDEEF0).as(Mat.Grain.FEATHER), GULL_GREY = Mat.of(0x9AA6B2).as(Mat.Grain.FEATHER), GULL_TIP = Mat.of(0x24262C);
    private static final Mat GULL_BILL = Mat.of(0xD8A828), GULL_LEG = Mat.of(0xC98A70), FOWL_EYE = Mat.of(0x101014);
    private static final Mat DRAKE_BODY = Mat.of(0xA8A49C).as(Mat.Grain.FEATHER), DRAKE_WING = Mat.of(0x7E7468).as(Mat.Grain.FEATHER), DRAKE_HEAD = Mat.of(0x1E5A3C);
    private static final Mat DRAKE_BREAST = Mat.of(0x5E3626).as(Mat.Grain.FEATHER), DUCK_BILL = Mat.of(0xB8A040), SPECULUM = Mat.of(0x3A56A0);
    private static final Mat DUCK_BROWN = Mat.paint((x, y, z, nx, ny, nz, out) -> {
        double k = 1.0 + 0.28 * Math.sin(x * 61 + Math.sin(z * 47) * 2) * Math.sin(z * 53 + y * 31);
        out[0] = 0.47 * k;
        out[1] = 0.35 * k;
        out[2] = 0.23 * k;
    });
    private static final Mat DUCK_WING = Mat.of(0x5E4834).as(Mat.Grain.FEATHER);
    private static final Mat EAGLE_BROWN = Mat.of(0x4E3622).as(Mat.Grain.FEATHER), EAGLE_WING = Mat.of(0x3C2A1C).as(Mat.Grain.FEATHER), EAGLE_TIP = Mat.of(0x1E1712);
    private static final Mat EAGLE_NAPE = Mat.of(0xA87C42).as(Mat.Grain.FEATHER), EAGLE_BILL = Mat.of(0xC8A440);

    /** One of the {@link Fowl}, in the air (drawn {@link #BIRD_FLY_Y} over its anchor), afloat or on its feet. */
    public static void fowl(Raster r, Fowl kind, int frame, int direction) {
        V fwd = View.facing(direction), left = V.UP.cross(fwd).norm();
        java.util.function.Function<V, V> w = p -> left.mul(p.x).add(V.UP, p.y).add(fwd, p.z);
        boolean gull = kind == Fowl.GULL, eagle = kind == Fowl.EAGLE, drake = kind == Fowl.DRAKE;
        Mat body = gull ? GULL_WHITE : eagle ? EAGLE_BROWN : drake ? DRAKE_BODY : DUCK_BROWN;
        Mat wing = gull ? GULL_GREY : eagle ? EAGLE_WING : drake ? DRAKE_WING : DUCK_WING;
        Mat head = gull ? GULL_WHITE : eagle ? EAGLE_NAPE : drake ? DRAKE_HEAD : DUCK_BROWN;
        Mat bill = gull ? GULL_BILL : eagle ? EAGLE_BILL : DUCK_BILL;
        double big = eagle ? 1.55 : gull ? 1.0 : 0.95;
        r.castShadow = false;
        if (frame <= FOWL_GLIDE || eagle) {
            aloft(r, w, kind, frame, body, wing, head, bill, big);
            r.castShadow = true;
            return;
        }
        if (!gull && frame >= FOWL_DABBLES) {
            // Tail up, head under: only the after half shows, tipping as it paddles.
            double tip = 0.05 * (frame - FOWL_DABBLES - 1);
            V rump = V.of(0, 0.27, -0.04 + tip), root = V.of(0, 0.02, 0.05);
            r.capsule(w.apply(root), w.apply(root.lerp(rump, 0.6)), 0.115, 0.085, body);
            r.capsule(w.apply(root.lerp(rump, 0.6)), w.apply(rump), 0.085, 0.02, drake ? GULL_TIP : wing);
            for (int e = -1; e <= 1; e += 2) {
                double kick = 0.03 * Math.cos((frame + (e > 0 ? 1 : 0)) * Math.PI);
                r.capsule(w.apply(V.of(e * 0.06, 0.12, -0.10)), w.apply(V.of(e * 0.08, 0.10 + kick, -0.20)), 0.012, 0.020, BILL_YELLOW);
            }
            r.castShadow = true;
            return;
        }
        boolean stands = gull && frame >= FOWL_STANDS;
        double y = stands ? 0.27 : 0.08;
        if (stands) {
            for (int e = -1; e <= 1; e += 2) {
                r.capsule(w.apply(V.of(e * 0.045, y - 0.05, 0)), w.apply(V.of(e * 0.05, 0.01, 0.02)), 0.012, 0.012, GULL_LEG);
                toes(r, w, V.of(e * 0.05, 0.012, 0.02), 0.060, GULL_LEG, true);
            }
        }
        r.ellipsoid(w.apply(V.of(0, y + 0.03, 0)), w.apply(V.of(0.115, 0, 0)), w.apply(V.of(0, 0.105, 0.01)),
                w.apply(V.of(0, 0.03, 0.27)), body);
        if (drake) {
            r.sphere(w.apply(V.of(0, y + 0.04, 0.17)), 0.095, DRAKE_BREAST);
        }
        for (int e = -1; e <= 1; e += 2) {
            r.ellipsoid(w.apply(V.of(e * 0.075, y + 0.075, -0.06)), w.apply(V.of(0.045, 0, 0)), w.apply(V.of(0, 0.065, 0)),
                    w.apply(V.of(0, 0.015, 0.22)), wing);
            // Rows of coverts on the folded wing, then the long feathers over the rump.
            for (int row = 0; row < 3; row++) {
                for (int i = 0; i < 5; i++) {
                    double z = 0.09 - 0.055 * i - 0.02 * row, up = y + 0.128 - 0.030 * row;
                    r.ellipsoid(w.apply(V.of(e * (0.070 + 0.018 * row), up, z)), w.apply(V.of(0.012, 0.004, 0)), w.apply(V.of(0, 0.019, 0)), w.apply(V.of(0, 0.004, 0.036)),
                            wing.shade((row == 2 ? 0.84 : 1.10 - 0.05 * row) * ((i + row) % 2 == 0 ? 1.05 : 0.94)));
                }
            }
            for (int i = 0; i < 4; i++) {
                double u = i / 3.0;
                r.capsule(w.apply(V.of(e * (0.075 - 0.008 * i), y + 0.115 - 0.030 * u, -0.12)), w.apply(V.of(e * (0.016 + 0.016 * u), y + 0.118 - 0.018 * u, -0.36 + 0.05 * u)), 0.017, 0.007,
                        gull ? GULL_TIP.shade(i % 2 == 0 ? 1 : 1.5) : wing.shade(i % 2 == 0 ? 0.78 : 0.95));
            }
            if (gull) {
                for (int i = 0; i < 2; i++) {
                    r.sphere(w.apply(V.of(e * (0.020 + 0.008 * i), y + 0.126 - 0.008 * i, -0.345 + 0.05 * i)), 0.009, GULL_WHITE);
                }
            } else {
                for (int k = -1; k <= 1; k += 2) {
                    r.capsule(w.apply(V.of(e * 0.106, y + 0.070, -0.13 + k * 0.032)), w.apply(V.of(e * 0.098, y + 0.040, -0.13 + k * 0.032)), 0.008, GULL_WHITE);
                }
                r.sphere(w.apply(V.of(e * 0.108, y + 0.07, -0.13)), 0.030, SPECULUM);
            }
        }
        r.capsule(w.apply(V.of(0, y + 0.07, -0.22)), w.apply(V.of(0, y + 0.10, -0.34)), 0.05, 0.02, gull ? GULL_WHITE : drake ? GULL_TIP : wing);
        fan(r, w, V.of(0, y + 0.092, -0.25), 0.115, 0.38, 7, gull ? GULL_WHITE : drake ? GULL_WHITE : wing, gull ? GULL_WHITE : drake ? GULL_WHITE : wing, 0.6);
        if (drake) {
            // Two black feathers curled up over the tail.
            for (int e = -1; e <= 1; e += 2) {
                r.capsule(w.apply(V.of(e * 0.012, y + 0.11, -0.28)), w.apply(V.of(e * 0.014, y + 0.155, -0.33)), 0.011, 0.009, GULL_TIP);
                r.capsule(w.apply(V.of(e * 0.014, y + 0.155, -0.33)), w.apply(V.of(e * 0.014, y + 0.175, -0.29)), 0.009, 0.005, GULL_TIP);
            }
        }
        // The head: level, turned aside, down in the back feathers, or thrown up to cry.
        double turn = frame == FOWL_LOOKS ? 0.9 : frame == FOWL_PREENS ? 2.4 : 0;
        V neck = V.of(0, y + 0.10, 0.17);
        V at = frame == FOWL_PREENS ? V.of(0.05, y + 0.18, 0.10) : frame == FOWL_CALLS ? V.of(0, y + 0.27, 0.27)
                : V.of(0, y + (gull ? 0.23 : 0.25), 0.22);
        V look = V.of(Math.sin(turn), frame == FOWL_CALLS ? 0.75 : -0.12, Math.cos(turn)).norm();
        r.capsule(w.apply(neck), w.apply(at), 0.065, 0.050, head);
        if (drake) {
            r.sphere(w.apply(neck.lerp(at, 0.30)), 0.068, GULL_WHITE);
        }
        r.sphere(w.apply(at), 0.066, head);
        r.capsule(w.apply(at.add(look, 0.04)), w.apply(at.add(look, gull ? 0.155 : 0.17)), gull ? 0.022 : 0.030, gull ? 0.010 : 0.026, bill);
        V side = V.UP.cross(look).norm();
        for (int e = -1; e <= 1; e += 2) {
            V eye = at.add(look, 0.035).add(side, e * 0.052).add(V.UP, 0.018);
            if (gull) {
                r.sphere(w.apply(eye.add(side, -e * 0.004)), 0.017, Mat.of(0xE8C848));
            } else if (!drake) {
                r.capsule(w.apply(at.add(look, -0.04).add(side, e * 0.050).add(V.UP, 0.016)), w.apply(at.add(look, 0.06).add(side, e * 0.030).add(V.UP, 0.010)), 0.010, DUCK_WING.shade(0.6));
            }
            r.sphere(w.apply(eye), 0.013, FOWL_EYE);
            r.sphere(w.apply(eye.add(V.UP, 0.005).add(side, e * 0.008)), 0.005, Mat.of(0xF0F0F0));
            // Nostril, and the red spot under a gull's bill.
            r.sphere(w.apply(at.add(look, 0.085).add(side, e * 0.018).add(V.UP, 0.012)), 0.006, FOWL_EYE);
        }
        if (gull) {
            r.sphere(w.apply(at.add(look, 0.128).add(V.UP, -0.012)), 0.010, Mat.of(0xC03828));
        } else {
            // A duck's bill is flat, with a dark nail at its end.
            r.ellipsoid(w.apply(at.add(look, 0.145)), w.apply(side.mul(0.036)), w.apply(V.UP.mul(0.012)), w.apply(look.mul(0.040)), bill);
            r.sphere(w.apply(at.add(look, 0.182)), 0.009, FOWL_EYE);
        }
        r.castShadow = true;
    }

    private static void aloft(Raster r, java.util.function.Function<V, V> w, Fowl kind, int frame, Mat body, Mat wing,
                              Mat head, Mat bill, double big) {
        boolean gull = kind == Fowl.GULL, eagle = kind == Fowl.EAGLE;
        boolean beats = frame < FOWL_BEAT;
        double ph = frame / (double) FOWL_BEAT * 2 * Math.PI;
        double y = BIRD_FLY_Y - (beats ? 0.03 * big * Math.sin(ph) : 0);
        double lean = eagle && frame == EAGLE_LEFT ? -0.42 : eagle && frame == EAGLE_RIGHT ? 0.42 : 0;
        r.ellipsoid(w.apply(V.of(0, y, 0)), w.apply(V.of(0.085 * big, 0, 0)), w.apply(V.of(0, 0.075 * big, 0)),
                w.apply(V.of(0, 0, 0.24 * big)), body);
        // A duck flies with its neck stretched out before it.
        double reach = gull ? 0.25 : eagle ? 0.24 * big : 0.36;
        r.capsule(w.apply(V.of(0, y, 0.14 * big)), w.apply(V.of(0, y + 0.02, reach)), 0.055 * big, 0.045 * big, head);
        r.sphere(w.apply(V.of(0, y + 0.02, reach)), 0.055 * big, head);
        r.capsule(w.apply(V.of(0, y + 0.015, reach + 0.04 * big)), w.apply(V.of(0, y - (eagle ? 0.03 : 0), reach + 0.12 * big)),
                0.022 * big, 0.010 * big, bill);
        V throat = V.of(0, y - 0.012 * big, 0.075 * big);
        r.ellipsoid(w.apply(throat), w.apply(V.of(0.072 * big, 0, 0)), w.apply(V.of(0, 0.066 * big, 0)), w.apply(V.of(0, 0, 0.13 * big)), kind == Fowl.DRAKE ? DRAKE_BREAST : body.shade(gull ? 1.0 : 1.12));
        if (kind == Fowl.DRAKE) {
            r.capsule(w.apply(V.of(0, y + 0.012, 0.215)), w.apply(V.of(0, y + 0.014, 0.235)), 0.054, GULL_WHITE);
        }
        for (int e = -1; e <= 1; e += 2) {
            V eye = V.of(e * 0.042 * big, y + 0.02 + 0.018 * big, reach + 0.028 * big);
            r.sphere(w.apply(eye), 0.012 * big, FOWL_EYE);
            r.sphere(w.apply(eye.add(V.of(e * 0.004, 0.005, 0.002))), 0.005 * big, Mat.of(eagle ? 0xF0C040 : 0xF0F0F0));
            // Feet tucked back under the tail; an eagle's talons in their feathered hose.
            r.capsule(w.apply(V.of(e * 0.030 * big, y - 0.055 * big, -0.08 * big)), w.apply(V.of(e * 0.034 * big, y - 0.058 * big, -0.19 * big)), 0.020 * big, 0.011 * big, eagle ? EAGLE_BROWN : gull ? GULL_LEG : BILL_YELLOW);
            if (eagle) {
                toes(r, w, V.of(e * 0.053, y - 0.090, -0.295), -0.055, EAGLE_BILL, false);
            }
        }
        if (eagle) {
            // The hook of the bill, and the hackles on the nape.
            r.capsule(w.apply(V.of(0, y - 0.03, reach + 0.185)), w.apply(V.of(0, y - 0.062, reach + 0.180)), 0.014, 0.004, EAGLE_TIP);
            for (int i = 0; i < 9; i++) {
                double a = (i - 4) * 0.32;
                r.capsule(w.apply(V.of(0.070 * Math.sin(a), y + 0.02 + 0.075 * Math.cos(a), reach - 0.02)), w.apply(V.of(0.085 * Math.sin(a), y + 0.015 + 0.085 * Math.cos(a), reach - 0.13)), 0.018, 0.007, EAGLE_NAPE.shade(i % 2 == 0 ? 1.1 : 0.85));
            }
        }
        // The tail, a fan; an eagle's broad and long.
        double fan = eagle ? 0.17 : gull ? 0.09 : 0.06, back = eagle ? 0.62 : 0.36;
        V root = V.of(0, y, -0.18 * big);
        double tail = back - 0.18 * big + 0.03;
        fan(r, w, root.add(V.of(0, 0, 0.03)), tail, Math.atan2(fan, tail), eagle ? 11 : 9, eagle ? EAGLE_WING : gull ? GULL_WHITE : wing, eagle ? EAGLE_TIP : gull ? GULL_WHITE : wing, eagle ? 0.62 : 0.6);
        for (int e = -1; e <= 1; e += 2) {
            double a1, a2;
            if (beats) {
                a1 = 0.10 + (eagle ? 0.50 : gull ? 0.58 : 0.72) * Math.sin(ph);
                a2 = a1 + (gull ? 0.62 : 0.45) * Math.sin(ph - 1.0) - (gull ? 0.10 : 0);
            } else {
                // Gulls sail on wings arched like a bow, eagles on a shallow V.
                a1 = gull ? 0.26 : 0.13;
                a2 = gull ? -0.14 : eagle ? 0.20 : 0.05;
            }
            a1 += e * lean;
            a2 += e * lean;
            double span1 = kind.reach() * (gull ? 0.40 : 0.48), span2 = kind.reach() * (gull ? 0.52 : 0.44);
            double chord = eagle ? 0.40 : gull ? 0.17 : 0.18, sweep = gull ? 0.10 : 0.03;
            V sf = V.of(e * 0.05 * big, y + 0.03, chord * 0.55);
            V in = V.of(e * Math.cos(a1), Math.sin(a1), 0).mul(span1), out = V.of(e * Math.cos(a2), Math.sin(a2), 0).mul(span2);
            V wrist = sf.add(in).add(V.of(0, 0, gull ? 0.05 : eagle ? 0.06 : 0.02));
            V end = wrist.add(out.mul(0.62)).add(V.of(0, 0, -sweep));
            double hand = span2 * (eagle ? 0.72 : 0.68);
            plumage(r, w, sf, wrist, end, chord, chord * (eagle ? 0.98 : 0.92), hand, eagle ? 11 : gull ? 9 : 7, eagle ? 9 : 8, eagle ? EAGLE_BROWN : wing.shade(1.06), wing,
                    gull ? GULL_TIP : EAGLE_TIP, gull ? 0.55 : eagle ? 0.42 : 1, eagle ? 1 : 0.1);
            if (!gull && !eagle) {
                // The blue in the wing, edged with white.
                V a = sf.lerp(wrist, 0.55).add(V.of(0, 0.016, -chord * 0.66)), b = sf.lerp(wrist, 1.0).add(V.of(0, 0.016, -chord * 0.62));
                r.capsule(w.apply(a), w.apply(b), 0.020, SPECULUM);
                r.capsule(w.apply(a.add(V.of(0, 0.002, -0.030))), w.apply(b.add(V.of(0, 0.002, -0.030))), 0.008, GULL_WHITE);
                r.capsule(w.apply(a.add(V.of(0, 0.002, 0.030))), w.apply(b.add(V.of(0, 0.002, 0.030))), 0.008, GULL_WHITE);
            }
            if (gull) {
                // A white hem along the back of the arm.
                for (int i = 0; i < 9; i++) {
                    V p = sf.lerp(wrist, (i + 0.3) / 9.0);
                    r.sphere(w.apply(p.add(V.of(0, 0.004, -chord * 0.95))), 0.013, GULL_WHITE);
                }
            }
        }
    }

    // --------------------------------------------------------------- the yard

    private static final Build PIG = new Build();

    static {
        Build b = PIG;
        b.habit = Habit.SIT;
        b.shake = 0.2;
        b.stand = 0.36;
        b.lie = 0.08;
        b.drop = 0.2;
        b.over = 0.2;
        b.foreX = b.hindX = 0.10;
        b.foreZ = 0.22;
        b.hindZ = -0.26;
        b.step = 0.11;
        b.down = 0.62;
        b.lift = 0.05;
        b.leap = 0.20;
        b.leapDown = 0.40;
        b.leapLift = 0.07;
        b.bounce = 0.05;
        b.rock = 0.10;
        b.knee = 0.02;
        b.hock = -0.04;
        b.nod = 0.02;
        b.neck = V.of(0, 0.10, 0.28);
        b.carry = V.of(0, 0.08, 0.44);
        b.feed = V.of(0, 0.13, 0.46);
        b.sleep = V.of(0.03, 0.10, 0.48);
        b.look = V.of(0, -0.35, 1).norm();
        b.feedLook = V.of(0, -0.75, 0.66).norm();
        b.sleepLook = V.of(0.1, -0.08, 1).norm();
    }

    private static final Mat PIG_HIDE = Mat.paint((x, y, z, nx, ny, nz, out) -> {
        // A rough village pig: pinkish, bristled dark along the back, with mud to the elbows.
        double ridge = Math.max(0, ny - 0.55) * 1.1 * (0.7 + 0.3 * Math.sin(z * 90));
        double mud = Math.max(0, 1 - y / 0.22) * 0.55, k = 1 - 0.55 * Math.min(1, ridge) - mud * 0.6;
        out[0] = 0.76 * k;
        out[1] = 0.53 * k * (1 - 0.10 * mud);
        out[2] = 0.45 * k * (1 - 0.25 * mud);
    }).as(Mat.Grain.COAT);
    private static final Mat PIG_SNOUT = Mat.of(0xC98478);

    /** A pig: long in the snout and lean, as they were before they were bred for bacon. */
    public static void pig(Raster r, Anim anim, int frame, int direction) {
        Pose p = pose(PIG, anim, frame, direction);
        legs(r, p, 0.052, 0.062, 0.034, 0.026, PIG_HIDE, HOOF);
        double by = p.by;
        r.ellipsoid(p.w(V.of(0, by + 0.10, -0.03)), p.d(0.165, 0, 0), p.d(0, 0.165, 0), p.d(0, 0, 0.37 * p.stretch), PIG_HIDE);
        r.sphere(p.w(V.of(0, by + 0.10, -0.24)), 0.155, PIG_HIDE);
        for (int e = -1; e <= 1; e += 2) {
            r.ellipsoid(p.w(V.of(e * 0.080, by + 0.05, 0.20)), p.d(0.080, 0, 0), p.d(0, 0.130, -0.02), p.d(0, 0.02, 0.100), PIG_HIDE);
            r.ellipsoid(p.w(V.of(e * 0.078, by + 0.06, -0.26)), p.d(0.085, 0, 0), p.d(0, 0.140, 0.02), p.d(0, -0.02, 0.120), PIG_HIDE);
        }
        // Bristles along the back, and a black patch or two.
        for (int k = 0; k < 16; k++) {
            V at = V.of(0.012 * (k % 2 == 0 ? 1 : -1), by + 0.250 - 0.0010 * (k - 6) * (k - 6), 0.24 - 0.036 * k);
            tuft(r, p, at, at.add(V.of(0, 0.050, -0.035)), 0.016, MUZZLE.shade(1.6));
        }
        r.ellipsoid(p.w(V.of(0.110, by + 0.155, -0.06)), p.d(0.055, 0.030, 0), p.d(-0.030, 0.062, 0), p.d(0, 0, 0.085), MUZZLE.shade(1.7));
        r.ellipsoid(p.w(V.of(-0.095, by + 0.165, -0.24)), p.d(0.050, -0.030, 0), p.d(0.030, 0.058, 0), p.d(0, 0, 0.070), MUZZLE.shade(1.7));
        r.capsule(p.w(p.neck), p.w(p.head), 0.125, 0.095, PIG_HIDE);
        r.sphere(p.w(p.head), 0.095, PIG_HIDE);
        r.capsule(p.onHead(0, -0.052, -0.02), p.onHead(p.jawX, -0.050 - p.jawY, 0.110), 0.060, 0.030, PIG_HIDE);
        r.capsule(p.onHead(0, -0.01, 0.05), p.onHead(0, -0.03, 0.17), 0.060, 0.042, PIG_HIDE);
        r.ellipsoid(p.onHead(0, -0.030, 0.196), p.headAxis(0.042, 0, 0), p.headAxis(0, 0.038, 0), p.headAxis(0, 0, 0.018), PIG_SNOUT);
        for (int e = -1; e <= 1; e += 2) {
            r.sphere(p.onHead(e * 0.015, -0.028, 0.211), 0.0085, NOSE);
        }
        for (int k = 0; k < 2; k++) {
            // The snout is wrinkled.
            r.capsule(p.onHead(-0.034, 0.012, 0.125 + 0.028 * k), p.onHead(0.034, 0.012, 0.125 + 0.028 * k), 0.007, PIG_SNOUT.shade(0.78));
        }
        for (int e = -1; e <= 1; e += 2) {
            double f = 0.03 * p.ear(e);
            r.capsule(p.onHead(e * 0.055, 0.075, -0.01), p.onHead(e * 0.085, 0.10 + f, 0.075), 0.034, 0.014, PIG_SNOUT);
            r.sphere(p.onHead(e * 0.062, 0.03, 0.06), 0.012, FOWL_EYE);
        }
        V dock = V.of(0, by + 0.17, -0.39 * p.stretch);
        r.capsule(p.w(dock), p.w(dock.add(V.of(0.05 * p.wag + 0.03, 0.04, -0.04))), 0.014, 0.010, PIG_HIDE);
        r.capsule(p.w(dock.add(V.of(0.05 * p.wag + 0.03, 0.04, -0.04))), p.w(dock.add(V.of(0.05 * p.wag - 0.02, 0.0, -0.07))), 0.010, 0.007, PIG_HIDE);
    }

    /** The birds of the yard. */
    public enum Poultry { HEN, WHITE_HEN, COCK, GOOSE }

    /** Frames of a yard bird: six of its walk, four of pecking, standing, looking aside, and two of fleeing with its wings out. */
    public static final int YARD_WALK = 6, YARD_PECK = 6, YARD_STANDS = 10, YARD_LOOKS = 11, YARD_FLAPS = 12, YARD_FRAMES = 14;

    private static final Mat HEN_BROWN = Mat.paint((x, y, z, nx, ny, nz, out) -> {
        double k = 1.0 + 0.22 * Math.sin(z * 70 + Math.sin(y * 60) * 2);
        out[0] = 0.55 * k;
        out[1] = 0.30 * k;
        out[2] = 0.14 * k;
    }).as(Mat.Grain.FEATHER);
    private static final Mat HEN_WHITE = Mat.of(0xE4DCCB).as(Mat.Grain.FEATHER), HACKLE = Mat.of(0xC8862C).as(Mat.Grain.FEATHER), COCK_TAIL = Mat.of(0x1E3A34).as(Mat.Grain.FEATHER);
    private static final Mat COMB = Mat.of(0xC02A20), SHANK = Mat.of(0xC89A3A), GOOSE_BILL = Mat.of(0xDC7E28);
    private static final Mat GOOSE_GREY = Mat.of(0x8E8A84).as(Mat.Grain.FEATHER), GOOSE_WHITE = Mat.of(0xEAE8E2).as(Mat.Grain.FEATHER);

    /** One of the {@link Poultry}, its feet on the ground at the anchor; in world units. */
    public static void poultry(Raster r, Poultry kind, int frame, int direction) {
        V fwd = View.facing(direction), left = V.UP.cross(fwd).norm();
        java.util.function.Function<V, V> w = p -> left.mul(p.x).add(V.UP, p.y).add(fwd, p.z);
        boolean goose = kind == Poultry.GOOSE, cock = kind == Poultry.COCK;
        Mat body = goose ? GOOSE_WHITE : kind == Poultry.HEN || cock ? HEN_BROWN : HEN_WHITE;
        Mat wing = goose ? GOOSE_GREY : cock ? COCK_TAIL : body;
        double k = goose ? 1.55 : cock ? 1.15 : 1.0;
        boolean walks = frame < YARD_WALK, pecks = frame >= YARD_PECK && frame < YARD_STANDS, flees = frame >= YARD_FLAPS;
        double ph = walks ? frame / (double) YARD_WALK : flees ? (frame - YARD_FLAPS) * 0.5 : 0;
        double low = pecks ? new double[]{0.55, 1.0, 0.8, 1.0}[frame - YARD_PECK] : 0;
        double roll = goose && walks ? 0.03 * Math.sin(2 * Math.PI * ph) : 0;
        double y = 0.235 * k - 0.02 * low * k;
        for (int e = -1; e <= 1; e += 2) {
            double u = ph + (e > 0 ? 0.5 : 0), swing = walks || flees ? Math.sin(2 * Math.PI * u) : 0;
            double lift = walks || flees ? Math.max(0, Math.cos(2 * Math.PI * u)) * 0.05 * k : 0;
            V hip = V.of(e * 0.045 * k, y - 0.06 * k, 0), foot = V.of(e * 0.05 * k, 0.012 + lift, 0.09 * k * swing);
            r.capsule(w.apply(hip), w.apply(foot), 0.018 * k, 0.013 * k, goose ? GOOSE_BILL : SHANK);
            Mat shank = goose ? GOOSE_BILL : SHANK;
            for (int t = -1; t <= 1; t++) {
                r.capsule(w.apply(foot), w.apply(foot.add(V.of(0.026 * k * t, -0.002, 0.055 * k - 0.010 * Math.abs(t)))), 0.009 * k, 0.006 * k, shank);
            }
            r.capsule(w.apply(foot), w.apply(foot.add(V.of(0, 0, -0.026 * k))), 0.008 * k, 0.005 * k, shank);
            r.capsule(w.apply(hip.add(V.of(0, 0.012 * k, 0))), w.apply(hip.lerp(foot, 0.42)), 0.036 * k, 0.018 * k, body);
        }
        // Pecking, the whole bird tips over its legs.
        double tip = 0.5 * low;
        V fore = V.of(roll, y + (0.05 - 0.10 * tip) * k, 0.10 * k), aft = V.of(roll, y + (0.02 + 0.07 * tip) * k, -0.10 * k);
        r.capsule(w.apply(aft), w.apply(fore), 0.105 * k, 0.095 * k, body);
        if (cock) {
            // A sickle of dark feathers up and over.
            V a = aft.add(V.of(0, 0.06, -0.05)), b = a.add(V.of(0, 0.17, -0.09)), c = b.add(V.of(0, -0.03, -0.12));
            r.capsule(w.apply(a), w.apply(b), 0.050, 0.044, COCK_TAIL);
            r.capsule(w.apply(b), w.apply(c), 0.044, 0.014, COCK_TAIL);
            for (int q = 0; q < 5; q++) {
                double x = 0.020 * (q - 2), up = 0.03 * (q % 3);
                V m = a.add(V.of(x, 0.19 + up, -0.06 - 0.022 * q)), z = m.add(V.of(x * 0.6, -0.05 - 0.02 * q, -0.12));
                r.capsule(w.apply(a), w.apply(m), 0.022, 0.017, q % 2 == 0 ? COCK_TAIL.shade(1.5) : COCK_TAIL);
                r.capsule(w.apply(m), w.apply(z), 0.017, 0.004, q % 2 == 0 ? COCK_TAIL.shade(1.5) : COCK_TAIL);
            }
        } else {
            V a = aft.add(V.of(0, 0.03 * k, -0.06 * k));
            r.capsule(w.apply(a), w.apply(a.add(V.of(0, (goose ? 0.03 : 0.10) * k, -0.10 * k))), 0.055 * k, 0.022 * k, wing);
            for (int q = -2; q <= 2; q++) {
                // The tail feathers, spread like a hand of cards.
                r.capsule(w.apply(a.add(V.of(0.010 * q, 0.01 * k, 0))), w.apply(a.add(V.of(0.026 * q * k, (goose ? 0.035 : 0.125 - 0.012 * Math.abs(q)) * k, -0.135 * k))),
                        0.020 * k, 0.012 * k, q % 2 == 0 ? wing.shade(0.86) : wing);
            }
        }
        for (int e = -1; e <= 1; e += 2) {
            if (flees) {
                double up = frame == YARD_FLAPS ? 0.16 : -0.02;
                V root = V.of(e * 0.08 * k, y + 0.09 * k, 0.03 * k), end = V.of(e * 0.33 * k, y + (0.10 + up) * k, -0.02 * k);
                r.triangle(w.apply(root), w.apply(end), w.apply(root.add(V.of(0, -0.02, -0.17 * k))), wing);
                r.capsule(w.apply(root), w.apply(end), 0.022 * k, 0.012 * k, wing);
            } else {
                r.ellipsoid(w.apply(V.of(e * 0.085 * k + roll, y + 0.045 * k, -0.02 * k)), w.apply(V.of(0.028 * k, 0, 0)),
                        w.apply(V.of(0, 0.062 * k, 0)), w.apply(V.of(0, -0.02 * k, 0.12 * k)), wing);
                for (int q = 0; q < 4; q++) {
                    // Flight feathers folded one over another along the side.
                    V from = V.of(e * (0.103 - 0.003 * q) * k + roll, y + (0.065 - 0.026 * q) * k, 0.03 * k);
                    r.capsule(w.apply(from), w.apply(from.add(V.of(-e * 0.016 * k, 0.012 * k, (-0.175 + 0.022 * q) * k))), 0.015 * k, 0.007 * k, wing.shade(q % 2 == 0 ? 0.78 : 0.94));
                }
            }
        }
        // The neck: thrust out and drawn back with each step.
        double bob = walks ? 0.03 * Math.cos(4 * Math.PI * ph) : 0, turn = frame == YARD_LOOKS ? 1.1 : 0;
        V up = goose ? V.of(roll, flees ? 0.74 : 0.95, flees ? 0.46 : 0.27) : V.of(0, (cock ? 0.50 : 0.42), 0.17 + bob);
        V down = goose ? V.of(0.02, 0.08, 0.48) : V.of(0.01, 0.07, 0.27 * k);
        V head = up.lerp(down, low), look = V.of(Math.sin(turn), -0.10 - 0.9 * low, Math.cos(turn) * (1 - 0.4 * low)).norm();
        if (goose) {
            V bend = fore.lerp(head, 0.5).add(V.of(0, 0.02, 0.05));
            r.capsule(w.apply(fore), w.apply(bend), 0.075, 0.042, body);
            r.capsule(w.apply(bend), w.apply(head), 0.042, 0.038, body);
            r.sphere(w.apply(head), 0.050, body);
            r.capsule(w.apply(head.add(look, 0.03)), w.apply(head.add(look, 0.125)), 0.028, 0.014, GOOSE_BILL);
        } else {
            r.capsule(w.apply(fore.add(V.of(0, 0.03, 0))), w.apply(head), 0.072 * k, 0.040 * k, cock ? HACKLE : body);
            r.sphere(w.apply(head), 0.044 * k, cock ? HACKLE : body);
            r.capsule(w.apply(head.add(look, 0.03 * k)), w.apply(head.add(look, 0.080 * k)), 0.015 * k, 0.006 * k, SHANK);
            double comb = cock ? 0.034 : 0.020;
            r.capsule(w.apply(head.add(V.of(0, 0.045 * k, 0.015))), w.apply(head.add(V.of(0, 0.05 * k, -0.03))), comb, comb * 0.7, COMB);
            r.sphere(w.apply(head.add(look, 0.035 * k).add(V.of(0, -0.045 * k, 0))), comb * 0.9, COMB);
        }
        V side = V.UP.cross(look).norm();
        for (int e = -1; e <= 1; e += 2) {
            r.sphere(w.apply(head.add(look, 0.022).add(side, e * 0.036 * (goose ? 1.1 : k)).add(V.UP, 0.012)), 0.010, FOWL_EYE);
        }
    }
}
