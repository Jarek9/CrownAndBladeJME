#import "Common/ShaderLib/GLSLCompat.glsllib"

// The campaign chart, alive: the painted parchment underneath, and on it the
// same weather as the battlefield - the sea moving, cloud shadows drifting
// across the land, and over the regions not yet reached a bank of mist that
// rolls slowly instead of a flat brown blank.
//
// Mask: red is open water (half for the shallows along a coast), green is
// unknown land, softened across region borders so the mist thins out rather
// than stopping at a ruled line.

uniform sampler2D m_ColorMap;
uniform sampler2D m_MaskMap;
uniform float m_Time;
#ifdef REVEAL
uniform sampler2D m_ColorPrev;
uniform sampler2D m_MaskPrev;
uniform float m_Reveal;
#endif

varying vec2 texCoord;

#import "Shaders/Clouds.glsllib"

void main() {
    vec3 c = texture2D(m_ColorMap, texCoord).rgb;
    vec4 mask = texture2D(m_MaskMap, texCoord);
    float t = m_Time;
    // Chart units: the whole sheet is a few hundred "metres" of noise so the
    // shared cloud functions keep their scale.
    vec2 p = texCoord * 900.0;

#ifdef REVEAL
    // Land just opened by a conquest comes out of the mist in patches, as a
    // bank breaks up in the wind, not as a square switched on: each spot
    // goes over from the old chart to the new one at its own moment, the
    // thin places first. Where nothing changed the two charts are the same.
    float gust = cfbm(p * 0.014 + vec2(t * 0.05, -t * 0.03));
    float k = smoothstep(gust * 0.55, gust * 0.55 + 0.45, m_Reveal);
    c = mix(texture2D(m_ColorPrev, texCoord).rgb, c, k);
    mask = mix(texture2D(m_MaskPrev, texCoord), mask, k);
#endif

    // The sea: two sets of swell crossing, catching the light in short glints.
    // Only charted water moves: the sepia sea of the unknown is ink on paper.
    float water = mask.r * (1.0 - mask.g);
    if (water > 0.0) {
        vec2 q1 = p * vec2(0.060, 0.090) + vec2(t * 0.35, t * 0.12);
        vec2 q2 = p * vec2(0.085, 0.055) - vec2(t * 0.22, -t * 0.28);
        float swell = cnoise(q1) * 0.5 + cnoise(q2) * 0.5;
        float glint = smoothstep(0.70, 0.86, swell);
        c *= 0.94 + 0.10 * swell;
        c += vec3(0.20, 0.22, 0.20) * glint * water;
        // Surf along the coast, breathing in and out.
        float shore = smoothstep(0.35, 0.65, mask.r) * (1.0 - smoothstep(0.65, 0.95, mask.r)) * (1.0 - mask.g);
        float surf = 0.5 + 0.5 * sin(t * 1.3 + cnoise(p * 0.05) * 6.0);
        c = mix(c, vec3(0.90, 0.92, 0.88), shore * surf * 0.35);
    }

    // Cloud shadows over everything.
    vec3 wp = vec3(p.x, 0.0, p.y);
    c *= cloudShade(wp, vec2(1.55, -0.45) * t, 0.22);

    // Mist over the unknown: thick, slow, pale as the paper.
    float unknown = mask.g;
    if (unknown > 0.0) {
        vec2 q = p * 0.010 + vec2(t * 0.020, t * 0.012);
        float bank = cfbm(q) * 0.7 + cfbm(q * 2.7 + 3.1 - vec2(t * 0.015, 0.0)) * 0.3;
        // A veil with gaps in it: the faded chart shows through where the
        // bank thins, and the sheet's worn frame is never covered.
        vec2 e = min(texCoord, 1.0 - texCoord);
        float frame = smoothstep(0.022, 0.050, min(e.x, e.y));
        float d = unknown * frame * (0.12 + 0.50 * smoothstep(0.40, 0.78, bank));
        vec3 fog = vec3(0.86, 0.80, 0.66) * (0.92 + 0.10 * bank);
        c = mix(c, fog, d);
    }

    gl_FragColor = vec4(grade(c), 1.0);
}
