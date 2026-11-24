package me.hazch.pvpclient.performance.nametag;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Label vertices in vanilla's particle layout (position 3 floats, texture 2 floats, colour 4 bytes, lightmap 2
 * shorts; 28 bytes), written straight into a direct buffer that GL reads as client arrays. Vanilla's
 * {@code BufferBuilder} walks its format element by element for every value, which costs more than the drawing
 * when hundreds of holograms are on screen. The same vertices are drawn twice (see-through, then depth-tested),
 * only changing their alpha in place. Render thread only.
 */
final class LabelVertices {

	static final int STRIDE = 28;
	static final int TEXTURE_OFFSET = 12;
	static final int COLOR_OFFSET = 20;
	static final int LIGHT_OFFSET = 24;
	private static final int ALPHA_OFFSET = COLOR_OFFSET + 3;
	private static final int INITIAL_VERTICES = 4096;

	private ByteBuffer buffer = allocate(INITIAL_VERTICES * STRIDE);
	private int count;

	void add(float x, float y, float z, float u, float v, int red, int green, int blue, int alpha, int lightU, int lightV) {
		if ((count + 1) * STRIDE > buffer.capacity()) {
			grow();
		}
		int at = count * STRIDE;
		buffer.putFloat(at, x);
		buffer.putFloat(at + 4, y);
		buffer.putFloat(at + 8, z);
		buffer.putFloat(at + TEXTURE_OFFSET, u);
		buffer.putFloat(at + TEXTURE_OFFSET + 4, v);
		buffer.put(at + COLOR_OFFSET, (byte) red);
		buffer.put(at + COLOR_OFFSET + 1, (byte) green);
		buffer.put(at + COLOR_OFFSET + 2, (byte) blue);
		buffer.put(at + ALPHA_OFFSET, (byte) alpha);
		buffer.putShort(at + LIGHT_OFFSET, (short) lightU);
		buffer.putShort(at + LIGHT_OFFSET + 2, (short) lightV);
		count++;
	}

	void setAlpha(int alpha) {
		byte value = (byte) alpha;
		for (int at = ALPHA_OFFSET, end = count * STRIDE; at < end; at += STRIDE) {
			buffer.put(at, value);
		}
	}

	/** The vertex data, position 0; valid until the next {@link #add}. */
	ByteBuffer buffer() {
		buffer.position(0);
		return buffer;
	}

	int count() {
		return count;
	}

	boolean isEmpty() {
		return count == 0;
	}

	void clear() {
		count = 0;
	}

	private void grow() {
		ByteBuffer larger = allocate(buffer.capacity() * 2);
		ByteBuffer used = buffer.duplicate();
		used.position(0).limit(count * STRIDE);
		larger.put(used);
		buffer = larger;
	}

	private static ByteBuffer allocate(int bytes) {
		return ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder());
	}
}
