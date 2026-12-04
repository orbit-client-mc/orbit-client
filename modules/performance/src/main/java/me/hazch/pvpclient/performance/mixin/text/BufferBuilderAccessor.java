package me.hazch.pvpclient.performance.mixin.text;

import java.nio.IntBuffer;

import net.minecraft.client.render.vertex.BufferBuilder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** What a bulk copy of packed vertices into a {@link BufferBuilder} needs (see {@code BulkVertices}). */
@Mixin(BufferBuilder.class)
public interface BufferBuilderAccessor {

	@Accessor("intBuffer")
	IntBuffer pvpclient$intBuffer();

	@Accessor("vertexCount")
	int pvpclient$vertexCount();

	@Accessor("vertexCount")
	void pvpclient$setVertexCount(int vertexCount);

	@Invoker("grow")
	void pvpclient$grow(int ints);
}
