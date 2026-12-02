package com.crownandblade.ui;

import com.crownandblade.core.GameClock;
import com.crownandblade.core.I18n;
import com.crownandblade.render.Frame;
import com.crownandblade.render.WorldSprites;
import com.crownandblade.render.Shape;
import com.crownandblade.render.SpriteFactory;
import com.crownandblade.render.VegetationMesh;
import com.crownandblade.world.BattleMap;
import com.crownandblade.world.Fauna;
import com.crownandblade.world.Settlement;
import com.crownandblade.world.Settlements;
import com.crownandblade.world.Vegetation;
import com.crownandblade.world.Warband;
import com.crownandblade.world.WorldMap;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.jme3.renderer.Camera;
import java.util.List;
import java.util.Locale;

/**
 * Turns a click into whatever the player meant to click on.
 *
 * Selection is done in screen space rather than by casting a ray at the world.
 * Everything alive is drawn as a flat billboard, so a ray in world space would
 * have to intersect quads that face the camera by construction - projecting
 * each candidate to the screen and measuring pixels is both simpler and matches
 * exactly what the player sees.
 *
 * The ground is different: it is real geometry, and there is no candidate list
 * to project. That falls back to marching the view ray until it drops below the
 * height field, then bisecting to tighten the hit.
 */
public final class Picker {

    /**
     * Pixels of slack around a sprite's box, so small subjects stay clickable.
     */
    private static final float PAD = 6f;

    /**
     * Ray march reach. Must clear the near plane, which sits behind the camera
     * under parallel projection, plus the depth of the scene.
     */
    private static final float RAY_REACH = 12000f;
    private static final float RAY_STEP = 6f;

    public enum Kind {
        NONE, SHEEP, PLANT, VILLAGER, VILLAGE, CAPTAIN, SOLDIER, GROUND
    }

    public static final class Pick {

        public Kind kind = Kind.NONE;
        public Fauna.Sheep sheep;
        public Vegetation.Plant plant;
        public Settlement.Villager villager;
        public Settlement settlement;
        public Warband.Soldier soldier;
        public Warband band;
        public float x, z;

        public boolean isEmpty() {
            return kind == Kind.NONE;
        }
    }

    private Picker() {
    }

