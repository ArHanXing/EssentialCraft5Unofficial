#version 150

uniform sampler2D DiffuseSampler;
uniform sampler2D OutlineSampler;
uniform float Strength;

in vec2 texCoord;

out vec4 fragColor;

void main() {
    vec3 base = texture(DiffuseSampler, texCoord).rgb;
    vec3 edge = texture(OutlineSampler, texCoord).rgb;
    fragColor = vec4(base * (1.0 + edge * Strength), 1.0);
}
