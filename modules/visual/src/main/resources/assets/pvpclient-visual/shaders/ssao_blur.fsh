#version 120

// Smooths the occlusion over a 4x4 area (the size of the noise pattern), ignoring neighbours at another depth.
uniform sampler2D occlusion;
uniform sampler2D depth;
uniform vec4 proj;
uniform vec2 texel;

varying vec2 texCoord;

const float SKY = 0.9999;

float linearDepth(float d) {
	return proj.w / (d * 2.0 - 1.0 + proj.z);
}

void main() {
	float d = texture2D(depth, texCoord).r;
	if (d >= SKY) {
		gl_FragColor = vec4(1.0);
		return;
	}
	float centre = linearDepth(d);
	float sum = 0.0;
	float weights = 0.0;
	for (int x = -2; x < 2; x++) {
		for (int y = -2; y < 2; y++) {
			vec2 uv = texCoord + (vec2(float(x), float(y)) + 0.5) * texel;
			float other = linearDepth(texture2D(depth, uv).r);
			float weight = max(0.0, 1.0 - abs(other - centre) / (0.05 * centre + 0.05));
			sum += texture2D(occlusion, uv).r * weight;
			weights += weight;
		}
	}
	gl_FragColor = vec4(vec3(weights > 0.0 ? sum / weights : 1.0), 1.0);
}