    public static Pick pick(Camera cam, Vector2f cursor, BattleMap map,
            Vegetation vegetation, Fauna fauna, Settlements settlements,
            List<Warband> bands, WorldSprites sprites, double day, GameClock.Season season,
            float realTime) {
        Pick best = new Pick();
        float bestDepth = Float.MAX_VALUE;

        // Plants are vector billboards spanned by the camera's right vector
        // and world up.
        Vector3f right = cam.getLeft().clone().negateLocal().normalizeLocal();

        for (Vegetation.Plant p : vegetation.plants()) {
            float size = plantHeight(p) * Math.max(0.1f, vegetation.scaleOf(p, day));
            Shape shape = SpriteFactory.plant(p.species, season, p.variant);
            float base = map.elevationAt(p.x, p.z);
            float depth = boxDepth(cam, cursor, right, p.x, base, p.z,
                    shape.top * size, shape.halfWidth * size);
            if (depth < bestDepth) {
                bestDepth = depth;
                best = new Pick();
                best.kind = Kind.PLANT;
                best.plant = p;
                best.x = p.x;
                best.z = p.z;
            }
        }

        // Houses select their village: the most useful panel should not be
        // the hardest one to open.
        for (Settlement s : settlements.all()) {
            for (Settlement.House h : s.houses) {
                float depth = frameDepth(cam, cursor, h.x, map.elevationAt(h.x, h.z), h.z,
                        sprites.houseFrame(s, h), 1f);
                if (depth < bestDepth) {
                    bestDepth = depth;
                    best = new Pick();
                    best.kind = Kind.VILLAGE;
                    best.settlement = s;
                    best.x = s.x;
                    best.z = s.z;
                }
            }
        }

        for (Fauna.Sheep s : fauna.sheep()) {
            float size = s.adult() ? 1f : 0.68f;
            float depth = frameDepth(cam, cursor, s.x, map.elevationAt(s.x, s.z), s.z,
                    sprites.frameOf(s, realTime), size);
            if (depth < bestDepth) {
                bestDepth = depth;
                best = new Pick();
                best.kind = Kind.SHEEP;
                best.sheep = s;
                best.x = s.x;
                best.z = s.z;
            }
        }

        for (Settlement s : settlements.all()) {
            for (Settlement.Villager v : s.villagers) {
                float depth = frameDepth(cam, cursor, v.x, map.elevationAt(v.x, v.z), v.z,
                        sprites.frameOf(v), 1f);
                if (depth < bestDepth) {
                    bestDepth = depth;
                    best = new Pick();
                    best.kind = Kind.VILLAGER;
                    best.villager = v;
                    best.settlement = s;
                    best.x = v.x;
                    best.z = v.z;
                }
            }
        }

        for (Warband band : bands) {
            for (Warband.Soldier s : band.soldiers()) {
                float depth = frameDepth(cam, cursor, s.x, map.elevationAt(s.x, s.z), s.z,
                        sprites.frameOf(s), 1f);
                if (depth < bestDepth) {
                    bestDepth = depth;
                    best = new Pick();
                    best.kind = Kind.SOLDIER;
                    best.soldier = s;
                    best.band = band;
                    best.x = s.x;
                    best.z = s.z;
                }
            }
            if (!band.alive()) {
                continue;
            }
            Warband.Captain c = band.captain;
            float depth = frameDepth(cam, cursor, c.x, map.elevationAt(c.x, c.z), c.z,
                    sprites.frameOf(c), 1f);
            // A captain wins ties with his own men: he is the one the player
            // is ever trying to click on.
            if (depth < bestDepth + 1f) {
                bestDepth = depth;
                best = new Pick();
                best.kind = Kind.CAPTAIN;
                best.band = band;
                best.x = c.x;
                best.z = c.z;
            }
        }

        if (best.kind != Kind.NONE) {
            return best;
        }

        Pick hit = ground(cam, cursor, map);
        if (hit.kind == Kind.GROUND) {
            // Clicking anywhere inside a village selects the village. Requiring
            // a hit on the well would make the most useful panel the hardest
            // one to open.
            for (Settlement s : settlements.all()) {
                float dx = s.x - hit.x;
                float dz = s.z - hit.z;
                if (dx * dx + dz * dz < (s.radius + 9f) * (s.radius + 9f)) {
                    hit.kind = Kind.VILLAGE;
                    hit.settlement = s;
                    break;
                }
            }
        }
        return hit;
    }

    /**
     * Screen-space box test for a baked frame. Its quad faces the camera, so
     * its box on screen is the frame's body extent scaled by the pixels one
     * world unit covers along the screen axes.
     */
    private static float frameDepth(Camera cam, Vector2f cursor, float x, float y, float z,
            Frame f, float size) {
        if (f == null) {
            return Float.MAX_VALUE;
        }
        Vector3f a = cam.getScreenCoordinates(new Vector3f(x, y, z));
        Vector3f r = cam.getScreenCoordinates(new Vector3f(x + 0.70710678f, y, z - 0.70710678f));
        float ppu = Math.abs(r.x - a.x);
        float x0 = a.x + f.hitLeft * size * ppu - PAD;
        float x1 = a.x + f.hitRight * size * ppu + PAD;
        float y0 = a.y + f.hitBottom * size * ppu - PAD;
        float y1 = a.y + f.hitTop * size * ppu + PAD;
        if (cursor.x < x0 || cursor.x > x1 || cursor.y < y0 || cursor.y > y1) {
            return Float.MAX_VALUE;
        }
        return a.z;
    }

