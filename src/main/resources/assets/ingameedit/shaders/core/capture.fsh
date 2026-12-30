#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D InSampler;

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

// Four bilinear taps so that shrinking the screen does not shimmer.
void main() {
    vec2 o = 0.25 * vec2(dFdx(texCoord.x), dFdy(texCoord.y));
    vec3 c = texture(InSampler, texCoord + vec2(-o.x, -o.y)).rgb
           + texture(InSampler, texCoord + vec2( o.x, -o.y)).rgb
           + texture(InSampler, texCoord + vec2(-o.x,  o.y)).rgb
           + texture(InSampler, texCoord + vec2( o.x,  o.y)).rgb;
    fragColor = vec4(c * 0.25, 1.0);
}