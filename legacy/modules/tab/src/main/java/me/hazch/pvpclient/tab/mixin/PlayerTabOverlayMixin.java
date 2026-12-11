package me.hazch.pvpclient.tab.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.tab.TabOptions;
import me.hazch.pvpclient.tab.TabPing;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.overlay.PlayerTabOverlay;
import net.minecraft.client.network.PlayerInfo;
import net.minecraft.client.render.TextRenderer;
import net.minecraft.network.Connection;
import net.minecraft.text.Text;
import org.objectweb.asm.Opcodes;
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
 * The configurable player list. With {@link TabOptions#ENABLED} off every hook returns what vanilla had.
 * (The performance module caches the sorting of this same list; neither touches the other's call.)
 */
@Mixin(PlayerTabOverlay.class)
abstract class PlayerTabOverlayMixin {

	@Unique
	private static final String RENDER = "render";

	/** The room vanilla leaves for the ping icon in each column. */
	@Unique
	private static final int PVPCLIENT$VANILLA_PING_ROOM = 13;

	@Unique
	private static final int PVPCLIENT$NO_PING_ROOM = 2;

	@Unique
	private static final int PVPCLIENT$NUMBER_GAP = 3;

	@Unique
	private static final int PVPCLIENT$PLAIN = 0xFFFFFF;

	@Unique
	private static final int PVPCLIENT$OPAQUE = 0xFF000000;

	@Shadow
	@Final
	private Minecraft minecraft;

	@Inject(method = "renderPing", at = @At("HEAD"), cancellable = true)
	private void pvpclient$ping(int width, int x, int y, PlayerInfo player, CallbackInfo ci) {
		if (!ClientConfig.get(TabOptions.ENABLED)) {
			return;
		}
		TabOptions.PingStyle style = ClientConfig.get(TabOptions.PING_STYLE);
		int ping = player.getPing();
		if (style == TabOptions.PingStyle.NONE || TabPing.isHidden(ping, ClientConfig.get(TabOptions.HIDE_PING_BELOW))) {
			ci.cancel();
			return;
		}
		if (style == TabOptions.PingStyle.NUMBER) {
			TextRenderer text = minecraft.textRenderer;
			String label = TabPing.label(ping);
			int color = ClientConfig.get(TabOptions.PING_COLORS) ? TabPing.color(ping) : PVPCLIENT$PLAIN;
			text.drawWithShadow(label, x + width - 1 - text.getWidth(label), y, PVPCLIENT$OPAQUE | color);
			ci.cancel();
		}
	}

	/** A number needs more room than the icon, or it would be drawn over long names. */
	@ModifyConstant(method = RENDER, constant = @Constant(intValue = PVPCLIENT$VANILLA_PING_ROOM))
	private int pvpclient$pingRoom(int room) {
		if (!ClientConfig.get(TabOptions.ENABLED)) {
			return room;
		}
		return switch (ClientConfig.get(TabOptions.PING_STYLE)) {
			case BARS -> room;
			case NUMBER -> minecraft.textRenderer.getWidth(TabPing.WIDEST_LABEL) + PVPCLIENT$NUMBER_GAP;
			case NONE -> PVPCLIENT$NO_PING_ROOM;
		};
	}

	/** Vanilla draws heads when the connection is encrypted (online-mode servers). */
	@WrapOperation(method = RENDER, at = @At(value = "INVOKE", target = "Lnet/minecraft/network/Connection;isEncrypted()Z"))
	private boolean pvpclient$heads(Connection connection, Operation<Boolean> original) {
		return original.call(connection) && !pvpclient$hides(TabOptions.SHOW_HEADS);
	}

	@ModifyExpressionValue(method = RENDER, at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
		target = "Lnet/minecraft/client/gui/overlay/PlayerTabOverlay;header:Lnet/minecraft/text/Text;"))
	private Text pvpclient$header(Text header) {
		return pvpclient$hides(TabOptions.SHOW_HEADER) ? null : header;
	}

	@ModifyExpressionValue(method = RENDER, at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
		target = "Lnet/minecraft/client/gui/overlay/PlayerTabOverlay;footer:Lnet/minecraft/text/Text;"))
	private Text pvpclient$footer(Text footer) {
		return pvpclient$hides(TabOptions.SHOW_FOOTER) ? null : footer;
	}

	@Unique
	private static boolean pvpclient$hides(Option.Bool shown) {
		return ClientConfig.get(TabOptions.ENABLED) && !ClientConfig.get(shown);
	}
}
