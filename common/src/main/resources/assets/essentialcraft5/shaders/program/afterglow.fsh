#version 150

uniform sampler2D DiffuseSampler;
uniform sampler2D PrevSampler;
uniform vec3 Decay;

in vec2 texCoord;

out vec4 fragColor;

void main() {
    vec3 now = texture(DiffuseSampler, texCoord).rgb;
    vec3 before = texture(PrevSampler, texCoord).rgb * Decay;
    fragColor = vec4(max(now, before), 1.0);
}
