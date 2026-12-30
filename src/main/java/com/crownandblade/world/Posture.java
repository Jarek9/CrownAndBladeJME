package com.crownandblade.world;

/**
 * How a beast is seen to hold itself, from one frame to the next.
 *
 * The world only knows whether an animal is walking, feeding or resting. This
 * turns that into motion without jumps: legs finish their step before they
 * stop, a head goes down to the grass and comes up again, a sheep lies down
 * knees first and gets up before it walks away. It is for show, kept in
 * seconds of real time, and never saved.
 */
public final class Posture {

    /** What to draw; the frames of each are described in render.bake.Animals.Anim. */
    public enum Show { WALK, RUN, GRAZE, IDLE, DOWN, LIE, SHAKE, HABIT }

    /** Steps in going down, in a look to one side, and in lowering the head. */
    private static final int DOWN = 6, LOOK = 4, LOWER = 4, FEED = 8;
    /** Seconds one mood lasts: feeding, looking about. */
    private static final float SPELL = 4.5f;
    /** Ticks and seconds in shaking itself; ticks of getting to the habit of its kind and in one round of it, and seconds for each. */
    private static final float SHAKE = 8f, SHAKES = 0.95f, WAY = 8f, ROUND = 16f, WAYS = 0.55f, ROUNDS = 1.3f;

    public Show show = Show.IDLE;
    /** Ticks into it, of the leg cycle for a gait; there may be several pictures to a tick. */
    public float at;
    /** The leg cycle, in its eight ticks; and as last listened to (audio.BeastSounds). */
    public float gait, heard;

    private final int seed;
    private float clock;
    private boolean striding;
    /** How far it is down on the ground, its head down in the grass, turned aside and asleep. */
    private float lying, low, turn, sleep, lain;
    /** How quick the rounds of its habit are: a dog scratches fast, a wolf stretches once and slowly. Set by whoever draws it. */
    public float pace = 1f;
    /** Shaking itself or at its habit, seconds since it began, and in which spell it last was. */
    private Show antic;
    private float through;
    private int since = -1;
    /** Rained upon: it shakes itself oftener. Set by whoever draws it. */
    public boolean wet;
    private boolean shook;

    public Posture(int seed) {
        this.seed = seed;
        clock = Math.floorMod(seed * 31, 97);
    }

    /** Whether it is on its feet and moving them. */
    public boolean striding() {
        return striding;
    }

    /** Head down in the grass, not on the way there. */
    public boolean feeding() {
        return show == Show.GRAZE && low >= 1f;
    }

    /** Whether it has begun to shake itself since this was last asked. */
    public boolean shook() {
        boolean was = shook;
        shook = false;
        return was;
    }

    private void begin(Show what) {
        antic = what;
        through = 0f;
        shook |= what == Show.SHAKE;
    }

    /** Seconds until it leaves off, in whole rounds, about as long whatever the pace. */
    private float enough() {
        return WAYS + Math.max(1, Math.round(2 * pace)) * ROUNDS / pace;
    }

    /** Shows it as far as it has got; false once it is over. */
    private boolean act() {
        show = antic;
        if (antic == Show.SHAKE) {
            at = through / SHAKES * SHAKE;
            return through < SHAKES;
        }
        float leave = enough();
        if (through < WAYS) {
            at = through / WAYS * WAY;
        } else if (through < leave) {
            at = WAY + (through - WAYS) * pace / ROUNDS % 1f * ROUND;
        } else {
            // Out of it the way it came.
            at = Math.max(0f, 1f - (through - leave) / WAYS) * (WAY - 0.01f);
        }
        return through < leave + WAYS;
    }

    /** On its feet entirely, or near enough to walk away. */
    public boolean standing() {
        return lying <= 0f;
    }