    /**
     * Screen-space box test for a billboard.
     *
     * A point-and-radius test cannot work here: a tree is tall and narrow, so a
     * circle around its middle covers the crown and misses trunk and tip, while
     * a sheep is a few pixels high and loses every contest to the trees around
     * it. The sprite plane is spanned by the camera's right vector and world
     * up, and projection is parallel, so projecting the base, the top and one
     * point out to the side gives the exact rectangle the player sees.
     *
     * @return depth of the hit, or MAX_VALUE when the cursor is outside; the
     * caller keeps the smallest, so a sheep standing in front of a tree wins
     * over the tree behind it
     */
    private static float boxDepth(Camera cam, Vector2f cursor, Vector3f right,
            float x, float y, float z,
            float height, float halfWidth) {
        Vector3f base = cam.getScreenCoordinates(new Vector3f(x, y, z));
        Vector3f top = cam.getScreenCoordinates(new Vector3f(x, y + height, z));
        Vector3f side = cam.getScreenCoordinates(new Vector3f(
                x + right.x * halfWidth, y, z + right.z * halfWidth));

        float halfPixels = Math.abs(side.x - base.x) + PAD;
        if (cursor.x < base.x - halfPixels || cursor.x > base.x + halfPixels) {
            return Float.MAX_VALUE;
        }
        float low = Math.min(base.y, top.y) - PAD;
        float high = Math.max(base.y, top.y) + PAD;
        if (cursor.y < low || cursor.y > high) {
            return Float.MAX_VALUE;
        }
        return base.z;
    }

    /**
     * Marches the view ray until it passes below the terrain.
     */
    private static Pick ground(Camera cam, Vector2f cursor, BattleMap map) {
        Pick pick = new Pick();
        Vector3f origin = cam.getWorldCoordinates(cursor, 0f);
        Vector3f dir = cam.getDirection().clone().normalizeLocal();

        float span = BattleMap.span();
        float previous = 0f;
        for (float t = 0f; t < RAY_REACH; t += RAY_STEP) {
            Vector3f p = origin.add(dir.mult(t));
            if (p.x < 0f || p.z < 0f || p.x > span || p.z > span) {
                previous = t;
                continue;
            }
            if (p.y <= map.elevationAt(p.x, p.z)) {
                float lo = previous, hi = t;
                for (int i = 0; i < 12; i++) {
                    float mid = (lo + hi) * 0.5f;
                    Vector3f q = origin.add(dir.mult(mid));
                    if (q.y <= map.elevationAt(q.x, q.z)) {
                        hi = mid;
                    } else {
                        lo = mid;
                    }
                }
                Vector3f hit = origin.add(dir.mult(hi));
                pick.kind = Kind.GROUND;
                pick.x = hit.x;
                pick.z = hit.z;
                return pick;
            }
            previous = t;
        }
        return pick;
    }

    // ---------------------------------------------------------- description
    /**
     * Title, rows and the colour of the banner above them.
     */
    public static final class Info {

        public String title = "";
        public String rows = "";
        public ColorRGBA accent = new ColorRGBA(0.42f, 0.38f, 0.30f, 1f);
    }

    public static Info info(Pick pick, BattleMap map, Vegetation vegetation,
            Fauna fauna, double day) {
        Info info = new Info();
        if (pick == null || pick.isEmpty()) {
            return info;
        }
        if (pick.settlement != null) {
            info.accent = pick.settlement.owner.colour();
        }
        if (pick.band != null) {
            info.accent = pick.band.faction.colour();
        }
        info.title = titleOf(pick);
        info.rows = describe(pick, map, vegetation, fauna, day);
        return info;
    }

    private static String titleOf(Pick pick) {
        switch (pick.kind) {
            case SHEEP:
                return I18n.get(pick.sheep.adult() ? "stats.sheep" : "stats.lamb");
            case PLANT:
                return I18n.get("plant."
                        + pick.plant.species.name().toLowerCase(Locale.ROOT));
            case VILLAGER:
                if (pick.villager.militia) {
                    return I18n.get("stats.militia");
                }
                return I18n.get("job."
                        + pick.villager.job.name().toLowerCase(Locale.ROOT)
                        + (pick.villager.female ? ".f" : ""));
            case VILLAGE:
                return I18n.get("stats.village");
            case CAPTAIN:
                return I18n.get("stats.captain");
            case SOLDIER:
                return I18n.get("stats.soldier");
            default:
                return I18n.get("stats.title");
        }
    }

