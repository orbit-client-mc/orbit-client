#version 120

// Contrast-adaptive sharpening: sharpens more where local contrast is low, so edges do not ring.
uniform sampler2D source;
uniform vec2 texel;
uniform float sharpness;

varying vec2 texCoord;

void main() {
	vec3 north = texture2D(source, texCoord + vec2(0.0, texel.y)).rgb;
	vec3 west = texture2D(source, texCoord - vec2(texel.x, 0.0)).rgb;
	vec3 centre = texture2D(source, texCoord).rgb;
	vec3 east = texture2D(source, texCoord + vec2(texel.x, 0.0)).rgb;
	vec3 south = texture2D(source, texCoord - vec2(0.0, texel.y)).rgb;

	vec3 low = min(centre, min(min(north, south), min(west, east)));
	vec3 high = max(centre, max(max(north, south), max(west, east)));
	// Headroom before clipping, relative to the brightest neighbour.
	vec3 amount = sqrt(clamp(min(low, 1.0 - high) / max(high, vec3(0.0001)), 0.0, 1.0));
	vec3 weight = amount * (-1.0 / mix(8.0, 5.0, sharpness));

	vec3 result = (centre + (north + west + east + south) * weight) / (1.0 + 4.0 * weight);
	gl_FragColor = vec4(clamp(result, 0.0, 1.0), 1.0);
}
