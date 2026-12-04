#version 120

// Minimal test pack for PvPClient's shader pack support: a full-screen pass with the usual fixed-function inputs.

varying vec2 texcoord;

void main() {
	gl_Position = ftransform();
	texcoord = gl_MultiTexCoord0.st;
}
