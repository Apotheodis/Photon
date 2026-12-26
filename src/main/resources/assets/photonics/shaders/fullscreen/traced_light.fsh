#version 450

// Fullscreen composite. Samples the per-section light buffer written by the
// compute pass and blends it onto the main color target. The section index is
// derived from the fragment's world position, reconstructed from the depth
// sample and the inverse view-projection matrix passed as a uniform.
layout(location = 0) in vec2 vUV;

layout(set = 0, binding = 0) uniform sampler2D uDepth;
layout(set = 0, binding = 1) readonly buffer SectionLight { vec4 sectionLight[]; };
layout(set = 0, binding = 2) uniform UniformBuffer {
    mat4 invViewProj;
    vec4 cameraPos;
    vec4 screenParams;
} frames;

layout(location = 0) out vec4 outColor;

const uint GRID_WIDTH = 64u;
const uint GRID_HEIGHT = 64u;
const uint GRID_DEPTH = 64u;

void main() {
    float depth = texture(uDepth, vUV).r;
    vec4 clip = vec4(vUV * 2.0 - 1.0, depth, 1.0);
    vec4 world = frames.invViewProj * clip;
    vec3 pos = world.xyz / world.w;

    ivec3 section = ivec3(floor((pos - frames.cameraPos.xyz) / 16.0))
        + ivec3(int(GRID_WIDTH) / 2, int(GRID_HEIGHT) / 2, int(GRID_DEPTH) / 2);
    if (section.x < 0 || section.y < 0 || section.z < 0
        || section.x >= int(GRID_WIDTH) || section.y >= int(GRID_HEIGHT) || section.z >= int(GRID_DEPTH)) {
        outColor = vec4(0.0);
        return;
    }
    uint index = (uint(section.y) * GRID_WIDTH + uint(section.x)) * GRID_DEPTH + uint(section.z);
    outColor = vec4(sectionLight[index].rgb, 1.0);
}
