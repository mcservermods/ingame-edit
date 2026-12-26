#version 330

#moj_import <ingameedit:fx.glsl>

uniform sampler2D InSampler;
uniform sampler2D NearSampler;
uniform sampler2D WideSampler;

in vec2 texCoord;

out vec4 fragColor;

void main() {
    vec3 color = texture(InSampler, texCoord).rgb;
    vec3 glow = texture(NearSampler, texCoord).rgb * Glow.x + texture(WideSampler, texCoord).rgb * Glow.y;
    color = 1.0 - (1.0 - color) * (1.0 - clamp(glow, 0.0, 1.0));

    // The flash goes under the vignette, so a white screen still has dark corners.
    color = mix(color, vec3(1.0), Lens.z);
    vec2 p = (texCoord - 0.5) * 2.0;
    float edge = smoothstep(0.55, 1.45, length(p));
    color *= 1.0 - edge * Lens.y;

    float grain = fract(sin(dot(gl_FragCoord.xy + Glow.w * 61.0, vec2(12.9898, 78.233))) * 43758.5453) - 0.5;
    color += grain * Pass.z;
    color *= 1.0 - Lens.w;
    fragColor = vec4(clamp(color, 0.0, 1.0), 1.0);
}