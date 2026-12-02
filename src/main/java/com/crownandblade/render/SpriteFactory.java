package com.crownandblade.render;

import com.crownandblade.core.GameClock;
import com.crownandblade.world.Faction;
import com.crownandblade.world.Remnants;
import com.crownandblade.world.Fauna;
import com.crownandblade.world.Settlement;
import com.crownandblade.world.Vegetation;
import com.jme3.math.ColorRGBA;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static com.crownandblade.render.Shape.darker;
import static com.crownandblade.render.Shape.hsb;
import static com.crownandblade.render.Shape.lerp;
import static com.crownandblade.render.Shape.rnd;

/**
 * Builds and caches every procedural shape the game draws.
 *
 * Shape code lives here and nowhere else, so a renderer only asks for a shape
 * and places it. Shapes are immutable and a region draws thousands of copies of
 * a handful of them, so everything is cached on its full identity - species,
 * season and variant.
 *
 * The tree builders come from the All Our Winters factory: a conifer is a
 * shaded trunk with flared roots and lit tiers, a broadleaf is a crown built
 * from overlapping shaded clusters. Both change with the season - spring
 * blossom, summer fruit, autumn colour, winter snow caps and bare branches.
 */
public final class SpriteFactory {

    private static final Map<String, Shape> CACHE = new ConcurrentHashMap<>();

    private SpriteFactory() {
    }

    public static Shape plant(Vegetation.Species species, GameClock.Season season, int variant) {
        int form = Math.floorMod(variant, Vegetation.VARIANTS);
        int s = seasonIndex(season);
        return CACHE.computeIfAbsent(species + "_" + s + "_" + form,
                k -> buildPlant(species, s, variantSeed(species, form)));
    }

    /**
     * Drops every cached shape; call after editing shape code at runtime.
     */
    public static void clear() {
        CACHE.clear();
    }

    private static int seasonIndex(GameClock.Season season) {
        switch (season) {
            case SPRING:
                return 0;
            case AUTUMN:
                return 2;
            case WINTER:
                return 3;
            case SUMMER:
            default:
                return 1;
        }
    }

    private static long variantSeed(Vegetation.Species species, int form) {
        return (species.ordinal() * 31L + form + 1L) * 0x9E3779B97F4A7C15L;
    }

    private static Shape buildPlant(Vegetation.Species species, int season, long seed) {
        switch (species) {
            case CONIFER:
                return conifer(seed, season);
            case BROADLEAF:
                return broadleaf(seed, season);
            case SHRUB:
            default:
                return shrub(seed, season);
        }
    }

    // ------------------------------------------------------------- weather
    public static Shape raindrop() {
        return CACHE.computeIfAbsent("raindrop", k -> buildRaindrop());
    }

    public static Shape snowflake() {
        return CACHE.computeIfAbsent("snowflake", k -> buildSnowflake());
    }

    private static Shape buildRaindrop() {
        Shape.Builder b = Shape.builder();
        ColorRGBA core = new ColorRGBA(0.66f, 0.76f, 0.94f, 1f);
        ColorRGBA tail = new ColorRGBA(0.42f, 0.52f, 0.74f, 1f);
        // A streak, not a droplet: at speed a drop is a smear, and a round
        // bead reads as hail.
        b.line(0.05, 0.02, -0.04, 0.90, 0.035, tail);
        b.line(0.05, 0.02, 0.00, 0.42, 0.045, core);
        b.ellipse(0.05, 0.03, 0.045, 0.06, core);
        return b.build();
    }

    private static Shape buildSnowflake() {
        Shape.Builder b = Shape.builder();
        ColorRGBA white = new ColorRGBA(0.97f, 0.98f, 1.0f, 1f);
        ColorRGBA halo = new ColorRGBA(0.82f, 0.88f, 0.98f, 1f);
        b.ellipse(0, 0.5, 0.42, 0.42, halo);
        for (int i = 0; i < 3; i++) {
            double a = i * Math.PI / 3;
            double dx = Math.cos(a) * 0.34, dy = Math.sin(a) * 0.34;
            b.line(-dx, 0.5 - dy, dx, 0.5 + dy, 0.09, white);
        }
        b.ellipse(0, 0.5, 0.13, 0.13, white);
        return b.build();
    }

    // ------------------------------------------------------------- village
    public static Shape house(Settlement.HouseKind kind, int variant) {
        int form = Math.floorMod(variant, Settlement.VARIANTS);
        return CACHE.computeIfAbsent("house_" + kind + "_" + form,
                k -> buildHouse(kind, vseed(form, 3)));
    }

    public static Shape centre(Settlement.Centre kind) {
        return CACHE.computeIfAbsent("centre_" + kind,
                k -> kind == Settlement.Centre.WELL ? buildWell() : buildMonument());
    }

    /**
     * One clump of crop, at one of five growth stages.
     */
    public static Shape crop(Settlement.Crop type, float growth, int variant) {
        int stage = Math.max(0, Math.min(4, (int) (growth * 5f)));
        int form = Math.floorMod(variant, Settlement.VARIANTS);
        return CACHE.computeIfAbsent("crop_" + type + "_" + stage + "_" + form,
                k -> buildCrop(type, stage, vseed(form, 5)));
    }

    public static Shape villager(Settlement.Job job, Faction faction, Settlement.Pose pose,
            int variant, int frame) {
        int form = Math.floorMod(variant, Settlement.VARIANTS);
        int f = frame & 3;
        return CACHE.computeIfAbsent(
                "vil_" + job + "_" + faction + "_" + pose + "_" + form + "_" + f,
                k -> buildVillager(job, faction, pose, vseed(form, 7), f));
    }

    public static Shape remnant(Remnants.Kind kind, int variant) {
        int form = Math.floorMod(variant, 4);
        return CACHE.computeIfAbsent("rem_" + kind + "_" + form,
                k -> kind == Remnants.Kind.STUMP
                        ? buildStump(vseed(form, 11)) : buildBones(vseed(form, 13)));
    }

    private static Shape buildStump(long s) {
        Shape.Builder b = Shape.builder();
        ColorRGBA bark = new ColorRGBA(0.38f, 0.26f, 0.14f, 1f);
        ColorRGBA wood = new ColorRGBA(0.78f, 0.63f, 0.38f, 1f);
        ColorRGBA moss = new ColorRGBA(0.30f, 0.45f, 0.24f, 1f);

        b.tri(-0.42, 0, -0.24, 0.16, -0.24, 0, darker(bark));
        b.tri(0.42, 0, 0.24, 0.16, 0.24, 0, bark);
        b.rectGrad(-0.26, 0, 0.52, 0.52 + 0.16 * rnd(s, 1), darker(bark), bark);
        // The cut face catches the light: pale heartwood with a ring or two.
        b.ellipseGrad(0, 0.56 + 0.16 * rnd(s, 1), 0.27, 0.11, darker(wood), wood);
        b.arc(0, 0.56 + 0.16 * rnd(s, 1), 0.16, 0.06, 0, Math.PI * 2, darker(wood));
        if (rnd(s, 4) < 0.6) {
            b.ellipse(-0.20, 0.12, 0.12, 0.07, moss);
        }
        return b.build();
    }

