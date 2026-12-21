package me.hazch.pvpclient.mixin;

import me.hazch.pvpclient.chat.ChatCopy;
import me.hazch.pvpclient.chat.ChatMessageLookup;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The copy click on a chat message (see {@link ChatCopy}); vanilla's own clicks on the chat use the left button. */
@Mixin(ChatScreen.class)
abstract class ChatScreenMixin {

	@Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
	private void pvpclient$copyMessage(MouseButtonEvent click, boolean doubleClick,
			CallbackInfoReturnable<Boolean> info) {
		if (!ChatCopy.isCopyClick(click)) {
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		GuiMessage message = ((ChatMessageLookup) minecraft.gui.hud.getChat())
			.pvpclient$messageAt(click.x(), click.y(), minecraft.getWindow().getGuiScaledHeight());
		if (message != null) {
			ChatCopy.copy(minecraft, message.content());
			info.setReturnValue(true);
		}
	}
}
