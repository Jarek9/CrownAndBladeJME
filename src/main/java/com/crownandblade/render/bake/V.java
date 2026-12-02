package com.crownandblade.render.bake;

/**
 * Small immutable vector for the baker.
 *
 * Baking runs once at load and allocates freely; clarity wins over avoiding
 * garbage here, unlike in anything that runs per frame.
 */
public final class V {

    public static final V ZERO = new V(0, 0, 0);
    public static final V UP = new V(0, 1, 0);

    public final double x, y, z;

    public V(double x, double y, double z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public V add(V o) {
        return new V(x + o.x, y + o.y, z + o.z);
    }

    public V sub(V o) {
        return new V(x - o.x, y - o.y, z - o.z);
    }

    public V mul(double k) {
        return new V(x * k, y * k, z * k);
    }

    /** this + o * k */
    public V add(V o, double k) {
        return new V(x + o.x * k, y + o.y * k, z + o.z * k);
    }

    public double dot(V o) {
        return x * o.x + y * o.y + z * o.z;
    }

    public V cross(V o) {
        return new V(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x);
    }

    public double len() {
        return Math.sqrt(x * x + y * y + z * z);
    }

    public V norm() {
        double l = len();
        return l < 1e-12 ? this : mul(1.0 / l);
    }

    public V lerp(V o, double t) {
        return new V(x + (o.x - x) * t, y + (o.y - y) * t, z + (o.z - z) * t);
    }

    public static V of(double x, double y, double z) {
        return new V(x, y, z);
    }

    @Override
    public String toString() {
        return String.format("(%.3f, %.3f, %.3f)", x, y, z);
    }
}
