#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;

layout(location = 0) out vec4 fragColor;

void main() {
    vec4 color = texelFetch(Sampler0, ivec2(gl_FragCoord.xy), 0);
    // the real sky is there before the land, and comes through bit by bit
    fragColor = vec4(color.rgb, ColorModulator.a * (color.a < 0.004 ? 1.0 - ModelOffset.x : 1.0));
}
