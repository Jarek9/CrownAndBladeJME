package com.crownandblade.world;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Fighting: who strikes whom, villages that resist or yield, fire and the dead.
 *
 * Every fighter runs the same small loop - keep a target while it is valid,
 * find the nearest hostile when it is not, close to weapon range, strike on a
 * beat. Hostility is the interesting part, because it is where the posture
 * lives: a passive band never strikes first, a neutral one fights only those
 * who take up arms against it, an aggressive one kills whoever is in the
 * village it was sent against and puts the houses to the torch.
 *
 * A village under assault calls its men to arms from its own store of weapons
 * and sends everyone else to the square. When no man is left standing, it
 * yields to the attacker. A passive band never fights for a village at all:
 * it camps beside it, and the village comes over in its own time - faster when
 * it owes nobody loyalty and when the band at its gate is large.
 */
public final class Conflict implements java.io.Serializable {
    /** Men of the player's armies fallen, and enemies his men brought down. */
    public int playerLost, playerSlain;
    private static final long serialVersionUID = 1L;


    public enum EventKind {
        CLASH, SHOT, DEATH, SURRENDER, JOINED, BURN, CAPTAIN_FELL, REVOLT, LOOTED, RAIDED, ROBBED, ROUT,
        /** An arrow coming down; armed when it struck its man. Drawing and sound only. */
        IMPACT,
        /** A village of the player's whose siege was lifted with his band at hand. */
        RELIEVED
    }

    /** Loyalty a village gains when the player's band stands by it and the siege is lifted. */
    private static final float RELIEF_LOYALTY = 0.12f;
    /** How near the walls a band of the player's must be for the village to owe the relief to it. */
    private static final float RELIEF_REACH = 30f;

    /** An arrow in flight, for the eye; it does its harm when it lands. */
    public static final class Arrow implements java.io.Serializable {
        private static final long serialVersionUID = 1L;


        public float x0, z0, x1, z1;
        public float age, duration;
        Unit shooter, target;
        int damage;

        public float progress() {
            return Math.min(1f, age / duration);
        }
    }

    public static final class Event implements java.io.Serializable {
        private static final long serialVersionUID = 1L;


        /** For a melee blow: steel rather than fists. */
        public boolean armed;
        /** For a melee blow: what it was struck with, or null for a fist or a tool. */
        public Settlement.Weapon weapon;
        /** For a melee blow: turned aside; and whether the man it was aimed at has a shield, and mail. */
        public boolean parried, shielded, mailed;
        /** For a melee blow: whose man it was aimed at. */
        public Faction struck;
        /** For an arrow coming down, a blow or a death by one: the way it was going. */
        public float dirX, dirZ;
        /** For loot: how much food was in it. */
        public float amount;
        /** For a village changing hands: who held it before, or null. */
        public Faction from;
        public final EventKind kind;
        public final float x, z;
        public final Faction faction;
        public final String subject;

        Event(EventKind kind, float x, float z, Faction faction, String subject) {
            this.kind = kind;
            this.x = x;
            this.z = z;
            this.faction = faction;
            this.subject = subject;
        }
    }

    private static final float SOLDIER_RUN = 34f;
    private static final float MILITIA_RUN = 26f;
    /** Game days a man goes after an enemy across water before he lets him be, and for how long. */
    private static final float CHASE_DAYS = 1.2f;
    private static final float CHASE_OFF_DAYS = 0.8f;
    private static final float SIEGE_REACH = 36f;

    private final BattleMap map;
    private final Settlements settlements;
    private final List<Warband> bands;
    private final Remnants remnants;
    private final Random rng;

    private final List<Unit> corpses = new ArrayList<>();
    private final List<Event> events = new ArrayList<>();
    private final List<Unit> fighters = new ArrayList<>();
    private final List<Arrow> arrows = new ArrayList<>();

    /** An arrow that only flies: a hunter's shot at game. */
    public void visualArrow(float x0, float z0, float x1, float z1) {
        Arrow a = new Arrow();
        a.x0 = x0;
        a.z0 = z0;
        a.x1 = x1 + (rng.nextFloat() - 0.5f) * 0.6f;
        a.z1 = z1 + (rng.nextFloat() - 0.5f) * 0.6f;
        float d = (float) Math.hypot(x1 - x0, z1 - z0);
        a.duration = 0.025f + d * 0.0016f;
        arrows.add(a);
    }

    public List<Arrow> arrows() {
        return arrows;
    }

    private Diplomacy diplomacy;

    public void setDiplomacy(Diplomacy diplomacy) {
        this.diplomacy = diplomacy;
    }

    public Conflict(BattleMap map, Settlements settlements, List<Warband> bands,
                    Remnants remnants, long seed) {
        this.map = map;
        this.settlements = settlements;
        this.bands = bands;
        this.remnants = remnants;
        this.rng = new Random(seed ^ 0x2545F491L);
    }

    public List<Unit> corpses() {
        return corpses;
    }

    public List<Event> drainEvents() {
        if (events.isEmpty()) {
            return Collections.emptyList();
        }
        List<Event> out = new ArrayList<>(events);
        events.clear();
        return out;
    }

    // ------------------------------------------------------------- advance

