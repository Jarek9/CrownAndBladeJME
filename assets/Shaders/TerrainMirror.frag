#import "Common/ShaderLib/GLSLCompat.glsllib"

// The land as it is seen in the water: its colour will do, for only the
// banks and the slopes behind them ever show. See render.Reflections.

uniform sampler2D m_ColorMap;
uniform float m_Snow;
#ifdef HAS_COLOR
uniform vec4 m_Color;
#endif

varying vec2 texCoord;
varying vec3 worldPos;

void main() {
    vec4 c = texture2D(m_ColorMap, texCoord);
    if (c.a < 0.90) {
        // Water does not show in water.
        discard;
    }
    vec3 rgb = mix(c.rgb, vec3(0.80, 0.86, 0.95), m_Snow * 0.85) * 0.85;
#ifdef HAS_COLOR
    rgb *= m_Color.rgb;
#endif
    gl_FragColor = vec4(rgb, worldPos.y);
}
