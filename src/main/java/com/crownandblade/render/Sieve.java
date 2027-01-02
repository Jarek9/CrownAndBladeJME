package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.jme3.bounding.BoundingBox;
import com.jme3.bounding.BoundingVolume;
import com.jme3.material.Material;
import com.jme3.math.Vector3f;
import com.jme3.renderer.queue.GeometryList;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Spatial;

/**
 * Keeps out of the extra passes, over shadows and reflections, what would
 * leave nothing in them: what has no part in such a pass at all, what is
 * smaller than a dot, and for reflections what no water is near enough to show.
 */
final class Sieve {

    private static final RenderQueue.Bucket[] KEPT = {RenderQueue.Bucket.Opaque, RenderQueue.Bucket.Transparent, RenderQueue.Bucket.Translucent};

    /** Under this name a thing says of itself that it is too slight for any such pass. */
    static final String SLIGHT = "slight";

    private final String technique;
    /** For each corner of the squares of the map, how many squares of water lie before it; null if water does not matter. */
    private final int[] water;
    private final java.util.List<Geometry> through = new java.util.ArrayList<>();
    /** Of the last pass, for tests: how many came, how many were let through. */
    int came, passed;

    /** @param map whose water a thing has to be near, or null */
    Sieve(String technique, BattleMap map) {
        this.technique = technique;
        water = map == null ? null : waters(map);
    }

    private static int[] waters(BattleMap map) {
        int n = BattleMap.VERTS;
        int[] sum = new int[(n + 1) * (n + 1)];
        for (int z = 0; z < n; z++) {
            int row = 0;
            for (int x = 0; x < n; x++) {
                row += map.isWater(x, z) || map.waterLevelAt(x, z) > map.groundAt(x, z) ? 1 : 0;
                sum[(z + 1) * (n + 1) + x + 1] = sum[z * (n + 1) + x + 1] + row;
            }
        }
        return sum;
    }

    /** Whether there is water anywhere in a rectangle of the map. */
    boolean watery(float x0, float z0, float x1, float z1) {
        int n = BattleMap.VERTS;
        int a = Math.max(0, Math.min(n, (int) Math.floor(x0))), b = Math.max(0, Math.min(n, (int) Math.ceil(x1) + 1));
        int c = Math.max(0, Math.min(n, (int) Math.floor(z0))), d = Math.max(0, Math.min(n, (int) Math.ceil(z1) + 1));
        return b > a && d > c && water[d * (n + 1) + b] - water[c * (n + 1) + b] - water[d * (n + 1) + a] + water[c * (n + 1) + a] > 0;
    }

    /** @param dot how large a dot of the pass is, in the world */
    void sift(RenderQueue queue, float dot) {
        came = passed = 0;
        for (RenderQueue.Bucket bucket : KEPT) {
            GeometryList all = queue.getList(bucket);
            through.clear();
            for (int i = 0; i < all.size(); i++) {
                if (passes(all.get(i), dot)) {
                    through.add(all.get(i));
                }
            }
            came += all.size();
            passed += through.size();
            if (through.size() < all.size()) {
                all.clear();
                for (Geometry g : through) {
                    all.add(g);
                }
            }
        }
        through.clear();
    }

    private boolean passes(Geometry g, float dot) {
        if (g.getUserData(SLIGHT) != null) {
            return false;
        }
        Material m = g.getMaterial();
        if (m.getMaterialDef().getTechniqueDefs(technique) == null || Boolean.TRUE.equals(m.getParamValue("Afloat")) || Boolean.TRUE.equals(m.getParamValue("Hull"))) {
            return false;
        }
        BoundingVolume v = g.getWorldBound();
        if (!(v instanceof BoundingBox) || g.getCullHint() == Spatial.CullHint.Never) {
            return true;
        }
        BoundingBox b = (BoundingBox) v;
        float wide = Math.max(b.getXExtent(), b.getZExtent()), tall = b.getYExtent();
        if (Math.max(wide, tall) * 2f < dot * 1.5f) {
            return false;
        }
        if (water == null) {
            return true;
        }
        // Its top is seen in water as far before it as this, its foot right at it.
        Vector3f c = b.getCenter();
        float reach = Math.min(30f, tall * 2f + 3f) * 0.87f + 1f;
        return watery(c.x - b.getXExtent() - 1f, c.z - b.getZExtent() - 1f, c.x + b.getXExtent() + reach, c.z + b.getZExtent() + reach);
    }
}
