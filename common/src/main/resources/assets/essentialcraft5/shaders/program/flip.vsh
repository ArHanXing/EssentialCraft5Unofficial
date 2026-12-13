#version 150

in vec4 Position;

uniform mat4 ProjMat;
uniform vec2 OutSize;

out vec2 texCoord;

void main() {
    vec4 pos = ProjMat * vec4(Position.xy, 0.0, 1.0);
    gl_Position = vec4(pos.xy, 0.2, 1.0);
    vec2 uv = Position.xy / OutSize;
    texCoord = vec2(uv.x, 1.0 - uv.y);
}
