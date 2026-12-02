#import "Common/ShaderLib/GLSLCompat.glsllib"

// Ground colour comes from the painted texture. Its alpha marks water: one on
// land, falling toward zero with depth. Wherever there is water the surface
// is animated here - a slow swell, glints where wave crests meet the sun, and
// a breathing line of foam along the shore.

uniform sampler2D m_ColorMap;
uniform float m_Time;
#ifdef HAS_COLOR
uniform vec4 m_Color;
#endif

varying vec2 texCoord;
varying vec3 worldPos;

void main() {
    vec4 c = texture2D(m_ColorMap, texCoord);
    vec3 rgb = c.rgb;
    float water = 1.0 - c.a;
    if (water > 0.004) {
        vec2 p = worldPos.xz;
        float t = m_Time;
        float w = sin(p.x * 0.55 + t * 1.10)
                + sin(p.y * 0.70 - t * 0.90)
                + sin((p.x + p.y) * 0.38 + t * 0.70)
                + 0.6 * sin((p.x - p.y) * 1.30 - t * 1.70)
                + 0.4 * sin(p.x * 2.10 + p.y * 1.30 + t * 2.30);
        rgb += vec3(0.030, 0.045, 0.060) * w * min(1.0, water * 1.6);
        float glint = smoothstep(2.55, 3.15, w);
        rgb += vec3(0.55, 0.60, 0.62) * glint * min(1.0, water * 2.0);
        float shore = smoothstep(0.55, 0.78, c.a);
        float breathe = 0.5 + 0.5 * sin(t * 1.6 + (p.x + p.y) * 0.9);
        rgb = mix(rgb, vec3(0.88, 0.92, 0.94), shore * breathe * 0.35);
    }
#ifdef HAS_COLOR
    rgb *= m_Color.rgb;
#endif
    gl_FragColor = vec4(rgb, 1.0);
}
