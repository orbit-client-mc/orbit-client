package me.hazch.pvpclient.performance.mixin.humanoid;

import net.minecraft.client.render.model.Box;
import net.minecraft.client.render.model.Polygon;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** A box's faces, which vanilla only reads while compiling a part's display list. */
@Mixin(Box.class)
public interface BoxAccessor {

	@Accessor("faces")
	Polygon[] pvpclient$faces();
}
