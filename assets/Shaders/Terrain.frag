#import "Common/ShaderLib/GLSLCompat.glsllib"

// Ground colour comes from the painted texture. Its alpha marks water: one on
// land, falling toward zero with depth. Wherever there is water the surface
// is animated here - a slow swell, glints where wave crests meet the sun, and
// a breathing line of foam along the shore.

uniform sampler2D m_ColorMap;
uniform float m_Time;
uniform float m_Snow;
uniform float m_Frost;
uniform float m_Zoom;
uniform float m_Clouds;
uniform float m_Wet;
uniform float m_Puddle;
uniform float m_Rain;
uniform float m_Mist;
uniform float m_Wind;
uniform vec2 m_Air;
uniform vec2 m_Gusts;
#ifdef HAS_COLOR
uniform vec4 m_Color;
#endif
#ifdef HAS_SCARS
uniform sampler2D m_ScarMap;
#endif
#ifdef HAS_WEAR
uniform sampler2D m_WearMap;
#endif
#ifdef HAS_FLOOD
uniform sampler2D m_FloodMap;
#endif
#ifdef HAS_FLOW
uniform sampler2D m_FlowMap;
#endif

#ifdef HAS_GRAIN
uniform sampler2D m_KindMap;
uniform sampler2D m_GrainMap;
uniform sampler2D m_LitterMap;
uniform sampler2D m_HerbMap;
uniform sampler2D m_WildMap;
uniform sampler2D m_WaterMap;
#endif
uniform float m_Shoal;
uniform float m_Blaze;

varying vec2 texCoord;
varying vec3 worldPos;

#import "Shaders/Clouds.glsllib"
#import "Shaders/Shaded.glsllib"

#ifdef MIRRORS
uniform sampler2D m_MirrorMap;
uniform sampler2D m_LevelMap;
uniform mat4 m_MirrorView;
uniform float m_Mirror;

// What is seen in the water at a spot of its surface; a: how much there is of it.
vec4 mirrored(vec3 w) {
    vec3 at = (m_MirrorView * vec4(w, 1.0)).xyz * 0.5 + 0.5;
    vec2 edge = min(at.xy, 1.0 - at.xy);
    if (min(edge.x, edge.y) <= 0.0) {
        return vec4(0.0);
    }
    vec4 c = texture2D(m_MirrorMap, at.xy);
    // Only what stands higher than the water.
    float there = step(w.y - 0.02, c.a) * smoothstep(0.0, 0.03, min(edge.x, edge.y));
    return vec4(c.rgb * min(1.0, 3.0 / max(0.01, max(c.r, max(c.g, c.b)))) * there, there);
}
#endif

