package me.hazch.pvpclient.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.cosmetics.render.NameBadges;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The badge icon on the player list. The list measures and draws each row from the one name it asks for here, so the
 * column grows by the icon on its own. Only the drawn list: the narrator reads the names without it.
 */
@Mixin(PlayerTabOverlay.class)
abstract class PlayerTabOverlayBadgeMixin {

	@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/components/PlayerTabOverlay;getNameForDisplay(Lnet/minecraft/client/multiplayer/PlayerInfo;)Lnet/minecraft/network/chat/Component;"))
	private Component pvpclient$badgeOnRow(PlayerTabOverlay overlay, PlayerInfo player, Operation<Component> original) {
		return NameBadges.onPlayerList(player.getProfile().id(), original.call(overlay, player));
	}
}
