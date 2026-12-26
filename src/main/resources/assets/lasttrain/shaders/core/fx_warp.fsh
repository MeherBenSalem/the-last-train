#version 150

#moj_import <lasttrain:fx_common.glsl>

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform sampler2D Sampler3;
uniform mat4 InvMat;
uniform vec2 ScreenSize;
uniform float Time;

in vec2 uv;
in vec3 at;
flat in float strength;
flat in int ring;

out vec4 fragColor;

void main() {
    vec2 s = gl_FragCoord.xy / ScreenSize;
    float d = texture(Sampler1, s).r;
    if (d < 1.0 && length(fx_position(InvMat, s, d)) < length(at)) {
        discard;
    }
    vec2 c = uv * 2.0 - 1.0;
    float r = length(c);
    vec2 shift;
    float mask;
    if (ring == 1) {
        mask = smoothstep(0.62, 0.82, r) * smoothstep(1.0, 0.86, r);
        shift = c / max(r, 0.01) * mask * 0.075;
    } else {
        mask = smoothstep(1.0, 0.25, r);
        vec2 n = vec2(texture(Sampler3, uv * 0.35 + vec2(0.0, -Time)).r, texture(Sampler3, uv * 0.35 + vec2(0.4, -Time * 1.3)).g) - 0.5;
        shift = n * mask * 0.045;
    }
    shift *= strength / (1.0 + length(at) * 0.05);
    fragColor = vec4(texture(Sampler0, s + shift).rgb, step(0.01, mask));
}
