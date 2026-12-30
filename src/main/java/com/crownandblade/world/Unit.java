package com.crownandblade.world;

/**
 * Anyone who walks, works, fights and dies: villagers, soldiers, captains.
 *
 * Holds what the renderer needs to pick a frame - what the body is doing, which
 * way it faces, how far into the motion it is - and what combat needs - health,
 * weapon, target, the beat between blows. Keeping that in one place is what
 * lets a farmer drop his hoe and fight beside a soldier under the same rules.
 */
public abstract class Unit implements java.io.Serializable {
    private static final long serialVersionUID = 1L;


    /** What the body is doing; the renderer maps it to an animation. */
    public enum Act {
        IDLE, WALK, CARRY, WORK, ATTACK, DEATH, SIT
    }

    /** Animation frames per world unit walked, matched to the baked stride. */
    public static final float FRAMES_PER_UNIT = 8f / 1.30f;

    /** Animation frames per game day for time-driven motions. */
    public static final float FRAMES_PER_DAY = 70f;

    /** Game days a corpse stays before it is reduced to bones. */
    public static final float CORPSE_DAYS = 5f;

    public float x, z;
    public int health = 100;
    public int maxHealth = 100;
    public Settlement.Weapon weapon;

    public Act act = Act.IDLE;
    public int facing;
    /** The way he is drawn turned, 0..8, catching up with {@link #facing}; negative before he is first seen. */
    public transient float turned = -1f;
    private transient Course course;
    public float animTime;

    /** Out of the player's sight in close wood; recomputed several times a second. */
    public transient boolean hidden;

    /** Combat: who is being fought, and the game days to the next blow. */
    public Unit target;
    public float attackTimer;

    /**
     * Fighting spirit, 0..1. It sinks with wounds, losses and being
     * outnumbered, rises with the captain close by and with experience;
     * below a fifth, a man runs.
     */
    public float morale = 1f;

    /** Game days left running from a fight after losing heart. */
    public float fleeDays;
    /** Game days an archer has spent stepping back from a swordsman lately. */
    public float backedOff;

    /** Game days spent making for an enemy without coming to blows. */
    float chase;
    /** Game days he will yet leave alone enemies who are out of arm's reach. */
    float chaseOff;

    /** Which way a walker is feeling along a shore: 1, -1, or 0 for not. */
    private byte slide;
    private static final double[] TURNS = {Math.PI / 4, Math.PI / 2, Math.PI * 3 / 4};

    /** Swinging at an animal, not a man: the fighting code leaves the swing alone. */
    public boolean hunting;

    /** Game days spent pressed against water; long enough, and they wade. */
    public float stuck;

    /** Negative while alive; otherwise game days since death. */
    public float deadDays = -1f;

    public abstract Faction faction();

    public boolean alive() {
        return deadDays < 0f;
    }

    /** Sets the act, restarting the motion when it changes. */
    public void setAct(Act next) {
        if (act != next) {
            act = next;
            bouts++;
            // A walk begins with the feet together, not at full stride.
            animTime = next == Act.WALK ? FEET_TOGETHER : 0f;
        }
    }

    public void face(float dx, float dz) {
        if (dx * dx + dz * dz > 1e-8f) {
            facing = direction(dx, dz);
        }
    }

    /**
     * Screen direction of a world heading: 0 toward the viewer, 2 screen
     * right, 4 away, 6 screen left. Must agree with the baker's View.
     */
    public static int direction(float dx, float dz) {
        double c = (dx + dz) * 0.70710678;
        double s = (dx - dz) * 0.70710678;
        int d = (int) Math.round(Math.atan2(s, c) / (Math.PI / 4.0));
        return ((d % 8) + 8) % 8;
    }

    /** Where in the eight ticks of a stride one foot passes the other; and again half a cycle on. */
    private static final float FEET_TOGETHER = 2.4f;

    /** What he is drawn doing, and how far into it: the old motion is finished before the new one shows. */
    public transient Act shownAct;
    public transient float shownTime;
    /** How far down on the ground he is drawn, 0 standing .. 1 sitting; below 0 before he is first drawn. */
    public transient float sunk;
    public transient boolean sunkKnown;
    /** How far into it he was when last listened to (audio.WorkSounds). */
    public transient float heard;
    /** The same of his stride (audio.Foley), below 0 when he was not walking. */
    public transient float trod = -1f;
    /** Of what is heard of him in a fight: when his blade was last out, how far his bow was drawn, and that he has hit the ground. */
    public transient float bared = -99f, drew;
    public transient boolean down;

