#import "Common/ShaderLib/GLSLCompat.glsllib"

// A tongue of fire: one camera-facing quad, built on the CPU each frame
// from where its fire is. Everything that moves inside it - the flicker,
// the licks, the colour - is worked out per pixel from the time.

uniform mat4 g_ViewProjectionMatrix;

attribute vec3 inPosition;
// xy: corner of the quad (0..1, y up); z: seed; w: heat 0..1; of a tongue also its height and lift, see Flames
attribute vec4 inTexCoord;

varying vec2 uv;
varying float seed;
varying float heat;
varying float high;

void main() {
    uv = inTexCoord.xy;
    seed = inTexCoord.z;
    heat = inTexCoord.w;
    vec3 at = inPosition;
    if (seed >= 0.0) {
        // A tongue of flame: how tall it is and how far it was moved toward the eye ride along.
        float tall = floor(seed) / 16.0, lift = floor(heat) / 16.0;
        seed = fract(seed);
        heat = fract(heat);
#ifdef MIRROR
        // Made to face the eye; the water sees it from below, so here it stands upright where it burns.
        at -= vec3(0.5487, 0.6310, 0.5487) * lift;
        at += (vec3(0.0, 1.0, 0.0) - vec3(-0.44612, 0.77586, -0.44612)) * tall * inTexCoord.y;
#endif
    }
#ifdef MIRROR
    else {
        at.y = -2000.0;
    }
#endif
    high = at.y;
    gl_Position = g_ViewProjectionMatrix * vec4(at, 1.0);
}
