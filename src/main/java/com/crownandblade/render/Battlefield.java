package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Faction;
import com.jme3.asset.AssetManager;
import com.jme3.math.ColorRGBA;
import com.jme3.scene.Node;
import com.jme3.texture.Image;
import com.jme3.texture.Texture;
import com.jme3.texture.Texture2D;
import com.jme3.texture.image.ColorSpace;
import com.jme3.util.BufferUtils;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * What a fight leaves on the ground: turf trodden to mud where the lines
 * met, blood where men fell, and broken gear among it - split shields,
 * helmets, snapped shafts - so that the next traveller can see that there
 * was a battle here, and where it was thickest.
 *
 * Fire leaves its mark in the same way: where a house or a tree burnt the
 * ground is black, grey with ash in places, and glows a while after.
 *
 * It heals. Grass comes back over some weeks, faster while things grow;
 * blood browns and sinks in, and rain washes it out; a snowfall covers the
 * lot. For show only, and not saved: what is worth picking up is
 * Remnants.Loot, and is drawn whole.
 */
public final class Battlefield {

    /** Texels across the map, two to a unit. */
    private static final int SIZE = 1024;
    private static final float PER_UNIT = SIZE / (float) (BattleMap.VERTS - 1);
    /** The map is healed in tiles, and only those with something on them. */
    private static final int TILE = 32, TILES = SIZE / TILE;
    private static final float UPLOAD_EVERY = 0.35f, HEAL_EVERY = 0.25f;

    /** Game days in which a mark sinks to a third. */
    private static final float TURF_DAYS = 26f, BLOOD_DAYS = 9f, CHAR_DAYS = 45f, EMBER_DAYS = 0.5f;
    private static final float GEAR_DAYS = 45f, GEAR_FADE = 5f;
    private static final int MAX_GEAR = 260;

    /** Kinds of broken gear, as Structures.litter draws them. */
    public static final int SHIELD = 0, HELMET = 1, SHAFT = 2, BLADE = 3, BOW = 4, QUIVER = 5, AXE = 6, BANNER = 7, WHOLE_SHIELD = 8, MAIL = 9, KINDS = 10;

    private static final class Piece {
        float x, z, age, fromX, fromZ, flight, roll;
        int kind, dir;
        float r, g, b;
    }

    private final float[] turf = new float[SIZE * SIZE], blood = new float[SIZE * SIZE], burnt = new float[SIZE * SIZE], embers = new float[SIZE * SIZE];
    private final boolean[] marked = new boolean[TILES * TILES];
    private final ByteBuffer bytes = BufferUtils.createByteBuffer(SIZE * SIZE * 4);
    private final Image image;
    private final Texture2D texture;
    private boolean dirty = true;
    private float sinceUpload, sinceHeal;
    private double healed;

    private final List<Piece> gear = new ArrayList<>();
    private final Random rng = new Random(53);
    private final BattleMap map;
    private final Sprites sprites;
    private final FrameBatch batch;
    private boolean gearDirty;

    public Battlefield(Sprites sprites, AssetManager assets, Node parent, BattleMap map) {
        this.sprites = sprites;
        this.map = map;
        batch = new FrameBatch(sprites, assets, parent, "litter-sprites");
        batch.ground(map);
        image = new Image(Image.Format.RGBA8, SIZE, SIZE, bytes, ColorSpace.Linear);
        texture = new Texture2D(image);
        texture.setMinFilter(Texture.MinFilter.BilinearNoMipMaps);
        texture.setMagFilter(Texture.MagFilter.Bilinear);
        texture.setWrap(Texture.WrapMode.EdgeClamp);
    }

    /** Red how far the turf is trodden, green how far it is burnt, blue how it still glows, alpha blood; all 0..1. */
    public Texture2D texture() {
        return texture;
    }

    /** One of the iron pieces lying within reach of a spot, any of them; null when there are none. */
    public float[] iron(float x, float z, float reach) {
        Piece found = null;
        int seen = 0;
        for (Piece p : gear) {
            boolean rings = p.kind == HELMET || p.kind == MAIL || p.kind == BLADE || p.kind == AXE;
            if (rings && Math.hypot(p.x - x, p.z - z) < reach && rng.nextInt(++seen) == 0) {
                found = p;
            }
        }
        return found == null ? null : new float[]{found.x, found.z};
    }

    public int pieces() {
        return gear.size();
    }

    // --------------------------------------------------------------- marks

