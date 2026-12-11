#version 120

// Multiplies the occlusion into the image. The hand (depth below 1 in the hand depth copy) is left alone.
uniform sampler2D source;
uniform sampler2D occlusion;
uniform sampler2D handDepth;
uniform float intensity;  // 0 .. 1
uniform float useHand;    // 1 when handDepth marks the hand this frame

varying vec2 texCoord;

void main() {
	vec3 colour = texture2D(source, texCoord).rgb;
	bool hand = useHand > 0.5 && texture2D(handDepth, texCoord).r < 0.9999;
	float shade = hand ? 1.0 : mix(1.0, texture2D(occlusion, texCoord).r, intensity);
	gl_FragColor = vec4(colour * shade, 1.0);
}