    public void advance(float gameDays, double day) {
        if (gameDays <= 0f) {
            return;
        }
        sieges(gameDays);

        fighters.clear();
        for (Warband b : bands) {
            if (b.captain.alive()) {
                fighters.add(b.captain);
            }
            for (Warband.Soldier s : b.soldiers()) {
                if (s.alive() && !s.deserted) {
                    fighters.add(s);
                }
            }
        }
        for (Settlement s : settlements.all()) {
            for (Settlement.Villager v : s.villagers) {
                if (v.militia && v.alive()) {
                    fighters.add(v);
                }
            }
        }
        buildGrid();
        for (int i = 0; i < fighters.size(); i++) {
            think(fighters.get(i), gameDays);
        }
        for (int i = arrows.size() - 1; i >= 0; i--) {
            Arrow a = arrows.get(i);
            a.age += gameDays;
            if (a.age >= a.duration) {
                arrows.remove(i);
                boolean struck = a.damage > 0 && a.target.distanceTo(a.x1, a.z1) < 1.6f;
                // A hunter's shot at game is drawn too, but has no shooter.
                Event impact = new Event(EventKind.IMPACT, a.x1, a.z1,
                        a.shooter == null ? null : a.shooter.faction(), null);
                impact.armed = struck;
                impact.dirX = a.x1 - a.x0;
                impact.dirZ = a.z1 - a.z0;
                events.add(impact);
                if (struck) {
                    land(a.shooter, a.target, a.damage);
                }
            }
        }
        collect(day);
        rot(gameDays, day);
        scavenge(gameDays);
        robTraders();
    }

    // -------------------------------------------------------------- sieges

    private transient boolean rain;

    /** Rain falling on the field: archers shoot worse in it. */
    public void setRain(boolean rain) {
        this.rain = rain;
        for (Warband b : bands) {
            b.setRain(rain);
        }
    }

    /**
     * How long a village holds out once the enemy captain stands among its
     * houses and nobody comes to fight him for them.
     */
    static final float STANDOFF_DAYS = 2.5f;

    private void sieges(float gameDays) {
        for (Settlement s : settlements.all()) {
            s.alarm = Math.max(0f, s.alarm - gameDays);
            s.warning = Math.max(0f, s.warning - gameDays);
            s.sinceYield += gameDays;
            s.raidedDays += gameDays;
            for (Warband b : bands) {
                // A lord riding into his own village to recruit or fetch
                // food is no siege: it neither rings the bell nor calls out
                // the militia.
                if (!b.alive() || b.targetVillage() != s || b.faction == s.owner
                        || (truceCovers(b.faction, s.owner) && s.population() > 0)) {
                    continue;
                }
                float d = b.captain.distanceTo(s.x, s.z);
                if (d < s.radius + SIEGE_REACH) {
                    s.attacker = b;
                    s.alarm = 0.6f;
                } else if (d < s.radius + SIEGE_REACH + (s.forewarned > 0f ? 100f : 50f)) {
                    // The bell: an army seen coming brings everyone in from
                    // the fields before it arrives, not after - and sooner
                    // still when a beacon has already put them on guard.
                    s.warning = 0.3f;
                }
            }
            // An attacker who has turned away - another order, or in retreat -
            // is no longer besieging; the village can stand down.
            Warband besieger = s.attacker;
            if (s.attacker != null && (s.attacker.targetVillage() != s || s.attacker.retreating)) {
                s.attacker = null;
            }
            if (s.alarm <= 0f || s.attacker == null || !s.attacker.alive()) {
                if (s.attacker != null || s.alarm <= 0f) {
                    standDown(s);
                }
                if (besieger != null) {
                    relieved(s, besieger);
                }
                continue;
            }
            Warband b = s.attacker;
            // Nobody home: the captain walks in and plants his banner.
            if (s.population() == 0) {
                if (s.sinceYield > 0.5f && b.captain.distanceTo(s.x, s.z) < s.radius + 2f) {
                    yieldTo(s, b, 0.6f, EventKind.JOINED);
                }
                continue;
            }
            if (b.posture == Warband.Posture.PASSIVE) {
                persuade(s, b, gameDays);
                continue;
            }
            mobilise(s);
            if (b.posture == Warband.Posture.AGGRESSIVE) {
                arson(s, b, gameDays);
            }
            // Men who were called up but cannot get home - the ice went out
            // behind them, or they were felling timber three valleys away -
            // hold nothing. The village is his who stands in it unopposed.
            if (b.captain.distanceTo(s.x, s.z) < s.radius + 2f) {
                s.standoff += gameDays;
            }
            if ((s.defenders() == 0 || s.standoff > STANDOFF_DAYS) && s.sinceYield > 1f) {
                yieldTo(s, b, b.posture == Warband.Posture.AGGRESSIVE ? 0.22f : 0.48f,
                        EventKind.SURRENDER);
            }
        }
    }

    /**
     * A siege just lifted. If the village is still the player's and one of
     * his bands stood by it, the people know who came: their loyalty rises
     * and the elders send their thanks.
     */
    private void relieved(Settlement s, Warband besieger) {
        if (s.owner != Faction.PLAYER) {
            return;
        }
        for (Warband b : bands) {
            if (b.alive() && b.faction == Faction.PLAYER && b.captain.alive()
                    && b.captain.distanceTo(s.x, s.z) < s.radius + RELIEF_REACH) {
                s.loyalty = Math.min(1f, s.loyalty + RELIEF_LOYALTY);
                s.gratitudeDays = Settlement.GRATITUDE_DAYS;
                // The house that was driven off remembers it.
                s.repulsed = besieger.faction;
                s.repulsedDays = Settlement.REPULSED_DAYS;
                events.add(new Event(EventKind.RELIEVED, s.x, s.z, Faction.PLAYER, s.name));
                return;
            }
        }
    }

    private void standDown(Settlement s) {
        s.attacker = null;
        s.standoff = 0f;
        s.persuasion = Math.max(0f, s.persuasion - 0.02f);
        for (Settlement.Villager v : s.villagers) {
            if (v.militia) {
                v.militia = false;
                v.target = null;
                v.hasWorkSite = false;
                v.working = false;
                v.carrying = false;
                v.targetX = s.x;
                v.targetZ = s.z;
            }
        }
    }

