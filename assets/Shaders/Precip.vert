#import "Common/ShaderLib/GLSLCompat.glsllib"

// Rain and snow, moved entirely on the card. Each particle is a quad that
// never changes on the CPU side: its position is three random numbers, and
// where it is now follows from them and the time - falling, drifting with
// the wind, wrapped round a box that follows the camera. The box is fixed
// in the world, not the screen, so drops do not slide when the view pans.
//
// Density is a threshold on a fourth random number: a drizzle draws a few
// in ten of the particles, a downpour all of them, and the mesh never has
// to be rebuilt as the weather turns.

uniform mat4 g_ViewProjectionMatrix;
uniform mat4 g_ViewMatrix;

uniform float m_Time;
uniform vec3 m_Focus;
uniform float m_Box;
uniform float m_Height;
uniform float m_Fall;
uniform vec2 m_Drift;
// How far they have been blown since the start.
uniform vec2 m_Moved;
uniform float m_Density;
uniform float m_Width;
uniform float m_Length;

attribute vec3 inPosition;
attribute vec4 inTexCoord;

varying vec2 corner;
varying float fade;
// A number of its own for each, 0..1.
varying float own;

void main() {
    corner = inTexCoord.xy;
    own = inTexCoord.w;
    if (inTexCoord.z > m_Density) {
        // Not falling in this weather: put it outside the view.
        gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
        fade = 0.0;
        return;
    }
    float t = m_Time;
    float span = m_Box * 2.0;
    float speed = m_Fall * (0.80 + 0.40 * inTexCoord.w);
    vec3 p;
    float drop = mod(inPosition.y * m_Height + speed * t, m_Height);
    p.y = m_Focus.y + m_Height * 0.55 - drop;
    vec2 base = m_Focus.xz - vec2(m_Box);
    vec2 moved = inPosition.xz * span + m_Moved * (0.85 + 0.30 * inTexCoord.w);
    p.xz = base + mod(moved - base, span);
    // It comes in sheets: thicker and thinner by turns as they sweep across.
    vec2 way = normalize(m_Drift + vec2(0.001, 0.0));
    float q = dot(p.xz, way), r = dot(p.xz, vec2(-way.y, way.x));
    float sheet = sin(q * 0.085 - t * 1.15 + 1.6 * sin(r * 0.047 + t * 0.13)) + 0.6 * sin(q * 0.19 + r * 0.05 - t * 1.9);
#ifdef SNOW
    // A flake wanders on its way down; each its own way.
    p.x += sin(t * 0.9 + inPosition.z * 40.0) * 1.3;
    p.z += cos(t * 0.7 + inPosition.x * 40.0) * 1.3;
#endif
    // Thin out near the edges of the box so its border never shows.
    vec2 off = abs(p.xz - m_Focus.xz) / m_Box;
    fade = 1.0 - smoothstep(0.75, 1.0, max(off.x, off.y));
#ifdef SNOW
    fade *= 0.86 + 0.14 * sheet;
#else
    fade *= 0.80 + 0.32 * sheet;
#endif

    vec3 right = vec3(g_ViewMatrix[0][0], g_ViewMatrix[1][0], g_ViewMatrix[2][0]);
#ifdef SNOW
    vec3 up = vec3(g_ViewMatrix[0][1], g_ViewMatrix[1][1], g_ViewMatrix[2][1]);
    // Nearer flakes, larger flakes: some variety in the size reads as depth.
    vec3 at = p + (right * corner.x + up * corner.y) * m_Width * (0.6 + 0.8 * inTexCoord.w);
#else
    // A streak along the way the drop is moving: motion blur, as the eye sees rain.
    vec3 along = normalize(vec3(m_Drift.x, -speed, m_Drift.y));
    float big = 0.65 + 0.70 * own * own;
    vec3 at = p + right * corner.x * m_Width * big + along * corner.y * m_Length * (0.7 + 0.5 * big);
#endif
    gl_Position = g_ViewProjectionMatrix * vec4(at, 1.0);
}
