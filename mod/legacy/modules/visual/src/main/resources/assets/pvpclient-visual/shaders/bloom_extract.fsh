#version 120

// Bloom, step 1: half-resolution copy of the bright parts (soft threshold, so it fades in).
uniform sampler2D source;
uniform vec2 texel;
uniform float threshold;

varying vec2 texCoord;

void main() {
	vec2 offset = texel * 0.5;
	vec3 colour = 0.25 * (texture2D(source, texCoord + vec2(-offset.x, -offset.y)).rgb
		+ texture2D(source, texCoord + vec2(offset.x, -offset.y)).rgb
		+ texture2D(source, texCoord + vec2(-offset.x, offset.y)).rgb
		+ texture2D(source, texCoord + vec2(offset.x, offset.y)).rgb);

	float brightness = max(colour.r, max(colour.g, colour.b));
	float knee = threshold * 0.5;
	float soft = clamp(brightness - threshold + knee, 0.0, 2.0 * knee);
	soft = soft * soft / (4.0 * knee + 0.0001);
	float keep = max(soft, brightness - threshold) / max(brightness, 0.0001);
	gl_FragColor = vec4(colour * keep, 1.0);
}
