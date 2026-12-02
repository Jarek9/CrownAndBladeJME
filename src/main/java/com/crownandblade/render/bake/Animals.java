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
}
