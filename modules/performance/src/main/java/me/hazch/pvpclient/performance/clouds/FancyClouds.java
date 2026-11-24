package me.hazch.pvpclient.performance.clouds;

import net.minecraft.client.Minecraft;
import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.client.render.platform.MemoryTracker;
import net.minecraft.client.render.texture.TextureManager;
import net.minecraft.client.render.vertex.BufferBuilder;
import net.minecraft.client.render.vertex.DefaultVertexFormat;
import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.entity.Entity;
import net.minecraft.resource.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.lwjgl.opengl.GL11;

/**
 * Vanilla fancy clouds rebuild all their geometry every frame and send it as 128 separate draws (64 cells, a
 * depth pass and a colour pass). Here the geometry ({@link CloudGeometry}) is compiled once into a display list
 * and rebuilt only when the texture cell, the visible faces (camera below, inside or above the layer) or the
 * colour change; the smooth scroll and the camera height are one translation. Each pass is then a single call.
 * Same textures, colours, normals, GL state and pass order as vanilla. Render thread only.
 */
public final class FancyClouds {

	private static final float SCROLL_PER_TICK = 0.03F;
	private static final double CLOUD_SCALE = 12.0;
	private static final double WRAP = 2048.0;
	private static final float TEXEL = 0.00390625F;
	private static final float HEIGHT_OFFSET = 0.33F;
	private static final float SEE_BOTTOM_BELOW = -5.0F;
	private static final float SEE_TOP_ABOVE = 5.0F;
	private static final int GL_QUADS = 7;
	private static final float ALPHA = 0.8F;

	private static int displayList;
	private static Key builtKey;

	private FancyClouds() {
	}

	/** What the cached geometry depends on; colours as the bytes the vertex format stores anyway. */
	record Key(int cellU, int cellV, boolean bottom, boolean top, int red, int green, int blue) {
	}

	public static void render(Minecraft minecraft, World world, TextureManager textures, Identifier cloudTexture,
			int ticks, float tickDelta, int anaglyphPass) {
		GlStateManager.disableCull();
		Entity camera = minecraft.getCamera();
		float cameraY = (float) (camera.prevY + (camera.y - camera.prevY) * tickDelta);
		double time = ticks + tickDelta;
		double e = (camera.lastX + (camera.x - camera.lastX) * tickDelta + time * SCROLL_PER_TICK) / CLOUD_SCALE;
		double i = (camera.lastZ + (camera.z - camera.lastZ) * tickDelta) / CLOUD_SCALE + HEIGHT_OFFSET;
		float j = world.dimension.getCloudHeight() - cameraY + HEIGHT_OFFSET;
		e -= MathHelper.floor(e / WRAP) * (int) WRAP;
		i -= MathHelper.floor(i / WRAP) * (int) WRAP;

		textures.bind(cloudTexture);
		GlStateManager.enableBlend();
		GlStateManager.blendFuncSeparate(770, 771, 1, 0);
		Vec3d color = world.getCloudColor(tickDelta);
		float red = (float) color.x;
		float green = (float) color.y;
		float blue = (float) color.z;
		if (anaglyphPass != 2) {
			float r = (red * 30.0F + green * 59.0F + blue * 11.0F) / 100.0F;
			float g = (red * 30.0F + green * 70.0F) / 100.0F;
			float b = (red * 30.0F + blue * 70.0F) / 100.0F;
			red = r;
			green = g;
			blue = b;
		}

		int cellU = MathHelper.floor(e);
		int cellV = MathHelper.floor(i);
		float scrollU = (float) (e - cellU);
		float scrollV = (float) (i - cellV);
		Key key = new Key(cellU, cellV, j > SEE_BOTTOM_BELOW, j <= SEE_TOP_ABOVE, toByte(red), toByte(green), toByte(blue));
		if (!key.equals(builtKey)) {
			build(key, cellU * TEXEL, cellV * TEXEL, red, green, blue);
		}

		GlStateManager.scalef(12.0F, 1.0F, 12.0F);
		GlStateManager.pushMatrix();
		GlStateManager.translatef(-scrollU, j, -scrollV);
		for (int pass = 0; pass < 2; pass++) {
			if (pass == 0) {
				GlStateManager.colorMask(false, false, false, false);
			} else {
				switch (anaglyphPass) {
					case 0 -> GlStateManager.colorMask(false, true, true, true);
					case 1 -> GlStateManager.colorMask(true, false, false, true);
					case 2 -> GlStateManager.colorMask(true, true, true, true);
					default -> {
					}
				}
			}
			GlStateManager.callList(displayList);
		}
		GlStateManager.popMatrix();
		// The list's vertex colours changed the GL colour behind GlStateManager's cache.
		GlStateManager.clearColor();

		GlStateManager.color4f(1.0F, 1.0F, 1.0F, 1.0F);
		GlStateManager.disableBlend();
		GlStateManager.enableCull();
	}

	private static void build(Key key, float texU, float texV, float red, float green, float blue) {
		if (displayList == 0) {
			displayList = MemoryTracker.getLists(1);
		}
		Tesselator tesselator = Tesselator.getInstance();
		BufferBuilder buffer = tesselator.getBuffer();
		GL11.glNewList(displayList, GL11.GL_COMPILE);
		buffer.begin(GL_QUADS, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL);
		CloudGeometry.emit((x, y, z, u, v, r, g, b, nx, ny, nz) ->
				buffer.vertex(x, y, z).texture(u, v).color(r, g, b, ALPHA).normal(nx, ny, nz).nextVertex(),
			texU, texV, key.bottom(), key.top(), red, green, blue, 0.0F, 0.0F, 0.0F);
		tesselator.end();
		GL11.glEndList();
		builtKey = key;
	}

	private static int toByte(float value) {
		return (int) (value * 255.0F);
	}
}
