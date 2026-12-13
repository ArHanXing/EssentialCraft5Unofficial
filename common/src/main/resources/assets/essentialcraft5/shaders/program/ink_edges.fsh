#version 150

uniform sampler2D DiffuseSampler;

in vec2 texCoord;
in vec2 oneTexel;

out vec4 fragColor;

const vec3 LUMA = vec3(0.299, 0.587, 0.114);

void main() {
    vec3 c = texture(DiffuseSampler, texCoord).rgb;
    float total = 0.0;
    for (float y = -2.0; y <= 2.0; y += 1.0) {
        for (float x = -2.0; x <= 2.0; x += 1.0) {
            float d = abs(x) + abs(y);
            if (d > 0.0 && d <= 2.0) {
                vec3 s = texture(DiffuseSampler, texCoord + vec2(x, y) * oneTexel).rgb;
                total += dot(abs(c - s), LUMA);
            }
        }
    }
    fragColor = vec4(vec3(clamp(total, 0.0, 1.0)), 1.0);
}
