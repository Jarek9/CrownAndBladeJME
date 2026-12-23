#import "Common/ShaderLib/GLSLCompat.glsllib"

// A tongue of fire: one camera-facing quad, built on the CPU each frame
// from where its fire is. Everything that moves inside it - the flicker,
// the licks, the colour - is worked out per pixel from the time.

uniform mat4 g_ViewProjectionMatrix;

attribute vec3 inPosition;
// xy: corner of the quad (0..1, y up); z: seed; w: heat 0..1
attribute vec4 inTexCoord;

varying vec2 uv;
varying float seed;
varying float heat;

void main() {
    uv = inTexCoord.xy;
    seed = inTexCoord.z;
    heat = inTexCoord.w;
    gl_Position = g_ViewProjectionMatrix * vec4(inPosition, 1.0);
}
