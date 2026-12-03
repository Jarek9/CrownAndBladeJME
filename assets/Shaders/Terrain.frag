#import "Common/ShaderLib/GLSLCompat.glsllib"

// Ground colour comes from the painted texture. Its alpha marks water: one on
// land, falling toward zero with depth. Wherever there is water the surface
// is animated here - a slow swell, glints where wave crests meet the sun, and
// a breathing line of foam along the shore.

uniform sampler2D m_ColorMap;
uniform float m_Time;
uniform float m_Snow;
uniform float m_Zoom;
uniform float m_Clouds;
#ifdef HAS_COLOR
uniform vec4 m_Color;
#endif

varying vec2 texCoord;
varying vec3 worldPos;

#import "Shaders/Clouds.glsllib"

float hash(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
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
            rgb += vec3(0.65, 0.68, 0.70) * glint * near * min(1.0, water * 2.0);
        }
        // Broad sheen on the swell, visible from any height.
        float sheen = smoothstep(0.60, 0.80, swell * 0.6 + ripple * 0.4);
        rgb += vec3(0.06, 0.07, 0.08) * sheen * deep;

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
        float cover = smoothstep(0.15, 0.55, m_Snow * (0.55 + 0.7 * drift)) * step(0.996, c.a);
        float lum = dot(c.rgb, vec3(0.30, 0.59, 0.11));
        vec3 snow = vec3(0.92, 0.95, 1.0) * clamp(lum * 2.6, 0.55, 1.05);
        rgb = mix(rgb, snow, cover);
        // Still water skins over with grey ice in the shallows.
        float ice = step(0.004, water) * smoothstep(0.4, 0.8, c.a) * m_Snow;
        rgb = mix(rgb, vec3(0.70, 0.78, 0.84), ice * 0.7);
    }
    rgb *= cloudShade(worldPos, m_Time, m_Clouds);
#ifdef HAS_COLOR
    rgb *= m_Color.rgb;
#endif
    gl_FragColor = vec4(rgb, 1.0);
}
