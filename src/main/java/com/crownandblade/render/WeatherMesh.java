package com.crownandblade.render;

import com.crownandblade.world.Weather;
import com.jme3.asset.AssetManager;
import com.jme3.math.ColorRGBA;
import com.jme3.scene.Geometry;

/**
 * Draws whatever is falling.
 *
 * Rebuilt every frame like the animals, because every particle moves. It is
 * affordable because the shapes are two triangles each and the count is fixed
 * - weather costs the same whether it is drizzling or pouring, only the
 * brightness changes.
 */
public final class WeatherMesh {

    private static final float RAIN_SIZE = 1.4f;
    private static final float SNOW_SIZE = 0.55f;

    private WeatherMesh() {
    }

    public static Geometry build(AssetManager assets, Weather weather) {
        SpriteBatch batch = new SpriteBatch(Weather.PARTICLES * 12);
        boolean snow = weather.kind() == Weather.Kind.SNOW;
        Shape shape = snow ? SpriteFactory.snowflake() : SpriteFactory.raindrop();

        // Heavier weather is brighter, not denser: changing the count would
        // mean resizing the buffer every time the sky turned.
        float k = 0.45f + weather.intensity() * 0.55f;
        ColorRGBA tint = new ColorRGBA(k, k, k, 1f);
        float size = snow ? SNOW_SIZE : RAIN_SIZE;

        for (int i = 0; i < Weather.PARTICLES; i++) {
            batch.add(shape, weather.particleX(i), weather.particleY(i),
                    weather.particleZ(i), size, tint);
        }
        return batch.build(assets, "weather");
    }
}