    private void mobilise(Settlement s) {
        for (Settlement.Villager v : s.villagers) {
            if (v.militia || !s.callable(v)) {
                continue;
            }
            if (v.tradeTo != null) {
                // A trader caught at home puts his load back in the store
                // and takes up arms with the rest.
                Settlements.callOff(s, v);
            }
            v.militia = true;
            v.working = false;
            v.carrying = false;
            if (v.prey != null) {
                v.prey.claimed = false;
                v.prey.hunted = false;
                v.prey = null;
            }
            if (v.weapon == null) {
                // The village armoury is emptied into the hands that need it.
                Settlement.Weapon[] best = {Settlement.Weapon.SWORD, Settlement.Weapon.SPEAR,
                    Settlement.Weapon.BOW};
                for (Settlement.Weapon w : best) {
                    if (s.weapons[w.ordinal()] > 0) {
                        s.weapons[w.ordinal()]--;
                        v.weapon = w;
                        break;
                    }
                }
            }
        }
    }

    private void persuade(Settlement s, Warband b, float gameDays) {
        float rate = (0.22f + 0.05f * b.strength()) / (1f + s.population() * 0.12f);
        rate *= s.owner == Faction.NEUTRAL ? 1.6f : 1.0f;
        rate *= Math.max(0.15f, 1.25f - s.loyalty);
        s.persuasion += rate * gameDays;
        if (s.persuasion >= 1f && s.sinceYield > 2f) {
            yieldTo(s, b, 0.72f, EventKind.JOINED);
        }
    }

    /** Trade houses fired by raiders since the last call, as {village, band}. */
    private transient List<Object[]> raids;

    public List<Object[]> drainRaids() {
        if (raids == null) {
            return java.util.Collections.emptyList();
        }
        List<Object[]> out = raids;
        raids = null;
        return out;
    }

    /** Chance a day that raiders at its door get the trade house to burn. */
    private static final float TORCH = 3f;

    private void arson(Settlement s, Warband b, float gameDays) {
        if (b.raiding(s)) {
            Settlement.House h = s.hall();
            if (h == null || h.ruined || h.burning > 0f) {
                b.endRaid();
                return;
            }
            boolean close = b.captain.distanceTo(h.x, h.z) < 9f;
            for (Warband.Soldier sol : b.soldiers()) {
                close |= !sol.deserted && sol.distanceTo(h.x, h.z) < 6f;
            }
            if (close && rng.nextFloat() < TORCH * gameDays) {
                h.burning = 2.5f + rng.nextFloat() * 1.5f;
                h.doused = 0f;
                events.add(new Event(EventKind.BURN, h.x, h.z, s.owner, s.name));
                if (raids == null) {
                    raids = new ArrayList<>();
                }
                raids.add(new Object[]{s, b});
                b.endRaid();
            }
            return;
        }
        for (Settlement.House h : s.houses) {
            if (h.ruined || h.burning > 0f) {
                continue;
            }
            boolean near = false;
            for (Warband.Soldier sol : b.soldiers()) {
                if (!sol.deserted && sol.distanceTo(h.x, h.z) < 8f) {
                    near = true;
                    break;
                }
            }
            if (near && rng.nextFloat() < 0.5f * gameDays) {
                h.burning = 2.5f + rng.nextFloat() * 1.5f;
                events.add(new Event(EventKind.BURN, h.x, h.z, s.owner, s.name));
            }
        }
    }

    private void yieldTo(Settlement s, Warband b, float loyalty, EventKind kind) {
        if (b.faction == Faction.BANDIT) {
            // Outlaws do not rule; they strip the store and go. The lord who
            // failed to protect the village pays for it in its loyalty.
            // What the people carried off to the woods or the fort when they
            // ran, the gang never finds.
            // A locked granary up on its stones keeps some of it from them.
            float taken = s.food * (s.fled() ? 0.35f : 0.6f) * (s.keeps(Settlement.Craft.FARMING) ? 0.7f : 1f);
            s.food -= taken;
            b.food += taken;
            s.loyalty = Math.max(0f, s.loyalty - 0.25f);
            s.raidedDays = 0f;
            s.attacker = null;
            s.alarm = 0f;
            for (Settlement.Villager v : s.villagers) {
                v.militia = false;
                v.target = null;
            }
            b.orderCamp();
            Event e = new Event(EventKind.RAIDED, s.x, s.z, s.owner, s.name);
            e.amount = taken;
            events.add(e);
            return;
        }
        Faction before = s.owner;
        s.surrender(b.faction, loyalty);
        Event e = new Event(kind, s.x, s.z, b.faction, s.name);
        e.from = before;
        events.add(e);
    }

    /**
     * Outlaws on the road: a carrier caught by one drops his load and runs
     * for home, and the gang picks it up.
     */
    private void robTraders() {
        for (Warband b : bands) {
            if (b.faction != Faction.BANDIT || !b.alive()) {
                continue;
            }
            for (Settlement s : settlements.all()) {
                for (Settlement.Villager v : s.villagers) {
                    if (v.tradeTo == null || !v.carrying || v.load <= 0f || !v.alive()) {
                        continue;
                    }
                    boolean caught = b.captain.distanceTo(v) < 2f;
                    for (Warband.Soldier sol : b.soldiers()) {
                        if (!caught && !sol.deserted && sol.alive() && sol.distanceTo(v) < 2f) {
                            caught = true;
                        }
                    }
                    if (!caught) {
                        continue;
                    }
                    if (remnants != null) {
                        remnants.drop(v.tradeBack ? Remnants.Loot.Kind.WOOD : Remnants.Loot.Kind.FOOD,
                                v.x, v.z, v.load);
                    }
                    events.add(new Event(EventKind.ROBBED, v.x, v.z, s.owner, s.name));
                    v.load = 0f;
                    v.carrying = false;
                    v.tradeBack = true;
                    v.targetX = s.x;
                    v.targetZ = s.z;
                    v.fleeDays = 0.6f;
                }
            }
        }
    }

    // ------------------------------------------------------------ fighting

