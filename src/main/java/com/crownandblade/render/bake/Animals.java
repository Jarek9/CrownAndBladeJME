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
        WALK(16, 8),
        /** Head going down in the first four frames, feeding in a loop of the other eight. */
        GRAZE(12, 12),
        DEATH(12, 4),
        /** A gallop or a bound. */
        RUN(12, 8),
        /** Looking round: ahead to the left in the first four frames, to the right in the rest. */
        IDLE(8, 8),
        /** From standing to lying. */
        DOWN(6, 6),
        /** Lying awake, a loop of four frames, and in the other four the head going down to sleep. */
        LIE(8, 8);

        /** Most frames any animation has; the sheets' index stride. */
        public static final int MAX_FRAMES = 16;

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
    });
    private static final Mat FACE = Mat.of(0x3A3430);
    private static final Mat LEG = Mat.of(0x2E2824);
    private static final Mat EAR = Mat.of(0x4A4038);

    private Animals() {
    }

    // ------------------------------------------------------------- carriage

    private static final int WALKING = 0, TROTTING = 1;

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
            return g(rocked(p));
        }

        /** A direction, or the axis of an ellipsoid. */
        V d(V p) {
            double c = Math.cos(pitch), s = Math.sin(pitch);
            V q = turned(V.of(p.x, p.y * c + p.z * s, p.z * c - p.y * s));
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

    private static Pose pose(Build b, Anim anim, int frame, int direction) {
        Pose p = new Pose(b, direction);
        double t = frame / (double) anim.frames;
        double fore = 0, hind = 0;
        double step = 0, down = 1, lift = 0;
        double[] falls = FOOTFALL[b.gait];
        double low = 0, sleep = 0, yaw = 0;
        V nibble = V.ZERO;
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
                if (frame < 4) {
                    low = ease((frame + 1) / 5.0);
                } else {
                    // Head down: a tuft here, a tuft there, a tug at each.
                    double k = (frame - 4) / 8.0 * 2 * Math.PI;
                    low = 1;
                    nibble = V.of(0.06 * Math.sin(k), 0.018 * Math.cos(2 * k), 0.02 * Math.sin(2 * k));
                    p.wag = Math.sin(2 * k);
                }
                break;
            case IDLE: {
                double k = (frame & 3) / 3.0;
                yaw = (frame < 4 ? 1 : -1) * 0.75 * ease(k);
                p.flick = (frame & 3) == 1 ? 1 : 0;
                p.wag = frame < 4 ? k : -k;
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
                if (frame < 4) {
                    // Chewing the cud, or panting.
                    nibble = V.of(0.012 * Math.sin(frame * Math.PI / 2), 0.012 * Math.cos(frame * Math.PI / 2), 0);
                    p.flick = frame == 2 ? 1 : 0;
                } else {
                    sleep = ease((frame - 3) / 4.0);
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
        p.head = head.add(nibble);
        p.look = look;
        p.side = V.UP.cross(look).norm();
        p.crown = look.cross(p.side).norm();
        return p;
    }

    private static void legs(Raster r, Pose p, double foreTop, double hindTop, double mid, double low, Mat m, Mat hoof) {
        for (int i = 0; i < 4; i++) {
            r.capsule(p.g(p.hip[i]), p.g(p.joint[i]), i < 2 ? foreTop : hindTop, mid, m);
            r.capsule(p.g(p.joint[i]), p.g(p.foot[i]), mid, low, m);
            if (hoof != null) {
                r.sphere(p.g(p.foot[i]), low * 1.25, hoof);
            }
        }
    }

    // ---------------------------------------------------------------- sheep

    private static final Build SHEEP = new Build();

    static {
        Build b = SHEEP;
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
        legs(r, p, 0.042, 0.046, 0.03, 0.025, LEG, null);
        // Body and fleece.
        V c = V.of(0, p.by + 0.12, -0.12);
        r.ellipsoid(p.w(c), p.d(0.24, 0, 0), p.d(0, 0.21, 0), p.d(0, 0, 0.38 * p.stretch), WOOL);
        r.sphere(p.w(c.add(V.of(0, 0.12, 0.12))), 0.17, WOOL);
        r.sphere(p.w(c.add(V.of(0, 0.10, -0.18))), 0.16, WOOL);
        V dock = V.of(0, p.by + 0.17, -0.47 * p.stretch);
        r.capsule(p.w(dock), p.w(dock.add(V.of(0.04 * p.wag, -0.13, -0.03 - 0.05 * p.stream))), 0.05, 0.035, WOOL);
        r.capsule(p.w(p.neck), p.w(p.head.lerp(p.neck, 0.3)), 0.11, 0.08, WOOL);
        r.ellipsoid(p.w(p.head), p.headAxis(0.075, 0, 0), p.headAxis(0, 0.08, 0), p.headAxis(0, 0, 0.125), FACE);
        r.sphere(p.onHead(0, 0.065, -0.04), 0.075, WOOL);
        for (int e = -1; e <= 1; e += 2) {
            double f = e > 0 ? p.flick : 0;
            r.capsule(p.onHead(e * 0.07, 0.035, -0.04), p.onHead(e * 0.16, 0.01 + 0.07 * f, -0.06), 0.025, 0.02, EAR);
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
    });
    private static final Mat RUMP = Mat.of(0xE8DCC8);
    private static final Mat HOOF = Mat.of(0x2A221C);
    private static final Mat ANTLER = Mat.of(0xBFA982);
    private static final Mat MUZZLE = Mat.of(0x2B2420);

    private static final Build DEER = new Build();

    static {
        Build b = DEER;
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
        // The scut goes up white when it runs.
        V scut = V.of(0, by + 0.20, -0.47 * s);
        r.capsule(p.w(scut), p.w(scut.add(V.of(0.03 * p.wag, -0.06 + 0.15 * p.stream, -0.04))), 0.05, 0.04, RUMP);
        // Neck up and forward; grazing brings the muzzle to the grass.
        r.capsule(p.w(p.neck), p.w(p.head.lerp(p.neck, 0.08)), 0.10, 0.055, HIDE);
        r.ellipsoid(p.w(p.head), p.headAxis(0.06, 0, 0), p.headAxis(0, 0.07, 0), p.headAxis(0, 0, 0.14), HIDE);
        r.sphere(p.onHead(0, 0, 0.13), 0.035, MUZZLE);
        if (open > 0) {
            // The jaw dropped, and the rough mane of the season under the throat.
            r.capsule(p.onHead(0, -0.04, 0.02), p.onHead(0, -0.05 - 0.07 * open, 0.13), 0.032, 0.024, MUZZLE);
            r.capsule(p.w(p.neck.add(V.of(0, -0.07, 0.03))), p.w(p.head.lerp(p.neck, 0.35).add(V.of(0, -0.05, 0))), 0.09, 0.07, HIDE);
        }
        for (int e = -1; e <= 1; e += 2) {
            double f = e > 0 ? p.flick : 0;
            r.capsule(p.onHead(e * 0.05, 0.06, -0.06), p.onHead(e * (0.15 - 0.05 * f), 0.12, -0.09 + 0.10 * f),
                    0.03, 0.015, HIDE);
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
    });
    private static final Mat PANNIER = Mat.paint((x, y, z, nx, ny, nz, out) -> {
        // Wicker: a weave of light and dark bands.
        double weave = 0.5 + 0.5 * Math.sin(y * 90) * Math.sin(z * 70 + x * 40);
        double k = 0.82 + 0.18 * weave;
        out[0] = 0.62 * k;
        out[1] = 0.47 * k;
        out[2] = 0.26 * k;
    });
    private static final Mat BALE = Mat.of(0x8C7A58);
    private static final Mat STRAP = Mat.of(0x3C2A1C);
    private static final Mat BRASS = Mat.metal(0xC79A3C);

    private static final Build MULE_BUILD = new Build();

    static {
        Build b = MULE_BUILD;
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
        // Neck carried low and forward, a big head with long ears.
        r.capsule(p.w(p.neck), p.w(p.head), 0.11, 0.08, MULE);
        r.capsule(p.w(p.head), p.onHead(0, 0, 0.20), 0.08, 0.065, MULE);
        r.sphere(p.onHead(0, 0, 0.22), 0.06, RUMP);
        for (int e = -1; e <= 1; e += 2) {
            double f = e > 0 ? p.flick : 0;
            r.capsule(p.onHead(e * 0.05, 0.05, -0.04), p.onHead(e * (0.11 + 0.06 * f), 0.25 - 0.06 * f, -0.08 - 0.08 * f),
                    0.03, 0.018, MULE);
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
        }
        r.ellipsoid(p.w(V.of(roll, by + 0.33, -0.02)), p.d(0.15, 0, 0), p.d(0, 0.09, 0), p.d(0, 0, 0.20), BALE);
        r.capsule(p.w(V.of(0.2, by + 0.12, 0.10)), p.w(V.of(-0.2, by + 0.12, 0.10)), 0.02, STRAP);
    }

    // ---------------------------------------------------------------- horse

    /** A lord's horse with him on it: what the two of them do together. */
    public enum Ride {
        /** Standing: the horse looks about as in {@link Anim#IDLE}. */
        STAND(8, 8), TROT(16, 8), CANTER(12, 8),
        /** A cut down from the saddle, timed as Figure.Anim.ATTACK; and rocked by a blow. */
        CUT(16, 8), HIT(8, 8),
        /** Getting up, from standing at the horse's near side to sitting; backwards, getting down. */
        MOUNT(16, 16),
        /** The cut on the other side of the horse's neck, and from either into the other as Figure.Anim.FLOW. */
        CUT_NEAR(16, 8), FLOW(6, 6), FLOW_BACK(6, 6),
        /** The sword coming down from the shoulder to be ready; backwards, going up again. */
        READY(3, 3),
        /** A blow taken on the shield, one in the body and one from behind. */
        PARRY(8, 8), BENT(8, 8), LURCH(8, 8),
        /** The horse up on its hind legs, pawing, his sword held high: for a victory. */
        REAR(18, 18);

        /** How far to the horse's left he stands in the first frame of {@link #MOUNT}. */
        public static final double SIDE = 0.54;


        public static final int MAX_FRAMES = 20;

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
        {coat(0.44, 0.24, 0.13, 0.05), Mat.of(0x1E1612), Mat.of(0x241A15)},
        {coat(0.80, 0.79, 0.77, 0.07), Mat.of(0x8C8A88), Mat.of(0x6E6C6C)}};
    private static final Mat SADDLE = Mat.of(0x5A3218);
    private static final Mat CLOTH = Mat.team(0.95);
    private static final Mat CLOTH_EDGE = Mat.team(0.62);
    private static final Mat REIN = Mat.of(0x2E1E14);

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
                p = pose(HORSE_BUILD, Anim.WALK, frame, direction);
                break;
            case CANTER:
                p = pose(HORSE_BUILD, Anim.RUN, frame, direction);
                break;
            case STAND:
                p = pose(HORSE_BUILD, Anim.IDLE, frame, direction);
                break;
            case CUT:
            case CUT_NEAR:
                p = pose(WAR_HORSE, Anim.WALK, frame, direction);
                break;
            case FLOW:
            case FLOW_BACK: {
                // It treads on in time while the one blow runs into the next.
                double at = Figure.FLOWS_FROM + (1 + Figure.FLOWS_TO - Figure.FLOWS_FROM) * (frame + 1) / (ride.frames + 1.0);
                p = pose(WAR_HORSE, Anim.WALK, (int) Math.round(at * Anim.WALK.frames) % Anim.WALK.frames, direction);
                break;
            }
            case HIT:
            case PARRY:
            case BENT:
            case LURCH:
                p = pose(WAR_HORSE, Anim.WALK, frame * 2 % Anim.WALK.frames, direction);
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
            r.capsule(p.g(p.hip[i]), p.g(p.joint[i]), fore ? 0.085 : 0.115, fore ? 0.050 : 0.055, hide);
            r.capsule(p.g(p.joint[i]), p.g(p.foot[i].add(V.of(0, 0.05, 0))), 0.044, 0.034, shin);
            r.capsule(p.g(p.foot[i].add(V.of(0, 0.04, -0.01))), p.g(p.foot[i].add(V.of(0, 0, 0.015))), 0.038, 0.046, HOOF);
        }
        // A deep chest, a round barrel, strong quarters.
        r.ellipsoid(p.w(V.of(0, by + 0.09, -0.02)), p.d(0.205, 0, 0), p.d(0, 0.215, 0), p.d(0, 0, 0.47 * s), hide);
        r.sphere(p.w(V.of(0, by + 0.10, 0.28 * s)), 0.205, hide);
        r.sphere(p.w(V.of(0, by + 0.13, -0.34 * s)), 0.205, hide);
        // An arched neck, thick at the root.
        V crest = p.neck.lerp(p.head, 0.55).add(V.of(0, 0.05, -0.03));
        r.capsule(p.w(p.neck.add(V.of(0, -0.02, -0.06))), p.w(crest), 0.165, 0.105, hide);
        r.capsule(p.w(crest), p.w(p.head), 0.105, 0.078, hide);
        // A long head, fine at the muzzle.
        r.capsule(p.w(p.head), p.onHead(0, 0, 0.21), 0.080, 0.052, hide);
        r.sphere(p.onHead(0, -0.005, 0.225), 0.050, shin);
        r.capsule(p.onHead(0, 0.066, 0.02), p.onHead(0, 0.050, 0.17), 0.016, 0.012, coat == 0 ? SOCKS : hide);
        for (int e = -1; e <= 1; e += 2) {
            double f = (e > 0 ? p.flick : 0) + 0.7 * p.stream;
            r.capsule(p.onHead(e * 0.04, 0.07, -0.05), p.onHead(e * (0.055 + 0.03 * f), 0.165 - 0.03 * f, -0.05 - 0.07 * f),
                    0.026, 0.008, hide);
            r.sphere(p.onHead(e * 0.066, 0.03, 0.05), 0.014, NOSE);
        }
        // The mane falls to the off side; a forelock between the ears.
        for (int i = 0; i <= 6; i++) {
            double u = i / 6.0;
            V at = u < 0.6 ? p.neck.add(V.of(0, 0.12, -0.12)).lerp(crest.add(V.of(0, 0.09, -0.03)), u / 0.6)
                    : crest.add(V.of(0, 0.09, -0.03)).lerp(p.head.add(V.of(0, 0.08, -0.05)), (u - 0.6) / 0.4);
            r.capsule(p.w(at), p.w(at.add(V.of(-0.085, -0.13, -0.02 - 0.09 * p.stream))), 0.036, 0.022, mane);
        }
        r.capsule(p.onHead(0, 0.085, -0.04), p.onHead(0.01, 0.075, 0.06), 0.022, 0.010, mane);
        // Tail: down and swinging, or streaming behind.
        V dock = V.of(0, by + 0.22, -0.52 * s);
        V fall = dock.add(V.of(0.05 * p.wag, -0.10 + 0.08 * p.stream, -0.11));
        V end = dock.add(V.of(0.13 * p.wag, -0.60 + 0.40 * p.stream, -0.13 - 0.32 * p.stream));
        r.capsule(p.w(dock), p.w(fall), 0.036, 0.052, mane);
        r.capsule(p.w(fall), p.w(end), 0.056, 0.022, mane);
        // The cloth in its lord's colours, with a dark hem; saddle and girth.
        r.ellipsoid(p.w(V.of(0, by + 0.085, -0.05)), p.d(0.222, 0, 0), p.d(0, 0.225, 0), p.d(0, 0, 0.25), CLOTH_EDGE);
        r.ellipsoid(p.w(V.of(0, by + 0.095, -0.05)), p.d(0.228, 0, 0), p.d(0, 0.224, 0), p.d(0, 0, 0.215), CLOTH);
        r.ellipsoid(p.w(V.of(0, by + 0.29, -0.03)), p.d(0.125, 0, 0), p.d(0, 0.055, 0), p.d(0, 0, 0.17), SADDLE);
        r.capsule(p.w(V.of(-0.09, by + 0.34, -0.19)), p.w(V.of(0.09, by + 0.34, -0.19)), 0.040, SADDLE);
        r.capsule(p.w(V.of(0, by + 0.31, 0.12)), p.w(V.of(0, by + 0.38, 0.14)), 0.036, SADDLE);
        // Breast strap and the straps of the bridle.
        for (int e = -1; e <= 1; e += 2) {
            r.capsule(p.w(V.of(e * 0.20, by + 0.12, 0.16 * s)), p.w(V.of(e * 0.10, by + 0.06, 0.47 * s)), 0.018, REIN);
            r.capsule(p.onHead(e * 0.070, 0.055, -0.01), p.onHead(e * 0.060, -0.01, 0.16), 0.010, REIN);
        }
        r.sphere(p.w(V.of(0, by + 0.04, 0.485 * s)), 0.030, BRASS);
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
    });
    private static final Mat NOSE = Mat.of(0x1C1A18);
    private static final Mat EYE = Mat.of(0xD8B040);

    private static final Build WOLF = new Build();

    static {
        Build b = WOLF;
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
        // Tail low and bushy, swinging with the gait, straight out at a run.
        V root = V.of(0, by + 0.12, -0.38 * s);
        V tip = root.add(V.of(0.08 * p.wag, -0.30 + 0.27 * p.stream, -0.24 - 0.14 * p.stream));
        r.capsule(p.w(root), p.g(grounded(p.rocked(tip))), 0.06, 0.035, PELT);
        // Head: forward and level, or down at the ground.
        r.capsule(p.w(p.neck), p.w(p.head), 0.10, 0.08, PELT);
        r.sphere(p.w(p.head), 0.09, PELT);
        r.capsule(p.w(p.head), p.onHead(0, 0, 0.16), 0.055, 0.03, PELT);
        r.sphere(p.onHead(0, 0, 0.16), 0.025, NOSE);
        for (int e = -1; e <= 1; e += 2) {
            // Ears laid back at a run.
            double back = 0.05 * p.stream + (e > 0 ? 0.04 * p.flick : 0);
            r.capsule(p.onHead(e * 0.05, 0.07, -0.03), p.onHead(e * 0.07, 0.16 - back, -0.04 - back), 0.03, 0.006, PELT);
            r.sphere(p.onHead(e * 0.045, 0.03, 0.06), 0.012, EYE);
        }
    }

    /** A tail does not hang through the ground when its owner lies down. */
    private static V grounded(V v) {
        return V.of(v.x, Math.max(0.04, v.y), v.z);
    }

    /** Coat of the dog, coloured as it is drawn: no two villages keep quite the same one. */
    private static final Mat COAT = Mat.team(0.92);
    private static final Mat SOCKS = Mat.of(0xE6E0D2);

    private static final Build DOG = new Build();

    static {
        Build b = DOG;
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
            r.capsule(p.g(p.joint[i]), p.g(p.foot[i]), 0.026, 0.023, SOCKS);
        }
        r.ellipsoid(p.w(V.of(0, by + 0.07, -0.01)), p.d(0.13, 0, 0), p.d(0, 0.125, 0), p.d(0, 0, 0.32 * s), COAT);
        r.sphere(p.w(V.of(0, by + 0.09, 0.17 * s)), 0.135, COAT);
        // The white bib.
        r.sphere(p.w(V.of(0, by + 0.06, 0.225 * s)), 0.105, SOCKS);
        // The tail up and waving, or streaming out behind.
        V root = V.of(0, by + 0.12, -0.30 * s);
        V mid = root.add(V.of(0.07 * p.wag, 0.05 - 0.05 * p.stream, -0.13));
        V tip = root.add(V.of(0.17 * p.wag, 0.17 - 0.16 * p.stream, -0.19 - 0.08 * p.stream));
        r.capsule(p.w(root), p.w(mid), 0.035, 0.045, COAT);
        r.capsule(p.w(mid), p.w(tip), 0.045, 0.02, SOCKS);
        r.capsule(p.w(p.neck), p.w(p.head), 0.085, 0.065, COAT);
        r.sphere(p.w(p.head), 0.078, COAT);
        r.capsule(p.onHead(0, 0.0, 0.03), p.onHead(0, -0.01, 0.13), 0.05, 0.03, SOCKS);
        r.sphere(p.onHead(0, 0, 0.145), 0.022, NOSE);
        for (int e = -1; e <= 1; e += 2) {
            double back = 0.03 * p.stream + (e > 0 ? 0.03 * p.flick : 0);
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
    private static final Mat STARLING_WING = Mat.of(0x2A2622);
    private static final Mat DOVE = Mat.of(0xE9E9EE);
    private static final Mat DOVE_WING = Mat.of(0xD2D4DE);
    private static final Mat CROW = Mat.of(0x22222A);
    private static final Mat CROW_WING = Mat.of(0x101014);
    private static final Mat BILL_YELLOW = Mat.of(0xC8A030);
    private static final Mat BILL_BLACK = Mat.of(0x1A1A1A);
    private static final Mat BIRD_LEG = Mat.of(0x5A4030);

    /** Tail strokes in a leaping fish's wriggle. */
    public static final int FISH_FRAMES = 6;

    private static final Mat FISH = Mat.paint((x, y, z, nx, ny, nz, out) -> {
        // Dark back, silver flank, pale belly, and a glint of scales.
        double up = Math.max(-1, Math.min(1, ny));
        double k = 0.5 + 0.5 * up;
        double scale = 0.94 + 0.10 * Math.sin((x - z) * 46) * Math.sin(y * 60);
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
        int rings = 12, round = 10;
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
        V eye = fwd.mul(0.33).add(V.UP, 0.035);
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
            // Tail: a short fan behind.
            r.ellipsoid(w.apply(V.of(0, y, -0.20)), d.apply(V.of(crow ? 0.07 : 0.05, 0, 0)),
                    d.apply(V.of(0, 0.012, 0)), d.apply(V.of(0, 0, 0.08)), wing);
            for (int side = -1; side <= 1; side += 2) {
                // Each wing a flat, swept blade in two panels, the outer one
                // lagging the inner on the beat so the wing bends rather than
                // flips like a board; a crow's tip is broad and fingered, a
                // starling's narrow and pointed.
                double a1 = flap;
                double a2 = flap + 0.45 * Math.sin(ph - 0.9);
                double span1 = 0.16, span2 = crow ? 0.20 : 0.18;
                V shoulderF = V.of(side * 0.05, y + 0.025, 0.07);
                V shoulderB = V.of(side * 0.05, y + 0.02, -0.06);
                V out1 = V.of(side * Math.cos(a1), Math.sin(a1), 0).mul(span1);
                V elbowF = shoulderF.add(out1).add(V.of(0, 0, 0.0));
                V elbowB = shoulderB.add(out1).add(V.of(0, 0, crow ? -0.02 : 0.0));
                V out2 = V.of(side * Math.cos(a2), Math.sin(a2), 0).mul(span2);
                V tipF = elbowF.add(out2).add(V.of(0, 0, crow ? -0.04 : -0.07));
                V tipB = elbowB.add(out2).add(V.of(0, 0, crow ? -0.02 : -0.02));
                blade(r, w, shoulderF, elbowF, elbowB, wing);
                blade(r, w, shoulderF, elbowB, shoulderB, wing);
                blade(r, w, elbowF, tipF, tipB, wing);
                blade(r, w, elbowF, tipB, elbowB, wing);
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
        }
        double tilt = peck ? 0.35 : 0.0;
        r.ellipsoid(w.apply(V.of(0, y + 0.03, 0)), d.apply(V.of(0.06, 0, 0)),
                d.apply(V.of(0, 0.055, -0.02 - tilt * 0.05)), d.apply(V.of(0, -tilt * 0.04, 0.12)), body);
        for (int side = -1; side <= 1; side += 2) {
            // Folded wings along the flanks.
            r.ellipsoid(w.apply(V.of(side * 0.045, y + 0.04, -0.03)), d.apply(V.of(0.018, 0, 0)),
                    d.apply(V.of(0, 0.035, 0)), d.apply(V.of(0, 0.01, 0.11)), wing);
        }
        r.ellipsoid(w.apply(V.of(0, y + 0.05 + tilt * 0.04, -0.15)), d.apply(V.of(0.035, 0, 0)),
                d.apply(V.of(0, 0.01, 0)), d.apply(V.of(0, 0.02, 0.07)), wing);
        V head = peck ? V.of(0, 0.07, 0.15) : V.of(0, y + 0.10, 0.11);
        r.sphere(w.apply(head), 0.05 * k, body);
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

    private static final Mat GULL_WHITE = Mat.of(0xEDEEF0), GULL_GREY = Mat.of(0x9AA6B2), GULL_TIP = Mat.of(0x24262C);
    private static final Mat GULL_BILL = Mat.of(0xD8A828), GULL_LEG = Mat.of(0xC98A70), FOWL_EYE = Mat.of(0x101014);
    private static final Mat DRAKE_BODY = Mat.of(0xA8A49C), DRAKE_WING = Mat.of(0x7E7468), DRAKE_HEAD = Mat.of(0x1E5A3C);
    private static final Mat DRAKE_BREAST = Mat.of(0x5E3626), DUCK_BILL = Mat.of(0xB8A040), SPECULUM = Mat.of(0x3A56A0);
    private static final Mat DUCK_BROWN = Mat.paint((x, y, z, nx, ny, nz, out) -> {
        double k = 1.0 + 0.28 * Math.sin(x * 61 + Math.sin(z * 47) * 2) * Math.sin(z * 53 + y * 31);
        out[0] = 0.47 * k;
        out[1] = 0.35 * k;
        out[2] = 0.23 * k;
    });
    private static final Mat DUCK_WING = Mat.of(0x5E4834);
    private static final Mat EAGLE_BROWN = Mat.of(0x4E3622), EAGLE_WING = Mat.of(0x3C2A1C), EAGLE_TIP = Mat.of(0x1E1712);
    private static final Mat EAGLE_NAPE = Mat.of(0xA87C42), EAGLE_BILL = Mat.of(0xC8A440);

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
            if (gull) {
                r.capsule(w.apply(V.of(e * 0.045, y + 0.09, -0.24)), w.apply(V.of(e * 0.02, y + 0.10, -0.37)), 0.028, 0.008, GULL_TIP);
            } else {
                r.sphere(w.apply(V.of(e * 0.108, y + 0.07, -0.13)), 0.030, SPECULUM);
            }
        }
        r.capsule(w.apply(V.of(0, y + 0.07, -0.22)), w.apply(V.of(0, y + 0.10, -0.34)), 0.05, 0.02, gull ? GULL_WHITE : drake ? GULL_TIP : wing);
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
            r.sphere(w.apply(at.add(look, 0.035).add(side, e * 0.05).add(V.UP, 0.018)), 0.013, FOWL_EYE);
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
        // The tail, a fan; an eagle's broad and long.
        double fan = eagle ? 0.17 : gull ? 0.09 : 0.06, back = eagle ? 0.62 : 0.36;
        V root = V.of(0, y, -0.18 * big);
        blade(r, w, root, V.of(-fan, y, -back), V.of(fan, y, -back), eagle ? EAGLE_TIP : gull ? GULL_WHITE : wing);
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
            V sf = V.of(e * 0.05 * big, y + 0.03, chord * 0.55), sb = V.of(e * 0.05 * big, y + 0.02, -chord * 0.45);
            V in = V.of(e * Math.cos(a1), Math.sin(a1), 0).mul(span1), out = V.of(e * Math.cos(a2), Math.sin(a2), 0).mul(span2);
            V ef = sf.add(in).add(V.of(0, 0, gull ? 0.05 : 0.01)), eb = sb.add(in).add(V.of(0, 0, gull ? 0.03 : 0));
            V tf = ef.add(out).add(V.of(0, 0, -sweep * 1.7)), tb = eb.add(out).add(V.of(0, 0, gull ? -0.10 : 0.02));
            // The outer hand: dark at the end in gulls and eagles.
            double dark = gull ? 0.66 : eagle ? 0.45 : 1;
            V mf = ef.lerp(tf, dark), mb = eb.lerp(tb, dark);
            blade(r, w, sf, ef, eb, wing);
            blade(r, w, sf, eb, sb, wing);
            blade(r, w, ef, mf, mb, wing);
            blade(r, w, ef, mb, eb, wing);
            if (gull) {
                blade(r, w, mf, tf, mb, GULL_TIP);
            } else if (eagle) {
                // Spread fingers.
                for (int i = 0; i < 5; i++) {
                    V a = mf.lerp(mb, i / 5.0), b = mf.lerp(mb, (i + 0.9) / 5.0);
                    V tip = tf.lerp(tb, i / 4.0).add(V.of(0, 0.03, 0.05 - 0.05 * i));
                    blade(r, w, a, tip, b, EAGLE_TIP);
                }
            } else {
                blade(r, w, eb.lerp(sb, 0.6), eb, eb.lerp(ef, 0.3), SPECULUM);
            }
        }
    }

    // --------------------------------------------------------------- the yard

    private static final Build PIG = new Build();

    static {
        Build b = PIG;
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
    });
    private static final Mat PIG_SNOUT = Mat.of(0xC98478);

    /** A pig: long in the snout and lean, as they were before they were bred for bacon. */
    public static void pig(Raster r, Anim anim, int frame, int direction) {
        Pose p = pose(PIG, anim, frame, direction);
        legs(r, p, 0.052, 0.062, 0.034, 0.026, PIG_HIDE, HOOF);
        double by = p.by;
        r.ellipsoid(p.w(V.of(0, by + 0.10, -0.03)), p.d(0.165, 0, 0), p.d(0, 0.165, 0), p.d(0, 0, 0.37 * p.stretch), PIG_HIDE);
        r.sphere(p.w(V.of(0, by + 0.10, -0.24)), 0.155, PIG_HIDE);
        r.capsule(p.w(p.neck), p.w(p.head), 0.125, 0.095, PIG_HIDE);
        r.sphere(p.w(p.head), 0.095, PIG_HIDE);
        r.capsule(p.onHead(0, -0.01, 0.05), p.onHead(0, -0.03, 0.17), 0.060, 0.042, PIG_HIDE);
        r.sphere(p.onHead(0, -0.03, 0.19), 0.040, PIG_SNOUT);
        for (int e = -1; e <= 1; e += 2) {
            double f = e > 0 ? 0.03 * p.flick : 0;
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
    });
    private static final Mat HEN_WHITE = Mat.of(0xE4DCCB), HACKLE = Mat.of(0xC8862C), COCK_TAIL = Mat.of(0x1E3A34);
    private static final Mat COMB = Mat.of(0xC02A20), SHANK = Mat.of(0xC89A3A), GOOSE_BILL = Mat.of(0xDC7E28);
    private static final Mat GOOSE_GREY = Mat.of(0x8E8A84), GOOSE_WHITE = Mat.of(0xEAE8E2);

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
            r.capsule(w.apply(foot), w.apply(foot.add(V.of(0, 0, 0.055 * k))), 0.012 * k, 0.010 * k, goose ? GOOSE_BILL : SHANK);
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
        } else {
            V a = aft.add(V.of(0, 0.03 * k, -0.06 * k));
            r.capsule(w.apply(a), w.apply(a.add(V.of(0, (goose ? 0.03 : 0.10) * k, -0.10 * k))), 0.055 * k, 0.022 * k, wing);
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
