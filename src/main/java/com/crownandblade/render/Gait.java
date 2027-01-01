package com.crownandblade.render;

import com.crownandblade.render.bake.Animals.Anim;
import com.crownandblade.render.bake.V;

/**
 * How beasts carry themselves: where every joint of one is at any moment of
 * any of its animations, for those that are solid things (Beasts).
 *
 * The same reckoning as in render.bake.Animals, for the same movements. It is
 * kept apart because whatever changes there has every picture painted anew.
 */
final class Gait {

    private Gait() {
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

    private static final int WALKING = 0, TROTTING = 1;

    /** Pawing the ground; nibbling at an itch on the flank; bowing in a stretch, with a yawn; sitting; sitting to scratch. */
    private enum Habit { PAW, FLANK, STRETCH, SIT, SCRATCH }

    /** The build of a kind of beast: how it stands, steps, feeds and lies. */
    static final class Build {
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
    static final class Pose {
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

        Pose(Build b) {
            this.b = b;
            // In its own axes: ahead is z, its left is x.
            fwd = V.of(0, 0, 1);
            left = V.of(1, 0, 0);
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

    /** @param frame of the animation, or anywhere between two of them */
    static Pose pose(Build b, Anim anim, double frame) {
        Pose p = new Pose(b);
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

    static final Build SHEEP = new Build();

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

    static final Build PIG = new Build();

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

    static final Build DEER = new Build();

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

    static final Build WOLF = new Build();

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

    static final Build DOG = new Build();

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

    /** A stag in the rut, neck stretched and mouth open; {@code t} 0..1 through the whole of it. */
    static Pose roar(double t) {
        Pose p = pose(DEER, Anim.IDLE, 0);
        double k = roaring(t), shake = k >= 1 ? 0.014 * Math.cos(t * 50) : 0;
        p.head = p.head.lerp(V.of(0, p.by + 0.52 + shake, 0.80), k);
        p.look = p.look.lerp(V.of(0, 0.52 + shake * 3, 0.85), k).norm();
        p.side = V.UP.cross(p.look).norm();
        p.crown = p.look.cross(p.side).norm();
        return p;
    }

    /** How far its mouth is open. */
    static double roaring(double t) {
        return ease(Math.min((t * 8 + 0.5) / 3, (8.5 - t * 8) / 3));
    }

    /** A tail does not hang through the ground when its owner lies down. */
    static V grounded(V v) {
        return V.of(v.x, Math.max(0.04, v.y), v.z);
    }
}
