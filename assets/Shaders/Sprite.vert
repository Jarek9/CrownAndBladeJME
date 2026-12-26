#import "Common/ShaderLib/GLSLCompat.glsllib"

uniform mat4 g_WorldViewProjectionMatrix;

attribute vec3 inPosition;
attribute vec2 inTexCoord;
attribute vec4 inColor;

varying vec2 texCoord;
varying vec4 teamColour;
varying vec3 worldPos;

#ifdef SHADOW_PASS
// From the anchor: across and up the screen; half the depth of what the
// thing stands on; and how far its painted shadow reaches beyond that.
attribute vec4 inTexCoord3;
uniform vec4 m_Sun;

// The shadow is a picture lying on the ground, painted for one height of the
// sun. For another it is drawn out along the way it falls and turned about
// the anchor. A house keeps the ground it stands on: only what reaches past
// its walls grows, and it turns the less for being broad.
vec2 fallen(vec4 s) {
    const float TILT = 0.631;
    vec2 g = vec2(s.x, s.y / TILT);
    vec2 along = vec2(0.900, 0.436), aside = vec2(-0.436, 0.900);
    float whole = 2.0 * s.z + s.w;
    float longer = (2.0 * s.z + s.w * m_Sun.x) / whole;
    float a = m_Sun.y * s.w / whole;
    mat2 turn = mat2(cos(a), sin(a), -sin(a), cos(a));
    g = turn * (along * ((dot(g, along) + s.z) * longer - s.z) + aside * dot(g, aside));
    return vec2(g.x, g.y * TILT);
}
#else
// Must be Glow.LIGHTS long.
uniform vec4 m_Fires[8];
uniform int m_FireCount;
// xy: which way on the screen the fires lie, by weight; z: light falling on
// the side that is seen; w: light in all.
varying vec4 firelight;
#endif

#ifdef SWAY
// Plants: x is how high the corner stands above the foot, y a phase of the
// plant's own.
attribute vec2 inTexCoord2;
uniform float m_Time;
uniform float m_Wind;
uniform vec2 m_Gusts;
uniform float m_Across;
#import "Shaders/Clouds.glsllib"
#endif

void main() {
    texCoord = inTexCoord;
    teamColour = inColor;
    vec3 p = inPosition;
#ifdef SWAY
    // The wind leans the top of every plant over the way it blows, farther
    // as a gust goes by, and each one shakes in it at its own pace.
    float h = inTexCoord2.x;
    float ph = inTexCoord2.y * 6.2832;
    float gust = gustAt(p.xz, m_Gusts);
    float shake = sin(m_Time * (1.3 + 0.4 * inTexCoord2.y) + ph) * 0.55
                + sin(m_Time * (3.1 + 0.9 * inTexCoord2.y) + ph * 2.0) * 0.18 * gust;
    float bend = m_Across * (0.15 + 0.95 * gust) + shake * (0.40 + 0.60 * gust);
    float amount = m_Wind * 0.06 * pow(h, 1.4);
    p.x += 0.7071 * bend * amount;
    p.z -= 0.7071 * bend * amount;
#endif
#ifdef SHADOW_PASS
    vec2 moved = fallen(inTexCoord3) - inTexCoord3.xy;
    p += vec3(0.7071, 0.0, -0.7071) * moved.x + vec3(-0.4461, 0.7759, -0.4461) * moved.y;
    // Behind the body that casts it, which hides what falls beneath it.
    p -= vec3(0.5487, 0.6310, 0.5487) * 0.12;
#endif
    worldPos = p;
#ifndef SHADOW_PASS
    // A sprite is flat and has no surface to light, but what it shows is
    // known: the side toward the camera. A fire in front of a man lights
    // that side, one behind him only his edges (Sprite.frag).
    firelight = vec4(0.0);
    for (int i = 0; i < 8; i++) {
        if (i >= m_FireCount) {
            break;
        }
        vec3 d = m_Fires[i].xyz - p;
        float reach = floor(m_Fires[i].w) * 0.125;
        float len = length(d);
        float k = max(0.0, 1.0 - len / max(reach, 0.01));
        k *= k * fract(m_Fires[i].w);
        d /= max(len, 0.5);
        float front = 0.45 + 0.55 * dot(d, vec3(0.5487, 0.6310, 0.5487));
        firelight += k * vec4(dot(d, vec3(0.7071, 0.0, -0.7071)),
                              dot(d, vec3(-0.4461, 0.7759, -0.4461)), max(0.0, front), 1.0);
    }
#endif
    gl_Position = g_WorldViewProjectionMatrix * vec4(p, 1.0);
}
