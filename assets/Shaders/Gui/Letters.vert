#import "Common/ShaderLib/GLSLCompat.glsllib"

uniform mat4 g_WorldViewProjectionMatrix;
uniform vec2 g_Resolution;

attribute vec3 inPosition;
attribute vec2 inTexCoord;
attribute vec4 inColor;

varying vec2 texCoord;
varying vec4 ink;

void main() {
    texCoord = inTexCoord;
    ink = inColor;
    vec4 at = g_WorldViewProjectionMatrix * vec4(inPosition, 1.0);
    // The nearest corner of a pixel; a hair under a half goes down, so that
    // the two ends of a letter never part company over a rounding.
    vec2 pixel = (at.xy / at.w * 0.5 + 0.5) * g_Resolution;
    pixel = floor(pixel + 0.498);
    at.xy = (pixel / g_Resolution * 2.0 - 1.0) * at.w;
    gl_Position = at;
}
