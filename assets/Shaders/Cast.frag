#import "Common/ShaderLib/GLSLCompat.glsllib"

// How far off a thing is from the sun, which the depth buffer keeps by
// itself. Only what is cut out of a strip has to be cut out here too.

#ifdef FADE
uniform vec2 m_Fade;
#endif

varying vec4 grain;

void main() {
#ifdef FADE
    if (m_Fade.x < 0.5) {
        discard;
    }
#endif
    float kind = floor(grain.z + 0.001), u = grain.x, side = abs(grain.y);
    if (kind > 14.5 && kind < 15.5) {
        float wide = pow(max(0.0, sin(3.1416 * pow(clamp(u, 0.0, 1.0), 0.72))), 0.7);
        if (side > max(wide, 0.10 * step(u, 0.3))) {
            discard;
        }
    } else if (kind > 8.5 && kind < 9.5) {
        if (side > 0.09 && side > 0.80 * pow(max(0.0, 1.0 - u), 0.62)) {
            discard;
        }
    } else if (kind > 6.5 && kind < 7.5) {
        vec2 q = abs(fract(vec2(u + grain.y, u - grain.y) * 9.0) - 0.5);
        if (max(q.x, q.y) < 0.38) {
            discard;
        }
    }
    gl_FragColor = vec4(1.0);
}
