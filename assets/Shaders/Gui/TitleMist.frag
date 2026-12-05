#import "Common/ShaderLib/GLSLCompat.glsllib"

// Valley mist on the title screen: soft banks lying low between the ranges
// and drifting slowly across, lit by the dusk. Thickest along the middle of
// the band, gone at its top and bottom so it has no edge.

uniform float m_Time;
uniform float m_Aspect;
uniform vec4 m_Tint;

varying vec2 texCoord;

#import "Shaders/Clouds.glsllib"

void main() {
    vec2 p = vec2(texCoord.x * m_Aspect, texCoord.y) * 3.2;
    float t = m_Time;
    float bank = cfbm(p * vec2(1.0, 2.6) + vec2(t * 0.025, 0.0)) * 0.65
               + cfbm(p * vec2(2.3, 5.0) - vec2(t * 0.040, 0.0) + 7.0) * 0.35;
    float band = smoothstep(0.0, 0.45, texCoord.y) * (1.0 - smoothstep(0.55, 1.0, texCoord.y));
    float a = smoothstep(0.38, 0.78, bank) * band * m_Tint.a;
    gl_FragColor = vec4(m_Tint.rgb, a);
}
