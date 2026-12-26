#version 150

#moj_import <fog.glsl>

// The whole train, one carriage per draw. See rendering/train/client/TrainModel.java for the vertex layout.
in vec3 Position;   // carriage space, bones at rest
in vec4 Color;      // open space, sky, mains lamps, emergency lamps; for the track open space, 0, along, beside
in vec2 UV0;
in ivec2 UV1;       // bone, light of fire and instruments
in ivec2 UV2;       // 0 outside, 1 inside, 2 track with its own world light in y (block + 16 * sky, in 1/8 levels)
in vec3 Normal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec3 Light0_Direction;
uniform vec3 Light1_Direction;
uniform int FogShape;
uniform vec4 Bones[480];    // three rows of a matrix per bone, from rest to camera-relative world axes
uniform float Shine[160];
uniform mat4 SideLight;     // columns at z = -7, -2.33, 2.33, 7: left block, left sky, right block, right sky
uniform vec4 RoofLight;     // front block, front sky, rear block, rear sky; for the track where the train's shadow begins and ends, and snow
uniform vec4 Lamps;         // mains, emergency, fire and instruments, snow

out vec2 uv;
out vec2 lightUv;
out vec3 shade;
out float shine;
out float vertexDistance;
out vec4 snow;              // where the vertex lies on the model, and how thick the snow is on its face

float levelOf(float i) {
    return 60.0 * i / (1.0 + 3.0 * i);
}

void main() {
    int b = UV1.x * 3;
    vec4 p = vec4(Position, 1.0);
    vec3 at = vec3(dot(Bones[b], p), dot(Bones[b + 1], p), dot(Bones[b + 2], p));
    vec3 n = normalize(vec3(dot(Bones[b].xyz, Normal), dot(Bones[b + 1].xyz, Normal), dot(Bones[b + 2].xyz, Normal)) + vec3(0.0, 1e-6, 0.0));
    gl_Position = ProjMat * ModelViewMat * vec4(at, 1.0);
    vertexDistance = fog_distance(at, FogShape);
    uv = UV0;
    shine = Shine[UV1.x];

    float open = 0.25 + 0.75 * Color.r;
    // Entities get 0.4 on their sides, blocks 0.6 to 0.8; the train is as large as a house and is lit in between, bright towards the sun's side
    float sun = min(1.0, 0.62 + 0.38 * (max(0.0, dot(Light0_Direction, n)) + max(0.0, dot(Light1_Direction, n))) + 0.10 * abs(n.z) + 0.04 * n.y);

    if (UV2.x == 2) {
        lightUv = vec2(float(UV2.y & 127), float((UV2.y >> 7) & 127)) / 8.0;
        // In the shadow of the train: colour b is the place along the piece, a the distance from the middle of the track
        float along = Color.b * 15.94 - 1.0;
        snow = vec4(Color.a * 7.97, 0.0, along, RoofLight.z * smoothstep(0.5, 0.9, n.y) * 0.8);
        float under = smoothstep(RoofLight.x - 0.7, RoofLight.x + 0.7, along) * (1.0 - smoothstep(RoofLight.y - 0.7, RoofLight.y + 0.7, along))
            * (1.0 - smoothstep(1.5, 3.4, Color.a * 7.97));
        lightUv.y *= 1.0 - 0.45 * under;
        shade = vec3(open * sun * (1.0 - 0.45 * under));
    } else {
        bool inside = UV2.x == 1;
        // Thick on everything that faces up under the open sky, blown thin against the running gear and the ends
        float lies = smoothstep(0.55, 0.9, n.y) * smoothstep(0.15, 0.5, Color.g);
        float blown = 0.62 * (1.0 - smoothstep(0.3, 1.9, Position.y)) + 0.56 * smoothstep(3.95, 4.5, Position.y);
        snow = vec4(Position, inside || Position.y < -0.2 ? 0.0 : Lamps.w * max(lies, blown * step(-0.5, n.y)));
        float main_ = Color.b * Lamps.x;
        float red = Color.a * Lamps.y;
        float fire = float(UV1.y) / 255.0 * Lamps.z;
        float lamp = clamp(main_ + red * 0.8 + fire, 0.0, 1.0);

        // World light: sampled at four places along each side and at both ends of the roof
        float t = clamp((Position.z + 7.0) / 4.6667, 0.0, 2.9999);
        int k = int(t);
        vec4 side = mix(SideLight[k], SideLight[k + 1], t - float(k));
        vec2 world = mix(side.zw, side.xy, inside ? clamp(Position.x / 4.4 + 0.5, 0.0, 1.0) : smoothstep(-1.6, 1.6, Position.x));
        vec2 roof = mix(RoofLight.zw, RoofLight.xy, clamp(Position.z / 14.0 + 0.5, 0.0, 1.0));
        world = mix(world, roof, inside ? 0.0 : smoothstep(4.0, 4.6, Position.y));
        float sky = min(levelOf(clamp(Color.g * (inside ? 2.2 : 1.25), 0.0, 1.0)), world.y);
        float block = min(world.x, inside ? levelOf(clamp(Color.g * 2.2, 0.0, 1.0)) : 15.0);
        lightUv = vec2(max(levelOf(lamp), block), sky);

        float form = inside ? 0.86 + 0.14 * n.y : sun;
        shade = vec3(open * form);
        float part = red / max(main_ + red + fire, 1e-3) * clamp(lamp * 3.0, 0.0, 1.0);
        shade *= mix(vec3(1.0), vec3(1.0, 0.32, 0.22), part);
    }

}
