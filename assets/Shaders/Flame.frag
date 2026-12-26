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

// An ember: a white-hot point in a soft halo, cooling through orange to red.
vec4 ember() {
    vec2 q = uv * 2.0 - 1.0;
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
        gl_FragColor = ember();
        return;
    }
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
    // The torn edge, and gaps opening higher up.
    float body = edge + (m - 0.5) * 0.16 * uv.y - (1.0 - n) * 0.22 * uv.y * uv.y;
    float a = smoothstep(0.0, 0.07, body);
    if (a <= 0.0) {
        discard;
    }
    // How hot this point is: hottest low and in the middle.
    float core = clamp(body / max(width, 0.001), 0.0, 1.0) * (1.0 - uv.y * 0.85);
    core = clamp(core * (0.85 + heat * 0.5) + (n - 0.5) * 0.25, 0.0, 1.0);
    vec3 red = vec3(0.75, 0.12, 0.02);
    vec3 orange = vec3(1.0, 0.45, 0.06);
    vec3 yellow = vec3(1.0, 0.82, 0.32);
    vec3 white = vec3(1.0, 0.96, 0.82);
    vec3 c = mix(red, orange, smoothstep(0.05, 0.35, core));
    c = mix(c, yellow, smoothstep(0.35, 0.7, core));
    c = mix(c, white, smoothstep(0.75, 1.0, core));
    // The tip thins to nothing rather than ending at a line.
    a *= 1.0 - smoothstep(0.65, 1.0, uv.y);
    a *= 0.55 + 0.45 * heat;
    // Premultiplied: the red edges cover what is behind them, the white
    // core covers it less and adds to it, so the root of the fire glows
    // even over a bright thatch.
    gl_FragColor = vec4(m_Blaze * c * a * (1.0 + 3.2 * core * core), a * (1.0 - 0.45 * core));
}