    /**
     * Moves the drawn motion on: someone who stops brings his back foot up
     * first, and a swing is carried through before the arms come down. It
     * takes a quarter of a second at most, and only the drawing waits; a
     * fight, a fall or setting off is shown at once.
     */
    public void settle(float seconds) {
        boolean stopping = shownAct == Act.WALK && act != Act.WALK;
        boolean lowering = (shownAct == Act.ATTACK || shownAct == Act.WORK) && act != shownAct && act != Act.WALK;
        if (!(stopping || lowering) || act == Act.DEATH || act == Act.ATTACK) {
            shownAct = act;
            shownTime = animTime;
            return;
        }
        float before = shownTime;
        shownTime += seconds * (stopping ? 18f : 30f);
        // The next moment the pose is at rest: every half stride, or the
        // end of the swing.
        float step = stopping ? 4f : 8f, at = stopping ? FEET_TOGETHER : 0f;
        if (Math.floor((before - at) / step) != Math.floor((shownTime - at) / step)) {
            laying = shownAct == Act.WORK && act == Act.IDLE ? 1f : 0f;
            shownAct = act;
            shownTime = animTime;
        }
    }

    /** Eighths of a turn a second: about a fifth of a second to face about. */
    private static final float TURN_RATE = 20f;

    /**
     * Turns {@code from} toward {@code facing} the short way round, so that
     * nobody snaps from one heading to another but passes through those between.
     */
    public static float turn(float from, float facing, float seconds) {
        facing = facing >= 8f ? facing - 8f : facing;
        if (from < 0f) {
            return facing;
        }
        float d = facing - from;
        d -= 8f * Math.round(d / 8f);
        float step = TURN_RATE * seconds;
        if (Math.abs(d) <= step) {
            return facing;
        }
        float t = from + Math.signum(d) * step;
        t = t < 0f ? t + 8f : t;
        return t >= 8f ? t - 8f : t;
    }

    /** The heading to draw for a turn in progress. */
    public static int heading(float turned, int facing) {
        return turned < 0f ? facing : Math.round(turned) & 7;
    }

    /** The same to the sixteenth: 0..7 as ever, and 8 more for half way to the next (render.bake.View.facing). */
    public static int finely(float turned, int facing) {
        if (turned < 0f) {
            return facing;
        }
        int s = Math.round(turned * 2f) & 15;
        return s >> 1 | (s & 1) << 3;
    }

    /** Turns him as he is drawn: after the way he walks, or else to the way he faces. */
    public void turn(boolean walks, float seconds) {
        if (course == null) {
            course = new Course();
        }
        turned = course.turn(turned, facing, x, z, walks, seconds);
    }

    /** How often he has turned to something else, so that no two spells of work are alike. */
    private transient int bouts;

    /** What a stroke of his work is: the usual, the other way of it, or a breather that takes three. */
    public static final int USUAL = 0, OTHER = 1, BREATHER = 2;
    private static final int REST = 3;

    /**
     * Which of these he is at, {@code time} ticks into a spell of work. He
     * settles to one way of it, straightens up for a moment, and goes on the
     * other way. For drawing and hearing him only.
     */
    public int stroke(float time) {
        int h = scatter(), n = (int) (Math.max(0f, time) / 8f), round = 12 + (h >>> 3 & 3) + REST, first = 5 + (h & 3);
        int m = n % round;
        if (m >= first && m < first + REST) {
            return BREATHER;
        }
        // It is over the breather that he changes about.
        return ((n / round) + (m >= first ? 1 : 0) + (h >>> 5 & 1)) % 2 == 0 ? USUAL : OTHER;
    }

    /** Ticks into the breather he is at. */
    public float breather(float time) {
        int h = scatter(), n = (int) (Math.max(0f, time) / 8f), round = 12 + (h >>> 3 & 3) + REST, first = 5 + (h & 3);
        return time - (n - n % round + first) * 8f;
    }

    /** Ticks into {@code time} at which the way of working he is at began, and how many it lasts; not for a breather. */
    public float runStart(float time) {
        int h = scatter(), n = (int) (Math.max(0f, time) / 8f), round = 12 + (h >>> 3 & 3) + REST, first = 5 + (h & 3), m = n % round;
        return 8f * (m >= first ? n - m + first + REST : n < round ? 0 : n - m - (round - first - REST));
    }

