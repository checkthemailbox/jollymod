#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

// TextureMat's rows: its foot from the camera; to the right, and how wide; how long it has been there, and how high
layout(location = 0) out vec2 place;
layout(location = 1) out vec2 size;

void main() {
    mat4 m = transpose(TextureMat);
    int i = gl_VertexIndex;
    vec2 corner = vec2(i == 1 || i == 2 || i == 4 ? 1.0 : 0.0, i == 2 || i == 4 || i == 5 ? 1.0 : 0.0);
    size = vec2(m[1].w, m[2].w);
    place = corner * size;
    gl_Position = ProjMat * ModelViewMat * vec4(m[0].xyz + m[1].xyz * (corner.x - 0.5) * size.x + vec3(0.0, corner.y * size.y, 0.0), 1.0);
}
