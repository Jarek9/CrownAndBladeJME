#import "Common/ShaderLib/GLSLCompat.glsllib"

// Baked sprite: colour map with coverage alpha, and a mask, read as red: the
// weight of the faction colour or, in the shadow pass, the shadow. The
// faction colour arrives per instance in the vertex colour; its alpha fades
// the whole figure, for corpses and the dying.

#ifndef SHADOW_PASS
uniform sampler2D m_ColorMap;
#endif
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
#ifdef SWAY
uniform float m_Wind;
varying vec3 leafy;
#endif

#import "Shaders/Clouds.glsllib"

// The atlas is minified two or three times at the usual zoom, and plain
// trilinear filtering then picks a mip level so soft that a man's contour
// and face wash out. Leaning toward the finer level keeps the baked detail;
// the frames were rendered supersampled, so they do not shimmer for it.
#define SHARPEN_BIAS -0.65

void main() {
    vec2 uv = texCoord;
#ifdef SWAY
#ifndef SHADOW_PASS
    // Inside a plant that bends as one, every bough moves by itself, and the
    // leaves on it tremble. The picture is read a texel or three aside, never
    // past the clear margin of its frame; far off it would not show.
    float fine = 1.0 - smoothstep(1.5, 3.0, length(fwidth(texCoord) / m_Texel));
    if (fine > 0.0) {
        vec2 q = texCoord / m_Texel / 64.0;
        float t = m_Time, high = smoothstep(0.12, 0.90, leafy.x);
        float stir = 0.35 + (0.9 + 1.5 * leafy.z) * m_Wind;
        vec2 bough = vec2(cnoise(q * 1.9 + vec2(t * 0.75, leafy.y * 37.0)), cnoise(q * 1.9 + vec2(leafy.y * 53.0 + 9.0, t * 0.62))) - 0.5;
        vec2 leaf = vec2(cnoise(q * 8.5 + vec2(t * 2.3, 3.0)), cnoise(q * 8.5 + vec2(11.0, -t * 2.6))) - 0.5;
        vec2 aside = (bough * vec2(4.6, 3.2) + leaf * 2.0) * stir * high * fine;
        uv += clamp(aside, vec2(-4.0), vec2(4.0)) * m_Texel;
    }
#endif
#endif
    vec4 aux = texture2D(m_AuxMap, uv, SHARPEN_BIAS);
    // Alpha carries three things: 0..1 fades the figure, the part past one
    // is a hit flash, and three or more asks for a rim round it.
    float a = teamColour.a;
    float rim = 0.0;
    if (a >= 2.5) {
        rim = 1.0;
        a -= 3.0;
    }
#ifdef SHADOW_PASS
    float s = aux.r * min(1.0, a) * m_Sun.z;
    if (s < 0.01) {
        discard;
    }
    gl_FragColor = vec4(0.0, 0.0, 0.0, s);
#else
    vec4 c = texture2D(m_ColorMap, uv, SHARPEN_BIAS);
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
    float lit = 0.0, coal = 0.0;
    if (scenery && teamColour.b > 1.5) {
        // Only a part of it is there: see FrameBatch.part. Green is how high
        // on the picture this is.
        vec2 q = vec2(dot(worldPos, vec3(0.7071, 0.0, -0.7071)), teamColour.g);
        float how = teamColour.b, amount = fract(how);
        if (how > 3.9 && how < 5.1) {
            // Going up: from the ground, a course here and there ahead of the rest.
            if (teamColour.g + (cnoise(vec2(q.x * 2.4, 3.0)) - 0.5) * 0.45 + (cnoise(q * 7.0) - 0.5) * 0.10 > amount * 7.6 - 2.2) {
                discard;
            }
        } else {
            // Fire eats it from the roof down, in patches with glowing rims.
            float left = cnoise(q * 1.15) * 0.60 + cnoise(q * 4.1 + 7.0) * 0.28 + cnoise(q * 13.0) * 0.12
                       + clamp(1.0 - (teamColour.g + 0.6) / 4.2, 0.0, 1.0) * 1.05 - amount * 2.05;
            if (left < 0.0) {
                discard;
            }
            coal = 1.0 - smoothstep(0.05, 0.42, left);
            if (how < 3.1) {
                lit = (1.0 - smoothstep(0.0, 0.075, left)) * (0.65 + 0.35 * sin(m_Time * 5.0 + q.x * 9.0 + q.y * 7.0));
            }
        }
    }
    vec3 rgb = scenery ? c.rgb : c.rgb + aux.r * teamColour.rgb;
    rgb = mix(rgb, vec3(0.060, 0.050, 0.045), coal * 0.88);
    gathers *= 1.0 - coal;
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
#ifndef SWAY
    rgb += vec3(2.0, 0.55, 0.08) * lit * m_Blaze;
#endif
    rgb = mist(rgb, worldPos, m_Air, m_Mist);
    gl_FragColor = vec4(grade(rgb), 1.0);
#endif
}
