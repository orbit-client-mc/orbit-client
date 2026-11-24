package me.hazch.pvpclient.performance.mixin.meshing;

import java.util.BitSet;

import me.hazch.pvpclient.performance.meshing.MeshScratch;
import net.minecraft.block.Block;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.WorldView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Smooth lighting looks at about 15 neighbours per face; each one is a slot of this thread's ring instead of
 * a new {@link BlockPos} (see {@link MeshScratch}). The positions never leave {@code compute}.
 */
@Mixin(targets = "net.minecraft.client.render.block.BlockModelRenderer$AmbientOcclusionFace")
abstract class AmbientOcclusionFaceMixin {

	@Unique
	private MeshScratch pvpclient$scratch;

	@Inject(method = "compute", at = @At("HEAD"))
	private void pvpclient$startFace(WorldView world, Block block, BlockPos pos, Direction face, float[] faceShape,
			BitSet shapeState, CallbackInfo ci) {
		MeshScratch scratch = MeshScratch.get();
		scratch.resetRing();
		pvpclient$scratch = scratch;
	}

	@Redirect(method = "compute", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/math/BlockPos;offset(Lnet/minecraft/util/math/Direction;)Lnet/minecraft/util/math/BlockPos;"))
	private BlockPos pvpclient$neighbour(BlockPos pos, Direction direction) {
		return pvpclient$scratch.ringOffset(pos, direction);
	}
}
