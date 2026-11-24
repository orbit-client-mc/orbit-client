package me.hazch.pvpclient.performance.mixin.meshing;

import java.util.BitSet;

import me.hazch.pvpclient.performance.meshing.Directions;
import me.hazch.pvpclient.performance.meshing.MeshScratch;
import net.minecraft.client.render.block.BlockModelRenderer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Block meshing without per-block garbage (see {@link MeshScratch}): the face neighbour, the flat-lit quad light
 * neighbour and the shape bits reuse per-thread objects, and {@code Direction.values()} a shared array.
 */
@Mixin(BlockModelRenderer.class)
abstract class BlockModelRendererMixin {

	@Redirect(method = {"tesselateWithAmbientOcclusion", "tesselateWithoutAmbientOcclusion"},
		at = @At(value = "INVOKE", target = "Lnet/minecraft/util/math/BlockPos;offset(Lnet/minecraft/util/math/Direction;)Lnet/minecraft/util/math/BlockPos;"), require = 2)
	private BlockPos pvpclient$faceNeighbour(BlockPos pos, Direction direction) {
		return MeshScratch.get().faceOffset(pos, direction);
	}

	@Redirect(method = "tesselateFaceWithoutAmbientOcclusion", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/math/BlockPos;offset(Lnet/minecraft/util/math/Direction;)Lnet/minecraft/util/math/BlockPos;"))
	private BlockPos pvpclient$quadNeighbour(BlockPos pos, Direction direction) {
		return MeshScratch.get().quadOffset(pos, direction);
	}

	@Redirect(method = "tesselateWithAmbientOcclusion", at = @At(value = "NEW", target = "java/util/BitSet"))
	private BitSet pvpclient$shapeState(int bits) {
		return MeshScratch.get().shapeState();
	}

	@Redirect(method = {"tesselateWithAmbientOcclusion", "tesselateWithoutAmbientOcclusion", "computeFaceShape"},
		at = @At(value = "INVOKE", target = "Lnet/minecraft/util/math/Direction;values()[Lnet/minecraft/util/math/Direction;"), require = 3)
	private Direction[] pvpclient$directions() {
		return Directions.ALL;
	}
}
