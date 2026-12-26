#version 150

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

uniform sampler2D Sampler2;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec4 tint;
out vec2 uv;
out vec3 at;
flat out float additive;
flat out float softness;
flat out int kind;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    // UV1.x: additive share 0..255, shape in bits 8 to 10, "may be inside the carriage" in bit 11. UV1.y: softness 0..127, glow 0..127.
    additive = float(UV1.x & 255) / 255.0;
    kind = UV1.x >> 8;
    softness = float(UV1.y & 127) / 25.0;
    float glow = float(UV1.y >> 7 & 127) / 127.0;
    vec3 light = texelFetch(Sampler2, UV2 / 16, 0).rgb + max(Normal, 0.0) * 2.0;
    tint = vec4(Color.rgb * mix(min(light, vec3(1.6)), vec3(1.0), glow), Color.a);
    uv = UV0;
    at = Position;
}
