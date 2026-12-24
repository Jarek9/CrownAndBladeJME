package com.crownandblade.render;

import com.jme3.math.ColorRGBA;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Builds and caches every procedural shape the game draws.
 *
 * Shape code lives here and nowhere else, so a renderer only asks for a shape
 * and places it. Shapes are immutable and a region draws thousands of copies of
 * a handful of them, so everything is cached on its full identity - species,
 * season and variant.
 *
 * What remains here is the ring under a selected man. Everything else in the
 * world is modelled in 3D and baked (render.bake).
 */
public final class SpriteFactory {

    private static final Map<String, Shape> CACHE = new ConcurrentHashMap<>();

    private SpriteFactory() {
    }

    /**
     * Drops every cached shape; call after editing shape code at runtime.
     */
    public static void clear() {
        CACHE.clear();
    }

    public static Shape selectionRing() {
        return CACHE.computeIfAbsent("selring", k -> buildSelectionRing());
    }

    private static Shape buildSelectionRing() {
        Shape.Builder b = Shape.builder();
        ColorRGBA gold = new ColorRGBA(1.00f, 0.88f, 0.22f, 1f);
        // Flattened hard: the ring lies on the ground, and the isometric view
        // squashes ground circles to about a third of their width.
        int segments = 20;
        for (int i = 0; i < segments; i++) {
            double a0 = Math.PI * 2 * i / segments;
            double a1 = Math.PI * 2 * (i + 1) / segments;
            b.line(Math.cos(a0) * 0.5, 0.06 + Math.sin(a0) * 0.17,
                    Math.cos(a1) * 0.5, 0.06 + Math.sin(a1) * 0.17, 0.05, gold);
        }
        return b.build();
    }
}
