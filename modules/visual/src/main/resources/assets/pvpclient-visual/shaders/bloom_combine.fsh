#version 120

// Bloom, step 3: the blurred glow over the scene with a screen blend, so whites never clip harshly.
uniform sampler2D source;
uniform sampler2D glow;
uniform float intensity;

varying vec2 texCoord;

void main() {
	vec3 scene = texture2D(source, texCoord).rgb;
	vec3 light = texture2D(glow, texCoord).rgb * intensity;
	gl_FragColor = vec4(1.0 - (1.0 - scene) * (1.0 - clamp(light, 0.0, 1.0)), 1.0);
}
