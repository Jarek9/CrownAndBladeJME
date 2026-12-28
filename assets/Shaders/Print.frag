#import "Common/ShaderLib/GLSLCompat.glsllib"

// A hollow trodden in the snow. It is laid over the ground by multiplying,
// one half leaving it as it is, so it takes the hour, the clouds and the
// mist from what is under it. The wall nearer the sun is in shadow, the far
// one catches the light, and the bottom is a little blue.

uniform float m_Snow;

varying vec2 corner;
// x: 0 boot, 1 hoof, 2 paw, 3 rut; y: how much is left of it; z: length to width
varying vec3 shape;
varying vec2 way;
varying vec3 worldPos;

// Toward the sun over level ground, as x and z of the world.
const vec2 SUN = vec2(-0.29, 0.96);

// How deep it is pressed here, 0..1; p.x along the way, both -1..1 at the edge of the quad.
float depth(vec2 p) {
    if (shape.x > 2.5) {
        return 1.0 - smoothstep(0.35, 0.85, abs(p.y));
    }
    if (shape.x > 1.5) {
        // A pad and the toes before it.
        float pad = length((p - vec2(-0.25, 0.0)) * vec2(1.6, 1.4));
        float toes = length((vec2(p.x, abs(p.y)) - vec2(0.45, 0.38)) * vec2(2.6, 2.8));
        return 1.0 - smoothstep(0.55, 1.0, min(pad, toes));
    }
    if (shape.x > 0.5) {
        // A round hoof, open behind.
        float r = length(p);
        return (1.0 - smoothstep(0.55, 0.92, r)) * (1.0 - 0.6 * smoothstep(0.1, 0.6, -p.x) * (1.0 - smoothstep(0.0, 0.3, abs(p.y))));
    }
    // The sole, and the heel a little apart from it.
    float sole = length((p - vec2(0.28, 0.0)) * vec2(1.55, 1.25));
    float heel = length((p - vec2(-0.58, 0.0)) * vec2(2.7, 1.7));
    return max(1.0 - smoothstep(0.60, 1.0, sole), (1.0 - smoothstep(0.60, 1.0, heel)) * 0.9);
}

void main() {
    // The ground's own snow lies like this (Terrain.frag); where there is none, no print.
    vec2 g = worldPos.xz;
    float drift = 0.5 + 0.25 * sin(g.x * 0.13 + sin(g.y * 0.11) * 2.0)
                      + 0.25 * sin(g.y * 0.17 + sin(g.x * 0.09) * 1.7);
    float cover = smoothstep(0.25, 0.60, m_Snow * (0.55 + 0.7 * drift));
    float a = cover * shape.y;
    float here = depth(corner);
    vec2 sun = vec2(dot(SUN, way), dot(SUN, vec2(-way.y, way.x)) * shape.z);
    float slope = depth(corner + sun * 0.16) - depth(corner - sun * 0.16);
    // Falling away from the sun's side: dark; the wall that faces it: bright.
    float light = 1.0 - 0.32 * here - 0.40 * slope;
    vec3 tone = vec3(light) * mix(vec3(1.0), vec3(0.93, 0.97, 1.05), here);
    if (a <= 0.01) {
        discard;
    }
    gl_FragColor = vec4(mix(vec3(1.0), tone, a) * 0.5, 1.0);
}
