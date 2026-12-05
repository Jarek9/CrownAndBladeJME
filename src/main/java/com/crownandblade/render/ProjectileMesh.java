package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Conflict;
import com.crownandblade.world.Diplomacy;
import com.jme3.asset.AssetManager;
import com.jme3.math.ColorRGBA;
import com.jme3.scene.Geometry;
import java.util.List;

/**
 * Arrows in the air.
 *
 * Each follows a shallow arc from bow to target and is drawn pointing along
 * its own flight, so a volley reads as a volley - rising, turning over and
 * dropping - rather than men twanging strings at nothing.
 */
public final class ProjectileMesh {

    private static final float LENGTH = 1.0f;
    private static final float BOW_HEIGHT = 1.35f;
    private static final ColorRGBA PLAIN = new ColorRGBA(1f, 1f, 1f, 1f);
    /** Overbright on purpose: vertex colour past one saturates toward white. */
    private static final ColorRGBA TRAIL1 = new ColorRGBA(1.9f, 1.9f, 1.8f, 1f);
    private static final ColorRGBA TRAIL2 = new ColorRGBA(2.6f, 2.6f, 2.5f, 1f);
    private static final ColorRGBA PIGEON = new ColorRGBA(1.6f, 1.6f, 1.6f, 1f);

    /** Camera axes; must match the battle camera like everything billboarded. */
    private static final float RX = 0.70710678f, RZ = -0.70710678f;
    private static final float UX = -0.44612f, UY = 0.77586f, UZ = -0.44612f;

    private ProjectileMesh() {
    }

    public static Geometry build(AssetManager assets, BattleMap map, List<Conflict.Arrow> arrows,
                                 List<Diplomacy.Pigeon> pigeons, float realTime) {
        SpriteBatch batch = new SpriteBatch(arrows.size() * 16 + pigeons.size() * 200 + 16);
        for (Diplomacy.Pigeon p : pigeons) {
            // A white bird climbing out of the camp, flying high, coming down
            // at the other captain's tent.
            float t = p.progress();
            float x = p.x0 + (p.x1 - p.x0) * t, z = p.z0 + (p.z1 - p.z0) * t;
            float height = 3f + 22f * (float) Math.sin(Math.PI * t);
            float y = map.elevationAt(x, z) + height;
            boolean left = (p.x1 - p.x0) * RX + (p.z1 - p.z0) * RZ < 0f;
            int frame = (int) (realTime * 10f) & 3;
            batch.add(SpriteFactory.bird(frame), x, y, z, 1.6f, PIGEON, left);
        }
        for (Conflict.Arrow a : arrows) {
            float t = a.progress();
            float dx = a.x1 - a.x0, dz = a.z1 - a.z0;
            float dist = (float) Math.sqrt(dx * dx + dz * dz);
            float arc = dist * 0.16f;
            float g0 = map.elevationAt(a.x0, a.z0) + BOW_HEIGHT;
            float g1 = map.elevationAt(a.x1, a.z1) + 0.9f;
            float x = a.x0 + dx * t, z = a.z0 + dz * t;
            float y = g0 + (g1 - g0) * t + 4f * arc * t * (1f - t);
            // Velocity, for the arrow's heading on screen.
            float vx = dx, vz = dz, vy = (g1 - g0) + 4f * arc * (1f - 2f * t);
            float sx = vx * RX + vz * RZ;
            float sy = (vx * UX + vy * UY + vz * UZ) / UY;
            double angle = Math.atan2(sy, sx);
            int bucket = (int) Math.round(angle / (Math.PI * 2) * SpriteFactory.ARROW_ANGLES);
            batch.add(SpriteFactory.arrow(bucket), x, y, z, LENGTH, PLAIN);
            // A pale streak behind it: where it was a moment ago, fainter
            // and shorter, so a volley reads as flight, not hanging sticks.
            for (int k = 1; k <= 2; k++) {
                float tk = t - 0.045f * k;
                if (tk <= 0f) {
                    break;
                }
                float xk = a.x0 + dx * tk, zk = a.z0 + dz * tk;
                float yk = g0 + (g1 - g0) * tk + 4f * arc * tk * (1f - tk);
                batch.add(SpriteFactory.arrow(bucket), xk, yk, zk, LENGTH * (1f - 0.22f * k), k == 1 ? TRAIL1 : TRAIL2);
            }
        }
        return batch.build(assets, "arrows");
    }
}
