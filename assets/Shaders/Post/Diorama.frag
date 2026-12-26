#import "Common/ShaderLib/GLSLCompat.glsllib"
#import "Common/ShaderLib/MultiSample.glsllib"
#import "Shaders/Clouds.glsllib"

// The look of a model landscape on a table, seen close: what lies at the
// distance of the middle of the view is crisp, the near and far edges of the
// picture melt softly away - the "tilt-shift" of a photograph of a model
// railway. Over it a gentle grade: sunlit colours a shade warmer, the shade
// a shade cooler, the whole a little richer, and the middle slightly
// sharpened so figures read cleanly.

uniform COLORTEXTURE m_Texture;
uniform DEPTHTEXTURE m_DepthTexture;
varying vec2 texCoord;

uniform vec2 g_FrustumNearFar;
uniform float m_FocusDistance;
uniform float m_FocusSpan;
uniform float m_MaxBlur;
uniform float m_Strength;
uniform float m_Warmth;
uniform float m_Saturation;
uniform vec2 m_Resolution;
uniform float m_Flash;
uniform vec3 m_Light;
uniform float m_Night;

// The scene is lit past white - fire, sparks, sun on the water. Up to four
// fifths of white the picture is left as painted; above that the light is
// rolled off toward white instead of being cut, so a flame keeps its shape.
vec4 toned(vec2 uv) {
    vec4 c = getColor(m_Texture, uv);
    c.rgb *= m_Light;
    vec3 over = max(c.rgb - 0.8, vec3(0.0));
    c.rgb = c.rgb - over + over * 0.2 / (over + 0.2);
    return c;
}

float linearDepth(vec2 uv) {
    // Parallel projection: the depth buffer is linear between the planes.
    float d = getDepth(m_DepthTexture, uv).r;
    return mix(g_FrustumNearFar.x, g_FrustumNearFar.y, d);
}

// Twelve taps on two rings, rotated against each other.
const int TAPS = 12;
vec2 tap(int i) {
    if (i == 0) return vec2(1.0, 0.0);
    if (i == 1) return vec2(0.5, 0.866);
    if (i == 2) return vec2(-0.5, 0.866);
    if (i == 3) return vec2(-1.0, 0.0);
    if (i == 4) return vec2(-0.5, -0.866);
    if (i == 5) return vec2(0.5, -0.866);
    if (i == 6) return vec2(0.0, 0.5);
    if (i == 7) return vec2(-0.433, 0.25);
    if (i == 8) return vec2(-0.433, -0.25);
    if (i == 9) return vec2(0.0, -0.5);
    if (i == 10) return vec2(0.433, -0.25);
    return vec2(0.433, 0.25);
}

#ifdef HEAT
uniform vec4 m_Heat[8];
uniform float m_Time;

// Air over a fire bends the light: what is seen through it trembles. The
// picture is read a pixel or two aside, by noise that streams upward, in a
// column that is widest just over the flames and thins out above them.
vec2 shimmer(vec2 at) {
    float aspect = m_Resolution.x / m_Resolution.y;
    vec2 shift = vec2(0.0);
    for (int i = 0; i < 8; i++) {
        vec4 h = m_Heat[i];
        vec2 p = (at - h.xy) * vec2(aspect, 1.0) / h.z;
        if (abs(p.x) > 1.7 || p.y < -0.8 || p.y > 3.2) {
            continue;
        }
        float column = 1.0 - smoothstep(0.5, 1.6, abs(p.x));
        column *= smoothstep(-0.8, 0.3, p.y) * (1.0 - smoothstep(1.0, 3.2, p.y));
        vec2 q = vec2(p.x * 2.6 + float(i) * 7.3, p.y * 1.7 - m_Time * 2.4);
        vec2 n = vec2(cnoise(q), cnoise(q + vec2(31.7, 11.9))) - 0.5;
        shift += n * vec2(1.0, 0.55) * column * h.w * h.z;
    }
    // In shares of the screen's height until here; never more than a few
    // pixels, or the picture would smear instead of tremble.
    float most = 4.0 / 720.0;
    shift = clamp(shift * 0.10, vec2(-most), vec2(most));
    return shift / vec2(aspect, 1.0);
}
#endif

