#version 150

#moj_import <lasttrain:fx_common.glsl>

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform mat4 InvMat;
uniform mat4 CarMat;
uniform vec2 ScreenSize;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;
uniform float Soft;
uniform float InCar;

in vec4 tint;
in vec2 uv;
in vec3 at;
flat in float additive;
flat in float softness;
flat in int kind;

out vec4 fragColor;

void main() {
    int shape = kind & 7;
    vec4 t;
    if (shape == 0) {
        t = texture(Sampler0, uv);
    } else if (shape == 1) { // round glow
        float r = clamp(1.0 - length(uv * 2.0 - 1.0), 0.0, 1.0);
        t = vec4(1.0, 1.0, 1.0, r * r * (0.35 + 0.65 * r));
    } else if (shape == 2) { // light beam: across x, along y, brightest at the lamp
        float across = clamp(1.0 - abs(uv.x * 2.0 - 1.0), 0.0, 1.0);
        t = vec4(1.0, 1.0, 1.0, across * across * (3.0 - 2.0 * across) * pow(1.0 - uv.y, 1.4));
    } else { // hot line: lightning and arcs
        float across = clamp(1.0 - abs(uv.x * 2.0 - 1.0), 0.0, 1.0);
        float core = smoothstep(0.72, 0.9, across);
        t = vec4(mix(vec3(1.0), vec3(1.6), core), across * across * across * 0.55 + core);
    }
    float a = t.a * tint.a;
    float dist = length(at);
    a *= smoothstep(0.25, 0.9, dist);
    if (InCar > 0.5 && (kind & 8) == 0) {
        a *= 1.0 - fx_inside(CarMat, at);
    }
    if (Soft > 0.5 && softness > 0.0) {
        vec2 s = gl_FragCoord.xy / ScreenSize;
        float d = texture(Sampler1, s).r;
        if (d < 1.0) {
            a *= clamp((length(fx_position(InvMat, s, d)) - dist) / softness, 0.0, 1.0);
        }
    }
    if (a < 0.004) {
        discard;
    }
    // Things that shine carry further through haze than things that are lit.
    float fog = fx_fog(dist, FogStart, FogEnd) * (1.0 - 0.45 * additive);
    vec3 rgb = t.rgb * tint.rgb * a * (1.0 - fog) + FogColor.rgb * a * fog * (1.0 - additive);
    fragColor = vec4(rgb, a * (1.0 - additive));
}
