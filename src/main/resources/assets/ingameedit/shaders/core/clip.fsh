#version 330
#extension GL_ARB_separate_shader_objects : require

#include <ingameedit:fx.glsl>

uniform sampler2D FrameA;
uniform sampler2D FrameB;

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

const int SAMPLES = 12;

vec2 mirrored(vec2 uv) {
    return 1.0 - abs(mod(uv, 2.0) - 1.0);
}

vec3 clip(vec2 uv) {
    uv = mirrored(uv);
    return mix(texture(FrameA, uv).rgb, texture(FrameB, uv).rgb, Frame.x);
}

void main() {
    float outAspect = Place.z;
    float inAspect = Place.w;

    // Centred coordinates, y from -0.5 to 0.5.
    vec2 screen = texCoord;
    if (Look.x > 0.0) {
        vec2 cells = vec2(floor(Look.x * outAspect), Look.x);
        screen = (floor(screen * cells) + 0.5) / cells;
    }
    vec2 p = screen - 0.5;
    p.x *= outAspect;
    p *= 1.0 - Lens.x * (0.35 - dot(p, p));
    float s = sin(Frame.z);
    float c = cos(Frame.z);
    p = mat2(c, -s, s, c) * p / Frame.y;
    p -= Place.xy;

    // Fill the screen even if the window changed shape since the recording.
    p /= max(1.0, outAspect / inAspect);
    vec2 uv = vec2(p.x / inAspect * Frame.w, p.y) + 0.5;
    vec2 toCenter = 0.5 - uv;
    vec2 along = vec2(Blur.x * Frame.w, Blur.y);

    float jitter = fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453) - 0.5;
    vec3 color = vec3(0.0);
    for (int i = 0; i < SAMPLES; i++) {
        float t = (float(i) + 0.5 + jitter) / float(SAMPLES) - 0.5;
        vec2 at = uv + along * t + toCenter * Blur.z * (t + 0.5);
        vec2 split = toCenter * Blur.w;
        color.r += clip(at + split).r;
        color.g += clip(at).g;
        color.b += clip(at - split).b;
    }
    color /= float(SAMPLES);

    color = mix(color, 1.0 - color, Grade.w);
    float luma = dot(color, vec3(0.299, 0.587, 0.114));
    color = mix(vec3(luma), color, Grade.x);
    color = (color - 0.5) * Grade.y + 0.5;
    color *= Grade.z;

    // Cool shadows and warm highlights, like in films.
    float tone = clamp(luma, 0.0, 1.0);
    color *= mix(vec3(1.0), mix(vec3(0.72, 1.02, 1.16), vec3(1.16, 1.00, 0.78), smoothstep(0.15, 0.75, tone)), Look.w);

    color = max(color, 0.0);

    // Tinting keeps blacks black and lets highlights burn towards the colour.
    float l = clamp(dot(color, vec3(0.333)), 0.0, 1.0);
    vec3 tinted = mix(Tint.rgb * l * 1.7, color * Tint.rgb * 1.5, 0.45);
    color = mix(color, tinted, Tint.a);

    fragColor = vec4(clamp(color, 0.0, 1.0), 1.0);
}