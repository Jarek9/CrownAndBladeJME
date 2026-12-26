package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.jme3.texture.Image;
import com.jme3.texture.Texture;
import com.jme3.texture.Texture2D;
import com.jme3.texture.image.ColorSpace;
import com.jme3.util.BufferUtils;
import java.nio.ByteBuffer;

/**
 * Which way the rivers run, as a texture over the map: red and green carry
 * the direction, blue marks river water and alpha the
 * river with its banks, where no sea runs up. The terrain shader drifts the
 * ripples of a river along it, so the stream visibly flows downhill. Built
 * once with the map; rivers do not move.
 */
public final class FlowTexture {

    private static final int SIZE = 512;

    private FlowTexture() {
    }

    public static Texture2D build(BattleMap map) {
        float[] flow = map.riverFlow();
        int verts = BattleMap.VERTS;
        float scale = (verts - 1) / (float) SIZE;
        boolean[] banks = banks(flow, verts);
        ByteBuffer bytes = BufferUtils.createByteBuffer(SIZE * SIZE * 4);
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                // The vertex under the texel's middle.
                int vx = Math.min(verts - 1, Math.round((x + 0.5f) * scale));
                int vz = Math.min(verts - 1, Math.round((y + 0.5f) * scale));
                int v = vz * verts + vx;
                float dx = flow[v * 2], dz = flow[v * 2 + 1];
                boolean river = dx != 0f || dz != 0f;
                bytes.put((byte) Math.round((dx * 0.5f + 0.5f) * 255f));
                bytes.put((byte) Math.round((dz * 0.5f + 0.5f) * 255f));
                bytes.put((byte) (river ? 255 : 0));
                bytes.put((byte) (banks[v] ? 255 : 0));
            }
        }
        bytes.flip();
        Image image = new Image(Image.Format.RGBA8, SIZE, SIZE, bytes, ColorSpace.Linear);
        Texture2D texture = new Texture2D(image);
        texture.setMinFilter(Texture.MinFilter.BilinearNoMipMaps);
        texture.setMagFilter(Texture.MagFilter.Bilinear);
        texture.setWrap(Texture.WrapMode.EdgeClamp);
        return texture;
    }

    /** Every vertex within a few paces of a river. */
    private static boolean[] banks(float[] flow, int verts) {
        boolean[] out = new boolean[verts * verts];
        int reach = 4;
        for (int z = 0; z < verts; z++) {
            for (int x = 0; x < verts; x++) {
                int v = z * verts + x;
                if (flow[v * 2] == 0f && flow[v * 2 + 1] == 0f) {
                    continue;
                }
                for (int j = Math.max(0, z - reach); j <= Math.min(verts - 1, z + reach); j++) {
                    for (int i = Math.max(0, x - reach); i <= Math.min(verts - 1, x + reach); i++) {
                        out[j * verts + i] = true;
                    }
                }
            }
        }
        return out;
    }
}
