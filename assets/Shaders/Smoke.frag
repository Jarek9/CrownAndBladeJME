#import "Common/ShaderLib/GLSLCompat.glsllib"
#import "Shaders/Clouds.glsllib"

// Smoke with billows in it. The puff is a ball whose rim noise eats into,
// more and more as it ages, so a column breaks up into rags instead of
// fading as a string of discs. The same noise read a little nearer the sun
// says which side of a billow is lit; over a fire the undersides glow.

uniform float m_Time;
uniform float m_Blaze;
uniform vec2 m_Sun;

varying vec2 corner;
varying float seed;
varying float age;
varying vec4 look;

vec2 place(vec2 p) {
    return p * (1.5 + age * 0.5) + vec2(seed * 41.0, seed * 17.0 - age * 1.1);
}

float billows(vec2 p) {
    return cfbm(place(p));
}

// The same with the small curls on it, where there are pixels to show them.
float curls(vec2 p, float near) {
    vec2 q = place(p);
    float n = cfbm(q);
    if (near > 0.0) {
        // Round heads with creases between, as smoke has; carried round by the big ones.
        vec2 w = q * 4.3 + (n - 0.5) * 3.2;
        float head = abs(cnoise(w) * 2.0 - 1.0);
        float small = abs(cnoise(w * 2.17 + 3.7) * 2.0 - 1.0);
        n += ((head - 0.44) * 0.20 + (small - 0.44) * 0.11) * near;
    }
    return n;
}

// A bank of mist: long wisps lying one over another, sliding slowly apart.
vec4 mistBank(float r) {
    vec2 p = vec2(corner.x * 2.2, corner.y * 3.4) + vec2(seed * 41.0, seed * 17.0);
    float t = m_Time * 0.035;
    float broad = cfbm(p * 0.8 + vec2(t, 0.0));
    vec2 w = vec2(p.x * 0.9 + broad * 1.4 - t * 1.7, p.y * 2.6 + broad * 1.8);
    float wisp = cnoise(w) * 0.6 + cnoise(w * 2.3 + vec2(t * 2.0, 5.0)) * 0.4;
    float body = 1.0 - r * r;
    float a = smoothstep(0.05, 0.85, body * (0.45 + 0.9 * broad) + (wisp - 0.5) * 0.55) * smoothstep(0.0, 0.35, 1.0 - r);
    // Its upper side has the light.
    float lit = 1.0 + 0.10 * corner.y + 0.16 * (wisp - 0.5);
    return vec4(vec3(look.x) * vec3(1.0, 1.0, 1.02) * lit, a * look.z);
}

void main() {
    float r = length(corner);
    if (r >= 1.0) {
        discard;
    }
    if (look.w < -0.5) {
        gl_FragColor = mistBank(r);
        return;
    }
    // Each puff rolls over slowly as it climbs, one way or the other.
    float roll = seed * 6.2832 + (fract(seed * 7.0) < 0.5 ? -1.4 : 1.4) * age;
    float c = cos(roll), s = sin(roll);
    mat2 turn = mat2(c, s, -s, c);
    vec2 p = turn * corner;
    float near = 1.0 - smoothstep(0.012, 0.05, fwidth(corner.x));
    float n = curls(p, near);
    // The ball, eaten into from the rim.
    float ball = 1.0 - r * r;
    float body = ball - (1.0 - n) * (0.55 + 0.45 * age);
    float a = smoothstep(0.0, mix(0.55, 0.42, near), body) * smoothstep(0.0, 0.25, 1.0 - r);
    a *= look.z;
    if (a <= 0.004) {
        discard;
    }
    // Thinner toward the sun than here: this side of the billow is lit.
    float lit = n - mix(billows(p + turn * m_Sun * 0.28), curls(p + turn * m_Sun * 0.13, near) * 1.6 - n * 0.6, near * 0.6);
    // And the puff as a whole is a ball, brighter on its sunny side.
    float side = dot(corner, m_Sun);
    float shade = 1.0 + 0.9 * lit + 0.16 * side;
    // Dust has the colour of what it was raised from: sandy, or grey off stones.
    vec3 hue = mix(vec3(1.0, 1.0, 0.98), mix(vec3(1.0, 0.88, 0.68), vec3(0.96, 0.95, 0.93), look.y), look.w);
    vec3 rgb = look.x * hue * clamp(shade, 0.50, 1.55);
    if (look.w > 0.5 && near > 0.0) {
        // Grit in it, falling out as it thins.
        float grit = smoothstep(0.80, 0.88, cnoise(corner * 21.0 + vec2(seed * 91.0, age * 9.0)));
        rgb *= 1.0 - 0.45 * grit * near;
        a = min(1.0, a * (1.0 + 1.1 * grit * near * (1.0 - age)));
    }
    // Firelight on the underside, breathing with the flames.
    float under = smoothstep(0.55, -0.75, corner.y) * look.y * (1.0 - look.w);
    float breath = 0.82 + 0.18 * sin(m_Time * 7.0 + seed * 19.0) * sin(m_Time * 4.3 + seed * 5.0);
    rgb += vec3(0.95, 0.40, 0.10) * under * breath * m_Blaze * (0.45 + 0.9 * n);
    gl_FragColor = vec4(min(rgb, vec3(max(1.0, m_Blaze))), a);
}
