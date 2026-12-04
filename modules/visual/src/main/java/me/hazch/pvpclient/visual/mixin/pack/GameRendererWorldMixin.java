package me.hazch.pvpclient.visual.mixin.pack;

import me.hazch.pvpclient.visual.post.PackBridge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A shader pack with geometry programs has the world drawn into its own framebuffer from the first thing the world pass does. */
@Mixin(GameRenderer.class)
abstract class GameRendererWorldMixin {

	@Shadow
	private Minecraft minecraft;

	/** With anaglyph 3D the world is drawn twice a frame: pass 0, then pass 1. Otherwise it is pass 2, once. */
	private static final int SECOND_ANAGLYPH_PASS = 1;

	/** The private world pass, {@code render(IFJ)V}, before it clears the screen. */
	@Inject(method = "render(IFJ)V", at = @At("HEAD"))
	private void pvpclient$beginWorld(int anaglyphPass, float tickDelta, long renderTimeLimit, CallbackInfo ci) {
		PackBridge.beginWorld(minecraft, tickDelta, anaglyphPass != SECOND_ANAGLYPH_PASS);
	}
}
