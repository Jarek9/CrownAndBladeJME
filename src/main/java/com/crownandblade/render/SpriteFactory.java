package com.crownandblade.render;

import com.crownandblade.core.GameClock;
import com.crownandblade.world.Remnants;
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
    /**
     * One clump of crop, at one of five growth stages.
     */
    public static Shape crop(Settlement.Crop type, float growth, int variant) {
        int stage = Math.max(0, Math.min(4, (int) (growth * 5f)));
        int form = Math.floorMod(variant, Settlement.VARIANTS);
        return CACHE.computeIfAbsent("crop_" + type + "_" + stage + "_" + form,
                k -> buildCrop(type, stage, vseed(form, 5)));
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

    private static long vseed(int form, int salt) {
        return (form * 31L + salt + 1L) * 0x9E3779B97F4A7C15L;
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

    // ------------------------------------------------------------- animals
    /**
     * Bird in one of three wingbeat frames.
     */
    public static Shape bird(int frame) {
        int f = Math.floorMod(frame, 3);
        return CACHE.computeIfAbsent("bird_" + f, k -> buildBird(f));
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
    public static Shape selectionRing() {
        return CACHE.computeIfAbsent("selring", k -> buildSelectionRing());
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
