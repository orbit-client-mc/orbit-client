package me.hazch.pvpclient.visual.terrain;

import me.hazch.pvpclient.visual.shaderpack.geometry.QuadFrame;
import org.embeddedt.embeddium.impl.gl.attribute.GlVertexAttributeFormat;
import org.embeddedt.embeddium.impl.gl.attribute.GlVertexFormat;
import org.embeddedt.embeddium.impl.render.chunk.terrain.material.Material;
import org.embeddedt.embeddium.impl.render.chunk.vertex.format.ChunkVertexEncoder;
import org.embeddedt.embeddium.impl.render.chunk.vertex.format.ChunkVertexEncoder.Vertex;
import org.embeddedt.embeddium.impl.render.chunk.vertex.format.ChunkVertexLayout;
import org.embeddedt.embeddium.impl.render.chunk.vertex.format.ChunkVertexType;
import org.embeddedt.embeddium.impl.render.chunk.vertex.format.impl.VanillaLikeChunkVertex;
import org.taumc.celeritas.lwjgl.LWJGLService;
import org.taumc.celeritas.lwjgl.LWJGLServiceProvider;

/**
 * The chunk vertex format used while a shader pack is active. It is Celeritas's own 28-byte vanilla-like vertex (position,
 * colour, texture, light and draw parameters) plus what a pack's terrain program reads as {@code gl_Normal},
 * {@code at_tangent}, {@code mc_midTexCoord} and {@code mc_Entity}: 48 bytes in all.
 *
 * <p>The extras are worked out from the four corners of each quad when the mesh is built, so the mesher itself is
 * untouched. The matching GLSL decoder is {@code assets/sodium/shaders/include/vertex_format/pvpclient_pack.glsl}.
 */
public final class PackChunkVertex implements ChunkVertexType {

	public static final PackChunkVertex INSTANCE = new PackChunkVertex();

	static final int STRIDE = 48;
	/** Where the bytes the vanilla-like writer does not know about start. */
	static final int OFFSET_NORMAL = 28;
	static final int OFFSET_TANGENT = 32;
	static final int OFFSET_MID_TEX_COORD = 36;
	static final int OFFSET_BLOCK_ID = 44;
	private static final int CORNERS = 4;

	private static final GlVertexFormat VERTEX_FORMAT = GlVertexFormat.builder(STRIDE)
		.addElement("a_PosId", 0, GlVertexAttributeFormat.FLOAT, 3, false, false)
		.addElement("a_Color", 12, GlVertexAttributeFormat.UNSIGNED_BYTE, 4, true, false)
		.addElement("a_TexCoord", 16, GlVertexAttributeFormat.FLOAT, 2, false, false)
		.addElement("a_LightCoord", 24, GlVertexAttributeFormat.UNSIGNED_INT, 1, false, true)
		.addElement("a_Normal", OFFSET_NORMAL, GlVertexAttributeFormat.BYTE, 4, true, false)
		.addElement("a_Tangent", OFFSET_TANGENT, GlVertexAttributeFormat.BYTE, 4, true, false)
		.addElement("a_MidTexCoord", OFFSET_MID_TEX_COORD, GlVertexAttributeFormat.FLOAT, 2, false, false)
		.addElement("a_BlockId", OFFSET_BLOCK_ID, GlVertexAttributeFormat.UNSIGNED_SHORT, 2, false, false)
		.build();

	private static final ChunkVertexLayout LAYOUT = ChunkVertexLayout.of(VERTEX_FORMAT);

	private PackChunkVertex() {
	}

	@Override
	public ChunkVertexLayout getLayout() {
		return LAYOUT;
	}

	@Override
	public String getShaderLibrary() {
		return "sodium:include/vertex_format/pvpclient_pack.glsl";
	}

	@Override
	public ChunkVertexEncoder createEncoder() {
		return PackChunkVertex::writePrimitive;
	}

	private static long writePrimitive(long pointer, Material material, Vertex[] vertices, int sectionIndex) {
		LWJGLService memory = LWJGLServiceProvider.LWJGL;
		int normal = 0;
		int tangent = 0;
		float midU = 0.0F;
		float midV = 0.0F;
		int blockId = PackBlockContext.NONE;
		if (PackTerrain.packMeshes()) {
			QuadFrame frame = frameOf(vertices);
			normal = frame.packedNormal();
			tangent = frame.packedTangent();
			midU = frame.midU();
			midV = frame.midV();
			blockId = PackBlockContext.current();
		}

		long vertexPointer = pointer;
		for (Vertex vertex : vertices) {
			VanillaLikeChunkVertex.writeVertexWithoutRdhFactor(vertexPointer, material, vertex, sectionIndex);
			memory.memPutInt(vertexPointer + OFFSET_NORMAL, normal);
			memory.memPutInt(vertexPointer + OFFSET_TANGENT, tangent);
			memory.memPutFloat(vertexPointer + OFFSET_MID_TEX_COORD, midU);
			memory.memPutFloat(vertexPointer + OFFSET_MID_TEX_COORD + 4, midV);
			memory.memPutInt(vertexPointer + OFFSET_BLOCK_ID, blockId);
			vertexPointer += STRIDE;
		}
		return vertexPointer;
	}

	private static QuadFrame frameOf(Vertex[] vertices) {
		float[] x = new float[CORNERS];
		float[] y = new float[CORNERS];
		float[] z = new float[CORNERS];
		float[] u = new float[CORNERS];
		float[] v = new float[CORNERS];
		for (int i = 0; i < CORNERS && i < vertices.length; i++) {
			x[i] = vertices[i].x;
			y[i] = vertices[i].y;
			z[i] = vertices[i].z;
			u[i] = vertices[i].u;
			v[i] = vertices[i].v;
		}
		return QuadFrame.of(x, y, z, u, v);
	}
}
