package me.hazch.pvpclient.mixin;

import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import me.hazch.pvpclient.probe.BaseEntityRendering;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/** Changes nothing by itself: it only gives {@link ArmorStandRendererMixin} a way to the inherited methods. */
@Mixin(LivingEntityRenderer.class)
abstract class LivingEntityRendererMixin<T extends LivingEntity, S extends LivingEntityRenderState, M extends EntityModel<? super S>>
		extends EntityRenderer<T, S> implements BaseEntityRendering {

	@Unique
	private static final String GAME_PACKAGE = "net.minecraft.";

	@Shadow
	@Final
	protected List<RenderLayer<S, M>> layers;

	/** How many layers there were when they were last looked at; they are added when the renderer is built. */
	@Unique
	private int pvpclient$layersLookedAt = -1;
	@Unique
	private boolean pvpclient$hasOnlyGameLayers;

	private LivingEntityRendererMixin(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	@SuppressWarnings("unchecked")
	public void pvpclient$extractBase(Entity entity, EntityRenderState state, float partialTick) {
		super.extractRenderState((T) entity, (S) state, partialTick);
	}

	@Override
	@SuppressWarnings("unchecked")
	public void pvpclient$submitBase(EntityRenderState state, PoseStack pose, SubmitNodeCollector collector,
			CameraRenderState camera) {
		super.submit((S) state, pose, collector, camera);
	}

	@Override
	public boolean pvpclient$hasOnlyGameLayers() {
		if (pvpclient$layersLookedAt != layers.size()) {
			pvpclient$layersLookedAt = layers.size();
			pvpclient$hasOnlyGameLayers = layers.stream()
					.allMatch(layer -> layer.getClass().getName().startsWith(GAME_PACKAGE));
		}
		return pvpclient$hasOnlyGameLayers;
	}
}
