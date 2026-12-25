#version 300 es
precision highp float;
precision highp sampler2DShadow;
in vec3 vNormal;
in vec3 vWorld;
in vec3 vLook;
in vec4 vLamp;
in float vShade;
in float vTip;
flat in int vPaint;
uniform sampler2DShadow uDark;
out vec4 color;

const float PI = 3.14159265;
// Fixed tables, with no other numbers coming in from outside but the shadow: some graphics drivers mix the two up.
// skin, hoodie, lime, white, soft lime, ink, trousers, hair, eye, sparkle, cheek, mouth, tongue
const vec3 PAINT[13] = vec3[13](
    vec3(0.571, 0.254, 0.122), vec3(0.0232, 0.0356, 0.352), vec3(0.376, 0.855, 0.0284), vec3(0.922, 0.930, 0.965),
    vec3(0.376, 0.855, 0.0284), vec3(0.0103, 0.0130, 0.0844), vec3(0.815, 0.807, 0.855), vec3(0.0144, 0.0123, 0.0545),
    vec3(0.0060, 0.0044, 0.0116), vec3(1.0), vec3(0.665, 0.191, 0.112), vec3(0.195, 0.0160, 0.0331), vec3(1.0, 0.205, 0.238));
const float ROUGH[13] = float[13](0.52, 0.72, 0.25, 0.32, 0.65, 0.30, 0.80, 0.50, 0.35, 0.50, 0.60, 0.45, 0.40);
const float COAT[13] = float[13](0.0, 0.0, 0.8, 0.6, 0.0, 1.0, 0.0, 0.12, 0.0, 0.0, 0.0, 0.25, 0.25);
const float SPEC[13] = float[13](0.024, 0.020, 0.04, 0.04, 0.04, 0.04, 0.016, 0.028, 0.010, 0.04, 0.04, 0.04, 0.04);
const float SHEEN[13] = float[13](0.0, 0.35, 0.0, 0.0, 0.30, 0.0, 0.20, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);

vec3 sky(float z) { return 0.62 * mix(vec3(0.42, 0.44, 0.52), vec3(1.0), clamp(0.5 + 0.5 * z, 0.0, 1.0)); }

// How shiny a point looks towards a round lamp of the given angular size.
float shine(vec3 n, vec3 v, vec3 l, float rough, float lamp) {
    float a = rough * rough;
    float wide = clamp(a + lamp * 0.5, 0.0, 1.0);
    vec3 h = normalize(l + v);
    float nh = max(dot(n, h), 0.0), nv = max(dot(n, v), 0.0), nl = max(dot(n, l), 0.0);
    float d = nh * nh * (wide * wide - 1.0) + 1.0;
    float spread = wide * wide / (PI * d * d) * (a * a) / (wide * wide);
    float k = a * 0.5 + 0.02;
    return spread * nl / (4.0 * mix(k, 1.0, nl) * mix(k, 1.0, nv));
}

float lit(vec3 n, vec3 l, float lamp) { return clamp((dot(n, l) + lamp) / (1.0 + lamp), 0.0, 1.0) * (1.0 - 0.15 * lamp); }

// The key light is a big soft lamp, so its shadow is looked up in a wide ring.
float shadow() {
    vec3 p = vLamp.xyz / vLamp.w * 0.5 + 0.5;
    if (p.z >= 1.0) return 1.0;
    float sum = 0.0;
    for (int i = 0; i < 16; i++) {
        float r = sqrt((float(i) + 0.5) / 16.0) * 0.026;
        float a = float(i) * 2.3999632;
        sum += texture(uDark, vec3(p.xy + r * vec2(cos(a), sin(a)), p.z - 0.004));
    }
    return sum / 16.0;
}

vec3 tone(vec3 c) {
    c *= 1.165;
    float x = min(c.r, min(c.g, c.b));
    float offset = x < 0.08 ? x - 6.25 * x * x : 0.04;
    c -= offset;
    float peak = max(c.r, max(c.g, c.b));
    if (peak >= 0.76) {
        float d = 0.24;
        float squeezed = 1.0 - d * d / (peak + d - 0.76);
        c *= squeezed / peak;
        c = mix(c, vec3(squeezed), 1.0 - 1.0 / (0.15 * (peak - squeezed) + 1.0));
    }
    return mix(c * 12.92, 1.055 * pow(max(c, vec3(0.0)), vec3(1.0 / 2.4)) - 0.055, step(0.0031308, c));
}

void main() {
    vec3 v = normalize(vLook);
    vec3 n = normalize(vNormal);
    float side = dot(n, v);
    if (side < 0.0) n = normalize(n - 1.02 * side * v);
    vec3 paint = mix(PAINT[vPaint], PAINT[2], vTip);
    float rough = ROUGH[vPaint], coat = COAT[vPaint];
    if (vPaint == 9) { color = vec4(tone(vec3(1.35)), 1.0); return; }
    if (vPaint == 11) { color = vec4(tone(paint * 0.95), 1.0); return; }

    vec3 key = normalize(vec3(-2.6, -3.4, 4.4) - vWorld), fill = normalize(vec3(3.6, -2.2, 1.9) - vWorld);
    vec3 back = normalize(vec3(1.8, 3.2, 3.4) - vWorld), rear = normalize(vec3(-2.8, 2.6, 2.2) - vWorld);
    float dark = shadow();
    float shade = vShade;
    // Light that gets into a fold has bounced off the paint around it, so folds keep their colour.
    vec3 open = max(vec3(shade), ((2.04 * paint - 0.33) * shade + (-4.80 * paint + 0.64)) * shade * shade + (2.76 * paint + 0.69) * shade);
    float soft = vPaint == 0 || vPaint == 10 ? 0.30 : 0.17;
    vec3 light = sky(n.z * 0.667) * open
        + 0.63 * vec3(1.0, 0.97, 0.93) * lit(n, key, soft) * dark * mix(1.0, shade, 0.35)
        + 0.24 * vec3(0.86, 0.92, 1.0) * lit(n, fill, 0.22) * mix(1.0, shade, 0.7)
        + 0.81 * lit(n, back, 0.12) * mix(1.0, shade, 0.7)
        + 0.50 * vec3(0.90, 1.0, 0.85) * lit(n, rear, 0.12) * mix(1.0, shade, 0.7);
    vec3 c = paint * light;

    float nv = max(dot(n, v), 0.0);
    float edge = pow(1.0 - nv, 5.0) * smoothstep(0.25, 0.85, shade) * smoothstep(-0.15, 0.05, side);
    vec3 r = reflect(-v, n);
    float hush = mix(1.0, shade, 0.8) * (0.55 + 0.45 * dark);
    float f0 = SPEC[vPaint];
    float glow = f0 + (max(1.0 - rough, f0) - f0) * edge;
    c += sky(r.z * (1.0 - 0.4 * rough)) * glow * hush;
    c += f0 / 0.04 * 0.04 * PI * (0.63 * dark * shine(n, v, key, max(rough, 0.45), 0.1) * vec3(1.0, 0.97, 0.93) + 0.24 * shine(n, v, fill, max(rough, 0.55), 0.1));
    if (coat > 0.0) {
        float f = (0.04 + 0.96 * edge) * coat;
        c = c * (1.0 - f) + sky(r.z) * f * hush;
        c += coat * 0.04 * PI * (0.63 * dark * shine(n, v, key, 0.36, 0.0) + 0.24 * shine(n, v, fill, 0.46, 0.0));
    }
    // Cloth catches light along its edges.
    c += SHEEN[vPaint] * pow(1.0 - nv, 3.0) * light * 0.22;
    color = vec4(tone(c), 1.0);
}
