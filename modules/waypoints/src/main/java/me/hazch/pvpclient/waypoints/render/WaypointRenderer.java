package me.hazch.pvpclient.waypoints.render;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.waypoints.LabelPlacement;
import me.hazch.pvpclient.waypoints.Marker;
import me.hazch.pvpclient.waypoints.WaypointOptions;
import me.hazch.pvpclient.waypoints.WaypointSession;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiElement;
import net.minecraft.client.render.TextRenderer;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.render.platform.GlStateManager;

/** Draws the markers as labels that face the camera and show through walls. */
public final class WaypointRenderer {

	private static final int BLOCKS_PER_CHUNK = 16;
	/** Keeps pulled-in labels safely inside the far plane. */
	private static final double FAR_MARGIN = 0.9;
	private static final double PERCENT = 100.0;
	private static final int FRONT_VIEW = 2;
	private static final int BACKGROUND_COLOR = 0x66000000;
	private static final int DISTANCE_COLOR = 0xFFD4D4D8;
	private static final int OPAQUE = 0xFF000000;
	private static final int LINE = 10;
	private static final int PADDING = 2;
	private static final int SQUARE = 3;

	private record Placed(Marker marker, LabelPlacement at) {
	}

	private WaypointRenderer() {
	}

	/**
	 * Called in the world pass, just before the hand: the matrix holds the camera, with positions relative to
	 * the interpolated feet of the entity it follows. Leaves the GL state as vanilla has it at that point.
	 */
	public static void render() {
		Minecraft minecraft = Minecraft.getInstance();
		EntityRenderDispatcher dispatcher = minecraft.getEntityRenderDispatcher();
		if (!ClientConfig.get(WaypointOptions.ENABLED) || minecraft.options.hideGui || minecraft.world == null
				|| dispatcher.camera == null) {
			return;
		}
		List<Marker> markers = WaypointSession.markers(minecraft);
		if (markers.isEmpty()) {
			return;
		}
		float eyeHeight = dispatcher.camera.getEyeHeight();
		List<Placed> placed = place(markers, dispatcher, eyeHeight, minecraft.options.viewDistance);
		float pitch = minecraft.options.perspective == FRONT_VIEW ? -dispatcher.cameraPitch : dispatcher.cameraPitch;

		GlStateManager.disableLighting();
		GlStateManager.disableFog();
		GlStateManager.disableDepthTest();
		GlStateManager.depthMask(false);
		for (Placed label : placed) {
			LabelPlacement at = label.at();
			GlStateManager.pushMatrix();
			GlStateManager.translated(at.x(), eyeHeight + at.y(), at.z());
			GlStateManager.rotatef(-dispatcher.cameraYaw, 0.0F, 1.0F, 0.0F);
			GlStateManager.rotatef(pitch, 1.0F, 0.0F, 0.0F);
			GlStateManager.scalef(-at.scale(), -at.scale(), at.scale());
			draw(minecraft.textRenderer, label.marker(), at.distance());
			GlStateManager.popMatrix();
		}
		GlStateManager.depthMask(true);
		GlStateManager.enableDepthTest();
		GlStateManager.disableBlend();
		GlStateManager.color4f(1.0F, 1.0F, 1.0F, 1.0F);
	}

	/** Farthest first: with no depth test, what is drawn last ends up on top. */
	private static List<Placed> place(List<Marker> markers, EntityRenderDispatcher dispatcher, float eyeHeight,
			int chunks) {
		double maxDistance = chunks * BLOCKS_PER_CHUNK * FAR_MARGIN;
		double size = ClientConfig.get(WaypointOptions.SIZE) / PERCENT;
		List<Placed> placed = new ArrayList<>(markers.size());
		for (Marker marker : markers) {
			placed.add(new Placed(marker, LabelPlacement.of(marker.x() - dispatcher.cameraX,
				marker.y() - dispatcher.cameraY - eyeHeight, marker.z() - dispatcher.cameraZ, maxDistance, size)));
		}
		placed.sort(Comparator.comparingDouble((Placed label) -> label.at().distance()).reversed());
		return placed;
	}

	private static void draw(TextRenderer text, Marker marker, double distance) {
		String meters = ClientConfig.get(WaypointOptions.SHOW_DISTANCE) ? Math.round(distance) + " m" : null;
		int nameWidth = text.getWidth(marker.name());
		int width = Math.max(nameWidth, meters == null ? 0 : text.getWidth(meters));
		int top = meters == null ? -LINE : -2 * LINE;
		if (ClientConfig.get(WaypointOptions.BACKGROUND)) {
			GuiElement.fill(-width / 2 - PADDING, top - PADDING, width / 2 + PADDING, PADDING, BACKGROUND_COLOR);
		}
		GuiElement.fill(-SQUARE, PADDING * 2, SQUARE, PADDING * 2 + SQUARE * 2, OPAQUE | marker.rgb());
		// fill() leaves blending off.
		GlStateManager.enableBlend();
		GlStateManager.blendFuncSeparate(770, 771, 1, 0);
		text.draw(marker.name(), -nameWidth / 2, top, OPAQUE | marker.rgb());
		if (meters != null) {
			text.draw(meters, -text.getWidth(meters) / 2, -LINE, DISTANCE_COLOR);
		}
	}
}
