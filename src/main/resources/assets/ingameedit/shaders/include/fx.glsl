// Must match the order in Passes.writeUniforms.
layout(std140) uniform Fx {
    vec4 Frame;   // blend between the two recorded frames, zoom, rotation, mirror
    vec4 Place;   // shift x, shift y, output aspect, recorded aspect
    vec4 Blur;    // direction x, direction y, radial, chromatic aberration
    vec4 Grade;   // saturation, contrast, brightness, invert
    vec4 Tint;    // rgb, amount
    vec4 Lens;    // fisheye, vignette, white flash, fade to black
    vec4 Glow;    // near bloom, wide bloom, threshold, time
    vec4 Pass;    // blur step x, blur step y, grain, unused
    vec4 Look;    // rows of big pixels, black bars, scanlines, teal and orange
};