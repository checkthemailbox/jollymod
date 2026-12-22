#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>
#include <minecraft:sample_lightmap.glsl>

// ModelViewMat: the camera's turn. TextureMat: where this part of the car is, from the camera.
// ModelOffset: block light, sky light, 1 for a dented part. ColorModulator: which way its dents go (x, y, z).
layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec4 Normal; // w: how much it shines, below 0 it glows

uniform sampler2D Sampler2;

layout(location = 0) out vec3 seen;
layout(location = 1) out vec4 paint;
layout(location = 2) out vec3 facing;
layout(location = 3) out float gloss;
layout(location = 4) out vec4 lightMapColor;

void main() {
    vec3 at = Position, n = Normal.xyz;
    if (ModelOffset.z > 0.5) {
        float x = at.x * 11.0, y = at.y * 13.0, z = at.z * 9.0;
        at += ColorModulator.xyz * 0.03 * (1.0 + sin(x + y) * cos(z - y));
        n += vec3(0.35 * cos(x + y) * cos(z - y), 0.0, -0.35 * sin(x + y) * sin(z - y));
    }
    seen = (TextureMat * vec4(at, 1.0)).xyz;
    gl_Position = ProjMat * ModelViewMat * vec4(seen, 1.0);
    facing = mat3(TextureMat) * n;
    paint = Color;
    gloss = Normal.w;
    lightMapColor = sample_lightmap(Sampler2, Normal.w < 0.0 ? ivec2(240, 240) : ivec2(ModelOffset.xy));
}