    private static String describe(Pick pick, BattleMap map, Vegetation vegetation,
            Fauna fauna, double day) {
        if (pick == null || pick.isEmpty()) {
            return I18n.get("stats.none");
        }
        switch (pick.kind) {
            case SHEEP:
                return describeSheep(pick.sheep, fauna);
            case PLANT:
                return describePlant(pick.plant, vegetation, day);
            case VILLAGER:
                return describeVillager(pick.villager, pick.settlement);
            case VILLAGE:
                return describeVillage(pick.settlement);
            case CAPTAIN:
                return describeCaptain(pick.band);
            case SOLDIER:
                return describeSoldier(pick.soldier);
            case GROUND:
            default:
                return describeGround(map, fauna, pick.x, pick.z);
        }
    }

    private static String describeCaptain(Warband band) {
        if (band == null) {
            return I18n.get("stats.none");
        }
        Warband.Captain c = band.captain;
        return (c.name.isEmpty() ? "" : c.name + "\n")
                + I18n.get("stats.owner", I18n.get(band.faction.key())) + "\n"
                + I18n.get("stats.health", c.health, c.maxHealth) + "\n"
                + I18n.get("stats.army", band.strength()) + "\n"
                + I18n.get("stats.food", Math.round(band.food)) + "\n"
                + I18n.get("stats.posture", I18n.get("posture."
                        + band.posture.name().toLowerCase(Locale.ROOT))) + "\n"
                + I18n.get("stats.equipment", band.storedArms() == 0
                        ? I18n.get("equip.none")
                        : I18n.get("stats.weapons", band.storedArms()))
                + (band.starving ? "\n" + I18n.get("stats.starving") : "");
    }

    private static String describeSoldier(Warband.Soldier s) {
        return I18n.get("stats.owner", I18n.get(s.faction().key())) + "\n"
                + I18n.get("stats.health", s.health, s.maxHealth) + "\n"
                + I18n.get("stats.age", (int) (s.ageDays / 160)) + "\n"
                + I18n.get("stats.loyalty", Math.round(s.loyalty * 100f)) + "\n"
                + I18n.get("stats.equipment", s.weapon == null
                        ? I18n.get("equip.none")
                        : I18n.get("weapon." + s.weapon.name().toLowerCase(Locale.ROOT)))
                + (s.deserted ? "\n" + I18n.get("stats.deserted") : "");
    }

    private static String describeSheep(Fauna.Sheep s, Fauna fauna) {
        return I18n.get(s.adult() ? "stats.sheep" : "stats.lamb") + "\n"
                + I18n.get("stats.age", (int) s.ageDays) + "\n"
                + I18n.get("stats.hunger", percent(s.hunger)) + "\n"
                + I18n.get("stats.grass", percent(fauna.grassAt(s.x, s.z)));
    }

    private static String describePlant(Vegetation.Plant p, Vegetation vegetation, double day) {
        return I18n.get("plant." + p.species.name().toLowerCase(Locale.ROOT)) + "\n"
                + I18n.get("stats.age", (int) (day - p.birthDay)) + "\n"
                + I18n.get("stats.lifespan", (int) p.lifespan) + "\n"
                + I18n.get("stats.size", percent(vegetation.scaleOf(p, day)));
    }

    private static String describeGround(BattleMap map, Fauna fauna, float x, float z) {
        int ix = Math.round(x);
        int iz = Math.round(z);
        WorldMap.Terrain t = map.terrain(clamp(ix), clamp(iz));
        float altitude = map.height(clamp(ix), clamp(iz)) - map.waterLine();
        return I18n.get("terrain." + t.name().toLowerCase(Locale.ROOT)) + "\n"
                + I18n.get("stats.altitude", Math.round(Math.max(0f, altitude) * 1000f)) + "\n"
                + I18n.get("stats.grass", percent(fauna.grassAt(x, z)));
    }

    private static int percent(float value) {
        return Math.round(Math.max(0f, Math.min(1f, value)) * 100f);
    }

    private static int clamp(int v) {
        return v < 0 ? 0 : Math.min(BattleMap.VERTS - 1, v);
    }