    private static Shape buildBones(long s) {
        Shape.Builder b = Shape.builder();
        // Weathered brown, not ivory: fresh white bone reads as a live animal
        // lying down, which is exactly how the old version looked.
        ColorRGBA bone = new ColorRGBA(0.58f, 0.48f, 0.34f, 1f);
        ColorRGBA boneShade = new ColorRGBA(0.40f, 0.32f, 0.22f, 1f);
        ColorRGBA hollow = new ColorRGBA(0.18f, 0.14f, 0.10f, 1f);

        // Scattered remains lying flat: a spine with ribs off it, two loose
        // long bones and a skull - not a silhouette of the animal.
        b.line(-0.34, 0.05, 0.30, 0.09, 0.045, boneShade);
        for (int i = 0; i < 5; i++) {
            double px = -0.28 + i * 0.13;
            double lean = (rnd(s, 10 + i) - 0.5) * 0.5;
            b.line(px, 0.06, px + lean * 0.18, 0.22 + 0.05 * rnd(s, 20 + i),
                    0.035, i % 2 == 0 ? bone : boneShade);
            b.line(px, 0.06, px + lean * 0.18 - 0.02, 0.02, 0.03, boneShade);
        }
        for (int i = 0; i < 2; i++) {
            double bx = -0.10 + i * 0.30;
            double by = -0.04 - i * 0.03;
            b.line(bx, by, bx + 0.22, by + 0.05, 0.038, bone);
            b.ellipse(bx, by, 0.035, 0.030, bone);
            b.ellipse(bx + 0.22, by + 0.05, 0.035, 0.030, bone);
        }
        double hx = 0.44 + 0.05 * rnd(s, 1);
        b.ellipseGrad(hx, 0.13, 0.15, 0.12, boneShade, bone);
        b.ellipse(hx + 0.13, 0.09, 0.09, 0.06, bone);
        b.ellipse(hx + 0.03, 0.15, 0.045, 0.045, hollow);
        b.line(hx + 0.02, 0.04, hx + 0.20, 0.05, 0.025, boneShade);
        return b.build();
    }

    /**
     * Banner over a village square - the colour readable from any distance.
     */
    public static Shape banner(Faction faction) {
        return CACHE.computeIfAbsent("banner_" + faction, k -> buildBanner(faction));
    }

    private static Shape buildBanner(Faction faction) {
        Shape.Builder b = Shape.builder();
        ColorRGBA pole = new ColorRGBA(0.36f, 0.25f, 0.14f, 1f);
        ColorRGBA cloth = faction.colour();
        ColorRGBA clothShade = faction.shade();

        b.rectGrad(-0.035, 0, 0.07, 0.88, darker(pole), pole);
        b.ellipse(0, 0.90, 0.05, 0.05, new ColorRGBA(0.86f, 0.73f, 0.31f, 1f));
        // Two triangles rather than a rectangle: cloth hangs, it does not tile.
        b.tri(0.03, 0.86, 0.03, 0.62, 0.56, 0.66, cloth);
        b.tri(0.03, 0.62, 0.03, 0.40, 0.56, 0.66, clothShade);
        b.tri(0.03, 0.86, 0.03, 0.72, 0.26, 0.76,
                lerp(cloth, new ColorRGBA(1f, 1f, 1f, 1f), 0.28f));
        return b.build();
    }

    private static long vseed(int form, int salt) {
        return (form * 31L + salt + 1L) * 0x9E3779B97F4A7C15L;
    }

