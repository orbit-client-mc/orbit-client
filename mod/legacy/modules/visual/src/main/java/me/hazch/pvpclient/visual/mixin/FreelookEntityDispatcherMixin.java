package me.hazch.pvpclient.visual.mixin;

import me.hazch.pvpclient.visual.freelook.Freelook;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Name tags, dropped items, projectiles and other flat sprites face the freelook camera. */
@Mixin(EntityRenderDispatcher.class)
abstract class FreelookEntityDispatcherMixin {

	@Shadow
	public float cameraYaw;

	@Shadow
	public float cameraPitch;

	@Inject(method = "prepare", at = @At("TAIL"))
	private void pvpclient$freelookBillboards(CallbackInfo ci) {
		cameraYaw = Freelook.yaw(cameraYaw);
		cameraPitch = Freelook.pitch(cameraPitch);
	}
}
