package com.crownandblade.render;

import com.crownandblade.world.Floods;
import com.jme3.texture.Image;
import com.jme3.texture.Texture;
import com.jme3.texture.Texture2D;
import com.jme3.texture.image.ColorSpace;
import com.jme3.util.BufferUtils;
import java.nio.ByteBuffer;

/**
 * The flood water as a one-channel texture over the same grid as the worn
 * paths. Uploaded only when the water level has moved - a few times a day of
 * game time at most.
 */
public final class FloodTexture {

    private final ByteBuffer bytes = BufferUtils.createByteBuffer(Floods.SIZE * Floods.SIZE);
    private final Image image;
    private final Texture2D texture;
    private int shown = -1;

    public FloodTexture() {
        image = new Image(Image.Format.Luminance8, Floods.SIZE, Floods.SIZE, bytes, ColorSpace.Linear);
        texture = new Texture2D(image);
        texture.setMinFilter(Texture.MinFilter.BilinearNoMipMaps);
        texture.setMagFilter(Texture.MagFilter.Bilinear);
        texture.setWrap(Texture.WrapMode.EdgeClamp);
    }

    public Texture2D texture() {
        return texture;
    }

    public void update(Floods floods) {
        if (floods.version() == shown) {
            return;
        }
        shown = floods.version();
        floods.toBytes(bytes);
        image.setData(bytes);
        image.setUpdateNeeded();
    }
}
