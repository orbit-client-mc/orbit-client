package me.hazch.pvpclient.performance.mixin.text;

import me.hazch.pvpclient.performance.text.ChatBatch;
import net.minecraft.client.gui.chat.ChatGui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Brackets the chat's line loop (see {@link ChatBatch}). The loop starts right after the matrix is pushed for the chat
 * (the early returns for hidden or empty chat come before that) and ends before the scroll bar moves the matrix, which
 * only happens with the chat open, or else before the matrix is popped.
 */
@Mixin(ChatGui.class)
abstract class ChatGuiBatchMixin {

	private static final String RENDER = "render(I)V";
	private static final String GL_STATE = "Lnet/minecraft/client/render/platform/GlStateManager;";

	@Inject(method = RENDER, at = @At(value = "INVOKE", target = GL_STATE + "pushMatrix()V", ordinal = 0))
	private void pvpclient$beginLines(int tick, CallbackInfo ci) {
		ChatBatch.begin();
	}

	@Inject(method = RENDER, at = {
		@At(value = "INVOKE", target = GL_STATE + "translatef(FFF)V", ordinal = 1),
		@At(value = "INVOKE", target = GL_STATE + "popMatrix()V", ordinal = 0)
	})
	private void pvpclient$endLines(int tick, CallbackInfo ci) {
		ChatBatch.end();
	}
}
