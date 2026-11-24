package me.hazch.pvpclient.security.mixin.text;

import me.hazch.pvpclient.security.SecurityLog;
import me.hazch.pvpclient.security.guard.TextBudget;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.LiteralText;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Every text from the network (chat, titles, tab list, signs, kick screens) and every book page is parsed by
 * {@code Text.Serializer.fromJson}. Components that would expand past the budget are replaced before they
 * reach a renderer.
 */
@Mixin(Text.Serializer.class)
abstract class TextSerializerMixin {

	private static final String PLACEHOLDER = "[blocked: oversized text]";

	@Inject(method = "fromJson", at = @At("RETURN"), cancellable = true)
	private static void pvpclient$limitExpansion(String json, CallbackInfoReturnable<Text> cir) {
		Text text = cir.getReturnValue();
		if (text != null && TextBudget.exceeds(text, Text::iterator, TextSerializerMixin::pvpclient$hoverText, TextBudget.MAX_COMPONENTS)) {
			SecurityLog.rejected("text", "text component expands past {} parts", TextBudget.MAX_COMPONENTS);
			cir.setReturnValue(new LiteralText(PLACEHOLDER));
		}
	}

	private static Text pvpclient$hoverText(Text component) {
		HoverEvent hover = component.getStyle().getHoverEvent();
		return hover != null && hover.getAction() == HoverEvent.Action.SHOW_TEXT ? hover.getValue() : null;
	}
}
