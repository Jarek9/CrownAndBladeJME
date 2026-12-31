#import "Common/ShaderLib/GLSLCompat.glsllib"

// Carpentry: bridges and causeways, real solids standing in the world.

uniform mat4 g_ViewProjectionMatrix;
#ifdef TURNING
uniform mat4 g_WorldMatrix;
#endif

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
    vec4 at = vec4(inPosition, 1.0);
#ifdef TURNING
    // The grain and the stains go round with the wood: only the light does not.
    worldPos += g_WorldMatrix[3].xyz;
    normal = mat3(g_WorldMatrix) * inNormal;
    at = g_WorldMatrix * at;
#endif
    grain = inTexCoord;
    look = inColor;
    gl_Position = g_ViewProjectionMatrix * at;
}
