#version 150

#moj_import <lasttrain:fx_common.glsl>

// Mist that lies on the ground: density falls off with height, and slow noise breaks it into banks.
uniform sampler2D Sampler1;
uniform sampler2D Sampler3;
uniform mat4 InvMat;
uniform mat4 CarMat;
uniform vec2 ScreenSize;
uniform float InCar;
uniform vec3 Camera;     // position modulo 1000, where the noise repeats; y absolute
uniform vec4 Mist;       // density, ground height, thickness, reach
uniform vec3 MistColor;
uniform vec2 Drift;

out vec4 fragColor;

const int STEPS = 7;

void main() {
    vec2 uv = gl_FragCoord.xy / ScreenSize;
    vec3 p = fx_position(InvMat, uv, texture(Sampler1, uv).r);
    float dist = length(p);
    vec3 dir = p / dist;
    float end = min(dist, Mist.w);
    float begin = 0.0;
    if (InCar > 0.5) { // the ray starts where it leaves the carriage
        vec3 o = (CarMat * vec4(0.0, 0.0, 0.0, 1.0)).xyz;
        vec3 d = mat3(CarMat) * dir;
        vec3 far = max((vec3(-2.4, 1.2, -8.0) - o) / d, (vec3(2.4, 4.5, 8.0) - o) / d);
        begin = min(far.x, min(far.y, far.z));
    }
    if (end <= begin) {
        discard;
    }
    float jitter = fx_hash(gl_FragCoord.xy);
    float thick = 0.0;
    float last = begin;
    for (int i = 0; i < STEPS; i++) {
        float f = (float(i) + 1.0) / float(STEPS);
        float to = begin + (end - begin) * f * f;
        vec3 q = Camera + dir * mix(last, to, jitter);
        float h = max(q.y - Mist.y, 0.0) / Mist.z;
        float bank = texture(Sampler3, q.xz * 0.011 + Drift).r * 0.65 + texture(Sampler3, q.xz * 0.037 - Drift * 1.7).g * 0.35;
        thick += (to - last) * exp(-h * h * 1.2) * smoothstep(0.22, 0.75, bank);
        last = to;
    }
    float a = 1.0 - exp(-thick * Mist.x * 0.16);
    a = min(a, 0.92);
    if (a < 0.004) {
        discard;
    }
    fragColor = vec4(MistColor * a, a);
}
