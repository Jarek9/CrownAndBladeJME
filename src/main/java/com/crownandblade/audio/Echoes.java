package com.crownandblade.audio;

import com.crownandblade.world.BattleMap;

/**
 * Where the land answers back: the walls round a listening point that send
 * an echo, for {@link Sfx#setEcho}.
 */
public final class Echoes {

    private static final int ECHO_DIRECTIONS = 16;
    private static final float ECHO_REACH = 170f;
    private static final float SPEED_OF_SOUND = 343f;

    private Echoes() {
    }

    /**
     * Listens for walls round the middle of the view: walks out along
     * sixteen bearings until the ground stands up steeply well above the
     * listener - a cliff, a valley side, a crag - and keeps the strongest
     * few as echoes. Taller and nearer walls answer louder; the time is
     * there and back at the speed of sound. Two walls facing each other
     * across a valley pass the sound between them once more.
     */
    public static void survey(BattleMap map, float fx, float fz, float[] echoProfile) {
        float[] echoGain = new float[ECHO_DIRECTIONS];
        float[] echoRange = new float[ECHO_DIRECTIONS];
        float h0 = map.groundAt(fx, fz);
        int max = BattleMap.VERTS - 1;
        for (int d = 0; d < ECHO_DIRECTIONS; d++) {
            echoGain[d] = 0f;
            double a = d * Math.PI * 2.0 / ECHO_DIRECTIONS;
            float dx = (float) Math.cos(a), dz = (float) Math.sin(a);
            float prev = h0;
            for (float r = 10f; r <= ECHO_REACH; r += 5f) {
                float x = fx + dx * r, z = fz + dz * r;
                if (x < 0f || z < 0f || x > max || z > max) {
                    break;
                }
                float h = map.groundAt(x, z);
                float rise = h - h0;
                // A face, not a long gentle slope: steep here and well up.
                if (rise >= 12f && h - prev >= 3f) {
                    float beyond = map.groundAt(Math.max(0f, Math.min(max, x + dx * 15f)),
                            Math.max(0f, Math.min(max, z + dz * 15f))) - h0;
                    float tall = Math.min(1f, (Math.max(rise, beyond) - 8f) / 26f);
                    echoGain[d] = 0.55f * tall * (1f - r / (ECHO_REACH + 20f));
                    echoRange[d] = r;
                    break;
                }
                prev = h;
            }
        }
        java.util.Arrays.fill(echoProfile, 0f);
        int[] chosen = new int[Sfx.REFLECTIONS];
        int found = 0;
        boolean[] used = new boolean[ECHO_DIRECTIONS];
        while (found < 2) {
            int best = -1;
            for (int d = 0; d < ECHO_DIRECTIONS; d++) {
                if (!used[d] && echoGain[d] > 0.03f && (best < 0 || echoGain[d] > echoGain[best])) {
                    best = d;
                }
            }
            if (best < 0) {
                break;
            }
            // One wall is one echo: its neighbouring bearings see the same face.
            for (int k = -2; k <= 2; k++) {
                used[(best + k + ECHO_DIRECTIONS) % ECHO_DIRECTIONS] = true;
            }
            chosen[found++] = best;
        }
        for (int i = 0; i < found; i++) {
            int d = chosen[i];
            double a = d * Math.PI * 2.0 / ECHO_DIRECTIONS;
            echoProfile[i * 3] = 2f * echoRange[d] / SPEED_OF_SOUND;
            echoProfile[i * 3 + 1] = echoGain[d];
            // Screen right in the world is (1, 0, -1) / sqrt 2.
            echoProfile[i * 3 + 2] = (float) ((Math.cos(a) - Math.sin(a)) * 0.70710678);
        }
        if (found == 2) {
            int d0 = chosen[0], d1 = chosen[1];
            int apart = Math.abs(d0 - d1);
            apart = Math.min(apart, ECHO_DIRECTIONS - apart);
            if (apart >= ECHO_DIRECTIONS * 3 / 8) {
                // A valley: the far wall hears the near one's answer too.
                echoProfile[6] = echoProfile[0] + echoProfile[3];
                echoProfile[7] = Math.min(0.35f, echoGain[d0] * echoGain[d1] * 1.6f);
                echoProfile[8] = (echoProfile[2] + echoProfile[5]) * 0.5f;
            }
        }
    }
}
