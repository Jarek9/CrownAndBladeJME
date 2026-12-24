package com.crownandblade.render.bake;

/**
 * Sheep, rigged like the people: a woolly body on four two-bone legs.
 *
 * Model space: y up, facing +z, left +x. Adult proportions; lambs are the
 * same frames drawn smaller.
 */
public final class Animals {

    /** As with the figures: drawn in {@code frames}, timed in {@code cycle} ticks. */
    public enum Anim {
        WALK(16, 8), GRAZE(12, 6), DEATH(12, 4);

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

    public static void sheep(Raster r, Anim anim, int frame, int direction) {
        V fwd = View.facing(direction);
        V left = V.UP.cross(fwd).norm();
        double t = frame / (double) anim.frames;
        double ph = t * 2 * Math.PI;

        double fall = 0;
        double bodyY = 0.52;
        double headDown = 0;
        double[] legPhase = {0, Math.PI, Math.PI, 0};
        double stride = 0;
        switch (anim) {
            case WALK:
                stride = 0.13;
                bodyY = 0.52 + 0.015 * Math.cos(2 * ph);
                break;
            case GRAZE:
                headDown = 1;
                bodyY = 0.50;
                stride = 0;
                break;
            case DEATH:
                fall = topple(t) * Math.PI / 2 * 0.95;
                bodyY = 0.52 - 0.18 * topple(t);
                break;
            default:
                break;
        }
        final double tip = fall;
        final double cf = Math.cos(fall), sf = Math.sin(fall);
        final V fw = fwd, lf = left;
        // Tip over onto the left side when dying.
        java.util.function.Function<V, V> w = p -> {
            double x = p.x * cf - p.y * sf;
            double y = p.x * sf + p.y * cf;
            if (tip != 0) {
                y = Math.max(y, 0.02);
                x = x + 0.25 * Math.sin(tip);
            }
            return lf.mul(x).add(V.UP, y).add(fw, p.z);
        };
        java.util.function.Function<V, V> wd = p -> {
            double x = p.x * cf - p.y * sf;
            double y = p.x * sf + p.y * cf;
            return lf.mul(x).add(V.UP, y).add(fw, p.z);
        };

        // Legs.
        double[][] hips = {{0.12, 0.08}, {-0.12, 0.08}, {0.12, -0.33}, {-0.12, -0.33}};
        for (int i = 0; i < 4; i++) {
            double lp = ph + legPhase[i];
            double z = hips[i][1] + stride * Math.sin(lp);
            double lift = stride > 0 ? 0.07 * Math.max(0, Math.cos(lp)) : 0;
            V hip = V.of(hips[i][0], bodyY - 0.05, hips[i][1]);
            V foot = V.of(hips[i][0] * 0.95, 0.03 + lift, z);
            V knee = hip.lerp(foot, 0.5).add(V.of(0, 0, i < 2 ? 0.035 : -0.04));
            r.capsule(w.apply(hip), w.apply(knee), 0.042, 0.03, LEG);
            r.capsule(w.apply(knee), w.apply(foot), 0.03, 0.025, LEG);
        }
        // Body and fleece.
        V c = V.of(0, bodyY + 0.12, -0.12);
        r.ellipsoid(w.apply(c), wd.apply(V.of(0.24, 0, 0)), wd.apply(V.of(0, 0.21, 0)),
                wd.apply(V.of(0, 0, 0.38)), WOOL);
        r.sphere(w.apply(c.add(V.of(0, 0.12, 0.12))), 0.17, WOOL);
        r.sphere(w.apply(c.add(V.of(0, 0.10, -0.18))), 0.16, WOOL);
        // Neck and head; grazing drops it to the grass.
        double bob = anim == Anim.GRAZE ? 0.02 * Math.sin(ph * 2) : 0;
        V neck = V.of(0, bodyY + 0.24, 0.20);
        V head = headDown > 0 ? V.of(0, 0.16 + bob, 0.46) : V.of(0, bodyY + 0.36, 0.38);
        r.capsule(w.apply(neck), w.apply(head.lerp(neck, 0.3)), 0.11, 0.08, WOOL);
        V hd = head.sub(neck).norm();
        r.ellipsoid(w.apply(head), wd.apply(V.of(0.075, 0, 0)), wd.apply(V.of(0, 0.08, 0)),
                wd.apply(hd.mul(0.12)), FACE);
        r.sphere(w.apply(head.add(V.of(0, 0.07, -0.02))), 0.075, WOOL);
        for (int e = -1; e <= 1; e += 2) {
            V ear = head.add(V.of(e * 0.07, 0.04, -0.03));
            r.capsule(w.apply(ear), w.apply(ear.add(V.of(e * 0.09, -0.02, -0.02))), 0.025, 0.02, EAR);
        }
    }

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

