#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;

layout(location = 0) in vec4 paint;
layout(location = 1) in vec2 texCoord0;
layout(location = 2) in float hidden;
layout(location = 3) in vec3 seen;

layout(location = 0) out vec4 fragColor;

void main() {
    if (hidden < 0.0) discard;
    vec4 color = texture(Sampler0, texCoord0) * paint;
    if (color.a < 0.1) discard;
    vec4 air = transpose(TextureMat)[1];
    float fog = smoothstep(air.x, air.y, max(length(seen.xz), abs(seen.y)));
    fragColor = vec4(mix(color.rgb, ColorModulator.rgb, fog), mix(color.a, 1.0, fog));
}
