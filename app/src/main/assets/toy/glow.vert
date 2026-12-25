#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
uniform mat4 uModel;
uniform mat3 uTurn;
uniform mat4 uCamera;
uniform float uSize;
out vec3 vNormal;
out vec3 vWorld;
out float vAlong;
void main() {
    vec3 p = aPos * uSize;
    vec4 w = uModel * vec4(p, 1.0);
    vWorld = w.xyz;
    vNormal = uTurn * aNormal;
    vAlong = clamp(1.0 + p.z / 0.36, 0.0, 1.0);
    gl_Position = uCamera * w;
}
