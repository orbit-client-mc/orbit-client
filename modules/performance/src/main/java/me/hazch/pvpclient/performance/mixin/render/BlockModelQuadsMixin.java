package me.hazch.pvpclient.performance.mixin.render;

import java.util.List;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.performance.PerformanceOptions;
import net.minecraft.client.render.block.BlockModelRenderer;
import net.minecraft.client.render.model.block.BakedQuad;
import net.minecraft.client.render.vertex.BufferBuilder;
import net.minecraft.client.render.vertex.DefaultVertexFormat;
import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.util.math.Vec3i;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The model of a block that an entity draws by itself (an item frame's wooden frame, primed TNT, a falling block, the block an
 * enderman carries) goes through {@code renderQuads}, which in vanilla opens a buffer, adds one quad and draws it, once per quad:
 * some thirty draw calls for one item frame. Colour and normal are written to the last four vertices of the buffer, so each quad is
 * the same whether it is drawn alone or after others, and the quads can all go into one buffer and one draw. Same vertices, same
 * order, same picture.
 */
@Mixin(BlockModelRenderer.class)
abstract class BlockModelQuadsMixin {

	@Inject(method = "renderQuads(FFFFLjava/util/List;)V", at = @At("HEAD"), cancellable = true)
	private void pvpclient$oneDraw(float brightness, float red, float green, float blue, List<BakedQuad> quads, CallbackInfo ci) {
		if (quads.isEmpty() || !ClientConfig.get(PerformanceOptions.BATCHED_MODEL_QUADS)) {
			return;
		}
		Tesselator tesselator = Tesselator.getInstance();
		BufferBuilder buffer = tesselator.getBuffer();
		buffer.begin(GL11.GL_QUADS, DefaultVertexFormat.BLOCK_NORMALS);
		for (BakedQuad quad : quads) {
			buffer.vertices(quad.getVertices());
			if (quad.hasTint()) {
				buffer.setQuadColor(red * brightness, green * brightness, blue * brightness);
			} else {
				buffer.setQuadColor(brightness, brightness, brightness);
			}
			Vec3i normal = quad.getFace().getNormal();
			buffer.postNormal(normal.getX(), normal.getY(), normal.getZ());
		}
		tesselator.end();
		ci.cancel();
	}
}
