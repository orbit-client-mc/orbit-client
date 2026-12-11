#version 120

// Fast approximate anti-aliasing: finds the edge through each pixel from the luma of its neighbours, walks
// along it to both ends, and resamples across it by how far the pixel is from the nearer end. Pixels with
// little contrast are left untouched; a small sub-pixel term softens single-pixel noise.
uniform sampler2D source;
uniform vec2 texel;

varying vec2 texCoord;

const float EDGE_MIN = 0.0312;
const float EDGE_RELATIVE = 0.125;
const float SUBPIXEL = 0.75;
const int STEPS = 10;

float luma(vec2 uv) {
	return dot(texture2D(source, uv).rgb, vec3(0.299, 0.587, 0.114));
}

// Distance of each search step, growing towards the end so long edges are covered.
float stepSize(int i) {
	if (i < 5) {
		return i == 0 ? 1.0 : 1.5;
	}
	return i < 8 ? 2.0 : 4.0;
}

void main() {
	vec3 centreColour = texture2D(source, texCoord).rgb;
	float centre = dot(centreColour, vec3(0.299, 0.587, 0.114));
	float down = luma(texCoord - vec2(0.0, texel.y));
	float up = luma(texCoord + vec2(0.0, texel.y));
	float left = luma(texCoord - vec2(texel.x, 0.0));
	float right = luma(texCoord + vec2(texel.x, 0.0));

	float lowest = min(centre, min(min(down, up), min(left, right)));
	float highest = max(centre, max(max(down, up), max(left, right)));
	float range = highest - lowest;
	if (range < max(EDGE_MIN, highest * EDGE_RELATIVE)) {
		gl_FragColor = vec4(centreColour, 1.0);
		return;
	}

	float downLeft = luma(texCoord - texel);
	float upRight = luma(texCoord + texel);
	float upLeft = luma(texCoord + vec2(-texel.x, texel.y));
	float downRight = luma(texCoord + vec2(texel.x, -texel.y));

	float downUp = down + up;
	float leftRight = left + right;
	float leftCorners = downLeft + upLeft;
	float downCorners = downLeft + downRight;
	float rightCorners = downRight + upRight;
	float upCorners = upRight + upLeft;

	float horizontalEdge = abs(-2.0 * left + leftCorners) + abs(-2.0 * centre + downUp) * 2.0
		+ abs(-2.0 * right + rightCorners);
	float verticalEdge = abs(-2.0 * up + upCorners) + abs(-2.0 * centre + leftRight) * 2.0
		+ abs(-2.0 * down + downCorners);
	bool horizontal = horizontalEdge >= verticalEdge;

	// Which side of the edge is steeper decides where the edge line lies.
	float side1 = horizontal ? down : left;
	float side2 = horizontal ? up : right;
	float gradient1 = side1 - centre;
	float gradient2 = side2 - centre;
	bool firstSteeper = abs(gradient1) >= abs(gradient2);
	float gradientScaled = 0.25 * max(abs(gradient1), abs(gradient2));

	float stepLength = horizontal ? texel.y : texel.x;
	float localAverage;
	if (firstSteeper) {
		stepLength = -stepLength;
		localAverage = 0.5 * (side1 + centre);
	} else {
		localAverage = 0.5 * (side2 + centre);
	}

	vec2 edgeUv = texCoord;
	if (horizontal) {
		edgeUv.y += stepLength * 0.5;
	} else {
		edgeUv.x += stepLength * 0.5;
	}

	// Walk both ways along the edge until the luma no longer matches it.
	vec2 along = horizontal ? vec2(texel.x, 0.0) : vec2(0.0, texel.y);
	vec2 uv1 = edgeUv;
	vec2 uv2 = edgeUv;
	float end1 = 0.0;
	float end2 = 0.0;
	bool done1 = false;
	bool done2 = false;
	for (int i = 0; i < STEPS; i++) {
		if (!done1) {
			uv1 -= along * stepSize(i);
			end1 = luma(uv1) - localAverage;
			done1 = abs(end1) >= gradientScaled;
		}
		if (!done2) {
			uv2 += along * stepSize(i);
			end2 = luma(uv2) - localAverage;
			done2 = abs(end2) >= gradientScaled;
		}
		if (done1 && done2) {
			break;
		}
	}

	float distance1 = horizontal ? texCoord.x - uv1.x : texCoord.y - uv1.y;
	float distance2 = horizontal ? uv2.x - texCoord.x : uv2.y - texCoord.y;
	bool nearer1 = distance1 < distance2;
	float nearest = min(distance1, distance2);
	float edgeLength = distance1 + distance2;
	float pixelOffset = 0.5 - nearest / edgeLength;

	// Only blend when the edge end really goes the other way from this pixel.
	bool centreSmaller = centre < localAverage;
	bool validEnd = ((nearer1 ? end1 : end2) < 0.0) != centreSmaller;
	float offset = validEnd ? pixelOffset : 0.0;

	float average = (2.0 * (downUp + leftRight) + leftCorners + rightCorners) / 12.0;
	float subpixel = clamp(abs(average - centre) / range, 0.0, 1.0);
	subpixel = (-2.0 * subpixel + 3.0) * subpixel * subpixel;
	offset = max(offset, subpixel * subpixel * SUBPIXEL);

	vec2 finalUv = texCoord;
	if (horizontal) {
		finalUv.y += offset * stepLength;
	} else {
		finalUv.x += offset * stepLength;
	}
	gl_FragColor = vec4(texture2D(source, finalUv).rgb, 1.0);
}
