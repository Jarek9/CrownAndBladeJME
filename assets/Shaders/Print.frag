#import "Common/ShaderLib/GLSLCompat.glsllib"
#import "Shaders/Clouds.glsllib"

// A hollow trodden in snow, mud or sand. It is laid over the ground by
// multiplying, one half leaving it as it is, so it takes the hour, the
// clouds and the mist from what is under it. The wall nearer the sun is in
// shadow, the far one catches the light, a rim is squeezed up round it, and
// the bottom is a little blue in snow and holds water in mud.

uniform float m_Snow;
uniform float m_Wet;

varying vec2 corner;
// x: 0 boot, 1 horse's hoof, 2 paw, 3 rut, 4 cloven hoof; y: how much is left of it; z: length to width; w: 1 left -1 right
varying vec4 shape;
// Nought in snow; in earth how soft that was.
varying float earth;
varying vec2 way;
varying vec3 worldPos;

// Toward the sun over level ground, as x and z of the world.
const vec2 SUN = vec2(-0.29, 0.96);

float oval(vec2 p, vec2 at, vec2 size) {
    return 1.0 - smoothstep(0.66, 1.0, length((p - at) / size));
}

// How deep it is pressed here, 0..1; p.x along the way, both -1..1 at the edge of the quad.
float depth(vec2 p) {
    if (shape.x > 3.5) {
        // Two toes side by side, pointed in front.
        vec2 q = vec2(p.x, abs(p.y) - 0.40);
        q.y *= 1.0 + 0.55 * smoothstep(0.0, 0.9, p.x);
        return oval(q, vec2(0.0), vec2(0.92, 0.36));
    }
    if (shape.x > 2.5) {
        // Crumbled edges, and the marks of the nails in the tyre.
        float along = dot(worldPos.xz, way);
        float crumb = (cnoise(vec2(along * 5.0, shape.w * 3.0 + p.y * 2.0)) - 0.5) * 0.45;
        float d = 1.0 - smoothstep(0.32, 0.74, abs(p.y) + crumb * abs(p.y));
        return d * (0.86 + 0.14 * smoothstep(0.55, 0.9, sin(along * 21.0)));
    }
    if (shape.x > 1.5) {
        // A pad, four toes before it, and their claws.
        float pad = max(oval(p, vec2(-0.38, 0.0), vec2(0.46, 0.60)), oval(vec2(p.x, abs(p.y)), vec2(-0.52, 0.28), vec2(0.34, 0.34)));
        vec2 q = vec2(p.x, abs(p.y));
        float toes = max(oval(q, vec2(0.44, 0.23), vec2(0.34, 0.20)), oval(q, vec2(0.14, 0.64), vec2(0.32, 0.20)));
        float claws = max(oval(q, vec2(0.86, 0.24), vec2(0.13, 0.07)), oval(q, vec2(0.52, 0.72), vec2(0.13, 0.07)));
        return max(max(pad, toes), claws * 0.8);
    }
    if (shape.x > 0.5) {
        // A shoe, open behind, and the frog inside it.
        float r = length(p * vec2(0.98, 1.06));
        float open = smoothstep(0.20, 0.62, -p.x) * (1.0 - smoothstep(0.22, 0.42, abs(p.y)));
        float shoe = smoothstep(0.42, 0.56, r) * (1.0 - smoothstep(0.80, 0.95, r)) * (1.0 - open);
        float frog = (1.0 - smoothstep(0.02, 0.12, abs(p.y) - 0.20 * (0.35 - p.x))) * step(-0.75, p.x) * smoothstep(0.35, 0.15, p.x);
        float sole = (1.0 - smoothstep(0.55, 0.85, r)) * 0.45;
        return max(max(shoe, frog * 0.75), sole);
    }
    // A soft shoe: heel, waist and ball, curved to the inner side.
    float x = p.x, y = p.y * shape.w - 0.16 * smoothstep(-0.3, 0.7, x) + 0.05;
    float wide = mix(0.50, 0.36, smoothstep(-0.55, -0.15, x));
    wide = mix(wide, 0.70, smoothstep(-0.15, 0.35, x));
    float ends = sqrt(max(0.0, 1.0 - pow(abs(x) / 0.97, 5.0)));
    float in0 = smoothstep(0.0, 0.20, wide * ends - abs(y));
    // The weight is on the heel and the ball of the foot.
    float weight = 0.62 + 0.38 * max(1.0 - smoothstep(0.15, 0.40, abs(x + 0.66)), 1.0 - smoothstep(0.20, 0.55, abs(x - 0.38)));
    return in0 * weight;
}

void main() {
    // The ground's own snow lies like this (Terrain.frag); where there is none, no print in snow.
    vec2 g = worldPos.xz;
    float drift = 0.5 + 0.25 * sin(g.x * 0.13 + sin(g.y * 0.11) * 2.0)
                      + 0.25 * sin(g.y * 0.17 + sin(g.x * 0.09) * 1.7);
    float cover = smoothstep(0.25, 0.60, m_Snow * (0.55 + 0.7 * drift));
    bool soil = earth > 0.05;
    float a = (soil ? (1.0 - cover) * min(1.0, earth + 0.1) : cover) * shape.y;
    if (a <= 0.01) {
        discard;
    }
    float here = depth(corner);
    vec2 sun = vec2(dot(SUN, way), dot(SUN, vec2(-way.y, way.x)) * shape.z);
    float slope = depth(corner + sun * 0.13) - depth(corner - sun * 0.13);
    // What was under the foot has gone up round it.
    float rim = max(0.0, depth(corner * 0.80) - here) * (shape.x > 2.5 && shape.x < 3.5 ? 0.5 : 1.0);
    // Falling away from the sun's side: dark; the wall that faces it: bright.
    float light = 1.0 - 0.32 * here - 0.42 * slope + 0.16 * rim;
    vec3 tone;
    if (soil) {
        tone = vec3(light) * mix(vec3(1.0), vec3(0.98, 0.93, 0.86), here);
        // Water gathers in it, with the sky in the water.
        float pool = smoothstep(0.70, 0.95, here) * smoothstep(0.35, 0.80, m_Wet);
        tone = mix(tone, vec3(1.10, 1.22, 1.36), pool * 0.55);
    } else {
        tone = vec3(light) * mix(vec3(1.0), vec3(0.93, 0.97, 1.05), here);
    }
    gl_FragColor = vec4(clamp(mix(vec3(1.0), tone, a) * 0.5, 0.0, 1.0), 1.0);
}