    /** Feet scuffling on one spot. */
    public void trample(float x, float z, float reach, float amount) {
        stamp(turf, x + (rng.nextFloat() - 0.5f) * 1.2f, z + (rng.nextFloat() - 0.5f) * 1.2f, reach, amount, 0.9f);
    }

    /** How much grass there is left here, 0..1: none where it has burnt or been trampled into mud. */
    float left(float x, float z) {
        int o = Math.max(0, Math.min(SIZE - 1, (int) (z * PER_UNIT))) * SIZE + Math.max(0, Math.min(SIZE - 1, (int) (x * PER_UNIT)));
        return Math.max(0f, 1f - 2.2f * turf[o]) * Math.max(0f, 1f - 3f * burnt[o]);
    }

    /** A wound: a few drops. A death: a pool, and drops round it. */
    public void bleed(float x, float z, boolean mortal) {
        if (map.isWater(Math.round(x), Math.round(z))) {
            return;
        }
        if (mortal) {
            stamp(blood, x, z, 1.0f + 0.5f * rng.nextFloat(), 0.75f, 1f);
        }
        for (int k = mortal ? 4 : 1; k > 0; k--) {
            float a = rng.nextFloat() * 6.2832f, r = (mortal ? 1.6f : 0.9f) * rng.nextFloat();
            stamp(blood, x + (float) Math.cos(a) * r, z + (float) Math.sin(a) * r, 0.5f + 0.3f * rng.nextFloat(),
                    mortal ? 0.40f : 0.22f, 1f);
        }
    }

    /**
     * Fire on the ground, or over it.
     *
     * @param glowing whether it burns now, and leaves embers
     */
    public void scorch(float x, float z, float reach, float amount, boolean glowing) {
        if (map.isWater(Math.round(x), Math.round(z))) {
            return;
        }
        stamp(burnt, x, z, reach, amount, 0.95f);
        if (glowing) {
            stamp(embers, x, z, reach * 0.8f, amount * 0.9f, 0.9f);
        }
    }

    private void stamp(float[] into, float x, float z, float reach, float amount, float most) {
        float cx = x * PER_UNIT, cz = z * PER_UNIT, r = reach * PER_UNIT;
        int x0 = Math.max(0, (int) (cx - r)), x1 = Math.min(SIZE - 1, (int) (cx + r) + 1);
        int z0 = Math.max(0, (int) (cz - r)), z1 = Math.min(SIZE - 1, (int) (cz + r) + 1);
        for (int j = z0; j <= z1; j++) {
            for (int i = x0; i <= x1; i++) {
                float dx = i + 0.5f - cx, dz = j + 0.5f - cz;
                float k = 1f - (dx * dx + dz * dz) / (r * r);
                if (k <= 0f) {
                    continue;
                }
                int o = j * SIZE + i;
                into[o] = Math.min(most, into[o] + amount * k);
                marked[j / TILE * TILES + i / TILE] = true;
                dirty = true;
            }
        }
    }

    // ---------------------------------------------------------------- gear

    /**
     * Something broken falls where a man did, or is knocked out of his hands.
     *
     * @param dx,dz which way it is thrown
     */
    public void drop(int kind, float x, float z, float dx, float dz, Faction whose) {
        if (map.isWater(Math.round(x), Math.round(z))) {
            return;
        }
        if (gear.size() >= MAX_GEAR) {
            gear.remove(0);
        }
        Piece p = new Piece();
        p.kind = kind;
        p.dir = rng.nextInt(8);
        p.fromX = x;
        p.fromZ = z;
        float len = Math.max(0.01f, (float) Math.hypot(dx, dz)), far = 0.8f + rng.nextFloat() * 1.4f;
        float turn = (rng.nextFloat() - 0.5f) * 2f;
        float c = (float) Math.cos(turn), s = (float) Math.sin(turn);
        p.x = x + (dx * c - dz * s) / len * far;
        p.z = z + (dx * s + dz * c) / len * far;
        p.roll = (rng.nextFloat() - 0.5f) * 14f;
        ColorRGBA t = whose.colour();
        // Weathered and dirtied, not fresh from the painter.
        p.r = t.r * 0.8f + 0.05f;
        p.g = t.g * 0.8f + 0.04f;
        p.b = t.b * 0.8f + 0.03f;
        gear.add(p);
        gearDirty = true;
    }

    // -------------------------------------------------------------- update

