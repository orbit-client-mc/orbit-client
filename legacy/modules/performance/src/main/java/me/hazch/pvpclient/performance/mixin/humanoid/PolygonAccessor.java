package me.hazch.pvpclient.performance.mixin.humanoid;

import net.minecraft.client.render.model.Polygon;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Whether a face's normal is flipped when compiled. */
@Mixin(Polygon.class)
public interface PolygonAccessor {

	@Accessor("flipNormal")
	boolean pvpclient$flipNormal();
}
