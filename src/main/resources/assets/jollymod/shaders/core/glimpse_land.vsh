#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

// ModelViewMat: the camera's turn. ModelOffset: from the camera to the middle of the land.
// TextureMat's rows: which way is behind the hole, and how far in front of it things may be; where the fog begins and ends, how bright the sky is.
layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec2 UV0;
layout(location = 3) in ivec2 UV2;

layout(location = 0) out vec4 paint;
layout(location = 1) out vec2 texCoord0;
layout(location = 2) out float hidden;
layout(location = 3) out vec3 seen;

float bright(float light) {
    light = clamp(light / 240.0, 0.0, 1.0);
    return light / (4.0 - 3.0 * light);
}

void main() {
    vec4 plane = transpose(TextureMat)[0], air = transpose(TextureMat)[1];
    seen = Position + ModelOffset;
    gl_Position = ProjMat * ModelViewMat * vec4(seen, 1.0);
    hidden = dot(Position, plane.xyz) + plane.w;
    float lamp = bright(float(UV2.x));
    vec3 light = vec3(0.04) + bright(float(UV2.y)) * mix(vec3(0.5, 0.6, 1.0) * air.z, vec3(1.0), air.z) + lamp * vec3(1.0, 0.85 * lamp + 0.15 * lamp * lamp, 0.6 * lamp * lamp + 0.1);
    paint = vec4(Color.rgb * min(light, vec3(1.0)), Color.a);
    texCoord0 = UV0;
}
