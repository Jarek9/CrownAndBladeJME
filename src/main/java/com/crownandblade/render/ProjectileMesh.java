package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Conflict;
import com.crownandblade.world.Unit;
import com.jme3.asset.AssetManager;
import com.jme3.scene.Node;
import java.util.List;

/**
 * Arrows in the air, and those that missed.
 *
 * Each follows a shallow arc from bow to target, turned along its own
 * flight, so a volley reads as a volley - rising, turning over and dropping
 * - rather than men twanging strings at nothing. One that finds nobody
 * stands in the turf where it came down, leaning back the way it came, and
 * stays a while: after a fight the ground shows where the archers shot.
 */
public final class ProjectileMesh {

    private static final float LENGTH = 1.35f;
    private static final float BOW_HEIGHT = 1.35f;
    /** Most arrows left standing, and for how many seconds. */
    private static final int MAX_STUCK = 260;
    private static final float STAND = 45f, FADE = 4f;

    /** Camera axes; must match the battle camera like everything billboarded. */
    private static final float RX = 0.70710678f, RZ = -0.70710678f;
    private static final float UX = -0.44612f, UY = 0.77586f, UZ = -0.44612f;

    private final Sprites sprites;
    private final FrameBatch flying, standing;
    private final BattleMap map;
    private final float[] sx = new float[MAX_STUCK], sy = new float[MAX_STUCK], sz = new float[MAX_STUCK];
    private final float[] sAge = new float[MAX_STUCK];
    private final byte[] sDir = new byte[MAX_STUCK];
    private int next, stuck;
    private boolean flyingEmpty = true;
    private float redraw;

    public ProjectileMesh(Sprites sprites, AssetManager assets, Node parent, BattleMap map) {
        this.sprites = sprites;
        this.map = map;
        flying = new FrameBatch(sprites, assets, parent, "arrows").withoutShadows();
        standing = new FrameBatch(sprites, assets, parent, "arrows-stuck");
        java.util.Arrays.fill(sAge, Float.MAX_VALUE);
    }

    /** An arrow has come down in the ground, flying that way. */
    public void stick(float x, float z, float dirX, float dirZ) {
        // The oldest gives up its place.
        int i = next;
        next = (next + 1) % MAX_STUCK;
        sx[i] = x;
        sz[i] = z;
        sy[i] = map.elevationAt(x, z);
        sAge[i] = 0f;
        sDir[i] = (byte) Unit.direction(dirX, dirZ);
        redraw = 0f;
        stuck = Math.max(stuck, 1);
    }

    public int standing() {
        return stuck;
    }

    public void update(List<Conflict.Arrow> arrows, float tpf) {
        stand(tpf);
        if (arrows.isEmpty() && flyingEmpty) {
            return;
        }
        flying.clear();
        Frame shaft = sprites.arrow();
        for (Conflict.Arrow a : arrows) {
            float t = a.progress();
            float dx = a.x1 - a.x0, dz = a.z1 - a.z0;
            float dist = (float) Math.sqrt(dx * dx + dz * dz);
            float arc = dist * 0.16f;
            float g0 = map.elevationAt(a.x0, a.z0) + BOW_HEIGHT;
            float g1 = map.elevationAt(a.x1, a.z1) + 0.9f;
            // The arrow, and a paler, shorter one where it was a moment ago
            // and again before that: a streak that reads as speed.
            for (int k = 0; k <= 2; k++) {
                float tk = t - 0.045f * k;
                if (tk <= 0f && k > 0) {
                    break;
                }
                float x = a.x0 + dx * tk, z = a.z0 + dz * tk;
                float y = g0 + (g1 - g0) * tk + 4f * arc * tk * (1f - tk);
                // Velocity, for the arrow's heading on the screen.
                float vy = (g1 - g0) + 4f * arc * (1f - 2f * tk);
                float across = dx * RX + dz * RZ;
                float up = dx * UX + vy * UY + dz * UZ;
                flying.add(shaft, x, y, z, LENGTH * (1f - 0.2f * k), 1f, 1f, 1f,
                        k == 0 ? 1f : k == 1 ? 0.45f : 0.22f, 0.4f, -(float) Math.atan2(up, across));
            }
        }
        flying.flush();
        flyingEmpty = arrows.isEmpty();
    }

    private void stand(float tpf) {
        if (stuck == 0) {
            return;
        }
        redraw -= tpf;
        for (int i = 0; i < MAX_STUCK; i++) {
            sAge[i] += tpf;
        }
        if (redraw > 0f) {
            return;
        }
        // They do not move: a few times a second does for the fading.
        redraw = 0.2f;
        stuck = 0;
        standing.clear();
        for (int i = 0; i < MAX_STUCK; i++) {
            if (sAge[i] < STAND + FADE) {
                stuck++;
                float alpha = Math.min(1f, (STAND + FADE - sAge[i]) / FADE);
                standing.add(sprites.arrowStuck(sDir[i]), sx[i], sy[i], sz[i], 1.7f, 1f, 1f, 1f,
                        Math.max(0.01f, alpha), 0.35f);
            }
        }
        standing.flush();
    }
}
