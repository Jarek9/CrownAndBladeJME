#import "Common/ShaderLib/GLSLCompat.glsllib"

// A puff of smoke: one camera-facing quad. Where it is, how big and how
// thick comes from the CPU; its billows are worked out per pixel.

uniform mat4 g_ViewProjectionMatrix;

attribute vec3 inPosition;
// xy: corner of the quad (-1..1, y up); z: seed; w: age 0..1
attribute vec4 inTexCoord;
// x: grey; y: firelight from below 0..1; z: thickness; w: 0 smoke .. 1 dust
attribute vec4 inColor;

varying vec2 corner;
varying float seed;
varying float age;
varying vec4 look;

void main() {
    corner = inTexCoord.xy;
    seed = inTexCoord.z;
    age = inTexCoord.w;
    look = inColor;
    gl_Position = g_ViewProjectionMatrix * vec4(inPosition, 1.0);
}
