package me.hazch.pvpclient.performance.text;

import java.nio.IntBuffer;

import me.hazch.pvpclient.performance.mixin.text.BufferBuilderAccessor;
import net.minecraft.client.render.vertex.BufferBuilder;

/**
 * Copies packed vertices into a building {@link BufferBuilder} in one go, as its own {@code vertices(int[])} does but
 * for part of an array. Render thread only.
 */
public final class BulkVertices {

	private BulkVertices() {
	}

	/**
	 * @param intsPerVertex the size of one vertex of the buffer's format, in ints; {@code data} must be in that format
	 */
	public static void put(BufferBuilder buffer, int[] data, int length, int intsPerVertex) {
		BufferBuilderAccessor access = (BufferBuilderAccessor) buffer;
		int vertexCount = access.pvpclient$vertexCount();
		int start = vertexCount * intsPerVertex;
		// grow() measures the room left from the int buffer's position, which per-element writes never move.
		access.pvpclient$intBuffer().position(start);
		access.pvpclient$grow(length);
		IntBuffer ints = access.pvpclient$intBuffer();
		ints.position(start);
		ints.put(data, 0, length);
		access.pvpclient$setVertexCount(vertexCount + length / intsPerVertex);
	}
}