    /**
     * @param growing how fast the grass grows, 0 winter .. 1 spring
     * @param rain    0..1
     * @param snowing 0..1
     */
    public void update(float gameDays, float seconds, float growing, float rain, float snowing) {
        healed += gameDays;
        sinceHeal += seconds;
        if (sinceHeal >= HEAL_EVERY && healed > 0) {
            heal((float) healed, growing, rain, snowing);
            sinceHeal = 0f;
            healed = 0;
        }
        for (int i = gear.size() - 1; i >= 0; i--) {
            Piece p = gear.get(i);
            if (p.flight < 1f) {
                p.flight = Math.min(1f, p.flight + seconds * 2.2f);
                gearDirty = true;
            }
            float before = p.age;
            p.age += gameDays * (1f + 5f * snowing);
            if (p.age > GEAR_DAYS) {
                gear.remove(i);
                gearDirty = true;
            } else if (p.age > GEAR_DAYS - GEAR_FADE && (int) (before * 4f) != (int) (p.age * 4f)) {
                gearDirty = true;
            }
        }
        if (gearDirty) {
            gearDirty = false;
            draw();
        }
        sinceUpload += seconds;
        if (dirty && sinceUpload >= UPLOAD_EVERY) {
            dirty = false;
            sinceUpload = 0f;
            write();
            image.setData(bytes);
            image.setUpdateNeeded();
        }
    }

    private void heal(float days, float growing, float rain, float snowing) {
        float t = (float) Math.exp(-days / TURF_DAYS * (0.3f + growing) - days * 0.6f * snowing);
        float b = (float) Math.exp(-days / BLOOD_DAYS * (1f + 5f * rain) - days * 0.8f * snowing);
        float c = (float) Math.exp(-days / CHAR_DAYS * (0.3f + growing) - days * 0.6f * snowing);
        float e = (float) Math.exp(-days / EMBER_DAYS * (1f + 5f * Math.max(rain, snowing)));
        for (int k = 0; k < marked.length; k++) {
            if (!marked[k]) {
                continue;
            }
            boolean any = false;
            int x0 = k % TILES * TILE, z0 = k / TILES * TILE;
            for (int j = z0; j < z0 + TILE; j++) {
                for (int i = j * SIZE + x0, end = i + TILE; i < end; i++) {
                    turf[i] = turf[i] < 0.02f ? 0f : turf[i] * t;
                    blood[i] = blood[i] < 0.02f ? 0f : blood[i] * b;
                    burnt[i] = burnt[i] < 0.02f ? 0f : burnt[i] * c;
                    embers[i] = embers[i] < 0.02f ? 0f : embers[i] * e;
                    any |= turf[i] + blood[i] + burnt[i] + embers[i] > 0f;
                }
            }
            write(k);
            marked[k] = any;
            dirty = true;
        }
    }

    private void write() {
        for (int k = 0; k < marked.length; k++) {
            if (marked[k]) {
                write(k);
            }
        }
    }

    private void write(int k) {
        int x0 = k % TILES * TILE, z0 = k / TILES * TILE;
        for (int j = z0; j < z0 + TILE; j++) {
            for (int i = x0; i < x0 + TILE; i++) {
                int o = j * SIZE + i;
                bytes.put(o * 4, (byte) (int) (turf[o] * 255f)).put(o * 4 + 1, (byte) (int) (burnt[o] * 255f))
                        .put(o * 4 + 2, (byte) (int) (embers[o] * 255f)).put(o * 4 + 3, (byte) (int) (blood[o] * 255f));
            }
        }
    }

    private void draw() {
        batch.clear();
        for (Piece p : gear) {
            float k = p.flight * (2f - p.flight);
            float x = p.fromX + (p.x - p.fromX) * k, z = p.fromZ + (p.z - p.fromZ) * k;
            float up = 1.5f * (1f - p.flight) + 2.2f * p.flight * (1f - p.flight);
            float alpha = Math.min(1f, (GEAR_DAYS - p.age) / GEAR_FADE);
            batch.add(sprites.litter(p.kind, p.dir), x, map.elevationAt(x, z) + up, z, 1.35f,
                    p.r, p.g, p.b, alpha, 0.45f, p.roll * (1f - p.flight));
        }
        batch.flush();
    }

    /** For tests: how much of the map is marked, and by how much at one point. */
    float turfAt(float x, float z) {
        return turf[(int) (z * PER_UNIT) * SIZE + (int) (x * PER_UNIT)];
    }

    float bloodAt(float x, float z) {
        return blood[(int) (z * PER_UNIT) * SIZE + (int) (x * PER_UNIT)];
    }
}
