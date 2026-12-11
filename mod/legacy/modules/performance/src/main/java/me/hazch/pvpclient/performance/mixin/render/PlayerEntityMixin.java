package me.hazch.pvpclient.performance.mixin.render;

import me.hazch.pvpclient.performance.cache.KeyedCache;
import me.hazch.pvpclient.performance.render.NameTags;
import net.minecraft.entity.living.ArmorStandEntity;
import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Gives every player and armor stand (server holograms) its own display-name cache for {@link NameTags}. */
@Mixin({PlayerEntity.class, ArmorStandEntity.class})
abstract class PlayerEntityMixin implements NameTags.Holder {

	@Unique
	private final KeyedCache<String, Text> pvpclient$displayName = new KeyedCache<>();

	@Override
	public KeyedCache<String, Text> pvpclient$displayNameCache() {
		return pvpclient$displayName;
	}
}
