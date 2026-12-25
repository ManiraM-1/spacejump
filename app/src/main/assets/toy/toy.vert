#version 300 es
// Every solid part of the toy. Rigid parts are moved by uModel; limbs and face lines come in already placed.
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in float aShade;
layout(location = 3) in float aPaint;
uniform mat4 uModel;
uniform mat3 uTurn;      // turns normals, also when the part is squashed
uniform mat4 uCamera;
uniform vec3 uEye;
uniform mat4 uLamp;      // the key light's view, for the soft shadow
uniform float uSize;     // positions are stored as steps of this range
uniform float uPaint;    // one paint for the whole part, or -1 for the paint of each point
uniform vec3 uBend;      // how far the hair leans, and 1 for the hair
out vec3 vNormal;
out vec3 vWorld;
out vec3 vLook;          // from the point to the eye
out vec4 vLamp;
out float vShade;
out float vTip;
flat out int vPaint;

void main() {
    vec3 p = aPos * uSize;
    if (uBend.z > 0.5) {
        float loose = pow(clamp((p.z - 1.485) / 0.55, 0.0, 1.2), 1.6);
        p.xy += loose * uBend.xy * 0.17;
        p.z -= loose * dot(uBend.xy, uBend.xy) * 0.05;
    }
    vec4 w = uModel * vec4(p, 1.0);
    vWorld = w.xyz;
    vLook = uEye - w.xyz;
    vNormal = uTurn * aNormal;
    vShade = aShade;
    vTip = uBend.z * smoothstep(1.185, 1.25, p.x * 0.86 + p.z * 0.51);
    vPaint = int((uPaint < 0.0 ? aPaint : uPaint) + 0.5);
    vLamp = uLamp * w;
    gl_Position = uCamera * w;
}
