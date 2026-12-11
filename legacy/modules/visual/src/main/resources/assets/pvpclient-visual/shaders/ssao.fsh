#version 120

// Ambient occlusion from depth alone. The surface normal is rebuilt from the depth around the pixel, a few
// points are placed in the hemisphere above it, and each one that lies behind the visible surface counts as
// occluded. The 4x4 noise pattern rotating the points is removed by the blur that follows.
uniform sampler2D depth;
uniform vec4 proj;      // projection matrix entries (0,0), (1,1), (2,2) and (3,2)
uniform vec2 texel;
uniform float radius;   // in blocks
uniform float samples;  // 4 .. 16

varying vec2 texCoord;

const float SKY = 0.9999;
const float TWO_PI = 6.2831853;
const float GOLDEN_ANGLE = 2.39996323;
const int MAX_SAMPLES = 16;

float linearDepth(float d) {
	return proj.w / (d * 2.0 - 1.0 + proj.z);
}

vec3 viewPosition(vec2 uv, float d) {
	float z = linearDepth(d);
	vec2 ndc = uv * 2.0 - 1.0;
	return vec3(ndc.x * z / proj.x, ndc.y * z / proj.y, -z);
}

vec3 viewPositionAt(vec2 uv) {
	return viewPosition(uv, texture2D(depth, uv).r);
}

vec3 surfaceNormal(vec2 uv, vec3 centre) {
	vec3 right = viewPositionAt(uv + vec2(texel.x, 0.0));
	vec3 left = viewPositionAt(uv - vec2(texel.x, 0.0));
	vec3 up = viewPositionAt(uv + vec2(0.0, texel.y));
	vec3 down = viewPositionAt(uv - vec2(0.0, texel.y));
	// Use the neighbour on the same surface (the closer in depth) on each axis.
	vec3 dx = abs(right.z - centre.z) < abs(left.z - centre.z) ? right - centre : centre - left;
	vec3 dy = abs(up.z - centre.z) < abs(down.z - centre.z) ? up - centre : centre - down;
	vec3 n = normalize(cross(dx, dy));
	return dot(n, -centre) < 0.0 ? -n : n;
}

void main() {
	float d = texture2D(depth, texCoord).r;
	if (d >= SKY) {
		gl_FragColor = vec4(1.0);
		return;
	}
	vec3 position = viewPosition(texCoord, d);
	vec3 normal = surfaceNormal(texCoord, position);
	float dist = -position.z;

	vec2 cell = floor(mod(gl_FragCoord.xy, 4.0));
	float turn = fract(sin(dot(cell, vec2(12.9898, 78.233))) * 43758.5453);
	vec3 helper = abs(normal.y) < 0.99 ? vec3(0.0, 1.0, 0.0) : vec3(1.0, 0.0, 0.0);
	vec3 tangent = normalize(cross(helper, normal));
	vec3 bitangent = cross(normal, tangent);

	float bias = 0.02 + 0.002 * dist;
	float occlusion = 0.0;
	for (int i = 0; i < MAX_SAMPLES; i++) {
		if (float(i) >= samples) {
			break;
		}
		float rise = (float(i) + 0.5) / samples;
		float spread = sqrt(1.0 - rise * rise);
		float angle = float(i) * GOLDEN_ANGLE + turn * TWO_PI;
		vec3 direction = tangent * (cos(angle) * spread) + bitangent * (sin(angle) * spread) + normal * rise;
		float reach = 0.3 + 0.7 * fract(float(i) * 0.618034 + turn);
		vec3 point = position + direction * radius * reach;
		if (point.z >= -0.01) {
			continue;
		}
		vec2 uv = vec2(point.x * proj.x, point.y * proj.y) / -point.z * 0.5 + 0.5;
		if (uv.x < 0.0 || uv.x > 1.0 || uv.y < 0.0 || uv.y > 1.0) {
			continue;
		}
		float sceneDistance = linearDepth(texture2D(depth, uv).r);
		float pointDistance = -point.z;
		// Things far in front of or behind the surface are not what shades it.
		float range = smoothstep(0.0, 1.0, radius / max(abs(dist - sceneDistance), 0.0001));
		occlusion += (sceneDistance < pointDistance - bias ? 1.0 : 0.0) * range;
	}
	gl_FragColor = vec4(vec3(1.0 - occlusion / samples), 1.0);
}
