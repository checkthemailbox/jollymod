#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:globals.glsl>

// ModelViewMat: from the world (seen from the camera) to the screen; TextureMat: back. ColorModulator: where the sun or moon is, and how much day it is.
uniform sampler2D Sampler0; // the picture
uniform sampler2D Sampler1; // its depth: 1 near, 0 the sky
uniform sampler2D Sampler2; // the glow

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

vec3 at(vec2 uv, float depth) {
    vec4 p = TextureMat * vec4(uv * 2.0 - 1.0, depth, 1.0);
    return p.xyz / p.w;
}

vec3 onScreen(vec3 p) { // z: 1 if it is in front of the camera
    vec4 s = ModelViewMat * vec4(p, 1.0);
    return vec3(s.xy / s.w * 0.5 + 0.5, s.w > 0.05 ? 1.0 : 0.0);
}

bool outside(vec2 uv) {
    return uv.x < 0.0 || uv.y < 0.0 || uv.x > 1.0 || uv.y > 1.0;
}

// walks a ray over the picture; how far along it something is in the way, or -1
float walk(vec3 from, vec3 way, float reach, int steps, float jitter, float thick, out vec2 hit) {
    for (int i = 0; i < steps; i++) {
        float t = (float(i) + jitter) / float(steps);
        t = reach * t * t + 0.06;
        vec3 p = from + way * t, s = onScreen(p);
        if (s.z < 0.5 || outside(s.xy)) return -1.0;
        float d = textureLod(Sampler1, s.xy, 0.0).r;
        if (d <= 0.0) continue;
        float behind = length(p) - length(at(s.xy, d));
        if (behind > 0.02 + 0.004 * length(p) && behind < thick + t * 0.25) {
            // back and forth to the very spot, or mirrors would crawl while you walk
            float before = float(max(i - 1, 0)) + jitter, near = reach * before * before / float(steps * steps) + 0.06, beyond = t;
            for (int k = 0; k < 6; k++) {
                float middle = (near + beyond) * 0.5;
                p = from + way * middle;
                s = onScreen(p);
                d = textureLod(Sampler1, s.xy, 0.0).r;
                if (d > 0.0 && length(p) - length(at(s.xy, d)) > 0.0) beyond = middle;
                else near = middle;
            }
            hit = onScreen(from + way * beyond).xy;
            return beyond;
        }
    }
    return -1.0;
}

// waves: many small swells, each a little shorter, faster and turned from the last, that push each other along
float waves(vec2 w, float t, int many) {
    float height = 0.0, sum = 0.0, size = 1.0, wide = 0.42, turn = 0.6;
    for (int i = 0; i < many; i++) {
        vec2 way = vec2(cos(turn), sin(turn));
        float a = dot(way, w) * wide + t * sqrt(wide) * 1.9, crest = exp(sin(a) - 1.0);
        w -= way * crest * cos(a) * size * 0.22 / wide * 0.42;
        height += crest * size;
        sum += size;
        size *= 0.78;
        wide *= 1.27;
        turn += 2.3;
    }
    return height / sum;
}

float grain(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    vec4 h = fract(sin(vec4(dot(i, vec2(12.99, 78.23)), dot(i + vec2(1.0, 0.0), vec2(12.99, 78.23)), dot(i + vec2(0.0, 1.0), vec2(12.99, 78.23)), dot(i + 1.0, vec2(12.99, 78.23)))) * 43758.55);
    return mix(mix(h.x, h.y, f.x), mix(h.z, h.w, f.x), f.y);
}

