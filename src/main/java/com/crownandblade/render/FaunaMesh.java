package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Fauna;
import com.jme3.asset.AssetManager;
import com.jme3.math.ColorRGBA;
import com.jme3.scene.Geometry;

/**
 * Draws every animal of a region into one mesh.
 *
 * Unlike vegetation this rebuilds constantly, because animals move. That is
 * affordable only because the population is capped in the low hundreds and the
 * shapes are small - the cost model is the exact opposite of the plant mesh,
 * which is enormous but almost never changes.
 */
public final class FaunaMesh {

    public static final float SHEEP_HEIGHT = 1.5f;
    public static final float LAMB_HEIGHT = 1.0f;
    private static final float BIRD_SIZE = 1.1f;
    private static final float FISH_SIZE = 1.3f;

    private static final ColorRGBA PLAIN = new ColorRGBA(1f, 1f, 1f, 1f);

    private FaunaMesh() {
    }

    public static Geometry build(AssetManager assets, BattleMap map, Fauna fauna) {
        int expected = fauna.sheepCount() * 200 + fauna.flocks().size() * 9 * 90;
        SpriteBatch batch = new SpriteBatch(expected);

        for (Fauna.Sheep s : fauna.sheep()) {
            Shape shape = SpriteFactory.sheep(s.adult(), s.variant, s.frame);
            float size = s.adult() ? SHEEP_HEIGHT : LAMB_HEIGHT;
            float ground = map.elevationAt(s.x, s.z) + clearance(map, s.x, s.z, size);
            batch.add(shape, s.x, ground, s.z, size,
                    PLAIN, facesLeft(s.targetX - s.x, s.targetZ - s.z));
        }

        for (Fauna.Jumper j : fauna.jumpers()) {
            Shape shape = SpriteFactory.fish(fauna.jumpFrame(j));
            // Water is pinned flat at zero, so the arc rises from there.
            batch.add(shape, j.x, fauna.jumpHeight(j), j.z, FISH_SIZE, PLAIN,
                    j.facingLeft);
        }

        float phase = fauna.wingPhase();
        for (Fauna.Flock f : fauna.flocks()) {
            float cx = f.centreX();
            float cz = f.centreZ();
            for (Fauna.Bird b : f.birds) {
                float x = cx + b.offsetX;
                float z = cz + b.offsetZ;
                int frame = (int) ((phase + b.phase) % 3f);
                Shape shape = SpriteFactory.bird(frame);
                // Birds fly above the ground below them, so a flock crossing a
                // ridge rises with it instead of vanishing into the hillside.
                float ground = map.elevationAt(x, z);
                float y = ground + f.altitude + b.offsetY
                        + (float) Math.sin(phase * 0.5f + b.phase) * 2.5f;
                // A flock orbits, so its velocity is the tangent to the circle.
                float vx = -(float) Math.sin(f.angle) * f.speed;
                float vz = (float) Math.cos(f.angle) * f.speed;
                batch.add(shape, x, y, z, BIRD_SIZE, PLAIN, facesLeft(vx, vz));
            }
        }
        return batch.build(assets, "fauna");
    }

    /**
     * How far to raise a sprite so the hillside behind it does not cut it in
     * half.
     *
     * A sprite is a vertical plane at one point, while the ground keeps
     * climbing behind it. Over the sprite's own height the terrain gains
     * roughly slope times height, and that is exactly how much of the sprite
     * the hill would swallow. Raising by that amount is not a fudge: it is the
     * height at which the sprite's top clears the ground it stands against.
     * Only upward slopes matter - on a downhill nothing occludes.
     */
    public static float clearance(BattleMap map, float x, float z, float size) {
        float slope = map.slopeAwayFromView(x, z);
        if (slope <= 0f) {
            return 0f;
        }
        return Math.min(slope * size, size * 0.9f);
    }

    /**
     * Screen direction of a world velocity. Sprites are drawn along the
     * camera's right vector, so the sign of the velocity projected onto that
     * vector decides which way the subject faces.
     */
    private static boolean facesLeft(float vx, float vz) {
        return vx * 0.70710678f - vz * 0.70710678f < 0f;
    }
}
