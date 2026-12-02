package com.crownandblade.core;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.MessageFormat;
import java.util.Locale;
import java.util.Properties;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Message bundles loaded straight from the classpath, without ResourceBundle.
 *
 * ResourceBundle silently falls back to the machine's default locale when a
 * requested one is missing, which produces a German menu on a German desktop
 * even after the player picked English. Here the chain is explicit: the
 * selected language first, the English base second, the raw key last - so a
 * missing translation degrades to English rather than to something random,
 * and a missing key is visible during development instead of crashing.
 */
public final class I18n {

    private static final Logger LOGGER = Logger.getLogger(I18n.class.getName());

    /** Supported languages; the first one is the base bundle. */
        public static final String[] LANGUAGES = {"en", "pl", "de", "fr", "es", "cs", "sv", "it", "hu", "pt"};

    private static final String PATH = "/Interface/Lang/messages";

    private static final Properties BASE = new Properties();
    private static final Properties CURRENT = new Properties();

    private static String language = "en";

    private I18n() {
    }

    /**
     * @param preferred language code, or null to follow the system locale
     */
    public static void init(String preferred) {
        load(BASE, PATH + ".properties");
        setLanguage(preferred != null ? preferred : detect());
    }

    public static void setLanguage(String code) {
        String lang = supported(code) ? code : "en";
        CURRENT.clear();
        if (!"en".equals(lang)) {
            load(CURRENT, PATH + "_" + lang + ".properties");
        }
        language = lang;
    }

    public static String language() {
        return language;
    }

    public static String get(String key) {
        String s = CURRENT.getProperty(key);
        if (s == null) {
            s = BASE.getProperty(key);
        }
        if (s == null) {
            LOGGER.log(Level.WARNING, "Missing message key: {0}", key);
            return key;
        }
        return s;
    }

    public static String get(String key, Object... args) {
        return MessageFormat.format(get(key), args);
    }

    private static boolean supported(String code) {
        if (code == null) {
            return false;
        }
        for (String l : LANGUAGES) {
            if (l.equals(code)) {
                return true;
            }
        }
        return false;
    }

    private static String detect() {
        String code = Locale.getDefault().getLanguage();
        return supported(code) ? code : "en";
    }

    private static void load(Properties target, String resource) {
        try (InputStream in = I18n.class.getResourceAsStream(resource)) {
            if (in == null) {
                LOGGER.log(Level.WARNING, "Message bundle not found: {0}", resource);
                return;
            }
            target.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IOException e) {
            LOGGER.log(Level.WARNING, "Cannot read " + resource, e);
        }
    }
}