void main() {
    vec2 uv0 = texCoord;
#ifdef HEAT
    uv0 = clamp(texCoord + shimmer(texCoord), vec2(0.0), vec2(1.0));
#endif
    vec4 base = toned(uv0);
    vec2 px = 1.0 / m_Resolution;
    vec3 rgb = base.rgb;

    // How far out of the plane of focus this pixel lies, 0 .. 1.
    float depth = linearDepth(uv0);
    float off = abs(depth - m_FocusDistance) / max(1.0, m_FocusSpan);
    // The screen edges soften a little too, so that the open sky beyond the
    // map's rim (which has no depth of its own) melts like the far ground.
    // Only a narrow strip along the top and bottom of the picture softens,
    // and ground far out of the plane of focus - the world beyond the map's
    // rim. Everything the player plays on stays sharp.
    float edge = smoothstep(0.86, 1.0, abs(uv0.y - 0.5) * 2.0);
    float blur = clamp(max(smoothstep(1.6, 2.6, off), edge * 0.8), 0.0, 1.0) * m_Strength;
    float radius = blur * m_MaxBlur;

    if (radius > 0.35) {
        vec3 sum = rgb;
        float weight = 1.0;
        for (int i = 0; i < TAPS; i++) {
            vec2 uv = uv0 + tap(i) * radius * px;
            vec3 c = toned(uv).rgb;
            // A sharp thing in focus must not bleed over the soft ground
            // around it: taps that are themselves in focus count less.
            float tOff = abs(linearDepth(uv) - m_FocusDistance) / max(1.0, m_FocusSpan);
            float w = mix(0.25, 1.0, smoothstep(0.15, 0.45, tOff));
            sum += c * w;
            weight += w;
        }
        rgb = sum / weight;
    } else {
        // In focus: a light unsharp mask over the four neighbours.
        vec3 n = toned(uv0 + vec2(px.x, 0.0)).rgb
               + toned(uv0 - vec2(px.x, 0.0)).rgb
               + toned(uv0 + vec2(0.0, px.y)).rgb
               + toned(uv0 - vec2(0.0, px.y)).rgb;
        float sharp = 0.22 * m_Strength * (1.0 - radius / 0.35);
        rgb = clamp(rgb + (rgb - n * 0.25) * sharp, 0.0, 1.0);
    }

    // Grade: split toning by brightness, then saturation.
    float lum = dot(rgb, vec3(0.299, 0.587, 0.114));
    vec3 warm = vec3(1.0 + 0.06 * m_Warmth, 1.0 + 0.015 * m_Warmth, 1.0 - 0.06 * m_Warmth);
    vec3 cool = vec3(1.0 - 0.03 * m_Warmth, 1.0, 1.0 + 0.05 * m_Warmth);
    rgb *= mix(cool, warm, smoothstep(0.25, 0.75, lum));
    lum = dot(rgb, vec3(0.299, 0.587, 0.114));
    rgb = mix(vec3(lum), rgb, m_Saturation);

    // By moonlight the eye sees little colour, but fire keeps its own.
    float dim = m_Night * (1.0 - smoothstep(0.25, 0.50, max(rgb.r, max(rgb.g, rgb.b))));
    rgb = mix(rgb, vec3(lum) * vec3(0.82, 0.96, 1.30), dim * 0.45);

    // Lightning: cold light over everything, the colours half drowned in it.
    rgb = mix(rgb, vec3(lum), m_Flash * 0.5) * (1.0 + m_Flash * vec3(0.80, 0.90, 1.10));

    gl_FragColor = vec4(clamp(rgb, 0.0, 1.0), base.a);
}