    /**
     * A dwelling, in one of three builds.
     *
     * Variety here matters more than in most sprites: a village is mostly
     * houses, and eight copies of one silhouette read as a barracks. The three
     * builds differ in proportion and roof, not just in colour, because at this
     * size shape survives the distance and hue does not.
     */
    private static Shape buildHouse(Settlement.HouseKind kind, long s) {
        Shape.Builder b = Shape.builder();
        ColorRGBA wall = hsb((int) (30 + 26 * rnd(s, 4)), 0.40f, 0.72f);
        ColorRGBA beam = new ColorRGBA(0.33f, 0.21f, 0.12f, 1f);
        ColorRGBA stone = new ColorRGBA(0.46f, 0.46f, 0.52f, 1f);
        ColorRGBA glow = new ColorRGBA(0.96f, 0.74f, 0.34f, 1f);

        boolean thatch = kind != Settlement.HouseKind.BARN;
        ColorRGBA roof = thatch
                ? hsb((int) (34 + 12 * rnd(s, 5)), 0.55f, 0.46f)
                : hsb((int) (8 + 14 * rnd(s, 5)), 0.72f, 0.44f);
        ColorRGBA roofLit = lerp(roof, new ColorRGBA(1.0f, 0.94f, 0.78f, 1f), 0.26f);

        double w;
        double wallTop;
        double eaves;
        switch (kind) {
            case LONGHOUSE:
                w = 1.05 + 0.12 * rnd(s, 1);
                wallTop = 0.46 + 0.06 * rnd(s, 2);
                eaves = 0.14;
                break;
            case BARN:
                w = 0.86 + 0.10 * rnd(s, 1);
                wallTop = 0.62 + 0.08 * rnd(s, 2);
                eaves = 0.08;
                break;
            case COTTAGE:
            default:
                w = 0.62 + 0.10 * rnd(s, 1);
                wallTop = 0.52 + 0.10 * rnd(s, 2);
                eaves = 0.11;
                break;
        }
        double base = 0.09;

        b.rectGrad(-w / 2, 0, w, base, darker(stone), stone);
        for (int i = 0; i < 4; i++) {
            b.ellipse(-w / 2 + w * (0.15 + 0.24 * i), base * 0.5,
                    w * 0.08, base * 0.34, i % 2 == 0 ? stone : darker(stone));
        }
        b.rectGrad(-w / 2, base, w, wallTop - base, darker(wall), wall);

        b.line(-w / 2, base, -w / 2, wallTop, 0.05, beam);
        b.line(w / 2, base, w / 2, wallTop, 0.05, beam);
        b.line(-w / 2, wallTop, w / 2, wallTop, 0.05, beam);
        b.line(-w / 2, base, w / 2, wallTop, 0.038, beam);
        if (kind == Settlement.HouseKind.LONGHOUSE) {
            b.line(w / 2, base, -w / 2, wallTop, 0.038, beam);
            b.line(0, base, 0, wallTop, 0.04, beam);
        }

        if (kind == Settlement.HouseKind.BARN) {
            // Big double doors and no windows: a store, not a home.
            double dw = w * 0.46;
            b.rectGrad(-dw / 2, base, dw, (wallTop - base) * 0.82,
                    darker(beam), new ColorRGBA(0.44f, 0.30f, 0.16f, 1f));
            b.line(0, base, 0, base + (wallTop - base) * 0.82, 0.03, darker(beam));
            b.line(-dw / 2, base + (wallTop - base) * 0.4, dw / 2,
                    base + (wallTop - base) * 0.4, 0.03, darker(beam));
        } else {
            double dw = w * 0.22;
            double dh = (wallTop - base) * 0.66;
            double dx = rnd(s, 7) < 0.5 ? -w * 0.30 : w * 0.10;
            b.rect(dx - 0.03, base, dw + 0.06, dh + 0.03, beam);
            b.rectGrad(dx, base, dw, dh, darker(beam),
                    new ColorRGBA(0.44f, 0.30f, 0.16f, 1f));
            b.ellipse(dx + dw * 0.78, base + dh * 0.5, 0.022, 0.028,
                    new ColorRGBA(0.78f, 0.74f, 0.62f, 1f));

            double wy = base + (wallTop - base) * 0.46;
            double wx = dx > 0 ? -w * 0.32 : w * 0.14;
            b.rect(wx - 0.02, wy - 0.02, w * 0.17 + 0.04,
                    (wallTop - base) * 0.26 + 0.04, beam);
            b.rect(wx, wy, w * 0.17, (wallTop - base) * 0.26, glow);
            b.line(wx + w * 0.085, wy, wx + w * 0.085,
                    wy + (wallTop - base) * 0.26, 0.012, beam);
            if (kind == Settlement.HouseKind.LONGHOUSE) {
                b.rect(wx + w * 0.30, wy, w * 0.17, (wallTop - base) * 0.26, glow);
            }
        }

        double peak = 1.0;
        b.tri(-w / 2 - eaves, wallTop, 0.01, peak, 0.01, wallTop, darker(roof));
        b.tri(-0.01, wallTop, 0.01, peak, w / 2 + eaves, wallTop, roofLit);
        b.line(-w / 2 - eaves, wallTop, w / 2 + eaves, wallTop, 0.05, darker(darker(roof)));
        if (thatch) {
            // Ridge binding: the detail that separates thatch from a plain wedge.
            b.line(-0.10, peak - 0.06, 0.10, peak - 0.06, 0.045, darker(darker(roof)));
            b.line(0, peak, 0, wallTop + (peak - wallTop) * 0.45, 0.03, roofLit);
        } else {
            for (int i = 1; i < 4; i++) {
                double t = i / 4.0;
                b.line(-(w / 2 + eaves) * (1 - t), wallTop + (peak - wallTop) * t,
                        (w / 2 + eaves) * (1 - t), wallTop + (peak - wallTop) * t,
                        0.022, darker(roof));
            }
        }

        if (kind != Settlement.HouseKind.BARN && rnd(s, 9) < 0.7) {
            double cx = w * 0.26;
            double cy = wallTop + (peak - wallTop) * (1 - cx / (w / 2 + eaves));
            b.rectGrad(cx - 0.05, cy - 0.04, 0.10, 0.26, darker(stone), stone);
            b.rect(cx - 0.07, cy + 0.20, 0.14, 0.04, darker(stone));
        }
        return b.build();
    }

    private static Shape buildWell() {
        Shape.Builder b = Shape.builder();
        ColorRGBA stone = new ColorRGBA(0.52f, 0.52f, 0.56f, 1f);
        ColorRGBA wood = new ColorRGBA(0.42f, 0.28f, 0.17f, 1f);

        b.rectGrad(-0.30, 0, 0.60, 0.34, darker(stone), stone);
        b.line(-0.30, 0.17, 0.30, 0.17, 0.03, darker(stone));
        b.ellipse(0, 0.34, 0.30, 0.11, new ColorRGBA(0.10f, 0.26f, 0.50f, 1f));
        b.line(-0.24, 0.30, -0.24, 0.82, 0.06, wood);
        b.line(0.24, 0.30, 0.24, 0.82, 0.06, wood);
        b.line(-0.24, 0.78, 0.24, 0.78, 0.05, darker(wood));
        b.tri(-0.40, 0.76, 0, 1.0, 0.40, 0.76, new ColorRGBA(0.62f, 0.28f, 0.18f, 1f));
        b.rect(-0.08, 0.34, 0.16, 0.13, wood);
        return b.build();
    }

    private static Shape buildMonument() {
        Shape.Builder b = Shape.builder();
        ColorRGBA stone = new ColorRGBA(0.60f, 0.60f, 0.64f, 1f);
        ColorRGBA lit = new ColorRGBA(0.80f, 0.80f, 0.84f, 1f);
        ColorRGBA gold = new ColorRGBA(0.95f, 0.82f, 0.28f, 1f);

        b.rectGrad(-0.34, 0, 0.68, 0.12, darker(stone), stone);
        b.rectGrad(-0.24, 0.12, 0.48, 0.10, darker(stone), stone);
        b.tri(-0.16, 0.22, 0.16, 0.22, 0, 0.88, stone);
        b.tri(-0.16, 0.22, 0, 0.88, -0.05, 0.88, lit);
        b.tri(-0.09, 0.82, 0.09, 0.82, 0, 1.0, gold);
        return b.build();
    }

