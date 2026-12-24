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
    if (r >= 1.0) {
        discard;
    }
    float gone = (1.0 - age) * (1.0 - age * age);
    vec3 rgb;
    float a;
    if (look.y < 0.5) {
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
