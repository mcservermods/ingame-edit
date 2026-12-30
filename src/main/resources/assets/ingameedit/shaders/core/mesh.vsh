#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;

layout(location = 0) out vec4 vertexColor;

void main() {
    #ifdef RENDERPEARL_DEPTH_IS_ZERO_TO_ONE
    gl_Position = vec4(Position, 1.0);
    #else
    gl_Position = vec4(Position.xy, Position.z * 2.0 - 1.0, 1.0);
    #endif
    vertexColor = Color;
}