package com.crownandblade.world;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * What the player's villages ask of their lord.
 *
 * A village in trouble sends word: outlaws stripped it and it wants them
 * gone, wolves are taking its flocks, or its store is empty. The lord who
 * answers within the month is loved for it; the one who does not is
 * remembered for that too. It is the thread that ties the wider world -
 * gangs, packs, famine - back to the villages the player is trying to keep.
 */
public final class Petitions implements java.io.Serializable {
    private static final long serialVersionUID = 1L;


    public enum Kind { GANG, WOLVES, FOOD }

    /** Game days a village waits for help before giving up on its lord. */
    public static final float PATIENCE = 30f;

    public static final class Petition implements java.io.Serializable {
        private static final long serialVersionUID = 1L;

        public final Kind kind;
        public final Settlement village;
        /** The gang to destroy, for a GANG petition. */
        public final Warband gang;
        public float age;
        /** Wolves in the region when the village asked; some must die. */
        int wolvesAtStart;

        Petition(Kind kind, Settlement village, Warband gang) {
            this.kind = kind;
            this.village = village;
            this.gang = gang;
        }
    }

    /** Something that happened to a petition, for the news. */
    public static final class News implements java.io.Serializable {
        private static final long serialVersionUID = 1L;

        public final Petition petition;
        public final boolean opened, granted;

        News(Petition petition, boolean opened, boolean granted) {
            this.petition = petition;
            this.opened = opened;
            this.granted = granted;
        }
    }

    private final List<Petition> open = new ArrayList<>();
    private final List<News> news = new ArrayList<>();
    private float wolfCooldown;

    public List<Petition> open() {
        return open;
    }

    public Petition of(Settlement s) {
        for (Petition p : open) {
            if (p.village == s) {
                return p;
            }
        }
        return null;
    }

    public List<News> drainNews() {
        if (news.isEmpty()) {
            return Collections.emptyList();
        }
        List<News> out = new ArrayList<>(news);
        news.clear();
        return out;
    }

    /** Once a day: new requests, and the fate of the ones outstanding. */
    void daily(Settlements settlements, List<Warband> bands, Fauna fauna) {
        wolfCooldown = Math.max(0f, wolfCooldown - 1f);
        for (int i = open.size() - 1; i >= 0; i--) {
            Petition p = open.get(i);
            p.age += 1f;
            if (p.village.owner != Faction.PLAYER) {
                p.village.request = null;
                open.remove(i);
                continue;
            }
            if (met(p, fauna)) {
                p.village.loyalty = Math.min(1f, p.village.loyalty + 0.3f);
                p.village.request = null;
                open.remove(i);
                news.add(new News(p, false, true));
            } else if (p.age > PATIENCE) {
                p.village.loyalty = Math.max(0f, p.village.loyalty - 0.12f);
                p.village.request = null;
                open.remove(i);
                news.add(new News(p, false, false));
            }
        }
        if (open.size() >= 3) {
            return;
        }
        for (Settlement s : settlements.all()) {
            if (s.owner != Faction.PLAYER || of(s) != null || s.population() == 0) {
                continue;
            }
            Petition p = null;
            if (s.raidedDays < 1.5f) {
                Warband gang = nearestGang(bands, s);
                if (gang != null) {
                    p = new Petition(Kind.GANG, s, gang);
                }
            } else if (s.food < s.population() * 0.4f && s.population() >= 4) {
                p = new Petition(Kind.FOOD, s, null);
            } else if (fauna != null && wolfCooldown <= 0f && wolvesNear(fauna, s)) {
                p = new Petition(Kind.WOLVES, s, null);
                p.wolvesAtStart = fauna.wolfCount();
                wolfCooldown = 40f;
            }
            if (p != null) {
                s.request = p.kind;
                open.add(p);
                news.add(new News(p, true, false));
                if (open.size() >= 3) {
                    return;
                }
            }
        }
    }

    private static boolean met(Petition p, Fauna fauna) {
        switch (p.kind) {
            case GANG:
                return p.gang == null || !p.gang.alive() || p.gang.dissolved;
            case WOLVES:
                // A pack that only wandered off will be back: the village
                // is satisfied when wolves have died and none are near.
                return fauna == null || (fauna.wolfCount() < p.wolvesAtStart && !wolvesNear(fauna, p.village));
            case FOOD:
            default:
                return p.village.food >= p.village.population() * 2f;
        }
    }

    private static boolean wolvesNear(Fauna fauna, Settlement s) {
        for (Fauna.Sheep w : fauna.sheep()) {
            if (w.wolf && Math.hypot(w.x - s.x, w.z - s.z) < 70) {
                return true;
            }
        }
        return false;
    }

    private static Warband nearestGang(List<Warband> bands, Settlement s) {
        Warband best = null;
        float bestD = Float.MAX_VALUE;
        for (Warband b : bands) {
            if (b.faction == Faction.BANDIT && b.alive()) {
                float d = b.captain.distanceTo(s.x, s.z);
                if (d < bestD) {
                    bestD = d;
                    best = b;
                }
            }
        }
        return best;
    }
}
