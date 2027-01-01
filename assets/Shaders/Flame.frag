#import "Common/ShaderLib/GLSLCompat.glsllib"
#import "Shaders/Clouds.glsllib"

// Fire drawn instead of painted. A teardrop of flame whose edge is torn by
// noise rising through it, so the tongue licks and splits as it burns;
// white-yellow at the root, orange through the body, a red, thinning tip.
// Drawn premultiplied: the cooler body covers what is behind it, the hot
// core partly adds to it, so it reads over a sunlit roof as well as at night.

uniform float m_Time;
uniform float m_Blaze;

varying vec2 uv;
varying float seed;
varying float heat;
varying float high;

// What is drawn; in the water only the thick of it, with how high it is.
vec4 shown(vec4 c) {
#ifdef MIRROR
    if (max(c.r, c.a) < 0.30) {
        discard;
    }
    return vec4(c.rgb, high);
#else
    return c;
#endif
}

// A spark struck from steel: a needle of light, white at its head and drawn
// out to orange behind it.
vec4 spark() {
    float x = abs(uv.x * 2.0 - 1.0), y = uv.y;
    float thin = 0.10 + 0.34 * y * y;
    float core = smoothstep(thin, thin * 0.35, x) * smoothstep(0.0, 0.55, y) * smoothstep(1.0, 0.90, y);
    float halo = (1.0 - x) * (1.0 - x) * smoothstep(0.1, 0.8, y) * smoothstep(1.0, 0.75, y);
    vec3 hot = mix(vec3(1.0, 0.36, 0.06), vec3(1.0, 0.93, 0.74), clamp(heat * 1.1 * (0.35 + 0.65 * y), 0.0, 1.0));
    float glow = smoothstep(0.0, 0.25, heat);
    return vec4(m_Blaze * hot * (core * 4.2 + halo * 0.35) * glow, core * 0.5 * glow);
}

// Where the blades met: a star, there for a blink.
vec4 flash() {
    vec2 q = uv * 2.0 - 1.0;
    float d = length(q), turn = fract(-seed) * 6.2832;
    float a = atan(q.y, q.x) + turn;
    float rays = pow(abs(cos(a * 2.5)), 18.0) + 0.5 * pow(abs(sin(a * 3.5 + 1.0)), 26.0);
    float v = max(0.0, 1.0 - d);
    float lit = v * v * v * 1.4 + rays * v * v * 0.9;
    return vec4(m_Blaze * vec3(1.0, 0.90, 0.68) * lit * heat * 2.6, min(1.0, lit) * 0.35 * heat);
}

// A stretch of lightning: a white thread in a violet glow. All added light.
vec4 bolt() {
    float x = abs(uv.x * 2.0 - 1.0);
    float core = smoothstep(0.24, 0.10, x), halo = (1.0 - x) * (1.0 - x);
    return vec4(m_Blaze * heat * (vec3(1.0, 0.98, 1.0) * core * 2.4 + vec3(0.42, 0.46, 1.0) * halo * 0.55), 0.0);
}

// Ash: a grey flake turning over as it sinks, its edge still alight at first.
vec4 ash() {
    vec2 q = uv * 2.0 - 1.0;
    float own = fract(-seed), spin = m_Time * (1.5 + own * 3.0) + own * 40.0;
    float c = cos(spin * 0.6), s = sin(spin * 0.6);
    q = vec2(c * q.x - s * q.y, s * q.x + c * q.y);
    q.y /= 0.25 + 0.75 * abs(sin(spin));
    float d = length(q) + (cnoise(q * 2.2 + own * 31.0) - 0.5) * 0.7;
    float a = smoothstep(0.72, 0.55, d) * min(1.0, heat * 2.5);
    float rim = smoothstep(0.35, 0.65, d) * smoothstep(0.62, 1.0, heat);
    return vec4((vec3(0.10, 0.095, 0.09) + vec3(1.6, 0.42, 0.06) * rim * m_Blaze) * a, a * 0.9);
}

// An ember: a white-hot point in a soft halo, cooling through orange to red.
vec4 ember() {
    vec2 q = uv * 2.0 - 1.0;
    // Its tail is thinner than its head.
    q.x *= 1.0 + 0.55 * max(0.0, -q.y);
    float d = length(q);
    float core = smoothstep(0.42, 0.05, d);
    float halo = max(0.0, 1.0 - d);
    halo *= halo;
    vec3 hot = mix(vec3(1.0, 0.22, 0.04), vec3(1.0, 0.80, 0.40), smoothstep(0.15, 0.8, heat));
    float glow = smoothstep(0.0, 0.35, heat);
    // Mostly added light; the core covers a little, to show over bright ground.
    return vec4(m_Blaze * hot * (core * 3.5 + halo * 0.45) * glow, core * 0.55 * glow);
}

