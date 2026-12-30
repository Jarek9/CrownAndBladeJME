#import "Common/ShaderLib/GLSLCompat.glsllib"
#import "Shaders/Clouds.glsllib"

// Bits knocked loose in a fight, each kind with its own outline: a torn
// splinter with its grain, a clod with crumbs, a round drop with the light
// in it, a straw.

varying vec2 corner;
// Whole part: 0 splinter, 1 clod, 2 drop, 3 straw, 4 the shadow under any of them; the rest is its own number.
varying float seed;
// How far its face is turned to the light, 0..1.
varying float age;
varying vec4 look;

void main() {
    float kind = floor(seed), own = fract(seed);
    vec2 p = corner;
    float a;
    vec3 rgb = look.rgb;
    if (kind < 0.5) {
        // Broken across: both ends run out in points of uneven length.
        float ends = 0.60 + 0.38 * cnoise(vec2(p.y * 3.5 + own * 40.0, sign(p.x) * 3.0 + own * 17.0));
        a = smoothstep(0.0, 0.10, ends - abs(p.x)) * smoothstep(1.0, 0.75, abs(p.y));
        float grain = cnoise(vec2(p.x * 1.6 + own * 9.0, p.y * 6.0 + own * 30.0));
        // Pale where it is torn, weathered on its old face.
        rgb *= (0.78 + 0.45 * grain) * mix(1.0, 1.35, smoothstep(0.25, 0.75, abs(p.x) / ends));
    } else if (kind < 1.5) {
        float r = length(p) + (cnoise(p * 2.0 + own * 50.0) - 0.5) * 0.55;
        a = smoothstep(0.85, 0.68, r);
        rgb *= 0.72 + 0.45 * cnoise(p * 4.5 + own * 20.0) + 0.28 * (p.y - p.x * 0.6);
    } else if (kind < 2.5) {
        float r = length(p);
        a = smoothstep(0.95, 0.75, r);
        rgb *= 0.80 + 0.35 * r;
        rgb += vec3(0.75) * smoothstep(0.34, 0.12, length(p - vec2(-0.30, 0.34)));
    } else if (kind < 3.5) {
        a = smoothstep(1.0, 0.92, abs(p.x)) * smoothstep(1.0, 0.6, abs(p.y));
        rgb *= 0.85 + 0.25 * p.y;
    } else {
        a = smoothstep(1.0, 0.25, length(p));
    }
    rgb *= kind > 3.5 ? 1.0 : 0.72 + 0.50 * age;
    a *= look.a;
    if (a < 0.02) {
        discard;
    }
    gl_FragColor = vec4(rgb, a);
}
