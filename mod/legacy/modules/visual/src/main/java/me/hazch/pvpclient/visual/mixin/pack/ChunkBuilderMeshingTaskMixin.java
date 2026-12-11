package me.hazch.pvpclient.visual.mixin.pack;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.visual.terrain.BlockIdTable;
import me.hazch.pvpclient.visual.terrain.PackBlockContext;
import me.hazch.pvpclient.visual.terrain.PackTerrain;
import net.minecraft.block.state.BlockState;
import net.minecraft.client.render.block.BlockRenderDispatcher;
import net.minecraft.client.render.vertex.BufferBuilder;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.taumc.celeritas.impl.render.terrain.compile.task.ChunkBuilderMeshingTask;

/**
 * Tells the vertex encoder which block it is writing, right as the block's quads are made: the encoder runs a few calls later
 * on the same thread, for that block, so the id kept in {@link PackBlockContext} is the block's.
 *
 * <p>The id is the one the pack's {@code block.properties} gives the block's state, or the block's own number when it does
 * not list it ({@link BlockIdTable}). Water and lava are drawn by the same call, so they get theirs here too.
 */
@Mixin(value = ChunkBuilderMeshingTask.class, remap = false)
abstract class ChunkBuilderMeshingTaskMixin {

	@WrapOperation(
		method = "execute",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/render/block/BlockRenderDispatcher;render(Lnet/minecraft/block/state/BlockState;"
				+ "Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/world/WorldView;Lnet/minecraft/client/render/vertex/BufferBuilder;)Z",
			remap = true
		)
	)
	private boolean pvpclient$blockId(BlockRenderDispatcher dispatcher, BlockState state, BlockPos pos, WorldView world,
			BufferBuilder builder, Operation<Boolean> original) {
		if (PackTerrain.packMeshes()) {
			PackBlockContext.set(BlockIdTable.idOf(state));
		}
		return original.call(dispatcher, state, pos, world, builder);
	}
}
