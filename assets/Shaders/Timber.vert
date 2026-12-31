#import "Common/ShaderLib/GLSLCompat.glsllib"

// Carpentry: bridges and causeways, real solids standing in the world.

uniform mat4 g_ViewProjectionMatrix;

attribute vec3 inPosition;
attribute vec3 inNormal;
// See render.Carpentry: along the grain, across it, what it is, height over the water.
attribute vec4 inTexCoord;
attribute vec4 inColor;

varying vec3 worldPos;
varying vec3 normal;
varying vec4 grain;
varying vec4 look;

void main() {
    worldPos = inPosition;
    normal = inNormal;
    grain = inTexCoord;
    look = inColor;
    gl_Position = g_ViewProjectionMatrix * vec4(inPosition, 1.0);
}
