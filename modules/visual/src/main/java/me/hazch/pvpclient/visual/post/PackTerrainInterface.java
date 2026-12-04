package me.hazch.pvpclient.visual.post;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import me.hazch.pvpclient.visual.shaderpack.pipeline.FrameState;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformValue;
import me.hazch.pvpclient.visual.shaderpack.pipeline.Uniforms;
import org.embeddedt.embeddium.impl.gl.tessellation.GlPrimitiveType;
import org.embeddedt.embeddium.impl.render.chunk.compile.sorting.QuadPrimitiveType;
import org.embeddedt.embeddium.impl.render.chunk.shader.ChunkShaderInterface;
import org.embeddedt.embeddium.impl.render.chunk.shader.ChunkShaderTextureSlot;
import org.embeddedt.embeddium.impl.render.chunk.terrain.TerrainRenderPass;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;

/**
 * What Celeritas hands a terrain program each pass (matrices, the offset of each region, which unit has the block atlas
 * and the lightmap) and what a pack's program needs besides: the pack's own uniforms, a texture for each of its other
 * samplers, the colour buffers it writes, and the alpha test that cutout geometry relies on.
 *
 * <p>Celeritas calls {@link #setupState} as the pass begins, then the matrices, then the texture units, and only then the
 * first region, so what depends on all of them is done at that first {@link #setRegionOffset}.
 */
final class PackTerrainInterface implements ChunkShaderInterface {

	/**
	 * Units 3 to 13: Celeritas keeps 0 and 1 for the atlas and the lightmap, and 14 and 15 for its sky and vertex data; the game's
	 * texture combiners use 2 for entities (never while terrain is drawn, but its cache of what is bound there must stay true).
	 */
	private static final int EXTRA_UNIT_BASE = PackSamplers.FIRST_EXTRA_UNIT;
	private static final int MAX_EXTRA_UNITS = 11;
	/** What vanilla's terrain uses: texels this transparent or less are not drawn. */
	private static final float ALPHA_CUTOFF = 0.1F;
	private static final int ATLAS_UNIT = 0;
	private static final int LIGHTMAP_UNIT = 1;
	private static final int MATRIX3_SIZE = 9;
	private static final int MATRIX4_SIZE = 16;

	private final PackRuntime runtime;
	private final GlPrimitiveType primitive;
	private final boolean cutout;
	/** Draws the shadow map: into its framebuffer, with the camera's matrices for the pack's uniforms. */
	private final boolean shadow;
	private final int[] drawSlots;
	private final Map<ChunkShaderTextureSlot, Integer> units = new EnumMap<>(ChunkShaderTextureSlot.class);
	private final Matrix4f projection = new Matrix4f();
	private final Matrix4f modelView = new Matrix4f();
	private final Matrix3f normal = new Matrix3f();
	private final float[] matrix4 = new float[MATRIX4_SIZE];
	private final float[] matrix3 = new float[MATRIX3_SIZE];

	private int program;
	private List<PackProgram.Uniform> uniforms = List.of();
	private int projectionLocation = -1;
	private int modelViewLocation = -1;
	private int regionOffsetLocation = -1;
	private int normalMatrixLocation = -1;
	private int modelViewInverseLocation = -1;
	private int projectionInverseLocation = -1;
	private boolean pending;
	private boolean stateSaved;
	private int extraUnitsUsed;

	private int savedActiveTexture;
	private boolean savedAlphaTest;
	private int savedAlphaFunc;
	private float savedAlphaReference;

	PackTerrainInterface(PackRuntime runtime, TerrainRenderPass pass, int[] drawSlots, boolean shadow) {
		this.runtime = runtime;
		this.shadow = shadow;
		this.primitive = pass.primitiveType() == QuadPrimitiveType.DIRECT ? GlPrimitiveType.QUADS : GlPrimitiveType.TRIANGLES;
		this.cutout = pass.name().startsWith("cutout");
		this.drawSlots = drawSlots.clone();
		units.put(ChunkShaderTextureSlot.BLOCK, ATLAS_UNIT);
		units.put(ChunkShaderTextureSlot.LIGHT, LIGHTMAP_UNIT);
	}

