package com.crownandblade.render;

/**
 * The one wind over the land.
 *
 * Cloud shadows, mist, grass, trees, smoke, flames, banners, leaves, rain and
 * the sound of it all used to blow each its own way, some against the others.
 * They now ask here. The wind has a direction, which wanders slowly about the
 * prevailing one, a strength, which goes with the weather, and gusts: patches
 * of stronger wind that travel over the country with it. The same patches are
 * worked out by the shaders (gustAt in Clouds.glsllib), so the grass darkens,
 * the trees bend and the smoke leans over as one of them goes by.
 */
public final class Wind {

    /** Toward the right of the screen and a little up it; it never turns so far as to blow left. */
    private static final float PREVAILING = -1.13f, WANDER = 0.85f;
    /** Units a second: gusts at a breeze and what a gale adds, the same for clouds. */
    private static final float GUST = 6f, GUST_MORE = 10f, CLOUD = 0.6f, CLOUD_MORE = 2.4f;

    private final float start;
    private float time;
    private float strength = 0.2f;
    private float dirX = 0.427f, dirZ = -0.904f;
    private float airX, airZ, gustX, gustZ, flap;

    /** @param seed so that every land has its own weather */
    public Wind(long seed) {
        start = (float) Math.floorMod(seed, 997L);
    }

    /** @param want strength the weather asks for, 0 calm .. 1 a gale; eased toward */
    public void update(float tpf, float want) {
        tpf = Math.min(tpf, 0.1f);
        time += tpf;
        strength += (want - strength) * Math.min(1f, tpf * 0.5f);
        double t = start + time;
        double a = PREVAILING + WANDER * (0.62 * Math.sin(t * 0.021) + 0.38 * Math.sin(t * 0.053 + 1.9));
        dirX = (float) Math.cos(a);
        dirZ = (float) Math.sin(a);
        // Added up, not worked out from the time: a change of wind bends the
        // road ahead of a cloud, and does not move the cloud.
        float clouds = CLOUD + CLOUD_MORE * strength, gusts = GUST + GUST_MORE * strength;
        airX += dirX * clouds * tpf;
        airZ += dirZ * clouds * tpf;
        gustX += dirX * gusts * tpf;
        gustZ += dirZ * gusts * tpf;
        flap += tpf * (7f + 9f * strength);
    }

    /** Which way it blows, as x and z of a unit vector. */
    public float dirX() {
        return dirX;
    }

    public float dirZ() {
        return dirZ;
    }

    /** Which way and how squarely across the screen, -1 left .. 1 right. */
    public float across() {
        return (dirX - dirZ) * 0.70710678f;
    }

    /** 0 calm .. 1 a gale, gusts aside. */
    public float strength() {
        return strength;
    }

    /** How strongly it blows in one place just now, gusts and lulls and all. */
    public float at(float x, float z) {
        return strength * (0.55f + 0.95f * gustAt(x, z));
    }

    /** Whether a gust is passing over a place, 0 a lull .. 1 the height of it. As in Clouds.glsllib. */
    public float gustAt(float x, float z) {
        double qx = x - gustX, qz = z - gustZ;
        double s = Math.sin(qx * 0.041 + 1.3 * Math.sin(qz * 0.023))
                + Math.sin(qz * 0.037 + 1.7 * Math.sin(qx * 0.019 + 2.0))
                + 0.6 * Math.sin((qx + qz) * 0.071 + Math.sin(qx * 0.050));
        double u = Math.max(0, Math.min(1, (s + 0.6) / 2.3));
        return (float) (u * u * (3 - 2 * u));
    }

    /** How far the clouds and the mist have been carried. */
    public com.jme3.math.Vector2f air() {
        return new com.jme3.math.Vector2f(airX, airZ);
    }

    /** How far the gusts have travelled. */
    public com.jme3.math.Vector2f gusts() {
        return new com.jme3.math.Vector2f(gustX, gustZ);
    }

    /** Frames of a flapping banner so far: it flaps faster in a wind. */
    public float flap() {
        return flap;
    }
}
