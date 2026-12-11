package me.hazch.pvpclient.performance.culling;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.performance.PerformanceOptions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.living.ArmorStandEntity;
import net.minecraft.item.ItemStack;

/** Server holograms (invisible armor stands) for the render thread; the rule itself is in {@link LabelOnly}. */
public final class Holograms {

	private Holograms() {
	}

	/** True when {@code entity} is an armor stand that draws nothing but its name tag, so only that needs drawing. */
	public static boolean drawsOnlyLabel(Entity entity) {
		if (!(entity instanceof ArmorStandEntity) || !ClientConfig.get(PerformanceOptions.LABEL_ONLY_HOLOGRAMS)) {
			return false;
		}
		LocalClientPlayerEntity viewer = Minecraft.getInstance().player;
		return viewer != null && LabelOnly.drawsNothingButLabel(entity.ticks, entity.isInvisible(), entity.isInvisibleTo(viewer),
			entity.shouldRenderOnFire(), isEquipped(entity));
	}

	/** Whether the entity wears or holds anything. */
	static boolean isEquipped(Entity entity) {
		ItemStack[] equipment = entity.getEquipment();
		if (equipment != null) {
			for (ItemStack stack : equipment) {
				if (stack != null) {
					return true;
				}
			}
		}
		return false;
	}
}