    private static float plantHeight(Vegetation.Plant p) {
        // Single source of truth: a second copy here silently drifted from the
        // renderer's and put every hit box at the wrong height.
        return VegetationMesh.heightOf(p.species);
    }

    /**
     * Where the cursor points on the ground, or null when it misses.
     */
    public static Vector3f groundPoint(Camera cam, Vector2f cursor, BattleMap map) {
        Pick p = ground(cam, cursor, map);
        return p.kind == Kind.GROUND ? new Vector3f(p.x, 0f, p.z) : null;
    }

    private static String describeVillage(Settlement s) {
        String state = "";
        if (s.alarm > 0f && s.attacker != null) {
            state = "\n" + (s.attacker.posture == Warband.Posture.PASSIVE
                    ? I18n.get("stats.persuaded", Math.round(Math.min(1f, s.persuasion) * 100f))
                    : I18n.get("stats.underattack"));
        }
        return s.name + "\n"
                + I18n.get("stats.owner", I18n.get(s.owner.key())) + "\n"
                + I18n.get("stats.loyalty", percent(s.loyalty)) + "\n"
                + I18n.get("stats.population", s.population(), s.capacity) + "\n"
                + I18n.get("stats.food", Math.round(s.food)) + "\n"
                + I18n.get("stats.wood", Math.round(s.wood)) + "\n"
                + I18n.get("stats.boats", s.boats) + "\n"
                + I18n.get("stats.weapons", arms(s)) + "\n"
                + I18n.get("stats.trades", trades(s)) + state;
    }

    /**
     * Only the trades actually present, in a single readable line.
     */
    private static String trades(Settlement s) {
        int[] counts = new int[Settlement.Job.values().length];
        for (Settlement.Villager v : s.villagers) {
            counts[v.job.ordinal()]++;
        }
        StringBuilder text = new StringBuilder();
        for (Settlement.Job job : Settlement.Job.values()) {
            if (counts[job.ordinal()] == 0) {
                continue;
            }
            if (text.length() > 0) {
                text.append(", ");
            }
            text.append(counts[job.ordinal()]).append(' ')
                    .append(I18n.get("job." + job.name().toLowerCase(Locale.ROOT)));
        }
        return text.length() == 0 ? I18n.get("stats.none.weapons") : text.toString();
    }

    /**
     * Only the arms a village actually holds, so the line stays readable.
     */
    private static String arms(Settlement s) {
        StringBuilder text = new StringBuilder();
        for (Settlement.Weapon w : Settlement.Weapon.values()) {
            int count = s.weapons[w.ordinal()];
            if (count == 0) {
                continue;
            }
            if (text.length() > 0) {
                text.append(", ");
            }
            text.append(count).append(' ')
                    .append(I18n.get("weapon." + w.name().toLowerCase(Locale.ROOT)));
        }
        return text.length() == 0 ? I18n.get("stats.none.weapons") : text.toString();
    }

    private static String describeVillager(Settlement.Villager v, Settlement s) {
        String load = !v.carrying ? I18n.get("stats.carrying.none")
                : I18n.get("stats.carrying", I18n.get(
                        v.job == Settlement.Job.LUMBERJACK ? "load.timber" : "load.food",
                        Math.round(v.load * 10f) / 10f));
        return I18n.get("stats.owner", I18n.get(s.owner.key())) + "\n"
                + I18n.get("stats.health", v.health, Settlement.Villager.MAX_HEALTH) + "\n"
                + I18n.get("stats.age", (int) v.ageDays) + "\n"
                + I18n.get("stats.equipment", equipment(v)) + "\n"
                + load;
    }

    /**
     * Kit carried, listed in the same line whether or not there is any.
     */
    private static String equipment(Settlement.Villager v) {
        StringBuilder text = new StringBuilder();
        if (v.hasBoat) {
            text.append(I18n.get("equip.boat"));
        }
        if (v.weapon != null) {
            if (text.length() > 0) {
                text.append(", ");
            }
            text.append(I18n.get("weapon."
                    + v.weapon.name().toLowerCase(Locale.ROOT)));
        }
        return text.length() == 0 ? I18n.get("equip.none") : text.toString();
    }
}
