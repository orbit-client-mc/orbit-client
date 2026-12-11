package me.hazch.pvpclient.pvp.mixin;

import net.minecraft.client.options.KeyBinding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Sets a single binding's state; {@code KeyBinding.set(int, boolean)} only reaches one binding per key code. */
@Mixin(KeyBinding.class)
public interface KeyBindingAccessor {

	@Accessor("pressed")
	void pvpclient$setPressed(boolean pressed);
}
