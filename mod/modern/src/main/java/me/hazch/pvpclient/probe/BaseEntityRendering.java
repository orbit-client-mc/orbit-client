package me.hazch.pvpclient.probe;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.Entity;

/** What a living entity's renderer inherits from the renderer of any entity, reachable past its own version. */
public interface BaseEntityRendering {

	/** {@code EntityRenderer.extractRenderState}: position, light, name, leash, fire, hitbox. */
	void pvpclient$extractBase(Entity entity, EntityRenderState state, float partialTick);

	/** {@code EntityRenderer.submit}: leash and name. */
	void pvpclient$submitBase(EntityRenderState state, PoseStack pose, SubmitNodeCollector collector,
			CameraRenderState camera);

	/** False when a layer that is not the game's own was added to this renderer. */
	boolean pvpclient$hasOnlyGameLayers();
}