    private void think(Unit u, float gameDays) {
        if (!u.alive()) {
            return;
        }
        // Morale: a man badly hurt, or whose heart has gone out of the
        // fight, breaks off and runs - soldiers back to their captain,
        // villagers to the square. Captains never break; the player decides
        // when his commander retreats.
        if (u instanceof Warband.Soldier) {
            spirit((Warband.Soldier) u, gameDays);
        }
        boolean broken = u instanceof Warband.Soldier && u.target != null && u.morale < 0.22f;
        if (broken && u.fleeDays <= 0f) {
            Warband b = ((Warband.Soldier) u).band;
            if (!b.routTold) {
                b.routTold = true;
                events.add(new Event(EventKind.ROUT, u.x, u.z, b.faction, b.captain.name));
            }
        }
        if (!(u instanceof Warband.Captain) && u.fleeDays <= 0f && u.target != null
                && (u.health < u.maxHealth * 0.25f || broken)) {
            u.fleeDays = 1.2f;
            u.target = null;
            if (u instanceof Settlement.Villager) {
                ((Settlement.Villager) u).militia = false;
            }
        }
        if (u.fleeDays > 0f) {
            u.fleeDays -= gameDays;
            u.target = null;
            if (u.act == Unit.Act.ATTACK) {
                u.setAct(Unit.Act.IDLE);
            }
            return;
        }
        if (u.target != null && (!u.target.alive() || !hostile(u, u.target)
                || u.distanceTo(u.target) > leash(u))) {
            u.target = null;
        }
        // A held line does not chase: a man drawn out of it falls back in.
        if (u.target != null && u instanceof Warband.Soldier) {
            Warband hb = ((Warband.Soldier) u).band;
            if (hb.holding && hb.captain.alive() && u.distanceTo(hb.captain) > 10f
                    && u.weapon != Settlement.Weapon.BOW) {
                u.target = null;
            }
        }
        // Militia defend their village; they do not ride a lord down across
        // the countryside once he has turned away from it.
        if (u.target != null && u instanceof Settlement.Villager) {
            Settlement home = ((Settlement.Villager) u).home;
            if (u.target.distanceTo(home.x, home.z) > home.radius + 25f) {
                u.target = null;
            }
        }
        if (u.target == null && !(u instanceof Warband.Soldier && ((Warband.Soldier) u).band.isScout(u))) {
            u.target = acquire(u);
            if (u.chaseOff > 0f && u.target != null && u.distanceTo(u.target) > u.range() + 2f) {
                u.target = null;
            }
        }
        u.chaseOff = Math.max(0f, u.chaseOff - gameDays);
        if (u.target == null) {
            u.chase = Math.max(0f, u.chase - gameDays);
            if (u instanceof Settlement.Villager) {
                guard((Settlement.Villager) u, gameDays);
            } else if (u.act == Unit.Act.ATTACK && !u.hunting) {
                u.setAct(Unit.Act.IDLE);
            }
            return;
        }
        Unit t = u.target;
        float d = u.distanceTo(t);
        float reach = u.range();
        if (u.weapon == Settlement.Weapon.BOW) {
            if (giveGround(u, t, d, gameDays)) {
                return;
            }
        }
        if (d > reach) {
            float speed = u instanceof Settlement.Villager ? MILITIA_RUN : SOLDIER_RUN;
            float moved = u.walkToward(map, t.x, t.z, speed, gameDays, reach * 0.85f, false);
            u.setAct(moved > 0f ? Unit.Act.WALK : Unit.Act.IDLE);
            if (u instanceof Settlement.Villager) {
                // The chase takes him off any way home he had planned.
                u.clearRoute();
            }
            if (moved <= 0f) {
                // Cannot close - water between them. Let it go.
                u.target = null;
            }
            u.chase += gameDays;
            if (u.chase > CHASE_DAYS) {
                u.chase = 0f;
                if (settlements.paths() != null && !settlements.paths().clear(u.x, u.z, t.x, t.z)) {
                    // Both sides feeling along the two shores of one bay
                    // could go on for ever: he lets it be, and goes where he
                    // was sent by a way that gets there.
                    u.target = null;
                    u.chaseOff = CHASE_OFF_DAYS;
                }
            }
            u.attackTimer = Math.min(u.attackTimer, u.interval() * 0.5f);
            return;
        }
        u.chase = 0f;
        u.face(t.x - u.x, t.z - u.z);
        u.setAct(Unit.Act.ATTACK);
        u.attackTimer -= gameDays;
        if (u.attackTimer > 0f) {
            u.poise();
            return;
        }
        u.strike(u.interval() * (0.85f + 0.3f * rng.nextFloat()));
        contested(u);
        contested(t);
        boolean bow = u.weapon == Settlement.Weapon.BOW;
        // Wet strings and driving rain: arrows go wide.
        float chance = bow ? (rain ? 0.44f : 0.62f) : 0.72f;
        // A crossing is a bad place to fight from: a man wading a ford or
        // crowding a bridge strikes poorly and is struck easily by those
        // waiting on the dry bank. A handful can hold a ford against many.
        boolean uCrossing = map.isCrossing(u.x, u.z), tCrossing = map.isCrossing(t.x, t.z);
        float edge = 1f;
        if (tCrossing && !uCrossing) {
            chance = Math.min(0.95f, chance + 0.12f);
            edge = 1.35f;
        } else if (uCrossing && !tCrossing) {
            chance *= 0.75f;
            edge = 0.8f;
        }
        // Behind the old walls of a ruined fort: the stones turn blows and
        // arrows from anyone outside them.
        Landmarks.Site fort = map.landmarks().near(Landmarks.Kind.RUIN, t.x, t.z, Landmarks.RUIN_REACH);
        if (fort != null && fort.distanceTo(u.x, u.z) > Landmarks.RUIN_REACH) {
            if (fort.fortified() && fort.owner == t.faction()) {
                // Made good and palisaded: it holds like a castle.
                chance *= 0.65f;
                edge *= 0.7f;
            } else {
                chance *= 0.8f;
                edge *= 0.85f;
            }
        }
        // The woods: arrows lose themselves in the branches, and men who
        // come out of the trees at someone in the open catch him unready.
        float woodT = map.coverAt(t.x, t.z), woodU = map.coverAt(u.x, u.z);
        if (bow && woodT > 0.3f) {
            chance *= 1f - 0.45f * Math.min(1f, woodT);
        }
        if (!bow && woodU > 0.5f && woodT < 0.25f) {
            chance = Math.min(0.95f, chance + 0.08f);
        }
        // Knee-deep in a fen a man cannot set his feet: he swings wild and
        // is struck while he flounders.
        float bogU = map.marshAt(u.x, u.z), bogT = map.marshAt(t.x, t.z);
        if (bogU > 0.35f && !bow) {
            chance *= 1f - 0.3f * Math.min(1f, bogU);
        }
        if (bogT > 0.35f && !bow) {
            chance = Math.min(0.95f, chance + 0.08f * Math.min(1f, bogT));
        }
        // Men who saw the beacon stand waiting, not running out half dressed:
        // harder to hit, and quicker with the first blow.
        if (t instanceof Settlement.Villager && ((Settlement.Villager) t).home.forewarned > 0f) {
            chance *= 0.88f;
        }
        if (u instanceof Settlement.Villager && ((Settlement.Villager) u).home.forewarned > 0f) {
            edge *= 1.12f;
        }
        boolean hit = rng.nextFloat() < chance;
        int dmg = hit ? Math.round(u.damage() * edge * (0.8f + 0.4f * rng.nextFloat())) : 0;
        if (bow) {
            // The arrow is in the air for a moment, and only lands when it
            // arrives - a target that moves on in the meantime is missed.
            events.add(new Event(EventKind.SHOT, u.x, u.z, u.faction(), null));
            Arrow arrow = new Arrow();
            arrow.shooter = u;
            arrow.target = t;
            arrow.x0 = u.x;
            arrow.z0 = u.z;
            arrow.x1 = t.x + (rng.nextFloat() - 0.5f) * (hit ? 0.4f : 3f);
            arrow.z1 = t.z + (rng.nextFloat() - 0.5f) * (hit ? 0.4f : 3f);
            arrow.duration = 0.025f + u.distanceTo(t) * 0.0016f;
            arrow.damage = dmg;
            arrows.add(arrow);
            return;
        }
        Event clash = new Event(EventKind.CLASH, u.x, u.z, u.faction(), null);
        clash.dirX = t.x - u.x;
        clash.dirZ = t.z - u.z;
        clash.struck = t.faction();
        clash.armed = u.weapon != null || u instanceof Warband.Captain;
        clash.weapon = u instanceof Warband.Captain ? Settlement.Weapon.SWORD : u.weapon;
        clash.parried = !hit;
        clash.shielded = t.weapon == Settlement.Weapon.SWORD || t instanceof Warband.Captain;
        clash.mailed = !(t instanceof Settlement.Villager);
        events.add(clash);
        if (!hit) {
            t.parry();
            return;
        }
        land(u, t, dmg);
    }

