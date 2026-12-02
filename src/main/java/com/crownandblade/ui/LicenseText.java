package com.crownandblade.ui;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * The bundled licence file, wrapped and split into screen-sized pages.
 *
 * Wrapping is done here rather than left to the UI because licence texts are
 * written for a fixed-width terminal - long unbroken lines that would run off
 * the side of any panel. Once the text is wrapped, paging it costs nothing,
 * which is why this shows pages instead of a scrollbar.
 *
 * The file is read once and kept. It is a few tens of kilobytes and the
 * player may flip back and forth through it.
 */
public final class LicenseText {

    private static final Logger LOGGER = Logger.getLogger(LicenseText.class.getName());
    private static final String RESOURCE = "/Interface/Licenses.txt";

    private static List<String> raw;

    private LicenseText() {
    }

    /**
     * @param columns characters that fit across the panel
     * @param rows    lines that fit down it
     * @return one entry per page, never empty
     */
    public static List<String> pages(int columns, int rows) {
        List<String> lines = new ArrayList<>();
        for (String line : load()) {
            wrap(line, Math.max(20, columns), lines);
        }

        List<String> pages = new ArrayList<>();
        StringBuilder page = new StringBuilder();
        int used = 0;
        for (String line : lines) {
            page.append(line).append('\n');
            if (++used >= Math.max(4, rows)) {
                pages.add(page.toString());
                page.setLength(0);
                used = 0;
            }
        }
        if (page.length() > 0) {
            pages.add(page.toString());
        }
        return pages.isEmpty() ? Collections.singletonList("") : pages;
    }

    private static synchronized List<String> load() {
        if (raw != null) {
            return raw;
        }
        List<String> lines = new ArrayList<>();
        try (InputStream in = LicenseText.class.getResourceAsStream(RESOURCE)) {
            if (in == null) {
                LOGGER.log(Level.WARNING, "Licence file not found: {0}", RESOURCE);
                lines.add("Licences file is missing from this build.");
            } else {
                BufferedReader reader = new BufferedReader(
                        new InputStreamReader(in, StandardCharsets.UTF_8));
                String line;
                while ((line = reader.readLine()) != null) {
                    // Tabs would wreck the column count of a wrapped line.
                    lines.add(line.replace("\t", "    "));
                }
            }
        } catch (IOException e) {
            LOGGER.log(Level.WARNING, "Cannot read licences", e);
            lines.add("Licences file could not be read.");
        }
        raw = lines;
        return raw;
    }

    /** Greedy word wrap; anything longer than a whole line is hard-split. */
    private static void wrap(String line, int columns, List<String> out) {
        if (line.isEmpty()) {
            out.add("");
            return;
        }
        StringBuilder current = new StringBuilder();
        for (String word : line.split(" ")) {
            while (word.length() > columns) {
                if (current.length() > 0) {
                    out.add(current.toString());
                    current.setLength(0);
                }
                out.add(word.substring(0, columns));
                word = word.substring(columns);
            }
            if (current.length() == 0) {
                current.append(word);
            } else if (current.length() + 1 + word.length() <= columns) {
                current.append(' ').append(word);
            } else {
                out.add(current.toString());
                current.setLength(0);
                current.append(word);
            }
        }
        out.add(current.toString());
    }
}