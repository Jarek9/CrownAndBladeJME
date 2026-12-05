package com.crownandblade.render;

import com.crownandblade.world.Tracks;
import com.jme3.texture.Image;
import com.jme3.texture.Texture;
import com.jme3.texture.Texture2D;
import com.jme3.texture.image.ColorSpace;
import com.jme3.util.BufferUtils;
import java.nio.ByteBuffer;

/**
 * The worn paths as a texture the ground shader reads: red is wear, green
 * is the cobbles of the village squares, where rain gathers in puddles
 * between the stones.
 *
 * Re-uploaded a couple of times a second at most: paths grow over many
 * passes, so nobody sees the half-second lag. The paving changes only as a
 * village grows, so it is looked up again every few seconds.
 */
public final class TrackTexture {

    private static final float UPLOAD_EVERY = 0.5f;

    private static final float PAVING_EVERY = 6f;

    private final ByteBuffer wear = BufferUtils.createByteBuffer(Tracks.SIZE * Tracks.SIZE);
    private final byte[] paving = new byte[Tracks.SIZE * Tracks.SIZE];
    private final ByteBuffer bytes = BufferUtils.createByteBuffer(Tracks.SIZE * Tracks.SIZE * 4);
    private final Image image;
    private final Texture2D texture;
    private float sinceUpload = UPLOAD_EVERY;
    private float sincePaving = PAVING_EVERY;

    public TrackTexture() {
        image = new Image(Image.Format.RGBA8, Tracks.SIZE, Tracks.SIZE, bytes, ColorSpace.Linear);
        texture = new Texture2D(image);
        texture.setMinFilter(Texture.MinFilter.BilinearNoMipMaps);
        texture.setMagFilter(Texture.MagFilter.Bilinear);
        texture.setWrap(Texture.WrapMode.EdgeClamp);
    }

    public Texture2D texture() {
        return texture;
    }

    public void update(float tpf, Tracks tracks, com.crownandblade.world.VillageMask mask, boolean paused) {
        // Nothing treads while the game is paused; the first call always uploads.
        sinceUpload += paused ? 0f : tpf;
        sincePaving += paused ? 0f : tpf;
        if (sinceUpload < UPLOAD_EVERY) {
            return;
        }
        sinceUpload = 0f;
        if (sincePaving >= PAVING_EVERY && mask != null) {
            sincePaving = 0f;
            for (int cz = 0; cz < Tracks.SIZE; cz++) {
                for (int cx = 0; cx < Tracks.SIZE; cx++) {
                    float p = mask.paving((cx + 0.5f) * Tracks.CELL, (cz + 0.5f) * Tracks.CELL);
                    paving[cz * Tracks.SIZE + cx] = (byte) Math.round(Math.min(1f, p) * 255f);
                }
            }
        }
        tracks.toBytes(wear);
        bytes.clear();
        for (int i = 0; i < paving.length; i++) {
            bytes.put(wear.get(i)).put(paving[i]).put((byte) 0).put((byte) -1);
        }
        bytes.flip();
        image.setData(bytes);
        image.setUpdateNeeded();
    }
}
