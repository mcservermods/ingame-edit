#version 330
#extension GL_ARB_separate_shader_objects : require

#include <ingameedit:fx.glsl>

uniform sampler2D InSampler;

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

void main() {
    vec3 sum = vec3(0.0);
    float total = 0.0;
    for (int i = -10; i <= 10; i++) {
        float w = exp(-float(i * i) / 40.0);
        sum += texture(InSampler, texCoord + Pass.xy * float(i)).rgb * w;
        total += w;
    }
    fragColor = vec4(sum / total, 1.0);
}