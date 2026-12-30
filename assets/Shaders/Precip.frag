#import "Common/ShaderLib/GLSLCompat.glsllib"
#import "Shaders/Clouds.glsllib"

uniform float m_Alpha;
uniform float m_Time;
uniform vec4 m_Color;

varying vec2 corner;
varying float fade;
varying float own;

#ifdef SNOW
// A flake of snow as one sees it held up: six arms with their barbs.
float crystal(vec2 p) {
    float r = length(p), a = atan(p.y, p.x);
    a = abs(mod(a + 0.5236, 1.0472) - 0.5236);
    vec2 q = r * vec2(cos(a), sin(a));
    float line = 0.055;
    float arm = smoothstep(line * 2.2, line * 0.6, q.y) * step(q.x, 0.95);
    float at = 0.40 + 0.18 * fract(own * 7.0);
    // Barbs leave the arm at sixty degrees.
    float barb = min(abs((q.x - at) * 0.866 - q.y * 0.5), abs((q.x - at - 0.24) * 0.866 - q.y * 0.5));
    arm = max(arm, smoothstep(line * 1.9, line * 0.5, barb) * step(q.y, 0.24 - 0.10 * q.x) * step(at, q.x + 0.02));
    float plate = smoothstep(0.24, 0.16, q.x);
    return max(arm, plate) * smoothstep(1.0, 0.92, r);
}
#endif

void main() {
#ifdef SNOW
    float soft = 1.0 - smoothstep(0.35, 1.0, length(corner));
    float a = soft;
    // As many pixels as it takes to see one: far off all are soft dots.
    float near = 1.0 - smoothstep(0.09, 0.24, fwidth(corner.x));
    if (near > 0.0) {
        // Turning over as it falls.
        float spin = own * 60.0 + m_Time * (own - 0.5) * 2.2;
        float c = cos(spin), s = sin(spin);
        vec2 p = vec2(c * corner.x - s * corner.y, s * corner.x + c * corner.y);
        p.y /= 0.45 + 0.55 * abs(sin(own * 31.0 + m_Time * (0.6 + own)));
        float shape;
        if (fract(own * 13.0) < 0.45) {
            shape = crystal(p * 1.05);
        } else {
            // Several stuck together, down like a tuft of wool.
            float n = cnoise(p * 3.1 + own * 50.0) * 0.65 + cnoise(p * 7.3 + own * 20.0) * 0.35;
            shape = smoothstep(0.30, 0.62, n + 0.62 * (1.0 - length(p)) - 0.10);
            shape *= smoothstep(1.0, 0.7, length(p));
        }
        a = mix(soft, max(shape, soft * 0.30), near);
    }
    a *= m_Alpha * fade;
    if (a < 0.01) {
        discard;
    }
    gl_FragColor = vec4(m_Color.rgb, a);
#else
    // Bright along the middle of the streak, fading to the tail.
    float across = 1.0 - abs(corner.x);
    float a = across * smoothstep(-1.0, 0.2, corner.y) * (1.0 - smoothstep(0.6, 1.0, corner.y));
    float near = 1.0 - smoothstep(0.35, 0.90, fwidth(corner.x));
    // The drop itself at the head of it, holding the sky; the tail breaks up into beads.
    float head = smoothstep(0.30, 0.62, corner.y) * smoothstep(0.92, 0.70, corner.y) * across * across;
    float beads = 0.78 + 0.22 * sin(corner.y * 23.0 + own * 80.0);
    a *= mix(1.0, beads, near);
    a += head * 0.9 * near;
    a *= m_Alpha * fade;
    if (a < 0.01) {
        discard;
    }
    gl_FragColor = vec4(mix(m_Color.rgb, vec3(1.0), head * 0.8 * near), min(a, 0.9));
#endif
}
