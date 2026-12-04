package me.hazch.pvpclient.chat.mixin;

import me.hazch.pvpclient.chat.ChatLineSource;
import net.minecraft.client.gui.ChatMessage;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Each drawn line remembers its message (see {@link ChatLineSource}). */
@Mixin(ChatMessage.class)
abstract class ChatMessageMixin implements ChatLineSource {

	@Unique
	private Text pvpclient$source;

	@Override
	public Text pvpclient$source() {
		return pvpclient$source;
	}

	@Override
	public void pvpclient$setSource(Text message) {
		pvpclient$source = message;
	}
}
