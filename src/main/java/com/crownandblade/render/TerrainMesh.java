package com.crownandblade.render;

import com.crownandblade.core.Campaign;
import com.crownandblade.world.BattleMap;
import com.crownandblade.world.VillageMask;
import com.crownandblade.world.WorldMap;
import com.jme3.asset.AssetManager;
import com.jme3.bounding.BoundingBox;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.texture.Image;
import com.jme3.texture.Texture;
import com.jme3.texture.Texture2D;
import com.jme3.texture.image.ColorSpace;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.Node;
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
    public static Node build(AssetManager assets, BattleMap map, VillageMask mask) {
        TerrainTexture.Painter painter = painter(map, mask);
        painter.paint(painter.size());
        return build(assets, map, painter);
    }

    /** The painter for the ground's texture, to be run band by band before {@link #build}. */
    public static TerrainTexture.Painter painter(BattleMap map, VillageMask mask) {
        GroundTiles.prepare();
        return new TerrainTexture.Painter(map, mask, (int) BattleMap.span() * TerrainTexture.DENSITY);
    }

    /** The ground with its texture already painted. */
    public static Node build(AssetManager assets, BattleMap map, TerrainTexture.Painter painted) {
        byte[] rgba = painted.result();
        int size = painted.size();
        int n = BattleMap.VERTS;
        float span = BattleMap.span();
        float[] pos = new float[n * n * 3];
        float[] tex = new float[n * n * 2];
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                int i = y * n + x;
                pos[i * 3] = x * BattleMap.CELL;
                pos[i * 3 + 1] = map.elevation(x, y);
                pos[i * 3 + 2] = y * BattleMap.CELL;
                tex[i * 2] = x * BattleMap.CELL / span;
                tex[i * 2 + 1] = y * BattleMap.CELL / span;
            }
        }
        // The ground is painted, not vertex-coloured: four texels to a world
        // unit carry detail and light the one-unit grid never could.
        Image image = new Image(Image.Format.RGBA8, size, size,
                BufferUtils.createByteBuffer(rgba), ColorSpace.Linear);
        Texture2D texture = new Texture2D(image);
        texture.setMinFilter(Texture.MinFilter.Trilinear);
        texture.setMagFilter(Texture.MagFilter.Bilinear);
        texture.setAnisotropicFilter(4);
        texture.setWrap(Texture.WrapMode.EdgeClamp);

        Material mat = new Material(assets, "MatDefs/Terrain.j3md");
        mat.setTexture("ColorMap", texture);
        Texture2D kinds = new Texture2D(new Image(Image.Format.RGBA8, size / 2, size / 2,
                BufferUtils.createByteBuffer(painted.kinds()), ColorSpace.Linear));
        kinds.setMinFilter(Texture.MinFilter.Trilinear);
        kinds.setMagFilter(Texture.MagFilter.Bilinear);
        kinds.setWrap(Texture.WrapMode.EdgeClamp);
        mat.setTexture("KindMap", kinds);
        Texture2D wild = new Texture2D(new Image(Image.Format.RGBA8, size / 2, size / 2,
                BufferUtils.createByteBuffer(painted.wild()), ColorSpace.Linear));
        wild.setMinFilter(Texture.MinFilter.Trilinear);
        wild.setMagFilter(Texture.MagFilter.Bilinear);
        wild.setWrap(Texture.WrapMode.EdgeClamp);
        mat.setTexture("WildMap", wild);
        // The level of the paint at which a texel is three quarters of a unit wide.
        mat.setFloat("Shoal", (float) (Math.log(0.75 * size / span) / Math.log(2)));
        Texture2D[] grain = GroundTiles.textures();
        mat.setTexture("GrainMap", grain[0]);
        mat.setTexture("LitterMap", grain[1]);
        mat.setTexture("HerbMap", grain[2]);
        mat.setTexture("WaterMap", grain[3]);
        mat.setColor("Color", ColorRGBA.White);
        mat.setFloat("Time", 0f);
        mat.setFloat("Snow", 0f);
        mat.setFloat("Frost", 0f);
        mat.setFloat("Zoom", 45f);
        Node ground = new Node("terrain");
        // Laid in tiles, so that only those in view are drawn; they all share the corners.
        VertexBuffer corners = new VertexBuffer(VertexBuffer.Type.Position), painting = new VertexBuffer(VertexBuffer.Type.TexCoord);
        corners.setupData(VertexBuffer.Usage.Static, 3, VertexBuffer.Format.Float, BufferUtils.createFloatBuffer(pos));
        painting.setupData(VertexBuffer.Usage.Static, 2, VertexBuffer.Format.Float, BufferUtils.createFloatBuffer(tex));
        int cells = n - 1;
        for (int ty = 0; ty < cells; ty += TILE) {
            for (int tx = 0; tx < cells; tx += TILE) {
                int wide = Math.min(TILE, cells - tx), deep = Math.min(TILE, cells - ty), k = 0;
                int[] idx = new int[wide * deep * 6];
                float low = Float.MAX_VALUE, high = -Float.MAX_VALUE;
                for (int y = ty; y <= ty + deep; y++) {
                    for (int x = tx; x <= tx + wide; x++) {
                        float up = pos[(y * n + x) * 3 + 1];
                        low = Math.min(low, up);
                        high = Math.max(high, up);
                        if (x < tx + wide && y < ty + deep) {
                            k = quad(idx, k, y * n + x, n);
                        }
                    }
                }
                Mesh mesh = new Mesh();
                mesh.setBuffer(corners);
                mesh.setBuffer(painting);
                mesh.setBuffer(VertexBuffer.Type.Index, 3, BufferUtils.createIntBuffer(idx));
                // Its own bounds: worked out from the corners they would be the whole map's.
                mesh.setBound(new BoundingBox(new Vector3f(tx * BattleMap.CELL, low - 1f, ty * BattleMap.CELL),
                        new Vector3f((tx + wide) * BattleMap.CELL, high + 1f, (ty + deep) * BattleMap.CELL)));
                Geometry geom = new Geometry("terrain", mesh);
                geom.setMaterial(mat);
                ground.attachChild(geom);
            }
        }
        return ground;
    }

    /** What all the tiles of a ground are painted with. */
    public static Material paint(Node ground) {
        return ((Geometry) ground.getChild(0)).getMaterial();
    }

    /** Cells along the side of a tile. */
    private static final int TILE = 64;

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
}
