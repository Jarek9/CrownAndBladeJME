package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Diplomacy;
import com.crownandblade.world.Fauna;
import com.crownandblade.world.Unit;
import com.jme3.asset.AssetManager;
import com.jme3.math.ColorRGBA;
import com.jme3.scene.Node;
import java.util.List;

/**
 * What flies high and what leaps from the water: the far flocks, courier
 * pigeons and fish, from the baked atlas like every other creature.
 *
 * Rewritten every frame, since all of it moves; there are never more than a
 * few dozen.
 */
public final class FaunaMesh {

    private static final float BIRD_SIZE = 1.6f, PIGEON_SIZE = 1.7f, FISH_SIZE = 1.25f;
    private static final float RX = 0.70710678f, RZ = -0.70710678f;
    private static final ColorRGBA PLAIN = new ColorRGBA(1f, 1f, 1f, 1f);

    private final Sprites sprites;
    private final FrameBatch batch;

    public FaunaMesh(Sprites sprites, AssetManager assets, Node parent) {
        this.sprites = sprites;
        this.batch = new FrameBatch(sprites, assets, parent, "wild-sprites").withoutShadows();
    }

    public void update(BattleMap map, Fauna fauna, List<Diplomacy.Pigeon> pigeons, float realTime) {
        batch.clear();
        for (Fauna.Jumper j : fauna.jumpers()) {
            // Nose up on the way out, level at the top, nose down going in.
            float steep = 0.95f * (float) Math.cos(j.phase * Math.PI);
            batch.add(sprites.fish(j.facingLeft, realTime * 3.2f + j.x),
                    j.x + RX * (j.facingLeft ? -1f : 1f) * (j.phase - 0.5f) * 1.2f,
                    SettlementMesh.surface(map, j.x, j.z) - 0.25f + fauna.jumpHeight(j),
                    j.z + RZ * (j.facingLeft ? -1f : 1f) * (j.phase - 0.5f) * 1.2f,
                    FISH_SIZE, 1f, 1f, 1f, 1f, 0.6f, j.facingLeft ? steep : -steep);
        }
        float phase = fauna.wingPhase();
        float flyY = (float) com.crownandblade.render.bake.Animals.BIRD_FLY_Y;
        for (Fauna.Flock f : fauna.flocks()) {
            float cx = f.centreX(), cz = f.centreZ();
            // A flock orbits, so its velocity is the tangent to the circle.
            int dir = Unit.direction(-(float) Math.sin(f.angle) * f.speed, (float) Math.cos(f.angle) * f.speed);
            for (Fauna.Bird b : f.birds) {
                float x = cx + b.offsetX, z = cz + b.offsetZ;
                // Above the ground below them, so a flock crossing a ridge
                // rises with it instead of vanishing into the hillside.
                float y = map.elevationAt(x, z) + f.altitude + b.offsetY
                        + (float) Math.sin(phase * 0.5f + b.phase) * 2.5f;
                batch.add(sprites.bird(false, true, dir, phase * 1.6f + b.phase * 3f),
                        x, y - flyY * BIRD_SIZE, z, BIRD_SIZE, PLAIN, 0.3f);
            }
        }
        for (Diplomacy.Pigeon p : pigeons) {
            // Climbing out of the camp, flying high, coming down at the
            // other captain's tent.
            float t = p.progress();
            float x = p.x0 + (p.x1 - p.x0) * t, z = p.z0 + (p.z1 - p.z0) * t;
            float y = map.elevationAt(x, z) + 3f + 22f * (float) Math.sin(Math.PI * t);
            batch.add(sprites.pigeon(Unit.direction(p.x1 - p.x0, p.z1 - p.z0), realTime * 15f),
                    x, y - flyY * PIGEON_SIZE, z, PIGEON_SIZE, PLAIN, 0.3f);
        }
        batch.flush();
    }
}
