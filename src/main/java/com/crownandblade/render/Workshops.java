package com.crownandblade.render;

/**
 * The houses of the trades, in the order of Settlement.Craft: a granary on
 * staddle stones, a fish house, a hunters' lodge, a saw shed and a smithy,
 * with what each trade has standing about. The craftsman's place before each
 * is in Settlement.bench, his helper's in WorldSprites.
 */
final class Workshops extends Joinery {

    static final int FIRST = 6, GRANARY = 6, FISHERY = 7, LODGE = 8, SAWMILL = 9, SMITHY = 10;
    private static final float[][] SIZE = {{1.70f, 1.22f}, {1.55f, 1.18f}, {1.78f, 1.26f}, {1.75f, 1.28f}, {1.85f, 1.20f}};
    private static final float[] EAVES = {3.10f, 2.42f, 2.50f, 3.12f, 2.50f}, RIDGE = {5.00f, 4.40f, 4.65f, 4.55f, 4.45f};
    /** In the smithy's own axes, across, up and out: its fire, the top of its chimney and its tub; and the fish house's louvre. */
    static final double[] FORGE = {0.85, 1.12, 1.66}, FLUE = {0.95, 5.45, 0}, TUB = {0.42, 0.90, 2.62}, VENT = {0, 4.95, 0};
    private static final int STRAWS = 0xE0CE9A, POLE = 0xB8A482, BRIGHT = 0xC4CCD4, CUT = 0xDCC298, BARK = 0x94806A, HORN = 0xE6DCC2;

    Workshops(int trade) {
        super(FIRST + trade, SIZE[trade][0], SIZE[trade][1]);
        tone = trade == 4 ? 0.84f : 1f;
    }

    @Override
    float eaves(int any) {
        return EAVES[style - FIRST];
    }

    @Override
    float ridge(int any) {
        return RIDGE[style - FIRST];
    }

    @Override
    boolean shingled() {
        return style == LODGE || style == SAWMILL;
    }

    @Override
    boolean boarded() {
        return style != SMITHY && style != GRANARY;
    }

    @Override
    float sole() {
        return style == GRANARY ? 1.04f : 0.30f;
    }

    @Override
    int boards(int v) {
        return style == FISHERY ? 0x8A8278 : style == GRANARY ? v == 0 ? 0xC4A882 : 0xB89E7C : 0xA89070;
    }

    @Override
    float[][] windows(int any) {
        return style == FISHERY ? new float[][]{{0.80f, 1.56f, halfZ + 0.045f, 0f}}
                : style == LODGE ? new float[][]{{-1.16f, 1.54f, halfZ + 0.13f, 0f}, {1.16f, 1.54f, halfZ + 0.13f, 0f}} : new float[][]{};
    }

    @Override
    float[] door(int any) {
        switch (style) {
            case GRANARY:
                return new float[]{0f, 1.12f, 2.86f, 0.40f, halfZ + 0.045f};
            case FISHERY:
                return new float[]{-0.40f, 0.32f, 2.22f, 0.42f, halfZ + 0.045f};
            case LODGE:
                return new float[]{0f, 0.28f, 2.20f, 0.43f, halfZ + 0.15f};
            case SMITHY:
                return new float[]{-1.02f, 0.28f, 2.22f, 0.42f, halfZ + 0.05f};
            default:
                return new float[]{0f, 0f, 0.1f, 0.1f, 0f};
        }
    }

    @Override
    float[][] shades() {
        switch (style) {
            case GRANARY:
                return new float[][]{{-2.62f, 0.5f, 0.95f, 2.4f}, {2.56f, -0.1f, 0.85f, 2.2f}};
            case FISHERY:
                return new float[][]{{1.05f, 2.25f, 0.95f, 0.5f}};
            case SAWMILL:
                return new float[][]{{2.75f, 0f, 1.0f, 1.0f}, {-2.62f, 0f, 0.95f, 0.9f}};
            case SMITHY:
                return new float[][]{{0.85f, 1.9f, 1.0f, 1.8f}, {-0.6f, 2.3f, 0.36f, 0.8f}};
            default:
                return new float[][]{{-2.75f, 0.55f, 0.6f, 1.2f}, {2.72f, 0.0f, 0.9f, 1.2f}};
        }
    }

    // ------------------------------------------------------------ the houses

    @Override
    void walls(Carpentry c, int any, int v, float soot) {
        if (style == SAWMILL) {
            shed(c, soot);
            return;
        }
        super.walls(c, style, v, soot);
        if (style == SMITHY) {
            flue(c, soot);
        }
    }

    @Override
    void shell(Carpentry c, int any, int v, float soot, float[] d, float top) {
        switch (style) {
            case GRANARY:
                staddles(c, soot);
                planked(c, v, soot, d, top);
                break;
            case FISHERY:
                lapped(c, v, soot, d, top);
                break;
            case LODGE:
                super.shell(c, 3, v, soot, d, top);
                break;
            default:
                super.shell(c, 1, v, soot, d, top);
        }
    }

    @Override
    void opening(Carpentry c, int any, int v, float soot, float[] d) {
        // A granary is reached by a ladder: see props.
        super.opening(c, style == GRANARY ? 2 : style, v, soot, d);
    }

    /** Mushrooms of stone that no rat can climb, and the floor on them. */
    private void staddles(Carpentry c, float soot) {
        float shade = soot > 0f ? 0.5f : 1f;
        for (int i = 0; i < 6; i++) {
            float x = (i % 3 - 1) * (halfX - 0.22f), z = (i < 3 ? -1f : 1f) * (halfZ - 0.22f), h = hash(i, 1f, 1001);
            c.turned(x, -0.3f, z, new float[]{0.25f, 0.24f, 0.17f, 0.15f}, new float[]{0f, 0.35f, 0.80f, 0.96f}, 10, Carpentry.STONE + h, Carpentry.dye(GREY, (0.85f + 0.2f * h) * shade), 0.05f);
            c.turned(x, 0.62f, z, new float[]{0.10f, 0.33f, 0.36f, 0.30f, 0.10f}, new float[]{0f, 0.03f, 0.10f, 0.19f, 0.24f}, 12, Carpentry.STONE + h, Carpentry.dye(WARM, (0.95f + 0.2f * h) * shade), 0.05f);
        }
        for (int e = -1; e <= 1; e += 2) {
            c.beam(0f, 0.90f, e * (halfZ - 0.22f), v(0f, 0.075f, 0f), v(halfX + 0.10f, 0f, 0f), v(0f, 0f, 0.09f), 0.4f, Carpentry.dye(OAK, shade));
        }
        for (int i = 0; i < 9; i++) {
            float h = hash(i, 2f, 1001);
            c.beam(-halfX + 0.06f + (2f * halfX - 0.12f) * i / 8f, 1.00f, 0f, v(0.065f, 0f, 0f), v(0f, 0f, halfZ + 0.15f), v(0f, 0.05f, 0f), h, Carpentry.dye(OAK, (0.95f + 0.15f * h) * shade));
        }
    }

    /** Boards laid flat one over the next, grey with tar and salt. */
    private void lapped(Carpentry c, int v, float soot, float[] d, float top) {
        float base = 0.30f, shade = soot > 0f ? 0.38f : 1f;
        courses(c, -0.9f, base, 3, 0.10f, 0.56f, null, soot * 0.5f, 90 + v);
        int rows = 11;
        float half = (top - base) / rows / 2f;
        for (int w = 0; w < 4; w++) {
            float side = w < 2 ? halfX : halfZ;
            float[] n = face(w, 1f);
            quad(c, on(w, -side, base, -0.03f), on(w, side, base, -0.03f), on(w, side, top, -0.03f), on(w, -side, top, -0.03f), n[0], n[1], n[2], Carpentry.CAP + 0.4f, Carpentry.dye(INSIDE, 1f), 0f);
            for (int r = 0; r < rows; r++) {
                float y = base + half * (2 * r + 1), join = (hash(r, w, 1011) - 0.5f) * side;
                for (int k = 0; k < 2; k++) {
                    float u0 = k == 0 ? -side : join + 0.01f, u1 = k == 0 ? join : side, h = hash(r * 2 + k, w, 1012);
                    float[] m = on(w, (u0 + u1) / 2f, y, 0.012f), a = face(w, 0.020f);
                    // Leaning out at the foot.
                    c.beam(m[0], m[1], m[2], v(-n[0] * 0.018f, half * 1.12f, -n[2] * 0.018f), w < 2 ? v((u1 - u0) / 2f, 0f, 0f) : v(0f, 0f, (u1 - u0) / 2f), a, h, Carpentry.dye(h < 0.2f ? 0xA0988A : boards(v), (0.74f + 0.36f * h) * shade));
                }
            }
            for (int e = -1; e <= 1; e += 2) {
                timber(c, w, side * e, base - 0.04f, side * e, top, 0.085f, 0.085f, Carpentry.dye(0xCCC4B2, 0.95f * shade), 0.3f + 0.2f * w);
            }
        }
    }

