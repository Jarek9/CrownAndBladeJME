package com.crownandblade.render;

import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Settlement;
import com.crownandblade.world.Settlements;
import com.crownandblade.world.Unit;
import com.crownandblade.world.VillageMask;
import com.crownandblade.world.Warband;
import com.jme3.math.Vector4f;

/**
 * Corn and bushes give way to whoever goes through them, and stand up again
 * behind him.
 *
 * A short list of places where the plants are pushed aside just now, which
 * the shader reads for every one of them (Sprite.vert). A place stays where
 * it is; someone walking makes a new one every half pace, and those behind
 * him spring back one after another, so he leaves a wake that closes.
 */
public final class Parting {

    /** Must be as many as in Sprite.vert. */
    static final int MOST = 24;
    /** Paces between two places, and seconds for one to close. */
    private static final float APART = 0.60f, CLOSES = 1.7f;
    /** The height of the view above which it is too small to see. */
    private static final float HIGHEST = 75f;

    private final Vector4f[] sent = new Vector4f[MOST];
    private final float[] x = new float[MOST], z = new float[MOST], much = new float[MOST];
    private final boolean[] held = new boolean[MOST];
    private int many;

    public Parting() {
        for (int i = 0; i < MOST; i++) {
            sent[i] = new Vector4f();
        }
    }

    public void update(float tpf, Settlements settlements, Iterable<Warband> bands, float fx, float fz, float zoom) {
        for (int i = 0; i < MOST; i++) {
            held[i] = false;
        }
        if (zoom < HIGHEST) {
            VillageMask mask = settlements.mask();
            float reach = zoom * 1.8f;
            for (Warband b : bands) {
                if (!b.alive() || Math.abs(b.x() - fx) > reach + 30f || Math.abs(b.z() - fz) > reach + 30f) {
                    continue;
                }
                press(b.captain, mask, fx, fz, reach);
                for (Warband.Soldier s : b.soldiers()) {
                    if (!s.hidden) {
                        press(s, mask, fx, fz, reach);
                    }
                }
            }
            for (Settlement s : settlements.all()) {
                if (Math.abs(s.x - fx) > reach + 90f || Math.abs(s.z - fz) > reach + 90f) {
                    continue;
                }
                for (Settlement.Villager v : s.villagers) {
                    press(v, mask, fx, fz, reach);
                }
            }
        }
        many = 0;
        for (int i = 0; i < MOST; i++) {
            much[i] = held[i] ? Math.min(1f, much[i] + tpf * 7f) : much[i] - tpf / CLOSES;
            if (much[i] > 0f) {
                // Springs back quickly at first and settles slowly.
                sent[many++].set(x[i], z[i], much[i] * much[i] * (3f - 2f * much[i]), 0f);
            }
        }
    }

    private void press(Unit u, VillageMask mask, float fx, float fz, float reach) {
        if (!u.alive() || Math.abs(u.x - fx) > reach || Math.abs(u.z - fz) > reach || u.x < 0f || u.z < 0f
                || u.x > BattleMap.VERTS - 1 || u.z > BattleMap.VERTS - 1) {
            return;
        }
        // Those in a field first; anyone else only while there are places to spare.
        boolean field = mask != null && mask.tilled(u.x, u.z) > 0.25f;
        int least = -1;
        for (int i = 0; i < MOST; i++) {
            float dx = x[i] - u.x, dz = z[i] - u.z;
            if (much[i] > 0f && dx * dx + dz * dz < APART * APART) {
                held[i] = true;
                return;
            }
            if (!held[i] && (least < 0 || much[i] < much[least])) {
                least = i;
            }
        }
        if (least < 0 || much[least] > (field ? 0.7f : 0f)) {
            return;
        }
        x[least] = u.x;
        z[least] = u.z;
        much[least] = 0.02f;
        held[least] = true;
    }

    Vector4f[] places() {
        return sent;
    }

    int many() {
        return many;
    }

    /** Hands the places to the plants' materials. */
    public void apply() {
        FrameBatch.press(sent, many);
    }
}
