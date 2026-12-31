#import "Common/ShaderLib/GLSLCompat.glsllib"
#import "Shaders/Clouds.glsllib"

// A small thing drawn once when the region is loaded, cut out of its
// picture; or, with SHADE, the shadow it throws.

uniform sampler2D m_ColorMap;

varying vec2 corner;
varying float seed;
varying float age;
varying vec4 look;

void main() {
    vec4 c = texture2D(m_ColorMap, corner);
#ifdef SHADE
    float s = c.a * look.a;
    if (s < 0.01) {
        discard;
    }
    gl_FragColor = vec4(0.0, 0.0, 0.0, s);
#else
    if (c.a < 0.5) {
        discard;
    }
    gl_FragColor = vec4(grade(c.rgb * look.rgb), 1.0);
#endif
}