    /** Six posts with knees and a boarded back: a saw shed is open to the wind. */
    private void shed(Carpentry c, float soot) {
        float top = eaves(style), shade = soot > 0f ? 0.36f : 1f;
        float[] oak = Carpentry.dye(OAK, shade), pale = Carpentry.dye(OAK, 1.12f * shade);
        for (int i = 0; i < 6; i++) {
            float x = (i % 3 - 1) * (halfX - 0.10f), z = (i < 3 ? -1f : 1f) * (halfZ - 0.10f), h = hash(i, 1f, 1021), s = z > 0 ? -1f : 1f;
            c.block(x, 0.02f, z, v(0.22f, 0f, 0f), v(0f, 0.14f, 0f), v(0f, 0f, 0.22f), h, Carpentry.dye(GREY, 0.95f));
            c.beam(x, (0.16f + top) / 2f, z, v(0.105f, 0f, 0f), v(0f, (top - 0.16f) / 2f, 0f), v(0f, 0f, 0.105f), h, oak);
            for (int e = -1; e <= 1; e += 2) {
                if (Math.abs(x + e * 0.5f) < halfX) {
                    c.log(x, top - 0.78f, z, x + e * 0.56f, top - 0.12f, z, 0.066f, 0.060f, Carpentry.PILE, h, pale, 0f, 0f, -99f);
                }
            }
            c.log(x, top - 0.72f, z, x, top - 0.06f, z + 0.58f * s, 0.066f, 0.060f, Carpentry.PILE, h, pale, 0f, 0f, -99f);
        }
        for (int e = -1; e <= 1; e += 2) {
            c.beam(0f, top - 0.04f, e * (halfZ - 0.10f), v(0f, 0.095f, 0f), v(halfX + 0.16f, 0f, 0f), v(0f, 0f, 0.10f), 0.4f, oak);
        }
        for (int i = 0; i < 3; i++) {
            c.beam((i - 1) * (halfX - 0.10f), top + 0.05f, 0f, v(0f, 0.080f, 0f), v(0f, 0f, halfZ + 0.04f), v(0.085f, 0f, 0f), 0.2f * i, pale);
        }
        for (int k = 0; k < 13; k++) {
            float h = hash(k, 2f, 1021), up = 1.95f - (soot > 0f ? 1.1f * h : 0.06f * h);
            c.beam(-halfX + 0.16f + (2f * halfX - 0.32f) * (k + 0.5f) / 13f, 0.12f + up / 2f, -halfZ + 0.02f, v((halfX - 0.16f) / 13f * 0.95f, 0f, 0f), v(0f, up / 2f, 0f), v(0f, 0f, 0.026f), h, Carpentry.dye(BOARD, (0.78f + 0.34f * h) * shade));
        }
        for (int k = 0; k < 2; k++) {
            c.beam(0f, 0.55f + 1.05f * k, -halfZ + 0.075f, v(0f, 0.055f, 0f), v(halfX - 0.16f, 0f, 0f), v(0f, 0f, 0.028f), 0.4f, oak);
        }
    }

    /** The smithy's great chimney, through the roof. */
    private void flue(Carpentry c, float soot) {
        float x = 0.95f, low = 1.9f, high = 5.20f, half = 0.37f;
        int rows = 14;
        for (int r = 0; r < rows; r++) {
            float y = low + (high - low) * (r + 0.5f) / rows, t = (high - low) / rows / 2f, k1 = half * (1f - 0.012f * r);
            boolean along = r % 2 == 0;
            for (int k = 0; k < 4; k++) {
                float h = hash(k, r, 1031), dark = r > rows - 4 ? 0.20f * (r - rows + 4) : 0f;
                c.block(x + ((k & 1) == 0 ? -0.5f : 0.5f) * k1 + 0.01f * h, y, ((k & 2) == 0 ? -0.5f : 0.5f) * k1, v(k1 * (along ? 0.55f : 0.49f), 0f, 0f), v(0f, t * 0.95f, 0f), v(0f, 0f, k1 * (along ? 0.49f : 0.55f)), h, Carpentry.dye(h < 0.3f ? WARM : GREY, tone * (0.78f + 0.34f * h) * (1f - dark) * (1f - 0.5f * soot)));
            }
        }
        for (int k = 0; k < 2; k++) {
            c.block(x, high + 0.04f + 0.11f * k, 0f, v(half + 0.05f + 0.05f * k, 0f, 0f), v(0f, 0.055f, 0f), v(0f, 0f, half + 0.05f + 0.05f * k), 0.4f, Carpentry.dye(0xB8B0A2, 0.9f));
        }
        c.beam(x, high + 0.215f, 0f, v(half - 0.08f, 0f, 0f), v(0f, 0f, half - 0.08f), v(0f, 0.006f, 0f), 0.4f, Carpentry.dye(0x1E1A18, 1f));
    }

    @Override
    void roof(Carpentry c, int any, int v, int piece) {
        if (style == GRANARY) {
            ricked(c, v, piece);
            return;
        }
        slates(c, v, piece);
        if (style == FISHERY && in(piece, 2)) {
            louvre(c, ridge(style));
        }
        if (style == SMITHY && in(piece, 6)) {
            lean(c, v);
        }
    }

    /** The lean-to over the forge. */
    private void lean(Carpentry c, int v) {
        float x0 = -0.22f, x1 = 2.06f, z0 = halfZ + 0.08f, z1 = 2.72f, y0 = 2.86f, y1 = 2.34f, drop = (y0 - y1) / (z1 - z0);
        int rows = 6, n = 9;
        for (int r = 0; r < rows; r++) {
            for (int k = 0; k < n; k++) {
                float h = hash(k, r, 1041), z = z0 + (z1 - z0) * (r + 0.52f) / rows, half = (z1 - z0) / rows * 0.74f, x = x0 + (x1 - x0) * (k + (r % 2 == 0 ? 0.35f : 0.65f)) / n;
                c.block(x, y0 - (z - z0) * drop + 0.05f + 0.014f * h, z, v((x1 - x0) / n / 2f * 0.965f, 0f, 0f), v(0f, -half * drop, half), v(0f, 0.016f, 0.016f * drop), h, Carpentry.dye(SLATE[v & 1], 0.72f + 0.40f * h));
            }
        }
        float[] oak = Carpentry.dye(OAK, 1f);
        for (int k = 0; k < 7; k++) {
            float x = x0 + 0.10f + (x1 - x0 - 0.20f) * k / 6f;
            c.beam(x, (y0 + y1) / 2f - 0.05f, (z0 + z1) / 2f, v(0.040f, 0f, 0f), v(0f, (y1 - y0) / 2f, (z1 - z0) / 2f), v(0f, 0.050f, 0.050f * drop), 0.13f * k, oak);
        }
        c.beam((x0 + x1) / 2f, y1 - 0.06f, z1 - 0.14f, v(0f, 0.085f, 0f), v((x1 - x0) / 2f, 0f, 0f), v(0f, 0f, 0.075f), 0.4f, Carpentry.dye(OAK, 1.1f));
        for (int e = 0; e < 2; e++) {
            float x = e == 0 ? x0 + 0.12f : x1 - 0.12f, way = e == 0 ? 1f : -1f;
            c.block(x, 0.03f, z1 - 0.14f, v(0.17f, 0f, 0f), v(0f, 0.10f, 0f), v(0f, 0f, 0.17f), 0.3f * e, Carpentry.dye(GREY, 1f));
            c.beam(x, y1 / 2f, z1 - 0.14f, v(0.080f, 0f, 0f), v(0f, y1 / 2f - 0.12f, 0f), v(0f, 0f, 0.080f), 0.3f * e, oak);
            c.log(x, y1 - 0.62f, z1 - 0.14f, x + way * 0.48f, y1 - 0.12f, z1 - 0.14f, 0.050f, 0.046f, Carpentry.PILE, 0.4f, oak, 0f, 0f, -99f);
        }
        float[] iron = Carpentry.dye(IRON, 1.1f);
        for (int i = 0; i < 4; i++) {
            // Shoes hung along the beam, then a chain.
            float x = 0.52f + 0.24f * i;
            for (int k = 0; k < 8; k++) {
                float a = 3.52f + 0.66f * k, b = a + 0.66f;
                c.log(x + 0.078f * cos(a), y1 - 0.34f + 0.095f * sin(a), z1 - 0.05f, x + 0.078f * cos(b), y1 - 0.34f + 0.095f * sin(b), z1 - 0.05f, 0.020f, 0.020f, Carpentry.CAP, 0.4f, iron, 0f, 0f, 0f);
                if (k == 6) {
                    break;
                }
            }
        }
        for (int i = 0; i < 9; i++) {
            float x = 1.52f, y = y1 - 0.20f - 0.085f * i;
            for (int e = -1; e <= 1; e += 2) {
                boolean flat = i % 2 == 0;
                c.log(x + (flat ? 0.030f * e : 0f), y + 0.05f, z1 - 0.05f + (flat ? 0f : 0.030f * e), x + (flat ? 0.030f * e : 0f), y - 0.05f, z1 - 0.05f + (flat ? 0f : 0.030f * e), 0.012f, 0.012f, Carpentry.CAP, 0.4f, iron, 0f, 0f, 0f);
            }
        }
    }

    @Override
    void leaf(Carpentry c, int any) {
        if (style != SAWMILL) {
            super.leaf(c, style);
        }
    }

    // ------------------------------------------------------ what stands about

    @Override
    void props(Carpentry c, int any, int v) {
        switch (style) {
            case GRANARY:
                granary(c);
                break;
            case FISHERY:
                fishery(c);
                break;
            case LODGE:
                lodge(c);
                break;
            case SAWMILL:
                sawmill(c);
                break;
            default:
                smithy(c);
        }
    }

    private static void pole(Carpentry c, float x0, float y0, float z0, float x1, float y1, float z1, float r, int rgb) {
        c.log(x0, y0, z0, x1, y1, z1, r, r * 0.9f, Carpentry.PILE, hash(x0 * 7f, z0 * 5f, 1051), Carpentry.dye(rgb, 0.95f), 0f, 0f, -99f);
    }

    private static void iron(Carpentry c, float x0, float y0, float z0, float x1, float y1, float z1, float r0, float r1, int rgb) {
        c.log(x0, y0, z0, x1, y1, z1, r0, r1, Carpentry.CAP, 0.4f, Carpentry.dye(rgb, 1.05f), 0f, 0f, 0f);
    }

