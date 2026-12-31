package com.crownandblade.render;

import com.crownandblade.world.Course;
import com.crownandblade.world.Settlement;
import com.crownandblade.world.Unit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The men at work on a bridge, a causeway or a mill: one hammering where it
 * is going up, one squaring a beam on its trestles, one going to and fro
 * with a log from the stack.
 *
 * Like the builders by a house they are nobody the village counts; what it
 * has laid by is laid by whether anybody is looking or not.
 */
final class Crews {

    static final class Gang {
        final int look;
        /** The dress is his village's. */
        Settlement village;
        BridgeMesh.Work work;
        /** How far they are there, 0..1, and how long they have been at it. */
        float there, struck;
        /** The carrier: how far he is on his way, how long he has stood at the end of it, and whether he is going back. */
        float gone, stands = LIFTS, walked, turned = -1f;
        boolean back;
        final Course course = new Course();
        float x, y, z;
        int facing;
        boolean walking;

        Gang(int look) {
            this.look = look;
        }
    }

    /** Seconds it takes to get a log onto the shoulder, or off it. */
    static final float LIFTS = 1.3f;
    private static final float LADEN = 1.25f, EMPTY = 1.6f;

    private final Map<Long, Gang> gangs = new HashMap<>();

    /** @param idle night, or weather nobody works in */
    List<Gang> update(List<BridgeMesh.Work> works, float seconds, boolean idle) {
        Set<Long> now = new HashSet<>();
        List<Gang> out = new ArrayList<>();
        for (BridgeMesh.Work w : works) {
            if (w.share >= 1f) {
                continue;
            }
            long key = w.village.id * 8L + w.kind;
            now.add(key);
            Gang g = gangs.computeIfAbsent(key, k -> new Gang(w.village.id * 5 + w.kind * 3));
            g.work = w;
            g.village = w.village;
            Settlement s = w.village;
            step(g, seconds, !idle && s.population() > 0 && s.alarm <= 0f && s.feastLeft <= 0f && s.sickDays <= 0f);
            out.add(g);
        }
        gangs.keySet().retainAll(now);
        return out;
    }

    private static void step(Gang g, float seconds, boolean on) {
        g.there = Math.max(0f, Math.min(1f, g.there + (on ? seconds : -seconds) * 0.8f));
        g.struck += seconds;
        List<float[]> way = g.work.haul;
        if (way.size() < 2) {
            return;
        }
        float all = 0f;
        for (int k = 1; k < way.size(); k++) {
            all += far(way.get(k - 1), way.get(k));
        }
        g.walking = false;
        // The way grows longer as the work goes on; he simply has farther to go.
        g.gone = Math.min(g.gone, all);
        if (g.back ? g.gone > 0f : g.gone < all && g.stands <= 0f || g.gone > 0f && g.gone < all) {
            float d = Math.min(seconds * (g.back ? EMPTY : LADEN), g.back ? g.gone : all - g.gone);
            g.gone += g.back ? -d : d;
            if (g.back ? g.gone < 1e-4f : all - g.gone < 1e-4f) {
                g.gone = g.back ? 0f : all;
            }
            g.walked += d;
            g.walking = true;
            if (g.back ? g.gone <= 0f : g.gone >= all) {
                g.stands = LIFTS;
            }
        } else {
            g.stands -= seconds;
            if (g.stands <= 0f) {
                // The log is up on his shoulder, or it is down.
                g.back = g.gone >= all;
                if (g.gone <= 0f) {
                    g.gone = 1e-3f;
                } else {
                    g.gone = all - 1e-3f;
                }
            }
        }
        float left = g.gone;
        for (int k = 1; k < way.size(); k++) {
            float[] a = way.get(k - 1), b = way.get(k);
            float len = far(a, b);
            if (left <= len || k == way.size() - 1) {
                float t = len < 1e-4f ? 0f : Math.min(1f, left / len);
                g.x = a[0] + (b[0] - a[0]) * t;
                g.y = a[1] + (b[1] - a[1]) * t;
                g.z = a[2] + (b[2] - a[2]) * t;
                if (g.walking && len > 1e-3f) {
                    float s = g.back ? -1f : 1f;
                    g.facing = Unit.direction((b[0] - a[0]) * s, (b[2] - a[2]) * s);
                }
                break;
            }
            left -= len;
        }
    }

    private static float far(float[] a, float[] b) {
        return (float) Math.hypot(b[0] - a[0], b[2] - a[2]);
    }
}
