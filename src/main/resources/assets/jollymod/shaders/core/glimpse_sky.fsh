#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>

// ModelViewMat: from the screen to the world. ColorModulator: the fog, ModelOffset: the sky above it.
layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

void main() {
    // from one point on the way to another: the view bobs, so it does not start at the camera
    vec4 near = ModelViewMat * vec4(texCoord * 2.0 - 1.0, 0.5, 1.0), far = ModelViewMat * vec4(texCoord * 2.0 - 1.0, 0.05, 1.0);
    float up = normalize(far.xyz / far.w - near.xyz / near.w).y;
    fragColor = vec4(mix(ColorModulator.rgb, ModelOffset, smoothstep(0.02, 0.8, up)), 0.0); // no land here
}
