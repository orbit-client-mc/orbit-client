package me.hazch.pvpclient.performance.render.humanoid;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.Arrays;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.performance.PerformanceOptions;
import net.minecraft.client.render.model.Model;
import net.minecraft.client.render.model.entity.HumanoidModel;
import net.minecraft.client.render.model.entity.PlayerModel;
import net.minecraft.client.render.platform.GLX;
import org.lwjgl.opengl.GL11;

/**
 * Players and armour drawn in one call per model render instead of one display list per part. Each part's list costs the
 * driver about a microsecond however small it is, and a Pit player is ~12 body parts plus ~30 armour part draws (four pieces,
 * each again for its enchantment glint, twice). While a vanilla humanoid model renders, its parts are placed on the CPU
 * ({@link SoftwareMatrix}) instead of through GL's matrix, their vertices go into one buffer, and that buffer is drawn once
 * with GL's matrix where the model started. The leather overlay and the glint passes of an armour piece draw the very same
 * model again, so they redraw the uploaded buffer without building it again: same vertices, so the glint's equal-depth test
 * still lands exactly on the armour.
 *
 * <p>Only {@link HumanoidModel} and {@link PlayerModel} take part, whose render methods are known to touch nothing but the
 * matrix and their parts, and for armour also their subclasses that keep that render method (see {@link ModelEligibility}). Vertices are vanilla's (see {@link FaceVertices}) placed by float math in Java instead of the
 * driver's, so they can land a rounding step away. Render thread only.
 */
public final class HumanoidBatch {

	private static final int GL_QUADS = 7;
	private static final int GL_STREAM_DRAW = 0x88E0;
	private static final int STRIDE = FaceVertices.FLOATS_PER_VERTEX * Float.BYTES;
	private static final long TEXTURE_OFFSET = 3L * Float.BYTES;
	private static final long NORMAL_OFFSET = 5L * Float.BYTES;
	private static final int INITIAL_FLOATS = 4096;

	private static final SoftwareMatrix MATRIX = new SoftwareMatrix();
	private static float[] staging = new float[INITIAL_FLOATS];
	private static int floats;
	private static boolean capturing;
	private static ByteBuffer upload = allocate(INITIAL_FLOATS * Float.BYTES);
	private static FloatBuffer uploadFloats = upload.asFloatBuffer();
	private static int vbo;
	/** Vertex count of what is in the buffer now, and the model it was built for; redraws need both. */
	private static int uploadedVertices;
	private static Model uploadedModel;
	/** Inside one armour piece: the model's next renders are the same vertices. */
	private static boolean inArmorPiece;

	private HumanoidBatch() {
	}

	/** Whether parts being rendered now go into the batch instead of GL. */
	public static boolean isCapturing() {
		return capturing;
	}

	public static SoftwareMatrix matrix() {
		return MATRIX;
	}

	/**
	 * Starts collecting a model render.
	 *
	 * @param subclasses whether humanoid subclasses may take part: only where every later render of the same model at the
	 *                   same depth is a {@link #redraw} (armour). An entity's body can be drawn again by vanilla code at
	 *                   equal depth (the enderman's eyes), and vertices placed in Java may land a rounding step off GL's
	 * @return false when vanilla must render it: the option is off, it is not a vanilla humanoid, or a batch is already open
	 */
	public static boolean begin(Model model, boolean subclasses) {
		if (capturing || !eligible(model, subclasses) || !ClientConfig.get(PerformanceOptions.BATCHED_HUMANOIDS)) {
			return false;
		}
		capturing = true;
		floats = 0;
		MATRIX.reset();
		return true;
	}

	/** Ends the render started by {@link #begin}: draws what was collected. */
	public static void end(Model model) {
		capturing = false;
		int vertices = floats / FaceVertices.FLOATS_PER_VERTEX;
		if (vertices == 0) {
			uploadedModel = null;
			return;
		}
		uploadAndDraw(vertices);
		uploadedModel = model;
	}

	/** Gives up a render whose model code failed half way: nothing of it is drawn. */
	public static void abort() {
		capturing = false;
		floats = 0;
		uploadedModel = null;
	}

	/** Adds a part's vertices (see {@link FaceVertices}) where the matrix places them now. */
	public static void emit(float[] geometry) {
		int vertices = geometry.length / FaceVertices.FLOATS_PER_VERTEX;
		if (vertices == 0) {
			return;
		}
		if (floats + geometry.length > staging.length) {
			staging = Arrays.copyOf(staging, Math.max(staging.length * 2, floats + geometry.length));
		}
		floats = MATRIX.transform(geometry, 0, vertices, staging, floats);
	}

	/** Start of one armour piece (base, leather overlay, glint passes). */
	public static void enterArmorPiece() {
		inArmorPiece = true;
		uploadedModel = null;
	}

	public static void exitArmorPiece() {
		inArmorPiece = false;
		uploadedModel = null;
	}

	/**
	 * Inside an armour piece, a render of the model that was just drawn: draws the uploaded vertices again.
	 *
	 * @return whether it did, so the render must be skipped
	 */
	public static boolean redraw(Model model) {
		if (!inArmorPiece || capturing || model != uploadedModel || uploadedVertices == 0
			|| !ClientConfig.get(PerformanceOptions.BATCHED_HUMANOIDS)) {
			return false;
		}
		GLX.bindBuffer(GLX.GL_ARRAY_BUFFER, vbo);
		drawBound(uploadedVertices);
		return true;
	}

	private static boolean eligible(Model model, boolean subclasses) {
		Class<?> type = model.getClass();
		if (type == PlayerModel.class || type == HumanoidModel.class) {
			return true;
		}
		return subclasses && ModelEligibility.batchable(model);
	}

	private static void uploadAndDraw(int vertices) {
		int bytes = floats * Float.BYTES;
		if (upload.capacity() < bytes) {
			upload = allocate(Math.max(upload.capacity() * 2, bytes));
			uploadFloats = upload.asFloatBuffer();
		}
		uploadFloats.clear();
		uploadFloats.put(staging, 0, floats);
		upload.clear();
		upload.limit(bytes);
		if (vbo == 0) {
			vbo = GLX.genBuffers();
		}
		GLX.bindBuffer(GLX.GL_ARRAY_BUFFER, vbo);
		GLX.bufferData(GLX.GL_ARRAY_BUFFER, upload, GL_STREAM_DRAW);
		uploadedVertices = vertices;
		drawBound(vertices);
	}

	/** Draws the bound buffer as vanilla's {@code VertexBufferUploader} sets up a position, texture, normal format. */
	private static void drawBound(int vertices) {
		GL11.glVertexPointer(3, GL11.GL_FLOAT, STRIDE, 0L);
		GL11.glEnableClientState(GL11.GL_VERTEX_ARRAY);
		GLX.clientActiveTexture(GLX.GL_TEXTURE0);
		GL11.glTexCoordPointer(2, GL11.GL_FLOAT, STRIDE, TEXTURE_OFFSET);
		GL11.glEnableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
		GL11.glNormalPointer(GL11.GL_FLOAT, STRIDE, NORMAL_OFFSET);
		GL11.glEnableClientState(GL11.GL_NORMAL_ARRAY);
		GL11.glDrawArrays(GL_QUADS, 0, vertices);
		GL11.glDisableClientState(GL11.GL_VERTEX_ARRAY);
		GL11.glDisableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
		GL11.glDisableClientState(GL11.GL_NORMAL_ARRAY);
		GLX.bindBuffer(GLX.GL_ARRAY_BUFFER, 0);
	}

	private static ByteBuffer allocate(int bytes) {
		return ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder());
	}
}
