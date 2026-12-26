#version 330

#moj_import <ingameedit:fx.glsl>

uniform sampler2D InSampler;

in vec2 texCoord;

out vec4 fragColor;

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