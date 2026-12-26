#version 330

uniform sampler2D InSampler;

in vec2 texCoord;

out vec4 fragColor;

// Four bilinear taps so that shrinking the screen does not shimmer.
void main() {
    vec2 o = 0.25 * vec2(dFdx(texCoord.x), dFdy(texCoord.y));
    vec3 c = texture(InSampler, texCoord + vec2(-o.x, -o.y)).rgb
           + texture(InSampler, texCoord + vec2( o.x, -o.y)).rgb
           + texture(InSampler, texCoord + vec2(-o.x,  o.y)).rgb
           + texture(InSampler, texCoord + vec2( o.x,  o.y)).rgb;
    fragColor = vec4(c * 0.25, 1.0);
}