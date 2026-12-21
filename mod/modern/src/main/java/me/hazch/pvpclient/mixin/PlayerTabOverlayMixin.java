package me.hazch.pvpclient.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.tab.TabOptions;
import me.hazch.pvpclient.tab.TabPing;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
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

/** The configurable player list of the tab module. With {@link TabOptions#ENABLED} off every hook keeps vanilla's. */
@Mixin(PlayerTabOverlay.class)
abstract class PlayerTabOverlayMixin {

	@Unique
	private static final String EXTRACT = "extractRenderState";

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

	@Inject(method = "extractPingIcon", at = @At("HEAD"), cancellable = true)
	private void pvpclient$ping(GuiGraphicsExtractor graphics, int slotWidth, int x, int y, PlayerInfo player,
			CallbackInfo ci) {
		if (!ClientConfig.get(TabOptions.ENABLED)) {
			return;
		}
		TabOptions.PingStyle style = ClientConfig.get(TabOptions.PING_STYLE);
		int ping = player.getLatency();
		if (style == TabOptions.PingStyle.NONE || TabPing.isHidden(ping, ClientConfig.get(TabOptions.HIDE_PING_BELOW))) {
			ci.cancel();
			return;
		}
		if (style == TabOptions.PingStyle.NUMBER) {
			Font font = minecraft.font;
			String label = TabPing.label(ping);
			int color = ClientConfig.get(TabOptions.PING_COLORS) ? TabPing.color(ping) : PVPCLIENT$PLAIN;
			graphics.text(font, label, x + slotWidth - 1 - font.width(label), y, PVPCLIENT$OPAQUE | color, true);
			ci.cancel();
		}
	}

	/** A number needs more room than the icon, or it would be drawn over long names. */
	@ModifyConstant(method = EXTRACT, constant = @Constant(intValue = PVPCLIENT$VANILLA_PING_ROOM))
	private int pvpclient$pingRoom(int room) {
		if (!ClientConfig.get(TabOptions.ENABLED)) {
			return room;
		}
		return switch (ClientConfig.get(TabOptions.PING_STYLE)) {
			case BARS -> room;
			case NUMBER -> minecraft.font.width(TabPing.WIDEST_LABEL) + PVPCLIENT$NUMBER_GAP;
			case NONE -> PVPCLIENT$NO_PING_ROOM;
		};
	}

	/** Vanilla draws heads on online-mode servers. */
	@WrapOperation(method = EXTRACT, at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/multiplayer/ClientPacketListener;onlineMode()Z"))
	private boolean pvpclient$heads(ClientPacketListener connection, Operation<Boolean> original) {
		return original.call(connection) && !pvpclient$hides(TabOptions.SHOW_HEADS);
	}

	@ModifyExpressionValue(method = EXTRACT, at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
		target = "Lnet/minecraft/client/gui/components/PlayerTabOverlay;header:Lnet/minecraft/network/chat/Component;"))
	private Component pvpclient$header(Component header) {
		return pvpclient$hides(TabOptions.SHOW_HEADER) ? null : header;
	}

	@ModifyExpressionValue(method = EXTRACT, at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
		target = "Lnet/minecraft/client/gui/components/PlayerTabOverlay;footer:Lnet/minecraft/network/chat/Component;"))
	private Component pvpclient$footer(Component footer) {
		return pvpclient$hides(TabOptions.SHOW_FOOTER) ? null : footer;
	}

	@Unique
	private static boolean pvpclient$hides(Option.Bool shown) {
		return ClientConfig.get(TabOptions.ENABLED) && !ClientConfig.get(shown);
	}
}
