#import "Common/ShaderLib/GLSLCompat.glsllib"

// A disturbance on the water: one flat quad lying on the surface.

uniform mat4 g_ViewProjectionMatrix;

attribute vec3 inPosition;
// xy: corner of the quad (-1..1); z: seed; w: age 0..1
attribute vec4 inTexCoord;
// x: strength; y: 0 rings .. 1 foam; z: half the quad's width in the world
attribute vec4 inColor;

varying vec2 corner;
varying float seed;
varying float age;
varying vec3 look;

void main() {
    corner = inTexCoord.xy;
    seed = inTexCoord.z;
    age = inTexCoord.w;
    look = inColor.xyz;
    gl_Position = g_ViewProjectionMatrix * vec4(inPosition, 1.0);
}
