#version 300 es
precision highp float;
in vec3 vNormal;
in vec3 vWorld;
uniform vec3 uEye;
uniform vec4 uGlow;    // smoke: its shade and how thick it is; a flame: w is below zero
in float vAlong;
out vec4 color;
void main() {
    float facing = 1.0 - abs(dot(normalize(vNormal), normalize(uEye - vWorld)));
    if (uGlow.w < 0.0) {
        float t = vAlong - 0.38 * facing * facing * (3.0 - 2.0 * facing);
        vec3 c = mix(vec3(0.498, 0.827, 0.075), vec3(0.725, 0.949, 0.227), clamp((t - 0.02) / 0.30, 0.0, 1.0));
        c = mix(c, vec3(0.957, 1.0, 0.604), clamp((t - 0.32) / 0.23, 0.0, 1.0));
        c = mix(c, vec3(1.0), clamp((t - 0.55) / 0.25, 0.0, 1.0));
        float a = 1.0 - 0.75 * clamp((facing - 0.55) / 0.45, 0.0, 1.0);
        color = vec4(c * a, a);
    } else {
        float up = 0.5 + 0.5 * normalize(vNormal).z;
        float a = uGlow.w * (1.0 - smoothstep(0.18, 1.0, facing));
        color = vec4(uGlow.rgb * mix(0.86, 1.10, up) * a, a);
    }
}
