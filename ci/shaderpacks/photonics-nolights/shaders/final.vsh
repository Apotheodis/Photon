#version 330 compatibility
in vec2 texcoord;
out vec2 v_texcoord;
void main(){ v_texcoord = texcoord; gl_Position = vec4(texcoord*2.0-1.0, 0.0, 1.0); }
