package me.hazch.pvpclient.visual.outline;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.visual.VisualColors;
import me.hazch.pvpclient.visual.VisualOptions;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.BlockOutlineRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The outline around the block you look at: colour, opacity, width, a colour cycle and an optional fill. While the
 * card is on it replaces the game's outline through Fabric's block outline event. Render thread only.
 */
public final class BlockOutline {

	/** One full turn of the rainbow. */
	private static final long RAINBOW_NANOS = 4_000_000_000L;
	/** The width the setting calls "2 px" is the game's own outline width, which follows the window size. */
	private static final float VANILLA_WIDTH_SETTING = 2.0F;
	/** The fill sits just outside the block's faces so they do not flicker through it. */
	private static final double FILL_MARGIN = 0.002;

	private BlockOutline() {
	}

	public static void install() {
		LevelRenderEvents.BEFORE_BLOCK_OUTLINE.register(BlockOutline::submit);
	}

	/** Colour the outline is drawn with right now, 0xRRGGBB. */
	public static int color() {
		return ClientConfig.get(VisualOptions.OUTLINE_RAINBOW)
			? Rainbow.rgb(System.nanoTime(), RAINBOW_NANOS)
			: ClientConfig.get(VisualOptions.OUTLINE_COLOR);
	}

	/** Line width for the setting in pixels, scaled like the game's own outline. */
	static float lineWidth(int settingPixels, float gameWidth) {
		return gameWidth * settingPixels / VANILLA_WIDTH_SETTING;
	}

	/** @return false when this outline replaced the game's */
	private static boolean submit(LevelRenderContext context, BlockOutlineRenderState state) {
		if (state == null || !ClientConfig.get(VisualOptions.OUTLINE)) {
			return true;
		}
		GameRenderer gameRenderer = context.gameRenderer();
		Vec3 camera = context.levelState().cameraRenderState.pos;
		BlockPos pos = state.pos();
		PoseStack poseStack = context.poseStack();
		SubmitNodeCollector collector = context.submitNodeCollector();
		int rgb = color();
		poseStack.pushPose();
		poseStack.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
		submitFill(poseStack, collector, state, rgb);
		float width = lineWidth(ClientConfig.get(VisualOptions.OUTLINE_WIDTH),
			gameRenderer.gameRenderState().windowRenderState.appropriateLineWidth);
		collector.submitShapeOutline(poseStack, state.shape(), lineType(gameRenderer),
			VisualColors.argb(rgb, ClientConfig.get(VisualOptions.OUTLINE_OPACITY)), width, state.isTranslucent());
		poseStack.popPose();
		return false;
	}

	private static RenderType lineType(GameRenderer gameRenderer) {
		return gameRenderer.useImprovedTransparency()
			? RenderTypes.linesTranslucentNoDepthWrite()
			: RenderTypes.linesTranslucent();
	}

	/** Translucent faces over the block's bounds; nothing when the fill is 0. */
	private static void submitFill(PoseStack poseStack, SubmitNodeCollector collector, BlockOutlineRenderState state,
			int rgb) {
		int opacity = ClientConfig.get(VisualOptions.OUTLINE_FILL);
		if (opacity <= 0 || state.shape().isEmpty()) {
			return;
		}
		AABB box = state.shape().bounds().inflate(FILL_MARGIN);
		int argb = VisualColors.argb(rgb, opacity);
		collector.submitCustomGeometry(poseStack, RenderTypes.debugFilledBox(),
			(pose, builder) -> faces(pose, builder, box, argb));
	}

	private static void faces(PoseStack.Pose pose, VertexConsumer builder, AABB box, int argb) {
		float x0 = (float) box.minX;
		float y0 = (float) box.minY;
		float z0 = (float) box.minZ;
		float x1 = (float) box.maxX;
		float y1 = (float) box.maxY;
		float z1 = (float) box.maxZ;
		quad(pose, builder, argb, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
		quad(pose, builder, argb, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
		quad(pose, builder, argb, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0);
		quad(pose, builder, argb, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
		quad(pose, builder, argb, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);
		quad(pose, builder, argb, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1);
	}

	private static void quad(PoseStack.Pose pose, VertexConsumer builder, int argb, float... corners) {
		for (int i = 0; i < corners.length; i += 3) {
			builder.addVertex(pose, corners[i], corners[i + 1], corners[i + 2]).setColor(argb);
		}
	}
}