    /** A ring standing across an axis: 0 lying flat, 1 seen from the front, 2 from the side. */
    private static void ring(Carpentry c, float x, float y, float z, float r, float thick, int axis, int kind, float[] rgb) {
        int n = Math.max(8, Math.round(r * 50f));
        for (int k = 0; k < n; k++) {
            float a = k * 6.2832f / n, b = (k + 1) * 6.2832f / n, p = r * cos(a), q = r * sin(a), s = r * cos(b), t = r * sin(b);
            c.log(axis == 2 ? x : x + p, axis == 0 ? y : y + q, axis == 1 ? z : axis == 0 ? z + q : z + p, axis == 2 ? x : x + s, axis == 0 ? y : y + t, axis == 1 ? z : axis == 0 ? z + t : z + s,
                    thick, thick, kind, 0.4f, rgb, 0f, 0f, 0f);
        }
    }

    private static void tri(Carpentry c, float[] a, float[] b, float[] d, float kind, float[] rgb) {
        float ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2], vx = d[0] - a[0], vy = d[1] - a[1], vz = d[2] - a[2];
        float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx, l = Math.max(1e-6f, (float) Math.sqrt(nx * nx + ny * ny + nz * nz)) * (nz < 0f ? -1f : 1f);
        for (float[] p : new float[][]{a, b, d}) {
            c.corner(p[0], p[1], p[2], nx / l, ny / l, nz / l, p[0] * 0.05f, p[1] * 0.05f, kind, 9f, rgb, 0f);
        }
    }

    private static void sack(Carpentry c, float x, float y, float z, float k, int rgb) {
        float h = hash(x, z, 1052);
        c.turned(x, y, z, new float[]{0.20f * k, 0.27f * k, 0.28f * k, 0.22f * k, 0.09f * k, 0.065f * k, 0.13f * k, 0.02f}, new float[]{0f, 0.10f * k, 0.32f * k, 0.52f * k, 0.63f * k, 0.66f * k, 0.78f * k, 0.76f * k}, 12, Carpentry.CAP + h, Carpentry.dye(rgb, 0.95f), 0.10f);
        c.turned(x, y + 0.63f * k, z, new float[]{0.085f * k, 0.095f * k, 0.085f * k}, new float[]{0f, 0.02f, 0.04f}, 8, Carpentry.ROPE + 0.4f, Carpentry.dye(HEMP, 0.8f), 0f);
    }

    private static void sheaf(Carpentry c, float x, float z, float tall) {
        for (int k = 0; k < 46; k++) {
            float a = k * 2.4f, q = (float) Math.sqrt((k + 0.5f) / 46f), h = hash(k, x, 1053);
            float fx = x + 0.21f * q * cos(a), fz = z + 0.21f * q * sin(a), mx = x + 0.10f * q * cos(a), mz = z + 0.10f * q * sin(a), tx = x + 0.27f * q * cos(a), tz = z + 0.27f * q * sin(a), y = tall * (0.92f + 0.16f * h);
            c.log(fx, 0f, fz, mx, tall * 0.52f, mz, 0.015f, 0.013f, Carpentry.ROPE, h, Carpentry.dye(STRAWS, 0.78f + 0.3f * h), 0f, 0f, 0f);
            c.log(mx, tall * 0.52f, mz, tx, y, tz, 0.013f, 0.011f, Carpentry.ROPE, h, Carpentry.dye(STRAWS, 0.84f + 0.3f * h), 0f, 0f, 0f);
            c.log(tx, y, tz, tx + 0.06f * cos(a), y + 0.13f, tz + 0.06f * sin(a), 0.030f, 0.010f, Carpentry.ROPE, h, Carpentry.dye(0xE8C880, 0.85f + 0.25f * h), 0f, 0f, 0f);
        }
        c.turned(x, tall * 0.47f, z, new float[]{0.115f, 0.13f, 0.115f}, new float[]{0f, 0.04f, 0.08f}, 10, Carpentry.ROPE + 0.4f, Carpentry.dye(STRAWS, 0.75f), 0f);
    }

    /** Straw stacked round a pole, a cap of thatch roped down over it with stones. */
    private static void rick(Carpentry c, float x, float z, float rad) {
        float k = rad / 0.74f, wall = 1.45f * k, top = 3.15f * k;
        c.turned(x, -0.1f, z, new float[]{rad * 0.88f, rad * 0.95f, rad * 1.04f, rad * 1.04f}, new float[]{0f, 0.1f, wall * 0.7f, wall + 0.1f}, 22, STRAW + 0.3f, Carpentry.dye(0xCCB680, 0.88f), 0.05f);
        c.turned(x, wall - 0.10f, z, new float[]{rad * 0.9f, rad * 1.22f, rad * 1.20f, rad * 0.86f, rad * 0.46f, 0.09f}, new float[]{0f, -0.03f, 0.08f, (top - wall) * 0.42f, (top - wall) * 0.76f, top - wall + 0.05f}, 26, STRAW + 0.6f, Carpentry.dye(0xDCC898, 0.96f), 0.03f);
        for (int i = 0; i < 230; i++) {
            float h = hash(i, x, 1061), a = i * 2.4f, t = hash(i, x, 1062), q, y;
            if (i < 120) {
                y = 0.10f + wall * t;
                q = rad * (0.95f + 0.09f * Math.min(1f, t * 1.4f));
            } else {
                y = wall - 0.02f - 0.05f * t;
                q = rad * 1.20f;
            }
            c.log(x + q * 0.98f * cos(a), y, z + q * 0.98f * sin(a), x + (q + 0.05f) * cos(a + 0.1f * (h - 0.5f)), y - 0.10f - 0.12f * h, z + (q + 0.05f) * sin(a), 0.017f, 0.006f, Carpentry.ROPE, h, Carpentry.dye(STRAWS, 0.74f + 0.36f * h), 0f, 0f, 0f);
        }
        float[] rope = Carpentry.dye(HEMP, 0.9f);
        for (int i = 0; i < 6; i++) {
            float a = i * 1.0472f + 0.3f, co = cos(a), si = sin(a), m = rad * 0.89f, y = wall - 0.10f + (top - wall) * 0.42f + 0.02f;
            c.log(x + 0.10f * co, top - 0.06f, z + 0.10f * si, x + m * co, y, z + m * si, 0.018f, 0.018f, Carpentry.ROPE, 0.4f, rope, 0f, 0f, 0f);
            c.log(x + m * co, y, z + m * si, x + rad * 1.25f * co, wall - 0.01f, z + rad * 1.25f * si, 0.018f, 0.018f, Carpentry.ROPE, 0.4f, rope, 0f, 0f, 0f);
            c.log(x + rad * 1.25f * co, wall - 0.01f, z + rad * 1.25f * si, x + rad * 1.25f * co, wall - 0.36f, z + rad * 1.25f * si, 0.016f, 0.016f, Carpentry.ROPE, 0.4f, rope, 0f, 0f, 0f);
            c.crag(x + rad * 1.25f * co, wall - 0.44f, z + rad * 1.25f * si, co, si, 0.085f, 0.075f, 0.075f, 0.1f * i, Carpentry.dye(GREY, 0.95f), true);
        }
        pole(c, x, top - 0.3f, z, x, top + 0.34f, z, 0.05f, POLE);
        c.turned(x, top - 0.10f, z, new float[]{0.15f, 0.20f, 0.17f, 0.06f}, new float[]{0f, 0.06f, 0.16f, 0.24f}, 12, Carpentry.ROPE + 0.5f, Carpentry.dye(0xC4A868, 0.95f), 0f);
    }

    private void granary(Carpentry c) {
        for (int e = -1; e <= 1; e += 2) {
            // The ladder up to the door; a louvre on either side of it.
            pole(c, 0.30f * e, 0f, halfZ + 1.05f, 0.30f * e, 1.22f, halfZ + 0.20f, 0.046f, POLE);
            float x = 1.05f * e, y = 2.30f, z = halfZ + 0.05f;
            c.beam(x, y, z, v(0.26f, 0f, 0f), v(0f, 0.24f, 0f), v(0f, 0f, 0.008f), 0.4f, Carpentry.dye(INSIDE, 1f));
            for (int k = 0; k < 5; k++) {
                c.beam(x, y - 0.19f + 0.095f * k, z + 0.03f, v(0f, 0.045f, -0.030f), v(0.25f, 0f, 0f), v(0f, 0.006f, 0.008f), 0.15f * k, Carpentry.dye(BOARD, 0.95f));
            }
            c.beam(x - 0.28f, y, z + 0.02f, v(0.035f, 0f, 0f), v(0f, 0.29f, 0f), v(0f, 0f, 0.045f), 0.4f, Carpentry.dye(OAK, 1.05f));
            c.beam(x + 0.28f, y, z + 0.02f, v(0.035f, 0f, 0f), v(0f, 0.29f, 0f), v(0f, 0f, 0.045f), 0.4f, Carpentry.dye(OAK, 1.05f));
            c.beam(x, y + 0.27f * e, z + 0.02f, v(0f, 0.035f, 0f), v(0.30f, 0f, 0f), v(0f, 0f, 0.05f), 0.4f, Carpentry.dye(OAK, 1.05f));
            c.beam(x, y - 0.27f * e, z + 0.02f, v(0f, 0.035f, 0f), v(0.30f, 0f, 0f), v(0f, 0f, 0.05f), 0.4f, Carpentry.dye(OAK, 1.05f));
        }
        for (int i = 0; i < 5; i++) {
            float t = (i + 0.8f) / 5.2f;
            c.beam(0f, 1.22f * t, halfZ + 1.05f - 0.85f * t, v(0f, 0f, 0.085f), v(0.31f, 0f, 0f), v(0f, 0.022f, 0f), 0.2f * i, Carpentry.dye(BOARD, 1f));
        }
        // The threshing floor before the man with the flail: straw on trodden earth, sheaves waiting their turn.
        float fx = -1.0f, fz = 2.42f;
        c.turned(fx, -0.10f, fz, new float[]{0.98f, 0.90f, 0.5f, 0.01f}, new float[]{0.05f, 0.125f, 0.145f, 0.15f}, 20, Carpentry.SOIL + 0.4f, Carpentry.dye(0xB09878, 1f), 0.05f);
        for (int k = 0; k < 240; k++) {
            float h = hash(k, 1f, 1071), a = k * 2.4f, d = 0.95f * (float) Math.sqrt((k + 0.5f) / 240f), b = h * 29f, l = 0.08f + 0.09f * h;
            c.log(fx + d * cos(a) - l * cos(b), 0.065f, fz + d * 0.72f * sin(a) - l * sin(b), fx + d * cos(a) + l * cos(b), 0.075f + 0.04f * h, fz + d * 0.72f * sin(a) + l * sin(b), 0.014f, 0.009f, Carpentry.ROPE, h, Carpentry.dye(STRAWS, 0.78f + 0.34f * h), 0f, 0f, 0f);
        }
        for (int k = 0; k < 4; k++) {
            sheaf(c, -1.62f + 0.42f * k - (k == 3 ? 0.20f : 0f), 1.66f - 0.05f * (k & 1) + (k == 3 ? 0.3f : 0f) * 0f, 1.16f + 0.10f * hash(k, 3f, 1071));
        }
        rick(c, -2.62f, 0.5f, 0.74f);
        rick(c, 2.56f, -0.1f, 0.66f);
        // A fork against the one, sacks in a row, corn spilt from a split seam.
        pole(c, -1.94f, 0.03f, 1.34f, -2.12f, 2.05f, 1.06f, 0.028f, POLE);
        for (int e = -1; e <= 1; e++) {
            iron(c, -2.12f, 2.03f, 1.06f, -2.14f + 0.09f * e, 2.36f, 1.01f, 0.017f, 0.008f, IRON);
        }
        int[] dye = {0xCCBA92, 0xBEAA82, 0xD6C6A0};
        for (int i = 0; i < 4; i++) {
            sack(c, 0.92f + 0.46f * i, 0f, 1.96f - 0.13f * i, 0.98f + 0.12f * hash(i, 4f, 1071), dye[i % 3]);
        }
        sack(c, 1.36f, 0.62f, 1.80f, 0.86f, dye[2]);
        for (int i = 0; i < 46; i++) {
            float h = hash(i, 5f, 1071), a = i * 2.4f, d = 0.24f * (float) Math.sqrt((i + 0.5f) / 46f);
            Monuments.ball(c, 0.72f + d * cos(a), 0.025f + 0.06f * (1f - d / 0.24f), 2.26f + d * sin(a), 0.020f + 0.006f * h, 0xE8CC86);
        }
    }

    /** A fish hung by the tail to dry. */
    private static void hung(Carpentry c, float x, float y, float z, float k, int salt) {
        float[] back = Carpentry.dye(salt % 3 == 0 ? 0xA8B6BE : salt % 3 == 1 ? 0xC0B49C : 0x9CAAB2, 1f);
        c.log(x, y + 0.04f, z - 0.03f, x, y - 0.06f, z, 0.010f, 0.010f, Carpentry.ROPE, 0.4f, Carpentry.dye(HEMP, 1f), 0f, 0f, 0f);
        float t = hash(salt, k, 1081) * 1.2f - 0.6f;
        tri(c, v(x - 0.085f * k * cos(t), y + 0.02f, z - 0.085f * k * sin(t)), v(x + 0.085f * k * cos(t), y + 0.02f, z + 0.085f * k * sin(t)), v(x, y - 0.15f * k, z), Carpentry.CAP + 0.4f, Carpentry.dye(0x9AA4AA, 0.9f));
        c.log(x, y - 0.12f * k, z, x, y - 0.33f * k, z, 0.022f * k, 0.072f * k, Carpentry.SCALES, 0.4f, back, 0f, 0f, 0f);
        c.log(x, y - 0.33f * k, z, x, y - 0.52f * k, z, 0.072f * k, 0.060f * k, Carpentry.SCALES, 0.4f, back, 0f, 0f, 0f);
        c.log(x, y - 0.52f * k, z, x, y - 0.64f * k, z, 0.060f * k, 0.022f * k, Carpentry.CAP, 0.4f, Carpentry.dye(0x98A2A8, 0.95f), 0f, 0f, 0f);
    }

    /** Where a knot of the net is that hangs beside the fish house. */
    private static float[] knot(float i, float k, int wide, int deep) {
        float u = i / wide, w = k / deep, bay = u * 2f - (float) Math.floor(u * 2f), sag = 0.72f * bay * (1f - bay);
        return v(-2.02f - 1.44f * u, 2.34f - sag - (1.86f - 0.5f * sag) * w, 0.40f + 0.14f * w + 0.06f * sin(u * 19f) * w);
    }

    private void fishery(Carpentry c) {
        float[] rope = Carpentry.dye(HEMP, 1f), net = Carpentry.dye(0xC4B694, 1f);
        // The rack: two trestles, two rails.
        for (int e = 0; e < 2; e++) {
            float x = 2.08f + 1.24f * e;
            pole(c, x, 0f, 1.10f, x, 2.46f, 0.50f, 0.055f, POLE);
            pole(c, x, 0f, 0.02f, x, 2.46f, 0.62f, 0.055f, POLE);
            pole(c, x, 1.12f, 0.20f, x, 1.12f, 0.92f, 0.036f, POLE);
            ring(c, x, 2.30f, 0.56f, 0.085f, 0.022f, 0, Carpentry.ROPE, rope);
        }
        for (int row = 0; row < 2; row++) {
            float y = row == 0 ? 2.26f : 1.40f, z = row == 0 ? 0.56f : 0.84f;
            pole(c, 1.94f, y, z, 3.46f, y, z, 0.038f, POLE);
            for (int i = 0; i < 8; i++) {
                hung(c, 2.16f + 0.155f * i, y - 0.03f, z + 0.03f, 0.92f + 0.22f * hash(i, row, 1082), i + row * 9);
            }
        }
        // The net on its poles, corks along the head of it and leads along the foot.
        for (int e = 0; e < 3; e++) {
            pole(c, -2.02f - 0.72f * e, 0f, 0.50f, -2.02f - 0.72f * e, 2.50f, 0.38f, 0.050f, POLE);
        }
        int wide = 14, deep = 15;
        for (int i = 0; i < wide; i++) {
            for (int k = 0; k < deep; k++) {
                float[] a = knot(i, k, wide, deep), b = knot(i + 1, k + 1, wide, deep), d = knot(i + 1, k, wide, deep), e = knot(i, k + 1, wide, deep);
                c.log(a[0], a[1], a[2], b[0], b[1], b[2], 0.0075f, 0.0075f, Carpentry.ROPE, 0.4f, net, 0f, 0f, 0f);
                c.log(d[0], d[1], d[2], e[0], e[1], e[2], 0.0075f, 0.0075f, Carpentry.ROPE, 0.4f, net, 0f, 0f, 0f);
            }
            for (int k = 0; k <= deep; k += deep) {
                float[] a = knot(i, k, wide, deep), b = knot(i + 1, k, wide, deep), m = knot(i + 0.5f, k, wide, deep);
                c.log(a[0], a[1], a[2], b[0], b[1], b[2], 0.019f, 0.019f, Carpentry.ROPE, 0.4f, rope, 0f, 0f, 0f);
                if (k == 0 && i % 2 == 0) {
                    c.log(m[0] - 0.05f, m[1], m[2], m[0] + 0.05f, m[1], m[2], 0.060f, 0.060f, Carpentry.CAP, 0.4f, Carpentry.dye(0xCC8A64, 1f), 0f, 0f, 0f);
                } else if (k > 0 && i % 2 == 1) {
                    Monuments.ball(c, m[0], m[1], m[2], 0.036f, LEAD);
                }
            }
        }
        boat(c, 1.05f, 2.25f, 1.42f);
        for (int k = 0; k < 2; k++) {
            // Oars against the wall.
            float x = -1.14f - 0.20f * k, z = halfZ;
            pole(c, x, 0.02f, z + 0.62f, x + 0.05f, 2.36f, z + 0.12f, 0.030f, POLE);
            c.beam(x + 0.045f, 2.10f, z + 0.18f, v(0.085f, 0f, 0f), v(0.008f, 0.34f, -0.072f), v(0f, 0.003f, 0.014f), 0.3f * k, Carpentry.dye(k == 0 ? 0xC87868 : 0xDCD0B0, 1f));
        }
        float[] wood = Carpentry.dye(0xA88C68, 1f), band = Carpentry.dye(IRON, 0.9f);
        c.barrel(-1.02f, 0f, 2.10f, 0.26f, 0.84f, 0.3f, wood, band);
        c.turned(-1.02f, 0.76f, 2.10f, new float[]{0.225f, 0.001f}, new float[]{0f, 0.004f}, 12, Carpentry.POOL + 0.4f, Carpentry.dye(0x3E5C68, 1f), 0f);
        c.barrel(-1.58f, 0f, 1.96f, 0.26f, 0.74f, 0.7f, wood, band);
        for (int i = 0; i < 16; i++) {
            float a = i * 2.4f, d = 0.050f * (float) Math.sqrt(i), h = hash(i, 1f, 1083), x = -1.58f + d * cos(a), z = 1.96f + d * sin(a), t = h * 17f;
            c.log(x - 0.10f * cos(t), 0.74f + 0.05f * h, z - 0.10f * sin(t), x + 0.02f * cos(t), 0.76f + 0.05f * h, z + 0.02f * sin(t), 0.012f, 0.040f, Carpentry.SCALES, h, Carpentry.dye(0xB4C0C8, 0.85f + 0.3f * h), 0f, 0f, 0f);
            c.log(x + 0.02f * cos(t), 0.76f + 0.05f * h, z + 0.02f * sin(t), x + 0.12f * cos(t), 0.75f + 0.05f * h, z + 0.12f * sin(t), 0.040f, 0.012f, Carpentry.SCALES, h, Carpentry.dye(0xB4C0C8, 0.85f + 0.3f * h), 0f, 0f, 0f);
        }
        for (int k = 0; k < 3; k++) {
            // Pots to catch crabs.
            float x = -2.22f - 0.52f * (k % 2) + (k == 2 ? 0.26f : 0f), y = k == 2 ? 0.40f : 0f, z = 1.42f + (k == 1 ? 0.08f : 0f);
            c.turned(x, y, z, new float[]{0.24f, 0.26f, 0.23f, 0.15f, 0.07f, 0.06f}, new float[]{0f, 0.12f, 0.27f, 0.38f, 0.41f, 0.34f}, 14, Carpentry.ROPE + 0.2f * k, Carpentry.dye(0xB89C70, 0.9f), 0.03f);
            ring(c, x, y + 0.10f, z, 0.262f, 0.018f, 0, Carpentry.ROPE, Carpentry.dye(OAK, 1f));
            ring(c, x, y + 0.27f, z, 0.235f, 0.016f, 0, Carpentry.ROPE, Carpentry.dye(OAK, 1f));
        }
        // An anchor against the boat's trestle, a coil of rope.
        float ax = 2.52f, az = 1.52f;
        iron(c, ax, 0.05f, az + 0.24f, ax, 1.05f, az, 0.040f, 0.034f, IRON);
        ring(c, ax, 1.13f, az - 0.01f, 0.070f, 0.018f, 1, Carpentry.CAP, Carpentry.dye(IRON, 1f));
        pole(c, ax - 0.25f, 0.92f, az + 0.03f, ax + 0.25f, 0.92f, az + 0.03f, 0.030f, POLE);
        for (int e = -1; e <= 1; e += 2) {
            iron(c, ax, 0.05f, az + 0.24f, ax + 0.26f * e, 0.18f, az + 0.20f, 0.038f, 0.032f, IRON);
            iron(c, ax + 0.26f * e, 0.18f, az + 0.20f, ax + 0.33f * e, 0.40f, az + 0.15f, 0.050f, 0.010f, IRON);
        }
        for (int k = 0; k < 5; k++) {
            ring(c, 0.16f, 0.035f + 0.045f * k, 1.56f, 0.23f - 0.016f * k, 0.027f, 0, Carpentry.ROPE, rope);
        }
    }

    /** A boat keel up on two billets, plank over plank. */
    private static void boat(Carpentry c, float x, float z, float half) {
        int parts = 12, strakes = 5;
        for (int e = -1; e <= 1; e += 2) {
            for (int s = 0; s < strakes; s++) {
                for (int i = 0; i < parts; i++) {
                    float[][] q = new float[4][];
                    for (int k = 0; k < 4; k++) {
                        float t = -1f + 2f * (i + (k == 1 || k == 2 ? 1 : 0)) / parts, a = (s + (k > 1 ? 1.12f : 0f)) / strakes * 1.5708f, full = (float) Math.pow(Math.max(0.0, 1.0 - Math.pow(Math.abs(t), 2.6)), 0.75);
                        float lap = k > 1 ? 0f : 0.022f;
                        q[k] = v(x + half * t + 0.05f * sin(a) * Math.signum(t), 0.14f + (0.56f * sin(a) + lap) * (0.35f + 0.65f * full) + 0.10f * t * t, z + e * (0.60f * full * cos(a) + lap));
                    }
                    float ux = (q[1][0] - q[0][0]) / 2f, uy = (q[1][1] - q[0][1]) / 2f, uz = (q[1][2] - q[0][2]) / 2f, wx = (q[3][0] - q[0][0]) / 2f, wy = (q[3][1] - q[0][1]) / 2f, wz = (q[3][2] - q[0][2]) / 2f;
                    float nx = uy * wz - uz * wy, ny = uz * wx - ux * wz, nz = ux * wy - uy * wx, l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                    if (l < 1e-5f) {
                        continue;
                    }
                    l = (ny + nz * e < 0f ? -l : l) / 0.014f;
                    float mx = 0f, my = 0f, mz = 0f;
                    for (float[] p : q) {
                        mx += p[0] / 4f;
                        my += p[1] / 4f;
                        mz += p[2] / 4f;
                    }
                    c.beam(mx, my, mz, v(wx, wy, wz), v(ux, uy, uz), v(nx / l, ny / l, nz / l), hash(s, e + i / 4, 1084), Carpentry.dye(0xB09470, 0.78f + 0.30f * hash(s, e + i / 4, 1085)));
                }
            }
        }
        for (int i = 0; i < parts; i++) {
            float t = -1f + 2f * i / parts, u = -1f + 2f * (i + 1f) / parts, a = (float) Math.pow(Math.max(0.0, 1.0 - Math.pow(Math.abs(t), 2.6)), 0.75), b = (float) Math.pow(Math.max(0.0, 1.0 - Math.pow(Math.abs(u), 2.6)), 0.75);
            c.log(x + half * t, 0.17f + 0.58f * (0.35f + 0.65f * a) + 0.10f * t * t, z, x + half * u, 0.17f + 0.58f * (0.35f + 0.65f * b) + 0.10f * u * u, z, 0.042f, 0.042f, Carpentry.PILE, 0.4f, Carpentry.dye(OAK, 1f), 0f, 0f, -99f);
        }
        for (int e = -1; e <= 1; e += 2) {
            c.log(x + half * 0.5f * e, 0.08f, z - 0.66f, x + half * 0.5f * e, 0.08f, z + 0.66f, 0.10f, 0.10f, Carpentry.LOG, 0.4f, Carpentry.dye(BARK, 1f), 0f, 0f, 0f);
        }
    }

    private void lodge(Carpentry c) {
        float z = halfZ + 0.60f, y = 2.48f;
        float[] horn = Carpentry.dye(HORN, 0.95f), bone = Carpentry.dye(0xF0E8D6, 1f);
        // A stag's skull over the door on a board, its antlers spread before the eaves.
        c.beam(0f, y + 0.02f, z - 0.16f, v(0.20f, 0f, 0f), v(0f, 0.30f, 0f), v(0f, 0f, 0.03f), 0.4f, Carpentry.dye(OAK, 0.95f));
        pole(c, 0f, y + 0.18f, halfZ, 0f, y + 0.06f, z - 0.14f, 0.05f, OAK);
        for (int e = -1; e <= 1; e += 2) {
            float[][] beam = {{0.07f, 0.12f, 0f}, {0.34f, 0.32f, 0.06f}, {0.58f, 0.66f, 0.10f}, {0.56f, 1.10f, 0.12f}};
            float[] thick = {0.050f, 0.046f, 0.038f, 0.012f};
            for (int k = 0; k < 3; k++) {
                c.log(beam[k][0] * e, y + beam[k][1], z + beam[k][2], beam[k + 1][0] * e, y + beam[k + 1][1], z + beam[k + 1][2], thick[k], thick[k + 1], Carpentry.CAP, 0.4f, horn, 0f, 0f, 0f);
            }
            float[][] tines = {{0.16f, 0.19f, 0.02f, 0.18f, 0.42f, 0.28f}, {0.34f, 0.32f, 0.06f, 0.30f, 0.66f, 0.24f}, {0.49f, 0.53f, 0.08f, 0.80f, 0.62f, 0.26f}, {0.58f, 0.68f, 0.10f, 0.86f, 0.94f, 0.16f}, {0.57f, 0.84f, 0.11f, 0.40f, 1.12f, 0.16f}};
            for (float[] t : tines) {
                c.log(t[0] * e, y + t[1], z + t[2], t[3] * e, y + t[4], z + t[5], 0.034f, 0.009f, Carpentry.CAP, 0.4f, horn, 0f, 0f, 0f);
            }
            Monuments.ball(c, 0.072f * e, y + 0.035f, z + 0.075f, 0.030f, 0x2A2420);
        }
        c.log(0f, y + 0.12f, z - 0.02f, 0f, y - 0.02f, z + 0.03f, 0.105f, 0.090f, Carpentry.CAP, 0.4f, bone, 0f, 0f, 0f);
        c.log(0f, y - 0.02f, z + 0.03f, 0f, y - 0.27f, z + 0.10f, 0.080f, 0.042f, Carpentry.CAP, 0.4f, bone, 0f, 0f, 0f);
        stretched(c, -2.76f, 0.55f, 0xD0AC84, 1);
        stretched(c, 2.74f, 0.80f, 0xB89070, 2);
        stretched(c, 2.80f, -0.75f, 0xDCC09C, 3);
        // By the wall: a bow, a quiver of arrows, spears for boar, firewood, a seat.
        float wz = halfZ + 0.24f;
        for (int i = 0; i < 10; i++) {
            float t = -1f + 0.2f * i, q = t + 0.2f;
            iron(c, 0.60f + 0.20f * (1f - t * t), 1.36f + 0.72f * t, wz, 0.60f + 0.20f * (1f - q * q), 1.36f + 0.72f * q, wz, 0.022f, 0.022f, 0xB88E62);
        }
        iron(c, 0.60f, 0.64f, wz, 0.60f, 2.08f, wz, 0.006f, 0.006f, 0xE8DEC8);
        for (int k = 0; k < 2; k++) {
            float x = -0.62f - 0.13f * k;
            pole(c, x, 0.02f, halfZ + 0.78f, x + 0.03f, 2.34f, wz - 0.02f, 0.024f, POLE);
            iron(c, x + 0.03f, 2.34f, wz - 0.02f, x + 0.03f, 2.48f, wz - 0.05f, 0.020f, 0.046f, BRIGHT);
            iron(c, x + 0.03f, 2.48f, wz - 0.05f, x + 0.03f, 2.72f, wz - 0.10f, 0.046f, 0.004f, BRIGHT);
            iron(c, x - 0.06f, 2.32f, wz - 0.015f, x + 0.12f, 2.32f, wz - 0.015f, 0.014f, 0.014f, IRON);
        }
        wood(c, -1.30f, halfZ + 0.52f, false);
        bench(c, 1.24f, halfZ + 0.56f);
    }

    /** A hide laced into a frame of poles to dry. */
    private static void stretched(Carpentry c, float x, float z, int rgb, int salt) {
        float lean = 0.095f;
        for (int e = -1; e <= 1; e += 2) {
            float y = e < 0 ? 0.34f : 2.34f;
            pole(c, x + 0.60f * e, 0f, z + 0.13f, x + 0.60f * e, 2.52f, z - 0.11f, 0.046f, POLE);
            pole(c, x - 0.72f, y, z + 0.16f - lean * y, x + 0.72f, y, z + 0.16f - lean * y, 0.040f, POLE);
            for (int k = -1; k <= 1; k += 2) {
                ring(c, x + 0.60f * e, k < 0 ? 0.34f : 2.34f, z + 0.13f - lean * (k < 0 ? 0.34f : 2.34f), 0.062f, 0.020f, 1, Carpentry.ROPE, Carpentry.dye(HEMP, 1f));
            }
        }
        // As it came off the beast: neck, four legs, tail.
        float[][] rim = {{0f, 2.14f}, {0.15f, 2.05f}, {0.20f, 1.84f}, {0.45f, 2.00f}, {0.48f, 1.78f}, {0.30f, 1.56f}, {0.32f, 1.08f}, {0.49f, 0.80f}, {0.44f, 0.60f}, {0.21f, 0.76f}, {0.05f, 0.52f}};
        float[] heart = v(x, 1.34f, z + 0.15f - lean * 1.34f), dark = Carpentry.dye(rgb, 0.78f), lace = Carpentry.dye(0xE0D6BC, 1f);
        for (int e = -1; e <= 1; e += 2) {
            float[] before = null;
            for (int i = 0; i < rim.length; i++) {
                float k = 0.95f + 0.09f * hash(i, e, 1090 + salt);
                float[] p = v(x + e * rim[i][0] * k, rim[i][1], z + 0.145f - lean * rim[i][1]);
                if (before != null) {
                    float[] a = v((before[0] + heart[0]) / 2f, (before[1] + heart[1]) / 2f, (before[2] + heart[2]) / 2f + 0.01f), b = v((p[0] + heart[0]) / 2f, (p[1] + heart[1]) / 2f, (p[2] + heart[2]) / 2f + 0.01f);
                    float shade = 0.92f + 0.14f * hash(i, e, 1094 + salt);
                    tri(c, heart, a, b, Carpentry.CAP + 0.4f, Carpentry.dye(rgb, 1.06f));
                    tri(c, a, before, p, Carpentry.CAP + 0.4f, Carpentry.dye(rgb, shade));
                    tri(c, a, p, b, Carpentry.CAP + 0.4f, Carpentry.dye(rgb, shade));
                    c.log(before[0], before[1], before[2], p[0], p[1], p[2], 0.017f, 0.017f, Carpentry.CAP, 0.4f, dark, 0f, 0f, 0f);
                }
                if (i == 1 || i == 3 || i == 4 || i >= 6 && i <= 8) {
                    boolean flat = i == 1 || i == 8;
                    float ty = i == 1 ? 2.34f : i == 8 ? 0.34f : p[1];
                    c.log(p[0], p[1], p[2], flat ? p[0] : x + 0.60f * e, ty, z + 0.145f - lean * ty, 0.010f, 0.010f, Carpentry.ROPE, 0.4f, lace, 0f, 0f, 0f);
                }
                before = p;
            }
        }
    }

    private static void sawn(Carpentry c, float x0, float y0, float z0, float x1, float y1, float z1, float r, float h, float shade) {
        c.log(x0, y0, z0, x1, y1, z1, r, r * 0.97f, Carpentry.LOG, h, Carpentry.dye(BARK, shade), 0f, 0.004f, 0f);
        float l = (float) Math.sqrt((x1 - x0) * (x1 - x0) + (y1 - y0) * (y1 - y0) + (z1 - z0) * (z1 - z0)), dx = (x1 - x0) / l * 0.008f, dy = (y1 - y0) / l * 0.008f, dz = (z1 - z0) / l * 0.008f;
        c.log(x1, y1, z1, x1 + dx, y1 + dy, z1 + dz, r * 0.86f, r * 0.85f, Carpentry.PLANK, h, Carpentry.dye(CUT, shade), 0f, 0f, 0f);
        c.log(x0, y0, z0, x0 - dx, y0 - dy, z0 - dz, r * 0.88f, r * 0.87f, Carpentry.PLANK, h, Carpentry.dye(CUT, shade), 0f, 0f, 0f);
    }

    private void sawmill(Carpentry c) {
        float[] steel = Carpentry.dye(BRIGHT, 1f);
        float tz = 0.72f, ty = 1.16f;
        for (int e = -1; e <= 1; e += 2) {
            for (int k = -1; k <= 1; k += 2) {
                // Trestles, and the trunk on them.
                float z = tz + 0.17f * k;
                pole(c, 0.86f * e - 0.34f, 0f, z, 0.86f * e + 0.22f, ty + 0.12f, z, 0.052f, POLE);
                pole(c, 0.86f * e + 0.34f, 0f, z, 0.86f * e - 0.22f, ty + 0.12f, z, 0.052f, POLE);
            }
            pole(c, 0.86f * e, 0.52f, tz - 0.27f, 0.86f * e, 0.52f, tz + 0.27f, 0.038f, POLE);
        }
        sawn(c, -1.46f, ty, tz, 1.46f, ty, tz, 0.21f, 0.3f, 1f);
        // Squared as far as the saw has come, and the saw standing in the cut: a blade strained in a frame.
        c.beam(0.88f, ty + 0.19f, tz, v(0f, 0f, 0.155f), v(0.57f, 0f, 0f), v(0f, 0.022f, 0f), 0.4f, Carpentry.dye(0xE4CCA0, 1f));
        float sx = 0.26f;
        c.beam(sx, ty + 0.10f, tz + 0.02f, v(0f, 0f, 0.085f), v(0f, 0.86f, 0f), v(0.008f, 0f, 0f), 0.4f, steel);
        for (int i = 0; i < 24; i++) {
            float y = ty - 0.70f + 0.066f * i;
            tri(c, v(sx, y, tz + 0.10f), v(sx, y + 0.060f, tz + 0.10f), v(sx + 0.006f, y + 0.012f, tz + 0.155f), Carpentry.CAP + 0.4f, steel);
        }
        for (int e = -1; e <= 1; e += 2) {
            pole(c, sx, ty + 0.10f + 0.88f * e, tz - 0.50f, sx, ty + 0.10f + 0.88f * e, tz + 0.52f, 0.042f, POLE);
            pole(c, sx, ty - 0.82f, tz + 0.44f * e, sx, ty + 1.02f, tz + 0.44f * e, 0.034f, POLE);
        }
        for (int k = 0; k < 2; k++) {
            // Saws hung on the back wall, a rope between them.
            float x = -0.84f + 1.66f * k, z = -halfZ + 0.13f;
            c.beam(x, 1.42f, z, v(0f, 0.095f, 0f), v(0.50f, 0.03f - 0.06f * k, 0f), v(0f, 0f, 0.006f), 0.4f, steel);
            for (int i = 0; i < 12; i++) {
                float u = -0.48f + 0.08f * i, y = 1.42f - 0.09f + (0.06f - 0.12f * k) * u;
                tri(c, v(x + u, y, z), v(x + u + 0.07f, y, z), v(x + u + 0.035f, y - 0.05f, z), Carpentry.CAP + 0.4f, steel);
            }
            pole(c, x - 0.54f, 1.26f, z, x - 0.54f, 1.58f, z, 0.030f, POLE);
            ring(c, 0.02f, 1.36f, z + 0.03f * k, 0.17f - 0.03f * k, 0.022f, 1, Carpentry.ROPE, Carpentry.dye(HEMP, 1f));
        }
        int k = 0;
        for (int row = 0; row < 3; row++) {
            // The log pile between its stakes, ends to the front.
            for (int i = 0; i < 4 - row; i++, k++) {
                float x = 2.28f + (i + row * 0.5f) * 0.44f, y = 0.21f + 0.375f * row, h = hash(k, 1f, 1101);
                sawn(c, x, y, -1.05f - 0.12f * h, x, y, 1.02f + 0.20f * hash(k, 2f, 1101), 0.196f + 0.020f * h, h, 0.85f + 0.3f * h);
            }
        }
        for (int e = -1; e <= 1; e += 2) {
            pole(c, 2.00f, 0f, 0.70f * e, 1.98f, 1.10f, 0.70f * e, 0.052f, POLE);
            pole(c, 3.88f, 0f, 0.70f * e, 3.91f, 1.10f, 0.70f * e, 0.052f, POLE);
        }
        for (int layer = 0; layer < 6; layer++) {
            // Boards stacked on sticks to season.
            float y = 0.12f + 0.165f * layer;
            for (int i = 0; i < 5; i++) {
                float h = hash(layer, i, 1102), slip = 0.09f * (h - 0.5f);
                c.beam(-2.66f + slip, y, -0.54f + 0.25f * i, v(0f, 0f, 0.115f), v(0.72f, 0f, 0f), v(0f, 0.032f, 0f), h, Carpentry.dye(FRESH, 0.78f + 0.32f * hash(i, layer, 1103)));
            }
            for (int e = -1; e <= 1; e += 2) {
                c.beam(-2.66f + 0.50f * e, y - 0.082f, -0.04f, v(0.035f, 0f, 0f), v(0f, 0f, 0.64f), v(0f, 0.045f, 0f), 0.4f, Carpentry.dye(OAK, 1f));
            }
        }
        // Sawdust heaped under the cut, shavings and bark about, a stump with an axe in it.
        c.turned(sx, -0.02f, tz + 0.10f, new float[]{0.82f, 0.46f, 0.20f, 0.01f}, new float[]{0.01f, 0.10f, 0.25f, 0.30f}, 16, Carpentry.CAP + 0.3f, Carpentry.dye(0xE6D0A4, 0.95f), 0.10f);
        for (int i = 0; i < 90; i++) {
            float h = hash(i, 1f, 1104), x = -1.5f + 3.1f * hash(i, 2f, 1104), z = 0.2f + 2.5f * hash(i, 3f, 1104), a = h * 23f;
            c.beam(x, 0.028f, z, v(0.026f * sin(a), 0f, -0.026f * cos(a)), v(0.075f * cos(a), 0.008f, 0.075f * sin(a)), v(0f, 0.007f, 0f), h, Carpentry.dye(i % 4 == 0 ? BARK : 0xE8D4AA, 0.85f + 0.3f * h));
        }
        sawn(c, -1.62f, -0.05f, 2.02f, -1.62f, 0.58f, 2.02f, 0.32f, 0.5f, 0.95f);
        pole(c, -1.56f, 0.70f, 2.02f, -1.00f, 1.42f, 2.12f, 0.028f, POLE);
        c.beam(-1.60f, 0.68f, 2.02f, v(0.05f, 0.07f, 0.01f), v(0.085f, -0.10f, 0.01f), v(0f, 0f, 0.026f), 0.4f, steel);
        grindstone(c, -2.55f, 1.62f);
    }

    private static void grindstone(Carpentry c, float x, float z) {
        float y = 0.86f, r = 0.36f;
        for (int e = -1; e <= 1; e += 2) {
            pole(c, x - 0.34f, 0f, z + 0.16f * e, x - 0.02f, y + 0.05f, z + 0.15f * e, 0.040f, POLE);
            pole(c, x + 0.34f, 0f, z + 0.16f * e, x + 0.02f, y + 0.05f, z + 0.15f * e, 0.040f, POLE);
            pole(c, x - 0.24f, 0.28f, z + 0.16f * e, x + 0.24f, 0.28f, z + 0.16f * e, 0.030f, POLE);
        }
        c.log(x, y, z - 0.075f, x, y, z + 0.075f, r, r, Carpentry.CAP, 0.4f, Carpentry.dye(0xC4BCAC, 1f), 0f, 0f, 0f);
        ring(c, x, y, z + 0.078f, r * 0.62f, 0.010f, 1, Carpentry.CAP, Carpentry.dye(GREY, 0.8f));
        iron(c, x, y, z - 0.24f, x, y, z + 0.30f, 0.026f, 0.026f, IRON);
        iron(c, x, y, z + 0.30f, x + 0.12f, y - 0.16f, z + 0.30f, 0.022f, 0.022f, IRON);
        pole(c, x + 0.12f, y - 0.16f, z + 0.30f, x + 0.12f, y - 0.16f, z + 0.46f, 0.026f, POLE);
    }

    private static void box(Carpentry c, float x, float y, float z, float a, float b, float d, int rgb, float shade) {
        float[][] n = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, 0, 1}, {0, 0, -1}};
        for (float[] f : n) {
            float[] u = f[0] != 0f ? v(0f, 0f, d) : v(a, 0f, 0f), w = f[1] != 0f ? v(0f, 0f, d) : v(0f, b, 0f);
            float mx = x + f[0] * a, my = y + f[1] * b, mz = z + f[2] * d;
            quad(c, v(mx - u[0] - w[0], my - u[1] - w[1], mz - u[2] - w[2]), v(mx + u[0] - w[0], my + u[1] - w[1], mz + u[2] - w[2]), v(mx + u[0] + w[0], my + u[1] + w[1], mz + u[2] + w[2]), v(mx - u[0] + w[0], my - u[1] + w[1], mz - u[2] + w[2]),
                    f[0], f[1], f[2], Carpentry.CAP + 0.4f, Carpentry.dye(rgb, shade), 0f);
        }
    }

    private static void anvil(Carpentry c, float x, float z, float shade) {
        sawn(c, x, -0.05f, z, x, 0.74f, z, 0.31f, 0.4f, 0.95f * shade);
        ring(c, x, 0.60f, z, 0.315f, 0.020f, 0, Carpentry.CAP, Carpentry.dye(IRON, shade));
        box(c, x, 0.80f, z, 0.24f, 0.055f, 0.17f, 0x7C7E82, shade);
        box(c, x, 0.94f, z, 0.13f, 0.10f, 0.10f, 0x74767A, shade);
        box(c, x + 0.03f, 1.12f, z, 0.34f, 0.085f, 0.155f, 0x888C92, shade);
        box(c, x + 0.03f, 1.21f, z, 0.33f, 0.008f, 0.145f, BRIGHT, shade);
        iron(c, x - 0.28f, 1.14f, z, x - 0.68f, 1.17f, z, 0.085f, 0.014f, 0x888C92);
    }

    private void smithy(Carpentry c) {
        float fx = 0.85f, fz = 1.62f;
        // The hearth of dressed stone under its hood.
        for (int r = 0; r < 4; r++) {
            for (int k = 0; k < 3; k++) {
                float h = hash(k, r, 1111), x = fx - 0.64f + (k + 0.5f) * 1.28f / 3f + (r % 2 == 0 ? 0.03f : -0.03f);
                c.block(x, 0.12f + 0.23f * r, fz, v(0.208f, 0f, 0f), v(0f, 0.112f, 0f), v(0f, 0f, 0.40f - 0.01f * h), h, Carpentry.dye(h < 0.3f ? WARM : GREY, 0.66f + 0.3f * h));
            }
        }
        for (int e = -1; e <= 1; e += 2) {
            // A kerb round the coals.
            c.block(fx + 0.62f * e, 0.99f, fz, v(0.08f, 0f, 0f), v(0f, 0.08f, 0f), v(0f, 0f, 0.44f), 0.4f, Carpentry.dye(0xC0B8AA, 0.85f));
            c.block(fx, 0.97f + 0.02f * e, fz + 0.38f * e, v(0.55f, 0f, 0f), v(0f, 0.07f, 0f), v(0f, 0f, 0.07f), 0.6f, Carpentry.dye(0xC0B8AA, 0.85f));
        }
        float[][] up = {v(fx - 0.56f, 2.72f, halfZ + 0.08f), v(fx + 0.56f, 2.72f, halfZ + 0.08f), v(fx + 0.66f, 1.90f, fz + 0.18f), v(fx - 0.66f, 1.90f, fz + 0.18f)};
        float[] hood = Carpentry.dye(0x5E5854, 1f);
        quad(c, up[3], up[2], up[1], up[0], 0f, 0.58f, 0.81f, Carpentry.CAP + 0.4f, hood, 0f);
        tri(c, up[0], up[3], v(fx - 0.66f, 1.90f, halfZ + 0.08f), Carpentry.CAP + 0.4f, hood);
        tri(c, up[1], up[2], v(fx + 0.66f, 1.90f, halfZ + 0.08f), Carpentry.CAP + 0.4f, hood);
        iron(c, fx - 0.67f, 1.90f, fz + 0.19f, fx + 0.67f, 1.90f, fz + 0.19f, 0.026f, 0.026f, IRON);
        for (int i = 0; i < 70; i++) {
            float h = hash(i, 1f, 1112), a = i * 2.4f, q = (float) Math.sqrt((i + 0.5f) / 70f), r = 0.055f + 0.025f * h;
            int since = c.corners();
            c.crag(fx + 0.48f * q * cos(a), 1.10f - 0.12f * q * q, fz + 0.28f * q * sin(a), cos(h * 20f), sin(h * 20f), r, r * 0.8f, r * 0.9f, h, Carpentry.dye(0x4A4440, 1f), true);
            if (q < 0.85f || i % 3 == 0) {
                c.kindle(since, Carpentry.COALS + h * 0.98f, 1f - 0.45f * q);
            }
        }
        iron(c, fx + 0.10f, 1.16f, fz + 0.04f, fx - 0.30f, 1.14f, fz + 0.84f, 0.022f, 0.022f, IRON);
        // The bellows and the pole that works them, out to where the helper stands.
        float bx = 1.86f, bz = fz + 0.06f, by = 0.92f;
        for (int e = -1; e <= 1; e += 2) {
            for (int k = 0; k < 5; k++) {
                float u = k / 4f, w = 0.24f * (float) Math.sqrt(Math.max(0.05, 1.0 - (u - 0.55) * (u - 0.55) * 3.2)), x = bx - 0.22f + 0.66f * u;
                c.beam(x, by + (0.06f + 0.13f * u) * e, bz, v(0f, 0f, w), v(0.088f, 0.017f * e, 0f), v(0f, 0.018f, 0f), 0.4f, Carpentry.dye(BOARD, 1f));
            }
        }
        for (int k = 0; k < 4; k++) {
            float u = (k + 0.5f) / 4f, w = 0.22f * (float) Math.sqrt(Math.max(0.05, 1.0 - (u - 0.55) * (u - 0.55) * 3.2)), x = bx - 0.22f + 0.66f * u;
            c.turned(x, by - 0.05f - 0.13f * u, bz, new float[]{w * 0.92f, w * 0.70f, w * 0.92f, w * 0.70f, w * 0.92f}, new float[]{0f, (0.10f + 0.26f * u) * 0.25f, (0.10f + 0.26f * u) * 0.5f, (0.10f + 0.26f * u) * 0.75f, 0.10f + 0.26f * u}, 10, Carpentry.CAP + 0.4f, Carpentry.dye(0xA07858, 0.95f), 0f);
        }
        iron(c, bx - 0.20f, by, bz, bx - 0.44f, by + 0.10f, bz - 0.02f, 0.060f, 0.034f, IRON);
        for (int e = -1; e <= 1; e += 2) {
            pole(c, bx + 0.10f, 0f, bz + 0.30f * e, bx + 0.10f, 1.72f, bz + 0.26f * e, 0.048f, POLE);
        }
        pole(c, bx + 0.10f, 1.70f, bz - 0.30f, bx + 0.10f, 1.70f, bz + 0.30f, 0.040f, POLE);
        pole(c, bx - 0.30f, 1.84f, bz, bx + 1.16f, 1.56f, bz + 0.02f, 0.036f, POLE);
        c.log(bx + 0.42f, by + 0.20f, bz, bx + 0.42f, 1.70f, bz, 0.016f, 0.016f, Carpentry.ROPE, 0.4f, Carpentry.dye(HEMP, 1f), 0f, 0f, 0f);
        float ax = -0.60f, az = 2.30f;
        anvil(c, ax, az, 1f);
        pole(c, ax + 0.06f, 1.26f, az + 0.05f, ax + 0.44f, 1.29f, az + 0.14f, 0.022f, POLE);
        box(c, ax + 0.03f, 1.28f, az + 0.04f, 0.045f, 0.055f, 0.090f, IRON, 1f);
        for (int e = -1; e <= 1; e += 2) {
            iron(c, ax + 0.36f, 0.02f, az + 0.34f, ax + 0.30f + 0.045f * e, 0.72f, az + 0.20f, 0.016f, 0.014f, IRON);
        }
        // Blades on a rack at the end of the house, a tub, a wheel to be tyred, charcoal and a shovel.
        pole(c, -halfX - 0.14f, 1.06f, -0.55f, -halfX - 0.14f, 1.06f, 0.95f, 0.035f, POLE);
        for (int i = 0; i < 4; i++) {
            float z = -0.35f + 0.36f * i, x0 = -halfX - 0.50f, x1 = -halfX - 0.19f;
            c.beam((x0 + x1) / 2f, 0.64f, z, v(0f, 0f, 0.042f), v((x1 - x0) / 2f, 0.58f, 0f), v(0.010f, -0.005f, 0f), 0.4f, Carpentry.dye(BRIGHT, 1f));
            iron(c, x1, 1.22f, z - 0.14f, x1, 1.22f, z + 0.14f, 0.022f, 0.022f, IRON);
            iron(c, x1, 1.22f, z, x1 + 0.07f, 1.48f, z, 0.028f, 0.026f, 0x8A6448);
            Monuments.ball(c, x1 + 0.08f, 1.52f, z, 0.040f, IRON);
        }
        float[] wood = Carpentry.dye(0xA88C68, 1f), band = Carpentry.dye(IRON, 0.9f);
        c.barrel((float) TUB[0], 0f, (float) TUB[2], 0.29f, 0.86f, 0.4f, wood, band);
        c.turned((float) TUB[0], 0.78f, (float) TUB[2], new float[]{0.25f, 0.001f}, new float[]{0f, 0.004f}, 12, Carpentry.POOL + 0.4f, Carpentry.dye(0x3E5C68, 1f), 0f);
        iron(c, (float) TUB[0] + 0.08f, 0.70f, (float) TUB[2], (float) TUB[0] + 0.28f, 1.42f, (float) TUB[2] - 0.08f, 0.020f, 0.018f, IRON);
        grindstone(c, -1.72f, 2.02f);
        wheel(c, -0.36f, halfZ + 0.22f);
        for (int i = 0; i < 130; i++) {
            float h = hash(i, 1f, 1113), a = i * 2.4f, q = (float) Math.sqrt((i + 0.5f) / 130f), r = 0.085f + 0.045f * h;
            c.crag(2.62f + 0.58f * q * cos(a), 0.50f * (1f - q * q), 0.35f + 0.55f * q * sin(a), cos(h * 20f), sin(h * 20f), r, r * 0.8f, r * 0.8f, h, Carpentry.dye(i % 3 == 0 ? 0x5A5450 : 0x3E3A38, 0.9f + 0.3f * h), true);
        }
        pole(c, 2.26f, 0.10f, 1.02f, 2.50f, 1.66f, 0.66f, 0.028f, POLE);
        c.beam(2.22f, 0.20f, 1.06f, v(0.12f, 0f, 0.03f), v(-0.03f, 0.19f, -0.05f), v(0f, 0.004f, 0.012f), 0.4f, Carpentry.dye(IRON, 1.1f));
    }

    // ---------------------------------------------------------- what is left

    @Override
    void ruin(Carpentry c, int any, int v) {
        super.ruin(c, style == SMITHY ? 1 : style == LODGE ? 3 : PLANKED, v);
        float[] burnt = Carpentry.dye(CHAR, 1.3f);
        switch (style) {
            case GRANARY:
                // Grain, scorched on the heap and golden under it.
                c.turned(0.6f, 0.15f, 1.5f, new float[]{1.05f, 0.80f, 0.42f, 0.02f}, new float[]{-0.15f, 0.22f, 0.46f, 0.56f}, 18, Carpentry.CAP + 0.3f, Carpentry.dye(0xD8BC7C, 0.85f), 0.10f);
                for (int i = 0; i < 90; i++) {
                    float h = hash(i, 1f, 1121), a = i * 2.4f, q = (float) Math.sqrt((i + 0.5f) / 90f);
                    c.crag(0.6f + 0.95f * q * cos(a), 0.15f + 0.54f * (1f - q * q), 1.5f + 0.95f * q * sin(a), 1f, 0f, 0.06f, 0.03f, 0.05f, h, Carpentry.dye(q < 0.55f ? CHAR : 0xC8A868, 0.8f + 0.5f * h), true);
                }
                sack(c, -1.1f, 0f, 2.1f, 0.95f, 0x9A8A6C);
                break;
            case FISHERY:
                for (int e = -1; e <= 1; e += 2) {
                    c.log(1.3f + 0.85f * e, 0f, 2.3f, 1.3f + 0.80f * e, 1.6f + 0.3f * e, 2.3f, 0.060f, 0.040f, Carpentry.LOG, 0.4f, burnt, 0f, 0.004f, 0f);
                }
                c.log(0.45f, 1.24f, 2.3f, 2.2f, 1.72f, 2.3f, 0.040f, 0.034f, Carpentry.LOG, 0.4f, burnt, 0f, 0.003f, 0f);
                for (int i = 0; i < 5; i++) {
                    hung(c, 0.72f + 0.30f * i, 1.28f + 0.083f * i, 2.33f, 0.9f, i);
                }
                break;
            case LODGE:
                for (int e = -1; e <= 1; e += 2) {
                    iron(c, -0.6f + 0.07f * e, 0.18f, 2.2f, -0.6f + 0.42f * e, 0.48f, 2.28f, 0.045f, 0.036f, 0xD4C8AC);
                    iron(c, -0.6f + 0.42f * e, 0.48f, 2.28f, -0.6f + 0.54f * e, 0.92f, 2.14f, 0.036f, 0.010f, 0xD4C8AC);
                    iron(c, -0.6f + 0.42f * e, 0.48f, 2.28f, -0.6f + 0.70f * e, 0.64f, 2.36f, 0.030f, 0.009f, 0xD4C8AC);
                }
                iron(c, -0.6f, 0.16f, 2.10f, -0.6f, 0.08f, 2.50f, 0.11f, 0.045f, 0xDED2B8);
                break;
            case SAWMILL:
                c.beam(0.2f, 0.42f, 2.3f, v(-0.03f, 0.13f, 0f), v(1.05f, 0.22f, 0f), v(0f, 0f, 0.012f), 0.4f, Carpentry.dye(0x9A8474, 1f));
                for (int i = 0; i < 3; i++) {
                    float x = -1.9f, y = i == 2 ? 0.56f : 0.20f, z = 2.2f + (i == 2 ? 0.21f : 0.42f * i);
                    c.log(x, y, z, x + 1.35f, y, z + 0.05f, 0.20f, 0.19f, Carpentry.LOG, 0.3f * i, Carpentry.dye(CHAR, 1.1f + 0.3f * i), 0f, 0.004f, 0f);
                }
                break;
            default:
                anvil(c, 0.5f, 2.3f, 0.62f);
                for (int i = 0; i < 4; i++) {
                    iron(c, 1.45f + 0.13f * i, 0.05f, 2.0f, 1.60f + 0.07f * i, 0.05f, 2.8f, 0.022f, 0.020f, 0x8A7668);
                }
        }
    }
}
