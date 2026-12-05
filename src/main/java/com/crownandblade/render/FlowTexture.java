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
 * the direction, blue marks river water. The terrain shader drifts the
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
                bytes.put((byte) 255);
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
}