    /**
     * A red deer on long two-bone legs. Taller and slighter than a sheep,
     * neck carried high; a stag wears antlers. WALK is drawn as a bounding
     * run - deer in this game are mostly seen leaving.
     */
    public static void deer(Raster r, Anim anim, int frame, int direction, boolean stag) {
        V fwd = View.facing(direction);
        V left = V.UP.cross(fwd).norm();
        double t = frame / (double) anim.frames;
        double ph = t * 2 * Math.PI;

        double fall = 0;
        double bodyY = 0.86;
        double headDown = 0;
        double stride = 0;
        double pitch = 0;
        switch (anim) {
            case WALK:
                stride = 0.24;
                bodyY = 0.88 + 0.06 * Math.max(0, Math.sin(ph));
                pitch = 0.10 * Math.sin(ph);
                break;
            case GRAZE:
                headDown = 1;
                break;
            case DEATH:
                fall = topple(t) * Math.PI / 2 * 0.95;
                bodyY = 0.86 - 0.42 * topple(t);
                break;
            default:
                break;
        }
        final double tip = fall;
        final double cf = Math.cos(fall), sf = Math.sin(fall);
        final double cp = Math.cos(pitch), sp = Math.sin(pitch);
        final V fw = fwd, lf = left;
        final double by = bodyY;
        java.util.function.Function<V, V> w = p -> {
            // Bounding: the body rocks nose-up, nose-down about its middle.
            double py = (p.y - by) * cp + p.z * sp + by;
            double pz = p.z * cp - (p.y - by) * sp;
            double x = p.x * cf - py * sf;
            double y = p.x * sf + py * cf;
            if (tip != 0) {
                y = Math.max(y, 0.02);
                x = x + 0.35 * Math.sin(tip);
            }
            return lf.mul(x).add(V.UP, y).add(fw, pz);
        };
        java.util.function.Function<V, V> wd = p -> {
            double x = p.x * cf - p.y * sf;
            double y = p.x * sf + p.y * cf;
            return lf.mul(x).add(V.UP, y).add(fw, p.z);
        };

        // Legs: fore pair and hind pair move together in a bound.
        double[][] hips = {{0.10, 0.30}, {-0.10, 0.30}, {0.10, -0.32}, {-0.10, -0.32}};
        double[] legPhase = anim == Anim.WALK ? new double[]{0, 0.35, Math.PI, Math.PI + 0.35}
                : new double[]{0, Math.PI, Math.PI, 0};
        for (int i = 0; i < 4; i++) {
            double lp = ph + legPhase[i];
            boolean fore = i < 2;
            double z = hips[i][1] + stride * Math.sin(lp);
            double lift = stride > 0 ? 0.16 * Math.max(0, Math.cos(lp)) : 0;
            V hip = V.of(hips[i][0], bodyY - 0.06, hips[i][1]);
            V foot = V.of(hips[i][0] * 0.9, 0.03 + lift, z);
            // Hocks bend back, knees forward: the hind leg's zig-zag is what
            // reads as a deer and not a horse.
            V knee = hip.lerp(foot, 0.48).add(V.of(0, 0, fore ? 0.05 : -0.12));
            r.capsule(w.apply(hip), w.apply(knee), fore ? 0.05 : 0.07, 0.03, HIDE);
            r.capsule(w.apply(knee), w.apply(foot), 0.028, 0.02, HIDE);
            r.sphere(w.apply(foot), 0.028, HOOF);
        }
        // Body: deep chest, tucked waist.
        r.ellipsoid(w.apply(V.of(0, bodyY + 0.10, -0.02)), wd.apply(V.of(0.17, 0, 0)),
                wd.apply(V.of(0, 0.19, 0)), wd.apply(V.of(0, 0, 0.44)), HIDE);
        r.sphere(w.apply(V.of(0, bodyY + 0.12, 0.26)), 0.17, HIDE);
        r.sphere(w.apply(V.of(0, bodyY + 0.12, -0.36)), 0.14, RUMP);
        r.sphere(w.apply(V.of(0, bodyY + 0.20, -0.47)), 0.05, RUMP);
        // Neck up and forward; grazing brings the muzzle to the grass.
        V neck = V.of(0, bodyY + 0.22, 0.34);
        V head = headDown > 0 ? V.of(0, 0.18 + 0.02 * Math.sin(ph * 2), 0.70)
                : V.of(0, bodyY + 0.62, 0.55);
        r.capsule(w.apply(neck), w.apply(head.lerp(neck, 0.25)), 0.10, 0.06, HIDE);
        V hd = headDown > 0 ? V.of(0, -0.6, 0.8).norm() : V.of(0, -0.25, 1).norm();
        r.ellipsoid(w.apply(head), wd.apply(V.of(0.06, 0, 0)), wd.apply(V.of(0, 0.07, 0)),
                wd.apply(hd.mul(0.14)), HIDE);
        r.sphere(w.apply(head.add(hd.mul(0.13))), 0.035, MUZZLE);
        for (int e = -1; e <= 1; e += 2) {
            V ear = head.add(V.of(e * 0.05, 0.06, -0.06));
            r.capsule(w.apply(ear), w.apply(ear.add(V.of(e * 0.10, 0.06, -0.03))), 0.03, 0.015, HIDE);
        }
        if (stag) {
            for (int e = -1; e <= 1; e += 2) {
                V base = head.add(V.of(e * 0.035, 0.07, -0.04));
                V mid = base.add(V.of(e * 0.10, 0.20, -0.06));
                V top = mid.add(V.of(e * 0.06, 0.18, 0.02));
                r.capsule(w.apply(base), w.apply(mid), 0.02, 0.016, ANTLER);
                r.capsule(w.apply(mid), w.apply(top), 0.016, 0.01, ANTLER);
                r.capsule(w.apply(mid.lerp(base, 0.4)), w.apply(mid.lerp(base, 0.4).add(V.of(0, 0.06, 0.12))),
                        0.012, 0.008, ANTLER);
                r.capsule(w.apply(mid), w.apply(mid.add(V.of(e * 0.02, 0.07, 0.10))), 0.012, 0.008, ANTLER);
            }
        }
    }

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