float hash(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

// Rings spreading where raindrops land on still water: each cell of the
// surface has its own drop on its own clock, and only some cells are struck
// at a time, more of them the harder it rains.
float rainRings(vec2 p, float rate, float rain) {
    vec2 rc = floor(p);
    float rh = hash(rc + 1.9);
    vec2 rf = fract(p) - (vec2(hash(rc + 4.4), hash(rc + 8.2)) * 0.5 + 0.25);
    float age = fract(m_Time * rate + rh);
    float ring = 1.0 - smoothstep(0.0, 0.05, abs(length(rf) - age * 0.40));
    return ring * (1.0 - age) * step(1.0 - rain * 0.9, hash(rc + floor(m_Time * rate + rh)));
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    float a = hash(i), b = hash(i + vec2(1.0, 0.0));
    float c = hash(i + vec2(0.0, 1.0)), d = hash(i + vec2(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

// Rotation by an irrational-ish angle between octaves, so no two layers
// share an axis.
vec2 rot(vec2 p) {
    return vec2(0.8 * p.x - 0.6 * p.y, 0.6 * p.x + 0.8 * p.y) * 1.93;
}

float fbm(vec2 p) {
    float s = 0.0, a = 0.5;
    for (int i = 0; i < 4; i++) {
        s += a * noise(p);
        p = rot(p) + 3.1;
        a *= 0.5;
    }
    return s / 0.9375;
}

#ifdef HAS_GRAIN
// A tile read twice, the second time from elsewhere on it, and the one or the
// other taken by patches: so the eye finds no repeat in it.
vec4 tiled(sampler2D map, vec2 p, float pick) {
    vec2 uv = p / 20.0;
    vec4 a = texture2D(map, uv);
    vec4 b = texture2D(map, uv + vec2(0.371, 0.618));
    return mix(a, b, pick);
}

// Foam over a given share of the water, 0..1, in a lace that closes up as it thickens.
float foamed(float share, float lace) {
    return smoothstep(1.0 - share, 1.22 - share, lace + 0.02) * smoothstep(0.0, 0.08, share);
}
#endif

void main() {
    vec4 c = texture2D(m_ColorMap, texCoord);
    float covered = 0.0, coals = 0.0;
#ifdef HAS_GRAIN
    vec2 gpos = worldPos.xz;
    vec4 tile = vec4(0.5), litter = vec4(0.5, 0.5, 0.5, 0.0), kind = vec4(1.0, 0.0, 0.0, 0.0);
    vec4 herb = vec4(0.5), wild = vec4(0.0), surface = vec4(0.5, 0.5, 0.5, 0.0);
    float shingle = 0.5, pick = 0.0, lace = 0.5;
    // From far off it has all run together, and need not be read at all.
    bool close = m_Zoom < 170.0;
    if (close) {
        pick = smoothstep(0.46, 0.54, cnoise(gpos * 0.17 + 5.0) * 0.8 + cnoise(gpos * 1.1) * 0.2);
        float keep = 1.0 - smoothstep(110.0, 170.0, m_Zoom);
        tile = mix(tile, tiled(m_GrainMap, gpos, pick), keep);
        litter = mix(litter, tiled(m_LitterMap, gpos, pick), keep);
        shingle = mix(shingle, tiled(m_LitterMap, gpos * 1.9, pick).r, keep);
        kind = texture2D(m_KindMap, texCoord);
        wild = texture2D(m_WildMap, texCoord);
        if (dot(wild, vec4(1.0)) > 0.02) {
            // Tussocks stand over the turf round them, stones lie on it, mud
            // comes up between the blades: whichever is higher there shows.
            herb = mix(herb, tiled(m_HerbMap, gpos, pick), keep);
            wild.g = smoothstep(0.30, 0.62, wild.g + (herb.r - tile.r) * 0.55);
            wild.a = smoothstep(0.30, 0.62, wild.a + (herb.g - tile.r) * 0.45);
            wild.b = smoothstep(0.34, 0.60, wild.b + (herb.b - 0.5) * 0.75);
            wild.r = smoothstep(0.34, 0.60, wild.r + (0.5 - tile.r) * 0.70);
            wild.g *= 1.0 - wild.r;
            tile.r = mix(mix(tile.r, herb.g, wild.a), herb.r, wild.g);
            tile.a = mix(tile.a, herb.b, wild.b);
            tile.g = mix(tile.g, herb.a, wild.r);
            kind = mix(kind, vec4(0.0, 1.0, 0.0, 0.0), wild.r * 0.85);
            kind = mix(kind, vec4(0.0, 0.0, 0.0, 1.0), wild.b * 0.95);
        }
    }
    // The line of the water: the paint blurs it over a quarter of a unit;
    // here it is drawn sharp, winding round the stones and the grass.
    float crisp = 1.0 - smoothstep(60.0, 140.0, m_Zoom);
    float brink = 0.105 + (cnoise(gpos * 2.6) - 0.5) * 0.07 + (shingle - 0.5) * 0.10;
    if (c.a > 1.0 - mix(0.004, brink, crisp)) {
        c.a = 1.0;
    }
#endif
    vec3 rgb = c.rgb;
    float water = 1.0 - c.a;
    vec3 calmRgb = rgb, froth = vec3(0.0);
#ifdef HAS_GRAIN
    if (water > 0.004) {
        // The small waves, two sets of them crossing, livelier in the wind.
        float seen = smoothstep(0.30, 0.70, c.a);
        if (close) {
            float keep = 1.0 - smoothstep(110.0, 170.0, m_Zoom);
            float t = m_Time;
            vec4 s0 = texture2D(m_WaterMap, gpos * 0.062 + vec2(t * 0.0150, t * 0.0110));
            vec4 s1 = texture2D(m_WaterMap, rot(gpos * 0.047) + vec2(-t * 0.0130, t * 0.0170));
            surface.rg = (s0.rg + s1.rg - 1.0) * keep * (0.70 + 0.45 * m_Wind) * (1.0 - 0.8 * m_Snow);
            lace = mix(0.5, max(texture2D(m_WaterMap, gpos * 0.050 + surface.rg * 0.012 + vec2(t * 0.0030, 0.0)).b,
                                texture2D(m_WaterMap, gpos * 0.071 - vec2(0.0, t * 0.0040) + 0.37).b - 0.12), keep);
            if (seen > 0.0) {
                // The bottom wavers as they pass over it.
                vec2 bent = gpos + surface.rg * 0.30;
                shingle = mix(0.5, tiled(m_LitterMap, bent * 1.9, pick).r, keep);
                vec2 sway = vec2(sin(t * 0.7 + gpos.x * 0.9), cos(t * 0.6 + gpos.y * 0.8)) * 0.05;
                float weed = texture2D(m_WaterMap, (bent + sway) / 20.0).a * keep
                           * smoothstep(0.46, 0.60, cnoise(gpos * 0.13 + 57.0)) * smoothstep(0.22, 0.40, c.a) * (1.0 - smoothstep(0.62, 0.78, c.a));
                rgb = mix(rgb, vec3(0.13, 0.20, 0.10) + weed * vec3(0.16, 0.20, 0.08), step(0.05, weed) * min(1.0, weed * 1.5) * 0.62);
            }
        }
        rgb *= 1.0 + ((shingle - 0.5) * 0.75 + (tile.b - 0.5) * 0.35) * seen;
    }
#endif
    if (water > 0.004) {
        // Value noise, not sums of sines: any fixed set of sine directions
        // beats into a lattice, and from high up the glints lined up in a
        // perfect grid. Noise rotated between octaves has no axis to align on.
        vec2 p = worldPos.xz;
        float t = m_Time;
        vec2 q = p * 0.045 + vec2(t * 0.020, -t * 0.013);
        float swell = fbm(q) * 0.65 + fbm(rot(p * 0.11) - vec2(t * 0.035, t * 0.028)) * 0.35;
        float ripple = fbm(rot(rot(p * 0.42)) + vec2(-t * 0.21, t * 0.17) + swell * 1.7);
        float deep = min(1.0, water * 1.6);
        rgb += vec3(0.040, 0.055, 0.070) * (swell - 0.5) * 2.0 * deep;
        rgb += vec3(0.020, 0.030, 0.038) * (ripple - 0.5) * 2.0 * deep;
#ifdef HAS_GRAIN
        // Each small wave light on the side towards the sky and the sun, dark
        // on the other; where one is turned just so, the sun itself is in it.
        float turned0 = dot(surface.rg, vec2(-0.86, -0.51));
        float calm = 0.55 + 0.45 * smoothstep(0.35, 0.65, swell);
        rgb += vec3(0.20, 0.25, 0.27) * turned0 * calm * (0.35 + 0.65 * deep);
        float glitter = smoothstep(0.52, 0.80, turned0 + (ripple - 0.5) * 0.35) * calm;
        rgb += vec3(0.95, 0.90, 0.78) * glitter * (1.0 - 0.7 * m_Rain) * (1.0 - m_Snow);
#endif

        // Glints: one candidate per small cell, at a random spot in it,
        // flashing on its own clock and only where a crest lifts the water.
        // They are a close-up detail; zoomed far out they would only shimmer
        // as noise, so they fade away and the broad sheen carries the light.
        float near = 1.0 - smoothstep(55.0, 190.0, m_Zoom);
        if (near > 0.0) {
            vec2 g = p * 0.85 + vec2(swell, ripple) * 2.5;
            vec2 cell = floor(g);
            vec2 f = fract(g);
            float h = hash(cell);
            vec2 spot = vec2(hash(cell + 17.3), hash(cell + 41.7)) * 0.7 + 0.15;
            float d = length(f - spot);
            float flash = pow(max(0.0, sin(h * 40.0 + t * (1.4 + h * 2.2))), 8.0);
            float glint = step(0.62, h) * flash * (1.0 - smoothstep(0.0, 0.18, d))
                        * smoothstep(0.45, 0.75, ripple);
            // Past white: the bloom makes each a point of light.
            rgb += vec3(2.1, 2.0, 1.8) * glint * near * min(1.0, water * 2.0);
        }
#ifdef HAS_FLOW
        // A river runs: long streaks of ripple drift downstream, faster in
        // the deep middle than at the edges, with flecks of foam riding on
        // them. The direction comes from the flow map.
        vec4 fl = texture2D(m_FlowMap, texCoord);
        if (fl.b > 0.05) {
            vec2 dir = fl.rg * 2.0 - 1.0;
            float dl = length(dir);
            if (dl > 0.1) {
                dir /= dl;
                vec2 perp = vec2(-dir.y, dir.x);
                float along = dot(p, dir), across = dot(p, perp);
                float speed = 0.9 + 1.2 * deep;
                float streak = cnoise(vec2((along - t * speed) * 0.55, across * 2.4))
                             * 0.6 + cnoise(vec2((along - t * speed * 1.3) * 1.3, across * 4.8 + 3.1)) * 0.4;
                float k = fl.b * min(1.0, water * 3.0);
                rgb += vec3(0.05, 0.065, 0.075) * (streak - 0.5) * 2.0 * k;
                float fleck = step(0.86, cnoise(vec2((along - t * speed) * 2.2, across * 6.0) + 9.0))
                            * smoothstep(0.55, 0.7, streak);
#ifdef HAS_GRAIN
                if (close) {
                    // Rafts of it, carried down and torn on the way.
                    float raft = texture2D(m_WaterMap, vec2((along - t * speed) * 0.045, across * 0.085)).b;
                    fleck = max(fleck * 0.5, foamed(0.30 * smoothstep(0.52, 0.74, streak), raft));
                }
#endif
                rgb = mix(rgb, vec3(0.86, 0.90, 0.92), fleck * 0.45 * k * near);
            }
        }
#endif
        // Cat's paws: a gust roughens the water and darkens it where it goes.
        rgb *= 1.0 - 0.16 * m_Wind * smoothstep(0.35, 0.9, gustAt(p, m_Gusts)) * deep;
        // Broad sheen on the swell, visible from any height.
        float sheen = smoothstep(0.60, 0.80, swell * 0.6 + ripple * 0.4);
        rgb += vec3(0.06, 0.07, 0.08) * sheen * deep;

        calmRgb = rgb;
        // Rain on open water: rings spreading where drops land, each cell
        // of the surface with its own drop on its own clock.
        if (m_Rain > 0.0 && near > 0.0) {
            vec2 rp = p * 1.4;
            vec2 rc = floor(rp);
            float rh = hash(rc + 3.7);
            vec2 rf = fract(rp) - (vec2(hash(rc + 9.1), hash(rc + 5.3)) * 0.5 + 0.25);
            float age = fract(t * 0.9 + rh);
            float ring = 1.0 - smoothstep(0.0, 0.035, abs(length(rf) - age * 0.42));
            ring *= (1.0 - age) * step(1.0 - m_Rain * 0.8, hash(rc + floor(t * 0.9 + rh)));
            rgb += vec3(0.16, 0.18, 0.20) * ring * near;
        }
        // Shallows over sand: sunlight focused by the ripples into a
        // drifting net of bright lines on the bottom - the caustics that
        // make clear water read as clear rather than as a painted tint.
        float shallow = smoothstep(0.18, 0.6, c.a) * (1.0 - smoothstep(0.86, 0.99, c.a));
        if (shallow > 0.0 && near > 0.0) {
            vec2 cp = p * 0.9 + vec2(swell, ripple) * 0.6;
            float n1 = noise(cp + vec2(t * 0.35, t * 0.22));
            float n2 = noise(rot(cp) * 1.1 - vec2(t * 0.27, -t * 0.31));
            float caustic = 1.0 - smoothstep(0.0, 0.08, abs(n1 - n2));
            rgb += vec3(0.10, 0.12, 0.09) * caustic * shallow * near;
        }
        // Surf: on the sea, swells roll in toward the beach along the lines of
        // equal depth, steepen over the shallows and break into a ragged
        // line of foam. Lakes get the same, much smaller; rivers none - they
        // have their stream.
        float sea = 1.0 - smoothstep(0.3, 1.2, worldPos.y);
        float surfZone = smoothstep(0.22, 0.50, c.a) * (1.0 - smoothstep(0.80, 0.96, c.a));
#ifdef HAS_FLOW
        surfZone *= 1.0 - texture2D(m_FlowMap, texCoord).b;
#endif
        if (surfZone > 0.0) {
            float jitter = cfbm(p * 0.07) * 1.6 + noise(p * 0.45) * 0.25;
            float ph = c.a * 4.5 + jitter - t * 0.30;
            // A crest with a steep front and a long foamy back, as a wave
            // that has broken trails its wash behind it.
            float f = fract(ph);
            float crest = smoothstep(0.70, 0.93, f) * (1.0 - smoothstep(0.93, 1.0, f));
            float trough = smoothstep(0.35, 0.65, f) * (1.0 - smoothstep(0.65, 0.85, f));
            float breaking = smoothstep(0.40, 0.80, noise(p * 0.9 + vec2(t * 0.15, 0.0)) * 0.65
                                                    + noise(p * 2.7) * 0.25 + c.a * 0.45);
            float amp = mix(0.35, 1.0, sea);
            // The face of each swell is a touch darker, its crest white.
            rgb *= 1.0 - 0.06 * trough * surfZone * amp;
            rgb = mix(rgb, vec3(0.90, 0.94, 0.96), crest * surfZone * breaking * 0.6 * amp * mix(0.4, 1.0, near));
#ifdef HAS_GRAIN
            // What the wave has left behind it, a net that thins until the next.
            float wash = smoothstep(0.25, 0.92, f) * (1.0 - smoothstep(0.93, 1.0, f));
            rgb = mix(rgb, vec3(0.90, 0.94, 0.96), foamed(wash * breaking * amp * 0.62, lace) * surfZone * 0.75);
#endif
        }
        // The sky's clouds drift across the open water as brighter patches.
        float cloudSky = 1.0 - cloudShade(vec3(p.x + 37.0, 0.0, p.y - 21.0), m_Air, 1.0);
        rgb += vec3(0.07, 0.08, 0.09) * cloudSky * deep * sea;
        float shore = smoothstep(0.55, 0.78, c.a);
        float breathe = 0.5 + 0.5 * sin(t * 1.3 + swell * 9.0);
#ifdef HAS_GRAIN
        rgb = mix(rgb, vec3(0.88, 0.92, 0.94), shore * mix(breathe * 0.35, foamed(0.20 + 0.45 * breathe, lace) * 0.62, close ? 0.8 : 0.0));
#else
        rgb = mix(rgb, vec3(0.88, 0.92, 0.94), shore * breathe * 0.35);
#endif
        froth = max(vec3(0.0), rgb - calmRgb);
    }
    if (m_Snow > 0.0) {
        // Winter: snow settles on land in drifts that grow with the season.
        // The painted texture already carries the hill shading, so its
        // brightness is kept and only the colour turns white.
        vec2 p = worldPos.xz;
        float drift = 0.5 + 0.25 * sin(p.x * 0.13 + sin(p.y * 0.11) * 2.0)
                          + 0.25 * sin(p.y * 0.17 + sin(p.x * 0.09) * 1.7);
#ifdef HAS_WEAR
        // In the lee of a cottage and along a palisade the wind drops its
        // snow: drifts lie there first and deepest, and stay into the thaw.
        float lee = texture2D(m_WearMap, texCoord).b;
#else
        float lee = 0.0;
#endif
        float cover = smoothstep(0.15, 0.55, m_Snow * (0.55 + 0.7 * drift)
                + lee * 0.55 * min(1.0, m_Snow * 4.0)
#ifdef HAS_GRAIN
                // Thin snow lies between the blades and the stones, and their tips stand out of it.
                + (0.5 - dot(tile, kind)) * 0.50 * dot(kind, vec4(1.0)) * (1.0 - m_Snow * 0.6)
#endif
                ) * step(0.996, c.a);
        covered = cover;
        float lum = dot(c.rgb, vec3(0.30, 0.59, 0.11));
        vec3 snow = vec3(0.92, 0.95, 1.0) * clamp(lum * 2.6, 0.55, 1.05) * (1.0 + 0.07 * lee);
        // The flank of a drift, where it falls away to the level snow,
        // catches a little blue shadow, so the mound reads under full cover.
        float flank = smoothstep(0.15, 0.45, lee) * (1.0 - smoothstep(0.45, 0.85, lee));
        snow *= 1.0 - 0.09 * flank * vec3(1.0, 0.9, 0.6);
#ifdef HAS_GRAIN
        // The crust the wind has left on it, a glitter of crystals.
        snow *= 1.0 + (tile.b - 0.5) * vec3(0.22, 0.19, 0.15);
#endif
        rgb = mix(rgb, snow, cover);
        // Still water skins over with grey ice in the shallows.
        float ice = step(0.004, water) * smoothstep(0.4, 0.8, c.a) * m_Snow;
        rgb = mix(rgb, vec3(0.70, 0.78, 0.84), ice * 0.7);
    }
    if (m_Frost > 0.0 && water <= 0.004 && step(0.996, c.a) > 0.0) {
        // Hoar frost: the grass whitened in patches, thickest in the open
        // where the night sky drew the heat out, its colour still showing
        // through like sugar on a cake.
        vec2 fp = worldPos.xz;
        float patchy = cnoise(fp * 0.07 + 13.0) * 0.65 + cnoise(fp * 0.31) * 0.35;
        float grassyF = smoothstep(0.0, 0.08, rgb.g - max(rgb.r, rgb.b) + 0.03);
        float f = smoothstep(0.34, 0.58, patchy) * m_Frost * grassyF;
        // Crystals: a fine speckle, so it reads as rime and not as mist.
        float grain = cnoise(fp * 3.3 + 7.0) * 0.6 + cnoise(fp * 7.9) * 0.4;
        float lumF = dot(rgb, vec3(0.30, 0.59, 0.11));
        vec3 rime = vec3(0.86, 0.90, 0.95) * clamp(lumF * 2.2, 0.66, 1.02);
        rgb = mix(rgb, rime, f * (0.45 + 0.45 * smoothstep(0.35, 0.7, grain)));
    }
    if (water <= 0.004) {
        float grassy = smoothstep(0.02, 0.10, rgb.g - max(rgb.r, rgb.b));
        float near = 1.0 - smoothstep(18.0, 60.0, m_Zoom);
        if (near > 0.0) {
            // A little relief from a slow height noise, lit from the upper left.
            vec2 gp = worldPos.xz;
            float h0 = cnoise(gp * 1.6 + 2.3);
            float hx = cnoise((gp + vec2(0.15, 0.0)) * 1.6 + 2.3);
            float hz = cnoise((gp + vec2(0.0, 0.15)) * 1.6 + 2.3);
            rgb *= 1.0 + ((h0 - hx) * 0.6 + (h0 - hz) * 0.4) * 0.22 * near;
        }
#ifdef HAS_GRAIN
        if (close) {
            // Each kind of ground in its own grain: blades, clods and stones,
            // ripples of sand, slabs of rock, leaves. Where two meet, the one
            // that stands higher there shows, so turf ends in blades and not
            // in a blur.
            float bare = 1.0 - covered;
            float leafy = max(0.0, 1.0 - dot(kind, vec4(1.0)));
            vec4 k = kind * (0.35 + tile * 1.3);
            float l = leafy * (0.35 + litter.g * 1.3);
            k *= k;
            l *= l;
            float all = k.r + k.g + k.b + k.a + l + 1e-4;
            k /= all;
            l /= all;
            float steepG = smoothstep(0.45, 0.8, 1.0 - abs(normalize(cross(dFdx(worldPos), dFdy(worldPos))).y));
            float d = k.r * (tile.r - 0.5) * 1.45 + k.g * (tile.g - 0.5) * 1.30 + k.b * (tile.b - 0.5) * 0.90
                    + k.a * (tile.a - 0.5) * 1.25 + l * (litter.g - 0.5) * 1.35;
            if (wild.b + wild.r > 0.01) {
                // Stone and mud have colours of their own, under whatever light is painted here.
                float lumG = dot(rgb, vec3(0.30, 0.59, 0.11));
                float hueS = cnoise(gpos * 3.1 + 15.0);
                vec3 grey = mix(vec3(1.06, 1.02, 0.94), vec3(1.16, 1.00, 0.80), hueS) * clamp(lumG * 1.35, 0.26, 0.60);
                rgb = mix(rgb, grey, wild.b * bare * 0.85 * (1.0 - steepG));
                rgb = mix(rgb, vec3(0.94, 0.78, 0.56) * clamp(lumG * 1.05, 0.16, 0.42), wild.r * bare * 0.80);
            }
            rgb *= max(0.0, 1.0 + d * bare * (1.0 - steepG));
            // Rank grass goes to straw at the tips; clover is deeper and bluer, its heads pale.
            rgb *= mix(vec3(1.0), mix(vec3(0.90, 0.94, 0.92), vec3(1.10, 1.04, 0.90), herb.r), wild.g * k.r * bare);
            rgb *= mix(vec3(1.0), vec3(0.84, 1.00, 0.92), wild.a * (1.0 - wild.g) * k.r * bare);
            // From close by there are real ones, see render.Meadow.
            float painted = 0.15 + 0.85 * smoothstep(16.0, 52.0, m_Zoom);
            float heads = painted * smoothstep(0.86, 0.94, herb.g) * wild.a * (1.0 - wild.g) * k.r * bare;
#ifdef HAS_COLOR
            heads *= smoothstep(0.90, 1.02, m_Color.g);
#endif
            rgb = mix(rgb, mix(vec3(0.90, 0.89, 0.84), vec3(0.80, 0.52, 0.66), step(0.5, cnoise(gpos * 0.10 + 43.0))), heads * 0.85);
            // Tips of grass are yellower than its roots; every leaf has a hue of its own.
            rgb *= mix(vec3(1.0), mix(vec3(0.88, 0.97, 1.08), vec3(1.12, 1.03, 0.84), tile.r), k.r * bare);
            float turned = (litter.b - 0.5) * 1.6;
            rgb *= mix(vec3(1.0), vec3(1.0 + 0.42 * turned, 1.0 + 0.04 * turned, 1.0 - 0.30 * turned), l * bare);
            // Flowers, by drifts: white and gold here, blue and red there. None once the grass has faded.
            float open = smoothstep(0.50, 0.62, cnoise(gpos * 0.09 + 31.0)) * grassy;
#ifdef HAS_COLOR
            open *= smoothstep(0.90, 1.02, m_Color.g);
#endif
            float head = smoothstep(0.30, 0.55, litter.a) * k.r * open * bare * painted;
            if (head > 0.0) {
                float drift = cnoise(gpos * 0.21 + 77.0);
                vec3 petal = drift < 0.40 ? vec3(0.93, 0.92, 0.88) : drift < 0.55 ? vec3(0.93, 0.79, 0.24)
                           : drift < 0.68 ? vec3(0.52, 0.50, 0.86) : vec3(0.84, 0.25, 0.22);
                vec3 heart = drift < 0.55 ? vec3(0.86, 0.62, 0.16) : vec3(0.22, 0.14, 0.20);
                rgb = mix(rgb, mix(heart, petal, smoothstep(0.62, 0.80, litter.a)), head * 0.92);
            }
        }
#endif
        // Heather in flower, on its own purple ground.
        float heathy = smoothstep(0.0, 0.05, rgb.r - rgb.g) * smoothstep(-0.02, 0.04, rgb.b - rgb.g * 0.75) * near;
        if (heathy > 0.0) {
            vec2 gp = worldPos.xz;
            float clump = cnoise(gp * 4.2 + 13.0);
            float bloom = smoothstep(0.62, 0.78, cnoise(gp * 17.0 + 3.0)) * smoothstep(0.45, 0.65, clump);
            rgb *= 1.0 - 0.16 * smoothstep(0.55, 0.30, clump) * heathy;
            rgb = mix(rgb, vec3(0.62, 0.36, 0.52) * (0.8 + 0.4 * clump), bloom * 0.5 * heathy);
        }
        // Wind over the meadows: broad soft waves of lighter and darker
        // green rolling across the grass as the blades bend and straighten.
        if (grassy > 0.0 && m_Wind > 0.0) {
            vec2 wp2 = worldPos.xz;
            // Each gust shows as it passes, with quick ripples running in it.
            float gust = gustAt(wp2, m_Gusts);
            float roll = (gust - 0.4) * 1.2
                       + (cnoise((wp2 - m_Gusts) * 0.16) - 0.5) * (0.6 + 2.0 * gust);
            float far = 1.0 - smoothstep(60.0, 160.0, m_Zoom);
            rgb *= 1.0 + 0.085 * m_Wind * roll * grassy * far;
        }
        // Cliffs: the painted texture is laid from straight above, so on a
        // steep face it smears into streaks. Strata drawn here in world
        // space - along the face, not down it - give the rock its grain.
        vec3 dn = normalize(cross(dFdx(worldPos), dFdy(worldPos)));
        float steep = smoothstep(0.45, 0.8, 1.0 - abs(dn.y));
        if (steep > 0.0) {
            // Bands that follow the contours, wavering a little, with
            // darker cracks between the beds.
            float wob = cfbm(worldPos.xz * 0.15) * 3.0;
            float beds = 0.5 + 0.5 * sin(worldPos.y * 5.5 + wob);
            float grain = cnoise(vec2(dot(worldPos.xz, vec2(0.7071, -0.7071)) * 1.6, worldPos.y * 7.0));
            float strata = 0.55 * beds + 0.45 * grain;
            float crack = smoothstep(0.9, 0.98, beds) * 0.6;
            rgb *= mix(1.0, 0.80 + 0.32 * strata - 0.25 * crack, steep);
            // Some beds are warmer - ironstone and sandstone among the grey.
            float warmBed = smoothstep(0.35, 0.65, 0.5 + 0.5 * sin(worldPos.y * 1.7 + wob * 0.6));
            rgb = mix(rgb, rgb * vec3(1.10, 0.98, 0.82), warmBed * steep * 0.8);
            // Rain has cut gullies down the face: dark runnels stretched
            // vertically, with paler weathered ribs between them. Without
            // them a tall cliff was a pale, even sheet.
            float along = dot(worldPos.xz, vec2(0.7071, -0.7071));
            float gully = cnoise(vec2(along * 0.9, worldPos.y * 0.12 + wob * 0.2));
            float runnel = smoothstep(0.58, 0.80, gully);
            float rib = smoothstep(0.30, 0.10, gully);
            rgb *= mix(1.0, 1.0 - 0.28 * runnel + 0.08 * rib, steep);
            // Bare rock is darker and greyer than the painted slope colour
            // that was smeared down the face.
            float lumR = dot(rgb, vec3(0.30, 0.59, 0.11));
            vec3 rock = vec3(lumR) * vec3(1.0, 0.96, 0.90) * 0.86;
            rgb = mix(rgb, rock, steep * 0.45);
#ifdef HAS_GRAIN
            // The face itself: slabs and joints, laid along it and up it, and
            // moss on the ledges between.
            if (close) {
            float face = tiled(m_GrainMap, vec2(along, worldPos.y * 1.25 + along * 0.12), pick).a;
            float small = texture2D(m_GrainMap, vec2(along, worldPos.y * 1.25) * 0.13 + 0.3).a;
            rgb *= max(0.0, 1.0 + ((face - 0.5) * 1.35 + (small - 0.5) * 0.45) * steep);
            float ledge = smoothstep(0.60, 0.72, cnoise(vec2(along * 0.7, worldPos.y * 1.9) + 8.0)) * (1.0 - m_Snow);
            rgb = mix(rgb, vec3(0.34, 0.42, 0.20) * (0.55 + 0.9 * tile.r), ledge * steep * 0.55);
            }
#endif
            // Lichen and moss in the damp bottoms of the runnels.
            rgb = mix(rgb, rgb * vec3(0.86, 0.98, 0.80), runnel * steep * 0.5);
        }
    }
#ifdef HAS_WEAR
    if (water <= 0.004) {
        // Paths worn by feet: bare packed earth where people walk most,
        // ragged at the edges where the grass fights back. In winter the
        // same feet trample the snow into grey-brown slush.
        vec4 worn = texture2D(m_WearMap, texCoord);
        float w = worn.r;
        // The village square in the wet: the cobbles darken and shine, and
        // rain pools in the hollows between them - the squares hold water
        // longer than the beaten paths, being paved.
        float paved = worn.g;
#ifdef HAS_GRAIN
        if (paved > 0.02) {
            // Cobbles, each with its light and its joint; at the edge of the
            // square they thin out into the grass, which grows in the joints.
            float set = smoothstep(0.25, 0.60, paved + (litter.r - 0.5) * 0.55) * (1.0 - 0.85 * covered);
            float lumC = dot(c.rgb, vec3(0.30, 0.59, 0.11));
            vec3 cobble = mix(rgb, c.rgb, 0.8) * (1.0 + (litter.r - 0.5) * 1.35);
            float joint = 1.0 - smoothstep(0.20, 0.36, litter.r);
            float green = smoothstep(0.40, 0.65, cnoise(worldPos.xz * 0.5 + 21.0)) * (1.0 - m_Snow);
            cobble = mix(cobble, vec3(0.42, 0.48, 0.24) * lumC * (0.7 + 0.8 * tile.r), joint * green * 0.7);
            rgb = mix(rgb, cobble, set);
        }
#endif
        if (paved > 0.05 && m_Wet > 0.0) {
            vec2 sp = worldPos.xz;
            float blob = cnoise(sp * 0.55 + 41.0) * 0.6 + cnoise(sp * 1.7 + 3.0) * 0.4;
            float pool = smoothstep(0.62, 0.70, blob) * smoothstep(0.15, 0.6, m_Wet)
                       * smoothstep(0.3, 0.8, paved);
            float lumP = dot(rgb, vec3(0.30, 0.59, 0.11));
            rgb = mix(rgb, rgb * 0.80 + vec3(0.02, 0.025, 0.03), paved * m_Wet * 0.8);
            rgb += vec3(0.05, 0.055, 0.06) * smoothstep(0.55, 0.9, lumP) * paved * m_Wet;
            rgb = mix(rgb, vec3(0.58, 0.63, 0.69), pool * 0.75);
            if (m_Rain > 0.0 && pool > 0.05) {
                rgb += vec3(0.16, 0.18, 0.20) * rainRings(sp * 2.2, 1.3, m_Rain) * pool;
            }
        }
        if (w > 0.03) {
            vec2 wp = worldPos.xz;
            float ragged = cnoise(wp * 1.3) * 0.6 + cnoise(wp * 3.7 + 5.1) * 0.4;
#ifdef HAS_GRAIN
            // Blades lean in over the edge of it.
            ragged += (0.5 - tile.r) * 1.1;
#endif
            float path = smoothstep(0.10, 0.48, w + (ragged - 0.5) * 0.24);
            float lum = dot(rgb, vec3(0.30, 0.59, 0.11));
            vec3 earth = vec3(0.56, 0.45, 0.32) * clamp(lum * 1.9, 0.62, 1.12);
            // The busiest roads are churned darker, in patches.
            float rut = smoothstep(0.75, 0.95, w) * (0.5 + 0.5 * cnoise(wp * 5.3));
            earth *= 1.0 - 0.10 * rut;
#ifdef HAS_GRAIN
            earth *= 1.0 + (tile.g - 0.5) * 1.25;
            path *= 1.0 - 0.9 * smoothstep(0.35, 0.8, paved);
#endif
            rgb = mix(rgb, earth, path * 0.9);
            // After rain the hollows of a busy path hold water: dull sky
            // in the puddles, darker mud round their rims.
            if (m_Wet > 0.0) {
                float blob = cnoise(wp * 0.8 + 17.0) * 0.6 + cnoise(wp * 2.1) * 0.4;
                float puddle = smoothstep(0.56, 0.66, w * 0.55 + blob * 0.55) * smoothstep(0.2, 0.7, m_Wet);
                float rim = smoothstep(0.46, 0.56, w * 0.55 + blob * 0.55) * m_Wet * (1.0 - puddle);
                rgb *= 1.0 - 0.18 * rim;
                rgb = mix(rgb, vec3(0.56, 0.61, 0.67), puddle * 0.72);
                // While it still rains, the puddles ring with the drops,
                // the same rings as on open water but finer and quicker.
                if (m_Rain > 0.0 && puddle > 0.05) {
                    rgb += vec3(0.16, 0.18, 0.20) * rainRings(wp * 2.2, 1.3, m_Rain) * puddle;
                }
            }
        }
    }
#endif
    if (m_Puddle > 0.0 && water <= 0.004 && m_Zoom < 120.0) {
        // Rain gathers in the hollows of level ground: shallow pools with the
        // sky in them, grass standing in their edges, shrinking as they dry.
        vec3 pn = normalize(cross(dFdx(worldPos), dFdy(worldPos)));
        float level = 1.0 - smoothstep(0.008, 0.035, 1.0 - abs(pn.y));
        if (level > 0.0) {
            vec2 pp = worldPos.xz;
            float hollow = cnoise(pp * 0.31 + 71.0) * 0.60 + cnoise(pp * 0.93 + 3.0) * 0.30 + cnoise(pp * 3.1) * 0.10;
            float brim = 0.730 - 0.110 * m_Puddle;
            float amount = level * (1.0 - m_Snow) * smoothstep(0.0, 0.15, m_Puddle)
                         * (1.0 - smoothstep(75.0, 120.0, m_Zoom));
            float pool = smoothstep(brim, brim + 0.030, hollow) * amount;
            float bank = smoothstep(brim - 0.060, brim, hollow) * amount;
            rgb *= 1.0 - 0.22 * bank * (1.0 - pool);
            if (pool > 0.0) {
                // Clouds go by in it, and a gust dulls it.
                float bright = 1.0 - cloudShade(vec3(pp.x * 2.0 + 19.0, 0.0, pp.y * 2.0), m_Air * 1.6, 1.0);
                vec3 sky = mix(vec3(0.42, 0.50, 0.58), vec3(0.74, 0.78, 0.82), clamp(bright * 1.3, 0.0, 1.0));
                sky *= 1.0 - 0.18 * m_Wind * gustAt(pp, m_Gusts);
                float blades = step(0.62, cnoise(pp * 6.3 + 4.0)) * (1.0 - smoothstep(brim + 0.02, brim + 0.07, hollow));
                rgb = mix(rgb, sky, pool * (0.78 - 0.45 * blades));
                if (m_Rain > 0.0) {
                    rgb += vec3(0.16, 0.18, 0.20) * rainRings(pp * 2.2, 1.3, m_Rain) * pool;
                }
            }
        }
    }
#ifdef HAS_SCARS
    if (water <= 0.004) {
        // Where men have fought: turf torn up and trodden into the earth, in
        // winter the snow stamped through to it; and what they shed there.
        vec4 scar = texture2D(m_ScarMap, texCoord);
        if (scar.r + scar.g + scar.a > 0.01) {
            vec2 sp = worldPos.xz;
            float torn = cnoise(sp * 1.9 + 23.0) * 0.55 + cnoise(sp * 5.7 + 2.0) * 0.45;
            float lumS = dot(rgb, vec3(0.30, 0.59, 0.11));
            float mud = smoothstep(0.16, 0.55, scar.r + (torn - 0.5) * 0.55 * min(1.0, scar.r * 5.0));
            // Clods and the holes they came out of.
            float clod = cnoise(sp * 4.3 + 9.0);
#ifdef HAS_GRAIN
            clod += (tile.g - 0.5) * 1.8;
#endif
            vec3 soil = vec3(0.43, 0.34, 0.23) * clamp(lumS * 1.7, 0.55, 1.05) * (0.80 + 0.42 * clod);
            rgb = mix(rgb, soil, mud * 0.85);
            if (m_Wet > 0.0) {
                // Rain turns it to a mire, water standing in the footprints.
                float print = smoothstep(0.58, 0.68, cnoise(sp * 2.7 + 5.0) * 0.7 + cnoise(sp * 7.0) * 0.3);
                rgb *= 1.0 - 0.22 * mud * m_Wet;
                rgb = mix(rgb, vec3(0.50, 0.55, 0.60), print * mud * smoothstep(0.25, 0.7, m_Wet) * 0.55);
            }
            if (scar.g > 0.01) {
                // Burnt: the grass singed to straw at the edge, then soot, with
                // ash lying on it in drifts, and bits of charcoal.
                float edge = scar.g + (torn - 0.5) * 0.50 * min(1.0, scar.g * 5.0);
                float singed = smoothstep(0.04, 0.20, edge), black = smoothstep(0.18, 0.50, edge);
                float bits = cnoise(sp * 8.7 + 3.0);
                rgb = mix(rgb, vec3(0.44, 0.33, 0.16) * clamp(lumS * 1.9, 0.5, 1.1), singed * 0.70);
                vec3 soot = vec3(0.105, 0.095, 0.088) * (0.55 + 0.9 * torn);
                float ashy = smoothstep(0.50, 0.68, cnoise(sp * 0.95 + 61.0) * 0.6 + cnoise(sp * 3.3 + 7.0) * 0.4 + (scar.g - 0.6) * 0.25);
                soot = mix(soot, vec3(0.47, 0.455, 0.44) * (0.75 + 0.5 * bits), ashy * 0.75 * (1.0 - 0.5 * m_Wet));
                soot *= 1.0 - 0.75 * smoothstep(0.72, 0.80, bits);
#ifdef HAS_GRAIN
                soot *= 1.0 + (tile.g - 0.5) * 0.9;
#endif
                rgb = mix(rgb, max(soot, vec3(0.0)), black * 0.92);
                // What still glows shows in the cracks between.
                float vein = 1.0 - smoothstep(0.0, 0.16, abs(cnoise(sp * 3.7 + 19.0) - 0.5));
                float breath = 0.65 + 0.35 * sin(m_Time * 1.9 + cnoise(sp * 1.1) * 14.0);
                coals = scar.b * black * vein * smoothstep(0.35, 0.65, bits + scar.b * 0.4) * breath;
            }
            // Blood soaks into earth and stands out on snow.
            float red = smoothstep(0.14, 0.62, scar.a + (torn - 0.5) * 0.45 * min(1.0, scar.a * 5.0));
            float white = smoothstep(0.45, 0.75, lumS) * m_Snow * (1.0 - mud);
            if (scar.a > 0.05 && m_Zoom < 60.0) {
                // Drops flung round it, each with its own size.
                vec2 dp = sp * 4.6, dc = floor(dp);
                float dh = hash(dc + 5.5);
                vec2 dd = fract(dp) - (vec2(hash(dc + 1.3), hash(dc + 7.9)) * 0.6 + 0.2);
                float drop = 1.0 - smoothstep(0.55, 1.0, length(dd) / (0.08 + 0.24 * dh * dh));
                red = max(red, drop * step(1.0 - scar.a * 1.6, hash(dc + 9.7)) * (1.0 - smoothstep(35.0, 60.0, m_Zoom)));
            }
            vec3 stain = mix(vec3(0.20, 0.065, 0.045), vec3(0.52, 0.10, 0.09), white);
            rgb = mix(rgb, stain, red * mix(0.62, 0.72, white));
        }
    }
#endif
#ifdef HAS_FLOOD
    if (water <= 0.004) {
        // A river in spate: brown water spread over the low meadows, its
        // edge ragged, the ground just beyond it dark and soaked.
        float f = texture2D(m_FloodMap, texCoord).r;
        if (f > 0.02) {
            vec2 fp = worldPos.xz;
            float edge = cnoise(fp * 0.9 + 31.0) * 0.5 + cnoise(fp * 2.7) * 0.5;
            float sheet = smoothstep(0.18, 0.42, f + (edge - 0.5) * 0.3);
            // Muddy water, the colour of the soil it carries, with the sky
            // caught in its slow ripples; grass tips still show through
            // where it is shallow.
            float ripple = cnoise(fp * 0.9 + vec2(m_Time * 0.12, -m_Time * 0.09))
                         * 0.6 + cnoise(fp * 2.6 - vec2(m_Time * 0.2, m_Time * 0.15)) * 0.4;
            float sky = smoothstep(0.55, 0.85, ripple);
            vec3 flood = mix(vec3(0.36, 0.34, 0.26), vec3(0.24, 0.29, 0.30), smoothstep(0.25, 0.7, f));
            flood = mix(flood, vec3(0.58, 0.66, 0.72), sky * 0.45);
            flood *= 0.90 + 0.14 * ripple;
            float shallowF = 1.0 - smoothstep(0.25, 0.55, f);
            rgb *= 1.0 - 0.28 * smoothstep(0.02, 0.2, f) * (1.0 - sheet);
            rgb = mix(rgb, flood, sheet * (0.88 - 0.30 * shallowF));
            // A scum line of foam and flotsam along the edge of the flood.
            float rim = smoothstep(0.10, 0.0, abs(f + (edge - 0.5) * 0.3 - 0.3)) * (0.5 + 0.5 * cnoise(fp * 4.0));
            rgb = mix(rgb, vec3(0.80, 0.78, 0.68), rim * 0.35);
        }
    }
#endif
    if (m_Wet > 0.0 && water <= 0.004) {
        // Wet ground: darker and a touch richer, as soaked earth and grass are.
        float lumW = dot(rgb, vec3(0.30, 0.59, 0.11));
        rgb = mix(vec3(lumW), rgb, 1.0 + 0.18 * m_Wet) * (1.0 - 0.17 * m_Wet);
    }
    if (m_Rain > 0.3 && water <= 0.004 && m_Zoom < 70.0) {
        // Close up in a downpour the drops splash where they land: a tiny
        // white burst, gone in a tenth of a second, here and there and
        // never twice in the same spot.
        vec2 dp = worldPos.xz * 1.8;
        vec2 dc = floor(dp);
        float dh = hash(dc + 12.7);
        float age = fract(m_Time * 2.6 + dh);
        float struck = step(1.0 - (m_Rain - 0.3) * 0.5, hash(dc + floor(m_Time * 2.6 + dh) + 0.5));
        vec2 at = vec2(hash(dc + 2.2), hash(dc + 6.6)) * 0.6 + 0.2;
        float splash = (1.0 - smoothstep(0.0, 0.05 + age * 0.12, length(fract(dp) - at)))
                     * (1.0 - smoothstep(0.0, 0.25, age)) * struck;
        rgb += vec3(0.30, 0.32, 0.34) * splash * (1.0 - smoothstep(30.0, 70.0, m_Zoom));
    }
    if (water <= 0.004 && m_Zoom < 150.0) {
        // The edge of the water. A coarse level of the painted texture has
        // the water's alpha spread a couple of paces inland: that is where
        // the ground is damp, whatever the season has laid on it.
#if __VERSION__ >= 130
        float by = smoothstep(0.015, 0.16, 1.0 - textureLod(m_ColorMap, texCoord, max(m_Shoal, log2(m_Zoom) - 4.0)).a);
#else
        float by = smoothstep(0.015, 0.16, 1.0 - texture2D(m_ColorMap, texCoord, 3.0).a);
#endif
        if (by > 0.0) {
            float fade = 1.0 - smoothstep(80.0, 150.0, m_Zoom);
            vec2 sp = worldPos.xz;
            float rag = cnoise(sp * 0.8 + 5.0) * 0.6 + cnoise(sp * 2.9) * 0.4;
            float damp = smoothstep(0.25, 0.75, by + (rag - 0.5) * 0.5) * fade * (1.0 - 0.6 * m_Snow);
            rgb = mix(rgb, mix(rgb, c.rgb, 0.7) * vec3(0.74, 0.76, 0.80), damp * 0.75);
#ifdef HAS_GRAIN
            // A strand of stones where the water has washed the earth away,
            // wet at the brink; broad by a stream, a scatter on the sea sand.
            if (close) {
            float strand = smoothstep(0.30, 0.62, by + (rag - 0.5) * 0.7 + (shingle - 0.5) * 0.45) * fade * (1.0 - 0.75 * covered);
            strand *= worldPos.y < 0.9 ? 0.45 * smoothstep(0.40, 0.62, cnoise(sp * 0.23 + 3.0)) : 0.85;
            vec3 pebbles = mix(vec3(0.50, 0.47, 0.41), vec3(0.60, 0.53, 0.43), cnoise(sp * 5.1)) * (0.30 + 1.05 * shingle);
            pebbles *= clamp(dot(c.rgb, vec3(0.30, 0.59, 0.11)) * 2.3, 0.55, 1.10) * (1.0 - 0.22 * by);
            rgb = mix(rgb, pebbles, strand);
            }
#endif
            // Ice holds the water still.
            float sea = 1.0 - m_Snow;
#ifdef HAS_FLOW
            sea -= texture2D(m_FlowMap, texCoord).a;
#endif
            if (worldPos.y < 0.9 && sea > 0.0) {
                fade *= sea;
                // The beach: every wave runs a little way up the sand, thins
                // to a lace of foam and drains back, leaving it shining.
                float beat = m_Time * 0.75 + cnoise(sp * 0.06) * 9.0;
                float up = 0.5 + 0.5 * sin(beat);
                float reach = (0.10 + 0.42 * up * up) * (0.7 + 0.6 * rag) * (1.0 + 0.5 * m_Wind);
                float sheet = 1.0 - smoothstep(reach - 0.05, reach, worldPos.y);
                float fringe = smoothstep(reach - 0.16, reach - 0.03, worldPos.y) * sheet;
#ifdef HAS_GRAIN
                if (close) {
                    vec2 net = sp * 0.050 + vec2(0.0, up * 0.02);
                    fringe = max(fringe * 0.55, foamed(0.25 + 0.60 * fringe, texture2D(m_WaterMap, net).b) * sheet);
                }
#endif
                float drained = (1.0 - smoothstep(0.45, 0.85, worldPos.y)) * (1.0 - sheet);
                vec3 film = mix(rgb, vec3(0.46, 0.60, 0.62), 0.45);
                rgb += vec3(0.05, 0.06, 0.07) * drained * by * fade;
                rgb = mix(rgb, film, sheet * by * fade * 0.8);
                rgb = mix(rgb, vec3(0.91, 0.94, 0.95), fringe * by * fade * (0.45 + 0.4 * cos(beat) * 0.5 + 0.2 * rag));
            }
        }
    }
#ifdef SHADED
    // On water it is fainter: the light comes back out of it from all round.
    rgb *= mix(vec3(1.0), vec3(0.40, 0.46, 0.57), shaded(worldPos, vec3(0.0, 1.0, 0.0)) * m_ShadeHow.x * (1.0 - 0.45 * smoothstep(0.1, 0.6, water)));
#endif
    rgb *= cloudShade(worldPos, m_Air, m_Clouds);
#ifdef HAS_COLOR
    rgb *= m_Color.rgb;
#endif
#ifdef MIRRORS
    if (water > 0.004) {
        // Where the line of sight meets the surface: what is drawn here is the bottom.
        float level = max(worldPos.y, texture2D(m_LevelMap, texCoord).r);
        vec3 w = worldPos + vec3(0.5487, 0.6310, 0.5487) * ((level - worldPos.y) / 0.6310);
        // The waves pull it about, most of all toward and away from the eye.
        vec2 pulled = surface.rg * 0.16 + vec2(0.7071) * (surface.r + surface.g) * 0.24;
        pulled *= 1.0 + 0.8 * m_Wind;
        // Eight asked of: the sides of a thing are less sharp than its foot, and it is drawn out downwards.
        vec4 m = vec4(0.0);
        for (int i = 0; i < 8; i++) {
            float k = (float(i) - 3.5) / 3.5, side = (mod(float(i), 2.0) - 0.5) * (0.5 + abs(k));
            m += mirrored(w + vec3(pulled.x, 0.0, pulled.y) * (1.0 + 0.5 * k) + (vec3(0.13, 0.0, 0.13) * k + vec3(0.12, 0.0, -0.12) * side) * (1.0 + m_Wind)) * 0.125;
        }
        m.rgb /= max(m.a, 0.001);
        // Over a shallow bed the bed shows through; and each small wave has its own share of it.
        float keeps = mix(0.62, 1.0, smoothstep(0.15, 0.60, water)) * (1.0 - 0.7 * clamp(dot(surface.rg, vec2(-0.86, -0.51)), 0.0, 1.0));
        // Not through foam or ice, and hardly on water beaten by rain.
        float foam = smoothstep(0.22, 0.65, dot(froth, vec3(0.3333)));
        float much = m.a * keeps * min(1.0, water * 7.0) * m_Mirror * (1.0 - foam) * (1.0 - 0.45 * m_Rain) * (1.0 - 0.85 * m_Snow * smoothstep(0.4, 0.8, c.a));
        // A little of the water's own colour goes with it.
        rgb = mix(rgb, m.rgb * vec3(0.80, 0.88, 0.94), much * 0.74);
        if (m_Blaze > 1.05) {
            // A light in the dark: a broken streak of it lies on the water toward the eye.
            vec3 light = vec3(0.0);
            for (int i = 0; i < 9; i++) {
                float k = (float(i) - 3.0) * 0.26;
                vec4 one = mirrored(w + vec3(pulled.x, 0.0, pulled.y) * 2.2 + vec3(k, 0.0, k) + vec3(0.10, 0.0, -0.10) * (mod(float(i), 2.0) - 0.5));
                light += max(vec3(0.0), one.rgb - 1.0) * (1.0 - 0.12 * abs(float(i) - 3.0));
            }
            rgb += light * vec3(0.75, 0.36, 0.11) * keeps * m_Mirror * (1.0 - m_Snow * smoothstep(0.4, 0.8, c.a)) * min(1.0, water * 7.0);
        }
    }
#endif
    rgb += vec3(2.1, 0.52, 0.07) * coals * m_Blaze;
    rgb = mist(rgb, worldPos, m_Air, m_Mist);
    gl_FragColor = vec4(grade(rgb), 1.0);
}
