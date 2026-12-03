package com.crownandblade.render;

import com.crownandblade.world.Tracks;
import com.jme3.texture.Image;
import com.jme3.texture.Texture;
import com.jme3.texture.Texture2D;
import com.jme3.texture.image.ColorSpace;
import com.jme3.util.BufferUtils;
import java.nio.ByteBuffer;

/**
 * The worn paths as a one-channel texture the ground shader reads.
 *
 * Re-uploaded a couple of times a second at most: paths grow over many
 * passes, so nobody sees the half-second lag, and the upload is 64 KB.
 */
public final class TrackTexture {

    private static final float UPLOAD_EVERY = 0.5f;

    private final ByteBuffer bytes = BufferUtils.createByteBuffer(Tracks.SIZE * Tracks.SIZE);
    private final Image image;
    private final Texture2D texture;
    private float sinceUpload = UPLOAD_EVERY;

    public TrackTexture() {
        image = new Image(Image.Format.Luminance8, Tracks.SIZE, Tracks.SIZE, bytes, ColorSpace.Linear);
        texture = new Texture2D(image);
        texture.setMinFilter(Texture.MinFilter.BilinearNoMipMaps);
        texture.setMagFilter(Texture.MagFilter.Bilinear);
        texture.setWrap(Texture.WrapMode.EdgeClamp);
    }

    public Texture2D texture() {
        return texture;
    }

    public void update(float tpf, Tracks tracks, boolean paused) {
        // Nothing treads while the game is paused; the first call always uploads.
        sinceUpload += paused ? 0f : tpf;
        if (sinceUpload < UPLOAD_EVERY) {
            return;
        }
        sinceUpload = 0f;
        tracks.toBytes(bytes);
        image.setData(bytes);
        image.setUpdateNeeded();
    }
}
