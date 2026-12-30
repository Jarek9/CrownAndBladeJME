#import "Common/ShaderLib/GLSLCompat.glsllib"
#import "Shaders/Clouds.glsllib"

// Rings and foam. A ring is a short train of waves near the rim of the quad:
// the face of each that is turned to the sun shines, the other is dark, which
// is what makes a line on the water read as a wave. Foam is a patch of froth
// that breaks into holes as it ages.

varying vec2 corner;
varying float seed;
varying float age;
varying vec3 look;

// Where the sun stands over the flat water, as x and z of the world.
const vec2 SUN = vec2(-0.29, 0.96);

void main() {
    float r = length(corner);
    if (r >= 1.0 && look.y < 1.5) {
        discard;
    }
    float gone = (1.0 - age) * (1.0 - age * age);
    vec3 rgb;
    float a;
    if (look.y > 1.5) {
        // The wake of a boat or of a man wading, which goes along with him:
        // two feathered arms running back from the bow, low waves across
        // between them, and churned water in the middle.
        float u = (1.0 - corner.x) * 0.5, v = abs(corner.y);
        float arm = 0.05 + 0.78 * u;
        float on = exp(-pow((v - arm) * (9.0 - 4.5 * u), 2.0));
        float feather = cos((v * 0.75 - u) * (15.0 + look.z * 5.0));
        float inside = 1.0 - smoothstep(arm - 0.12, arm + 0.02, v);
        float wave = feather * on + cos(u * (12.0 + look.z * 5.0) + v * v * 2.5) * inside * 0.38;
        float fade = smoothstep(0.0, 0.05, u) * (1.0 - smoothstep(0.35, 1.0, u)) * smoothstep(1.0, 0.85, v);
        float churn = cfbm(vec2(u * look.z * 2.4 + age, corner.y * 5.0 + seed * 31.0));
        float froth = smoothstep(0.42, 0.72, churn + 0.30 * (1.0 - smoothstep(0.02, 0.10 + 0.16 * u, v)) - 0.35 * u) * inside;
        float crest = smoothstep(0.45, 0.95, feather) * on * smoothstep(0.35, 0.65, cnoise(vec2(u * 17.0 + age * 2.0, corner.y * 13.0)));
        float white = max(froth * 0.85, crest * (1.0 - u) * 0.9);
        rgb = wave > 0.0 ? vec3(0.78, 0.90, 0.96) : vec3(0.02, 0.07, 0.11);
        a = abs(wave) * (wave > 0.0 ? 0.42 : 0.30);
        rgb = mix(rgb, vec3(0.88, 0.94, 0.96), white);
        a = max(a, white * 0.80) * fade * look.x;
    } else if (look.y < 0.5) {
        // Waves of about a third of a unit, never more than four to a ring.
        float waves = clamp(look.z * 2.6, 1.5, 4.0);
        float train = smoothstep(0.25, 0.80, r) * (1.0 - smoothstep(0.86, 1.0, r));
        // The rim is not a compass circle.
        float wobble = (cnoise(corner * 2.3 + seed * 37.0) - 0.5) * 0.16;
        float slope = cos((r + wobble) * waves * 6.2832);
        float lit = slope * dot(corner / max(r, 0.001), SUN);
        a = abs(lit) * train * gone * look.x;
        rgb = lit > 0.0 ? vec3(0.86, 0.95, 1.0) : vec3(0.02, 0.07, 0.11);
        a *= lit > 0.0 ? 0.75 : 0.5;
    } else {
        float n = cfbm(corner * (1.6 + look.z) + seed * 53.0);
        float froth = smoothstep(0.30 + 0.45 * age, 0.62 + 0.38 * age, n + 0.35 * (1.0 - r));
        a = froth * smoothstep(1.0, 0.55, r) * gone * look.x;
        rgb = vec3(0.84, 0.91, 0.94);
    }
    if (a <= 0.004) {
        discard;
    }
    gl_FragColor = vec4(rgb, a);
}
