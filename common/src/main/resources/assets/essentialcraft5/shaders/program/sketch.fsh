#version 150

uniform sampler2D DiffuseSampler;
uniform float Levels;
uniform float Gain;

in vec2 texCoord;
in vec2 oneTexel;

out vec4 fragColor;

const vec3 LUMA = vec3(0.3, 0.59, 0.11);

vec3 at(vec2 offset) {
    return texture(DiffuseSampler, texCoord + offset * oneTexel).rgb;
}

void main() {
    vec3 c = at(vec2(0.0));
    vec3 diff = vec3(0.0);
    for (int i = 1; i <= 2; i++) {
        float d = float(i);
        diff += abs(c - at(vec2(d, 0.0))) + abs(c - at(vec2(-d, 0.0)))
              + abs(c - at(vec2(0.0, d))) + abs(c - at(vec2(0.0, -d)));
    }
    float paper = 1.0 - dot(clamp(diff, 0.0, 1.0), LUMA);
    // 暗部和中间调提亮约一倍、高光压住，再分成几档灰
    float tone = dot(c + (c - pow(c, vec3(Gain))), LUMA);
    tone = floor(tone * Levels) / (Levels - 1.0);
    fragColor = vec4(vec3(clamp(tone * paper, 0.0, 1.0)), 1.0);
}
