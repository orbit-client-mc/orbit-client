package me.hazch.pvpclient.mixin;

import me.hazch.pvpclient.cosmetics.render.NameBadges;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The badge icon on a player's name tag. It goes into the name the game keeps for the frame, once that name is
 * final: whatever else changes how the name is fetched still runs first, and everything after (the width, the
 * background, the name tag cache, which keys on the text) sees the icon as part of the name.
 */
@Mixin(EntityRenderer.class)
abstract class EntityRendererBadgeMixin {

	@Unique
	private static final String EXTRACT_NAME_TAGS = "extractNameTags(Lnet/minecraft/world/entity/Entity;"
		+ "Lnet/minecraft/client/renderer/entity/state/EntityRenderState;FDD)V";

	@Inject(method = EXTRACT_NAME_TAGS, at = @At("TAIL"))
	private void pvpclient$badgeOnName(Entity entity, EntityRenderState state, float partialTicks, double nameDistance,
			double belowNameDistance, CallbackInfo info) {
		if (state.nameTag != null && entity instanceof Player) {
			state.nameTag = NameBadges.onNameTag(entity.getUUID(), state.nameTag);
		}
	}
}
