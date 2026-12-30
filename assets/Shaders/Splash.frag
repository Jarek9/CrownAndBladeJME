#import "Common/ShaderLib/GLSLCompat.glsllib"

// Where a raindrop has landed: a low crown of water thrown up and out in
// beads that fall back again, and a ring running out under it.

uniform vec4 m_Color;

varying vec2 corner;
varying float seed;
varying float age;
varying vec4 look;

float own(float n) {
    return fract(sin(n * 127.1 + seed * 311.7) * 43758.5453);
}

void main() {
    vec2 p = corner;
    // The foot of it lies a little above the lower edge.
    float foot = -0.62;
    float a = 0.0;
    for (int i = 0; i < 6; i++) {
        float n = float(i);
        float side = (n - 2.5) / 2.5 + (own(n) - 0.5) * 0.35;
        float up = 2.6 + 1.9 * own(n + 9.0);
        vec2 at = vec2(side * (0.10 + 0.78 * age), foot + up * age - 3.9 * age * age);
        float rad = 0.115 * (1.0 - 0.55 * age) * (0.7 + 0.6 * own(n + 4.0));
        a = max(a, smoothstep(rad, rad * 0.45, length(p - at)) * step(foot - 0.05, at.y));
    }
    // The sheet it rises from, gone at once.
    float wall = smoothstep(0.30, 0.0, abs(p.x) - 0.10 - 0.5 * age) * smoothstep(foot - 0.04, foot + 0.04, p.y)
               * smoothstep(foot + 0.75 * age * (1.0 - age) * 2.4 + 0.05, foot, p.y);
    a = max(a, wall * (1.0 - smoothstep(0.15, 0.5, age)) * 0.8);
    float r = length(vec2(p.x, (p.y - foot) * 1.6));
    a = max(a, (1.0 - smoothstep(0.03, 0.10, abs(r - 0.15 - 0.75 * age))) * 0.55 * (1.0 - age));
    a *= look.z * (1.0 - age * age);
    if (a < 0.02) {
        discard;
    }
    gl_FragColor = vec4(m_Color.rgb * look.x, a);
}
