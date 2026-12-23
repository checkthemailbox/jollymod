#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;

layout(location = 0) in vec2 place;
layout(location = 1) in vec2 size;

layout(location = 0) out vec4 fragColor;

void main() {
    mat4 m = transpose(TextureMat);
    vec3 color = m[0].w > 0.5 ? texelFetch(Sampler0, ivec2(gl_FragCoord.xy), 0).rgb : ColorModulator.rgb;
    // a thin edge of light, in pixels like everything there
    vec2 pixel = (floor(place * 16.0) + 0.5) / 16.0;
    float edge = min(min(pixel.x, size.x - pixel.x), min(pixel.y, size.y - pixel.y));
    float flicker = 0.75 + 0.25 * sin(m[2].x * 0.35 + (pixel.x + pixel.y) * 9.0);
    fragColor = vec4(mix(color, vec3(0.92, 0.96, 1.0), clamp(1.0 - edge / 0.09, 0.0, 1.0) * flicker), 1.0);
}
