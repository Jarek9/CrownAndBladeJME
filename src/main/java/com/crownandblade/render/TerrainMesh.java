package com.crownandblade.render;

import com.crownandblade.core.Campaign;
import com.crownandblade.world.BattleMap;
import com.crownandblade.world.VillageMask;
import com.crownandblade.world.WorldMap;
import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.VertexBuffer;
import com.jme3.util.BufferUtils;
import java.util.Arrays;

/**
 * Turns terrain into static meshes with lighting baked into vertex colours.
 *
 * No light source and no normals are shipped to the renderer: the shade of
 * every vertex is computed once here from the height gradient and folded into
 * its colour, then drawn Unshaded. That keeps the look identical on every
 * machine regardless of driver lighting quirks, costs nothing per frame, and
 * matches how terrain reads in an isometric view - a hillshaded map rather than
 * a lit 3D scene.
 *
 * Water vertices are shaded flat. They all sit at elevation zero, so a
 * gradient-derived normal there is meaningless and would produce speckle.
 */
public final class TerrainMesh {

    /**
     * Light from the upper left, the convention hillshaded maps are read in.
     */
    private static final Vector3f LIGHT = new Vector3f(-0.5f, 0.75f, -0.42f).normalizeLocal();

    /**
     * How far out-of-play terrain reaches past the region, in world units.
     */
    private static final float SURROUND_REACH = 520f;

    /**
     * Sampling step of the surround - coarse on purpose, it is scenery.
     */
    private static final float SURROUND_STEP = 8f;

    /**
     * Surround is dimmed so the playable region reads as the lit stage.
     */
    private static final float SURROUND_DIM = 0.52f;

    private TerrainMesh() {
    }

