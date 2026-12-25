#version 300 es
precision highp float;
in vec2 vFloor;
in vec2 vEdge;
uniform vec4 uBalls[14];   // the toy as a few balls: the more sky they hide, the darker the floor
uniform float uStrength;
out vec4 color;
void main() {
    float sum = 0.0;
    for (int i = 0; i < 14; i++) {
        vec4 b = uBalls[i];
        if (b.w <= 0.0) continue;
        vec3 d = b.xyz - vec3(vFloor, 0.0);
        float far = dot(d, d);
        float h = max(d.z, 0.0);
        float hidden = min(b.w * b.w * h / (far * sqrt(far)), 1.0);
        sum += hidden * hidden;
    }
    float a = min(sqrt(sum), 1.0);
    a = clamp(a * smoothstep(0.08, 0.44, a) * uStrength, 0.0, 0.75) * (1.0 - smoothstep(0.7, 1.0, max(abs(vEdge.x), abs(vEdge.y))));
    color = vec4(vec3(0.055, 0.059, 0.133) * a, a);
}
