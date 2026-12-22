#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:light.glsl>
#include <minecraft:fog.glsl>

layout(location = 0) in vec3 seen;
layout(location = 1) in vec4 paint;
layout(location = 2) in vec3 facing;
layout(location = 3) in float gloss;
layout(location = 4) in vec4 lightMapColor;

layout(location = 0) out vec4 fragColor;

const vec3 SUN = vec3(0.349, 0.848, 0.399);

// the same mirror as CarMesh.shine
void main() {
    vec3 n = normalize(facing), eye = -normalize(seen);
    vec4 color = paint;
    if (gloss > 0.0) {
        float d = dot(n, eye), edge = 1.0 - clamp(d, 0.0, 1.0);
        float mirror = gloss * (0.08 + 0.62 * edge * edge * edge * edge);
        float sky = clamp((2.0 * d * n.y - eye.y) * 2.5 + 0.4, 0.0, 1.0);
        float sun = max(0.0, 2.0 * d * dot(n, SUN) - dot(eye, SUN) - 0.8);
        sun = gloss * sun * sun * 13.75;
        color.rgb = min(vec3(1.0), mix(color.rgb, vec3(70.0 + 130.0 * sky, 72.0 + 148.0 * sky, 76.0 + 172.0 * sky) / 255.0, mirror) + vec3(1.0, 0.98, 0.92) * sun);
        color.a += (1.0 - color.a) * min(1.0, mirror + sun);
    }
    color = minecraft_mix_light(Light0_Direction, Light1_Direction, gloss < 0.0 ? vec3(0.0, 1.0, 0.0) : n, color) * lightMapColor;
    fragColor = apply_fog(color, fog_spherical_distance(seen), fog_cylindrical_distance(seen), FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
}