    public float runLength(float time) {
        int h = scatter(), n = (int) (Math.max(0f, time) / 8f), round = 12 + (h >>> 3 & 3) + REST, first = 5 + (h & 3);
        return 8f * (n < first ? first : round - REST);
    }

    private int scatter() {
        // While the last stroke is carried through, it is still the spell before that counts.
        int spell = act == Act.WORK ? bouts : bouts - 1;
        int h = System.identityHashCode(this) * 0x9E3779B1 ^ spell * 0x85EBCA6B;
        return (h ^ h >>> 15) >>> 4;
    }

    /** How briskly he goes about his work, about 1: two men side by side do not keep time. */
    public float tempo() {
        return 0.90f + 0.20f * ((System.identityHashCode(this) * 0x9E3779B1 >>> 8 & 255) / 255f);
    }

    /** Drawing only: a load going up onto his shoulder or being set down, 1 just begun .. 0 done, and which. */
    public transient float hoist;
    public transient boolean hoistUp;
    /** Whether he had a load when last drawn, and when that was; and where he stood to lift it. */
    public transient boolean laden;
    public transient float drawnAt = -9f, holdX, holdZ;
    /** Laying his tool by after work, 1 just begun .. 0 done. */
    public transient float laying;
    /** Since when he has been standing about at ease, by the clock of whoever draws him; below 0 he is not. */
    public transient float stood;

    /** Advances a walking motion by distance covered. */
    public void stride(float distance) {
        animTime += distance * FRAMES_PER_UNIT;
    }

    /** Advances a timed motion. */
    public void tick(float gameDays) {
        animTime += gameDays * FRAMES_PER_DAY;
    }

    public float distanceTo(Unit o) {
        float dx = o.x - x, dz = o.z - z;
        return (float) Math.sqrt(dx * dx + dz * dz);
    }

    public float distanceTo(float px, float pz) {
        float dx = px - x, dz = pz - z;
        return (float) Math.sqrt(dx * dx + dz * dz);
    }

    // --------------------------------------------------------------- combat

    /** Reach of this unit's attack, in world units. */
    public float range() {
        return weapon == Settlement.Weapon.BOW ? 15f
                : (weapon == Settlement.Weapon.SPEAR ? 2.1f : 1.5f);
    }

    /** Damage of one landed blow. */
    public int damage() {
        if (weapon == null) {
            return 7;
        }
        switch (weapon) {
            case SWORD:
                return 19;
            case SPEAR:
                return 15;
            case BOW:
            default:
                return 11;
        }
    }

    /** Game days between blows. */
    public float interval() {
        return weapon == Settlement.Weapon.BOW ? 0.16f : 0.11f;
    }

    /** Share of every blow that armour turns aside. */
    public float armour() {
        return 0f;
    }

    // ------------------------------------------------- the blow as it is drawn

    /** Ticks of one swing, and the one at which a blade or a fist lands and an arrow leaves. */
    private static final float SWING = 8f, LANDS = 4.4f, LOOSED = 5.6f;

    /** Game days from the last blow to the next, and how many have been struck. */
    private transient float beat;
    private transient int swings;

    private float landsAt() {
        return weapon == Settlement.Weapon.BOW ? LOOSED : LANDS;
    }

    /** A blow is struck this instant, the next follows in so many game days. */
    void strike(float next) {
        attackTimer = next;
        beat = next;
        swings++;
        animTime = landsAt();
    }

    /**
     * Between two blows: he follows the last one through and winds up for
     * the next, at the pace that has it land exactly when it is struck. The
     * swing used to begin at the blow, and was seen to land half a second
     * after it was heard.
     */
    void poise() {
        float whole = beat > 0f ? beat : interval();
        animTime = landsAt() + SWING * (1f - Math.max(0f, Math.min(1f, attackTimer / whole)));
    }

    /** Whether the swing now drawn is his other blow: about two in five, never foretold by the last. */
    public boolean otherBlow() {
        return other(swings + (shownTime >= SWING ? 1 : 0));
    }

    /** Ticks into the swing at which one blow may run on into a blow of the other kind, and by which it has. */
    private static final float FLOWS = 5.6f, FLOWN = SWING + 2.88f;

    /**
     * How far he is from one blow into the next without coming back on
     * guard between them, 0..1, or below 0 when he does come back.
     */
    public float flowing() {
        if (act != Act.ATTACK || hunting || weapon == Settlement.Weapon.BOW || swings == 0 || shownTime < FLOWS
                || shownTime >= FLOWN || other(swings) == other(swings + 1)) {
            return -1f;
        }
        return (shownTime - FLOWS) / (FLOWN - FLOWS);
    }

