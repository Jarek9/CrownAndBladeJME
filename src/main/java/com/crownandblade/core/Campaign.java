package com.crownandblade.core;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.Properties;
import java.util.Random;
import java.util.StringJoiner;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Progress across the world map: which regions are open and which are taken.
 *
 * Only the seed and two bit sets are stored. Terrain is never saved because
 * every region is generated deterministically from worldSeed and its index, so
 * the same campaign always produces the same land - a save file stays a few
 * hundred bytes no matter how far the player gets.
 */
public class Campaign {

    private static final Logger LOGGER = Logger.getLogger(Campaign.class.getName());

    public static final int GRID = 10;
    public static final int REGIONS = GRID * GRID;

    /**
     * Top left corner - the only region open at the start.
     */
    public static final int START_REGION = 0;

    private final long worldSeed;
    private final boolean[] unlocked = new boolean[REGIONS];
    private final boolean[] conquered = new boolean[REGIONS];

    /** Save slot this campaign is kept in, 1-based. */
    private int slot = 1;

    /**
     * The men who march on with their lord from a won region into the next:
     * each one's kill count and weapon (an ordinal, -1 for none). Empty at
     * the start of a campaign and after a defeat.
     */
    private final java.util.List<int[]> retinue = new java.util.ArrayList<>();

    /** Most veterans that follow the lord from one region to the next. */
    public static final int RETINUE = 6;

    public java.util.List<int[]> retinue() {
        return retinue;
    }

    public void setRetinue(java.util.List<int[]> men) {
        retinue.clear();
        for (int i = 0; i < men.size() && i < RETINUE; i++) {
            retinue.add(men.get(i));
        }
    }

    /** Regions won so far: the lord's renown, which draws men to his banner. */
    public int conqueredCount() {
        int n = 0;
        for (boolean c : conquered) {
            if (c) {
                n++;
            }
        }
        return n;
    }

    public int slot() {
        return slot;
    }

    public void setSlot(int slot) {
        this.slot = slot;
    }

    /** The file behind a save slot. */
    public static File slotFile(int slot) {
        return new File(com.crownandblade.Main.dataDir(), "slot" + slot + ".cnb");
    }

    /** The battle in progress in a save slot, if one was saved. */
    public static File battleFile(int slot) {
        return new File(com.crownandblade.Main.dataDir(), "slot" + slot + ".battle");
    }

    /** First empty slot, or the first one when all are taken. */
    public static int freeSlot(int slots) {
        for (int i = 1; i <= slots; i++) {
            if (!slotFile(i).exists()) {
                return i;
            }
        }
        return 1;
    }

    public Campaign(long worldSeed) {
        this.worldSeed = worldSeed;
        unlocked[START_REGION] = true;
    }

    public static Campaign fresh() {
        return new Campaign(new Random().nextLong());
    }

    public long worldSeed() {
        return worldSeed;
    }

    public boolean isUnlocked(int region) {
        return unlocked[region];
    }

    public boolean isConquered(int region) {
        return conquered[region];
    }

    /**
     * The way a band marching to a region comes from, in grid steps (column,
     * row): toward the nearest region already held, or, before any is, from
     * below and to the left, as if landing from the sea. The world map draws
     * the march along it and the battle brings the band in from that side.
     */
    public float[] approach(int region) {
        int from = -1;
        float best = Float.MAX_VALUE;
        for (int r = 0; r < GRID * GRID; r++) {
            if (r != region && conquered[r]) {
                float dc = column(r) - column(region), dr = row(r) - row(region);
                float d = dc * dc + dr * dr;
                if (d < best) {
                    best = d;
                    from = r;
                }
            }
        }
        if (from < 0) {
            return new float[] {-0.9f, 1.3f};
        }
        return new float[] {column(from) - column(region), row(from) - row(region)};
    }

    /**
     * Marks a region as taken and opens its orthogonal neighbours.
     */
    /**
     * The campaign as it stood before the given region was won: the same
     * conquests but that one, so the same regions open save the ones it
     * opened. The world map paints it to fade from the old chart to the new.
     */
    public Campaign before(int region) {
        Campaign c = new Campaign(worldSeed);
        for (int r = 0; r < REGIONS; r++) {
            if (conquered[r] && r != region) {
                c.conquer(r);
            }
        }
        // It was open, or it could not have been taken.
        c.unlocked[region] = true;
        return c;
    }

    public void conquer(int region) {
        conquered[region] = true;
        unlocked[region] = true;
        int col = column(region);
        int row = row(region);
        open(col - 1, row);
        open(col + 1, row);
        open(col, row - 1);
        open(col, row + 1);
    }

    private void open(int col, int row) {
        if (col < 0 || col >= GRID || row < 0 || row >= GRID) {
            return;
        }
        unlocked[index(col, row)] = true;
    }

    /**
     * Seed for the battle map of one region - stable for the whole campaign.
     */
    public long regionSeed(int region) {
        return worldSeed * 6364136223846793005L + region * 1442695040888963407L;
    }

    public static int index(int col, int row) {
        return row * GRID + col;
    }

    public static int column(int region) {
        return region % GRID;
    }

    public static int row(int region) {
        return region / GRID;
    }

    /**
     * Human readable coordinate, A1 top left through F6 bottom right.
     */
    public static String label(int region) {
        return String.valueOf((char) ('A' + column(region))) + (row(region) + 1);
    }

    // ---------------------------------------------------------- persistence
    public void save(File file) {
        Properties p = new Properties();
        p.setProperty("worldSeed", Long.toString(worldSeed));
        p.setProperty("unlocked", pack(unlocked));
        p.setProperty("conquered", pack(conquered));
        StringJoiner men = new StringJoiner(",");
        for (int[] m : retinue) {
            men.add(m[0] + ":" + m[1]);
        }
        p.setProperty("retinue", men.toString());
        try (OutputStream out = Files.newOutputStream(file.toPath())) {
            p.store(out, "Crown and Blade campaign");
        } catch (IOException e) {
            LOGGER.log(Level.WARNING, "Cannot write campaign", e);
        }
    }

    public static Campaign load(File file) {
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(file.toPath())) {
            p.load(in);
        } catch (IOException e) {
            LOGGER.log(Level.WARNING, "Cannot read campaign", e);
            return null;
        }
        try {
            Campaign c = new Campaign(Long.parseLong(p.getProperty("worldSeed", "0")));
            unpack(p.getProperty("unlocked", ""), c.unlocked);
            unpack(p.getProperty("conquered", ""), c.conquered);
            c.unlocked[START_REGION] = true;
            for (String m : p.getProperty("retinue", "").split(",")) {
                String[] kw = m.split(":");
                if (kw.length == 2) {
                    c.retinue.add(new int[]{Integer.parseInt(kw[0].trim()), Integer.parseInt(kw[1].trim())});
                }
            }
            return c;
        } catch (NumberFormatException e) {
            LOGGER.log(Level.WARNING, "Damaged campaign file", e);
            return null;
        }
    }

    private static String pack(boolean[] flags) {
        StringJoiner j = new StringJoiner(",");
        for (int i = 0; i < flags.length; i++) {
            if (flags[i]) {
                j.add(Integer.toString(i));
            }
        }
        return j.toString();
    }

    private static void unpack(String text, boolean[] flags) {
        if (text == null || text.isEmpty()) {
            return;
        }
        for (String part : text.split(",")) {
            try {
                int i = Integer.parseInt(part.trim());
                if (i >= 0 && i < flags.length) {
                    flags[i] = true;
                }
            } catch (NumberFormatException ignored) {
                // A damaged entry costs one region, not the whole campaign.
            }
        }
    }
}
