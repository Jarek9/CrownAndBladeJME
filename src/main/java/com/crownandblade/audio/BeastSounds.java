package com.crownandblade.audio;

import com.crownandblade.world.Dogs;
import com.crownandblade.world.Fauna;
import com.crownandblade.world.Mounts;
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

    public void update(float tpf, Fauna fauna, Iterable<Pedlars.Pedlar> pedlars, Dogs dogs, Mounts mounts, WorkSounds.Ear ear) {
        riding(tpf, mounts, ear);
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
        roaring(tpf, fauna, ear);
        cropping(tpf, fauna, pedlars, mounts, ear);
    }

    private float crop, close = 1f;

    /** How much of the smallest sounds is heard from where the camera is, 0..1 (Foley.nearness). */
    public void setClose(float value) {
        close = value;
    }

    /** Grass torn by the nearest of those that graze; heard only from close by, one mouthful at a time. */
    private void cropping(float tpf, Fauna fauna, Iterable<Pedlars.Pedlar> pedlars, Mounts mounts, WorkSounds.Ear ear) {
        crop -= tpf;
        if (crop > 0f) {
            return;
        }
        float best = 0.30f, x = 0f, z = 0f;
        for (Fauna.Sheep s : fauna.sheep()) {
            float near = s.wolf || !feeds(s.posture) ? 0f : ear.near(s.x, s.z);
            if (near > best) {
                best = near;
                x = s.x;
                z = s.z;
            }
        }
        for (Mounts.Mount m : mounts.all()) {
            float near = m.gone || !feeds(m.posture) ? 0f : ear.near(m.x, m.z);
            if (near > best) {
                best = near;
                x = m.x;
                z = m.z;
            }
        }
        for (Pedlars.Pedlar p : pedlars) {
            float near = p.gone || !feeds(p.mulePosture) ? 0f : ear.near(p.muleX, p.muleZ);
            if (near > best) {
                best = near;
                x = p.muleX;
                z = p.muleZ;
            }
        }
        if (best > 0.30f) {
            Sfx.play(Sfx.Cue.CROP, best * close, ear.pan(x, z));
        }
        crop = 0.45f + 0.9f * rng.nextFloat();
    }

    private static boolean feeds(Posture p) {
        return p != null && p.feeding();
    }

    /** Seconds a stag stands roaring. */
    public static final float ROAR = 2.6f;
    /** How far off another will take it up, and how much it carries: well past the edge of the view. */
    private static final float RIVAL = 120f;

    private float rut, roar = 6f, reply = -1f;
    private Fauna.Sheep roared;
    private final java.util.List<Fauna.Sheep> roars = new java.util.ArrayList<>();

    /** How much the stags have a mind to roar, 0..1: in autumn, most of all at night and at daybreak. */
    public void setRut(float mood) {
        rut = mood;
    }

    /** Stags that have begun to roar since the last call. */
    public java.util.List<Fauna.Sheep> drainRoars() {
        java.util.List<Fauna.Sheep> out = new java.util.ArrayList<>(roars);
        roars.clear();
        return out;
    }

    private void roaring(float tpf, Fauna fauna, WorkSounds.Ear ear) {
        for (Fauna.Sheep s : fauna.sheep()) {
            if (s.roar > 0f) {
                s.roar = s.moving ? 0f : s.roar - tpf;
            }
        }
        if (rut <= 0f) {
            return;
        }
        if (reply > 0f) {
            reply -= tpf;
            if (reply <= 0f && roared != null) {
                Fauna.Sheep other = null;
                float best = RIVAL;
                for (Fauna.Sheep s : fauna.sheep()) {
                    float d = (float) Math.hypot(s.x - roared.x, s.z - roared.z);
                    if (s != roared && ready(s) && d < best) {
                        best = d;
                        other = s;
                    }
                }
                roar(other, ear);
            }
        }
        roar -= tpf * rut;
        if (roar > 0f) {
            return;
        }
        // One of those in or near the view.
        Fauna.Sheep who = null;
        int heard = 0;
        for (Fauna.Sheep s : fauna.sheep()) {
            if (ready(s) && ear.near(s.x, s.z) > 0f && rng.nextInt(++heard) == 0) {
                who = s;
            }
        }
        if (who == null) {
            roar = 1.5f;
            return;
        }
        roar(who, ear);
        roared = who;
        reply = 3.5f + rng.nextFloat() * 3f;
        roar = 14f + rng.nextFloat() * 18f;
    }

    /** On its feet and at leisure. */
    private static boolean ready(Fauna.Sheep s) {
        return s.stag() && !s.moving && !s.hunted && s.fleeing <= 0f && s.roar <= 0f && s.posture != null
                && s.posture.standing() && !s.posture.striding();
    }

    private void roar(Fauna.Sheep s, WorkSounds.Ear ear) {
        if (s == null) {
            return;
        }
        s.roar = ROAR;
        roars.add(s);
        // It carries: even at the edge of the view it is no whisper.
        Sfx.play(Sfx.Cue.STAG, 0.22f + 0.78f * (float) Math.sqrt(ear.near(s.x, s.z)), ear.pan(s.x, s.z));
    }

    private float hoof, neigh = 12f;

    /** The lords' horses: two beats to the trot, a rolling three to the canter, and now and then a voice. */
    private void riding(float tpf, Mounts mounts, WorkSounds.Ear ear) {
        hoof -= tpf;
        neigh -= tpf;
        Mounts.Mount loudest = null;
        float best = FAINT;
        boolean canter = false;
        for (Mounts.Mount m : mounts.all()) {
            if (m.gone) {
                continue;
            }
            Posture q = m.posture;
            float before = q.heard;
            q.heard = q.gait;
            boolean run = q.show == Posture.Show.RUN;
            if (q.striding() && passed(before, q.gait, 0f, run ? CYCLE : CYCLE / 2f)) {
                float near = ear.near(m.x, m.z);
                if (near > best) {
                    best = near;
                    loudest = m;
                    canter = run;
                }
            }
        }
        if (loudest != null && hoof <= 0f) {
            Sfx.play(canter ? Sfx.Cue.HOOVES : Sfx.Cue.TROT, best * (canter ? 1f : 0.8f), ear.pan(loudest.x, loudest.z));
            hoof = 0.13f;
        }
        for (float[] at : mounts.drainSaddles()) {
            play(Sfx.Cue.SADDLE, at[0], at[1], 1f, ear);
        }
        for (float[] at : mounts.drainCries()) {
            if (play(Sfx.Cue.NEIGH, at[0], at[1], 1f, ear)) {
                neigh = 20f + rng.nextFloat() * 30f;
            }
        }
        if (neigh <= 0f) {
            neigh = 25f + rng.nextFloat() * 40f;
            for (Mounts.Mount m : mounts.all()) {
                if (!m.gone && !m.posture.striding() && ear.near(m.x, m.z) > 0.2f) {
                    play(Sfx.Cue.NEIGH, m.x, m.z, 0.6f, ear);
                    break;
                }
            }
        }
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
