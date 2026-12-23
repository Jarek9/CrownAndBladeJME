#import "Common/ShaderLib/GLSLCompat.glsllib"
#import "Common/ShaderLib/MultiSample.glsllib"

// Ambient occlusion from depth alone: less sky reaches the foot of a wall,
// the floor of a wood or a cleft in a cliff, and a little darkness there
// seats everything on the ground.
//
// Under a parallel camera a plane, however it slopes, has depths that lie on
// a straight line across the screen. So the depth is read on opposite sides
// of the pixel at once: on any flat ground the two differences cancel, and
// only where the pixel lies in a hollow - both sides nearer, or one of them
// much nearer - is something left over. No normals are needed, which the
// billboards could not give anyway.

uniform COLORTEXTURE m_Texture;
uniform DEPTHTEXTURE m_DepthTexture;
varying vec2 texCoord;

uniform vec2 g_FrustumNearFar;
uniform vec2 m_Resolution;
uniform float m_Scale;
uniform float m_Strength;

// Reach of the shade, and how much nearer a neighbour may stand and still
// count as touching; both in world units.
const float REACH = 1.5;
const float TOUCH = 5.0;

float depthAt(vec2 uv) {
    return mix(g_FrustumNearFar.x, g_FrustumNearFar.y, getDepth(m_DepthTexture, uv).r);
}

float side(float here, vec2 uv) {
    // Positive when the neighbour is nearer to the camera than this pixel.
    float d = here - depthAt(uv);
    // Something far in front is not a wall this ground lies against.
    float near = 1.0 - smoothstep(TOUCH * 0.6, TOUCH, d);
    return clamp(d, -REACH, REACH) * near;
}

float pairAt(float here, vec2 o) {
    return max(0.0, side(here, texCoord + o) + side(here, texCoord - o));
}

void main() {
    vec4 base = getColor(m_Texture, texCoord);
    // A pixel that is not a number would be spread over half the screen by
    // the bloom that follows; it stops here.
    vec3 rgb = vec3(base.r >= 0.0 ? base.r : 0.0, base.g >= 0.0 ? base.g : 0.0, base.b >= 0.0 ? base.b : 0.0);
    rgb = min(rgb, vec3(40.0));
    // From high up the shade would be narrower than a pixel or two.
    float reach = REACH * m_Scale;
    float seen = smoothstep(2.0, 6.0, reach) * m_Strength;
    if (seen > 0.0) {
        float here = depthAt(texCoord);
        vec2 px = 1.0 / m_Resolution;
        float sum = 0.0;
        for (int i = 0; i < 3; i++) {
            // Each ring is turned against the last, so that the copies of a
            // silhouette do not line up.
            float f = (float(i) + 0.7) / 3.0;
            float a = float(i) * 0.26;
            vec2 u = vec2(cos(a), sin(a)) * f * reach;
            vec2 v = vec2(-u.y, u.x);
            vec2 d = (u + v) * 0.7071;
            vec2 e = (v - u) * 0.7071;
            sum += (pairAt(here, u * px) + pairAt(here, v * px) + pairAt(here, d * px) + pairAt(here, e * px))
                 * (1.15 - 0.45 * f);
        }
        float shade = clamp(sum / (12.0 * REACH * 0.55), 0.0, 1.0);
        // Shade under an open sky is not black but a little blue.
        rgb *= mix(vec3(1.0), vec3(0.42, 0.46, 0.55), shade * seen);
    }
    gl_FragColor = vec4(rgb, base.a);
}
