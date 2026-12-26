#import "Common/ShaderLib/GLSLCompat.glsllib"

// Baked sprite: colour map with coverage alpha, and an aux map holding the
// faction-colour weight (luminance) and the ground shadow (alpha). The
// faction colour arrives per instance in the vertex colour; its alpha fades
// the whole figure, for corpses and the dying.

uniform sampler2D m_ColorMap;
uniform sampler2D m_AuxMap;
#ifdef HAS_TINT
uniform vec4 m_Tint;
#endif
uniform float m_Time;
uniform float m_Clouds;
uniform vec2 m_Texel;
uniform float m_Mist;
uniform vec2 m_Air;
uniform float m_Snow;

varying vec2 texCoord;
varying vec4 teamColour;
varying vec3 worldPos;
uniform vec4 m_Sun;
uniform float m_Blaze;
#ifndef SHADOW_PASS
varying vec4 firelight;
#endif

#import "Shaders/Clouds.glsllib"

// The atlas is minified two or three times at the usual zoom, and plain
// trilinear filtering then picks a mip level so soft that a man's contour
// and face wash out. Leaning toward the finer level keeps the baked detail;
// the frames were rendered supersampled, so they do not shimmer for it.
#define SHARPEN_BIAS -0.65

void main() {
    vec4 aux = texture2D(m_AuxMap, texCoord, SHARPEN_BIAS);
#ifdef AUX_PAIR
    // Packed, the two masks come as red and green.
    aux = aux.rrrg;
#endif
    // Alpha carries three things: 0..1 fades the figure, the part past one
    // is a hit flash, and three or more asks for a rim round it.
    float a = teamColour.a;
    float rim = 0.0;
    if (a >= 2.5) {
        rim = 1.0;
        a -= 3.0;
    }
#ifdef SHADOW_PASS
    float s = aux.a * min(1.0, a) * m_Sun.z;
    if (s < 0.01) {
        discard;
    }
    gl_FragColor = vec4(0.0, 0.0, 0.0, s);
#else
    vec4 c = texture2D(m_ColorMap, texCoord, SHARPEN_BIAS);
    // Cut-out rather than blended, so sprites need no sorting against the
    // rest of the scene. Fading is a screen-door dither for the same reason.
    float dither = fract(sin(dot(floor(gl_FragCoord.xy), vec2(12.9898, 78.233))) * 43758.5453);
    if (c.a < 0.5 && rim > 0.0) {
        // Just outside the figure: a bright rim where any neighbour is solid.
        vec2 d = m_Texel * 1.6;
        float n = max(max(texture2D(m_ColorMap, texCoord + vec2(d.x, 0.0)).a,
                          texture2D(m_ColorMap, texCoord - vec2(d.x, 0.0)).a),
                      max(texture2D(m_ColorMap, texCoord + vec2(0.0, d.y)).a,
                          texture2D(m_ColorMap, texCoord - vec2(0.0, d.y)).a));
        n = max(n, max(max(texture2D(m_ColorMap, texCoord + d).a, texture2D(m_ColorMap, texCoord - d).a),
                       max(texture2D(m_ColorMap, texCoord + vec2(d.x, -d.y)).a,
                           texture2D(m_ColorMap, texCoord + vec2(-d.x, d.y)).a)));
        if (n >= 0.5) {
            gl_FragColor = vec4(1.0, 0.93, 0.60, 1.0);
            return;
        }
    }
    if (c.a < 0.5 || a < dither) {
        discard;
    }
#ifdef SWAY
    // A plant wears nobody's colours: its vertex colour is its own shade,
    // from its vigour and from the hill it may stand in the shadow of.
    vec3 rgb = c.rgb * teamColour.rgb;
    float gathers = aux.r;
#else
    // A red below zero: a thing that gathers snow, not one in a faction's
    // colours (Sprites.SCENERY).
    bool scenery = teamColour.r < -0.5;
    float gathers = scenery ? aux.r : 0.0;
    vec3 rgb = scenery ? c.rgb : c.rgb + aux.r * teamColour.rgb;
#endif
    if (m_Snow > 0.0 && gathers > 0.0) {
        // It settles on ledges and ridges first and creeps down the slopes
        // as winter goes on, and thaws the other way about; not at the same
        // hour all over the land.
        float fallen = m_Snow * 0.98 + (cnoise(worldPos.xz * 0.11) - 0.5) * 0.30 * (1.0 - m_Snow);
        float cover = smoothstep(1.0 - fallen, 1.22 - fallen, gathers);
        float lum = dot(rgb, vec3(0.299, 0.587, 0.114));
        rgb = mix(rgb, vec3(0.90, 0.94, 1.0) * clamp(0.60 + lum * 1.3, 0.62, 1.0), cover * 0.96);
    }
    // Alpha past one is a hit: the figure blinks pale for a moment.
    float hit = max(0.0, a - 1.0);
    rgb = mix(rgb, vec3(1.0, 0.96, 0.90), hit * 0.6);
#ifdef HAS_TINT
    rgb *= m_Tint.rgb;
#endif
    rgb *= cloudShade(worldPos, m_Air, m_Clouds);
    if (firelight.w > 0.004) {
        // Firelight: what faces it takes its colour, and whatever edge of
        // the figure is turned to the fire shines.
        vec2 dir = firelight.xy / max(length(firelight.xy), 0.0001);
        // Never thinner than a pixel of the screen, nor past the sprite's margin.
        vec2 wide = clamp(fwidth(texCoord) * 1.3, m_Texel * 3.0, m_Texel * 6.0);
        float edge = 1.0 - texture2D(m_ColorMap, texCoord + dir * wide).a;
        vec3 warm = vec3(1.0, 0.42, 0.11);
        rgb += rgb * warm * firelight.z * 5.0 * m_Blaze;
        rgb += warm * edge * min(1.0, length(firelight.xy) * 1.6) * 0.55 * m_Blaze;
    }
    rgb = mist(rgb, worldPos, m_Air, m_Mist);
    gl_FragColor = vec4(grade(rgb), 1.0);
#endif
}
