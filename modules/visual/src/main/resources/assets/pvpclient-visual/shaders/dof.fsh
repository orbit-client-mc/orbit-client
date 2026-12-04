#version 120

// Depth of field: each pixel gathers colour from a disc whose size grows with its distance from the focus.
// A neighbour only contributes if its own blur is wide enough to reach this pixel, so sharp objects do not
// smear over blurred ones. Hand pixels are never blurred and never used.
uniform sampler2D source;
uniform sampler2D depth;
uniform sampler2D handDepth;
uniform sampler2D focus;  // 1x1, the eased focus distance in .r
uniform vec4 proj;
uniform vec2 texel;
uniform float maxRadius;  // pixels
uniform float strength;   // 0 .. 1
uniform float fixedFocus; // above 0: focus here instead of the texture
uniform float taps;       // 8 .. 32
uniform float useHand;

varying vec2 texCoord;

const float GOLDEN_ANGLE = 2.39996323;
const int MAX_TAPS = 32;

float linearDepth(vec2 uv) {
	return proj.w / (texture2D(depth, uv).r * 2.0 - 1.0 + proj.z);
}

bool isHand(vec2 uv) {
	return useHand > 0.5 && texture2D(handDepth, uv).r < 0.9999;
}

// Blur size, 0 .. 1, of something at distance z when the focus is at f. How far out of focus it is goes from 0
// to 1 on both sides (behind: (z - f) / z, in front: (f - z) / f), with a sharp zone around the focus where
// nothing blurs. The strength setting is how much of the widest blur is reached at the far end.
float blurAmount(float z, float f) {
	float outOfFocus = z > f ? (z - f) / max(z, 0.5) : (f - z) / max(f, 0.5);
	return smoothstep(0.1, 0.7, outOfFocus) * strength;
}

void main() {
	vec3 centre = texture2D(source, texCoord).rgb;
	if (isHand(texCoord)) {
		gl_FragColor = vec4(centre, 1.0);
		return;
	}
	float f = fixedFocus > 0.0 ? fixedFocus : texture2D(focus, vec2(0.5)).r;
	float radius = blurAmount(linearDepth(texCoord), f) * maxRadius;
	if (radius < 0.5) {
		gl_FragColor = vec4(centre, 1.0);
		return;
	}
	vec3 sum = centre;
	float weights = 1.0;
	for (int i = 0; i < MAX_TAPS; i++) {
		if (float(i) >= taps) {
			break;
		}
		float r = sqrt((float(i) + 0.5) / taps);
		float angle = float(i) * GOLDEN_ANGLE;
		vec2 offset = vec2(cos(angle), sin(angle)) * r * radius;
		vec2 uv = texCoord + offset * texel;
		if (isHand(uv)) {
			continue;
		}
		float reach = blurAmount(linearDepth(uv), f) * maxRadius;
		float weight = clamp(reach - length(offset) + 1.0, 0.0, 1.0);
		sum += texture2D(source, uv).rgb * weight;
		weights += weight;
	}
	gl_FragColor = vec4(sum / weights, 1.0);
}
