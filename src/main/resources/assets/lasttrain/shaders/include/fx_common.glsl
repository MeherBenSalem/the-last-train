// Camera-relative position of a screen point from its depth.
vec3 fx_position(mat4 inverseMatrix, vec2 uv, float depth) {
    vec4 p = inverseMatrix * vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    return p.xyz / p.w;
}

float fx_fog(float dist, float start, float end) {
    float f = clamp((dist - start) / max(end - start, 0.001), 0.0, 1.0);
    return f;
}

// How much of a point lies inside the carriage the camera is in; keeps smoke, rain and mist out of it.
float fx_inside(mat4 toCarriage, vec3 p) {
    vec3 l = (toCarriage * vec4(p, 1.0)).xyz;
    vec3 d = abs(l - vec3(0.0, 2.8, 0.0)) - vec3(2.35, 1.6, 7.95);
    return 1.0 - step(0.0, max(d.x, max(d.y, d.z)));
}

float fx_hash(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}
