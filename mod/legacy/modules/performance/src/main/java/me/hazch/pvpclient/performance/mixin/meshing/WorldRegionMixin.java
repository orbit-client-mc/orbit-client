package me.hazch.pvpclient.performance.mixin.meshing;

import me.hazch.pvpclient.performance.meshing.Directions;
import me.hazch.pvpclient.performance.meshing.MeshScratch;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.WorldRegion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Light of slabs and stairs (the brightest neighbour) without a new position and array per lookup. */
@Mixin(WorldRegion.class)
abstract class WorldRegionMixin {

	@Redirect(method = "getBrightness", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/math/BlockPos;offset(Lnet/minecraft/util/math/Direction;)Lnet/minecraft/util/math/BlockPos;"))
	private BlockPos pvpclient$lightNeighbour(BlockPos pos, Direction direction) {
		return MeshScratch.get().lightOffset(pos, direction);
	}

	@Redirect(method = "getBrightness", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/math/Direction;values()[Lnet/minecraft/util/math/Direction;"))
	private Direction[] pvpclient$directions() {
		return Directions.ALL;
	}
}
