package com.crownandblade.render;

import com.jme3.scene.Mesh;
import com.jme3.scene.VertexBuffer;
import com.jme3.util.BufferUtils;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Every moment of every movement as a mesh, made when it is first wanted.
 *
 * The fine ones are made on the side, by a thread of their own, so that a
 * whole army setting off at once does not hold the picture up; until one is
 * ready something like it has to do. What has not been seen for the longest
 * goes when there are too many.
 */
final class Flipbook {

    interface Maker {
        Clay make(Sculptor hands);
    }

    /** Corners kept at most: some 300 MB, a good part less than the pictures took that these are instead of. */
    private static final int KEPT = 6_000_000;
    /** Corners taken in from the side in one frame. */
    private static final int TAKEN = 120_000;
    /** Wanted and not begun at most: what was asked for longer ago is hardly wanted now. */
    private static final int WAITING = 400;
    /** Seconds without work after which the thread is let go. */
    private static final long IDLE_MS = 4000L;

    private final Map<Long, Mesh> meshes = new LinkedHashMap<>(1024, 0.75f, true);
    private final ConcurrentLinkedQueue<Object[]> done = new ConcurrentLinkedQueue<>();
    private final Set<Long> asked = new HashSet<>();
    private final ArrayDeque<Object[]> waiting = new ArrayDeque<>();
    private final Sculptor hands = new Sculptor();
    private boolean working;
    private int corners;

    Mesh get(long key) {
        return meshes.get(key);
    }

    int size() {
        return meshes.size();
    }

    int corners() {
        return corners;
    }

    int waiting() {
        synchronized (waiting) {
            return waiting.size();
        }
    }

    /** Made here and now: for the plain ones, which take a few tenths of a millisecond. */
    Mesh now(long key, Maker maker) {
        Mesh m = maker.make(hands).mesh();
        keep(key, m);
        return m;
    }

    /** To be made when there is time; the last asked for comes first. */
    void want(long key, Maker maker) {
        if (!asked.add(key)) {
            return;
        }
        synchronized (waiting) {
            waiting.addFirst(new Object[]{key, maker});
            if (waiting.size() > WAITING) {
                asked.remove((Long) waiting.removeLast()[0]);
            }
            if (!working) {
                working = true;
                Thread t = new Thread(this::work, "flipbook");
                t.setDaemon(true);
                t.setPriority(Thread.NORM_PRIORITY - 1);
                t.start();
            } else {
                waiting.notify();
            }
        }
    }

    private void work() {
        Sculptor own = new Sculptor();
        while (true) {
            Object[] job;
            synchronized (waiting) {
                if (waiting.isEmpty()) {
                    try {
                        waiting.wait(IDLE_MS);
                    } catch (InterruptedException e) {
                        working = false;
                        return;
                    }
                }
                job = waiting.pollFirst();
                if (job == null) {
                    working = false;
                    return;
                }
            }
            Mesh m = null;
            try {
                m = ((Maker) job[1]).make(own).mesh();
            } catch (RuntimeException e) {
                java.util.logging.Logger.getLogger(Flipbook.class.getName()).log(java.util.logging.Level.WARNING, "A figure could not be made", e);
            }
            done.add(new Object[]{job[0], m});
        }
    }

    /** Thrown out, by how many pictures ago: their room is given back when nothing can be using them any more. */
    private final ArrayDeque<Object[]> spent = new ArrayDeque<>();
    private long pictures;
    private int made;

    /** For tests: how many have been made in all. */
    int made() {
        return made;
    }

    private void release(Mesh m) {
        for (VertexBuffer b : m.getBufferList()) {
            b.dispose();
            if (b.getData() != null) {
                BufferUtils.destroyDirectBuffer(b.getData());
            }
        }
    }

    /** Takes in what has been made since the last time. */
    void collect() {
        pictures++;
        while (!spent.isEmpty() && pictures - (Long) spent.peekFirst()[0] > 5) {
            release((Mesh) spent.pollFirst()[1]);
        }
        Object[] d;
        // The card takes them in when they are first drawn: not too much of that in one frame.
        int room = TAKEN;
        while (room > 0 && (d = done.poll()) != null) {
            if (d[1] != null) {
                // One that failed stays asked for, and is not tried again.
                asked.remove((Long) d[0]);
                keep((Long) d[0], (Mesh) d[1]);
                room -= ((Mesh) d[1]).getVertexCount();
            }
        }
    }

    private void keep(long key, Mesh m) {
        Mesh was = meshes.put(key, m);
        corners += m.getVertexCount() - (was == null ? 0 : was.getVertexCount());
        made++;
        if (was != null) {
            spent.add(new Object[]{pictures, was});
        }
        for (Iterator<Mesh> old = meshes.values().iterator(); corners > KEPT; ) {
            Mesh gone = old.next();
            corners -= gone.getVertexCount();
            spent.add(new Object[]{pictures, gone});
            old.remove();
        }
    }
}
