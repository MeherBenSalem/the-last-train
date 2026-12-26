#version 150

#moj_import <lasttrain:fx_common.glsl>

// The film look of a zone: muted colours, tinted shadows, darker corners, a little grain.
uniform sampler2D Sampler0;
uniform vec2 ScreenSize;
uniform vec4 Grade;   // saturation, contrast, vignette, grain
uniform vec3 Shadow;  // colour that dark parts lean towards
uniform float Time;

out vec4 fragColor;

void main() {
    vec2 uv = gl_FragCoord.xy / ScreenSize;
    vec3 c = texture(Sampler0, uv).rgb;
    float l = dot(c, vec3(0.30, 0.59, 0.11));
    // Greens give up most: grass and leaves must not glow in a dying world. Lamps and fire keep their colour.
    float green = clamp((c.g - max(c.r, c.b)) * 5.0, 0.0, 1.0);
    float warm = clamp((c.r - c.b) * 2.0, 0.0, 1.0) * smoothstep(0.35, 0.8, c.r);
    float keep = mix(mix(Grade.x, Grade.x * 0.62, green), 1.0, warm);
    c = mix(vec3(l), c, keep);
    c = mix(c, c * c * (3.0 - 2.0 * c), Grade.y);
    c += Shadow * (1.0 - smoothstep(0.0, 0.35, l)) * 0.10;
    vec2 q = uv * 2.0 - 1.0;
    c *= 1.0 - Grade.z * smoothstep(0.45, 1.9, dot(q, q));
    c += (fx_hash(floor(gl_FragCoord.xy * 0.5) + Time) - 0.5) * Grade.w * (0.4 + 0.6 * (1.0 - l));
    fragColor = vec4(c, 1.0);
}