    /**
     * A clump of one crop.
     *
     * Fields are rectangles of tilled earth painted into the terrain; what
     * grows on them is scattered clumps like this. Drawing a whole field as one
     * sprite is what made it read as a billboard standing in a meadow rather
     * than as ground under cultivation.
     */
    private static Shape buildCrop(Settlement.Crop type, int stage, long s) {
        Shape.Builder b = Shape.builder();
        if (stage == 0) {
            // Just sown: a few shoots, so bare tilled soil still shows through.
            ColorRGBA shoot = new ColorRGBA(0.42f, 0.68f, 0.30f, 1f);
            for (int i = 0; i < 3; i++) {
                double px = (rnd(s, 10 + i) - 0.5) * 0.5;
                b.line(px, 0, px + 0.04, 0.14 + 0.06 * rnd(s, 20 + i), 0.05, shoot);
            }
            return b.build();
        }

        double h = 0.22 + stage * 0.19;
        boolean ripe = stage >= 4;

        switch (type) {
            case ROOTS: {
                // Leafy tops with the shoulder of a root showing at the base.
                ColorRGBA leaf = new ColorRGBA(0.26f, 0.52f, 0.22f, 1f);
                ColorRGBA leafLit = new ColorRGBA(0.42f, 0.70f, 0.30f, 1f);
                ColorRGBA root = ripe ? new ColorRGBA(0.80f, 0.42f, 0.16f, 1f)
                        : new ColorRGBA(0.62f, 0.44f, 0.26f, 1f);
                for (int i = 0; i < 5; i++) {
                    double a = Math.PI * (0.15 + 0.7 * i / 4.0);
                    b.ellipseRot(Math.cos(a) * 0.22, h * 0.45 + Math.sin(a) * 0.10,
                            h * 0.55, 0.10, a - 1.2, i % 2 == 0 ? leaf : leafLit);
                }
                if (ripe) {
                    b.ellipseGrad(0, 0.06, 0.20, 0.10, darker(root), root);
                }
                return b.build();
            }
            case FLAX: {
                // Thin stems with blue heads - reads differently from grain at
                // a glance, which is the entire point of having three crops.
                ColorRGBA stem = new ColorRGBA(0.44f, 0.62f, 0.34f, 1f);
                ColorRGBA bloom = new ColorRGBA(0.52f, 0.60f, 0.88f, 1f);
                for (int i = 0; i < 6; i++) {
                    double px = (rnd(s, 30 + i) - 0.5) * 0.62;
                    double ph = h * (0.85 + 0.3 * rnd(s, 40 + i));
                    b.line(px, 0, px + 0.05, ph, 0.045, stem);
                    if (stage >= 2) {
                        b.ellipse(px + 0.05, ph, 0.06, 0.05, bloom);
                    }
                }
                return b.build();
            }
            case WHEAT:
            default: {
                ColorRGBA stalk = ripe ? new ColorRGBA(0.80f, 0.68f, 0.26f, 1f)
                        : new ColorRGBA(0.36f, 0.64f, 0.24f, 1f);
                ColorRGBA stalkLit = ripe ? new ColorRGBA(0.96f, 0.86f, 0.42f, 1f)
                        : new ColorRGBA(0.52f, 0.82f, 0.34f, 1f);
                for (int i = 0; i < 6; i++) {
                    double px = (rnd(s, 10 + i) - 0.5) * 0.66;
                    double ph = h * (0.82 + 0.36 * rnd(s, 20 + i));
                    b.line(px, 0, px + 0.05, ph, 0.055, stalk);
                    b.line(px + 0.02, ph * 0.35, px + 0.05, ph, 0.022, stalkLit);
                    if (ripe) {
                        b.ellipseGrad(px + 0.05, ph + 0.04, 0.05, 0.09,
                                darker(stalkLit), stalkLit);
                    }
                }
                return b.build();
            }
        }
    }

    private static Shape buildVillager(Settlement.Job job, Faction faction,
            Settlement.Pose pose, long s, int frame) {
        boolean carrying = pose == Settlement.Pose.CARRY;
        Shape.Builder b = Shape.builder();
        // Allegiance is worn, not tinted over the whole sprite: a global tint
        // would turn skin and tools red along with the tunic.
        ColorRGBA cloth = faction == Faction.NEUTRAL
                ? hsb((int) (20 + 260 * rnd(s, 3)), 0.45f, 0.62f)
                : lerp(faction.colour(), new ColorRGBA(0.5f, 0.5f, 0.5f, 1f),
                        (float) rnd(s, 3) * 0.22f);
        ColorRGBA clothDark = darker(cloth);
        ColorRGBA skin = lerp(new ColorRGBA(1.0f, 0.85f, 0.65f, 1f),
                new ColorRGBA(0.62f, 0.44f, 0.32f, 1f), (float) rnd(s, 6));
        ColorRGBA hair = hsb((int) (20 + 30 * rnd(s, 7)), 0.75f, 0.35f);
        ColorRGBA dark = new ColorRGBA(0.10f, 0.10f, 0.11f, 1f);
        ColorRGBA wood = new ColorRGBA(0.50f, 0.35f, 0.19f, 1f);
        ColorRGBA steel = new ColorRGBA(0.78f, 0.80f, 0.86f, 1f);

        boolean walking = pose == Settlement.Pose.WALK || pose == Settlement.Pose.CARRY;
        double swingA = walking ? (frame == 1 ? 0.09 : (frame == 3 ? -0.09 : 0)) : -0.07;
        double swingB = walking ? -swingA : 0.07;

        // Work swings on a two-beat cycle: wind up, strike. Walking legs swing
        // on four, which is why the two cannot share one phase.
        double effort = (frame == 0 || frame == 2) ? 1.0 : 0.15;
        double crouch = pose == Settlement.Pose.TILL ? 0.10
                : (pose == Settlement.Pose.FISH ? 0.02 : 0.0);

        b.line(-0.09, 0.44 - crouch, -0.09 + swingA, 0.02, 0.09, dark);
        b.line(0.09, 0.44 - crouch, 0.09 + swingB, 0.02, 0.09, dark);
        b.rectGrad(-0.19, 0.40 - crouch, 0.38, 0.36, clothDark, cloth);
        b.rect(-0.19, 0.50 - crouch, 0.38, 0.05, new ColorRGBA(0.30f, 0.20f, 0.10f, 1f));

        if (carrying) {
            // The load rides on the back, which is how you tell at a glance
            // that this one is heading home rather than out.
            b.ellipseGrad(-0.26, 0.72, 0.17, 0.15, darker(wood),
                    new ColorRGBA(0.70f, 0.56f, 0.30f, 1f));
        }

        // Working hand position: high on the wind-up, low on the strike.
        double hx;
        double hy;
        switch (pose) {
            case CHOP:
                hx = 0.30 + 0.10 * effort;
                hy = 0.52 + 0.52 * effort;
                break;
            case TILL:
                hx = 0.26 + 0.08 * effort;
                hy = 0.22 + 0.30 * effort;
                break;
            case HUNT:
                hx = 0.34 + 0.22 * (1 - effort);
                hy = 0.62;
                break;
            case FISH:
                hx = 0.30;
                hy = 0.66 + 0.05 * effort;
                break;
            default:
                hx = 0.25 - swingB * 0.6;
                hy = 0.46;
                break;
        }

        b.line(-0.16, 0.74 - crouch, -0.24 - swingA * 0.6, 0.48 - crouch, 0.08, clothDark);
        b.line(0.16, 0.74 - crouch, hx, hy, 0.08, cloth);
        b.ellipse(-0.25 - swingA * 0.6, 0.46 - crouch, 0.05, 0.05, skin);
        b.ellipse(hx, hy, 0.05, 0.05, skin);

        b.ellipseGrad(0, 0.90 - crouch, 0.15, 0.15, darker(skin), skin);
        b.arc(0, 0.93 - crouch, 0.16, 0.15, 0, Math.PI, hair);
        b.ellipse(-0.05, 0.90 - crouch, 0.025, 0.025, dark);
        b.ellipse(0.05, 0.90 - crouch, 0.025, 0.025, dark);
        // The tool hangs off the working hand, so it follows the pose for free.
        double tilt = pose == Settlement.Pose.WALK || pose == Settlement.Pose.CARRY
                ? 1.0 : (0.15 + 0.85 * (1 - effort));
        switch (job) {
            case FARMER: {
                double tx = hx + 0.05 + 0.22 * (1 - tilt);
                double ty = hy + 0.52 * tilt - 0.30 * (1 - tilt);
                b.line(hx, hy, tx, ty, 0.045, wood);
                b.line(tx, ty, tx + 0.18, ty - 0.10, 0.05, steel);
                break;
            }
            case LUMBERJACK: {
                double tx = hx + 0.06 + 0.26 * (1 - tilt);
                double ty = hy + 0.48 * tilt - 0.34 * (1 - tilt);
                b.line(hx, hy, tx, ty, 0.05, wood);
                b.tri(tx, ty, tx + 0.20, ty + 0.10, tx + 0.04, ty - 0.16, steel);
                break;
            }
            case FISHER:
                b.line(hx, hy, hx + 0.34, hy + 0.44, 0.035, wood);
                b.line(hx + 0.34, hy + 0.44, hx + 0.46, hy - 0.02, 0.012,
                        new ColorRGBA(0.88f, 0.88f, 0.93f, 1f));
                if (pose == Settlement.Pose.FISH) {
                    b.ellipse(hx + 0.47, hy - 0.06, 0.05, 0.07,
                            new ColorRGBA(0.92f, 0.30f, 0.24f, 1f));
                }
                break;
            case HUNTER:
            default: {
                double tx = hx + 0.04 + 0.30 * (1 - tilt);
                double ty = hy + 0.60 * tilt - 0.20 * (1 - tilt);
                b.line(hx - 0.10 * tilt, hy - 0.20 * tilt, tx, ty, 0.04, wood);
                b.tri(tx, ty, tx - 0.06, ty - 0.14, tx + 0.10, ty - 0.10, steel);
                break;
            }
        }
        return b.build();
    }

