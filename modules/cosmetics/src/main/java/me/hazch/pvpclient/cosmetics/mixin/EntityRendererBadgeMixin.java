package me.hazch.pvpclient.cosmetics.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import me.hazch.pvpclient.core.render.LabelBadges;
import me.hazch.pvpclient.cosmetics.render.BadgeQuad;
import net.minecraft.client.render.TextRenderer;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.resource.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The icon on a name tag drawn the vanilla way (the batched way is in the performance module, which cancels this
 * method before its body). The name counts as wider by the icon, so the background grows and the whole line stays
 * centred; each of the two text draws then moves right and the icon goes where it started.
 */
@Mixin(EntityRenderer.class)
abstract class EntityRendererBadgeMixin {

	@Unique
	private static final String LABEL = "renderNameTag(Lnet/minecraft/entity/Entity;Ljava/lang/String;DDDI)V";

	@WrapOperation(method = LABEL, at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/render/TextRenderer;getWidth(Ljava/lang/String;)I"))
	private int pvpclient$roomForBadge(TextRenderer text, String name, Operation<Integer> original,
			@Local(argsOnly = true) Entity entity) {
		int width = original.call(text, name);
		return LabelBadges.forName(entity) == null ? width : width + LabelBadges.ROOM;
	}

	@WrapOperation(method = LABEL, at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/render/TextRenderer;draw(Ljava/lang/String;III)I"))
	private int pvpclient$drawBadge(TextRenderer text, String name, int x, int y, int color, Operation<Integer> original,
			@Local(argsOnly = true) Entity entity) {
		Identifier badge = LabelBadges.forName(entity);
		if (badge == null) {
			return original.call(text, name, x, y, color);
		}
		int end = original.call(text, name, x + LabelBadges.ROOM, y, color);
		BadgeQuad.draw(badge, x, y, color);
		return end;
	}
}
