#import "Common/ShaderLib/GLSLCompat.glsllib"
#import "Common/ShaderLib/MultiSample.glsllib"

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

void main() {
    vec4 base = getColor(m_Texture, texCoord);
    vec2 px = 1.0 / m_Resolution;
    vec3 rgb = base.rgb;

    // How far out of the plane of focus this pixel lies, 0 .. 1.
    float depth = linearDepth(texCoord);
    float off = abs(depth - m_FocusDistance) / max(1.0, m_FocusSpan);
    // The screen edges soften a little too, so that the open sky beyond the
    // map's rim (which has no depth of its own) melts like the far ground.
    // Only a narrow strip along the top and bottom of the picture softens,
    // and ground far out of the plane of focus - the world beyond the map's
    // rim. Everything the player plays on stays sharp.
    float edge = smoothstep(0.86, 1.0, abs(texCoord.y - 0.5) * 2.0);
    float blur = clamp(max(smoothstep(1.6, 2.6, off), edge * 0.8), 0.0, 1.0) * m_Strength;
    float radius = blur * m_MaxBlur;

    if (radius > 0.35) {
        vec3 sum = rgb;
        float weight = 1.0;
        for (int i = 0; i < TAPS; i++) {
            vec2 uv = texCoord + tap(i) * radius * px;
            vec3 c = getColor(m_Texture, uv).rgb;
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
        vec3 n = getColor(m_Texture, texCoord + vec2(px.x, 0.0)).rgb
               + getColor(m_Texture, texCoord - vec2(px.x, 0.0)).rgb
               + getColor(m_Texture, texCoord + vec2(0.0, px.y)).rgb
               + getColor(m_Texture, texCoord - vec2(0.0, px.y)).rgb;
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

    gl_FragColor = vec4(clamp(rgb, 0.0, 1.0), base.a);
}
