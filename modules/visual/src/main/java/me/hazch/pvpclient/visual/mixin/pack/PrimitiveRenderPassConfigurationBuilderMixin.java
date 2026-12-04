package me.hazch.pvpclient.visual.mixin.pack;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.visual.terrain.PackTerrain;
import org.embeddedt.embeddium.impl.render.chunk.vertex.format.ChunkVertexType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.taumc.celeritas.impl.render.terrain.PrimitiveRenderPassConfigurationBuilder;

/**
 * Where the terrain passes get their vertex format. Celeritas's passes (solid, cutout, translucent) are static and each reads
 * the format itself when it is built; regions, meshes and shaders ask the pass for it ({@code getVertexTypeForPass}). So this,
 * and not the format given to the section manager, is what decides what the terrain is made of.
 */
@Mixin(value = PrimitiveRenderPassConfigurationBuilder.class, remap = false)
abstract class PrimitiveRenderPassConfigurationBuilderMixin {

	@WrapOperation(
		method = "builderForRenderType(IZ)Lorg/embeddedt/embeddium/impl/render/chunk/terrain/TerrainRenderPass$TerrainRenderPassBuilder;",
		at = @At(
			value = "FIELD",
			target = "Lorg/embeddedt/embeddium/impl/render/chunk/vertex/format/ChunkMeshFormats;VANILLA_LIKE:"
				+ "Lorg/embeddedt/embeddium/impl/render/chunk/vertex/format/ChunkVertexType;"
		)
	)
	private static ChunkVertexType pvpclient$packVertexType(Operation<ChunkVertexType> original) {
		return PackTerrain.vertexType(original.call());
	}
}
