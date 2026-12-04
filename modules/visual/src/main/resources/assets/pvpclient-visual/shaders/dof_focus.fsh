#version 120

// Distance to what is under the crosshair, eased towards over time. Written to a 1x1 float texture.
uniform sampler2D depth;
uniform sampler2D previous;
uniform vec4 proj;
uniform float blend;  // share of the new dist taken this frame
uniform float snap;   // 1 on the first frame: take the new dist at once

void main() {
	float d = texture2D(depth, vec2(0.5)).r;
	float dist = proj.w / (d * 2.0 - 1.0 + proj.z);
	float before = texture2D(previous, vec2(0.5)).r;
	gl_FragColor = vec4(snap > 0.5 ? dist : mix(before, dist, blend), 0.0, 0.0, 1.0);
}
