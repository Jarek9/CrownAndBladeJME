package com.crownandblade.render;

import com.jme3.scene.Mesh;
import com.jme3.scene.VertexBuffer;
import com.jme3.util.BufferUtils;
import java.util.Arrays;

/**
 * Builds things of timber for the Timber shader: planks, logs, ropes and the
 * stones they rest on, one after another into one mesh.
 *
 * Every corner carries where on the piece it lies - along the grain from its
 * middle, and across it - what the piece is, with a number of its own as the
 * fraction, and how high it stands over the ground or the water under it.
 */
final class Carpentry {

    /** What a piece is; as the shader knows it. */
    static final int PLANK = 0, LOG = 1, PILE = 2, END = 3, ROPE = 4, STONE = 5, SOIL = 6, NET = 7, SCALES = 8, FROND = 9, CAP = 10, HAY = 11, POOL = 12, CLOTH = 13, COALS = 14, LEAF = 15;
    /** What lies on the water. */
    static final int COLLAR = 0, WAKE = 1, SHADOW = 2, WEED = 3, RAPID = 4, FALL = 5, CHURN = 6, SPRAY = 7, SWELL = 8;

    private float[] pos = new float[4096], nor = new float[4096], tex = new float[6000], col = new float[6000];
    private int n;

    int corners() {
        return n;
    }

    /** For things seen from afar: nothing that would be thinner than a dot, and round timber with few sides. */
    boolean plain;

    void corner(float x, float y, float z, float nx, float ny, float nz, float u, float v, float what, float over, float[] rgb, float worn) {
        if ((n + 1) * 4 > tex.length) {
            tex = Arrays.copyOf(tex, tex.length * 2);
            col = Arrays.copyOf(col, col.length * 2);
        }
        if ((n + 1) * 3 > pos.length) {
            pos = Arrays.copyOf(pos, pos.length * 2);
            nor = Arrays.copyOf(nor, nor.length * 2);
        }
        int i = n * 3, k = n * 4;
        pos[i] = x;
        pos[i + 1] = y;
        pos[i + 2] = z;
        nor[i] = nx;
        nor[i + 1] = ny;
        nor[i + 2] = nz;
        tex[k] = u;
        tex[k + 1] = v;
        tex[k + 2] = what;
        tex[k + 3] = over;
        col[k] = rgb[0];
        col[k + 1] = rgb[1];
        col[k + 2] = rgb[2];
        col[k + 3] = worn;
        n++;
    }

    /** A colour as it is seen, made ready for the shader, a shade lighter or darker. */
    static float[] dye(int rgb, float shade) {
        return new float[]{Smoke.linear((rgb >> 16 & 255) / 255f * shade), Smoke.linear((rgb >> 8 & 255) / 255f * shade),
            Smoke.linear((rgb & 255) / 255f * shade)};
    }

    /**
     * A sawn board. {@code a} is the way across it, {@code b} the way of its
     * grain, both unit and level but for {@code rise}, by which it climbs
     * across from one side to the other.
     */
    void plank(float x, float y, float z, float ax, float az, float bx, float bz, float wide, float len, float thick, float rise,
               float own, float[] rgb, float worn) {
        plank(x, y, z, ax, az, bx, bz, wide, len, thick, rise, own, rgb, worn, PLANK);
    }

    void plank(float x, float y, float z, float ax, float az, float bx, float bz, float wide, float len, float thick, float rise,
               float own, float[] rgb, float worn, int kind) {
        float[][] c = new float[8][];
        for (int i = 0; i < 8; i++) {
            float p = (i & 1) == 0 ? -1 : 1, q = (i & 2) == 0 ? -1 : 1, h = (i & 4) == 0 ? -1 : 1;
            c[i] = new float[]{x + ax * p * wide + bx * q * len, y + h * thick + p * rise, z + az * p * wide + bz * q * len, p, q * len};
        }
        float up = (float) Math.sqrt(Math.max(0.05f, 1f - rise / wide * rise / wide)), lean = -rise / wide;
        face(c[4], c[5], c[7], c[6], ax * lean, up, az * lean, 0, own + kind, rgb, worn);
        face(c[0], c[4], c[6], c[2], -ax, 0f, -az, 1, own, rgb, 0f);
        face(c[1], c[5], c[7], c[3], ax, 0f, az, 1, own, rgb, 0f);
        face(c[0], c[1], c[5], c[4], -bx, 0f, -bz, 2, own, rgb, 0f);
        face(c[2], c[3], c[7], c[6], bx, 0f, bz, 2, own, rgb, 0f);
    }

