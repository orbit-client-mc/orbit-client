package me.hazch.pvpclient.visual.mixin;

import me.hazch.pvpclient.visual.freelook.Freelook;
import net.minecraft.client.render.block.entity.BlockEntityRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The same for what block entities draw facing the camera. */
@Mixin(BlockEntityRenderDispatcher.class)
abstract class FreelookBlockEntityDispatcherMixin {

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
