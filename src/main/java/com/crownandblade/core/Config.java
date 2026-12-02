package com.crownandblade.core;

import com.crownandblade.Main;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.Properties;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Player settings kept in a single properties file in the data directory.
 * Language lives here now; resolution, volume and key bindings will join it.
 * Writes are immediate - the file is tiny and losing a setting to a crash is
 * more annoying than the write itself.
 */
public final class Config {

    private static final Logger LOGGER = Logger.getLogger(Config.class.getName());

    public static final String KEY_LANGUAGE = "language";

    private static final Properties PROPS = new Properties();

    public static final String KEY_FULLSCREEN = "fullscreen";
    public static final String KEY_VOLUME = "volume";
    public static final String KEY_HUD_COLOUR = "hudColour";

    private Config() {
    }

    public static void load() {
        File f = file();
        if (!f.exists()) {
            return;
        }
        try (InputStream in = Files.newInputStream(f.toPath())) {
            PROPS.load(in);
        } catch (IOException e) {
            LOGGER.log(Level.WARNING, "Cannot read settings", e);
        }
    }

    public static void save() {
        try (OutputStream out = Files.newOutputStream(file().toPath())) {
            PROPS.store(out, "Crown and Blade settings");
        } catch (IOException e) {
            LOGGER.log(Level.WARNING, "Cannot write settings", e);
        }
    }

    public static String get(String key, String fallback) {
        return PROPS.getProperty(key, fallback);
    }

    public static void set(String key, String value) {
        PROPS.setProperty(key, value);
        save();
    }

    private static File file() {
        return new File(Main.dataDir(), "settings.properties");
    }
}
