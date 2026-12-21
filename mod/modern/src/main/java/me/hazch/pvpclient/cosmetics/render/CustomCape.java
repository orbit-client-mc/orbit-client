package me.hazch.pvpclient.cosmetics.render;

import java.awt.image.BufferedImage;
import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import me.hazch.pvpclient.cosmetics.cape.CapeAnimation;
import me.hazch.pvpclient.cosmetics.cape.CapeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;

/**
 * The player's own picture as a cape: one texture per frame, registered with the game under fixed names while in use
 * (the game keeps a render type per name for good, so new pictures reuse them). Render thread only.
 */
public final class CustomCape {

	private static final String NAMESPACE = "pvpclient";
	private static final String FRAME_PATH = "cape/frame_";
	private static final String BODY = "body";
	private static final String CAPE = "cape";

	private static CustomCape installed;

	private Identifier[] frames = new Identifier[0];
	private CapeAnimation animation;

	public static void install(CustomCape cape) {
		installed = cape;
	}

	/** The cape to draw for {@code state} instead of the game's, or null. Only ever the local player. */
	public static CustomCape on(AvatarRenderState state) {
		CustomCape cape = installed;
		if (cape == null || cape.frames.length == 0) {
			return null;
		}
		LocalPlayer player = Minecraft.getInstance().player;
		return player != null && state.id == player.getId() ? cape : null;
	}

	public void show(CapeImage image) {
		clear();
		List<BufferedImage> pictures = image.frames();
		TextureManager textures = Minecraft.getInstance().getTextureManager();
		Identifier[] shown = new Identifier[pictures.size()];
		for (int i = 0; i < shown.length; i++) {
			shown[i] = Identifier.fromNamespaceAndPath(NAMESPACE, FRAME_PATH + i);
			textures.register(shown[i], new CapeTexture(shown[i].toString(), pictures.get(i)));
		}
		animation = new CapeAnimation(image.delaysMillis());
		frames = shown;
	}

	public void clear() {
		TextureManager textures = Minecraft.getInstance().getTextureManager();
		for (Identifier frame : frames) {
			textures.release(frame);
		}
		frames = new Identifier[0];
		animation = null;
	}

	/**
	 * Submits the cape where the game would have drawn its own: {@code pose} is where the game's cape layer put it,
	 * and the cape part of {@code model}, posed for {@code state}, gives the swing and the lean.
	 */
	public void submit(Model<? super AvatarRenderState> model, AvatarRenderState state, PoseStack pose,
			SubmitNodeCollector collector, int lightCoords) {
		Identifier frame = frames[animation.frameAt(System.nanoTime() / 1_000_000)];
		model.setupAnim(state);
		pose.pushPose();
		model.root().translateAndRotate(pose);
		model.root().getChild(BODY).translateAndRotate(pose);
		model.root().getChild(BODY).getChild(CAPE).translateAndRotate(pose);
		collector.submitCustomGeometry(pose, RenderTypes.entitySolid(frame),
			(at, buffer) -> CapeMesh.emit(at, buffer, lightCoords));
		pose.popPose();
	}
}
