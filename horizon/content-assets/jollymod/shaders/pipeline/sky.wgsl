const WIDE: i32 = 1024;
const HIGH: i32 = 512;

fn texel(x: i32, y: i32) -> vec3<f32> {
    let i = clamp(y, 0, HIGH - 1) * WIDE + (x + WIDE) % WIDE;
    let c = u32(sky[i / 4][i % 4]);
    return pow(vec3(f32(c & 255u), f32(c >> 8u & 255u), f32(c >> 16u & 255u)) / 255.0, vec3(2.2));
}

fn pipeline_fragment(input: PipelineInput) -> vec4<f32> {
    let ray = normalize(input.position - frame.eye);
    let at = vec2(atan2(-ray.x, ray.z) / 6.2831853 * f32(WIDE), acos(clamp(ray.y, -1.0, 1.0)) / 3.1415927 * f32(HIGH)) - 0.5;
    let low = floor(at);
    let part = at - low;
    let i = vec2<i32>(low);
    let above = mix(texel(i.x, i.y), texel(i.x + 1, i.y), part.x);
    let below = mix(texel(i.x, i.y + 1), texel(i.x + 1, i.y + 1), part.x);
    return vec4(mix(above, below, part.y), 1.0);
}
