package me.hazch.pvpclient.performance.mixin.profiler;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.performance.profiler.FrameProfiler;
import me.hazch.pvpclient.performance.profiler.PartLabels;
import net.minecraft.client.gui.chat.ChatGui;
import net.minecraft.client.render.TextRenderer;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Times the chat while the profiler is shown, with how many lines it really formats and draws. Vanilla skips
 * the lines that have faded before it formats them, so "chat: render" far above the line rows means the time
 * is not spent on chat text.
 */
@Mixin(ChatGui.class)
abstract class ChatGuiMixin {

	private static final String RENDER = "render(I)V";

	@WrapMethod(method = RENDER)
	private void pvpclient$timeChat(int tick, Operation<Void> original) {
		long start = FrameProfiler.partStart();
		try {
			original.call(tick);
		} finally {
			FrameProfiler.recordPart(PartLabels.CHAT, start);
		}
	}

	@WrapOperation(
		method = RENDER,
		at = @At(value = "INVOKE", target = "Lnet/minecraft/text/Text;getFormattedString()Ljava/lang/String;")
	)
	private String pvpclient$timeLineFormat(Text text, Operation<String> original) {
		long start = FrameProfiler.partStart();
		try {
			return original.call(text);
		} finally {
			FrameProfiler.recordPart(PartLabels.CHAT_TEXT, start);
		}
	}

	@WrapOperation(
		method = RENDER,
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/TextRenderer;drawWithShadow(Ljava/lang/String;FFI)I")
	)
	private int pvpclient$timeLineDraw(TextRenderer renderer, String line, float x, float y, int color,
		Operation<Integer> original) {
		long start = FrameProfiler.partStart();
		try {
			return original.call(renderer, line, x, y, color);
		} finally {
			FrameProfiler.recordPart(PartLabels.CHAT_LINE, start);
		}
	}
}
