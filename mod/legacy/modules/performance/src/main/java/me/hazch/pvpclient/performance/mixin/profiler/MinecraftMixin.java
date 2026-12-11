package me.hazch.pvpclient.performance.mixin.profiler;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.performance.profiler.FrameProfiler;
import net.minecraft.client.Minecraft;
import net.minecraft.util.profiler.Profiler;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Vanilla only records profiler sections while the F3 pie chart is shown; keep recording for the overlay. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {

	@WrapOperation(
		method = "runGame",
		at = @At(value = "FIELD", target = "Lnet/minecraft/util/profiler/Profiler;profiling:Z", opcode = Opcodes.PUTFIELD)
	)
	private void pvpclient$keepProfiling(Profiler profiler, boolean value, Operation<Void> original) {
		original.call(profiler, value || FrameProfiler.isActive());
	}
}
