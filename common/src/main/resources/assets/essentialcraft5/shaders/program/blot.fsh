#version 150

uniform sampler2D DiffuseSampler;
uniform float Radius;

in vec2 texCoord;
in vec2 oneTexel;

out vec4 fragColor;

// 圆形范围里取最亮：颜色向外洇开成一块块色斑
void main() {
    vec3 brightest = texture(DiffuseSampler, texCoord).rgb;
    float r2 = Radius * Radius;
    for (float y = -Radius; y <= Radius; y += 1.0) {
        for (float x = -Radius; x <= Radius; x += 1.0) {
            if (x * x + y * y <= r2) {
                brightest = max(brightest, texture(DiffuseSampler, texCoord + vec2(x, y) * oneTexel).rgb);
            }
        }
    }
    fragColor = vec4(brightest, 1.0);
}
