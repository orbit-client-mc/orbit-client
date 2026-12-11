package me.hazch.pvpclient.visual.mixin;

import net.minecraft.entity.living.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Swing length (6 ticks, changed by Haste and Mining Fatigue) for the local 1.7 swing. */
@Mixin(LivingEntity.class)
public interface LivingEntityAccessor {

	@Invoker("getArmSwingDuration")
	int pvpclient$armSwingDuration();
}
