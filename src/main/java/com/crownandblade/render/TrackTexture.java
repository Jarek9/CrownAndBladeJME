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
 * between the stones, and blue is shelter from the wind - the lee of every
 * cottage and the line of a palisade - where snow drifts deep in winter.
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
    private final float[] shelter = new float[Tracks.SIZE * Tracks.SIZE];
    private final byte[] drift = new byte[Tracks.SIZE * Tracks.SIZE];
    /** The way the winter wind blows, the same as the falling snow drifts. */
    private static final float WIND_X = 0.894f, WIND_Z = 0.447f;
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

    public void update(float tpf, Tracks tracks, com.crownandblade.world.Settlements settlements, boolean paused) {
        com.crownandblade.world.VillageMask mask = settlements == null ? null : settlements.mask();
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
            shelters(settlements);
        }
        tracks.toBytes(wear);
        bytes.clear();
        for (int i = 0; i < paving.length; i++) {
            bytes.put(wear.get(i)).put(paving[i]).put(drift[i]).put((byte) -1);
        }
        bytes.flip();
        image.setData(bytes);
        image.setUpdateNeeded();
    }

    /**
     * Where snow piles up: a tongue of drift trailing downwind of each
     * standing house, a thinner bank all round its walls, and a ridge along
     * the palisade, both sides of the stakes.
     */
    private void shelters(com.crownandblade.world.Settlements settlements) {
        java.util.Arrays.fill(shelter, 0f);
        for (com.crownandblade.world.Settlement s : settlements.all()) {
            for (com.crownandblade.world.Settlement.House h : s.houses) {
                if (h.ruined) {
                    continue;
                }
                float r = h.kind == com.crownandblade.world.Settlement.HouseKind.BARN ? 3.4f : 2.6f;
                stamp(h.x, h.z, r + 9f, (dx, dz) -> {
                    float along = dx * WIND_X + dz * WIND_Z;
                    float across = Math.abs(-dx * WIND_Z + dz * WIND_X);
                    float d = (float) Math.sqrt(dx * dx + dz * dz);
                    float bank = 0.45f * (1f - smooth(r - 0.4f, r + 1.6f, d)) * smooth(r - 1.4f, r - 0.2f, d);
                    float lee = smooth(r * 0.4f, r + 0.5f, along) * (1f - smooth(r + 2f, r + 8f, along))
                            * (1f - smooth(r * 0.7f, r + 1.2f, across));
                    return Math.max(bank, lee);
                });
            }
            if (s.palisade > 0f) {
                float ring = s.radius + 3.5f;
                stamp(s.x, s.z, ring + 3f, (dx, dz) -> {
                    float d = (float) Math.sqrt(dx * dx + dz * dz);
                    return 0.75f * s.palisade * (1f - smooth(0.4f, 2.4f, Math.abs(d - ring)));
                });
            }
        }
        for (int i = 0; i < shelter.length; i++) {
            drift[i] = (byte) Math.round(Math.min(1f, shelter[i]) * 255f);
        }
    }

    private interface Shape {
        float at(float dx, float dz);
    }

    private void stamp(float x, float z, float reach, Shape shape) {
        int c0 = Math.max(0, (int) ((x - reach) / Tracks.CELL)), c1 = Math.min(Tracks.SIZE - 1, (int) ((x + reach) / Tracks.CELL));
        int r0 = Math.max(0, (int) ((z - reach) / Tracks.CELL)), r1 = Math.min(Tracks.SIZE - 1, (int) ((z + reach) / Tracks.CELL));
        for (int cz = r0; cz <= r1; cz++) {
            for (int cx = c0; cx <= c1; cx++) {
                float v = shape.at((cx + 0.5f) * Tracks.CELL - x, (cz + 0.5f) * Tracks.CELL - z);
                int i = cz * Tracks.SIZE + cx;
                if (v > shelter[i]) {
                    shelter[i] = v;
                }
            }
        }
    }

    private static float smooth(float e0, float e1, float v) {
        float t = Math.max(0f, Math.min(1f, (v - e0) / (e1 - e0)));
        return t * t * (3f - 2f * t);
    }
}
