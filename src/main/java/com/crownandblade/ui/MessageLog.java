package com.crownandblade.ui;

import com.jme3.math.ColorRGBA;
import com.jme3.scene.Node;
import java.util.ArrayList;
import java.util.List;

/**
 * The last few things that happened, bottom left, fading after a while.
 *
 * A message about somewhere - a village taken, wolves sighted, a caravan
 * robbed - remembers where. Those lines are drawn in the theme's bright
 * colour with a small marker, light up under the mouse, and a click on one
 * sends the camera there: the log is also a way to get to the news.
 */
public final class MessageLog {

    private static final int LINES = 6;
    private static final float LIFE = 9f;
    /** Lines with a place stay longer: there is something to go and see. */
    private static final float LIFE_PLACED = 16f;
    private static final String MARK = "> ";

    private static final class Entry {
        final String text;
        final float x, z;
        float age;

        Entry(String text, float x, float z) {
            this.text = text;
            this.x = x;
            this.z = z;
        }

        boolean placed() {
            return !Float.isNaN(x);
        }
    }

    private java.util.function.Consumer<float[]> onPlaced;
    /** The last dozen places news came from, kept after their lines fade. */
    private final List<float[]> places = new ArrayList<>();
    private Runnable onNewPlace;

    /** Told whenever news with a place arrives. */
    public void setOnNewPlace(Runnable r) {
        onNewPlace = r;
    }

    /**
     * A place from recent news.
     *
     * @param back 0 for the latest, 1 the one before...
     * @return {x, z}, or null past the oldest kept
     */
    public float[] recentPlace(int back) {
        int i = places.size() - 1 - back;
        return i < 0 ? null : places.get(i);
    }

    /** Told of every message that has a place, e.g. to mark it on the map. */
    public void setOnPlaced(java.util.function.Consumer<float[]> listener) {
        this.onPlaced = listener;
    }

    private final HudText[] slots = new HudText[LINES];
    private final Entry[] shown = new Entry[LINES];
    private final List<Entry> entries = new ArrayList<>();
    private final float x, y, lineHeight;
    private boolean dirty;
    private int hover = -1;

    public MessageLog(Node parent, float x, float y, float fontSize) {
        this.x = x;
        this.y = y;
        this.lineHeight = fontSize * 1.35f;
        for (int i = 0; i < LINES; i++) {
            slots[i] = new HudText(parent, fontSize, 6f);
        }
    }

    public void post(String text) {
        post(text, Float.NaN, Float.NaN);
    }

    /** A message about a place; clicking it brings the camera there. */
    public void post(String text, float worldX, float worldZ) {
        entries.add(new Entry(text, worldX, worldZ));
        if (!Float.isNaN(worldX)) {
            places.add(new float[]{worldX, worldZ});
            while (places.size() > 12) {
                places.remove(0);
            }
            if (onNewPlace != null) {
                onNewPlace.run();
            }
        }
        if (onPlaced != null && !Float.isNaN(worldX)) {
            onPlaced.accept(new float[]{worldX, worldZ});
        }
        while (entries.size() > LINES) {
            entries.remove(0);
        }
        dirty = true;
    }

    public void update(float tpf) {
        boolean removed = false;
        for (int i = entries.size() - 1; i >= 0; i--) {
            Entry e = entries.get(i);
            e.age += tpf;
            // The one under the mouse does not fade out from under it.
            if (e.age > (e.placed() ? LIFE_PLACED : LIFE) && !isHovered(e)) {
                entries.remove(i);
                removed = true;
            }
        }
        if (removed) {
            dirty = true;
        }
        if (!dirty) {
            return;
        }
        dirty = false;
        for (int i = 0; i < LINES; i++) {
            int k = i - (LINES - entries.size());
            Entry e = k >= 0 ? entries.get(k) : null;
            shown[i] = e;
            slots[i].setText(e == null ? "" : (e.placed() ? MARK : "") + e.text);
            slots[i].setPosition(x, y + (LINES - 1 - i) * lineHeight);
            colour(i);
        }
    }

    private boolean isHovered(Entry e) {
        return hover >= 0 && shown[hover] == e;
    }

    private void colour(int i) {
        Entry e = shown[i];
        if (e != null && e.placed()) {
            slots[i].setColour(i == hover ? ColorRGBA.White : UiStyle.TEXT_HOT);
        } else {
            slots[i].refreshColour();
        }
    }

    private int lineAt(float cx, float cy) {
        for (int i = 0; i < LINES; i++) {
            if (shown[i] == null || !shown[i].placed()) {
                continue;
            }
            float top = y + (LINES - 1 - i) * lineHeight;
            if (cy <= top + 2f && cy > top - lineHeight + 2f
                    && cx >= x - 4f && cx <= x + slots[i].width() + 4f) {
                return i;
            }
        }
        return -1;
    }

    /** Highlights the placed line under the cursor, if any. */
    public void hover(float cx, float cy) {
        int now = lineAt(cx, cy);
        if (now != hover) {
            int was = hover;
            hover = now;
            if (was >= 0) {
                colour(was);
            }
            if (now >= 0) {
                colour(now);
            }
        }
    }

    /**
     * The place of the message under the cursor.
     *
     * @return {x, z} in world units, or null when no placed line is there
     */
    public float[] placeAt(float cx, float cy) {
        int i = lineAt(cx, cy);
        return i < 0 ? null : new float[]{shown[i].x, shown[i].z};
    }

    public void refreshColour() {
        for (int i = 0; i < LINES; i++) {
            colour(i);
        }
    }
}
