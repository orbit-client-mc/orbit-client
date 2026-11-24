package me.hazch.pvpclient.performance.mixin.culling;

import me.hazch.pvpclient.performance.culling.CullingState;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(Entity.class)
abstract class EntityMixin implements CullingState {

	@Unique
	private boolean pvpclient$hasCullResult;
	@Unique
	private boolean pvpclient$culled;
	@Unique
	private long pvpclient$cullCheckedAt;

	@Override
	public boolean pvpclient$hasCullResult() {
		return pvpclient$hasCullResult;
	}

	@Override
	public boolean pvpclient$isCulled() {
		return pvpclient$culled;
	}

	@Override
	public long pvpclient$cullCheckedAt() {
		return pvpclient$cullCheckedAt;
	}

	@Override
	public void pvpclient$setCullResult(boolean culled, long checkedAt) {
		pvpclient$hasCullResult = true;
		pvpclient$culled = culled;
		pvpclient$cullCheckedAt = checkedAt;
	}
}
