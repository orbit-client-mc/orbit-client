package me.hazch.pvpclient.visual.mixin.pack;

import me.hazch.pvpclient.visual.post.PackBridge;
import org.embeddedt.embeddium.impl.gl.shader.GlProgram;
import org.embeddedt.embeddium.impl.render.chunk.ShaderChunkRenderer;
import org.embeddedt.embeddium.impl.render.chunk.shader.ChunkShaderInterface;
import org.embeddedt.embeddium.impl.render.chunk.shader.ChunkShaderOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Celeritas asks for the terrain program of each pass as the pass begins. While a shader pack draws the world into its own
 * buffers the answer is the pack's program; in every other case, and whenever the pack cannot give one, Celeritas builds
 * its own as it always did.
 */
@Mixin(value = ShaderChunkRenderer.class, remap = false)
abstract class ShaderChunkRendererMixin {

	@Inject(method = "compileProgram", at = @At("HEAD"), cancellable = true)
	private void pvpclient$packProgram(ChunkShaderOptions options, CallbackInfoReturnable<GlProgram<ChunkShaderInterface>> cir) {
		GlProgram<ChunkShaderInterface> program = PackBridge.terrainProgram(options);
		if (program != null) {
			cir.setReturnValue(program);
		}
	}
}
