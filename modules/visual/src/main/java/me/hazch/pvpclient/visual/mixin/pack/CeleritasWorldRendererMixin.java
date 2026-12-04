package me.hazch.pvpclient.visual.mixin.pack;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.visual.terrain.PackTerrain;
import org.embeddedt.embeddium.impl.render.chunk.vertex.format.ChunkVertexType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.taumc.celeritas.impl.render.terrain.CeleritasWorldRenderer;

/** With a shader pack, the chunk meshes carry the normal, tangent and block id the pack's terrain program reads. */
@Mixin(value = CeleritasWorldRenderer.class, remap = false)
abstract class CeleritasWorldRendererMixin {

	@WrapOperation(
		method = "createRenderSectionManager(Lorg/embeddedt/embeddium/impl/gl/device/CommandList;)"
			+ "Lorg/taumc/celeritas/impl/render/terrain/PrimitiveRenderSectionManager;",
		at = @At(
			value = "FIELD",
			target = "Lorg/embeddedt/embeddium/impl/render/chunk/vertex/format/ChunkMeshFormats;VANILLA_LIKE:"
				+ "Lorg/embeddedt/embeddium/impl/render/chunk/vertex/format/ChunkVertexType;"
		)
	)
	private ChunkVertexType pvpclient$packVertexType(Operation<ChunkVertexType> original) {
		return PackTerrain.vertexType(original.call());
	}
}
