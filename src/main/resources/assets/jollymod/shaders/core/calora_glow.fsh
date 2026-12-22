#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>

// ColorModulator: the blur's step (x, y); z = 1: pick out what is bright instead
uniform sampler2D Sampler0;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    if (ColorModulator.z > 0.5) {
        vec2 px = 1.0 / vec2(textureSize(Sampler0, 0));
        vec3 c = (texture(Sampler0, texCoord + px * vec2(-1.0, -1.0)).rgb + texture(Sampler0, texCoord + px * vec2(1.0, -1.0)).rgb
            + texture(Sampler0, texCoord + px * vec2(-1.0, 1.0)).rgb + texture(Sampler0, texCoord + px * vec2(1.0, 1.0)).rgb) * 0.25;
        float most = max(c.r, max(c.g, c.b)), least = min(c.r, min(c.g, c.b));
        // white walls in the sun are bright too: colour counts for more, so that neon glows and concrete doesn't
        fragColor = vec4(c * smoothstep(0.75, 1.0, most) * (0.25 + 0.95 * (most - least)), 1.0);
        return;
    }
    vec2 d = ColorModulator.xy;
    vec3 c = texture(Sampler0, texCoord).rgb * 0.227;
    c += (texture(Sampler0, texCoord + d * 1.385).rgb + texture(Sampler0, texCoord - d * 1.385).rgb) * 0.316;
    c += (texture(Sampler0, texCoord + d * 3.231).rgb + texture(Sampler0, texCoord - d * 3.231).rgb) * 0.0703;
    fragColor = vec4(c, 1.0);
}