    // ------------------------------------------------------------- animals
    /**
     * Sheep and lamb, four walk frames. Ported from the AOW animal builder.
     */
    public static Shape sheep(boolean adult, int variant, int frame) {
        int form = Math.floorMod(variant, Fauna.VARIANTS);
        int f = frame & 3;
        return CACHE.computeIfAbsent("sheep_" + adult + "_" + form + "_" + f,
                k -> buildSheep(adult, (form + 1L) * 0x9E3779B97F4A7C15L, f));
    }

    /**
     * Bird in one of three wingbeat frames.
     */
    public static Shape bird(int frame) {
        int f = Math.floorMod(frame, 3);
        return CACHE.computeIfAbsent("bird_" + f, k -> buildBird(f));
    }

    private static Shape buildSheep(boolean adult, long s, int frame) {
        Shape.Builder b = Shape.builder();
        double u = adult ? 0.62 : 0.52;

        ColorRGBA wool = new ColorRGBA(0.95f, 0.95f, 0.95f, 1f);
        ColorRGBA woolShade = new ColorRGBA(0.74f, 0.74f, 0.80f, 1f);
        ColorRGBA woolLit = new ColorRGBA(1f, 1f, 1f, 1f);
        ColorRGBA face = new ColorRGBA(0.16f, 0.15f, 0.17f, 1f);
        ColorRGBA faceLit = new ColorRGBA(0.30f, 0.28f, 0.30f, 1f);
        ColorRGBA eyeWhite = new ColorRGBA(0.95f, 0.95f, 0.98f, 1f);

        // Diagonal gait: front and rear legs on opposite sides swing together.
        double swingA = frame == 1 ? 0.05 : (frame == 3 ? -0.05 : 0);
        double swingB = frame == 3 ? 0.05 : (frame == 1 ? -0.05 : 0);

        b.line(-0.30 * u + 0.7, 0.42 * u, -0.30 * u + swingA + 0.7, 0.02 * u, 0.055 * u, faceLit);
        b.line(-0.10 * u + 0.7, 0.42 * u, -0.10 * u + swingB + 0.7, 0.02 * u, 0.055 * u, face);
        b.line(0.12 * u + 0.7, 0.42 * u, 0.12 * u + swingA + 0.7, 0.02 * u, 0.055 * u, face);
        b.line(0.32 * u + 0.7, 0.42 * u, 0.32 * u + swingB + 0.7, 0.02 * u, 0.055 * u, faceLit);

        b.ellipseGrad(-0.05 * u + 0.7, 0.60 * u, 0.62 * u, 0.40 * u, woolShade, wool);
        int puffs = 4 + (int) (rnd(s, 2) * 2);
        for (int i = 0; i < puffs; i++) {
            double a = Math.PI * (0.10 + 0.80 * i / (puffs - 1.0));
            double px = -0.05 * u + Math.cos(a) * 0.58 * u + 0.7;
            double py = 0.60 * u + Math.sin(a) * 0.36 * u;
            double pr = (0.18 + 0.06 * rnd(s, 20 + i)) * u;
            b.ellipseGrad(px, py, pr, pr * 0.92, woolShade, wool);
        }
        b.ellipse(-0.30 * u + 0.7, 0.84 * u, 0.20 * u, 0.14 * u, woolLit);
        b.ellipse(-0.62 * u + 0.7, 0.52 * u, 0.07 * u, 0.09 * u, wool);

        b.ellipseGrad(0.72 * u + 0.7, 0.52 * u, 0.20 * u, 0.24 * u, face, faceLit);
        b.ellipse(0.86 * u + 0.7, 0.42 * u, 0.13 * u, 0.10 * u, face);
        b.ellipseRot(0.60 * u + 0.7, 0.66 * u, 0.13 * u, 0.055 * u, 0.5, face);
        b.ellipse(0.66 * u + 0.7, 0.74 * u, 0.16 * u, 0.12 * u, wool);
        b.ellipse(0.80 * u + 0.7, 0.56 * u, 0.055 * u, 0.055 * u, eyeWhite);
        b.ellipse(0.81 * u + 0.7, 0.555 * u, 0.030 * u, 0.030 * u, face);
        return b.build();
    }

    private static Shape buildBird(int frame) {
        Shape.Builder b = Shape.builder();
        double u = 0.5;
        ColorRGBA dark = new ColorRGBA(0.10f, 0.10f, 0.16f, 1f);
        ColorRGBA body = new ColorRGBA(0.17f, 0.17f, 0.24f, 1f);
        ColorRGBA belly = new ColorRGBA(0.38f, 0.39f, 0.47f, 1f);
        ColorRGBA beak = new ColorRGBA(0.88f, 0.66f, 0.22f, 1f);
        double flap = frame == 1 ? 1.0 : (frame == 2 ? -0.55 : 0.2);

        wing(b, 0.02 * u, 0.02 * u, -0.42 * u, (0.14 + 0.42 * flap) * u, 0.12 * u, dark);
        b.tri(-0.30 * u, 0.03 * u, -0.86 * u, (0.20 - 0.05 * flap) * u, -0.58 * u, -0.02 * u, body);
        b.ellipseGrad(0, 0, 0.44 * u, 0.19 * u, dark, body);
        b.ellipse(0.02 * u, -0.05 * u, 0.28 * u, 0.08 * u, belly);
        b.ellipseGrad(0.42 * u, 0.09 * u, 0.16 * u, 0.145 * u, dark, body);
        b.tri(0.56 * u, 0.11 * u, 0.78 * u, 0.05 * u, 0.56 * u, 0.02 * u, beak);
        wing(b, 0.04 * u, 0.05 * u, -0.50 * u, (0.20 + 0.62 * flap) * u, 0.15 * u, body);
        return b.build();
    }

