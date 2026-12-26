package com.crownandblade.audio;

import com.crownandblade.world.Dogs;
import com.crownandblade.world.Fauna;
import com.crownandblade.world.Pedlars;
import com.crownandblade.world.Posture;
import java.util.Random;

/**
 * The voices and the feet of the animals, each heard from where it stands.
 *
 * A mule's bell rings to its step, hooves drum when a herd takes fright, a
 * lamb calls and a ewe answers it, and the dogs bark where they are seen
 * barking.
 */
public final class BeastSounds {

    private static final float FAINT = 0.06f;
    /** Ticks of the leg cycle, of eight. */
    private static final float CYCLE = 8f;

    private final Random rng = new Random();
    private float bleat = 4f, answer = -1f, bell, drum;
    private float callX, callZ;

    public void update(float tpf, Fauna fauna, Iterable<Pedlars.Pedlar> pedlars, Dogs dogs, WorkSounds.Ear ear) {
        bell -= tpf;
        drum -= tpf;
        for (float[] b : dogs.drainBarks()) {
            play(Sfx.Cue.BARK, b[0], b[1], 1f, ear);
        }
        for (Pedlars.Pedlar p : pedlars) {
            Posture m = p.mulePosture;
            if (m == null || p.gone) {
                continue;
            }
            float before = m.heard;
            m.heard = m.gait;
            // It swings with each forefoot, twice a cycle.
            if (m.striding() && bell <= 0f && passed(before, m.gait, 2.2f, CYCLE / 2f)
                    && play(Sfx.Cue.MULE_BELL, p.muleX, p.muleZ, 0.75f + 0.25f * rng.nextFloat(), ear)) {
                bell = 0.16f;
            }
        }
        Fauna.Sheep loudest = null;
        float best = FAINT;
        for (Fauna.Sheep s : fauna.sheep()) {
            Posture q = s.posture;
            if (q == null) {
                continue;
            }
            float before = q.heard;
            q.heard = q.gait;
            if (s.wolf || q.show != Posture.Show.RUN || !passed(before, q.gait, 0f, CYCLE)) {
                continue;
            }
            float near = ear.near(s.x, s.z) * (s.deer ? 1f : 0.6f);
            if (near > best) {
                best = near;
                loudest = s;
            }
        }
        if (loudest != null && drum <= 0f) {
            Sfx.play(Sfx.Cue.HOOVES, best, ear.pan(loudest.x, loudest.z));
            drum = 0.22f;
        }
        bleating(tpf, fauna, ear);
    }

    private void bleating(float tpf, Fauna fauna, WorkSounds.Ear ear) {
        if (answer > 0f) {
            answer -= tpf;
            if (answer <= 0f) {
                // The nearest ewe to the lamb that called.
                Fauna.Sheep ewe = null;
                float best = 20f * 20f;
                for (Fauna.Sheep s : fauna.sheep()) {
                    float d = (s.x - callX) * (s.x - callX) + (s.z - callZ) * (s.z - callZ);
                    if (!s.deer && !s.wolf && s.adult() && d < best) {
                        best = d;
                        ewe = s;
                    }
                }
                if (ewe != null) {
                    play(Sfx.Cue.BLEAT, ewe.x, ewe.z, 0.9f, ear);
                }
            }
        }
        bleat -= tpf;
        if (bleat > 0f) {
            return;
        }
        // One of those within hearing, each as likely as the next.
        Fauna.Sheep who = null;
        int heard = 0;
        for (Fauna.Sheep s : fauna.sheep()) {
            if (!s.deer && !s.wolf && ear.near(s.x, s.z) > FAINT && rng.nextInt(++heard) == 0) {
                who = s;
            }
        }
        if (who == null) {
            bleat = 2f;
            return;
        }
        play(who.adult() ? Sfx.Cue.BLEAT : Sfx.Cue.LAMB, who.x, who.z, 1f, ear);
        if (!who.adult()) {
            callX = who.x;
            callZ = who.z;
            answer = 0.7f + rng.nextFloat() * 0.8f;
        }
        float base = Math.max(7f, 60f / heard);
        bleat = base + rng.nextFloat() * base;
    }

    private static boolean passed(float before, float now, float at, float every) {
        return now > before && Math.floor((before - at) / every) != Math.floor((now - at) / every);
    }

    private static boolean play(Sfx.Cue cue, float x, float z, float gain, WorkSounds.Ear ear) {
        float near = ear.near(x, z);
        if (near <= FAINT) {
            return false;
        }
        // Voices carry: they fall off more slowly than the tap of a tool.
        Sfx.play(cue, (float) Math.sqrt(near) * gain, ear.pan(x, z));
        return true;
    }
}