    /**
     * An archer with a swordsman on top of him steps back toward his own
     * men rather than trading blows with a bow - for a moment, long enough
     * for a friend to come between them. He cannot outrun the man for ever,
     * so the breathing space is short and comes back only once he has had
     * some peace. A held line keeps its archers where they stand.
     *
     * @return true when he spent this tick giving ground
     */
    private boolean giveGround(Unit u, Unit t, float d, float gameDays) {
        boolean pressed = d < 2.6f && t.target == u && t.weapon != Settlement.Weapon.BOW;
        if (!pressed) {
            u.backedOff = Math.max(0f, u.backedOff - gameDays * 0.5f);
            return false;
        }
        Warband own = bandOf(u);
        if (u.backedOff > 0.14f || (own != null && own.holding)) {
            return false;
        }
        float ax = u.x - t.x, az = u.z - t.z;
        float len = (float) Math.sqrt(ax * ax + az * az) + 1e-3f;
        ax /= len;
        az /= len;
        if (own != null && own.captain.alive()) {
            // Back toward the captain, where the band's spears are.
            float cx = own.captain.x - u.x, cz = own.captain.z - u.z;
            float cl = (float) Math.sqrt(cx * cx + cz * cz) + 1e-3f;
            ax = ax * 0.6f + cx / cl * 0.4f;
            az = az * 0.6f + cz / cl * 0.4f;
        }
        float moved = u.walkToward(map, u.x + ax * 6f, u.z + az * 6f, SOLDIER_RUN * 0.95f, gameDays, 0.2f, false);
        if (moved <= 0f) {
            return false;
        }
        u.backedOff += gameDays;
        u.setAct(Unit.Act.WALK);
        return true;
    }