    /** While {@link #flowing}: whether it is the other blow he comes out of. */
    public boolean flowsBack() {
        return other(swings);
    }

    /** Ticks since his blow landed, or before it lands when below 0; within half a swing either way. */
    public float sinceBlow() {
        float at = shownTime % SWING - landsAt();
        return at > SWING / 2 ? at - SWING : at < -SWING / 2 ? at + SWING : at;
    }

    /** Drawing only: how far he has come on guard, 0 at ease .. 1. */
    public transient float ready;

    private boolean other(int n) {
        int h = (n * 0x9E3779B1) ^ (System.identityHashCode(this) * 0x85EBCA6B);
        return ((h >>> 15) & 0x7fff) % 5 < 2;
    }

    /** What a blow aimed at him made him do; drawing only. */
    public static final byte STAGGER = 1, PARRY = 2;
    public transient byte reaction;
    /** How a blow took him: 0 the head snapped back, 1 doubled over, 2 thrown forward from behind. */
    public transient byte taken;
    /** How much of it is left, 1 just begun .. 0 over. */
    public transient float reacting;

    /** He turned a blow aside. */
    void parry() {
        if (alive() && (act == Act.ATTACK || act == Act.IDLE)) {
            reaction = PARRY;
            reacting = 1f;
        }
    }

    /**
     * Whether a stagger or a parry may be shown: not over his own blow as it
     * goes in, which has to be seen, nor on the move.
     */
    public boolean showsReaction() {
        if (reacting <= 0f || !alive()) {
            return false;
        }
        if (shownAct == Act.IDLE) {
            return true;
        }
        float at = shownTime % SWING - landsAt();
        return shownAct == Act.ATTACK && (at < -1.8f || at > 0.8f);
    }

    /** He was killed by a blow from in front, and lies on his back. */
    public boolean onBack;
    /** He was in the saddle when he fell. */
    public boolean unhorsed;

    protected boolean inSaddle() {
        return false;
    }

    /** Spun round and down on his side: 1 the left, 2 the right, 0 neither. */
    public byte onSide;

    /** A blow just landed: the figure blinks pale for a moment. Drawing only. */
    public transient float flash;

    /**
     * The last blow's push, for the drawing: which way the figure is
     * knocked (away from whoever it was fighting), and how much of the
     * stagger is left, 1 just struck .. 0 steady again.
     */
    public transient float recoilX, recoilZ, recoil;

    /** Applies a blow from no one in particular; true when it killed. */
    public boolean wound(int amount) {
        return wound(amount, null);
    }

    /** Applies a blow; true when it killed. */
    public boolean wound(int amount, Unit from) {
        if (!alive()) {
            return false;
        }
        if (from == null) {
            from = target;
        }
        health -= Math.max(1, Math.round(amount * (1f - armour())));
        flash = 1f;
        recoil = 1f;
        reaction = STAGGER;
        reacting = 1f;
        float rx, rz;
        if (from != null) {
            rx = x - from.x;
            rz = z - from.z;
        } else {
            double a = (System.identityHashCode(this) + health * 7919) * 0.618;
            rx = (float) Math.cos(a);
            rz = (float) Math.sin(a);
        }
        float len = (float) Math.sqrt(rx * rx + rz * rz);
        recoilX = len > 1e-3f ? rx / len : 1f;
        recoilZ = len > 1e-3f ? rz / len : 0f;
        double fa = facing * Math.PI / 4.0;
        double ahead = (recoilX * (Math.cos(fa) + Math.sin(fa)) + recoilZ * (Math.cos(fa) - Math.sin(fa))) * 0.70710678;
        int chance = (System.identityHashCode(this) * 0x9E3779B1 ^ health * 0x85EBCA6B) >>> 12 & 255;
        taken = (byte) (from != null && ahead > 0.4 ? 2 : chance < 115 ? 1 : 0);
        if (health <= 0) {
            // Driven back from the way he faced, he goes over on his back;
            // cut down from behind, on his face.
            double a = facing * Math.PI / 4.0;
            double fx = (Math.cos(a) + Math.sin(a)) * 0.70710678, fz = (Math.cos(a) - Math.sin(a)) * 0.70710678;
            double along = recoilX * fx + recoilZ * fz;
            onBack = from != null && (Math.abs(along) < 0.3 ? (System.identityHashCode(this) & 1) == 0 : along < 0);
            // From the flank he goes over to the far side; and a blow from in front spins some men round.
            double across = recoilX * fz - recoilZ * fx;
            onSide = (byte) (from != null && Math.abs(along) < 0.45 ? (across > 0 ? 1 : 2) : chance < 46 ? 1 + (chance & 1) : 0);
            unhorsed = inSaddle();
            health = 0;
            deadDays = 0f;
            target = null;
            setAct(Act.DEATH);
            return true;
        }
        return false;
    }

