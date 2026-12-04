package me.hazch.pvpclient.cosmetics.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.core.render.LabelBadges;
import me.hazch.pvpclient.cosmetics.render.BadgeQuad;
import net.minecraft.client.gui.overlay.PlayerTabOverlay;
import net.minecraft.client.network.PlayerInfo;
import net.minecraft.client.render.TextRenderer;
import net.minecraft.resource.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;

/**
 * Icons on the player list. Vanilla asks for a row's name right before measuring it and right before drawing it,
 * so that call says whose row comes next. (The tab and performance modules also change this method; none of them
 * touches these calls.)
 */
@Mixin(PlayerTabOverlay.class)
abstract class PlayerTabOverlayBadgeMixin {

	@Unique
	private static final String RENDER = "render";

	@Unique
	private Identifier pvpclient$rowBadge;

	@WrapOperation(method = RENDER, at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/overlay/PlayerTabOverlay;getDisplayName(Lnet/minecraft/client/network/PlayerInfo;)Ljava/lang/String;"))
	private String pvpclient$rememberRow(PlayerTabOverlay overlay, PlayerInfo player, Operation<String> original) {
		pvpclient$rowBadge = LabelBadges.iconOf(player.getProfile().getId());
		return original.call(overlay, player);
	}

	/** The first width measured is the name's, for the width of the columns. */
	@WrapOperation(method = RENDER, at = @At(value = "INVOKE", ordinal = 0,
		target = "Lnet/minecraft/client/render/TextRenderer;getWidth(Ljava/lang/String;)I"))
	private int pvpclient$roomInColumn(TextRenderer text, String name, Operation<Integer> original) {
		int width = original.call(text, name);
		return pvpclient$rowBadge == null ? width : width + LabelBadges.ROOM;
	}

	/** Only the two draws of a row's name (spectator or not) lie in this slice. */
	@WrapOperation(method = RENDER,
		slice = @Slice(
			from = @At(value = "INVOKE",
				target = "Lnet/minecraft/client/network/PlayerInfo;getGameMode()Lnet/minecraft/world/WorldSettings$GameMode;"),
			to = @At(value = "INVOKE",
				target = "Lnet/minecraft/client/gui/overlay/PlayerTabOverlay;renderPing(IIILnet/minecraft/client/network/PlayerInfo;)V")),
		at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/render/TextRenderer;drawWithShadow(Ljava/lang/String;FFI)I"))
	private int pvpclient$drawRowBadge(TextRenderer text, String name, float x, float y, int color,
			Operation<Integer> original) {
		if (pvpclient$rowBadge == null) {
			return original.call(text, name, x, y, color);
		}
		BadgeQuad.draw(pvpclient$rowBadge, x, y, color);
		return original.call(text, name, x + LabelBadges.ROOM, y, color);
	}
}
