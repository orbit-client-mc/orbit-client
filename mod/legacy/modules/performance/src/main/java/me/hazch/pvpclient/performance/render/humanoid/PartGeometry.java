package me.hazch.pvpclient.performance.render.humanoid;

import java.util.List;

import me.hazch.pvpclient.performance.mixin.humanoid.BoxAccessor;
import me.hazch.pvpclient.performance.mixin.humanoid.PolygonAccessor;
import net.minecraft.client.render.model.Box;
import net.minecraft.client.render.model.Polygon;
import net.minecraft.client.render.model.Vertex;

/** A model part's own boxes as the vertices vanilla puts in its display list (see {@link FaceVertices}). */
public final class PartGeometry {

	private PartGeometry() {
	}

	public static float[] of(List<Box> boxes, float scale) {
		int faces = 0;
		for (Box box : boxes) {
			faces += ((BoxAccessor) box).pvpclient$faces().length;
		}
		float[] out = new float[faces * FaceVertices.VERTICES * FaceVertices.FLOATS_PER_VERTEX];
		double[] positions = new double[FaceVertices.VERTICES * 3];
		float[] uvs = new float[FaceVertices.VERTICES * 2];
		int at = 0;
		for (Box box : boxes) {
			for (Polygon face : ((BoxAccessor) box).pvpclient$faces()) {
				for (int v = 0; v < FaceVertices.VERTICES; v++) {
					Vertex vertex = face.vertices[v];
					positions[v * 3] = vertex.pos.x;
					positions[v * 3 + 1] = vertex.pos.y;
					positions[v * 3 + 2] = vertex.pos.z;
					uvs[v * 2] = vertex.u;
					uvs[v * 2 + 1] = vertex.v;
				}
				at = FaceVertices.write(positions, uvs, ((PolygonAccessor) face).pvpclient$flipNormal(), scale, out, at);
			}
		}
		return out;
	}
}
