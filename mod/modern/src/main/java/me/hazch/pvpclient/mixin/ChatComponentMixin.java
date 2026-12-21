package me.hazch.pvpclient.mixin;

import java.util.List;
import java.util.Map;

import com.google.common.collect.MapMaker;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import me.hazch.pvpclient.chat.ChatDecoration;
import me.hazch.pvpclient.chat.ChatGeometry;
import me.hazch.pvpclient.chat.ChatMessageLookup;
import me.hazch.pvpclient.chat.ChatOptions;
import me.hazch.pvpclient.chat.ChatRepeats;
import me.hazch.pvpclient.chat.ChatStacker;
import me.hazch.pvpclient.chat.MentionAlert;
import me.hazch.pvpclient.core.config.ClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.chat.GuiMessageSource;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The configurable chat. Stored messages stay as the game made them (signature, tag, the server's text), so deleting
 * a message by its signature, the trust indicator, the log and the narrator work as in vanilla; the time and the
 * repeat count are added only to the drawn lines. With {@link ChatOptions#ENABLED} off nothing is added and the
 * history keeps vanilla's size. Whatever the options, the open chat can say which message a row shows, to copy it.
 */
@Mixin(ChatComponent.class)
abstract class ChatComponentMixin implements ChatMessageLookup {

	@Unique
	private static final String ADD = "addMessage(Lnet/minecraft/network/chat/Component;"
		+ "Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/multiplayer/chat/GuiMessageSource;"
		+ "Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V";

	@Shadow
	@Final
	private Minecraft minecraft;

	@Shadow
	@Final
	private List<GuiMessage> allMessages;

	@Shadow
	@Final
	private List<GuiMessage.Line> trimmedMessages;

	@Shadow
	private int chatScrollbarPos;

	/**
	 * The drawn lines of a message are found through their parent, so the stacker keeps none. Made on first use, not
	 * by a field initialiser: Mixin did not copy that initialiser into the chat's constructor on 26.3 (the field stayed
	 * null and the first server message disconnected the player).
	 */
	@Unique
	private ChatStacker<GuiMessage, GuiMessage.Line> pvpclient$stacker;

	/** The extras of each stored message; weak and by identity, so an entry goes with its message. Made on first use. */
	@Unique
	private Map<GuiMessage, ChatDecoration.Extras> pvpclient$extras;

	/** Render thread only, like every other use of the chat. */
	@Unique
	private ChatStacker<GuiMessage, GuiMessage.Line> pvpclient$stacker() {
		if (pvpclient$stacker == null) {
			pvpclient$stacker = new ChatStacker<>();
		}
		return pvpclient$stacker;
	}

	@Unique
	private Map<GuiMessage, ChatDecoration.Extras> pvpclient$extras() {
		if (pvpclient$extras == null) {
			pvpclient$extras = new MapMaker().weakKeys().makeMap();
		}
		return pvpclient$extras;
	}

	@Shadow
	public abstract boolean isChatFocused();

	@Shadow
	public abstract void scrollChat(int dir);

	@Shadow
	public abstract int getLinesPerPage();

	@Shadow
	private int getWidth() {
		throw new AssertionError();
	}

	@Shadow
	private double getScale() {
		throw new AssertionError();
	}

	@Shadow
	private int getLineHeight() {
		throw new AssertionError();
	}

	/**
	 * A new message that passed the chat's filter, just before it is drawn and stored. Messages the client writes
	 * itself never sound: no other player wrote them.
	 */
	@Inject(method = ADD, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;"
		+ "addMessageToDisplayQueue(Lnet/minecraft/client/multiplayer/chat/GuiMessage;)V"))
	private void pvpclient$onArrival(CallbackInfo info, @Local GuiMessage message) {
		if (message.source() != GuiMessageSource.SYSTEM_CLIENT) {
			MentionAlert.onMessage(minecraft, message.content());
		}
		if (!ClientConfig.get(ChatOptions.ENABLED)) {
			pvpclient$stacker().forget();
			return;
		}
		int count = pvpclient$stackOnto(message);
		ChatDecoration.Extras extras = ChatDecoration.Extras.arrivingNow(ClientConfig.get(ChatOptions.TIMESTAMPS), count);
		if (!extras.isEmpty()) {
			pvpclient$extras().put(message, extras);
		}
	}

	/** How many times in a row {@code message} has now arrived; a repeat takes the previous one out of the chat. */
	@Unique
	private int pvpclient$stackOnto(GuiMessage message) {
		if (!ClientConfig.get(ChatOptions.STACK)) {
			pvpclient$stacker().forget();
			return 1;
		}
		String key = message.content().getString();
		GuiMessage previous = allMessages.isEmpty() ? null : allMessages.getFirst();
		int count = 1;
		if (previous != null && ChatRepeats.canStack(previous, message) && pvpclient$stacker().repeats(key, previous)) {
			count = pvpclient$stacker().nextCount();
			pvpclient$remove(previous);
		} else {
			pvpclient$stacker().forget();
		}
		// The message is stored first right after this, so it is the newest the next repeat will look for.
		pvpclient$stacker().remember(key, message, List.of());
		return count;
	}

	/** Takes the newest stored message and its drawn lines out of the chat. */
	@Unique
	private void pvpclient$remove(GuiMessage newest) {
		allMessages.removeFirst();
		pvpclient$extras().remove(newest);
		int before = trimmedMessages.size();
		trimmedMessages.removeIf(line -> line.parent() == newest);
		int removed = before - trimmedMessages.size();
		// A reader who has scrolled up stays on the same lines.
		if (removed > 0 && isChatFocused() && chatScrollbarPos > 0) {
			scrollChat(-removed);
		}
	}

	/** Splitting a message into lines is where its extras go, so redrawing the chat keeps them. */
	@WrapOperation(method = "addMessageToDisplayQueue", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/multiplayer/chat/GuiMessage;splitLines(Lnet/minecraft/client/gui/Font;I)Ljava/util/List;"))
	private List<FormattedCharSequence> pvpclient$decorate(GuiMessage message, Font font, int maxWidth,
			Operation<List<FormattedCharSequence>> original) {
		ChatDecoration.Extras extras = pvpclient$extras().get(message);
		if (extras == null) {
			return original.call(message, font, maxWidth);
		}
		GuiMessage shown = new GuiMessage(message.addedTime(), ChatDecoration.decorate(message.content(), extras),
			message.signature(), message.source(), message.tag());
		return original.call(shown, font, maxWidth);
	}

	/** The two limits of 100: drawn lines and stored messages. The typed-message history keeps its own. */
	@ModifyConstant(method = {"addMessageToDisplayQueue", "addMessageToQueue"},
		constant = @Constant(intValue = ChatOptions.VANILLA_HISTORY), require = 2)
	private int pvpclient$history(int limit) {
		return ClientConfig.get(ChatOptions.ENABLED) ? ClientConfig.get(ChatOptions.HISTORY) : limit;
	}

	@Override
	public GuiMessage pvpclient$messageAt(double x, double y, int screenHeight) {
		if (!isChatFocused()) {
			return null;
		}
		ChatGeometry geometry = new ChatGeometry(screenHeight, getScale(), getWidth(), getLineHeight(),
			getLinesPerPage(), chatScrollbarPos, trimmedMessages.size());
		int index = geometry.lineAt(x, y);
		return index == ChatGeometry.NONE ? null : trimmedMessages.get(index).parent();
	}
}
