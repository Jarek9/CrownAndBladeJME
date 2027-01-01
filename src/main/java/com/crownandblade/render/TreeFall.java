package com.crownandblade.render;

import com.crownandblade.core.GameClock;
import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Vegetation;
import com.jme3.asset.AssetManager;
import com.jme3.scene.Node;
import java.util.ArrayList;
import java.util.List;

/**
 * Trees on their way down.
 *
 * The world takes a felled tree off its list at a stroke; here it shivers,
 * leans, goes over faster and faster, strikes the ground, rebounds once and
 * lies a while before it is gone. Runs on real time, like everything that is
 * only seen: at forty times the speed a tree still takes its second to fall.
 */
public final class TreeFall {

    /** Seconds it shivers, falls, and lies before fading. */
    private static final float SHIVER = 0.35f, FALL = 1.15f, LIE = 3.6f, FADE = 1.1f;
    /** From the crack to the crash; the sound of it is cut to this length. */
    public static final float TO_GROUND = SHIVER + FALL;
    /** How far over it ends up, in radians: the crown props it off the flat. */
    private static final float DOWN = 1.42f;
    /** Most trees falling or lying at once. */
    private static final int MAX = 24;
    private static final float RX = 0.70710678f, RZ = -0.70710678f;

    private static final class Falling {
        Frame frame;
        com.jme3.scene.Geometry solid;
        float turn;
        float x, z, size, height, lift, side, age;
        final float[] tone = new float[3];
        boolean down;
    }

    private final Sprites sprites;
    private final FrameBatch batch;
    private final BattleMap map;
    private final List<Falling> trees = new ArrayList<>();
    private final List<float[]> cracks = new ArrayList<>(), crashes = new ArrayList<>();
    private boolean drawnEmpty = true;
    private Wildwood wood;
    private final Node solids = new Node("falling-wood");

    /** Trees go over as the solid things they are then. */
    public void setWood(Wildwood all, Node parent) {
        wood = all;
        parent.attachChild(solids);
    }

    public TreeFall(Sprites sprites, AssetManager assets, Node parent, BattleMap map) {
        this.sprites = sprites;
        this.map = map;
        // Drawn as plants are, so that the tree keeps its colours as it goes
        // over; its shadow was painted for a standing tree and stays behind.
        batch = new FrameBatch(sprites, assets, parent, "falling-trees", true).withoutShadows();
    }

    /** @param size how grown it was, as {@link Vegetation#scaleOf} has it */
    public void add(Vegetation.Plant p, float size, GameClock.Season season) {
        if (trees.size() >= MAX || size < 0.25f) {
            return;
        }
        Falling t = new Falling();
        t.frame = sprites.tree(WorldSprites.SPECIES[p.species.ordinal()], VegetationMesh.stateOf(p, season), p.variant);
        t.x = p.x;
        t.z = p.z;
        t.size = size;
        t.height = VegetationMesh.heightOf(p.species) * size;
        t.lift = VegetationMesh.lift(p.species) * size;
        // Downhill if the ground leans across the view, else as it likes.
        float reach = t.height * 0.8f;
        float right = map.elevationAt(p.x + RX * reach, p.z + RZ * reach);
        float left = map.elevationAt(p.x - RX * reach, p.z - RZ * reach);
        t.side = Math.abs(right - left) > 0.6f ? (right < left ? 1f : -1f)
                : ((int) (p.x * 7f + p.z * 13f) & 1) == 0 ? 1f : -1f;
        VegetationMesh.shade(map, p, t.tone);
        if (wood != null) {
            t.solid = wood.single(p, size, VegetationMesh.stateOf(p, season));
            t.turn = Wildwood.turned(p);
            solids.attachChild(t.solid);
        }
        trees.add(t);
        cracks.add(new float[]{p.x, p.z, size});
    }

    public void update(float tpf) {
        for (int i = trees.size() - 1; i >= 0; i--) {
            Falling t = trees.get(i);
            t.age += Math.min(tpf, 0.1f);
            if (!t.down && t.age >= TO_GROUND) {
                t.down = true;
                crashes.add(new float[]{t.x, t.z, t.x + RX * t.side * t.height, t.z + RZ * t.side * t.height, t.size});
            }
            if (t.age > TO_GROUND + LIE + FADE) {
                trees.remove(i);
                if (t.solid != null) {
                    t.solid.removeFromParent();
                }
            }
        }
        if (trees.isEmpty() && drawnEmpty) {
            return;
        }
        batch.clear();
        for (Falling t : trees) {
            float a = angle(t.age);
            float alpha = 1f - Math.max(0f, t.age - TO_GROUND - LIE) / FADE;
            if (t.solid != null) {
                // Over about a line across the way it falls; gone at last into the grass.
                com.jme3.math.Vector3f across = new com.jme3.math.Vector3f(RZ * t.side, 0f, -RX * t.side);
                t.solid.setLocalRotation(new com.jme3.math.Quaternion().fromAngleNormalAxis(a, across)
                        .mult(new com.jme3.math.Quaternion().fromAngleAxis(t.turn, com.jme3.math.Vector3f.UNIT_Y)));
                float over1 = (float) Math.sin(Math.min(Math.PI / 2, a));
                t.solid.setLocalTranslation(t.x, map.elevationAt(t.x, t.z) + 0.25f * t.size * over1 - (1f - alpha) * 2.6f * t.size, t.z);
                continue;
            }
            // Lying down it stretches below its foot on the screen as well as
            // above: brought toward the viewer, so the turf does not eat it.
            float over = (float) Math.sin(Math.min(Math.PI / 2, a));
            batch.add(t.frame, t.x, map.elevationAt(t.x, t.z), t.z, t.size, t.tone[0], t.tone[1], t.tone[2],
                    Math.max(0.01f, alpha), t.lift + 2.4f * t.size * over, a * t.side);
        }
        batch.flush();
        drawnEmpty = trees.isEmpty();
    }

    /** How far over a tree is, in radians, so long after the last stroke. */
    static float angle(float age) {
        if (age < SHIVER) {
            // The trunk gives: a tremble that turns into a lean.
            float k = age / SHIVER;
            return 0.03f * k * (float) Math.sin(age * 38f) + 0.05f * k * k;
        }
        float t = (age - SHIVER) / FALL;
        if (t < 1f) {
            // Slow to start, quick to end, as anything standing on its foot falls.
            return 0.05f + (DOWN - 0.05f) * (0.12f * t + 0.88f * t * t * t);
        }
        // The boughs give and throw it back, less each time.
        float s = age - TO_GROUND;
        return DOWN - 0.13f * (float) (Math.abs(Math.sin(s * 9.0)) * Math.exp(-s * 5.0));
    }

    /** Trees that began to fall since the last call: {x, z, size}. */
    public List<float[]> drainCracks() {
        return drain(cracks);
    }

    /** Trees that struck the ground: {x and z of the foot, x and z of the top, size}. */
    public List<float[]> drainCrashes() {
        return drain(crashes);
    }

    private static List<float[]> drain(List<float[]> from) {
        if (from.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<float[]> out = new ArrayList<>(from);
        from.clear();
        return out;
    }
}
