#version 120

// Pass 2 of the minimal test pack: a glow from the mask of pass 1, haze in the distance and a vignette.

#define GLOW // Glow around bright things
#define HAZE // Pale haze over what is far away
#define VIGNETTE // Darken the corners
#define VIGNETTE_STRENGTH 0.5 // How dark the corners get [0.25 0.5 0.75]

uniform sampler2D colortex0;
uniform sampler2D colortex1;
uniform sampler2D depthtex0;
uniform float viewWidth;
uniform float viewHeight;

varying vec2 texcoord;

/* DRAWBUFFERS:0 */
void main() {
	vec3 color = texture2D(colortex0, texcoord).rgb;
#ifdef GLOW
	vec2 texel = vec2(1.0 / viewWidth, 1.0 / viewHeight);
	vec3 glow = vec3(0.0);
	for (int i = -2; i <= 2; i++) {
		for (int j = -2; j <= 2; j++) {
			glow += texture2D(colortex1, texcoord + vec2(float(i), float(j)) * texel * 3.0).rgb;
		}
	}
	color += glow / 25.0 * 0.6;
#endif
#ifdef HAZE
	float depth = texture2D(depthtex0, texcoord).r;
	color = mix(color, vec3(0.75, 0.85, 1.0), smoothstep(0.997, 1.0, depth) * 0.5);
#endif
#ifdef VIGNETTE
	vec2 centered = texcoord - 0.5;
	centered.x *= viewWidth / viewHeight;
	color *= 1.0 - dot(centered, centered) * VIGNETTE_STRENGTH * 1.5;
#endif
	gl_FragData[0] = vec4(color, 1.0);
}