    /**
     * @param seconds since the last frame
     * @param ticks   of the leg cycle covered since then, by the ground walked
     * @param rest    whether it wants to lie down
     * @param feed    share of its time standing that it spends with its head down
     */
    public void update(float seconds, boolean moving, boolean running, float ticks, boolean rest, float feed) {
        clock += seconds;
        if (moving && lying > 0f) {
            // Up in a hurry.
            lying = Math.max(0f, lying - seconds * 4f);
        }
        if (moving && antic != null) {
            // Off its haunches first, in a hurry; a shake is simply dropped.
            float leave = enough();
            if (through < leave) {
                through = through < WAYS ? leave + WAYS - through : leave;
            }
            through += seconds * 3.5f;
            if (antic != Show.SHAKE && act()) {
                return;
            }
            antic = null;
        }
        if (moving) {
            low = 0f;
            turn = 0f;
            sleep = 0f;
            lain = 0f;
            if (!striding) {
                striding = true;
                gait = 0f;
                heard = 0f;
            } else {
                gait += Math.max(0f, Math.min(4f, ticks));
            }
        } else if (striding) {
            // On to the end of the step, instead of freezing with a leg in the air.
            float before = gait;
            gait += seconds * 14f;
            if (Math.floor(before / 4f) != Math.floor(gait / 4f)) {
                striding = false;
            }
        }
        if (lying > 0f && moving) {
            down();
            return;
        }
        if (striding) {
            show = running ? Show.RUN : Show.WALK;
            at = gait;
            return;
        }

        if (antic != null) {
            through += seconds;
            if (act()) {
                return;
            }
            antic = null;
        }

        int spell = (int) Math.floor(clock / SPELL);
        float into = clock / SPELL - spell;
        int dice = mix(spell);
        if (rest) {
            low = Math.max(0f, low - seconds * 2.5f);
            turn = toward(turn, 0f, seconds * 3f);
            if (low <= 0f && turn == 0f) {
                lying = Math.min(1f, lying + seconds * 0.9f);
            }
        } else if (lying > 0f) {
            sleep = Math.max(0f, sleep - seconds * 2f);
            if (sleep <= 0f) {
                lying = Math.max(0f, lying - seconds * 1.3f);
                if (lying <= 0f && (dice >> 5 & 3) != 0) {
                    // Up, and the straw out of its coat.
                    since = spell;
                    begin(Show.SHAKE);
                    act();
                    return;
                }
            }
        }
        if (lying >= 1f) {
            lain += seconds;
            boolean asleep = rest && lain > 5f && (dice & 3) != 0;
            sleep = toward(sleep, asleep ? 1f : 0f, seconds * 0.8f);
            show = Show.LIE;
            at = sleep > 0.1f ? 4f + sleep * 3.99f : clock * 3.2f % 4f;
            return;
        }
        lain = 0f;
        if (lying > 0f) {
            down();
            return;
        }
        boolean feeding = !rest && (dice & 255) < feed * 255f;
        if (feeding && turn == 0f) {
            low = Math.min(1f, low + seconds * 1.8f);
        } else {
            low = Math.max(0f, low - seconds * 2.2f);
        }
        if (low > 0f) {
            show = Show.GRAZE;
            at = low < 1f ? low * (LOWER - 0.01f) : LOWER + clock * 5f % FEED;
            return;
        }
        // Head up: a look to one side, held, and back.
        int whim = dice >> 12 & 15;
        if (!rest && turn == 0f && since != spell && (whim < 6 || wet && whim < 12)) {
            since = spell;
            begin(whim < 2 || whim > 5 ? Show.SHAKE : Show.HABIT);
            act();
            return;
        }
        int side = (dice >> 8) % 3 - 1;
        turn = toward(turn, feeding || rest || into > 0.6f ? 0f : side, seconds * 3.5f);
        show = Show.IDLE;
        float k = Math.abs(turn) * (LOOK - 0.51f);
        at = turn < 0f ? LOOK + k : k;
    }

    private void down() {
        show = Show.DOWN;
        at = lying * (DOWN - 0.01f);
    }

    private static float toward(float from, float to, float by) {
        return from < to ? Math.min(to, from + by) : Math.max(to, from - by);
    }

    /** A die thrown once a spell, the same for the whole of it. */
    private int mix(int spell) {
        int h = spell * 0x9E3779B1 ^ seed * 0x85EBCA77;
        h ^= h >>> 15;
        h *= 0xC2B2AE3D;
        h ^= h >>> 13;
        return h & 0x7fffffff;
    }
}
