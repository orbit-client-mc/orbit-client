package me.hazch.pvpclient.visual.mixin;

import me.hazch.pvpclient.visual.fog.Fog;
import me.hazch.pvpclient.visual.view.Distractions;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Fog distances and the damage shake of the camera. Fog: {@code setupFog} calls {@code fogStart}/{@code fogEnd}
 * five times each, in this order: blindness (two branches), then the open-air branch (the sky pass with mode
 * -1, then the world), then the Nether's thick fog. Only the world (ordinal 3) and the thick fog (ordinal 4)
 * are touched; water, lava and blindness keep vanilla's.
 */
@Mixin(GameRenderer.class)
abstract class GameRendererViewMixin {

	private static final String SET_START = "Lnet/minecraft/client/render/platform/GlStateManager;fogStart(F)V";
	private static final String SET_END = "Lnet/minecraft/client/render/platform/GlStateManager;fogEnd(F)V";
	private static final String ROTATE = "Lnet/minecraft/client/render/platform/GlStateManager;rotatef(FFFF)V";

	@Shadow
	private float renderDistance;

	@ModifyArg(method = "setupFog", at = @At(value = "INVOKE", target = SET_START, ordinal = 3))
	private float pvpclient$fogStart(float vanilla) {
		return Fog.start(vanilla, renderDistance);
	}

	@ModifyArg(method = "setupFog", at = @At(value = "INVOKE", target = SET_END, ordinal = 3))
	private float pvpclient$fogEnd(float vanilla) {
		return Fog.end(vanilla, renderDistance);
	}

	@ModifyArg(method = "setupFog", at = @At(value = "INVOKE", target = SET_START, ordinal = 4))
	private float pvpclient$thickFogStart(float vanilla) {
		return Fog.thick(vanilla, false);
	}

	@ModifyArg(method = "setupFog", at = @At(value = "INVOKE", target = SET_END, ordinal = 4))
	private float pvpclient$thickFogEnd(float vanilla) {
		return Fog.thick(vanilla, true);
	}

	/** The roll when taking damage is the third rotation of {@code applyHurtCam} (the first is the death tilt). */
	@ModifyArg(method = "applyHurtCam", at = @At(value = "INVOKE", target = ROTATE, ordinal = 2), index = 0)
	private float pvpclient$hurtRoll(float vanilla) {
		return Distractions.hurtRoll(vanilla);
	}
}
