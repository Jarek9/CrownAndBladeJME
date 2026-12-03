package com.crownandblade.render.bake;

/**
 * Sheep, rigged like the people: a woolly body on four two-bone legs.
 *
 * Model space: y up, facing +z, left +x. Adult proportions; lambs are the
 * same frames drawn smaller.
 */
public final class Animals {

    public enum Anim {
        WALK(8), GRAZE(6), DEATH(4);

        public final int frames;

        Anim(int frames) {
            this.frames = frames;
        }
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
                fall = Math.min(1, t * 1.6) * Math.PI / 2 * 0.95;
                bodyY = 0.52 - 0.18 * Math.min(1, t * 1.6);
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
                fall = Math.min(1, t * 1.6) * Math.PI / 2 * 0.95;
                bodyY = 0.86 - 0.42 * Math.min(1, t * 1.6);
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
                fall = Math.min(1, t * 1.6) * Math.PI / 2 * 0.95;
                bodyY = 0.56 - 0.26 * Math.min(1, t * 1.6);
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
}