    /**
     * A pedlar's pack mule: a stocky little horse with long ears, straight
     * legs and a wicker pannier slung on either side, a bale roped on top.
     */
    public static void mule(Raster r, Anim anim, int frame, int direction) {
        V fwd = View.facing(direction);
        V left = V.UP.cross(fwd).norm();
        double t = frame / (double) anim.frames;
        double ph = t * 2 * Math.PI;
        double fall = 0;
        double bodyY = 0.70;
        double headDown = 0;
        double stride = 0;
        switch (anim) {
            case WALK:
                stride = 0.16;
                bodyY = 0.70 + 0.02 * Math.cos(2 * ph);
                break;
            case GRAZE:
                headDown = 1;
                break;
            case DEATH:
                fall = topple(t) * Math.PI / 2 * 0.95;
                bodyY = 0.70 - 0.30 * topple(t);
                break;
            default:
                break;
        }
        final double cf = Math.cos(fall), sf = Math.sin(fall);
        final V fw = fwd, lf = left;
        java.util.function.Function<V, V> w = p -> {
            double x = p.x * cf - p.y * sf;
            double y = p.x * sf + p.y * cf;
            return lf.mul(x).add(V.UP, Math.max(y, 0.02)).add(fw, p.z);
        };
        java.util.function.Function<V, V> wd = p -> {
            double x = p.x * cf - p.y * sf;
            double y = p.x * sf + p.y * cf;
            return lf.mul(x).add(V.UP, y).add(fw, p.z);
        };
        // Legs: a steady walk, diagonal pairs together.
        double[][] hips = {{0.11, 0.26}, {-0.11, 0.26}, {0.11, -0.30}, {-0.11, -0.30}};
        double[] legPhase = {0, Math.PI, Math.PI, 0};
        for (int i = 0; i < 4; i++) {
            double lp = ph + legPhase[i];
            double z = hips[i][1] + stride * Math.sin(lp);
            double lift = stride > 0 ? 0.08 * Math.max(0, Math.cos(lp)) : 0;
            V hip = V.of(hips[i][0], bodyY - 0.05, hips[i][1]);
            V foot = V.of(hips[i][0], 0.03 + lift, z);
            r.capsule(w.apply(hip), w.apply(foot), 0.055, 0.035, MULE);
            r.sphere(w.apply(foot), 0.035, HOOF);
        }
        // Barrel of a body.
        r.ellipsoid(w.apply(V.of(0, bodyY + 0.10, -0.02)), wd.apply(V.of(0.19, 0, 0)),
                wd.apply(V.of(0, 0.19, 0)), wd.apply(V.of(0, 0, 0.42)), MULE);
        // Neck carried low and forward, a big head with long ears.
        V neck = V.of(0, bodyY + 0.18, 0.32);
        V head = headDown > 0 ? V.of(0, 0.16 + 0.02 * Math.sin(ph * 2), 0.64)
                : V.of(0, bodyY + 0.40, 0.56);
        r.capsule(w.apply(neck), w.apply(head), 0.11, 0.08, MULE);
        V hd = headDown > 0 ? V.of(0, -0.7, 0.7).norm() : V.of(0, -0.35, 1).norm();
        r.capsule(w.apply(head), w.apply(head.add(hd.mul(0.20))), 0.08, 0.065, MULE);
        r.sphere(w.apply(head.add(hd.mul(0.22))), 0.06, RUMP);
        for (int e = -1; e <= 1; e += 2) {
            V ear = head.add(V.of(e * 0.05, 0.05, -0.04));
            r.capsule(w.apply(ear), w.apply(ear.add(V.of(e * 0.06, 0.20, -0.06))), 0.03, 0.018, MULE);
        }
        r.capsule(w.apply(V.of(0, bodyY + 0.12, -0.42)), w.apply(V.of(0, bodyY - 0.18, -0.50)), 0.025, 0.04, MUZZLE);
        // Panniers either side, the bale between them, a strap round the girth.
        for (int e = -1; e <= 1; e += 2) {
            V c = V.of(e * 0.27, bodyY + 0.02, -0.02);
            r.box(w.apply(c), wd.apply(V.of(0.07, 0, 0)),
                    wd.apply(V.of(0, 0.14, 0)),
                    wd.apply(V.of(0, 0, 0.17)), PANNIER);
        }
        r.ellipsoid(w.apply(V.of(0, bodyY + 0.33, -0.02)), wd.apply(V.of(0.15, 0, 0)),
                wd.apply(V.of(0, 0.09, 0)), wd.apply(V.of(0, 0, 0.20)), BALE);
        r.capsule(w.apply(V.of(0.2, bodyY + 0.12, 0.10)), w.apply(V.of(-0.2, bodyY + 0.12, 0.10)), 0.02, STRAP);
    }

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

