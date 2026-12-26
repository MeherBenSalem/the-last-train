#version 150

#moj_import <lasttrain:fx_common.glsl>

uniform sampler2D Sampler0; // the scene so far
uniform sampler2D Sampler1; // its depth
uniform mat4 InvMat;
uniform vec2 ScreenSize;
uniform float FogStart;
uniform float FogEnd;
uniform float Wet;

flat in vec3 lamp;
flat in vec3 colour;
flat in float radius;
flat in vec4 aim;

out vec4 fragColor;

vec3 sceneAt(vec2 uv) {
    return fx_position(InvMat, uv, texture(Sampler1, uv).r);
}

void main() {
    vec2 uv = gl_FragCoord.xy / ScreenSize;
    float depth = texture(Sampler1, uv).r;
    if (depth >= 1.0) {
        discard;
    }
    vec3 p = fx_position(InvMat, uv, depth);
    vec3 toLamp;
    float fall;
    if (radius < 0.0) { // a flash from far away
        toLamp = -aim.xyz;
        fall = 1.0;
    } else {
        vec3 d = lamp - p;
        float dist = length(d);
        if (dist >= radius) {
            discard;
        }
        toLamp = d / max(dist, 0.001);
        float x = dist / radius;
        fall = (1.0 - x * x) * (1.0 - x * x) / (1.0 + 0.06 * dist * dist * (18.0 / radius));
        if (aim.w > -0.99) {
            float c = dot(-toLamp, normalize(aim.xyz));
            fall *= smoothstep(aim.w, mix(aim.w, 1.0, 0.55), c) * (1.0 + 0.06 * radius);
        }
    }
    if (fall < 0.002) {
        discard;
    }
    // Surface direction from the neighbour that lies on the same surface on each axis.
    vec2 px = 1.0 / ScreenSize;
    vec3 e = sceneAt(uv + vec2(px.x, 0.0)) - p;
    vec3 w = p - sceneAt(uv - vec2(px.x, 0.0));
    vec3 n = sceneAt(uv + vec2(0.0, px.y)) - p;
    vec3 s = p - sceneAt(uv - vec2(0.0, px.y));
    vec3 normal = normalize(cross(dot(e, e) < dot(w, w) ? e : w, dot(n, n) < dot(s, s) ? n : s));
    float facing = dot(normal, toLamp);
    // The drawn colour stands in for the surface colour. Dark pixels are lifted, because they are dark for lack of light.
    vec3 scene = texture(Sampler0, uv).rgb;
    float bright = max(scene.r, max(scene.g, scene.b));
    vec3 surface = scene / (bright + 0.11);
    vec3 lit = surface * colour * fall * (0.16 + 0.84 * max(facing, 0.0)) * (1.0 - 0.65 * bright);
    if (Wet > 0.0 && normal.y > 0.7) {
        vec3 mirrored = reflect(normalize(p), normal);
        lit += colour * fall * Wet * pow(max(dot(mirrored, toLamp), 0.0), 40.0) * 0.8;
    }
    lit *= 1.0 - fx_fog(length(p), FogStart, FogEnd);
    fragColor = vec4(lit, 0.0);
}
