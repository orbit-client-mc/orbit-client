#version 120

// Bloom, step 2: separable Gaussian blur along `direction` (one texel, horizontal or vertical).
// Nine taps folded into five by sampling between texels with linear filtering.
uniform sampler2D source;
uniform vec2 direction;

varying vec2 texCoord;

void main() {
	vec3 sum = texture2D(source, texCoord).rgb * 0.2270270270;
	vec2 near = direction * 1.3846153846;
	vec2 far = direction * 3.2307692308;
	sum += texture2D(source, texCoord + near).rgb * 0.3162162162;
	sum += texture2D(source, texCoord - near).rgb * 0.3162162162;
	sum += texture2D(source, texCoord + far).rgb * 0.0702702703;
	sum += texture2D(source, texCoord - far).rgb * 0.0702702703;
	gl_FragColor = vec4(sum, 1.0);
}
