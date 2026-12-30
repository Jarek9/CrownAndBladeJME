#import "Common/ShaderLib/GLSLCompat.glsllib"

uniform sampler2D m_ColorMap;

varying vec2 texCoord;
varying vec4 ink;

void main() {
    gl_FragColor = texture2D(m_ColorMap, texCoord) * ink;
}
