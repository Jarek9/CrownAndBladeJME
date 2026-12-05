#import "Common/ShaderLib/GLSLCompat.glsllib"

uniform mat4 g_WorldViewProjectionMatrix;

attribute vec3 inPosition;
attribute vec2 inTexCoord;
attribute vec4 inColor;

varying vec2 texCoord;
varying vec4 teamColour;
varying vec3 worldPos;

#ifdef SWAY
// Plants: x is how high the corner stands above the foot, y a phase of the
// plant's own.
attribute vec2 inTexCoord2;
uniform float m_Time;
uniform float m_Wind;
#endif

void main() {
    texCoord = inTexCoord;
    teamColour = inColor;
    vec3 p = inPosition;
#ifdef SWAY
    // The wind bends the top of every plant along the screen, in gusts that
    // roll across the land, and each plant at its own pace.
    float h = inTexCoord2.x;
    float ph = inTexCoord2.y * 6.2832;
    float gust = 0.55 + 0.45 * sin(m_Time * 0.6 - (p.x + p.z) * 0.045);
    float bend = (sin(m_Time * (1.3 + 0.4 * inTexCoord2.y) + ph) * 0.6 + 0.4 * gust) * gust;
    float amount = m_Wind * 0.06 * pow(h, 1.4);
    p.x += 0.7071 * bend * amount;
    p.z -= 0.7071 * bend * amount;
#endif
    worldPos = p;
    gl_Position = g_WorldViewProjectionMatrix * vec4(p, 1.0);
}
