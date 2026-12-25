#version 300 es
layout(location = 0) in vec3 aPos;
uniform mat4 uCamera;
uniform vec4 uGround;   // centre and half size of the patch of floor
out vec2 vFloor;
out vec2 vEdge;
void main() {
    vEdge = aPos.xy;
    vFloor = uGround.xy + aPos.xy * uGround.zw;
    gl_Position = uCamera * vec4(vFloor, 0.0, 1.0);
}
