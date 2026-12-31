#version 330
#extension GL_ARB_separate_shader_objects : require

// Overworld Post / recipient picker. The client supplies the shader libraries
// and the text pipeline bindings. All layout values below are in GUI pixels.
#include <minecraft:projection.glsl>
#include <minecraft:dynamictransforms.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec2 UV0;
layout(location = 2) out vec4 vertexColor;
layout(location = 3) out vec2 texCoord0;

#ifdef AFFECTED_BY_FOG_AND_LIGHT
#include <minecraft:sample_lightmap.glsl>
#include <minecraft:fog.glsl>

layout(location = 3) in ivec2 UV2;
uniform sampler2D Sampler2;
layout(location = 0) out float sphericalVertexDistance;
layout(location = 1) out float cylindricalVertexDistance;
#else

// Stationery assigns codes 96..101 to List, Back, the divider, the hint
// and two empty rows. Each rectangle is (left, top, width, height).
const vec4 controls[6] = vec4[6](
    vec4(-81, 58,  72, 18),
    vec4(  9, 58,  72, 18),
    vec4( -9, 58,  18, 18),
    vec4(-81,-37, 162, 18),
    vec4(-81, 17, 162, 18),
    vec4(-81, 35, 162, 18)
);

vec4 recipientRect(int code) {
    if (code >= 96) return controls[code - 96];

    int column = code & 31;
    int top = 18 * (code >> 5) - 1;
    if (column == 0) return vec4(-81, top, 162, 18);
    return vec4(-63 + (column - 1) * 6, top + 6, 8, 8);
}

vec2 tooltipPosition() {
    // The private font places its tagged glyphs far below the visible GUI.
    // An ordinary tooltip (even one with the same colour) stays in place.
    if (Position.y < 8192.0) return Position.xy;
    ivec3 tint = ivec3(Color.rgb * 255.0 + 0.5);
    if (tint.r != 13 || tint.g != 225 || tint.b > 101) return Position.xy;

    vec4 rect = recipientRect(tint.b);
    // The 256-pixel atlas insets each corner a fraction of a texel.
    // Detect the right and bottom edges without assuming a vertex order.
    vec2 corner = floor(fract(256.0 * UV0) + 0.5);
    vec2 scale = abs(vec2(ProjMat[0].x, ProjMat[1].y));
    vec2 pixels = ceil(vec2(2.0) / scale - 0.001);
    vertexColor = vec4(1.0);
    return floor(pixels * 0.5) + rect.xy + corner * rect.zw;
}
#endif

void main() {
    vec4 local = vec4(Position, 1.0);
    vertexColor = Color;
    texCoord0 = UV0;
#ifdef AFFECTED_BY_FOG_AND_LIGHT
    // World text always follows the client's lighting and fog conventions.
    sphericalVertexDistance = fog_spherical_distance(local.xyz);
    cylindricalVertexDistance = fog_cylindrical_distance(local.xyz);
    vertexColor = sample_lightmap(Sampler2, UV2) * Color;
#else
    local.xy = tooltipPosition();
#endif
    vec4 view = ModelViewMat * local;
    gl_Position = ProjMat * view;
}