    /**
     * Wing as a rotated ellipse from shoulder to wingtip.
     */
    private static void wing(Shape.Builder b, double shX, double shY,
            double tipX, double tipY, double width, ColorRGBA c) {
        double angle = Math.atan2(tipY - shY, tipX - shX);
        double len = Math.hypot(tipX - shX, tipY - shY);
        b.ellipseRot((shX + tipX) * 0.5, (shY + tipY) * 0.5, len * 0.55, width, angle, c);
    }

    // --------------------------------------------------------------- trees
    private static Shape conifer(long s, int season) {
        Shape.Builder b = Shape.builder();
        ColorRGBA trunk = new ColorRGBA(0.45f, 0.30f, 0.15f, 1f);
        ColorRGBA snow = new ColorRGBA(0.95f, 0.96f, 1.0f, 1f);
        double trunkH = 0.30 + 0.10 * rnd(s, 1);

        b.rectGrad(-0.05, 0, 0.10, trunkH, darker(trunk), trunk);
        b.tri(-0.05, 0, -0.13, 0, -0.05, 0.08, darker(trunk));
        b.tri(0.05, 0, 0.13, 0, 0.05, 0.08, trunk);

        int hue = (int) (110 + rnd(s, 4) * 30) - (season == 2 ? 18 : 0);
        ColorRGBA pine = hsb(hue, 0.85f, 0.40f);
        ColorRGBA pineDark = hsb(hue, 0.90f, 0.25f);
        ColorRGBA pineLight = season == 3 ? new ColorRGBA(0.90f, 0.93f, 0.97f, 1f)
                : hsb(hue, 0.75f, 0.55f);

        int layers = 3 + (int) (rnd(s, 2) * 2);
        double top = 1.0 - trunkH * 0.6;
        double layerH = top / layers * 1.7;
        double y = trunkH * 0.75;
        double w = 0.30 + 0.10 * rnd(s, 7);

        for (int i = 0; i < layers; i++) {
            ColorRGBA c = (i == layers - 1) ? pineLight : (i % 2 == 0 ? pine : pineDark);
            double tipY = Math.min(1.0, y + layerH);
            b.tri(-w, y, w, y, 0, tipY, c);
            // Sunlit right edge of each tier.
            b.line(0, tipY, w * 0.85, y + layerH * 0.12, 0.025,
                    lerp(c, new ColorRGBA(1f, 1f, 1f, 1f), 0.25f));
            if (season == 3) {
                b.ellipse(0, tipY - 0.03, w * 0.24, 0.035, snow);
            }
            y += layerH * 0.6;
            w *= 0.7;
        }
        return b.build();
    }

    private static Shape broadleaf(long s, int season) {
        Shape.Builder b = Shape.builder();
        ColorRGBA trunk = new ColorRGBA(0.45f, 0.30f, 0.15f, 1f);
        ColorRGBA snow = new ColorRGBA(0.95f, 0.96f, 1.0f, 1f);
        double trunkH = 0.34 + 0.14 * rnd(s, 1);

        b.rectGrad(-0.07, 0, 0.14, trunkH, darker(trunk), trunk);
        b.line(-0.02, 0.05, -0.02, trunkH * 0.8, 0.018, darker(trunk));
        b.tri(-0.07, 0, -0.16, 0, -0.07, 0.10, darker(trunk));
        b.tri(0.07, 0, 0.16, 0, 0.07, 0.10, trunk);

        if (season == 3) {
            // Bare tree: limbs instead of a crown, then snow along the branches.
            ColorRGBA limb = darker(trunk);
            for (int i = 0; i < 5; i++) {
                double a = 0.6 + i * 0.45 + rnd(s, 60 + i) * 0.2;
                double ex = Math.cos(a) * 0.34, ey = trunkH + Math.sin(a) * 0.42;
                b.line(0, trunkH * 0.85, ex, Math.min(1.0, ey), 0.035, limb);
                b.line(ex, Math.min(1.0, ey), ex * 1.5, Math.min(1.0, ey + 0.10), 0.02, limb);
                b.ellipse(ex, Math.min(1.0, ey) + 0.02, 0.05, 0.02, snow);
            }
            return b.build();
        }

        ColorRGBA leaf, leafDark, leafLight;
        switch (season) {
            case 0: {
                int h = (int) (78 + rnd(s, 4) * 42);
                leaf = hsb(h, 0.70f, 0.62f);
                leafDark = hsb(h, 0.75f, 0.42f);
                leafLight = hsb(h, 0.55f, 0.78f);
                break;
            }
            case 2: {
                int h = (int) (8 + rnd(s, 4) * 38);
                leaf = hsb(h, 0.88f, 0.60f);
                leafDark = hsb(h, 0.92f, 0.40f);
                leafLight = hsb(h + 8, 0.80f, 0.75f);
                break;
            }
            default: {
                int h = (int) (60 + rnd(s, 4) * 60);
                leaf = hsb(h, 0.75f, 0.55f);
                leafDark = hsb(h, 0.80f, 0.35f);
                leafLight = hsb(h, 0.65f, 0.70f);
                break;
            }
        }

        double crownY = trunkH + 0.30;
        double baseR = 0.20 + 0.10 * rnd(s, 3);
        int clusters = 12 + (int) (rnd(s, 5) * 6);
        for (int i = 0; i < clusters; i++) {
            double angle = rnd(s, 10 + i) * Math.PI * 2;
            double dist = rnd(s, 20 + i) * 0.34;
            double cx = Math.cos(angle) * dist;
            double cy = crownY + Math.sin(angle) * dist * 0.7;
            double cr = baseR * (0.55 + 0.45 * rnd(s, 30 + i));
            ColorRGBA c = i % 3 == 0 ? leafDark : (i % 3 == 1 ? leaf : leafLight);
            b.ellipseGrad(cx, cy, cr, cr * 0.9, darker(c), c);
        }
        for (int i = 0; i < 4; i++) {
            // Sunlight from the upper left, the same direction the terrain uses.
            double cx = -0.18 + rnd(s, 40 + i) * 0.22;
            double cy = crownY + 0.14 + rnd(s, 50 + i) * 0.16;
            b.ellipse(cx, cy, baseR * 0.42, baseR * 0.36, leafLight);
        }

        if (season == 0) {
            for (int i = 0; i < 6; i++) {
                double cx = (rnd(s, 60 + i) - 0.5) * 0.55;
                double cy = crownY + (rnd(s, 70 + i) - 0.3) * 0.40;
                b.ellipse(cx, cy, 0.035, 0.035, new ColorRGBA(1f, 0.78f, 0.86f, 1f));
            }
        } else if (season == 1 && rnd(s, 80) < 0.5) {
            for (int i = 0; i < 4; i++) {
                double cx = (rnd(s, 81 + i) - 0.5) * 0.48;
                double cy = crownY + (rnd(s, 86 + i) - 0.4) * 0.36;
                b.ellipse(cx, cy, 0.03, 0.03, new ColorRGBA(0.92f, 0.18f, 0.20f, 1f));
                b.ellipse(cx - 0.01, cy + 0.01, 0.01, 0.01, new ColorRGBA(1f, 0.75f, 0.75f, 1f));
            }
        }
        return b.build();
    }

