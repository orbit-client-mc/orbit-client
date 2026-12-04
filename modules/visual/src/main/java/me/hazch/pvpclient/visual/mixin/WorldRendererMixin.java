package me.hazch.pvpclient.visual.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.visual.outline.BlockOutline;
import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.client.render.world.WorldRenderer;
import net.minecraft.util.math.Box;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The block outline: colour, width and fill. Only inside {@code renderBlockOutline}, not the other outline callers. */
@Mixin(WorldRenderer.class)
abstract class WorldRendererMixin {

	@WrapOperation(
		method = "renderBlockOutline",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/platform/GlStateManager;color4f(FFFF)V")
	)
	private void pvpclient$outlineColor(float red, float green, float blue, float alpha, Operation<Void> original) {
		if (BlockOutline.enabled()) {
			BlockOutline.applyColor(BlockOutline.color(), BlockOutline.outlineOpacity());
		} else {
			original.call(red, green, blue, alpha);
		}
	}

	@WrapOperation(
		method = "renderBlockOutline",
		at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11;glLineWidth(F)V")
	)
	private void pvpclient$outlineWidth(float width, Operation<Void> original) {
		original.call(BlockOutline.enabled() ? BlockOutline.width() : width);
	}

	@WrapOperation(
		method = "renderBlockOutline",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/world/WorldRenderer;renderOutlineShape(Lnet/minecraft/util/math/Box;)V")
	)
	private void pvpclient$outlineFill(Box shape, Operation<Void> original) {
		if (!BlockOutline.enabled()) {
			original.call(shape);
			return;
		}
		// Fill first, so the lines (drawn with the colour set above) are on top of it.
		BlockOutline.fill(shape);
		BlockOutline.applyColor(BlockOutline.color(), BlockOutline.outlineOpacity());
		original.call(shape);
	}
}
