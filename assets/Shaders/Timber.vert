#import "Common/ShaderLib/GLSLCompat.glsllib"

// Carpentry: bridges and causeways, real solids standing in the world.

uniform mat4 g_ViewProjectionMatrix;
#ifdef TURNING
uniform mat4 g_WorldMatrix;
#endif

attribute vec3 inPosition;
attribute vec3 inNormal;
// See render.Carpentry: along the grain, across it, what it is, height over the water.
attribute vec4 inTexCoord;
attribute vec4 inColor;

varying vec3 worldPos;
varying vec3 normal;
varying vec4 grain;
varying vec4 look;
// Where in the world it is, turned and bent and all.
varying vec3 standing;

#ifdef SWAY
// Corn and the like, as in Sprite.vert: what bends carries 20 and its height over its foot.
uniform float m_Time;
uniform float m_Wind;
uniform vec2 m_Gusts;
uniform float m_Across;
// Must be Parting.MOST long.
uniform vec4 m_Press[40];
uniform int m_PressCount;
#import "Shaders/Clouds.glsllib"

vec3 bent(vec3 p, float h, float own) {
    float gust = gustAt(p.xz, m_Gusts);
    // Neighbours bend together: waves run over the field with the wind.
    float run = dot(p.xz - m_Gusts * 0.55, vec2(0.92, -0.39));
    float shake = sin(run * 0.95 + own * 1.1) * 0.75 + sin(run * 2.3 + p.z * 0.6 + own * 2.0) * 0.30
            + 0.22 * sin(m_Time * (2.2 + 1.3 * own) + own * 40.0);
    // Its foot stays, its head goes farthest.
    float amount = (0.04 + 0.19 * m_Wind) * h * clamp(h, 0.0, 1.3);
    float bend = m_Across * (0.15 + 0.95 * gust) + shake * (0.40 + 0.60 * gust);
    p += vec3(0.7071, 0.0, -0.7071) * bend * amount;
    p.y -= abs(bend) * amount * 0.35;
    if (m_PressCount > 0 && h > 0.05) {
        // Pushed aside, and down, by whoever goes through it.
        vec2 aside = vec2(0.0);
        float down = 0.0;
        for (int i = 0; i < 40; i++) {
            if (i >= m_PressCount) {
                break;
            }
            vec2 d = p.xz - m_Press[i].xy;
            float far = length(d), k = (1.0 - smoothstep(0.30, 1.15, far)) * m_Press[i].z;
            aside += d / max(far, 0.25) * k;
            down = max(down, k);
        }
        p.xz += aside / max(1.0, length(aside)) * h * 0.45;
        p.y -= down * h * 0.38;
    }
    return p;
}
#endif

void main() {
    worldPos = inPosition;
    normal = inNormal;
    vec4 at = vec4(inPosition, 1.0);
#ifdef TURNING
    // The grain and the stains go round with the wood: only the light does not.
    worldPos += g_WorldMatrix[3].xyz;
    normal = mat3(g_WorldMatrix) * inNormal;
    at = g_WorldMatrix * at;
#ifdef HULL
    at.xyz += normalize(normal) * 0.075 - vec3(0.5487, 0.6310, 0.5487) * 0.45;
#endif
#endif
    grain = inTexCoord;
#ifdef SWAY
    // Patches lie turned this way and that: what is mottled over them must not be.
    worldPos = at.xyz;
    if (inTexCoord.w > 15.0) {
        at.xyz = bent(at.xyz, inTexCoord.w - 20.0, fract(inTexCoord.z + 0.01));
        grain.w = 9.0;
    }
#endif
    look = inColor;
    standing = at.xyz;
    gl_Position = g_ViewProjectionMatrix * at;
#if defined(GHOST) || defined(NOTHING)
    // Throws no shadow.
    gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
#endif
}