    // ------------------------------------------------------- playable region
    public static Geometry build(AssetManager assets, BattleMap map, VillageMask mask) {
        int n = BattleMap.VERTS;
        float[] pos = new float[n * n * 3];
        float[] col = new float[n * n * 4];

        ColorRGBA cobble = new ColorRGBA(0.52f, 0.50f, 0.47f, 1f);
        ColorRGBA dirt = new ColorRGBA(0.42f, 0.33f, 0.21f, 1f);
        ColorRGBA tilledSoil = new ColorRGBA(0.34f, 0.24f, 0.15f, 1f);

        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                int i = y * n + x;
                pos[i * 3] = x * BattleMap.CELL;
                pos[i * 3 + 1] = map.elevation(x, y);
                pos[i * 3 + 2] = y * BattleMap.CELL;

                WorldMap.Terrain t = map.terrain(x, y);
                float shade = map.isWater(x, y) ? 0.92f : shadeAt(map, x, y);
                writeColour(col, i, t, shade);

                if (map.isWater(x, y)) {
                    continue;
                }
                // Paving and tracks are painted into the terrain rather than
                // laid on top of it: an overlay quad on a slope would either
                // float or sink, and this cannot do either.
                float paved = mask.paving(x, y);
                float track = mask.track(x, y);
                float tilled = mask.tilled(x, y);
                if (tilled > 0f) {
                    // Alternate the furrow shade by row so ploughing is visible
                    // in the ground itself, not only in what grows on it.
                    ColorRGBA furrow = ((x + y) % 3 == 0) ? darker(tilledSoil) : tilledSoil;
                    blend(col, i, furrow, tilled * shade);
                }
                if (paved > 0f) {
                    blend(col, i, cobble, paved * shade);
                }
                if (track > 0f) {
                    blend(col, i, dirt, track * (1f - paved) * shade);
                }
            }
        }
        int cells = n - 1;
        int[] idx = new int[cells * cells * 6];
        int k = 0;
        for (int y = 0; y < cells; y++) {
            for (int x = 0; x < cells; x++) {
                k = quad(idx, k, y * n + x, n);
            }
        }
        return geometry(assets, "terrain", pos, col, idx);
    }

    /**
     * Slope shading from the four neighbouring heights.
     */
    private static float shadeAt(BattleMap map, int x, int y) {
        int max = BattleMap.VERTS - 1;
        float left = map.elevation(Math.max(0, x - 1), y);
        float right = map.elevation(Math.min(max, x + 1), y);
        float up = map.elevation(x, Math.max(0, y - 1));
        float down = map.elevation(x, Math.min(max, y + 1));
        return shade(left, right, up, down, BattleMap.CELL);
    }

    // ------------------------------------------------------ surrounding land
    /**
     * Terrain outside the playable region, sampled from the same world field.
     *
     * This is not decoration invented to fill the void: it is the actual
     * neighbouring land, so a coast running off the edge of the region
     * continues where the world map says it should. Quads fully inside the
     * playable square are skipped rather than drawn underneath, which would
     * z-fight with the real terrain along every shared edge.
     */
    public static Geometry buildSurround(AssetManager assets, WorldMap world,
            Campaign campaign, int region) {
        float span = BattleMap.span();
        float min = -SURROUND_REACH;
        int n = (int) ((span + 2f * SURROUND_REACH) / SURROUND_STEP) + 1;

        int col = Campaign.column(region);
        int row = Campaign.row(region);
        float waterLine = world.waterLine();

        float[] pos = new float[n * n * 3];
        float[] cols = new float[n * n * 4];
        float[] elev = new float[n * n];
        boolean[] wet = new boolean[n * n];
        WorldMap.Terrain[] kind = new WorldMap.Terrain[n * n];

        for (int j = 0; j < n; j++) {
            for (int i = 0; i < n; i++) {
                float x = min + i * SURROUND_STEP;
                float z = min + j * SURROUND_STEP;
                float u = (col + x / WorldMap.BATTLE_CELLS) / Campaign.GRID;
                float v = (row + z / WorldMap.BATTLE_CELLS) / Campaign.GRID;

                float h = world.heightAt(u, v);
                int k = j * n + i;
                elev[k] = h < waterLine ? 0f : (h - waterLine) * BattleMap.RELIEF;
                wet[k] = h < waterLine;
                kind[k] = world.classify(h);

                pos[k * 3] = x;
                pos[k * 3 + 1] = elev[k];
                pos[k * 3 + 2] = z;
            }
        }

        for (int j = 0; j < n; j++) {
            for (int i = 0; i < n; i++) {
                int k = j * n + i;
                float s = wet[k] ? 0.92f : shade(
                        elev[j * n + Math.max(0, i - 1)],
                        elev[j * n + Math.min(n - 1, i + 1)],
                        elev[Math.max(0, j - 1) * n + i],
                        elev[Math.min(n - 1, j + 1) * n + i],
                        SURROUND_STEP);
                writeColour(cols, k, kind[k], s * SURROUND_DIM);
            }
        }

        int[] idx = new int[(n - 1) * (n - 1) * 6];
        int k = 0;
        for (int j = 0; j < n - 1; j++) {
            for (int i = 0; i < n - 1; i++) {
                float x = min + i * SURROUND_STEP;
                float z = min + j * SURROUND_STEP;
                boolean insidePlayable = x >= -SURROUND_STEP && x + SURROUND_STEP <= span + SURROUND_STEP
                        && z >= -SURROUND_STEP && z + SURROUND_STEP <= span + SURROUND_STEP;
                if (insidePlayable) {
                    continue;
                }
                k = quad(idx, k, j * n + i, n);
            }
        }
        return geometry(assets, "surround", pos, cols, Arrays.copyOf(idx, k));
    }

    // -------------------------------------------------------------- shared
    private static int quad(int[] idx, int k, int a, int stride) {
        int b = a + 1;
        int c = a + stride;
        int d = c + 1;
        idx[k++] = a;
        idx[k++] = c;
        idx[k++] = b;
        idx[k++] = b;
        idx[k++] = c;
        idx[k++] = d;
        return k;
    }

    private static float shade(float left, float right, float up, float down, float step) {
        Vector3f normal = new Vector3f(left - right, 2f * step, up - down).normalizeLocal();
        return 0.58f + 0.52f * Math.max(0f, normal.dot(LIGHT));
    }

    private static void writeColour(float[] target, int index,
            WorldMap.Terrain t, float shade) {
        target[index * 4] = clamp(t.r / 255f * shade);
        target[index * 4 + 1] = clamp(t.g / 255f * shade);
        target[index * 4 + 2] = clamp(t.b / 255f * shade);
        target[index * 4 + 3] = 1f;
    }

    private static Geometry geometry(AssetManager assets, String name,
            float[] pos, float[] col, int[] idx) {
        Mesh mesh = new Mesh();
        mesh.setBuffer(VertexBuffer.Type.Position, 3, BufferUtils.createFloatBuffer(pos));
        mesh.setBuffer(VertexBuffer.Type.Color, 4, BufferUtils.createFloatBuffer(col));
        mesh.setBuffer(VertexBuffer.Type.Index, 3, BufferUtils.createIntBuffer(idx));
        mesh.updateBound();

        Material mat = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
        mat.setBoolean("VertexColor", true);

        Geometry geom = new Geometry(name, mesh);
        geom.setMaterial(mat);
        return geom;
    }

    private static float clamp(float v) {
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }

    private static void blend(float[] target, int index, ColorRGBA c, float amount) {
        float k = Math.max(0f, Math.min(1f, amount));
        target[index * 4] += (c.r * k - target[index * 4]) * k;
        target[index * 4 + 1] += (c.g * k - target[index * 4 + 1]) * k;
        target[index * 4 + 2] += (c.b * k - target[index * 4 + 2]) * k;
    }
    
        private static ColorRGBA darker(ColorRGBA c) {
        return new ColorRGBA(c.r * 0.78f, c.g * 0.78f, c.b * 0.78f, 1f);
    }
}