    /**
     * Walks toward a point; returns the distance actually covered.
     *
     * Water stops anyone without a boat. A blocked step is simply not taken,
     * which is enough for open country - the map has no walls, only shores.
     */
    /** How far to either side a walker looks for a path, in radians. */
    private static final float PATH_LOOK = 0.45f;

    /** Whether this walker drifts onto worn paths; soldiers keep their ranks. */
    protected boolean followsPaths() {
        return false;
    }

    /** Path wear three units ahead, turned {@code angle} off the heading. */
    private float probe(Tracks tracks, float ux, float uz, float angle) {
        float c = (float) Math.cos(angle), sn = (float) Math.sin(angle);
        float px = x + (ux * c - uz * sn) * 3f, pz = z + (ux * sn + uz * c) * 3f;
        int cx = (int) (px / Tracks.CELL), cz = (int) (pz / Tracks.CELL);
        if (cx < 0 || cz < 0 || cx >= Tracks.SIZE || cz >= Tracks.SIZE) {
            return 0f;
        }
        return tracks.wearAt(cx, cz);
    }

    public float walkToward(BattleMap map, float tx, float tz, float speed, float gameDays,
                            float stopAt, boolean canSwim) {
        float dx = tx - x, dz = tz - z;
        float dist = (float) Math.sqrt(dx * dx + dz * dz);
        if (dist <= stopAt) {
            return 0f;
        }
        Tracks tracks = map.tracks();
        // A bog drags at every step; a road over it only half as much - it
        // is still mud - and a causeway not at all.
        float going = tracks.roadAt(x, z) >= Tracks.ROAD_CROWN ? 1f - 0.25f * map.marshAt(x, z) : map.going(x, z);
        float step = Math.min(dist - stopAt * 0.5f, speed * tracks.pace(x, z) * going * gameDays);
        if (step <= 0f) {
            return 0f;
        }
        // Far from the goal, people drift onto a worn path running their way,
        // as anyone would rather walk a path than wade through grass. The
        // paths that get used get worn deeper, so a village's tracks gather
        // into a few real footpaths instead of a fan of straight lines.
        if (followsPaths() && dist > 10f) {
            float ux = dx / dist, uz = dz / dist;
            float wl = probe(tracks, ux, uz, -PATH_LOOK);
            float wc = probe(tracks, ux, uz, 0f);
            float wr = probe(tracks, ux, uz, PATH_LOOK);
            float turn = PATH_LOOK * (wr - wl) / (wl + wc + wr + 0.2f);
            if (turn != 0f) {
                float c = (float) Math.cos(turn), sn = (float) Math.sin(turn);
                float rx = dx * c - dz * sn, rz = dx * sn + dz * c;
                dx = rx;
                dz = rz;
            }
        }
        float nx = x + dx / dist * step;
        float nz = z + dz / dist * step;
        // Someone held at a shore for a while wades the shallows rather than
        // standing there for ever: a stream a coarse route missed should cost
        // a soaking, not the campaign.
        if (!canSwim && stuck > 0.3f && wadeable(map, nx, nz)) {
            canSwim = true;
        }
        // Once in the water, out is always allowed: whoever waded into a pond
        // swims the last of it rather than freezing at its deep middle.
        if (!canSwim && map.isWater(Math.round(x), Math.round(z))) {
            canSwim = true;
        }
        if (!passable(map, nx, nz, canSwim)) {
            // Feel along the shore: turn a little, then more, keeping to the
            // side chosen first. Alternating sides each step is what made
            // walkers jitter for ever at the tip of a stream.
            float ux = dx / dist, uz = dz / dist;
            boolean found = false;
            int first = slide != 0 ? slide : 1;
            outer:
            for (double turn : TURNS) {
                for (int k = 0; k < 2; k++) {
                    int side = k == 0 ? first : -first;
                    double a = turn * side;
                    float c = (float) Math.cos(a), sn = (float) Math.sin(a);
                    float sx = x + (ux * c - uz * sn) * step, sz = z + (ux * sn + uz * c) * step;
                    if (passable(map, sx, sz, canSwim)) {
                        nx = sx;
                        nz = sz;
                        slide = (byte) side;
                        found = true;
                        break outer;
                    }
                }
            }
            if (!found) {
                stuck += gameDays;
                return 0f;
            }
        } else {
            slide = 0;
        }
        face(nx - x, nz - z);
        float ox = x, oz = z;
        x = nx;
        z = nz;
        stride(step);
        if (!map.isWater(Math.round(x), Math.round(z))) {
            stuck = Math.max(0f, stuck - gameDays);
            tracks.tread(ox, oz, x, z);
        }
        return step;
    }

