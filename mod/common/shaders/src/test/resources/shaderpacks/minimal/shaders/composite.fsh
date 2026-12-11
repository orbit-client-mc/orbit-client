#version 120

// Pass 1 of the minimal test pack: tints the picture and writes a mask of its bright parts to colortex1.

#define TINT // Tint the picture teal
#define TINT_STRENGTH 0.35 // How strong the tint is [0.15 0.35 0.6]

uniform sampler2D colortex0;

varying vec2 texcoord;

/* DRAWBUFFERS:01 */
void main() {
	vec3 color = texture2D(colortex0, texcoord).rgb;
#ifdef TINT
	color = mix(color, color * vec3(0.55, 1.0, 0.95), TINT_STRENGTH * 2.0);
#endif
	float brightness = dot(color, vec3(0.299, 0.587, 0.114));
	gl_FragData[0] = vec4(color, 1.0);
	gl_FragData[1] = vec4(vec3(max(brightness - 0.8, 0.0) * 5.0), 1.0);
}
