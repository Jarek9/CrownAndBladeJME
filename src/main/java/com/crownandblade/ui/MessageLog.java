package com.crownandblade.ui;

import com.jme3.scene.Node;
import java.util.ArrayDeque;
import java.util.Deque;

/**
 * News from the field, newest at the bottom, each line fading after a while.
 *
 * A war the player cannot watch everywhere at once has to report itself: a
 * village that surrendered beyond the edge of the screen, a rival captain
 * cut down, a hamlet in revolt. Few lines, short lives - this is a herald,
 * not a log file.
 */
public final class MessageLog {

    private static final int LINES = 5;
    private static final float LIFE = 9f;

    private final HudText[] slots = new HudText[LINES];
    private final Deque<String> texts = new ArrayDeque<>();
    private final Deque<Float> ages = new ArrayDeque<>();
    private final float x, y, lineHeight;
    private boolean dirty;

    public MessageLog(Node parent, float x, float y, float fontSize) {
        this.x = x;
        this.y = y;
        this.lineHeight = fontSize * 1.35f;
        for (int i = 0; i < LINES; i++) {
            slots[i] = new HudText(parent, fontSize, 6f);
        }
    }

    public void post(String text) {
        texts.addLast(text);
        ages.addLast(0f);
        while (texts.size() > LINES) {
            texts.removeFirst();
            ages.removeFirst();
        }
        dirty = true;
    }

    public void update(float tpf) {
        int n = ages.size();
        Deque<Float> next = new ArrayDeque<>();
        for (Float a : ages) {
            next.addLast(a + tpf);
        }
        ages.clear();
        ages.addAll(next);
        while (!ages.isEmpty() && ages.peekFirst() > LIFE) {
            ages.removeFirst();
            texts.removeFirst();
        }
        if (ages.size() != n) {
            dirty = true;
        }
        if (!dirty) {
            return;
        }
        dirty = false;
        String[] lines = texts.toArray(new String[0]);
        for (int i = 0; i < LINES; i++) {
            int k = i - (LINES - lines.length);
            slots[i].setText(k >= 0 ? lines[k] : "");
            slots[i].setPosition(x, y + (LINES - 1 - i) * lineHeight);
        }
    }

    public void refreshColour() {
        for (HudText t : slots) {
            t.refreshColour();
        }
    }
}