    /**
     * A grey wolf: long low body, deep chest, pointed ears and muzzle, the
     * tail carried low. WALK is a loping trot; GRAZE is head down, feeding
     * or following a scent.
     */
    public static void wolf(Raster r, Anim anim, int frame, int direction) {
        V fwd = View.facing(direction);
        V left = V.UP.cross(fwd).norm();
        double t = frame / (double) anim.frames;
        double ph = t * 2 * Math.PI;
        double fall = 0;
        double bodyY = 0.56;
        double stride = 0;
        boolean down = false;
        switch (anim) {
            case WALK:
                stride = 0.20;
                bodyY = 0.57 + 0.03 * Math.cos(2 * ph);
                break;
            case GRAZE:
                down = true;
                break;
            case DEATH:
                fall = topple(t) * Math.PI / 2 * 0.95;
                bodyY = 0.56 - 0.26 * topple(t);
                break;
            default:
                break;
        }
        final double tip = fall;
        final double cf = Math.cos(fall), sf = Math.sin(fall);
        final V fw = fwd, lf = left;
        java.util.function.Function<V, V> w = p -> {
            double x = p.x * cf - p.y * sf;
            double y = p.x * sf + p.y * cf;
            if (tip != 0) {
                y = Math.max(y, 0.02);
                x = x + 0.25 * Math.sin(tip);
            }
            return lf.mul(x).add(V.UP, y).add(fw, p.z);
        };
        java.util.function.Function<V, V> wd = p -> {
            double x = p.x * cf - p.y * sf;
            double y = p.x * sf + p.y * cf;
            return lf.mul(x).add(V.UP, y).add(fw, p.z);
        };
        double[][] hips = {{0.09, 0.27}, {-0.09, 0.27}, {0.09, -0.30}, {-0.09, -0.30}};
        double[] legPhase = {0, Math.PI, Math.PI, 0};
        for (int i = 0; i < 4; i++) {
            boolean fore = i < 2;
            double lp = ph + legPhase[i];
            double z = hips[i][1] + stride * Math.sin(lp);
            double lift = stride > 0 ? 0.10 * Math.max(0, Math.cos(lp)) : 0;
            V hip = V.of(hips[i][0], bodyY - 0.04, hips[i][1]);
            V foot = V.of(hips[i][0] * 0.9, 0.03 + lift, z);
            V knee = hip.lerp(foot, 0.5).add(V.of(0, 0, fore ? 0.04 : -0.09));
            r.capsule(w.apply(hip), w.apply(knee), fore ? 0.05 : 0.06, 0.03, PELT);
            r.capsule(w.apply(knee), w.apply(foot), 0.03, 0.025, PELT);
        }
        // Chest deep, loins narrow; a ruff over the shoulders.
        r.ellipsoid(w.apply(V.of(0, bodyY + 0.08, 0.0)), wd.apply(V.of(0.17, 0, 0)),
                wd.apply(V.of(0, 0.16, 0)), wd.apply(V.of(0, 0, 0.42)), PELT);
        r.sphere(w.apply(V.of(0, bodyY + 0.11, 0.24)), 0.19, PELT);
        // Tail low and bushy, swinging with the gait.
        double sway = stride > 0 ? 0.06 * Math.sin(ph) : 0;
        V tailBase = V.of(0, bodyY + 0.12, -0.38);
        V tailTip = V.of(sway, bodyY - 0.18, -0.62);
        r.capsule(w.apply(tailBase), w.apply(tailTip), 0.06, 0.035, PELT);
        // Head: forward and level, or down at the ground.
        V neck = V.of(0, bodyY + 0.16, 0.34);
        V head = down ? V.of(0, 0.20, 0.62) : V.of(0, bodyY + 0.30, 0.56);
        r.capsule(w.apply(neck), w.apply(head), 0.10, 0.08, PELT);
        V hd = down ? V.of(0, -0.7, 0.7).norm() : V.of(0, -0.15, 1).norm();
        r.sphere(w.apply(head), 0.09, PELT);
        V snout = head.add(hd.mul(0.16));
        r.capsule(w.apply(head), w.apply(snout), 0.055, 0.03, PELT);
        r.sphere(w.apply(snout), 0.025, NOSE);
        for (int e = -1; e <= 1; e += 2) {
            V ear = head.add(V.of(e * 0.05, 0.07, -0.03));
            r.capsule(w.apply(ear), w.apply(ear.add(V.of(e * 0.02, 0.09, -0.01))), 0.03, 0.006, PELT);
            r.sphere(w.apply(head.add(V.of(e * 0.045, 0.03, 0.06))), 0.012, EYE);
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
}
