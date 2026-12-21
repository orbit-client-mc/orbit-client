package me.hazch.pvpclient.chat.mixin;

import java.util.ArrayList;
import java.util.List;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import me.hazch.pvpclient.chat.ChatDecoration;
import me.hazch.pvpclient.chat.ChatLineSource;
import me.hazch.pvpclient.chat.ChatMessageLookup;
import me.hazch.pvpclient.chat.ChatOptions;
import me.hazch.pvpclient.chat.ChatStacker;
import me.hazch.pvpclient.chat.LegacyChatOptions;
import me.hazch.pvpclient.chat.MentionAlert;
import me.hazch.pvpclient.core.config.ClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ChatMessage;
import net.minecraft.client.gui.chat.ChatGui;
import net.minecraft.client.render.Window;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The configurable chat. With {@link ChatOptions#ENABLED} off every hook that changes the chat returns what
 * vanilla had. Messages are decorated on their way in, after vanilla has logged them, so the log keeps the
 * server's text. Whatever the options, each drawn line remembers its message so that it can be copied.
 */
@Mixin(ChatGui.class)
abstract class ChatGuiMixin implements ChatMessageLookup {

	/** Where the game starts drawing the chat, in GUI pixels from the left and from the bottom. */
	@Unique
	private static final int PVPCLIENT$LEFT = 3;

	@Unique
	private static final int PVPCLIENT$BOTTOM = 27;

	@Shadow
	@Final
	private Minecraft minecraft;

	@Shadow
	private int scroll;

	@Shadow
	public abstract int getWidth();

	@Shadow
	public abstract float getChatScale();

	@Shadow
	public abstract int getVisibleLineCount();

	/** The first add of the private method puts a wrapped line in the chat; its message is the whole text. */
	@WrapOperation(method = ADD_PRIVATE, at = @At(value = "INVOKE",
		target = "Ljava/util/List;add(ILjava/lang/Object;)V", ordinal = 0))
	private void pvpclient$rememberSource(List<Object> lines, int index, Object line, Operation<Void> original,
			@Local(argsOnly = true) Text message) {
		((ChatLineSource) line).pvpclient$setSource(message);
		original.call(lines, index, line);
	}

	/** The same measurements as {@code getMessageAt}, but the whole row counts, not only where there is text. */
	@Override
	public Text pvpclient$messageAt(int mouseX, int mouseY) {
		if (!isChatFocused()) {
			return null;
		}
		int guiScale = new Window(minecraft).getScale();
		float scale = getChatScale();
		int x = MathHelper.floor((mouseX / guiScale - PVPCLIENT$LEFT) / scale);
		int y = MathHelper.floor((mouseY / guiScale - PVPCLIENT$BOTTOM) / scale);
		if (x < 0 || y < 0 || x > MathHelper.floor(getWidth() / scale)) {
			return null;
		}
		int row = y / minecraft.textRenderer.fontHeight;
		int index = row + scroll;
		if (row >= getVisibleLineCount() || index >= trimmedMessages.size()) {
			return null;
		}
		return ((ChatLineSource) trimmedMessages.get(index)).pvpclient$source();
	}

	@Unique
	private static final String ADD_PUBLIC = "addMessage(Lnet/minecraft/text/Text;I)V";

	@Unique
	private static final String ADD_PRIVATE = "addMessage(Lnet/minecraft/text/Text;IIZ)V";

	@Unique
	private static final int PVPCLIENT$ALPHA_SHIFT = 24;

	@Unique
	private static final int PVPCLIENT$PERCENT = 100;

	@Shadow
	@Final
	private List<ChatMessage> messages;

	@Shadow
	@Final
	private List<ChatMessage> trimmedMessages;

	@Unique
	private final ChatStacker<ChatMessage, ChatMessage> pvpclient$stacker = new ChatStacker<>();

	@Shadow
	public abstract void scroll(int lines);

	@Shadow
	public abstract boolean isChatFocused();

	@WrapOperation(method = ADD_PUBLIC, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/chat/ChatGui;" + ADD_PRIVATE))
	private void pvpclient$decorate(ChatGui chat, Text message, int id, int time, boolean deleted,
			Operation<Void> original) {
		// Only new messages come through here: rebuilding the chat uses the private add. One with an id is a counter
		// a plugin keeps rewriting, which would sound over and over.
		if (id == 0) {
			MentionAlert.onMessage(minecraft, message);
		}
		// Messages with an id replace each other already (plugins use them for live counters); leave them alone.
		if (!ClientConfig.get(ChatOptions.ENABLED) || id != 0) {
			pvpclient$stacker.forget();
			original.call(chat, message, id, time, deleted);
			return;
		}
		boolean stack = ClientConfig.get(ChatOptions.STACK);
		String key = message.getFormattedString();
		int count = 1;
		if (stack && !messages.isEmpty() && pvpclient$stacker.repeats(key, messages.get(0))) {
			count = pvpclient$stacker.nextCount();
			pvpclient$removeLast();
		} else {
			pvpclient$stacker.forget();
		}
		ChatMessage previousTop = trimmedMessages.isEmpty() ? null : trimmedMessages.get(0);
		Text shown = ChatDecoration.decorate(message, ClientConfig.get(ChatOptions.TIMESTAMPS), count);
		original.call(chat, shown, id, time, deleted);
		if (stack && !messages.isEmpty()) {
			List<ChatMessage> added = pvpclient$linesAbove(previousTop);
			// The stacker counts from what it holds; after a removal it still holds the run.
			pvpclient$stacker.remember(key, messages.get(0), added);
		}
	}

	/** Takes the last message and its drawn lines out of the chat. */
	@Unique
	private void pvpclient$removeLast() {
		messages.remove(0);
		int removed = 0;
		for (ChatMessage line : pvpclient$stacker.lines()) {
			for (int i = 0; i < trimmedMessages.size(); i++) {
				if (trimmedMessages.get(i) == line) {
					trimmedMessages.remove(i);
					removed++;
					break;
				}
			}
		}
		// A reader who has scrolled up stays on the same lines.
		if (removed > 0 && isChatFocused()) {
			scroll(-removed);
		}
	}

	/** The lines now above {@code previousTop}: those of the message just added (newest first). */
	@Unique
	private List<ChatMessage> pvpclient$linesAbove(ChatMessage previousTop) {
		List<ChatMessage> added = new ArrayList<>(1);
		for (ChatMessage line : trimmedMessages) {
			if (line == previousTop) {
				break;
			}
			added.add(line);
		}
		return added;
	}

	/** Both the rebuilt and the cleared chat make new lines, so the remembered ones are gone. */
	@Inject(method = {"reset", "clear"}, at = @At("HEAD"))
	private void pvpclient$forget(CallbackInfo ci) {
		pvpclient$stacker.forget();
	}

	/** The two limits of 100 in the private add: drawn lines and stored messages. */
	@ModifyConstant(method = ADD_PRIVATE, constant = @Constant(intValue = ChatOptions.VANILLA_HISTORY))
	private int pvpclient$history(int limit) {
		return ClientConfig.get(ChatOptions.ENABLED) ? ClientConfig.get(ChatOptions.HISTORY) : limit;
	}

	/** The first fill of the line loop is a line's background; its colour carries only the alpha. */
	@ModifyArg(method = "render", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/chat/ChatGui;fill(IIIII)V", ordinal = 0), index = 4)
	private int pvpclient$background(int color) {
		if (!ClientConfig.get(ChatOptions.ENABLED)) {
			return color;
		}
		int alpha = (color >>> PVPCLIENT$ALPHA_SHIFT) * ClientConfig.get(LegacyChatOptions.BACKGROUND)
			/ PVPCLIENT$PERCENT;
		return alpha << PVPCLIENT$ALPHA_SHIFT;
	}
}
