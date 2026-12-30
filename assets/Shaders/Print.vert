#import "Common/ShaderLib/GLSLCompat.glsllib"

// One print in snow, mud or sand: a flat quad on the ground.

uniform mat4 g_ViewProjectionMatrix;
uniform float m_Fill;
uniform float m_Worn;
uniform float m_Newest;
uniform float m_Most;

attribute vec3 inPosition;
// xy: corner of the quad (-1..1), x along the way walked; z: its kind, and a quarter
// more for a left foot, and ten for each tenth it is pressed into bare earth; w: snow fallen,
// or earth worn, when it was made
attribute vec4 inTexCoord;
// xy: the way walked; z: its number; w: how much longer than wide
attribute vec4 inColor;

varying vec2 corner;
varying vec4 shape;
varying float earth;
varying vec2 way;
varying vec3 worldPos;

void main() {
    corner = inTexCoord.xy;
    way = inColor.xy;
    worldPos = inPosition;
    earth = floor((inTexCoord.z + 0.1) / 10.0) / 10.0;
    float kind = inTexCoord.z - earth * 100.0;
    // Filled by what has blown or fallen in since, and gone before its place is wanted.
    float left = 1.0 - smoothstep(0.35, 1.0, (earth > 0.05 ? m_Worn : m_Fill) - inTexCoord.w);
    left *= smoothstep(0.0, 0.12, 1.0 - (m_Newest - inColor.z) / m_Most);
    shape = vec4(floor(kind + 0.1), left, inColor.w, fract(kind + 0.1) > 0.2 ? 1.0 : -1.0);
    gl_Position = g_ViewProjectionMatrix * vec4(inPosition, 1.0);
}
