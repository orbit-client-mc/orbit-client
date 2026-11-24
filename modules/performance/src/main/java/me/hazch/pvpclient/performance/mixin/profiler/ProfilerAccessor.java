package me.hazch.pvpclient.performance.mixin.profiler;

import java.util.Map;

import net.minecraft.util.profiler.Profiler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Cumulative nanoseconds per profiler section, read by the frame profiler. */
@Mixin(Profiler.class)
public interface ProfilerAccessor {

	@Accessor("timesByLocation")
	Map<String, Long> pvpclient$timesByLocation();
}
