package me.hazch.pvpclient.cosmetics.render;

import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import me.hazch.pvpclient.cosmetics.cape.CapeGeometry;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Vector3f;

/**
 * The cape box of {@link CapeGeometry} as vertices, in the cape part's own space. The corners come in the same order
 * as the game's cape cube, so the faces are culled and lit as the game's are. Creates nothing while drawing.
 */
final class CapeMesh {

	private static final float MODEL_PIXEL = 1.0F / 16.0F;
	private static final int WHITE = 0xFFFFFFFF;

	/** A face's corners and the way it faces, out of the box. */
	record Face(List<CapeGeometry.Corner> corners, Vector3f normal) {
	}

	private static final List<Face> FACES = CapeGeometry.faces().stream()
		.map(corners -> new Face(corners, normalOf(corners)))
		.toList();

	private CapeMesh() {
	}

	static List<Face> faces() {
		return FACES;
	}

	static void emit(PoseStack.Pose pose, VertexConsumer buffer, int lightCoords) {
		for (Face face : FACES) {
			Vector3f normal = face.normal();
			for (CapeGeometry.Corner corner : face.corners()) {
				buffer.addVertex(pose, corner.x() * MODEL_PIXEL, corner.y() * MODEL_PIXEL, corner.z() * MODEL_PIXEL)
					.setColor(WHITE)
					.setUv(corner.u(), corner.v())
					.setOverlay(OverlayTexture.NO_OVERLAY)
					.setLight(lightCoords)
					.setNormal(pose, normal.x(), normal.y(), normal.z());
			}
		}
	}

	/** Worked out from the first three corners, which go round the face the way the game winds its own. */
	static Vector3f normalOf(List<CapeGeometry.Corner> corners) {
		Vector3f first = position(corners.get(0));
		Vector3f second = position(corners.get(1));
		Vector3f third = position(corners.get(2));
		Vector3f along = third.sub(second, new Vector3f());
		Vector3f back = first.sub(second, new Vector3f());
		return along.cross(back).normalize();
	}

	private static Vector3f position(CapeGeometry.Corner corner) {
		return new Vector3f(corner.x(), corner.y(), corner.z());
	}
}