void main() {
    if (seed < 0.0) {
        // What kind of quad this is: see Flames.
        gl_FragColor = shown(seed > -1.5 ? ember() : seed > -2.5 ? spark() : seed > -4.0 ? flash() : seed > -6.5 ? ash() : bolt());
        return;
    }
    // Finer threads where there are pixels enough to show them.
    float near = 1.0 - smoothstep(0.02, 0.07, fwidth(uv.y));
    float t = m_Time * 1.6 + seed * 17.0;
    vec2 p = vec2(uv.x - 0.5, uv.y);
    // Noise climbing through the flame, faster than the flame itself:
    // the licks rise and break off at the top.
    float n = cfbm(vec2(p.x * 3.2 + seed * 5.0, p.y * 2.6 - t * 1.9));
    float m = cnoise(vec2(p.x * 7.0 - seed * 3.0, p.y * 5.0 - t * 3.1));
    // The tongue sways as a whole, more at the tip than the root.
    p.x += (n - 0.5) * 0.30 * uv.y + sin(t * 1.7) * 0.05 * uv.y * uv.y;
    // Teardrop: wide and round at the root, narrowing to a point.
    float width = 0.42 * pow(max(0.0, 1.0 - uv.y), 0.55) * smoothstep(0.0, 0.16, uv.y + 0.04);
    float edge = width - abs(p.x);
    // Threads of burning gas: ridges of a noise drawn out upwards, bent by
    // the eddies they climb in. They fray the edge, and run bright inside.
    vec2 q = vec2(p.x * 8.0 + (n - 0.5) * 3.0 * uv.y + seed * 11.0, p.y * 3.0 - t * 2.5);
    float thread = 1.0 - abs(cnoise(q) * 2.0 - 1.0);
    if (near > 0.0) {
        float fine = 1.0 - abs(cnoise(q * vec2(2.3, 1.9) + 7.3) * 2.0 - 1.0);
        thread = mix(thread, thread * 0.62 + fine * 0.38, near);
    }
    // The torn edge, and gaps opening higher up.
    float body = edge + (m - 0.5) * 0.16 * uv.y - (1.0 - n) * 0.22 * uv.y * uv.y
               + (thread - 0.58) * 0.20 * smoothstep(0.08, 0.65, uv.y);
    float a = smoothstep(0.0, mix(0.07, 0.045, near), body);
    // Licks that have broken off and burn out above the tongue.
    float loose = (thread * 0.55 + n * 0.45) - 0.60 - abs(p.x) * 0.95 - abs(uv.y - 0.68) * 0.55;
    a = max(a, smoothstep(0.0, 0.05, loose) * 0.85);
    if (a <= 0.0) {
        discard;
    }
    // How hot this point is: hottest low and in the middle.
    float core = clamp(body / max(width, 0.001), 0.0, 1.0) * (1.0 - uv.y * 0.85);
    core = clamp(core * (0.85 + heat * 0.5) + (n - 0.5) * 0.25 + (thread - 0.5) * 0.30, 0.0, 1.0);
    vec3 red = vec3(0.75, 0.12, 0.02);
    vec3 orange = vec3(1.0, 0.45, 0.06);
    vec3 yellow = vec3(1.0, 0.82, 0.32);
    vec3 white = vec3(1.0, 0.96, 0.82);
    vec3 c = mix(red, orange, smoothstep(0.05, 0.35, core));
    c = mix(c, yellow, smoothstep(0.35, 0.7, core));
    c = mix(c, white, smoothstep(0.75, 1.0, core));
    // Low down the gas has hardly caught: thinner there, with blue in it.
    float root = 1.0 - smoothstep(0.02, 0.17, uv.y);
    c = mix(c, vec3(0.30, 0.34, 0.95), root * 0.32 * smoothstep(0.02, 0.10, edge));
    a *= 1.0 - 0.38 * root;
    // The tip thins to nothing rather than ending at a line.
    a *= 1.0 - smoothstep(0.72, 1.0, uv.y);
    a *= 0.55 + 0.45 * heat;
    // Premultiplied: the red edges cover what is behind them, the white
    // core covers it less and adds to it, so the root of the fire glows
    // even over a bright thatch.
    gl_FragColor = shown(vec4(m_Blaze * c * a * (1.0 + 3.2 * core * core), a * (1.0 - 0.45 * core)));
}
