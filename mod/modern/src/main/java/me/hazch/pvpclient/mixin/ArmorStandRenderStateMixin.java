package me.hazch.pvpclient.mixin;

import me.hazch.pvpclient.probe.BareStandState;
import net.minecraft.client.renderer.entity.state.ArmorStandRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ArmorStandRenderState.class)
abstract class ArmorStandRenderStateMixin implements BareStandState {
	@Unique
	private boolean pvpclient$isBare;

	@Override
	public void pvpclient$markBare() {
		pvpclient$isBare = true;
	}

	@Override
	public boolean pvpclient$isBare() {
		return pvpclient$isBare;
	}
}