    /** A blow or an arrow that connected. */
    private void land(Unit u, Unit t, int dmg) {
        if (!t.alive()) {
            return;
        }
        boolean killed = t.wound(dmg, u);
        if (killed) {
            // A fallen comrade weighs on the rest; a fallen captain most.
            Warband lost = bandOf(t);
            if (lost != null) {
                lost.shaken += t instanceof Warband.Captain ? 0.5f : 1f / (lost.strength() + 2f);
            }
            if (u instanceof Warband.Soldier) {
                ((Warband.Soldier) u).kills++;
            }
            // The tally for the end of the campaign in this region.
            if (t.faction() == Faction.PLAYER && !(t instanceof Settlement.Villager)) {
                playerLost++;
            } else if (u.faction() == Faction.PLAYER) {
                playerSlain++;
            }
            Event fell = new Event(t instanceof Warband.Captain ? EventKind.CAPTAIN_FELL : EventKind.DEATH,
                    t.x, t.z, t.faction(), t instanceof Warband.Captain ? ((Warband.Captain) t).name : null);
            fell.armed = true;
            fell.mailed = !(t instanceof Settlement.Villager);
            fell.shielded = t.weapon == Settlement.Weapon.SWORD || t instanceof Warband.Captain;
            fell.weapon = t.weapon;
            fell.dirX = t.x - u.x;
            fell.dirZ = t.z - u.z;
            events.add(fell);
            if (u.target == t) {
                u.target = null;
            }
        } else if (t.target == null && canFight(t) && u.alive()) {
            // Struck, and able to answer: the victim turns on the attacker.
            t.target = u;
        }
        if (t instanceof Settlement.Villager) {
            Settlement home = ((Settlement.Villager) t).home;
            home.alarm = Math.max(home.alarm, 0.4f);
            if (home.attacker == null) {
                home.attacker = bandOf(u);
            }
        }
    }

    private boolean canFight(Unit t) {
        if (t instanceof Settlement.Villager) {
            return ((Settlement.Villager) t).militia;
        }
        if (t instanceof Warband.Soldier) {
            return !((Warband.Soldier) t).deserted;
        }
        return true;
    }

    /** Militia with nobody to fight hold the square. */
    private void guard(Settlement.Villager v, float gameDays) {
        Settlement s = v.home;
        double a = (v.variant * 1.7 + v.ageDays * 0.013);
        float gx = s.x + (float) Math.cos(a) * (s.radius * 0.55f);
        float gz = s.z + (float) Math.sin(a) * (s.radius * 0.55f);
        // By a real way home, not straight at it: called up on the far side of
        // a bay, he would pace the shore for as long as the siege lasted.
        float moved = v.walkRouted(map, settlements.paths(), gx, gz, MILITIA_RUN * 0.6f, gameDays, 1.0f, false);
        if (moved > 0f) {
            v.setAct(Unit.Act.WALK);
        } else {
            v.setAct(Unit.Act.IDLE);
            v.tick(gameDays);
        }
    }

    // ------------------------------------------------------- spatial grid

    /**
     * Fighters bucketed into square cells, rebuilt every tick. Looking for
     * the nearest enemy used to mean checking every fighter on the map for
     * every idle fighter - a cost that grew with the square of the armies.
     * Now each looks only in the cells within its reach.
     */
    private static final int CELL = 16;
    private static final int CELLS = (BattleMap.VERTS + CELL - 1) / CELL;
    private transient int[] cellHead;
    private transient int[] cellNext = new int[0];

    private void buildGrid() {
        if (cellHead == null) {
            cellHead = new int[CELLS * CELLS];
        }
        if (cellNext == null || cellNext.length < fighters.size()) {
            cellNext = new int[Math.max(64, fighters.size() * 2)];
        }
        java.util.Arrays.fill(cellHead, -1);
        for (int i = 0; i < fighters.size(); i++) {
            Unit u = fighters.get(i);
            int c = cellOf(u.x, u.z);
            cellNext[i] = cellHead[c];
            cellHead[c] = i;
        }
    }

    private static int cellOf(float x, float z) {
        int cx = Math.max(0, Math.min(CELLS - 1, (int) (x / CELL)));
        int cz = Math.max(0, Math.min(CELLS - 1, (int) (z / CELL)));
        return cz * CELLS + cx;
    }

    /** Fighters within a square around a point, into the scratch list. */
    private List<Unit> near(float x, float z, float radius) {
        if (nearScratch == null) {
            nearScratch = new ArrayList<>();
        }
        nearScratch.clear();
        if (cellHead == null) {
            nearScratch.addAll(fighters);
            return nearScratch;
        }
        int x0 = Math.max(0, (int) ((x - radius) / CELL)), x1 = Math.min(CELLS - 1, (int) ((x + radius) / CELL));
        int z0 = Math.max(0, (int) ((z - radius) / CELL)), z1 = Math.min(CELLS - 1, (int) ((z + radius) / CELL));
        for (int cz = z0; cz <= z1; cz++) {
            for (int cx = x0; cx <= x1; cx++) {
                for (int i = cellHead[cz * CELLS + cx]; i >= 0; i = cellNext[i]) {
                    nearScratch.add(fighters.get(i));
                }
            }
        }
        return nearScratch;
    }

    private transient List<Unit> nearScratch;

    /**
     * Moves a soldier's spirit toward what his situation warrants. The
     * captain at hand, experience and a full belly hold men together;
     * wounds, fresh losses and being outnumbered where they stand break
     * them. Changes take a little time, so a band wavers before it runs.
     */
    private void spirit(Warband.Soldier s, float gameDays) {
        Warband b = s.band;
        float want = 0.78f;
        if (b.captain.alive() && s.distanceTo(b.captain) < 25f) {
            want += 0.15f;
        }
        want += 0.08f * s.veterancy();
        want -= Math.min(0.6f, b.shaken * 0.7f);
        if (b.starving) {
            want -= 0.2f;
        }
        if (b.cold) {
            want -= 0.08f;
        }
        if (b.holding) {
            // Shoulder to shoulder: men in a held line steady each other.
            want += 0.08f;
        }
        if ((b.holding || b.isCamped())
                && map.landmarks().near(Landmarks.Kind.STONES, s.x, s.z, Landmarks.STONES_REACH) != null) {
            // Among the old stones, where the kings of old were crowned, the
            // men stand a little taller.
            want += 0.1f;
        }
        want -= 0.3f * (1f - s.health / (float) s.maxHealth);
        if (s.target != null) {
            int foes = 0, friends = 1;
            for (Unit c : near(s.x, s.z, 12f)) {
                if (c == s || !c.alive() || Math.abs(c.x - s.x) > 12f || Math.abs(c.z - s.z) > 12f) {
                    continue;
                }
                if (c.faction() == s.faction()) {
                    friends++;
                } else if (hostile(s, c)) {
                    foes++;
                }
            }
            if (foes > friends) {
                want -= Math.min(0.3f, (foes / (float) friends - 1f) * 0.15f);
            }
        }
        want = Math.max(0f, Math.min(1f, want));
        s.morale += (want - s.morale) * Math.min(1f, gameDays * 3f);
    }

