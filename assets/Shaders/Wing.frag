#import "Common/ShaderLib/GLSLCompat.glsllib"

// The small life of the meadows and the water, each with its own outline.

varying vec2 corner;
// Whole part: 0 a butterfly's wings on one side, 1 its body, 2 the four wings
// of a dragonfly, 3 its body, 4 a shadow, 5 a bee, 6 a water strider, 7 the
// ring it leaves, 8 a piece of a slide, 9 one wing of a bat; the rest is the creature's own number.
varying float seed;
// How far a wing is turned to the light; how old a ring is.
varying float age;
varying vec4 look;

float oval(vec2 p, vec2 at, vec2 rad, float lean) {
    float c = cos(lean), s = sin(lean);
    vec2 d = p - at;
    d = vec2(d.x * c + d.y * s, d.y * c - d.x * s) / rad;
    return length(d);
}

void main() {
    float kind = floor(seed), own = fract(seed);
    vec2 p = corner;
    vec3 rgb = look.rgb;
    float a = 0.0;
    if (kind < 0.5) {
        // From the body, x = 0, to the tip; the fore wing before the hind one.
        vec2 q = vec2(p.x * 0.5 + 0.5, p.y);
        float fore = oval(q, vec2(0.50, 0.36), vec2(0.58, 0.40), 0.62);
        float hind = oval(q, vec2(0.36, -0.42), vec2(0.42, 0.44), -0.35);
        float r = min(fore, hind);
        a = 1.0 - smoothstep(0.90, 1.0, r);
        // A dark hem, darkest at the tip of the fore wing; pale specks in it.
        float hem = smoothstep(0.66, 0.84, r) * (own < 0.35 ? 0.35 : 0.85);
        float tip = smoothstep(0.62, 0.86, q.x + q.y * 0.35) * (own < 0.70 ? 0.9 : 0.4);
        vec3 dark = vec3(0.045, 0.030, 0.025);
        rgb = mix(rgb, dark, max(hem, tip * step(fore, hind)));
        rgb = mix(rgb, vec3(0.75), 0.8 * (1.0 - smoothstep(0.035, 0.075, abs(length(q - vec2(0.76, 0.52)) - 0.02))) * step(0.35, own));
        if (own > 0.70) {
            // The eyes of a peacock.
            float e = min(length(q - vec2(0.62, 0.46)), length(q - vec2(0.44, -0.46)));
            rgb = mix(rgb, vec3(0.62, 0.50, 0.12), 1.0 - smoothstep(0.17, 0.21, e));
            rgb = mix(rgb, vec3(0.05, 0.08, 0.30), 1.0 - smoothstep(0.10, 0.14, e));
        } else if (own < 0.35) {
            // One plain spot on a white or a yellow wing.
            rgb = mix(rgb, dark, 0.75 * (1.0 - smoothstep(0.05, 0.09, length(q - vec2(0.50, 0.30)))));
        }
        rgb *= 0.55 + 0.65 * age;
    } else if (kind < 1.5) {
        a = 1.0 - smoothstep(0.6, 1.0, length(vec2(p.x, p.y * (p.y > 0.0 ? 1.0 : 0.96))));
    } else if (kind < 2.5) {
        // Too quick to be seen: four panes of light with a vein along the front.
        float w = 0.0;
        for (int i = 0; i < 2; i++) {
            float y0 = i == 0 ? 0.30 : -0.22, sweep = i == 0 ? 0.10 : -0.16;
            float d = (p.y - y0 - sweep * abs(p.x)) / (0.17 + 0.07 * sin(abs(p.x) * 3.0));
            w = max(w, (1.0 - smoothstep(0.75, 1.0, abs(d))) * (0.55 + 0.45 * smoothstep(0.5, 0.95, d)));
        }
        w *= (1.0 - smoothstep(0.90, 1.0, abs(p.x))) * smoothstep(0.02, 0.12, abs(p.x));
        a = 0.62 * w;
        rgb = mix(vec3(0.62, 0.70, 0.74), vec3(0.95), age * 0.7);
        rgb = mix(rgb, vec3(0.03), 0.8 * step(0.80, abs(p.x)) * step(abs(p.x), 0.88) * step(0.0, p.y));
    } else if (kind < 3.5) {
        // Head and thorax forward, the long tail behind in rings.
        float wide = p.y > 0.55 ? 0.95 * sqrt(max(0.0, 1.0 - pow((p.y - 0.72) / 0.28, 2.0))) : 0.34 + 0.10 * smoothstep(-0.7, -0.95, p.y);
        a = (1.0 - smoothstep(wide * 0.8, wide, abs(p.x))) * smoothstep(-1.0, -0.96, p.y);
        rgb *= 0.70 + 0.50 * (1.0 - abs(p.x)) - 0.35 * step(0.75, fract(p.y * 4.5)) * step(p.y, 0.5);
    } else if (kind < 4.5) {
        a = smoothstep(1.0, 0.2, length(p));
    } else if (kind < 5.5) {
        float body = length(p * vec2(1.7, 1.15) - vec2(0.0, -0.10));
        float wing = min(length((p - vec2(0.48, 0.38)) * vec2(1.9, 2.6)), length((p - vec2(-0.48, 0.38)) * vec2(1.9, 2.6)));
        a = max(1.0 - smoothstep(0.85, 1.0, body), 0.40 * (1.0 - smoothstep(0.7, 1.0, wing)));
        rgb = body < 1.0 ? mix(rgb, vec3(0.03, 0.02, 0.015), step(0.5, fract(p.y * 2.2 + 0.1))) : vec3(0.80);
    } else if (kind < 6.5) {
        // A narrow body on four long bowed legs.
        vec2 q = abs(p);
        float leg = abs(q.y - 0.16 - 0.72 * pow(q.x, 1.5));
        a = max((1.0 - smoothstep(0.05, 0.11, leg)) * step(q.x, 0.95), 1.0 - smoothstep(0.10, 0.16, length(vec2(q.x, max(0.0, q.y - 0.42)))));
    } else if (kind > 8.5) {
        // From the body, x = 0, to the tip: arched before, scalloped between the fingers behind.
        float q = p.x * 0.5 + 0.5;
        float front = 0.30 + 0.75 * q * (1.0 - q) * 1.6 - 0.55 * q * q;
        float hind = -0.62 + 0.42 * q + 0.24 * abs(sin(q * 9.42));
        float wing = min(front - p.y, p.y - hind);
        float body = 1.0 - length(vec2(q * 6.5, (p.y - 0.08) * 1.25));
        a = max(smoothstep(0.0, 0.10, wing) * smoothstep(1.0, 0.94, q), smoothstep(0.0, 0.15, body));
        // The fingers show through the skin.
        rgb *= body > 0.0 ? 0.70 : 0.85 + 0.55 * age - 0.35 * smoothstep(0.90, 1.0, abs(cos(q * 9.42)));
    } else if (kind > 7.5) {
        // Snow trodden and slid to ice: grey-blue, streaked the way they slide, a gleam down the middle.
        float along = own + p.y * 0.5 / age;
        float round = length(vec2(p.x, max(0.0, abs(along - 0.5) - 0.44) * 16.0));
        float streak = fract(sin(floor(p.x * 9.0) * 12.99) * 43758.5);
        a = 1.0 - smoothstep(0.72, 1.0, round + 0.10 * streak);
        rgb *= 0.86 + 0.26 * streak;
        rgb += vec3(0.30) * (1.0 - smoothstep(0.0, 0.16, abs(p.x + 0.22 + 0.04 * sin(along * 21.0))));
    } else {
        float r = length(p), at = 0.15 + 0.78 * age;
        a = (1.0 - smoothstep(0.04, 0.12, abs(r - at))) * (1.0 - age) * (1.0 - age);
    }
    a *= look.a;
    if (a < 0.02) {
        discard;
    }
    gl_FragColor = vec4(rgb, a);
}
