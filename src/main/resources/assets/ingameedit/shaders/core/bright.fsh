#version 330
#extension GL_ARB_separate_shader_objects : require

#include <ingameedit:fx.glsl>

uniform sampler2D InSampler;

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

void main() {
    vec2 o = Pass.xy;
    vec3 c = texture(InSampler, texCoord + vec2(-o.x, -o.y)).rgb
           + texture(InSampler, texCoord + vec2( o.x, -o.y)).rgb
           + texture(InSampler, texCoord + vec2(-o.x,  o.y)).rgb
           + texture(InSampler, texCoord + vec2( o.x,  o.y)).rgb;
    c *= 0.25;
    float peak = max(c.r, max(c.g, c.b));
    c *= Glow.z <= 0.0 ? 1.0 : smoothstep(Glow.z, 1.0, peak);
    fragColor = vec4(c, 1.0);
}