    /** A blow by a besieger's man, or at one: his village is being fought for. */
    private void contested(Unit u) {
        Warband b = bandOf(u);
        if (b != null && b.targetVillage() != null) {
            b.targetVillage().standoff = 0f;
        }
    }

    private float leash(Unit u) {
        if (u instanceof Settlement.Villager) {
            return 60f;
        }
        return u.weapon == Settlement.Weapon.BOW ? 32f : 26f;
    }

    private Unit acquire(Unit u) {
        float radius;
        if (u instanceof Warband.Captain) {
            // The captain leads from the front: he joins any fight his men
            // are in, as long as he has the blood left for it. Badly hurt, he
            // only defends himself, so the player can still pull him out.
            Warband b = ((Warband.Captain) u).band;
            if (b.retreating) {
                return null;
            }
            if (b.holding) {
                radius = 4f;
            } else if (u.health < u.maxHealth * 0.6f) {
                // Past the first serious wounds he stops seeking blows and
                // only answers whoever is on him: men are replaced, a lord
                // is not.
                radius = 3f;
            } else if (b.posture == Warband.Posture.PASSIVE) {
                radius = 6f;
            } else {
                radius = b.order() == Warband.Order.ATTACK_BAND
                        || b.order() == Warband.Order.ATTACK_VILLAGE ? 24f : 14f;
            }
        } else if (u instanceof Settlement.Villager) {
            radius = 34f;
        } else {
            radius = u.weapon == Settlement.Weapon.BOW ? 20f : 15f;
            // Close to what they were sent against, the men run ahead of
            // their captain to it instead of waiting in column behind him.
            Warband b = bandOf(u);
            if (b != null && b.alive()) {
                Settlement v = b.targetVillage();
                Warband e = b.enemy();
                if (b.holding) {
                    // A held line waits for the enemy to come to it.
                    radius = u.weapon == Settlement.Weapon.BOW ? 20f : 7f;
                } else if (v != null && b.captain.distanceTo(v.x, v.z) < v.radius + 45f) {
                    radius = 42f;
                } else if (e != null && e.alive() && b.captain.distanceTo(e.captain) < 55f) {
                    radius = 40f;
                }
            }
        }
        // Bodyguard first: whoever is striking at the captain is the one his
        // men go for, before any closer but less pressing enemy.
        Warband own = bandOf(u);
        if (own != null && !(u instanceof Warband.Captain) && own.captain.alive()
                && u.distanceTo(own.captain) < 30f) {
            Unit threat = null;
            float threatD = Float.MAX_VALUE;
            for (Unit c : near(own.captain.x, own.captain.z, 40f)) {
                if (c.target == own.captain && c.alive() && c.faction() != u.faction()) {
                    float d = u.distanceTo(c);
                    if (d < threatD) {
                        threatD = d;
                        threat = c;
                    }
                }
            }
            if (threat != null) {
                return threat;
            }
        }
        Unit best = null;
        float bestD = radius * radius;
        for (Unit c : near(u.x, u.z, radius)) {
            if (c == u || !c.alive()) {
                continue;
            }
            float dx = c.x - u.x, dz = c.z - u.z;
            float d = dx * dx + dz * dz;
            if (c instanceof Warband.Captain && !(u instanceof Warband.Captain)) {
                // A mounted lord in mail is nobody's first choice of
                // opponent while his men are still on their feet.
                d *= 6f;
            }
            if (d < bestD && hostile(u, c)) {
                bestD = d;
                best = c;
            }
        }
        if (best == null && !(u instanceof Settlement.Villager)) {
            // An aggressive band also cuts down the unarmed in the village it
            // was sent against; nobody else does.
            Warband b = bandOf(u);
            if (b != null && b.posture == Warband.Posture.AGGRESSIVE && b.targetVillage() != null) {
                for (Settlement.Villager v : b.targetVillage().villagers) {
                    float dx = v.x - u.x, dz = v.z - u.z;
                    float d = dx * dx + dz * dz;
                    if (v.alive() && d < bestD) {
                        bestD = d;
                        best = v;
                    }
                }
            }
        }
        return best;
    }

    private static Warband bandOf(Unit u) {
        if (u instanceof Warband.Soldier) {
            return ((Warband.Soldier) u).band;
        }
        if (u instanceof Warband.Captain) {
            return ((Warband.Captain) u).band;
        }
        return null;
    }

    /** Whether a would strike b, given who they are and what they were told. */
    /** True when a truce forbids these two sides from fighting. */
    private boolean truceCovers(Faction a, Faction b) {
        return diplomacy != null && diplomacy.atPeace(a, b);
    }

    private boolean hostile(Unit a, Unit b) {
        if (!b.alive() || a.faction() == b.faction() || truceCovers(a.faction(), b.faction())) {
            return false;
        }
        if (b instanceof Warband.Soldier && ((Warband.Soldier) b).deserted) {
            return false;
        }
        Warband ab = bandOf(a);
        Warband bb = bandOf(b);
        if (ab != null) {
            if (bb != null) {
                if (ab.posture != Warband.Posture.PASSIVE) {
                    return true;
                }
                // Passive is not defenceless: a band struck anywhere
                // answers as one.
                return ab.enemy() == bb || (b.target != null && bandOf(b.target) == ab);
            }
            if (b instanceof Settlement.Villager) {
                Settlement.Villager v = (Settlement.Villager) b;
                if (v.target != null && bandOf(v.target) == ab) {
                    return true;
                }
                if (ab.targetVillage() != v.home && v.home.attacker != ab) {
                    return false;
                }
                switch (ab.posture) {
                    case AGGRESSIVE:
                        return true;
                    case NEUTRAL:
                        return v.militia;
                    case PASSIVE:
                    default:
                        return false;
                }
            }
            return false;
        }
        if (a instanceof Settlement.Villager) {
            Settlement.Villager v = (Settlement.Villager) a;
            if (bb == null) {
                return false;
            }
            return v.home.attacker == bb || b.target == a;
        }
        return false;
    }

