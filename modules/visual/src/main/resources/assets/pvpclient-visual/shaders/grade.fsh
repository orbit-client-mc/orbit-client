#version 120

// Colour and tone: temperature and tint, brightness, contrast, gamma, saturation and vibrance, in that order.
// Every value is neutral at its default (0, or 1 for the multipliers), so an untouched setting changes nothing.
uniform sampler2D source;
uniform float brightness;  // added, -0.5 .. 0.5
uniform float contrast;    // 0.5 .. 1.5
uniform float gamma;       // 0.5 .. 2.0
uniform float saturation;  // 0 .. 2
uniform float vibrance;    // 0 .. 1, boosts the colours that are least saturated
uniform float temperature; // -1 (cold) .. 1 (warm)
uniform float tint;        // -1 (green) .. 1 (magenta)

varying vec2 texCoord;

const vec3 LUMA = vec3(0.2126, 0.7152, 0.0722);

void main() {
	vec3 colour = texture2D(source, texCoord).rgb;

	colour.r *= 1.0 + 0.25 * temperature;
	colour.b *= 1.0 - 0.25 * temperature;
	colour.g *= 1.0 - 0.2 * tint;
	colour.rb *= 1.0 + 0.1 * tint;

	colour += brightness;
	colour = (colour - 0.5) * contrast + 0.5;
	colour = pow(max(colour, vec3(0.0)), vec3(1.0 / gamma));

	float luma = dot(colour, LUMA);
	colour = mix(vec3(luma), colour, saturation);
	float spread = max(colour.r, max(colour.g, colour.b)) - min(colour.r, min(colour.g, colour.b));
	colour = mix(vec3(luma), colour, 1.0 + vibrance * (1.0 - spread));

	gl_FragColor = vec4(clamp(colour, 0.0, 1.0), 1.0);
}
