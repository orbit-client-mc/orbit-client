#version 120

// Motion blur by accumulation: each frame keeps `retention` of the previous blurred frame.
uniform sampler2D source;
uniform sampler2D history;
uniform float retention;

varying vec2 texCoord;

void main() {
	vec3 current = texture2D(source, texCoord).rgb;
	vec3 previous = texture2D(history, texCoord).rgb;
	gl_FragColor = vec4(mix(current, previous, retention), 1.0);
}
