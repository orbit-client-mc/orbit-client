package me.hazch.pvpclient.auth.mixin;

import com.mojang.authlib.properties.PropertyMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Session;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lets the account switcher replace the (final) session while the game runs. */
@Mixin(Minecraft.class)
public interface MinecraftAccessor {

	@Mutable
	@Accessor("session")
	void pvpclient$setSession(Session session);

	/** Cached skin/cape properties of the current profile; cleared so the new account's are fetched. */
	@Accessor("profileProperties")
	PropertyMap pvpclient$profileProperties();
}
