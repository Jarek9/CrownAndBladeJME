package com.crownandblade.world;

import com.crownandblade.core.GameClock;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * A battle frozen on disk: the whole living region, mid-war.
 *
 * Everything that changes in play is plain Java objects - villages and the
 * people in them, armies, animals, trees, loot, truces - so the region is
 * written as one object graph and read back as the same graph, every shared
 * reference intact. Nothing is regenerated on load: a felled wood stays
 * felled and a village burnt stays burnt.
 *
 * The format is tied to the code that wrote it. A save from an older build
 * that no longer matches is refused cleanly rather than half-loaded.
 */
public final class Snapshot implements Serializable {

    private static final long serialVersionUID = 1L;

    public int region;
    public GameClock clock;
    public BattleMap map;
    public Settlements settlements;
    public Remnants remnants;
    public Region state;
    public Vegetation vegetation;
    public Fauna fauna;
    public Weather weather;
    public float focusX, focusZ, zoom;

    public void write(File file) throws IOException {
        File tmp = new File(file.getPath() + ".tmp");
        try (ObjectOutputStream out = new ObjectOutputStream(new GZIPOutputStream(
                new BufferedOutputStream(new FileOutputStream(tmp), 1 << 16)))) {
            out.writeObject(this);
        }
        // Replaced only once fully written: a crash mid-save keeps the old one.
        if (file.exists() && !file.delete()) {
            throw new IOException("cannot replace " + file);
        }
        if (!tmp.renameTo(file)) {
            throw new IOException("cannot rename " + tmp);
        }
    }

    /** @return the snapshot, or null when the file is missing or unreadable */
    public static Snapshot read(File file) {
        if (!file.exists()) {
            return null;
        }
        try (ObjectInputStream in = new ObjectInputStream(new GZIPInputStream(
                new BufferedInputStream(new FileInputStream(file), 1 << 16)))) {
            return (Snapshot) in.readObject();
        } catch (IOException | ClassNotFoundException | ClassCastException e) {
            java.util.logging.Logger.getLogger(Snapshot.class.getName())
                    .warning("Cannot read battle save " + file + ": " + e);
            return null;
        }
    }
}
