#import "Common/ShaderLib/GLSLCompat.glsllib"

// Ground colour comes from the painted texture. Its alpha marks water: one on
// land, falling toward zero with depth. Wherever there is water the surface
// is animated here - a slow swell, glints where wave crests meet the sun, and
// a breathing line of foam along the shore.

uniform sampler2D m_ColorMap;
uniform float m_Time;
uniform float m_Snow;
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
    if (m_Snow > 0.0) {
        // Winter: snow settles on land in drifts that grow with the season.
        // The painted texture already carries the hill shading, so its
        // brightness is kept and only the colour turns white.
        vec2 p = worldPos.xz;
        float drift = 0.5 + 0.25 * sin(p.x * 0.13 + sin(p.y * 0.11) * 2.0)
                          + 0.25 * sin(p.y * 0.17 + sin(p.x * 0.09) * 1.7);
        float cover = smoothstep(0.15, 0.55, m_Snow * (0.55 + 0.7 * drift)) * step(0.996, c.a);
        float lum = dot(c.rgb, vec3(0.30, 0.59, 0.11));
        vec3 snow = vec3(0.92, 0.95, 1.0) * clamp(lum * 2.6, 0.55, 1.05);
        rgb = mix(rgb, snow, cover);
        // Still water skins over with grey ice in the shallows.
        float ice = step(0.004, water) * smoothstep(0.4, 0.8, c.a) * m_Snow;
        rgb = mix(rgb, vec3(0.70, 0.78, 0.84), ice * 0.7);
    }
#ifdef HAS_COLOR
    rgb *= m_Color.rgb;
#endif
    gl_FragColor = vec4(rgb, 1.0);
}
