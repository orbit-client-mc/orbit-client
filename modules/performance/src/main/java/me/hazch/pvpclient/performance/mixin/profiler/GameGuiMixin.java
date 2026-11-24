package me.hazch.pvpclient.performance.mixin.profiler;

import java.util.List;

import me.hazch.pvpclient.performance.profiler.FrameProfiler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GameGui;
import net.minecraft.client.gui.GuiElement;
import net.minecraft.client.render.TextRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the profiler overlay under the FPS counter; hidden while F3 is open (they overlap). */
@Mixin(GameGui.class)
abstract class GameGuiMixin {

	@Unique
	private static final int PVPCLIENT$X = 4;

	@Unique
	private static final int PVPCLIENT$Y = 16;

	@Unique
	private static final int PVPCLIENT$LINE = 10;

	@Unique
	private static final int PVPCLIENT$BACKGROUND = 0x90000000;

	@Unique
	private static final int PVPCLIENT$TEXT = 0xE0E0E0;

	@Shadow
	@Final
	private Minecraft minecraft;

	@Inject(method = "render(F)V", at = @At("TAIL"))
	private void pvpclient$renderProfiler(float tickDelta, CallbackInfo ci) {
		if (!FrameProfiler.isActive() || minecraft.options.debugEnabled) {
			return;
		}
		TextRenderer text = minecraft.textRenderer;
		List<String> lines = FrameProfiler.lines();
		int width = 0;
		for (String line : lines) {
			width = Math.max(width, text.getWidth(line));
		}
		GuiElement.fill(PVPCLIENT$X - 2, PVPCLIENT$Y - 2, PVPCLIENT$X + width + 2,
			PVPCLIENT$Y + lines.size() * PVPCLIENT$LINE, PVPCLIENT$BACKGROUND);
		for (int i = 0; i < lines.size(); i++) {
			text.drawWithShadow(lines.get(i), PVPCLIENT$X, PVPCLIENT$Y + i * PVPCLIENT$LINE, PVPCLIENT$TEXT);
		}
	}
}
