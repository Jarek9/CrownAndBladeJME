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
// plant's own, and ten more for corn, which is all stalk and bends like it.
attribute vec2 inTexCoord2;
uniform float m_Time;
uniform float m_Wind;
uniform vec2 m_Gusts;
uniform float m_Across;
// Must be Parting.MOST long.
uniform vec4 m_Press[24];
uniform int m_PressCount;
// x: height over the foot; y: the plant's phase; z: the gust over it.
varying vec3 leafy;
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
    bool corn = inTexCoord2.y > 5.0;
    float own = corn ? inTexCoord2.y - 10.0 : inTexCoord2.y;
    float ph = own * 6.2832;
    float gust = gustAt(p.xz, m_Gusts);
    leafy = vec3(h, own, gust);
    float shake = sin(m_Time * (1.3 + 0.4 * own) + ph) * 0.55
                + sin(m_Time * (3.1 + 0.9 * own) + ph * 2.0) * 0.18 * gust;
    float amount = m_Wind * 0.06 * pow(h, 1.4);
    if (corn) {
        // Neighbours bend together: waves run over the field with the wind.
        float run = dot(p.xz - m_Gusts * 0.55, vec2(0.92, -0.39));
        shake = sin(run * 0.95 + own * 1.1) * 0.75 + sin(run * 2.3 + p.z * 0.6 + own * 2.0) * 0.30;
        amount = (0.05 + 0.24 * m_Wind) * h;
    }
    float bend = m_Across * (0.15 + 0.95 * gust) + shake * (0.40 + 0.60 * gust);
    p.x += 0.7071 * bend * amount;
    p.z -= 0.7071 * bend * amount;
    if (corn) {
        // Bent over it is lower.
        p.y -= abs(bend) * amount * 0.35;
    }
    if (m_PressCount > 0 && h > 0.05 && h < 2.4) {
        // Pushed aside, and a little down, by whoever goes through it. The
        // foot of the plant, from this corner of its picture.
        vec2 foot = p.xz + vec2(0.4461 * h - 0.33);
        float aside = 0.0, down = 0.0;
        for (int i = 0; i < 24; i++) {
            if (i >= m_PressCount) {
                break;
            }
            vec2 d = foot - m_Press[i].xy;
            float far = length(d);
            float k = (1.0 - smoothstep(0.35, 1.45, far)) * m_Press[i].z;
            float way = dot(d, vec2(0.7071, -0.7071)) / max(far, 0.25);
            aside += way * k;
            down = max(down, k);
        }
        aside = clamp(aside, -1.0, 1.0) * h * (corn ? 0.55 : 0.22);
        down *= h * (corn ? 0.34 : 0.10);
        p += vec3(0.7071, 0.0, -0.7071) * aside - vec3(-0.4461, 0.7759, -0.4461) * down;
    }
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