    // -------------------------------------------------------------- the dead

    private void collect(double day) {
        for (Warband b : bands) {
            b.collectDead();
            for (Unit u : b.fallen) {
                dropFrom(u);
            }
            corpses.addAll(b.fallen);
            b.fallen.clear();
            if (!b.captain.alive() && !b.captainBuried) {
                b.captainBuried = true;
                corpses.add(b.captain);
                dropFrom(b.captain);
                // His baggage is left where he fell: whatever the band had
                // in its packs is there for whoever gets to it first.
                if (remnants != null && b.food > 1f) {
                    remnants.drop(Remnants.Loot.Kind.FOOD, b.captain.x + 0.8f, b.captain.z, b.food);
                    b.food = 0f;
                }
                b.disband();
            }
        }
        for (Settlement s : settlements.all()) {
            for (int i = s.villagers.size() - 1; i >= 0; i--) {
                Settlement.Villager v = s.villagers.get(i);
                if (!v.alive()) {
                    s.villagers.remove(i);
                    dropFrom(v);
                    if (v.prey != null) {
                        v.prey.claimed = false;
                        v.prey.hunted = false;
                    }
                    corpses.add(v);
                    s.bury(day);
                }
            }
            for (Settlement.Villager v : s.fallen) {
                s.bury(day);
                // Starved, not slain - but a soul all the same.
                events.add(new Event(EventKind.DEATH, v.x, v.z, v.faction(), null));
            }
            corpses.addAll(s.fallen);
            s.fallen.clear();
        }
    }

    /** What a man had in his hands stays on the ground where he fell. */
    private void dropFrom(Unit u) {
        if (remnants == null) {
            return;
        }
        if (u.weapon != null) {
            remnants.drop(Remnants.Loot.of(u.weapon), u.x, u.z, 1f);
            u.weapon = null;
        }
        if (u instanceof Settlement.Villager) {
            Settlement.Villager v = (Settlement.Villager) u;
            if (v.carrying && v.load > 0f) {
                boolean timber = v.tradeTo != null ? v.tradeBack : v.job == Settlement.Job.LUMBERJACK;
                remnants.drop(timber ? Remnants.Loot.Kind.WOOD
                        : Remnants.Loot.Kind.FOOD, u.x, u.z, v.load);
                v.load = 0f;
                v.carrying = false;
            }
        }
    }

    /**
     * Loot is picked up only on purpose: by a captain sent to fetch it (the
     * player's right click, or a rival riding out for spoils), or by the
     * villager his village sent out for it. Men marching over a battlefield
     * leave what lies there. A band has no use for timber and leaves it to
     * the villages.
     */
    private void scavenge(float gameDays) {
        if (remnants == null) {
            return;
        }
        remnants.ageLoot(gameDays);
        List<Remnants.Loot> loot = remnants.loot();
        for (int i = loot.size() - 1; i >= 0; i--) {
            Remnants.Loot l = loot.get(i);
            // Nobody stoops for a sword in the middle of a fight; what falls
            // lies at least a moment, long enough to be seen.
            if (l.ageDays < 0.4f) {
                continue;
            }
            Warband taker = null;
            for (Warband b : bands) {
                // A band with its hands and packs full leaves the rest for
                // the villages to gather.
                if (!b.alive() || l.kind == Remnants.Loot.Kind.WOOD || !b.fetching(l)) {
                    continue;
                }
                // The captain himself stoops for it when he gets there, even
                // with full packs: he was told to.
                if (b.captain.target == null && b.captain.distanceTo(l.x, l.z) < 2.2f) {
                    taker = b;
                }
                if (taker != null) {
                    break;
                }
            }
            if (taker != null) {
                taker.take(l);
                taker.fetch = null;
                loot.remove(i);
                Event e = new Event(EventKind.LOOTED, l.x, l.z, taker.faction, l.kind.name());
                e.amount = l.amount;
                events.add(e);
                continue;
            }
            for (Settlement s : settlements.all()) {
                Settlement.Villager by = null;
                for (Settlement.Villager v : s.villagers) {
                    if (v.alive() && v.fetching == l && !v.militia && v.distanceTo(l.x, l.z) < 1.6f) {
                        by = v;
                        break;
                    }
                }
                if (by != null) {
                    s.take(l);
                    if (l.fetcher != null) {
                        l.fetcher.hasWorkSite = false;
                    }
                    loot.remove(i);
                    break;
                }
            }
        }
    }

    private void rot(float gameDays, double day) {
        for (int i = corpses.size() - 1; i >= 0; i--) {
            Unit c = corpses.get(i);
            c.deadDays += gameDays;
            c.tick(gameDays);
            if (c.deadDays > Unit.CORPSE_DAYS) {
                corpses.remove(i);
                if (remnants != null) {
                    remnants.add(Remnants.Kind.BONES, c.x, c.z, day);
                }
            }
        }
    }

    /** Reports villages that threw off their lord since the last call. */
    public void collectRevolts() {
        for (Settlement s : settlements.all()) {
            if (s.revolted) {
                s.revolted = false;
                Event e = new Event(EventKind.REVOLT, s.x, s.z, s.owner, s.name);
                e.from = s.revoltedFrom;
                events.add(e);
            }
        }
    }
}
