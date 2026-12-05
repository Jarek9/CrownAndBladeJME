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
uniform float m_Mist;

varying vec2 texCoord;
varying vec4 teamColour;
varying vec3 worldPos;

#import "Shaders/Clouds.glsllib"

void main() {
    vec4 aux = texture2D(m_AuxMap, texCoord);
#ifdef SHADOW_PASS
    float s = aux.a * min(1.0, teamColour.a);
    if (s < 0.01) {
        discard;
    }
    gl_FragColor = vec4(0.0, 0.0, 0.0, s);
#else
    vec4 c = texture2D(m_ColorMap, texCoord);
    // Cut-out rather than blended, so sprites need no sorting against the
    // rest of the scene. Fading is a screen-door dither for the same reason.
    float dither = fract(sin(dot(floor(gl_FragCoord.xy), vec2(12.9898, 78.233))) * 43758.5453);
    if (c.a < 0.5 || teamColour.a < dither) {
        discard;
    }
    vec3 rgb = c.rgb + aux.r * teamColour.rgb;
    // Alpha past one is a hit: the figure blinks pale for a moment.
    float hit = max(0.0, teamColour.a - 1.0);
    rgb = mix(rgb, vec3(1.0, 0.96, 0.90), hit * 0.6);
#ifdef HAS_TINT
    rgb *= m_Tint.rgb;
#endif
    rgb *= cloudShade(worldPos, m_Time, m_Clouds);
    rgb = mist(rgb, worldPos, m_Time, m_Mist);
    gl_FragColor = vec4(grade(rgb), 1.0);
#endif
}
