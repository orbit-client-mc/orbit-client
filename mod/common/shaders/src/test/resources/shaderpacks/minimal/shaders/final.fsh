#version 120

// Last pass of the minimal test pack: what is in colortex0 goes to the screen.

uniform sampler2D colortex0;

varying vec2 texcoord;

void main() {
	gl_FragColor = vec4(texture2D(colortex0, texcoord).rgb, 1.0);
}
