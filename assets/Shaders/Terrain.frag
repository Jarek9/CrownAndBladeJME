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

varying vec2 texCoord;
varying vec3 worldPos;

#import "Shaders/Clouds.glsllib"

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

void main() {
    vec4 c = texture2D(m_ColorMap, texCoord);
    vec3 rgb = c.rgb;
    float water = 1.0 - c.a;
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
                rgb = mix(rgb, vec3(0.86, 0.90, 0.92), fleck * 0.45 * k * near);
            }
        }
#endif
        // Cat's paws: a gust roughens the water and darkens it where it goes.
        rgb *= 1.0 - 0.16 * m_Wind * smoothstep(0.35, 0.9, gustAt(p, m_Gusts)) * deep;
        // Broad sheen on the swell, visible from any height.
        float sheen = smoothstep(0.60, 0.80, swell * 0.6 + ripple * 0.4);
        rgb += vec3(0.06, 0.07, 0.08) * sheen * deep;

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
        }
        // The sky's clouds drift across the open water as brighter patches.
        float cloudSky = 1.0 - cloudShade(vec3(p.x + 37.0, 0.0, p.y - 21.0), m_Air, 1.0);
        rgb += vec3(0.07, 0.08, 0.09) * cloudSky * deep * sea;
        float shore = smoothstep(0.55, 0.78, c.a);
        float breathe = 0.5 + 0.5 * sin(t * 1.3 + swell * 9.0);
        rgb = mix(rgb, vec3(0.88, 0.92, 0.94), shore * breathe * 0.35);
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
                + lee * 0.55 * min(1.0, m_Snow * 4.0)) * step(0.996, c.a);
        float lum = dot(c.rgb, vec3(0.30, 0.59, 0.11));
        vec3 snow = vec3(0.92, 0.95, 1.0) * clamp(lum * 2.6, 0.55, 1.05) * (1.0 + 0.07 * lee);
        // The flank of a drift, where it falls away to the level snow,
        // catches a little blue shadow, so the mound reads under full cover.
        float flank = smoothstep(0.15, 0.45, lee) * (1.0 - smoothstep(0.45, 0.85, lee));
        snow *= 1.0 - 0.09 * flank * vec3(1.0, 0.9, 0.6);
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
        // Close up, grass gets a blade-scale grain the painted texture is
        // too coarse to carry: tufts, darker clumps, the odd lighter stem.
        float grassy = smoothstep(0.02, 0.10, rgb.g - max(rgb.r, rgb.b));
        float close = 1.0 - smoothstep(25.0, 70.0, m_Zoom);
        if (grassy * close > 0.0) {
            vec2 gp = worldPos.xz;
            float tuft = cnoise(gp * 2.3) * 0.6 + cnoise(gp * 6.1 + 3.7) * 0.4;
            float clump = cnoise(gp * 0.7 + 11.0);
            float k = (tuft - 0.5) * 0.16 + (clump - 0.5) * 0.10;
            rgb *= 1.0 + k * grassy * close;
            float stem = step(0.93, chash(floor(gp * 5.0)));
            rgb = mix(rgb, rgb * vec3(1.15, 1.18, 0.95), stem * 0.6 * grassy * close);
        }
        // Close up, every kind of ground gets a grain of its own and a
        // little relief: the painted texture holds four texels to a unit,
        // which from near is a smooth wash. Bare earth and sand get a
        // scatter of pebbles; heather gets its dark and flowering clumps.
        float near = 1.0 - smoothstep(18.0, 60.0, m_Zoom);
        if (near > 0.0) {
            vec2 gp = worldPos.xz;
            float n1 = cnoise(gp * 3.1);
            float n2 = cnoise(gp * 8.3 + 7.1);
            // Relief from a slow height noise, lit from the upper left.
            float h0 = cnoise(gp * 1.6 + 2.3);
            float hx = cnoise((gp + vec2(0.15, 0.0)) * 1.6 + 2.3);
            float hz = cnoise((gp + vec2(0.0, 0.15)) * 1.6 + 2.3);
            float relief = ((h0 - hx) * 0.6 + (h0 - hz) * 0.4) * 2.2;
            float bare = 1.0 - grassy;
            rgb *= 1.0 + ((n1 - 0.5) * 0.10 + (n2 - 0.5) * 0.08 * bare + relief * 0.10) * near;
            float pebble = step(0.955, chash(floor(gp * 6.0))) * bare
                         * (1.0 - smoothstep(0.30, 0.42, dot(rgb, vec3(0.30, 0.59, 0.11)) - 0.35));
            vec2 pf = fract(gp * 6.0) - 0.5;
            float round = 1.0 - smoothstep(0.18, 0.30, length(pf));
            rgb = mix(rgb, rgb * vec3(1.20, 1.17, 1.10), pebble * round * 0.55 * near);
            rgb = mix(rgb, rgb * 0.78, pebble * (1.0 - round) * step(length(pf + vec2(0.06, -0.06)), 0.3) * 0.3 * near);
            // Heather: purple-brown ground. Darker woody clumps and pink
            // flower heads in the light.
            float heathy = smoothstep(0.0, 0.05, rgb.r - rgb.g) * smoothstep(-0.02, 0.04, rgb.b - rgb.g * 0.75);
            if (heathy > 0.0) {
                float clump = cnoise(gp * 4.2 + 13.0);
                float bloom = step(0.80, chash(floor(gp * 9.0) + 3.0)) * smoothstep(0.45, 0.65, clump);
                rgb *= 1.0 - 0.16 * smoothstep(0.55, 0.30, clump) * heathy * near;
                rgb = mix(rgb, vec3(0.62, 0.36, 0.52) * (0.8 + 0.4 * n2), bloom * 0.45 * heathy * near);
            }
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
            float path = smoothstep(0.10, 0.48, w + (ragged - 0.5) * 0.24);
            float lum = dot(rgb, vec3(0.30, 0.59, 0.11));
            vec3 earth = vec3(0.56, 0.45, 0.32) * clamp(lum * 1.9, 0.62, 1.12);
            // The busiest roads are churned darker, in patches.
            float rut = smoothstep(0.75, 0.95, w) * (0.5 + 0.5 * cnoise(wp * 5.3));
            earth *= 1.0 - 0.10 * rut;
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
        if (scar.r + scar.a > 0.01) {
            vec2 sp = worldPos.xz;
            float torn = cnoise(sp * 1.9 + 23.0) * 0.55 + cnoise(sp * 5.7 + 2.0) * 0.45;
            float lumS = dot(rgb, vec3(0.30, 0.59, 0.11));
            float mud = smoothstep(0.16, 0.55, scar.r + (torn - 0.5) * 0.55 * min(1.0, scar.r * 5.0));
            // Clods and the holes they came out of.
            float clod = cnoise(sp * 4.3 + 9.0);
            vec3 soil = vec3(0.43, 0.34, 0.23) * clamp(lumS * 1.7, 0.55, 1.05) * (0.80 + 0.42 * clod);
            rgb = mix(rgb, soil, mud * 0.85);
            if (m_Wet > 0.0) {
                // Rain turns it to a mire, water standing in the footprints.
                float print = smoothstep(0.58, 0.68, cnoise(sp * 2.7 + 5.0) * 0.7 + cnoise(sp * 7.0) * 0.3);
                rgb *= 1.0 - 0.22 * mud * m_Wet;
                rgb = mix(rgb, vec3(0.50, 0.55, 0.60), print * mud * smoothstep(0.25, 0.7, m_Wet) * 0.55);
            }
            // Blood soaks into earth and stands out on snow.
            float red = smoothstep(0.14, 0.62, scar.a + (torn - 0.5) * 0.45 * min(1.0, scar.a * 5.0));
            float white = smoothstep(0.45, 0.75, lumS) * m_Snow * (1.0 - mud);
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
        float by = smoothstep(0.015, 0.16, 1.0 - texture2D(m_ColorMap, texCoord, 3.0).a);
        if (by > 0.0) {
            float fade = 1.0 - smoothstep(80.0, 150.0, m_Zoom);
            vec2 sp = worldPos.xz;
            float rag = cnoise(sp * 0.8 + 5.0) * 0.6 + cnoise(sp * 2.9) * 0.4;
            float damp = smoothstep(0.25, 0.75, by + (rag - 0.5) * 0.5) * fade * (1.0 - 0.6 * m_Snow);
            rgb = mix(rgb, mix(rgb, c.rgb, 0.7) * vec3(0.74, 0.76, 0.80), damp * 0.75);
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
                float lace = smoothstep(reach - 0.16, reach - 0.03, worldPos.y) * sheet;
                float drained = (1.0 - smoothstep(0.45, 0.85, worldPos.y)) * (1.0 - sheet);
                vec3 film = mix(rgb, vec3(0.46, 0.60, 0.62), 0.45);
                rgb += vec3(0.05, 0.06, 0.07) * drained * by * fade;
                rgb = mix(rgb, film, sheet * by * fade * 0.8);
                rgb = mix(rgb, vec3(0.91, 0.94, 0.95), lace * by * fade * (0.45 + 0.4 * cos(beat) * 0.5 + 0.2 * rag));
            }
        }
    }
    rgb *= cloudShade(worldPos, m_Air, m_Clouds);
#ifdef HAS_COLOR
    rgb *= m_Color.rgb;
#endif
    rgb = mist(rgb, worldPos, m_Air, m_Mist);
    gl_FragColor = vec4(grade(rgb), 1.0);
}