    private static Shape shrub(long s, int season) {
        Shape.Builder b = Shape.builder();
        boolean bare = season == 3;

        ColorRGBA bush = bare ? new ColorRGBA(0.34f, 0.32f, 0.26f, 1f)
                : (season == 2 ? new ColorRGBA(0.48f, 0.40f, 0.18f, 1f)
                        : new ColorRGBA(0.20f, 0.50f, 0.15f, 1f));
        ColorRGBA bushLight = lerp(bush, new ColorRGBA(1f, 1f, 1f, 1f), 0.25f);

        b.ellipseGrad(-0.26, 0.34, 0.34, 0.28, darker(bush), bush);
        b.ellipseGrad(0.26, 0.32, 0.32, 0.26, darker(bush), bush);
        b.ellipseGrad(0, 0.50, 0.36, 0.32, bush, bushLight);
        b.ellipse(-0.14, 0.66, 0.18, 0.12, bushLight);

        if (season == 1) {
            ColorRGBA berry = new ColorRGBA(0.9f, 0.1f, 0.2f, 1f);
            double[][] fruit = {{-0.22, 0.44}, {-0.05, 0.34}, {0.20, 0.42}, {0.08, 0.56}};
            for (int i = 0; i < fruit.length; i++) {
                double fx = fruit[i][0], fy = fruit[i][1];
                b.ellipseGrad(fx, fy, 0.055, 0.055, darker(berry), berry);
                b.ellipse(fx - 0.018, fy + 0.018, 0.018, 0.018,
                        new ColorRGBA(1.0f, 0.62f, 0.62f, 1f));
            }
        } else if (bare) {
            b.ellipse(-0.10, 0.66, 0.20, 0.07, new ColorRGBA(0.93f, 0.95f, 1.0f, 1f));
        }
        return b.build();
    }

    // --------------------------------------------------------------- water
    /**
     * Leaping fish; frame gives the tilt through the arc.
     */
    public static Shape fish(int frame) {
        int f = Math.floorMod(frame, 3);
        return CACHE.computeIfAbsent("fish_" + f, k -> buildFish(f));
    }

    public static Shape boat(boolean occupied) {
        return CACHE.computeIfAbsent("boat_" + occupied, k -> buildBoat(occupied));
    }

    private static Shape buildFish(int frame) {
        Shape.Builder b = Shape.builder();
        // Nose up on the way out, level at the top, nose down on the way in.
        b.setRotation(frame == 0 ? 0.75 : (frame == 2 ? -0.75 : 0.0));

        ColorRGBA back = new ColorRGBA(0.30f, 0.42f, 0.58f, 1f);
        ColorRGBA body = new ColorRGBA(0.68f, 0.75f, 0.86f, 1f);
        ColorRGBA belly = new ColorRGBA(0.93f, 0.95f, 0.98f, 1f);
        ColorRGBA fin = new ColorRGBA(0.52f, 0.63f, 0.80f, 1f);

        b.tri(-0.46, 0.30, -0.90, 0.62, -0.60, 0.34, fin);
        b.tri(-0.46, 0.30, -0.88, 0.02, -0.60, 0.26, back);
        b.tri(0.02, 0.54, 0.18, 0.76, 0.32, 0.50, fin);
        b.ellipseGrad(0, 0.30, 0.56, 0.29, back, body);
        b.ellipse(0.02, 0.22, 0.44, 0.14, belly);
        b.ellipse(0.36, 0.37, 0.075, 0.075, belly);
        b.ellipse(0.37, 0.365, 0.042, 0.042, new ColorRGBA(0.10f, 0.10f, 0.15f, 1f));
        return b.build();
    }

    private static Shape buildBoat(boolean occupied) {
        Shape.Builder b = Shape.builder();
        ColorRGBA hull = new ColorRGBA(0.46f, 0.31f, 0.17f, 1f);
        ColorRGBA hullLit = new ColorRGBA(0.62f, 0.44f, 0.25f, 1f);
        ColorRGBA rim = new ColorRGBA(0.34f, 0.22f, 0.12f, 1f);

        // Sits low: only the sheer line and a plank show above the water.
        b.arcGrad(0, 0.30, 0.85, 0.30, Math.PI, Math.PI * 2, hull, hullLit);
        b.line(-0.85, 0.30, 0.85, 0.30, 0.09, rim);
        b.line(-0.30, 0.28, 0.30, 0.28, 0.06, hullLit);
        if (occupied) {
            b.line(0.20, 0.30, 0.72, 0.02, 0.05, hullLit);
        }
        return b.build();
    }

    // ------------------------------------------------------------- warband
    public static Shape captain(int frame) {
        int f = frame & 3;
        return CACHE.computeIfAbsent("captain_" + f, k -> buildCaptain(f));
    }

    public static Shape soldier(Settlement.Weapon weapon, int frame) {
        int f = frame & 3;
        return CACHE.computeIfAbsent("soldier_" + (weapon == null ? "none" : weapon) + "_" + f,
                k -> buildSoldier(weapon, f));
    }

    public static Shape campfire(int frame) {
        int f = Math.floorMod(frame, 3);
        return CACHE.computeIfAbsent("fire_" + f, k -> buildCampfire(f));
    }

    public static Shape selectionRing() {
        return CACHE.computeIfAbsent("selring", k -> buildSelectionRing());
    }

