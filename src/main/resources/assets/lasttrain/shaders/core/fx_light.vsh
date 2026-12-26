#version 150

// One quad per light. Position is the lamp, UV0 = (radius, intensity), UV1 and UV2 hold direction and cone cosine as 15-bit fractions.
in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

flat out vec3 lamp;
flat out vec3 colour;
flat out float radius;
flat out vec4 aim;

const vec2 CORNER[4] = vec2[](vec2(-1.0, -1.0), vec2(1.0, -1.0), vec2(1.0, 1.0), vec2(-1.0, 1.0));

void main() {
    vec2 c = CORNER[gl_VertexID % 4];
    lamp = Position;
    radius = UV0.x;
    colour = Color.rgb * UV0.y;
    aim = vec4(vec2(UV1), vec2(UV2)) / 32767.0;
    float d = length(Position);
    if (radius < 0.0 || d < radius * 1.15) {
        gl_Position = vec4(c, 0.0, 1.0);
        return;
    }
    // A billboard through the lamp that covers the outline of its sphere.
    vec3 n = Position / d;
    vec3 r = normalize(cross(n, abs(n.y) > 0.99 ? vec3(1.0, 0.0, 0.0) : vec3(0.0, 1.0, 0.0)));
    vec3 u = cross(r, n);
    float size = radius / sqrt(1.0 - (radius / d) * (radius / d));
    gl_Position = ProjMat * ModelViewMat * vec4(Position + (r * c.x + u * c.y) * size, 1.0);
}