	/** Called once the program is linked: finds the uniforms it really has. */
	void attach(int linkedProgram) {
		program = linkedProgram;
		uniforms = PackProgram.uniformsOf(linkedProgram);
		projectionLocation = GL20.glGetUniformLocation(linkedProgram, "u_ProjectionMatrix");
		modelViewLocation = GL20.glGetUniformLocation(linkedProgram, "u_ModelViewMatrix");
		regionOffsetLocation = GL20.glGetUniformLocation(linkedProgram, "u_RegionOffset");
		normalMatrixLocation = GL20.glGetUniformLocation(linkedProgram, "pvc_NormalMatrix");
		modelViewInverseLocation = GL20.glGetUniformLocation(linkedProgram, "pvc_ModelViewMatrixInverse");
		projectionInverseLocation = GL20.glGetUniformLocation(linkedProgram, "pvc_ProjectionMatrixInverse");
		long extras = uniforms.stream().filter(uniform -> uniform.kind().isSampler() && !isAtlasOrLightmap(uniform.name())).count();
		if (extras > MAX_EXTRA_UNITS) {
			throw new IllegalStateException("The terrain program reads " + extras + " textures besides the block atlas and the lightmap, "
				+ "more than the " + MAX_EXTRA_UNITS + " this renderer has units for");
		}
	}

	private static boolean isAtlasOrLightmap(String name) {
		return PackSamplers.isTextureOrLightmap(name);
	}

	// Celeritas calls these from inside its draw loop and does not expect them to throw: anything that goes wrong here turns the
	// pack off (PackHost keeps the world showing and says why) and the draw goes on.

	@Override
	public void setupState(TerrainRenderPass pass) {
		try {
			savedActiveTexture = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
			savedAlphaTest = GL11.glIsEnabled(GL11.GL_ALPHA_TEST);
			savedAlphaFunc = GL11.glGetInteger(GL11.GL_ALPHA_TEST_FUNC);
			savedAlphaReference = GL11.glGetFloat(GL11.GL_ALPHA_TEST_REF);
			stateSaved = true;
			// The pack's programs do not discard transparent texels themselves; the fixed alpha test does it, as in OptiFine.
			if (cutout) {
				GL11.glEnable(GL11.GL_ALPHA_TEST);
				GL11.glAlphaFunc(GL11.GL_GREATER, ALPHA_CUTOFF);
			} else {
				GL11.glDisable(GL11.GL_ALPHA_TEST);
			}
			if (shadow) {
				runtime.useShadowDrawBuffers(drawSlots);
			} else {
				runtime.useDrawBuffers(drawSlots);
			}
			pending = true;
		} catch (RuntimeException e) {
			PackHost.failDuringDraw(e);
		}
	}

	@Override
	public void restoreState() {
		try {
			if (!stateSaved) {
				return;
			}
			for (int i = 0; i < extraUnitsUsed; i++) {
				GL13.glActiveTexture(GL13.GL_TEXTURE0 + EXTRA_UNIT_BASE + i);
				GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
			}
			GL13.glActiveTexture(savedActiveTexture);
			GL11.glAlphaFunc(savedAlphaFunc, savedAlphaReference);
			if (savedAlphaTest) {
				GL11.glEnable(GL11.GL_ALPHA_TEST);
			} else {
				GL11.glDisable(GL11.GL_ALPHA_TEST);
			}
		} catch (RuntimeException e) {
			PackHost.failDuringDraw(e);
		} finally {
			stateSaved = false;
			extraUnitsUsed = 0;
			try {
				// Whatever happened above, the game's own drawing after this must go to colortex0 alone. The shadow map's framebuffer
				// is not the world's: the next pass of it says where it draws, and colortex0 is not there to point at.
				if (!shadow) {
					runtime.resetDrawBuffers();
				}
			} catch (RuntimeException e) {
				PackHost.failDuringDraw(e);
			}
		}
	}