    private static Shape buildCaptain(int frame) {
        Shape.Builder b = Shape.builder();
        ColorRGBA cloak = new ColorRGBA(0.62f, 0.13f, 0.15f, 1f);
        ColorRGBA mail = new ColorRGBA(0.60f, 0.62f, 0.68f, 1f);
        ColorRGBA mailDark = new ColorRGBA(0.38f, 0.40f, 0.46f, 1f);
        ColorRGBA skin = new ColorRGBA(0.86f, 0.70f, 0.54f, 1f);
        ColorRGBA gold = new ColorRGBA(0.92f, 0.78f, 0.30f, 1f);
        ColorRGBA dark = new ColorRGBA(0.09f, 0.09f, 0.10f, 1f);

        double swing = frame == 1 ? 0.10 : (frame == 3 ? -0.10 : 0);

        // Cloak behind, so the silhouette is wider than any soldier's.
        b.tri(-0.10, 0.80, -0.44 - swing, 0.06, 0.02, 0.24, darker(cloak));
        b.tri(-0.10, 0.80, -0.30 - swing, 0.02, -0.44 - swing, 0.06, cloak);

        b.line(-0.09, 0.44, -0.09 + swing, 0.02, 0.10, dark);
        b.line(0.09, 0.44, 0.09 - swing, 0.02, 0.10, dark);
        b.rectGrad(-0.20, 0.38, 0.40, 0.40, mailDark, mail);
        b.rect(-0.20, 0.50, 0.40, 0.06, gold);
        b.line(-0.18, 0.76, -0.26 - swing * 0.6, 0.48, 0.09, mailDark);
        b.line(0.18, 0.76, 0.28 - swing * 0.6, 0.50, 0.09, mail);
        b.ellipse(0.29 - swing * 0.6, 0.48, 0.055, 0.055, skin);

        // Sword held high enough to read at distance.
        b.line(0.29, 0.48, 0.40, 1.06, 0.045, new ColorRGBA(0.85f, 0.87f, 0.92f, 1f));
        b.line(0.24, 0.52, 0.36, 0.56, 0.05, gold);

        b.ellipseGrad(0, 0.92, 0.16, 0.16, darker(skin), skin);
        b.arc(0, 0.94, 0.18, 0.17, 0, Math.PI, mail);
        b.tri(-0.04, 1.10, 0.04, 1.10, 0.16, 1.34, cloak);
        b.ellipse(-0.055, 0.91, 0.026, 0.026, dark);
        b.ellipse(0.055, 0.91, 0.026, 0.026, dark);
        return b.build();
    }

    private static Shape buildSoldier(Settlement.Weapon weapon, int frame) {
        Shape.Builder b = Shape.builder();
        ColorRGBA tunic = new ColorRGBA(0.26f, 0.36f, 0.62f, 1f);
        ColorRGBA mail = new ColorRGBA(0.52f, 0.54f, 0.60f, 1f);
        ColorRGBA skin = new ColorRGBA(0.84f, 0.68f, 0.52f, 1f);
        ColorRGBA steel = new ColorRGBA(0.80f, 0.82f, 0.88f, 1f);
        ColorRGBA wood = new ColorRGBA(0.48f, 0.33f, 0.18f, 1f);
        ColorRGBA dark = new ColorRGBA(0.09f, 0.09f, 0.10f, 1f);

        double swing = frame == 1 ? 0.09 : (frame == 3 ? -0.09 : 0);

        b.line(-0.08, 0.40, -0.08 + swing, 0.02, 0.09, dark);
        b.line(0.08, 0.40, 0.08 - swing, 0.02, 0.09, dark);
        b.rectGrad(-0.17, 0.34, 0.34, 0.36, darker(tunic), tunic);
        b.rect(-0.17, 0.60, 0.34, 0.10, mail);
        b.line(-0.15, 0.68, -0.24 - swing * 0.6, 0.42, 0.08, darker(tunic));
        b.line(0.15, 0.68, 0.24 - swing * 0.6, 0.44, 0.08, tunic);
        b.ellipse(0.25 - swing * 0.6, 0.42, 0.05, 0.05, skin);

        if (weapon == null) {
            // Nothing to carry: hands empty, so an unarmed man reads as unarmed
            // rather than as a spearman whose spear failed to draw.
            b.ellipse(0.25 - swing * 0.6, 0.42, 0.05, 0.05, skin);
            b.ellipseGrad(0, 0.82, 0.14, 0.14, darker(skin), skin);
            b.arc(0, 0.84, 0.155, 0.15, 0, Math.PI, mail);
            b.ellipse(-0.048, 0.81, 0.024, 0.024, dark);
            b.ellipse(0.048, 0.81, 0.024, 0.024, dark);
            return b.build();
        }

        switch (weapon) {
            case BOW:
                b.arc(0.30, 0.66, 0.22, 0.30, -1.4, 1.4, wood);
                b.line(0.30, 0.36, 0.30, 0.96, 0.014, steel);
                break;
            case SWORD:
                b.line(0.25, 0.42, 0.34, 0.94, 0.042, steel);
                b.line(0.20, 0.46, 0.32, 0.50, 0.04, wood);
                break;
            case SPEAR:
            default:
                b.line(0.22, 0.10, 0.30, 1.10, 0.038, wood);
                b.tri(0.30, 1.10, 0.24, 0.96, 0.38, 0.96, steel);
                break;
        }

        b.ellipseGrad(0, 0.82, 0.14, 0.14, darker(skin), skin);
        b.arc(0, 0.84, 0.155, 0.15, 0, Math.PI, mail);
        b.ellipse(-0.048, 0.81, 0.024, 0.024, dark);
        b.ellipse(0.048, 0.81, 0.024, 0.024, dark);
        return b.build();
    }

    private static Shape buildCampfire(int frame) {
        Shape.Builder b = Shape.builder();
        ColorRGBA log = new ColorRGBA(0.42f, 0.28f, 0.15f, 1f);
        ColorRGBA ember = new ColorRGBA(0.95f, 0.42f, 0.10f, 1f);
        ColorRGBA flame = new ColorRGBA(1.00f, 0.78f, 0.16f, 1f);
        ColorRGBA tip = new ColorRGBA(1.00f, 0.95f, 0.62f, 1f);

        double lean = frame == 0 ? 0.06 : (frame == 2 ? -0.06 : 0);
        double height = frame == 1 ? 1.0 : 0.86;

        b.line(-0.45, 0.06, 0.45, 0.16, 0.09, log);
        b.line(-0.45, 0.16, 0.45, 0.06, 0.09, darker(log));
        b.ellipse(0, 0.10, 0.26, 0.09, ember);
        b.tri(-0.28, 0.14, 0.28, 0.14, lean, height * 0.72, ember);
        b.tri(-0.18, 0.14, 0.18, 0.14, lean * 1.6, height, flame);
        b.tri(-0.07, 0.30, 0.07, 0.30, lean * 2.2, height * 1.12, tip);
        return b.build();
    }

    private static Shape buildSelectionRing() {
        Shape.Builder b = Shape.builder();
        ColorRGBA gold = new ColorRGBA(1.00f, 0.88f, 0.22f, 1f);
        // Flattened hard: the ring lies on the ground, and the isometric view
        // squashes ground circles to about a third of their width.
        int segments = 20;
        for (int i = 0; i < segments; i++) {
            double a0 = Math.PI * 2 * i / segments;
            double a1 = Math.PI * 2 * (i + 1) / segments;
            b.line(Math.cos(a0) * 0.5, 0.06 + Math.sin(a0) * 0.17,
                    Math.cos(a1) * 0.5, 0.06 + Math.sin(a1) * 0.17, 0.05, gold);
        }
        return b.build();
    }
}