void main() {
    vec3 color = texture(Sampler0, texCoord).rgb;
    float depth = textureLod(Sampler1, texCoord, 0.0).r, day = ColorModulator.w;
    vec3 sun = normalize(ColorModulator.xyz);
    float jitter = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
    vec3 light = pow(color, vec3(2.2));
    vec3 warm = mix(vec3(1.0, 0.55, 0.28), vec3(1.0, 0.95, 0.86), smoothstep(0.05, 0.5, sun.y));

    if (depth > 0.0) {
        vec3 p = at(texCoord, depth);
        float far = length(p);
        vec2 px = 1.0 / vec2(textureSize(Sampler1, 0));
        // the flatter of both neighbours each way, so that edges don't bend it
        vec3 r = at(texCoord + vec2(px.x, 0.0), textureLod(Sampler1, texCoord + vec2(px.x, 0.0), 0.0).r) - p, l = p - at(texCoord - vec2(px.x, 0.0), textureLod(Sampler1, texCoord - vec2(px.x, 0.0), 0.0).r);
        vec3 u = at(texCoord + vec2(0.0, px.y), textureLod(Sampler1, texCoord + vec2(0.0, px.y), 0.0).r) - p, d = p - at(texCoord - vec2(0.0, px.y), textureLod(Sampler1, texCoord - vec2(0.0, px.y), 0.0).r);
        vec3 n = normalize(cross(dot(r, r) < dot(l, l) ? r : l, dot(u, u) < dot(d, d) ? u : d));
        if (dot(n, p) > 0.0) n = -n;

        // shade where little light gets in
        float shade = 0.0;
        for (int i = 0; i < 10; i++) {
            float a = (float(i) + jitter) * 2.39996, z = (float(i) + 0.5) / 10.0, q = sqrt(1.0 - z * z);
            vec3 way = vec3(cos(a) * q, sin(a) * q, z);
            way = normalize(way + n * 1.05);
            if (dot(way, n) < 0.0) way = -way;
            float size = 0.25 + 1.1 * fract(float(i) * 0.618 + jitter);
            vec3 o = p + n * (0.02 + far * 0.002) + way * size, s = onScreen(o);
            float there = textureLod(Sampler1, s.xy, 0.0).r;
            if (there <= 0.0 || outside(s.xy)) continue;
            float gap = length(o) - length(at(s.xy, there));
            shade += gap > 0.03 && gap < 2.0 ? 1.0 - gap * 0.5 : 0.0;
        }
        light *= 1.0 - 0.75 * (shade / 10.0) * (1.0 - smoothstep(60.0, 120.0, far));

        // shadows of the sun
        float faces = dot(n, sun), lit = smoothstep(0.0, 0.15, faces);
        vec2 hit;
        if (lit > 0.0 && far < 140.0 && walk(p + n * (0.04 + far * 0.003), sun, 14.0, 22, jitter, 1.2, hit) > 0.0) lit *= 0.1;
        float power = mix(0.12, 1.0, day);
        light *= mix(vec3(1.0), mix(vec3(0.62, 0.68, 0.86), warm * 1.3, lit), power * (1.0 - smoothstep(110.0, 200.0, far)));

        // mirrors: water, and a little on the streets
        float y = p.y + float(CameraBlockPos.y) - CameraOffset.y;
        float slack = 0.03 + far * 0.0006;
        bool sea = y < 63.4, water = n.y > 0.85 && abs(y - (sea ? 62.89 : 63.89)) < slack && color.b > color.r * 1.08, street = n.y > 0.95 && !water && abs(y - 64.0) < 0.03 + far * 0.0004 && max(color.r, max(color.g, color.b)) < 0.45;
        if (water || street) {
            vec3 m = vec3(0.0, 1.0, 0.0), eye = normalize(p);
            float foam = 0.0, crest = 0.0;
            if (water) {
                vec2 w = p.xz + vec2(CameraBlockPos.xz & 1023) - CameraOffset.xz; // small numbers stay exact
                float t = GameTime * 1200.0, tall = (sea ? 0.55 : 0.09) * (1.0 - 0.75 * smoothstep(40.0, 160.0, far)), step = 0.05 + far * 0.004;
                int many = far < 25.0 ? 14 : far < 70.0 ? 10 : 6;
                // waves stand up: what is seen is the slope that faces the eye
                float h = waves(w, t, 6);
                w += eye.xz / max(0.18, -eye.y) * (h - 0.5) * tall * -0.5;
                crest = waves(w, t, many);
                float hx = waves(w + vec2(step, 0.0), t, many), hz = waves(w + vec2(0.0, step), t, many);
                m = normalize(vec3((crest - hx) * tall / step, 1.0, (crest - hz) * tall / step));
                // foam: where something stands in the water or the beach begins, washing in and out
                float close = 0.0;
                for (int i = 0; i < 8; i++) {
                    float a = float(i) * 0.7854 + jitter * 0.7, r = 0.35 + 0.35 * float(i % 3);
                    vec3 o = p + vec3(cos(a) * r, 0.0, sin(a) * r), s = onScreen(o);
                    float there = textureLod(Sampler1, s.xy, 0.0).r;
                    if (there <= 0.0 || s.z < 0.5 || outside(s.xy)) continue;
                    vec3 q = at(s.xy, there);
                    if (length(q - o) < 1.6 && q.y - p.y > 0.06) close += 1.0 - r * 0.6;
                }
                float lace = grain(w * 3.1 + t * 0.25) * 0.6 + grain(w * 7.3 - t * 0.4) * 0.4;
                foam = smoothstep(0.45, 0.75, lace + min(close * 0.22, 0.6) * (0.75 + 0.35 * sin(t * 1.3 + grain(w * 0.5) * 5.0)) - 0.16);
                foam *= min(1.0, close);
                if (sea) foam = max(foam, smoothstep(0.62, 0.8, crest) * smoothstep(0.45, 0.7, lace) * 0.6 * (1.0 - smoothstep(60.0, 120.0, far)));
                // what lies under it is bent, and light gathers in lines on the bottom
                vec2 bent = texCoord + m.xz * 0.035 / (1.0 + far * 0.08);
                float under = textureLod(Sampler1, bent, 0.0).r;
                if (!outside(bent) && under > 0.0 && abs(at(bent, under).y - p.y) < 0.15) light *= pow(texture(Sampler0, bent).rgb, vec3(2.2)) / max(pow(color, vec3(2.2)), vec3(0.004));
                float net = abs(grain(w * 1.9 + t * 0.5) - grain(w * 2.3 - t * 0.6 + 7.0));
                light *= 1.0 + (sea ? 0.35 : 0.7) * day * smoothstep(0.12, 0.0, net) * (1.0 - smoothstep(20.0, 50.0, far));
                light = mix(light, light * vec3(0.35, 0.85, 1.0) + vec3(0.0, 0.05, 0.06) * day, sea ? 0.55 : 0.2);
                light += vec3(0.02, 0.16, 0.14) * day * max(0.0, crest - 0.35) * (sea ? 1.0 : 0.2); // the sun through the crests
            }
            vec3 way = reflect(eye, m);
            way.y = abs(way.y);
            float fresnel = pow(1.0 - clamp(-dot(eye, m), 0.0, 1.0), water ? 3.0 : 4.0);
            vec3 sky = mix(vec3(0.02, 0.025, 0.06), mix(vec3(0.75, 0.62, 0.55), vec3(0.2, 0.42, 0.85), clamp(way.y * 2.0, 0.0, 1.0)), day);
            float t = walk(p + vec3(0.0, 0.03, 0.0), way, 70.0, 28, jitter, 2.5, hit);
            vec2 rim = min(hit, 1.0 - hit);
            vec3 seen = t > 0.0 ? mix(sky, pow(texture(Sampler0, hit).rgb, vec3(2.2)), smoothstep(0.0, 0.08, min(rim.x, rim.y))) : sky;
            if (water) {
                light = mix(light, seen, 0.06 + 0.8 * fresnel) + warm * mix(0.25, 1.0, day) * pow(max(0.0, dot(way, sun)), mix(420.0, 120.0, smoothstep(10.0, 90.0, far))) * 5.0;
                light = mix(light, mix(vec3(0.06, 0.07, 0.1), vec3(0.85, 0.9, 0.92), day), foam * 0.85);
            }
            else light += seen * fresnel * mix(0.55, 0.25, day) * (t > 0.0 ? 1.0 : 0.4);
        }
    }

    // beams from the sun, where it is in the picture
    vec3 s = onScreen(sun * 1000.0);
    if (s.z > 0.5 && sun.y > -0.02 && !outside(s.xy * 0.6 + 0.2)) {
        float open = 0.0;
        for (int i = 0; i < 24; i++) {
            vec2 uv = mix(texCoord, s.xy, (float(i) + jitter) / 24.0);
            if (!outside(uv) && textureLod(Sampler1, uv, 0.0).r <= 0.0) open += 1.0;
        }
        vec2 off = (texCoord - s.xy) * vec2(ScreenSize.x / ScreenSize.y, 1.0);
        light += warm * (open / 24.0) * exp(-dot(off, off) * 5.0) * mix(0.03, 0.3, day);
    }

    light += pow(texture(Sampler2, texCoord).rgb, vec3(1.6)) * 2.2;

    // film: softer highlights, blue in the dark and gold in the light
    light *= 1.12;
    light = light * (2.51 * light + 0.03) / (light * (2.43 * light + 0.59) + 0.14) * 1.12;
    color = pow(clamp(light, 0.0, 1.0), vec3(1.0 / 2.2));
    float grey = dot(color, vec3(0.299, 0.587, 0.114));
    color = mix(vec3(grey), color, 1.12);
    color += mix(vec3(0.0, 0.008, 0.022), vec3(0.02, 0.008, -0.014), smoothstep(0.1, 0.8, grey));
    vec2 c = texCoord - 0.5;
    color *= 1.0 - dot(c, c) * 0.35;
    fragColor = vec4(color + (jitter - 0.5) / 255.0, 1.0);
}
