package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Settlement;
import com.crownandblade.world.Settlements;
import com.jme3.asset.AssetManager;
import com.jme3.math.ColorRGBA;
import com.jme3.scene.Geometry;

/**
 * Draws villages, split by how often each part changes.
 *
 * Houses and the square never move, so they are built once. Fields change only
 * when a crop grows a stage or a farmer clears one, which is a handful of times
 * a day. Villagers move continuously and go with the animals' rebuild rate.
 * Three meshes rather than one, because merging them would force the expensive
 * part to rebuild at the rate of the cheap part.
 */
public final class SettlementMesh {

    private static final float HOUSE_HEIGHT = 5.2f;
    private static final float CENTRE_HEIGHT = 4.4f;
    private static final float FIELD_HEIGHT = 1.6f;
    private static final float VILLAGER_HEIGHT = 1.9f;
    private static final float BANNER_HEIGHT = 6.0f;

    private static final ColorRGBA PLAIN = new ColorRGBA(1f, 1f, 1f, 1f);

    private SettlementMesh() {
    }

    /**
     * Houses and the monument or well; built once per region.
     */
    public static Geometry buildStructures(AssetManager assets, BattleMap map,
            Settlements settlements) {
        SpriteBatch batch = new SpriteBatch(4096);
        for (Settlement s : settlements.all()) {
            Shape centre = SpriteFactory.centre(s.centre);
            place(batch, map, centre, s.x, s.z, CENTRE_HEIGHT);

            // Banner beside the square, not on it: on it would sit inside the
            // well and fight it for depth.
            place(batch, map, SpriteFactory.banner(s.owner),
                    s.x + 3.2f, s.z + 3.2f, BANNER_HEIGHT);

            for (Settlement.House h : s.houses) {
                place(batch, map, SpriteFactory.house(h.kind, h.variant),
                        h.x, h.z, HOUSE_HEIGHT);
            }
        }
        return batch.build(assets, "village-structures");
    }

    /**
     * Crops; rebuilt when a field changes stage.
     */
    public static Geometry buildFields(AssetManager assets, BattleMap map,
            Settlements settlements) {
        SpriteBatch batch = new SpriteBatch(8192);
        for (Settlement s : settlements.all()) {
            for (Settlement.Field f : s.fields) {
                Shape clump = SpriteFactory.crop(f.crop, f.growth, f.variant);
                float ca = (float) Math.cos(f.angle);
                float sa = (float) Math.sin(f.angle);

                // Clumps laid out in rows across the plot: a field is ground
                // under cultivation, not one big sprite standing on a meadow.
                int cols = Math.max(2, Math.round(f.halfWidth));
                int rows = Math.max(2, Math.round(f.halfDepth));
                for (int r = 0; r < rows; r++) {
                    for (int c = 0; c < cols; c++) {
                        float lx = -f.halfWidth + (c + 0.5f) * (2f * f.halfWidth / cols);
                        float lz = -f.halfDepth + (r + 0.5f) * (2f * f.halfDepth / rows);
                        float wx = f.x + ca * lx - sa * lz;
                        float wz = f.z + sa * lx + ca * lz;
                        place(batch, map, clump, wx, wz, FIELD_HEIGHT);
                    }
                }
            }
        }
        return batch.build(assets, "village-fields");
    }

    /**
     * People; rebuilt with the animals.
     */
    public static Geometry buildPeople(AssetManager assets, BattleMap map,
            Settlements settlements) {
        SpriteBatch batch = new SpriteBatch(settlements.population() * 220 + 64);
        for (Settlement s : settlements.all()) {
            for (Settlement.Villager v : s.villagers) {
                Shape shape = SpriteFactory.villager(v.job, s.owner, v.pose(),
                        v.variant, v.frame);
                boolean afloat = v.hasBoat && map.isOpenWater(v.x, v.z);
                float ground = afloat ? 0f
                        : map.elevationAt(v.x, v.z)
                        + FaunaMesh.clearance(map, v.x, v.z, VILLAGER_HEIGHT);
                if (afloat) {
                    // Water is pinned flat at zero, so the hull sits there too.
                    batch.add(SpriteFactory.boat(true), v.x, 0f, v.z,
                            VILLAGER_HEIGHT * 1.5f, PLAIN,
                            facesLeft(v.targetX - v.x, v.targetZ - v.z));
                }
                batch.add(shape, v.x, ground, v.z, VILLAGER_HEIGHT, PLAIN,
                        facesLeft(v.targetX - v.x, v.targetZ - v.z));
            }
        }
        return batch.build(assets, "village-people");
    }

    /**
     * Sums the growth stages of every field. Cheap enough to call each frame
     * and enough to notice any change worth redrawing - a field is only ever
     * drawn at one of five stages, so nothing subtler than a stage matters.
     */
    public static int fieldRevision(Settlements settlements) {
        int revision = 0;
        for (Settlement s : settlements.all()) {
            for (Settlement.Field f : s.fields) {
                revision = revision * 7 + Math.min(4, (int) (f.growth * 5f));
            }
        }
        return revision;
    }

    private static void place(SpriteBatch batch, BattleMap map, Shape shape,
            float x, float z, float size) {
        float ground = map.elevationAt(x, z) + FaunaMesh.clearance(map, x, z, size);
        batch.add(shape, x, ground, z, size, PLAIN);
    }

    private static boolean facesLeft(float vx, float vz) {
        return vx * 0.70710678f - vz * 0.70710678f < 0f;
    }
}