    // ------------------------------------------------------------- routes

    /** Where the current route leads, and its waypoints; null when walking straight. */
    private float routeGoalX = Float.NaN, routeGoalZ = Float.NaN;
    private java.util.List<float[]> route;
    private int routeAt;
    /** Game days before a moving goal may cost another search. */
    private float routeAge;

    /**
     * Walks toward a point the way a person would: straight when the way is
     * dry, round the pond when it is not. A goal that lies in water is moved
     * to the nearest dry ground, so nobody ends up standing in a lake.
     */
    public float walkRouted(BattleMap map, Pathfinder paths, float tx, float tz, float speed,
                            float gameDays, float stopAt, boolean canSwim) {
        if (paths == null || canSwim) {
            route = null;
            return walkToward(map, tx, tz, speed, gameDays, stopAt, canSwim);
        }
        if (!passable(map, tx, tz, false)) {
            float[] dry = dryNear(map, tx, tz);
            if (dry != null) {
                tx = dry[0];
                tz = dry[1];
            }
        }
        routeAge += gameDays;
        boolean moved = Float.isNaN(routeGoalX)
                || Math.abs(tx - routeGoalX) + Math.abs(tz - routeGoalZ) > 3f;
        if (moved && routeAge > (route == null ? 0.04f : 0.25f)) {
            routeGoalX = tx;
            routeGoalZ = tz;
            routeAge = 0f;
            float[] shun = shunned();
            route = shun == null && paths.clear(x, z, tx, tz) ? null : paths.route(x, z, tx, tz, shun);
            routeAt = 0;
        }
        if (route == null || routeAt >= route.size()) {
            return walkToward(map, tx, tz, speed, gameDays, stopAt, false);
        }
        float[] w = route.get(routeAt);
        boolean last = routeAt == route.size() - 1;
        if (last) {
            w = new float[]{tx, tz};
        }
        float step = walkToward(map, w[0], w[1], speed, gameDays, last ? stopAt : 0f, false);
        if (!last && (step <= 0f || Math.abs(w[0] - x) + Math.abs(w[1] - z) < 1.2f)) {
            // Reached, or a waypoint on a wet cell edge that cannot be stood
            // on: either way, on to the next one.
            routeAt++;
            if (step <= 0f) {
                return walkRouted(map, paths, tx, tz, speed, gameDays, stopAt, false);
            }
        }
        return step;
    }

    /** A place this walker's routes go round, {x, z}; null for none. */
    protected float[] shunned() {
        return null;
    }

    /** Forgets the route, e.g. when the walker is set somewhere new. */
    public void clearRoute() {
        route = null;
        routeGoalX = Float.NaN;
    }

    /** The nearest dry spot to a point in water, or null within a short search. */
    public static float[] dryNear(BattleMap map, float x, float z) {
        for (int r = 1; r <= 12; r++) {
            for (int k = 0; k < 8 * r; k++) {
                double a = k * Math.PI * 2 / (8 * r);
                float px = x + (float) Math.cos(a) * r, pz = z + (float) Math.sin(a) * r;
                if (passable(map, px, pz, false)) {
                    return new float[]{px, pz};
                }
            }
        }
        return null;
    }

    /** Water shallow enough to cross on foot: anything but the deeps. */
    public static boolean wadeable(BattleMap map, float px, float pz) {
        int max = BattleMap.VERTS - 1;
        int ix = Math.round(px), iz = Math.round(pz);
        if (ix < 1 || iz < 1 || ix > max - 1 || iz > max - 1) {
            return false;
        }
        return map.terrain(ix, iz) != WorldMap.Terrain.DEEP;
    }

    public static boolean passable(BattleMap map, float px, float pz, boolean canSwim) {
        int max = BattleMap.VERTS - 1;
        if (px < 1f || pz < 1f || px > max - 1f || pz > max - 1f) {
            return false;
        }
        return canSwim || !map.isWater(Math.round(px), Math.round(pz));
    }
}
