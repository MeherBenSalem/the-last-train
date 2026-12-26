#version 150

#moj_import <lasttrain:fx_common.glsl>

uniform sampler2D Sampler3;
uniform mat4 InvMat;
uniform vec2 ScreenSize;
uniform vec3 Horizon;
uniform vec3 Zenith;
uniform vec4 Sun;    // direction, strength
uniform vec4 Moon;   // direction, strength
uniform vec4 Air;    // cloud cover, stars, haze, wind
uniform vec2 Drift;
uniform vec4 Flash;  // direction of the lightning, strength

out vec4 fragColor;

float clouds(vec2 p) {
    // Snapped to a coarse grid so that cloud edges have the same grain as the block world.
    p = floor(p * 96.0) / 96.0;
    float n = texture(Sampler3, p * 0.21 + Drift * 0.6).r * 0.5 + texture(Sampler3, p * 0.53 + Drift).g * 0.3
        + texture(Sampler3, p * 1.31 + Drift * 1.4).b * 0.2;
    return n;
}

void main() {
    vec2 uv = gl_FragCoord.xy / ScreenSize;
    vec4 q = InvMat * vec4(uv * 2.0 - 1.0, 1.0, 1.0);
    vec3 d = normalize(q.xyz / q.w);
    float up = max(d.y, 0.0);
    float toSun = max(dot(d, Sun.xyz), 0.0);
    float toMoon = max(dot(d, Moon.xyz), 0.0);

    vec3 sky = mix(Horizon, Zenith, smoothstep(0.0, 0.62, pow(up, 0.72)));
    // Low sun: a wide warm band along the horizon that deepens towards the light.
    float low = 1.0 - smoothstep(0.0, 0.45, abs(Sun.y));
    vec3 sunTint = mix(vec3(1.0, 0.93, 0.80), vec3(1.0, 0.56, 0.22), low);
    sky += sunTint * Sun.w * (pow(toSun, 6.0) * 0.30 * exp(-up * 3.0) + pow(toSun, 48.0) * 0.38);

    if (Air.y > 0.0 && d.y > 0.0) {
        vec2 cell = floor(d.xz / (abs(d.y) + 0.35) * 190.0);
        float h = fx_hash(cell);
        sky += vec3(0.75, 0.85, 1.0) * step(0.9965, h) * (0.3 + 0.7 * fx_hash(cell + 7.0)) * Air.y * smoothstep(0.05, 0.4, d.y);
    }
    // Sun and moon are square, as in the rest of this world.
    vec3 side = normalize(cross(vec3(0.0, 0.0, 1.0), Sun.xyz));
    vec2 onSun = vec2(d.z, dot(d, side));
    float disc = step(max(abs(onSun.x), abs(onSun.y)), 0.052) * step(0.0, dot(d, Sun.xyz));
    vec3 mside = normalize(cross(vec3(0.0, 1.0, 0.0), Moon.xyz));
    vec2 onMoon = vec2(dot(d, mside), dot(d, cross(Moon.xyz, mside))) / 0.036;
    float moonDisc = step(max(abs(onMoon.x), abs(onMoon.y)), 1.0) * step(0.0, dot(d, Moon.xyz));
    float crater = 0.72 + 0.28 * step(0.42, fx_hash(floor(onMoon * 4.0) + 3.0));

    float cover = 0.0;
    float body = 0.0;
    if (d.y > 0.012) {
        vec2 p = d.xz / (d.y + 0.12);
        body = clouds(p);
        cover = smoothstep(1.02 - Air.x * 0.95, 1.12 - Air.x * 0.62, body + 0.18) * smoothstep(0.012, 0.16, d.y);
    }
    vec3 cloud = mix(Zenith * 1.25 + Horizon * 0.10, Horizon * 0.85, smoothstep(0.35, 0.75, body));
    cloud += sunTint * Sun.w * (pow(toSun, 5.0) * 0.55 + 0.10) * smoothstep(0.75, 0.35, body);
    float toFlash = max(dot(d, Flash.xyz), 0.0);
    vec3 flash = vec3(0.70, 0.80, 1.0) * Flash.w * (0.10 + pow(toFlash, 5.0) * 0.9);
    cloud += flash * (0.35 + body);
    sky += flash * 0.35;
    sky += sunTint * disc * Sun.w * 1.2;
    sky += vec3(0.80, 0.88, 1.0) * Moon.w * (moonDisc * crater * 0.85 + pow(toMoon, 220.0) * 0.18 + pow(toMoon, 14.0) * 0.05);
    sky = mix(sky, cloud, cover * 0.94);
    sky += sunTint * disc * Sun.w * 0.5 * (1.0 - cover * 0.6);
    // Haze hides the lower sky, so the end of the terrain never shows.
    float haze = clamp(exp(-up * mix(16.0, 2.2, Air.z)), 0.0, 1.0);
    sky = mix(sky, Horizon + sunTint * Sun.w * pow(toSun, 9.0) * 0.32 + flash * 0.15, haze);
    sky += (fx_hash(gl_FragCoord.xy) - 0.5) / 255.0;
    fragColor = vec4(sky, 1.0);
}
