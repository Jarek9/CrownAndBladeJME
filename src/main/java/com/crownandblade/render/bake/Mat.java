package com.crownandblade.render.bake;

/**
 * Surface description for the baker.
 *
 * Colour is linear 0..1. A team surface stores no colour of its own: its lit
 * brightness goes into the team mask and the shader adds the faction colour at
 * draw time, so one baked army serves every side.
 */
public final class Mat {

    /** Optional procedural colour, given the surface point in model space. */
    public interface Paint {
        /** Writes linear rgb into out. */
        void at(double x, double y, double z, double nx, double ny, double nz, double[] out);
    }

    /**
     * What a surface is made of, finer than its colour: rings, stitches,
     * folds, hairs. Drawn by where a point is on the piece itself, so that it
     * goes with a limb and does not swim over it as the limb moves.
     */
    public enum Grain {
        /** Rows of riveted rings, each row set over the gaps of the one below. */
        MAIL {
            @Override
            double at(double u, double v) {
                double row = Math.floor(v / 0.034), a = u / 0.044 + (((long) row & 1) == 0 ? 0 : 0.5);
                double x = (a - Math.floor(a) - 0.5) * 2, y = (v / 0.034 - row - 0.5) * 2;
                double d = Math.sqrt(x * x + y * y);
                return d > 1.02 ? 0.55 : d > 0.52 ? 1.28 - 0.22 * y : 0.66;
            }
        },
        /** A padded coat, stitched in channels up and down. */
        QUILT {
            @Override
            double at(double u, double v) {
                double a = u / 0.062;
                a = Math.abs(a - Math.floor(a) - 0.5) * 2;
                return a > 0.80 ? 0.66 : 1.10 - 0.20 * a;
            }
        },
        /** Woven cloth: soft folds hanging down it. */
        CLOTH {
            @Override
            double at(double u, double v) {
                return 1 + 0.10 * sin(u * 34 + 1.6 * sin(v * 9)) + 0.05 * sin(u * 71 - v * 13);
            }
        },
        /** The same, halved down the middle, the one side darker: a lord's livery. */
        LIVERY {
            @Override
            double at(double u, double v) {
                return CLOTH.at(u, v) * (u > 0 ? 1.08 : 0.74);
            }
        },
        /** Hair and beard, in locks. */
        HAIR {
            @Override
            double at(double u, double v) {
                return 1 + 0.24 * sin(u * 130 + 2.2 * sin(v * 22)) + 0.10 * sin(v * 60 + u * 25);
            }
        },
        /** Straw, rushes, withies: over one and under the next. */
        WOVEN {
            @Override
            double at(double u, double v) {
                double a = u / 0.050, b = v / 0.030;
                double x = a - Math.floor(a), y = b - Math.floor(b);
                boolean over = ((long) Math.floor(a) + (long) Math.floor(b) & 1) == 0;
                double across = Math.abs((over ? y : x) - 0.5) * 2;
                return (over ? 1.16 : 0.90) - 0.42 * across * across;
            }
        },
        /** A fleece, in curls. */
        FLEECE {
            @Override
            double at(double u, double v) {
                return 1 + 0.17 * sin(u * 88 + 2.4 * sin(v * 51)) * sin(v * 93 + 2.1 * sin(u * 47));
            }
        },
        /** A short coat, brushed by the wind one way. */
        COAT {
            @Override
            double at(double u, double v) {
                return 1 + 0.055 * sin(u * 150 + 2.6 * sin(v * 24)) + 0.045 * sin(u * 41 - v * 19 + sin(v * 37));
            }
        },
        /** The coat of a grey horse: paler rounds in it, set like cobbles. */
        DAPPLE {
            @Override
            double at(double u, double v) {
                double row = Math.floor(v / 0.066), a = u / 0.074 + (((long) row & 1) == 0 ? 0 : 0.5);
                double x = a - Math.floor(a) - 0.5, y = v / 0.066 - row - 0.5;
                double d = Math.sqrt(x * x + y * y) * 2;
                return COAT.at(u, v) * (d < 0.62 ? 1.06 : 1.06 - 0.24 * Math.min(1, (d - 0.62) * 2.2));
            }
        },
        /** Long rough hair lying in tufts. */
        SHAG {
            @Override
            double at(double u, double v) {
                double tuft = v / 0.060 + 0.35 * sin(u * 60), f = tuft - Math.floor(tuft);
                return 0.84 + 0.34 * f + 0.13 * sin(u * 120 + 3 * Math.floor(tuft));
            }
        },
        /** Feathers, each over the edge of the next. */
        FEATHER {
            @Override
            double at(double u, double v) {
                double row = Math.floor(v / 0.040), a = u / 0.044 + (((long) row & 1) == 0 ? 0 : 0.5);
                double x = (a - Math.floor(a) - 0.5) * 2, y = v / 0.040 - row;
                double rim = y - 0.55 * (1 - x * x);
                return rim < 0 ? 1.12 - 0.12 * Math.abs(x) : rim < 0.16 ? 0.68 : 0.94;
            }
        },
        /** Leather: scuffed and creased. */
        HIDE {
            @Override
            double at(double u, double v) {
                return 1 + 0.10 * sin(u * 61 + 2 * sin(v * 47)) + 0.08 * sin(v * 83 + u * 29);
            }
        },
        /** Wood, the grain along it. */
        TIMBER {
            @Override
            double at(double u, double v) {
                return 1 + 0.13 * sin(u * 150 + 1.8 * sin(v * 7)) + 0.05 * sin(v * 31);
            }
        },
        /** Hammered plate: hardly uneven, a scratch here and there. */
        PLATE {
            @Override
            double at(double u, double v) {
                double s = sin(u * 23 + v * 57);
                return 1 + 0.04 * sin(u * 47) * sin(v * 41) - (s > 0.985 ? 0.20 : 0);
            }
        };