    /**
     * A squared timber or a board lying any way at all. {@code a} is half of it
     * across, {@code b} half of it along the grain, {@code t} half through it.
     */
    void beam(float x, float y, float z, float[] a, float[] b, float[] t, float own, float[] rgb) {
        beam(x, y, z, a, b, t, own, rgb, PLANK, END);
    }

    /** A dressed stone, lying as a beam would. */
    void block(float x, float y, float z, float[] a, float[] b, float[] t, float own, float[] rgb) {
        beam(x, y, z, a, b, t, own, rgb, STONE, STONE);
    }

    private void beam(float x, float y, float z, float[] a, float[] b, float[] t, float own, float[] rgb, int side, int end) {
        float[][] axes = {a, b, t};
        float long1 = size(b);
        float least = Math.min(size(a), Math.min(long1, size(t))), most = Math.max(size(a), Math.max(long1, size(t))), middle = size(a) + long1 + size(t) - least - most;
        if (plain && (middle < 0.045f || most < 0.10f)) {
            return;
        }
        for (int k = 0; k < 3; k++) {
            if (plain && least < 0.05f && size(axes[k]) > least * 1.01f) {
                // Of a board only its broad sides.
                continue;
            }
            float[] n = axes[k], p = axes[(k + 1) % 3], q = axes[(k + 2) % 3];
            float l = size(n);
            for (int s = -1; s <= 1; s += 2) {
                if (plain && n[1] / l * s < -0.3f) {
                    continue;
                }
                for (int c : FAN) {
                    float e = c == 0 || c == 3 ? -1f : 1f, f = c < 2 ? -1f : 1f;
                    // Along the grain, and across it: on the edges a narrow strip, at the ends cut through.
                    float u = k == 0 ? e * long1 : k == 1 ? e * 0.5f : f * long1, v = k == 0 ? f * 0.3f : k == 1 ? f * 0.5f : e;
                    corner(x + n[0] * s + p[0] * e + q[0] * f, y + n[1] * s + p[1] * e + q[1] * f, z + n[2] * s + p[2] * e + q[2] * f,
                            n[0] / l * s, n[1] / l * s, n[2] / l * s, u, v, (k == 1 ? end : side) + own, 9f, rgb, side == STONE ? 0.1f : 0f);
                }
            }
        }
    }

