package me.hazch.pvpclient.chat.mixin;

import me.hazch.pvpclient.chat.ChatCopy;
import me.hazch.pvpclient.chat.ChatMessageLookup;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.game.ChatScreen;
import net.minecraft.text.Text;
import org.lwjgl.input.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The copy click on a chat message (see {@link ChatCopy}). */
@Mixin(ChatScreen.class)
abstract class ChatScreenMixin {

	@Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
	private void pvpclient$copyMessage(int mouseX, int mouseY, int button, CallbackInfo ci) {
		if (!ChatCopy.isCopyClick(button)) {
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		Text message = ((ChatMessageLookup) minecraft.gui.getChat()).pvpclient$messageAt(Mouse.getX(), Mouse.getY());
		if (message != null) {
			ChatCopy.copy(minecraft, message);
			ci.cancel();
		}
	}
}