        /** How much lighter or darker, about 1; u goes round the piece and v along it, in the rig's units of length. */
        abstract double at(double u, double v);
    }

    private static final int STEPS = 4096;
    private static final float[] SINES = new float[STEPS + 1];

    static {
        for (int i = 0; i <= STEPS; i++) {
            SINES[i] = (float) Math.sin(i * 2 * Math.PI / STEPS);
        }
    }

    /** A sine read off a table, true to a millionth: the grains take several for every sample. */
    static double sin(double x) {
        double at = x * (STEPS / (2 * Math.PI)), low = Math.floor(at);
        int i = (int) low & STEPS - 1;
        return SINES[i] + (SINES[i + 1] - SINES[i]) * (at - low);
    }

    public final double r, g, b;
    /** Null for a plain surface. */
    public final Grain grain;
    public final double spec;
    public final boolean team;
    public final boolean emissive;
    public final Paint paint;

    private Mat(double r, double g, double b, double spec, boolean team, boolean emissive, Paint paint, Grain grain) {
        this.r = r;
        this.g = g;
        this.b = b;
        this.spec = spec;
        this.team = team;
        this.emissive = emissive;
        this.paint = paint;
        this.grain = grain;
    }

    public static Mat of(int rgb) {
        return new Mat(((rgb >> 16) & 255) / 255.0, ((rgb >> 8) & 255) / 255.0,
                (rgb & 255) / 255.0, 0, false, false, null, null);
    }

    public static Mat metal(int rgb) {
        Mat m = of(rgb);
        return new Mat(m.r, m.g, m.b, 0.9, false, false, null, null);
    }

    /** Faction-coloured cloth; brightness scales the faction colour. */
    public static Mat team(double brightness) {
        return new Mat(brightness, brightness, brightness, 0, true, false, null, null);
    }

    public static Mat glow(int rgb) {
        Mat m = of(rgb);
        return new Mat(m.r, m.g, m.b, 0, false, true, null, null);
    }

    public static Mat paint(Paint p) {
        return new Mat(1, 1, 1, 0, false, false, p, null);
    }

    /** The same surface, unlit: used for fire and anything else that glows. */
    public Mat glowing() {
        return new Mat(r, g, b, spec, team, true, paint, grain);
    }

    public Mat shade(double k) {
        return new Mat(r * k, g * k, b * k, spec, team, emissive, paint, grain);
    }

    /** The same colour with a grain to it. */
    public Mat as(Grain kind) {
        return new Mat(r, g, b, spec, team, emissive, paint, kind);
    }

    /** The same with so much of a shine: 0 none .. 0.9 polished metal. */
    public Mat shine(double much) {
        return new Mat(r, g, b, much, team, emissive, paint, grain);
    }

    /** Hex helper for palettes written as 0xRRGGBB. */
    public static double[] rgb(int c) {
        return new double[]{((c >> 16) & 255) / 255.0, ((c >> 8) & 255) / 255.0, (c & 255) / 255.0};
    }
}