	@Override
	public GlPrimitiveType getPrimitiveType() {
		return primitive;
	}

	@Override
	public void setProjectionMatrix(Matrix4fc matrix) {
		projection.set(matrix);
		upload(projectionLocation, projection);
	}

	@Override
	public void setModelViewMatrix(Matrix4fc matrix) {
		modelView.set(matrix);
		upload(modelViewLocation, modelView);
	}

	@Override
	public void setRegionOffset(float x, float y, float z) {
		try {
			if (pending) {
				pending = false;
				applyPassUniforms();
			}
			if (regionOffsetLocation >= 0) {
				GL20.glUniform3f(regionOffsetLocation, x, y, z);
			}
		} catch (RuntimeException e) {
			PackHost.failDuringDraw(e);
		}
	}

	@Override
	public void setTextureSlot(ChunkShaderTextureSlot slot, int unit) {
		units.put(slot, unit);
	}

	private void upload(int location, Matrix4f matrix) {
		if (location >= 0) {
			GL20.glUniformMatrix4fv(location, false, matrix.get(matrix4));
		}
	}

	/** Everything that is the same for every region of the pass, now that all of it is known. */
	private void applyPassUniforms() {
		if (normalMatrixLocation >= 0) {
			GL20.glUniformMatrix3fv(normalMatrixLocation, false, modelView.normal(normal).get(matrix3));
		}
		if (modelViewInverseLocation >= 0) {
			GL20.glUniformMatrix4fv(modelViewInverseLocation, false, new Matrix4f(modelView).invert().get(matrix4));
		}
		if (projectionInverseLocation >= 0) {
			GL20.glUniformMatrix4fv(projectionInverseLocation, false, new Matrix4f(projection).invert().get(matrix4));
		}
		// The shadow pass draws with the shadow camera's matrices, but what the pack's uniforms say about the camera stays the player's.
		FrameState frame = shadow ? PackHost.cameraFrame()
			: PackHost.terrainFrame(projection.get(new float[MATRIX4_SIZE]), modelView.get(new float[MATRIX4_SIZE]));
		Map<String, UniformValue> values = Uniforms.compute(frame);
		values.put("atlasSize", atlasSize());
		PackProgram.apply(uniforms, values);
		bindSamplers();
	}

	/** The size of the block atlas that is bound where Celeritas keeps it, for the packs that work out texture coordinates from it. */
	private UniformValue atlasSize() {
		GL13.glActiveTexture(GL13.GL_TEXTURE0 + units.get(ChunkShaderTextureSlot.BLOCK));
		int width = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
		int height = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
		GL13.glActiveTexture(savedActiveTexture);
		return new UniformValue.OfIVec2(Math.max(width, 1), Math.max(height, 1));
	}

	/** The atlas and lightmap are where Celeritas put them; every other sampler gets a unit and a stand-in texture of its kind. */
	private void bindSamplers() {
		extraUnitsUsed = 0;
		for (PackProgram.Uniform uniform : uniforms) {
			if (!uniform.kind().isSampler()) {
				continue;
			}
			int unit;
			if (PackSamplers.isTexture(uniform.name())) {
				unit = units.get(ChunkShaderTextureSlot.BLOCK);
			} else if (PackSamplers.isLightmap(uniform.name())) {
				unit = units.get(ChunkShaderTextureSlot.LIGHT);
			} else {
				if (extraUnitsUsed >= MAX_EXTRA_UNITS) {
					throw new IllegalStateException("The terrain program reads more than " + MAX_EXTRA_UNITS
						+ " textures besides the block atlas and the lightmap, more than this renderer has units for");
				}
				unit = EXTRA_UNIT_BASE + extraUnitsUsed++;
				GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit);
				GL11.glBindTexture(GL11.GL_TEXTURE_2D, runtime.standInFor(uniform));
			}
			GL20.glUniform1i(uniform.location(), unit);
		}
		GL13.glActiveTexture(savedActiveTexture);
	}
}
