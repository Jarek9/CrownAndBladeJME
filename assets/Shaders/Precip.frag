#import "Common/ShaderLib/GLSLCompat.glsllib"

uniform float m_Alpha;
uniform vec4 m_Color;

varying vec2 corner;
varying float fade;

void main() {
#ifdef SNOW
    // A soft round flake.
    float a = 1.0 - smoothstep(0.35, 1.0, length(corner));
#else
    // Bright along the middle of the streak, fading to the tail.
    float a = (1.0 - abs(corner.x)) * smoothstep(-1.0, 0.2, corner.y) * (1.0 - smoothstep(0.6, 1.0, corner.y));
#endif
    a *= m_Alpha * fade;
    if (a < 0.01) {
        discard;
    }
    gl_FragColor = vec4(m_Color.rgb, a);
}
