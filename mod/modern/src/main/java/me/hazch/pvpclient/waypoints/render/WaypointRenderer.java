package me.hazch.pvpclient.waypoints.render;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.waypoints.LabelPlacement;
import me.hazch.pvpclient.waypoints.Marker;
import me.hazch.pvpclient.waypoints.WaypointOptions;
import me.hazch.pvpclient.waypoints.WaypointSession;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.Vec3;

/**
 * Draws the markers as labels that face the camera and show through walls, handed to the game with the rest of the
 * level's submits.
 */
public final class WaypointRenderer {

	private static final int BLOCKS_PER_CHUNK = 16;
	/** Keeps pulled-in labels safely inside the far plane. */
	private static final double FAR_MARGIN = 0.9;
	private static final double PERCENT = 100.0;
	private static final int BACKGROUND_COLOR = 0x66000000;
	private static final int DISTANCE_COLOR = 0xFFD4D4D8;
	private static final int OPAQUE = 0xFF000000;
	private static final int NO_COLOR = 0;
	private static final int LINE = 10;
	private static final int PADDING = 2;
	private static final int SQUARE = 3;

	/** Farthest first: with no depth test, what is drawn last ends up on top. */
	private static final Comparator<Label> FARTHEST_FIRST = (a, b) -> Double.compare(b.distance, a.distance);

	/** The markers the labels below were made for; the session hands out the same list until it changes. */
	private static List<Marker> labelled = List.of();
	/** One label per marker, in the session's order. */
	private static Label[] labels = new Label[0];
	/** The same labels sorted for drawing; refilled from {@link #labels} every frame so ties keep the session's order. */
	private static Label[] order = new Label[0];

	/**
	 * What one marker needs to be drawn, kept between frames so a still scene builds no strings or text: the name's
	 * text once, the distance text only when its rounded value changes. Render thread only.
	 */
	private static final class Label {

		private static final long NO_METERS = Long.MIN_VALUE;

		final Marker marker;
		final FormattedCharSequence name;
		double x;
		double y;
		double z;
		float scale;
		double distance;
		private long roundedMeters = NO_METERS;
		private String meters;
		private FormattedCharSequence metersText;

		Label(Marker marker) {
			this.marker = marker;
			this.name = FormattedCharSequence.forward(marker.name(), Style.EMPTY);
		}

		void place(LabelPlacement at) {
			x = at.x();
			y = at.y();
			z = at.z();
			scale = at.scale();
			distance = at.distance();
		}

		/** The distance as shown, such as "12 m". */
		String meters() {
			long rounded = Math.round(distance);
			if (rounded != roundedMeters) {
				roundedMeters = rounded;
				meters = rounded + " m";
				metersText = FormattedCharSequence.forward(meters, Style.EMPTY);
			}
			return meters;
		}

		/** The text of {@link #meters()}, valid after calling it. */
		FormattedCharSequence metersText() {
			return metersText;
		}
	}

	private WaypointRenderer() {
	}

	/** After the level's own submits; the pose stack is empty and positions are relative to the camera. */
	public static void submit(LevelRenderContext context) {
		Minecraft minecraft = Minecraft.getInstance();
		if (!ClientConfig.get(WaypointOptions.ENABLED) || minecraft.gui.hud.isHidden() || minecraft.level == null) {
			return;
		}
		List<Marker> markers = WaypointSession.markers(minecraft);
		CameraRenderState camera = context.levelState().cameraRenderState;
		if (markers.isEmpty() || !camera.initialized) {
			return;
		}
		PoseStack pose = context.poseStack();
		SubmitNodeCollector output = context.submitNodeCollector();
		place(markers, camera.pos, minecraft.options.getEffectiveRenderDistance());
		for (Label label : order) {
			pose.pushPose();
			pose.translate(label.x, label.y, label.z);
			pose.rotate(camera.orientation);
			pose.scale(label.scale, -label.scale, label.scale);
			draw(pose, output, minecraft.font, label);
			pose.popPose();
		}
	}

	/** Places every label for this frame and sorts {@link #order} farthest first. */
	private static void place(List<Marker> markers, Vec3 camera, int chunks) {
		if (markers != labelled) {
			relabel(markers);
		}
		double maxDistance = chunks * BLOCKS_PER_CHUNK * FAR_MARGIN;
		double size = ClientConfig.get(WaypointOptions.SIZE) / PERCENT;
		for (Label label : labels) {
			Marker marker = label.marker;
			label.place(LabelPlacement.of(marker.x() - camera.x(), marker.y() - camera.y(), marker.z() - camera.z(),
				maxDistance, size));
		}
		System.arraycopy(labels, 0, order, 0, labels.length);
		Arrays.sort(order, FARTHEST_FIRST);
	}

	private static void relabel(List<Marker> markers) {
		labelled = markers;
		labels = new Label[markers.size()];
		for (int i = 0; i < labels.length; i++) {
			labels[i] = new Label(markers.get(i));
		}
		order = new Label[labels.length];
	}

	private static void draw(PoseStack pose, SubmitNodeCollector output, Font font, Label label) {
		Marker marker = label.marker;
		String meters = ClientConfig.get(WaypointOptions.SHOW_DISTANCE) ? label.meters() : null;
		int nameWidth = font.width(marker.name());
		int metersWidth = meters == null ? 0 : font.width(meters);
		int width = Math.max(nameWidth, metersWidth);
		int top = meters == null ? -LINE : -2 * LINE;
		if (ClientConfig.get(WaypointOptions.BACKGROUND)) {
			background(pose, output, -width / 2 - PADDING, top - PADDING, width / 2 + PADDING, PADDING, BACKGROUND_COLOR);
		}
		background(pose, output, -SQUARE, PADDING * 2, SQUARE, PADDING * 2 + SQUARE * 2, OPAQUE | marker.rgb());
		text(pose, output, label.name, -nameWidth / 2, top, OPAQUE | marker.rgb());
		if (meters != null) {
			text(pose, output, label.metersText(), -metersWidth / 2, -LINE, DISTANCE_COLOR);
		}
	}

	private static void background(PoseStack pose, SubmitNodeCollector output, float x0, float y0, float x1, float y1,
			int argb) {
		output.submitTextBackground(pose, x0, y0, x1, y1, argb, Font.DisplayMode.SEE_THROUGH, LightCoordsUtil.FULL_BRIGHT);
	}

	private static void text(PoseStack pose, SubmitNodeCollector output, FormattedCharSequence text, float x, float y,
			int argb) {
		output.submitText(pose, x, y, text, false, Font.DisplayMode.SEE_THROUGH,
			LightCoordsUtil.FULL_BRIGHT, argb, NO_COLOR, NO_COLOR);
	}
}