    private static float size(float[] v) {
        return Math.max(1e-5f, (float) Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]));
    }

    /** A leaf growing out one way, up at first by {@code up} and hanging over by {@code droop} at its tip. */
    void leaf(float x, float y, float z, float dx, float dz, float len, float wide, float up, float droop, float own, float[] rgb) {
        if (plain) {
            return;
        }
        int parts = 3;
        for (int k = 0; k < parts; k++) {
            float t0 = k / (float) parts, t1 = (k + 1f) / parts;
            float[] at = {t0, t0, t1, t1}, side = {-1f, 1f, 1f, -1f};
            for (int c : FAN) {
                float t = at[c], s = side[c] * wide, rise = up * t - (up + droop) * t * t, slope = (up - 2f * (up + droop) * t) / Math.max(0.05f, len), l = (float) Math.sqrt(1f + slope * slope);
                // Its edges stand a little higher than its rib.
                corner(x + dx * len * t - dz * s, y + rise + 0.12f * wide, z + dz * len * t + dx * s, -dx * slope / l - dz * side[c] * -0.25f, 1f / l, -dz * slope / l + dx * side[c] * -0.25f, t, side[c], LEAF + own, 9f, rgb, 0f);
            }
        }
    }

    /** One flat face of stone, turned away from a point inside it. */
    void face(float[] a, float[] b, float[] d, float mx, float my, float mz, float own, float[] rgb) {
        float ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2], vx = d[0] - a[0], vy = d[1] - a[1], vz = d[2] - a[2];
        float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx, l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (l < 1e-7f) {
            return;
        }
        l = nx * (a[0] - mx) + ny * (a[1] - my) + nz * (a[2] - mz) < 0f ? -l : l;
        for (float[] p : new float[][]{a, b, d}) {
            corner(p[0], p[1], p[2], nx / l, ny / l, nz / l, 0f, 0f, STONE + own, 9f, rgb, 0f);
        }
    }

    /** Turns all that is built so far over about x, and lifts it by so much. */
    void flip(float up) {
        for (int i = 0; i < n * 3; i += 3) {
            pos[i + 1] = up - pos[i + 1];
            pos[i + 2] = -pos[i + 2];
            nor[i + 1] = -nor[i + 1];
            nor[i + 2] = -nor[i + 2];
        }
    }

    /** Makes everything built since there were so many corners larger, about one point. */
    void grow(int since, float x, float y, float z, float by) {
        for (int i = since; i < n; i++) {
            pos[i * 3] = x + (pos[i * 3] - x) * by;
            pos[i * 3 + 1] = y + (pos[i * 3 + 1] - y) * by;
            pos[i * 3 + 2] = z + (pos[i * 3 + 2] - z) * by;
        }
    }

    /** A painted or smooth face between four corners, each {x, y, z, u, v}. */
    void board(float[][] q, float nx, float ny, float nz, float own, float[] rgb) {
        for (int k : FAN) {
            corner(q[k][0], q[k][1], q[k][2], nx, ny, nz, q[k][3], q[k][4], CAP + own, 9f, rgb, 0f);
        }
    }

    /** Lays what was turned upright since there were so many corners on its side, its top toward (out, up) in x and y, and moves it so far that way. */
    void tip(int since, float x, float y, float z, float out, float up, float by) {
        for (int i = since; i < n; i++) {
            float dx = pos[i * 3] - x, dy = pos[i * 3 + 1] - y, mx = nor[i * 3], my = nor[i * 3 + 1];
            pos[i * 3] = x + dy * out - dx * up + out * by;
            pos[i * 3 + 1] = y + dy * up + dx * out + up * by;
            nor[i * 3] = my * out - mx * up;
            nor[i * 3 + 1] = my * up + mx * out;
        }
    }

    /** Stands everything built since there were so many corners in water of so high a level: wet and weedy just above it. */
    void soak(int since, float level) {
        for (int i = since; i < n; i++) {
            tex[i * 4 + 3] = pos[i * 3 + 1] - level;
        }
    }

    /** The leaf of a water lily, lying flat, cut in to its middle on one side; {@code turn} is where. */
    void pad(float x, float y, float z, float r, float turn, float own, float[] rgb) {
        int round = 9;
        double from = turn + 0.28, step = (Math.PI * 2 - 0.56) / round;
        for (int k = 0; k < round; k++) {
            double a = from + step * k, b = a + step;
            float ca = (float) Math.cos(a), sa = (float) Math.sin(a), cb = (float) Math.cos(b), sb = (float) Math.sin(b), rise = 0.05f * r;
            corner(x, y, z, 0f, 1f, 0f, 0f, 0f, CAP + own, 9f, rgb, 0f);
            corner(x + ca * r, y + rise, z + sa * r, -ca * 0.12f, 0.99f, -sa * 0.12f, ca * 0.8f, sa * 0.8f, CAP + own, 9f, rgb, 0f);
            corner(x + cb * r, y + rise, z + sb * r, -cb * 0.12f, 0.99f, -sb * 0.12f, cb * 0.8f, sb * 0.8f, CAP + own, 9f, rgb, 0f);
        }
    }

    /** Makes coals of everything built since there were so many corners. */
    void kindle(int since, float what, float bright) {
        for (int i = since; i < n; i++) {
            tex[i * 4 + 2] = what;
            col[i * 4 + 3] = bright;
        }
    }

    private static final float GOLD = 1.618034f;
    private static final float[][] ICO = {{-1, GOLD, 0}, {1, GOLD, 0}, {-1, -GOLD, 0}, {1, -GOLD, 0}, {0, -1, GOLD}, {0, 1, GOLD}, {0, -1, -GOLD}, {0, 1, -GOLD}, {GOLD, 0, -1}, {GOLD, 0, 1}, {-GOLD, 0, -1}, {-GOLD, 0, 1}};
    private static final int[][] SIDES = {{0, 11, 5}, {0, 5, 1}, {0, 1, 7}, {0, 7, 10}, {0, 10, 11}, {1, 5, 9}, {5, 11, 4}, {11, 10, 2}, {10, 7, 6}, {7, 1, 8}, {3, 9, 4}, {3, 4, 2}, {3, 2, 6}, {3, 6, 8}, {3, 8, 9}, {4, 9, 5}, {2, 4, 11},
        {6, 2, 10}, {8, 6, 7}, {9, 8, 1}};

    /**
     * Broken rock, all flat faces and edges. {@code (fx, fz)} is the way it is
     * {@code deep}; {@code wide} is across that. {@code fine} splits every face
     * in four.
     */
    void crag(float x, float y, float z, float fx, float fz, float wide, float high, float deep, float own, float[] rgb, boolean fine) {
        if (plain && Math.max(wide, high) < 0.10f) {
            return;
        }
        fine &= !plain;
        float[][] p = new float[12][];
        for (int i = 0; i < 12; i++) {
            p[i] = chip(ICO[i], own, fine ? 0.20f : 0.34f);
        }
        for (int[] s : SIDES) {
            float[] a = p[s[0]], b = p[s[1]], c = p[s[2]];
            if (!fine) {
                facet(x, y, z, fx, fz, wide, high, deep, a, b, c, own, rgb);
                continue;
            }
            float[] ab = chip(mid(ICO[s[0]], ICO[s[1]]), own, 0.30f), bc = chip(mid(ICO[s[1]], ICO[s[2]]), own, 0.30f), ca = chip(mid(ICO[s[2]], ICO[s[0]]), own, 0.30f);
            facet(x, y, z, fx, fz, wide, high, deep, a, ab, ca, own, rgb);
            facet(x, y, z, fx, fz, wide, high, deep, ab, b, bc, own, rgb);
            facet(x, y, z, fx, fz, wide, high, deep, ca, bc, c, own, rgb);
            facet(x, y, z, fx, fz, wide, high, deep, ab, bc, ca, own, rgb);
        }
    }

    private static float[] mid(float[] a, float[] b) {
        return new float[]{(a[0] + b[0]) / 2f, (a[1] + b[1]) / 2f, (a[2] + b[2]) / 2f};
    }

    /** A corner of a rock, in or out of the round by what is its own: the same whichever face asks. */
    private static float[] chip(float[] d, float own, float rough) {
        float l = (float) Math.sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]);
        float h = Churchyards.hash(d[0] * 3.1f + own * 17f, d[1] * 5.3f + d[2] * 7.7f, 71), k = (1f - rough * h) / l;
        // Blockier than a ball: what lies near an axis is pressed flat.
        float x = d[0] * k, y = d[1] * k, z = d[2] * k;
        return new float[]{Math.max(-0.80f, Math.min(0.80f, x)), Math.max(-0.78f, Math.min(0.78f, y)), Math.max(-0.80f, Math.min(0.80f, z))};
    }

    private void facet(float x, float y, float z, float fx, float fz, float wide, float high, float deep, float[] a, float[] b, float[] c, float own, float[] rgb) {
        float[][] q = {a, b, c}, w = new float[3][];
        for (int i = 0; i < 3; i++) {
            float s = q[i][0] * wide, f = q[i][2] * deep;
            w[i] = new float[]{x - fz * s + fx * f, y + q[i][1] * high, z + fx * s + fz * f};
        }
        float ux = w[1][0] - w[0][0], uy = w[1][1] - w[0][1], uz = w[1][2] - w[0][2], vx = w[2][0] - w[0][0], vy = w[2][1] - w[0][1], vz = w[2][2] - w[0][2];
        float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx, l = Math.max(1e-6f, (float) Math.sqrt(nx * nx + ny * ny + nz * nz));
        // Outward, whichever way round the corners were given.
        float mx = (w[0][0] + w[1][0] + w[2][0]) / 3f - x, my = (w[0][1] + w[1][1] + w[2][1]) / 3f - y, mz = (w[0][2] + w[1][2] + w[2][2]) / 3f - z;
        l = nx * mx + ny * my + nz * mz < 0f ? -l : l;
        for (float[] v : w) {
            corner(v[0], v[1], v[2], nx / l, ny / l, nz / l, 0f, 0f, STONE + own, 9f, rgb, 0.1f);
        }
    }

    /** A piece of cloth stretched between four corners, each {x, y, z, along, across}. */
    void cloth(float[][] q, float nx, float ny, float nz, float own, float[] rgb) {
        for (int c : FAN) {
            corner(q[c][0], q[c][1], q[c][2], nx, ny, nz, q[c][3], q[c][4], CLOTH + own, 9f, rgb, 0f);
        }
    }

    private static final int[] FAN = {0, 1, 2, 0, 2, 3};

    private void face(float[] a, float[] b, float[] c, float[] d, float nx, float ny, float nz, int side, float own, float[] rgb, float worn) {
        float[][] q = {a, b, c, d};
        for (int k : FAN) {
            float[] p = q[k];
            // On the long side the grain runs on; at the end it is cut, and shows as a slice from beside the heart.
            float v = side == 0 ? p[3] : side == 1 ? (k == 1 || k == 2 ? 0.3f : -0.3f) : (k >= 2 ? 0.43f : 0.25f);
            corner(p[0], p[1], p[2], nx, ny, nz, side == 2 ? p[3] * 0.55f : p[4], v, (side == 2 ? END : PLANK) + own, 9f, rgb, worn);
        }
    }

    /** A round piece from one point to another, thicker at the one end than the other, a little crooked, both ends cut. */
    void log(float x0, float y0, float z0, float x1, float y1, float z1, float r0, float r1, int kind, float own, float[] rgb, float worn,
             float crooked, float water) {
        if (plain && Math.max(r0, r1) < 0.042f) {
            return;
        }
        float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0, len = Math.max(1e-4f, (float) Math.sqrt(dx * dx + dy * dy + dz * dz));
        dx /= len;
        dy /= len;
        dz /= len;
        // Two ways across it.
        float px, py, pz;
        if (Math.abs(dy) < 0.9f) {
            float h = (float) Math.hypot(dx, dz);
            px = -dz / h;
            py = 0f;
            pz = dx / h;
        } else {
            float h = (float) Math.hypot(dx, dy);
            px = dy / h;
            py = -dx / h;
            pz = 0f;
        }
        float qx = dy * pz - dz * py, qy = dz * px - dx * pz, qz = dx * py - dy * px;
        int sides = plain ? Math.max(r0, r1) < 0.10f ? 3 : 5 : Math.max(r0, r1) < 0.05f ? 5 : 8, rings = crooked > 0f && !plain ? 3 : 1;
        float[][] mid = new float[rings + 1][];
        for (int k = 0; k <= rings; k++) {
            float t = k / (float) rings, s = crooked * (float) Math.sin(t * 5.1f + own * 40f), w = crooked * (float) Math.cos(t * 4.3f + own * 70f) * 0.5f;
            mid[k] = new float[]{x0 + dx * len * t + px * s + qx * w, y0 + dy * len * t + py * s + qy * w, z0 + dz * len * t + pz * s + qz * w,
                r0 + (r1 - r0) * t, (t - 0.5f) * len};
        }
        for (int k = 0; k < rings; k++) {
            for (int e = 0; e < sides; e++) {
                for (int c : FAN) {
                    float[] m = mid[c == 0 || c == 3 ? k : k + 1];
                    int turn = c >= 2 ? e + 1 : e;
                    double a = turn * Math.PI * 2 / sides;
                    float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
                    float nx = px * ca + qx * sa, ny = py * ca + qy * sa, nz = pz * ca + qz * sa, y = m[1] + ny * m[3];
                    corner(m[0] + nx * m[3], y, m[2] + nz * m[3], nx, ny, nz, m[4], turn / (float) sides, kind + own, y - water, rgb, worn);
                }
            }
        }
        if (kind == ROPE) {
            return;
        }
        for (int end = 0; end < 2; end++) {
            float[] m = mid[end * rings];
            float s = end == 0 ? -1f : 1f;
            if (m[3] < (plain ? 0.07f : 0.03f)) {
                continue;
            }
            for (int e = 0; e < sides; e++) {
                for (int c = 0; c < 3; c++) {
                    double a = (e + (c == 2 ? 1 : 0)) * Math.PI * 2 / sides;
                    float ca = c == 0 ? 0f : (float) Math.cos(a), sa = c == 0 ? 0f : (float) Math.sin(a);
                    // A pile's head goes with the pile when it burns.
                    corner(m[0] + (px * ca + qx * sa) * m[3], m[1] + (py * ca + qy * sa) * m[3], m[2] + (pz * ca + qz * sa) * m[3],
                            dx * s, dy * s, dz * s, kind == PILE ? m[4] : ca, sa, (kind == PILE ? PILE : END) + own, m[1] - water, rgb, 0f);
                }
            }
        }
    }

    /** A field stone, sunk a little in the ground. */
    void stone(float x, float y, float z, float wide, float high, float own, float[] rgb) {
        stone(x, y, z, wide, high, own, rgb, 0f);
    }

    /** @param soaked 1 for one that stands in the water, dark and slimy about its foot */
    void stone(float x, float y, float z, float wide, float high, float own, float[] rgb, float soaked) {
        int round = 7, up = 3;
        for (int j = 0; j < up; j++) {
            for (int e = 0; e < round; e++) {
                for (int c : FAN) {
                    int jj = c == 0 || c == 1 ? j : j + 1, ee = c == 1 || c == 2 ? e + 1 : e;
                    double a = (ee % round) * Math.PI * 2 / round, b = jj * Math.PI / 2 / up;
                    // No two corners as far from the middle.
                    float lump = 1f + 0.20f * (float) Math.sin((ee % round) * 2.3 + jj * 1.7 + own * 50);
                    float cb = (float) Math.cos(b), sb = (float) Math.sin(b), ca = (float) Math.cos(a), sa = (float) Math.sin(a);
                    float nx = ca * cb, ny = sb * wide / high, nz = sa * cb, l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                    corner(x + ca * cb * wide * lump, y - high * 0.25f + sb * high * lump, z + sa * cb * wide * 0.85f * lump, nx / l, ny / l, nz / l, 0f, 0f,
                            STONE + own, sb * high, rgb, soaked);
                }
            }
        }
    }

    /**
     * A thing as if turned on a wheel: a ring of so great a radius at each
     * height, from the bottom up.
     *
     * @param uneven how far its outline wanders in and out
     */
    void turned(float x, float y, float z, float[] r, float[] up, int round, float what, float[] rgb, float uneven) {
        float own = what - (int) what;
        round = plain ? Math.min(round, 8) : round;
        for (int k = 0; k + 1 < r.length; k++) {
            float slope = (r[k] - r[k + 1]) / Math.max(1e-3f, up[k + 1] - up[k]), l = (float) Math.sqrt(1f + slope * slope);
            for (int e = 0; e < round; e++) {
                for (int c : FAN) {
                    int kk = c == 0 || c == 3 ? k : k + 1, ee = c >= 2 ? e + 1 : e;
                    double a = ee * Math.PI * 2 / round;
                    float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
                    float w = r[kk] + uneven * (float) (Math.sin((ee % round) * 2.7 + kk * 1.9 + own * 40) + 0.5 * Math.sin((ee % round) * 5.3 + kk));
                    corner(x + ca * w, y + up[kk], z + sa * w, ca / l, slope / l, sa / l, up[kk], ee / (float) round, what, 9f, rgb, 0f);
                }
            }
        }
    }

    /** The cap of a mushroom, or any small round lid; {@code spots} 1 for white flecks on it. */
    void cap(float x, float y, float z, float r, float high, float own, float[] rgb, float spots) {
        int round = 8;
        float[] at = {1f, 0.72f, 0f}, up = {0f, 0.62f, 1f};
        for (int j = 0; j < 2; j++) {
            for (int e = 0; e < round; e++) {
                for (int c : FAN) {
                    int jj = c == 0 || c == 1 ? j : j + 1, ee = c == 1 || c == 2 ? e + 1 : e;
                    double a = ee * Math.PI * 2 / round;
                    float ca = (float) Math.cos(a), sa = (float) Math.sin(a), n = 0.25f + 0.75f * up[jj], f = (float) Math.sqrt(Math.max(0f, 1f - n * n));
                    corner(x + ca * r * at[jj], y + high * up[jj], z + sa * r * at[jj], ca * f, n, sa * f, ca * at[jj], sa * at[jj], CAP + own, 9f, rgb, spots);
                }
            }
        }
    }

    /** Staves bellied out between two heads, with hoops; closed with a lid a little under the rim. */
    void barrel(float x, float y, float z, float r, float high, float own, float[] wood, float[] iron) {
        int staves = 11;
        float[] at = {0f, 0.22f, 0.5f, 0.78f, 1f}, wide = {0.84f, 0.96f, 1f, 0.96f, 0.84f};
        for (int e = 0; e < staves; e++) {
            for (int k = 0; k + 1 < at.length; k++) {
                for (int c : FAN) {
                    int kk = c == 0 || c == 1 ? k : k + 1;
                    float v = c == 0 || c == 3 ? -1f : 1f;
                    double a = (e + (v > 0f ? 1 : 0)) * Math.PI * 2 / staves, m = (e + 0.5) * Math.PI * 2 / staves;
                    corner(x + (float) Math.cos(a) * r * wide[kk], y + high * at[kk], z + (float) Math.sin(a) * r * wide[kk], (float) Math.cos(m), 0f, (float) Math.sin(m), (at[kk] - 0.5f) * high, v,
                            PLANK + (own * 0.5f + e * 0.041f) % 0.97f, 9f, wood, 0f);
                }
            }
        }
        for (int k = 0; k < 4; k++) {
            float t = k == 0 ? 0.07f : k == 1 ? 0.25f : k == 2 ? 0.73f : 0.91f, w = r * (k == 0 || k == 3 ? 0.895f : 0.985f);
            log(x, y + high * t - 0.014f, z, x, y + high * t + 0.014f, z, w, w, STONE, own, iron, 0f, 0f, 0f);
        }
        plank(x, y + high * 0.955f, z, 1f, 0f, 0f, 1f, r * 0.57f, r * 0.57f, 0.006f, 0f, own, wood, 0f);
    }

    /** A long low heap, bare earth or grown over: {@code (ux, uz)} is the way it lies. */
    void mound(float x, float y, float z, float ux, float uz, float len, float wide, float high, float own, float[] turf, float[] soil, float green) {
        mound(x, y, z, ux, uz, len, wide, high, own, turf, soil, green, SOIL);
    }

    void mound(float x, float y, float z, float ux, float uz, float len, float wide, float high, float own, float[] turf, float[] soil, float green, int kind) {
        float[] rgb = {soil[0] + (turf[0] - soil[0]) * green, soil[1] + (turf[1] - soil[1]) * green, soil[2] + (turf[2] - soil[2]) * green};
        int round = 12, up = 3;
        for (int j = 0; j < up; j++) {
            for (int e = 0; e < round; e++) {
                for (int c : FAN) {
                    int jj = c == 0 || c == 1 ? j : j + 1, ee = c == 1 || c == 2 ? e + 1 : e;
                    double a = (ee % round) * Math.PI * 2 / round, b = jj * Math.PI / 2 / up;
                    float lump = 1f + (0.10f - 0.06f * green) * (float) Math.sin((ee % round) * 2.9 + jj * 2.1 + own * 50);
                    float cb = (float) Math.cos(b) * lump, sb = (float) Math.sin(b), p = (float) Math.cos(a) * cb, q = (float) Math.sin(a) * cb;
                    float nx = p / len, ny = sb / high, nz = q / wide, l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                    corner(x + ux * p * len - uz * q * wide, y - 0.03f + sb * high, z + uz * p * len + ux * q * wide, (ux * nx - uz * nz) / l, ny / l, (uz * nx + ux * nz) / l, p, q,
                            kind + own, sb * high, rgb, green);
                }
            }
        }
    }

    /**
     * A flat piece standing up: a headstone, or one timber of a cross.
     *
     * @param lean    how far its top hangs back for each unit of height
     * @param rounded whether the top is a half circle
     * @param upright whether the grain runs up it, or across
     * @param from    how high over the ground it begins
     */
    void slab(float x, float y, float z, float ax, float az, float wide, float high, float thick, float lean, boolean rounded, boolean upright, float what,
              float[] rgb, float worn, float from) {
        int arc = rounded ? 7 : 2;
        float[][] edge = new float[arc + 2][];
        edge[0] = new float[]{-wide, from};
        for (int k = 0; k < arc; k++) {
            double t = Math.PI * (1 - k / (arc - 1.0));
            edge[k + 1] = rounded ? new float[]{(float) Math.cos(t) * wide, high - wide * 0.8f + (float) Math.sin(t) * wide * 0.8f} : new float[]{k == 0 ? -wide : wide, high};
        }
        edge[arc + 1] = new float[]{wide, from};
        plate(x, y, z, ax, az, edge, wide, (from + high) / 2f, thick, lean, upright, what, rgb, worn);
    }

    /** A board on edge that comes to a point at the far end of {@code (ax, az)}, for a signpost. */
    void pointer(float x, float y, float z, float ax, float az, float len, float high, float thick, float own, float[] rgb) {
        float[][] edge = {{-0.10f, 0f}, {-0.10f, high}, {len - high * 0.7f, high}, {len, high / 2f}, {len - high * 0.7f, 0f}};
        plate(x, y, z, ax, az, edge, len, high / 2f, thick, 0f, false, PLANK + own, rgb, 0f);
    }

    /** A flat piece of any outline, given as {across, up} going round it from the bottom left. */
    private void plate(float x, float y, float z, float ax, float az, float[][] edge, float wide, float mid, float thick, float lean, boolean upright, float what,
                       float[] rgb, float worn) {
        // Its back is the way it leans.
        float bx = -az, bz = ax;
        for (int face = -1; face <= 1; face += 2) {
            for (int k = 1; k + 1 < edge.length; k++) {
                float[][] t = {edge[0], edge[k], edge[k + 1]};
                for (float[] p : t) {
                    upright(x, y, z, ax, az, bx, bz, p, thick * face, lean, bx * face, 0f, bz * face, wide, mid, upright, what, rgb, worn);
                }
            }
        }
        for (int k = 0; k + 1 < edge.length; k++) {
            float ex = edge[k + 1][0] - edge[k][0], ey = edge[k + 1][1] - edge[k][1], l = Math.max(1e-4f, (float) Math.hypot(ex, ey));
            float nx = -ey / l, ny = ex / l;
            float[][] t = {edge[k], edge[k + 1], edge[k + 1], edge[k], edge[k + 1], edge[k]};
            float[] side = {-1, -1, 1, -1, 1, 1};
            for (int c = 0; c < 6; c++) {
                upright(x, y, z, ax, az, bx, bz, t[c], thick * side[c], lean, ax * nx, ny, az * nx, wide, mid, upright, what, rgb, worn);
            }
        }
    }

    private void upright(float x, float y, float z, float ax, float az, float bx, float bz, float[] p, float back, float lean, float nx, float ny, float nz,
                         float wide, float mid, boolean grainUp, float what, float[] rgb, float worn) {
        float o = back + lean * p[1];
        corner(x + ax * p[0] + bx * o, y + p[1], z + az * p[0] + bz * o, nx, ny, nz, grainUp ? p[1] - mid : p[0], grainUp ? p[0] / wide * 0.7f : (p[1] - mid) / 0.09f * 0.7f, what, p[1], rgb, worn);
    }

    /** Never without a corner: the mouse is picked against everything in the scene, and an empty mesh makes that throw. */
    /**
     * Lays another's work into this: turned about y, stretched, set down at
     * {x, z, height} where the ground rises by the last two along x and z.
     *
     * @param bends what is added to the height of things that bend, see Tilth
     */
    void lay(Carpentry o, float angle, float sx, float sy, float sz, float[] at, float bends) {
        float ca = (float) Math.cos(angle), sa = (float) Math.sin(angle);
        float[] rgb = new float[3];
        int room = (n + o.n + 1) * 4;
        if (room > tex.length) {
            tex = Arrays.copyOf(tex, room * 2);
            col = Arrays.copyOf(col, room * 2);
        }
        if (room / 4 * 3 > pos.length) {
            pos = Arrays.copyOf(pos, room * 2);
            nor = Arrays.copyOf(nor, room * 2);
        }
        for (int i = 0; i < o.n; i++) {
            int p = i * 3, t = i * 4;
            float lx = o.pos[p] * sx, lz = o.pos[p + 2] * sz, x = ca * lx - sa * lz, z = sa * lx + ca * lz, nx = o.nor[p], nz = o.nor[p + 2], over = o.tex[t + 3];
            rgb[0] = o.col[t];
            rgb[1] = o.col[t + 1];
            rgb[2] = o.col[t + 2];
            corner(at[0] + x, at[2] + o.pos[p + 1] * sy + x * at[3] + z * at[4], at[1] + z, ca * nx - sa * nz, o.nor[p + 1], sa * nx + ca * nz,
                    o.tex[t], o.tex[t + 1], o.tex[t + 2], over > 15f ? bends + (over - bends) * sy : over, rgb, o.col[t + 3]);
        }
    }

    /** Lets all made since bend, as much as if it stood {@code per} high for each unit over {@code foot}. */
    void sways(int since, float foot, float per, float bends) {
        for (int i = since; i < n; i++) {
            tex[i * 4 + 3] = bends + Math.max(0f, pos[i * 3 + 1] - foot) * per;
        }
    }

    /** Lets nothing of it bend. */
    void still(float bends) {
        for (int i = 3; i < n * 4; i += 4) {
            tex[i] = tex[i] > 15f ? bends : tex[i];
        }
    }

    private static java.nio.FloatBuffer buffer(float[] of, int length) {
        java.nio.FloatBuffer out = BufferUtils.createFloatBuffer(length);
        out.put(of, 0, length).flip();
        return out;
    }

    /** Clears the bench for the next piece of work, keeping the room there is on it. */
    Carpentry empty() {
        n = 0;
        return this;
    }

    Mesh mesh() {
        while (n < 3) {
            corner(0f, -50f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 9f, new float[3], 0f);
        }
        Mesh m = new Mesh();
        m.setBuffer(VertexBuffer.Type.Position, 3, buffer(pos, n * 3));
        m.setBuffer(VertexBuffer.Type.Normal, 3, buffer(nor, n * 3));
        m.setBuffer(VertexBuffer.Type.TexCoord, 4, buffer(tex, n * 4));
        m.setBuffer(VertexBuffer.Type.Color, 4, buffer(col, n * 4));
        m.updateCounts();
        m.updateBound();
        return m;
    }
}
