#version 150

#moj_import <fog.glsl>

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform sampler2D Sampler2;
uniform vec4 ColorModulator;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;
uniform float Cutoff;

in vec2 uv;
in vec2 lightUv;
in vec3 shade;
in float shine;
in float vertexDistance;
in vec4 snow;

out vec4 fragColor;

float hash(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yzx + 33.33);
    return fract((p.x + p.y) * p.z);
}

float patches(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(hash(i), hash(i + vec3(1, 0, 0)), f.x), mix(hash(i + vec3(0, 1, 0)), hash(i + vec3(1, 1, 0)), f.x), f.y),
        mix(mix(hash(i + vec3(0, 0, 1)), hash(i + vec3(1, 0, 1)), f.x), mix(hash(i + vec3(0, 1, 1)), hash(i + vec3(1, 1, 1)), f.x), f.y), f.z);
}

void main() {
    vec4 color = texture(Sampler0, uv);
    if (color.a < Cutoff) {
        discard;
    }
    vec3 glow = texture(Sampler1, uv).rgb;
    if (snow.w > 0.0 && glow.r + glow.g < 0.02) {
        vec3 p = floor(snow.xyz * 16.0 + 200.5) / 16.0; // in the pixels of the model
        float n = 0.65 * patches(p * 1.7) + 0.35 * patches(p * 5.3 + 7.0);
        float cover = smoothstep(0.0, 0.10, snow.w * 1.15 - n) * color.a;
        color.rgb = mix(color.rgb, vec3(0.86, 0.91, 0.97) * (0.92 + 0.08 * hash(p * 16.0)), cover);
    }
    vec3 light = texture(Sampler2, clamp((lightUv + 0.5) / 16.0, vec2(0.5 / 16.0), vec2(15.5 / 16.0))).rgb;
    color.rgb *= shade * light;
    if (shine > 0.0) {
        // The glow texture is multiplied by its own strength when it is loaded. A lamp that dims turns amber.
        float s = min(shine, 1.0);
        color.rgb += glow * shine * vec3(pow(s, -0.2), 1.0, pow(s, 0.45));
    }
    fragColor = linear_fog(color * ColorModulator, vertexDistance, FogStart, FogEnd, FogColor);
}
