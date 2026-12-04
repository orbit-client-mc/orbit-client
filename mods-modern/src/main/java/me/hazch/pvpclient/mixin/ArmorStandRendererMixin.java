package me.hazch.pvpclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import me.hazch.pvpclient.probe.BareStandState;
import me.hazch.pvpclient.probe.BareStands;
import me.hazch.pvpclient.probe.BaseEntityRendering;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.ArmorStandRenderer;
import net.minecraft.client.renderer.entity.state.ArmorStandRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.decoration.ArmorStand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The short path of {@link BareStands}. Both methods name their parameters: the class also has bridge versions. */
@Mixin(ArmorStandRenderer.class)
abstract class ArmorStandRendererMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/decoration/ArmorStand;"
			+ "Lnet/minecraft/client/renderer/entity/state/ArmorStandRenderState;F)V", at = @At("HEAD"), cancellable = true)
	private void pvpclient$extractBareStand(ArmorStand stand, ArmorStandRenderState state, float partialTick,
			CallbackInfo info) {
		BaseEntityRendering renderer = (BaseEntityRendering) this;
		if (BareStands.takesShortPath(stand, renderer)) {
			renderer.pvpclient$extractBase(stand, state, partialTick);
			((BareStandState) state).pvpclient$markBare();
			info.cancel();
		}
	}

	// A state is made anew for every entity and frame, so the mark never outlives the frame it was set in.
	@Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/ArmorStandRenderState;"
			+ "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;"
			+ "Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V", at = @At("HEAD"), cancellable = true)
	private void pvpclient$submitBareStand(ArmorStandRenderState state, PoseStack pose, SubmitNodeCollector collector,
			CameraRenderState camera, CallbackInfo info) {
		if (((BareStandState) state).pvpclient$isBare()) {
			((BaseEntityRendering) this).pvpclient$submitBase(state, pose, collector, camera);
			info.cancel();
		}
	}
}
